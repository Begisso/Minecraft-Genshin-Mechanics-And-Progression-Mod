package com.genshincraft.entity;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

import java.util.List;

/**
 * Pickupable Crystallize Elemental Shard dropped when Geo reacts with Pyro/Hydro/Cryo/Electro.
 * Walking near it grants the player an Elemental Shield!
 */
public class CrystallizeShardEntity extends Entity {
    private static final TrackedData<String> SHARD_ELEMENT =
            DataTracker.registerData(CrystallizeShardEntity.class, TrackedDataHandlerRegistry.STRING);

    private int ageTicks = 0;
    private float shieldHp = 6.0f;

    public CrystallizeShardEntity(EntityType<?> type, World world) {
        super(type, world);
    }

    public void configure(Element element, float shieldHp) {
        this.dataTracker.set(SHARD_ELEMENT, element.id());
        this.shieldHp = shieldHp;
    }

    public Element getShardElement() {
        return Element.fromId(this.dataTracker.get(SHARD_ELEMENT));
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(SHARD_ELEMENT, Element.PYRO.id());
    }

    @Override
    public void tick() {
        super.tick();
        ageTicks++;
        if (this.getWorld() instanceof ServerWorld sw) {
            if (ageTicks % 6 == 0) {
                sw.spawnParticles(ParticleTypes.END_ROD, getX(), getY() + 0.35, getZ(), 1, 0.15, 0.15, 0.15, 0.01);
            }
            Box pickupBox = getBoundingBox().expand(1.6);
            List<ServerPlayerEntity> players = sw.getEntitiesByClass(ServerPlayerEntity.class, pickupBox, Entity::isAlive);
            if (!players.isEmpty()) {
                ServerPlayerEntity p = players.get(0);
                Element el = getShardElement();
                AuraState aura = GenshinAttachments.getAura(p);
                aura.grantShield(el, shieldHp, 300); // 15s Crystallize shield
                sw.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1.0f, 1.3f);
                GenshinNetworking.broadcastPopup(sw, p.getX(), p.getY() + 2.0, p.getZ(),
                        el.displayName() + " Shield +" + String.format("%.1f", shieldHp), el.argbColor(), false, true);
                PartyManager.syncToClient(p);
                discard();
                return;
            }
            if (ageTicks >= 300) { // 15 seconds lifetime
                discard();
            }
        }
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        ageTicks = nbt.getInt("age");
        shieldHp = Math.max(1.0f, nbt.getFloat("shield"));
        if (nbt.contains("el")) {
            this.dataTracker.set(SHARD_ELEMENT, nbt.getString("el"));
        }
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        nbt.putInt("age", ageTicks);
        nbt.putFloat("shield", shieldHp);
        nbt.putString("el", getShardElement().id());
    }
}
