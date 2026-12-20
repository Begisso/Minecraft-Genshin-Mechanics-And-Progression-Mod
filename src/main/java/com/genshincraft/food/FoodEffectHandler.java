package com.genshincraft.food;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.party.PartyManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/**
 * Applies authentic Genshin Impact Food healing, KO revival, and 5-minute combat stat buffs!
 */
public final class FoodEffectHandler {
    public static final int BUFF_DURATION_TICKS = 6000; // 5 minutes (300s) just like Genshin Impact!

    private FoodEffectHandler() {}

    public static void applyDishEffects(ServerPlayer player, FoodDef dish) {
        if (player == null || dish == null) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance active = data.getActiveCharacter();
        ComputedStats activeStats = data.computeStats(active);

        player.getFoodData().eat(dish.hungerNutrition(), dish.saturationMod());

        switch (dish.category()) {
            case HEAL -> {
                float healAmt = (float) (activeStats.maxHp() * dish.healPercent());
                PartyManager.healCharacter(player, active, healAmt, false);
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 120 + dish.rarity() * 40, dish.isSpecialty() ? 1 : 0));
                player.sendOverlayMessage(Component.literal("★ " + dish.displayName() + " restored "
                        + String.format("%.1f", healAmt) + " HP!").withStyle(s -> s.withColor(0x70F088)));
            }
            case REVIVE -> {
                CharacterInstance koTarget = null;
                for (int i = 0; i < 4; i++) {
                    CharacterInstance m = data.getPartyCharacter(i);
                    if (m != null && m.ko) {
                        koTarget = m;
                        break;
                    }
                }
                if (koTarget != null) {
                    ComputedStats koStats = data.computeStats(koTarget);
                    float reviveHp = (float) Math.max(4.0, koStats.maxHp() * dish.healPercent());
                    koTarget.ko = false;
                    koTarget.currentHp = Math.min((float) koStats.maxHp(), reviveHp);
                    PartyManager.syncToClient(player);
                    player.sendOverlayMessage(Component.literal("★ " + dish.displayName() + " revived "
                            + koTarget.def().displayName() + "!").withStyle(s -> s.withColor(0xFFE066)));
                } else {
                    float healAmt = (float) (activeStats.maxHp() * dish.healPercent() * 0.75);
                    PartyManager.healCharacter(player, active, healAmt, false);
                    player.sendOverlayMessage(Component.literal("★ " + dish.displayName() + " restored "
                            + String.format("%.1f", healAmt) + " HP!").withStyle(s -> s.withColor(0xFFE066)));
                }
            }
            case ATK_BUFF -> {
                data.foodAtkBuffTicks = BUFF_DURATION_TICKS;
                data.foodAtkPct = Math.max(data.foodAtkPct, dish.atkBuffPct());
                data.foodCritRate = Math.max(data.foodCritRate, dish.critRateBuff());
                PartyManager.syncToClient(player);
                player.sendOverlayMessage(Component.literal(String.format("★ %s: +%.0f%% ATK & +%.0f%% CRIT Rate (5m)!",
                        dish.displayName(), dish.atkBuffPct() * 100, dish.critRateBuff() * 100))
                        .withStyle(s -> s.withColor(0xFF7850)));
            }
            case DEF_BUFF -> {
                data.foodDefBuffTicks = BUFF_DURATION_TICKS;
                data.foodDefPct = Math.max(data.foodDefPct, dish.defBuffPct());
                player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 1200 + dish.rarity() * 400, 0));
                PartyManager.syncToClient(player);
                player.sendOverlayMessage(Component.literal(String.format("★ %s: +%.0f%% DEF & Shield Resilience (5m)!",
                        dish.displayName(), dish.defBuffPct() * 100))
                        .withStyle(s -> s.withColor(0x66CCFF)));
            }
            case STAMINA_BUFF -> {
                int amp = (dish.rarity() >= 3 || dish.isSpecialty()) ? 1 : 0;
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, BUFF_DURATION_TICKS, amp));
                player.addEffect(new MobEffectInstance(MobEffects.HASTE, BUFF_DURATION_TICKS, amp));
                float healAmt = (float) (activeStats.maxHp() * 0.14);
                PartyManager.healCharacter(player, active, healAmt, false);
                player.sendOverlayMessage(Component.literal("★ " + dish.displayName() + ": Speed & Haste (5m)!")
                        .withStyle(s -> s.withColor(0xB896FF)));
            }
        }
    }
}
