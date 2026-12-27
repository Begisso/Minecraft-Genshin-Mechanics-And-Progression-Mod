package com.genshincraft.mixin.client;

import com.genshincraft.client.ClientGenshinState;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.client.renderer.SkyRenderer;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Turns the Overworld Moon vivid luminous Abyssal Violet-Purple and shifts the night sky
 * into an eerie cosmic Abyssal indigo hue during the weekly Abyssal Moon event!
 */
@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {

    @Redirect(
            method = "renderMoon",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/DynamicGpuData;writeTransform(Lorg/joml/Matrix4f;Lorg/joml/Vector4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"
            )
    )
    private GpuBufferSlice genshincraft$tintAbyssalMoonColor(DynamicGpuData uniforms, Matrix4f mat, Vector4f color) {
        if (ClientGenshinState.abyssalMoonActive) {
            return uniforms.writeTransform(mat, new Vector4f(0.72f, 0.22f, 1.0f, color.w));
        }
        return uniforms.writeTransform(mat, color);
    }

    @ModifyVariable(method = "renderSkyDisc", at = @At("HEAD"), argsOnly = true)
    private Vector3fc genshincraft$tintAbyssalNightSky(Vector3fc skyColor) {
        if (ClientGenshinState.abyssalMoonActive && skyColor != null) {
            return new Vector3f(
                    Math.min(1.0f, skyColor.x() + 0.08f),
                    skyColor.y() * 0.72f,
                    Math.min(1.0f, skyColor.z() + 0.16f)
            );
        }
        return skyColor;
    }
}
