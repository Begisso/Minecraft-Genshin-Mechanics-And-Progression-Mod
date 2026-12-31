package com.genshincraft.network;

import com.genshincraft.artifact.ArtifactGenerator;
import com.genshincraft.artifact.ArtifactInstance;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.artifact.ArtifactSlot;
import com.genshincraft.character.AbilityExecutor;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.character.StatType;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.economy.GoldMoraEconomy;
import com.genshincraft.economy.MinecraftProgressionMaterials;
import com.genshincraft.element.Element;
import com.genshincraft.gacha.BannerDef;
import com.genshincraft.gacha.BannerRegistry;
import com.genshincraft.gacha.GachaEngine;
import com.genshincraft.item.ModItems;
import com.genshincraft.party.PartyManager;
import com.genshincraft.sound.GenshinSounds;
import com.genshincraft.weapon.WeaponInstance;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Processes all Client -> Server Genshin gameplay packets using vanilla-friendly progression:
 * - Nether Quartz = 1 Hero's Wit (Purple Book = 20,000 Character EXP!)
 * - Gold = Mora (1 Gold Nugget = 10,000 Mora)
 * - Redstone / Amethyst = Artifact EXP; Glowstone / Amethyst = Weapon EXP
 */
public final class GenshinServerHandler {
    private static final Random RNG = new Random();

    private GenshinServerHandler() {}

    public static void registerReceivers() {
        ServerPlayNetworking.registerGlobalReceiver(GenshinNetworking.CastAbilityPayload.TYPE, (payload, ctx) -> {
            ServerPlayer player = ctx.player();
            ctx.server().execute(() -> {
                switch (payload.action()) {
                    case GenshinNetworking.CastAbilityPayload.NORMAL -> AbilityExecutor.performNormalAttack(player, false);
                    case GenshinNetworking.CastAbilityPayload.CHARGED -> AbilityExecutor.performNormalAttack(player, true);
                    case GenshinNetworking.CastAbilityPayload.SKILL -> AbilityExecutor.castElementalSkill(player, false, 0.0f);
                    case GenshinNetworking.CastAbilityPayload.SKILL_HOLD -> AbilityExecutor.castElementalSkill(player, true, payload.dirX());
                    case GenshinNetworking.CastAbilityPayload.BURST -> AbilityExecutor.castElementalBurst(player, false);
                    case GenshinNetworking.CastAbilityPayload.BURST_HOLD -> AbilityExecutor.castElementalBurst(player, true);
                    case GenshinNetworking.CastAbilityPayload.CHARGED_HOLD_TICK -> AbilityExecutor.handleChargedHoldTick(player);
                    case GenshinNetworking.CastAbilityPayload.CHARGED_RELEASE -> AbilityExecutor.handleChargedRelease(player);
                    case GenshinNetworking.CastAbilityPayload.SPRINT_TICK -> AbilityExecutor.handleSprintTick(player);
                    case GenshinNetworking.CastAbilityPayload.SPRINT_RELEASE -> AbilityExecutor.handleSprintRelease(player);
                    case GenshinNetworking.CastAbilityPayload.DOUBLE_JUMP -> AbilityExecutor.handleDoubleJump(player);
                    case GenshinNetworking.CastAbilityPayload.DASH -> AbilityExecutor.handleGenshinDash(player, payload.dirX(), payload.dirZ());
                    case GenshinNetworking.CastAbilityPayload.PLUNGE -> AbilityExecutor.performPlungeAttack(player);
                    case GenshinNetworking.CastAbilityPayload.SKILL_HOLD_GUARD -> AbilityExecutor.handleCounterHoldGuardTick(player);
                    case GenshinNetworking.CastAbilityPayload.SKILL_HOLD_TICK -> AbilityExecutor.handleSkillHoldTick(player);
                    case GenshinNetworking.CastAbilityPayload.WATER_LEAP -> AbilityExecutor.handleWaterLeap(player);
                    case GenshinNetworking.CastAbilityPayload.WANDERER_FLIGHT_INPUT ->
                            AbilityExecutor.handleWandererFlightInput(player, payload.dirX() > 0.5f, payload.dirZ() > 0.5f);
                    case GenshinNetworking.CastAbilityPayload.SAYU_CANCEL_ROLL ->
                            com.genshincraft.character.CharacterKitSpecialExecutorPart2.cancelSayuRoll(player);
                    case GenshinNetworking.CastAbilityPayload.KIRARA_CATBOX_JUMP ->
                            com.genshincraft.character.CharacterKitSpecialExecutorPart2.onKiraraCatboxJump(player);
                    case GenshinNetworking.CastAbilityPayload.NEUVILLETTE_CHARGE_TICK -> {
                        if (!com.genshincraft.character.HoldAttackAndSprintRules.isPlayerBlockingWithShieldItem(player)) {
                            com.genshincraft.character.CharacterKitSpecialExecutorPart2.tickNeuvilletteCharge(player);
                        }
                    }
                    case GenshinNetworking.CastAbilityPayload.CHASCA_CHARGE_TICK -> {
                        if (!com.genshincraft.character.HoldAttackAndSprintRules.isPlayerBlockingWithShieldItem(player)) {
                            com.genshincraft.character.CharacterKitSpecialExecutorPart2.tickChascaBulletCharge(player);
                        }
                    }
                    case GenshinNetworking.CastAbilityPayload.CHASCA_FIRE_VOLLEY -> {
                        if (!com.genshincraft.character.HoldAttackAndSprintRules.isPlayerBlockingWithShieldItem(player)) {
                            com.genshincraft.character.CharacterKitSpecialExecutorPart2.fireChascaLoadedVolley(player);
                        }
                    }
                    case GenshinNetworking.CastAbilityPayload.KACHINA_BOUNCE_TICK -> {
                        if (!com.genshincraft.character.HoldAttackAndSprintRules.isPlayerBlockingWithShieldItem(player)) {
                            com.genshincraft.character.CharacterKitSpecialExecutorPart2.tickKachinaMountedBounce(player);
                        }
                    }
                    case GenshinNetworking.CastAbilityPayload.YAE_DASH_SKILL ->
                            com.genshincraft.character.CharacterKitSpecialExecutorPart2.castYaeDirectionalSkill(player, payload.dirX(), payload.dirZ());
                    case GenshinNetworking.CastAbilityPayload.VESNA_FLIGHT_INPUT ->
                            com.genshincraft.character.CharacterKitSpecialExecutorPart2.handleVesnaFlightInput(player, payload.dirX() > 0.5f, payload.dirZ() > 0.5f);
                    case GenshinNetworking.CastAbilityPayload.MAVUIKA_BIKE_FLIGHT ->
                            com.genshincraft.character.CharacterKitSpecialExecutorPart2.handleMavuikaBikeFlight(player, payload.dirX() > 0.5f);
                    default -> {}
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(GenshinNetworking.ViewfinderSkillPayload.TYPE, (payload, ctx) -> {
            ServerPlayer player = ctx.player();
            ctx.server().execute(() -> AbilityExecutor.castViewfinderSkill(player, payload.lockedEntityIds()));
        });

        ServerPlayNetworking.registerGlobalReceiver(GenshinNetworking.SwitchPartyPayload.TYPE, (payload, ctx) -> {
            ServerPlayer player = ctx.player();
            ctx.server().execute(() -> PartyManager.switchActiveSlot(player, payload.slotIndex(), false));
        });

        ServerPlayNetworking.registerGlobalReceiver(GenshinNetworking.PerformWishPayload.TYPE, (payload, ctx) -> {
            ServerPlayer player = ctx.player();
            ctx.server().execute(() -> handleWish(player, payload.bannerId(), payload.targetFiveStarId(), payload.count()));
        });

        ServerPlayNetworking.registerGlobalReceiver(GenshinNetworking.CharacterActionPayload.TYPE, (payload, ctx) -> {
            ServerPlayer player = ctx.player();
            ctx.server().execute(() -> handleCharacterAction(player, payload));
        });

        ServerPlayNetworking.registerGlobalReceiver(GenshinNetworking.SelectTableEnchantmentPayload.TYPE, (payload, ctx) -> {
            ServerPlayer player = ctx.player();
            ctx.server().execute(() -> {
                if (player.containerMenu instanceof net.minecraft.world.inventory.EnchantmentMenu menu
                        && menu.containerId == payload.containerId()
                        && menu instanceof com.genshincraft.enchantment.EnchantmentTableAccess acc) {
                    acc.genshincraft$setChosenEnchantment(payload.choiceSlot(), payload.enchantId());
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(GenshinNetworking.SwitchInventoryPagePayload.TYPE, (payload, ctx) -> {
            ServerPlayer player = ctx.player();
            ctx.server().execute(() -> {
                if (player.getInventory() instanceof com.genshincraft.inventory.ExpandedInventoryAccess exp) {
                    exp.genshincraft$setCurrentPage(payload.targetPage());
                    player.inventoryMenu.broadcastFullState();
                    if (player.containerMenu != null && player.containerMenu != player.inventoryMenu) {
                        player.containerMenu.broadcastFullState();
                    }
                    GenshinNetworking.syncInventoryPage(player);
                }
            });
        });
    }

    private static void handleWish(ServerPlayer player, String bannerId, String targetFiveStarId, int requestedCount) {
        int count = requestedCount >= 10 ? 10 : 1;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);

        if (!data.unlockedBanners.contains(bannerId)) {
            player.sendOverlayMessage(Component.literal("You must find this Banner item via exploration first!")
                    .withStyle(s -> s.withColor(0xFF6666)));
            return;
        }
        BannerDef banner = BannerRegistry.get(bannerId);

        if (!player.isCreative()) {
            int available = countItem(player.getInventory(), ModItems.INTERTWINED_FATE);
            if (available < count) {
                player.sendOverlayMessage(Component.literal("Not enough Intertwined Fates! Need " + count + " (have " + available
                        + "). Craft with 5 Diamonds in a '+' cross!").withStyle(s -> s.withColor(0xFF7766)));
                return;
            }
            consumeItem(player.getInventory(), ModItems.INTERTWINED_FATE, count);
        }

        List<GachaEngine.PullOutcome> outcomes = new ArrayList<>(count);
        int totalRefundedFates = 0;
        int totalNetherStars = 0;
        int highestRarity = 3;

        for (int i = 0; i < count; i++) {
            GachaEngine.PullOutcome out = GachaEngine.rollOnce(banner, targetFiveStarId, data.pity, RNG, data::applyGachaReward);
            outcomes.add(out);
            totalRefundedFates += out.refundedFates();
            totalNetherStars += out.netherStarsGained();
            if (out.rarity() > highestRarity) highestRarity = out.rarity();
        }

        if (totalRefundedFates > 0) {
            ItemStack refund = new ItemStack(ModItems.INTERTWINED_FATE, totalRefundedFates);
            if (!player.getInventory().add(refund)) {
                player.drop(refund, false, Prediction.SERVER_ONLY);
            }
        }
        if (totalNetherStars > 0) {
            ItemStack stars = new ItemStack(Items.NETHER_STAR, totalNetherStars);
            if (!player.getInventory().add(stars)) {
                player.drop(stars, false, Prediction.SERVER_ONLY);
            }
            player.sendSystemMessage(Component.literal("★ Masterless Stella Fortuna! Received " + totalNetherStars
                    + "× Nether Star from C6 5★ duplicate!").withStyle(s -> s.withColor(0xFFD740)));
        }

        GenshinSounds.play(player.level(), player.getX(), player.getY() + 1.0, player.getZ(),
                highestRarity == 5 ? GenshinSounds.UI_WISH_PULL_5
                        : (highestRarity == 4 ? GenshinSounds.UI_WISH_PULL_4 : GenshinSounds.UI_WISH_PULL_3),
                SoundSource.PLAYERS, 0.95f, 1.0f);

        CompoundTag resultTag = new CompoundTag();
        resultTag.putString("bannerId", banner.id());
        resultTag.putInt("highest", highestRarity);
        ListTag list = new ListTag();
        for (GachaEngine.PullOutcome o : outcomes) {
            CompoundTag item = new CompoundTag();
            item.putBoolean("isChar", o.isCharacter());
            item.putString("id", o.rewardId());
            item.putString("name", o.displayName());
            item.putInt("rarity", o.rarity());
            item.putBoolean("isNew", o.isNew());
            item.putInt("c", o.newConstellation());
            item.putInt("refund", o.refundedFates());
            list.add(item);
        }
        resultTag.put("pulls", list);

        PartyManager.enforceHotbarSlots(player);
        PartyManager.syncToClient(player);
        ServerPlayNetworking.send(player, new GenshinNetworking.WishResultPayload(resultTag));
    }

    private static void sendSuccessSound(ServerPlayer player, String soundKey) {
        if (player != null && soundKey != null && !soundKey.isEmpty()) {
            ServerPlayNetworking.send(player, new GenshinNetworking.UiSoundPayload(soundKey));
        }
    }

    private static void handleCharacterAction(ServerPlayer player, GenshinNetworking.CharacterActionPayload payload) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        String action = payload.action();
        CharacterInstance ci = data.roster.get(payload.targetId());

        switch (action) {
            case "LEVEL_UP" -> {
                // Nether Quartz = 1 Purple Book (Hero's Wit = 20,000 Character EXP)!
                if (ci == null) return;
                int cap = ci.maxLevelForAscension();
                if (ci.level >= cap) {
                    player.sendOverlayMessage(Component.literal("Ascend to unlock levels past Lv." + cap + "!")
                            .withStyle(s -> s.withColor(0xFFAA66)));
                    return;
                }
                int requestedQuartz = Math.max(1, Math.min(20, payload.value()));
                int availQuartz = countItem(player.getInventory(), Items.QUARTZ);
                int toSpend = player.isCreative() ? requestedQuartz : Math.min(requestedQuartz, availQuartz);
                if (toSpend <= 0) {
                    player.sendOverlayMessage(Component.literal("Need Nether Quartz to level up! (1 Quartz = 1 Hero's Wit / 20,000 EXP)")
                            .withStyle(s -> s.withColor(0xFF7766)));
                    return;
                }
                // Calculate exact Quartz needed so we never waste extra Quartz past the ascension cap!
                int usedQuartz = 0;
                int totalLevelsGained = 0;
                for (int q = 0; q < toSpend && ci.level < cap; q++) {
                    // 1 Gold Nugget (10,000 Mora) every 2 Quartz (or 10,000 Mora for the first Quartz)
                    if (q % 2 == 0 && !GoldMoraEconomy.spendMora(player, 10_000L)) {
                        if (usedQuartz == 0) {
                            player.sendOverlayMessage(Component.literal("Need 10,000 Mora (1 Gold Nugget) to infuse Quartz!")
                                    .withStyle(s -> s.withColor(0xFFD740)));
                            return;
                        }
                        break;
                    }
                    if (!player.isCreative()) consumeItem(player.getInventory(), Items.QUARTZ, 1);
                    usedQuartz++;
                    totalLevelsGained += ci.addCharacterExp(MinecraftProgressionMaterials.QUARTZ_CHAR_EXP);
                }
                if (usedQuartz > 0) {
                    int gainedExp = usedQuartz * MinecraftProgressionMaterials.QUARTZ_CHAR_EXP;
                    sendSuccessSound(player, "level_up");
                    player.sendOverlayMessage(Component.literal("✦ Infused " + usedQuartz + " Quartz (+" + gainedExp
                            + " EXP) -> Lv." + ci.level + (totalLevelsGained > 0 ? " (+" + totalLevelsGained + " Lv!)" : ""))
                            .withStyle(s -> s.withColor(0x99FFCC)));
                }
                if (ci == data.getActiveCharacter()) {
                    PartyManager.applyActiveCharacterStatsToPlayer(player, data, ci);
                }
                PartyManager.enforceHotbarSlots(player);
            }
            case "LEVEL_BREAK" -> {
                // Masterless Stella Fortuna = Nether Star (Lv.90->95: 1 Nether Star, Lv.95->100: 2 Nether Stars)
                // Requirement: player MUST have at least ONE 5-star character at C6; target does NOT need to be C6!
                if (ci == null || !ci.canLevelBreak()) return;
                if (!player.isCreative() && !data.hasAnyC6FiveStar()) {
                    player.sendOverlayMessage(Component.literal("Nether Star requires at least ONE 5★ character at C6 in your roster!")
                            .withStyle(s -> s.withColor(0xFF6666)));
                    return;
                }
                int starCost = ci.netherStarsForLevelBreak();
                int ownedStars = countItem(player.getInventory(), Items.NETHER_STAR);
                if (!player.isCreative() && ownedStars < starCost) {
                    player.sendOverlayMessage(Component.literal("Need " + starCost + " Nether Star(s) for Lv."
                            + (ci.level == 90 ? 95 : 100) + " (have " + ownedStars + ")!").withStyle(s -> s.withColor(0xFF7766)));
                    return;
                }
                long moraCost = starCost * 50_000L;
                if (!GoldMoraEconomy.spendMora(player, moraCost)) {
                    player.sendOverlayMessage(Component.literal("Need " + GoldMoraEconomy.formatMora(moraCost) + " Mora ("
                            + GoldMoraEconomy.nuggetsRequiredFor(moraCost) + " Gold Nuggets) for Level Break!")
                            .withStyle(s -> s.withColor(0xFFD740)));
                    return;
                }
                if (!player.isCreative()) {
                    consumeItem(player.getInventory(), Items.NETHER_STAR, starCost);
                }
                ci.applyLevelBreak();
                sendSuccessSound(player, "ascend");
                player.sendSystemMessage(Component.literal("★ Masterless Fortuna Break! " + ci.def().displayName()
                        + " reached Lv." + ci.level + "!").withStyle(s -> s.withColor(0xFFD740)));
                if (ci.hasUnlockedAlternateSkin()) {
                    String outfitName = com.genshincraft.character.AlternateSkinRegistry.outfitName(ci.characterId);
                    player.sendSystemMessage(Component.literal("★ Lv.100 Alternate Outfit Unlocked: " + outfitName
                            + "! Toggle it in the Character Menu [C]!").withStyle(s -> s.withColor(0xFF99EE)));
                }
                if (ci == data.getActiveCharacter()) {
                    PartyManager.applyActiveCharacterStatsToPlayer(player, data, ci);
                }
                PartyManager.enforceHotbarSlots(player);
            }
            case "TOGGLE_SKIN" -> {
                if (ci == null) return;
                if (!com.genshincraft.character.AlternateSkinRegistry.hasAlternateSkin(ci.characterId)) return;
                if (!ci.hasUnlockedAlternateSkin()) {
                    String outfitName = com.genshincraft.character.AlternateSkinRegistry.outfitName(ci.characterId);
                    player.sendOverlayMessage(Component.literal("Reach Lv.100 to unlock " + outfitName + "!")
                            .withStyle(s -> s.withColor(0xFFAA66)));
                    return;
                }
                ci.useAlternateSkin = !ci.useAlternateSkin;
                String activeLook = ci.useAlternateSkin
                        ? com.genshincraft.character.AlternateSkinRegistry.outfitName(ci.characterId)
                        : "Default Outfit";
                sendSuccessSound(player, "confirm");
                player.sendOverlayMessage(Component.literal("★ " + ci.def().displayName() + " Outfit -> " + activeLook)
                        .withStyle(s -> s.withColor(0xFF99EE)));
            }
            case "CRAFT_GEM_TIER" -> {
                // Crafts 3 of tier -> +1 of tier+1 for the selected character's Element (Grains -> Shards -> Stones -> Gems)!
                if (ci == null) return;
                Element targetEl = ci.def().element() == Element.PHYSICAL ? Element.ANEMO : ci.def().element();
                int fromTier = payload.value();
                if (fromTier < MinecraftProgressionMaterials.TIER_GRAIN || fromTier >= MinecraftProgressionMaterials.TIER_GEM) {
                    // Auto-pick the tier right below the needed ascension tier (or highest craftable tier!)
                    int neededTier = MinecraftProgressionMaterials.ascensionGemTier(ci.ascension);
                    fromTier = -1;
                    if (neededTier > 0 && data.getGemCount(targetEl, neededTier - 1) >= 3) {
                        fromTier = neededTier - 1;
                    } else {
                        for (int t = 0; t < MinecraftProgressionMaterials.TIER_GEM; t++) {
                            if (data.getGemCount(targetEl, t) >= 3) {
                                fromTier = t;
                                break;
                            }
                        }
                    }
                }
                if (fromTier < 0 || !MinecraftProgressionMaterials.craftNextGemTier(data, targetEl, fromTier)) {
                    int neededTier = Math.max(1, MinecraftProgressionMaterials.ascensionGemTier(ci.ascension));
                    int prevTier = neededTier - 1;
                    player.sendOverlayMessage(Component.literal("Need 3 " + targetEl.displayName() + " "
                            + MinecraftProgressionMaterials.gemTierPlural(prevTier) + " (have "
                            + data.getGemCount(targetEl, prevTier) + ") to craft 1 "
                            + MinecraftProgressionMaterials.gemTierName(neededTier) + "!")
                            .withStyle(s -> s.withColor(0xFF7766)));
                    return;
                }
                sendSuccessSound(player, "forge");
                player.sendOverlayMessage(Component.literal("✦ Crafted 3 " + targetEl.displayName() + " "
                        + MinecraftProgressionMaterials.gemTierPlural(fromTier) + " -> +1 "
                        + MinecraftProgressionMaterials.gemTierName(fromTier + 1) + "!")
                        .withStyle(s -> s.withColor(targetEl.rgbColor())));
            }
            case "CONVERT_GEM_POWDER" -> {
                // Dust of Azoth Powder converts 1 same-tier gem of another Element -> +1 target Element gem!
                if (ci == null) return;
                Element targetEl = ci.def().element() == Element.PHYSICAL ? Element.ANEMO : ci.def().element();
                int tier = payload.value();
                if (tier < MinecraftProgressionMaterials.TIER_GRAIN || tier > MinecraftProgressionMaterials.TIER_GEM) {
                    tier = MinecraftProgressionMaterials.ascensionGemTier(ci.ascension);
                }
                int powderCost = MinecraftProgressionMaterials.powderCostForTier(tier);
                if (!player.isCreative() && data.dustOfAzoth < powderCost) {
                    player.sendOverlayMessage(Component.literal("Need " + powderCost + " Dust of Azoth Powder (have "
                            + data.dustOfAzoth + ")! Exchange Stardust in Wish [Y] or loot Chests/Mobs/Night Trees!")
                            .withStyle(s -> s.withColor(0xD499FF)));
                    return;
                }
                Element donor = MinecraftProgressionMaterials.convertGemWithPowder(data, targetEl, tier, player.isCreative());
                if (donor == null) {
                    player.sendOverlayMessage(Component.literal("No other Element has a "
                            + MinecraftProgressionMaterials.gemTierName(tier) + " to convert with Powder!")
                            .withStyle(s -> s.withColor(0xFF7766)));
                    return;
                }
                sendSuccessSound(player, "constellation");
                player.sendOverlayMessage(Component.literal("✦ Dust of Azoth (-" + powderCost + " Powder): 1 "
                        + donor.displayName() + " -> +1 " + targetEl.displayName() + " "
                        + MinecraftProgressionMaterials.gemTierName(tier) + "!")
                        .withStyle(s -> s.withColor(targetEl.rgbColor())));
            }
            case "ASCEND" -> {
                if (ci == null || !ci.canAscend()) return;
                Element el = ci.def().element() == Element.PHYSICAL ? Element.ANEMO : ci.def().element();
                int gemTier = MinecraftProgressionMaterials.ascensionGemTier(ci.ascension);
                int gemCost = MinecraftProgressionMaterials.ascensionGemCost(ci.ascension);
                String tierPlural = MinecraftProgressionMaterials.gemTierPlural(gemTier);
                long moraCost = (ci.ascension + 1) * 20_000L;
                Item mobDrop = MinecraftProgressionMaterials.monsterDropFor(el);
                String mobDropName = MinecraftProgressionMaterials.monsterDropNameFor(el);
                int mobDropCost = MinecraftProgressionMaterials.ascensionMonsterDropCost(ci.ascension);
                int lapisCost = MinecraftProgressionMaterials.ascensionLapisBlockCost(ci.ascension);
                MinecraftProgressionMaterials.LocalSpecialty spec = MinecraftProgressionMaterials.localSpecialtyFor(ci.characterId);
                int specCost = MinecraftProgressionMaterials.ascensionSpecialtyCost(ci.ascension);

                int ownedGems = data.getGemCount(el, gemTier);
                int ownedDrops = countItem(player.getInventory(), mobDrop);
                int ownedLapis = countItem(player.getInventory(), Items.LAPIS_BLOCK);
                int ownedSpec = countItem(player.getInventory(), spec.item());
                if (!player.isCreative()) {
                    if (ownedGems < gemCost) {
                        player.sendOverlayMessage(Component.literal("Need " + gemCost + " " + el.displayName() + " "
                                + tierPlural + " (have " + ownedGems + ")! Craft 3->1, convert with Powder, or clear Night Trees/Mobs!")
                                .withStyle(s -> s.withColor(0xFF7766)));
                        return;
                    }
                    if (ownedDrops < mobDropCost) {
                        player.sendOverlayMessage(Component.literal("Need " + mobDropCost + " " + mobDropName + " (have " + ownedDrops + ") to Ascend!")
                                .withStyle(s -> s.withColor(0xFF7766)));
                        return;
                    }
                    if (lapisCost > 0 && ownedLapis < lapisCost) {
                        player.sendOverlayMessage(Component.literal("Need " + lapisCost + " Lapis Lazuli Blocks (have " + ownedLapis + ") to Ascend!")
                                .withStyle(s -> s.withColor(0x5588FF)));
                        return;
                    }
                    if (specCost > 0 && ownedSpec < specCost) {
                        player.sendOverlayMessage(Component.literal("Need " + specCost + " " + spec.name() + " (have " + ownedSpec + ") to Ascend!")
                                .withStyle(s -> s.withColor(0x88FF99)));
                        return;
                    }
                }
                if (!GoldMoraEconomy.spendMora(player, moraCost)) {
                    player.sendOverlayMessage(Component.literal("Need " + GoldMoraEconomy.formatMora(moraCost) + " Mora ("
                            + GoldMoraEconomy.nuggetsRequiredFor(moraCost) + " Gold Nuggets) to Ascend!")
                            .withStyle(s -> s.withColor(0xFFD740)));
                    return;
                }
                if (!player.isCreative()) {
                    boolean refunded = com.genshincraft.character.CharacterSpecialPassives.hasMaterialRefundPassive(data)
                            && RNG.nextDouble() < 0.15;
                    if (refunded) {
                        player.sendSystemMessage(Component.literal("★ Alchemical Insight Passive! Ascension " + tierPlural + " & Mob Drops refunded!")
                                .withStyle(s -> s.withColor(0x99FFCC)));
                    } else {
                        data.consumeGems(el, gemTier, gemCost);
                        consumeItem(player.getInventory(), mobDrop, mobDropCost);
                    }
                    if (lapisCost > 0) consumeItem(player.getInventory(), Items.LAPIS_BLOCK, lapisCost);
                    if (specCost > 0) consumeItem(player.getInventory(), spec.item(), specCost);
                }
                ci.ascension++;
                sendSuccessSound(player, "ascend");
                if (ci.ascension == 1) {
                    player.sendSystemMessage(Component.literal("★ Unlocked A1 Passive: " + ci.def().a1Name() + "!")
                            .withStyle(s -> s.withColor(0xFFD966)));
                } else if (ci.ascension == 4) {
                    player.sendSystemMessage(Component.literal("★ Unlocked A4 Passive: " + ci.def().a4Name() + "!")
                            .withStyle(s -> s.withColor(0xFFD966)));
                }
                if (ci == data.getActiveCharacter()) {
                    PartyManager.applyActiveCharacterStatsToPlayer(player, data, ci);
                }
            }
            case "TALENT_NA", "TALENT_SKILL", "TALENT_BURST" -> {
                if (ci == null) return;
                int cur = switch (action) {
                    case "TALENT_NA" -> ci.normalTalent;
                    case "TALENT_SKILL" -> ci.skillTalent;
                    default -> ci.burstTalent;
                };
                if (cur >= 10) return;
                Element el = ci.def().element();
                int bookCost = Math.max(1, cur / 2);
                long moraCost = cur * 10_000L;
                Item mobDrop = MinecraftProgressionMaterials.monsterDropFor(el);
                String mobDropName = MinecraftProgressionMaterials.monsterDropNameFor(el);
                int mobDropCost = MinecraftProgressionMaterials.talentMonsterDropCost(cur);
                int abyssCoreCost = MinecraftProgressionMaterials.talentAbyssCoreCost(cur);
                boolean needsCrown = (cur == 9);
                if (!player.isCreative()) {
                    if (data.talentBooks < bookCost) {
                        player.sendOverlayMessage(Component.literal("Need " + bookCost + " Talent Books (found in chests & mob drops)!").withStyle(s -> s.withColor(0xFF7766)));
                        return;
                    }
                    int ownedDrops = countItem(player.getInventory(), mobDrop);
                    if (ownedDrops < mobDropCost) {
                        player.sendOverlayMessage(Component.literal("Need " + mobDropCost + " " + mobDropName + " (have " + ownedDrops + ")!").withStyle(s -> s.withColor(0xFF7766)));
                        return;
                    }
                    if (abyssCoreCost > 0) {
                        int ownedCores = countItem(player.getInventory(), ModItems.ABYSS_CORE);
                        if (ownedCores < abyssCoreCost) {
                            player.sendOverlayMessage(Component.literal("Talents past Lv.6 require " + abyssCoreCost
                                    + " Abyss Core(s) (have " + ownedCores + ")! Earned from Abyssal & Stygian Domains!")
                                    .withStyle(s -> s.withColor(0xD488FF)));
                            return;
                        }
                    }
                    if (needsCrown && countItem(player.getInventory(), Items.DRAGON_HEAD) < 1) {
                        player.sendOverlayMessage(Component.literal("Lv.10 Talent requires 1 Ender Dragon Head (Crown)!").withStyle(s -> s.withColor(0xFFD740)));
                        return;
                    }
                    if (!GoldMoraEconomy.spendMora(player, moraCost)) {
                        player.sendOverlayMessage(Component.literal("Need " + GoldMoraEconomy.formatMora(moraCost) + " Mora ("
                                + GoldMoraEconomy.nuggetsRequiredFor(moraCost) + " Gold Nuggets)!").withStyle(s -> s.withColor(0xFFD740)));
                        return;
                    }
                    boolean refunded = com.genshincraft.character.CharacterSpecialPassives.hasMaterialRefundPassive(data)
                            && RNG.nextDouble() < 0.15;
                    if (refunded) {
                        player.sendSystemMessage(Component.literal("★ Alchemical Insight Passive! Talent Books refunded!")
                                .withStyle(s -> s.withColor(0x99FFCC)));
                    } else {
                        data.talentBooks -= bookCost;
                    }
                    consumeItem(player.getInventory(), mobDrop, mobDropCost);
                    if (abyssCoreCost > 0) consumeItem(player.getInventory(), ModItems.ABYSS_CORE, abyssCoreCost);
                    if (needsCrown) consumeItem(player.getInventory(), Items.DRAGON_HEAD, 1);
                }
                switch (action) {
                    case "TALENT_NA" -> ci.normalTalent++;
                    case "TALENT_SKILL" -> ci.skillTalent++;
                    default -> ci.burstTalent++;
                }
                sendSuccessSound(player, "talent_upgrade");
            }
            case "ASSIGN_PARTY" -> {
                if (ci == null) return;
                if (data.combatSwapLockTicks > 0 && !player.isCreative()) {
                    player.sendOverlayMessage(Component.literal("⚔ In combat! Cannot change team units for "
                            + String.format("%.1fs", data.combatSwapLockTicks / 20.0))
                            .withStyle(s -> s.withColor(0xFF7755)));
                    return;
                }
                int slot = Math.max(0, Math.min(3, payload.value()));
                CharacterInstance prevActive = data.getActiveCharacter();
                if (prevActive != null && !prevActive.ko && player.isAlive()) {
                    prevActive.currentHp = Math.max(0.5f, player.getHealth());
                }
                String replacedCharId = data.party[slot];
                int purgedEffects = data.assignPartySlotWithPurgeCount(slot, ci.characterId);
                if (purgedEffects >= 0) {
                    boolean clearedShield = GenshinAttachments.getAura(player)
                            .clearShieldIfOwnerNotIn(data.getPartyMemberIds());
                    if (purgedEffects > 0 || clearedShield) {
                        String removedName = (replacedCharId != null && CharacterRegistry.exists(replacedCharId))
                                ? CharacterRegistry.get(replacedCharId).displayName()
                                : "Swapped-out character";
                        player.sendOverlayMessage(Component.literal("✦ Team changed — " + removedName
                                + "'s active buffs & effects disappeared.").withStyle(s -> s.withColor(0xC8D4FF)));
                    }
                    PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                    PartyManager.enforceHotbarSlots(player);
                }
            }
            case "EQUIP_WEAPON" -> {
                if (ci == null) return;
                if (data.combatSwapLockTicks > 0 && !player.isCreative()) {
                    player.sendOverlayMessage(Component.literal("⚔ In combat! Cannot change weapons for "
                            + String.format("%.1fs", data.combatSwapLockTicks / 20.0))
                            .withStyle(s -> s.withColor(0xFF7755)));
                    return;
                }
                try {
                    UUID wId = UUID.fromString(payload.extraId());
                    if (data.equipWeapon(ci.characterId, wId) && ci == data.getActiveCharacter()) {
                        PartyManager.applyActiveCharacterStatsToPlayer(player, data, ci);
                    }
                } catch (IllegalArgumentException ignored) {}
            }
            case "LEVEL_WEAPON" -> {
                try {
                    UUID wId = UUID.fromString(payload.extraId());
                    WeaponInstance w = data.weapons.get(wId);
                    if (w == null) return;
                    if (w.canAscend()) {
                        player.sendOverlayMessage(Component.literal("Weapon reached Lv." + w.maxLevelForAscension()
                                + " cap! Click ★ Ascend Wpn first!").withStyle(s -> s.withColor(0xFFD740)));
                        return;
                    }
                    if (w.level >= 90) return;
                    int glowCost = MinecraftProgressionMaterials.GLOWSTONE_PER_WEAPON_UPGRADE;
                    int ownedGlow = countItem(player.getInventory(), Items.GLOWSTONE_DUST);
                    boolean useGlow = ownedGlow >= glowCost;
                    if (!player.isCreative() && !useGlow && data.weaponOre < 3) {
                        player.sendOverlayMessage(Component.literal("Need " + glowCost + " Glowstone Dust (have " + ownedGlow
                                + ") or 3 Weapon Ore to level weapon!").withStyle(s -> s.withColor(0xFF7766)));
                        return;
                    }
                    if (!GoldMoraEconomy.spendMora(player, 20_000L)) {
                        player.sendOverlayMessage(Component.literal("Need 20,000 Mora (2 Gold Nuggets) to level weapon!").withStyle(s -> s.withColor(0xFFD740)));
                        return;
                    }
                    if (w.levelUp(5)) {
                        if (!player.isCreative()) {
                            if (useGlow) consumeItem(player.getInventory(), Items.GLOWSTONE_DUST, glowCost);
                            else data.weaponOre -= 3;
                        }
                        sendSuccessSound(player, "level_up");
                        PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                    }
                } catch (IllegalArgumentException ignored) {}
            }
            case "LEVEL_WEAPON_AMETHYST" -> {
                try {
                    UUID wId = UUID.fromString(payload.extraId());
                    WeaponInstance w = data.weapons.get(wId);
                    if (w == null) return;
                    if (w.canAscend()) {
                        player.sendOverlayMessage(Component.literal("Weapon reached Lv." + w.maxLevelForAscension()
                                + " cap! Click ★ Ascend Wpn first!").withStyle(s -> s.withColor(0xFFD740)));
                        return;
                    }
                    if (w.level >= 90) return;
                    int ownedAm = countItem(player.getInventory(), Items.AMETHYST_SHARD);
                    if (!player.isCreative() && ownedAm < 1) {
                        player.sendOverlayMessage(Component.literal("Need 1 Amethyst Shard (10× Weapon EXP)!").withStyle(s -> s.withColor(0xD499FF)));
                        return;
                    }
                    if (!GoldMoraEconomy.spendMora(player, 20_000L)) {
                        player.sendOverlayMessage(Component.literal("Need 20,000 Mora (2 Gold Nuggets) to level weapon!").withStyle(s -> s.withColor(0xFFD740)));
                        return;
                    }
                    int lvDelta = MinecraftProgressionMaterials.AMETHYST_WEAPON_LEVELS_PER_SHARD;
                    if (w.levelUp(lvDelta)) {
                        if (!player.isCreative()) consumeItem(player.getInventory(), Items.AMETHYST_SHARD, 1);
                        sendSuccessSound(player, "level_up");
                        player.sendOverlayMessage(Component.literal("★ Infused 1 Amethyst Shard (10× EXP!) -> "
                                + w.def().displayName() + " Lv." + w.level + "!").withStyle(s -> s.withColor(0xD499FF)));
                        PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                    }
                } catch (IllegalArgumentException ignored) {}
            }
            case "ASCEND_WEAPON" -> {
                try {
                    UUID wId = UUID.fromString(payload.extraId());
                    WeaponInstance w = data.weapons.get(wId);
                    if (w == null || !w.canAscend()) return;
                    Item metal = MinecraftProgressionMaterials.weaponAscensionMetal(w.ascension);
                    String metalName = MinecraftProgressionMaterials.weaponAscensionMetalName(w.ascension);
                    int metalCost = MinecraftProgressionMaterials.weaponAscensionMetalCost(w.ascension);
                    int emeraldCost = MinecraftProgressionMaterials.weaponAscensionEmeraldCost(w.ascension);
                    Item drop = MinecraftProgressionMaterials.weaponAscensionDrop(w.def().weaponType());
                    String dropName = MinecraftProgressionMaterials.weaponAscensionDropName(w.def().weaponType());
                    int dropCost = MinecraftProgressionMaterials.weaponAscensionDropCost(w.ascension);
                    long moraCost = MinecraftProgressionMaterials.weaponAscensionMoraCost(w.ascension);

                    if (!player.isCreative()) {
                        int ownedMetal = countItem(player.getInventory(), metal);
                        if (ownedMetal < metalCost) {
                            player.sendOverlayMessage(Component.literal("Need " + metalCost + " " + metalName
                                    + " (have " + ownedMetal + ") to Ascend weapon!").withStyle(s -> s.withColor(0xFF7766)));
                            return;
                        }
                        int ownedEmeralds = countItem(player.getInventory(), Items.EMERALD);
                        if (ownedEmeralds < emeraldCost) {
                            player.sendOverlayMessage(Component.literal("Need " + emeraldCost + " Emeralds"
                                    + " (have " + ownedEmeralds + ") to Ascend weapon!").withStyle(s -> s.withColor(0x55FF88)));
                            return;
                        }
                        int ownedDrop = countItem(player.getInventory(), drop);
                        if (ownedDrop < dropCost) {
                            player.sendOverlayMessage(Component.literal("Need " + dropCost + " " + dropName
                                    + " (have " + ownedDrop + ") to Ascend weapon!").withStyle(s -> s.withColor(0xFF7766)));
                            return;
                        }
                    }
                    if (!GoldMoraEconomy.spendMora(player, moraCost)) {
                        player.sendOverlayMessage(Component.literal("Need " + GoldMoraEconomy.formatMora(moraCost)
                                + " Mora (" + GoldMoraEconomy.nuggetsRequiredFor(moraCost) + " Gold Nuggets) to Ascend weapon!")
                                .withStyle(s -> s.withColor(0xFFD740)));
                        return;
                    }
                    if (!player.isCreative()) {
                        consumeItem(player.getInventory(), metal, metalCost);
                        consumeItem(player.getInventory(), Items.EMERALD, emeraldCost);
                        boolean refunded = com.genshincraft.character.CharacterSpecialPassives.hasMaterialRefundPassive(data)
                                && RNG.nextDouble() < 0.15;
                        if (refunded) {
                            player.sendSystemMessage(Component.literal("★ Alchemical Insight Passive! Weapon Ascension drops refunded!")
                                    .withStyle(s -> s.withColor(0x99FFCC)));
                        } else {
                            consumeItem(player.getInventory(), drop, dropCost);
                        }
                    }
                    w.ascend();
                    sendSuccessSound(player, "ascend");
                    player.sendOverlayMessage(Component.literal("★ Ascended " + w.def().displayName()
                            + " -> Asc " + w.ascension + "/6 (Cap Lv." + w.maxLevelForAscension() + ")!")
                            .withStyle(s -> s.withColor(0xFFD740)));
                    PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                } catch (IllegalArgumentException ignored) {}
            }
            case "REFINE_WEAPON" -> {
                try {
                    UUID targetUuid = UUID.fromString(payload.extraId());
                    WeaponInstance targetW = data.weapons.get(targetUuid);
                    if (targetW == null || targetW.refinement >= 5) return;
                    UUID dupUuid = null;
                    for (WeaponInstance other : data.weapons.values()) {
                        if (!other.uuid.equals(targetUuid) && other.weaponId.equals(targetW.weaponId)) {
                            boolean isEquipped = false;
                            for (CharacterInstance c : data.roster.values()) {
                                if (other.uuid.equals(c.equippedWeaponUuid)) { isEquipped = true; break; }
                            }
                            if (!isEquipped) { dupUuid = other.uuid; break; }
                        }
                    }
                    if (dupUuid == null) {
                        player.sendOverlayMessage(Component.literal("Need an unequipped duplicate copy to Refine!").withStyle(s -> s.withColor(0xFF7766)));
                        return;
                    }
                    if (!GoldMoraEconomy.spendMora(player, 20_000L)) {
                        player.sendOverlayMessage(Component.literal("Need 20,000 Mora (2 Gold Nuggets) to Refine!").withStyle(s -> s.withColor(0xFFD740)));
                        return;
                    }
                    data.weapons.remove(dupUuid);
                    targetW.refine();
                    sendSuccessSound(player, "forge");
                    player.sendOverlayMessage(Component.literal("★ Refined " + targetW.def().displayName() + " to R" + targetW.refinement + "!")
                            .withStyle(s -> s.withColor(0xFFD966)));
                } catch (IllegalArgumentException ignored) {}
            }
            case "ENCHANT_GENSHIN_WEAPON" -> {
                String raw = payload.extraId();
                int sep = raw == null ? -1 : raw.indexOf('|');
                if (sep <= 0 || sep >= raw.length() - 1) return;
                try {
                    UUID wUuid = UUID.fromString(raw.substring(0, sep));
                    String enchId = raw.substring(sep + 1);
                    WeaponInstance w = data.weapons.get(wUuid);
                    var ench = com.genshincraft.enchantment.GenshinWeaponEnchantment.fromId(enchId);
                    if (w == null || ench == null) return;

                    int wl = data.getWorldLevel();
                    int maxCap = ench.maxLevelForWorldLevel(wl);
                    int curLv = w.getEnchantmentLevel(ench);
                    if (curLv >= maxCap) {
                        player.sendOverlayMessage(Component.literal(ench.displayName + " is already at Max Lv." + maxCap
                                + " (Raise World Level for higher cap!)").withStyle(s -> s.withColor(0xFFFFBB66)));
                        return;
                    }
                    int nextLv = curLv + 1;
                    int xpCost = com.genshincraft.enchantment.GenshinWeaponEnchantment.xpPointCostForNextLevel(nextLv);
                    int lapisCost = com.genshincraft.enchantment.GenshinWeaponEnchantment.lapisCostForNextLevel(nextLv);
                    long moraCost = com.genshincraft.enchantment.GenshinWeaponEnchantment.moraCostForNextLevel(nextLv);

                    if (!player.isCreative()) {
                        int haveXp = com.genshincraft.enchantment.AnvilAndXpRules.getPlayerCurrentXp(player);
                        int haveLapis = countItem(player.getInventory(), Items.LAPIS_LAZULI);
                        long haveMora = GoldMoraEconomy.getTotalMora(player.getInventory());
                        if (haveXp < xpCost) {
                            player.sendOverlayMessage(Component.literal("Need " + xpCost + " XP (have " + haveXp + " XP)!")
                                    .withStyle(s -> s.withColor(0xFFFF6666)));
                            return;
                        }
                        if (haveLapis < lapisCost) {
                            player.sendOverlayMessage(Component.literal("Need " + lapisCost + " Lapis Lazuli (have " + haveLapis + ")!")
                                    .withStyle(s -> s.withColor(0xFF77BBFF)));
                            return;
                        }
                        if (haveMora < moraCost) {
                            player.sendOverlayMessage(Component.literal("Need " + GoldMoraEconomy.formatMora(moraCost) + " Mora!")
                                    .withStyle(s -> s.withColor(0xFFFFD740)));
                            return;
                        }
                        com.genshincraft.enchantment.AnvilAndXpRules.consumePlayerXpPoints(player, xpCost);
                        consumeItem(player.getInventory(), Items.LAPIS_LAZULI, lapisCost);
                        GoldMoraEconomy.spendMora(player, moraCost);
                    }

                    int appliedLv = w.applyOrUpgradeEnchantment(ench, maxCap);
                    if (appliedLv > 0) {
                        sendSuccessSound(player, "forge");
                        player.sendOverlayMessage(Component.literal("✦ Enchanted " + w.def().displayName()
                                + ": " + ench.formatNameWithLevel(appliedLv) + " (Max " + maxCap + ")!")
                                .withStyle(s -> s.withColor(ench.argbColor & 0xFFFFFF)));
                        com.genshincraft.progression.WorldLevelProgression.syncAndNotifyWorldLevel(player, data);
                        PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                    }
                } catch (IllegalArgumentException ignored) {}
            }
            case "REMOVE_GENSHIN_WEAPON_ENCHANT" -> {
                String raw = payload.extraId();
                int sep = raw == null ? -1 : raw.indexOf('|');
                if (sep <= 0 || sep >= raw.length() - 1) return;
                try {
                    UUID wUuid = UUID.fromString(raw.substring(0, sep));
                    String enchId = raw.substring(sep + 1);
                    WeaponInstance w = data.weapons.get(wUuid);
                    var ench = com.genshincraft.enchantment.GenshinWeaponEnchantment.fromId(enchId);
                    if (w != null && ench != null && w.removeEnchantment(ench)) {
                        sendSuccessSound(player, "artifact_equip");
                        player.sendOverlayMessage(Component.literal("Removed " + ench.displayName + " from " + w.def().displayName() + ".")
                                .withStyle(s -> s.withColor(0xFFCCCCCC)));
                        PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                    }
                } catch (IllegalArgumentException ignored) {}
            }
            case "FEED_WEAPON_FODDER" -> {
                String raw = payload.extraId();
                int sep = raw == null ? -1 : raw.indexOf('|');
                if (sep <= 0 || sep >= raw.length() - 1) return;
                try {
                    UUID targetUuid = UUID.fromString(raw.substring(0, sep));
                    UUID fodderUuid = UUID.fromString(raw.substring(sep + 1));
                    WeaponInstance target = data.weapons.get(targetUuid);
                    WeaponInstance fodder = data.weapons.get(fodderUuid);
                    if (target == null || fodder == null) return;
                    if (fodder.def().rarity() >= 5) {
                        player.sendOverlayMessage(Component.literal("✖ 5★ weapons cannot be used as fodder!")
                                .withStyle(s -> s.withColor(0xFFFF5555)));
                        return;
                    }
                    int gained = data.feedWeaponFodder(targetUuid, fodderUuid);
                    if (gained > 0) {
                        sendSuccessSound(player, "forge");
                        player.sendOverlayMessage(Component.literal("✦ Fed fodder weapon -> " + target.def().displayName()
                                + " Lv." + target.level + " (+" + gained + " Lv)!").withStyle(s -> s.withColor(0xFF88FF99)));
                        com.genshincraft.progression.WorldLevelProgression.syncAndNotifyWorldLevel(player, data);
                        PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                    }
                } catch (IllegalArgumentException ignored) {}
            }
            case "AUTO_FEED_WEAPON_FODDER" -> {
                try {
                    UUID targetUuid = UUID.fromString(payload.extraId());
                    WeaponInstance target = data.weapons.get(targetUuid);
                    if (target == null) return;
                    if (target.level >= target.maxLevelForAscension()) {
                        player.sendOverlayMessage(Component.literal(target.canAscend()
                                ? "Ascend this weapon first before leveling further!"
                                : "Weapon is already at max level!").withStyle(s -> s.withColor(0xFFFFCC66)));
                        return;
                    }
                    int maxRarity = Math.min(4, Math.max(1, payload.value() <= 0 ? 4 : payload.value()));
                    int beforeLv = target.level;
                    int fed = data.autoFeedWeaponFodder(targetUuid, maxRarity, 5);
                    if (fed <= 0) {
                        player.sendOverlayMessage(Component.literal("No unequipped 3★-4★ fodder weapons available (5★ weapons are protected)!")
                                .withStyle(s -> s.withColor(0xFFFFAA66)));
                        return;
                    }
                    sendSuccessSound(player, "forge");
                    player.sendOverlayMessage(Component.literal("✦ Fed " + fed + " 3★-4★ weapon(s) -> " + target.def().displayName()
                            + " Lv." + target.level + " (+" + (target.level - beforeLv) + " Lv)!")
                            .withStyle(s -> s.withColor(0xFF88FF99)));
                    com.genshincraft.progression.WorldLevelProgression.syncAndNotifyWorldLevel(player, data);
                    PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                } catch (IllegalArgumentException ignored) {}
            }
            case "EQUIP_ARTIFACT" -> {
                if (ci == null) return;
                if (data.combatSwapLockTicks > 0 && !player.isCreative()) {
                    player.sendOverlayMessage(Component.literal("⚔ In combat! Cannot change artifacts for "
                            + String.format("%.1fs", data.combatSwapLockTicks / 20.0))
                            .withStyle(s -> s.withColor(0xFF7755)));
                    return;
                }
                try {
                    UUID artId = UUID.fromString(payload.extraId());
                    if (data.equipArtifact(ci.characterId, artId) && ci == data.getActiveCharacter()) {
                        PartyManager.applyActiveCharacterStatsToPlayer(player, data, ci);
                    }
                } catch (IllegalArgumentException ignored) {}
            }
            case "TOGGLE_ARTIFACT_LOCK" -> {
                try {
                    UUID artId = UUID.fromString(payload.extraId());
                    ArtifactInstance art = data.artifacts.get(artId);
                    Boolean nowLocked = data.toggleArtifactLock(artId);
                    if (nowLocked != null && art != null) {
                        sendSuccessSound(player, "artifact_equip");
                        String status = nowLocked ? "[LOCKED] Protected from Strongbox & Leveling: " : "[UNLOCKED] ";
                        player.sendOverlayMessage(Component.literal(status + art.set.displayName() + " " + art.slot.name() + " (+" + art.level + ")")
                                .withStyle(s -> s.withColor(nowLocked ? 0xFFFF8866 : 0xFF99EEFF)));
                    }
                } catch (IllegalArgumentException ignored) {}
            }
            case "FEED_ARTIFACT" -> {
                try {
                    UUID targetUuid = UUID.fromString(payload.targetId());
                    UUID fodderUuid = UUID.fromString(payload.extraId());
                    ArtifactInstance target = data.artifacts.get(targetUuid);
                    ArtifactInstance fodder = data.artifacts.get(fodderUuid);
                    if (target == null || fodder == null || target.level >= target.maxLevel()) return;
                    if (fodder.locked) {
                        player.sendOverlayMessage(Component.literal("Artifact is LOCKED! Unlock it first before using it for leveling.")
                                .withStyle(s -> s.withColor(0xFFFF7766)));
                        return;
                    }
                    if (data.getAllEquippedArtifactUuids().contains(fodderUuid)) return;
                    if (!GoldMoraEconomy.spendMora(player, 10_000L)) {
                        player.sendOverlayMessage(Component.literal("Need 10,000 Mora (1 Gold Nugget) to feed artifact!").withStyle(s -> s.withColor(0xFFD740)));
                        return;
                    }
                    ArtifactInstance.FeedResult res = data.feedArtifactToTarget(targetUuid, fodderUuid, RNG);
                    if (res != null && res.expGained() > 0) {
                        sendSuccessSound(player, "level_up");
                        String bonus = res.bonusMultiplier() > 1 ? " (★ ×" + res.bonusMultiplier() + " BONUS!)" : "";
                        player.sendOverlayMessage(Component.literal("Fed Artifact -> +" + res.expGained() + " EXP" + bonus + " [Lv.+" + target.level + "]")
                                .withStyle(s -> s.withColor(res.bonusMultiplier() > 1 ? 0xFFD740 : 0x99FFCC)));
                        PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                    }
                } catch (IllegalArgumentException ignored) {}
            }
            case "AUTO_FEED_ARTIFACT" -> {
                try {
                    UUID targetUuid = UUID.fromString(payload.extraId());
                    ArtifactInstance target = data.artifacts.get(targetUuid);
                    if (target == null || target.level >= target.maxLevel()) return;
                    int maxRar = Math.max(1, Math.min(4, payload.value()));
                    var equippedIds = data.getAllEquippedArtifactUuids();
                    boolean hasUnlockedFodder = false;
                    for (ArtifactInstance a : data.artifacts.values()) {
                        if (PlayerGenshinData.isConsumableFodder(a, equippedIds, targetUuid) && a.rarity <= maxRar) {
                            hasUnlockedFodder = true;
                            break;
                        }
                    }
                    if (!hasUnlockedFodder) {
                        player.sendOverlayMessage(Component.literal("No unequipped, unlocked 1★-" + maxRar + "★ fodder artifacts! (Locked pieces are protected)")
                                .withStyle(s -> s.withColor(0xFF7766)));
                        return;
                    }
                    if (!GoldMoraEconomy.spendMora(player, 10_000L)) {
                        player.sendOverlayMessage(Component.literal("Need 10,000 Mora (1 Gold Nugget) to feed artifacts!").withStyle(s -> s.withColor(0xFFD740)));
                        return;
                    }
                    int fed = data.autoFeedFodder(targetUuid, maxRar, 6, RNG);
                    if (fed > 0) {
                        sendSuccessSound(player, "level_up");
                        player.sendOverlayMessage(Component.literal("★ Fed " + fed + "× unlocked (1★-" + maxRar + "★) artifacts -> Lv.+" + target.level + "/" + target.maxLevel() + "!")
                                .withStyle(s -> s.withColor(0x99FFCC)));
                        PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                    }
                } catch (IllegalArgumentException ignored) {}
            }
            case "FEED_REDSTONE_ARTIFACT" -> {
                try {
                    UUID targetUuid = UUID.fromString(payload.extraId());
                    ArtifactInstance target = data.artifacts.get(targetUuid);
                    if (target == null || target.level >= target.maxLevel()) return;
                    int availRed = countItem(player.getInventory(), Items.REDSTONE);
                    int batch = MinecraftProgressionMaterials.REDSTONE_ARTIFACT_BATCH;
                    int spendRed = player.isCreative() ? batch : Math.min(batch, availRed);
                    if (spendRed <= 0) {
                        player.sendOverlayMessage(Component.literal("Need Redstone Dust for pure Artifact EXP!").withStyle(s -> s.withColor(0xFF5555)));
                        return;
                    }
                    if (!GoldMoraEconomy.spendMora(player, 10_000L)) {
                        player.sendOverlayMessage(Component.literal("Need 10,000 Mora (1 Gold Nugget) to infuse Redstone!").withStyle(s -> s.withColor(0xFFD740)));
                        return;
                    }
                    if (!player.isCreative()) consumeItem(player.getInventory(), Items.REDSTONE, spendRed);
                    double r = RNG.nextDouble();
                    int mult = r < 0.01 ? 5 : (r < 0.10 ? 2 : 1);
                    int expGain = spendRed * MinecraftProgressionMaterials.REDSTONE_EXP_PER_DUST * mult;
                    target.addExp(expGain, mult, RNG);
                    sendSuccessSound(player, "level_up");
                    String bonus = mult > 1 ? " (★ ×" + mult + "!)" : "";
                    player.sendOverlayMessage(Component.literal("Infused " + spendRed + " Redstone -> +" + expGain + " Artifact EXP" + bonus + " [Lv.+" + target.level + "]")
                            .withStyle(s -> s.withColor(0xFF6666)));
                    PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                } catch (IllegalArgumentException ignored) {}
            }
            case "FEED_AMETHYST_ARTIFACT" -> {
                try {
                    UUID targetUuid = UUID.fromString(payload.extraId());
                    ArtifactInstance target = data.artifacts.get(targetUuid);
                    if (target == null || target.level >= target.maxLevel()) return;
                    int availAm = countItem(player.getInventory(), Items.AMETHYST_SHARD);
                    int batch = MinecraftProgressionMaterials.AMETHYST_ARTIFACT_BATCH;
                    int spendAm = player.isCreative() ? batch : Math.min(batch, availAm);
                    if (spendAm <= 0) {
                        player.sendOverlayMessage(Component.literal("Need Amethyst Shards for pure Artifact EXP!").withStyle(s -> s.withColor(0xD499FF)));
                        return;
                    }
                    if (!GoldMoraEconomy.spendMora(player, 10_000L)) {
                        player.sendOverlayMessage(Component.literal("Need 10,000 Mora (1 Gold Nugget) to infuse Amethyst!").withStyle(s -> s.withColor(0xFFD740)));
                        return;
                    }
                    if (!player.isCreative()) consumeItem(player.getInventory(), Items.AMETHYST_SHARD, spendAm);
                    double r = RNG.nextDouble();
                    int mult = r < 0.01 ? 5 : (r < 0.10 ? 2 : 1);
                    int expGain = spendAm * MinecraftProgressionMaterials.AMETHYST_ARTIFACT_EXP_PER_SHARD * mult;
                    target.addExp(expGain, mult, RNG);
                    sendSuccessSound(player, "level_up");
                    String bonus = mult > 1 ? " (★ ×" + mult + "!)" : "";
                    player.sendOverlayMessage(Component.literal("★ Infused " + spendAm + " Amethyst -> +" + expGain + " Artifact EXP" + bonus + " [Lv.+" + target.level + "]")
                            .withStyle(s -> s.withColor(0xD499FF)));
                    PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                } catch (IllegalArgumentException ignored) {}
            }
            case "STRONGBOX" -> {
                ArtifactSet set = ArtifactSet.fromId(payload.extraId());
                ArtifactInstance created = data.strongboxRecycle(set, RNG);
                if (created != null) {
                    sendSuccessSound(player, "forge");
                    player.sendOverlayMessage(Component.literal("★ Strongbox forged 5★ " + set.displayName() + " "
                            + created.slot.name() + " (" + created.mainStat.label() + ")!")
                            .withStyle(s -> s.withColor(0xFFD740)));
                } else {
                    player.sendOverlayMessage(Component.literal("Strongbox needs 3 unequipped, unlocked +0 5★ Artifacts!").withStyle(s -> s.withColor(0xFF7766)));
                }
            }
            case "SHAPER_REPLACE_SUBSTAT" -> {
                try {
                    UUID artId = UUID.fromString(payload.targetId());
                    ArtifactInstance target = data.artifacts.get(artId);
                    if (target == null) {
                        player.sendOverlayMessage(Component.literal("Select an Artifact to shape first!").withStyle(s -> s.withColor(0xFF7766)));
                        return;
                    }
                    String[] parts = payload.extraId().split("\\|");
                    if (parts.length < 2) return;
                    StatType oldSub = StatType.valueOf(parts[0]);
                    StatType newSub = StatType.valueOf(parts[1]);
                    ArtifactInstance replaced = com.genshincraft.item.DustOfEnlightenmentItem.replaceArtifactSubstat(target, oldSub, newSub, RNG);
                    if (replaced == null) {
                        player.sendOverlayMessage(Component.literal("Cannot replace " + oldSub.label() + " with " + newSub.label()
                                + " (already present or matches Main Stat)!").withStyle(s -> s.withColor(0xFF7766)));
                        return;
                    }
                    if (!player.isCreative()) {
                        int feathers = countItem(player.getInventory(), ModItems.DUST_OF_ENLIGHTENMENT);
                        int elixirs = countItem(player.getInventory(), ModItems.SANCTIFYING_ELIXIR);
                        if (feathers > 0) {
                            consumeItem(player.getInventory(), ModItems.DUST_OF_ENLIGHTENMENT, 1);
                        } else if (elixirs > 0) {
                            consumeItem(player.getInventory(), ModItems.SANCTIFYING_ELIXIR, 1);
                        } else {
                            player.sendOverlayMessage(Component.literal("Need 1 Dust of Enlightenment (Local Legends) or 1 Sanctifying Elixir (Abyssal Domain)!")
                                    .withStyle(s -> s.withColor(0xFF7766)));
                            return;
                        }
                    }
                    data.artifacts.put(replaced.uuid, replaced);
                    PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                    sendSuccessSound(player, "forge");
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.9f, 1.3f);
                    double newVal = replaced.substats.getOrDefault(newSub, 0.0);
                    player.sendSystemMessage(Component.literal("✦ ARTIFACT SHAPER: " + replaced.set.displayName() + " " + replaced.slot.name()
                            + " (+" + replaced.level + ") — Replaced " + oldSub.label() + " -> +" + newSub.formatValue(newVal) + " " + newSub.label() + "!")
                            .withStyle(s -> s.withColor(0x88EEFF)));
                } catch (IllegalArgumentException ignored) {}
            }
            case "SHAPER_REROLL_SUBSTATS" -> {
                try {
                    UUID artId = UUID.fromString(payload.targetId());
                    ArtifactInstance target = data.artifacts.get(artId);
                    if (target == null || target.substats.isEmpty()) {
                        player.sendOverlayMessage(Component.literal("Select an Artifact with substats to reroll!").withStyle(s -> s.withColor(0xFF7766)));
                        return;
                    }
                    String[] parts = payload.extraId().split("\\|");
                    StatType p1 = parts.length >= 1 && !parts[0].isEmpty() ? StatType.valueOf(parts[0]) : null;
                    StatType p2 = parts.length >= 2 && !parts[1].isEmpty() ? StatType.valueOf(parts[1]) : null;
                    if (!player.isCreative()) {
                        int feathers = countItem(player.getInventory(), ModItems.DUST_OF_ENLIGHTENMENT);
                        int elixirs = countItem(player.getInventory(), ModItems.SANCTIFYING_ELIXIR);
                        if (feathers > 0) {
                            consumeItem(player.getInventory(), ModItems.DUST_OF_ENLIGHTENMENT, 1);
                        } else if (elixirs > 0) {
                            consumeItem(player.getInventory(), ModItems.SANCTIFYING_ELIXIR, 1);
                        } else {
                            player.sendOverlayMessage(Component.literal("Need 1 Dust of Enlightenment (Local Legends) or 1 Sanctifying Elixir (Abyssal Domain)!")
                                    .withStyle(s -> s.withColor(0xFF7766)));
                            return;
                        }
                    }
                    ArtifactInstance reshaped = com.genshincraft.item.DustOfEnlightenmentItem.reshapeArtifactWithTargetSubstats(target, p1, p2, RNG);
                    data.artifacts.put(reshaped.uuid, reshaped);
                    PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                    sendSuccessSound(player, "forge");
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.9f, 1.35f);
                    StringBuilder sb = new StringBuilder();
                    for (var e : reshaped.substats.entrySet()) {
                        if (!sb.isEmpty()) sb.append(" · ");
                        sb.append(e.getKey().formatValue(e.getValue())).append(" ").append(e.getKey().label());
                    }
                    player.sendSystemMessage(Component.literal("✦ ARTIFACT SHAPER REROLLED " + reshaped.set.displayName() + " "
                            + reshaped.slot.name() + " (+" + reshaped.level + "): " + sb)
                            .withStyle(s -> s.withColor(0x88EEFF)));
                } catch (IllegalArgumentException ignored) {}
            }
            case "SHAPER_TRANSMUTE_ELIXIR" -> {
                String[] parts = payload.extraId().split("\\|");
                if (parts.length < 5) return;
                try {
                    ArtifactSet set = ArtifactSet.fromId(parts[0]);
                    int slotIdx = Math.max(0, Math.min(4, Integer.parseInt(parts[1])));
                    ArtifactSlot slot = ArtifactSlot.byIndex(slotIdx);
                    StatType mainStat = StatType.valueOf(parts[2]);
                    StatType sub1 = StatType.valueOf(parts[3]);
                    StatType sub2 = StatType.valueOf(parts[4]);
                    if (!player.isCreative()) {
                        int elixirs = countItem(player.getInventory(), ModItems.SANCTIFYING_ELIXIR);
                        if (elixirs < 1) {
                            player.sendOverlayMessage(Component.literal("Need 1 Sanctifying Elixir (3× per Abyssal Domain victory) to forge a custom 5★ Artifact!")
                                    .withStyle(s -> s.withColor(0xCC88FF)));
                            return;
                        }
                        consumeItem(player.getInventory(), ModItems.SANCTIFYING_ELIXIR, 1);
                    }
                    ArtifactInstance created = com.genshincraft.item.SanctifyingElixirItem.transmuteCustomArtifact(set, slot, mainStat, sub1, sub2, RNG);
                    data.artifacts.put(created.uuid, created);
                    sendSuccessSound(player, "ascend");
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.95f, 1.25f);
                    player.sendSystemMessage(Component.literal("★ SANCTIFYING ELIXIR FORGED: 5★ " + created.set.displayName() + " "
                            + created.slot.name() + " (" + created.mainStat.label() + " · " + sub1.label() + " + " + sub2.label() + ")!")
                            .withStyle(s -> s.withColor(0xFFD740)));
                } catch (IllegalArgumentException ignored) {}
            }
            case "CREATIVE_SPAWN_ARTIFACT" -> {
                if (!player.isCreative()) return;
                String[] parts = payload.extraId().split("\\|");
                if (parts.length < 3) return;
                ArtifactSet set = ArtifactSet.fromId(parts[0]);
                int slotIdx = 0;
                try { slotIdx = Math.max(0, Math.min(4, Integer.parseInt(parts[1]))); } catch (NumberFormatException ignored) {}
                ArtifactSlot slot = ArtifactSlot.byIndex(slotIdx);
                StatType mainStat = null;
                try { mainStat = StatType.valueOf(parts[2]); } catch (IllegalArgumentException ignored) {}
                int rarity = 5;
                if (parts.length >= 4) {
                    try { rarity = Math.max(1, Math.min(5, Integer.parseInt(parts[3]))); } catch (NumberFormatException ignored) {}
                }
                boolean autoEquip = parts.length >= 5 && "1".equals(parts[4]);
                int targetLv = Math.max(0, Math.min(20, payload.value()));

                ArtifactInstance created = ArtifactGenerator.createCustomArtifact(set, slot, mainStat, rarity, targetLv, RNG);
                data.artifacts.put(created.uuid, created);
                boolean equipped = false;
                if (autoEquip && ci != null) {
                    equipped = data.equipArtifact(ci.characterId, created.uuid);
                    if (equipped && ci == data.getActiveCharacter()) {
                        PartyManager.applyActiveCharacterStatsToPlayer(player, data, ci);
                    }
                }
                sendSuccessSound(player, equipped ? "artifact_equip" : "forge");
                String verb = equipped && ci != null ? ("Equipped on " + ci.def().displayName()) : "Added to Bag";
                player.sendOverlayMessage(Component.literal("★ Creative: " + created.rarity + "★ +" + created.level + " "
                        + set.displayName() + " " + slot.name() + " (" + created.mainStat.label() + ") — " + verb + "!")
                        .withStyle(s -> s.withColor(0xFFD740)));
            }
            case "CREATIVE_SPAWN_FULL_SET" -> {
                if (!player.isCreative() || ci == null) return;
                ArtifactSet set = ArtifactSet.fromId(payload.extraId());
                int targetLv = Math.max(0, Math.min(20, payload.value()));
                StatType sandsMain = switch (ci.def().scalingStat()) {
                    case HP -> StatType.HP_PCT;
                    case DEF -> StatType.DEF_PCT;
                    case EM -> StatType.EM;
                    default -> StatType.ATK_PCT;
                };
                StatType gobletMain = switch (ci.def().element()) {
                    case PYRO -> StatType.PYRO_DMG;
                    case HYDRO -> StatType.HYDRO_DMG;
                    case CRYO -> StatType.CRYO_DMG;
                    case ELECTRO -> StatType.ELECTRO_DMG;
                    case ANEMO -> StatType.ANEMO_DMG;
                    case GEO -> StatType.GEO_DMG;
                    case DENDRO -> StatType.DENDRO_DMG;
                    default -> StatType.PHYSICAL_DMG;
                };
                StatType[] mains = { StatType.HP_FLAT, StatType.ATK_FLAT, sandsMain, gobletMain, StatType.CRIT_RATE };
                for (int s = 0; s < 5; s++) {
                    ArtifactInstance created = ArtifactGenerator.createCustomArtifact(
                            set, ArtifactSlot.byIndex(s), mains[s], 5, targetLv, RNG);
                    data.artifacts.put(created.uuid, created);
                    data.equipArtifact(ci.characterId, created.uuid);
                }
                if (ci == data.getActiveCharacter()) {
                    PartyManager.applyActiveCharacterStatsToPlayer(player, data, ci);
                }
                sendSuccessSound(player, "ascend");
                player.sendOverlayMessage(Component.literal("★ Creative: Equipped full 5★ +" + targetLv + " "
                        + set.displayName() + " set on " + ci.def().displayName() + "!")
                        .withStyle(s -> s.withColor(0xFFD740)));
            }
            case "BUY_FATE_STARGLITTER" -> {
                if (data.pity.starglitter >= 5) {
                    data.pity.starglitter -= 5;
                    ItemStack fate = new ItemStack(ModItems.INTERTWINED_FATE, 1);
                    if (!player.getInventory().add(fate)) player.drop(fate, false, Prediction.SERVER_ONLY);
                    sendSuccessSound(player, "confirm");
                    player.sendOverlayMessage(Component.literal("Exchanged 5 Starglitter -> 1 Intertwined Fate!")
                            .withStyle(s -> s.withColor(0x70D6FF)));
                } else {
                    player.sendOverlayMessage(Component.literal("Need 5 Masterless Starglitter (have " + data.pity.starglitter + ")!")
                            .withStyle(s -> s.withColor(0xFF7766)));
                }
            }
            case "BUY_POWDER_STARDUST" -> {
                if (data.pity.stardust >= 5) {
                    data.pity.stardust -= 5;
                    data.dustOfAzoth += 10;
                    sendSuccessSound(player, "confirm");
                    player.sendOverlayMessage(Component.literal("✦ Exchanged 5 Stardust -> +10 Dust of Azoth Powder (Total: "
                            + data.dustOfAzoth + ")!").withStyle(s -> s.withColor(0xD499FF)));
                } else {
                    player.sendOverlayMessage(Component.literal("Need 5 Masterless Stardust (have " + data.pity.stardust + ")!")
                            .withStyle(s -> s.withColor(0xFF7766)));
                }
            }
            case "SAVE_PRESET" -> {
                int idx = payload.value();
                if (data.saveTeamPreset(idx, payload.extraId())) {
                    player.sendOverlayMessage(Component.literal("✦ Saved current party to " + data.teamPresetNames[idx] + "!")
                            .withStyle(s -> s.withColor(0x77EEFF)));
                }
            }
            case "LOAD_PRESET" -> {
                if (data.combatSwapLockTicks > 0 && !player.isCreative()) {
                    player.sendOverlayMessage(Component.literal("Cannot load Team Preset in combat ("
                            + String.format("%.1fs", data.combatSwapLockTicks / 20.0) + " left)!")
                            .withStyle(s -> s.withColor(0xFF6666)));
                    return;
                }
                CharacterInstance prevAct = data.getActiveCharacter();
                if (prevAct != null && !prevAct.ko && player.isAlive()) {
                    prevAct.currentHp = Math.max(0.5f, player.getHealth());
                }
                int idx = payload.value();
                int purged = data.loadTeamPreset(idx);
                if (purged >= 0) {
                    PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                    PartyManager.enforceHotbarSlots(player);
                    player.sendOverlayMessage(Component.literal("✦ Loaded Team Preset: " + data.teamPresetNames[idx] + "!")
                            .withStyle(s -> s.withColor(0x99FFCC)));
                } else {
                    player.sendOverlayMessage(Component.literal("That Team Preset slot is empty — save a team first!")
                            .withStyle(s -> s.withColor(0xFFAA66)));
                }
            }
            case "STATUE_HEAL" -> {
                if (player.isCreative()) data.combatSwapLockTicks = 0;
                PlayerGenshinData.StatueHealOutcome outcome = data.healPartyFromStatue();
                if (outcome.blockedByCombat()) {
                    player.sendOverlayMessage(Component.literal("Cannot receive Statue of the Seven healing during combat!")
                            .withStyle(s -> s.withColor(0xFF6666)));
                    return;
                }
                if (outcome.healedAmount() <= 0.05f && outcome.revivedCount() == 0) {
                    player.sendOverlayMessage(Component.literal(data.statueStoredHeal < 1.0f
                            ? "Statue blessing pool is recharging — wait a moment!"
                            : "Your entire party is already at full HP!")
                            .withStyle(s -> s.withColor(0xAADDFF)));
                    return;
                }
                PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                GenshinSounds.play(player.level(), player.getX(), player.getY() + 1.0, player.getZ(),
                        GenshinSounds.WORLD_STATUE_HEAL, SoundSource.PLAYERS, 0.95f, 1.0f);
                player.level().sendParticles(net.minecraft.core.particles.ParticleTypes.HEART,
                        player.getX(), player.getY() + 1.4, player.getZ(), 14, 0.7, 0.5, 0.7, 0.03);
                String revMsg = outcome.revivedCount() > 0 ? (" & revived " + outcome.revivedCount() + " fallen teammate(s)") : "";
                player.sendOverlayMessage(Component.literal("✦ Statue Blessing restored "
                        + String.format("%.1f", outcome.healedAmount()) + " HP" + revMsg + "!")
                        .withStyle(s -> s.withColor(0x77FFCC)));
            }
            case "STATUE_TELEPORT" -> {
                var server = player.level().getServer();
                if (server == null) return;
                com.genshincraft.data.GenshinWorldData worldData = GenshinAttachments.getWorldData(server);
                UUID statueId;
                try { statueId = UUID.fromString(payload.extraId()); }
                catch (Exception e) { return; }
                com.genshincraft.data.GenshinWorldData.StatueRecord target = worldData.findStatueById(statueId);
                if (target == null) {
                    player.sendOverlayMessage(Component.literal("Target Statue of the Seven not found!")
                            .withStyle(s -> s.withColor(0xFF6666)));
                    return;
                }
                int mastery = com.genshincraft.progression.TravelerOculiProgression.computeTravelerMasteryPoints(data);
                String fromDim = player.level().dimension().identifier().toString();
                var validation = com.genshincraft.progression.TravelerOculiProgression.validateTeleport(
                        mastery, !player.isCreative() && data.combatSwapLockTicks > 0,
                        fromDim, player.getX(), player.getY(), player.getZ(),
                        target.dimensionId(), target.x() + 0.5, target.y() + 1.0, target.z() + 0.5);
                if (!validation.allowed()) {
                    player.sendOverlayMessage(Component.literal(validation.reason())
                            .withStyle(s -> s.withColor(0xFF7766)));
                    return;
                }
                net.minecraft.resources.Identifier dimIdent = net.minecraft.resources.Identifier.tryParse(target.dimensionId());
                if (dimIdent == null) return;
                net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimKey =
                        net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, dimIdent);
                net.minecraft.server.level.ServerLevel targetLevel = server.getLevel(dimKey);
                if (targetLevel == null) {
                    player.sendOverlayMessage(Component.literal("Target dimension '" + target.dimensionId() + "' is unavailable!")
                            .withStyle(s -> s.withColor(0xFF6666)));
                    return;
                }
                // Pick a safe standing spot right beside the Statue
                net.minecraft.core.BlockPos base = target.blockPos();
                double tx = base.getX() + 0.5;
                double ty = base.getY() + 0.1;
                double tz = base.getZ() + 1.5;
                int[][] offsets = {{0, 1}, {0, -1}, {1, 0}, {-1, 0}, {1, 1}, {-1, 1}};
                for (int[] off : offsets) {
                    net.minecraft.core.BlockPos cand = base.offset(off[0], 0, off[1]);
                    if (targetLevel.getBlockState(cand).isAir() && targetLevel.getBlockState(cand.above()).isAir()) {
                        tx = cand.getX() + 0.5;
                        ty = cand.getY() + 0.1;
                        tz = cand.getZ() + 0.5;
                        break;
                    }
                }
                player.teleportTo(targetLevel, tx, ty, tz, java.util.Set.of(), player.getYRot(), player.getXRot(), false);
                GenshinSounds.play(targetLevel, tx, ty + 1.0, tz,
                        GenshinSounds.UI_TELEPORT, SoundSource.PLAYERS, 0.95f, 1.0f);
                targetLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                        tx, ty + 1.0, tz, 28, 0.5, 0.9, 0.5, 0.06);
                player.sendOverlayMessage(Component.literal("✦ Teleported to " + target.name() + "!")
                        .withStyle(s -> s.withColor(0x66EEFF)));
            }
            case "STATUE_RENAME" -> {
                var server = player.level().getServer();
                if (server == null) return;
                com.genshincraft.data.GenshinWorldData worldData = GenshinAttachments.getWorldData(server);
                try {
                    UUID statueId = UUID.fromString(payload.targetId());
                    if (worldData.renameStatue(statueId, payload.extraId())) {
                        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                            ServerPlayNetworking.send(sp, new GenshinNetworking.SyncStatuesPayload(
                                    worldData.toNbt(), "", false));
                        }
                    }
                } catch (Exception ignored) {}
            }
            case "STATUE_REQUEST_SYNC" -> {
                var server = player.level().getServer();
                if (server != null) {
                    com.genshincraft.data.GenshinWorldData worldData = GenshinAttachments.getWorldData(server);
                    ServerPlayNetworking.send(player, new GenshinNetworking.SyncStatuesPayload(
                            worldData.toNbt(), payload.extraId(), payload.value() == 1));
                }
            }
            case "SYNC_ARCHIVE" -> {
                com.genshincraft.archive.ArchiveCatalog.syncAllPlayerDiscoveries(player, data);
            }
            case "OPEN_ARCHIVE" -> {
                com.genshincraft.archive.ArchiveCatalog.syncAllPlayerDiscoveries(player, data);
                PartyManager.syncToClient(player);
                ServerPlayNetworking.send(player, new GenshinNetworking.OpenScreenPayload("archive", ""));
                return;
            }
            case "CYCLE_BILLET_RECIPE" -> {
                net.minecraft.world.InteractionHand hand = "OFF".equals(payload.targetId())
                        ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND;
                ItemStack held = player.getItemInHand(hand);
                if (held.getItem() instanceof com.genshincraft.item.PrototypeBilletItem billet) {
                    billet.cycleRecipeForPlayer(player, held);
                }
            }
            case "CYCLE_DOMAIN_SEAL" -> {
                net.minecraft.world.InteractionHand hand = "OFF".equals(payload.targetId())
                        ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND;
                ItemStack held = player.getItemInHand(hand);
                if (held.getItem() instanceof com.genshincraft.item.DomainSealItem) {
                    com.genshincraft.item.DomainSealItem.cycleSetForPlayer(player, held);
                }
            }
            default -> {}
        }

        PartyManager.syncToClient(player);
    }

    public static int countItem(Inventory inv, Item item) {
        if (inv == null || item == null) return 0;
        int total = 0;
        if (inv instanceof com.genshincraft.inventory.ExpandedInventoryAccess exp) {
            for (int i = 0; i < com.genshincraft.inventory.ExpandedInventoryRules.EXTRA_SLOT_INDEX_START; i++) {
                ItemStack st = inv.getItem(i);
                if (st.is(item)) total += st.getCount();
            }
            for (var page : exp.genshincraft$getAllPages()) {
                for (ItemStack st : page) {
                    if (st.is(item)) total += st.getCount();
                }
            }
            ItemStack elytra = exp.genshincraft$getElytraItem();
            if (elytra.is(item)) total += elytra.getCount();
            return total;
        }
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.is(item)) total += st.getCount();
        }
        return total;
    }

    public static void consumeItem(Inventory inv, Item item, int count) {
        if (inv == null || item == null || count <= 0) return;
        int remaining = count;
        if (inv instanceof com.genshincraft.inventory.ExpandedInventoryAccess exp) {
            for (int i = 0; i < com.genshincraft.inventory.ExpandedInventoryRules.EXTRA_SLOT_INDEX_START && remaining > 0; i++) {
                ItemStack st = inv.getItem(i);
                if (st.is(item)) {
                    int take = Math.min(remaining, st.getCount());
                    st.shrink(take);
                    remaining -= take;
                }
            }
            boolean touchedBg = false;
            var allPages = exp.genshincraft$getAllPages();
            int curPage = exp.genshincraft$getCurrentPage();
            for (int p = 0; p < allPages.size() && remaining > 0; p++) {
                var page = allPages.get(p);
                for (int i = 0; i < page.size() && remaining > 0; i++) {
                    ItemStack st = page.get(i);
                    if (st.is(item)) {
                        int take = Math.min(remaining, st.getCount());
                        st.shrink(take);
                        if (st.isEmpty()) page.set(i, ItemStack.EMPTY);
                        remaining -= take;
                        if (p != curPage) touchedBg = true;
                    }
                }
            }
            if (remaining > 0) {
                ItemStack elytra = exp.genshincraft$getElytraItem();
                if (elytra.is(item)) {
                    int take = Math.min(remaining, elytra.getCount());
                    elytra.shrink(take);
                    if (elytra.isEmpty()) exp.genshincraft$setElytraItem(ItemStack.EMPTY);
                    remaining -= take;
                }
            }
            inv.setChanged();
            if (touchedBg && inv.player instanceof ServerPlayer sp) {
                GenshinNetworking.syncInventoryPage(sp);
            }
            return;
        }
        for (int i = 0; i < inv.getContainerSize() && remaining > 0; i++) {
            ItemStack st = inv.getItem(i);
            if (st.is(item)) {
                int take = Math.min(remaining, st.getCount());
                st.shrink(take);
                remaining -= take;
            }
        }
    }
}
