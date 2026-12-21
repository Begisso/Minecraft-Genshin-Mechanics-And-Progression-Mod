package com.genshincraft.item;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.gacha.BannerDef;
import com.genshincraft.gacha.BannerRegistry;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import com.genshincraft.sound.GenshinSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.Random;
import java.util.function.Consumer;

public class BannerItem extends Item {
    private static final Random RNG = new Random();
    private final String bannerId;

    public BannerItem(String bannerId, Properties properties) {
        super(properties);
        this.bannerId = bannerId;
    }

    public String getBannerId() {
        return bannerId;
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!level.isClientSide() && user instanceof ServerPlayer sp) {
            PlayerGenshinData data = GenshinAttachments.getPlayerData(sp);
            String legacyRegion = BannerRegistry.legacyRegionFor(bannerId);
            BannerDef banner;
            if (legacyRegion != null) {
                banner = BannerRegistry.rollRandomCharacterBanner(legacyRegion, RNG);
            } else if (BannerRegistry.WEAPONS_ID.equals(bannerId)) {
                banner = BannerRegistry.rollRandomWeaponBanner(RNG);
            } else {
                banner = BannerRegistry.get(bannerId);
            }

            boolean newlyUnlocked = data.unlockedBanners.add(banner.id());
            int themeRgb = banner.themeColor() & 0xFFFFFF;
            if (newlyUnlocked) {
                if (!sp.isCreative()) {
                    stack.shrink(1);
                }
                String extra = banner.kind() == BannerDef.BannerKind.CHARACTER_EVENT
                        ? " [4★: " + CharacterBannerItem.formatFourStarNames(banner.featuredFourStars()) + "]"
                        : (BannerRegistry.isWeaponBannerId(banner.id())
                            ? " [4★: " + WeaponBannerItem.formatFourStarWeaponNames(banner.featuredFourStars()) + "]"
                            : "");
                sp.sendSystemMessage(Component.literal("★ Unlocked Wish Banner: " + banner.displayName() + "!" + extra)
                        .withStyle(s -> s.withColor(themeRgb)));
                GenshinSounds.play((net.minecraft.server.level.ServerLevel) level, sp.getX(), sp.getY() + 1.0, sp.getZ(),
                        GenshinSounds.UI_WISH_OPEN, SoundSource.PLAYERS, 0.95f, 1.0f);
            } else {
                sp.sendOverlayMessage(Component.literal("Banner already unlocked! Opening " + banner.displayName() + "...")
                        .withStyle(s -> s.withColor(0xCCCCCC)));
            }
            PartyManager.syncToClient(sp);
            ServerPlayNetworking.send(sp, new GenshinNetworking.OpenScreenPayload("wish", banner.id()));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        String legacyRegion = BannerRegistry.legacyRegionFor(bannerId);
        if (legacyRegion != null) {
            tooltip.accept(Component.literal("Rolls a random " + legacyRegion + " 5★ Character Banner + three 4★ rate-ups!")
                    .withStyle(s -> s.withColor(0xFFD740)));
            tooltip.accept(Component.literal("Right-click to reveal & unlock in Wish Screen!").withStyle(s -> s.withColor(0xA8F0A8)));
            return;
        }
        BannerDef banner = BannerRegistry.get(bannerId);
        int themeRgb = banner.themeColor() & 0xFFFFFF;
        tooltip.accept(Component.literal(banner.subtitle()).withStyle(s -> s.withColor(themeRgb)));
        tooltip.accept(Component.literal("Right-click to unlock permanently in Wish Screen!").withStyle(s -> s.withColor(0xA8F0A8)));
        tooltip.accept(Component.literal("Found: " + banner.explorationHint()).withStyle(s -> s.withColor(0x999999)));
    }
}
