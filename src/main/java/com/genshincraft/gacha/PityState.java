package com.genshincraft.gacha;

import net.minecraft.nbt.NbtCompound;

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

    /** Single per-player pity pool shared across ALL banners (Character, Weapon & Standard). */
    public PoolPity shared = new PoolPity();
    public int starglitter = 0;
    public int stardust = 0;

    public PoolPity forKind(BannerDef.BannerKind kind) {
        return shared;
    }

    public NbtCompound toNbt() {
        NbtCompound nbt = new NbtCompound();
        nbt.put("shared", shared.toNbt());
        nbt.putInt("glitter", starglitter);
        nbt.putInt("dust", stardust);
        return nbt;
    }

    public static PityState fromNbt(NbtCompound nbt) {
        PityState s = new PityState();
        if (nbt.contains("shared")) {
            s.shared = PoolPity.fromNbt(nbt.getCompound("shared"));
        } else {
            // Backwards-compatible migration from older split-pool saves: keep highest pity & guarantees!
            for (String key : new String[]{"charEv", "weapEv", "std"}) {
                if (nbt.contains(key)) {
                    PoolPity old = PoolPity.fromNbt(nbt.getCompound(key));
                    s.shared.fiveStarPity = Math.max(s.shared.fiveStarPity, old.fiveStarPity);
                    s.shared.fourStarPity = Math.max(s.shared.fourStarPity, old.fourStarPity);
                    s.shared.fiveStarGuaranteed |= old.fiveStarGuaranteed;
                    s.shared.fourStarGuaranteed |= old.fourStarGuaranteed;
                    s.shared.totalPulls += old.totalPulls;
                }
            }
        }
        s.starglitter = nbt.getInt("glitter");
        s.stardust = nbt.getInt("dust");
        return s;
    }
}
