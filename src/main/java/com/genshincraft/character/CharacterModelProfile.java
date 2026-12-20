package com.genshincraft.character;

/**
 * Pure 3D character model profile (Body proportions matching GI-Assets Avatar_Loli/Girl/Lady/Boy/Male +
 * articulated 3D Head & Back accessories + colors) for rendering detailed 3D Genshin silhouettes on the Minecraft player!
 */
public final class CharacterModelProfile {
    public enum BodyScale {
        PETITE(0.84f, 0.80f), // Avatar_Loli (Nahida, Klee, Qiqi, Diona, Sayu, Yaoyao, Dori, Sigewinne, Kachina, Iansan)
        MEDIUM(0.96f, 0.95f), // Avatar_Girl / Avatar_Boy (Furina, Kazuha, Hu Tao, Ganyu, Ayaka, Venti, Xiao, etc.)
        TALL(1.01f, 1.05f);   // Avatar_Lady / Avatar_Male (Raiden, Mavuika, Arlecchino, Zhongli, Neuvillette, Diluc, Lauma, etc.)

        public final float widthScale;
        public final float heightScale;

        BodyScale(float w, float h) {
            this.widthScale = w;
            this.heightScale = h;
        }
    }

    public enum HeadAccessory {
        NONE,
        TOP_HAT,         // Furina, Lyney
        WITCH_HAT,       // Mona, Lisa, Klee Alt
        KASA_HAT,        // Wanderer
        WIDE_HAT,        // Hu Tao, Navia, Clorinde, Chasca, Barbara Alt
        BERET,           // Venti, Klee, Charlotte, Mika, Chevreuse, Escoffier
        JIANGSHI_HAT,    // Qiqi
        ANUBIS_HOOD,     // Cyno
        CROWN_HORNS,     // Nilou
        ANTLERS,         // Lauma (luminous Spirit Envoy stag antlers!)
        QILIN_HORNS,     // Ganyu
        ONI_HORNS,       // Itto
        BULL_HORNS,      // Varesa
        FOX_EARS,        // Yae Miko, Tighnari, Gorou, Sucrose
        CAT_EARS,        // Kirara, Lynette, Diona, Xilonen, Kachina, Dehya, Keqing
        BAT_EARS,        // Ororon
        HAIR_ORNAMENT    // Raiden hairpin, Nahida leaf, Ayaka crest, Xiao/Zhongli/Mavuika/Shenhe/Citlali/etc.
    }

    public enum BackAccessory {
        NONE,
        CAPE_LONG,       // Neuvillette, Diluc, Arlecchino, Zhongli, Childe, Kaeya, Alhaitham, Wriothesley, Venti, Clorinde, Navia, Jean, Skirk
        SCARF_FLOW,      // Kazuha, Xiao, Wanderer, Chasca, Gaming, Amber, Bennett, Lyney, Kinich, Furina ribbon tails
        LONG_HAIR,       // Raiden braid, Mavuika fiery cascade, Shenhe, Ganyu, Nilou, Citlali, Lauma, Kokomi, Xianyun, Ayaka, Barbara, Hu Tao, Nahida, Mona, Keqing, Fischl
        TAIL_SINGLE,     // Tighnari, Gorou, Lynette, Diona, Xilonen, Kachina
        TAIL_TWIN        // Kirara twin Nekomata tails!
    }

    public record Spec(
            BodyScale bodyScale,
            HeadAccessory headAcc,
            int headPrimaryRgb,
            int headAccentRgb,
            BackAccessory backAcc,
            int backPrimaryRgb,
            int backAccentRgb
    ) {}

    private CharacterModelProfile() {}

    public static BodyScale bodyScaleFor(String charId) {
        if (charId == null) return BodyScale.MEDIUM;
        return switch (charId) {
            case "nahida", "klee", "qiqi", "diona", "sayu", "yaoyao", "dori", "sigewinne",
                 "kachina", "iansan", "aino" -> BodyScale.PETITE;
            case "raiden", "mavuika", "arlecchino", "zhongli", "neuvillette", "diluc", "wriothesley",
                 "alhaitham", "tartaglia", "kaeya", "ayato", "baizhu", "itto", "kaveh", "ororon", "ifa",
                 "flins", "varka", "yelan", "shenhe", "xianyun", "yae_miko", "jean", "lisa", "eula",
                 "beidou", "ningguang", "rosaria", "dehya", "candace", "kujou_sara", "navia", "clorinde",
                 "emilie", "xilonen", "chasca", "lauma", "nefer", "skirk", "chiori" -> BodyScale.TALL;
            default -> BodyScale.MEDIUM;
        };
    }

    public static Spec get(String charId, boolean altSkin) {
        BodyScale scale = bodyScaleFor(charId);
        if (charId == null) {
            return new Spec(scale, HeadAccessory.NONE, 0xFFFFFF, 0xFFD740, BackAccessory.NONE, 0xFFFFFF, 0xFFD740);
        }

        // Lv.100 Alternate Outfit 3D accessory variations!
        if (altSkin) {
            switch (charId) {
                case "furina" -> {
                    return new Spec(scale, HeadAccessory.TOP_HAT, 0xFFF2F6FC, 0xFF3C84E8,
                            BackAccessory.SCARF_FLOW, 0xFFEAF2FC, 0xFF42A8FF);
                }
                case "barbara" -> {
                    return new Spec(scale, HeadAccessory.WIDE_HAT, 0xFFF2DE9A, 0xFF429CE8,
                            BackAccessory.LONG_HAIR, 0xFFEADAB0, 0xFF429CE8);
                }
                case "klee" -> {
                    return new Spec(scale, HeadAccessory.WITCH_HAT, 0xFFC82834, 0xFFF2C84C,
                            BackAccessory.SCARF_FLOW, 0xFFD8343C, 0xFFF4E4B0);
                }
                case "diluc" -> {
                    return new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFFD82828, 0xFFE8C04C,
                            BackAccessory.CAPE_LONG, 0xFFB82028, 0xFF1A1822);
                }
                case "nilou" -> {
                    return new Spec(scale, HeadAccessory.CROWN_HORNS, 0xFF78E0F8, 0xFFF2D478,
                            BackAccessory.LONG_HAIR, 0xFFD83C34, 0xFF88E8FF);
                }
                case "ayaka" -> {
                    return new Spec(scale, HeadAccessory.BERET, 0xFF5678B8, 0xFFF2B8C8,
                            BackAccessory.LONG_HAIR, 0xFFD8E4F2, 0xFFF2B8C8);
                }
                case "kirara" -> {
                    return new Spec(scale, HeadAccessory.WIDE_HAT, 0xFF3A2838, 0xFFE8C050,
                            BackAccessory.TAIL_TWIN, 0xFFE8C878, 0xFF5CE0B3);
                }
                default -> {}
            }
        }

        return switch (charId) {
            case "furina" -> new Spec(scale, HeadAccessory.TOP_HAT, 0xFF1A2C64, 0xFF42A0FF, BackAccessory.SCARF_FLOW, 0xFF224298, 0xFF66CCFF);
            case "lyney" -> new Spec(scale, HeadAccessory.TOP_HAT, 0xFF201C26, 0xFFC82834, BackAccessory.CAPE_LONG, 0xFF221E28, 0xFFC82834);
            case "mona" -> new Spec(scale, HeadAccessory.WITCH_HAT, 0xFF202A5C, 0xFFE8C250, BackAccessory.LONG_HAIR, 0xFF282040, 0xFF42A8FF);
            case "lisa" -> new Spec(scale, HeadAccessory.WITCH_HAT, 0xFF5E3B8C, 0xFFE8C450, BackAccessory.LONG_HAIR, 0xFF9E7B54, 0xFFC074FF);
            case "wanderer" -> new Spec(scale, HeadAccessory.KASA_HAT, 0xFF284888, 0xFF5CE0D8, BackAccessory.SCARF_FLOW, 0xFF325AA4, 0xFF68E8D8);
            case "hu_tao" -> new Spec(scale, HeadAccessory.WIDE_HAT, 0xFF282024, 0xFFD83834, BackAccessory.LONG_HAIR, 0xFF4C342B, 0xFFD83834);
            case "navia" -> new Spec(scale, HeadAccessory.WIDE_HAT, 0xFF262028, 0xFFF2C84C, BackAccessory.LONG_HAIR, 0xFFF4DC78, 0xFFE8B840);
            case "clorinde" -> new Spec(scale, HeadAccessory.WIDE_HAT, 0xFF262244, 0xFFA86CF0, BackAccessory.CAPE_LONG, 0xFF221E3C, 0xFF8C58D8);
            case "chasca" -> new Spec(scale, HeadAccessory.WIDE_HAT, 0xFF2C2034, 0xFFB83850, BackAccessory.SCARF_FLOW, 0xFFA83448, 0xFF58D8C0);
            case "venti" -> new Spec(scale, HeadAccessory.BERET, 0xFF267862, 0xFFF4FAF6, BackAccessory.CAPE_LONG, 0xFF2A7A68, 0xFF64E2B7);
            case "klee" -> new Spec(scale, HeadAccessory.BERET, 0xFFD42C2C, 0xFFF2D470, BackAccessory.SCARF_FLOW, 0xFFC82828, 0xFFF4ECE0);
            case "charlotte" -> new Spec(scale, HeadAccessory.BERET, 0xFFC82C38, 0xFFE8C24C, BackAccessory.SCARF_FLOW, 0xFFC82C38, 0xFFF6F2F0);
            case "chevreuse" -> new Spec(scale, HeadAccessory.BERET, 0xFF26222E, 0xFFE8C04C, BackAccessory.LONG_HAIR, 0xFFA858D8, 0xFFC82834);
            case "escoffier" -> new Spec(scale, HeadAccessory.BERET, 0xFFF4F8FC, 0xFF78D0F8, BackAccessory.LONG_HAIR, 0xFFF2BA6C, 0xFFC83440);
            case "mika" -> new Spec(scale, HeadAccessory.BERET, 0xFF2A4878, 0xFFE8C250, BackAccessory.SCARF_FLOW, 0xFF386098, 0xFFF4F6FA);
            case "qiqi" -> new Spec(scale, HeadAccessory.JIANGSHI_HAT, 0xFF2C2648, 0xFFF2DC78, BackAccessory.LONG_HAIR, 0xFF887CA8, 0xFF78D8F8);
            case "cyno" -> new Spec(scale, HeadAccessory.ANUBIS_HOOD, 0xFF262234, 0xFFE8BE4C, BackAccessory.LONG_HAIR, 0xFFE8E6F0, 0xFFC074FF);
            case "nilou" -> new Spec(scale, HeadAccessory.CROWN_HORNS, 0xFF262228, 0xFFE8C450, BackAccessory.LONG_HAIR, 0xFFD83C34, 0xFF42B8F8);
            case "lauma" -> new Spec(scale, HeadAccessory.ANTLERS, 0xFF52FFCC, 0xFFE8F4C8, BackAccessory.LONG_HAIR, 0xFFDFF4EC, 0xFF52FFCC);
            case "ganyu" -> new Spec(scale, HeadAccessory.QILIN_HORNS, 0xFF381C24, 0xFFC83840, BackAccessory.LONG_HAIR, 0xFF8CB4E8, 0xFF68B8F0);
            case "itto" -> new Spec(scale, HeadAccessory.ONI_HORNS, 0xFFC8282C, 0xFFE85848, BackAccessory.LONG_HAIR, 0xFFEAE8EC, 0xFFF3BA44);
            case "varesa" -> new Spec(scale, HeadAccessory.BULL_HORNS, 0xFFF2E6D8, 0xFFF288A8, BackAccessory.LONG_HAIR, 0xFFF298B8, 0xFF88D888);
            case "yae_miko" -> new Spec(scale, HeadAccessory.FOX_EARS, 0xFFF2A4BC, 0xFFE8C250, BackAccessory.LONG_HAIR, 0xFFF2A4BC, 0xFFC82834);
            case "tighnari" -> new Spec(scale, HeadAccessory.FOX_EARS, 0xFF1F2B28, 0xFF64D858, BackAccessory.TAIL_SINGLE, 0xFF22302A, 0xFF78E060);
            case "gorou" -> new Spec(scale, HeadAccessory.FOX_EARS, 0xFFD8984C, 0xFFF4EFE4, BackAccessory.TAIL_SINGLE, 0xFFD8984C, 0xFFF4EFE4);
            case "sucrose" -> new Spec(scale, HeadAccessory.FOX_EARS, 0xFF9EE4C8, 0xFF64C8A8, BackAccessory.NONE, 0xFF9EE4C8, 0xFF64E2B7);
            case "kirara" -> new Spec(scale, HeadAccessory.CAT_EARS, 0xFFE8C878, 0xFF5CE0B3, BackAccessory.TAIL_TWIN, 0xFFE8C878, 0xFF88E878);
            case "lynette" -> new Spec(scale, HeadAccessory.CAT_EARS, 0xFFD8D4D0, 0xFF242434, BackAccessory.TAIL_SINGLE, 0xFFD8D4D0, 0xFF58D8B8);
            case "diona" -> new Spec(scale, HeadAccessory.CAT_EARS, 0xFFF2A4B4, 0xFFF4F6FA, BackAccessory.TAIL_SINGLE, 0xFFF2A4B4, 0xFF88D8F8);
            case "xilonen" -> new Spec(scale, HeadAccessory.CAT_EARS, 0xFFF0D47C, 0xFF2C2624, BackAccessory.TAIL_SINGLE, 0xFFF0D47C, 0xFFF2BC46);
            case "kachina" -> new Spec(scale, HeadAccessory.CAT_EARS, 0xFF9C6A44, 0xFFF0C858, BackAccessory.TAIL_SINGLE, 0xFF9C6A44, 0xFFF2B83C);
            case "dehya" -> new Spec(scale, HeadAccessory.CAT_EARS, 0xFF282020, 0xFFE8B448, BackAccessory.LONG_HAIR, 0xFF282020, 0xFFEF6C3B);
            case "keqing" -> new Spec(scale, HeadAccessory.CAT_EARS, 0xFFC0A4E8, 0xFFE8C450, BackAccessory.LONG_HAIR, 0xFFC0A4E8, 0xFFA468F0);
            case "ororon" -> new Spec(scale, HeadAccessory.BAT_EARS, 0xFF26263A, 0xFF68D0F0, BackAccessory.CAPE_LONG, 0xFF222234, 0xFF6858B8);
            case "kazuha" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFFD8342C, 0xFFEAE4D8, BackAccessory.SCARF_FLOW, 0xFFC82C28, 0xFFEAE4D8);
            case "raiden" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFFD4A0F8, 0xFFE8C250, BackAccessory.LONG_HAIR, 0xFF4C327A, 0xFFC074FF);
            case "nahida" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFF78E858, 0xFFE8F6E0, BackAccessory.LONG_HAIR, 0xFFF2F6EE, 0xFF78E858);
            case "mavuika" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFFFFB830, 0xFFE83A1E, BackAccessory.LONG_HAIR, 0xFFE83A1E, 0xFFFFC840);
            case "neuvillette" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFF428CE8, 0xFFE8C450, BackAccessory.CAPE_LONG, 0xFF1D347A, 0xFFE8C450);
            case "zhongli" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFFF3BA44, 0xFF4A3428, BackAccessory.CAPE_LONG, 0xFF2C221E, 0xFFF3BA44);
            case "arlecchino" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFFD8282C, 0xFFF2F2F4, BackAccessory.CAPE_LONG, 0xFF1C1A20, 0xFFD8282C);
            case "diluc" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFFC82828, 0xFFE8C04C, BackAccessory.CAPE_LONG, 0xFF221E24, 0xFFC82828);
            case "wriothesley" -> new Spec(scale, HeadAccessory.NONE, 0xFF22242C, 0xFF88A4B8, BackAccessory.CAPE_LONG, 0xFF241E24, 0xFF8C242C);
            case "alhaitham" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFF48D0A8, 0xFFE8C04C, BackAccessory.CAPE_LONG, 0xFF203834, 0xFF58D8A8);
            case "tartaglia" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFFC8282C, 0xFFE8C04C, BackAccessory.SCARF_FLOW, 0xFFC8282C, 0xFF3868C8);
            case "kaeya" -> new Spec(scale, HeadAccessory.NONE, 0xFF2C4888, 0xFF9BE8FF, BackAccessory.CAPE_LONG, 0xFF223C78, 0xFFE8ECF4);
            case "jean" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFFF0D478, 0xFF3C68B8, BackAccessory.CAPE_LONG, 0xFF2A4C88, 0xFFE8C250);
            case "skirk" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFF78D8FF, 0xFFE8E4F8, BackAccessory.LONG_HAIR, 0xFFE8E4F8, 0xFF78D8FF);
            case "citlali" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFF78E0FF, 0xFFF2A8C8, BackAccessory.LONG_HAIR, 0xFFF2A8C8, 0xFF78B8F0);
            case "barbara" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFFF4F6FA, 0xFF42A8FF, BackAccessory.LONG_HAIR, 0xFFE8D8A4, 0xFF42A8FF);
            case "ayaka" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFFF0A4B8, 0xFF78B8E8, BackAccessory.LONG_HAIR, 0xFFD8E4F2, 0xFF689CE0);
            case "shenhe" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFFD83434, 0xFF88D8FF, BackAccessory.LONG_HAIR, 0xFFEAF0F6, 0xFF78C8F0);
            case "xianyun" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFF58D8B0, 0xFFE8C450, BackAccessory.LONG_HAIR, 0xFF1E2828, 0xFF58D8B0);
            case "kokomi" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFF58B0F0, 0xFFF6C8C4, BackAccessory.LONG_HAIR, 0xFFF6C8C4, 0xFF68B8F8);
            case "xiao" -> new Spec(scale, HeadAccessory.NONE, 0xFF244C46, 0xFF64E2B7, BackAccessory.SCARF_FLOW, 0xFF28685C, 0xFFE8C450);
            case "gaming" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFFE83C28, 0xFFF2C84C, BackAccessory.SCARF_FLOW, 0xFFD83428, 0xFFF2C84C);
            case "amber" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFFD82828, 0xFFF2C84C, BackAccessory.LONG_HAIR, 0xFF5C3428, 0xFFD82828);
            case "fischl" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFF282038, 0xFFC074FF, BackAccessory.LONG_HAIR, 0xFFF0DC88, 0xFF7844C8);
            case "ningguang" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFFD83434, 0xFFF2C84C, BackAccessory.LONG_HAIR, 0xFFF4F0E8, 0xFFF3BA44);
            case "columbina" -> new Spec(scale, HeadAccessory.HAIR_ORNAMENT, 0xFFF4E8F8, 0xFFE878B8, BackAccessory.LONG_HAIR, 0xFF282230, 0xFFE878B8);
            default -> {
                CharacterDef def = CharacterRegistry.get(charId);
                int elRgb = def.element().rgbColor() & 0xFFFFFF;
                BackAccessory back = def.slimModel() ? BackAccessory.LONG_HAIR : BackAccessory.SCARF_FLOW;
                yield new Spec(scale, HeadAccessory.HAIR_ORNAMENT, elRgb, 0xFFE8C250, back, elRgb, 0xFFF2E8D8);
            }
        };
    }
}
