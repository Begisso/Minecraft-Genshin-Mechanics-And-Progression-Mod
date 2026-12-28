package com.genshincraft.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/**
 * Zero-ellipsis UI text rendering for all GenshinCraft menus:
 * - Never truncates labels or descriptions with "...".
 * - Single-line labels render at 1.0x when they fit, and smoothly scale down inside the box width
 *   (vertically centered in the line height) when longer than {@code maxPx}.
 * - Multi-line descriptions word-wrap cleanly and only gently shrink scale if needed to fit within
 *   {@code maxLines}, ensuring every single character remains completely readable!
 */
public final class MenuTextRenderer {
    public static final float MIN_TEXT_SCALE = 0.48f;

    private MenuTextRenderer() {}

    /** Computes the scale factor (<= 1.0) required to fit {@code textWidthPx} inside {@code maxPx} with zero ellipsis. */
    public static float computeFitScale(int textWidthPx, int maxPx) {
        if (textWidthPx <= 0 || maxPx <= 0 || textWidthPx <= maxPx) return 1.0f;
        return Math.max(MIN_TEXT_SCALE, (float) maxPx / (float) textWidthPx);
    }

    /** Draws single-line text strictly within {@code maxPx} without ever appending "...". */
    public static void drawFit(GuiGraphicsExtractor g, Font font, String text,
                               int x, int y, int maxPx, int color, boolean shadow) {
        if (text == null || text.isEmpty() || font == null || maxPx <= 0) return;
        int tw = font.width(text);
        if (tw <= maxPx) {
            g.text(font, text, x, y, color, shadow);
            return;
        }
        float scale = computeFitScale(tw, maxPx);
        float yOff = (8.0f - 8.0f * scale) * 0.5f;
        g.pose().pushMatrix();
        g.pose().translate(x, y + yOff);
        g.pose().scale(scale, scale);
        g.text(font, text, 0, 0, color, shadow);
        g.pose().popMatrix();
    }

    /** Draws single-line centered text inside {@code [x, x + boxW]} without ever appending "...". */
    public static void drawCenteredFit(GuiGraphicsExtractor g, Font font, String text,
                                       int x, int y, int boxW, int color, boolean shadow) {
        if (text == null || text.isEmpty() || font == null || boxW <= 0) return;
        int tw = font.width(text);
        if (tw <= boxW) {
            g.text(font, text, x + (boxW - tw) / 2, y, color, shadow);
            return;
        }
        float scale = computeFitScale(tw, boxW);
        float scaledW = tw * scale;
        float xOff = Math.max(0.0f, (boxW - scaledW) * 0.5f);
        float yOff = (8.0f - 8.0f * scale) * 0.5f;
        g.pose().pushMatrix();
        g.pose().translate(x + xOff, y + yOff);
        g.pose().scale(scale, scale);
        g.text(font, text, 0, 0, color, shadow);
        g.pose().popMatrix();
    }

    /**
     * Word-wraps {@code text} cleanly into at most {@code maxLines} lines inside {@code maxPx} width
     * with ZERO "..." truncation. If text exceeds {@code maxLines} at 1.0x scale, gently shrinks scale
     * until the entire text fits inside {@code maxLines}. Returns the number of rendered lines.
     */
    public static int drawWrappedNoEllipsis(GuiGraphicsExtractor g, Font font, String text,
                                            int x, int y, int maxPx, int maxLines, int lineHeight,
                                            int color, boolean shadow) {
        if (text == null || text.isEmpty() || font == null || maxPx <= 0 || maxLines <= 0) return 0;

        float scale = 1.0f;
        List<String> lines = wrapWords(font, text, maxPx);
        if (lines.size() > maxLines) {
            float[] candidates = {0.92f, 0.85f, 0.78f, 0.72f, 0.66f, 0.60f, 0.54f};
            for (float cand : candidates) {
                int effMaxPx = (int) Math.floor(maxPx / cand);
                List<String> attempt = wrapWords(font, text, effMaxPx);
                scale = cand;
                lines = attempt;
                if (attempt.size() <= maxLines) {
                    break;
                }
            }
        }

        // If still slightly more lines than maxLines at minimum wrap scale, merge trailing lines onto the last line
        // and let drawFit scale that final line cleanly instead of cutting off with "...".
        if (lines.size() > maxLines) {
            List<String> merged = new ArrayList<>(maxLines);
            for (int i = 0; i < maxLines - 1; i++) {
                merged.add(lines.get(i));
            }
            StringBuilder tail = new StringBuilder();
            for (int i = maxLines - 1; i < lines.size(); i++) {
                if (!tail.isEmpty()) tail.append(' ');
                tail.append(lines.get(i));
            }
            merged.add(tail.toString());
            lines = merged;
        }

        float step = Math.max(6.5f, lineHeight * Math.max(0.75f, scale));
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            int ly = y + Math.round(i * step);
            int lw = font.width(line);
            float lineScale = Math.min(scale, computeFitScale(lw, maxPx));
            if (lineScale >= 0.999f) {
                g.text(font, line, x, ly, color, shadow);
            } else {
                g.pose().pushMatrix();
                g.pose().translate(x, ly);
                g.pose().scale(lineScale, lineScale);
                g.text(font, line, 0, 0, color, shadow);
                g.pose().popMatrix();
            }
        }
        return lines.size();
    }

    /** Pure word-wrapping helper (never appends "..."). */
    public static List<String> wrapWords(Font font, String text, int maxPx) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isEmpty() || maxPx <= 0) return out;
        String[] words = text.trim().split("\\s+");
        StringBuilder cur = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) continue;
            String cand = cur.isEmpty() ? word : (cur + " " + word);
            if (font.width(cand) <= maxPx || cur.isEmpty()) {
                cur.setLength(0);
                cur.append(cand);
            } else {
                out.add(cur.toString());
                cur.setLength(0);
                cur.append(word);
            }
        }
        if (!cur.isEmpty()) {
            out.add(cur.toString());
        }
        return out;
    }
}
