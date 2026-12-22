package com.genshincraft.model3d;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Registry of all 48 authentic 3D Genshin Impact SkillObj models baked from GI-Assets
 * ({@code models3d/skillobjs/<id>.gcskill} + {@code textures/models3d/skillobjs/<id>.png}).
 * Pure JVM (zero client dependencies) so both server-side VFX broadcasts and JUnit tests can reference it.
 */
public final class SkillObjRegistry {
    public enum MotionStyle {
        GROUNDED_STATIC,
        GROUNDED_SPIN,
        FLOAT_BOB,
        FLOAT_SPIN,
        FORWARD_LUNGE,
        ORBIT_PLAYER,
        SKY_RISE
    }

    public record SkillObjDef(
            int index,
            String id,
            String characterId,
            MotionStyle motion,
            boolean translucentGlow,
            int tintRgb,
            float defaultDurationSec,
            float heightOffset,
            float scaleMul
    ) {}

    private static final List<SkillObjDef> ALL = List.of(
            new SkillObjDef(0,  "albedo_flower",        "albedo",          MotionStyle.GROUNDED_SPIN,   false, 0xFFFFFF, 14.0f, 0.04f, 1.00f),
            new SkillObjDef(1,  "albedo_blossom",       "albedo",          MotionStyle.GROUNDED_SPIN,   false, 0xFFF4D0,  2.2f, 0.05f, 1.15f),
            new SkillObjDef(2,  "alhaitham_mirror",     "alhaitham",       MotionStyle.ORBIT_PLAYER,    false, 0xD8FFE6,  2.8f, 1.55f, 0.95f),
            new SkillObjDef(3,  "aloy_bomb",            "aloy",            MotionStyle.FLOAT_SPIN,      false, 0xFFFFFF,  2.4f, 0.90f, 1.00f),
            new SkillObjDef(4,  "ayato_illusion",       "ayato",           MotionStyle.GROUNDED_STATIC, false, 0xCCF2FF,  6.0f, 0.02f, 1.00f),
            new SkillObjDef(5,  "beidou_serpent",       "beidou",          MotionStyle.SKY_RISE,        false, 0xEAD4FF,  2.8f, 0.45f, 1.25f),
            new SkillObjDef(6,  "candace_shield",       "candace",         MotionStyle.ORBIT_PLAYER,    false, 0xFFFFFF,  2.5f, 1.10f, 1.05f),
            new SkillObjDef(7,  "collei_cat",           "collei",          MotionStyle.GROUNDED_STATIC, false, 0xFFFFFF,  9.0f, 0.04f, 1.00f),
            new SkillObjDef(8,  "cyno_claw",            "cyno",            MotionStyle.ORBIT_PLAYER,    false, 0xEED6FF,  2.6f, 1.15f, 1.05f),
            new SkillObjDef(9,  "diluc_phoenix",        "diluc",           MotionStyle.FORWARD_LUNGE,   false, 0xFF9C55,  2.1f, 1.25f, 1.25f),
            new SkillObjDef(10, "dori_jinni",           "dori",            MotionStyle.FLOAT_BOB,       false, 0xFFFFFF, 12.0f, 1.25f, 1.00f),
            new SkillObjDef(11, "dori_lantern",         "dori",            MotionStyle.FLOAT_BOB,       false, 0xFFFFFF,  2.4f, 1.15f, 1.00f),
            new SkillObjDef(12, "yanfei_seal",          "yanfei",          MotionStyle.FLOAT_BOB,       false, 0xFFFFFF,  2.4f, 1.55f, 1.00f),
            new SkillObjDef(13, "fischl_oz",            "fischl",          MotionStyle.FLOAT_BOB,       false, 0xFFFFFF, 12.0f, 1.65f, 1.05f),
            new SkillObjDef(14, "ganyu_lotus",          "ganyu",           MotionStyle.FLOAT_BOB,       false, 0xE6F9FF,  6.5f, 0.95f, 1.05f),
            new SkillObjDef(15, "gorou_banner",         "gorou",           MotionStyle.GROUNDED_STATIC, false, 0xFFFFFF, 10.0f, 0.02f, 1.05f),
            new SkillObjDef(16, "hutao_ghost",          "hu_tao",          MotionStyle.FORWARD_LUNGE,   false, 0xFFFFFF,  1.8f, 1.15f, 1.15f),
            new SkillObjDef(17, "itto_ushi",            "itto",            MotionStyle.GROUNDED_STATIC, false, 0xFFFFFF,  6.5f, 0.02f, 1.00f),
            new SkillObjDef(18, "klee_jumpy",           "klee",            MotionStyle.GROUNDED_STATIC, false, 0xFFFFFF,  4.0f, 0.02f, 1.00f),
            new SkillObjDef(19, "klee_spark",           "klee",            MotionStyle.FLOAT_SPIN,      false, 0xFFE6C8,  3.2f, 1.75f, 1.05f),
            new SkillObjDef(20, "kokomi_jellyfish",     "kokomi",          MotionStyle.FLOAT_BOB,       true,  0x9CE8FF, 12.0f, 1.15f, 1.10f),
            new SkillObjDef(21, "kokomi_fish",          "kokomi",          MotionStyle.ORBIT_PLAYER,    true,  0x8CE2FF,  3.2f, 1.35f, 1.00f),
            new SkillObjDef(22, "layla_star",           "layla",           MotionStyle.FLOAT_SPIN,      false, 0xE8F6FF, 12.0f, 2.50f, 1.15f),
            new SkillObjDef(23, "lisa_rose",            "lisa",            MotionStyle.FLOAT_SPIN,      false, 0xEAD4FF, 12.0f, 1.75f, 1.05f),
            new SkillObjDef(24, "mika_crossbow",        "mika",            MotionStyle.FLOAT_BOB,       false, 0xFFFFFF,  1.8f, 1.35f, 1.00f),
            new SkillObjDef(25, "kirara_box",           "kirara",          MotionStyle.GROUNDED_STATIC, false, 0xFFFFFF,  2.6f, 0.02f, 1.00f),
            new SkillObjDef(26, "mona_phantom",         "mona",            MotionStyle.FLOAT_SPIN,      false, 0xA8DCFF,  5.5f, 1.05f, 1.00f),
            new SkillObjDef(27, "mona_planetarium",     "mona",            MotionStyle.FLOAT_SPIN,      false, 0xCCE8FF,  3.2f, 1.95f, 1.20f),
            new SkillObjDef(28, "nahida_swing",         "nahida",          MotionStyle.FLOAT_SPIN,      true,  0xB6FF8C,  3.5f, 2.30f, 1.15f),
            new SkillObjDef(29, "ningguang_screen",     "ningguang",       MotionStyle.GROUNDED_STATIC, false, 0xFFF3CC, 14.0f, 0.02f, 1.15f),
            new SkillObjDef(30, "traveler_dendro_lamp", "traveler_dendro", MotionStyle.GROUNDED_STATIC, false, 0xFFFFFF, 12.0f, 0.02f, 1.05f),
            new SkillObjDef(31, "qiqi_talisman",        "qiqi",            MotionStyle.ORBIT_PLAYER,    true,  0xB8F4FF,  3.0f, 1.35f, 1.00f),
            new SkillObjDef(32, "razor_wolf",           "razor",           MotionStyle.SKY_RISE,        false, 0xDFB8FF,  3.2f, 0.25f, 1.20f),
            new SkillObjDef(33, "sara_wings",           "sara",            MotionStyle.ORBIT_PLAYER,    false, 0xFFFFFF,  2.4f, 1.35f, 1.10f),
            new SkillObjDef(34, "sayu_daruma",          "sayu",            MotionStyle.GROUNDED_STATIC, false, 0xFFFFFF, 12.0f, 0.02f, 1.00f),
            new SkillObjDef(35, "shenhe_spirit",        "shenhe",          MotionStyle.SKY_RISE,        false, 0xD4F6FF,  3.2f, 0.15f, 1.10f),
            new SkillObjDef(36, "shinobu_ring",         "kuki_shinobu",    MotionStyle.FLOAT_SPIN,      false, 0xE6C8FF,  3.0f, 0.95f, 1.05f),
            new SkillObjDef(37, "sucrose_hypostasis",   "sucrose",         MotionStyle.FLOAT_SPIN,      false, 0xCCFFF0,  8.0f, 1.35f, 1.15f),
            new SkillObjDef(38, "tartaglia_whale",      "tartaglia",       MotionStyle.FORWARD_LUNGE,   false, 0x9CD8FF,  2.2f, 1.45f, 1.30f),
            new SkillObjDef(39, "tighnari_flower",      "tighnari",        MotionStyle.FLOAT_BOB,       false, 0xFFFFFF,  2.6f, 1.15f, 1.00f),
            new SkillObjDef(40, "thoma_armor",          "thoma",           MotionStyle.ORBIT_PLAYER,    false, 0xFFD0B0,  2.8f, 1.25f, 1.05f),
            new SkillObjDef(41, "wanderer_ring",        "wanderer",        MotionStyle.FLOAT_SPIN,      false, 0xD4FFF2,  3.0f, 1.55f, 1.05f),
            new SkillObjDef(42, "xiangling_guoba",      "xiangling",       MotionStyle.GROUNDED_STATIC, false, 0xFFFFFF,  8.0f, 0.02f, 1.00f),
            new SkillObjDef(43, "yae_totem",            "yae_miko",        MotionStyle.GROUNDED_STATIC, false, 0xFFFFFF, 14.0f, 0.02f, 1.05f),
            new SkillObjDef(44, "yae_fox",              "yae_miko",        MotionStyle.SKY_RISE,        false, 0xFFCCEE,  2.8f, 0.15f, 1.20f),
            new SkillObjDef(45, "yaoyao_yuegui",        "yaoyao",          MotionStyle.GROUNDED_STATIC, false, 0xFFFFFF, 10.0f, 0.02f, 1.00f),
            new SkillObjDef(46, "yelan_dice",           "yelan",           MotionStyle.ORBIT_PLAYER,    false, 0xC8ECFF,  3.5f, 1.95f, 1.00f),
            new SkillObjDef(47, "yunjin_flags",         "yunjin",          MotionStyle.ORBIT_PLAYER,    false, 0xFFFFFF,  2.8f, 1.45f, 1.05f)
    );

    private static final Map<String, SkillObjDef> BY_ID = new HashMap<>();
    private static final Map<String, SkillObjDef> SKILL_BY_CHAR = new HashMap<>();
    private static final Map<String, SkillObjDef> BURST_BY_CHAR = new HashMap<>();
    private static final Map<String, SkillObjDef> DEPLOYABLE_BY_CHAR = new HashMap<>();

    static {
        for (SkillObjDef def : ALL) {
            BY_ID.put(def.id(), def);
        }
        // Skill triggers (Elemental Skill [R])
        mapSkill("albedo", "albedo_flower");
        mapSkill("alhaitham", "alhaitham_mirror");
        mapSkill("aloy", "aloy_bomb");
        mapSkill("ayato", "ayato_illusion");
        mapSkill("candace", "candace_shield");
        mapSkill("collei", "collei_cat");
        mapSkill("dori", "dori_lantern");
        mapSkill("yanfei", "yanfei_seal");
        mapSkill("fischl", "fischl_oz");
        mapSkill("ganyu", "ganyu_lotus");
        mapSkill("gorou", "gorou_banner");
        mapSkill("itto", "itto_ushi");
        mapSkill("klee", "klee_jumpy");
        mapSkill("kokomi", "kokomi_jellyfish");
        mapSkill("mika", "mika_crossbow");
        mapSkill("kirara", "kirara_box");
        mapSkill("mona", "mona_phantom");
        mapSkill("ningguang", "ningguang_screen");
        mapSkill("qiqi", "qiqi_talisman");
        mapSkill("sara", "sara_wings");
        mapSkill("shenhe", "shenhe_spirit");
        mapSkill("kuki_shinobu", "shinobu_ring");
        mapSkill("tighnari", "tighnari_flower");
        mapSkill("wanderer", "wanderer_ring");
        mapSkill("xiangling", "xiangling_guoba");
        mapSkill("yae_miko", "yae_totem");
        mapSkill("yaoyao", "yaoyao_yuegui");
        mapSkill("yunjin", "yunjin_flags");

        // Burst triggers (Elemental Burst [G])
        mapBurst("albedo", "albedo_blossom");
        mapBurst("alhaitham", "alhaitham_mirror");
        mapBurst("aloy", "aloy_bomb");
        mapBurst("beidou", "beidou_serpent");
        mapBurst("candace", "candace_shield");
        mapBurst("collei", "collei_cat");
        mapBurst("cyno", "cyno_claw");
        mapBurst("diluc", "diluc_phoenix");
        mapBurst("dori", "dori_jinni");
        mapBurst("yanfei", "yanfei_seal");
        mapBurst("fischl", "fischl_oz");
        mapBurst("ganyu", "ganyu_lotus");
        mapBurst("gorou", "gorou_banner");
        mapBurst("hu_tao", "hutao_ghost");
        mapBurst("klee", "klee_spark");
        mapBurst("kokomi", "kokomi_fish");
        mapBurst("layla", "layla_star");
        mapBurst("lisa", "lisa_rose");
        mapBurst("mona", "mona_planetarium");
        mapBurst("nahida", "nahida_swing");
        mapBurst("traveler_dendro", "traveler_dendro_lamp");
        mapBurst("qiqi", "qiqi_talisman");
        mapBurst("razor", "razor_wolf");
        mapBurst("sara", "sara_wings");
        mapBurst("sayu", "sayu_daruma");
        mapBurst("shenhe", "shenhe_spirit");
        mapBurst("kuki_shinobu", "shinobu_ring");
        mapBurst("sucrose", "sucrose_hypostasis");
        mapBurst("tartaglia", "tartaglia_whale");
        mapBurst("tighnari", "tighnari_flower");
        mapBurst("thoma", "thoma_armor");
        mapBurst("wanderer", "wanderer_ring");
        mapBurst("yae_miko", "yae_fox");
        mapBurst("yaoyao", "yaoyao_yuegui");
        mapBurst("yelan", "yelan_dice");
        mapBurst("yunjin", "yunjin_flags");

        // Persistent world Deployable / Turret / Summon 3D models
        mapDep("albedo", "albedo_flower");
        mapDep("ayato", "ayato_illusion");
        mapDep("collei", "collei_cat");
        mapDep("dori", "dori_jinni");
        mapDep("fischl", "fischl_oz");
        mapDep("ganyu", "ganyu_lotus");
        mapDep("gorou", "gorou_banner");
        mapDep("itto", "itto_ushi");
        mapDep("klee", "klee_jumpy");
        mapDep("kokomi", "kokomi_jellyfish");
        mapDep("layla", "layla_star");
        mapDep("lisa", "lisa_rose");
        mapDep("mona", "mona_phantom");
        mapDep("ningguang", "ningguang_screen");
        mapDep("traveler_dendro", "traveler_dendro_lamp");
        mapDep("qiqi", "qiqi_talisman");
        mapDep("sayu", "sayu_daruma");
        mapDep("shenhe", "shenhe_spirit");
        mapDep("kuki_shinobu", "shinobu_ring");
        mapDep("sucrose", "sucrose_hypostasis");
        mapDep("xiangling", "xiangling_guoba");
        mapDep("yae_miko", "yae_totem");
        mapDep("yaoyao", "yaoyao_yuegui");
        mapDep("yelan", "yelan_dice");
    }

    private static void mapSkill(String charId, String objId) { SKILL_BY_CHAR.put(charId, BY_ID.get(objId)); }
    private static void mapBurst(String charId, String objId) { BURST_BY_CHAR.put(charId, BY_ID.get(objId)); }
    private static void mapDep(String charId, String objId) { DEPLOYABLE_BY_CHAR.put(charId, BY_ID.get(objId)); }

    private SkillObjRegistry() {}

    public static List<SkillObjDef> all() { return Collections.unmodifiableList(ALL); }

    public static int count() { return ALL.size(); }

    public static SkillObjDef byIndex(int idx) {
        if (idx < 0 || idx >= ALL.size()) return null;
        return ALL.get(idx);
    }

    public static SkillObjDef byId(String id) {
        return id == null ? null : BY_ID.get(id);
    }

    public static SkillObjDef forSkill(String characterId) {
        return characterId == null ? null : SKILL_BY_CHAR.get(characterId);
    }

    public static SkillObjDef forBurst(String characterId) {
        return characterId == null ? null : BURST_BY_CHAR.get(characterId);
    }

    public static SkillObjDef forDeployable(String ownerCharId, String deployableKind) {
        if (ownerCharId == null) return null;
        if ("xiangling".equals(ownerCharId) && deployableKind != null && deployableKind.startsWith("ring_")) {
            return null; // Pyronado ring uses elemental fire visuals; Guoba is the Skill turret!
        }
        return DEPLOYABLE_BY_CHAR.get(ownerCharId);
    }
}
