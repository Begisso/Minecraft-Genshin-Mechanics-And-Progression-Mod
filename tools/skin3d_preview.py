"""
Render a Minecraft player skin (64x64 or HD 128x128) as a 3D model with a voxel-extruded outer layer
("3D skin layers" look) from 5 sides.

  blender -b --factory-startup --python tools/skin3d_preview.py -- <skin.png> <out_dir>
"""
import bpy
import math
import os
import sys

import numpy as np
from mathutils import Vector

argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
SKIN = os.path.abspath(argv[0])
OUT_DIR = os.path.abspath(argv[1]) if len(argv) > 1 else os.path.join(os.path.dirname(SKIN), "preview3d")
KEY = os.path.splitext(os.path.basename(SKIN))[0]
os.makedirs(OUT_DIR, exist_ok=True)

img = bpy.data.images.load(SKIN)
TW, TH = img.size
S = TW // 64                       # texels per model pixel (1 = vanilla, 2 = HD 128x128)
t = 1.0 / S                        # texel size in model pixels
px = np.empty(TW * TH * 4, dtype=np.float32)
img.pixels.foreach_get(px)
px = px.reshape(TH, TW, 4)[::-1]   # top-down rows

# slim (3px) arms if the last 2 columns of the right-arm strip are empty
slim = px[20 * S:32 * S, 54 * S:56 * S, 3].max() < 0.01
AW = 3 if slim else 4
print(f"Skin {KEY}: {TW}x{TH}, scale {S}x, {'slim' if slim else 'wide'} arms")

# part: (inner uv, outer uv, size w,h,d, min corner x,y(front),z, outer voxel depth)
PARTS = [
    ("head", (0, 0), (32, 0), (8, 8, 8), (-4, -4, 24), 1.0),
    ("body", (16, 16), (16, 32), (8, 12, 4), (-4, -2, 12), 0.5),
    ("arm_r", (40, 16), (40, 32), (AW, 12, 4), (-4 - AW, -2, 12), 0.5),
    ("arm_l", (32, 48), (48, 48), (AW, 12, 4), (4, -2, 12), 0.5),
    ("leg_r", (0, 16), (0, 32), (4, 12, 4), (-4, -2, 0), 0.5),
    ("leg_l", (16, 48), (0, 48), (4, 12, 4), (0, -2, 0), 0.5),
]
SHADE = {"front": 0.92, "back": 0.80, "right": 0.78, "left": 0.86, "top": 1.0, "bottom": 0.6}


def box_faces(uv, size, mn):
    """Yield (name, tex_x, tex_y, n_i, n_j, O, U, V, N) per face, in texels / model px."""
    u, v = uv; w, h, d = size
    x0, y0, z0 = mn; x1, y1, z1 = x0 + w, y0 + d, z0 + h
    T = lambda a, b: (a * S, b * S)
    yield ("top", *T(u + d, v), w * S, d * S, (x0, y1, z1), (t, 0, 0), (0, -t, 0), (0, 0, 1))
    yield ("bottom", *T(u + d + w, v), w * S, d * S, (x0, y0, z0), (t, 0, 0), (0, t, 0), (0, 0, -1))
    yield ("right", *T(u, v + d), d * S, h * S, (x0, y1, z1), (0, -t, 0), (0, 0, -t), (-1, 0, 0))
    yield ("front", *T(u + d, v + d), w * S, h * S, (x0, y0, z1), (t, 0, 0), (0, 0, -t), (0, -1, 0))
    yield ("left", *T(u + d + w, v + d), d * S, h * S, (x1, y0, z1), (0, t, 0), (0, 0, -t), (1, 0, 0))
    yield ("back", *T(u + 2 * d + w, v + d), w * S, h * S, (x1, y1, z1), (-t, 0, 0), (0, 0, -t), (0, 1, 0))


verts, faces, cols = [], [], []
nv = 0


def add_quads(c0, c1, c2, c3, rgb):
    global nv
    n = len(c0)
    verts.append(np.stack([c0, c1, c2, c3], axis=1).reshape(-1, 3))
    faces.append(np.arange(n * 4).reshape(n, 4) + nv)
    cols.append(np.repeat(rgb, 4, axis=0))
    nv += n * 4


for name, uv_in, uv_out, size, mn, depth in PARTS:
    for layer, uv in (("inner", uv_in), ("outer", uv_out)):
        for fname, tx, ty, ni, nj, O, U, V, N in box_faces(uv, size, mn):
            O, U, V, N = map(np.array, (O, U, V, N))
            I, J = np.meshgrid(np.arange(ni), np.arange(nj), indexing="xy")
            I, J = I.ravel(), J.ravel()
            tex = px[ty + J, tx + I]
            if layer == "outer":
                m = tex[:, 3] > 0.5
                I, J, tex = I[m], J[m], tex[m]
                if not len(I):
                    continue
            base = O + I[:, None] * U + J[:, None] * V
            a, b, c, dd = base, base + U, base + U + V, base + V
            rgb = tex[:, :3]
            if layer == "inner":
                add_quads(a, b, c, dd, rgb * SHADE[fname])
                continue
            # outer layer -> one voxel per texel, sitting on top of the inner surface
            e0 = N * 0.01
            e1 = N * depth
            A0, B0, C0, D0 = a + e0, b + e0, c + e0, dd + e0
            A1, B1, C1, D1 = a + e1, b + e1, c + e1, dd + e1
            sh_out = SHADE[fname]
            add_quads(A1, B1, C1, D1, rgb * sh_out)                 # outward cap
            side = 0.82
            add_quads(A0, B0, B1, A1, rgb * side)                   # 4 walls
            add_quads(B0, C0, C1, B1, rgb * side)
            add_quads(C0, D0, D1, C1, rgb * side)
            add_quads(D0, A0, A1, D1, rgb * side)

V_ = np.concatenate(verts); F_ = np.concatenate(faces); C_ = np.clip(np.concatenate(cols), 0, 1)
print(f"Quads: {len(F_)}")

scene = bpy.context.scene
for o in list(scene.objects):
    bpy.data.objects.remove(o, do_unlink=True)
me = bpy.data.meshes.new(f"{KEY}_3d")
me.vertices.add(len(V_)); me.vertices.foreach_set("co", (V_ / 16.0).astype(np.float32).ravel())
me.loops.add(len(F_) * 4); me.loops.foreach_set("vertex_index", F_.ravel().astype(np.int32))
me.polygons.add(len(F_)); me.polygons.foreach_set("loop_start", (np.arange(len(F_)) * 4).astype(np.int32))
me.update(); me.validate()
attr = me.color_attributes.new("Col", "BYTE_COLOR", "CORNER")
attr.data.foreach_set("color_srgb", np.concatenate([C_, np.ones((len(C_), 1))], 1).astype(np.float32).ravel())
me.color_attributes.active_color = attr
obj = bpy.data.objects.new(f"{KEY}_3d", me)
scene.collection.objects.link(obj)

# ---------------------------------------------------------------- render
scene.render.engine = "BLENDER_WORKBENCH"
sh = scene.display.shading
sh.light = "FLAT"
ids = [i.identifier for i in sh.bl_rna.properties["color_type"].enum_items]
sh.color_type = "VERTEX" if "VERTEX" in ids else "ATTRIBUTE"
scene.view_settings.view_transform = "Standard"
scene.render.film_transparent = True
RES_X, RES_Y = 640, 900
scene.render.resolution_x, scene.render.resolution_y = RES_X, RES_Y
scene.render.resolution_percentage = 100

Vm = V_ / 16.0
target = Vector(((Vm[:, 0].min() + Vm[:, 0].max()) / 2, 0.0, (Vm[:, 2].min() + Vm[:, 2].max()) / 2))
span = Vm[:, 2].max() - Vm[:, 2].min()
cam_data = bpy.data.cameras.new("Cam"); cam_data.type = "ORTHO"
cam_data.sensor_fit = "VERTICAL"; cam_data.ortho_scale = span * 1.12
cam = bpy.data.objects.new("Cam", cam_data); scene.collection.objects.link(cam); scene.camera = cam

VIEWS = [("front", 0.0, 0.0), ("diagonal", 35.0, 15.0), ("left", 90.0, 0.0),
         ("back", 180.0, 0.0), ("right", -90.0, 0.0)]
paths = []
for name, yaw, pitch in VIEWS:
    ya, pa = math.radians(yaw), math.radians(pitch)
    d = Vector((math.sin(ya) * math.cos(pa), -math.cos(ya) * math.cos(pa), math.sin(pa)))
    cam.location = target + d * 8.0
    cam.rotation_euler = (target - cam.location).to_track_quat("-Z", "Y").to_euler()
    p = os.path.join(OUT_DIR, f"{KEY}_3d_{name}.png")
    scene.render.filepath = p
    bpy.ops.render.render(write_still=True)
    paths.append(p)

sheet = np.zeros((RES_Y, RES_X * len(paths), 4), dtype=np.float32); sheet[..., :3] = 0.86; sheet[..., 3] = 1
for i, p in enumerate(paths):
    im = bpy.data.images.load(p)
    a = np.empty(RES_X * RES_Y * 4, dtype=np.float32); im.pixels.foreach_get(a)
    a = a.reshape(RES_Y, RES_X, 4); al = a[..., 3:4]
    blk = sheet[:, i * RES_X:(i + 1) * RES_X]; blk[..., :3] = a[..., :3] * al + blk[..., :3] * (1 - al)
out = bpy.data.images.new("sheet", RES_X * len(paths), RES_Y, alpha=True)
out.pixels.foreach_set(sheet.ravel())
out.filepath_raw = os.path.join(OUT_DIR, f"{KEY}_3d_sheet.png"); out.file_format = "PNG"; out.save()
print("SHEET", out.filepath_raw)
