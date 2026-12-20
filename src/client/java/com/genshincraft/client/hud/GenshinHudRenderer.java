package com.genshincraft.client.hud;

import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.ComputedStats;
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

        if (data.combatSwapLockTicks > 0) {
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

            // Elemental Skill box [R]
            boolean skillReady = active.skillCooldownTicks <= 0;
            g.fill(skillX, boxY, skillX + boxSize, boxY + boxSize, skillReady ? 0xCC1E2638 : 0xCC10131C);
            Identifier skillIcon = CharacterSkinManager.getTalentIcon(active.characterId, "skill");
            if (skillIcon != null) {
                g.blit(GuiPipeline.TEXTURED, skillIcon, skillX + 3, boxY + 3, 0f, 0f, 24, 24, 24, 24);
                if (!skillReady) {
                    g.fill(skillX + 1, boxY + 1, skillX + boxSize - 1, boxY + boxSize - 1, 0xAA0C1018);
                }
            }
            g.outline(skillX, boxY, boxSize, boxSize, skillReady ? el.argbColor() : 0xFF555566);
            if (!skillReady || skillIcon == null) {
                String skillCenter = skillReady ? skillKey : String.format("%.1f", active.skillCooldownTicks / 20.0);
                g.text(font, skillCenter, skillX + (boxSize - font.width(skillCenter)) / 2, boxY + 11,
                        skillReady ? el.argbColor() : 0xFFFF8866, true);
            }
            g.text(font, skillKey, skillX + (boxSize - font.width(skillKey)) / 2, boxY + boxSize + 2, 0xFFCCCCCC, true);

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
        }

        // === 3. ELEMENTAL SHIELD BAR (ABOVE HOTBAR) ===
        if (ClientGenshinState.shieldHp > 0.05f && ClientGenshinState.shieldMaxHp > 0.05f) {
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
    }
}
