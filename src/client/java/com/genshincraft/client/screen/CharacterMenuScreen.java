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
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Razor-sharp (zero blur!) Character, Party, Weapons, Artifacts, Talents (with official Talent icons!),
 * and Constellations GUI for Minecraft 26.4.1, featuring Nether Quartz character leveling!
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

    private void populateWidgets() {
        PlayerGenshinData data = ClientGenshinState.playerData;
        if (data == null) return;
        if (!data.roster.containsKey(selectedCharId)) {
            selectedCharId = data.getActiveCharacter().characterId;
        }
        CharacterInstance ci = data.roster.get(selectedCharId);
        CharacterDef def = ci.def();

        int panelW = Math.min(436, this.width - 16);
        int panelH = Math.min(248, this.height - 16);
        int left = (this.width - panelW) / 2;
        int top = (this.height - panelH) / 2;

        Element filter = currentElementFilter();
        String filterText = filter == null ? "El: ALL" : "El: " + filter.displayName();
        addRenderableWidget(Button.builder(Component.literal(filterText), b -> {
            elementFilterIdx = (elementFilterIdx + 1) % 8;
            rosterPage = 0;
            refreshAfterSync();
        }).bounds(left + 6, top + 20, 96, 16).build());

        List<String> owned = filteredRoster(data);
        int perPage = 8;
        int totalPages = Math.max(1, (owned.size() + perPage - 1) / perPage);
        rosterPage = Math.max(0, Math.min(rosterPage, totalPages - 1));
        int startIdx = rosterPage * perPage;

        int listY = top + 39;
        for (int i = 0; i < perPage && (startIdx + i) < owned.size(); i++) {
            String cid = owned.get(startIdx + i);
            CharacterDef itemDef = CharacterRegistry.get(cid);
            int partyIdx = findPartyIndex(data, cid);
            String prefix = partyIdx >= 0 ? "[" + (partyIdx + 1) + "] " : "";
            String label = prefix + trim(itemDef.displayName(), 11);
            addRenderableWidget(Button.builder(Component.literal(label), b -> {
                selectedCharId = cid;
                listScroll = 0;
                refreshAfterSync();
            }).bounds(left + 6, listY + i * 21, 96, 19).build());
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

        int contentX = left + 108;
        int tabW = 60;
        Tab[] tabs = Tab.values();
        String[] tabNames = {"Stats", "Weapon", "Artifacts", "Talents", "Const."};
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            addRenderableWidget(Button.builder(Component.literal(tabNames[i]), b -> {
                activeTab = t;
                listScroll = 0;
                refreshAfterSync();
            }).bounds(contentX + i * (tabW + 2), top + 6, tabW, 18).build());
        }

        int assignY = top + panelH - 24;
        for (int s = 0; s < 4; s++) {
            int slot = s;
            addRenderableWidget(Button.builder(Component.literal("Set [" + (slot + 1) + "]"), b ->
                    sendAction("ASSIGN_PARTY", selectedCharId, "", slot)
            ).bounds(contentX + s * 52, assignY, 49, 18).build());
        }

        addRenderableWidget(Button.builder(Component.literal("Wish ->"), b -> {
            if (this.minecraft != null) this.minecraft.gui.setScreen(new WishScreen(""));
        }).bounds(left + panelW - 62, assignY, 56, 18).build());

        int bodyY = top + 30;
        switch (activeTab) {
            case OVERVIEW -> {
                addRenderableWidget(Button.builder(Component.literal("+1 Quartz"), b -> sendAction("LEVEL_UP", selectedCharId, "", 1))
                        .bounds(contentX + 184, bodyY + 4, 62, 18).build());
                addRenderableWidget(Button.builder(Component.literal("+5 Quartz"), b -> sendAction("LEVEL_UP", selectedCharId, "", 5))
                        .bounds(contentX + 249, bodyY + 4, 62, 18).build());
                if (ci.canLevelBreak()) {
                    int nextCap = ci.level == 90 ? 95 : 100;
                    int starCost = ci.netherStarsForLevelBreak();
                    addRenderableWidget(Button.builder(Component.literal("★ Lv." + nextCap + " (" + starCost + " Star)"),
                                    b -> sendAction("LEVEL_BREAK", selectedCharId, "", 0))
                            .bounds(contentX + 184, bodyY + 26, 127, 18).build());
                } else {
                    int lapisReq = MinecraftProgressionMaterials.ascensionLapisBlockCost(ci.ascension);
                    String ascLbl = ci.canAscend()
                            ? (lapisReq > 0 ? "★ Asc (" + lapisReq + " Lapis)" : "★ Ascend!")
                            : "Asc " + ci.ascension + "/6";
                    addRenderableWidget(Button.builder(Component.literal(ascLbl),
                                    b -> sendAction("ASCEND", selectedCharId, "", 0))
                            .bounds(contentX + 184, bodyY + 26, 127, 18).build());
                }
            }
            case WEAPONS -> {
                WeaponInstance eq = ci.equippedWeaponUuid == null ? null : data.weapons.get(ci.equippedWeaponUuid);
                if (eq != null) {
                    addRenderableWidget(Button.builder(Component.literal("+5 (8 Glow)"),
                                    b -> sendAction("LEVEL_WEAPON", selectedCharId, eq.uuid.toString(), 5))
                            .bounds(contentX + 148, bodyY + 6, 62, 18).build());
                    addRenderableWidget(Button.builder(Component.literal("+6 (1 Ameth)"),
                                    b -> sendAction("LEVEL_WEAPON_AMETHYST", selectedCharId, eq.uuid.toString(), 6))
                            .bounds(contentX + 212, bodyY + 6, 64, 18).build());
                    addRenderableWidget(Button.builder(Component.literal("R" + eq.refinement + "+"),
                                    b -> sendAction("REFINE_WEAPON", selectedCharId, eq.uuid.toString(), 1))
                            .bounds(contentX + 278, bodyY + 6, 36, 18).build());
                }
                List<WeaponInstance> compatible = new ArrayList<>();
                for (WeaponInstance w : data.weapons.values()) {
                    if (w.def().weaponType() == def.weaponType()) compatible.add(w);
                }
                int maxShow = Math.min(5, compatible.size());
                int start = Math.max(0, Math.min(listScroll, Math.max(0, compatible.size() - 5)));
                int rowY = bodyY + 54;
                for (int i = 0; i < maxShow; i++) {
                    WeaponInstance w = compatible.get(start + i);
                    WeaponDef wDef = w.def();
                    boolean equippedHere = w.uuid.equals(ci.equippedWeaponUuid);
                    String btnTxt = (equippedHere ? "[EQ] " : "") + wDef.rarity() + "★ " + trim(wDef.displayName(), 22)
                            + " Lv." + w.level + " R" + w.refinement;
                    addRenderableWidget(Button.builder(Component.literal(btnTxt),
                                    b -> sendAction("EQUIP_WEAPON", selectedCharId, w.uuid.toString(), 0))
                            .bounds(contentX + 20, rowY + i * 21, 275, 19).build());
                }
                if (compatible.size() > 5) {
                    addRenderableWidget(Button.builder(Component.literal("^"), b -> {
                        listScroll = Math.max(0, listScroll - 3);
                        refreshAfterSync();
                    }).bounds(contentX + 298, rowY, 20, 18).build());
                    addRenderableWidget(Button.builder(Component.literal("v"), b -> {
                        listScroll = Math.min(compatible.size() - 1, listScroll + 3);
                        refreshAfterSync();
                    }).bounds(contentX + 298, rowY + 84, 20, 18).build());
                }
            }
            case ARTIFACTS -> {
                for (int s = 0; s < 5; s++) {
                    int slotIdx = s;
                    UUID eqId = ci.equippedArtifactUuids[s];
                    if (eqId != null && data.artifacts.containsKey(eqId)) {
                        boolean isSel = (selectedEnhanceSlot == slotIdx);
                        addRenderableWidget(Button.builder(Component.literal(isSel ? "[Sel]" : "Sel"), b -> {
                            selectedEnhanceSlot = slotIdx;
                            refreshAfterSync();
                        }).bounds(contentX + 114, bodyY + 4 + s * 22, 34, 18).build());
                    }
                }
                UUID targetUuid = ci.equippedArtifactUuids[Math.max(0, Math.min(4, selectedEnhanceSlot))];
                if (targetUuid != null && data.artifacts.containsKey(targetUuid)) {
                    addRenderableWidget(Button.builder(Component.literal("1-3★"),
                                    b -> sendAction("AUTO_FEED_ARTIFACT", selectedCharId, targetUuid.toString(), 3))
                            .bounds(contentX, bodyY + 116, 32, 16).build());
                    addRenderableWidget(Button.builder(Component.literal("4★"),
                                    b -> sendAction("AUTO_FEED_ARTIFACT", selectedCharId, targetUuid.toString(), 4))
                            .bounds(contentX + 33, bodyY + 116, 26, 16).build());
                    addRenderableWidget(Button.builder(Component.literal("+Red"),
                                    b -> sendAction("FEED_REDSTONE_ARTIFACT", selectedCharId, targetUuid.toString(), 16))
                            .bounds(contentX + 60, bodyY + 116, 44, 16).build());
                    addRenderableWidget(Button.builder(Component.literal("+Ameth"),
                                    b -> sendAction("FEED_AMETHYST_ARTIFACT", selectedCharId, targetUuid.toString(), 4))
                            .bounds(contentX + 105, bodyY + 116, 48, 16).build());
                }
                addRenderableWidget(Button.builder(Component.literal(feedMode ? "Bag: FEED" : "Bag: EQUIP"), b -> {
                    feedMode = !feedMode;
                    refreshAfterSync();
                }).bounds(contentX + 156, bodyY + 116, 72, 16).build());

                ArtifactSet[] sets = ArtifactSet.values();
                ArtifactSet sbSet = sets[strongboxSetIdx % sets.length];
                addRenderableWidget(Button.builder(Component.literal("<"), b -> {
                    strongboxSetIdx = (strongboxSetIdx - 1 + sets.length) % sets.length;
                    refreshAfterSync();
                }).bounds(contentX, bodyY + 135, 16, 16).build());
                addRenderableWidget(Button.builder(Component.literal(trim(sbSet.displayName(), 12)), b -> {
                    strongboxSetIdx = (strongboxSetIdx + 1) % sets.length;
                    refreshAfterSync();
                }).bounds(contentX + 18, bodyY + 135, 84, 16).build());
                addRenderableWidget(Button.builder(Component.literal("Strongbox 3->1"),
                                b -> sendAction("STRONGBOX", selectedCharId, sbSet.id(), 0))
                        .bounds(contentX + 104, bodyY + 135, 86, 16).build());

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
                    String prefix = feedMode ? "[Feed] " : "";
                    String label = prefix + art.rarity + "★ " + art.slot.name().substring(0, 3) + " +" + art.level + " " + trim(art.mainStat.label(), 8);
                    addRenderableWidget(Button.builder(Component.literal(label), b -> {
                        if (feedMode && targetUuid != null) {
                            sendAction("FEED_ARTIFACT", targetUuid.toString(), art.uuid.toString(), 0);
                        } else {
                            sendAction("EQUIP_ARTIFACT", selectedCharId, art.uuid.toString(), 0);
                        }
                    }).bounds(contentX + 174, bodyY + 4 + i * 21, 144, 19).build());
                }
                if (invArts.size() > 5) {
                    addRenderableWidget(Button.builder(Component.literal("^"), b -> {
                        listScroll = Math.max(0, listScroll - 4);
                        refreshAfterSync();
                    }).bounds(contentX + 234, bodyY + 116, 22, 16).build());
                    addRenderableWidget(Button.builder(Component.literal("v"), b -> {
                        listScroll = Math.min(invArts.size() - 1, listScroll + 4);
                        refreshAfterSync();
                    }).bounds(contentX + 260, bodyY + 116, 22, 16).build());
                }
            }
            case TALENTS -> {
                addRenderableWidget(Button.builder(Component.literal("Up NA (Lv." + ci.normalTalent + ")"),
                                b -> sendAction("TALENT_NA", selectedCharId, "", 1))
                        .bounds(contentX + 210, bodyY + 6, 108, 18).build());
                addRenderableWidget(Button.builder(Component.literal("Up Skill (Lv." + ci.skillTalent + ")"),
                                b -> sendAction("TALENT_SKILL", selectedCharId, "", 1))
                        .bounds(contentX + 210, bodyY + 32, 108, 18).build());
                addRenderableWidget(Button.builder(Component.literal("Up Burst (Lv." + ci.burstTalent + ")"),
                                b -> sendAction("TALENT_BURST", selectedCharId, "", 1))
                        .bounds(contentX + 210, bodyY + 58, 108, 18).build());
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
        // Drawn manually before panel in extractRenderState so super never dims/blurs over text!
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        g.fill(0, 0, this.width, this.height, 0xAA0A0D16);

        PlayerGenshinData data = ClientGenshinState.playerData;
        if (data == null) {
            super.extractRenderState(g);
            return;
        }
        CharacterInstance ci = data.roster.getOrDefault(selectedCharId, data.getActiveCharacter());
        CharacterDef def = ci.def();
        ComputedStats stats = data.computeStats(ci);

        int panelW = Math.min(436, this.width - 16);
        int panelH = Math.min(248, this.height - 16);
        int left = (this.width - panelW) / 2;
        int top = (this.height - panelH) / 2;

        g.fill(left, top, left + panelW, top + panelH, 0xF2141824);
        g.outline(left, top, panelW, panelH, def.element().argbColor());
        g.fill(left + 104, top, left + 105, top + panelH, 0x66FFFFFF);
        g.text(font, "Roster (" + data.roster.size() + "/" + CharacterRegistry.count() + ")",
                left + 8, top + 7, 0xFFFFD966, true);

        List<String> owned = filteredRoster(data);
        int totalPages = Math.max(1, (owned.size() + 7) / 8);
        String pageStr = (rosterPage + 1) + "/" + totalPages;
        g.text(font, pageStr, left + 54 - font.width(pageStr) / 2, top + panelH - 18, 0xFFCCCCCC, false);

        int contentX = left + 108;
        int bodyY = top + 30;

        switch (activeTab) {
            case OVERVIEW -> renderOverview(g, contentX, bodyY, data, ci, def, stats);
            case WEAPONS -> renderWeapons(g, contentX, bodyY, data, ci, def);
            case ARTIFACTS -> renderArtifacts(g, contentX, bodyY, data, ci, stats);
            case TALENTS -> renderTalents(g, contentX, bodyY, data, ci, def);
            case CONSTELLATIONS -> renderConstellations(g, contentX, bodyY, ci, def);
        }

        super.extractRenderState(g);
    }

    private void renderOverview(GuiGraphicsExtractor g, int x, int y, PlayerGenshinData data,
                                CharacterInstance ci, CharacterDef def, ComputedStats stats) {
        Identifier portrait = CharacterSkinManager.getPortraitForCharacter(ci.characterId);
        g.blit(GuiPipeline.TEXTURED, portrait, x, y, 0f, 0f, 32, 32, 32, 32);
        g.outline(x - 1, y - 1, 34, 34, def.element().argbColor());

        g.text(font, def.displayName() + " (" + def.rarity() + "★)", x + 38, y + 2, def.element().argbColor(), true);
        g.text(font, trim(def.region() + " · " + def.element().displayName() + " · " + def.weaponType().displayName() + " · C" + ci.constellation, 26),
                x + 38, y + 13, 0xFFCCCCCC, false);
        g.text(font, "Lv." + ci.level + "/" + ci.maxLevelForAscension() + " (Asc " + ci.ascension + ")",
                x + 38, y + 24, 0xFFFFE088, false);

        int nextReq = ci.expRequiredForNextLevel();
        String expLine = nextReq > 0
                ? "EXP: " + ci.xp + "/" + nextReq + "  (1 Quartz = 20k EXP)"
                : (ci.canAscend() ? "Ascend (" + MinecraftProgressionMaterials.ascensionLapisBlockCost(ci.ascension) + " Lapis Blocks + Gems)"
                : (ci.canLevelBreak() ? (data.hasAnyC6FiveStar() ? "Nether Star Break Ready -> Lv." + (ci.level == 90 ? 95 : 100) + "!" : "Lv.90 (Need ANY C6 5★ for Nether Star Break)")
                : "MAX LEVEL (Lv.100)!"));
        g.text(font, expLine, x, y + 38, 0xFFB8E8FF, false);

        int sy = y + 51;
        g.text(font, String.format("Max HP: %.1f (%.1f hearts)", stats.maxHp(), stats.maxHp() / 2.0), x, sy, 0xFF99FF99, false);
        g.text(font, String.format("ATK: %.1f   DEF: %.1f  (Scales: %s)", stats.totalAtk(), stats.totalDef(), def.scalingStat().name()), x, sy + 12, 0xFFFFCC88, false);
        g.text(font, String.format("CRIT Rate: %.1f%%   CRIT DMG: %.1f%%", stats.critRate() * 100, stats.critDmg() * 100), x, sy + 24, 0xFFFF9999, false);
        g.text(font, String.format("EM: %.0f   ER: %.1f%%", stats.em(), stats.er() * 100), x, sy + 36, 0xFF88DDFF, false);
        double elDmg = stats.elementDmgBonus().getOrDefault(def.element(), 0.0);
        g.text(font, String.format("%s DMG: %.1f%%   Heal Bonus: %.1f%%",
                def.element().displayName(), elDmg * 100, stats.healingBonus() * 100), x, sy + 48, def.element().argbColor(), false);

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
        g.text(font, "Quartz:" + quartzCount + " Lapis:" + lapisCount + " Gems:" + gems + " Mora:" + GoldMoraEconomy.formatMora(goldMora),
                x, sy + 64, 0xFFFFE066, false);
        g.text(font, trim("Asc: " + spec.name() + " " + specOwned + "/" + specReq + " | " + mDropName + ":" + mDropCount + " | Stars:" + starCount, 54),
                x, sy + 76, 0xFF99FFCC, false);

        String resLine = stats.activeResonances().isEmpty() ? "Resonance: None" : "Resonance: " + String.join(", ", stats.activeResonances());
        g.text(font, trim(resLine, 52), x, sy + 90, 0xFFFFD966, false);
    }

    private void renderWeapons(GuiGraphicsExtractor g, int x, int y, PlayerGenshinData data, CharacterInstance ci, CharacterDef def) {
        WeaponInstance eq = ci.equippedWeaponUuid == null ? null : data.weapons.get(ci.equippedWeaponUuid);
        if (eq != null) {
            WeaponDef wDef = eq.def();
            int rarCol = wDef.rarity() == 5 ? 0xFFFFD740 : (wDef.rarity() == 4 ? 0xFFC074FF : 0xFF55BBFF);
            g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getWeaponIcon(wDef.id()), x, y + 1, 0f, 0f, 34, 34, 34, 34);
            g.outline(x - 1, y, 36, 36, rarCol);

            g.text(font, trim(wDef.displayName() + " (" + wDef.rarity() + "★)", 26), x + 39, y + 2, rarCol, true);
            g.text(font, String.format("Lv.%d/%d R%d ATK+%.1f",
                    eq.level, eq.maxLevelForAscension(), eq.refinement,
                    wDef.baseAtkAt(eq.level, eq.ascension)), x + 39, y + 14, 0xFFCCEEFF, false);
            g.text(font, trim(wDef.secondaryStat().label() + " " + wDef.secondaryStat().formatValue(wDef.secondaryAt(eq.level))
                    + " · " + wDef.passiveDesc(), 44), x + 39, y + 26, 0xFFAAAAAA, false);
        } else {
            g.text(font, "No weapon equipped!", x, y + 8, 0xFFFF7777, true);
        }
        int glowCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.GLOWSTONE_DUST) : 0;
        int amCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.AMETHYST_SHARD) : 0;
        g.text(font, "Compatible " + def.weaponType().displayName() + "s (Glow:" + glowCount + " | Ameth:" + amCount + "):", x, y + 42, 0xFFFFD966, false);

        List<WeaponInstance> compatible = new ArrayList<>();
        for (WeaponInstance w : data.weapons.values()) {
            if (w.def().weaponType() == def.weaponType()) compatible.add(w);
        }
        int maxShow = Math.min(5, compatible.size());
        int start = Math.max(0, Math.min(listScroll, Math.max(0, compatible.size() - 5)));
        int rowY = y + 54;
        for (int i = 0; i < maxShow; i++) {
            WeaponInstance w = compatible.get(start + i);
            g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getWeaponIcon(w.weaponId), x, rowY + i * 21 + 1, 0f, 0f, 17, 17, 17, 17);
        }
    }

    private void renderArtifacts(GuiGraphicsExtractor g, int x, int y, PlayerGenshinData data, CharacterInstance ci, ComputedStats stats) {
        for (int s = 0; s < 5; s++) {
            ArtifactSlot slot = ArtifactSlot.byIndex(s);
            UUID id = ci.equippedArtifactUuids[s];
            ArtifactInstance art = id == null ? null : data.artifacts.get(id);
            int rowY = y + 5 + s * 22;
            if (art != null) {
                Identifier icon = CharacterSkinManager.getArtifactIcon(art.set);
                g.blit(GuiPipeline.TEXTURED, icon, x, rowY, 0f, 0f, 18, 18, 18, 18);
                if (selectedEnhanceSlot == s) {
                    g.outline(x - 1, rowY - 1, 20, 20, 0xFFFFD740);
                }
                String line = art.rarity + "★ +" + art.level + " " + trim(art.mainStat.label(), 8);
                g.text(font, line, x + 21, rowY + 1, art.set.color() | 0xFF000000, false);
                StringBuilder sub = new StringBuilder();
                for (Map.Entry<StatType, Double> e : art.substats.entrySet()) {
                    if (!sub.isEmpty()) sub.append(" ");
                    sub.append(e.getKey().label().substring(0, Math.min(4, e.getKey().label().length())))
                            .append("+").append(e.getKey().formatValue(e.getValue()));
                }
                g.text(font, trim(sub.toString(), 17), x + 21, rowY + 10, 0xFF99AABB, false);
            } else {
                g.fill(x, rowY, x + 18, rowY + 18, 0x55222634);
                g.text(font, slot.name() + ": [Empty]", x + 21, rowY + 4, 0xFF666677, false);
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
            g.blit(GuiPipeline.TEXTURED, icon, x + 155, y + 5 + i * 21, 0f, 0f, 17, 17, 17, 17);
        }

        ArtifactSet[] sets = ArtifactSet.values();
        ArtifactSet sbSet = sets[strongboxSetIdx % sets.length];
        g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getArtifactIcon(sbSet), x + 193, y + 135, 0f, 0f, 16, 16, 16, 16);

        int redCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.REDSTONE) : 0;
        int amCount = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.AMETHYST_SHARD) : 0;
        String setsTxt = "2pc:" + stats.activeTwoPieceSets().size() + " 4pc:" + stats.activeFourPieceSets().size()
                + " | Bag:" + data.artifacts.size() + " | Red:" + redCount + " Ameth:" + amCount;
        g.text(font, trim(setsTxt, 52), x, y + 154, 0xFFFFD966, false);
    }

    private void renderTalents(GuiGraphicsExtractor g, int x, int y, PlayerGenshinData data, CharacterInstance ci, CharacterDef def) {
        String skillKey = GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_SKILL, "R");
        String burstKey = GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_BURST, "G");
        // Render official Genshin Talent icons (NA / Skill / Burst / A1 / A4) beside each row!
        drawTalentBadge(g, x, y + 4, ci.characterId, "na", def.element().argbColor());
        g.text(font, "Normal Attack  Lv." + ci.normalTalent, x + 22, y + 8, 0xFFFFFFFF, true);

        drawTalentBadge(g, x, y + 30, ci.characterId, "skill", def.element().argbColor());
        g.text(font, trim(skillKey + ": " + def.skillName() + " Lv." + ci.effectiveSkillTalent(), 30), x + 22, y + 31, def.element().argbColor(), true);
        g.text(font, trim(def.skillDesc(), 36), x + 22, y + 41, 0xFFAAAAAA, false);

        drawTalentBadge(g, x, y + 56, ci.characterId, "burst", 0xFFFFD740);
        g.text(font, trim(burstKey + ": " + def.burstName() + " Lv." + ci.effectiveBurstTalent(), 30), x + 22, y + 57, 0xFFFFD740, true);
        g.text(font, trim(def.burstDesc(), 36), x + 22, y + 67, 0xFFAAAAAA, false);

        int a1Col = ci.hasA1Passive() ? 0xFF88FF99 : 0xFF777788;
        int a4Col = ci.hasA4Passive() ? 0xFF88FF99 : 0xFF777788;
        drawTalentBadge(g, x, y + 88, ci.characterId, "a1", a1Col);
        g.text(font, trim("A1 [" + (ci.hasA1Passive() ? "ON" : "Asc1") + "] " + def.a1Name(), 44), x + 22, y + 89, a1Col, true);
        g.text(font, trim(def.a1Desc(), 48), x + 22, y + 99, 0xFFCCCCCC, false);

        drawTalentBadge(g, x, y + 114, ci.characterId, "a4", a4Col);
        g.text(font, trim("A4 [" + (ci.hasA4Passive() ? "ON" : "Asc4") + "] " + def.a4Name(), 44), x + 22, y + 115, a4Col, true);
        g.text(font, trim(def.a4Desc(), 48), x + 22, y + 125, 0xFFCCCCCC, false);

        Item tDrop = MinecraftProgressionMaterials.monsterDropFor(def.element());
        String tDropName = MinecraftProgressionMaterials.monsterDropNameFor(def.element());
        int tDropCnt = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), tDrop) : 0;
        int dragonHeads = (this.minecraft != null && this.minecraft.player != null)
                ? GenshinServerHandler.countItem(this.minecraft.player.getInventory(), Items.DRAGON_HEAD) : 0;
        g.text(font, "Books: " + data.talentBooks + " | Dragon Heads (Crown): " + dragonHeads + " | " + tDropName + ": " + tDropCnt, x, y + 146, 0xFFFFD966, false);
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

    private void renderConstellations(GuiGraphicsExtractor g, int x, int y, CharacterInstance ci, CharacterDef def) {
        g.text(font, def.displayName() + " Constellations (C" + ci.constellation + "/6)", x, y + 2, 0xFFFFD740, true);
        for (int i = 0; i < 6; i++) {
            boolean unlocked = ci.constellation > i;
            int ry = y + 18 + i * 24;
            int col = unlocked ? 0xFFFFE066 : 0xFF777788;
            g.text(font, "C" + (i + 1) + " [" + (unlocked ? "★" : "Locked") + "] " + def.constellationNames()[i], x, ry, col, true);
            g.text(font, trim(def.constellationDescs()[i], 52), x + 8, ry + 10, unlocked ? 0xFFDDEEFF : 0xFF666677, false);
        }
    }

    private int findPartyIndex(PlayerGenshinData data, String charId) {
        for (int i = 0; i < 4; i++) {
            if (charId.equals(data.party[i])) return i;
        }
        return -1;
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
