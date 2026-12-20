package com.genshincraft.item;

import com.genshincraft.character.AbilityExecutor;
import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.element.Element;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * Soulbound token occupying hotbar slots 1-4 (indices 0-3).
 */
public class CharacterSlotItem extends Item {
    public CharacterSlotItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        if (!level.isClientSide() && user instanceof ServerPlayer sp) {
            AbilityExecutor.castElementalSkill(sp);
        }
        return InteractionResult.SUCCESS;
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
        tooltip.accept(Component.literal("Left-Click: Basic Attack · Hold LMB: Charged Attack").withStyle(s -> s.withColor(0xCCCCCC)));
        tooltip.accept(Component.literal("E: " + def.skillName() + " (Skill)").withStyle(s -> s.withColor(0x99E6FF)));
        tooltip.accept(Component.literal("Q: " + def.burstName() + " (Ultimate)").withStyle(s -> s.withColor(0xFFD966)));
        tooltip.accept(Component.literal("C: Character Menu · J: Wish · B: Minecraft Bag").withStyle(s -> s.withColor(0xAAAAAA)));
    }
}
