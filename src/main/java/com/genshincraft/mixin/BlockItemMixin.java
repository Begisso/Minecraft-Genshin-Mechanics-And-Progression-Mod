package com.genshincraft.mixin;

import com.genshincraft.character.WorldSenseRules;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.GenshinWorldData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1) Blocks manual player block placement inside the Abyssal Domain pocket arena
 *    (only Genshin character kit constructs placed via server setBlock are allowed!).
 * 2) Records player-placed plants (for Baizhu's Herbal Nourishment) and player-placed chests
 *    (for Nicole's world-gen chest sense) so neither triggers on player-placed blocks!
 */
@Mixin(BlockItem.class)
public abstract class BlockItemMixin {
    @Inject(method = "placeBlock", at = @At("HEAD"), cancellable = true)
    private void genshincraft$blockPlayerPlacementInAbyssalDomain(BlockPlaceContext ctx, BlockState state,
                                                                  CallbackInfoReturnable<Boolean> cir) {
        if (ctx != null && ctx.getLevel() instanceof ServerLevel sw
                && com.genshincraft.world.AbyssalDomainManager.isPocketArenaDimension(sw)) {
            if (ctx.getPlayer() instanceof net.minecraft.server.level.ServerPlayer sp) {
                boolean stygian = com.genshincraft.world.StygianDomainManager.isStygianDomain(sw);
                sp.sendOverlayMessage(net.minecraft.network.chat.Component.literal(
                        "✦ Blocks cannot be placed in the " + (stygian ? "Stygian" : "Abyssal") + " Domain (Genshin character kits only)!")
                        .withStyle(s -> s.withColor(stygian ? 0xFF7755 : 0xC878FF)));
            }
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "placeBlock", at = @At("RETURN"))
    private void genshincraft$markPlayerPlacedBlocks(BlockPlaceContext ctx, BlockState state, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() || ctx == null || state == null) return;
        if (ctx.getLevel() instanceof ServerLevel sw) {
            if (WorldSenseRules.isBaizhuCollectiblePlant(state)) {
                GenshinWorldData worldData = GenshinAttachments.getWorldData(sw.getServer());
                worldData.markPlayerPlacedPlant(sw.dimension().identifier().toString(), ctx.getClickedPos());
            } else if (WorldSenseRules.isHighlightableChestBlock(state)) {
                GenshinWorldData worldData = GenshinAttachments.getWorldData(sw.getServer());
                worldData.markPlayerPlacedChest(sw.dimension().identifier().toString(), ctx.getClickedPos());
            }
        }
    }
}
