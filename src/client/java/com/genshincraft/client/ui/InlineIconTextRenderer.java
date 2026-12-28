package com.genshincraft.client.ui;

import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.artifact.ArtifactSlot;
import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.economy.MinecraftProgressionMaterials;
import com.genshincraft.element.Element;
import com.genshincraft.item.ModItems;
import com.genshincraft.weapon.WeaponDef;
import com.genshincraft.weapon.WeaponRegistry;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Renders crisp inline Minecraft ItemStack & official Genshin UI/texture icons directly beside EVERY
 * item or material mentioned in menus, action-bar overlay notifications, and system notification toasts!
 */
public final class InlineIconTextRenderer {
    private record IconRef(Item item, Identifier texture) {
        static IconRef ofItem(Item item) { return new IconRef(item, null); }
        static IconRef ofTex(Identifier tex) { return new IconRef(null, tex); }
    }

    private record Rule(String lowerPhrase, IconRef icon) {}

    private record Segment(String text, IconRef iconBefore) {}

    private static final class ToastEntry {
        final String text;
        final int rgb;
        final long createdMs;

        ToastEntry(String text, int rgb, long createdMs) {
            this.text = text;
            this.rgb = rgb;
            this.createdMs = createdMs;
        }
    }

    private static List<Rule> RULES;
    private static final Deque<ToastEntry> SYSTEM_TOASTS = new ArrayDeque<>();
    private static final long TOAST_LIFETIME_MS = 4800L;

    private InlineIconTextRenderer() {}

    private static List<Rule> rules() {
        if (RULES != null) return RULES;
        List<Rule> list = new ArrayList<>();

        // 1. All 28 official 4-tier Genshin Ascension Gems (Element + Tier singular/plural!)
        for (Element el : Element.sevenElements()) {
            String elName = el.displayName().toLowerCase(Locale.ROOT);
            for (int t = 0; t < 4; t++) {
                Identifier tex = CharacterSkinManager.getElementGemIcon(el, t);
                IconRef ref = IconRef.ofTex(tex);
                String sing = MinecraftProgressionMaterials.gemTierName(t).toLowerCase(Locale.ROOT);
                String plur = MinecraftProgressionMaterials.gemTierPlural(t).toLowerCase(Locale.ROOT);
                list.add(new Rule(elName + " " + plur, ref));
                list.add(new Rule(elName + " " + sing, ref));
            }
            list.add(new Rule(elName + " ascension gem", IconRef.ofTex(CharacterSkinManager.getElementGemIcon(el, 3))));
            list.add(new Rule(elName + " ascension gems", IconRef.ofTex(CharacterSkinManager.getElementGemIcon(el, 3))));
        }

        // Generic gem tier words (fallback when element isn't directly adjacent)
        list.add(new Rule("elemental gems", IconRef.ofItem(ModItems.ELEMENTAL_GEM_BUNDLE)));
        list.add(new Rule("elemental grains/shards", IconRef.ofItem(ModItems.ELEMENTAL_GEM_BUNDLE)));
        list.add(new Rule("gems", IconRef.ofItem(ModItems.ELEMENTAL_GEM_BUNDLE)));
        list.add(new Rule("gemstone", IconRef.ofItem(ModItems.ELEMENTAL_GEM_BUNDLE)));
        list.add(new Rule("shards", IconRef.ofTex(CharacterSkinManager.getElementGemIcon(Element.HYDRO, 1))));
        list.add(new Rule("grains", IconRef.ofTex(CharacterSkinManager.getElementGemIcon(Element.HYDRO, 0))));
        list.add(new Rule("stones", IconRef.ofTex(CharacterSkinManager.getElementGemIcon(Element.HYDRO, 2))));

        // 2. Genshin currencies, Powder, Fates, Books, Crowns, Billets & Shields
        IconRef azoth = IconRef.ofTex(CharacterSkinManager.DUST_OF_AZOTH_ICON);
        list.add(new Rule("dust of azoth powder", azoth));
        list.add(new Rule("dust of azoth", azoth));
        list.add(new Rule("powder", azoth));

        list.add(new Rule("mora", IconRef.ofTex(CharacterSkinManager.MORA_ICON)));
        list.add(new Rule("intertwined fates", IconRef.ofTex(CharacterSkinManager.FATE_ICON)));
        list.add(new Rule("intertwined fate", IconRef.ofTex(CharacterSkinManager.FATE_ICON)));
        list.add(new Rule("fates", IconRef.ofTex(CharacterSkinManager.FATE_ICON)));
        list.add(new Rule("fate", IconRef.ofTex(CharacterSkinManager.FATE_ICON)));
        list.add(new Rule("masterless starglitter", IconRef.ofTex(CharacterSkinManager.STARGLITTER_ICON)));
        list.add(new Rule("starglitter", IconRef.ofTex(CharacterSkinManager.STARGLITTER_ICON)));
        list.add(new Rule("glitter", IconRef.ofTex(CharacterSkinManager.STARGLITTER_ICON)));
        list.add(new Rule("masterless stardust", IconRef.ofTex(CharacterSkinManager.STARDUST_ICON)));
        list.add(new Rule("stardust", IconRef.ofTex(CharacterSkinManager.STARDUST_ICON)));
        list.add(new Rule("talent books", IconRef.ofTex(CharacterSkinManager.TALENT_BOOK_ICON)));
        list.add(new Rule("talent book", IconRef.ofTex(CharacterSkinManager.TALENT_BOOK_ICON)));
        list.add(new Rule("crown of insight", IconRef.ofItem(ModItems.CROWN_OF_INSIGHT)));
        list.add(new Rule("weapon ore", IconRef.ofItem(ModItems.WEAPON_ORE)));
        list.add(new Rule("mystic enhancement ore", IconRef.ofItem(ModItems.WEAPON_ORE)));
        list.add(new Rule("artifact essence", IconRef.ofItem(ModItems.ARTIFACT_ESSENCE)));
        list.add(new Rule("sanctifying unction", IconRef.ofItem(ModItems.ARTIFACT_ESSENCE)));
        list.add(new Rule("domain seal", IconRef.ofItem(ModItems.DOMAIN_SEAL)));
        list.add(new Rule("statue of the seven", IconRef.ofTex(CharacterSkinManager.STATUE_OF_THE_SEVEN_ICON)));
        list.add(new Rule("statue blessing", IconRef.ofTex(CharacterSkinManager.STATUE_OF_THE_SEVEN_ICON)));
        list.add(new Rule("oculi compass", IconRef.ofTex(CharacterSkinManager.OCULI_COMPASS_ICON)));
        list.add(new Rule("oculi resonance compass", IconRef.ofTex(CharacterSkinManager.OCULI_COMPASS_ICON)));
        for (Element el : Element.sevenElements()) {
            String ocName = com.genshincraft.progression.TravelerOculiProgression.oculusName(el).toLowerCase(Locale.ROOT);
            list.add(new Rule(ocName, IconRef.ofTex(CharacterSkinManager.getOculusIcon(el))));
        }

        // Prototype Billets
        list.add(new Rule("prototype sword billet", IconRef.ofItem(ModItems.SWORD_BILLET)));
        list.add(new Rule("sword billet", IconRef.ofItem(ModItems.SWORD_BILLET)));
        list.add(new Rule("prototype claymore billet", IconRef.ofItem(ModItems.CLAYMORE_BILLET)));
        list.add(new Rule("claymore billet", IconRef.ofItem(ModItems.CLAYMORE_BILLET)));
        list.add(new Rule("prototype polearm billet", IconRef.ofItem(ModItems.POLEARM_BILLET)));
        list.add(new Rule("polearm billet", IconRef.ofItem(ModItems.POLEARM_BILLET)));
        list.add(new Rule("prototype bow billet", IconRef.ofItem(ModItems.BOW_BILLET)));
        list.add(new Rule("bow billet", IconRef.ofItem(ModItems.BOW_BILLET)));
        list.add(new Rule("prototype catalyst billet", IconRef.ofItem(ModItems.CATALYST_BILLET)));
        list.add(new Rule("catalyst billet", IconRef.ofItem(ModItems.CATALYST_BILLET)));
        list.add(new Rule("billet", IconRef.ofItem(ModItems.NORTHLANDER_BILLET)));

        // Elemental Shields
        list.add(new Rule("cryo shield", IconRef.ofItem(ModItems.CRYO_SHIELD)));
        list.add(new Rule("pyro shield", IconRef.ofItem(ModItems.PYRO_SHIELD)));
        list.add(new Rule("hydro shield", IconRef.ofItem(ModItems.HYDRO_SHIELD)));
        list.add(new Rule("geo shield", IconRef.ofItem(ModItems.GEO_SHIELD)));
        list.add(new Rule("electro shield", IconRef.ofItem(ModItems.ELECTRO_SHIELD)));
        list.add(new Rule("anemo shield", IconRef.ofItem(ModItems.ANEMO_SHIELD)));
        list.add(new Rule("abyssal shield", IconRef.ofItem(ModItems.ABYSSAL_SHIELD)));
        list.add(new Rule("photo shield", IconRef.ofItem(ModItems.PHOTO_SHIELD)));

        // 3. Vanilla Minecraft Progression Materials & Crafting Ingredients
        addItemAliases(list, Items.QUARTZ, "nether quartz", "quartz");
        addItemAliases(list, Items.LAPIS_BLOCK, "lapis lazuli blocks", "lapis lazuli block", "lapis blk", "lapis");
        addItemAliases(list, Items.GOLD_NUGGET, "gold nuggets", "gold nugget");
        addItemAliases(list, Items.COPPER_NUGGET, "copper nuggets", "copper nugget");
        addItemAliases(list, Items.COPPER_INGOT, "copper ingots", "copper ingot");
        addItemAliases(list, Items.IRON_INGOT, "iron ingots", "iron ingot");
        addItemAliases(list, Items.GOLD_INGOT, "gold ingots", "gold ingot");
        addItemAliases(list, Items.DIAMOND, "diamonds", "diamond");
        addItemAliases(list, Items.IRON_BLOCK, "iron blocks", "iron block");
        addItemAliases(list, Items.COAL_BLOCK, "coal blocks", "coal block");
        addItemAliases(list, Items.REDSTONE, "redstone dust", "redstone");
        addItemAliases(list, Items.GLOWSTONE_DUST, "glowstone dust", "glowstone");
        addItemAliases(list, Items.AMETHYST_SHARD, "amethyst shards", "amethyst shard", "amethyst");
        addItemAliases(list, Items.DRAGON_HEAD, "ender dragon head", "dragon head");
        addItemAliases(list, Items.NETHER_STAR, "nether stars", "nether star");
        addItemAliases(list, Items.BED.red(), "bed");

        // 4. Monster Drops
        addItemAliases(list, Items.BLAZE_POWDER, "blaze powder");
        addItemAliases(list, Items.SLIME_BALL, "slimeballs", "slimeball");
        addItemAliases(list, Items.BONE, "bones", "bone");
        addItemAliases(list, Items.GUNPOWDER, "gunpowder");
        addItemAliases(list, Items.STRING, "string");
        addItemAliases(list, Items.ROTTEN_FLESH, "rotten flesh");
        addItemAliases(list, Items.SPIDER_EYE, "spider eyes", "spider eye");

        // 5. All 26 Local Specialties
        addItemAliases(list, Items.DANDELION, "dandelion");
        addItemAliases(list, Items.POPPY, "poppy");
        addItemAliases(list, Items.BLUE_ORCHID, "blue orchid");
        addItemAliases(list, Items.ALLIUM, "allium");
        addItemAliases(list, Items.AZURE_BLUET, "azure bluet");
        addItemAliases(list, Items.RED_TULIP, "red tulip");
        addItemAliases(list, Items.ORANGE_TULIP, "orange tulip");
        addItemAliases(list, Items.WHITE_TULIP, "white tulip");
        addItemAliases(list, Items.PINK_TULIP, "pink tulip");
        addItemAliases(list, Items.OXEYE_DAISY, "oxeye daisy");
        addItemAliases(list, Items.CORNFLOWER, "cornflower");
        addItemAliases(list, Items.LILY_OF_THE_VALLEY, "lily of the valley");
        addItemAliases(list, Items.SUNFLOWER, "sunflower");
        addItemAliases(list, Items.LILAC, "lilac");
        addItemAliases(list, Items.ROSE_BUSH, "rose bush");
        addItemAliases(list, Items.PEONY, "peony");
        addItemAliases(list, Items.PINK_PETALS, "pink petals");
        addItemAliases(list, Items.RED_MUSHROOM, "red mushroom");
        addItemAliases(list, Items.BROWN_MUSHROOM, "brown mushroom");
        addItemAliases(list, Items.LILY_PAD, "lily pad");
        addItemAliases(list, Items.CRIMSON_FUNGUS, "crimson fungus");
        addItemAliases(list, Items.WARPED_FUNGUS, "warped fungus");
        addItemAliases(list, Items.NETHER_SPROUTS, "nether sprouts");
        addItemAliases(list, Items.GLOW_BERRIES, "glow berries");
        addItemAliases(list, Items.SWEET_BERRIES, "sweet berries");
        addItemAliases(list, Items.SEA_PICKLE, "sea pickle");

        // 6. All 42 Artifact Sets (official Flower piece icon)
        for (ArtifactSet set : ArtifactSet.values()) {
            list.add(new Rule(set.displayName().toLowerCase(Locale.ROOT),
                    IconRef.ofTex(CharacterSkinManager.getArtifactIcon(set, ArtifactSlot.FLOWER))));
        }

        // 7. All Weapons (official Weapon icon)
        for (WeaponDef w : WeaponRegistry.all()) {
            String dn = w.displayName().toLowerCase(Locale.ROOT);
            if (dn.length() >= 5) {
                list.add(new Rule(dn, IconRef.ofTex(CharacterSkinManager.getWeaponIcon(w.id()))));
            }
        }

        // Longest phrase first so multi-word names ALWAYS win over shorter substrings!
        list.sort(Comparator.comparingInt((Rule r) -> r.lowerPhrase.length()).reversed());
        RULES = list;
        return RULES;
    }

    private static void addItemAliases(List<Rule> list, Item item, String... phrases) {
        IconRef ref = IconRef.ofItem(item);
        for (String p : phrases) {
            list.add(new Rule(p, ref));
        }
    }

    public static boolean hasAnyIcon(String text) {
        if (text == null || text.isEmpty()) return false;
        List<Segment> segs = tokenize(text);
        for (Segment s : segs) {
            if (s.iconBefore != null) return true;
        }
        return false;
    }

    private static List<Segment> tokenize(String text) {
        List<Segment> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        String lower = text.toLowerCase(Locale.ROOT);
        int len = text.length();
        List<Rule> allRules = rules();

        int pos = 0;
        int plainStart = 0;
        while (pos < len) {
            Rule matched = null;
            // Only start a match at a word boundary
            if (pos == 0 || !isWordChar(lower.charAt(pos - 1))) {
                for (Rule r : allRules) {
                    String p = r.lowerPhrase;
                    int pl = p.length();
                    if (pos + pl <= len && lower.regionMatches(pos, p, 0, pl)) {
                        int end = pos + pl;
                        if (end == len || !isWordChar(lower.charAt(end))) {
                            matched = r;
                            break;
                        }
                    }
                }
            }
            if (matched != null) {
                if (pos > plainStart) {
                    out.add(new Segment(text.substring(plainStart, pos), null));
                }
                int end = pos + matched.lowerPhrase.length();
                out.add(new Segment(text.substring(pos, end), matched.icon));
                pos = end;
                plainStart = end;
            } else {
                pos++;
            }
        }
        if (plainStart < len) {
            out.add(new Segment(text.substring(plainStart), null));
        }
        return out;
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c);
    }

    public static int measureWidth(Font font, String text, int iconSize) {
        if (text == null || text.isEmpty()) return 0;
        int w = 0;
        for (Segment seg : tokenize(text)) {
            if (seg.iconBefore != null) {
                w += iconSize + 2;
            }
            w += font.width(seg.text);
        }
        return w;
    }

    /**
     * Draws {@code text} with crisp inline item/material icons, cleanly scaling down if needed so
     * 100% of the text fits within {@code maxPx} with ZERO "..." truncation!
     * Returns the final X position after drawing.
     */
    public static int draw(GuiGraphicsExtractor g, Font font, String text, int x, int y,
                           int maxPx, int color, boolean shadow, int iconSize) {
        if (text == null || text.isEmpty() || maxPx <= 0) return x;
        List<Segment> segs = tokenize(text);
        int totalW = 0;
        for (Segment seg : segs) {
            if (seg.iconBefore != null) totalW += iconSize + 2;
            totalW += font.width(seg.text);
        }
        float scale = MenuTextRenderer.computeFitScale(totalW, maxPx);
        if (scale >= 0.999f) {
            int curX = x;
            for (Segment seg : segs) {
                if (seg.iconBefore != null) {
                    drawIcon(g, seg.iconBefore, curX, y - 1, iconSize);
                    curX += iconSize + 2;
                }
                g.text(font, seg.text, curX, y, color, shadow);
                curX += font.width(seg.text);
            }
            return curX;
        }
        float yOff = (8.0f - 8.0f * scale) * 0.5f;
        g.pose().pushMatrix();
        g.pose().translate(x, y + yOff);
        g.pose().scale(scale, scale);
        int curX = 0;
        for (Segment seg : segs) {
            if (seg.iconBefore != null) {
                drawIcon(g, seg.iconBefore, curX, -1, iconSize);
                curX += iconSize + 2;
            }
            g.text(font, seg.text, curX, 0, color, shadow);
            curX += font.width(seg.text);
        }
        g.pose().popMatrix();
        return x + Math.min(maxPx, Math.round(curX * scale));
    }

    /**
     * Renders a sleek centered translucent Genshin notification pill with inline item icons!
     */
    public static void drawCenteredPill(GuiGraphicsExtractor g, Font font, Component component,
                                        int centerX, int y, int maxW, float alpha) {
        if (component == null || alpha <= 0.04f) return;
        String text = component.getString();
        if (text.isEmpty()) return;
        TextColor tc = component.getStyle().getColor();
        int rgb = tc != null ? (tc.getValue() & 0xFFFFFF) : 0xFFFFFF;
        drawCenteredPill(g, font, text, centerX, y, maxW, rgb, alpha);
    }

    public static void drawCenteredPill(GuiGraphicsExtractor g, Font font, String text,
                                        int centerX, int y, int maxW, int rgb, float alpha) {
        if (text == null || text.isEmpty() || alpha <= 0.04f) return;
        int iconSize = 10;
        int innerMax = Math.max(40, maxW - 14);
        int contentW = Math.min(innerMax, measureWidth(font, text, iconSize));
        int pillW = contentW + 14;
        int px = centerX - pillW / 2;
        int aByte = Math.max(12, Math.min(255, Math.round(alpha * 255.0f)));
        int bgAlpha = Math.max(8, Math.min(220, Math.round(alpha * 210.0f)));
        int borderAlpha = Math.max(12, Math.min(240, Math.round(alpha * 200.0f)));

        g.fill(px, y - 3, px + pillW, y + 11, (bgAlpha << 24) | 0x101420);
        g.outline(px, y - 3, pillW, 14, (borderAlpha << 24) | (rgb & 0xFFFFFF));
        draw(g, font, text, px + 7, y, innerMax, (aByte << 24) | (rgb & 0xFFFFFF), true, iconSize);
    }

    /** Queues a Genshin system/chat notification into the top-center inline-icon toast feed! */
    public static void pushSystemToast(Component message) {
        if (message == null) return;
        String text = message.getString();
        if (text.isEmpty()) return;
        // Only mirror Genshin notifications that mention items/rewards (avoid mirroring ordinary player chat)
        boolean isGenshin = text.contains("★") || text.contains("✦") || text.contains("⚔")
                || text.contains("✖") || text.startsWith("+");
        if (!isGenshin || !hasAnyIcon(text)) return;

        TextColor tc = message.getStyle().getColor();
        int rgb = tc != null ? (tc.getValue() & 0xFFFFFF) : 0xFFD966;
        long now = System.currentTimeMillis();
        synchronized (SYSTEM_TOASTS) {
            // Avoid identical duplicate spam within 500ms
            ToastEntry last = SYSTEM_TOASTS.peekLast();
            if (last != null && last.text.equals(text) && (now - last.createdMs) < 500L) return;
            SYSTEM_TOASTS.addLast(new ToastEntry(text, rgb, now));
            while (SYSTEM_TOASTS.size() > 3) {
                SYSTEM_TOASTS.removeFirst();
            }
        }
    }

    public static void renderSystemToasts(GuiGraphicsExtractor g, Font font) {
        long now = System.currentTimeMillis();
        List<ToastEntry> snapshot;
        synchronized (SYSTEM_TOASTS) {
            while (!SYSTEM_TOASTS.isEmpty() && (now - SYSTEM_TOASTS.peekFirst().createdMs) >= TOAST_LIFETIME_MS) {
                SYSTEM_TOASTS.removeFirst();
            }
            if (SYSTEM_TOASTS.isEmpty()) return;
            snapshot = new ArrayList<>(SYSTEM_TOASTS);
        }
        int centerX = g.guiWidth() / 2;
        int maxW = Math.min(360, g.guiWidth() - 24);
        int baseY = 22;
        for (int i = 0; i < snapshot.size(); i++) {
            ToastEntry entry = snapshot.get(i);
            long elapsed = now - entry.createdMs;
            float alpha = elapsed > (TOAST_LIFETIME_MS - 800L)
                    ? Math.max(0.0f, (TOAST_LIFETIME_MS - elapsed) / 800.0f)
                    : 1.0f;
            drawCenteredPill(g, font, entry.text, centerX, baseY + i * 16, maxW, entry.rgb, alpha);
        }
    }

    private static void drawIcon(GuiGraphicsExtractor g, IconRef ref, int x, int y, int size) {
        if (ref.texture != null) {
            g.blit(GuiPipeline.TEXTURED, ref.texture, x, y, 0f, 0f, size, size, size, size);
        } else if (ref.item != null) {
            g.pose().pushMatrix();
            g.pose().translate(x, y);
            float sc = size / 16.0f;
            g.pose().scale(sc, sc);
            g.fakeItem(new ItemStack(ref.item), 0, 0);
            g.pose().popMatrix();
        }
    }

    /**
     * Draws the official 9×9 Artifact Set Flower icon directly inside Minecraft's chat line
     * whenever an Artifact Tree sprouting/awakening announcement is rendered in chat!
     */
    public static void drawChatLineArtifactIcon(GuiGraphicsExtractor g, net.minecraft.util.FormattedCharSequence line, int y, float alpha) {
        if (g == null || line == null || alpha <= 0.05f) return;
        StringBuilder sb = new StringBuilder(96);
        line.accept((idx, style, cp) -> {
            sb.appendCodePoint(cp);
            return true;
        });
        String raw = sb.toString();
        if (!raw.contains("Artifact Tree")) return;
        String lower = raw.toLowerCase(Locale.ROOT);
        ArtifactSet matched = null;
        int bestLen = 0;
        for (ArtifactSet set : ArtifactSet.values()) {
            String dn = set.displayName().toLowerCase(Locale.ROOT);
            if (dn.length() > bestLen && lower.contains(dn)) {
                matched = set;
                bestLen = dn.length();
            }
        }
        if (matched == null) return;
        Identifier tex = CharacterSkinManager.getArtifactIcon(matched, ArtifactSlot.FLOWER);
        if (tex != null) {
            g.blit(GuiPipeline.TEXTURED, tex, 1, y - 1, 0f, 0f, 9, 9, 9, 9);
        }
    }
}
