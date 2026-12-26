package com.genshincraft.mixin.client;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.client.FrozenRenderStateAccess;
import net.minecraft.client.renderer.entity.SlimeRenderer;
import net.minecraft.client.renderer.entity.state.SlimeRenderState;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Swaps Minecraft Slime inner-cube textures to vibrant dedicated 9-Element Slime textures
 * (Pyro, Hydro, Cryo, Electro, Anemo, Geo, Dendro, Photo, Abyss).
 */
@Mixin(SlimeRenderer.class)
public abstract class SlimeRendererMixin {
    @Unique
    private static final Map<String, Identifier> GENSHINCRAFT_SLIME_TEXTURES = new ConcurrentHashMap<>();

    @Unique
    private static Identifier genshincraft$textureFor(String elId) {
        return GENSHINCRAFT_SLIME_TEXTURES.computeIfAbsent(elId,
                id -> Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/entity/slime/slime_" + id + ".png"));
    }

    @Inject(method = "getTextureLocation(Lnet/minecraft/client/renderer/entity/state/SlimeRenderState;)Lnet/minecraft/resources/Identifier;",
            at = @At("HEAD"), cancellable = true)
    private void genshincraft$useElementalSlimeTexture(SlimeRenderState state, CallbackInfoReturnable<Identifier> cir) {
        if (state instanceof FrozenRenderStateAccess access) {
            String elId = access.genshincraft$getSlimeElementId();
            if (elId != null && !elId.isEmpty()) {
                cir.setReturnValue(genshincraft$textureFor(elId));
            }
        }
    }
}
