package com.genshincraft.mixin;

import com.genshincraft.element.Element;
import com.genshincraft.enchantment.ElementalArrowAccess;
import com.genshincraft.enchantment.ElementalEnchantments;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tags arrows fired from Bows enchanted with GenshinCraft's 8 Elemental Arrow enchantments. */
@Mixin(ProjectileWeaponItem.class)
public abstract class ProjectileWeaponItemMixin {
    @Inject(method = "createProjectile", at = @At("RETURN"))
    private void genshincraft$tagElementalArrow(Level level, LivingEntity shooter, ItemStack weapon,
                                                ItemStack ammo, boolean isCrit,
                                                CallbackInfoReturnable<Projectile> cir) {
        Projectile proj = cir.getReturnValue();
        if (proj instanceof ElementalArrowAccess access) {
            Element el = ElementalEnchantments.detectBowArrowElement(weapon);
            if (el != null) {
                access.genshincraft$setArrowElement(el);
            }
        }
    }
}
