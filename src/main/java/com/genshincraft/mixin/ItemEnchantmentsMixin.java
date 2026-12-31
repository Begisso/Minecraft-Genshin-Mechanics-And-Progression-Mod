package com.genshincraft.mixin;

import com.genshincraft.enchantment.EnchantmentDescriptions;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/**
 * Appends live, level-scaled enchantment descriptions directly underneath every enchantment
 * when hovering ANY enchanted gear ({@code DataComponents.ENCHANTMENTS}) OR Enchanted Book
 * ({@code DataComponents.STORED_ENCHANTMENTS}) across all inventories, chests, anvils, and traders!
 */
@Mixin(ItemEnchantments.class)
public abstract class ItemEnchantmentsMixin {

    @Shadow
    @Final
    Object2IntOpenHashMap<Holder<Enchantment>> enchantments;

    @Shadow
    private static <T> HolderSet<T> getTagOrEmpty(HolderLookup.Provider registries,
                                                  ResourceKey<net.minecraft.core.Registry<T>> registryKey,
                                                  TagKey<T> tagKey) {
        throw new AssertionError();
    }

    @Inject(method = "addToTooltip", at = @At("HEAD"), cancellable = true)
    private void genshincraft$renderEnchantmentDescriptions(Item.TooltipContext context,
                                                            Consumer<Component> consumer,
                                                            TooltipFlag flag,
                                                            DataComponentGetter components,
                                                            CallbackInfo ci) {
        if (this.enchantments.isEmpty()) return;

        HolderLookup.Provider registries = context.registries();
        HolderSet<Enchantment> tooltipOrder = getTagOrEmpty(registries, Registries.ENCHANTMENT, EnchantmentTags.TOOLTIP_ORDER);

        for (Holder<Enchantment> holder : tooltipOrder) {
            int lv = this.enchantments.getInt(holder);
            if (lv > 0) {
                consumer.accept(Enchantment.getFullname(holder, lv));
                Component descLine = EnchantmentDescriptions.formatTooltipLine(holder, lv);
                if (descLine != null) {
                    consumer.accept(descLine);
                }
            }
        }

        for (Object2IntMap.Entry<Holder<Enchantment>> entry : this.enchantments.object2IntEntrySet()) {
            Holder<Enchantment> holder = entry.getKey();
            if (!tooltipOrder.contains(holder)) {
                int lv = entry.getIntValue();
                if (lv > 0) {
                    consumer.accept(Enchantment.getFullname(holder, lv));
                    Component descLine = EnchantmentDescriptions.formatTooltipLine(holder, lv);
                    if (descLine != null) {
                        consumer.accept(descLine);
                    }
                }
            }
        }

        ci.cancel();
    }
}
