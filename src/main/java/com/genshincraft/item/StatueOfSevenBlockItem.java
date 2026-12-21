package com.genshincraft.item;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.GenshinWorldData;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.progression.TravelerOculiProgression;
import com.genshincraft.sound.GenshinSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.function.Consumer;

/**
 * BlockItem for {@link com.genshincraft.block.StatueOfSevenBlock}:
 * - Enforces dimension deployment rules (Overworld always allowed; Nether, End, and ANY modded
 *   dimension unlocked at MAX Statue Resonance Lv.10!).
 * - Registers the placed Statue permanently in {@link GenshinWorldData} across all dimensions.
 * - Clearly warns players that once placed, the Statue of the Seven is permanently UNBREAKABLE!
 */
public class StatueOfSevenBlockItem extends BlockItem {
    public StatueOfSevenBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult place(BlockPlaceContext ctx) {
        Level level = ctx.getLevel();
        if (!level.isClientSide() && ctx.getPlayer() instanceof ServerPlayer sp && level instanceof ServerLevel sw) {
            String dimId = sw.dimension().identifier().toString();
            PlayerGenshinData data = GenshinAttachments.getPlayerData(sp);
            int mastery = TravelerOculiProgression.computeTravelerMasteryPoints(data);

            if (!sp.isCreative() && !TravelerOculiProgression.canDeployStatueInDimension(mastery, dimId)) {
                sp.sendOverlayMessage(Component.literal("Deploying a Statue in " + GenshinWorldData.shortDimName(dimId)
                        + " requires MAX Statue Resonance Lv.10 (47+ Traveler Mastery — currently " + mastery + "/49)!")
                        .withStyle(s -> s.withColor(0xFF7766)));
                return InteractionResult.FAIL;
            }

            BlockPos pos = ctx.getClickedPos();
            InteractionResult result = super.place(ctx);
            if (result.consumesAction()) {
                MinecraftServer server = sw.getServer();
                if (server != null) {
                    GenshinWorldData worldData = GenshinAttachments.getWorldData(server);
                    GenshinWorldData.StatueRecord rec = worldData.addStatue("", dimId, pos,
                            sp.getUUID(), sp.getName().getString());
                    GenshinSounds.play(sw, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                            GenshinSounds.WORLD_STATUE_DEPLOY, SoundSource.BLOCKS, 1.0f, 1.0f);
                    sw.sendParticles(ParticleTypes.END_ROD,
                            pos.getX() + 0.5, pos.getY() + 1.4, pos.getZ() + 0.5,
                            36, 0.5, 1.2, 0.5, 0.06);
                    sp.sendSystemMessage(Component.literal("✦ Deployed unbreakable " + rec.name()
                            + " at (" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")! Right-click to heal or teleport.")
                            .withStyle(s -> s.withColor(0x66EEFF)));
                    ServerPlayNetworking.send(sp, new GenshinNetworking.SyncStatuesPayload(
                            worldData.toNbt(), "", false));
                }
            }
            return result;
        }
        return super.place(ctx);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.literal("Stored party healing (out of combat) & waypoint teleportation.")
                .withStyle(s -> s.withColor(0x77EEFF)));
        tooltip.accept(Component.literal("Scales with ALL obtained Traveler elements & constellations!")
                .withStyle(s -> s.withColor(0x99FFCC)));
        tooltip.accept(Component.literal("Lv.5+: Cross-dim TP from Nether/End · Lv.10: Deploy & TP ANY dimension!")
                .withStyle(s -> s.withColor(0xFFD966)));
        tooltip.accept(Component.literal("⚠ UNBREAKABLE once placed — choose location carefully!")
                .withStyle(s -> s.withColor(0xFF6666)));
    }
}
