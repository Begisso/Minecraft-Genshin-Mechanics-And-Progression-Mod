package com.genshincraft.mixin;

import com.genshincraft.inventory.StackLimitRules;
import net.minecraft.core.component.DataComponents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Lifts DataComponents.MAX_STACK_SIZE's hardcoded `ExtraCodecs.intRange(1, 99)` codec ceiling. */
@Mixin(DataComponents.class)
public abstract class DataComponentsMixin {
    @ModifyConstant(
            method = "lambda$static$1(Lnet/minecraft/core/component/DataComponentType$Builder;)Lnet/minecraft/core/component/DataComponentType$Builder;",
            constant = @Constant(intValue = 99)
    )
    private static int genshincraft$liftMaxStackComponentLimit(int original) {
        return StackLimitRules.UNLIMITED_MAX_STACK_SIZE;
    }
}
