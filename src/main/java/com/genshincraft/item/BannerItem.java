package com.genshincraft.item;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.gacha.BannerDef;
import com.genshincraft.gacha.BannerRegistry;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

/**
 * Exploration-discovered Wish Banner item!
 * Right-click to permanently unlock this Banner in your Wish Screen and open it immediately.
 */
public class BannerItem extends Item {
    private final String bannerId;

    public BannerItem(String bannerId, Settings settings) {
        super(settings);
        this.bannerId = bannerId;
    }

    public String getBannerId() {
        return bannerId;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient && user instanceof ServerPlayerEntity sp) {
            PlayerGenshinData data = GenshinAttachments.getPlayerData(sp);
            BannerDef banner = BannerRegistry.get(bannerId);
            boolean newlyUnlocked = data.unlockedBanners.add(banner.id());
            if (newlyUnlocked) {
                if (!sp.isCreative()) {
                    stack.decrement(1);
                }
                sp.sendMessage(Text.literal("★ Unlocked Wish Banner: " + banner.displayName() + "!")
                        .styled(s -> s.withColor(banner.themeColor() & 0xFFFFFF)), false);
                world.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                        SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.9f, 1.15f);
            } else {
                sp.sendMessage(Text.literal("Banner already unlocked! Opening " + banner.displayName() + "...")
                        .styled(s -> s.withColor(0xCCCCCC)), true);
            }
            PartyManager.syncToClient(sp);
            ServerPlayNetworking.send(sp, new GenshinNetworking.OpenScreenPayload("wish", banner.id()));
        }
        return TypedActionResult.success(stack, world.isClient());
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        BannerDef banner = BannerRegistry.get(bannerId);
        tooltip.add(Text.literal(banner.subtitle()).styled(s -> s.withColor(banner.themeColor() & 0xFFFFFF)));
        tooltip.add(Text.literal("Right-click to unlock permanently in Wish Screen!").styled(s -> s.withColor(0xA8F0A8)));
        tooltip.add(Text.literal("Found: " + banner.explorationHint()).styled(s -> s.withColor(0x999999)));
    }
}
