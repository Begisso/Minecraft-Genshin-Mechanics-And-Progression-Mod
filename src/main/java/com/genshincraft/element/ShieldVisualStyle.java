package com.genshincraft.element;

/**
 * Pure JVM classification of every Genshin Impact shield's signature 3D visual model:
 * - Crystallize Elemental Shield ("" owner -> smooth Fresnel bubble colored by Shield Element!)
 * - Every character shield in the roster (Zhongli, Ineffa, Citlali, Layla, Diona, Noelle,
 *   Nicole, Beidou, Yanfei, Thoma, Xinyan, Kirara, Baizhu, Lan Yan, Dahlia, Sigewinne,
 *   Columbina, Valeriy, Danica, Candace, Yun Jin, Kaeya, Hydro Traveler).
 */
public enum ShieldVisualStyle {
    CRYSTALLIZE_SPHERE,
    ZHONGLI_JADE,
    INEFFA_OPTICAL,
    CITLALI_OPAL,
    LAYLA_SLUMBER,
    DIONA_CAT,
    NOELLE_BREASTPLATE,
    NICOLE_WINGS,
    BEIDOU_SERPENT,
    YANFEI_DIAMOND,
    THOMA_BLAZING,
    XINYAN_ROCK,
    KIRARA_NEKOMATA,
    BAIZHU_SEAMLESS,
    LANYAN_SWALLOW,
    DAHLIA_FAVONIUS,
    SIGEWINNE_BUBBLE,
    COLUMBINA_LUNAR,
    VALERIY_RELAY,
    DANICA_TEMPEST,
    REGAL_ELEMENTAL;

    public static ShieldVisualStyle forShield(String ownerCharId, Element shieldElement) {
        if (ownerCharId == null || ownerCharId.isEmpty()) {
            return CRYSTALLIZE_SPHERE;
        }
        return switch (ownerCharId) {
            case "zhongli" -> ZHONGLI_JADE;
            case "ineffa" -> INEFFA_OPTICAL;
            case "citlali" -> CITLALI_OPAL;
            case "layla" -> LAYLA_SLUMBER;
            case "diona" -> DIONA_CAT;
            case "noelle" -> NOELLE_BREASTPLATE;
            case "nicole" -> NICOLE_WINGS;
            case "beidou" -> BEIDOU_SERPENT;
            case "yanfei" -> YANFEI_DIAMOND;
            case "thoma" -> THOMA_BLAZING;
            case "xinyan" -> XINYAN_ROCK;
            case "kirara" -> KIRARA_NEKOMATA;
            case "baizhu" -> BAIZHU_SEAMLESS;
            case "lanyan", "lan_yan" -> LANYAN_SWALLOW;
            case "dahlia" -> DAHLIA_FAVONIUS;
            case "sigewinne" -> SIGEWINNE_BUBBLE;
            case "columbina" -> COLUMBINA_LUNAR;
            case "valeriy" -> VALERIY_RELAY;
            case "danica" -> DANICA_TEMPEST;
            case "candace", "yunjin", "kaeya", "traveler_hydro" -> REGAL_ELEMENTAL;
            default -> CRYSTALLIZE_SPHERE;
        };
    }

    public static int primaryRgbFor(String ownerCharId, Element shieldElement) {
        Element el = shieldElement == null ? Element.GEO : shieldElement;
        return switch (forShield(ownerCharId, el)) {
            case ZHONGLI_JADE, NOELLE_BREASTPLATE -> 0xFFCC44;
            case INEFFA_OPTICAL -> 0xC878FF;
            case CITLALI_OPAL -> 0x62D8FF;
            case LAYLA_SLUMBER -> 0x4E8BFF;
            case DIONA_CAT -> 0xBCEEFF;
            case NICOLE_WINGS -> 0xFF7A48;
            case BEIDOU_SERPENT -> 0x9C55FF;
            case YANFEI_DIAMOND -> 0xFF5A36;
            case THOMA_BLAZING -> 0xFF4828;
            case XINYAN_ROCK -> 0xFF6B24;
            case KIRARA_NEKOMATA -> 0x5EE868;
            case BAIZHU_SEAMLESS -> 0x66F0A8;
            case LANYAN_SWALLOW -> 0x5CEAC8;
            case DAHLIA_FAVONIUS -> 0x55C8FF;
            case SIGEWINNE_BUBBLE -> 0x7CEBFF;
            case COLUMBINA_LUNAR -> 0x9EE8FF;
            case VALERIY_RELAY -> 0x8AA6FF;
            case DANICA_TEMPEST -> 0xC46CFF;
            case CRYSTALLIZE_SPHERE, REGAL_ELEMENTAL -> switch (el) {
                case PYRO -> 0xFF6830;
                case HYDRO -> 0x3BA8FF;
                case CRYO -> 0x78E6FF;
                case ELECTRO -> 0xB86BFF;
                case ANEMO -> 0x5CECC2;
                case DENDRO -> 0x6CE858;
                case PHOTO -> 0xFFF2A6;
                case ABYSS -> 0x8C52FF;
                default -> 0xFFCA48;
            };
        };
    }
}
