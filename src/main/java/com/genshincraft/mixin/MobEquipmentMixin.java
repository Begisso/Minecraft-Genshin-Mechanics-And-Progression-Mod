package com.genshincraft.mixin;

import com.genshincraft.item.ElementalShieldItem;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.illager.AbstractIllager;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Gives naturally-spawning humanoid hostile mobs a vanilla-equipment-rate chance to spawn
 * wielding any of the 7 Elemental Shields (including vanilla Dendro Shield!) in their offhand!
 */
@Mixin(Mob.class)
public abstract class MobEquipmentMixin {

    @Inject(method = "populateDefaultEquipmentSlots", at = @At("TAIL"))
    private void genshincraft$equipRandomElementalShield(RandomSource random, DifficultyInstance difficulty, CallbackInfo ci) {
        Mob self = (Mob) (Object) this;
        if (!(self instanceof Zombie || self instanceof AbstractSkeleton
                || self instanceof AbstractPiglin || self instanceof AbstractIllager)) {
            return;
        }
        if (!self.getItemBySlot(EquipmentSlot.OFFHAND).isEmpty()) {
            return;
        }
        // Matches vanilla Mob equipment spawn scaling (~8%-15%, boosted to 45% during Weekly Abyssal Moon!)
        boolean abyssMoon = self.level() instanceof net.minecraft.server.level.ServerLevel sw
                && com.genshincraft.world.AbyssalMoonManager.isAbyssalMoonActive(sw);
        float chance = abyssMoon ? 0.45f : (0.08f + 0.07f * difficulty.getSpecialMultiplier());
        if (random.nextFloat() < chance) {
            Item shield = (abyssMoon && random.nextFloat() < 0.35f)
                    ? com.genshincraft.item.ModItems.ABYSSAL_SHIELD
                    : ElementalShieldItem.pickRandomShieldForMob(self, random);
            self.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(shield));
        }
    }
}
