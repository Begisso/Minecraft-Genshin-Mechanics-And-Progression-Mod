package com.genshincraft.command;

import com.genshincraft.artifact.ArtifactGenerator;
import com.genshincraft.artifact.ArtifactInstance;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.gacha.BannerDef;
import com.genshincraft.gacha.BannerRegistry;
import com.genshincraft.item.BannerItem;
import com.genshincraft.item.ModItems;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import com.genshincraft.world.DomainChallengeManager;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.ItemStack;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.Random;

/**
 * Convenient /genshin commands for testing, admin setup, or quick menus.
 */
public final class GenshinCommands {
    private static final Random RNG = new Random();

    private GenshinCommands() {}

    public static void init() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(CommandManager.literal("genshin")
                    .then(CommandManager.literal("menu").executes(ctx -> {
                        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                        PartyManager.syncToClient(p);
                        ServerPlayNetworking.send(p, new GenshinNetworking.OpenScreenPayload("character", ""));
                        return 1;
                    }))
                    .then(CommandManager.literal("wish").executes(ctx -> {
                        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                        PartyManager.syncToClient(p);
                        ServerPlayNetworking.send(p, new GenshinNetworking.OpenScreenPayload("wish", ""));
                        return 1;
                    }))
                    .then(CommandManager.literal("heal").executes(ctx -> {
                        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                        PlayerGenshinData data = GenshinAttachments.getPlayerData(p);
                        data.healEntirePartyFull();
                        PartyManager.applyActiveCharacterStatsToPlayer(p, data, data.getActiveCharacter());
                        PartyManager.enforceHotbarSlots(p);
                        PartyManager.syncToClient(p);
                        p.sendMessage(Text.literal("★ Party fully healed and revived!").styled(s -> s.withColor(0x88FF99)), false);
                        return 1;
                    }))
                    .then(CommandManager.literal("domain").executes(ctx -> {
                        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                        ArtifactSet[] sets = ArtifactSet.values();
                        DomainChallengeManager.startChallenge(p, sets[RNG.nextInt(sets.length)]);
                        return 1;
                    }))
                    .then(CommandManager.literal("spawnleyline")
                            .requires(src -> src.hasPermissionLevel(2))
                            .executes(ctx -> {
                                ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                                var look = p.getRotationVec(1.0f);
                                var pos = p.getBlockPos().add((int) Math.round(look.x * 6), 0, (int) Math.round(look.z * 6));
                                com.genshincraft.world.NightEventManager.spawnSiteAt(p.getServerWorld(), pos,
                                        com.genshincraft.world.NightEventManager.SiteType.LEY_LINE, p);
                                return 1;
                            }))
                    .then(CommandManager.literal("spawntree")
                            .requires(src -> src.hasPermissionLevel(2))
                            .executes(ctx -> {
                                ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                                var look = p.getRotationVec(1.0f);
                                var pos = p.getBlockPos().add((int) Math.round(look.x * 7), 0, (int) Math.round(look.z * 7));
                                com.genshincraft.world.NightEventManager.spawnSiteAt(p.getServerWorld(), pos,
                                        com.genshincraft.world.NightEventManager.SiteType.PETRIFIED_TREE, p);
                                return 1;
                            }))
                    .then(CommandManager.literal("giveresin")
                            .requires(src -> src.hasPermissionLevel(2))
                            .then(CommandManager.argument("amount", IntegerArgumentType.integer(1, 256))
                                    .executes(ctx -> {
                                        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                                        int amt = IntegerArgumentType.getInteger(ctx, "amount");
                                        p.getInventory().insertStack(new ItemStack(ModItems.RESIN_GRAIN, amt));
                                        p.sendMessage(Text.literal("Granted " + amt + " Resin Grains!").styled(s -> s.withColor(0x5CE0FF)), false);
                                        return 1;
                                    })))
                    .then(CommandManager.literal("givefate")
                            .requires(src -> src.hasPermissionLevel(2))
                            .then(CommandManager.argument("amount", IntegerArgumentType.integer(1, 180))
                                    .executes(ctx -> {
                                        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                                        int amt = IntegerArgumentType.getInteger(ctx, "amount");
                                        p.getInventory().insertStack(new ItemStack(ModItems.INTERTWINED_FATE, amt));
                                        p.sendMessage(Text.literal("Granted " + amt + " Intertwined Fates!").styled(s -> s.withColor(0x70D6FF)), false);
                                        return 1;
                                    })))
                    .then(CommandManager.literal("givebanner")
                            .requires(src -> src.hasPermissionLevel(2))
                            .then(CommandManager.argument("id", StringArgumentType.word())
                                    .executes(ctx -> {
                                        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                                        String id = StringArgumentType.getString(ctx, "id").toLowerCase();
                                        if ("standard".equals(id)) {
                                            p.getInventory().insertStack(new ItemStack(ModItems.BANNER_STANDARD));
                                        } else if ("weapons".equals(id) || "banner_weapons".equals(id)) {
                                            p.getInventory().insertStack(new ItemStack(ModItems.BANNER_WEAPONS));
                                        } else if ("random".equals(id)) {
                                            BannerDef rolled = BannerRegistry.rollRandomCharacterBanner("", RNG);
                                            p.getInventory().insertStack(com.genshincraft.item.CharacterBannerItem.createStack(rolled));
                                            p.sendMessage(Text.literal("★ Rolled " + rolled.displayName() + " [4★: "
                                                    + com.genshincraft.item.CharacterBannerItem.formatFourStarNames(rolled.featuredFourStars()) + "]")
                                                    .styled(s -> s.withColor(rolled.themeColor() & 0xFFFFFF)), false);
                                        } else if ("all".equals(id)) {
                                            PlayerGenshinData data = GenshinAttachments.getPlayerData(p);
                                            data.unlockedBanners.add(BannerRegistry.STANDARD_ID);
                                            data.unlockedBanners.add(BannerRegistry.WEAPONS_ID);
                                            for (String cid : CharacterRegistry.allPullableFiveStars()) {
                                                data.unlockedBanners.add(BannerRegistry.rollCharacterBanner(cid, RNG).id());
                                            }
                                            PartyManager.syncToClient(p);
                                            p.sendMessage(Text.literal("★ Unlocked Standard, Weapon & all "
                                                    + CharacterRegistry.allPullableFiveStars().size() + " individual 5★ Character Banners!")
                                                    .styled(s -> s.withColor(0xFFD740)), false);
                                        } else if (CharacterRegistry.exists(id) && CharacterRegistry.get(id).rarity() == 5 && !id.startsWith("traveler_")) {
                                            // Rolls a fresh set of 3 random 4* rate-ups every time!
                                            BannerDef rolled = BannerRegistry.rollCharacterBanner(id, RNG);
                                            p.getInventory().insertStack(com.genshincraft.item.CharacterBannerItem.createStack(rolled));
                                            p.sendMessage(Text.literal("★ Created " + rolled.displayName() + " [4★: "
                                                    + com.genshincraft.item.CharacterBannerItem.formatFourStarNames(rolled.featuredFourStars()) + "]")
                                                    .styled(s -> s.withColor(rolled.themeColor() & 0xFFFFFF)), false);
                                        } else {
                                            p.sendMessage(Text.literal("Usage: /genshin givebanner <character_id | random | standard | weapons | all> (e.g. furina, hu_tao, mavuika, nahida)"), false);
                                        }
                                        return 1;
                                    })))
                    .then(CommandManager.literal("unlockall")
                            .requires(src -> src.hasPermissionLevel(2))
                            .executes(ctx -> {
                                ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                                PlayerGenshinData data = GenshinAttachments.getPlayerData(p);
                                for (CharacterDef def : CharacterRegistry.all()) {
                                    data.unlockOrUpgradeCharacter(def.id(), true);
                                }
                                data.unlockedBanners.add(BannerRegistry.STANDARD_ID);
                                data.unlockedBanners.add(BannerRegistry.WEAPONS_ID);
                                for (String cid : CharacterRegistry.allPullableFiveStars()) {
                                    data.unlockedBanners.add(BannerRegistry.rollCharacterBanner(cid, RNG).id());
                                }
                                for (ArtifactSet set : ArtifactSet.values()) {
                                    ArtifactInstance art = ArtifactGenerator.generateRandom(set, 5, RNG);
                                    data.artifacts.put(art.uuid, art);
                                }
                                data.characterExpPool += 50000;
                                data.talentBooks += 50;
                                data.crowns += 6;
                                data.artifactEssence += 80;
                                data.weaponOre += 80;
                                for (com.genshincraft.element.Element el : com.genshincraft.element.Element.sevenElements()) {
                                    data.elementalGems.merge(el, 25, Integer::sum);
                                }
                                PartyManager.enforceHotbarSlots(p);
                                PartyManager.syncToClient(p);
                                p.sendMessage(Text.literal("★ Unlocked all " + CharacterRegistry.count() + " rebalanced characters, all "
                                                + CharacterRegistry.allPullableFiveStars().size() + " individual 5★ character banners, 42 artifact sets & mats!")
                                        .styled(s -> s.withColor(0xFFD740)), false);
                                return 1;
                            }))
            );
        });
    }
}
