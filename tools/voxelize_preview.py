"""
Voxelize an existing GCM2 .gcmodel (+ its atlas texture) into a blocky low-poly
"Minecraft-style" version and render 5 preview views (front, back, left, right, diagonal).

Run with Blender:
  blender -b --factory-startup --python tools/voxelize_preview.py -- <key> [voxels_tall]
"""
import bpy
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
VOXELS_TALL = int(argv[1]) if len(argv) > 1 else 72
OUT_DIR = os.path.join(ROOT, "previews", f"{KEY}_lowpoly")
os.makedirs(OUT_DIR, exist_ok=True)


# ---------------------------------------------------------------- load GCM2
def load_gcm2(path):
    data = gzip.decompress(open(path, "rb").read())
    assert data[:4] == b"GCM2", data[:4]
    off = 4
    (height,) = struct.unpack_from(">f", data, off); off += 4
    off += 6 * 12  # limb pivots
    nv, nt = struct.unpack_from(">II", data, off); off += 8
    vdt = np.dtype([("x", ">i2"), ("y", ">i2"), ("z", ">i2"),
                    ("nx", "i1"), ("ny", "i1"), ("nz", "i1"),
                    ("u", ">u2"), ("v", ">u2"), ("limb", "u1"), ("w", "u1")])
    verts = np.frombuffer(data, dtype=vdt, count=nv, offset=off); off += nv * vdt.itemsize
    tris = np.frombuffer(data, dtype=">u2", count=nt * 3, offset=off).reshape(-1, 3).astype(np.int64)
    # MC model space -> Blender (Z up), same mapping as the exporter preview
    mx = verts["x"].astype(np.float64) / 4096.0
    my = verts["y"].astype(np.float64) / 4096.0
    mz = verts["z"].astype(np.float64) / 4096.0
    pos = np.stack([mx, mz, 1.5 - my], axis=1)
    uv = np.stack([verts["u"] / 65535.0, verts["v"] / 65535.0], axis=1)  # v is top-down
    nrm = np.stack([verts["nx"], verts["nz"], -verts["ny"].astype(np.float64)], axis=1) / 127.0
    return height, pos, uv, nrm, tris


model_path = os.path.join(ASSETS, "models3d", f"{KEY}.gcmodel")
tex_path = os.path.join(ASSETS, "textures", "models3d", f"{KEY}.png")
height, pos, uv, nrm, tris = load_gcm2(model_path)
print(f"Loaded {KEY}: {len(pos)} verts, {len(tris)} tris, h={height:.3f}")

img = bpy.data.images.load(tex_path)
W, H = img.size
px = np.empty(W * H * 4, dtype=np.float32)
img.pixels.foreach_get(px)
px = px.reshape(H, W, 4)  # rows bottom-up

# ---------------------------------------------------------------- sample surface
zmin, zmax = pos[:, 2].min(), pos[:, 2].max()
vox = (zmax - zmin) / VOXELS_TALL
origin = pos.min(axis=0) - vox

a, b, c = pos[tris[:, 0]], pos[tris[:, 1]], pos[tris[:, 2]]
area = 0.5 * np.linalg.norm(np.cross(b - a, c - a), axis=1)
n_samp = np.clip(np.ceil(area / (vox * vox) * 12.0).astype(np.int64) + 3, 3, 4000)
tri_idx = np.repeat(np.arange(len(tris)), n_samp)
rng = np.random.default_rng(7)
r1 = rng.random(len(tri_idx)); r2 = rng.random(len(tri_idx))
flip = r1 + r2 > 1.0
r1[flip] = 1.0 - r1[flip]; r2[flip] = 1.0 - r2[flip]
w0 = 1.0 - r1 - r2
t = tris[tri_idx]
P = pos[t[:, 0]] * w0[:, None] + pos[t[:, 1]] * r1[:, None] + pos[t[:, 2]] * r2[:, None]
UV = uv[t[:, 0]] * w0[:, None] + uv[t[:, 1]] * r1[:, None] + uv[t[:, 2]] * r2[:, None]
N = nrm[t[:, 0]] * w0[:, None] + nrm[t[:, 1]] * r1[:, None] + nrm[t[:, 2]] * r2[:, None]
N /= np.maximum(np.linalg.norm(N, axis=1, keepdims=True), 1e-6)
print(f"Samples: {len(P)}")

ix = np.clip((UV[:, 0] * W).astype(np.int64), 0, W - 1)
iy = np.clip(((1.0 - UV[:, 1]) * H).astype(np.int64), 0, H - 1)
col = px[iy, ix]
keep = col[:, 3] > 0.5
P, col, N = P[keep], col[keep, :3], N[keep]

g = np.floor((P - origin) / vox).astype(np.int64)
dims = g.max(axis=0) + 2
vid = (g[:, 0] * dims[1] + g[:, 1]) * dims[2] + g[:, 2]

# Pick the most common (quantized) colour per voxel -> crisp, non-muddy blocks
q = np.clip((col * 31.0 + 0.5).astype(np.int64), 0, 31)
qk = (q[:, 0] << 10) | (q[:, 1] << 5) | q[:, 2]
def mode_colour(vids, keys):
    combo = vids * 32768 + keys
    uc, cnt = np.unique(combo, return_counts=True)
    ids = uc // 32768
    order = np.lexsort((-cnt, ids))
    ids, uc = ids[order], uc[order]
    first = np.ones(len(ids), dtype=bool); first[1:] = ids[1:] != ids[:-1]
    qs = uc[first] % 32768
    return ids[first], np.stack([(qs >> 10) & 31, (qs >> 5) & 31, qs & 31], axis=1) / 31.0


vox_ids, vox_col = mode_colour(vid, qk)

gz = vox_ids % dims[2]; gy = (vox_ids // dims[2]) % dims[1]; gx = vox_ids // (dims[1] * dims[2])
grid = np.zeros(dims, dtype=bool)
grid[gx, gy, gz] = True
print(f"Voxels: {len(vox_ids)} grid={tuple(dims)} voxel={vox:.4f}")

# ---------------------------------------------------------------- build cube mesh (exposed faces only)
FACES = [  # (neighbor offset, 4 corner offsets CCW seen from outside, shade)
    ((1, 0, 0), [(1, 0, 0), (1, 1, 0), (1, 1, 1), (1, 0, 1)], 0.80),
    ((-1, 0, 0), [(0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1)], 0.80),
    ((0, 1, 0), [(1, 1, 0), (0, 1, 0), (0, 1, 1), (1, 1, 1)], 0.88),
    ((0, -1, 0), [(0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1)], 0.95),
    ((0, 0, 1), [(0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1)], 1.00),
    ((0, 0, -1), [(0, 1, 0), (1, 1, 0), (1, 0, 0), (0, 0, 0)], 0.60),
]
gi = np.stack([gx, gy, gz], axis=1)
all_v, all_f, all_c = [], [], []
nbase = 0
for off, corners, shade in FACES:
    nb = gi + np.array(off)
    exposed = ~grid[nb[:, 0], nb[:, 1], nb[:, 2]]
    cells = gi[exposed]
    # Colour each exposed face from the samples whose surface actually faces that way,
    # so inner layers (body under clothes, backs of cloth) don't bleed through.
    dvec = np.array(off, dtype=np.float64)
    m = (N @ dvec) > 0.25
    fid, fcol = mode_colour(vid[m], qk[m])
    ev = vox_ids[exposed]
    pos_i = np.clip(np.searchsorted(fid, ev), 0, max(len(fid) - 1, 0))
    hit = (fid[pos_i] == ev) if len(fid) else np.zeros(len(ev), bool)
    cc = np.where(hit[:, None], fcol[pos_i] if len(fid) else 0, vox_col[exposed]) * shade
    n = len(cells)
    if n == 0:
        continue
    co = np.array(corners)
    v = (cells[:, None, :] + co[None, :, :]).reshape(-1, 3) * vox + origin
    all_v.append(v)
    all_f.append(np.arange(n * 4).reshape(n, 4) + nbase)
    all_c.append(np.repeat(cc, 4, axis=0))
    nbase += n * 4
V = np.concatenate(all_v); F = np.concatenate(all_f); C = np.concatenate(all_c)
print(f"Faces: {len(F)}")

me = bpy.data.meshes.new(f"{KEY}_voxel")
me.vertices.add(len(V)); me.vertices.foreach_set("co", V.astype(np.float32).ravel())
me.loops.add(len(F) * 4); me.loops.foreach_set("vertex_index", F.ravel().astype(np.int32))
me.polygons.add(len(F))
me.polygons.foreach_set("loop_start", (np.arange(len(F)) * 4).astype(np.int32))
me.update(); me.validate()
attr = me.color_attributes.new("Col", "BYTE_COLOR", "CORNER")
rgba = np.concatenate([C, np.ones((len(C), 1))], axis=1).astype(np.float32)
attr.data.foreach_set("color_srgb", rgba.ravel())
me.color_attributes.active_color = attr

scene = bpy.context.scene
for o in list(scene.objects):
    bpy.data.objects.remove(o, do_unlink=True)
obj = bpy.data.objects.new(f"{KEY}_voxel", me)
scene.collection.objects.link(obj)

# ---------------------------------------------------------------- render
scene.render.engine = "BLENDER_WORKBENCH"
scene.display.shading.light = "FLAT"
scene.display.shading.color_type = "VERTEX" if "VERTEX" in [i.identifier for i in scene.display.shading.bl_rna.properties["color_type"].enum_items] else "ATTRIBUTE"
scene.display.shading.show_object_outline = False
scene.view_settings.view_transform = "Standard"
scene.render.film_transparent = True
RES_X, RES_Y = 640, 900
scene.render.resolution_x, scene.render.resolution_y = RES_X, RES_Y
scene.render.resolution_percentage = 100

cx, cy = (V[:, 0].min() + V[:, 0].max()) / 2, (V[:, 1].min() + V[:, 1].max()) / 2
cz = (V[:, 2].min() + V[:, 2].max()) / 2
span = V[:, 2].max() - V[:, 2].min()
cam_data = bpy.data.cameras.new("Cam")
cam_data.type = "ORTHO"
cam_data.ortho_scale = span * 1.12 * max(1.0, RES_X / RES_Y) / min(1.0, RES_X / RES_Y) * (RES_X / RES_Y if RES_X < RES_Y else 1)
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
target = Vector((cx, cy, cz))
paths = []
for name, yaw, pitch in VIEWS:
    ya, pa = math.radians(yaw), math.radians(pitch)
    d = Vector((math.sin(ya) * math.cos(pa), -math.cos(ya) * math.cos(pa), math.sin(pa)))
    cam.location = target + d * 6.0
    cam.rotation_euler = (target - cam.location).to_track_quat("-Z", "Y").to_euler()
    p = os.path.join(OUT_DIR, f"{KEY}_lowpoly_{name}.png")
    scene.render.filepath = p
    bpy.ops.render.render(write_still=True)
    paths.append((name, p))
    print("RENDERED", p)

# ---------------------------------------------------------------- contact sheet
sheet = np.zeros((RES_Y, RES_X * len(paths), 4), dtype=np.float32)
sheet[..., :3] = 0.86; sheet[..., 3] = 1.0
for i, (name, p) in enumerate(paths):
    im = bpy.data.images.load(p)
    a_ = np.empty(RES_X * RES_Y * 4, dtype=np.float32); im.pixels.foreach_get(a_)
    a_ = a_.reshape(RES_Y, RES_X, 4)
    al = a_[..., 3:4]
    blk = sheet[:, i * RES_X:(i + 1) * RES_X]
    blk[..., :3] = a_[..., :3] * al + blk[..., :3] * (1 - al)
out_img = bpy.data.images.new("sheet", RES_X * len(paths), RES_Y, alpha=True)
out_img.pixels.foreach_set(sheet.ravel())
out_img.filepath_raw = os.path.join(OUT_DIR, f"{KEY}_lowpoly_sheet.png")
out_img.file_format = "PNG"
out_img.save()
print("SHEET", out_img.filepath_raw)

bpy.ops.wm.save_as_mainfile(filepath=os.path.join(OUT_DIR, f"{KEY}_lowpoly.blend"))
print("DONE")
