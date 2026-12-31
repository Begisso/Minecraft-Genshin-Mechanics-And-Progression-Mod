package com.genshincraft.client.screen;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.archive.ArchiveCatalog;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.artifact.ArtifactSlot;
import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.character.CharacterSpecialPassives;
import com.genshincraft.character.HoldAttackAndSprintRules;
import com.genshincraft.character.SpecialQuestBuffs;
import com.genshincraft.character.StatType;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.client.sound.GenshinClientSounds;
import com.genshincraft.client.ui.MenuTextRenderer;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import com.genshincraft.item.GenshinGadgetType;
import com.genshincraft.sound.GenshinSounds;
import com.genshincraft.weapon.WeaponDef;
import com.genshincraft.weapon.WeaponRegistry;
import com.genshincraft.world.LocalLegendCatalog;
import com.genshincraft.world.LocalLegendManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * In-game GenshinCraft Archive Screen:
 * Displays ALL Characters, Gear (Weapons, Artifact Sets, Elemental Shields), Gadgets,
 * Mobs, Bosses & Endgame Domains, and all 50 Local Legends.
 *
 * - Discovered entries show full icons, stats, mechanics, counterplay tips, and drop sources.
 * - Undiscovered entries strictly display "???" with a locked silhouette and non-spoilery unlock hint!
 * - Zero ellipsis truncation anywhere (uses MenuTextRenderer exclusively).
 */
public class ArchiveScreen extends Screen {

    private enum ArchiveTab {
        CHARACTERS("Characters"),
        GEAR("Gear"),
        GADGETS("Gadgets"),
        MOBS("Mobs"),
        BOSSES("Bosses"),
        LEGENDS("Legends");

        final String label;
        ArchiveTab(String label) { this.label = label; }
    }

    private enum GearSubTab {
        WEAPONS("Weapons"),
        ARTIFACTS("Artifacts"),
        SHIELDS("Shields");

        final String label;
        GearSubTab(String label) { this.label = label; }
    }

    private enum DiscoveryFilter {
        ALL("All"),
        DISCOVERED("Found"),
        LOCKED("???");

        final String label;
        DiscoveryFilter(String label) { this.label = label; }
    }

    private record EntryRow(
            String id,
            String displayName,
            String subtitle,
            boolean discovered,
            int accentArgb,
            int rarity,
            Identifier iconTex,
            ItemStack itemIcon,
            String searchHaystack,
            Object payload
    ) {}

    private record DetailCard(
            String title,
            String badge,
            int accentArgb,
            int bgArgb,
            List<String> lines,
            int textArgb
    ) {}

    private static final int SIDEBAR_W = 166;
    private static final int DETAIL_GAP = 6;

    private final Screen parent;
    private ArchiveTab activeTab = ArchiveTab.CHARACTERS;
    private GearSubTab gearSubTab = GearSubTab.WEAPONS;
    private DiscoveryFilter discoveryFilter = DiscoveryFilter.ALL;
    private String searchQuery = "";
    private int listPage = 0;
    private String selectedId = "";
    private int detailScrollPx = 0;
    private int detailMaxScrollPx = 0;

    private EditBox searchBox;
    private List<EntryRow> currentEntries = List.of();
    private long lastSyncHash = Long.MIN_VALUE;

    public ArchiveScreen(Screen parent) {
        super(Component.literal("GenshinCraft Archive"));
        this.parent = parent;
    }

    public void refreshAfterSync() {
        PlayerGenshinData data = ClientGenshinState.playerData;
        if (data == null) return;
        long sig = computeArchiveSig(data);
        if (sig != lastSyncHash) {
            lastSyncHash = sig;
            populateWidgets();
        }
    }

    private static long computeArchiveSig(PlayerGenshinData data) {
        if (data == null) return 0L;
        return data.archiveDiscoveryHash() * 31L + data.roster.size();
    }

    private int panelW() { return Math.max(340, Math.min(472, this.width - 10)); }
    private int panelH() { return Math.max(220, Math.min(266, this.height - 10)); }

    private int rowsPerPage(int panelH) {
        int listTopOffset = (activeTab == ArchiveTab.GEAR) ? 74 : 58;
        int availH = panelH - listTopOffset - 26;
        return Math.max(4, Math.min(9, availH / 19));
    }

    @Override
    protected void init() {
        populateWidgets();
    }

    private void populateWidgets() {
        clearWidgets();
        PlayerGenshinData data = ClientGenshinState.playerData;
        if (data != null) {
            lastSyncHash = computeArchiveSig(data);
        }

        int pw = panelW();
        int ph = panelH();
        int left = (this.width - pw) / 2;
        int top = (this.height - ph) / 2;

        // Top 6 Category Tabs
        ArchiveTab[] tabs = ArchiveTab.values();
        int tabX = left + 8;
        int tabY = top + 18;
        int tabGap = 2;
        int totalTabW = pw - 16;
        int tabW = (totalTabW - tabGap * (tabs.length - 1)) / tabs.length;
        for (int i = 0; i < tabs.length; i++) {
            ArchiveTab t = tabs[i];
            int bx = tabX + i * (tabW + tabGap);
            int bw = (i == tabs.length - 1) ? (left + pw - 8 - bx) : tabW;
            Button btn = Button.builder(Component.literal(t.label), b -> {
                activeTab = t;
                listPage = 0;
                selectedId = "";
                detailScrollPx = 0;
                GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
                populateWidgets();
            }).bounds(bx, tabY, bw, 16).build();
            if (t == activeTab) btn.active = false;
            addRenderableWidget(btn);
        }

        // Left Sidebar: Search Box + Discovery Filter Toggle (+ Gear Sub-Tabs)
        int sideX = left + 8;
        int filterW = 42;
        int searchW = SIDEBAR_W - filterW - 2;
        searchBox = new EditBox(this.font, sideX, top + 38, searchW, 14, Component.literal("Search"));
        searchBox.setMaxLength(28);
        searchBox.setHint(Component.literal("Search found"));
        searchBox.setValue(searchQuery);
        searchBox.setResponder(val -> {
            if (!val.equals(searchQuery)) {
                searchQuery = val;
                listPage = 0;
                populateWidgets();
            }
        });
        addRenderableWidget(searchBox);

        addRenderableWidget(Button.builder(Component.literal(discoveryFilter.label), b -> {
            DiscoveryFilter[] allF = DiscoveryFilter.values();
            discoveryFilter = allF[(discoveryFilter.ordinal() + 1) % allF.length];
            listPage = 0;
            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            populateWidgets();
        }).bounds(sideX + searchW + 2, top + 37, filterW, 16).build());

        if (activeTab == ArchiveTab.GEAR) {
            GearSubTab[] subs = GearSubTab.values();
            int subGap = 2;
            int subW = (SIDEBAR_W - subGap * (subs.length - 1)) / subs.length;
            for (int i = 0; i < subs.length; i++) {
                GearSubTab st = subs[i];
                int sx = sideX + i * (subW + subGap);
                int sw = (i == subs.length - 1) ? (sideX + SIDEBAR_W - sx) : subW;
                Button sb = Button.builder(Component.literal(st.label), b -> {
                    gearSubTab = st;
                    listPage = 0;
                    selectedId = "";
                    detailScrollPx = 0;
                    GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
                    populateWidgets();
                }).bounds(sx, top + 55, sw, 14).build();
                if (st == gearSubTab) sb.active = false;
                addRenderableWidget(sb);
            }
        }

        currentEntries = buildFilteredEntries(data);
        if (selectedId.isEmpty() && !currentEntries.isEmpty()) {
            selectedId = currentEntries.get(0).id();
        } else if (!currentEntries.isEmpty()) {
            boolean stillPresent = false;
            for (EntryRow r : currentEntries) {
                if (r.id().equals(selectedId)) { stillPresent = true; break; }
            }
            if (!stillPresent) {
                selectedId = currentEntries.get(0).id();
                detailScrollPx = 0;
            }
        }

        int perPage = rowsPerPage(ph);
        int totalPages = Math.max(1, (currentEntries.size() + perPage - 1) / perPage);
        listPage = Math.max(0, Math.min(listPage, totalPages - 1));
        int start = listPage * perPage;

        int listY = top + (activeTab == ArchiveTab.GEAR ? 72 : 56);
        int btnX = sideX + 20;
        int btnW = SIDEBAR_W - 20;
        for (int i = 0; i < perPage && (start + i) < currentEntries.size(); i++) {
            EntryRow row = currentEntries.get(start + i);
            String label = row.discovered() ? row.displayName() : "???";
            Button btn = Button.builder(Component.literal(label), b -> {
                selectedId = row.id();
                detailScrollPx = 0;
                GenshinClientSounds.playUi(GenshinSounds.UI_CHAR_SELECT);
                populateWidgets();
            }).bounds(btnX, listY + i * 19, btnW, 17).build();
            if (row.id().equals(selectedId)) btn.active = false;
            addRenderableWidget(btn);
        }

        // Bottom Bar: List Pagination + Back/Close
        int botY = top + ph - 22;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> {
            listPage = (listPage - 1 + totalPages) % totalPages;
            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            populateWidgets();
        }).bounds(sideX, botY, 24, 16).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> {
            listPage = (listPage + 1) % totalPages;
            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            populateWidgets();
        }).bounds(sideX + SIDEBAR_W - 24, botY, 24, 16).build());

        addRenderableWidget(Button.builder(Component.literal(parent != null ? "Back" : "Close"), b -> {
            GenshinClientSounds.playUi(GenshinSounds.UI_CONFIRM);
            if (this.minecraft != null) this.minecraft.gui.setScreen(parent);
        }).bounds(left + pw - 58, botY, 50, 16).build());
    }

    private List<EntryRow> buildAllEntriesForActiveTab(PlayerGenshinData data) {
        List<EntryRow> out = new ArrayList<>();
        switch (activeTab) {
            case CHARACTERS -> {
                for (CharacterDef def : CharacterRegistry.all()) {
                    boolean found = data != null && data.roster.containsKey(def.id());
                    String hay = (def.displayName() + " " + def.id() + " " + def.region() + " "
                            + def.element().displayName() + " " + def.weaponType().displayName() + " " + def.rarity() + "*")
                            .toLowerCase(Locale.ROOT);
                    out.add(new EntryRow(
                            def.id(), def.displayName(),
                            def.rarity() + "★ " + def.element().displayName() + " " + def.weaponType().displayName(),
                            found, def.element().argbColor(), def.rarity(),
                            CharacterSkinManager.getPortraitForCharacter(def.id()), ItemStack.EMPTY, hay, def
                    ));
                }
            }
            case GEAR -> {
                switch (gearSubTab) {
                    case WEAPONS -> {
                        for (WeaponDef w : WeaponRegistry.all()) {
                            boolean found = data != null && (data.discoveredWeapons.contains(w.id())
                                    || hasOwnedWeapon(data, w.id()));
                            int col = rarityAccentArgb(w.rarity());
                            String hay = (w.displayName() + " " + w.id() + " " + w.weaponType().displayName() + " "
                                    + w.secondaryStat().label() + " " + w.rarity() + "*").toLowerCase(Locale.ROOT);
                            out.add(new EntryRow(
                                    w.id(), w.displayName(),
                                    w.rarity() + "★ " + w.weaponType().displayName(),
                                    found, col, w.rarity(),
                                    CharacterSkinManager.getWeaponIcon(w.id()), ItemStack.EMPTY, hay, w
                            ));
                        }
                    }
                    case ARTIFACTS -> {
                        for (ArtifactSet set : ArtifactSet.values()) {
                            boolean found = data != null && (data.discoveredArtifactSets.contains(set.id())
                                    || hasOwnedArtifactSet(data, set));
                            String hay = (set.displayName() + " " + set.id() + " " + set.twoPieceDesc() + " "
                                    + set.fourPieceDesc()).toLowerCase(Locale.ROOT);
                            out.add(new EntryRow(
                                    set.id(), set.displayName(), "Artifact Set",
                                    found, set.color(), 5,
                                    CharacterSkinManager.getArtifactIcon(set, ArtifactSlot.FLOWER), ItemStack.EMPTY, hay, set
                            ));
                        }
                    }
                    case SHIELDS -> {
                        for (ArchiveCatalog.ShieldEntry sh : ArchiveCatalog.allShields()) {
                            boolean found = data != null && data.discoveredShields.contains(sh.id());
                            String hay = (sh.displayName() + " " + sh.id() + " " + sh.element().displayName()
                                    + " " + sh.craftMaterial()).toLowerCase(Locale.ROOT);
                            out.add(new EntryRow(
                                    sh.id(), sh.displayName(), sh.element().displayName() + " Shield",
                                    found, 0xFF000000 | sh.accentRgb(), 4,
                                    null, new ItemStack(ArchiveCatalog.shieldItemFor(sh.id())), hay, sh
                            ));
                        }
                    }
                }
            }
            case GADGETS -> {
                for (GenshinGadgetType gt : GenshinGadgetType.values()) {
                    boolean found = data != null && data.discoveredGadgets.contains(gt.itemId);
                    Identifier tex = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/item/" + gt.itemId + ".png");
                    String hay = (gt.displayName + " " + gt.itemId + " " + gt.region + " " + gt.effectSummary)
                            .toLowerCase(Locale.ROOT);
                    out.add(new EntryRow(
                            gt.itemId, gt.displayName, gt.region + " Gadget",
                            found, 0xFF000000 | gt.accentRgb, 5,
                            tex, ItemStack.EMPTY, hay, gt
                    ));
                }
            }
            case MOBS -> {
                for (ArchiveCatalog.MobEntry mob : ArchiveCatalog.allMobs()) {
                    boolean found = data != null && data.discoveredMobs.contains(mob.id());
                    String hay = (mob.displayName() + " " + mob.id() + " " + mob.element().displayName()
                            + " " + mob.attackType()).toLowerCase(Locale.ROOT);
                    out.add(new EntryRow(
                            mob.id(), mob.displayName(), mob.attackType(),
                            found, 0xFF000000 | mob.accentRgb(), 3,
                            CharacterSkinManager.getElementIcon(mob.element()), ItemStack.EMPTY, hay, mob
                    ));
                }
            }
            case BOSSES -> {
                for (ArchiveCatalog.BossEntry boss : ArchiveCatalog.allBosses()) {
                    boolean found = data != null && data.discoveredBosses.contains(boss.id());
                    String hay = (boss.displayName() + " " + boss.id() + " " + boss.category() + " "
                            + boss.element().displayName()).toLowerCase(Locale.ROOT);
                    out.add(new EntryRow(
                            boss.id(), boss.displayName(), boss.category(),
                            found, 0xFF000000 | boss.accentRgb(), 5,
                            CharacterSkinManager.getElementIcon(boss.element()), ItemStack.EMPTY, hay, boss
                    ));
                }
            }
            case LEGENDS -> {
                for (LocalLegendManager.LegendType leg : LocalLegendManager.LegendType.values()) {
                    boolean found = data != null && data.discoveredLocalLegends.contains(leg.id);
                    LocalLegendCatalog.LegendProfile prof = LocalLegendCatalog.profileFor(leg);
                    String hay = (leg.displayName + " " + leg.id + " " + leg.region + " " + leg.tier.label + " "
                            + leg.element.displayName() + " " + prof.archetype()).toLowerCase(Locale.ROOT);
                    out.add(new EntryRow(
                            leg.id, leg.displayName, "[" + leg.tier.label + "] " + leg.region + " · " + prof.archetype(),
                            found, 0xFF000000 | leg.rgb, 5,
                            CharacterSkinManager.getElementIcon(leg.element), ItemStack.EMPTY, hay, leg
                    ));
                }
            }
        }
        return out;
    }

    private List<EntryRow> buildFilteredEntries(PlayerGenshinData data) {
        List<EntryRow> all = buildAllEntriesForActiveTab(data);
        String q = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);
        List<EntryRow> filtered = new ArrayList<>();
        for (EntryRow r : all) {
            if (discoveryFilter == DiscoveryFilter.DISCOVERED && !r.discovered()) continue;
            if (discoveryFilter == DiscoveryFilter.LOCKED && r.discovered()) continue;
            if (!q.isEmpty()) {
                // Never allow searching undiscovered names to spoil "???" entries!
                if (!r.discovered()) {
                    if (!"???".contains(q) && !"locked".contains(q)) continue;
                } else if (!r.searchHaystack().contains(q)) {
                    continue;
                }
            }
            filtered.add(r);
        }
        return filtered;
    }

    private static boolean hasOwnedWeapon(PlayerGenshinData data, String weaponId) {
        if (data == null || weaponId == null) return false;
        for (var w : data.weapons.values()) {
            if (weaponId.equals(w.weaponId)) return true;
        }
        return false;
    }

    private static boolean hasOwnedArtifactSet(PlayerGenshinData data, ArtifactSet set) {
        if (data == null || set == null) return false;
        for (var a : data.artifacts.values()) {
            if (a.set == set) return true;
        }
        return false;
    }

    private static int rarityAccentArgb(int rarity) {
        return switch (rarity) {
            case 5 -> 0xFFFFC857;
            case 4 -> 0xFFC57BFF;
            default -> 0xFF66C8FF;
        };
    }

    private int[] computeOverallCounts(PlayerGenshinData data) {
        int total = CharacterRegistry.count()
                + WeaponRegistry.all().size()
                + ArtifactSet.values().length
                + ArchiveCatalog.allShields().size()
                + GenshinGadgetType.values().length
                + ArchiveCatalog.allMobs().size()
                + ArchiveCatalog.allBosses().size()
                + LocalLegendManager.LegendType.values().length;
        if (data == null) return new int[]{0, total};
        int found = data.roster.size();
        for (WeaponDef w : WeaponRegistry.all()) {
            if (data.discoveredWeapons.contains(w.id()) || hasOwnedWeapon(data, w.id())) found++;
        }
        for (ArtifactSet s : ArtifactSet.values()) {
            if (data.discoveredArtifactSets.contains(s.id()) || hasOwnedArtifactSet(data, s)) found++;
        }
        for (ArchiveCatalog.ShieldEntry sh : ArchiveCatalog.allShields()) {
            if (data.discoveredShields.contains(sh.id())) found++;
        }
        for (GenshinGadgetType gt : GenshinGadgetType.values()) {
            if (data.discoveredGadgets.contains(gt.itemId)) found++;
        }
        for (ArchiveCatalog.MobEntry m : ArchiveCatalog.allMobs()) {
            if (data.discoveredMobs.contains(m.id())) found++;
        }
        for (ArchiveCatalog.BossEntry b : ArchiveCatalog.allBosses()) {
            if (data.discoveredBosses.contains(b.id())) found++;
        }
        for (LocalLegendManager.LegendType leg : LocalLegendManager.LegendType.values()) {
            if (data.discoveredLocalLegends.contains(leg.id)) found++;
        }
        return new int[]{found, total};
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY == 0) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        int pw = panelW();
        int ph = panelH();
        int left = (this.width - pw) / 2;
        int detailX = left + 8 + SIDEBAR_W + DETAIL_GAP;
        if (mouseX >= detailX) {
            if (detailMaxScrollPx > 0) {
                detailScrollPx = Math.max(0, Math.min(detailMaxScrollPx, detailScrollPx - (int) Math.round(scrollY * 18.0)));
                return true;
            }
        } else {
            int perPage = rowsPerPage(ph);
            int totalPages = Math.max(1, (currentEntries.size() + perPage - 1) / perPage);
            if (totalPages > 1) {
                listPage = (listPage + (scrollY < 0 ? 1 : -1) + totalPages) % totalPages;
                populateWidgets();
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    protected void extractBlurredBackground(GuiGraphicsExtractor g) {}

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        g.fill(0, 0, this.width, this.height, 0xAA0A0D16);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        PlayerGenshinData data = ClientGenshinState.playerData;
        int pw = panelW();
        int ph = panelH();
        int left = (this.width - pw) / 2;
        int top = (this.height - ph) / 2;

        g.fill(left, top, left + pw, top + ph, 0xF4121622);
        g.outline(left, top, pw, ph, 0xFFFFC857);

        // Header + Completion Counter
        int[] overall = computeOverallCounts(data);
        List<EntryRow> activeAll = buildAllEntriesForActiveTab(data);
        int tabFound = 0;
        for (EntryRow r : activeAll) if (r.discovered()) tabFound++;
        String catLabel = activeTab == ArchiveTab.GEAR ? gearSubTab.label : activeTab.label;
        MenuTextRenderer.drawFit(g, font, "✦ GenshinCraft Archive", left + 8, top + 6, 150, 0xFFFFD966, true);
        String statsStr = catLabel + ": " + tabFound + "/" + activeAll.size()
                + "   ·   Total: " + overall[0] + "/" + overall[1];
        int statsW = Math.min(pw - 170, font.width(statsStr) + 4);
        MenuTextRenderer.drawFit(g, font, statsStr, left + pw - 8 - statsW, top + 6, statsW, 0xFF9EE8FF, false);

        // Vertical Divider between Sidebar & Detail Pane
        int divX = left + 8 + SIDEBAR_W + 3;
        g.fill(divX, top + 36, divX + 1, top + ph - 6, 0x44FFFFFF);

        // Left Sidebar Entry Icons & Page Indicator
        int sideX = left + 8;
        int perPage = rowsPerPage(ph);
        int totalPages = Math.max(1, (currentEntries.size() + perPage - 1) / perPage);
        int curPage = Math.max(0, Math.min(listPage, totalPages - 1));
        int start = curPage * perPage;
        int listY = top + (activeTab == ArchiveTab.GEAR ? 72 : 56);

        for (int i = 0; i < perPage && (start + i) < currentEntries.size(); i++) {
            EntryRow row = currentEntries.get(start + i);
            int ry = listY + i * 19;
            boolean sel = row.id().equals(selectedId);
            if (row.discovered()) {
                int border = sel ? 0xFFFFFFFF : row.accentArgb();
                g.fill(sideX, ry, sideX + 17, ry + 17, 0xFF1C2336);
                g.outline(sideX, ry, 17, 17, border);
                drawRowIcon(g, row, sideX + 1, ry + 1, 15);
            } else {
                g.fill(sideX, ry, sideX + 17, ry + 17, 0xFF0E111B);
                g.outline(sideX, ry, 17, 17, sel ? 0xFFFFD966 : 0xFF475068);
                MenuTextRenderer.drawCenteredFit(g, font, "?", sideX, ry + 5, 17, 0xFF8C96AE, true);
            }
        }

        if (currentEntries.isEmpty()) {
            MenuTextRenderer.drawCenteredFit(g, font, "No matching entries", sideX, listY + 28, SIDEBAR_W, 0xFF8E9AB2, false);
        }

        String pageStr = (curPage + 1) + " / " + totalPages;
        MenuTextRenderer.drawCenteredFit(g, font, pageStr, sideX + 26, top + ph - 18, SIDEBAR_W - 52, 0xFFD0D8E8, false);

        // Right Detail Pane
        int detailX = left + 8 + SIDEBAR_W + DETAIL_GAP;
        int detailY = top + 37;
        int detailW = (left + pw - 8) - detailX;
        int detailH = (top + ph - 26) - detailY;

        EntryRow selected = null;
        for (EntryRow r : currentEntries) {
            if (r.id().equals(selectedId)) { selected = r; break; }
        }
        if (selected != null) {
            renderDetailPane(g, detailX, detailY, detailW, detailH, selected);
        } else {
            g.fill(detailX, detailY, detailX + detailW, detailY + detailH, 0x99161C2C);
            g.outline(detailX, detailY, detailW, detailH, 0x44FFFFFF);
            MenuTextRenderer.drawCenteredFit(g, font, "Select an Archive entry on the left",
                    detailX + 8, detailY + detailH / 2 - 4, detailW - 16, 0xFFAAB4CA, false);
        }

        // Bottom Tip beside Back Button
        MenuTextRenderer.drawFit(g, font, "Scroll right pane to read full details · /genshin archive",
                detailX, top + ph - 18, detailW - 56, 0xFF96AAC8, false);

        super.extractRenderState(g);
    }

    private void drawRowIcon(GuiGraphicsExtractor g, EntryRow row, int x, int y, int size) {
        if (row.itemIcon() != null && !row.itemIcon().isEmpty()) {
            g.fakeItem(row.itemIcon(), x, y);
        } else if (row.iconTex() != null) {
            g.blit(GuiPipeline.TEXTURED, row.iconTex(), x, y, 0f, 0f, size, size, size, size);
        }
    }

    private void renderDetailPane(GuiGraphicsExtractor g, int x, int y, int w, int h, EntryRow row) {
        g.fill(x, y, x + w, y + h, 0xBB161C2C);
        g.outline(x, y, w, h, row.discovered() ? row.accentArgb() : 0xFF475068);

        if (!row.discovered()) {
            renderLockedDetail(g, x, y, w, h);
            return;
        }

        // Header Box (34px tall)
        int hdrH = 36;
        g.fill(x + 1, y + 1, x + w - 1, y + hdrH, 0xAA1F273D);
        g.fill(x + 1, y + hdrH, x + w - 1, y + hdrH + 1, (row.accentArgb() & 0x00FFFFFF) | 0x88000000);

        int iconBox = 28;
        int ix = x + 6;
        int iy = y + 4;
        g.fill(ix, iy, ix + iconBox, iy + iconBox, 0xFF101522);
        g.outline(ix, iy, iconBox, iconBox, row.accentArgb());
        if (row.itemIcon() != null && !row.itemIcon().isEmpty()) {
            g.fakeItem(row.itemIcon(), ix + 6, iy + 6);
        } else if (row.iconTex() != null) {
            g.blit(GuiPipeline.TEXTURED, row.iconTex(), ix + 2, iy + 2, 0f, 0f, iconBox - 4, iconBox - 4, iconBox - 4, iconBox - 4);
        }

        int tx = ix + iconBox + 6;
        int tw = (x + w - 6) - tx;
        MenuTextRenderer.drawFit(g, font, row.displayName(), tx, y + 6, tw, row.accentArgb(), true);
        MenuTextRenderer.drawFit(g, font, row.subtitle(), tx, y + 18, tw, 0xFFD2DCEB, false);

        // Scrollable Detail Cards below Header
        int viewTop = y + hdrH + 4;
        int viewBottom = y + h - 4;
        int viewH = Math.max(20, viewBottom - viewTop);
        int cardW = w - 14; // leaves 4px right scrollbar margin
        int innerTextW = cardW - 10;

        List<DetailCard> cards = buildDetailCards(row, innerTextW);
        int gap = 4;
        int totalH = 0;
        int[] heights = new int[cards.size()];
        for (int i = 0; i < cards.size(); i++) {
            DetailCard c = cards.get(i);
            int lh = Math.max(1, c.lines().size()) * 9;
            int ch = 15 + lh + 4;
            heights[i] = ch;
            totalH += ch + (i < cards.size() - 1 ? gap : 0);
        }

        detailMaxScrollPx = Math.max(0, totalH - viewH);
        detailScrollPx = Math.max(0, Math.min(detailScrollPx, detailMaxScrollPx));

        g.enableScissor(x + 2, viewTop, x + w - 2, viewBottom);
        int drawY = viewTop - detailScrollPx;
        for (int i = 0; i < cards.size(); i++) {
            DetailCard c = cards.get(i);
            int ch = heights[i];
            if (drawY + ch >= viewTop && drawY <= viewBottom) {
                int cx = x + 5;
                g.fill(cx, drawY, cx + cardW, drawY + ch, c.bgArgb());
                g.outline(cx, drawY, cardW, ch, (c.accentArgb() & 0x00FFFFFF) | 0x88000000);
                g.fill(cx, drawY, cx + 2, drawY + ch, c.accentArgb());

                int badgeW = (c.badge() == null || c.badge().isEmpty()) ? 0 : (font.width(c.badge()) + 8);
                MenuTextRenderer.drawFit(g, font, c.title(), cx + 5, drawY + 4, cardW - badgeW - 10, c.accentArgb(), true);
                if (badgeW > 0) {
                    int bx = cx + cardW - badgeW - 3;
                    g.fill(bx, drawY + 3, bx + badgeW, drawY + 12, 0x8810141F);
                    MenuTextRenderer.drawCenteredFit(g, font, c.badge(), bx + 2, drawY + 4, badgeW - 4, 0xFFE6EEFF, false);
                }

                int ly = drawY + 15;
                for (String line : c.lines()) {
                    MenuTextRenderer.drawFit(g, font, line, cx + 5, ly, innerTextW, c.textArgb(), false);
                    ly += 9;
                }
            }
            drawY += ch + gap;
        }
        g.disableScissor();

        // Scrollbar Indicator when scrollable
        if (detailMaxScrollPx > 0) {
            int barX = x + w - 5;
            g.fill(barX, viewTop, barX + 3, viewBottom, 0x44FFFFFF);
            int thumbH = Math.max(16, (int) Math.round(viewH * (viewH / (double) Math.max(viewH, totalH))));
            int thumbY = viewTop + (int) Math.round((viewH - thumbH) * (detailScrollPx / (double) detailMaxScrollPx));
            g.fill(barX, thumbY, barX + 3, thumbY + thumbH, row.accentArgb());
        }
    }

    private void renderLockedDetail(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        detailMaxScrollPx = 0;
        detailScrollPx = 0;

        int boxSz = 44;
        int bx = x + (w - boxSz) / 2;
        int by = y + 22;
        g.fill(bx, by, bx + boxSz, by + boxSz, 0xFF0C101A);
        g.outline(bx, by, boxSz, boxSz, 0xFF5A647E);
        MenuTextRenderer.drawCenteredFit(g, font, "???", bx, by + 18, boxSz, 0xFF9EA8C2, true);

        MenuTextRenderer.drawCenteredFit(g, font, "???", x + 12, by + boxSz + 10, w - 24, 0xFFFFD966, true);
        MenuTextRenderer.drawCenteredFit(g, font, "Undiscovered Archive Entry", x + 12, by + boxSz + 24, w - 24, 0xFFAAB4CA, false);

        String hint = switch (activeTab) {
            case CHARACTERS -> "Obtain this character via Wishes or Statue of the Seven Oculi to unlock their full profile, kit, passives, and constellations.";
            case GEAR -> switch (gearSubTab) {
                case WEAPONS -> "Obtain this weapon via Wishes or forge it with a Boss Prototype Billet to unlock its stats and passive details.";
                case ARTIFACTS -> "Collect any piece of this Artifact Set from mobs, Night Artifact Trees, Strongbox, or Artifact Shaper to unlock.";
                case SHIELDS -> "Craft or hold this Elemental Shield in your inventory to unlock its recipe and elemental blocking specs.";
            };
            case GADGETS -> "Defeat Local Legends or Bosses (10% random drop chance) or obtain this Genshin Gadget to unlock its adapted abilities.";
            case MOBS -> "Encounter, fight, or defeat this mob in the world to unlock its elemental attack type, innate aura, and drops.";
            case BOSSES -> "Encounter this Boss or step into its Endgame Domain / Artifact Tree challenge to unlock its mechanics and rewards.";
            case LEGENDS -> "Spot, challenge, or defeat this rare 5,000 HP Local Legend in the world or Stygian Domain to unlock its signature mechanics & counterplay!";
        };

        int cardX = x + 14;
        int cardY = by + boxSz + 42;
        int cardW = w - 28;
        g.fill(cardX, cardY, cardX + cardW, cardY + 56, 0xAA101524);
        g.outline(cardX, cardY, cardW, 56, 0x555E6B88);
        MenuTextRenderer.drawWrappedNoEllipsis(g, font, hint, cardX + 7, cardY + 7, cardW - 14, 5, 9, 0xFFCFD8EA, false);
    }

    private List<DetailCard> buildDetailCards(EntryRow row, int maxPx) {
        List<DetailCard> cards = new ArrayList<>();
        Object payload = row.payload();

        if (payload instanceof CharacterDef def) {
            int elCol = def.element().argbColor();
            List<String> overview = new ArrayList<>();
            overview.addAll(wrap("Region: " + def.region() + " · Role: " + def.role().label()
                    + " · Scales: " + def.scalingStat().name(), maxPx));
            overview.addAll(wrap(String.format("Lv.90 Base: HP %.0f · ATK %.1f · DEF %.1f · Asc: %s (+%s)",
                    def.hpLv90(), def.atkLv90(), def.defLv90(),
                    def.ascensionStat().label(), formatStatBonus(def.ascensionStat(), def.ascensionStatMax())), maxPx));
            cards.add(new DetailCard("Overview & Base Stats", def.rarity() + "★", elCol, 0xBB192235, overview, 0xFFE4ECF8));

            cards.add(new DetailCard("Elemental Skill — " + def.skillName(),
                    String.format("%.1fs CD", def.skillCooldownTicks() / 20.0), elCol, 0xBB182436,
                    wrap(def.skillDesc(), maxPx), 0xFFD8F0FF));

            cards.add(new DetailCard("Elemental Burst — " + def.burstName(),
                    def.burstEnergyCost() + " Energy", 0xFFFFD740, 0xBB231E18,
                    wrap(def.burstDesc(), maxPx), 0xFFFFF0CC));

            List<String> passives = new ArrayList<>();
            passives.addAll(wrap("A1 · " + def.a1Name() + ": " + def.a1Desc(), maxPx));
            passives.addAll(wrap("A4 · " + def.a4Name() + ": " + def.a4Desc(), maxPx));
            String util = CharacterSpecialPassives.specialPassiveDescription(def.id());
            if (!util.isEmpty()) passives.addAll(wrap("Utility: " + util, maxPx));
            String sprint = HoldAttackAndSprintRules.sprintLabel(def.id());
            if (!sprint.isEmpty()) passives.addAll(wrap("Sprint: " + sprint, maxPx));
            String hex = SpecialQuestBuffs.hexereiDescription(def.id());
            if (!hex.isEmpty()) passives.addAll(wrap("Hexerei: " + hex, maxPx));
            cards.add(new DetailCard("Ascension & Utility Passives", "A1 / A4", 0xFF7BFF9A, 0xBB142422, passives, 0xFFD8F5E0));

            String[] cNames = def.constellationNames();
            String[] cDescs = def.constellationDescs();
            if (cNames != null && cDescs != null) {
                List<String> cLines = new ArrayList<>();
                for (int i = 0; i < Math.min(cNames.length, cDescs.length); i++) {
                    cLines.addAll(wrap("C" + (i + 1) + " · " + cNames[i] + ": " + cDescs[i], maxPx));
                }
                cards.add(new DetailCard("Constellations (C1–C6)", "C1–C6", 0xFFC58BFF, 0xBB1E182C, cLines, 0xFFEAD8FF));
            }
        } else if (payload instanceof WeaponDef w) {
            int col = rarityAccentArgb(w.rarity());
            List<String> stats = new ArrayList<>();
            stats.addAll(wrap(String.format("Type: %s · Base ATK: %.1f (Lv.1) -> %.1f (Lv.90)",
                    w.weaponType().displayName(), w.baseAtkLv1(), w.baseAtkLv90()), maxPx));
            stats.addAll(wrap("Secondary Stat: " + w.secondaryStat().label() + " ("
                    + formatStatBonus(w.secondaryStat(), w.secondaryLv1()) + " -> "
                    + formatStatBonus(w.secondaryStat(), w.secondaryLv90()) + ")", maxPx));
            stats.addAll(wrap("Obtain: " + (w.craftableWithBillet()
                    ? "Forge with Prototype " + w.weaponType().displayName() + " Billet + Iron/Coal Blocks"
                    : "Wishes (Weapon / Character / Standard Banners)"), maxPx));
            cards.add(new DetailCard("Weapon Specifications", w.rarity() + "★", col, 0xBB1A2236, stats, 0xFFE4ECF8));

            List<String> pas = new ArrayList<>();
            pas.addAll(wrap(w.passiveDesc(), maxPx));
            pas.addAll(wrap("Refinement R1 -> R5 (" + w.passiveStat().label() + "): "
                    + formatStatBonus(w.passiveStat(), w.passiveR1()) + " -> "
                    + formatStatBonus(w.passiveStat(), w.passiveR5()), maxPx));
            cards.add(new DetailCard("Passive — " + w.passiveName(), "R1–R5", 0xFF72E8FF, 0xBB162432, pas, 0xFFD8F4FF));
        } else if (payload instanceof ArtifactSet set) {
            cards.add(new DetailCard("2-Piece Set Bonus", "2pc", set.color(), 0xBB1A2236,
                    wrap(set.twoPieceDesc(), maxPx), 0xFFE6F0FF));
            cards.add(new DetailCard("4-Piece Set Bonus", "4pc", 0xFFFFD740, 0xBB231E18,
                    wrap(set.fourPieceDesc(), maxPx), 0xFFFFF0CC));
            cards.add(new DetailCard("How to Obtain", "Sources", 0xFF88EEBB, 0xBB142422,
                    wrap("Drops from overworld/endgame mobs, Monumental Night Artifact Trees (5× loot on Abyssal Moon), Artifact Strongbox (3 -> 1), and Artifact Shaper (Sanctifying Elixir).", maxPx),
                    0xFFD8F5E4));
        } else if (payload instanceof ArchiveCatalog.ShieldEntry sh) {
            int col = 0xFF000000 | sh.accentRgb();
            cards.add(new DetailCard("Elemental Shield Properties", sh.element().displayName(), col, 0xBB192235,
                    wrap(sh.mechanics(), maxPx), 0xFFE4F0FF));
            cards.add(new DetailCard("Crafting Recipe", sh.craftMaterial(), 0xFFFFD740, 0xBB231E18,
                    wrap(sh.recipeHint() + ". Note: While blocking with a shield item, Basic & Hold attacks are disabled; armor & Protection enchantments also reinforce Genshin shields!", maxPx),
                    0xFFFFF0CC));
        } else if (payload instanceof GenshinGadgetType gt) {
            int col = 0xFF000000 | gt.accentRgb;
            String cd = String.format("%.1fs CD", gt.cooldownTicks / 20.0);
            cards.add(new DetailCard("What It Does (Right-Click)", cd, col, 0xBB192235,
                    wrap(gt.effectSummary, maxPx), 0xFFE8F4FF));
            cards.add(new DetailCard("GenshinCraft Adaptation", gt.region, 0xFF88EECC, 0xBB142424,
                    wrap(gt.adaptationNote, maxPx), 0xFFD6F6EA));
            cards.add(new DetailCard("How to Obtain", "10% Drop", 0xFFFFD740, 0xBB231E18,
                    wrap("10% chance to drop a random Genshin Impact Gadget from EVERY defeated Local Legend or Boss (Ender Dragon, Wither, Warden, Elder Guardian, Stygian bosses).", maxPx),
                    0xFFFFEECC));
        } else if (payload instanceof ArchiveCatalog.MobEntry mob) {
            int col = 0xFF000000 | mob.accentRgb();
            List<String> info = new ArrayList<>();
            info.addAll(wrap("Attack Element: " + mob.attackType() + " · Innate Aura: " + mob.innateAura(), maxPx));
            info.addAll(wrap(mob.mechanics(), maxPx));
            cards.add(new DetailCard("Elemental Behavior & Mechanics", mob.element().displayName(), col, 0xBB192235,
                    info, 0xFFE6F0FF));
            cards.add(new DetailCard("Notable Drops", "Loot", 0xFFFFD740, 0xBB231E18,
                    wrap(mob.drops(), maxPx), 0xFFFFF0CC));
        } else if (payload instanceof ArchiveCatalog.BossEntry boss) {
            int col = 0xFF000000 | boss.accentRgb();
            cards.add(new DetailCard("Boss Overview & Mechanics", boss.hpLabel(), col, 0xBB1B2034,
                    wrap(boss.mechanics(), maxPx), 0xFFE8F0FF));
            cards.add(new DetailCard("Counterplay & Strategy", boss.element().displayName(), 0xFF7BFFAA, 0xBB142622,
                    wrap(boss.counterTip(), maxPx), 0xFFD8F6E2));
            cards.add(new DetailCard("Rewards & Drops", "Boss Loot", 0xFFFFD740, 0xBB241E16,
                    wrap(boss.rewards(), maxPx), 0xFFFFF0CC));
        } else if (payload instanceof LocalLegendManager.LegendType leg) {
            LocalLegendCatalog.LegendProfile prof = LocalLegendCatalog.profileFor(leg);
            int col = 0xFF000000 | leg.rgb;
            boolean duo = LocalLegendManager.isDuoLegend(leg);
            String hpBadge = duo ? "5,000 HP (2×2,500 Duo)" : "5,000 HP";
            List<String> mech = new ArrayList<>();
            mech.addAll(wrap("Category: " + leg.tier.label + " · " + prof.archetype() + " (" + leg.region + " · " + leg.element.displayName() + ")", maxPx));
            mech.addAll(wrap("Special Bar: " + formatBarKind(prof), maxPx));
            mech.addAll(wrap(prof.mechanicSummary(), maxPx));
            cards.add(new DetailCard("What It Is & Does", hpBadge, col, 0xBB1B2034, mech, 0xFFEAF2FF));

            cards.add(new DetailCard("Counterplay Tip", "Weakness", 0xFF7BFFAA, 0xBB142622,
                    wrap(prof.counterTip(), maxPx), 0xFFD8F6E2));

            var moves = com.genshincraft.world.LocalLegendMovesetCatalog.movesFor(leg);
            if (!moves.isEmpty()) {
                List<String> moveLines = new ArrayList<>();
                for (int i = 0; i < moves.size(); i++) {
                    var mv = moves.get(i);
                    moveLines.addAll(wrap((i + 1) + ". " + mv.name() + " [" + mv.element().displayName() + "]: " + mv.shortDesc(), maxPx));
                }
                cards.add(new DetailCard("Full 4-Move Attack Kit", moves.size() + " Attacks", 0xFF8CE4FF, 0xBB162234,
                        moveLines, 0xFFDCEEFF));
            }

            String habitat = LocalLegendManager.isFontaineUnderwaterLegend(leg)
                    ? "Habitat: Underwater Only (Oceans / Deep Water — Fontaine)"
                    : "Habitat: Land / World (" + leg.region + ")";
            cards.add(new DetailCard("Rewards & Spawning", "10% Gadget", 0xFFFFD740, 0xBB241E16,
                    wrap(habitat + " · Drops: 3× Random 5★ Artifacts · 1× Dust of Enlightenment (substat reroll feather) · Massive thematic mob materials · 10% chance for a random Genshin Gadget! (Aggro 2× range through walls; despawns 1 MC week after last combat.)", maxPx),
                    0xFFFFF0CC));
        }

        return cards;
    }

    private static String formatBarKind(LocalLegendCatalog.LegendProfile prof) {
        return switch (prof.barKind()) {
            case WILD_HUNT_GRAY_HP -> "Wild Hunt Gray Max-HP Bar (fills right-to-left in Grief-Stricken: 65% base / 90% Ascendant Gleam)";
            case HIT_SHIELD -> prof.wardHitCount() + "-Hit Elemental Reflection Shell";
            case VOID_WARD -> prof.wardHitCount() + "-Hit Nightsoul Void Ward Barrier";
            case ELEMENTAL_SHIELD -> (prof.initialShieldElement() != null ? prof.initialShieldElement().displayName() : "Elemental")
                    + " Shield (" + Math.round(prof.initialShieldHp()) + " Shield HP)";
            case PARRY_COUNTER -> "Parry Counter Window (Block w/ Shield to Deflect & Stun)";
            case CHARGE_INTERRUPT -> "Interruptible Charge / Stealth Bar";
            case ADAPTATION -> "Elemental Adaptation Meter (Resists element after 4 hits)";
            case STACK_METER -> "Stack / Curse / Bond of Life Meter";
            case DUO_SYNC -> "Paired Tethered Duo / Clone Synchronization";
            case RAGE_GAUGE -> "Escalating Phase / Rage Gauge";
            case NONE -> "Standard Local Legend";
        };
    }

    private static String formatStatBonus(StatType st, double val) {
        if (!st.isPercentage()) {
            return String.format("%.0f", val);
        }
        return String.format("%.1f%%", val * 100.0);
    }

    private List<String> wrap(String text, int maxPx) {
        return MenuTextRenderer.wrapWords(this.font, text, maxPx);
    }
}
