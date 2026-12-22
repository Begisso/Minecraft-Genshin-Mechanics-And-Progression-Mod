package com.genshincraft.client.hud;

import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.character.HoldAttackAndSprintRules;
import com.genshincraft.character.SkillKitRules;
import com.genshincraft.client.ClientGenshinState;
import com.genshincraft.client.GenshinCraftClient;
import com.genshincraft.client.skin.CharacterSkinManager;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.economy.GoldMoraEconomy;
import com.genshincraft.element.Element;
import com.genshincraft.network.GenshinServerHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * Renders the Genshin Impact HUD overlay on Minecraft 26.4.1:
 * - Right side: 4-slot Party roster (official portraits, live HP bars, Burst Ready badge)
 * - Bottom-right: Active character Skill [R] & Burst [G] widgets with official Genshin talent icons!
 * - Center-bottom: Active Elemental Shield bar
 * - Top-right: Keybind hints + Gold Mora & vanilla Copper Nuggets count!
 */
public final class GenshinHudRenderer {
    private GenshinHudRenderer() {}

    public static void render(GuiGraphicsExtractor g) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.gui.hud.isHidden()) return;

        PlayerGenshinData data = ClientGenshinState.playerData;
        if (data == null) return;

        Font font = client.font;
        int w = g.guiWidth();
        int h = g.guiHeight();

        // === 1. RIGHT-SIDE 4-CHARACTER PARTY SIDEBAR ===
        int cardW = 114;
        int cardH = 26;
        int startX = w - cardW - 6;
        int startY = h / 2 - 58;

        if (data.combatSwapLockTicks > 0 && !client.player.isCreative()) {
            String lockTxt = "⚔ Team/Gear Lock: " + String.format("%.1fs", data.combatSwapLockTicks / 20.0);
            int lw = font.width(lockTxt) + 8;
            int lx = startX + cardW - lw;
            int ly = startY - 14;
            g.fill(lx, ly, lx + lw, ly + 11, 0xCC3A1210);
            g.outline(lx, ly, lw, 11, 0xFFFF6644);
            g.text(font, lockTxt, lx + 4, ly + 2, 0xFFFF9977, true);
        }

        for (int i = 0; i < 4; i++) {
            CharacterInstance ci = data.getPartyCharacter(i);
            if (ci == null) continue;
            CharacterDef def = ci.def();
            ComputedStats stats = data.computeStats(ci);
            boolean active = (i == data.activePartyIndex);
            int y = startY + i * (cardH + 4);

            int bgColor = active ? 0xCC222633 : 0x9912151E;
            int borderColor = ci.ko ? 0xFF883333 : (active ? def.element().argbColor() : 0x66556078);

            g.fill(startX, y, startX + cardW, y + cardH, bgColor);
            g.fill(startX, y, startX + 3, y + cardH, borderColor);
            if (active) {
                g.outline(startX, y, cardW, cardH, borderColor);
            }

            Identifier portrait = CharacterSkinManager.getPortraitForCharacter(ci.characterId);
            g.blit(GuiPipeline.TEXTURED, portrait, startX + 5, y + 3, 0f, 0f, 20, 20, 20, 20);

            String keyLabel = "[" + (i + 1) + "]";
            g.text(font, keyLabel, startX - 18, y + 8, active ? 0xFFFFD966 : 0xFFCCCCCC, true);

            String nameStr = font.width(def.displayName()) <= 64
                    ? def.displayName()
                    : font.plainSubstrByWidth(def.displayName(), 60) + ".";
            int nameColor = ci.ko ? 0xFF995555 : (active ? 0xFFFFFFFF : 0xFFD0D8E8);
            g.text(font, nameStr, startX + 28, y + 3, nameColor, true);

            int barX = startX + 28;
            int barY = y + 15;
            int barW = 64;
            int barH = 5;
            float maxHp = Math.max(1f, (float) stats.maxHp());
            float hp = ci.ko ? 0f : (active ? client.player.getHealth() : ci.currentHp);
            float ratio = Math.max(0f, Math.min(1f, hp / maxHp));
            g.fill(barX, barY, barX + barW, barY + barH, 0xFF22222A);
            int hpColor = ratio > 0.5f ? 0xFF66E070 : (ratio > 0.25f ? 0xFFFFCC44 : 0xFFFF4D4D);
            g.fill(barX, barY, barX + (int) (barW * ratio), barY + barH, hpColor);

            boolean burstReady = !ci.ko && ci.currentEnergy >= def.burstEnergyCost();
            int bX = startX + cardW - 18;
            int bY = y + 5;
            int burstBg = burstReady ? def.element().argbColor() : 0x66222836;
            g.fill(bX, bY, bX + 14, bY + 14, burstBg);
            g.outline(bX, bY, 14, 14, burstReady ? 0xFFFFFFFF : 0x888899AA);
            Identifier miniBurst = CharacterSkinManager.getTalentIcon(ci.characterId, "burst");
            if (burstReady && miniBurst != null) {
                g.blit(GuiPipeline.TEXTURED, miniBurst, bX + 1, bY + 1, 0f, 0f, 12, 12, 12, 12);
            } else {
                String burstKeyShort = GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_BURST, "G");
                String bIcon = ci.ko ? "X" : (burstReady ? burstKeyShort : String.valueOf((int) ((ci.currentEnergy / def.burstEnergyCost()) * 9)));
                g.text(font, bIcon, bX + (14 - font.width(bIcon)) / 2, bY + 3, burstReady ? 0xFF111111 : 0xFFCCCCCC, false);
            }
        }

        // Barbara C6 off-field auto-revive status badge directly beneath the 4 party cards
        if (data.hasOffFieldC6Barbara()) {
            boolean ready = data.barbaraC6CooldownTicks <= 0;
            int totalSec = (data.barbaraC6CooldownTicks + 19) / 20;
            String c6Txt = ready
                    ? "✦ Barbara C6 Ready"
                    : String.format("Barbara C6: %dm %02ds", totalSec / 60, totalSec % 60);
            int bw = font.width(c6Txt) + 8;
            int bx = startX + cardW - bw;
            int by = startY + 4 * (cardH + 4) + 2;
            g.fill(bx, by, bx + bw, by + 11, ready ? 0xCC102B3A : 0xAA181C26);
            g.outline(bx, by, bw, 11, ready ? 0xFF55CCFF : 0xFF667788);
            g.text(font, c6Txt, bx + 4, by + 2, ready ? 0xFF88EEFF : 0xFFAAB8C8, true);
        }

        // === 2. BOTTOM-RIGHT SKILL [R] & BURST [G] WIDGETS WITH OFFICIAL TALENT ICONS ===
        CharacterInstance active = data.getActiveCharacter();
        if (active != null) {
            CharacterDef def = active.def();
            Element el = def.element();
            String skillKey = GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_SKILL, "R");
            String burstKey = GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_BURST, "G");

            int boxSize = 30;
            int burstX = w - boxSize - 10;
            int skillX = burstX - boxSize - 8;
            int boxY = h - boxSize - 16;

            // Elemental Skill box [R] (supports Multi-Charge & Multi-Step Recast indicators!)
            int maxCharges = SkillKitRules.maxSkillCharges(active.characterId, active.constellation);
            boolean inRecast = active.skillRecastStep > 0 && active.skillRecastWindowTicks > 0;
            boolean skillReady = inRecast || (maxCharges > 1 ? active.skillCharges > 0 : active.skillCooldownTicks <= 0);
            g.fill(skillX, boxY, skillX + boxSize, boxY + boxSize, skillReady ? 0xCC1E2638 : 0xCC10131C);
            Identifier skillIcon = CharacterSkinManager.getTalentIcon(active.characterId, "skill");
            if (skillIcon != null) {
                g.blit(GuiPipeline.TEXTURED, skillIcon, skillX + 3, boxY + 3, 0f, 0f, 24, 24, 24, 24);
                if (!skillReady) {
                    g.fill(skillX + 1, boxY + 1, skillX + boxSize - 1, boxY + boxSize - 1, 0xAA0C1018);
                }
            }
            g.outline(skillX, boxY, boxSize, boxSize, inRecast ? 0xFFFFE066 : (skillReady ? el.argbColor() : 0xFF555566));
            if (!skillReady || skillIcon == null) {
                String skillCenter = skillReady ? skillKey : String.format("%.1f", active.skillCooldownTicks / 20.0);
                g.text(font, skillCenter, skillX + (boxSize - font.width(skillCenter)) / 2, boxY + 11,
                        skillReady ? el.argbColor() : 0xFFFF8866, true);
            }
            if (inRecast) {
                int maxSteps = SkillKitRules.maxRecastSteps(active.characterId);
                String stepBadge = active.skillRecastStep + "/" + maxSteps;
                g.fill(skillX - 2, boxY - 10, skillX + font.width(stepBadge) + 4, boxY - 1, 0xCC102230);
                g.text(font, stepBadge, skillX + 1, boxY - 9, 0xFF88EEFF, true);
            } else if (maxCharges > 1) {
                String chgBadge = "×" + active.skillCharges;
                g.fill(skillX + boxSize - font.width(chgBadge) - 3, boxY - 1, skillX + boxSize + 1, boxY + 8, 0xDD121822);
                g.text(font, chgBadge, skillX + boxSize - font.width(chgBadge) - 1, boxY, 0xFFFFE066, true);
            }
            String skillLbl = SkillKitRules.hasDistinctHoldSkill(active.characterId) ? (skillKey + "/H") : skillKey;
            g.text(font, skillLbl, skillX + (boxSize - font.width(skillLbl)) / 2, boxY + boxSize + 2, 0xFFCCCCCC, true);

            // Elemental Burst box [G]
            float energyRatio = Math.min(1f, active.currentEnergy / Math.max(1f, def.burstEnergyCost()));
            boolean burstReady = active.burstCooldownTicks <= 0 && energyRatio >= 1f;
            g.fill(burstX, boxY, burstX + boxSize, boxY + boxSize, 0xCC141824);
            int fillH = (int) (boxSize * energyRatio);
            int fillCol = (el.rgbColor() & 0xFFFFFF) | (burstReady ? 0xCC000000 : 0x66000000);
            g.fill(burstX, boxY + boxSize - fillH, burstX + boxSize, boxY + boxSize, fillCol);
            Identifier burstIcon = CharacterSkinManager.getTalentIcon(active.characterId, "burst");
            if (burstIcon != null) {
                g.blit(GuiPipeline.TEXTURED, burstIcon, burstX + 3, boxY + 3, 0f, 0f, 24, 24, 24, 24);
                if (!burstReady) {
                    g.fill(burstX + 1, boxY + 1, burstX + boxSize - 1, boxY + boxSize - 1, 0x880C1018);
                }
            }
            g.outline(burstX, boxY, boxSize, boxSize, burstReady ? 0xFFFFE066 : 0xFF667088);

            if (!burstReady || burstIcon == null) {
                String burstCenter = active.burstCooldownTicks > 0
                        ? String.format("%.1f", active.burstCooldownTicks / 20.0)
                        : (burstReady ? "★" + burstKey + "★" : (int) (energyRatio * 100) + "%");
                g.text(font, burstCenter, burstX + (boxSize - font.width(burstCenter)) / 2, boxY + 11,
                        burstReady ? 0xFFFFFFFF : 0xFFE0E0E0, true);
            }
            g.text(font, burstKey, burstX + (boxSize - font.width(burstKey)) / 2, boxY + boxSize + 2, 0xFFFFD966, true);

            if (active.infusionTicks > 0) {
                String infText = "★ " + el.displayName() + " Infusion (" + String.format("%.1fs", active.infusionTicks / 20.0) + ")";
                g.text(font, infText, w - font.width(infText) - 10, boxY - 12, el.argbColor(), true);
            }

            // Authentic Nod-Krai Lunar-Bloom Verdant Dew (3 Crescent Moons), Lauma Pale Hymn,
            // Zibai Phase Shift Radiance (0..100), Columbina Gravity (0..60), & Moondrift Harmony (0..3)!
            int extraHudY = boxY - (active.infusionTicks > 0 ? 26 : 14);
            if (data.hasLunarBloomEnabler() || data.verdantDewStacks > 0 || data.laumaPaleHymnStacks > 0) {
                int moonBoxW = 54;
                int mx = w - moonBoxW - 10;
                g.fill(mx - 3, extraHudY - 2, mx + moonBoxW + 2, extraHudY + 12, 0xBB0B1A1F);
                g.outline(mx - 3, extraHudY - 2, moonBoxW + 5, 14, data.verdantDewStacks > 0 ? 0xFF68FFCE : 0xFF3E5A62);
                for (int d = 0; d < 3; d++) {
                    boolean lit = d < data.verdantDewStacks;
                    int col = lit ? 0xFF7CFFE0 : 0xFF425860;
                    g.text(font, lit ? "☽" : "☾", mx + 3 + d * 17, extraHudY + 1, col, true);
                }
                if (data.laumaPaleHymnStacks > 0 && data.laumaPaleHymnTicks > 0) {
                    String hymnTxt = "✦ Pale Hymn ×" + data.laumaPaleHymnStacks;
                    int hw = font.width(hymnTxt) + 8;
                    int hx2 = mx - hw - 6;
                    g.fill(hx2, extraHudY - 2, hx2 + hw, extraHudY + 12, 0xCC0D2420);
                    g.outline(hx2, extraHudY - 2, hw, 14, 0xFF72FFBE);
                    g.text(font, hymnTxt, hx2 + 4, extraHudY + 1, 0xFF98FFE0, true);
                }
                extraHudY -= 17;
            }

            // Zibai Lunar Phase Shift Radiance Bar (0..100; glows golden-cyan at >=70 for [R] Spirit Steed's Stride!)
            if ("zibai".equals(active.characterId) && data.zibaiPhaseTicks > 0) {
                boolean readyStride = data.zibaiRadiance >= 70f;
                int barW = 104;
                int bx = w - barW - 10;
                g.fill(bx - 2, extraHudY - 12, bx + barW + 2, extraHudY + 8, 0xCC1B170C);
                g.outline(bx - 2, extraHudY - 12, barW + 4, 20, readyStride ? 0xFF88FFE0 : 0xFFFFD866);
                String lbl = readyStride
                        ? "★ [" + skillKey + "] Spirit Steed! " + (int) data.zibaiRadiance
                        : "Radiance " + (int) data.zibaiRadiance + "/100";
                g.text(font, lbl, bx + 2, extraHudY - 10, readyStride ? 0xFF98FFEE : 0xFFFFE488, true);
                g.fill(bx, extraHudY, bx + barW, extraHudY + 5, 0xFF28241C);
                int fillW = (int) (barW * Math.min(1f, data.zibaiRadiance / 100f));
                g.fill(bx, extraHudY, bx + fillW, extraHudY + 5, readyStride ? 0xFF7CFFDD : 0xFFFFD458);
                // 70-Radiance threshold tick mark
                int markX = bx + (int) (barW * 0.70f);
                g.fill(markX, extraHudY - 1, markX + 1, extraHudY + 6, 0xFFFFFFFF);
                extraHudY -= 23;
            }

            // Columbina Gravity Bar (0..60) while Gravity Ripple is active!
            if (data.columbinaRippleTicks > 0 && data.isInParty("columbina")) {
                int barW = 96;
                int bx = w - barW - 10;
                int domCol = data.columbinaDominantLunar == 1 ? 0xFFD2A6FF
                        : (data.columbinaDominantLunar == 2 ? 0xFFFFE488 : 0xFF7CFFE0);
                g.fill(bx - 2, extraHudY - 11, bx + barW + 2, extraHudY + 7, 0xCC0D1828);
                g.outline(bx - 2, extraHudY - 11, barW + 4, 18, domCol);
                String gLbl = "☽ Gravity " + (int) data.columbinaGravity + "/60";
                g.text(font, gLbl, bx + 2, extraHudY - 9, domCol, true);
                g.fill(bx, extraHudY, bx + barW, extraHudY + 4, 0xFF1D2434);
                int fillW = (int) (barW * Math.min(1f, data.columbinaGravity / 60f));
                g.fill(bx, extraHudY, bx + fillW, extraHudY + 4, domCol);
                extraHudY -= 21;
            }

            // Lunar-Crystallize 3 Moondrift Statues Resonance Counter!
            if (data.moondriftTicks > 0) {
                int filled = Math.min(3, data.moondriftTriggerCount);
                String mdTxt = "◆ Moondrift " + "✦".repeat(filled) + "✧".repeat(3 - filled)
                        + " (" + String.format("%.1fs", data.moondriftTicks / 20.0) + ")";
                int mw = font.width(mdTxt) + 8;
                int mx = w - mw - 10;
                g.fill(mx, extraHudY - 2, mx + mw, extraHudY + 10, 0xCC221B0D);
                g.outline(mx, extraHudY - 2, mw, 12, 0xFFFFDC66);
                g.text(font, mdTxt, mx + 4, extraHudY, 0xFFFFEA99, true);
                extraHudY -= 15;
            }

            // Dynamic gcsim Character Gauge Bar (Bond of Life, Nightsoul, Fighting Spirit, Shrapnel, Mirrors, Resolve, Subtlety, Fanfare!)
            if (data.gcsim.hudGaugeLabel != null && !data.gcsim.hudGaugeLabel.isEmpty() && data.gcsim.hudGaugeValue > 0f) {
                int barW = 104;
                int bx = w - barW - 10;
                int rgb = data.gcsim.hudGaugeRgb & 0xFFFFFF;
                int col = 0xFF000000 | rgb;
                g.fill(bx - 2, extraHudY - 12, bx + barW + 2, extraHudY + 7, 0xCC101420);
                g.outline(bx - 2, extraHudY - 12, barW + 4, 19, col);
                String gLbl = data.gcsim.hudGaugeLabel + " " + (int) Math.ceil(data.gcsim.hudGaugeValue) + "/" + (int) data.gcsim.hudGaugeMax;
                g.text(font, gLbl, bx + 2, extraHudY - 10, col, true);
                g.fill(bx, extraHudY, bx + barW, extraHudY + 4, 0xFF1D2230);
                int fillW = (int) (barW * Math.min(1f, data.gcsim.hudGaugeValue / Math.max(1f, data.gcsim.hudGaugeMax)));
                g.fill(bx, extraHudY, bx + fillW, extraHudY + 4, col);
            }
        }

        // === 3. ELEMENTAL SHIELD BAR, PLAYER ELEMENTAL AURAS & ACTIVE STANCE BANNER ===
        boolean hasShieldBar = ClientGenshinState.shieldHp > 0.05f && ClientGenshinState.shieldMaxHp > 0.05f;
        if (hasShieldBar) {
            int sw = 120;
            int sh = 6;
            int sx = (w - sw) / 2;
            int sy = h - 52;
            float ratio = Math.min(1f, ClientGenshinState.shieldHp / ClientGenshinState.shieldMaxHp);
            int col = ClientGenshinState.shieldElement.argbColor();
            g.fill(sx - 1, sy - 1, sx + sw + 1, sy + sh + 1, 0xCC111118);
            g.fill(sx, sy, sx + (int) (sw * ratio), sy + sh, col);
            String label = ClientGenshinState.shieldElement.displayName() + " Shield " + String.format("%.1f", ClientGenshinState.shieldHp);
            g.text(font, label, sx + (sw - font.width(label)) / 2, sy - 10, col, true);
        }

        // Player's own active Elemental Applications (auras, Frozen, Electro-Charged Stun, Burning!)
        ClientGenshinState.EntityAuraSnapshot selfAura = ClientGenshinState.getEntityAura(client.player.getId());
        int auraOffsetY = hasShieldBar ? 68 : 48;
        if (selfAura != null) {
            List<Element> selfIcons = new ArrayList<>(4);
            for (Element el : selfAura.auras()) {
                if (el != Element.PHYSICAL && !selfIcons.contains(el)) selfIcons.add(el);
            }
            if (selfAura.frozen() && !selfIcons.contains(Element.CRYO)) selfIcons.add(Element.CRYO);
            if (selfAura.quickened() && !selfIcons.contains(Element.DENDRO)) selfIcons.add(Element.DENDRO);
            if (selfAura.stunned() && !selfIcons.contains(Element.ELECTRO)) selfIcons.add(Element.ELECTRO);

            if (!selfIcons.isEmpty()) {
                int iconSize = 14;
                int gap = 4;
                int stripW = selfIcons.size() * iconSize + (selfIcons.size() - 1) * gap;
                int ax = (w - stripW) / 2;
                int ay = h - auraOffsetY - 12;
                g.fill(ax - 4, ay - 2, ax + stripW + 4, ay + iconSize + 2, 0xAA0C121D);
                g.outline(ax - 4, ay - 2, stripW + 8, iconSize + 4,
                        selfAura.frozen() ? 0xFF77E8FF : (selfAura.stunned() ? 0xFFCC77FF : selfIcons.get(0).argbColor()));
                for (int i = 0; i < selfIcons.size(); i++) {
                    g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getElementIcon(selfIcons.get(i)),
                            ax + i * (iconSize + gap), ay, 0f, 0f, iconSize, iconSize, iconSize, iconSize);
                }
                if (selfAura.frozen() || selfAura.stunned() || selfAura.burning()) {
                    String statusTxt = selfAura.frozen() ? "❄ FROZEN!" : (selfAura.stunned() ? "⚡ MICROSTUN!" : "🔥 BURNING!");
                    int sCol = selfAura.frozen() ? 0xFF88F0FF : (selfAura.stunned() ? 0xFFD888FF : 0xFFFF8844);
                    g.text(font, statusTxt, (w - font.width(statusTxt)) / 2, ay - 11, sCol, true);
                }
                auraOffsetY += 22;
            }

            // Crisp frost border vignette when local player is Frozen!
            if (selfAura.frozen()) {
                int border = 6;
                int iceCol = 0x5566D8FF;
                g.fill(0, 0, w, border, iceCol);
                g.fill(0, h - border, w, h, iceCol);
                g.fill(0, border, border, h - border, iceCol);
                g.fill(w - border, border, w, h - border, iceCol);
            }
        }

        // Stamina-Food Hunger Conservation & Statue of the Seven KeepInventory Ward badges
        int topRightBadgeY = 19;
        String hudDimId = client.player.level().dimension().identifier().toString();
        int hudMastery = com.genshincraft.progression.TravelerOculiProgression.computeTravelerMasteryPoints(data);
        if (ClientGenshinState.worldStatues != null
                && com.genshincraft.progression.TravelerOculiProgression.findProtectingStatue(
                        hudMastery, ClientGenshinState.worldStatues, hudDimId,
                        client.player.getX(), client.player.getY(), client.player.getZ()) != null) {
            String wardTxt = "✦ Statue Ward (KeepInventory)";
            int ww = font.width(wardTxt) + 8;
            int wx = w - ww - 6;
            g.fill(wx, topRightBadgeY, wx + ww, topRightBadgeY + 11, 0xAA0C222E);
            g.outline(wx, topRightBadgeY, ww, 11, 0xFF66E8FF);
            g.text(font, wardTxt, wx + 4, topRightBadgeY + 2, 0xFF99F4FF, true);
            topRightBadgeY += 13;
        }
        if (data.foodStaminaBuffTicks > 0 && data.foodStaminaReduction > 0.0) {
            int secs = (data.foodStaminaBuffTicks + 19) / 20;
            String stamTxt = String.format("✦ -%.0f%% Hunger Drain (%d:%02d)",
                    data.foodStaminaReduction * 100.0, secs / 60, secs % 60);
            int sw = font.width(stamTxt) + 8;
            int sx = w - sw - 6;
            g.fill(sx, topRightBadgeY, sx + sw, topRightBadgeY + 11, 0xAA1C142B);
            g.outline(sx, topRightBadgeY, sw, 11, 0xFFB896FF);
            g.text(font, stamTxt, sx + 4, topRightBadgeY + 2, 0xFFD8C2FF, true);
        }

        if (active != null && (ClientGenshinState.activeHoldAttackChannel || ClientGenshinState.activeAlternateSprint)) {
            boolean fromHold = ClientGenshinState.activeHoldAttackChannel;
            String stanceTxt = HoldAttackAndSprintRules.hudActiveStateBanner(active.characterId, fromHold);
            if (!stanceTxt.isEmpty()) {
                int elCol = active.def().element().argbColor();
                int bw = font.width(stanceTxt) + 12;
                int bx = (w - bw) / 2;
                int by = h - Math.max(auraOffsetY + 10, hasShieldBar ? 74 : 56);
                g.fill(bx, by, bx + bw, by + 13, 0xCC101824);
                g.outline(bx, by, bw, 13, elCol);
                g.text(font, stanceTxt, bx + 6, by + 3, elCol, true);
            }
        }

        // === 4. COMPACT KEYBIND & GOLD MORA / COPPER NUGGETS HEADER WITH ICONS ===
        long mora = GoldMoraEconomy.getTotalMora(client.player.getInventory());
        int copperNuggets = GenshinServerHandler.countItem(client.player.getInventory(), Items.COPPER_NUGGET);
        String skKey = GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_SKILL, "R");
        String brKey = GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_BURST, "G");
        String keysPart = "[C] Chars  [J] Wish  [" + skKey + "/" + brKey + "] Skills  |";
        String moraPart = GoldMoraEconomy.formatMora(mora);
        String copperPart = String.valueOf(copperNuggets);
        int iconSz = 11;
        int totalW = font.width(keysPart) + 6 + iconSz + 2 + font.width(moraPart) + 7 + iconSz + 2 + font.width(copperPart);
        int hx = w - totalW - 6;
        g.text(font, keysPart, hx, 6, 0xDDEEEEEE, true);
        hx += font.width(keysPart) + 6;
        g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.MORA_ICON, hx, 4, 0f, 0f, iconSz, iconSz, iconSz, iconSz);
        hx += iconSz + 2;
        g.text(font, moraPart, hx, 6, 0xFFFFE066, true);
        hx += font.width(moraPart) + 7;
        g.pose().pushMatrix();
        g.pose().translate(hx, 4);
        float sc = iconSz / 16.0f;
        g.pose().scale(sc, sc);
        g.fakeItem(new ItemStack(Items.COPPER_NUGGET), 0, 0);
        g.pose().popMatrix();
        hx += iconSz + 2;
        g.text(font, copperPart, hx, 6, 0xFFE89A68, true);
        // === 5. NAHIDA / CHARLOTTE CAMERA VIEWFINDER & HOLD-SKILL CHARGE BAR ===
        if (ClientGenshinState.viewfinderActive) {
            boolean isNahida = "nahida".equals(ClientGenshinState.viewfinderCharId);
            int frameCol = isNahida ? 0xEE78F060 : 0xEE70E6FF;
            int tintCol = isNahida ? 0x22205818 : 0x22103850;
            int fw = Math.min(260, w - 80);
            int fh = Math.min(150, h - 70);
            int fx = (w - fw) / 2;
            int fy = (h - fh) / 2;
            int corner = 20;

            g.fill(fx, fy, fx + fw, fy + fh, tintCol);
            // 4 luminous camera corner brackets
            g.fill(fx, fy, fx + corner, fy + 2, frameCol);
            g.fill(fx, fy, fx + 2, fy + corner, frameCol);
            g.fill(fx + fw - corner, fy, fx + fw, fy + 2, frameCol);
            g.fill(fx + fw - 2, fy, fx + fw, fy + corner, frameCol);
            g.fill(fx, fy + fh - 2, fx + corner, fy + fh, frameCol);
            g.fill(fx, fy + fh - corner, fx + 2, fy + fh, frameCol);
            g.fill(fx + fw - corner, fy + fh - 2, fx + fw, fy + fh, frameCol);
            g.fill(fx + fw - 2, fy + fh - corner, fx + fw, fy + fh, frameCol);

            int maxLock = SkillKitRules.viewfinderMaxTargets(ClientGenshinState.viewfinderCharId);
            String title = isNahida
                    ? "✦ All Schemes to Know — Locked: " + ClientGenshinState.viewfinderLockedIds.size() + "/" + maxLock
                    : "✦ Framing — Locked: " + ClientGenshinState.viewfinderLockedIds.size() + "/" + maxLock;
            String sub = "Sweep enemies & flora · Release [" + skKey + "] to Snap!";
            g.text(font, title, (w - font.width(title)) / 2, fy - 14, frameCol, true);
            g.text(font, sub, (w - font.width(sub)) / 2, fy + fh + 6, 0xFFE8FFE0, true);
        } else if (ClientGenshinState.skillHoldActive && ClientGenshinState.skillHoldTicks >= 2 && active != null) {
            float prog = Math.min(1.0f, ClientGenshinState.skillHoldTicks / (float) SkillKitRules.HOLD_THRESHOLD_TICKS);
            int barW = 76;
            int bx = (w - barW) / 2;
            int by = h / 2 + 16;
            int col = prog >= 1.0f ? 0xFFFFE066 : active.def().element().argbColor();
            g.fill(bx - 1, by - 1, bx + barW + 1, by + 5, 0xCC10141E);
            g.fill(bx, by, bx + (int) (barW * prog), by + 4, col);
            String holdTxt = prog >= 1.0f ? "★ HOLD READY!" : "Hold [" + skKey + "]...";
            g.text(font, holdTxt, (w - font.width(holdTxt)) / 2, by + 7, col, true);
        }

        // === 6. LIVE OCULI COMPASS DIRECTIONAL BEACON (top-center!) ===
        String curDimId = client.player.level().dimension().identifier().toString();
        if (ClientGenshinState.hasActiveCompassTarget(curDimId)) {
            double dx = (ClientGenshinState.compassX + 0.5) - client.player.getX();
            double dy = (ClientGenshinState.compassY + 0.5) - client.player.getY();
            double dz = (ClientGenshinState.compassZ + 0.5) - client.player.getZ();
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist < 2.2) {
                ClientGenshinState.compassTargetActive = false;
            } else {
                // Relative bearing to player's look direction (-180..+180 deg, 0 = straight ahead!)
                double targetYaw = Math.toDegrees(Math.atan2(-dx, dz));
                double rel = ((targetYaw - client.player.getYRot()) % 360.0 + 540.0) % 360.0 - 180.0;
                String arrow = rel >= -22.5 && rel < 22.5 ? "↑"
                        : rel >= 22.5 && rel < 67.5 ? "↗"
                        : rel >= 67.5 && rel < 112.5 ? "→"
                        : rel >= 112.5 && rel < 157.5 ? "↘"
                        : rel >= -67.5 && rel < -22.5 ? "↖"
                        : rel >= -112.5 && rel < -67.5 ? "←"
                        : rel >= -157.5 && rel < -112.5 ? "↙" : "↓";
                String elev = dy > 6.0 ? " ▲" : (dy < -6.0 ? " ▼" : "");
                Element cEl = ClientGenshinState.compassElement;
                String ocLabel = com.genshincraft.progression.TravelerOculiProgression.oculusName(cEl)
                        + "  " + arrow + " " + String.format("%.0fm", dist) + elev;
                int pillW = 20 + font.width(ocLabel) + 8;
                int px = (w - pillW) / 2;
                int py = 19;
                g.fill(px, py, px + pillW, py + 16, 0xCC0E1624);
                g.outline(px, py, pillW, 16, cEl.argbColor());
                g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getOculusIcon(cEl),
                        px + 3, py + 1, 0f, 0f, 14, 14, 14, 14);
                g.text(font, ocLabel, px + 20, py + 4, cEl.argbColor(), true);
            }
        }

        // === 7. RICH INLINE-ICON NOTIFICATION TOAST FEED ===
        com.genshincraft.client.ui.InlineIconTextRenderer.renderSystemToasts(g, font);

        // === 8. THIRD-PERSON GENSHIN ELEMENTAL BURST CINEMATIC LETTERBOX ===
        if (ClientGenshinState.isBurstCinematicActive() && !client.options.getCameraType().isFirstPerson()) {
            float p = ClientGenshinState.getBurstCinematicProgress();
            float env = p < 0.16f ? (p / 0.16f) : (p > 0.78f ? Math.max(0f, (1.0f - p) / 0.22f) : 1.0f);
            int barH = Math.max(2, (int) (h * 0.075f * env));
            int alpha = Math.max(0, Math.min(210, (int) (env * 195)));
            int barCol = (alpha << 24);
            g.fill(0, 0, w, barH, barCol);
            g.fill(0, h - barH, w, h, barCol);
            int rimAlpha = Math.max(0, Math.min(180, (int) (env * 165)));
            int rimCol = (rimAlpha << 24) | (ClientGenshinState.burstCinematicColor & 0xFFFFFF);
            g.fill(0, barH, w, barH + 1, rimCol);
            g.fill(0, h - barH - 1, w, h - barH, rimCol);
        }
    }
}
