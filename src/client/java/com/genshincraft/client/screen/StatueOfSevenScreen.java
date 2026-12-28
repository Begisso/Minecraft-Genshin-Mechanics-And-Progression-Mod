package com.genshincraft.client.screen;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.client.sound.GenshinClientSounds;
import com.genshincraft.client.ui.ClientRecipeGridTooltip;
import com.genshincraft.item.CraftableRecipeCatalog;
import com.genshincraft.sound.GenshinSounds;
import com.genshincraft.data.GenshinWorldData;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.progression.TravelerOculiProgression;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Statue of the Seven UI:
 * - Stored Party Healing & Revive (strictly blocked during combat; max capacity scales with ALL
 *   obtained Traveler elements & constellations!).
 * - Waypoint Teleport list across Overworld, Nether, End, and ANY modded dimension (range &
 *   cross-dim unlocks scale with Statue Resonance Level Lv.1..10!).
 * - 7-Element Oculi & Traveler Mastery dashboard showing exact milestones (20 / 40 / 60 / 80 / 100 / 120 / 140).
 */
public class StatueOfSevenScreen extends Screen {
    private enum Mode { TELEPORT, OCULI }

    private final String interactedStatueId;
    private Mode mode = Mode.TELEPORT;
    private int scroll = 0;
    private EditBox renameBox;

    private boolean playedOpenSound = false;

    public StatueOfSevenScreen(String interactedStatueId) {
        super(Component.literal("Statue of the Seven"));
        this.interactedStatueId = interactedStatueId == null ? "" : interactedStatueId;
    }

    private boolean isStandingAtStatue() {
        return !interactedStatueId.isEmpty();
    }

    @Override
    protected void init() {
        if (!playedOpenSound) {
            playedOpenSound = true;
            GenshinClientSounds.playUi(GenshinSounds.UI_STATUE_OPEN);
        }
        populateWidgets();
    }

    @Override
    public void onClose() {
        GenshinClientSounds.playUi(GenshinSounds.UI_STATUE_CLOSE);
        super.onClose();
    }

    public void refreshAfterSync() {
        clearWidgets();
        populateWidgets();
    }

    private int panelWidth() {
        return Math.max(260, Math.min(430, this.width - 16));
    }

    private int panelHeight() {
        return Math.max(180, Math.min(254, this.height - 14));
    }

    private void populateWidgets() {
        PlayerGenshinData data = ClientGenshinState.playerData;
        if (data == null) return;

        int panelW = panelWidth();
        int panelH = panelHeight();
        int left = (this.width - panelW) / 2;
        int top = (this.height - panelH) / 2;

        // Top mode tabs + Close
        int tabY = top + 40;
        Button tpTab = Button.builder(Component.literal("Waypoints & Teleport"), b -> {
            mode = Mode.TELEPORT;
            scroll = 0;
            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            refreshAfterSync();
        }).bounds(left + 8, tabY, 132, 16).build();
        if (mode == Mode.TELEPORT) tpTab.active = false;
        addRenderableWidget(tpTab);

        Button ocTab = Button.builder(Component.literal("Oculi & Mastery"), b -> {
            mode = Mode.OCULI;
            scroll = 0;
            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            refreshAfterSync();
        }).bounds(left + 144, tabY, 120, 16).build();
        if (mode == Mode.OCULI) ocTab.active = false;
        addRenderableWidget(ocTab);

        // Stored Healing button (only enabled when standing at a Statue & NOT in combat!)
        boolean inCombat = data.combatSwapLockTicks > 0 && (this.minecraft == null || this.minecraft.player == null || !this.minecraft.player.isCreative());
        String healLbl = !isStandingAtStatue() ? "Visit Statue to Heal"
                : (inCombat ? "In Combat (Locked)" : "✦ Heal & Revive Party");
        Button healBtn = Button.builder(Component.literal(fit(healLbl, 134)), b ->
                sendAction("STATUE_HEAL", "", "", 0)
        ).bounds(left + panelW - 144, top + 18, 136, 18).build();
        healBtn.active = isStandingAtStatue() && !inCombat && data.statueStoredHeal >= 0.5f;
        addRenderableWidget(healBtn);

        addRenderableWidget(Button.builder(Component.literal("Close"), b -> onClose())
                .bounds(left + panelW - 54, top + panelH - 22, 46, 16).build());
        addRenderableWidget(Button.builder(Component.literal("Chars [C]"), b -> {
            if (this.minecraft != null) this.minecraft.gui.setScreen(new CharacterMenuScreen());
        }).bounds(left + 8, top + panelH - 22, 66, 16).build());

        if (mode == Mode.TELEPORT) {
            List<GenshinWorldData.StatueRecord> statues = ClientGenshinState.worldStatues.getStatues();
            int listTop = top + 62;
            int listBottom = top + panelH - (isStandingAtStatue() ? 46 : 28);
            int rowH = 24;
            int visible = Math.max(1, (listBottom - listTop) / rowH);
            int maxScroll = Math.max(0, statues.size() - visible);
            scroll = Math.max(0, Math.min(scroll, maxScroll));

            int mastery = TravelerOculiProgression.computeTravelerMasteryPoints(data);
            String curDim = (this.minecraft != null && this.minecraft.player != null)
                    ? this.minecraft.player.level().dimension().identifier().toString()
                    : TravelerOculiProgression.DIM_OVERWORLD;
            double px = (this.minecraft != null && this.minecraft.player != null) ? this.minecraft.player.getX() : 0;
            double py = (this.minecraft != null && this.minecraft.player != null) ? this.minecraft.player.getY() : 64;
            double pz = (this.minecraft != null && this.minecraft.player != null) ? this.minecraft.player.getZ() : 0;

            for (int i = 0; i < visible && (scroll + i) < statues.size(); i++) {
                GenshinWorldData.StatueRecord rec = statues.get(scroll + i);
                int ry = listTop + i * rowH;
                boolean isHere = rec.id().toString().equals(interactedStatueId);
                var valid = TravelerOculiProgression.validateTeleport(
                        mastery, inCombat, curDim, px, py, pz,
                        rec.dimensionId(), rec.x() + 0.5, rec.y() + 1.0, rec.z() + 0.5);
                String btnTxt = isHere ? "Here" : (valid.allowed() ? "Teleport" : "Locked");
                Button tpBtn = Button.builder(Component.literal(btnTxt), b -> {
                    sendAction("STATUE_TELEPORT", "", rec.id().toString(), 0);
                    onClose();
                }).bounds(left + panelW - 70, ry + 3, 62, 18).build();
                tpBtn.active = !isHere && valid.allowed();
                addRenderableWidget(tpBtn);
            }

            if (maxScroll > 0) {
                addRenderableWidget(Button.builder(Component.literal("▲"), b -> {
                    scroll = Math.max(0, scroll - 1);
                    refreshAfterSync();
                }).bounds(left + panelW - 96, tabY, 20, 16).build());
                addRenderableWidget(Button.builder(Component.literal("▼"), b -> {
                    scroll = Math.min(maxScroll, scroll + 1);
                    refreshAfterSync();
                }).bounds(left + panelW - 74, tabY, 20, 16).build());
            }

            // Rename box when standing directly at a Statue of the Seven!
            if (isStandingAtStatue()) {
                GenshinWorldData.StatueRecord cur = findInteractedStatue(statues);
                int ry = top + panelH - 42;
                renameBox = new EditBox(this.font, left + 8, ry, panelW - 86, 16, Component.literal("Statue Name"));
                renameBox.setMaxLength(32);
                renameBox.setValue(cur != null ? cur.name() : "Statue of the Seven");
                addRenderableWidget(renameBox);
                addRenderableWidget(Button.builder(Component.literal("Rename"), b -> {
                    if (renameBox != null && !renameBox.getValue().isBlank()) {
                        sendAction("STATUE_RENAME", interactedStatueId, renameBox.getValue().trim(), 0);
                    }
                }).bounds(left + panelW - 74, ry, 66, 16).build());
            } else {
                renameBox = null;
            }
        } else {
            renameBox = null;
        }
    }

    private GenshinWorldData.StatueRecord findInteractedStatue(List<GenshinWorldData.StatueRecord> statues) {
        for (GenshinWorldData.StatueRecord r : statues) {
            if (r.id().toString().equals(interactedStatueId)) return r;
        }
        return null;
    }

    private void sendAction(String action, String targetId, String extraId, int value) {
        GenshinClientSounds.playUi(GenshinSounds.UI_CONFIRM);
        ClientPlayNetworking.send(new GenshinNetworking.CharacterActionPayload(action, targetId, extraId, value));
    }

    @Override
    protected void extractBlurredBackground(GuiGraphicsExtractor g) {
        // Zero Gaussian menu blur!
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        g.fill(0, 0, this.width, this.height, 0xAA08101C);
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

        g.fill(left, top, left + panelW, top + panelH, 0xF2101A28);
        g.outline(left, top, panelW, panelH, 0xFF55E0FF);

        int mastery = TravelerOculiProgression.computeTravelerMasteryPoints(data);
        int statueLvl = TravelerOculiProgression.statueLevel(mastery);
        float maxHeal = TravelerOculiProgression.statueMaxStoredHeal(mastery);
        double maxDist = TravelerOculiProgression.statueTeleportMaxDistance(mastery);

        // Header with official Statue of the Seven icon
        g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.STATUE_OF_THE_SEVEN_ICON,
                left + 8, top + 6, 0f, 0f, 24, 24, 24, 24);
        String title = "Statue of the Seven — Resonance Lv." + statueLvl + "/10";
        g.text(font, fit(title, panelW - 185), left + 36, top + 7, 0xFF77F0FF, true);

        String rangeStr = Double.isInfinite(maxDist) ? "UNLIMITED · ALL/MODDED DIMS"
                : (String.format("%.0fm", maxDist) + (statueLvl >= 5 ? " · Nether/End Cross-Dim" : " · Overworld"));
        String sub = "Traveler Mastery " + mastery + "/49 · Range: " + rangeStr;
        g.text(font, fit(sub, panelW - 185), left + 36, top + 19, 0xFFC8E8F8, false);

        // Stored Healing Pool progress bar (top right, above Heal button)
        int barW = 136;
        int barX = left + panelW - 144;
        int barY = top + 6;
        float healRatio = Math.max(0f, Math.min(1f, data.statueStoredHeal / Math.max(1f, maxHeal)));
        g.fill(barX, barY, barX + barW, barY + 9, 0xFF1A2838);
        g.fill(barX + 1, barY + 1, barX + 1 + (int) ((barW - 2) * healRatio), barY + 8, 0xFF44E6A8);
        String healPoolStr = String.format("Pool: %.0f / %.0f HP", data.statueStoredHeal, maxHeal);
        g.text(font, healPoolStr, barX + (barW - font.width(healPoolStr)) / 2, barY + 1, 0xFFFFFFFF, true);

        g.fill(left + 6, top + 58, left + panelW - 6, top + 59, 0x4455E0FF);

        if (mode == Mode.TELEPORT) {
            renderTeleportList(g, left, top, panelW, panelH, data, mastery);
        } else {
            renderOculiMastery(g, left, top, panelW, panelH, data, mastery, statueLvl);
        }

        super.extractRenderState(g);
    }

    private void renderTeleportList(GuiGraphicsExtractor g, int left, int top, int panelW, int panelH,
                                    PlayerGenshinData data, int mastery) {
        List<GenshinWorldData.StatueRecord> statues = ClientGenshinState.worldStatues.getStatues();
        int listTop = top + 62;
        int listBottom = top + panelH - (isStandingAtStatue() ? 46 : 28);
        int rowH = 24;
        int visible = Math.max(1, (listBottom - listTop) / rowH);

        if (statues.isEmpty()) {
            String msg = "No Statues of the Seven deployed yet! Craft one in a Crafting Table:";
            g.text(font, fit(msg, panelW - 20), left + Math.max(10, (panelW - font.width(msg)) / 2), listTop + 8, 0xFFFFD966, true);
            CraftableRecipeCatalog.RecipeCard statueCard = CraftableRecipeCatalog.findById("statue_of_the_seven");
            if (statueCard != null) {
                int gridW = ClientRecipeGridTooltip.interactiveGridWidth();
                int gridX = left + (panelW - gridW) / 2;
                int gridY = listTop + 26;
                int mx = (this.minecraft != null && this.minecraft.getWindow() != null)
                        ? (int) Math.round(this.minecraft.mouseHandler.getScaledXPos(this.minecraft.getWindow())) : -1000;
                int my = (this.minecraft != null && this.minecraft.getWindow() != null)
                        ? (int) Math.round(this.minecraft.mouseHandler.getScaledYPos(this.minecraft.getWindow())) : -1000;
                g.fill(gridX - 8, gridY - 6, gridX + gridW + 8, gridY + ClientRecipeGridTooltip.interactiveGridHeight() + 18, 0xAA141E30);
                g.outline(gridX - 8, gridY - 6, gridW + 16, ClientRecipeGridTooltip.interactiveGridHeight() + 24, statueCard.accentArgb());
                ItemStack hov = ClientRecipeGridTooltip.drawInteractiveGrid(g, font, statueCard, gridX, gridY, mx, my);
                String subTip = "Hover any slot to see item name";
                g.text(font, subTip, left + (panelW - font.width(subTip)) / 2,
                        gridY + ClientRecipeGridTooltip.interactiveGridHeight() + 6, 0xFF9FB8D4, false);
                if (!hov.isEmpty()) {
                    ClientRecipeGridTooltip.drawMiniItemTooltip(g, font, hov, mx, my, this.width, this.height);
                }
            }
            return;
        }

        boolean inCombat = data.combatSwapLockTicks > 0 && (this.minecraft == null || this.minecraft.player == null || !this.minecraft.player.isCreative());
        String curDim = (this.minecraft != null && this.minecraft.player != null)
                ? this.minecraft.player.level().dimension().identifier().toString()
                : TravelerOculiProgression.DIM_OVERWORLD;
        double px = (this.minecraft != null && this.minecraft.player != null) ? this.minecraft.player.getX() : 0;
        double py = (this.minecraft != null && this.minecraft.player != null) ? this.minecraft.player.getY() : 64;
        double pz = (this.minecraft != null && this.minecraft.player != null) ? this.minecraft.player.getZ() : 0;

        for (int i = 0; i < visible && (scroll + i) < statues.size(); i++) {
            GenshinWorldData.StatueRecord rec = statues.get(scroll + i);
            int ry = listTop + i * rowH;
            boolean isHere = rec.id().toString().equals(interactedStatueId);
            var valid = TravelerOculiProgression.validateTeleport(
                    mastery, inCombat, curDim, px, py, pz,
                    rec.dimensionId(), rec.x() + 0.5, rec.y() + 1.0, rec.z() + 0.5);

            g.fill(left + 8, ry, left + panelW - 74, ry + rowH - 2, isHere ? 0xCC163448 : 0xAA162030);
            g.outline(left + 8, ry, panelW - 82, rowH - 2, isHere ? 0xFF66EEFF : (valid.allowed() ? 0xFF3A5A78 : 0xFF553338));

            g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.STATUE_OF_THE_SEVEN_ICON,
                    left + 11, ry + 3, 0f, 0f, 16, 16, 16, 16);

            int textMaxW = panelW - 110;
            g.text(font, fit(rec.name() + " [" + GenshinWorldData.shortDimName(rec.dimensionId()) + "]", textMaxW),
                    left + 30, ry + 2, isHere ? 0xFF77FFFF : 0xFFE8F4FF, true);

            String distStr;
            if (!curDim.equals(rec.dimensionId())) {
                distStr = "Cross-Dimension · (" + rec.x() + ", " + rec.y() + ", " + rec.z() + ")";
            } else {
                double d = Math.sqrt(Math.pow(rec.x() - px, 2) + Math.pow(rec.y() - py, 2) + Math.pow(rec.z() - pz, 2));
                distStr = String.format("%.0fm · (%d, %d, %d)", d, rec.x(), rec.y(), rec.z());
            }
            String subLine = (!isHere && !valid.allowed()) ? valid.reason() : distStr;
            int subCol = (!isHere && !valid.allowed()) ? 0xFFFF8877 : 0xFFA8C4D8;
            g.text(font, fit(subLine, textMaxW), left + 30, ry + 12, subCol, false);
        }
    }

    private void renderOculiMastery(GuiGraphicsExtractor g, int left, int top, int panelW, int panelH,
                                    PlayerGenshinData data, int mastery, int statueLvl) {
        int y = top + 64;
        g.text(font, fit("Unlock Traveler Elements (20 Oculi) & Constellations (40/60/80/100/120/140):", panelW - 16),
                left + 8, y, 0xFFFFE088, true);
        y += 13;

        Element[] seven = Element.sevenElements();
        int rowH = 19;
        for (int i = 0; i < seven.length; i++) {
            Element el = seven[i];
            int ry = y + i * rowH;
            int count = data.getOculiCount(el);
            String travId = TravelerOculiProgression.travelerIdFor(el);
            CharacterInstance ci = data.roster.get(travId);
            boolean unlocked = ci != null;
            int cLvl = unlocked ? ci.constellation : -1;
            int nextGoal = TravelerOculiProgression.nextOculiMilestone(count, unlocked);

            g.fill(left + 8, ry, left + panelW - 8, ry + rowH - 2, unlocked ? 0xAA162638 : 0x88141824);
            Identifier ocTex = CharacterSkinManager.getOculusIcon(el);
            g.blit(GuiPipeline.TEXTURED, ocTex, left + 11, ry + 1, 0f, 0f, 15, 15, 15, 15);

            String name = TravelerOculiProgression.oculusName(el);
            String status = unlocked ? ("Traveler (" + el.displayName() + ") C" + cLvl) : "Locked (Need 20)";
            String prog = nextGoal > 0 ? (count + "/" + nextGoal) : (count + " ★MAX");
            int pts = unlocked ? (1 + cLvl) : 0;

            g.text(font, name, left + 30, ry + 5, el.argbColor(), true);
            g.text(font, fit(status, 150), left + 115, ry + 5, unlocked ? 0xFF99FFCC : 0xFF99AABB, false);
            String rightTxt = prog + " (+" + pts + " pts)";
            g.text(font, rightTxt, left + panelW - 12 - font.width(rightTxt), ry + 5,
                    unlocked ? 0xFFFFE066 : 0xFFAAAAAA, false);
        }

        int footY = top + panelH - 36;
        String tierInfo = statueLvl >= 10
                ? "★ MAX Lv.10: Deploy Statues & Teleport from/to ANY dimension (including modded)!"
                : (statueLvl >= 5
                ? "✦ Mid Lv." + statueLvl + ": Nether & End cross-dim TP active! Reach 47 pts for All/Modded Dims."
                : "Lv." + statueLvl + ": Reach 18 pts (Lv.5) for Nether/End TP · 47 pts (Lv.10) for All/Modded Dims!");
        g.text(font, fit(tierInfo, panelW - 16), left + 8, footY, 0xFF77EEFF, false);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (renameBox != null && renameBox.isFocused()) {
            if (event.key() == 256) { // ESC
                renameBox.setFocused(false);
                return true;
            }
            if (event.key() == 257 && !renameBox.getValue().isBlank()) { // ENTER
                sendAction("STATUE_RENAME", interactedStatueId, renameBox.getValue().trim(), 0);
                renameBox.setFocused(false);
                return true;
            }
            if (renameBox.keyPressed(event)) return true;
        }
        return super.keyPressed(event);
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

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
