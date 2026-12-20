package com.genshincraft.model3d;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;

/**
 * Full-detail indexed 3D Genshin Impact weapon mesh parsed from Blender-exported {@code .gcweapon}
 * binary assets (gzipped {@code GCW1} format built directly from official GI-Assets weapon FBXs).
 * Pure JVM (zero Minecraft client references) so it can be unit-tested directly.
 *
 * Canonical local coordinates (right-handed, in blocks/meters, MC conventions -Y=up, -Z=forward):
 * - SWORD / CLAYMORE / POLEARM: grip at (0,0,0), blade tip along -Z, cutting edge along Y, flat along X.
 * - BOW: grip at (0,0,0), stave vertical along Y, bow belly facing -Z, bowstring at +Z.
 * - CATALYST: geometric center at (0,0,0), upright (-Y=top, +Y=pedestal).
 */
public final class Genshin3DWeaponData {
    public static final int CAT_SWORD = 0;
    public static final int CAT_CLAYMORE = 1;
    public static final int CAT_POLEARM = 2;
    public static final int CAT_BOW = 3;
    public static final int CAT_CATALYST = 4;

    public final int category;
    public final float length;
    public final int vertCount;
    public final int triCount;
    public final float[] pos;
    public final float[] norm;
    public final float[] uv;
    public final int[] indices;

    private Genshin3DWeaponData(int category, float length, int vertCount, int triCount,
                                float[] pos, float[] norm, float[] uv, int[] indices) {
        this.category = category;
        this.length = length;
        this.vertCount = vertCount;
        this.triCount = triCount;
        this.pos = pos;
        this.norm = norm;
        this.uv = uv;
        this.indices = indices;
    }

    public static Genshin3DWeaponData parse(InputStream rawGzipped) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(rawGzipped)))) {
            byte m0 = in.readByte();
            byte m1 = in.readByte();
            byte m2 = in.readByte();
            byte m3 = in.readByte();
            if (m0 != 'G' || m1 != 'C' || m2 != 'W' || m3 != '1') {
                throw new IOException("Unsupported .gcweapon header magic (expected GCW1)");
            }
            int category = in.readUnsignedByte();
            float length = in.readFloat();
            int vertCount = in.readInt();
            int triCount = in.readInt();
            if (vertCount <= 0 || vertCount > 65535 || triCount <= 0 || triCount > 120_000) {
                throw new IOException("Corrupt GCW1 counts: verts=" + vertCount + ", tris=" + triCount);
            }

            float[] pos = new float[vertCount * 3];
            float[] norm = new float[vertCount * 3];
            float[] uv = new float[vertCount * 2];

            for (int v = 0; v < vertCount; v++) {
                short sx = in.readShort();
                short sy = in.readShort();
                short sz = in.readShort();
                byte bnx = in.readByte();
                byte bny = in.readByte();
                byte bnz = in.readByte();
                int su = in.readUnsignedShort();
                int sv = in.readUnsignedShort();

                int p3 = v * 3;
                pos[p3]     = sx / 4096.0f;
                pos[p3 + 1] = sy / 4096.0f;
                pos[p3 + 2] = sz / 4096.0f;

                float nx = bnx / 127.0f;
                float ny = bny / 127.0f;
                float nz = bnz / 127.0f;
                float nLen = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (nLen > 1e-4f) {
                    nx /= nLen;
                    ny /= nLen;
                    nz /= nLen;
                } else {
                    nx = 0f;
                    ny = -1f;
                    nz = 0f;
                }
                norm[p3]     = nx;
                norm[p3 + 1] = ny;
                norm[p3 + 2] = nz;

                int u2 = v * 2;
                uv[u2]     = su / 65535.0f;
                uv[u2 + 1] = sv / 65535.0f;
            }

            int[] indices = new int[triCount * 3];
            for (int t = 0; t < triCount * 3; t++) {
                int idx = in.readUnsignedShort();
                if (idx >= vertCount) {
                    throw new IOException("Weapon triangle index out of range: " + idx + " >= " + vertCount);
                }
                indices[t] = idx;
            }

            return new Genshin3DWeaponData(category, length, vertCount, triCount, pos, norm, uv, indices);
        }
    }
}
