package com.genshincraft.entity;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.element.ReactionCalculator;
import com.genshincraft.element.ReactionType;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import com.genshincraft.sound.GenshinSounds;
import com.genshincraft.world.BloomFlashManager;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * In-world 3D Physalis-fruit Dendro Core with EVERY Genshin character-specific Bloom variant:
 * - STANDARD: Classic 6s Physalis Dendro Core (explodes for Bloom or reacts to Burgeon / Hyperbloom)
 * - BOUNTIFUL (Nilou): Larger emerald-aqua lotus Physalis, rapid detonation (0.6s), huge 6.5m AoE, HP-scaled bonus, immune to Burgeon/Hyperbloom
 * - KAVEH_RUPTURE (Kaveh): Blueprint-gold Physalis with +45% Bloom DMG, instant E-scan rupture & EM self-healing
 * - LUNAR_BLOOM (Lauma / Columbina): Moonlit silver-jade Physalis that CAN CRIT & shreds Dendro/Hydro RES (inherited by Hyperbloom/Burgeon!)
 * - SEED_OF_DECEIT (Nefer): Shadowy obsidian-gold Physalis that does NOT prematurely explode; absorbed by Nefer's CA/Skill/Burst for Lunar-Bloom Phantasm blasts!
 */
public class DendroCoreEntity extends Entity {
    public enum BloomVariant {
        STANDARD(0, "standard", "Dendro Core", 120, 4.5, 0xFF9DF065, true),
        BOUNTIFUL(1, "bountiful", "Bountiful Core", 12, 6.5, 0xFF44FFD2, false),
        KAVEH_RUPTURE(2, "kaveh", "Rupture Core", 100, 5.2, 0xFFC6FF66, true),
        LUNAR_BLOOM(3, "lunar", "Lunar-Bloom Core", 120, 5.0, 0xFFA8FFF4, true),
        SEED_OF_DECEIT(4, "deceit", "Seed of Deceit", 200, 5.0, 0xFFEBC04E, false),
        SOLIDIFIED_MINE(5, "solidified", "Golden Bloom Mine", 240, 2.25, 0xFFFFCC33, false);

        public static final int MAX_STANDARD_CORES = 5;
        public static final int MAX_SOLIDIFIED_MINES = 10; // Double the cap of standard Bloom cores!

        public final int id;
        public final String key;
        public final String displayName;
        public final int defaultLifetimeTicks;
        public final double explosionRadius;
        public final int argbColor;
        public final boolean allowsTransformativeTrigger;

        BloomVariant(int id, String key, String displayName, int defaultLifetimeTicks,
                     double explosionRadius, int argbColor, boolean allowsTransformativeTrigger) {
            this.id = id;
            this.key = key;
            this.displayName = displayName;
            this.defaultLifetimeTicks = defaultLifetimeTicks;
            this.explosionRadius = explosionRadius;
            this.argbColor = argbColor;
            this.allowsTransformativeTrigger = allowsTransformativeTrigger;
        }

        public static BloomVariant byId(int id) {
            for (BloomVariant v : values()) {
                if (v.id == id) return v;
            }
            return STANDARD;
        }

        public static BloomVariant byKey(String key) {
            if (key == null) return STANDARD;
            String k = key.toLowerCase();
            for (BloomVariant v : values()) {
                if (v.key.equals(k)) return v;
            }
            return STANDARD;
        }
    }

    private static final EntityDataAccessor<Integer> VARIANT_ID =
            SynchedEntityData.defineId(DendroCoreEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MAX_AGE_TICKS =
            SynchedEntityData.defineId(DendroCoreEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> GROWTH_UNITS =
            SynchedEntityData.defineId(DendroCoreEntity.class, EntityDataSerializers.INT);

    private static final Random RNG = new Random();

    private int ageTicks = 0;
    private int maxAgeTicks = 120;
    private int ownerLevel = 1;
    private double ownerEm = 0.0;
    private double bloomDmgBonus = 0.0;
    private double lunarCritRate = 0.0;
    private double lunarCritDmg = 1.0;
    private boolean showcaseOnly = false;
    private UUID ownerUuid;

    public DendroCoreEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = false;
    }

    public void configure(UUID ownerUuid, int ownerLevel, double ownerEm) {
        configure(ownerUuid, ownerLevel, ownerEm, BloomVariant.STANDARD, 0.0, 0.0, 1.0, false);
    }

    public void configure(UUID ownerUuid, int ownerLevel, double ownerEm,
                          BloomVariant variant, double bloomDmgBonus,
                          double lunarCritRate, double lunarCritDmg, boolean showcaseOnly) {
        this.ownerUuid = ownerUuid;
        this.ownerLevel = Math.max(1, ownerLevel);
        this.ownerEm = Math.max(0.0, ownerEm);
        this.bloomDmgBonus = Math.max(0.0, bloomDmgBonus);
        this.lunarCritRate = Math.max(0.0, Math.min(1.0, lunarCritRate));
        this.lunarCritDmg = Math.max(0.5, lunarCritDmg);
        this.showcaseOnly = showcaseOnly;
        this.maxAgeTicks = showcaseOnly ? 400 : variant.defaultLifetimeTicks;
        this.entityData.set(VARIANT_ID, variant.id);
        this.entityData.set(MAX_AGE_TICKS, this.maxAgeTicks);
    }

    public BloomVariant getVariant() {
        return BloomVariant.byId(this.entityData.get(VARIANT_ID));
    }

    public int getSyncedMaxAgeTicks() {
        return Math.max(1, this.entityData.get(MAX_AGE_TICKS));
    }

    public int getGrowthUnits() {
        return Math.max(0, this.entityData.get(GROWTH_UNITS));
    }

    /**
     * Photo + Bloom (Growth): every 1U Photo applied onto an existing Bloom core increases its
     * explosion hit radius by +50% VOLUME (r * cbrt(1 + 0.5*u)) and base Bloom DMG by +50%!
     */
    public boolean applyPhotoGrowth(ServerLevel sw, float photoGaugeUnits) {
        if (!isAlive() || photoGaugeUnits <= 0.05f) return false;
        int add = Math.max(1, Math.round(photoGaugeUnits));
        int prev = getGrowthUnits();
        int next = Math.min(6, prev + add);
        if (next == prev) return false;
        this.entityData.set(GROWTH_UNITS, next);
        sw.sendParticles(new DustParticleOptions(0xFFF499, 1.75f), getX(), getY() + 0.45, getZ(), 18, 0.45, 0.35, 0.45, 0.05);
        sw.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 0.5, getZ(), 8, 0.35, 0.3, 0.35, 0.04);
        GenshinSounds.playReaction(sw, position(), ReactionType.GROWTH, Element.PHOTO);
        GenshinNetworking.broadcastPopup(sw, getX(), getY() + 1.1, getZ(),
                "✦ GROWTH ×" + next + "!", ReactionType.GROWTH.argbColor(), true, true);
        return true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(VARIANT_ID, BloomVariant.STANDARD.id);
        builder.define(MAX_AGE_TICKS, 120);
        builder.define(GROWTH_UNITS, 0);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        ageTicks++;
        if (this.level() instanceof ServerLevel sw) {
            BloomVariant variant = getVariant();
            if (ageTicks % 4 == 0) {
                switch (variant) {
                    case STANDARD -> sw.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 0.35, getZ(), 2, 0.2, 0.15, 0.2, 0.01);
                    case BOUNTIFUL -> {
                        sw.sendParticles(ParticleTypes.GLOW, getX(), getY() + 0.38, getZ(), 3, 0.28, 0.2, 0.28, 0.02);
                        sw.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.35, getZ(), 2, 0.22, 0.15, 0.22, 0.02);
                    }
                    case KAVEH_RUPTURE -> {
                        sw.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 0.35, getZ(), 2, 0.2, 0.15, 0.2, 0.01);
                        sw.sendParticles(ParticleTypes.WAX_ON, getX(), getY() + 0.38, getZ(), 1, 0.22, 0.18, 0.22, 0.01);
                    }
                    case LUNAR_BLOOM -> {
                        sw.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 0.42, getZ(), 2, 0.22, 0.18, 0.22, 0.01);
                        sw.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + 0.32, getZ(), 1, 0.2, 0.12, 0.2, 0.01);
                    }
                    case SEED_OF_DECEIT -> {
                        sw.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + 0.36, getZ(), 1, 0.18, 0.15, 0.18, 0.01);
                        sw.sendParticles(ParticleTypes.ENCHANT, getX(), getY() + 0.45, getZ(), 2, 0.24, 0.2, 0.24, 0.02);
                    }
                    case SOLIDIFIED_MINE -> {
                        sw.sendParticles(new DustParticleOptions(0xFFCC33, 1.25f), getX(), getY() + 0.25, getZ(), 2, 0.22, 0.12, 0.22, 0.01);
                        sw.sendParticles(ParticleTypes.WAX_ON, getX(), getY() + 0.32, getZ(), 1, 0.18, 0.12, 0.18, 0.01);
                    }
                }
            }
            // Solidified Golden Mine: explodes immediately when ANY enemy (including PvP enemy player!) steps on it!
            if (variant == BloomVariant.SOLIDIFIED_MINE && !showcaseOnly && ageTicks >= 6) {
                ServerPlayer mineOwner = ownerUuid == null ? null : sw.getServer().getPlayerList().getPlayer(ownerUuid);
                AABB stepBox = getBoundingBox().inflate(1.15);
                List<LivingEntity> steppers = sw.getEntitiesOfClass(LivingEntity.class, stepBox,
                        e -> mineOwner != null
                                ? ElementalCombatEngine.canAffectEntity(mineOwner, e)
                                : (e.isAlive() && !(e instanceof ServerPlayer) && !ElementalCombatEngine.isProtectedTamedDog(e)));
                if (!steppers.isEmpty()) {
                    explodeBloom(sw, false);
                    return;
                }
            }
            if (ageTicks >= maxAgeTicks) {
                if (showcaseOnly || variant == BloomVariant.SEED_OF_DECEIT) {
                    // Seeds of Deceit never prematurely explode on their own; they gently fade if unabsorbed!
                    sw.sendParticles(ParticleTypes.ENCHANT, getX(), getY() + 0.4, getZ(), 12, 0.35, 0.25, 0.35, 0.04);
                    discard();
                } else {
                    explodeBloom(sw, false);
                }
            }
        }
    }

    private void explodeBloom(ServerLevel sw, boolean forcedByKaveh) {
        BloomVariant variant = getVariant();
        int growth = getGrowthUnits();
        double bonus = bloomDmgBonus + (forcedByKaveh ? 0.45 : 0.0);
        double dmg = ReactionCalculator.computeTransformativeDamage(ReactionType.BLOOM, ownerLevel, ownerEm, bonus);
        // Solidified Golden Mine deals DOUBLE base Bloom explosion damage in HALF the radius!
        if (variant == BloomVariant.SOLIDIFIED_MINE) {
            dmg *= 2.0;
        }
        // Photo + Bloom Growth: every 1U Photo adds +50% base Bloom DMG & +50% explosion volume!
        if (growth > 0) {
            dmg *= ReactionCalculator.computeGrowthDmgMultiplier(growth);
        }

        ServerPlayer owner = ownerUuid == null ? null : sw.getServer().getPlayerList().getPlayer(ownerUuid);
        PlayerGenshinData ownerData = owner != null ? GenshinAttachments.getPlayerData(owner) : null;

        // Lauma Burst (Pale Hymn): consumes 1 stack per Bloom/Bountiful explosion to add huge EM-scaled bonus damage!
        if (ownerData != null) {
            dmg += ownerData.consumeLaumaPaleHymnBonus();
        }

        // Authentic Genshin Bloom CRITs: granted by Lauma A1 (+15%) and/or Nahida C2 (+20%), stacking on Standard, Bountiful & Kaveh cores!
        // (Nilou alone has 0% Bloom CRIT; Nilou + Lauma + Nahida C2 stack cleanly!)
        boolean didCrit = false;
        if (lunarCritRate > 0.0 && RNG.nextDouble() < lunarCritRate) {
            dmg *= (1.0 + lunarCritDmg);
            didCrit = true;
        }

        double effectiveRadius = ReactionCalculator.computeGrowthRadius(variant.explosionRadius, growth);
        AABB area = getBoundingBox().inflate(effectiveRadius);
        Element dmgEl = variant == BloomVariant.SOLIDIFIED_MINE ? Element.GEO : Element.DENDRO;
        ReactionType rxType = variant == BloomVariant.SOLIDIFIED_MINE ? ReactionType.SOLIDIFY : ReactionType.BLOOM;
        for (LivingEntity mob : sw.getEntitiesOfClass(LivingEntity.class, area,
                e -> owner != null
                        ? ElementalCombatEngine.canAffectEntity(owner, e)
                        : (e.isAlive() && !(e instanceof ServerPlayer) && !ElementalCombatEngine.isProtectedTamedDog(e)))) {
            ElementalCombatEngine.dealRawReactionDamage(sw, owner, mob, dmg, dmgEl, rxType);
        }

        // Kaveh's A1 Passive: Bloom explosions heal Kaveh based on EM!
        if (owner != null && ownerData != null) {
            if ("kaveh".equals(ownerData.getActiveCharacter().characterId)) {
                float heal = (float) Math.max(1.5, 1.5 + ownerEm * 0.008);
                PartyManager.healCharacter(owner, ownerData.getActiveCharacter(), heal, false);
            }
        }

        // Rich multi-layered GREEN particle explosion + dramatic radial lime-yellow star flare + short GREEN light flash!
        int coreRgb;
        int ringRgb;
        float flashRadius;
        switch (variant) {
            case BOUNTIFUL -> {
                coreRgb = 0xEAFF62;
                ringRgb = 0x52FF9A;
                flashRadius = 4.6f;
                spawnGreenExplosionParticles(sw, getX(), getY() + 0.4, getZ(), coreRgb, ringRgb, 2.4, 46);
                sw.sendParticles(ParticleTypes.GLOW, getX(), getY() + 0.45, getZ(), 26, 2.2, 0.85, 2.2, 0.12);
                GenshinNetworking.broadcastSkillVfx(sw, GenshinNetworking.SkillVfxPayload.BLOOM_STAR_BURST,
                        getX(), getY() + 0.45, getZ(), 0f, 0f, didCrit ? 4.8f : 4.0f, 0.46f, didCrit ? 0xD8FF48 : 0x76FF62, didCrit ? 1 : 0);
                GenshinNetworking.broadcastPopup(sw, getX(), getY() + 1.05, getZ(),
                        didCrit ? "★ BOUNTIFUL CRIT! ★" : "BOUNTIFUL BLOOM!", didCrit ? 0xFFEAFF52 : variant.argbColor, true, true);
                GenshinSounds.play(sw, getX(), getY() + 0.4, getZ(), GenshinSounds.REACTION_BLOOM_EXPLODE, SoundSource.PLAYERS, 0.95f, didCrit ? 1.15f : 1.05f);
            }
            case KAVEH_RUPTURE -> {
                coreRgb = 0xFFE662;
                ringRgb = 0x7EFF58;
                flashRadius = 3.6f;
                spawnGreenExplosionParticles(sw, getX(), getY() + 0.4, getZ(), coreRgb, ringRgb, 1.9, 36);
                sw.sendParticles(ParticleTypes.WAX_ON, getX(), getY() + 0.4, getZ(), 14, 1.5, 0.6, 1.5, 0.08);
                GenshinNetworking.broadcastSkillVfx(sw, GenshinNetworking.SkillVfxPayload.BLOOM_STAR_BURST,
                        getX(), getY() + 0.42, getZ(), 0f, 0f, 3.6f, 0.42f, 0xC6FF66, didCrit ? 1 : 0);
                GenshinNetworking.broadcastPopup(sw, getX(), getY() + 0.95, getZ(),
                        didCrit ? "★ RUPTURE CRIT! ★" : "RUPTURE!", variant.argbColor, forcedByKaveh || didCrit, true);
                GenshinSounds.play(sw, getX(), getY() + 0.4, getZ(), GenshinSounds.REACTION_BLOOM_EXPLODE, SoundSource.PLAYERS, 0.88f, 1.12f);
            }
            case SOLIDIFIED_MINE -> {
                coreRgb = 0xFFE866;
                ringRgb = 0xE6A828;
                flashRadius = 2.6f;
                sw.sendParticles(new DustParticleOptions(0xFFD848, 1.9f), getX(), getY() + 0.35, getZ(), 28, 1.15, 0.45, 1.15, 0.08);
                sw.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.35, getZ(), 2, 0.3, 0.2, 0.3, 0.02);
                GenshinNetworking.broadcastSkillVfx(sw, GenshinNetworking.SkillVfxPayload.BLOOM_STAR_BURST,
                        getX(), getY() + 0.35, getZ(), 0f, 0f, 2.35f, 0.42f, 0xFFD240, didCrit ? 1 : 0);
                GenshinNetworking.broadcastPopup(sw, getX(), getY() + 1.0, getZ(),
                        didCrit ? "★ GOLDEN MINE CRIT! ★" : "✦ GOLDEN MINE!", 0xFFFFD852, true, true);
                GenshinSounds.play(sw, getX(), getY() + 0.4, getZ(), GenshinSounds.REACTION_BLOOM_EXPLODE, SoundSource.PLAYERS, 0.96f, 0.85f);
            }
            default -> {
                coreRgb = 0xD8FF58;
                ringRgb = 0x56E85E;
                flashRadius = 3.4f;
                spawnGreenExplosionParticles(sw, getX(), getY() + 0.38, getZ(), coreRgb, ringRgb, 1.65, 34);
                GenshinNetworking.broadcastSkillVfx(sw, GenshinNetworking.SkillVfxPayload.BLOOM_STAR_BURST,
                        getX(), getY() + 0.40, getZ(), 0f, 0f, didCrit ? 3.8f : 3.1f, 0.42f, didCrit ? 0xCCFF52 : 0x62F068, didCrit ? 1 : 0);
                if (didCrit) {
                    GenshinNetworking.broadcastPopup(sw, getX(), getY() + 1.0, getZ(), "★ BLOOM CRIT! ★", 0xFFCCFF58, true, true);
                }
                GenshinSounds.play(sw, getX(), getY() + 0.4, getZ(), GenshinSounds.REACTION_BLOOM_EXPLODE, SoundSource.PLAYERS, 0.84f, didCrit ? 1.14f : 1.0f);
            }
        }
        BloomFlashManager.triggerBloomFlash(sw, getX(), getY() + 0.42, getZ(), ringRgb, flashRadius);
        discard();
    }

    private static void spawnGreenExplosionParticles(ServerLevel sw, double cx, double cy, double cz,
                                                     int coreRgb, int ringRgb, double radius, int count) {
        DustParticleOptions coreDust = new DustParticleOptions(coreRgb, 1.75f);
        DustParticleOptions ringDust = new DustParticleOptions(ringRgb, 2.15f);
        DustParticleOptions deepGreenDust = new DustParticleOptions(0x28C848, 1.45f);

        // Bright radial lime-green core puff
        sw.sendParticles(coreDust, cx, cy, cz, count / 2, radius * 0.35, radius * 0.28, radius * 0.35, 0.06);
        sw.sendParticles(deepGreenDust, cx, cy + 0.1, cz, count / 2, radius * 0.55, radius * 0.35, radius * 0.55, 0.08);

        // Crisp 3D expanding green shockwave ring + dome around the blast!
        int ringPts = Math.max(16, count);
        for (int i = 0; i < ringPts; i++) {
            double ang = (i * Math.PI * 2.0) / ringPts;
            double rx = cx + Math.cos(ang) * radius * 0.72;
            double rz = cz + Math.sin(ang) * radius * 0.72;
            sw.sendParticles(ringDust, rx, cy + 0.08, rz, 1, 0.08, 0.08, 0.08, 0.02);
            if (i % 2 == 0) {
                double midX = cx + Math.cos(ang + 0.2) * radius * 0.42;
                double midZ = cz + Math.sin(ang + 0.2) * radius * 0.42;
                sw.sendParticles(coreDust, midX, cy + 0.45, midZ, 1, 0.1, 0.12, 0.1, 0.02);
            }
        }
        sw.sendParticles(ParticleTypes.HAPPY_VILLAGER, cx, cy + 0.15, cz, 22, radius * 0.65, 0.55, radius * 0.65, 0.10);
    }

    /** Geo applied onto a Bloom core Solidifies it into a Golden Mine (2x lifetime, 2x cap, 0.5x radius, 2x DMG)! */
    public boolean triggerSolidify(ServerLevel sw, ServerPlayer geoPlayer, int geoLevel, double geoEm, double reactionBonus) {
        BloomVariant cur = getVariant();
        if (cur == BloomVariant.SOLIDIFIED_MINE || cur == BloomVariant.SEED_OF_DECEIT) return false;
        // Enforce cap of 10 (2x standard 5) Solidified Golden Mines!
        List<DendroCoreEntity> existingMines = sw.getEntitiesOfClass(DendroCoreEntity.class,
                getBoundingBox().inflate(24.0),
                e -> e.isAlive() && e != this && e.getVariant() == BloomVariant.SOLIDIFIED_MINE);
        if (existingMines.size() >= BloomVariant.MAX_SOLIDIFIED_MINES) {
            existingMines.get(0).discard();
        }
        this.ownerUuid = geoPlayer != null ? geoPlayer.getUUID() : this.ownerUuid;
        this.ownerLevel = Math.max(this.ownerLevel, geoLevel);
        this.ownerEm = Math.max(this.ownerEm, geoEm);
        this.bloomDmgBonus = Math.max(this.bloomDmgBonus, reactionBonus);
        this.ageTicks = 0;
        this.maxAgeTicks = BloomVariant.SOLIDIFIED_MINE.defaultLifetimeTicks; // 240 ticks = 2x standard 120!
        this.entityData.set(VARIANT_ID, BloomVariant.SOLIDIFIED_MINE.id);
        this.entityData.set(MAX_AGE_TICKS, this.maxAgeTicks);

        sw.sendParticles(new DustParticleOptions(0xFFD244, 1.65f), getX(), getY() + 0.35, getZ(), 18, 0.45, 0.25, 0.45, 0.05);
        sw.sendParticles(ParticleTypes.WAX_ON, getX(), getY() + 0.4, getZ(), 10, 0.35, 0.25, 0.35, 0.04);
        GenshinNetworking.broadcastPopup(sw, getX(), getY() + 0.95, getZ(), "✦ SOLIDIFY!", 0xFFFFCC33, false, true);
        GenshinSounds.playReaction(sw, position(), ReactionType.SOLIDIFY, Element.GEO);
        return true;
    }

    /** Kaveh's Elemental Skill / Burst immediately scans and ruptures eligible Dendro Cores! */
    public void triggerKavehRupture(ServerLevel sw, ServerPlayer kavehPlayer, int kavehLevel, double kavehEm) {
        BloomVariant variant = getVariant();
        if (variant == BloomVariant.SEED_OF_DECEIT) return; // Seeds of Deceit cannot be ruptured by Kaveh
        this.ownerUuid = kavehPlayer.getUUID();
        this.ownerLevel = Math.max(this.ownerLevel, kavehLevel);
        this.ownerEm = Math.max(this.ownerEm, kavehEm);
        if (variant == BloomVariant.STANDARD) {
            this.entityData.set(VARIANT_ID, BloomVariant.KAVEH_RUPTURE.id);
        }
        explodeBloom(sw, true);
    }

    /** Nefer consumes Seeds of Deceit via Charged Attack / Skill / Burst for massive Lunar-Bloom Phantasm damage! */
    public boolean consumeSeedOfDeceit(ServerLevel sw, ServerPlayer neferPlayer, int neferLevel, double neferEm, double reactionBonus) {
        if (getVariant() != BloomVariant.SEED_OF_DECEIT) return false;
        double dmg = ReactionCalculator.computeTransformativeDamage(ReactionType.HYPERBLOOM, neferLevel, neferEm, reactionBonus + 0.35);
        boolean crit = RNG.nextDouble() < Math.max(0.30, lunarCritRate);
        if (crit) dmg *= (1.0 + Math.max(1.0, lunarCritDmg));

        AABB area = getBoundingBox().inflate(5.5);
        for (LivingEntity mob : sw.getEntitiesOfClass(LivingEntity.class, area,
                e -> neferPlayer != null
                        ? ElementalCombatEngine.canAffectEntity(neferPlayer, e)
                        : (e.isAlive() && !(e instanceof ServerPlayer) && !ElementalCombatEngine.isProtectedTamedDog(e)))) {
            ElementalCombatEngine.dealRawReactionDamage(sw, neferPlayer, mob, dmg, Element.DENDRO, ReactionType.BLOOM);
        }
        spawnGreenExplosionParticles(sw, getX(), getY() + 0.45, getZ(), 0xC8FF55, 0x38D868, 1.9, 32);
        BloomFlashManager.triggerBloomFlash(sw, getX(), getY() + 0.45, getZ(), 0x48E874, 3.6f);
        sw.sendParticles(ParticleTypes.ENCHANT, getX(), getY() + 0.5, getZ(), 22, 1.6, 0.7, 1.6, 0.10);
        GenshinSounds.play(sw, getX(), getY() + 0.4, getZ(), GenshinSounds.REACTION_BLOOM_EXPLODE, SoundSource.PLAYERS, 0.92f, 1.15f);
        GenshinNetworking.broadcastPopup(sw, getX(), getY() + 1.05, getZ(),
                crit ? "★ PHANTASM BLOOM CRIT! ★" : "PHANTASM BLOOM!", BloomVariant.SEED_OF_DECEIT.argbColor, crit, true);
        discard();
        return true;
    }

    public void triggerBurgeon(ServerLevel sw, ServerPlayer triggerPlayer, int triggerLevel, double triggerEm, double reactionBonus) {
        BloomVariant variant = getVariant();
        if (!variant.allowsTransformativeTrigger) return;
        double dmg = ReactionCalculator.computeTransformativeDamage(ReactionType.BURGEON, triggerLevel, triggerEm, reactionBonus + bloomDmgBonus);
        if (triggerPlayer != null) {
            dmg += GenshinAttachments.getPlayerData(triggerPlayer).consumeLaumaPaleHymnBonus();
        }
        boolean bloomCrit = (lunarCritRate > 0.0 && RNG.nextDouble() < lunarCritRate);
        if (bloomCrit) dmg *= (1.0 + lunarCritDmg);

        AABB area = getBoundingBox().inflate(5.5);
        for (LivingEntity mob : sw.getEntitiesOfClass(LivingEntity.class, area,
                e -> triggerPlayer != null
                        ? ElementalCombatEngine.canAffectEntity(triggerPlayer, e)
                        : (e.isAlive() && !(e instanceof ServerPlayer) && !ElementalCombatEngine.isProtectedTamedDog(e)))) {
            ElementalCombatEngine.dealRawReactionDamage(sw, triggerPlayer, mob, dmg, Element.DENDRO, ReactionType.BURGEON);
        }
        sw.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.4, getZ(), 4, 0.8, 0.5, 0.8, 0.05);
        sw.sendParticles(ParticleTypes.FLAME, getX(), getY() + 0.4, getZ(), 24, 1.8, 0.8, 1.8, 0.12);
        GenshinNetworking.broadcastSkillVfx(sw, GenshinNetworking.SkillVfxPayload.BLOOM_STAR_BURST,
                getX(), getY() + 0.45, getZ(), 0f, 0f, bloomCrit ? 4.8f : 4.0f, 0.48f, 0xFF7A28, bloomCrit ? 1 : 0);
        BloomFlashManager.triggerBloomFlash(sw, getX(), getY() + 0.45, getZ(), 0xFF6B24, 4.2f);
        GenshinSounds.play(sw, getX(), getY() + 0.4, getZ(), GenshinSounds.REACTION_BURGEON, SoundSource.PLAYERS, 0.92f, 1.0f);
        GenshinNetworking.broadcastPopup(sw, getX(), getY() + 0.9, getZ(),
                bloomCrit ? "★ BURGEON CRIT! ★" : "BURGEON!", ReactionType.BURGEON.argbColor(), bloomCrit, true);
        discard();
    }

    public void triggerHyperbloom(ServerLevel sw, ServerPlayer triggerPlayer, int triggerLevel, double triggerEm, double reactionBonus) {
        BloomVariant variant = getVariant();
        if (!variant.allowsTransformativeTrigger) return;
        double dmg = ReactionCalculator.computeTransformativeDamage(ReactionType.HYPERBLOOM, triggerLevel, triggerEm, reactionBonus + bloomDmgBonus);
        if (triggerPlayer != null) {
            dmg += GenshinAttachments.getPlayerData(triggerPlayer).consumeLaumaPaleHymnBonus();
        }
        boolean bloomCrit = (lunarCritRate > 0.0 && RNG.nextDouble() < lunarCritRate);
        if (bloomCrit) dmg *= (1.0 + lunarCritDmg);

        // Turn the Dendro Core into an upward-arcing glowing GREEN homing Sprawling Shot trace!
        com.genshincraft.world.HyperbloomMissileManager.spawnHomingMissile(
                sw, triggerPlayer, new net.minecraft.world.phys.Vec3(getX(), getY() + 0.45, getZ()), dmg, bloomCrit);
        GenshinNetworking.broadcastPopup(sw, getX(), getY() + 0.95, getZ(),
                "HYPERBLOOM!", ReactionType.HYPERBLOOM.argbColor(), false, true);
        GenshinSounds.play(sw, getX(), getY() + 0.4, getZ(), GenshinSounds.REACTION_HYPERBLOOM, SoundSource.PLAYERS, 0.86f, 1.05f);
        discard();
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        ageTicks = input.getIntOr("age", 0);
        maxAgeTicks = Math.max(1, input.getIntOr("maxAge", 120));
        ownerLevel = Math.max(1, input.getIntOr("lv", 1));
        ownerEm = input.getDoubleOr("em", 0.0);
        bloomDmgBonus = input.getDoubleOr("bonus", 0.0);
        lunarCritRate = input.getDoubleOr("lcr", 0.0);
        lunarCritDmg = input.getDoubleOr("lcd", 1.0);
        showcaseOnly = input.getBooleanOr("showcase", false);
        int vid = input.getIntOr("variant", 0);
        this.entityData.set(VARIANT_ID, BloomVariant.byId(vid).id);
        this.entityData.set(MAX_AGE_TICKS, maxAgeTicks);
        this.entityData.set(GROWTH_UNITS, Math.max(0, Math.min(6, input.getIntOr("growth", 0))));
        String ownerStr = input.getStringOr("owner", "");
        if (!ownerStr.isEmpty()) {
            try { ownerUuid = UUID.fromString(ownerStr); } catch (IllegalArgumentException ignored) {}
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putInt("age", ageTicks);
        output.putInt("maxAge", maxAgeTicks);
        output.putInt("lv", ownerLevel);
        output.putDouble("em", ownerEm);
        output.putDouble("bonus", bloomDmgBonus);
        output.putDouble("lcr", lunarCritRate);
        output.putDouble("lcd", lunarCritDmg);
        output.putBoolean("showcase", showcaseOnly);
        output.putInt("variant", getVariant().id);
        output.putInt("growth", getGrowthUnits());
        if (ownerUuid != null) output.putString("owner", ownerUuid.toString());
    }
}
