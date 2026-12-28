package com.genshincraft.client.screen;

import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.client.sound.GenshinClientSounds;
import com.genshincraft.client.ui.ClientRecipeGridTooltip;
import com.genshincraft.sound.GenshinSounds;
import com.genshincraft.client.ui.InlineIconTextRenderer;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import com.genshincraft.gacha.BannerDef;
import com.genshincraft.gacha.BannerRegistry;
import com.genshincraft.gacha.PityState;
import com.genshincraft.item.CraftableRecipeCatalog;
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
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Razor-sharp (zero blur, pixel-fitted text, zero overlap!) Genshin Wishing Screen for Minecraft 26.4.1:
 * - Individual 5-star Character Event Banners + duplicate editions (#1, #2...) with DIFFERENT 3x 4-star rate-ups!
 * - Shared per-player pity across ALL banners!
 */
public class WishScreen extends Screen {
    private String selectedBannerId;
    private int targetWeaponIndex = 0;
    private int bannerPage = 0;
    private int filterIdx = 0;
    private boolean playedOpenSound = false;

    public WishScreen(String initialBannerId) {
        super(Component.literal("GenshinCraft — Wish"));
        this.selectedBannerId = initialBannerId == null ? "" : initialBannerId;
    }

    @Override
    protected void init() {
        if (!playedOpenSound) {
            playedOpenSound = true;
            GenshinClientSounds.playUi(GenshinSounds.UI_WISH_OPEN);
        }
        populateWidgets();
    }

    @Override
    public void onClose() {
        GenshinClientSounds.playUi(GenshinSounds.UI_WISH_CLOSE);
        super.onClose();
    }

    public void refreshAfterSync() {
        clearWidgets();
        populateWidgets();
    }

    private int panelWidth() {
        return Math.max(120, Math.min(460, this.width - 12));
    }

    private int panelHeight() {
        return Math.max(120, Math.min(256, this.height - 12));
    }

    private int bannersPerPage(int top, int panelH) {
        int pageY = top + panelH - 22;
        int listY = top + 38;
        return Math.max(4, Math.min(8, (pageY - listY - 2) / 21));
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
                if (b.kind() == BannerDef.BannerKind.WEAPON_EVENT) out.add(bid);
            } else if (filterIdx == 9) {
                if (b.kind() == BannerDef.BannerKind.STANDARD) out.add(bid);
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
            String key = editionKeyFor(bid);
            if (!key.isEmpty()) totals.merge(key, 1, Integer::sum);
        }
        Map<String, Integer> seen = new HashMap<>();
        Map<String, Integer> editionMap = new HashMap<>();
        for (String bid : data.unlockedBanners) {
            String key = editionKeyFor(bid);
            if (!key.isEmpty() && totals.getOrDefault(key, 0) > 1) {
                int num = seen.merge(key, 1, Integer::sum);
                editionMap.put(bid, num);
            }
        }
        return editionMap;
    }

    private String editionKeyFor(String bid) {
        String cid = BannerRegistry.featuredCharacterId(bid);
        if (!cid.isEmpty()) return "c:" + cid;
        String wid = BannerRegistry.featuredWeaponId(bid);
        if (!wid.isEmpty()) return "w:" + wid;
        return "";
    }

    private String filterLabel() {
        if (filterIdx == 0) return "Filter: ALL";
        if (filterIdx == 8) return "Filter: Weapons";
        if (filterIdx == 9) return "Filter: Standard";
        return "El: " + Element.sevenElements()[(filterIdx - 1) % 7].displayName();
    }

    private void populateWidgets() {
        PlayerGenshinData data = ClientGenshinState.playerData;
        if (data == null) return;

        int panelW = panelWidth();
        int panelH = panelHeight();
        int left = (this.width - panelW) / 2;
        int top = (this.height - panelH) / 2;

        addRenderableWidget(Button.builder(Component.literal(fit(filterLabel(), 106)), b -> {
            filterIdx = (filterIdx + 1) % 10;
            bannerPage = 0;
            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            refreshAfterSync();
        }).bounds(left + 6, top + 18, 114, 16).build());

        List<String> visible = filteredBanners(data);
        if (selectedBannerId.isEmpty() || !data.unlockedBanners.contains(selectedBannerId)) {
            if (!visible.isEmpty()) selectedBannerId = visible.get(0);
            else if (!data.unlockedBanners.isEmpty()) selectedBannerId = data.unlockedBanners.iterator().next();
            else selectedBannerId = "";
        }

        int perPage = bannersPerPage(top, panelH);
        int totalPages = Math.max(1, (visible.size() + perPage - 1) / perPage);
        bannerPage = Math.max(0, Math.min(bannerPage, totalPages - 1));
        int startIdx = bannerPage * perPage;
        Map<String, Integer> editions = computeEditionNumbers(data);

        for (int i = 0; i < perPage && (startIdx + i) < visible.size(); i++) {
            String bid = visible.get(startIdx + i);
            BannerDef bDef = BannerRegistry.get(bid);
            String prefix = bid.equals(selectedBannerId) ? "> " : "";
            String rawLabel;
            if (bDef.kind() == BannerDef.BannerKind.CHARACTER_EVENT && !bDef.featuredFiveStars().isEmpty()) {
                CharacterDef cDef = CharacterRegistry.get(bDef.featuredFiveStars().get(0));
                Integer ed = editions.get(bid);
                String suffix = ed != null ? " #" + ed : "";
                rawLabel = fitMiddle(prefix, cDef.displayName(), suffix, 88);
            } else if (bDef.kind() == BannerDef.BannerKind.WEAPON_EVENT && !bDef.featuredFiveStars().isEmpty()) {
                String wid = bDef.featuredFiveStars().get(0);
                Integer ed = editions.get(bid);
                String suffix = ed != null ? " #" + ed : "";
                String name = BannerRegistry.isWeaponBannerId(bid) ? WeaponRegistry.get(wid).displayName() : "Weapons";
                rawLabel = fitMiddle(prefix, name, suffix, 88);
            } else {
                rawLabel = fit(prefix + "Standard", 88);
            }
            Button btn = Button.builder(Component.literal(rawLabel), b -> {
                selectedBannerId = bid;
                targetWeaponIndex = 0;
                GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
                refreshAfterSync();
            }).bounds(left + 24, top + 38 + i * 21, 96, 19).build();
            if (bid.equals(selectedBannerId)) {
                btn.active = false;
            }
            addRenderableWidget(btn);
        }

        int pageY = top + panelH - 22;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> {
            bannerPage = (bannerPage - 1 + totalPages) % totalPages;
            refreshAfterSync();
        }).bounds(left + 6, pageY, 24, 16).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> {
            bannerPage = (bannerPage + 1) % totalPages;
            refreshAfterSync();
        }).bounds(left + 96, pageY, 24, 16).build());

        int cx = left + 130;
        int rightW = panelW - 136;
        int btnY = top + panelH - 24;

        // Bottom bar cleanly distributed across rightW (Starglitter->Fate, Stardust->Powder, Wish x1, Wish x10)
        int gap = 4;
        int b1W = Math.min(76, (rightW - gap * 3) * 24 / 100);
        int b2W = Math.min(82, (rightW - gap * 3) * 26 / 100);
        int b3W = Math.min(76, (rightW - gap * 3) * 24 / 100);
        int b4W = rightW - b1W - b2W - b3W - gap * 3;

        addRenderableWidget(Button.builder(Component.literal(fit("5 Glit->Fate", b1W - 4)), b ->
                ClientPlayNetworking.send(new GenshinNetworking.CharacterActionPayload("BUY_FATE_STARGLITTER", "", "", 1))
        ).bounds(cx, btnY, b1W, 19).build());

        addRenderableWidget(Button.builder(Component.literal(fit("5 Dust->10 Pwd", b2W - 4)), b ->
                ClientPlayNetworking.send(new GenshinNetworking.CharacterActionPayload("BUY_POWDER_STARDUST", "", "", 1))
        ).bounds(cx + b1W + gap, btnY, b2W, 19).build());

        if (!selectedBannerId.isEmpty()) {
            BannerDef banner = BannerRegistry.get(selectedBannerId);
            String targetId = banner.kind() == BannerDef.BannerKind.WEAPON_EVENT
                    ? currentWeaponTargetId(banner)
                    : (banner.featuredFiveStars().isEmpty() ? "" : banner.featuredFiveStars().get(0));

            if (banner.kind() == BannerDef.BannerKind.WEAPON_EVENT && banner.featuredFiveStars().size() > 1) {
                addRenderableWidget(Button.builder(Component.literal("< Prev"), b -> {
                    targetWeaponIndex = Math.floorMod(targetWeaponIndex - 1, banner.featuredFiveStars().size());
                    refreshAfterSync();
                }).bounds(cx + 4, top + 77, 46, 16).build());

                addRenderableWidget(Button.builder(Component.literal("Next >"), b -> {
                    targetWeaponIndex = Math.floorMod(targetWeaponIndex + 1, banner.featuredFiveStars().size());
                    refreshAfterSync();
                }).bounds(cx + rightW - 50, top + 77, 46, 16).build());
            }

            addRenderableWidget(Button.builder(Component.literal(fit("★ Wish ×1", b3W - 6)), b -> {
                ClientPlayNetworking.send(new GenshinNetworking.PerformWishPayload(selectedBannerId, targetId, 1));
            }).bounds(cx + b1W + gap + b2W + gap, btnY, b3W, 19).build());

            addRenderableWidget(Button.builder(Component.literal(fit("★ Wish ×10", b4W - 6)), b -> {
                ClientPlayNetworking.send(new GenshinNetworking.PerformWishPayload(selectedBannerId, targetId, 10));
            }).bounds(cx + b1W + gap + b2W + gap + b3W + gap, btnY, b4W, 19).build());
        }
    }

    @Override
    protected void extractBlurredBackground(GuiGraphicsExtractor g) {
        // Zero Gaussian menu blur!
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        g.fill(0, 0, this.width, this.height, 0xAA0A0D16);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        PlayerGenshinData data = ClientGenshinState.playerData;
        if (data == null) {
            super.extractRenderState(g);
            return;
        }

        int panelW = panelWidth();
        int panelH = panelHeight();
        int left = (this.width - panelW) / 2;
        int top = (this.height - panelH) / 2;
        int cx = left + 130;
        int rightW = panelW - 136;
        int btnY = top + panelH - 24;

        int borderCol = selectedBannerId.isEmpty() ? 0xFF6B8BFF : (BannerRegistry.get(selectedBannerId).themeColor() | 0xFF000000);
        g.fill(left, top, left + panelW, top + panelH, 0xF2121626);
        g.outline(left, top, panelW, panelH, borderCol);
        g.fill(left + 124, top, left + 125, top + panelH, 0x55FFFFFF);

        g.text(font, fit("Banners (" + data.unlockedBanners.size() + ")", 114), left + 7, top + 6, 0xFFFFD966, true);
        List<String> visible = filteredBanners(data);
        int perPage = bannersPerPage(top, panelH);
        int totalPages = Math.max(1, (visible.size() + perPage - 1) / perPage);
        String pageStr = (bannerPage + 1) + "/" + totalPages;
        g.text(font, pageStr, left + 63 - font.width(pageStr) / 2, top + panelH - 18, 0xFFCCCCCC, false);

        int startIdx = bannerPage * perPage;
        for (int i = 0; i < perPage && (startIdx + i) < visible.size(); i++) {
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
            int maxW = rightW - 10;
            g.text(font, fit("No Wish Banners Discovered Yet!", maxW), cx + 4, top + 12, 0xFFFFD740, true);
            g.text(font, fit("Find individual 5★ Character Banners in chests:", maxW), cx + 4, top + 26, 0xFFCCCCCC, false);
            g.text(font, fit("- Villages / Dungeons -> Mondstadt 5★", maxW), cx + 4, top + 40, 0xFF64E2B7, false);
            g.text(font, fit("- Mineshafts / Strongholds -> Liyue 5★", maxW), cx + 4, top + 52, 0xFFF3BA44, false);
            g.text(font, fit("- Shipwrecks / Portals -> Inazuma 5★", maxW), cx + 4, top + 64, 0xFFB86BFF, false);
            g.text(font, fit("- Temples / Pyramids / Mansions -> Sumeru 5★", maxW), cx + 4, top + 76, 0xFF9BE043, false);
            g.text(font, fit("- Treasure / Ruins / Trials -> Fontaine 5★", maxW), cx + 4, top + 88, 0xFF39B5FF, false);
            g.text(font, fit("- Nether / Bastions / Ancient Cities -> Natlan 5★", maxW), cx + 4, top + 100, 0xFFFF6830, false);
            g.text(font, fit("- Snowy Villages / Igloos -> Snezhnaya 5★", maxW), cx + 4, top + 112, 0xFF9BE8FF, false);

            int tipY = top + 126;
            tipY = drawWrapped(g, "Duplicate character banners roll DIFFERENT 4★ trios!", cx + 4, tipY, maxW, btnY - 4, 0xFFD499FF, true) + 2;
            tipY = drawWrapped(g, "Pity is SHARED across ALL banners per player!", cx + 4, tipY, maxW, btnY - 4, 0xFF99FFCC, true) + 4;
            CraftableRecipeCatalog.RecipeCard fateCard = CraftableRecipeCatalog.findById("intertwined_fate");
            if (fateCard != null && tipY + ClientRecipeGridTooltip.interactiveGridHeight() + 14 <= btnY) {
                g.text(font, fit("✦ Craft Intertwined Fate:", maxW), cx + 4, tipY, 0xFF70D6FF, true);
                int mx = (this.minecraft != null && this.minecraft.getWindow() != null)
                        ? (int) Math.round(this.minecraft.mouseHandler.getScaledXPos(this.minecraft.getWindow())) : -1000;
                int my = (this.minecraft != null && this.minecraft.getWindow() != null)
                        ? (int) Math.round(this.minecraft.mouseHandler.getScaledYPos(this.minecraft.getWindow())) : -1000;
                ItemStack hov = ClientRecipeGridTooltip.drawInteractiveGrid(g, font, fateCard, cx + 6, tipY + 11, mx, my);
                if (!hov.isEmpty()) {
                    ClientRecipeGridTooltip.drawMiniItemTooltip(g, font, hov, mx, my, this.width, this.height);
                }
            }
        } else {
            BannerDef banner = BannerRegistry.get(selectedBannerId);
            PityState.PoolPity pool = data.pity.forKind(banner.kind());
            int hardPity = banner.kind() == BannerDef.BannerKind.WEAPON_EVENT ? 80 : 90;
            Map<String, Integer> editions = computeEditionNumbers(data);

            int themeCol = banner.themeColor() | 0xFF000000;
            g.fill(cx, top + 6, cx + rightW, top + 58, 0xCC1B2238);
            g.outline(cx, top + 6, rightW, 52, themeCol);

            int hdrTextW = rightW - 58;
            if (banner.kind() == BannerDef.BannerKind.CHARACTER_EVENT && !banner.featuredFiveStars().isEmpty()) {
                String charId = banner.featuredFiveStars().get(0);
                CharacterDef cDef = CharacterRegistry.get(charId);
                Identifier portrait = CharacterSkinManager.getPortraitForCharacter(charId);
                g.blit(GuiPipeline.TEXTURED, portrait, cx + 6, top + 13, 0f, 0f, 38, 38, 38, 38);
                g.outline(cx + 5, top + 12, 40, 40, cDef.element().argbColor());

                Integer ed = editions.get(selectedBannerId);
                String title = banner.displayName() + (ed != null ? " [#" + ed + "]" : "");
                g.text(font, fit(title, hdrTextW), cx + 52, top + 11, themeCol, true);
                g.text(font, fit("5★: " + cDef.displayName() + " (" + cDef.element().displayName() + " " + cDef.weaponType().displayName() + ")", hdrTextW),
                        cx + 52, top + 24, 0xFFFFD740, false);
                String guar = pool.fiveStarGuaranteed ? "★ GUARANTEED" : "50/50";
                g.text(font, fit("Pity: " + pool.fiveStarPity + "/" + hardPity + " (" + guar + ") | 4★: " + pool.fourStarPity + "/10", hdrTextW),
                        cx + 52, top + 38, 0xFFFFE088, false);
            } else if (banner.kind() == BannerDef.BannerKind.WEAPON_EVENT) {
                String wid = currentWeaponTargetId(banner);
                var wDef = WeaponRegistry.get(wid);
                Integer ed = editions.get(selectedBannerId);
                String title = banner.displayName() + (ed != null ? " [#" + ed + "]" : "");
                g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getWeaponIcon(wid), cx + 6, top + 13, 0f, 0f, 38, 38, 38, 38);
                g.outline(cx + 5, top + 12, 40, 40, 0xFFEAC85C);
                g.text(font, fit(title, hdrTextW), cx + 52, top + 11, 0xFFEAC85C, true);
                g.text(font, fit("5★: " + wDef.displayName() + " (" + wDef.weaponType().displayName() + " · " + wDef.secondaryStat().label() + ")", hdrTextW),
                        cx + 52, top + 24, 0xFFFFD740, false);
                String guar = pool.fiveStarGuaranteed ? "★ GUARANTEED" : "75/25";
                g.text(font, fit("Pity: " + pool.fiveStarPity + "/" + hardPity + " (" + guar + ") | 4★: " + pool.fourStarPity + "/10", hdrTextW),
                        cx + 52, top + 38, 0xFFFFE088, false);
            } else {
                g.fill(cx + 6, top + 13, cx + 44, top + 51, 0xCC24345E);
                g.outline(cx + 5, top + 12, 40, 40, 0xFF6B8BFF);
                g.text(font, "★", cx + 21, top + 28, 0xFFFFD740, true);
                g.text(font, fit(banner.displayName(), hdrTextW), cx + 52, top + 11, 0xFF8AB4FF, true);
                g.text(font, fit("All Standard 5★ Characters & Weapons", hdrTextW), cx + 52, top + 24, 0xFFDDDDFF, false);
                g.text(font, fit("Pity: " + pool.fiveStarPity + "/" + hardPity + " | 4★ Pity: " + pool.fourStarPity + "/10", hdrTextW),
                        cx + 52, top + 38, 0xFFFFE088, false);
            }

            // Middle Rate-Up / Pool box
            g.fill(cx, top + 62, cx + rightW, top + 98, 0xB8181D30);
            g.outline(cx, top + 62, rightW, 36, 0x886878AA);
            if (banner.kind() == BannerDef.BannerKind.CHARACTER_EVENT) {
                g.text(font, fit("★ 4★ Rate-Ups on THIS Banner (50% on 4★):", rightW - 10), cx + 5, top + 65, 0xFFD499FF, true);
                List<String> fours = banner.featuredFourStars();
                int slotW = (rightW - 12) / 3;
                for (int i = 0; i < Math.min(3, fours.size()); i++) {
                    String fid = fours.get(i);
                    CharacterDef fDef = CharacterRegistry.get(fid);
                    int fx = cx + 4 + i * (slotW + 2);
                    int fy = top + 77;
                    g.fill(fx, fy, fx + slotW, fy + 18, 0xCC1E2438);
                    g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getPortraitForCharacter(fid), fx + 1, fy + 1, 0f, 0f, 16, 16, 16, 16);
                    g.text(font, fit(fDef.displayName(), slotW - 22), fx + 20, fy + 5, fDef.element().argbColor(), true);
                }
            } else if (banner.kind() == BannerDef.BannerKind.WEAPON_EVENT) {
                if (BannerRegistry.isWeaponBannerId(selectedBannerId)) {
                    g.text(font, fit("★ 4★ Rate-Up Weapons (75% on 4★ · No Prototypes):", rightW - 10), cx + 5, top + 65, 0xFFD499FF, true);
                    List<String> fours = banner.featuredFourStars();
                    int slotW = (rightW - 12) / 3;
                    for (int i = 0; i < Math.min(3, fours.size()); i++) {
                        String fwId = fours.get(i);
                        var fwDef = WeaponRegistry.get(fwId);
                        int fx = cx + 4 + i * (slotW + 2);
                        int fy = top + 77;
                        g.fill(fx, fy, fx + slotW, fy + 18, 0xCC1E2438);
                        g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getWeaponIcon(fwId), fx + 1, fy + 1, 0f, 0f, 16, 16, 16, 16);
                        g.text(font, fit(fwDef.displayName(), slotW - 22), fx + 20, fy + 5, 0xFFEAD0FF, true);
                    }
                } else {
                    String wid = currentWeaponTargetId(banner);
                    int idx = Math.floorMod(targetWeaponIndex, Math.max(1, banner.featuredFiveStars().size())) + 1;
                    String suffix = " (" + idx + "/" + banner.featuredFiveStars().size() + ")";
                    int centerMaxW = Math.max(60, rightW - 108);
                    String label = fitMiddle("", WeaponRegistry.get(wid).displayName(), suffix, centerMaxW);
                    g.text(font, fit("Choose Featured 5★ Signature Weapon:", rightW - 10), cx + 5, top + 65, 0xFFEAC85C, false);
                    g.text(font, label, cx + (rightW - font.width(label)) / 2, top + 81, 0xFFFFD740, true);
                }
            } else {
                int poolW = rightW - 10;
                g.text(font, fit("Standard 5★: Diluc, Jean, Mona, Qiqi, Keqing,", poolW), cx + 5, top + 66, 0xFF99CCFF, false);
                g.text(font, fit("Tighnari, Dehya, Mizuki + 5★ Weapons", poolW), cx + 5, top + 76, 0xFF99CCFF, false);
                g.text(font, fit("+ All 4★ Characters & Weapons (Shared Pity)", poolW), cx + 5, top + 86, 0xFFCCCCCC, false);
            }

            // Currency line with official Fate, Starglitter, Stardust & Dust of Azoth Powder icons!
            int curX = cx + 4;
            int currencyY = top + 100;
            curX = drawCurrencyChip(g, curX, currencyY, CharacterSkinManager.FATE_ICON, String.valueOf(fates), 0xFF70D6FF, cx + rightW);
            curX = drawCurrencyChip(g, curX, currencyY, CharacterSkinManager.STARGLITTER_ICON, String.valueOf(data.pity.starglitter), 0xFFFFD966, cx + rightW);
            curX = drawCurrencyChip(g, curX, currencyY, CharacterSkinManager.STARDUST_ICON, String.valueOf(data.pity.stardust), 0xFFB8C8FF, cx + rightW);
            drawCurrencyChip(g, curX, currencyY, CharacterSkinManager.DUST_OF_AZOTH_ICON, String.valueOf(data.dustOfAzoth), 0xFFD499FF, cx + rightW);

            CompoundTag res = ClientGenshinState.lastWishResult;
            if (res != null && res.contains("pulls")) {
                ListTag pulls = res.getListOrEmpty("pulls");
                int gridY = top + 114;
                int cardStep = Math.max(16, Math.min(20, (btnY - gridY - 2) / 5));
                int cardH = cardStep - 2;
                int cardW = (rightW - 4) / 2;
                int iconSize = Math.min(15, cardH - 2);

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
                    int py = gridY + (i / 2) * cardStep;

                    int bg = rarity == 5 ? 0xCC6E4B10 : (rarity == 4 ? 0xCC3B1E66 : 0xCC1A2B45);
                    int txtCol = rarity == 5 ? 0xFFFFD740 : (rarity == 4 ? 0xFFD499FF : 0xFF88CCFF);
                    g.fill(px, py, px + cardW, py + cardH, bg);

                    Identifier icon = isChar
                            ? CharacterSkinManager.getPortraitForCharacter(id)
                            : CharacterSkinManager.getWeaponIcon(id);
                    g.blit(GuiPipeline.TEXTURED, icon, px + 2, py + (cardH - iconSize) / 2, 0f, 0f, iconSize, iconSize, iconSize, iconSize);

                    String prefix = rarity + "★ ";
                    String suffix = isChar ? (isNew ? " NEW" : (refund > 0 ? " +" + refund + "F" : " C" + c)) : "";
                    String line = fitMiddle(prefix, name, suffix, cardW - iconSize - 7);
                    g.text(font, line, px + iconSize + 5, py + (cardH - 8) / 2, txtCol, true);
                }
            } else {
                int infoW = rightW - 8;
                int curY = top + 117;
                int maxY = btnY - 4;
                curY = drawWrapped(g, "Rates: 5★ 0.6% (Soft Pity 74, Hard 90, 50/50) · 4★ 5.1% (Hard 10)",
                        cx + 4, curY, infoW, maxY, 0xFFCCCCCC, false) + 4;
                curY = drawWrapped(g, "Pity & 50/50 guarantee are SHARED across ALL banners per player (Character, Weapon & Standard)!",
                        cx + 4, curY, infoW, maxY, 0xFF99FFCC, false) + 4;
                curY = drawWrapped(g, "Tip: Finding the same 5★ character banner again rolls a fresh 4★ trio — collect editions & pick your best!",
                        cx + 4, curY, infoW, maxY, 0xFFD499FF, false) + 4;
                InlineIconTextRenderer.draw(g, font, "C6+ 5★ dupes grant 1 Nether Star + 5 Fates!",
                        cx + 4, curY, infoW, 0xFFFFE088, false, 10);
            }
        }

        super.extractRenderState(g);
    }

    private int drawWrapped(GuiGraphicsExtractor g, String text, int x, int y, int maxPx, int maxBottomY,
                            int color, boolean shadow) {
        if (text == null || text.isEmpty() || maxPx <= 0) return y;
        List<FormattedCharSequence> lines = font.split(Component.literal(text), maxPx);
        int curY = y;
        for (FormattedCharSequence line : lines) {
            if (curY + 9 > maxBottomY) break;
            g.text(font, line, x, curY, color, shadow);
            curY += 10;
        }
        return curY;
    }

    private int drawCurrencyChip(GuiGraphicsExtractor g, int x, int y, Identifier tex, String label, int color, int maxRightX) {
        if (x + 16 >= maxRightX) return x;
        int iconSize = 12;
        g.blit(GuiPipeline.TEXTURED, tex, x, y, 0f, 0f, iconSize, iconSize, iconSize, iconSize);
        String fitted = fit(label, Math.max(0, maxRightX - (x + iconSize + 2)));
        g.text(font, fitted, x + iconSize + 2, y + 2, color, true);
        return x + iconSize + 2 + font.width(fitted) + 10;
    }

    private String fit(String text, int maxPx) {
        if (text == null || text.isEmpty() || maxPx <= 0) return "";
        if (this.font == null) return text;
        if (this.font.width(text) <= maxPx) return text;
        String ell = "...";
        int ellW = this.font.width(ell);
        if (maxPx <= ellW) return this.font.plainSubstrByWidth(text, maxPx);
        return this.font.plainSubstrByWidth(text, maxPx - ellW) + ell;
    }

    private String fitMiddle(String prefix, String middle, String suffix, int maxPx) {
        if (this.font == null) return prefix + middle + suffix;
        String full = prefix + middle + suffix;
        if (this.font.width(full) <= maxPx) return full;
        int fixedW = this.font.width(prefix) + this.font.width(suffix);
        int availMid = maxPx - fixedW;
        if (availMid <= 8) return fit(full, maxPx);
        return prefix + fit(middle, availMid) + suffix;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
