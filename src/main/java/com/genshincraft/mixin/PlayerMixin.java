package com.genshincraft.mixin;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.GenshinWorldData;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.inventory.ExpandedInventoryAccess;
import com.genshincraft.progression.StatueKeepInventoryAccess;
import com.genshincraft.progression.TravelerOculiProgression;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Enables automatic KeepInventory (items & XP preserved on death) whenever a player dies
 * inside the allowed teleport zone of ANY deployed Statue of the Seven!
 */
@Mixin(Player.class)
public abstract class PlayerMixin {

    @Unique
    private GenshinWorldData.StatueRecord genshincraft$findProtectingStatue(ServerPlayer sp, ServerLevel level) {
        var server = level.getServer();
        if (server == null) return null;
        PlayerGenshinData pData = GenshinAttachments.getPlayerData(sp);
        GenshinWorldData worldData = GenshinAttachments.getWorldData(server);
        int mastery = TravelerOculiProgression.computeTravelerMasteryPoints(pData);
        String dimId = level.dimension().identifier().toString();
        return TravelerOculiProgression.findProtectingStatue(mastery, worldData, dimId, sp.getX(), sp.getY(), sp.getZ());
    }

    @Inject(method = "dropEquipment", at = @At("HEAD"), cancellable = true)
    private void genshincraft$statueKeepInventoryOnDeath(ServerLevel level, CallbackInfo ci) {
        if (!((Object) this instanceof ServerPlayer sp)) return;
        if (level.getGameRules().get(GameRules.KEEP_INVENTORY)) return;
        GenshinWorldData.StatueRecord statue = genshincraft$findProtectingStatue(sp, level);
        if (statue != null) {
            if (sp instanceof StatueKeepInventoryAccess acc) {
                acc.genshincraft$markKeptInventoryByStatue(statue.name());
            }
            ci.cancel();
        }
    }

    @Inject(method = "getBaseExperienceReward", at = @At("HEAD"), cancellable = true)
    private void genshincraft$statuePreventXpDropOnDeath(ServerLevel level, CallbackInfoReturnable<Integer> cir) {
        if (!((Object) this instanceof ServerPlayer sp)) return;
        if (level.getGameRules().get(GameRules.KEEP_INVENTORY)) return;
        if ((sp instanceof StatueKeepInventoryAccess acc && acc.genshincraft$wasKeptInventoryByStatue())
                || genshincraft$findProtectingStatue(sp, level) != null) {
            cir.setReturnValue(0);
        }
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void genshincraft$savePagedInventoryExtraPages(ValueOutput output, CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (self.getInventory() instanceof ExpandedInventoryAccess exp) {
            exp.genshincraft$saveExtraPages(output);
        }
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void genshincraft$loadPagedInventoryExtraPages(ValueInput input, CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (self.getInventory() instanceof ExpandedInventoryAccess exp) {
            exp.genshincraft$loadExtraPages(input);
        }
    }

    @Inject(method = "awardStat(Lnet/minecraft/stats/Stat;I)V", at = @At("TAIL"))
    private void genshincraft$onFishCaughtAbyssalAngler(net.minecraft.stats.Stat<?> stat, int increment, CallbackInfo ci) {
        if (increment > 0 && (Object) this instanceof ServerPlayer sp
                && net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.FISH_CAUGHT).equals(stat)) {
            com.genshincraft.enchantment.GenshinCustomEnchantments.onPlayerCaughtFish(sp);
        }
    }
}
