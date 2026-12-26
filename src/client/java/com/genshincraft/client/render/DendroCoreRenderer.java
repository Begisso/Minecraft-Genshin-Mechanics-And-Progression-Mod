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
 * True 3D sculpted Physalis-fruit Dendro Core renderer matched directly to Genshin's in-game models:
 * - STANDARD: Heart-shaped 5-ribbed lime Physalis lantern with luminous yellow-lime ribs + upright faceted diamond leaf bud!
 * - BOUNTIFUL (Nilou): Larger Physalis pod encased in a glowing yellow-gold 5-ribbed outer frame cage + upright diamond bud + 3 huge swirling golden lotus crown petals!
 * - SEED_OF_DECEIT (Nefer): Luminous lime inner Physalis bud wrapped in 2 dramatic dark obsidian-emerald S-curved spiral scythe-vine blades!
 * - KAVEH_RUPTURE (Kaveh): Blueprint-emerald Physalis + spinning golden hexagonal Mehrak geometric ring!
 * - LUNAR_BLOOM (Lauma / Columbina): Frosty moonlit silver-jade Physalis + orbiting glowing silver crescent moon halo!
 */
public class DendroCoreRenderer extends EntityRenderer<DendroCoreEntity, DendroCoreRenderer.DendroCoreRenderState> {
    private static final Identifier TEX_STANDARD = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/entity/dendro_core_standard.png");
    private static final Identifier TEX_BOUNTIFUL = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/entity/dendro_core_bountiful.png");
    private static final Identifier TEX_KAVEH = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/entity/dendro_core_kaveh.png");
    private static final Identifier TEX_LUNAR = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/entity/dendro_core_lunar.png");
    private static final Identifier TEX_DECEIT = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/entity/dendro_core_deceit.png");
    private static final Identifier TEX_DECEIT_BLADE = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/entity/dendro_core_deceit_blade.png");

    // 7-ring heart-shaped Physalis calyx profile (crown cleft -> arched upper lobes -> inflated belly -> pointed bottom tip)
    private static final float[] RING_Y = {
            0.16f,   // 0: crown cleft hollow
            0.23f,   // 1: heart-shaped arched shoulder crest
            0.15f,   // 2: full upper lantern belly
            0.02f,   // 3: widest 5-ribbed lantern equator
            -0.12f,  // 4: curving lower taper
            -0.25f,  // 5: pointed cone
            -0.37f   // 6: sharp bottom apex
    };
    private static final float[] RING_R_RIB = {
            0.040f,
            0.180f,
            0.295f,
            0.320f,
            0.240f,
            0.125f,
            0.012f
    };
    private static final float[] RING_R_VALLEY = {
            0.032f,
            0.135f,
            0.230f,
            0.252f,
            0.190f,
            0.098f,
            0.010f
    };
    private static final float[] RING_V = {0.00f, 0.14f, 0.30f, 0.50f, 0.70f, 0.87f, 1.00f};

    public static class DendroCoreRenderState extends EntityRenderState {
        public float ageTicks = 0f;
        public int maxAgeTicks = 120;
        public int growthUnits = 0;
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
        state.growthUnits = entity.getGrowthUnits();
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

        float bob = (float) Math.sin(t * 0.14f) * (variant == DendroCoreEntity.BloomVariant.SOLIDIFIED_MINE ? 0.025f : 0.08f);
        poseStack.translate(0.0, (variant == DendroCoreEntity.BloomVariant.SOLIDIFIED_MINE ? 0.34 : 0.54) + bob, 0.0);

        float baseScale = switch (variant) {
            case BOUNTIFUL -> 1.28f + (float) Math.sin(t * 0.8f) * 0.10f + lifeFrac * 0.22f;
            case KAVEH_RUPTURE -> 1.08f + (float) Math.sin(t * 0.45f) * 0.06f;
            case LUNAR_BLOOM -> 1.12f + (float) Math.sin(t * 0.22f) * 0.05f;
            case SEED_OF_DECEIT -> 1.14f + (float) Math.sin(t * 0.16f) * 0.04f;
            case SOLIDIFIED_MINE -> 1.16f + (float) Math.sin(t * 0.30f) * 0.04f;
            default -> 1.05f + (lifeFrac > 0.72f ? (float) Math.sin(t * 0.9f) * 0.08f : 0f);
        };
        // Photo + Bloom Growth: visibly enlarge Bloom by cbrt(1 + 0.5*u) and increase radiant glow brightness!
        float growthScale = (float) Math.cbrt(1.0 + 0.5 * Math.max(0, state.growthUnits));
        baseScale *= growthScale;
        if (variant == DendroCoreEntity.BloomVariant.SOLIDIFIED_MINE) {
            poseStack.scale(baseScale * 1.10f, baseScale * 0.76f, baseScale * 1.10f);
        } else {
            poseStack.scale(baseScale, baseScale, baseScale);
        }

        float rotSpeed = variant == DendroCoreEntity.BloomVariant.BOUNTIFUL ? 4.8f
                : (variant == DendroCoreEntity.BloomVariant.SOLIDIFIED_MINE ? 0.85f : 1.5f);
        poseStack.rotateDegrees(Axis.YP, t * rotSpeed);
        poseStack.rotateDegrees(Axis.ZP, (float) Math.sin(t * 0.09f) * (variant == DendroCoreEntity.BloomVariant.SOLIDIFIED_MINE ? 1.5f : 4.0f));

        Identifier huskTex = textureFor(variant);

        // === 1. EMISSIVE INNER GLOWING DENDRO SEED ===
        int[] coreRgb = switch (variant) {
            case BOUNTIFUL -> new int[]{240, 255, 115};
            case KAVEH_RUPTURE -> new int[]{255, 236, 96};
            case LUNAR_BLOOM -> new int[]{220, 255, 255};
            case SEED_OF_DECEIT -> new int[]{225, 255, 80};
            case SOLIDIFIED_MINE -> new int[]{255, 212, 64};
            default -> new int[]{225, 255, 95};
        };
        collector.submitCustomGeometry(poseStack, Genshin3DCharacterLayer.getGenshinVfxRenderType(huskTex), (pose, vc) -> {
            float pulse = (variant == DendroCoreEntity.BloomVariant.SEED_OF_DECEIT ? 0.085f : 0.115f)
                    + (float) Math.sin(t * 0.35f) * 0.015f;
            int gUnits = Math.max(0, state.growthUnits);
            int gr = Math.min(255, coreRgb[0] + gUnits * 14);
            int gg = Math.min(255, coreRgb[1] + gUnits * 10);
            int gb = Math.min(255, coreRgb[2] + gUnits * 24);
            drawOctahedron(pose, vc, 0f, 0.0f, 0f, pulse * (1.0f + gUnits * 0.16f), gr, gg, gb, 250);
            if (gUnits > 0) {
                // Increased luminous Photo-Growth radiance shell around the enlarged Bloom!
                drawOctahedron(pose, vc, 0f, 0.0f, 0f, 0.36f + gUnits * 0.04f, 255, 250, 155, Math.min(220, 75 + gUnits * 26));
            }
        });

        // === 2. TRUE 3D 5-LOBED PHYSALIS CALYX HUSK + UPRIGHT DIAMOND LEAF CRYSTAL BUD ===
        float podScale = variant == DendroCoreEntity.BloomVariant.SEED_OF_DECEIT ? 0.68f : 1.0f;
        final boolean goldenMine = variant == DendroCoreEntity.BloomVariant.SOLIDIFIED_MINE;
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(huskTex), (pose, vc) -> {
            drawPhysalisHusk(pose, vc, podScale, goldenMine);
            drawDiamondCrownBud(pose, vc, variant, podScale);
        });

        // === 3. CHARACTER-SPECIFIC 3D BLOOM ORNAMENTS ===
        if (variant == DendroCoreEntity.BloomVariant.SEED_OF_DECEIT) {
            // Nefer's 2 dramatic dark obsidian-emerald S-curved spiral scythe-vine blades!
            collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(TEX_DECEIT_BLADE), (pose, vc) -> {
                drawNeferSpiralBlades(pose, vc, t);
            });
        } else if (variant != DendroCoreEntity.BloomVariant.STANDARD) {
            collector.submitCustomGeometry(poseStack, Genshin3DCharacterLayer.getGenshinVfxRenderType(huskTex), (pose, vc) -> {
                switch (variant) {
                    case BOUNTIFUL -> {
                        drawBountifulOuterCage(pose, vc);
                        drawNilouThreePetalCrown(pose, vc, t, lifeFrac);
                    }
                    case KAVEH_RUPTURE -> drawKavehHexRing(pose, vc, t);
                    case LUNAR_BLOOM -> drawLaumaCrescentHalo(pose, vc, t);
                    case SOLIDIFIED_MINE -> {
                        drawBountifulOuterCage(pose, vc);
                        drawKavehHexRing(pose, vc, t * 0.8f);
                    }
                    default -> {}
                }
            });
        }

        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }

    /** 5-lobed heart-shaped Physalis lantern husk with crisp glowing ribs. */
    private static void drawPhysalisHusk(PoseStack.Pose pose, VertexConsumer vc, float scale, boolean goldenMine) {
        final int segs = 10;
        for (int r = 0; r < RING_Y.length - 1; r++) {
            float y0 = RING_Y[r] * scale;
            float y1 = RING_Y[r + 1] * scale;
            float v0 = RING_V[r];
            float v1 = RING_V[r + 1];

            for (int s = 0; s < segs; s++) {
                int sNext = (s + 1) % segs;
                boolean isRib0 = (s % 2 == 0);
                boolean isRib1 = (sNext % 2 == 0);

                float a0 = (float) (s * Math.PI * 2.0 / segs);
                float a1 = (float) (sNext * Math.PI * 2.0 / segs);

                float rad00 = (isRib0 ? RING_R_RIB[r] : RING_R_VALLEY[r]) * scale;
                float rad10 = (isRib1 ? RING_R_RIB[r] : RING_R_VALLEY[r]) * scale;
                float rad01 = (isRib0 ? RING_R_RIB[r + 1] : RING_R_VALLEY[r + 1]) * scale;
                float rad11 = (isRib1 ? RING_R_RIB[r + 1] : RING_R_VALLEY[r + 1]) * scale;

                float x00 = (float) Math.cos(a0) * rad00, z00 = (float) Math.sin(a0) * rad00;
                float x10 = (float) Math.cos(a1) * rad10, z10 = (float) Math.sin(a1) * rad10;
                float x01 = (float) Math.cos(a0) * rad01, z01 = (float) Math.sin(a0) * rad01;
                float x11 = (float) Math.cos(a1) * rad11, z11 = (float) Math.sin(a1) * rad11;

                float u0 = isRib0 ? 0.0f : 0.5f;
                float u1 = isRib1 ? 1.0f : 0.5f;
                float nx = (float) Math.cos((a0 + a1) * 0.5f);
                float nz = (float) Math.sin((a0 + a1) * 0.5f);

                int shade = isRib0 ? 255 : 240;
                int cr = goldenMine ? 255 : shade;
                int cg = goldenMine ? (isRib0 ? 210 : 185) : shade;
                int cb = goldenMine ? (isRib0 ? 68 : 42) : shade;
                quadDoubleSided(pose, vc,
                        x00, y0, z00, u0, v0,
                        x10, y0, z10, u1, v0,
                        x11, y1, z11, u1, v1,
                        x01, y1, z01, u0, v1,
                        cr, cg, cb, goldenMine ? 252 : 236, nx, 0.25f, nz);
            }
        }
    }

    /**
     * Authentic Genshin faceted diamond-leaf crystal bud standing upright in the Physalis crown cleft
     * (exact match to bloom core 1.png, more blooms angles.jpg, and bountiful bloom 2.webp!).
     */
    private static void drawDiamondCrownBud(PoseStack.Pose pose, VertexConsumer vc, DendroCoreEntity.BloomVariant variant, float scale) {
        int[] col = switch (variant) {
            case BOUNTIFUL -> new int[]{245, 255, 108};
            case KAVEH_RUPTURE -> new int[]{255, 228, 92};
            case LUNAR_BLOOM -> new int[]{218, 255, 252};
            case SEED_OF_DECEIT -> new int[]{185, 255, 78};
            case SOLIDIFIED_MINE -> new int[]{255, 218, 62};
            default -> new int[]{210, 252, 68};
        };

        float neckY = 0.16f * scale;
        float midY = 0.30f * scale;
        float tipY = 0.49f * scale;
        float neckR = 0.022f * scale;
        float midRx = 0.072f * scale;
        float midRz = 0.048f * scale;

        // Short crown stalk
        drawTubeSegment(pose, vc, 0f, neckY - 0.02f * scale, 0f, neckR, 0f, neckY + 0.04f * scale, 0f, neckR * 0.9f,
                col[0] - 40, col[1] - 25, Math.max(0, col[2] - 20), 255);

        float[][] midPts = {
                {midRx, midY, 0f},
                {0f, midY, midRz},
                {-midRx, midY, 0f},
                {0f, midY, -midRz}
        };
        float baseY = neckY + 0.03f * scale;
        for (int i = 0; i < 4; i++) {
            float[] p0 = midPts[i];
            float[] p1 = midPts[(i + 1) % 4];
            int s = (i % 2 == 0) ? 0 : 28;
            int r = Math.max(0, col[0] - s);
            int g = Math.max(0, col[1] - s / 2);
            int b = Math.max(0, col[2] - s / 2);

            // Lower facets (neck -> widest diamond ridge)
            quadDoubleSided(pose, vc,
                    0f, baseY, 0f, 0.5f, 0.8f,
                    0f, baseY, 0f, 0.5f, 0.8f,
                    p1[0], p1[1], p1[2], 0.8f, 0.45f,
                    p0[0], p0[1], p0[2], 0.2f, 0.45f,
                    r, g, b, 250, 0f, -0.5f, 0f);
            // Upper facets (widest diamond ridge -> sharp blade apex!)
            quadDoubleSided(pose, vc,
                    p0[0], p0[1], p0[2], 0.2f, 0.45f,
                    p1[0], p1[1], p1[2], 0.8f, 0.45f,
                    0f, tipY, 0f, 0.5f, 0.05f,
                    0f, tipY, 0f, 0.5f, 0.05f,
                    Math.min(255, r + 20), Math.min(255, g + 10), Math.min(255, b + 15), 252, 0f, 0.5f, 0f);
        }
    }

    /**
     * Nilou Bountiful Core: glowing luminous yellow-gold 5-ribbed outer frame cage wrapping the Physalis calyx
     * (exact match to Nilou bountiful bloom.webp & bountiful bloom 2.webp!).
     */
    private static void drawBountifulOuterCage(PoseStack.Pose pose, VertexConsumer vc) {
        float expand = 1.15f;
        float barW = 0.022f;
        for (int lobe = 0; lobe < 5; lobe++) {
            float a = (float) (lobe * Math.PI * 2.0 / 5.0);
            float cos = (float) Math.cos(a);
            float sin = (float) Math.sin(a);
            for (int r = 0; r < RING_Y.length - 1; r++) {
                float rad0 = RING_R_RIB[r] * expand;
                float rad1 = RING_R_RIB[r + 1] * expand;
                float y0 = RING_Y[r] * 1.04f;
                float y1 = RING_Y[r + 1] * 1.04f;
                drawTubeSegment(pose, vc,
                        cos * rad0, y0, sin * rad0, barW,
                        cos * rad1, y1, sin * rad1, barW * 0.9f,
                        255, 250, 88, 240);
            }
        }
    }

    /**
     * Nilou Bountiful Core: 3 HUGE glowing golden-lime swirling Sumeru lotus crown petals blooming 120 deg apart
     * right above the diamond crown bud (exact match to Nilou bountiful bloom.webp & bountiful bloom 2.webp!).
     */
    private static void drawNilouThreePetalCrown(PoseStack.Pose pose, VertexConsumer vc, float t, float lifeFrac) {
        float open = 0.85f + lifeFrac * 0.45f;
        float crownY = 0.54f;
        for (int i = 0; i < 3; i++) {
            float baseA = (float) (i * Math.PI * 2.0 / 3.0) + t * 0.04f;
            float cos = (float) Math.cos(baseA);
            float sin = (float) Math.sin(baseA);
            float pCos = -sin;
            float pSin = cos;

            // Flaring heart-wing petal: base -> wide spiral wing -> pointed tip
            float r0 = 0.04f;
            float r1 = 0.24f * open;
            float r2 = 0.52f * open;
            float w1 = 0.19f * open;
            float yArch = crownY + 0.08f * open;
            float yTip = crownY + 0.02f * open;

            // Left & right glowing wing halves with open cutout center (matching the iconic Sumeru scroll petal!)
            quadDoubleSided(pose, vc,
                    cos * r0, crownY, sin * r0, 0.1f, 0.1f,
                    cos * r1 + pCos * w1, yArch, sin * r1 + pSin * w1, 0.9f, 0.1f,
                    cos * r2, yTip, sin * r2, 0.95f, 0.9f,
                    cos * (r1 * 0.72f) + pCos * (w1 * 0.35f), crownY + 0.02f, sin * (r1 * 0.72f) + pSin * (w1 * 0.35f), 0.4f, 0.5f,
                    252, 255, 92, 232, 0f, 1f, 0f);
            quadDoubleSided(pose, vc,
                    cos * r0, crownY, sin * r0, 0.1f, 0.1f,
                    cos * (r1 * 0.72f) - pCos * (w1 * 0.35f), crownY + 0.02f, sin * (r1 * 0.72f) - pSin * (w1 * 0.35f), 0.4f, 0.5f,
                    cos * r2, yTip, sin * r2, 0.95f, 0.9f,
                    cos * r1 - pCos * w1, yArch, sin * r1 - pSin * w1, 0.9f, 0.1f,
                    252, 255, 92, 232, 0f, 1f, 0f);

            // Inner scrolled golden curl accents inside each petal
            float scR = r1 * 0.85f;
            float scW = w1 * 0.42f;
            drawTubeSegment(pose, vc,
                    cos * r0, crownY + 0.01f, sin * r0, 0.016f,
                    cos * scR + pCos * scW, yArch - 0.02f, sin * scR + pSin * scW, 0.018f,
                    240, 255, 110, 240);
            drawTubeSegment(pose, vc,
                    cos * r0, crownY + 0.01f, sin * r0, 0.016f,
                    cos * scR - pCos * scW, yArch - 0.02f, sin * scR - pSin * scW, 0.018f,
                    240, 255, 110, 240);
        }
        // Expanding golden-lime Bountiful ripple ring
        float ringR = 0.36f + lifeFrac * 0.48f;
        drawPolygonalRing(pose, vc, 12, ringR, 0.032f, -0.02f, t * 0.08f, 225, 255, 105, (int) (210 * (1f - lifeFrac * 0.5f)));
    }

    /**
     * Nefer Seed of Deceit: 2 dramatic dark obsidian-emerald S-curved spiral scythe-vine blades
     * embracing the glowing lime inner Physalis pod from bottom point up into tall sweeping horns
     * (exact match to nefer bloom.webp & nefer bloom 2.webp!).
     */
    private static void drawNeferSpiralBlades(PoseStack.Pose pose, VertexConsumer vc, float t) {
        int segs = 12;
        for (int blade = 0; blade < 2; blade++) {
            float baseAngle = (float) (blade * Math.PI) + t * 0.03f;
            for (int i = 0; i < segs; i++) {
                float f0 = i / (float) segs;
                float f1 = (i + 1) / (float) segs;

                // Vertical sweep from sharp bottom tail (-0.46) wrapping around pod (0.0) up into tall curved horn (+0.64)
                float y0 = -0.46f + f0 * 1.10f;
                float y1 = -0.46f + f1 * 1.10f;

                // S-curve helical twist around the glowing green pod!
                float a0 = baseAngle + f0 * 2.55f;
                float a1 = baseAngle + f1 * 2.55f;

                // Radius bulges wide around the pod equator (f ~ 0.35..0.55) and curves gracefully inward at tail & upper horn tip!
                float r0 = bladeRadius(f0);
                float r1 = bladeRadius(f1);

                // Ribbon half-width tapers to razor-sharp points at both bottom tail and upper scythe horn!
                float hw0 = (float) Math.sin(f0 * Math.PI) * 0.095f + 0.008f;
                float hw1 = (float) Math.sin(f1 * Math.PI) * 0.095f + 0.008f;

                float x0 = (float) Math.cos(a0) * r0, z0 = (float) Math.sin(a0) * r0;
                float x1 = (float) Math.cos(a1) * r1, z1 = (float) Math.sin(a1) * r1;

                // Tangential tilt so the scythe ribbon faces outward like curved obsidian leaves
                float tx0 = (float) -Math.sin(a0) * hw0 * 0.55f, tz0 = (float) Math.cos(a0) * hw0 * 0.55f;
                float tx1 = (float) -Math.sin(a1) * hw1 * 0.55f, tz1 = (float) Math.cos(a1) * hw1 * 0.55f;

                quadDoubleSided(pose, vc,
                        x0 - tx0, y0 - hw0 * 0.65f, z0 - tz0, 0.0f, f0,
                        x0 + tx0, y0 + hw0 * 0.65f, z0 + tz0, 1.0f, f0,
                        x1 + tx1, y1 + hw1 * 0.65f, z1 + tz1, 1.0f, f1,
                        x1 - tx1, y1 - hw1 * 0.65f, z1 - tz1, 0.0f, f1,
                        255, 255, 255, 248,
                        (float) Math.cos(a0), 0.15f, (float) Math.sin(a0));
            }
        }
    }

    private static float bladeRadius(float f) {
        if (f < 0.72f) {
            // Wide embrace around the glowing Physalis pod
            return 0.03f + (float) Math.sin((f / 0.72f) * Math.PI) * 0.30f;
        }
        // Sweeping curved horn flare near top tip
        float u = (f - 0.72f) / 0.28f;
        return 0.04f + (float) Math.sin(u * Math.PI * 0.85f) * 0.14f;
    }

    /** Kaveh Rupture Core: spinning golden hexagonal Sumeru / Mehrak geometric blueprint ring! */
    private static void drawKavehHexRing(PoseStack.Pose pose, VertexConsumer vc, float t) {
        drawPolygonalRing(pose, vc, 6, 0.43f, 0.032f, 0.02f, -t * 0.09f, 255, 220, 76, 230);
        drawPolygonalRing(pose, vc, 6, 0.35f, 0.018f, -0.09f, t * 0.12f, 175, 255, 110, 185);
    }

    /** Lauma / Columbina Lunar-Bloom Core: floating glowing silver-cyan crescent moon halo above crown! */
    private static void drawLaumaCrescentHalo(PoseStack.Pose pose, VertexConsumer vc, float t) {
        float rot = t * 0.08f;
        int steps = 10;
        float yBase = 0.48f;
        float outerR = 0.24f;
        float innerR = 0.16f;
        for (int i = 0; i < steps; i++) {
            float f0 = i / (float) steps;
            float f1 = (i + 1) / (float) steps;
            float a0 = rot + (f0 - 0.5f) * 3.6f;
            float a1 = rot + (f1 - 0.5f) * 3.6f;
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
                    215, 250, 255, 238, 0f, 1f, 0f);
        }
        drawPolygonalRing(pose, vc, 12, 0.38f, 0.015f, 0.02f, -t * 0.05f, 155, 235, 255, 150);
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
            quadDoubleSided(pose, vc,
                    p0[0], p0[1], p0[2], 0.4f, 0.4f,
                    p1[0], p1[1], p1[2], 0.6f, 0.4f,
                    cx, cy + rad, cz, 0.5f, 0.3f,
                    cx, cy + rad, cz, 0.5f, 0.3f,
                    r, g, b, a, 0f, 1f, 0f);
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
