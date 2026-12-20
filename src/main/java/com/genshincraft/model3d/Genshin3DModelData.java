package com.genshincraft.model3d;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;

/**
 * Full-detail indexed 2-bone Linear Blend Skinned 3D character mesh parsed from Blender-exported
 * {@code .gcmodel} binary assets (gzipped {@code GCM2} format built directly from official
 * Genshin Impact FBX models with ZERO decimation on faces/eyes/bodies and real bone weights).
 * Pure JVM (zero Minecraft client references) so it can be unit-tested directly.
 */
public final class Genshin3DModelData {
    public static final int LIMB_HEAD = 0;
    public static final int LIMB_BODY = 1;
    public static final int LIMB_RIGHT_ARM = 2;
    public static final int LIMB_LEFT_ARM = 3;
    public static final int LIMB_RIGHT_LEG = 4;
    public static final int LIMB_LEFT_LEG = 5;
    public static final int LIMB_COUNT = 6;

    public final float height;
    public final float[] pivotX;
    public final float[] pivotY;
    public final float[] pivotZ;
    public final int vertCount;
    public final int triCount;
    /** Rest-pose model-space positions: 3 floats per vertex (x, y, z). */
    public final float[] pos;
    /** Smooth rest-pose normals: 3 floats per vertex (nx, ny, nz). */
    public final float[] norm;
    /** 1024x1024 2x2 diffuse atlas UVs: 2 floats per vertex (u, v). */
    public final float[] uv;
    /** Primary & secondary bone limb indices (0..5) per vertex. */
    public final byte[] limb0;
    public final byte[] limb1;
    /** Primary bone weight in [0..1]; secondary weight is (1.0f - w0[v]). */
    public final float[] w0;
    /** True for Face / Face_Eye / Brow vertices so they receive crisp luminous Genshin face shading. */
    public final boolean[] isFace;
    /** Triangle vertex indices: 3 ints per triangle. */
    public final int[] indices;

    private Genshin3DModelData(float height, float[] pivotX, float[] pivotY, float[] pivotZ,
                               int vertCount, int triCount,
                               float[] pos, float[] norm, float[] uv,
                               byte[] limb0, byte[] limb1, float[] w0, boolean[] isFace,
                               int[] indices) {
        this.height = height;
        this.pivotX = pivotX;
        this.pivotY = pivotY;
        this.pivotZ = pivotZ;
        this.vertCount = vertCount;
        this.triCount = triCount;
        this.pos = pos;
        this.norm = norm;
        this.uv = uv;
        this.limb0 = limb0;
        this.limb1 = limb1;
        this.w0 = w0;
        this.isFace = isFace;
        this.indices = indices;
    }

    public static Genshin3DModelData parse(InputStream rawGzipped) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(rawGzipped)))) {
            byte m0 = in.readByte();
            byte m1 = in.readByte();
            byte m2 = in.readByte();
            byte m3 = in.readByte();
            if (m0 != 'G' || m1 != 'C' || m2 != 'M' || m3 != '2') {
                throw new IOException("Unsupported .gcmodel header magic (expected GCM2)");
            }
            float height = in.readFloat();
            float[] pivX = new float[LIMB_COUNT];
            float[] pivY = new float[LIMB_COUNT];
            float[] pivZ = new float[LIMB_COUNT];
            for (int li = 0; li < LIMB_COUNT; li++) {
                pivX[li] = in.readFloat();
                pivY[li] = in.readFloat();
                pivZ[li] = in.readFloat();
            }
            int vertCount = in.readInt();
            int triCount = in.readInt();
            if (vertCount <= 0 || vertCount > 65535 || triCount <= 0 || triCount > 120_000) {
                throw new IOException("Corrupt GCM2 counts: verts=" + vertCount + ", tris=" + triCount);
            }

            float[] pos = new float[vertCount * 3];
            float[] norm = new float[vertCount * 3];
            float[] uv = new float[vertCount * 2];
            byte[] limb0 = new byte[vertCount];
            byte[] limb1 = new byte[vertCount];
            float[] w0 = new float[vertCount];
            boolean[] isFace = new boolean[vertCount];

            for (int v = 0; v < vertCount; v++) {
                short sx = in.readShort();
                short sy = in.readShort();
                short sz = in.readShort();
                byte bnx = in.readByte();
                byte bny = in.readByte();
                byte bnz = in.readByte();
                int su = in.readUnsignedShort();
                int sv = in.readUnsignedShort();
                int packedLimbs = in.readUnsignedByte();
                int w0Byte = in.readUnsignedByte();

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

                int l0 = packedLimbs & 0x7;
                int l1 = (packedLimbs >> 3) & 0x7;
                if (l0 >= LIMB_COUNT) l0 = LIMB_BODY;
                if (l1 >= LIMB_COUNT) l1 = l0;
                limb0[v] = (byte) l0;
                limb1[v] = (byte) l1;
                isFace[v] = ((packedLimbs >> 6) & 1) != 0;
                w0[v] = w0Byte / 255.0f;
            }

            int[] indices = new int[triCount * 3];
            for (int t = 0; t < triCount * 3; t++) {
                int idx = in.readUnsignedShort();
                if (idx >= vertCount) {
                    throw new IOException("Triangle index out of range: " + idx + " >= " + vertCount);
                }
                indices[t] = idx;
            }

            return new Genshin3DModelData(height, pivX, pivY, pivZ, vertCount, triCount,
                    pos, norm, uv, limb0, limb1, w0, isFace, indices);
        }
    }
}
