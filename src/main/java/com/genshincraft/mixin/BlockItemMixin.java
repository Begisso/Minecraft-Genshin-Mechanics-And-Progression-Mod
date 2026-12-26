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

/** Records player-placed plants so Baizhu's Herbal Nourishment passive strictly triggers ONLY on world-gen plants. */
@Mixin(BlockItem.class)
public abstract class BlockItemMixin {
    @Inject(method = "placeBlock", at = @At("RETURN"))
    private void genshincraft$markPlayerPlacedPlant(BlockPlaceContext ctx, BlockState state, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() || ctx == null || state == null) return;
        if (ctx.getLevel() instanceof ServerLevel sw && WorldSenseRules.isBaizhuCollectiblePlant(state)) {
            GenshinWorldData worldData = GenshinAttachments.getWorldData(sw.getServer());
            worldData.markPlayerPlacedPlant(sw.dimension().identifier().toString(), ctx.getClickedPos());
        }
    }
}
