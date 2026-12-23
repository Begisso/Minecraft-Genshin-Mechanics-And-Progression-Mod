package com.genshincraft.client.screen;

import com.genshincraft.artifact.ArtifactGenerator;
import com.genshincraft.artifact.ArtifactInstance;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.artifact.ArtifactSlot;
import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.character.CharacterSpecialPassives;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.character.HoldAttackAndSprintRules;
import com.genshincraft.character.StatType;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.GenshinCraftClient;
import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.client.sound.GenshinClientSounds;
import com.genshincraft.sound.GenshinSounds;
import com.genshincraft.client.ui.InlineIconTextRenderer;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.economy.GoldMoraEconomy;
import com.genshincraft.economy.MinecraftProgressionMaterials;
import com.genshincraft.element.Element;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.network.GenshinServerHandler;
import com.genshincraft.weapon.WeaponDef;
import com.genshincraft.weapon.WeaponInstance;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Razor-sharp (zero blur, pixel-fitted text, zero overlap!) Character, Party, Weapons, Artifacts,
 * Talents (with official Talent icons), and Constellations GUI for Minecraft 26.4.1.
 */
public class CharacterMenuScreen extends Screen {
    private enum Tab { OVERVIEW, WEAPONS, ARTIFACTS, TALENTS, CONSTELLATIONS, TEAMS }
    private enum ArtifactSubTab { EQUIP, ENHANCE, STRONGBOX, CREATIVE }

    private static final int BAG_GRID_COLS = 6;
    private static final int BAG_GRID_ROWS = 4;
    private static final int BAG_GRID_PER_PAGE = BAG_GRID_COLS * BAG_GRID_ROWS;
    private static final int CREATIVE_GRID_COLS = 8;
    private static final int CREATIVE_GRID_ROWS = 3;
    private static final int CREATIVE_GRID_PER_PAGE = CREATIVE_GRID_COLS * CREATIVE_GRID_ROWS;

    private String selectedCharId;
    private Tab activeTab = Tab.OVERVIEW;
    private ArtifactSubTab artifactSubTab = ArtifactSubTab.EQUIP;
    private int rosterPage = 0;
    private int elementFilterIdx = 0;
    private String searchQuery = "";
    private String presetNameDraft = "";
    private EditBox searchBox;
    private EditBox presetNameBox;
    private int listScroll = 0;
    private int artifactGridPage = 0;
    private int strongboxSetIdx = 0;
    private int selectedEnhanceSlot = 0;
    private boolean filterBagBySlot = true;
    private int creativeSetPage = 0;
    private int creativeSetIdx = 0;
    private int creativeSlotIdx = 0;
    private int creativeMainStatIdx = 0;
    private boolean creativeMaxLevel = true;
    private int creativeRarity = 5;
    private final List<ArtifactGridTile> activeBagGridTiles = new ArrayList<>();
    private final List<CreativeSetTile> activeCreativeSetTiles = new ArrayList<>();
    private boolean playedOpenSound = false;

    private boolean isCreativePlayer() {
        return this.minecraft != null && this.minecraft.player != null && this.minecraft.player.isCreative();
    }

    public CharacterMenuScreen() {
        super(Component.literal("GenshinCraft — Characters & Party"));
        PlayerGenshinData data = ClientGenshinState.playerData;
        this.selectedCharId = data != null ? data.getActiveCharacter().characterId : "traveler_anemo";
    }

    @Override
    protected void init() {
        if (!playedOpenSound) {
            playedOpenSound = true;
            GenshinClientSounds.playUi(GenshinSounds.UI_CHAR_OPEN);
        }
        populateWidgets();
    }

    @Override
    public void onClose() {
        GenshinClientSounds.playUi(GenshinSounds.UI_CHAR_CLOSE);
        super.onClose();
    }

    public void refreshAfterSync() {
        boolean searchHadFocus = (searchBox != null && searchBox.isFocused());
        boolean presetHadFocus = (presetNameBox != null && presetNameBox.isFocused());
        clearWidgets();
        populateWidgets();
        if (searchHadFocus && searchBox != null) {
            setFocused(searchBox);
            searchBox.setFocused(true);
        } else if (presetHadFocus && presetNameBox != null) {
            setFocused(presetNameBox);
            presetNameBox.setFocused(true);
        }
    }

    private Element currentElementFilter() {
        if (elementFilterIdx <= 0) return null;
        Element[] seven = Element.sevenElements();
        return seven[(elementFilterIdx - 1) % seven.length];
    }

    private List<String> filteredRoster(PlayerGenshinData data) {
        Element filter = currentElementFilter();
        String q = searchQuery == null ? "" : searchQuery.trim().toLowerCase(java.util.Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String cid : data.roster.keySet()) {
            CharacterDef d = CharacterRegistry.get(cid);
            if (filter != null && d.element() != filter) continue;
            if (!q.isEmpty()) {
                String hay = (d.displayName() + " " + cid + " " + d.element().displayName()
                        + " " + d.weaponType().displayName() + " " + d.region() + " " + d.rarity() + "*")
                        .toLowerCase(java.util.Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            out.add(cid);
        }
        return out;
    }

    private static final int SIDEBAR_CONTENT_W = 108;
    private static final int SIDEBAR_DIVIDER_X = 118;
    private static final int CONTENT_START_X = 123;

    private int panelWidth() {
        return Math.max(120, Math.min(474, this.width - 12));
    }

    private int panelHeight() {
        return Math.max(120, Math.min(256, this.height - 12));
    }

    private int rosterPerPage(int top, int panelH) {
        int pageY = top + panelH - 22;
        int listY = top + 53;
        return Math.max(4, Math.min(8, (pageY - listY - 2) / 20));
    }

    private void populateWidgets() {
        activeBagGridTiles.clear();
        activeCreativeSetTiles.clear();
        PlayerGenshinData data = ClientGenshinState.playerData;
        if (data == null) return;
        if (!data.roster.containsKey(selectedCharId)) {
            selectedCharId = data.getActiveCharacter().characterId;
        }
        CharacterInstance ci = data.roster.get(selectedCharId);
        CharacterDef def = ci.def();

        int panelW = panelWidth();
        int panelH = panelHeight();
        int left = (this.width - panelW) / 2;
        int top = (this.height - panelH) / 2;

        // === LEFT ROSTER SIDEBAR: LIVE CHARACTER SEARCH + ELEMENT FILTER + PORTRAIT ICON BUTTONS ===
        searchBox = new EditBox(this.font, left + 6, top + 18, SIDEBAR_CONTENT_W, 14, Component.literal("Search"));
        searchBox.setMaxLength(28);
        searchBox.setHint(Component.literal("Search char..."));
        searchBox.setValue(searchQuery);
        searchBox.setResponder(val -> {
            if (!val.equals(searchQuery)) {
                searchQuery = val;
                rosterPage = 0;
                refreshAfterSync();
            }
        });
        addRenderableWidget(searchBox);

        Element filter = currentElementFilter();
        String filterText = filter == null ? "El: ALL" : "El: " + filter.displayName();
        int filterBtnX = filter == null ? (left + 6) : (left + 22);
        int filterBtnW = filter == null ? SIDEBAR_CONTENT_W : (SIDEBAR_CONTENT_W - 16);
        addRenderableWidget(Button.builder(Component.literal(fit(filterText, filterBtnW - 6)), b -> {
            elementFilterIdx = (elementFilterIdx + 1) % 8;
            rosterPage = 0;
            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            refreshAfterSync();
        }).bounds(filterBtnX, top + 34, filterBtnW, 15).build());

        List<String> owned = filteredRoster(data);
        int perPage = rosterPerPage(top, panelH);
        int totalPages = Math.max(1, (owned.size() + perPage - 1) / perPage);
        rosterPage = Math.max(0, Math.min(rosterPage, totalPages - 1));
        int startIdx = rosterPage * perPage;

        int listY = top + 53;
        int charBtnX = left + 26; // Leaves 20px on the left for crisp 18x18 rarity-framed character portrait icon!
        int charBtnW = SIDEBAR_CONTENT_W - 20;
        for (int i = 0; i < perPage && (startIdx + i) < owned.size(); i++) {
            String cid = owned.get(startIdx + i);
            CharacterDef itemDef = CharacterRegistry.get(cid);
            int partyIdx = findPartyIndex(data, cid);
            String prefix = partyIdx >= 0 ? "[" + (partyIdx + 1) + "] " : "";
            String label = fit(prefix + itemDef.displayName(), charBtnW - 6);
            Button btn = Button.builder(Component.literal(label), b -> {
                selectedCharId = cid;
                listScroll = 0;
                GenshinClientSounds.playUi(GenshinSounds.UI_CHAR_SELECT);
                refreshAfterSync();
            }).bounds(charBtnX, listY + i * 20, charBtnW, 18).build();
            if (cid.equals(selectedCharId)) {
                btn.active = false;
            }
            addRenderableWidget(btn);
        }

        int pageY = top + panelH - 22;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> {
            rosterPage = (rosterPage - 1 + totalPages) % totalPages;
            refreshAfterSync();
        }).bounds(left + 6, pageY, 24, 16).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> {
            rosterPage = (rosterPage + 1) % totalPages;
            refreshAfterSync();
        }).bounds(left + 6 + SIDEBAR_CONTENT_W - 24, pageY, 24, 16).build());

        // === RIGHT CONTENT AREA ===
        int contentX = left + CONTENT_START_X;
        int contentW = panelW - CONTENT_START_X - 6;

        // Top Tabs (evenly fitted across contentW — now including Teams Presets!)
        Tab[] tabs = Tab.values();
        String[] tabNames = {"Stats", "Weapon", "Artifacts", "Talents", "Const.", "Teams"};
        int tabGap = 2;
        int tabW = (contentW - tabGap * (tabs.length - 1)) / tabs.length;
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            int bx = contentX + i * (tabW + tabGap);
            int bw = (i == tabs.length - 1) ? (contentX + contentW - bx) : tabW;
            Button tabBtn = Button.builder(Component.literal(fit(tabNames[i], bw - 4)), b -> {
                activeTab = t;
                listScroll = 0;
                GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
                refreshAfterSync();
            }).bounds(bx, top + 6, bw, 18).build();
            if (t == activeTab) {
                tabBtn.active = false;
            }
            addRenderableWidget(tabBtn);
        }

        // Bottom Party Assign + Statues Teleport + Wish Bar
        int assignY = top + panelH - 23;
        int wishW = 46;
        int statueW = 54;
        int slotGap = 2;
        int slotW = Math.min(48, (contentW - wishW - statueW - 8 - slotGap * 3) / 4);
        for (int s = 0; s < 4; s++) {
            int slot = s;
            addRenderableWidget(Button.builder(Component.literal(fit("Set [" + (slot + 1) + "]", slotW - 4)), b ->
                    sendAction("ASSIGN_PARTY", selectedCharId, "", slot)
            ).bounds(contentX + s * (slotW + slotGap), assignY, slotW, 18).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Statues"), b ->
                sendAction("STATUE_REQUEST_SYNC", "", "", 1)
        ).bounds(contentX + contentW - wishW - statueW - 3, assignY, statueW, 18).build());
        addRenderableWidget(Button.builder(Component.literal("Wish"), b -> {
            if (this.minecraft != null) this.minecraft.gui.setScreen(new WishScreen(""));
        }).bounds(contentX + contentW - wishW, assignY, wishW, 18).build());

        int bodyY = top + 28;
        switch (activeTab) {
            case OVERVIEW -> {
                int btnColW = 132;
                int btnX = contentX + contentW - btnColW;
                addRenderableWidget(Button.builder(Component.literal("+1 Quartz"), b -> sendAction("LEVEL_UP", selectedCharId, "", 1))
                        .bounds(btnX, bodyY, 64, 18).build());
                addRenderableWidget(Button.builder(Component.literal("+5 Quartz"), b -> sendAction("LEVEL_UP", selectedCharId, "", 5))
                        .bounds(btnX + 67, bodyY, 65, 18).build());

                if (ci.canLevelBreak()) {
                    int nextCap = ci.level == 90 ? 95 : 100;
                    int starCost = ci.netherStarsForLevelBreak();
                    String brkLbl = fit("★ Lv." + nextCap + " (" + starCost + " Star)", btnColW - 8);
                    addRenderableWidget(Button.builder(Component.literal(brkLbl),
                                    b -> sendAction("LEVEL_BREAK", selectedCharId, "", 0))
                            .bounds(btnX, bodyY + 20, btnColW, 18).build());
                } else if (ci.hasUnlockedAlternateSkin()) {
                    String outfitTxt = ci.useAlternateSkin
                            ? "★ Outfit: " + com.genshincraft.character.AlternateSkinRegistry.outfitName(ci.characterId)
                            : "★ Outfit: Default (Switch)";
                    addRenderableWidget(Button.builder(Component.literal(fit(outfitTxt, btnColW - 8)),
                                    b -> sendAction("TOGGLE_SKIN", selectedCharId, "", 0))
                            .bounds(btnX, bodyY + 20, btnColW, 18).build());
                } else {
                    int lapisReq = MinecraftProgressionMaterials.ascensionLapisBlockCost(ci.ascension);
                    String ascLbl = ci.canAscend()
                            ? (lapisReq > 0 ? "★ Ascend (" + lapisReq + " Lapis)" : "★ Ascend!")
                            : "Ascension " + ci.ascension + "/6";
                    addRenderableWidget(Button.builder(Component.literal(fit(ascLbl, btnColW - 8)),
                                    b -> sendAction("ASCEND", selectedCharId, "", 0))
                            .bounds(btnX, bodyY + 20, btnColW, 18).build());
                }

                // 4-Tier Gem Crafting (3->1) + Dust of Azoth Powder Element Conversion!
                int craftW = 68;
                int convW = 82;
                int gx = contentX + contentW - craftW - convW - 3;
                addRenderableWidget(Button.builder(Component.literal(fit("Craft 3->1", craftW - 4)),
                                b -> sendAction("CRAFT_GEM_TIER", selectedCharId, "", -1))
                        .bounds(gx, bodyY + 141, craftW, 15).build());
                addRenderableWidget(Button.builder(Component.literal(fit("Powder Conv", convW - 4)),
                                b -> sendAction("CONVERT_GEM_POWDER", selectedCharId, "", -1))
                        .bounds(gx + craftW + 3, bodyY + 141, convW, 15).build());
            }
            case WEAPONS -> {
                WeaponInstance eq = ci.equippedWeaponUuid == null ? null : data.weapons.get(ci.equippedWeaponUuid);
                if (eq != null) {
                    int btnRowY = bodyY + 41;
                    int gap = 3;
                    int innerW = contentW - 6;
                    int w1 = innerW * 24 / 100;
                    int w2 = innerW * 25 / 100;
                    int w3 = innerW * 27 / 100;
                    int w4 = innerW - w1 - w2 - w3 - gap * 3;

                    Button lvGlow = Button.builder(Component.literal(fit("+5 (Glow)", w1 - 4)),
                                    b -> sendAction("LEVEL_WEAPON", selectedCharId, eq.uuid.toString(), 5))
                            .bounds(contentX + 3, btnRowY, w1, 17).build();
                    if (eq.level >= 90 || eq.canAscend()) lvGlow.active = false;
                    addRenderableWidget(lvGlow);

                    Button lvAmeth = Button.builder(Component.literal(fit("+6 (Ameth)", w2 - 4)),
                                    b -> sendAction("LEVEL_WEAPON_AMETHYST", selectedCharId, eq.uuid.toString(), 6))
                            .bounds(contentX + 3 + w1 + gap, btnRowY, w2, 17).build();
                    if (eq.level >= 90 || eq.canAscend()) lvAmeth.active = false;
                    addRenderableWidget(lvAmeth);

                    String ascLbl = eq.canAscend() ? "★ Ascend!" : ("Asc " + eq.ascension + "/6");
                    Button ascBtn = Button.builder(Component.literal(fit(ascLbl, w3 - 4)),
                                    b -> sendAction("ASCEND_WEAPON", selectedCharId, eq.uuid.toString(), 0))
                            .bounds(contentX + 3 + w1 + gap + w2 + gap, btnRowY, w3, 17).build();
                    if (!eq.canAscend()) ascBtn.active = false;
                    addRenderableWidget(ascBtn);

                    int dupes = countUnequippedWeaponDupes(data, eq);
                    String refLbl = eq.refinement >= 5 ? "Max R5" : ("R" + eq.refinement + "->" + (eq.refinement + 1) + " (" + dupes + ")");
                    Button refBtn = Button.builder(Component.literal(fit(refLbl, w4 - 4)),
                                    b -> sendAction("REFINE_WEAPON", selectedCharId, eq.uuid.toString(), 1))
                            .bounds(contentX + 3 + w1 + gap + w2 + gap + w3 + gap, btnRowY, w4, 17).build();
                    if (eq.refinement >= 5) refBtn.active = false;
                    addRenderableWidget(refBtn);
                }

                List<WeaponInstance> compatible = sortedCompatibleWeapons(data, ci);
                int rowY = bodyY + 77;
                int rowStep = 19;
                int visibleSlots = Math.max(3, Math.min(6, (assignY - 4 - rowY) / rowStep));
                int maxShow = Math.min(visibleSlots, compatible.size());
                int start = Math.max(0, Math.min(listScroll, Math.max(0, compatible.size() - visibleSlots)));
                boolean needsScroll = compatible.size() > visibleSlots;
                int listBtnX = contentX + 40; // Room for 19px weapon icon + 17px owner portrait badge!
                int listBtnW = contentW - 40 - (needsScroll ? 22 : 0);

                for (int i = 0; i < maxShow; i++) {
                    WeaponInstance w = compatible.get(start + i);
                    WeaponDef wDef = w.def();
                    String ownerId = ownerIdOfWeapon(data, w.uuid);
                    boolean equippedHere = ci.characterId.equals(ownerId);
                    String ownerTag = ownerId.isEmpty() ? ""
                            : (equippedHere ? "[EQ] " : "[" + shortCharName(CharacterRegistry.get(ownerId).displayName()) + "] ");
                    String prefix = ownerTag + wDef.rarity() + "★ ";
                    String suffix = " Lv." + w.level + "/" + w.maxLevelForAscension() + " R" + w.refinement;
                    String btnTxt = fitMiddle(prefix, wDef.displayName(), suffix, listBtnW - 6);
                    Button wBtn = Button.builder(Component.literal(btnTxt),
                                    b -> sendAction("EQUIP_WEAPON", selectedCharId, w.uuid.toString(), 0))
                            .bounds(listBtnX, rowY + i * rowStep, listBtnW, 17).build();
                    if (equippedHere) wBtn.active = false;
                    addRenderableWidget(wBtn);
                }
                if (needsScroll) {
                    int scrollX = contentX + contentW - 20;
                    addRenderableWidget(Button.builder(Component.literal("^"), b -> {
                        listScroll = Math.max(0, listScroll - 3);
                        refreshAfterSync();
                    }).bounds(scrollX, rowY, 20, 17).build());
                    addRenderableWidget(Button.builder(Component.literal("v"), b -> {
                        listScroll = Math.min(compatible.size() - 1, listScroll + 3);
                        refreshAfterSync();
                    }).bounds(scrollX, rowY + (visibleSlots - 1) * rowStep, 20, 17).build());
                }
            }
            case ARTIFACTS -> {
                boolean creative = isCreativePlayer();
                if (artifactSubTab == ArtifactSubTab.CREATIVE && !creative) {
                    artifactSubTab = ArtifactSubTab.EQUIP;
                }
                ArtifactSubTab[] subTabs = creative
                        ? new ArtifactSubTab[]{ArtifactSubTab.EQUIP, ArtifactSubTab.ENHANCE, ArtifactSubTab.STRONGBOX, ArtifactSubTab.CREATIVE}
                        : new ArtifactSubTab[]{ArtifactSubTab.EQUIP, ArtifactSubTab.ENHANCE, ArtifactSubTab.STRONGBOX};
                String[] subNames = creative
                        ? new String[]{"1. Equip Grid", "2. Level Up", "3. Strongbox", "4. Creative All"}
                        : new String[]{"1. Equip Grid", "2. Level Up", "3. Strongbox (3->1)"};
                int subGap = 3;
                int subCount = subTabs.length;
                int subW = (contentW - subGap * (subCount - 1)) / subCount;
                for (int i = 0; i < subCount; i++) {
                    ArtifactSubTab st = subTabs[i];
                    int sx = contentX + i * (subW + subGap);
                    int bw = (i == subCount - 1) ? (contentX + contentW - sx) : subW;
                    Button sb = Button.builder(Component.literal(fit(subNames[i], bw - 6)), b -> {
                        artifactSubTab = st;
                        listScroll = 0;
                        artifactGridPage = 0;
                        refreshAfterSync();
                    }).bounds(sx, bodyY, bw, 16).build();
                    if (st == artifactSubTab) sb.active = false;
                    addRenderableWidget(sb);
                }

                int subBodyY = bodyY + 21;
                switch (artifactSubTab) {
                    case EQUIP -> {
                        int leftColW = 114;
                        int rightColX = contentX + leftColW + 6;
                        int rightColW = contentW - leftColW - 6;

                        // Left: 5 clickable Artifact Slot cards (selecting a slot filters the Grid!)
                        for (int s = 0; s < 5; s++) {
                            int slotIdx = s;
                            ArtifactSlot slot = ArtifactSlot.byIndex(s);
                            UUID eqId = ci.equippedArtifactUuids[s];
                            ArtifactInstance eqArt = eqId == null ? null : data.artifacts.get(eqId);
                            String btnLbl;
                            if (eqArt != null) {
                                btnLbl = fit(slotShort(slot) + " +" + eqArt.level + " " + shortStat(eqArt.mainStat), leftColW - 24);
                            } else {
                                btnLbl = fit(slotDisplay(slot) + ": Empty", leftColW - 24);
                            }
                            Button slotBtn = Button.builder(Component.literal(btnLbl), b -> {
                                selectedEnhanceSlot = slotIdx;
                                artifactGridPage = 0;
                                refreshAfterSync();
                            }).bounds(contentX + 20, subBodyY + 12 + s * 22, leftColW - 20, 19).build();
                            if (selectedEnhanceSlot == slotIdx) slotBtn.active = false;
                            addRenderableWidget(slotBtn);
                        }

                        // Right: Bag Artifacts in a 6x4 Rarity-Framed Icon Grid!
                        ArtifactSlot activeSlot = ArtifactSlot.byIndex(Math.max(0, Math.min(4, selectedEnhanceSlot)));
                        List<ArtifactInstance> bagArts = filteredBagArtifacts(data, ci, activeSlot, filterBagBySlot);
                        int bagTotalPages = Math.max(1, (bagArts.size() + BAG_GRID_PER_PAGE - 1) / BAG_GRID_PER_PAGE);
                        artifactGridPage = Math.max(0, Math.min(artifactGridPage, bagTotalPages - 1));

                        int navRight = contentX + contentW;
                        addRenderableWidget(Button.builder(Component.literal(filterBagBySlot ? "Slot" : "All"), b -> {
                            filterBagBySlot = !filterBagBySlot;
                            artifactGridPage = 0;
                            refreshAfterSync();
                        }).bounds(navRight - 84, subBodyY - 1, 34, 12).build());

                        Button prevBtn = Button.builder(Component.literal("<"), b -> {
                            artifactGridPage = (artifactGridPage - 1 + bagTotalPages) % bagTotalPages;
                            refreshAfterSync();
                        }).bounds(navRight - 48, subBodyY - 1, 14, 12).build();
                        prevBtn.active = bagTotalPages > 1;
                        addRenderableWidget(prevBtn);

                        Button nextBtn = Button.builder(Component.literal(">"), b -> {
                            artifactGridPage = (artifactGridPage + 1) % bagTotalPages;
                            refreshAfterSync();
                        }).bounds(navRight - 14, subBodyY - 1, 14, 12).build();
                        nextBtn.active = bagTotalPages > 1;
                        addRenderableWidget(nextBtn);

                        int cellGap = 2;
                        int cellW = Math.max(24, (rightColW - cellGap * (BAG_GRID_COLS - 1)) / BAG_GRID_COLS);
                        int cellH = 26;
                        int gridY = subBodyY + 13;
                        int startIdxBag = artifactGridPage * BAG_GRID_PER_PAGE;
                        int showCount = Math.min(BAG_GRID_PER_PAGE, Math.max(0, bagArts.size() - startIdxBag));

                        for (int i = 0; i < showCount; i++) {
                            ArtifactInstance art = bagArts.get(startIdxBag + i);
                            int col = i % BAG_GRID_COLS;
                            int row = i / BAG_GRID_COLS;
                            int cx = rightColX + col * (cellW + cellGap);
                            int cy = gridY + row * (cellH + cellGap);
                            String ownerId = ownerIdOfArtifact(data, art.uuid);
                            boolean wornHere = ci.characterId.equals(ownerId);
                            ArtifactGridTile tile = new ArtifactGridTile(cx, cy, cellW, cellH, art, ownerId, wornHere, () ->
                                    sendAction("EQUIP_ARTIFACT", selectedCharId, art.uuid.toString(), 0)
                            );
                            addRenderableWidget(tile);
                            activeBagGridTiles.add(tile);
                        }
                    }
                    case ENHANCE -> {
                        // Prev / Next equipped slot selector
                        addRenderableWidget(Button.builder(Component.literal("< Prev Slot"), b -> {
                            selectedEnhanceSlot = (selectedEnhanceSlot + 4) % 5;
                            listScroll = 0;
                            refreshAfterSync();
                        }).bounds(contentX, subBodyY, 66, 15).build());
                        addRenderableWidget(Button.builder(Component.literal("Next Slot >"), b -> {
                            selectedEnhanceSlot = (selectedEnhanceSlot + 1) % 5;
                            listScroll = 0;
                            refreshAfterSync();
                        }).bounds(contentX + contentW - 66, subBodyY, 66, 15).build());

                        UUID targetUuid = ci.equippedArtifactUuids[Math.max(0, Math.min(4, selectedEnhanceSlot))];
                        ArtifactInstance target = targetUuid == null ? null : data.artifacts.get(targetUuid);
                        if (target != null && target.level < target.maxLevel()) {
                            int actY = subBodyY + 66;
                            int gap = 4;
                            int bw = (contentW - gap * 3) / 4;
                            addRenderableWidget(Button.builder(Component.literal(fit("Feed 1-3★", bw - 4)),
                                            b -> sendAction("AUTO_FEED_ARTIFACT", selectedCharId, target.uuid.toString(), 3))
                                    .bounds(contentX, actY, bw, 17).build());
                            addRenderableWidget(Button.builder(Component.literal(fit("Feed 4★", bw - 4)),
                                            b -> sendAction("AUTO_FEED_ARTIFACT", selectedCharId, target.uuid.toString(), 4))
                                    .bounds(contentX + (bw + gap), actY, bw, 17).build());
                            addRenderableWidget(Button.builder(Component.literal(fit("+Redstone", bw - 4)),
                                            b -> sendAction("FEED_REDSTONE_ARTIFACT", selectedCharId, target.uuid.toString(), 16))
                                    .bounds(contentX + (bw + gap) * 2, actY, bw, 17).build());
                            addRenderableWidget(Button.builder(Component.literal(fit("+Ameth 10×", bw - 4)),
                                            b -> sendAction("FEED_AMETHYST_ARTIFACT", selectedCharId, target.uuid.toString(), 4))
                                    .bounds(contentX + (bw + gap) * 3, actY, contentW - (bw + gap) * 3, 17).build());

                            // Single-artifact fodder picker (unequipped only, lowest rarity first!)
                            List<ArtifactInstance> fodder = unequippedFodderArtifacts(data, target.uuid);
                            int fRowY = subBodyY + 111;
                            int maxF = Math.min(3, fodder.size());
                            boolean fScroll = fodder.size() > 3;
                            int fStart = Math.max(0, Math.min(listScroll, Math.max(0, fodder.size() - 3)));
                            int fBtnW = contentW - 20 - (fScroll ? 20 : 0);
                            for (int i = 0; i < maxF; i++) {
                                ArtifactInstance f = fodder.get(fStart + i);
                                String fLbl = fit("Feed -> " + f.rarity + "★ " + slotShort(f.slot) + " +" + f.level
                                        + " " + f.mainStat.label() + " (" + f.set.displayName() + ")", fBtnW - 6);
                                addRenderableWidget(Button.builder(Component.literal(fLbl),
                                                b -> sendAction("FEED_ARTIFACT", target.uuid.toString(), f.uuid.toString(), 0))
                                        .bounds(contentX + 20, fRowY + i * 19, fBtnW, 17).build());
                            }
                            if (fScroll) {
                                int sx = contentX + contentW - 18;
                                addRenderableWidget(Button.builder(Component.literal("^"), b -> {
                                    listScroll = Math.max(0, listScroll - 3);
                                    refreshAfterSync();
                                }).bounds(sx, fRowY, 18, 17).build());
                                addRenderableWidget(Button.builder(Component.literal("v"), b -> {
                                    listScroll = Math.min(fodder.size() - 1, listScroll + 3);
                                    refreshAfterSync();
                                }).bounds(sx, fRowY + 2 * 19, 18, 17).build());
                            }
                        }
                    }
                    case STRONGBOX -> {
                        ArtifactSet[] sets = ArtifactSet.values();
                        ArtifactSet sbSet = sets[strongboxSetIdx % sets.length];
                        int navY = subBodyY + 112;
                        addRenderableWidget(Button.builder(Component.literal("< Prev Set"), b -> {
                            strongboxSetIdx = (strongboxSetIdx - 1 + sets.length) % sets.length;
                            refreshAfterSync();
                        }).bounds(contentX, navY, 72, 18).build());
                        addRenderableWidget(Button.builder(Component.literal("Next Set >"), b -> {
                            strongboxSetIdx = (strongboxSetIdx + 1) % sets.length;
                            refreshAfterSync();
                        }).bounds(contentX + 76, navY, 72, 18).build());

                        int eligible = countStrongboxFodder(data);
                        Button forgeBtn = Button.builder(Component.literal(fit("★ Forge 5★ (3 -> 1)", contentW - 156)),
                                        b -> sendAction("STRONGBOX", selectedCharId, sbSet.id(), 0))
                                .bounds(contentX + 154, navY, contentW - 154, 18).build();
                        if (eligible < 3) forgeBtn.active = false;
                        addRenderableWidget(forgeBtn);
                    }
                    case CREATIVE -> {
                        ArtifactSet[] allSets = ArtifactSet.values();
                        int totalSetPages = Math.max(1, (allSets.length + CREATIVE_GRID_PER_PAGE - 1) / CREATIVE_GRID_PER_PAGE);
                        creativeSetPage = Math.max(0, Math.min(creativeSetPage, totalSetPages - 1));
                        creativeSetIdx = Math.max(0, Math.min(creativeSetIdx, allSets.length - 1));

                        int navRight = contentX + contentW;
                        addRenderableWidget(Button.builder(Component.literal("<"), b -> {
                            creativeSetPage = (creativeSetPage - 1 + totalSetPages) % totalSetPages;
                            refreshAfterSync();
                        }).bounds(navRight - 50, subBodyY - 1, 15, 13).build());
                        addRenderableWidget(Button.builder(Component.literal(">"), b -> {
                            creativeSetPage = (creativeSetPage + 1) % totalSetPages;
                            refreshAfterSync();
                        }).bounds(navRight - 15, subBodyY - 1, 15, 13).build());

                        ArtifactSlot chosenSlot = ArtifactSlot.byIndex(creativeSlotIdx);
                        int cellGap = 2;
                        int cellW = Math.max(26, (contentW - cellGap * (CREATIVE_GRID_COLS - 1)) / CREATIVE_GRID_COLS);
                        int cellH = 26;
                        int gridY = subBodyY + 14;
                        int startSet = creativeSetPage * CREATIVE_GRID_PER_PAGE;
                        int showSets = Math.min(CREATIVE_GRID_PER_PAGE, Math.max(0, allSets.length - startSet));
                        for (int i = 0; i < showSets; i++) {
                            int idx = startSet + i;
                            ArtifactSet sDef = allSets[idx];
                            int col = i % CREATIVE_GRID_COLS;
                            int row = i / CREATIVE_GRID_COLS;
                            int cx = contentX + col * (cellW + cellGap);
                            int cy = gridY + row * (cellH + cellGap);
                            CreativeSetTile tile = new CreativeSetTile(cx, cy, cellW, cellH, sDef, chosenSlot,
                                    creativeRarity, idx == creativeSetIdx, () -> {
                                creativeSetIdx = idx;
                                GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
                                refreshAfterSync();
                            });
                            addRenderableWidget(tile);
                            activeCreativeSetTiles.add(tile);
                        }

                        // Row 1: Slot, Main Stat, Level, Rarity customizer
                        ArtifactSet chosenSet = allSets[creativeSetIdx];
                        StatType[] validMains = ArtifactGenerator.validMainStatsFor(chosenSlot);
                        creativeMainStatIdx = ((creativeMainStatIdx % validMains.length) + validMains.length) % validMains.length;
                        StatType chosenMain = validMains[creativeMainStatIdx];
                        int maxLvForRar = creativeRarity == 5 ? 20 : 16;
                        int targetLv = creativeMaxLevel ? maxLvForRar : 0;

                        int ctrlY = subBodyY + 136;
                        int wSlot = 84;
                        int wLv = 48;
                        int wRar = 36;
                        int wMain = contentW - wSlot - wLv - wRar - 9;
                        addRenderableWidget(Button.builder(Component.literal(fit("Slot: " + slotDisplay(chosenSlot), wSlot - 4)), b -> {
                            creativeSlotIdx = (creativeSlotIdx + 1) % 5;
                            creativeMainStatIdx = 0;
                            refreshAfterSync();
                        }).bounds(contentX, ctrlY, wSlot, 17).build());
                        addRenderableWidget(Button.builder(Component.literal(fit("Main: " + chosenMain.label(), wMain - 4)), b -> {
                            creativeMainStatIdx = (creativeMainStatIdx + 1) % validMains.length;
                            refreshAfterSync();
                        }).bounds(contentX + wSlot + 3, ctrlY, wMain, 17).build());
                        addRenderableWidget(Button.builder(Component.literal(creativeMaxLevel ? ("Lv.+" + maxLvForRar) : "Lv.+0"), b -> {
                            creativeMaxLevel = !creativeMaxLevel;
                            refreshAfterSync();
                        }).bounds(contentX + wSlot + 3 + wMain + 3, ctrlY, wLv, 17).build());
                        addRenderableWidget(Button.builder(Component.literal(creativeRarity + "★"), b -> {
                            creativeRarity = (creativeRarity == 5) ? 4 : 5;
                            refreshAfterSync();
                        }).bounds(contentX + contentW - wRar, ctrlY, wRar, 17).build());

                        // Row 2: Spawn & Equip | + Add to Bag | ★ Full 5pc Set
                        int actY = subBodyY + 156;
                        int aw1 = contentW * 48 / 100;
                        int aw2 = contentW * 24 / 100;
                        int aw3 = contentW - aw1 - aw2 - 6;
                        String equipSpec = chosenSet.id() + "|" + chosenSlot.index() + "|" + chosenMain.name() + "|" + creativeRarity + "|1";
                        String bagSpec = chosenSet.id() + "|" + chosenSlot.index() + "|" + chosenMain.name() + "|" + creativeRarity + "|0";
                        addRenderableWidget(Button.builder(Component.literal(fit("★ Spawn & Equip on " + shortCharName(def.displayName()), aw1 - 4)),
                                        b -> sendAction("CREATIVE_SPAWN_ARTIFACT", selectedCharId, equipSpec, targetLv))
                                .bounds(contentX, actY, aw1, 18).build());
                        addRenderableWidget(Button.builder(Component.literal(fit("+ Add to Bag", aw2 - 4)),
                                        b -> sendAction("CREATIVE_SPAWN_ARTIFACT", selectedCharId, bagSpec, targetLv))
                                .bounds(contentX + aw1 + 3, actY, aw2, 18).build());
                        addRenderableWidget(Button.builder(Component.literal(fit("★ Full 5pc", aw3 - 4)),
                                        b -> sendAction("CREATIVE_SPAWN_FULL_SET", selectedCharId, chosenSet.id(), targetLv))
                                .bounds(contentX + aw1 + 3 + aw2 + 3, actY, aw3, 18).build());
                    }
                }
            }
            case TALENTS -> {
                int btnW = 104;
                int btnX = contentX + contentW - btnW;
                addRenderableWidget(Button.builder(Component.literal(fit("Up NA (Lv." + ci.normalTalent + ")", btnW - 8)),
                                b -> sendAction("TALENT_NA", selectedCharId, "", 1))
                        .bounds(btnX, bodyY + 2, btnW, 18).build());
                addRenderableWidget(Button.builder(Component.literal(fit("Up Skill (Lv." + ci.skillTalent + ")", btnW - 8)),
                                b -> sendAction("TALENT_SKILL", selectedCharId, "", 1))
                        .bounds(btnX, bodyY + 26, btnW, 18).build());
                addRenderableWidget(Button.builder(Component.literal(fit("Up Burst (Lv." + ci.burstTalent + ")", btnW - 8)),
                                b -> sendAction("TALENT_BURST", selectedCharId, "", 1))
                        .bounds(btnX, bodyY + 51, btnW, 18).build());
            }
            case CONSTELLATIONS -> {
                presetNameBox = null;
            }
            case TEAMS -> {
                // Optional custom name input for saving Team Presets
                presetNameBox = new EditBox(this.font, contentX + 115, bodyY + 26, contentW - 117, 14, Component.literal("Preset Name"));
                presetNameBox.setMaxLength(16);
                presetNameBox.setHint(Component.literal("Optional preset name..."));
                presetNameBox.setValue(presetNameDraft);
                presetNameBox.setResponder(v -> presetNameDraft = v);
                addRenderableWidget(presetNameBox);

                int listStartY = bodyY + 45;
                int rowH = 25;
                boolean inCombat = data.combatSwapLockTicks > 0 && (this.minecraft == null || this.minecraft.player == null || !this.minecraft.player.isCreative());
                for (int p = 0; p < PlayerGenshinData.TEAM_PRESET_COUNT; p++) {
                    int idx = p;
                    int ry = listStartY + p * rowH;
                    addRenderableWidget(Button.builder(Component.literal("Save"), b -> {
                        sendAction("SAVE_PRESET", "", presetNameDraft, idx);
                        presetNameDraft = "";
                    }).bounds(contentX + contentW - 86, ry + 3, 40, 17).build());
                    Button loadBtn = Button.builder(Component.literal("Load"), b ->
                            sendAction("LOAD_PRESET", "", "", idx)
                    ).bounds(contentX + contentW - 43, ry + 3, 41, 17).build();
                    loadBtn.active = data.hasTeamPreset(idx) && !inCombat;
                    addRenderableWidget(loadBtn);
                }
            }
        }
        if (activeTab != Tab.TEAMS) {
            presetNameBox = null;
        }
    }

    private void sendAction(String action, String targetId, String extraId, int value) {
        net.minecraft.sounds.SoundEvent uiSound = switch (action) {
            case "EQUIP_WEAPON" -> GenshinSounds.UI_WEAPON_EQUIP;
            case "EQUIP_ARTIFACT", "UNEQUIP_ARTIFACT", "CREATIVE_SPAWN_ARTIFACT", "CREATIVE_SPAWN_FULL_SET" -> GenshinSounds.UI_ARTIFACT_EQUIP;
            case "LEVEL_UP", "LEVEL_WEAPON", "LEVEL_WEAPON_AMETHYST",
                 "ENHANCE_ARTIFACT", "ENHANCE_ARTIFACT_REDSTONE", "ENHANCE_ARTIFACT_AMETHYST", "FEED_ARTIFACT_FODDER" ->
                    GenshinSounds.UI_LEVEL_UP;
            case "ASCEND", "ASCEND_WEAPON", "LEVEL_BREAK" -> GenshinSounds.UI_ASCEND;
            case "UPGRADE_TALENT" -> GenshinSounds.UI_TALENT_UPGRADE;
            case "ASSIGN_PARTY", "SAVE_PRESET", "LOAD_PRESET" -> GenshinSounds.UI_TEAM_ASSIGN;
            case "STRONGBOX", "REFINE_WEAPON", "CRAFT_GEM_TIER" -> GenshinSounds.UI_FORGE;
            case "CONVERT_GEM_POWDER" -> GenshinSounds.UI_CONSTELLATION;
            default -> GenshinSounds.UI_CONFIRM;
        };
        GenshinClientSounds.playUi(uiSound);
        ClientPlayNetworking.send(new GenshinNetworking.CharacterActionPayload(action, targetId, extraId, value));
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
        CharacterInstance ci = data.roster.getOrDefault(selectedCharId, data.getActiveCharacter());
        CharacterDef def = ci.def();
        ComputedStats stats = data.computeStats(ci);

        int panelW = panelWidth();
        int panelH = panelHeight();
        int left = (this.width - panelW) / 2;
        int top = (this.height - panelH) / 2;

        g.fill(left, top, left + panelW, top + panelH, 0xF2141824);
        g.outline(left, top, panelW, panelH, def.element().argbColor());
        g.fill(left + SIDEBAR_DIVIDER_X, top, left + SIDEBAR_DIVIDER_X + 1, top + panelH, 0x55FFFFFF);

        if (data.combatSwapLockTicks > 0 && (this.minecraft == null || this.minecraft.player == null || !this.minecraft.player.isCreative())) {
            String lockBanner = "⚔ In combat — team & gear changes locked for "
                    + String.format("%.1fs", data.combatSwapLockTicks / 20.0);
            int bw = font.width(lockBanner) + 10;
            int bx = left + (panelW - bw) / 2;
            int by = Math.max(2, top - 13);
            g.fill(bx, by, bx + bw, by + 11, 0xDD3A1210);
            g.outline(bx, by, bw, 11, 0xFFFF6644);
            g.text(font, lockBanner, bx + 5, by + 2, 0xFFFF9977, true);
        }

        String rosterHdr = fit("Roster (" + data.roster.size() + "/" + CharacterRegistry.count() + ")", SIDEBAR_CONTENT_W);
        g.text(font, rosterHdr, left + 7, top + 7, 0xFFFFD966, true);

        // Element filter icon beside filter button when filtering by a specific Element
        Element activeElFilter = currentElementFilter();
        if (activeElFilter != null) {
            g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getElementIcon(activeElFilter),
                    left + 7, top + 35, 0f, 0f, 13, 13, 13, 13);
        }

        // Character portrait icons next to every Character Selector button in the left roster sidebar!
        List<String> owned = filteredRoster(data);
        int perPage = rosterPerPage(top, panelH);
        int totalPages = Math.max(1, (owned.size() + perPage - 1) / perPage);
        int curRosterPage = Math.max(0, Math.min(rosterPage, totalPages - 1));
        int rosterStart = curRosterPage * perPage;
        int rosterListY = top + 53;
        for (int i = 0; i < perPage && (rosterStart + i) < owned.size(); i++) {
            String cid = owned.get(rosterStart + i);
            CharacterDef itemDef = CharacterRegistry.get(cid);
            int ry = rosterListY + i * 20;
            boolean isSel = cid.equals(selectedCharId);
            int border = isSel ? 0xFFFFFFFF : itemDef.element().argbColor();
            drawRarityIconFrame(g, left + 6, ry, 18, itemDef.rarity(),
                    CharacterSkinManager.getPortraitForCharacter(cid), border);
        }

        String pageStr = (curRosterPage + 1) + "/" + totalPages;
        g.text(font, pageStr, left + 6 + SIDEBAR_CONTENT_W / 2 - font.width(pageStr) / 2, top + panelH - 18, 0xFFCCCCCC, false);

        int contentX = left + CONTENT_START_X;
        int contentW = panelW - CONTENT_START_X - 6;
        int bodyY = top + 28;
        int assignY = top + panelH - 23;

        switch (activeTab) {
            case OVERVIEW -> renderOverview(g, contentX, bodyY, contentW, data, ci, def, stats);
            case WEAPONS -> renderWeapons(g, contentX, bodyY, contentW, assignY, data, ci, def);
            case ARTIFACTS -> renderArtifacts(g, contentX, bodyY, contentW, assignY, data, ci, stats);
            case TALENTS -> renderTalents(g, contentX, bodyY, contentW, assignY, data, ci, def);
            case CONSTELLATIONS -> renderConstellations(g, contentX, bodyY, contentW, assignY, ci, def);
            case TEAMS -> renderTeamPresets(g, contentX, bodyY, contentW, data);
        }

        // Highlight active tab with an element-colored underline bar
        int tabCount = Tab.values().length;
        int tabGap = 2;
        int tabW = (contentW - tabGap * (tabCount - 1)) / tabCount;
        int activeIdx = activeTab.ordinal();
        int tabX = contentX + activeIdx * (tabW + tabGap);
        int activeTabW = (activeIdx == tabCount - 1) ? (contentX + contentW - tabX) : tabW;
        g.fill(tabX, top + 24, tabX + activeTabW, top + 26, def.element().argbColor());

        super.extractRenderState(g);
    }

    private void renderOverview(GuiGraphicsExtractor g, int x, int y, int w, PlayerGenshinData data,
                                CharacterInstance ci, CharacterDef def, ComputedStats stats) {
        Identifier portrait = CharacterSkinManager.getPortraitForCharacter(ci.characterId);
        g.blit(GuiPipeline.TEXTURED, portrait, x, y + 2, 0f, 0f, 32, 32, 32, 32);
        g.outline(x - 1, y + 1, 34, 34, def.element().argbColor());

        int btnColW = 132;
        int headerMaxW = Math.max(60, w - btnColW - 44);
        g.text(font, fit(def.displayName() + " (" + def.rarity() + "★)", headerMaxW),
                x + 38, y + 2, def.element().argbColor(), true);
        g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getElementIcon(def.element()),
                x + 38, y + 12, 0f, 0f, 10, 10, 10, 10);
        g.text(font, fit(def.region() + " · " + def.element().displayName() + " · C" + ci.constellation, headerMaxW - 13),
                x + 51, y + 13, 0xFFCCCCCC, false);
        g.text(font, fit("Lv." + ci.level + "/" + ci.maxLevelForAscension() + " (Asc " + ci.ascension + ") · " + def.weaponType().displayName(), headerMaxW),
                x + 38, y + 24, 0xFFFFE088, false);

        // Full-width EXP / Ascension / Level Break status cleanly BELOW portrait & buttons — with inline item icons!
        int nextReq = ci.expRequiredForNextLevel();
        String expLine;
        if (nextReq > 0) {
            expLine = "EXP: " + ci.xp + "/" + nextReq + "  (Quartz or Minecraft XP orbs)";
        } else if (ci.canAscend()) {
            int lapis = MinecraftProgressionMaterials.ascensionLapisBlockCost(ci.ascension);
            int gTier = MinecraftProgressionMaterials.ascensionGemTier(ci.ascension);
            int gNeed = MinecraftProgressionMaterials.ascensionGemCost(ci.ascension);
            int gHave = data.getGemCount(def.element(), gTier);
            MinecraftProgressionMaterials.LocalSpecialty sp = MinecraftProgressionMaterials.localSpecialtyFor(ci.characterId);
            expLine = "Ascend: " + gHave + "/" + gNeed + " " + def.element().displayName() + " "
                    + MinecraftProgressionMaterials.gemTierPlural(gTier) + " · " + lapis + " Lapis Blk · " + sp.name();
        } else if (ci.canLevelBreak()) {
            String altHint = com.genshincraft.character.AlternateSkinRegistry.hasAlternateSkin(ci.characterId)
                    ? (" · Lv.100 Unlocks " + com.genshincraft.character.AlternateSkinRegistry.outfitName(ci.characterId) + "!")
                    : "";
            expLine = data.hasAnyC6FiveStar()
                    ? "Nether Star Break Ready -> Lv." + (ci.level == 90 ? 95 : 100) + "!" + altHint
                    : "Lv.90 Cap (Need ANY C6 5★ for Nether Stars)" + altHint;
        } else {
            expLine = ci.hasUnlockedAlternateSkin()
                    ? "MAX Lv.100! Outfit: " + (ci.useAlternateSkin
                            ? com.genshincraft.character.AlternateSkinRegistry.outfitName(ci.characterId)
                            : "Default")
                    : "MAX LEVEL (Lv.100)!";
        }
        InlineIconTextRenderer.draw(g, font, expLine, x, y + 41, w, 0xFFB8E8FF, false, 10);

        g.fill(x, y + 52, x + w, y + 53, 0x44FFFFFF);

        // Clean 2-column Stats table
        int sy = y + 57;
        int col1W = w / 2 - 4;
        int col2X = x + w / 2 + 4;
        int col2W = w - (w / 2 + 4);

        g.text(font, fit(String.format("Max HP: %.1f (%.1f hrt)", stats.maxHp(), stats.maxHp() / 2.0), col1W),
                x, sy, 0xFF99FF99, false);
        g.text(font, fit("Scales: " + def.scalingStat().name(), col2W),
                col2X, sy, 0xFFD0D8EE, false);

        g.text(font, fit(String.format("ATK: %.1f", stats.totalAtk()), col1W),
                x, sy + 11, 0xFFFFCC88, false);
        g.text(font, fit(String.format("DEF: %.1f", stats.totalDef()), col2W),
                col2X, sy + 11, 0xFFFFCC88, false);

        g.text(font, fit(String.format("CRIT Rate: %.1f%%", stats.critRate() * 100), col1W),
                x, sy + 22, 0xFFFF9999, false);
        g.text(font, fit(String.format("CRIT DMG: %.1f%%", stats.critDmg() * 100), col2W),
                col2X, sy + 22, 0xFFFF9999, false);

        g.text(font, fit(String.format("Elemental Mastery: %.0f", stats.em()), col1W),
                x, sy + 33, 0xFF88DDFF, false);
        g.text(font, fit(String.format("Energy Recharge: %.1f%%", stats.er() * 100), col2W),
                col2X, sy + 33, 0xFF88DDFF, false);

        double elDmg = stats.elementDmgBonus().getOrDefault(def.element(), 0.0);
        g.text(font, fit(String.format("%s DMG: %.1f%%", def.element().displayName(), elDmg * 100), col1W),
                x, sy + 44, def.element().argbColor(), false);
        g.text(font, fit(String.format("Heal Bonus: %.1f%%", stats.healingBonus() * 100), col2W),
                col2X, sy + 44, 0xFF88FFAA, false);

        g.fill(x, sy + 56, x + w, sy + 57, 0x44FFFFFF);

        // Materials (4-Tier Gems with their respective official Genshin icons + Dust of Azoth Powder) & Resonance
        Element el = def.element();
        int neededTier = MinecraftProgressionMaterials.ascensionGemTier(ci.ascension);
        long goldMora = (this.minecraft != null && this.minecraft.player != null)
                ? GoldMoraEconomy.getTotalMora(this.minecraft.player.getInventory()) : 0L;
        int quartzCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.QUARTZ) : 0;
        int lapisCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.LAPIS_BLOCK) : 0;
        int starCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.NETHER_STAR) : 0;
        Item mDrop = MinecraftProgressionMaterials.monsterDropFor(el);
        String mDropName = MinecraftProgressionMaterials.monsterDropNameFor(el);
        int mDropCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), mDrop) : 0;
        MinecraftProgressionMaterials.LocalSpecialty spec = MinecraftProgressionMaterials.localSpecialtyFor(ci.characterId);
        int specOwned = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), spec.item()) : 0;
        int specReq = MinecraftProgressionMaterials.ascensionSpecialtyCost(ci.ascension);

        int my = sy + 60;
        int row1X = x;
        for (int tier = 0; tier < 4; tier++) {
            int cnt = data.getGemCount(el, tier);
            int col = (ci.ascension < 6 && tier == neededTier) ? 0xFFFFE875 : el.argbColor();
            row1X = drawTexMatChip(g, row1X, my, CharacterSkinManager.getElementGemIcon(el, tier),
                    String.valueOf(cnt), col, x + w);
        }
        row1X = drawItemMatChip(g, row1X, my, Items.QUARTZ, String.valueOf(quartzCount), 0xFFE8E0FF, x + w);
        row1X = drawItemMatChip(g, row1X, my, Items.LAPIS_BLOCK, String.valueOf(lapisCount), 0xFF70A8FF, x + w);
        drawTexMatChip(g, row1X, my, CharacterSkinManager.MORA_ICON, GoldMoraEconomy.formatMora(goldMora), 0xFFFFE066, x + w);

        int halfW = (w - 6) / 2;
        drawItemMatChip(g, x, my + 13, spec.item(), spec.name() + " " + specOwned + "/" + specReq, 0xFF99FFCC, x + halfW + 18);
        drawItemMatChip(g, x + halfW + 22, my + 13, mDrop, mDropName + " " + mDropCount, 0xFFD8E6FF, x + w);

        int powderMaxX = x + w - 156;
        int row3X = drawTexMatChip(g, x, my + 26, CharacterSkinManager.DUST_OF_AZOTH_ICON,
                String.valueOf(data.dustOfAzoth), 0xFFD499FF, powderMaxX);
        String starShort = starCount + (data.hasAnyC6FiveStar() ? "★" : "");
        drawItemMatChip(g, row3X, my + 26, Items.NETHER_STAR, starShort, 0xFFFFEE99, powderMaxX);

        String resLine = stats.activeResonances().isEmpty() ? "Resonance: None" : "Resonance: " + String.join(", ", stats.activeResonances());
        g.text(font, fit(resLine, w), x, my + 40, 0xFFFFD966, false);
    }

    private void renderWeapons(GuiGraphicsExtractor g, int x, int y, int w, int assignY,
                               PlayerGenshinData data, CharacterInstance ci, CharacterDef def) {
        WeaponInstance eq = ci.equippedWeaponUuid == null ? null : data.weapons.get(ci.equippedWeaponUuid);
        int cardH = 60;
        int rarCol = eq == null ? 0xFF666677
                : (eq.def().rarity() == 5 ? 0xFFFFD740 : (eq.def().rarity() == 4 ? 0xFFC074FF : 0xFF55BBFF));
        g.fill(x, y, x + w, y + cardH, 0xCC1A2134);
        g.outline(x, y, w, cardH, rarCol);

        if (eq != null) {
            WeaponDef wDef = eq.def();
            drawRarityIconFrame(g, x + 3, y + 2, 36, wDef.rarity(), CharacterSkinManager.getWeaponIcon(wDef.id()), rarCol);

            int textW = w - 46;
            g.text(font, fit(wDef.displayName() + " (" + wDef.rarity() + "★ " + wDef.weaponType().displayName() + ") · On " + shortCharName(def.displayName()), textW),
                    x + 43, y + 4, rarCol, true);
            g.text(font, fit(String.format("Lv.%d/%d (Asc %d/6) · R%d · ATK +%.1f · %s %s",
                    eq.level, eq.maxLevelForAscension(), eq.ascension, eq.refinement,
                    wDef.baseAtkAt(eq.level, eq.ascension),
                    wDef.secondaryStat().label(), wDef.secondaryStat().formatValue(wDef.secondaryAt(eq.level))), textW),
                    x + 43, y + 15, 0xFFCCEEFF, false);
            if (eq.canAscend()) {
                String ascReq = "★ Ascend: " + MinecraftProgressionMaterials.weaponAscensionMetalCost(eq.ascension) + " "
                        + MinecraftProgressionMaterials.weaponAscensionMetalName(eq.ascension) + " + "
                        + MinecraftProgressionMaterials.weaponAscensionDropCost(eq.ascension) + " "
                        + MinecraftProgressionMaterials.weaponAscensionDropName(wDef.weaponType()) + " + "
                        + GoldMoraEconomy.formatMora(MinecraftProgressionMaterials.weaponAscensionMoraCost(eq.ascension)) + " Mora";
                InlineIconTextRenderer.draw(g, font, ascReq, x + 43, y + 26, textW, 0xFFFFE066, true, 10);
            } else {
                g.text(font, fit("Passive: " + wDef.passiveDesc(), textW), x + 43, y + 26, 0xFFB8C4D8, false);
            }
        } else {
            g.text(font, "No weapon equipped — click one below to equip!", x + 6, y + 14, 0xFFFF8888, true);
        }

        int glowCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.GLOWSTONE_DUST) : 0;
        int amCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.AMETHYST_SHARD) : 0;
        List<WeaponInstance> compatible = sortedCompatibleWeapons(data, ci);
        String wepHdr = fit("Your " + def.weaponType().displayName() + "s (" + compatible.size() + ") — Click to Equip:", Math.max(100, w - 95));
        g.text(font, wepHdr, x, y + 65, 0xFFFFD966, true);
        int matX = x + font.width(wepHdr) + 6;
        matX = drawItemMatChip(g, matX, y + 63, Items.GLOWSTONE_DUST, String.valueOf(glowCount), 0xFFFFE077, x + w);
        drawItemMatChip(g, matX, y + 63, Items.AMETHYST_SHARD, String.valueOf(amCount), 0xFFD499FF, x + w);

        int rowY = y + 77;
        int rowStep = 19;
        int visibleSlots = Math.max(3, Math.min(6, (assignY - 4 - rowY) / rowStep));
        int maxShow = Math.min(visibleSlots, compatible.size());
        int start = Math.max(0, Math.min(listScroll, Math.max(0, compatible.size() - visibleSlots)));
        for (int i = 0; i < maxShow; i++) {
            WeaponInstance wep = compatible.get(start + i);
            int iconY = rowY + i * rowStep;
            int wCol = rarityBorderColor(wep.def().rarity());
            String ownerId = ownerIdOfWeapon(data, wep.uuid);
            boolean eqHere = ci.characterId.equals(ownerId);
            drawRarityIconFrame(g, x, iconY - 1, 19, wep.def().rarity(),
                    CharacterSkinManager.getWeaponIcon(wep.weaponId),
                    eqHere ? 0xFF88FF99 : wCol);
            // Crisp mini Character Portrait badge showing EXACTLY who equips this weapon!
            drawEquipOwnerBadge(g, x + 21, iconY, ownerId, eqHere);
        }
    }

    private void renderArtifacts(GuiGraphicsExtractor g, int x, int y, int w, int assignY,
                                 PlayerGenshinData data, CharacterInstance ci, ComputedStats stats) {
        boolean creative = isCreativePlayer();
        int subCount = creative ? 4 : 3;
        int subGap = 3;
        int subW = (w - subGap * (subCount - 1)) / subCount;
        int activeSubIdx = Math.min(artifactSubTab.ordinal(), subCount - 1);
        int subX = x + activeSubIdx * (subW + subGap);
        int activeSubW = (activeSubIdx == subCount - 1) ? (x + w - subX) : subW;
        g.fill(subX, y + 16, subX + activeSubW, y + 18, 0xFFFFD740);

        int sy = y + 21;
        ArtifactSlot selSlot = ArtifactSlot.byIndex(Math.max(0, Math.min(4, selectedEnhanceSlot)));

        switch (artifactSubTab) {
            case EQUIP -> {
                int leftColW = 114;
                int rightColX = x + leftColW + 6;
                int rightColW = w - leftColW - 6;

                g.text(font, fit("Equipped Slots:", leftColW), x, sy + 1, 0xFFFFD966, true);
                List<ArtifactInstance> bagArts = filteredBagArtifacts(data, ci, selSlot, filterBagBySlot);
                int totalPages = Math.max(1, (bagArts.size() + BAG_GRID_PER_PAGE - 1) / BAG_GRID_PER_PAGE);
                int curPage = Math.max(0, Math.min(artifactGridPage, totalPages - 1));
                String bagTitle = filterBagBySlot
                        ? (slotDisplay(selSlot) + "s (" + bagArts.size() + "):")
                        : ("All Bag (" + bagArts.size() + "):");
                g.text(font, fit(bagTitle, Math.max(40, rightColW - 88)), rightColX, sy + 1, 0xFF99EEFF, true);
                String pageTxt = (curPage + 1) + "/" + totalPages;
                g.text(font, pageTxt, x + w - 24 - font.width(pageTxt) / 2, sy + 1, 0xFFCCCCCC, false);

                // Left: 5 Equipped Slot icons (real Flower/Plume/Sands/Goblet/Circlet icons + rarity gradient!)
                String[] emptyGlyphs = {"F", "P", "S", "G", "C"};
                for (int s = 0; s < 5; s++) {
                    UUID id = ci.equippedArtifactUuids[s];
                    ArtifactInstance art = id == null ? null : data.artifacts.get(id);
                    int ry = sy + 12 + s * 22;
                    if (art != null) {
                        int bCol = (selectedEnhanceSlot == s) ? 0xFFFFFFFF : rarityBorderColor(art.rarity);
                        drawRarityIconFrame(g, x, ry, 19, art.rarity,
                                CharacterSkinManager.getArtifactIcon(art.set, art.slot), bCol);
                    } else {
                        g.fill(x + 1, ry + 1, x + 18, ry + 18, 0xAA181C28);
                        g.outline(x, ry, 19, 19, (selectedEnhanceSlot == s) ? 0xFFFFD740 : 0x66556078);
                        g.text(font, emptyGlyphs[s], x + 7, ry + 6, 0xFF667088, false);
                    }
                }

                // Right Grid container frame + empty-bag guidance
                int gridY = sy + 13;
                int gridH = BAG_GRID_ROWS * 26 + (BAG_GRID_ROWS - 1) * 2;
                g.fill(rightColX - 1, gridY - 1, rightColX + rightColW + 1, gridY + gridH + 1, 0x66101522);
                g.outline(rightColX - 1, gridY - 1, rightColW + 2, gridH + 2, 0x5556688A);
                if (bagArts.isEmpty()) {
                    String emptyMsg = creative
                            ? "No " + slotDisplay(selSlot) + "s in bag yet! Open [4. Creative All] above to spawn any of the 55 sets."
                            : "No " + slotDisplay(selSlot) + "s in bag yet! Defeat mobs or farm Night Artifact Trees.";
                    drawWrapped(g, emptyMsg, rightColX + 5, gridY + 12, rightColW - 10, 4, 0xFF99AABB);
                }

                // Live Hover Inspection: inspect whichever Bag Grid tile is hovered, else selected Equipped Slot!
                ArtifactInstance hoveredArt = null;
                String hoveredOwner = "";
                for (ArtifactGridTile tile : activeBagGridTiles) {
                    if (tile.isHovered()) {
                        hoveredArt = tile.artifact;
                        hoveredOwner = tile.ownerId;
                        break;
                    }
                }

                int infoY = sy + 125;
                int infoH = Math.max(36, Math.min(48, assignY - infoY - 3));
                g.fill(x, infoY, x + w, infoY + infoH, 0xCC161D2E);
                g.outline(x, infoY, w, infoH, hoveredArt != null ? rarityBorderColor(hoveredArt.rarity) : 0x666878AA);

                if (hoveredArt != null) {
                    String ownerStr = hoveredOwner.isEmpty() ? "Bag"
                            : (ci.characterId.equals(hoveredOwner) ? "Equipped"
                            : ("On " + shortCharName(CharacterRegistry.get(hoveredOwner).displayName())));
                    String hdr = "[" + ownerStr + "] " + hoveredArt.set.displayName() + " " + slotShort(hoveredArt.slot)
                            + " (" + hoveredArt.rarity + "★ +" + hoveredArt.level + ") · "
                            + hoveredArt.mainStat.label() + " +" + hoveredArt.mainStat.formatValue(hoveredArt.mainStatValue());
                    g.text(font, fit(hdr, w - 8), x + 4, infoY + 3, rarityBorderColor(hoveredArt.rarity), true);
                    g.text(font, fit("Substats: " + formatSubstatsLine(hoveredArt), w - 8), x + 4, infoY + 14, 0xFFD0DEEE, false);
                    if (infoH >= 42) {
                        g.text(font, fit(hoveredArt.set.twoPieceDesc() + " · " + hoveredArt.set.fourPieceDesc(), w - 8),
                                x + 4, infoY + 25, 0xFFAAD8FF, false);
                        g.text(font, fit("Active Sets: " + formatActiveSetNames(stats), w - 8),
                                x + 4, infoY + 36, 0xFFFFE066, false);
                    } else {
                        g.text(font, fit("Active Sets: " + formatActiveSetNames(stats), w - 8),
                                x + 4, infoY + 25, 0xFFFFE066, false);
                    }
                } else {
                    UUID selId = ci.equippedArtifactUuids[selSlot.index()];
                    ArtifactInstance selArt = selId == null ? null : data.artifacts.get(selId);
                    if (selArt != null) {
                        String hdr = selSlot.name() + ": " + selArt.set.displayName() + " (" + selArt.rarity + "★ +" + selArt.level + ") · "
                                + selArt.mainStat.label() + " +" + selArt.mainStat.formatValue(selArt.mainStatValue());
                        g.text(font, fit(hdr, w - 8), x + 4, infoY + 3, rarityBorderColor(selArt.rarity), true);
                        g.text(font, fit("Substats: " + formatSubstatsLine(selArt), w - 8), x + 4, infoY + 14, 0xFFD0DEEE, false);
                    } else {
                        g.text(font, fit("Selected " + slotDisplay(selSlot) + ": Empty — hover & click any grid tile to equip!", w - 8),
                                x + 4, infoY + 8, 0xFFAAAAAA, false);
                    }
                    g.text(font, fit("Active Sets: " + formatActiveSetNames(stats), w - 8), x + 4, infoY + 25, 0xFFFFE066, false);
                    if (infoH >= 42) {
                        g.text(font, fit("Tip: Hover tiles for substats · Click to equip · Mouse wheel flips pages", w - 8),
                                x + 4, infoY + 36, 0xFF8899B4, false);
                    }
                }
            }
            case ENHANCE -> {
                String slotHeader = "Enhancing: " + slotDisplay(selSlot) + " (" + (selSlot.index() + 1) + "/5)";
                g.text(font, slotHeader, x + (w - font.width(slotHeader)) / 2, sy + 4, 0xFFFFD966, true);

                UUID targetId = ci.equippedArtifactUuids[selSlot.index()];
                ArtifactInstance target = targetId == null ? null : data.artifacts.get(targetId);
                int cardY = sy + 18;
                g.fill(x, cardY, x + w, cardY + 44, 0xCC1A2134);
                if (target != null) {
                    int rCol = rarityBorderColor(target.rarity);
                    g.outline(x, cardY, w, 44, rCol);
                    drawRarityIconFrame(g, x + 4, cardY + 6, 32, target.rarity,
                            CharacterSkinManager.getArtifactIcon(target.set, target.slot), rCol);

                    int tx = x + 41;
                    int tw = w - 45;
                    String title = target.set.displayName() + " · " + target.rarity + "★ Lv.+" + target.level + "/" + target.maxLevel()
                            + (target.level >= target.maxLevel() ? " [MAX]" : "");
                    g.text(font, fit(title, tw), tx, cardY + 4, rCol, true);
                    String mainTxt = "Main Stat: " + target.mainStat.label() + " +" + target.mainStat.formatValue(target.mainStatValue());
                    g.text(font, fit(mainTxt, tw), tx, cardY + 15, 0xFF99FFCC, false);
                    drawWrapped(g, "Substats: " + formatSubstatsLine(target), tx, cardY + 25, tw, 2, 0xFFD0DEEE);

                    // Owned upgrade materials strip
                    int redCount = (this.minecraft != null && this.minecraft.player != null)
                            ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.REDSTONE) : 0;
                    int amCount = (this.minecraft != null && this.minecraft.player != null)
                            ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.AMETHYST_SHARD) : 0;
                    List<ArtifactInstance> fodder = unequippedFodderArtifacts(data, target.uuid);
                    int matY = sy + 86;
                    int mx = x;
                    mx = drawItemMatChip(g, mx, matY, Items.REDSTONE, "Redstone " + redCount, 0xFFFF7070, x + w);
                    mx = drawItemMatChip(g, mx, matY, Items.AMETHYST_SHARD, "Amethyst " + amCount, 0xFFD499FF, x + w);
                    g.text(font, fit("Fodder in Bag: " + fodder.size(), Math.max(40, x + w - mx)), mx, matY + 2, 0xFFCCCCCC, false);

                    g.text(font, fit("Or click a single unequipped fodder artifact to feed:", w), x, sy + 100, 0xFFFFAA66, true);
                    int fRowY = sy + 111;
                    int fStart = Math.max(0, Math.min(listScroll, Math.max(0, fodder.size() - 3)));
                    int maxF = Math.min(3, fodder.size());
                    if (target.level >= target.maxLevel()) {
                        g.text(font, "★ This artifact is already at MAX level!", x + 4, fRowY + 8, 0xFF88FF99, true);
                    } else if (maxF == 0) {
                        g.text(font, "No unequipped fodder artifacts in bag.", x + 4, fRowY + 8, 0xFF8899AA, false);
                    } else {
                        for (int i = 0; i < maxF; i++) {
                            ArtifactInstance f = fodder.get(fStart + i);
                            drawRarityIconFrame(g, x, fRowY + i * 19 - 1, 19, f.rarity,
                                    CharacterSkinManager.getArtifactIcon(f.set, f.slot), rarityBorderColor(f.rarity));
                        }
                    }
                } else {
                    g.outline(x, cardY, w, 44, 0x66667788);
                    drawWrapped(g, "No artifact equipped in " + slotDisplay(selSlot) + "! Switch to [1. Equip Grid] to equip one first.",
                            x + 8, cardY + 12, w - 16, 2, 0xFFAAAAAA);
                }
            }
            case STRONGBOX -> {
                ArtifactSet[] sets = ArtifactSet.values();
                ArtifactSet sbSet = sets[strongboxSetIdx % sets.length];
                int eligible = countStrongboxFodder(data);

                g.text(font, "Artifact Strongbox — Recycle 3 Unequipped +0 5★ -> 1 Chosen 5★", x, sy + 2, 0xFFFFD966, true);
                g.text(font, "Eligible +0 5★ Fodder in Bag: " + eligible + " / 3",
                        x, sy + 14, eligible >= 3 ? 0xFF88FF99 : 0xFFFF8866, true);

                int cardY = sy + 28;
                int cardH = 82;
                int setCol = sbSet.color() | 0xFF000000;
                g.fill(x, cardY, x + w, cardY + cardH, 0xCC1A2134);
                g.outline(x, cardY, w, cardH, 0xFFFFD740);
                // Showcase all 5 official 5★ pieces (Flower, Plume, Sands, Goblet, Circlet) of the chosen set!
                drawRarityIconFrame(g, x + 7, cardY + 7, 36, 5,
                        CharacterSkinManager.getArtifactIcon(sbSet, ArtifactSlot.FLOWER), 0xFFFFD740);
                ArtifactSlot[] allSlots = ArtifactSlot.values();
                for (int s = 0; s < 5; s++) {
                    drawRarityIconFrame(g, x + 7 + s * 22, cardY + 58, 19, 5,
                            CharacterSkinManager.getArtifactIcon(sbSet, allSlots[s]), 0xFFFFD740);
                }

                int tx = x + 50;
                int tw = w - 56;
                String setIdxLbl = "(" + ((strongboxSetIdx % sets.length) + 1) + "/" + sets.length + ") " + sbSet.displayName();
                g.text(font, fit(setIdxLbl, tw), tx, cardY + 7, setCol, true);
                drawWrapped(g, sbSet.twoPieceDesc(), tx, cardY + 19, tw, 2, 0xFFCCEEFF);
                drawWrapped(g, sbSet.fourPieceDesc(), tx, cardY + 37, tw, 2, 0xFFFFE088);
            }
            case CREATIVE -> {
                ArtifactSet[] allSets = ArtifactSet.values();
                int totalSetPages = Math.max(1, (allSets.length + CREATIVE_GRID_PER_PAGE - 1) / CREATIVE_GRID_PER_PAGE);
                int curPage = Math.max(0, Math.min(creativeSetPage, totalSetPages - 1));
                g.text(font, fit("Creative Artifact Catalog (" + allSets.length + " Sets) — Click Any Set:", w - 58),
                        x, sy + 1, 0xFFFFD966, true);
                String pageTxt = (curPage + 1) + "/" + totalSetPages;
                g.text(font, pageTxt, x + w - 25 - font.width(pageTxt) / 2, sy + 1, 0xFFCCCCCC, false);

                // Backdrop behind the 8x3 Set Grid
                int gridY = sy + 14;
                int gridH = CREATIVE_GRID_ROWS * 26 + (CREATIVE_GRID_ROWS - 1) * 2;
                g.fill(x - 1, gridY - 1, x + w + 1, gridY + gridH + 1, 0x66101522);
                g.outline(x - 1, gridY - 1, w + 2, gridH + 2, 0x66B89640);

                // Preview hovered set (or selected set if not hovering a tile)
                ArtifactSet previewSet = allSets[Math.max(0, Math.min(creativeSetIdx, allSets.length - 1))];
                boolean isHoverPreview = false;
                for (CreativeSetTile tile : activeCreativeSetTiles) {
                    if (tile.isHovered()) {
                        previewSet = tile.set;
                        isHoverPreview = true;
                        break;
                    }
                }
                int cardY = sy + 99;
                int cardH = 34;
                int setCol = previewSet.color() | 0xFF000000;
                g.fill(x, cardY, x + w, cardY + cardH, 0xCC182032);
                g.outline(x, cardY, w, cardH, isHoverPreview ? 0xFFFFFFFF : 0xFFFFD740);
                drawRarityIconFrame(g, x + 3, cardY + 3, 28, creativeRarity,
                        CharacterSkinManager.getArtifactIcon(previewSet, ArtifactSlot.byIndex(creativeSlotIdx)),
                        rarityBorderColor(creativeRarity));

                int tx = x + 35;
                int tw = w - 39;
                String tag = isHoverPreview ? "[Preview] " : "[Selected] ";
                g.text(font, fit(tag + previewSet.displayName(), tw), tx, cardY + 3, setCol, true);
                g.text(font, fit(previewSet.twoPieceDesc(), tw), tx, cardY + 13, 0xFFCCEEFF, false);
                g.text(font, fit(previewSet.fourPieceDesc(), tw), tx, cardY + 23, 0xFFFFE088, false);
            }
        }
    }

    /** Authentic Genshin Impact rarity border color (1★ Gray, 2★ Green, 3★ Blue, 4★ Purple, 5★ Gold). */
    private static int rarityBorderColor(int rarity) {
        return switch (rarity) {
            case 5 -> 0xFFFFD740;
            case 4 -> 0xFFC878FF;
            case 3 -> 0xFF55BBFF;
            case 2 -> 0xFF66D878;
            default -> 0xFFB0B8C4;
        };
    }

    /** Fills an authentic Genshin Impact 1★–5★ vertical rarity gradient rectangle + bottom highlight strip. */
    private static void drawRarityRectBg(GuiGraphicsExtractor g, int x, int y, int width, int height, int rarity) {
        int topCol;
        int midCol;
        int botCol;
        switch (rarity) {
            case 5 -> { topCol = 0xFF6D4413; midCol = 0xFFA2671D; botCol = 0xFFD99E35; } // 5★ Gold
            case 4 -> { topCol = 0xFF442E63; midCol = 0xFF69469A; botCol = 0xFF9A6DD0; } // 4★ Purple
            case 3 -> { topCol = 0xFF214264; midCol = 0xFF326799; botCol = 0xFF4E94CB; } // 3★ Blue
            case 2 -> { topCol = 0xFF1D4B38; midCol = 0xFF2B7354; botCol = 0xFF45A376; } // 2★ Green
            default -> { topCol = 0xFF393E46; midCol = 0xFF555D69; botCol = 0xFF798392; } // 1★ Gray
        }
        int ix = x + 1;
        int iy = y + 1;
        int iw = Math.max(2, width - 2);
        int ih = Math.max(2, height - 2);
        int band1 = ih / 3;
        int band2 = (ih * 2) / 3;
        g.fill(ix, iy, ix + iw, iy + band1, topCol);
        g.fill(ix, iy + band1, ix + iw, iy + band2, midCol);
        g.fill(ix, iy + band2, ix + iw, iy + ih, botCol);
        g.fill(ix, iy + ih - 1, ix + iw, iy + ih, rarityBorderColor(rarity));
    }

    /**
     * Renders an authentic Genshin Impact vertical rarity gradient card background (1★–5★)
     * with the official transparent artifact/weapon icon overlaid cleanly on top!
     */
    private static void drawRarityIconFrame(GuiGraphicsExtractor g, int x, int y, int size, int rarity,
                                            Identifier icon, int borderColor) {
        drawRarityRectBg(g, x, y, size, size, rarity);
        int inner = Math.max(2, size - 2);
        g.blit(GuiPipeline.TEXTURED, icon, x + 1, y + 1, 0f, 0f, inner, inner, inner, inner);
        g.outline(x, y, size, size, borderColor);
    }

    private List<WeaponInstance> sortedCompatibleWeapons(PlayerGenshinData data, CharacterInstance ci) {
        List<WeaponInstance> list = new ArrayList<>();
        for (WeaponInstance w : data.weapons.values()) {
            if (w.def().weaponType() == ci.def().weaponType()) list.add(w);
        }
        list.sort((a, b) -> {
            boolean aEq = a.uuid.equals(ci.equippedWeaponUuid);
            boolean bEq = b.uuid.equals(ci.equippedWeaponUuid);
            if (aEq != bEq) return aEq ? -1 : 1;
            int rCmp = Integer.compare(b.def().rarity(), a.def().rarity());
            if (rCmp != 0) return rCmp;
            return Integer.compare(b.level, a.level);
        });
        return list;
    }

    private List<ArtifactInstance> filteredBagArtifacts(PlayerGenshinData data, CharacterInstance ci,
                                                        ArtifactSlot slot, boolean onlySelectedSlot) {
        List<ArtifactInstance> list = new ArrayList<>();
        for (ArtifactInstance a : data.artifacts.values()) {
            if (!onlySelectedSlot || a.slot == slot) list.add(a);
        }
        list.sort((a, b) -> {
            boolean aEq = a.uuid.equals(ci.equippedArtifactUuids[a.slot.index()]);
            boolean bEq = b.uuid.equals(ci.equippedArtifactUuids[b.slot.index()]);
            if (aEq != bEq) return aEq ? -1 : 1;
            int rCmp = Integer.compare(b.rarity, a.rarity);
            if (rCmp != 0) return rCmp;
            return Integer.compare(b.level, a.level);
        });
        return list;
    }

    private List<ArtifactInstance> unequippedFodderArtifacts(PlayerGenshinData data, UUID excludeUuid) {
        var equipped = data.getAllEquippedArtifactUuids();
        List<ArtifactInstance> list = new ArrayList<>();
        for (ArtifactInstance a : data.artifacts.values()) {
            if (!a.uuid.equals(excludeUuid) && !equipped.contains(a.uuid)) {
                list.add(a);
            }
        }
        list.sort((a, b) -> {
            int rCmp = Integer.compare(a.rarity, b.rarity);
            return rCmp != 0 ? rCmp : Integer.compare(a.level, b.level);
        });
        return list;
    }

    private int countUnequippedWeaponDupes(PlayerGenshinData data, WeaponInstance target) {
        int count = 0;
        for (WeaponInstance other : data.weapons.values()) {
            if (!other.uuid.equals(target.uuid) && other.weaponId.equals(target.weaponId)) {
                boolean worn = false;
                for (CharacterInstance c : data.roster.values()) {
                    if (other.uuid.equals(c.equippedWeaponUuid)) { worn = true; break; }
                }
                if (!worn) count++;
            }
        }
        return count;
    }

    private int countStrongboxFodder(PlayerGenshinData data) {
        var equipped = data.getAllEquippedArtifactUuids();
        int count = 0;
        for (ArtifactInstance a : data.artifacts.values()) {
            if (a.rarity == 5 && a.level == 0 && !equipped.contains(a.uuid)) count++;
        }
        return count;
    }

    /**
     * Draws a crisp 17×17 mini Character Portrait badge next to any equipped Weapon or Artifact
     * (green border = equipped on current character, cyan/gold border = equipped on another character,
     * dim empty frame = unequipped in bag) so players instantly see who equips what!
     */
    private static void drawEquipOwnerBadge(GuiGraphicsExtractor g, int x, int y, String ownerId, boolean isSelectedChar) {
        if (ownerId == null || ownerId.isEmpty()) {
            g.fill(x + 1, y + 1, x + 16, y + 16, 0x55101420);
            g.outline(x, y, 17, 17, 0x44505C72);
            return;
        }
        Identifier portrait = CharacterSkinManager.getPortraitForCharacter(ownerId);
        g.blit(GuiPipeline.TEXTURED, portrait, x + 1, y + 1, 0f, 0f, 15, 15, 15, 15);
        g.outline(x, y, 17, 17, isSelectedChar ? 0xFF66FF99 : 0xFF55DDFF);
    }

    private String ownerIdOfWeapon(PlayerGenshinData data, UUID weaponUuid) {
        for (CharacterInstance c : data.roster.values()) {
            if (weaponUuid.equals(c.equippedWeaponUuid)) return c.characterId;
        }
        return "";
    }

    private String ownerIdOfArtifact(PlayerGenshinData data, UUID artUuid) {
        for (CharacterInstance c : data.roster.values()) {
            for (UUID eq : c.equippedArtifactUuids) {
                if (artUuid.equals(eq)) return c.characterId;
            }
        }
        return "";
    }

    private String ownerNameOfWeapon(PlayerGenshinData data, UUID weaponUuid, String excludeCharId) {
        for (CharacterInstance c : data.roster.values()) {
            if (!c.characterId.equals(excludeCharId) && weaponUuid.equals(c.equippedWeaponUuid)) {
                return shortCharName(c.def().displayName());
            }
        }
        return "";
    }

    private String ownerNameOfArtifact(PlayerGenshinData data, UUID artUuid, String excludeCharId) {
        for (CharacterInstance c : data.roster.values()) {
            if (c.characterId.equals(excludeCharId)) continue;
            for (UUID eq : c.equippedArtifactUuids) {
                if (artUuid.equals(eq)) return shortCharName(c.def().displayName());
            }
        }
        return "";
    }

    private static String shortCharName(String name) {
        int space = name.indexOf(' ');
        return space > 0 ? name.substring(0, space) : name;
    }

    private static String slotDisplay(ArtifactSlot slot) {
        return switch (slot) {
            case FLOWER -> "Flower";
            case PLUME -> "Plume";
            case SANDS -> "Sands";
            case GOBLET -> "Goblet";
            case CIRCLET -> "Circlet";
        };
    }

    private static String slotShort(ArtifactSlot slot) {
        return switch (slot) {
            case FLOWER -> "Flw";
            case PLUME -> "Plm";
            case SANDS -> "Snd";
            case GOBLET -> "Gob";
            case CIRCLET -> "Cir";
        };
    }

    private static String shortStat(StatType stat) {
        return switch (stat) {
            case CRIT_RATE -> "CR%";
            case CRIT_DMG -> "CD%";
            case ATK_PCT -> "ATK%";
            case HP_PCT -> "HP%";
            case DEF_PCT -> "DEF%";
            case ER_PCT -> "ER%";
            case EM -> "EM";
            default -> stat.label();
        };
    }

    private static String formatSubstatsLine(ArtifactInstance art) {
        if (art.substats.isEmpty()) return "None";
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<StatType, Double> e : art.substats.entrySet()) {
            if (!sb.isEmpty()) sb.append(" · ");
            sb.append(shortStat(e.getKey())).append(" +").append(e.getKey().formatValue(e.getValue()));
        }
        return sb.toString();
    }

    private static String formatActiveSetNames(ComputedStats stats) {
        List<String> names = new ArrayList<>();
        for (ArtifactSet s : stats.activeFourPieceSets()) {
            names.add("4pc " + s.displayName());
        }
        for (ArtifactSet s : stats.activeTwoPieceSets()) {
            if (!stats.activeFourPieceSets().contains(s)) {
                names.add("2pc " + s.displayName());
            }
        }
        return names.isEmpty() ? "None (equip 2 or 4 matching pieces!)" : String.join(" + ", names);
    }

    private void renderTalents(GuiGraphicsExtractor g, int x, int y, int w, int assignY,
                               PlayerGenshinData data, CharacterInstance ci, CharacterDef def) {
        String skillKey = GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_SKILL, "R");
        String burstKey = GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_BURST, "G");
        int btnW = 104;
        int activeTextW = Math.max(80, w - btnW - 28);

        int naBonus = CharacterSpecialPassives.bonusPartyNormalTalent(data);
        int skillBonus = CharacterSpecialPassives.bonusPartySkillTalent(data);
        String naLbl = "Normal Attack  Lv." + (ci.normalTalent + naBonus) + (naBonus > 0 ? " (+" + naBonus + ")" : "");
        String skLbl = skillKey + ": " + def.skillName() + " Lv." + (ci.effectiveSkillTalent() + skillBonus)
                + (skillBonus > 0 ? " (+" + skillBonus + ")" : "");

        drawTalentBadge(g, x, y + 2, ci.characterId, "na", def.element().argbColor());
        g.text(font, fit(naLbl, activeTextW), x + 22, y + 2, 0xFFFFFFFF, true);
        g.text(font, fit(HoldAttackAndSprintRules.holdAttackLabel(ci.characterId), activeTextW), x + 22, y + 12, 0xFFAADDEE, false);

        drawTalentBadge(g, x, y + 26, ci.characterId, "skill", def.element().argbColor());
        g.text(font, fit(skLbl, activeTextW), x + 22, y + 26, def.element().argbColor(), true);
        g.text(font, fit(def.skillDesc(), activeTextW), x + 22, y + 36, 0xFFAAAAAA, false);

        drawTalentBadge(g, x, y + 51, ci.characterId, "burst", 0xFFFFD740);
        g.text(font, fit(burstKey + ": " + def.burstName() + " Lv." + ci.effectiveBurstTalent(), activeTextW),
                x + 22, y + 51, 0xFFFFD740, true);
        g.text(font, fit(def.burstDesc(), activeTextW), x + 22, y + 61, 0xFFAAAAAA, false);

        g.fill(x, y + 73, x + w, y + 74, 0x44FFFFFF);

        int passiveTextW = w - 24;
        int a1Col = ci.hasA1Passive() ? 0xFF88FF99 : 0xFF888899;
        int a4Col = ci.hasA4Passive() ? 0xFF88FF99 : 0xFF888899;

        drawTalentBadge(g, x, y + 77, ci.characterId, "a1", a1Col);
        g.text(font, fit("A1 [" + (ci.hasA1Passive() ? "ON" : "Asc1") + "] " + def.a1Name(), passiveTextW),
                x + 22, y + 77, a1Col, true);
        drawWrapped(g, def.a1Desc(), x + 22, y + 87, passiveTextW, 2, 0xFFCCCCCC);

        drawTalentBadge(g, x, y + 107, ci.characterId, "a4", a4Col);
        g.text(font, fit("A4 [" + (ci.hasA4Passive() ? "ON" : "Asc4") + "] " + def.a4Name(), passiveTextW),
                x + 22, y + 107, a4Col, true);
        drawWrapped(g, def.a4Desc(), x + 22, y + 117, passiveTextW, 2, 0xFFCCCCCC);

        // Special Utility/Combat Passive + Alternate Sprint card!
        int curY = y + 138;
        String spDesc = CharacterSpecialPassives.specialPassiveDescription(ci.characterId);
        String sprintDesc = HoldAttackAndSprintRules.sprintLabel(ci.characterId);
        if ((!spDesc.isEmpty() || !sprintDesc.isEmpty()) && curY + 34 < assignY) {
            int boxH = (!spDesc.isEmpty() && !sprintDesc.isEmpty()) ? 31 : 21;
            g.fill(x, curY, x + w, curY + boxH, 0xBB162230);
            g.outline(x, curY, w, boxH, 0x8866DDAA);
            int ty = curY + 3;
            if (!spDesc.isEmpty()) {
                g.text(font, fit("★ Special: " + spDesc, w - 8), x + 4, ty, 0xFF88FFAA, true);
                ty += 10;
            }
            if (!sprintDesc.isEmpty()) {
                g.text(font, fit("✦ " + sprintDesc, w - 8), x + 4, ty, 0xFF77EEFF, false);
            }
            curY += boxH + 4;
        } else {
            g.fill(x, curY + 2, x + w, curY + 3, 0x44FFFFFF);
            curY += 6;
        }

        if (curY + 14 < assignY) {
            Item tDrop = MinecraftProgressionMaterials.monsterDropFor(def.element());
            String tDropName = MinecraftProgressionMaterials.monsterDropNameFor(def.element());
            int tDropCnt = (this.minecraft != null && this.minecraft.player != null)
                    ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), tDrop) : 0;
            int dragonHeads = (this.minecraft != null && this.minecraft.player != null)
                    ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.DRAGON_HEAD) : 0;
            int tMatX = x;
            tMatX = drawTexMatChip(g, tMatX, curY, CharacterSkinManager.TALENT_BOOK_ICON, "Books " + data.talentBooks, 0xFFFFD966, x + w);
            tMatX = drawItemMatChip(g, tMatX, curY, Items.DRAGON_HEAD, "Crown " + dragonHeads, 0xFFD499FF, x + w);
            drawItemMatChip(g, tMatX, curY, tDrop, tDropName + " " + tDropCnt, 0xFF99FFCC, x + w);
        }
    }

    private void drawTalentBadge(GuiGraphicsExtractor g, int x, int y, String charId, String kind, int borderCol) {
        g.fill(x, y, x + 18, y + 18, 0xCC1B2236);
        Identifier icon = CharacterSkinManager.getTalentIcon(charId, kind);
        if (icon != null) {
            g.blit(GuiPipeline.TEXTURED, icon, x + 1, y + 1, 0f, 0f, 16, 16, 16, 16);
        } else {
            String fallback = switch (kind) {
                case "na" -> "NA";
                case "skill" -> GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_SKILL, "R");
                case "burst" -> GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_BURST, "G");
                case "a1" -> "A1";
                default -> "A4";
            };
            g.text(font, fallback, x + (18 - font.width(fallback)) / 2, y + 5, borderCol, false);
        }
        g.outline(x, y, 18, 18, borderCol);
    }

    private void renderConstellations(GuiGraphicsExtractor g, int x, int y, int w, int assignY,
                                      CharacterInstance ci, CharacterDef def) {
        g.text(font, fit(def.displayName() + " Constellations (C" + ci.constellation + "/6)", w),
                x, y, 0xFFFFD740, true);
        int availH = Math.max(120, assignY - (y + 13) - 3);
        int rowStep = Math.max(22, Math.min(30, availH / 6));
        int maxDescLines = rowStep >= 28 ? 2 : 1;

        for (int i = 0; i < 6; i++) {
            boolean unlocked = ci.constellation > i;
            int ry = y + 13 + i * rowStep;
            int col = unlocked ? 0xFFFFE066 : 0xFF888899;
            String title = "C" + (i + 1) + " [" + (unlocked ? "★" : "Locked") + "] " + def.constellationNames()[i];
            g.text(font, fit(title, w), x, ry, col, true);
            int descCol = unlocked ? 0xFFDDEEFF : 0xFF777788;
            if (maxDescLines == 1) {
                g.text(font, fit(def.constellationDescs()[i], w - 8), x + 8, ry + 10, descCol, false);
            } else {
                drawWrapped(g, def.constellationDescs()[i], x + 8, ry + 10, w - 8, 2, descCol);
            }
        }
    }

    private void drawWrapped(GuiGraphicsExtractor g, String text, int x, int y, int maxPx, int maxLines, int color) {
        if (text == null || text.isEmpty() || maxPx <= 0 || maxLines <= 0) return;
        String[] words = text.split("\\s+");
        StringBuilder current = new StringBuilder();
        int lineIdx = 0;
        for (int i = 0; i < words.length; i++) {
            String word = words[i];
            String candidate = current.isEmpty() ? word : current + " " + word;
            if (font.width(candidate) <= maxPx) {
                current.setLength(0);
                current.append(candidate);
            } else {
                if (lineIdx == maxLines - 1) {
                    StringBuilder rest = new StringBuilder(current);
                    for (int j = i; j < words.length; j++) {
                        if (!rest.isEmpty()) rest.append(' ');
                        rest.append(words[j]);
                    }
                    g.text(font, fit(rest.toString(), maxPx), x, y + lineIdx * 9, color, false);
                    return;
                }
                if (!current.isEmpty()) {
                    g.text(font, current.toString(), x, y + lineIdx * 9, color, false);
                    lineIdx++;
                    current.setLength(0);
                    current.append(word);
                } else {
                    g.text(font, fit(word, maxPx), x, y + lineIdx * 9, color, false);
                    lineIdx++;
                }
            }
        }
        if (!current.isEmpty() && lineIdx < maxLines) {
            g.text(font, fit(current.toString(), maxPx), x, y + lineIdx * 9, color, false);
        }
    }

    private int drawItemMatChip(GuiGraphicsExtractor g, int x, int y, Item item, String label, int color, int maxRightX) {
        if (x + 16 >= maxRightX) return x;
        int iconSize = 12;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        float sc = iconSize / 16.0f;
        g.pose().scale(sc, sc);
        g.fakeItem(new ItemStack(item), 0, 0);
        g.pose().popMatrix();
        String fitted = fit(label, Math.max(0, maxRightX - (x + iconSize + 2)));
        g.text(font, fitted, x + iconSize + 2, y + 2, color, false);
        return x + iconSize + 2 + font.width(fitted) + 8;
    }

    private int drawTexMatChip(GuiGraphicsExtractor g, int x, int y, Identifier tex, String label, int color, int maxRightX) {
        if (x + 16 >= maxRightX) return x;
        int iconSize = 12;
        g.blit(GuiPipeline.TEXTURED, tex, x, y, 0f, 0f, iconSize, iconSize, iconSize, iconSize);
        String fitted = fit(label, Math.max(0, maxRightX - (x + iconSize + 2)));
        g.text(font, fitted, x + iconSize + 2, y + 2, color, false);
        return x + iconSize + 2 + font.width(fitted) + 8;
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

    private int findPartyIndex(PlayerGenshinData data, String charId) {
        for (int i = 0; i < 4; i++) {
            if (charId.equals(data.party[i])) return i;
        }
        return -1;
    }

    private void renderTeamPresets(GuiGraphicsExtractor g, int x, int y, int w, PlayerGenshinData data) {
        g.text(font, fit("Active Party (Multi-Traveler teams supported!):", w), x, y, 0xFFFFD966, true);
        int curSlotW = (w - 9) / 4;
        for (int s = 0; s < 4; s++) {
            String cid = data.party[s];
            CharacterDef d = CharacterRegistry.get(cid);
            int sx = x + s * (curSlotW + 3);
            g.fill(sx, y + 10, sx + curSlotW, y + 24, 0xBB1B2436);
            g.outline(sx, y + 10, curSlotW, 14, d.element().argbColor());
            g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getPortraitForCharacter(cid),
                    sx + 1, y + 11, 0f, 0f, 12, 12, 12, 12);
            g.text(font, fit(d.displayName(), curSlotW - 16), sx + 15, y + 13, 0xFFEEEEEE, false);
        }

        g.text(font, "Team Presets (1-6):", x, y + 29, 0xFF88EEFF, true);

        int listStartY = y + 45;
        int rowH = 25;
        for (int p = 0; p < PlayerGenshinData.TEAM_PRESET_COUNT; p++) {
            int ry = listStartY + p * rowH;
            boolean has = data.hasTeamPreset(p);
            g.fill(x, ry, x + w - 90, ry + rowH - 2, has ? 0xAA182436 : 0x66141824);
            g.outline(x, ry, w - 90, rowH - 2, has ? 0xFF4A7898 : 0xFF333A4A);

            String pname = (data.teamPresetNames[p] != null && !data.teamPresetNames[p].isBlank())
                    ? data.teamPresetNames[p] : ("Team " + (p + 1));
            g.text(font, fit((p + 1) + ". " + pname, 76), x + 4, ry + 7, has ? 0xFFFFE088 : 0xFF888899, true);

            if (has) {
                int px = x + 82;
                for (int s = 0; s < 4; s++) {
                    String cid = data.teamPresets[p][s];
                    if (cid == null || cid.isEmpty()) continue;
                    CharacterDef d = CharacterRegistry.get(cid);
                    g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getPortraitForCharacter(cid),
                            px, ry + 3, 0f, 0f, 16, 16, 16, 16);
                    g.outline(px, ry + 3, 16, 16, d.element().argbColor());
                    px += 19;
                }
            } else {
                g.text(font, "Empty slot — click Save", x + 84, ry + 7, 0xFF777E8E, false);
            }
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0.0) {
            int dir = scrollY > 0 ? -1 : 1;
            PlayerGenshinData data = ClientGenshinState.playerData;
            int panelW = panelWidth();
            int panelH = panelHeight();
            int left = (this.width - panelW) / 2;
            int top = (this.height - panelH) / 2;
            // Scrolling over the left Character Selector sidebar flips roster pages!
            if (data != null && mouseX >= left && mouseX <= left + SIDEBAR_DIVIDER_X && mouseY >= top && mouseY <= top + panelH) {
                int perPage = rosterPerPage(top, panelH);
                int pages = Math.max(1, (filteredRoster(data).size() + perPage - 1) / perPage);
                if (pages > 1) {
                    rosterPage = Math.max(0, Math.min(pages - 1, rosterPage + dir));
                    refreshAfterSync();
                    return true;
                }
            }
            if (activeTab == Tab.ARTIFACTS && data != null) {
                if (artifactSubTab == ArtifactSubTab.EQUIP) {
                    CharacterInstance ci = data.roster.getOrDefault(selectedCharId, data.getActiveCharacter());
                    ArtifactSlot selSlot = ArtifactSlot.byIndex(Math.max(0, Math.min(4, selectedEnhanceSlot)));
                    int count = filteredBagArtifacts(data, ci, selSlot, filterBagBySlot).size();
                    int pages = Math.max(1, (count + BAG_GRID_PER_PAGE - 1) / BAG_GRID_PER_PAGE);
                    if (pages > 1) {
                        artifactGridPage = Math.max(0, Math.min(pages - 1, artifactGridPage + dir));
                        refreshAfterSync();
                        return true;
                    }
                } else if (artifactSubTab == ArtifactSubTab.CREATIVE) {
                    int pages = Math.max(1, (ArtifactSet.values().length + CREATIVE_GRID_PER_PAGE - 1) / CREATIVE_GRID_PER_PAGE);
                    if (pages > 1) {
                        creativeSetPage = Math.max(0, Math.min(pages - 1, creativeSetPage + dir));
                        refreshAfterSync();
                        return true;
                    }
                }
            } else if (activeTab == Tab.WEAPONS && data != null) {
                CharacterInstance ci = data.roster.getOrDefault(selectedCharId, data.getActiveCharacter());
                int count = sortedCompatibleWeapons(data, ci).size();
                if (count > 3) {
                    listScroll = Math.max(0, Math.min(count - 1, listScroll + dir));
                    refreshAfterSync();
                    return true;
                }
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (searchBox != null && searchBox.isFocused()) {
            if (event.key() == 256) { // ESC unfocuses search box
                searchBox.setFocused(false);
                return true;
            }
            if (searchBox.keyPressed(event)) return true;
        }
        if (presetNameBox != null && presetNameBox.isFocused()) {
            if (event.key() == 256) {
                presetNameBox.setFocused(false);
                return true;
            }
            if (presetNameBox.keyPressed(event)) return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static String setShortCode(ArtifactSet set) {
        String[] words = set.displayName().replace("'", "").split("[\\s-]+");
        StringBuilder code = new StringBuilder();
        for (String w : words) {
            if (w.isEmpty()) continue;
            String low = w.toLowerCase(java.util.Locale.ROOT);
            if (code.length() > 0 && (low.equals("of") || low.equals("the") || low.equals("in") || low.equals("and") || low.equals("from") || low.equals("a"))) {
                continue;
            }
            code.append(Character.toUpperCase(w.charAt(0)));
            if (code.length() >= 3) break;
        }
        if (code.length() < 2 && words.length > 0 && words[0].length() >= 2) {
            return words[0].substring(0, Math.min(3, words[0].length())).toUpperCase(java.util.Locale.ROOT);
        }
        return code.toString();
    }

    /** Genshin-style rarity-framed Bag Grid tile for a single owned ArtifactInstance. */
    private final class ArtifactGridTile extends AbstractButton {
        final ArtifactInstance artifact;
        final String ownerId;
        final boolean wornHere;
        private final Runnable onClickAction;

        ArtifactGridTile(int x, int y, int width, int height, ArtifactInstance artifact,
                         String ownerId, boolean wornHere, Runnable onClickAction) {
            super(x, y, width, height, Component.empty());
            this.artifact = artifact;
            this.ownerId = ownerId;
            this.wornHere = wornHere;
            this.onClickAction = onClickAction;
        }

        @Override
        public void onPress(InputWithModifiers input) {
            if (!wornHere) {
                onClickAction.run();
            }
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g) {
            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();
            drawRarityRectBg(g, x, y, w, h, artifact.rarity);

            int iconSize = Math.min(20, Math.min(w - 4, h - 4));
            Identifier icon = CharacterSkinManager.getArtifactIcon(artifact.set, artifact.slot);
            g.blit(GuiPipeline.TEXTURED, icon, x + 2, y + (h - iconSize) / 2, 0f, 0f, iconSize, iconSize, iconSize, iconSize);

            // Mini owner portrait in top-right corner when equipped
            if (ownerId != null && !ownerId.isEmpty()) {
                int pSize = 10;
                int px = x + w - pSize - 2;
                int py = y + 2;
                g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getPortraitForCharacter(ownerId),
                        px, py, 0f, 0f, pSize, pSize, pSize, pSize);
                g.outline(px - 1, py - 1, pSize + 2, pSize + 2, wornHere ? 0xFF66FF99 : 0xFF55DDFF);
            }

            // Crisp +Lv pill in bottom-right corner
            String lvTxt = "+" + artifact.level;
            int lw = font.width(lvTxt);
            int lx = x + w - lw - 2;
            int ly = y + h - 9;
            g.fill(lx - 1, ly - 1, x + w - 1, y + h - 1, 0xCC0D121D);
            g.text(font, lvTxt, lx, ly, artifact.level >= artifact.maxLevel() ? 0xFFFFE066 : 0xFFEEEEEE, false);

            if (isHovered()) {
                g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0x2AFFFFFF);
            }
            int border = isHovered() ? 0xFFFFFFFF
                    : (wornHere ? 0xFF66FF99 : (ownerId != null && !ownerId.isEmpty() ? 0xFF55DDFF : rarityBorderColor(artifact.rarity)));
            g.outline(x, y, w, h, border);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    /** Creative Mode full-catalog Artifact Set icon tile (displays all 55 Genshin sets in a clean grid). */
    private final class CreativeSetTile extends AbstractButton {
        final ArtifactSet set;
        private final ArtifactSlot previewSlot;
        private final int rarity;
        private final boolean selected;
        private final Runnable onSelect;

        CreativeSetTile(int x, int y, int width, int height, ArtifactSet set, ArtifactSlot previewSlot,
                        int rarity, boolean selected, Runnable onSelect) {
            super(x, y, width, height, Component.empty());
            this.set = set;
            this.previewSlot = previewSlot;
            this.rarity = rarity;
            this.selected = selected;
            this.onSelect = onSelect;
        }

        @Override
        public void onPress(InputWithModifiers input) {
            onSelect.run();
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g) {
            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();
            drawRarityRectBg(g, x, y, w, h, rarity);

            int iconSize = Math.min(20, h - 4);
            Identifier icon = CharacterSkinManager.getArtifactIcon(set, previewSlot);
            g.blit(GuiPipeline.TEXTURED, icon, x + 2, y + (h - iconSize) / 2, 0f, 0f, iconSize, iconSize, iconSize, iconSize);

            String tag = setShortCode(set);
            int tx = x + 2 + iconSize + 1;
            int availW = Math.max(0, x + w - tx - 2);
            if (availW >= 8) {
                g.text(font, fit(tag, availW), tx, y + (h - 8) / 2, selected ? 0xFFFFFFFF : 0xFFFFF0C8, true);
            }

            if (isHovered() || selected) {
                g.fill(x + 1, y + 1, x + w - 1, y + h - 1, selected ? 0x33FFE888 : 0x26FFFFFF);
            }
            int border = selected ? 0xFFFFFFFF : (isHovered() ? 0xFFFFF088 : rarityBorderColor(rarity));
            g.outline(x, y, w, h, border);
            if (selected) {
                g.outline(x + 1, y + 1, w - 2, h - 2, 0xFFFFD740);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
