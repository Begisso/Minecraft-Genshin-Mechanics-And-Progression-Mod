package com.genshincraft.character;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;

import java.util.UUID;

/**
 * Per-player persistent state for an unlocked character.
 */
public class CharacterInstance {
    public final String characterId;
    public int level;
    public int xp;
    public int ascension;          // 0..6 (A1 unlocks at asc >= 1, A4 unlocks at asc >= 4)
    public int constellation;      // 0..6
    public int normalTalent;       // 1..10
    public int skillTalent;        // 1..10
    public int burstTalent;        // 1..10

    // Live combat state (per character, persists across party switches!)
    public float currentHp;
    public float currentEnergy;
    public int skillCooldownTicks;
    public int burstCooldownTicks;
    public int infusionTicks;      // e.g., Diluc Dawn / Mavuika / Noelle / Raiden infusion
    public boolean ko;

    // Equipment references into PlayerGenshinData inventories
    public UUID equippedWeaponUuid;
    public final UUID[] equippedArtifactUuids = new UUID[5];

    public CharacterInstance(String characterId) {
        this.characterId = characterId;
        this.level = 1;
        this.xp = 0;
        this.ascension = 0;
        this.constellation = 0;
        this.normalTalent = 1;
        this.skillTalent = 1;
        this.burstTalent = 1;
        CharacterDef def = CharacterRegistry.get(characterId);
        this.currentHp = (float) def.baseHpAt(1, 0);
        this.currentEnergy = 0f;
        this.skillCooldownTicks = 0;
        this.burstCooldownTicks = 0;
        this.infusionTicks = 0;
        this.ko = false;
    }

    public CharacterDef def() {
        return CharacterRegistry.get(characterId);
    }

    public boolean hasA1Passive() {
        return ascension >= 1;
    }

    public boolean hasA4Passive() {
        return ascension >= 4;
    }

    /** Effective talent levels factoring in C3/C5 (+3 talent levels). */
    public int effectiveSkillTalent() {
        return skillTalent + (constellation >= 3 ? 3 : 0);
    }

    public int effectiveBurstTalent() {
        return burstTalent + (constellation >= 5 ? 3 : 0);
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

    public void tickCooldowns() {
        if (skillCooldownTicks > 0) skillCooldownTicks--;
        if (burstCooldownTicks > 0) burstCooldownTicks--;
        if (infusionTicks > 0) infusionTicks--;
    }

    public void addEnergy(float amount, double erFraction) {
        if (ko) return;
        CharacterDef def = def();
        float gained = (float) (amount * Math.max(1.0, erFraction));
        this.currentEnergy = Math.min(def.burstEnergyCost(), this.currentEnergy + gained);
    }

    public NbtCompound toNbt() {
        NbtCompound nbt = new NbtCompound();
        nbt.putString("id", characterId);
        nbt.putInt("lv", level);
        nbt.putInt("xp", xp);
        nbt.putInt("asc", ascension);
        nbt.putInt("c", constellation);
        nbt.putInt("tN", normalTalent);
        nbt.putInt("tS", skillTalent);
        nbt.putInt("tB", burstTalent);
        nbt.putFloat("hp", currentHp);
        nbt.putFloat("en", currentEnergy);
        nbt.putInt("sCd", skillCooldownTicks);
        nbt.putInt("bCd", burstCooldownTicks);
        nbt.putInt("inf", infusionTicks);
        nbt.putBoolean("ko", ko);
        if (equippedWeaponUuid != null) {
            nbt.putUuid("weapon", equippedWeaponUuid);
        }
        NbtList artList = new NbtList();
        for (int i = 0; i < 5; i++) {
            artList.add(NbtString.of(equippedArtifactUuids[i] == null ? "" : equippedArtifactUuids[i].toString()));
        }
        nbt.put("arts", artList);
        return nbt;
    }

    public static CharacterInstance fromNbt(NbtCompound nbt) {
        String id = nbt.getString("id");
        CharacterInstance inst = new CharacterInstance(id);
        inst.level = Math.max(1, Math.min(90, nbt.getInt("lv")));
        inst.xp = nbt.getInt("xp");
        inst.ascension = Math.max(0, Math.min(6, nbt.getInt("asc")));
        inst.constellation = Math.max(0, Math.min(6, nbt.getInt("c")));
        inst.normalTalent = Math.max(1, Math.min(10, nbt.getInt("tN")));
        inst.skillTalent = Math.max(1, Math.min(10, nbt.getInt("tS")));
        inst.burstTalent = Math.max(1, Math.min(10, nbt.getInt("tB")));
        inst.currentHp = nbt.getFloat("hp");
        inst.currentEnergy = nbt.getFloat("en");
        inst.skillCooldownTicks = nbt.getInt("sCd");
        inst.burstCooldownTicks = nbt.getInt("bCd");
        inst.infusionTicks = nbt.getInt("inf");
        inst.ko = nbt.getBoolean("ko");
        if (nbt.containsUuid("weapon")) {
            inst.equippedWeaponUuid = nbt.getUuid("weapon");
        }
        if (nbt.contains("arts", NbtElement.LIST_TYPE)) {
            NbtList list = nbt.getList("arts", NbtElement.STRING_TYPE);
            for (int i = 0; i < Math.min(5, list.size()); i++) {
                String s = list.getString(i);
                if (!s.isEmpty()) {
                    try {
                        inst.equippedArtifactUuids[i] = UUID.fromString(s);
                    } catch (IllegalArgumentException ignored) {}
                }
            }
        }
        return inst;
    }
}
