package com.genshincraft.item;

import com.genshincraft.character.AbilityExecutor;
import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.element.Element;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

/**
 * Soulbound token occupying hotbar slots 1-4 (indices 0-3).
 * Cannot be dropped, moved to chests, or lost on death.
 * Right-click casts Elemental Skill; Left-click performs Normal/Charged Attack; Q/G casts Burst!
 */
public class CharacterSlotItem extends Item {
    public CharacterSlotItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient && user instanceof ServerPlayerEntity sp) {
            AbilityExecutor.castElementalSkill(sp);
        }
        return TypedActionResult.success(stack, world.isClient());
    }

    public static String getCharacterId(ItemStack stack) {
        NbtComponent comp = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (comp == null) return "traveler_anemo";
        NbtCompound nbt = comp.copyNbt();
        String id = nbt.getString("charId");
        return id.isEmpty() ? "traveler_anemo" : id;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        String id = getCharacterId(stack);
        CharacterDef def = CharacterRegistry.get(id);
        Element el = def.element();
        tooltip.add(Text.literal(el.displayName() + " · " + def.weaponType().displayName() + " · " + def.rarity() + "★")
                .styled(s -> s.withColor(el.rgbColor())));
        tooltip.add(Text.literal("Left-Click: Basic Attack · Hold LMB: Charged Attack").styled(s -> s.withColor(0xCCCCCC)));
        tooltip.add(Text.literal("E: " + def.skillName() + " (Skill)").styled(s -> s.withColor(0x99E6FF)));
        tooltip.add(Text.literal("Q: " + def.burstName() + " (Ultimate)").styled(s -> s.withColor(0xFFD966)));
        tooltip.add(Text.literal("C: Character Menu · J: Wish · B: Minecraft Bag").styled(s -> s.withColor(0xAAAAAA)));
    }
}
