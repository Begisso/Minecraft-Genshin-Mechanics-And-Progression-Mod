package com.genshincraft.item;

import com.genshincraft.data.GenshinWorldData;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.progression.TravelerOculiProgression;
import com.genshincraft.sound.GenshinSounds;
import com.genshincraft.world.OculusWorldManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/**
 * Craftable Oculus Resonance Compass (Compass in middle + 8 Diamonds around, 3 uses!).
 * Right-click points directly to the closest uncollected Elemental Oculus in the current dimension,
 * NO MATTER THE DISTANCE, with a guiding elemental light trail + live HUD direction beacon!
 */
public class OculiCompassItem extends Item {
    public static final int MAX_USES = 3;

    public OculiCompassItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide() && player instanceof ServerPlayer sp && level instanceof ServerLevel sw) {
            if (!OculusWorldManager.isOculusSpawningAllowed(sw.dimension())) {
                sp.sendOverlayMessage(Component.literal("Oculi cannot spawn inside Domain arenas!")
                        .withStyle(s -> s.withColor(0xFFAA66)));
                return InteractionResult.FAIL;
            }
            GenshinWorldData.OculusRecord target = OculusWorldManager.locateOrManifestClosestOculus(sp);
            if (target == null) {
                sp.sendOverlayMessage(Component.literal("No Oculi resonated in this dimension yet — explore further!")
                        .withStyle(s -> s.withColor(0xFFAA66)));
                return InteractionResult.FAIL;
            }

            Element el = target.element();
            String ocName = TravelerOculiProgression.oculusName(el);
            Vec3 eye = sp.getEyePosition().add(0, -0.25, 0);
            Vec3 dest = new Vec3(target.x() + 0.5, target.y() + 0.5, target.z() + 0.5);
            Vec3 diff = dest.subtract(eye);
            double dist = diff.length();
            Vec3 dir = dist > 1e-4 ? diff.normalize() : sp.getLookAngle();
            String cardinal = cardinalDirection(diff.x, diff.z);

            // Radiant 18-block Genshin Resonance Stone guiding light ribbon pointing straight toward the Oculus!
            double beamLen = Math.min(dist, 18.0);
            for (double d = 1.2; d <= beamLen; d += 0.75) {
                Vec3 p = eye.add(dir.scale(d));
                ElementalCombatEngine.spawnElementParticles(sw, p.x, p.y, p.z, el, 2);
                sw.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0.06, 0.06, 0.06, 0.01);
            }

            GenshinSounds.play(sw, sp.getX(), sp.getY() + 1.0, sp.getZ(),
                    GenshinSounds.WORLD_COMPASS_PING, SoundSource.PLAYERS, 0.95f, 1.05f);

            // Sync live directional beacon to client HUD
            ServerPlayNetworking.send(sp, new GenshinNetworking.OculusCompassTargetPayload(
                    true, el.id(), target.x(), target.y(), target.z(), target.dimensionId()));

            // Consume 1 of 3 uses (breaks on 3rd use) unless Creative
            if (!sp.isCreative()) {
                EquipmentSlot slot = (hand == InteractionHand.MAIN_HAND) ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
                stack.hurtAndBreak(1, sp, slot);
            }
            int remaining = Math.max(0, stack.getMaxDamage() - stack.getDamageValue());
            String usesStr = sp.isCreative() ? "" : (" [" + remaining + "/" + MAX_USES + " uses left]");

            sp.sendSystemMessage(Component.literal("✦ Oculi Compass Resonance: Closest " + ocName
                    + " is " + String.format("%.0fm", dist) + " " + cardinal
                    + " (X:" + target.x() + " Y:" + target.y() + " Z:" + target.z() + ")" + usesStr)
                    .withStyle(s -> s.withColor(el.rgbColor())));
            sp.sendOverlayMessage(Component.literal("✦ Closest: " + ocName + " — "
                    + String.format("%.0fm %s", dist, cardinal) + usesStr)
                    .withStyle(s -> s.withColor(el.rgbColor())));
            sp.getCooldowns().addCooldown(stack, 20);
        }
        return InteractionResult.SUCCESS;
    }

    public static String cardinalDirection(double dx, double dz) {
        // Minecraft: -Z = North, +Z = South, +X = East, -X = West
        double angle = Math.toDegrees(Math.atan2(dx, -dz));
        if (angle < 0) angle += 360.0;
        String[] dirs = {"North", "Northeast", "East", "Southeast", "South", "Southwest", "West", "Northwest"};
        int idx = (int) Math.round(angle / 45.0) % 8;
        return dirs[idx];
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        int left = Math.max(0, stack.getMaxDamage() - stack.getDamageValue());
        tooltip.accept(Component.literal("Points to the closest Elemental Oculus — unlimited distance!")
                .withStyle(s -> s.withColor(0x66EEFF)));
        tooltip.accept(Component.literal("Uses remaining: " + left + " / " + MAX_USES)
                .withStyle(s -> s.withColor(0xFFD966)));
    }
}
