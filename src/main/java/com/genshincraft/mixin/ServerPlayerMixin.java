package com.genshincraft.mixin;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.economy.MinecraftProgressionMaterials;
import com.genshincraft.food.FurnaceCookingAccess;
import com.genshincraft.food.RecipeDeduplicator;
import com.genshincraft.party.PartyManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.trading.MerchantOffers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.OptionalInt;

/**
 * 1) Ensures already-learned Genshin Cooking Recipe Scrolls are replaced when opening chests or Cook Villager trades.
 * 2) Grants matched Genshin Character EXP to the player's active 4-slot party whenever the player gains vanilla
 *    Minecraft XP from any source (orbs, mobs, ores, smelting, breeding, fishing, trading, /xp), WITHOUT altering
 *    or consuming the player's vanilla Minecraft XP bar! (Lv.70 vanilla MC XP == Lv.90 Genshin Character EXP).
 */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {

    @Unique
    private boolean genshincraft$insideGiveXpPoints = false;

    @Unique
    private int genshincraft$prevMcLevelForDirectLevels = 0;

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

    @Inject(method = "giveExperiencePoints", at = @At("HEAD"))
    private void genshincraft$enterGiveXpPoints(int points, CallbackInfo ci) {
        this.genshincraft$insideGiveXpPoints = true;
    }

    @Inject(method = "giveExperiencePoints", at = @At("RETURN"))
    private void genshincraft$grantPartyExpFromMcXpPoints(int points, CallbackInfo ci) {
        this.genshincraft$insideGiveXpPoints = false;
        if (points > 0) {
            genshincraft$awardPartyCharExpFromMcXp((ServerPlayer) (Object) this, points);
        }
    }

    @Inject(method = "giveExperienceLevels", at = @At("HEAD"))
    private void genshincraft$captureLevelBeforeDirectLevels(int levels, CallbackInfo ci) {
        if (!this.genshincraft$insideGiveXpPoints && levels > 0) {
            this.genshincraft$prevMcLevelForDirectLevels = ((ServerPlayer) (Object) this).experienceLevel;
        }
    }

    @Inject(method = "giveExperienceLevels", at = @At("RETURN"))
    private void genshincraft$grantPartyExpFromDirectLevels(int levels, CallbackInfo ci) {
        if (this.genshincraft$insideGiveXpPoints || levels <= 0) return;
        ServerPlayer self = (ServerPlayer) (Object) this;
        int beforeXp = MinecraftProgressionMaterials.mcTotalXpForLevel(this.genshincraft$prevMcLevelForDirectLevels);
        int afterXp = MinecraftProgressionMaterials.mcTotalXpForLevel(self.experienceLevel);
        int deltaMcXp = Math.max(0, afterXp - beforeXp);
        if (deltaMcXp > 0) {
            genshincraft$awardPartyCharExpFromMcXp(self, deltaMcXp);
        }
    }

    @Inject(method = "stopSleepInBed", at = @At("HEAD"))
    private void genshincraft$reviveHalfHpAfterSleep(boolean resetSleepTimer, boolean updateSleepingPlayers, CallbackInfo ci) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        // Only trigger when the player actually slept through the night (not cancelling immediately)!
        if (!self.isSleepingLongEnough()) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(self);
        int revived = data.reviveCharactersHalfHpFromSleep();
        PartyManager.applyActiveCharacterStatsToPlayer(self, data, data.getActiveCharacter());
        PartyManager.enforceHotbarSlots(self);
        PartyManager.syncToClient(self);
        if (revived > 0) {
            self.sendOverlayMessage(Component.literal("✦ Rested in Bed — revived " + revived
                    + " fallen character" + (revived > 1 ? "s" : "") + " at 50% HP!")
                    .withStyle(s -> s.withColor(0x88FFAA)));
        } else {
            self.sendOverlayMessage(Component.literal("✦ Rested in Bed — party restored to at least 50% HP!")
                    .withStyle(s -> s.withColor(0x99EEFF)));
        }
    }

    @Unique
    private static void genshincraft$awardPartyCharExpFromMcXp(ServerPlayer player, int mcXpPoints) {
        int charExp = MinecraftProgressionMaterials.charExpFromMinecraftXp(mcXpPoints);
        if (charExp <= 0) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        boolean anyGained = false;
        boolean activeLeveled = false;
        StringBuilder levelUps = new StringBuilder();
        CharacterInstance active = data.getActiveCharacter();

        for (int i = 0; i < 4; i++) {
            CharacterInstance ci = data.getPartyCharacter(i);
            if (ci == null || ci.ko) continue;
            if (ci.level >= ci.maxLevelForAscension()) continue;
            int beforeXp = ci.xp;
            int gainedLevels = ci.addCharacterExp(charExp);
            if (gainedLevels > 0 || ci.xp != beforeXp) {
                anyGained = true;
            }
            if (gainedLevels > 0) {
                if (ci == active) activeLeveled = true;
                if (!levelUps.isEmpty()) levelUps.append(", ");
                levelUps.append(ci.def().displayName()).append(" Lv.").append(ci.level);
            }
        }

        if (!anyGained) return;
        if (activeLeveled && active != null) {
            PartyManager.applyActiveCharacterStatsToPlayer(player, data, active);
        }
        if (!levelUps.isEmpty()) {
            PartyManager.enforceHotbarSlots(player);
            player.sendOverlayMessage(Component.literal("★ Level Up! " + levelUps)
                    .withStyle(s -> s.withColor(0x88FF99)));
        }
        PartyManager.syncToClient(player);
    }
}
