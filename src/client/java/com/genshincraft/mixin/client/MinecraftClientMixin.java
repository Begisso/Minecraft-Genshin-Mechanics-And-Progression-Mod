package com.genshincraft.mixin.client;

import com.genshincraft.item.CharacterSlotItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Suppresses vanilla block-breaking / swing while holding Party Character slots 1-4
 * so Left-Click (tap = Normal Attack, hold = Charged Attack) drives Genshin combat cleanly,
 * while leaving E (Inventory), Q (Drop), and all other vanilla keys untouched!
 * Elemental Skill = R, Elemental Burst (Ultimate) = G (rebindable in Controls).
 */
@Mixin(Minecraft.class)
public abstract class MinecraftClientMixin {
    @Shadow
    @Nullable
    public LocalPlayer player;

    @Shadow
    @Final
    public Gui gui;

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void genshincraft$overrideVanillaSwingOnCharacterSlot(CallbackInfoReturnable<Boolean> cir) {
        if (this.player == null || this.gui.screen() != null) return;
        int slot = this.player.getInventory().getSelectedSlot();
        ItemStack held = this.player.getInventory().getItem(slot);
        if (slot >= 0 && slot < 4 && held.getItem() instanceof CharacterSlotItem) {
            cir.setReturnValue(false);
        }
    }
}
