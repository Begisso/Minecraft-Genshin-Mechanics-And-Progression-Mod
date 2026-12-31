package com.genshincraft.character;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ReactionType;
import com.genshincraft.party.PartyManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Implements authentic Genshin Impact Character Special / Utility / Exploration Passives
 * (both combat passives & Minecraft-native exploration perks) active whenever the owning
 * character is in the player's 4-slot party!
 */
public final class CharacterSpecialPassives {
    private CharacterSpecialPassives() {}

    public static final int NOELLE_DEVOTION_COOLDOWN_TICKS = 1200; // 60s authentic Devotion CD

    /** Client-side hook registered by GenshinCraftClient so AnvilMenu client preview sees Diluc in party! */
    public static volatile Predicate<Player> clientDilucForgePassivePredicate = player -> false;

    private static final Set<String> MATERIAL_REFUND_CHARS = Set.of(
            "mona", "albedo", "sucrose", "xingqiu", "eula", "layla", "yae_miko", "ayaka", "dori"
    );

    private static final Set<String> DOUBLE_COOK_CHARS = Set.of(
            "barbara", "jean", "diona", "noelle", "xiangling", "xinyan", "yunjin", "escoffier"
    );

    // Character Stamina Passives mapped directly to Minecraft Hunger Conservation!
    private static final Set<String> SPRINT_STAMINA_CHARS = Set.of("kaeya", "razor", "kazuha", "shikanoin_heizou");
    private static final Set<String> SWIM_STAMINA_CHARS = Set.of("beidou", "kokomi", "neuvillette", "mualani");
    private static final Set<String> CLIMB_STAMINA_CHARS = Set.of("xiao", "candace", "kirara", "xilonen", "kachina");

    // Gliding Passives applied directly to vanilla Minecraft Elytra (Durability Reduction & Flight Speed)!
    private static final Set<String> ELYTRA_DURABILITY_CHARS = Set.of("amber", "venti", "collei", "chasca", "ifa");
    private static final Set<String> ELYTRA_SPEED_CHARS = Set.of("xianyun");
    private static final Set<String> ELYTRA_AERIAL_SPEED_CHARS = Set.of("chasca", "ifa");

    /**
     * Computes the hunger-exhaustion multiplier (in [0.20, 1.0]) from ALL active Genshin Stamina
     * consumption reduction sources (Character Exploration Passives, Barbara E A1, Diona Shield A1,
     * Double-Anemo Resonance, and Stamina-category Foods). Lower value = slower hunger drain!
     */
    public static float computeHungerExhaustionMultiplier(ServerPlayer player, PlayerGenshinData data) {
        if (player == null || data == null) return 1.0f;
        AuraState aura = GenshinAttachments.getAuraIfPresent(player);
        boolean hasDionaShield = aura != null && aura.hasShield() && "diona".equals(aura.getShieldOwnerCharId());
        boolean isSprinting = player.isSprinting() || data.activeSprintTicks > 0;
        boolean isSwimming = player.isSwimming() || player.isInWater();
        boolean isClimbing = player.onClimbable();
        boolean isAirborne = !player.onGround() && !isSwimming;
        float mult = computeHungerExhaustionMultiplier(data, isSprinting, isSwimming, isClimbing, isAirborne, hasDionaShield);
        if (isSprinting) {
            int windLv = com.genshincraft.enchantment.GenshinCustomEnchantments.getLevel(
                    player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS), "wind_step");
            if (windLv > 0) {
                mult *= (float) Math.max(0.35, 1.0 - 0.06 * windLv);
            }
        }
        return mult;
    }

    /** Pure testable computation of Genshin Stamina-to-Hunger exhaustion reduction multiplier. */
    public static float computeHungerExhaustionMultiplier(
            PlayerGenshinData data,
            boolean isSprinting,
            boolean isSwimming,
            boolean isClimbing,
            boolean isAirborne,
            boolean hasDionaShield
    ) {
        if (data == null) return 1.0f;
        Set<String> party = data.getPartyMemberIds();
        double reduction = 0.0;

        // 1. Movement-specific Character Stamina Passives (-20% / -35%)
        if (isSprinting) {
            for (String id : party) {
                if (SPRINT_STAMINA_CHARS.contains(id)) {
                    reduction += 0.20;
                    break;
                }
            }
        }
        if (isSwimming) {
            if (party.contains("freminet")) {
                reduction += 0.35;
            } else {
                for (String id : party) {
                    if (SWIM_STAMINA_CHARS.contains(id)) {
                        reduction += 0.20;
                        break;
                    }
                }
            }
        }
        if (isClimbing) {
            for (String id : party) {
                if (CLIMB_STAMINA_CHARS.contains(id)) {
                    reduction += 0.20;
                    break;
                }
            }
        }

        // 2. Global Combat/Skill Stamina Passives & Elemental Resonance
        if (data.barbaraLoopTicks > 0) {
            reduction += 0.12; // Barbara A1: Glorious Season (-12% stamina/hunger consumption)
        }
        if (hasDionaShield) {
            reduction += 0.10; // Diona A1: Cat's Tail Secret Menu (-10% stamina/hunger consumption)
        }
        long anemoCount = data.getPartyElements().stream().filter(e -> e == Element.ANEMO).count();
        if (anemoCount >= 2) {
            reduction += 0.15; // Impetuous Winds (Anemo Resonance: -15% stamina/hunger consumption)
        }

        // 3. Stamina-category Genshin Food 5-minute Hunger Conservation buff
        if (data.foodStaminaBuffTicks > 0 && data.foodStaminaReduction > 0.0) {
            reduction += data.foodStaminaReduction;
        }

        // 4. Skyward Momentum Genshin Weapon Enchantment (-6% Hunger Drain/lv)
        CharacterInstance active = data.getActiveCharacter();
        com.genshincraft.weapon.WeaponInstance eqWep = data.getEquippedWeapon(active);
        if (eqWep != null) {
            int skyLv = eqWep.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.SKYWARD_MOMENTUM);
            if (skyLv > 0) {
                reduction += 0.06 * skyLv;
            }
        }

        double clamped = Math.min(0.80, Math.max(0.0, reduction));
        return (float) (1.0 - clamped);
    }

    /**
     * Computes Elytra durability consumption reduction (in [0.0, 0.80]) from Genshin gliding passives:
     * - Amber / Venti / Collei / Chasca / Ifa in party: -20% Elytra durability consumption
     * - Double Anemo Resonance (Impetuous Winds): -15% Elytra durability consumption
     * - Active Stamina-category Genshin Food buff: adds food stamina reduction
     * Applied as chance to skip each 1-second Elytra durability tick (stacks multiplicatively with Unbreaking!).
     */
    public static double computeElytraDurabilityReduction(PlayerGenshinData data) {
        return computeElytraDurabilityReduction(null, data);
    }

    public static double computeElytraDurabilityReduction(Player player, PlayerGenshinData data) {
        if (data == null && player == null) return 0.0;
        double reduction = 0.0;
        if (data != null) {
            Set<String> party = data.getPartyMemberIds();
            for (String id : party) {
                if (ELYTRA_DURABILITY_CHARS.contains(id)) {
                    reduction += 0.20;
                    break;
                }
            }
            long anemoCount = data.getPartyElements().stream().filter(e -> e == Element.ANEMO).count();
            if (anemoCount >= 2) {
                reduction += 0.15;
            }
            if (data.foodStaminaBuffTicks > 0 && data.foodStaminaReduction > 0.0) {
                reduction += data.foodStaminaReduction;
            }
            if (data.gcsim.hasStatus("gadget_red_feather_fan")) {
                reduction += 0.50;
            }
        }
        if (player != null) {
            int soarLv = com.genshincraft.enchantment.GenshinCustomEnchantments.getSkySoarerLevel(player);
            if (soarLv > 0) {
                reduction += 0.10 * soarLv;
            }
        }
        return Math.min(0.90, Math.max(0.0, reduction));
    }

    /**
     * Computes Elytra gliding speed bonus (in [0.0, 0.30]) from Genshin gliding passives:
     * - Xianyun (Crane Form): +15% Elytra gliding speed
     * - Chasca / Ifa (Aerial Mastery): +8% Elytra gliding speed
     * - Double Anemo Resonance (Impetuous Winds): +10% Elytra gliding speed
     */
    public static double computeElytraSpeedBonus(PlayerGenshinData data) {
        return computeElytraSpeedBonus(null, data);
    }

    public static double computeElytraSpeedBonus(Player player, PlayerGenshinData data) {
        if (data == null && player == null) return 0.0;
        double bonus = 0.0;
        if (data != null) {
            Set<String> party = data.getPartyMemberIds();
            for (String id : party) {
                if (ELYTRA_SPEED_CHARS.contains(id)) {
                    bonus += 0.15;
                    break;
                }
            }
            for (String id : party) {
                if (ELYTRA_AERIAL_SPEED_CHARS.contains(id)) {
                    bonus += 0.08;
                    break;
                }
            }
            long anemoCount = data.getPartyElements().stream().filter(e -> e == Element.ANEMO).count();
            if (anemoCount >= 2) {
                bonus += 0.10;
            }
            bonus = Math.min(0.30, bonus);
        }
        if (player != null) {
            int soarLv = com.genshincraft.enchantment.GenshinCustomEnchantments.getSkySoarerLevel(player);
            if (soarLv > 0) {
                bonus += 0.08 * soarLv;
            }
        }
        return Math.min(0.95, Math.max(0.0, bonus));
    }

    /**
     * Computes the hunger exhaustion cost of a Genshin Charged Attack:
     * - Standard cost = 2.0f exhaustion (= 0.5 food points = 0.25 full hunger bar per Charged Attack!).
     * - Respects character kits that reduce or disable Charged Attack stamina/hunger consumption:
     *   0.0f (free): Hu Tao C1 (infused), Ningguang, Wriothesley, Neuvillette, Itto (Kesagiri), Columbina (with Verdant Dew).
     *   1.0f (0.125 bar): Klee (A1), Yanfei (Scarlet Seals).
     *   1.4f (0.175 bar): Keqing, Ayaka, Ganyu, Arlecchino.
     */
    public static float computeChargedAttackHungerCost(PlayerGenshinData data, CharacterInstance active) {
        if (active == null) return 2.0f;
        float base;
        String id = active.characterId;
        if ("hu_tao".equals(id) && active.constellation >= 1 && active.infusionTicks > 0) base = 0.0f;
        else if ("ningguang".equals(id) || "wriothesley".equals(id) || "neuvillette".equals(id) || "itto".equals(id)) base = 0.0f;
        else if ("columbina".equals(id) && data != null && data.verdantDewStacks > 0) base = 0.0f;
        else if ("klee".equals(id) || "yanfei".equals(id)) base = 1.0f;
        else if ("keqing".equals(id) || "ayaka".equals(id) || "ganyu".equals(id) || "arlecchino".equals(id)) base = 1.4f;
        else base = 2.0f;
        if (base > 0.0f && data != null) {
            com.genshincraft.weapon.WeaponInstance eqWep = data.getEquippedWeapon(active);
            int oathLv = eqWep != null
                    ? eqWep.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.OATHSWORN_CHARGE) : 0;
            if (oathLv > 0) {
                base *= (float) Math.max(0.15, 1.0 - 0.10 * oathLv);
            }
        }
        return base;
    }

    /** Restores Minecraft Hunger & Saturation directly from a Genshin Stamina-restoring passive (e.g., Ayaka A4). */
    public static void restoreHungerFromStamina(ServerPlayer player, int hungerPoints, float saturation) {
        if (player == null || hungerPoints <= 0) return;
        player.getFoodData().eat(hungerPoints, saturation);
    }

    /**
     * All Fontaine characters + Hydro Traveler + Sangonomiya Kokomi + Vodyanitsa can breathe underwater
     * indefinitely AND perform a Fontaine Dolphin High Jump out of water!
     */
    public static boolean canBreatheAndHighJumpInWater(String charId) {
        if (charId == null || charId.isEmpty()) return false;
        if ("kokomi".equals(charId) || "vodyanitsa".equals(charId) || "traveler_hydro".equals(charId)) {
            return true;
        }
        if (!CharacterRegistry.exists(charId)) return false;
        CharacterDef def = CharacterRegistry.get(charId);
        return def != null && "Fontaine".equalsIgnoreCase(def.region());
    }

    /** Tartaglia's Master of Weaponry: +1 Normal Attack Talent Level for the entire 4-slot party! */
    public static int bonusPartyNormalTalent(PlayerGenshinData data) {
        return (data != null && data.isInParty("tartaglia")) ? 1 : 0;
    }

    /** Skirk's Mutual Weapons Mentorship: +1 Skill Talent Level for the party in strict Hydro/Cryo teams! */
    public static int bonusPartySkillTalent(PlayerGenshinData data) {
        if (data == null || !data.isInParty("skirk")) return 0;
        for (Element el : data.getPartyElements()) {
            if (el != Element.HYDRO && el != Element.CRYO) return 0;
        }
        return 1;
    }

    /** True if the active 4-slot party includes a character with a 15% material-refund crafting/upgrade passive. */
    public static boolean hasMaterialRefundPassive(PlayerGenshinData data) {
        if (data == null) return false;
        for (String id : data.getPartyMemberIds()) {
            if (MATERIAL_REFUND_CHARS.contains(id)) return true;
        }
        return false;
    }

    /** True if the active 4-slot party includes a character with a 15% bonus cooking passive. */
    public static boolean hasDoubleCookPassive(PlayerGenshinData data) {
        if (data == null) return false;
        for (String id : data.getPartyMemberIds()) {
            if (DOUBLE_COOK_CHARS.contains(id)) return true;
        }
        return false;
    }

    /**
     * Diluc's Dawn Forge Mastery utility passive (active whenever Diluc is in the 4-slot party):
     * - Anvil material repair: +1 extra free repair before material cost starts increasing!
     * - Anvil same-tool repair: +1 extra free repair & halved efficiency decay (-7.5% vs -15%, 35% floor vs 20%)!
     * - Prototype Billet forging: -40% Iron & Coal Block craft cost (50 -> 30 each)!
     */
    public static boolean hasDilucForgePassive(PlayerGenshinData data) {
        return data != null && data.isInParty("diluc");
    }

    /** Works seamlessly on BOTH ServerPlayer and client LocalPlayer! */
    public static boolean hasDilucForgePassive(Player player) {
        if (player == null) return false;
        if (player instanceof ServerPlayer sp) {
            return hasDilucForgePassive(GenshinAttachments.getPlayerData(sp));
        }
        return clientDilucForgePassivePredicate.test(player);
    }

    /**
     * Applies party-wide Special Combat RES Shreds when relevant reactions/hits occur (keyed so they stack cleanly across sources and never double-stack!):
     * - Chevreuse: strictly Pyro + Electro party Overloaded -> -40% Pyro & Electro RES (6s)
     * - Escoffier A4 (gcsim): Hydro/Cryo hit -> -5%/10%/15%/55% Hydro & Cryo RES (12s) by Hydro+Cryo count
     * - Citlali A1/C2 (gcsim): Freeze or Melt -> -20% (-40% at C2) Pyro & Hydro RES (12s)
     */
    public static void applyReactionSpecialPassives(PlayerGenshinData data, AuraState targetAura,
                                                    Element hitElement, ReactionType reaction) {
        if (data == null || targetAura == null) return;
        List<Element> partyEls = data.getPartyElements();

        if (reaction == ReactionType.OVERLOADED && data.isInParty("chevreuse")) {
            boolean strictPyroElectro = true;
            for (Element e : partyEls) {
                if (e != Element.PYRO && e != Element.ELECTRO) { strictPyroElectro = false; break; }
            }
            if (strictPyroElectro) {
                targetAura.applyNamedResShred("chevreuse", Element.PYRO, 0.40, 120);
                targetAura.applyNamedResShred("chevreuse", Element.ELECTRO, 0.40, 120);
            }
        }

        if ((reaction == ReactionType.FROZEN || reaction == ReactionType.MELT) && data.isInParty("citlali")) {
            CharacterInstance cit = data.roster.get("citlali");
            double shred = (cit != null && cit.constellation >= 2) ? 0.40 : 0.20;
            targetAura.applyNamedResShred("citlali", Element.PYRO, shred, 240);
            targetAura.applyNamedResShred("citlali", Element.HYDRO, shred, 240);
        }

        if ((hitElement == Element.HYDRO || hitElement == Element.CRYO) && data.isInParty("escoffier")) {
            int hc = 0;
            boolean pure = true;
            for (Element e : partyEls) {
                if (e == Element.HYDRO || e == Element.CRYO) hc++;
                else pure = false;
            }
            double shred = (pure && hc >= 4) ? 0.55 : (hc == 3 ? 0.15 : (hc == 2 ? 0.10 : 0.05));
            targetAura.applyNamedResShred("escoffier", Element.HYDRO, shred, 240);
            targetAura.applyNamedResShred("escoffier", Element.CRYO, shred, 240);
        }
    }

    /**
     * Ticks Minecraft-native Exploration & Combat Protection Special Passives once per second (every 20 ticks):
     * - Speed Passives: Rosaria (Night), Dehya / Gaming (Day), Chiori (Always)
     * - Water/Swim Passives: Beidou, Kokomi, Neuvillette, Freminet, Mualani (Dolphin's Grace + Water Breathing)
     * - Mining/Foraging: Ningguang, Zhongli, Itto, Xilonen, Kachina (Haste I)
     * - Mobility/Climbing: Xiao, Candace, Kirara, Ororon (Jump Boost I)
     * - Noelle's Devotion: Auto-casts a heavy Geo Emergency Shield when active ally drops below 30% HP (60s CD)!
     * (Gliding passives for Amber, Venti, Collei, Xianyun, Chasca, Ifa apply to vanilla Elytra durability & speed!)
     */
    public static void tickPartyUtilityPassives(ServerPlayer player, PlayerGenshinData data) {
        if (player == null || !player.isAlive() || data == null) return;
        ServerLevel world = player.level();
        Set<String> party = data.getPartyMemberIds();
        boolean isNight = world.isDarkOutside();

        // 1. Speed Exploration Passives (Rosaria Night Walk, Dehya/Gaming Sunlit Way, Chiori Tailor-Made)
        //    + Weapon Mobility Enchantments (Vanguard Strike, Skyward Momentum, Chrono Haste)
        boolean speedBonus = party.contains("chiori")
                || (isNight && party.contains("rosaria"))
                || (!isNight && (party.contains("dehya") || party.contains("gaming")));
        int wepSpeedLv = 0;
        com.genshincraft.weapon.WeaponInstance activeWep = data.getEquippedWeapon(data.getActiveCharacter());
        if (activeWep != null) {
            wepSpeedLv = Math.max(wepSpeedLv, activeWep.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.VANGUARD_STRIKE));
            wepSpeedLv = Math.max(wepSpeedLv, activeWep.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.SKYWARD_MOMENTUM));
            wepSpeedLv = Math.max(wepSpeedLv, activeWep.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.CHRONO_HASTE));
        }
        if (speedBonus || wepSpeedLv > 0) {
            int amp = Math.min(3, (speedBonus ? 0 : -1) + (wepSpeedLv > 0 ? Math.min(3, (wepSpeedLv + 2) / 3) : 0));
            player.addEffect(new MobEffectInstance(MobEffects.SPEED, 35, Math.max(0, amp), true, false));
        }

        // 2. Swimming & Diving Passives (All Fontaine characters + Kokomi + Vodyanitsa + Beidou + Mualani)
        CharacterInstance activeChar = data.getActiveCharacter();
        boolean activeAquatic = activeChar != null && !activeChar.ko && canBreatheAndHighJumpInWater(activeChar.characterId);
        boolean inWater = player.isInWater() || player.isUnderWater() || world.getFluidState(player.blockPosition()).is(FluidTags.WATER);
        if (inWater && activeAquatic) {
            player.setAirSupply(player.getMaxAirSupply());
            player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 60, 0, true, false));
            player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 45, 0, true, false));
        } else if (inWater && (party.contains("beidou") || party.contains("kokomi")
                || party.contains("neuvillette") || party.contains("freminet") || party.contains("mualani")
                || party.contains("vodyanitsa"))) {
            player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 40, 0, true, false));
            if (party.contains("freminet") || party.contains("neuvillette") || party.contains("kokomi") || party.contains("vodyanitsa")) {
                player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 45, 0, true, false));
            }
        }

        // 3. Mining & Forging Mastery (Ningguang, Zhongli, Itto, Xilonen, Kachina)
        if (party.contains("ningguang") || party.contains("zhongli")
                || party.contains("itto") || party.contains("xilonen") || party.contains("kachina")) {
            player.addEffect(new MobEffectInstance(MobEffects.HASTE, 35, 0, true, false));
        }

        // 5. Climbing & Leap Passives (Xiao, Candace, Kirara, Ororon)
        if (party.contains("xiao") || party.contains("candace") || party.contains("kirara") || party.contains("ororon")) {
            player.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 35, 0, true, false));
        }

        // 6. Noelle's Devotion (A1): Off-field Noelle automatically shields active ally dropping below 30% HP!
        if (data.noelleDevotionCooldownTicks <= 0 && party.contains("noelle")) {
            CharacterInstance active = data.getActiveCharacter();
            CharacterInstance noelle = data.roster.get("noelle");
            if (active != null && noelle != null && !noelle.ko && !"noelle".equals(active.characterId)) {
                float maxHp = Math.max(1f, player.getMaxHealth());
                if (player.getHealth() / maxHp <= 0.30f) {
                    ComputedStats nStats = data.computeStats(noelle);
                    float shieldHp = (float) (8.0 + nStats.totalDef() * 0.95);
                    GenshinAttachments.getAura(player).grantShield(Element.GEO, shieldHp, 400, "noelle");
                    data.noelleDevotionCooldownTicks = NOELLE_DEVOTION_COOLDOWN_TICKS;
                    AbilityVfxEngine.playShieldDome(world, player, Element.GEO, 2.5f);
                    player.sendOverlayMessage(Component.literal("★ Noelle's Devotion! Emergency Geo Shield deployed (60s CD)")
                            .withStyle(s -> s.withColor(Element.GEO.rgbColor())));
                    PartyManager.syncToClient(player);
                }
            }
        }
    }

    /** Human-readable Special Passive description shown on Character Menu tooltips/Overview. */
    public static String specialPassiveDescription(String charId) {
        if (charId == null) return "";
        return switch (charId) {
            case "tartaglia" -> "Master of Weaponry: +1 Normal Attack Talent Lv to entire party!";
            case "skirk" -> "Mutual Weapons Mentorship: +1 Skill Talent Lv in Hydro/Cryo teams!";
            case "arlecchino" -> "Balemoon Alone May Know: +40% Pyro DMG Bonus in combat!";
            case "noelle" -> "Devotion: Auto-shields active ally dropping below 30% HP (60s CD)!";
            case "chevreuse" -> "Vanguard Tactics: Pyro+Electro Overloaded shreds -40% Pyro/Electro RES!";
            case "escoffier" -> "Cold Culinary Arts: Hydro+Cryo teams shred -30% Hydro/Cryo RES!";
            case "citlali" -> "Mamaloaco's Rain: Freeze/Melt shreds -20% Pyro & Hydro RES!";
            case "kuki_shinobu" -> "Breaking Free: +15% Healing Bonus when HP <= 50%!";
            case "baizhu" -> "Herbal Nourishment: Picking up natural world-gen flora heals the active ally (once per plant)!";
            case "wanderer" -> "Windfavored Flight: Skill grants Creative flight (Shift 2x speed & 2x drain, Space ascend 4x drain)!";
            case "rosaria" -> "Night Walk: Grants party Swiftness during Minecraft night!";
            case "dehya", "gaming" -> "Sunlit Way: Grants party Swiftness during Minecraft daytime!";
            case "chiori" -> "Tailor-Made: Grants party permanent Swiftness!";
            case "beidou", "mualani" -> "Conqueror of Tides: Dolphin's Grace & -20% Swim Hunger Drain!";
            case "freminet" -> "Deepwater Navigation: Dolphin's Grace, Water Breathing & -35% Swim Hunger Drain!";
            case "neuvillette" -> "Deepwater Mastery: Water Breathing, -20% Swim Hunger & 0-Hunger Charged Beam!";
            case "kokomi" -> "Princess of Watatsumi: Breathe Underwater, Dolphin High-Jump from Water & +25% Healing!";
            case "vodyanitsa" -> "Spirit of the Deep: Breathe Underwater, Dolphin High-Jump from Water & Hydro Mastery!";
            case "kaeya", "razor", "kazuha", "shikanoin_heizou" -> "Sprint Stamina Mastery: -20% Sprint Hunger Drain for the party!";
            case "amber", "venti", "collei" -> "Gliding Champion: -20% Elytra durability consumption while gliding!";
            case "xianyun" -> "Crane Form: +15% Elytra gliding speed for the party!";
            case "chasca", "ifa" -> "Aerial Mastery: -20% Elytra durability consumption & +8% Elytra gliding speed!";
            case "nicole" -> "Prophetic Vision: Highlights the closest world-gen chest through walls (range grows with Ascension 0–6: 20m → 84m)!";
            case "illuga" -> "Pathlight (Hold E): Emits dynamic max Light Lv.15 around the player (-1 Illuga Energy/s; Hold E again to turn off)!";
            case "ningguang" -> "Trove Marvel (Ore X-Ray): Reveals ores through walls; distance & ore tiers grow every Ascension (Asc 6 reveals Netherite & ALL modded ores) + Haste I & 0-Hunger CA!";
            case "zhongli", "itto", "xilonen", "kachina" -> "Trove Marvel: Grants Haste I & Climbing Hunger efficiency!";
            case "xiao", "candace", "kirara", "ororon" -> "Transcension: Jump Boost I & -20% Climbing Hunger Drain!";
            case "barbara" -> "Glorious Season: Melody Loop grants -12% Hunger Drain (+15% bonus cook)!";
            case "diona" -> "Cat's Tail Secret Menu: Shield grants -10% Hunger Drain (+15% bonus cook)!";
            case "ayaka" -> "Kanten Senmyou: Senho Cryo exit restores Hunger (+15% material refund)!";
            case "hu_tao" -> "Sanguine Rouge: +33% Pyro DMG <=50% HP (C1: 0-Hunger Charged Attacks)!";
            case "yanfei", "klee" -> "Charged Efficiency: -50% Charged Attack Hunger Drain!";
            case "wriothesley" -> "Gracious Rebuke: 0-Hunger Charged Attacks!";
            case "mona", "albedo", "sucrose", "xingqiu", "eula", "layla", "yae_miko", "dori" ->
                    "Alchemical Insight: 15% chance to refund materials on Talent/Ascension upgrades!";
            case "jean", "xiangling", "xinyan", "yunjin" ->
                    "Culinary Mastery: 15% chance to cook a bonus Genshin dish!";
            case "nahida" -> "All Schemes to Know: Hold [R] Viewfinder harvests nearby flowers & fungi!";
            case "nilou" -> "Court of Dancing Petals: Strict Hydro+Dendro teams create Bountiful Cores!";
            case "lauma" -> "Moonsign Blessing: Hold [LMB] or [Run] morphs into Spirit Envoy Stag + Lunar-Bloom CRIT!";
            case "nefer" -> "Ascendant Gleam: Blooms become Seeds of Deceit absorbed by Charged Attacks!";
            default -> "";
        };
    }
}
