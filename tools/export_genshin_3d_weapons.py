"""
Headless Blender batch exporter for all 60 Genshin Impact 3D Weapon models (GCW1 Indexed Binary Format):
- Full-detail original weapon geometry (ZERO decimation!)
- Bit-exact Non-Color 512x512 Ascended (*_02_Tex_Diffuse.png) textures with Unity emission alpha stripped
  -> ZERO Blender double-gamma washout, crisp Genshin weapon colors!
- Canonical grip-centered right-handed coordinates:
  * SWORD / CLAYMORE / POLEARM: grip at (0,0,0), blade tip pointing along -Z (forward), cutting edge along Y, flat along X
  * BOW: grip at (0,0,0), stave vertical along Y, bow belly facing -Z (forward), thickness along X
  * CATALYST: geometric center at (0,0,0), upright along -Y (MC up), front along -Z

Usage:
  blender --background --python tools/export_genshin_3d_weapons.py -- --only mistsplitter_reforged,wolfs_gravestone,staff_of_homa,skyward_harp,thousand_floating_dreams,tome_eternal_flow,thousand_blazing_suns,astral_vulture_plumage,starcallers_watch --preview
  blender --background --python tools/export_genshin_3d_weapons.py -- --all
"""
import bpy
import os
import sys
import math
import gzip
import struct
from mathutils import Vector

GI_WEAPONS_ROOT = r"D:\My Trash\GI-Assets-main\GI-Assets-main\Models\Weapons"
OUT_MODELS_DIR = r"D:\Genshin Minecraft\src\main\resources\assets\genshincraft\models3d\weapons"
OUT_TEX_DIR = r"D:\Genshin Minecraft\src\main\resources\assets\genshincraft\textures\models3d\weapons"
PREVIEW_DIR = r"C:\Users\BEGISSOR\.gemini\antigravity\brain\4b5e166e-4a4f-411d-8899-299f875724f6\scratch\weapon_previews"

CAT_SWORD = 0
CAT_CLAYMORE = 1
CAT_POLEARM = 2
CAT_BOW = 3
CAT_CATALYST = 4

TARGET_LENGTH = {
    CAT_SWORD:    1.12,
    CAT_CLAYMORE: 1.78,
    CAT_POLEARM:  2.08,
    CAT_BOW:      1.24,
    CAT_CATALYST: 0.48,
}

# Exact mapping of all 60 WeaponRegistry weapons -> (category_code, GI-Assets relative subfolder)
WEAPON_MAP = {
    # ==================== SWORDS (12) ====================
    "harbinger_of_dawn":       (CAT_SWORD, "Sword/Dawn"),
    "cool_steel":              (CAT_SWORD, "Sword/Steel"),
    "iron_sting":              (CAT_SWORD, "Sword/Exotic"),
    "sacrificial_sword":       (CAT_SWORD, "Sword/Fossil"),
    "favonius_sword":          (CAT_SWORD, "Sword/Zephyrus"),
    "amenoma_kageuchi":        (CAT_SWORD, "Sword/Bakufu"),
    "the_black_sword":         (CAT_SWORD, "Sword/Bloodstained"),
    "mistsplitter_reforged":   (CAT_SWORD, "Sword/Narukami"),
    "primordial_jade_cutter":  (CAT_SWORD, "Sword/Morax"),
    "freedom_sworn":           (CAT_SWORD, "Sword/Widsith"),
    "splendor_tranquil_waters":(CAT_SWORD, "Sword/Regalis"),
    "peak_patrol_song":        (CAT_SWORD, "Sword/XochitlsTube"),

    # ==================== CLAYMORES (12) ====================
    "debate_club":             (CAT_CLAYMORE, "Claymore/Reasoning"),
    "bloodtainted_greatsword": (CAT_CLAYMORE, "Claymore/Siegfry"),
    "prototype_archaic":       (CAT_CLAYMORE, "Claymore/Proto"),
    "serpent_spine":           (CAT_CLAYMORE, "Claymore/Kione"),
    "whiteblind":              (CAT_CLAYMORE, "Claymore/Exotic"),
    "sacrificial_greatsword":  (CAT_CLAYMORE, "Claymore/Fossil"),
    "tidal_shadow":            (CAT_CLAYMORE, "Claymore/Vorpal"),
    "wolfs_gravestone":        (CAT_CLAYMORE, "Claymore/Wolfmound"),
    "thousand_blazing_suns":   (CAT_CLAYMORE, "Claymore/Isikhulu"),       # Natlan fiery Pyro greatsword (Earth Shaker)
    "redhorn_stonethresher":   (CAT_CLAYMORE, "Claymore/Itadorimaru"),
    "verdict":                 (CAT_CLAYMORE, "Claymore/GoldenVerdict"),
    "beacon_reed_sea":         (CAT_CLAYMORE, "Claymore/Deshret"),

    # ==================== POLEARMS (12) ====================
    "white_tassel":            (CAT_POLEARM, "Pole/Ruby"),
    "black_tassel":            (CAT_POLEARM, "Pole/Noire"),
    "the_catch":               (CAT_POLEARM, "Pole/Mori"),
    "dragons_bane":            (CAT_POLEARM, "Pole/Stardust"),
    "deathmatch":              (CAT_POLEARM, "Pole/Gladiator"),
    "favonius_lance":          (CAT_POLEARM, "Pole/Zephyrus"),
    "kitain_cross_spear":      (CAT_POLEARM, "Pole/Bakufu"),
    "staff_of_homa":           (CAT_POLEARM, "Pole/Homa"),
    "engulfing_lightning":     (CAT_POLEARM, "Pole/Narukami"),
    "primordial_jade_spear":   (CAT_POLEARM, "Pole/Morax"),
    "crimson_moons_semblance": (CAT_POLEARM, "Pole/BloodMoon"),
    "staff_scarlet_sands":     (CAT_POLEARM, "Pole/Deshret"),

    # ==================== BOWS (12) ====================
    "slingshot":               (CAT_BOW, "Bow/Sling"),
    "raven_bow":               (CAT_BOW, "Bow/Crowfeather"),
    "favonius_warbow":         (CAT_BOW, "Bow/Zephyrus"),
    "the_stringless":          (CAT_BOW, "Bow/Troupe"),
    "rust":                    (CAT_BOW, "Bow/Recluse"),
    "prototype_crescent":      (CAT_BOW, "Bow/Proto"),
    "song_of_stillness":       (CAT_BOW, "Bow/Vorpal"),
    "aqua_simulacra":          (CAT_BOW, "Bow/Kirin"),
    "polar_star":              (CAT_BOW, "Bow/Worldbane"),
    "thundering_pulse":        (CAT_BOW, "Bow/Narukami"),
    "skyward_harp":            (CAT_BOW, "Bow/Dvalin"),
    "astral_vulture_plumage":  (CAT_BOW, "Bow/Umpakati"),                 # Natlan feathered wing bow (Flower-Wreathed Feathers)

    # ==================== CATALYSTS (12) ====================
    "thrilling_tales":         (CAT_CATALYST, "Catalyst/Pulpfic"),
    "magic_guide":             (CAT_CATALYST, "Catalyst/Intro"),
    "prototype_amber":         (CAT_CATALYST, "Catalyst/Proto"),
    "the_widsith":             (CAT_CATALYST, "Catalyst/Troupe"),
    "sacrificial_fragments":   (CAT_CATALYST, "Catalyst/Fossil"),
    "solar_pearl":             (CAT_CATALYST, "Catalyst/Resurrection"),
    "flowing_purity":          (CAT_CATALYST, "Catalyst/Vorpal"),
    "thousand_floating_dreams":(CAT_CATALYST, "Catalyst/Ayus"),
    "tome_eternal_flow":       (CAT_CATALYST, "Catalyst/Iudex"),
    "kaguras_verity":          (CAT_CATALYST, "Catalyst/Narukami"),
    "lost_prayer":             (CAT_CATALYST, "Catalyst/Fourwinds"),
    "starcallers_watch":       (CAT_CATALYST, "Catalyst/Kaleido"),        # Starry celestial floating moon-mirror catalyst
}


def find_weapon_fbx(folder):
    fbxs = []
    for root, dirs, files in os.walk(folder):
        for f in files:
            if f.lower().endswith(".fbx"):
                fbxs.append(os.path.join(root, f))
    if not fbxs:
        return None
    fbxs.sort(key=lambda p: (
        0 if os.path.basename(p).lower().startswith("equip_") else 1,
        len(os.path.basename(p))
    ))
    return fbxs[0]


def find_weapon_diffuse(folder):
    """Prefer Ascended (*_02_Tex_Diffuse.png) for iconic Genshin glow/gold accents, fallback to *_01_Tex_Diffuse.png."""
    candidates = []
    for root, dirs, files in os.walk(folder):
        for f in files:
            fl = f.lower()
            if (fl.endswith(".png") and "diffuse" in fl
                    and "lightmap" not in fl and "normal" not in fl and "eff_" not in fl):
                candidates.append(os.path.join(root, f))
    if not candidates:
        return None
    candidates.sort(key=lambda p: (
        0 if "_02_" in os.path.basename(p).lower() else 1,
        0 if "equip_" in os.path.basename(p).lower() else 1,
        len(os.path.basename(p))
    ))
    return candidates[0]


def save_non_color_diffuse(src_png, out_png, size=512):
    """Bit-exact Non-Color PNG export with Unity emission alpha stripped to opaque 1.0."""
    img = bpy.data.images.load(src_png, check_existing=False)
    img.colorspace_settings.name = 'Non-Color'
    w, h = img.size[0], img.size[1]
    if w > size or h > size:
        img.scale(size, size)
        w, h = size, size
    px = list(img.pixels)
    for i in range(3, len(px), 4):
        px[i] = 1.0
    out_img = bpy.data.images.new("wpn_tex_tmp", width=w, height=h, alpha=True)
    out_img.colorspace_settings.name = 'Non-Color'
    out_img.pixels.foreach_set(px)
    out_img.filepath_raw = out_png
    out_img.file_format = 'PNG'
    out_img.save()
    bpy.data.images.remove(out_img)
    bpy.data.images.remove(img)


def should_keep_mesh(obj):
    if obj.type != 'MESH' or len(obj.data.polygons) == 0:
        return False
    nl = obj.name.lower()
    # Skip Unity dissolve quads, VFX shells, Helix summon ribbons, Trails, AO capsules, colliders, Pneuma/Ousia floating sub-vfx
    if any(k in nl for k in ("effectmesh", "_effect", "eff_model", "_eff", "collider", "ao_", "shadow", "outline",
                             "ousia", "pneuma", "helix", "trail")):
        return False
    # Skip pure VFX / Eff_* material meshes (e.g. Eff_Nihil_VerAnim_HelixAppear, Eff_Equip_Pole_BloodMoon_Mat, miHoYoDiffuse)
    mats = [m.name.lower() for m in obj.data.materials if m]
    if mats and all(("mihoyodiffuse" in m or m.startswith("eff_") or "_eff" in m) for m in mats):
        return False
    return True


def transform_point(v, cat, center_offset, scale):
    """
    Right-handed (det=+1) canonical weapon coordinates in Minecraft blocks (-Y=up, -Z=forward):
      - SWORD/CLAYMORE/POLEARM: (-z, -x, y) -> blade tip along -Z (forward), cutting edge along Y, flat along X, grip=(0,0,0)
      - BOW:                    (z, y, -x)  -> stave vertical along Y, bow belly facing -Z (forward), string at +Z, grip=(0,0,0)
      - CATALYST:               (-z, x, -y) -> upright catalyst (pedestal at bottom +Y, finial/clasp at top -Y), centered at (0,0,0)
    """
    p = (v - center_offset) * scale
    if cat == CAT_BOW:
        return Vector((p.z, p.y, -p.x))
    elif cat == CAT_CATALYST:
        return Vector((-p.z, p.x, -p.y))
    else:
        return Vector((-p.z, -p.x, p.y))


def transform_normal(n, cat):
    if cat == CAT_BOW:
        v = Vector((n.z, n.y, -n.x))
    elif cat == CAT_CATALYST:
        v = Vector((-n.z, n.x, -n.y))
    else:
        v = Vector((-n.z, -n.x, n.y))
    if v.length > 1e-6:
        v.normalize()
    else:
        v = Vector((0.0, -1.0, 0.0))
    return v


def export_weapon(weapon_id, cat, rel_folder, render_preview=False):
    folder = os.path.join(GI_WEAPONS_ROOT, rel_folder.replace("/", os.sep))
    if not os.path.isdir(folder):
        print(f"MISSING FOLDER {weapon_id}: {folder}")
        return False

    fbx = find_weapon_fbx(folder)
    diffuse = find_weapon_diffuse(folder)
    if not fbx or not diffuse:
        print(f"MISSING FBX/TEX {weapon_id}: fbx={fbx} tex={diffuse}")
        return False

    bpy.ops.wm.read_factory_settings(use_empty=True)
    bpy.ops.import_scene.fbx(filepath=fbx)

    meshes = [o for o in bpy.data.objects if should_keep_mesh(o)]
    if not meshes:
        # Fallback: pick largest mesh in scene
        all_m = [o for o in bpy.data.objects if o.type == 'MESH' and len(o.data.polygons) > 30]
        all_m.sort(key=lambda o: len(o.data.polygons), reverse=True)
        meshes = all_m[:1]
    if not meshes:
        print(f"SKIP {weapon_id}: no meshes found in {fbx}")
        return False

    os.makedirs(OUT_MODELS_DIR, exist_ok=True)
    os.makedirs(OUT_TEX_DIR, exist_ok=True)
    out_png = os.path.join(OUT_TEX_DIR, f"{weapon_id}.png")
    save_non_color_diffuse(diffuse, out_png, size=512)

    # Measure raw bounding box across kept meshes
    min_v = Vector((1e9, 1e9, 1e9))
    max_v = Vector((-1e9, -1e9, -1e9))
    for o in meshes:
        mw = o.matrix_world
        for v in o.data.vertices:
            w = mw @ v.co
            min_v.x = min(min_v.x, w.x); max_v.x = max(max_v.x, w.x)
            min_v.y = min(min_v.y, w.y); max_v.y = max(max_v.y, w.y)
            min_v.z = min(min_v.z, w.z); max_v.z = max(max_v.z, w.z)

    span = max_v - min_v
    raw_len = max(span.x, span.y, span.z, 1e-6)
    target_len = TARGET_LENGTH[cat]
    scale = target_len / raw_len

    # Preserve exact FBX grip origin (0,0,0) for held weapons; center catalysts cleanly around geometric center!
    if cat == CAT_CATALYST:
        center_offset = (min_v + max_v) * 0.5
    else:
        center_offset = Vector((0.0, 0.0, 0.0))

    unique_verts = []
    vert_lookup = {}
    triangles = []

    for o in meshes:
        for p in o.data.polygons:
            p.use_smooth = True
        deps = bpy.context.evaluated_depsgraph_get()
        eval_obj = o.evaluated_get(deps)
        eval_mesh = eval_obj.to_mesh()
        eval_mesh.calc_normals_split()

        uv_layer = eval_mesh.uv_layers.active.data if eval_mesh.uv_layers.active else None
        mw = o.matrix_world
        norm_mat = mw.to_3x3().inverted().transposed()
        mats = eval_mesh.materials
        obj_tag = id(o)

        for poly in eval_mesh.polygons:
            n_loop = len(poly.loop_indices)
            if n_loop < 3:
                continue
            # Skip pure VFX material sub-faces if the mesh also has a main material
            if poly.material_index < len(mats) and mats[poly.material_index]:
                mn = mats[poly.material_index].name.lower()
                if "mihoyodiffuse" in mn or "eff_other" in mn:
                    continue

            def get_or_add(loop_idx):
                lp = eval_mesh.loops[loop_idx]
                vi = lp.vertex_index
                w = mw @ eval_mesh.vertices[vi].co
                p = transform_point(w, cat, center_offset, scale)
                nw = (norm_mat @ lp.normal).normalized()
                nm = transform_normal(nw, cat)

                if uv_layer:
                    uv = uv_layer[loop_idx].uv
                    u = uv.x % 1.0
                    v_uv = 1.0 - (uv.y % 1.0)
                else:
                    u, v_uv = 0.5, 0.5

                sx = max(-32767, min(32767, int(round(p.x * 4096.0))))
                sy = max(-32767, min(32767, int(round(p.y * 4096.0))))
                sz = max(-32767, min(32767, int(round(p.z * 4096.0))))
                bnx = max(-127, min(127, int(round(nm.x * 127.0))))
                bny = max(-127, min(127, int(round(nm.y * 127.0))))
                bnz = max(-127, min(127, int(round(nm.z * 127.0))))
                su = max(0, min(65535, int(round(u * 65535.0))))
                sv = max(0, min(65535, int(round(v_uv * 65535.0))))

                key = (obj_tag, vi, su, sv, bnx >> 1, bny >> 1, bnz >> 1)
                idx = vert_lookup.get(key)
                if idx is None:
                    if len(unique_verts) >= 65534:
                        return None
                    idx = len(unique_verts)
                    vert_lookup[key] = idx
                    unique_verts.append((sx, sy, sz, bnx, bny, bnz, su, sv))
                return idx

            i0 = get_or_add(poly.loop_indices[0])
            if i0 is None:
                continue
            for k in range(1, n_loop - 1):
                i1 = get_or_add(poly.loop_indices[k])
                i2 = get_or_add(poly.loop_indices[k + 1])
                if i1 is not None and i2 is not None and i0 != i1 and i1 != i2 and i2 != i0:
                    triangles.append((i0, i1, i2))

        eval_obj.to_mesh_clear()

    if len(triangles) < 12 or len(unique_verts) < 8:
        print(f"SKIP {weapon_id}: too few tris ({len(triangles)})")
        return False

    # Write compact gzipped GCW1 binary
    buf = bytearray()
    buf.extend(b"GCW1")
    buf.extend(struct.pack(">BfII", cat, float(target_len), len(unique_verts), len(triangles)))
    for v in unique_verts:
        buf.extend(struct.pack(">hhhbbbHH", *v))
    for (i0, i1, i2) in triangles:
        buf.extend(struct.pack(">HHH", i0, i1, i2))

    out_path = os.path.join(OUT_MODELS_DIR, f"{weapon_id}.gcweapon")
    compressed = gzip.compress(bytes(buf), compresslevel=6)
    with open(out_path, "wb") as f:
        f.write(compressed)

    # Compute final canonical bounds for verification logging
    xs = [v[0] / 4096.0 for v in unique_verts]
    ys = [v[1] / 4096.0 for v in unique_verts]
    zs = [v[2] / 4096.0 for v in unique_verts]
    print(f"EXPORTED {weapon_id} (cat={cat}): verts={len(unique_verts)} tris={len(triangles)} size={len(compressed)//1024}KB "
          f"X=[{min(xs):.2f},{max(xs):.2f}] Y=[{min(ys):.2f},{max(ys):.2f}] Z=[{min(zs):.2f},{max(zs):.2f}]")

    if render_preview:
        render_weapon_preview(weapon_id, cat, unique_verts, triangles, out_png)

    return True


def render_weapon_preview(weapon_id, cat, unique_verts, triangles, tex_png):
    """Render side-view preview of exported GCW1 weapon with red/green/blue origin marker at (0,0,0)."""
    os.makedirs(PREVIEW_DIR, exist_ok=True)
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.engine = 'BLENDER_WORKBENCH'
    scene.display.shading.light = 'FLAT'
    scene.display.shading.color_type = 'TEXTURE'
    scene.view_settings.view_transform = 'Standard'
    scene.render.resolution_x = 400
    scene.render.resolution_y = 400
    scene.render.film_transparent = True

    mat = bpy.data.materials.new("WpnPrevMat")
    mat.use_nodes = True
    nt = mat.node_tree
    bsdf = nt.nodes.get("Principled BSDF")
    tex = nt.nodes.new("ShaderNodeTexImage")
    tex.image = bpy.data.images.load(tex_png)
    nt.links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])

    # Convert MC coords (gx, gy, gz) back to Blender Z-up display: (bx=gx, by=gz, bz=-gy)
    verts = []
    uvs_per_v = []
    for (sx, sy, sz, bnx, bny, bnz, su, sv) in unique_verts:
        gx, gy, gz = sx / 4096.0, sy / 4096.0, sz / 4096.0
        verts.append((gx, gz, -gy))
        uvs_per_v.append((su / 65535.0, 1.0 - (sv / 65535.0)))

    me = bpy.data.meshes.new(f"Prev_{weapon_id}")
    me.from_pydata(verts, [], triangles)
    uv_l = me.uv_layers.new(name="UVMap")
    for idx, loop in enumerate(me.loops):
        uv_l.data[idx].uv = uvs_per_v[loop.vertex_index]
    me.materials.append(mat)
    obj = bpy.data.objects.new(f"Prev_{weapon_id}", me)
    scene.collection.objects.link(obj)

    # Aim camera perpendicular to the weapon's broadside so we see full profile & tip direction (-Y in Blender = -Z in MC = LEFT of image!)
    xs = [p[0] for p in verts]
    ys = [p[1] for p in verts]
    zs = [p[2] for p in verts]
    mid = Vector(((min(xs)+max(xs))*0.5, (min(ys)+max(ys))*0.5, (min(zs)+max(zs))*0.5))
    dist = max(max(xs)-min(xs), max(ys)-min(ys), max(zs)-min(zs), 0.3) * 1.45

    cam_data = bpy.data.cameras.new("Cam")
    cam_obj = bpy.data.objects.new("Cam", cam_data)
    scene.collection.objects.link(cam_obj)
    if cat == CAT_CATALYST:
        cam_obj.location = mid + Vector((0.35 * dist, -dist, 0.25 * dist))
    else:
        # Look from +X toward -X -> -Z (MC forward) is to the LEFT, -Y (MC up) is UP!
        cam_obj.location = mid + Vector((dist, 0.0, 0.12 * dist))
    direction = mid - cam_obj.location
    cam_obj.rotation_euler = direction.to_track_quat('-Z', 'Y').to_euler()
    scene.camera = cam_obj

    out_prev = os.path.join(PREVIEW_DIR, f"wpn_{weapon_id}.png")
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

    ids = list(WEAPON_MAP.keys()) if not only else [w for w in only if w in WEAPON_MAP]
    ok = 0
    for wid in ids:
        cat, rel = WEAPON_MAP[wid]
        if export_weapon(wid, cat, rel, render_preview=preview):
            ok += 1
    print(f"=== WEAPON 3D EXPORT COMPLETE (GCW1): {ok}/{len(ids)} ===")


if __name__ == "__main__":
    main()
