package com.genshincraft.item;

import com.genshincraft.character.CharacterSpecialPassives;
import com.genshincraft.character.WeaponType;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.economy.MinecraftProgressionMaterials;
import com.genshincraft.enchantment.AnvilAndXpRules;
import com.genshincraft.network.GenshinServerHandler;
import com.genshincraft.party.PartyManager;
import com.genshincraft.sound.GenshinSounds;
import com.genshincraft.weapon.WeaponDef;
import com.genshincraft.weapon.WeaponInstance;
import com.genshincraft.weapon.WeaponRegistry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class PrototypeBilletItem extends Item {
    private final WeaponType weaponType;

    public PrototypeBilletItem(WeaponType weaponType, Properties properties) {
        super(properties);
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
        CustomData comp = stack.get(DataComponents.CUSTOM_DATA);
        if (comp != null) {
            int idx = comp.copyTag().getIntOr("protoIdx", 0);
            return opts.get(Math.floorMod(idx, opts.size()));
        }
        return opts.get(0);
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!level.isClientSide() && user instanceof ServerPlayer sp) {
            List<WeaponDef> opts = getCraftableOptions();
            if (user.isShiftKeyDown()) {
                int cur = 0;
                CustomData comp = stack.get(DataComponents.CUSTOM_DATA);
                if (comp != null) cur = comp.copyTag().getIntOr("protoIdx", 0);
                int next = (cur + 1) % opts.size();
                CompoundTag nbt = new CompoundTag();
                nbt.putInt("protoIdx", next);
                stack.set(DataComponents.CUSTOM_DATA, CustomData.of(nbt));
                WeaponDef picked = opts.get(next);
                sp.sendOverlayMessage(Component.literal("Selected Prototype: " + picked.displayName() + " (" + (next + 1) + "/" + opts.size() + ")")
                        .withStyle(s -> s.withColor(0xC074FF)));
                return InteractionResult.SUCCESS;
            }

            PlayerGenshinData data = GenshinAttachments.getPlayerData(sp);
            boolean hasDiluc = CharacterSpecialPassives.hasDilucForgePassive(data);
            int reqIron = AnvilAndXpRules.billetForgeBlockCost(MinecraftProgressionMaterials.PROTOTYPE_IRON_BLOCKS, hasDiluc);
            int reqCoal = AnvilAndXpRules.billetForgeBlockCost(MinecraftProgressionMaterials.PROTOTYPE_COAL_BLOCKS, hasDiluc);
            if (!sp.isCreative()) {
                int iron = GenshinServerHandler.countItem(sp.getInventory(), Items.IRON_BLOCK);
                int coal = GenshinServerHandler.countItem(sp.getInventory(), Items.COAL_BLOCK);
                if (iron < reqIron || coal < reqCoal) {
                    String dilucNote = hasDiluc ? " (Diluc Passive -40%!)" : "";
                    sp.sendSystemMessage(Component.literal("Forging Prototype requires 1 Billet + " + reqIron + " Iron Blocks (have "
                            + iron + ") + " + reqCoal + " Coal Blocks (have " + coal + ")" + dilucNote + "!")
                            .withStyle(s -> s.withColor(0xFF7766)));
                    return InteractionResult.FAIL;
                }
                GenshinServerHandler.consumeItem(sp.getInventory(), Items.IRON_BLOCK, reqIron);
                GenshinServerHandler.consumeItem(sp.getInventory(), Items.COAL_BLOCK, reqCoal);
                stack.shrink(1);
            }

            WeaponDef forged = getSelectedPrototype(stack);
            WeaponInstance inst = WeaponInstance.createNew(forged.id());
            data.weapons.put(inst.uuid, inst);
            GenshinSounds.play((net.minecraft.server.level.ServerLevel) level, sp.getX(), sp.getY() + 1.0, sp.getZ(),
                    GenshinSounds.WORLD_BILLET_FORGE, SoundSource.PLAYERS, 0.95f, 1.0f);
            String discountMsg = hasDiluc ? (" [✦ Diluc Passive: " + reqIron + " Iron & " + reqCoal + " Coal Blocks!]") : "";
            sp.sendSystemMessage(Component.literal("★ Forged 4★ Prototype Weapon: " + forged.displayName()
                    + discountMsg + " Equip or Refine it in [C] -> Weapons!").withStyle(s -> s.withColor(0xD499FF)));
            PartyManager.syncToClient(sp);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        WeaponDef target = getSelectedPrototype(stack);
        int baseIron = MinecraftProgressionMaterials.PROTOTYPE_IRON_BLOCKS;
        int baseCoal = MinecraftProgressionMaterials.PROTOTYPE_COAL_BLOCKS;
        int dilucIron = AnvilAndXpRules.billetForgeBlockCost(baseIron, true);
        int dilucCoal = AnvilAndXpRules.billetForgeBlockCost(baseCoal, true);
        tooltip.accept(Component.literal("Target Prototype: " + target.displayName() + " (4★ " + weaponType.displayName() + ")")
                .withStyle(s -> s.withColor(0xC074FF)));
        tooltip.accept(Component.literal("Right-Click with " + baseIron + " Iron Blocks + " + baseCoal
                + " Coal Blocks to Forge! (" + dilucIron + " each with Diluc in party)")
                .withStyle(s -> s.withColor(0xFFD966)));
        tooltip.accept(Component.literal("Shift + Right-Click: switch Prototype recipe · Forged duplicates can Refine R1-R5")
                .withStyle(s -> s.withColor(0x99E6FF)));
    }
}
