package com.genshincraft.mixin;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.economy.MinecraftProgressionMaterials;
import com.genshincraft.food.FurnaceCookingAccess;
import com.genshincraft.food.RecipeDeduplicator;
import com.genshincraft.inventory.ExpandedMenuAccess;
import com.genshincraft.party.PartyManager;
import com.genshincraft.progression.StatueKeepInventoryAccess;
import com.mojang.datafixers.util.Either;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.gamerules.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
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
 * 3) Restores full inventory & XP on respawn when protected by a Statue of the Seven teleport zone!
 */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin implements StatueKeepInventoryAccess {

    @Shadow
    private void transferInventoryXpAndScore(Player oldPlayer) {}

    @Unique
    private boolean genshincraft$insideGiveXpPoints = false;

    @Unique
    private int genshincraft$prevMcLevelForDirectLevels = 0;

    @Unique
    private boolean genshincraft$keptInventoryByStatue = false;

    @Unique
    private String genshincraft$protectingStatueName = "";

    @Override
    public boolean genshincraft$wasKeptInventoryByStatue() {
        return this.genshincraft$keptInventoryByStatue;
    }

    @Override
    public String genshincraft$getProtectingStatueName() {
        return this.genshincraft$protectingStatueName;
    }

    @Override
    public void genshincraft$markKeptInventoryByStatue(String statueName) {
        this.genshincraft$keptInventoryByStatue = true;
        this.genshincraft$protectingStatueName = statueName == null ? "Statue of the Seven" : statueName;
    }

    @Inject(
            method = "startSleepInBed",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerPlayer;setRespawnPosition(Lnet/minecraft/server/level/ServerPlayer$RespawnConfig;Z)V",
                    shift = At.Shift.AFTER
            ),
            cancellable = true
    )
    private void genshincraft$blockSleepUnderAbyssalMoonAfterRespawnSet(
            net.minecraft.world.level.block.AbstractBedBlock bedBlock,
            net.minecraft.world.level.block.state.BlockState bedState,
            net.minecraft.world.attribute.BedRule bedRule,
            BlockPos pos,
            CallbackInfoReturnable<Either<Player.BedSleepingProblem, Unit>> cir) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        if (com.genshincraft.world.AbyssalMoonManager.isAbyssalMoonActive(self.level())) {
            cir.setReturnValue(Either.left(new Player.BedSleepingProblem(
                    Component.literal("☾ Sleep is impossible under the Abyssal Moon! (Respawn point set)")
                            .withStyle(s -> s.withColor(0xCC78FF)))));
        }
    }

    @Inject(method = "restoreFrom", at = @At("RETURN"))
    private void genshincraft$restoreStatueProtectedInventory(ServerPlayer oldPlayer, boolean alive, CallbackInfo ci) {
        if (alive) return;
        ServerPlayer self = (ServerPlayer) (Object) this;
        if (oldPlayer instanceof StatueKeepInventoryAccess acc && acc.genshincraft$wasKeptInventoryByStatue()) {
            if (!self.level().getGameRules().get(GameRules.KEEP_INVENTORY) && !oldPlayer.isSpectator()) {
                this.transferInventoryXpAndScore(oldPlayer);
            }
            self.sendSystemMessage(Component.literal("✦ Statue of the Seven (" + acc.genshincraft$getProtectingStatueName()
                    + ") blessed your fall — Inventory & XP kept!").withStyle(s -> s.withColor(0x66EEFF)));
        }
    }

    @Inject(method = "initMenu", at = @At("HEAD"))
    private void genshincraft$attachExpandedSlotsOnServerInitMenu(AbstractContainerMenu menu, CallbackInfo ci) {
        if (menu instanceof ExpandedMenuAccess acc) {
            acc.genshincraft$attachExpandedSlots(((ServerPlayer) (Object) this).getInventory());
        }
    }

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
