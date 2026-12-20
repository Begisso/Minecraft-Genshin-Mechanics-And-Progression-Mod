"""
Headless Blender batch exporter: converts real Genshin Impact GI-Assets .fbx models + official
diffuse textures (stripping Genshin's Unity emission alpha channel) into lightweight, stylized
low-poly articulated 6-limb 3D Minecraft character models (.gcmodel + 2x2 512x512 atlas PNG).

Usage:
  blender --background --python tools/export_genshin_3d_models.py -- --only furina --preview
  blender --background --python tools/export_genshin_3d_models.py -- --all
"""
import bpy
import bmesh
import os
import sys
import glob
import math
import gzip
import struct
from mathutils import Vector, Matrix, Quaternion

GI_ASSETS_ROOT = r"D:\My Trash\GI-Assets-main\GI-Assets-main\Models\Characters"
OUT_MODELS_DIR = r"D:\Genshin Minecraft\src\main\resources\assets\genshincraft\models3d"
OUT_TEX_DIR = r"D:\Genshin Minecraft\src\main\resources\assets\genshincraft\textures\models3d"
PREVIEW_DIR = r"C:\Users\BEGISSOR\.gemini\antigravity\brain\4b5e166e-4a4f-411d-8899-299f875724f6\scratch\previews"

# Limb indices matching Minecraft PlayerModel
LIMB_HEAD = 0
LIMB_BODY = 1
LIMB_RIGHT_ARM = 2
LIMB_LEFT_ARM = 3
LIMB_RIGHT_LEG = 4
LIMB_LEFT_LEG = 5

FOLDER_ALIASES = {
    "tartaglia": "Childe",
    "kazuha": "Kaedehara Kazuha",
    "ayaka": "Kamisato Ayaka",
    "ayato": "Kamisato Ayato",
    "raiden": "Raiden Shogun",
    "kokomi": "Sangonomiya Kokomi",
    "yoimiya": "Naganohara Yoimiya",
    "alhaitham": "Alhatham",
    "lynette": "Linette",
    "mizuki": "Yumemizuki Mizuki",
    "itto": "Arataki Itto",
    "hu_tao": "Hu Tao",
    "yae_miko": "Yae Miko",
    "kuki_shinobu": "Kuki Shinobu",
    "kujou_sara": "Kujou Sara",
    "shikanoin_heizou": "Shikanoin Heizou",
    "lan_yan": "Lan Yan",
    "yunjin": "Yun Jin",
    "yaoyao": "YaoYao",
    "traveler_anemo": "Aether",
    "traveler_geo": "Aether",
    "traveler_electro": "Aether",
    "traveler_dendro": "Aether",
    "traveler_hydro": "Lumine",
    "traveler_pyro": "Lumine",
    "traveler_cryo": "Lumine",
}

ALT_SUBFOLDERS = {
    "amber": "Alternate",
    "barbara": "Summer",
    "diluc": "Flamme",
    "fischl": "Highness",
    "furina": "Funingna",
    "ganyu": "Yu",
    "jean": "Summer",
    "kaeya": "Alternate",
    "ayaka": "Fruhling",
    "keqing": "Feather",
    "kirara": "Errantry",
    "klee": "Alternate",
    "lisa": "Studentin",
    "mona": "Alternate",
    "nilou": "Fairy",
    "ningguang": "Floral",
    "rosaria": "Alternate",
    "shenhe": "Dai",
    "xingqiu": "Bamboo",
}

TARGET_TRIS_BODY = 3200   # Smooth, crisp stylized silhouette for body/hair/dress
TARGET_TRIS_FACE = 1500   # Keep anime face & eyes razor-sharp and un-distorted!


def find_char_folder(char_id):
    if char_id in FOLDER_ALIASES:
        p = os.path.join(GI_ASSETS_ROOT, FOLDER_ALIASES[char_id])
        if os.path.isdir(p):
            return p
    norm = char_id.replace("_", "").lower()
    for name in os.listdir(GI_ASSETS_ROOT):
        full = os.path.join(GI_ASSETS_ROOT, name)
        if not os.path.isdir(full):
            continue
        dn = name.replace("_", "").replace(" ", "").lower()
        if dn == norm or dn.endswith(norm) or norm.endswith(dn):
            return full
    return None


def find_fbx(folder):
    # Prefer direct folder .fbx, then 1 level deep (avoiding alternate subfolders when scanning root)
    candidates = []
    for root, dirs, files in os.walk(folder):
        rel = os.path.relpath(root, folder)
        depth = 0 if rel == "." else rel.count(os.sep) + 1
        if depth > 1:
            continue
        for f in files:
            if f.lower().endswith(".fbx"):
                candidates.append(os.path.join(root, f))
    if not candidates:
        return None
    # Prefer non-weapon / avatar / merge fbx
    candidates.sort(key=lambda p: (
        0 if "avatar_" in os.path.basename(p).lower() else 1,
        0 if "merge" in os.path.basename(p).lower() else 1,
        len(os.path.basename(p))
    ))
    return candidates[0]


def find_diffuse(folder, token, fallback_folder=None):
    def search(d):
        if not d or not os.path.isdir(d):
            return None
        matches = []
        for root, dirs, files in os.walk(d):
            rel = os.path.relpath(root, d)
            if rel != "." and rel.count(os.sep) >= 2:
                continue
            for f in files:
                fl = f.lower()
                if fl.endswith(".png") and token in fl and "lightmap" not in fl and "normal" not in fl and "shadow" not in fl and "ramp" not in fl:
                    matches.append(os.path.join(root, f))
        if not matches:
            return None
        # Prefer exact _diffuse.png and non-effect
        matches.sort(key=lambda p: (
            0 if "effect" not in os.path.basename(p).lower() else 1,
            0 if "diffuse" in os.path.basename(p).lower() else 1,
            len(os.path.basename(p))
        ))
        return matches[0]

    res = search(folder)
    if res is None and fallback_folder and fallback_folder != folder:
        res = search(fallback_folder)
    return res


def build_2x2_atlas(folder, fallback_folder, out_png_path):
    """
    Packs the character's official Genshin diffuse PNGs into a 512x512 2x2 atlas,
    STRIPPING Genshin's Unity emission alpha channel (A=255) so full RGB textures render crisply!
    Quadrants (in OpenGL / Minecraft V-down coordinates vs Blender V-up):
      Top-Left     (u in 0.0..0.5, v_mc in 0.0..0.5): Face_Diffuse
      Top-Right    (u in 0.5..1.0, v_mc in 0.0..0.5): Hair_Diffuse
      Bottom-Left  (u in 0.0..0.5, v_mc in 0.5..1.0): Body_Diffuse
      Bottom-Right (u in 0.5..1.0, v_mc in 0.5..1.0): Dress_Diffuse (or EffectHair / Body fallback)
    """
    face_p = find_diffuse(folder, "face_diffuse", fallback_folder)
    hair_p = find_diffuse(folder, "hair_diffuse", fallback_folder)
    body_p = find_diffuse(folder, "body_diffuse", fallback_folder)
    dress_p = find_diffuse(folder, "dress_diffuse", fallback_folder) or find_diffuse(folder, "effecthair_diffuse", fallback_folder) or body_p

    # Fallback if a folder uses different naming (e.g. "body.png")
    if not body_p:
        body_p = find_diffuse(folder, "body", fallback_folder)
    if not hair_p:
        hair_p = find_diffuse(folder, "hair", fallback_folder) or body_p
    if not face_p:
        face_p = find_diffuse(folder, "face", fallback_folder) or body_p
    if not dress_p:
        dress_p = body_p or hair_p

    if not body_p and not hair_p:
        return False

    Q = 256
    W = Q * 2
    # Blender Image pixels are bottom-to-top RGBA floats [0..1]
    atlas = bpy.data.images.new("atlas_tmp", width=W, height=W, alpha=True)
    # Initialize opaque neutral
    atlas_px = [0.5, 0.5, 0.5, 1.0] * (W * W)

    # In Blender image space (y=0 is BOTTOM of PNG, y=W-1 is TOP of PNG):
    #   Minecraft v=0..0.5 (TOP of PNG)    -> Blender y in [Q .. 2Q)
    #   Minecraft v=0.5..1.0 (BOTTOM of PNG)-> Blender y in [0 .. Q)
    slots = [
        (face_p,  0, Q),  # Top-Left: Face
        (hair_p,  Q, Q),  # Top-Right: Hair
        (body_p,  0, 0),  # Bottom-Left: Body
        (dress_p, Q, 0),  # Bottom-Right: Dress
    ]

    for path, ox, oy in slots:
        if not path or not os.path.isfile(path):
            continue
        img = bpy.data.images.load(path, check_existing=False)
        img.scale(Q, Q)
        src = list(img.pixels)
        for row in range(Q):
            src_row_start = row * Q * 4
            dst_row_start = ((oy + row) * W + ox) * 4
            for col in range(Q):
                si = src_row_start + col * 4
                di = dst_row_start + col * 4
                atlas_px[di]     = src[si]
                atlas_px[di + 1] = src[si + 1]
                atlas_px[di + 2] = src[si + 2]
                atlas_px[di + 3] = 1.0  # Strip Genshin emission alpha -> full opaque diffuse!
        bpy.data.images.remove(img)

    atlas.pixels.foreach_set(atlas_px)
    atlas.filepath_raw = out_png_path
    atlas.file_format = 'PNG'
    atlas.save()
    bpy.data.images.remove(atlas)
    return True


def classify_bone_to_limb(arm_data, bone_name):
    """Walks the armature bone parent chain to map any Genshin bone to one of the 6 Minecraft limbs."""
    b = arm_data.bones.get(bone_name)
    visited = set()
    while b is not None and b.name not in visited:
        visited.add(b.name)
        nl = b.name.lower()
        if "head" in nl or "neck" in nl or "hair" in nl or "eye" in nl or "brow" in nl or "tooth" in nl or "ear" in nl or "hat" in nl:
            return LIMB_HEAD
        if ("upperarm" in nl or "forearm" in nl or "hand" in nl or "finger" in nl or "armtwist" in nl or "sleeve" in nl):
            if " l " in nl or "_l" in nl or "l_" in nl or nl.endswith(" l"):
                return LIMB_LEFT_ARM
            if " r " in nl or "_r" in nl or "r_" in nl or nl.endswith(" r"):
                return LIMB_RIGHT_ARM
        if ("thigh" in nl or "calf" in nl or "foot" in nl or "toe" in nl or "leg" in nl):
            if " l " in nl or "_l" in nl or "l_" in nl or nl.endswith(" l"):
                return LIMB_LEFT_LEG
            if " r " in nl or "_r" in nl or "r_" in nl or nl.endswith(" r"):
                return LIMB_RIGHT_LEG
        b = b.parent
    # Name fallback if bone isn't in armature
    nl = bone_name.lower()
    if "head" in nl or "hair" in nl or "eye" in nl or "neck" in nl:
        return LIMB_HEAD
    if "upperarm" in nl or "forearm" in nl or "hand" in nl:
        return LIMB_LEFT_ARM if (" l" in nl or "_l" in nl) else LIMB_RIGHT_ARM
    if "thigh" in nl or "calf" in nl or "foot" in nl:
        return LIMB_LEFT_LEG if (" l" in nl or "_l" in nl) else LIMB_RIGHT_LEG
    return LIMB_BODY


def material_quadrant(mat_name, obj_name):
    """Returns (u_offset, v_mc_offset) for the 2x2 atlas based on material & mesh name."""
    ml = (mat_name or "").lower()
    ol = (obj_name or "").lower()
    if "face" in ml or ol in ("face", "brow", "face_eye"):
        return (0.0, 0.0)   # Top-Left: Face
    if "hair" in ml:
        return (0.5, 0.0)   # Top-Right: Hair
    if "dress" in ml or "effect" in ml or "cloak" in ml:
        return (0.5, 0.5)   # Bottom-Right: Dress/Effect
    return (0.0, 0.5)       # Bottom-Left: Body


def blender_to_mc(vec, feet_z, scale):
    """
    Pure right-handed +90deg X rotation from Blender (+X=Left, -Y=Fwd, +Z=Up)
    to Minecraft PlayerModel space (+X=Left, +Y=Down with feet at y=+1.50, -Z=Fwd).
    """
    return Vector((
        vec.x * scale,
        (feet_z - vec.z) * scale + 1.50,
        vec.y * scale
    ))


def blender_norm_to_mc(n):
    v = Vector((n.x, -n.z, n.y))
    if v.length > 1e-6:
        v.normalize()
    else:
        v = Vector((0.0, -1.0, 0.0))
    return v


def find_bone_world_pos(arm_obj, candidates):
    mw = arm_obj.matrix_world
    for cand in candidates:
        b = arm_obj.data.bones.get(cand)
        if b:
            return mw @ b.head_local
    # Substring search fallback
    for cand in candidates:
        cl = cand.lower()
        for b in arm_obj.data.bones:
            if cl in b.name.lower():
                return mw @ b.head_local
    return None


def export_character(char_id, fbx_path, tex_folder, fallback_tex_folder, out_key, render_preview=False):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bpy.ops.import_scene.fbx(filepath=fbx_path)

    arm_objs = [o for o in bpy.data.objects if o.type == 'ARMATURE']
    if not arm_objs:
        print(f"SKIP {out_key}: no armature in {fbx_path}")
        return False
    arm_obj = arm_objs[0]

    # Collect visible character meshes (skip AO_* ambient occlusion capsules, EffectMesh, EyeStar, Face_Eye wink strips!)
    keep_meshes = []
    for o in bpy.data.objects:
        if o.type != 'MESH':
            continue
        nl = o.name.lower()
        if nl.startswith("ao_") or "collider" in nl or "effectmesh" in nl or "eyestar" in nl or "weapon" in nl or "face_eye" in nl or "shadow" in nl or "outline" in nl:
            continue
        if len(o.data.polygons) == 0:
            continue
        keep_meshes.append(o)

    if not keep_meshes:
        print(f"SKIP {out_key}: no valid meshes")
        return False

    # Build 2x2 diffuse atlas PNG first
    os.makedirs(OUT_MODELS_DIR, exist_ok=True)
    os.makedirs(OUT_TEX_DIR, exist_ok=True)
    atlas_png = os.path.join(OUT_TEX_DIR, f"{out_key}.png")
    if not build_2x2_atlas(tex_folder, fallback_tex_folder, atlas_png):
        print(f"SKIP {out_key}: could not build atlas")
        return False

    # Measure full model bounds in Blender world space
    min_z = 1e9
    max_z = -1e9
    for o in keep_meshes:
        mw = o.matrix_world
        for v in o.data.vertices:
            wz = (mw @ v.co).z
            if wz < min_z: min_z = wz
            if wz > max_z: max_z = wz

    raw_height = max(1e-5, max_z - min_z)
    # Authentic Genshin relative proportions normalized to Minecraft (~1.80 blocks = tall/medium player height)!
    # Detect official Genshin body class from fbx path/name: Loli ~1.44b, Girl/Boy ~1.72b, Lady/Male ~1.88b!
    fl = fbx_path.lower()
    if "loli" in fl:
        target_height = 1.44
    elif "lady" in fl or "male" in fl:
        target_height = 1.88
    else:
        target_height = 1.72
    scale = target_height / raw_height
    feet_z = min_z

    # Smoothly lower the Blender Armature arms in the frontal X-Z plane ONLY (pure Y-axis roll)
    # from Genshin's ~42deg A-pose down to a clean ~18deg relaxed standing pose!
    # Pure frontal-plane roll guarantees zero backward twist and zero clipping into coats/dresses.
    def pose_arm_down(sh_candidates, el_candidates, sign_x):
        sh_pb = None
        for cand in sh_candidates:
            sh_pb = arm_obj.pose.bones.get(cand)
            if sh_pb:
                break
        if not sh_pb:
            return
        mw_arm = arm_obj.matrix_world
        sh_w = mw_arm @ sh_pb.bone.head_local
        el_w = find_bone_world_pos(arm_obj, el_candidates)
        if el_w is None:
            el_w = mw_arm @ sh_pb.bone.tail_local
        cur_dir = (el_w - sh_w)
        if cur_dir.length < 1e-5:
            return
        cur_dir.normalize()
        # Angle of upper arm outward from straight-down (-Z) in the X-Z plane
        cur_out_angle = math.atan2(cur_dir.x * sign_x, -cur_dir.z)
        target_out_angle = math.radians(19.0)  # Clean 19deg clearance around coats, skirts & robes!
        delta = cur_out_angle - target_out_angle
        if delta <= math.radians(2.0):
            return
        # Clamp rotation to gentle range so sleeves never bunch up
        delta = min(delta, math.radians(38.0))
        # Rotate around world +Y: for +X (left arm) lowering toward -Z is +Y rotation (+delta);
        # for -X (right arm) lowering toward -Z is -Y rotation (-delta).
        q_world = Quaternion((0.0, 1.0, 0.0), sign_x * delta)
        bone_world_rot = (mw_arm @ sh_pb.bone.matrix_local).to_3x3().normalized().to_quaternion()
        q_local = bone_world_rot.inverted() @ q_world @ bone_world_rot
        sh_pb.rotation_mode = 'QUATERNION'
        sh_pb.rotation_quaternion = q_local

    pose_arm_down(["Bip001 L UpperArm", "L UpperArm"], ["Bip001 L Forearm", "L Forearm"], +1.0)
    pose_arm_down(["Bip001 R UpperArm", "R UpperArm"], ["Bip001 R Forearm", "R Forearm"], -1.0)
    bpy.context.view_layer.update()

    # Re-read posed bone world positions for exact limb pivots in Minecraft space
    def find_posed_bone_world_pos(candidates, fallback):
        mw_arm = arm_obj.matrix_world
        for cand in candidates:
            pb = arm_obj.pose.bones.get(cand)
            if pb:
                return mw_arm @ pb.head
        return fallback

    b_head = find_posed_bone_world_pos(["Bip001 Head", "Head"], Vector((0, 0, min_z + raw_height * 0.78)))
    b_l_sh = find_posed_bone_world_pos(["Bip001 L UpperArm", "L UpperArm"], Vector((raw_height * 0.10, 0, min_z + raw_height * 0.72)))
    b_r_sh = find_posed_bone_world_pos(["Bip001 R UpperArm", "R UpperArm"], Vector((-raw_height * 0.10, 0, min_z + raw_height * 0.72)))
    b_l_hip = find_posed_bone_world_pos(["Bip001 L Thigh", "L Thigh"], Vector((raw_height * 0.06, 0, min_z + raw_height * 0.50)))
    b_r_hip = find_posed_bone_world_pos(["Bip001 R Thigh", "R Thigh"], Vector((-raw_height * 0.06, 0, min_z + raw_height * 0.50)))

    mc_pivots = [
        blender_to_mc(b_head, feet_z, scale),    # LIMB_HEAD
        Vector((0.0, 0.0, 0.0)),                 # LIMB_BODY (rendered directly in entity/body origin!)
        blender_to_mc(b_r_sh, feet_z, scale),    # LIMB_RIGHT_ARM
        blender_to_mc(b_l_sh, feet_z, scale),    # LIMB_LEFT_ARM
        blender_to_mc(b_r_hip, feet_z, scale),   # LIMB_RIGHT_LEG
        blender_to_mc(b_l_hip, feet_z, scale),   # LIMB_LEFT_LEG
    ]

    # Decimate each mesh cleanly AFTER smooth armature posing while preserving UVs, materials, and vertex groups!
    limb_tris = [[] for _ in range(6)]
    bone_limb_cache = {}

    for o in keep_meshes:
        nl = o.name.lower()
        is_face_mesh = nl in ("face", "brow")
        target_tris = TARGET_TRIS_FACE if is_face_mesh else TARGET_TRIS_BODY

        # Smooth shading so legs/face/clothes get smooth normals instead of faceted flat wedges!
        for p in o.data.polygons:
            p.use_smooth = True

        # Estimate current tri count
        cur_tris = sum(max(1, len(p.vertices) - 2) for p in o.data.polygons)
        if cur_tris > target_tris:
            ratio = max(0.05, min(1.0, target_tris / float(cur_tris)))
            mod = o.modifiers.new(name="DecimateExport", type='DECIMATE')
            mod.decimate_type = 'COLLAPSE'
            mod.ratio = ratio
            mod.use_collapse_triangulate = True

        deps = bpy.context.evaluated_depsgraph_get()
        eval_obj = o.evaluated_get(deps)
        eval_mesh = eval_obj.to_mesh()
        eval_mesh.calc_normals_split()

        uv_layer = eval_mesh.uv_layers.active.data if eval_mesh.uv_layers.active else None
        mw = o.matrix_world
        norm_mat = mw.to_3x3().inverted().transposed()

        # Precompute dominant limb index for every vertex
        vg_names = [vg.name for vg in eval_obj.vertex_groups]
        vert_limb = [LIMB_HEAD if is_face_mesh else LIMB_BODY] * len(eval_mesh.vertices)
        if not is_face_mesh and vg_names:
            for vi, v in enumerate(eval_mesh.vertices):
                best_w = -1.0
                best_limb = LIMB_BODY
                for g in v.groups:
                    if g.group < len(vg_names) and g.weight > best_w:
                        best_w = g.weight
                        bn = vg_names[g.group]
                        if bn not in bone_limb_cache:
                            bone_limb_cache[bn] = classify_bone_to_limb(arm_obj.data, bn)
                        best_limb = bone_limb_cache[bn]
                vert_limb[vi] = best_limb

        # Extract triangles (already smoothly posed by Armature!)
        mats = eval_mesh.materials
        for poly in eval_mesh.polygons:
            n_verts = len(poly.loop_indices)
            if n_verts < 3:
                continue
            mat_name = mats[poly.material_index].name if (poly.material_index < len(mats) and mats[poly.material_index]) else ""
            u_off, v_off = material_quadrant(mat_name, o.name)

            # Determine polygon limb by majority vote of its vertices
            counts = {}
            for li in poly.loop_indices:
                lb = vert_limb[eval_mesh.loops[li].vertex_index]
                counts[lb] = counts.get(lb, 0) + 1
            poly_limb = max(counts.items(), key=lambda kv: kv[1])[0]
            piv = mc_pivots[poly_limb]

            def make_vert(loop_idx):
                lp = eval_mesh.loops[loop_idx]
                vco = mw @ eval_mesh.vertices[lp.vertex_index].co
                p_mc = blender_to_mc(vco, feet_z, scale) - piv
                n_w = (norm_mat @ lp.normal).normalized()
                n_mc = blender_norm_to_mc(n_w)
                if uv_layer:
                    uv = uv_layer[loop_idx].uv
                    # Wrap UV cleanly into [0..1] and convert Blender V-up to Minecraft V-down
                    u_raw = uv.x % 1.0
                    v_raw = 1.0 - (uv.y % 1.0)
                    # Inset slightly (0.002) to avoid atlas quadrant bleeding at mip edges!
                    u_atl = u_off + (0.002 + u_raw * 0.496)
                    v_atl = v_off + (0.002 + v_raw * 0.496)
                else:
                    u_atl, v_atl = u_off + 0.25, v_off + 0.25
                return (p_mc.x, p_mc.y, p_mc.z, n_mc.x, n_mc.y, n_mc.z, u_atl, v_atl)

            l0 = poly.loop_indices[0]
            v0 = make_vert(l0)
            for k in range(1, n_verts - 1):
                v1 = make_vert(poly.loop_indices[k])
                v2 = make_vert(poly.loop_indices[k + 1])
                limb_tris[poly_limb].append((v0, v1, v2))

        eval_obj.to_mesh_clear()

    total_tris = sum(len(t) for t in limb_tris)
    if total_tris < 50:
        print(f"SKIP {out_key}: too few tris ({total_tris})")
        return False

    # Write compact gzipped binary .gcmodel!
    buf = bytearray()
    buf.extend(b"GCM1")
    buf.extend(struct.pack(">f", float(target_height)))
    for li in range(6):
        piv = mc_pivots[li]
        tris = limb_tris[li]
        buf.extend(struct.pack(">fffI", float(piv.x), float(piv.y), float(piv.z), len(tris)))
        for (v0, v1, v2) in tris:
            for (px, py, pz, nx, ny, nz, u, v) in (v0, v1, v2):
                sx = max(-32767, min(32767, int(round(px * 4096.0))))
                sy = max(-32767, min(32767, int(round(py * 4096.0))))
                sz = max(-32767, min(32767, int(round(pz * 4096.0))))
                bnx = max(-127, min(127, int(round(nx * 127.0))))
                bny = max(-127, min(127, int(round(ny * 127.0))))
                bnz = max(-127, min(127, int(round(nz * 127.0))))
                su = max(0, min(65535, int(round(u * 65535.0))))
                sv = max(0, min(65535, int(round(v * 65535.0))))
                buf.extend(struct.pack(">hhhbbbHH", sx, sy, sz, bnx, bny, bnz, su, sv))

    out_model_path = os.path.join(OUT_MODELS_DIR, f"{out_key}.gcmodel")
    compressed = gzip.compress(bytes(buf), compresslevel=6)
    with open(out_model_path, "wb") as f:
        f.write(compressed)

    counts_str = "/".join(str(len(t)) for t in limb_tris)
    print(f"EXPORTED {out_key}: tris={total_tris} ({counts_str}) size={len(compressed)//1024}KB h={target_height:.2f}")

    if render_preview:
        render_exported_preview(out_key, limb_tris, mc_pivots, atlas_png)

    return True


def render_exported_preview(out_key, limb_tris, mc_pivots, atlas_png):
    """Renders a quick 320x320 Workbench preview straight from the exported 6-limb .gcmodel data!"""
    os.makedirs(PREVIEW_DIR, exist_ok=True)
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.engine = 'BLENDER_WORKBENCH'
    scene.display.shading.light = 'STUDIO'
    scene.display.shading.color_type = 'TEXTURE'
    scene.render.resolution_x = 320
    scene.render.resolution_y = 320
    scene.render.film_transparent = True

    mat = bpy.data.materials.new("PreviewMat")
    mat.use_nodes = True
    nt = mat.node_tree
    bsdf = nt.nodes.get("Principled BSDF")
    tex = nt.nodes.new("ShaderNodeTexImage")
    tex.image = bpy.data.images.load(atlas_png)
    nt.links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])

    verts = []
    faces = []
    uvs = []
    for li in range(6):
        piv = mc_pivots[li]
        for (v0, v1, v2) in limb_tris[li]:
            base_idx = len(verts)
            for (px, py, pz, nx, ny, nz, u, v) in (v0, v1, v2):
                # Convert Minecraft space back to Blender preview space (+X, +Z=up, -Y=fwd)
                mx, my, mz = piv.x + px, piv.y + py, piv.z + pz
                verts.append((mx, mz, 1.50 - my))
                uvs.append((u, 1.0 - v))
            faces.append((base_idx, base_idx + 1, base_idx + 2))

    me = bpy.data.meshes.new(f"Prev_{out_key}")
    me.from_pydata(verts, [], faces)
    uv_l = me.uv_layers.new(name="UVMap")
    for idx, loop in enumerate(me.loops):
        uv_l.data[idx].uv = uvs[loop.vertex_index]
    me.materials.append(mat)
    obj = bpy.data.objects.new(f"Prev_{out_key}", me)
    scene.collection.objects.link(obj)

    cam_data = bpy.data.cameras.new("Cam")
    cam_obj = bpy.data.objects.new("Cam", cam_data)
    scene.collection.objects.link(cam_obj)
    cam_obj.location = (0.35, -2.55, 0.96)
    direction = Vector((0.0, 0.0, 0.90)) - cam_obj.location
    cam_obj.rotation_euler = direction.to_track_quat('-Z', 'Y').to_euler()
    scene.camera = cam_obj

    out_prev = os.path.join(PREVIEW_DIR, f"preview_{out_key}.png")
    scene.render.filepath = out_prev
    bpy.ops.render.render(write_still=True)
    print(f"PREVIEW SAVED: {out_prev}")


def main():
    argv = sys.argv
    args = argv[argv.index("--") + 1:] if "--" in argv else []
    only = None
    preview = "--preview" in args
    if "--only" in args:
        idx = args.index("--only")
        if idx + 1 < len(args):
            only = [x.strip() for x in args[idx + 1].split(",")]

    skins_dir = r"D:\Genshin Minecraft\src\main\resources\assets\genshincraft\textures\skins"
    all_ids = sorted(
        f[:-4] for f in os.listdir(skins_dir)
        if f.endswith(".png") and not f.endswith("_alt.png")
    )
    if only:
        all_ids = [c for c in only]

    ok = 0
    alt_ok = 0
    for cid in all_ids:
        char_dir = find_char_folder(cid)
        if not char_dir:
            continue
        def_dir = os.path.join(char_dir, "Default") if os.path.isdir(os.path.join(char_dir, "Default")) else char_dir
        fbx = find_fbx(def_dir) or find_fbx(char_dir)
        if fbx and export_character(cid, fbx, def_dir, char_dir, cid, render_preview=preview):
            ok += 1

        if cid in ALT_SUBFOLDERS:
            alt_dir = os.path.join(char_dir, ALT_SUBFOLDERS[cid])
            if os.path.isdir(alt_dir):
                alt_fbx = find_fbx(alt_dir) or fbx
                if alt_fbx and export_character(cid, alt_fbx, alt_dir, def_dir, f"{cid}_alt", render_preview=preview):
                    alt_ok += 1

    print(f"=== 3D EXPORT COMPLETE: default={ok}, alt={alt_ok} ===")


if __name__ == "__main__":
    main()
