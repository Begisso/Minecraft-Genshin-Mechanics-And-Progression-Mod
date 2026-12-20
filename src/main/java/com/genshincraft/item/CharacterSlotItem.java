package com.genshincraft.item;

import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.character.CharacterSpecialPassives;
import com.genshincraft.character.HoldAttackAndSprintRules;
import com.genshincraft.character.SkillKitRules;
import com.genshincraft.element.Element;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;

/**
 * Soulbound token occupying hotbar slots 1-4 (indices 0-3).
 */
public class CharacterSlotItem extends Item {
    public CharacterSlotItem(Properties properties) {
        super(properties);
    }

    public static String getCharacterId(ItemStack stack) {
        CustomData comp = stack.get(DataComponents.CUSTOM_DATA);
        if (comp == null) return "traveler_anemo";
        CompoundTag nbt = comp.copyTag();
        String id = nbt.getStringOr("charId", "");
        return id.isEmpty() ? "traveler_anemo" : id;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        String id = getCharacterId(stack);
        CharacterDef def = CharacterRegistry.get(id);
        Element el = def.element();
        tooltip.accept(Component.literal(el.displayName() + " · " + def.weaponType().displayName() + " · " + def.rarity() + "★")
                .withStyle(s -> s.withColor(el.rgbColor())));
        tooltip.accept(Component.literal("LMB: Basic Attack · " + HoldAttackAndSprintRules.holdAttackLabel(id)).withStyle(s -> s.withColor(0xCCCCCC)));
        String sprintHint = HoldAttackAndSprintRules.sprintLabel(id);
        if (!sprintHint.isEmpty()) {
            tooltip.accept(Component.literal(sprintHint).withStyle(s -> s.withColor(0x66EEFF)));
        }
        tooltip.accept(Component.literal("R: " + def.skillName() + " — " + SkillKitRules.skillInputHint(id)).withStyle(s -> s.withColor(0x99E6FF)));
        tooltip.accept(Component.literal("G: " + def.burstName() + " (Ultimate)").withStyle(s -> s.withColor(0xFFD966)));
        String specialPassive = CharacterSpecialPassives.specialPassiveDescription(id);
        if (!specialPassive.isEmpty()) {
            tooltip.accept(Component.literal("Passive: " + specialPassive).withStyle(s -> s.withColor(0x88FF99)));
        }
        tooltip.accept(Component.literal("C: Character Menu · J: Wish").withStyle(s -> s.withColor(0xAAAAAA)));
    }
}
