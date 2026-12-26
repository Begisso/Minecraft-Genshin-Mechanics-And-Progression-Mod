package com.genshincraft.entity;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import com.genshincraft.sound.GenshinSounds;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Pickupable Crystallize Elemental Shard dropped when Geo reacts with Pyro/Hydro/Cryo/Electro.
 */
public class CrystallizeShardEntity extends Entity {
    private static final EntityDataAccessor<String> SHARD_ELEMENT =
            SynchedEntityData.defineId(CrystallizeShardEntity.class, EntityDataSerializers.STRING);

    private int ageTicks = 0;
    private float shieldHp = 6.0f;

    public CrystallizeShardEntity(EntityType<?> type, Level level) {
        super(type, level);
    }

    public void configure(Element element, float shieldHp) {
        this.entityData.set(SHARD_ELEMENT, element.id());
        this.shieldHp = shieldHp;
    }

    public Element getShardElement() {
        return Element.fromId(this.entityData.get(SHARD_ELEMENT));
    }

    public float getShieldHp() {
        return this.shieldHp;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(SHARD_ELEMENT, Element.PYRO.id());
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
            if (ageTicks % 6 == 0) {
                sw.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 0.35, getZ(), 1, 0.15, 0.15, 0.15, 0.01);
            }
            AABB pickupBox = getBoundingBox().inflate(1.6);
            List<ServerPlayer> players = sw.getEntitiesOfClass(ServerPlayer.class, pickupBox, Entity::isAlive);
            if (!players.isEmpty()) {
                ServerPlayer p = players.get(0);
                Element el = getShardElement();
                AuraState aura = GenshinAttachments.getAura(p);
                aura.grantShield(el, shieldHp, 300);
                com.genshincraft.gcsim.GcsimCombatBridge.onCrystallizePickup(GenshinAttachments.getPlayerData(p), el);
                GenshinSounds.play(sw, p.getX(), p.getY() + 0.8, p.getZ(), GenshinSounds.REACTION_CRYSTALLIZE_PICKUP, SoundSource.PLAYERS, 0.9f, 1.05f);
                GenshinNetworking.broadcastPopup(sw, p.getX(), p.getY() + 2.0, p.getZ(),
                        el.displayName() + " Shield +" + String.format("%.1f", shieldHp), el.argbColor(), false, true);
                PartyManager.syncToClient(p);
                discard();
                return;
            }
            if (ageTicks >= 300) {
                discard();
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        ageTicks = input.getIntOr("age", 0);
        shieldHp = Math.max(1.0f, input.getFloatOr("shield", 6.0f));
        String el = input.getStringOr("el", "");
        if (!el.isEmpty()) {
            this.entityData.set(SHARD_ELEMENT, el);
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putInt("age", ageTicks);
        output.putFloat("shield", shieldHp);
        output.putString("el", getShardElement().id());
    }
}
