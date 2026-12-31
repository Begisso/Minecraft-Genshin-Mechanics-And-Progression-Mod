package com.genshincraft.weapon;

import com.genshincraft.enchantment.GenshinWeaponEnchantment;
import net.minecraft.nbt.CompoundTag;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * An owned weapon instance with level (1-90), ascension (0-6), refinement (R1-R5),
 * and up to 3 Genshin Weapon Enchantments (scaled by World Level!).
 */
public class WeaponInstance {
    public final UUID uuid;
    public final String weaponId;
    public int level;
    public int ascension;
    public int refinement;
    public final Map<String, Integer> enchantments = new LinkedHashMap<>();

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

    public int getEnchantmentLevel(GenshinWeaponEnchantment ench) {
        if (ench == null) return 0;
        return Math.max(0, enchantments.getOrDefault(ench.id, 0));
    }

    /**
     * Applies {@code ench} at Lv.1 (replacing any existing enchantment in the same mutually exclusive category)
     * or upgrades its existing level by +1 up to {@code maxLevelCap}. Returns the new level, or 0 if already maxed.
     */
    public int applyOrUpgradeEnchantment(GenshinWeaponEnchantment ench, int maxLevelCap) {
        if (ench == null) return 0;
        int cur = getEnchantmentLevel(ench);
        int cap = Math.max(1, maxLevelCap);
        if (cur >= cap) return 0;
        if (cur == 0) {
            // Mutually exclusive within the same category (Core Offense / Combat Flow / Elemental / Tactical)
            enchantments.entrySet().removeIf(e -> {
                GenshinWeaponEnchantment existing = GenshinWeaponEnchantment.fromId(e.getKey());
                return existing != null && existing.category == ench.category;
            });
            enchantments.put(ench.id, 1);
            return 1;
        }
        int next = cur + 1;
        enchantments.put(ench.id, next);
        return next;
    }

    public boolean removeEnchantment(GenshinWeaponEnchantment ench) {
        if (ench == null) return false;
        return enchantments.remove(ench.id) != null;
    }

    public int totalEnchantmentLevels() {
        int sum = 0;
        for (int lv : enchantments.values()) {
            if (lv > 0) sum += lv;
        }
        return sum;
    }

    public String enchantmentsSummary() {
        if (enchantments.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> entry : enchantments.entrySet()) {
            GenshinWeaponEnchantment e = GenshinWeaponEnchantment.fromId(entry.getKey());
            int lv = entry.getValue() == null ? 0 : entry.getValue();
            if (e != null && lv > 0) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append(e.formatNameWithLevel(lv));
            }
        }
        return sb.toString();
    }

    public CompoundTag toNbt() {
        CompoundTag nbt = new CompoundTag();
        nbt.putString("uuid", uuid.toString());
        nbt.putString("id", weaponId);
        nbt.putInt("lv", level);
        nbt.putInt("asc", ascension);
        nbt.putInt("ref", refinement);
        if (!enchantments.isEmpty()) {
            CompoundTag enchTag = new CompoundTag();
            for (Map.Entry<String, Integer> e : enchantments.entrySet()) {
                if (e.getKey() != null && e.getValue() != null && e.getValue() > 0) {
                    enchTag.putInt(e.getKey(), e.getValue());
                }
            }
            nbt.put("enchants", enchTag);
        }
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
        WeaponInstance wi = new WeaponInstance(
                id,
                nbt.getStringOr("id", "dull_blade"),
                Math.max(1, nbt.getIntOr("lv", 1)),
                nbt.getIntOr("asc", 0),
                Math.max(1, nbt.getIntOr("ref", 1))
        );
        CompoundTag enchTag = nbt.getCompoundOrEmpty("enchants");
        for (String key : enchTag.keySet()) {
            GenshinWeaponEnchantment e = GenshinWeaponEnchantment.fromId(key);
            int lv = enchTag.getIntOr(key, 0);
            if (e != null && lv > 0) {
                wi.enchantments.put(e.id, lv);
            }
        }
        return wi;
    }
}
