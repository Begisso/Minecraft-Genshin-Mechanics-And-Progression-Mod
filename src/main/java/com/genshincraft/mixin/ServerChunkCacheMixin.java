package com.genshincraft.mixin;

import com.genshincraft.world.AbyssalMoonManager;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Enables the 5x hostile mob spawn cap boost strictly during Overworld Abyssal Moon chunk spawning ticks.
 */
@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCacheMixin {
    @Shadow
    @Final
    private ServerLevel level;

    @Inject(method = "tickChunks(Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("HEAD"))
    private void genshincraft$beginAbyssalMoonSpawnTick(ProfilerFiller profiler, CallbackInfo ci) {
        AbyssalMoonManager.setSpawnCapBoostThreadLocal(AbyssalMoonManager.isAbyssalMoonActive(this.level));
    }

    @Inject(method = "tickChunks(Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("RETURN"))
    private void genshincraft$endAbyssalMoonSpawnTick(ProfilerFiller profiler, CallbackInfo ci) {
        AbyssalMoonManager.setSpawnCapBoostThreadLocal(false);
    }
}
