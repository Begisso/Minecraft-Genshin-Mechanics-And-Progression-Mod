package com.genshincraft.entity;

import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.element.ReactionCalculator;
import com.genshincraft.element.ReactionType;
import com.genshincraft.network.GenshinNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

import java.util.List;
import java.util.UUID;

/**
 * In-world Dendro Core spawned by Bloom (Hydro + Dendro).
 * Explodes after 6s (120 ticks) for Bloom AoE DMG, OR reacts immediately when hit by:
 * - Pyro -> Burgeon (huge AoE Dendro blast!)
 * - Electro -> Hyperbloom (seeks nearest enemy for massive homing Dendro strike!)
 */
public class DendroCoreEntity extends Entity {
    private int ageTicks = 0;
    private int maxAgeTicks = 120;
    private int ownerLevel = 1;
    private double ownerEm = 0.0;
    private UUID ownerUuid;

    public DendroCoreEntity(EntityType<?> type, World world) {
        super(type, world);
        this.noClip = false;
    }

    public void configure(UUID ownerUuid, int ownerLevel, double ownerEm) {
        this.ownerUuid = ownerUuid;
        this.ownerLevel = ownerLevel;
        this.ownerEm = ownerEm;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
    }

    @Override
    public void tick() {
        super.tick();
        ageTicks++;
        if (this.getWorld() instanceof ServerWorld sw) {
            if (ageTicks % 4 == 0) {
                sw.spawnParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 0.3, getZ(), 2, 0.2, 0.15, 0.2, 0.01);
            }
            if (ageTicks >= maxAgeTicks) {
                explodeBloom(sw);
            }
        }
    }

    private void explodeBloom(ServerWorld sw) {
        double dmg = ReactionCalculator.computeTransformativeDamage(ReactionType.BLOOM, ownerLevel, ownerEm, 0.0);
        ServerPlayerEntity owner = ownerUuid == null ? null : sw.getServer().getPlayerManager().getPlayer(ownerUuid);
        Box area = getBoundingBox().expand(4.5);
        for (LivingEntity mob : sw.getEntitiesByClass(LivingEntity.class, area, e -> e.isAlive() && !(e instanceof ServerPlayerEntity))) {
            ElementalCombatEngine.dealRawReactionDamage(sw, owner, mob, dmg, Element.DENDRO, ReactionType.BLOOM);
        }
        sw.spawnParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.3, getZ(), 2, 0.4, 0.3, 0.4, 0.02);
        sw.spawnParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 0.3, getZ(), 18, 1.5, 0.6, 1.5, 0.08);
        sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_GENERIC_EXPLODE.value(), SoundCategory.PLAYERS, 0.6f, 1.5f);
        discard();
    }

    public void triggerBurgeon(ServerWorld sw, ServerPlayerEntity triggerPlayer, int triggerLevel, double triggerEm, double reactionBonus) {
        double dmg = ReactionCalculator.computeTransformativeDamage(ReactionType.BURGEON, triggerLevel, triggerEm, reactionBonus);
        Box area = getBoundingBox().expand(5.5);
        for (LivingEntity mob : sw.getEntitiesByClass(LivingEntity.class, area, e -> e.isAlive() && !(e instanceof ServerPlayerEntity))) {
            ElementalCombatEngine.dealRawReactionDamage(sw, triggerPlayer, mob, dmg, Element.DENDRO, ReactionType.BURGEON);
        }
        sw.spawnParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.4, getZ(), 4, 0.8, 0.5, 0.8, 0.05);
        sw.spawnParticles(ParticleTypes.FLAME, getX(), getY() + 0.4, getZ(), 24, 1.8, 0.8, 1.8, 0.12);
        sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_GENERIC_EXPLODE.value(), SoundCategory.PLAYERS, 0.9f, 1.1f);
        GenshinNetworking.broadcastPopup(sw, getX(), getY() + 0.9, getZ(), "BURGEON!", ReactionType.BURGEON.argbColor(), false, true);
        discard();
    }

    public void triggerHyperbloom(ServerWorld sw, ServerPlayerEntity triggerPlayer, int triggerLevel, double triggerEm, double reactionBonus) {
        double dmg = ReactionCalculator.computeTransformativeDamage(ReactionType.HYPERBLOOM, triggerLevel, triggerEm, reactionBonus);
        Box search = getBoundingBox().expand(14.0);
        List<LivingEntity> candidates = sw.getEntitiesByClass(LivingEntity.class, search,
                e -> e.isAlive() && !(e instanceof ServerPlayerEntity) && (e instanceof HostileEntity || e.getAttacker() != null || e.getMaxHealth() > 4f));
        LivingEntity nearest = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity c : candidates) {
            double d = c.squaredDistanceTo(this);
            if (d < bestDist) {
                bestDist = d;
                nearest = c;
            }
        }
        if (nearest != null) {
            // Draw homing particle trail from core to target!
            for (int step = 0; step <= 10; step++) {
                double t = step / 10.0;
                double px = getX() + (nearest.getX() - getX()) * t;
                double py = getY() + 0.4 + (nearest.getY() + nearest.getHeight() * 0.5 - (getY() + 0.4)) * t + Math.sin(t * Math.PI) * 1.1;
                double pz = getZ() + (nearest.getZ() - getZ()) * t;
                sw.spawnParticles(ParticleTypes.HAPPY_VILLAGER, px, py, pz, 2, 0.05, 0.05, 0.05, 0.01);
                sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, px, py, pz, 1, 0.05, 0.05, 0.05, 0.01);
            }
            ElementalCombatEngine.dealRawReactionDamage(sw, triggerPlayer, nearest, dmg, Element.DENDRO, ReactionType.HYPERBLOOM);
        }
        sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.9f, 1.7f);
        discard();
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        ageTicks = nbt.getInt("age");
        ownerLevel = Math.max(1, nbt.getInt("lv"));
        ownerEm = nbt.getDouble("em");
        if (nbt.containsUuid("owner")) ownerUuid = nbt.getUuid("owner");
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putInt("age", ageTicks);
        nbt.putInt("lv", ownerLevel);
        nbt.putDouble("em", ownerEm);
        if (ownerUuid != null) nbt.putUuid("owner", ownerUuid);
    }
}
