package com.genshincraft.gacha;

import net.minecraft.nbt.CompoundTag;

/**
 * Tracks per-player Genshin Impact pity & 50/50 guarantee counters SHARED across ALL banners
 * (every individual Character Event Banner, Weapon Banner, and Standard Banner) for that player!
 */
public class PityState {
    public static final class PoolPity {
        public int fiveStarPity = 0;
        public int fourStarPity = 0;
        public boolean fiveStarGuaranteed = false;
        public boolean fourStarGuaranteed = false;
        public int totalPulls = 0;

        public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("p5", fiveStarPity);
            nbt.putInt("p4", fourStarPity);
            nbt.putBoolean("g5", fiveStarGuaranteed);
            nbt.putBoolean("g4", fourStarGuaranteed);
            nbt.putInt("tot", totalPulls);
            return nbt;
        }

        public static PoolPity fromNbt(CompoundTag nbt) {
            PoolPity p = new PoolPity();
            p.fiveStarPity = nbt.getIntOr("p5", 0);
            p.fourStarPity = nbt.getIntOr("p4", 0);
            p.fiveStarGuaranteed = nbt.getBooleanOr("g5", false);
            p.fourStarGuaranteed = nbt.getBooleanOr("g4", false);
            p.totalPulls = nbt.getIntOr("tot", 0);
            return p;
        }
    }

    public PoolPity shared = new PoolPity();
    public int starglitter = 0;
    public int stardust = 0;

    public PoolPity forKind(BannerDef.BannerKind kind) {
        return shared;
    }

    public CompoundTag toNbt() {
        CompoundTag nbt = new CompoundTag();
        nbt.put("shared", shared.toNbt());
        nbt.putInt("glitter", starglitter);
        nbt.putInt("dust", stardust);
        return nbt;
    }

    public static PityState fromNbt(CompoundTag nbt) {
        PityState s = new PityState();
        if (nbt.contains("shared")) {
            s.shared = PoolPity.fromNbt(nbt.getCompoundOrEmpty("shared"));
        } else {
            for (String key : new String[]{"charEv", "weapEv", "std"}) {
                if (nbt.contains(key)) {
                    PoolPity old = PoolPity.fromNbt(nbt.getCompoundOrEmpty(key));
                    s.shared.fiveStarPity = Math.max(s.shared.fiveStarPity, old.fiveStarPity);
                    s.shared.fourStarPity = Math.max(s.shared.fourStarPity, old.fourStarPity);
                    s.shared.fiveStarGuaranteed |= old.fiveStarGuaranteed;
                    s.shared.fourStarGuaranteed |= old.fourStarGuaranteed;
                    s.shared.totalPulls += old.totalPulls;
                }
            }
        }
        s.starglitter = nbt.getIntOr("glitter", 0);
        s.stardust = nbt.getIntOr("dust", 0);
        return s;
    }
}
