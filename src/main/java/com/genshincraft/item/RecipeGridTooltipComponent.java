package com.genshincraft.item;

import net.minecraft.world.inventory.tooltip.TooltipComponent;

/**
 * Tooltip data carrying a GenshinCraft 3x3 crafting grid recipe so hovering any craftable Genshin
 * item (Statue of the Seven, Intertwined Fate, Oculi Compass, Domain Seal, Training Dummy, Shields, etc.)
 * renders the authentic visual 3x3 crafting grid with real Minecraft item icons right inside the tooltip!
 */
public record RecipeGridTooltipComponent(CraftableRecipeCatalog.RecipeCard card) implements TooltipComponent {
}
