import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.List;

/**
 * High-Detail 128x128 (2x Minecraft HD) Genshin Character Skin & Lv.100 Alternate Outfit Generator.
 *
 * Reads the user's real GI-Assets character model folders (D:\My Trash\GI-Assets-main\GI-Assets-main\Models\Characters),
 * properly strips Genshin Impact's Unity emission alpha channel to recover full diffuse RGB textures
 * (Face_Diffuse, Hair_Diffuse, Body_Diffuse, Dress_Diffuse), and renders richly shaded 128x128 Minecraft skins
 * with 16x16 anime eyes/faces, layered 3D bangs & hair highlights, 4 distinct Genshin outfit archetypes,
 * full 3D outer jacket/sleeve/pants overlays, gloves, boots, and glowing Elemental Visions!
 *
 * Also generates all 23 Lv.100 Alternate Outfit skins (<charId>_alt.png) directly from the real GI-Assets
 * alternate costume subfolders (Furina Funingna, Barbara Summer, Diluc Flamme, Ayaka Fruhling, Ganyu Yu,
 * Shenhe Dai, Keqing Feather, Nilou Fairy, Fischl Highness, Jean Summer, Klee Alternate, etc.)!
 *
 * NOTE: Never overwrites official character portraits in textures/portraits/.
 */
public class GenshinHdSkinBuilder {

    enum OutfitStyle { COAT_TAILORED, DRESS_ELEGANT, KIMONO_HAORI, ARMOR_BODYSUIT }

    record HdPalette(
            String id,
            OutfitStyle style,
            int skinBase,
            int skinShade,
            int eyeLeft,
            int eyeRight,
            int hairPrimary,
            int hairShadow,
            int hairTip,
            int outfitPrimary,
            int outfitSecondary,
            int outfitTrim,
            int legColor,
            int bootColor,
            int gloveColor,
            int visionColor,
            String specialFace // "", "eyepatch_l", "eyepatch_r", "x_eyes", "flower_eyes", "diamond_eyes", "maple_streak"
    ) {}

    private static final Path GI_ASSETS_ROOT = Paths.get("D:\\My Trash\\GI-Assets-main\\GI-Assets-main\\Models\\Characters");
    private static final Path SKINS_DIR = Paths.get("src", "main", "resources", "assets", "genshincraft", "textures", "skins");
    private static final Path PORTRAITS_DIR = Paths.get("src", "main", "resources", "assets", "genshincraft", "textures", "portraits");
    private static final Path ENTITY_DIR = Paths.get("src", "main", "resources", "assets", "genshincraft", "textures", "entity");

    private static final Map<String, String> FOLDER_ALIASES = new HashMap<>();
    private static final Map<String, String> ALT_SUBFOLDERS = new LinkedHashMap<>();
    private static final Map<String, Integer> ELEMENT_COLORS = new HashMap<>();
    private static final Map<String, Integer> CURATED_EYE_COLORS = new HashMap<>();

    static {
        // Folder name overrides for GI-Assets-main
        FOLDER_ALIASES.put("tartaglia", "Childe");
        FOLDER_ALIASES.put("kazuha", "Kaedehara Kazuha");
        FOLDER_ALIASES.put("ayaka", "Kamisato Ayaka");
        FOLDER_ALIASES.put("ayato", "Kamisato Ayato");
        FOLDER_ALIASES.put("raiden", "Raiden Shogun");
        FOLDER_ALIASES.put("kokomi", "Sangonomiya Kokomi");
        FOLDER_ALIASES.put("yoimiya", "Naganohara Yoimiya");
        FOLDER_ALIASES.put("alhaitham", "Alhatham");
        FOLDER_ALIASES.put("lynette", "Linette");
        FOLDER_ALIASES.put("mizuki", "Yumemizuki Mizuki");
        FOLDER_ALIASES.put("itto", "Arataki Itto");
        FOLDER_ALIASES.put("hu_tao", "Hu Tao");
        FOLDER_ALIASES.put("yae_miko", "Yae Miko");
        FOLDER_ALIASES.put("kuki_shinobu", "Kuki Shinobu");
        FOLDER_ALIASES.put("kujou_sara", "Kujou Sara");
        FOLDER_ALIASES.put("shikanoin_heizou", "Shikanoin Heizou");
        FOLDER_ALIASES.put("lan_yan", "Lan Yan");
        FOLDER_ALIASES.put("yunjin", "Yun Jin");
        FOLDER_ALIASES.put("yaoyao", "YaoYao");
        FOLDER_ALIASES.put("traveler_anemo", "Aether");
        FOLDER_ALIASES.put("traveler_geo", "Aether");
        FOLDER_ALIASES.put("traveler_electro", "Aether");
        FOLDER_ALIASES.put("traveler_dendro", "Aether");
        FOLDER_ALIASES.put("traveler_hydro", "Lumine");
        FOLDER_ALIASES.put("traveler_pyro", "Lumine");
        FOLDER_ALIASES.put("traveler_cryo", "Lumine");

        // All 19 real alternate outfit subfolders present inside D:\My Trash\GI-Assets-main
        ALT_SUBFOLDERS.put("amber", "Alternate");
        ALT_SUBFOLDERS.put("barbara", "Summer");
        ALT_SUBFOLDERS.put("diluc", "Flamme");
        ALT_SUBFOLDERS.put("fischl", "Highness");
        ALT_SUBFOLDERS.put("furina", "Funingna");
        ALT_SUBFOLDERS.put("ganyu", "Yu");
        ALT_SUBFOLDERS.put("jean", "Summer");
        ALT_SUBFOLDERS.put("kaeya", "Alternate");
        ALT_SUBFOLDERS.put("ayaka", "Fruhling");
        ALT_SUBFOLDERS.put("keqing", "Feather");
        ALT_SUBFOLDERS.put("kirara", "Errantry");
        ALT_SUBFOLDERS.put("klee", "Alternate");
        ALT_SUBFOLDERS.put("lisa", "Studentin");
        ALT_SUBFOLDERS.put("mona", "Alternate");
        ALT_SUBFOLDERS.put("nilou", "Fairy");
        ALT_SUBFOLDERS.put("ningguang", "Floral");
        ALT_SUBFOLDERS.put("rosaria", "Alternate");
        ALT_SUBFOLDERS.put("shenhe", "Dai");
        ALT_SUBFOLDERS.put("xingqiu", "Bamboo");

        // Iconic eye colors where Face_Diffuse stores closed/uncolored sclera separate from iris mesh
        CURATED_EYE_COLORS.put("furina", 0xFF2878F0);
        CURATED_EYE_COLORS.put("kazuha", 0xFFD84638);
        CURATED_EYE_COLORS.put("nahida", 0xFF68DF54);
        CURATED_EYE_COLORS.put("raiden", 0xFFA25BFF);
        CURATED_EYE_COLORS.put("zhongli", 0xFFF2B638);
        CURATED_EYE_COLORS.put("venti", 0xFF42D6AC);
        CURATED_EYE_COLORS.put("hu_tao", 0xFFE64232);
        CURATED_EYE_COLORS.put("ganyu", 0xFFA878E6);
        CURATED_EYE_COLORS.put("ayaka", 0xFF88BCE8);
        CURATED_EYE_COLORS.put("nilou", 0xFF42C4C4);
        CURATED_EYE_COLORS.put("arlecchino", 0xFFE02028);
        CURATED_EYE_COLORS.put("mavuika", 0xFFFF7A18);
        CURATED_EYE_COLORS.put("neuvillette", 0xFF689EF8);
        CURATED_EYE_COLORS.put("xiao", 0xFFE8B838);
        CURATED_EYE_COLORS.put("keqing", 0xFFA878E8);
        CURATED_EYE_COLORS.put("diluc", 0xFFD83834);
        CURATED_EYE_COLORS.put("barbara", 0xFF48A8F0);
        CURATED_EYE_COLORS.put("mona", 0xFF48C4A8);
        CURATED_EYE_COLORS.put("lauma", 0xFF48F0C4);
        CURATED_EYE_COLORS.put("citlali", 0xFF68C8F8);
        CURATED_EYE_COLORS.put("skirk", 0xFFE85898);
        CURATED_EYE_COLORS.put("xilonen", 0xFF48D498);
        CURATED_EYE_COLORS.put("mualani", 0xFF38C8F0);
        CURATED_EYE_COLORS.put("yelan", 0xFF48B4A8);
        CURATED_EYE_COLORS.put("shenhe", 0xFF78C0E8);
        CURATED_EYE_COLORS.put("xianyun", 0xFFF0B840);
        CURATED_EYE_COLORS.put("yae_miko", 0xFFB068E8);
        CURATED_EYE_COLORS.put("wanderer", 0xFF4C7CE8);
        CURATED_EYE_COLORS.put("navia", 0xFF48A8F0);
        CURATED_EYE_COLORS.put("clorinde", 0xFF8868E8);
        CURATED_EYE_COLORS.put("wriothesley", 0xFF8CA8C0);
        CURATED_EYE_COLORS.put("tartaglia", 0xFF3868C8);
        CURATED_EYE_COLORS.put("alhaitham", 0xFF4CC8A8);
        CURATED_EYE_COLORS.put("bennett", 0xFF5CE058);
        CURATED_EYE_COLORS.put("fischl", 0xFF68D888);
        CURATED_EYE_COLORS.put("klee", 0xFFE84C38);
        CURATED_EYE_COLORS.put("kokomi", 0xFF689CE8);
        CURATED_EYE_COLORS.put("columbina", 0xFFD868A8);
    }

    public static void main(String[] args) throws Exception {
        Files.createDirectories(SKINS_DIR);
        Files.createDirectories(ENTITY_DIR);

        // Generate subtle white textured canvas for 3D GenshinCharacterFeatureLayer voxel accessories!
        writeAccessoryCanvasTexture(ENTITY_DIR.resolve("accessory_white.png"));

        // Collect all existing character IDs from skins directory (skipping *_alt.png)
        List<String> charIds = new ArrayList<>();
        try (var stream = Files.list(SKINS_DIR)) {
            stream.filter(p -> p.getFileName().toString().endsWith(".png"))
                  .map(p -> p.getFileName().toString().replace(".png", ""))
                  .filter(id -> !id.endsWith("_alt"))
                  .sorted()
                  .forEach(charIds::add);
        }

        int fromGiAssets = 0;
        int fromPortraitFallback = 0;

        for (String charId : charIds) {
            Path charFolder = findCharacterModelDir(charId);
            HdPalette pal;
            if (charFolder != null) {
                Path defaultSub = Files.isDirectory(charFolder.resolve("Default")) ? charFolder.resolve("Default") : charFolder;
                pal = buildPaletteFromGiAssets(charId, defaultSub, false);
                fromGiAssets++;
            } else {
                pal = buildPaletteFromExistingAssets(charId);
                fromPortraitFallback++;
            }
            BufferedImage hdSkin = render128HdSkin(pal);
            ImageIO.write(hdSkin, "PNG", SKINS_DIR.resolve(charId + ".png").toFile());
        }

        // Generate all 19 real GI-Assets Lv.100 Alternate Outfits!
        int altCount = 0;
        for (Map.Entry<String, String> e : ALT_SUBFOLDERS.entrySet()) {
            String charId = e.getKey();
            String subName = e.getValue();
            Path charFolder = findCharacterModelDir(charId);
            if (charFolder != null) {
                Path altFolder = charFolder.resolve(subName);
                if (Files.isDirectory(altFolder)) {
                    HdPalette altPal = buildPaletteFromGiAssets(charId, altFolder, true);
                    BufferedImage altSkin = render128HdSkin(altPal);
                    ImageIO.write(altSkin, "PNG", SKINS_DIR.resolve(charId + "_alt.png").toFile());
                    altCount++;
                }
            }
        }

        // Generate the 4 curated 5.x/Lantern Rite Lv.100 Alternate Outfits (Hu Tao, Xiangling, Bennett, Yelan)
        writeCuratedAltSkin("hu_tao", OutfitStyle.DRESS_ELEGANT,
                0xFFF6DCD0, 0xFFE64232, 0xFFE64232, 0xFF4A342C, 0xFF2E1E1A, 0xFF9C463A,
                0xFFF4EDE6, 0xFFD4383C, 0xFFE8BE52, 0xFF3A282A, 0xFF2A1C1E, 0xFFD4383C, 0xFFEF6C3B, "flower_eyes");
        writeCuratedAltSkin("xiangling", OutfitStyle.DRESS_ELEGANT,
                0xFFF6D9C8, 0xFFE8A438, 0xFFE8A438, 0xFF262A44, 0xFF181A2E, 0xFF3A4468,
                0xFFD83434, 0xFFF6ECE0, 0xFFF2C848, 0xFF2C2224, 0xFF982828, 0xFFF4EFE6, 0xFFEF6C3B, "");
        writeCuratedAltSkin("bennett", OutfitStyle.ARMOR_BODYSUIT,
                0xFFF0CCB8, 0xFF5CE058, 0xFF5CE058, 0xFFE8E2D4, 0xFFC8C0B0, 0xFFE0D8C8,
                0xFF2E78B8, 0xFFF06030, 0xFFF2C84C, 0xFF2C3448, 0xFF3A2C24, 0xFF2C3448, 0xFFEF6C3B, "");
        writeCuratedAltSkin("yelan", OutfitStyle.COAT_TAILORED,
                0xFFF7DCD0, 0xFF48B4A8, 0xFF48B4A8, 0xFF1E2846, 0xFF121830, 0xFF2C4878,
                0xFF1E305C, 0xFFEAF2FA, 0xFFE8C85C, 0xFF18223C, 0xFF141A2E, 0xFF1A2444, 0xFF33B5FF, "");
        altCount += 4;

        System.out.println("HD 128x128 Skins generated! Total=" + charIds.size()
                + " (from GI-Assets=" + fromGiAssets + ", from portraits/skins=" + fromPortraitFallback
                + ") + Lv.100 Alternate Outfits=" + altCount);
    }

    private static void writeCuratedAltSkin(String id, OutfitStyle style, int skin, int eyeL, int eyeR,
                                            int hair, int hairSh, int hairTip, int out1, int out2, int trim,
                                            int leg, int boot, int glove, int vision, String specialFace) throws IOException {
        HdPalette p = new HdPalette(id, style, skin, darken(skin, 0.87), eyeL, eyeR,
                hair, hairSh, hairTip, out1, out2, trim, leg, boot, glove, vision, specialFace);
        ImageIO.write(render128HdSkin(p), "PNG", SKINS_DIR.resolve(id + "_alt.png").toFile());
    }

    private static Path findCharacterModelDir(String charId) {
        if (!Files.isDirectory(GI_ASSETS_ROOT)) return null;
        String alias = FOLDER_ALIASES.get(charId);
        if (alias != null) {
            Path direct = GI_ASSETS_ROOT.resolve(alias);
            if (Files.isDirectory(direct)) return direct;
        }
        String norm = charId.replace("_", "").toLowerCase(Locale.ROOT);
        try (var stream = Files.list(GI_ASSETS_ROOT)) {
            return stream.filter(Files::isDirectory)
                    .filter(d -> {
                        String dn = d.getFileName().toString().replace("_", "").replace(" ", "").toLowerCase(Locale.ROOT);
                        return dn.equals(norm) || dn.endsWith(norm) || norm.endsWith(dn);
                    })
                    .findFirst().orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    private static HdPalette buildPaletteFromGiAssets(String charId, Path folder, boolean isAlt) throws IOException {
        // Fallback base from existing skin/portrait so any missing sub-texture stays 100% accurate
        HdPalette fallback = buildPaletteFromExistingAssets(charId);

        File faceFile = findDiffuse(folder, "face_diffuse");
        File hairFile = findDiffuse(folder, "hair_diffuse");
        File bodyFile = findDiffuse(folder, "body_diffuse");
        File dressFile = findDiffuse(folder, "dress_diffuse");

        int skinBase = fallback.skinBase();
        if (faceFile != null) {
            BufferedImage faceImg = ImageIO.read(faceFile);
            if (faceImg != null) {
                int sampledSkin = sampleGenshinSkinColor(faceImg);
                if (sampledSkin != 0) skinBase = sampledSkin;
            }
        }

        int hairPrimary = fallback.hairPrimary();
        int hairShadow = darken(hairPrimary, 0.84);
        int hairTip = fallback.hairTip();
        if (hairFile != null) {
            BufferedImage hairImg = ImageIO.read(hairFile);
            if (hairImg != null) {
                List<Integer> hc = extractDominantRgbIgnoringAlpha(hairImg, 8, true, false);
                // Pick the GI-Assets hair tone closest to the character's canonical hair so hair clips/leaves/hats never hijack hair color!
                int bestHair = closestColor(hc, fallback.hairPrimary(), 95);
                if (bestHair != 0) {
                    hairPrimary = blend(bestHair, fallback.hairPrimary(), 0.25);
                    hairShadow = darken(hairPrimary, 0.83);
                }
                int bestTip = closestColor(hc, fallback.hairTip(), 110);
                if (bestTip != 0) {
                    hairTip = bestTip;
                }
            }
        }

        int out1 = fallback.outfitPrimary();
        int out2 = fallback.outfitSecondary();
        int trim = fallback.outfitTrim();
        int leg = fallback.legColor();
        int boot = fallback.bootColor();
        int glove = fallback.gloveColor();

        BufferedImage primaryBody = dressFile != null ? ImageIO.read(dressFile) : (bodyFile != null ? ImageIO.read(bodyFile) : null);
        if (primaryBody != null) {
            List<Integer> bc = extractDominantRgbIgnoringAlpha(primaryBody, 10, true, true);
            if (isAlt) {
                // Alternate outfits use brand-new costume colors directly from the GI-Assets alternate folder!
                if (bc.size() >= 1) out1 = bc.get(0);
                if (bc.size() >= 2) out2 = bc.get(1);
                if (bc.size() >= 3) trim = pickBestAccent(bc, out1, out2);
                if (bc.size() >= 4) leg = bc.get(3);
                else leg = darken(out1, 0.72);
                if (bc.size() >= 5) boot = darken(bc.get(4), 0.78);
                else boot = darken(leg, 0.65);
                glove = darken(out2, 0.85);
            } else {
                // Default outfits snap each slot to the closest official GI-Assets RGB tone for authentic richness without UV-padding hijack!
                int m1 = closestColor(bc, fallback.outfitPrimary(), 95);
                int m2 = closestColor(bc, fallback.outfitSecondary(), 95);
                int m3 = closestColor(bc, fallback.outfitTrim(), 105);
                int m4 = closestColor(bc, fallback.legColor(), 95);
                if (m1 != 0) out1 = blend(m1, fallback.outfitPrimary(), 0.30);
                if (m2 != 0) out2 = blend(m2, fallback.outfitSecondary(), 0.30);
                if (m3 != 0) trim = blend(m3, fallback.outfitTrim(), 0.30);
                if (m4 != 0) leg = blend(m4, fallback.legColor(), 0.30);
                boot = darken(fallback.bootColor(), 0.95);
                glove = darken(out2, 0.86);
            }
        }

        // Authentic special Furina Funingna (Pneuma white atelier outfit) & Barbara Summer bright polish
        if (isAlt && "furina".equals(charId)) {
            out1 = 0xFFF0F4FA; out2 = 0xFF2858B8; trim = 0xFFE8C452; leg = 0xFF223C88; boot = 0xFF1A2858; glove = 0xFFF4F6FA;
        } else if (isAlt && "barbara".equals(charId)) {
            out1 = 0xFFF4F8FC; out2 = 0xFF429CE8; trim = 0xFFF2C84C; leg = skinBase; boot = 0xFF3C78C4; glove = skinBase;
        }

        int eyeL = CURATED_EYE_COLORS.getOrDefault(charId, fallback.eyeLeft());
        int eyeR = eyeL;
        if ("furina".equals(charId)) {
            eyeL = 0xFF1A46A8; // Deep royal sapphire left eye
            eyeR = 0xFF66CCFF; // Luminous sky-cyan right eye (authentic heterochromia!)
        } else if ("candace".equals(charId)) {
            eyeL = 0xFFE8B43C; // Golden amber left eye
            eyeR = 0xFF3C7CE8; // Sapphire blue right eye (authentic heterochromia!)
        }

        return new HdPalette(
                charId, outfitStyleFor(charId, isAlt),
                skinBase, darken(skinBase, 0.86),
                eyeL, eyeR,
                hairPrimary, hairShadow, hairTip,
                out1, out2, trim, leg, boot, glove,
                fallback.visionColor(),
                specialFaceFor(charId)
        );
    }

    private static HdPalette buildPaletteFromExistingAssets(String charId) throws IOException {
        int skin = 0xFFF7D8C8;
        int eye = CURATED_EYE_COLORS.getOrDefault(charId, 0xFF4898E8);
        int hair = 0xFF687898;
        int hairTip = 0xFF4A5878;
        int out1 = 0xFF2E3C5C;
        int out2 = 0xFFE8ECF4;
        int trim = 0xFFE8C252;
        int leg = 0xFF242838;
        int boot = 0xFF1A1C28;
        int vision = 0xFF64E2B7;

        // Preserve canonical hair/skin colors cleanly; only read 64x64 legacy skin if not yet converted to 128x128
        Path oldSkinPath = SKINS_DIR.resolve(charId + ".png");
        if (Files.exists(oldSkinPath)) {
            BufferedImage old = ImageIO.read(oldSkinPath.toFile());
            if (old != null && old.getWidth() == 64 && old.getHeight() == 64) {
                skin = opaque(old.getRGB(11, 11), skin);
                eye = CURATED_EYE_COLORS.getOrDefault(charId, opaque(old.getRGB(10, 12), eye));
                hair = opaque(old.getRGB(10, 3), hair);
                hairTip = opaque(old.getRGB(8, 10), darken(hair, 0.82));
                out1 = opaque(old.getRGB(21, 22), out1);
                out2 = opaque(old.getRGB(23, 23), out2);
                trim = opaque(old.getRGB(22, 28), trim);
                vision = opaque(old.getRGB(23, 28), vision);
                leg = opaque(old.getRGB(5, 22), leg);
                boot = opaque(old.getRGB(5, 30), boot);
            } else if (old != null && old.getWidth() == 128 && old.getHeight() == 128) {
                skin = opaque(old.getRGB(23, 25), skin);
                eye = CURATED_EYE_COLORS.getOrDefault(charId, opaque(old.getRGB(19, 25), eye));
                hair = opaque(old.getRGB(20, 6), hair);
                hairTip = opaque(old.getRGB(16, 26), darken(hair, 0.82));
                out1 = opaque(old.getRGB(42, 46), out1);
                out2 = opaque(old.getRGB(47, 48), out2);
                trim = opaque(old.getRGB(46, 56), trim);
                vision = opaque(old.getRGB(71, 56), vision);
                leg = opaque(old.getRGB(10, 44), leg);
                boot = opaque(old.getRGB(10, 58), boot);
            }
        }

        // Canonical overrides for iconic multi-tone characters whose hair/outfit must stay 100% faithful!
        if ("nahida".equals(charId)) {
            hair = 0xFFF2F6EE; hairTip = 0xFF7AE858; out1 = 0xFFF4F8F0; out2 = 0xFF68C848; trim = 0xFFE8C858; leg = 0xFFF4F8F0; boot = 0xFF68A848; vision = 0xFFA5DE45;
        } else if ("furina".equals(charId)) {
            hair = 0xFFECF3FA; hairTip = 0xFF428CE8; out1 = 0xFF1D3E8A; out2 = 0xFFF2F6FC; trim = 0xFFE8C456; leg = 0xFF1B2B5A; boot = 0xFF162044; vision = 0xFF33B5FF;
        } else if ("kazuha".equals(charId)) {
            hair = 0xFFECE4D8; hairTip = 0xFFD4C4B4; out1 = 0xFF282224; out2 = 0xFFC82C28; trim = 0xFFE8C050; leg = 0xFF262228; boot = 0xFF382420; vision = 0xFF64E2B7;
        } else if ("raiden".equals(charId)) {
            hair = 0xFF563A8A; hairTip = 0xFF9C6CE0; out1 = 0xFF482C7E; out2 = 0xFFD8B0F8; trim = 0xFFE8C450; leg = 0xFF2E1E4A; boot = 0xFF221636; vision = 0xFFC074FF;
        } else if ("zhongli".equals(charId)) {
            hair = 0xFF4A3428; hairTip = 0xFFE8A438; out1 = 0xFF2C221E; out2 = 0xFFF2E6D4; trim = 0xFFF3BA44; leg = 0xFF241C1A; boot = 0xFF1C1614; vision = 0xFFF3BA44;
        } else if ("venti".equals(charId)) {
            hair = 0xFF202A38; hairTip = 0xFF4AD8B8; out1 = 0xFF267862; out2 = 0xFFF4FAF6; trim = 0xFFE8C450; leg = 0xFFF2F6F4; boot = 0xFF2C5E50; vision = 0xFF64E2B7;
        } else if ("mavuika".equals(charId)) {
            hair = 0xFFE83A1E; hairTip = 0xFFFFC840; out1 = 0xFF1F1C24; out2 = 0xFFD63B20; trim = 0xFFFFC840; leg = 0xFF1C1822; boot = 0xFF16141C; vision = 0xFFEF6C3B;
        } else if ("lauma".equals(charId)) {
            hair = 0xFFE4F4EE; hairTip = 0xFF52FFCC; out1 = 0xFF1E4842; out2 = 0xFFE8F6F0; trim = 0xFFE8D068; leg = 0xFF1B3A36; boot = 0xFF162C28; vision = 0xFFA5DE45;
        }

        int eyeL = eye, eyeR = eye;
        if ("furina".equals(charId)) { eyeL = 0xFF1A46A8; eyeR = 0xFF66CCFF; }
        else if ("candace".equals(charId)) { eyeL = 0xFFE8B43C; eyeR = 0xFF3C7CE8; }

        return new HdPalette(
                charId, outfitStyleFor(charId, false),
                skin, darken(skin, 0.86),
                eyeL, eyeR,
                hair, darken(hair, 0.75), hairTip,
                out1, out2, trim, leg, boot, darken(out2, 0.88),
                vision, specialFaceFor(charId)
        );
    }

    private static File findDiffuse(Path folder, String token) throws IOException {
        try (var stream = Files.walk(folder, 2)) {
            return stream.filter(Files::isRegularFile).map(Path::toFile)
                    .filter(f -> {
                        String n = f.getName().toLowerCase(Locale.ROOT);
                        return n.endsWith(".png") && n.contains(token) && !n.contains("effect");
                    })
                    .findFirst().orElse(null);
        }
    }

    /** Samples real Genshin face skin tone from cheek/forehead area IGNORING Genshin's emission alpha channel! */
    private static int sampleGenshinSkinColor(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        long r = 0, g = 0, b = 0, cnt = 0;
        // Forehead & lower cheek region on Genshin Face_Diffuse UV layout
        int x0 = (int) (w * 0.28), x1 = (int) (w * 0.72);
        int y0 = (int) (h * 0.14), y1 = (int) (h * 0.32);
        int step = Math.max(1, (x1 - x0) / 36);
        for (int y = y0; y < y1; y += step) {
            for (int x = x0; x < x1; x += step) {
                int rgb = img.getRGB(x, y);
                int cr = (rgb >> 16) & 0xFF, cg = (rgb >> 8) & 0xFF, cb = rgb & 0xFF;
                if (cr > 250 && cg > 250 && cb > 250) continue;
                if (cr < 110 || cr < cg - 5 || cg < cb - 10) continue;
                r += cr; g += cg; b += cb; cnt++;
            }
        }
        if (cnt < 8) return 0;
        return 0xFF000000 | ((int) (r / cnt) << 16) | ((int) (g / cnt) << 8) | (int) (b / cnt);
    }

    /** Extracts dominant colors from a Genshin *_Diffuse.png IGNORING the emission alpha channel! */
    private static List<Integer> extractDominantRgbIgnoringAlpha(BufferedImage img, int k, boolean excludeNeutralBg, boolean excludeSkin) {
        Map<Integer, long[]> buckets = new HashMap<>();
        int w = img.getWidth(), h = img.getHeight();
        int step = Math.max(1, w / 96);
        for (int y = 0; y < h; y += step) {
            for (int x = 0; x < w; x += step) {
                int rgb = img.getRGB(x, y);
                int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
                // Skip Unity UV background padding gray (~105..145 neutral gray) and pure black/white fill
                if (excludeNeutralBg) {
                    int spread = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
                    if (spread <= 6 && r >= 92 && r <= 156) continue;
                    if (r <= 8 && g <= 8 && b <= 8) continue;
                    if (r >= 252 && g >= 252 && b >= 252) continue;
                }
                if (excludeSkin && r > 205 && g > 165 && b > 142 && r >= g && g >= b - 8 && (r - b) < 70) continue;
                int key = ((r >> 4) << 8) | ((g >> 4) << 4) | (b >> 4);
                long[] acc = buckets.computeIfAbsent(key, ignored -> new long[4]);
                acc[0]++; acc[1] += r; acc[2] += g; acc[3] += b;
            }
        }
        List<long[]> sorted = new ArrayList<>(buckets.values());
        sorted.sort((a, b) -> Long.compare(b[0], a[0]));
        List<Integer> distinct = new ArrayList<>();
        for (long[] acc : sorted) {
            int col = 0xFF000000 | ((int) (acc[1] / acc[0]) << 16) | ((int) (acc[2] / acc[0]) << 8) | (int) (acc[3] / acc[0]);
            boolean close = false;
            for (int ex : distinct) {
                if (colorDist(col, ex) < 46) { close = true; break; }
            }
            if (!close) {
                distinct.add(col);
                if (distinct.size() >= k) break;
            }
        }
        return distinct;
    }

    private static int samplePortraitTopHair(BufferedImage port) {
        int w = port.getWidth(), h = port.getHeight();
        Map<Integer, long[]> buckets = new HashMap<>();
        for (int y = (int) (h * 0.08); y < (int) (h * 0.34); y++) {
            for (int x = (int) (w * 0.25); x < (int) (w * 0.75); x++) {
                int argb = port.getRGB(x, y);
                if (((argb >>> 24) & 0xFF) < 200) continue;
                int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
                if (r > 210 && g > 170 && b > 145 && r > g && g > b - 10 && (r - b) < 65) continue;
                int key = ((r >> 4) << 8) | ((g >> 4) << 4) | (b >> 4);
                long[] acc = buckets.computeIfAbsent(key, ignored -> new long[4]);
                acc[0]++; acc[1] += r; acc[2] += g; acc[3] += b;
            }
        }
        return buckets.values().stream()
                .max(Comparator.comparingLong(a -> a[0]))
                .map(acc -> 0xFF000000 | ((int) (acc[1] / acc[0]) << 16) | ((int) (acc[2] / acc[0]) << 8) | (int) (acc[3] / acc[0]))
                .orElse(0);
    }

    private static int pickBestAccent(List<Integer> colors, int out1, int out2) {
        float[] hsb = new float[3];
        int best = 0xFFE8C252;
        float bestScore = -1f;
        for (int i = 2; i < colors.size(); i++) {
            int c = colors.get(i);
            if (colorDist(c, out1) < 40 || colorDist(c, out2) < 40) continue;
            Color.RGBtoHSB((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF, hsb);
            float score = hsb[1] * 0.7f + hsb[2] * 0.5f;
            if (score > bestScore) { bestScore = score; best = c; }
        }
        return best;
    }

    private static OutfitStyle outfitStyleFor(String id, boolean isAlt) {
        if (isAlt && ("barbara".equals(id) || "jean".equals(id) || "ganyu".equals(id) || "shenhe".equals(id)
                || "keqing".equals(id) || "nilou".equals(id) || "ningguang".equals(id) || "ayaka".equals(id))) {
            return OutfitStyle.DRESS_ELEGANT;
        }
        return switch (id) {
            case "furina", "neuvillette", "zhongli", "diluc", "arlecchino", "wriothesley", "tartaglia",
                 "kaeya", "alhaitham", "lyney", "clorinde", "navia", "jean", "baizhu", "ayato",
                 "kaveh", "ororon", "flins", "varka", "dahlia", "lohen" -> OutfitStyle.COAT_TAILORED;
            case "barbara", "ayaka", "nilou", "nahida", "kokomi", "ganyu", "keqing", "citlali", "lauma",
                 "mona", "fischl", "noelle", "layla", "faruzan", "charlotte", "lynette", "emilie",
                 "escoffier", "columbina", "sigewinne", "yaoyao", "qiqi", "klee", "diona", "sandrone",
                 "ningguang", "lisa", "dori", "nicole", "anastasya", "odette", "vesna", "vodyanitsa" -> OutfitStyle.DRESS_ELEGANT;
            case "kazuha", "raiden", "yae_miko", "yoimiya", "chiori", "shenhe", "xianyun", "xiao",
                 "hu_tao", "yunjin", "gaming", "shikanoin_heizou", "chongyun", "xingqiu", "xiangling",
                 "thoma", "gorou", "sayu", "kirara", "kujou_sara", "kuki_shinobu", "lan_yan", "mizuki",
                 "wanderer", "zibai" -> OutfitStyle.KIMONO_HAORI;
            default -> OutfitStyle.ARMOR_BODYSUIT;
        };
    }

    private static String specialFaceFor(String id) {
        return switch (id) {
            case "kaeya" -> "eyepatch_r";
            case "beidou", "fischl", "chevreuse" -> "eyepatch_l";
            case "arlecchino" -> "x_eyes";
            case "hu_tao" -> "flower_eyes";
            case "nahida" -> "diamond_eyes";
            case "kazuha" -> "maple_streak";
            default -> "";
        };
    }

    // =========================================================================
    // 128x128 (2x HD) MINECRAFT PLAYER SKIN RENDERER
    // UV mapping = exact 2x scale of standard 64x64 Minecraft skin layout!
    // =========================================================================

    private static BufferedImage render128HdSkin(HdPalette p) {
        BufferedImage img = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);

        // === 1. HEAD BASE LAYER (UV 0..64, 0..32) ===
        // Top (16, 0, 16x16), Bottom (32, 0, 16x16), Right (0, 16), Front (16, 16), Left (32, 16), Back (48, 16)
        paintShadedHairBlock(img, 16, 0, 16, 16, p.hairPrimary(), p.hairShadow(), p.hairTip(), false, true);
        fillRect(img, 32, 0, 16, 16, p.skinShade());
        paintShadedHairBlock(img, 0, 16, 16, 16, p.hairPrimary(), p.hairShadow(), p.hairTip(), true, false);
        paintShadedHairBlock(img, 32, 16, 16, 16, p.hairPrimary(), p.hairShadow(), p.hairTip(), true, false);
        paintShadedHairBlock(img, 48, 16, 16, 16, p.hairPrimary(), p.hairShadow(), p.hairTip(), true, false);

        // Detailed 16x16 Anime Face at (16, 16)
        paintAnimeFace16x16(img, 16, 16, p);

        // === 2. HEAD 3D HAT / HAIR OVERLAY LAYER (UV 64..128, 0..32) ===
        paintHair3DOverlay(img, p);

        // === 3. TORSO BASE (UV 32..80, 32..64) & 3D JACKET OVERLAY (UV 32..80, 64..96) ===
        paintTorsoBaseAndJacket(img, p);

        // === 4. ARMS BASE & 3D SLEEVE OVERLAYS (Right: 80..112, 32..64; Left: 64..96, 96..128) ===
        paintArmWithSleeve(img, 80, 32, 80, 64, p, false);  // Right arm + overlay
        paintArmWithSleeve(img, 64, 96, 96, 96, p, true);   // Left arm + overlay

        // === 5. LEGS BASE & 3D PANTS/BOOTS OVERLAYS (Right: 0..32, 32..64; Left: 32..64, 96..128) ===
        paintLegWithOverlay(img, 0, 32, 0, 64, p, false);   // Right leg + overlay
        paintLegWithOverlay(img, 32, 96, 0, 96, p, true);   // Left leg + overlay

        return img;
    }

    private static void paintAnimeFace16x16(BufferedImage img, int fx, int fy, HdPalette p) {
        // Soft shaded skin gradient (brighter center cheeks, warm shade along jawline & hairline)
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double edge = Math.abs(x - 7.5) / 7.5;
                double t = edge * 0.14 + (y < 4 ? 0.12 : 0.0) + (y >= 14 ? 0.14 : 0.0);
                px(img, fx + x, fy + y, blend(p.skinBase(), p.skinShade(), Math.min(0.45, t)));
            }
        }
        // Soft anime forehead hair base
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 16; x++) {
                if (y < 2 || x < 2 || x >= 14 || (y == 2 && (x == 6 || x == 7 || x == 10))) {
                    px(img, fx + x, fy + y, (y == 0 ? p.hairPrimary() : p.hairShadow()));
                }
            }
        }
        // Subtle forehead shadow cast by bangs
        for (int x = 2; x < 14; x++) px(img, fx + x, fy + 4, blend(p.skinBase(), p.skinShade(), 0.25));

        // Eyebrows (delicate 3px curve matching hair shadow)
        int brow = darken(p.hairShadow(), 0.80);
        for (int dx = 0; dx < 3; dx++) {
            px(img, fx + 2 + dx, fy + 6, brow);
            px(img, fx + 11 + dx, fy + 6, brow);
        }

        // Left Eye (x=2..5, y=7..10) & Right Eye (x=10..13, y=7..10)
        paintSingleAnimeEye(img, fx + 2, fy + 7, p.eyeLeft(), true, p.specialFace());
        paintSingleAnimeEye(img, fx + 10, fy + 7, p.eyeRight(), false, p.specialFace());

        // Eyepatch overlays for Kaeya, Beidou, Fischl, Chevreuse
        if ("eyepatch_l".equals(p.specialFace())) {
            paintEyepatch(img, fx, fy, 1, 6, 5, 5, true);
        } else if ("eyepatch_r".equals(p.specialFace())) {
            paintEyepatch(img, fx, fy, 10, 6, 5, 5, false);
        }

        // Rosy cheek blush
        int blush = blend(p.skinBase(), 0xFFFF8898, 0.34);
        px(img, fx + 2, fy + 11, blush); px(img, fx + 3, fy + 11, blush);
        px(img, fx + 12, fy + 11, blush); px(img, fx + 13, fy + 11, blush);

        // Subtle nose shadow + gentle mouth
        px(img, fx + 7, fy + 11, blend(p.skinBase(), p.skinShade(), 0.28));
        int lip = blend(p.skinShade(), 0xFFD86870, 0.48);
        px(img, fx + 7, fy + 13, lip);
        px(img, fx + 8, fy + 13, lip);
    }

    private static void paintSingleAnimeEye(BufferedImage img, int ex, int ey, int irisCol, boolean isLeft, String special) {
        int lash = 0xFF221A20;
        int sclera = 0xFFFAF8F8;
        int irisDark = darken(irisCol, 0.58);
        int irisBright = brighten(irisCol, 1.32);

        // Upper thick anime eyelash arch
        for (int dx = 0; dx < 4; dx++) px(img, ex + dx, ey, lash);
        px(img, isLeft ? ex : ex + 3, ey + 1, lash);

        // Sclera & Iris rows (y+1..y+3)
        int outerX = isLeft ? ex : ex + 3;
        int innerX = isLeft ? ex + 3 : ex;
        int mid1 = isLeft ? ex + 1 : ex + 2;
        int mid2 = isLeft ? ex + 2 : ex + 1;

        px(img, outerX, ey + 2, sclera);
        px(img, outerX, ey + 3, sclera);
        px(img, innerX, ey + 1, sclera);
        px(img, innerX, ey + 2, sclera);
        px(img, innerX, ey + 3, sclera);

        // 3-tone vertical iris gradient (upper deep -> mid rich -> lower luminous!)
        px(img, mid1, ey + 1, irisDark);  px(img, mid2, ey + 1, irisDark);
        px(img, mid1, ey + 2, irisCol);   px(img, mid2, ey + 2, irisCol);
        px(img, mid1, ey + 3, irisBright);px(img, mid2, ey + 3, irisBright);

        // Crisp anime catchlight sparkle
        px(img, isLeft ? ex + 1 : ex + 1, ey + 1, 0xFFFFFFFF);
        if ("x_eyes".equals(special)) {
            // Arlecchino crimson X-cross pupils
            px(img, mid1, ey + 1, 0xFFFF2030); px(img, mid2, ey + 3, 0xFFFF2030);
            px(img, mid2, ey + 1, 0xFFFF2030); px(img, mid1, ey + 3, 0xFFFF2030);
            px(img, mid1, ey + 2, 0xFF141016); px(img, mid2, ey + 2, 0xFF141016);
        } else if ("flower_eyes".equals(special)) {
            // Hu Tao golden plum-blossom pupil sparkle
            px(img, mid2, ey + 2, 0xFFFFE878);
        } else if ("diamond_eyes".equals(special)) {
            // Nahida luminous white-emerald diamond pupil
            px(img, mid1, ey + 2, 0xFFE8FFF0);
            px(img, mid2, ey + 2, 0xFF88FF68);
        }
    }

    private static void paintEyepatch(BufferedImage img, int fx, int fy, int px0, int py0, int w, int h, boolean leftSide) {
        int dark = 0xFF181620;
        int gold = 0xFFE2B84A;
        for (int dy = 0; dy < h; dy++) {
            for (int dx = 0; dx < w; dx++) {
                boolean border = (dx == 0 || dx == w - 1 || dy == 0 || dy == h - 1);
                px(img, fx + px0 + dx, fy + py0 + dy, border ? darken(gold, 0.72) : dark);
            }
        }
        // Diagonal strap across forehead
        for (int s = 0; s < 5; s++) {
            int sx = leftSide ? (px0 + w - 1 + s) : (px0 - s);
            int sy = Math.max(0, py0 - s);
            if (sx >= 0 && sx < 16) px(img, fx + sx, fy + sy, dark);
        }
    }

    private static void paintHair3DOverlay(BufferedImage img, HdPalette p) {
        // Hat Top (80, 0, 16x16), Right (64, 16), Front (80, 16), Left (96, 16), Back (112, 16)
        paintShadedHairBlock(img, 80, 0, 16, 16, brighten(p.hairPrimary(), 1.05), p.hairPrimary(), p.hairTip(), false, true);

        // Front 3D sculpted bangs & side face-framing locks at (80, 16)
        int[] bangLengths = {12, 10, 6, 4, 5, 4, 6, 7, 5, 4, 6, 4, 5, 6, 10, 12};
        int softShade = blend(p.hairPrimary(), p.hairShadow(), 0.45);
        for (int x = 0; x < 16; x++) {
            int len = bangLengths[x];
            for (int y = 0; y < len; y++) {
                boolean isTip = (y >= len - 2);
                int col = isTip ? blend(p.hairPrimary(), p.hairTip(), 0.72)
                        : (((x + (y / 4)) % 5 == 0) ? softShade : p.hairPrimary());
                if ("maple_streak".equals(p.specialFace()) && (x == 11 || x == 12) && y >= 1) {
                    col = 0xFFD8342C; // Kazuha's iconic crimson maple hair streak!
                } else if ("furina".equals(p.id()) && (x == 1 || x == 14) && y >= 5) {
                    col = 0xFF428CE8; // Furina's iconic sky-blue side-lock streaks!
                }
                if (y == 2 && x >= 3 && x <= 12) col = brighten(col, 1.12); // Soft anime hair shine halo!
                px(img, 80 + x, 16 + y, col);
            }
        }

        // Side & Back layered hair volume on 3D overlay (silky blended strands, never harsh stripes!)
        for (int ox : new int[]{64, 96, 112}) {
            for (int y = 0; y < 14; y++) {
                for (int x = 0; x < 16; x++) {
                    if (y >= 12 && ((x + y) % 2 == 0)) continue; // Soft feathered lower hair tips!
                    int col = ((x + (y / 3)) % 5 == 0) ? softShade : p.hairPrimary();
                    if (y >= 10) col = blend(col, p.hairTip(), (y - 9) / 4.5);
                    if (y == 3 || y == 4) col = brighten(col, 1.10); // Crown highlight band!
                    px(img, ox + x, 16 + y, col);
                }
            }
        }
        // Subtle metallic hair clip/accent on right temple
        px(img, 80 + 13, 16 + 4, p.outfitTrim());
        px(img, 80 + 14, 16 + 4, brighten(p.outfitTrim(), 1.25));
    }

    private static void paintTorsoBaseAndJacket(BufferedImage img, HdPalette p) {
        // Base Torso: Front (40, 40, 16x24), Back (64, 40, 16x24), Right (32, 40, 8x24), Left (56, 40, 8x24), Top (40, 32, 16x8), Bottom (56, 32, 16x8)
        // Jacket 3D Overlay: same offsets shifted +32 Y (y = 64..96)
        fillShadedFabric(img, 40, 32, 16, 8, p.outfitPrimary(), p.outfitTrim());
        fillShadedFabric(img, 56, 32, 16, 8, darken(p.outfitPrimary(), 0.75), p.outfitTrim());
        fillShadedFabric(img, 32, 40, 8, 24, darken(p.outfitPrimary(), 0.88), p.outfitTrim());
        fillShadedFabric(img, 56, 40, 8, 24, darken(p.outfitPrimary(), 0.88), p.outfitTrim());
        fillShadedFabric(img, 40, 40, 16, 24, p.outfitPrimary(), p.outfitSecondary());
        fillShadedFabric(img, 64, 40, 16, 24, darken(p.outfitPrimary(), 0.90), p.outfitSecondary());

        int fx = 40, fy = 40; // Front torso (16x24)
        int bx = 64, by = 40; // Back torso (16x24)
        int jfx = 40, jfy = 72; // Jacket 3D front overlay (16x24)
        int jbx = 64, jby = 72; // Jacket 3D back overlay (16x24)

        // Neck skin collar peek
        fillRect(img, fx + 5, fy, 6, 3, p.skinBase());
        fillRect(img, fx + 6, fy + 3, 4, 1, p.skinShade());

        switch (p.style()) {
            case COAT_TAILORED -> {
                // Crisp white/secondary waistcoat + cravat + tailored lapels + gold double-breasted buttons!
                fillRect(img, fx + 5, fy + 3, 6, 17, p.outfitSecondary());
                // Cravat / bowtie at chest
                fillRect(img, fx + 6, fy + 4, 4, 3, p.outfitTrim());
                px(img, fx + 7, fy + 5, p.visionColor()); px(img, fx + 8, fy + 5, p.visionColor());
                // Tailored 3D jacket lapels & outer coat panels
                for (int y = 2; y < 23; y++) {
                    int lapelW = y < 8 ? 5 : 4;
                    for (int x = 0; x < lapelW; x++) {
                        int col = (x == lapelW - 1) ? p.outfitTrim() : p.outfitPrimary();
                        px(img, jfx + x, jfy + y, col);
                        px(img, jfx + 15 - x, jfy + y, col);
                    }
                    if (y == 10 || y == 14 || y == 18) {
                        px(img, jfx + 3, jfy + y, p.outfitTrim());
                        px(img, jfx + 12, jfy + y, p.outfitTrim());
                    }
                }
                // Gold-trimmed waist belt + glowing Vision clasp
                fillRect(img, jfx, jfy + 16, 16, 3, darken(p.bootColor(), 0.85));
                fillRect(img, jfx + 5, jfy + 16, 6, 3, p.outfitTrim());
                fillRect(img, jfx + 7, jfy + 17, 2, 1, p.visionColor());
                // Back tailored coattail split & emblem
                fillRect(img, jbx + 2, jby + 2, 12, 18, p.outfitPrimary());
                fillRect(img, jbx + 7, jby + 4, 2, 16, p.outfitTrim());
            }
            case DRESS_ELEGANT -> {
                // Elegant sculpted bodice, ribbon bow, pleated waist & lace trim!
                fillRect(img, fx + 4, fy + 2, 8, 5, p.outfitSecondary());
                // Chest bow + jewel
                fillRect(img, fx + 5, fy + 6, 6, 3, p.outfitTrim());
                fillRect(img, fx + 7, fy + 7, 2, 2, p.visionColor());
                // Corset lacing & waist ribbon on 3D jacket overlay
                fillRect(img, jfx + 1, jfy + 15, 14, 3, p.outfitSecondary());
                fillRect(img, jfx, jfy + 18, 16, 6, p.outfitPrimary());
                for (int x = 0; x < 16; x++) {
                    px(img, jfx + x, jfy + 23, (x % 2 == 0) ? p.outfitTrim() : p.outfitSecondary());
                    if (x % 4 == 0) fillRect(img, jfx + x, jfy + 19, 1, 4, darken(p.outfitPrimary(), 0.72));
                }
                // Back ribbon sash
                fillRect(img, jbx + 3, jby + 15, 10, 3, p.outfitTrim());
                fillRect(img, jbx + 5, jby + 18, 2, 5, p.outfitSecondary());
                fillRect(img, jbx + 9, jby + 18, 2, 5, p.outfitSecondary());
            }
            case KIMONO_HAORI -> {
                // Diagonal Inazuma/Liyue kimono wrap collar + wide obi sash + draped haori overlay!
                for (int i = 0; i < 8; i++) {
                    fillRect(img, fx + 3 + i, fy + 2 + i, 2, 2, p.outfitSecondary());
                    fillRect(img, fx + 12 - i, fy + 2 + i, 2, 2, p.outfitTrim());
                }
                // Wide Obi sash (y=13..19) on 3D overlay with obijime cord & Vision
                fillRect(img, jfx, jfy + 13, 16, 6, p.outfitSecondary());
                fillRect(img, jfx, jfy + 15, 16, 2, p.outfitTrim());
                fillRect(img, jfx + 7, jfy + 15, 2, 2, p.visionColor());
                // Side Haori coat lapels
                fillRect(img, jfx, jfy + 2, 3, 20, p.outfitPrimary());
                fillRect(img, jfx + 13, jfy + 2, 3, 20, p.outfitPrimary());
                fillRect(img, jfx + 3, jfy + 2, 1, 20, p.outfitTrim());
                fillRect(img, jfx + 12, jfy + 2, 1, 20, p.outfitTrim());
                // Back obi bow
                fillRect(img, jbx + 2, jby + 12, 12, 7, p.outfitSecondary());
                fillRect(img, jbx + 6, jby + 13, 4, 5, p.outfitTrim());
            }
            case ARMOR_BODYSUIT -> {
                // Sleek battle tunic / bodysuit with cross-harness, breastplate crest & tactical belt!
                for (int y = 3; y < 14; y++) {
                    int sx = 3 + (y - 3) * 9 / 11;
                    fillRect(img, jfx + sx, jfy + y, 2, 2, p.outfitTrim());
                }
                // Chest emblem / armor plate
                fillRect(img, jfx + 4, jfy + 4, 8, 5, p.outfitSecondary());
                fillRect(img, jfx + 6, jfy + 5, 4, 3, p.outfitTrim());
                fillRect(img, jfx + 7, jfy + 6, 2, 1, p.visionColor());
                // Tactical belt & pouches
                fillRect(img, jfx, jfy + 16, 16, 3, darken(p.bootColor(), 0.90));
                fillRect(img, jfx + 6, jfy + 16, 4, 3, p.outfitTrim());
                // Back shoulder mantle
                fillRect(img, jbx + 1, jby + 1, 14, 7, p.outfitSecondary());
                fillRect(img, jbx + 1, jby + 8, 14, 1, p.outfitTrim());
            }
        }

        // Back Glowing Elemental Vision Gem in metallic bezel on ALL characters!
        fillRect(img, bx + 6, by + 15, 4, 4, p.outfitTrim());
        fillRect(img, bx + 7, by + 16, 2, 2, p.visionColor());
    }

    private static void paintArmWithSleeve(BufferedImage img, int ax, int ay, int sx, int sy, HdPalette p, boolean isLeft) {
        // Standard 2x wide arm UV block: width=32 (4 faces x 8px), height=32 (top 8px + sides 24px)
        // Base skin + upper sleeve
        fillShadedFabric(img, ax, ay + 8, 32, 14, p.outfitSecondary(), p.outfitPrimary());
        fillShadedFabric(img, ax + 8, ay, 8, 8, p.outfitSecondary(), p.outfitPrimary());
        fillRect(img, ax, ay + 22, 32, 10, p.skinBase());
        fillRect(img, ax + 16, ay, 8, 8, p.skinShade());

        // Detailed gloves / bracers on hands (bottom 6px)
        fillShadedFabric(img, ax, ay + 26, 32, 6, p.gloveColor(), p.outfitTrim());
        fillRect(img, ax, ay + 25, 32, 1, p.outfitTrim());
        // Finger skin detail at very tip
        fillRect(img, ax + 10, ay + 30, 4, 2, p.skinBase());

        // 3D Outer Sleeve Cuffs & Shoulder Trim on Sleeve Overlay!
        fillRect(img, sx, sy + 8, 32, 3, p.outfitPrimary());
        fillRect(img, sx, sy + 11, 32, 1, p.outfitTrim());
        fillRect(img, sx, sy + 19, 32, 3, p.outfitPrimary());
        fillRect(img, sx, sy + 22, 32, 1, p.outfitTrim());
        if (isLeft) {
            // Subtle asymmetrical arm ribbon/band on left arm (authentic Genshin asymmetry!)
            fillRect(img, sx, sy + 15, 32, 2, p.outfitTrim());
        }
    }

    private static void paintLegWithOverlay(BufferedImage img, int lx, int ly, int px0, int py0, HdPalette p, boolean isLeft) {
        // Leg base UV block: width=32 (4 faces x 8px), height=32 (top 8px + sides 24px)
        fillShadedFabric(img, lx, ly + 8, 32, 14, p.legColor(), darken(p.legColor(), 0.82));
        fillRect(img, lx + 8, ly, 8, 8, p.legColor());
        fillRect(img, lx + 16, ly, 8, 8, p.bootColor());

        // Detailed boots (bottom 10px) with metallic trim & soles
        fillShadedFabric(img, lx, ly + 22, 32, 10, p.bootColor(), darken(p.bootColor(), 0.72));
        fillRect(img, lx, ly + 22, 32, 2, p.outfitTrim());
        fillRect(img, lx, ly + 30, 32, 2, darken(p.bootColor(), 0.52));

        // 3D Outer Pants / Skirt Hem / Thigh Strap / Boot Cuff Overlay!
        if (p.style() == OutfitStyle.DRESS_ELEGANT || p.style() == OutfitStyle.KIMONO_HAORI) {
            // Pleated skirt / coat-tail overhang onto upper legs!
            fillShadedFabric(img, px0, py0 + 8, 32, 6, p.outfitPrimary(), p.outfitSecondary());
            fillRect(img, px0, py0 + 13, 32, 1, p.outfitTrim());
        } else if (!isLeft) {
            // Signature asymmetrical Genshin thigh strap on right leg!
            fillRect(img, px0, py0 + 13, 32, 2, p.outfitTrim());
        }
        // Sculpted 3D boot cuff top
        fillRect(img, px0, py0 + 21, 32, 3, darken(p.bootColor(), 1.15));
        fillRect(img, px0, py0 + 21, 32, 1, p.outfitTrim());
    }

    private static void paintShadedHairBlock(BufferedImage img, int x0, int y0, int w, int h,
                                             int base, int shadow, int tip, boolean verticalGrad, boolean isTop) {
        int softShade = blend(base, shadow, 0.40);
        int softHigh = brighten(base, 1.08);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int col = base;
                if (isTop) {
                    double d = Math.hypot(x - 7.5, y - 7.5) / 10.5;
                    col = blend(softHigh, softShade, Math.min(0.45, d * 0.50));
                    if (Math.abs(x - 7.5) < 0.7 && y > 4 && y < 11) col = softShade; // Delicate hair part
                } else {
                    int wave = (x + (y / 4)) % 5;
                    if (wave == 0) col = softShade;
                    else if (wave == 2) col = softHigh;
                    if (verticalGrad && y >= h - 4) {
                        col = blend(col, tip, (y - (h - 5)) / 4.5);
                    }
                    if (y == 3 || y == 4) col = brighten(col, 1.08); // Soft anime crown specular band
                }
                px(img, x0 + x, y0 + y, col);
            }
        }
    }

    private static int closestColor(List<Integer> candidates, int target, double maxDist) {
        int best = 0;
        double bestDist = maxDist;
        for (int c : candidates) {
            double d = colorDist(c, target);
            if (d < bestDist) { bestDist = d; best = c; }
        }
        return best;
    }

    private static void fillShadedFabric(BufferedImage img, int x0, int y0, int w, int h, int primary, int accent) {
        int shade = darken(primary, 0.85);
        int light = brighten(primary, 1.08);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double shadeAmt = (y / (double) Math.max(1, h)) * 0.20;
                int col = blend(light, shade, shadeAmt);
                // Crisp subtle weave texture so fabrics never look like flat plastic!
                if (((x + y) & 3) == 0) col = blend(col, shade, 0.14);
                else if (((x * 3 + y) & 7) == 0) col = blend(col, accent, 0.08);
                px(img, x0 + x, y0 + y, col);
            }
        }
    }

    private static void writeAccessoryCanvasTexture(Path out) throws IOException {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int v = ((x + y) % 2 == 0) ? 255 : 244; // Ultra-subtle pixel texture grain for Minecraft feel
                img.setRGB(x, y, (0xFF << 24) | (v << 16) | (v << 8) | v);
            }
        }
        ImageIO.write(img, "PNG", out.toFile());
    }

    private static void fillRect(BufferedImage img, int x0, int y0, int w, int h, int argb) {
        for (int y = y0; y < y0 + h; y++) {
            for (int x = x0; x < x0 + w; x++) {
                px(img, x, y, argb);
            }
        }
    }

    private static void px(BufferedImage img, int x, int y, int argb) {
        if (x >= 0 && x < img.getWidth() && y >= 0 && y < img.getHeight()) {
            img.setRGB(x, y, argb);
        }
    }

    private static int opaque(int argb, int fallback) {
        return (((argb >>> 24) & 0xFF) < 128) ? fallback : (0xFF000000 | (argb & 0xFFFFFF));
    }

    private static int darken(int argb, double f) {
        int r = clamp((int) (((argb >> 16) & 0xFF) * f));
        int g = clamp((int) (((argb >> 8) & 0xFF) * f));
        int b = clamp((int) ((argb & 0xFF) * f));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int brighten(int argb, double f) { return darken(argb, f); }

    private static int blend(int c1, int c2, double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        int r = clamp((int) (((c1 >> 16) & 0xFF) * (1.0 - t) + ((c2 >> 16) & 0xFF) * t));
        int g = clamp((int) (((c1 >> 8) & 0xFF) * (1.0 - t) + ((c2 >> 8) & 0xFF) * t));
        int b = clamp((int) ((c1 & 0xFF) * (1.0 - t) + (c2 & 0xFF) * t));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static double colorDist(int c1, int c2) {
        int dr = ((c1 >> 16) & 0xFF) - ((c2 >> 16) & 0xFF);
        int dg = ((c1 >> 8) & 0xFF) - ((c2 >> 8) & 0xFF);
        int db = (c1 & 0xFF) - (c2 & 0xFF);
        return Math.sqrt(dr * dr + dg * dg + db * db);
    }

    private static int clamp(int v) { return Math.max(0, Math.min(255, v)); }
}
