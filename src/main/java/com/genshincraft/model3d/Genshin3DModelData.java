package com.genshincraft.model3d;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;

/**
 * Compact articulated 6-limb 3D character mesh parsed from Blender-exported {@code .gcmodel}
 * binary assets (gzipped {@code GCM1} format built from official Genshin Impact FBX models).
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

    public static final class LimbMesh {
        public final float pivotX;
        public final float pivotY;
        public final float pivotZ;
        public final int triCount;
        /** Packed vertex positions relative to limb pivot: 9 floats per triangle (3 verts * xyz). */
        public final float[] pos;
        /** Packed smooth vertex normals: 9 floats per triangle (3 verts * nx,ny,nz). */
        public final float[] norm;
        /** Packed 2x2 diffuse atlas UVs: 6 floats per triangle (3 verts * u,v). */
        public final float[] uv;

        public LimbMesh(float pivotX, float pivotY, float pivotZ, int triCount,
                        float[] pos, float[] norm, float[] uv) {
            this.pivotX = pivotX;
            this.pivotY = pivotY;
            this.pivotZ = pivotZ;
            this.triCount = triCount;
            this.pos = pos;
            this.norm = norm;
            this.uv = uv;
        }
    }

    public final float height;
    public final LimbMesh[] limbs;
    public final int totalTriangles;

    private Genshin3DModelData(float height, LimbMesh[] limbs) {
        this.height = height;
        this.limbs = limbs;
        int sum = 0;
        for (LimbMesh lm : limbs) {
            sum += lm.triCount;
        }
        this.totalTriangles = sum;
    }

    public static Genshin3DModelData parse(InputStream rawGzipped) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(rawGzipped)))) {
            byte m0 = in.readByte();
            byte m1 = in.readByte();
            byte m2 = in.readByte();
            byte m3 = in.readByte();
            if (m0 != 'G' || m1 != 'C' || m2 != 'M' || m3 != '1') {
                throw new IOException("Invalid .gcmodel header magic");
            }
            float height = in.readFloat();
            LimbMesh[] limbs = new LimbMesh[LIMB_COUNT];
            for (int li = 0; li < LIMB_COUNT; li++) {
                float px = in.readFloat();
                float py = in.readFloat();
                float pz = in.readFloat();
                int triCount = in.readInt();
                if (triCount < 0 || triCount > 100_000) {
                    throw new IOException("Corrupt limb triangle count: " + triCount);
                }
                int vertCount = triCount * 3;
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
                limbs[li] = new LimbMesh(px, py, pz, triCount, pos, norm, uv);
            }
            return new Genshin3DModelData(height, limbs);
        }
    }
}
