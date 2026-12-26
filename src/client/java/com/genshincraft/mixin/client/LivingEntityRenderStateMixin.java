package com.genshincraft.mixin.client;

import com.genshincraft.client.FrozenRenderStateAccess;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LivingEntityRenderState.class)
public abstract class LivingEntityRenderStateMixin implements FrozenRenderStateAccess {
    @Unique
    private boolean genshincraft$frozen = false;
    @Unique
    private boolean genshincraft$rooted = false;
    @Unique
    private int genshincraft$statusFlags = 0;
    @Unique
    private int genshincraft$slimeTintRgb = 0;
    @Unique
    private String genshincraft$slimeElementId = "";

    @Override
    public boolean genshincraft$isFrozen() {
        return this.genshincraft$frozen;
    }

    @Override
    public void genshincraft$setFrozen(boolean frozen) {
        this.genshincraft$frozen = frozen;
    }

    @Override
    public boolean genshincraft$isRooted() {
        return this.genshincraft$rooted;
    }

    @Override
    public void genshincraft$setRooted(boolean rooted) {
        this.genshincraft$rooted = rooted;
    }

    @Override
    public int genshincraft$getStatusFlags() {
        return this.genshincraft$statusFlags;
    }

    @Override
    public void genshincraft$setStatusFlags(int flags) {
        this.genshincraft$statusFlags = flags;
    }

    @Override
    public int genshincraft$getSlimeTintRgb() {
        return this.genshincraft$slimeTintRgb;
    }

    @Override
    public void genshincraft$setSlimeTintRgb(int rgb) {
        this.genshincraft$slimeTintRgb = rgb;
    }

    @Override
    public String genshincraft$getSlimeElementId() {
        return this.genshincraft$slimeElementId;
    }

    @Override
    public void genshincraft$setSlimeElementId(String elementId) {
        this.genshincraft$slimeElementId = elementId == null ? "" : elementId;
    }
}
