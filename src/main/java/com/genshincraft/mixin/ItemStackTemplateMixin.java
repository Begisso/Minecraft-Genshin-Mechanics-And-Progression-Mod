package com.genshincraft.mixin;

import com.genshincraft.inventory.StackLimitRules;
import net.minecraft.world.item.ItemStackTemplate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Lifts ItemStackTemplate.MAP_CODEC's hardcoded `ExtraCodecs.intRange(1, 99)` count ceiling. */
@Mixin(ItemStackTemplate.class)
public abstract class ItemStackTemplateMixin {
    @ModifyConstant(
            method = "lambda$static$0(Lcom/mojang/serialization/codecs/RecordCodecBuilder$Instance;)Lcom/mojang/datafixers/kinds/App;",
            constant = @Constant(intValue = 99)
    )
    private static int genshincraft$liftTemplateCodecCountLimit(int original) {
        return StackLimitRules.UNLIMITED_MAX_STACK_SIZE;
    }
}
