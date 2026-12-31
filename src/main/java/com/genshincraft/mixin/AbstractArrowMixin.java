package com.genshincraft.mixin;

import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.enchantment.ElementalArrowAccess;
import com.genshincraft.enchantment.ElementalEnchantments;
import com.genshincraft.enchantment.GenshinCustomEnchantments;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Powers GenshinCraft's 8 Bow Elemental Arrow enchantments AND custom ranged enchantments
 * (Sniper, Volley, Homing Shot, Explosive Shot):
 * - Emits elemental trail particles in flight (and freezes water underneath flying Cryo Arrows!)
 * - Applies Volley fan arrows & Sniper velocity on first flight tick
 * - Steers Homing Shot arrows gently toward hostile targets
 * - Applies elemental gauge + reactions + Explosive Shot on impact
 */
@Mixin(AbstractArrow.class)
public abstract class AbstractArrowMixin implements ElementalArrowAccess {
    @Shadow
    protected abstract boolean isInGround();

    @Unique
    private Element genshincraft$arrowElement = null;

    @Unique
    private int genshincraft$lastHandledTargetId = Integer.MIN_VALUE;

    @Unique
    private boolean genshincraft$volleyChild = false;

    @Unique
    private boolean genshincraft$firstFlightHandled = false;

    @Unique
    private boolean genshincraft$explosiveTriggered = false;

    @Override
    public Element genshincraft$getArrowElement() {
        return this.genshincraft$arrowElement;
    }

    @Override
    public void genshincraft$setArrowElement(Element element) {
        this.genshincraft$arrowElement = element;
    }

    @Override
    public boolean genshincraft$markTargetHitHandled(int entityId) {
        if (this.genshincraft$lastHandledTargetId == entityId) {
            return false;
        }
        this.genshincraft$lastHandledTargetId = entityId;
        return true;
    }

    @Override
    public boolean genshincraft$isVolleyChild() {
        return this.genshincraft$volleyChild;
    }

    @Override
    public void genshincraft$setVolleyChild(boolean child) {
        this.genshincraft$volleyChild = child;
    }

    @Override
    public boolean genshincraft$markExplosiveTriggered() {
        if (this.genshincraft$explosiveTriggered) return false;
        this.genshincraft$explosiveTriggered = true;
        return true;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void genshincraft$tickElementalArrowTrailAndCryoFreeze(CallbackInfo ci) {
        if (this.isInGround()) return;
        AbstractArrow self = (AbstractArrow) (Object) this;
        if (!(self.level() instanceof ServerLevel sw)) return;

        if (!this.genshincraft$firstFlightHandled) {
            this.genshincraft$firstFlightHandled = true;
            GenshinCustomEnchantments.onArrowFirstFlightTick(sw, self);
        }
        GenshinCustomEnchantments.tickHomingArrow(sw, self);

        Element el = ElementalEnchantments.resolveArrowElement(self);
        if (el == null) return;
        if (self.tickCount % 2 == 0) {
            ElementalCombatEngine.spawnElementParticles(sw, self.getX(), self.getY(), self.getZ(), el, 2);
        }
        if (el == Element.CRYO) {
            ElementalCombatEngine.freezeWaterLayerAround(sw, self.getX(), self.getY() - 0.4, self.getZ(), 1);
        }
    }

    @Inject(method = "onHitEntity", at = @At("TAIL"))
    private void genshincraft$applyElementalArrowOnEntityHit(EntityHitResult hit, CallbackInfo ci) {
        if (hit == null) return;
        AbstractArrow self = (AbstractArrow) (Object) this;
        if (!(self.level() instanceof ServerLevel sw)) return;
        Element el = ElementalEnchantments.resolveArrowElement(self);
        if (el != null && hit.getEntity() instanceof LivingEntity target) {
            // Safe deduplicated fallback (per-arrow+target ICD key prevents double-applying after hurtServer!)
            ElementalEnchantments.applyArrowHitElement(sw, self, target, el);
        }
    }

    @Inject(method = "onHitBlock", at = @At("TAIL"))
    private void genshincraft$applyElementalArrowOnBlockHit(BlockHitResult hit, CallbackInfo ci) {
        if (hit == null) return;
        AbstractArrow self = (AbstractArrow) (Object) this;
        if (!(self.level() instanceof ServerLevel sw)) return;
        var loc = hit.getLocation();
        ItemStack bow = self.getWeaponItem();
        int expLv = GenshinCustomEnchantments.getLevel(bow, "explosive_arrow");
        if (expLv > 0) {
            GenshinCustomEnchantments.triggerExplosiveArrow(sw, self, loc, expLv);
        }
        Element el = ElementalEnchantments.resolveArrowElement(self);
        if (el == null) return;
        ElementalCombatEngine.spawnElementParticles(sw, loc.x, loc.y + 0.15, loc.z, el, 6);
        if (el == Element.CRYO) {
            ElementalCombatEngine.freezeWaterLayerAround(sw, loc.x, loc.y, loc.z, 2);
        }
    }
}
