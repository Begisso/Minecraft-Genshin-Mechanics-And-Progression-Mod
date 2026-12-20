package com.genshincraft.weapon;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/**
 * An owned weapon instance with level (1-90), ascension (0-6), and refinement (R1-R5).
 */
public class WeaponInstance {
    public final UUID uuid;
    public final String weaponId;
    public int level;
    public int ascension;
    public int refinement;

    public WeaponInstance(UUID uuid, String weaponId, int level, int ascension, int refinement) {
        this.uuid = uuid;
        this.weaponId = weaponId;
        this.level = Math.max(1, Math.min(90, level));
        this.ascension = Math.max(0, Math.min(6, ascension));
        this.refinement = Math.max(1, Math.min(5, refinement));
    }

    public static WeaponInstance createNew(String weaponId) {
        return new WeaponInstance(UUID.randomUUID(), weaponId, 1, 0, 1);
    }

    public WeaponDef def() {
        return WeaponRegistry.get(weaponId);
    }

    public int maxLevelForAscension() {
        return switch (ascension) {
            case 0 -> 20;
            case 1 -> 40;
            case 2 -> 50;
            case 3 -> 60;
            case 4 -> 70;
            case 5 -> 80;
            default -> 90;
        };
    }

    public boolean canAscend() {
        return ascension < 6 && level >= maxLevelForAscension();
    }

    public boolean ascend() {
        if (!canAscend()) return false;
        ascension++;
        return true;
    }

    /**
     * Levels the weapon up by {@code delta} levels, stopping strictly at the current Ascension cap
     * (20 / 40 / 50 / 60 / 70 / 80 / 90) so players must Ascend their weapon to unlock higher caps!
     */
    public boolean levelUp(int delta) {
        int cap = maxLevelForAscension();
        if (level >= cap) {
            return false;
        }
        int next = Math.min(cap, level + delta);
        if (next == level) return false;
        level = next;
        return true;
    }

    public boolean refine() {
        if (refinement >= 5) return false;
        refinement++;
        return true;
    }

    public CompoundTag toNbt() {
        CompoundTag nbt = new CompoundTag();
        nbt.putString("uuid", uuid.toString());
        nbt.putString("id", weaponId);
        nbt.putInt("lv", level);
        nbt.putInt("asc", ascension);
        nbt.putInt("ref", refinement);
        return nbt;
    }

    public static WeaponInstance fromNbt(CompoundTag nbt) {
        UUID id;
        try {
            String s = nbt.getStringOr("uuid", "");
            id = s.isEmpty() ? UUID.randomUUID() : UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            id = UUID.randomUUID();
        }
        return new WeaponInstance(
                id,
                nbt.getStringOr("id", "dull_blade"),
                Math.max(1, nbt.getIntOr("lv", 1)),
                nbt.getIntOr("asc", 0),
                Math.max(1, nbt.getIntOr("ref", 1))
        );
    }
}
