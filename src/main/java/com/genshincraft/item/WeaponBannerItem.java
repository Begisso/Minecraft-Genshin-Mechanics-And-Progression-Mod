package com.genshincraft.item;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.gacha.BannerDef;
import com.genshincraft.gacha.BannerRegistry;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import com.genshincraft.sound.GenshinSounds;
import com.genshincraft.weapon.WeaponDef;
import com.genshincraft.weapon.WeaponRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Dynamic Individual Weapon Event Wish Banner item carrying 1 featured 5* signature weapon
 * + 3 randomized non-prototype 4* rate-up weapons (identical collection system to Character Banners!).
 */
public class WeaponBannerItem extends Item {
    public static final String NBT_BANNER_ID = "gc_weapon_banner_id";
    private static final Random RNG = new Random();

    public WeaponBannerItem(Properties properties) {
        super(properties);
    }

    public static ItemStack createStack(BannerDef banner) {
        ItemStack stack = new ItemStack(ModItems.WEAPON_BANNER);
        writeToStack(stack, banner);
        return stack;
    }

    public static void writeToStack(ItemStack stack, BannerDef banner) {
        if (stack == null || banner == null) return;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(NBT_BANNER_ID, banner.id()));
    }

    public static String getBannerId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "";
        CustomData comp = stack.get(DataComponents.CUSTOM_DATA);
        if (comp == null) return "";
        CompoundTag nbt = comp.copyTag();
        return nbt.getStringOr(NBT_BANNER_ID, "");
    }

    public static BannerDef getBanner(ItemStack stack) {
        String id = getBannerId(stack);
        if (BannerRegistry.isWeaponBannerId(id)) {
            return BannerRegistry.get(id);
        }
        return null;
    }

    public static String getFeaturedWeaponId(ItemStack stack) {
        return BannerRegistry.featuredWeaponId(getBannerId(stack));
    }

    @Override
    public Component getName(ItemStack stack) {
        BannerDef banner = getBanner(stack);
        if (banner != null) {
            return Component.literal(banner.displayName());
        }
        return super.getName(stack);
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!level.isClientSide() && user instanceof ServerPlayer sp) {
            BannerDef banner = getBanner(stack);
            if (banner == null) {
                banner = BannerRegistry.rollRandomWeaponBanner(RNG);
                writeToStack(stack, banner);
            }
            PlayerGenshinData data = GenshinAttachments.getPlayerData(sp);
            String weapId = banner.featuredFiveStars().get(0);
            WeaponDef wDef = WeaponRegistry.get(weapId);

            int existingSameWeapCount = 0;
            for (String unlockedId : data.unlockedBanners) {
                if (weapId.equals(BannerRegistry.featuredWeaponId(unlockedId))) {
                    existingSameWeapCount++;
                }
            }

            boolean newlyUnlocked = data.unlockedBanners.add(banner.id());
            String fourNames = formatFourStarWeaponNames(banner.featuredFourStars());

            if (newlyUnlocked) {
                if (!sp.isCreative()) {
                    stack.shrink(1);
                }
                if (existingSameWeapCount > 0) {
                    int edition = existingSameWeapCount + 1;
                    sp.sendSystemMessage(Component.literal("★ Unlocked " + wDef.displayName() + " Weapon Banner Edition #" + edition
                                    + "! New 4★ Weapons: " + fourNames)
                            .withStyle(s -> s.withColor(0xEAC85C)));
                } else {
                    sp.sendSystemMessage(Component.literal("★ Unlocked " + banner.displayName() + "! [4★ Rate-Ups: " + fourNames + "]")
                            .withStyle(s -> s.withColor(0xEAC85C)));
                }
                GenshinSounds.play((net.minecraft.server.level.ServerLevel) level, sp.getX(), sp.getY() + 1.0, sp.getZ(),
                        GenshinSounds.UI_WISH_OPEN, SoundSource.PLAYERS, 0.95f, 1.0f);
            } else {
                sp.sendOverlayMessage(Component.literal("Exact same 4★ weapon lineup already unlocked! Opening " + banner.displayName() + "...")
                        .withStyle(s -> s.withColor(0xCCCCCC)));
            }
            PartyManager.syncToClient(sp);
            ServerPlayNetworking.send(sp, new GenshinNetworking.OpenScreenPayload("wish", banner.id()));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        BannerDef banner = getBanner(stack);
        if (banner == null) {
            tooltip.accept(Component.literal("Unrolled Weapon Event Wish Banner").withStyle(s -> s.withColor(0xEAC85C)));
            tooltip.accept(Component.literal("Right-click to reveal a 5★ weapon + three non-prototype 4★ weapons!").withStyle(s -> s.withColor(0xA8F0A8)));
            return;
        }
        WeaponDef wDef = WeaponRegistry.get(banner.featuredFiveStars().get(0));
        tooltip.accept(Component.literal("★ Featured 5★: " + wDef.displayName() + " (" + wDef.weaponType().displayName() + ")")
                .withStyle(s -> s.withColor(0xFFD740)));
        tooltip.accept(Component.literal("✦ Rate-Up 4★: " + formatFourStarWeaponNames(banner.featuredFourStars()))
                .withStyle(s -> s.withColor(0xD499FF)));
        tooltip.accept(Component.literal("Right-click to unlock in Wish Screen! (Excludes Billet Prototypes)").withStyle(s -> s.withColor(0xA8F0A8)));
    }

    public static String formatFourStarWeaponNames(List<String> fourStarIds) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fourStarIds.size(); i++) {
            if (i > 0) sb.append(" · ");
            sb.append(WeaponRegistry.get(fourStarIds.get(i)).displayName());
        }
        return sb.toString();
    }
}
