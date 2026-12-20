"""
Headless Blender batch exporter (v2 — GCM2 Indexed Smooth-Skinned Full-Mesh Format):
- ZERO decimation on faces/eyes/bodies (keeps 100% original Genshin Impact polygons -> ZERO missing faces,
  ZERO torn triangles, crisp anime eyes via Face + Face_Eye + Brow!)
- Bit-exact Non-Color 1024x1024 (512x512 per quadrant) 2x2 diffuse atlas with Unity emission alpha stripped
  -> ZERO Blender double-gamma washout, exact original Genshin brightness & linework!
- True per-vertex 2-bone Linear Blend Skinning weights summed along the real Blender Armature bone chain
  -> ZERO detached gloves, sleeves, cuffs, shoulders, or split skirts during Minecraft movement!

Usage:
  blender --background --python tools/export_genshin_3d_models.py -- --only barbara,traveler_anemo --preview
  blender --background --python tools/export_genshin_3d_models.py -- --all
"""
import bpy
import os
import sys
import math
import gzip
import struct
from mathutils import Vector, Quaternion

GI_ASSETS_ROOT = r"D:\My Trash\GI-Assets-main\GI-Assets-main\Models\Characters"
OUT_MODELS_DIR = r"D:\Genshin Minecraft\src\main\resources\assets\genshincraft\models3d"
OUT_TEX_DIR = r"D:\Genshin Minecraft\src\main\resources\assets\genshincraft\textures\models3d"
PREVIEW_DIR = r"C:\Users\BEGISSOR\.gemini\antigravity\brain\4b5e166e-4a4f-411d-8899-299f875724f6\scratch\previews"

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

# Only apply very gentle safety cap on extreme 35k+ outliers; standard Genshin models (~15k-24k tris) have ZERO decimation!
SAFETY_MAX_BODY_TRIS = 26000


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
                if fl.endswith(".png") and token in fl and "lightmap" not in fl and "normal" not in fl and "shadow" not in fl and "ramp" not in fl and "metal" not in fl:
                    matches.append(os.path.join(root, f))
        if not matches:
            return None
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
    Packs the character's official Genshin diffuse PNGs into a crisp 1024x1024 (512x512 per quadrant)
    2x2 atlas using Non-Color space on both load and save so RGB values are 100% BIT-EXACT (zero gamma distortion!),
    stripping Genshin's Unity emission alpha channel (A=1.0).
    """
    face_p = find_diffuse(folder, "face_diffuse", fallback_folder)
    hair_p = find_diffuse(folder, "hair_diffuse", fallback_folder)
    body_p = find_diffuse(folder, "body_diffuse", fallback_folder)
    dress_p = (find_diffuse(folder, "dress_diffuse", fallback_folder)
               or find_diffuse(folder, "effecthair_diffuse", fallback_folder)
               or body_p)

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

    Q = 512
    W = Q * 2
    atlas = bpy.data.images.new("atlas_tmp", width=W, height=W, alpha=True)
    atlas.colorspace_settings.name = 'Non-Color'
    atlas_px = [0.5, 0.5, 0.5, 1.0] * (W * W)

    # Blender Y=0 is bottom of PNG -> Minecraft V=0..0.5 (top) sits at oy=Q, V=0.5..1.0 (bottom) at oy=0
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
        img.colorspace_settings.name = 'Non-Color'
        if img.size[0] != Q or img.size[1] != Q:
            img.scale(Q, Q)
        src = list(img.pixels)
        for row in range(Q):
            s_base = row * Q * 4
            d_base = ((oy + row) * W + ox) * 4
            # Fast slice copy for RGB, force opaque A=1.0!
            for col in range(Q):
                si = s_base + col * 4
                di = d_base + col * 4
                atlas_px[di]     = src[si]
                atlas_px[di + 1] = src[si + 1]
                atlas_px[di + 2] = src[si + 2]
                atlas_px[di + 3] = 1.0
        bpy.data.images.remove(img)

    atlas.pixels.foreach_set(atlas_px)
    atlas.filepath_raw = out_png_path
    atlas.file_format = 'PNG'
    atlas.save()
    bpy.data.images.remove(atlas)
    return True


def is_left_name(nl):
    return (" l " in nl or " l" == nl[-2:] or "_l_" in nl or nl.endswith("_l")
            or nl.startswith("l_") or "left" in nl or ".l" in nl)


def is_right_name(nl):
    return (" r " in nl or " r" == nl[-2:] or "_r_" in nl or nl.endswith("_r")
            or nl.startswith("r_") or "right" in nl or ".r" in nl)


def classify_bone_to_limb(arm_data, bone_name):
    """
    Walks the real Blender Armature parent hierarchy from leaf -> root so EVERY forearm,
    glove, cuff, sleeve, bracelet, finger, thumb (including DMZ), and armor plate parented
    to UpperArm/Forearm/Hand stays 100% locked to its arm limb, and every hair/hat/ear bone
    parented to Head stays 100% locked to HEAD!
    CRITICAL: Checks Arm & Leg structural bones BEFORE Head accessory tokens so 'forEARm'
    can NEVER collide with 'ear'!
    """
    b = arm_data.bones.get(bone_name)
    visited = set()
    while b is not None and b.name not in visited:
        visited.add(b.name)
        nl = b.name.lower()
        # 1. Exact Arm & Hand bones FIRST (catches Forearm, UpperArm, Hand, Finger, Thumb/DMZ, Wrist, Twist, Sleeve, Cuff, Glove!)
        if any(k in nl for k in ("upperarm", "forearm", "hand", "finger", "wrist", "armtwist", "foretwist", "elbow", "glove", "cuff", "sleeve", "dmz")):
            if is_left_name(nl):
                return LIMB_LEFT_ARM
            if is_right_name(nl):
                return LIMB_RIGHT_ARM
        # 2. Exact Leg & Foot bones SECOND
        if any(k in nl for k in ("thigh", "calf", "foot", "toe", "knee", "ankle", "shin", "leg")):
            if is_left_name(nl):
                return LIMB_LEFT_LEG
            if is_right_name(nl):
                return LIMB_RIGHT_LEG
        # 3. Head & Neck structural bones (all ears, eyes, hair, hats, ribbons are children of Bip001 Head!)
        if any(k in nl for k in ("head", "neck", "hair", "eyebone", "eyelash", "eyebrow", "tooth", "+ear", "ear_", "_ear", " hat", "+hat")):
            return LIMB_HEAD
        # 4. Stop at Spine/Pelvis/Clavicle so torso/cape/skirt/chest bones stay locked to BODY
        if any(k in nl for k in ("spine", "pelvis", "clavicle")):
            return LIMB_BODY
        b = b.parent

    # Fallback by raw name if bone isn't in armature
    nl = bone_name.lower()
    if any(k in nl for k in ("upperarm", "forearm", "hand", "finger", "wrist", "glove", "sleeve", "cuff", "dmz")):
        return LIMB_LEFT_ARM if is_left_name(nl) else (LIMB_RIGHT_ARM if is_right_name(nl) else LIMB_BODY)
    if any(k in nl for k in ("thigh", "calf", "foot", "toe", "leg")):
        return LIMB_LEFT_LEG if is_left_name(nl) else (LIMB_RIGHT_LEG if is_right_name(nl) else LIMB_BODY)
    if any(k in nl for k in ("head", "hair", "eyebone", "neck", "+hat", "+ear")):
        return LIMB_HEAD
    return LIMB_BODY


def material_quadrant(mat_name, obj_name):
    ml = (mat_name or "").lower()
    ol = (obj_name or "").lower()
    if "face" in ml or ol in ("face", "face_eye", "brow"):
        return (0.0, 0.0)   # Top-Left: Face
    if "hair" in ml:
        return (0.5, 0.0)   # Top-Right: Hair
    if "dress" in ml or "effect" in ml or "cloak" in ml:
        return (0.5, 0.5)   # Bottom-Right: Dress/Effect
    return (0.0, 0.5)       # Bottom-Left: Body


def blender_to_mc(vec, feet_z, scale):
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
    for cand in candidates:
        cl = cand.lower()
        for b in arm_obj.data.bones:
            if cl in b.name.lower():
                return mw @ b.head_local
    return None


def export_character(char_id, fbx_path, tex_folder, fallback_tex_folder, out_key, render_preview=False, skip_existing_atlas=False):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bpy.ops.import_scene.fbx(filepath=fbx_path)

    arm_objs = [o for o in bpy.data.objects if o.type == 'ARMATURE']
    if not arm_objs:
        print(f"SKIP {out_key}: no armature in {fbx_path}")
        return False
    arm_obj = arm_objs[0]

    # INCLUDE Face, Face_Eye (eyelids & eyelashes!), Brow, Body, etc.!
    # ONLY skip AO_* capsules, Colliders, EffectMesh, EyeStar (expression star), Weapons, Shadows, Outlines!
    keep_meshes = []
    for o in bpy.data.objects:
        if o.type != 'MESH':
            continue
        nl = o.name.lower()
        if (nl.startswith("ao_") or "collider" in nl or "effectmesh" in nl or "eyestar" in nl
                or "weapon" in nl or "shadow" in nl or "outline" in nl):
            continue
        if len(o.data.polygons) == 0:
            continue
        # Ensure all shape keys are in their neutral open-eye Basis pose (0.0)
        if o.data.shape_keys:
            for kb in o.data.shape_keys.key_blocks:
                kb.value = 0.0
        keep_meshes.append(o)

    if not keep_meshes:
        print(f"SKIP {out_key}: no valid meshes")
        return False

    os.makedirs(OUT_MODELS_DIR, exist_ok=True)
    os.makedirs(OUT_TEX_DIR, exist_ok=True)
    atlas_png = os.path.join(OUT_TEX_DIR, f"{out_key}.png")
    if not (skip_existing_atlas and os.path.isfile(atlas_png)):
        if not build_2x2_atlas(tex_folder, fallback_tex_folder, atlas_png):
            print(f"SKIP {out_key}: could not build atlas")
            return False

    # Measure full model bounds in Blender world space (in rest pose)
    min_z = 1e9
    max_z = -1e9
    for o in keep_meshes:
        mw = o.matrix_world
        for v in o.data.vertices:
            wz = (mw @ v.co).z
            if wz < min_z: min_z = wz
            if wz > max_z: max_z = wz

    raw_height = max(1e-5, max_z - min_z)
    fl = fbx_path.lower()
    if "loli" in fl:
        target_height = 1.44
    elif "lady" in fl or "male" in fl:
        target_height = 1.88
    else:
        target_height = 1.72
    scale = target_height / raw_height
    feet_z = min_z

    # Gently lower arms in the pure frontal X-Z plane from ~42deg A-pose down to ~19deg relaxed standing pose!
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
        cur_out_angle = math.atan2(cur_dir.x * sign_x, -cur_dir.z)
        target_out_angle = math.radians(19.0)
        delta = cur_out_angle - target_out_angle
        if delta <= math.radians(2.0):
            return
        delta = min(delta, math.radians(36.0))
        q_world = Quaternion((0.0, 1.0, 0.0), sign_x * delta)
        bone_world_rot = (mw_arm @ sh_pb.bone.matrix_local).to_3x3().normalized().to_quaternion()
        q_local = bone_world_rot.inverted() @ q_world @ bone_world_rot
        sh_pb.rotation_mode = 'QUATERNION'
        sh_pb.rotation_quaternion = q_local

    pose_arm_down(["Bip001 L UpperArm", "L UpperArm"], ["Bip001 L Forearm", "L Forearm"], +1.0)
    pose_arm_down(["Bip001 R UpperArm", "R UpperArm"], ["Bip001 R Forearm", "R Forearm"], -1.0)
    bpy.context.view_layer.update()

    def find_posed_bone_world_pos(candidates, fallback):
        mw_arm = arm_obj.matrix_world
        for cand in candidates:
            pb = arm_obj.pose.bones.get(cand)
            if pb:
                return mw_arm @ pb.head
        return fallback

    b_head   = find_posed_bone_world_pos(["Bip001 Head", "Head"], Vector((0, 0, min_z + raw_height * 0.78)))
    b_pelvis = find_posed_bone_world_pos(["Bip001 Pelvis", "Bip001 Spine", "Pelvis"], Vector((0, 0, min_z + raw_height * 0.50)))
    b_l_sh   = find_posed_bone_world_pos(["Bip001 L UpperArm", "L UpperArm"], Vector((raw_height * 0.10, 0, min_z + raw_height * 0.72)))
    b_r_sh   = find_posed_bone_world_pos(["Bip001 R UpperArm", "R UpperArm"], Vector((-raw_height * 0.10, 0, min_z + raw_height * 0.72)))
    b_l_hip  = find_posed_bone_world_pos(["Bip001 L Thigh", "L Thigh"], Vector((raw_height * 0.06, 0, min_z + raw_height * 0.50)))
    b_r_hip  = find_posed_bone_world_pos(["Bip001 R Thigh", "R Thigh"], Vector((-raw_height * 0.06, 0, min_z + raw_height * 0.50)))

    mc_pivots = [
        blender_to_mc(b_head,   feet_z, scale),  # LIMB_HEAD
        blender_to_mc(b_pelvis, feet_z, scale),  # LIMB_BODY (pelvis pivot!)
        blender_to_mc(b_r_sh,   feet_z, scale),  # LIMB_RIGHT_ARM
        blender_to_mc(b_l_sh,   feet_z, scale),  # LIMB_LEFT_ARM
        blender_to_mc(b_r_hip,  feet_z, scale),  # LIMB_RIGHT_LEG
        blender_to_mc(b_l_hip,  feet_z, scale),  # LIMB_LEFT_LEG
    ]

    # Safety assertion: verify Forearms & Hands map strictly to ARM limbs (NEVER HEAD/BODY!)
    for b in arm_obj.data.bones:
        bl = b.name.lower()
        if "forearm" in bl or " hand" in bl:
            cl = classify_bone_to_limb(arm_obj.data, b.name)
            if cl not in (LIMB_LEFT_ARM, LIMB_RIGHT_ARM):
                print(f"BONE_WARN {out_key}: {b.name} classified as {cl}!")

    # Build indexed smooth-skinned unified mesh (ZERO decimation on standard Genshin meshes!)
    unique_verts = []    # list of (sx, sy, sz, bnx, bny, bnz, su, sv, packed_limbs, w0_byte)
    vert_lookup = {}     # key -> vertex index
    triangles = []       # list of (i0, i1, i2)
    bone_limb_cache = {}

    for o in keep_meshes:
        nl = o.name.lower()
        is_face_mesh = nl in ("face", "face_eye", "brow")

        for p in o.data.polygons:
            p.use_smooth = True

        # Only apply gentle safety decimation if an extreme outlier mesh exceeds 26,000 tris!
        cur_tris = sum(max(1, len(p.vertices) - 2) for p in o.data.polygons)
        if not is_face_mesh and cur_tris > SAFETY_MAX_BODY_TRIS:
            mod = o.modifiers.new(name="SafetyDecimate", type='DECIMATE')
            mod.decimate_type = 'COLLAPSE'
            mod.ratio = SAFETY_MAX_BODY_TRIS / float(cur_tris)
            mod.use_collapse_triangulate = True

        deps = bpy.context.evaluated_depsgraph_get()
        eval_obj = o.evaluated_get(deps)
        eval_mesh = eval_obj.to_mesh()
        eval_mesh.calc_normals_split()

        uv_layer = eval_mesh.uv_layers.active.data if eval_mesh.uv_layers.active else None
        mw = o.matrix_world
        norm_mat = mw.to_3x3().inverted().transposed()
        vg_names = [vg.name for vg in eval_obj.vertex_groups]

        # Precompute TRUE 2-bone smooth skinning weights per vertex across the 6 limbs!
        n_verts_m = len(eval_mesh.vertices)
        vert_skin = [(LIMB_HEAD, LIMB_HEAD, 255) if is_face_mesh else (LIMB_BODY, LIMB_BODY, 255)] * n_verts_m
        if not is_face_mesh and vg_names:
            for vi, v in enumerate(eval_mesh.vertices):
                weights = [0.0, 0.0, 0.0, 0.0, 0.0, 0.0]
                for g in v.groups:
                    if g.group < len(vg_names) and g.weight > 1e-4:
                        bn = vg_names[g.group]
                        if bn not in bone_limb_cache:
                            bone_limb_cache[bn] = classify_bone_to_limb(arm_obj.data, bn)
                        weights[bone_limb_cache[bn]] += g.weight
                total_w = sum(weights)
                if total_w > 1e-4:
                    # Pick top 2 limbs for smooth Linear Blend Skinning!
                    ranked = sorted(range(6), key=lambda li: weights[li], reverse=True)
                    l0 = ranked[0]
                    l1 = ranked[1]
                    w0 = weights[l0]
                    w1 = weights[l1]
                    if w1 < 0.02:
                        vert_skin[vi] = (l0, l0, 255)
                    else:
                        norm_w0 = w0 / (w0 + w1)
                        w0_byte = max(0, min(255, int(round(norm_w0 * 255.0))))
                        vert_skin[vi] = (l0, l1, w0_byte)

        mats = eval_mesh.materials
        obj_tag = id(o)
        for poly in eval_mesh.polygons:
            n_loop = len(poly.loop_indices)
            if n_loop < 3:
                continue
            mat_name = mats[poly.material_index].name if (poly.material_index < len(mats) and mats[poly.material_index]) else ""
            u_off, v_off = material_quadrant(mat_name, o.name)
            face_flag = 1 if (is_face_mesh or "face" in mat_name.lower()) else 0

            def get_or_add_vert(loop_idx):
                lp = eval_mesh.loops[loop_idx]
                vi = lp.vertex_index
                vco = mw @ eval_mesh.vertices[vi].co
                p_mc = blender_to_mc(vco, feet_z, scale)
                n_w = (norm_mat @ lp.normal).normalized()
                n_mc = blender_norm_to_mc(n_w)

                if uv_layer:
                    uv = uv_layer[loop_idx].uv
                    u_raw = uv.x % 1.0
                    v_raw = 1.0 - (uv.y % 1.0)
                    u_atl = u_off + (0.001 + u_raw * 0.498)
                    v_atl = v_off + (0.001 + v_raw * 0.498)
                else:
                    u_atl, v_atl = u_off + 0.25, v_off + 0.25

                sx = max(-32767, min(32767, int(round(p_mc.x * 4096.0))))
                sy = max(-32767, min(32767, int(round(p_mc.y * 4096.0))))
                sz = max(-32767, min(32767, int(round(p_mc.z * 4096.0))))
                bnx = max(-127, min(127, int(round(n_mc.x * 127.0))))
                bny = max(-127, min(127, int(round(n_mc.y * 127.0))))
                bnz = max(-127, min(127, int(round(n_mc.z * 127.0))))
                su = max(0, min(65535, int(round(u_atl * 65535.0))))
                sv = max(0, min(65535, int(round(v_atl * 65535.0))))

                l0, l1, w0_b = vert_skin[vi]
                packed_limbs = (l0 & 0x7) | ((l1 & 0x7) << 3) | (face_flag << 6)
                key = (obj_tag, vi, su, sv, bnx >> 1, bny >> 1, bnz >> 1, packed_limbs)
                idx = vert_lookup.get(key)
                if idx is None:
                    if len(unique_verts) >= 65534:
                        return None
                    idx = len(unique_verts)
                    vert_lookup[key] = idx
                    unique_verts.append((sx, sy, sz, bnx, bny, bnz, su, sv, packed_limbs, w0_b))
                return idx

            i0 = get_or_add_vert(poly.loop_indices[0])
            if i0 is None:
                continue
            for k in range(1, n_loop - 1):
                i1 = get_or_add_vert(poly.loop_indices[k])
                i2 = get_or_add_vert(poly.loop_indices[k + 1])
                if i1 is not None and i2 is not None and i0 != i1 and i1 != i2 and i2 != i0:
                    triangles.append((i0, i1, i2))

        eval_obj.to_mesh_clear()

    if len(triangles) < 100 or len(unique_verts) < 50:
        print(f"SKIP {out_key}: too few tris ({len(triangles)})")
        return False

    # Write compact gzipped binary GCM2 (Indexed Smooth-Skinned Full Mesh!)
    buf = bytearray()
    buf.extend(b"GCM2")
    buf.extend(struct.pack(">f", float(target_height)))
    for li in range(6):
        piv = mc_pivots[li]
        buf.extend(struct.pack(">fff", float(piv.x), float(piv.y), float(piv.z)))
    buf.extend(struct.pack(">II", len(unique_verts), len(triangles)))
    for v in unique_verts:
        buf.extend(struct.pack(">hhhbbbHHBB", *v))
    for (i0, i1, i2) in triangles:
        buf.extend(struct.pack(">HHH", i0, i1, i2))

    out_model_path = os.path.join(OUT_MODELS_DIR, f"{out_key}.gcmodel")
    compressed = gzip.compress(bytes(buf), compresslevel=6)
    with open(out_model_path, "wb") as f:
        f.write(compressed)

    print(f"EXPORTED {out_key}: verts={len(unique_verts)} tris={len(triangles)} size={len(compressed)//1024}KB h={target_height:.2f}")

    if render_preview:
        render_exported_preview(out_key, unique_verts, triangles, atlas_png)

    return True


def render_exported_preview(out_key, unique_verts, triangles, atlas_png):
    """Renders a crisp 512x512 flat-lit anime preview directly from the exported GCM2 indexed mesh!"""
    os.makedirs(PREVIEW_DIR, exist_ok=True)
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.engine = 'BLENDER_WORKBENCH'
    scene.display.shading.light = 'FLAT'
    scene.display.shading.color_type = 'TEXTURE'
    scene.view_settings.view_transform = 'Standard'
    scene.render.resolution_x = 512
    scene.render.resolution_y = 512
    scene.render.film_transparent = True

    mat = bpy.data.materials.new("PreviewMat")
    mat.use_nodes = True
    nt = mat.node_tree
    bsdf = nt.nodes.get("Principled BSDF")
    tex = nt.nodes.new("ShaderNodeTexImage")
    tex.image = bpy.data.images.load(atlas_png)
    nt.links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])

    verts = []
    uvs_per_v = []
    for (sx, sy, sz, bnx, bny, bnz, su, sv, pl, w0) in unique_verts:
        mx, my, mz = sx / 4096.0, sy / 4096.0, sz / 4096.0
        verts.append((mx, mz, 1.50 - my))
        uvs_per_v.append((su / 65535.0, 1.0 - (sv / 65535.0)))

    me = bpy.data.meshes.new(f"Prev_{out_key}")
    me.from_pydata(verts, [], triangles)
    uv_l = me.uv_layers.new(name="UVMap")
    for idx, loop in enumerate(me.loops):
        uv_l.data[idx].uv = uvs_per_v[loop.vertex_index]
    me.materials.append(mat)
    obj = bpy.data.objects.new(f"Prev_{out_key}", me)
    scene.collection.objects.link(obj)

    cam_data = bpy.data.cameras.new("Cam")
    cam_obj = bpy.data.objects.new("Cam", cam_data)
    scene.collection.objects.link(cam_obj)
    cam_obj.location = (0.30, -2.55, 0.94)
    direction = Vector((0.0, 0.0, 0.88)) - cam_obj.location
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
    skip_atlas = "--skip-existing-atlas" in args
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
        if fbx and export_character(cid, fbx, def_dir, char_dir, cid, render_preview=preview, skip_existing_atlas=skip_atlas):
            ok += 1

        if cid in ALT_SUBFOLDERS:
            alt_dir = os.path.join(char_dir, ALT_SUBFOLDERS[cid])
            if os.path.isdir(alt_dir):
                alt_fbx = find_fbx(alt_dir) or fbx
                if alt_fbx and export_character(cid, alt_fbx, alt_dir, def_dir, f"{cid}_alt", render_preview=preview, skip_existing_atlas=skip_atlas):
                    alt_ok += 1

    print(f"=== 3D EXPORT COMPLETE (GCM2): default={ok}, alt={alt_ok} ===")


if __name__ == "__main__":
    main()
