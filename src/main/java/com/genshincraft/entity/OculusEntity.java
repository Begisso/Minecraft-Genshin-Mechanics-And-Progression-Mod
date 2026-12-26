package com.genshincraft.entity;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.GenshinWorldData;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import com.genshincraft.progression.TravelerOculiProgression;
import com.genshincraft.sound.GenshinSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.UUID;

/**
 * Floating collectible Genshin Impact Elemental Oculus (Anemoculus, Geoculus, Electroculus,
 * Dendroculus, Hydroculus, Pyroculus, Cryoculus).
 * Emits soft crystalline chimes when players approach within 22 blocks, auto-collects on proximity
 * or right-click, unlocks Traveler elements at 20 Oculi and Constellations C1..C6 at 40..140!
 */
public class OculusEntity extends Entity {
    private static final EntityDataAccessor<String> OCULUS_ELEMENT =
            SynchedEntityData.defineId(OculusEntity.class, EntityDataSerializers.STRING);

    private UUID recordId = null;
    private int ageTicks = 0;

    public OculusEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    public void configure(Element element, UUID recordId) {
        Element safe = (element == null || element == Element.PHYSICAL) ? Element.ANEMO : element;
        this.entityData.set(OCULUS_ELEMENT, safe.id());
        this.recordId = recordId;
    }

    public Element getOculusElement() {
        Element el = Element.fromId(this.entityData.get(OCULUS_ELEMENT));
        return el == Element.PHYSICAL ? Element.ANEMO : el;
    }

    public UUID getRecordId() {
        return recordId;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OCULUS_ELEMENT, Element.ANEMO.id());
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public boolean displayFireAnimation() {
        return false;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, net.minecraft.world.phys.Vec3 location) {
        if (!this.level().isClientSide() && player instanceof ServerPlayer sp) {
            collectBy(sp);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void tick() {
        super.tick();
        ageTicks++;
        if (this.level() instanceof ServerLevel sw) {
            Element el = getOculusElement();

            // Gentle shimmering elemental aura particles
            if (ageTicks % 8 == 0) {
                ElementalCombatEngine.spawnElementParticles(sw, getX(), getY() + 0.55, getZ(), el, 2);
                sw.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 0.55, getZ(), 1, 0.25, 0.25, 0.25, 0.01);
            }

            // Authentic Genshin proximity resonance chime every ~4.5 seconds when a player is within 24 blocks!
            if (ageTicks % 90 == 0) {
                List<ServerPlayer> nearby = sw.getEntitiesOfClass(ServerPlayer.class,
                        getBoundingBox().inflate(24.0), Entity::isAlive);
                for (ServerPlayer sp : nearby) {
                    GenshinSounds.play(sw, getX(), getY() + 0.5, getZ(),
                            GenshinSounds.WORLD_COMPASS_PING, SoundSource.AMBIENT, 0.55f, 1.18f);
                }
            }

            // Auto-collect when player touches or glides within 2.3 blocks!
            AABB pickupBox = getBoundingBox().inflate(2.1);
            List<ServerPlayer> collectors = sw.getEntitiesOfClass(ServerPlayer.class, pickupBox,
                    p -> p.isAlive() && !p.isSpectator());
            if (!collectors.isEmpty()) {
                collectBy(collectors.get(0));
            }
        }
    }

    public void collectBy(ServerPlayer player) {
        if (this.isRemoved() || !(this.level() instanceof ServerLevel sw)) return;
        Element el = getOculusElement();
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        PlayerGenshinData.OculusCollectResult res = data.collectOculus(el);

        // Remove from world persistent registry so Oculi Compass immediately targets the next closest Oculus!
        if (recordId != null && sw.getServer() != null) {
            GenshinAttachments.getWorldData(sw.getServer()).removeOculus(recordId);
        }

        String ocName = TravelerOculiProgression.oculusName(el);
        boolean unlocked = data.roster.containsKey(TravelerOculiProgression.travelerIdFor(el));
        int nextTarget = TravelerOculiProgression.nextOculiMilestone(res.newCount(), unlocked);
        String progressStr = nextTarget > 0
                ? (" (" + res.newCount() + "/" + nextTarget + ")")
                : (" (" + res.newCount() + " — MAX C6!)");

        GenshinSounds.play(sw, player.getX(), player.getY() + 1.0, player.getZ(),
                GenshinSounds.WORLD_OCULUS_COLLECT, SoundSource.PLAYERS, 0.95f, 1.05f);
        ElementalCombatEngine.spawnElementParticles(sw, getX(), getY() + 0.5, getZ(), el, 24);
        sw.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 0.6, getZ(), 14, 0.5, 0.5, 0.5, 0.06);

        if (res.unlockedTraveler()) {
            GenshinSounds.play(sw, player.getX(), player.getY() + 1.0, player.getZ(),
                    GenshinSounds.UI_ASCEND, SoundSource.PLAYERS, 1.0f, 1.0f);
            player.sendSystemMessage(Component.literal("★ RESONATED WITH " + el.displayName().toUpperCase()
                    + "! Unlocked Traveler (" + el.displayName() + ") at " + res.newCount() + " " + ocName + "!")
                    .withStyle(s -> s.withColor(el.rgbColor())));
            player.sendOverlayMessage(Component.literal("★ UNLOCKED Traveler (" + el.displayName() + ")! Statue Mastery increased!")
                    .withStyle(s -> s.withColor(0xFFD740)));
        } else if (res.newConstellation() > 0) {
            GenshinSounds.play(sw, player.getX(), player.getY() + 1.0, player.getZ(),
                    GenshinSounds.UI_CONSTELLATION, SoundSource.PLAYERS, 1.0f, 1.05f);
            player.sendSystemMessage(Component.literal("★ Traveler (" + el.displayName() + ") Constellation C"
                    + res.newConstellation() + " Unlocked! (" + res.newCount() + " " + ocName
                    + " — Statue Healing & Teleport Range increased!)")
                    .withStyle(s -> s.withColor(0xFFD740)));
            player.sendOverlayMessage(Component.literal("★ Traveler (" + el.displayName() + ") C" + res.newConstellation() + " Unlocked!")
                    .withStyle(s -> s.withColor(0xFFD740)));
        } else {
            player.sendOverlayMessage(Component.literal("✦ Collected " + ocName + progressStr)
                    .withStyle(s -> s.withColor(el.rgbColor())));
        }

        GenshinNetworking.broadcastPopup(sw, getX(), getY() + 1.2, getZ(),
                "+1 " + ocName, el.argbColor(), true, true);

        // Clear compass target on client if player just picked up a tracked Oculus
        ServerPlayNetworking.send(player, new GenshinNetworking.OculusCompassTargetPayload(false, "", 0, 0, 0, ""));

        PartyManager.enforceHotbarSlots(player);
        PartyManager.syncToClient(player);
        discard();
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        ageTicks = input.getIntOr("age", 0);
        String el = input.getStringOr("el", "anemo");
        this.entityData.set(OCULUS_ELEMENT, el.isEmpty() ? "anemo" : el);
        String recStr = input.getStringOr("recId", "");
        if (!recStr.isEmpty()) {
            try { recordId = UUID.fromString(recStr); } catch (Exception ignored) { recordId = null; }
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putInt("age", ageTicks);
        output.putString("el", getOculusElement().id());
        if (recordId != null) {
            output.putString("recId", recordId.toString());
        }
    }
}
