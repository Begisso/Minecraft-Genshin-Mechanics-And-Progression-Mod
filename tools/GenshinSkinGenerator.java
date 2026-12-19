import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.List;

/**
 * Genshin Impact Model Texture -> 64x64 Minecraft Skin & 32x32 HUD Portrait Generator
 * covering ALL 104 Playable Characters + GI-Assets Single/Batch Model Extractor!
 *
 * Modes:
 *   java tools/GenshinSkinGenerator.java all
 *   java tools/GenshinSkinGenerator.java convert "<model_folder>" <char_id> [slim|wide] [element]
 *   java tools/GenshinSkinGenerator.java batch "<root_models_dir>"
 */
public class GenshinSkinGenerator {
    public record Palette(
            String id, boolean slim,
            int skinBase, int skinShade, int eyeColor,
            int hairPrimary, int hairSecondary,
            int outfitPrimary, int outfitSecondary, int accentColor,
            int legColor, int bootColor, int visionColor
    ) {}

    private static final int PYRO = 0xFFEF6C3B;
    private static final int HYDRO = 0xFF33B5FF;
    private static final int CRYO = 0xFF9BE8FF;
    private static final int ELECTRO = 0xFFC074FF;
    private static final int ANEMO = 0xFF64E2B7;
    private static final int GEO = 0xFFF3BA44;
    private static final int DENDRO = 0xFFA5DE45;

    public static void main(String[] args) throws Exception {
        Path resRoot = Paths.get("src", "main", "resources", "assets", "genshincraft");
        Path skinsDir = resRoot.resolve("textures").resolve("skins");
        Path portraitsDir = resRoot.resolve("textures").resolve("portraits");
        Path itemTexDir = resRoot.resolve("textures").resolve("item");
        Path blockTexDir = resRoot.resolve("textures").resolve("block");
        Path entityTexDir = resRoot.resolve("textures").resolve("entity");
        Files.createDirectories(skinsDir);
        Files.createDirectories(portraitsDir);
        Files.createDirectories(itemTexDir);
        Files.createDirectories(blockTexDir);
        Files.createDirectories(entityTexDir);

        Map<String, Palette> allPalettes = buildAll104Palettes();

        if (args.length >= 3 && "convert".equalsIgnoreCase(args[0])) {
            Path folder = Paths.get(args[1]);
            String charId = args[2];
            boolean slim = args.length < 4 || !"wide".equalsIgnoreCase(args[3]);
            int visionCol = args.length >= 5 ? elementColor(args[4]) : ANEMO;
            Palette p = extractPaletteFromModelFolder(folder, charId, slim, visionCol);
            if (p != null) writeSkinAndPortrait(p, skinsDir, portraitsDir);
            System.out.println("Converted model folder -> " + charId);
            return;
        }

        if (args.length >= 2 && "batch".equalsIgnoreCase(args[0])) {
            Path root = Paths.get(args[1]);
            int converted = 0;
            for (Palette base : allPalettes.values()) {
                Path match = findCharacterFolder(root, base.id());
                if (match != null) {
                    Palette ex = extractPaletteFromModelFolder(match, base.id(), base.slim(), base.visionColor());
                    if (ex != null) {
                        writeSkinAndPortrait(ex, skinsDir, portraitsDir);
                        converted++;
                    }
                }
            }
            System.out.println("Batch converted " + converted + " character folders from " + root);
            return;
        }

        // Auto-extract Barbara from user's local GI-Assets folder if present
        tryExtractOverride(allPalettes, Paths.get("D:\\zeroruka GI-Assets main Models-Characters_Barbara\\Default"),
                "barbara", true, HYDRO);

        for (Palette p : allPalettes.values()) {
            writeSkinAndPortrait(p, skinsDir, portraitsDir);
        }

        generateItemTextures(itemTexDir);
        generateBlockTextures(blockTexDir);
        generateEntityTextures(entityTexDir);
        generateModIcon(resRoot.resolve("icon.png"));

        System.out.println("Successfully generated ALL " + allPalettes.size() + " character skins, portraits, and mod assets!");
    }

    private static Path findCharacterFolder(Path root, String charId) throws IOException {
        if (!Files.isDirectory(root)) return null;
        String token = charId.replace("_", "").toLowerCase(Locale.ROOT);
        try (var stream = Files.walk(root, 3)) {
            return stream.filter(Files::isDirectory)
                    .filter(d -> d.getFileName().toString().replace("_", "").replace(" ", "").toLowerCase(Locale.ROOT).contains(token))
                    .findFirst().orElse(null);
        }
    }

    private static void tryExtractOverride(Map<String, Palette> map, Path folder, String charId, boolean slim, int visionColor) {
        if (!Files.isDirectory(folder)) return;
        try {
            Palette extracted = extractPaletteFromModelFolder(folder, charId, slim, visionColor);
            if (extracted != null) {
                map.put(charId, extracted);
                System.out.println("[Model Extractor] Loaded authentic textures from: " + folder + " -> " + charId);
            }
        } catch (Exception ignored) {}
    }

    public static Palette extractPaletteFromModelFolder(Path folder, String charId, boolean slim, int visionColor) throws IOException {
        File faceFile = findMatchingFile(folder, "face_diffuse");
        File hairFile = findMatchingFile(folder, "hair_diffuse");
        File bodyFile = findMatchingFile(folder, "body_diffuse");
        if (hairFile == null && bodyFile == null) return null;

        int skinBase = 0xFFF7D5C4;
        int eyeColor = 0xFF4488EE;
        if (faceFile != null) {
            BufferedImage faceImg = ImageIO.read(faceFile);
            if (faceImg != null) {
                skinBase = sampleAverageNonTransparent(faceImg, 0.05, 0.05, 0.45, 0.45, true);
                int iris = sampleMostSaturatedColor(faceImg, 0.0, 0.45, 1.0, 1.0);
                if (iris != 0) eyeColor = iris;
            }
        }
        int hairPrimary = 0xFFE6C88C;
        int hairSecondary = darken(hairPrimary, 0.82);
        if (hairFile != null) {
            BufferedImage hairImg = ImageIO.read(hairFile);
            if (hairImg != null) {
                List<Integer> hc = extractTopBuckets(hairImg, 4, false);
                if (!hc.isEmpty()) hairPrimary = hc.get(0);
                if (hc.size() > 1) hairSecondary = hc.get(1);
                else hairSecondary = darken(hairPrimary, 0.80);
            }
        }
        int out1 = 0xFF334466, out2 = 0xFFE8ECF4, acc = 0xFFF2C94C, leg = 0xFF282C38, boot = 0xFF1E1A22;
        if (bodyFile != null) {
            BufferedImage bodyImg = ImageIO.read(bodyFile);
            if (bodyImg != null) {
                List<Integer> bc = extractTopBuckets(bodyImg, 6, true);
                if (bc.size() >= 1) out1 = bc.get(0);
                if (bc.size() >= 2) out2 = bc.get(1);
                if (bc.size() >= 3) acc = bc.get(2);
                if (bc.size() >= 4) leg = bc.get(3);
                if (bc.size() >= 5) boot = bc.get(4);
                else boot = darken(leg, 0.65);
            }
        }
        return new Palette(charId, slim, skinBase, darken(skinBase, 0.86), eyeColor,
                hairPrimary, hairSecondary, out1, out2, acc, leg, boot, visionColor);
    }

    private static File findMatchingFile(Path folder, String token) throws IOException {
        try (var stream = Files.walk(folder, 2)) {
            return stream.filter(Files::isRegularFile).map(Path::toFile)
                    .filter(f -> {
                        String n = f.getName().toLowerCase(Locale.ROOT);
                        return n.endsWith(".png") && n.contains(token);
                    }).findFirst().orElse(null);
        }
    }

    private static int sampleAverageNonTransparent(BufferedImage img, double x0, double y0, double x1, double y1, boolean preferSkin) {
        int sx = (int) (img.getWidth() * x0), ex = (int) (img.getWidth() * x1);
        int sy = (int) (img.getHeight() * y0), ey = (int) (img.getHeight() * y1);
        long r = 0, g = 0, b = 0, cnt = 0;
        int step = Math.max(1, (ex - sx) / 48);
        for (int y = sy; y < ey; y += step) {
            for (int x = sx; x < ex; x += step) {
                int argb = img.getRGB(x, y);
                if (((argb >>> 24) & 0xFF) < 128) continue;
                int cr = (argb >> 16) & 0xFF, cg = (argb >> 8) & 0xFF, cb = argb & 0xFF;
                if (cr > 242 && cg > 242 && cb > 242) continue;
                if (preferSkin && (cr < 150 || cr < cg || cg < cb - 15)) continue;
                r += cr; g += cg; b += cb; cnt++;
            }
        }
        if (cnt == 0) return 0xFFF7D5C4;
        return 0xFF000000 | ((int) (r / cnt) << 16) | ((int) (g / cnt) << 8) | (int) (b / cnt);
    }

    private static int sampleMostSaturatedColor(BufferedImage img, double x0, double y0, double x1, double y1) {
        int sx = (int) (img.getWidth() * x0), ex = (int) (img.getWidth() * x1);
        int sy = (int) (img.getHeight() * y0), ey = (int) (img.getHeight() * y1);
        int step = Math.max(1, (ex - sx) / 64);
        int bestRgb = 0;
        float bestScore = 0f;
        float[] hsb = new float[3];
        for (int y = sy; y < ey; y += step) {
            for (int x = sx; x < ex; x += step) {
                int argb = img.getRGB(x, y);
                if (((argb >>> 24) & 0xFF) < 200) continue;
                int cr = (argb >> 16) & 0xFF, cg = (argb >> 8) & 0xFF, cb = argb & 0xFF;
                Color.RGBtoHSB(cr, cg, cb, hsb);
                if (hsb[1] > 0.35f && hsb[2] > 0.25f && hsb[2] < 0.92f) {
                    float score = hsb[1] * (1.0f - Math.abs(hsb[2] - 0.58f));
                    if (score > bestScore) { bestScore = score; bestRgb = 0xFF000000 | (cr << 16) | (cg << 8) | cb; }
                }
            }
        }
        return bestRgb;
    }

    private static List<Integer> extractTopBuckets(BufferedImage img, int k, boolean excludeSkin) {
        Map<Integer, int[]> buckets = new HashMap<>();
        int step = Math.max(1, img.getWidth() / 80);
        for (int y = 0; y < img.getHeight(); y += step) {
            for (int x = 0; x < img.getWidth(); x += step) {
                int argb = img.getRGB(x, y);
                if (((argb >>> 24) & 0xFF) < 180) continue;
                int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
                if (r > 242 && g > 242 && b > 242) continue;
                if (excludeSkin && r > 205 && g > 160 && b > 135 && r > g && g > b - 10 && (r - b) < 75) continue;
                int key = ((r >> 5) << 6) | ((g >> 5) << 3) | (b >> 5);
                int[] acc = buckets.computeIfAbsent(key, ignored -> new int[4]);
                acc[0]++; acc[1] += r; acc[2] += g; acc[3] += b;
            }
        }
        List<int[]> sorted = new ArrayList<>(buckets.values());
        sorted.sort((a, b) -> Integer.compare(b[0], a[0]));
        List<Integer> distinct = new ArrayList<>();
        for (int[] acc : sorted) {
            int col = 0xFF000000 | ((acc[1] / acc[0]) << 16) | ((acc[2] / acc[0]) << 8) | (acc[3] / acc[0]);
            boolean close = false;
            for (int ex : distinct) if (colorDist(col, ex) < 55) { close = true; break; }
            if (!close) { distinct.add(col); if (distinct.size() >= k) break; }
        }
        return distinct;
    }

    private static double colorDist(int c1, int c2) {
        int dr = ((c1 >> 16) & 0xFF) - ((c2 >> 16) & 0xFF);
        int dg = ((c1 >> 8) & 0xFF) - ((c2 >> 8) & 0xFF);
        int db = (c1 & 0xFF) - (c2 & 0xFF);
        return Math.sqrt(dr * dr + dg * dg + db * db);
    }

    public static void writeSkinAndPortrait(Palette p, Path skinsDir, Path portraitsDir) throws IOException {
        BufferedImage skin = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = skin.createGraphics();

        // Head base
        fill(g, 8, 8, 8, 8, p.skinBase());
        fill(g, 8, 0, 8, 8, p.hairPrimary());
        fill(g, 0, 8, 8, 8, p.hairPrimary());
        fill(g, 16, 8, 8, 8, p.hairPrimary());
        fill(g, 24, 8, 8, 8, p.hairPrimary());
        fill(g, 16, 0, 8, 8, p.skinShade());
        fill(g, 8, 8, 8, 2, p.hairPrimary());
        px(skin, 8, 10, p.hairSecondary()); px(skin, 15, 10, p.hairSecondary()); px(skin, 11, 10, p.hairPrimary());
        px(skin, 9, 12, 0xFFFFFFFF); px(skin, 10, 12, p.eyeColor());
        px(skin, 9, 13, p.eyeColor()); px(skin, 10, 13, darken(p.eyeColor(), 0.72));
        px(skin, 13, 12, p.eyeColor()); px(skin, 14, 12, 0xFFFFFFFF);
        px(skin, 13, 13, darken(p.eyeColor(), 0.72)); px(skin, 14, 13, p.eyeColor());
        px(skin, 11, 14, blend(p.skinBase(), 0xFFE88A90, 0.35));
        px(skin, 12, 14, blend(p.skinBase(), 0xFFE88A90, 0.35));

        // Hair overlay layer
        fill(g, 40, 0, 8, 8, p.hairPrimary());
        fill(g, 40, 8, 8, 3, p.hairPrimary());
        px(skin, 40, 11, p.hairSecondary()); px(skin, 41, 11, p.hairPrimary());
        px(skin, 46, 11, p.hairPrimary()); px(skin, 47, 11, p.hairSecondary());
        px(skin, 43, 10, p.accentColor());
        fill(g, 32, 8, 8, 6, p.hairSecondary());
        fill(g, 48, 8, 8, 6, p.hairSecondary());
        fill(g, 56, 8, 8, 8, p.hairSecondary());
        fill(g, 57, 13, 6, 3, p.hairPrimary());

        // Torso + Jacket overlay + Glowing Vision Gem
        fill(g, 16, 16, 24, 16, p.outfitPrimary());
        fill(g, 20, 20, 8, 12, p.outfitPrimary());
        fill(g, 22, 20, 4, 3, p.outfitSecondary());
        fill(g, 20, 28, 8, 2, p.accentColor());
        px(skin, 23, 28, p.visionColor()); px(skin, 24, 28, brighten(p.visionColor(), 1.25));
        fill(g, 32, 20, 8, 12, darken(p.outfitPrimary(), 0.90));
        fill(g, 34, 21, 4, 8, p.outfitSecondary());
        fill(g, 20, 36, 2, 10, p.outfitSecondary());
        fill(g, 26, 36, 2, 10, p.outfitSecondary());
        fill(g, 21, 43, 6, 2, p.accentColor());

        // Arms & Legs
        int armW = p.slim() ? 3 : 4;
        drawLimb(g, 40, 16, armW, p.outfitSecondary(), p.skinBase(), p.accentColor());
        drawLimb(g, 32, 48, armW, p.outfitSecondary(), p.skinBase(), p.accentColor());
        fill(g, 44, 36, armW, 6, p.outfitPrimary());
        fill(g, 52, 52, armW, 6, p.outfitPrimary());
        drawLimb(g, 0, 16, 4, p.legColor(), p.bootColor(), p.accentColor());
        drawLimb(g, 16, 48, 4, p.legColor(), p.bootColor(), p.accentColor());
        fill(g, 4, 42, 4, 5, p.bootColor()); fill(g, 4, 42, 4, 1, p.accentColor());
        fill(g, 4, 58, 4, 5, p.bootColor()); fill(g, 4, 58, 4, 1, p.accentColor());
        g.dispose();
        ImageIO.write(skin, "PNG", skinsDir.resolve(p.id() + ".png").toFile());

        // 32x32 HUD Portrait
        BufferedImage portrait = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        Graphics2D pg = portrait.createGraphics();
        pg.setColor(new Color(darken(p.visionColor(), 0.35), true));
        pg.fillRect(0, 0, 32, 32);
        pg.setColor(new Color(p.outfitPrimary(), true)); pg.fillRect(4, 24, 24, 8);
        pg.setColor(new Color(p.outfitSecondary(), true)); pg.fillRect(10, 24, 12, 5);
        pg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        pg.drawImage(skin, 6, 4, 26, 24, 8, 8, 16, 16, null);
        pg.drawImage(skin, 5, 3, 27, 25, 40, 8, 48, 16, null);
        pg.setColor(new Color(p.visionColor(), true)); pg.fillRect(25, 25, 5, 5);
        pg.setColor(new Color(brighten(p.visionColor(), 1.35), true)); pg.fillRect(26, 26, 2, 2);
        pg.dispose();
        ImageIO.write(portrait, "PNG", portraitsDir.resolve(p.id() + ".png").toFile());
    }

    private static void drawLimb(Graphics2D g, int ox, int oy, int w, int topCol, int bottomCol, int trimCol) {
        g.setColor(new Color(topCol, true)); g.fillRect(ox, oy, w * 4, 16);
        g.setColor(new Color(bottomCol, true)); g.fillRect(ox, oy + 10, w * 4, 6);
        g.setColor(new Color(trimCol, true)); g.fillRect(ox, oy + 9, w * 4, 1);
    }

    private static void add(Map<String, Palette> m, String id, boolean slim, int skin, int eye,
                            int h1, int h2, int o1, int o2, int acc, int leg, int vision) {
        m.put(id, new Palette(id, slim, skin, darken(skin, 0.86), eye, h1, h2, o1, o2, acc, leg, darken(leg, 0.7), vision));
    }

    private static Map<String, Palette> buildAll104Palettes() {
        Map<String, Palette> m = new LinkedHashMap<>();
        int FAIR = 0xFFF8DDD0, WARM = 0xFFF2CEB8, TAN = 0xFFD6A480, DEEP = 0xFFC5906A;

        // === TRAVELERS (6) ===
        add(m, "traveler_anemo", false, FAIR, 0xFFE8B43C, 0xFFF0D475, 0xFFD0AF52, 0xFF2E2A26, 0xFFF2EEE6, 0xFFE5B84B, 0xFF28262B, ANEMO);
        add(m, "traveler_geo", false, FAIR, 0xFFE8B43C, 0xFFF0D475, 0xFFD0AF52, 0xFF2E2A26, 0xFFF2EEE6, 0xFFF3BA44, 0xFF28262B, GEO);
        add(m, "traveler_electro", false, FAIR, 0xFFE8B43C, 0xFFF0D475, 0xFFD0AF52, 0xFF2E2A26, 0xFFF2EEE6, 0xFFC074FF, 0xFF28262B, ELECTRO);
        add(m, "traveler_dendro", false, FAIR, 0xFFE8B43C, 0xFFF0D475, 0xFFD0AF52, 0xFF2E2A26, 0xFFF2EEE6, 0xFFA5DE45, 0xFF28262B, DENDRO);
        add(m, "traveler_hydro", false, FAIR, 0xFFE8B43C, 0xFFF0D475, 0xFFD0AF52, 0xFF2E2A26, 0xFFF2EEE6, 0xFF33B5FF, 0xFF28262B, HYDRO);
        add(m, "traveler_pyro", false, FAIR, 0xFFE8B43C, 0xFFF0D475, 0xFFD0AF52, 0xFF2E2A26, 0xFFF2EEE6, 0xFFEF6C3B, 0xFF28262B, PYRO);

        // === MONDSTADT (19) ===
        add(m, "amber", true, FAIR, 0xFFE09A38, 0xFF5C3A28, 0xFF3E2418, 0xFFC82828, 0xFFF5F0E8, 0xFFE8B848, 0xFF422C20, PYRO);
        add(m, "kaeya", false, TAN, 0xFF4E8EE0, 0xFF2A4A80, 0xFF1A315A, 0xFF1F2B47, 0xFFE8ECF5, 0xFF58B0E8, 0xFF1C2333, CRYO);
        add(m, "lisa", true, FAIR, 0xFF66B858, 0xFFB8885C, 0xFF8C623E, 0xFF5A3488, 0xFFF2ECF8, 0xFFE6C258, 0xFF2A1C3C, ELECTRO);
        add(m, "barbara", true, FAIR, 0xFF4CA2E8, 0xFFF0DFB2, 0xFFD4BE88, 0xFFF5F7FC, 0xFF3874C8, 0xFFE8C15A, 0xFFF5F7FC, HYDRO);
        add(m, "bennett", false, WARM, 0xFF62C448, 0xFFEAE4D6, 0xFFC8C0B0, 0xFF2A3A58, 0xFFF2ECE0, 0xFFD96438, 0xFF3D342C, PYRO);
        add(m, "fischl", true, FAIR, 0xFF55C46A, 0xFFF2DC82, 0xFFD1B75A, 0xFF251A36, 0xFF5E308C, 0xFFE2BE56, 0xFF211A29, ELECTRO);
        add(m, "noelle", true, FAIR, 0xFF72B048, 0xFFD8D0DC, 0xFFB4A9BC, 0xFF2A262E, 0xFFF4F4F8, 0xFFCC3848, 0xFF2B252E, GEO);
        add(m, "razor", false, WARM, 0xFFD83838, 0xFFD4D8E0, 0xFFA2AAB8, 0xFF4E3828, 0xFF7C6652, 0xFFA868E8, 0xFF322822, ELECTRO);
        add(m, "sucrose", true, FAIR, 0xFFE8A838, 0xFF88D8B8, 0xFF58B090, 0xFF284858, 0xFFF2F6F4, 0xFFE2BE58, 0xFF202C38, ANEMO);
        add(m, "diona", true, FAIR, 0xFF48C088, 0xFFF2A4B8, 0xFFD47892, 0xFF382834, 0xFFF6F2F4, 0xFF66C8E8, 0xFF322430, CRYO);
        add(m, "rosaria", true, FAIR, 0xFFC85868, 0xFF8E243C, 0xFF601428, 0xFF221A24, 0xFFF0E8EC, 0xFFD4A850, 0xFF1E1822, CRYO);
        add(m, "mika", false, FAIR, 0xFF4E9CE0, 0xFFF0D472, 0xFFD0B248, 0xFF284C8C, 0xFFF2F4F8, 0xFFE6C24C, 0xFF2A3248, CRYO);
        add(m, "diluc", false, FAIR, 0xFFD93636, 0xFFD42C2C, 0xFF9C1A1A, 0xFF1E1C22, 0xFFF0ECE6, 0xFFE2B046, 0xFF1A181E, PYRO);
        add(m, "jean", true, FAIR, 0xFF4C98D8, 0xFFF0D87C, 0xFFD2B454, 0xFF264E8A, 0xFFF4F6FA, 0xFFE8C24C, 0xFFF0F2F6, ANEMO);
        add(m, "mona", true, FAIR, 0xFF4CC8B8, 0xFF2C2658, 0xFF1A143A, 0xFF262A7A, 0xFF8C3678, 0xFFE8C44C, 0xFF1E1A42, HYDRO);
        add(m, "venti", true, FAIR, 0xFF4CD4B0, 0xFF1E2A3C, 0xFF4AD8B8, 0xFF2E7858, 0xFFF4F2EA, 0xFFE8C450, 0xFFF2F0E8, ANEMO);
        add(m, "klee", true, FAIR, 0xFFD84838, 0xFFF2DC98, 0xFFD4BA72, 0xFFD42C2C, 0xFFF6F2EC, 0xFFE8BE48, 0xFFF6F2EC, PYRO);
        add(m, "albedo", false, FAIR, 0xFF56B8B0, 0xFFEAE2BA, 0xFFC8BE92, 0xFFF2F4F8, 0xFF283448, 0xFFE8C050, 0xFF202430, GEO);
        add(m, "eula", true, FAIR, 0xFF8088E8, 0xFFA4D4F4, 0xFF68A8DC, 0xFF1E2C54, 0xFFF2F6FC, 0xFF78C8F4, 0xFF1A223C, CRYO);

        // === LIYUE (22) ===
        add(m, "xiangling", true, WARM, 0xFFE8A43C, 0xFF242E48, 0xFF161E34, 0xFFDC542C, 0xFFF2C848, 0xFF282022, 0xFF262228, PYRO);
        add(m, "xingqiu", true, FAIR, 0xFFD9A640, 0xFF244C7A, 0xFF163254, 0xFF226E9E, 0xFFF2F6FA, 0xFFE0B84C, 0xFF1B2B45, HYDRO);
        add(m, "ningguang", true, FAIR, 0xFFD43838, 0xFFF4EFE4, 0xFFD6CEC0, 0xFFF4EFE4, 0xFFDCA638, 0xFF2A221E, 0xFF2C241E, GEO);
        add(m, "beidou", true, WARM, 0xFFD83838, 0xFF422824, 0xFF2A1614, 0xFFB82428, 0xFF1E1A20, 0xFFE8BE48, 0xFF1C1820, ELECTRO);
        add(m, "chongyun", false, FAIR, 0xFF68C8E8, 0xFFA8D8F8, 0xFF78B4E0, 0xFFF0F6FC, 0xFF2C64A8, 0xFFE2BE50, 0xFF243858, CRYO);
        add(m, "xinyan", true, TAN, 0xFFE8A438, 0xFF322220, 0xFFD84028, 0xFF241C1E, 0xFFD83428, 0xFFE8B844, 0xFF221A1E, PYRO);
        add(m, "yanfei", true, FAIR, 0xFF68D088, 0xFFF2A0A8, 0xFFD47480, 0xFFC82834, 0xFFF6F2EC, 0xFFE8B848, 0xFF342228, PYRO);
        add(m, "yunjin", true, FAIR, 0xFFD84858, 0xFF282434, 0xFF181422, 0xFF4E3668, 0xFFF2ECF8, 0xFFE8C050, 0xFF2A2238, GEO);
        add(m, "yaoyao", true, WARM, 0xFFD84838, 0xFF745842, 0xFF523C2C, 0xFFD89838, 0xFFF4EFE2, 0xFF88D448, 0xFF523C2C, DENDRO);
        add(m, "gaming", false, WARM, 0xFFE88038, 0xFF3E2624, 0xFFC83428, 0xFFC82A24, 0xFFF4EEE4, 0xFFE8B844, 0xFF241E22, PYRO);
        add(m, "lan_yan", true, FAIR, 0xFF48C898, 0xFF2A2630, 0xFF52B898, 0xFF389888, 0xFFF2F6F4, 0xFFE8C250, 0xFF263838, ANEMO);
        add(m, "qiqi", true, FAIR, 0xFFD868A8, 0xFFB8A8D8, 0xFF8C7AB4, 0xFF3E4478, 0xFFF2ECF8, 0xFFE8B848, 0xFF2E2C4C, CRYO);
        add(m, "keqing", true, FAIR, 0xFFA468E0, 0xFFB898DC, 0xFF8A68B8, 0xFF4A3278, 0xFFF2ECF8, 0xFFE8C050, 0xFF261E3C, ELECTRO);
        add(m, "zhongli", false, WARM, 0xFFF2B830, 0xFF3C2C24, 0xFFE8A430, 0xFF2C221E, 0xFFD8A038, 0xFFF2E8D4, 0xFF201A18, GEO);
        add(m, "tartaglia", false, FAIR, 0xFF3C6CA8, 0xFFD46C34, 0xFFA84C20, 0xFF6E7078, 0xFFC8282C, 0xFFE8BE48, 0xFF282C38, HYDRO);
        add(m, "ganyu", true, FAIR, 0xFFB068C8, 0xFF7CA8E0, 0xFF4E78B8, 0xFF202A48, 0xFFF4F6FC, 0xFFE8C050, 0xFF1C2238, CRYO);
        add(m, "xiao", false, FAIR, 0xFFE8B838, 0xFF1E3C3C, 0xFF42B898, 0xFFF0F4F2, 0xFF244C4C, 0xFFE8C04C, 0xFF20222C, ANEMO);
        add(m, "hu_tao", true, FAIR, 0xFFE83838, 0xFF422822, 0xFFA83424, 0xFF261C1E, 0xFFC82828, 0xFFE8B844, 0xFF201A1E, PYRO);
        add(m, "shenhe", true, FAIR, 0xFF78C8E8, 0xFFF0F4F8, 0xFFA8C4DC, 0xFF1C202E, 0xFFF2F6FA, 0xFFD43838, 0xFF1A1E2C, CRYO);
        add(m, "yelan", true, FAIR, 0xFF42C0B8, 0xFF1E2C4C, 0xFF285C9C, 0xFF1A2850, 0xFFF2F6FC, 0xFF48A8E8, 0xFF181E34, HYDRO);
        add(m, "baizhu", false, FAIR, 0xFFE8A838, 0xFF64C878, 0xFF3E9852, 0xFF2A5C48, 0xFFF4F2EA, 0xFFE8C050, 0xFF24342C, DENDRO);
        add(m, "xianyun", true, FAIR, 0xFF4CD4B0, 0xFF1E242C, 0xFF48B89C, 0xFF1C2C2E, 0xFF42A88C, 0xFFE8C24C, 0xFF182024, ANEMO);

        // === INAZUMA (17) ===
        add(m, "sayu", true, WARM, 0xFFC84038, 0xFFD8C498, 0xFFB49C70, 0xFF8C6644, 0xFFF0E4C8, 0xFF64D8A8, 0xFF543C28, ANEMO);
        add(m, "kujou_sara", true, FAIR, 0xFFE8B43C, 0xFF262638, 0xFF181826, 0xFF242034, 0xFFF4F0EC, 0xFFC83038, 0xFF1E1A2C, ELECTRO);
        add(m, "thoma", false, WARM, 0xFF58B868, 0xFFE8B858, 0xFFC49238, 0xFFC82828, 0xFF242024, 0xFFE8C04C, 0xFF222026, PYRO);
        add(m, "gorou", false, WARM, 0xFF58B8A8, 0xFFD48844, 0xFFA46028, 0xFF2C4A68, 0xFFF2ECE0, 0xFFE8B844, 0xFF38302A, GEO);
        add(m, "kuki_shinobu", true, WARM, 0xFF9E58D8, 0xFF74C88C, 0xFF4CA064, 0xFF26222E, 0xFF783898, 0xFFE8C04C, 0xFF221E28, ELECTRO);
        add(m, "shikanoin_heizou", false, FAIR, 0xFF68C888, 0xFF88323C, 0xFF5C1E26, 0xFF5E2C34, 0xFFF2ECE4, 0xFF64D8B0, 0xFF282228, ANEMO);
        add(m, "kirara", true, FAIR, 0xFFE8A438, 0xFFE8C878, 0xFFC4A052, 0xFF386C42, 0xFFF4F0E4, 0xFFE8B844, 0xFF2C3E2E, DENDRO);
        add(m, "kazuha", false, FAIR, 0xFFD84838, 0xFFF0ECE4, 0xFFD83830, 0xFF282224, 0xFFC83428, 0xFFE8B844, 0xFF221E22, ANEMO);
        add(m, "ayaka", true, FAIR, 0xFF88A4D8, 0xFFDCE8F6, 0xFFA8C4E0, 0xFF2A3E70, 0xFFF2F6FC, 0xFFD86888, 0xFF242E4C, CRYO);
        add(m, "yoimiya", true, WARM, 0xFFE89838, 0xFFF0CC74, 0xFFCFA850, 0xFFE05428, 0xFFF6F2EC, 0xFF322834, 0xFF2A2430, PYRO);
        add(m, "raiden", true, FAIR, 0xFF9E5CF0, 0xFF5A3E8C, 0xFF3A2464, 0xFF4A2B7A, 0xFFD8B8F5, 0xFFE2B84C, 0xFF2A1D42, ELECTRO);
        add(m, "kokomi", true, FAIR, 0xFF6898E8, 0xFFF6C8C4, 0xFF88B4E8, 0xFFF4F2FA, 0xFF3858A8, 0xFFE898B0, 0xFF2E4280, HYDRO);
        add(m, "itto", false, WARM, 0xFFD83838, 0xFFF0ECEA, 0xFFD43430, 0xFF261E24, 0xFF6C2438, 0xFFE8B844, 0xFF221C22, GEO);
        add(m, "yae_miko", true, FAIR, 0xFFA858D8, 0xFFF2A4C0, 0xFFD4789C, 0xFFF6F2F4, 0xFFC82838, 0xFFE8C050, 0xFF2E1A22, ELECTRO);
        add(m, "ayato", false, FAIR, 0xFF688CE0, 0xFFA8CCF0, 0xFF74A0D4, 0xFFF2F6FC, 0xFF284A8C, 0xFFE8C250, 0xFF222E4C, HYDRO);
        add(m, "chiori", true, FAIR, 0xFFD83838, 0xFF6C4A34, 0xFF4A3020, 0xFFE8A428, 0xFF242024, 0xFFD83434, 0xFF201C22, GEO);
        add(m, "mizuki", true, FAIR, 0xFF88A8E8, 0xFFC8A8E8, 0xFF9878C8, 0xFF4A4280, 0xFFF6ECF8, 0xFF64E2B7, 0xFF342E5C, ANEMO);

        // === SUMERU (14) ===
        add(m, "collei", true, WARM, 0xFFD464D0, 0xFF64BD6E, 0xFF42914C, 0xFF262A24, 0xFFF0E8CE, 0xFFE8B040, 0xFF2C2622, DENDRO);
        add(m, "dori", true, WARM, 0xFFE8A838, 0xFFF29CC8, 0xFFD46EA0, 0xFFF4F0F8, 0xFF7838B8, 0xFFE8C24C, 0xFF482874, ELECTRO);
        add(m, "candace", true, DEEP, 0xFF42A8E8, 0xFF283464, 0xFF1A2246, 0xFF2858A8, 0xFFF2ECE0, 0xFFE8C048, 0xFF24345C, HYDRO);
        add(m, "layla", true, FAIR, 0xFFE8C248, 0xFF4A68B8, 0xFF2A4288, 0xFF222C58, 0xFFF2F4FC, 0xFFE8C450, 0xFF1E2648, CRYO);
        add(m, "faruzan", true, FAIR, 0xFF48C8D8, 0xFF78D4D8, 0xFF48A8B0, 0xFFF4F8FA, 0xFF38889C, 0xFFE8C24C, 0xFF2C5060, ANEMO);
        add(m, "kaveh", false, FAIR, 0xFFD84848, 0xFFF0D478, 0xFFCFA848, 0xFFF4F2EA, 0xFFC83438, 0xFF56B868, 0xFF2E2A28, DENDRO);
        add(m, "sethos", false, DEEP, 0xFF68D068, 0xFF523C2C, 0xFF34241A, 0xFFF2ECE0, 0xFFC88C30, 0xFFA868E8, 0xFF2C2420, ELECTRO);
        add(m, "tighnari", false, WARM, 0xFFD89838, 0xFF202C28, 0xFF429C68, 0xFF244C38, 0xFFF0ECE0, 0xFFE8B438, 0xFF202E26, DENDRO);
        add(m, "cyno", false, DEEP, 0xFFD84838, 0xFFEAEAF2, 0xFFB8B8CC, 0xFF2A2044, 0xFF6838A8, 0xFFE8C048, 0xFF221A34, ELECTRO);
        add(m, "nilou", true, FAIR, 0xFF48C0C0, 0xFFE04C38, 0xFFB43020, 0xFF2878C0, 0xFFF4F6FA, 0xFFE8C250, 0xFF224C80, HYDRO);
        add(m, "nahida", true, FAIR, 0xFF8BE046, 0xFFF0F4EE, 0xFF9CE06C, 0xFFF4F8F0, 0xFF6EC44C, 0xFFE8C858, 0xFFF4F8F0, DENDRO);
        add(m, "wanderer", false, FAIR, 0xFF4880D8, 0xFF2A3264, 0xFF1A2044, 0xFF264898, 0xFFF2F6FC, 0xFF58D8C0, 0xFF202848, ANEMO);
        add(m, "alhaitham", false, WARM, 0xFF58D0A8, 0xFFA8B4B0, 0xFF6E827C, 0xFF1E2C2C, 0xFF388868, 0xFFE8C04C, 0xFF1C2426, DENDRO);
        add(m, "dehya", true, DEEP, 0xFF58A8E8, 0xFF241C1E, 0xFFD89C38, 0xFF2A1C20, 0xFFC83428, 0xFFE8B844, 0xFF221A1C, PYRO);

        // === FONTAINE (15) ===
        add(m, "lynette", true, FAIR, 0xFF8874D0, 0xFFDCD8D4, 0xFFA8A09C, 0xFF242434, 0xFFF2F0F4, 0xFF58D8B8, 0xFF20202C, ANEMO);
        add(m, "freminet", false, FAIR, 0xFF68A8E0, 0xFFF0DE9C, 0xFFC8B470, 0xFF284878, 0xFFF2F6FA, 0xFFE8C250, 0xFF243454, CRYO);
        add(m, "charlotte", true, FAIR, 0xFF58C088, 0xFFF298A4, 0xFFD06878, 0xFFC82C38, 0xFFF6F2F0, 0xFFE8C04C, 0xFF34242A, CRYO);
        add(m, "chevreuse", true, FAIR, 0xFF8868E0, 0xFFA858D8, 0xFF7434A4, 0xFFC82834, 0xFF26222E, 0xFFE8C04C, 0xFF241E28, PYRO);
        add(m, "lyney", false, FAIR, 0xFF8874D0, 0xFFE6DCBA, 0xFFC2B48E, 0xFF221E26, 0xFFC82834, 0xFFE8BE48, 0xFF1C1A22, PYRO);
        add(m, "neuvillette", false, FAIR, 0xFF7098F0, 0xFFF2F6FC, 0xFF78B4F0, 0xFF1D347A, 0xFFF4F8FC, 0xFFE8C450, 0xFF1A2858, HYDRO);
        add(m, "wriothesley", false, WARM, 0xFF88A4B8, 0xFF22242C, 0xFF68707C, 0xFF241E24, 0xFF8C242C, 0xFF88A4B8, 0xFF1E1C22, CRYO);
        add(m, "furina", true, FAIR, 0xFF3399FF, 0xFFEAF2FA, 0xFF4284E8, 0xFF1D3E8A, 0xFFF2F6FC, 0xFFE8C456, 0xFF1B2B5A, HYDRO);
        add(m, "navia", true, FAIR, 0xFF48A8E8, 0xFFF4DC78, 0xFFD4B64C, 0xFF262024, 0xFFF2C848, 0xFFF6F4EE, 0xFF221E24, GEO);
        add(m, "arlecchino", true, FAIR, 0xFFD82828, 0xFFF2F2F4, 0xFF242228, 0xFF1C1A20, 0xFFF4F2F4, 0xFFD4282C, 0xFF18161C, PYRO);
        add(m, "clorinde", true, FAIR, 0xFF8868D8, 0xFF2E3258, 0xFF1E2240, 0xFF2A2648, 0xFFF2F4FA, 0xFF9E64E8, 0xFF201E38, ELECTRO);
        add(m, "sigewinne", true, FAIR, 0xFFD85888, 0xFF78B8F0, 0xFFF2A4C4, 0xFFF4F6FA, 0xFF5898E0, 0xFFF288B0, 0xFF3C68A8, HYDRO);
        add(m, "emilie", true, FAIR, 0xFF78C858, 0xFFF0DE8C, 0xFFCCB462, 0xFF24543C, 0xFFF4F6F0, 0xFFE8C04C, 0xFF20382C, DENDRO);
        add(m, "escoffier", true, FAIR, 0xFF58B8E8, 0xFFF2BA6C, 0xFFD09446, 0xFFF6F8FC, 0xFFC83440, 0xFF78D0F8, 0xFF283450, CRYO);
        add(m, "skirk", true, FAIR, 0xFFD85888, 0xFFE8E4F8, 0xFF8C78D8, 0xFF1C1834, 0xFF4E4098, 0xFF78D8FF, 0xFF161428, CRYO);

        // === NATLAN (11) ===
        add(m, "kachina", true, WARM, 0xFFE8B43C, 0xFF9C6A44, 0xFFF0C858, 0xFF3E3028, 0xFFF2B83C, 0xFF58C8C8, 0xFF342822, GEO);
        add(m, "ororon", false, FAIR, 0xFF78D0E8, 0xFF242434, 0xFF7868C8, 0xFF202030, 0xFF4E3C8C, 0xFF58C8E0, 0xFF1C1C28, ELECTRO);
        add(m, "iansan", true, DEEP, 0xFF88E068, 0xFFF0ECE4, 0xFFC8C2B8, 0xFF2C262C, 0xFFE89838, 0xFFA868E8, 0xFF262028, ELECTRO);
        add(m, "ifa", false, DEEP, 0xFF58D0B8, 0xFFEAE6DC, 0xFFC4BEB4, 0xFF382C26, 0xFFF2ECE0, 0xFF58D8B0, 0xFF2C2420, ANEMO);
        add(m, "mualani", true, TAN, 0xFF48D0E8, 0xFFEAF4F8, 0xFF48B8E8, 0xFF289CE0, 0xFFF4EFE4, 0xFFFF9040, 0xFF246898, HYDRO);
        add(m, "kinich", false, WARM, 0xFFE8C848, 0xFF1E322C, 0xFF64D858, 0xFF202824, 0xFF58C848, 0xFFFF8830, 0xFF1C2420, DENDRO);
        add(m, "xilonen", true, TAN, 0xFF4CD49A, 0xFFF0D47C, 0xFF3C2E24, 0xFFF4EFE4, 0xFF2A2624, 0xFFF2BC46, 0xFF2B2624, GEO);
        add(m, "chasca", true, FAIR, 0xFF48C8D8, 0xFFA83448, 0xFF6C1E2E, 0xFF282032, 0xFFB83850, 0xFF58D8C0, 0xFF221C2C, ANEMO);
        add(m, "citlali", true, FAIR, 0xFF78D0F0, 0xFFF2A8C8, 0xFF78B8F0, 0xFF382A58, 0xFFF4E4F8, 0xFF78E0FF, 0xFF2C2248, CRYO);
        add(m, "mavuika", true, WARM, 0xFFFF8822, 0xFFE83A1E, 0xFFFFB830, 0xFF1F1C24, 0xFFD63B20, 0xFFFFC840, 0xFF1A1820, PYRO);
        add(m, "varesa", true, FAIR, 0xFF78D088, 0xFFF298B8, 0xFF68B8A8, 0xFF2C2438, 0xFFF488A8, 0xFF88D888, 0xFF241E30, ELECTRO);

        return m;
    }

    private static void generateItemTextures(Path dir) throws IOException {
        writeStarOrb(dir.resolve("intertwined_fate.png"), 0xFF48A8FF, 0xFFFF88CC, 0xFFFFFFFF);
        writeStarOrb(dir.resolve("resin_grain.png"), 0xFF38D8FF, 0xFF88F2FF, 0xFFFFFFFF);
        writeGemIcon(dir.resolve("character_slot.png"), 0xFFFFD740, 0xFF33B5FF);
        writeGemIcon(dir.resolve("domain_seal.png"), 0xFFB86BFF, 0xFFFFD740);
        writeBookIcon(dir.resolve("hero_wit.png"), 0xFF5A3EC8, 0xFF88DDFF);
        writeBookIcon(dir.resolve("talent_book.png"), 0xFF2E8870, 0xFFFFD966);
        writeCrownIcon(dir.resolve("crown_of_insight.png"));
        writeStarOrb(dir.resolve("artifact_essence.png"), 0xFFFF8040, 0xFFFFD740, 0xFFFFFFFF);
        writeGemIcon(dir.resolve("weapon_ore.png"), 0xFF48C8FF, 0xFFB0F0FF);
        writeStarOrb(dir.resolve("elemental_gem_bundle.png"), 0xFF64E2B7, 0xFFFFD740, 0xFFFF6E7F);
        writeGemIcon(dir.resolve("northlander_billet.png"), 0xFFD4A03C, 0xFFF4E6A8);

        // 8 Regional Exploration Chronicle Banners!
        writeBannerIcon(dir.resolve("banner_standard.png"), 0xFF6B8BFF, 0xFFE8EEFF);
        writeBannerIcon(dir.resolve("banner_mondstadt.png"), 0xFF5CE0B3, 0xFFF2FFF8);
        writeBannerIcon(dir.resolve("banner_liyue.png"), 0xFFF3BA44, 0xFF2E2218);
        writeBannerIcon(dir.resolve("banner_inazuma.png"), 0xFFB86BFF, 0xFFF0E4FF);
        writeBannerIcon(dir.resolve("banner_sumeru.png"), 0xFF9BE043, 0xFFF4FCE8);
        writeBannerIcon(dir.resolve("banner_fontaine.png"), 0xFF39B5FF, 0xFFEAF6FF);
        writeBannerIcon(dir.resolve("banner_natlan.png"), 0xFFFF6830, 0xFFFFD740);
        writeBannerIcon(dir.resolve("banner_weapons.png"), 0xFFEAC85C, 0xFF3B2860);
    }

    private static void generateBlockTextures(Path dir) throws IOException {
        // Resin Ore (Stone + glowing cyan Resin crystal veins)
        writeOreBlock(dir.resolve("resin_ore.png"), 0xFF7D7D7D, 0xFF6B6B6B, 0xFF38D8FF, 0xFFB8F8FF);
        // Deepslate Resin Ore (Dark deepslate + bright cyan Resin crystal veins)
        writeOreBlock(dir.resolve("deepslate_resin_ore.png"), 0xFF4A4A50, 0xFF3B3B42, 0xFF38D8FF, 0xFFC8FFFF);
        // Night Ley Line Blossom (Glowing radiant blue swirl crystal)
        writeCrystalBlock(dir.resolve("ley_line_blossom.png"), 0xFF1A5898, 0xFF48C8FF, 0xFFD8FFFF);
        // Petrified Tree Core (Ancient pale wood with glowing golden celestial core)
        writeCrystalBlock(dir.resolve("petrified_tree_core.png"), 0xFFD8D0C0, 0xFFF2C848, 0xFFFFF8D0);
        // Petrified Log (Silver-pale bark with golden sap grain)
        writeLogBlock(dir.resolve("petrified_log.png"), 0xFFD8D2C6, 0xFFB8B0A0, 0xFFE8C460);
        // Petrified Leaves (Celestial silver-indigo starlight foliage)
        writeLeafBlock(dir.resolve("petrified_leaves.png"), 0xFF465C98, 0xFF7CA8E8, 0xFFFFF0A8);
    }

    private static void writeOreBlock(Path out, int stone1, int stone2, int ore1, int ore2) throws IOException {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Random r = new Random(out.getFileName().toString().hashCode());
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            img.setRGB(x, y, r.nextBoolean() ? stone1 : stone2);
        }
        int[][] flecks = {{3,3},{4,3},{3,4},{10,4},{11,4},{11,5},{6,8},{7,8},{6,9},{7,9},{12,11},{13,11},{12,12},{2,12},{3,12},{4,13}};
        for (int[] f : flecks) {
            img.setRGB(f[0], f[1], (f[0] + f[1]) % 3 == 0 ? ore2 : ore1);
        }
        ImageIO.write(img, "PNG", out.toFile());
    }

    private static void writeCrystalBlock(Path out, int bg, int mid, int glow) throws IOException {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            double d = Math.hypot(x - 7.5, y - 7.5);
            if (d < 3.2) img.setRGB(x, y, glow);
            else if (d < 6.0 || x == 7 || x == 8 || y == 7 || y == 8) img.setRGB(x, y, mid);
            else img.setRGB(x, y, (x + y) % 2 == 0 ? bg : darken(bg, 0.85));
        }
        ImageIO.write(img, "PNG", out.toFile());
    }

    private static void writeLogBlock(Path out, int bark1, int bark2, int vein) throws IOException {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            if (x == 5 || x == 11) img.setRGB(x, y, (y % 3 == 0) ? vein : bark2);
            else img.setRGB(x, y, (x % 2 == 0) ? bark1 : bark2);
        }
        ImageIO.write(img, "PNG", out.toFile());
    }

    private static void writeLeafBlock(Path out, int leaf1, int leaf2, int star) throws IOException {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Random r = new Random(777);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int roll = r.nextInt(12);
            if (roll == 0) img.setRGB(x, y, star);
            else if (roll < 5) img.setRGB(x, y, leaf2);
            else img.setRGB(x, y, leaf1);
        }
        ImageIO.write(img, "PNG", out.toFile());
    }

    private static void generateEntityTextures(Path dir) throws IOException {
        writeStarOrb(dir.resolve("dendro_core.png"), 0xFF5CC438, 0xFFA5F255, 0xFFE8FFCC);
        writeGemIcon(dir.resolve("crystallize_shard.png"), 0xFFFFFFFF, 0xFFDDDDDD);
    }

    private static void generateModIcon(Path out) throws IOException {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(0x161B2E)); g.fillRect(0, 0, 64, 64);
        g.setColor(new Color(0xFFD740)); g.drawRect(2, 2, 59, 59);
        int[] xs = {32, 40, 56, 40, 32, 24, 8, 24}, ys = {8, 24, 32, 40, 56, 40, 32, 24};
        g.setColor(new Color(0x6CE0FF)); g.fillPolygon(xs, ys, 8);
        int[] ixs = {32, 37, 47, 37, 32, 27, 17, 27}, iys = {17, 27, 32, 37, 47, 37, 32, 27};
        g.setColor(new Color(0xFFF6D0)); g.fillPolygon(ixs, iys, 8);
        g.dispose();
        ImageIO.write(img, "PNG", out.toFile());
    }

    private static void writeStarOrb(Path out, int c1, int c2, int core) throws IOException {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            double dx = x - 7.5, dy = y - 7.5, d = Math.sqrt(dx * dx + dy * dy);
            if (d < 2.5) img.setRGB(x, y, core);
            else if (d < 5.0) img.setRGB(x, y, (x + y) % 2 == 0 ? c1 : c2);
            else if (d < 6.8 || (Math.abs(dx) < 1.2 && d < 7.8) || (Math.abs(dy) < 1.2 && d < 7.8)) img.setRGB(x, y, c1);
        }
        ImageIO.write(img, "PNG", out.toFile());
    }

    private static void writeGemIcon(Path out, int outer, int inner) throws IOException {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            double manh = Math.abs(x - 7.5) + Math.abs(y - 7.5);
            if (manh < 3.5) img.setRGB(x, y, inner);
            else if (manh < 6.5) img.setRGB(x, y, outer);
        }
        ImageIO.write(img, "PNG", out.toFile());
    }

    private static void writeBookIcon(Path out, int cover, int emblem) throws IOException {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(cover, true)); g.fillRect(3, 2, 10, 12);
        g.setColor(new Color(0xFFF4E8D4, true)); g.fillRect(4, 12, 8, 2);
        g.setColor(new Color(emblem, true)); g.fillRect(6, 5, 4, 4);
        g.dispose();
        ImageIO.write(img, "PNG", out.toFile());
    }

    private static void writeCrownIcon(Path out) throws IOException {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(0xFFFFD740, true));
        g.fillRect(2, 9, 12, 4); g.fillRect(2, 5, 2, 4); g.fillRect(7, 3, 2, 6); g.fillRect(12, 5, 2, 4);
        g.setColor(new Color(0xFF48D8FF, true)); g.fillRect(7, 10, 2, 2);
        g.dispose();
        ImageIO.write(img, "PNG", out.toFile());
    }

    private static void writeBannerIcon(Path out, int bg, int trim) throws IOException {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(0xFFFFD740, true)); g.fillRect(2, 1, 12, 2);
        g.setColor(new Color(bg, true)); g.fillRect(3, 3, 10, 10); g.fillRect(4, 13, 8, 1); g.fillRect(6, 14, 4, 1);
        g.setColor(new Color(trim, true)); g.fillRect(7, 5, 2, 6); g.fillRect(5, 7, 6, 2);
        g.dispose();
        ImageIO.write(img, "PNG", out.toFile());
    }

    private static void fill(Graphics2D g, int x, int y, int w, int h, int argb) { g.setColor(new Color(argb, true)); g.fillRect(x, y, w, h); }
    private static void px(BufferedImage img, int x, int y, int argb) { if (x >= 0 && x < img.getWidth() && y >= 0 && y < img.getHeight()) img.setRGB(x, y, argb); }
    private static int darken(int argb, double f) {
        return 0xFF000000 | (clamp((int) (((argb >> 16) & 0xFF) * f)) << 16)
                | (clamp((int) (((argb >> 8) & 0xFF) * f)) << 8)
                | clamp((int) ((argb & 0xFF) * f));
    }
    private static int brighten(int argb, double f) { return darken(argb, f); }
    private static int blend(int c1, int c2, double t) {
        int r = (int) (((c1 >> 16) & 0xFF) * (1 - t) + ((c2 >> 16) & 0xFF) * t);
        int g = (int) (((c1 >> 8) & 0xFF) * (1 - t) + ((c2 >> 8) & 0xFF) * t);
        int b = (int) ((c1 & 0xFF) * (1 - t) + (c2 & 0xFF) * t);
        return 0xFF000000 | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
    }
    private static int clamp(int v) { return Math.max(0, Math.min(255, v)); }
    private static int elementColor(String el) {
        return switch (el.toLowerCase(Locale.ROOT)) {
            case "pyro" -> PYRO; case "hydro" -> HYDRO; case "cryo" -> CRYO;
            case "electro" -> ELECTRO; case "anemo" -> ANEMO; case "geo" -> GEO;
            case "dendro" -> DENDRO; default -> 0xFFFFFFFF;
        };
    }
}
