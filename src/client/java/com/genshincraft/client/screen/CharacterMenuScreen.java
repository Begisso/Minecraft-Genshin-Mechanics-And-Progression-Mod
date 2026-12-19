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
import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.weapon.WeaponDef;
import com.genshincraft.weapon.WeaponInstance;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Scrollable, element-filterable Genshin Character, Party, Weapons (60), Artifacts (42 Sets),
 * Talents/Passives & Constellations GUI supporting ALL 104 playable characters (Key: K).
 */
public class CharacterMenuScreen extends Screen {
    private enum Tab { OVERVIEW, WEAPONS, ARTIFACTS, TALENTS, CONSTELLATIONS }

    private String selectedCharId;
    private Tab activeTab = Tab.OVERVIEW;
    private int rosterPage = 0;
    private int elementFilterIdx = 0; // 0 = ALL, 1..7 = sevenElements()
    private int listScroll = 0;
    private int strongboxSetIdx = 0;
    private int selectedEnhanceSlot = 0; // 0..4 equipped artifact slot selected to feed into
    private boolean feedMode = false;    // false = click bag item to Equip, true = click bag item to Feed into selected slot!

    public CharacterMenuScreen() {
        super(Text.literal("GenshinCraft — Characters & Party"));
        PlayerGenshinData data = ClientGenshinState.playerData;
        this.selectedCharId = data != null ? data.getActiveCharacter().characterId : "traveler_anemo";
    }

    @Override
    protected void init() {
        rebuildWidgets();
    }

    public void refreshAfterSync() {
        clearChildren();
        rebuildWidgets();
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

    private void rebuildWidgets() {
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

        // === LEFT ROSTER SIDEBAR: Element Filter + Paginated List (7 per page, handles all 104!) ===
        Element filter = currentElementFilter();
        String filterText = filter == null ? "El: ALL" : "El: " + filter.displayName();
        addDrawableChild(ButtonWidget.builder(Text.literal(filterText), b -> {
            elementFilterIdx = (elementFilterIdx + 1) % 8;
            rosterPage = 0;
            refreshAfterSync();
        }).dimensions(left + 6, top + 20, 96, 16).build());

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
            addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> {
                selectedCharId = cid;
                listScroll = 0;
                refreshAfterSync();
            }).dimensions(left + 6, listY + i * 21, 96, 19).build());
        }

        // Roster page prev/next buttons
        int pageY = top + panelH - 22;
        addDrawableChild(ButtonWidget.builder(Text.literal("<"), b -> {
            rosterPage = (rosterPage - 1 + totalPages) % totalPages;
            refreshAfterSync();
        }).dimensions(left + 6, pageY, 24, 16).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(">"), b -> {
            rosterPage = (rosterPage + 1) % totalPages;
            refreshAfterSync();
        }).dimensions(left + 78, pageY, 24, 16).build());

        // === TOP TAB BUTTONS ===
        int contentX = left + 108;
        int tabW = 60;
        Tab[] tabs = Tab.values();
        String[] tabNames = {"Stats", "Weapon", "Artifacts", "Talents", "Const."};
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            addDrawableChild(ButtonWidget.builder(Text.literal(tabNames[i]), b -> {
                activeTab = t;
                listScroll = 0;
                refreshAfterSync();
            }).dimensions(contentX + i * (tabW + 2), top + 6, tabW, 18).build());
        }

        // === PARTY SLOT ASSIGN BUTTONS (Slots 1-4) ===
        int assignY = top + panelH - 24;
        for (int s = 0; s < 4; s++) {
            int slot = s;
            addDrawableChild(ButtonWidget.builder(Text.literal("Set [" + (slot + 1) + "]"), b ->
                    sendAction("ASSIGN_PARTY", selectedCharId, "", slot)
            ).dimensions(contentX + s * 52, assignY, 49, 18).build());
        }

        addDrawableChild(ButtonWidget.builder(Text.literal("Wish ->"), b -> {
            if (this.client != null) this.client.setScreen(new WishScreen(""));
        }).dimensions(left + panelW - 62, assignY, 56, 18).build());

        // === TAB-SPECIFIC ACTION BUTTONS ===
        int bodyY = top + 30;
        switch (activeTab) {
            case OVERVIEW -> {
                addDrawableChild(ButtonWidget.builder(Text.literal("Lv +1"), b -> sendAction("LEVEL_UP", selectedCharId, "", 1))
                        .dimensions(contentX + 165, bodyY + 4, 46, 18).build());
                addDrawableChild(ButtonWidget.builder(Text.literal("Lv +5"), b -> sendAction("LEVEL_UP", selectedCharId, "", 5))
                        .dimensions(contentX + 214, bodyY + 4, 46, 18).build());
                addDrawableChild(ButtonWidget.builder(Text.literal(ci.canAscend() ? "★ Ascend!" : "Asc " + ci.ascension + "/6"),
                                b -> sendAction("ASCEND", selectedCharId, "", 0))
                        .dimensions(contentX + 165, bodyY + 26, 95, 18).build());
                addDrawableChild(ButtonWidget.builder(Text.literal("1 MC XP -> +600 EXP"),
                                b -> sendAction("CONVERT_XP", selectedCharId, "", 1))
                        .dimensions(contentX + 165, bodyY + 48, 130, 18).build());
            }
            case WEAPONS -> {
                WeaponInstance eq = ci.equippedWeaponUuid == null ? null : data.weapons.get(ci.equippedWeaponUuid);
                if (eq != null) {
                    addDrawableChild(ButtonWidget.builder(Text.literal("+5 (8 Glow)"),
                                    b -> sendAction("LEVEL_WEAPON", selectedCharId, eq.uuid.toString(), 5))
                            .dimensions(contentX + 148, bodyY + 6, 62, 18).build());
                    addDrawableChild(ButtonWidget.builder(Text.literal("+6 (1 Ameth)"),
                                    b -> sendAction("LEVEL_WEAPON_AMETHYST", selectedCharId, eq.uuid.toString(), 6))
                            .dimensions(contentX + 212, bodyY + 6, 64, 18).build());
                    addDrawableChild(ButtonWidget.builder(Text.literal("R" + eq.refinement + "+"),
                                    b -> sendAction("REFINE_WEAPON", selectedCharId, eq.uuid.toString(), 1))
                            .dimensions(contentX + 278, bodyY + 6, 36, 18).build());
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
                    addDrawableChild(ButtonWidget.builder(Text.literal(btnTxt),
                                    b -> sendAction("EQUIP_WEAPON", selectedCharId, w.uuid.toString(), 0))
                            .dimensions(contentX + 20, rowY + i * 21, 275, 19).build());
                }
                if (compatible.size() > 5) {
                    addDrawableChild(ButtonWidget.builder(Text.literal("^"), b -> {
                        listScroll = Math.max(0, listScroll - 3);
                        refreshAfterSync();
                    }).dimensions(contentX + 298, rowY, 20, 18).build());
                    addDrawableChild(ButtonWidget.builder(Text.literal("v"), b -> {
                        listScroll = Math.min(compatible.size() - 1, listScroll + 3);
                        refreshAfterSync();
                    }).dimensions(contentX + 298, rowY + 84, 20, 18).build());
                }
            }
            case ARTIFACTS -> {
                for (int s = 0; s < 5; s++) {
                    int slotIdx = s;
                    UUID eqId = ci.equippedArtifactUuids[s];
                    if (eqId != null && data.artifacts.containsKey(eqId)) {
                        ArtifactInstance art = data.artifacts.get(eqId);
                        boolean isSel = (selectedEnhanceSlot == slotIdx);
                        addDrawableChild(ButtonWidget.builder(Text.literal(isSel ? "[Sel]" : "Sel"), b -> {
                            selectedEnhanceSlot = slotIdx;
                            refreshAfterSync();
                        }).dimensions(contentX + 114, bodyY + 4 + s * 22, 34, 18).build());
                    }
                }
                // Feed Fodder, Redstone EXP & Amethyst 10x EXP buttons!
                UUID targetUuid = ci.equippedArtifactUuids[Math.max(0, Math.min(4, selectedEnhanceSlot))];
                if (targetUuid != null && data.artifacts.containsKey(targetUuid)) {
                    addDrawableChild(ButtonWidget.builder(Text.literal("1-3★"),
                                    b -> sendAction("AUTO_FEED_ARTIFACT", selectedCharId, targetUuid.toString(), 3))
                            .dimensions(contentX, bodyY + 116, 32, 16).build());
                    addDrawableChild(ButtonWidget.builder(Text.literal("4★"),
                                    b -> sendAction("AUTO_FEED_ARTIFACT", selectedCharId, targetUuid.toString(), 4))
                            .dimensions(contentX + 33, bodyY + 116, 26, 16).build());
                    addDrawableChild(ButtonWidget.builder(Text.literal("+Red"),
                                    b -> sendAction("FEED_REDSTONE_ARTIFACT", selectedCharId, targetUuid.toString(), 16))
                            .dimensions(contentX + 60, bodyY + 116, 44, 16).build());
                    addDrawableChild(ButtonWidget.builder(Text.literal("+Ameth"),
                                    b -> sendAction("FEED_AMETHYST_ARTIFACT", selectedCharId, targetUuid.toString(), 4))
                            .dimensions(contentX + 105, bodyY + 116, 48, 16).build());
                }
                addDrawableChild(ButtonWidget.builder(Text.literal(feedMode ? "Bag: FEED" : "Bag: EQUIP"), b -> {
                    feedMode = !feedMode;
                    refreshAfterSync();
                }).dimensions(contentX + 156, bodyY + 116, 72, 16).build());

                // Strongbox selector across ALL 42 Artifact Sets!
                ArtifactSet[] sets = ArtifactSet.values();
                ArtifactSet sbSet = sets[strongboxSetIdx % sets.length];
                addDrawableChild(ButtonWidget.builder(Text.literal("<"), b -> {
                    strongboxSetIdx = (strongboxSetIdx - 1 + sets.length) % sets.length;
                    refreshAfterSync();
                }).dimensions(contentX, bodyY + 135, 16, 16).build());
                addDrawableChild(ButtonWidget.builder(Text.literal(trim(sbSet.displayName(), 12)), b -> {
                    strongboxSetIdx = (strongboxSetIdx + 1) % sets.length;
                    refreshAfterSync();
                }).dimensions(contentX + 18, bodyY + 135, 84, 16).build());
                addDrawableChild(ButtonWidget.builder(Text.literal("Strongbox 3->1"),
                                b -> sendAction("STRONGBOX", selectedCharId, sbSet.id(), 0))
                        .dimensions(contentX + 104, bodyY + 135, 86, 16).build());

                // Inventory artifacts list on the right (sorted highest rarity first when Equip, lowest first when Feed!)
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
                    addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> {
                        if (feedMode && targetUuid != null) {
                            sendAction("FEED_ARTIFACT", targetUuid.toString(), art.uuid.toString(), 0);
                        } else {
                            sendAction("EQUIP_ARTIFACT", selectedCharId, art.uuid.toString(), 0);
                        }
                    }).dimensions(contentX + 174, bodyY + 4 + i * 21, 144, 19).build());
                }
                if (invArts.size() > 5) {
                    addDrawableChild(ButtonWidget.builder(Text.literal("^"), b -> {
                        listScroll = Math.max(0, listScroll - 4);
                        refreshAfterSync();
                    }).dimensions(contentX + 234, bodyY + 116, 22, 16).build());
                    addDrawableChild(ButtonWidget.builder(Text.literal("v"), b -> {
                        listScroll = Math.min(invArts.size() - 1, listScroll + 4);
                        refreshAfterSync();
                    }).dimensions(contentX + 260, bodyY + 116, 22, 16).build());
                }
            }
            case TALENTS -> {
                addDrawableChild(ButtonWidget.builder(Text.literal("Upgrade NA (Lv." + ci.normalTalent + ")"),
                                b -> sendAction("TALENT_NA", selectedCharId, "", 1))
                        .dimensions(contentX + 185, bodyY + 6, 128, 18).build());
                addDrawableChild(ButtonWidget.builder(Text.literal("Upgrade Skill (Lv." + ci.skillTalent + ")"),
                                b -> sendAction("TALENT_SKILL", selectedCharId, "", 1))
                        .dimensions(contentX + 185, bodyY + 32, 128, 18).build());
                addDrawableChild(ButtonWidget.builder(Text.literal("Upgrade Burst (Lv." + ci.burstTalent + ")"),
                                b -> sendAction("TALENT_BURST", selectedCharId, "", 1))
                        .dimensions(contentX + 185, bodyY + 58, 128, 18).build());
            }
            case CONSTELLATIONS -> {}
        }
    }

    private void sendAction(String action, String targetId, String extraId, int value) {
        ClientPlayNetworking.send(new GenshinNetworking.CharacterActionPayload(action, targetId, extraId, value));
    }

    @Override
    protected void applyBlur(float delta) {
        // Disable 1.21 Gaussian menu blur so text & portraits stay razor-sharp!
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Intentionally no-op: we draw our clean translucent dim BEFORE the panel in render()
        // so super.render() only draws child buttons on top without re-dimming or blurring!
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Intentionally no-op: we draw our clean translucent dim BEFORE the panel in render()
        // so super.render() only draws child buttons on top without re-dimming or blurring!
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
        CharacterInstance ci = data.roster.getOrDefault(selectedCharId, data.getActiveCharacter());
        CharacterDef def = ci.def();
        ComputedStats stats = data.computeStats(ci);

        int panelW = Math.min(436, this.width - 16);
        int panelH = Math.min(248, this.height - 16);
        int left = (this.width - panelW) / 2;
        int top = (this.height - panelH) / 2;

        ctx.fill(left, top, left + panelW, top + panelH, 0xF2141824);
        ctx.drawBorder(left, top, panelW, panelH, def.element().argbColor());
        ctx.fill(left + 104, top, left + 105, top + panelH, 0x66FFFFFF);
        ctx.drawText(textRenderer, "Roster (" + data.roster.size() + "/" + CharacterRegistry.count() + ")",
                left + 8, top + 7, 0xFFFFD966, true);

        List<String> owned = filteredRoster(data);
        int totalPages = Math.max(1, (owned.size() + 7) / 8);
        String pageStr = (rosterPage + 1) + "/" + totalPages;
        ctx.drawText(textRenderer, pageStr, left + 54 - textRenderer.getWidth(pageStr) / 2, top + panelH - 18, 0xFFCCCCCC, false);

        int contentX = left + 108;
        int bodyY = top + 30;

        switch (activeTab) {
            case OVERVIEW -> renderOverview(ctx, contentX, bodyY, data, ci, def, stats);
            case WEAPONS -> renderWeapons(ctx, contentX, bodyY, data, ci, def);
            case ARTIFACTS -> renderArtifacts(ctx, contentX, bodyY, data, ci, stats);
            case TALENTS -> renderTalents(ctx, contentX, bodyY, data, ci, def);
            case CONSTELLATIONS -> renderConstellations(ctx, contentX, bodyY, ci, def);
        }

        // Renders buttons cleanly ON TOP of our panel (renderBackground is a no-op so zero blur!)
        // Renders buttons cleanly ON TOP of our panel (renderBackground is a no-op so zero blur!)
        super.render(ctx, mouseX, mouseY, delta);
    }

    private void renderOverview(DrawContext ctx, int x, int y, PlayerGenshinData data,
                                CharacterInstance ci, CharacterDef def, ComputedStats stats) {
        Identifier portrait = CharacterSkinManager.getPortraitForCharacter(ci.characterId);
        ctx.drawTexture(portrait, x, y, 0, 0, 32, 32, 32, 32);
        ctx.drawBorder(x - 1, y - 1, 34, 34, def.element().argbColor());

        ctx.drawText(textRenderer, def.displayName() + " (" + def.rarity() + "★)", x + 38, y + 2, def.element().rgbColor(), true);
        ctx.drawText(textRenderer, def.region() + " · " + def.element().displayName() + " · " + def.weaponType().displayName() + " · C" + ci.constellation,
                x + 38, y + 13, 0xFFCCCCCC, false);
        ctx.drawText(textRenderer, "Lv." + ci.level + "/" + ci.maxLevelForAscension() + " (Asc " + ci.ascension + ") · " + def.role().label(),
                x + 38, y + 24, 0xFFFFE088, false);

        int sy = y + 40;
        ctx.drawText(textRenderer, String.format("Max HP: %.1f (%.1f hearts)", stats.maxHp(), stats.maxHp() / 2.0), x, sy, 0xFF99FF99, false);
        ctx.drawText(textRenderer, String.format("ATK: %.1f   DEF: %.1f  (Scales: %s)", stats.totalAtk(), stats.totalDef(), def.scalingStat().name()), x, sy + 12, 0xFFFFCC88, false);
        ctx.drawText(textRenderer, String.format("CRIT Rate: %.1f%%   CRIT DMG: %.1f%%", stats.critRate() * 100, stats.critDmg() * 100), x, sy + 24, 0xFFFF9999, false);
        ctx.drawText(textRenderer, String.format("EM: %.0f   ER: %.1f%%", stats.em(), stats.er() * 100), x, sy + 36, 0xFF88DDFF, false);
        double elDmg = stats.elementDmgBonus().getOrDefault(def.element(), 0.0);
        ctx.drawText(textRenderer, String.format("%s DMG: %.1f%%   Heal Bonus: %.1f%%",
                def.element().displayName(), elDmg * 100, stats.healingBonus() * 100), x, sy + 48, def.element().rgbColor(), false);

        int gems = data.elementalGems.getOrDefault(def.element(), 0);
        long goldMora = (this.client != null && this.client.player != null)
                ? com.genshincraft.economy.GoldMoraEconomy.getTotalMora(this.client.player.getInventory()) : 0L;
        net.minecraft.item.Item mDrop = com.genshincraft.economy.MinecraftProgressionMaterials.monsterDropFor(def.element());
        String mDropName = com.genshincraft.economy.MinecraftProgressionMaterials.monsterDropNameFor(def.element());
        int mDropCount = (this.client != null && this.client.player != null)
                ? com.genshincraft.network.GenshinServerHandler.countItem(this.client.player.getInventory(), mDrop) : 0;
        ctx.drawText(textRenderer, "EXP: " + data.characterExpPool + " | Gems: " + gems + " | Mora: " + com.genshincraft.economy.GoldMoraEconomy.formatMora(goldMora),
                x, sy + 68, 0xFFFFE066, false);
        ctx.drawText(textRenderer, "Books: " + data.talentBooks + " | Crowns: " + data.crowns + " | " + mDropName + ": " + mDropCount,
                x, sy + 80, 0xFFBBBBFF, false);

        String resLine = stats.activeResonances().isEmpty() ? "Resonance: None" : "Resonance: " + String.join(", ", stats.activeResonances());
        ctx.drawText(textRenderer, trim(resLine, 52), x, sy + 96, 0xFFFFD966, false);
    }

    private void renderWeapons(DrawContext ctx, int x, int y, PlayerGenshinData data, CharacterInstance ci, CharacterDef def) {
        WeaponInstance eq = ci.equippedWeaponUuid == null ? null : data.weapons.get(ci.equippedWeaponUuid);
        if (eq != null) {
            WeaponDef wDef = eq.def();
            int rarCol = wDef.rarity() == 5 ? 0xFFFFD740 : (wDef.rarity() == 4 ? 0xFFC074FF : 0xFF55BBFF);
            ctx.drawTexture(CharacterSkinManager.getWeaponIcon(wDef.id()), x, y + 1, 0, 0, 34, 34, 34, 34);
            ctx.drawBorder(x - 1, y, 36, 36, rarCol);

            ctx.drawText(textRenderer, trim(wDef.displayName() + " (" + wDef.rarity() + "★)", 26), x + 39, y + 2, rarCol & 0xFFFFFF, true);
            ctx.drawText(textRenderer, String.format("Lv.%d/%d R%d ATK+%.1f",
                    eq.level, eq.maxLevelForAscension(), eq.refinement,
                    wDef.baseAtkAt(eq.level, eq.ascension)), x + 39, y + 14, 0xFFCCEEFF, false);
            ctx.drawText(textRenderer, trim(wDef.secondaryStat().label() + " " + wDef.secondaryStat().formatValue(wDef.secondaryAt(eq.level))
                    + " · " + wDef.passiveDesc(), 44), x + 39, y + 26, 0xFFAAAAAA, false);
        } else {
            ctx.drawText(textRenderer, "No weapon equipped!", x, y + 8, 0xFFFF7777, true);
        }
        int glowCount = (this.client != null && this.client.player != null)
                ? com.genshincraft.network.GenshinServerHandler.countItem(this.client.player.getInventory(), net.minecraft.item.Items.GLOWSTONE_DUST) : 0;
        int amCount = (this.client != null && this.client.player != null)
                ? com.genshincraft.network.GenshinServerHandler.countItem(this.client.player.getInventory(), net.minecraft.item.Items.AMETHYST_SHARD) : 0;
        ctx.drawText(textRenderer, "Compatible " + def.weaponType().displayName() + "s (Glow:" + glowCount + " | Ameth:" + amCount + "):", x, y + 42, 0xFFFFD966, false);

        // Real Weapon PNG icons beside each visible compatible weapon row!
        List<WeaponInstance> compatible = new ArrayList<>();
        for (WeaponInstance w : data.weapons.values()) {
            if (w.def().weaponType() == def.weaponType()) compatible.add(w);
        }
        int maxShow = Math.min(5, compatible.size());
        int start = Math.max(0, Math.min(listScroll, Math.max(0, compatible.size() - 5)));
        int rowY = y + 54;
        for (int i = 0; i < maxShow; i++) {
            WeaponInstance w = compatible.get(start + i);
            ctx.drawTexture(CharacterSkinManager.getWeaponIcon(w.weaponId), x, rowY + i * 21 + 1, 0, 0, 17, 17, 17, 17);
        }
    }

    private void renderArtifacts(DrawContext ctx, int x, int y, PlayerGenshinData data, CharacterInstance ci, ComputedStats stats) {
        // 5 Equipped Artifact Slots with real Genshin Artifact PNG icons!
        for (int s = 0; s < 5; s++) {
            ArtifactSlot slot = ArtifactSlot.byIndex(s);
            UUID id = ci.equippedArtifactUuids[s];
            ArtifactInstance art = id == null ? null : data.artifacts.get(id);
            int rowY = y + 5 + s * 22;
            if (art != null) {
                Identifier icon = CharacterSkinManager.getArtifactIcon(art.set);
                ctx.drawTexture(icon, x, rowY, 0, 0, 18, 18, 18, 18);
                if (selectedEnhanceSlot == s) {
                    ctx.drawBorder(x - 1, rowY - 1, 20, 20, 0xFFFFD740);
                }
                String line = art.rarity + "★ +" + art.level + " " + trim(art.mainStat.label(), 8);
                ctx.drawText(textRenderer, line, x + 21, rowY + 1, art.set.color() & 0xFFFFFF, false);
                StringBuilder sub = new StringBuilder();
                for (Map.Entry<StatType, Double> e : art.substats.entrySet()) {
                    if (!sub.isEmpty()) sub.append(" ");
                    sub.append(e.getKey().label().substring(0, Math.min(4, e.getKey().label().length())))
                            .append("+").append(e.getKey().formatValue(e.getValue()));
                }
                ctx.drawText(textRenderer, trim(sub.toString(), 17), x + 21, rowY + 10, 0xFF99AABB, false);
            } else {
                ctx.fill(x, rowY, x + 18, rowY + 18, 0x55222634);
                ctx.drawText(textRenderer, slot.name() + ": [Empty]", x + 21, rowY + 4, 0xFF666677, false);
            }
        }

        // Real Artifact PNG icons beside each visible bag artifact row!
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
            ctx.drawTexture(icon, x + 155, y + 5 + i * 21, 0, 0, 17, 17, 17, 17);
        }

        // Strongbox preview icon
        ArtifactSet[] sets = ArtifactSet.values();
        ArtifactSet sbSet = sets[strongboxSetIdx % sets.length];
        ctx.drawTexture(CharacterSkinManager.getArtifactIcon(sbSet), x + 193, y + 135, 0, 0, 16, 16, 16, 16);

        int redCount = (this.client != null && this.client.player != null)
                ? com.genshincraft.network.GenshinServerHandler.countItem(this.client.player.getInventory(), net.minecraft.item.Items.REDSTONE) : 0;
        int amCount = (this.client != null && this.client.player != null)
                ? com.genshincraft.network.GenshinServerHandler.countItem(this.client.player.getInventory(), net.minecraft.item.Items.AMETHYST_SHARD) : 0;
        String setsTxt = "2pc:" + stats.activeTwoPieceSets().size() + " 4pc:" + stats.activeFourPieceSets().size()
                + " | Bag:" + data.artifacts.size() + " | Red:" + redCount + " Ameth:" + amCount;
        ctx.drawText(textRenderer, trim(setsTxt, 52), x, y + 154, 0xFFFFD966, false);
    }

    private void renderTalents(DrawContext ctx, int x, int y, PlayerGenshinData data, CharacterInstance ci, CharacterDef def) {
        ctx.drawText(textRenderer, "Normal Attack  Lv." + ci.normalTalent, x, y + 8, 0xFFFFFFFF, true);
        ctx.drawText(textRenderer, "Skill: " + def.skillName() + "  Lv." + ci.effectiveSkillTalent(), x, y + 34, def.element().rgbColor(), true);
        ctx.drawText(textRenderer, trim(def.skillDesc(), 48), x, y + 44, 0xFFAAAAAA, false);
        ctx.drawText(textRenderer, "Burst: " + def.burstName() + "  Lv." + ci.effectiveBurstTalent(), x, y + 60, 0xFFFFD740, true);
        ctx.drawText(textRenderer, trim(def.burstDesc(), 48), x, y + 70, 0xFFAAAAAA, false);

        int a1Col = ci.hasA1Passive() ? 0xFF88FF99 : 0xFF777788;
        int a4Col = ci.hasA4Passive() ? 0xFF88FF99 : 0xFF777788;
        ctx.drawText(textRenderer, "A1 [" + (ci.hasA1Passive() ? "ACTIVE" : "Asc 1") + "] " + def.a1Name(), x, y + 92, a1Col, true);
        ctx.drawText(textRenderer, trim(def.a1Desc(), 52), x, y + 103, 0xFFCCCCCC, false);
        ctx.drawText(textRenderer, "A4 [" + (ci.hasA4Passive() ? "ACTIVE" : "Asc 4") + "] " + def.a4Name(), x, y + 118, a4Col, true);
        ctx.drawText(textRenderer, trim(def.a4Desc(), 52), x, y + 129, 0xFFCCCCCC, false);
        net.minecraft.item.Item tDrop = com.genshincraft.economy.MinecraftProgressionMaterials.monsterDropFor(def.element());
        String tDropName = com.genshincraft.economy.MinecraftProgressionMaterials.monsterDropNameFor(def.element());
        int tDropCnt = (this.client != null && this.client.player != null)
                ? com.genshincraft.network.GenshinServerHandler.countItem(this.client.player.getInventory(), tDrop) : 0;
        ctx.drawText(textRenderer, "Books: " + data.talentBooks + " | Crowns: " + data.crowns + " | " + tDropName + ": " + tDropCnt, x, y + 146, 0xFFFFD966, false);
    }

    private void renderConstellations(DrawContext ctx, int x, int y, CharacterInstance ci, CharacterDef def) {
        ctx.drawText(textRenderer, def.displayName() + " Constellations (C" + ci.constellation + "/6)", x, y + 2, 0xFFFFD740, true);
        for (int i = 0; i < 6; i++) {
            boolean unlocked = ci.constellation > i;
            int ry = y + 18 + i * 24;
            int col = unlocked ? 0xFFFFE066 : 0xFF777788;
            ctx.drawText(textRenderer, "C" + (i + 1) + " [" + (unlocked ? "★" : "Locked") + "] " + def.constellationNames()[i], x, ry, col, true);
            ctx.drawText(textRenderer, trim(def.constellationDescs()[i], 52), x + 8, ry + 10, unlocked ? 0xFFDDEEFF : 0xFF666677, false);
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
    public boolean shouldPause() {
        return false;
    }
}
