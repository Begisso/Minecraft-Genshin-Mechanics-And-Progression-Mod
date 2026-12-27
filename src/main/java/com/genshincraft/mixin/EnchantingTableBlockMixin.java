package com.genshincraft.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.EnchantingTableBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.stream.Stream;

/**
 * Expands {@code EnchantingTableBlock.BOOKSHELF_OFFSETS} vertically from 2 layers (y = 0..1)
 * to 3 layers (y = 0..2), so players can reach 30 bookshelves either with a classic 2-high 5x5 ring
 * (1-wide doorway = 30 shelves) OR with wider doorways using a 3rd shelf row — with rune particles from all 30!
 */
@Mixin(EnchantingTableBlock.class)
public abstract class EnchantingTableBlockMixin {

    @Redirect(
            method = "<clinit>",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/core/BlockPos;betweenClosedStream(IIIIII)Ljava/util/stream/Stream;"
            )
    )
    private static Stream<BlockPos> genshincraft$expandBookshelfLayersFor30Cap(
            int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        return BlockPos.betweenClosedStream(minX, minY, minZ, maxX, Math.max(maxY, 2), maxZ);
    }
}
