package com.genshincraft.mixin;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.world.WorldGenPlantTracker;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Completely halts ALL mob actions while Frozen by Cryo + Hydro (Witch potion drinking/throwing,
 * Creeper swelling/exploding, Enderman/Shulker teleporting, Spellcaster casting, Blaze/Guardian attacks,
 * Slime jumping, item usage, movement, and rotation) by bypassing subclass {@code tick()} / {@code rideTick()}
 * and running only minimal base housekeeping ({@code baseTick()}) so damage flashes and effects still clear cleanly.
 * Never affects Freeze-immune Bosses (Ender Dragon, Wither, Warden, Elder Guardian).
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {

    @Unique
    private static boolean genshincraft$handleFrozenMobTick(Entity entity) {
        if (!(entity instanceof Mob mob) || mob.isDeadOrDying()) return false;
        AuraState aura = GenshinAttachments.getAuraIfPresent(mob);
        if (aura == null || !aura.isFrozen() || ElementalCombatEngine.isFreezeImmune(mob)) return false;

        mob.getNavigation().stop();
        mob.setJumping(false);
        mob.setDeltaMovement(Vec3.ZERO);
        mob.xxa = 0f;
        mob.yya = 0f;
        mob.zza = 0f;
        mob.setYRot(mob.yRotO);
        mob.setXRot(mob.xRotO);
        mob.yHeadRot = mob.yHeadRotO;
        mob.yBodyRot = mob.yBodyRotO;
        if (mob.isUsingItem()) {
            mob.stopUsingItem();
        }
        // Keep hurtTime, damageCooldownTime, fire, and status effects ticking without executing ANY mob action/AI!
        mob.baseTick();
        return true;
    }

    @Redirect(
            method = "tickNonPassenger",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V")
    )
    private void genshincraft$freezeMobTick(Entity entity) {
        if (!com.genshincraft.world.AbyssalMoonManager.tickEmergingMob(entity)
                && !genshincraft$handleFrozenMobTick(entity)) {
            entity.tick();
        }
    }

    @Redirect(
            method = "tickPassenger",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;rideTick()V")
    )
    private void genshincraft$freezeMobRideTick(Entity entity) {
        if (!genshincraft$handleFrozenMobTick(entity)) {
            entity.rideTick();
        }
    }

    @Inject(method = "addFreshEntity", at = @At("HEAD"))
    private void genshincraft$tagWorldGenPlantDrops(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        ServerLevel self = (ServerLevel) (Object) this;
        if (entity instanceof ItemEntity ie) {
            WorldGenPlantTracker.tagSpawnedItemIfFromWorldGenPlant(self, ie);
        } else if (entity instanceof Mob mob) {
            // Attach vanilla Vex summons spawned by an Evoker Local Legend (e.g. Potapo) to the SAME single Local Legend encounter!
            if (mob instanceof net.minecraft.world.entity.monster.Vex vex
                    && vex.getOwner() != null
                    && com.genshincraft.world.LocalLegendManager.isLocalLegend(vex.getOwner())) {
                com.genshincraft.world.LocalLegendManager.registerLegendSummon(self, vex.getOwner(), vex);
            }
            com.genshincraft.world.AbyssalMoonManager.onMobSpawned(self, mob);
        }
    }
}
