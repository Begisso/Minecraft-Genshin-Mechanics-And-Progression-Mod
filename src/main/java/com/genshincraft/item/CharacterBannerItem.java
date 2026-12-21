package com.genshincraft.item;

import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.gacha.BannerDef;
import com.genshincraft.gacha.BannerRegistry;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import com.genshincraft.sound.GenshinSounds;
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
 * Dynamic Individual Character Event Wish Banner item carrying 1 featured 5* character + 3 randomized 4* rate-ups.
 */
public class CharacterBannerItem extends Item {
    public static final String NBT_BANNER_ID = "gc_banner_id";
    private static final Random RNG = new Random();

    public CharacterBannerItem(Properties properties) {
        super(properties);
    }

    public static ItemStack createStack(BannerDef banner) {
        ItemStack stack = new ItemStack(ModItems.CHARACTER_BANNER);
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
        if (BannerRegistry.isCharacterBannerId(id)) {
            return BannerRegistry.get(id);
        }
        return null;
    }

    public static String getFeaturedCharacterId(ItemStack stack) {
        return BannerRegistry.featuredCharacterId(getBannerId(stack));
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
                banner = BannerRegistry.rollRandomCharacterBanner("", RNG);
                writeToStack(stack, banner);
            }
            PlayerGenshinData data = GenshinAttachments.getPlayerData(sp);
            String charId = banner.featuredFiveStars().get(0);
            CharacterDef cDef = CharacterRegistry.get(charId);

            int existingSameCharCount = 0;
            for (String unlockedId : data.unlockedBanners) {
                if (charId.equals(BannerRegistry.featuredCharacterId(unlockedId))) {
                    existingSameCharCount++;
                }
            }

            boolean newlyUnlocked = data.unlockedBanners.add(banner.id());
            String fourNames = formatFourStarNames(banner.featuredFourStars());
            int themeRgb = banner.themeColor() & 0xFFFFFF;

            if (newlyUnlocked) {
                if (!sp.isCreative()) {
                    stack.shrink(1);
                }
                if (existingSameCharCount > 0) {
                    int edition = existingSameCharCount + 1;
                    sp.sendSystemMessage(Component.literal("★ Unlocked " + cDef.displayName() + " Banner Edition #" + edition
                                    + "! New 4★ Lineup: " + fourNames)
                            .withStyle(s -> s.withColor(themeRgb)));
                } else {
                    sp.sendSystemMessage(Component.literal("★ Unlocked " + banner.displayName() + "! [4★ Rate-Ups: " + fourNames + "]")
                            .withStyle(s -> s.withColor(themeRgb)));
                }
                GenshinSounds.play((net.minecraft.server.level.ServerLevel) level, sp.getX(), sp.getY() + 1.0, sp.getZ(),
                        GenshinSounds.UI_WISH_OPEN, SoundSource.PLAYERS, 0.95f, 1.0f);
            } else {
                sp.sendOverlayMessage(Component.literal("Exact same 4★ lineup already unlocked! Opening " + banner.displayName() + "...")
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
            tooltip.accept(Component.literal("Unrolled Character Event Wish Banner").withStyle(s -> s.withColor(0xFFD740)));
            tooltip.accept(Component.literal("Right-click to reveal a random 5★ + three 4★ rate-ups!").withStyle(s -> s.withColor(0xA8F0A8)));
            return;
        }
        CharacterDef cDef = CharacterRegistry.get(banner.featuredFiveStars().get(0));
        tooltip.accept(Component.literal("★ Featured 5★: " + cDef.displayName() + " (" + cDef.element().displayName() + " " + cDef.weaponType().displayName() + ")")
                .withStyle(s -> s.withColor(0xFFD740)));
        tooltip.accept(Component.literal("✦ Rate-Up 4★: " + formatFourStarNames(banner.featuredFourStars()))
                .withStyle(s -> s.withColor(0xD499FF)));
        tooltip.accept(Component.literal("Right-click to unlock in Wish Screen!").withStyle(s -> s.withColor(0xA8F0A8)));
        tooltip.accept(Component.literal("Collect duplicate character banners with different 4★ lineups!").withStyle(s -> s.withColor(0x88CCFF)));
    }

    public static String formatFourStarNames(List<String> fourStarIds) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fourStarIds.size(); i++) {
            if (i > 0) sb.append(" · ");
            sb.append(CharacterRegistry.get(fourStarIds.get(i)).displayName());
        }
        return sb.toString();
    }
}
