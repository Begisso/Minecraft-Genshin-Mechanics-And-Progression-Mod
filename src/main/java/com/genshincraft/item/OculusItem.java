package com.genshincraft.item;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import com.genshincraft.progression.TravelerOculiProgression;
import com.genshincraft.sound.GenshinSounds;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * Collectible Elemental Oculus found inside chests across Overworld, Nether & End!
 * Right-click to absorb +1 Oculus (Shift+Right-Click absorbs the whole stack).
 */
public class OculusItem extends Item {
    public OculusItem(Properties properties) {
        super(properties);
    }

    public static Element getElement(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Element.ANEMO;
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd == null) return Element.ANEMO;
        String id = cd.copyTag().getStringOr("el", "anemo");
        Element el = Element.fromId(id);
        return el == Element.PHYSICAL ? Element.ANEMO : el;
    }

    public static void setElement(ItemStack stack, Element element) {
        Element safe = (element == null || element == Element.PHYSICAL) ? Element.ANEMO : element;
        CompoundTag tag = new CompoundTag();
        tag.putString("el", safe.id());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    public static ItemStack createStack(Element element, int count) {
        ItemStack stack = new ItemStack(ModItems.ELEMENTAL_OCULUS, Math.max(1, count));
        setElement(stack, element);
        return stack;
    }

    @Override
    public Component getName(ItemStack stack) {
        Element el = getElement(stack);
        return Component.literal(TravelerOculiProgression.oculusName(el))
                .withStyle(s -> s.withColor(el.rgbColor()));
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!level.isClientSide() && user instanceof ServerPlayer sp && level instanceof ServerLevel sw) {
            Element el = getElement(stack);
            PlayerGenshinData data = GenshinAttachments.getPlayerData(sp);
            int amount = user.isShiftKeyDown() ? stack.getCount() : 1;
            PlayerGenshinData.OculusCollectResult lastRes = null;
            boolean unlockedAny = false;
            int highestConst = 0;

            for (int i = 0; i < amount; i++) {
                lastRes = data.collectOculus(el);
                if (lastRes.unlockedTraveler()) unlockedAny = true;
                if (lastRes.newConstellation() > highestConst) highestConst = lastRes.newConstellation();
            }

            if (!sp.isCreative()) {
                stack.shrink(amount);
            }

            String ocName = TravelerOculiProgression.oculusName(el);
            boolean unlocked = data.roster.containsKey(TravelerOculiProgression.travelerIdFor(el));
            int newCount = lastRes != null ? lastRes.newCount() : data.getOculiCount(el);
            int nextTarget = TravelerOculiProgression.nextOculiMilestone(newCount, unlocked);
            String progressStr = nextTarget > 0
                    ? (" (" + newCount + "/" + nextTarget + ")")
                    : (" (" + newCount + " — MAX C6!)");

            GenshinSounds.play(sw, sp.getX(), sp.getY() + 1.0, sp.getZ(),
                    GenshinSounds.WORLD_OCULUS_COLLECT, SoundSource.PLAYERS, 0.95f, 1.05f);
            ElementalCombatEngine.spawnElementParticles(sw, sp.getX(), sp.getY() + 1.0, sp.getZ(), el, 18);
            sw.sendParticles(ParticleTypes.END_ROD, sp.getX(), sp.getY() + 1.1, sp.getZ(), 10, 0.4, 0.4, 0.4, 0.05);

            if (unlockedAny) {
                sp.sendSystemMessage(Component.literal("★ RESONATED WITH " + el.displayName().toUpperCase()
                        + "! Unlocked Traveler (" + el.displayName() + ") at " + newCount + " " + ocName + "!")
                        .withStyle(s -> s.withColor(el.rgbColor())));
                sp.sendOverlayMessage(Component.literal("★ UNLOCKED Traveler (" + el.displayName() + ")!")
                        .withStyle(s -> s.withColor(0xFFD740)));
            } else if (highestConst > 0) {
                sp.sendSystemMessage(Component.literal("★ Traveler (" + el.displayName() + ") Constellation C"
                        + highestConst + " Unlocked! (" + newCount + " " + ocName + ")")
                        .withStyle(s -> s.withColor(0xFFD740)));
                sp.sendOverlayMessage(Component.literal("★ Traveler (" + el.displayName() + ") C" + highestConst + " Unlocked!")
                        .withStyle(s -> s.withColor(0xFFD740)));
            } else {
                sp.sendOverlayMessage(Component.literal("✦ Absorbed +" + amount + " " + ocName + progressStr)
                        .withStyle(s -> s.withColor(el.rgbColor())));
            }

            GenshinNetworking.broadcastPopup(sw, sp.getX(), sp.getY() + 1.9, sp.getZ(),
                    "+" + amount + " " + ocName, el.argbColor(), true, true);
            PartyManager.enforceHotbarSlots(sp);
            PartyManager.syncToClient(sp);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        Element el = getElement(stack);
        String ocName = TravelerOculiProgression.oculusName(el);
        tooltip.accept(Component.literal("✦ Right-Click to absorb +1 " + ocName + " (Shift+RClick: whole stack)")
                .withStyle(s -> s.withColor(el.rgbColor())));
        tooltip.accept(Component.literal("20 Oculi: Unlock Traveler (" + el.displayName() + ") · 40-140: C1-C6")
                .withStyle(s -> s.withColor(0xFFD966)));
        tooltip.accept(Component.literal("Upgrades Statue of the Seven healing & teleport range")
                .withStyle(s -> s.withColor(0xB8C4D8)));
    }
}
