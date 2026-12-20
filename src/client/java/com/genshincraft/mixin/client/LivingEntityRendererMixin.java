package com.genshincraft.mixin.client;

import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.FrozenRenderStateAccess;
import com.genshincraft.client.render.Genshin3DCharacterLayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1) Suppresses vanilla blocky Steve/Alex base geometry when rendering a real 3D Genshin FBX character model
 *    (so {@link Genshin3DCharacterLayer} draws cleanly with zero overlapping vanilla cubes!).
 * 2) Turns Frozen mobs unmistakably frosty ice-blue (model tint 0xFF66D8FF) and freezes their walk limb animation!
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity, S extends LivingEntityRenderState> {

    @Inject(method = "getRenderType", at = @At("HEAD"), cancellable = true)
    private void genshincraft$hideVanillaBodyFor3DModel(S state, boolean isBodyVisible, boolean translucent, boolean appearsGlowing,
                                                       CallbackInfoReturnable<RenderType> cir) {
        if (state instanceof AvatarRenderState avatarState && Genshin3DCharacterLayer.hasActive3DModelFor(avatarState)) {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
            at = @At("TAIL"))
    private void genshincraft$markFrozenRenderState(T entity, S state, float partialTick, CallbackInfo ci) {
        boolean frozen = ClientGenshinState.isEntityFrozen(entity.getId());
        if (state instanceof FrozenRenderStateAccess access) {
            access.genshincraft$setFrozen(frozen);
        }
        if (frozen) {
            state.walkAnimationSpeed = 0.0f;
        }
    }

    @Inject(method = "getModelTint", at = @At("HEAD"), cancellable = true)
    private void genshincraft$applyFrozenIceTint(S state, CallbackInfoReturnable<Integer> cir) {
        if (state instanceof FrozenRenderStateAccess access && access.genshincraft$isFrozen()) {
            cir.setReturnValue(0xFF66D8FF);
        }
    }
}
