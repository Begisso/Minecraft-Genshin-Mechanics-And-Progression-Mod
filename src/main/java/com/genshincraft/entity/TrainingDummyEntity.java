package com.genshincraft.entity;

import com.genshincraft.item.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Craftable (Pumpkin + 2 Obsidian vertical line) immortal Training DPS Dummy!
 * - Accepts ALL Genshin attacks, reactions, elemental auras, RES/DEF shreds, Bloom/Hyperbloom & Cryo homing traces
 * - Zero invulnerability frames (invulnerableTime = 0) so multi-hit rotations never drop damage ticks
 * - Live floating nameplate readout: rolling DPS, Total DMG, Last Hit, and Peak Hit (auto-resets after 5s idle)
 * - Right-Click resets stats immediately; Sneak + Right-Click picks up and returns the Training Dummy item!
 */
public class TrainingDummyEntity extends PathfinderMob {
    public static final int IDLE_RESET_TICKS = 100; // 5.0 seconds without hits starts a fresh rotation

    /** Pure JVM DPS accumulator (easily unit-tested without Minecraft world state). */
    public static final class DpsTracker {
        private double totalDamage = 0.0;
        private double lastHit = 0.0;
        private double maxHit = 0.0;
        private int hitCount = 0;
        private long firstHitTick = -1L;
        private long lastHitTick = -1L;

        public void recordHit(double damage, long nowTick) {
            if (damage <= 0.0) return;
            if (lastHitTick < 0L || (nowTick - lastHitTick) > IDLE_RESET_TICKS) {
                totalDamage = 0.0;
                maxHit = 0.0;
                hitCount = 0;
                firstHitTick = nowTick;
            }
            totalDamage += damage;
            lastHit = damage;
            if (damage > maxHit) maxHit = damage;
            hitCount++;
            lastHitTick = nowTick;
        }

        public double computeDps(long nowTick) {
            if (hitCount == 0 || firstHitTick < 0L) return 0.0;
            long idle = Math.max(0L, nowTick - lastHitTick);
            // Freeze elapsed window shortly after combo stops so the final rotation DPS stays readable for ~4s!
            long effectiveEnd = idle <= 25L ? nowTick : lastHitTick;
            double elapsedSec = Math.max(1.0, (effectiveEnd - firstHitTick) / 20.0);
            return totalDamage / elapsedSec;
        }

        public boolean isActive(long nowTick) {
            return hitCount > 0 && lastHitTick >= 0L && (nowTick - lastHitTick) <= (IDLE_RESET_TICKS + 40L);
        }

        public double totalDamage() { return totalDamage; }
        public double lastHit() { return lastHit; }
        public double maxHit() { return maxHit; }
        public int hitCount() { return hitCount; }

        public void reset() {
            totalDamage = 0.0;
            lastHit = 0.0;
            maxHit = 0.0;
            hitCount = 0;
            firstHitTick = -1L;
            lastHitTick = -1L;
        }
    }

    private final DpsTracker dps = new DpsTracker();
    private int lastNameSyncTick = -10;

    public TrainingDummyEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.setCustomNameVisible(true);
        this.setCustomName(idleName());
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 100_000.0)
                .add(Attributes.MOVEMENT_SPEED, 0.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.ARMOR, 0.0);
    }

    @Override
    protected void registerGoals() {
        // Stationary target dummy: zero AI goals!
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
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(Entity entity) {
        // Immovable obsidian totem!
    }

    @Override
    protected void doPush(Entity entity) {
        // Immovable obsidian totem!
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 dm = this.getDeltaMovement();
        this.setDeltaMovement(0.0, Math.min(0.0, dm.y), 0.0);
        this.yBodyRot = this.getYRot();
        this.yHeadRot = this.getYRot();

        if (this.level() instanceof ServerLevel sw) {
            if (this.getHealth() < this.getMaxHealth()) {
                this.setHealth(this.getMaxHealth());
            }
            if (this.tickCount - lastNameSyncTick >= 5) {
                lastNameSyncTick = this.tickCount;
                refreshReadout(sw.getGameTime());
            }
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD)) {
            return super.hurtServer(level, source, amount);
        }
        if (amount <= 0.0f) return false;

        // Because TrainingDummyEntity bypasses super.hurtServer (for zero i-frames), apply melee Aspect
        // & bow Arrow elemental enchantments directly here so auras, reactions & amplified DPS work 100%!
        amount = com.genshincraft.enchantment.ElementalEnchantments.processEnchantedDamageHit(level, source, this, amount);

        this.dps.recordHit(amount, level.getGameTime());
        // Does not call super.hurtServer -> zero vanilla invulnerability frames, so multi-hit rotations never drop ticks!
        this.hurtTime = 8;
        this.hurtDuration = 8;
        this.setHealth(this.getMaxHealth());
        this.setDeltaMovement(Vec3.ZERO);
        this.lastNameSyncTick = this.tickCount;
        refreshReadout(level.getGameTime());

        level.playSound(null, this.getX(), this.getY() + 1.0, this.getZ(),
                SoundEvents.ARMOR_STAND_HIT, SoundSource.NEUTRAL, 0.55f, 1.05f + level.getRandom().nextFloat() * 0.15f);
        return true;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (this.level() instanceof ServerLevel sw && player instanceof ServerPlayer sp) {
            if (sp.isShiftKeyDown()) {
                ItemStack drop = new ItemStack(ModItems.TRAINING_DUMMY);
                if (!sp.isCreative() && !sp.getInventory().add(drop)) {
                    sp.drop(drop, false, Prediction.SERVER_ONLY);
                }
                sw.playSound(null, this.getX(), this.getY() + 0.8, this.getZ(),
                        SoundEvents.ARMOR_STAND_BREAK, SoundSource.PLAYERS, 0.85f, 1.0f);
                sp.sendOverlayMessage(Component.literal("✦ Picked up Training DPS Dummy!")
                        .withStyle(s -> s.withColor(0xFFD740)));
                this.discard();
                return InteractionResult.SUCCESS;
            }
            this.dps.reset();
            this.setCustomName(idleName());
            sp.sendOverlayMessage(Component.literal("✦ Training Dummy DPS reset! (Sneak + Right-Click to pick up)")
                    .withStyle(s -> s.withColor(0x99EEFF)));
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.SUCCESS;
    }

    private void refreshReadout(long nowTick) {
        if (!dps.isActive(nowTick)) {
            this.setCustomName(idleName());
            return;
        }
        String text = String.format("§eDPS: §f%.1f  §7|  §bTotal: §f%.1f  §7|  §cLast: §f%.1f  §7|  §6Max: §f%.1f",
                dps.computeDps(nowTick), dps.totalDamage(), dps.lastHit(), dps.maxHit());
        this.setCustomName(Component.literal(text));
    }

    private static Component idleName() {
        return Component.literal("§6✦ Training DPS Dummy §7(Hit to test · Sneak+RClick to pick up)");
    }
}
