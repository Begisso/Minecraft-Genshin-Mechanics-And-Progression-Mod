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
import com.genshincraft.character.SpecialQuestBuffs;
import com.genshincraft.character.StatType;
import com.genshincraft.character.WorldSenseRules;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.GenshinCraftClient;
import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.client.sound.GenshinClientSounds;
import com.genshincraft.sound.GenshinSounds;
import com.genshincraft.client.ui.InlineIconTextRenderer;
import com.genshincraft.client.ui.MenuTextRenderer;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.economy.GoldMoraEconomy;
import com.genshincraft.economy.MinecraftProgressionMaterials;
import com.genshincraft.element.Element;
import com.genshincraft.item.DustOfEnlightenmentItem;
import com.genshincraft.item.ModItems;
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
import net.minecraft.client.input.MouseButtonEvent;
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
    private enum WeaponSubTab { EQUIP_UPGRADE, ENCHANT }
    private enum ArtifactSubTab { EQUIP, ENHANCE, STRONGBOX, SHAPER, CREATIVE }

    private static final int BAG_GRID_COLS = 6;
    private static final int BAG_GRID_ROWS = 4;
    private static final int BAG_GRID_PER_PAGE = BAG_GRID_COLS * BAG_GRID_ROWS;
    private static final int SHAPER_GRID_COLS = 4;
    private static final int SHAPER_GRID_ROWS = 5;
    private static final int SHAPER_GRID_PER_PAGE = SHAPER_GRID_COLS * SHAPER_GRID_ROWS;
    private static final int CREATIVE_GRID_COLS = 8;
    private static final int CREATIVE_GRID_ROWS = 3;
    private static final int CREATIVE_GRID_PER_PAGE = CREATIVE_GRID_COLS * CREATIVE_GRID_ROWS;

    private String selectedCharId;
    private Tab activeTab = Tab.OVERVIEW;
    private WeaponSubTab weaponSubTab = WeaponSubTab.EQUIP_UPGRADE;
    private int weaponEnchantCatIdx = 0; // 0=All, 1=Core, 2=Flow, 3=Elem, 4=Tact
    private int weaponEnchantScroll = 0;
    private ArtifactSubTab artifactSubTab = ArtifactSubTab.EQUIP;
    private int rosterPage = 0;
    private int elementFilterIdx = 0;
    private String searchQuery = "";
    private String presetNameDraft = "";
    private EditBox searchBox;
    private EditBox presetNameBox;
    private int listScroll = 0;
    private int talentScrollPx = 0;
    private int talentMaxScrollPx = 0;
    private int artifactGridPage = 0;
    private int strongboxSetIdx = 0;
    private int selectedEnhanceSlot = 0;
    private boolean filterBagBySlot = true;
    private boolean shaperTransmuteMode = false;
    private boolean shaperOnlyEquipped = false;
    private int shaperGridPage = 0;
    private UUID shaperSelectedArtifactUuid = null;
    private int shaperOldSubIdx = 0;
    private int shaperNewSubIdx = 0;
    private int shaperPriority2Idx = 1;
    private int shaperElixirSetIdx = 0;
    private int shaperElixirSlotIdx = 3; // Default Goblet
    private int shaperElixirMainIdx = 0;
    private int shaperElixirSub1Idx = 0; // CRIT Rate
    private int shaperElixirSub2Idx = 1; // CRIT DMG
    private int creativeSetPage = 0;
    private int creativeSetIdx = 0;
    private int creativeSlotIdx = 0;
    private int creativeMainStatIdx = 0;
    private boolean creativeMaxLevel = true;
    private int creativeRarity = 5;
    private final List<ArtifactGridTile> activeBagGridTiles = new ArrayList<>();
    private final List<CreativeSetTile> activeCreativeSetTiles = new ArrayList<>();
    private boolean playedOpenSound = false;
    private long lastUiSyncSignature = Long.MIN_VALUE;

    private boolean isCreativePlayer() {
        return this.minecraft != null && this.minecraft.player != null && this.minecraft.player.isCreative();
    }

    public CharacterMenuScreen() {
        super(Component.literal("GenshinCraft — Characters & Party"));
        PlayerGenshinData data = ClientGenshinState.playerData;
        this.selectedCharId = data != null ? data.getActiveCharacter().characterId : "traveler_anemo";
    }

    /** Opens directly onto the Artifacts -> Artifact Shaper sub-tab (used by Dust of Enlightenment & Sanctifying Elixir). */
    public static CharacterMenuScreen openArtifactShaper(String mode) {
        CharacterMenuScreen screen = new CharacterMenuScreen();
        screen.activeTab = Tab.ARTIFACTS;
        screen.artifactSubTab = ArtifactSubTab.SHAPER;
        screen.shaperTransmuteMode = "transmute".equalsIgnoreCase(mode);
        PlayerGenshinData data = ClientGenshinState.playerData;
        if (data != null) {
            CharacterInstance act = data.getActiveCharacter();
            if (act != null) {
                for (UUID aid : act.equippedArtifactUuids) {
                    if (aid != null && data.artifacts.containsKey(aid)) {
                        screen.shaperSelectedArtifactUuid = aid;
                        break;
                    }
                }
            }
            if (screen.shaperSelectedArtifactUuid == null && !data.artifacts.isEmpty()) {
                screen.shaperSelectedArtifactUuid = data.artifacts.keySet().iterator().next();
            }
        }
        return screen;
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

    public static long computeUiSyncSignature(PlayerGenshinData data) {
        return PlayerGenshinData.computeMenuSyncSignature(data);
    }

    /** Always rebuilds menu widgets after a local UI click, filter, tab switch, or page flip. */
    private void rebuildMenu() {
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

    /**
     * Called on periodic server sync packets: skips widget teardown/recreation when nothing
     * structurally changed so hovered artifact tiles and inspection panels never flicker!
     */
    public void refreshAfterSync() {
        PlayerGenshinData data = ClientGenshinState.playerData;
        long sig = computeUiSyncSignature(data);
        if (sig == lastUiSyncSignature) {
            return;
        }
        rebuildMenu();
    }

    private Element currentElementFilter() {
        if (elementFilterIdx <= 0) return null;
        Element[] seven = Element.sevenElements();
        return seven[(elementFilterIdx - 1) % seven.length];
    }

    public static List<String> sortRosterTeamFirst(List<String> characterIds, String[] party) {
        return PlayerGenshinData.sortRosterTeamFirst(characterIds, party);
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
        return sortRosterTeamFirst(out, data.party);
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
        lastUiSyncSignature = computeUiSyncSignature(data);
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
        searchBox.setHint(Component.literal("Search character"));
        searchBox.setValue(searchQuery);
        searchBox.setResponder(val -> {
            if (!val.equals(searchQuery)) {
                searchQuery = val;
                rosterPage = 0;
                rebuildMenu();
            }
        });
        addRenderableWidget(searchBox);

        Element filter = currentElementFilter();
        String filterText = filter == null ? "El: ALL" : "El: " + filter.displayName();
        int filterBtnX = filter == null ? (left + 6) : (left + 22);
        int filterBtnW = filter == null ? SIDEBAR_CONTENT_W : (SIDEBAR_CONTENT_W - 16);
        addRenderableWidget(Button.builder(Component.literal(filterText), b -> {
            elementFilterIdx = (elementFilterIdx + 1) % 8;
            rosterPage = 0;
            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            rebuildMenu();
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
            String label = prefix + itemDef.displayName();
            Button btn = Button.builder(Component.literal(label), b -> {
                selectedCharId = cid;
                listScroll = 0;
                talentScrollPx = 0;
                GenshinClientSounds.playUi(GenshinSounds.UI_CHAR_SELECT);
                rebuildMenu();
            }).bounds(charBtnX, listY + i * 20, charBtnW, 18).build();
            if (cid.equals(selectedCharId)) {
                btn.active = false;
            }
            addRenderableWidget(btn);
        }

        int pageY = top + panelH - 22;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> {
            rosterPage = (rosterPage - 1 + totalPages) % totalPages;
            rebuildMenu();
        }).bounds(left + 6, pageY, 24, 16).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> {
            rosterPage = (rosterPage + 1) % totalPages;
            rebuildMenu();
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
            Button tabBtn = Button.builder(Component.literal(tabNames[i]), b -> {
                activeTab = t;
                listScroll = 0;
                talentScrollPx = 0;
                GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
                rebuildMenu();
            }).bounds(bx, top + 6, bw, 18).build();
            if (t == activeTab) {
                tabBtn.active = false;
            }
            addRenderableWidget(tabBtn);
        }

        // Bottom Party Assign + Archive + Guide + Statues Teleport + Wish Bar
        int assignY = top + panelH - 23;
        int wishW = 36;
        int statueW = 46;
        int guideW = 36;
        int archiveW = 46;
        int slotGap = 2;
        int rightClusterW = wishW + statueW + guideW + archiveW + 13;
        int slotW = Math.max(24, Math.min(44, (contentW - rightClusterW - slotGap * 3) / 4));
        for (int s = 0; s < 4; s++) {
            int slot = s;
            String slotLbl = slotW >= 34 ? ("Set [" + (slot + 1) + "]") : ("[" + (slot + 1) + "]");
            addRenderableWidget(Button.builder(Component.literal(slotLbl), b ->
                    sendAction("ASSIGN_PARTY", selectedCharId, "", slot)
            ).bounds(contentX + s * (slotW + slotGap), assignY, slotW, 18).build());
        }
        int wishX = contentX + contentW - wishW;
        int statueX = wishX - statueW - 3;
        int guideX = statueX - guideW - 3;
        int archiveX = guideX - archiveW - 3;
        addRenderableWidget(Button.builder(Component.literal("Archive"), b -> {
            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            sendAction("SYNC_ARCHIVE", "", "", 0);
            if (this.minecraft != null) this.minecraft.gui.setScreen(new ArchiveScreen(this));
        }).bounds(archiveX, assignY, archiveW, 18).build());
        addRenderableWidget(Button.builder(Component.literal("Guide"), b -> {
            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
            if (this.minecraft != null) this.minecraft.gui.setScreen(new InstructionsScreen(this));
        }).bounds(guideX, assignY, guideW, 18).build());
        addRenderableWidget(Button.builder(Component.literal("Statues"), b ->
                sendAction("STATUE_REQUEST_SYNC", "", "", 1)
        ).bounds(statueX, assignY, statueW, 18).build());
        addRenderableWidget(Button.builder(Component.literal("Wish"), b -> {
            if (this.minecraft != null) this.minecraft.gui.setScreen(new WishScreen(""));
        }).bounds(wishX, assignY, wishW, 18).build());

        int bodyY = top + 28;
        switch (activeTab) {
            case OVERVIEW -> {
                int btnColW = 132;
                int btnX = contentX + contentW - btnColW;
                addRenderableWidget(new IconActionButton(btnX, bodyY, 64, 18, "+1 Quartz", Items.QUARTZ, null,
                        () -> sendAction("LEVEL_UP", selectedCharId, "", 1)));
                addRenderableWidget(new IconActionButton(btnX + 67, bodyY, 65, 18, "+5 Quartz", Items.QUARTZ, null,
                        () -> sendAction("LEVEL_UP", selectedCharId, "", 5)));

                if (ci.canLevelBreak()) {
                    int nextCap = ci.level == 90 ? 95 : 100;
                    int starCost = ci.netherStarsForLevelBreak();
                    String brkLbl = "★ Lv." + nextCap + " (" + starCost + ")";
                    addRenderableWidget(new IconActionButton(btnX, bodyY + 20, btnColW, 18, brkLbl, Items.NETHER_STAR, null,
                            () -> sendAction("LEVEL_BREAK", selectedCharId, "", 0)));
                } else if (ci.hasUnlockedAlternateSkin()) {
                    String outfitTxt = ci.useAlternateSkin
                            ? "★ Outfit: " + com.genshincraft.character.AlternateSkinRegistry.outfitName(ci.characterId)
                            : "★ Outfit: Default (Switch)";
                    addRenderableWidget(Button.builder(Component.literal(outfitTxt),
                                    b -> sendAction("TOGGLE_SKIN", selectedCharId, "", 0))
                            .bounds(btnX, bodyY + 20, btnColW, 18).build());
                } else {
                    int lapisReq = MinecraftProgressionMaterials.ascensionLapisBlockCost(ci.ascension);
                    int gemTier = MinecraftProgressionMaterials.ascensionGemTier(ci.ascension);
                    String ascLbl = ci.canAscend()
                            ? (lapisReq > 0 ? "★ Ascend (" + lapisReq + ")" : "★ Ascend!")
                            : "Ascension " + ci.ascension + "/6";
                    Item ascItem = lapisReq > 0 ? Items.LAPIS_BLOCK : null;
                    Identifier ascTex = lapisReq > 0 ? null : CharacterSkinManager.getElementGemIcon(ci.def().element(), gemTier);
                    addRenderableWidget(new IconActionButton(btnX, bodyY + 20, btnColW, 18, ascLbl, ascItem, ascTex,
                            () -> sendAction("ASCEND", selectedCharId, "", 0)));
                }

                // 4-Tier Gem Crafting (3->1) + Dust of Azoth Powder Element Conversion!
                int craftW = 68;
                int convW = 82;
                int gx = contentX + contentW - craftW - convW - 3;
                int gemCraftTier = Math.min(MinecraftProgressionMaterials.TIER_GEM,
                        MinecraftProgressionMaterials.ascensionGemTier(ci.ascension));
                addRenderableWidget(new IconActionButton(gx, bodyY + 141, craftW, 15, "3->1", null,
                        CharacterSkinManager.getElementGemIcon(ci.def().element(), gemCraftTier),
                        () -> sendAction("CRAFT_GEM_TIER", selectedCharId, "", -1)));
                addRenderableWidget(new IconActionButton(gx + craftW + 3, bodyY + 141, convW, 15, "Convert", null,
                        CharacterSkinManager.DUST_OF_AZOTH_ICON,
                        () -> sendAction("CONVERT_GEM_POWDER", selectedCharId, "", -1)));
            }
            case WEAPONS -> {
                WeaponInstance eq = ci.equippedWeaponUuid == null ? null : data.weapons.get(ci.equippedWeaponUuid);
                int subGap = 4;
                int subW = (contentW - subGap) / 2;
                addRenderableWidget(Button.builder(Component.literal("1. Equip & Upgrade"), b -> {
                    weaponSubTab = WeaponSubTab.EQUIP_UPGRADE;
                    rebuildMenu();
                }).bounds(contentX, bodyY, subW, 16).build());
                addRenderableWidget(Button.builder(Component.literal("2. Enchant Weapon (40)"), b -> {
                    weaponSubTab = WeaponSubTab.ENCHANT;
                    rebuildMenu();
                }).bounds(contentX + subW + subGap, bodyY, contentW - subW - subGap, 16).build());

                int sy = bodyY + 20;
                if (weaponSubTab == WeaponSubTab.EQUIP_UPGRADE) {
                    if (eq != null) {
                        int btnRowY = sy + 43;
                        int gap = 2;
                        int innerW = contentW - 6;
                        int w1 = innerW * 19 / 100;
                        int w2 = innerW * 20 / 100;
                        int w3 = innerW * 21 / 100;
                        int w4 = innerW * 20 / 100;
                        int w5 = innerW - w1 - w2 - w3 - w4 - gap * 4;

                        IconActionButton lvGlow = new IconActionButton(contentX + 3, btnRowY, w1, 17,
                                "+5 Glow", Items.GLOWSTONE_DUST, null,
                                () -> sendAction("LEVEL_WEAPON", selectedCharId, eq.uuid.toString(), 5));
                        if (eq.level >= 90 || eq.canAscend()) lvGlow.active = false;
                        addRenderableWidget(lvGlow);

                        IconActionButton lvAmeth = new IconActionButton(contentX + 3 + w1 + gap, btnRowY, w2, 17,
                                "+6 Ameth", Items.AMETHYST_SHARD, null,
                                () -> sendAction("LEVEL_WEAPON_AMETHYST", selectedCharId, eq.uuid.toString(), 6));
                        if (eq.level >= 90 || eq.canAscend()) lvAmeth.active = false;
                        addRenderableWidget(lvAmeth);

                        IconActionButton feedBtn = new IconActionButton(contentX + 3 + w1 + gap + w2 + gap, btnRowY, w3, 17,
                                "Feed 3-4★", Items.ANVIL, null,
                                () -> sendAction("AUTO_FEED_WEAPON_FODDER", selectedCharId, eq.uuid.toString(), 4));
                        if (eq.level >= 90 || eq.canAscend()) feedBtn.active = false;
                        addRenderableWidget(feedBtn);

                        String ascLbl = eq.canAscend() ? "★ Ascend!" : ("Asc " + eq.ascension + "/6");
                        IconActionButton ascBtn = new IconActionButton(contentX + 3 + w1 + gap + w2 + gap + w3 + gap, btnRowY, w4, 17,
                                ascLbl, MinecraftProgressionMaterials.weaponAscensionMetal(eq.ascension), null,
                                () -> sendAction("ASCEND_WEAPON", selectedCharId, eq.uuid.toString(), 0));
                        if (!eq.canAscend()) ascBtn.active = false;
                        addRenderableWidget(ascBtn);

                        int dupes = countUnequippedWeaponDupes(data, eq);
                        String refLbl = eq.refinement >= 5 ? "Max R5" : ("R" + eq.refinement + "->" + (eq.refinement + 1) + "(" + dupes + ")");
                        IconActionButton refBtn = new IconActionButton(contentX + 3 + w1 + gap + w2 + gap + w3 + gap + w4 + gap, btnRowY, w5, 17,
                                refLbl, null, CharacterSkinManager.getWeaponIcon(eq.weaponId),
                                () -> sendAction("REFINE_WEAPON", selectedCharId, eq.uuid.toString(), 1));
                        if (eq.refinement >= 5) refBtn.active = false;
                        addRenderableWidget(refBtn);
                    }

                    List<WeaponInstance> compatible = sortedCompatibleWeapons(data, ci);
                    int rowY = sy + 77;
                    int rowStep = 19;
                    int visibleSlots = Math.max(2, Math.min(5, (assignY - 4 - rowY) / rowStep));
                    int maxShow = Math.min(visibleSlots, compatible.size());
                    int start = Math.max(0, Math.min(listScroll, Math.max(0, compatible.size() - visibleSlots)));
                    boolean needsScroll = compatible.size() > visibleSlots;
                    int listBtnX = contentX + 40;
                    int listBtnW = contentW - 40 - (needsScroll ? 22 : 0);

                    for (int i = 0; i < maxShow; i++) {
                        WeaponInstance w = compatible.get(start + i);
                        WeaponDef wDef = w.def();
                        String ownerId = ownerIdOfWeapon(data, w.uuid);
                        boolean equippedHere = ci.characterId.equals(ownerId);
                        String ownerTag = ownerId.isEmpty() ? ""
                                : (equippedHere ? "[EQ] " : "[" + shortCharName(CharacterRegistry.get(ownerId).displayName()) + "] ");
                        String enchTag = w.enchantments.isEmpty() ? "" : (" ✦" + w.enchantments.size());
                        String btnTxt = ownerTag + wDef.rarity() + "★ " + wDef.displayName()
                                + " Lv." + w.level + "/" + w.maxLevelForAscension() + " R" + w.refinement + enchTag;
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
                            rebuildMenu();
                        }).bounds(scrollX, rowY, 20, 17).build());
                        addRenderableWidget(Button.builder(Component.literal("v"), b -> {
                            listScroll = Math.min(compatible.size() - 1, listScroll + 3);
                            rebuildMenu();
                        }).bounds(scrollX, rowY + (visibleSlots - 1) * rowStep, 20, 17).build());
                    }
                } else {
                    // === WEAPON SUB-TAB 2: ENCHANT WEAPON (40 ENCHANTMENTS ACROSS 4 SLOTS) ===
                    int wl = data.getWorldLevel();
                    if (eq != null) {
                        // 4 Active Category Slot remove buttons `[×]` along top summary bar
                        var cats = com.genshincraft.enchantment.GenshinWeaponEnchantment.Category.values();
                        int eSlotGap = 3;
                        int eSlotW = (contentW - 6 - eSlotGap * 3) / 4;
                        for (int cIdx = 0; cIdx < cats.length; cIdx++) {
                            var cat = cats[cIdx];
                            var activeEnch = findActiveEnchantInCategory(eq, cat);
                            if (activeEnch != null) {
                                int sx = contentX + 3 + cIdx * (eSlotW + eSlotGap);
                                addRenderableWidget(Button.builder(Component.literal("×"), b ->
                                        sendAction("REMOVE_GENSHIN_WEAPON_ENCHANT", selectedCharId,
                                                eq.uuid.toString() + "|" + activeEnch.id, 0))
                                        .bounds(sx + eSlotW - 14, sy + 20, 14, 14).build());
                            }
                        }
                    }

                    // 5 Category filter buttons: All / Core / Flow / Elem / Tact
                    String[] catLabels = {"All(40)", "Core(10)", "Flow(10)", "Elem(10)", "Tact(10)"};
                    int catY = sy + 39;
                    int catGap = 2;
                    int catW = (contentW - catGap * (catLabels.length - 1)) / catLabels.length;
                    for (int i = 0; i < catLabels.length; i++) {
                        final int idx = i;
                        int cx = contentX + i * (catW + catGap);
                        int cw = (i == catLabels.length - 1) ? (contentX + contentW - cx) : catW;
                        Button cb = Button.builder(Component.literal(catLabels[i]), b -> {
                            weaponEnchantCatIdx = idx;
                            weaponEnchantScroll = 0;
                            rebuildMenu();
                        }).bounds(cx, catY, cw, 15).build();
                        if (weaponEnchantCatIdx == idx) cb.active = false;
                        addRenderableWidget(cb);
                    }

                    List<com.genshincraft.enchantment.GenshinWeaponEnchantment> filteredEnchs = filteredWeaponEnchantments();
                    int eListY = sy + 57;
                    int rowH = 26;
                    int visibleRows = Math.max(2, Math.min(5, (assignY - 4 - eListY) / rowH));
                    int maxScroll = Math.max(0, filteredEnchs.size() - visibleRows);
                    weaponEnchantScroll = Math.max(0, Math.min(weaponEnchantScroll, maxScroll));
                    boolean needsScroll = filteredEnchs.size() > visibleRows;
                    int btnW = 58;
                    int actBtnX = contentX + contentW - btnW - (needsScroll ? 22 : 2);

                    for (int i = 0; i < Math.min(visibleRows, filteredEnchs.size()); i++) {
                        var ench = filteredEnchs.get(weaponEnchantScroll + i);
                        int ry = eListY + i * rowH;
                        int curLv = eq != null ? eq.getEnchantmentLevel(ench) : 0;
                        int cap = ench.maxLevelForWorldLevel(wl);
                        String lbl = (eq == null) ? "No Wep"
                                : (curLv >= cap ? "MAX" : (curLv == 0 ? "Apply Lv.1" : ("+1 -> Lv." + (curLv + 1))));
                        Button applyBtn = Button.builder(Component.literal(lbl), b -> {
                            if (eq != null) {
                                sendAction("ENCHANT_GENSHIN_WEAPON", selectedCharId, eq.uuid.toString() + "|" + ench.id, 0);
                            }
                        }).bounds(actBtnX, ry + 4, btnW, 17).build();
                        if (eq == null || curLv >= cap) applyBtn.active = false;
                        addRenderableWidget(applyBtn);
                    }

                    if (needsScroll) {
                        int scrollX = contentX + contentW - 20;
                        addRenderableWidget(Button.builder(Component.literal("^"), b -> {
                            weaponEnchantScroll = Math.max(0, weaponEnchantScroll - 2);
                            rebuildMenu();
                        }).bounds(scrollX, eListY, 20, 17).build());
                        addRenderableWidget(Button.builder(Component.literal("v"), b -> {
                            weaponEnchantScroll = Math.min(maxScroll, weaponEnchantScroll + 2);
                            rebuildMenu();
                        }).bounds(scrollX, eListY + Math.max(1, visibleRows - 1) * rowH + 4, 20, 17).build());
                    }
                }
            }
            case ARTIFACTS -> {
                boolean creative = isCreativePlayer();
                if (artifactSubTab == ArtifactSubTab.CREATIVE && !creative) {
                    artifactSubTab = ArtifactSubTab.EQUIP;
                }
                ArtifactSubTab[] subTabs = creative
                        ? new ArtifactSubTab[]{ArtifactSubTab.EQUIP, ArtifactSubTab.ENHANCE, ArtifactSubTab.STRONGBOX, ArtifactSubTab.SHAPER, ArtifactSubTab.CREATIVE}
                        : new ArtifactSubTab[]{ArtifactSubTab.EQUIP, ArtifactSubTab.ENHANCE, ArtifactSubTab.STRONGBOX, ArtifactSubTab.SHAPER};
                String[] subNames = creative
                        ? new String[]{"1. Equip", "2. Level Up", "3. Strongbox", "4. Shaper", "5. Creative"}
                        : new String[]{"1. Equip Grid", "2. Level Up", "3. Strongbox", "4. Shaper"};
                int subGap = 3;
                int subCount = subTabs.length;
                int subW = (contentW - subGap * (subCount - 1)) / subCount;
                for (int i = 0; i < subCount; i++) {
                    ArtifactSubTab st = subTabs[i];
                    int sx = contentX + i * (subW + subGap);
                    int bw = (i == subCount - 1) ? (contentX + contentW - sx) : subW;
                    Button sb = Button.builder(Component.literal(subNames[i]), b -> {
                        artifactSubTab = st;
                        listScroll = 0;
                        artifactGridPage = 0;
                        rebuildMenu();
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
                                btnLbl = slotShort(slot) + " +" + eqArt.level + " " + shortStat(eqArt.mainStat);
                            } else {
                                btnLbl = slotDisplay(slot) + ": Empty";
                            }
                            Button slotBtn = Button.builder(Component.literal(btnLbl), b -> {
                                selectedEnhanceSlot = slotIdx;
                                artifactGridPage = 0;
                                rebuildMenu();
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
                            rebuildMenu();
                        }).bounds(navRight - 84, subBodyY - 1, 34, 12).build());

                        Button prevBtn = Button.builder(Component.literal("<"), b -> {
                            artifactGridPage = (artifactGridPage - 1 + bagTotalPages) % bagTotalPages;
                            rebuildMenu();
                        }).bounds(navRight - 48, subBodyY - 1, 14, 12).build();
                        prevBtn.active = bagTotalPages > 1;
                        addRenderableWidget(prevBtn);

                        Button nextBtn = Button.builder(Component.literal(">"), b -> {
                            artifactGridPage = (artifactGridPage + 1) % bagTotalPages;
                            rebuildMenu();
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
                            ArtifactGridTile tile = new ArtifactGridTile(cx, cy, cellW, cellH, art, ownerId, wornHere,
                                    false, false,
                                    () -> sendAction("EQUIP_ARTIFACT", selectedCharId, art.uuid.toString(), 0),
                                    () -> sendAction("TOGGLE_ARTIFACT_LOCK", selectedCharId, art.uuid.toString(), 0)
                            );
                            addRenderableWidget(tile);
                            activeBagGridTiles.add(tile);
                        }

                        // Explicit Lock / Unlock toggle button for the currently selected Equipped Artifact Slot!
                        UUID selEqId = ci.equippedArtifactUuids[Math.max(0, Math.min(4, selectedEnhanceSlot))];
                        ArtifactInstance selEqArt = selEqId == null ? null : data.artifacts.get(selEqId);
                        if (selEqArt != null) {
                            String lockLbl = selEqArt.locked ? "Unlock" : "Lock";
                            addRenderableWidget(Button.builder(Component.literal(lockLbl), b ->
                                    sendAction("TOGGLE_ARTIFACT_LOCK", selectedCharId, selEqArt.uuid.toString(), 0)
                            ).bounds(contentX + leftColW - 40, subBodyY - 1, 40, 12).build());
                        }
                    }
                    case ENHANCE -> {
                        // Prev / Next equipped slot selector
                        addRenderableWidget(Button.builder(Component.literal("< Prev Slot"), b -> {
                            selectedEnhanceSlot = (selectedEnhanceSlot + 4) % 5;
                            listScroll = 0;
                            rebuildMenu();
                        }).bounds(contentX, subBodyY, 66, 15).build());
                        addRenderableWidget(Button.builder(Component.literal("Next Slot >"), b -> {
                            selectedEnhanceSlot = (selectedEnhanceSlot + 1) % 5;
                            listScroll = 0;
                            rebuildMenu();
                        }).bounds(contentX + contentW - 66, subBodyY, 66, 15).build());

                        UUID targetUuid = ci.equippedArtifactUuids[Math.max(0, Math.min(4, selectedEnhanceSlot))];
                        ArtifactInstance target = targetUuid == null ? null : data.artifacts.get(targetUuid);
                        if (target != null) {
                            // Direct Lock / Unlock button right on the artifact being leveled!
                            addRenderableWidget(Button.builder(Component.literal(target.locked ? "Locked" : "Lock"), b ->
                                    sendAction("TOGGLE_ARTIFACT_LOCK", selectedCharId, target.uuid.toString(), 0)
                            ).bounds(contentX + contentW - 48, subBodyY + 21, 44, 14).build());
                        }
                        if (target != null && target.level < target.maxLevel()) {
                            int actY = subBodyY + 66;
                            int gap = 4;
                            int bw = (contentW - gap * 3) / 4;
                            Identifier targetArtTex = CharacterSkinManager.getArtifactIcon(target.set, target.slot);
                            addRenderableWidget(new IconActionButton(contentX, actY, bw, 17,
                                    "1-3★", null, targetArtTex,
                                    () -> sendAction("AUTO_FEED_ARTIFACT", selectedCharId, target.uuid.toString(), 3)));
                            addRenderableWidget(new IconActionButton(contentX + (bw + gap), actY, bw, 17,
                                    "4★", null, targetArtTex,
                                    () -> sendAction("AUTO_FEED_ARTIFACT", selectedCharId, target.uuid.toString(), 4)));
                            addRenderableWidget(new IconActionButton(contentX + (bw + gap) * 2, actY, bw, 17,
                                    "+10k", Items.REDSTONE, null,
                                    () -> sendAction("FEED_REDSTONE_ARTIFACT", selectedCharId, target.uuid.toString(),
                                            MinecraftProgressionMaterials.REDSTONE_ARTIFACT_BATCH)));
                            addRenderableWidget(new IconActionButton(contentX + (bw + gap) * 3, actY, contentW - (bw + gap) * 3, 17,
                                    "+10k", Items.AMETHYST_SHARD, null,
                                    () -> sendAction("FEED_AMETHYST_ARTIFACT", selectedCharId, target.uuid.toString(),
                                            MinecraftProgressionMaterials.AMETHYST_ARTIFACT_BATCH)));

                            // Single-artifact fodder picker (unequipped only, lowest rarity first!)
                            List<ArtifactInstance> fodder = unequippedFodderArtifacts(data, target.uuid);
                            int fRowY = subBodyY + 111;
                            int maxF = Math.min(3, fodder.size());
                            boolean fScroll = fodder.size() > 3;
                            int fStart = Math.max(0, Math.min(listScroll, Math.max(0, fodder.size() - 3)));
                            int fBtnW = contentW - 20 - (fScroll ? 20 : 0);
                            for (int i = 0; i < maxF; i++) {
                                ArtifactInstance f = fodder.get(fStart + i);
                                String fLbl = "Feed -> " + f.rarity + "★ " + slotShort(f.slot) + " +" + f.level
                                        + " " + f.mainStat.label() + " (" + f.set.displayName() + ")";
                                addRenderableWidget(Button.builder(Component.literal(fLbl),
                                                b -> sendAction("FEED_ARTIFACT", target.uuid.toString(), f.uuid.toString(), 0))
                                        .bounds(contentX + 20, fRowY + i * 19, fBtnW, 17).build());
                            }
                            if (fScroll) {
                                int sx = contentX + contentW - 18;
                                addRenderableWidget(Button.builder(Component.literal("^"), b -> {
                                    listScroll = Math.max(0, listScroll - 3);
                                    rebuildMenu();
                                }).bounds(sx, fRowY, 18, 17).build());
                                addRenderableWidget(Button.builder(Component.literal("v"), b -> {
                                    listScroll = Math.min(fodder.size() - 1, listScroll + 3);
                                    rebuildMenu();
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
                            rebuildMenu();
                        }).bounds(contentX, navY, 72, 18).build());
                        addRenderableWidget(Button.builder(Component.literal("Next Set >"), b -> {
                            strongboxSetIdx = (strongboxSetIdx + 1) % sets.length;
                            rebuildMenu();
                        }).bounds(contentX + 76, navY, 72, 18).build());

                        int eligible = countStrongboxFodder(data);
                        Button forgeBtn = Button.builder(Component.literal("★ Forge 5★ (3 -> 1)"),
                                        b -> sendAction("STRONGBOX", selectedCharId, sbSet.id(), 0))
                                .bounds(contentX + 154, navY, contentW - 154, 18).build();
                        if (eligible < 3) forgeBtn.active = false;
                        addRenderableWidget(forgeBtn);
                    }
                    case SHAPER -> {
                        Button reshapeModeBtn = Button.builder(Component.literal("Reshape Substats"), b -> {
                            shaperTransmuteMode = false;
                            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
                            rebuildMenu();
                        }).bounds(contentX, subBodyY, 102, 14).build();
                        if (!shaperTransmuteMode) reshapeModeBtn.active = false;
                        addRenderableWidget(reshapeModeBtn);

                        Button transmuteModeBtn = Button.builder(Component.literal("Transmute 5★"), b -> {
                            shaperTransmuteMode = true;
                            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
                            rebuildMenu();
                        }).bounds(contentX + 104, subBodyY, 86, 14).build();
                        if (shaperTransmuteMode) transmuteModeBtn.active = false;
                        addRenderableWidget(transmuteModeBtn);

                        if (!shaperTransmuteMode) {
                            int leftW = 132;
                            int rx = contentX + leftW + 5;
                            int rw = contentW - leftW - 5;

                            List<ArtifactInstance> pool = shaperCandidateArtifacts(data, ci, shaperOnlyEquipped);
                            int shaperTotalPages = Math.max(1, (pool.size() + SHAPER_GRID_PER_PAGE - 1) / SHAPER_GRID_PER_PAGE);
                            shaperGridPage = Math.max(0, Math.min(shaperGridPage, shaperTotalPages - 1));

                            // Keep selected artifact valid
                            if (shaperSelectedArtifactUuid == null || !data.artifacts.containsKey(shaperSelectedArtifactUuid)) {
                                shaperSelectedArtifactUuid = pool.isEmpty() ? null : pool.get(0).uuid;
                            }

                            addRenderableWidget(Button.builder(Component.literal(shaperOnlyEquipped ? "Eq" : "All"), b -> {
                                shaperOnlyEquipped = !shaperOnlyEquipped;
                                shaperGridPage = 0;
                                rebuildMenu();
                            }).bounds(contentX + leftW - 56, subBodyY + 18, 24, 12).build());

                            Button pBtn = Button.builder(Component.literal("<"), b -> {
                                shaperGridPage = (shaperGridPage - 1 + shaperTotalPages) % shaperTotalPages;
                                rebuildMenu();
                            }).bounds(contentX + leftW - 30, subBodyY + 18, 14, 12).build();
                            pBtn.active = shaperTotalPages > 1;
                            addRenderableWidget(pBtn);

                            Button nBtn = Button.builder(Component.literal(">"), b -> {
                                shaperGridPage = (shaperGridPage + 1) % shaperTotalPages;
                                rebuildMenu();
                            }).bounds(contentX + leftW - 14, subBodyY + 18, 14, 12).build();
                            nBtn.active = shaperTotalPages > 1;
                            addRenderableWidget(nBtn);

                            int cellGap = 2;
                            int cellW = Math.max(24, (leftW - cellGap * (SHAPER_GRID_COLS - 1)) / SHAPER_GRID_COLS);
                            int cellH = 26;
                            int gridY = subBodyY + 33;
                            int startIdxSh = shaperGridPage * SHAPER_GRID_PER_PAGE;
                            int showCnt = Math.min(SHAPER_GRID_PER_PAGE, Math.max(0, pool.size() - startIdxSh));
                            for (int i = 0; i < showCnt; i++) {
                                ArtifactInstance art = pool.get(startIdxSh + i);
                                int col = i % SHAPER_GRID_COLS;
                                int row = i / SHAPER_GRID_COLS;
                                int cx = contentX + col * (cellW + cellGap);
                                int cy = gridY + row * (cellH + cellGap);
                                String ownerId = ownerIdOfArtifact(data, art.uuid);
                                boolean wornHere = ci.characterId.equals(ownerId);
                                boolean isSelected = art.uuid.equals(shaperSelectedArtifactUuid);
                                ArtifactGridTile tile = new ArtifactGridTile(cx, cy, cellW, cellH, art, ownerId, wornHere,
                                        true, isSelected,
                                        () -> {
                                            shaperSelectedArtifactUuid = art.uuid;
                                            shaperOldSubIdx = 0;
                                            shaperNewSubIdx = 0;
                                            shaperPriority2Idx = 1;
                                            GenshinClientSounds.playUi(GenshinSounds.UI_TAB);
                                            rebuildMenu();
                                        },
                                        () -> sendAction("TOGGLE_ARTIFACT_LOCK", selectedCharId, art.uuid.toString(), 0)
                                );
                                addRenderableWidget(tile);
                                activeBagGridTiles.add(tile);
                            }

                            ArtifactInstance selArt = shaperSelectedArtifactUuid == null ? null : data.artifacts.get(shaperSelectedArtifactUuid);
                            if (selArt != null && !selArt.substats.isEmpty()) {
                                List<StatType> curSubs = new ArrayList<>(selArt.substats.keySet());
                                shaperOldSubIdx = Math.floorMod(shaperOldSubIdx, curSubs.size());
                                StatType oldSub = curSubs.get(shaperOldSubIdx);

                                // 1. Choose WHICH substat on this artifact to change (2x2 clickable buttons)
                                int subBtnW = (rw - 3) / 2;
                                for (int s = 0; s < curSubs.size() && s < 4; s++) {
                                    int idx = s;
                                    StatType st = curSubs.get(s);
                                    double val = selArt.substats.getOrDefault(st, 0.0);
                                    int col = s % 2;
                                    int row = s / 2;
                                    String mark = (s == shaperOldSubIdx) ? "▶ " : "";
                                    String lbl = mark + shortStat(st) + " +" + st.formatValue(val);
                                    Button subBtn = Button.builder(Component.literal(lbl), b -> {
                                        shaperOldSubIdx = idx;
                                        shaperNewSubIdx = 0;
                                        GenshinClientSounds.playUi(GenshinSounds.UI_CLICK);
                                        rebuildMenu();
                                    }).bounds(rx + col * (subBtnW + 3), subBodyY + 63 + row * 18, subBtnW, 16).build();
                                    if (s == shaperOldSubIdx) subBtn.active = false;
                                    addRenderableWidget(subBtn);
                                }

                                // 2. Choose WHAT substat to change it into
                                List<StatType> repl = DustOfEnlightenmentItem.validReplacementSubstats(selArt, oldSub);
                                if (!repl.isEmpty()) {
                                    shaperNewSubIdx = Math.floorMod(shaperNewSubIdx, repl.size());
                                    StatType newSub = repl.get(shaperNewSubIdx);
                                    addRenderableWidget(Button.builder(Component.literal("<"), b -> {
                                        shaperNewSubIdx = (shaperNewSubIdx - 1 + repl.size()) % repl.size();
                                        rebuildMenu();
                                    }).bounds(rx, subBodyY + 111, 18, 16).build());
                                    addRenderableWidget(Button.builder(Component.literal(">"), b -> {
                                        shaperNewSubIdx = (shaperNewSubIdx + 1) % repl.size();
                                        rebuildMenu();
                                    }).bounds(rx + rw - 18, subBodyY + 111, 18, 16).build());

                                    String repLbl = "★ Change " + shortStat(oldSub) + " -> " + shortStat(newSub);
                                    addRenderableWidget(new IconActionButton(rx, subBodyY + 131, rw, 18, repLbl,
                                            ModItems.DUST_OF_ENLIGHTENMENT, null,
                                            () -> sendAction("SHAPER_REPLACE_SUBSTAT", selArt.uuid.toString(),
                                                    oldSub.name() + "|" + newSub.name(), 0)));
                                }

                                // 3. Optional Targeted Upgrade Roll Reroll (focuses rolls into oldSub + chosen 2nd substat)
                                int p2Idx = Math.floorMod(shaperPriority2Idx, curSubs.size());
                                if (curSubs.size() > 1 && p2Idx == shaperOldSubIdx) {
                                    p2Idx = (shaperOldSubIdx + 1) % curSubs.size();
                                    shaperPriority2Idx = p2Idx;
                                }
                                StatType pri2 = curSubs.get(p2Idx);
                                int p2BtnW = 72;
                                addRenderableWidget(Button.builder(Component.literal("2nd: " + shortStat(pri2)), b -> {
                                    shaperPriority2Idx = (shaperPriority2Idx + 1) % curSubs.size();
                                    if (curSubs.size() > 1 && shaperPriority2Idx == shaperOldSubIdx) {
                                        shaperPriority2Idx = (shaperPriority2Idx + 1) % curSubs.size();
                                    }
                                    rebuildMenu();
                                }).bounds(rx, subBodyY + 153, p2BtnW, 17).build());
                                addRenderableWidget(new IconActionButton(rx + p2BtnW + 3, subBodyY + 153, rw - p2BtnW - 3, 17,
                                        "✦ Reroll Rolls", ModItems.DUST_OF_ENLIGHTENMENT, null,
                                        () -> sendAction("SHAPER_REROLL_SUBSTATS", selArt.uuid.toString(),
                                                oldSub.name() + "|" + pri2.name(), 0)));
                            }
                        } else {
                            // TRANSMUTE NEW 5★ ARTIFACT (1× Sanctifying Elixir — choose Set, Slot, Main Stat & 2 Substats!)
                            ArtifactSet[] allSets = ArtifactSet.values();
                            shaperElixirSetIdx = Math.floorMod(shaperElixirSetIdx, allSets.length);
                            ArtifactSet chosenSet = allSets[shaperElixirSetIdx];
                            ArtifactSlot chosenSlot = ArtifactSlot.byIndex(Math.floorMod(shaperElixirSlotIdx, 5));
                            StatType[] validMains = ArtifactGenerator.validMainStatsFor(chosenSlot);
                            shaperElixirMainIdx = Math.floorMod(shaperElixirMainIdx, validMains.length);
                            StatType chosenMain = validMains[shaperElixirMainIdx];

                            List<StatType> validSubs = new ArrayList<>();
                            for (StatType st : DustOfEnlightenmentItem.VALID_SUBSTATS) {
                                if (st != chosenMain) validSubs.add(st);
                            }
                            shaperElixirSub1Idx = Math.floorMod(shaperElixirSub1Idx, validSubs.size());
                            StatType sub1 = validSubs.get(shaperElixirSub1Idx);
                            shaperElixirSub2Idx = Math.floorMod(shaperElixirSub2Idx, validSubs.size());
                            if (shaperElixirSub2Idx == shaperElixirSub1Idx && validSubs.size() > 1) {
                                shaperElixirSub2Idx = (shaperElixirSub1Idx + 1) % validSubs.size();
                            }
                            StatType sub2 = validSubs.get(shaperElixirSub2Idx);

                            int row1Y = subBodyY + 80;
                            addRenderableWidget(Button.builder(Component.literal("< Prev Set"), b -> {
                                shaperElixirSetIdx = (shaperElixirSetIdx - 1 + allSets.length) % allSets.length;
                                rebuildMenu();
                            }).bounds(contentX, row1Y, 72, 17).build());
                            addRenderableWidget(Button.builder(Component.literal("Next Set >"), b -> {
                                shaperElixirSetIdx = (shaperElixirSetIdx + 1) % allSets.length;
                                rebuildMenu();
                            }).bounds(contentX + 75, row1Y, 72, 17).build());
                            addRenderableWidget(Button.builder(Component.literal("Slot: " + slotDisplay(chosenSlot)), b -> {
                                shaperElixirSlotIdx = (shaperElixirSlotIdx + 1) % 5;
                                shaperElixirMainIdx = 0;
                                rebuildMenu();
                            }).bounds(contentX + 150, row1Y, contentW - 150, 17).build());

                            int row2Y = subBodyY + 101;
                            addRenderableWidget(Button.builder(Component.literal("Main Stat: " + chosenMain.label() + " (Click to cycle)"), b -> {
                                shaperElixirMainIdx = (shaperElixirMainIdx + 1) % validMains.length;
                                rebuildMenu();
                            }).bounds(contentX, row2Y, contentW, 17).build());

                            int row3Y = subBodyY + 122;
                            int halfW = (contentW - 4) / 2;
                            addRenderableWidget(Button.builder(Component.literal("Substat #1: " + sub1.label()), b -> {
                                shaperElixirSub1Idx = (shaperElixirSub1Idx + 1) % validSubs.size();
                                if (shaperElixirSub1Idx == shaperElixirSub2Idx && validSubs.size() > 1) {
                                    shaperElixirSub1Idx = (shaperElixirSub1Idx + 1) % validSubs.size();
                                }
                                rebuildMenu();
                            }).bounds(contentX, row3Y, halfW, 17).build());
                            addRenderableWidget(Button.builder(Component.literal("Substat #2: " + sub2.label()), b -> {
                                shaperElixirSub2Idx = (shaperElixirSub2Idx + 1) % validSubs.size();
                                if (shaperElixirSub2Idx == shaperElixirSub1Idx && validSubs.size() > 1) {
                                    shaperElixirSub2Idx = (shaperElixirSub2Idx + 1) % validSubs.size();
                                }
                                rebuildMenu();
                            }).bounds(contentX + halfW + 4, row3Y, contentW - halfW - 4, 17).build());

                            String spec = chosenSet.id() + "|" + chosenSlot.index() + "|" + chosenMain.name()
                                    + "|" + sub1.name() + "|" + sub2.name();
                            String forgeLbl = "★ Forge 5★ " + slotDisplay(chosenSlot) + " (" + shortStat(sub1) + " + " + shortStat(sub2) + ") [1× Elixir]";
                            addRenderableWidget(new IconActionButton(contentX, subBodyY + 145, contentW, 20, forgeLbl,
                                    ModItems.SANCTIFYING_ELIXIR, null,
                                    () -> sendAction("SHAPER_TRANSMUTE_ELIXIR", selectedCharId, spec, 0)));
                        }
                    }
                    case CREATIVE -> {
                        ArtifactSet[] allSets = ArtifactSet.values();
                        int totalSetPages = Math.max(1, (allSets.length + CREATIVE_GRID_PER_PAGE - 1) / CREATIVE_GRID_PER_PAGE);
                        creativeSetPage = Math.max(0, Math.min(creativeSetPage, totalSetPages - 1));
                        creativeSetIdx = Math.max(0, Math.min(creativeSetIdx, allSets.length - 1));

                        int navRight = contentX + contentW;
                        addRenderableWidget(Button.builder(Component.literal("<"), b -> {
                            creativeSetPage = (creativeSetPage - 1 + totalSetPages) % totalSetPages;
                            rebuildMenu();
                        }).bounds(navRight - 50, subBodyY - 1, 15, 13).build());
                        addRenderableWidget(Button.builder(Component.literal(">"), b -> {
                            creativeSetPage = (creativeSetPage + 1) % totalSetPages;
                            rebuildMenu();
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
                                rebuildMenu();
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
                        addRenderableWidget(Button.builder(Component.literal("Slot: " + slotDisplay(chosenSlot)), b -> {
                            creativeSlotIdx = (creativeSlotIdx + 1) % 5;
                            creativeMainStatIdx = 0;
                            rebuildMenu();
                        }).bounds(contentX, ctrlY, wSlot, 17).build());
                        addRenderableWidget(Button.builder(Component.literal("Main: " + chosenMain.label()), b -> {
                            creativeMainStatIdx = (creativeMainStatIdx + 1) % validMains.length;
                            rebuildMenu();
                        }).bounds(contentX + wSlot + 3, ctrlY, wMain, 17).build());
                        addRenderableWidget(Button.builder(Component.literal(creativeMaxLevel ? ("Lv.+" + maxLvForRar) : "Lv.+0"), b -> {
                            creativeMaxLevel = !creativeMaxLevel;
                            rebuildMenu();
                        }).bounds(contentX + wSlot + 3 + wMain + 3, ctrlY, wLv, 17).build());
                        addRenderableWidget(Button.builder(Component.literal(creativeRarity + "★"), b -> {
                            creativeRarity = (creativeRarity == 5) ? 4 : 5;
                            rebuildMenu();
                        }).bounds(contentX + contentW - wRar, ctrlY, wRar, 17).build());

                        // Row 2: Spawn & Equip | + Add to Bag | ★ Full 5pc Set
                        int actY = subBodyY + 156;
                        int aw1 = contentW * 48 / 100;
                        int aw2 = contentW * 24 / 100;
                        int aw3 = contentW - aw1 - aw2 - 6;
                        String equipSpec = chosenSet.id() + "|" + chosenSlot.index() + "|" + chosenMain.name() + "|" + creativeRarity + "|1";
                        String bagSpec = chosenSet.id() + "|" + chosenSlot.index() + "|" + chosenMain.name() + "|" + creativeRarity + "|0";
                        addRenderableWidget(Button.builder(Component.literal("★ Spawn & Equip on " + shortCharName(def.displayName())),
                                        b -> sendAction("CREATIVE_SPAWN_ARTIFACT", selectedCharId, equipSpec, targetLv))
                                .bounds(contentX, actY, aw1, 18).build());
                        addRenderableWidget(Button.builder(Component.literal("+ Add to Bag"),
                                        b -> sendAction("CREATIVE_SPAWN_ARTIFACT", selectedCharId, bagSpec, targetLv))
                                .bounds(contentX + aw1 + 3, actY, aw2, 18).build());
                        addRenderableWidget(Button.builder(Component.literal("★ Full 5pc"),
                                        b -> sendAction("CREATIVE_SPAWN_FULL_SET", selectedCharId, chosenSet.id(), targetLv))
                                .bounds(contentX + aw1 + 3 + aw2 + 3, actY, aw3, 18).build());
                    }
                }
            }
            case TALENTS -> {
                // Crisp docked Upgrade Action Strip at the top + compact Up/Down scroll controls on the right
                // so the scrollable Talent Card viewport below uses 100% full content width with ZERO overlap!
                int scrollCtrlW = 30; // 14px ▲ + 2px gap + 14px ▼
                int stripW = Math.max(120, contentW - scrollCtrlW - 4);
                int gap = 2;
                int bW = (stripW - gap * 2) / 3;
                int bW3 = stripW - bW * 2 - gap * 2;

                IconActionButton upNa = new IconActionButton(contentX, bodyY, bW, 18,
                        ci.normalTalent >= 10 ? "NA Lv.10" : "NA Lv." + ci.normalTalent + " +",
                        ci.normalTalent == 9 ? Items.DRAGON_HEAD : (ci.normalTalent >= 6 ? ModItems.ABYSS_CORE : null),
                        ci.normalTalent >= 6 ? null : CharacterSkinManager.TALENT_BOOK_ICON,
                        () -> sendAction("TALENT_NA", selectedCharId, "", 1));
                upNa.active = ci.normalTalent < 10;
                addRenderableWidget(upNa);

                IconActionButton upSk = new IconActionButton(contentX + bW + gap, bodyY, bW, 18,
                        ci.skillTalent >= 10 ? "E Lv.10" : "E Lv." + ci.skillTalent + " +",
                        ci.skillTalent == 9 ? Items.DRAGON_HEAD : (ci.skillTalent >= 6 ? ModItems.ABYSS_CORE : null),
                        ci.skillTalent >= 6 ? null : CharacterSkinManager.TALENT_BOOK_ICON,
                        () -> sendAction("TALENT_SKILL", selectedCharId, "", 1));
                upSk.active = ci.skillTalent < 10;
                addRenderableWidget(upSk);

                IconActionButton upBu = new IconActionButton(contentX + (bW + gap) * 2, bodyY, bW3, 18,
                        ci.burstTalent >= 10 ? "Q Lv.10" : "Q Lv." + ci.burstTalent + " +",
                        ci.burstTalent == 9 ? Items.DRAGON_HEAD : (ci.burstTalent >= 6 ? ModItems.ABYSS_CORE : null),
                        ci.burstTalent >= 6 ? null : CharacterSkinManager.TALENT_BOOK_ICON,
                        () -> sendAction("TALENT_BURST", selectedCharId, "", 1));
                upBu.active = ci.burstTalent < 10;
                addRenderableWidget(upBu);

                int scX = contentX + contentW - scrollCtrlW;
                addRenderableWidget(Button.builder(Component.literal("▲"), b -> {
                    talentScrollPx = Math.max(0, talentScrollPx - 44);
                }).bounds(scX, bodyY, 14, 18).build());
                addRenderableWidget(Button.builder(Component.literal("▼"), b -> {
                    talentScrollPx = Math.min(Math.max(0, talentMaxScrollPx), talentScrollPx + 44);
                }).bounds(scX + 16, bodyY, 14, 18).build());
            }
            case CONSTELLATIONS -> {
                presetNameBox = null;
            }
            case TEAMS -> {
                // Optional custom name input for saving Team Presets
                presetNameBox = new EditBox(this.font, contentX + 115, bodyY + 26, contentW - 117, 14, Component.literal("Preset Name"));
                presetNameBox.setMaxLength(16);
                presetNameBox.setHint(Component.literal("Optional preset name"));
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
        // Only play instant local click sounds for non-material actions; ALL progression/upgrade sounds
        // (level-up, ascension, talents, weapons, artifacts, gems) are sent strictly by the server AFTER
        // verifying materials & caps succeed, and play exclusively one at a time!
        net.minecraft.sounds.SoundEvent localSound = switch (action) {
            case "EQUIP_WEAPON" -> GenshinSounds.UI_WEAPON_EQUIP;
            case "EQUIP_ARTIFACT", "UNEQUIP_ARTIFACT" -> GenshinSounds.UI_ARTIFACT_EQUIP;
            case "ASSIGN_PARTY", "SAVE_PRESET", "LOAD_PRESET" -> GenshinSounds.UI_TEAM_ASSIGN;
            default -> null;
        };
        if (localSound != null) {
            GenshinClientSounds.playUi(localSound);
        }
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

        int wlVal = data.getWorldLevel();
        String rosterHdr = "Roster (" + data.roster.size() + "/" + CharacterRegistry.count() + ") · WL " + wlVal;
        MenuTextRenderer.drawFit(g, font, rosterHdr,
                left + 7, top + 7, SIDEBAR_CONTENT_W, 0xFFFFD966, true);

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
        MenuTextRenderer.drawFit(g, font, def.displayName() + " (" + def.rarity() + "★)",
                x + 38, y + 2, headerMaxW, def.element().argbColor(), true);
        g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getElementIcon(def.element()),
                x + 38, y + 12, 0f, 0f, 10, 10, 10, 10);
        MenuTextRenderer.drawFit(g, font, def.region() + " · " + def.element().displayName() + " · C" + ci.constellation,
                x + 51, y + 13, headerMaxW - 13, 0xFFCCCCCC, false);
        MenuTextRenderer.drawFit(g, font, "Lv." + ci.level + "/" + ci.maxLevelForAscension() + " (Asc " + ci.ascension + ") · " + def.weaponType().displayName(),
                x + 38, y + 24, headerMaxW, 0xFFFFE088, false);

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

        MenuTextRenderer.drawFit(g, font, String.format("Max HP: %.1f (%.1f hrt)", stats.maxHp(), stats.maxHp() / 2.0),
                x, sy, col1W, 0xFF99FF99, false);
        MenuTextRenderer.drawFit(g, font, "Scales: " + def.scalingStat().name(),
                col2X, sy, col2W, 0xFFD0D8EE, false);

        MenuTextRenderer.drawFit(g, font, String.format("ATK: %.1f", stats.totalAtk()),
                x, sy + 11, col1W, 0xFFFFCC88, false);
        MenuTextRenderer.drawFit(g, font, String.format("DEF: %.1f", stats.totalDef()),
                col2X, sy + 11, col2W, 0xFFFFCC88, false);

        MenuTextRenderer.drawFit(g, font, String.format("CRIT Rate: %.1f%%", stats.critRate() * 100),
                x, sy + 22, col1W, 0xFFFF9999, false);
        MenuTextRenderer.drawFit(g, font, String.format("CRIT DMG: %.1f%%", stats.critDmg() * 100),
                col2X, sy + 22, col2W, 0xFFFF9999, false);

        MenuTextRenderer.drawFit(g, font, String.format("Elemental Mastery: %.0f", stats.em()),
                x, sy + 33, col1W, 0xFF88DDFF, false);
        MenuTextRenderer.drawFit(g, font, String.format("Energy Recharge: %.1f%%", stats.er() * 100),
                col2X, sy + 33, col2W, 0xFF88DDFF, false);

        double elDmg = stats.elementDmgBonus().getOrDefault(def.element(), 0.0);
        MenuTextRenderer.drawFit(g, font, String.format("%s DMG: %.1f%%", def.element().displayName(), elDmg * 100),
                x, sy + 44, col1W, def.element().argbColor(), false);
        MenuTextRenderer.drawFit(g, font, String.format("Heal Bonus: %.1f%%", stats.healingBonus() * 100),
                col2X, sy + 44, col2W, 0xFF88FFAA, false);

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
        MenuTextRenderer.drawFit(g, font, resLine, x, my + 40, w, 0xFFFFD966, false);
    }

    private List<com.genshincraft.enchantment.GenshinWeaponEnchantment> filteredWeaponEnchantments() {
        if (weaponEnchantCatIdx <= 0) {
            return com.genshincraft.enchantment.GenshinWeaponEnchantment.byCategory(null);
        }
        var cats = com.genshincraft.enchantment.GenshinWeaponEnchantment.Category.values();
        int idx = Math.max(0, Math.min(cats.length - 1, weaponEnchantCatIdx - 1));
        return com.genshincraft.enchantment.GenshinWeaponEnchantment.byCategory(cats[idx]);
    }

    private com.genshincraft.enchantment.GenshinWeaponEnchantment findActiveEnchantInCategory(
            WeaponInstance eq, com.genshincraft.enchantment.GenshinWeaponEnchantment.Category cat) {
        if (eq == null || cat == null) return null;
        for (var e : eq.enchantments.entrySet()) {
            if (e.getValue() == null || e.getValue() <= 0) continue;
            var ge = com.genshincraft.enchantment.GenshinWeaponEnchantment.fromId(e.getKey());
            if (ge != null && ge.category == cat) return ge;
        }
        return null;
    }

    private void renderWeapons(GuiGraphicsExtractor g, int x, int y, int w, int assignY,
                               PlayerGenshinData data, CharacterInstance ci, CharacterDef def) {
        // Sub-tab active indicator underline
        int subGap = 4;
        int subW = (w - subGap) / 2;
        int activeSubX = (weaponSubTab == WeaponSubTab.EQUIP_UPGRADE) ? x : (x + subW + subGap);
        int activeSubW = (weaponSubTab == WeaponSubTab.EQUIP_UPGRADE) ? subW : (w - subW - subGap);
        g.fill(activeSubX, y + 16, activeSubX + activeSubW, y + 18, 0xFFFFD740);

        int sy = y + 20;
        WeaponInstance eq = ci.equippedWeaponUuid == null ? null : data.weapons.get(ci.equippedWeaponUuid);
        int wl = data.getWorldLevel();

        if (weaponSubTab == WeaponSubTab.ENCHANT) {
            renderWeaponEnchantSubTab(g, x, sy, w, assignY, data, eq, wl);
            return;
        }

        int cardH = 62;
        int rarCol = eq == null ? 0xFF666677
                : (eq.def().rarity() == 5 ? 0xFFFFD740 : (eq.def().rarity() == 4 ? 0xFFC074FF : 0xFF55BBFF));
        g.fill(x, sy, x + w, sy + cardH, 0xCC1A2134);
        g.outline(x, sy, w, cardH, rarCol);

        if (eq != null) {
            WeaponDef wDef = eq.def();
            drawRarityIconFrame(g, x + 3, sy + 2, 36, wDef.rarity(), CharacterSkinManager.getWeaponIcon(wDef.id()), rarCol);

            int textW = w - 46;
            MenuTextRenderer.drawFit(g, font, wDef.displayName() + " (" + wDef.rarity() + "★ " + wDef.weaponType().displayName() + ") · On " + shortCharName(def.displayName()),
                    x + 43, sy + 3, textW, rarCol, true);
            MenuTextRenderer.drawFit(g, font, String.format("Lv.%d/%d (Asc %d/6) · R%d · ATK +%.1f · %s %s",
                    eq.level, eq.maxLevelForAscension(), eq.ascension, eq.refinement,
                    wDef.baseAtkAt(eq.level, eq.ascension),
                    wDef.secondaryStat().label(), wDef.secondaryStat().formatValue(wDef.secondaryAt(eq.level))),
                    x + 43, sy + 14, textW, 0xFFCCEEFF, false);
            if (eq.canAscend()) {
                String ascReq = "★ Ascend: " + MinecraftProgressionMaterials.weaponAscensionMetalCost(eq.ascension) + " "
                        + MinecraftProgressionMaterials.weaponAscensionMetalName(eq.ascension) + " + "
                        + MinecraftProgressionMaterials.weaponAscensionEmeraldCost(eq.ascension) + " Emeralds + "
                        + MinecraftProgressionMaterials.weaponAscensionDropCost(eq.ascension) + " "
                        + MinecraftProgressionMaterials.weaponAscensionDropName(wDef.weaponType()) + " + "
                        + GoldMoraEconomy.formatMora(MinecraftProgressionMaterials.weaponAscensionMoraCost(eq.ascension)) + " Mora";
                InlineIconTextRenderer.draw(g, font, ascReq, x + 43, sy + 25, textW, 0xFFFFE066, true, 10);
            } else if (!eq.enchantments.isEmpty()) {
                MenuTextRenderer.drawFit(g, font, "✦ Enchants: " + eq.enchantmentsSummary(), x + 43, sy + 24, textW, 0xFFD9B8FF, false);
                MenuTextRenderer.drawFit(g, font, "Passive: " + wDef.passiveDesc(), x + 43, sy + 33, textW, 0xFFB8C4D8, false);
            } else {
                MenuTextRenderer.drawWrappedNoEllipsis(g, font, "Passive: " + wDef.passiveDesc(), x + 43, sy + 24, textW, 2, 7, 0xFFB8C4D8, false);
            }
        } else {
            g.text(font, "No weapon equipped — click one below to equip!", x + 6, sy + 14, 0xFFFF8888, true);
        }

        int glowCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.GLOWSTONE_DUST) : 0;
        int amCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.AMETHYST_SHARD) : 0;
        int emCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.EMERALD) : 0;
        List<WeaponInstance> compatible = sortedCompatibleWeapons(data, ci);
        String wepHdr = "Your " + def.weaponType().displayName() + "s (" + compatible.size() + ") · 5★ Fodder Protected:";
        int wepHdrMaxW = Math.max(85, w - 135);
        MenuTextRenderer.drawFit(g, font, wepHdr, x, sy + 66, wepHdrMaxW, 0xFFFFD966, true);
        int matX = x + Math.min(wepHdrMaxW, font.width(wepHdr)) + 6;
        matX = drawItemMatChip(g, matX, sy + 64, Items.GLOWSTONE_DUST, String.valueOf(glowCount), 0xFFFFE077, x + w);
        matX = drawItemMatChip(g, matX, sy + 64, Items.AMETHYST_SHARD, String.valueOf(amCount), 0xFFD499FF, x + w);
        drawItemMatChip(g, matX, sy + 64, Items.EMERALD, String.valueOf(emCount), 0xFF55FF88, x + w);

        int rowY = sy + 77;
        int rowStep = 19;
        int visibleSlots = Math.max(2, Math.min(5, (assignY - 4 - rowY) / rowStep));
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
            drawEquipOwnerBadge(g, x + 21, iconY, ownerId, eqHere);
        }
    }

    private void renderWeaponEnchantSubTab(GuiGraphicsExtractor g, int x, int sy, int w, int assignY,
                                           PlayerGenshinData data, WeaponInstance eq, int wl) {
        int topH = 36;
        int rarCol = eq == null ? 0xFF666677 : rarityBorderColor(eq.def().rarity());
        g.fill(x, sy, x + w, sy + topH, 0xCC181B30);
        g.outline(x, sy, w, topH, rarCol);

        int playerXp = (this.minecraft != null && this.minecraft.player != null)
                ? com.genshincraft.enchantment.AnvilAndXpRules.getPlayerCurrentXp(this.minecraft.player) : 0;
        int lapisCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.LAPIS_LAZULI) : 0;
        int maxCap = com.genshincraft.progression.WorldLevelProgression.effectiveGenshinWeaponEnchantMaxLevel(5, wl);

        String topHdr = eq == null
                ? "Equip a weapon first to enchant it!"
                : ("✦ " + eq.def().displayName() + " · WL " + wl + " (Cap Lv." + maxCap + ") · XP: " + playerXp + " · Lapis: " + lapisCount);
        MenuTextRenderer.drawFit(g, font, topHdr, x + 5, sy + 4, w - 10, eq == null ? 0xFFFF8888 : 0xFFFFE47A, true);

        // 4 Category Active Slot Chips (Core / Flow / Elem / Tact)
        var cats = com.genshincraft.enchantment.GenshinWeaponEnchantment.Category.values();
        int slotGap = 3;
        int slotW = (w - 6 - slotGap * 3) / 4;
        for (int cIdx = 0; cIdx < cats.length; cIdx++) {
            var cat = cats[cIdx];
            int sx = x + 3 + cIdx * (slotW + slotGap);
            var active = findActiveEnchantInCategory(eq, cat);
            g.fill(sx, sy + 19, sx + slotW, sy + 34, active != null ? 0xCC241C3C : 0x99121622);
            g.outline(sx, sy + 19, slotW, 15, active != null ? cat.argbColor : 0x55505A72);
            String label = active != null
                    ? (cat.shortLabel + ": " + active.formatNameWithLevel(eq.getEnchantmentLevel(active)))
                    : (cat.shortLabel + ": Empty");
            int textMaxW = active != null ? (slotW - 18) : (slotW - 6);
            MenuTextRenderer.drawFit(g, font, label, sx + 3, sy + 23, textMaxW,
                    active != null ? cat.argbColor : 0xFF8892AA, false);
        }

        // Render Scrollable List of 40 Genshin Weapon Enchantments
        List<com.genshincraft.enchantment.GenshinWeaponEnchantment> filtered = filteredWeaponEnchantments();
        int listY = sy + 57;
        int rowH = 26;
        int visibleRows = Math.max(2, Math.min(5, (assignY - 4 - listY) / rowH));
        int maxScroll = Math.max(0, filtered.size() - visibleRows);
        weaponEnchantScroll = Math.max(0, Math.min(weaponEnchantScroll, maxScroll));
        boolean needsScroll = filtered.size() > visibleRows;
        int rowW = w - (needsScroll ? 22 : 0);

        for (int i = 0; i < Math.min(visibleRows, filtered.size()); i++) {
            var ench = filtered.get(weaponEnchantScroll + i);
            int ry = listY + i * rowH;
            int curLv = eq != null ? eq.getEnchantmentLevel(ench) : 0;
            int cap = ench.maxLevelForWorldLevel(wl);
            boolean activeOnWep = curLv > 0;
            g.fill(x, ry, x + rowW, ry + rowH - 2, activeOnWep ? 0xCC241C3A : 0xBB151A2B);
            g.outline(x, ry, rowW, rowH - 2, activeOnWep ? ench.argbColor : 0x55445068);

            // Category tag pill
            g.fill(x + 2, ry + 3, x + 28, ry + 13, 0xCC101420);
            g.outline(x + 2, ry + 3, 26, 10, ench.category.argbColor);
            MenuTextRenderer.drawFit(g, font, ench.category.shortLabel, x + 4, ry + 5, 22, ench.category.argbColor, false);

            int textX = x + 31;
            int textW = rowW - 94;
            int nextLv = Math.min(cap, curLv + 1);
            String titleLine = ench.displayName + " [Lv." + curLv + "/" + cap + "]"
                    + (curLv < cap
                    ? (" · " + com.genshincraft.enchantment.GenshinWeaponEnchantment.xpPointCostForNextLevel(nextLv) + "XP "
                    + com.genshincraft.enchantment.GenshinWeaponEnchantment.lapisCostForNextLevel(nextLv) + "L "
                    + GoldMoraEconomy.formatMora(com.genshincraft.enchantment.GenshinWeaponEnchantment.moraCostForNextLevel(nextLv)) + "M")
                    : " · MAXED");
            MenuTextRenderer.drawFit(g, font, titleLine, textX, ry + 3, textW,
                    activeOnWep ? ench.argbColor : 0xFFF0F4FF, true);
            MenuTextRenderer.drawFit(g, font, ench.description, textX, ry + 14, textW, 0xFFB8C8DF, false);
        }
    }

    private void renderArtifacts(GuiGraphicsExtractor g, int x, int y, int w, int assignY,
                                 PlayerGenshinData data, CharacterInstance ci, ComputedStats stats) {
        boolean creative = isCreativePlayer();
        int subCount = creative ? 5 : 4;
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

                MenuTextRenderer.drawFit(g, font, "Equipped:", x, sy + 1, leftColW - 44, 0xFFFFD966, true);
                List<ArtifactInstance> bagArts = filteredBagArtifacts(data, ci, selSlot, filterBagBySlot);
                int totalPages = Math.max(1, (bagArts.size() + BAG_GRID_PER_PAGE - 1) / BAG_GRID_PER_PAGE);
                int curPage = Math.max(0, Math.min(artifactGridPage, totalPages - 1));
                String bagTitle = filterBagBySlot
                        ? (slotDisplay(selSlot) + "s (" + bagArts.size() + "):")
                        : ("All Bag (" + bagArts.size() + "):");
                MenuTextRenderer.drawFit(g, font, bagTitle, rightColX, sy + 1, Math.max(40, rightColW - 88), 0xFF99EEFF, true);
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
                        if (art.locked) {
                            drawLockBadge(g, x + 1, ry + 1);
                        }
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
                int infoH = Math.max(42, assignY - infoY - 2);
                g.fill(x, infoY, x + w, infoY + infoH, 0xCC161D2E);
                g.outline(x, infoY, w, infoH, hoveredArt != null ? rarityBorderColor(hoveredArt.rarity) : 0x666878AA);

                if (hoveredArt != null) {
                    String ownerStr = hoveredOwner.isEmpty() ? "Bag"
                            : (ci.characterId.equals(hoveredOwner) ? "Equipped"
                            : ("On " + shortCharName(CharacterRegistry.get(hoveredOwner).displayName())));
                    String lockTag = hoveredArt.locked ? " [LOCKED]" : "";
                    String hdr = "[" + ownerStr + "]" + lockTag + " " + hoveredArt.set.displayName() + " " + slotShort(hoveredArt.slot)
                            + " (" + hoveredArt.rarity + "★ +" + hoveredArt.level + ") · "
                            + hoveredArt.mainStat.label() + " +" + hoveredArt.mainStat.formatValue(hoveredArt.mainStatValue());
                    String setDesc = hoveredArt.set.twoPieceDesc() + " · " + hoveredArt.set.fourPieceDesc();
                    MenuTextRenderer.drawFit(g, font, hdr, x + 4, infoY + 2, w - 8,
                            hoveredArt.locked ? 0xFFFF9977 : rarityBorderColor(hoveredArt.rarity), true);
                    MenuTextRenderer.drawFit(g, font, "Substats: " + formatSubstatsLine(hoveredArt), x + 4, infoY + 11, w - 8, 0xFFD0DEEE, false);
                    if (infoH >= 56) {
                        MenuTextRenderer.drawWrappedNoEllipsis(g, font, setDesc, x + 4, infoY + 20, w - 8, 2, 9, 0xFFAAD8FF, false);
                        MenuTextRenderer.drawFit(g, font, "Active Sets: " + formatActiveSetNames(stats), x + 4, infoY + infoH - 18, w - 8, 0xFFFFE066, false);
                        MenuTextRenderer.drawFit(g, font, "Left-Click: Equip · Right-Click or [L]: Lock/Unlock", x + 4, infoY + infoH - 9, w - 8, 0xFF8899B4, false);
                    } else if (infoH >= 48) {
                        MenuTextRenderer.drawWrappedNoEllipsis(g, font, setDesc, x + 4, infoY + 20, w - 8, 2, 8, 0xFFAAD8FF, false);
                        MenuTextRenderer.drawFit(g, font, "LMB: Equip · RMB/[L]: Lock · Active: " + formatActiveSetNames(stats),
                                x + 4, infoY + infoH - 10, w - 8, 0xFFFFE066, false);
                    } else {
                        MenuTextRenderer.drawFit(g, font, setDesc, x + 4, infoY + 20, w - 8, 0xFFAAD8FF, false);
                        MenuTextRenderer.drawFit(g, font, "LMB: Equip · RMB/[L]: Lock · Active: " + formatActiveSetNames(stats),
                                x + 4, infoY + infoH - 10, w - 8, 0xFFFFE066, false);
                    }
                } else {
                    UUID selId = ci.equippedArtifactUuids[selSlot.index()];
                    ArtifactInstance selArt = selId == null ? null : data.artifacts.get(selId);
                    if (selArt != null) {
                        String lockTag = selArt.locked ? " [LOCKED]" : "";
                        String hdr = selSlot.name() + lockTag + ": " + selArt.set.displayName() + " (" + selArt.rarity + "★ +" + selArt.level + ") · "
                                + selArt.mainStat.label() + " +" + selArt.mainStat.formatValue(selArt.mainStatValue());
                        MenuTextRenderer.drawFit(g, font, hdr, x + 4, infoY + 2, w - 8,
                                selArt.locked ? 0xFFFF9977 : rarityBorderColor(selArt.rarity), true);
                        MenuTextRenderer.drawFit(g, font, "Substats: " + formatSubstatsLine(selArt), x + 4, infoY + 11, w - 8, 0xFFD0DEEE, false);
                        if (infoH >= 56) {
                            String setDesc = selArt.set.twoPieceDesc() + " · " + selArt.set.fourPieceDesc();
                            MenuTextRenderer.drawWrappedNoEllipsis(g, font, setDesc, x + 4, infoY + 20, w - 8, 2, 9, 0xFFAAD8FF, false);
                            MenuTextRenderer.drawFit(g, font, "Active Sets: " + formatActiveSetNames(stats), x + 4, infoY + infoH - 18, w - 8, 0xFFFFE066, false);
                            MenuTextRenderer.drawFit(g, font, "Tip: Left-Click Equip · Right-Click or [L]: Lock/Unlock · Wheel flips pages",
                                    x + 4, infoY + infoH - 9, w - 8, 0xFF8899B4, false);
                        } else {
                            MenuTextRenderer.drawFit(g, font, "Active Sets: " + formatActiveSetNames(stats), x + 4, infoY + 22, w - 8, 0xFFFFE066, false);
                            MenuTextRenderer.drawFit(g, font, "Tip: Left-Click Equip · Right-Click or [L]: Lock/Unlock · Wheel flips pages",
                                    x + 4, infoY + infoH - 10, w - 8, 0xFF8899B4, false);
                        }
                    } else {
                        MenuTextRenderer.drawFit(g, font, "Selected " + slotDisplay(selSlot) + ": Empty — hover & click any grid tile to equip!",
                                x + 4, infoY + 6, w - 8, 0xFFAAAAAA, false);
                        MenuTextRenderer.drawFit(g, font, "Active Sets: " + formatActiveSetNames(stats), x + 4, infoY + 20, w - 8, 0xFFFFE066, false);
                        MenuTextRenderer.drawFit(g, font, "Tip: Left-Click Equip · Right-Click or [L]: Lock/Unlock · Wheel flips pages",
                                x + 4, infoY + infoH - 10, w - 8, 0xFF8899B4, false);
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
                    int tw = w - 95;
                    String title = (target.locked ? "[LOCKED] " : "") + target.set.displayName() + " · " + target.rarity + "★ Lv.+" + target.level + "/" + target.maxLevel()
                            + (target.level >= target.maxLevel() ? " [MAX]" : "");
                    MenuTextRenderer.drawFit(g, font, title, tx, cardY + 4, tw, target.locked ? 0xFFFF9977 : rCol, true);
                    if (target.locked) {
                        drawLockBadge(g, x + 5, cardY + 7);
                    }
                    String mainTxt = "Main Stat: " + target.mainStat.label() + " +" + target.mainStat.formatValue(target.mainStatValue());
                    MenuTextRenderer.drawFit(g, font, mainTxt, tx, cardY + 15, tw, 0xFF99FFCC, false);
                    drawWrapped(g, "Substats: " + formatSubstatsLine(target), tx, cardY + 25, w - 45, 2, 0xFFD0DEEE);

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
                    MenuTextRenderer.drawFit(g, font, "Unlocked Fodder: " + fodder.size(), mx, matY + 2, Math.max(40, x + w - mx), 0xFFCCCCCC, false);

                    MenuTextRenderer.drawFit(g, font, "Or click a single unequipped, unlocked fodder artifact to feed:", x, sy + 100, w, 0xFFFFAA66, true);
                    int fRowY = sy + 111;
                    int fStart = Math.max(0, Math.min(listScroll, Math.max(0, fodder.size() - 3)));
                    int maxF = Math.min(3, fodder.size());
                    if (target.level >= target.maxLevel()) {
                        g.text(font, "★ This artifact is already at MAX level!", x + 4, fRowY + 8, 0xFF88FF99, true);
                    } else if (maxF == 0) {
                        g.text(font, "No unequipped, unlocked fodder artifacts in bag.", x + 4, fRowY + 8, 0xFF8899AA, false);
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

                MenuTextRenderer.drawFit(g, font, "Artifact Strongbox — Recycle 3 Unequipped, Unlocked +0 5★ -> 1 Chosen 5★", x, sy + 2, w, 0xFFFFD966, true);
                g.text(font, "Eligible Unlocked +0 5★ Fodder in Bag: " + eligible + " / 3",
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
                MenuTextRenderer.drawFit(g, font, setIdxLbl, tx, cardY + 7, tw, setCol, true);
                drawWrapped(g, sbSet.twoPieceDesc(), tx, cardY + 19, tw, 2, 0xFFCCEEFF);
                drawWrapped(g, sbSet.fourPieceDesc(), tx, cardY + 37, tw, 2, 0xFFFFE088);
            }
            case SHAPER -> {
                int feathers = (this.minecraft != null && this.minecraft.player != null)
                        ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), ModItems.DUST_OF_ENLIGHTENMENT) : 0;
                int elixirs = (this.minecraft != null && this.minecraft.player != null)
                        ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), ModItems.SANCTIFYING_ELIXIR) : 0;
                int chipX = x + 196;
                chipX = drawItemMatChip(g, chipX, sy + 1, ModItems.DUST_OF_ENLIGHTENMENT, String.valueOf(feathers), 0xFF88EEFF, x + w);
                drawItemMatChip(g, chipX, sy + 1, ModItems.SANCTIFYING_ELIXIR, String.valueOf(elixirs), 0xFFD499FF, x + w);

                if (!shaperTransmuteMode) {
                    int leftW = 132;
                    int rx = x + leftW + 5;
                    int rw = w - leftW - 5;

                    List<ArtifactInstance> pool = shaperCandidateArtifacts(data, ci, shaperOnlyEquipped);
                    int totalPages = Math.max(1, (pool.size() + SHAPER_GRID_PER_PAGE - 1) / SHAPER_GRID_PER_PAGE);
                    int curPage = Math.max(0, Math.min(shaperGridPage, totalPages - 1));
                    MenuTextRenderer.drawFit(g, font, "Pick (" + pool.size() + ") " + (curPage + 1) + "/" + totalPages,
                            x, sy + 20, leftW - 58, 0xFF99EEFF, true);

                    int gridY = sy + 33;
                    int gridH = SHAPER_GRID_ROWS * 26 + (SHAPER_GRID_ROWS - 1) * 2;
                    g.fill(x - 1, gridY - 1, x + leftW + 1, gridY + gridH + 1, 0x66101522);
                    g.outline(x - 1, gridY - 1, leftW + 2, gridH + 2, 0x5556688A);
                    if (pool.isEmpty()) {
                        drawWrapped(g, "No artifacts found! Farm mobs, Artifact Trees, or transmute a 5★ piece.",
                                x + 4, gridY + 12, leftW - 8, 5, 0xFF99AABB);
                    }

                    ArtifactInstance selArt = shaperSelectedArtifactUuid == null ? null : data.artifacts.get(shaperSelectedArtifactUuid);
                    int cardY = sy + 18;
                    int cardH = 32;
                    g.fill(rx, cardY, rx + rw, cardY + cardH, 0xCC182032);
                    if (selArt != null) {
                        int rCol = rarityBorderColor(selArt.rarity);
                        g.outline(rx, cardY, rw, cardH, rCol);
                        drawRarityIconFrame(g, rx + 3, cardY + 3, 26, selArt.rarity,
                                CharacterSkinManager.getArtifactIcon(selArt.set, selArt.slot), rCol);
                        int tx = rx + 33;
                        int tw = rw - 36;
                        MenuTextRenderer.drawFit(g, font, selArt.set.displayName() + " " + slotShort(selArt.slot) + " +" + selArt.level,
                                tx, cardY + 4, tw, rCol, true);
                        MenuTextRenderer.drawFit(g, font, "Main: " + selArt.mainStat.label() + " +" + selArt.mainStat.formatValue(selArt.mainStatValue()),
                                tx, cardY + 15, tw, 0xFF99FFCC, false);
                        String ownerId = ownerIdOfArtifact(data, selArt.uuid);
                        String ownerLabel = ownerId.isEmpty() ? "In Bag" : ("Equipped: " + shortCharName(CharacterRegistry.get(ownerId).displayName()));
                        MenuTextRenderer.drawFit(g, font, ownerLabel + " · " + selArt.rarity + "★", tx, cardY + 23, tw, 0xFFBBBBCC, false);

                        if (!selArt.substats.isEmpty()) {
                            MenuTextRenderer.drawFit(g, font, "1. Select Substat to Change:", rx, sy + 53, rw, 0xFFFFD966, true);
                            List<StatType> curSubs = new ArrayList<>(selArt.substats.keySet());
                            StatType oldSub = curSubs.get(Math.floorMod(shaperOldSubIdx, curSubs.size()));
                            List<StatType> repl = DustOfEnlightenmentItem.validReplacementSubstats(selArt, oldSub);

                            MenuTextRenderer.drawFit(g, font, "2. Choose Replacement Substat:", rx, sy + 101, rw, 0xFF88EEFF, true);
                            int boxX = rx + 20;
                            int boxW = rw - 40;
                            g.fill(boxX, sy + 111, boxX + boxW, sy + 127, 0xCC141C2E);
                            g.outline(boxX, sy + 111, boxW, 16, 0xFF66CCFF);
                            String newLabel = repl.isEmpty() ? "None" : repl.get(Math.floorMod(shaperNewSubIdx, repl.size())).label();
                            MenuTextRenderer.drawCenteredFit(g, font, "-> " + newLabel, boxX + 3, sy + 115, boxW - 6, 0xFFFFFFFF, true);
                        } else {
                            drawWrapped(g, "This artifact has no substats yet — level it up first!", rx + 4, sy + 64, rw - 8, 3, 0xFFAAAAAA);
                        }
                    } else {
                        g.outline(rx, cardY, rw, cardH, 0x66667788);
                        drawWrapped(g, "Click any Artifact on the left to choose which substat to change!",
                                rx + 6, cardY + 8, rw - 12, 2, 0xFFAAAAAA);
                    }
                } else {
                    // Transmute 5★ Artifact Preview Card
                    ArtifactSet[] allSets = ArtifactSet.values();
                    ArtifactSet chosenSet = allSets[Math.floorMod(shaperElixirSetIdx, allSets.length)];
                    ArtifactSlot chosenSlot = ArtifactSlot.byIndex(Math.floorMod(shaperElixirSlotIdx, 5));
                    int cardY = sy + 19;
                    int cardH = 57;
                    int setCol = chosenSet.color() | 0xFF000000;
                    g.fill(x, cardY, x + w, cardY + cardH, 0xCC1A2134);
                    g.outline(x, cardY, w, cardH, 0xFFD488FF);

                    drawRarityIconFrame(g, x + 6, cardY + 6, 32, 5,
                            CharacterSkinManager.getArtifactIcon(chosenSet, chosenSlot), 0xFFFFD740);
                    ArtifactSlot[] allSlots = ArtifactSlot.values();
                    for (int s = 0; s < 5; s++) {
                        int bCol = (s == chosenSlot.index()) ? 0xFFFFFFFF : 0xFFFFD740;
                        drawRarityIconFrame(g, x + 6 + s * 17, cardY + 40, 14, 5,
                                CharacterSkinManager.getArtifactIcon(chosenSet, allSlots[s]), bCol);
                    }
                    int tx = x + 44;
                    int tw = w - 50;
                    String hdr = "Elixir Transmuter (" + (Math.floorMod(shaperElixirSetIdx, allSets.length) + 1) + "/" + allSets.length + "): " + chosenSet.displayName();
                    MenuTextRenderer.drawFit(g, font, hdr, tx, cardY + 5, tw, setCol, true);
                    MenuTextRenderer.drawFit(g, font, chosenSet.twoPieceDesc(), tx, cardY + 17, tw, 0xFFCCEEFF, false);
                    drawWrapped(g, chosenSet.fourPieceDesc(), tx, cardY + 28, tw, 2, 0xFFFFE088);
                }
            }
            case CREATIVE -> {
                ArtifactSet[] allSets = ArtifactSet.values();
                int totalSetPages = Math.max(1, (allSets.length + CREATIVE_GRID_PER_PAGE - 1) / CREATIVE_GRID_PER_PAGE);
                int curPage = Math.max(0, Math.min(creativeSetPage, totalSetPages - 1));
                MenuTextRenderer.drawFit(g, font, "Creative Artifact Catalog (" + allSets.length + " Sets) — Click Any Set:",
                        x, sy + 1, w - 58, 0xFFFFD966, true);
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
                MenuTextRenderer.drawFit(g, font, tag + previewSet.displayName(), tx, cardY + 3, tw, setCol, true);
                MenuTextRenderer.drawFit(g, font, previewSet.twoPieceDesc(), tx, cardY + 13, tw, 0xFFCCEEFF, false);
                MenuTextRenderer.drawFit(g, font, previewSet.fourPieceDesc(), tx, cardY + 23, tw, 0xFFFFE088, false);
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
            int lCmp = Integer.compare(b.level, a.level);
            if (lCmp != 0) return lCmp;
            return a.uuid.compareTo(b.uuid);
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
            int lCmp = Integer.compare(b.level, a.level);
            if (lCmp != 0) return lCmp;
            int sCmp = Integer.compare(a.set.ordinal(), b.set.ordinal());
            if (sCmp != 0) return sCmp;
            int slCmp = Integer.compare(a.slot.index(), b.slot.index());
            if (slCmp != 0) return slCmp;
            return a.uuid.compareTo(b.uuid);
        });
        return list;
    }

    private List<ArtifactInstance> shaperCandidateArtifacts(PlayerGenshinData data, CharacterInstance ci, boolean onlyEquipped) {
        var allEquipped = data.getAllEquippedArtifactUuids();
        List<ArtifactInstance> list = new ArrayList<>();
        for (ArtifactInstance a : data.artifacts.values()) {
            if (onlyEquipped && !allEquipped.contains(a.uuid)) continue;
            list.add(a);
        }
        list.sort((a, b) -> {
            boolean aHere = a.uuid.equals(ci.equippedArtifactUuids[a.slot.index()]);
            boolean bHere = b.uuid.equals(ci.equippedArtifactUuids[b.slot.index()]);
            if (aHere != bHere) return aHere ? -1 : 1;
            boolean aEq = allEquipped.contains(a.uuid);
            boolean bEq = allEquipped.contains(b.uuid);
            if (aEq != bEq) return aEq ? -1 : 1;
            int rCmp = Integer.compare(b.rarity, a.rarity);
            if (rCmp != 0) return rCmp;
            int lCmp = Integer.compare(b.level, a.level);
            if (lCmp != 0) return lCmp;
            int sCmp = Integer.compare(a.set.ordinal(), b.set.ordinal());
            if (sCmp != 0) return sCmp;
            int slCmp = Integer.compare(a.slot.index(), b.slot.index());
            if (slCmp != 0) return slCmp;
            return a.uuid.compareTo(b.uuid);
        });
        return list;
    }

    private List<ArtifactInstance> unequippedFodderArtifacts(PlayerGenshinData data, UUID excludeUuid) {
        var equipped = data.getAllEquippedArtifactUuids();
        List<ArtifactInstance> list = new ArrayList<>();
        for (ArtifactInstance a : data.artifacts.values()) {
            if (PlayerGenshinData.isConsumableFodder(a, equipped, excludeUuid)) {
                list.add(a);
            }
        }
        list.sort((a, b) -> {
            int rCmp = Integer.compare(a.rarity, b.rarity);
            if (rCmp != 0) return rCmp;
            int lCmp = Integer.compare(a.level, b.level);
            if (lCmp != 0) return lCmp;
            return a.uuid.compareTo(b.uuid);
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
            if (PlayerGenshinData.isStrongboxEligible(a, equipped)) count++;
        }
        return count;
    }

    /** Crisp 7×8 pixel padlock badge rendered onto locked Artifact tiles & slot icons (zero missing-glyph boxes!). */
    private static void drawLockBadge(GuiGraphicsExtractor g, int x, int y) {
        // Dark backing pill for crisp readability over any rarity background
        g.fill(x - 1, y - 1, x + 8, y + 9, 0xCC121622);
        // Shackle arch (gold-silver)
        g.fill(x + 2, y, x + 5, y + 1, 0xFFE8E4D8);
        g.fill(x + 1, y + 1, x + 2, y + 3, 0xFFE8E4D8);
        g.fill(x + 5, y + 1, x + 6, y + 3, 0xFFE8E4D8);
        // Lock body (Genshin warm coral-red + keyhole highlight)
        g.fill(x, y + 3, x + 7, y + 8, 0xFFFF6655);
        g.fill(x + 3, y + 5, x + 4, y + 7, 0xFF2A1418);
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

    private record TalentCard(
            String iconKind,
            String title,
            String badge,
            int accentColor,
            int bgColor,
            List<String> statLines,
            int statColor,
            List<String> bodyLines,
            int bodyColor
    ) {
        TalentCard(String iconKind, String title, String badge, int accentColor, int bgColor,
                   List<String> bodyLines, int bodyColor) {
            this(iconKind, title, badge, accentColor, bgColor, List.of(), 0xFFFFE688, bodyLines, bodyColor);
        }
    }

    private List<String> wrapLines(String text, int maxPx) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty() || maxPx <= 8) return lines;
        for (String paragraph : text.split("\\R")) {
            String trimmed = paragraph.trim();
            if (trimmed.isEmpty()) continue;
            String[] words = trimmed.split("\\s+");
            StringBuilder current = new StringBuilder();
            for (String word : words) {
                String candidate = current.isEmpty() ? word : current + " " + word;
                if (font.width(candidate) <= maxPx) {
                    current.setLength(0);
                    current.append(candidate);
                } else {
                    if (!current.isEmpty()) {
                        lines.add(current.toString());
                        current.setLength(0);
                        current.append(word);
                    } else {
                        lines.add(word);
                    }
                }
            }
            if (!current.isEmpty()) {
                lines.add(current.toString());
            }
        }
        return lines;
    }

    private void renderTalents(GuiGraphicsExtractor g, int x, int y, int w, int assignY,
                               PlayerGenshinData data, CharacterInstance ci, CharacterDef def) {
        String skillKey = GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_SKILL, "R");
        String burstKey = GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_BURST, "G");
        int naBonus = CharacterSpecialPassives.bonusPartyNormalTalent(data);
        int skillBonus = CharacterSpecialPassives.bonusPartySkillTalent(data);
        ComputedStats stats = data.computeStats(ci);
        String scaleStatName = def.scalingStat().name();
        double scaleVal = def.extractScalingValue(stats, ci.level);
        double conFactor = def.constellationPowerFactor(ci.constellation);
        double naDmgMult = 1.0 + stats.dmgBonusFor(
                def.weaponType() == com.genshincraft.character.WeaponType.CATALYST ? def.element() : Element.PHYSICAL, true, false);
        double skDmgMult = 1.0 + stats.dmgBonusFor(def.element(), false, false);
        double buDmgMult = 1.0 + stats.dmgBonusFor(def.element(), false, true);
        String scaleValStr = switch (def.scalingStat()) {
            case HP -> String.format("HP %.1f", stats.maxHp());
            case DEF -> String.format("DEF %.1f", stats.totalDef());
            case EM -> String.format("EM %.0f / ATK %.1f", stats.em(), stats.totalAtk());
            case ATK -> String.format("ATK %.1f", stats.totalAtk());
        };

        int viewTop = y + 21;
        int matStripH = 14;
        int viewBottom = Math.max(viewTop + 40, assignY - matStripH - 3);
        int viewH = viewBottom - viewTop;
        int barW = 4;
        int cardW = Math.max(120, w - barW - 3);
        int textWithIconW = Math.max(80, cardW - 28);
        int textFullW = Math.max(80, cardW - 10);

        List<TalentCard> cards = new ArrayList<>();

        // 1. Normal Attack (with live Attribute & Level DMG% Scaling!)
        int naEffLv = ci.normalTalent + naBonus;
        double naFac = CharacterDef.talentLevelFactor(naEffLv);
        double naNextFac = CharacterDef.talentLevelFactor(Math.min(15, naEffLv + 1));
        double plungeMv = Math.max(1.35, def.chargedMultiplier() * 1.15);
        double naPct = def.normalMultiplier() * naFac * 100.0;
        double naNextPct = def.normalMultiplier() * naNextFac * 100.0;
        double caPct = def.chargedMultiplier() * naFac * 100.0;
        double caNextPct = def.chargedMultiplier() * naNextFac * 100.0;
        double plPct = plungeMv * naFac * 100.0;
        double plNextPct = plungeMv * naNextFac * 100.0;
        double estNa = scaleVal * def.normalMultiplier() * naFac * conFactor * naDmgMult;
        double estCa = scaleVal * def.chargedMultiplier() * naFac * conFactor * naDmgMult;
        double estPl = scaleVal * plungeMv * naFac * conFactor * naDmgMult;

        List<String> naStats = new ArrayList<>();
        naStats.addAll(wrapLines("Attribute: " + scaleStatName + " (" + scaleValStr + ") · Lv Scale: ×"
                + String.format("%.2f", naFac) + " (+8%/Lv)", textWithIconW - 4));
        if (ci.normalTalent < 10) {
            naStats.addAll(wrapLines(String.format("NA: %.0f%% -> %.0f%% | CA: %.0f%% -> %.0f%% | Plunge: %.0f%% -> %.0f%%",
                    naPct, naNextPct, caPct, caNextPct, plPct, plNextPct), textWithIconW - 4));
        } else {
            naStats.addAll(wrapLines(String.format("NA: %.0f%% (MAX) | CA: %.0f%% | Plunge: %.0f%%",
                    naPct, caPct, plPct), textWithIconW - 4));
        }
        naStats.addAll(wrapLines(String.format("Est. Base Hit: NA %.1f | CA %.1f | Plunge %.1f", estNa, estCa, estPl), textWithIconW - 4));

        String naBadge = "Lv." + naEffLv + (naBonus > 0 ? " (+" + naBonus + ")" : "");
        String naText = HoldAttackAndSprintRules.holdAttackLabel(ci.characterId);
        if (naText == null || naText.isEmpty()) {
            naText = def.weaponType().displayName() + " Normal, Charged, and Plunging Attacks.";
        }
        cards.add(new TalentCard("na", "Normal Attack", naBadge, def.element().argbColor(),
                0xCC161E2E, naStats, 0xFFFFE890, wrapLines(naText, textWithIconW), 0xFFD2EAF8));

        // 2. Elemental Skill (with live Attribute, CD, Particles, Gauge & Level DMG% Scaling!)
        int skEffLv = ci.effectiveSkillTalent() + skillBonus;
        double skFac = CharacterDef.talentLevelFactor(skEffLv);
        double skNextFac = CharacterDef.talentLevelFactor(Math.min(15, skEffLv + 1));
        double skPct = def.skillMultiplier() * skFac * 100.0;
        double skNextPct = def.skillMultiplier() * skNextFac * 100.0;
        double estSk = scaleVal * def.skillMultiplier() * skFac * conFactor * skDmgMult;
        int maxCharges = com.genshincraft.character.SkillKitRules.maxSkillCharges(ci.characterId, ci.constellation);
        String chgStr = maxCharges > 1 ? (" · Charges: " + maxCharges) : "";

        List<String> skStats = new ArrayList<>();
        skStats.addAll(wrapLines(String.format("Attribute: %s (%s) · CD: %.1fs%s · Gauge: %.1fU · Particles: %d",
                scaleStatName, scaleValStr, def.skillCooldownTicks() / 20.0, chgStr, def.skillGaugeUnits(), def.skillParticles()), textWithIconW - 4));
        if (ci.skillTalent < 10) {
            skStats.addAll(wrapLines(String.format("Skill DMG: %.0f%% -> Next Lv: %.0f%% (+8%%/Lv) · Est. Hit: %.1f",
                    skPct, skNextPct, estSk), textWithIconW - 4));
        } else {
            skStats.addAll(wrapLines(String.format("Skill DMG: %.0f%% (MAX) · Est. Hit: %.1f", skPct, estSk), textWithIconW - 4));
        }

        String skBadge = "Lv." + skEffLv + (skillBonus > 0 ? " (+" + skillBonus + ")" : "");
        cards.add(new TalentCard("skill", "[" + skillKey + "] " + def.skillName(), skBadge, def.element().argbColor(),
                0xCC162030, skStats, 0xFF9AF0FF, wrapLines(def.skillDesc(), textWithIconW), 0xFFDDE4EE));

        // 3. Elemental Burst (with live Attribute, Energy Cost, Short Q Cost, CD & Level DMG% Scaling!)
        int buEffLv = ci.effectiveBurstTalent();
        double buFac = CharacterDef.talentLevelFactor(buEffLv);
        double buNextFac = CharacterDef.talentLevelFactor(Math.min(15, buEffLv + 1));
        double buPct = def.burstMultiplier() * buFac * 100.0;
        double buNextPct = def.burstMultiplier() * buNextFac * 100.0;
        double estBu = scaleVal * def.burstMultiplier() * buFac * conFactor * buDmgMult;
        String energyStr = ("varesa".equals(ci.characterId) || "flins".equals(ci.characterId))
                ? (def.burstEnergyCost() + " (Short Q: 30)")
                : String.valueOf(def.burstEnergyCost());

        List<String> buStats = new ArrayList<>();
        buStats.addAll(wrapLines(String.format("Attribute: %s (%s) · Energy: %s · CD: %.1fs · Gauge: %.1fU",
                scaleStatName, scaleValStr, energyStr, def.burstCooldownTicks() / 20.0, def.burstGaugeUnits()), textWithIconW - 4));
        if (ci.burstTalent < 10) {
            buStats.addAll(wrapLines(String.format("Burst DMG: %.0f%% -> Next Lv: %.0f%% (+8%%/Lv) · Est. Hit: %.1f",
                    buPct, buNextPct, estBu), textWithIconW - 4));
        } else {
            buStats.addAll(wrapLines(String.format("Burst DMG: %.0f%% (MAX) · Est. Hit: %.1f", buPct, estBu), textWithIconW - 4));
        }

        String buBadge = "Lv." + buEffLv;
        cards.add(new TalentCard("burst", "[" + burstKey + "] " + def.burstName(), buBadge, 0xFFFFD740,
                0xCC221E18, buStats, 0xFFFFE47A, wrapLines(def.burstDesc(), textWithIconW), 0xFFF2E8CC));

        // 4. Ascension 1 Passive
        int a1Col = ci.hasA1Passive() ? 0xFF7BFF9A : 0xFF8C94A4;
        cards.add(new TalentCard("a1", "A1: " + def.a1Name(), ci.hasA1Passive() ? "ACTIVE" : "Asc 1", a1Col,
                0xCC142222, wrapLines(def.a1Desc(), textWithIconW), ci.hasA1Passive() ? 0xFFD8F0DF : 0xFF9EA6B2));

        // 5. Ascension 4 Passive
        int a4Col = ci.hasA4Passive() ? 0xFF7BFF9A : 0xFF8C94A4;
        cards.add(new TalentCard("a4", "A4: " + def.a4Name(), ci.hasA4Passive() ? "ACTIVE" : "Asc 4", a4Col,
                0xCC142222, wrapLines(def.a4Desc(), textWithIconW), ci.hasA4Passive() ? 0xFFD8F0DF : 0xFF9EA6B2));

        // 6. Special Utility / Exploration / Ore X-Ray / Specialty Radar / Alternate Sprint Card
        String spDesc = CharacterSpecialPassives.specialPassiveDescription(ci.characterId);
        String sprintDesc = HoldAttackAndSprintRules.sprintLabel(ci.characterId);
        String radarRegion = WorldSenseRules.localSpecialtyRadarRegion(ci.characterId);
        List<String> utilLines = new ArrayList<>();
        if (!spDesc.isEmpty()) utilLines.addAll(wrapLines(spDesc, textFullW));
        if ("ningguang".equals(ci.characterId)) {
            utilLines.addAll(wrapLines("Current X-Ray: " + WorldSenseRules.ningguangOreTierLabel(ci.ascension), textFullW));
            if (ci.ascension < 6) {
                utilLines.addAll(wrapLines("Next Asc: " + WorldSenseRules.ningguangOreTierLabel(ci.ascension + 1), textFullW));
            }
        }
        if (!radarRegion.isEmpty()) {
            utilLines.addAll(wrapLines("Specialty Radar (" + WorldSenseRules.SPECIALTY_RADAR_RADIUS
                    + "m): Highlights " + radarRegion + " Local Specialties far away through terrain!", textFullW));
        }
        if (!sprintDesc.isEmpty()) {
            utilLines.addAll(wrapLines("Sprint: " + sprintDesc, textFullW));
        }
        if (!utilLines.isEmpty()) {
            cards.add(new TalentCard(null, "★ Utility & Exploration Passive", "PASSIVE", 0xFF66EEBB,
                    0xCC122628, utilLines, 0xFFCCF5E6));
        }

        // 7. Hexerei: Secret Rite ("Witch's Homework") Card
        String hexDesc = SpecialQuestBuffs.hexereiDescription(ci.characterId);
        if (!hexDesc.isEmpty()) {
            int hexCnt = SpecialQuestBuffs.countHexereiInParty(data);
            boolean active = hexCnt >= 2;
            String badge = active ? ("ACTIVE " + hexCnt + "/2") : ("Party " + hexCnt + "/2");
            cards.add(new TalentCard(null, "✦ Hexerei: Secret Rite (Witch's Homework)", badge,
                    active ? 0xFFD888FF : 0xFFA282BA,
                    active ? 0xCC241634 : 0xCC1B1626,
                    wrapLines(hexDesc, textFullW), active ? 0xFFF0DFFF : 0xFFBEB0CC));
        }

        // 8. Witch's Revelation / Superconduct ("Stellar-Conduct") Card
        String revDesc = SpecialQuestBuffs.witchRevelationDescription(ci.characterId);
        if (!revDesc.isEmpty()) {
            boolean active = SpecialQuestBuffs.hasStellarConductEnabler(data)
                    || SpecialQuestBuffs.isSuperconductSynergyChar(ci.characterId);
            String badge = SpecialQuestBuffs.hasStellarConductEnabler(data) ? "STELLAR ACTIVE" : "SUPERCONDUCT";
            cards.add(new TalentCard(null, "★ Witch's Revelation: Stellar-Conduct", badge,
                    active ? 0xFF72E6FF : 0xFF8AA8C0,
                    0xCC122234,
                    wrapLines(revDesc, textFullW), 0xFFD8F4FF));
        }

        // 9. All 7 Travelers' Nod-Krai ("True Moon") & Snezhnaya Granted Passives Card
        if (SpecialQuestBuffs.isTraveler(ci.characterId)) {
            SpecialQuestBuffs.TravelerResonanceBonuses b = SpecialQuestBuffs.computeTravelerResonance(data);
            List<String> tLines = new ArrayList<>();
            for (String raw : SpecialQuestBuffs.travelerPassiveLines(data)) {
                tLines.addAll(wrapLines(raw, textFullW));
            }
            cards.add(new TalentCard(null, "✦ Nod-Krai True Moon & Snezhnaya Passives",
                    b.unlockedCount() + "/7 ELEMENTS", 0xFFFFE066,
                    0xCC262214, tLines, 0xFFFFF2C2));
        }

        // Compute total scrollable height (accounting for Attribute Scaling boxes!)
        int cardGap = 4;
        int totalH = 0;
        int[] cardHeights = new int[cards.size()];
        for (int i = 0; i < cards.size(); i++) {
            TalentCard c = cards.get(i);
            int statH = c.statLines().isEmpty() ? 0 : (c.statLines().size() * 9 + 5);
            int bodyH = Math.max(1, c.bodyLines().size()) * 9;
            int minIconH = c.iconKind() != null ? 24 : 18;
            int hCard = Math.max(minIconH, 14 + statH + bodyH + 4);
            cardHeights[i] = hCard;
            totalH += hCard + (i < cards.size() - 1 ? cardGap : 0);
        }

        talentMaxScrollPx = Math.max(0, totalH - viewH);
        talentScrollPx = Math.max(0, Math.min(talentScrollPx, talentMaxScrollPx));

        // Scissored full-width scrollable card viewport
        g.enableScissor(x, viewTop, x + w, viewBottom);
        int drawY = viewTop - talentScrollPx;
        for (int i = 0; i < cards.size(); i++) {
            TalentCard c = cards.get(i);
            int hCard = cardHeights[i];
            if (drawY + hCard >= viewTop && drawY <= viewBottom) {
                g.fill(x, drawY, x + cardW, drawY + hCard, c.bgColor());
                g.outline(x, drawY, cardW, hCard, (c.accentColor() & 0x00FFFFFF) | 0x99000000);
                // Left accent stripe
                g.fill(x, drawY, x + 2, drawY + hCard, c.accentColor());

                int textX = x + 5;
                if (c.iconKind() != null) {
                    drawTalentBadge(g, x + 4, drawY + 3, ci.characterId, c.iconKind(), c.accentColor());
                    textX = x + 25;
                }

                // Header row: Title (left) + crisp Badge pill (right)
                int badgeW = (c.badge() != null && !c.badge().isEmpty()) ? font.width(c.badge()) + 6 : 0;
                int titleMaxW = Math.max(40, (x + cardW - 4) - textX - badgeW - 3);
                MenuTextRenderer.drawFit(g, font, c.title(), textX, drawY + 3, titleMaxW, c.accentColor(), true);
                if (badgeW > 0) {
                    int bx = x + cardW - badgeW - 3;
                    g.fill(bx, drawY + 2, bx + badgeW, drawY + 12, 0xCC0D1320);
                    g.outline(bx, drawY + 2, badgeW, 10, (c.accentColor() & 0x00FFFFFF) | 0xAA000000);
                    g.text(font, c.badge(), bx + 3, drawY + 3, 0xFFFFFFFF, false);
                }

                // Structured Attribute & Level Scaling box (when present on NA / Skill / Burst!)
                int ly = drawY + 14;
                int lineMaxW = Math.max(40, (x + cardW - 5) - textX);
                if (!c.statLines().isEmpty()) {
                    int boxH = c.statLines().size() * 9 + 3;
                    g.fill(textX - 1, ly - 1, x + cardW - 3, ly + boxH - 1, 0x880A101C);
                    g.outline(textX - 1, ly - 1, (x + cardW - 3) - (textX - 1), boxH, (c.accentColor() & 0x00FFFFFF) | 0x55000000);
                    int sy = ly + 1;
                    for (String sLine : c.statLines()) {
                        MenuTextRenderer.drawFit(g, font, sLine, textX + 2, sy, Math.max(40, lineMaxW - 3), c.statColor(), false);
                        sy += 9;
                    }
                    ly += boxH + 2;
                }

                // Wrapped multi-line body text (zero truncation!)
                for (String line : c.bodyLines()) {
                    MenuTextRenderer.drawFit(g, font, line, textX, ly, lineMaxW, c.bodyColor(), false);
                    ly += 9;
                }
            }
            drawY += hCard + cardGap;
        }
        g.disableScissor();

        // Sleek scrollbar track & thumb on right edge
        int sbX = x + w - barW;
        g.fill(sbX, viewTop, sbX + barW, viewBottom, 0x55101824);
        if (talentMaxScrollPx > 0) {
            int thumbH = Math.max(16, (int) ((double) viewH * viewH / Math.max(viewH, totalH)));
            int thumbY = viewTop + (int) ((double) talentScrollPx / talentMaxScrollPx * (viewH - thumbH));
            g.fill(sbX, thumbY, sbX + barW, thumbY + thumbH, 0xDD88CCFF);
        } else {
            g.fill(sbX, viewTop, sbX + barW, viewBottom, 0x55556880);
        }

        // Bottom Docked Talent Materials Strip (always visible!)
        int matY = assignY - matStripH;
        g.fill(x, matY - 2, x + w, matY - 1, 0x44FFFFFF);
        Item tDrop = MinecraftProgressionMaterials.monsterDropFor(def.element());
        String tDropName = MinecraftProgressionMaterials.monsterDropNameFor(def.element());
        int tDropCnt = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), tDrop) : 0;
        int dragonHeads = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.DRAGON_HEAD) : 0;
        int abyssCores = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), ModItems.ABYSS_CORE) : 0;
        int tMatX = x;
        tMatX = drawTexMatChip(g, tMatX, matY, CharacterSkinManager.TALENT_BOOK_ICON, "Books " + data.talentBooks, 0xFFFFD966, x + w);
        tMatX = drawItemMatChip(g, tMatX, matY, ModItems.ABYSS_CORE, "Core " + abyssCores, 0xFFD488FF, x + w);
        tMatX = drawItemMatChip(g, tMatX, matY, Items.DRAGON_HEAD, "Crown " + dragonHeads, 0xFFFFE066, x + w);
        drawItemMatChip(g, tMatX, matY, tDrop, tDropName + " " + tDropCnt, 0xFF99FFCC, x + w);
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
        MenuTextRenderer.drawFit(g, font, def.displayName() + " Constellations (C" + ci.constellation + "/6)",
                x, y, w, 0xFFFFD740, true);
        int availH = Math.max(120, assignY - (y + 13) - 3);
        int rowStep = Math.max(22, Math.min(30, availH / 6));
        int maxDescLines = rowStep >= 28 ? 2 : 1;

        for (int i = 0; i < 6; i++) {
            boolean unlocked = ci.constellation > i;
            int ry = y + 13 + i * rowStep;
            int col = unlocked ? 0xFFFFE066 : 0xFF888899;
            String title = "C" + (i + 1) + " [" + (unlocked ? "★" : "Locked") + "] " + def.constellationNames()[i];
            MenuTextRenderer.drawFit(g, font, title, x, ry, w, col, true);
            int descCol = unlocked ? 0xFFDDEEFF : 0xFF777788;
            MenuTextRenderer.drawWrappedNoEllipsis(g, font, def.constellationDescs()[i], x + 8, ry + 10, w - 8, maxDescLines, 9, descCol, false);
        }
    }

    private void drawWrapped(GuiGraphicsExtractor g, String text, int x, int y, int maxPx, int maxLines, int color) {
        MenuTextRenderer.drawWrappedNoEllipsis(g, font, text, x, y, maxPx, maxLines, 9, color, false);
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
        int availW = Math.max(0, maxRightX - (x + iconSize + 2));
        MenuTextRenderer.drawFit(g, font, label, x + iconSize + 2, y + 2, availW, color, false);
        int usedW = Math.min(availW, font.width(label));
        return x + iconSize + 2 + usedW + 8;
    }

    private int drawTexMatChip(GuiGraphicsExtractor g, int x, int y, Identifier tex, String label, int color, int maxRightX) {
        if (x + 16 >= maxRightX) return x;
        int iconSize = 12;
        g.blit(GuiPipeline.TEXTURED, tex, x, y, 0f, 0f, iconSize, iconSize, iconSize, iconSize);
        int availW = Math.max(0, maxRightX - (x + iconSize + 2));
        MenuTextRenderer.drawFit(g, font, label, x + iconSize + 2, y + 2, availW, color, false);
        int usedW = Math.min(availW, font.width(label));
        return x + iconSize + 2 + usedW + 8;
    }

    private int findPartyIndex(PlayerGenshinData data, String charId) {
        for (int i = 0; i < 4; i++) {
            if (charId.equals(data.party[i])) return i;
        }
        return -1;
    }

    private void renderTeamPresets(GuiGraphicsExtractor g, int x, int y, int w, PlayerGenshinData data) {
        MenuTextRenderer.drawFit(g, font, "Active Party (Multi-Traveler teams supported!):", x, y, w, 0xFFFFD966, true);
        int curSlotW = (w - 9) / 4;
        for (int s = 0; s < 4; s++) {
            String cid = data.party[s];
            CharacterDef d = CharacterRegistry.get(cid);
            int sx = x + s * (curSlotW + 3);
            g.fill(sx, y + 10, sx + curSlotW, y + 24, 0xBB1B2436);
            g.outline(sx, y + 10, curSlotW, 14, d.element().argbColor());
            g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getPortraitForCharacter(cid),
                    sx + 1, y + 11, 0f, 0f, 12, 12, 12, 12);
            MenuTextRenderer.drawFit(g, font, d.displayName(), sx + 15, y + 13, curSlotW - 16, 0xFFEEEEEE, false);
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
            MenuTextRenderer.drawFit(g, font, (p + 1) + ". " + pname, x + 4, ry + 7, 76, has ? 0xFFFFE088 : 0xFF888899, true);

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
                    rebuildMenu();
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
                        rebuildMenu();
                        return true;
                    }
                } else if (artifactSubTab == ArtifactSubTab.SHAPER && !shaperTransmuteMode) {
                    CharacterInstance ci = data.roster.getOrDefault(selectedCharId, data.getActiveCharacter());
                    int count = shaperCandidateArtifacts(data, ci, shaperOnlyEquipped).size();
                    int pages = Math.max(1, (count + SHAPER_GRID_PER_PAGE - 1) / SHAPER_GRID_PER_PAGE);
                    if (pages > 1) {
                        shaperGridPage = Math.max(0, Math.min(pages - 1, shaperGridPage + dir));
                        rebuildMenu();
                        return true;
                    }
                } else if (artifactSubTab == ArtifactSubTab.CREATIVE) {
                    int pages = Math.max(1, (ArtifactSet.values().length + CREATIVE_GRID_PER_PAGE - 1) / CREATIVE_GRID_PER_PAGE);
                    if (pages > 1) {
                        creativeSetPage = Math.max(0, Math.min(pages - 1, creativeSetPage + dir));
                        rebuildMenu();
                        return true;
                    }
                }
            } else if (activeTab == Tab.TALENTS && data != null) {
                if (talentMaxScrollPx > 0) {
                    talentScrollPx = Math.max(0, Math.min(talentMaxScrollPx, talentScrollPx + dir * 22));
                    return true;
                }
            } else if (activeTab == Tab.WEAPONS && data != null) {
                if (weaponSubTab == WeaponSubTab.ENCHANT) {
                    int count = filteredWeaponEnchantments().size();
                    if (count > 2) {
                        weaponEnchantScroll = Math.max(0, Math.min(count - 1, weaponEnchantScroll + dir));
                        rebuildMenu();
                        return true;
                    }
                } else {
                    CharacterInstance ci = data.roster.getOrDefault(selectedCharId, data.getActiveCharacter());
                    int count = sortedCompatibleWeapons(data, ci).size();
                    if (count > 2) {
                        listScroll = Math.max(0, Math.min(count - 1, listScroll + dir));
                        rebuildMenu();
                        return true;
                    }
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
        // Pressing 'L' (GLFW 76) on Artifacts tab locks/unlocks the hovered Bag tile (or selected Equipped slot)!
        if (event.key() == 76 && activeTab == Tab.ARTIFACTS) {
            for (ArtifactGridTile tile : activeBagGridTiles) {
                if (tile.isHovered()) {
                    sendAction("TOGGLE_ARTIFACT_LOCK", selectedCharId, tile.artifact.uuid.toString(), 0);
                    return true;
                }
            }
            PlayerGenshinData data = ClientGenshinState.playerData;
            CharacterInstance ci = data.roster.get(selectedCharId);
            if (ci != null) {
                UUID eqId = ci.equippedArtifactUuids[Math.max(0, Math.min(4, selectedEnhanceSlot))];
                if (eqId != null && data.artifacts.containsKey(eqId)) {
                    sendAction("TOGGLE_ARTIFACT_LOCK", selectedCharId, eqId.toString(), 0);
                    return true;
                }
            }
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

    /** Genshin-style rarity-framed Bag Grid tile for a single owned ArtifactInstance (Left-Click: Equip/Select, Right-Click: Lock/Unlock). */
    private final class ArtifactGridTile extends AbstractButton {
        final ArtifactInstance artifact;
        final String ownerId;
        final boolean wornHere;
        final boolean allowClickWhenWorn;
        final boolean selectedHighlight;
        private final Runnable onClickAction;
        private final Runnable onToggleLockAction;

        ArtifactGridTile(int x, int y, int width, int height, ArtifactInstance artifact,
                         String ownerId, boolean wornHere, boolean allowClickWhenWorn, boolean selectedHighlight,
                         Runnable onClickAction, Runnable onToggleLockAction) {
            super(x, y, width, height, Component.empty());
            this.artifact = artifact;
            this.ownerId = ownerId;
            this.wornHere = wornHere;
            this.allowClickWhenWorn = allowClickWhenWorn;
            this.selectedHighlight = selectedHighlight;
            this.onClickAction = onClickAction;
            this.onToggleLockAction = onToggleLockAction;
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
            if (this.active && this.visible && this.isMouseOver(event.x(), event.y()) && event.isRightMouse()) {
                GenshinClientSounds.playUi(GenshinSounds.UI_CLICK);
                this.onToggleLockAction.run();
                return true;
            }
            return super.mouseClicked(event, isDoubleClick);
        }

        @Override
        public void onPress(InputWithModifiers input) {
            if (allowClickWhenWorn || !wornHere) {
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

            // Crisp padlock badge in top-left corner when artifact is locked!
            if (artifact.locked) {
                drawLockBadge(g, x + 2, y + 2);
            }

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

            if (isHovered() || selectedHighlight) {
                g.fill(x + 1, y + 1, x + w - 1, y + h - 1, selectedHighlight ? 0x3388EEFF : 0x2AFFFFFF);
            }
            int border = (isHovered() || selectedHighlight) ? 0xFFFFFFFF
                    : (artifact.locked ? 0xFFFF7766
                    : (wornHere ? 0xFF66FF99 : (ownerId != null && !ownerId.isEmpty() ? 0xFF55DDFF : rarityBorderColor(artifact.rarity))));
            g.outline(x, y, w, h, border);
            if (selectedHighlight) {
                g.outline(x + 1, y + 1, w - 2, h - 2, 0xFF66EEFF);
            }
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
                MenuTextRenderer.drawFit(g, font, tag, tx, y + (h - 8) / 2, availW, selected ? 0xFFFFFFFF : 0xFFFFF0C8, true);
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

    /** Standard Minecraft-styled action button with a crisp inline 12×12 vanilla ItemStack or texture icon. */
    private final class IconActionButton extends AbstractButton {
        private final String label;
        private final Item iconItem;
        private final Identifier iconTex;
        private final Runnable onPressAction;

        IconActionButton(int x, int y, int width, int height, String label,
                         Item iconItem, Identifier iconTex, Runnable onPressAction) {
            super(x, y, width, height, Component.literal(label));
            this.label = label;
            this.iconItem = iconItem;
            this.iconTex = iconTex;
            this.onPressAction = onPressAction;
        }

        @Override
        public void onPress(InputWithModifiers input) {
            if (this.active) {
                this.onPressAction.run();
            }
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g) {
            this.extractDefaultSprite(g);
            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();
            boolean hasIcon = (iconItem != null || iconTex != null);
            int iconSize = Math.min(12, Math.max(10, h - 4));
            int gap = hasIcon ? 2 : 0;
            int maxTextW = Math.max(4, w - 6 - (hasIcon ? iconSize + gap : 0));
            int rawTextW = font.width(label);
            float textScale = MenuTextRenderer.computeFitScale(rawTextW, maxTextW);
            int drawnTextW = Math.min(maxTextW, Math.round(rawTextW * textScale));
            int contentW = (hasIcon ? iconSize + gap : 0) + drawnTextW;
            int startX = x + Math.max(3, (w - contentW) / 2);

            if (iconItem != null) {
                int iy = y + (h - iconSize) / 2;
                g.pose().pushMatrix();
                g.pose().translate(startX, iy);
                float sc = iconSize / 16.0f;
                g.pose().scale(sc, sc);
                g.fakeItem(new ItemStack(iconItem), 0, 0);
                g.pose().popMatrix();
            } else if (iconTex != null) {
                int iy = y + (h - iconSize) / 2;
                g.blit(GuiPipeline.TEXTURED, iconTex, startX, iy, 0f, 0f, iconSize, iconSize, iconSize, iconSize);
            }

            int tx = startX + (hasIcon ? iconSize + gap : 0);
            int ty = y + (h - 8) / 2;
            int textCol = this.active ? (this.isHovered() ? 0xFFFFFFA0 : 0xFFFFFFFF) : 0xFFA0A0A0;
            MenuTextRenderer.drawFit(g, font, label, tx, ty, maxTextW, textCol, true);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
