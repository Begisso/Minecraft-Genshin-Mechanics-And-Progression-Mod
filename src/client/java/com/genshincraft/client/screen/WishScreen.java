package com.genshincraft.client.screen;

import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import com.genshincraft.gacha.BannerDef;
import com.genshincraft.gacha.BannerRegistry;
import com.genshincraft.gacha.PityState;
import com.genshincraft.item.ModItems;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.network.GenshinServerHandler;
import com.genshincraft.weapon.WeaponRegistry;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Razor-sharp (zero blur!) Genshin Wishing Screen for Minecraft 26.4.1:
 * - Individual 5-star Character Event Banners + duplicate editions (#1, #2...) with DIFFERENT 3x 4-star rate-ups!
 * - Shared per-player pity across ALL banners!
 */
public class WishScreen extends Screen {
    private static final int BANNERS_PER_PAGE = 8;

    private String selectedBannerId;
    private int targetWeaponIndex = 0;
    private int bannerPage = 0;
    private int filterIdx = 0;

    public WishScreen(String initialBannerId) {
        super(Component.literal("GenshinCraft — Wish"));
        this.selectedBannerId = initialBannerId == null ? "" : initialBannerId;
    }

    @Override
    protected void init() {
        populateWidgets();
    }

    public void refreshAfterSync() {
        clearWidgets();
        populateWidgets();
    }

    private String currentWeaponTargetId(BannerDef banner) {
        List<String> pool = banner.featuredFiveStars();
        if (pool.isEmpty()) return "";
        return pool.get(Math.floorMod(targetWeaponIndex, pool.size()));
    }

    private List<String> filteredBanners(PlayerGenshinData data) {
        List<String> out = new ArrayList<>();
        Element[] seven = Element.sevenElements();
        for (String bid : data.unlockedBanners) {
            BannerDef b = BannerRegistry.get(bid);
            if (filterIdx == 0) {
                out.add(bid);
            } else if (filterIdx == 8) {
                if (b.kind() != BannerDef.BannerKind.CHARACTER_EVENT) out.add(bid);
            } else {
                Element wanted = seven[(filterIdx - 1) % seven.length];
                if (b.kind() == BannerDef.BannerKind.CHARACTER_EVENT && !b.featuredFiveStars().isEmpty()) {
                    if (CharacterRegistry.get(b.featuredFiveStars().get(0)).element() == wanted) {
                        out.add(bid);
                    }
                }
            }
        }
        return out;
    }

    private Map<String, Integer> computeEditionNumbers(PlayerGenshinData data) {
        Map<String, Integer> totals = new HashMap<>();
        for (String bid : data.unlockedBanners) {
            String cid = BannerRegistry.featuredCharacterId(bid);
            if (!cid.isEmpty()) totals.merge(cid, 1, Integer::sum);
        }
        Map<String, Integer> seen = new HashMap<>();
        Map<String, Integer> editionMap = new HashMap<>();
        for (String bid : data.unlockedBanners) {
            String cid = BannerRegistry.featuredCharacterId(bid);
            if (!cid.isEmpty() && totals.getOrDefault(cid, 0) > 1) {
                int num = seen.merge(cid, 1, Integer::sum);
                editionMap.put(bid, num);
            }
        }
        return editionMap;
    }

    private String filterLabel() {
        if (filterIdx == 0) return "Filter: ALL";
        if (filterIdx == 8) return "Filter: Std/Wep";
        return "El: " + Element.sevenElements()[(filterIdx - 1) % 7].displayName();
    }

    private void populateWidgets() {
        PlayerGenshinData data = ClientGenshinState.playerData;
        if (data == null) return;

        int panelW = Math.min(436, this.width - 16);
        int panelH = Math.min(250, this.height - 16);
        int left = (this.width - panelW) / 2;
        int top = (this.height - panelH) / 2;

        addRenderableWidget(Button.builder(Component.literal(filterLabel()), b -> {
            filterIdx = (filterIdx + 1) % 9;
            bannerPage = 0;
            refreshAfterSync();
        }).bounds(left + 6, top + 18, 110, 16).build());

        List<String> visible = filteredBanners(data);
        if (selectedBannerId.isEmpty() || !data.unlockedBanners.contains(selectedBannerId)) {
            if (!visible.isEmpty()) selectedBannerId = visible.get(0);
            else if (!data.unlockedBanners.isEmpty()) selectedBannerId = data.unlockedBanners.iterator().next();
            else selectedBannerId = "";
        }

        int totalPages = Math.max(1, (visible.size() + BANNERS_PER_PAGE - 1) / BANNERS_PER_PAGE);
        bannerPage = Math.max(0, Math.min(bannerPage, totalPages - 1));
        int startIdx = bannerPage * BANNERS_PER_PAGE;
        Map<String, Integer> editions = computeEditionNumbers(data);

        for (int i = 0; i < BANNERS_PER_PAGE && (startIdx + i) < visible.size(); i++) {
            String bid = visible.get(startIdx + i);
            BannerDef bDef = BannerRegistry.get(bid);
            String label;
            if (bDef.kind() == BannerDef.BannerKind.CHARACTER_EVENT && !bDef.featuredFiveStars().isEmpty()) {
                CharacterDef cDef = CharacterRegistry.get(bDef.featuredFiveStars().get(0));
                Integer ed = editions.get(bid);
                String suffix = ed != null ? " #" + ed : "";
                label = trim(cDef.displayName(), ed != null ? 9 : 12) + suffix;
            } else if (bDef.kind() == BannerDef.BannerKind.WEAPON_EVENT) {
                label = "Weapons";
            } else {
                label = "Standard";
            }
            if (bid.equals(selectedBannerId)) label = "> " + label;
            addRenderableWidget(Button.builder(Component.literal(label), btn -> {
                selectedBannerId = bid;
                targetWeaponIndex = 0;
                refreshAfterSync();
            }).bounds(left + 24, top + 38 + i * 21, 92, 19).build());
        }

        int pageY = top + panelH - 22;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> {
            bannerPage = (bannerPage - 1 + totalPages) % totalPages;
            refreshAfterSync();
        }).bounds(left + 6, pageY, 24, 16).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> {
            bannerPage = (bannerPage + 1) % totalPages;
            refreshAfterSync();
        }).bounds(left + 92, pageY, 24, 16).build());

        int cx = left + 126;
        int btnY = top + panelH - 25;

        if (!selectedBannerId.isEmpty()) {
            BannerDef banner = BannerRegistry.get(selectedBannerId);
            String targetId = banner.kind() == BannerDef.BannerKind.WEAPON_EVENT
                    ? currentWeaponTargetId(banner)
                    : (banner.featuredFiveStars().isEmpty() ? "" : banner.featuredFiveStars().get(0));

            if (banner.kind() == BannerDef.BannerKind.WEAPON_EVENT && banner.featuredFiveStars().size() > 1) {
                addRenderableWidget(Button.builder(Component.literal("< Prev 5★"), b -> {
                    targetWeaponIndex = Math.floorMod(targetWeaponIndex - 1, banner.featuredFiveStars().size());
                    refreshAfterSync();
                }).bounds(cx + 4, top + 74, 62, 16).build());

                addRenderableWidget(Button.builder(Component.literal("Next 5★ >"), b -> {
                    targetWeaponIndex = Math.floorMod(targetWeaponIndex + 1, banner.featuredFiveStars().size());
                    refreshAfterSync();
                }).bounds(left + panelW - 70, top + 74, 62, 16).build());
            }

            addRenderableWidget(Button.builder(Component.literal("★ Wish ×1"), b ->
                    ClientPlayNetworking.send(new GenshinNetworking.PerformWishPayload(selectedBannerId, targetId, 1))
            ).bounds(cx + 156, btnY, 72, 19).build());

            addRenderableWidget(Button.builder(Component.literal("★ Wish ×10"), b ->
                    ClientPlayNetworking.send(new GenshinNetworking.PerformWishPayload(selectedBannerId, targetId, 10))
            ).bounds(cx + 231, btnY, 73, 19).build());
        }

        addRenderableWidget(Button.builder(Component.literal("5 Glit -> 1 Fate"), b ->
                ClientPlayNetworking.send(new GenshinNetworking.CharacterActionPayload("BUY_FATE_STARGLITTER", "", "", 1))
        ).bounds(cx, btnY, 86, 19).build());

        addRenderableWidget(Button.builder(Component.literal("Characters"), b -> {
            if (this.minecraft != null) this.minecraft.gui.setScreen(new CharacterMenuScreen());
        }).bounds(cx + 89, btnY, 64, 19).build());
    }

    @Override
    protected void extractBlurredBackground(GuiGraphicsExtractor g) {
        // Zero Gaussian menu blur!
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        // Drawn manually before panel so super.extractRenderState only renders buttons crisply on top!
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        g.fill(0, 0, this.width, this.height, 0xAA0A0D16);

        PlayerGenshinData data = ClientGenshinState.playerData;
        if (data == null) {
            super.extractRenderState(g);
            return;
        }

        int panelW = Math.min(436, this.width - 16);
        int panelH = Math.min(250, this.height - 16);
        int left = (this.width - panelW) / 2;
        int top = (this.height - panelH) / 2;
        int cx = left + 126;
        int rightW = panelW - 132;

        int borderCol = selectedBannerId.isEmpty() ? 0xFF6B8BFF : BannerRegistry.get(selectedBannerId).themeColor();
        g.fill(left, top, left + panelW, top + panelH, 0xF2121626);
        g.outline(left, top, panelW, panelH, borderCol);
        g.fill(left + 120, top, left + 121, top + panelH, 0x55FFFFFF);

        g.text(font, "Banners (" + data.unlockedBanners.size() + ")", left + 8, top + 6, 0xFFFFD966, true);
        List<String> visible = filteredBanners(data);
        int totalPages = Math.max(1, (visible.size() + BANNERS_PER_PAGE - 1) / BANNERS_PER_PAGE);
        String pageStr = (bannerPage + 1) + "/" + totalPages;
        g.text(font, pageStr, left + 61 - font.width(pageStr) / 2, top + panelH - 18, 0xFFCCCCCC, false);

        int startIdx = bannerPage * BANNERS_PER_PAGE;
        for (int i = 0; i < BANNERS_PER_PAGE && (startIdx + i) < visible.size(); i++) {
            String bid = visible.get(startIdx + i);
            BannerDef bDef = BannerRegistry.get(bid);
            int iconY = top + 39 + i * 21;
            if (bDef.kind() == BannerDef.BannerKind.CHARACTER_EVENT && !bDef.featuredFiveStars().isEmpty()) {
                String cid = bDef.featuredFiveStars().get(0);
                Identifier portrait = CharacterSkinManager.getPortraitForCharacter(cid);
                g.blit(GuiPipeline.TEXTURED, portrait, left + 6, iconY, 0f, 0f, 16, 16, 16, 16);
                if (bid.equals(selectedBannerId)) {
                    g.outline(left + 5, iconY - 1, 18, 18, 0xFFFFD740);
                }
            } else if (bDef.kind() == BannerDef.BannerKind.WEAPON_EVENT) {
                String wid = bDef.featuredFiveStars().isEmpty() ? "wolfs_gravestone" : bDef.featuredFiveStars().get(0);
                g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getWeaponIcon(wid), left + 6, iconY, 0f, 0f, 16, 16, 16, 16);
            } else {
                g.fill(left + 6, iconY, left + 22, iconY + 16, 0xCC2A3C6E);
                g.outline(left + 6, iconY, 16, 16, 0xFF6B8BFF);
                g.text(font, "★", left + 11, iconY + 4, 0xFFFFD740, false);
            }
        }

        int fates = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), ModItems.INTERTWINED_FATE) : 0;

        if (selectedBannerId.isEmpty()) {
            g.text(font, "No Wish Banners Discovered Yet!", cx + 6, top + 14, 0xFFFFD740, true);
            g.text(font, "Find individual 5★ Character Banners in chests:", cx + 6, top + 28, 0xFFCCCCCC, false);
            g.text(font, "• Villages/Dungeons -> Mondstadt 5★ Banners", cx + 6, top + 44, 0xFF64E2B7, false);
            g.text(font, "• Mineshafts/Strongholds -> Liyue 5★ Banners", cx + 6, top + 56, 0xFFF3BA44, false);
            g.text(font, "• Shipwrecks/Portals -> Inazuma 5★ Banners", cx + 6, top + 68, 0xFFB86BFF, false);
            g.text(font, "• Temples/Pyramids/Mansions -> Sumeru 5★", cx + 6, top + 80, 0xFF9BE043, false);
            g.text(font, "• Treasure/Ruins/Trials -> Fontaine 5★", cx + 6, top + 92, 0xFF39B5FF, false);
            g.text(font, "• Nether/Bastions/Ancient Cities -> Natlan 5★", cx + 6, top + 104, 0xFFFF6830, false);
            g.text(font, "• Snowy Villages/Igloos/Ice Boxes -> Snezhnaya 5★", cx + 6, top + 116, 0xFF9BE8FF, false);
            g.text(font, "Duplicate character banners roll DIFFERENT 4★ trios!", cx + 6, top + 136, 0xFFD499FF, true);
            g.text(font, "Pity is SHARED across ALL banners (per player)!", cx + 6, top + 150, 0xFF99FFCC, true);
            g.text(font, "Craft Fates: 5 Diamonds in a '+' cross!", cx + 6, top + 164, 0xFF70D6FF, true);
        } else {
            BannerDef banner = BannerRegistry.get(selectedBannerId);
            PityState.PoolPity pool = data.pity.forKind(banner.kind());
            int hardPity = banner.kind() == BannerDef.BannerKind.WEAPON_EVENT ? 80 : 90;
            Map<String, Integer> editions = computeEditionNumbers(data);

            g.fill(cx, top + 6, cx + rightW, top + 58, 0xCC1B2238);
            g.outline(cx, top + 6, rightW, 52, banner.themeColor());

            if (banner.kind() == BannerDef.BannerKind.CHARACTER_EVENT && !banner.featuredFiveStars().isEmpty()) {
                String charId = banner.featuredFiveStars().get(0);
                CharacterDef cDef = CharacterRegistry.get(charId);
                Identifier portrait = CharacterSkinManager.getPortraitForCharacter(charId);
                g.blit(GuiPipeline.TEXTURED, portrait, cx + 6, top + 13, 0f, 0f, 38, 38, 38, 38);
                g.outline(cx + 5, top + 12, 40, 40, cDef.element().argbColor());

                Integer ed = editions.get(selectedBannerId);
                String title = banner.displayName() + (ed != null ? "  [Edition #" + ed + "]" : "");
                g.text(font, trim(title, 37), cx + 52, top + 11, banner.themeColor() | 0xFF000000, true);
                g.text(font, "★ 5★: " + cDef.displayName() + " (" + cDef.element().displayName() + " " + cDef.weaponType().displayName() + ")",
                        cx + 52, top + 24, 0xFFFFD740, false);
                String guar = pool.fiveStarGuaranteed ? "★ GUARANTEED!" : "50/50";
                g.text(font, "Shared Pity: " + pool.fiveStarPity + "/" + hardPity + " (" + guar + ") | 4★: " + pool.fourStarPity + "/10",
                        cx + 52, top + 38, 0xFFFFE088, false);
            } else if (banner.kind() == BannerDef.BannerKind.WEAPON_EVENT) {
                String wid = currentWeaponTargetId(banner);
                g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getWeaponIcon(wid), cx + 6, top + 13, 0f, 0f, 38, 38, 38, 38);
                g.outline(cx + 5, top + 12, 40, 40, 0xFFEAC85C);
                g.text(font, banner.displayName(), cx + 52, top + 11, 0xFFEAC85C, true);
                g.text(font, "Target 5★: " + trim(WeaponRegistry.get(wid).displayName(), 28),
                        cx + 52, top + 24, 0xFFFFD740, false);
                String guar = pool.fiveStarGuaranteed ? "★ GUARANTEED!" : "75/25";
                g.text(font, "Shared Pity: " + pool.fiveStarPity + "/" + hardPity + " (" + guar + ") | 4★: " + pool.fourStarPity + "/10",
                        cx + 52, top + 38, 0xFFFFE088, false);
            } else {
                g.fill(cx + 6, top + 13, cx + 44, top + 51, 0xCC24345E);
                g.outline(cx + 5, top + 12, 40, 40, 0xFF6B8BFF);
                g.text(font, "★", cx + 21, top + 28, 0xFFFFD740, true);
                g.text(font, banner.displayName(), cx + 52, top + 11, 0xFF8AB4FF, true);
                g.text(font, "All Standard 5★ Characters & Weapons", cx + 52, top + 24, 0xFFDDDDFF, false);
                g.text(font, "Shared Pity: " + pool.fiveStarPity + "/" + hardPity + " | 4★ Pity: " + pool.fourStarPity + "/10",
                        cx + 52, top + 38, 0xFFFFE088, false);
            }

            g.fill(cx, top + 62, cx + rightW, top + 96, 0xB8181D30);
            g.outline(cx, top + 62, rightW, 34, 0x886878AA);
            if (banner.kind() == BannerDef.BannerKind.CHARACTER_EVENT) {
                g.text(font, "✦ 4★ Rate-Ups on THIS Banner (50% on 4★):", cx + 5, top + 65, 0xFFD499FF, false);
                List<String> fours = banner.featuredFourStars();
                int slotW = (rightW - 12) / 3;
                for (int i = 0; i < Math.min(3, fours.size()); i++) {
                    String fid = fours.get(i);
                    CharacterDef fDef = CharacterRegistry.get(fid);
                    int fx = cx + 4 + i * (slotW + 2);
                    int fy = top + 76;
                    g.fill(fx, fy, fx + slotW, fy + 18, 0xAA242A40);
                    g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getPortraitForCharacter(fid), fx + 1, fy + 1, 0f, 0f, 16, 16, 16, 16);
                    g.text(font, trim(fDef.displayName(), 11), fx + 20, fy + 5, fDef.element().argbColor(), false);
                }
            } else if (banner.kind() == BannerDef.BannerKind.WEAPON_EVENT) {
                String wid = currentWeaponTargetId(banner);
                int idx = Math.floorMod(targetWeaponIndex, Math.max(1, banner.featuredFiveStars().size())) + 1;
                String label = trim(WeaponRegistry.get(wid).displayName(), 22) + " (" + idx + "/" + banner.featuredFiveStars().size() + ")";
                g.text(font, "Choose Featured 5★ Signature Weapon:", cx + 5, top + 64, 0xFFEAC85C, false);
                g.text(font, label, cx + (rightW - font.width(label)) / 2, top + 78, 0xFFFFD740, true);
            } else {
                g.text(font, "Standard Pool: Diluc, Jean, Mona, Qiqi, Keqing, Tighnari, Dehya, Mizuki", cx + 5, top + 68, 0xFF99CCFF, false);
                g.text(font, "+ All 4★ Characters & 5★/4★ Weapons (Shared Per-Player Pity)", cx + 5, top + 81, 0xFFCCCCCC, false);
            }

            g.text(font,
                    "Fates: " + fates + "   |   Starglitter: " + data.pity.starglitter + "   |   Stardust: " + data.pity.stardust,
                    cx + 4, top + 100, 0xFF70D6FF, true);

            CompoundTag res = ClientGenshinState.lastWishResult;
            if (res != null && res.contains("pulls")) {
                ListTag pulls = res.getListOrEmpty("pulls");
                int gridY = top + 113;
                int cardW = (rightW - 4) / 2;
                for (int i = 0; i < Math.min(10, pulls.size()); i++) {
                    CompoundTag p = pulls.getCompoundOrEmpty(i);
                    int rarity = p.getIntOr("rarity", 3);
                    String id = p.getStringOr("id", "");
                    String name = p.getStringOr("name", "");
                    boolean isChar = p.getBooleanOr("isChar", false);
                    boolean isNew = p.getBooleanOr("isNew", false);
                    int c = p.getIntOr("c", 0);
                    int refund = p.getIntOr("refund", 0);

                    int px = cx + (i % 2) * (cardW + 4);
                    int py = gridY + (i / 2) * 19;

                    int bg = rarity == 5 ? 0xCC6E4B10 : (rarity == 4 ? 0xCC3B1E66 : 0xCC1A2B45);
                    int txtCol = rarity == 5 ? 0xFFFFD740 : (rarity == 4 ? 0xFFD499FF : 0xFF88CCFF);
                    g.fill(px, py, px + cardW, py + 17, bg);

                    Identifier icon = isChar
                            ? CharacterSkinManager.getPortraitForCharacter(id)
                            : CharacterSkinManager.getWeaponIcon(id);
                    g.blit(GuiPipeline.TEXTURED, icon, px + 2, py + 1, 0f, 0f, 15, 15, 15, 15);

                    String suffix = isChar ? (isNew ? " NEW" : (refund > 0 ? " +" + refund + "F" : " C" + c)) : "";
                    String line = rarity + "★ " + trim(name, 14) + suffix;
                    g.text(font, line, px + 20, py + 5, txtCol, false);
                }
            } else {
                g.text(font, "Rates: 5★ 0.6% (Soft Pity 74, Hard 90, 50/50) · 4★ 5.1% (Hard 10)",
                        cx + 4, top + 118, 0xFFCCCCCC, false);
                g.text(font, "Pity & 50/50 guarantee are SHARED across ALL banners",
                        cx + 4, top + 132, 0xFF99FFCC, false);
                g.text(font, "per player (Character, Weapon & Standard banners)!",
                        cx + 4, top + 143, 0xFF99FFCC, false);
                g.text(font, "Tip: Finding the same 5★ character banner again can roll a",
                        cx + 4, top + 160, 0xFFD499FF, false);
                g.text(font, "different 4★ trio — collect multiple editions & pick your best!",
                        cx + 4, top + 171, 0xFFD499FF, false);
                g.text(font, "Dupes unlock Constellations C1-C6; C6+ refunds Fates!",
                        cx + 4, top + 188, 0xFFFFE088, false);
            }
        }

        super.extractRenderState(g);
    }

    private static String trim(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
