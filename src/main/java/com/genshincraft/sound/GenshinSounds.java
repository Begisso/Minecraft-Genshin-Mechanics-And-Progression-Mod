package com.genshincraft.sound;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.character.WeaponType;
import com.genshincraft.element.Element;
import com.genshincraft.element.ReactionType;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Central registry & playback engine for all authentic Genshin Impact sound effects:
 * - Genshin Menu & UI SFX (stereo client UI)
 * - All 16 Elemental Reactions + 4 Elemental Swirls (mono 3D)
 * - Overall Combat Impacts, Shields, Swaps, Dashes, KO/Revive & World SFX (mono 3D)
 * - Per-Character Normal Attack, Charged Attack, Elemental Skill & Elemental Burst SFX
 *   with automatic Weapon & Element fallback banks (mono 3D)
 */
public final class GenshinSounds {
    private GenshinSounds() {}

    private static final Map<String, SoundEvent> ALL_REGISTERED = new LinkedHashMap<>();
    private static final Map<String, SoundEvent> CHAR_SOUNDS = new LinkedHashMap<>();
    private static final EnumMap<Element, SoundEvent> ELEMENT_SKILL = new EnumMap<>(Element.class);
    private static final EnumMap<Element, SoundEvent> ELEMENT_BURST = new EnumMap<>(Element.class);
    private static boolean initialized = false;

    // === 1. GENSHIN MENU & UI SOUNDS (STEREO) ===
    public static SoundEvent UI_CLICK;
    public static SoundEvent UI_CONFIRM;
    public static SoundEvent UI_TAB;
    public static SoundEvent UI_ERROR;
    public static SoundEvent UI_MENU_OPEN;
    public static SoundEvent UI_MENU_CLOSE;
    public static SoundEvent UI_CHAR_OPEN;
    public static SoundEvent UI_CHAR_CLOSE;
    public static SoundEvent UI_CHAR_SELECT;
    public static SoundEvent UI_TEAM_ASSIGN;
    public static SoundEvent UI_WEAPON_EQUIP;
    public static SoundEvent UI_ARTIFACT_EQUIP;
    public static SoundEvent UI_TALENT_UPGRADE;
    public static SoundEvent UI_LEVEL_UP;
    public static SoundEvent UI_ASCEND;
    public static SoundEvent UI_CONSTELLATION;
    public static SoundEvent UI_WISH_OPEN;
    public static SoundEvent UI_WISH_CLOSE;
    public static SoundEvent UI_WISH_PULL_3;
    public static SoundEvent UI_WISH_PULL_4;
    public static SoundEvent UI_WISH_PULL_5;
    public static SoundEvent UI_COOK_OPEN;
    public static SoundEvent UI_COOK_CLOSE;
    public static SoundEvent UI_COOK_FINISH;
    public static SoundEvent UI_FORGE;
    public static SoundEvent UI_STATUE_OPEN;
    public static SoundEvent UI_STATUE_CLOSE;
    public static SoundEvent UI_TELEPORT;

    // === 2. ELEMENTAL REACTIONS (MONO 3D) ===
    public static SoundEvent REACTION_VAPORIZE;
    public static SoundEvent REACTION_MELT;
    public static SoundEvent REACTION_OVERLOADED;
    public static SoundEvent REACTION_SUPERCONDUCT;
    public static SoundEvent REACTION_ELECTRO_CHARGED;
    public static SoundEvent REACTION_SWIRL_PYRO;
    public static SoundEvent REACTION_SWIRL_HYDRO;
    public static SoundEvent REACTION_SWIRL_CRYO;
    public static SoundEvent REACTION_SWIRL_ELECTRO;
    public static SoundEvent REACTION_FROZEN;
    public static SoundEvent REACTION_SHATTER;
    public static SoundEvent REACTION_BURNING;
    public static SoundEvent REACTION_BLOOM_SPAWN;
    public static SoundEvent REACTION_BLOOM_EXPLODE;
    public static SoundEvent REACTION_BURGEON;
    public static SoundEvent REACTION_HYPERBLOOM;
    public static SoundEvent REACTION_QUICKEN;
    public static SoundEvent REACTION_AGGRAVATE;
    public static SoundEvent REACTION_SPREAD;
    public static SoundEvent REACTION_CRYSTALLIZE;
    public static SoundEvent REACTION_CRYSTALLIZE_PICKUP;

    // === 3. OVERALL COMBAT, IMPACTS, SHIELDS & WORLD SFX (MONO 3D) ===
    public static SoundEvent COMBAT_HIT_LIGHT;
    public static SoundEvent COMBAT_HIT_HEAVY;
    public static SoundEvent COMBAT_HIT_ARROW;
    public static SoundEvent COMBAT_SHIELD_BLOCK;
    public static SoundEvent COMBAT_SHIELD_BLOCK_ICE;
    public static SoundEvent COMBAT_SHIELD_BLOCK_ROCK;
    public static SoundEvent COMBAT_SHIELD_BREAK;
    public static SoundEvent COMBAT_CHAR_SWAP;
    public static SoundEvent COMBAT_CHAR_SWAP_FAIL;
    public static SoundEvent COMBAT_DASH;
    public static SoundEvent COMBAT_DOUBLE_JUMP;
    public static SoundEvent COMBAT_KO;
    public static SoundEvent COMBAT_REVIVE;
    public static SoundEvent COMBAT_ORE_BREAK;
    public static SoundEvent COMBAT_VIEWFINDER_LOCK;
    public static SoundEvent COMBAT_VIEWFINDER_SNAP;
    public static SoundEvent COMBAT_MILK_CLEANSE;
    public static SoundEvent COMBAT_AURA_PULSE_HYDRO;
    public static SoundEvent COMBAT_AURA_PULSE_DENDRO;

    public static SoundEvent WORLD_OCULUS_COLLECT;
    public static SoundEvent WORLD_COMPASS_PING;
    public static SoundEvent WORLD_STATUE_HEAL;
    public static SoundEvent WORLD_STATUE_DEPLOY;
    public static SoundEvent WORLD_DOMAIN_START;
    public static SoundEvent WORLD_DOMAIN_CLEAR;
    public static SoundEvent WORLD_RECIPE_LEARN;
    public static SoundEvent WORLD_BILLET_FORGE;

    // === 4. WEAPON FALLBACK BANKS (MONO 3D) ===
    public static SoundEvent WEAPON_SWORD;
    public static SoundEvent WEAPON_CLAYMORE;
    public static SoundEvent WEAPON_POLEARM;
    public static SoundEvent WEAPON_BOW;
    public static SoundEvent WEAPON_CATALYST;

    public static void init() {
        if (initialized) return;
        initialized = true;

        // UI
        UI_CLICK = reg("ui.click");
        UI_CONFIRM = reg("ui.confirm");
        UI_TAB = reg("ui.tab");
        UI_ERROR = reg("ui.error");
        UI_MENU_OPEN = reg("ui.menu_open");
        UI_MENU_CLOSE = reg("ui.menu_close");
        UI_CHAR_OPEN = reg("ui.char_open");
        UI_CHAR_CLOSE = reg("ui.char_close");
        UI_CHAR_SELECT = reg("ui.char_select");
        UI_TEAM_ASSIGN = reg("ui.team_assign");
        UI_WEAPON_EQUIP = reg("ui.weapon_equip");
        UI_ARTIFACT_EQUIP = reg("ui.artifact_equip");
        UI_TALENT_UPGRADE = reg("ui.talent_upgrade");
        UI_LEVEL_UP = reg("ui.level_up");
        UI_ASCEND = reg("ui.ascend");
        UI_CONSTELLATION = reg("ui.constellation");
        UI_WISH_OPEN = reg("ui.wish_open");
        UI_WISH_CLOSE = reg("ui.wish_close");
        UI_WISH_PULL_3 = reg("ui.wish_pull_3");
        UI_WISH_PULL_4 = reg("ui.wish_pull_4");
        UI_WISH_PULL_5 = reg("ui.wish_pull_5");
        UI_COOK_OPEN = reg("ui.cook_open");
        UI_COOK_CLOSE = reg("ui.cook_close");
        UI_COOK_FINISH = reg("ui.cook_finish");
        UI_FORGE = reg("ui.forge");
        UI_STATUE_OPEN = reg("ui.statue_open");
        UI_STATUE_CLOSE = reg("ui.statue_close");
        UI_TELEPORT = reg("ui.teleport");

        // Reactions
        REACTION_VAPORIZE = reg("reaction.vaporize");
        REACTION_MELT = reg("reaction.melt");
        REACTION_OVERLOADED = reg("reaction.overloaded");
        REACTION_SUPERCONDUCT = reg("reaction.superconduct");
        REACTION_ELECTRO_CHARGED = reg("reaction.electro_charged");
        REACTION_SWIRL_PYRO = reg("reaction.swirl_pyro");
        REACTION_SWIRL_HYDRO = reg("reaction.swirl_hydro");
        REACTION_SWIRL_CRYO = reg("reaction.swirl_cryo");
        REACTION_SWIRL_ELECTRO = reg("reaction.swirl_electro");
        REACTION_FROZEN = reg("reaction.frozen");
        REACTION_SHATTER = reg("reaction.shatter");
        REACTION_BURNING = reg("reaction.burning");
        REACTION_BLOOM_SPAWN = reg("reaction.bloom_spawn");
        REACTION_BLOOM_EXPLODE = reg("reaction.bloom_explode");
        REACTION_BURGEON = reg("reaction.burgeon");
        REACTION_HYPERBLOOM = reg("reaction.hyperbloom");
        REACTION_QUICKEN = reg("reaction.quicken");
        REACTION_AGGRAVATE = reg("reaction.aggravate");
        REACTION_SPREAD = reg("reaction.spread");
        REACTION_CRYSTALLIZE = reg("reaction.crystallize");
        REACTION_CRYSTALLIZE_PICKUP = reg("reaction.crystallize_pickup");

        // Combat & World
        COMBAT_HIT_LIGHT = reg("combat.hit_light");
        COMBAT_HIT_HEAVY = reg("combat.hit_heavy");
        COMBAT_HIT_ARROW = reg("combat.hit_arrow");
        COMBAT_SHIELD_BLOCK = reg("combat.shield_block");
        COMBAT_SHIELD_BLOCK_ICE = reg("combat.shield_block_ice");
        COMBAT_SHIELD_BLOCK_ROCK = reg("combat.shield_block_rock");
        COMBAT_SHIELD_BREAK = reg("combat.shield_break");
        COMBAT_CHAR_SWAP = reg("combat.char_swap");
        COMBAT_CHAR_SWAP_FAIL = reg("combat.char_swap_fail");
        COMBAT_DASH = reg("combat.dash");
        COMBAT_DOUBLE_JUMP = reg("combat.double_jump");
        COMBAT_KO = reg("combat.ko");
        COMBAT_REVIVE = reg("combat.revive");
        COMBAT_ORE_BREAK = reg("combat.ore_break");
        COMBAT_VIEWFINDER_LOCK = reg("combat.viewfinder_lock");
        COMBAT_VIEWFINDER_SNAP = reg("combat.viewfinder_snap");
        COMBAT_MILK_CLEANSE = reg("combat.milk_cleanse");
        COMBAT_AURA_PULSE_HYDRO = reg("combat.aura_pulse_hydro");
        COMBAT_AURA_PULSE_DENDRO = reg("combat.aura_pulse_dendro");

        WORLD_OCULUS_COLLECT = reg("world.oculus_collect");
        WORLD_COMPASS_PING = reg("world.compass_ping");
        WORLD_STATUE_HEAL = reg("world.statue_heal");
        WORLD_STATUE_DEPLOY = reg("world.statue_deploy");
        WORLD_DOMAIN_START = reg("world.domain_start");
        WORLD_DOMAIN_CLEAR = reg("world.domain_clear");
        WORLD_RECIPE_LEARN = reg("world.recipe_learn");
        WORLD_BILLET_FORGE = reg("world.billet_forge");

        // Weapons
        WEAPON_SWORD = reg("weapon.sword");
        WEAPON_CLAYMORE = reg("weapon.claymore");
        WEAPON_POLEARM = reg("weapon.polearm");
        WEAPON_BOW = reg("weapon.bow");
        WEAPON_CATALYST = reg("weapon.catalyst");

        // Element fallbacks
        for (Element el : Element.sevenElements()) {
            ELEMENT_SKILL.put(el, reg("element." + el.id() + ".skill"));
            ELEMENT_BURST.put(el, reg("element." + el.id() + ".burst"));
        }

        // Automatically register all per-character authentic combat events declared in sounds.json!
        int charCount = 0;
        for (String key : readSoundsJsonKeys()) {
            if (key.startsWith("char.") && !ALL_REGISTERED.containsKey(key)) {
                SoundEvent ev = reg(key);
                CHAR_SOUNDS.put(key, ev);
                charCount++;
            }
        }
        GenshinCraftMod.LOGGER.info("Registered {} GenshinCraft SoundEvents ({} per-character combat sounds)!",
                ALL_REGISTERED.size(), charCount);
    }

    private static SoundEvent reg(String key) {
        Identifier id = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, key);
        SoundEvent event = SoundEvent.createVariableRangeEvent(id);
        SoundEvent registered = Registry.register(BuiltInRegistries.SOUND_EVENT, id, event);
        ALL_REGISTERED.put(key, registered);
        return registered;
    }

    public static Set<String> registeredKeys() {
        return Collections.unmodifiableSet(ALL_REGISTERED.keySet());
    }

    /** Reads all top-level event keys declared in assets/genshincraft/sounds.json (usable in both runtime & tests). */
    public static Set<String> readSoundsJsonKeys() {
        try (InputStream is = GenshinSounds.class.getResourceAsStream("/assets/genshincraft/sounds.json")) {
            if (is == null) return Collections.emptySet();
            JsonElement parsed = JsonParser.parseReader(new InputStreamReader(is, StandardCharsets.UTF_8));
            if (parsed.isJsonObject()) {
                JsonObject obj = parsed.getAsJsonObject();
                return Collections.unmodifiableSet(obj.keySet());
            }
        } catch (Exception e) {
            GenshinCraftMod.LOGGER.warn("Failed reading sounds.json: {}", e.getMessage());
        }
        return Collections.emptySet();
    }

    public static String normalizeCharAudioKey(String charId) {
        if (charId == null || charId.isEmpty()) return "";
        if (charId.startsWith("traveler_")) return "traveler";
        return charId;
    }

    public static SoundEvent getCharacterSound(String charId, String slot) {
        if (charId == null || charId.isEmpty() || slot == null) return null;
        // 1. Check exact character ID first (supports per-element Traveler Skills & Bursts!)
        SoundEvent exact = CHAR_SOUNDS.get("char." + charId + "." + slot);
        if (exact != null) return exact;
        // 2. Shared Normal/Charged sword swings fall back from traveler_<el> -> traveler;
        //    Skills/Bursts fall back cleanly to verified element.<el>.skill / .burst instead!
        if ("na".equals(slot) || "ca".equals(slot) || slot.startsWith("na_")) {
            return CHAR_SOUNDS.get("char." + normalizeCharAudioKey(charId) + "." + slot);
        }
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
            case SWIRL -> {
                if (swirledEl == Element.PYRO) yield REACTION_SWIRL_PYRO;
                if (swirledEl == Element.HYDRO) yield REACTION_SWIRL_HYDRO;
                if (swirledEl == Element.CRYO) yield REACTION_SWIRL_CRYO;
                yield REACTION_SWIRL_ELECTRO;
            }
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
            case OVERLOADED, BURGEON, SHATTER -> 0.85f;
            case VAPORIZE, MELT, FROZEN, SUPERCONDUCT, SWIRL -> 0.78f;
            case BURNING -> 0.55f;
            default -> 0.72f;
        };
        play(world, pos.x, pos.y + 0.6, pos.z, ev, SoundSource.PLAYERS, vol, 1.0f);
    }

    public static void playHitImpact(ServerLevel world, Vec3 pos, WeaponType weaponType, boolean heavyOrCrit) {
        if (world == null || pos == null) return;
        SoundEvent ev;
        if (weaponType == WeaponType.BOW) {
            ev = COMBAT_HIT_ARROW;
        } else if (heavyOrCrit || weaponType == WeaponType.CLAYMORE) {
            ev = COMBAT_HIT_HEAVY;
        } else {
            ev = COMBAT_HIT_LIGHT;
        }
        float pitch = heavyOrCrit ? 1.06f : (0.94f + world.getRandom().nextFloat() * 0.14f);
        play(world, pos.x, pos.y + 0.7, pos.z, ev, SoundSource.PLAYERS, heavyOrCrit ? 0.78f : 0.62f, pitch);
    }

    public static void playShieldBlock(ServerLevel world, Vec3 pos, Element shieldElement, boolean highShred) {
        if (world == null || pos == null) return;
        SoundEvent ev = switch (shieldElement) {
            case CRYO -> COMBAT_SHIELD_BLOCK_ICE;
            case GEO -> COMBAT_SHIELD_BLOCK_ROCK;
            default -> COMBAT_SHIELD_BLOCK;
        };
        play(world, pos.x, pos.y + 0.7, pos.z, ev, SoundSource.HOSTILE, 0.85f, highShred ? 1.18f : 1.0f);
    }

    public static void playCharacterAttack(ServerLevel world, Vec3 pos, String charId, WeaponType weaponType,
                                           boolean charged, int comboStep) {
        if (world == null || pos == null) return;
        SoundEvent ev = null;
        float pitch = 1.0f;
        if (charged) {
            ev = getCharacterSound(charId, "ca");
        } else {
            int step = Math.floorMod(comboStep, 4);
            // Strictly ordered combo sequence so finale SFX NEVER shuffles mid-combo!
            if (getCharacterSound(charId, "na_4") != null) {
                ev = getCharacterSound(charId, "na_" + (step + 1));
            } else if (getCharacterSound(charId, "na_3") != null) {
                ev = getCharacterSound(charId, "na_" + (Math.floorMod(comboStep, 3) + 1));
            } else if (getCharacterSound(charId, "na_2") != null) {
                // 2-clip bank: hits 1-3 play light na_1 with subtle pitch climb, hit 4 plays finale na_2!
                if (step == 3) {
                    ev = getCharacterSound(charId, "na_2");
                } else {
                    ev = getCharacterSound(charId, "na_1");
                    pitch = 0.96f + step * 0.04f;
                }
            } else {
                ev = getCharacterSound(charId, "na_1");
                pitch = 0.95f + step * 0.045f;
            }
        }
        if (ev == null) {
            ev = getCharacterSound(charId, "na");
            if (!charged) pitch = 0.95f + Math.floorMod(comboStep, 4) * 0.045f;
        }
        if (ev == null) {
            ev = forWeapon(weaponType);
            if (!charged) pitch = 0.95f + Math.floorMod(comboStep, 4) * 0.045f;
        }
        play(world, pos.x, pos.y + 0.9, pos.z, ev, SoundSource.PLAYERS, charged ? 0.85f : 0.74f, pitch);
    }

    public static void playCharacterSkill(ServerLevel world, Vec3 pos, String charId, Element element, boolean held) {
        if (world == null || pos == null) return;
        SoundEvent ev = getCharacterSound(charId, "skill");
        if (ev == null) {
            Element el = (element == null || element == Element.PHYSICAL) ? Element.ANEMO : element;
            ev = ELEMENT_SKILL.getOrDefault(el, COMBAT_HIT_HEAVY);
        }
        play(world, pos.x, pos.y + 1.0, pos.z, ev, SoundSource.PLAYERS, held ? 0.92f : 0.84f, held ? 0.96f : 1.0f);
    }

    public static void playCharacterBurst(ServerLevel world, Vec3 pos, String charId, Element element) {
        if (world == null || pos == null) return;
        SoundEvent ev = getCharacterSound(charId, "burst");
        if (ev == null) {
            Element el = (element == null || element == Element.PHYSICAL) ? Element.ANEMO : element;
            ev = ELEMENT_BURST.getOrDefault(el, WORLD_DOMAIN_START);
        }
        play(world, pos.x, pos.y + 1.1, pos.z, ev, SoundSource.PLAYERS, 0.95f, 1.0f);
    }
}
