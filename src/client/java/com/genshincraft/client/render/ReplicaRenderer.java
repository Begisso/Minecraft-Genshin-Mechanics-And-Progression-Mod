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
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Renders Abyss + Hydro (Replica) clones using the ACTUAL cloned enemy's 3D Minecraft model
 * (or the cloned Genshin 3D character mesh for Player Replicas!), tinted translucent cosmic purple,
 * above a swirling purple Hydro-Abyss ground aura ring!
 */
public class ReplicaRenderer extends EntityRenderer<ReplicaEntity, ReplicaRenderer.ReplicaRenderState> {
    private static final Identifier SOLID_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/shield_solid.png");
    private static final Identifier FIELD_ABYSS_TEX = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/field_abyss.png");

    // Client-side reusable dummy entity instances per EntityType (zero per-frame allocation, cleared on level change!)
    private Level cachedLevel = null;
    private final Map<String, Entity> dummyEntityCache = new HashMap<>();

    // Reusable 6-bone scratch buffers for Player Replica 3D Genshin mesh rendering
    private final Matrix4f[] boneMats = new Matrix4f[Genshin3DModelData.LIMB_COUNT];

    public static class ReplicaRenderState extends EntityRenderState {
        public float yRotDeg = 0f;
        public float ageTicks = 0f;
        public float walkSpeed = 0f;
        public float walkPos = 0f;
        public float cloneScale = 1.0f;
        public boolean playerReplica = false;
        public String characterId = "";
        public String originalEntityTypeId = "";
        public EntityRenderState delegatedEnemyState = null;
    }

    public ReplicaRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.45f;
        for (int i = 0; i < boneMats.length; i++) {
            boneMats[i] = new Matrix4f();
        }
    }

    @Override
    public ReplicaRenderState createRenderState() {
        return new ReplicaRenderState();
    }

    private Entity getOrCreateDummyEnemy(Level level, String typeIdStr) {
        if (level == null || typeIdStr == null || typeIdStr.isEmpty()) return null;
        if (this.cachedLevel != level) {
            this.dummyEntityCache.clear();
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
                    if (type != ModEntities.REPLICA) {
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

    @Override
    public void extractRenderState(ReplicaEntity entity, ReplicaRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.yRotDeg = entity.getYRot();
        state.ageTicks = entity.tickCount + partialTick;
        state.walkSpeed = entity.walkAnimation.speed(partialTick);
        state.walkPos = entity.walkAnimation.position(partialTick);
        state.cloneScale = entity.getCloneScale();
        state.playerReplica = entity.isPlayerReplica();
        state.characterId = entity.getCharacterId();
        state.originalEntityTypeId = entity.getOriginalEntityTypeId();
        state.delegatedEnemyState = null;

        // Extract the real cloned enemy's EntityRenderState and flag it translucent cosmic purple!
        if (!state.playerReplica && state.originalEntityTypeId != null && !state.originalEntityTypeId.isEmpty()) {
            Entity dummy = getOrCreateDummyEnemy(entity.level(), state.originalEntityTypeId);
            if (dummy != null && !(dummy instanceof ReplicaEntity)) {
                try {
                    dummy.setPosRaw(entity.getX(), entity.getY(), entity.getZ());
                    dummy.xo = entity.xo;
                    dummy.yo = entity.yo;
                    dummy.zo = entity.zo;
                    dummy.setYRot(entity.getYRot());
                    dummy.yRotO = entity.yRotO;
                    dummy.setXRot(entity.getXRot());
                    dummy.xRotO = entity.xRotO;
                    dummy.tickCount = entity.tickCount;
                    dummy.setPose(entity.getPose());

                    if (dummy instanceof LivingEntity dummyLiving) {
                        dummyLiving.yBodyRot = entity.yBodyRot;
                        dummyLiving.yBodyRotO = entity.yBodyRotO;
                        dummyLiving.yHeadRot = entity.yHeadRot;
                        dummyLiving.yHeadRotO = entity.yHeadRotO;
                        dummyLiving.hurtTime = entity.hurtTime;
                        dummyLiving.deathTime = entity.deathTime;
                        for (EquipmentSlot slot : EquipmentSlot.values()) {
                            dummyLiving.setItemSlot(slot, entity.getItemBySlot(slot));
                        }
                    }

                    EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
                    EntityRenderState delegated = dispatcher.extractEntity(dummy, partialTick);
                    if (delegated != null) {
                        delegated.x = state.x;
                        delegated.y = state.y;
                        delegated.z = state.z;
                        delegated.distanceToCameraSq = state.distanceToCameraSq;
                        delegated.lightCoords = state.lightCoords;
                        delegated.isInvisible = false;
                        delegated.nameTag = null;
                        delegated.shadowRadius = 0.0f;
                        delegated.shadowPieces.clear();

                        if (delegated instanceof LivingEntityRenderState livingState) {
                            livingState.walkAnimationPos = state.walkPos;
                            livingState.walkAnimationSpeed = state.walkSpeed;
                            livingState.ageInTicks = state.ageTicks;
                            livingState.isBaby = entity.isClonedBaby();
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

        // 1. Translucent purple swirling Hydro-Abyss ground ring under Replica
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

        // 2a. Enemy Replica -> render the ACTUAL cloned enemy's real 3D model tinted translucent purple!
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

        // 2b. Player Replica -> render the cloned Genshin character's real 3D .gcmodel tinted translucent purple!
        if (state.playerReplica && state.characterId != null && !state.characterId.isEmpty()) {
            Genshin3DModelLoader.LoadedCharacterModel loaded = Genshin3DModelLoader.get(state.characterId, false);
            if (loaded != null) {
                submitPurple3DCharacterModel(loaded, state, swing, poseStack, collector);
                super.submit(state, poseStack, collector, camera);
                return;
            }
        }

        // 2c. Graceful fallback: translucent cosmic-purple humanoid figure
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

    private void submitPurple3DCharacterModel(Genshin3DModelLoader.LoadedCharacterModel loaded,
                                              ReplicaRenderState state, float swing,
                                              PoseStack poseStack, SubmitNodeCollector collector) {
        Genshin3DModelData mesh = loaded.mesh();
        for (Matrix4f m : boneMats) m.identity();

        // Animate walking legs and swinging arms in PlayerModel space (+Y down)
        buildPivotX(boneMats[Genshin3DModelData.LIMB_RIGHT_ARM], mesh, Genshin3DModelData.LIMB_RIGHT_ARM, -swing * 0.75f);
        buildPivotX(boneMats[Genshin3DModelData.LIMB_LEFT_ARM], mesh, Genshin3DModelData.LIMB_LEFT_ARM, swing * 0.75f);
        buildPivotX(boneMats[Genshin3DModelData.LIMB_RIGHT_LEG], mesh, Genshin3DModelData.LIMB_RIGHT_LEG, swing * 0.85f);
        buildPivotX(boneMats[Genshin3DModelData.LIMB_LEFT_LEG], mesh, Genshin3DModelData.LIMB_LEFT_LEG, -swing * 0.85f);

        int vcCount = mesh.vertCount;
        float[] posSnap = new float[vcCount * 3];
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
        final int light = state.lightCoords;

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
                emitPurpleMeshVert(vc, pose, posSnap, uvArr, i0, light);
                emitPurpleMeshVert(vc, pose, posSnap, uvArr, i1, light);
                emitPurpleMeshVert(vc, pose, posSnap, uvArr, i2, light);
                emitPurpleMeshVert(vc, pose, posSnap, uvArr, i2, light);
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
