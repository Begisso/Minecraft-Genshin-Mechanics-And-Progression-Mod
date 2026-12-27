package com.genshincraft.sound;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.character.WeaponType;
import com.genshincraft.element.Element;
import com.genshincraft.element.ReactionType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Set;

/**
 * Pure default Minecraft {@link SoundEvents} audio router for GenshinCraft:
 * - Zero custom Genshin .ogg assets or sounds.json registrations.
 * - Preserves crisp, responsive vanilla Minecraft audio feedback for UI, weapons,
 *   elemental skills, bursts, reactions, shields, dashes, plunges, statues & world events.
 */
public final class GenshinSounds {
    private GenshinSounds() {}

    private static final EnumMap<Element, SoundEvent> ELEMENT_SKILL = new EnumMap<>(Element.class);
    private static final EnumMap<Element, SoundEvent> ELEMENT_BURST = new EnumMap<>(Element.class);
    private static boolean initialized = false;

    // === 1. MENU & UI SOUNDS (VANILLA MINECRAFT) ===
    public static SoundEvent UI_CLICK = SoundEvents.UI_BUTTON_CLICK.value();
    public static SoundEvent UI_CONFIRM = SoundEvents.EXPERIENCE_ORB_PICKUP;
    public static SoundEvent UI_TAB = SoundEvents.UI_BUTTON_CLICK.value();
    public static SoundEvent UI_ERROR = SoundEvents.VILLAGER_NO;
    public static SoundEvent UI_MENU_OPEN = SoundEvents.UI_BUTTON_CLICK.value();
    public static SoundEvent UI_MENU_CLOSE = SoundEvents.UI_BUTTON_CLICK.value();
    public static SoundEvent UI_CHAR_OPEN = SoundEvents.UI_BUTTON_CLICK.value();
    public static SoundEvent UI_CHAR_CLOSE = SoundEvents.UI_BUTTON_CLICK.value();
    public static SoundEvent UI_CHAR_SELECT = SoundEvents.UI_BUTTON_CLICK.value();
    public static SoundEvent UI_TEAM_ASSIGN = SoundEvents.EXPERIENCE_ORB_PICKUP;
    public static SoundEvent UI_WEAPON_EQUIP = SoundEvents.SMITHING_TABLE_USE;
    public static SoundEvent UI_ARTIFACT_EQUIP = SoundEvents.AMETHYST_BLOCK_CHIME;
    public static SoundEvent UI_TALENT_UPGRADE = SoundEvents.ENCHANTMENT_TABLE_USE;
    public static SoundEvent UI_LEVEL_UP = SoundEvents.PLAYER_LEVELUP;
    public static SoundEvent UI_ASCEND = SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value();
    public static SoundEvent UI_CONSTELLATION = SoundEvents.AMETHYST_BLOCK_CHIME;
    public static SoundEvent UI_WISH_OPEN = SoundEvents.UI_BUTTON_CLICK.value();
    public static SoundEvent UI_WISH_CLOSE = SoundEvents.UI_BUTTON_CLICK.value();
    public static SoundEvent UI_WISH_PULL_3 = SoundEvents.EXPERIENCE_ORB_PICKUP;
    public static SoundEvent UI_WISH_PULL_4 = SoundEvents.PLAYER_LEVELUP;
    public static SoundEvent UI_WISH_PULL_5 = SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value();
    public static SoundEvent UI_COOK_OPEN = SoundEvents.UI_BUTTON_CLICK.value();
    public static SoundEvent UI_COOK_CLOSE = SoundEvents.UI_BUTTON_CLICK.value();
    public static SoundEvent UI_COOK_FINISH = SoundEvents.EXPERIENCE_ORB_PICKUP;
    public static SoundEvent UI_FORGE = SoundEvents.ANVIL_USE;
    public static SoundEvent UI_STATUE_OPEN = SoundEvents.BEACON_POWER_SELECT;
    public static SoundEvent UI_STATUE_CLOSE = SoundEvents.UI_BUTTON_CLICK.value();
    public static SoundEvent UI_TELEPORT = SoundEvents.ENDERMAN_TELEPORT;

    // === 2. ELEMENTAL REACTIONS (SHORT, CRISP VANILLA MINECRAFT SFX — ALL <= ~1.0s!) ===
    public static SoundEvent REACTION_VAPORIZE = SoundEvents.FIRE_EXTINGUISH;
    public static SoundEvent REACTION_MELT = SoundEvents.FIRE_EXTINGUISH;
    public static SoundEvent REACTION_OVERLOADED = SoundEvents.FIREWORK_ROCKET_BLAST;
    public static SoundEvent REACTION_SUPERCONDUCT = SoundEvents.PLAYER_HURT_FREEZE;
    public static SoundEvent REACTION_ELECTRO_CHARGED = SoundEvents.TRIDENT_HIT;
    public static SoundEvent REACTION_SWIRL_PYRO = SoundEvents.BREEZE_SHOOT;
    public static SoundEvent REACTION_SWIRL_HYDRO = SoundEvents.BREEZE_SHOOT;
    public static SoundEvent REACTION_SWIRL_CRYO = SoundEvents.BREEZE_SHOOT;
    public static SoundEvent REACTION_SWIRL_ELECTRO = SoundEvents.BREEZE_SHOOT;
    public static SoundEvent REACTION_FROZEN = SoundEvents.PLAYER_HURT_FREEZE;
    public static SoundEvent REACTION_SHATTER = SoundEvents.SPLASH_POTION_BREAK;
    public static SoundEvent REACTION_BURNING = SoundEvents.FLINTANDSTEEL_USE;
    public static SoundEvent REACTION_BLOOM_SPAWN = SoundEvents.BONE_MEAL_USE;
    public static SoundEvent REACTION_BLOOM_EXPLODE = SoundEvents.FIREWORK_ROCKET_BLAST;
    public static SoundEvent REACTION_BURGEON = SoundEvents.FIREWORK_ROCKET_BLAST;
    public static SoundEvent REACTION_HYPERBLOOM = SoundEvents.SHULKER_BULLET_HIT;
    public static SoundEvent REACTION_QUICKEN = SoundEvents.SHULKER_BULLET_HIT;
    public static SoundEvent REACTION_AGGRAVATE = SoundEvents.NOTE_BLOCK_BELL.value();
    public static SoundEvent REACTION_SPREAD = SoundEvents.BONE_MEAL_USE;
    public static SoundEvent REACTION_CRYSTALLIZE = SoundEvents.NOTE_BLOCK_BELL.value();
    public static SoundEvent REACTION_CRYSTALLIZE_PICKUP = SoundEvents.ITEM_PICKUP;

    // === 3. COMBAT, IMPACTS, SHIELDS & WORLD SFX (VANILLA MINECRAFT) ===
    public static SoundEvent COMBAT_HIT_LIGHT = SoundEvents.PLAYER_ATTACK_STRONG;
    public static SoundEvent COMBAT_HIT_HEAVY = SoundEvents.PLAYER_ATTACK_CRIT;
    public static SoundEvent COMBAT_HIT_ARROW = SoundEvents.ARROW_SHOOT;
    public static SoundEvent COMBAT_SHIELD_BLOCK = SoundEvents.SHIELD_BLOCK.value();
    public static SoundEvent COMBAT_SHIELD_BLOCK_ICE = SoundEvents.SHIELD_BLOCK.value();
    public static SoundEvent COMBAT_SHIELD_BLOCK_ROCK = SoundEvents.SHIELD_BLOCK.value();
    public static SoundEvent COMBAT_SHIELD_BREAK = SoundEvents.SHIELD_BREAK.value();
    public static SoundEvent COMBAT_CHAR_SWAP = SoundEvents.ITEM_PICKUP;
    public static SoundEvent COMBAT_CHAR_SWAP_FAIL = SoundEvents.VILLAGER_NO;
    public static SoundEvent COMBAT_DASH = SoundEvents.BREEZE_JUMP;
    public static SoundEvent COMBAT_DOUBLE_JUMP = SoundEvents.BREEZE_JUMP;
    public static SoundEvent COMBAT_KO = SoundEvents.PLAYER_DEATH;
    public static SoundEvent COMBAT_REVIVE = SoundEvents.TOTEM_USE;
    public static SoundEvent COMBAT_ORE_BREAK = SoundEvents.POINTED_DRIPSTONE_LAND;
    public static SoundEvent COMBAT_VIEWFINDER_LOCK = SoundEvents.NOTE_BLOCK_CHIME.value();
    public static SoundEvent COMBAT_VIEWFINDER_SNAP = SoundEvents.EXPERIENCE_ORB_PICKUP;
    public static SoundEvent COMBAT_MILK_CLEANSE = SoundEvents.GENERIC_DRINK.value();
    public static SoundEvent COMBAT_AURA_PULSE_HYDRO = SoundEvents.PLAYER_SPLASH;
    public static SoundEvent COMBAT_AURA_PULSE_DENDRO = SoundEvents.BONE_MEAL_USE;

    public static SoundEvent WORLD_OCULUS_COLLECT = SoundEvents.PLAYER_LEVELUP;
    public static SoundEvent WORLD_COMPASS_PING = SoundEvents.AMETHYST_BLOCK_CHIME;
    public static SoundEvent WORLD_STATUE_HEAL = SoundEvents.BEACON_POWER_SELECT;
    public static SoundEvent WORLD_STATUE_DEPLOY = SoundEvents.BEACON_ACTIVATE;
    public static SoundEvent WORLD_DOMAIN_START = SoundEvents.BEACON_ACTIVATE;
    public static SoundEvent WORLD_DOMAIN_CLEAR = SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value();
    public static SoundEvent WORLD_RECIPE_LEARN = SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT;
    public static SoundEvent WORLD_BILLET_FORGE = SoundEvents.ANVIL_USE;

    // === 4. WEAPON BANKS (VANILLA MINECRAFT) ===
    public static SoundEvent WEAPON_SWORD = SoundEvents.PLAYER_ATTACK_SWEEP;
    public static SoundEvent WEAPON_CLAYMORE = SoundEvents.PLAYER_ATTACK_STRONG;
    public static SoundEvent WEAPON_POLEARM = SoundEvents.TRIDENT_THROW.value();
    public static SoundEvent WEAPON_BOW = SoundEvents.ARROW_SHOOT;
    public static SoundEvent WEAPON_CATALYST = SoundEvents.AMETHYST_BLOCK_CHIME;

    static {
        initMaps();
    }

    private static void initMaps() {
        ELEMENT_SKILL.put(Element.PYRO, SoundEvents.FIRECHARGE_USE);
        ELEMENT_SKILL.put(Element.HYDRO, SoundEvents.PLAYER_SPLASH_HIGH_SPEED);
        ELEMENT_SKILL.put(Element.CRYO, SoundEvents.PLAYER_HURT_FREEZE);
        ELEMENT_SKILL.put(Element.ELECTRO, SoundEvents.EVOKER_CAST_SPELL);
        ELEMENT_SKILL.put(Element.ANEMO, SoundEvents.BREEZE_WIND_CHARGE_BURST.value());
        ELEMENT_SKILL.put(Element.GEO, SoundEvents.POINTED_DRIPSTONE_LAND);
        ELEMENT_SKILL.put(Element.DENDRO, SoundEvents.BONE_MEAL_USE);

        ELEMENT_BURST.put(Element.PYRO, SoundEvents.BLAZE_SHOOT.value());
        ELEMENT_BURST.put(Element.HYDRO, SoundEvents.BUCKET_EMPTY);
        ELEMENT_BURST.put(Element.CRYO, SoundEvents.ILLUSIONER_CAST_SPELL);
        ELEMENT_BURST.put(Element.ELECTRO, SoundEvents.TRIDENT_THUNDER.value());
        ELEMENT_BURST.put(Element.ANEMO, SoundEvents.BREEZE_WIND_CHARGE_BURST.value());
        ELEMENT_BURST.put(Element.GEO, SoundEvents.MACE_SMASH_GROUND_HEAVY);
        ELEMENT_BURST.put(Element.DENDRO, SoundEvents.BEACON_ACTIVATE);
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        initMaps();
        GenshinCraftMod.LOGGER.info("GenshinCraft audio initialized using vanilla Minecraft SoundEvents!");
    }

    public static Set<String> registeredKeys() {
        return Collections.emptySet();
    }

    public static Set<String> readSoundsJsonKeys() {
        return Collections.emptySet();
    }

    public static String normalizeCharAudioKey(String charId) {
        if (charId == null || charId.isEmpty()) return "";
        if (charId.startsWith("traveler_")) return "traveler";
        return charId;
    }

    public static SoundEvent getCharacterSound(String charId, String slot) {
        return null;
    }

    public static SoundEvent forWeapon(WeaponType type) {
        if (type == null) return WEAPON_SWORD;
        return switch (type) {
            case SWORD -> WEAPON_SWORD;
            case CLAYMORE -> WEAPON_CLAYMORE;
            case POLEARM -> WEAPON_POLEARM;
            case BOW -> WEAPON_BOW;
            case CATALYST -> WEAPON_CATALYST;
        };
    }

    public static SoundEvent forReaction(ReactionType type, Element swirledEl) {
        if (type == null) return COMBAT_HIT_LIGHT;
        return switch (type) {
            case VAPORIZE -> REACTION_VAPORIZE;
            case MELT -> REACTION_MELT;
            case OVERLOADED -> REACTION_OVERLOADED;
            case SUPERCONDUCT -> REACTION_SUPERCONDUCT;
            case ELECTRO_CHARGED -> REACTION_ELECTRO_CHARGED;
            case SWIRL -> REACTION_SWIRL_PYRO;
            case SHATTER -> REACTION_SHATTER;
            case BLOOM -> REACTION_BLOOM_SPAWN;
            case BURGEON -> REACTION_BURGEON;
            case HYPERBLOOM -> REACTION_HYPERBLOOM;
            case BURNING -> REACTION_BURNING;
            case QUICKEN -> REACTION_QUICKEN;
            case AGGRAVATE -> REACTION_AGGRAVATE;
            case SPREAD -> REACTION_SPREAD;
            case FROZEN -> REACTION_FROZEN;
            case CRYSTALLIZE -> REACTION_CRYSTALLIZE;
            case SANDSTORM -> REACTION_SWIRL_PYRO;
            case RIMEQUOD, RIMELINE -> REACTION_SHATTER;
            case ROOT -> REACTION_BLOOM_SPAWN;
            case SOLIDIFY -> SoundEvents.SHIELD_BREAK.value();
            case DISPERSION -> SoundEvents.NOTE_BLOCK_BELL.value();
            case INFRARED -> SoundEvents.BLAZE_SHOOT.value();
            case ULTRAVIOLET -> SoundEvents.NOTE_BLOCK_PLING.value();
            case PHOTOSYNTHESIS, GROWTH -> SoundEvents.EXPERIENCE_ORB_PICKUP;
            case LUMINESCENCE -> SoundEvents.NOTE_BLOCK_BELL.value();
            case DIFFRACTION -> SoundEvents.SPLASH_POTION_BREAK;
            case PURIFY -> SoundEvents.NOTE_BLOCK_PLING.value();
            case CORRUPT -> SoundEvents.FIRECHARGE_USE;
            case ABSORB -> SoundEvents.ENDERMAN_TELEPORT;
            case WITHER -> SoundEvents.WITHER_SHOOT;
            case DISRUPT -> SoundEvents.BREEZE_DEFLECT;
            case REPLICA -> SoundEvents.ENDERMAN_TELEPORT;
        };
    }

    public static void play(ServerLevel world, double x, double y, double z,
                            SoundEvent event, SoundSource source, float volume, float pitch) {
        if (world == null || event == null) return;
        world.playSound(null, x, y, z, event, source, volume, pitch);
    }

    public static void playReaction(ServerLevel world, Vec3 pos, ReactionType type, Element swirledEl) {
        if (world == null || pos == null || type == null) return;
        SoundEvent ev = forReaction(type, swirledEl);
        float vol = switch (type) {
            case OVERLOADED, BURGEON, SHATTER, DIFFRACTION -> 0.68f;
            case ELECTRO_CHARGED, ABSORB, DISRUPT -> 0.50f;
            case BURNING, WITHER -> 0.45f;
            case DISPERSION, LUMINESCENCE, CRYSTALLIZE, AGGRAVATE, PURIFY, ULTRAVIOLET -> 0.62f;
            default -> 0.60f;
        };
        float pitch = switch (type) {
            case VAPORIZE -> 1.45f;
            case MELT -> 1.60f;
            case OVERLOADED -> 1.18f;
            case BURGEON -> 0.95f;
            case ELECTRO_CHARGED -> 1.55f;
            case SWIRL -> 1.25f;
            case SANDSTORM -> 0.92f;
            case SHATTER -> 0.92f;
            case RIMEQUOD, RIMELINE -> 1.30f;
            case BURNING -> 1.35f;
            case BLOOM, ROOT -> 1.32f;
            case SPREAD -> 1.45f;
            case HYPERBLOOM -> 1.40f;
            case QUICKEN -> 1.55f;
            case AGGRAVATE -> 1.45f;
            case CRYSTALLIZE -> 1.18f;
            case SOLIDIFY -> 1.35f;
            case DISPERSION -> 1.60f;
            case INFRARED -> 1.20f;
            case ULTRAVIOLET -> 1.50f;
            case PHOTOSYNTHESIS, GROWTH -> 1.35f;
            case LUMINESCENCE -> 1.70f;
            case DIFFRACTION -> 1.50f;
            case PURIFY -> 1.25f;
            case CORRUPT -> 0.95f;
            case ABSORB -> 1.45f;
            case WITHER -> 1.20f;
            case DISRUPT -> 0.82f;
            case REPLICA -> 1.22f;
            default -> 1.15f;
        };
        play(world, pos.x, pos.y + 0.6, pos.z, ev, SoundSource.PLAYERS, vol, pitch);
    }

    public static void playHitImpact(ServerLevel world, Vec3 pos, WeaponType weaponType, boolean heavyOrCrit) {
        if (world == null || pos == null) return;
        SoundEvent ev = (weaponType == WeaponType.BOW) ? COMBAT_HIT_ARROW
                : ((heavyOrCrit || weaponType == WeaponType.CLAYMORE) ? COMBAT_HIT_HEAVY : COMBAT_HIT_LIGHT);
        float pitch = heavyOrCrit ? 1.04f : (0.94f + world.getRandom().nextFloat() * 0.14f);
        play(world, pos.x, pos.y + 0.7, pos.z, ev, SoundSource.PLAYERS, heavyOrCrit ? 0.72f : 0.56f, pitch);
    }

    public static void playShieldBlock(ServerLevel world, Vec3 pos, Element shieldElement, boolean highShred) {
        if (world == null || pos == null) return;
        play(world, pos.x, pos.y + 0.7, pos.z, COMBAT_SHIELD_BLOCK, SoundSource.HOSTILE, 0.80f, highShred ? 1.18f : 1.0f);
    }

    public static void playCharacterAttack(ServerLevel world, Vec3 pos, String charId, WeaponType weaponType,
                                           boolean charged, int comboStep) {
        if (world == null || pos == null) return;
        SoundEvent ev;
        if (charged) {
            ev = switch (weaponType == null ? WeaponType.SWORD : weaponType) {
                case BOW -> SoundEvents.CROSSBOW_SHOOT;
                case CLAYMORE -> SoundEvents.MACE_SMASH_GROUND;
                case CATALYST -> SoundEvents.ENCHANTMENT_TABLE_USE;
                default -> SoundEvents.PLAYER_ATTACK_CRIT;
            };
        } else {
            ev = forWeapon(weaponType);
        }
        float pitch = charged ? 0.96f : (0.92f + Math.floorMod(comboStep, 4) * 0.06f);
        play(world, pos.x, pos.y + 0.9, pos.z, ev, SoundSource.PLAYERS, charged ? 0.75f : 0.60f, pitch);
    }

    public static void playCharacterSkill(ServerLevel world, Vec3 pos, String charId, Element element, boolean held) {
        if (world == null || pos == null) return;
        Element el = (element == null || element == Element.PHYSICAL) ? Element.ANEMO : element;
        SoundEvent ev = ELEMENT_SKILL.getOrDefault(el, SoundEvents.ENCHANTMENT_TABLE_USE);
        play(world, pos.x, pos.y + 1.0, pos.z, ev, SoundSource.PLAYERS, held ? 0.80f : 0.70f, held ? 0.94f : 1.04f);
    }

    public static void playCharacterBurst(ServerLevel world, Vec3 pos, String charId, Element element) {
        if (world == null || pos == null) return;
        Element el = (element == null || element == Element.PHYSICAL) ? Element.ANEMO : element;
        SoundEvent ev = ELEMENT_BURST.getOrDefault(el, SoundEvents.BEACON_ACTIVATE);
        float vol = (el == Element.ELECTRO) ? 0.55f : 0.82f;
        play(world, pos.x, pos.y + 1.1, pos.z, ev, SoundSource.PLAYERS, vol, 1.0f);
    }

    /** Crisp watery bubble-forming sound when Ocean-Hued Clam's Sea-Dyed Foam spawns beside the player. */
    public static void playOceanClamBubbleSpawn(ServerLevel world, Vec3 pos) {
        if (world == null || pos == null) return;
        play(world, pos.x, pos.y, pos.z, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, SoundSource.PLAYERS, 1.0f, 0.92f);
        play(world, pos.x, pos.y, pos.z, SoundEvents.HUD_BUBBLE_POP, SoundSource.PLAYERS, 0.65f, 1.35f);
    }

    /** Pressurized watery bubble explosion sound when Ocean-Hued Clam's Sea-Dyed Foam bursts after 3.0s. */
    public static void playOceanClamBubblePop(ServerLevel world, Vec3 pos) {
        if (world == null || pos == null) return;
        play(world, pos.x, pos.y, pos.z, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 0.82f, 1.28f);
        play(world, pos.x, pos.y, pos.z, SoundEvents.SPLASH_POTION_BREAK, SoundSource.PLAYERS, 0.78f, 1.18f);
        play(world, pos.x, pos.y, pos.z, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, SoundSource.PLAYERS, 1.0f, 0.72f);
    }
}
