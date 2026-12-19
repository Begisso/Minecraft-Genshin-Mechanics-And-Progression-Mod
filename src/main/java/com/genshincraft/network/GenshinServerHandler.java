package com.genshincraft.network;

import com.genshincraft.artifact.ArtifactInstance;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.character.AbilityExecutor;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.economy.GoldMoraEconomy;
import com.genshincraft.element.Element;
import com.genshincraft.gacha.BannerDef;
import com.genshincraft.gacha.BannerRegistry;
import com.genshincraft.gacha.GachaEngine;
import com.genshincraft.item.ModItems;
import com.genshincraft.party.PartyManager;
import com.genshincraft.weapon.WeaponInstance;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Processes all Client -> Server Genshin gameplay packets using Gold-as-Mora (1 Gold Nugget = 10,000 Mora)
 * and authentic Artifact-to-Artifact feeding!
 */
public final class GenshinServerHandler {
    private static final Random RNG = new Random();

    private GenshinServerHandler() {}

    public static void registerReceivers() {
        ServerPlayNetworking.registerGlobalReceiver(GenshinNetworking.CastAbilityPayload.ID, (payload, ctx) -> {
            ServerPlayerEntity player = ctx.player();
            ctx.server().execute(() -> {
                switch (payload.action()) {
                    case GenshinNetworking.CastAbilityPayload.NORMAL -> AbilityExecutor.performNormalAttack(player, false);
                    case GenshinNetworking.CastAbilityPayload.CHARGED -> AbilityExecutor.performNormalAttack(player, true);
                    case GenshinNetworking.CastAbilityPayload.SKILL -> AbilityExecutor.castElementalSkill(player);
                    case GenshinNetworking.CastAbilityPayload.BURST -> AbilityExecutor.castElementalBurst(player);
                    default -> {}
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(GenshinNetworking.SwitchPartyPayload.ID, (payload, ctx) -> {
            ServerPlayerEntity player = ctx.player();
            ctx.server().execute(() -> PartyManager.switchActiveSlot(player, payload.slotIndex(), false));
        });

        ServerPlayNetworking.registerGlobalReceiver(GenshinNetworking.PerformWishPayload.ID, (payload, ctx) -> {
            ServerPlayerEntity player = ctx.player();
            ctx.server().execute(() -> handleWish(player, payload.bannerId(), payload.targetFiveStarId(), payload.count()));
        });

        ServerPlayNetworking.registerGlobalReceiver(GenshinNetworking.CharacterActionPayload.ID, (payload, ctx) -> {
            ServerPlayerEntity player = ctx.player();
            ctx.server().execute(() -> handleCharacterAction(player, payload));
        });
    }

    private static void handleWish(ServerPlayerEntity player, String bannerId, String targetFiveStarId, int requestedCount) {
        int count = requestedCount >= 10 ? 10 : 1;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);

        if (!data.unlockedBanners.contains(bannerId)) {
            player.sendMessage(Text.literal("You must find this Banner item via exploration first!")
                    .styled(s -> s.withColor(0xFF6666)), true);
            return;
        }
        BannerDef banner = BannerRegistry.get(bannerId);

        if (!player.isCreative()) {
            int available = countItem(player.getInventory(), ModItems.INTERTWINED_FATE);
            if (available < count) {
                player.sendMessage(Text.literal("Not enough Intertwined Fates! Need " + count + " (have " + available
                        + "). Craft with 5 Diamonds in a '+' cross!").styled(s -> s.withColor(0xFF7766)), true);
                return;
            }
            consumeItem(player.getInventory(), ModItems.INTERTWINED_FATE, count);
        }

        List<GachaEngine.PullOutcome> outcomes = new ArrayList<>(count);
        int totalRefundedFates = 0;
        int highestRarity = 3;

        for (int i = 0; i < count; i++) {
            GachaEngine.PullOutcome out = GachaEngine.rollOnce(banner, targetFiveStarId, data.pity, RNG, data::applyGachaReward);
            outcomes.add(out);
            totalRefundedFates += out.refundedFates();
            if (out.rarity() > highestRarity) highestRarity = out.rarity();
        }

        if (totalRefundedFates > 0) {
            ItemStack refund = new ItemStack(ModItems.INTERTWINED_FATE, totalRefundedFates);
            if (!player.getInventory().insertStack(refund)) {
                player.dropItem(refund, false);
            }
        }

        float pitch = highestRarity == 5 ? 1.0f : (highestRarity == 4 ? 1.35f : 1.7f);
        player.getServerWorld().playSound(null, player.getX(), player.getY(), player.getZ(),
                highestRarity == 5 ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.ENTITY_PLAYER_LEVELUP,
                SoundCategory.PLAYERS, 0.9f, pitch);

        NbtCompound resultTag = new NbtCompound();
        resultTag.putString("bannerId", banner.id());
        resultTag.putInt("highest", highestRarity);
        NbtList list = new NbtList();
        for (GachaEngine.PullOutcome o : outcomes) {
            NbtCompound item = new NbtCompound();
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

    private static void handleCharacterAction(ServerPlayerEntity player, GenshinNetworking.CharacterActionPayload payload) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        String action = payload.action();
        CharacterInstance ci = data.roster.get(payload.targetId());

        switch (action) {
            case "LEVEL_UP" -> {
                if (ci == null) return;
                int cap = ci.maxLevelForAscension();
                if (ci.level >= cap) {
                    player.sendMessage(Text.literal("Ascend to unlock levels past Lv." + cap + "!")
                            .styled(s -> s.withColor(0xFFAA66)), true);
                    return;
                }
                int levels = Math.max(1, Math.min(5, payload.value()));
                int costPerLv = 150 + ci.level * 15;
                int actualLevels = 0;
                for (int i = 0; i < levels && ci.level < cap; i++) {
                    if (!player.isCreative() && data.characterExpPool < costPerLv) break;
                    if (!GoldMoraEconomy.spendMora(player, 10_000L)) {
                        if (actualLevels == 0) {
                            player.sendMessage(Text.literal("Need 10,000 Mora (1 Gold Nugget) per level! Go mine Gold!")
                                    .styled(s -> s.withColor(0xFFD740)), true);
                        }
                        break;
                    }
                    if (!player.isCreative()) data.characterExpPool -= costPerLv;
                    ci.level++;
                    actualLevels++;
                }
                if (actualLevels == 0 && data.characterExpPool < costPerLv && !player.isCreative()) {
                    player.sendMessage(Text.literal("Need " + costPerLv + " EXP (have " + data.characterExpPool + ")! Farm Night Ley Lines!")
                            .styled(s -> s.withColor(0xFF7766)), true);
                    return;
                }
                if (ci == data.getActiveCharacter()) {
                    PartyManager.applyActiveCharacterStatsToPlayer(player, data, ci);
                }
                PartyManager.enforceHotbarSlots(player);
            }
            case "ASCEND" -> {
                if (ci == null || !ci.canAscend()) return;
                Element el = ci.def().element();
                int gemCost = ci.ascension + 1;
                long moraCost = (ci.ascension + 1) * 20_000L;
                net.minecraft.item.Item mobDrop = com.genshincraft.economy.MinecraftProgressionMaterials.monsterDropFor(el);
                String mobDropName = com.genshincraft.economy.MinecraftProgressionMaterials.monsterDropNameFor(el);
                int mobDropCost = com.genshincraft.economy.MinecraftProgressionMaterials.ascensionMonsterDropCost(ci.ascension);

                int ownedGems = data.elementalGems.getOrDefault(el, 0);
                int ownedDrops = countItem(player.getInventory(), mobDrop);
                if (!player.isCreative()) {
                    if (ownedGems < gemCost) {
                        player.sendMessage(Text.literal("Need " + gemCost + " " + el.displayName() + " Gems (have " + ownedGems + ")!")
                                .styled(s -> s.withColor(0xFF7766)), true);
                        return;
                    }
                    if (ownedDrops < mobDropCost) {
                        player.sendMessage(Text.literal("Need " + mobDropCost + " " + mobDropName + " (have " + ownedDrops + ") to Ascend!")
                                .styled(s -> s.withColor(0xFF7766)), true);
                        return;
                    }
                }
                if (!GoldMoraEconomy.spendMora(player, moraCost)) {
                    player.sendMessage(Text.literal("Need " + GoldMoraEconomy.formatMora(moraCost) + " Mora ("
                            + GoldMoraEconomy.nuggetsRequiredFor(moraCost) + " Gold Nuggets) to Ascend!")
                            .styled(s -> s.withColor(0xFFD740)), true);
                    return;
                }
                if (!player.isCreative()) {
                    data.elementalGems.put(el, ownedGems - gemCost);
                    consumeItem(player.getInventory(), mobDrop, mobDropCost);
                }
                ci.ascension++;
                if (ci.ascension == 1) {
                    player.sendMessage(Text.literal("★ Unlocked A1 Passive: " + ci.def().a1Name() + "!")
                            .styled(s -> s.withColor(0xFFD966)), false);
                } else if (ci.ascension == 4) {
                    player.sendMessage(Text.literal("★ Unlocked A4 Passive: " + ci.def().a4Name() + "!")
                            .styled(s -> s.withColor(0xFFD966)), false);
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
                net.minecraft.item.Item mobDrop = com.genshincraft.economy.MinecraftProgressionMaterials.monsterDropFor(el);
                String mobDropName = com.genshincraft.economy.MinecraftProgressionMaterials.monsterDropNameFor(el);
                int mobDropCost = com.genshincraft.economy.MinecraftProgressionMaterials.talentMonsterDropCost(cur);
                boolean needsCrown = (cur == 9);
                if (!player.isCreative()) {
                    if (data.talentBooks < bookCost) {
                        player.sendMessage(Text.literal("Need " + bookCost + " Talent Books (farm Night Ley Lines)!").styled(s -> s.withColor(0xFF7766)), true);
                        return;
                    }
                    int ownedDrops = countItem(player.getInventory(), mobDrop);
                    if (ownedDrops < mobDropCost) {
                        player.sendMessage(Text.literal("Need " + mobDropCost + " " + mobDropName + " (have " + ownedDrops + ")!").styled(s -> s.withColor(0xFF7766)), true);
                        return;
                    }
                    if (needsCrown && data.crowns < 1) {
                        player.sendMessage(Text.literal("Lv.10 Talent requires 1 Crown of Insight!").styled(s -> s.withColor(0xFFD740)), true);
                        return;
                    }
                    if (!GoldMoraEconomy.spendMora(player, moraCost)) {
                        player.sendMessage(Text.literal("Need " + GoldMoraEconomy.formatMora(moraCost) + " Mora ("
                                + GoldMoraEconomy.nuggetsRequiredFor(moraCost) + " Gold Nuggets)!").styled(s -> s.withColor(0xFFD740)), true);
                        return;
                    }
                    data.talentBooks -= bookCost;
                    consumeItem(player.getInventory(), mobDrop, mobDropCost);
                    if (needsCrown) data.crowns -= 1;
                }
                switch (action) {
                    case "TALENT_NA" -> ci.normalTalent++;
                    case "TALENT_SKILL" -> ci.skillTalent++;
                    default -> ci.burstTalent++;
                }
            }
            case "ASSIGN_PARTY" -> {
                if (ci == null) return;
                int slot = Math.max(0, Math.min(3, payload.value()));
                if (data.assignPartySlot(slot, ci.characterId)) {
                    PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                    PartyManager.enforceHotbarSlots(player);
                }
            }
            case "EQUIP_WEAPON" -> {
                if (ci == null) return;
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
                    int glowCost = com.genshincraft.economy.MinecraftProgressionMaterials.GLOWSTONE_PER_WEAPON_UPGRADE;
                    int ownedGlow = countItem(player.getInventory(), net.minecraft.item.Items.GLOWSTONE_DUST);
                    boolean useGlow = ownedGlow >= glowCost;
                    if (!player.isCreative() && !useGlow && data.weaponOre < 3) {
                        player.sendMessage(Text.literal("Need " + glowCost + " Glowstone Dust (have " + ownedGlow
                                + ") or 3 Weapon Ore to level weapon!").styled(s -> s.withColor(0xFF7766)), true);
                        return;
                    }
                    if (!GoldMoraEconomy.spendMora(player, 20_000L)) {
                        player.sendMessage(Text.literal("Need 20,000 Mora (2 Gold Nuggets) to level weapon!").styled(s -> s.withColor(0xFFD740)), true);
                        return;
                    }
                    if (w.levelUp(5)) {
                        if (!player.isCreative()) {
                            if (useGlow) consumeItem(player.getInventory(), net.minecraft.item.Items.GLOWSTONE_DUST, glowCost);
                            else data.weaponOre -= 3;
                        }
                        PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                    }
                } catch (IllegalArgumentException ignored) {}
            }
            case "LEVEL_WEAPON_AMETHYST" -> {
                // 1 Amethyst Shard = +6 Weapon Levels (~10x Glowstone Dust!) + 20k Mora
                try {
                    UUID wId = UUID.fromString(payload.extraId());
                    WeaponInstance w = data.weapons.get(wId);
                    if (w == null) return;
                    int ownedAm = countItem(player.getInventory(), net.minecraft.item.Items.AMETHYST_SHARD);
                    if (!player.isCreative() && ownedAm < 1) {
                        player.sendMessage(Text.literal("Need 1 Amethyst Shard (10× Weapon EXP)!").styled(s -> s.withColor(0xD499FF)), true);
                        return;
                    }
                    if (!GoldMoraEconomy.spendMora(player, 20_000L)) {
                        player.sendMessage(Text.literal("Need 20,000 Mora (2 Gold Nuggets) to level weapon!").styled(s -> s.withColor(0xFFD740)), true);
                        return;
                    }
                    int lvDelta = com.genshincraft.economy.MinecraftProgressionMaterials.AMETHYST_WEAPON_LEVELS_PER_SHARD;
                    if (w.levelUp(lvDelta)) {
                        if (!player.isCreative()) consumeItem(player.getInventory(), net.minecraft.item.Items.AMETHYST_SHARD, 1);
                        player.sendMessage(Text.literal("★ Infused 1 Amethyst Shard (10× EXP!) -> "
                                + w.def().displayName() + " Lv." + w.level + "!").styled(s -> s.withColor(0xD499FF)), true);
                        PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                    }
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
                        player.sendMessage(Text.literal("Need an unequipped duplicate copy to Refine!").styled(s -> s.withColor(0xFF7766)), true);
                        return;
                    }
                    if (!GoldMoraEconomy.spendMora(player, 20_000L)) {
                        player.sendMessage(Text.literal("Need 20,000 Mora (2 Gold Nuggets) to Refine!").styled(s -> s.withColor(0xFFD740)), true);
                        return;
                    }
                    data.weapons.remove(dupUuid);
                    targetW.refine();
                    player.sendMessage(Text.literal("★ Refined " + targetW.def().displayName() + " to R" + targetW.refinement + "!")
                            .styled(s -> s.withColor(0xFFD966)), true);
                } catch (IllegalArgumentException ignored) {}
            }
            case "EQUIP_ARTIFACT" -> {
                if (ci == null) return;
                try {
                    UUID artId = UUID.fromString(payload.extraId());
                    if (data.equipArtifact(ci.characterId, artId) && ci == data.getActiveCharacter()) {
                        PartyManager.applyActiveCharacterStatsToPlayer(player, data, ci);
                    }
                } catch (IllegalArgumentException ignored) {}
            }
            case "FEED_ARTIFACT" -> {
                // targetId = target artifact UUID, extraId = fodder artifact UUID
                try {
                    UUID targetUuid = UUID.fromString(payload.targetId());
                    UUID fodderUuid = UUID.fromString(payload.extraId());
                    ArtifactInstance target = data.artifacts.get(targetUuid);
                    if (target == null || target.level >= target.maxLevel()) return;
                    if (!GoldMoraEconomy.spendMora(player, 10_000L)) {
                        player.sendMessage(Text.literal("Need 10,000 Mora (1 Gold Nugget) to feed artifact!").styled(s -> s.withColor(0xFFD740)), true);
                        return;
                    }
                    ArtifactInstance.FeedResult res = data.feedArtifactToTarget(targetUuid, fodderUuid, RNG);
                    if (res != null && res.expGained() > 0) {
                        String bonus = res.bonusMultiplier() > 1 ? " (★ ×" + res.bonusMultiplier() + " BONUS!)" : "";
                        player.sendMessage(Text.literal("Fed Artifact -> +" + res.expGained() + " EXP" + bonus + " [Lv.+" + target.level + "]")
                                .styled(s -> s.withColor(res.bonusMultiplier() > 1 ? 0xFFFFD740 : 0xFF99FFCC)), true);
                        PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                    }
                } catch (IllegalArgumentException ignored) {}
            }
            case "AUTO_FEED_ARTIFACT" -> {
                // extraId = target artifact UUID, value = maxFodderRarity (3 for 1*-3*, 4 for 1*-4*)
                try {
                    UUID targetUuid = UUID.fromString(payload.extraId());
                    ArtifactInstance target = data.artifacts.get(targetUuid);
                    if (target == null || target.level >= target.maxLevel()) return;
                    int maxRar = Math.max(1, Math.min(4, payload.value()));
                    if (!GoldMoraEconomy.spendMora(player, 10_000L)) {
                        player.sendMessage(Text.literal("Need 10,000 Mora (1 Gold Nugget) to feed artifacts!").styled(s -> s.withColor(0xFFD740)), true);
                        return;
                    }
                    int fed = data.autoFeedFodder(targetUuid, maxRar, 6, RNG);
                    if (fed > 0) {
                        player.sendMessage(Text.literal("★ Fed " + fed + "× (1★-" + maxRar + "★) artifacts -> Lv.+" + target.level + "/" + target.maxLevel() + "!")
                                .styled(s -> s.withColor(0x99FFCC)), true);
                        PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                    } else {
                        player.sendMessage(Text.literal("No unequipped 1★-" + maxRar + "★ fodder artifacts! Kill mobs or farm Night Trees!")
                                .styled(s -> s.withColor(0xFF7766)), true);
                    }
                } catch (IllegalArgumentException ignored) {}
            }
            case "FEED_REDSTONE_ARTIFACT" -> {
                // Redstone Dust = pure Artifact EXP! (Up to 16 Redstone Dust * 250 = +4,000 EXP + 10k Mora)
                try {
                    UUID targetUuid = UUID.fromString(payload.extraId());
                    ArtifactInstance target = data.artifacts.get(targetUuid);
                    if (target == null || target.level >= target.maxLevel()) return;
                    int availRed = countItem(player.getInventory(), net.minecraft.item.Items.REDSTONE);
                    int spendRed = player.isCreative() ? 16 : Math.min(16, availRed);
                    if (spendRed <= 0) {
                        player.sendMessage(Text.literal("Need Redstone Dust for pure Artifact EXP!").styled(s -> s.withColor(0xFF5555)), true);
                        return;
                    }
                    if (!GoldMoraEconomy.spendMora(player, 10_000L)) {
                        player.sendMessage(Text.literal("Need 10,000 Mora (1 Gold Nugget) to infuse Redstone!").styled(s -> s.withColor(0xFFD740)), true);
                        return;
                    }
                    if (!player.isCreative()) {
                        consumeItem(player.getInventory(), net.minecraft.item.Items.REDSTONE, spendRed);
                    }
                    double r = RNG.nextDouble();
                    int mult = r < 0.01 ? 5 : (r < 0.10 ? 2 : 1);
                    int expGain = spendRed * com.genshincraft.economy.MinecraftProgressionMaterials.REDSTONE_EXP_PER_DUST * mult;
                    target.addExp(expGain, mult, RNG);
                    String bonus = mult > 1 ? " (★ ×" + mult + "!)" : "";
                    player.sendMessage(Text.literal("Infused " + spendRed + " Redstone -> +" + expGain + " Artifact EXP" + bonus + " [Lv.+" + target.level + "]")
                            .styled(s -> s.withColor(0xFF6666)), true);
                    PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                } catch (IllegalArgumentException ignored) {}
            }
            case "FEED_AMETHYST_ARTIFACT" -> {
                // Amethyst Shard = 10x pure Artifact EXP (2,500 EXP per shard, up to 4 shards = +10,000 EXP + 10k Mora!)
                try {
                    UUID targetUuid = UUID.fromString(payload.extraId());
                    ArtifactInstance target = data.artifacts.get(targetUuid);
                    if (target == null || target.level >= target.maxLevel()) return;
                    int availAm = countItem(player.getInventory(), net.minecraft.item.Items.AMETHYST_SHARD);
                    int spendAm = player.isCreative() ? 4 : Math.min(4, availAm);
                    if (spendAm <= 0) {
                        player.sendMessage(Text.literal("Need Amethyst Shards for 10× pure Artifact EXP!").styled(s -> s.withColor(0xD499FF)), true);
                        return;
                    }
                    if (!GoldMoraEconomy.spendMora(player, 10_000L)) {
                        player.sendMessage(Text.literal("Need 10,000 Mora (1 Gold Nugget) to infuse Amethyst!").styled(s -> s.withColor(0xFFD740)), true);
                        return;
                    }
                    if (!player.isCreative()) {
                        consumeItem(player.getInventory(), net.minecraft.item.Items.AMETHYST_SHARD, spendAm);
                    }
                    double r = RNG.nextDouble();
                    int mult = r < 0.01 ? 5 : (r < 0.10 ? 2 : 1);
                    int expGain = spendAm * com.genshincraft.economy.MinecraftProgressionMaterials.AMETHYST_ARTIFACT_EXP_PER_SHARD * mult;
                    target.addExp(expGain, mult, RNG);
                    String bonus = mult > 1 ? " (★ ×" + mult + "!)" : "";
                    player.sendMessage(Text.literal("★ Infused " + spendAm + " Amethyst -> +" + expGain + " Artifact EXP" + bonus + " [Lv.+" + target.level + "]")
                            .styled(s -> s.withColor(0xD499FF)), true);
                    PartyManager.applyActiveCharacterStatsToPlayer(player, data, data.getActiveCharacter());
                } catch (IllegalArgumentException ignored) {}
            }
            case "STRONGBOX" -> {
                ArtifactSet set = ArtifactSet.fromId(payload.extraId());
                ArtifactInstance created = data.strongboxRecycle(set, RNG);
                if (created != null) {
                    player.sendMessage(Text.literal("★ Strongbox forged 5★ " + set.displayName() + " "
                            + created.slot.name() + " (" + created.mainStat.label() + ")!")
                            .styled(s -> s.withColor(0xFFD740)), true);
                } else {
                    player.sendMessage(Text.literal("Strongbox needs 3 unequipped +0 5★ Artifacts!").styled(s -> s.withColor(0xFF7766)), true);
                }
            }
            case "CONVERT_XP" -> {
                if (player.experienceLevel >= 1 || player.isCreative()) {
                    if (!player.isCreative()) player.addExperienceLevels(-1);
                    data.characterExpPool += 600;
                    player.sendMessage(Text.literal("Converted 1 Minecraft XP Level -> +600 Character EXP!")
                            .styled(s -> s.withColor(0x99FF99)), true);
                } else {
                    player.sendMessage(Text.literal("Need at least 1 Minecraft XP Level!").styled(s -> s.withColor(0xFF7766)), true);
                }
            }
            case "BUY_FATE_STARGLITTER" -> {
                if (data.pity.starglitter >= 5) {
                    data.pity.starglitter -= 5;
                    ItemStack fate = new ItemStack(ModItems.INTERTWINED_FATE, 1);
                    if (!player.getInventory().insertStack(fate)) player.dropItem(fate, false);
                    player.sendMessage(Text.literal("Exchanged 5 Starglitter -> 1 Intertwined Fate!")
                            .styled(s -> s.withColor(0x70D6FF)), true);
                } else {
                    player.sendMessage(Text.literal("Need 5 Masterless Starglitter (have " + data.pity.starglitter + ")!")
                            .styled(s -> s.withColor(0xFF7766)), true);
                }
            }
            default -> {}
        }

        PartyManager.syncToClient(player);
    }

    public static int countItem(PlayerInventory inv, net.minecraft.item.Item item) {
        int total = 0;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack st = inv.getStack(i);
            if (st.isOf(item)) total += st.getCount();
        }
        return total;
    }

    public static void consumeItem(PlayerInventory inv, net.minecraft.item.Item item, int count) {
        int remaining = count;
        for (int i = 0; i < inv.size() && remaining > 0; i++) {
            ItemStack st = inv.getStack(i);
            if (st.isOf(item)) {
                int take = Math.min(remaining, st.getCount());
                st.decrement(take);
                remaining -= take;
            }
        }
    }
}
