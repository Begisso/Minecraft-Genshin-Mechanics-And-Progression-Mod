package com.genshincraft.client.screen;

import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.gacha.BannerDef;
import com.genshincraft.gacha.BannerRegistry;
import com.genshincraft.gacha.PityState;
import com.genshincraft.item.ModItems;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.network.GenshinServerHandler;
import com.genshincraft.weapon.WeaponRegistry;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * Full Genshin Wishing Screen with Regional Exploration Chronicle Banners AND
 * Featured 5-Star Target Selector (choose ANY 5* character or weapon on your discovered banner!).
 */
public class WishScreen extends Screen {
    private String selectedBannerId;
    private int targetIndex = 0;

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

    private String currentTargetId(BannerDef banner) {
        List<String> pool = banner.featuredFiveStars();
        if (pool.isEmpty()) return "";
        return pool.get(Math.floorMod(targetIndex, pool.size()));
    }

    private void rebuildWidgets() {
        PlayerGenshinData data = ClientGenshinState.playerData;
        if (data == null) return;

        int panelW = Math.min(430, this.width - 16);
        int panelH = Math.min(244, this.height - 16);
        int left = (this.width - panelW) / 2;
        int top = (this.height - panelH) / 2;

        List<String> unlocked = new ArrayList<>(data.unlockedBanners);
        if (selectedBannerId.isEmpty() || !unlocked.contains(selectedBannerId)) {
            selectedBannerId = unlocked.isEmpty() ? "" : unlocked.get(0);
            targetIndex = 0;
        }

        // Up to 8 exploration banner tabs (2 rows of 4)
        int bx = left + 8;
        int by = top + 6;
        for (int i = 0; i < Math.min(unlocked.size(), 8); i++) {
            String bid = unlocked.get(i);
            BannerDef bDef = BannerRegistry.get(bid);
            int row = i / 4;
            int col = i % 4;
            String shortName = bDef.displayName().replace(" Chronicle", "").replace("Wanderlust Invocation", "Standard");
            if (shortName.length() > 13) shortName = shortName.substring(0, 13);
            addDrawableChild(ButtonWidget.builder(Text.literal(shortName), btn -> {
                selectedBannerId = bid;
                targetIndex = 0;
                refreshAfterSync();
            }).dimensions(bx + col * 104, by + row * 20, 101, 18).build());
        }

        int btnY = top + panelH - 25;
        if (!selectedBannerId.isEmpty()) {
            BannerDef banner = BannerRegistry.get(selectedBannerId);
            String targetId = currentTargetId(banner);

            // Featured 5* Character/Weapon Target Picker (for Event & Weapon banners!)
            if (banner.kind() != BannerDef.BannerKind.STANDARD && banner.featuredFiveStars().size() > 1) {
                int pickerY = top + (unlocked.size() > 4 ? 76 : 56);
                addDrawableChild(ButtonWidget.builder(Text.literal("< Prev 5★"), b -> {
                    targetIndex = Math.floorMod(targetIndex - 1, banner.featuredFiveStars().size());
                    refreshAfterSync();
                }).dimensions(left + 14, pickerY, 64, 16).build());

                addDrawableChild(ButtonWidget.builder(Text.literal("Next 5★ >"), b -> {
                    targetIndex = Math.floorMod(targetIndex + 1, banner.featuredFiveStars().size());
                    refreshAfterSync();
                }).dimensions(left + panelW - 78, pickerY, 64, 16).build());
            }

            addDrawableChild(ButtonWidget.builder(Text.literal("★ Wish ×1"), b ->
                    ClientPlayNetworking.send(new GenshinNetworking.PerformWishPayload(selectedBannerId, targetId, 1))
            ).dimensions(left + panelW - 208, btnY, 96, 19).build());

            addDrawableChild(ButtonWidget.builder(Text.literal("★ Wish ×10"), b ->
                    ClientPlayNetworking.send(new GenshinNetworking.PerformWishPayload(selectedBannerId, targetId, 10))
            ).dimensions(left + panelW - 108, btnY, 100, 19).build());
        }

        addDrawableChild(ButtonWidget.builder(Text.literal("5 Glitter -> 1 Fate"), b ->
                ClientPlayNetworking.send(new GenshinNetworking.CharacterActionPayload("BUY_FATE_STARGLITTER", "", "", 1))
        ).dimensions(left + 8, btnY, 104, 19).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Characters"), b -> {
            if (this.client != null) this.client.setScreen(new CharacterMenuScreen());
        }).dimensions(left + 116, btnY, 68, 19).build());
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        this.renderBackground(ctx, mouseX, mouseY, delta);

        PlayerGenshinData data = ClientGenshinState.playerData;
        if (data == null) return;

        int panelW = Math.min(430, this.width - 16);
        int panelH = Math.min(244, this.height - 16);
        int left = (this.width - panelW) / 2;
        int top = (this.height - panelH) / 2;

        int borderCol = selectedBannerId.isEmpty() ? 0xFF6B8BFF : BannerRegistry.get(selectedBannerId).themeColor();
        ctx.fill(left, top, left + panelW, top + panelH, 0xEE121626);
        ctx.drawBorder(left, top, panelW, panelH, borderCol);

        int fates = (this.client != null && this.client.player != null)
                ? GenshinServerHandler.countItem(this.client.player.getInventory(), ModItems.INTERTWINED_FATE)
                : 0;

        int contentY = top + (data.unlockedBanners.size() > 4 ? 48 : 28);

        if (selectedBannerId.isEmpty()) {
            ctx.drawText(textRenderer, "No Exploration Wish Banners Discovered Yet!", left + 16, contentY + 8, 0xFFFFD740, true);
            ctx.drawText(textRenderer, "Find Regional Chronicle Banners in chests & right-click them to unlock:", left + 16, contentY + 22, 0xFFCCCCCC, false);
            int hy = contentY + 38;
            for (BannerDef b : BannerRegistry.all()) {
                ctx.drawText(textRenderer, "• " + b.displayName() + ": " + b.explorationHint(), left + 18, hy, b.themeColor() & 0xFFFFFF, false);
                hy += 14;
            }
            ctx.drawText(textRenderer, "Craft Intertwined Fates: 5 Diamonds in a '+' cross on a Crafting Table!", left + 16, top + panelH - 42, 0xFF70D6FF, true);
        } else {
            BannerDef banner = BannerRegistry.get(selectedBannerId);
            PityState.PoolPity pool = data.pity.forKind(banner.kind());
            int hardPity = banner.kind() == BannerDef.BannerKind.WEAPON_EVENT ? 80 : 90;

            // Banner Header Card
            ctx.fill(left + 8, contentY, left + panelW - 8, contentY + 62, 0x881D243B);
            ctx.drawBorder(left + 8, contentY, panelW - 16, 62, banner.themeColor());
            ctx.drawText(textRenderer, banner.displayName(), left + 16, contentY + 6, banner.themeColor() & 0xFFFFFF, true);

            // Chosen 5* Target display + real Weapon Icon / Character Portrait preview!
            String targetId = currentTargetId(banner);
            String targetDisplay;
            if (banner.kind() == BannerDef.BannerKind.STANDARD) {
                targetDisplay = "All Standard 5★ Characters & Weapons";
            } else if (banner.kind() == BannerDef.BannerKind.WEAPON_EVENT) {
                ctx.drawTexture(com.genshincraft.client.skin.CharacterSkinManager.getWeaponIcon(targetId),
                        left + panelW - 112, contentY + 6, 0, 0, 26, 26, 26, 26);
                targetDisplay = "Target 5★: " + WeaponRegistry.get(targetId).displayName()
                        + " (" + (Math.floorMod(targetIndex, banner.featuredFiveStars().size()) + 1) + "/" + banner.featuredFiveStars().size() + ")";
            } else {
                CharacterDef tDef = CharacterRegistry.get(targetId);
                ctx.drawTexture(com.genshincraft.client.skin.CharacterSkinManager.getPortraitForCharacter(targetId),
                        left + panelW - 112, contentY + 6, 0, 0, 26, 26, 26, 26);
                targetDisplay = "★ Target 5★: " + tDef.displayName() + " (" + tDef.element().displayName() + " " + tDef.weaponType().displayName() + ")";
            }
            int tw = textRenderer.getWidth(targetDisplay);
            ctx.drawText(textRenderer, targetDisplay, left + (panelW - tw) / 2, contentY + 32, 0xFFFFD740, true);

            String guaranteeText = banner.kind() == BannerDef.BannerKind.STANDARD
                    ? "Standard Pool"
                    : (pool.fiveStarGuaranteed ? "★ GUARANTEED TARGET!" : "50/50 Active");
            ctx.drawText(textRenderer,
                    "5★ Pity: " + pool.fiveStarPity + "/" + hardPity + " (" + guaranteeText + ")  |  4★ Pity: " + pool.fourStarPity + "/10",
                    left + 16, contentY + 49, 0xFFFFE088, false);

            // Fates & Starglitter bar
            ctx.drawText(textRenderer,
                    "Intertwined Fates: " + fates + "   |   Starglitter: " + data.pity.starglitter + "   |   Stardust: " + data.pity.stardust,
                    left + 12, contentY + 67, 0xFF70D6FF, true);

            // Recent Wish Results Showcase
            NbtCompound res = ClientGenshinState.lastWishResult;
            if (res != null && res.contains("pulls", NbtElement.LIST_TYPE)) {
                NbtList pulls = res.getList("pulls", NbtElement.COMPOUND_TYPE);
                int gridY = contentY + 82;
                int cardW = (panelW - 28) / 2;
                for (int i = 0; i < Math.min(10, pulls.size()); i++) {
                    NbtCompound p = pulls.getCompound(i);
                    int rarity = p.getInt("rarity");
                    String name = p.getString("name");
                    boolean isChar = p.getBoolean("isChar");
                    boolean isNew = p.getBoolean("isNew");
                    int c = p.getInt("c");
                    int refund = p.getInt("refund");

                    int cx = left + 12 + (i % 2) * (cardW + 4);
                    int cy = gridY + (i / 2) * 15;

                    int bg = rarity == 5 ? 0xBB6E4B10 : (rarity == 4 ? 0xBB3B1E66 : 0x991A2B45);
                    int txtCol = rarity == 5 ? 0xFFFFD740 : (rarity == 4 ? 0xFFD499FF : 0xFF88CCFF);
                    ctx.fill(cx, cy, cx + cardW, cy + 13, bg);

                    String suffix = isChar ? (isNew ? " [NEW!]" : (refund > 0 ? " [C6 +" + refund + " Fate]" : " [C" + c + "]")) : "";
                    String line = rarity + "★ " + name + suffix;
                    if (line.length() > 30) line = line.substring(0, 29) + "…";
                    ctx.drawText(textRenderer, line, cx + 4, cy + 3, txtCol, false);
                }
            } else {
                ctx.drawText(textRenderer, "Use < Prev 5★ / Next 5★ > to choose ANY character from this region!",
                        left + 12, contentY + 86, 0xFF99FFCC, false);
                ctx.drawText(textRenderer, "Rates: 5★ 0.6% (Soft Pity 74, Hard 90, 50/50) · 4★ 5.1% (Hard 10)",
                        left + 12, contentY + 100, 0xFFAAAAAA, false);
                ctx.drawText(textRenderer, "Dupes unlock Constellations C1-C6; C6+ refunds Intertwined Fates!",
                        left + 12, contentY + 114, 0xFFAAAAAA, false);
            }
        }

        super.render(ctx, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
