package com.genshincraft.client.render;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.client.FrozenRenderStateAccess;
import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.entity.ModEntities;
import com.genshincraft.entity.ReplicaEntity;
import com.genshincraft.model3d.Genshin3DModelData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.dragon.EnderDragonModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EnderDragonRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.DragonFlightHistory;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Renders Abyss + Hydro (Replica) clones using the ACTUAL cloned enemy's 3D Minecraft model
 * (including a dedicated animated translucent-purple {@link EnderDragonModel} for Ender Dragon Replicas,
 * and the cloned Genshin 3D character mesh for Player Replicas!), tinted translucent cosmic purple!
 */
public class ReplicaRenderer extends EntityRenderer<ReplicaEntity, ReplicaRenderer.ReplicaRenderState> {
    private static final Identifier SOLID_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/shield_solid.png");
    private static final Identifier FIELD_ABYSS_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/field_abyss.png");
    private static final Identifier DRAGON_TEXTURE_LOCATION = Identifier.withDefaultNamespace("textures/entity/enderdragon/dragon.png");
    private static final Identifier DRAGON_EYES_LOCATION = Identifier.withDefaultNamespace("textures/entity/enderdragon/dragon_eyes.png");

    // Dedicated baked EnderDragonModel for clean, animated, translucent-purple Dragon Replicas!
    private final EnderDragonModel dragonModel;

    // Client-side reusable dummy entity instances per EntityType (zero per-frame allocation, cleared on level change!)
    private Level cachedLevel = null;
    private final Map<String, Entity> dummyEntityCache = new HashMap<>();

    // Per-Replica DragonFlightHistory state so each Dragon Replica has smooth animated neck/tail curves!
    private final Map<Integer, DragonHistoryTracker> dragonHistories = new HashMap<>();

    // Reusable 6-bone scratch buffers + 4-slot vertex pool for Player Replica 3D Genshin mesh rendering (zero per-frame GC!)
    private final Matrix4f[] boneMats = new Matrix4f[Genshin3DModelData.LIMB_COUNT];
    private final float[][] playerPosPool = new float[4][];
    private int playerPosPoolCursor = 0;

    private static final class DragonHistoryTracker {
        final DragonFlightHistory history = new DragonFlightHistory();
        int lastTickRecorded = Integer.MIN_VALUE;
    }

    public static class ReplicaRenderState extends EntityRenderState {
        public float yRotDeg = 0f;
        public float ageTicks = 0f;
        public float walkSpeed = 0f;
        public float walkPos = 0f;
        public float cloneScale = 1.0f;
        public boolean playerReplica = false;
        public boolean flyingReplica = false;
        public String characterId = "";
        public String originalEntityTypeId = "";
        public EntityRenderState delegatedEnemyState = null;
        public EnderDragonRenderState dragonState = null;
    }

    public ReplicaRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.45f;
        this.dragonModel = new EnderDragonModel(ctx.bakeLayer(ModelLayers.ENDER_DRAGON));
        for (int i = 0; i < boneMats.length; i++) {
            boneMats[i] = new Matrix4f();
        }
    }

    @Override
    public ReplicaRenderState createRenderState() {
        return new ReplicaRenderState();
    }

    @Override
    protected boolean affectedByCulling(ReplicaEntity entity) {
        // Allow frustum culling on all Replicas so off-screen clones cost zero GPU/CPU work!
        return true;
    }

    private Entity getOrCreateDummyEnemy(Level level, String typeIdStr) {
        if (level == null || typeIdStr == null || typeIdStr.isEmpty()) return null;
        if (this.cachedLevel != level) {
            this.dummyEntityCache.clear();
            this.dragonHistories.clear();
            this.cachedLevel = level;
        }
        if (this.dummyEntityCache.containsKey(typeIdStr)) {
            return this.dummyEntityCache.get(typeIdStr);
        }
        Entity created = null;
        try {
            Identifier id = Identifier.tryParse(typeIdStr);
            if (id != null) {
                Optional<EntityType<?>> opt = BuiltInRegistries.ENTITY_TYPE.getOptional(id);
                if (opt.isPresent()) {
                    EntityType<?> type = opt.get();
                    if (type != ModEntities.REPLICA && !"minecraft:ender_dragon".equals(typeIdStr)) {
                        created = type.create(level, EntitySpawnReason.COMMAND);
                    }
                }
            }
        } catch (Throwable ignored) {
            created = null;
        }
        this.dummyEntityCache.put(typeIdStr, created);
        return created;
    }

    private DragonFlightHistory updateDragonFlightHistory(ReplicaEntity entity, float partialTick) {
        if (this.cachedLevel != entity.level()) {
            this.dummyEntityCache.clear();
            this.dragonHistories.clear();
            this.cachedLevel = entity.level();
        }
        if (this.dragonHistories.size() > 32) {
            this.dragonHistories.clear();
        }
        // EnderDragonModel faces backwards (+Z), so add 180 deg to align its head cleanly toward its target!
        float dragonYaw = Mth.wrapDegrees(Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot()) + 180.0f);
        double curY = Mth.lerp(partialTick, entity.yo, entity.getY());
        DragonHistoryTracker tracker = this.dragonHistories.get(entity.getId());
        if (tracker == null) {
            tracker = new DragonHistoryTracker();
            // Seed entire ring buffer cleanly on first frame so neck/tail never twist or collapse!
            for (int i = 0; i < DragonFlightHistory.LENGTH; i++) {
                tracker.history.record(curY, dragonYaw);
            }
            tracker.lastTickRecorded = entity.tickCount;
            this.dragonHistories.put(entity.getId(), tracker);
        } else if (entity.tickCount != tracker.lastTickRecorded) {
            tracker.history.record(entity.getY(), Mth.wrapDegrees(entity.getYRot() + 180.0f));
            tracker.lastTickRecorded = entity.tickCount;
        }
        return tracker.history;
    }

    @Override
    public void extractRenderState(ReplicaEntity entity, ReplicaRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.yRotDeg = entity.getYRot();
        state.ageTicks = entity.tickCount + partialTick;
        state.walkSpeed = entity.walkAnimation.speed(partialTick);
        state.walkPos = entity.walkAnimation.position(partialTick);
        state.cloneScale = entity.getCloneScale();
        state.playerReplica = entity.isPlayerReplica();
        state.flyingReplica = entity.isFlyingReplica();
        state.characterId = entity.getCharacterId();
        state.originalEntityTypeId = entity.getOriginalEntityTypeId();
        state.delegatedEnemyState = null;
        state.dragonState = null;

        // Special dedicated path for Ender Dragon Replicas (since EnderDragonRenderer is NOT a LivingEntityRenderer!)
        if (!state.playerReplica && "minecraft:ender_dragon".equals(state.originalEntityTypeId)) {
            EnderDragonRenderState ds = new EnderDragonRenderState();
            ds.x = state.x;
            ds.y = state.y;
            ds.z = state.z;
            ds.distanceToCameraSq = state.distanceToCameraSq;
            ds.lightCoords = state.lightCoords;
            ds.ageInTicks = state.ageTicks;
            ds.partialTicks = partialTick;
            ds.flapTime = (state.ageTicks * 0.045f) % 1.0f;
            ds.deathTime = 0.0f;
            ds.hasRedOverlay = entity.hurtTime > 0;
            ds.isLandingOrTakingOff = false;
            ds.isSitting = false;
            ds.distanceToEgg = 12.0;
            ds.flightHistory.copyFrom(updateDragonFlightHistory(entity, partialTick));
            state.dragonState = ds;
            return;
        }

        // Standard enemy Replicas -> prefer extracting directly from the REAL live original mob so variants,
        // sizes (Slimes/Magma Cubes/Phantoms), wool colors, villager professions, Enderman carried blocks,
        // armor, held items, and custom modded models match 100% EXACTLY!
        if (!state.playerReplica && state.originalEntityTypeId != null && !state.originalEntityTypeId.isEmpty()) {
            Entity sourceMob = null;
            int origId = entity.getOriginalEntityId();
            if (origId >= 0 && entity.level() != null) {
                Entity liveOrig = entity.level().getEntity(origId);
                if (liveOrig instanceof LivingEntity
                        && !(liveOrig instanceof ReplicaEntity)
                        && !(liveOrig instanceof net.minecraft.world.entity.player.Player)
                        && !(liveOrig instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon)) {
                    sourceMob = liveOrig;
                }
            }
            boolean usingDummy = (sourceMob == null);
            if (usingDummy) {
                sourceMob = getOrCreateDummyEnemy(entity.level(), state.originalEntityTypeId);
            }
            if (sourceMob != null && !(sourceMob instanceof ReplicaEntity)) {
                try {
                    if (usingDummy) {
                        sourceMob.setPosRaw(entity.getX(), entity.getY(), entity.getZ());
                        sourceMob.xo = entity.xo;
                        sourceMob.yo = entity.yo;
                        sourceMob.zo = entity.zo;
                        sourceMob.setYRot(entity.getYRot());
                        sourceMob.yRotO = entity.yRotO;
                        sourceMob.setXRot(entity.getXRot());
                        sourceMob.xRotO = entity.xRotO;
                        sourceMob.tickCount = entity.tickCount;
                        sourceMob.setPose(entity.getPose());
                        if (sourceMob instanceof LivingEntity dummyLiving) {
                            dummyLiving.yBodyRot = entity.yBodyRot;
                            dummyLiving.yBodyRotO = entity.yBodyRotO;
                            dummyLiving.yHeadRot = entity.yHeadRot;
                            dummyLiving.yHeadRotO = entity.yHeadRotO;
                            dummyLiving.hurtTime = entity.hurtTime;
                            dummyLiving.deathTime = entity.deathTime;
                            // Only sync mainhand if changed (avoids copying 6 ItemStacks every single frame!)
                            if (dummyLiving.getMainHandItem().getItem() != entity.getMainHandItem().getItem()) {
                                dummyLiving.setItemSlot(EquipmentSlot.MAINHAND, entity.getMainHandItem());
                            }
                        }
                    }

                    EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
                    EntityRenderState delegated = dispatcher.extractEntity(sourceMob, partialTick);
                    if (delegated != null) {
                        delegated.x = state.x;
                        delegated.y = state.y;
                        delegated.z = state.z;
                        delegated.distanceToCameraSq = state.distanceToCameraSq;
                        // Fullbright light makes the single-pass purple tint glow vividly even on dark mobs (zero 2nd pass needed!)
                        delegated.lightCoords = 0x00F000F0;
                        delegated.isInvisible = false;
                        delegated.nameTag = null;
                        delegated.shadowRadius = 0.0f;
                        delegated.shadowPieces.clear();

                        if (delegated instanceof LivingEntityRenderState livingState) {
                            float headRot = Mth.rotLerp(partialTick, entity.yHeadRotO, entity.yHeadRot);
                            float bodyRot = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
                            livingState.bodyRot = bodyRot;
                            livingState.yRot = Mth.wrapDegrees(headRot - bodyRot);
                            livingState.xRot = entity.getXRot(partialTick);
                            livingState.walkAnimationPos = state.walkPos;
                            livingState.walkAnimationSpeed = state.walkSpeed;
                            livingState.ageInTicks = state.ageTicks;
                            livingState.hasRedOverlay = entity.hurtTime > 0;
                            livingState.deathTime = 0.0f;
                            if (usingDummy) {
                                livingState.isBaby = entity.isClonedBaby();
                            }
                            livingState.isInvisibleToPlayer = false;
                        }
                        if (delegated instanceof FrozenRenderStateAccess access) {
                            access.genshincraft$setReplicaPurple(true);
                        }
                        state.delegatedEnemyState = delegated;
                    }
                } catch (Throwable ignored) {
                    state.delegatedEnemyState = null;
                }
            }
        }
    }

    @Override
    public void submit(ReplicaRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        float sc = state.cloneScale;
        float t = state.ageTicks;
        float swing = (float) Math.sin(state.walkPos * 0.6662f) * Math.min(1.0f, state.walkSpeed) * 0.65f;

        // 1. Translucent purple swirling Hydro-Abyss ground ring under nearby grounded Replicas
        if (!state.flyingReplica && state.dragonState == null && state.distanceToCameraSq <= 784.0) {
            poseStack.pushPose();
            Matrix4f ringMat = new Matrix4f().rotateY(t * 0.08f);
            poseStack.mulPose(ringMat);
            float ringR = 0.72f * sc;
            collector.submitCustomGeometry(poseStack, Genshin3DCharacterLayer.getGenshinVfxRenderType(FIELD_ABYSS_TEX), (pose, vc) -> {
                vc.addVertex(pose, -ringR, 0.05f, -ringR).setColor(175, 108, 255, 190).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                vc.addVertex(pose,  ringR, 0.05f, -ringR).setColor(175, 108, 255, 190).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                vc.addVertex(pose,  ringR, 0.05f,  ringR).setColor(175, 108, 255, 190).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
                vc.addVertex(pose, -ringR, 0.05f,  ringR).setColor(175, 108, 255, 190).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0f, 1f, 0f);
            });
            poseStack.popPose();
        }

        // 2a. Ender Dragon Replica -> animated translucent cosmic-purple EnderDragonModel!
        if (state.dragonState != null) {
            submitPurpleDragonModel(state.dragonState, poseStack, collector);
            super.submit(state, poseStack, collector, camera);
            return;
        }

        // 2b. Standard Enemy Replica -> render the ACTUAL cloned enemy's real 3D model tinted translucent purple!
        if (!state.playerReplica && state.delegatedEnemyState != null) {
            try {
                Minecraft.getInstance().getEntityRenderDispatcher().submit(
                        state.delegatedEnemyState, camera, 0.0, 0.0, 0.0, poseStack, collector);
                super.submit(state, poseStack, collector, camera);
                return;
            } catch (Throwable ignored) {
                // Fall through to purple silhouette fallback if a third-party entity renderer fails
            }
        }

        // 2c. Player Replica -> render the cloned Genshin character's real 3D .gcmodel tinted translucent purple!
        if (state.playerReplica && state.characterId != null && !state.characterId.isEmpty()) {
            Genshin3DModelLoader.LoadedCharacterModel loaded = Genshin3DModelLoader.get(state.characterId, false);
            if (loaded != null) {
                submitPurple3DCharacterModel(loaded, state, swing, poseStack, collector);
                super.submit(state, poseStack, collector, camera);
                return;
            }
        }

        // 2d. Graceful fallback: translucent cosmic-purple humanoid figure
        Identifier bodyTex = SOLID_TEX;
        if (state.playerReplica && state.characterId != null && !state.characterId.isEmpty()) {
            var skin = CharacterSkinManager.getSkinForCharacter(state.characterId, false);
            if (skin != null && skin.body() != null) {
                bodyTex = skin.body().texturePath();
            }
        }

        poseStack.pushPose();
        poseStack.scale(sc, sc, sc);
        poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(-state.yRotDeg)));

        final int r = 178, g = 104, b = 255, a = 205;
        collector.submitCustomGeometry(poseStack, Genshin3DCharacterLayer.getGenshinVfxRenderType(bodyTex), (pose, vc) -> {
            drawBox(pose, vc, -0.22f, 1.38f, -0.22f, 0.22f, 1.82f, 0.22f, r, g, b, a);
            drawBox(pose, vc, -0.24f, 0.72f, -0.13f, 0.24f, 1.38f, 0.13f, r - 18, g - 16, b, a);
            float armZ = swing * 0.22f;
            drawBox(pose, vc, -0.40f, 0.72f, -0.10f + armZ, -0.24f, 1.36f, 0.10f + armZ, r - 10, g - 10, b, a);
            drawBox(pose, vc,  0.24f, 0.72f, -0.10f - armZ,  0.40f, 1.36f, 0.10f - armZ, r - 10, g - 10, b, a);
            float legZ = -swing * 0.24f;
            drawBox(pose, vc, -0.22f, 0.02f, -0.11f + legZ, -0.02f, 0.72f, 0.11f + legZ, r - 24, g - 22, b, a);
            drawBox(pose, vc,  0.02f, 0.02f, -0.11f - legZ,  0.22f, 0.72f, 0.11f - legZ, r - 24, g - 22, b, a);
        });

        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }

    private void submitPurpleDragonModel(EnderDragonRenderState dragonState,
                                         PoseStack poseStack, SubmitNodeCollector collector) {
        poseStack.pushPose();
        poseStack.translate(0.0f, 1.6f, 0.0f);
        float dragonScale = 0.72f;
        poseStack.scale(dragonScale, dragonScale, dragonScale);

        float histYRot = dragonState.getHistoricalPos(7).yRot();
        float pitchDelta = (float) (dragonState.getHistoricalPos(5).y() - dragonState.getHistoricalPos(10).y());
        poseStack.mulPose(new Matrix4f()
                .rotateY((float) Math.toRadians(-histYRot))
                .rotateX((float) Math.toRadians(Math.max(-30.0f, Math.min(30.0f, pitchDelta * 10.0f)))));
        poseStack.translate(0.0f, 0.0f, 1.0f);
        poseStack.scale(-1.0f, -1.0f, 1.0f);
        poseStack.translate(0.0f, -1.501f, 0.0f);

        // Single fullbright cosmic-purple translucent dragon pass + glowing eyes (eliminates expensive 2nd full-dragon pass!)
        int overlay = OverlayTexture.pack(0.0f, dragonState.hasRedOverlay);
        collector.submitModel(this.dragonModel, dragonState, poseStack,
                RenderTypes.entityTranslucent(DRAGON_TEXTURE_LOCATION),
                0x00F000F0, overlay, 0xD8D078FF, null, 0);
        collector.submitModel(this.dragonModel, dragonState, poseStack,
                RenderTypes.eyes(DRAGON_EYES_LOCATION),
                0x00F000F0, OverlayTexture.NO_OVERLAY, 0xFFEE99FF, null, 0);
        poseStack.popPose();
    }

    private void submitPurple3DCharacterModel(Genshin3DModelLoader.LoadedCharacterModel loaded,
                                              ReplicaRenderState state, float swing,
                                              PoseStack poseStack, SubmitNodeCollector collector) {
        Genshin3DModelData mesh = loaded.mesh();
        for (Matrix4f m : boneMats) m.identity();

        buildPivotX(boneMats[Genshin3DModelData.LIMB_RIGHT_ARM], mesh, Genshin3DModelData.LIMB_RIGHT_ARM, -swing * 0.75f);
        buildPivotX(boneMats[Genshin3DModelData.LIMB_LEFT_ARM], mesh, Genshin3DModelData.LIMB_LEFT_ARM, swing * 0.75f);
        buildPivotX(boneMats[Genshin3DModelData.LIMB_RIGHT_LEG], mesh, Genshin3DModelData.LIMB_RIGHT_LEG, swing * 0.85f);
        buildPivotX(boneMats[Genshin3DModelData.LIMB_LEFT_LEG], mesh, Genshin3DModelData.LIMB_LEFT_LEG, -swing * 0.85f);

        int vcCount = mesh.vertCount;
        int needed = vcCount * 3;
        int slot = playerPosPoolCursor++ & 3;
        float[] posSnap = playerPosPool[slot];
        if (posSnap == null || posSnap.length < needed) {
            posSnap = new float[needed];
            playerPosPool[slot] = posSnap;
        }
        final float[] verts = posSnap;
        float[] srcPos = mesh.pos;
        byte[] l0Arr = mesh.limb0;
        byte[] l1Arr = mesh.limb1;
        float[] w0Arr = mesh.w0;

        for (int v = 0; v < vcCount; v++) {
            int p3 = v * 3;
            float px = srcPos[p3], py = srcPos[p3 + 1], pz = srcPos[p3 + 2];
            Matrix4f m0 = boneMats[l0Arr[v]];
            float x0 = m0.m00() * px + m0.m10() * py + m0.m20() * pz + m0.m30();
            float y0 = m0.m01() * px + m0.m11() * py + m0.m21() * pz + m0.m31();
            float z0 = m0.m02() * px + m0.m12() * py + m0.m22() * pz + m0.m32();
            float w0 = w0Arr[v];
            if (w0 < 0.996f) {
                Matrix4f m1 = boneMats[l1Arr[v]];
                float w1 = 1.0f - w0;
                x0 = x0 * w0 + (m1.m00() * px + m1.m10() * py + m1.m20() * pz + m1.m30()) * w1;
                y0 = y0 * w0 + (m1.m01() * px + m1.m11() * py + m1.m21() * pz + m1.m31()) * w1;
                z0 = z0 * w0 + (m1.m02() * px + m1.m12() * py + m1.m22() * pz + m1.m32()) * w1;
            }
            posSnap[p3] = x0;
            posSnap[p3 + 1] = y0;
            posSnap[p3 + 2] = z0;
        }

        final float[] uvArr = mesh.uv;
        final int[] idxArr = mesh.indices;
        final int triCount = mesh.triCount;
        final int light = 0x00F000F0;

        poseStack.pushPose();
        poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(180.0f - state.yRotDeg)));
        poseStack.scale(-1.0f, -1.0f, 1.0f);
        poseStack.translate(0.0f, -Genshin3DCharacterLayer.FEET_Y, 0.0f);

        collector.submitCustomGeometry(poseStack, Genshin3DCharacterLayer.getGenshinVfxRenderType(loaded.textureId()), (pose, vc) -> {
            for (int t = 0; t < triCount; t++) {
                int tb = t * 3;
                int i0 = idxArr[tb];
                int i1 = idxArr[tb + 1];
                int i2 = idxArr[tb + 2];
                emitPurpleMeshVert(vc, pose, verts, uvArr, i0, light);
                emitPurpleMeshVert(vc, pose, verts, uvArr, i1, light);
                emitPurpleMeshVert(vc, pose, verts, uvArr, i2, light);
                emitPurpleMeshVert(vc, pose, verts, uvArr, i2, light);
            }
        });
        poseStack.popPose();
    }

    private static void buildPivotX(Matrix4f out, Genshin3DModelData mesh, int limb, float rx) {
        out.identity();
        if (rx == 0.0f) return;
        float px = mesh.pivotX[limb];
        float py = mesh.pivotY[limb];
        float pz = mesh.pivotZ[limb];
        out.translate(px, py, pz).rotateX(rx).translate(-px, -py, -pz);
    }

    private static void emitPurpleMeshVert(VertexConsumer vc, PoseStack.Pose pose,
                                           float[] pos, float[] uv, int vi, int light) {
        int p3 = vi * 3;
        int u2 = vi * 2;
        vc.addVertex(pose, pos[p3], pos[p3 + 1], pos[p3 + 2])
                .setColor(178, 104, 255, 205)
                .setUv(uv[u2], uv[u2 + 1])
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, 0.0f, -1.0f, 0.0f);
    }

    private static void drawBox(PoseStack.Pose pose, VertexConsumer vc,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                int r, int g, int b, int a) {
        quad(pose, vc, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, a, 0f, 0f, 1f);
        quad(pose, vc, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, b, a, 0f, 0f, -1f);
        quad(pose, vc, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, a, -1f, 0f, 0f);
        quad(pose, vc, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, b, a, 1f, 0f, 0f);
        quad(pose, vc, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, b, a, 0f, 1f, 0f);
        quad(pose, vc, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, a, 0f, -1f, 0f);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer vc,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             int r, int g, int b, int a, float nx, float ny, float nz) {
        int ov = OverlayTexture.NO_OVERLAY;
        int lt = 0x00F000F0;
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(0f, 1f).setOverlay(ov).setLight(lt).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(1f, 1f).setOverlay(ov).setLight(lt).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(1f, 0f).setOverlay(ov).setLight(lt).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(0f, 0f).setOverlay(ov).setLight(lt).setNormal(pose, nx, ny, nz);
    }
}
