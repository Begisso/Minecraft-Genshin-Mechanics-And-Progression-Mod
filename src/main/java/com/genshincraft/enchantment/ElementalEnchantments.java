package com.genshincraft.enchantment;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.element.ReactionCalculator;
import com.genshincraft.network.GenshinNetworking;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Runtime handlers & constants for GenshinCraft's 25 Elemental Enchantments:
 * - 8 Melee Aspect Enchantments (Cryo, Hydro, Abyssal, Photo, Dendro, Geo, Electro, Anemo Aspect)
 *   — mutually exclusive with each other and vanilla Fire Aspect!
 * - 8 Bow Arrow Enchantments (Cryo, Hydro, Abyssal, Photo, Dendro, Geo, Electro, Anemo Arrow)
 *   — mutually exclusive with each other and vanilla Flame!
 * - 9 Armor Elemental Thorns Enchantments (Pyro, Hydro, Cryo, Electro, Anemo, Geo, Dendro, Photo, Abyssal Thorns)
 *   — mutually exclusive per armor piece with each other and vanilla Thorns!
 */
public final class ElementalEnchantments {
    private static final ThreadLocal<Boolean> IN_ENCHANT_HIT = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final ThreadLocal<Boolean> IN_THORNS_RETALIATION = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final Map<Long, Long> THORNS_PAIR_ICD = new ConcurrentHashMap<>();
    private static final long THORNS_ICD_TICKS = 10L;
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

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

    public static final List<String> ALL_THORNS_IDS = List.of(
            "pyro_thorns", "hydro_thorns", "cryo_thorns", "electro_thorns",
            "anemo_thorns", "geo_thorns", "dendro_thorns", "photo_thorns", "abyssal_thorns"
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

    public static final ResourceKey<Enchantment> PYRO_THORNS = key("pyro_thorns");
    public static final ResourceKey<Enchantment> HYDRO_THORNS = key("hydro_thorns");
    public static final ResourceKey<Enchantment> CRYO_THORNS = key("cryo_thorns");
    public static final ResourceKey<Enchantment> ELECTRO_THORNS = key("electro_thorns");
    public static final ResourceKey<Enchantment> ANEMO_THORNS = key("anemo_thorns");
    public static final ResourceKey<Enchantment> GEO_THORNS = key("geo_thorns");
    public static final ResourceKey<Enchantment> DENDRO_THORNS = key("dendro_thorns");
    public static final ResourceKey<Enchantment> PHOTO_THORNS = key("photo_thorns");
    public static final ResourceKey<Enchantment> ABYSSAL_THORNS = key("abyssal_thorns");

    private static ResourceKey<Enchantment> key(String path) {
        return ResourceKey.create(Registries.ENCHANTMENT, Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, path));
    }

    /** Maps an enchantment path (e.g. "cryo_aspect", "abyssal_arrow") to its Genshin Element (or null). */
    public static Element elementForEnchantmentPath(String path, boolean expectAspect) {
        if (path == null || path.isEmpty()) return null;
        String suffix = expectAspect ? "_aspect" : "_arrow";
        if (!path.endsWith(suffix)) return null;
        String prefix = path.substring(0, path.length() - suffix.length());
        return elementForPrefix(prefix, false);
    }

    /** Maps an Elemental Thorns enchantment path (e.g. "pyro_thorns", "abyssal_thorns") to its Genshin Element (or null). */
    public static Element elementForThornsPath(String path) {
        if (path == null || !path.endsWith("_thorns")) return null;
        String prefix = path.substring(0, path.length() - "_thorns".length());
        return elementForPrefix(prefix, true);
    }

    private static Element elementForPrefix(String prefix, boolean allowPyro) {
        return switch (prefix) {
            case "pyro" -> allowPyro ? Element.PYRO : null;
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

    /** Exact vanilla Thorns proc probability curve per armor piece (Lv.1 = 15%, Lv.2 = 30%, Lv.3 = 45%). */
    public static double thornsProcChance(int level) {
        return Math.min(1.0, Math.max(0, level) * 0.15);
    }

    /** Base Elemental Thorns retaliation damage before elemental reactions (Lv.1 = 2.25, Lv.2 = 3.5, Lv.3 = 4.75). */
    public static float thornsBaseDamage(int level) {
        int lv = Math.max(1, level);
        return 1.0f + lv * 1.25f;
    }

    /** Detects any Elemental Thorns enchantment on a single armor piece. */
    public static AspectRoll detectArmorThorns(ItemStack armorPiece) {
        if (armorPiece == null || armorPiece.isEmpty()) return null;
        ItemEnchantments ench = armorPiece.getEnchantments();
        if (ench == null || ench.isEmpty()) return null;
        for (var entry : ench.entrySet()) {
            Holder<Enchantment> holder = entry.getKey();
            int level = entry.getIntValue();
            if (level <= 0) continue;
            var optKey = holder.unwrapKey();
            if (optKey.isEmpty()) continue;
            Identifier id = optKey.get().identifier();
            if (GenshinCraftMod.MOD_ID.equals(id.getNamespace())) {
                Element el = elementForThornsPath(id.getPath());
                if (el != null) {
                    return new AspectRoll(el, level);
                }
            }
        }
        return null;
    }

    /**
     * Retaliates against a living attacker whenever the wearer of Elemental Thorns armor is struck
     * (works even while protected by a Genshin shield!). Each enchanted armor piece rolls independently,
     * allowing mixed pieces (e.g. Hydro + Pyro Thorns) to trigger Elemental Reactions on the attacker!
     */
    public static void processElementalThornsRetaliation(ServerLevel world, LivingEntity victim, DamageSource source) {
        if (world == null || victim == null || source == null) return;
        if (Boolean.TRUE.equals(IN_THORNS_RETALIATION.get()) || ElementalCombatEngine.isInternalGenshinDamage()) return;
        if (source.is(DamageTypes.THORNS) || source.is(DamageTypes.FELL_OUT_OF_WORLD) || source.is(DamageTypes.GENERIC_KILL)) return;
        if (!(source.getEntity() instanceof LivingEntity attacker)) return;
        if (attacker == victim || !attacker.isAlive() || attacker.isRemoved()) return;

        long now = world.getGameTime();
        long pairKey = (((long) victim.getId()) << 32) ^ (attacker.getId() & 0xFFFFFFFFL);
        Long prev = THORNS_PAIR_ICD.get(pairKey);
        if (prev != null && now - prev < THORNS_ICD_TICKS) return;
        if (THORNS_PAIR_ICD.size() > 512) {
            THORNS_PAIR_ICD.entrySet().removeIf(e -> now - e.getValue() > 200L);
        }

        boolean anyProcced = false;
        IN_THORNS_RETALIATION.set(Boolean.TRUE);
        try {
            int srcLevel = resolveSourceLevel(victim);
            ServerPlayer spVictim = victim instanceof ServerPlayer p ? p : null;
            for (EquipmentSlot slot : ARMOR_SLOTS) {
                if (!attacker.isAlive()) break;
                ItemStack piece = victim.getItemBySlot(slot);
                AspectRoll roll = detectArmorThorns(piece);
                if (roll == null) continue;
                if (victim.getRandom().nextDouble() >= thornsProcChance(roll.level())) continue;

                anyProcced = true;
                piece.hurtAndBreak(2, victim, slot);

                Element el = roll.element();
                float gauge = roll.level() >= 3 ? 2.0f : 1.0f;
                ReactionCalculator.ApplicationResult res = ElementalCombatEngine.applyExternalElement(
                        world, attacker, victim, el, gauge, srcLevel, null);

                if (el == Element.ABYSS || el == Element.ELECTRO) {
                    com.genshincraft.world.SandstormAndRimegrassManager.tryPairAbsorbEntities(
                            world, victim, attacker, srcLevel, 0.0, 0.0);
                }
                if (el == Element.PYRO || el == Element.ELECTRO) {
                    ElementalCombatEngine.triggerNearbyDendroCores(world, spVictim, attacker.position(), el, 3.8, srcLevel, 0.0, 0.0);
                } else if (el == Element.GEO) {
                    ElementalCombatEngine.triggerSolidifyOnNearbyBlooms(world, spVictim, attacker.position(), 3.8, srcLevel, 0.0, 0.0);
                } else if (el == Element.CRYO) {
                    ElementalCombatEngine.freezeWaterLayerAround(world, attacker.getX(), attacker.getY(), attacker.getZ(), 2);
                }
                ElementalCombatEngine.spawnElementParticles(world,
                        attacker.getX(), attacker.getY() + attacker.getBbHeight() * 0.55, attacker.getZ(), el, 10);

                var atkAura = com.genshincraft.data.GenshinAttachments.getAuraIfPresent(attacker);
                if (atkAura != null && atkAura.isLuminescent()) {
                    continue;
                }

                float dmg = thornsBaseDamage(roll.level());
                if (res != null) {
                    double add = res.totalAdditiveBonus();
                    if (add > 0.0) dmg += (float) add;
                    double amp = res.totalAmplifyingMultiplier();
                    if (amp > 1.0) dmg *= (float) amp;
                }
                attacker.hurtServer(world, world.damageSources().thorns(victim), dmg);
                GenshinNetworking.broadcastPopup(world,
                        attacker.getX(), attacker.getY() + attacker.getBbHeight() + 0.45, attacker.getZ(),
                        String.format("✦ %.1f", dmg), el.argbColor(), dmg > thornsBaseDamage(roll.level()) * 1.4f, false);
            }
            if (anyProcced) {
                THORNS_PAIR_ICD.put(pairKey, now);
                world.playSound(null, victim.getX(), victim.getY() + 1.0, victim.getZ(),
                        SoundEvents.THORNS_HIT, SoundSource.PLAYERS, 0.85f, 1.15f);
            }
        } finally {
            IN_THORNS_RETALIATION.set(Boolean.FALSE);
        }
    }

    /** Detects any Elemental Aspect enchantment on a melee weapon (including vanilla Fire Aspect -> PYRO). */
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
            if (GenshinCraftMod.MOD_ID.equals(id.getNamespace())) {
                Element el = elementForEnchantmentPath(id.getPath(), true);
                if (el != null) {
                    return new AspectRoll(el, level);
                }
            } else if ("minecraft".equals(id.getNamespace()) && "fire_aspect".equals(id.getPath())) {
                return new AspectRoll(Element.PYRO, level);
            }
        }
        return null;
    }

    /** Detects any Elemental Arrow enchantment on a Bow (including vanilla Flame -> PYRO). */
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
            if (GenshinCraftMod.MOD_ID.equals(id.getNamespace())) {
                Element el = elementForEnchantmentPath(id.getPath(), false);
                if (el != null) {
                    return el;
                }
            } else if ("minecraft".equals(id.getNamespace()) && "flame".equals(id.getPath())) {
                return Element.PYRO;
            }
        }
        return null;
    }

    /**
     * Resolves an arrow's Genshin Element from either its tagged mixin field OR its originating Bow ItemStack
     * (guaranteed to work even after chunk reload, crossbow firing, or custom entity hurtServer overrides!).
     */
    public static Element resolveArrowElement(AbstractArrow arrow) {
        if (arrow == null) return null;
        if (arrow instanceof ElementalArrowAccess acc) {
            Element tagged = acc.genshincraft$getArrowElement();
            if (tagged != null) return tagged;
        }
        ItemStack weapon = arrow.getWeaponItem();
        if (weapon != null && !weapon.isEmpty()) {
            Element fromWeapon = detectBowArrowElement(weapon);
            if (fromWeapon != null) {
                if (arrow instanceof ElementalArrowAccess acc) {
                    acc.genshincraft$setArrowElement(fromWeapon);
                }
                return fromWeapon;
            }
        }
        return null;
    }

    /**
     * Unified combat hook for BOTH regular LivingEntities (via LivingEntityMixin) AND TrainingDummyEntity!
     * Applies melee Elemental Aspect enchantments and bow Elemental Arrow enchantments, triggers all
     * reactions (including Amplifying Vaporize/Melt and Additive Aggravate/Spread), updates damage,
     * freezes water for Cryo, and shows crisp elemental damage popups.
     */
    public static float processEnchantedDamageHit(ServerLevel world, DamageSource source, LivingEntity target, float amount) {
        if (world == null || source == null || target == null || !target.isAlive() || amount <= 0f) return amount;
        // Never recurse or hijack internal Genshin/reaction damage (prevents StackOverflowError on Overloaded/etc.!)
        if (ElementalCombatEngine.isInternalGenshinDamage() || Boolean.TRUE.equals(IN_ENCHANT_HIT.get())) {
            return amount;
        }
        IN_ENCHANT_HIT.set(Boolean.TRUE);
        try {
            // 1. Bow / Arrow Elemental Enchantments (Cryo/Hydro/Abyssal/Photo/Dendro/Geo/Electro/Anemo Arrow + Flame)
            if (source.getDirectEntity() instanceof AbstractArrow arrow) {
                Element el = resolveArrowElement(arrow);
                if (el != null && el != Element.PHYSICAL) {
                    return applyArrowHitElement(world, arrow, target, el, amount);
                }
            }

            // 2. Direct Melee Aspect Enchantments (Cryo/Hydro/Abyssal/Photo/Dendro/Geo/Electro/Anemo Aspect + Fire Aspect)
            if (source.isDirect() && source.getEntity() instanceof LivingEntity attacker
                    && !(attacker instanceof com.genshincraft.entity.ReplicaEntity)) {
                AspectRoll roll = detectMeleeAspect(attacker.getMainHandItem());
                if (roll != null) {
                    return applyAspectMeleeHit(world, attacker, target, roll, amount);
                }
            }
            return amount;
        } finally {
            IN_ENCHANT_HIT.set(Boolean.FALSE);
        }
    }

    /** Backwards-compatible helper applying Aspect elemental gauge/reactions without altering caller damage. */
    public static void applyAspectMeleeHit(ServerLevel world, LivingEntity attacker, LivingEntity target, ItemStack weapon) {
        AspectRoll roll = detectMeleeAspect(weapon);
        if (roll != null) {
            applyAspectMeleeHit(world, attacker, target, roll, 0.0f);
        }
    }

    public static float applyAspectMeleeHit(ServerLevel world, LivingEntity attacker, LivingEntity target, AspectRoll roll, float baseAmount) {
        if (world == null || attacker == null || target == null || !target.isAlive() || roll == null) return baseAmount;
        Element el = roll.element();
        float gauge = roll.level() >= 2 ? 2.0f : 1.0f;
        int srcLevel = resolveSourceLevel(attacker);
        // Zero hidden 2.5s cooldown on Aspect melee strikes so every enchanted swing works cleanly on mobs & dummies!
        ReactionCalculator.ApplicationResult res = ElementalCombatEngine.applyExternalElement(
                world, target, attacker, el, gauge, srcLevel, null);
        return finalizeEnchantedHit(world, attacker, target, el, roll.level(), srcLevel, res, baseAmount, true);
    }

    /** Backwards-compatible helper applying Arrow elemental gauge/reactions without altering caller damage. */
    public static void applyArrowHitElement(ServerLevel world, AbstractArrow arrow, LivingEntity target, Element el) {
        applyArrowHitElement(world, arrow, target, el, 0.0f);
    }

    public static float applyArrowHitElement(ServerLevel world, AbstractArrow arrow, LivingEntity target, Element el, float baseAmount) {
        if (world == null || arrow == null || target == null || !target.isAlive() || el == null || el == Element.PHYSICAL) return baseAmount;
        // Deduplicate per arrow + target so hurtServer + onHitEntity fallback NEVER double-triggers particles/cores/auras!
        if (arrow instanceof ElementalArrowAccess acc && !acc.genshincraft$markTargetHitHandled(target.getId())) {
            return baseAmount;
        }
        LivingEntity owner = arrow.getOwner() instanceof LivingEntity le ? le : null;
        int srcLevel = resolveSourceLevel(owner);
        ReactionCalculator.ApplicationResult res = ElementalCombatEngine.applyExternalElement(
                world, target, owner, el, 1.0f, srcLevel, null);
        return finalizeEnchantedHit(world, owner, target, el, 1, srcLevel, res, baseAmount, false);
    }

    private static int resolveSourceLevel(LivingEntity attacker) {
        if (attacker instanceof ServerPlayer sp) {
            var active = com.genshincraft.data.GenshinAttachments.getPlayerData(sp).getActiveCharacter();
            if (active != null) return Math.max(1, active.level);
        }
        return attacker != null ? ElementalCombatEngine.estimateMobLevel(attacker) : 40;
    }

    private static float finalizeEnchantedHit(ServerLevel world, LivingEntity attacker, LivingEntity target,
                                              Element el, int enchLevel, int srcLevel,
                                              ReactionCalculator.ApplicationResult res, float baseAmount, boolean isMelee) {
        ServerPlayer sp = attacker instanceof ServerPlayer p ? p : null;
        if (el == Element.ABYSS || el == Element.ELECTRO) {
            com.genshincraft.world.SandstormAndRimegrassManager.tryPairAbsorbEntities(
                    world, attacker, target, srcLevel, 0.0, 0.0);
        }
        if (el == Element.PYRO || el == Element.ELECTRO) {
            ElementalCombatEngine.triggerNearbyDendroCores(world, sp, target.position(), el, 3.8, srcLevel, 0.0, 0.0);
        } else if (el == Element.GEO) {
            ElementalCombatEngine.triggerSolidifyOnNearbyBlooms(world, sp, target.position(), 3.8, srcLevel, 0.0, 0.0);
        }
        if (el == Element.CRYO) {
            ElementalCombatEngine.freezeWaterLayerAround(world, target.getX(), target.getY(), target.getZ(), enchLevel >= 2 ? 3 : 2);
            if (isMelee && attacker != null) {
                ElementalCombatEngine.freezeWaterLayerAround(world, attacker.getX(), attacker.getY(), attacker.getZ(), 1);
            }
        }
        ElementalCombatEngine.spawnElementParticles(world, target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(), el, isMelee ? 8 : 10);

        // Apply Aspect/Arrow elemental bonus damage + Amplifying (Vaporize/Melt) & Additive (Aggravate/Spread) scaling!
        var targetAura = com.genshincraft.data.GenshinAttachments.getAuraIfPresent(target);
        if (targetAura != null && targetAura.isLuminescent()) {
            if (res == null || res.reactions().isEmpty()) {
                GenshinNetworking.broadcastPopup(world,
                        target.getX(), target.getY() + target.getBbHeight() + 0.55, target.getZ(),
                        "✧ LUMINESCENT", com.genshincraft.element.ReactionType.LUMINESCENCE.argbColor(), false, true);
            }
            return 0f;
        }
        float modified = baseAmount;
        if (baseAmount > 0f) {
            // Subtle elemental infusion bonus per enchantment level (+15% for Lv.1, +30% for Lv.2)
            modified += baseAmount * (0.15f * Math.max(1, enchLevel));
            if (res != null) {
                double add = res.totalAdditiveBonus();
                if (add > 0.0) modified += (float) add;
                double amp = res.totalAmplifyingMultiplier();
                if (amp > 1.0) modified *= (float) amp;
            }
            GenshinNetworking.broadcastPopup(world,
                    target.getX(), target.getY() + target.getBbHeight() + 0.45, target.getZ(),
                    String.format("%.1f", modified), el.argbColor(), modified > baseAmount * 1.45f, false);
        }
        return modified;
    }
}
