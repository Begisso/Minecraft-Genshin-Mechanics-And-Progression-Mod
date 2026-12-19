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
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Razor-sharp (zero 1.21 blur!) Genshin Wishing Screen supporting:
 * - Individual 5-star Character Event Banners (with paginated & element-filterable sidebar)
 * - Multiple editions of the SAME 5-star character banner (#1, #2, ...) with DIFFERENT 3x 4-star rate-ups!
 * - Shared Character Event pity across all Character Event banners (separate Weapon & Standard pity)
 * - Standard ("Wanderlust Invocation") & Weapon ("Epitome Invocation") banners
 */
public class WishScreen extends Screen {
    private static final int BANNERS_PER_PAGE = 8;

    private String selectedBannerId;
    private int targetWeaponIndex = 0;
    private int bannerPage = 0;
    private int filterIdx = 0; // 0=ALL, 1..7=sevenElements(), 8=Std/Wep

    public WishScreen(String initialBannerId) {
        super(Text.literal("GenshinCraft — Wish"));
        this.selectedBannerId = initialBannerId == null ? "" : initialBannerId;
    }

    @Override
    protected void init() {
        rebuildWidgets();
    }

    public void refreshAfterSync() {
        clearChildren();
        rebuildWidgets();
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

    /**
     * Computes edition numbering for duplicate banners of the same 5-star character:
     * returns a map of bannerId -> edition index (1..N) ONLY when a player owns >= 2 editions of that character!
     */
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

    private void rebuildWidgets() {
        PlayerGenshinData data = ClientGenshinState.playerData;
        if (data == null) return;

        int panelW = Math.min(436, this.width - 16);
        int panelH = Math.min(250, this.height - 16);
        int left = (this.width - panelW) / 2;
        int top = (this.height - panelH) / 2;

        // Filter button on left sidebar
        addDrawableChild(ButtonWidget.builder(Text.literal(filterLabel()), b -> {
            filterIdx = (filterIdx + 1) % 9;
            bannerPage = 0;
            refreshAfterSync();
        }).dimensions(left + 6, top + 18, 110, 16).build());

        List<String> visible = filteredBanners(data);
        if (selectedBannerId.isEmpty() || !data.unlockedBanners.contains(selectedBannerId)) {
            if (!visible.isEmpty()) {
                selectedBannerId = visible.get(0);
            } else if (!data.unlockedBanners.isEmpty()) {
                selectedBannerId = data.unlockedBanners.iterator().next();
            } else {
                selectedBannerId = "";
            }
        }

        int totalPages = Math.max(1, (visible.size() + BANNERS_PER_PAGE - 1) / BANNERS_PER_PAGE);
        bannerPage = Math.max(0, Math.min(bannerPage, totalPages - 1));
        int startIdx = bannerPage * BANNERS_PER_PAGE;
        Map<String, Integer> editions = computeEditionNumbers(data);

        // Left sidebar paginated banner list (8 per page; 16x16 portrait drawn at left + 6, button at left + 24)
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
            if (bid.equals(selectedBannerId)) {
                label = "> " + label;
            }
            addDrawableChild(ButtonWidget.builder(Text.literal(label), btn -> {
                selectedBannerId = bid;
                targetWeaponIndex = 0;
                refreshAfterSync();
            }).dimensions(left + 24, top + 38 + i * 21, 92, 19).build());
        }

        // Sidebar pagination controls
        int pageY = top + panelH - 22;
        addDrawableChild(ButtonWidget.builder(Text.literal("<"), b -> {
            bannerPage = (bannerPage - 1 + totalPages) % totalPages;
            refreshAfterSync();
        }).dimensions(left + 6, pageY, 24, 16).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(">"), b -> {
            bannerPage = (bannerPage + 1) % totalPages;
            refreshAfterSync();
        }).dimensions(left + 92, pageY, 24, 16).build());

        // Right panel controls
        int cx = left + 126;
        int btnY = top + panelH - 25;

        if (!selectedBannerId.isEmpty()) {
            BannerDef banner = BannerRegistry.get(selectedBannerId);
            String targetId = banner.kind() == BannerDef.BannerKind.WEAPON_EVENT
                    ? currentWeaponTargetId(banner)
                    : (banner.featuredFiveStars().isEmpty() ? "" : banner.featuredFiveStars().get(0));

            // Weapon banner keeps 5* target weapon picker
            if (banner.kind() == BannerDef.BannerKind.WEAPON_EVENT && banner.featuredFiveStars().size() > 1) {
                addDrawableChild(ButtonWidget.builder(Text.literal("< Prev 5★"), b -> {
                    targetWeaponIndex = Math.floorMod(targetWeaponIndex - 1, banner.featuredFiveStars().size());
                    refreshAfterSync();
                }).dimensions(cx + 4, top + 74, 62, 16).build());

                addDrawableChild(ButtonWidget.builder(Text.literal("Next 5★ >"), b -> {
                    targetWeaponIndex = Math.floorMod(targetWeaponIndex + 1, banner.featuredFiveStars().size());
                    refreshAfterSync();
                }).dimensions(left + panelW - 70, top + 74, 62, 16).build());
            }

            addDrawableChild(ButtonWidget.builder(Text.literal("★ Wish ×1"), b ->
                    ClientPlayNetworking.send(new GenshinNetworking.PerformWishPayload(selectedBannerId, targetId, 1))
            ).dimensions(cx + 156, btnY, 72, 19).build());

            addDrawableChild(ButtonWidget.builder(Text.literal("★ Wish ×10"), b ->
                    ClientPlayNetworking.send(new GenshinNetworking.PerformWishPayload(selectedBannerId, targetId, 10))
            ).dimensions(cx + 231, btnY, 73, 19).build());
        }

        addDrawableChild(ButtonWidget.builder(Text.literal("5 Glit -> 1 Fate"), b ->
                ClientPlayNetworking.send(new GenshinNetworking.CharacterActionPayload("BUY_FATE_STARGLITTER", "", "", 1))
        ).dimensions(cx, btnY, 86, 19).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Characters"), b -> {
            if (this.client != null) this.client.setScreen(new CharacterMenuScreen());
        }).dimensions(cx + 89, btnY, 64, 19).build());
    }

    @Override
    protected void applyBlur(float delta) {
        // Disable Minecraft 1.21 menu blur so text, portraits & icons stay razor-sharp!
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Intentionally no-op: we draw clean dark dim before panel in render() so super.render()
        // renders child buttons cleanly on top with ZERO blur and ZERO dim-over-panel!
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, this.width, this.height, 0xAA0A0D16);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        PlayerGenshinData data = ClientGenshinState.playerData;
        if (data == null) {
            super.render(ctx, mouseX, mouseY, delta);
            return;
        }

        int panelW = Math.min(436, this.width - 16);
        int panelH = Math.min(250, this.height - 16);
        int left = (this.width - panelW) / 2;
        int top = (this.height - panelH) / 2;
        int cx = left + 126;
        int rightW = panelW - 132;

        int borderCol = selectedBannerId.isEmpty() ? 0xFF6B8BFF : BannerRegistry.get(selectedBannerId).themeColor();
        ctx.fill(left, top, left + panelW, top + panelH, 0xF2121626);
        ctx.drawBorder(left, top, panelW, panelH, borderCol);
        // Sidebar divider
        ctx.fill(left + 120, top, left + 121, top + panelH, 0x55FFFFFF);

        // Sidebar header + page counter
        ctx.drawText(textRenderer, "Banners (" + data.unlockedBanners.size() + ")", left + 8, top + 6, 0xFFFFD966, true);
        List<String> visible = filteredBanners(data);
        int totalPages = Math.max(1, (visible.size() + BANNERS_PER_PAGE - 1) / BANNERS_PER_PAGE);
        String pageStr = (bannerPage + 1) + "/" + totalPages;
        ctx.drawText(textRenderer, pageStr, left + 61 - textRenderer.getWidth(pageStr) / 2, top + panelH - 18, 0xFFCCCCCC, false);

        // Sidebar 16x16 portrait icons next to each banner button!
        int startIdx = bannerPage * BANNERS_PER_PAGE;
        for (int i = 0; i < BANNERS_PER_PAGE && (startIdx + i) < visible.size(); i++) {
            String bid = visible.get(startIdx + i);
            BannerDef bDef = BannerRegistry.get(bid);
            int iconY = top + 39 + i * 21;
            if (bDef.kind() == BannerDef.BannerKind.CHARACTER_EVENT && !bDef.featuredFiveStars().isEmpty()) {
                String cid = bDef.featuredFiveStars().get(0);
                Identifier portrait = CharacterSkinManager.getPortraitForCharacter(cid);
                ctx.drawTexture(portrait, left + 6, iconY, 0, 0, 16, 16, 16, 16);
                if (bid.equals(selectedBannerId)) {
                    ctx.drawBorder(left + 5, iconY - 1, 18, 18, 0xFFFFD740);
                }
            } else if (bDef.kind() == BannerDef.BannerKind.WEAPON_EVENT) {
                String wid = bDef.featuredFiveStars().isEmpty() ? "wolfs_gravestone" : bDef.featuredFiveStars().get(0);
                ctx.drawTexture(CharacterSkinManager.getWeaponIcon(wid), left + 6, iconY, 0, 0, 16, 16, 16, 16);
            } else {
                ctx.fill(left + 6, iconY, left + 22, iconY + 16, 0xCC2A3C6E);
                ctx.drawBorder(left + 6, iconY, 16, 16, 0xFF6B8BFF);
                ctx.drawText(textRenderer, "★", left + 11, iconY + 4, 0xFFFFD740, false);
            }
        }

        int fates = (this.client != null && this.client.player != null)
                ? GenshinServerHandler.countItem(this.client.player.getInventory(), ModItems.INTERTWINED_FATE)
                : 0;

        if (selectedBannerId.isEmpty()) {
            ctx.drawText(textRenderer, "No Wish Banners Discovered Yet!", cx + 6, top + 16, 0xFFFFD740, true);
            ctx.drawText(textRenderer, "Explore chests across Minecraft to find individual", cx + 6, top + 32, 0xFFCCCCCC, false);
            ctx.drawText(textRenderer, "5★ Character Event Banners, Standard & Weapons!", cx + 6, top + 43, 0xFFCCCCCC, false);
            ctx.drawText(textRenderer, "• Villages/Dungeons -> Mondstadt 5★ Banners", cx + 6, top + 62, 0xFF64E2B7, false);
            ctx.drawText(textRenderer, "• Mineshafts/Strongholds -> Liyue 5★ Banners", cx + 6, top + 74, 0xFFF3BA44, false);
            ctx.drawText(textRenderer, "• Shipwrecks/Portals -> Inazuma 5★ Banners", cx + 6, top + 86, 0xFFB86BFF, false);
            ctx.drawText(textRenderer, "• Temples/Pyramids/Mansions -> Sumeru 5★", cx + 6, top + 98, 0xFF9BE043, false);
            ctx.drawText(textRenderer, "• Treasure/Ruins/Trials -> Fontaine 5★", cx + 6, top + 110, 0xFF39B5FF, false);
            ctx.drawText(textRenderer, "• Nether/Bastions/Ancient Cities -> Natlan 5★", cx + 6, top + 122, 0xFFFF6830, false);
            ctx.drawText(textRenderer, "Duplicate character banners roll DIFFERENT 4★ trios!", cx + 6, top + 144, 0xFFD499FF, true);
            ctx.drawText(textRenderer, "Craft Fates: 5 Diamonds in a '+' cross!", cx + 6, top + 160, 0xFF70D6FF, true);
        } else {
            BannerDef banner = BannerRegistry.get(selectedBannerId);
            PityState.PoolPity pool = data.pity.forKind(banner.kind());
            int hardPity = banner.kind() == BannerDef.BannerKind.WEAPON_EVENT ? 80 : 90;
            Map<String, Integer> editions = computeEditionNumbers(data);

            // === HEADER CARD ===
            ctx.fill(cx, top + 6, cx + rightW, top + 58, 0xCC1B2238);
            ctx.drawBorder(cx, top + 6, rightW, 52, banner.themeColor());

            if (banner.kind() == BannerDef.BannerKind.CHARACTER_EVENT && !banner.featuredFiveStars().isEmpty()) {
                String charId = banner.featuredFiveStars().get(0);
                CharacterDef cDef = CharacterRegistry.get(charId);
                Identifier portrait = CharacterSkinManager.getPortraitForCharacter(charId);
                ctx.drawTexture(portrait, cx + 6, top + 13, 0, 0, 38, 38, 38, 38);
                ctx.drawBorder(cx + 5, top + 12, 40, 40, cDef.element().argbColor());

                Integer ed = editions.get(selectedBannerId);
                String title = banner.displayName() + (ed != null ? "  [Edition #" + ed + "]" : "");
                ctx.drawText(textRenderer, trim(title, 37), cx + 52, top + 11, banner.themeColor() & 0xFFFFFF, true);
                ctx.drawText(textRenderer, "★ 5★: " + cDef.displayName() + " (" + cDef.element().displayName() + " " + cDef.weaponType().displayName() + ")",
                        cx + 52, top + 24, 0xFFFFD740, false);
                String guar = pool.fiveStarGuaranteed ? "★ GUARANTEED!" : "50/50";
                ctx.drawText(textRenderer, "Shared Pity: " + pool.fiveStarPity + "/" + hardPity + " (" + guar + ") | 4★: " + pool.fourStarPity + "/10",
                        cx + 52, top + 38, 0xFFFFE088, false);
            } else if (banner.kind() == BannerDef.BannerKind.WEAPON_EVENT) {
                String wid = currentWeaponTargetId(banner);
                ctx.drawTexture(CharacterSkinManager.getWeaponIcon(wid), cx + 6, top + 13, 0, 0, 38, 38, 38, 38);
                ctx.drawBorder(cx + 5, top + 12, 40, 40, 0xFFEAC85C);
                ctx.drawText(textRenderer, banner.displayName(), cx + 52, top + 11, 0xFFEAC85C, true);
                ctx.drawText(textRenderer, "Target 5★: " + trim(WeaponRegistry.get(wid).displayName(), 28),
                        cx + 52, top + 24, 0xFFFFD740, false);
                String guar = pool.fiveStarGuaranteed ? "★ GUARANTEED!" : "75/25";
                ctx.drawText(textRenderer, "Shared Pity: " + pool.fiveStarPity + "/" + hardPity + " (" + guar + ") | 4★: " + pool.fourStarPity + "/10",
                        cx + 52, top + 38, 0xFFFFE088, false);
            } else {
                ctx.fill(cx + 6, top + 13, cx + 44, top + 51, 0xCC24345E);
                ctx.drawBorder(cx + 5, top + 12, 40, 40, 0xFF6B8BFF);
                ctx.drawText(textRenderer, "★", cx + 21, top + 28, 0xFFFFD740, true);
                ctx.drawText(textRenderer, banner.displayName(), cx + 52, top + 11, 0xFF8AB4FF, true);
                ctx.drawText(textRenderer, "All Standard 5★ Characters & Weapons", cx + 52, top + 24, 0xFFDDDDFF, false);
                ctx.drawText(textRenderer, "Shared Pity: " + pool.fiveStarPity + "/" + hardPity + " | 4★ Pity: " + pool.fourStarPity + "/10",
                        cx + 52, top + 38, 0xFFFFE088, false);
            }

            // === 4-STAR RATE-UP SHOWCASE STRIP ===
            ctx.fill(cx, top + 62, cx + rightW, top + 96, 0xB8181D30);
            ctx.drawBorder(cx, top + 62, rightW, 34, 0x886878AA);
            if (banner.kind() == BannerDef.BannerKind.CHARACTER_EVENT) {
                ctx.drawText(textRenderer, "✦ 4★ Rate-Ups on THIS Banner (50% on 4★):", cx + 5, top + 65, 0xFFD499FF, false);
                List<String> fours = banner.featuredFourStars();
                int slotW = (rightW - 12) / 3;
                for (int i = 0; i < Math.min(3, fours.size()); i++) {
                    String fid = fours.get(i);
                    CharacterDef fDef = CharacterRegistry.get(fid);
                    int fx = cx + 4 + i * (slotW + 2);
                    int fy = top + 76;
                    ctx.fill(fx, fy, fx + slotW, fy + 18, 0xAA242A40);
                    ctx.drawTexture(CharacterSkinManager.getPortraitForCharacter(fid), fx + 1, fy + 1, 0, 0, 16, 16, 16, 16);
                    ctx.drawText(textRenderer, trim(fDef.displayName(), 11), fx + 20, fy + 5, fDef.element().rgbColor(), false);
                }
            } else if (banner.kind() == BannerDef.BannerKind.WEAPON_EVENT) {
                String wid = currentWeaponTargetId(banner);
                int idx = Math.floorMod(targetWeaponIndex, Math.max(1, banner.featuredFiveStars().size())) + 1;
                String label = trim(WeaponRegistry.get(wid).displayName(), 22) + " (" + idx + "/" + banner.featuredFiveStars().size() + ")";
                ctx.drawText(textRenderer, "Choose Featured 5★ Signature Weapon:", cx + 5, top + 64, 0xFFEAC85C, false);
                ctx.drawText(textRenderer, label, cx + (rightW - textRenderer.getWidth(label)) / 2, top + 78, 0xFFFFD740, true);
            } else {
                ctx.drawText(textRenderer, "Standard Pool: Diluc, Jean, Mona, Qiqi, Keqing, Tighnari, Dehya, Mizuki", cx + 5, top + 68, 0xFF99CCFF, false);
                ctx.drawText(textRenderer, "+ All 4★ Characters & 5★/4★ Weapons (Shared Per-Player Pity)", cx + 5, top + 81, 0xFFCCCCCC, false);
            }

            // === CURRENCIES LINE ===
            ctx.drawText(textRenderer,
                    "Fates: " + fates + "   |   Starglitter: " + data.pity.starglitter + "   |   Stardust: " + data.pity.stardust,
                    cx + 4, top + 100, 0xFF70D6FF, true);

            // === PULL RESULTS GRID OR INFO ===
            NbtCompound res = ClientGenshinState.lastWishResult;
            if (res != null && res.contains("pulls", NbtElement.LIST_TYPE)) {
                NbtList pulls = res.getList("pulls", NbtElement.COMPOUND_TYPE);
                int gridY = top + 113;
                int cardW = (rightW - 4) / 2;
                for (int i = 0; i < Math.min(10, pulls.size()); i++) {
                    NbtCompound p = pulls.getCompound(i);
                    int rarity = p.getInt("rarity");
                    String id = p.getString("id");
                    String name = p.getString("name");
                    boolean isChar = p.getBoolean("isChar");
                    boolean isNew = p.getBoolean("isNew");
                    int c = p.getInt("c");
                    int refund = p.getInt("refund");

                    int px = cx + (i % 2) * (cardW + 4);
                    int py = gridY + (i / 2) * 19;

                    int bg = rarity == 5 ? 0xCC6E4B10 : (rarity == 4 ? 0xCC3B1E66 : 0xCC1A2B45);
                    int txtCol = rarity == 5 ? 0xFFFFD740 : (rarity == 4 ? 0xFFD499FF : 0xFF88CCFF);
                    ctx.fill(px, py, px + cardW, py + 17, bg);

                    Identifier icon = isChar
                            ? CharacterSkinManager.getPortraitForCharacter(id)
                            : CharacterSkinManager.getWeaponIcon(id);
                    ctx.drawTexture(icon, px + 2, py + 1, 0, 0, 15, 15, 15, 15);

                    String suffix = isChar ? (isNew ? " NEW" : (refund > 0 ? " +" + refund + "F" : " C" + c)) : "";
                    String line = rarity + "★ " + trim(name, 14) + suffix;
                    ctx.drawText(textRenderer, line, px + 20, py + 5, txtCol, false);
                }
            } else {
                ctx.drawText(textRenderer, "Rates: 5★ 0.6% (Soft Pity 74, Hard 90, 50/50) · 4★ 5.1% (Hard 10)",
                        cx + 4, top + 118, 0xFFCCCCCC, false);
                ctx.drawText(textRenderer, "Pity & 50/50 guarantee are SHARED across ALL banners",
                        cx + 4, top + 132, 0xFF99FFCC, false);
                ctx.drawText(textRenderer, "per player (Character, Weapon & Standard banners)!",
                        cx + 4, top + 143, 0xFF99FFCC, false);
                ctx.drawText(textRenderer, "Tip: Finding the same 5★ character banner again can roll a",
                        cx + 4, top + 160, 0xFFD499FF, false);
                ctx.drawText(textRenderer, "different 4★ trio — collect multiple editions & pick your best!",
                        cx + 4, top + 171, 0xFFD499FF, false);
                ctx.drawText(textRenderer, "Dupes unlock Constellations C1-C6; C6+ refunds Fates!",
                        cx + 4, top + 188, 0xFFFFE088, false);
            }
        }

        // Render buttons cleanly ON TOP (renderBackground is a no-op so zero blur!)
        super.render(ctx, mouseX, mouseY, delta);
    }

    private static String trim(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
