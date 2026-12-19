package com.genshincraft.gacha;

import net.minecraft.nbt.NbtCompound;

/**
 * Tracks authentic Genshin Impact pity & 50/50 guarantee counters across banner pools.
 */
public class PityState {
    public static final class PoolPity {
        public int fiveStarPity = 0;
        public int fourStarPity = 0;
        public boolean fiveStarGuaranteed = false;
        public boolean fourStarGuaranteed = false;
        public int totalPulls = 0;

        public NbtCompound toNbt() {
            NbtCompound nbt = new NbtCompound();
            nbt.putInt("p5", fiveStarPity);
            nbt.putInt("p4", fourStarPity);
            nbt.putBoolean("g5", fiveStarGuaranteed);
            nbt.putBoolean("g4", fourStarGuaranteed);
            nbt.putInt("tot", totalPulls);
            return nbt;
        }

        public static PoolPity fromNbt(NbtCompound nbt) {
            PoolPity p = new PoolPity();
            p.fiveStarPity = nbt.getInt("p5");
            p.fourStarPity = nbt.getInt("p4");
            p.fiveStarGuaranteed = nbt.getBoolean("g5");
            p.fourStarGuaranteed = nbt.getBoolean("g4");
            p.totalPulls = nbt.getInt("tot");
            return p;
        }
    }

    public PoolPity characterEvent = new PoolPity();
    public PoolPity weaponEvent = new PoolPity();
    public PoolPity standard = new PoolPity();
    public int starglitter = 0;
    public int stardust = 0;

    public PoolPity forKind(BannerDef.BannerKind kind) {
        return switch (kind) {
            case CHARACTER_EVENT -> characterEvent;
            case WEAPON_EVENT -> weaponEvent;
            case STANDARD -> standard;
        };
    }

    public NbtCompound toNbt() {
        NbtCompound nbt = new NbtCompound();
        nbt.put("charEv", characterEvent.toNbt());
        nbt.put("weapEv", weaponEvent.toNbt());
        nbt.put("std", standard.toNbt());
        nbt.putInt("glitter", starglitter);
        nbt.putInt("dust", stardust);
        return nbt;
    }

    public static PityState fromNbt(NbtCompound nbt) {
        PityState s = new PityState();
        if (nbt.contains("charEv")) s.characterEvent = PoolPity.fromNbt(nbt.getCompound("charEv"));
        if (nbt.contains("weapEv")) s.weaponEvent = PoolPity.fromNbt(nbt.getCompound("weapEv"));
        if (nbt.contains("std")) s.standard = PoolPity.fromNbt(nbt.getCompound("std"));
        s.starglitter = nbt.getInt("glitter");
        s.stardust = nbt.getInt("dust");
        return s;
    }
}
