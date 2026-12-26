package com.genshincraft.entity;

import com.genshincraft.character.AbilityVfxEngine;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.element.ReactionCalculator;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.sound.GenshinSounds;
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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Abyss + Hydro (Replica) Clone Entity:
 * - Purple translucent clone lasting 6 + 0.01*EM seconds.
 * - Hydro-elemental (continuously holds Hydro aura, NOT immune to Hydro!).
 * - Deals (25% + 0.02%*EM) of original entity's damage.
 * - Enemy Replica ALWAYS chases and attacks the original enemy it was cloned from!
 * - Player Replica wears the player's gear & active Genshin character, and casts their Normal Attacks,
 *   Elemental Skill, and Elemental Burst!
 */
public class ReplicaEntity extends PathfinderMob {
    private static final EntityDataAccessor<Boolean> IS_PLAYER_REPLICA =
            SynchedEntityData.defineId(ReplicaEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> CHARACTER_ID =
            SynchedEntityData.defineId(ReplicaEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> CLONE_SCALE =
            SynchedEntityData.defineId(ReplicaEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<String> ORIGINAL_ENTITY_TYPE =
            SynchedEntityData.defineId(ReplicaEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> IS_BABY =
            SynchedEntityData.defineId(ReplicaEntity.class, EntityDataSerializers.BOOLEAN);

    private UUID originalEntityUuid = null;
    private UUID creatorPlayerUuid = null;
    private int remainingTicks = 120;
    private double damageRatio = 0.15;
    private double baseDamage = 4.0;
    private int attackCooldown = 8;
    private int skillCooldown = 36;
    private boolean burstCast = false;
    private int ageTicks = 0;

    public ReplicaEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.MOVEMENT_SPEED, 0.34)
                .add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(IS_PLAYER_REPLICA, false);
        builder.define(CHARACTER_ID, "");
        builder.define(CLONE_SCALE, 1.0f);
        builder.define(ORIGINAL_ENTITY_TYPE, "");
        builder.define(IS_BABY, false);
    }

    public boolean isPlayerReplica() {
        return this.entityData.get(IS_PLAYER_REPLICA);
    }

    public String getCharacterId() {
        return this.entityData.get(CHARACTER_ID);
    }

    public float getCloneScale() {
        return Math.max(0.55f, Math.min(2.2f, this.entityData.get(CLONE_SCALE)));
    }

    public String getOriginalEntityTypeId() {
        return this.entityData.get(ORIGINAL_ENTITY_TYPE);
    }

    public boolean isClonedBaby() {
        return this.entityData.get(IS_BABY);
    }

    public void configureFromTarget(LivingEntity original, ServerPlayer creator, double creatorEm) {
        this.originalEntityUuid = original.getUUID();
        this.creatorPlayerUuid = creator != null ? creator.getUUID() : null;
        this.remainingTicks = ReactionCalculator.computeReplicaDurationTicks(creatorEm);
        this.damageRatio = ReactionCalculator.computeReplicaDamageRatio(creatorEm);

        float hp = Math.max(16.0f, Math.min(120.0f, original.getMaxHealth() * 0.65f));
        var maxHpAttr = this.getAttribute(Attributes.MAX_HEALTH);
        if (maxHpAttr != null) maxHpAttr.setBaseValue(hp);
        this.setHealth(hp);

        float scale = Math.max(0.65f, Math.min(1.85f, original.getBbHeight() / 1.85f));
        this.entityData.set(CLONE_SCALE, scale);
        this.entityData.set(IS_BABY, original.isBaby());

        if (original instanceof ServerPlayer sp) {
            this.entityData.set(IS_PLAYER_REPLICA, true);
            this.entityData.set(ORIGINAL_ENTITY_TYPE, "");
            PlayerGenshinData data = GenshinAttachments.getPlayerData(sp);
            CharacterInstance ci = data.getActiveCharacter();
            if (ci != null) {
                this.entityData.set(CHARACTER_ID, ci.characterId);
                ComputedStats st = data.computeStats(ci);
                this.baseDamage = Math.max(4.0, st.totalAtk() * 0.55);
            } else {
                this.baseDamage = 6.0;
            }
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                this.setItemSlot(slot, sp.getItemBySlot(slot).copy());
                this.setDropChance(slot, 0.0f);
            }
        } else {
            this.entityData.set(IS_PLAYER_REPLICA, false);
            var typeKey = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(original.getType());
            this.entityData.set(ORIGINAL_ENTITY_TYPE, typeKey != null ? typeKey.toString() : "");
            var atkAttr = original.getAttribute(Attributes.ATTACK_DAMAGE);
            this.baseDamage = atkAttr != null ? Math.max(2.5, atkAttr.getValue()) : Math.max(3.5, original.getMaxHealth() * 0.12);
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                this.setItemSlot(slot, original.getItemBySlot(slot).copy());
                this.setDropChance(slot, 0.0f);
            }
        }
    }

    @Override
    protected boolean shouldDropLoot(ServerLevel level) {
        return false;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        ageTicks++;
        if (!(this.level() instanceof ServerLevel sw)) return;

        // Replica is Hydro-elemental and continuously holds Hydro aura (NOT immune to Hydro!)
        if (ageTicks % 6 == 0) {
            GenshinAttachments.getAura(this).setAura(Element.HYDRO, 0.8f, 0.08f);
            sw.sendParticles(new DustParticleOptions(0xA45AFF, 1.35f), getX(), getY() + getBbHeight() * 0.5, getZ(), 2, 0.3, 0.45, 0.3, 0.02);
            sw.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.5, getZ(), 2, 0.25, 0.25, 0.25, 0.03);
        }

        remainingTicks--;
        if (remainingTicks <= 0) {
            sw.sendParticles(new DustParticleOptions(0x9C55FF, 1.7f), getX(), getY() + 0.9, getZ(), 18, 0.45, 0.6, 0.45, 0.06);
            discard();
            return;
        }

        // Always locate & relentlessly attack the original entity!
        Entity targetEnt = originalEntityUuid == null ? null : sw.getEntity(originalEntityUuid);
        if (!(targetEnt instanceof LivingEntity target) || !target.isAlive()) {
            return;
        }
        // Respect Luminescence (cannot deal damage while Luminescent!)
        if (GenshinAttachments.getAura(this).isLuminescent()) {
            return;
        }

        this.getLookControl().setLookAt(target, 30.0f, 30.0f);
        double distSq = this.distanceToSqr(target);
        if (distSq > 5.0) {
            this.getNavigation().moveTo(target, 1.28);
            // Smooth dash-step if stuck far away
            if (ageTicks % 20 == 0 && distSq > 42.0 && distSq < 256.0) {
                Vec3 dir = target.position().subtract(this.position()).normalize();
                this.setDeltaMovement(dir.x * 0.55, 0.25, dir.z * 0.55);
                this.syncVelocity = true;
            }
        } else {
            this.getNavigation().stop();
        }

        if (attackCooldown > 0) attackCooldown--;
        if (skillCooldown > 0) skillCooldown--;

        double hitDmg = Math.max(0.5, baseDamage * damageRatio);

        if (isPlayerReplica()) {
            // Player Replica uses the cloned character's element, skills & burst!
            String cid = getCharacterId();
            Element charEl = (!cid.isEmpty() && com.genshincraft.character.CharacterRegistry.exists(cid))
                    ? com.genshincraft.character.CharacterRegistry.get(cid).element()
                    : Element.HYDRO;
            if (charEl == Element.PHYSICAL) charEl = Element.HYDRO;

            // Cast Ultimate (Elemental Burst) once around tick 45 if within 9 blocks!
            if (!burstCast && ageTicks >= 45 && distSq <= 81.0) {
                burstCast = true;
                double burstDmg = hitDmg * 2.4;
                AbilityVfxEngine.playShockwave(sw, target.getX(), target.getY() + 0.15, target.getZ(), charEl, 4.2f, 0.45f);
                GenshinSounds.playCharacterSkill(sw, position(), cid, charEl, true);
                GenshinNetworking.broadcastPopup(sw, getX(), getY() + getBbHeight() + 0.65, getZ(),
                        "★ REPLICA BURST!", 0xFFD088FF, true, true);
                dealReplicaHit(sw, target, burstDmg, charEl);
                attackCooldown = 18;
                return;
            }

            // Cast Elemental Skill every 46 ticks if within 7 blocks!
            if (skillCooldown <= 0 && distSq <= 49.0) {
                skillCooldown = 46;
                double skillDmg = hitDmg * 1.65;
                AbilityVfxEngine.playShockwave(sw, target.getX(), target.getY() + 0.2, target.getZ(), charEl, 2.8f, 0.35f);
                GenshinSounds.playCharacterSkill(sw, position(), cid, charEl, false);
                GenshinNetworking.broadcastPopup(sw, getX(), getY() + getBbHeight() + 0.55, getZ(),
                        "✦ REPLICA SKILL!", 0xFFB888FF, false, true);
                dealReplicaHit(sw, target, skillDmg, charEl);
                attackCooldown = 16;
                return;
            }

            // Normal attack every 18 ticks when in melee/ranged reach
            if (attackCooldown <= 0 && distSq <= 16.0) {
                attackCooldown = 18;
                this.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
                sw.playSound(null, getX(), getY() + 0.8, getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.HOSTILE, 0.65f, 1.15f);
                dealReplicaHit(sw, target, hitDmg, charEl);
            }
        } else {
            // Enemy Replica attacks its original mob relentlessly with Hydro-infused strikes!
            if (attackCooldown <= 0 && distSq <= 9.0) {
                attackCooldown = 18;
                this.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
                sw.playSound(null, getX(), getY() + 0.8, getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.NEUTRAL, 0.65f, 1.2f);
                dealReplicaHit(sw, target, hitDmg, Element.HYDRO);
            }
        }
    }

    private void dealReplicaHit(ServerLevel sw, LivingEntity target, double dmg, Element el) {
        if (target == null || !target.isAlive()) return;
        ServerPlayer creator = creatorPlayerUuid == null ? null : sw.getServer().getPlayerList().getPlayer(creatorPlayerUuid);
        target.setInvulnerableTime(0);
        DamageSource src = sw.damageSources().mobAttack(this);
        target.hurtServer(sw, src, (float) dmg);
        ElementalCombatEngine.applyExternalElement(sw, target, this, el, 1.0f, 50, "replica_" + getId());
        ElementalCombatEngine.spawnElementParticles(sw, target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(), el, 8);
        GenshinNetworking.broadcastPopup(sw, target.getX(), target.getY() + target.getBbHeight() + 0.45, target.getZ(),
                String.format("%.1f", dmg), 0xFFB288FF, false, false);
        if (creator != null && !creator.isCreative()) {
            GenshinAttachments.getPlayerData(creator).triggerCombatSwapLock();
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        remainingTicks = input.getIntOr("rem", 120);
        damageRatio = input.getDoubleOr("ratio", 0.25);
        baseDamage = input.getDoubleOr("baseDmg", 4.0);
        this.entityData.set(IS_PLAYER_REPLICA, input.getBooleanOr("isPlayer", false));
        this.entityData.set(CHARACTER_ID, input.getStringOr("charId", ""));
        this.entityData.set(CLONE_SCALE, input.getFloatOr("scale", 1.0f));
        this.entityData.set(ORIGINAL_ENTITY_TYPE, input.getStringOr("origType", ""));
        this.entityData.set(IS_BABY, input.getBooleanOr("isBaby", false));
        String orig = input.getStringOr("origUuid", "");
        if (!orig.isEmpty()) {
            try { originalEntityUuid = UUID.fromString(orig); } catch (Exception ignored) {}
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("rem", remainingTicks);
        output.putDouble("ratio", damageRatio);
        output.putDouble("baseDmg", baseDamage);
        output.putBoolean("isPlayer", isPlayerReplica());
        output.putString("charId", getCharacterId());
        output.putFloat("scale", getCloneScale());
        output.putString("origType", getOriginalEntityTypeId());
        output.putBoolean("isBaby", isClonedBaby());
        if (originalEntityUuid != null) output.putString("origUuid", originalEntityUuid.toString());
    }
}
