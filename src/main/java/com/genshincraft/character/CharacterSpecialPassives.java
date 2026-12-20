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

import java.util.List;
import java.util.Set;

/**
 * Implements authentic Genshin Impact Character Special / Utility / Exploration Passives
 * (both combat passives & Minecraft-native exploration perks) active whenever the owning
 * character is in the player's 4-slot party!
 */
public final class CharacterSpecialPassives {
    private CharacterSpecialPassives() {}

    public static final int NOELLE_DEVOTION_COOLDOWN_TICKS = 1200; // 60s authentic Devotion CD

    private static final Set<String> MATERIAL_REFUND_CHARS = Set.of(
            "mona", "albedo", "sucrose", "xingqiu", "eula", "layla", "yae_miko", "ayaka", "dori"
    );

    private static final Set<String> DOUBLE_COOK_CHARS = Set.of(
            "barbara", "jean", "diona", "noelle", "xiangling", "xinyan", "yunjin", "escoffier"
    );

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
     * Applies party-wide Special Combat RES Shreds when relevant reactions/hits occur:
     * - Chevreuse: strictly Pyro + Electro party Overloaded -> -40% Pyro & Electro RES (6s)
     * - Escoffier: strictly Hydro + Cryo party Hydro/Cryo hit -> -30% Hydro & Cryo RES (12s)
     * - Citlali: Freeze or Melt while Citlali is in party -> -20% Pyro & Hydro RES (12s)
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
                targetAura.applyResShred(Element.PYRO, 0.40, 120);
                targetAura.applyResShred(Element.ELECTRO, 0.40, 120);
            }
        }

        if ((reaction == ReactionType.FROZEN || reaction == ReactionType.MELT) && data.isInParty("citlali")) {
            targetAura.applyResShred(Element.PYRO, 0.20, 240);
            targetAura.applyResShred(Element.HYDRO, 0.20, 240);
        }

        if ((hitElement == Element.HYDRO || hitElement == Element.CRYO) && data.isInParty("escoffier")) {
            boolean strictHydroCryo = true;
            for (Element e : partyEls) {
                if (e != Element.HYDRO && e != Element.CRYO) { strictHydroCryo = false; break; }
            }
            if (strictHydroCryo) {
                targetAura.applyResShred(Element.HYDRO, 0.30, 240);
                targetAura.applyResShred(Element.CRYO, 0.30, 240);
            }
        }
    }

    /**
     * Ticks Minecraft-native Exploration & Combat Protection Special Passives once per second (every 20 ticks):
     * - Speed Passives: Rosaria (Night), Dehya / Gaming (Day), Chiori (Always)
     * - Water/Swim Passives: Beidou, Kokomi, Neuvillette, Freminet, Mualani (Dolphin's Grace + Water Breathing)
     * - Gliding/Safe Fall: Amber, Venti, Collei, Xianyun, Chasca, Ifa (Slow Falling when falling > 3 blocks)
     * - Mining/Foraging: Ningguang, Zhongli, Itto, Xilonen, Kachina (Haste I)
     * - Mobility/Climbing: Xiao, Candace, Kirara, Ororon (Jump Boost I)
     * - Noelle's Devotion: Auto-casts a heavy Geo Emergency Shield when active ally drops below 30% HP (60s CD)!
     */
    public static void tickPartyUtilityPassives(ServerPlayer player, PlayerGenshinData data) {
        if (player == null || !player.isAlive() || data == null) return;
        ServerLevel world = player.level();
        Set<String> party = data.getPartyMemberIds();
        boolean isNight = world.isDarkOutside();

        // 1. Speed Exploration Passives (Rosaria Night Walk, Dehya/Gaming Sunlit Way, Chiori Tailor-Made)
        boolean speedBonus = party.contains("chiori")
                || (isNight && party.contains("rosaria"))
                || (!isNight && (party.contains("dehya") || party.contains("gaming")));
        if (speedBonus) {
            player.addEffect(new MobEffectInstance(MobEffects.SPEED, 35, 0, true, false));
        }

        // 2. Swimming & Diving Passives (Beidou, Kokomi, Neuvillette, Freminet, Mualani)
        boolean inWater = player.isInWater() || world.getFluidState(player.blockPosition()).is(FluidTags.WATER);
        if (inWater && (party.contains("beidou") || party.contains("kokomi")
                || party.contains("neuvillette") || party.contains("freminet") || party.contains("mualani"))) {
            player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 40, 0, true, false));
            if (party.contains("freminet") || party.contains("neuvillette") || party.contains("kokomi")) {
                player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 45, 0, true, false));
            }
        }

        // 3. Gliding / Safe Fall Passives (Amber, Venti, Collei, Xianyun, Chasca, Ifa)
        if (player.fallDistance > 3.5f && (party.contains("amber") || party.contains("venti")
                || party.contains("collei") || party.contains("xianyun")
                || party.contains("chasca") || party.contains("ifa"))) {
            player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40, 0, true, false));
        }

        // 4. Mining & Forging Mastery (Ningguang, Zhongli, Itto, Xilonen, Kachina)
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
            case "hu_tao" -> "Sanguine Rouge: +33% Pyro DMG Bonus when HP <= 50%!";
            case "kokomi" -> "Flawless Strategy: +25% Healing Bonus & +35% HP Scaling (-100% CRIT Rate)!";
            case "arlecchino" -> "Balemoon Alone May Know: +40% Pyro DMG Bonus in combat!";
            case "noelle" -> "Devotion: Auto-shields active ally dropping below 30% HP (60s CD)!";
            case "chevreuse" -> "Vanguard Tactics: Pyro+Electro Overloaded shreds -40% Pyro/Electro RES!";
            case "escoffier" -> "Cold Culinary Arts: Hydro+Cryo teams shred -30% Hydro/Cryo RES!";
            case "citlali" -> "Mamaloaco's Rain: Freeze/Melt shreds -20% Pyro & Hydro RES!";
            case "kuki_shinobu" -> "Breaking Free: +15% Healing Bonus when HP <= 50%!";
            case "baizhu" -> "Herbal Nourishment: Gathering flora heals the active character!";
            case "rosaria" -> "Night Walk: Grants party Swiftness during Minecraft night!";
            case "dehya", "gaming" -> "Sunlit Way: Grants party Swiftness during Minecraft daytime!";
            case "chiori" -> "Tailor-Made: Grants party permanent Swiftness!";
            case "beidou", "mualani" -> "Conqueror of Tides: Grants Dolphin's Grace while swimming!";
            case "freminet", "neuvillette" -> "Deepwater Mastery: Dolphin's Grace + Water Breathing underwater!";
            case "amber", "venti", "collei", "xianyun", "chasca", "ifa" -> "Gliding Champion: Safe Slow-Falling on drops > 3.5 blocks!";
            case "ningguang", "zhongli", "itto", "xilonen", "kachina" -> "Trove Marvel: Grants Haste I mining/woodcutting speed!";
            case "xiao", "candace", "kirara", "ororon" -> "Transcension: Grants Jump Boost I while exploring!";
            case "mona", "albedo", "sucrose", "xingqiu", "eula", "layla", "yae_miko", "ayaka", "dori" ->
                    "Alchemical Insight: 15% chance to refund materials on Talent/Ascension upgrades!";
            case "barbara", "jean", "diona", "xiangling", "xinyan", "yunjin" ->
                    "Culinary Mastery: 15% chance to cook a bonus Genshin dish!";
            case "nahida" -> "All Schemes to Know: Hold [R] Viewfinder harvests nearby flowers & fungi!";
            case "nilou" -> "Court of Dancing Petals: Strict Hydro+Dendro teams create Bountiful Cores!";
            case "lauma" -> "Moonsign Blessing: Hold [LMB] or [Run] morphs into Spirit Envoy Stag + Lunar-Bloom CRIT!";
            case "nefer" -> "Ascendant Gleam: Blooms become Seeds of Deceit absorbed by Charged Attacks!";
            default -> "";
        };
    }
}
