package com.genshincraft.progression;

import com.genshincraft.artifact.ArtifactInstance;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import com.genshincraft.weapon.WeaponDef;
import com.genshincraft.weapon.WeaponInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;

/**
 * Unified Account / World Level Progression System:
 * - Every progression action increases World Level EXP (monotonically — never drops on salvage/refinement!):
 *   * Pulling/owning Characters (+35 per 4★, +75 per 5★) & Constellations (+25 per 4★ C, +50 per 5★ C)
 *   * Pulling/owning Weapons (+20 per 4★, +85 per 5★ Signature Weapon + +45 Signature Pair bonus + +30/refinement)
 *   * Raising Character Levels (+1/lv), Ascensions (+18), Talents (+12/lv)
 *   * Raising Weapon Levels (+1 per 2 lv), Ascensions (+14), & Genshin Weapon Enchantments (+8/lv)
 *   * Leveling top Artifacts, collecting Oculi, and discovering Archive entries
 * - Every World Level (+1 WL) permanently raises the Enchantment Level Cap by +1 for BOTH:
 *   * Vanilla Minecraft Enchantments (Anvil combining & 30-book Enchanting Table tier upgrading!)
 *   * Genshin Weapon Enchantments (base Lv.5 -> Lv.5 + World Level!)
 */
public final class WorldLevelProgression {
    private WorldLevelProgression() {}

    /** Optional client hook registered by GenshinCraftClient so client GUIs read live World Level cleanly. */
    public static volatile ToIntFunction<Player> clientWorldLevelResolver = null;

    /** Cumulative World Level EXP thresholds for WL 0..9; beyond WL 9 each +2,500 EXP grants another WL! */
    public static final long[] WORLD_LEVEL_THRESHOLDS = {
            0L,      // WL 0
            150L,    // WL 1
            400L,    // WL 2
            800L,    // WL 3
            1_350L,  // WL 4
            2_100L,  // WL 5
            3_100L,  // WL 6
            4_400L,  // WL 7
            6_000L,  // WL 8
            8_000L   // WL 9
    };
    public static final long POST_WL9_STEP_EXP = 2_500L;
    public static final int MAX_WORLD_LEVEL = 25;

    /** Canonical 5★ Signature Weapon -> Signature Character pairings for bonus World Level progression! */
    public static final Map<String, String> SIGNATURE_WEAPON_OWNERS = Map.ofEntries(
            Map.entry("mistsplitter_reforged", "ayaka"),
            Map.entry("primordial_jade_cutter", "keqing"),
            Map.entry("freedom_sworn", "kazuha"),
            Map.entry("splendor_tranquil_waters", "furina"),
            Map.entry("peak_patrol_song", "xilonen"),
            Map.entry("wolfs_gravestone", "diluc"),
            Map.entry("thousand_blazing_suns", "mavuika"),
            Map.entry("redhorn_stonethresher", "itto"),
            Map.entry("verdict", "navia"),
            Map.entry("beacon_reed_sea", "dehya"),
            Map.entry("staff_of_homa", "hu_tao"),
            Map.entry("engulfing_lightning", "raiden"),
            Map.entry("primordial_jade_spear", "xiao"),
            Map.entry("crimson_moons_semblance", "arlecchino"),
            Map.entry("staff_scarlet_sands", "cyno"),
            Map.entry("aqua_simulacra", "yelan"),
            Map.entry("polar_star", "tartaglia"),
            Map.entry("thundering_pulse", "yoimiya"),
            Map.entry("skyward_harp", "venti"),
            Map.entry("astral_vulture_plumage", "chasca"),
            Map.entry("thousand_floating_dreams", "nahida"),
            Map.entry("tome_eternal_flow", "neuvillette"),
            Map.entry("kaguras_verity", "yae_miko"),
            Map.entry("lost_prayer", "klee"),
            Map.entry("starcallers_watch", "citlali")
    );

    private static final Set<String> STARTER_CHAR_IDS = Set.of(CharacterRegistry.STARTER_PARTY);

    /** Returns true if {@code weaponId} is a 5★ signature weapon. */
    public static boolean isSignatureWeapon(String weaponId) {
        return weaponId != null && SIGNATURE_WEAPON_OWNERS.containsKey(weaponId);
    }

    /** Computes current raw World Level EXP from all progression systems in {@code data}. */
    public static long computeLiveWorldLevelExp(PlayerGenshinData data) {
        if (data == null) return 0L;
        long exp = 0L;

        // 1. Characters owned, Constellations, Levels, Ascensions & Talents
        for (CharacterInstance ci : data.roster.values()) {
            if (ci == null || ci.characterId == null) continue;
            var def = ci.def();
            boolean fiveStar = def.rarity() >= 5;
            if (!STARTER_CHAR_IDS.contains(ci.characterId)) {
                exp += fiveStar ? 75L : 35L;
            }
            exp += (long) Math.max(0, ci.constellation) * (fiveStar ? 50L : 25L);
            exp += Math.max(0, ci.level - 1);
            exp += (long) Math.max(0, ci.ascension) * 18L;
            int extraTalents = Math.max(0, ci.normalTalent - 1)
                    + Math.max(0, ci.skillTalent - 1)
                    + Math.max(0, ci.burstTalent - 1);
            exp += (long) extraTalents * 12L;
        }

        // 2. Weapons owned, 5★ Signature Weapons (+ paired character bonus!), Refinements, Levels, Ascensions & Enchants
        Set<String> seenSignatures = new HashSet<>();
        for (WeaponInstance w : data.weapons.values()) {
            if (w == null || w.weaponId == null) continue;
            WeaponDef wDef = w.def();
            if (wDef.rarity() >= 5) {
                exp += 85L;
                if (seenSignatures.add(w.weaponId)) {
                    String sigOwner = SIGNATURE_WEAPON_OWNERS.get(w.weaponId);
                    if (sigOwner != null && data.roster.containsKey(sigOwner)) {
                        exp += 45L; // Signature Weapon + Character Pair Bonus!
                    }
                }
            } else if (wDef.rarity() == 4) {
                exp += 20L;
            }
            exp += (long) Math.max(0, w.refinement - 1) * (wDef.rarity() >= 5 ? 45L : 20L);
            exp += Math.max(0, w.level - 1) / 2L;
            exp += (long) Math.max(0, w.ascension) * 14L;
            exp += (long) w.totalEnchantmentLevels() * 8L;
        }

        // 3. Top 20 leveled 4★-5★ Artifacts
        List<Integer> topArtLevels = new ArrayList<>();
        for (ArtifactInstance art : data.artifacts.values()) {
            if (art != null && art.rarity >= 4 && art.level > 0) {
                topArtLevels.add(art.level);
            }
        }
        topArtLevels.sort(Comparator.reverseOrder());
        int artCap = Math.min(20, topArtLevels.size());
        for (int i = 0; i < artCap; i++) {
            exp += (long) topArtLevels.get(i) * 2L;
        }

        // 4. Oculi & Archive discoveries
        for (Element el : Element.sevenElements()) {
            exp += (long) data.getOculiCount(el) * 5L;
        }
        exp += (long) (data.discoveredWeapons.size()
                + data.discoveredArtifactSets.size()
                + data.discoveredGadgets.size()
                + data.discoveredLocalLegends.size()
                + data.discoveredBosses.size()) * 5L;

        return Math.max(0L, exp);
    }

    /** Returns monotonic World Level EXP (never decreases even if items/artifacts are salvaged). */
    public static long getEffectiveWorldLevelExp(PlayerGenshinData data) {
        if (data == null) return 0L;
        long live = computeLiveWorldLevelExp(data);
        if (live > data.peakWorldLevelExp) {
            data.peakWorldLevelExp = live;
        }
        return data.peakWorldLevelExp;
    }

    /** Maps World Level EXP -> World Level (0..MAX_WORLD_LEVEL). */
    public static int worldLevelForExp(long exp) {
        long safe = Math.max(0L, exp);
        for (int wl = WORLD_LEVEL_THRESHOLDS.length - 1; wl >= 0; wl--) {
            if (safe >= WORLD_LEVEL_THRESHOLDS[wl]) {
                if (wl == WORLD_LEVEL_THRESHOLDS.length - 1) {
                    long extra = (safe - WORLD_LEVEL_THRESHOLDS[wl]) / POST_WL9_STEP_EXP;
                    return (int) Math.min(MAX_WORLD_LEVEL, wl + extra);
                }
                return wl;
            }
        }
        return 0;
    }

    /** EXP required to reach {@code targetWorldLevel}. */
    public static long expThresholdForWorldLevel(int targetWorldLevel) {
        int wl = Math.max(0, Math.min(MAX_WORLD_LEVEL, targetWorldLevel));
        if (wl < WORLD_LEVEL_THRESHOLDS.length) {
            return WORLD_LEVEL_THRESHOLDS[wl];
        }
        return WORLD_LEVEL_THRESHOLDS[WORLD_LEVEL_THRESHOLDS.length - 1]
                + (long) (wl - (WORLD_LEVEL_THRESHOLDS.length - 1)) * POST_WL9_STEP_EXP;
    }

    /** Computes the player's current World Level cleanly from {@code data}. */
    public static int computeWorldLevel(PlayerGenshinData data) {
        return worldLevelForExp(getEffectiveWorldLevelExp(data));
    }

    /** Enchantment level cap bonus unlocked by {@code worldLevel} (+1 cap per World Level!). */
    public static int enchantmentCapBonus(int worldLevel) {
        return Math.max(0, Math.min(MAX_WORLD_LEVEL, worldLevel));
    }

    /**
     * Effective max level for any Vanilla Minecraft enchantment given {@code worldLevel}:
     * single-tier boolean enchantments (Silk Touch, Mending, Infinity, Aqua Affinity) stay Lv.1;
     * every multi-tier enchantment (Sharpness, Protection, Power, Efficiency, Looting, Elemental Aspects/Arrows/Thorns, etc.)
     * gains +1 max level per World Level!
     */
    public static int effectiveVanillaEnchantMaxLevel(int baseMaxLevel, int worldLevel) {
        if (baseMaxLevel <= 1) return Math.max(1, baseMaxLevel);
        return baseMaxLevel + enchantmentCapBonus(worldLevel);
    }

    /** Effective max level for any Genshin Weapon Enchantment (baseMax + World Level). */
    public static int effectiveGenshinWeaponEnchantMaxLevel(int baseMaxLevel, int worldLevel) {
        return Math.max(1, baseMaxLevel) + enchantmentCapBonus(worldLevel);
    }

    /** Resolves live World Level for any ServerPlayer or Client Player safely. */
    public static int getWorldLevel(Player player) {
        if (player == null) return 0;
        if (player instanceof ServerPlayer sp) {
            return computeWorldLevel(GenshinAttachments.getPlayerData(sp));
        }
        ToIntFunction<Player> clientFn = clientWorldLevelResolver;
        return clientFn != null ? Math.max(0, clientFn.applyAsInt(player)) : 0;
    }

    /** Updates peak World Level EXP and broadcasts a celebratory notification whenever World Level rises! */
    public static int syncAndNotifyWorldLevel(ServerPlayer player, PlayerGenshinData data) {
        if (data == null) return 0;
        int wl = computeWorldLevel(data);
        if (player != null && wl > data.lastNotifiedWorldLevel) {
            int prev = data.lastNotifiedWorldLevel;
            data.lastNotifiedWorldLevel = wl;
            player.level().playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                    SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.9f, 1.15f);
            player.sendSystemMessage(Component.literal("★ WORLD LEVEL UP! WL " + prev + " → WL " + wl
                    + " · All Enchantment Level Caps increased by +" + wl + "!")
                    .withStyle(s -> s.withColor(0xFFD740)));
            player.sendOverlayMessage(Component.literal("★ WORLD LEVEL " + wl + " · Enchantment Cap +" + wl + "!")
                    .withStyle(s -> s.withColor(0xFFD740)));
        } else if (wl > data.lastNotifiedWorldLevel) {
            data.lastNotifiedWorldLevel = wl;
        }
        return wl;
    }
}
