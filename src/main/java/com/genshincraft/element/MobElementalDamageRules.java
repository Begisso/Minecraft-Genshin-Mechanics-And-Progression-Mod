package com.genshincraft.element;

import com.genshincraft.entity.ElementalSlimeAccess;
import com.genshincraft.entity.ReplicaEntity;
import com.genshincraft.entity.TrainingDummyEntity;
import com.genshincraft.item.ElementalShieldItem;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Endermite;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.Zoglin;
import net.minecraft.world.entity.monster.breeze.Breeze;
import net.minecraft.world.entity.monster.creaking.Creaking;
import net.minecraft.world.entity.monster.cubemob.MagmaCube;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.illager.Evoker;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.monster.illager.Vindicator;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.skeleton.Bogged;
import net.minecraft.world.entity.monster.skeleton.Parched;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.monster.skeleton.Stray;
import net.minecraft.world.entity.monster.skeleton.WitherSkeleton;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.monster.zombie.Drowned;
import net.minecraft.world.entity.monster.zombie.Frostbite;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.EvokerFangs;

/**
 * Authoritative Minecraft 26.4.1 mob elemental damage & innate aura classification:
 * - Abyss: Ender Dragon, Enderman, Warden, Endermite, Evoker (and Witch magic)
 * - Direct Wither Reaction (Abyss+Dendro): Wither Boss, Wither Skeleton
 * - Direct Overload Reaction: Creeper
 * - Photo: Stray, Shulker, Guardian / Elder Guardian beam (innate Photo aura; Phantom deals Photo on dive without innate Photo aura!)
 * - Hydro: Guardian / Elder Guardian spikes (Thorns), Drowned, Replica clones
 * - Pyro: Ghast, Blaze, Magma Cube
 * - Cryo: Frostbite, Snow Golem
 * - Geo: Husk, Parched
 * - Dendro: Creaking
 * - Anemo: Breeze
 * - All 9 Elements: Elemental Slimes (drop normal Slimeballs)
 * - Physical: Skeleton, normal Zombies, Vex, Hoglin, Silverfish, Ravager, Pillager, Vindicator, all Piglins, Zoglin, Bogged
 */
public final class MobElementalDamageRules {
    public enum AttackKind {
        STANDARD,
        WITHER_REACTION,   // Wither Boss & Wither Skeleton deal Wither reaction directly!
        OVERLOAD_REACTION  // Creeper deals Overload reaction directly!
    }

    public record MobAttackProfile(Element element, AttackKind kind) {}

    private MobElementalDamageRules() {}

    /** Pure class-name lookup so JUnit tests can verify every single mob's damage type without booting a world! */
    public static MobAttackProfile classifyByMobKey(String mobKey, boolean isThornsDamage) {
        if (mobKey == null || mobKey.isEmpty()) return new MobAttackProfile(Element.PHYSICAL, AttackKind.STANDARD);
        return switch (mobKey.toLowerCase()) {
            case "ender_dragon", "enderman", "warden", "endermite", "evoker", "evoker_fangs", "witch" ->
                    new MobAttackProfile(Element.ABYSS, AttackKind.STANDARD);
            case "wither", "wither_skeleton" ->
                    new MobAttackProfile(Element.ABYSS, AttackKind.WITHER_REACTION);
            case "creeper" ->
                    new MobAttackProfile(Element.PYRO, AttackKind.OVERLOAD_REACTION);
            case "husk", "parched" ->
                    new MobAttackProfile(Element.GEO, AttackKind.STANDARD);
            case "stray", "shulker", "phantom" ->
                    new MobAttackProfile(Element.PHOTO, AttackKind.STANDARD);
            case "guardian", "elder_guardian" ->
                    new MobAttackProfile(isThornsDamage ? Element.HYDRO : Element.PHOTO, AttackKind.STANDARD);
            case "ghast", "blaze", "magma_cube" ->
                    new MobAttackProfile(Element.PYRO, AttackKind.STANDARD);
            case "creaking" ->
                    new MobAttackProfile(Element.DENDRO, AttackKind.STANDARD);
            case "breeze" ->
                    new MobAttackProfile(Element.ANEMO, AttackKind.STANDARD);
            case "frostbite", "snow_golem" ->
                    new MobAttackProfile(Element.CRYO, AttackKind.STANDARD);
            case "drowned", "replica" ->
                    new MobAttackProfile(Element.HYDRO, AttackKind.STANDARD);
            // Explicitly Physical mobs
            case "skeleton", "zombie", "zombie_villager", "zombified_piglin",
                 "vex", "hoglin", "silverfish", "ravager", "pillager", "vindicator",
                 "piglin", "piglin_brute", "zoglin", "bogged" ->
                    new MobAttackProfile(Element.PHYSICAL, AttackKind.STANDARD);
            default -> new MobAttackProfile(Element.PHYSICAL, AttackKind.STANDARD);
        };
    }

    /** Classifies the elemental damage profile of any live Minecraft DamageSource. */
    public static MobAttackProfile classifyDamageSource(DamageSource source) {
        if (source == null) return new MobAttackProfile(Element.PHYSICAL, AttackKind.STANDARD);

        // Environmental damage types first
        if (source.is(DamageTypes.ON_FIRE) || source.is(DamageTypes.IN_FIRE) || source.is(DamageTypes.LAVA)
                || source.is(DamageTypes.HOT_FLOOR) || source.is(DamageTypes.FIREBALL)
                || source.is(DamageTypes.UNATTRIBUTED_FIREBALL)) {
            return new MobAttackProfile(Element.PYRO, AttackKind.STANDARD);
        }
        if (source.is(DamageTypes.FREEZE)) return new MobAttackProfile(Element.CRYO, AttackKind.STANDARD);
        if (source.is(DamageTypes.LIGHTNING_BOLT)) return new MobAttackProfile(Element.ELECTRO, AttackKind.STANDARD);
        if (source.is(DamageTypes.DROWN)) return new MobAttackProfile(Element.HYDRO, AttackKind.STANDARD);
        if (source.is(DamageTypes.WIND_CHARGE)) return new MobAttackProfile(Element.ANEMO, AttackKind.STANDARD);
        if (source.is(DamageTypes.SWEET_BERRY_BUSH) || source.is(DamageTypes.CACTUS)) {
            return new MobAttackProfile(Element.DENDRO, AttackKind.STANDARD);
        }
        if (source.is(DamageTypes.FALLING_ANVIL) || source.is(DamageTypes.FALLING_STALACTITE)) {
            return new MobAttackProfile(Element.GEO, AttackKind.STANDARD);
        }
        if (source.is(DamageTypes.WITHER) || source.is(DamageTypes.WITHER_SKULL)) {
            return new MobAttackProfile(Element.ABYSS, AttackKind.WITHER_REACTION);
        }
        if (source.is(DamageTypes.SONIC_BOOM) || source.is(DamageTypes.DRAGON_BREATH)) {
            return new MobAttackProfile(Element.ABYSS, AttackKind.STANDARD);
        }

        Entity direct = source.getDirectEntity();
        Entity attacker = source.getEntity();
        if (direct instanceof EvokerFangs) {
            return new MobAttackProfile(Element.ABYSS, AttackKind.STANDARD);
        }
        if (attacker == null) attacker = direct;
        if (attacker == null) return new MobAttackProfile(Element.PHYSICAL, AttackKind.STANDARD);

        // Mob carrying one of the 7 Elemental Shields overrides generic melee element (except bosses/special reactions)
        if (attacker instanceof LivingEntity le && !(le instanceof Player)
                && !(le instanceof WitherBoss) && !(le instanceof WitherSkeleton) && !(le instanceof Creeper)) {
            Element shieldEl = ElementalShieldItem.elementOf(le.getItemBySlot(EquipmentSlot.OFFHAND));
            if (shieldEl == null) shieldEl = ElementalShieldItem.elementOf(le.getItemBySlot(EquipmentSlot.MAINHAND));
            if (shieldEl != null) {
                return new MobAttackProfile(shieldEl, AttackKind.STANDARD);
            }
        }

        // Exact mob classification matching the full user table!
        if (attacker instanceof WitherBoss || attacker instanceof WitherSkeleton) {
            return new MobAttackProfile(Element.ABYSS, AttackKind.WITHER_REACTION);
        }
        if (attacker instanceof Creeper) {
            return new MobAttackProfile(Element.PYRO, AttackKind.OVERLOAD_REACTION);
        }
        if (attacker instanceof EnderDragon || attacker instanceof Enderman
                || attacker instanceof Warden || attacker instanceof Endermite
                || attacker instanceof Evoker || attacker instanceof Witch) {
            return new MobAttackProfile(Element.ABYSS, AttackKind.STANDARD);
        }
        if (attacker instanceof Guardian || attacker instanceof ElderGuardian) {
            boolean spikes = source.is(DamageTypes.THORNS);
            return new MobAttackProfile(spikes ? Element.HYDRO : Element.PHOTO, AttackKind.STANDARD);
        }
        if (attacker instanceof Stray || attacker instanceof Shulker || attacker instanceof Phantom) {
            return new MobAttackProfile(Element.PHOTO, AttackKind.STANDARD);
        }
        if (attacker instanceof Ghast || attacker instanceof Blaze || attacker instanceof MagmaCube) {
            return new MobAttackProfile(Element.PYRO, AttackKind.STANDARD);
        }
        if (attacker instanceof Husk || attacker instanceof Parched) {
            return new MobAttackProfile(Element.GEO, AttackKind.STANDARD);
        }
        if (attacker instanceof Creaking) {
            return new MobAttackProfile(Element.DENDRO, AttackKind.STANDARD);
        }
        if (attacker instanceof Breeze) {
            return new MobAttackProfile(Element.ANEMO, AttackKind.STANDARD);
        }
        if (attacker instanceof Frostbite || attacker instanceof SnowGolem) {
            return new MobAttackProfile(Element.CRYO, AttackKind.STANDARD);
        }
        if (attacker instanceof Drowned || attacker instanceof ReplicaEntity) {
            return new MobAttackProfile(Element.HYDRO, AttackKind.STANDARD);
        }
        if (attacker instanceof Slime slime && slime instanceof ElementalSlimeAccess acc) {
            return new MobAttackProfile(acc.genshincraft$getSlimeElement(), AttackKind.STANDARD);
        }
        // Explicitly Physical mobs: Skeleton, normal Zombies, Vex, Hoglin, Silverfish, Ravager, Pillager, Vindicator, all Piglins, Zoglin, Bogged
        if (attacker instanceof Skeleton || attacker instanceof Bogged
                || attacker instanceof Vex || attacker instanceof Hoglin
                || attacker instanceof Silverfish || attacker instanceof Ravager
                || attacker instanceof Pillager || attacker instanceof Vindicator
                || attacker instanceof AbstractPiglin || attacker instanceof Zoglin
                || attacker instanceof Zombie) {
            return new MobAttackProfile(Element.PHYSICAL, AttackKind.STANDARD);
        }
        return new MobAttackProfile(Element.PHYSICAL, AttackKind.STANDARD);
    }

    /** Returns the innate elemental aura carried passively by elemental mobs (including Photo-elemental mobs, Infused Dummies & Slimes!). */
    public static Element innateAuraOf(LivingEntity entity) {
        if (entity == null) return null;
        if (entity instanceof TrainingDummyEntity dummy) {
            return dummy.getInfusedElement();
        }
        if (entity instanceof ReplicaEntity) return Element.HYDRO;
        if (entity instanceof MagmaCube || entity instanceof Blaze) return Element.PYRO;
        if (entity instanceof Slime slime && slime instanceof ElementalSlimeAccess acc) {
            return acc.genshincraft$getSlimeElement();
        }
        // Photo-elemental enemies with innate Photo aura (Phantoms do NOT carry an innate Photo aura!)
        if (entity instanceof Stray || entity instanceof Shulker
                || entity instanceof Guardian || entity instanceof ElderGuardian) {
            return Element.PHOTO;
        }
        // Abyss-elemental enemies (Ender Dragon and Enderman deal Abyss damage on attack, but do NOT carry a permanent Abyss aura!)
        if (entity instanceof Warden || entity instanceof Endermite) {
            return Element.ABYSS;
        }
        if (entity instanceof Frostbite || entity instanceof SnowGolem) return Element.CRYO;
        if (entity instanceof Drowned) return Element.HYDRO;
        if (entity instanceof Creaking) return Element.DENDRO;
        return null;
    }
}
