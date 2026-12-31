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
 * - Top-right: Keybind hints + Gold Mora & vanilla Copper Ingots count!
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

        // === SHOWCASE CINEMATIC MODE: Clean native Minecraft-font title & description cards ===
        var banner = ClientGenshinState.showcaseBanner;
        if (banner != null && banner.active()) {
            renderShowcaseOverlay(g, font, w, h, banner);
            return;
        }

        // === 0. ATMOSPHERIC SKY & AIM OVERLAYS (Lisa Hold E purple storm sky, Keqing Q dark night sky, Weekly Abyssal Moon across all dimensions, Mika Hold E crossbow reticle!) ===
        int activeVanillaBossBars = countActiveVanillaBossBars(client);
        boolean abyssalMoonBannerVisible = ClientGenshinState.abyssalMoonActive && client.level != null
                && com.genshincraft.world.AbyssalMoonManager.isDimensionAffectedByAbyssalMoon(client.level.dimension());
        if (abyssalMoonBannerVisible) {
            g.fill(0, 0, w, h, 0x16240640);
            String moonTxt = "☾ ABYSSAL MOON  ·  10× Rate · 4× HP · 2× DMG · Elite Gear · 2× Tree Guards · 5× Tree Loot · All Realms";
            int mw = font.width(moonTxt) + 12;
            int mx = (w - mw) / 2;
            int my = com.genshincraft.world.StygianDomainManager.computeAbyssalMoonBannerTopY(activeVanillaBossBars);
            g.fill(mx, my, mx + mw, my + 12, 0xCC18082C);
            g.outline(mx, my, mw, 12, 0xFFAE52FF);
            g.text(font, moonTxt, mx + 6, my + 2, 0xFFD898FF, true);
        }
        if (data.lisaHoldAtmosphereTicks > 0) {
            g.fill(0, 0, w, h, 0x44320C55);
            g.fill(0, 0, w, h / 3, 0x38280648);
        }
        if (data.keqingUltDarkSkyTicks > 0) {
            g.fill(0, 0, w, h, 0x62080416);
        }
        CharacterInstance curAimCi = data.getActiveCharacter();
        if (ClientGenshinState.skillHoldActive && ClientGenshinState.skillHoldTicks >= SkillKitRules.HOLD_THRESHOLD_TICKS
                && curAimCi != null && "mika".equals(curAimCi.characterId)) {
            int cx = w / 2, cy = h / 2;
            g.outline(cx - 10, cy - 10, 20, 20, 0xFF88ECFF);
            g.fill(cx - 14, cy, cx - 5, cy + 1, 0xFFCCF8FF);
            g.fill(cx + 6, cy, cx + 15, cy + 1, 0xFFCCF8FF);
            g.fill(cx, cy - 14, cx + 1, cy - 5, 0xFFCCF8FF);
            g.fill(cx, cy + 6, cx + 1, cy + 15, 0xFFCCF8FF);
            String mLbl = "✦ Crossbow Aim (Release [R] to Fire!)";
            g.text(font, mLbl, cx - font.width(mLbl) / 2, cy + 16, 0xFF99F0FF, true);
        }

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

            boolean charShortBurst = ("varesa".equals(ci.characterId) && data.varesaPlungeReadyTicks > 0)
                    || ("flins".equals(ci.characterId) && data.flinsMiniBurstReadyTicks > 0);
            float sidebarBurstCost = charShortBurst ? 30.0f : Math.max(1f, def.burstEnergyCost());
            boolean burstReady = !ci.ko && ci.currentEnergy >= sidebarBurstCost;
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

            // Elemental Skill box [R] (supports Zibai Horse E, Vesna Special E, Multi-Charge & Multi-Step Recast!)
            boolean zibaiSpecialActive = "zibai".equals(active.characterId) && data.zibaiPhaseTicks > 0;
            boolean vesnaSpecialActive = "vesna".equals(active.characterId) && data.vesnaSpecialEReadyTicks > 0;
            int maxCharges = SkillKitRules.maxSkillCharges(active.characterId, active.constellation);
            boolean inRecast = active.skillRecastStep > 0 && active.skillRecastWindowTicks > 0;
            boolean skillReady = zibaiSpecialActive || vesnaSpecialActive || inRecast
                    || (maxCharges > 1 ? active.skillCharges > 0 : active.skillCooldownTicks <= 0);
            g.fill(skillX, boxY, skillX + boxSize, boxY + boxSize, skillReady ? 0xCC1E2638 : 0xCC10131C);
            if (zibaiSpecialActive) {
                // Smooth celadon-gold Radiance fill behind Zibai's Spirit Steed special skill icon (NO cooldown timer!)
                float radRatio = Math.min(1f, data.zibaiRadiance / 70.0f);
                boolean horseReady = data.zibaiRadiance >= 70.0f;
                int zFillH = (int) (boxSize * radRatio);
                g.fill(skillX, boxY + boxSize - zFillH, skillX + boxSize, boxY + boxSize,
                        horseReady ? 0xCC56E8C8 : 0x66D4A848);
                g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.ZIBAI_SPECIAL_SKILL_ICON,
                        skillX + 3, boxY + 3, 0f, 0f, 24, 24, 24, 24);
                g.outline(skillX, boxY, boxSize, boxSize, horseReady ? 0xFF88FFE0 : 0xFFFFD866);
                if (horseReady) {
                    String readyTag = "★";
                    g.fill(skillX + boxSize - 9, boxY - 1, skillX + boxSize + 1, boxY + 8, 0xDD0D2420);
                    g.text(font, readyTag, skillX + boxSize - 7, boxY, 0xFF88FFE0, true);
                }
            } else {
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
            }
            if (inRecast) {
                int maxSteps = SkillKitRules.maxRecastSteps(active.characterId);
                String stepBadge = active.skillRecastStep + "/" + maxSteps;
                g.fill(skillX - 2, boxY - 10, skillX + font.width(stepBadge) + 4, boxY - 1, 0xCC102230);
                g.text(font, stepBadge, skillX + 1, boxY - 9, 0xFF88EEFF, true);
            } else if (vesnaSpecialActive) {
                String spBadge = "★SP";
                g.fill(skillX - 2, boxY - 10, skillX + font.width(spBadge) + 4, boxY - 1, 0xDD0C2832);
                g.text(font, spBadge, skillX + 1, boxY - 9, 0xFF98FFEE, true);
            } else if (!zibaiSpecialActive && maxCharges > 1) {
                String chgBadge = "×" + active.skillCharges;
                g.fill(skillX + boxSize - font.width(chgBadge) - 3, boxY - 1, skillX + boxSize + 1, boxY + 8, 0xDD121822);
                g.text(font, chgBadge, skillX + boxSize - font.width(chgBadge) - 1, boxY, 0xFFFFE066, true);
            }
            String skillLbl = zibaiSpecialActive ? ("★" + skillKey)
                    : (SkillKitRules.hasDistinctHoldSkill(active.characterId) ? (skillKey + "/H") : skillKey);
            g.text(font, skillLbl, skillX + (boxSize - font.width(skillLbl)) / 2, boxY + boxSize + 2,
                    zibaiSpecialActive ? 0xFF88FFE0 : 0xFFCCCCCC, true);

            // Elemental Burst box [G] (Varesa & Flins Short Q activates at 30 Energy & shows READY every time E is pressed!)
            boolean shortBurstMode = ("varesa".equals(active.characterId) && data.varesaPlungeReadyTicks > 0)
                    || ("flins".equals(active.characterId) && data.flinsMiniBurstReadyTicks > 0);
            float effectiveBurstCost = shortBurstMode ? 30.0f : Math.max(1f, def.burstEnergyCost());
            float energyRatio = Math.min(1f, active.currentEnergy / effectiveBurstCost);
            boolean burstReady = (shortBurstMode ? true : active.burstCooldownTicks <= 0) && energyRatio >= 1f;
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
            g.outline(burstX, boxY, boxSize, boxSize,
                    burstReady ? (shortBurstMode ? 0xFFE5B8FF : 0xFFFFE066) : 0xFF667088);

            if (shortBurstMode && burstReady) {
                String miniBadge = "⚡30E";
                int mbw = font.width(miniBadge) + 4;
                g.fill(burstX + (boxSize - mbw) / 2, boxY - 10, burstX + (boxSize + mbw) / 2, boxY - 1, 0xDD241038);
                g.text(font, miniBadge, burstX + (boxSize - font.width(miniBadge)) / 2, boxY - 9, 0xFFF0D4FF, true);
            }
            if (!burstReady || burstIcon == null) {
                String burstCenter = (!shortBurstMode && active.burstCooldownTicks > 0)
                        ? String.format("%.1f", active.burstCooldownTicks / 20.0)
                        : (burstReady ? "★" + burstKey + "★" : (int) (energyRatio * 100) + "%");
                g.text(font, burstCenter, burstX + (boxSize - font.width(burstCenter)) / 2, boxY + 11,
                        burstReady ? 0xFFFFFFFF : 0xFFE0E0E0, true);
            }
            g.text(font, burstKey, burstX + (boxSize - font.width(burstKey)) / 2, boxY + boxSize + 2, 0xFFFFD966, true);

            if (active.infusionTicks > 0) {
                String infText = ("vesna".equals(active.characterId) && data.vesnaStellarInfusionTicks > 0)
                        ? "★ Anemo + Stellar Swirl Infusion (" + String.format("%.1fs", active.infusionTicks / 20.0) + ")"
                        : "★ " + el.displayName() + " Infusion (" + String.format("%.1fs", active.infusionTicks / 20.0) + ")";
                g.text(font, infText, w - font.width(infText) - 10, boxY - 12,
                        ("vesna".equals(active.characterId) && data.vesnaStellarInfusionTicks > 0) ? 0xFF98FFEE : el.argbColor(), true);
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

            // Zibai Lunar Phase Shift Radiance Bar (70/100 unlocks manual Horse E!)
            if ("zibai".equals(active.characterId) && (data.zibaiPhaseTicks > 0 || data.zibaiRadiance > 0f)) {
                boolean readyStride = data.zibaiRadiance >= 70f;
                int barW = 104;
                int bx = w - barW - 10;
                g.fill(bx - 2, extraHudY - 12, bx + barW + 2, extraHudY + 8, 0xCC1B170C);
                g.outline(bx - 2, extraHudY - 12, barW + 4, 20, readyStride ? 0xFF88FFE0 : 0xFFFFD866);
                String lbl = readyStride
                        ? "★ [" + skillKey + "] Horse E! " + (int) data.zibaiRadiance
                        : "Radiance " + (int) data.zibaiRadiance + "/100";
                g.text(font, lbl, bx + 2, extraHudY - 10, readyStride ? 0xFF98FFEE : 0xFFFFE488, true);
                g.fill(bx, extraHudY, bx + barW, extraHudY + 5, 0xFF28241C);
                int fillW = (int) (barW * Math.min(1f, data.zibaiRadiance / 100f));
                g.fill(bx, extraHudY, bx + fillW, extraHudY + 5, readyStride ? 0xFF7CFFDD : 0xFFFFD458);
                int markX = bx + (int) (barW * 0.70f);
                g.fill(markX, extraHudY - 1, markX + 1, extraHudY + 6, 0xFFFFFFFF);
                extraHudY -= 23;
            }

            // Mualani Sharky Surfboard Wave Momentum counter (0/3 .. 3/3 unlocks Sharky's Surging Bite!)
            if ("mualani".equals(active.characterId) && data.mualaniSurfTicks > 0) {
                boolean biteReady = data.mualaniWaveStacks >= 3;
                String waveTxt = biteReady
                        ? "🦈 BITE READY! [LMB] (3/3)"
                        : "🏄 Wave Stacks: " + "●".repeat(Math.max(0, data.mualaniWaveStacks))
                                + "○".repeat(Math.max(0, 3 - data.mualaniWaveStacks))
                                + " (" + data.mualaniWaveStacks + "/3)";
                int ww = font.width(waveTxt) + 8;
                int wx2 = w - ww - 10;
                g.fill(wx2, extraHudY - 2, wx2 + ww, extraHudY + 12, biteReady ? 0xCC0D2E36 : 0xCC0D1C26);
                g.outline(wx2, extraHudY - 2, ww, 14, biteReady ? 0xFF7CFFEE : 0xFF3CC8FF);
                g.text(font, waveTxt, wx2 + 4, extraHudY + 1, biteReady ? 0xFF98FFEE : 0xFF8CE6FF, true);
                extraHudY -= 17;
            }

            // Varesa Enhanced Manual Plunge prompt after E airborne launch!
            if ("varesa".equals(active.characterId) && data.varesaEnhancedPlungeTicks > 0) {
                String epTxt = "⚡ Enhanced Plunge Ready! [LMB] mid-air";
                int ew = font.width(epTxt) + 8;
                int ex = w - ew - 10;
                g.fill(ex, extraHudY - 2, ex + ew, extraHudY + 10, 0xCC1E102C);
                g.outline(ex, extraHudY - 2, ew, 12, 0xFFFF98EE);
                g.text(font, epTxt, ex + 4, extraHudY, 0xFFFFCCFF, true);
                extraHudY -= 15;
            }

            // Varesa / Flins 30-Energy Tap [G] Special Auto-Plunge Burst Prompt!
            if (("varesa".equals(active.characterId) && data.varesaPlungeReadyTicks > 0)
                    || ("flins".equals(active.characterId) && data.flinsMiniBurstReadyTicks > 0)) {
                String miniTxt = "⚡ Tap [" + burstKey + "] (30E) Auto-Plunge | Hold [" + burstKey + "] Full";
                int mw = font.width(miniTxt) + 8;
                int mx = w - mw - 10;
                g.fill(mx, extraHudY - 2, mx + mw, extraHudY + 10, 0xCC1B1028);
                g.outline(mx, extraHudY - 2, mw, 12, 0xFFD69BFF);
                g.text(font, miniTxt, mx + 4, extraHudY, 0xFFEBCCFF, true);
                extraHudY -= 15;
            }

            // Anastasya Dual-Mode & Stellar Reaction Swap-Lock Status!
            if (data.anastasyaMode != 0 && data.anastasyaModeTicks > 0) {
                String modeStr = data.anastasyaMode == 1 ? "Off-Field Lock" : "On-Field Lock";
                String lockTxt = data.anastasyaStellarRemaining > 0
                        ? "❄ Anastasya " + modeStr + " (" + data.anastasyaStellarRemaining + " Stellar to Unlock)"
                        : "❄ Anastasya " + modeStr + " (Swap Unlocked!)";
                int aw = font.width(lockTxt) + 8;
                int ax = w - aw - 10;
                int aCol = data.anastasyaStellarRemaining > 0 ? 0xFF88E8FF : 0xFF88FFBB;
                g.fill(ax, extraHudY - 2, ax + aw, extraHudY + 10, 0xCC0D1E2E);
                g.outline(ax, extraHudY - 2, aw, 12, aCol);
                g.text(font, lockTxt, ax + 4, extraHudY, aCol, true);
                extraHudY -= 15;
            }

            // Durin Dual-Form Stance Selector / Active Form Badge!
            if ("durin".equals(active.characterId) && data.durinFormWindowTicks > 0) {
                String dTxt = data.durinForm == 1 ? "🔥 Durin: Dark Abyssal Form (Q: Abyssal Burst)"
                        : (data.durinForm == 2 ? "☀ Durin: Light Pure Form (Q: Radiant Burst)"
                        : "🔥 [" + skillKey + "] Dark Form  |  [LMB] Light Form");
                int dw = font.width(dTxt) + 8;
                int dx = w - dw - 10;
                int dCol = data.durinForm == 1 ? 0xFFFF5577 : (data.durinForm == 2 ? 0xFFFFE066 : 0xFFFF9944);
                g.fill(dx, extraHudY - 2, dx + dw, extraHudY + 10, 0xCC241016);
                g.outline(dx, extraHudY - 2, dw, 12, dCol);
                g.text(font, dTxt, dx + 4, extraHudY, dCol, true);
                extraHudY -= 15;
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

            // Dedicated Natlan Nightsoul's Blessing HUD Bar (ALL Natlan characters + Pyro Traveler!)
            if (data.gcsim.activeNightsoulBlessing && data.gcsim.activeNightsoulValue > 0f) {
                int barW = 108;
                int bx = w - barW - 10;
                int nsCol = el.argbColor();
                g.fill(bx - 2, extraHudY - 12, bx + barW + 2, extraHudY + 8, 0xCC1E1018);
                g.outline(bx - 2, extraHudY - 12, barW + 4, 20, nsCol);
                String nsLbl = "✦ Nightsoul " + (int) Math.ceil(data.gcsim.activeNightsoulValue) + "/" + (int) data.gcsim.activeNightsoulMax;
                g.text(font, nsLbl, bx + 2, extraHudY - 10, 0xFFFFEA99, true);
                g.fill(bx, extraHudY, bx + barW, extraHudY + 5, 0xFF281822);
                int fillW = (int) (barW * Math.min(1f, data.gcsim.activeNightsoulValue / Math.max(1f, data.gcsim.activeNightsoulMax)));
                g.fill(bx, extraHudY, bx + fillW, extraHudY + 5, nsCol);
                // Bright Phlogiston tip highlight
                if (fillW > 2) g.fill(bx + fillW - 2, extraHudY, bx + fillW, extraHudY + 5, 0xFFFFFFFF);
                extraHudY -= 23;
            }

            // Dynamic gcsim Character Gauge Bar (Bond of Life, Fighting Spirit, Shrapnel, Mirrors, Resolve, Subtlety, Fanfare!)
            if (data.gcsim.hudGaugeLabel != null && !data.gcsim.hudGaugeLabel.isEmpty()
                    && !"Nightsoul".equals(data.gcsim.hudGaugeLabel) && data.gcsim.hudGaugeValue > 0f) {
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

        // === 4. COMPACT KEYBIND & GOLD MORA / COPPER INGOTS HEADER WITH ICONS ===
        long mora = GoldMoraEconomy.getTotalMora(client.player.getInventory()) + ClientGenshinState.backgroundPageMora;
        int copperIngots = GenshinServerHandler.countItem(client.player.getInventory(), Items.COPPER_INGOT)
                + ClientGenshinState.backgroundPageCopperIngots;
        String skKey = GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_SKILL, "R");
        String brKey = GenshinCraftClient.getKeyLabel(GenshinCraftClient.KEY_BURST, "G");
        String keysPart = "[C] Chars  [J] Wish  [" + skKey + "/" + brKey + "] Skills  |";
        String moraPart = GoldMoraEconomy.formatMora(mora);
        String copperPart = String.valueOf(copperIngots);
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
        g.fakeItem(new ItemStack(Items.COPPER_INGOT), 0, 0);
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
            boolean isAmberThrow = SkillKitRules.isVariableHoldThrowSkill(active.characterId);
            float prog = isAmberThrow
                    ? SkillKitRules.computeHoldThrowRatio(ClientGenshinState.skillHoldTicks)
                    : Math.min(1.0f, ClientGenshinState.skillHoldTicks / (float) SkillKitRules.HOLD_THRESHOLD_TICKS);
            int barW = isAmberThrow ? 96 : 76;
            int bx = (w - barW) / 2;
            int by = h / 2 + 16;
            int col = prog >= 1.0f ? 0xFFFFE066 : active.def().element().argbColor();
            g.fill(bx - 1, by - 1, bx + barW + 1, by + 5, 0xCC10141E);
            g.fill(bx, by, bx + (int) (barW * prog), by + 4, col);
            String holdTxt;
            if (isAmberThrow) {
                holdTxt = prog >= 1.0f
                        ? "★ MAX THROW! Release [" + skKey + "]"
                        : (ClientGenshinState.skillHoldTicks < SkillKitRules.HOLD_THRESHOLD_TICKS
                        ? "Toss Baron Bunny [" + skKey + "]..."
                        : "Throw Distance " + Math.round(prog * 100f) + "%");
            } else {
                holdTxt = prog >= 1.0f ? "★ HOLD READY!" : "Hold [" + skKey + "]...";
            }
            g.text(font, holdTxt, (w - font.width(holdTxt)) / 2, by + 7, col, true);
        } else if (ClientGenshinState.bowChargeActive && ClientGenshinState.bowChargeTicks >= 3 && active != null) {
            float prog = ClientGenshinState.getBowChargeProgress();
            boolean ready = prog >= 1.0f;
            int barW = 86;
            int bx = (w - barW) / 2;
            int by = h / 2 + 16;
            int col = ready ? 0xFFFFE466 : active.def().element().argbColor();
            g.fill(bx - 1, by - 1, bx + barW + 1, by + 5, 0xCC10141E);
            g.fill(bx, by, bx + (int) (barW * prog), by + 4, col);
            double remSec = Math.max(0.0, (ClientGenshinState.bowChargeRequiredTicks - ClientGenshinState.bowChargeTicks) / 20.0);
            String bowTxt = ready
                    ? "★ CHARGED! Release [LMB]"
                    : String.format("Drawing Bow (%.1fs)", remSec);
            g.text(font, bowTxt, (w - font.width(bowTxt)) / 2, by + 7, col, true);
            if (ClientGenshinState.bowChargeSpeedupLabel != null && !ClientGenshinState.bowChargeSpeedupLabel.isEmpty()) {
                String fastTxt = "⚡ " + ClientGenshinState.bowChargeSpeedupLabel;
                g.text(font, fastTxt, (w - font.width(fastTxt)) / 2, by + 17, 0xFF99FFEE, true);
            }
        }

        // === 5B. SPECIAL CENTER-SCREEN & CENTER-BOTTOM COMBAT GAUGES ===
        // 1. Zibai Prominent Center-Bottom Phase Shift Radiance Bar (70/100 unlocks manual Horse E!)
        if (active != null && "zibai".equals(active.characterId)) {
            int barW = 148;
            int bx = (w - barW) / 2;
            int by = h - 66;
            boolean ready = data.zibaiRadiance >= 70f;
            g.fill(bx - 3, by - 13, bx + barW + 3, by + 9, 0xCC1B150A);
            g.outline(bx - 3, by - 13, barW + 6, 22, ready ? 0xFF88FFE0 : 0xFFFFD866);
            String zLbl = ready
                    ? "★ PRESS [" + skKey + "] HORSE E (" + (int) data.zibaiRadiance + "/100)!"
                    : (data.zibaiPhaseTicks > 0
                    ? "✦ Radiance " + (int) data.zibaiRadiance + "/100 (70+ = [" + skKey + "] Horse E)"
                    : "✦ Zibai Radiance " + (int) data.zibaiRadiance + "/100 (Press [" + skKey + "] Phase Shift)");
            g.text(font, zLbl, (w - font.width(zLbl)) / 2, by - 11, ready ? 0xFF98FFEE : 0xFFFFE688, true);
            g.fill(bx, by, bx + barW, by + 6, 0xFF282218);
            int fillW = (int) (barW * Math.min(1f, data.zibaiRadiance / 100f));
            g.fill(bx, by, bx + fillW, by + 6, ready ? 0xFF7CFFDD : 0xFFFFD458);
            int markX = bx + (int) (barW * 0.70f);
            g.fill(markX, by - 1, markX + 2, by + 7, 0xFFFFFFFF);
        }

        // 2. Cyno Q Periodic Golden Translucent Endseer Eye/Circle Warning Overlay (Press E NOW for Duststalker Bolts!)
        if (active != null && "cyno".equals(active.characterId) && data.cynoEndseerTicks > 0) {
            float pulse = 0.65f + 0.35f * (float) Math.sin((System.currentTimeMillis() % 600L) / 600.0 * Math.PI * 2.0);
            int alpha = Math.max(70, Math.min(185, (int) (145 * pulse)));
            int gold = (alpha << 24) | 0xFFD44A;
            int bright = (Math.min(245, alpha + 55) << 24) | 0xFFF2AA;
            int cx = w / 2;
            int cy = h / 2;
            int r = 56;
            // Translucent golden Endseer Eye diamond/circle frame around center of screen!
            for (int a = 0; a < 36; a++) {
                double ang = (Math.PI * 2.0 * a) / 36.0;
                int px = cx + (int) Math.round(Math.cos(ang) * r);
                int py = cy + (int) Math.round(Math.sin(ang) * r);
                g.fill(px - 2, py - 2, px + 3, py + 3, gold);
            }
            // Inner golden eye almond arcs + pupil diamond
            g.fill(cx - 34, cy - 1, cx + 34, cy + 2, bright);
            g.fill(cx - 10, cy - 10, cx + 10, cy + 10, (Math.min(140, alpha) << 24) | 0xFFD030);
            g.outline(cx - 10, cy - 10, 20, 20, bright);
            String warn = "⚡ ENDSEER READY — PRESS [" + skKey + "] FOR DUSTSTALKER LIGHTNING! ⚡";
            g.text(font, warn, (w - font.width(warn)) / 2, cy - r - 14, 0xFFFFE866, true);
        }

        // 3. Neuvillette Equitable Judgment 4.0s Charge Bar (Droplets shave 1.0s each!) & Active 3.0s Beam Bar
        if (active != null && "neuvillette".equals(active.characterId) && (data.neuvChargeTicks > 0 || data.neuvBeamTicks > 0)) {
            int barW = 124;
            int bx = (w - barW) / 2;
            int by = h / 2 + 18;
            boolean firing = data.neuvBeamTicks > 0;
            float prog = firing
                    ? Math.min(1.0f, data.neuvBeamTicks / 60.0f)
                    : Math.min(1.0f, data.neuvChargeTicks / 80.0f);
            int col = firing ? 0xFF70F4FF : 0xFF42C4FF;
            g.fill(bx - 2, by - 2, bx + barW + 2, by + 7, 0xCC0A1828);
            g.outline(bx - 2, by - 2, barW + 4, 9, col);
            g.fill(bx, by, bx + (int) (barW * prog), by + 5, col);
            String nTxt = firing
                    ? String.format("💧 EQUITABLE JUDGMENT BEAM (%.1fs)", data.neuvBeamTicks / 20.0)
                    : String.format("💧 Charging Hydro Pump (%.1fs / 4.0s) · Droplets -1.0s!", data.neuvChargeTicks / 20.0);
            g.text(font, nTxt, (w - font.width(nTxt)) / 2, by + 10, col, true);
        }

        // 4. Chasca 6 Elemental Shadowhunt Bullets Gauge while in Shadow Hunt Flight!
        if (active != null && "chasca".equals(active.characterId) && data.chascaFlightTicks > 0) {
            int pipW = 16;
            int gap = 4;
            int totalW2 = 6 * pipW + 5 * gap;
            int bx = (w - totalW2) / 2;
            int by = h / 2 + 20;
            g.fill(bx - 4, by - 4, bx + totalW2 + 4, by + 18, 0xCC0E1822);
            g.outline(bx - 4, by - 4, totalW2 + 8, 22, 0xFF66FFCC);
            for (int i = 0; i < 6; i++) {
                int px = bx + i * (pipW + gap);
                boolean loaded = i < data.chascaBulletsLoaded;
                int ord = (data.chascaBulletElements >>> (i * 4)) & 0xF;
                Element bEl = (ord >= 0 && ord < Element.values().length) ? Element.values()[ord] : Element.ANEMO;
                int bCol = loaded ? bEl.argbColor() : 0xFF2A3442;
                g.fill(px, by, px + pipW, by + 12, bCol);
                g.outline(px, by, pipW, 12, loaded ? 0xFFFFFFFF : 0xFF4A5868);
                if (loaded) {
                    String s = bEl.displayName().substring(0, 1);
                    g.text(font, s, px + (pipW - font.width(s)) / 2, by + 2, 0xFF101820, false);
                }
            }
            String cTxt = data.chascaBulletsLoaded > 0
                    ? "✦ Loaded " + data.chascaBulletsLoaded + "/6 Shells · Release [LMB] -> 3+3 Volley!"
                    : "✦ Hold [LMB] to Load 6 Random Team-Element Shadowhunt Shells!";
            g.text(font, cTxt, (w - font.width(cTxt)) / 2, by + 22, 0xFF98FFEE, true);
        }

        // 5. Chevreuse Hold-E Overcharged Musket Aim Crosshair Reticle!
        if (active != null && "chevreuse".equals(active.characterId) && ClientGenshinState.skillHoldActive
                && ClientGenshinState.skillHoldTicks >= SkillKitRules.HOLD_THRESHOLD_TICKS) {
            int cx = w / 2;
            int cy = h / 2;
            int col = 0xEEFF5538;
            g.outline(cx - 18, cy - 18, 36, 36, col);
            g.fill(cx - 26, cy, cx - 8, cy + 1, col);
            g.fill(cx + 8, cy, cx + 26, cy + 1, col);
            g.fill(cx, cy - 26, cx + 1, cy - 8, col);
            g.fill(cx, cy + 8, cx + 1, cy + 26, col);
            String aimTxt = "🎯 OVERCHARGED MUSKET AIM — Release [" + skKey + "] to Fire Hitscan!";
            g.text(font, aimTxt, (w - font.width(aimTxt)) / 2, cy - 34, 0xFFFF8866, true);
        }

        // 5B. Freminet Pers Pressure Timer Gauge (Lv.0..4!)
        if (active != null && "freminet".equals(active.characterId) && data.freminetPersTimerTicks > 0) {
            int barW = 128;
            int bx = (w - barW) / 2;
            int by = h / 2 + 22;
            int lv = Math.max(0, Math.min(4, data.freminetPersLevel));
            int col = lv >= 4 ? 0xFFFFFFFF : 0xFF8BE8FF;
            g.fill(bx - 2, by - 2, bx + barW + 2, by + 8, 0xCC0A1828);
            g.outline(bx - 2, by - 2, barW + 4, 10, col);
            g.fill(bx, by, bx + (barW * lv) / 4, by + 6, col);
            String fTxt = "🐧 PERS PRESSURE LV." + lv + "/4 · [" + skKey + "] SHATTER!";
            g.text(font, fTxt, (w - font.width(fTxt)) / 2, by + 11, col, true);
        }

        // 5C. Skirk Void Rifts (0..3) & Seven-Phase Stance Gauge!
        if (active != null && "skirk".equals(active.characterId) && (data.skirkVoidRifts > 0 || data.skirkStanceTicks > 0)) {
            int barW = 132;
            int bx = (w - barW) / 2;
            int by = h / 2 + 22;
            int rifts = Math.max(0, Math.min(3, data.skirkVoidRifts));
            int col = 0xFF99CCFF;
            g.fill(bx - 2, by - 2, bx + barW + 2, by + 8, 0xCC0D1024);
            g.outline(bx - 2, by - 2, barW + 4, 10, col);
            g.fill(bx, by, bx + (barW * rifts) / 3, by + 6, 0xFFB888FF);
            String sTxt = "❄ VOID RIFTS " + "◆".repeat(rifts) + "◇".repeat(3 - rifts)
                    + (data.skirkStanceTicks > 0 ? " · [Q] EXTINCTION / Hold [Q] RUIN" : " · Hold [" + skKey + "] Absorb!");
            g.text(font, sTxt, (w - font.width(sTxt)) / 2, by + 11, col, true);
        }

        // 5D. Iansan Q Dynamic Kinetic Energy Scale (0..100%)!
        if (data.iansanBurstTicks > 0 && data.isInParty("iansan")) {
            int barW = 128;
            int bx = (w - barW) / 2;
            int by = h / 2 + 44;
            float prog = Math.max(0f, Math.min(1f, data.iansanKineticScore / 100f));
            int col = prog >= 0.75f ? 0xFFD28CFF : 0xFF9868D8;
            g.fill(bx - 2, by - 2, bx + barW + 2, by + 7, 0xCC180E26);
            g.outline(bx - 2, by - 2, barW + 4, 9, col);
            g.fill(bx, by, bx + (int) (barW * prog), by + 5, col);
            String iTxt = String.format("⚡ KINETIC SCALE %d%% (Move to Keep Max ATK!)", Math.round(data.iansanKineticScore));
            g.text(font, iTxt, (w - font.width(iTxt)) / 2, by + 10, col, true);
        }

        // 5E. Tartaglia Foul Legacy Melee Stance Timer & Proportional CD Indicator!
        if (active != null && "tartaglia".equals(active.characterId) && active.infusionTicks > 0 && data.tartagliaMeleeTicks > 0) {
            int barW = 124;
            int bx = (w - barW) / 2;
            int by = h / 2 + 22;
            float elapsedSec = data.tartagliaMeleeTicks / 20.0f;
            float prog = Math.min(1.0f, elapsedSec / 30.0f);
            int col = elapsedSec > 18f ? 0xFFFF8866 : 0xFF44CCFF;
            g.fill(bx - 2, by - 2, bx + barW + 2, by + 7, 0xCC0A1828);
            g.outline(bx - 2, by - 2, barW + 4, 9, col);
            g.fill(bx, by, bx + (int) (barW * prog), by + 5, col);
            String tTxt = String.format("💧 MELEE STANCE %.1fs · Press [%s] to End (CD ~%.0fs)", elapsedSec, skKey, Math.min(36f, 6f + elapsedSec));
            g.text(font, tTxt, (w - font.width(tTxt)) / 2, by + 10, col, true);
        }

        // 5F. Kinich Grapple-Orbit Scalespiker Cannon Gauge (0..20)!
        if (active != null && "kinich".equals(active.characterId) && data.kinichGrappleTicks > 0) {
            int barW = 124;
            int bx = (w - barW) / 2;
            int by = h / 2 + 22;
            int pts = Math.max(0, Math.min(20, data.kinichNightsoulCannonPts));
            boolean ready = pts >= 10;
            int col = ready ? 0xFF8CFF48 : 0xFF48CC62;
            g.fill(bx - 2, by - 2, bx + barW + 2, by + 7, 0xCC0C2012);
            g.outline(bx - 2, by - 2, barW + 4, 9, col);
            g.fill(bx, by, bx + (barW * pts) / 20, by + 5, col);
            String kTxt = ready
                    ? "🌿 SCALESPIKER READY (" + pts + "/20) — Press [" + skKey + "] to Fire!"
                    : "🌿 LOOP SHOTS " + pts + "/20 (Build to Fire Scalespiker Cannon)";
            g.text(font, kTxt, (w - font.width(kTxt)) / 2, by + 10, col, true);
        }

        // === 6. LIVE OCULI COMPASS DIRECTIONAL BEACON (top-center!) ===
        // === 5C. LOCAL LEGEND MULTI-BAR BOSS HUD (HP + WILD HUNT GRAY HP + SHIELD/WARD + MECHANIC BAR!) ===
        int legendHudBottomY = renderLocalLegendBossHud(g, font, w, activeVanillaBossBars, abyssalMoonBannerVisible);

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
                int py = Math.max(19, legendHudBottomY + 4);
                g.fill(px, py, px + pillW, py + 16, 0xCC0E1624);
                g.outline(px, py, pillW, 16, cEl.argbColor());
                g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getOculusIcon(cEl),
                        px + 3, py + 1, 0f, 0f, 14, 14, 14, 14);
                g.text(font, ocLabel, px + 20, py + 4, cEl.argbColor(), true);
            }
        }

        // === 7. RICH INLINE-ICON NOTIFICATION TOAST FEED ===
        com.genshincraft.client.ui.InlineIconTextRenderer.renderSystemToasts(g, font);
    }

    private static int countActiveVanillaBossBars(Minecraft client) {
        if (client == null || client.gui == null || client.gui.hud == null) return 0;
        var overlay = client.gui.hud.getBossOverlay();
        if (overlay instanceof com.genshincraft.mixin.client.BossHealthOverlayAccessor acc) {
            var events = acc.genshincraft$getEvents();
            return events == null ? 0 : events.size();
        }
        return 0;
    }

    /**
     * Renders the rich Genshin-style multi-bar Boss HUD at top-center for nearby Local Legends:
     * - Automatically shifts below any active vanilla / Stygian Domain / Abyssal Domain boss bars!
     * - Main HP bar + authentic Nod-Krai Wild Hunt Silver-Gray Max-HP bar (Grief-Stricken recovery cap!)
     * - Elemental Shield / Reflection Shell / Nightsoul Void Ward bar with Element icon
     * - Live Special Mechanic / Charge / Adaptation / Stun progress bar + 1-line counterplay tip!
     * Returns bottom Y coordinate used.
     */
    private static int renderLocalLegendBossHud(GuiGraphicsExtractor g, Font font, int screenW,
                                                int activeVanillaBossBars, boolean abyssalMoonBannerVisible) {
        var legends = ClientGenshinState.NEARBY_LEGENDS;
        if (legends == null || legends.isEmpty()) return 0;

        int curY = com.genshincraft.world.StygianDomainManager.computeLocalLegendHudTopY(
                activeVanillaBossBars, abyssalMoonBannerVisible);
        int panelW = Math.min(276, Math.max(180, screenW - 140));
        int leftX = (screenW - panelW) / 2;

        // Primary (closest) Local Legend gets the full multi-bar panel
        var primary = legends.get(0);
        boolean hasShieldBar = (primary.shieldHp() > 0.05f && primary.shieldMaxHp() > 0.05f) || primary.shieldHitsLeft() > 0;
        boolean hasMechBar = primary.mechanicLabel() != null && !primary.mechanicLabel().isEmpty();
        int panelH = 38 + (hasShieldBar ? 13 : 0) + (hasMechBar ? 14 : 0);

        int accentCol = 0xFF000000 | (primary.accentRgb() & 0xFFFFFF);
        g.fill(leftX, curY, leftX + panelW, curY + panelH, 0xD40D1220);
        g.fill(leftX, curY, leftX + panelW, curY + 2, accentCol);
        g.outline(leftX, curY, panelW, panelH, accentCol);

        int innerX = leftX + 6;
        int innerW = panelW - 12;

        // Title Row: Name + Alive Count + Region/Archetype
        String title = "★ " + primary.displayName() + (primary.aliveCount() > 1 ? (" (×" + primary.aliveCount() + ")") : "");
        String rightTag = "[" + primary.region() + "] " + primary.archetype();
        int leftMaxW = (int) (innerW * 0.58f);
        com.genshincraft.client.ui.MenuTextRenderer.drawFit(g, font, title, innerX, curY + 4, leftMaxW, accentCol, true);
        int rightW = innerW - leftMaxW - 6;
        com.genshincraft.client.ui.MenuTextRenderer.drawFit(g, font, rightTag, innerX + leftMaxW + 6, curY + 4, rightW, 0xFFB8C8E0, false);

        // Bar 1: Main HP + Authentic Nod-Krai Wild Hunt Right-to-Left Gray Locked Max-HP Segment!
        int hpY = curY + 15;
        int hpH = 9;
        float maxHp = Math.max(1f, primary.maxHp());
        boolean isWildHunt = primary.grayMaxHp() > 0.01f || primary.griefStrickenTicks() > 0;
        float remainMaxHp = isWildHunt ? Math.max(0f, Math.min(maxHp, primary.grayMaxHp())) : maxHp;
        float remainRatio = Math.max(0f, Math.min(1f, remainMaxHp / maxHp));
        float hpRatio = Math.max(0f, Math.min(remainRatio, primary.hp() / maxHp));

        // Dark empty HP track (unblocked recoverable HP zone)
        g.fill(innerX, hpY, innerX + innerW, hpY + hpH, 0xFF1A1D28);

        // Red current HP bar on the LEFT (0 -> hpRatio; 0px when downed in 0-HP Paralyzed Grief-Stricken!)
        int hpFillW = (int) (innerW * hpRatio);
        if (hpFillW > 0) {
            g.fill(innerX, hpY, innerX + hpFillW, hpY + hpH, 0xFFE63946);
            g.fill(innerX, hpY, innerX + hpFillW, hpY + 2, 0xFFFF707A);
        }

        // Authentic Wild Hunt Gray Segment filling from RIGHT to LEFT as Max HP is permanently reduced!
        if (isWildHunt && remainRatio < 0.999f) {
            int grayStartX = innerX + (int) (innerW * remainRatio);
            int grayEndX = innerX + innerW;
            if (grayEndX > grayStartX) {
                g.fill(grayStartX, hpY, grayEndX, hpY + hpH, 0xFF8E8C9C);
                g.fill(grayStartX, hpY, grayEndX, hpY + 2, 0xFFC8C6D8);
                // Crisp subtle vertical hatch stripes inside the locked gray segment so it reads unmistakably as blocked Max HP!
                for (int hx = grayStartX + 3; hx < grayEndX - 1; hx += 6) {
                    g.fill(hx, hpY + 2, hx + 1, hpY + hpH - 1, 0x66403E4E);
                }
                // Bright white Max-HP cap divider line at the left edge of the gray segment!
                g.fill(grayStartX - 1, hpY - 1, grayStartX + 1, hpY + hpH + 1, 0xFFFFFFFF);
            }
        }
        g.outline(innerX, hpY, innerW, hpH, primary.griefStrickenTicks() > 0 ? 0xFFD4C8FF : 0x88FFFFFF);

        String hpTxt;
        if (isWildHunt) {
            int lockedPct = Math.round((1.0f - remainRatio) * 100.0f);
            if (primary.hp() <= 0.5f && primary.griefStrickenTicks() > 0) {
                hpTxt = String.format("0 / %,d Max HP  ·  Gray -%d%%", Math.round(remainMaxHp), lockedPct);
            } else if (lockedPct > 0) {
                hpTxt = String.format("%,d / %,d Max HP  ·  Gray -%d%%", Math.round(primary.hp()), Math.round(remainMaxHp), lockedPct);
            } else {
                hpTxt = String.format("%,d / %,d HP  ·  Wild Hunt", Math.round(primary.hp()), Math.round(maxHp));
            }
        } else {
            hpTxt = String.format("%,d / %,d HP", Math.round(primary.hp()), Math.round(maxHp));
        }
        com.genshincraft.client.ui.MenuTextRenderer.drawCenteredFit(g, font, hpTxt, innerX + 2, hpY + 1, innerW - 4, 0xFFFFFFFF, true);

        int rowY = hpY + hpH + 3;

        // Bar 2: Elemental Shield / Reflection Shell / Nightsoul Void Ward Bar!
        if (hasShieldBar) {
            Element shEl = (primary.shieldElement() != null && !primary.shieldElement().isEmpty())
                    ? Element.fromId(primary.shieldElement()) : Element.ABYSS;
            boolean isHitWard = primary.shieldHitsLeft() > 0 && primary.shieldHitsMax() > 0;
            float shRatio = isHitWard
                    ? Math.max(0f, Math.min(1f, primary.shieldHitsLeft() / (float) primary.shieldHitsMax()))
                    : Math.max(0f, Math.min(1f, primary.shieldHp() / Math.max(1f, primary.shieldMaxHp())));
            int shCol = isHitWard && "tupus_lushness".equals(primary.legendId()) ? 0xFFB858FF : shEl.argbColor();

            g.blit(GuiPipeline.TEXTURED, CharacterSkinManager.getElementIcon(shEl), innerX, rowY - 1, 0f, 0f, 10, 10, 10, 10);
            int sBarX = innerX + 13;
            int sBarW = innerW - 13;
            int sBarH = 8;
            g.fill(sBarX, rowY, sBarX + sBarW, rowY + sBarH, 0xFF141826);
            int sFillW = (int) (sBarW * shRatio);
            if (sFillW > 0) {
                g.fill(sBarX, rowY, sBarX + sFillW, rowY + sBarH, shCol);
                g.fill(sBarX, rowY, sBarX + sFillW, rowY + 2, 0x99FFFFFF);
            }
            g.outline(sBarX, rowY, sBarW, sBarH, shCol);
            String shTxt = isHitWard
                    ? (("cocijo".equals(primary.legendId()) ? "⚡ Electro Reflection Shell: " : "✦ Nightsoul Void Ward: ")
                            + primary.shieldHitsLeft() + "/" + primary.shieldHitsMax() + " Hits")
                    : (shEl.displayName() + " Shield: " + Math.round(primary.shieldHp()) + "/" + Math.round(primary.shieldMaxHp()));
            com.genshincraft.client.ui.MenuTextRenderer.drawCenteredFit(g, font, shTxt, sBarX + 2, rowY, sBarW - 4, 0xFFFFFFFF, true);
            rowY += 13;
        }

        // Bar 3: Special Mechanic / Charge / Grief-Stricken / Adaptation / Stun Bar!
        if (hasMechBar) {
            int mCol = 0xFF000000 | (primary.mechanicRgb() & 0xFFFFFF);
            int mBarH = 9;
            g.fill(innerX, rowY, innerX + innerW, rowY + mBarH, 0xFF161A28);
            int mFillW = (int) (innerW * Math.max(0f, Math.min(1f, primary.mechanicProgress())));
            if (mFillW > 0) {
                g.fill(innerX, rowY, innerX + mFillW, rowY + mBarH, (mCol & 0x00FFFFFF) | 0xCC000000);
            }
            g.outline(innerX, rowY, innerW, mBarH, mCol);
            com.genshincraft.client.ui.MenuTextRenderer.drawCenteredFit(g, font, primary.mechanicLabel(), innerX + 2, rowY + 1, innerW - 4, 0xFFFFFFFF, true);
            rowY += 13;
        }

        // Bottom 1-line Counter Tip
        if (primary.counterTip() != null && !primary.counterTip().isEmpty()) {
            com.genshincraft.client.ui.MenuTextRenderer.drawFit(g, font, "✦ " + primary.counterTip(), innerX, curY + panelH - 10, innerW, 0xFFFFE888, false);
        }
        curY += panelH + 3;

        // Compact secondary bars if fighting multiple Local Legends at once (e.g., Stygian Domain 4-boss rush!)
        int maxExtra = Math.min(legends.size(), 4);
        for (int i = 1; i < maxExtra; i++) {
            var extra = legends.get(i);
            int exH = 14;
            int exCol = 0xFF000000 | (extra.accentRgb() & 0xFFFFFF);
            g.fill(leftX, curY, leftX + panelW, curY + exH, 0xC40D1220);
            g.outline(leftX, curY, panelW, exH, exCol);
            int nameW = (int) (innerW * 0.48f);
            com.genshincraft.client.ui.MenuTextRenderer.drawFit(g, font, "★ " + extra.displayName(), innerX, curY + 3, nameW, exCol, true);
            int mbX = innerX + nameW + 4;
            int mbW = innerW - nameW - 4;
            float eMax = Math.max(1f, extra.maxHp());
            g.fill(mbX, curY + 3, mbX + mbW, curY + 9, 0xFF1A1D28);
            if (extra.grayMaxHp() > 0.5f) {
                g.fill(mbX, curY + 3, mbX + (int) (mbW * Math.min(1f, extra.grayMaxHp() / eMax)), curY + 9, 0xFF9C9AA8);
            }
            g.fill(mbX, curY + 3, mbX + (int) (mbW * Math.min(1f, extra.hp() / eMax)), curY + 9, 0xFFE63946);
            if (extra.shieldHp() > 0.05f || extra.shieldHitsLeft() > 0) {
                float sRatio = extra.shieldHitsMax() > 0
                        ? Math.min(1f, extra.shieldHitsLeft() / (float) extra.shieldHitsMax())
                        : Math.min(1f, extra.shieldHp() / Math.max(1f, extra.shieldMaxHp()));
                Element sEl = (extra.shieldElement() != null && !extra.shieldElement().isEmpty()) ? Element.fromId(extra.shieldElement()) : Element.ABYSS;
                g.fill(mbX, curY + 10, mbX + (int) (mbW * sRatio), curY + 12, sEl.argbColor());
            }
            curY += exH + 2;
        }
        return curY;
    }

    /**
     * Renders sleek, authentic native Minecraft-font title & description cards during Reaction Showcase playback.
     */
    private static void renderShowcaseOverlay(GuiGraphicsExtractor g, Font font, int w, int h,
                                              com.genshincraft.network.GenshinNetworking.ShowcaseBannerPayload b) {
        int accent = (b.accentArgb() & 0x00FFFFFF) | 0xFF000000;
        int dimAccent = (b.accentArgb() & 0x00FFFFFF) | 0x99000000;

        // Intro (sectionIndex == 0) or Outro (sectionIndex < 0): Full cinematic center card
        if (b.sectionIndex() <= 0) {
            int boxW = Math.min(w - 28, 470);
            int boxH = 92;
            int bx = (w - boxW) / 2;
            int by = (h - boxH) / 2;
            g.fill(bx, by, bx + boxW, by + boxH, 0xD80A0F1A);
            g.fill(bx, by, bx + boxW, by + 3, accent);
            g.fill(bx, by + boxH - 2, bx + boxW, by + boxH, accent);
            g.outline(bx, by, boxW, boxH, dimAccent);

            g.centeredText(font, b.category(), w / 2, by + 10, 0xFFFFE082);

            // 2.0x scaled native Minecraft pixel font main title!
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(w / 2.0f, by + 26.0f);
            pose.scale(2.0f, 2.0f);
            g.centeredText(font, b.title(), 0, 0, accent);
            pose.popMatrix();

            g.centeredText(font, b.formula(), w / 2, by + 50, 0xFFFFFFFF);
            g.centeredText(font, b.descLine1(), w / 2, by + 64, 0xFFD4E2F8);
            g.centeredText(font, b.descLine2(), w / 2, by + 77, 0xFF9FB4D4);
            return;
        }

        // Active Reaction Section (1..19):
        // 1. Top Title + Trigger Card (native Minecraft pixel font, 1.75x title)
        String secHeader = String.format("%02d / %02d   ·   %s", b.sectionIndex(), b.totalSections(), b.category());
        int titleW = (int) Math.ceil(font.width(b.title()) * 1.75f);
        int topW = Math.min(w - 24, Math.max(290, Math.max(titleW + 34, Math.max(font.width(secHeader), font.width(b.formula())) + 34)));
        int topH = 54;
        int tx = (w - topW) / 2;
        int ty = 6;
        g.fill(tx, ty, tx + topW, ty + topH, 0xCC0A0F1A);
        g.fill(tx, ty, tx + topW, ty + 2, accent);
        g.outline(tx, ty, topW, topH, dimAccent);

        g.centeredText(font, secHeader, w / 2, ty + 6, 0xFFFFDF80);

        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(w / 2.0f, ty + 18.0f);
        pose.scale(1.75f, 1.75f);
        g.centeredText(font, b.title(), 0, 0, accent);
        pose.popMatrix();

        g.centeredText(font, b.formula(), w / 2, ty + 40, 0xFFF4F8FF);

        // 2. Bottom Description Bar (cleanly covers lower hotbar strip with crisp 2-line Minecraft-font explanation)
        int maxDescW = Math.max(font.width(b.descLine1()), font.width(b.descLine2()));
        int botW = Math.min(w - 16, Math.max(380, maxDescW + 30));
        int botH = 36;
        int bx = (w - botW) / 2;
        int by = h - botH;
        g.fill(bx, by, bx + botW, by + botH, 0xFF0A0F1A);
        g.fill(bx, by, bx + 3, by + botH, accent);
        g.fill(bx + botW - 3, by, bx + botW, by + botH, accent);
        g.outline(bx, by, botW, botH, dimAccent);

        g.centeredText(font, b.descLine1(), w / 2, by + 7, 0xFFFFFFFF);
        g.centeredText(font, b.descLine2(), w / 2, by + 20, 0xFFD2E2F8);
    }
}
