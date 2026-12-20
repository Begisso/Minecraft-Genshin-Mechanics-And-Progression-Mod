package com.genshincraft.mixin.client;

import com.genshincraft.client.FrozenRenderStateAccess;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LivingEntityRenderState.class)
public abstract class LivingEntityRenderStateMixin implements FrozenRenderStateAccess {
    @Unique
    private boolean genshincraft$frozen = false;

    @Override
    public boolean genshincraft$isFrozen() {
        return this.genshincraft$frozen;
    }

    @Override
    public void genshincraft$setFrozen(boolean frozen) {
        this.genshincraft$frozen = frozen;
    }
}
