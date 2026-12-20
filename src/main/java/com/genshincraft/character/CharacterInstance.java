package com.genshincraft.character;

import com.genshincraft.economy.MinecraftProgressionMaterials;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

import java.util.UUID;

/**
 * Per-player persistent state for an unlocked character.
 * Leveling uses Nether Quartz (1 Quartz = 1 Hero's Wit = 20,000 EXP)!
 */
public class CharacterInstance {
    public final String characterId;
    public int level;
    public int xp;
    public int ascension;
    public int constellation;
    public int normalTalent;
    public int skillTalent;
    public int burstTalent;

    public float currentHp;
    public float currentEnergy;
    public int skillCooldownTicks;
    public int burstCooldownTicks;
    public int infusionTicks;
    public int skillRecastStep;
    public int skillRecastWindowTicks;
    public int skillCharges;
    public boolean ko;
    public boolean useAlternateSkin;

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
        this.skillRecastStep = 0;
        this.skillRecastWindowTicks = 0;
        this.skillCharges = SkillKitRules.maxSkillCharges(characterId, 0);
        this.ko = false;
        this.useAlternateSkin = false;
    }

    public CharacterDef def() { return CharacterRegistry.get(characterId); }
    public boolean hasA1Passive() { return ascension >= 1; }
    public boolean hasA4Passive() { return ascension >= 4; }
    public int effectiveSkillTalent() { return skillTalent + (constellation >= 3 ? 3 : 0); }
    public int effectiveBurstTalent() { return burstTalent + (constellation >= 5 ? 3 : 0); }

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

    /** True when character is eligible for Masterless Stella Fortuna (Nether Star) Level Break: Lv.90->95 or Lv.95->100! */
    public boolean canLevelBreak() {
        return ascension >= 6 && (level == 90 || level == 95);
    }

    /** Authentic Genshin Masterless Stella Fortuna cost: 1 Nether Star for Lv.90->95, 2 Nether Stars for Lv.95->100. */
    public int netherStarsForLevelBreak() {
        if (ascension < 6) return 0;
        if (level == 90) return 1;
        if (level == 95) return 2;
        return 0;
    }

    /** True once this character reaches Lv.100 and owns an authentic Alternate Outfit! */
    public boolean hasUnlockedAlternateSkin() {
        return level >= 100 && AlternateSkinRegistry.hasAlternateSkin(characterId);
    }

    /** Advances Lv.90->95 or Lv.95->100 via Masterless Stella Fortuna (Nether Star). */
    public boolean applyLevelBreak() {
        if (!canLevelBreak()) return false;
        level = (level == 90) ? 95 : 100;
        xp = 0;
        return true;
    }

    public int expRequiredForNextLevel() {
        if (level >= maxLevelForAscension()) return 0;
        return MinecraftProgressionMaterials.charExpForNextLevel(level);
    }

    /** Exact remaining Character EXP needed to reach the current Ascension level cap. */
    public int expRequiredToReachAscensionCap() {
        int cap = maxLevelForAscension();
        if (level >= cap) return 0;
        int total = Math.max(0, MinecraftProgressionMaterials.charExpForNextLevel(level) - xp);
        for (int lv = level + 1; lv < cap; lv++) {
            total += MinecraftProgressionMaterials.charExpForNextLevel(lv);
        }
        return total;
    }

    /**
     * Adds Character EXP (e.g., 20,000 per Nether Quartz = 1 Hero's Wit!) and advances levels up to the current Ascension cap.
     * @return number of levels gained.
     */
    public int addCharacterExp(int expGain) {
        int cap = maxLevelForAscension();
        if (expGain <= 0 || level >= cap) return 0;
        int startLv = level;
        xp += expGain;
        while (level < cap) {
            int req = MinecraftProgressionMaterials.charExpForNextLevel(level);
            if (req <= 0 || xp < req) break;
            xp -= req;
            level++;
        }
        if (level >= cap) {
            xp = 0;
        }
        return level - startLv;
    }

    public void tickCooldowns() {
        int maxCharges = SkillKitRules.maxSkillCharges(characterId, constellation);
        if (skillCharges <= 0 && skillCooldownTicks <= 0) {
            skillCharges = maxCharges;
        }
        if (skillCooldownTicks > 0) {
            skillCooldownTicks--;
            if (skillCooldownTicks == 0) {
                if (skillCharges < maxCharges) {
                    skillCharges++;
                    if (skillCharges < maxCharges) {
                        skillCooldownTicks = Math.max(20, def().skillCooldownTicks());
                    }
                }
            }
        }
        if (burstCooldownTicks > 0) burstCooldownTicks--;
        if (infusionTicks > 0) infusionTicks--;
        if (skillRecastWindowTicks > 0) {
            skillRecastWindowTicks--;
            if (skillRecastWindowTicks == 0 && skillRecastStep > 0) {
                // Multi-step window expired: start normal Skill cooldown if not already running
                skillRecastStep = 0;
                if (skillCooldownTicks <= 0) {
                    skillCooldownTicks = Math.max(20, def().skillCooldownTicks());
                }
            }
        }
    }

    public void addEnergy(float amount, double erFraction) {
        if (ko) return;
        CharacterDef def = def();
        float gained = (float) (amount * Math.max(1.0, erFraction));
        this.currentEnergy = Math.min(def.burstEnergyCost(), this.currentEnergy + gained);
    }

    public CompoundTag toNbt() {
        CompoundTag nbt = new CompoundTag();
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
        nbt.putInt("recStep", skillRecastStep);
        nbt.putInt("recWin", skillRecastWindowTicks);
        nbt.putInt("sChg", skillCharges);
        nbt.putBoolean("ko", ko);
        nbt.putBoolean("altSkin", useAlternateSkin);
        if (equippedWeaponUuid != null) {
            nbt.putString("weapon", equippedWeaponUuid.toString());
        }
        ListTag artList = new ListTag();
        for (int i = 0; i < 5; i++) {
            artList.add(StringTag.valueOf(equippedArtifactUuids[i] == null ? "" : equippedArtifactUuids[i].toString()));
        }
        nbt.put("arts", artList);
        return nbt;
    }

    public static CharacterInstance fromNbt(CompoundTag nbt) {
        String id = nbt.getStringOr("id", "traveler_anemo");
        CharacterInstance inst = new CharacterInstance(id);
        inst.level = Math.max(1, Math.min(100, nbt.getIntOr("lv", 1)));
        inst.xp = Math.max(0, nbt.getIntOr("xp", 0));
        inst.ascension = Math.max(0, Math.min(6, nbt.getIntOr("asc", 0)));
        inst.constellation = Math.max(0, Math.min(6, nbt.getIntOr("c", 0)));
        inst.normalTalent = Math.max(1, Math.min(10, nbt.getIntOr("tN", 1)));
        inst.skillTalent = Math.max(1, Math.min(10, nbt.getIntOr("tS", 1)));
        inst.burstTalent = Math.max(1, Math.min(10, nbt.getIntOr("tB", 1)));
        inst.currentHp = nbt.getFloatOr("hp", inst.currentHp);
        inst.currentEnergy = nbt.getFloatOr("en", 0f);
        inst.skillCooldownTicks = nbt.getIntOr("sCd", 0);
        inst.burstCooldownTicks = nbt.getIntOr("bCd", 0);
        inst.infusionTicks = nbt.getIntOr("inf", 0);
        inst.skillRecastStep = Math.max(0, nbt.getIntOr("recStep", 0));
        inst.skillRecastWindowTicks = Math.max(0, nbt.getIntOr("recWin", 0));
        int maxChg = SkillKitRules.maxSkillCharges(id, inst.constellation);
        inst.skillCharges = Math.max(0, Math.min(maxChg, nbt.getIntOr("sChg", maxChg)));
        inst.ko = nbt.getBooleanOr("ko", false);
        inst.useAlternateSkin = nbt.getBooleanOr("altSkin", false);
        String wStr = nbt.getStringOr("weapon", "");
        if (!wStr.isEmpty()) {
            try { inst.equippedWeaponUuid = UUID.fromString(wStr); } catch (IllegalArgumentException ignored) {}
        }
        ListTag list = nbt.getListOrEmpty("arts");
        for (int i = 0; i < Math.min(5, list.size()); i++) {
            String s = list.getStringOr(i, "");
            if (!s.isEmpty()) {
                try { inst.equippedArtifactUuids[i] = UUID.fromString(s); } catch (IllegalArgumentException ignored) {}
            }
        }
        return inst;
    }
}
