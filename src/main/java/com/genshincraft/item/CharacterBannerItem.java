package com.genshincraft.item;

import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.gacha.BannerDef;
import com.genshincraft.gacha.BannerRegistry;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;
import java.util.Random;

/**
 * Dynamic Individual Character Event Wish Banner item!
 * Each banner item carries ONE featured 5-star character AND 3 randomized 4-star rate-up characters
 * in its ItemStack custom data. Finding the same character again with a different 4-star trio unlocks
 * a separate collectible banner edition so you can choose your preferred 4-star lineup!
 */
public class CharacterBannerItem extends Item {
    public static final String NBT_BANNER_ID = "gc_banner_id";
    private static final Random RNG = new Random();

    public CharacterBannerItem(Settings settings) {
        super(settings);
    }

    public static ItemStack createStack(BannerDef banner) {
        ItemStack stack = new ItemStack(ModItems.CHARACTER_BANNER);
        writeToStack(stack, banner);
        return stack;
    }

    public static void writeToStack(ItemStack stack, BannerDef banner) {
        if (stack == null || banner == null) return;
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, stack, tag -> tag.putString(NBT_BANNER_ID, banner.id()));
    }

    public static String getBannerId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "";
        NbtComponent comp = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (comp == null) return "";
        NbtCompound nbt = comp.copyNbt();
        return nbt.getString(NBT_BANNER_ID);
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
    public Text getName(ItemStack stack) {
        BannerDef banner = getBanner(stack);
        if (banner != null) {
            return Text.literal(banner.displayName());
        }
        return super.getName(stack);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient && user instanceof ServerPlayerEntity sp) {
            BannerDef banner = getBanner(stack);
            if (banner == null) {
                banner = BannerRegistry.rollRandomCharacterBanner("", RNG);
                writeToStack(stack, banner);
            }
            PlayerGenshinData data = GenshinAttachments.getPlayerData(sp);
            String charId = banner.featuredFiveStars().get(0);
            CharacterDef cDef = CharacterRegistry.get(charId);

            // Check if the player already owns at least one banner for this same 5-star character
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
                    stack.decrement(1);
                }
                if (existingSameCharCount > 0) {
                    int edition = existingSameCharCount + 1;
                    sp.sendMessage(Text.literal("★ Unlocked " + cDef.displayName() + " Banner Edition #" + edition
                                    + "! New 4★ Lineup: " + fourNames)
                            .styled(s -> s.withColor(themeRgb)), false);
                } else {
                    sp.sendMessage(Text.literal("★ Unlocked " + banner.displayName() + "! [4★ Rate-Ups: " + fourNames + "]")
                            .styled(s -> s.withColor(themeRgb)), false);
                }
                world.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                        SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.9f, 1.15f);
            } else {
                sp.sendMessage(Text.literal("Exact same 4★ lineup already unlocked! Opening " + banner.displayName() + "...")
                        .styled(s -> s.withColor(0xCCCCCC)), true);
            }
            PartyManager.syncToClient(sp);
            ServerPlayNetworking.send(sp, new GenshinNetworking.OpenScreenPayload("wish", banner.id()));
        }
        return TypedActionResult.success(stack, world.isClient());
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        BannerDef banner = getBanner(stack);
        if (banner == null) {
            tooltip.add(Text.literal("Unrolled Character Event Wish Banner").styled(s -> s.withColor(0xFFD740)));
            tooltip.add(Text.literal("Right-click to reveal a random 5★ + three 4★ rate-ups!").styled(s -> s.withColor(0xA8F0A8)));
            return;
        }
        CharacterDef cDef = CharacterRegistry.get(banner.featuredFiveStars().get(0));
        tooltip.add(Text.literal("★ Featured 5★: " + cDef.displayName() + " (" + cDef.element().displayName() + " " + cDef.weaponType().displayName() + ")")
                .styled(s -> s.withColor(0xFFD740)));
        tooltip.add(Text.literal("✦ Rate-Up 4★: " + formatFourStarNames(banner.featuredFourStars()))
                .styled(s -> s.withColor(0xD499FF)));
        tooltip.add(Text.literal("Right-click to unlock in Wish Screen!").styled(s -> s.withColor(0xA8F0A8)));
        tooltip.add(Text.literal("Collect duplicate character banners with different 4★ lineups!").styled(s -> s.withColor(0x88CCFF)));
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
