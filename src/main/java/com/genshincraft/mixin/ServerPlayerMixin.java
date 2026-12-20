package com.genshincraft.mixin;

import com.genshincraft.food.FurnaceCookingAccess;
import com.genshincraft.food.RecipeDeduplicator;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.trading.MerchantOffers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.OptionalInt;

/**
 * Ensures already-learned Genshin Cooking Recipe Scrolls are automatically replaced with unlearned recipes
 * (or removed once all 120 recipes are mastered!) whenever a player opens:
 * 1) Any existing chest / barrel / container (via openMenu)
 * 2) Any Cook (Butcher) Villager trade screen (via sendMerchantOffers)
 */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {

    @Inject(method = "openMenu", at = @At("RETURN"))
    private void genshincraft$refreshOpenedContainerRecipes(MenuProvider provider, CallbackInfoReturnable<OptionalInt> cir) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        if (provider instanceof FurnaceCookingAccess access) {
            access.genshincraft$setLastCookerUuid(self.getUUID());
        }
        if (cir.getReturnValue().isPresent() && self.containerMenu != null && self.containerMenu != self.inventoryMenu) {
            RecipeDeduplicator.refreshContainerForPlayer(self, self.containerMenu);
        }
    }

    @ModifyVariable(method = "sendMerchantOffers", at = @At("HEAD"), argsOnly = true)
    private MerchantOffers genshincraft$refreshTraderRecipes(MerchantOffers offers) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        return RecipeDeduplicator.refreshMerchantOffersForPlayer(self, offers);
    }
}
