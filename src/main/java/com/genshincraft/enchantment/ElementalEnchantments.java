package com.genshincraft.enchantment;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.List;

/**
 * Runtime handlers & constants for GenshinCraft's 16 Elemental Enchantments:
 * - 8 Melee Aspect Enchantments (Cryo, Hydro, Abyssal, Photo, Dendro, Geo, Electro, Anemo Aspect)
 *   — mutually exclusive with each other and vanilla Fire Aspect!
 * - 8 Bow Arrow Enchantments (Cryo, Hydro, Abyssal, Photo, Dendro, Geo, Electro, Anemo Arrow)
 *   — mutually exclusive with each other and vanilla Flame!
 */
public final class ElementalEnchantments {
    private ElementalEnchantments() {}

    public record AspectRoll(Element element, int level) {}

    public static final List<String> ALL_ASPECT_IDS = List.of(
            "cryo_aspect", "hydro_aspect", "abyssal_aspect", "photo_aspect",
            "dendro_aspect", "geo_aspect", "electro_aspect", "anemo_aspect"
    );

    public static final List<String> ALL_ARROW_IDS = List.of(
            "cryo_arrow", "hydro_arrow", "abyssal_arrow", "photo_arrow",
            "dendro_arrow", "geo_arrow", "electro_arrow", "anemo_arrow"
    );

    public static final ResourceKey<Enchantment> CRYO_ASPECT = key("cryo_aspect");
    public static final ResourceKey<Enchantment> HYDRO_ASPECT = key("hydro_aspect");
    public static final ResourceKey<Enchantment> ABYSSAL_ASPECT = key("abyssal_aspect");
    public static final ResourceKey<Enchantment> PHOTO_ASPECT = key("photo_aspect");
    public static final ResourceKey<Enchantment> DENDRO_ASPECT = key("dendro_aspect");
    public static final ResourceKey<Enchantment> GEO_ASPECT = key("geo_aspect");
    public static final ResourceKey<Enchantment> ELECTRO_ASPECT = key("electro_aspect");
    public static final ResourceKey<Enchantment> ANEMO_ASPECT = key("anemo_aspect");

    public static final ResourceKey<Enchantment> CRYO_ARROW = key("cryo_arrow");
    public static final ResourceKey<Enchantment> HYDRO_ARROW = key("hydro_arrow");
    public static final ResourceKey<Enchantment> ABYSSAL_ARROW = key("abyssal_arrow");
    public static final ResourceKey<Enchantment> PHOTO_ARROW = key("photo_arrow");
    public static final ResourceKey<Enchantment> DENDRO_ARROW = key("dendro_arrow");
    public static final ResourceKey<Enchantment> GEO_ARROW = key("geo_arrow");
    public static final ResourceKey<Enchantment> ELECTRO_ARROW = key("electro_arrow");
    public static final ResourceKey<Enchantment> ANEMO_ARROW = key("anemo_arrow");

    private static ResourceKey<Enchantment> key(String path) {
        return ResourceKey.create(Registries.ENCHANTMENT, Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, path));
    }

    /** Maps an enchantment path (e.g. "cryo_aspect", "abyssal_arrow") to its Genshin Element (or null). */
    public static Element elementForEnchantmentPath(String path, boolean expectAspect) {
        if (path == null || path.isEmpty()) return null;
        String suffix = expectAspect ? "_aspect" : "_arrow";
        if (!path.endsWith(suffix)) return null;
        String prefix = path.substring(0, path.length() - suffix.length());
        return switch (prefix) {
            case "cryo" -> Element.CRYO;
            case "hydro" -> Element.HYDRO;
            case "abyssal" -> Element.ABYSS;
            case "photo" -> Element.PHOTO;
            case "dendro" -> Element.DENDRO;
            case "geo" -> Element.GEO;
            case "electro" -> Element.ELECTRO;
            case "anemo" -> Element.ANEMO;
            default -> null;
        };
    }

    /** Detects any Elemental Aspect enchantment on a melee weapon (returns Element + level, or null). */
    public static AspectRoll detectMeleeAspect(ItemStack weapon) {
        if (weapon == null || weapon.isEmpty()) return null;
        ItemEnchantments ench = weapon.getEnchantments();
        if (ench == null || ench.isEmpty()) return null;
        for (var entry : ench.entrySet()) {
            Holder<Enchantment> holder = entry.getKey();
            int level = entry.getIntValue();
            if (level <= 0) continue;
            var optKey = holder.unwrapKey();
            if (optKey.isEmpty()) continue;
            Identifier id = optKey.get().identifier();
            if (!GenshinCraftMod.MOD_ID.equals(id.getNamespace())) continue;
            Element el = elementForEnchantmentPath(id.getPath(), true);
            if (el != null) {
                return new AspectRoll(el, level);
            }
        }
        return null;
    }

    /** Detects any Elemental Arrow enchantment on a Bow (returns Element, or null). */
    public static Element detectBowArrowElement(ItemStack bow) {
        if (bow == null || bow.isEmpty()) return null;
        ItemEnchantments ench = bow.getEnchantments();
        if (ench == null || ench.isEmpty()) return null;
        for (var entry : ench.entrySet()) {
            Holder<Enchantment> holder = entry.getKey();
            if (entry.getIntValue() <= 0) continue;
            var optKey = holder.unwrapKey();
            if (optKey.isEmpty()) continue;
            Identifier id = optKey.get().identifier();
            if (!GenshinCraftMod.MOD_ID.equals(id.getNamespace())) continue;
            Element el = elementForEnchantmentPath(id.getPath(), false);
            if (el != null) {
                return el;
            }
        }
        return null;
    }

    /** Applies an Elemental Aspect enchantment's elemental gauge, particles & reactions on melee hit! */
    public static void applyAspectMeleeHit(ServerLevel world, LivingEntity attacker, LivingEntity target, ItemStack weapon) {
        if (world == null || attacker == null || target == null || !target.isAlive()) return;
        AspectRoll roll = detectMeleeAspect(weapon);
        if (roll == null) return;
        Element el = roll.element();
        float gauge = roll.level() >= 2 ? 2.0f : 1.0f;
        int srcLevel = (attacker instanceof ServerPlayer sp)
                ? com.genshincraft.data.GenshinAttachments.getPlayerData(sp).getActiveCharacter().level
                : ElementalCombatEngine.estimateMobLevel(attacker);
        String icdKey = "ench_aspect_" + el.id() + "_" + attacker.getId();
        ElementalCombatEngine.applyExternalElement(world, target, attacker, el, gauge, srcLevel, icdKey);
        if (el == Element.ABYSS || el == Element.ELECTRO) {
            ServerPlayer sp = attacker instanceof ServerPlayer p ? p : null;
            com.genshincraft.world.SandstormAndRimegrassManager.tryPairAbsorbEntities(
                    world, sp, target, srcLevel, 0.0, 0.0);
        }
        if (el == Element.CRYO) {
            ElementalCombatEngine.freezeWaterLayerAround(world, target.getX(), target.getY(), target.getZ(), roll.level() >= 2 ? 3 : 2);
            ElementalCombatEngine.freezeWaterLayerAround(world, attacker.getX(), attacker.getY(), attacker.getZ(), 1);
        }
        ElementalCombatEngine.spawnElementParticles(world, target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(), el, 8);
    }

    /** Applies an Elemental Arrow enchantment's elemental gauge, particles & reactions on arrow hit! */
    public static void applyArrowHitElement(ServerLevel world, AbstractArrow arrow, LivingEntity target, Element el) {
        if (world == null || arrow == null || target == null || !target.isAlive() || el == null || el == Element.PHYSICAL) return;
        LivingEntity owner = arrow.getOwner() instanceof LivingEntity le ? le : null;
        int srcLevel = (owner instanceof ServerPlayer sp)
                ? com.genshincraft.data.GenshinAttachments.getPlayerData(sp).getActiveCharacter().level
                : (owner != null ? ElementalCombatEngine.estimateMobLevel(owner) : 40);
        String icdKey = "ench_arrow_" + el.id() + "_" + arrow.getId();
        ElementalCombatEngine.applyExternalElement(world, target, owner, el, 1.0f, srcLevel, icdKey);
        if (el == Element.ABYSS || el == Element.ELECTRO) {
            ServerPlayer sp = owner instanceof ServerPlayer p ? p : null;
            com.genshincraft.world.SandstormAndRimegrassManager.tryPairAbsorbEntities(
                    world, sp, target, srcLevel, 0.0, 0.0);
        }
        if (el == Element.CRYO) {
            ElementalCombatEngine.freezeWaterLayerAround(world, target.getX(), target.getY(), target.getZ(), 2);
        }
        ElementalCombatEngine.spawnElementParticles(world, target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(), el, 10);
    }
}
