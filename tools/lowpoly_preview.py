"""
Turn an existing GCM2 .gcmodel (+ its atlas texture) into a low-poly, flat-shaded version
(Blender Decimate, UVs/texture preserved) and render 5 preview views.

Run with Blender:
  blender -b --factory-startup --python tools/lowpoly_preview.py -- <key> [target_tris]
"""
import bpy
import bmesh
import gzip
import math
import os
import struct
import sys

import numpy as np
from mathutils import Vector

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "genshincraft")

argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
KEY = argv[0] if argv else "barbara"
TARGET_TRIS = int(argv[1]) if len(argv) > 1 else 2000
FACE_TRIS = int(argv[2]) if len(argv) > 2 else 1200  # face/eyes/brows get their own, gentler budget
OUT_DIR = os.path.join(ROOT, "previews", f"{KEY}_lowpoly")
os.makedirs(OUT_DIR, exist_ok=True)


def load_gcm2(path):
    data = gzip.decompress(open(path, "rb").read())
    assert data[:4] == b"GCM2", data[:4]
    off = 4 + 4 + 6 * 12
    nv, nt = struct.unpack_from(">II", data, off); off += 8
    vdt = np.dtype([("x", ">i2"), ("y", ">i2"), ("z", ">i2"),
                    ("nx", "i1"), ("ny", "i1"), ("nz", "i1"),
                    ("u", ">u2"), ("v", ">u2"), ("limb", "u1"), ("w", "u1")])
    verts = np.frombuffer(data, dtype=vdt, count=nv, offset=off); off += nv * vdt.itemsize
    tris = np.frombuffer(data, dtype=">u2", count=nt * 3, offset=off).reshape(-1, 3).astype(np.int64)
    pos = np.stack([verts["x"] / 4096.0, verts["z"] / 4096.0, 1.5 - verts["y"] / 4096.0], axis=1)
    uv = np.stack([verts["u"] / 65535.0, 1.0 - verts["v"] / 65535.0], axis=1)  # Blender UV (bottom-up)
    face = ((verts["limb"] >> 6) & 1).astype(bool)
    return pos, uv, tris, face


pos, uv, tris, face = load_gcm2(os.path.join(ASSETS, "models3d", f"{KEY}.gcmodel"))
print(f"Loaded {KEY}: {len(pos)} verts, {len(tris)} tris")

scene = bpy.context.scene
for o in list(scene.objects):
    bpy.data.objects.remove(o, do_unlink=True)

# Centre the model on X so the decimator's X-mirror symmetry lines up with the face.
face_x = pos[face, 0]
cx = 0.5 * (face_x.min() + face_x.max()) if len(face_x) else 0.0
pos = pos.copy(); pos[:, 0] -= cx


def make_mesh(name, tri_sel):
    me = bpy.data.meshes.new(name)
    me.from_pydata(pos.tolist(), [], tris[tri_sel].tolist())
    uvl = me.uv_layers.new(name="UVMap")
    loop_vi = np.empty(len(me.loops), dtype=np.int32)
    me.loops.foreach_get("vertex_index", loop_vi)
    uvl.data.foreach_set("uv", uv[loop_vi].astype(np.float32).ravel())
    bm = bmesh.new(); bm.from_mesh(me)
    bmesh.ops.delete(bm, geom=[v for v in bm.verts if not v.link_faces], context="VERTS")
    bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-4)
    bm.to_mesh(me); bm.free()
    ob = bpy.data.objects.new(name, me)
    scene.collection.objects.link(ob)
    return ob


def select_only(*obs, active=None):
    for o in scene.objects:
        if o is not None and o.visible_get():
            o.select_set(False)
    for o in obs:
        o.select_set(True)
    bpy.context.view_layer.objects.active = active or obs[0]


src_img = bpy.data.images.load(os.path.join(ASSETS, "textures", "models3d", f"{KEY}.png"))
src_mat = bpy.data.materials.new("SourceEmit")
src_mat.use_nodes = True
snt = src_mat.node_tree
snt.nodes.clear()
s_tex = snt.nodes.new("ShaderNodeTexImage"); s_tex.image = src_img
s_em = snt.nodes.new("ShaderNodeEmission")
s_out = snt.nodes.new("ShaderNodeOutputMaterial")
snt.links.new(s_tex.outputs["Color"], s_em.inputs["Color"])
snt.links.new(s_em.outputs["Emission"], s_out.inputs["Surface"])

scene.render.engine = "CYCLES"
scene.cycles.device = "CPU"
scene.cycles.samples = 4
scene.render.bake.margin = 6


def lowpoly_part(name, tri_sel, target, tex_res):
    """Decimate a copy of the high-poly part, give it fresh UVs, and bake the original texture onto it.
    The eyes/mouth then come purely from the texture, so they stay round no matter how few polygons."""
    hi = make_mesh(f"{name}_hi", tri_sel)
    hi.data.materials.append(src_mat)
    lo = make_mesh(f"{name}_lo", tri_sel)
    select_only(lo)
    src = len(lo.data.polygons)
    mod = lo.modifiers.new("Decimate", "DECIMATE")
    mod.decimate_type = "COLLAPSE"
    mod.ratio = min(1.0, target / float(src))
    mod.use_collapse_triangulate = True
    mod.use_symmetry = True
    mod.symmetry_axis = "X"
    bpy.ops.object.modifier_apply(modifier=mod.name)
    for p in lo.data.polygons:
        p.use_smooth = False
    print(f"{name}: {src} -> {len(lo.data.polygons)} tris")

    # Fresh non-overlapping UVs for the low-poly mesh
    bake_uv = lo.data.uv_layers.new(name="Bake")
    lo.data.uv_layers.active = bake_uv
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.uv.smart_project(angle_limit=math.radians(60), island_margin=0.004)
    bpy.ops.object.mode_set(mode="OBJECT")
    lo.data.uv_layers.remove(lo.data.uv_layers["UVMap"])
    bake_uv.active_render = True

    img = bpy.data.images.new(f"{name}_baked", tex_res, tex_res, alpha=False)
    mat = bpy.data.materials.new(f"{name}_mat")
    mat.use_nodes = True
    nt = mat.node_tree
    bsdf = nt.nodes.get("Principled BSDF")
    tex = nt.nodes.new("ShaderNodeTexImage"); tex.image = img
    nt.links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])
    nt.nodes.active = tex
    lo.data.materials.append(mat)

    select_only(hi, lo, active=lo)
    bpy.ops.object.bake(type="EMIT", use_selected_to_active=True,
                        cage_extrusion=0.02, max_ray_distance=0.05, margin=6)
    img.filepath_raw = os.path.join(OUT_DIR, f"{name}_baked.png")
    img.file_format = "PNG"; img.save()
    hi.hide_render = True; hi.hide_set(True)
    return lo


face_tri = face[tris[:, 0]]
body = lowpoly_part(f"{KEY}_body", ~face_tri, TARGET_TRIS, 1024)
head = lowpoly_part(f"{KEY}_face", face_tri, FACE_TRIS, 512)
obj, me = body, body.data
print(f"Total: {len(body.data.polygons) + len(head.data.polygons)} tris")
# for camera framing
me_all = [body.data, head.data]

# ---------------------------------------------------------------- render
scene.render.engine = "BLENDER_WORKBENCH"
sh = scene.display.shading
sh.light = "STUDIO"
sh.color_type = "TEXTURE"
sh.show_object_outline = False
sh.show_specular_highlight = False
scene.view_settings.view_transform = "Standard"
scene.render.film_transparent = True
RES_X, RES_Y = 640, 900
scene.render.resolution_x, scene.render.resolution_y = RES_X, RES_Y
scene.render.resolution_percentage = 100

co = np.empty(len(me.vertices) * 3, dtype=np.float64)
me.vertices.foreach_get("co", co); V = co.reshape(-1, 3)
target = Vector(((V[:, 0].min() + V[:, 0].max()) / 2, (V[:, 1].min() + V[:, 1].max()) / 2,
                 (V[:, 2].min() + V[:, 2].max()) / 2))
span = V[:, 2].max() - V[:, 2].min()
cam_data = bpy.data.cameras.new("Cam")
cam_data.type = "ORTHO"
cam_data.sensor_fit = "VERTICAL"
cam_data.ortho_scale = span * 1.10
cam = bpy.data.objects.new("Cam", cam_data)
scene.collection.objects.link(cam)
scene.camera = cam

VIEWS = [  # character faces -Y
    ("front", 0.0, 0.0),
    ("diagonal", 40.0, 12.0),
    ("left", 90.0, 0.0),    # character's left side
    ("back", 180.0, 0.0),
    ("right", -90.0, 0.0),  # character's right side
]
paths = []
for name, yaw, pitch in VIEWS:
    ya, pa = math.radians(yaw), math.radians(pitch)
    d = Vector((math.sin(ya) * math.cos(pa), -math.cos(ya) * math.cos(pa), math.sin(pa)))
    cam.location = target + d * 6.0
    cam.rotation_euler = (target - cam.location).to_track_quat("-Z", "Y").to_euler()
    p = os.path.join(OUT_DIR, f"{KEY}_lowpoly_{name}.png")
    scene.render.filepath = p
    bpy.ops.render.render(write_still=True)
    paths.append(p)

# close-up of the face for checking symmetry / artifacts
hz = V[:, 2].max()
cam.location = Vector((0.0, -6.0, hz - 0.13)); cam.rotation_euler = (math.pi / 2, 0, 0)
cam_data.ortho_scale = 0.38
scene.render.resolution_x = scene.render.resolution_y = 640
scene.render.filepath = os.path.join(OUT_DIR, f"{KEY}_lowpoly_face.png")
bpy.ops.render.render(write_still=True)
scene.render.resolution_x, scene.render.resolution_y = RES_X, RES_Y

sheet = np.zeros((RES_Y, RES_X * len(paths), 4), dtype=np.float32)
sheet[..., :3] = 0.86; sheet[..., 3] = 1.0
for i, p in enumerate(paths):
    im = bpy.data.images.load(p)
    a = np.empty(RES_X * RES_Y * 4, dtype=np.float32); im.pixels.foreach_get(a)
    a = a.reshape(RES_Y, RES_X, 4); al = a[..., 3:4]
    blk = sheet[:, i * RES_X:(i + 1) * RES_X]
    blk[..., :3] = a[..., :3] * al + blk[..., :3] * (1 - al)
out = bpy.data.images.new("sheet", RES_X * len(paths), RES_Y, alpha=True)
out.pixels.foreach_set(sheet.ravel())
out.filepath_raw = os.path.join(OUT_DIR, f"{KEY}_lowpoly_sheet.png")
out.file_format = "PNG"; out.save()
print("SHEET", out.filepath_raw)
bpy.ops.wm.save_as_mainfile(filepath=os.path.join(OUT_DIR, f"{KEY}_lowpoly.blend"))
print("DONE")
