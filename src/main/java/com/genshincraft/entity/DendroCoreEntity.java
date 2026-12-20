package com.genshincraft.entity;

import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.element.ReactionCalculator;
import com.genshincraft.element.ReactionType;
import com.genshincraft.network.GenshinNetworking;
import net.minecraft.core.particles.ParticleTypes;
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
import java.util.UUID;

/**
 * In-world Dendro Core spawned by Bloom (Hydro + Dendro).
 * Explodes after 6s (120 ticks) for Bloom AoE DMG, OR reacts immediately when hit by Pyro (Burgeon) or Electro (Hyperbloom)!
 */
public class DendroCoreEntity extends Entity {
    private int ageTicks = 0;
    private final int maxAgeTicks = 120;
    private int ownerLevel = 1;
    private double ownerEm = 0.0;
    private UUID ownerUuid;

    public DendroCoreEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = false;
    }

    public void configure(UUID ownerUuid, int ownerLevel, double ownerEm) {
        this.ownerUuid = ownerUuid;
        this.ownerLevel = ownerLevel;
        this.ownerEm = ownerEm;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        ageTicks++;
        if (this.level() instanceof ServerLevel sw) {
            if (ageTicks % 4 == 0) {
                sw.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 0.3, getZ(), 2, 0.2, 0.15, 0.2, 0.01);
            }
            if (ageTicks >= maxAgeTicks) {
                explodeBloom(sw);
            }
        }
    }

    private void explodeBloom(ServerLevel sw) {
        double dmg = ReactionCalculator.computeTransformativeDamage(ReactionType.BLOOM, ownerLevel, ownerEm, 0.0);
        ServerPlayer owner = ownerUuid == null ? null : sw.getServer().getPlayerList().getPlayer(ownerUuid);
        AABB area = getBoundingBox().inflate(4.5);
        for (LivingEntity mob : sw.getEntitiesOfClass(LivingEntity.class, area, e -> e.isAlive() && !(e instanceof ServerPlayer))) {
            ElementalCombatEngine.dealRawReactionDamage(sw, owner, mob, dmg, Element.DENDRO, ReactionType.BLOOM);
        }
        sw.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.3, getZ(), 2, 0.4, 0.3, 0.4, 0.02);
        sw.sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 0.3, getZ(), 18, 1.5, 0.6, 1.5, 0.08);
        sw.playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.6f, 1.5f);
        discard();
    }

    public void triggerBurgeon(ServerLevel sw, ServerPlayer triggerPlayer, int triggerLevel, double triggerEm, double reactionBonus) {
        double dmg = ReactionCalculator.computeTransformativeDamage(ReactionType.BURGEON, triggerLevel, triggerEm, reactionBonus);
        AABB area = getBoundingBox().inflate(5.5);
        for (LivingEntity mob : sw.getEntitiesOfClass(LivingEntity.class, area, e -> e.isAlive() && !(e instanceof ServerPlayer))) {
            ElementalCombatEngine.dealRawReactionDamage(sw, triggerPlayer, mob, dmg, Element.DENDRO, ReactionType.BURGEON);
        }
        sw.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.4, getZ(), 4, 0.8, 0.5, 0.8, 0.05);
        sw.sendParticles(ParticleTypes.FLAME, getX(), getY() + 0.4, getZ(), 24, 1.8, 0.8, 1.8, 0.12);
        sw.playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.9f, 1.1f);
        GenshinNetworking.broadcastPopup(sw, getX(), getY() + 0.9, getZ(), "BURGEON!", ReactionType.BURGEON.argbColor(), false, true);
        discard();
    }

    public void triggerHyperbloom(ServerLevel sw, ServerPlayer triggerPlayer, int triggerLevel, double triggerEm, double reactionBonus) {
        double dmg = ReactionCalculator.computeTransformativeDamage(ReactionType.HYPERBLOOM, triggerLevel, triggerEm, reactionBonus);
        AABB search = getBoundingBox().inflate(14.0);
        List<LivingEntity> candidates = sw.getEntitiesOfClass(LivingEntity.class, search,
                e -> e.isAlive() && !(e instanceof ServerPlayer) && (e instanceof Monster || e.getLastHurtByMob() != null || e.getMaxHealth() > 4f));
        LivingEntity nearest = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity c : candidates) {
            double d = c.distanceToSqr(this);
            if (d < bestDist) {
                bestDist = d;
                nearest = c;
            }
        }
        if (nearest != null) {
            for (int step = 0; step <= 10; step++) {
                double t = step / 10.0;
                double px = getX() + (nearest.getX() - getX()) * t;
                double py = getY() + 0.4 + (nearest.getY() + nearest.getBbHeight() * 0.5 - (getY() + 0.4)) * t + Math.sin(t * Math.PI) * 1.1;
                double pz = getZ() + (nearest.getZ() - getZ()) * t;
                sw.sendParticles(ParticleTypes.HAPPY_VILLAGER, px, py, pz, 2, 0.05, 0.05, 0.05, 0.01);
                sw.sendParticles(ParticleTypes.ELECTRIC_SPARK, px, py, pz, 1, 0.05, 0.05, 0.05, 0.01);
            }
            ElementalCombatEngine.dealRawReactionDamage(sw, triggerPlayer, nearest, dmg, Element.DENDRO, ReactionType.HYPERBLOOM);
        }
        sw.playSound(null, getX(), getY(), getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.9f, 1.7f);
        discard();
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        ageTicks = input.getIntOr("age", 0);
        ownerLevel = Math.max(1, input.getIntOr("lv", 1));
        ownerEm = input.getDoubleOr("em", 0.0);
        String ownerStr = input.getStringOr("owner", "");
        if (!ownerStr.isEmpty()) {
            try { ownerUuid = UUID.fromString(ownerStr); } catch (IllegalArgumentException ignored) {}
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putInt("age", ageTicks);
        output.putInt("lv", ownerLevel);
        output.putDouble("em", ownerEm);
        if (ownerUuid != null) output.putString("owner", ownerUuid.toString());
    }
}
