package com.genshincraft.inventory;

/**
 * Pure constants & layout geometry for GenshinCraft's Infinite Paged Player Inventory:
 * - Vanilla slots 0..8   : Hotbar (9 slots; 0..3 are locked Genshin Party slots)
 * - Vanilla slots 9..35  : Center Main Inventory (27 slots)
 * - Vanilla slots 36..42 : Equipment (FEET, LEGS, CHEST, HEAD, OFFHAND, BODY, SADDLE) — untouched!
 * - Active Page 43..114  : Left Wing (6×6 = 36 slots) + Right Wing (6×6 = 36 slots) = 72 slots per page!
 * - Dedicated slot 115   : Elytra Equipment Slot (always fixed across all pages!)
 * Pages grow infinitely (Page 1, Page 2, Page 3, ... Page ∞): Page 1 persists in vanilla slots 43..114
 * for 100% backwards compatibility, while Pages 2..∞ persist losslessly in Player NBT (`genshincraft_inv_pages`).
 */
public final class ExpandedInventoryRules {
    private ExpandedInventoryRules() {}

    public static final int VANILLA_INVENTORY_SLOTS = 36;
    public static final int VANILLA_EQUIPMENT_START = 36;
    public static final int VANILLA_EQUIPMENT_END = 43; // exclusive (36..42)

    public static final int WING_COLS = 6;
    public static final int WING_ROWS = 6;
    public static final int SLOTS_PER_WING = WING_COLS * WING_ROWS; // 36
    public static final int WING_COUNT = 2;

    public static final int EXTRA_SLOT_INDEX_START = 43;
    public static final int EXTRA_SLOTS_COUNT = SLOTS_PER_WING * WING_COUNT; // 72 slots per page!
    public static final int SLOTS_PER_PAGE = EXTRA_SLOTS_COUNT;            // 72
    public static final int MAX_TRAILING_EMPTY_PAGES = 5;                  // Free empty pages ahead of highest non-empty page
    public static final int EXTRA_SLOT_INDEX_END = EXTRA_SLOT_INDEX_START + EXTRA_SLOTS_COUNT; // 115 (exclusive)
    public static final int ELYTRA_SLOT_INDEX = EXTRA_SLOT_INDEX_END; // 115 (dedicated Elytra equipment slot!)
    public static final int TOTAL_PLAYER_SLOTS = VANILLA_INVENTORY_SLOTS + EXTRA_SLOTS_COUNT; // 108 visible at once!
    public static final int TOTAL_CONTAINER_SIZE = ELYTRA_SLOT_INDEX + 1; // 116 (fits UNSIGNED_BYTE 0..255!)

    public static int computeMaxReachablePage(int highestNonEmptyPage) {
        return Math.max(0, highestNonEmptyPage) + MAX_TRAILING_EMPTY_PAGES;
    }

    public static int clampTargetPage(int requestedPage, int highestNonEmptyPage) {
        return Math.max(0, Math.min(requestedPage, computeMaxReachablePage(highestNonEmptyPage)));
    }

    public static int computeTotalDisplayPages(int currentPage, int highestNonEmptyPage) {
        return Math.max(1, Math.max(Math.max(0, currentPage), Math.max(0, highestNonEmptyPage)) + 1);
    }

    public static final int SLOT_SIZE = 18;
    public static final int PANEL_PAD_X = 7;
    public static final int PANEL_HEADER_H = 18;
    public static final int PANEL_PAD_BOTTOM = 7;
    public static final int WING_PANEL_WIDTH = PANEL_PAD_X * 2 + WING_COLS * SLOT_SIZE; // 122
    public static final int WING_PANEL_HEIGHT = PANEL_HEADER_H + WING_ROWS * SLOT_SIZE + PANEL_PAD_BOTTOM; // 133
    public static final int WING_GAP = 3;

    public static boolean isExtraInventoryIndex(int containerSlot) {
        return containerSlot >= EXTRA_SLOT_INDEX_START && containerSlot < EXTRA_SLOT_INDEX_END;
    }

    public static boolean isElytraInventoryIndex(int containerSlot) {
        return containerSlot == ELYTRA_SLOT_INDEX;
    }

    public static boolean isElytraItem(net.minecraft.world.item.ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && stack.has(net.minecraft.core.component.DataComponents.GLIDER);
    }

    public static boolean isUsableElytra(net.minecraft.world.item.ItemStack stack) {
        return isElytraItem(stack) && !stack.nextDamageWillBreak();
    }

    public static int extraArrayIndex(int containerSlot) {
        return containerSlot - EXTRA_SLOT_INDEX_START;
    }

    public static int wingForExtraOffset(int extraOffset) {
        return extraOffset < SLOTS_PER_WING ? 0 : 1;
    }

    public static int colForExtraOffset(int extraOffset) {
        return (extraOffset % SLOTS_PER_WING) % WING_COLS;
    }

    public static int rowForExtraOffset(int extraOffset) {
        return (extraOffset % SLOTS_PER_WING) / WING_COLS;
    }

    /**
     * Computed screen layout for Bag II & Bag III panels around any container screen:
     * - When both sides fit and Recipe Book is closed -> dual-wing mode (both Left & Right visible simultaneously).
     * - When Recipe Book is open or screen is narrow -> single-wing mode on the Right (or Left if Right doesn't fit)
     *   with a [II | III] toggle tab in the header so all 108 slots remain reachable with zero overlap!
     */
    public record WingLayout(
            boolean showLeftPanel,
            boolean showRightPanel,
            boolean singleWingMode,
            int leftPanelX,
            int leftPanelY,
            int rightPanelX,
            int rightPanelY,
            int singleWingBagIndex // 0 = Bag II, 1 = Bag III (only used when singleWingMode == true)
    ) {
        public boolean isWingVisible(int wingIndex) {
            if (!singleWingMode) {
                return (wingIndex == 0 && showLeftPanel) || (wingIndex == 1 && showRightPanel);
            }
            return (showRightPanel || showLeftPanel) && wingIndex == singleWingBagIndex;
        }

        public int panelXForWing(int wingIndex) {
            if (!singleWingMode) {
                return wingIndex == 0 ? leftPanelX : rightPanelX;
            }
            return showRightPanel ? rightPanelX : leftPanelX;
        }

        public int panelYForWing(int wingIndex) {
            if (!singleWingMode) {
                return wingIndex == 0 ? leftPanelY : rightPanelY;
            }
            return showRightPanel ? rightPanelY : leftPanelY;
        }

        public int slotX(int wingIndex, int col) {
            return panelXForWing(wingIndex) + PANEL_PAD_X + col * SLOT_SIZE + 1;
        }

        public int slotY(int wingIndex, int row) {
            return panelYForWing(wingIndex) + PANEL_HEADER_H + row * SLOT_SIZE + 1;
        }

        public boolean containsPoint(double mx, double my) {
            if (showLeftPanel && mx >= leftPanelX && mx < leftPanelX + WING_PANEL_WIDTH
                    && my >= leftPanelY && my < leftPanelY + WING_PANEL_HEIGHT) {
                return true;
            }
            if (showRightPanel && mx >= rightPanelX && mx < rightPanelX + WING_PANEL_WIDTH
                    && my >= rightPanelY && my < rightPanelY + WING_PANEL_HEIGHT) {
                return true;
            }
            return false;
        }

        public boolean isToggleButtonHit(double mx, double my) {
            if (!singleWingMode || (!showRightPanel && !showLeftPanel)) return false;
            int px = showRightPanel ? rightPanelX : leftPanelX;
            int py = showRightPanel ? rightPanelY : leftPanelY;
            int bx = px + WING_PANEL_WIDTH - 36;
            int by = py + 3;
            return mx >= bx && mx < bx + 31 && my >= by && my < by + 12;
        }

        /** X coordinate of the [<] Prev Page button inside the active page-controls header. */
        public int prevPageButtonX() {
            if (!singleWingMode) {
                return rightPanelX + WING_PANEL_WIDTH - 72;
            }
            int px = showRightPanel ? rightPanelX : leftPanelX;
            return px + 5;
        }

        /** X coordinate of the [>] Next/New Page button inside the active page-controls header. */
        public int nextPageButtonX() {
            if (!singleWingMode) {
                return rightPanelX + WING_PANEL_WIDTH - 19;
            }
            int px = showRightPanel ? rightPanelX : leftPanelX;
            return px + 55;
        }

        public int pageButtonY() {
            if (!singleWingMode) {
                return rightPanelY + 3;
            }
            return (showRightPanel ? rightPanelY : leftPanelY) + 3;
        }

        public int pageButtonWidth() {
            return singleWingMode ? 12 : 14;
        }

        public boolean isPrevPageButtonHit(double mx, double my) {
            if (!showLeftPanel && !showRightPanel) return false;
            int bx = prevPageButtonX();
            int by = pageButtonY();
            int bw = pageButtonWidth();
            return mx >= bx && mx < bx + bw && my >= by && my < by + 12;
        }

        public boolean isNextPageButtonHit(double mx, double my) {
            if (!showLeftPanel && !showRightPanel) return false;
            int bx = nextPageButtonX();
            int by = pageButtonY();
            int bw = pageButtonWidth();
            return mx >= bx && mx < bx + bw && my >= by && my < by + 12;
        }

        public boolean isHeaderHovered(double mx, double my) {
            if (showLeftPanel && mx >= leftPanelX && mx < leftPanelX + WING_PANEL_WIDTH
                    && my >= leftPanelY && my < leftPanelY + PANEL_HEADER_H) {
                return true;
            }
            if (showRightPanel && mx >= rightPanelX && mx < rightPanelX + WING_PANEL_WIDTH
                    && my >= rightPanelY && my < rightPanelY + PANEL_HEADER_H) {
                return true;
            }
            return false;
        }
    }

    public static WingLayout computeLayout(int screenWidth, int screenHeight,
                                           int leftPos, int topPos,
                                           int imageWidth, int imageHeight,
                                           boolean recipeBookOpen,
                                           int selectedSingleBag) {
        int clampedBag = (selectedSingleBag == 1) ? 1 : 0;
        int panelY = topPos + Math.max(0, (imageHeight - WING_PANEL_HEIGHT) / 2);
        panelY = Math.max(4, Math.min(panelY, Math.max(4, screenHeight - WING_PANEL_HEIGHT - 4)));

        int leftX = leftPos - WING_GAP - WING_PANEL_WIDTH;
        int rightX = leftPos + imageWidth + WING_GAP;

        boolean leftFits = !recipeBookOpen && leftX >= 2;
        boolean rightFits = (rightX + WING_PANEL_WIDTH) <= (screenWidth - 2);

        if (leftFits && rightFits) {
            return new WingLayout(true, true, false, leftX, panelY, rightX, panelY, clampedBag);
        }
        if (rightFits) {
            return new WingLayout(false, true, true, leftX, panelY, rightX, panelY, clampedBag);
        }
        if (leftFits) {
            return new WingLayout(true, false, true, leftX, panelY, rightX, panelY, clampedBag);
        }
        // Ultra-compact fallback (tiny window): clamp a single toggleable panel to the right edge
        int fallbackRightX = Math.max(2, screenWidth - WING_PANEL_WIDTH - 2);
        return new WingLayout(false, true, true, 2, panelY, fallbackRightX, panelY, clampedBag);
    }
}
