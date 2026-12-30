package com.genshincraft.command;

import com.genshincraft.artifact.ArtifactGenerator;
import com.genshincraft.artifact.ArtifactInstance;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import com.genshincraft.entity.DendroCoreEntity;
import com.genshincraft.entity.ModEntities;
import com.genshincraft.food.FoodDef;
import com.genshincraft.food.FoodRegistry;
import com.genshincraft.gacha.BannerDef;
import com.genshincraft.gacha.BannerRegistry;
import com.genshincraft.item.CharacterBannerItem;
import com.genshincraft.item.ElementalShieldItem;
import com.genshincraft.item.GenshinFoodItem;
import com.genshincraft.item.ModItems;
import com.genshincraft.item.RecipeScrollItem;
import com.genshincraft.item.WeaponBannerItem;
import com.genshincraft.weapon.WeaponRegistry;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import com.genshincraft.world.DomainChallengeManager;
import com.genshincraft.world.NightEventManager;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Random;

public final class GenshinCommands {
    private static final Random RNG = new Random();

    private GenshinCommands() {}

    public static void init() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("genshin")
                    .then(Commands.literal("menu").executes(ctx -> {
                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                        PartyManager.syncToClient(p);
                        ServerPlayNetworking.send(p, new GenshinNetworking.OpenScreenPayload("character", ""));
                        return 1;
                    }))
                    .then(Commands.literal("wish").executes(ctx -> {
                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                        PartyManager.syncToClient(p);
                        ServerPlayNetworking.send(p, new GenshinNetworking.OpenScreenPayload("wish", ""));
                        return 1;
                    }))
                    .then(Commands.literal("recipes").executes(ctx -> {
                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                        PartyManager.syncToClient(p);
                        ServerPlayNetworking.send(p, new GenshinNetworking.OpenScreenPayload("cook", ""));
                        return 1;
                    }))
                    .then(Commands.literal("guide").executes(ctx -> {
                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                        PartyManager.syncToClient(p);
                        ServerPlayNetworking.send(p, new GenshinNetworking.OpenScreenPayload("guide", ""));
                        return 1;
                    }))
                    .then(Commands.literal("instructions").executes(ctx -> {
                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                        PartyManager.syncToClient(p);
                        ServerPlayNetworking.send(p, new GenshinNetworking.OpenScreenPayload("guide", ""));
                        return 1;
                    }))
                    .then(Commands.literal("archive").executes(ctx -> {
                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                        PlayerGenshinData data = GenshinAttachments.getPlayerData(p);
                        com.genshincraft.archive.ArchiveCatalog.syncAllPlayerDiscoveries(p, data);
                        PartyManager.syncToClient(p);
                        ServerPlayNetworking.send(p, new GenshinNetworking.OpenScreenPayload("archive", ""));
                        return 1;
                    }))
                    .then(Commands.literal("showcase")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .executes(ctx -> {
                                ServerPlayer p = ctx.getSource().getPlayerOrException();
                                com.genshincraft.world.ReactionShowcaseDirector.start(p);
                                return 1;
                            })
                            .then(Commands.literal("stop").executes(ctx -> {
                                com.genshincraft.world.ReactionShowcaseDirector.stop(ctx.getSource().getServer());
                                return 1;
                            })))
                    .then(Commands.literal("abyssmoon")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .executes(ctx -> {
                                ServerPlayer p = ctx.getSource().getPlayerOrException();
                                com.genshincraft.world.AbyssalMoonManager.forceStart(p.level().getServer().overworld());
                                return 1;
                            })
                            .then(Commands.literal("start").executes(ctx -> {
                                ServerPlayer p = ctx.getSource().getPlayerOrException();
                                com.genshincraft.world.AbyssalMoonManager.forceStart(p.level().getServer().overworld());
                                return 1;
                            }))
                            .then(Commands.literal("stop").executes(ctx -> {
                                com.genshincraft.world.AbyssalMoonManager.forceStop(ctx.getSource().getServer());
                                return 1;
                            })))
                    .then(Commands.literal("spawnslime")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .then(Commands.argument("element", StringArgument.word())
                                    .executes(ctx -> {
                                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                                        String elArg = StringArgument.getString(ctx, "element").toLowerCase();
                                        Element parsed = Element.fromId(elArg);
                                        final Element slimeEl = (parsed == Element.PHYSICAL) ? Element.PHOTO : parsed;
                                        var look = p.getLookAngle();
                                        net.minecraft.world.entity.monster.cubemob.Slime slime =
                                                new net.minecraft.world.entity.monster.cubemob.Slime(
                                                        net.minecraft.world.entity.EntityTypes.SLIME, p.level());
                                        slime.snapTo(p.getX() + look.x * 3.0, p.getY() + 0.2, p.getZ() + look.z * 3.0, 0f, 0f);
                                        slime.setSize(2, true);
                                        if (slime instanceof com.genshincraft.entity.ElementalSlimeAccess acc) {
                                            acc.genshincraft$setSlimeElement(slimeEl);
                                        }
                                        p.level().addFreshEntity(slime);
                                        p.sendSystemMessage(Component.literal("✦ Spawned " + slimeEl.displayName() + " Slime!")
                                                .withStyle(s -> s.withColor(slimeEl.rgbColor())));
                                        return 1;
                                    })))
                    .then(Commands.literal("imbue")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .then(Commands.argument("element", StringArgument.word())
                                    .executes(ctx -> {
                                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                                        String elArg = StringArgument.getString(ctx, "element").toLowerCase();
                                        PlayerGenshinData data = GenshinAttachments.getPlayerData(p);
                                        if ("clear".equals(elArg) || "none".equals(elArg)) {
                                            data.sandboxImbueElement = "";
                                            p.sendSystemMessage(Component.literal("✦ Cleared sandbox element imbue.").withStyle(s -> s.withColor(0xCCCCCC)));
                                        } else if ("photo".equals(elArg) || "abyss".equals(elArg)) {
                                            data.sandboxImbueElement = elArg;
                                            Element el = Element.fromId(elArg);
                                            p.sendSystemMessage(Component.literal("✦ Sandbox attacks imbued with " + el.displayName() + "! (/genshin imbue clear to reset)")
                                                    .withStyle(s -> s.withColor(el.rgbColor())));
                                        } else {
                                            p.sendSystemMessage(Component.literal("Usage: /genshin imbue <photo|abyss|clear>").withStyle(s -> s.withColor(0xFFAA66)));
                                        }
                                        return 1;
                                    })))
                    .then(Commands.literal("locallegend")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .executes(ctx -> {
                                ServerPlayer p = ctx.getSource().getPlayerOrException();
                                com.genshincraft.world.LocalLegendManager.spawnLocalLegendNear(p.level(), p, null);
                                return 1;
                            })
                            .then(Commands.argument("id", StringArgument.word())
                                    .executes(ctx -> {
                                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                                        String arg = StringArgument.getString(ctx, "id");
                                        if ("list".equalsIgnoreCase(arg)) {
                                            var all = com.genshincraft.world.LocalLegendManager.LegendType.values();
                                            StringBuilder sb = new StringBuilder();
                                            for (int i = 0; i < all.length; i++) {
                                                if (i > 0) sb.append(", ");
                                                sb.append(all[i].id);
                                            }
                                            p.sendSystemMessage(Component.literal("★ All " + all.length + " Local Legends: " + sb)
                                                    .withStyle(s -> s.withColor(0xFFD740)));
                                            return 1;
                                        }
                                        var type = com.genshincraft.world.LocalLegendManager.LegendType.fromId(arg);
                                        com.genshincraft.world.LocalLegendManager.spawnLocalLegendNear(p.level(), p, type);
                                        return 1;
                                    })))
                    .then(Commands.literal("abyssgate")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .executes(ctx -> {
                                ServerPlayer p = ctx.getSource().getPlayerOrException();
                                com.genshincraft.world.AbyssalDomainManager.spawnGateNear(p.level().getServer().overworld(), p, true);
                                return 1;
                            }))
                    .then(Commands.literal("stygiangate")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .executes(ctx -> {
                                ServerPlayer p = ctx.getSource().getPlayerOrException();
                                com.genshincraft.world.StygianDomainManager.spawnGateNear(p.level().getServer().overworld(), p, true);
                                return 1;
                            }))
                    .then(Commands.literal("domainkills")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .then(Commands.argument("count", IntegerArgument.integer(0, 200))
                                    .executes(ctx -> {
                                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                                        int count = IntegerArgument.getInteger(ctx, "count");
                                        if (com.genshincraft.world.AbyssalDomainManager.setCurrentKills(p.level(), p, count)) {
                                            p.sendSystemMessage(Component.literal("✦ Abyssal Domain progress set to "
                                                    + com.genshincraft.world.AbyssalDomainManager.getCurrentKills() + " / "
                                                    + com.genshincraft.world.AbyssalDomainManager.GOAL_KILLS + "!")
                                                    .withStyle(s -> s.withColor(0xCC88FF)));
                                            return 1;
                                        }
                                        if (com.genshincraft.world.StygianDomainManager.setCurrentKills(p.level(), p, count)) {
                                            p.sendSystemMessage(Component.literal("✦ Stygian Domain progress set to "
                                                    + com.genshincraft.world.StygianDomainManager.getCurrentKills() + " / "
                                                    + com.genshincraft.world.StygianDomainManager.GOAL_BOSSES + "!")
                                                    .withStyle(s -> s.withColor(0xFF8855)));
                                            return 1;
                                        }
                                        p.sendSystemMessage(Component.literal("Stand inside an active Abyssal or Stygian Domain to adjust its enemy count!")
                                                .withStyle(s -> s.withColor(0xFF7766)));
                                        return 0;
                                    })))
                    .then(Commands.literal("elixir")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .executes(ctx -> {
                                ServerPlayer p = ctx.getSource().getPlayerOrException();
                                p.getInventory().add(new ItemStack(ModItems.SANCTIFYING_ELIXIR, 3));
                                p.getInventory().add(new ItemStack(ModItems.DUST_OF_ENLIGHTENMENT, 2));
                                p.getInventory().add(new ItemStack(ModItems.ABYSS_CORE, 2));
                                p.sendSystemMessage(Component.literal("✦ Granted 3× Sanctifying Elixirs + 2× Dust of Enlightenment + 2× Abyss Cores!")
                                        .withStyle(s -> s.withColor(0xFFD966)));
                                return 1;
                            }))
                    .then(Commands.literal("heal").executes(ctx -> {
                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                        PlayerGenshinData data = GenshinAttachments.getPlayerData(p);
                        data.healEntirePartyFull();
                        data.barbaraC6CooldownTicks = 0;
                        PartyManager.applyActiveCharacterStatsToPlayer(p, data, data.getActiveCharacter());
                        PartyManager.enforceHotbarSlots(p);
                        PartyManager.syncToClient(p);
                        p.sendSystemMessage(Component.literal("★ Party fully healed and revived!").withStyle(s -> s.withColor(0x88FF99)));
                        return 1;
                    }))
                    .then(Commands.literal("domain").executes(ctx -> {
                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                        ArtifactSet[] sets = ArtifactSet.values();
                        DomainChallengeManager.startChallenge(p, sets[RNG.nextInt(sets.length)]);
                        return 1;
                    }))
                    .then(Commands.literal("spawntree")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .executes(ctx -> {
                                ServerPlayer p = ctx.getSource().getPlayerOrException();
                                var look = p.getLookAngle();
                                var pos = p.blockPosition().offset((int) Math.round(look.x * 11), 0, (int) Math.round(look.z * 11));
                                NightEventManager.spawnArtifactTreeAt(p.level(), pos, p);
                                return 1;
                            }))
                    .then(Commands.literal("spawnbloom")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .then(Commands.argument("type", StringArgument.word())
                                    .executes(ctx -> {
                                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                                        String type = StringArgument.getString(ctx, "type").toLowerCase();
                                        var look = p.getLookAngle();
                                        var right = new net.minecraft.world.phys.Vec3(-look.z, 0, look.x).normalize();
                                        if ("all".equals(type)) {
                                            DendroCoreEntity.BloomVariant[] all = DendroCoreEntity.BloomVariant.values();
                                            for (int i = 0; i < all.length; i++) {
                                                double offset = (i - 2) * 1.5;
                                                DendroCoreEntity core = new DendroCoreEntity(ModEntities.DENDRO_CORE, p.level());
                                                core.snapTo(
                                                        p.getX() + look.x * 3.5 + right.x * offset,
                                                        p.getY() + 0.2,
                                                        p.getZ() + look.z * 3.5 + right.z * offset, 0, 0);
                                                core.configure(p.getUUID(), 90, 800, all[i], 0.5, 0.3, 1.0, true);
                                                p.level().addFreshEntity(core);
                                            }
                                            p.sendSystemMessage(Component.literal("★ Spawned all 5 3D Physalis Bloom variants (Standard, Nilou Bountiful, Kaveh Rupture, Lauma Lunar-Bloom, Nefer Seed of Deceit) for 20s!")
                                                    .withStyle(s -> s.withColor(0x9DF065)));
                                        } else {
                                            DendroCoreEntity.BloomVariant v = DendroCoreEntity.BloomVariant.byKey(type);
                                            DendroCoreEntity core = new DendroCoreEntity(ModEntities.DENDRO_CORE, p.level());
                                            core.snapTo(p.getX() + look.x * 3.0, p.getY() + 0.2, p.getZ() + look.z * 3.0, 0, 0);
                                            core.configure(p.getUUID(), 90, 800, v, 0.5, 0.3, 1.0, true);
                                            p.level().addFreshEntity(core);
                                            p.sendSystemMessage(Component.literal("★ Spawned 3D " + v.displayName + " (20s preview)!")
                                                    .withStyle(s -> s.withColor(v.argbColor & 0xFFFFFF)));
                                        }
                                        return 1;
                                    })))
                    .then(Commands.literal("giverecipe")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .then(Commands.argument("id", StringArgument.word())
                                    .executes(ctx -> {
                                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                                        String id = StringArgument.getString(ctx, "id").toLowerCase();
                                        PlayerGenshinData data = GenshinAttachments.getPlayerData(p);
                                        if ("all".equals(id)) {
                                            for (FoodDef d : FoodRegistry.allBaseDishes()) data.unlockedRecipes.add(d.id());
                                            PartyManager.syncToClient(p);
                                            p.sendSystemMessage(Component.literal("★ Unlocked all " + FoodRegistry.baseCount() + " Genshin Cooking Recipes!")
                                                    .withStyle(s -> s.withColor(0xFFD740)));
                                        } else if ("random".equals(id)) {
                                            FoodDef rolled = FoodRegistry.pickRandomUnlearned(data.unlockedRecipes, RNG);
                                            if (rolled == null) {
                                                p.sendSystemMessage(Component.literal("★ All recipes already learned!").withStyle(s -> s.withColor(0xFFD740)));
                                            } else {
                                                p.getInventory().add(RecipeScrollItem.createStack(rolled.id()));
                                            }
                                        } else if (FoodRegistry.exists(id)) {
                                            FoodDef d = FoodRegistry.get(id);
                                            if (d.isSpecialty()) p.getInventory().add(GenshinFoodItem.createStack(d.id(), 1));
                                            else p.getInventory().add(RecipeScrollItem.createStack(d.id()));
                                        } else {
                                            p.sendSystemMessage(Component.literal("Usage: /genshin giverecipe <random|all|dish_id>"));
                                        }
                                        return 1;
                                    })))
                    .then(Commands.literal("giveshields")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .executes(ctx -> {
                                ServerPlayer p = ctx.getSource().getPlayerOrException();
                                for (Element el : Element.sevenElements()) {
                                    p.getInventory().add(new ItemStack(ElementalShieldItem.itemForElement(el)));
                                }
                                p.getInventory().add(new ItemStack(ModItems.ABYSSAL_SHIELD));
                                p.getInventory().add(new ItemStack(ModItems.PHOTO_SHIELD));
                                p.sendSystemMessage(Component.literal("★ Granted all 9 Elemental Shields (Vanilla Dendro + Cryo/Pyro/Hydro/Geo/Electro/Anemo + Abyssal + Photo)!")
                                        .withStyle(s -> s.withColor(0x70D6FF)));
                                return 1;
                            }))
                    .then(Commands.literal("givecopper")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .then(Commands.argument("amount", IntegerArgument.integer(1, 256))
                                    .executes(ctx -> {
                                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                                        int amt = IntegerArgument.getInteger(ctx, "amount");
                                        p.getInventory().add(new ItemStack(Items.COPPER_INGOT, amt));
                                        p.sendSystemMessage(Component.literal("Granted " + amt + " Copper Ingots!").withStyle(s -> s.withColor(0xE88B5A)));
                                        return 1;
                                    })))
                    .then(Commands.literal("givequartz")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .then(Commands.argument("amount", IntegerArgument.integer(1, 256))
                                    .executes(ctx -> {
                                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                                        int amt = IntegerArgument.getInteger(ctx, "amount");
                                        p.getInventory().add(new ItemStack(Items.QUARTZ, amt));
                                        p.sendSystemMessage(Component.literal("Granted " + amt + " Nether Quartz (Hero's Wit EXP)!").withStyle(s -> s.withColor(0xE8E0FF)));
                                        return 1;
                                    })))
                    .then(Commands.literal("givefate")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .then(Commands.argument("amount", IntegerArgument.integer(1, 180))
                                    .executes(ctx -> {
                                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                                        int amt = IntegerArgument.getInteger(ctx, "amount");
                                        p.getInventory().add(new ItemStack(ModItems.INTERTWINED_FATE, amt));
                                        p.sendSystemMessage(Component.literal("Granted " + amt + " Intertwined Fates!").withStyle(s -> s.withColor(0x70D6FF)));
                                        return 1;
                                    })))
                    .then(Commands.literal("givebanner")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .then(Commands.argument("id", StringArgument.word())
                                    .executes(ctx -> {
                                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                                        String id = StringArgument.getString(ctx, "id").toLowerCase();
                                        if ("standard".equals(id)) {
                                            p.getInventory().add(new ItemStack(ModItems.BANNER_STANDARD));
                                        } else if ("weapons".equals(id) || "weapon".equals(id) || "banner_weapons".equals(id)) {
                                            BannerDef rolled = BannerRegistry.rollRandomWeaponBanner(RNG);
                                            p.getInventory().add(WeaponBannerItem.createStack(rolled));
                                            p.sendSystemMessage(Component.literal("★ Rolled " + rolled.displayName() + " [4★: "
                                                    + WeaponBannerItem.formatFourStarWeaponNames(rolled.featuredFourStars()) + "]")
                                                    .withStyle(s -> s.withColor(0xEAC85C)));
                                        } else if ("random".equals(id)) {
                                            BannerDef rolled = BannerRegistry.rollRandomCharacterBanner("", RNG);
                                            p.getInventory().add(CharacterBannerItem.createStack(rolled));
                                            int col = rolled.themeColor() & 0xFFFFFF;
                                            p.sendSystemMessage(Component.literal("★ Rolled " + rolled.displayName() + " [4★: "
                                                    + CharacterBannerItem.formatFourStarNames(rolled.featuredFourStars()) + "]")
                                                    .withStyle(s -> s.withColor(col)));
                                        } else if ("all".equals(id)) {
                                            PlayerGenshinData data = GenshinAttachments.getPlayerData(p);
                                            data.unlockedBanners.add(BannerRegistry.STANDARD_ID);
                                            for (String cid : CharacterRegistry.allPullableFiveStars()) {
                                                data.unlockedBanners.add(BannerRegistry.rollCharacterBanner(cid, RNG).id());
                                            }
                                            for (String wid : WeaponRegistry.pullableByRarity(5)) {
                                                data.unlockedBanners.add(BannerRegistry.rollWeaponBanner(wid, RNG).id());
                                            }
                                            PartyManager.syncToClient(p);
                                            p.sendSystemMessage(Component.literal("★ Unlocked Standard, all "
                                                    + CharacterRegistry.allPullableFiveStars().size() + " 5★ Character Banners & all "
                                                    + WeaponRegistry.pullableByRarity(5).size() + " 5★ Weapon Banners!")
                                                    .withStyle(s -> s.withColor(0xFFD740)));
                                        } else if (CharacterRegistry.exists(id) && CharacterRegistry.get(id).rarity() == 5 && !id.startsWith("traveler_")) {
                                            BannerDef rolled = BannerRegistry.rollCharacterBanner(id, RNG);
                                            p.getInventory().add(CharacterBannerItem.createStack(rolled));
                                            int col = rolled.themeColor() & 0xFFFFFF;
                                            p.sendSystemMessage(Component.literal("★ Created " + rolled.displayName() + " [4★: "
                                                    + CharacterBannerItem.formatFourStarNames(rolled.featuredFourStars()) + "]")
                                                    .withStyle(s -> s.withColor(col)));
                                        } else if (WeaponRegistry.exists(id) && WeaponRegistry.get(id).rarity() == 5 && !WeaponRegistry.get(id).craftableWithBillet()) {
                                            BannerDef rolled = BannerRegistry.rollWeaponBanner(id, RNG);
                                            p.getInventory().add(WeaponBannerItem.createStack(rolled));
                                            p.sendSystemMessage(Component.literal("★ Created " + rolled.displayName() + " [4★: "
                                                    + WeaponBannerItem.formatFourStarWeaponNames(rolled.featuredFourStars()) + "]")
                                                    .withStyle(s -> s.withColor(0xEAC85C)));
                                        } else {
                                            p.sendSystemMessage(Component.literal("Usage: /genshin givebanner <char_id | weapon_id | random | weapon | standard | all>"));
                                        }
                                        return 1;
                                    })))
                    .then(Commands.literal("giverecipe")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .then(Commands.argument("id", StringArgument.word())
                                    .executes(ctx -> {
                                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                                        String id = StringArgument.getString(ctx, "id").toLowerCase();
                                        PlayerGenshinData data = GenshinAttachments.getPlayerData(p);
                                        if ("all".equals(id)) {
                                            for (FoodDef d : FoodRegistry.allBaseDishes()) data.unlockedRecipes.add(d.id());
                                            PartyManager.syncToClient(p);
                                            p.sendSystemMessage(Component.literal("★ Unlocked all " + FoodRegistry.baseCount() + " Genshin Cooking Recipes!")
                                                    .withStyle(s -> s.withColor(0xFFD740)));
                                        } else if ("random".equals(id)) {
                                            FoodDef rolled = FoodRegistry.pickRandomUnlearned(data.unlockedRecipes, RNG);
                                            if (rolled == null) {
                                                p.sendSystemMessage(Component.literal("★ All recipes already learned!").withStyle(s -> s.withColor(0xFFD740)));
                                            } else {
                                                p.getInventory().add(RecipeScrollItem.createStack(rolled.id()));
                                            }
                                        } else if (FoodRegistry.exists(id)) {
                                            FoodDef d = FoodRegistry.get(id);
                                            if (d.isSpecialty()) p.getInventory().add(GenshinFoodItem.createStack(d.id(), 1));
                                            else p.getInventory().add(RecipeScrollItem.createStack(d.id()));
                                        } else {
                                            p.sendSystemMessage(Component.literal("Usage: /genshin giverecipe <random|all|dish_id>"));
                                        }
                                        return 1;
                                    })))
                    .then(Commands.literal("giveshields")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .executes(ctx -> {
                                ServerPlayer p = ctx.getSource().getPlayerOrException();
                                for (Element el : Element.sevenElements()) {
                                    p.getInventory().add(new ItemStack(ElementalShieldItem.itemForElement(el)));
                                }
                                p.getInventory().add(new ItemStack(ModItems.ABYSSAL_SHIELD));
                                p.getInventory().add(new ItemStack(ModItems.PHOTO_SHIELD));
                                p.sendSystemMessage(Component.literal("★ Granted all 9 Elemental Shields (Vanilla Dendro + Cryo/Pyro/Hydro/Geo/Electro/Anemo + Abyssal + Photo)!")
                                        .withStyle(s -> s.withColor(0x70D6FF)));
                                return 1;
                            }))
                    .then(Commands.literal("unlockall")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .executes(ctx -> {
                                ServerPlayer p = ctx.getSource().getPlayerOrException();
                                PlayerGenshinData data = GenshinAttachments.getPlayerData(p);
                                for (CharacterDef def : CharacterRegistry.all()) {
                                    data.unlockOrUpgradeCharacter(def.id(), true);
                                }
                                data.unlockedBanners.add(BannerRegistry.STANDARD_ID);
                                for (String cid : CharacterRegistry.allPullableFiveStars()) {
                                    data.unlockedBanners.add(BannerRegistry.rollCharacterBanner(cid, RNG).id());
                                }
                                for (String wid : WeaponRegistry.pullableByRarity(5)) {
                                    data.unlockedBanners.add(BannerRegistry.rollWeaponBanner(wid, RNG).id());
                                }
                                for (ArtifactSet set : ArtifactSet.values()) {
                                    ArtifactInstance art = ArtifactGenerator.generateRandom(set, 5, RNG);
                                    data.artifacts.put(art.uuid, art);
                                }
                                data.talentBooks += 50;
                                data.crowns += 6;
                                data.artifactEssence += 80;
                                data.weaponOre += 80;
                                data.dustOfAzoth += 200;
                                for (Element el : Element.sevenElements()) {
                                    for (int tier = 0; tier < 4; tier++) {
                                        data.addGems(el, tier, 25);
                                    }
                                }
                                PartyManager.enforceHotbarSlots(p);
                                PartyManager.syncToClient(p);
                                p.sendSystemMessage(Component.literal("★ Unlocked all " + CharacterRegistry.count() + " rebalanced characters, all "
                                                + CharacterRegistry.allPullableFiveStars().size() + " individual 5★ banners, 42 artifact sets & mats!")
                                        .withStyle(s -> s.withColor(0xFFD740)));
                                return 1;
                            }))
                    .then(Commands.literal("givegadget")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .executes(ctx -> {
                                ServerPlayer p = ctx.getSource().getPlayerOrException();
                                var picked = com.genshincraft.item.GenshinGadgetType.random(RNG);
                                ItemStack st = new ItemStack(ModItems.gadgetItemFor(picked), 1);
                                if (!p.getInventory().add(st)) p.drop(st, false, net.minecraft.util.Prediction.SERVER_ONLY);
                                p.sendSystemMessage(Component.literal("★ Granted Gadget: " + picked.displayName + " [" + picked.region + "]")
                                        .withStyle(s -> s.withColor(picked.accentRgb)));
                                return 1;
                            })
                            .then(Commands.argument("id", StringArgument.word())
                                    .executes(ctx -> {
                                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                                        String arg = StringArgument.getString(ctx, "id");
                                        if ("all".equalsIgnoreCase(arg)) {
                                            for (var gt : com.genshincraft.item.GenshinGadgetType.values()) {
                                                ItemStack st = new ItemStack(ModItems.gadgetItemFor(gt), 1);
                                                if (!p.getInventory().add(st)) p.drop(st, false, net.minecraft.util.Prediction.SERVER_ONLY);
                                            }
                                            p.sendSystemMessage(Component.literal("★ Granted ALL " + com.genshincraft.item.GenshinGadgetType.values().length + " Genshin Gadgets!")
                                                    .withStyle(s -> s.withColor(0xFFD740)));
                                            return 1;
                                        }
                                        var gt = "random".equalsIgnoreCase(arg)
                                                ? com.genshincraft.item.GenshinGadgetType.random(RNG)
                                                : com.genshincraft.item.GenshinGadgetType.fromId(arg);
                                        if (gt == null) {
                                            p.sendSystemMessage(Component.literal("Unknown gadget: " + arg + " (use 'random', 'all', or e.g. 'nre', 'moonwheel_resonator', 'wind_catcher')")
                                                    .withStyle(s -> s.withColor(0xFF7766)));
                                            return 0;
                                        }
                                        ItemStack st = new ItemStack(ModItems.gadgetItemFor(gt), 1);
                                        if (!p.getInventory().add(st)) p.drop(st, false, net.minecraft.util.Prediction.SERVER_ONLY);
                                        p.sendSystemMessage(Component.literal("★ Granted Gadget: " + gt.displayName + " [" + gt.region + "]")
                                                .withStyle(s -> s.withColor(gt.accentRgb)));
                                        return 1;
                                    })))
                    .then(Commands.literal("maxall")
                            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                            .executes(ctx -> executeMaxAll(ctx.getSource().getPlayerOrException())))
            );

            // Top-level convenient /maxall alias!
            dispatcher.register(Commands.literal("maxall")
                    .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                    .executes(ctx -> executeMaxAll(ctx.getSource().getPlayerOrException())));
        });
    }

    private static int executeMaxAll(ServerPlayer p) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(p);
        int maxed = MaxAllLoadoutBuilder.applyMaxAll(data, RNG);
        PartyManager.applyActiveCharacterStatsToPlayer(p, data, data.getActiveCharacter());
        PartyManager.enforceHotbarSlots(p);
        PartyManager.syncToClient(p);
        p.sendSystemMessage(Component.literal("★ MAXALL COMPLETE! All " + maxed
                + " characters set to Lv.100, C6, Talents 10/10/10, equipped with Lv.90 R5 Signature Weapons & 5★ Lv.20 Best-in-Slot Artifacts (plus Max Statue Resonance Lv.10)!")
                .withStyle(s -> s.withColor(0xFFD740)));
        return 1;
    }
}
