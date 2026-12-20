package com.genshincraft.client.render;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.CharacterModelProfile;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.element.Element;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * Renders articulated, Minecraft-styled 3D Genshin Character accessories anchored cleanly to the player's
 * Head & Torso (Top Hats, Witch Hats, Kasa Hats, Berets, Antlers, Qilin/Oni/Bull Horns, Fox/Cat/Bat Ears,
 * Flowing Capes, Scarves, Long Swaying Hair/Braids, Single & Twin Animal Tails, plus a glowing 3D Elemental Vision!).
 */
public final class GenshinCharacterFeatureLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final Identifier ACCESSORY_TEX =
            Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/entity/accessory_white.png");
    private static final float PX = 1.0f / 16.0f;

    public GenshinCharacterFeatureLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
                       AvatarRenderState state, float yRot, float xRot) {
        if (state.isSpectator || state.isInvisible) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || ClientGenshinState.playerData == null) return;
        if (state.id != mc.player.getId()) return;

        CharacterInstance active = ClientGenshinState.playerData.getActiveCharacter();
        if (active == null) return;

        boolean altSkin = active.useAlternateSkin && active.hasUnlockedAlternateSkin();
        CharacterModelProfile.Spec spec = CharacterModelProfile.get(active.characterId, altSkin);
        PlayerModel parent = this.getParentModel();
        Element el = active.def().element();

        // === 1. HEAD-ANCHORED 3D HATS, HORNS, ANTLERS, EARS & ORNAMENTS ===
        if (spec.headAcc() != CharacterModelProfile.HeadAccessory.NONE) {
            poseStack.pushPose();
            parent.head.translateAndRotate(poseStack);
            renderHeadAccessory(poseStack, collector, packedLight, spec);
            poseStack.popPose();
        }

        // === 2. BODY-ANCHORED 3D CAPES, SCARVES, FLOWING HAIR, TAILS & GLOWING VISION ===
        poseStack.pushPose();
        parent.body.translateAndRotate(poseStack);
        renderBackAccessory(poseStack, collector, packedLight, state, spec);
        renderElementalVision(poseStack, collector, packedLight, el);
        if ("raiden".equals(active.characterId) && ClientGenshinState.playerData.raidenEyeTicks > 0) {
            renderRaidenChakraHalo(poseStack, collector, state);
        }
        poseStack.popPose();
    }

    private static void renderHeadAccessory(PoseStack poseStack, SubmitNodeCollector collector,
                                            int light, CharacterModelProfile.Spec spec) {
        int pri = spec.headPrimaryRgb();
        int acc = spec.headAccentRgb();
        int dark = darken(pri, 0.72f);

        switch (spec.headAcc()) {
            case TOP_HAT -> {
                poseStack.rotate(Axis.ZP.rotationDegrees(9.0f));
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                    addBox(vc, pose, -5.2f, -9.1f, -5.2f, 5.2f, -8.1f, 5.2f, pri, light);   // Brim
                    addBox(vc, pose, -3.5f, -14.0f, -3.5f, 3.5f, -9.1f, 3.5f, pri, light);  // Tall crown
                    addBox(vc, pose, -3.7f, -10.5f, -3.7f, 3.7f, -9.1f, 3.7f, acc, light);  // Ribbon band
                    addBox(vc, pose, 3.3f, -10.6f, -1.6f, 4.9f, -8.3f, 1.6f, acc, light);   // Side bow
                    addBox(vc, pose, 3.8f, -8.3f, 0.4f, 4.8f, -5.5f, 1.8f, acc, light);     // Hanging ribbon
                });
            }
            case WITCH_HAT -> {
                poseStack.rotate(Axis.ZP.rotationDegrees(-6.0f));
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                    addBox(vc, pose, -6.8f, -9.0f, -6.8f, 6.8f, -8.0f, 6.8f, pri, light);   // Wide brim
                    addBox(vc, pose, -4.4f, -11.2f, -4.4f, 4.4f, -9.0f, 4.4f, pri, light);  // Lower cone
                    addBox(vc, pose, -4.6f, -9.9f, -4.6f, 4.6f, -9.0f, 4.6f, acc, light);   // Gold band
                    addBox(vc, pose, -3.0f, -13.4f, -2.6f, 3.0f, -11.2f, 3.4f, pri, light); // Mid cone
                    addBox(vc, pose, -1.6f, -15.4f, -0.8f, 1.6f, -13.4f, 2.4f, dark, light);// Pointed tip
                });
            }
            case KASA_HAT -> {
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                    addBox(vc, pose, -8.4f, -8.9f, -8.4f, 8.4f, -7.9f, 8.4f, pri, light);   // Wide outer rim
                    addBox(vc, pose, -8.6f, -8.2f, -8.6f, 8.6f, -7.8f, 8.6f, acc, light);   // Glowing cyan rim edge
                    addBox(vc, pose, -5.8f, -10.3f, -5.8f, 5.8f, -8.9f, 5.8f, dark, light); // Mid dome
                    addBox(vc, pose, -3.0f, -11.4f, -3.0f, 3.0f, -10.3f, 3.0f, acc, light); // Crown peak
                    // Hanging back silk veils
                    addBox(vc, pose, -3.5f, -7.9f, 6.8f, -1.5f, -1.5f, 7.6f, acc, light);
                    addBox(vc, pose, 1.5f, -7.9f, 6.8f, 3.5f, -1.5f, 7.6f, acc, light);
                });
            }
            case WIDE_HAT -> {
                poseStack.rotate(Axis.XP.rotationDegrees(-4.0f));
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                    addBox(vc, pose, -6.5f, -9.0f, -6.5f, 6.5f, -8.1f, 6.5f, pri, light);   // Wide brim
                    addBox(vc, pose, -4.4f, -11.8f, -4.4f, 4.4f, -9.0f, 4.4f, pri, light);  // Crown
                    addBox(vc, pose, -4.6f, -9.8f, -4.6f, 4.6f, -9.0f, 4.6f, acc, light);   // Hat band
                    addBox(vc, pose, -1.6f, -11.4f, -5.0f, 1.6f, -8.8f, -4.3f, acc, light); // Front flower/emblem
                });
            }
            case BERET -> {
                poseStack.rotate(Axis.ZP.rotationDegrees(-11.0f));
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                    addBox(vc, pose, -4.8f, -10.4f, -4.8f, 4.8f, -8.0f, 4.8f, pri, light);  // Beret body
                    addBox(vc, pose, -3.6f, -11.2f, -3.6f, 3.6f, -10.4f, 3.6f, pri, light); // Rounded top
                    addBox(vc, pose, 2.4f, -10.6f, -4.9f, 4.5f, -8.5f, -3.4f, acc, light);  // Cecilia/clover flower
                });
            }
            case JIANGSHI_HAT -> {
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                    addBox(vc, pose, -5.2f, -9.0f, -5.2f, 5.2f, -8.1f, 5.2f, pri, light);
                    addBox(vc, pose, -4.2f, -11.8f, -4.2f, 4.2f, -9.0f, 4.2f, pri, light);
                    addBox(vc, pose, -1.2f, -12.6f, -1.2f, 1.2f, -11.8f, 1.2f, acc, light); // Top bead
                    // Hanging yellow Jiangshi paper talisman in front of forehead!
                    addBox(vc, pose, -1.2f, -8.8f, -5.2f, 1.2f, -4.4f, -4.6f, acc, light);
                });
            }
            case ANUBIS_HOOD -> {
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                    addBox(vc, pose, -4.6f, -9.4f, -4.6f, 4.6f, -8.0f, 4.6f, pri, light);
                    addBox(vc, pose, -1.4f, -9.8f, -5.0f, 1.4f, -7.8f, -4.3f, acc, light);  // Golden Anubis crest
                    // Tall pointed Jackal ears!
                    addBox(vc, pose, -4.2f, -14.8f, -1.0f, -2.2f, -9.2f, 1.2f, pri, light);
                    addBox(vc, pose, 2.2f, -14.8f, -1.0f, 4.2f, -9.2f, 1.2f, pri, light);
                    addBox(vc, pose, -3.7f, -13.8f, -1.1f, -2.7f, -9.6f, -0.7f, acc, light);
                    addBox(vc, pose, 2.7f, -13.8f, -1.1f, 3.7f, -9.6f, -0.7f, acc, light);
                });
            }
            case CROWN_HORNS -> {
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                    addBox(vc, pose, -4.4f, -9.3f, -4.5f, 4.4f, -8.1f, 4.4f, acc, light);   // Golden circlet
                    addBox(vc, pose, -1.2f, -10.5f, -4.8f, 1.2f, -8.2f, -4.2f, acc, light); // Center gem mount
                    // Twin sculpted Goddess of Flowers horns
                    addBox(vc, pose, -6.2f, -12.4f, -1.6f, -4.2f, -8.8f, 0.6f, pri, light);
                    addBox(vc, pose, 4.2f, -12.4f, -1.6f, 6.2f, -8.8f, 0.6f, pri, light);
                    addBox(vc, pose, -5.6f, -14.2f, -1.0f, -4.4f, -12.2f, 0.4f, acc, light);
                    addBox(vc, pose, 4.4f, -14.2f, -1.0f, 5.6f, -12.2f, 0.4f, acc, light);
                });
            }
            case ANTLERS -> {
                // Lauma's luminous Spirit Envoy Stag Antlers (fullbright ethereal glow!)
                int glowLight = 0xF000F0;
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                    // Main left & right antler stems
                    addBox(vc, pose, -4.2f, -12.2f, -0.8f, -3.0f, -8.0f, 0.6f, acc, glowLight);
                    addBox(vc, pose, 3.0f, -12.2f, -0.8f, 4.2f, -8.0f, 0.6f, acc, glowLight);
                    // Outer upward branching tines
                    addBox(vc, pose, -6.4f, -14.8f, -0.6f, -4.0f, -11.6f, 0.6f, pri, glowLight);
                    addBox(vc, pose, 4.0f, -14.8f, -0.6f, 6.4f, -11.6f, 0.6f, pri, glowLight);
                    // Inner forward tines
                    addBox(vc, pose, -3.4f, -14.2f, -2.0f, -2.2f, -11.4f, -0.6f, pri, glowLight);
                    addBox(vc, pose, 2.2f, -14.2f, -2.0f, 3.4f, -11.4f, -0.6f, pri, glowLight);
                });
            }
            case QILIN_HORNS -> {
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                    // Curved dark-crimson Qilin horns sweeping back!
                    addBox(vc, pose, -4.2f, -10.8f, -1.4f, -2.8f, -8.0f, 0.4f, pri, light);
                    addBox(vc, pose, 2.8f, -10.8f, -1.4f, 4.2f, -8.0f, 0.4f, pri, light);
                    addBox(vc, pose, -4.4f, -12.2f, 0.4f, -3.2f, -10.2f, 3.8f, acc, light);
                    addBox(vc, pose, 3.2f, -12.2f, 0.4f, 4.4f, -10.2f, 3.8f, acc, light);
                });
            }
            case ONI_HORNS -> {
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                    addBox(vc, pose, -3.6f, -11.2f, -4.6f, -2.2f, -8.0f, -3.2f, pri, light);
                    addBox(vc, pose, 2.2f, -11.2f, -4.6f, 3.6f, -8.0f, -3.2f, pri, light);
                    addBox(vc, pose, -3.4f, -13.2f, -5.0f, -2.4f, -11.2f, -3.8f, acc, light);
                    addBox(vc, pose, 2.4f, -13.2f, -5.0f, 3.4f, -11.2f, -3.8f, acc, light);
                });
            }
            case BULL_HORNS -> {
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                    addBox(vc, pose, -6.2f, -9.8f, -1.2f, -4.0f, -8.0f, 0.8f, pri, light);
                    addBox(vc, pose, 4.0f, -9.8f, -1.2f, 6.2f, -8.0f, 0.8f, pri, light);
                    addBox(vc, pose, -6.8f, -12.0f, -1.4f, -5.4f, -9.6f, 0.4f, acc, light);
                    addBox(vc, pose, 5.4f, -12.0f, -1.4f, 6.8f, -9.6f, 0.4f, acc, light);
                });
            }
            case FOX_EARS -> {
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                    addBox(vc, pose, -4.8f, -12.8f, -0.8f, -2.2f, -8.0f, 1.4f, pri, light);
                    addBox(vc, pose, 2.2f, -12.8f, -0.8f, 4.8f, -8.0f, 1.4f, pri, light);
                    addBox(vc, pose, -4.2f, -11.8f, -1.0f, -2.8f, -8.6f, -0.6f, acc, light);
                    addBox(vc, pose, 2.8f, -11.8f, -1.0f, 4.2f, -8.6f, -0.6f, acc, light);
                });
            }
            case CAT_EARS -> {
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                    addBox(vc, pose, -4.5f, -10.8f, -1.4f, -2.0f, -8.0f, 0.8f, pri, light);
                    addBox(vc, pose, 2.0f, -10.8f, -1.4f, 4.5f, -8.0f, 0.8f, pri, light);
                    addBox(vc, pose, -4.0f, -10.2f, -1.6f, -2.5f, -8.4f, -1.2f, acc, light);
                    addBox(vc, pose, 2.5f, -10.2f, -1.6f, 4.0f, -8.4f, -1.2f, acc, light);
                });
            }
            case BAT_EARS -> {
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                    addBox(vc, pose, -5.6f, -13.2f, -0.4f, -2.6f, -8.0f, 1.2f, pri, light);
                    addBox(vc, pose, 2.6f, -13.2f, -0.4f, 5.6f, -8.0f, 1.2f, pri, light);
                    addBox(vc, pose, -4.8f, -12.2f, -0.6f, -3.2f, -8.6f, -0.2f, acc, light);
                    addBox(vc, pose, 3.2f, -12.2f, -0.6f, 4.8f, -8.6f, -0.2f, acc, light);
                });
            }
            case HAIR_ORNAMENT -> {
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                    // Sculpted side hairpin / leaf / floral bow ornament on right temple
                    addBox(vc, pose, 3.6f, -8.6f, -2.4f, 5.1f, -6.4f, 0.4f, pri, light);
                    addBox(vc, pose, 4.2f, -9.2f, -1.8f, 5.4f, -7.2f, -0.2f, acc, light);
                });
            }
            default -> {}
        }
    }

    private static void renderBackAccessory(PoseStack poseStack, SubmitNodeCollector collector,
                                            int light, AvatarRenderState state, CharacterModelProfile.Spec spec) {
        if (spec.backAcc() == CharacterModelProfile.BackAccessory.NONE) return;
        int pri = spec.backPrimaryRgb();
        int acc = spec.backAccentRgb();
        float walkSway = Mth.abs(Mth.sin(state.walkAnimationPos * 0.6662f)) * state.walkAnimationSpeed;
        float idleWave = Mth.sin(state.ageInTicks * 0.08f) * 2.2f;

        switch (spec.backAcc()) {
            case CAPE_LONG -> {
                poseStack.pushPose();
                poseStack.translate(0.0f, 0.5f * PX, 2.3f * PX);
                poseStack.rotate(Axis.XP.rotationDegrees(9.0f + walkSway * 28.0f + idleWave));
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                    addBox(vc, pose, -4.6f, 0.0f, 0.0f, 4.6f, 14.5f, 0.9f, pri, light);
                    addBox(vc, pose, -4.6f, 13.4f, -0.05f, 4.6f, 14.8f, 0.95f, acc, light); // Gold bottom hem
                    addBox(vc, pose, -4.8f, 0.0f, -0.1f, 4.8f, 1.6f, 1.0f, acc, light);     // Shoulder clasp
                });
                poseStack.popPose();
            }
            case SCARF_FLOW -> {
                poseStack.pushPose();
                poseStack.translate(0.0f, 0.4f * PX, 2.2f * PX);
                poseStack.rotate(Axis.XP.rotationDegrees(12.0f + walkSway * 32.0f + idleWave));
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                    // Flowing twin ribbons / Kazuha maple scarf
                    addBox(vc, pose, -3.4f, 0.0f, 0.0f, -1.0f, 12.2f, 0.8f, pri, light);
                    addBox(vc, pose, 1.0f, 0.0f, 0.0f, 3.4f, 11.4f, 0.8f, pri, light);
                    addBox(vc, pose, -3.4f, 10.6f, -0.05f, -1.0f, 12.4f, 0.85f, acc, light);
                    addBox(vc, pose, 1.0f, 9.8f, -0.05f, 3.4f, 11.6f, 0.85f, acc, light);
                });
                poseStack.popPose();
            }
            case LONG_HAIR -> {
                poseStack.pushPose();
                poseStack.translate(0.0f, 0.2f * PX, 2.4f * PX);
                poseStack.rotate(Axis.XP.rotationDegrees(7.0f + walkSway * 22.0f + idleWave * 0.7f));
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                    // Layered tapered flowing back hair / braid
                    addBox(vc, pose, -3.6f, 0.0f, 0.0f, 3.6f, 7.5f, 1.2f, pri, light);
                    addBox(vc, pose, -2.8f, 7.5f, 0.1f, 2.8f, 12.5f, 1.1f, pri, light);
                    addBox(vc, pose, -1.8f, 12.5f, 0.15f, 1.8f, 14.5f, 1.0f, acc, light);   // Gradient hair tips!
                    addBox(vc, pose, -1.6f, 1.0f, 0.9f, 1.6f, 2.6f, 1.6f, acc, light);      // Hair ribbon/tie!
                });
                poseStack.popPose();
            }
            case TAIL_SINGLE -> {
                poseStack.pushPose();
                poseStack.translate(0.0f, 10.2f * PX, 2.2f * PX);
                poseStack.rotate(Axis.XP.rotationDegrees(48.0f + walkSway * 16.0f));
                poseStack.rotate(Axis.YP.rotationDegrees(Mth.sin(state.ageInTicks * 0.14f) * 14.0f));
                collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                    addBox(vc, pose, -1.2f, 0.0f, 0.0f, 1.2f, 7.2f, 2.4f, pri, light);
                    addBox(vc, pose, -1.0f, 7.2f, 0.2f, 1.0f, 9.8f, 2.2f, acc, light);
                });
                poseStack.popPose();
            }
            case TAIL_TWIN -> {
                // Kirara's iconic twin Nekomata tails!
                for (int side : new int[]{-1, 1}) {
                    poseStack.pushPose();
                    poseStack.translate(side * 1.4f * PX, 10.2f * PX, 2.2f * PX);
                    poseStack.rotate(Axis.XP.rotationDegrees(52.0f + walkSway * 16.0f));
                    poseStack.rotate(Axis.ZP.rotationDegrees(side * 18.0f));
                    poseStack.rotate(Axis.YP.rotationDegrees(Mth.sin(state.ageInTicks * 0.16f + side) * 16.0f));
                    collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
                        addBox(vc, pose, -0.8f, 0.0f, 0.0f, 0.8f, 6.8f, 1.6f, pri, light);
                        addBox(vc, pose, -0.7f, 6.8f, 0.1f, 0.7f, 9.2f, 1.5f, acc, light);
                    });
                    poseStack.popPose();
                }
            }
            default -> {}
        }
    }

    private static void renderElementalVision(PoseStack poseStack, SubmitNodeCollector collector, int light, Element el) {
        int gemRgb = el.rgbColor() & 0xFFFFFF;
        collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
            // Gold bezel frame on lower back waist
            addBox(vc, pose, -1.35f, 8.5f, 2.0f, 1.35f, 11.2f, 2.65f, 0xE8C252, light);
            // Fullbright glowing elemental Vision gem!
            addBox(vc, pose, -0.85f, 9.0f, 2.45f, 0.85f, 10.7f, 2.95f, gemRgb, 0xF000F0);
        });
    }

    private static void renderRaidenChakraHalo(PoseStack poseStack, SubmitNodeCollector collector, AvatarRenderState state) {
        poseStack.pushPose();
        poseStack.translate(0.0f, 2.0f * PX, 5.2f * PX);
        poseStack.rotate(Axis.ZP.rotationDegrees(state.ageInTicks * 1.6f));
        collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(ACCESSORY_TEX), (pose, vc) -> {
            int segs = 12;
            float r = 6.2f;
            for (int i = 0; i < segs; i++) {
                float a = (float) (i * Math.PI * 2.0 / segs);
                float cx = Mth.cos(a) * r;
                float cy = Mth.sin(a) * r;
                addBox(vc, pose, cx - 0.55f, cy - 0.55f, -0.35f, cx + 0.55f, cy + 0.55f, 0.35f,
                        (i % 2 == 0) ? 0xC878FF : 0xE8C0FF, 0xF000F0);
            }
        });
        poseStack.popPose();
    }

    /** Emits a crisp 6-faced shaded 3D box in Minecraft model-pixel coordinates (16 px = 1 block). */
    private static void addBox(VertexConsumer vc, PoseStack.Pose pose,
                               float x0px, float y0px, float z0px,
                               float x1px, float y1px, float z1px,
                               int rgb, int light) {
        float x0 = x0px * PX, y0 = y0px * PX, z0 = z0px * PX;
        float x1 = x1px * PX, y1 = y1px * PX, z1 = z1px * PX;

        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;

        // Subtle per-face shading for crisp 3D depth even in flat ambient lighting!
        quad(vc, pose, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, 1.00f, light, 0f, -1f, 0f); // Top (-Y in model space)
        quad(vc, pose, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, b, 0.72f, light, 0f, 1f, 0f);  // Bottom (+Y)
        quad(vc, pose, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, r, g, b, 0.94f, light, 0f, 0f, -1f); // Front (-Z)
        quad(vc, pose, x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1, r, g, b, 0.88f, light, 0f, 0f, 1f);  // Back (+Z)
        quad(vc, pose, x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0, r, g, b, 0.82f, light, -1f, 0f, 0f); // Right (-X)
        quad(vc, pose, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, r, g, b, 0.82f, light, 1f, 0f, 0f);  // Left (+X)
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             int r, int g, int b, float shade, int light,
                             float nx, float ny, float nz) {
        int sr = Math.min(255, Math.max(0, (int) (r * shade)));
        int sg = Math.min(255, Math.max(0, (int) (g * shade)));
        int sb = Math.min(255, Math.max(0, (int) (b * shade)));
        vc.addVertex(pose, x0, y0, z0).setColor(sr, sg, sb, 255).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x1, y1, z1).setColor(sr, sg, sb, 255).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x2, y2, z2).setColor(sr, sg, sb, 255).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x3, y3, z3).setColor(sr, sg, sb, 255).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }

    private static int darken(int rgb, float f) {
        int r = Math.min(255, Math.max(0, (int) (((rgb >> 16) & 0xFF) * f)));
        int g = Math.min(255, Math.max(0, (int) (((rgb >> 8) & 0xFF) * f)));
        int b = Math.min(255, Math.max(0, (int) ((rgb & 0xFF) * f)));
        return (r << 16) | (g << 8) | b;
    }
}
