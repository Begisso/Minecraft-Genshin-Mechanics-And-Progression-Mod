"""
Lightweight headless Blender script that extracts exact 3D hand-grip (rHand, lHand) and
upper-back sheath (back) anchor coordinates for all 122 exported Genshin Impact character models,
using the EXACT same scale, feet_z, and 19-degree relaxed arm rest pose as export_genshin_3d_models.py.

Output:
  src/main/resources/assets/genshincraft/models3d/character_anchors.json
"""
import bpy
import os
import sys
import json
import math
from mathutils import Vector, Quaternion

GI_ASSETS_ROOT = r"D:\My Trash\GI-Assets-main\GI-Assets-main\Models\Characters"
OUT_JSON = r"D:\Genshin Minecraft\src\main\resources\assets\genshincraft\models3d\character_anchors.json"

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


def blender_to_mc(vec, feet_z, scale):
    return Vector((
        vec.x * scale,
        (feet_z - vec.z) * scale + 1.50,
        vec.y * scale
    ))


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


def extract_anchors(fbx_path):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bpy.ops.import_scene.fbx(filepath=fbx_path, use_anim=False, use_image_search=False)

    arm_objs = [o for o in bpy.data.objects if o.type == 'ARMATURE']
    if not arm_objs:
        return None
    arm_obj = arm_objs[0]

    keep_meshes = []
    for o in bpy.data.objects:
        if o.type != 'MESH' or len(o.data.polygons) == 0:
            continue
        nl = o.name.lower()
        if (nl.startswith("ao_") or "collider" in nl or "effectmesh" in nl or "eyestar" in nl
                or "weapon" in nl or "shadow" in nl or "outline" in nl):
            continue
        keep_meshes.append(o)
    if not keep_meshes:
        return None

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

    # Exact same 19-degree relaxed standing pose as export_genshin_3d_models.py!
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

    mw_arm = arm_obj.matrix_world

    def palm_point(hand_cands, finger_cands, fallback_x):
        hb = find_posed_bone(arm_obj, hand_cands)
        if not hb:
            return Vector((fallback_x, 0.0, min_z + raw_height * 0.45))
        wrist = mw_arm @ hb.head
        fb = find_posed_bone(arm_obj, finger_cands)
        if fb:
            fpos = mw_arm @ fb.head
            return wrist.lerp(fpos, 0.55)
        tail = mw_arm @ hb.tail
        return wrist.lerp(tail, 0.45)

    r_palm_w = palm_point(["Bip001 R Hand", "R Hand"], ["Bip001 R Finger2", "Bip001 R Finger1"], -raw_height * 0.16)
    l_palm_w = palm_point(["Bip001 L Hand", "L Hand"], ["Bip001 L Finger2", "Bip001 L Finger1"], +raw_height * 0.16)

    spine_pb = find_posed_bone(arm_obj, ["Bip001 Spine2", "Bip001 Spine1", "Spine2", "Spine1"])
    back_w = (mw_arm @ spine_pb.head) if spine_pb else Vector((0.0, 0.0, min_z + raw_height * 0.68))

    r_mc = blender_to_mc(r_palm_w, feet_z, scale)
    l_mc = blender_to_mc(l_palm_w, feet_z, scale)
    back_mc = blender_to_mc(back_w, feet_z, scale)
    # Place back-sheath cleanly floating behind the shoulder blades (+Z is behind character in MC!)
    back_mc.z += 0.175

    return {
        "rHand": [round(r_mc.x, 4), round(r_mc.y, 4), round(r_mc.z, 4)],
        "lHand": [round(l_mc.x, 4), round(l_mc.y, 4), round(l_mc.z, 4)],
        "back":  [round(back_mc.x, 4), round(back_mc.y, 4), round(back_mc.z, 4)],
        "height": round(target_height, 3),
    }


def main():
    skins_dir = r"D:\Genshin Minecraft\src\main\resources\assets\genshincraft\textures\skins"
    all_ids = sorted(
        f[:-4] for f in os.listdir(skins_dir)
        if f.endswith(".png") and not f.endswith("_alt.png")
    )
    anchors = {}
    for cid in all_ids:
        char_dir = find_char_folder(cid)
        if not char_dir:
            continue
        def_dir = os.path.join(char_dir, "Default") if os.path.isdir(os.path.join(char_dir, "Default")) else char_dir
        fbx = find_fbx(def_dir) or find_fbx(char_dir)
        if fbx:
            a = extract_anchors(fbx)
            if a:
                anchors[cid] = a
        if cid in ALT_SUBFOLDERS:
            alt_dir = os.path.join(char_dir, ALT_SUBFOLDERS[cid])
            if os.path.isdir(alt_dir):
                alt_fbx = find_fbx(alt_dir) or fbx
                if alt_fbx:
                    a = extract_anchors(alt_fbx)
                    if a:
                        anchors[f"{cid}_alt"] = a

    os.makedirs(os.path.dirname(OUT_JSON), exist_ok=True)
    with open(OUT_JSON, "w", encoding="utf-8") as f:
        json.dump(anchors, f, separators=(",", ":"), sort_keys=True)
    print(f"=== ANCHORS EXPORTED: {len(anchors)} models -> {OUT_JSON} ===")


if __name__ == "__main__":
    main()
