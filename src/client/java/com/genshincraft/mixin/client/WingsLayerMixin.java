package com.genshincraft.mixin.client;

import com.genshincraft.client.FrozenRenderStateAccess;
import com.genshincraft.inventory.ExpandedInventoryRules;
import net.minecraft.client.renderer.entity.layers.WingsLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.item.ItemStack;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Allows an Elytra equipped in GenshinCraft's dedicated Elytra slot (inventory index 115)
 * to render cleanly on the player's back even when wearing a Chestplate in the Chest armor slot!
 */
@Mixin(WingsLayer.class)
public abstract class WingsLayerMixin {
    @Redirect(
            method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/HumanoidRenderState;FF)V",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;chestEquipment:Lnet/minecraft/world/item/ItemStack;",
                    opcode = Opcodes.GETFIELD
            )
    )
    private ItemStack genshincraft$useDedicatedElytraSlotForWings(HumanoidRenderState state) {
        ItemStack chest = state.chestEquipment;
        if (ExpandedInventoryRules.isElytraItem(chest)) {
            return chest;
        }
        if (state instanceof FrozenRenderStateAccess access) {
            ItemStack dedicated = access.genshincraft$getDedicatedElytra();
            if (ExpandedInventoryRules.isElytraItem(dedicated)) {
                return dedicated;
            }
        }
        return chest;
    }
}
