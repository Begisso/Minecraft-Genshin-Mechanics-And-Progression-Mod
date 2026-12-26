package com.genshincraft.mixin;

import com.genshincraft.inventory.StackLimitRules;
import com.genshincraft.world.WorldGenPlantTracker;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1) Lifts ItemEntity.merge()'s hardcoded 64-item ground merge cap so dropped stacks merge freely.
 * 2) Tracks natural world-gen plant drops for Baizhu's Herbal Nourishment passive (once per plant, world-gen only!).
 */
@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin implements WorldGenPlantTracker.WorldGenPlantItemAccess {
    @Shadow
    private int pickupDelay;

    @Unique
    private String genshincraft$worldGenPlantKey = null;

    @Override
    public String genshincraft$getWorldGenPlantKey() {
        return this.genshincraft$worldGenPlantKey;
    }

    @Override
    public void genshincraft$setWorldGenPlantKey(String key) {
        this.genshincraft$worldGenPlantKey = key;
    }

    @ModifyConstant(
            method = "merge(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)V",
            constant = @Constant(intValue = 64)
    )
    private static int genshincraft$liftItemEntityMergeLimit(int original) {
        return StackLimitRules.UNLIMITED_MAX_STACK_SIZE;
    }

    @Inject(method = "playerTouch", at = @At("HEAD"))
    private void genshincraft$baizhuHealOnWorldGenPlantPickup(Player player, CallbackInfo ci) {
        if (this.genshincraft$worldGenPlantKey == null || this.pickupDelay > 0) return;
        ItemEntity self = (ItemEntity) (Object) this;
        if (self.level().isClientSide() || !(player instanceof ServerPlayer sp)) return;
        if (WorldGenPlantTracker.tryHealOnWorldGenPlantPickup(sp, this.genshincraft$worldGenPlantKey)) {
            this.genshincraft$worldGenPlantKey = null;
        }
    }
}
