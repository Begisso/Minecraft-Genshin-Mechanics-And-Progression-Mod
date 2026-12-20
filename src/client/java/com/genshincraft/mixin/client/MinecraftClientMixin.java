package com.genshincraft.mixin.client;

import com.genshincraft.item.CharacterSlotItem;
import com.genshincraft.network.GenshinNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Enables authentic Genshin Impact controls while holding Party Character slots 1-4:
 * - E casts Elemental Skill (press B for Minecraft Bag/Inventory or switch to slots 5-9!)
 * - Q casts Elemental Burst (Ultimate!)
 * - Left-click (tap = Normal Attack, hold = Charged Attack) suppresses vanilla block-breaking!
 */
@Mixin(Minecraft.class)
public abstract class MinecraftClientMixin {
    @Shadow
    @Nullable
    public LocalPlayer player;

    @Shadow
    @Final
    public Gui gui;

    @Shadow
    @Final
    public Options options;

    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    private void genshincraft$interceptEAndQOnCharacterSlot(CallbackInfo ci) {
        if (this.player == null || this.gui.screen() != null) return;
        int slot = this.player.getInventory().getSelectedSlot();
        ItemStack held = this.player.getInventory().getItem(slot);
        if (slot >= 0 && slot < 4 && held.getItem() instanceof CharacterSlotItem) {
            while (this.options.keyInventory.consumeClick()) {
                ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.SKILL));
            }
            while (this.options.keyDrop.consumeClick()) {
                ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.BURST));
            }
        }
    }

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
