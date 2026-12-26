package com.genshincraft.mixin.client;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.FrozenRenderStateAccess;
import com.genshincraft.client.render.Genshin3DCharacterLayer;
import com.genshincraft.entity.ElementalSlimeAccess;
import com.genshincraft.network.GenshinNetworking;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.cubemob.MagmaCube;
import net.minecraft.world.entity.monster.cubemob.Slime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1) Suppresses vanilla blocky Steve/Alex base geometry when rendering a real 3D Genshin FBX character model.
 * 2) Turns Luminescent (Photo+Cryo) mobs light-blue semi-transparent (entityTranslucent + 0x78A8ECFF)!
 * 3) Renders Abyss+Hydro Replica enemy clones using the cloned mob's exact model tinted glowing translucent cosmic purple!
 * 4) Applies distinctive status tints: Frozen (ice blue), Ultraviolet (glowing UV violet), Disrupt (icy-violet),
 *    Wither (dark decay violet), Root (green-brown earthy tan), and all 9 Elemental Slime colors!
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity, S extends LivingEntityRenderState, M extends EntityModel<? super S>> {
    @Unique
    private static final Identifier REPLICA_GLOW_WHITE_TEX =
            Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/vfx/shield_solid.png");

    @Shadow
    protected M model;

    @Shadow
    public abstract Identifier getTextureLocation(S state);

    @Inject(method = "getRenderType", at = @At("HEAD"), cancellable = true)
    private void genshincraft$hideVanillaBodyFor3DModel(S state, boolean isBodyVisible, boolean translucent, boolean appearsGlowing,
                                                       CallbackInfoReturnable<RenderType> cir) {
        if (state instanceof AvatarRenderState avatarState && Genshin3DCharacterLayer.hasActive3DModelFor(avatarState)) {
            cir.setReturnValue(null);
            return;
        }
        if (isBodyVisible && state instanceof FrozenRenderStateAccess access
                && (access.genshincraft$isReplicaPurple()
                || (access.genshincraft$getStatusFlags() & GenshinNetworking.AURA_FLAG_LUMINESCENT) != 0)) {
            // Translucent cosmic-purple Replica clones & Photo+Cryo Luminescent mobs!
            Identifier tex = this.getTextureLocation(state);
            if (tex != null) {
                cir.setReturnValue(RenderTypes.entityTranslucent(tex));
            }
        }
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
            at = @At("TAIL"))
    private void genshincraft$markFrozenRenderState(T entity, S state, float partialTick, CallbackInfo ci) {
        boolean frozen = ClientGenshinState.isEntityFrozen(entity.getId());
        boolean rooted = ClientGenshinState.isEntityRooted(entity.getId());
        int statusFlags = ClientGenshinState.getEntityStatusFlags(entity.getId());
        int slimeRgb = 0;
        String slimeElId = "";
        if (entity instanceof Slime && !(entity instanceof MagmaCube) && entity instanceof ElementalSlimeAccess acc) {
            var el = acc.genshincraft$getSlimeElement();
            if (el != null && el != com.genshincraft.element.Element.PHYSICAL) {
                slimeElId = el.id();
            }
        }
        if (state instanceof FrozenRenderStateAccess access) {
            access.genshincraft$setFrozen(frozen);
            access.genshincraft$setRooted(rooted);
            access.genshincraft$setStatusFlags(statusFlags);
            access.genshincraft$setSlimeTintRgb(slimeRgb);
            access.genshincraft$setSlimeElementId(slimeElId);
            access.genshincraft$setReplicaPurple(false);
        }
        if (frozen) {
            state.walkAnimationSpeed = 0.0f;
        }
    }

    @Inject(method = "getModelTint", at = @At("HEAD"), cancellable = true)
    private void genshincraft$applyFrozenIceTint(S state, CallbackInfoReturnable<Integer> cir) {
        if (state instanceof FrozenRenderStateAccess access) {
            if (access.genshincraft$isReplicaPurple()) {
                cir.setReturnValue(0xD8D48AFF); // Abyss + Hydro Replica: glowing translucent cosmic purple!
                return;
            }
            int flags = access.genshincraft$getStatusFlags();
            if ((flags & GenshinNetworking.AURA_FLAG_LUMINESCENT) != 0) {
                cir.setReturnValue(0x78A8ECFF); // Photo + Cryo Luminescence: light-blue transparent!
            } else if (access.genshincraft$isFrozen()) {
                cir.setReturnValue(0xFF66D8FF); // Frozen: frosty ice blue
            } else if ((flags & GenshinNetworking.AURA_FLAG_ULTRAVIOLET) != 0) {
                cir.setReturnValue(0xFFCC66FF); // Photo + Electro Ultraviolet: glowing UV violet!
            } else if ((flags & GenshinNetworking.AURA_FLAG_DISRUPTED) != 0) {
                cir.setReturnValue(0xFF8CD6FF); // Abyss + Cryo Disrupt: icy-violet berserk glow!
            } else if ((flags & GenshinNetworking.AURA_FLAG_WITHERING) != 0) {
                cir.setReturnValue(0xFF72528E); // Abyss + Dendro Wither: dark purple-grey decay!
            } else if (access.genshincraft$isRooted()) {
                cir.setReturnValue(0xFF889C56); // Geo + Dendro Root: earthy green-brown tan!
            } else if (access.genshincraft$getSlimeTintRgb() != 0) {
                cir.setReturnValue(0xFF000000 | access.genshincraft$getSlimeTintRgb());
            }
        }
    }

    /**
     * Adds a luminous translucent cosmic-purple hologram wash over the exact cloned mob model
     * so even dark-textured mobs (Enderman, Wither, Spider, Warden) glow clearly purple while keeping
     * 100% of their exact mob geometry & details!
     */
    @Inject(
            method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/UvMapping;I)V",
                    shift = At.Shift.AFTER
            )
    )
    private void genshincraft$addReplicaPurpleHologramWash(S state, PoseStack poseStack, SubmitNodeCollector collector,
                                                           CameraRenderState camera, CallbackInfo ci) {
        if (state instanceof FrozenRenderStateAccess access && access.genshincraft$isReplicaPurple() && this.model != null) {
            collector.submitModel(this.model, state, poseStack,
                    RenderTypes.entityTranslucentEmissive(REPLICA_GLOW_WHITE_TEX),
                    0x00F000F0, OverlayTexture.NO_OVERLAY, 0x5CB054FF, null, 0);
        }
    }
}
