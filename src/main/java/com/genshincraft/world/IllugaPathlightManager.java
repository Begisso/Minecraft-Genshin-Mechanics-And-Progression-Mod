package com.genshincraft.world;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.party.PartyManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Illuga's QoL Hold-E ability — Pathlight:
 * - Hold [R]/E with Illuga to turn the player into a dynamic max-power Light Level 15 emitter
 *   (using invisible, collision-free, waterloggable vanilla {@link Blocks#LIGHT} following the player!).
 * - Consumes exactly 1.0 Illuga Burst Energy per second (0.05 energy/tick), continuing even if you swap
 *   to another party member while Illuga remains in the 4-slot party!
 * - Hold [R]/E again with Illuga to turn Pathlight off, or auto-disables when Illuga's Energy reaches 0.
 * - Cleanly restores replaced air/water blocks on movement, toggle-off, disconnect, or server stop!
 */
public final class IllugaPathlightManager {
    /** Exact energy consumption per second (1.0 energy/sec = 0.05 energy/tick at 20 TPS). */
    public static final float ENERGY_PER_SECOND = 1.0f;
    public static final float ENERGY_PER_TICK = ENERGY_PER_SECOND / 20.0f;
    public static final int PATHLIGHT_LEVEL = LightBlock.MAX_LEVEL; // 15 (max power!)

    private record PlacedLight(ResourceKey<Level> dimension, BlockPos pos, boolean wasWater) {}

    private static final Map<UUID, PlacedLight> ACTIVE_LIGHTS = new ConcurrentHashMap<>();

    private IllugaPathlightManager() {}

    /** Toggles Illuga's Pathlight ON/OFF via Hold-E (no cooldown block on toggle!). */
    public static void togglePathlight(ServerPlayer player, PlayerGenshinData data) {
        if (player == null || data == null) return;
        ServerLevel sw = player.level();
        if (data.illugaPathlightActive) {
            data.illugaPathlightActive = false;
            clearLight(sw.getServer(), player.getUUID());
            sw.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                    SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.55f, 1.45f);
            player.sendOverlayMessage(Component.literal("✦ Pathlight turned OFF.")
                    .withStyle(s -> s.withColor(0xCCCCCC)));
            PartyManager.syncToClient(player);
            return;
        }

        CharacterInstance illuga = data.roster.get("illuga");
        if (illuga == null || illuga.ko || !data.isInParty("illuga")) {
            player.sendOverlayMessage(Component.literal("Pathlight requires Illuga alive in your party!")
                    .withStyle(s -> s.withColor(0xFFAA66)));
            return;
        }
        if (illuga.currentEnergy < 1.0f) {
            player.sendOverlayMessage(Component.literal("Pathlight requires at least 1 Illuga Energy!")
                    .withStyle(s -> s.withColor(0xFFAA66)));
            return;
        }

        data.illugaPathlightActive = true;
        updatePlayerLightBlock(player);
        sw.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.85f, 1.35f);
        sw.sendParticles(new DustParticleOptions(0xFFE68A, 1.45f),
                player.getX(), player.getY() + 1.4, player.getZ(), 14, 0.45, 0.45, 0.45, 0.03);
        player.sendOverlayMessage(Component.literal("☀ Pathlight ACTIVE — Max Light Lv.15 (-1 Illuga Energy/s · Hold E to turn off)")
                .withStyle(s -> s.withColor(0xFFE68A)));
        PartyManager.syncToClient(player);
    }

    /** Ticks dynamic Light Lv.15 placement and 1.0 Illuga Energy/sec drain every server tick. */
    public static void tickPlayer(ServerPlayer player, PlayerGenshinData data, long gameTime) {
        if (player == null || data == null) return;
        UUID uuid = player.getUUID();
        if (!data.illugaPathlightActive) {
            if (ACTIVE_LIGHTS.containsKey(uuid)) {
                clearLight(player.level().getServer(), uuid);
            }
            return;
        }

        CharacterInstance illuga = data.roster.get("illuga");
        if (!player.isAlive() || illuga == null || illuga.ko || !data.isInParty("illuga")) {
            data.illugaPathlightActive = false;
            clearLight(player.level().getServer(), uuid);
            PartyManager.syncToClient(player);
            return;
        }

        // Consume exactly 1 Illuga Energy per second (0.05/tick)
        illuga.currentEnergy = Math.max(0.0f, illuga.currentEnergy - ENERGY_PER_TICK);
        if (illuga.currentEnergy <= 0.001f) {
            illuga.currentEnergy = 0.0f;
            data.illugaPathlightActive = false;
            clearLight(player.level().getServer(), uuid);
            player.level().playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                    SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.50f, 1.30f);
            player.sendOverlayMessage(Component.literal("✦ Pathlight faded (Illuga Energy depleted).")
                    .withStyle(s -> s.withColor(0xDDAA66)));
            PartyManager.syncToClient(player);
            return;
        }

        updatePlayerLightBlock(player);

        if (gameTime % 10 == 0) {
            player.level().sendParticles(ParticleTypes.END_ROD,
                    player.getX(), player.getY() + 1.65, player.getZ(), 1, 0.22, 0.18, 0.22, 0.01);
        }
    }

    private static void updatePlayerLightBlock(ServerPlayer player) {
        ServerLevel sw = player.level();
        UUID uuid = player.getUUID();
        BlockPos desired = pickLightPos(sw, player);
        PlacedLight prev = ACTIVE_LIGHTS.get(uuid);

        if (prev != null && prev.dimension().equals(sw.dimension()) && prev.pos().equals(desired)) {
            if (sw.getBlockState(desired).is(Blocks.LIGHT)) {
                return; // Already lit at exact position!
            }
        }

        // Remove previous light block before placing the new one
        if (prev != null) {
            removePlacedLight(sw.getServer(), prev);
            ACTIVE_LIGHTS.remove(uuid);
        }

        if (desired == null) return;
        BlockState existing = sw.getBlockState(desired);
        boolean isWater = existing.is(Blocks.WATER) && existing.getFluidState().isSource();
        if (!existing.isAir() && !isWater) return;

        BlockState lightState = Blocks.LIGHT.defaultBlockState()
                .setValue(LightBlock.LEVEL, PATHLIGHT_LEVEL)
                .setValue(LightBlock.WATERLOGGED, isWater);
        // Flag 2 = send to client (no unnecessary block-neighbor updates!)
        sw.setBlock(desired, lightState, 2);
        ACTIVE_LIGHTS.put(uuid, new PlacedLight(sw.dimension(), desired.immutable(), isWater));
    }

    private static BlockPos pickLightPos(ServerLevel sw, ServerPlayer player) {
        BlockPos eye = BlockPos.containing(player.getX(), player.getEyeY(), player.getZ());
        if (canHostLight(sw, eye)) return eye;
        BlockPos feet = player.blockPosition();
        if (canHostLight(sw, feet)) return feet;
        BlockPos above = eye.above();
        if (canHostLight(sw, above)) return above;
        return null;
    }

    private static boolean canHostLight(ServerLevel sw, BlockPos pos) {
        if (!sw.isInWorldBounds(pos)) return false;
        BlockState st = sw.getBlockState(pos);
        return st.isAir() || st.is(Blocks.LIGHT) || (st.is(Blocks.WATER) && st.getFluidState().isSource());
    }

    private static void removePlacedLight(MinecraftServer server, PlacedLight prev) {
        if (server == null || prev == null) return;
        ServerLevel lvl = server.getLevel(prev.dimension());
        if (lvl == null || !lvl.isLoaded(prev.pos())) return;
        if (lvl.getBlockState(prev.pos()).is(Blocks.LIGHT)) {
            lvl.setBlock(prev.pos(), prev.wasWater() ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
    }

    public static void clearLight(MinecraftServer server, UUID playerUuid) {
        PlacedLight prev = ACTIVE_LIGHTS.remove(playerUuid);
        if (prev != null) {
            removePlacedLight(server, prev);
        }
    }

    public static void clearAll(MinecraftServer server) {
        for (PlacedLight prev : ACTIVE_LIGHTS.values()) {
            removePlacedLight(server, prev);
        }
        ACTIVE_LIGHTS.clear();
    }
}
