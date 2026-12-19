package com.genshincraft.mixin.client;

import com.genshincraft.item.CharacterSlotItem;
import com.genshincraft.network.GenshinNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.GameOptions;
import net.minecraft.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Enables authentic Genshin Impact controls while holding Party Character slots 1-4:
 * - E casts Elemental Skill (instead of opening vanilla inventory; press B for Bag/Inventory or switch to slot 5-9!)
 * - Left-click (tap = Normal Attack, hold = Charged Attack) cancels vanilla block-breaking swing!
 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Shadow
    @Nullable
    public ClientPlayerEntity player;

    @Shadow
    @Nullable
    public Screen currentScreen;

    @Shadow
    @Final
    public GameOptions options;

    @Inject(method = "handleInputEvents", at = @At("HEAD"))
    private void genshincraft$interceptEForElementalSkill(CallbackInfo ci) {
        if (this.player == null || this.currentScreen != null) return;
        int slot = this.player.getInventory().selectedSlot;
        ItemStack held = this.player.getInventory().getStack(slot);
        if (slot >= 0 && slot < 4 && held.getItem() instanceof CharacterSlotItem) {
            while (this.options.inventoryKey.wasPressed()) {
                ClientPlayNetworking.send(new GenshinNetworking.CastAbilityPayload(GenshinNetworking.CastAbilityPayload.SKILL));
            }
        }
    }

    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void genshincraft$overrideVanillaSwingOnCharacterSlot(CallbackInfoReturnable<Boolean> cir) {
        if (this.player == null || this.currentScreen != null) return;
        int slot = this.player.getInventory().selectedSlot;
        ItemStack held = this.player.getInventory().getStack(slot);
        if (slot >= 0 && slot < 4 && held.getItem() instanceof CharacterSlotItem) {
            // Suppress vanilla block-hit/digging so Left-Click & Hold Left-Click belong purely to Genshin combat!
            cir.setReturnValue(false);
        }
    }
}
