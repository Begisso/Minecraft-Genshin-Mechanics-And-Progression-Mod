package com.genshincraft.item;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.entity.ModEntities;
import com.genshincraft.entity.TrainingDummyEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/**
 * Craftable Training DPS Dummy item (Pumpkin + 2 Obsidian vertical line),
 * plus Creative-exclusive Element-Infused variants that spawn dummies with a permanent elemental aura!
 */
public class TrainingDummyItem extends Item {
    private final Element infusedElement;

    public TrainingDummyItem(Properties properties) {
        this(null, properties);
    }

    public TrainingDummyItem(Element infusedElement, Properties properties) {
        super(properties);
        this.infusedElement = (infusedElement == null || infusedElement == Element.PHYSICAL) ? null : infusedElement;
    }

    public Element infusedElement() {
        return infusedElement;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (!(level instanceof ServerLevel sw)) {
            return InteractionResult.SUCCESS;
        }
        BlockPos placePos = context.getClickedPos().relative(context.getClickedFace());
        Vec3 spawnPos = Vec3.atBottomCenterOf(placePos);
        Player player = context.getPlayer();

        TrainingDummyEntity dummy = new TrainingDummyEntity(ModEntities.TRAINING_DUMMY, sw);
        float yaw = player != null ? (player.getYRot() + 180.0f) % 360.0f : 0.0f;
        dummy.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        dummy.setYRot(yaw);
        dummy.setYHeadRot(yaw);
        dummy.yBodyRot = yaw;
        if (this.infusedElement != null) {
            dummy.setInfusedElement(this.infusedElement);
        }
        sw.addFreshEntity(dummy);

        if (this.infusedElement != null) {
            AuraState aura = GenshinAttachments.getAura(dummy);
            aura.setInnateAura(this.infusedElement, 1.0f, 0.04f);
            ElementalCombatEngine.syncEntityAura(sw, dummy, aura);
            ElementalCombatEngine.spawnElementParticles(sw, spawnPos.x, spawnPos.y + 1.0, spawnPos.z, this.infusedElement, 16);
        }

        sw.playSound(null, spawnPos.x, spawnPos.y + 0.8, spawnPos.z,
                SoundEvents.ARMOR_STAND_PLACE, SoundSource.PLAYERS, 0.9f, 0.95f);

        ItemStack stack = context.getItemInHand();
        if (player == null || !player.isCreative()) {
            stack.shrink(1);
        }
        if (player != null) {
            if (this.infusedElement != null) {
                int color = this.infusedElement.rgbColor();
                player.sendOverlayMessage(Component.literal("✦ Placed " + this.infusedElement.displayName()
                        + "-Infused Training Dummy! (Permanent Aura · RClick: Reset · Sneak+RClick: Pick Up)")
                        .withStyle(s -> s.withColor(color)));
            } else {
                player.sendOverlayMessage(Component.literal("✦ Placed Training DPS Dummy! (RClick: Reset · Sneak+RClick: Pick Up)")
                        .withStyle(s -> s.withColor(0xFFD740)));
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        if (this.infusedElement != null) {
            int color = this.infusedElement.rgbColor();
            tooltip.accept(Component.literal("✦ Creative Exclusive · Permanent " + this.infusedElement.displayName() + " Aura")
                    .withStyle(s -> s.withColor(color)));
            tooltip.accept(Component.literal("Right-Click ground to place an immortal " + this.infusedElement.displayName() + "-Infused DPS Dummy")
                    .withStyle(s -> s.withColor(0xFFD740)));
            tooltip.accept(Component.literal("Continuously reapplies " + this.infusedElement.displayName()
                    + " for reaction testing · RClick: Reset · Sneak+RClick: Pick Up")
                    .withStyle(s -> s.withColor(0xB8C4D8)));
        } else {
            tooltip.accept(Component.literal("✦ Right-Click ground to place an immortal Training DPS Dummy")
                    .withStyle(s -> s.withColor(0xFFD740)));
            tooltip.accept(Component.literal("Tracks live Total DMG & DPS · Right-Click: Reset · Sneak+RClick: Pick Up")
                    .withStyle(s -> s.withColor(0xB8C4D8)));
        }
    }
}
