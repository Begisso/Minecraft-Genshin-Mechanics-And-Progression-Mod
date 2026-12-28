package com.genshincraft.world;

import com.genshincraft.artifact.ArtifactGenerator;
import com.genshincraft.artifact.ArtifactInstance;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.character.AbilityVfxEngine;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.economy.MinecraftProgressionMaterials;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.entity.ElementalSlimeAccess;
import com.genshincraft.item.ModItems;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.cubemob.AbstractCubeMob;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rare World Bosses — ALL 50 Official Genshin Impact Local Legends (2,500 HP each!):
 * - Fontaine (4.0–4.6, 17 Legends): Vivianne, Ninianne, Iron Viscount, Ocean Circuit Judge,
 *   Dobharcu, Fading Veteran, Fairy Knight Twins (Angelica & Medoro), Swords of the Gorge
 *   (Cortana & Murgleis), Luachra the Brilliant, Yseut, Automated Supercomputing Field Generator,
 *   Rocky Avildsen, Liam, Deianeira of Snezhevna, Chassanion, Mageblade Corrouge, Cineas.
 * - Liyue / Chenyu Vale (4.4, 1 Duo Legend): Chizhang Rulers (Yiji & Tianyu).
 * - Natlan (5.0–5.8, 24 Legends): Polychrome Tri-Stars (Vasily, Sidorenko, Nomokonov), Cocijo,
 *   Sappho Amidst the Waves, Balachko, He Never Dies, Cihuacoatl of Chimeric Bone, Tlatzacuilotl,
 *   Ichcahuipilli's Aegis, Chimalli's Shade, Atlatl's Blessing, Rilai, Spirit of the Fallen Dawnstar,
 *   Potapo's Solidarity, Tupayo's Aid, Ironbeard, Bronzelock, The Peak, Battlegoat & Ironclaw,
 *   Infinitesimal, Reji, Tupu's Lushness, The Last Survivor of Tenochtzitoc.
 * - Nod-Krai (6.0–6.3, 6 Legends): Sigurd, Crab Tsar, Raskolnikov, Hexadecatonic Mandragora,
 *   Hiljetta, The Homesick Lone Wolf.
 * - Mondstadt / Temple of Space (6.5, 2 Legends): Churldric, Maha Vasudevayaputra.
 *
 * Every Local Legend uses a fitting vanilla Minecraft mob model, spawns rarely with glowing outline +
 * Boss Bar + through-walls sky beacon, and drops massive thematic mob materials + THREE guaranteed
 * random 5★ Artifacts + ONE Dust of Enlightenment (substat-correcting feather)!
 */
public final class LocalLegendManager {
    /** Doubled Local Legend HP (5,000 HP each; Duo Legends split 2,500 + 2,500 = 5,000 HP total!). */
    public static final double LOCAL_LEGEND_MAX_HP = 5000.0;
    /** Decreased natural spawn chance per 10s check (~3x rarer than before: ~1 every ~45m). */
    public static final double LOCAL_LEGEND_SPAWN_CHANCE = 0.0035;
    public static final int MAX_ACTIVE_LEGENDS = 3;
    public static final double MIN_SPAWN_SEPARATION = 220.0;
    /** Doubled aggro range (2x normal follow range, minimum 64m, 72m active combat/through-wall lock!). */
    public static final double LOCAL_LEGEND_AGGRO_MULTIPLIER = 2.0;
    public static final double LOCAL_LEGEND_MIN_AGGRO_RANGE = 64.0;
    public static final double LOCAL_LEGEND_COMBAT_RANGE = 72.0;
    public static final double LOCAL_LEGEND_HUD_RANGE = 78.0;
    /** Nod-Krai Wild Hunt Grief-Stricken Gray Max-HP recovery window (10.0 seconds = 200 ticks). */
    public static final int GRIEF_STRICKEN_DURATION_TICKS = 200;
    public static final int GUARANTEED_FIVE_STAR_ARTIFACTS = 3;
    public static final String LEGEND_TAG = "genshincraft_local_legend";
    public static final String SUMMON_TAG = "gc_ll_summon";
    public static final String SLIME_SPLIT_TAG = "gc_ll_split";
    public static final int MAX_SUMMONS_PER_LEGEND = 2;
    /** Each spawned Local Legend independently despawns 1 Minecraft week (7 days = 168,000 ticks) after spawn/last combat. */
    public static final long DESPAWN_DURATION_TICKS = 7L * 24_000L;
    public static final String EXPIRE_TAG_PREFIX = "gc_ll_expire:";
    public static final String TYPE_TAG_PREFIX = "gc_ll_type:";
    public static final String GROUP_TAG_PREFIX = "gc_ll_group:";

    private static final Random RNG = new Random();

    public enum LegendType {
        // === FONTAINE (4.0 - 4.6) : 17 Local Legends ===
        VIVIANNE("vivianne", "Vivianne of the Lake", "Fontaine", Element.HYDRO, 0x38C6FF, BossEvent.BossBarColor.BLUE),
        NINIANNE("ninianne", "Ninianne of the Lake", "Fontaine", Element.HYDRO, 0x4CE4FF, BossEvent.BossBarColor.BLUE),
        IRON_VISCOUNT("iron_viscount", "Iron Viscount · Armored Crab", "Fontaine", Element.GEO, 0xD4A85C, BossEvent.BossBarColor.YELLOW),
        OCEAN_CIRCUIT_JUDGE("ocean_circuit_judge", "Ocean Circuit Judge", "Fontaine", Element.HYDRO, 0x44A8FF, BossEvent.BossBarColor.BLUE),
        DOBHARCU("dobharcu", "Dobharcu · Lord of the Hidden", "Fontaine", Element.HYDRO, 0x58B4FF, BossEvent.BossBarColor.BLUE),
        FADING_VETERAN("fading_veteran", "Fading Veteran", "Fontaine", Element.HYDRO, 0x62C8EE, BossEvent.BossBarColor.BLUE),
        FAIRY_KNIGHT_TWINS("fairy_knight_twins", "Fairy Knight Twins: Angelica & Medoro", "Fontaine", Element.PHOTO, 0xB8F0FF, BossEvent.BossBarColor.WHITE),
        SWORDS_OF_THE_GORGE("swords_of_the_gorge", "Swords of the Gorge: Cortana & Murgleis", "Fontaine", Element.HYDRO, 0x3EE4FF, BossEvent.BossBarColor.BLUE),
        LUACHRA("luachra", "Luachra the Brilliant", "Fontaine", Element.ELECTRO, 0xB86BFF, BossEvent.BossBarColor.PURPLE),
        YSEUT("yseut", "Yseut · The Cold Hand", "Fontaine", Element.CRYO, 0x8EEBFF, BossEvent.BossBarColor.WHITE),
        FIELD_GENERATOR("field_generator", "Automated Supercomputing Field Generator", "Fontaine", Element.GEO, 0xF2C24B, BossEvent.BossBarColor.YELLOW),
        ROCKY_AVILDSEN("rocky", "Rocky Avildsen · Pugilist", "Fontaine", Element.GEO, 0xF2B844, BossEvent.BossBarColor.YELLOW),
        LIAM("liam", "Liam · Overloaded Bomber", "Fontaine", Element.PYRO, 0xFF6A38, BossEvent.BossBarColor.RED),
        DEIANEIRA("deianeira", "Deianeira of Snezhevna", "Fontaine", Element.ANEMO, 0x6EF2C8, BossEvent.BossBarColor.GREEN),
        CHASSANION("chassanion", "Chassanion · Abyssal Hat Jelly", "Fontaine", Element.HYDRO, 0x54D0FF, BossEvent.BossBarColor.BLUE),
        MAGEBLADE_CORROUGE("mageblade_corrouge", "Mageblade Corrouge", "Fontaine", Element.HYDRO, 0x42B4FF, BossEvent.BossBarColor.BLUE),
        CINEAS("cineas", "Cineas · Unreturned Envoy", "Fontaine", Element.HYDRO, 0x3AA0FF, BossEvent.BossBarColor.BLUE),

        // === LIYUE / CHENYU VALE (4.4) : 1 Duo Local Legend ===
        CHIZHANG_RULERS("chizhang_rulers", "Chizhang Rulers: Yiji & Tianyu", "Liyue", Element.GEO, 0xFF9C4A, BossEvent.BossBarColor.YELLOW),

        // === NATLAN 5.0 (Duelist: Series I) : 12 Bosses (incl. all 3 Polychrome Tri-Stars!) ===
        VASILY("vasily", "Polychrome Tri-Stars: Vasily", "Natlan", Element.PYRO, 0xFF7A38, BossEvent.BossBarColor.RED),
        SIDORENKO("sidorenko", "Polychrome Tri-Stars: Sidorenko", "Natlan", Element.CRYO, 0x8AEFFF, BossEvent.BossBarColor.WHITE),
        NOMOKONOV("nomokonov", "Polychrome Tri-Stars: Nomokonov", "Natlan", Element.ELECTRO, 0xC878FF, BossEvent.BossBarColor.PURPLE),
        COCIJO("cocijo", "Cocijo · Thunderhide", "Natlan", Element.ELECTRO, 0xC670FF, BossEvent.BossBarColor.PURPLE),
        SAPPHO("sappho", "Sappho Amidst the Waves", "Natlan", Element.CRYO, 0x8CEFFF, BossEvent.BossBarColor.WHITE),
        BALACHKO("balachko", "Balachko · Shadowblade", "Natlan", Element.PYRO, 0xFF4238, BossEvent.BossBarColor.RED),
        HE_NEVER_DIES("capybara", "He Never Dies", "Natlan", Element.GEO, 0xFFA644, BossEvent.BossBarColor.YELLOW),
        CIHUACOATL("cihuacoatl", "Cihuacoatl of Chimeric Bone", "Natlan", Element.DENDRO, 0x82E852, BossEvent.BossBarColor.GREEN),
        TLATZACUILOTL("tlatzacuilotl", "Tlatzacuilotl · Obsidian Aegis", "Natlan", Element.GEO, 0xE6B84C, BossEvent.BossBarColor.YELLOW),
        ICHCAHUIPILLI("ichcahuipilli", "Ichcahuipilli's Aegis", "Natlan", Element.ABYSS, 0xA858FF, BossEvent.BossBarColor.PURPLE),
        CHIMALLI("chimalli", "Chimalli's Shade", "Natlan", Element.HYDRO, 0x4CD4FF, BossEvent.BossBarColor.BLUE),
        ATLATL("atlatl", "Atlatl's Blessing", "Natlan", Element.GEO, 0xF0C248, BossEvent.BossBarColor.YELLOW),

        // === NATLAN 5.2 (Duelist: Series II) : 6 Local Legends ===
        RILAI("rilai", "Rilai · Fusion Star", "Natlan", Element.CRYO, 0x9AE4FF, BossEvent.BossBarColor.WHITE),
        FALLEN_DAWNSTAR("fallen_dawnstar", "Spirit of the Fallen Dawnstar", "Natlan", Element.ABYSS, 0x9C64FF, BossEvent.BossBarColor.PURPLE),
        POTAPO("potapo", "Potapo's Solidarity", "Natlan", Element.HYDRO, 0x6EE8FF, BossEvent.BossBarColor.BLUE),
        TUPAYO("tupayo", "Tupayo's Aid", "Natlan", Element.ANEMO, 0x6CF2C2, BossEvent.BossBarColor.GREEN),
        IRONBEARD("ironbeard", "Ironbeard · Molten Breaker", "Natlan", Element.PYRO, 0xFF6830, BossEvent.BossBarColor.RED),
        BRONZELOCK("bronzelock", "Bronzelock · Adaptive Drake", "Natlan", Element.GEO, 0xD8A24C, BossEvent.BossBarColor.YELLOW),

        // === NATLAN 5.5 (Duelist: Series III) : 5 Local Legends ===
        THE_PEAK("the_peak", "The Peak · Tatankasaurus", "Natlan", Element.ELECTRO, 0xD478FF, BossEvent.BossBarColor.PURPLE),
        BATTLEGOAT_IRONCLAW("battlegoat_ironclaw", "Battlegoat & Ironclaw", "Natlan", Element.GEO, 0xFFB04C, BossEvent.BossBarColor.YELLOW),
        INFINITESIMAL("infinitesimal", "Infinitesimal · Seismic Core", "Natlan", Element.GEO, 0xE8C864, BossEvent.BossBarColor.YELLOW),
        REJI("reji", "Reji · Crystal Marksman", "Natlan", Element.GEO, 0xF4D058, BossEvent.BossBarColor.YELLOW),
        TUPUS_LUSHNESS("tupus_lushness", "Tupu's Lushness", "Natlan", Element.ELECTRO, 0xBF6EFF, BossEvent.BossBarColor.PURPLE),

        // === NATLAN 5.8 (Mare Jivari / Tenochtzitoc) : 1 Local Legend ===
        TENOCHTZITOC("tenochtzitoc", "The Last Survivor of Tenochtzitoc", "Natlan", Element.PYRO, 0xFF4C2A, BossEvent.BossBarColor.RED),

        // === NOD-KRAI (6.0 Luna I & 6.3 Luna IV) : 6 Local Legends ===
        SIGURD("sigurd", "Sigurd · Bell of Mourning Echoes", "Nod-Krai", Element.ELECTRO, 0xB878FF, BossEvent.BossBarColor.PURPLE),
        CRAB_TSAR("crab_tsar", "Crab Tsar · Mirror Sovereign", "Nod-Krai", Element.HYDRO, 0x4CC4FF, BossEvent.BossBarColor.BLUE),
        RASKOLNIKOV("raskolnikov", "Raskolnikov · Shoemaker's Shadow", "Nod-Krai", Element.ABYSS, 0xA854FF, BossEvent.BossBarColor.PURPLE),
        MANDRAGORA("mandragora", "Hexadecatonic Mandragora", "Nod-Krai", Element.DENDRO, 0x7CE844, BossEvent.BossBarColor.GREEN),
        HILJETTA("hiljetta", "Hiljetta · Wavechaser", "Nod-Krai", Element.CRYO, 0x86EAFF, BossEvent.BossBarColor.WHITE),
        HOMESICK_WOLF("homesick_wolf", "The Homesick Lone Wolf", "Nod-Krai", Element.ABYSS, 0xB466FF, BossEvent.BossBarColor.PURPLE),

        // === MONDSTADT / TEMPLE OF SPACE (6.5 Luna VI) : 2 Local Legends ===
        CHURLDRIC("churldric", "Churldric · Dornman Challenger", "Mondstadt", Element.ANEMO, 0x72F5CC, BossEvent.BossBarColor.GREEN),
        MAHA_VASUDEVAYAPUTRA("maha_vasudevayaputra", "Maha Vasudevayaputra · Astral Warden", "Temple of Space", Element.PHOTO, 0xFFF098, BossEvent.BossBarColor.YELLOW);

        public final String id;
        public final String displayName;
        public final String region;
        public final Element element;
        public final int rgb;
        public final BossEvent.BossBarColor barColor;

        LegendType(String id, String displayName, String region, Element element, int rgb, BossEvent.BossBarColor barColor) {
            this.id = id;
            this.displayName = displayName;
            this.region = region;
            this.element = element;
            this.rgb = rgb;
            this.barColor = barColor;
        }

        public static LegendType fromId(String raw) {
            if (raw == null || raw.isBlank()) return null;
            String k = raw.trim().toLowerCase(Locale.ROOT);
            for (LegendType t : values()) {
                if (t.id.equals(k) || t.name().equalsIgnoreCase(k)) return t;
            }
            // Partial prefix / displayName convenience lookup
            for (LegendType t : values()) {
                if (t.id.contains(k) || t.displayName.toLowerCase(Locale.ROOT).contains(k)) return t;
            }
            return null;
        }
    }

    private static final class ActiveLegend {
        final UUID encounterId;
        final String dimId;
        final LegendType type;
        final ServerBossEvent bossBar;
        /** Every living body belonging to this ONE Local Legend (main boss, duo twin, slime split copies, and summons). */
        final Set<UUID> memberUuids = ConcurrentHashMap.newKeySet();
        int pendingSplits = 0;
        long pendingSplitExpiryTick = 0L;
        boolean rewardsGranted = false;
        UUID lastKillerUuid = null;
        int skillTimer = 60;
        int mechanicChargeTicks = 0; // Interruptible charge telegraph (He Never Dies, The Peak, Luachra, Ironbeard, Atlatl, Chizhang Revive)
        int mechanicChargeMaxTicks = 55;
        int stunnedTicks = 0;
        int stunnedMaxTicks = 80;
        int wardHitsLeft = 0;        // Cocijo 34-hit Electro Reflection Shell OR Tupu's Lushness 28-hit Nightsoul Void Ward!
        int wardHitsMax = 0;
        int curseStackCounter = 0;   // Ichcahuipilli's Aegis Wayob curse stacks (0..6)
        int solidarityStacks = 0;    // Potapo's Solidarity healing spirit stacks (0..5)
        int mechanicGauge = 0;       // 0..100 Rage / Frost-Gale / Crescendo / Fury / Spore / Fusion gauge!
        int mechanicGaugeMax = 100;
        int parryWindowTicks = 0;    // Active Parry / Deflect window (Iron Viscount, Reji, Atlatl)
        int sonarStealthTicks = 0;   // Active Sonar Stealth window (Dobharcu, Fading Veteran)
        boolean hasOrbitingOrbs = false; // Visible orbiting orbs (Crab Tsar Hermit Seeds, Chimalli Hydro Orbs, Chassanion Bubbles, Mandragora Spores)
        float wildHuntGrayMaxHp = 0f;    // Authentic Nod-Krai Wild Hunt Gray Max-HP bar (Sigurd & Homesick Lone Wolf!)
        int griefStrickenTicks = 0;      // Countdown before Wild Hunt legend recovers up to remaining Gray Max-HP!
        int griefStrickenMaxTicks = GRIEF_STRICKEN_DURATION_TICKS;
        boolean usedRevivePhase = false; // Chizhang Rulers twin resurrection phase
        int duoChargeWindowTicks = 0;    // Battlegoat & Ironclaw collision window during twin charge
        Element adaptedElement = null;   // Bronzelock elemental adaptation
        int adaptedHitCount = 0;
        long lastActivityDayTime;
        long despawnAtDayTime;
        double lastX, lastY, lastZ;

        ActiveLegend(UUID encounterId, UUID initialMobUuid, String dimId, LegendType type, double x, double y, double z,
                     long currentDayTime, long despawnAtDayTime) {
            this.encounterId = encounterId;
            this.dimId = dimId;
            this.type = type;
            this.lastX = x; this.lastY = y; this.lastZ = z;
            this.lastActivityDayTime = Math.max(0L, currentDayTime);
            this.despawnAtDayTime = despawnAtDayTime;
            var profile = LocalLegendCatalog.profileFor(type);
            if (profile.wildHuntGrayHp()) {
                this.wildHuntGrayMaxHp = (float) LOCAL_LEGEND_MAX_HP;
            }
            if (profile.hitCountWard()) {
                this.wardHitsMax = profile.wardHitCount();
                this.wardHitsLeft = profile.wardHitCount();
            }
            if (type == LegendType.CRAB_TSAR || type == LegendType.CHIMALLI
                    || type == LegendType.CHASSANION || type == LegendType.MANDRAGORA) {
                this.hasOrbitingOrbs = true;
            }
            if (initialMobUuid != null) {
                this.memberUuids.add(initialMobUuid);
            }
            this.bossBar = new ServerBossEvent(
                    UUID.randomUUID(),
                    buildBossBarTitle(type, 1),
                    type.barColor,
                    BossEvent.BossBarOverlay.NOTCHED_10
            );
            this.bossBar.setProgress(1.0f);
        }
    }

    private static Component buildBossBarTitle(LegendType type, int aliveCount) {
        String suffix = aliveCount > 1 ? (" (×" + aliveCount + ")") : "";
        return Component.literal("★ LOCAL LEGEND [" + type.region + "]: " + type.displayName + suffix + " ★")
                .withStyle(s -> s.withColor(type.rgb));
    }

    /** Keyed by encounterId (ONE entry per Local Legend regardless of slime splits, duo twins, or summons!). */
    private static final Map<UUID, ActiveLegend> ACTIVE_LEGENDS = new ConcurrentHashMap<>();
    /** Maps any member mob UUID (main boss, split copy, twin, or summon) -> its parent encounterId. */
    private static final Map<UUID, UUID> MEMBER_TO_ENCOUNTER = new ConcurrentHashMap<>();

    private LocalLegendManager() {}

    public static boolean isLocalLegend(LivingEntity entity) {
        if (entity == null) return false;
        return MEMBER_TO_ENCOUNTER.containsKey(entity.getUUID())
                || entity.entityTags().contains(LEGEND_TAG)
                || entity.entityTags().contains(SUMMON_TAG);
    }

    /** Pure helper: true when all copies, twins, and summons of a Local Legend encounter are defeated (with no pending splits). */
    public static boolean isEncounterDefeated(int remainingMembers, int pendingSplits, boolean rewardsAlreadyGranted) {
        return remainingMembers <= 0 && pendingSplits <= 0 && !rewardsAlreadyGranted;
    }

    /** Pure helper: balanced Max HP for split Slime Local Legend copies (doubled: size 2 = 640 HP, size 1 = 240 HP). */
    public static double computeSlimeSplitChildHp(int childSize) {
        return childSize >= 2 ? 640.0 : 240.0;
    }

    /** Pure helper: computes doubled aggro range for a Local Legend (at least 64 blocks, 2x base follow range). */
    public static double computeLocalLegendAggroRange(double baseFollowRange) {
        return Math.max(LOCAL_LEGEND_MIN_AGGRO_RANGE, Math.max(16.0, baseFollowRange) * LOCAL_LEGEND_AGGRO_MULTIPLIER);
    }

    /**
     * Pure helper: authentic Nod-Krai Wild Hunt Gray Max-HP shred formula.
     * - While red HP > 0: Lunar / Ascendant Gleam / Moonwheel attacks ALSO shred 45% directly off Gray Max-HP.
     * - While Grief-Stricken (red HP pinned at 1): Lunar/Gleam shreds 125% (3.3x), regular hits shred 38%.
     */
    public static float computeWildHuntGrayDamage(float incomingDamage, boolean isLunarOrAscendantGleam, boolean isGriefStricken) {
        if (incomingDamage <= 0f) return 0f;
        if (!isGriefStricken) {
            return isLunarOrAscendantGleam ? (incomingDamage * 0.45f) : 0f;
        }
        return incomingDamage * (isLunarOrAscendantGleam ? 1.25f : 0.38f);
    }

    /** Pure helper: authentic Genshin elemental shield counter effectiveness multiplier for Local Legend shields. */
    public static float computeElementalShieldDamageMultiplier(Element shieldEl, Element hitEl, boolean isBluntOrPlunge) {
        if (shieldEl == null) return 1.0f;
        if (hitEl == null) hitEl = Element.PHYSICAL;
        return switch (shieldEl) {
            case HYDRO -> hitEl == Element.DENDRO ? 3.0f : (hitEl == Element.CRYO ? 2.5f : (hitEl == Element.ELECTRO ? 1.8f : (hitEl == Element.HYDRO ? 0.15f : 1.0f)));
            case PYRO -> hitEl == Element.HYDRO ? 3.0f : (hitEl == Element.ELECTRO ? 1.8f : (hitEl == Element.CRYO ? 1.6f : (hitEl == Element.PYRO ? 0.15f : 1.0f)));
            case CRYO -> hitEl == Element.PYRO ? 3.0f : (hitEl == Element.ELECTRO ? 1.8f : ((hitEl == Element.GEO || isBluntOrPlunge) ? 1.7f : (hitEl == Element.CRYO ? 0.15f : 1.0f)));
            case ELECTRO -> (hitEl == Element.PYRO || hitEl == Element.CRYO) ? 2.6f : (hitEl == Element.DENDRO ? 2.2f : (hitEl == Element.ELECTRO ? 0.15f : 1.0f));
            case GEO -> hitEl == Element.GEO ? 2.8f : (isBluntOrPlunge ? 2.6f : 0.75f);
            case ANEMO -> isBluntOrPlunge ? 2.5f : ((hitEl == Element.PYRO || hitEl == Element.HYDRO || hitEl == Element.CRYO || hitEl == Element.ELECTRO) ? 2.2f : 0.6f);
            case PHOTO -> hitEl == Element.ABYSS ? 3.2f : (hitEl == Element.PHOTO ? 0.15f : 1.0f);
            case ABYSS -> hitEl == Element.PHOTO ? 3.2f : ((hitEl == Element.ELECTRO || hitEl == Element.PYRO) ? 1.8f : (hitEl == Element.ABYSS ? 0.15f : 1.0f));
            default -> 1.0f;
        };
    }

    /** True if the attacker is using a Lunar reaction, Ascendant Gleam / Nod-Krai Lunar party, or the Moonwheel Resonator gadget! */
    private static boolean isLunarOrGleamAttack(LivingEntity attacker) {
        if (ElementalCombatEngine.isCurrentInternalHitLunar()) return true;
        if (attacker instanceof ServerPlayer sp) {
            PlayerGenshinData pd = GenshinAttachments.getPlayerData(sp);
            if (pd.gcsim.hasStatus("moonwheel_resonator")) return true;
            if (pd.hasAscendantGleam()) return true;
        }
        return false;
    }

    /** True if the attacker is a Natlan Nightsoul character or empowered by the Saurian Nightsoul Totem gadget! */
    private static boolean isNightsoulAttack(LivingEntity attacker) {
        if (attacker instanceof ServerPlayer sp) {
            PlayerGenshinData pd = GenshinAttachments.getPlayerData(sp);
            if (pd.gcsim.activeNightsoulBlessing || pd.gcsim.hasStatus("nightsoul_totem")) return true;
        }
        return false;
    }

    /**
     * Intercepts damage for Nightsoul Void Ward legends (Tupu's Lushness: 85% DR while hit-count ward is up)
     * and Nod-Krai Wild Hunt legends (Sigurd & Homesick Lone Wolf: authentic Red HP + Gray Max-HP Grief-Stricken state!).
     */
    public static float interceptWildHuntAndWardDamage(ServerLevel world, LivingEntity victim, DamageSource source, float amount) {
        if (world == null || victim == null || amount <= 0f) return amount;
        ActiveLegend leg = findEncounterForMob(victim);
        if (leg == null) return amount;
        LivingEntity attacker = source != null && source.getEntity() instanceof LivingEntity le ? le : null;

        // 1. Nightsoul Void Ward (Tupu's Lushness): blocks 85% HP damage while Void Ward hit counter is > 0!
        if (leg.type == LegendType.TUPUS_LUSHNESS && leg.wardHitsLeft > 0) {
            return amount * 0.15f;
        }

        // 2. Nod-Krai Wild Hunt Gray Max-HP Bar (Sigurd & Homesick Lone Wolf)
        if (!LocalLegendCatalog.isWildHuntLegend(leg.type) || victim.entityTags().contains(SUMMON_TAG)) {
            return amount;
        }
        boolean lunar = isLunarOrGleamAttack(attacker);
        if (leg.griefStrickenTicks > 0) {
            float grayShred = computeWildHuntGrayDamage(amount, lunar, true);
            leg.wildHuntGrayMaxHp = Math.max(0f, leg.wildHuntGrayMaxHp - grayShred);
            if (leg.wildHuntGrayMaxHp <= 0.5f) {
                leg.wildHuntGrayMaxHp = 0f;
                leg.griefStrickenTicks = 0;
                GenshinNetworking.broadcastPopup(world, victim.getX(), victim.getY() + victim.getBbHeight() + 0.8, victim.getZ(),
                        "★ WILD HUNT PURGED!", 0xFF98FFEE, true, true);
                return victim.getHealth() + 25.0f;
            }
            victim.setHealth(1.0f);
            if (world.getGameTime() % 6 == 0) {
                GenshinNetworking.broadcastPopup(world, victim.getX(), victim.getY() + victim.getBbHeight() + 0.6, victim.getZ(),
                        (lunar ? "☽ LUNAR GRAY -" : "GRAY -") + Math.round(grayShred),
                        lunar ? 0xFF98FFEE : 0xFFBBBBCC, lunar, true);
            }
            return 0f;
        }

        // Normal red HP phase: Lunar / Ascendant Gleam hits ALSO shave Gray Max-HP directly!
        float directGray = computeWildHuntGrayDamage(amount, lunar, false);
        if (directGray > 0f) {
            leg.wildHuntGrayMaxHp = Math.max(1f, leg.wildHuntGrayMaxHp - directGray);
        }

        // Entering Grief-Stricken state when Red HP hits 0 while Gray Max-HP still remains!
        if (victim.getHealth() - amount <= 1.0f && leg.wildHuntGrayMaxHp > 1.0f) {
            float overflow = Math.max(0f, amount - Math.max(0f, victim.getHealth() - 1.0f));
            leg.griefStrickenTicks = leg.griefStrickenMaxTicks;
            float overflowShred = computeWildHuntGrayDamage(overflow, lunar, true);
            leg.wildHuntGrayMaxHp = Math.max(1f, leg.wildHuntGrayMaxHp - overflowShred);
            victim.setHealth(1.0f);
            world.playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.HOSTILE, 0.9f, 1.35f);
            AbilityVfxEngine.playShockwave(world, victim.getX(), victim.getY() + 0.4, victim.getZ(), Element.ABYSS, 6.5f, 0.55f);
            GenshinNetworking.broadcastPopup(world, victim.getX(), victim.getY() + victim.getBbHeight() + 0.9, victim.getZ(),
                    "💀 GRIEF-STRICKEN! Shred Gray HP (Lunar 3×)!", 0xFFD0C8EE, true, true);
            return 0f;
        }
        return amount;
    }

    /** Directly shreds a Wild Hunt Local Legend's Gray Max-HP bar (called by Moonwheel Resonator gadget & Lunar bursts!). */
    public static boolean shredWildHuntGrayHp(ServerLevel world, LivingEntity victim, float amount) {
        ActiveLegend leg = findEncounterForMob(victim);
        if (leg == null || !LocalLegendCatalog.isWildHuntLegend(leg.type) || leg.wildHuntGrayMaxHp <= 0f) return false;
        leg.wildHuntGrayMaxHp = Math.max(0f, leg.wildHuntGrayMaxHp - amount);
        if (victim.getHealth() > Math.max(1f, leg.wildHuntGrayMaxHp)) {
            victim.setHealth(Math.max(1f, leg.wildHuntGrayMaxHp));
        }
        GenshinNetworking.broadcastPopup(world, victim.getX(), victim.getY() + victim.getBbHeight() + 0.8, victim.getZ(),
                "☽ LUNAR SHRED -" + Math.round(amount) + " GRAY HP!", 0xFF98FFEE, true, true);
        if (leg.wildHuntGrayMaxHp <= 0.5f && leg.griefStrickenTicks > 0) {
            leg.griefStrickenTicks = 0;
            victim.hurtServer(world, world.damageSources().magic(), victim.getHealth() + 25.0f);
        }
        return true;
    }

    /** Directly shreds hit-count shields / Void Wards (called by Saurian Nightsoul Totem gadget!). */
    public static boolean shredVoidWardHits(ServerLevel world, LivingEntity victim, int hits) {
        ActiveLegend leg = findEncounterForMob(victim);
        if (leg == null || leg.wardHitsLeft <= 0) return false;
        leg.wardHitsLeft = Math.max(0, leg.wardHitsLeft - Math.max(1, hits));
        if (leg.wardHitsLeft == 0) {
            triggerWardShatter(world, victim, leg);
        }
        return true;
    }

    /** Strips elemental/abyssal shield HP on a Local Legend (called by Lumenstone Adjuvant / Warming Bottle gadgets!). */
    public static boolean stripLegendShield(ServerLevel world, LivingEntity victim, float shieldDmg) {
        if (victim == null) return false;
        AuraState aura = GenshinAttachments.getAuraIfPresent(victim);
        if (aura == null || !aura.hasShield()) return false;
        aura.absorbShieldDamage(shieldDmg, Element.PHOTO);
        ElementalCombatEngine.syncEntityAura(world, victim, aura);
        if (!aura.hasShield()) {
            onLegendShieldBroken(world, victim, null);
        }
        return true;
    }

    /** Reveals cloaked Local Legends (Balachko, Dobharcu, Fading Veteran) — called by Memento Lens gadget! */
    public static boolean revealCloakedLegend(ServerLevel world, LivingEntity victim) {
        ActiveLegend leg = findEncounterForMob(victim);
        if (leg == null) return false;
        boolean revealed = victim.hasEffect(MobEffects.INVISIBILITY) || leg.sonarStealthTicks > 0;
        victim.removeEffect(MobEffects.INVISIBILITY);
        leg.sonarStealthTicks = 0;
        if (revealed) {
            leg.stunnedTicks = Math.max(leg.stunnedTicks, 60);
            leg.stunnedMaxTicks = Math.max(leg.stunnedMaxTicks, 60);
            GenshinNetworking.broadcastPopup(world, victim.getX(), victim.getY() + victim.getBbHeight() + 0.8, victim.getZ(),
                    "✦ STEALTH EXPOSED & STUNNED!", 0xFF99FFEE, true, true);
        }
        return revealed;
    }

    /** Called when any Local Legend's Elemental Shield breaks: stuns boss + triggers signature counter rewards! */
    public static void onLegendShieldBroken(ServerLevel world, LivingEntity victim, LivingEntity breaker) {
        ActiveLegend leg = findEncounterForMob(victim);
        if (leg == null) return;
        leg.stunnedTicks = Math.max(leg.stunnedTicks, 70);
        leg.stunnedMaxTicks = Math.max(leg.stunnedMaxTicks, 70);
        world.playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 1.1f, 1.35f);
        AbilityVfxEngine.playShockwave(world, victim.getX(), victim.getY() + 0.6, victim.getZ(), leg.type.element, 5.5f, 0.45f);
        GenshinNetworking.broadcastPopup(world, victim.getX(), victim.getY() + victim.getBbHeight() + 0.85, victim.getZ(),
                "★ SHIELD SHATTERED! STUNNED!", 0xFF88FFAA, true, true);
        // Cineas refunds Energy to the player who breaks his Hydro Coral Shield!
        if (leg.type == LegendType.CINEAS && breaker instanceof ServerPlayer sp) {
            PlayerGenshinData pd = GenshinAttachments.getPlayerData(sp);
            CharacterInstance act = pd.getActiveCharacter();
            if (act != null) {
                act.currentEnergy = Math.min(act.def().burstEnergyCost(), act.currentEnergy + 30.0f);
                GenshinNetworking.broadcastPopup(world, sp.getX(), sp.getY() + 2.2, sp.getZ(), "💧 +30 ENERGY REFUNDED!", 0xFF66EEFF, true, true);
            }
        }
    }

    private static void triggerWardShatter(ServerLevel world, LivingEntity victim, ActiveLegend leg) {
        leg.stunnedTicks = 90;
        leg.stunnedMaxTicks = 90;
        GenshinAttachments.getAura(victim).clearShield();
        ElementalCombatEngine.syncEntityAura(world, victim, GenshinAttachments.getAura(victim));
        victim.setHealth(Math.max(1f, victim.getHealth() - 380.0f));
        world.playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 1.2f, 1.25f);
        AbilityVfxEngine.playShockwave(world, victim.getX(), victim.getY() + 0.5, victim.getZ(), leg.type.element, 7.0f, 0.55f);
        String msg = leg.type == LegendType.COCIJO
                ? "★ COCIJO SHELL SHATTERED (-380 HP)!"
                : "★ VOID WARD BROKEN (-380 HP & STUN)!";
        GenshinNetworking.broadcastPopup(world, victim.getX(), victim.getY() + victim.getBbHeight() + 0.9, victim.getZ(),
                msg, 0xFF88FFAA, true, true);
    }

    /** Pure helper: Duo Local Legends spawn 2 paired bodies (1,250 HP each = 2,500 HP total) inside ONE encounter! */
    public static boolean isDuoLegend(LegendType type) {
        return type == LegendType.FAIRY_KNIGHT_TWINS
                || type == LegendType.SWORDS_OF_THE_GORGE
                || type == LegendType.CHIZHANG_RULERS
                || type == LegendType.BATTLEGOAT_IRONCLAW;
    }

    /** Pure helper: deadline 1 Minecraft week (7 days = 168,000 ticks) from {@code currentDayTime}. */
    public static long computeDespawnDeadline(long currentDayTime) {
        return Math.max(0L, currentDayTime) + DESPAWN_DURATION_TICKS;
    }

    /** Pure helper: true once world day time reaches or passes this Local Legend's individual deadline. */
    public static boolean shouldDespawnAt(long currentDayTime, long despawnDeadlineDayTime) {
        return currentDayTime >= despawnDeadlineDayTime;
    }

    /** Pure helper: preserves remaining countdown cleanly if an admin rewinds world time backwards. */
    public static long adjustDeadlineForClockRewind(long currentDayTime, long lastActivityDayTime, long currentDeadline) {
        if (currentDayTime >= lastActivityDayTime) return currentDeadline;
        long remaining = Math.max(0L, currentDeadline - lastActivityDayTime);
        return Math.max(0L, currentDayTime) + Math.min(DESPAWN_DURATION_TICKS, remaining);
    }

    public static long parseExpireTag(Iterable<String> tags) {
        if (tags == null) return -1L;
        for (String t : tags) {
            if (t != null && t.startsWith(EXPIRE_TAG_PREFIX)) {
                try {
                    return Long.parseLong(t.substring(EXPIRE_TAG_PREFIX.length()));
                } catch (NumberFormatException ignored) {}
            }
        }
        return -1L;
    }

    public static LegendType parseTypeTag(Iterable<String> tags) {
        if (tags == null) return null;
        for (String t : tags) {
            if (t != null && t.startsWith(TYPE_TAG_PREFIX)) {
                return LegendType.fromId(t.substring(TYPE_TAG_PREFIX.length()));
            }
        }
        return null;
    }

    public static UUID parseGroupTag(Iterable<String> tags) {
        if (tags == null) return null;
        for (String t : tags) {
            if (t != null && t.startsWith(GROUP_TAG_PREFIX)) {
                try {
                    return UUID.fromString(t.substring(GROUP_TAG_PREFIX.length()));
                } catch (IllegalArgumentException ignored) {}
            }
        }
        return null;
    }

    private static ActiveLegend findEncounterForMob(LivingEntity mob) {
        if (mob == null) return null;
        UUID encId = MEMBER_TO_ENCOUNTER.get(mob.getUUID());
        if (encId != null) {
            ActiveLegend leg = ACTIVE_LEGENDS.get(encId);
            if (leg != null) return leg;
        }
        UUID tagGroup = parseGroupTag(mob.entityTags());
        if (tagGroup != null) {
            return ACTIVE_LEGENDS.get(tagGroup);
        }
        return null;
    }

    private static void writeGroupTag(LivingEntity mob, UUID encounterId) {
        if (mob == null || encounterId == null) return;
        List<String> stale = new ArrayList<>();
        for (String tag : mob.entityTags()) {
            if (tag.startsWith(GROUP_TAG_PREFIX)) stale.add(tag);
        }
        for (String tag : stale) mob.removeTag(tag);
        mob.addTag(GROUP_TAG_PREFIX + encounterId);
    }

    private static void writeExpireTag(LivingEntity mob, long expireDayTime) {
        if (mob == null) return;
        List<String> stale = new ArrayList<>();
        for (String tag : mob.entityTags()) {
            if (tag.startsWith(EXPIRE_TAG_PREFIX)) {
                stale.add(tag);
            }
        }
        for (String tag : stale) {
            mob.removeTag(tag);
        }
        mob.addTag(EXPIRE_TAG_PREFIX + expireDayTime);
    }

    private static long currentOverworldDayTime(ServerLevel world) {
        if (world == null || world.getServer() == null || world.getServer().overworld() == null) return 0L;
        return world.getServer().overworld().getOverworldClockTime();
    }

    /**
     * Resets THIS SPECIFIC Local Legend encounter's independent 1-Minecraft-week despawn timer
     * across ALL living copies/twins/summons in that encounter (called whenever ANY member is
     * attacked OR deals damage to a player!).
     */
    public static void resetDespawnTimer(ServerLevel world, LivingEntity mob) {
        if (world == null || mob == null) return;
        long nowDayTime = currentOverworldDayTime(world);
        long newDeadline = computeDespawnDeadline(nowDayTime);
        ActiveLegend leg = findEncounterForMob(mob);
        if (leg != null) {
            leg.lastActivityDayTime = nowDayTime;
            leg.despawnAtDayTime = newDeadline;
            for (UUID memberId : leg.memberUuids) {
                Entity e = world.getEntity(memberId);
                if (e instanceof LivingEntity living) {
                    writeExpireTag(living, newDeadline);
                }
            }
        } else if (mob.entityTags().contains(LEGEND_TAG) || mob.entityTags().contains(SUMMON_TAG)) {
            writeExpireTag(mob, newDeadline);
        }
    }

    /** Called whenever a Local Legend (or any of its copies/summons) deals damage to a player — resets ONLY that legend's 1-week timer! */
    public static void onLegendDealtDamageToPlayer(ServerLevel world, LivingEntity legend, ServerPlayer victimPlayer) {
        if (world == null || legend == null || victimPlayer == null || !isLocalLegend(legend)) return;
        resetDespawnTimer(world, legend);
    }

    /**
     * Attaches a split Slime copy directly to its parent Local Legend encounter (SAME boss bar,
     * SAME 1-week timer, SAME single reward payout — NEVER spawns a separate Local Legend!).
     */
    public static void registerSlimeSplitChild(ServerLevel world, AbstractCubeMob parent, AbstractCubeMob child) {
        if (world == null || parent == null || child == null) return;
        ActiveLegend leg = findEncounterForMob(parent);
        if (leg == null) {
            // Parent was already defeated/expired — strip copied Local Legend tags so stray baby slimes don't become bosses!
            stripLegendTags(child);
            return;
        }
        leg.memberUuids.add(child.getUUID());
        MEMBER_TO_ENCOUNTER.put(child.getUUID(), leg.encounterId);

        child.addTag(LEGEND_TAG);
        child.addTag(SLIME_SPLIT_TAG);
        child.addTag(TYPE_TAG_PREFIX + leg.type.id);
        writeGroupTag(child, leg.encounterId);
        writeExpireTag(child, leg.despawnAtDayTime);

        double splitHp = computeSlimeSplitChildHp(child.getSize());
        var hpAttr = child.getAttribute(Attributes.MAX_HEALTH);
        if (hpAttr != null) hpAttr.setBaseValue(splitHp);
        child.setHealth((float) splitHp);
        var kbAttr = child.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kbAttr != null) kbAttr.setBaseValue(0.65);
        var fAttr = child.getAttribute(Attributes.FOLLOW_RANGE);
        if (fAttr != null) fAttr.setBaseValue(computeLocalLegendAggroRange(fAttr.getBaseValue()));

        child.setPersistenceRequired();
        child.setGlowingTag(true);
        child.setCustomName(Component.literal("★ " + leg.type.displayName + " (Copy) ★")
                .withStyle(s -> s.withColor(leg.type.rgb)));
        child.setCustomNameVisible(true);
    }

    /** Called at the tail of {@code AbstractCubeMob.remove} once all split children have been spawned. */
    public static void onSlimeSplitComplete(ServerLevel world, AbstractCubeMob parent) {
        if (world == null || parent == null) return;
        ActiveLegend leg = findEncounterForMob(parent);
        MEMBER_TO_ENCOUNTER.remove(parent.getUUID());
        if (leg != null) {
            leg.memberUuids.remove(parent.getUUID());
            if (leg.pendingSplits > 0) {
                leg.pendingSplits--;
            }
            checkEncounterDefeated(world, leg, parent.getX(), parent.getY() + 0.6, parent.getZ());
        }
    }

    /**
     * Attaches any summon spawned by a Local Legend (vanilla Evoker Vexes, Balachko Shadow Clones,
     * Crab Tsar Mirror Crabs, Sigurd Wild Hunt Echoes) to the EXACT SAME Local Legend encounter!
     */
    public static void registerLegendSummon(ServerLevel world, LivingEntity owner, Mob summon) {
        if (world == null || owner == null || summon == null) return;
        ActiveLegend leg = findEncounterForMob(owner);
        if (leg == null || leg.rewardsGranted) return;

        leg.memberUuids.add(summon.getUUID());
        MEMBER_TO_ENCOUNTER.put(summon.getUUID(), leg.encounterId);

        summon.addTag(SUMMON_TAG);
        summon.addTag(TYPE_TAG_PREFIX + leg.type.id);
        writeGroupTag(summon, leg.encounterId);
        writeExpireTag(summon, leg.despawnAtDayTime);
        summon.setGlowingTag(true);
        for (EquipmentSlot slot : EquipmentSlot.values()) summon.setDropChance(slot, 0.0f);
    }

    private static int countActiveSummons(ServerLevel world, ActiveLegend leg) {
        int count = 0;
        for (UUID id : leg.memberUuids) {
            Entity e = world.getEntity(id);
            if (e instanceof Mob m && m.isAlive() && m.entityTags().contains(SUMMON_TAG)) {
                count++;
            }
        }
        return count;
    }

    private static void spawnCustomLegendSummon(ServerLevel world, ActiveLegend leg, Mob leader,
                                                EntityType<? extends Mob> summonType, String label, double hp) {
        if (countActiveSummons(world, leg) >= MAX_SUMMONS_PER_LEGEND) return;
        Mob summon = summonType.create(world, EntitySpawnReason.MOB_SUMMONED);
        if (summon == null) return;
        double ang = RNG.nextDouble() * Math.PI * 2.0;
        summon.snapTo(leader.getX() + Math.cos(ang) * 2.6, leader.getY() + 0.25, leader.getZ() + Math.sin(ang) * 2.6,
                RNG.nextFloat() * 360f, 0f);
        var hpAttr = summon.getAttribute(Attributes.MAX_HEALTH);
        if (hpAttr != null) hpAttr.setBaseValue(hp);
        summon.setHealth((float) hp);
        var atkAttr = summon.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atkAttr != null) atkAttr.setBaseValue(Math.max(7.0, atkAttr.getBaseValue() * 1.4));
        var fAttr = summon.getAttribute(Attributes.FOLLOW_RANGE);
        if (fAttr != null) fAttr.setBaseValue(computeLocalLegendAggroRange(fAttr.getBaseValue()));
        summon.setCustomName(Component.literal("✦ " + label).withStyle(s -> s.withColor(leg.type.rgb)));
        summon.setCustomNameVisible(true);
        if (leader.getTarget() != null) summon.setTarget(leader.getTarget());
        registerLegendSummon(world, leader, summon);
        world.addFreshEntity(summon);
        world.sendParticles(new DustParticleOptions(leg.type.rgb, 1.5f),
                summon.getX(), summon.getY() + 0.8, summon.getZ(), 10, 0.4, 0.5, 0.4, 0.03);
    }

    private static void stripLegendTags(LivingEntity mob) {
        List<String> toRemove = new ArrayList<>();
        for (String tag : mob.entityTags()) {
            if (tag.equals(LEGEND_TAG) || tag.equals(SUMMON_TAG) || tag.equals(SLIME_SPLIT_TAG)
                    || tag.startsWith(EXPIRE_TAG_PREFIX) || tag.startsWith(TYPE_TAG_PREFIX)
                    || tag.startsWith(GROUP_TAG_PREFIX)) {
                toRemove.add(tag);
            }
        }
        for (String tag : toRemove) mob.removeTag(tag);
    }

    /**
     * Restores tracking (or attaches a member to its existing encounter group, or immediately despawns
     * expired legends!) when a Local Legend entity loads from a chunk or saved world!
     */
    public static void onEntityLoaded(ServerLevel world, Entity entity) {
        if (world == null || !(entity instanceof Mob mob)) return;
        boolean hasLegendTag = mob.entityTags().contains(LEGEND_TAG);
        boolean hasSummonTag = mob.entityTags().contains(SUMMON_TAG);
        if (!hasLegendTag && !hasSummonTag) return;

        long nowDayTime = currentOverworldDayTime(world);
        long expireAt = parseExpireTag(mob.entityTags());
        if (expireAt < 0L) {
            expireAt = computeDespawnDeadline(nowDayTime);
            writeExpireTag(mob, expireAt);
        }
        if (shouldDespawnAt(nowDayTime, expireAt)) {
            MEMBER_TO_ENCOUNTER.remove(mob.getUUID());
            mob.discard();
            return;
        }

        UUID groupId = parseGroupTag(mob.entityTags());
        if (groupId == null) {
            // Legacy legend from before encounter grouping -> assign its own UUID as encounterId
            groupId = mob.getUUID();
            writeGroupTag(mob, groupId);
        }

        ActiveLegend existing = ACTIVE_LEGENDS.get(groupId);
        if (existing != null) {
            if (existing.rewardsGranted) {
                stripLegendTags(mob);
                mob.discard();
                return;
            }
            existing.memberUuids.add(mob.getUUID());
            MEMBER_TO_ENCOUNTER.put(mob.getUUID(), groupId);
            return;
        }

        // Only create a new encounter if this isn't an orphaned summon from an already-finished encounter
        if (hasSummonTag && !hasLegendTag) {
            mob.discard();
            return;
        }

        LegendType type = parseTypeTag(mob.entityTags());
        if (type == null) type = LegendType.ROCKY_AVILDSEN;
        ActiveLegend restored = new ActiveLegend(
                groupId, mob.getUUID(), world.dimension().identifier().toString(),
                type, mob.getX(), mob.getY(), mob.getZ(),
                nowDayTime, expireAt);
        ACTIVE_LEGENDS.put(groupId, restored);
        MEMBER_TO_ENCOUNTER.put(mob.getUUID(), groupId);
    }

    /** Natural rare spawning + authentic mechanic ticking + unified multi-member tracking & 1-week despawn timers! */
    public static void tick(MinecraftServer server) {
        if (server == null) return;
        long time = server.overworld().getGameTime();
        long currentDayTime = server.overworld().getOverworldClockTime();

        // 1. Tick all active Local Legend encounters (copies, twins, and summons count together as ONE Local Legend!)
        Iterator<Map.Entry<UUID, ActiveLegend>> it = ACTIVE_LEGENDS.entrySet().iterator();
        while (it.hasNext()) {
            ActiveLegend leg = it.next().getValue();
            ServerLevel world = findWorldById(server, leg.dimId);
            if (world == null) {
                cleanupEncounterReferences(leg);
                it.remove();
                continue;
            }

            // Safety valve: release pendingSplits if a splitting slime was unloaded/discarded instead of completing remove()
            if (leg.pendingSplits > 0 && time > leg.pendingSplitExpiryTick) {
                leg.pendingSplits = 0;
            }

            // Preserve remaining time cleanly if world time was rewound via /time set
            if (currentDayTime < leg.lastActivityDayTime) {
                leg.despawnAtDayTime = adjustDeadlineForClockRewind(currentDayTime, leg.lastActivityDayTime, leg.despawnAtDayTime);
                leg.lastActivityDayTime = currentDayTime;
                for (UUID mid : leg.memberUuids) {
                    Entity loaded = world.getEntity(mid);
                    if (loaded instanceof Mob loadedMob) {
                        writeExpireTag(loadedMob, leg.despawnAtDayTime);
                    }
                }
            }

            // Check individual 1-Minecraft-week despawn deadline (despawns ALL copies & summons of this encounter together!)
            if (shouldDespawnAt(currentDayTime, leg.despawnAtDayTime)) {
                boolean notified = false;
                for (UUID mid : new ArrayList<>(leg.memberUuids)) {
                    Entity e = world.getEntity(mid);
                    if (e instanceof Mob expiredMob && expiredMob.isAlive()) {
                        world.sendParticles(ParticleTypes.PORTAL,
                                expiredMob.getX(), expiredMob.getY() + expiredMob.getBbHeight() * 0.5, expiredMob.getZ(),
                                24, 0.7, 0.9, 0.7, 0.12);
                        if (!notified) {
                            notified = true;
                            for (ServerPlayer sp : world.players()) {
                                if (sp.distanceToSqr(expiredMob) <= 96.0 * 96.0) {
                                    sp.sendSystemMessage(Component.literal("✦ Local Legend [" + leg.type.region + "]: "
                                            + leg.type.displayName + " faded away after 1 week without battle.")
                                            .withStyle(s -> s.withColor(0xAAAAAA)));
                                }
                            }
                        }
                        expiredMob.discard();
                    }
                }
                cleanupEncounterReferences(leg);
                it.remove();
                continue;
            }

            // Collect all currently loaded & alive members; prune dead members while keeping temporarily unloaded UUIDs!
            List<Mob> aliveLoaded = new ArrayList<>();
            Mob leader = null;
            float sumHp = 0f;
            float sumMaxHp = 0f;
            for (UUID mid : new ArrayList<>(leg.memberUuids)) {
                Entity e = world.getEntity(mid);
                if (e == null) {
                    continue; // Temporarily in unloaded chunk — keep tracking until 1-week timer expires!
                }
                if (!(e instanceof Mob m) || !m.isAlive()) {
                    leg.memberUuids.remove(mid);
                    MEMBER_TO_ENCOUNTER.remove(mid);
                    continue;
                }
                aliveLoaded.add(m);
                sumHp += m.getHealth();
                sumMaxHp += m.getMaxHealth();
                if (leader == null || (leader.entityTags().contains(SUMMON_TAG) && !m.entityTags().contains(SUMMON_TAG))) {
                    leader = m;
                }
            }

            // If all members & pending splits are gone, finalize defeat cleanly (granting reward ONCE!)
            if (isEncounterDefeated(leg.memberUuids.size(), leg.pendingSplits, leg.rewardsGranted)) {
                if (leg.lastKillerUuid != null) {
                    ServerPlayer killer = server.getPlayerList().getPlayer(leg.lastKillerUuid);
                    grantEncounterRewards(world, leg, killer, leg.lastX, leg.lastY + 0.6, leg.lastZ);
                }
                cleanupEncounterReferences(leg);
                it.remove();
                continue;
            }

            // All remaining members are temporarily unloaded (or waiting 20 ticks for slime split): hide boss bar if unloaded
            if (aliveLoaded.isEmpty()) {
                if (leg.pendingSplits <= 0) {
                    leg.bossBar.removeAllPlayers();
                } else {
                    leg.bossBar.setProgress(0.05f);
                }
                continue;
            }

            leg.lastX = leader.getX();
            leg.lastY = leader.getY();
            leg.lastZ = leader.getZ();
            // Keep vanilla ServerBossEvent hidden from players so our rich multi-bar GenshinCraft Boss HUD never double-stacks!
            leg.bossBar.removeAllPlayers();

            // Tick Wild Hunt Grief-Stricken countdown -> recovers HP up to remaining Gray Max-HP if not purged in time!
            if (leg.griefStrickenTicks > 0) {
                leg.griefStrickenTicks--;
                leader.setHealth(1.0f);
                leader.getNavigation().stop();
                leader.setDeltaMovement(0, Math.min(0, leader.getDeltaMovement().y), 0);
                if (time % 5 == 0) {
                    world.sendParticles(new DustParticleOptions(0xC2B8D8, 1.8f),
                            leader.getX(), leader.getY() + 0.9, leader.getZ(), 8, 0.65, 0.6, 0.65, 0.04);
                }
                if (leg.griefStrickenTicks == 0 && leg.wildHuntGrayMaxHp > 0.5f) {
                    // Sigurd absorbs surviving Mourning Echoes to replenish Gray Max-HP!
                    if (leg.type == LegendType.SIGURD) {
                        for (Mob m : new ArrayList<>(aliveLoaded)) {
                            if (m != leader && m.entityTags().contains(SUMMON_TAG)) {
                                leg.wildHuntGrayMaxHp = Math.min((float) LOCAL_LEGEND_MAX_HP, leg.wildHuntGrayMaxHp + 350f);
                                m.discard();
                                leg.memberUuids.remove(m.getUUID());
                                MEMBER_TO_ENCOUNTER.remove(m.getUUID());
                            }
                        }
                    }
                    float recovered = Math.min(leader.getMaxHealth(), Math.max(100f, leg.wildHuntGrayMaxHp));
                    leader.setHealth(recovered);
                    AbilityVfxEngine.playShockwave(world, leader.getX(), leader.getY() + 0.5, leader.getZ(), Element.ABYSS, 7.5f, 0.55f);
                    world.playSound(null, leader.getX(), leader.getY(), leader.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.9f, 1.2f);
                    GenshinNetworking.broadcastPopup(world, leader.getX(), leader.getY() + leader.getBbHeight() + 0.9, leader.getZ(),
                            "⚠ WILD HUNT RECOVERED (" + Math.round(recovered) + " HP)!", 0xFFD488FF, true, true);
                }
                continue;
            }

            if (leg.parryWindowTicks > 0) leg.parryWindowTicks--;
            if (leg.sonarStealthTicks > 0) leg.sonarStealthTicks--;

            ServerPlayer closestPlayer = null;
            double closestDistSq = Double.MAX_VALUE;
            for (ServerPlayer sp : world.players()) {
                if (sp.isCreative() || sp.isSpectator()) continue;
                double bestMemberDistSq = Double.MAX_VALUE;
                for (Mob m : aliveLoaded) {
                    double dSq = sp.distanceToSqr(m);
                    if (dSq < bestMemberDistSq) bestMemberDistSq = dSq;
                }
                if (bestMemberDistSq < closestDistSq) {
                    closestDistSq = bestMemberDistSq;
                    closestPlayer = sp;
                }
            }

            for (Mob m : aliveLoaded) {
                m.setGlowingTag(true);
                if (time % 8 == 0) {
                    world.sendParticles(new DustParticleOptions(leg.type.rgb, m == leader ? 1.8f : 1.15f),
                            m.getX(), m.getY() + m.getBbHeight() + 0.35, m.getZ(),
                            m == leader ? 3 : 1, 0.40, 0.30, 0.40, 0.02);
                }
            }

            if (leg.stunnedTicks > 0) {
                leg.stunnedTicks--;
                for (Mob m : aliveLoaded) {
                    m.getNavigation().stop();
                    m.setDeltaMovement(0, Math.min(0, m.getDeltaMovement().y), 0);
                }
                if (time % 6 == 0) {
                    world.sendParticles(ParticleTypes.CRIT, leader.getX(), leader.getY() + leader.getBbHeight(), leader.getZ(), 4, 0.4, 0.2, 0.4, 0.05);
                }
                continue;
            }

            // Doubled aggro range (72 blocks!) + through-walls aggro tracking (paired with SensingMixin!)
            if (closestPlayer != null && closestDistSq <= LOCAL_LEGEND_COMBAT_RANGE * LOCAL_LEGEND_COMBAT_RANGE) {
                for (Mob m : aliveLoaded) {
                    if (m.getTarget() != closestPlayer) {
                        m.setTarget(closestPlayer);
                    }
                    if (time % 20 == 0 && !m.getNavigation().isInProgress() && m.distanceToSqr(closestPlayer) > 9.0) {
                        m.getNavigation().moveTo(closestPlayer, 1.15);
                    }
                }
                // Run signature boss mechanics ONCE per encounter (with full alive roster for duo & summon synergy)!
                tickLegendMechanics(world, leader, aliveLoaded, leg, closestPlayer, time);
            }
        }

        // 1B. Sync rich multi-bar Local Legend HUD status (HP, Wild Hunt Gray HP, Shields, Mechanics!) every 5 ticks + world zones every 10 ticks!
        if (time % 5 == 0) {
            syncLegendHudToPlayers(server);
        }
        if (time % 10 == 0 && !ACTIVE_LEGENDS.isEmpty()) {
            for (ServerLevel lvl : server.getAllLevels()) {
                if (!lvl.players().isEmpty()) {
                    SandstormAndRimegrassManager.syncWorldZones(lvl);
                }
            }
        }

        // 2. Decreased rare natural spawning (~0.35% every 200 ticks = 10s -> ~1 every ~45m, max 3 active, 220m apart!)
        if (time % 200 == 120) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (player.isSpectator()) continue;
                ServerLevel sw = player.level();
                String dimId = sw.dimension().identifier().toString();
                if (AbyssalDomainManager.isPocketArenaDimension(sw)) continue;
                if (hasActiveLegendNear(dimId, player.getX(), player.getZ(), MIN_SPAWN_SEPARATION)) continue;
                if (ACTIVE_LEGENDS.size() >= MAX_ACTIVE_LEGENDS) continue;
                if (RNG.nextDouble() < LOCAL_LEGEND_SPAWN_CHANCE) {
                    LegendType picked = pickLegendForDimension(dimId);
                    spawnLocalLegendNear(sw, player, picked);
                }
            }
        }
    }

    private static void tickLegendMechanics(ServerLevel world, Mob mob, List<Mob> aliveLoaded, ActiveLegend leg, ServerPlayer target, long time) {
        Vec3 mPos = mob.position();
        Vec3 tPos = target.position();
        double dist = mPos.distanceTo(tPos);

        // Passive persistent auras & environmental fields
        if ((leg.type == LegendType.VIVIANNE || leg.type == LegendType.NINIANNE || leg.type == LegendType.CHIMALLI) && time % 10 == 0) {
            for (Mob body : aliveLoaded) {
                GenshinAttachments.getAura(body).setAura(Element.HYDRO, 1.0f, 0.05f);
            }
        }
        if (leg.type == LegendType.MANDRAGORA && time % 10 == 0) {
            GenshinAttachments.getAura(mob).setAura(Element.DENDRO, 1.0f, 0.05f);
        }
        if (leg.type == LegendType.FIELD_GENERATOR && time % 20 == 0 && dist <= 18.0) {
            // Automated Supercomputing Field Generator: low-gravity jump field empowering player Plunge Attacks!
            target.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 45, 3, true, false, true));
        }
        // Battlegoat & Ironclaw: baiting the charging duo to collide within 3.0 blocks crashes & stuns both!
        if (leg.type == LegendType.BATTLEGOAT_IRONCLAW && leg.duoChargeWindowTicks > 0) {
            leg.duoChargeWindowTicks--;
            if (aliveLoaded.size() >= 2) {
                Mob a = aliveLoaded.get(0);
                Mob b = aliveLoaded.get(1);
                if (a.distanceToSqr(b) <= 9.0) {
                    leg.duoChargeWindowTicks = 0;
                    leg.stunnedTicks = 80;
                    leg.stunnedMaxTicks = 80;
                    a.hurtServer(world, world.damageSources().mobAttack(b), 360.0f);
                    b.hurtServer(world, world.damageSources().mobAttack(a), 360.0f);
                    world.playSound(null, a.getX(), a.getY(), a.getZ(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 1.2f, 0.85f);
                    AbilityVfxEngine.playShockwave(world, (a.getX() + b.getX()) * 0.5, a.getY() + 0.4, (a.getZ() + b.getZ()) * 0.5, Element.GEO, 6.0f, 0.50f);
                    GenshinNetworking.broadcastPopup(world, a.getX(), a.getY() + 2.6, a.getZ(),
                            "★ DUO COLLISION! (-360 HP & STUNNED!)", 0xFF88FFAA, true, true);
                    return;
                }
            }
        }
        if (leg.type == LegendType.CHIZHANG_RULERS && !leg.usedRevivePhase
                && aliveLoaded.size() == 1 && mob.getHealth() < mob.getMaxHealth() * 0.55f) {
            // Chizhang Rulers (Yiji & Tianyu): Surviving twin channels Twin Resurrection unless interrupted!
            leg.usedRevivePhase = true;
            leg.mechanicChargeTicks = 75;
            leg.mechanicChargeMaxTicks = 75;
            GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.6, mPos.z,
                    "⚠ TWIN REVIVE! Interrupt w/ Heavy/Geo!", 0xFFFFAA44, true, true);
        }

        // Unified interruptible telegraph charge state (He Never Dies, The Peak, Luachra, Ironbeard, Atlatl, Chizhang Rulers)
        if (leg.mechanicChargeTicks > 0) {
            leg.mechanicChargeTicks--;
            mob.getNavigation().stop();
            world.sendParticles(new DustParticleOptions(leg.type.rgb, 2.0f), mPos.x, mPos.y + 1.1, mPos.z, 6, 0.7, 0.5, 0.7, 0.04);
            if (leg.mechanicChargeTicks == 0) {
                unleashChargedFinisher(world, mob, leg, target, mPos, tPos, dist);
            }
            return;
        }

        if (leg.skillTimer > 0) {
            leg.skillTimer--;
            return;
        }

        switch (leg.type) {
            // === FONTAINE ===
            case VIVIANNE, NINIANNE -> {
                leg.skillTimer = 58;
                leg.mechanicGauge = Math.min(leg.mechanicGaugeMax, leg.mechanicGauge + 25);
                boolean enraged = leg.mechanicGauge >= leg.mechanicGaugeMax;
                if (enraged) leg.mechanicGauge = 0;
                fireDirectionalBeam(world, mPos, tPos, 0x38C6FF, enraged ? 22.0 : 16.0);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.25, mPos.z, Element.HYDRO, enraged ? 8.5f : 6.2f, 0.50f);
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.HOSTILE, 1.1f, enraged ? 0.75f : 0.9f);
                if (dist <= (enraged ? 16.0 : 12.0)) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), enraged ? 13.0f : 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.HYDRO, 1.5f, 90, "hydro_legend_" + time);
                }
                if (enraged) {
                    GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.6, mPos.z, "💧 HYDRO RAGE TORRENT!", 0xFF48DCFF, true, true);
                }
            }
            case IRON_VISCOUNT, OCEAN_CIRCUIT_JUDGE -> {
                leg.skillTimer = 85;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(leg.type == LegendType.IRON_VISCOUNT ? Element.GEO : Element.HYDRO, 280.0f, 360, leg.type.id);
                    ElementalCombatEngine.syncEntityAura(world, mob, ma);
                    AbilityVfxEngine.playShieldDome(world, mob, leg.type.element, 2.8f);
                }
                if (leg.type == LegendType.IRON_VISCOUNT) {
                    leg.parryWindowTicks = 36;
                    fireDirectionalBeam(world, mPos, tPos, 0xD4A85C, 15.0);
                    if (dist <= 13.0 && isPlayerShieldedOrBlocking(target)) {
                        ma.clearShield();
                        ElementalCombatEngine.syncEntityAura(world, mob, ma);
                        mob.hurtServer(world, world.damageSources().playerAttack(target), 220.0f);
                        leg.stunnedTicks = 60;
                        leg.stunnedMaxTicks = 60;
                        world.playSound(null, tPos.x, tPos.y, tPos.z, SoundEvents.SHIELD_BLOCK.value(), SoundSource.PLAYERS, 1.1f, 1.15f);
                        GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z,
                                "★ SHELL BLAST COUNTERED! (-220 HP)", 0xFF88FFAA, true, true);
                        break;
                    }
                }
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.2, tPos.z, leg.type.element, 5.4f, 0.46f);
                if (dist <= 12.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, leg.type.element, 1.5f, 90, leg.type.id + "_" + time);
                }
            }
            case DOBHARCU, FADING_VETERAN -> {
                // Stealth cloak + sweeping Hydro sonar shockwaves!
                leg.skillTimer = 75;
                leg.sonarStealthTicks = 45;
                mob.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 45, 0, false, false, false));
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.6, mPos.z, Element.HYDRO, 8.5f, 0.55f);
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.GUARDIAN_AMBIENT, SoundSource.HOSTILE, 1.1f, 0.7f);
                if (dist <= 10.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 8.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.HYDRO, 1.5f, 90, "sonar_" + time);
                }
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.4, mPos.z, "💧 SONAR STEALTH PULSE!", 0xFF58C8FF, true, true);
            }
            case FAIRY_KNIGHT_TWINS, SWORDS_OF_THE_GORGE -> {
                // Twin synchronized sweeping water-blade cross-slashes from BOTH twins!
                leg.skillTimer = 60;
                for (Mob twin : aliveLoaded) {
                    fireDirectionalBeam(world, twin.position(), tPos, leg.type.rgb, 15.0);
                }
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.4, tPos.z, leg.type.element, 5.4f, 0.44f);
                if (dist <= 13.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, leg.type.element, 1.5f, 90, "twins_slash_" + time);
                }
            }
            case LUACHRA -> {
                // Hyper-speed dash + interruptible glowing purple bubble charge!
                leg.skillTimer = 110;
                leg.mechanicChargeTicks = 50;
                leg.mechanicChargeMaxTicks = 50;
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z,
                        "⚠ LUACHRA SURGING! Interrupt w/ Heavy/Geo!", 0xFFD488FF, true, true);
            }
            case YSEUT, DEIANEIRA -> {
                // Fatui Operative blitz inflicting Bond of Life (HP drain + healing absorption)!
                leg.skillTimer = 68;
                leg.mechanicGauge = Math.min(leg.mechanicGaugeMax, leg.mechanicGauge + 30);
                dashToward(mob, mPos, tPos, 1.15);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, leg.type.element, 5.5f, 0.44f);
                if (dist <= 7.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, leg.type.element, 1.5f, 90, "operative_" + time);
                    PlayerGenshinData pd = GenshinAttachments.getPlayerData(target);
                    CharacterInstance active = pd.getActiveCharacter();
                    if (active != null) {
                        pd.gcsim.addBondOfLife(active.characterId, 35);
                        GenshinNetworking.broadcastPopup(world, tPos.x, tPos.y + 2.3, tPos.z,
                                "✖ BOND OF LIFE (+35%)", 0xFFFF5577, true, true);
                    }
                }
            }
            case FIELD_GENERATOR -> {
                // Low-gravity Geo seismic shockwave + heavy Geo shield!
                leg.skillTimer = 80;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(Element.GEO, 360.0f, 380, "field_generator");
                    ElementalCombatEngine.syncEntityAura(world, mob, ma);
                    AbilityVfxEngine.playShieldDome(world, mob, Element.GEO, 3.0f);
                }
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.25, mPos.z, Element.GEO, 9.5f, 0.55f);
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.IRON_GOLEM_ATTACK, SoundSource.HOSTILE, 1.2f, 0.65f);
                if (dist <= 9.5 && target.onGround()) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 11.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.GEO, 1.5f, 90, "fg_quake");
                }
            }
            case ROCKY_AVILDSEN -> {
                leg.skillTimer = 65;
                leg.mechanicGauge = Math.min(leg.mechanicGaugeMax, leg.mechanicGauge + 25);
                boolean fury = leg.mechanicGauge >= leg.mechanicGaugeMax;
                if (fury) leg.mechanicGauge = 0;
                dashToward(mob, mPos, tPos, fury ? 1.30 : 1.0);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.2, mPos.z, Element.GEO, fury ? 7.8f : 5.8f, 0.48f);
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.IRON_GOLEM_ATTACK, SoundSource.HOSTILE, 1.1f, 0.8f);
                if (dist <= (fury ? 8.0 : 6.2)) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), fury ? 14.0f : 11.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.GEO, 1.5f, 90, "rocky_slam");
                }
                if (fury) GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z, "★ ROCKY: PUGILIST FURY SLAM!", 0xFFFFCC44, true, true);
            }
            case LIAM -> {
                leg.skillTimer = 55;
                leg.mechanicGauge = (leg.mechanicGauge + 34) % 102;
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.2, tPos.z, Element.PYRO, 4.2f, 0.42f);
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.25, tPos.z, Element.ELECTRO, 4.2f, 0.45f);
                world.sendParticles(ParticleTypes.EXPLOSION, tPos.x, tPos.y + 0.8, tPos.z, 2, 0.4, 0.3, 0.4, 0.02);
                world.playSound(null, tPos.x, tPos.y, tPos.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.85f, 1.15f);
                if (dist <= 16.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 8.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.PYRO, 1.0f, 90, "liam_pyro_" + time);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ELECTRO, 1.0f, 90, "liam_elec_" + time);
                }
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.4, mPos.z, "⚡ LIAM: OVERLOAD VOLLEY!", 0xFFFF7A38, true, true);
            }
            case CHASSANION -> {
                leg.skillTimer = 62;
                leg.hasOrbitingOrbs = true;
                leg.mechanicGauge = Math.min(leg.mechanicGaugeMax, leg.mechanicGauge + 25);
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.4, tPos.z, Element.HYDRO, 5.2f, 0.45f);
                world.sendParticles(ParticleTypes.BUBBLE_POP, tPos.x, tPos.y + 1.0, tPos.z, 22, 1.2, 0.9, 1.2, 0.08);
                if (dist <= 15.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.HYDRO, 1.5f, 90, "chassanion_" + time);
                }
            }
            case MAGEBLADE_CORROUGE -> {
                leg.skillTimer = 54;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield() && RNG.nextDouble() < 0.40) {
                    ma.grantShield(Element.HYDRO, 260.0f, 320, "mageblade_corrouge");
                    ElementalCombatEngine.syncEntityAura(world, mob, ma);
                    AbilityVfxEngine.playShieldDome(world, mob, Element.HYDRO, 2.5f);
                }
                dashToward(mob, mPos, tPos, 1.25);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.HYDRO, 5.4f, 0.42f);
                if (dist <= 6.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 10.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.HYDRO, 1.5f, 90, "corrouge_" + time);
                }
            }
            case CINEAS -> {
                // Primordial Bathysmal Vishap: Hydro Shield + Cleansing Shower draining player's Burst Energy!
                leg.skillTimer = 76;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(Element.HYDRO, 320.0f, 360, "cineas");
                    ElementalCombatEngine.syncEntityAura(world, mob, ma);
                    AbilityVfxEngine.playShieldDome(world, mob, Element.HYDRO, 3.0f);
                }
                fireDirectionalBeam(world, mPos, tPos, 0x3AA0FF, 16.0);
                if (dist <= 14.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.HYDRO, 1.5f, 90, "cineas_" + time);
                    PlayerGenshinData pd = GenshinAttachments.getPlayerData(target);
                    CharacterInstance active = pd.getActiveCharacter();
                    if (active != null && active.currentEnergy > 0f) {
                        active.currentEnergy = Math.max(0f, active.currentEnergy - 15.0f);
                        GenshinNetworking.broadcastPopup(world, tPos.x, tPos.y + 2.3, tPos.z, "💧 ENERGY DRAIN (-15)", 0xFF66CCFF, true, true);
                    }
                }
            }

            // === LIYUE (CHENYU VALE) ===
            case CHIZHANG_RULERS -> {
                // Twin Pyro (Yiji) & Cryo (Tianyu) Geovishap Melt volleys!
                leg.skillTimer = 58;
                for (int i = 0; i < aliveLoaded.size(); i++) {
                    Mob twin = aliveLoaded.get(i);
                    Element el = (aliveLoaded.size() > 1)
                            ? (i == 0 ? Element.PYRO : Element.CRYO)
                            : (((time / 60) % 2 == 0) ? Element.PYRO : Element.CRYO);
                    Vec3 tp = twin.position();
                    AbilityVfxEngine.playShockwave(world, tp.x, tp.y + 0.3, tp.z, el, 6.2f, 0.48f);
                    if (el == Element.CRYO) ElementalCombatEngine.freezeWaterLayerAround(world, tp.x, tp.y, tp.z, 3);
                    if (tp.distanceTo(tPos) <= 9.5) {
                        target.hurtServer(world, world.damageSources().mobAttack(twin), 8.5f);
                        ElementalCombatEngine.applyExternalElement(world, target, twin, el, 1.5f, 90, "chizhang_" + el.id() + "_" + i);
                    }
                }
            }

            // === NATLAN 5.0 ===
            case VASILY, SIDORENKO, NOMOKONOV -> {
                leg.skillTimer = 78;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(leg.type.element, 300.0f, 360, leg.type.id);
                    ElementalCombatEngine.syncEntityAura(world, mob, ma);
                    AbilityVfxEngine.playShieldDome(world, mob, leg.type.element, 2.5f);
                }
                if (leg.type == LegendType.NOMOKONOV) dashToward(mob, mPos, tPos, 1.05);
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.25, tPos.z, leg.type.element, 4.8f, 0.44f);
                if (leg.type == LegendType.SIDORENKO) ElementalCombatEngine.freezeWaterLayerAround(world, tPos.x, tPos.y, tPos.z, 3);
                if (dist <= (leg.type == LegendType.VASILY ? 16.0 : 9.0)) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, leg.type.element, 1.5f, 90, leg.type.id + "_" + time);
                }
            }
            case COCIJO -> {
                leg.skillTimer = 110;
                if (leg.wardHitsLeft <= 0) {
                    leg.wardHitsMax = 34;
                    leg.wardHitsLeft = 34;
                    AuraState ma = GenshinAttachments.getAura(mob);
                    ma.grantShield(Element.ELECTRO, 320.0f, 400, "cocijo");
                    ElementalCombatEngine.syncEntityAura(world, mob, ma);
                    AbilityVfxEngine.playShieldDome(world, mob, Element.ELECTRO, 2.8f);
                    GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.6, mPos.z,
                            "⚡ COCIJO: REFLECTION SHELL (34 HITS)!", 0xFFD488FF, true, true);
                } else {
                    AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.ELECTRO, 6.5f, 0.50f);
                    if (dist <= 6.8) {
                        target.hurtServer(world, world.damageSources().mobAttack(mob), 9.0f);
                        ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ELECTRO, 1.0f, 90, "cocijo_spin");
                    }
                }
            }
            case SAPPHO -> {
                leg.skillTimer = 60;
                leg.mechanicGauge = Math.min(leg.mechanicGaugeMax, leg.mechanicGauge + 25);
                boolean cresc = leg.mechanicGauge >= leg.mechanicGaugeMax;
                if (cresc) leg.mechanicGauge = 0;
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.25, mPos.z, Element.CRYO, cresc ? 9.0f : 6.5f, 0.50f);
                ElementalCombatEngine.freezeWaterLayerAround(world, mPos.x, mPos.y, mPos.z, cresc ? 5 : 4);
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.0f, 1.4f);
                if (dist <= (cresc ? 12.0 : 8.5)) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), cresc ? 12.0f : 8.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.CRYO, 1.5f, 90, "sappho_cryo");
                }
            }
            case BALACHKO -> {
                leg.skillTimer = 85;
                dashToward(mob, mPos, tPos, 1.15);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.2, mPos.z, Element.PYRO, 5.2f, 0.45f);
                // Balachko enters Shadow Cloak and summons Shadow Clones (linked to THIS ONE Local Legend encounter, max 2 active!)
                if (RNG.nextDouble() < 0.55) {
                    mob.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 65, 0, false, false, false));
                    spawnCustomLegendSummon(world, leg, mob, EntityTypes.WITHER_SKELETON, "Balachko Shadow Clone", 240.0);
                }
                if (dist <= 6.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 10.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.PYRO, 1.5f, 90, "balachko_blade");
                }
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z, "🔥 BALACHKO: SHADOW BLITZ!", 0xFFFF5538, true, true);
            }
            case HE_NEVER_DIES -> {
                leg.skillTimer = 115;
                leg.mechanicChargeTicks = 60;
                leg.mechanicChargeMaxTicks = 60;
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.HOGLIN_ANGRY, SoundSource.HOSTILE, 1.3f, 0.7f);
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z,
                        "⚠ CHARGING MEGA TACKLE! Interrupt w/ Geo/Heavy!", 0xFFFFCC44, true, true);
            }
            case CIHUACOATL -> {
                // Dendro Grapple Leap + Toxic Spore Rings!
                leg.skillTimer = 70;
                leg.mechanicChargeTicks = 30;
                leg.mechanicChargeMaxTicks = 30;
                dashToward(mob, mPos, tPos, 0.95);
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.3, tPos.z, Element.DENDRO, 5.6f, 0.48f);
                if (dist <= 11.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.DENDRO, 1.5f, 90, "cihuacoatl_" + time);
                }
            }
            case TLATZACUILOTL -> {
                leg.skillTimer = 88;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(Element.GEO, 340.0f, 360, "tlatzacuilotl");
                    ElementalCombatEngine.syncEntityAura(world, mob, ma);
                    AbilityVfxEngine.playShieldDome(world, mob, Element.GEO, 2.7f);
                }
                dashToward(mob, mPos, tPos, 1.05);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.25, mPos.z, Element.GEO, 5.5f, 0.45f);
                if (dist <= 6.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 11.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.GEO, 1.5f, 90, "tlatz_slam");
                }
            }
            case ICHCAHUIPILLI -> {
                leg.skillTimer = 90;
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.ABYSS, 7.5f, 0.55f);
                world.sendParticles(ParticleTypes.WITCH, tPos.x, tPos.y + 1.0, tPos.z, 16, 0.6, 0.6, 0.6, 0.04);
                if (dist <= 14.0) {
                    leg.curseStackCounter = Math.min(6, leg.curseStackCounter + 1);
                    target.hurtServer(world, world.damageSources().magic(), 3.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ABYSS, 1.0f, 90, "wayob_curse");
                    PlayerGenshinData pd = GenshinAttachments.getPlayerData(target);
                    pd.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod(
                            "wayob_curse_dmg", "ichcahuipilli", true, false, null,
                            com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 220)
                            .dmgBonus(0.25 * leg.curseStackCounter));
                    GenshinNetworking.broadcastPopup(world, tPos.x, tPos.y + 2.3, tPos.z,
                            "✦ WAYOB CURSE ×" + leg.curseStackCounter + " (+" + (25 * leg.curseStackCounter) + "% DMG!)",
                            0xFFC878FF, true, true);
                }
            }
            case CHIMALLI -> {
                // Hydro Absorb Orbs + Hydro Shield (weak to Freeze/Cryo!)
                leg.skillTimer = 76;
                leg.hasOrbitingOrbs = true;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(Element.HYDRO, 300.0f, 360, "chimalli");
                    ElementalCombatEngine.syncEntityAura(world, mob, ma);
                    AbilityVfxEngine.playShieldDome(world, mob, Element.HYDRO, 2.7f);
                }
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.3, tPos.z, Element.HYDRO, 5.4f, 0.46f);
                if (dist <= 13.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.HYDRO, 1.5f, 90, "chimalli_orb");
                }
            }
            case ATLATL -> {
                leg.skillTimer = 105;
                leg.mechanicChargeTicks = 50;
                leg.mechanicChargeMaxTicks = 50;
                leg.parryWindowTicks = 50;
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z,
                        "⚠ ATLATL EARTH SLAM! Shield-Parry or Geo/Heavy!", 0xFFFFD866, true, true);
            }

            // === NATLAN 5.2 ===
            case RILAI -> {
                // Fusion Nova: Cryo + Pyro dual meteor blasts!
                leg.skillTimer = 64;
                leg.mechanicGauge = Math.min(leg.mechanicGaugeMax, leg.mechanicGauge + 30);
                boolean nova = leg.mechanicGauge >= leg.mechanicGaugeMax;
                if (nova) leg.mechanicGauge = 0;
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.2, tPos.z, Element.CRYO, nova ? 7.2f : 5.2f, 0.45f);
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.3, tPos.z, Element.PYRO, nova ? 6.2f : 4.4f, 0.45f);
                ElementalCombatEngine.freezeWaterLayerAround(world, tPos.x, tPos.y, tPos.z, 3);
                if (dist <= 14.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), nova ? 12.5f : 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.CRYO, 1.0f, 90, "rilai_cryo_" + time);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.PYRO, 1.0f, 90, "rilai_pyro_" + time);
                }
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.4, mPos.z, "❄🔥 RILAI: FUSION NOVA!", 0xFFB0EEFF, true, true);
            }
            case FALLEN_DAWNSTAR -> {
                // Obsidian Cryo/Abyss storm shield (broken by Pyro!)
                leg.skillTimer = 78;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(Element.CRYO, 320.0f, 360, "fallen_dawnstar");
                    ElementalCombatEngine.syncEntityAura(world, mob, ma);
                    AbilityVfxEngine.playShieldDome(world, mob, Element.ABYSS, 2.8f);
                }
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.3, tPos.z, Element.ABYSS, 6.0f, 0.50f);
                if (dist <= 13.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.CRYO, 1.5f, 90, "dawnstar_" + time);
                }
            }
            case POTAPO -> {
                // Healing Solidarity trial: drains HP while granting +45% DMG bonus + Spirit Smite at 5 stacks!
                leg.skillTimer = 85;
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.HYDRO, 7.0f, 0.50f);
                if (dist <= 14.0) {
                    target.hurtServer(world, world.damageSources().magic(), 4.5f);
                    PlayerGenshinData pd = GenshinAttachments.getPlayerData(target);
                    if (target.getHealth() >= target.getMaxHealth() * 0.70f) {
                        leg.solidarityStacks = Math.min(5, leg.solidarityStacks + 1);
                        pd.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod(
                                "potapo_solidarity", "potapo", true, false, null,
                                com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 160).dmgBonus(0.45));
                        if (leg.solidarityStacks >= 5) {
                            leg.solidarityStacks = 0;
                            mob.hurtServer(world, world.damageSources().playerAttack(target), 450.0f);
                            fireDirectionalBeam(world, tPos, mPos, 0x70EEFF, 16.0);
                            GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.6, mPos.z,
                                    "★ SPIRIT SMITE! (-450 HP!)", 0xFF70EEFF, true, true);
                        } else {
                            GenshinNetworking.broadcastPopup(world, tPos.x, tPos.y + 2.3, tPos.z,
                                    "✦ SOLIDARITY " + leg.solidarityStacks + "/5 (+45% DMG!)", 0xFF70EEFF, true, true);
                        }
                    }
                }
            }
            case TUPAYO -> {
                // Anemo updrafts (grants Levitation!) + soaring wind lance + Anemo barrier!
                leg.skillTimer = 70;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield() && RNG.nextDouble() < 0.45) {
                    ma.grantShield(Element.ANEMO, 240.0f, 300, "tupayo");
                    ElementalCombatEngine.syncEntityAura(world, mob, ma);
                    AbilityVfxEngine.playShieldDome(world, mob, Element.ANEMO, 2.6f);
                }
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.ANEMO, 7.5f, 0.50f);
                if (dist <= 11.0) {
                    target.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 26, 2, true, false, true));
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 8.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ANEMO, 1.5f, 90, "tupayo_gale");
                }
            }
            case IRONBEARD -> {
                leg.skillTimer = 105;
                leg.mechanicChargeTicks = 52;
                leg.mechanicChargeMaxTicks = 52;
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z,
                        "⚠ IRONBEARD MOLTEN HAMMER! Interrupt w/ Geo/Heavy!", 0xFFFF7838, true, true);
            }
            case BRONZELOCK -> {
                leg.skillTimer = 72;
                Element atkEl = leg.adaptedElement != null ? leg.adaptedElement : Element.GEO;
                fireDirectionalBeam(world, mPos, tPos, atkEl.rgbColor() & 0xFFFFFF, 16.0);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, atkEl, 6.2f, 0.48f);
                if (dist <= 13.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 10.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, atkEl, 1.5f, 90, "bronzelock_" + time);
                }
            }

            // === NATLAN 5.5 ===
            case THE_PEAK -> {
                leg.skillTimer = 115;
                leg.mechanicChargeTicks = 60;
                leg.mechanicChargeMaxTicks = 60;
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.3f, 0.75f);
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.6, mPos.z,
                        "⚠ SAURIAN STOMP CHARGING! Break w/ Geo/Overload!", 0xFFD888FF, true, true);
            }
            case BATTLEGOAT_IRONCLAW -> {
                // Coordinated twin ram-charge! Bait Battlegoat & Ironclaw into colliding to stun & deal -360 self-damage!
                leg.skillTimer = 64;
                leg.duoChargeWindowTicks = 32;
                for (Mob twin : aliveLoaded) {
                    dashToward(twin, twin.position(), tPos, 1.35);
                    AbilityVfxEngine.playShockwave(world, twin.getX(), twin.getY() + 0.25, twin.getZ(), Element.GEO, 5.0f, 0.44f);
                }
                if (dist <= 7.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 10.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.PYRO, 1.0f, 90, "battlegoat_" + time);
                }
            }
            case INFINITESIMAL -> {
                leg.skillTimer = 50;
                leg.mechanicGauge = Math.min(leg.mechanicGaugeMax, leg.mechanicGauge + 25);
                boolean over = leg.mechanicGauge >= leg.mechanicGaugeMax;
                if (over) leg.mechanicGauge = 0;
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.15, mPos.z, Element.GEO, over ? 8.5f : 6.5f, 0.42f);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.20, mPos.z, Element.ELECTRO, over ? 7.0f : 5.0f, 0.42f);
                if (dist <= (over ? 9.5 : 7.5)) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), over ? 12.0f : 9.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ELECTRO, 1.0f, 90, "infinitesimal_" + time);
                }
            }
            case REJI -> {
                // Crystal Marksman: deflectable Geo crystal barrage (blocking with a Minecraft Shield OR Genshin Elemental Shield reflects -240 HP + Stun!)
                leg.skillTimer = 64;
                leg.parryWindowTicks = 36;
                fireDirectionalBeam(world, mPos, tPos, 0xF4D058, 18.0);
                if (dist <= 16.0) {
                    if (isPlayerShieldedOrBlocking(target)) {
                        mob.hurtServer(world, world.damageSources().playerAttack(target), 240.0f);
                        leg.stunnedTicks = 60;
                        leg.stunnedMaxTicks = 60;
                        world.playSound(null, tPos.x, tPos.y, tPos.z, SoundEvents.SHIELD_BLOCK.value(), SoundSource.PLAYERS, 1.1f, 1.25f);
                        GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z,
                                "★ CRYSTAL BULLET DEFLECTED! (-240 HP)", 0xFF88FFAA, true, true);
                    } else {
                        target.hurtServer(world, world.damageSources().mobAttack(mob), 10.0f);
                        ElementalCombatEngine.applyExternalElement(world, target, mob, Element.GEO, 1.5f, 90, "reji_shot");
                    }
                }
            }
            case TUPUS_LUSHNESS -> {
                leg.skillTimer = 78;
                if (leg.wardHitsLeft <= 0) {
                    leg.wardHitsMax = 28;
                    leg.wardHitsLeft = 28;
                    AuraState ma = GenshinAttachments.getAura(mob);
                    ma.grantShield(Element.ABYSS, 340.0f, 400, "tupus_lushness");
                    ElementalCombatEngine.syncEntityAura(world, mob, ma);
                    AbilityVfxEngine.playShieldDome(world, mob, Element.ABYSS, 2.8f);
                    GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.6, mPos.z,
                            "✦ VOID WARD ACTIVE (28 HITS · Nightsoul 3×)!", 0xFFC878FF, true, true);
                }
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.3, tPos.z, Element.ELECTRO, 6.2f, 0.48f);
                if (dist <= 13.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ELECTRO, 1.5f, 90, "tupu_arc");
                }
            }

            // === NATLAN 5.8 ===
            case TENOCHTZITOC -> {
                // Mare Jivari Flame-Abyssal Inferno + Trick-Hat Shield!
                leg.skillTimer = 64;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield() && RNG.nextDouble() < 0.45) {
                    ma.grantShield(Element.PYRO, 340.0f, 340, "tenochtzitoc");
                    ElementalCombatEngine.syncEntityAura(world, mob, ma);
                    AbilityVfxEngine.playShieldDome(world, mob, Element.PYRO, 2.8f);
                }
                dashToward(mob, mPos, tPos, 1.10);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.25, mPos.z, Element.PYRO, 7.2f, 0.50f);
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.25, tPos.z, Element.ABYSS, 4.8f, 0.45f);
                if (dist <= 11.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 10.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.PYRO, 1.5f, 90, "tenoch_pyro_" + time);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ABYSS, 1.0f, 90, "tenoch_abyss_" + time);
                }
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z, "🔥 MARE JIVARI ASH FLARE!", 0xFFFF5830, true, true);
            }

            // === NOD-KRAI (6.0 - 6.3) ===
            case SIGURD -> {
                // Bell of Mourning Echoes: Wild Hunt Gray HP + acoustic Electro/Abyss rings + Mourning Echo summons!
                leg.skillTimer = 66;
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 1.3f, 0.72f);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.4, mPos.z, Element.ELECTRO, 8.0f, 0.54f);
                if (RNG.nextDouble() < 0.40) {
                    spawnCustomLegendSummon(world, leg, mob, EntityTypes.STRAY, "Sigurd's Mourning Echo", 220.0);
                }
                if (dist <= 9.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ELECTRO, 1.5f, 90, "sigurd_bell");
                }
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z, "🔔 MOURNING ECHO!", 0xFFC488FF, true, true);
            }
            case CRAB_TSAR -> {
                leg.skillTimer = 82;
                leg.hasOrbitingOrbs = true;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(Element.HYDRO, 360.0f, 380, "crab_tsar");
                    ElementalCombatEngine.syncEntityAura(world, mob, ma);
                    AbilityVfxEngine.playShieldDome(world, mob, Element.HYDRO, 3.0f);
                }
                if (RNG.nextDouble() < 0.45) {
                    spawnCustomLegendSummon(world, leg, mob, EntityTypes.SILVERFISH, "Tsar Mirror Crab", 180.0);
                }
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.HYDRO, 6.8f, 0.50f);
                if (dist <= 9.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 10.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.HYDRO, 1.5f, 90, "crab_tsar_" + time);
                }
            }
            case RASKOLNIKOV -> {
                leg.skillTimer = 68;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(Element.ABYSS, 340.0f, 360, "raskolnikov");
                    ElementalCombatEngine.syncEntityAura(world, mob, ma);
                    AbilityVfxEngine.playShieldDome(world, mob, Element.ABYSS, 2.5f);
                }
                dashToward(mob, mPos, tPos, 1.20);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.25, mPos.z, Element.ELECTRO, 5.4f, 0.44f);
                if (dist <= 7.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 10.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ABYSS, 1.5f, 90, "raskolnikov_" + time);
                }
            }
            case MANDRAGORA -> {
                // Hexadecatonic Mandragora: 135% Dendro RES (heals slightly if hit by Dendro!) + Sporebloom bursts!
                leg.skillTimer = 64;
                leg.hasOrbitingOrbs = true;
                leg.mechanicGauge = Math.min(leg.mechanicGaugeMax, leg.mechanicGauge + 25);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.DENDRO, 7.5f, 0.52f);
                world.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, mPos.x, mPos.y + 1.4, mPos.z, 26, 2.4, 1.2, 2.4, 0.05);
                if (dist <= 9.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.DENDRO, 1.5f, 90, "mandragora_spore");
                }
            }
            case HILJETTA -> {
                leg.skillTimer = 58;
                leg.mechanicGauge = Math.min(leg.mechanicGaugeMax, leg.mechanicGauge + 25);
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield() && leg.mechanicGauge >= 75) {
                    ma.grantShield(Element.CRYO, 260.0f, 320, "hiljetta");
                    ElementalCombatEngine.syncEntityAura(world, mob, ma);
                    AbilityVfxEngine.playShieldDome(world, mob, Element.CRYO, 2.5f);
                }
                dashToward(mob, mPos, tPos, 1.20);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.25, mPos.z, Element.CRYO, 6.0f, 0.46f);
                ElementalCombatEngine.freezeWaterLayerAround(world, mPos.x, mPos.y, mPos.z, 3);
                if (dist <= 8.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.CRYO, 1.5f, 90, "hiljetta_wave");
                }
            }
            case HOMESICK_WOLF -> {
                // Night-Realm Lone Wolf: Wild Hunt Gray HP + relentless howl + Abyssal corrosion bleed rush!
                leg.skillTimer = 62;
                dashToward(mob, mPos, tPos, 1.35);
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.2f, 0.75f);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.ABYSS, 6.2f, 0.48f);
                if (dist <= 7.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 11.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ABYSS, 1.5f, 90, "lone_wolf_claw");
                }
            }

            // === MONDSTADT / TEMPLE OF SPACE (6.5) ===
            case CHURLDRIC -> {
                leg.skillTimer = 60;
                leg.mechanicGauge = Math.min(leg.mechanicGaugeMax, leg.mechanicGauge + 25);
                dashToward(mob, mPos, tPos, 1.15);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.ANEMO, 6.8f, 0.48f);
                ElementalCombatEngine.freezeWaterLayerAround(world, mPos.x, mPos.y, mPos.z, 3);
                if (dist <= 8.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ANEMO, 1.5f, 90, "churldric_gale");
                }
            }
            case MAHA_VASUDEVAYAPUTRA -> {
                // Temple of Space Cosmic Guardian: Photo + Abyss Astral Ward + dual astral beams!
                leg.skillTimer = 68;
                Element el = ((time / 70) % 2 == 0) ? Element.PHOTO : Element.ABYSS;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(el, 380.0f, 360, "maha_vasudevayaputra");
                    ElementalCombatEngine.syncEntityAura(world, mob, ma);
                    AbilityVfxEngine.playShieldDome(world, mob, el, 3.0f);
                }
                fireDirectionalBeam(world, mPos, tPos, el.rgbColor() & 0xFFFFFF, 18.0);
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.3, tPos.z, el, 6.2f, 0.50f);
                if (dist <= 16.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 10.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, el, 1.5f, 90, "maha_" + el.id());
                }
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.6, mPos.z, "✦ ASTRAL CONVERGENCE!", 0xFFFFEE88, true, true);
            }
        }
    }

    private static void unleashChargedFinisher(ServerLevel world, Mob mob, ActiveLegend leg, ServerPlayer target,
                                               Vec3 mPos, Vec3 tPos, double dist) {
        if (leg.type == LegendType.CHIZHANG_RULERS) {
            // If a twin fell and wasn't interrupted in time, resurrect the fallen twin at 50% HP inside the SAME encounter!
            if (leg.memberUuids.size() < 2) {
                BlockPos revivePos = mob.blockPosition().offset(2, 0, 2);
                Mob revived = createConfiguredLegendBody(world, revivePos, leg.type, leg.encounterId,
                        LOCAL_LEGEND_MAX_HP * 0.5, leg.despawnAtDayTime, 1);
                if (revived != null) {
                    revived.setHealth((float) (LOCAL_LEGEND_MAX_HP * 0.25));
                    leg.memberUuids.add(revived.getUUID());
                    MEMBER_TO_ENCOUNTER.put(revived.getUUID(), leg.encounterId);
                    world.addFreshEntity(revived);
                    leg.bossBar.setName(buildBossBarTitle(leg.type, leg.memberUuids.size()));
                    AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.4, mPos.z, Element.GEO, 7.2f, 0.55f);
                    GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.6, mPos.z,
                            "★ FALLEN TWIN RESURRECTED!", 0xFFFF8844, true, true);
                    return;
                }
            }
            mob.setHealth(Math.min(mob.getMaxHealth(), mob.getHealth() + 450.0f));
            AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.4, mPos.z, Element.GEO, 7.0f, 0.55f);
            GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.6, mPos.z, "★ TWIN REVIVED (+450 HP)!", 0xFFFF8844, true, true);
            return;
        }
        dashToward(mob, mPos, tPos, 1.45);
        AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, leg.type.element, 7.2f, 0.54f);
        world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.25f, 0.85f);
        if (dist <= 8.5) {
            target.hurtServer(world, world.damageSources().mobAttack(mob), 14.0f);
            ElementalCombatEngine.applyExternalElement(world, target, mob, leg.type.element, 1.5f, 90, leg.type.id + "_finisher");
        }
        String msg = switch (leg.type) {
            case HE_NEVER_DIES -> "★ MEGA TACKLE!";
            case THE_PEAK -> "★ SAURIAN STOMP!";
            case LUACHRA -> "★ BRILLIANT SURGE!";
            case IRONBEARD -> "★ MOLTEN CRATER!";
            default -> "★ SEISMIC SLAM!";
        };
        GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z, msg, 0xFFFFB044, true, true);
    }

    private static boolean isPlayerShieldedOrBlocking(ServerPlayer target) {
        if (target == null) return false;
        if (target.isBlocking()) return true;
        AuraState playerAura = GenshinAttachments.getAuraIfPresent(target);
        return playerAura != null && playerAura.hasShield();
    }

    private static void dashToward(Mob mob, Vec3 from, Vec3 to, double speed) {
        Vec3 dir = to.subtract(from);
        double len = Math.max(0.1, dir.length());
        mob.setDeltaMovement((dir.x / len) * speed, 0.30, (dir.z / len) * speed);
        mob.syncVelocity = true;
    }

    private static void fireDirectionalBeam(ServerLevel world, Vec3 from, Vec3 to, int rgb, double maxLen) {
        Vec3 diff = to.add(0, 1.0, 0).subtract(from.add(0, 1.3, 0));
        float yaw = (float) Math.atan2(diff.x, diff.z);
        float pitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                from.x, from.y + 1.3, from.z, yaw, pitch, (float) Math.min(maxLen, Math.max(3.0, diff.length())),
                0.50f, rgb, 1);
    }

    /** Called when a Local Legend takes a hit (resets its 1-week despawn timer + handles Cocijo Reflection, Charge Interrupts, Bronzelock Adaptation, Mandragora Dendro RES!). */
    public static void onLegendDamaged(ServerLevel world, LivingEntity victim, LivingEntity attacker, Element hitEl, boolean isBlunt) {
        resetDespawnTimer(world, victim);
        ActiveLegend leg = findEncounterForMob(victim);
        if (leg == null) return;

        // 1. Cocijo 34-Hit Electro Reflection Shell & Tupu's Lushness 28-Hit Nightsoul Void Ward!
        if (leg.type == LegendType.COCIJO && leg.wardHitsLeft > 0) {
            int dec = (hitEl == Element.CRYO || hitEl == Element.PYRO || hitEl == Element.DENDRO) ? 2 : 1;
            leg.wardHitsLeft = Math.max(0, leg.wardHitsLeft - dec);
            if (attacker != null && attacker.isAlive() && attacker.distanceToSqr(victim) <= 144.0) {
                attacker.hurtServer(world, world.damageSources().mobAttack(victim), 2.5f);
                ElementalCombatEngine.applyExternalElement(world, attacker, victim, Element.ELECTRO, 0.5f, 90, "cocijo_reflect");
                world.sendParticles(ParticleTypes.ELECTRIC_SPARK, attacker.getX(), attacker.getY() + 1.0, attacker.getZ(), 8, 0.35, 0.4, 0.35, 0.06);
            }
            if (leg.wardHitsLeft == 0) {
                triggerWardShatter(world, victim, leg);
            }
        } else if (leg.type == LegendType.TUPUS_LUSHNESS && leg.wardHitsLeft > 0 && hitEl != null && hitEl != Element.PHYSICAL) {
            int dec = isNightsoulAttack(attacker) ? 3 : 1;
            leg.wardHitsLeft = Math.max(0, leg.wardHitsLeft - dec);
            if (leg.wardHitsLeft == 0) {
                triggerWardShatter(world, victim, leg);
            }
        }

        // 2. Interruptible charge attacks (He Never Dies, The Peak, Luachra, Ironbeard, Atlatl, Cihuacoatl, Chizhang Revive) -> 4s Stun!
        if (leg.mechanicChargeTicks > 0 && (isBlunt || hitEl == Element.GEO || hitEl == Element.PYRO || hitEl == Element.ELECTRO)) {
            leg.mechanicChargeTicks = 0;
            leg.parryWindowTicks = 0;
            leg.stunnedTicks = 80;
            leg.stunnedMaxTicks = 80;
            world.playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.85f, 1.25f);
            GenshinNetworking.broadcastPopup(world, victim.getX(), victim.getY() + 2.6, victim.getZ(),
                    "★ INTERRUPTED & STUNNED!", 0xFF88FFAA, true, true);
        }

        // 2B. Sonar Stealth expose (Dobharcu & Fading Veteran): elemental hit during sonar cloak reveals & stuns!
        if ((leg.type == LegendType.DOBHARCU || leg.type == LegendType.FADING_VETERAN)
                && leg.sonarStealthTicks > 0 && hitEl != null && hitEl != Element.PHYSICAL) {
            leg.sonarStealthTicks = 0;
            victim.removeEffect(MobEffects.INVISIBILITY);
            leg.stunnedTicks = Math.max(leg.stunnedTicks, 55);
            leg.stunnedMaxTicks = Math.max(leg.stunnedMaxTicks, 55);
            GenshinNetworking.broadcastPopup(world, victim.getX(), victim.getY() + 2.5, victim.getZ(),
                    "★ SONAR CLOAK BROKEN!", 0xFF88FFAA, true, true);
        }

        // 3. Chimalli's Shade: Cryo shatters its Hydro Absorb Orbs for massive bonus damage!
        if (leg.type == LegendType.CHIMALLI && hitEl == Element.CRYO) {
            victim.setHealth(Math.max(1f, victim.getHealth() - 120.0f));
            GenshinNetworking.broadcastPopup(world, victim.getX(), victim.getY() + 2.5, victim.getZ(),
                    "❄ HYDRO ORB SHATTERED (-120 HP)!", 0xFF99EEFF, true, true);
        }

        // 3B. Chassanion: Electro/Cryo/Dendro pops orbiting Hydro Bubble Bombs!
        if (leg.type == LegendType.CHASSANION && (hitEl == Element.ELECTRO || hitEl == Element.CRYO || hitEl == Element.DENDRO)) {
            leg.mechanicGauge = Math.max(0, leg.mechanicGauge - 25);
            victim.setHealth(Math.max(1f, victim.getHealth() - 85.0f));
            GenshinNetworking.broadcastPopup(world, victim.getX(), victim.getY() + 2.4, victim.getZ(),
                    "💧 BUBBLE POP (-85 HP)!", 0xFF88EEFF, true, true);
        }

        // 3C. Rage / Frost / Crescendo / Spore gauge counter-drains!
        if ((leg.type == LegendType.VIVIANNE || leg.type == LegendType.NINIANNE)
                && (hitEl == Element.PYRO || hitEl == Element.DENDRO || hitEl == Element.CRYO)) {
            leg.mechanicGauge = Math.max(0, leg.mechanicGauge - 20);
        } else if ((leg.type == LegendType.SAPPHO || leg.type == LegendType.HILJETTA || leg.type == LegendType.CHURLDRIC)
                && (hitEl == Element.PYRO || hitEl == Element.ELECTRO)) {
            leg.mechanicGauge = Math.max(0, leg.mechanicGauge - 22);
        } else if (leg.type == LegendType.MANDRAGORA && (hitEl == Element.PYRO || hitEl == Element.ELECTRO)) {
            leg.mechanicGauge = Math.max(0, leg.mechanicGauge - 25);
            victim.setHealth(Math.max(1f, victim.getHealth() - 60.0f));
        }

        // 4. Bronzelock: adapts to repeated hits of the same element (heals back part of damage until player swaps elements!)
        if (leg.type == LegendType.BRONZELOCK && hitEl != null && hitEl != Element.PHYSICAL) {
            if (hitEl == leg.adaptedElement) {
                leg.adaptedHitCount++;
                if (leg.adaptedHitCount >= 4) {
                    victim.setHealth(Math.min(victim.getMaxHealth(), victim.getHealth() + 30.0f));
                    if (leg.adaptedHitCount % 4 == 0) {
                        GenshinNetworking.broadcastPopup(world, victim.getX(), victim.getY() + 2.5, victim.getZ(),
                                "🛡 ADAPTED TO " + hitEl.displayName().toUpperCase() + "! Switch Element!", 0xFFFFCC66, true, true);
                    }
                }
            } else {
                leg.adaptedElement = hitEl;
                leg.adaptedHitCount = 1;
            }
        }

        // 5. Hexadecatonic Mandragora: 135% Dendro RES resists Dendro hits strongly!
        if (leg.type == LegendType.MANDRAGORA && hitEl == Element.DENDRO) {
            victim.setHealth(Math.min(victim.getMaxHealth(), victim.getHealth() + 45.0f));
        }

        // 6. Crab Tsar: Dendro detonates Hermit Seeds, shattering its Hydro Mirror Shield for -260 bonus HP!
        if (leg.type == LegendType.CRAB_TSAR && hitEl == Element.DENDRO) {
            AuraState va = GenshinAttachments.getAura(victim);
            if (va.hasShield()) {
                va.clearShield();
                ElementalCombatEngine.syncEntityAura(world, victim, va);
            }
            victim.setHealth(Math.max(1f, victim.getHealth() - 260.0f));
            leg.stunnedTicks = Math.max(leg.stunnedTicks, 55);
            leg.stunnedMaxTicks = Math.max(leg.stunnedMaxTicks, 55);
            GenshinNetworking.broadcastPopup(world, victim.getX(), victim.getY() + 2.5, victim.getZ(),
                    "🌿 HERMIT SEED DETONATED (-260 HP)!", 0xFF88FF66, true, true);
        }

        // 7. Last Survivor of Tenochtzitoc & Raskolnikov: Electro-Charged / Lunar-Charged shatters hats/barrier!
        if ((leg.type == LegendType.TENOCHTZITOC || leg.type == LegendType.RASKOLNIKOV)
                && (hitEl == Element.ELECTRO || hitEl == Element.HYDRO)) {
            AuraState va = GenshinAttachments.getAuraIfPresent(victim);
            if (va != null && ((hitEl == Element.ELECTRO && va.hasAura(Element.HYDRO))
                    || (hitEl == Element.HYDRO && va.hasAura(Element.ELECTRO)))) {
                va.clearShield();
                ElementalCombatEngine.syncEntityAura(world, victim, va);
                victim.setHealth(Math.max(1f, victim.getHealth() - 220.0f));
                leg.stunnedTicks = Math.max(leg.stunnedTicks, 50);
                leg.stunnedMaxTicks = Math.max(leg.stunnedMaxTicks, 50);
                GenshinNetworking.broadcastPopup(world, victim.getX(), victim.getY() + 2.5, victim.getZ(),
                        "⚡ ELECTRO-CHARGED BREAK (-220 HP)!", 0xFFD888FF, true, true);
            }
        }
    }

    /**
     * Handles death of ANY member of a Local Legend encounter (main boss, duo twin, slime split copy, or summon).
     * Rewards are granted ONCE strictly when the LAST living copy & summon of the encounter is defeated!
     */
    public static void onLegendKilled(ServerLevel world, LivingEntity mob, ServerPlayer killer) {
        ActiveLegend leg = findEncounterForMob(mob);
        if (leg == null) {
            if (!mob.entityTags().contains(LEGEND_TAG) || mob.entityTags().contains(SUMMON_TAG) || mob.entityTags().contains(SLIME_SPLIT_TAG)) {
                return;
            }
            // Untracked legacy standalone legend fallback
            LegendType fallbackType = parseTypeTag(mob.entityTags());
            if (fallbackType == null) fallbackType = LegendType.ROCKY_AVILDSEN;
            ActiveLegend temp = new ActiveLegend(mob.getUUID(), mob.getUUID(), world.dimension().identifier().toString(),
                    fallbackType, mob.getX(), mob.getY(), mob.getZ(), currentOverworldDayTime(world), 0L);
            grantEncounterRewards(world, temp, killer, mob.getX(), mob.getY() + 0.6, mob.getZ());
            return;
        }

        if (killer != null) {
            leg.lastKillerUuid = killer.getUUID();
        }
        leg.lastX = mob.getX();
        leg.lastY = mob.getY();
        leg.lastZ = mob.getZ();

        // Slime Local Legends (size > 1) will split into smaller copies 20 ticks later in AbstractCubeMob.remove()!
        boolean willSplit = (mob instanceof AbstractCubeMob cube && cube.getSize() > 1);
        if (willSplit) {
            leg.pendingSplits++;
            leg.pendingSplitExpiryTick = world.getGameTime() + 45L;
            leg.memberUuids.remove(mob.getUUID());
            // Keep MEMBER_TO_ENCOUNTER until AbstractCubeMob.remove() finishes so registerSlimeSplitChild finds `leg`!
            GenshinNetworking.broadcastPopup(world, mob.getX(), mob.getY() + 1.8, mob.getZ(),
                    "💧 SPLITTING! Defeat all copies!", 0xFF66E4FF, true, true);
            return;
        }

        leg.memberUuids.remove(mob.getUUID());
        MEMBER_TO_ENCOUNTER.remove(mob.getUUID());

        if (!checkEncounterDefeated(world, leg, mob.getX(), mob.getY() + 0.6, mob.getZ())) {
            int left = leg.memberUuids.size() + leg.pendingSplits;
            if (left > 0) {
                leg.bossBar.setName(buildBossBarTitle(leg.type, Math.max(1, leg.memberUuids.size())));
                // Authentic duo/summon defeat reactions inside the unified encounter:
                if (leg.type == LegendType.CHIZHANG_RULERS && !leg.usedRevivePhase && leg.memberUuids.size() == 1) {
                    leg.usedRevivePhase = true;
                    leg.mechanicChargeTicks = 75;
                    GenshinNetworking.broadcastPopup(world, mob.getX(), mob.getY() + 2.2, mob.getZ(),
                            "⚠ SURVIVING TWIN REVIVING! Interrupt w/ Heavy/Geo!", 0xFFFFAA44, true, true);
                } else if (leg.type == LegendType.BALACHKO && mob.entityTags().contains(SUMMON_TAG)) {
                    // Clearing Balachko's Shadow Clone breaks his stealth cloak & briefly stuns him!
                    for (UUID mid : leg.memberUuids) {
                        Entity e = world.getEntity(mid);
                        if (e instanceof Mob boss && !boss.entityTags().contains(SUMMON_TAG)) {
                            boss.removeEffect(MobEffects.INVISIBILITY);
                        }
                    }
                    leg.stunnedTicks = Math.max(leg.stunnedTicks, 40);
                    GenshinNetworking.broadcastPopup(world, mob.getX(), mob.getY() + 2.0, mob.getZ(),
                            "★ SHADOW CLONE BROKEN! BALACHKO EXPOSED!", 0xFF88FFAA, true, true);
                } else {
                    GenshinNetworking.broadcastPopup(world, mob.getX(), mob.getY() + 1.8, mob.getZ(),
                            "✦ " + left + " remaining (" + leg.type.displayName + ")!", 0xFFFFE066, true, true);
                }
            }
        }
    }

    private static boolean checkEncounterDefeated(ServerLevel world, ActiveLegend leg, double rx, double ry, double rz) {
        if (!isEncounterDefeated(leg.memberUuids.size(), leg.pendingSplits, leg.rewardsGranted)) {
            return false;
        }
        ServerPlayer killer = (leg.lastKillerUuid != null && world.getServer() != null)
                ? world.getServer().getPlayerList().getPlayer(leg.lastKillerUuid) : null;
        grantEncounterRewards(world, leg, killer, rx, ry, rz);
        UUID defeatedId = leg.encounterId;
        cleanupEncounterReferences(leg);
        ACTIVE_LEGENDS.remove(defeatedId);
        if (StygianDomainManager.isStygianDomain(world)) {
            StygianDomainManager.onLegendEncounterDefeated(world, defeatedId, killer);
        }
        if (world.getServer() != null) {
            syncLegendHudToPlayers(world.getServer());
        }
        return true;
    }

    /** Cleanly removes a Local Legend encounter (and all its live members/summons & BossBar) by encounterId (used on Stygian arena reset). */
    public static void removeEncounterById(ServerLevel world, UUID encounterId) {
        if (encounterId == null) return;
        ActiveLegend leg = ACTIVE_LEGENDS.remove(encounterId);
        if (leg == null) return;
        if (world != null) {
            for (UUID mid : new ArrayList<>(leg.memberUuids)) {
                Entity e = world.getEntity(mid);
                if (e != null) {
                    if (e instanceof LivingEntity le) stripLegendTags(le);
                    e.discard();
                }
            }
        }
        cleanupEncounterReferences(leg);
    }

    /** Spawns a random (or specified) 2,500 HP Local Legend inside the Stygian Domain arena rising out of a purple portal! */
    public static UUID spawnLocalLegendForStygianArena(ServerLevel arena, double sx, double sy, double sz,
                                                       LegendType type, ServerPlayer target) {
        if (arena == null) return null;
        if (type == null) type = LegendType.values()[RNG.nextInt(LegendType.values().length)];
        BlockPos pos = new BlockPos((int) Math.floor(sx), (int) Math.floor(sy), (int) Math.floor(sz));
        boolean duo = isDuoLegend(type);
        double bodyHp = duo ? (LOCAL_LEGEND_MAX_HP * 0.5) : LOCAL_LEGEND_MAX_HP;
        UUID encounterId = UUID.randomUUID();
        long nowDayTime = currentOverworldDayTime(arena);
        long despawnAt = computeDespawnDeadline(nowDayTime);

        Mob primary = createConfiguredLegendBody(arena, pos, type, encounterId, bodyHp, despawnAt, duo ? 0 : -1);
        if (primary == null) return null;
        primary.snapTo(sx, sy, sz, RNG.nextFloat() * 360f, 0f);
        var fAttr = primary.getAttribute(Attributes.FOLLOW_RANGE);
        if (fAttr != null) fAttr.setBaseValue(96.0);
        if (target != null) primary.setTarget(target);

        ActiveLegend active = new ActiveLegend(encounterId, primary.getUUID(), arena.dimension().identifier().toString(),
                type, sx, sy, sz, nowDayTime, despawnAt);
        ACTIVE_LEGENDS.put(encounterId, active);
        MEMBER_TO_ENCOUNTER.put(primary.getUUID(), encounterId);

        AbyssalMoonManager.beginMobPortalEmergence(arena, primary);
        if (!arena.addFreshEntity(primary)) {
            AbyssalMoonManager.cancelMobPortalEmergence(primary.getUUID());
            ACTIVE_LEGENDS.remove(encounterId);
            MEMBER_TO_ENCOUNTER.remove(primary.getUUID());
            return null;
        }

        if (duo) {
            double px = sx + (sx > 0 ? -3.0 : 3.0);
            double pz = sz + (sz > 0 ? -2.0 : 2.0);
            Mob partner = createConfiguredLegendBody(arena, pos, type, encounterId, bodyHp, despawnAt, 1);
            if (partner != null) {
                partner.snapTo(px, sy, pz, RNG.nextFloat() * 360f, 0f);
                var pfAttr = partner.getAttribute(Attributes.FOLLOW_RANGE);
                if (pfAttr != null) pfAttr.setBaseValue(96.0);
                if (target != null) partner.setTarget(target);
                active.memberUuids.add(partner.getUUID());
                MEMBER_TO_ENCOUNTER.put(partner.getUUID(), encounterId);
                AbyssalMoonManager.beginMobPortalEmergence(arena, partner);
                if (arena.addFreshEntity(partner)) {
                    active.bossBar.setName(buildBossBarTitle(type, active.memberUuids.size()));
                } else {
                    AbyssalMoonManager.cancelMobPortalEmergence(partner.getUUID());
                    active.memberUuids.remove(partner.getUUID());
                    MEMBER_TO_ENCOUNTER.remove(partner.getUUID());
                }
            }
        }

        SandstormAndRimegrassManager.syncWorldZones(arena);
        return encounterId;
    }

    private static void cleanupEncounterReferences(ActiveLegend leg) {
        leg.bossBar.removeAllPlayers();
        for (UUID mid : leg.memberUuids) {
            MEMBER_TO_ENCOUNTER.remove(mid);
        }
        MEMBER_TO_ENCOUNTER.values().removeIf(encId -> encId.equals(leg.encounterId));
        leg.memberUuids.clear();
    }

    /** Awards massive thematic mob materials + THREE guaranteed random 5★ Artifacts + 1× Dust of Enlightenment ONCE per encounter! */
    private static void grantEncounterRewards(ServerLevel world, ActiveLegend leg, ServerPlayer killer,
                                              double x, double y, double z) {
        if (leg.rewardsGranted) return;
        leg.rewardsGranted = true;
        LegendType type = leg.type;
        leg.bossBar.removeAllPlayers();

        world.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, x, y + 0.5, z, 45, 1.4, 1.2, 1.4, 0.15);
        world.playSound(null, x, y, z, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.0f);

        // 1. Massive thematic Minecraft mob material drops!
        List<ItemStack> drops = buildMassiveMaterialDrops(type);
        for (ItemStack st : drops) {
            ItemEntity ie = new ItemEntity(world, x, y, z, st);
            ie.setDeltaMovement((RNG.nextDouble() - 0.5) * 0.25, 0.35, (RNG.nextDouble() - 0.5) * 0.25);
            world.addFreshEntity(ie);
        }

        // 2. THREE guaranteed random 5★ Artifacts + 1× Dust of Enlightenment + progression rewards!
        if (killer != null) {
            PlayerGenshinData data = GenshinAttachments.getPlayerData(killer);
            ArtifactSet[] sets = ArtifactSet.values();
            StringBuilder artSummary = new StringBuilder();
            for (int i = 0; i < GUARANTEED_FIVE_STAR_ARTIFACTS; i++) {
                ArtifactSet set = sets[RNG.nextInt(sets.length)];
                ArtifactInstance art = ArtifactGenerator.generateRandom(set, 5, RNG);
                data.artifacts.put(art.uuid, art);
                if (i > 0) artSummary.append(" · ");
                artSummary.append("5★ ").append(set.displayName()).append(" ").append(art.slot.name());
            }
            data.crowns += 1;
            data.talentBooks += 8;
            data.dustOfAzoth += 20;
            Element gemEl = (type.element == Element.PHYSICAL || type.element == Element.PHOTO || type.element == Element.ABYSS)
                    ? Element.GEO : type.element;
            data.addGems(gemEl, MinecraftProgressionMaterials.TIER_GEM, 2);
            for (Element el : Element.sevenElements()) {
                data.addGems(el, MinecraftProgressionMaterials.TIER_STONE, 2);
            }
            ItemStack fates = new ItemStack(ModItems.INTERTWINED_FATE, 2);
            if (!killer.getInventory().add(fates)) {
                world.addFreshEntity(new ItemEntity(world, x, y, z, fates));
            }
            ItemStack feather = new ItemStack(ModItems.DUST_OF_ENLIGHTENMENT, 1);
            if (!killer.getInventory().add(feather)) {
                world.addFreshEntity(new ItemEntity(world, x, y, z, feather));
            }
            // 10% chance to drop a random Genshin Impact Gadget from every Local Legend!
            com.genshincraft.item.GadgetEffectManager.tryDropRandomGadget(world, killer, x, y, z, "Local Legend: " + type.displayName, RNG);
            PartyManager.syncToClient(killer);

            killer.sendSystemMessage(Component.literal("★ LOCAL LEGEND DEFEATED [" + type.region + "]: " + type.displayName + "!")
                    .withStyle(s -> s.withColor(0xFFD740)));
            killer.sendSystemMessage(Component.literal("  ✦ Guaranteed 3× 5★ Artifacts: " + artSummary)
                    .withStyle(s -> s.withColor(0xFFEE88)));
            killer.sendSystemMessage(Component.literal("  ✦ Bonus Rewards: 1× Dust of Enlightenment (Substat Feather) + Massive Mob Materials + 1 Crown + 8 Talent Books + 2 Intertwined Fates + Elemental Gems!")
                    .withStyle(s -> s.withColor(0x88FFCC)));
        }
    }

    public static List<ItemStack> buildMassiveMaterialDrops(LegendType type) {
        List<ItemStack> list = new ArrayList<>();
        switch (type.element) {
            case PYRO -> {
                list.add(new ItemStack(Items.BLAZE_ROD, 32));
                list.add(new ItemStack(Items.GUNPOWDER, 64));
                list.add(new ItemStack(Items.REDSTONE, 64));
                list.add(new ItemStack(Items.GOLD_INGOT, 48));
            }
            case HYDRO -> {
                list.add(new ItemStack(Items.PRISMARINE_SHARD, 64));
                list.add(new ItemStack(Items.PRISMARINE_CRYSTALS, 48));
                list.add(new ItemStack(Items.SLIME_BALL, 64));
                list.add(new ItemStack(Items.COPPER_INGOT, 64));
            }
            case CRYO -> {
                list.add(new ItemStack(Items.BONE, 64));
                list.add(new ItemStack(Items.BLUE_ICE, 32));
                list.add(new ItemStack(Items.LAPIS_LAZULI, 64));
                list.add(new ItemStack(Items.ARROW, 64));
            }
            case ELECTRO -> {
                list.add(new ItemStack(Items.REDSTONE_BLOCK, 16));
                list.add(new ItemStack(Items.AMETHYST_SHARD, 64));
                list.add(new ItemStack(Items.IRON_INGOT, 64));
                list.add(new ItemStack(Items.PHANTOM_MEMBRANE, 24));
            }
            case ANEMO -> {
                list.add(new ItemStack(Items.FEATHER, 64));
                list.add(new ItemStack(Items.BREEZE_ROD, 24));
                list.add(new ItemStack(Items.EMERALD, 48));
                list.add(new ItemStack(Items.QUARTZ, 64));
            }
            case DENDRO -> {
                list.add(new ItemStack(Items.SLIME_BALL, 64));
                list.add(new ItemStack(Items.BONE_BLOCK, 32));
                list.add(new ItemStack(Items.EMERALD, 48));
                list.add(new ItemStack(Items.SPIDER_EYE, 48));
            }
            case PHOTO -> {
                list.add(new ItemStack(Items.GLOWSTONE, 32));
                list.add(new ItemStack(Items.AMETHYST_SHARD, 64));
                list.add(new ItemStack(Items.GOLD_INGOT, 48));
                list.add(new ItemStack(Items.DIAMOND, 12));
            }
            case ABYSS -> {
                list.add(new ItemStack(Items.ENDER_PEARL, 32));
                list.add(new ItemStack(Items.OBSIDIAN, 32));
                list.add(new ItemStack(Items.AMETHYST_SHARD, 64));
                list.add(new ItemStack(Items.GHAST_TEAR, 16));
            }
            default -> { // GEO / PHYSICAL
                list.add(new ItemStack(Items.EMERALD, 48));
                list.add(new ItemStack(Items.IRON_INGOT, 64));
                list.add(new ItemStack(Items.QUARTZ, 64));
                list.add(new ItemStack(Items.DIAMOND, 12));
            }
        }
        return list;
    }

    /** Spawns a specific (or random) 2,500 HP Local Legend near {@code player}. */
    public static Mob spawnLocalLegendNear(ServerLevel world, ServerPlayer player, LegendType type) {
        if (world == null || player == null) return null;
        if (type == null) type = LegendType.values()[RNG.nextInt(LegendType.values().length)];

        double ang = RNG.nextDouble() * Math.PI * 2.0;
        double dist = 16.0 + RNG.nextDouble() * 14.0;
        int sx = (int) Math.round(player.getX() + Math.cos(ang) * dist);
        int sz = (int) Math.round(player.getZ() + Math.sin(ang) * dist);
        int sy = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz);
        if (sy <= world.getMinY() + 2 || sy >= world.getMaxY() - 4) {
            sy = (int) player.getY() + 1;
        }
        return spawnLocalLegendAt(world, new BlockPos(sx, sy, sz), type, player);
    }

    public static Mob spawnLocalLegendAt(ServerLevel world, BlockPos pos, LegendType type, ServerPlayer announceTo) {
        boolean duo = isDuoLegend(type);
        double bodyHp = duo ? (LOCAL_LEGEND_MAX_HP * 0.5) : LOCAL_LEGEND_MAX_HP;
        UUID encounterId = UUID.randomUUID();
        long nowDayTime = currentOverworldDayTime(world);
        long despawnAt = computeDespawnDeadline(nowDayTime);

        Mob primary = createConfiguredLegendBody(world, pos, type, encounterId, bodyHp, despawnAt, duo ? 0 : -1);
        if (primary == null) return null;

        ActiveLegend active = new ActiveLegend(encounterId, primary.getUUID(), world.dimension().identifier().toString(),
                type, primary.getX(), primary.getY(), primary.getZ(), nowDayTime, despawnAt);
        ACTIVE_LEGENDS.put(encounterId, active);
        MEMBER_TO_ENCOUNTER.put(primary.getUUID(), encounterId);
        world.addFreshEntity(primary);

        // Duo Local Legends (Fairy Knight Twins, Swords of the Gorge, Chizhang Rulers, Battlegoat & Ironclaw)
        // spawn BOTH paired bosses (1,250 HP each = 2,500 HP total) inside this ONE unified Local Legend encounter!
        if (duo) {
            BlockPos partnerPos = pos.offset(3, 0, 2);
            Mob partner = createConfiguredLegendBody(world, partnerPos, type, encounterId, bodyHp, despawnAt, 1);
            if (partner != null) {
                active.memberUuids.add(partner.getUUID());
                MEMBER_TO_ENCOUNTER.put(partner.getUUID(), encounterId);
                world.addFreshEntity(partner);
                active.bossBar.setName(buildBossBarTitle(type, active.memberUuids.size()));
            }
        }

        for (ServerPlayer sp : world.players()) {
            if (sp.distanceToSqr(primary) <= 96.0 * 96.0 || sp == announceTo) {
                var prof = LocalLegendCatalog.profileFor(type);
                sp.sendSystemMessage(Component.literal("★ LOCAL LEGEND APPEARED [" + type.region + "]: " + type.displayName
                        + " (5,000 HP" + (duo ? " Duo" : "") + ") at [" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "]!")
                        .withStyle(s -> s.withColor(type.rgb)));
                sp.sendSystemMessage(Component.literal("  ✦ " + prof.archetype() + " — " + prof.counterTip())
                        .withStyle(s -> s.withColor(0xD8E8FF)));
            }
        }
        if (world.getServer() != null) {
            syncLegendHudToPlayers(world.getServer());
        }
        SandstormAndRimegrassManager.syncWorldZones(world);
        return primary;
    }

    private static Mob createConfiguredLegendBody(ServerLevel world, BlockPos pos, LegendType type,
                                                  UUID encounterId, double bodyHp, long despawnAt, int duoIndex) {
        Mob mob = createMobForLegend(world, type);
        if (mob == null) return null;

        mob.snapTo(pos.getX() + 0.5, pos.getY() + 0.2, pos.getZ() + 0.5, RNG.nextFloat() * 360f, 0f);
        var hpAttr = mob.getAttribute(Attributes.MAX_HEALTH);
        if (hpAttr != null) hpAttr.setBaseValue(bodyHp);
        mob.setHealth((float) bodyHp);
        var atkAttr = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atkAttr != null) atkAttr.setBaseValue(Math.max(9.0, atkAttr.getBaseValue() * 2.2));
        var kbAttr = mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kbAttr != null) kbAttr.setBaseValue(0.85);
        var scaleAttr = mob.getAttribute(Attributes.SCALE);
        if (scaleAttr != null) {
            double sc = switch (type) {
                case HOMESICK_WOLF -> 2.10;
                case INFINITESIMAL -> 1.85;
                case HE_NEVER_DIES, THE_PEAK -> 1.55;
                case BATTLEGOAT_IRONCLAW -> 1.75;
                default -> 1.35;
            };
            scaleAttr.setBaseValue(sc);
        }
        var followAttr = mob.getAttribute(Attributes.FOLLOW_RANGE);
        if (followAttr != null) {
            followAttr.setBaseValue(computeLocalLegendAggroRange(followAttr.getBaseValue()));
        }

        // Grant initial visible Elemental Shield / Void Ward from LocalLegendCatalog!
        var profile = LocalLegendCatalog.profileFor(type);
        if (profile.initialShieldElement() != null && profile.initialShieldHp() > 0f) {
            AuraState ma = GenshinAttachments.getAura(mob);
            ma.grantShield(profile.initialShieldElement(), profile.initialShieldHp(), 400, type.id);
        }

        mob.setPersistenceRequired();
        mob.setGlowingTag(true);
        mob.addTag(LEGEND_TAG);
        mob.addTag(TYPE_TAG_PREFIX + type.id);
        writeGroupTag(mob, encounterId);
        writeExpireTag(mob, despawnAt);
        String nameLabel = duoLabelFor(type, duoIndex);
        mob.setCustomName(Component.literal("★ " + nameLabel + " ★").withStyle(s -> s.withColor(type.rgb)));
        mob.setCustomNameVisible(true);

        if (mob instanceof Hoglin hog) hog.setImmuneToZombification(true);
        if (mob instanceof AbstractPiglin pig) pig.setImmuneToZombification(true);
        if ((type == LegendType.NINIANNE || type == LegendType.LUACHRA) && mob instanceof Slime slime) {
            slime.setSize(4, true);
            if (slime instanceof ElementalSlimeAccess acc) acc.genshincraft$setSlimeElement(type.element);
            if (hpAttr != null) hpAttr.setBaseValue(bodyHp);
            mob.setHealth((float) bodyHp);
        }
        equipLegendWeapon(mob, type);
        for (EquipmentSlot slot : EquipmentSlot.values()) mob.setDropChance(slot, 0.0f);
        return mob;
    }

    private static String duoLabelFor(LegendType type, int duoIndex) {
        if (duoIndex < 0) return type.displayName;
        return switch (type) {
            case FAIRY_KNIGHT_TWINS -> duoIndex == 0 ? "Fairy Knight Angelica" : "Fairy Knight Medoro";
            case SWORDS_OF_THE_GORGE -> duoIndex == 0 ? "Sword of the Gorge: Cortana" : "Sword of the Gorge: Murgleis";
            case CHIZHANG_RULERS -> duoIndex == 0 ? "Chizhang Ruler: Yiji" : "Chizhang Ruler: Tianyu";
            case BATTLEGOAT_IRONCLAW -> duoIndex == 0 ? "Battlegoat" : "Ironclaw";
            default -> type.displayName;
        };
    }

    private static void equipLegendWeapon(Mob mob, LegendType type) {
        switch (type) {
            case VIVIANNE, HILJETTA -> mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
            case MAGEBLADE_CORROUGE, CHURLDRIC -> mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
            case BALACHKO, DEIANEIRA, TENOCHTZITOC -> mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_SWORD));
            case YSEUT, SIGURD, RASKOLNIKOV -> mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            case VASILY, REJI -> mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
            case ROCKY_AVILDSEN, NOMOKONOV, IRONBEARD -> mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
            case CIHUACOATL, SAPPHO, SIDORENKO -> mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            default -> {}
        }
    }

    private static Mob createMobForLegend(ServerLevel world, LegendType type) {
        return switch (type) {
            // Fontaine
            case VIVIANNE, MAGEBLADE_CORROUGE -> EntityTypes.DROWNED.create(world, EntitySpawnReason.EVENT);
            case NINIANNE, LUACHRA -> EntityTypes.SLIME.create(world, EntitySpawnReason.EVENT);
            case IRON_VISCOUNT, CINEAS -> EntityTypes.RAVAGER.create(world, EntitySpawnReason.EVENT);
            case OCEAN_CIRCUIT_JUDGE, FADING_VETERAN -> EntityTypes.GUARDIAN.create(world, EntitySpawnReason.EVENT);
            case DOBHARCU -> EntityTypes.ELDER_GUARDIAN.create(world, EntitySpawnReason.EVENT);
            case FAIRY_KNIGHT_TWINS, SWORDS_OF_THE_GORGE -> EntityTypes.PHANTOM.create(world, EntitySpawnReason.EVENT);
            case YSEUT -> EntityTypes.STRAY.create(world, EntitySpawnReason.EVENT);
            case FIELD_GENERATOR -> EntityTypes.IRON_GOLEM.create(world, EntitySpawnReason.EVENT);
            case ROCKY_AVILDSEN, DEIANEIRA -> EntityTypes.VINDICATOR.create(world, EntitySpawnReason.EVENT);
            case LIAM -> EntityTypes.WITCH.create(world, EntitySpawnReason.EVENT);
            case CHASSANION -> EntityTypes.GHAST.create(world, EntitySpawnReason.EVENT);
            // Liyue
            case CHIZHANG_RULERS -> EntityTypes.HOGLIN.create(world, EntitySpawnReason.EVENT);
            // Natlan 5.0
            case VASILY -> EntityTypes.PILLAGER.create(world, EntitySpawnReason.EVENT);
            case SIDORENKO, SAPPHO -> EntityTypes.STRAY.create(world, EntitySpawnReason.EVENT);
            case NOMOKONOV -> EntityTypes.VINDICATOR.create(world, EntitySpawnReason.EVENT);
            case COCIJO -> EntityTypes.RAVAGER.create(world, EntitySpawnReason.EVENT);
            case BALACHKO -> EntityTypes.WITHER_SKELETON.create(world, EntitySpawnReason.EVENT);
            case HE_NEVER_DIES -> EntityTypes.HOGLIN.create(world, EntitySpawnReason.EVENT);
            case CIHUACOATL -> EntityTypes.SKELETON.create(world, EntitySpawnReason.EVENT);
            case TLATZACUILOTL -> EntityTypes.IRON_GOLEM.create(world, EntitySpawnReason.EVENT);
            case ICHCAHUIPILLI -> EntityTypes.ENDERMAN.create(world, EntitySpawnReason.EVENT);
            case CHIMALLI -> EntityTypes.BLAZE.create(world, EntitySpawnReason.EVENT);
            case ATLATL -> EntityTypes.HUSK.create(world, EntitySpawnReason.EVENT);
            // Natlan 5.2
            case RILAI -> EntityTypes.WITCH.create(world, EntitySpawnReason.EVENT);
            case FALLEN_DAWNSTAR -> EntityTypes.PHANTOM.create(world, EntitySpawnReason.EVENT);
            case POTAPO -> EntityTypes.EVOKER.create(world, EntitySpawnReason.EVENT);
            case TUPAYO -> EntityTypes.BREEZE.create(world, EntitySpawnReason.EVENT);
            case IRONBEARD -> EntityTypes.PIGLIN_BRUTE.create(world, EntitySpawnReason.EVENT);
            case BRONZELOCK -> EntityTypes.RAVAGER.create(world, EntitySpawnReason.EVENT);
            // Natlan 5.5 - 5.8
            case THE_PEAK -> EntityTypes.HOGLIN.create(world, EntitySpawnReason.EVENT);
            case BATTLEGOAT_IRONCLAW -> EntityTypes.GOAT.create(world, EntitySpawnReason.EVENT);
            case INFINITESIMAL -> EntityTypes.SILVERFISH.create(world, EntitySpawnReason.EVENT);
            case REJI -> EntityTypes.PILLAGER.create(world, EntitySpawnReason.EVENT);
            case TUPUS_LUSHNESS -> EntityTypes.ENDERMAN.create(world, EntitySpawnReason.EVENT);
            case TENOCHTZITOC -> EntityTypes.WITHER_SKELETON.create(world, EntitySpawnReason.EVENT);
            // Nod-Krai 6.0 - 6.3
            case SIGURD -> EntityTypes.WITHER_SKELETON.create(world, EntitySpawnReason.EVENT);
            case CRAB_TSAR -> EntityTypes.RAVAGER.create(world, EntitySpawnReason.EVENT);
            case RASKOLNIKOV -> EntityTypes.VINDICATOR.create(world, EntitySpawnReason.EVENT);
            case MANDRAGORA -> EntityTypes.BOGGED.create(world, EntitySpawnReason.EVENT);
            case HILJETTA -> EntityTypes.DROWNED.create(world, EntitySpawnReason.EVENT);
            case HOMESICK_WOLF -> EntityTypes.WOLF.create(world, EntitySpawnReason.EVENT);
            // Mondstadt / Temple of Space 6.5
            case CHURLDRIC -> EntityTypes.VINDICATOR.create(world, EntitySpawnReason.EVENT);
            case MAHA_VASUDEVAYAPUTRA -> EntityTypes.ENDERMAN.create(world, EntitySpawnReason.EVENT);
        };
    }

    private static LegendType pickLegendForDimension(String dimId) {
        if ("minecraft:the_end".equals(dimId)) {
            LegendType[] end = {
                    LegendType.ICHCAHUIPILLI, LegendType.MAHA_VASUDEVAYAPUTRA, LegendType.FALLEN_DAWNSTAR,
                    LegendType.RASKOLNIKOV, LegendType.HOMESICK_WOLF, LegendType.TUPUS_LUSHNESS, LegendType.SIGURD
            };
            return end[RNG.nextInt(end.length)];
        }
        if ("minecraft:the_nether".equals(dimId)) {
            LegendType[] nether = {
                    LegendType.BALACHKO, LegendType.TENOCHTZITOC, LegendType.IRONBEARD, LegendType.VASILY,
                    LegendType.LIAM, LegendType.HE_NEVER_DIES, LegendType.THE_PEAK, LegendType.CHIZHANG_RULERS
            };
            return nether[RNG.nextInt(nether.length)];
        }
        LegendType[] all = LegendType.values();
        return all[RNG.nextInt(all.length)];
    }

    private static boolean hasActiveLegendNear(String dimId, double x, double z, double radius) {
        double rSq = radius * radius;
        for (ActiveLegend leg : ACTIVE_LEGENDS.values()) {
            if (!leg.dimId.equals(dimId)) continue;
            double dx = leg.lastX - x, dz = leg.lastZ - z;
            if (dx * dx + dz * dz <= rSq) return true;
        }
        return false;
    }

    private static ServerLevel findWorldById(MinecraftServer server, String dimId) {
        for (ServerLevel lvl : server.getAllLevels()) {
            if (lvl.dimension().identifier().toString().equals(dimId)) return lvl;
        }
        return null;
    }

    /** Broadcasts rich multi-bar Local Legend status (HP, Wild Hunt Gray HP, Shields, Void Wards, Mechanics) to nearby players! */
    public static void syncLegendHudToPlayers(MinecraftServer server) {
        if (server == null) return;
        double hudRangeSq = LOCAL_LEGEND_HUD_RANGE * LOCAL_LEGEND_HUD_RANGE;
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            ServerLevel world = sp.level();
            String dimId = world.dimension().identifier().toString();
            List<GenshinNetworking.LegendHudEntry> entries = new ArrayList<>();
            List<ActiveLegend> nearby = new ArrayList<>();
            for (ActiveLegend leg : ACTIVE_LEGENDS.values()) {
                if (!leg.dimId.equals(dimId)) continue;
                double dx = leg.lastX - sp.getX();
                double dz = leg.lastZ - sp.getZ();
                if (dx * dx + dz * dz <= hudRangeSq) {
                    nearby.add(leg);
                }
            }
            nearby.sort((a, b) -> Double.compare(
                    (a.lastX - sp.getX()) * (a.lastX - sp.getX()) + (a.lastZ - sp.getZ()) * (a.lastZ - sp.getZ()),
                    (b.lastX - sp.getX()) * (b.lastX - sp.getX()) + (b.lastZ - sp.getZ()) * (b.lastZ - sp.getZ())));
            for (ActiveLegend leg : nearby) {
                LivingEntity leader = null;
                List<Integer> memberIds = new ArrayList<>();
                float sumHp = 0f;
                float sumMax = 0f;
                float bestShieldHp = 0f;
                float bestShieldMax = 0f;
                String shieldEl = "";
                for (UUID mid : leg.memberUuids) {
                    Entity e = world.getEntity(mid);
                    if (e instanceof LivingEntity living && living.isAlive()) {
                        memberIds.add(living.getId());
                        sumHp += living.getHealth();
                        sumMax += living.getMaxHealth();
                        AuraState ma = GenshinAttachments.getAuraIfPresent(living);
                        if (ma != null && ma.hasShield() && ma.getShieldHp() > bestShieldHp) {
                            bestShieldHp = ma.getShieldHp();
                            bestShieldMax = ma.getShieldMaxHp();
                            shieldEl = ma.getShieldElement() != null ? ma.getShieldElement().id() : "";
                        }
                        if (leader == null || (leader.entityTags().contains(SUMMON_TAG) && !living.entityTags().contains(SUMMON_TAG))) {
                            leader = living;
                        }
                    }
                }
                if (leader == null) continue;
                var profile = LocalLegendCatalog.profileFor(leg.type);
                String mechLabel = "";
                float mechProg = 0f;
                int mechRgb = leg.type.rgb;

                if (leg.griefStrickenTicks > 0) {
                    mechLabel = String.format("💀 GRIEF-STRICKEN — Recovering in %.1fs (Lunar Shred 3×!)", leg.griefStrickenTicks / 20.0);
                    mechProg = leg.griefStrickenTicks / (float) Math.max(1, leg.griefStrickenMaxTicks);
                    mechRgb = 0xC8B8EE;
                } else if (leg.stunnedTicks > 0) {
                    mechLabel = String.format("★ STUNNED & EXPOSED (%.1fs)", leg.stunnedTicks / 20.0);
                    mechProg = leg.stunnedTicks / (float) Math.max(1, leg.stunnedMaxTicks);
                    mechRgb = 0x88FFAA;
                } else if (leg.mechanicChargeTicks > 0) {
                    mechLabel = "⚠ CHARGING FINISHER — Interrupt w/ Geo / Heavy / Overload!";
                    mechProg = 1.0f - (leg.mechanicChargeTicks / (float) Math.max(1, leg.mechanicChargeMaxTicks));
                    mechRgb = 0xFFAA33;
                } else if (leg.parryWindowTicks > 0) {
                    mechLabel = "🛡 PARRY WINDOW — Block w/ Shield to Deflect!";
                    mechProg = leg.parryWindowTicks / 50.0f;
                    mechRgb = 0xFFE866;
                } else if (leg.sonarStealthTicks > 0) {
                    mechLabel = "💧 SONAR STEALTH — Hit w/ Elemental Reaction to Expose!";
                    mechProg = leg.sonarStealthTicks / 45.0f;
                    mechRgb = 0x58D8FF;
                } else if (leg.type == LegendType.BRONZELOCK && leg.adaptedElement != null && leg.adaptedHitCount >= 2) {
                    mechLabel = leg.adaptedHitCount >= 4
                            ? ("🛡 ADAPTED TO " + leg.adaptedElement.displayName().toUpperCase() + " — Switch Element!")
                            : ("🛡 Adapting to " + leg.adaptedElement.displayName() + " (" + leg.adaptedHitCount + "/4)");
                    mechProg = Math.min(1.0f, leg.adaptedHitCount / 4.0f);
                    mechRgb = leg.adaptedElement.rgbColor() & 0xFFFFFF;
                } else if (leg.type == LegendType.ICHCAHUIPILLI && leg.curseStackCounter > 0) {
                    mechLabel = "✦ WAYOB CURSE ×" + leg.curseStackCounter + " (Your DMG +" + (leg.curseStackCounter * 25) + "%)";
                    mechProg = leg.curseStackCounter / 6.0f;
                    mechRgb = 0xC878FF;
                } else if (leg.type == LegendType.POTAPO && leg.solidarityStacks > 0) {
                    mechLabel = "✦ SOLIDARITY SPIRIT " + leg.solidarityStacks + "/5 (Heal for Spirit Smite!)";
                    mechProg = leg.solidarityStacks / 5.0f;
                    mechRgb = 0x70EEFF;
                } else if (leg.duoChargeWindowTicks > 0) {
                    mechLabel = "⚠ TWIN CHARGE — Bait Duo to Collide (-360 HP & Stun)!";
                    mechProg = leg.duoChargeWindowTicks / 32.0f;
                    mechRgb = 0xFFB844;
                } else if (leg.mechanicGauge > 0) {
                    String gName = switch (leg.type) {
                        case VIVIANNE, NINIANNE -> "💧 Hydro Rage";
                        case SAPPHO, HILJETTA -> "❄ Frost Crescendo";
                        case RILAI -> "❄🔥 Fusion Nova";
                        case ROCKY_AVILDSEN -> "✊ Pugilist Fury";
                        case MANDRAGORA -> "🌿 Sporebloom Charge";
                        case CHURLDRIC -> "🌪 Gale Cyclone";
                        case INFINITESIMAL -> "⚡ Seismic Overdrive";
                        case CHASSANION -> "💧 Bubble Pressure";
                        default -> "✦ Phase Charge";
                    };
                    mechLabel = gName + " " + leg.mechanicGauge + "%";
                    mechProg = leg.mechanicGauge / (float) Math.max(1, leg.mechanicGaugeMax);
                    mechRgb = leg.type.rgb;
                }

                com.genshincraft.archive.ArchiveCatalog.recordLocalLegendDiscovery(
                        sp, GenshinAttachments.getPlayerData(sp), leg.type.id, leg.type.displayName, true);
                entries.add(new GenshinNetworking.LegendHudEntry(
                        leader.getId(), memberIds,
                        leg.type.id, leg.type.displayName, leg.type.region, profile.archetype(),
                        leg.type.rgb,
                        sumHp, Math.max(1f, sumMax),
                        LocalLegendCatalog.isWildHuntLegend(leg.type) ? leg.wildHuntGrayMaxHp : 0f,
                        leg.griefStrickenTicks, leg.griefStrickenMaxTicks,
                        shieldEl, bestShieldHp, bestShieldMax,
                        leg.wardHitsLeft, leg.wardHitsMax,
                        mechLabel, Math.max(0f, Math.min(1f, mechProg)), mechRgb,
                        profile.counterTip(),
                        memberIds.size(),
                        leg.stunnedTicks, leg.mechanicChargeTicks
                ));
            }
            ServerPlayNetworking.send(sp, new GenshinNetworking.SyncLegendStatusPayload(entries));
        }
    }

    /** Appends ONE highlight beacon + visible world mechanics (tethers, charge rings, orbiting orbs!) per active Local Legend encounter! */
    public static void appendZoneSnapshots(ServerLevel world, List<GenshinNetworking.WorldZoneSnapshot> out) {
        String dimId = world.dimension().identifier().toString();
        for (ActiveLegend leg : ACTIVE_LEGENDS.values()) {
            if (!leg.dimId.equals(dimId)) continue;
            LivingEntity anchor = null;
            List<LivingEntity> members = new ArrayList<>();
            float sumHp = 0f;
            float sumMax = 0f;
            for (UUID mid : leg.memberUuids) {
                Entity ent = world.getEntity(mid);
                if (ent instanceof LivingEntity living && living.isAlive()) {
                    members.add(living);
                    sumHp += living.getHealth();
                    sumMax += living.getMaxHealth();
                    if (anchor == null || (anchor.entityTags().contains(SUMMON_TAG) && !living.entityTags().contains(SUMMON_TAG))) {
                        anchor = living;
                    }
                }
            }
            if (anchor == null) continue;
            out.add(new GenshinNetworking.WorldZoneSnapshot(
                    GenshinNetworking.ZONE_LOCAL_LEGEND,
                    anchor.getX(), anchor.getY(), anchor.getZ(),
                    anchor.getBbHeight(),
                    (int) Math.ceil(sumHp),
                    Math.max(1, (int) Math.ceil(sumMax)),
                    leg.type.rgb
            ));
            // 1. Visible Glowing Tether connecting Duo Twins (Fairy Knight Twins, Swords of the Gorge, Chizhang Rulers, Battlegoat & Ironclaw) OR Balachko & Clones!
            if (members.size() >= 2 && (isDuoLegend(leg.type) || leg.type == LegendType.BALACHKO)) {
                LivingEntity first = members.get(0);
                for (int i = 1; i < members.size(); i++) {
                    out.add(new GenshinNetworking.WorldZoneSnapshot(
                            GenshinNetworking.ZONE_LEGEND_TETHER,
                            first.getX(), first.getY(), first.getZ(),
                            (float) first.getId(),
                            members.get(i).getId(),
                            100,
                            leg.type.rgb
                    ));
                }
            }
            // 2. Visible Ground Warning / Field Ring (Charge telegraph, Anti-Gravity Field, Grief-Stricken Aura, Sonar Ring, Parry Ring!)
            if (leg.griefStrickenTicks > 0) {
                out.add(new GenshinNetworking.WorldZoneSnapshot(
                        GenshinNetworking.ZONE_LEGEND_CHARGE_RING,
                        anchor.getX(), anchor.getY(), anchor.getZ(),
                        3.4f, leg.griefStrickenTicks, Math.max(1, leg.griefStrickenMaxTicks), 0xC8B8EE
                ));
            } else if (leg.mechanicChargeTicks > 0) {
                out.add(new GenshinNetworking.WorldZoneSnapshot(
                        GenshinNetworking.ZONE_LEGEND_CHARGE_RING,
                        anchor.getX(), anchor.getY(), anchor.getZ(),
                        5.2f, leg.mechanicChargeMaxTicks - leg.mechanicChargeTicks, Math.max(1, leg.mechanicChargeMaxTicks), 0xFF9933
                ));
            } else if (leg.parryWindowTicks > 0) {
                out.add(new GenshinNetworking.WorldZoneSnapshot(
                        GenshinNetworking.ZONE_LEGEND_CHARGE_RING,
                        anchor.getX(), anchor.getY(), anchor.getZ(),
                        3.6f, leg.parryWindowTicks, 50, 0xFFE866
                ));
            } else if (leg.sonarStealthTicks > 0) {
                out.add(new GenshinNetworking.WorldZoneSnapshot(
                        GenshinNetworking.ZONE_LEGEND_CHARGE_RING,
                        anchor.getX(), anchor.getY(), anchor.getZ(),
                        7.5f, leg.sonarStealthTicks, 45, 0x58D8FF
                ));
            } else if (leg.type == LegendType.FIELD_GENERATOR) {
                out.add(new GenshinNetworking.WorldZoneSnapshot(
                        GenshinNetworking.ZONE_LEGEND_CHARGE_RING,
                        anchor.getX(), anchor.getY(), anchor.getZ(),
                        12.0f, 100, 100, 0xF2C24B
                ));
            } else if (leg.type == LegendType.TUPAYO) {
                out.add(new GenshinNetworking.WorldZoneSnapshot(
                        GenshinNetworking.ZONE_LEGEND_CHARGE_RING,
                        anchor.getX(), anchor.getY(), anchor.getZ(),
                        6.8f, 100, 100, 0x6CF2C2
                ));
            }
            // 3. Visible Orbiting Mechanic Orbs (Crab Tsar Hermit Seeds, Chimalli Hydro Orbs, Chassanion Bubble Bombs, Mandragora Spore Pods!)
            if (leg.hasOrbitingOrbs) {
                int orbRgb = switch (leg.type) {
                    case CRAB_TSAR -> 0x7CE866;
                    case MANDRAGORA -> 0x92FF48;
                    default -> 0x54D8FF;
                };
                out.add(new GenshinNetworking.WorldZoneSnapshot(
                        GenshinNetworking.ZONE_LEGEND_ORBS,
                        anchor.getX(), anchor.getY() + anchor.getBbHeight() * 0.55, anchor.getZ(),
                        Math.max(1.8f, anchor.getBbWidth() * 1.45f),
                        anchor.getId(),
                        4,
                        orbRgb
                ));
            }
        }
    }

    public static void clearAll(MinecraftServer server) {
        for (ActiveLegend leg : ACTIVE_LEGENDS.values()) {
            leg.bossBar.removeAllPlayers();
        }
        ACTIVE_LEGENDS.clear();
        MEMBER_TO_ENCOUNTER.clear();
    }
}
