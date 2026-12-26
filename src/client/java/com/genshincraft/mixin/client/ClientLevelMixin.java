package com.genshincraft.mixin.client;

import com.genshincraft.client.ClientGenshinState;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Freezes client-side mob tick animations (Creeper puffing/swelling, Witch drinking particles,
 * Guardian beam ticks, Blaze smoke, limb/head animations) solid while Frozen by Cryo + Hydro.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {

    @Unique
    private static boolean genshincraft$handleFrozenClientMob(Entity entity) {
        if (!(entity instanceof Mob mob) || mob.isDeadOrDying()) return false;
        if (!ClientGenshinState.isEntityFrozen(mob.getId())) return false;

        mob.setDeltaMovement(Vec3.ZERO);
        mob.xxa = 0f;
        mob.yya = 0f;
        mob.zza = 0f;
        mob.setYRot(mob.yRotO);
        mob.setXRot(mob.xRotO);
        mob.yHeadRot = mob.yHeadRotO;
        mob.yBodyRot = mob.yBodyRotO;
        if (mob.hurtTime > 0) {
            mob.hurtTime--;
        }
        return true;
    }

    @Redirect(
            method = "tickNonPassenger",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V")
    )
    private void genshincraft$freezeClientMobTick(Entity entity) {
        if (!genshincraft$handleFrozenClientMob(entity)) {
            entity.tick();
        }
    }

    @Redirect(
            method = "tickPassenger",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;rideTick()V")
    )
    private void genshincraft$freezeClientMobRideTick(Entity entity) {
        if (!genshincraft$handleFrozenClientMob(entity)) {
            entity.rideTick();
        }
    }
}
