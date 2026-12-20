"""
Unified headless Blender 5.1 exporter for all additional Genshin Impact 3D character models
not included in GI-Assets-main:
  1. Direct rigged FBX models (Lauma, Columbina, Ineffa, Odette, Vodyanitsa, Vesna, Anastasya, Danica)
  2. Japanese-rigged MMD PMX 2.0 models (Xiangling alt, Valeriy)
  3. GIMI PlayerCharacterData 3DMigoto dumps (Aino, Dahlia, Durin, Escoffier, Flins, Ifa, Illuga,
     Jahoda, Linnea, Lohen, Nefer, Nicole, Prune, Sandrone, Varka, Zibai)

Produces:
  - Compact gzipped GCM2 indexed 2-bone smooth-skinned models:
      src/main/resources/assets/genshincraft/models3d/<key>.gcmodel
  - Bit-exact Non-Color power-of-two diffuse atlases (zero gamma distortion, alpha=1.0):
      src/main/resources/assets/genshincraft/textures/models3d/<key>.png
  - Merges exact rHand/lHand/back/height anchors into:
      src/main/resources/assets/genshincraft/models3d/character_anchors.json
  - Optional flat-lit 512x512 Workbench preview renders in scratch/previews/.

Usage:
  "C:/Program Files/Blender Foundation/Blender 5.1/blender.exe" --background --python tools/export_extra_3d_models.py -- --mode fbx --preview
  "C:/Program Files/Blender Foundation/Blender 5.1/blender.exe" --background --python tools/export_extra_3d_models.py -- --mode pmx --preview
  "C:/Program Files/Blender Foundation/Blender 5.1/blender.exe" --background --python tools/export_extra_3d_models.py -- --mode gimi --preview
  "C:/Program Files/Blender Foundation/Blender 5.1/blender.exe" --background --python tools/export_extra_3d_models.py -- --only lauma,columbina --preview
"""
import bpy
import os
import sys
import re
import glob
import json
import math
import gzip
import struct
import numpy as np
from mathutils import Vector, Quaternion, Matrix

GIMI_SCRIPTS = r"D:\My Trash\Barbara Arts\Barbara-Swapped-Clothes-git\.claude\skills\genshin-outfit-swap\scripts\gimi"
if GIMI_SCRIPTS not in sys.path:
    sys.path.insert(0, GIMI_SCRIPTS)
import gimi_mesh as gm
import gimi_skel as gs

GI_ASSETS_ROOT = r"D:\My Trash\GI-Assets-main\GI-Assets-main\Models\Characters"
OUT_MODELS_DIR = r"D:\Genshin Minecraft\src\main\resources\assets\genshincraft\models3d"
OUT_TEX_DIR = r"D:\Genshin Minecraft\src\main\resources\assets\genshincraft\textures\models3d"
ANCHORS_JSON = os.path.join(OUT_MODELS_DIR, "character_anchors.json")
SCRATCH = r"C:\Users\BEGISSOR\.gemini\antigravity\brain\4b5e166e-4a4f-411d-8899-299f875724f6\scratch"
EXTRA_DIR = os.path.join(SCRATCH, "extra_chars")
GIMI_DL_DIR = os.path.join(SCRATCH, "gimi_dl")
GIMI_REFS_CACHE = os.path.join(SCRATCH, "gimi_refs_cache.json")
PREVIEW_DIR = os.path.join(SCRATCH, "previews")

LIMB_HEAD = 0
LIMB_BODY = 1
LIMB_RIGHT_ARM = 2
LIMB_LEFT_ARM = 3
LIMB_RIGHT_LEG = 4
LIMB_LEFT_LEG = 5

BODY_TYPE_HEIGHT = {
    "Loli": 1.44,
    "Girl": 1.72,
    "Boy": 1.72,
    "Lady": 1.88,
    "Male": 1.88,
}

# 1. Direct local FBX character definitions: key -> (fbx_path, tex_dir, body_type)
FBX_MODELS = {
    "lauma": (
        r"D:\My Trash\Barbara Arts\Avatar_Lady_Catalyst_Lauma\Avatar_Lady_Catalyst_Lauma.fbx",
        r"D:\My Trash\Barbara Arts\Avatar_Lady_Catalyst_Lauma",
        "Lady",
    ),
    "columbina": (
        r"D:\My Trash\columbina-rigged-free\source\NPC_Avatar_Girl_Catalyst_Columbina.fbx",
        r"D:\My Trash\columbina-rigged-free\textures",
        "Girl",
    ),
    "ineffa": (
        r"E:\ineffa-rigged-free\source\Avatar_Girl_Pole_Ineffa.fbx",
        r"E:\ineffa-rigged-free\textures",
        "Girl",
    ),
    "odette": (
        os.path.join(EXTRA_DIR, r"odette\Avatar_Girl_Sword_Odette\Avatar_Girl_Sword_Odette.fbx"),
        os.path.join(EXTRA_DIR, r"odette\Avatar_Girl_Sword_Odette"),
        "Girl",
    ),
    "vodyanitsa": (
        os.path.join(EXTRA_DIR, r"vodyanitsa\NPC_Avatar_Girl_Catalyst_Vodyanitsa\NPC_Avatar_Girl_Catalyst_Vodyanitsa.fbx"),
        os.path.join(EXTRA_DIR, r"vodyanitsa\NPC_Avatar_Girl_Catalyst_Vodyanitsa"),
        "Girl",
    ),
    "vesna": (
        os.path.join(EXTRA_DIR, r"vesna\NPC_Avatar_Girl_Sword_Vesna\NPC_Avatar_Girl_Sword_Vesna.fbx"),
        os.path.join(EXTRA_DIR, r"vesna\NPC_Avatar_Girl_Sword_Vesna"),
        "Girl",
    ),
    "anastasya": (
        os.path.join(EXTRA_DIR, r"anastasya\NPC_Avatar_Lady_Bow_Anastasya\NPC_Avatar_Lady_Bow_Anastasya.fbx"),
        os.path.join(EXTRA_DIR, r"anastasya\NPC_Avatar_Lady_Bow_Anastasya"),
        "Lady",
    ),
    "danica": (
        os.path.join(EXTRA_DIR, r"danica\NPC_Avatar_Lady_Claymore_Danica\NPC_Avatar_Lady_Claymore_Danica.fbx"),
        os.path.join(EXTRA_DIR, r"danica\NPC_Avatar_Lady_Claymore_Danica"),
        "Lady",
    ),
    "charlotte_alt": (
        os.path.join(EXTRA_DIR, r"charlotte_alt\Avatar_Girl_Catalyst_CharlotteCostumeDong\Avatar_Girl_Catalyst_CharlotteCostumeDong.fbx"),
        os.path.join(EXTRA_DIR, r"charlotte_alt\Avatar_Girl_Catalyst_CharlotteCostumeDong"),
        "Girl",
    ),
    "citlali_alt": (
        os.path.join(EXTRA_DIR, r"citlali_alt\Avatar_Girl_Catalyst_CitlaliCostumeXia\Avatar_Girl_Catalyst_CitlaliCostumeXia.fbx"),
        os.path.join(EXTRA_DIR, r"citlali_alt\Avatar_Girl_Catalyst_CitlaliCostumeXia"),
        "Girl",
    ),
}

# 2. Local Japanese-rigged MMD PMX character definitions: key -> (pmx_path, body_type)
PMX_MODELS = {
    "xiangling_alt": (os.path.join(EXTRA_DIR, r"xiangling_alt_gbk\香菱-海灯节.pmx"), "Girl"),
    "valeriy": (os.path.join(EXTRA_DIR, r"valeriy\瓦列里.pmx"), "Male"),
}

# 3. GIMI PlayerCharacterData character definitions: key -> gimi_folder_name
GIMI_MODELS = {
    "aino": "Aino",
    "dahlia": "Dahlia",
    "durin": "Durin",
    "escoffier": "Escoffier",
    "flins": "Flins",
    "ifa": "Ifa",
    "illuga": "Illuga",
    "jahoda": "Jahoda",
    "linnea": "Linnea",
    "lohen": "Lohen",
    "nefer": "Nefer",
    "nicole": "Nicole",
    "prune": "Prune",
    "sandrone": "Sandrone",
    "varka": "Varka",
    "zibai": "Zibai",
}

# Reference GI-Assets models per body type (for GIMI bone matching & Face/Face_Eye/Brow geometry)
REF_MODELS_BY_TYPE = {
    "Girl": ["Barbara", "Amber", "Fischl", "Xiangling"],
    "Lady": ["Jean", "Raiden Shogun", "Yelan", "Rosaria"],
    "Loli": ["Nahida", "Klee", "Qiqi", "Diona"],
    "Boy":  ["Bennett", "Venti", "Xingqiu", "Xiao"],
    "Male": ["Zhongli", "Diluc", "Kaeya", "Childe"],
}
# Dedicated primary Face donors per body type (1.0-5.x standard layout vs 6.x layout)
FACE_DONOR_5X = {
    "Girl": "Barbara",
    "Lady": "Jean",
    "Loli": "Nahida",
    "Boy":  "Bennett",
    "Male": "Zhongli",
}
FACE_DONOR_6X_FBX = {
    "Girl": r"E:\ineffa-rigged-free\source\Avatar_Girl_Pole_Ineffa.fbx",
    "Lady": r"D:\My Trash\Barbara Arts\Avatar_Lady_Catalyst_Lauma\Avatar_Lady_Catalyst_Lauma.fbx",
}

MAX_NON_FACE_TRIS = 26000


def log(*a):
    print("[extra3d]", *a, flush=True)


def blender_to_mc(vec, feet_z, scale):
    return Vector((
        vec.x * scale,
        (feet_z - vec.z) * scale + 1.50,
        vec.y * scale,
    ))


def blender_norm_to_mc(n):
    v = Vector((n.x, -n.z, n.y))
    if v.length > 1e-6:
        v.normalize()
    else:
        v = Vector((0.0, -1.0, 0.0))
    return v


def is_left_name(nl):
    return (" l " in nl or nl.endswith(" l") or "_l_" in nl or nl.endswith("_l")
            or nl.startswith("l_") or "left" in nl or ".l" in nl)


def is_right_name(nl):
    return (" r " in nl or nl.endswith(" r") or "_r_" in nl or nl.endswith("_r")
            or nl.startswith("r_") or "right" in nl or ".r" in nl)


def classify_bone_to_limb(arm_data, bone_name):
    """Forearm-safe Bip001 hierarchy classifier (Arm & Leg checked strictly BEFORE Head!)."""
    b = arm_data.bones.get(bone_name)
    visited = set()
    while b is not None and b.name not in visited:
        visited.add(b.name)
        nl = b.name.lower()
        # 1. Arms & Hands FIRST (never let 'ear' match 'forearm'!)
        if any(k in nl for k in ("upperarm", "forearm", "hand", "finger", "wrist", "armtwist", "foretwist", "elbow", "glove", "cuff", "sleeve", "dmz")):
            if is_left_name(nl):
                return LIMB_LEFT_ARM
            if is_right_name(nl):
                return LIMB_RIGHT_ARM
        # 2. Legs & Feet SECOND
        if any(k in nl for k in ("thigh", "calf", "foot", "toe", "knee", "ankle", "shin", "leg")):
            if is_left_name(nl):
                return LIMB_LEFT_LEG
            if is_right_name(nl):
                return LIMB_RIGHT_LEG
        # 3. Head & Neck
        if any(k in nl for k in ("head", "neck", "hair", "eyebone", "eyelash", "eyebrow", "tooth", "+ear", "ear_", "_ear", " hat", "+hat")):
            return LIMB_HEAD
        # 4. Stop at Spine/Pelvis/Clavicle
        if any(k in nl for k in ("spine", "pelvis", "clavicle")):
            return LIMB_BODY
        b = b.parent

    nl = bone_name.lower()
    if any(k in nl for k in ("upperarm", "forearm", "hand", "finger", "wrist", "glove", "sleeve", "cuff", "dmz")):
        return LIMB_LEFT_ARM if is_left_name(nl) else (LIMB_RIGHT_ARM if is_right_name(nl) else LIMB_BODY)
    if any(k in nl for k in ("thigh", "calf", "foot", "toe", "leg")):
        return LIMB_LEFT_LEG if is_left_name(nl) else (LIMB_RIGHT_LEG if is_right_name(nl) else LIMB_BODY)
    if any(k in nl for k in ("head", "hair", "eyebone", "neck", "+hat", "+ear")):
        return LIMB_HEAD
    return LIMB_BODY


def build_grid_atlas(tex_paths_with_flip, out_png_path):
    """
    Packs K diffuse textures into a bit-exact Non-Color power-of-two PNG atlas (alpha forced to 1.0):
      K <= 4:  2x2 tiles of 512x512 -> 1024x1024
      K <= 8:  4x2 tiles of 512x512 -> 2048x1024
      K <= 16: 4x4 tiles of 512x512 -> 2048x2048
    tex_paths_with_flip: list of (filepath, flip_v_bool)
    Returns (cols, rows, tile_uv_map) where tile_uv_map[idx] = (u_off, v_off, u_scale, v_scale)
    in Minecraft top-down UV coordinates (V=0 at top, V=1 at bottom).
    """
    k = len(tex_paths_with_flip)
    if k == 0:
        return None
    if k <= 4:
        cols, rows = 2, 2
    elif k <= 8:
        cols, rows = 4, 2
    else:
        cols, rows = 4, 4

    Q = 512
    W = cols * Q
    H = rows * Q
    atlas_arr = np.full((H, W, 4), [0.5, 0.5, 0.5, 1.0], dtype=np.float32)

    uv_slots = {}
    for idx, (path, flip_v) in enumerate(tex_paths_with_flip[: cols * rows]):
        c = idx % cols
        r = idx // cols  # r=0 is top row in Minecraft UV (v=0..1/rows)
        # In Blender image buffer, row 0 is the BOTTOM of the PNG -> top row sits at y = (rows - 1 - r) * Q
        ox = c * Q
        oy = (rows - 1 - r) * Q
        uv_slots[idx] = (c / float(cols), r / float(rows), 1.0 / float(cols), 1.0 / float(rows))

        if not path or not os.path.isfile(path):
            continue
        img = bpy.data.images.load(path, check_existing=False)
        img.colorspace_settings.name = 'Non-Color'
        if img.size[0] != Q or img.size[1] != Q:
            img.scale(Q, Q)
        buf = np.empty(Q * Q * 4, dtype=np.float32)
        img.pixels.foreach_get(buf)
        arr = buf.reshape(Q, Q, 4)
        if flip_v:
            arr = arr[::-1].copy()
        # Preserve genuine alpha-cutout masks (mostly opaque with real cutout regions like Lauma's arm leaves),
        # while forcing Unity emission-masked diffuse textures (mostly alpha=0) to fully opaque 1.0!
        a_ch = arr[:, :, 3]
        if (a_ch > 0.95).mean() > 0.70 and (a_ch < 0.5).mean() > 0.002:
            arr[:, :, 3] = np.where(a_ch >= 0.5, 1.0, 0.0)
        else:
            arr[:, :, 3] = 1.0
        atlas_arr[oy:oy + Q, ox:ox + Q, :] = arr
        bpy.data.images.remove(img)

    atlas = bpy.data.images.new("atlas_tmp", width=W, height=H, alpha=True)
    atlas.colorspace_settings.name = 'Non-Color'
    atlas.pixels.foreach_set(atlas_arr.ravel())
    atlas.filepath_raw = out_png_path
    atlas.file_format = 'PNG'
    atlas.save()
    bpy.data.images.remove(atlas)
    return cols, rows, uv_slots


def write_gcm2(out_key, target_height, mc_pivots, unique_verts, triangles):
    os.makedirs(OUT_MODELS_DIR, exist_ok=True)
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
    log(f"EXPORTED {out_key}: verts={len(unique_verts)} tris={len(triangles)} size={len(compressed)//1024}KB h={target_height:.2f}")
    return out_model_path


def render_exported_preview(out_key, unique_verts, triangles, atlas_png):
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
    cam_obj.location = (0.30, -2.85, 0.98)
    direction = Vector((0.0, 0.0, 0.94)) - cam_obj.location
    cam_obj.rotation_euler = direction.to_track_quat('-Z', 'Y').to_euler()
    scene.camera = cam_obj

    out_prev = os.path.join(PREVIEW_DIR, f"preview_{out_key}.png")
    scene.render.filepath = out_prev
    bpy.ops.render.render(write_still=True)
    log(f"PREVIEW SAVED: {out_prev}")


def update_anchors_json(new_anchors):
    anchors = {}
    if os.path.isfile(ANCHORS_JSON):
        with open(ANCHORS_JSON, "r", encoding="utf-8") as f:
            anchors = json.load(f)
    anchors.update(new_anchors)
    os.makedirs(os.path.dirname(ANCHORS_JSON), exist_ok=True)
    with open(ANCHORS_JSON, "w", encoding="utf-8") as f:
        json.dump(anchors, f, separators=(",", ":"), sort_keys=True)
    log(f"UPDATED {ANCHORS_JSON}: total={len(anchors)} entries (+{len(new_anchors)} merged)")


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


def find_posed_bone(arm_obj, candidates):
    for cand in candidates:
        pb = arm_obj.pose.bones.get(cand)
        if pb:
            return pb
    for cand in candidates:
        cl = cand.lower()
        for pb in arm_obj.pose.bones:
            if cl in pb.name.lower():
                return pb
    return None


def pose_arm_down_bip001(arm_obj, sh_candidates, el_candidates, sign_x):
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
    cur_dir = el_w - sh_w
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


def extract_bip001_anchor(arm_obj, feet_z, raw_height, scale, target_height):
    mw_arm = arm_obj.matrix_world

    def palm_point(hand_cands, finger_cands, fallback_x):
        hb = find_posed_bone(arm_obj, hand_cands)
        if not hb:
            return Vector((fallback_x, 0.0, feet_z + raw_height * 0.45))
        wrist = mw_arm @ hb.head
        fb = find_posed_bone(arm_obj, finger_cands)
        if fb:
            return wrist.lerp(mw_arm @ fb.head, 0.55)
        return wrist.lerp(mw_arm @ hb.tail, 0.45)

    r_palm_w = palm_point(["Bip001 R Hand", "R Hand"], ["Bip001 R Finger2", "Bip001 R Finger1"], -raw_height * 0.16)
    l_palm_w = palm_point(["Bip001 L Hand", "L Hand"], ["Bip001 L Finger2", "Bip001 L Finger1"], +raw_height * 0.16)
    spine_pb = find_posed_bone(arm_obj, ["Bip001 Spine2", "Bip001 Spine1", "Spine2", "Spine1"])
    back_w = (mw_arm @ spine_pb.head) if spine_pb else Vector((0.0, 0.0, feet_z + raw_height * 0.68))

    r_mc = blender_to_mc(r_palm_w, feet_z, scale)
    l_mc = blender_to_mc(l_palm_w, feet_z, scale)
    back_mc = blender_to_mc(back_w, feet_z, scale)
    back_mc.z += 0.175
    return {
        "rHand": [round(r_mc.x, 4), round(r_mc.y, 4), round(r_mc.z, 4)],
        "lHand": [round(l_mc.x, 4), round(l_mc.y, 4), round(l_mc.z, 4)],
        "back":  [round(back_mc.x, 4), round(back_mc.y, 4), round(back_mc.z, 4)],
        "height": round(target_height, 3),
    }


def export_armature_scene_to_gcm2(out_key, arm_obj, keep_meshes, mat_to_slot, uv_slots, target_height,
                                  atlas_png, bone_override_map=None, render_preview=False):
    """
    Core GCM2 mesh exporter for ANY Blender scene with an armature + list of meshes.
    Compatible with Blender 5.1 (uses corner_normals instead of removed calc_normals_split).
    """
    # Measure bounds cleanly using Body/Face/Bang meshes (fallback to all) + guard against hanging tails/props below feet
    core_meshes = [o for o in keep_meshes if not any(k in o.name.lower() for k in ("tail", "wing", "mic", "cape", "ribbon", "veil"))]
    measure_meshes = core_meshes if core_meshes else keep_meshes
    min_z = 1e9
    max_z = -1e9
    for o in measure_meshes:
        mw = o.matrix_world
        for v in o.data.vertices:
            wz = (mw @ v.co).z
            if wz < min_z:
                min_z = wz
            if wz > max_z:
                max_z = wz
    # Sanity floor using foot bones so a low cape/dress vertex cannot sink feet_z
    foot_l = find_bone_world_pos(arm_obj, ["Bip001 L Foot", "L Foot"])
    foot_r = find_bone_world_pos(arm_obj, ["Bip001 R Foot", "R Foot"])
    head_p = find_bone_world_pos(arm_obj, ["Bip001 Head", "Head"])
    if foot_l and foot_r and head_p:
        foot_z = min(foot_l.z, foot_r.z)
        approx_h = max(1e-4, head_p.z - foot_z)
        floor_guard = foot_z - 0.14 * approx_h
        if min_z < floor_guard:
            log(f"  {out_key}: clamping outlier min_z {min_z:.4f} -> {floor_guard:.4f}")
            min_z = floor_guard

    raw_height = max(1e-5, max_z - min_z)
    scale = target_height / raw_height
    feet_z = min_z

    pose_arm_down_bip001(arm_obj, ["Bip001 L UpperArm", "L UpperArm"], ["Bip001 L Forearm", "L Forearm"], +1.0)
    pose_arm_down_bip001(arm_obj, ["Bip001 R UpperArm", "R UpperArm"], ["Bip001 R Forearm", "R Forearm"], -1.0)
    bpy.context.view_layer.update()

    def posed_pos(candidates, fallback):
        mw_arm = arm_obj.matrix_world
        for cand in candidates:
            pb = arm_obj.pose.bones.get(cand)
            if pb:
                return mw_arm @ pb.head
        return fallback

    b_head   = posed_pos(["Bip001 Head", "Head"], Vector((0, 0, feet_z + raw_height * 0.78)))
    b_pelvis = posed_pos(["Bip001 Pelvis", "Bip001 Spine", "Pelvis"], Vector((0, 0, feet_z + raw_height * 0.50)))
    b_l_sh   = posed_pos(["Bip001 L UpperArm", "L UpperArm"], Vector((raw_height * 0.10, 0, feet_z + raw_height * 0.72)))
    b_r_sh   = posed_pos(["Bip001 R UpperArm", "R UpperArm"], Vector((-raw_height * 0.10, 0, feet_z + raw_height * 0.72)))
    b_l_hip  = posed_pos(["Bip001 L Thigh", "L Thigh"], Vector((raw_height * 0.06, 0, feet_z + raw_height * 0.50)))
    b_r_hip  = posed_pos(["Bip001 R Thigh", "R Thigh"], Vector((-raw_height * 0.06, 0, feet_z + raw_height * 0.50)))

    mc_pivots = [
        blender_to_mc(b_head,   feet_z, scale),
        blender_to_mc(b_pelvis, feet_z, scale),
        blender_to_mc(b_r_sh,   feet_z, scale),
        blender_to_mc(b_l_sh,   feet_z, scale),
        blender_to_mc(b_r_hip,  feet_z, scale),
        blender_to_mc(b_l_hip,  feet_z, scale),
    ]

    anchor = extract_bip001_anchor(arm_obj, feet_z, raw_height, scale, target_height)

    # Safety assertion on Forearms & Hands
    for b in arm_obj.data.bones:
        bl = b.name.lower()
        if "forearm" in bl or " hand" in bl:
            cl = bone_override_map.get(b.name) if bone_override_map else None
            if cl is None:
                cl = classify_bone_to_limb(arm_obj.data, b.name)
            if cl not in (LIMB_LEFT_ARM, LIMB_RIGHT_ARM):
                log(f"BONE_WARN {out_key}: {b.name} classified as {cl}!")

    # Compute non-face triangle budget so we stay safely below 65,534 unique vertices
    face_names = {"face", "face_eye", "brow", "pupil", "eyes", "eyesa", "bang", "bangsa", "fronthaira"}
    non_face_tris = 0
    for o in keep_meshes:
        nl = o.name.lower()
        if nl not in face_names and not nl.endswith("eyesa") and not nl.endswith("bangsa"):
            non_face_tris += sum(max(1, len(p.vertices) - 2) for p in o.data.polygons)
    dec_ratio = (MAX_NON_FACE_TRIS / float(non_face_tris)) if non_face_tris > MAX_NON_FACE_TRIS else 1.0

    unique_verts = []
    vert_lookup = {}
    triangles = []
    bone_limb_cache = dict(bone_override_map or {})

    for o in keep_meshes:
        nl = o.name.lower()
        is_face_mesh = (nl in ("face", "face_eye", "brow", "pupil") or nl.endswith("eyesa") or "eyes" == nl)
        is_hair_head = (nl in ("bang", "bangsa", "fronthaira") or nl.endswith("bangsa") or nl.endswith("fronthaira"))

        for p in o.data.polygons:
            p.use_smooth = True

        cur_tris = sum(max(1, len(p.vertices) - 2) for p in o.data.polygons)
        if not is_face_mesh and not is_hair_head and dec_ratio < 0.99 and cur_tris > 1500:
            mod = o.modifiers.new(name="SafetyDecimate", type='DECIMATE')
            mod.decimate_type = 'COLLAPSE'
            mod.ratio = max(0.35, dec_ratio)
            mod.use_collapse_triangulate = True

        deps = bpy.context.evaluated_depsgraph_get()
        eval_obj = o.evaluated_get(deps)
        eval_mesh = eval_obj.to_mesh()

        uv_layer = eval_mesh.uv_layers.active.data if eval_mesh.uv_layers.active else None
        corner_normals = eval_mesh.corner_normals
        mw = o.matrix_world
        norm_mat = mw.to_3x3().inverted().transposed()
        vg_names = [vg.name for vg in eval_obj.vertex_groups]

        n_verts_m = len(eval_mesh.vertices)
        default_limb = LIMB_HEAD if (is_face_mesh or is_hair_head) else LIMB_BODY
        vert_skin = [(default_limb, default_limb, 255)] * n_verts_m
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
                    ranked = sorted(range(6), key=lambda li: weights[li], reverse=True)
                    l0, l1 = ranked[0], ranked[1]
                    w0, w1 = weights[l0], weights[l1]
                    if w1 < 0.02:
                        vert_skin[vi] = (l0, l0, 255)
                    else:
                        w0_byte = max(0, min(255, int(round((w0 / (w0 + w1)) * 255.0))))
                        vert_skin[vi] = (l0, l1, w0_byte)

        mats = eval_mesh.materials
        obj_tag = id(o)
        for poly in eval_mesh.polygons:
            n_loop = len(poly.loop_indices)
            if n_loop < 3:
                continue
            mat_name = mats[poly.material_index].name if (poly.material_index < len(mats) and mats[poly.material_index]) else ""
            slot_idx = mat_to_slot.get(mat_name, 0)
            u_off, v_off, u_sc, v_sc = uv_slots[slot_idx]
            face_flag = 1 if (is_face_mesh or "face" in mat_name.lower() or "pupil" in mat_name.lower() or "eye" in mat_name.lower()) else 0

            def get_or_add_vert(loop_idx):
                lp = eval_mesh.loops[loop_idx]
                vi = lp.vertex_index
                vco = mw @ eval_mesh.vertices[vi].co
                p_mc = blender_to_mc(vco, feet_z, scale)
                n_w = (norm_mat @ corner_normals[loop_idx].vector).normalized()
                n_mc = blender_norm_to_mc(n_w)

                if uv_layer:
                    uv = uv_layer[loop_idx].uv
                    u_raw = uv.x % 1.0
                    v_raw = 1.0 - (uv.y % 1.0)
                    u_atl = u_off + (0.002 + u_raw * 0.996) * u_sc
                    v_atl = v_off + (0.002 + v_raw * 0.996) * v_sc
                else:
                    u_atl, v_atl = u_off + 0.5 * u_sc, v_off + 0.5 * v_sc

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

    if len(triangles) < 100:
        log(f"SKIP {out_key}: too few tris ({len(triangles)})")
        return None

    write_gcm2(out_key, target_height, mc_pivots, unique_verts, triangles)
    if render_preview:
        render_exported_preview(out_key, unique_verts, triangles, atlas_png)
    return anchor


# ==============================================================================
# PART 1: DIRECT FBX EXPORTER (Lauma, Columbina, Ineffa, Hiragara 6.x models)
# ==============================================================================
def resolve_fbx_material_textures(tex_dir, meshes):
    """
    Resolves EVERY used Blender material to its exact diffuse PNG path using:
      1. Materials/<mat_name>.json -> _MainTex
      2. Blender ShaderNodeTexImage linked in the material (fuzzy-matched to files on disk)
      3. Material token fuzzy match against *Diffuse* / *_Di* / *_D* PNGs in tex_dir
    Returns (ordered_tex_paths_with_flip, mat_to_slot).
    """
    # Index all PNG files in tex_dir (and parent if tex_dir is 'textures')
    pngs = []
    for root, _, files in os.walk(tex_dir):
        for f in files:
            fl = f.lower()
            if fl.endswith(".png") and not any(x in fl for x in ("lightmap", "normal", "shadow", "ramp", "metal", "sdf", "matcap", "mask", "noise", "reflect", "detail", "stockings")):
                pngs.append(os.path.join(root, f))
    png_by_stem = {os.path.splitext(os.path.basename(p))[0].lower(): p for p in pngs}

    def match_png_name(tex_name):
        if not tex_name:
            return None
        tl = os.path.splitext(os.path.basename(tex_name))[0].lower()
        if tl in png_by_stem:
            return png_by_stem[tl]
        # Handle truncated filenames like Avatar_Girl_Catalyst_Columbina_Tex_Body_Di.png
        best = None
        for stem, full in png_by_stem.items():
            if tl.startswith(stem) or stem.startswith(tl):
                if best is None or len(stem) > len(best[0]):
                    best = (stem, full)
        return best[1] if best else None

    # Read Materials/*.json _MainTex map
    json_maintex = {}
    for mat_sub in (os.path.join(tex_dir, "Materials"), os.path.join(os.path.dirname(tex_dir), "Materials")):
        if os.path.isdir(mat_sub):
            for jf in glob.glob(os.path.join(mat_sub, "*.json")):
                try:
                    j = json.load(open(jf, encoding="utf-8"))
                    texs = j.get("m_SavedProperties", {}).get("m_TexEnvs", {})
                    mt = None
                    if isinstance(texs, dict):
                        mt = texs.get("_MainTex", {}).get("m_Texture", {}).get("Name")
                    elif isinstance(texs, list):
                        for it in texs:
                            if it.get("Key") == "_MainTex":
                                mt = it.get("Value", {}).get("m_Texture", {}).get("Name")
                    if mt:
                        json_maintex[os.path.splitext(os.path.basename(jf))[0].lower()] = mt
                except Exception:
                    pass

    used_mats = []
    for o in meshes:
        for ms in o.material_slots:
            if ms.material and ms.material not in used_mats:
                used_mats.append(ms.material)

    def find_token_png(tok):
        for stem, full in sorted(png_by_stem.items(), key=lambda kv: len(kv[0])):
            if tok in stem:
                return full
        return None

    fallback_body = find_token_png("body_diff") or find_token_png("body_d") or (pngs[0] if pngs else None)
    fallback_hair = find_token_png("hair_diff") or find_token_png("hair_d") or fallback_body
    fallback_face = find_token_png("face_diff") or find_token_png("face_d") or fallback_body

    tex_list = []
    tex_to_idx = {}
    mat_to_slot = {}

    for mat in used_mats:
        mn = mat.name
        mn_clean = re.sub(r"\.\d+$", "", mn).lower()
        chosen = None

        # 1. Exact Material JSON _MainTex
        if mn_clean in json_maintex:
            chosen = match_png_name(json_maintex[mn_clean])

        # 2. Blender imported ShaderNodeTexImage
        if not chosen and mat.node_tree:
            for n in mat.node_tree.nodes:
                if n.type == 'TEX_IMAGE' and n.image:
                    iname = n.image.name.lower()
                    if any(x in iname for x in ("normal", "lightmap", "ramp", "specular", "metal")):
                        continue
                    chosen = match_png_name(n.image.name)
                    if chosen:
                        break

        # 3. Token fallback
        if not chosen:
            if "face" in mn_clean or "brow" in mn_clean or "eye" in mn_clean:
                chosen = fallback_face
            elif "hair" in mn_clean:
                chosen = fallback_hair
            elif "dress" in mn_clean:
                chosen = find_token_png("dress_diff") or find_token_png("dress_d") or fallback_body
            elif "veil" in mn_clean:
                chosen = find_token_png("veil") or fallback_body
            elif "tail" in mn_clean:
                chosen = find_token_png("tail") or fallback_body
            elif "pupil" in mn_clean:
                chosen = find_token_png("pupil") or fallback_body
            elif "body01" in mn_clean:
                chosen = find_token_png("body01") or fallback_body
            else:
                chosen = fallback_body

        if not chosen:
            chosen = fallback_body
        if chosen not in tex_to_idx:
            tex_to_idx[chosen] = len(tex_list)
            tex_list.append((chosen, False))
        mat_to_slot[mn] = tex_to_idx[chosen]

    return tex_list, mat_to_slot


def export_fbx_model(out_key, fbx_path, tex_dir, body_type, render_preview=False):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bpy.ops.import_scene.fbx(filepath=fbx_path)

    arm_objs = [o for o in bpy.data.objects if o.type == 'ARMATURE']
    if not arm_objs:
        log(f"SKIP {out_key}: no armature in {fbx_path}")
        return None
    arm_obj = arm_objs[0]

    keep_meshes = []
    for o in bpy.data.objects:
        if o.type != 'MESH' or len(o.data.polygons) == 0:
            continue
        nl = o.name.lower()
        if (nl.startswith("ao_") or nl.startswith("eff_") or "collider" in nl or "effectmesh" in nl
                or "eyestar" in nl or "weapon" in nl or "shadow" in nl or "outline" in nl or nl.startswith("mic")
                or "skillobj" in nl or "avataritem" in nl or "ghost" in nl):
            continue
        if out_key == "vodyanitsa" and nl in ("tail", "taildress"):
            continue
        if o.data.shape_keys:
            for kb in o.data.shape_keys.key_blocks:
                kb.value = 0.0
        keep_meshes.append(o)

    if not keep_meshes:
        log(f"SKIP {out_key}: no valid meshes")
        return None

    tex_list, mat_to_slot = resolve_fbx_material_textures(tex_dir, keep_meshes)
    if not tex_list:
        log(f"SKIP {out_key}: no diffuse textures in {tex_dir}")
        return None
    log(f"  {out_key}: {len(tex_list)} diffuse textures -> {[os.path.basename(p) for p, _ in tex_list]}")

    os.makedirs(OUT_TEX_DIR, exist_ok=True)
    atlas_png = os.path.join(OUT_TEX_DIR, f"{out_key}.png")
    cols, rows, uv_slots = build_grid_atlas(tex_list, atlas_png)
    target_height = BODY_TYPE_HEIGHT.get(body_type, 1.72)

    return export_armature_scene_to_gcm2(
        out_key, arm_obj, keep_meshes, mat_to_slot, uv_slots, target_height,
        atlas_png, render_preview=render_preview
    )


# ==============================================================================
# PART 2: PURE-PYTHON PMX 2.0 EXPORTER (Xiangling alt, Valeriy)
# ==============================================================================
def load_pmx_binary(path):
    with open(path, "rb") as f:
        data = f.read()
    assert data[:4] == b"PMX ", f"Not a PMX file: {path}"
    pos = 8
    gcount = data[pos]; pos += 1
    gl = list(data[pos:pos + gcount]); pos += gcount
    enc = "utf-16-le" if gl[0] == 0 else "utf-8"
    add_uv = gl[1]
    v_sz, t_sz, m_sz, b_sz = gl[2:6]

    def r_text():
        nonlocal pos
        n = struct.unpack_from("<i", data, pos)[0]; pos += 4
        s = data[pos:pos + n].decode(enc, errors="replace"); pos += n
        return s

    def r_idx(sz, unsigned=False):
        nonlocal pos
        fmt = ({1: "<B", 2: "<H", 4: "<I"} if unsigned else {1: "<b", 2: "<h", 4: "<i"})[sz]
        v = struct.unpack_from(fmt, data, pos)[0]; pos += sz
        return v

    for _ in range(4):
        r_text()
    nv = struct.unpack_from("<i", data, pos)[0]; pos += 4
    verts = np.empty((nv, 3), dtype=np.float32)
    norms = np.empty((nv, 3), dtype=np.float32)
    uvs = np.empty((nv, 2), dtype=np.float32)
    weights = []
    for i in range(nv):
        x, y, z = struct.unpack_from("<3f", data, pos); pos += 12
        nx, ny, nz = struct.unpack_from("<3f", data, pos); pos += 12
        u, v = struct.unpack_from("<2f", data, pos); pos += 8
        pos += 16 * add_uv
        wt = data[pos]; pos += 1
        if wt == 0:
            ws = [(r_idx(b_sz), 1.0)]
        elif wt == 1:
            b0, b1 = r_idx(b_sz), r_idx(b_sz)
            w0 = struct.unpack_from("<f", data, pos)[0]; pos += 4
            ws = [(b0, w0), (b1, 1.0 - w0)]
        elif wt in (2, 4):
            bs = [r_idx(b_sz) for _ in range(4)]
            wf = struct.unpack_from("<4f", data, pos); pos += 16
            ws = [(b, w) for b, w in zip(bs, wf) if b >= 0 and w > 0]
        elif wt == 3:
            b0, b1 = r_idx(b_sz), r_idx(b_sz)
            w0 = struct.unpack_from("<f", data, pos)[0]; pos += 4
            pos += 36
            ws = [(b0, w0), (b1, 1.0 - w0)]
        pos += 4
        # PMX (+X left, +Y up, -Z forward) -> Blender (+X left, -Y forward, +Z up) via (x, z, y)
        verts[i] = (x, z, y)
        norms[i] = (nx, nz, ny)
        uvs[i] = (u, 1.0 - v)
        weights.append(ws)

    ni = struct.unpack_from("<i", data, pos)[0]; pos += 4
    indices = [r_idx(v_sz, unsigned=True) for _ in range(ni)]
    nt = struct.unpack_from("<i", data, pos)[0]; pos += 4
    texs = [r_text() for _ in range(nt)]
    nm = struct.unpack_from("<i", data, pos)[0]; pos += 4
    mats = []
    for _ in range(nm):
        mn = r_text(); r_text()
        pos += 65
        tidx = r_idx(t_sz); r_idx(t_sz); pos += 1
        st = data[pos]; pos += 1
        if st == 0:
            r_idx(t_sz)
        else:
            pos += 1
        r_text()
        fc = struct.unpack_from("<i", data, pos)[0]; pos += 4
        mats.append((mn, texs[tidx] if 0 <= tidx < len(texs) else None, fc))

    nb = struct.unpack_from("<i", data, pos)[0]; pos += 4
    bones = []
    for _ in range(nb):
        bn = r_text(); bn_en = r_text()
        bx, by, bz = struct.unpack_from("<3f", data, pos); pos += 12
        par = r_idx(b_sz); pos += 4
        fl = struct.unpack_from("<H", data, pos)[0]; pos += 2
        if fl & 0x0001:
            r_idx(b_sz)
        else:
            pos += 12
        if fl & (0x0100 | 0x0200):
            r_idx(b_sz); pos += 4
        if fl & 0x0400:
            pos += 12
        if fl & 0x0800:
            pos += 24
        if fl & 0x2000:
            pos += 4
        if fl & 0x0020:
            r_idx(b_sz); pos += 8
            lk = struct.unpack_from("<i", data, pos)[0]; pos += 4
            for _ in range(lk):
                r_idx(b_sz); lim = data[pos]; pos += 1
                if lim:
                    pos += 24
        bones.append((bn, bn_en, Vector((bx, bz, by)), par))
    return verts, norms, uvs, indices, mats, bones, weights


def classify_pmx_bone(bones, bi):
    """Walks the real PMX parent chain so sleeves/gloves/fingers stay locked to their arm."""
    visited = set()
    cur = bi
    while 0 <= cur < len(bones) and cur not in visited:
        visited.add(cur)
        bn, bn_en, _, par = bones[cur]
        # 1. Arms & Hands FIRST (includes D-bones & twist bones!)
        if any(k in bn for k in ("左腕", "左ひじ", "左手", "左親指", "左人指", "左中指", "左薬指", "左小指", "左袖", "左手首")):
            return LIMB_LEFT_ARM
        if any(k in bn for k in ("右腕", "右ひじ", "右手", "右親指", "右人指", "右中指", "右薬指", "右小指", "右袖", "右手首")):
            return LIMB_RIGHT_ARM
        # 2. Legs & Feet SECOND
        if any(k in bn for k in ("左足", "左ひざ", "左つま先", "左太もも", "左脚")):
            return LIMB_LEFT_LEG
        if any(k in bn for k in ("右足", "右ひざ", "右つま先", "右太もも", "右脚")):
            return LIMB_RIGHT_LEG
        # 3. Head & Neck
        if any(k in bn for k in ("頭", "首", "目", "髪", "帽", "耳", "眉", "顔")):
            return LIMB_HEAD
        # 4. Stop at Torso/Shoulder/Waist
        if any(k in bn for k in ("上半身", "下半身", "腰", "センター", "グルーブ", "左肩", "右肩")):
            return LIMB_BODY
        cur = par
    return LIMB_BODY


def export_pmx_model(out_key, pmx_path, body_type, render_preview=False):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    pmx_dir = os.path.dirname(os.path.abspath(pmx_path))
    verts, norms, uvs, indices, mats, bones, weights = load_pmx_binary(pmx_path)

    # Check triangle winding against vertex normals
    sample_n = min(500, len(indices) // 3)
    agree = 0
    for ti in range(sample_n):
        i0, i1, i2 = indices[ti * 3], indices[ti * 3 + 1], indices[ti * 3 + 2]
        v0, v1, v2 = verts[i0], verts[i1], verts[i2]
        fn = np.cross(v1 - v0, v2 - v0)
        if np.dot(fn, norms[i0]) > 0:
            agree += 1
    flip_winding = agree < (sample_n * 0.5)
    log(f"  {out_key} PMX: verts={len(verts)} tris={len(indices)//3} bones={len(bones)} agree={agree}/{sample_n} flip={flip_winding}")

    # Build Blender Armature from key PMX bones mapped to Bip001 names so our shared pipeline handles 19deg arm pose + anchors!
    pmx_bone_idx = {b[0]: i for i, b in enumerate(bones)}

    def bpos(name, fallback=None):
        idx = pmx_bone_idx.get(name)
        return bones[idx][2].copy() if idx is not None else fallback

    # Create clean Blender mesh split into Face vs Body meshes (so Face is never decimated!)
    skip_mats = {"星", "星目", "目光", "髮+"}
    face_mat_tokens = ("脸", "颜", "眼", "眉", "睫", "白目", "目", "瞳", "口", "牙", "舌", "齿")

    # Collect unique diffuse textures
    tex_list = []
    tex_to_idx = {}
    mat_to_slot = {}
    for mn, rel_tex, fc in mats:
        if mn in skip_mats or fc <= 0:
            continue
        full_tex = os.path.join(pmx_dir, rel_tex.replace("/", os.sep)) if rel_tex else None
        if full_tex and not os.path.isfile(full_tex):
            # Case-insensitive fallback inside pmx_dir
            base = os.path.basename(full_tex).lower()
            for root, _, files in os.walk(pmx_dir):
                for f in files:
                    if f.lower() == base:
                        full_tex = os.path.join(root, f)
                        break
        if full_tex not in tex_to_idx:
            tex_to_idx[full_tex] = len(tex_list)
            tex_list.append((full_tex, False))
        mat_to_slot[mn] = tex_to_idx[full_tex]

    os.makedirs(OUT_TEX_DIR, exist_ok=True)
    atlas_png = os.path.join(OUT_TEX_DIR, f"{out_key}.png")
    cols, rows, uv_slots = build_grid_atlas(tex_list, atlas_png)
    log(f"  {out_key}: {len(tex_list)} diffuse textures -> {[os.path.basename(p) if p else None for p, _ in tex_list]}")

    # Build a minimal Bip001 armature for the 6 limbs so arm-lowering and anchors work identically
    sc = bpy.context.scene
    ad = bpy.data.armatures.new(f"{out_key}_Arm")
    arm_obj = bpy.data.objects.new(f"{out_key}_Arm", ad)
    sc.collection.objects.link(arm_obj)
    bpy.context.view_layer.objects.active = arm_obj
    bpy.ops.object.mode_set(mode='EDIT')
    eb = ad.edit_bones

    min_z = float(verts[:, 2].min())
    max_z = float(verts[:, 2].max())
    raw_h = max(1e-4, max_z - min_z)

    p_pelvis = bpos("下半身", Vector((0, 0, min_z + raw_h * 0.50)))
    p_spine2 = bpos("上半身2", bpos("上半身", Vector((0, 0, min_z + raw_h * 0.68))))
    p_head   = bpos("頭", Vector((0, 0, min_z + raw_h * 0.80)))
    p_l_sh   = bpos("左腕", Vector((raw_h * 0.09, 0, min_z + raw_h * 0.74)))
    p_l_el   = bpos("左ひじ", p_l_sh + Vector((raw_h * 0.11, 0, -raw_h * 0.09)))
    p_l_hand = bpos("左手首", p_l_el + Vector((raw_h * 0.10, 0, -raw_h * 0.08)))
    p_l_fin  = bpos("左中指１", p_l_hand + (p_l_hand - p_l_el) * 0.35)
    p_r_sh   = bpos("右腕", Vector((-raw_h * 0.09, 0, min_z + raw_h * 0.74)))
    p_r_el   = bpos("右ひじ", p_r_sh + Vector((-raw_h * 0.11, 0, -raw_h * 0.09)))
    p_r_hand = bpos("右手首", p_r_el + Vector((-raw_h * 0.10, 0, -raw_h * 0.08)))
    p_r_fin  = bpos("右中指１", p_r_hand + (p_r_hand - p_r_el) * 0.35)
    p_l_hip  = bpos("左足", Vector((raw_h * 0.05, 0, min_z + raw_h * 0.50)))
    p_l_knee = bpos("左ひざ", Vector((raw_h * 0.05, 0, min_z + raw_h * 0.27)))
    p_l_foot = bpos("左足首", Vector((raw_h * 0.05, 0, min_z + raw_h * 0.04)))
    p_r_hip  = bpos("右足", Vector((-raw_h * 0.05, 0, min_z + raw_h * 0.50)))
    p_r_knee = bpos("右ひざ", Vector((-raw_h * 0.05, 0, min_z + raw_h * 0.27)))
    p_r_foot = bpos("右足首", Vector((-raw_h * 0.05, 0, min_z + raw_h * 0.04)))

    def mk_bone(name, head, tail, parent=None):
        b = eb.new(name)
        b.head = head
        b.tail = tail if (tail - head).length > 1e-4 else head + Vector((0, 0, 0.05))
        if parent:
            b.parent = eb[parent]
        return b

    mk_bone("Bip001 Pelvis", p_pelvis, p_spine2)
    mk_bone("Bip001 Spine2", p_spine2, p_head, "Bip001 Pelvis")
    mk_bone("Bip001 Head", p_head, p_head + Vector((0, 0, raw_h * 0.12)), "Bip001 Spine2")
    mk_bone("Bip001 L UpperArm", p_l_sh, p_l_el, "Bip001 Spine2")
    mk_bone("Bip001 L Forearm", p_l_el, p_l_hand, "Bip001 L UpperArm")
    mk_bone("Bip001 L Hand", p_l_hand, p_l_fin, "Bip001 L Forearm")
    mk_bone("Bip001 L Finger2", p_l_fin, p_l_fin + (p_l_fin - p_l_hand) * 0.5, "Bip001 L Hand")
    mk_bone("Bip001 R UpperArm", p_r_sh, p_r_el, "Bip001 Spine2")
    mk_bone("Bip001 R Forearm", p_r_el, p_r_hand, "Bip001 R UpperArm")
    mk_bone("Bip001 R Hand", p_r_hand, p_r_fin, "Bip001 R Forearm")
    mk_bone("Bip001 R Finger2", p_r_fin, p_r_fin + (p_r_fin - p_r_hand) * 0.5, "Bip001 R Hand")
    mk_bone("Bip001 L Thigh", p_l_hip, p_l_knee, "Bip001 Pelvis")
    mk_bone("Bip001 L Foot", p_l_foot, p_l_foot + Vector((0, -raw_h * 0.05, 0)), "Bip001 L Thigh")
    mk_bone("Bip001 R Thigh", p_r_hip, p_r_knee, "Bip001 Pelvis")
    mk_bone("Bip001 R Foot", p_r_foot, p_r_foot + Vector((0, -raw_h * 0.05, 0)), "Bip001 R Thigh")
    bpy.ops.object.mode_set(mode='OBJECT')

    limb_bone_names = [
        "Bip001 Head",
        "Bip001 Pelvis",
        "Bip001 R UpperArm",
        "Bip001 L UpperArm",
        "Bip001 R Thigh",
        "Bip001 L Thigh",
    ]
    pmx_bone_limb = [classify_pmx_bone(bones, i) for i in range(len(bones))]

    # Split triangles into Face mesh vs Body mesh
    face_tris, face_mat_idx = [], []
    body_tris, body_mat_idx = [], []
    bl_mats = {}
    for mn in mat_to_slot:
        bl_mats[mn] = bpy.data.materials.new(mn)

    face_mat_list, body_mat_list = [], []
    face_mlook, body_mlook = {}, {}

    cursor = 0
    for mn, _, fc in mats:
        tri_count = fc // 3
        if mn in skip_mats or mn not in mat_to_slot:
            cursor += fc
            continue
        is_f = any(t in mn for t in face_mat_tokens)
        if is_f:
            if mn not in face_mlook:
                face_mlook[mn] = len(face_mat_list)
                face_mat_list.append(bl_mats[mn])
            mi = face_mlook[mn]
            for k in range(tri_count):
                i0, i1, i2 = indices[cursor + k * 3: cursor + k * 3 + 3]
                if i0 != i1 and i1 != i2 and i2 != i0:
                    face_tris.append((i0, i2, i1) if flip_winding else (i0, i1, i2))
                    face_mat_idx.append(mi)
        else:
            if mn not in body_mlook:
                body_mlook[mn] = len(body_mat_list)
                body_mat_list.append(bl_mats[mn])
            mi = body_mlook[mn]
            for k in range(tri_count):
                i0, i1, i2 = indices[cursor + k * 3: cursor + k * 3 + 3]
                if i0 != i1 and i1 != i2 and i2 != i0:
                    body_tris.append((i0, i2, i1) if flip_winding else (i0, i1, i2))
                    body_mat_idx.append(mi)
        cursor += fc

    def make_bl_mesh(name, tris_in, mat_indices, mat_list):
        if not tris_in:
            return None
        arr = np.array(tris_in, dtype=np.int64)
        used = np.unique(arr)
        remap = np.full(len(verts), -1, dtype=np.int64)
        remap[used] = np.arange(len(used))
        remapped_tris = remap[arr]
        me = bpy.data.meshes.new(name)
        me.from_pydata(verts[used].tolist(), [], remapped_tris.tolist())
        for m in mat_list:
            me.materials.append(m)
        me.polygons.foreach_set("material_index", mat_indices)
        uv_l = me.uv_layers.new(name="UVMap")
        loops_v = np.empty(len(me.loops), dtype=np.int64)
        me.loops.foreach_get("vertex_index", loops_v)
        uv_l.data.foreach_set("uv", uvs[used][loops_v].ravel())
        me.update()

        ob = bpy.data.objects.new(name, me)
        sc.collection.objects.link(ob)
        vgs = [ob.vertex_groups.new(name=bn) for bn in limb_bone_names]
        for new_vi, orig_vi in enumerate(used):
            w_by_limb = [0.0] * 6
            for bi, w in weights[int(orig_vi)]:
                if 0 <= bi < len(pmx_bone_limb) and w > 1e-4:
                    w_by_limb[pmx_bone_limb[bi]] += w
            tot = sum(w_by_limb)
            if tot > 1e-4:
                for li in range(6):
                    if w_by_limb[li] > 1e-4:
                        vgs[li].add([new_vi], w_by_limb[li] / tot, 'REPLACE')
            else:
                vgs[LIMB_HEAD if name == "Face" else LIMB_BODY].add([new_vi], 1.0, 'REPLACE')
        ob.parent = arm_obj
        mod = ob.modifiers.new("Armature", 'ARMATURE')
        mod.object = arm_obj
        return ob

    keep_meshes = []
    f_ob = make_bl_mesh("Face", face_tris, face_mat_idx, face_mat_list)
    b_ob = make_bl_mesh("Body", body_tris, body_mat_idx, body_mat_list)
    if f_ob:
        keep_meshes.append(f_ob)
    if b_ob:
        keep_meshes.append(b_ob)

    target_height = BODY_TYPE_HEIGHT.get(body_type, 1.72)
    return export_armature_scene_to_gcm2(
        out_key, arm_obj, keep_meshes, mat_to_slot, uv_slots, target_height,
        atlas_png, render_preview=render_preview
    )


# ==============================================================================
# PART 3: GIMI PlayerCharacterData EXPORTER (16 5.x/6.x characters!)
# ==============================================================================
def find_gi_assets_fbx(folder_name):
    base = os.path.join(GI_ASSETS_ROOT, folder_name)
    def_dir = os.path.join(base, "Default") if os.path.isdir(os.path.join(base, "Default")) else base
    cands = []
    for root, _, files in os.walk(def_dir):
        if os.path.relpath(root, def_dir).count(os.sep) >= 2:
            continue
        for f in files:
            if f.lower().endswith(".fbx"):
                cands.append(os.path.join(root, f))
    cands.sort(key=lambda p: (0 if "avatar_" in os.path.basename(p).lower() else 1, len(os.path.basename(p))))
    return cands[0] if cands else None


def build_or_load_gimi_refs():
    """Builds cached body-type skeleton reference stats directly from GI-Assets FBXs (no staged .blends needed!)."""
    if os.path.isfile(GIMI_REFS_CACHE):
        with open(GIMI_REFS_CACHE, "r", encoding="utf-8") as f:
            raw = json.load(f)
        out = {}
        for t, entry in raw.items():
            core = {b: dict(c=np.array(v["c"]), s=v["s"], w=v["w"], k=v["k"]) for b, v in entry["core"].items()}
            out[t] = dict(core=core, models=entry["models"])
        return out

    log("Building GIMI skeleton reference tables from GI-Assets FBXs...")
    by_type = {t: [] for t in REF_MODELS_BY_TYPE}
    for btype, names in REF_MODELS_BY_TYPE.items():
        for cname in names:
            fbx = find_gi_assets_fbx(cname)
            if not fbx:
                continue
            bpy.ops.wm.read_factory_settings(use_empty=True)
            bpy.ops.import_scene.fbx(filepath=fbx, use_anim=False, use_image_search=False)
            arms = [o for o in bpy.data.objects if o.type == 'ARMATURE']
            if not arms:
                continue
            arm = arms[0]
            bpy.context.view_layer.update()
            mw_a = arm.matrix_world
            # GI-Assets FBXs imported into Blender often have 0.01 cm->m scale (head at z~0.013 instead of 1.33m)
            hb_check = arm.data.bones.get("Bip001 Head")
            unit_fix = 100.0 if (hb_check and (mw_a @ hb_check.head_local).z < 0.25) else 1.0
            # Measure weighted vertex centroids per Bip001 bone in Blender meter world space
            g_acc = {}
            for o in bpy.data.objects:
                if o.type != 'MESH':
                    continue
                nl = o.name.lower()
                if nl.startswith("ao_") or "collider" in nl or "effect" in nl or "eyestar" in nl or "weapon" in nl:
                    continue
                mw = o.matrix_world
                vg_names = [vg.name for vg in o.vertex_groups]
                for v in o.data.vertices:
                    p = (mw @ v.co) * unit_fix
                    pv = np.array([p.x, p.y, p.z], dtype=np.float64)
                    for g in v.groups:
                        if g.group < len(vg_names) and g.weight > 1e-4:
                            bn = vg_names[g.group]
                            if bn.startswith("Bip001"):
                                s = g_acc.setdefault(bn, [0.0, np.zeros(3)])
                                s[0] += g.weight
                                s[1] += g.weight * pv
            groups = {bn: dict(w=float(w), c=(c / max(w, 1e-9)).tolist()) for bn, (w, c) in g_acc.items() if w > 0.1}
            bones_dict = {}
            for b in arm.data.bones:
                if b.name.startswith("Bip001"):
                    h = (mw_a @ b.head_local) * unit_fix
                    t_ = (mw_a @ b.tail_local) * unit_fix
                    m = (mw_a @ b.matrix_local).to_3x3().normalized()
                    bones_dict[b.name] = dict(
                        head=[float(h.x), float(h.y), float(h.z)],
                        tail=[float(t_.x), float(t_.y), float(t_.z)],
                        parent=b.parent.name if (b.parent and b.parent.name.startswith("Bip001")) else None,
                        mat=[[float(m[r][c]) for c in range(3)] for r in range(3)],
                    )
            by_type[btype].append(dict(name=cname, fbx=fbx, type=btype, groups=groups, bones=bones_dict))
            log(f"  ref {btype}/{cname} (unit_fix={unit_fix}): {len(groups)} groups, {len(bones_dict)} core bones")

    raw_out = {}
    out = {}
    for t, lst in by_type.items():
        names_map = {}
        for r in lst:
            for n, g in r["groups"].items():
                names_map.setdefault(n, []).append((g["w"], g["c"]))
        core_raw, core_np = {}, {}
        for n, v in names_map.items():
            if len(v) < 0.5 * len(lst):
                continue
            C = np.array([c for _, c in v])
            med = np.median(C, 0)
            spread = float(np.median(np.linalg.norm(C - med, axis=1)))
            w_med = float(np.median([w for w, _ in v]))
            core_raw[n] = dict(c=med.tolist(), s=spread + 0.01, w=w_med, k=len(v))
            core_np[n] = dict(c=med, s=spread + 0.01, w=w_med, k=len(v))
        raw_out[t] = dict(core=core_raw, models=lst)
        out[t] = dict(core=core_np, models=lst)

    with open(GIMI_REFS_CACHE, "w", encoding="utf-8") as f:
        json.dump(raw_out, f)
    log(f"Saved GIMI refs cache -> {GIMI_REFS_CACHE}")
    return out


def seg_dist_np(P, a, b):
    ab = b - a
    denom = max(float(np.dot(ab, ab)), 1e-12)
    t = max(0.0, min(1.0, float(np.dot(P - a, ab)) / denom))
    return float(np.linalg.norm(P - (a + t * ab))), t


def export_gimi_model(out_key, gimi_name, refs, render_preview=False):
    ch_dir = os.path.join(GIMI_DL_DIR, gimi_name)
    hj_path = os.path.join(ch_dir, "hash.json")
    if not os.path.isfile(hj_path):
        log(f"SKIP {out_key}: missing {hj_path}")
        return None
    hj = json.load(open(hj_path, encoding="utf-8"))
    plist = gm.parts(ch_dir)

    cls_tex = {}
    for c in hj:
        cn = c.get("component_name", "")
        for cls, th in zip(c.get("object_classifications", []), c.get("texture_hashes", [])):
            cls_tex[(cn, cls)] = next((h for t, e, h in th if t == "Diffuse"), None)

    part_cls = {}
    for pname, _, _ in plist:
        for (cn, cls) in cls_tex:
            if pname.endswith(cn + cls) and (pname not in part_cls or len(cn + cls) > len("".join(part_cls[pname]))):
                part_cls[pname] = (cn, cls)

    # IMPORTANT: Keep Eyes! Only skip Face (no vb0), VFX glows, Lanterns, Masks, Weapons!
    skip_comp = re.compile(r"^(Face|NatlanFX|CapeGlow|Glow|Transparencies|Lantern|Mask|Weapon)$", re.IGNORECASE)
    plist = [t for t in plist if not skip_comp.match(part_cls.get(t[0], ("", ""))[0] or "")]
    if not plist:
        log(f"SKIP {out_key}: no valid parts")
        return None

    comps = {}
    for pname, ibp, vbp in plist:
        comps.setdefault(vbp, []).append((pname, ibp))
    sems = {vbp: gm.parse_vb(vbp) for vbp in comps}
    tris = {pname: gm.parse_ib(ibp)[2] for pname, ibp, _ in plist}

    def comp_stats(vbp):
        st = {}
        for pname, _ in comps[vbp]:
            for g, (w, c) in gm.group_stats(sems[vbp], tris[pname]).items():
                s = st.setdefault(g, [0.0, np.zeros(3)])
                s[0] += w
                s[1] += w * c
        return {g: (w, c / max(w, 1e-12)) for g, (w, c) in st.items()}

    def nverts_comp(vbp):
        return sum(len(np.unique(tris[p])) for p, _ in comps[vbp])

    main_vb = max(comps, key=nverts_comp)
    stats = {vbp: comp_stats(vbp) for vbp in comps}
    btype, main_map, trep, SCALE = gs.choose_type(stats[main_vb], refs)
    if trep[btype][0] > 3.0:
        btype, main_map, trep, SCALE = gs.choose_type(stats[main_vb], refs, scales=np.linspace(0.85, 1.25, 33))
        SCALE, main_map, _, _ = gs.refine_axes(stats[main_vb], refs[btype]["core"], SCALE)
    SCALE = np.broadcast_to(np.asarray(SCALE, float), (3,)).copy()
    stats_m = {vbp: {g: (w, c / SCALE) for g, (w, c) in stats[vbp].items()} for vbp in stats}
    core = refs[btype]["core"]
    maps = {main_vb: main_map}
    for vbp in comps:
        if vbp != main_vb:
            maps[vbp] = gs.match(stats_m[vbp], core)[0]

    # Pick closest reference model for core bone positions
    best = None
    for r in refs[btype]["models"]:
        d = [np.linalg.norm(np.array(r["groups"][b]["c"]) - stats_m[main_vb][g][1])
             for g, b in main_map.items() if b in r["groups"]]
        if len(d) >= 0.7 * max(1, len(main_map)):
            m = float(np.median(d))
            if best is None or m < best[0]:
                best = (m, r)
    ref = best[1] if best else refs[btype]["models"][0]
    log(f"  {out_key} ({gimi_name}): type={btype} scale={[round(float(x),3) for x in SCALE]} ref={ref['name']} parts={len(plist)}")

    # Resolve Diffuse.dds for every part + Face diffuse
    def find_dds(*patterns):
        for pat in patterns:
            hits = glob.glob(os.path.join(ch_dir, "**", pat), recursive=True)
            if hits:
                return hits[0]
        return None

    tex_list = []
    tex_to_idx = {}
    part_to_slot = {}
    for pname, _, _ in plist:
        dds = find_dds(f"{pname}Diffuse.dds")
        if not dds:
            # Share diffuse with another part that has the exact same diffuse hash
            h = cls_tex.get(part_cls.get(pname))
            if h:
                for p2, _, _ in plist:
                    if cls_tex.get(part_cls.get(p2)) == h:
                        dds = find_dds(f"{p2}Diffuse.dds")
                        if dds:
                            break
        if dds not in tex_to_idx:
            tex_to_idx[dds] = len(tex_list)
            tex_list.append((dds, True))  # GIMI DDS must be flipped vertically!
        part_to_slot[pname] = tex_to_idx[dds]

    face_dds = find_dds("*FaceHeadDiffuse.dds", "*FaceADiffuse.dds", "*Face*Diffuse.dds")
    if face_dds:
        if face_dds not in tex_to_idx:
            tex_to_idx[face_dds] = len(tex_list)
            tex_list.append((face_dds, True))
        face_slot = tex_to_idx[face_dds]
    else:
        face_slot = 0

    # Standalone Eyes*Diffuse.dds (e.g. Sandrone, which has EyesADiffuse.dds but no EyesA-ib mesh!)
    has_eyes_part = any(part_cls.get(p, ("", ""))[0].lower() == "eyes" for p, _, _ in plist)
    standalone_eyes_dds = None if has_eyes_part else find_dds("*EyesADiffuse.dds", "*Eyes*Diffuse.dds")
    standalone_eyes_slot = None
    if standalone_eyes_dds:
        if standalone_eyes_dds not in tex_to_idx:
            tex_to_idx[standalone_eyes_dds] = len(tex_list)
            tex_list.append((standalone_eyes_dds, True))
        standalone_eyes_slot = tex_to_idx[standalone_eyes_dds]

    os.makedirs(OUT_TEX_DIR, exist_ok=True)
    atlas_png = os.path.join(OUT_TEX_DIR, f"{out_key}.png")
    cols, rows, uv_slots = build_grid_atlas(tex_list, atlas_png)
    log(f"  {out_key}: {len(tex_list)} diffuse DDS -> {[os.path.basename(p) if p else None for p, _ in tex_list]}")

    # Build fresh Blender scene with reconstructed Bip001 + BFS extra bones
    bpy.ops.wm.read_factory_settings(use_empty=True)
    sc = bpy.context.scene
    ad = bpy.data.armatures.new(f"Arm_{out_key}")
    arm_obj = bpy.data.objects.new(f"Arm_{out_key}", ad)
    sc.collection.objects.link(arm_obj)
    bpy.context.view_layer.objects.active = arm_obj
    bpy.ops.object.mode_set(mode='EDIT')
    eb = ad.edit_bones
    B = ref["bones"]
    core_names = [n for n in B if n.startswith("Bip001")]
    for n in core_names:
        b = eb.new(n)
        b.head = Vector(np.array(B[n]["head"]) * SCALE)
        b.tail = Vector(np.array(B[n]["tail"]) * SCALE)
        if (b.tail - b.head).length < 1e-4:
            b.tail = b.head + Vector((0, 0.01, 0))
        M = np.array(B[n]["mat"])
        b.align_roll(Vector(M[:, 2]))
    for n in core_names:
        p = B[n]["parent"]
        while p and p not in eb:
            p = B[p]["parent"] if p in B else None
        if p:
            eb[n].parent = eb[p]

    # Reconstruct extra +GIMI bones via co-weight BFS
    names = {}
    extra_centroids = {}
    for ci, vbp in enumerate(sorted(comps, key=lambda v: v != main_vb)):
        sem = sems[vbp]
        m = maps[vbp]
        used = np.unique(np.concatenate([tris[p].ravel() for p, _ in comps[vbp]]))
        bi = sem["BLENDINDICES"][used].astype(np.int64)
        bw = sem["BLENDWEIGHT"][used]
        P, _ = gm.to_blender(sem)
        P = P[used]
        allg = sorted({int(g) for g, w in zip(bi.ravel(), bw.ravel()) if w > 0})
        for g in allg:
            if g in m:
                names[(vbp, g)] = m[g]
        co, jt = {}, {}
        for k in range(bi.shape[1]):
            for l in range(k + 1, bi.shape[1]):
                mk = (bw[:, k] > 0) & (bw[:, l] > 0)
                for v in np.nonzero(mk)[0]:
                    a, b2 = int(bi[v, k]), int(bi[v, l])
                    w = min(bw[v, k], bw[v, l])
                    for key in ((a, b2), (b2, a)):
                        co[key] = co.get(key, 0.0) + w
                        s = jt.setdefault(key, [0.0, np.zeros(3)])
                        s[0] += w
                        s[1] += w * P[v]
        cen = {g: stats[vbp][g][1] for g in allg if g in stats[vbp]}
        placed = {g for g in allg if g in m}
        todo = [g for g in allg if g not in m]
        parent_map = {}
        while todo:
            bestp = None
            near_core = None
            for g in todo:
                for p in placed:
                    w = co.get((g, p), 0.0)
                    if w > 0 and (bestp is None or w > bestp[0]):
                        bestp = (w, g, p)
            if bestp is None:
                g = max(todo, key=lambda q: stats[vbp].get(q, (0.0,))[0])
                dmin = None
                for bn in core_names:
                    if bn not in eb or bn == "Bip001":
                        continue
                    dist, _ = seg_dist_np(cen.get(g, np.zeros(3)), np.array(eb[bn].head), np.array(eb[bn].tail))
                    if dmin is None or dist < dmin[0]:
                        dmin = (dist, bn)
                parent_map[g] = None
                near_core = dmin[1] if dmin else "Bip001"
            else:
                _, g, p = bestp
                parent_map[g] = p
            placed.add(g)
            todo.remove(g)
            pname_ = names.get((vbp, parent_map[g])) if parent_map[g] is not None else (near_core or "Bip001")
            anc = pname_
            while anc and not anc.startswith("Bip001"):
                anc = eb[anc].parent.name if eb[anc].parent else None
            lab = (anc or "Bip001").replace("Bip001", "").strip().replace(" ", "") or "Root"
            bn = f"+GIMI{ci} {lab} {g:03d}"
            names[(vbp, g)] = bn
            c = cen.get(g, np.zeros(3))
            extra_centroids[bn] = c
            if parent_map[g] is not None and (g, parent_map[g]) in jt:
                w, s = jt[(g, parent_map[g])]
                head = s / w
            else:
                head = c
            dvec = c - head
            L = float(np.linalg.norm(dvec))
            if L < 0.005:
                pb = eb[pname_]
                dv = np.array(pb.tail - pb.head)
                dvec = dv / max(float(np.linalg.norm(dv)), 1e-9) * 0.02
            else:
                dvec = dvec / L * min(max(2 * L, 0.01), 0.15)
            b = eb.new(bn)
            b.head = Vector(head)
            b.tail = Vector(head + dvec)
            b.parent = eb[pname_] if pname_ in eb else None

    # limb_follow spatial check for +GIMI bones: ensure any extra bone tightly wrapping an arm/leg segment follows that limb!
    bone_override = {}
    limb_segs = []
    def add_seg(a_name, b_name, limb_id, min_t=0.15, max_d=0.085):
        if a_name in eb and b_name in eb:
            limb_segs.append((np.array(eb[a_name].head), np.array(eb[b_name].head), limb_id, min_t, max_d))
    add_seg("Bip001 L UpperArm", "Bip001 L Forearm", LIMB_LEFT_ARM, 0.18, 0.09)
    add_seg("Bip001 L Forearm",  "Bip001 L Hand",    LIMB_LEFT_ARM, 0.0,  0.09)
    add_seg("Bip001 R UpperArm", "Bip001 R Forearm", LIMB_RIGHT_ARM, 0.18, 0.09)
    add_seg("Bip001 R Forearm",  "Bip001 R Hand",    LIMB_RIGHT_ARM, 0.0,  0.09)

    for bn, c in extra_centroids.items():
        # Check if an extra bone hung on clavicle/spine is actually an arm-sleeve/bicep bone (like Varka!)
        if "Clavicle" in bn or "Spine" in bn:
            for a_pt, b_pt, lid, min_t, max_d in limb_segs:
                dist, t = seg_dist_np(c, a_pt, b_pt)
                if dist < max_d and t >= min_t:
                    bone_override[bn] = lid
                    # Also reparent in armature so 19-deg arm relaxation rotates it cleanly with the arm!
                    target_par = "Bip001 L UpperArm" if lid == LIMB_LEFT_ARM else "Bip001 R UpperArm"
                    if target_par in eb:
                        eb[bn].parent = eb[target_par]
                    break

    bpy.ops.object.mode_set(mode='OBJECT')

    # Build Blender meshes for all GIMI parts + track EyesA bounding box for Face alignment
    mat_to_slot = {}
    keep_meshes = []
    eyes_pts = []
    for vbp in comps:
        for pname, _ in comps[vbp]:
            ob = gm.build_mesh(bpy, pname, sems[vbp], tris[pname])
            for vg in ob.vertex_groups:
                g = int(vg.name.split()[1])
                vg.name = names.get((vbp, g), f"+GIMI unknown {g}")
            m = bpy.data.materials.new(f"Mat_{pname}")
            ob.data.materials.append(m)
            mat_to_slot[m.name] = part_to_slot[pname]
            sc.collection.objects.link(ob)
            ob.parent = arm_obj
            md = ob.modifiers.new("Armature", 'ARMATURE')
            md.object = arm_obj
            keep_meshes.append(ob)
            if part_cls.get(pname, ("", ""))[0].lower() == "eyes":
                for v in ob.data.vertices:
                    eyes_pts.append(v.co.copy())

    # Append matching Face + Face_Eye + Brow (+ Pupil if standalone EyesDiffuse.dds exists without Eyes mesh!)
    has_6x_eyes = len(eyes_pts) > 0
    donor_fbx = None
    if standalone_eyes_slot is not None:
        # Odette has a full-UV standalone 6.x Pupil mesh matching SandroneEyesADiffuse.dds!
        odette_fbx = FBX_MODELS["odette"][0]
        if os.path.isfile(odette_fbx):
            donor_fbx = odette_fbx
    if not donor_fbx and has_6x_eyes and btype in FACE_DONOR_6X_FBX and os.path.isfile(FACE_DONOR_6X_FBX[btype]):
        donor_fbx = FACE_DONOR_6X_FBX[btype]
    if not donor_fbx:
        donor_fbx = find_gi_assets_fbx(FACE_DONOR_5X[btype])

    if donor_fbx:
        # Import donor FBX into scene temporarily, extract ONLY Face / Face_Eye / Brow (+ Pupil if needed), delete everything else!
        existing_objs = set(bpy.data.objects)
        bpy.ops.import_scene.fbx(filepath=donor_fbx, use_anim=False, use_image_search=False)
        bpy.context.view_layer.update()
        new_objs = [o for o in bpy.data.objects if o not in existing_objs]
        donor_arm = next((o for o in new_objs if o.type == 'ARMATURE'), None)
        donor_head_pos = find_bone_world_pos(donor_arm, ["Bip001 Head", "Head"]) if donor_arm else None
        donor_unit_fix = 100.0 if (donor_head_pos and donor_head_pos.z < 0.25) else 1.0
        donor_pupil = next((o for o in new_objs if o.type == 'MESH' and o.name.lower() == "pupil"), None)
        want_face_names = {"face", "face_eye", "brow"}
        if standalone_eyes_slot is not None:
            want_face_names.add("pupil")
        donor_face_objs = [o for o in new_objs if o.type == 'MESH' and o.name.lower() in want_face_names]

        # Compute exact scale & translation aligning donor Face (in meters!) to this GIMI character's head/eyes!
        scale_mat = Matrix.Diagonal((float(SCALE[0]) * donor_unit_fix, float(SCALE[1]) * donor_unit_fix, float(SCALE[2]) * donor_unit_fix, 1.0))
        shift = Vector((0.0, 0.0, 0.0))
        if has_6x_eyes and donor_pupil:
            dp_pts = [scale_mat @ (donor_pupil.matrix_world @ v.co) for v in donor_pupil.data.vertices]
            dp_ctr = sum(dp_pts, Vector()) / max(1, len(dp_pts))
            ep_ctr = sum(eyes_pts, Vector()) / len(eyes_pts)
            shift = ep_ctr - dp_ctr
        elif has_6x_eyes and donor_face_objs:
            # Align donor Face_Eye (eyelashes/eye sockets) to GIMI EyesA center!
            fe_obj = next((o for o in donor_face_objs if o.name.lower() == "face_eye"), donor_face_objs[0])
            fe_pts = [scale_mat @ (fe_obj.matrix_world @ v.co) for v in fe_obj.data.vertices]
            fe_ctr = sum(fe_pts, Vector()) / max(1, len(fe_pts))
            ep_ctr = sum(eyes_pts, Vector()) / len(eyes_pts)
            shift = ep_ctr - fe_ctr
        elif donor_head_pos:
            gimi_head_pos = arm_obj.matrix_world @ arm_obj.data.bones["Bip001 Head"].head_local
            dh_scaled = scale_mat @ donor_head_pos
            shift = gimi_head_pos - dh_scaled

        log(f"  {out_key}: donor_face={os.path.basename(donor_fbx)} unit_fix={donor_unit_fix} shift={[round(x,4) for x in shift]} objs={[o.name for o in donor_face_objs]}")

        face_mat = bpy.data.materials.new(f"Mat_Face_{out_key}")
        mat_to_slot[face_mat.name] = face_slot
        pupil_mat = None
        if standalone_eyes_slot is not None:
            pupil_mat = bpy.data.materials.new(f"Mat_Pupil_{out_key}")
            mat_to_slot[pupil_mat.name] = standalone_eyes_slot

        for o in new_objs:
            if o in donor_face_objs:
                mw = o.matrix_world.copy()
                o.parent = None
                o.modifiers.clear()
                if o.data.shape_keys:
                    o.shape_key_clear()
                o.data.transform(Matrix.Translation(shift) @ scale_mat @ mw)
                o.matrix_world = Matrix.Identity(4)
                o.data.materials.clear()
                o.data.materials.append(pupil_mat if (pupil_mat and o.name.lower() == "pupil") else face_mat)
                # Lock all face verts cleanly to Bip001 Head
                o.vertex_groups.clear()
                vg = o.vertex_groups.new(name="Bip001 Head")
                vg.add(list(range(len(o.data.vertices))), 1.0, 'REPLACE')
                o.parent = arm_obj
                md = o.modifiers.new("Armature", 'ARMATURE')
                md.object = arm_obj
                keep_meshes.append(o)
            else:
                bpy.data.objects.remove(o, do_unlink=True)

    target_height = BODY_TYPE_HEIGHT.get(btype, 1.72)
    return export_armature_scene_to_gcm2(
        out_key, arm_obj, keep_meshes, mat_to_slot, uv_slots, target_height,
        atlas_png, bone_override_map=bone_override, render_preview=render_preview
    )


def main():
    argv = sys.argv
    args = argv[argv.index("--") + 1:] if "--" in argv else []
    preview = "--preview" in args
    mode = "all"
    if "--mode" in args:
        mode = args[args.index("--mode") + 1].lower()
    only = None
    if "--only" in args:
        only = {x.strip().lower() for x in args[args.index("--only") + 1].split(",") if x.strip()}

    new_anchors = {}
    ok, fail = [], []

    if mode in ("all", "fbx"):
        for k, (fbx_path, tex_dir, btype) in FBX_MODELS.items():
            if only and k not in only:
                continue
            log(f"=== FBX: {k} ===")
            anc = export_fbx_model(k, fbx_path, tex_dir, btype, render_preview=preview)
            if anc:
                new_anchors[k] = anc
                ok.append(k)
            else:
                fail.append(k)

    if mode in ("all", "pmx"):
        for k, (pmx_path, btype) in PMX_MODELS.items():
            if only and k not in only:
                continue
            log(f"=== PMX: {k} ===")
            anc = export_pmx_model(k, pmx_path, btype, render_preview=preview)
            if anc:
                new_anchors[k] = anc
                ok.append(k)
            else:
                fail.append(k)

    if mode in ("all", "gimi"):
        gimi_targets = [(k, gn) for k, gn in GIMI_MODELS.items() if (not only or k in only)]
        if gimi_targets:
            refs = build_or_load_gimi_refs()
            for k, gn in gimi_targets:
                log(f"=== GIMI: {k} ({gn}) ===")
                anc = export_gimi_model(k, gn, refs, render_preview=preview)
                if anc:
                    new_anchors[k] = anc
                    ok.append(k)
                else:
                    fail.append(k)

    if new_anchors:
        update_anchors_json(new_anchors)
    log(f"=== DONE: ok={len(ok)} {ok} | fail={len(fail)} {fail} ===")


if __name__ == "__main__":
    main()
