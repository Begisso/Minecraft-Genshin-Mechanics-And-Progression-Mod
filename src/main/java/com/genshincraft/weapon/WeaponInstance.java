package com.genshincraft.weapon;

import net.minecraft.nbt.NbtCompound;

import java.util.UUID;

/**
 * An owned weapon instance with level (1-90), ascension (0-6), and refinement (R1-R5).
 */
public class WeaponInstance {
    public final UUID uuid;
    public final String weaponId;
    public int level;
    public int ascension;
    public int refinement; // 1..5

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

    public boolean levelUp(int delta) {
        int cap = maxLevelForAscension();
        if (level >= cap) {
            if (ascension < 6) {
                ascension++;
                cap = maxLevelForAscension();
            } else {
                return false;
            }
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

    public NbtCompound toNbt() {
        NbtCompound nbt = new NbtCompound();
        nbt.putUuid("uuid", uuid);
        nbt.putString("id", weaponId);
        nbt.putInt("lv", level);
        nbt.putInt("asc", ascension);
        nbt.putInt("ref", refinement);
        return nbt;
    }

    public static WeaponInstance fromNbt(NbtCompound nbt) {
        UUID id = nbt.containsUuid("uuid") ? nbt.getUuid("uuid") : UUID.randomUUID();
        return new WeaponInstance(
                id,
                nbt.getString("id"),
                Math.max(1, nbt.getInt("lv")),
                nbt.getInt("asc"),
                Math.max(1, nbt.getInt("ref"))
        );
    }
}
