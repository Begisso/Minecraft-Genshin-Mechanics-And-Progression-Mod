package com.genshincraft.client.render;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.entity.DendroCoreEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/**
 * True 3D sculpted Physalis-fruit Dendro Core renderer for Minecraft 26.4.1!
 *
 * Anatomically modeled after a real Physalis (ground cherry / Chinese lantern) calyx:
 * - 5-lobed star-ribbed lantern husk with heart-shaped indented top crown & pointed lower taper
 * - 5 delicate curling bottom calyx wisps (sepals)
 * - Curved green pedicel stem emerging from the crown cleft
 * - Glowing emissive inner Dendro berry suspended inside the papery pod
 *
 * Plus bespoke 3D visual ornaments & textures for EVERY character-specific Bloom type:
 * - STANDARD: Fresh chartreuse-emerald Physalis fruit
 * - BOUNTIFUL (Nilou): 1.35x radiant emerald-aqua Physalis + blooming golden Padisarah petals + expanding aqua ring
 * - KAVEH_RUPTURE (Kaveh): Blueprint-emerald Physalis + spinning golden hexagonal Mehrak ring
 * - LUNAR_BLOOM (Lauma / Columbina): Frosty moonlit silver-jade Physalis + orbiting glowing silver crescent moon
 * - SEED_OF_DECEIT (Nefer): Shadowy obsidian-jade Physalis with golden Eye sigils + dual rotating mirage diamond rings
 */
public class DendroCoreRenderer extends EntityRenderer<DendroCoreEntity, DendroCoreRenderer.DendroCoreRenderState> {
    private static final Identifier TEX_STANDARD = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/entity/dendro_core_standard.png");
    private static final Identifier TEX_BOUNTIFUL = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/entity/dendro_core_bountiful.png");
    private static final Identifier TEX_KAVEH = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/entity/dendro_core_kaveh.png");
    private static final Identifier TEX_LUNAR = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/entity/dendro_core_lunar.png");
    private static final Identifier TEX_DECEIT = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/entity/dendro_core_deceit.png");

    // 7-ring Physalis calyx profile from crown cleft (index 0, v=0) down to pointed bottom tip (index 6, v=1)
    private static final float[] RING_Y = {
            0.18f,   // 0: dimpled crown hollow around stem base
            0.24f,   // 1: raised heart-shaped upper lobe crest (arches slightly above stem base!)
            0.17f,   // 2: full upper lantern shoulder
            0.04f,   // 3: widest inflated mid-belly
            -0.11f,  // 4: tapering lower belly
            -0.25f,  // 5: slender lower calyx cone
            -0.36f   // 6: sharp pointed Physalis bottom tip
    };
    private static final float[] RING_R_RIB = {
            0.035f,  // 0: stem collar
            0.165f,  // 1: upper crest ridge
            0.275f,  // 2: upper shoulder ridge
            0.315f,  // 3: widest 5-pointed lantern rib!
            0.245f,  // 4: lower rib taper
            0.130f,  // 5: pointed cone ridge
            0.016f   // 6: apex
    };
    private static final float[] RING_R_VALLEY = {
            0.030f,
            0.115f,
            0.205f,
            0.235f,
            0.185f,
            0.095f,
            0.012f
    };
    private static final float[] RING_V = {0.00f, 0.14f, 0.30f, 0.50f, 0.70f, 0.87f, 1.00f};

    public static class DendroCoreRenderState extends EntityRenderState {
        public float ageTicks = 0f;
        public int maxAgeTicks = 120;
        public DendroCoreEntity.BloomVariant variant = DendroCoreEntity.BloomVariant.STANDARD;
    }

    public DendroCoreRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public DendroCoreRenderState createRenderState() {
        return new DendroCoreRenderState();
    }

    @Override
    public void extractRenderState(DendroCoreEntity entity, DendroCoreRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.ageTicks = entity.tickCount + partialTick;
        state.maxAgeTicks = entity.getSyncedMaxAgeTicks();
        state.variant = entity.getVariant();
    }

    private static Identifier textureFor(DendroCoreEntity.BloomVariant variant) {
        return switch (variant) {
            case BOUNTIFUL -> TEX_BOUNTIFUL;
            case KAVEH_RUPTURE -> TEX_KAVEH;
            case LUNAR_BLOOM -> TEX_LUNAR;
            case SEED_OF_DECEIT -> TEX_DECEIT;
            default -> TEX_STANDARD;
        };
    }

    @Override
    public void submit(DendroCoreRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        DendroCoreEntity.BloomVariant variant = state.variant;
        float t = state.ageTicks;
        float lifeFrac = Math.min(1f, t / Math.max(1f, state.maxAgeTicks));

        poseStack.pushPose();

        // Gentle floating bob + subtle pre-explosion swelling pulse!
        float bob = (float) Math.sin(t * 0.14f) * 0.08f;
        poseStack.translate(0.0, 0.52 + bob, 0.0);

        float baseScale = switch (variant) {
            case BOUNTIFUL -> 1.35f + (float) Math.sin(t * 0.8f) * 0.12f + lifeFrac * 0.25f;
            case KAVEH_RUPTURE -> 1.08f + (float) Math.sin(t * 0.45f) * 0.07f;
            case LUNAR_BLOOM -> 1.12f + (float) Math.sin(t * 0.22f) * 0.05f;
            case SEED_OF_DECEIT -> 1.06f + (float) Math.sin(t * 0.18f) * 0.04f;
            default -> 1.02f + (lifeFrac > 0.72f ? (float) Math.sin(t * 0.9f) * 0.08f : 0f);
        };
        poseStack.scale(baseScale, baseScale, baseScale);

        float rotSpeed = variant == DendroCoreEntity.BloomVariant.BOUNTIFUL ? 5.5f : 1.6f;
        poseStack.rotateDegrees(Axis.YP, t * rotSpeed);
        // Subtle organic tilt like a hanging Physalis lantern
        poseStack.rotateDegrees(Axis.ZP, (float) Math.sin(t * 0.09f) * 5.0f);

        Identifier huskTex = textureFor(variant);

        // === 1. EMISSIVE INNER GLOWING DENDRO BERRY / SEED ===
        int[] coreRgb = switch (variant) {
            case BOUNTIFUL -> new int[]{140, 255, 235};
            case KAVEH_RUPTURE -> new int[]{255, 232, 96};
            case LUNAR_BLOOM -> new int[]{215, 255, 255};
            case SEED_OF_DECEIT -> new int[]{255, 200, 74};
            default -> new int[]{205, 255, 90};
        };
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(huskTex), (pose, vc) -> {
            float pulse = 0.105f + (float) Math.sin(t * 0.35f) * 0.015f;
            drawOctahedron(pose, vc, 0f, 0.02f, 0f, pulse, coreRgb[0], coreRgb[1], coreRgb[2], 235);
        });

        // === 2. TRUE 3D 5-LOBED PHYSALIS CALYX HUSK + WISPY BOTTOM TIPS + CURVED TOP STEM ===
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(huskTex), (pose, vc) -> {
            drawPhysalisHusk(pose, vc);
            drawPhysalisWisps(pose, vc, variant);
            drawCurvedStem(pose, vc, variant);
        });

        // === 3. CHARACTER-SPECIFIC 3D BLOOM ORNAMENTS ===
        if (variant != DendroCoreEntity.BloomVariant.STANDARD) {
            collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(huskTex), (pose, vc) -> {
                switch (variant) {
                    case BOUNTIFUL -> drawNilouLotusAndRipple(pose, vc, t, lifeFrac);
                    case KAVEH_RUPTURE -> drawKavehHexRing(pose, vc, t);
                    case LUNAR_BLOOM -> drawLaumaCrescentHalo(pose, vc, t);
                    case SEED_OF_DECEIT -> drawNeferMirageRings(pose, vc, t);
                    default -> {}
                }
            });
        }

        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }

    /**
     * Sculpted 5-lobed lantern calyx: 10 angular vertices per ring alternating sharp raised ribs
     * and papery valleys, matching the exact botanical silhouette of a real Physalis husk!
     */
    private static void drawPhysalisHusk(PoseStack.Pose pose, VertexConsumer vc) {
        final int segs = 10; // 5 lobes x 2 (rib, valley)
        for (int r = 0; r < RING_Y.length - 1; r++) {
            float y0 = RING_Y[r];
            float y1 = RING_Y[r + 1];
            float v0 = RING_V[r];
            float v1 = RING_V[r + 1];

            for (int s = 0; s < segs; s++) {
                int sNext = (s + 1) % segs;
                boolean isRib0 = (s % 2 == 0);
                boolean isRib1 = (sNext % 2 == 0);

                float a0 = (float) (s * Math.PI * 2.0 / segs);
                float a1 = (float) (sNext * Math.PI * 2.0 / segs);

                float rad00 = isRib0 ? RING_R_RIB[r] : RING_R_VALLEY[r];
                float rad10 = isRib1 ? RING_R_RIB[r] : RING_R_VALLEY[r];
                float rad01 = isRib0 ? RING_R_RIB[r + 1] : RING_R_VALLEY[r + 1];
                float rad11 = isRib1 ? RING_R_RIB[r + 1] : RING_R_VALLEY[r + 1];

                float x00 = (float) Math.cos(a0) * rad00, z00 = (float) Math.sin(a0) * rad00;
                float x10 = (float) Math.cos(a1) * rad10, z10 = (float) Math.sin(a1) * rad10;
                float x01 = (float) Math.cos(a0) * rad01, z01 = (float) Math.sin(a0) * rad01;
                float x11 = (float) Math.cos(a1) * rad11, z11 = (float) Math.sin(a1) * rad11;

                // Map UV across each half-lobe cleanly: rib = u 0/1, valley = u 0.5
                float u0 = isRib0 ? 0.0f : 0.5f;
                float u1 = isRib1 ? 1.0f : 0.5f;

                float nx = (float) Math.cos((a0 + a1) * 0.5f);
                float nz = (float) Math.sin((a0 + a1) * 0.5f);

                // Subtle directional shading so the 5 Physalis ribs pop sharply in 3D!
                int shade = isRib0 ? 255 : 235;
                quadDoubleSided(pose, vc,
                        x00, y0, z00, u0, v0,
                        x10, y0, z10, u1, v0,
                        x11, y1, z11, u1, v1,
                        x01, y1, z01, u0, v1,
                        shade, shade, shade, 232, nx, 0.25f, nz);
            }
        }
    }

    /** 5 slender tapering dried sepal wisps curling delicately below the pointed Physalis apex. */
    private static void drawPhysalisWisps(PoseStack.Pose pose, VertexConsumer vc, DendroCoreEntity.BloomVariant variant) {
        int[] col = switch (variant) {
            case BOUNTIFUL -> new int[]{190, 255, 240};
            case KAVEH_RUPTURE -> new int[]{245, 230, 140};
            case LUNAR_BLOOM -> new int[]{235, 255, 255};
            case SEED_OF_DECEIT -> new int[]{220, 180, 75};
            default -> new int[]{226, 238, 170};
        };
        float topY = RING_Y[RING_Y.length - 1] + 0.01f;
        float botY = topY - 0.11f;
        for (int i = 0; i < 5; i++) {
            float a = (float) (i * Math.PI * 2.0 / 5.0);
            float aL = a - 0.18f;
            float aR = a + 0.18f;
            float rTop = 0.028f;
            float rBot = 0.052f + (i % 2) * 0.016f;
            float curlA = a + 0.14f;

            float xL = (float) Math.cos(aL) * rTop, zL = (float) Math.sin(aL) * rTop;
            float xR = (float) Math.cos(aR) * rTop, zR = (float) Math.sin(aR) * rTop;
            float xTip = (float) Math.cos(curlA) * rBot, zTip = (float) Math.sin(curlA) * rBot;

            quadDoubleSided(pose, vc,
                    xL, topY, zL, 0.2f, 0.85f,
                    xR, topY, zR, 0.8f, 0.85f,
                    xTip + 0.004f, botY, zTip, 0.55f, 1.0f,
                    xTip - 0.004f, botY, zTip, 0.45f, 1.0f,
                    col[0], col[1], col[2], 225, 0f, -1f, 0f);
        }
    }

    /** Gently arching 3-segment green pedicel stem emerging from the indented crown cleft. */
    private static void drawCurvedStem(PoseStack.Pose pose, VertexConsumer vc, DendroCoreEntity.BloomVariant variant) {
        int[] col = switch (variant) {
            case BOUNTIFUL -> new int[]{70, 220, 185};
            case KAVEH_RUPTURE -> new int[]{115, 200, 70};
            case LUNAR_BLOOM -> new int[]{165, 230, 235};
            case SEED_OF_DECEIT -> new int[]{42, 92, 62};
            default -> new int[]{122, 194, 46};
        };
        float[][] pts = {
                {0.00f, 0.17f, 0.00f, 0.020f},
                {0.01f, 0.28f, 0.00f, 0.016f},
                {0.05f, 0.37f, 0.01f, 0.012f},
                {0.12f, 0.42f, 0.02f, 0.014f}
        };
        for (int i = 0; i < pts.length - 1; i++) {
            drawTubeSegment(pose, vc,
                    pts[i][0], pts[i][1], pts[i][2], pts[i][3],
                    pts[i + 1][0], pts[i + 1][1], pts[i + 1][2], pts[i + 1][3],
                    col[0], col[1], col[2], 255);
        }
    }

    /** Nilou Bountiful Core: 5 glowing golden-aqua Padisarah lotus petals + rapid expanding hydro-bloom ring! */
    private static void drawNilouLotusAndRipple(PoseStack.Pose pose, VertexConsumer vc, float t, float lifeFrac) {
        float flare = 0.25f + lifeFrac * 0.22f;
        for (int i = 0; i < 5; i++) {
            float a = (float) (i * Math.PI * 2.0 / 5.0 + 0.314f);
            float aL = a - 0.34f;
            float aR = a + 0.34f;
            float rIn = 0.20f;
            float rMid = 0.34f + flare * 0.45f;
            float rTip = 0.44f + flare * 0.65f;

            float xInL = (float) Math.cos(aL) * rIn, zInL = (float) Math.sin(aL) * rIn;
            float xInR = (float) Math.cos(aR) * rIn, zInR = (float) Math.sin(aR) * rIn;
            float xMidL = (float) Math.cos(aL) * rMid, zMidL = (float) Math.sin(aL) * rMid;
            float xMidR = (float) Math.cos(aR) * rMid, zMidR = (float) Math.sin(aR) * rMid;
            float xTip = (float) Math.cos(a) * rTip, zTip = (float) Math.sin(a) * rTip;

            quadDoubleSided(pose, vc,
                    xInL, -0.05f, zInL, 0.2f, 0.4f,
                    xInR, -0.05f, zInR, 0.8f, 0.4f,
                    xMidR, 0.04f, zMidR, 0.9f, 0.65f,
                    xMidL, 0.04f, zMidL, 0.1f, 0.65f,
                    110, 255, 225, 190, 0f, 1f, 0f);
            quadDoubleSided(pose, vc,
                    xMidL, 0.04f, zMidL, 0.2f, 0.65f,
                    xMidR, 0.04f, zMidR, 0.8f, 0.65f,
                    xTip + 0.01f, 0.14f, zTip, 0.55f, 0.9f,
                    xTip - 0.01f, 0.14f, zTip, 0.45f, 0.9f,
                    255, 228, 120, 210, 0f, 1f, 0f);
        }
        // Expanding glowing cyan-gold ripple halo
        float ringR = 0.38f + lifeFrac * 0.45f;
        drawPolygonalRing(pose, vc, 12, ringR, 0.04f, 0.0f, t * 0.1f, 100, 255, 235, (int) (210 * (1f - lifeFrac * 0.5f)));
    }

    /** Kaveh Rupture Core: spinning golden hexagonal Sumeru / Mehrak geometric blueprint ring! */
    private static void drawKavehHexRing(PoseStack.Pose pose, VertexConsumer vc, float t) {
        drawPolygonalRing(pose, vc, 6, 0.42f, 0.032f, 0.03f, -t * 0.09f, 255, 215, 76, 225);
        drawPolygonalRing(pose, vc, 6, 0.34f, 0.018f, -0.08f, t * 0.12f, 170, 255, 110, 175);
    }

    /** Lauma / Columbina Lunar-Bloom Core: floating glowing silver-cyan crescent moon halo above crown! */
    private static void drawLaumaCrescentHalo(PoseStack.Pose pose, VertexConsumer vc, float t) {
        float rot = t * 0.08f;
        int steps = 10;
        float yBase = 0.38f;
        float outerR = 0.24f;
        float innerR = 0.16f;
        for (int i = 0; i < steps; i++) {
            float f0 = i / (float) steps;
            float f1 = (i + 1) / (float) steps;
            // 210-degree crescent arc
            float a0 = rot + (f0 - 0.5f) * 3.6f;
            float a1 = rot + (f1 - 0.5f) * 3.6f;
            // Crescent tapers cleanly to sharp moon horns at both ends!
            float thick0 = (float) Math.sin(f0 * Math.PI);
            float thick1 = (float) Math.sin(f1 * Math.PI);
            float rIn0 = outerR - (outerR - innerR) * thick0;
            float rIn1 = outerR - (outerR - innerR) * thick1;

            float xO0 = (float) Math.cos(a0) * outerR, zO0 = (float) Math.sin(a0) * outerR;
            float xO1 = (float) Math.cos(a1) * outerR, zO1 = (float) Math.sin(a1) * outerR;
            float xI0 = (float) Math.cos(a0) * rIn0, zI0 = (float) Math.sin(a0) * rIn0;
            float xI1 = (float) Math.cos(a1) * rIn1, zI1 = (float) Math.sin(a1) * rIn1;

            quadDoubleSided(pose, vc,
                    xO0, yBase + 0.02f * thick0, zO0, 0.5f, 0.2f,
                    xO1, yBase + 0.02f * thick1, zO1, 0.5f, 0.2f,
                    xI1, yBase - 0.02f * thick1, zI1, 0.5f, 0.5f,
                    xI0, yBase - 0.02f * thick0, zI0, 0.5f, 0.5f,
                    215, 250, 255, 235, 0f, 1f, 0f);
        }
        drawPolygonalRing(pose, vc, 12, 0.37f, 0.015f, 0.02f, -t * 0.05f, 155, 235, 255, 145);
    }

    /** Nefer Seed of Deceit: dual counter-rotating antique-gold diamond mirage rings! */
    private static void drawNeferMirageRings(PoseStack.Pose pose, VertexConsumer vc, float t) {
        drawTiltedDiamondRing(pose, vc, 0.42f, 0.025f, t * 0.07f, 0.45f, 240, 194, 72, 225);
        drawTiltedDiamondRing(pose, vc, 0.38f, 0.022f, -t * 0.08f, -0.45f, 52, 165, 112, 200);
    }

    private static void drawPolygonalRing(PoseStack.Pose pose, VertexConsumer vc, int sides, float radius, float bandHalfW,
                                          float y, float angleOffset, int r, int g, int b, int a) {
        for (int i = 0; i < sides; i++) {
            float a0 = angleOffset + (float) (i * Math.PI * 2.0 / sides);
            float a1 = angleOffset + (float) ((i + 1) * Math.PI * 2.0 / sides);
            float rIn = radius - bandHalfW;
            float rOut = radius + bandHalfW;
            quadDoubleSided(pose, vc,
                    (float) Math.cos(a0) * rIn, y, (float) Math.sin(a0) * rIn, 0.2f, 0.2f,
                    (float) Math.cos(a1) * rIn, y, (float) Math.sin(a1) * rIn, 0.8f, 0.2f,
                    (float) Math.cos(a1) * rOut, y, (float) Math.sin(a1) * rOut, 0.8f, 0.8f,
                    (float) Math.cos(a0) * rOut, y, (float) Math.sin(a0) * rOut, 0.2f, 0.8f,
                    r, g, b, a, 0f, 1f, 0f);
        }
    }

    private static void drawTiltedDiamondRing(PoseStack.Pose pose, VertexConsumer vc, float radius, float bandHalfW,
                                              float angleOffset, float tiltY, int r, int g, int b, int a) {
        int sides = 4;
        for (int i = 0; i < sides; i++) {
            float a0 = angleOffset + (float) (i * Math.PI * 2.0 / sides);
            float a1 = angleOffset + (float) ((i + 1) * Math.PI * 2.0 / sides);
            float rIn = radius - bandHalfW;
            float rOut = radius + bandHalfW;
            float y0 = (float) Math.sin(a0) * tiltY * 0.35f;
            float y1 = (float) Math.sin(a1) * tiltY * 0.35f;
            quadDoubleSided(pose, vc,
                    (float) Math.cos(a0) * rIn, y0, (float) Math.sin(a0) * rIn, 0.2f, 0.2f,
                    (float) Math.cos(a1) * rIn, y1, (float) Math.sin(a1) * rIn, 0.8f, 0.2f,
                    (float) Math.cos(a1) * rOut, y1, (float) Math.sin(a1) * rOut, 0.8f, 0.8f,
                    (float) Math.cos(a0) * rOut, y0, (float) Math.sin(a0) * rOut, 0.2f, 0.8f,
                    r, g, b, a, 0f, 1f, 0f);
        }
    }

    private static void drawTubeSegment(PoseStack.Pose pose, VertexConsumer vc,
                                        float x0, float y0, float z0, float r0,
                                        float x1, float y1, float z1, float r1,
                                        int cr, int cg, int cb, int ca) {
        int sides = 4;
        for (int i = 0; i < sides; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / sides);
            float a1 = (float) ((i + 1) * Math.PI * 2.0 / sides);
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            quadDoubleSided(pose, vc,
                    x0 + c0 * r0, y0, z0 + s0 * r0, 0.05f, 0.05f,
                    x0 + c1 * r0, y0, z0 + s1 * r0, 0.15f, 0.05f,
                    x1 + c1 * r1, y1, z1 + s1 * r1, 0.15f, 0.15f,
                    x1 + c0 * r1, y1, z1 + s0 * r1, 0.05f, 0.15f,
                    cr, cg, cb, ca, c0, 0.2f, s0);
        }
    }

    private static void drawOctahedron(PoseStack.Pose pose, VertexConsumer vc, float cx, float cy, float cz, float rad,
                                       int r, int g, int b, int a) {
        float[][] eq = {
                {cx + rad, cy, cz},
                {cx, cy, cz + rad},
                {cx - rad, cy, cz},
                {cx, cy, cz - rad}
        };
        for (int i = 0; i < 4; i++) {
            float[] p0 = eq[i];
            float[] p1 = eq[(i + 1) % 4];
            // Upper pyramid face
            quadDoubleSided(pose, vc,
                    p0[0], p0[1], p0[2], 0.4f, 0.4f,
                    p1[0], p1[1], p1[2], 0.6f, 0.4f,
                    cx, cy + rad, cz, 0.5f, 0.3f,
                    cx, cy + rad, cz, 0.5f, 0.3f,
                    r, g, b, a, 0f, 1f, 0f);
            // Lower pyramid face
            quadDoubleSided(pose, vc,
                    p1[0], p1[1], p1[2], 0.6f, 0.6f,
                    p0[0], p0[1], p0[2], 0.4f, 0.6f,
                    cx, cy - rad, cz, 0.5f, 0.7f,
                    cx, cy - rad, cz, 0.5f, 0.7f,
                    r, g, b, a, 0f, -1f, 0f);
        }
    }

    private static void quadDoubleSided(PoseStack.Pose pose, VertexConsumer vc,
                                        float x0, float y0, float z0, float u0, float v0,
                                        float x1, float y1, float z1, float u1, float v1,
                                        float x2, float y2, float z2, float u2, float v2,
                                        float x3, float y3, float z3, float u3, float v3,
                                        int r, int g, int b, int a,
                                        float nx, float ny, float nz) {
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(u2, v2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(u3, v3).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, nx, ny, nz);

        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(u3, v3).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -nx, -ny, -nz);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(u2, v2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -nx, -ny, -nz);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -nx, -ny, -nz);
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, -nx, -ny, -nz);
    }
}
