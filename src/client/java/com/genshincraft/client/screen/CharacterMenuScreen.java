package com.genshincraft.client.screen;

import com.genshincraft.artifact.ArtifactInstance;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.artifact.ArtifactSlot;
import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.character.StatType;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.GenshinCraftClient;
import com.genshincraft.client.skin.CharacterSkinManager;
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
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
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
    private enum Tab { OVERVIEW, WEAPONS, ARTIFACTS, TALENTS, CONSTELLATIONS }

    private String selectedCharId;
    private Tab activeTab = Tab.OVERVIEW;
    private int rosterPage = 0;
    private int elementFilterIdx = 0;
    private int listScroll = 0;
    private int strongboxSetIdx = 0;
    private int selectedEnhanceSlot = 0;
    private boolean feedMode = false;

    public CharacterMenuScreen() {
        super(Component.literal("GenshinCraft — Characters & Party"));
        PlayerGenshinData data = ClientGenshinState.playerData;
        this.selectedCharId = data != null ? data.getActiveCharacter().characterId : "traveler_anemo";
    }

    @Override
    protected void init() {
        populateWidgets();
    }

    public void refreshAfterSync() {
        clearWidgets();
        populateWidgets();
    }

    private Element currentElementFilter() {
        if (elementFilterIdx <= 0) return null;
        Element[] seven = Element.sevenElements();
        return seven[(elementFilterIdx - 1) % seven.length];
    }

    private List<String> filteredRoster(PlayerGenshinData data) {
        Element filter = currentElementFilter();
        List<String> out = new ArrayList<>();
        for (String cid : data.roster.keySet()) {
            if (filter == null || CharacterRegistry.get(cid).element() == filter) {
                out.add(cid);
            }
        }
        return out;
    }

    private int panelWidth() {
        return Math.max(120, Math.min(460, this.width - 12));
    }

    private int panelHeight() {
        return Math.max(120, Math.min(256, this.height - 12));
    }

    private int rosterPerPage(int top, int panelH) {
        int pageY = top + panelH - 22;
        int listY = top + 38;
        return Math.max(4, Math.min(8, (pageY - listY - 2) / 21));
    }

    private void populateWidgets() {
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

        // === LEFT ROSTER SIDEBAR ===
        Element filter = currentElementFilter();
        String filterText = filter == null ? "El: ALL" : "El: " + filter.displayName();
        addRenderableWidget(Button.builder(Component.literal(fit(filterText, 88)), b -> {
            elementFilterIdx = (elementFilterIdx + 1) % 8;
            rosterPage = 0;
            refreshAfterSync();
        }).bounds(left + 6, top + 19, 96, 16).build());

        List<String> owned = filteredRoster(data);
        int perPage = rosterPerPage(top, panelH);
        int totalPages = Math.max(1, (owned.size() + perPage - 1) / perPage);
        rosterPage = Math.max(0, Math.min(rosterPage, totalPages - 1));
        int startIdx = rosterPage * perPage;

        int listY = top + 38;
        for (int i = 0; i < perPage && (startIdx + i) < owned.size(); i++) {
            String cid = owned.get(startIdx + i);
            CharacterDef itemDef = CharacterRegistry.get(cid);
            int partyIdx = findPartyIndex(data, cid);
            String prefix = partyIdx >= 0 ? "[" + (partyIdx + 1) + "] " : "";
            String label = fit(prefix + itemDef.displayName(), 86);
            Button btn = Button.builder(Component.literal(label), b -> {
                selectedCharId = cid;
                listScroll = 0;
                refreshAfterSync();
            }).bounds(left + 6, listY + i * 21, 96, 19).build();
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
        }).bounds(left + 78, pageY, 24, 16).build());

        // === RIGHT CONTENT AREA ===
        int contentX = left + 110;
        int contentW = panelW - 116;

        // Top Tabs (evenly fitted across contentW)
        Tab[] tabs = Tab.values();
        String[] tabNames = {"Stats", "Weapon", "Artifacts", "Talents", "Const."};
        int tabGap = 2;
        int tabW = (contentW - tabGap * (tabs.length - 1)) / tabs.length;
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            int bx = contentX + i * (tabW + tabGap);
            int bw = (i == tabs.length - 1) ? (contentX + contentW - bx) : tabW;
            Button tabBtn = Button.builder(Component.literal(fit(tabNames[i], bw - 6)), b -> {
                activeTab = t;
                listScroll = 0;
                refreshAfterSync();
            }).bounds(bx, top + 6, bw, 18).build();
            if (t == activeTab) {
                tabBtn.active = false;
            }
            addRenderableWidget(tabBtn);
        }

        // Bottom Party Assign + Wish Bar
        int assignY = top + panelH - 23;
        int wishW = 58;
        int slotGap = 3;
        int slotW = Math.min(54, (contentW - wishW - 6 - slotGap * 3) / 4);
        for (int s = 0; s < 4; s++) {
            int slot = s;
            addRenderableWidget(Button.builder(Component.literal(fit("Set [" + (slot + 1) + "]", slotW - 6)), b ->
                    sendAction("ASSIGN_PARTY", selectedCharId, "", slot)
            ).bounds(contentX + s * (slotW + slotGap), assignY, slotW, 18).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Wish ->"), b -> {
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
                } else {
                    int lapisReq = MinecraftProgressionMaterials.ascensionLapisBlockCost(ci.ascension);
                    String ascLbl = ci.canAscend()
                            ? (lapisReq > 0 ? "★ Ascend (" + lapisReq + " Lapis)" : "★ Ascend!")
                            : "Ascension " + ci.ascension + "/6";
                    addRenderableWidget(Button.builder(Component.literal(fit(ascLbl, btnColW - 8)),
                                    b -> sendAction("ASCEND", selectedCharId, "", 0))
                            .bounds(btnX, bodyY + 20, btnColW, 18).build());
                }
            }
            case WEAPONS -> {
                WeaponInstance eq = ci.equippedWeaponUuid == null ? null : data.weapons.get(ci.equippedWeaponUuid);
                if (eq != null) {
                    int btnRowY = bodyY + 40;
                    int gap = 4;
                    int w1 = Math.min(104, (contentW - gap * 2) * 36 / 100);
                    int w2 = Math.min(112, (contentW - gap * 2) * 38 / 100);
                    int w3 = contentW - w1 - w2 - gap * 2;
                    addRenderableWidget(Button.builder(Component.literal(fit("+5 Lv (8 Glow)", w1 - 8)),
                                    b -> sendAction("LEVEL_WEAPON", selectedCharId, eq.uuid.toString(), 5))
                            .bounds(contentX, btnRowY, w1, 18).build());
                    addRenderableWidget(Button.builder(Component.literal(fit("+6 Lv (1 Ameth)", w2 - 8)),
                                    b -> sendAction("LEVEL_WEAPON_AMETHYST", selectedCharId, eq.uuid.toString(), 6))
                            .bounds(contentX + w1 + gap, btnRowY, w2, 18).build());
                    String refLbl = eq.refinement >= 5 ? "Max R5" : ("Refine R" + eq.refinement + "->" + (eq.refinement + 1));
                    addRenderableWidget(Button.builder(Component.literal(fit(refLbl, w3 - 8)),
                                    b -> sendAction("REFINE_WEAPON", selectedCharId, eq.uuid.toString(), 1))
                            .bounds(contentX + w1 + gap + w2 + gap, btnRowY, w3, 18).build());
                }

                List<WeaponInstance> compatible = new ArrayList<>();
                for (WeaponInstance w : data.weapons.values()) {
                    if (w.def().weaponType() == def.weaponType()) compatible.add(w);
                }
                int rowY = bodyY + 73;
                int visibleSlots = Math.max(3, Math.min(5, (assignY - 4 - rowY) / 20));
                int maxShow = Math.min(visibleSlots, compatible.size());
                int start = Math.max(0, Math.min(listScroll, Math.max(0, compatible.size() - visibleSlots)));
                boolean needsScroll = compatible.size() > visibleSlots;
                int listBtnW = contentW - 21 - (needsScroll ? 23 : 0);

                for (int i = 0; i < maxShow; i++) {
                    WeaponInstance w = compatible.get(start + i);
                    WeaponDef wDef = w.def();
                    boolean equippedHere = w.uuid.equals(ci.equippedWeaponUuid);
                    String prefix = (equippedHere ? "[EQ] " : "") + wDef.rarity() + "★ ";
                    String suffix = " Lv." + w.level + " R" + w.refinement;
                    String btnTxt = fitMiddle(prefix, wDef.displayName(), suffix, listBtnW - 10);
                    addRenderableWidget(Button.builder(Component.literal(btnTxt),
                                    b -> sendAction("EQUIP_WEAPON", selectedCharId, w.uuid.toString(), 0))
                            .bounds(contentX + 21, rowY + i * 20, listBtnW, 18).build());
                }
                if (needsScroll) {
                    int scrollX = contentX + contentW - 20;
                    addRenderableWidget(Button.builder(Component.literal("^"), b -> {
                        listScroll = Math.max(0, listScroll - 3);
                        refreshAfterSync();
                    }).bounds(scrollX, rowY, 20, 18).build());
                    addRenderableWidget(Button.builder(Component.literal("v"), b -> {
                        listScroll = Math.min(compatible.size() - 1, listScroll + 3);
                        refreshAfterSync();
                    }).bounds(scrollX, rowY + (visibleSlots - 1) * 20, 20, 18).build());
                }
            }
            case ARTIFACTS -> {
                int leftColW = (contentW - 8) / 2;
                int rightColX = contentX + leftColW + 8;
                int rightColW = contentW - leftColW - 8;
                int selBtnW = 32;

                for (int s = 0; s < 5; s++) {
                    int slotIdx = s;
                    UUID eqId = ci.equippedArtifactUuids[s];
                    if (eqId != null && data.artifacts.containsKey(eqId)) {
                        boolean isSel = (selectedEnhanceSlot == slotIdx);
                        addRenderableWidget(Button.builder(Component.literal(isSel ? "[Sel]" : "Sel"), b -> {
                            selectedEnhanceSlot = slotIdx;
                            refreshAfterSync();
                        }).bounds(contentX + leftColW - selBtnW, bodyY + 1 + s * 21, selBtnW, 18).build());
                    }
                }

                var equippedSet = data.getAllEquippedArtifactUuids();
                List<ArtifactInstance> invArts = new ArrayList<>();
                for (ArtifactInstance a : data.artifacts.values()) {
                    if (!feedMode || !equippedSet.contains(a.uuid)) invArts.add(a);
                }
                invArts.sort((a, b) -> feedMode ? Integer.compare(a.rarity, b.rarity) : Integer.compare(b.rarity, a.rarity));

                int ctrlY = bodyY + 110;
                boolean hasArtScroll = invArts.size() > 5;
                int availCtrlW = contentW - (hasArtScroll ? 46 : 0);
                UUID targetUuid = ci.equippedArtifactUuids[Math.max(0, Math.min(4, selectedEnhanceSlot))];
                int nextBtnX = contentX;
                if (targetUuid != null && data.artifacts.containsKey(targetUuid)) {
                    addRenderableWidget(Button.builder(Component.literal("1-3★"),
                                    b -> sendAction("AUTO_FEED_ARTIFACT", selectedCharId, targetUuid.toString(), 3))
                            .bounds(nextBtnX, ctrlY, 32, 16).build());
                    nextBtnX += 34;
                    addRenderableWidget(Button.builder(Component.literal("4★"),
                                    b -> sendAction("AUTO_FEED_ARTIFACT", selectedCharId, targetUuid.toString(), 4))
                            .bounds(nextBtnX, ctrlY, 24, 16).build());
                    nextBtnX += 26;
                    addRenderableWidget(Button.builder(Component.literal("+Red"),
                                    b -> sendAction("FEED_REDSTONE_ARTIFACT", selectedCharId, targetUuid.toString(), 16))
                            .bounds(nextBtnX, ctrlY, 38, 16).build());
                    nextBtnX += 40;
                    addRenderableWidget(Button.builder(Component.literal("+Ameth"),
                                    b -> sendAction("FEED_AMETHYST_ARTIFACT", selectedCharId, targetUuid.toString(), 4))
                            .bounds(nextBtnX, ctrlY, 48, 16).build());
                    nextBtnX += 51;
                }
                int bagModeW = Math.max(46, Math.min(76, contentX + availCtrlW - nextBtnX));
                addRenderableWidget(Button.builder(Component.literal(fit(feedMode ? "Bag: FEED" : "Bag: EQUIP", bagModeW - 6)), b -> {
                    feedMode = !feedMode;
                    refreshAfterSync();
                }).bounds(nextBtnX, ctrlY, bagModeW, 16).build());

                int sbY = bodyY + 130;
                ArtifactSet[] sets = ArtifactSet.values();
                ArtifactSet sbSet = sets[strongboxSetIdx % sets.length];
                addRenderableWidget(Button.builder(Component.literal("<"), b -> {
                    strongboxSetIdx = (strongboxSetIdx - 1 + sets.length) % sets.length;
                    refreshAfterSync();
                }).bounds(contentX, sbY, 16, 16).build());
                int sbBtnW = 92;
                int setBtnW = Math.max(54, Math.min(132, contentW - 18 - 22 - sbBtnW - 4));
                addRenderableWidget(Button.builder(Component.literal(fit(sbSet.displayName(), setBtnW - 8)), b -> {
                    strongboxSetIdx = (strongboxSetIdx + 1) % sets.length;
                    refreshAfterSync();
                }).bounds(contentX + 18, sbY, setBtnW, 16).build());
                addRenderableWidget(Button.builder(Component.literal(fit("Strongbox 3->1", sbBtnW - 6)),
                                b -> sendAction("STRONGBOX", selectedCharId, sbSet.id(), 0))
                        .bounds(contentX + 18 + setBtnW + 22, sbY, sbBtnW, 16).build());

                int maxShow = Math.min(5, invArts.size());
                int start = Math.max(0, Math.min(listScroll, Math.max(0, invArts.size() - 5)));
                int bagBtnW = Math.max(40, rightColW - 20);
                for (int i = 0; i < maxShow; i++) {
                    ArtifactInstance art = invArts.get(start + i);
                    String prefix = (feedMode ? "[F] " : "") + art.rarity + "★ " + art.slot.name().substring(0, 3) + " +" + art.level + " ";
                    String label = fit(prefix + art.mainStat.label(), bagBtnW - 8);
                    addRenderableWidget(Button.builder(Component.literal(label), b -> {
                        if (feedMode && targetUuid != null) {
                            sendAction("FEED_ARTIFACT", targetUuid.toString(), art.uuid.toString(), 0);
                        } else {
                            sendAction("EQUIP_ARTIFACT", selectedCharId, art.uuid.toString(), 0);
                        }
                    }).bounds(rightColX + 20, bodyY + 1 + i * 21, bagBtnW, 18).build());
                }
                if (hasArtScroll) {
                    addRenderableWidget(Button.builder(Component.literal("^"), b -> {
                        listScroll = Math.max(0, listScroll - 4);
                        refreshAfterSync();
                    }).bounds(contentX + contentW - 44, ctrlY, 20, 16).build());
                    addRenderableWidget(Button.builder(Component.literal("v"), b -> {
                        listScroll = Math.min(invArts.size() - 1, listScroll + 4);
                        refreshAfterSync();
                    }).bounds(contentX + contentW - 22, ctrlY, 20, 16).build());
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
            case CONSTELLATIONS -> {}
        }
    }

    private void sendAction(String action, String targetId, String extraId, int value) {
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
        g.fill(left + 105, top, left + 106, top + panelH, 0x55FFFFFF);

        if (data.combatSwapLockTicks > 0) {
            String lockBanner = "⚔ In combat — changing team units locked for "
                    + String.format("%.1fs", data.combatSwapLockTicks / 20.0);
            int bw = font.width(lockBanner) + 10;
            int bx = left + (panelW - bw) / 2;
            int by = Math.max(2, top - 13);
            g.fill(bx, by, bx + bw, by + 11, 0xDD3A1210);
            g.outline(bx, by, bw, 11, 0xFFFF6644);
            g.text(font, lockBanner, bx + 5, by + 2, 0xFFFF9977, true);
        }

        String rosterHdr = fit("Roster (" + data.roster.size() + "/" + CharacterRegistry.count() + ")", 96);
        g.text(font, rosterHdr, left + 7, top + 7, 0xFFFFD966, true);

        List<String> owned = filteredRoster(data);
        int perPage = rosterPerPage(top, panelH);
        int totalPages = Math.max(1, (owned.size() + perPage - 1) / perPage);
        String pageStr = (rosterPage + 1) + "/" + totalPages;
        g.text(font, pageStr, left + 54 - font.width(pageStr) / 2, top + panelH - 18, 0xFFCCCCCC, false);

        int contentX = left + 110;
        int contentW = panelW - 116;
        int bodyY = top + 28;
        int assignY = top + panelH - 23;

        switch (activeTab) {
            case OVERVIEW -> renderOverview(g, contentX, bodyY, contentW, data, ci, def, stats);
            case WEAPONS -> renderWeapons(g, contentX, bodyY, contentW, assignY, data, ci, def);
            case ARTIFACTS -> renderArtifacts(g, contentX, bodyY, contentW, data, ci, stats);
            case TALENTS -> renderTalents(g, contentX, bodyY, contentW, data, ci, def);
            case CONSTELLATIONS -> renderConstellations(g, contentX, bodyY, contentW, assignY, ci, def);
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
        g.text(font, fit(def.region() + " · " + def.element().displayName() + " · C" + ci.constellation, headerMaxW),
                x + 38, y + 13, 0xFFCCCCCC, false);
        g.text(font, fit("Lv." + ci.level + "/" + ci.maxLevelForAscension() + " (Asc " + ci.ascension + ") · " + def.weaponType().displayName(), headerMaxW),
                x + 38, y + 24, 0xFFFFE088, false);

        // Full-width EXP / Ascension / Level Break status cleanly BELOW portrait & buttons!
        int nextReq = ci.expRequiredForNextLevel();
        String expLine;
        if (nextReq > 0) {
            expLine = "EXP: " + ci.xp + "/" + nextReq + "  (1 Nether Quartz = 20,000 EXP)";
        } else if (ci.canAscend()) {
            int lapis = MinecraftProgressionMaterials.ascensionLapisBlockCost(ci.ascension);
            expLine = "Ready to Ascend! (" + lapis + " Lapis Blk + Specialty + Gems)";
        } else if (ci.canLevelBreak()) {
            expLine = data.hasAnyC6FiveStar()
                    ? "Nether Star Break Ready -> Lv." + (ci.level == 90 ? 95 : 100) + "!"
                    : "Lv.90 Cap (Need ANY C6 5★ to use Nether Stars)";
        } else {
            expLine = "MAX LEVEL (Lv.100)!";
        }
        g.text(font, fit(expLine, w), x, y + 41, 0xFFB8E8FF, false);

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

        // Materials & Resonance
        int gems = data.elementalGems.getOrDefault(def.element(), 0);
        long goldMora = (this.minecraft != null && this.minecraft.player != null)
                ? GoldMoraEconomy.getTotalMora(this.minecraft.player.getInventory()) : 0L;
        int quartzCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.QUARTZ) : 0;
        int lapisCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.LAPIS_BLOCK) : 0;
        int starCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.NETHER_STAR) : 0;
        Item mDrop = MinecraftProgressionMaterials.monsterDropFor(def.element());
        String mDropName = MinecraftProgressionMaterials.monsterDropNameFor(def.element());
        int mDropCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), mDrop) : 0;
        MinecraftProgressionMaterials.LocalSpecialty spec = MinecraftProgressionMaterials.localSpecialtyFor(ci.characterId);
        int specOwned = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), spec.item()) : 0;
        int specReq = MinecraftProgressionMaterials.ascensionSpecialtyCost(ci.ascension);

        int my = sy + 60;
        int row1X = x;
        row1X = drawItemMatChip(g, row1X, my, Items.QUARTZ, String.valueOf(quartzCount), 0xFFE8E0FF, x + w);
        row1X = drawItemMatChip(g, row1X, my, Items.LAPIS_BLOCK, String.valueOf(lapisCount), 0xFF70A8FF, x + w);
        row1X = drawTexMatChip(g, row1X, my, CharacterSkinManager.getElementGemIcon(def.element()), String.valueOf(gems), def.element().argbColor(), x + w);
        drawTexMatChip(g, row1X, my, CharacterSkinManager.MORA_ICON, GoldMoraEconomy.formatMora(goldMora), 0xFFFFE066, x + w);

        int halfW = (w - 6) / 2;
        drawItemMatChip(g, x, my + 13, spec.item(), spec.name() + " " + specOwned + "/" + specReq, 0xFF99FFCC, x + halfW + 18);
        drawItemMatChip(g, x + halfW + 22, my + 13, mDrop, mDropName + " " + mDropCount, 0xFFD8E6FF, x + w);

        String starStatus = starCount + (data.hasAnyC6FiveStar() ? " (Lv.95/100 Ready)" : " (Need C6 5★)");
        drawItemMatChip(g, x, my + 26, Items.NETHER_STAR, starStatus, 0xFFD4BBFF, x + w);

        String resLine = stats.activeResonances().isEmpty() ? "Resonance: None" : "Resonance: " + String.join(", ", stats.activeResonances());
        g.text(font, fit(resLine, w), x, my + 40, 0xFFFFD966, false);
    }

    private void renderWeapons(GuiGraphicsExtractor g, int x, int y, int w, int assignY,
                               PlayerGenshinData data, CharacterInstance ci, CharacterDef def) {
        WeaponInstance eq = ci.equippedWeaponUuid == null ? null : data.weapons.get(ci.equippedWeaponUuid);
        if (eq != null) {
            WeaponDef wDef = eq.def();
            int rarCol = wDef.rarity() == 5 ? 0xFFFFD740 : (wDef.rarity() == 4 ? 0xFFC074FF : 0xFF55BBFF);
            g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getWeaponIcon(wDef.id()), x, y + 1, 0f, 0f, 34, 34, 34, 34);
            g.outline(x - 1, y, 36, 36, rarCol);

            int textW = w - 40;
            g.text(font, fit(wDef.displayName() + " (" + wDef.rarity() + "★)", textW), x + 40, y + 2, rarCol, true);
            g.text(font, fit(String.format("Lv.%d/%d · R%d · ATK+%.1f · %s %s",
                    eq.level, eq.maxLevelForAscension(), eq.refinement,
                    wDef.baseAtkAt(eq.level, eq.ascension),
                    wDef.secondaryStat().label(), wDef.secondaryStat().formatValue(wDef.secondaryAt(eq.level))), textW),
                    x + 40, y + 14, 0xFFCCEEFF, false);
            g.text(font, fit(wDef.passiveDesc(), textW), x + 40, y + 26, 0xFFAAAAAA, false);
        } else {
            g.text(font, "No weapon equipped!", x, y + 10, 0xFFFF7777, true);
        }

        int glowCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.GLOWSTONE_DUST) : 0;
        int amCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.AMETHYST_SHARD) : 0;
        String wepHdr = fit("Compatible " + def.weaponType().displayName() + "s:", Math.max(80, w - 115));
        g.text(font, wepHdr, x, y + 61, 0xFFFFD966, false);
        int matX = x + font.width(wepHdr) + 8;
        matX = drawItemMatChip(g, matX, y + 59, Items.GLOWSTONE_DUST, String.valueOf(glowCount), 0xFFFFE077, x + w);
        drawItemMatChip(g, matX, y + 59, Items.AMETHYST_SHARD, String.valueOf(amCount), 0xFFD499FF, x + w);

        List<WeaponInstance> compatible = new ArrayList<>();
        for (WeaponInstance wep : data.weapons.values()) {
            if (wep.def().weaponType() == def.weaponType()) compatible.add(wep);
        }
        int rowY = y + 73;
        int visibleSlots = Math.max(3, Math.min(5, (assignY - 4 - rowY) / 20));
        int maxShow = Math.min(visibleSlots, compatible.size());
        int start = Math.max(0, Math.min(listScroll, Math.max(0, compatible.size() - visibleSlots)));
        for (int i = 0; i < maxShow; i++) {
            WeaponInstance wep = compatible.get(start + i);
            g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getWeaponIcon(wep.weaponId), x, rowY + i * 20 + 1, 0f, 0f, 17, 17, 17, 17);
        }
    }

    private void renderArtifacts(GuiGraphicsExtractor g, int x, int y, int w,
                                 PlayerGenshinData data, CharacterInstance ci, ComputedStats stats) {
        int leftColW = (w - 8) / 2;
        int rightColX = x + leftColW + 8;
        int selBtnW = 32;
        int eqTextMaxW = Math.max(40, leftColW - selBtnW - 24);

        for (int s = 0; s < 5; s++) {
            ArtifactSlot slot = ArtifactSlot.byIndex(s);
            UUID id = ci.equippedArtifactUuids[s];
            ArtifactInstance art = id == null ? null : data.artifacts.get(id);
            int rowY = y + 1 + s * 21;
            if (art != null) {
                Identifier icon = CharacterSkinManager.getArtifactIcon(art.set);
                g.blit(GuiPipeline.TEXTURED, icon, x, rowY, 0f, 0f, 18, 18, 18, 18);
                if (selectedEnhanceSlot == s) {
                    g.outline(x - 1, rowY - 1, 20, 20, 0xFFFFD740);
                }
                String line = fit(art.rarity + "★ +" + art.level + " " + art.mainStat.label(), eqTextMaxW);
                g.text(font, line, x + 21, rowY + 1, art.set.color() | 0xFF000000, false);

                StringBuilder sub = new StringBuilder();
                for (Map.Entry<StatType, Double> e : art.substats.entrySet()) {
                    if (!sub.isEmpty()) sub.append(" ");
                    String k = e.getKey().label();
                    sub.append(k.substring(0, Math.min(4, k.length())))
                            .append("+").append(e.getKey().formatValue(e.getValue()));
                }
                g.text(font, fit(sub.toString(), eqTextMaxW), x + 21, rowY + 10, 0xFF99AABB, false);
            } else {
                g.fill(x, rowY, x + 18, rowY + 18, 0x55222634);
                g.text(font, fit(slot.name() + ": Empty", leftColW - 24), x + 21, rowY + 5, 0xFF777788, false);
            }
        }

        var equippedSet = data.getAllEquippedArtifactUuids();
        List<ArtifactInstance> invArts = new ArrayList<>();
        for (ArtifactInstance a : data.artifacts.values()) {
            if (!feedMode || !equippedSet.contains(a.uuid)) invArts.add(a);
        }
        invArts.sort((a, b) -> feedMode ? Integer.compare(a.rarity, b.rarity) : Integer.compare(b.rarity, a.rarity));
        int maxShow = Math.min(5, invArts.size());
        int start = Math.max(0, Math.min(listScroll, Math.max(0, invArts.size() - 5)));
        for (int i = 0; i < maxShow; i++) {
            ArtifactInstance art = invArts.get(start + i);
            Identifier icon = CharacterSkinManager.getArtifactIcon(art.set);
            g.blit(GuiPipeline.TEXTURED, icon, rightColX, y + 2 + i * 21, 0f, 0f, 17, 17, 17, 17);
        }

        ArtifactSet[] sets = ArtifactSet.values();
        ArtifactSet sbSet = sets[strongboxSetIdx % sets.length];
        int sbBtnW = 92;
        int setBtnW = Math.max(54, Math.min(132, w - 18 - 22 - sbBtnW - 4));
        g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getArtifactIcon(sbSet), x + 21 + setBtnW, y + 130, 0f, 0f, 16, 16, 16, 16);

        int redCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.REDSTONE) : 0;
        int amCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.AMETHYST_SHARD) : 0;
        String setsTxt = fit("Sets: " + stats.activeTwoPieceSets().size() + "x2pc " + stats.activeFourPieceSets().size()
                + "x4pc | Bag: " + data.artifacts.size(), Math.max(90, w - 110));
        g.text(font, setsTxt, x, y + 151, 0xFFFFD966, false);
        int artMatX = x + font.width(setsTxt) + 8;
        artMatX = drawItemMatChip(g, artMatX, y + 149, Items.REDSTONE, String.valueOf(redCount), 0xFFFF7070, x + w);
        drawItemMatChip(g, artMatX, y + 149, Items.AMETHYST_SHARD, String.valueOf(amCount), 0xFFD499FF, x + w);
    }

    private void renderTalents(GuiGraphicsExtractor g, int x, int y, int w,
                               PlayerGenshinData data, CharacterInstance ci, CharacterDef def) {
        String skillKey = GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_SKILL, "R");
        String burstKey = GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_BURST, "G");
        int btnW = 104;
        int activeTextW = Math.max(80, w - btnW - 28);

        drawTalentBadge(g, x, y + 2, ci.characterId, "na", def.element().argbColor());
        g.text(font, fit("Normal Attack  Lv." + ci.normalTalent, activeTextW), x + 22, y + 7, 0xFFFFFFFF, true);

        drawTalentBadge(g, x, y + 26, ci.characterId, "skill", def.element().argbColor());
        g.text(font, fit(skillKey + ": " + def.skillName() + " Lv." + ci.effectiveSkillTalent(), activeTextW),
                x + 22, y + 26, def.element().argbColor(), true);
        g.text(font, fit(def.skillDesc(), activeTextW), x + 22, y + 36, 0xFFAAAAAA, false);

        drawTalentBadge(g, x, y + 51, ci.characterId, "burst", 0xFFFFD740);
        g.text(font, fit(burstKey + ": " + def.burstName() + " Lv." + ci.effectiveBurstTalent(), activeTextW),
                x + 22, y + 51, 0xFFFFD740, true);
        g.text(font, fit(def.burstDesc(), activeTextW), x + 22, y + 61, 0xFFAAAAAA, false);

        g.fill(x, y + 74, x + w, y + 75, 0x44FFFFFF);

        int passiveTextW = w - 24;
        int a1Col = ci.hasA1Passive() ? 0xFF88FF99 : 0xFF888899;
        int a4Col = ci.hasA4Passive() ? 0xFF88FF99 : 0xFF888899;

        drawTalentBadge(g, x, y + 79, ci.characterId, "a1", a1Col);
        g.text(font, fit("A1 [" + (ci.hasA1Passive() ? "ON" : "Asc1") + "] " + def.a1Name(), passiveTextW),
                x + 22, y + 79, a1Col, true);
        drawWrapped(g, def.a1Desc(), x + 22, y + 89, passiveTextW, 2, 0xFFCCCCCC);

        drawTalentBadge(g, x, y + 112, ci.characterId, "a4", a4Col);
        g.text(font, fit("A4 [" + (ci.hasA4Passive() ? "ON" : "Asc4") + "] " + def.a4Name(), passiveTextW),
                x + 22, y + 112, a4Col, true);
        drawWrapped(g, def.a4Desc(), x + 22, y + 122, passiveTextW, 2, 0xFFCCCCCC);

        g.fill(x, y + 145, x + w, y + 146, 0x44FFFFFF);

        Item tDrop = MinecraftProgressionMaterials.monsterDropFor(def.element());
        String tDropName = MinecraftProgressionMaterials.monsterDropNameFor(def.element());
        int tDropCnt = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), tDrop) : 0;
        int dragonHeads = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.DRAGON_HEAD) : 0;
        int tMatX = x;
        tMatX = drawTexMatChip(g, tMatX, y + 149, CharacterSkinManager.TALENT_BOOK_ICON, "Books " + data.talentBooks, 0xFFFFD966, x + w);
        tMatX = drawItemMatChip(g, tMatX, y + 149, Items.DRAGON_HEAD, "Crown " + dragonHeads, 0xFFD499FF, x + w);
        drawItemMatChip(g, tMatX, y + 149, tDrop, tDropName + " " + tDropCnt, 0xFF99FFCC, x + w);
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

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
