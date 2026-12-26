package com.genshincraft.entity;

import com.genshincraft.character.AbilityExecutor;
import com.genshincraft.character.AbilityVfxEngine;
import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.CharacterSpecialPassives;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Amber's Elemental Skill summon — Explosive Puppet (Baron Bunny)!
 * - Thrown forward with parabolic velocity scaled by Skill hold duration
 * - Max HP = 2× Amber's Max HP
 * - Continuously taunts / aggros all hostile mobs within a 5.0-block radius
 * - Detonates in a Pyro AoE explosion when its 8.0s duration expires OR when destroyed by enemies
 *   (or manually detonated by Amber's fully charged Pyro arrow at C2+)!
 */
public class BaronBunnyEntity extends PathfinderMob {
    public static final int DEFAULT_FUSE_TICKS = 160; // 8.0s authentic Genshin Baron Bunny duration
    public static final double AGGRO_RADIUS = com.genshincraft.character.SkillKitRules.BARON_BUNNY_AGGRO_RADIUS;
    public static final double EXPLOSION_RADIUS = 5.6;

    private static final EntityDataAccessor<Integer> DATA_FUSE_REMAINING =
            SynchedEntityData.defineId(BaronBunnyEntity.class, EntityDataSerializers.INT);

    private UUID ownerUuid;
    private int fuseTicks = DEFAULT_FUSE_TICKS;
    private double cachedScaling = 10.0;
    private double cachedSkillMult = 1.65;
    private double cachedTalentFactor = 1.0;
    private boolean detonated = false;

    public BaronBunnyEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setCustomNameVisible(true);
    }

    /** Pure rule helper: Baron Bunny has exactly double Amber's Max HP. */
    public static double computeBaronBunnyMaxHp(double amberMaxHp) {
        return com.genshincraft.character.SkillKitRules.computeBaronBunnyMaxHp(amberMaxHp);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.MOVEMENT_SPEED, 0.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.75)
                .add(Attributes.ARMOR, 0.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_FUSE_REMAINING, DEFAULT_FUSE_TICKS);
    }

    @Override
    protected void registerGoals() {
        // Plush decoy puppet: dances in place and taunts foes, never wanders away!
    }

    public void configureForAmber(ServerPlayer owner, ComputedStats amberStats, CharacterInstance amberCi,
                                  double scaling, double skillMultiplier, double talentFactor) {
        this.ownerUuid = owner != null ? owner.getUUID() : null;
        this.cachedScaling = scaling;
        this.cachedSkillMult = skillMultiplier;
        this.cachedTalentFactor = talentFactor;
        this.fuseTicks = DEFAULT_FUSE_TICKS;
        this.entityData.set(DATA_FUSE_REMAINING, this.fuseTicks);

        double bunnyMaxHp = computeBaronBunnyMaxHp(amberStats != null ? amberStats.maxHp() : 20.0);
        AttributeInstance maxHpAttr = this.getAttribute(Attributes.MAX_HEALTH);
        if (maxHpAttr != null) {
            maxHpAttr.setBaseValue(bunnyMaxHp);
        }
        this.setHealth((float) bunnyMaxHp);
        refreshNameplate();
    }

    public UUID getOwnerUuid() {
        return ownerUuid;
    }

    public int getFuseRemainingTicks() {
        return this.entityData.get(DATA_FUSE_REMAINING);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource damageSource) {
        // Plush bunny never takes fall damage from being thrown!
        return false;
    }

    @Override
    public int getBaseExperienceReward(ServerLevel level) {
        return 0;
    }

    @Override
    protected void dropAllDeathLoot(ServerLevel level, DamageSource damageSource) {
        // Explosive plush decoy drops no mob loot
    }

    @Override
    public void tick() {
        super.tick();
        if (this.onGround()) {
            Vec3 dm = this.getDeltaMovement();
            this.setDeltaMovement(dm.x * 0.45, dm.y, dm.z * 0.45);
        }
        this.yBodyRot = this.getYRot();
        this.yHeadRot = this.getYRot();

        if (!(this.level() instanceof ServerLevel sw)) return;
        if (this.detonated) {
            this.discard();
            return;
        }

        this.fuseTicks--;
        this.entityData.set(DATA_FUSE_REMAINING, Math.max(0, this.fuseTicks));

        // Continuously aggro ALL enemies within 5.0-block radius!
        if (this.tickCount % 5 == 0) {
            tauntNearbyEnemies(sw);
            refreshNameplate();
        }

        // Visual Pyro fuse sparks (intensifying in final 1.5s)
        if (this.fuseTicks <= 30 && this.fuseTicks % 3 == 0) {
            sw.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.95, this.getZ(), 4, 0.22, 0.15, 0.22, 0.03);
            sw.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 1.05, this.getZ(), 2, 0.15, 0.10, 0.15, 0.02);
        } else if (this.tickCount % 10 == 0) {
            sw.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.85, this.getZ(), 2, 0.18, 0.12, 0.18, 0.01);
        }

        if (this.fuseTicks <= 0 || this.getHealth() <= 0.0f) {
            detonate(false);
        }
    }

    private void tauntNearbyEnemies(ServerLevel sw) {
        AABB box = this.getBoundingBox().inflate(AGGRO_RADIUS);
        double maxDistSq = AGGRO_RADIUS * AGGRO_RADIUS;
        for (Mob mob : sw.getEntitiesOfClass(Mob.class, box, m ->
                m.isAlive()
                        && m != this
                        && !(m instanceof BaronBunnyEntity)
                        && !(m instanceof TrainingDummyEntity)
                        && !ElementalCombatEngine.isProtectedTamedDog(m))) {
            if (mob.distanceToSqr(this) > maxDistSq) continue;
            if (mob instanceof Enemy || mob.getTarget() instanceof Player) {
                mob.setTarget(this);
                AuraState mobAura = GenshinAttachments.getAuraIfPresent(mob);
                boolean frozen = mobAura != null && mobAura.isFrozen() && !ElementalCombatEngine.isFreezeImmune(mob);
                if (!frozen) {
                    mob.getNavigation().moveTo(this, 1.15);
                }
            }
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (this.detonated) return false;
        if (source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD)) {
            this.detonated = true;
            return super.hurtServer(level, source, amount);
        }
        // Protect Baron Bunny from accidental friendly-fire splashes by players (manual C2 detonation is handled explicitly)
        Entity attacker = source.getEntity();
        if (attacker instanceof ServerPlayer) {
            return false;
        }
        if (amount <= 0.0f) return false;

        if (this.getHealth() - amount <= 0.0f) {
            // Baron Bunny destroyed by enemies -> immediate Pyro detonation!
            this.setHealth(0.01f);
            detonate(false);
            return true;
        }
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt) {
            refreshNameplate();
        }
        return hurt;
    }

    /** Detonates Baron Bunny once in a fiery Pyro blast using Amber's kit numbers! */
    public void detonate(boolean manualC2Shot) {
        if (this.detonated) return;
        this.detonated = true;
        if (!(this.level() instanceof ServerLevel sw)) {
            this.discard();
            return;
        }

        Vec3 pos = this.position();
        ServerPlayer owner = (ownerUuid != null && sw.getServer() != null)
                ? sw.getServer().getPlayerList().getPlayer(ownerUuid)
                : null;

        PlayerGenshinData data = owner != null ? GenshinAttachments.getPlayerData(owner) : null;
        CharacterInstance amber = data != null ? data.roster.get("amber") : null;
        ComputedStats stats = (data != null && amber != null) ? data.computeStats(amber) : null;
        CharacterDef def = amber != null ? amber.def() : com.genshincraft.character.CharacterRegistry.get("amber");

        double scaling = (stats != null && amber != null) ? def.extractScalingValue(stats, amber.level) : cachedScaling;
        double tf = (data != null && amber != null)
                ? CharacterDef.talentLevelFactor(amber.effectiveSkillTalent() + CharacterSpecialPassives.bonusPartySkillTalent(data))
                : cachedTalentFactor;
        double mv = def.skillMultiplier() * ((manualC2Shot && amber != null && amber.constellation >= 2) ? 2.0 : 1.0);

        // Big Pyro explosion VFX & SFX
        AbilityVfxEngine.playShockwave(sw, pos.x, pos.y + 0.15, pos.z, Element.PYRO, (float) EXPLOSION_RADIUS, 0.55f);
        AbilityVfxEngine.playBurstPillar(sw, pos.x, pos.y, pos.z, Element.PYRO, 4.6f, true);
        sw.sendParticles(ParticleTypes.EXPLOSION_EMITTER, pos.x, pos.y + 0.6, pos.z, 1, 0, 0, 0, 0);
        sw.sendParticles(ParticleTypes.FLAME, pos.x, pos.y + 0.6, pos.z, 36, 1.4, 0.8, 1.4, 0.12);
        sw.playSound(null, pos.x, pos.y + 0.5, pos.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.0f, 1.05f);

        // Trigger Burgeon on nearby Dendro Cores too!
        if (owner != null && amber != null && stats != null) {
            AbilityExecutor.triggerCoresForPyroElectroAction(sw, owner, amber, stats, Element.PYRO, pos, EXPLOSION_RADIUS, 0.0);
        }

        AABB blastBox = AABB.ofSize(pos.add(0, 0.6, 0), EXPLOSION_RADIUS * 2.0, 5.2, EXPLOSION_RADIUS * 2.0);
        for (LivingEntity mob : sw.getEntitiesOfClass(LivingEntity.class, blastBox, e ->
                e.isAlive() && e != this && !(e instanceof BaronBunnyEntity)
                        && (owner != null ? ElementalCombatEngine.canAffectEntity(owner, e)
                        : (!(e instanceof Player) && !ElementalCombatEngine.isProtectedTamedDog(e))))) {
            if (mob.distanceToSqr(this) > (EXPLOSION_RADIUS + 0.8) * (EXPLOSION_RADIUS + 0.8)) continue;
            if (amber != null && stats != null) {
                ElementalCombatEngine.dealElementalHit(sw, owner, mob, amber, stats, Element.PYRO,
                        scaling, mv, tf, 2.0f, "amber_baron_bunny", true, false, false, true);
            } else {
                mob.hurtServer(sw, sw.damageSources().explosion(this, owner), (float) Math.max(4.0, cachedScaling * cachedSkillMult * cachedTalentFactor));
            }
        }

        if (owner != null) {
            PartyManager.grantElementalParticles(owner, Element.PYRO, 4);
            PartyManager.syncToClient(owner);
        }

        GenshinNetworking.broadcastPopup(sw, pos.x, pos.y + 1.8, pos.z,
                manualC2Shot ? "★ BUNNY MANUAL BOOM!" : "★ BARON BUNNY BOOM!",
                Element.PYRO.argbColor(), true, true);
        this.discard();
    }

    private void refreshNameplate() {
        double sec = Math.max(0.0, this.fuseTicks / 20.0);
        String txt = String.format("§cBaron Bunny §f%.0f/%.0f §e%.1fs",
                Math.max(0.0, this.getHealth()), Math.max(1.0, this.getMaxHealth()), sec);
        this.setCustomName(Component.literal(txt));
    }
}
