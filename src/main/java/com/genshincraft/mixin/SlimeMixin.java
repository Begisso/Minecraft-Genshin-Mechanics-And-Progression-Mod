package com.genshincraft.mixin;

import com.genshincraft.element.Element;
import com.genshincraft.entity.ElementalSlimeAccess;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.monster.cubemob.AbstractCubeMob;
import net.minecraft.world.entity.monster.cubemob.MagmaCube;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Adds multi-elemental Slime variants across ALL 9 Elements (Pyro, Hydro, Cryo, Electro, Anemo, Geo, Dendro, Photo, Abyss)
 * to vanilla {@link Slime}s while keeping Magma Cubes Pyro and keeping normal Slimeball loot drops untouched!
 */
@Mixin(AbstractCubeMob.class)
public abstract class SlimeMixin implements ElementalSlimeAccess {
    @Unique
    private static final EntityDataAccessor<String> GENSHINCRAFT_SLIME_ELEMENT =
            SynchedEntityData.defineId(AbstractCubeMob.class, EntityDataSerializers.STRING);

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void genshincraft$defineSlimeElementData(SynchedEntityData.Builder builder, CallbackInfo ci) {
        builder.define(GENSHINCRAFT_SLIME_ELEMENT, "");
    }

    @Override
    public boolean genshincraft$hasAssignedSlimeElement() {
        AbstractCubeMob self = (AbstractCubeMob) (Object) this;
        if (self instanceof MagmaCube) return true;
        String id = self.getEntityData().get(GENSHINCRAFT_SLIME_ELEMENT);
        return id != null && !id.isEmpty();
    }

    @Override
    public Element genshincraft$getSlimeElement() {
        AbstractCubeMob self = (AbstractCubeMob) (Object) this;
        if (self instanceof MagmaCube) return Element.PYRO;
        String id = self.getEntityData().get(GENSHINCRAFT_SLIME_ELEMENT);
        if (id == null || id.isEmpty()) return Element.DENDRO;
        Element el = Element.fromId(id);
        return el == Element.PHYSICAL ? Element.DENDRO : el;
    }

    @Override
    public void genshincraft$setSlimeElement(Element element) {
        AbstractCubeMob self = (AbstractCubeMob) (Object) this;
        if (self instanceof MagmaCube) return;
        Element safe = (element == null || element == Element.PHYSICAL) ? Element.DENDRO : element;
        self.getEntityData().set(GENSHINCRAFT_SLIME_ELEMENT, safe.id());
    }

    @Inject(method = "finalizeSpawn", at = @At("TAIL"))
    private void genshincraft$assignSlimeElementOnSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                                        EntitySpawnReason reason, SpawnGroupData data,
                                                        CallbackInfoReturnable<SpawnGroupData> cir) {
        AbstractCubeMob self = (AbstractCubeMob) (Object) this;
        if (!(self instanceof Slime) || self instanceof MagmaCube) return;
        if (!genshincraft$hasAssignedSlimeElement()) {
            Element[] nine = Element.nineElements();
            Element chosen = nine[self.getRandom().nextInt(nine.length)];
            genshincraft$setSlimeElement(chosen);
        }
    }

    @Inject(method = "setUpSplitCube", at = @At("TAIL"))
    private void genshincraft$copyElementToSplitChild(AbstractCubeMob child, int size, float xOff, float zOff, CallbackInfo ci) {
        AbstractCubeMob self = (AbstractCubeMob) (Object) this;
        if (self instanceof Slime && !(self instanceof MagmaCube)) {
            if (child instanceof ElementalSlimeAccess childAcc && this.genshincraft$hasAssignedSlimeElement()) {
                childAcc.genshincraft$setSlimeElement(this.genshincraft$getSlimeElement());
            }
        }
        if (self.level() instanceof ServerLevel sw && com.genshincraft.world.LocalLegendManager.isLocalLegend(self)) {
            com.genshincraft.world.LocalLegendManager.registerSlimeSplitChild(sw, self, child);
        }
    }

    @Inject(method = "remove", at = @At("TAIL"))
    private void genshincraft$finishLocalLegendSlimeSplit(net.minecraft.world.entity.Entity.RemovalReason reason, CallbackInfo ci) {
        AbstractCubeMob self = (AbstractCubeMob) (Object) this;
        if (self.level() instanceof ServerLevel sw
                && self.getSize() > 1
                && (reason == net.minecraft.world.entity.Entity.RemovalReason.KILLED || self.isDeadOrDying())
                && com.genshincraft.world.LocalLegendManager.isLocalLegend(self)) {
            com.genshincraft.world.LocalLegendManager.onSlimeSplitComplete(sw, self);
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void genshincraft$ensureSplitSlimeElement(CallbackInfo ci) {
        AbstractCubeMob self = (AbstractCubeMob) (Object) this;
        if (!(self instanceof Slime) || self instanceof MagmaCube) return;
        if (!(self.level() instanceof ServerLevel sw)) return;
        if (!genshincraft$hasAssignedSlimeElement()) {
            // Inherit from nearby parent/sibling slime when splitting, otherwise pick randomly across all 9 elements!
            List<Slime> near = sw.getEntitiesOfClass(Slime.class, self.getBoundingBox().inflate(2.5),
                    s -> s != self && s instanceof ElementalSlimeAccess acc && acc.genshincraft$hasAssignedSlimeElement());
            if (!near.isEmpty()) {
                genshincraft$setSlimeElement(((ElementalSlimeAccess) near.get(0)).genshincraft$getSlimeElement());
            } else {
                Element[] nine = Element.nineElements();
                genshincraft$setSlimeElement(nine[self.getRandom().nextInt(nine.length)]);
            }
        }
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void genshincraft$saveSlimeElement(ValueOutput output, CallbackInfo ci) {
        AbstractCubeMob self = (AbstractCubeMob) (Object) this;
        if (!(self instanceof Slime) || self instanceof MagmaCube) return;
        String id = self.getEntityData().get(GENSHINCRAFT_SLIME_ELEMENT);
        if (id != null && !id.isEmpty()) {
            output.putString("genshincraft_slime_el", id);
        }
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void genshincraft$loadSlimeElement(ValueInput input, CallbackInfo ci) {
        AbstractCubeMob self = (AbstractCubeMob) (Object) this;
        if (!(self instanceof Slime) || self instanceof MagmaCube) return;
        String id = input.getStringOr("genshincraft_slime_el", "");
        if (!id.isEmpty()) {
            self.getEntityData().set(GENSHINCRAFT_SLIME_ELEMENT, id);
        }
    }
}
