package com.genshincraft.item;

import com.genshincraft.character.WeaponType;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.economy.MinecraftProgressionMaterials;
import com.genshincraft.network.GenshinServerHandler;
import com.genshincraft.party.PartyManager;
import com.genshincraft.weapon.WeaponDef;
import com.genshincraft.weapon.WeaponInstance;
import com.genshincraft.weapon.WeaponRegistry;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Prototype Billet guaranteed from Wither or Ender Dragon (random weapon type).
 * - Shift + Right-Click: choose which craftable 4* Prototype weapon of this type to forge.
 * - Right-Click with 50 Iron Blocks + 50 Coal Blocks: forges that 4* Prototype Weapon (can be refined R1-R5!).
 */
public class PrototypeBilletItem extends Item {
    private final WeaponType weaponType;

    public PrototypeBilletItem(WeaponType weaponType, Settings settings) {
        super(settings);
        this.weaponType = weaponType;
    }

    public WeaponType getWeaponType() {
        return weaponType;
    }

    public List<WeaponDef> getCraftableOptions() {
        List<WeaponDef> list = new ArrayList<>();
        for (WeaponDef def : WeaponRegistry.all()) {
            if (def.weaponType() == weaponType && def.craftableWithBillet()) {
                list.add(def);
            }
        }
        if (list.isEmpty()) {
            list.add(WeaponRegistry.craftableFor(weaponType));
        }
        return list;
    }

    public WeaponDef getSelectedPrototype(ItemStack stack) {
        List<WeaponDef> opts = getCraftableOptions();
        NbtComponent comp = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (comp != null) {
            int idx = comp.copyNbt().getInt("protoIdx");
            return opts.get(Math.floorMod(idx, opts.size()));
        }
        return opts.get(0);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient && user instanceof ServerPlayerEntity sp) {
            List<WeaponDef> opts = getCraftableOptions();
            if (user.isSneaking()) {
                int cur = 0;
                NbtComponent comp = stack.get(DataComponentTypes.CUSTOM_DATA);
                if (comp != null) cur = comp.copyNbt().getInt("protoIdx");
                int next = (cur + 1) % opts.size();
                NbtCompound nbt = new NbtCompound();
                nbt.putInt("protoIdx", next);
                stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(nbt));
                WeaponDef picked = opts.get(next);
                sp.sendMessage(Text.literal("Selected Prototype: " + picked.displayName() + " (" + (next + 1) + "/" + opts.size() + ")")
                        .styled(s -> s.withColor(0xC074FF)), true);
                return TypedActionResult.success(stack, false);
            }

            int reqIron = MinecraftProgressionMaterials.PROTOTYPE_IRON_BLOCKS;
            int reqCoal = MinecraftProgressionMaterials.PROTOTYPE_COAL_BLOCKS;
            if (!sp.isCreative()) {
                int iron = GenshinServerHandler.countItem(sp.getInventory(), Items.IRON_BLOCK);
                int coal = GenshinServerHandler.countItem(sp.getInventory(), Items.COAL_BLOCK);
                if (iron < reqIron || coal < reqCoal) {
                    sp.sendMessage(Text.literal("Forging Prototype requires 1 Billet + " + reqIron + " Iron Blocks (have "
                            + iron + ") + " + reqCoal + " Coal Blocks (have " + coal + ")!")
                            .styled(s -> s.withColor(0xFF7766)), false);
                    return TypedActionResult.fail(stack);
                }
                GenshinServerHandler.consumeItem(sp.getInventory(), Items.IRON_BLOCK, reqIron);
                GenshinServerHandler.consumeItem(sp.getInventory(), Items.COAL_BLOCK, reqCoal);
                stack.decrement(1);
            }

            WeaponDef forged = getSelectedPrototype(stack);
            PlayerGenshinData data = GenshinAttachments.getPlayerData(sp);
            WeaponInstance inst = WeaponInstance.createNew(forged.id());
            data.weapons.put(inst.uuid, inst);
            world.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    SoundEvents.BLOCK_ANVIL_USE, SoundCategory.PLAYERS, 1.0f, 1.15f);
            sp.sendMessage(Text.literal("★ Forged 4★ Prototype Weapon: " + forged.displayName()
                    + "! Equip or Refine it in [C] -> Weapons!").styled(s -> s.withColor(0xD499FF)), false);
            PartyManager.syncToClient(sp);
            return TypedActionResult.success(stack, false);
        }
        return TypedActionResult.success(stack, world.isClient());
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        WeaponDef target = getSelectedPrototype(stack);
        tooltip.add(Text.literal("Target Prototype: " + target.displayName() + " (4★ " + weaponType.displayName() + ")")
                .styled(s -> s.withColor(0xC074FF)));
        tooltip.add(Text.literal("Right-Click with 50 Iron Blocks + 50 Coal Blocks to Forge!")
                .styled(s -> s.withColor(0xFFD966)));
        tooltip.add(Text.literal("Shift + Right-Click: switch Prototype recipe · Forged duplicates can Refine R1-R5")
                .styled(s -> s.withColor(0x99E6FF)));
    }
}
