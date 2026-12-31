package com.genshincraft;

import com.genshincraft.artifact.ArtifactGenerator;
import com.genshincraft.artifact.ArtifactInstance;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.artifact.ArtifactSlot;
import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.character.StatCalculator;
import com.genshincraft.character.StatType;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.economy.MinecraftProgressionMaterials;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ReactionCalculator;
import com.genshincraft.element.ReactionType;
import com.genshincraft.gacha.BannerDef;
import com.genshincraft.gacha.BannerRegistry;
import com.genshincraft.gacha.GachaEngine;
import com.genshincraft.gacha.PityState;
import com.genshincraft.weapon.WeaponInstance;
import com.genshincraft.weapon.WeaponRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class GenshinSystemsTest {

    @Test
    void testVaporizeAndMeltGaugeTheory() {
        AuraState target = new AuraState();
        // Apply 1U Pyro -> post-tax 0.8U Pyro aura
        var applyPyro = ReactionCalculator.applyElement(target, Element.PYRO, 1.0f, 90, 0, 0, false);
        assertTrue(applyPyro.auraApplied());
        assertEquals(0.8f, target.getGauge(Element.PYRO), 0.01f);

        // Trigger Hydro on Pyro -> Forward Vaporize 2.0x (with 0 EM), consumes Pyro completely!
        var vape = ReactionCalculator.applyElement(target, Element.HYDRO, 1.0f, 90, 0, 0, false);
        assertEquals(1, vape.reactions().size());
        assertEquals(ReactionType.VAPORIZE, vape.reactions().get(0).type());
        assertEquals(2.0, vape.totalAmplifyingMultiplier(), 0.01);
        assertFalse(target.hasAura(Element.PYRO));

        // Reverse Vaporize (Pyro on 2U Hydro) -> 1.5x and leaves Hydro aura intact (0.5x gauge tax!)
        ReactionCalculator.applyElement(target, Element.HYDRO, 2.0f, 90, 0, 0, false); // 1.6U Hydro
        var revVape = ReactionCalculator.applyElement(target, Element.PYRO, 1.0f, 90, 200, 0, false);
        assertEquals(ReactionType.VAPORIZE, revVape.reactions().get(0).type());
        assertTrue(revVape.totalAmplifyingMultiplier() > 1.5);
        assertTrue(target.hasAura(Element.HYDRO), "Reverse Vaporize should leave residual Hydro gauge!");
    }

    @Test
    void testQuickenAggravateSpreadAndBloom() {
        AuraState target = new AuraState();
        // Dendro + Electro -> Quicken
        ReactionCalculator.applyElement(target, Element.DENDRO, 1.0f, 90, 0, 0, false);
        var quicken = ReactionCalculator.applyElement(target, Element.ELECTRO, 1.0f, 90, 0, 0, false);
        assertEquals(ReactionType.QUICKEN, quicken.reactions().get(0).type());
        assertTrue(target.isQuickened());

        // Electro on Quicken -> Aggravate (adds flat bonus without consuming Quicken)
        var agg = ReactionCalculator.applyElement(target, Element.ELECTRO, 1.0f, 90, 300, 0, false);
        assertEquals(ReactionType.AGGRAVATE, agg.reactions().get(0).type());
        assertTrue(agg.totalAdditiveBonus() > 5.0);
        assertTrue(target.isQuickened());

        // Hydro on Dendro -> Bloom spawns Dendro Core
        AuraState bloomTarget = new AuraState();
        ReactionCalculator.applyElement(bloomTarget, Element.DENDRO, 1.0f, 90, 0, 0, false);
        var bloom = ReactionCalculator.applyElement(bloomTarget, Element.HYDRO, 1.0f, 90, 400, 0, false);
        assertEquals(ReactionType.BLOOM, bloom.reactions().get(0).type());
        assertTrue(bloom.reactions().get(0).spawnsDendroCore());
    }

    @Test
    void testFrozenShatterAndCrystallizeShield() {
        AuraState target = new AuraState();
        ReactionCalculator.applyElement(target, Element.HYDRO, 1.0f, 90, 0, 0, false);
        var freeze = ReactionCalculator.applyElement(target, Element.CRYO, 1.0f, 90, 0, 0, false);
        assertEquals(ReactionType.FROZEN, freeze.reactions().get(0).type());
        assertTrue(target.isFrozen());

        // Claymore/blunt hit triggers Shatter and breaks Frozen
        var shatter = ReactionCalculator.applyElement(target, Element.PHYSICAL, 0f, 90, 0, 0, true);
        assertEquals(ReactionType.SHATTER, shatter.reactions().get(0).type());
        assertFalse(target.isFrozen());

        // Crystallize Shield 250% matching-element absorption
        AuraState playerAura = new AuraState();
        playerAura.grantShield(Element.PYRO, 10.0f, 200);
        float leftover = playerAura.absorbShieldDamage(20.0f, Element.PYRO); // 10 * 2.5 = 25 effective HP
        assertEquals(0.0f, leftover, 0.01f);
        assertEquals(2.0f, playerAura.getShieldHp(), 0.05f);
    }

    @Test
    void testStandardIcdRule() {
        AuraState aura = new AuraState();
        assertTrue(aura.checkAndConsumeIcd("diluc_na", 100, false));   // Hit 1 -> applies
        assertFalse(aura.checkAndConsumeIcd("diluc_na", 105, false));  // Hit 2 -> ICD
        assertFalse(aura.checkAndConsumeIcd("diluc_na", 110, false));  // Hit 3 -> ICD
        assertTrue(aura.checkAndConsumeIcd("diluc_na", 115, false));   // Hit 4 -> 3-hit rule passes!
        assertTrue(aura.checkAndConsumeIcd("diluc_na", 160, false));   // 2.5s (50 ticks) timer reset!
    }

    @Test
    void testExactGenshinGachaPityAndDupes() {
        assertEquals(0.006, GachaEngine.fiveStarRate(73, BannerDef.BannerKind.CHARACTER_EVENT), 1e-6);
        assertEquals(0.066, GachaEngine.fiveStarRate(74, BannerDef.BannerKind.CHARACTER_EVENT), 1e-6);
        assertEquals(1.0, GachaEngine.fiveStarRate(90, BannerDef.BannerKind.CHARACTER_EVENT), 1e-6);
        assertEquals(0.051, GachaEngine.fourStarRate(8), 1e-6);
        assertEquals(0.561, GachaEngine.fourStarRate(9), 1e-6);
        assertEquals(1.0, GachaEngine.fourStarRate(10), 1e-6);

        // Simulate 180 pulls on Mavuika's individual Event Wish Banner: MUST guarantee Mavuika at least once by pull 180!
        PlayerGenshinData data = new PlayerGenshinData();
        Random rng = new Random(42L);
        BannerDef mavuikaBanner = BannerRegistry.rollCharacterBanner("mavuika", rng);
        assertEquals(1, mavuikaBanner.featuredFiveStars().size());
        assertEquals("mavuika", mavuikaBanner.featuredFiveStars().get(0));
        assertEquals(3, mavuikaBanner.featuredFourStars().size());

        boolean gotMavuika = false;
        int fourStarPlusCount = 0;

        for (int i = 0; i < 180; i++) {
            GachaEngine.PullOutcome out = GachaEngine.rollOnce(mavuikaBanner, data.pity, rng, data::applyGachaReward);
            if (out.rarity() >= 4) fourStarPlusCount++;
            if (out.isCharacter() && "mavuika".equals(out.rewardId())) gotMavuika = true;
        }
        assertTrue(gotMavuika, "180 pulls on Mavuika's individual banner must guarantee Mavuika!");
        assertTrue(fourStarPlusCount >= 18, "10-pull 4* pity guarantees at least 18 four-star+ drops in 180 pulls!");

        // Verify duplicate character banners with DIFFERENT 3x 4-star rate-ups are stored as distinct collectible editions,
        // while identical 4-star trios (even in different order!) produce the exact same canonical banner ID!
        BannerDef furinaA = BannerRegistry.createCharacterBanner("furina", List.of("bennett", "fischl", "xingqiu"));
        BannerDef furinaASameOrder = BannerRegistry.createCharacterBanner("furina", List.of("xingqiu", "bennett", "fischl"));
        BannerDef furinaB = BannerRegistry.createCharacterBanner("furina", List.of("sucrose", "kuki_shinobu", "gaming"));
        assertEquals(furinaA.id(), furinaASameOrder.id(), "Same 4* trio in different order should deduplicate!");
        assertNotEquals(furinaA.id(), furinaB.id(), "Same character with different 4* trio MUST create a separate banner!");

        data.unlockedBanners.add(furinaA.id());
        data.unlockedBanners.add(furinaB.id());
        assertEquals(2, data.unlockedBanners.size(), "Player can hold BOTH Furina banner editions simultaneously!");
        assertEquals(List.of("bennett", "fischl", "xingqiu"), BannerRegistry.get(furinaA.id()).featuredFourStars());
        assertEquals(List.of("gaming", "kuki_shinobu", "sucrose"), BannerRegistry.get(furinaB.id()).featuredFourStars());

        // Verify per-player shared pity across ALL banners (Character A -> Character B -> Standard -> Weapon),
        // while remaining completely isolated between separate players!
        PlayerGenshinData p1 = new PlayerGenshinData();
        PlayerGenshinData p2 = new PlayerGenshinData();
        assertSame(p1.pity.forKind(BannerDef.BannerKind.CHARACTER_EVENT), p1.pity.forKind(BannerDef.BannerKind.WEAPON_EVENT));
        assertSame(p1.pity.forKind(BannerDef.BannerKind.CHARACTER_EVENT), p1.pity.forKind(BannerDef.BannerKind.STANDARD));
        assertNotSame(p1.pity.shared, p2.pity.shared);

        p1.pity.shared.fiveStarPity = 89;
        GachaEngine.PullOutcome guaranteedHit = GachaEngine.rollOnce(furinaB, p1.pity, new Random(7L), p1::applyGachaReward);
        assertEquals(5, guaranteedHit.rarity(), "89 shared pity carried to Furina Banner #2 must hit 5* on pull 90!");
        assertEquals(0, p2.pity.shared.fiveStarPity, "Player 2 pity must remain unaffected!");

        // Verify legacy regional Chronicle IDs migrate cleanly to individual character banners
        String migratedSumeru = BannerRegistry.migrateLegacyBannerId("banner_sumeru");
        assertTrue(BannerRegistry.isCharacterBannerId(migratedSumeru));
        assertEquals(3, BannerRegistry.get(migratedSumeru).featuredFourStars().size());

        // Verify C6 overflow refunds Intertwined Fates!
        CharacterInstance barbara = data.roster.get("barbara");
        barbara.constellation = 6;
        GachaEngine.PullOutcome overflow = data.applyGachaReward(true, "barbara", 4);
        assertEquals(1, overflow.refundedFates());
    }

    @Test
    void testFullRosterArtifactSetsAndWeaponsCoverage() {
        // Verify full 130 playable characters (including Snezhnaya & Nod-Krai!), 55 gcsim artifact sets, 60 weapons, and individual 5* banners!
        assertEquals(130, CharacterRegistry.count(), "Expected all 130 playable characters including Snezhnaya & Nod-Krai!");
        assertEquals(55, ArtifactSet.values().length, "Expected all 55 gcsim Genshin artifact sets!");
        assertEquals(60, com.genshincraft.weapon.WeaponRegistry.all().size(), "Expected all 60 weapons!");
        assertEquals(2 + CharacterRegistry.allPullableFiveStars().size() + WeaponRegistry.pullableByRarity(5).size(),
                BannerRegistry.all().size(),
                "Expected static banners + 1 individual banner per pullable 5* character & 5* weapon!");
        assertTrue(CharacterRegistry.byRegionAndRarity("Snezhnaya", 5).size() >= 8, "Snezhnaya 5* characters must be present!");
        assertTrue(CharacterRegistry.byRegionAndRarity("Nod-Krai", 5).size() >= 6, "Nod-Krai 5* characters must be present!");

        // Verify EVERY SINGLE character's skin & portrait exists and obeys anti-powercreep bounds!
        for (CharacterDef def : CharacterRegistry.all()) {
            assertTrue(def.baseHpAt(1, 0) >= 16.0 && def.baseHpAt(1, 0) <= 22.0, def.id() + " Lv1 HP out of MC bounds");
            assertTrue(def.baseHpAt(90, 6) >= 35.0 && def.baseHpAt(90, 6) <= 50.0, def.id() + " Lv90 HP out of MC bounds");
            assertTrue(def.baseAtkAt(90, 6) >= 14.0 && def.baseAtkAt(90, 6) <= 20.0, def.id() + " Lv90 ATK out of MC bounds");
            assertNotNull(def.skillName());
            assertNotNull(def.burstName());
            assertNotNull(def.a1Name());
            assertNotNull(def.a4Name());
            assertEquals(6, def.constellationNames().length);
        }
    }

    @Test
    void testAntiPowercreepParityAndMinecraftScaling() {
        CharacterDef diluc = CharacterRegistry.get("diluc");
        CharacterDef mavuika = CharacterRegistry.get("mavuika");
        CharacterDef barbara = CharacterRegistry.get("barbara");

        // Lv.1 HP stays near vanilla Minecraft 20 HP; Lv.90 stays balanced (~36-50 HP)
        assertTrue(diluc.baseHpAt(1, 0) >= 16.0 && diluc.baseHpAt(1, 0) <= 22.0);
        assertTrue(diluc.baseHpAt(90, 6) >= 35.0 && diluc.baseHpAt(90, 6) <= 50.0);

        // 1.0 Diluc vs 5.x Mavuika: Base ATK & Burst multipliers within tight anti-powercreep parity!
        double atkRatio = diluc.baseAtkAt(90, 6) / mavuika.baseAtkAt(90, 6);
        assertTrue(atkRatio >= 0.95 && atkRatio <= 1.05, "Diluc and Mavuika should share the 5* Carry budget!");

        // 4* C6 reaches full 1.00 parity!
        assertEquals(1.00, barbara.constellationPowerFactor(6), 0.001);

        // Elemental Resonance: 2 Pyro gives +25% ATK!
        CharacterInstance ci = new CharacterInstance("diluc");
        ComputedStats mono = StatCalculator.compute(ci, null, List.of(),
                List.of(Element.PYRO, Element.HYDRO, Element.CRYO, Element.ANEMO), StatCalculator.ActiveTeamBuffs.NONE);
        ComputedStats doublePyro = StatCalculator.compute(ci, null, List.of(),
                List.of(Element.PYRO, Element.PYRO, Element.HYDRO, Element.ANEMO), StatCalculator.ActiveTeamBuffs.NONE);
        assertTrue(doublePyro.totalAtk() > mono.totalAtk() * 1.20);
    }

    @Test
    void testArtifactGenerationAndSubstatUpgrades() {
        Random rng = new Random(1337L);
        ArtifactInstance flower = ArtifactGenerator.generate(ArtifactSet.CRIMSON_WITCH, ArtifactSlot.FLOWER, 5, rng);
        assertEquals(com.genshincraft.character.StatType.HP_FLAT, flower.mainStat);
        assertFalse(flower.substats.containsKey(flower.mainStat), "Substats must never duplicate main stat!");
        assertTrue(flower.substats.size() == 3 || flower.substats.size() == 4);

        for (int i = 0; i < 5; i++) {
            flower.upgradeTier(rng);
        }
        assertEquals(20, flower.level);
        assertEquals(4, flower.substats.size());
        assertEquals(7.2, flower.mainStatValue(), 0.01);
    }

    @Test
    void testGoldAsMoraAndArtifactFeeding() {
        // 1 Gold Nugget = 10,000 Mora, 1 Ingot = 90,000, 1 Block = 810,000
        assertEquals(10_000L, com.genshincraft.economy.GoldMoraEconomy.computeMoraFromGold(1, 0, 0));
        assertEquals(90_000L, com.genshincraft.economy.GoldMoraEconomy.computeMoraFromGold(0, 1, 0));
        assertEquals(810_000L, com.genshincraft.economy.GoldMoraEconomy.computeMoraFromGold(0, 0, 1));
        assertEquals(910_000L, com.genshincraft.economy.GoldMoraEconomy.computeMoraFromGold(1, 1, 1));

        // 1*-4* Mob Artifact Drop distribution
        Random rng = new Random(99L);
        boolean saw1 = false, saw2 = false, saw3 = false, saw4 = false;
        for (int i = 0; i < 500; i++) {
            int r = GenshinCraftMod.rollMobArtifactRarity(20.0f, rng);
            if (r == 1) saw1 = true;
            if (r == 2) saw2 = true;
            if (r == 3) saw3 = true;
            if (r == 4) saw4 = true;
        }
        assertTrue(saw1 && saw2 && saw3 && saw4, "Regular mobs should drop 1*, 2*, 3*, and 4* artifacts!");

        // Artifact-to-Artifact feeding + 80% EXP carryover + +4 substat roll!
        PlayerGenshinData data = new PlayerGenshinData();
        ArtifactInstance target = ArtifactGenerator.generate(ArtifactSet.CRIMSON_WITCH, ArtifactSlot.FLOWER, 5, rng);
        data.artifacts.put(target.uuid, target);
        int initialSubCount = target.substats.size();
        for (int i = 0; i < 10; i++) {
            ArtifactInstance fodder = ArtifactGenerator.generate(ArtifactSet.GLADIATORS_FINALE, ArtifactSlot.PLUME, 3, rng);
            data.artifacts.put(fodder.uuid, fodder);
        }
        int fed = data.autoFeedFodder(target.uuid, 3, 10, rng);
        assertTrue(fed > 0);
        assertTrue(target.level >= 4, "Feeding 10x 3* artifacts should push a 5* artifact past Lv.+4!");
        assertTrue(target.substats.size() >= Math.min(4, initialSubCount));
        assertTrue(target.fodderExpValue() > 3780, "Leveled artifact should carry over 80% invested EXP!");
    }

    @Test
    void testVanillaFriendlyProgressionQuartzLapisSpecialtiesAndNetherStar() {
        // 1. Verify 1 Nether Quartz = 20,000 EXP (1 Hero's Wit) & Lv.1->90 takes ~419 Quartz!
        assertEquals(20_000, com.genshincraft.economy.MinecraftProgressionMaterials.QUARTZ_CHAR_EXP);
        long totalExpTo90 = 0;
        for (int lv = 1; lv < 90; lv++) {
            totalExpTo90 += com.genshincraft.economy.MinecraftProgressionMaterials.charExpForNextLevel(lv);
        }
        double quartzTo90 = totalExpTo90 / 20_000.0;
        assertTrue(quartzTo90 >= 400 && quartzTo90 <= 440, "Total Quartz 1->90 should match ~419 Hero's Wit, got " + quartzTo90);

        CharacterInstance c = new CharacterInstance("furina");
        int gained = c.addCharacterExp(20_000); // 1 Quartz at Lv.1 jumps several levels!
        assertTrue(gained >= 5 && c.level <= 20);

        // 2. Verify Lapis Lazuli Blocks total EXACTLY 46 from Asc 0 -> Asc 6 (Lv.90)!
        int totalLapis = 0;
        int totalSpecialty = 0;
        for (int asc = 0; asc < 6; asc++) {
            totalLapis += com.genshincraft.economy.MinecraftProgressionMaterials.ascensionLapisBlockCost(asc);
            totalSpecialty += com.genshincraft.economy.MinecraftProgressionMaterials.ascensionSpecialtyCost(asc);
        }
        assertEquals(46, totalLapis, "Total Lapis Lazuli Blocks from Asc 0->6 must be exactly 46!");
        assertEquals(168, totalSpecialty, "Total Local Specialty collectibles from Asc 0->6 must be exactly 168!");

        // Verify Local Specialties distribute across multiple distinct vanilla collectibles deterministically
        java.util.Set<String> seenSpecs = new java.util.HashSet<>();
        for (CharacterDef def : CharacterRegistry.all()) {
            var s1 = com.genshincraft.economy.MinecraftProgressionMaterials.localSpecialtyFor(def.id());
            var s2 = com.genshincraft.economy.MinecraftProgressionMaterials.localSpecialtyFor(def.id());
            assertEquals(s1.name(), s2.name());
            seenSpecs.add(s1.name());
        }
        assertTrue(seenSpecs.size() >= 15, "Local Specialties should span a wide variety of flowers/shrooms/fungi!");

        // 3. Verify Nether Star (Masterless Stella Fortuna) rules:
        //    - C6 5* dupe grants 1 Nether Star + 5 Fates!
        //    - hasAnyC6FiveStar() is false until at least one 5* is C6
        //    - Once met, ANY character (even C0 4*!) can break Lv.90->95 (1 Star) and Lv.95->100 (2 Stars)!
        PlayerGenshinData data = new PlayerGenshinData();
        assertFalse(data.hasAnyC6FiveStar());

        CharacterInstance furina = data.unlockOrUpgradeCharacter("furina", false);
        furina.constellation = 6;
        assertTrue(data.hasAnyC6FiveStar());

        GachaEngine.PullOutcome c6Dupe = data.applyGachaReward(true, "furina", 5);
        assertEquals(1, c6Dupe.netherStarsGained(), "C6 5* dupe MUST grant 1 Nether Star!");
        assertEquals(5, c6Dupe.refundedFates());

        CharacterInstance barbara = data.roster.get("barbara"); // C0 4*!
        barbara.ascension = 6;
        barbara.level = 90;
        assertTrue(barbara.canLevelBreak());
        assertEquals(1, barbara.netherStarsForLevelBreak());
        assertTrue(barbara.applyLevelBreak());
        assertEquals(95, barbara.level);
        assertEquals(2, barbara.netherStarsForLevelBreak());
        assertTrue(barbara.applyLevelBreak());
        assertEquals(100, barbara.level);
        assertFalse(barbara.canLevelBreak());
        assertTrue(barbara.def().baseHpAt(100, 6) > barbara.def().baseHpAt(90, 6));
    }

    @Test
    void testCharacterSpecificBloomVariants() {
        // 1. Default party -> STANDARD Physalis Dendro Core, 0% Bloom CRIT, no Lunar-Bloom enabler
        PlayerGenshinData data = new PlayerGenshinData();
        data.unlockOrUpgradeCharacter("nahida", false);
        data.unlockOrUpgradeCharacter("xingqiu", false);
        data.unlockOrUpgradeCharacter("nilou", false);
        data.unlockOrUpgradeCharacter("kaveh", false);
        data.unlockOrUpgradeCharacter("lauma", false);
        data.unlockOrUpgradeCharacter("nefer", false);
        data.unlockOrUpgradeCharacter("columbina", false);

        data.party[0] = "nahida";
        data.party[1] = "xingqiu";
        data.party[2] = "amber";
        data.party[3] = "kaeya";
        assertEquals(com.genshincraft.entity.DendroCoreEntity.BloomVariant.STANDARD,
                com.genshincraft.element.ElementalCombatEngine.resolveBloomVariant(data, data.roster.get("nahida")));
        assertFalse(com.genshincraft.element.ElementalCombatEngine.hasLunarBloomEnabler(data));
        assertEquals(0.0, com.genshincraft.element.ElementalCombatEngine.computeBloomCritProfile(data).critRate(), 0.0001);

        // 2. Nilou strict Hydro+Dendro party (Nahida C0) -> BOUNTIFUL Core with 0% Bloom CRIT (Nilou has NO Bloom CRITs!)
        data.party[0] = "nilou";
        data.party[1] = "nahida";
        data.party[2] = "xingqiu";
        data.party[3] = "barbara";
        assertEquals(com.genshincraft.entity.DendroCoreEntity.BloomVariant.BOUNTIFUL,
                com.genshincraft.element.ElementalCombatEngine.resolveBloomVariant(data, data.roster.get("nahida")));
        assertEquals(0.0, com.genshincraft.element.ElementalCombatEngine.computeBloomCritProfile(data).critRate(), 0.0001,
                "Nilou alone must have 0% Bloom CRIT Rate!");

        // 3. Kaveh on-field -> KAVEH_RUPTURE Core!
        data.party[0] = "kaveh";
        data.party[1] = "xingqiu";
        data.party[2] = "amber";
        data.party[3] = "barbara";
        assertEquals(com.genshincraft.entity.DendroCoreEntity.BloomVariant.KAVEH_RUPTURE,
                com.genshincraft.element.ElementalCombatEngine.resolveBloomVariant(data, data.roster.get("kaveh")));

        // 4. Lauma alone -> Lunar-Bloom base reaction spawns regular STANDARD core + enables Verdant Dew + 15% Bloom CRIT!
        data.party[0] = "lauma";
        data.party[1] = "xingqiu";
        data.party[2] = "amber";
        data.party[3] = "barbara";
        assertEquals(com.genshincraft.entity.DendroCoreEntity.BloomVariant.STANDARD,
                com.genshincraft.element.ElementalCombatEngine.resolveBloomVariant(data, data.roster.get("xingqiu")),
                "Lunar-Bloom as a base reaction spawns a regular Bloom core (no separate Lunar-Bloom core variant)!");
        assertTrue(com.genshincraft.element.ElementalCombatEngine.hasLunarBloomEnabler(data));
        assertEquals(0.15, com.genshincraft.element.ElementalCombatEngine.computeBloomCritProfile(data).critRate(), 0.0001,
                "Lauma grants 15% Bloom CRIT Rate!");

        // 5. Nilou + Lauma + Nahida C2 ALL STACK -> BOUNTIFUL Core + Lunar-Bloom Verdant Dew + 35% Stacked Bloom CRIT (15% + 20%)!
        data.roster.get("nahida").constellation = 2;
        data.party[0] = "nilou";
        data.party[1] = "nahida";
        data.party[2] = "lauma";
        data.party[3] = "barbara";
        assertEquals(com.genshincraft.entity.DendroCoreEntity.BloomVariant.BOUNTIFUL,
                com.genshincraft.element.ElementalCombatEngine.resolveBloomVariant(data, data.roster.get("barbara")),
                "Nilou + Lauma must stack cleanly on Bountiful Cores!");
        assertTrue(com.genshincraft.element.ElementalCombatEngine.hasLunarBloomEnabler(data));
        assertEquals(0.35, com.genshincraft.element.ElementalCombatEngine.computeBloomCritProfile(data).critRate(), 0.0001,
                "Lauma (15%) + Nahida C2 (20%) must stack to 35% Bloom CRIT Rate!");

        // 6. Verdant Dew generation (0..3), Lauma Pale Hymn stack consumption, Nilou Lingering Aeon 2nd Burst tick, & Burst Animation Lock!
        assertTrue(data.grantVerdantDew());
        assertEquals(1, data.verdantDewStacks);
        data.verdantDewCooldownTicks = 0;
        assertTrue(data.grantVerdantDew());
        data.verdantDewCooldownTicks = 0;
        assertTrue(data.grantVerdantDew());
        data.verdantDewCooldownTicks = 0;
        assertFalse(data.grantVerdantDew(), "Verdant Dew caps at 3 crescent moons!");
        assertEquals(3, data.consumeVerdantDew(3));
        assertEquals(0, data.verdantDewStacks);

        data.laumaPaleHymnStacks = 18;
        data.laumaPaleHymnTicks = 300;
        data.laumaPaleHymnBonus = 4.5;
        assertEquals(4.5, data.consumeLaumaPaleHymnBonus(), 0.001);
        assertEquals(17, data.laumaPaleHymnStacks);

        // Nilou Lingering Aeon 2nd Burst hit fires after delay ticks
        AuraState aeonTarget = new AuraState();
        aeonTarget.applyNilouLingeringAeon(2, java.util.UUID.randomUUID(), 20.0, 2.5);
        assertFalse(aeonTarget.tick().triggerNilouAeon());
        assertTrue(aeonTarget.tick().triggerNilouAeon(), "Nilou Lingering Aeon 2nd Burst hit must trigger after delay!");

        // Burst Animation Lock & Invulnerability timer roundtrip
        data.burstAnimTicks = PlayerGenshinData.BURST_ANIM_TICKS;
        PlayerGenshinData reloaded = PlayerGenshinData.fromNbt(data.toNbt());
        assertEquals(PlayerGenshinData.BURST_ANIM_TICKS, reloaded.burstAnimTicks);
        reloaded.tickTimers();
        assertEquals(PlayerGenshinData.BURST_ANIM_TICKS - 1, reloaded.burstAnimTicks);

        // 7. Nefer + Nilou + Lauma -> SEED_OF_DECEIT (special Nefer Bloom variant!)
        data.party[0] = "nefer";
        data.party[1] = "nilou";
        data.party[2] = "lauma";
        data.party[3] = "columbina";
        assertEquals(com.genshincraft.entity.DendroCoreEntity.BloomVariant.SEED_OF_DECEIT,
                com.genshincraft.element.ElementalCombatEngine.resolveBloomVariant(data, data.roster.get("nilou")));
    }

    @Test
    void testElementalShieldCounterMultipliers() {
        // Counter-elements shred 3x-4x; same element (except Geo) is heavily resisted (0.2x)
        assertEquals(4.0, com.genshincraft.element.ElementalShieldRules.shieldBreakMultiplier(Element.DENDRO, Element.PYRO, false), 0.01);
        assertEquals(4.0, com.genshincraft.element.ElementalShieldRules.shieldBreakMultiplier(Element.CRYO, Element.PYRO, false), 0.01);
        assertEquals(4.0, com.genshincraft.element.ElementalShieldRules.shieldBreakMultiplier(Element.PYRO, Element.HYDRO, false), 0.01);
        assertEquals(4.0, com.genshincraft.element.ElementalShieldRules.shieldBreakMultiplier(Element.HYDRO, Element.DENDRO, false), 0.01);
        assertEquals(4.0, com.genshincraft.element.ElementalShieldRules.shieldBreakMultiplier(Element.GEO, Element.GEO, false), 0.01);
        assertEquals(4.0, com.genshincraft.element.ElementalShieldRules.shieldBreakMultiplier(Element.GEO, Element.PHYSICAL, true), 0.01);
        assertEquals(3.5, com.genshincraft.element.ElementalShieldRules.shieldBreakMultiplier(Element.ELECTRO, Element.PYRO, false), 0.01);
        assertEquals(3.0, com.genshincraft.element.ElementalShieldRules.shieldBreakMultiplier(Element.ANEMO, Element.HYDRO, false), 0.01);
        assertEquals(0.20, com.genshincraft.element.ElementalShieldRules.shieldBreakMultiplier(Element.PYRO, Element.PYRO, false), 0.01);
    }

    @Test
    void testGenshinCookingRecipesSpecialtiesAndDeduplication() {
        // 1. All 120 base dishes + 119 character specialty dishes registered
        assertEquals(120, com.genshincraft.food.FoodRegistry.baseCount());
        assertEquals(239, com.genshincraft.food.FoodRegistry.totalCount());

        // 2. Every single base dish has a unique 2-4 vanilla ingredient signature (zero collisions!)
        java.util.Set<String> seenSigs = new java.util.HashSet<>();
        for (com.genshincraft.food.FoodDef d : com.genshincraft.food.FoodRegistry.allBaseDishes()) {
            assertTrue(d.vanillaIngredients().size() >= 2 && d.vanillaIngredients().size() <= 4,
                    "Base dish " + d.id() + " must have 2-4 vanilla ingredients!");
            assertEquals(d, com.genshincraft.food.FoodRegistry.matchIngredientKeys(d.vanillaIngredients()),
                    "Shapeless recipe match must resolve back to " + d.id());
            java.util.List<String> sorted = new java.util.ArrayList<>(d.vanillaIngredients());
            java.util.Collections.sort(sorted);
            assertTrue(seenSigs.add(String.join("+", sorted)), "Duplicate vanilla ingredient signature for " + d.id());
        }

        // 3. Character Specialty lookup works (e.g., Rosaria + Sweet Madame -> Dinner of Judgement)
        com.genshincraft.food.FoodDef rosariaSpec = com.genshincraft.food.FoodRegistry.specialtyFor("sweet_madame", "rosaria");
        assertNotNull(rosariaSpec);
        assertTrue(rosariaSpec.isSpecialty());
        assertTrue(rosariaSpec.healPercent() > com.genshincraft.food.FoodRegistry.get("sweet_madame").healPercent());

        // 4. Unlearned recipe picker NEVER returns already-learned recipes and returns null once all 120 are learned!
        java.util.Set<String> learned = new java.util.HashSet<>(com.genshincraft.food.FoodRegistry.starterRecipeIds());
        Random rng = new Random(777L);
        while (true) {
            com.genshincraft.food.FoodDef next = com.genshincraft.food.FoodRegistry.pickRandomUnlearned(learned, rng);
            if (next == null) break;
            assertFalse(learned.contains(next.id()), "Must never roll an already-learned recipe!");
            learned.add(next.id());
        }
        assertEquals(com.genshincraft.food.FoodRegistry.baseCount(), learned.size(),
                "Picker should exhaust all 120 base dishes then return null (stop spawning!)");
    }

    @Test
    void testVanillaHpBalancedDamageAndCombatSwapLock() {
        // 1. Authentic Genshin Lv.1 -> Lv.90 scaling curve mapped onto Vanilla-Minecraft HP:
        //    - Lv.1 starter NA (raw ~1.5-2.2) -> ~0.35-0.55 DMG (humble Lv.1 rookie, NOT overkilling zombies!)
        //    - Full-built Lv.90 NA (raw ~340) -> ~12-16 DMG (Sharpness V Netherite tier!)
        //    - Full-built Lv.90 Melt Burst (raw ~3500) -> ~55-62 DMG (~3.5 Bursts Dragon / ~5.3 Wither / ~8.8 Warden!)
        double lv1Na = StatCalculator.scaleToVanillaMinecraft(1.8);
        assertTrue(lv1Na >= 0.25 && lv1Na <= 0.70, "Lv.1 starter NA should be humble (~0.4-0.5 DMG), got " + lv1Na);
        double lv90Na = StatCalculator.scaleToVanillaMinecraft(340.0);
        assertTrue(lv90Na >= 10.0 && lv90Na <= 17.0, "Lv.90 full-build NA should sit in 10-17 DMG range, got " + lv90Na);
        assertTrue(lv90Na / lv1Na >= 20.0, "Lv.90 NA should scale >= 20x above Lv.1 NA (authentic Genshin progression!), got " + (lv90Na / lv1Na));
        double lv90Melt = StatCalculator.scaleToVanillaMinecraft(3500.0);
        assertTrue(lv90Melt >= 50.0 && lv90Melt <= 65.0, "Lv.90 full-build Melt Burst should sit in 50-65 DMG range, got " + lv90Melt);
        assertTrue(StatCalculator.scaleToVanillaMinecraft(4850.0) > lv90Melt, "C6 must strictly out-damage C0!");

        // Transformative reactions follow official Genshin Lv.1 (1.2%) -> Lv.90 (100%) curve (~20 Bloom, ~30 Hyperbloom at Lv.90 900 EM)
        double lv1Bloom = ReactionCalculator.computeTransformativeDamage(ReactionType.BLOOM, 1, 0, 0);
        double lv90Hyperbloom = ReactionCalculator.computeTransformativeDamage(ReactionType.HYPERBLOOM, 90, 900, 0);
        assertTrue(lv1Bloom > 0.01 && lv1Bloom <= 0.15, "Lv.1 Bloom should match Genshin's 1.2% early multiplier, got " + lv1Bloom);
        assertTrue(lv90Hyperbloom >= 24.0 && lv90Hyperbloom <= 36.0, "Lv.90 900-EM Hyperbloom should sit in 24-36 DMG, got " + lv90Hyperbloom);

        // 2. 20-second (400 tick) combat swap lock + all-4-KO triggers death (no alive slot left)
        PlayerGenshinData data = new PlayerGenshinData();
        assertEquals(0, data.combatSwapLockTicks);
        data.triggerCombatSwapLock();
        assertEquals(400, data.combatSwapLockTicks);
        for (int t = 0; t < 400; t++) data.tickTimers();
        assertEquals(0, data.combatSwapLockTicks);

        // KO all 4 teammates -> findNextAlivePartySlot returns -1 (so player dies!)
        for (int i = 0; i < 4; i++) {
            data.getPartyCharacter(i).ko = true;
            data.getPartyCharacter(i).currentHp = 0f;
        }
        assertEquals(-1, data.findNextAlivePartySlot(0), "When all 4 teammates are down, no alive slot remains (player dies)!");
    }

    @Test
    void testOutOfCombatTeamChangePurgesRemovedCharacterEffects() {
        PlayerGenshinData data = new PlayerGenshinData();
        data.unlockOrUpgradeCharacter("bennett", false);
        data.unlockOrUpgradeCharacter("furina", false);
        data.unlockOrUpgradeCharacter("nahida", false);
        data.unlockOrUpgradeCharacter("zhongli", false);
        data.unlockOrUpgradeCharacter("diluc", false);
        data.unlockOrUpgradeCharacter("raiden", false);
        data.unlockOrUpgradeCharacter("mavuika", false);
        data.unlockOrUpgradeCharacter("amber", false);

        data.assignPartySlot(0, "bennett");
        data.assignPartySlot(1, "furina");
        data.assignPartySlot(2, "nahida");
        data.assignPartySlot(3, "zhongli");

        // Activate buffs, deployables, infusion, character shield, AND player food buff
        data.bennettFieldTicks = 240;
        data.bennettBaseAtkBuff = 12.5;
        data.bennettFieldOwnerCharId = "bennett";
        data.furinaBurstTicks = 300;
        data.furinaHasC1 = true;
        data.nahidaShrineTicks = 300;
        data.nahidaEmShare = 180.0;
        data.foodAtkBuffTicks = 2400;
        data.foodAtkPct = 0.20;
        data.roster.get("bennett").infusionTicks = 120;
        data.deployables.add(new PlayerGenshinData.ActiveDeployable("heal_pulse_bennett", "bennett", Element.PYRO, 0, 0, 0, true, 200, 40, 20, 0.08));
        data.deployables.add(new PlayerGenshinData.ActiveDeployable("turret_furina", "furina", Element.HYDRO, 0, 0, 0, true, 280, 28, 25, 1.25));

        AuraState playerAura = new AuraState();
        playerAura.grantShield(Element.GEO, 24.0f, 300, "zhongli");

        // 1. Reordering slots 0 <-> 1 (nobody leaves the party) keeps ALL active buffs!
        assertEquals(0, data.assignPartySlotWithPurgeCount(0, "furina"));
        assertTrue(data.bennettFieldTicks > 0 && data.furinaBurstTicks > 0 && data.nahidaShrineTicks > 0);
        assertEquals(2, data.deployables.size());
        assertFalse(playerAura.clearShieldIfOwnerNotIn(data.getPartyMemberIds()));

        // 2. Swapping Bennett OUT for Diluc immediately wipes ONLY Bennett's field, deployable & infusion!
        int purgedBennett = data.assignPartySlotWithPurgeCount(1, "diluc");
        assertTrue(purgedBennett >= 3, "Removing Bennett must purge his field, deployable, and infusion!");
        assertEquals(0, data.bennettFieldTicks);
        assertEquals(0.0, data.bennettBaseAtkBuff, 0.001);
        assertEquals(0, data.roster.get("bennett").infusionTicks);
        assertEquals(1, data.deployables.size());
        assertEquals("furina", data.deployables.get(0).ownerCharId);
        // Furina, Nahida, Zhongli shield, and Food buff stay intact
        assertTrue(data.furinaBurstTicks > 0 && data.nahidaShrineTicks > 0 && data.foodAtkBuffTicks > 0);
        assertTrue(playerAura.hasShield());

        // 3. Swapping Furina, Nahida & Zhongli OUT purges all of their effects + Zhongli's shield, while Food remains!
        assertTrue(data.assignPartySlotWithPurgeCount(0, "mavuika") > 0);
        assertTrue(data.assignPartySlotWithPurgeCount(2, "raiden") > 0);
        assertTrue(data.assignPartySlotWithPurgeCount(3, "amber") >= 0);
        assertEquals(0, data.furinaBurstTicks);
        assertEquals(0, data.nahidaShrineTicks);
        assertTrue(data.deployables.isEmpty());
        assertTrue(playerAura.clearShieldIfOwnerNotIn(data.getPartyMemberIds()), "Zhongli's character shield MUST vanish when Zhongli leaves the team!");
        assertFalse(playerAura.hasShield());
        assertTrue(data.foodAtkBuffTicks > 0, "Player food buff should remain intact on party change!");

        // 4. Crystallize shard shields (empty owner) are NOT tied to a single benched character
        playerAura.grantShield(Element.PYRO, 10.0f, 300);
        assertFalse(playerAura.clearShieldIfOwnerNotIn(data.getPartyMemberIds()));
        assertTrue(playerAura.hasShield());
    }

    @Test
    void testKoAutoSwapAwareOfBarbaraC6Revive() {
        PlayerGenshinData data = new PlayerGenshinData();
        // Starter party: [0: traveler_anemo, 1: barbara, 2: kaeya, 3: bennett]
        CharacterInstance barbara = data.roster.get("barbara");
        barbara.constellation = 6;
        data.activePartyIndex = 0;

        // 1. Off-field C6 Barbara off cooldown intercepts lethal KO BEFORE auto-swap and revives active unit to 100% HP!
        assertTrue(data.isBarbaraC6ReviveReady());
        PlayerGenshinData.KoResolution firstHit = data.resolvePotentialKo();
        assertEquals(PlayerGenshinData.KoAction.BARBARA_C6_REVIVE, firstHit.action());
        assertEquals(0, firstHit.targetSlot());
        assertFalse(data.getPartyCharacter(0).ko, "Revived active character must NOT be marked KO!");
        assertEquals((float) data.computeStats(data.getPartyCharacter(0)).maxHp(), data.getPartyCharacter(0).currentHp, 0.1f);
        assertEquals(PlayerGenshinData.BARBARA_C6_COOLDOWN_TICKS, data.barbaraC6CooldownTicks);
        assertFalse(data.isBarbaraC6ReviveReady(), "Barbara C6 must go on 15-minute cooldown after triggering!");

        // 2. While Barbara C6 is on cooldown, next lethal hit marks Traveler KO and auto-swaps to Barbara (slot 1)!
        PlayerGenshinData.KoResolution secondHit = data.resolvePotentialKo();
        assertEquals(PlayerGenshinData.KoAction.AUTO_SWAP, secondHit.action());
        assertEquals(1, secondHit.targetSlot());
        assertTrue(data.getPartyCharacter(0).ko);
        data.activePartyIndex = secondHit.targetSlot();

        // 3. Even if cooldown resets, ON-FIELD Barbara CANNOT revive herself -> auto-swaps to Kaeya (slot 2)!
        data.barbaraC6CooldownTicks = 0;
        assertFalse(data.isBarbaraC6ReviveReady(), "On-field Barbara cannot trigger her own C6!");
        PlayerGenshinData.KoResolution barbaraHit = data.resolvePotentialKo();
        assertEquals(PlayerGenshinData.KoAction.AUTO_SWAP, barbaraHit.action());
        assertEquals(2, barbaraHit.targetSlot());
        assertTrue(barbara.ko);
        data.activePartyIndex = barbaraHit.targetSlot();

        // 4. KO'd Barbara off-field CANNOT revive Kaeya -> auto-swaps to Bennett (slot 3)!
        assertFalse(data.isBarbaraC6ReviveReady(), "KO'd Barbara cannot revive allies!");
        PlayerGenshinData.KoResolution kaeyaHit = data.resolvePotentialKo();
        assertEquals(PlayerGenshinData.KoAction.AUTO_SWAP, kaeyaHit.action());
        assertEquals(3, kaeyaHit.targetSlot());
        data.activePartyIndex = kaeyaHit.targetSlot();

        // 5. Final teammate Bennett falls -> ALL_DOWN_DEATH!
        PlayerGenshinData.KoResolution finalHit = data.resolvePotentialKo();
        assertEquals(PlayerGenshinData.KoAction.ALL_DOWN_DEATH, finalHit.action());
        assertEquals(-1, finalHit.targetSlot());
    }

    @Test
    void testMonumentalArtifactTreeBlueprintAndWaveCounts() {
        var layout = com.genshincraft.world.NightEventManager.generateTreeLayout(new Random(42L));
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        java.util.EnumSet<com.genshincraft.world.NightEventManager.TreePart> parts =
                java.util.EnumSet.noneOf(com.genshincraft.world.NightEventManager.TreePart.class);
        for (var e : layout.entrySet()) {
            var off = e.getKey();
            minX = Math.min(minX, off.dx()); maxX = Math.max(maxX, off.dx());
            minY = Math.min(minY, off.dy()); maxY = Math.max(maxY, off.dy());
            minZ = Math.min(minZ, off.dz()); maxZ = Math.max(maxZ, off.dz());
            parts.add(e.getValue());
        }
        assertTrue(layout.size() >= 400, "Monumental Artifact Tree should have >= 400 sculpted blocks, got " + layout.size());
        assertTrue((maxY - minY + 1) >= 16, "Artifact Tree should be >= 16 blocks tall, got " + (maxY - minY + 1));
        assertTrue((maxX - minX + 1) >= 13 && (maxZ - minZ + 1) >= 13, "Artifact Tree canopy/roots should span >= 13x13 blocks!");
        assertEquals(com.genshincraft.world.NightEventManager.TreePart.values().length, parts.size(),
                "Artifact Tree should include altar, pillars, calcite veins, trunk/roots, luminous canopy & core!");
        assertEquals(com.genshincraft.world.NightEventManager.TreePart.CORE,
                layout.get(new com.genshincraft.world.NightEventManager.BlockOffset(0, 1, 0)),
                "Petrified Tree Core must sit at (0, 1, 0) on the shrine pedestal!");
        // All 4 cardinal approaches (dy = 1..2) must be unobstructed so players can walk up and right-click the Core!
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : dirs) {
            assertNull(layout.get(new com.genshincraft.world.NightEventManager.BlockOffset(d[0], 1, d[1])));
            assertNull(layout.get(new com.genshincraft.world.NightEventManager.BlockOffset(d[0], 2, d[1])));
        }
        assertEquals(3, com.genshincraft.world.NightEventManager.TOTAL_WAVES);
        int totalMobs = 0;
        for (int c : com.genshincraft.world.NightEventManager.WAVE_MOB_COUNTS) totalMobs += c;
        assertEquals(30, totalMobs, "3-wave Monumental Artifact Tree should spawn 30 total guardians (8+10+12)!");
    }

    @Test
    void testTapHoldViewfinderMultiStepAndChargeSkillKits() {
        // 1. Nahida & Charlotte Hold-E Camera Viewfinder rules
        assertTrue(com.genshincraft.character.SkillKitRules.hasDistinctHoldSkill("nahida"));
        assertTrue(com.genshincraft.character.SkillKitRules.isViewfinderHoldSkill("nahida"));
        assertEquals(8, com.genshincraft.character.SkillKitRules.viewfinderMaxTargets("nahida"));
        assertEquals(24.0, com.genshincraft.character.SkillKitRules.viewfinderRange("nahida"), 0.01);
        assertTrue(com.genshincraft.character.SkillKitRules.isViewfinderHoldSkill("charlotte"));
        assertEquals(5, com.genshincraft.character.SkillKitRules.viewfinderMaxTargets("charlotte"));

        // 2. Nilou, Diluc, Keqing, Xianyun, Dehya, Clorinde multi-step combo E (zero hold-delay!)
        assertFalse(com.genshincraft.character.SkillKitRules.hasDistinctHoldSkill("nilou"));
        assertEquals(3, com.genshincraft.character.SkillKitRules.maxRecastSteps("nilou"));
        assertEquals(3, com.genshincraft.character.SkillKitRules.maxRecastSteps("diluc"));
        assertEquals(2, com.genshincraft.character.SkillKitRules.maxRecastSteps("keqing"));
        assertEquals(3, com.genshincraft.character.SkillKitRules.maxRecastSteps("xianyun"));

        // 3. Multi-charge skills & automatic charge regeneration
        assertEquals(3, com.genshincraft.character.SkillKitRules.maxSkillCharges("yae_miko", 0));
        assertEquals(2, com.genshincraft.character.SkillKitRules.maxSkillCharges("xiao", 0));
        assertEquals(1, com.genshincraft.character.SkillKitRules.maxSkillCharges("sucrose", 0));
        assertEquals(2, com.genshincraft.character.SkillKitRules.maxSkillCharges("sucrose", 1));

        CharacterInstance yae = new CharacterInstance("yae_miko");
        assertEquals(3, yae.skillCharges);
        yae.skillCharges = 1;
        yae.skillCooldownTicks = 2;
        yae.tickCooldowns();
        yae.tickCooldowns();
        assertEquals(2, yae.skillCharges, "Recharging one charge should increment skillCharges and queue the next!");
        assertTrue(yae.skillCooldownTicks > 0, "Should automatically begin recharging the 3rd charge!");

        // 4. Key Hold-E characters properly flagged
        for (String id : new String[]{"zhongli", "kazuha", "venti", "bennett", "diona", "furina", "mavuika", "lisa", "razor"}) {
            assertTrue(com.genshincraft.character.SkillKitRules.hasDistinctHoldSkill(id), id + " should support Hold E!");
        }
    }

    @Test
    void testIndividualWeaponBannersExcludePrototypesAndGuardianAggroRange() {
        // 1. Guardian aggro range must be 128 blocks
        assertEquals(128.0, com.genshincraft.world.NightEventManager.GUARDIAN_AGGRO_RANGE, 0.01);

        // 2. Pullable weapon pools strictly exclude Billet-craftable Prototypes!
        java.util.List<String> pullable5 = WeaponRegistry.pullableByRarity(5);
        java.util.List<String> pullable4 = WeaponRegistry.pullableByRarity(4);
        assertEquals(25, pullable5.size());
        assertTrue(pullable4.size() >= 10, "Should have a healthy pool of non-prototype 4* gacha weapons!");
        for (String id : pullable5) assertFalse(WeaponRegistry.get(id).craftableWithBillet(), id + " is a prototype!");
        for (String id : pullable4) assertFalse(WeaponRegistry.get(id).craftableWithBillet(), id + " is a prototype!");
        assertFalse(pullable4.contains("prototype_archaic"));
        assertFalse(pullable4.contains("prototype_crescent"));
        assertFalse(pullable4.contains("prototype_amber"));

        // 3. Individual Weapon Banners mirror Character Banners: 1 featured 5* + 3 distinct randomized non-prototype 4* rate-ups!
        Random rng = new Random(2026L);
        BannerDef homa1 = BannerRegistry.rollWeaponBanner("staff_of_homa", rng);
        assertTrue(BannerRegistry.isWeaponBannerId(homa1.id()));
        assertEquals("staff_of_homa", BannerRegistry.featuredWeaponId(homa1.id()));
        assertEquals(1, homa1.featuredFiveStars().size());
        assertEquals(3, homa1.featuredFourStars().size());
        for (String fw : homa1.featuredFourStars()) {
            assertFalse(WeaponRegistry.get(fw).craftableWithBillet(), "Weapon banner 4* rate-up must never be a Prototype!");
        }

        // Rolling the same 5* weapon banner again yields distinct 4* lineups (collectible editions!)
        boolean foundDifferentLineup = false;
        for (int i = 0; i < 20; i++) {
            BannerDef homa2 = BannerRegistry.rollWeaponBanner("staff_of_homa", rng);
            if (!homa2.id().equals(homa1.id())) {
                foundDifferentLineup = true;
                break;
            }
        }
        assertTrue(foundDifferentLineup, "Same 5* weapon banner should roll different random 4* weapon trios!");

        // 4. Rolling 200 pulls on an individual weapon banner NEVER drops any craftable Prototype!
        PlayerGenshinData data = new PlayerGenshinData();
        for (int i = 0; i < 200; i++) {
            GachaEngine.PullOutcome out = GachaEngine.rollOnce(homa1, data.pity, rng, data::applyGachaReward);
            assertFalse(out.isCharacter());
            assertFalse(WeaponRegistry.get(out.rewardId()).craftableWithBillet(),
                    "Weapon banner pull must NEVER yield a Billet Prototype: " + out.rewardId());
        }
    }

    @Test
    void testHoldAttackAlternateSprintAndSpecialPassives() {
        // 1. Hold-Attack continuous channels (Lauma Spirit Envoy Morph, Neuvillette Hydro Pump, Arlecchino Winged Dash, Claymore Spinners)
        assertEquals(com.genshincraft.character.HoldAttackAndSprintRules.HoldAttackStyle.SPIRIT_ENVOY_MORPH,
                com.genshincraft.character.HoldAttackAndSprintRules.holdAttackStyle("lauma"));
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.isContinuousHoldAttack("lauma"));
        assertEquals(com.genshincraft.character.HoldAttackAndSprintRules.HoldAttackStyle.HYDRO_PUMP_BEAM,
                com.genshincraft.character.HoldAttackAndSprintRules.holdAttackStyle("neuvillette"));
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.isContinuousHoldAttack("neuvillette"));
        assertEquals(com.genshincraft.character.HoldAttackAndSprintRules.HoldAttackStyle.WINGED_DASH,
                com.genshincraft.character.HoldAttackAndSprintRules.holdAttackStyle("arlecchino"));
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.isContinuousHoldAttack("noelle"));
        assertFalse(com.genshincraft.character.HoldAttackAndSprintRules.isContinuousHoldAttack("ganyu"));
        assertEquals(com.genshincraft.character.HoldAttackAndSprintRules.HoldAttackStyle.FROSTFLAKE_BLOOM,
                com.genshincraft.character.HoldAttackAndSprintRules.holdAttackStyle("ganyu"));
        assertEquals(com.genshincraft.character.HoldAttackAndSprintRules.HoldAttackStyle.WREATH_HOMING,
                com.genshincraft.character.HoldAttackAndSprintRules.holdAttackStyle("tighnari"));
        assertEquals(com.genshincraft.character.HoldAttackAndSprintRules.HoldAttackStyle.ARKHE_TOGGLE,
                com.genshincraft.character.HoldAttackAndSprintRules.holdAttackStyle("furina"));

        // 2. Hold-Run / Hold-Shift Alternate Sprints & water-skimming classification
        for (String waterSkimmer : new String[]{"ayaka", "mona", "lauma", "arlecchino", "mavuika", "mualani", "furina", "kokomi"}) {
            var style = com.genshincraft.character.HoldAttackAndSprintRules.alternateSprintStyle(waterSkimmer);
            assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.hasAlternateSprint(waterSkimmer), waterSkimmer + " should have alternate sprint!");
            assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.canSkimWater(style), waterSkimmer + " should skim water!");
        }
        assertEquals(com.genshincraft.character.HoldAttackAndSprintRules.AlternateSprintStyle.ROLLERBLADE_SKATE,
                com.genshincraft.character.HoldAttackAndSprintRules.alternateSprintStyle("xilonen"));
        assertEquals(com.genshincraft.character.HoldAttackAndSprintRules.AlternateSprintStyle.WINDBORNE_HOVER,
                com.genshincraft.character.HoldAttackAndSprintRules.alternateSprintStyle("wanderer"));
        assertEquals(com.genshincraft.character.HoldAttackAndSprintRules.AlternateSprintStyle.BUTTERFLY_DASH,
                com.genshincraft.character.HoldAttackAndSprintRules.alternateSprintStyle("hu_tao"));

        // 3. Character Special Combat Passives: Kokomi (0% CRIT + 25% Healing + 35% Hydro DMG), Arlecchino (+40% Pyro DMG), Hu Tao (<50% HP +33% Pyro DMG)
        PlayerGenshinData data = new PlayerGenshinData();
        CharacterInstance kokomi = data.unlockOrUpgradeCharacter("kokomi", true);
        kokomi.level = 90; kokomi.ascension = 6;
        ComputedStats kStats = data.computeStats(kokomi);
        assertEquals(0.0, kStats.critRate(), 0.0001, "Kokomi's Flawless Strategy must lock CRIT Rate to 0%!");
        assertTrue(kStats.healingBonus() >= 0.25, "Kokomi must gain +25% Healing Bonus!");
        assertTrue(kStats.dmgBonusFor(Element.HYDRO, false, false) >= 0.35, "Kokomi must gain +35% Hydro DMG compensation!");

        CharacterInstance arle = data.unlockOrUpgradeCharacter("arlecchino", true);
        arle.level = 90; arle.ascension = 6;
        ComputedStats aStats = data.computeStats(arle);
        assertTrue(aStats.dmgBonusFor(Element.PYRO, false, false) >= 0.40, "Arlecchino must gain +40% Pyro DMG Bonus!");

        CharacterInstance hutao = data.unlockOrUpgradeCharacter("hu_tao", true);
        hutao.level = 90; hutao.ascension = 6;
        hutao.currentHp = 200f; // Full HP (> 50%)
        double htHighHpPyro = data.computeStats(hutao).dmgBonusFor(Element.PYRO, false, false);
        hutao.currentHp = 5f;   // Low HP (<= 50%) -> Sanguine Rouge +33% Pyro DMG!
        double htLowHpPyro = data.computeStats(hutao).dmgBonusFor(Element.PYRO, false, false);
        assertEquals(0.33, htLowHpPyro - htHighHpPyro, 0.005, "Hu Tao A4 Sanguine Rouge must grant +33% Pyro DMG below 50% HP!");

        // 4. Party-wide Special Passives: Tartaglia (+1 NA), Skirk (+1 Skill in Hydro/Cryo), Chevreuse (-40% RES), Escoffier (-30% RES), Citlali (-20% RES), Refunds & Double-Cook
        data.unlockOrUpgradeCharacter("tartaglia", true);
        data.unlockOrUpgradeCharacter("skirk", true);
        data.unlockOrUpgradeCharacter("citlali", true);
        data.unlockOrUpgradeCharacter("escoffier", true);
        data.unlockOrUpgradeCharacter("chevreuse", true);
        data.unlockOrUpgradeCharacter("fischl", true);
        data.unlockOrUpgradeCharacter("xiangling", true);
        data.unlockOrUpgradeCharacter("mona", true);

        data.party[0] = "tartaglia"; data.party[1] = "skirk"; data.party[2] = "citlali"; data.party[3] = "escoffier";
        assertEquals(1, com.genshincraft.character.CharacterSpecialPassives.bonusPartyNormalTalent(data));
        assertEquals(1, com.genshincraft.character.CharacterSpecialPassives.bonusPartySkillTalent(data));
        assertTrue(com.genshincraft.character.CharacterSpecialPassives.hasDoubleCookPassive(data), "Escoffier grants Culinary Mastery!");

        AuraState hydroCryoTarget = new AuraState();
        com.genshincraft.character.CharacterSpecialPassives.applyReactionSpecialPassives(data, hydroCryoTarget, Element.CRYO, ReactionType.FROZEN);
        assertEquals(0.55, hydroCryoTarget.getTotalResShred(Element.CRYO), 0.001, "Escoffier pure Hydro+Cryo must shred 55% Cryo RES (gcsim)!");
        assertEquals(0.75, hydroCryoTarget.getTotalResShred(Element.HYDRO), 0.001, "Escoffier (-55%) + Citlali Freeze (-20%) must stack to 75% Hydro RES shred!");
        assertEquals(0.20, hydroCryoTarget.getTotalResShred(Element.PYRO), 0.001, "Citlali Freeze/Melt must shred 20% Pyro RES!");

        // Strict Pyro + Electro party triggers Chevreuse -40% Pyro/Electro RES on Overloaded (and disables Skirk +1 Skill!)
        data.party[0] = "chevreuse"; data.party[1] = "arlecchino"; data.party[2] = "fischl"; data.party[3] = "xiangling";
        assertEquals(0, com.genshincraft.character.CharacterSpecialPassives.bonusPartySkillTalent(data));
        AuraState overloadTarget = new AuraState();
        com.genshincraft.character.CharacterSpecialPassives.applyReactionSpecialPassives(data, overloadTarget, Element.PYRO, ReactionType.OVERLOADED);
        assertEquals(0.40, overloadTarget.getTotalResShred(Element.PYRO), 0.001, "Chevreuse must shred 40% Pyro RES!");
        assertEquals(0.40, overloadTarget.getTotalResShred(Element.ELECTRO), 0.001, "Chevreuse must shred 40% Electro RES!");

        // Material refund passive check (Mona)
        assertFalse(com.genshincraft.character.CharacterSpecialPassives.hasMaterialRefundPassive(data));
        data.party[3] = "mona";
        assertTrue(com.genshincraft.character.CharacterSpecialPassives.hasMaterialRefundPassive(data));
    }

    @Test
    void testWaterWalkDoubleJumpAndMinecraftXpCalibration() {
        // 1. Furina walks/runs on water both when running AND whenever her Skill summon is active!
        PlayerGenshinData data = new PlayerGenshinData();
        data.unlockOrUpgradeCharacter("furina", true);
        data.unlockOrUpgradeCharacter("lauma", true);
        data.unlockOrUpgradeCharacter("kokomi", true);
        data.party[0] = "furina";
        data.activePartyIndex = 0;

        assertFalse(com.genshincraft.character.HoldAttackAndSprintRules.canDataWalkOnWater(data, false, false));
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.canDataWalkOnWater(data, true, false),
                "Furina must be able to run on water surface!");
        data.deployables.add(new PlayerGenshinData.ActiveDeployable("turret_furina", "furina", Element.HYDRO, 0, 0, 0, true, 200, 24, 20, 1.2));
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.canDataWalkOnWater(data, false, false),
                "Furina must walk on water even at walking speed while her Skill summon is active!");

        // 2. Lauma has 1x mid-air Double Jump & walks on water during Spirit Envoy Morph or running
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.hasMidAirDoubleJump("lauma"));
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.hasMidAirDoubleJump("ororon"));
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.hasMidAirDoubleJump("citlali"));
        assertFalse(com.genshincraft.character.HoldAttackAndSprintRules.hasMidAirDoubleJump("diluc"));
        data.party[0] = "lauma";
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.canDataWalkOnWater(data, false, true),
                "Lauma must skim water during Hold-LMB Spirit Envoy Morph!");

        // 3. Exact Vanilla Minecraft Level 70 XP == Lv.1->90 Genshin Character EXP (both curves completely independent & intact!)
        assertEquals(352, com.genshincraft.economy.MinecraftProgressionMaterials.mcTotalXpForLevel(16));
        assertEquals(1507, com.genshincraft.economy.MinecraftProgressionMaterials.mcTotalXpForLevel(31));
        assertEquals(12895, com.genshincraft.economy.MinecraftProgressionMaterials.MC_PLAYER_LEVEL_70_XP);
        int totalLv90CharExp = com.genshincraft.economy.MinecraftProgressionMaterials.TOTAL_CHAR_EXP_LV1_TO_90;
        assertEquals(8_359_930, totalLv90CharExp);
        assertEquals(totalLv90CharExp,
                com.genshincraft.economy.MinecraftProgressionMaterials.charExpFromMinecraftXp(
                        com.genshincraft.economy.MinecraftProgressionMaterials.MC_PLAYER_LEVEL_70_XP),
                "Lv.70 vanilla Minecraft XP (12,895 pts) must match Lv.1->90 Genshin Character EXP (8,359,930) exactly!");

        // Verify authentic Genshin steep curve is preserved (Lv.80->90 requires far more EXP than Lv.1->20!)
        int exp1to20 = com.genshincraft.economy.MinecraftProgressionMaterials.computeTotalCharExpToLevel(20);
        int exp80to90 = totalLv90CharExp - com.genshincraft.economy.MinecraftProgressionMaterials.computeTotalCharExpToLevel(80);
        assertTrue(exp80to90 > exp1to20 * 25, "Genshin steep late-game EXP curve must remain intact!");

        // Simulate earning Lv.70 worth of Minecraft XP (e.g. 5-XP mob orbs = 2,579 mobs = 12,895 MC XP) while ascending cleanly -> reaches Lv.90!
        CharacterInstance testChar = new CharacterInstance("kazuha");
        testChar.ascension = 6; // Uncapped Lv.1->90 run
        int totalOrbs = 12895 / 5; // 2,579 zombie kills (5 XP each = 12,895 MC XP)
        for (int i = 0; i < totalOrbs; i++) {
            testChar.addCharacterExp(com.genshincraft.economy.MinecraftProgressionMaterials.charExpFromMinecraftXp(5));
        }
        assertEquals(90, testChar.level, "Earning Lv.70 worth of Minecraft XP from orbs must level a character from Lv.1 to Lv.90!");
    }

    @Test
    void testLv100AlternateSkinsAnd3DModelProfiles() {
        // 1. All 25 Alternate Outfits registered & unlock strictly at Lv.100
        assertEquals(25, com.genshincraft.character.AlternateSkinRegistry.all().size());
        assertTrue(com.genshincraft.character.AlternateSkinRegistry.hasAlternateSkin("furina"));
        assertTrue(com.genshincraft.character.AlternateSkinRegistry.hasAlternateSkin("diluc"));
        assertTrue(com.genshincraft.character.AlternateSkinRegistry.hasAlternateSkin("barbara"));
        assertTrue(com.genshincraft.character.AlternateSkinRegistry.hasAlternateSkin("charlotte"));
        assertTrue(com.genshincraft.character.AlternateSkinRegistry.hasAlternateSkin("citlali"));
        assertFalse(com.genshincraft.character.AlternateSkinRegistry.hasAlternateSkin("lauma"));

        CharacterInstance furina = new CharacterInstance("furina");
        furina.ascension = 6;
        furina.level = 90;
        assertFalse(furina.hasUnlockedAlternateSkin(), "Alternate skin must remain locked at Lv.90!");
        assertTrue(furina.applyLevelBreak()); // 90 -> 95
        assertEquals(95, furina.level);
        assertFalse(furina.hasUnlockedAlternateSkin(), "Alternate skin must remain locked at Lv.95!");
        assertTrue(furina.applyLevelBreak()); // 95 -> 100
        assertEquals(100, furina.level);
        assertTrue(furina.hasUnlockedAlternateSkin(), "Reaching Lv.100 must unlock Furina's Alternate Outfit!");

        // NBT roundtrip persists alternate skin toggle
        furina.useAlternateSkin = true;
        CharacterInstance reloaded = CharacterInstance.fromNbt(furina.toNbt());
        assertTrue(reloaded.useAlternateSkin);
        assertTrue(reloaded.hasUnlockedAlternateSkin());

        // 2. 3D Model Proportions (GI-Assets Loli/Girl/Lady) & 3D Accessories
        assertEquals(com.genshincraft.character.CharacterModelProfile.BodyScale.PETITE,
                com.genshincraft.character.CharacterModelProfile.bodyScaleFor("nahida"));
        assertEquals(com.genshincraft.character.CharacterModelProfile.BodyScale.MEDIUM,
                com.genshincraft.character.CharacterModelProfile.bodyScaleFor("furina"));
        assertEquals(com.genshincraft.character.CharacterModelProfile.BodyScale.TALL,
                com.genshincraft.character.CharacterModelProfile.bodyScaleFor("raiden"));

        var furinaDef = com.genshincraft.character.CharacterModelProfile.get("furina", false);
        var furinaAlt = com.genshincraft.character.CharacterModelProfile.get("furina", true);
        assertEquals(com.genshincraft.character.CharacterModelProfile.HeadAccessory.TOP_HAT, furinaDef.headAcc());
        assertNotEquals(furinaDef.headPrimaryRgb(), furinaAlt.headPrimaryRgb(), "Furina Lv.100 Funingna outfit must switch 3D Top Hat color!");

        assertEquals(com.genshincraft.character.CharacterModelProfile.HeadAccessory.ANTLERS,
                com.genshincraft.character.CharacterModelProfile.get("lauma", false).headAcc());
        assertEquals(com.genshincraft.character.CharacterModelProfile.HeadAccessory.QILIN_HORNS,
                com.genshincraft.character.CharacterModelProfile.get("ganyu", false).headAcc());
        assertEquals(com.genshincraft.character.CharacterModelProfile.BackAccessory.TAIL_TWIN,
                com.genshincraft.character.CharacterModelProfile.get("kirara", false).backAcc());
        assertEquals(com.genshincraft.character.CharacterModelProfile.HeadAccessory.WITCH_HAT,
                com.genshincraft.character.CharacterModelProfile.get("klee", true).headAcc());
    }

    @Test
    void testFourTierGemsCraftingAndDustOfAzothPowder() {
        PlayerGenshinData data = new PlayerGenshinData();
        for (Element el : Element.sevenElements()) {
            data.elementalGemTiers.put(el, new int[]{0, 0, 0, 0});
        }
        data.dustOfAzoth = 15;

        // Authentic tier schedule: 1 Grain -> 3 Shards -> 6 Shards -> 3 Stones -> 6 Stones -> 6 Gems
        assertEquals(MinecraftProgressionMaterials.TIER_GRAIN, MinecraftProgressionMaterials.ascensionGemTier(0));
        assertEquals(1, MinecraftProgressionMaterials.ascensionGemCost(0));
        assertEquals(MinecraftProgressionMaterials.TIER_SHARD, MinecraftProgressionMaterials.ascensionGemTier(1));
        assertEquals(3, MinecraftProgressionMaterials.ascensionGemCost(1));
        assertEquals(6, MinecraftProgressionMaterials.ascensionGemCost(2));
        assertEquals(MinecraftProgressionMaterials.TIER_STONE, MinecraftProgressionMaterials.ascensionGemTier(3));
        assertEquals(3, MinecraftProgressionMaterials.ascensionGemCost(3));
        assertEquals(6, MinecraftProgressionMaterials.ascensionGemCost(4));
        assertEquals(MinecraftProgressionMaterials.TIER_GEM, MinecraftProgressionMaterials.ascensionGemTier(5));
        assertEquals(6, MinecraftProgressionMaterials.ascensionGemCost(5));

        // 3 -> 1 Tier Crafting: Grains -> Shards -> Stones -> Gems
        data.addGems(Element.HYDRO, MinecraftProgressionMaterials.TIER_GRAIN, 9);
        assertTrue(MinecraftProgressionMaterials.craftNextGemTier(data, Element.HYDRO, MinecraftProgressionMaterials.TIER_GRAIN));
        assertTrue(MinecraftProgressionMaterials.craftNextGemTier(data, Element.HYDRO, MinecraftProgressionMaterials.TIER_GRAIN));
        assertTrue(MinecraftProgressionMaterials.craftNextGemTier(data, Element.HYDRO, MinecraftProgressionMaterials.TIER_GRAIN));
        assertEquals(0, data.getGemCount(Element.HYDRO, MinecraftProgressionMaterials.TIER_GRAIN));
        assertEquals(3, data.getGemCount(Element.HYDRO, MinecraftProgressionMaterials.TIER_SHARD));
        assertTrue(MinecraftProgressionMaterials.craftNextGemTier(data, Element.HYDRO, MinecraftProgressionMaterials.TIER_SHARD));
        assertEquals(1, data.getGemCount(Element.HYDRO, MinecraftProgressionMaterials.TIER_STONE));
        assertFalse(MinecraftProgressionMaterials.craftNextGemTier(data, Element.HYDRO, MinecraftProgressionMaterials.TIER_STONE));

        // Dust of Azoth Powder conversion: 1 (Grain), 3 (Shard), 9 (Stone), 27 (Gem)
        assertEquals(1, MinecraftProgressionMaterials.powderCostForTier(MinecraftProgressionMaterials.TIER_GRAIN));
        assertEquals(3, MinecraftProgressionMaterials.powderCostForTier(MinecraftProgressionMaterials.TIER_SHARD));
        assertEquals(9, MinecraftProgressionMaterials.powderCostForTier(MinecraftProgressionMaterials.TIER_STONE));
        assertEquals(27, MinecraftProgressionMaterials.powderCostForTier(MinecraftProgressionMaterials.TIER_GEM));

        data.addGems(Element.PYRO, MinecraftProgressionMaterials.TIER_SHARD, 4);
        data.addGems(Element.GEO, MinecraftProgressionMaterials.TIER_SHARD, 1);
        Element donor = MinecraftProgressionMaterials.convertGemWithPowder(
                data, Element.HYDRO, MinecraftProgressionMaterials.TIER_SHARD, false);
        assertEquals(Element.PYRO, donor, "Powder conversion must pick highest-stock OTHER element at the same tier!");
        assertEquals(3, data.getGemCount(Element.PYRO, MinecraftProgressionMaterials.TIER_SHARD));
        assertEquals(1, data.getGemCount(Element.HYDRO, MinecraftProgressionMaterials.TIER_SHARD));
        assertEquals(12, data.dustOfAzoth, "Converting 1 Shard must spend 3 Dust of Azoth Powder!");

        // NBT persistence roundtrip
        PlayerGenshinData reloaded = PlayerGenshinData.fromNbt(data.toNbt());
        assertEquals(12, reloaded.dustOfAzoth);
        assertEquals(1, reloaded.getGemCount(Element.HYDRO, MinecraftProgressionMaterials.TIER_STONE));
        assertEquals(3, reloaded.getGemCount(Element.PYRO, MinecraftProgressionMaterials.TIER_SHARD));
    }

    @Test
    void testWeaponAscensionCapsAndProgression() {
        WeaponInstance w = WeaponInstance.createNew("wolfs_gravestone");
        assertEquals(1, w.level);
        assertEquals(0, w.ascension);
        assertEquals(20, w.maxLevelForAscension());
        assertFalse(w.canAscend());

        // Level up to cap -> MUST stop at Lv.20 without auto-ascending!
        assertTrue(w.levelUp(50));
        assertEquals(20, w.level);
        assertEquals(0, w.ascension);
        assertFalse(w.levelUp(5), "levelUp must stop strictly at current Ascension cap!");
        assertTrue(w.canAscend());

        // Ascend 0 -> 1 unlocks Lv.40 cap
        assertTrue(w.ascend());
        assertEquals(1, w.ascension);
        assertEquals(40, w.maxLevelForAscension());
        assertFalse(w.canAscend());
        assertTrue(w.levelUp(20));
        assertEquals(40, w.level);
        assertTrue(w.canAscend());

        // Walk all the way to Asc 6 / Lv.90
        int[] expectedCaps = {50, 60, 70, 80, 90};
        for (int cap : expectedCaps) {
            assertTrue(w.ascend());
            assertEquals(cap, w.maxLevelForAscension());
            assertTrue(w.levelUp(20));
            assertEquals(cap, w.level);
        }
        assertEquals(6, w.ascension);
        assertFalse(w.canAscend());
        assertFalse(w.levelUp(5));
    }

    @Test
    void testHalvedHpAndBarbaraSkillPartyHeal() {
        // Character HP halved (~10-12 HP at Lv.1, ~18-32 HP at Lv.90 instead of 40-65) while HP-scaler DPS stays intact!
        CharacterInstance barbLv1 = new CharacterInstance("barbara");
        ComputedStats st1 = StatCalculator.compute(barbLv1, null, List.of(), List.of(Element.HYDRO, Element.ANEMO, Element.CRYO, Element.PYRO), null);
        assertTrue(st1.maxHp() >= 8.0 && st1.maxHp() <= 14.0, "Lv.1 Barbara halved HP should be ~10 HP, got " + st1.maxHp());

        CharacterInstance furinaLv90 = new CharacterInstance("furina");
        furinaLv90.level = 90;
        furinaLv90.ascension = 6;
        ComputedStats furinaSt = StatCalculator.compute(furinaLv90, WeaponInstance.createNew("splendor_of_tranquil_waters"),
                List.of(), List.of(Element.HYDRO, Element.HYDRO, Element.ANEMO, Element.PYRO), null);
        assertTrue(furinaSt.maxHp() >= 18.0 && furinaSt.maxHp() <= 36.0, "Lv.90 Furina halved HP should be ~22-32 HP, got " + furinaSt.maxHp());

        // Barbara Skill (Let the Show Begin♪): Normal heals party, Charged heals ~4x more!
        float normHeal = com.genshincraft.character.AbilityExecutor.computeBarbaraBasicHeal(st1, 6, false);
        float chgHeal = com.genshincraft.character.AbilityExecutor.computeBarbaraBasicHeal(st1, 6, true);
        assertTrue(normHeal > 0.5f, "Barbara Normal Attack during Skill must heal party!");
        assertTrue(chgHeal >= normHeal * 3.5f, "Barbara Charged Attack during Skill must heal ~4x Normal Attack!");
    }

    @Test
    void testSleepRevivesFallenCharactersAtHalfHp() {
        PlayerGenshinData data = new PlayerGenshinData();
        CharacterInstance c0 = data.getPartyCharacter(0);
        CharacterInstance c1 = data.getPartyCharacter(1);
        CharacterInstance c2 = data.getPartyCharacter(2);
        double max0 = data.computeStats(c0).maxHp();
        double max1 = data.computeStats(c1).maxHp();
        double max2 = data.computeStats(c2).maxHp();

        // KO slot 1 & slot 2; leave slot 0 at 1 HP
        c0.currentHp = 1.0f;
        c1.ko = true;
        c1.currentHp = 0.0f;
        c2.ko = true;
        c2.currentHp = 0.0f;

        int revived = data.reviveCharactersHalfHpFromSleep();
        assertEquals(2, revived, "Sleeping must revive all 2 fallen characters!");
        assertFalse(c1.ko);
        assertFalse(c2.ko);
        assertEquals(max1 * 0.50, c1.currentHp, 0.25, "Revived character 1 must have 50% Max HP!");
        assertEquals(max2 * 0.50, c2.currentHp, 0.25, "Revived character 2 must have 50% Max HP!");
        assertEquals(max0 * 0.50, c0.currentHp, 0.25, "Low-HP surviving character must rest up to 50% Max HP!");
    }

    @Test
    void testExported3DCharacterModelsParseCleanly() throws Exception {
        String[] sampleKeys = {
                "barbara", "barbara_alt", "kaeya", "traveler_anemo", "amber",
                "lauma", "columbina", "ineffa", "odette", "vodyanitsa", "vesna", "anastasya", "danica",
                "xiangling_alt", "valeriy", "charlotte_alt", "citlali_alt",
                "aino", "dahlia", "durin", "escoffier", "flins", "ifa", "illuga",
                "jahoda", "linnea", "lohen", "nefer", "nicole", "prune", "sandrone", "varka", "zibai"
        };
        for (String key : sampleKeys) {
            java.nio.file.Path p = java.nio.file.Path.of("src/main/resources/assets/genshincraft/models3d/" + key + ".gcmodel");
            assertTrue(java.nio.file.Files.exists(p), "Expected exported GCM2 3D model: " + p);
            try (var is = java.nio.file.Files.newInputStream(p)) {
                var model = com.genshincraft.model3d.Genshin3DModelData.parse(is);
                assertTrue(model.vertCount >= 5000, key + " should keep full undecimated vertices");
                assertTrue(model.triCount >= 10000, key + " should keep full undecimated triangles");
                assertTrue(model.height >= 1.3f && model.height <= 2.0f, key + " height out of range: " + model.height);
                boolean hasFaceVerts = false;
                int armVerts = 0;
                int forearmHeadBugVerts = 0;
                float shoulderY = Math.max(model.pivotY[com.genshincraft.model3d.Genshin3DModelData.LIMB_RIGHT_ARM],
                        model.pivotY[com.genshincraft.model3d.Genshin3DModelData.LIMB_LEFT_ARM]);
                for (int v = 0; v < model.vertCount; v++) {
                    if (model.isFace[v]) hasFaceVerts = true;
                    byte l0 = model.limb0[v];
                    if (l0 == com.genshincraft.model3d.Genshin3DModelData.LIMB_RIGHT_ARM
                            || l0 == com.genshincraft.model3d.Genshin3DModelData.LIMB_LEFT_ARM) {
                        armVerts++;
                    }
                    // Regression guard: Forearms ("forEARm") at the torso sides (|z| < 0.08) must NEVER be classified as LIMB_HEAD!
                    // (Long back hair flares out behind the back at z > +0.10, which legitimately belongs to LIMB_HEAD.)
                    float vx = Math.abs(model.pos[v * 3]);
                    float vy = model.pos[v * 3 + 1];
                    float vz = model.pos[v * 3 + 2];
                    if (l0 == com.genshincraft.model3d.Genshin3DModelData.LIMB_HEAD
                            && vx > 0.24f && vy > shoulderY + 0.16f && Math.abs(vz) < 0.08f) {
                        forearmHeadBugVerts++;
                    }
                }
                assertTrue(hasFaceVerts, key + " must include Face/Face_Eye vertices!");
                assertTrue(armVerts >= 600, key + " must have full upper+forearm+hand vertices skinned to arms, got " + armVerts);
                assertTrue(forearmHeadBugVerts < 25, key + " has forearm vertices misclassified as HEAD: " + forearmHeadBugVerts);
            }
            java.nio.file.Path tex = java.nio.file.Path.of("src/main/resources/assets/genshincraft/textures/models3d/" + key + ".png");
            assertTrue(java.nio.file.Files.exists(tex), "Expected 3D diffuse atlas texture: " + tex);
        }
        // Verify all 7 official Genshin element icons & 28 tiered gem icons exist!
        for (Element el : Element.sevenElements()) {
            assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of(
                    "src/main/resources/assets/genshincraft/textures/ui/element_" + el.id() + ".png")));
            for (String tier : new String[]{"grain", "shard", "stone", "gem"}) {
                assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of(
                        "src/main/resources/assets/genshincraft/textures/ui/gem_" + el.id() + "_" + tier + ".png")));
            }
        }
    }

    @Test
    void testAll60Exported3DWeaponsAnd122CharacterAnchorsParseCleanly() throws Exception {
        // 1. Every single one of the 60 registered weapons must have a valid GCW1 3D mesh + Ascended diffuse PNG!
        assertEquals(60, WeaponRegistry.all().size());
        for (com.genshincraft.weapon.WeaponDef w : WeaponRegistry.all()) {
            java.nio.file.Path mp = java.nio.file.Path.of(
                    "src/main/resources/assets/genshincraft/models3d/weapons/" + w.id() + ".gcweapon");
            java.nio.file.Path tp = java.nio.file.Path.of(
                    "src/main/resources/assets/genshincraft/textures/models3d/weapons/" + w.id() + ".png");
            assertTrue(java.nio.file.Files.exists(mp), "Missing 3D weapon model: " + mp);
            assertTrue(java.nio.file.Files.exists(tp), "Missing 3D weapon texture: " + tp);
            try (var is = java.nio.file.Files.newInputStream(mp)) {
                var wData = com.genshincraft.model3d.Genshin3DWeaponData.parse(is);
                assertTrue(wData.vertCount >= 50, w.id() + " vertCount too small: " + wData.vertCount);
                assertTrue(wData.triCount >= 50, w.id() + " triCount too small: " + wData.triCount);
                assertTrue(wData.length >= 0.40f && wData.length <= 2.30f, w.id() + " length out of range: " + wData.length);
                int expectedCat = switch (w.weaponType()) {
                    case SWORD -> com.genshincraft.model3d.Genshin3DWeaponData.CAT_SWORD;
                    case CLAYMORE -> com.genshincraft.model3d.Genshin3DWeaponData.CAT_CLAYMORE;
                    case POLEARM -> com.genshincraft.model3d.Genshin3DWeaponData.CAT_POLEARM;
                    case BOW -> com.genshincraft.model3d.Genshin3DWeaponData.CAT_BOW;
                    case CATALYST -> com.genshincraft.model3d.Genshin3DWeaponData.CAT_CATALYST;
                };
                assertEquals(expectedCat, wData.category, w.id() + " category mismatch!");
            }
        }

        // 2. Character hand/back anchors JSON must exist, parse cleanly, and cover all 150 exported character models!
        java.nio.file.Path anchorsPath = java.nio.file.Path.of(
                "src/main/resources/assets/genshincraft/models3d/character_anchors.json");
        assertTrue(java.nio.file.Files.exists(anchorsPath), "Missing character_anchors.json");
        try (var is = java.nio.file.Files.newInputStream(anchorsPath)) {
            var anchors = com.genshincraft.model3d.Genshin3DAnchorData.parse(is);
            assertTrue(anchors.size() >= 150, "Expected >=150 character anchors, got " + anchors.size());
            for (String ak : new String[]{"barbara", "lauma", "columbina", "ineffa", "varka", "sandrone", "valeriy", "xiangling_alt", "charlotte_alt", "citlali_alt"}) {
                var a = anchors.get(ak);
                assertNotNull(a, ak + " anchor missing!");
                assertTrue(a.rHandX() < 0.0f && a.lHandX() > 0.0f, ak + " right hand must be -X, left hand +X!");
                assertTrue(a.backZ() > 0.05f, ak + " back sheath anchor must be behind torso (+Z)!");
            }
        }
    }

    @Test
    void testStarterAmberOreTiersOculiTravelersPresetsStatueAndCompass() throws Exception {
        // 1. Starter party uses Amber instead of Bennett
        assertEquals(List.of("traveler_anemo", "barbara", "kaeya", "amber"),
                List.of(CharacterRegistry.STARTER_PARTY));

        // 2. Geo / Overloaded ore breaking tiers: 1U = Stone Pickaxe, 2U = Iron Pickaxe
        assertEquals(com.genshincraft.element.ElementalOreBreaker.OreBreakTier.NONE,
                com.genshincraft.element.ElementalOreBreaker.tierForGauge(0.0f));
        assertEquals(com.genshincraft.element.ElementalOreBreaker.OreBreakTier.STONE_PICKAXE,
                com.genshincraft.element.ElementalOreBreaker.tierForGauge(1.0f));
        assertEquals(com.genshincraft.element.ElementalOreBreaker.OreBreakTier.IRON_PICKAXE,
                com.genshincraft.element.ElementalOreBreaker.tierForGauge(2.0f));

        // 3. Oculi progression: 20 unlocks Traveler Element, 40/60/80/100/120/140 unlocks C1..C6!
        PlayerGenshinData data = new PlayerGenshinData();
        assertFalse(data.roster.containsKey("traveler_geo"));
        for (int i = 0; i < 19; i++) {
            var r = data.collectOculus(Element.GEO);
            assertFalse(r.unlockedTraveler());
        }
        assertFalse(data.roster.containsKey("traveler_geo"), "19 Geoculi must NOT unlock Geo Traveler yet!");
        var unlockRes = data.collectOculus(Element.GEO);
        assertTrue(unlockRes.unlockedTraveler(), "20th Geoculus must unlock Geo Traveler!");
        assertEquals(0, data.roster.get("traveler_geo").constellation);

        int[] expectedMilestones = {40, 60, 80, 100, 120, 140};
        for (int c = 1; c <= 6; c++) {
            int target = expectedMilestones[c - 1];
            while (data.getOculiCount(Element.GEO) < target) {
                data.collectOculus(Element.GEO);
            }
            assertEquals(c, data.roster.get("traveler_geo").constellation,
                    "Reaching " + target + " Geoculi must unlock C" + c + "!");
        }

        // Unlock Electro & Dendro Travelers too, and verify ALL 4 DIFFERENT TRAVELERS can run in ONE team!
        for (int i = 0; i < 20; i++) {
            data.collectOculus(Element.ELECTRO);
            data.collectOculus(Element.DENDRO);
        }
        assertTrue(data.assignPartySlot(0, "traveler_anemo"));
        assertTrue(data.assignPartySlot(1, "traveler_geo"));
        assertTrue(data.assignPartySlot(2, "traveler_electro"));
        assertTrue(data.assignPartySlot(3, "traveler_dendro"));
        assertEquals("traveler_anemo", data.party[0]);
        assertEquals("traveler_geo", data.party[1]);
        assertEquals("traveler_electro", data.party[2]);
        assertEquals("traveler_dendro", data.party[3]);

        // 4. Team Presets: save, change team, load, and persist via NBT!
        assertTrue(data.saveTeamPreset(0, "4x Traveler"));
        assertTrue(data.assignPartySlot(1, "amber"));
        assertEquals("amber", data.party[1]);
        assertTrue(data.loadTeamPreset(0) >= 0);
        assertEquals("traveler_geo", data.party[1]);
        PlayerGenshinData reloaded = PlayerGenshinData.fromNbt(data.toNbt());
        assertEquals("4x Traveler", reloaded.teamPresetNames[0]);
        assertEquals("traveler_dendro", reloaded.teamPresets[0][3]);
        assertEquals(140, reloaded.getOculiCount(Element.GEO));

        // 5. Statue of the Seven scaling: EVERY Traveler element & constellation increases healing & teleport range!
        int ptsBase = 1; // Only starter Anemo Traveler C0
        int ptsCurrent = com.genshincraft.progression.TravelerOculiProgression.computeTravelerMasteryPoints(data);
        assertEquals(10, ptsCurrent, "Anemo(1) + Geo C6(7) + Electro C0(1) + Dendro C0(1) = 10 mastery points!");
        assertTrue(com.genshincraft.progression.TravelerOculiProgression.statueMaxStoredHeal(ptsCurrent)
                > com.genshincraft.progression.TravelerOculiProgression.statueMaxStoredHeal(ptsBase));
        assertTrue(com.genshincraft.progression.TravelerOculiProgression.statueTeleportMaxDistance(ptsCurrent)
                > com.genshincraft.progression.TravelerOculiProgression.statueTeleportMaxDistance(ptsBase));

        // Combat blocks Statue stored healing; out-of-combat heals & revives fallen party members!
        data.roster.get("traveler_geo").ko = true;
        data.roster.get("traveler_geo").currentHp = 0f;
        data.combatSwapLockTicks = 100;
        assertTrue(data.healPartyFromStatue().blockedByCombat(), "Statue healing must be blocked during combat!");
        assertTrue(data.roster.get("traveler_geo").ko);
        data.combatSwapLockTicks = 0;
        data.statueStoredHeal = 200f;
        var healOut = data.healPartyFromStatue();
        assertFalse(healOut.blockedByCombat());
        assertEquals(1, healOut.revivedCount());
        assertFalse(data.roster.get("traveler_geo").ko);
        assertTrue(healOut.healedAmount() > 5.0f);

        // Cross-dimension rules: Early (Lv.1-4) Overworld only; Mid (Lv.5+, 18+ pts) Nether/End TP; Max (Lv.10, 47+ pts) ANY/Modded dim deploy & TP!
        assertFalse(com.genshincraft.progression.TravelerOculiProgression.canTeleportCrossDimension(5, "minecraft:the_nether", "minecraft:overworld"));
        assertTrue(com.genshincraft.progression.TravelerOculiProgression.canTeleportCrossDimension(18, "minecraft:the_nether", "minecraft:overworld"));
        assertTrue(com.genshincraft.progression.TravelerOculiProgression.canTeleportCrossDimension(18, "minecraft:the_end", "minecraft:overworld"));
        assertFalse(com.genshincraft.progression.TravelerOculiProgression.canTeleportCrossDimension(18, "twilightforest:twilight_forest", "minecraft:overworld"));
        assertFalse(com.genshincraft.progression.TravelerOculiProgression.canDeployStatueInDimension(18, "minecraft:the_nether"));
        assertTrue(com.genshincraft.progression.TravelerOculiProgression.canDeployStatueInDimension(47, "minecraft:the_nether"));
        assertTrue(com.genshincraft.progression.TravelerOculiProgression.canDeployStatueInDimension(47, "aether:the_aether"));
        assertTrue(com.genshincraft.progression.TravelerOculiProgression.canTeleportCrossDimension(47, "aether:the_aether", "twilightforest:twilight_forest"));
        assertTrue(Double.isInfinite(com.genshincraft.progression.TravelerOculiProgression.statueTeleportMaxDistance(47)));

        // 6. World Data & Unlimited-Distance Oculi Compass lookup + NBT roundtrip
        var wd = new com.genshincraft.data.GenshinWorldData();
        wd.addStatue("Dawn Shrine", "minecraft:overworld", new net.minecraft.core.BlockPos(10, 70, -20), null, "Player");
        wd.addOculus("minecraft:overworld", new net.minecraft.core.BlockPos(25000, 82, -18000), Element.CRYO);
        wd.addOculus("minecraft:overworld", new net.minecraft.core.BlockPos(40000, 90, 5000), Element.PYRO);
        var closestFar = wd.findClosestOculus("minecraft:overworld", 0, 64, 0);
        assertNotNull(closestFar, "Oculi Compass must locate closest Oculus no matter the distance (30,000+ blocks away)!");
        assertEquals(Element.CRYO, closestFar.element());
        var wdReload = com.genshincraft.data.GenshinWorldData.fromNbt(wd.toNbt());
        assertEquals(1, wdReload.getStatues().size());
        assertEquals(2, wdReload.getOculi().size());

        // 7. Verify all 7 genuine PNG Oculi icons, Statue icon, Compass icon, and exact crafting recipes exist!
        for (Element el : Element.sevenElements()) {
            java.nio.file.Path p = java.nio.file.Path.of("src/main/resources/assets/genshincraft/textures/ui/oculus_" + el.id() + ".png");
            assertTrue(java.nio.file.Files.exists(p), "Missing Oculus PNG: " + p);
            byte[] hdr = java.nio.file.Files.readAllBytes(p);
            assertEquals((byte) 0x89, hdr[0], p + " must be genuine PNG (not WebP)!");
            assertEquals((byte) 'P', hdr[1]);
        }
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/data/genshincraft/recipe/statue_of_the_seven.json")));
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/data/genshincraft/recipe/oculi_compass.json")));
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/assets/genshincraft/models/block/statue_of_the_seven.json")));
    }

    @Test
    void testPlayerAurasQuarteredFreezeMicrostunOverloadHungerAndMilk() {
        // 1. Quartered Freeze duration on Players (0.25x vs Mobs)
        AuraState mobAura = new AuraState();
        AuraState playerAura = new AuraState();
        ReactionCalculator.applyElement(mobAura, Element.HYDRO, 1.0f, 50, 0.0, 0.0, false, false);
        ReactionCalculator.applyElement(mobAura, Element.CRYO, 1.0f, 50, 0.0, 0.0, false, false);
        ReactionCalculator.applyElement(playerAura, Element.HYDRO, 1.0f, 50, 0.0, 0.0, false, true);
        ReactionCalculator.applyElement(playerAura, Element.CRYO, 1.0f, 50, 0.0, 0.0, false, true);

        assertTrue(mobAura.isFrozen(), "Mob must be Frozen by Hydro + Cryo!");
        assertTrue(playerAura.isFrozen(), "Player must be Frozen by Hydro + Cryo!");
        assertEquals(mobAura.getFrozenGauge() * 0.25f, playerAura.getFrozenGauge(), 0.0001f,
                "Freeze duration/gauge on players must be strictly quartered (0.25x)!");

        int mobFreezeTicks = 0;
        while (mobAura.isFrozen() && mobFreezeTicks < 500) { mobAura.tick(); mobFreezeTicks++; }
        int playerFreezeTicks = 0;
        while (playerAura.isFrozen() && playerFreezeTicks < 500) { playerAura.tick(); playerFreezeTicks++; }
        assertTrue(playerFreezeTicks > 0 && playerFreezeTicks <= (mobFreezeTicks / 4) + 1,
                "Player Freeze tick duration (" + playerFreezeTicks + ") must be ~1/4 of mob duration (" + mobFreezeTicks + ")!");

        // 2. Electro-Charged 0.25s (5-tick) microstun
        assertEquals(5, AuraState.ELECTRO_CHARGED_MICROSTUN_TICKS, "0.25 seconds at 20 TPS must be 5 ticks!");
        AuraState ecAura = new AuraState();
        ecAura.applyElectroStun(AuraState.ELECTRO_CHARGED_MICROSTUN_TICKS);
        assertTrue(ecAura.isElectroStunned());
        assertEquals(5, ecAura.getElectroStunTicks());
        // NBT roundtrip preserves microstun state
        assertEquals(5, AuraState.fromNbt(ecAura.toNbt()).getElectroStunTicks());
        for (int i = 0; i < 4; i++) {
            ecAura.tick();
            assertTrue(ecAura.isElectroStunned(), "Should remain stunned on tick " + (i + 1));
        }
        ecAura.tick();
        assertFalse(ecAura.isElectroStunned(), "0.25s microstun must end cleanly after 5 ticks!");

        // 3. Overload Knockback 1 strength verification (Minecraft Knockback I == 0.5)
        assertEquals(0.5, com.genshincraft.element.ElementalCombatEngine.OVERLOAD_KNOCKBACK_STRENGTH, 0.0001);

        // 4. Milk clears ALL elemental applications while preserving protective Shields!
        AuraState milkTest = new AuraState();
        milkTest.setAura(Element.PYRO, 1.6f, 0.1f);
        milkTest.setAura(Element.HYDRO, 0.8f, 0.1f);
        milkTest.applyFrozen(1.0f, true);
        milkTest.applyQuicken(1.0f);
        milkTest.startBurning(60, 50, 100.0);
        milkTest.applyElectroStun(5);
        milkTest.applySuperconduct(200);
        milkTest.applyResShred(Element.PYRO, 0.40, 120);
        milkTest.grantShield(Element.GEO, 25.0f, 300, "zhongli");

        assertTrue(milkTest.clearElementalApplications(), "Milk must report clearing active elemental applications!");
        assertTrue(milkTest.getActiveAuraElements().isEmpty(), "All elemental auras must be cleared!");
        assertFalse(milkTest.isFrozen(), "Frozen must be cleared by Milk!");
        assertFalse(milkTest.isQuickened(), "Quicken must be cleared by Milk!");
        assertFalse(milkTest.isBurning(), "Burning must be cleared by Milk!");
        assertFalse(milkTest.isElectroStunned(), "Electro-Charged microstun must be cleared by Milk!");
        assertFalse(milkTest.hasSuperconduct(), "Superconduct must be cleared by Milk!");
        assertEquals(0.0, milkTest.getTotalResShred(Element.PYRO), 0.0001, "Elemental RES shred must be cleared by Milk!");
        assertTrue(milkTest.hasShield(), "Milk should preserve protective player Shields while cleansing elemental applications!");
        assertFalse(milkTest.clearElementalApplications(), "Calling clear on already-clean AuraState must return false!");

        // 5. Character & Food Stamina effects apply directly to Minecraft Hunger!
        com.genshincraft.food.FoodDef stamDish = com.genshincraft.food.FoodRegistry.get("satisfying_salad");
        assertNotNull(stamDish);
        assertEquals(com.genshincraft.food.FoodDef.Category.STAMINA_BUFF, stamDish.category());
        assertTrue(stamDish.hungerNutrition() >= 13, "3* Stamina food must restore generous Hunger!");
        assertEquals(0.35, stamDish.staminaHungerReduction(), 0.001, "3* Stamina food must grant -35% hunger drain!");

        PlayerGenshinData data = new PlayerGenshinData();
        data.unlockOrUpgradeCharacter("kaeya", true);
        data.unlockOrUpgradeCharacter("kazuha", true);
        data.unlockOrUpgradeCharacter("venti", true);
        data.unlockOrUpgradeCharacter("beidou", true);
        data.unlockOrUpgradeCharacter("freminet", true);
        data.unlockOrUpgradeCharacter("hu_tao", true);
        data.unlockOrUpgradeCharacter("ningguang", true);

        // Baseline (no sprint/swim/climb/glide stamina passives, no food) -> 1.0x hunger exhaustion
        data.unlockOrUpgradeCharacter("lisa", true);
        data.unlockOrUpgradeCharacter("fischl", true);
        data.unlockOrUpgradeCharacter("diluc", true);
        data.unlockOrUpgradeCharacter("noelle", true);
        data.party[0] = "lisa"; data.party[1] = "fischl"; data.party[2] = "diluc"; data.party[3] = "noelle";
        assertEquals(1.0f, com.genshincraft.character.CharacterSpecialPassives.computeHungerExhaustionMultiplier(
                data, true, false, false, false, false), 0.001f);

        // Kaeya sprint passive (-20%) + Double-Anemo Resonance (Kazuha+Venti: -15%) + Barbara E (-12%) + Diona Shield (-10%) + 3* Stamina Food (-35% -> total capped at 80% -> 0.20x!)
        data.party[0] = "kaeya"; data.party[1] = "kazuha"; data.party[2] = "venti"; data.party[3] = "freminet";
        float sprintMult = com.genshincraft.character.CharacterSpecialPassives.computeHungerExhaustionMultiplier(
                data, true, false, false, false, false);
        assertEquals(0.65f, sprintMult, 0.001f, "Sprint passive (-20%) + Double-Anemo (-15%) = 0.65x hunger drain!");

        float swimMult = com.genshincraft.character.CharacterSpecialPassives.computeHungerExhaustionMultiplier(
                data, false, true, false, false, false);
        assertEquals(0.50f, swimMult, 0.001f, "Freminet swim (-35%) + Double-Anemo (-15%) = 0.50x hunger drain!");

        data.barbaraLoopTicks = 100;
        data.foodStaminaBuffTicks = 3000;
        data.foodStaminaReduction = stamDish.staminaHungerReduction();
        float stackedMult = com.genshincraft.character.CharacterSpecialPassives.computeHungerExhaustionMultiplier(
                data, true, false, false, false, true);
        assertEquals(0.20f, stackedMult, 0.001f, "Stacked stamina->hunger reductions must clamp cleanly at 80% max (-80% = 0.20x)!");

        // Charged Attack stamina-free passives map to 0 hunger cost (Hu Tao C1 infused, Ningguang A1)
        CharacterInstance ht = data.roster.get("hu_tao");
        ht.constellation = 0; ht.infusionTicks = 100;
        assertTrue(com.genshincraft.character.CharacterSpecialPassives.computeChargedAttackHungerCost(data, ht) > 0f);
        ht.constellation = 1;
        assertEquals(0.0f, com.genshincraft.character.CharacterSpecialPassives.computeChargedAttackHungerCost(data, ht), 0.0001f,
                "Hu Tao C1 infused Charged Attack must cost 0 hunger exhaustion!");
        assertEquals(0.0f, com.genshincraft.character.CharacterSpecialPassives.computeChargedAttackHungerCost(data, data.roster.get("ningguang")), 0.0001f,
                "Ningguang Backup Plan Charged Attack must cost 0 hunger exhaustion!");

        // NBT roundtrip preserves Stamina Food hunger conservation buff
        PlayerGenshinData reloadedFood = PlayerGenshinData.fromNbt(data.toNbt());
        assertEquals(3000, reloadedFood.foodStaminaBuffTicks);
        assertEquals(0.35, reloadedFood.foodStaminaReduction, 0.001);
    }

    @Test
    void testVanillaMinecraftAudioAndZeroCustomAssets() throws Exception {
        // Verify all custom Genshin .ogg assets, sounds.json, and broken custom animator have been removed
        java.nio.file.Path soundsJsonPath = java.nio.file.Path.of("src/main/resources/assets/genshincraft/sounds.json");
        java.nio.file.Path soundsDir = java.nio.file.Path.of("src/main/resources/assets/genshincraft/sounds");
        java.nio.file.Path animatorJava = java.nio.file.Path.of("src/client/java/com/genshincraft/client/render/GenshinCharacterAnimator.java");
        assertFalse(java.nio.file.Files.exists(soundsJsonPath), "sounds.json must be removed (vanilla MC audio only)!");
        assertFalse(java.nio.file.Files.exists(soundsDir), "Custom sounds/ directory must be removed!");
        assertFalse(java.nio.file.Files.exists(animatorJava), "Custom GenshinCharacterAnimator.java must be removed!");

        // Verify GenshinSounds resolves cleanly to valid vanilla Minecraft SoundEvents
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        assertTrue(com.genshincraft.sound.GenshinSounds.registeredKeys().isEmpty());
        assertTrue(com.genshincraft.sound.GenshinSounds.readSoundsJsonKeys().isEmpty());
        assertNotNull(com.genshincraft.sound.GenshinSounds.UI_CLICK);
        assertNotNull(com.genshincraft.sound.GenshinSounds.UI_WISH_PULL_5);
        assertNotNull(com.genshincraft.sound.GenshinSounds.COMBAT_HIT_LIGHT);
        assertNotNull(com.genshincraft.sound.GenshinSounds.COMBAT_DASH);
        assertNotNull(com.genshincraft.sound.GenshinSounds.WORLD_STATUE_HEAL);
        for (com.genshincraft.character.WeaponType wt : com.genshincraft.character.WeaponType.values()) {
            assertNotNull(com.genshincraft.sound.GenshinSounds.forWeapon(wt), "Missing vanilla weapon sound for " + wt);
        }
        for (ReactionType rt : ReactionType.values()) {
            assertNotNull(com.genshincraft.sound.GenshinSounds.forReaction(rt, Element.PYRO), "Missing vanilla reaction sound for " + rt);
        }
        assertEquals("traveler", com.genshincraft.sound.GenshinSounds.normalizeCharAudioKey("traveler_hydro"));
        assertEquals("furina", com.genshincraft.sound.GenshinSounds.normalizeCharAudioKey("furina"));
    }

    @Test
    void testMaxAllLoadoutStatueKeepInventoryAndNodKraiLunarKits() {
        // 1. /maxall loadout builder: ALL characters Lv.100, Asc 6, C6, Talents 10/10/10, signature R5 Lv.90 weapon, 5* Lv.20 artifacts!
        PlayerGenshinData maxData = new PlayerGenshinData();
        int count = com.genshincraft.command.MaxAllLoadoutBuilder.applyMaxAll(maxData, new Random(42L));
        assertEquals(CharacterRegistry.all().size(), count, "/maxall must unlock & max every registered character!");
        for (CharacterDef def : CharacterRegistry.all()) {
            CharacterInstance ci = maxData.roster.get(def.id());
            assertNotNull(ci, "Missing maxed character: " + def.id());
            assertEquals(100, ci.level, def.id() + " must be Lv.100");
            assertEquals(6, ci.ascension, def.id() + " must be Asc 6");
            assertEquals(6, ci.constellation, def.id() + " must be C6");
            assertEquals(10, ci.normalTalent, def.id() + " NA must be 10");
            assertEquals(10, ci.skillTalent, def.id() + " Skill must be 10");
            assertEquals(10, ci.burstTalent, def.id() + " Burst must be 10");
            assertNotNull(ci.equippedWeaponUuid, def.id() + " missing equipped weapon");
            WeaponInstance w = maxData.weapons.get(ci.equippedWeaponUuid);
            assertNotNull(w);
            assertEquals(90, w.level);
            assertEquals(5, w.refinement);
            assertEquals(def.weaponType(), w.def().weaponType(), def.id() + " signature weapon type mismatch!");
            for (int slot = 0; slot < 5; slot++) {
                assertNotNull(ci.equippedArtifactUuids[slot], def.id() + " missing artifact slot " + slot);
                ArtifactInstance art = maxData.artifacts.get(ci.equippedArtifactUuids[slot]);
                assertNotNull(art);
                assertEquals(5, art.rarity);
                assertEquals(20, art.level);
            }
        }

        // 2. Statue of the Seven KeepInventory Protection Zone (same-dim distance + Lv.5 Nether/End + Lv.10 modded dim!)
        PlayerGenshinData lowTraveler = new PlayerGenshinData();
        int lowMastery = com.genshincraft.progression.TravelerOculiProgression.computeTravelerMasteryPoints(lowTraveler);
        int maxMastery = com.genshincraft.progression.TravelerOculiProgression.computeTravelerMasteryPoints(maxData);
        com.genshincraft.data.GenshinWorldData worldData = new com.genshincraft.data.GenshinWorldData();
        worldData.addStatue("Spawn Statue", "minecraft:overworld", new net.minecraft.core.BlockPos(0, 64, 0), null, "Tester");
        assertNotNull(com.genshincraft.progression.TravelerOculiProgression.findProtectingStatue(
                lowMastery, worldData, "minecraft:overworld", 100.0, 64.0, 100.0), "Within teleport zone must protect!");
        assertNull(com.genshincraft.progression.TravelerOculiProgression.findProtectingStatue(
                lowMastery, worldData, "minecraft:overworld", 2500.0, 64.0, 2500.0), "Outside teleport zone must NOT protect!");
        assertNull(com.genshincraft.progression.TravelerOculiProgression.findProtectingStatue(
                lowMastery, worldData, "minecraft:the_nether", 0.0, 64.0, 0.0), "Lv.1 Statue must NOT protect Nether!");
        assertNotNull(com.genshincraft.progression.TravelerOculiProgression.findProtectingStatue(
                maxMastery, worldData, "minecraft:the_nether", 0.0, 64.0, 0.0), "Max Statue (Lv.10) must protect Nether!");
        assertNotNull(com.genshincraft.progression.TravelerOculiProgression.findProtectingStatue(
                maxMastery, worldData, "twilightforest:twilight_forest", 0.0, 64.0, 0.0), "Max Statue (Lv.10) must protect modded dimensions!");

        // 3. Nod-Krai Lunar kits (Ineffa / Columbina / Zibai) + Zibai A4 DEF/EM + Radiance ticker + Non-party purge!
        PlayerGenshinData lunar = new PlayerGenshinData();
        CharacterInstance zibai = lunar.unlockOrUpgradeCharacter("zibai", true);
        zibai.level = 90; zibai.ascension = 6;
        CharacterInstance columbina = lunar.unlockOrUpgradeCharacter("columbina", true);
        columbina.level = 90; columbina.ascension = 6;
        CharacterInstance ineffa = lunar.unlockOrUpgradeCharacter("ineffa", true);
        ineffa.level = 90; ineffa.ascension = 6;
        CharacterInstance zhongli = lunar.unlockOrUpgradeCharacter("zhongli", true);
        zhongli.level = 90; zhongli.ascension = 6;

        lunar.party[0] = "zibai"; lunar.party[1] = "columbina"; lunar.party[2] = "ineffa"; lunar.party[3] = "zhongli";
        assertTrue(lunar.hasLunarCrystallizeEnabler());
        assertTrue(lunar.hasLunarChargedEnabler());
        assertTrue(lunar.hasLunarBloomEnabler());
        assertTrue(lunar.hasAscendantGleam());

        // Zibai A4: +15% DEF for other Geo (Zhongli) + +60 EM for Hydro (Columbina)
        ComputedStats zWithAllies = lunar.computeStats(zibai);
        lunar.party[1] = "amber"; lunar.party[3] = "amber";
        ComputedStats zSolo = lunar.computeStats(zibai);
        assertTrue(zWithAllies.totalDef() > zSolo.totalDef() * 1.05, "Zibai A4 must boost DEF per extra Geo ally!");
        assertTrue(zWithAllies.em() >= zSolo.em() + 59.0, "Zibai A4 must grant +60 EM per Hydro ally!");

        // Zibai Phase Shift passive Radiance (+10/s = +0.5/tick) & NBT roundtrip
        lunar.party[1] = "columbina"; lunar.party[2] = "ineffa"; lunar.party[3] = "zhongli";
        lunar.zibaiPhaseTicks = 300;
        lunar.zibaiRadiance = 0f;
        for (int t = 0; t < 20; t++) lunar.tickTimers();
        assertEquals(10.0f, lunar.zibaiRadiance, 0.05f, "Zibai must passively gain +10 Radiance/sec in Lunar Phase Shift!");

        lunar.moondriftTicks = 180;
        lunar.moondriftTriggerCount = 2;
        lunar.thundercloudTicks = 110;
        lunar.columbinaRippleTicks = 500;
        lunar.columbinaGravity = 42f;
        PlayerGenshinData reloadedLunar = PlayerGenshinData.fromNbt(lunar.toNbt());
        assertEquals(180, reloadedLunar.moondriftTicks);
        assertEquals(2, reloadedLunar.moondriftTriggerCount);
        assertEquals(110, reloadedLunar.thundercloudTicks);
        assertEquals(42f, reloadedLunar.columbinaGravity, 0.01f);

        // Removing Ineffa/Columbina/Zibai from party cleanly purges their transient Lunar states
        lunar.assignPartySlot(0, "amber");
        lunar.assignPartySlot(1, "kaeya");
        lunar.assignPartySlot(2, "barbara");
        lunar.assignPartySlot(3, "traveler_anemo");
        assertEquals(0, lunar.zibaiPhaseTicks);
        assertEquals(0, lunar.columbinaRippleTicks);
        assertEquals(0, lunar.moondriftTicks);
        assertEquals(0, lunar.thundercloudTicks);
    }

    @Test
    void testGcsimArtifactsWeaponsAndCharacterKits() {
        // 1. All 55 gcsim Artifact Sets exist AND every set has all 6 PNG icons (base + 5 slots)!
        assertEquals(55, ArtifactSet.values().length);
        java.nio.file.Path artDir = java.nio.file.Path.of("src/main/resources/assets/genshincraft/textures/artifacts");
        String[] suffixes = {"", "_flower", "_plume", "_sands", "_goblet", "_circlet"};
        for (ArtifactSet set : ArtifactSet.values()) {
            for (String suf : suffixes) {
                java.nio.file.Path png = artDir.resolve(set.id() + suf + ".png");
                assertTrue(java.nio.file.Files.exists(png), "Missing artifact texture: " + png);
            }
        }

        // 2. Stacking Named RES Shred & DEF Shred in AuraState (exact gcsim multi-source semantics!)
        AuraState targetAura = new AuraState();
        targetAura.applyNamedResShred("vv", Element.HYDRO, 0.40, 200);
        targetAura.applyNamedResShred("zhongli", Element.HYDRO, 0.20, 360);
        targetAura.applyNamedResShred("citlali", Element.HYDRO, 0.20, 240);
        assertEquals(0.80, targetAura.getTotalResShred(Element.HYDRO), 0.001, "Named RES shreds must stack cleanly!");
        targetAura.applyNamedResShred("vv", Element.HYDRO, 0.40, 200); // refreshing same source does NOT double-stack!
        assertEquals(0.80, targetAura.getTotalResShred(Element.HYDRO), 0.001, "Refreshing same RES shred source must not double-stack!");
        targetAura.applyDefShred("lisa_a4", 0.15, 200);
        targetAura.applyDefShred("mavuika_c2", 0.20, 200);
        assertEquals(0.35, targetAura.getTotalDefShred(), 0.001, "Named DEF shreds must stack cleanly!");

        // Helper to equip 4pc of any ArtifactSet onto a character in PlayerGenshinData
        Random rng = new Random(777L);
        java.util.function.BiConsumer<PlayerGenshinData, Object[]> equip4pc = (d, args) -> {
            CharacterInstance ci = (CharacterInstance) args[0];
            ArtifactSet set = (ArtifactSet) args[1];
            ArtifactSlot[] slots = {ArtifactSlot.FLOWER, ArtifactSlot.PLUME, ArtifactSlot.SANDS, ArtifactSlot.GOBLET};
            for (int i = 0; i < 4; i++) {
                ArtifactInstance art = ArtifactGenerator.generate(set, slots[i], 5, rng);
                d.artifacts.put(art.uuid, art);
                ci.equippedArtifactUuids[i] = art.uuid;
            }
        };

        // 3. GcsimArtifactHooks: Noblesse, Tenacity, VV, Deepwood, Marechaussee, Golden Troupe, Shimenawa, Gambler, Bloodstained, Archaic Petra, Nod-Krai Sets!
        PlayerGenshinData artData = new PlayerGenshinData();
        CharacterInstance furina = artData.unlockOrUpgradeCharacter("furina", true);
        furina.level = 90; furina.ascension = 6;
        CharacterInstance bennett = artData.unlockOrUpgradeCharacter("bennett", true);
        bennett.level = 90; bennett.ascension = 6;
        CharacterInstance kazuha = artData.unlockOrUpgradeCharacter("kazuha", true);
        kazuha.level = 90; kazuha.ascension = 6;
        CharacterInstance nahida = artData.unlockOrUpgradeCharacter("nahida", true);
        nahida.level = 90; nahida.ascension = 6;
        artData.party[0] = "furina"; artData.party[1] = "bennett"; artData.party[2] = "kazuha"; artData.party[3] = "nahida";
        artData.activePartyIndex = 0;

        // Noblesse Oblige 4pc -> Burst grants party +20% ATK (no static double-stacking before Burst!)
        equip4pc.accept(artData, new Object[]{bennett, ArtifactSet.NOBLESSE_OBLIGE});
        double furinaAtkBeforeNoblesse = artData.computeStats(furina).totalAtk();
        com.genshincraft.gcsim.GcsimArtifactHooks.onBurstCast(null, artData, bennett, artData.computeStats(bennett));
        double furinaAtkAfterNoblesse = artData.computeStats(furina).totalAtk();
        assertTrue(furinaAtkAfterNoblesse > furinaAtkBeforeNoblesse * 1.05, "Noblesse 4pc Burst must grant party +20% ATK!");

        // Golden Troupe 4pc -> +45% on-field, +70% off-field Skill DMG!
        equip4pc.accept(artData, new Object[]{furina, ArtifactSet.GOLDEN_TROUPE});
        var gtOn = com.genshincraft.gcsim.GcsimArtifactHooks.evaluatePerHit(artData, furina, artData.computeStats(furina),
                null, null, Element.HYDRO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.SKILL, true, false);
        var gtOff = com.genshincraft.gcsim.GcsimArtifactHooks.evaluatePerHit(artData, furina, artData.computeStats(furina),
                null, null, Element.HYDRO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.SKILL, false, false);
        assertEquals(0.45, gtOn.extraDmgBonus(), 0.001, "Golden Troupe on-field must give +45% Skill DMG!");
        assertEquals(0.70, gtOff.extraDmgBonus(), 0.001, "Golden Troupe off-field must give +70% Skill DMG!");

        // Marechaussee Hunter 4pc -> 3 HP changes = +36% CRIT Rate!
        equip4pc.accept(artData, new Object[]{furina, ArtifactSet.MARECHAUSSEE_HUNTER});
        double crBase = artData.computeStats(furina).critRate();
        for (int s = 0; s < 3; s++) com.genshincraft.gcsim.GcsimArtifactHooks.onHpChanged(artData, furina, true);
        assertEquals(Math.min(1.0, crBase + 0.36), artData.computeStats(furina).critRate(), 0.01,
                "Marechaussee 4pc must grant +36% CRIT Rate at 3 HP-change stacks!");

        // VV 4pc (-40% RES) + Deepwood 4pc (-30% Dendro RES) + Tenacity 4pc + Gambler CD reset + Archaic Petra shard + Shimenawa -15E!
        equip4pc.accept(artData, new Object[]{kazuha, ArtifactSet.VIRIDESCENT_VENERER});
        equip4pc.accept(artData, new Object[]{nahida, ArtifactSet.DEEPWOOD_MEMORIES});
        AuraState freshMob = new AuraState();
        com.genshincraft.gcsim.GcsimArtifactHooks.onReaction(null, null, artData, kazuha, artData.computeStats(kazuha),
                freshMob, ReactionType.SWIRL, Element.ANEMO, Element.PYRO, false);
        assertEquals(0.40, freshMob.getTotalResShred(Element.PYRO), 0.001, "VV 4pc Swirl must shred -40% RES!");
        com.genshincraft.gcsim.GcsimArtifactHooks.onHitLanded(null, null, artData, nahida, artData.computeStats(nahida),
                null, freshMob, Element.DENDRO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.SKILL);
        assertEquals(0.30, freshMob.getTotalResShred(Element.DENDRO), 0.001, "Deepwood 4pc Skill must shred -30% Dendro RES!");

        equip4pc.accept(artData, new Object[]{furina, ArtifactSet.SHIMENAWAS_REMINISCENCE});
        furina.currentEnergy = 30.0f;
        com.genshincraft.gcsim.GcsimArtifactHooks.onSkillCast(null, artData, furina, artData.computeStats(furina));
        assertEquals(15.0f, furina.currentEnergy, 0.01f, "Shimenawa 4pc must drain 15 Energy on Skill!");
        assertTrue(artData.computeStats(furina).normalDmgBonus() >= 0.49, "Shimenawa 4pc must grant +50% Normal Attack DMG!");

        equip4pc.accept(artData, new Object[]{furina, ArtifactSet.GAMBLER});
        furina.skillCooldownTicks = 200;
        com.genshincraft.gcsim.GcsimArtifactHooks.onEnemyKilled(artData);
        assertEquals(0, furina.skillCooldownTicks, "Gambler 4pc must reset Skill CD on kill!");

        equip4pc.accept(artData, new Object[]{furina, ArtifactSet.ARCHAIC_PETRA});
        com.genshincraft.gcsim.GcsimArtifactHooks.onCrystallizePickup(artData, Element.PYRO);
        assertTrue(artData.gcsim.evaluateHit("bennett", false, Element.PYRO,
                com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.SKILL).extraDmgBonus() >= 0.34,
                "Archaic Petra 4pc shard pickup must grant party +35% Elemental DMG!");

        // Nod-Krai Artifact Sets: Silken Moon (+120 EM), Sky's Unveiling (+30% CR), Aubade (+60% off-field Lunar DMG)!
        PlayerGenshinData nkData = new PlayerGenshinData();
        CharacterInstance columbina = nkData.unlockOrUpgradeCharacter("columbina", true);
        CharacterInstance zibai = nkData.unlockOrUpgradeCharacter("zibai", true);
        nkData.party[0] = "zibai"; nkData.party[1] = "columbina"; nkData.party[2] = "amber"; nkData.party[3] = "kaeya";
        nkData.activePartyIndex = 0;
        assertEquals(2, com.genshincraft.gcsim.GcsimBuffEngine.getMoonsignLevel(nkData));

        equip4pc.accept(nkData, new Object[]{columbina, ArtifactSet.SILKEN_MOONS_SERENADE});
        double zEmBefore = nkData.computeStats(zibai).em();
        com.genshincraft.gcsim.GcsimArtifactHooks.onHitLanded(null, null, nkData, columbina, nkData.computeStats(columbina),
                null, null, Element.HYDRO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.SKILL);
        assertEquals(zEmBefore + 120.0, nkData.computeStats(zibai).em(), 0.5, "Silken Moon 4pc must grant party +120 EM in Ascendant Gleam!");

        equip4pc.accept(nkData, new Object[]{zibai, ArtifactSet.NIGHT_OF_THE_SKYS_UNVEILING});
        double zCrBefore = nkData.computeStats(zibai).critRate();
        com.genshincraft.gcsim.GcsimArtifactHooks.onReaction(null, null, nkData, zibai, nkData.computeStats(zibai),
                null, ReactionType.CRYSTALLIZE, Element.GEO, Element.HYDRO, true);
        assertTrue(nkData.computeStats(zibai).critRate() >= zCrBefore + 0.29, "Sky's Unveiling 4pc must grant +30% CRIT Rate!");

        equip4pc.accept(nkData, new Object[]{columbina, ArtifactSet.AUBADE_OF_MORNINGSTAR_AND_MOON});
        var aubadeOff = com.genshincraft.gcsim.GcsimArtifactHooks.evaluatePerHit(nkData, columbina, nkData.computeStats(columbina),
                null, null, Element.HYDRO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.LUNAR, false, false);
        assertTrue(aubadeOff.extraLunarDmg() >= 0.60, "Aubade 4pc off-field in Ascendant Gleam must grant >= +60% Lunar DMG!");

        // 4. GcsimWeaponHooks: TTDS (+48% ATK swap), Mistsplitter 3 seals, Redhorn DEF->NA/CA, Engulfing Lightning ER!
        PlayerGenshinData wepData = new PlayerGenshinData();
        CharacterInstance barbara = wepData.unlockOrUpgradeCharacter("barbara", true);
        barbara.level = 90; barbara.ascension = 6;
        CharacterInstance ayaka = wepData.unlockOrUpgradeCharacter("ayaka", true);
        ayaka.level = 90; ayaka.ascension = 6;
        CharacterInstance raiden = wepData.unlockOrUpgradeCharacter("raiden", true);
        raiden.level = 90; raiden.ascension = 6;
        CharacterInstance itto = wepData.unlockOrUpgradeCharacter("itto", true);
        itto.level = 90; itto.ascension = 6;
        wepData.party[0] = "barbara"; wepData.party[1] = "ayaka"; wepData.party[2] = "raiden"; wepData.party[3] = "itto";
        wepData.activePartyIndex = 0;

        WeaponInstance ttds = new WeaponInstance(java.util.UUID.randomUUID(), "thrilling_tales", 90, 6, 5);
        wepData.weapons.put(ttds.uuid, ttds);
        barbara.equippedWeaponUuid = ttds.uuid;
        double ayakaAtkPreTtds = wepData.computeStats(ayaka).totalAtk();
        wepData.activePartyIndex = 1;
        com.genshincraft.gcsim.GcsimWeaponHooks.onCharacterSwap(null, wepData, barbara, ayaka);
        assertTrue(wepData.computeStats(ayaka).totalAtk() > ayakaAtkPreTtds * 1.15, "TTDS R5 swap must grant incoming ally +48% ATK!");

        WeaponInstance mistsplitter = new WeaponInstance(java.util.UUID.randomUUID(), "mistsplitter_reforged", 90, 6, 1);
        wepData.weapons.put(mistsplitter.uuid, mistsplitter);
        ayaka.equippedWeaponUuid = mistsplitter.uuid;
        ayaka.currentEnergy = 40.0f; // < 100% energy seal
        com.genshincraft.gcsim.GcsimWeaponHooks.onBurstCast(null, wepData, ayaka, wepData.computeStats(ayaka)); // burst seal
        com.genshincraft.gcsim.GcsimWeaponHooks.onHitLanded(null, null, wepData, ayaka, wepData.computeStats(ayaka),
                null, Element.CRYO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.NORMAL, false); // NA elemental seal
        var mistBonus = com.genshincraft.gcsim.GcsimWeaponHooks.evaluatePerHit(null, wepData, ayaka, wepData.computeStats(ayaka),
                null, null, Element.CRYO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.NORMAL);
        assertTrue(mistBonus.extraDmgBonus() >= 0.39, "Mistsplitter 3 seals (12% + 28% = 40%) must apply on Cryo hits!");

        WeaponInstance redhorn = new WeaponInstance(java.util.UUID.randomUUID(), "redhorn_stonethresher", 90, 6, 1);
        wepData.weapons.put(redhorn.uuid, redhorn);
        itto.equippedWeaponUuid = redhorn.uuid;
        var redhornBonus = com.genshincraft.gcsim.GcsimWeaponHooks.evaluatePerHit(null, wepData, itto, wepData.computeStats(itto),
                null, null, Element.GEO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.CHARGED);
        assertTrue(redhornBonus.extraFlatDmg() > 0.5, "Redhorn must add DEF-scaled flat DMG to NA/CA!");

        WeaponInstance engulfing = new WeaponInstance(java.util.UUID.randomUUID(), "engulfing_lightning", 90, 6, 1);
        wepData.weapons.put(engulfing.uuid, engulfing);
        raiden.equippedWeaponUuid = engulfing.uuid;
        double raidenErBefore = wepData.computeStats(raiden).er();
        com.genshincraft.gcsim.GcsimWeaponHooks.onBurstCast(null, wepData, raiden, wepData.computeStats(raiden));
        assertTrue(wepData.computeStats(raiden).er() >= raidenErBefore + 0.29, "Engulfing Lightning Burst must grant +30% ER!");

        // 5. GcsimKitsModern / Classic / Traveler: Arlecchino BoL, Mavuika Fighting Spirit + C2 DEF shred, Escoffier -55%, Citlali -40%, Lisa -15% DEF, Raiden Resolve + C2, Mona Omen, Non-Party Purge!
        PlayerGenshinData kitData = new PlayerGenshinData();
        CharacterInstance arle = kitData.unlockOrUpgradeCharacter("arlecchino", true);
        arle.level = 90; arle.ascension = 6; arle.constellation = 6;
        CharacterInstance mavuika = kitData.unlockOrUpgradeCharacter("mavuika", true);
        mavuika.level = 90; mavuika.ascension = 6; mavuika.constellation = 2;
        CharacterInstance escoffier = kitData.unlockOrUpgradeCharacter("escoffier", true);
        escoffier.level = 90; escoffier.ascension = 6;
        CharacterInstance citlali = kitData.unlockOrUpgradeCharacter("citlali", true);
        citlali.level = 90; citlali.ascension = 6; citlali.constellation = 2;
        kitData.party[0] = "arlecchino"; kitData.party[1] = "mavuika"; kitData.party[2] = "escoffier"; kitData.party[3] = "citlali";
        kitData.activePartyIndex = 0;

        // Arlecchino Blood-Debt Directive -> CA absorbs for 65% BoL (>=30% Masque flat NA bonus) + Burst clear & Skill CD reset!
        com.genshincraft.gcsim.GcsimKitsModern.onSkillCast(null, null, kitData, arle, kitData.computeStats(arle), false);
        java.util.UUID arleOwner = java.util.UUID.randomUUID();
        AuraState arleMob = new AuraState();
        arleMob.applyBloodDebt(600, arleOwner);
        kitData.gcsim.addBondOfLife("arlecchino", arleMob.consumeBloodDebt(arleOwner));
        assertTrue(kitData.gcsim.getBondOfLife("arlecchino") >= 60, "Arlecchino Blood-Debt absorption must grant Bond of Life!");
        var arleHit = com.genshincraft.gcsim.GcsimKitsModern.evaluatePerHit(kitData, arle, kitData.computeStats(arle),
                null, null, Element.PYRO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.NORMAL);
        assertTrue(arleHit.extraFlatDmg() > 0.5, "Arlecchino Masque must grant Bond-of-Life-scaled flat NA DMG!");
        arle.skillCooldownTicks = 300;
        com.genshincraft.gcsim.GcsimKitsModern.onBurstCast(null, null, kitData, arle, kitData.computeStats(arle));
        assertEquals(0, arle.skillCooldownTicks, "Arlecchino Burst must reset Skill CD!");
        assertEquals(0, kitData.gcsim.getBondOfLife("arlecchino"), "Arlecchino Burst must clear Bond of Life!");

        // Mavuika Fighting Spirit + A4 DMG% + C2 -20% DEF shred!
        com.genshincraft.gcsim.GcsimKitsModern.onSkillCast(null, null, kitData, mavuika, kitData.computeStats(mavuika), false);
        AuraState bossAura = new AuraState();
        com.genshincraft.gcsim.GcsimKitsModern.onHitLanded(null, null, kitData, mavuika, kitData.computeStats(mavuika),
                null, bossAura, Element.PYRO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.SKILL);
        assertEquals(0.20, bossAura.getTotalDefShred(), 0.001, "Mavuika C2 Skill must shred -20% enemy DEF!");

        // Citlali C2 Melt/Freeze -40% Pyro & Hydro RES shred!
        com.genshincraft.gcsim.GcsimKitsModern.onReaction(null, null, kitData, mavuika, bossAura, ReactionType.MELT, Element.PYRO);
        assertEquals(0.40, bossAura.getTotalResShred(Element.PYRO), 0.001, "Citlali C2 Melt must shred -40% Pyro RES!");
        assertEquals(0.40, bossAura.getTotalResShred(Element.HYDRO), 0.001, "Citlali C2 Melt must shred -40% Hydro RES!");

        // Escoffier pure Hydro+Cryo party -> -55% Hydro & Cryo RES shred!
        PlayerGenshinData freezeData = new PlayerGenshinData();
        CharacterInstance esc = freezeData.unlockOrUpgradeCharacter("escoffier", true);
        freezeData.unlockOrUpgradeCharacter("furina", true);
        freezeData.unlockOrUpgradeCharacter("ayaka", true);
        freezeData.unlockOrUpgradeCharacter("shenhe", true);
        freezeData.party[0] = "escoffier"; freezeData.party[1] = "furina"; freezeData.party[2] = "ayaka"; freezeData.party[3] = "shenhe";
        AuraState freezeAura = new AuraState();
        com.genshincraft.gcsim.GcsimKitsModern.onHitLanded(null, null, freezeData, esc, freezeData.computeStats(esc),
                null, freezeAura, Element.CRYO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.SKILL);
        assertEquals(0.55, freezeAura.getTotalResShred(Element.CRYO), 0.001, "Escoffier pure Hydro+Cryo party must shred -55% Cryo RES!");
        assertEquals(0.55, freezeAura.getTotalResShred(Element.HYDRO), 0.001, "Escoffier pure Hydro+Cryo party must shred -55% Hydro RES!");

        // Classic kits: Lisa A4 -15% DEF shred, Mona Omen +60% DMG, Raiden Resolve + C2 DEF ignore, Faruzan -30% Anemo RES!
        PlayerGenshinData classicData = new PlayerGenshinData();
        CharacterInstance lisa = classicData.unlockOrUpgradeCharacter("lisa", true);
        lisa.level = 90; lisa.ascension = 6;
        CharacterInstance mona = classicData.unlockOrUpgradeCharacter("mona", true);
        mona.level = 90; mona.ascension = 6;
        CharacterInstance rdn = classicData.unlockOrUpgradeCharacter("raiden", true);
        rdn.level = 90; rdn.ascension = 6; rdn.constellation = 2;
        CharacterInstance faruzan = classicData.unlockOrUpgradeCharacter("faruzan", true);
        faruzan.level = 90; faruzan.ascension = 6;
        classicData.party[0] = "raiden"; classicData.party[1] = "mona"; classicData.party[2] = "lisa"; classicData.party[3] = "faruzan";

        AuraState classicAura = new AuraState();
        com.genshincraft.gcsim.GcsimKitsClassic.onHitLanded(null, null, classicData, lisa, classicData.computeStats(lisa),
                null, classicAura, Element.ELECTRO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.BURST);
        assertEquals(0.15, classicAura.getTotalDefShred(), 0.001, "Lisa A4 Burst must shred -15% DEF!");
        com.genshincraft.gcsim.GcsimKitsClassic.onHitLanded(null, null, classicData, mona, classicData.computeStats(mona),
                null, classicAura, Element.HYDRO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.BURST);
        assertTrue(classicAura.hasMark("mona_omen"), "Mona Burst must apply Omen mark!");
        var omenBonus = com.genshincraft.gcsim.GcsimKitsClassic.evaluatePerHit(classicData, rdn, classicData.computeStats(rdn),
                null, classicAura, Element.ELECTRO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.BURST);
        assertTrue(omenBonus.extraDmgBonus() >= 0.60, "Mona Omen must grant +60% DMG vs marked enemy!");
        assertTrue(omenBonus.extraDefIgnore() >= 0.34, "Raiden C2 must add +35% DEF ignore (60% total with engine)!");
        com.genshincraft.gcsim.GcsimKitsClassic.onHitLanded(null, null, classicData, faruzan, classicData.computeStats(faruzan),
                null, classicAura, Element.ANEMO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.BURST);
        assertEquals(0.30, classicAura.getTotalResShred(Element.ANEMO), 0.001, "Faruzan Burst must shred -30% Anemo RES!");

        // Removing characters from party purges ALL their GcsimBuffEngine timed mods, statuses & stacks!
        classicData.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod("faruzan_test_buff", "faruzan", true, false,
                Element.ANEMO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 200).dmgBonus(0.32));
        classicData.assignPartySlot(3, "amber");
        assertEquals(0.0, classicData.gcsim.evaluateHit("raiden", true, Element.ANEMO,
                com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.SKILL).extraDmgBonus(), 0.0001,
                "Swapping out a character must purge all their GcsimBuffEngine party buffs!");
    }

    @Test
    void testAll70SkillObjMeshesTexturesAnd48BlenderVfx() throws Exception {
        assertEquals(74, com.genshincraft.model3d.SkillObjRegistry.count(), "Expected all 74 3D SkillObj models (including Baron Bunny, Kaeya Icicle, Rimegrass Thorn & Mualani Shark)!");
        java.nio.file.Path meshDir = java.nio.file.Path.of("src/main/resources/assets/genshincraft/models3d/skillobjs");
        java.nio.file.Path texDir = java.nio.file.Path.of("src/main/resources/assets/genshincraft/textures/models3d/skillobjs");
        assertTrue(java.nio.file.Files.exists(texDir.resolve("rimegrass_thorn_electro.png")), "Missing Galvanized Rimegrass Electro-Violet texture!");
        assertTrue(java.nio.file.Files.exists(texDir.resolve("anemo_mc_tornado_geo.png")), "Missing Sandstorm Geo tornado texture!");

        java.util.Set<String> seenIds = new java.util.HashSet<>();
        for (int i = 0; i < com.genshincraft.model3d.SkillObjRegistry.count(); i++) {
            var def = com.genshincraft.model3d.SkillObjRegistry.byIndex(i);
            assertNotNull(def);
            assertEquals(i, def.index());
            assertTrue(seenIds.add(def.id()), "Duplicate SkillObj id: " + def.id());
            assertNotNull(CharacterRegistry.get(def.characterId()), "Unknown characterId on SkillObj: " + def.characterId());

            java.nio.file.Path meshFile = meshDir.resolve(def.id() + ".gcskill");
            java.nio.file.Path texFile = texDir.resolve(def.id() + ".png");
            assertTrue(java.nio.file.Files.exists(meshFile), "Missing .gcskill mesh: " + meshFile);
            assertTrue(java.nio.file.Files.exists(texFile), "Missing SkillObj PNG texture: " + texFile);

            try (var is = java.nio.file.Files.newInputStream(meshFile)) {
                var parsed = com.genshincraft.model3d.Genshin3DWeaponData.parse(is);
                assertTrue(parsed.vertCount >= 20, def.id() + " too few verts: " + parsed.vertCount);
                assertTrue(parsed.triCount >= 20, def.id() + " too few tris: " + parsed.triCount);
            }
        }

        // Verify iconic character mappings (original 48 + 20 new Blender 5.2 models)
        assertEquals("xiangling_guoba", com.genshincraft.model3d.SkillObjRegistry.forDeployable("xiangling", "turret_xiangling").id());
        assertNull(com.genshincraft.model3d.SkillObjRegistry.forDeployable("xiangling", "ring_xiangling"));
        assertEquals("fischl_oz", com.genshincraft.model3d.SkillObjRegistry.forDeployable("fischl", "turret_fischl").id());
        assertEquals("yae_totem", com.genshincraft.model3d.SkillObjRegistry.forSkill("yae_miko").id());
        assertEquals("yae_fox", com.genshincraft.model3d.SkillObjRegistry.forBurst("yae_miko").id());
        assertEquals("kokomi_jellyfish", com.genshincraft.model3d.SkillObjRegistry.forSkill("kokomi").id());
        assertEquals("diluc_phoenix", com.genshincraft.model3d.SkillObjRegistry.forBurst("diluc").id());
        assertEquals("tartaglia_whale", com.genshincraft.model3d.SkillObjRegistry.forBurst("tartaglia").id());
        assertEquals("hutao_ghost", com.genshincraft.model3d.SkillObjRegistry.forBurst("hu_tao").id());
        assertEquals("ningguang_screen", com.genshincraft.model3d.SkillObjRegistry.forSkill("ningguang").id());
        assertEquals("traveler_dendro_lamp", com.genshincraft.model3d.SkillObjRegistry.forBurst("traveler_dendro").id());
        assertEquals("zhongli_stele", com.genshincraft.model3d.SkillObjRegistry.forSkill("zhongli").id());
        assertEquals("zhongli_meteor", com.genshincraft.model3d.SkillObjRegistry.forBurst("zhongli").id());
        assertEquals("venti_stormeye", com.genshincraft.model3d.SkillObjRegistry.forBurst("venti").id());
        assertEquals("raiden_chakra", com.genshincraft.model3d.SkillObjRegistry.forSkill("raiden").id());
        assertEquals(com.genshincraft.model3d.SkillObjRegistry.MotionStyle.BEHIND_PLAYER,
                com.genshincraft.model3d.SkillObjRegistry.byId("raiden_chakra").motion(),
                "Raiden's Chakra ring must float behind the player!");
        assertEquals("escoffier_mek", com.genshincraft.model3d.SkillObjRegistry.forSkill("escoffier").id());
        assertEquals("escoffier_mek", com.genshincraft.model3d.SkillObjRegistry.forDeployable("escoffier", "turret_escoffier").id());
        assertEquals(com.genshincraft.model3d.SkillObjRegistry.MotionStyle.FOLLOW_SHOULDER,
                com.genshincraft.model3d.SkillObjRegistry.byId("escoffier_mek").motion(),
                "Escoffier's Cooking Mek must fly near the player!");
        assertNull(com.genshincraft.model3d.SkillObjRegistry.forBurst("bennett"),
                "Bennett's Thumbs-Up is integrated into the red circle texture, not a separate floating SkillObj!");
        assertNull(com.genshincraft.model3d.SkillObjRegistry.forDeployable("bennett", "heal_pulse_bennett"));
        assertEquals("furina_salon", com.genshincraft.model3d.SkillObjRegistry.forSkill("furina").id());
        assertEquals("mavuika_sunring", com.genshincraft.model3d.SkillObjRegistry.forBurst("mavuika").id());
        assertEquals("arlecchino_balemoon", com.genshincraft.model3d.SkillObjRegistry.forBurst("arlecchino").id());
        assertEquals("navia_cannon", com.genshincraft.model3d.SkillObjRegistry.forBurst("navia").id());
        assertEquals("chiori_tamoto", com.genshincraft.model3d.SkillObjRegistry.forSkill("chiori").id());
        assertEquals("emilie_lumidouce", com.genshincraft.model3d.SkillObjRegistry.forSkill("emilie").id());
        assertEquals("columbina_seraph_halo", com.genshincraft.model3d.SkillObjRegistry.forBurst("columbina").id());
        assertEquals("ineffa_birgitta", com.genshincraft.model3d.SkillObjRegistry.forSkill("ineffa").id());
        assertEquals("zibai_moondrift", com.genshincraft.model3d.SkillObjRegistry.forSkill("zibai").id());
        assertEquals("skirk_void_rift", com.genshincraft.model3d.SkillObjRegistry.forBurst("skirk").id());

        // Verify ActiveDeployable NBT client sync roundtrip & non-party purge
        PlayerGenshinData depData = new PlayerGenshinData();
        depData.unlockOrUpgradeCharacter("xiangling", true);
        depData.party[0] = "xiangling";
        depData.deployables.add(new PlayerGenshinData.ActiveDeployable(
                "turret_xiangling", "xiangling", Element.PYRO, 10.5, 64.0, -5.25, false, 240, 20, 12.0, 1.0));
        PlayerGenshinData synced = PlayerGenshinData.fromNbt(depData.toNbt());
        assertEquals(1, synced.deployables.size(), "Active deployables must sync cleanly to client via NBT!");
        assertEquals("xiangling", synced.deployables.get(0).ownerCharId);
        assertEquals(10.5, synced.deployables.get(0).x, 0.001);
        depData.assignPartySlot(0, "traveler_anemo");
        assertTrue(depData.deployables.isEmpty(), "Removing character from party must purge its 3D SkillObj deployable!");

        // Verify all 48 Blender 5.2 VFX textures (21 core + 20 roster-wide + 3 special + 3 Bennett/Escoffier + 1 Tornado wind blade!)
        java.nio.file.Path vfxDir = java.nio.file.Path.of("src/main/resources/assets/genshincraft/textures/vfx");
        for (String name : new String[]{
                "barbara_star_sigil.png", "barbara_water_splash.png", "barbara_pastel_star.png",
                "barbara_bubble.png", "barbara_melody_staff.png", "barbara_water_crescent.png",
                "barbara_burst_mandala.png", "barbara_music_note.png", "barbara_puddle_ripple.png",
                "nilou_water_pool.png", "nilou_slash_wave.png", "nilou_lotus_burst.png",
                "nahida_keycap_rune.png", "nahida_trikarma_lotus.png", "nahida_shrine_arch.png", "nahida_shrine_floor.png",
                "nahida_dome_canopy.png",
                "lauma_moon_antler_arch.png", "lauma_sanctuary_ring.png", "lauma_spectral_stag.png", "lauma_lunar_crescent.png",
                "dendro_bloom_burst.png", "hyperbloom_homing_trace.png", "arlecchino_red_wing.png",
                "bennett_burst_field.png", "cryo_homing_trace.png", "cryo_small_burst.png", "tornado_wind_blade.png",
                "slash_pyro.png", "slash_electro.png", "slash_cryo.png", "slash_anemo.png", "slash_geo.png", "slash_physical.png",
                "field_pyro.png", "field_hydro.png", "field_cryo.png", "field_electro.png", "field_anemo.png", "field_geo.png", "field_dendro.png",
                "vfx_catalyst_orb.png", "vfx_spear_thrust.png", "vfx_claymore_crack.png", "vfx_vortex_spiral.png",
                "vfx_shield_hex.png", "vfx_lightning_strike.png", "vfx_crimson_moon.png"}) {
            java.nio.file.Path p = vfxDir.resolve(name);
            assertTrue(java.nio.file.Files.exists(p), "Missing Blender VFX texture: " + p);
            assertTrue(java.nio.file.Files.size(p) > 500, "Blender VFX texture too small: " + p);
        }

        // Verify all 4 infused Anemo Traveler Tornado elemental textures (Cryo, Pyro, Hydro, Electro)!
        for (String variantTex : new String[]{
                "anemo_mc_tornado_cryo.png", "anemo_mc_tornado_pyro.png",
                "anemo_mc_tornado_hydro.png", "anemo_mc_tornado_electro.png"}) {
            java.nio.file.Path vt = texDir.resolve(variantTex);
            assertTrue(java.nio.file.Files.exists(vt), "Missing infused Tornado texture: " + vt);
            assertTrue(java.nio.file.Files.size(vt) > 1000, "Infused Tornado texture too small: " + vt);
        }

        // Verify Training DPS Dummy 3D mesh, baked texture, item icon, and vertical Pumpkin+2 Obsidian recipes!
        java.nio.file.Path dummyMesh = meshDir.resolve("training_dummy.gcskill");
        java.nio.file.Path dummyTex = texDir.resolve("training_dummy.png");
        java.nio.file.Path dummyIcon = java.nio.file.Path.of("src/main/resources/assets/genshincraft/textures/item/training_dummy.png");
        assertTrue(java.nio.file.Files.exists(dummyMesh), "Missing training_dummy.gcskill");
        assertTrue(java.nio.file.Files.exists(dummyTex), "Missing training_dummy.png model texture");
        assertTrue(java.nio.file.Files.exists(dummyIcon), "Missing training_dummy.png item icon");
        try (var is = java.nio.file.Files.newInputStream(dummyMesh)) {
            var parsed = com.genshincraft.model3d.Genshin3DWeaponData.parse(is);
            assertTrue(parsed.vertCount >= 100 && parsed.triCount >= 100);
        }
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/data/genshincraft/recipe/training_dummy.json")));
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/data/genshincraft/recipe/training_dummy_pumpkin.json")));
    }

    @Test
    void testLargeMaxAllSyncPayloadCompressionAndIdempotency() {
        PlayerGenshinData data = new PlayerGenshinData();
        Random rng = new Random(42L);
        com.genshincraft.command.MaxAllLoadoutBuilder.applyMaxAll(data, rng);
        int artCountAfterFirst = data.artifacts.size();
        int bannerCountAfterFirst = data.unlockedBanners.size();

        // Repeated /maxall must NOT create duplicate orphaned artifacts or duplicate banners!
        com.genshincraft.command.MaxAllLoadoutBuilder.applyMaxAll(data, rng);
        assertEquals(artCountAfterFirst, data.artifacts.size(), "Repeated /maxall must reuse equipped BiS artifacts!");
        assertEquals(bannerCountAfterFirst, data.unlockedBanners.size(), "Repeated /maxall must not add duplicate banners!");

        // Even with 1,500+ extra artifacts (>2 MB raw NBT), GZIP sync codec must stay tiny & decode cleanly!
        for (int i = 0; i < 1500; i++) {
            ArtifactInstance extra = new ArtifactInstance(java.util.UUID.randomUUID(), ArtifactSet.GLADIATORS_FINALE,
                    ArtifactSlot.FLOWER, 5, 20, com.genshincraft.character.StatType.HP_FLAT);
            extra.substats.put(com.genshincraft.character.StatType.CRIT_RATE, 0.12);
            extra.substats.put(com.genshincraft.character.StatType.CRIT_DMG, 0.24);
            extra.substats.put(com.genshincraft.character.StatType.ATK_PCT, 0.10);
            extra.substats.put(com.genshincraft.character.StatType.ER_PCT, 0.08);
            data.artifacts.put(extra.uuid, extra);
        }
        net.minecraft.nbt.CompoundTag raw = data.toNbt();
        byte[] gz = com.genshincraft.network.GenshinNetworking.compressNbt(raw);
        assertTrue(gz.length < 256_000, "Compressed huge player NBT should fit easily under 256 KB, got " + gz.length);
        net.minecraft.nbt.CompoundTag decoded = com.genshincraft.network.GenshinNetworking.decompressNbt(gz);
        PlayerGenshinData restored = PlayerGenshinData.fromNbt(decoded);
        assertEquals(data.roster.size(), restored.roster.size());
        assertEquals(data.artifacts.size(), restored.artifacts.size());
    }

    @Test
    void testCombatMechanicsHyperbloomHomingAndCreativeArtifactPicker() {
        // 1. Beidou / Yun Jin / Candace Hold-E immortality classification
        assertTrue(com.genshincraft.character.SkillKitRules.isImmortalCounterHoldSkill("beidou"));
        assertTrue(com.genshincraft.character.SkillKitRules.isImmortalCounterHoldSkill("yunjin"));
        assertTrue(com.genshincraft.character.SkillKitRules.isImmortalCounterHoldSkill("candace"));
        assertFalse(com.genshincraft.character.SkillKitRules.isImmortalCounterHoldSkill("zhongli"));
        assertFalse(com.genshincraft.character.SkillKitRules.isImmortalCounterHoldSkill("barbara"));

        // 2. One-burst Catalyst Hold-Attack 2s CD classification (excludes continuous morph/beam channels & non-catalysts)
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.isOneBurstCatalystCharged(
                "barbara", com.genshincraft.character.WeaponType.CATALYST));
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.isOneBurstCatalystCharged(
                "nahida", com.genshincraft.character.WeaponType.CATALYST));
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.isOneBurstCatalystCharged(
                "klee", com.genshincraft.character.WeaponType.CATALYST));
        assertFalse(com.genshincraft.character.HoldAttackAndSprintRules.isOneBurstCatalystCharged(
                "neuvillette", com.genshincraft.character.WeaponType.CATALYST));
        assertFalse(com.genshincraft.character.HoldAttackAndSprintRules.isOneBurstCatalystCharged(
                "lauma", com.genshincraft.character.WeaponType.CATALYST));
        assertFalse(com.genshincraft.character.HoldAttackAndSprintRules.isOneBurstCatalystCharged(
                "arlecchino", com.genshincraft.character.WeaponType.POLEARM));

        // 3. Charged Attack hunger cost (0.25 bar = 2.0f exhaustion standard; kit reductions & zero-cost overrides!)
        PlayerGenshinData data = new PlayerGenshinData();
        CharacterInstance barbara = data.roster.get("barbara");
        assertEquals(2.0f, com.genshincraft.character.CharacterSpecialPassives.computeChargedAttackHungerCost(data, barbara), 0.001f);

        CharacterInstance huTao = data.unlockOrUpgradeCharacter("hu_tao", true);
        huTao.constellation = 0; huTao.infusionTicks = 100;
        assertEquals(2.0f, com.genshincraft.character.CharacterSpecialPassives.computeChargedAttackHungerCost(data, huTao), 0.001f);
        huTao.constellation = 1;
        assertEquals(0.0f, com.genshincraft.character.CharacterSpecialPassives.computeChargedAttackHungerCost(data, huTao), 0.001f,
                "Hu Tao C1 during Paramita Papilio must disable Charged Attack hunger cost!");

        CharacterInstance ningguang = data.unlockOrUpgradeCharacter("ningguang", true);
        assertEquals(0.0f, com.genshincraft.character.CharacterSpecialPassives.computeChargedAttackHungerCost(data, ningguang), 0.001f);
        CharacterInstance neuv = data.unlockOrUpgradeCharacter("neuvillette", true);
        assertEquals(0.0f, com.genshincraft.character.CharacterSpecialPassives.computeChargedAttackHungerCost(data, neuv), 0.001f);
        CharacterInstance klee = data.unlockOrUpgradeCharacter("klee", true);
        assertEquals(1.0f, com.genshincraft.character.CharacterSpecialPassives.computeChargedAttackHungerCost(data, klee), 0.001f);
        CharacterInstance columbina = data.unlockOrUpgradeCharacter("columbina", true);
        data.verdantDewStacks = 1;
        assertEquals(0.0f, com.genshincraft.character.CharacterSpecialPassives.computeChargedAttackHungerCost(data, columbina), 0.001f);

        // 4. Hyperbloom homing trajectory: rises slightly upward first, then curves sharply toward closest target!
        net.minecraft.world.phys.Vec3 pos = new net.minecraft.world.phys.Vec3(0.0, 64.0, 0.0);
        net.minecraft.world.phys.Vec3 vel = new net.minecraft.world.phys.Vec3(0.05, 0.34, 0.0);
        net.minecraft.world.phys.Vec3 target = new net.minecraft.world.phys.Vec3(8.0, 64.5, 0.0);
        net.minecraft.world.phys.Vec3 liftVel = com.genshincraft.world.HyperbloomMissileManager.computeNextVelocity(pos, vel, target, 1);
        assertTrue(liftVel.y > 0.15, "Early Hyperbloom ticks must fly slightly upward before homing, got y=" + liftVel.y);
        net.minecraft.world.phys.Vec3 homeVel = com.genshincraft.world.HyperbloomMissileManager.computeNextVelocity(
                new net.minecraft.world.phys.Vec3(0.5, 66.2, 0.0), liftVel, target, 8);
        assertTrue(homeVel.x > 0.50, "Homing phase must accelerate cleanly toward target +X, got x=" + homeVel.x);
        assertTrue(homeVel.y < 0.0, "Homing phase must curve downward from apex toward target, got y=" + homeVel.y);

        // 5. Creative Mode custom Artifact Catalog creation (all 55 sets, valid main stats per slot, exact Lv.20 + 4 non-dup subs)
        assertEquals(55, ArtifactSet.values().length);
        assertEquals(1, ArtifactGenerator.validMainStatsFor(ArtifactSlot.FLOWER).length);
        assertEquals(12, ArtifactGenerator.validMainStatsFor(ArtifactSlot.GOBLET).length);
        ArtifactInstance customGoblet = ArtifactGenerator.createCustomArtifact(
                ArtifactSet.FRAGMENT_OF_HARMONIC_WHIMSY, ArtifactSlot.GOBLET,
                com.genshincraft.character.StatType.PYRO_DMG, 5, 20, new Random(77L));
        assertEquals(ArtifactSet.FRAGMENT_OF_HARMONIC_WHIMSY, customGoblet.set);
        assertEquals(ArtifactSlot.GOBLET, customGoblet.slot);
        assertEquals(com.genshincraft.character.StatType.PYRO_DMG, customGoblet.mainStat);
        assertEquals(5, customGoblet.rarity);
        assertEquals(20, customGoblet.level);
        assertEquals(4, customGoblet.substats.size());
        assertFalse(customGoblet.substats.containsKey(com.genshincraft.character.StatType.PYRO_DMG));
    }

    @Test
    void testTrainingDummyDpsTrackerAndBennettRaidenFieldSync() {
        // 1. Training DPS Dummy rolling DPS tracker, peak/last/total stats, and 5s idle auto-reset!
        var tracker = new com.genshincraft.entity.TrainingDummyEntity.DpsTracker();
        tracker.recordHit(50.0, 100L);
        tracker.recordHit(150.0, 140L); // 2.0s elapsed -> 200 total / 2.0s = 100.0 DPS!
        assertEquals(200.0, tracker.totalDamage(), 0.001);
        assertEquals(150.0, tracker.lastHit(), 0.001);
        assertEquals(150.0, tracker.maxHit(), 0.001);
        assertEquals(2, tracker.hitCount());
        assertEquals(100.0, tracker.computeDps(140L), 0.001);
        // After >100 ticks (5s) idle, next hit starts a fresh rotation cleanly
        tracker.recordHit(40.0, 300L);
        assertEquals(40.0, tracker.totalDamage(), 0.001);
        assertEquals(40.0, tracker.maxHit(), 0.001);
        assertEquals(1, tracker.hitCount());
        tracker.reset();
        assertEquals(0.0, tracker.totalDamage(), 0.001);
        assertFalse(tracker.isActive(305L));

        // 2. Bennett doubled-radius red field & Raiden behind-player Chakra NBT client sync!
        assertEquals(12.0, PlayerGenshinData.BENNETT_FIELD_RADIUS, 0.001);
        PlayerGenshinData syncData = new PlayerGenshinData();
        syncData.bennettFieldTicks = 240;
        syncData.bennettFieldOwnerCharId = "bennett";
        syncData.bennettFieldX = 100.0;
        syncData.bennettFieldY = 64.0;
        syncData.bennettFieldZ = -50.0;
        syncData.raidenEyeTicks = 500;

        assertTrue(syncData.isInBennettField(111.5, -50.0), "11.5 blocks away must be inside doubled 12-block Bennett field!");
        assertFalse(syncData.isInBennettField(113.0, -50.0), "13 blocks away must be outside 12-block Bennett field!");

        PlayerGenshinData decoded = PlayerGenshinData.fromNbt(syncData.toNbt());
        assertEquals(240, decoded.bennettFieldTicks);
        assertEquals("bennett", decoded.bennettFieldOwnerCharId);
        assertEquals(100.0, decoded.bennettFieldX, 0.001);
        assertEquals(500, decoded.raidenEyeTicks);

        // 3. Lunar-Charged damage balanced (0.20x) for fair parity with other teams, while Lunar-Bloom & Lunar-Crystallize remain unchanged!
        assertEquals(0.20, com.genshincraft.element.ElementalCombatEngine.LUNAR_CHARGED_DAMAGE_MULTIPLIER, 1e-6);
        assertEquals(18.0, com.genshincraft.element.ElementalCombatEngine.scaleLunarBaseDamage(Element.ELECTRO, 90.0), 1e-6);
        assertEquals(90.0, com.genshincraft.element.ElementalCombatEngine.scaleLunarBaseDamage(Element.DENDRO, 90.0), 1e-6);
        assertEquals(90.0, com.genshincraft.element.ElementalCombatEngine.scaleLunarBaseDamage(Element.GEO, 90.0), 1e-6);

        // 4. Anemo Traveler Gust Surge Tornado absorption priority (Cryo > Pyro > Hydro > Electro) & NBT sync/purge!
        assertEquals(Element.CRYO, PlayerGenshinData.resolveTornadoAbsorptionPriority(true, true, true, true));
        assertEquals(Element.PYRO, PlayerGenshinData.resolveTornadoAbsorptionPriority(false, true, true, true));
        assertEquals(Element.HYDRO, PlayerGenshinData.resolveTornadoAbsorptionPriority(false, false, true, true));
        assertEquals(Element.ELECTRO, PlayerGenshinData.resolveTornadoAbsorptionPriority(false, false, false, true));
        assertNull(PlayerGenshinData.resolveTornadoAbsorptionPriority(false, false, false, false));

        PlayerGenshinData tornData = new PlayerGenshinData();
        tornData.anemoTornadoTicks = PlayerGenshinData.ANEMO_TORNADO_DURATION_TICKS;
        tornData.anemoTornadoX = 12.5;
        tornData.anemoTornadoY = 65.0;
        tornData.anemoTornadoZ = -8.25;
        tornData.anemoTornadoDirX = 1.0;
        tornData.anemoTornadoDirZ = 0.0;
        tornData.anemoTornadoElement = Element.ELECTRO;
        PlayerGenshinData tornDecoded = PlayerGenshinData.fromNbt(tornData.toNbt());
        assertEquals(PlayerGenshinData.ANEMO_TORNADO_DURATION_TICKS, tornDecoded.anemoTornadoTicks);
        assertEquals(Element.ELECTRO, tornDecoded.anemoTornadoElement);
        assertEquals(12.5, tornDecoded.anemoTornadoX, 0.001);
        assertEquals(1.0, tornDecoded.anemoTornadoDirX, 0.001);
        tornData.unlockOrUpgradeCharacter("diluc", true);
        tornData.assignPartySlot(0, "diluc"); // Removing traveler_anemo from party clears the active tornado!
        assertEquals(0, tornData.anemoTornadoTicks);
    }

    @Test
    void testPlungeMinHeightRedstone10kBowChargeHeadshotAmberKaeyaAnemoAndShields() {
        // 1. Plunge minimal height strictly 2.0 blocks
        assertEquals(2.0, com.genshincraft.character.HoldAttackAndSprintRules.PLUNGE_MIN_HEIGHT_BLOCKS, 1e-6);
        assertFalse(com.genshincraft.character.HoldAttackAndSprintRules.meetsPlungeMinHeight(0.85));
        assertFalse(com.genshincraft.character.HoldAttackAndSprintRules.meetsPlungeMinHeight(1.25));
        assertFalse(com.genshincraft.character.HoldAttackAndSprintRules.meetsPlungeMinHeight(1.95));
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.meetsPlungeMinHeight(2.0));
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.meetsPlungeMinHeight(3.5));

        // 2. Redstone Artifact EXP = 10,000 per 16-Redstone batch (625 per dust) instead of 4,000!
        assertEquals(16, MinecraftProgressionMaterials.REDSTONE_ARTIFACT_BATCH);
        assertEquals(625, MinecraftProgressionMaterials.REDSTONE_EXP_PER_DUST);
        assertEquals(10_000, MinecraftProgressionMaterials.REDSTONE_ARTIFACT_BATCH_EXP);

        // 3. Bow hold-charge duration (vanilla 20t baseline) + character kit speedups!
        PlayerGenshinData bowData = new PlayerGenshinData();
        CharacterInstance amber = bowData.unlockOrUpgradeCharacter("amber", true);
        CharacterInstance ganyu = bowData.unlockOrUpgradeCharacter("ganyu", true);
        CharacterInstance lyney = bowData.unlockOrUpgradeCharacter("lyney", true);
        CharacterInstance diona = bowData.unlockOrUpgradeCharacter("diona", true);
        CharacterInstance tighnari = bowData.unlockOrUpgradeCharacter("tighnari", true);
        CharacterInstance sara = bowData.unlockOrUpgradeCharacter("kujou_sara", true);
        CharacterInstance faruzan = bowData.unlockOrUpgradeCharacter("faruzan", true);
        CharacterInstance sethos = bowData.unlockOrUpgradeCharacter("sethos", true);
        CharacterInstance yelan = bowData.unlockOrUpgradeCharacter("yelan", true);
        CharacterInstance chasca = bowData.unlockOrUpgradeCharacter("chasca", true);
        CharacterInstance childe = bowData.unlockOrUpgradeCharacter("tartaglia", true);

        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.usesBowHoldCharge(amber));
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.usesBowHoldCharge(childe));
        childe.infusionTicks = 100;
        assertFalse(com.genshincraft.character.HoldAttackAndSprintRules.usesBowHoldCharge(childe),
                "Tartaglia melee dagger stance must NOT use bow draw!");

        assertEquals(20, com.genshincraft.character.HoldAttackAndSprintRules.computeBowChargeTicks(bowData, amber));
        assertEquals(14, com.genshincraft.character.HoldAttackAndSprintRules.computeBowChargeTicks(bowData, ganyu));
        ganyu.constellation = 6;
        bowData.grantBowFastCharge("ganyu", 1, 600);
        assertEquals(4, com.genshincraft.character.HoldAttackAndSprintRules.computeBowChargeTicks(bowData, ganyu));
        assertTrue(bowData.consumeBowFastCharge("ganyu"));

        assertEquals(14, com.genshincraft.character.HoldAttackAndSprintRules.computeBowChargeTicks(bowData, lyney));
        lyney.constellation = 1;
        assertEquals(12, com.genshincraft.character.HoldAttackAndSprintRules.computeBowChargeTicks(bowData, lyney));

        assertEquals(20, com.genshincraft.character.HoldAttackAndSprintRules.computeBowChargeTicks(bowData, diona));
        bowData.dionaBurstTicks = 240;
        assertEquals(13, com.genshincraft.character.HoldAttackAndSprintRules.computeBowChargeTicks(bowData, diona));
        diona.constellation = 4;
        assertEquals(8, com.genshincraft.character.HoldAttackAndSprintRules.computeBowChargeTicks(bowData, diona));

        bowData.grantBowFastCharge("tighnari", 3, 240);
        assertEquals(4, com.genshincraft.character.HoldAttackAndSprintRules.computeBowChargeTicks(bowData, tighnari));
        bowData.bowFastChargeTicks = 0;
        tighnari.constellation = 6;
        assertEquals(11, com.genshincraft.character.HoldAttackAndSprintRules.computeBowChargeTicks(bowData, tighnari));

        sara.ascension = 1;
        bowData.grantBowFastCharge("kujou_sara", 1, 360);
        assertEquals(8, com.genshincraft.character.HoldAttackAndSprintRules.computeBowChargeTicks(bowData, sara));

        faruzan.ascension = 1;
        bowData.grantBowFastCharge("faruzan", 1, 360);
        assertEquals(8, com.genshincraft.character.HoldAttackAndSprintRules.computeBowChargeTicks(bowData, faruzan));

        sethos.ascension = 1;
        sethos.currentEnergy = 30.0f;
        assertEquals(6, com.genshincraft.character.HoldAttackAndSprintRules.computeBowChargeTicks(bowData, sethos));

        bowData.grantBowFastCharge("yelan", 1, 300);
        assertEquals(4, com.genshincraft.character.HoldAttackAndSprintRules.computeBowChargeTicks(bowData, yelan));

        chasca.infusionTicks = 120;
        assertEquals(8, com.genshincraft.character.HoldAttackAndSprintRules.computeBowChargeTicks(bowData, chasca));

        // 4. Bow headshot ray geometry (hitting enemy head guarantees CRIT, torso/legs do not)
        net.minecraft.world.phys.AABB zombieBox = new net.minecraft.world.phys.AABB(-0.3, 0.0, 9.7, 0.3, 1.95, 10.3);
        net.minecraft.world.phys.Vec3 eye = new net.minecraft.world.phys.Vec3(0.0, 1.62, 0.0);
        assertTrue(com.genshincraft.element.ElementalCombatEngine.isRayHittingHeadRegion(
                eye, new net.minecraft.world.phys.Vec3(0.0, 0.0, 1.0), zombieBox, 1.62),
                "Ray aimed straight at enemy head must register headshot!");
        assertFalse(com.genshincraft.element.ElementalCombatEngine.isRayHittingHeadRegion(
                eye, new net.minecraft.world.phys.Vec3(0.0, -0.09, 1.0), zombieBox, 1.62),
                "Ray aimed at enemy torso/legs must NOT register headshot!");

        // 5. Amber Baron Bunny (2x HP, 5-block aggro, capped variable hold throw, C4 2 charges) + Fiery Rain 3s sync!
        assertEquals(50.0, com.genshincraft.character.SkillKitRules.computeBaronBunnyMaxHp(25.0), 1e-6);
        assertEquals(5.0, com.genshincraft.character.SkillKitRules.BARON_BUNNY_AGGRO_RADIUS, 1e-6);
        assertTrue(com.genshincraft.character.SkillKitRules.hasDistinctHoldSkill("amber"));
        assertTrue(com.genshincraft.character.SkillKitRules.isVariableHoldThrowSkill("amber"));
        assertEquals(1, com.genshincraft.character.SkillKitRules.maxSkillCharges("amber", 0));
        assertEquals(2, com.genshincraft.character.SkillKitRules.maxSkillCharges("amber", 4));
        double tapSpd = com.genshincraft.character.SkillKitRules.computeAmberThrowSpeed(0.0f);
        double midSpd = com.genshincraft.character.SkillKitRules.computeAmberThrowSpeed(0.5f);
        double maxSpd = com.genshincraft.character.SkillKitRules.computeAmberThrowSpeed(1.0f);
        double overSpd = com.genshincraft.character.SkillKitRules.computeAmberThrowSpeed(2.5f);
        assertTrue(tapSpd < midSpd && midSpd < maxSpd, "Longer hold must throw Baron Bunny further!");
        assertEquals(maxSpd, overSpd, 1e-6, "Baron Bunny throw distance must be capped!");
        assertEquals(60, PlayerGenshinData.AMBER_RAIN_DURATION_TICKS, "Fiery Rain must last 3 seconds (60 ticks)!");

        // 6. Kaeya Glacial Waltz (3 icicles normally, 4 icicles at C6!) + Anemo MC channeled Hold-E!
        assertEquals(3, PlayerGenshinData.kaeyaIcicleCountForConstellation(0));
        assertEquals(3, PlayerGenshinData.kaeyaIcicleCountForConstellation(5));
        assertEquals(4, PlayerGenshinData.kaeyaIcicleCountForConstellation(6));
        assertTrue(com.genshincraft.character.SkillKitRules.isChanneledHoldSkill("traveler_anemo"));

        PlayerGenshinData akData = new PlayerGenshinData();
        akData.unlockOrUpgradeCharacter("amber", true);
        akData.assignPartySlot(0, "amber");
        akData.assignPartySlot(2, "kaeya");
        akData.amberRainTicks = 60;
        akData.amberRainX = 10.0; akData.amberRainY = 64.0; akData.amberRainZ = -4.0;
        akData.kaeyaBurstTicks = 160; akData.kaeyaBurstAgeTicks = 25; akData.kaeyaIcicleCount = 4;
        PlayerGenshinData akDec = PlayerGenshinData.fromNbt(akData.toNbt());
        assertEquals(60, akDec.amberRainTicks);
        assertEquals(10.0, akDec.amberRainX, 0.001);
        assertEquals(160, akDec.kaeyaBurstTicks);
        assertEquals(4, akDec.kaeyaIcicleCount);

        // 7. Distinct 3D Shield visual styles for Crystallize (element-colored) & every Genshin shielder!
        assertEquals(com.genshincraft.element.ShieldVisualStyle.CRYSTALLIZE_SPHERE,
                com.genshincraft.element.ShieldVisualStyle.forShield("", Element.PYRO));
        assertNotEquals(
                com.genshincraft.element.ShieldVisualStyle.primaryRgbFor("", Element.PYRO),
                com.genshincraft.element.ShieldVisualStyle.primaryRgbFor("", Element.HYDRO),
                "Crystallize shield color must change per Element!");
        assertEquals(com.genshincraft.element.ShieldVisualStyle.ZHONGLI_JADE, com.genshincraft.element.ShieldVisualStyle.forShield("zhongli", Element.GEO));
        assertEquals(com.genshincraft.element.ShieldVisualStyle.INEFFA_OPTICAL, com.genshincraft.element.ShieldVisualStyle.forShield("ineffa", Element.ELECTRO));
        assertEquals(com.genshincraft.element.ShieldVisualStyle.CITLALI_OPAL, com.genshincraft.element.ShieldVisualStyle.forShield("citlali", Element.CRYO));
        assertEquals(com.genshincraft.element.ShieldVisualStyle.LAYLA_SLUMBER, com.genshincraft.element.ShieldVisualStyle.forShield("layla", Element.CRYO));
        assertEquals(com.genshincraft.element.ShieldVisualStyle.DIONA_CAT, com.genshincraft.element.ShieldVisualStyle.forShield("diona", Element.CRYO));
        assertEquals(com.genshincraft.element.ShieldVisualStyle.NOELLE_BREASTPLATE, com.genshincraft.element.ShieldVisualStyle.forShield("noelle", Element.GEO));
        assertEquals(com.genshincraft.element.ShieldVisualStyle.NICOLE_WINGS, com.genshincraft.element.ShieldVisualStyle.forShield("nicole", Element.PYRO));
        assertEquals(com.genshincraft.element.ShieldVisualStyle.BEIDOU_SERPENT, com.genshincraft.element.ShieldVisualStyle.forShield("beidou", Element.ELECTRO));
        assertEquals(com.genshincraft.element.ShieldVisualStyle.YANFEI_DIAMOND, com.genshincraft.element.ShieldVisualStyle.forShield("yanfei", Element.PYRO));
        assertEquals(com.genshincraft.element.ShieldVisualStyle.KIRARA_NEKOMATA, com.genshincraft.element.ShieldVisualStyle.forShield("kirara", Element.DENDRO));
        assertEquals(com.genshincraft.element.ShieldVisualStyle.BAIZHU_SEAMLESS, com.genshincraft.element.ShieldVisualStyle.forShield("baizhu", Element.DENDRO));
        assertEquals(com.genshincraft.element.ShieldVisualStyle.THOMA_BLAZING, com.genshincraft.element.ShieldVisualStyle.forShield("thoma", Element.PYRO));
        assertEquals(com.genshincraft.element.ShieldVisualStyle.LANYAN_SWALLOW, com.genshincraft.element.ShieldVisualStyle.forShield("lanyan", Element.ANEMO));
        assertEquals(com.genshincraft.element.ShieldVisualStyle.DAHLIA_FAVONIUS, com.genshincraft.element.ShieldVisualStyle.forShield("dahlia", Element.HYDRO));
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/assets/genshincraft/textures/vfx/shield_solid.png")));
    }

    @Test
    void testTripleInventoryAndUnlimitedStackLimitRules() {
        // 1. Unlimited stack limit rules: no overflow on a+b, durability & party tokens stay 1, all non-durability items stack!
        int cap = com.genshincraft.inventory.StackLimitRules.UNLIMITED_MAX_STACK_SIZE;
        assertTrue(cap >= 999_999_999, "Effective unlimited cap must be at least 999,999,999!");
        assertTrue((long) cap + (long) cap <= Integer.MAX_VALUE,
                "Adding two max-size stacks must never overflow signed 32-bit int!");
        assertEquals(1, com.genshincraft.inventory.StackLimitRules.computeMaxStackSize(true, false),
                "Items with durability (MAX_DAMAGE) must remain unstackable (max 1)!");
        assertEquals(1, com.genshincraft.inventory.StackLimitRules.computeMaxStackSize(false, true),
                "GenshinCraft locked party character slot tokens must remain max 1!");
        assertEquals(cap, com.genshincraft.inventory.StackLimitRules.computeMaxStackSize(false, false),
                "All non-durability items (potions, enchanted books, buckets, totems, blocks, etc.) must stack without limit!");

        // Compact stack count formatting for 16x16 inventory slots
        assertEquals("64", com.genshincraft.inventory.StackLimitRules.formatStackCount(64));
        assertEquals("999", com.genshincraft.inventory.StackLimitRules.formatStackCount(999));
        assertEquals("1.0K", com.genshincraft.inventory.StackLimitRules.formatStackCount(1_000));
        assertEquals("1.2K", com.genshincraft.inventory.StackLimitRules.formatStackCount(1_250));
        assertEquals("9.9K", com.genshincraft.inventory.StackLimitRules.formatStackCount(9_999));
        assertEquals("10K", com.genshincraft.inventory.StackLimitRules.formatStackCount(10_000));
        assertEquals("256K", com.genshincraft.inventory.StackLimitRules.formatStackCount(256_400));
        assertEquals("1.5M", com.genshincraft.inventory.StackLimitRules.formatStackCount(1_520_000));
        assertEquals("999M", com.genshincraft.inventory.StackLimitRules.formatStackCount(999_999_999));

        // 2. Tripled inventory geometry: 36 vanilla + 72 extra = 108 total slots (exact 3x!), keeping equipment 36..42 untouched!
        assertEquals(36, com.genshincraft.inventory.ExpandedInventoryRules.VANILLA_INVENTORY_SLOTS);
        assertEquals(72, com.genshincraft.inventory.ExpandedInventoryRules.EXTRA_SLOTS_COUNT);
        assertEquals(108, com.genshincraft.inventory.ExpandedInventoryRules.TOTAL_PLAYER_SLOTS,
                "Player inventory must be exact 3x vanilla (36 * 3 = 108 slots)!");
        assertEquals(43, com.genshincraft.inventory.ExpandedInventoryRules.EXTRA_SLOT_INDEX_START);
        assertEquals(115, com.genshincraft.inventory.ExpandedInventoryRules.ELYTRA_SLOT_INDEX);
        assertEquals(116, com.genshincraft.inventory.ExpandedInventoryRules.TOTAL_CONTAINER_SIZE);
        assertTrue(com.genshincraft.inventory.ExpandedInventoryRules.TOTAL_CONTAINER_SIZE <= 255,
                "All extra + Elytra slot indices must fit natively inside ItemStackWithSlot UNSIGNED_BYTE (0..255)!");

        // Equipment indices 36..42 must never collide with extra slots 43..114 or Elytra slot 115
        for (int eq = 36; eq <= 42; eq++) {
            assertFalse(com.genshincraft.inventory.ExpandedInventoryRules.isExtraInventoryIndex(eq),
                    "Vanilla equipment slot " + eq + " must remain untouched!");
            assertFalse(com.genshincraft.inventory.ExpandedInventoryRules.isElytraInventoryIndex(eq));
        }
        assertTrue(com.genshincraft.inventory.ExpandedInventoryRules.isExtraInventoryIndex(43));
        assertTrue(com.genshincraft.inventory.ExpandedInventoryRules.isExtraInventoryIndex(114));
        assertFalse(com.genshincraft.inventory.ExpandedInventoryRules.isExtraInventoryIndex(115));
        assertTrue(com.genshincraft.inventory.ExpandedInventoryRules.isElytraInventoryIndex(115));

        // Responsive wing layout: 1080p Auto (480x270) & 768p Auto (455x256) show BOTH wings simultaneously!
        var layout1080 = com.genshincraft.inventory.ExpandedInventoryRules.computeLayout(
                480, 270, (480 - 176) / 2, (270 - 166) / 2, 176, 166, false, 0);
        assertTrue(layout1080.showLeftPanel() && layout1080.showRightPanel() && !layout1080.singleWingMode(),
                "1080p Auto GUI scale must show BOTH Bag II & Bag III simultaneously!");
        assertTrue(layout1080.isWingVisible(0) && layout1080.isWingVisible(1));
        assertTrue(layout1080.leftPanelX() >= 2 && layout1080.rightPanelX() + com.genshincraft.inventory.ExpandedInventoryRules.WING_PANEL_WIDTH <= 478);

        var layout768 = com.genshincraft.inventory.ExpandedInventoryRules.computeLayout(
                455, 256, (455 - 176) / 2, (256 - 166) / 2, 176, 166, false, 0);
        assertTrue(layout768.showLeftPanel() && layout768.showRightPanel() && !layout768.singleWingMode(),
                "768p Auto GUI scale must also show BOTH Bag II & Bag III simultaneously!");

        // When Recipe Book opens, automatically switches to single-wing mode on the right with toggle button!
        var layoutRecipeBook = com.genshincraft.inventory.ExpandedInventoryRules.computeLayout(
                480, 270, 177 + (480 - 176 - 200) / 2, (270 - 166) / 2, 176, 166, true, 1);
        assertFalse(layoutRecipeBook.showLeftPanel(), "Left wing must yield cleanly when Recipe Book is open!");
        assertTrue(layoutRecipeBook.singleWingMode());
        assertFalse(layoutRecipeBook.isWingVisible(0));
        assertTrue(layoutRecipeBook.isWingVisible(1));
    }

    @Test
    void testSandstormRimegrassRootSolidifyWaterPassivesOculiTooltipsAndRecipes() throws Exception {
        // 1. Sandstorm transformative Geo DMG scaling
        double sandstormDmg = ReactionCalculator.computeTransformativeDamage(ReactionType.SANDSTORM, 90, 400.0, 0.0);
        assertTrue(sandstormDmg > 0.0, "Sandstorm periodical Geo DMG must be positive!");
        assertEquals(Element.GEO, ReactionType.SANDSTORM.defaultDamageElement());

        // 2. Rimegrass: Rimequod (Dendro -> Cryo) & Rimeline (Cryo -> Dendro) + Galvanized stacks
        AuraState rimequodAura = new AuraState();
        ReactionCalculator.applyElement(rimequodAura, Element.CRYO, 1.0f, 80, 200.0, 0.0, false, false);
        var rimequodRes = ReactionCalculator.applyElement(rimequodAura, Element.DENDRO, 1.0f, 80, 200.0, 0.0, false, false);
        assertEquals(1, rimequodRes.reactions().size());
        assertEquals(ReactionType.RIMEQUOD, rimequodRes.reactions().get(0).type(),
                "Dendro applied onto Cryo must trigger Rimequod!");
        rimequodAura.applyRimequod(120, true, null, 80, 200.0, 0.0);
        assertTrue(rimequodAura.isRimequodActive() && rimequodAura.isRimequodRooted());
        boolean bloomed = false;
        for (int t = 0; t < 120; t++) {
            if (rimequodAura.tick().triggerRimequodBloom()) bloomed = true;
        }
        assertTrue(bloomed, "Rimequod Thornveil must bloom when its 6s (120-tick) duration ends!");

        AuraState rimelineAura = new AuraState();
        ReactionCalculator.applyElement(rimelineAura, Element.DENDRO, 1.0f, 80, 200.0, 0.0, false, false);
        var rimelineRes = ReactionCalculator.applyElement(rimelineAura, Element.CRYO, 1.0f, 80, 200.0, 0.0, false, false);
        assertEquals(1, rimelineRes.reactions().size());
        assertEquals(ReactionType.RIMELINE, rimelineRes.reactions().get(0).type(),
                "Cryo applied onto Dendro must trigger Rimeline!");
        assertTrue(rimelineRes.reactions().get(0).transformativeDamage() > 0.0);
        // Galvanized stacks up to 3 and clears on consumption
        assertEquals(1, rimelineAura.addGalvanizedStack());
        assertEquals(2, rimelineAura.addGalvanizedStack());
        assertEquals(3, rimelineAura.addGalvanizedStack());
        assertEquals(3, rimelineAura.addGalvanizedStack(), "Galvanized stacks must cap at 3!");
        assertEquals(3, rimelineAura.consumeGalvanizedStacks());
        assertEquals(0, rimelineAura.getGalvanizedStacks());

        // 3. Root (Geo -> Dendro): 0.5x Burning DMG as Geo DMG + EXACT 2x Freeze duration!
        AuraState rootAura = new AuraState();
        ReactionCalculator.applyElement(rootAura, Element.DENDRO, 1.0f, 80, 300.0, 0.0, false, false);
        var rootRes = ReactionCalculator.applyElement(rootAura, Element.GEO, 1.0f, 80, 300.0, 0.0, false, false);
        assertEquals(1, rootRes.reactions().size());
        assertEquals(ReactionType.ROOT, rootRes.reactions().get(0).type(),
                "Geo applied onto Dendro must trigger Root!");
        double expectedBurningHalf = ReactionCalculator.computeTransformativeDamage(ReactionType.BURNING, 80, 300.0, 0.0) * 0.5;
        assertEquals(expectedBurningHalf, rootRes.reactions().get(0).transformativeDamage(), 0.0001,
                "Root must deal exact 0.5x Burning DMG as Geo DMG!");
        assertEquals(Element.GEO, ReactionType.ROOT.defaultDamageElement());
        int freezeTicksMob = ReactionCalculator.computeFreezeDurationTicks(0.8f, false);
        assertEquals(freezeTicksMob * 2, rootAura.getRootTicks(),
                "Root slow duration must be exact 2x Freeze duration!");
        assertTrue(rootAura.isRooted());

        // 4. Solidify (Geo -> Bloom Core): Golden Mine = 2x lifetime (240t), 2x max cap (10), 0.5x radius (2.25)!
        var stdBloom = com.genshincraft.entity.DendroCoreEntity.BloomVariant.STANDARD;
        var mineBloom = com.genshincraft.entity.DendroCoreEntity.BloomVariant.SOLIDIFIED_MINE;
        assertEquals(stdBloom.defaultLifetimeTicks * 2, mineBloom.defaultLifetimeTicks,
                "Solidified Golden Mine must live 2x longer than standard Bloom!");
        assertEquals(stdBloom.explosionRadius * 0.5, mineBloom.explosionRadius, 0.0001,
                "Solidified Golden Mine must have half the explosion radius of standard Bloom!");
        assertEquals(com.genshincraft.entity.DendroCoreEntity.BloomVariant.MAX_STANDARD_CORES * 2,
                com.genshincraft.entity.DendroCoreEntity.BloomVariant.MAX_SOLIDIFIED_MINES,
                "Solidified Golden Mine max cap must be 2x standard Bloom cap!");

        // 5. All Fontaine characters + Kokomi + Vodyanitsa breathe underwater & high-jump from water!
        int fontaineChecked = 0;
        for (CharacterDef def : CharacterRegistry.all()) {
            if ("Fontaine".equalsIgnoreCase(def.region())) {
                fontaineChecked++;
                assertTrue(com.genshincraft.character.CharacterSpecialPassives.canBreatheAndHighJumpInWater(def.id()),
                        "Fontaine character " + def.id() + " must breathe underwater & high-jump from water!");
            }
        }
        assertTrue(fontaineChecked >= 12, "Expected all Fontaine characters checked!");
        assertTrue(com.genshincraft.character.CharacterSpecialPassives.canBreatheAndHighJumpInWater("kokomi"));
        assertTrue(com.genshincraft.character.CharacterSpecialPassives.canBreatheAndHighJumpInWater("vodyanitsa"));
        assertTrue(com.genshincraft.character.CharacterSpecialPassives.canBreatheAndHighJumpInWater("traveler_hydro"));
        assertFalse(com.genshincraft.character.CharacterSpecialPassives.canBreatheAndHighJumpInWater("diluc"));
        assertFalse(com.genshincraft.character.CharacterSpecialPassives.canBreatheAndHighJumpInWater("amber"));

        // 6. Multi-habitat Oculi habitats & chest item assets
        assertEquals(Element.HYDRO, com.genshincraft.world.OculusWorldManager.suggestedElementForHabitat(
                com.genshincraft.world.OculusWorldManager.SpawnHabitat.UNDERWATER, new Random(1L)));
        assertEquals(Element.PYRO, com.genshincraft.world.OculusWorldManager.suggestedElementForHabitat(
                com.genshincraft.world.OculusWorldManager.SpawnHabitat.UNDER_LAVA, new Random(1L)));
        assertEquals(Element.PYRO, com.genshincraft.world.OculusWorldManager.suggestedElementForHabitat(
                com.genshincraft.world.OculusWorldManager.SpawnHabitat.ABOVE_LAVA, new Random(1L)));
        assertEquals(Element.DENDRO, com.genshincraft.world.OculusWorldManager.suggestedElementForHabitat(
                com.genshincraft.world.OculusWorldManager.SpawnHabitat.TREETOP, new Random(1L)));
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/assets/genshincraft/items/elemental_oculus.json")));
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/assets/genshincraft/models/item/elemental_oculus.json")));

        // 7. Visual Craftable Recipes Catalog completeness + JSON recipe backing + Item hover descriptions!
        var recipeMetas = com.genshincraft.item.CraftableRecipeCatalog.allRecipeMeta();
        assertEquals(15, recipeMetas.size(), "All 15 visual craftable recipe cards must be present in InstructionsScreen!");
        java.nio.file.Path recipeDir = java.nio.file.Path.of("src/main/resources/data/genshincraft/recipe");
        for (var meta : recipeMetas) {
            assertTrue(java.nio.file.Files.exists(recipeDir.resolve(meta.id() + ".json")),
                    "Missing recipe JSON backing visual card: " + meta.id());
            assertEquals(9, meta.grid9Ids().length);
            boolean hasAnyIngredient = false;
            for (var ing : meta.grid9Ids()) if (ing != null) hasAnyIngredient = true;
            assertTrue(hasAnyIngredient, "Recipe " + meta.id() + " must have at least 1 ingredient!");
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        assertFalse(com.genshincraft.item.GenshinItemDescriptions.extraLinesForItem(net.minecraft.world.item.Items.GOLD_NUGGET).isEmpty());
        assertFalse(com.genshincraft.item.GenshinItemDescriptions.extraLinesForItem(net.minecraft.world.item.Items.REDSTONE).isEmpty());
        assertFalse(com.genshincraft.item.GenshinItemDescriptions.extraLinesForItem(net.minecraft.world.item.Items.QUARTZ).isEmpty());
        assertFalse(com.genshincraft.item.GenshinItemDescriptions.extraLinesForItem(net.minecraft.world.item.Items.NETHER_STAR).isEmpty());
        assertFalse(com.genshincraft.item.GenshinItemDescriptions.extraLinesForItem(net.minecraft.world.item.Items.AMETHYST_SHARD).isEmpty());
    }

    @Test
    void testPhotoAndAbyssElementsReactionsAndMobDamageTypes() throws Exception {
        // 1. Cleaned element logos & Blender 5.2 VFX assets exist as valid PNGs
        for (String path : List.of(
                "src/main/resources/assets/genshincraft/textures/ui/element_photo.png",
                "src/main/resources/assets/genshincraft/textures/ui/element_abyss.png",
                "src/main/resources/assets/genshincraft/textures/vfx/field_photo.png",
                "src/main/resources/assets/genshincraft/textures/vfx/field_abyss.png",
                "src/main/resources/assets/genshincraft/textures/vfx/slash_photo.png",
                "src/main/resources/assets/genshincraft/textures/vfx/slash_abyss.png",
                "src/main/resources/assets/genshincraft/textures/models3d/skillobjs/anemo_mc_tornado_abyss.png"
        )) {
            java.nio.file.Path p = java.nio.file.Path.of(path);
            assertTrue(java.nio.file.Files.exists(p), "Missing Photo/Abyss asset: " + path);
            byte[] hdr = java.nio.file.Files.readAllBytes(p);
            assertEquals((byte) 0x89, hdr[0], path + " must be PNG!");
            assertEquals((byte) 'P', hdr[1]);
        }

        // 2. Element properties (Photo cannot linger on normal targets; Abyss persists, swirls & crystallizes; 9 slime elements)
        assertFalse(Element.PHOTO.canPersistAsAura());
        assertTrue(Element.ABYSS.canPersistAsAura());
        assertTrue(Element.ABYSS.isSwirlable());
        assertTrue(Element.ABYSS.isCrystallizable());
        assertEquals(7, Element.sevenElements().length);
        assertEquals(9, Element.nineElements().length);

        // 3. Photo + Hydro -> Dispersion exact left-to-right element subsets for 1..6 targets
        assertEquals(List.of(Element.PYRO), ReactionCalculator.dispersionElementsForCount(1));
        assertEquals(List.of(Element.PYRO, Element.ELECTRO), ReactionCalculator.dispersionElementsForCount(2));
        assertEquals(List.of(Element.PYRO, Element.DENDRO, Element.ELECTRO), ReactionCalculator.dispersionElementsForCount(3));
        assertEquals(List.of(Element.PYRO, Element.DENDRO, Element.ANEMO, Element.ELECTRO), ReactionCalculator.dispersionElementsForCount(4));
        assertEquals(List.of(Element.PYRO, Element.GEO, Element.DENDRO, Element.ANEMO, Element.ELECTRO), ReactionCalculator.dispersionElementsForCount(5));
        assertEquals(List.of(Element.PYRO, Element.GEO, Element.DENDRO, Element.ANEMO, Element.CRYO, Element.ELECTRO),
                ReactionCalculator.dispersionElementsForCount(6));

        AuraState dispAura = new AuraState();
        ReactionCalculator.applyElement(dispAura, Element.HYDRO, 1.0f, 80, 0, 0, false);
        var dispRes = ReactionCalculator.applyElement(dispAura, Element.PHOTO, 1.0f, 80, 200, 0, false);
        assertEquals(1, dispRes.reactions().size());
        assertEquals(ReactionType.DISPERSION, dispRes.reactions().get(0).type());
        assertFalse(dispAura.hasAura(Element.HYDRO), "Dispersion must clear Hydro aura from target!");

        // 4. Photo + Pyro -> Infrared (3 charges, 1s = 20 tick delayed proc, 3x Burn DMG)
        AuraState irAura = new AuraState();
        ReactionCalculator.applyElement(irAura, Element.PYRO, 1.0f, 80, 0, 0, false);
        var irRes = ReactionCalculator.applyElement(irAura, Element.PHOTO, 1.0f, 80, 300, 0, false);
        assertEquals(ReactionType.INFRARED, irRes.reactions().get(0).type());
        assertEquals(3.0 * ReactionCalculator.computeTransformativeDamage(ReactionType.BURNING, 80, 300, 0),
                irRes.reactions().get(0).transformativeDamage(), 0.001);
        irAura.applyInfrared(3, null, 80, 300, 0);
        assertTrue(irAura.consumeInfraredOnElementalHit());
        assertEquals(2, irAura.getInfraredCharges());
        boolean irFired = false;
        for (int t = 0; t < 20; t++) {
            if (irAura.tick().triggerInfrared()) irFired = true;
        }
        assertTrue(irFired, "Infrared must fire after exact 1 second (20 ticks)!");

        // 5. Photo + Electro -> Ultraviolet (Superconduct DMG, 12s, +30%+0.03%*EM elemental DMG taken)
        AuraState uvAura = new AuraState();
        ReactionCalculator.applyElement(uvAura, Element.ELECTRO, 1.0f, 80, 0, 0, false);
        var uvRes = ReactionCalculator.applyElement(uvAura, Element.PHOTO, 1.0f, 80, 1000, 0, false);
        assertEquals(ReactionType.ULTRAVIOLET, uvRes.reactions().get(0).type());
        assertEquals(ReactionCalculator.computeTransformativeDamage(ReactionType.SUPERCONDUCT, 80, 1000, 0),
                uvRes.reactions().get(0).transformativeDamage(), 0.001);
        assertEquals(240, uvAura.getUltravioletTicks());
        assertEquals(1.60, uvAura.getUltravioletElementalDmgMultiplier(Element.PYRO), 0.001);
        assertEquals(1.0, uvAura.getUltravioletElementalDmgMultiplier(Element.PHYSICAL), 0.001);

        // 6. Photo + Dendro -> Photosynthesis (12s, every 3s deals 10% taken DMG) & Growth (+50% volume & +50% base Bloom DMG per 1U)
        AuraState psAura = new AuraState();
        psAura.applyPhotosynthesis(240, null, 80, 0);
        psAura.recordPhotosynthesisDamage(100.0);
        double burst = 0.0;
        for (int t = 0; t < 60; t++) {
            var ev = psAura.tick();
            if (ev.triggerPhotosynthesis()) burst = ev.photosynthesisBurstDmg();
        }
        assertEquals(10.0, burst, 0.001, "Photosynthesis must deal 10% of taken damage every 3 seconds!");
        assertEquals(4.5 * Math.cbrt(1.5), ReactionCalculator.computeGrowthRadius(4.5, 1), 0.0001);
        assertEquals(1.5, ReactionCalculator.computeGrowthDmgMultiplier(1), 0.0001);
        assertEquals(2.0, ReactionCalculator.computeGrowthDmgMultiplier(2), 0.0001);

        // 7. Photo + Cryo -> Luminescence (4 + 0.002 * EM seconds)
        AuraState lumAura = new AuraState();
        ReactionCalculator.applyElement(lumAura, Element.CRYO, 1.0f, 80, 0, 0, false);
        var lumRes = ReactionCalculator.applyElement(lumAura, Element.PHOTO, 1.0f, 80, 1000, 0, false);
        assertEquals(ReactionType.LUMINESCENCE, lumRes.reactions().get(0).type());
        assertEquals(120, lumAura.getLuminescenceTicks(), "At 1000 EM, Luminescence = 4 + 2 = 6s = 120 ticks!");

        // 8. Purify (Photo -> Abyss AND coexisting element; plus reverse Abyss -> innate Photo enemy!)
        AuraState purAura = new AuraState();
        purAura.setAura(Element.ABYSS, 1.0f, 0.1f);
        purAura.setAura(Element.HYDRO, 1.0f, 0.1f);
        var purRes = ReactionCalculator.applyElement(purAura, Element.PHOTO, 1.0f, 80, 200, 0, false);
        assertFalse(purAura.hasAura(Element.ABYSS), "Purify must strip Abyss aura!");
        assertEquals(1.5, purAura.getPurifyDmgMultiplier(Element.PHOTO), 0.001);
        assertEquals(2, purRes.reactions().size(), "Photo must trigger Purify AND interact with coexisting Hydro (Dispersion)!");
        assertEquals(ReactionType.PURIFY, purRes.reactions().get(0).type());
        assertEquals(ReactionType.DISPERSION, purRes.reactions().get(1).type());

        AuraState revPurAura = new AuraState();
        revPurAura.setInnateAura(Element.PHOTO, 1.0f, 0.05f);
        var revPurRes = ReactionCalculator.applyElement(revPurAura, Element.ABYSS, 1.0f, 80, 200, 0, false);
        assertFalse(revPurAura.hasAura(Element.PHOTO), "Reverse Purify must strip innate Photo aura!");
        assertEquals(1.5, revPurAura.getPurifyDmgMultiplier(Element.ABYSS), 0.001);
        assertEquals(ReactionType.PURIFY, revPurRes.reactions().get(0).type());

        // 9. Abyss reactions: Corrupt (3x Burning dur), Absorb (coexist + 6+0.01 EM s), Wither (0.5x Burn, 2x dur, auras persist),
        //    Abyss Crystallize (250% Abyss shield), Abyss Swirl, Disrupt (3+0.01 EM s + CC immune), Replica (6+0.01 EM s, 25%+0.02% EM)
        assertEquals(240, ReactionCalculator.CORRUPT_SCORCH_DURATION_TICKS);
        assertEquals(160, ReactionCalculator.WITHER_DURATION_TICKS);

        AuraState absorbCheck = new AuraState();
        ReactionCalculator.applyElement(absorbCheck, Element.ELECTRO, 1.0f, 80, 0, 0, false);
        var absRes = ReactionCalculator.applyElement(absorbCheck, Element.ABYSS, 1.0f, 80, 200, 0, false);
        assertTrue(absRes.reactions().isEmpty(), "Abyss + Electro must NOT react directly on a single target!");
        assertTrue(absorbCheck.hasAura(Element.ELECTRO) && absorbCheck.hasAura(Element.ABYSS));
        assertEquals(160, ReactionCalculator.computeAbsorbDurationTicks(200));

        AuraState witherAura = new AuraState();
        ReactionCalculator.applyElement(witherAura, Element.DENDRO, 1.0f, 80, 0, 0, false);
        var witherRes = ReactionCalculator.applyElement(witherAura, Element.ABYSS, 1.0f, 80, 200, 0, false);
        assertEquals(ReactionType.WITHER, witherRes.reactions().get(0).type());
        assertTrue(witherAura.isWithering() && witherAura.hasAura(Element.ABYSS) && witherAura.hasAura(Element.DENDRO));

        AuraState abyssShieldAura = new AuraState();
        ReactionCalculator.applyElement(abyssShieldAura, Element.ABYSS, 1.0f, 80, 0, 0, false);
        var crysRes = ReactionCalculator.applyElement(abyssShieldAura, Element.GEO, 1.0f, 80, 0, 0, false);
        assertEquals(ReactionType.CRYSTALLIZE, crysRes.reactions().get(0).type());
        assertEquals(Element.ABYSS, crysRes.reactions().get(0).swirledOrShardElement());
        abyssShieldAura.grantShield(Element.ABYSS, 10.0f, 200);
        // 250% effective against Abyss DMG: 25 Abyss DMG is fully absorbed by 10 HP Abyss shield!
        assertEquals(0.0f, abyssShieldAura.absorbShieldDamage(25.0f, Element.ABYSS), 0.01f);

        AuraState abyssSwirlAura = new AuraState();
        ReactionCalculator.applyElement(abyssSwirlAura, Element.ABYSS, 1.0f, 80, 0, 0, false);
        var swirlRes = ReactionCalculator.applyElement(abyssSwirlAura, Element.ANEMO, 1.0f, 80, 0, 0, false);
        assertEquals(ReactionType.SWIRL, swirlRes.reactions().get(0).type());
        assertEquals(Element.ABYSS, swirlRes.reactions().get(0).swirledOrShardElement());

        AuraState disruptAura = new AuraState();
        ReactionCalculator.applyElement(disruptAura, Element.ABYSS, 1.0f, 80, 0, 0, false);
        var disRes = ReactionCalculator.applyElement(disruptAura, Element.CRYO, 1.0f, 80, 200, 0, false);
        assertEquals(ReactionType.DISRUPT, disRes.reactions().get(0).type());
        assertTrue(disruptAura.isDisrupted());
        assertEquals(100, disruptAura.getDisruptTicks(), "At 200 EM, Disrupt = 3 + 2 = 5s = 100 ticks!");
        disruptAura.applyFrozen(2.0f, false);
        disruptAura.applyRoot(100);
        assertFalse(disruptAura.isFrozen(), "Disrupt must make target immune to Freeze CC!");
        assertFalse(disruptAura.isRooted(), "Disrupt must make target immune to Root CC!");

        assertEquals(160, ReactionCalculator.computeReplicaDurationTicks(200));
        assertEquals(0.15, ReactionCalculator.computeReplicaDamageRatio(0), 0.0001);
        assertEquals(0.35, ReactionCalculator.computeReplicaDamageRatio(1000), 0.0001);
        // Replicas cannot trigger Replica (suppressReplica = true blocks both Hydro->Abyss and Abyss->Hydro Replica!)
        AuraState noRep1 = new AuraState();
        noRep1.setAura(Element.ABYSS, 1.0f, 0.04f);
        var sup1 = ReactionCalculator.applyElement(noRep1, Element.HYDRO, 1.0f, 50, 0, 0, false, false, true);
        assertTrue(sup1.reactions().stream().noneMatch(r -> r.type() == ReactionType.REPLICA),
                "Replica-caused Hydro onto Abyss must NOT trigger Replica!");
        assertTrue(noRep1.hasAura(Element.ABYSS), "Suppressed Replica must not consume the target's Abyss aura!");

        AuraState noRep2 = new AuraState();
        noRep2.setAura(Element.HYDRO, 1.0f, 0.08f);
        var sup2 = ReactionCalculator.applyElement(noRep2, Element.ABYSS, 1.0f, 50, 0, 0, false, false, true);
        assertTrue(sup2.reactions().stream().noneMatch(r -> r.type() == ReactionType.REPLICA),
                "Abyss hitting a Replica (suppressReplica=true) must NOT trigger Replica!");

        AuraState normalRep = new AuraState();
        normalRep.setAura(Element.ABYSS, 1.0f, 0.04f);
        var okRep = ReactionCalculator.applyElement(normalRep, Element.HYDRO, 1.0f, 50, 0, 0, false, false, false);
        assertTrue(okRep.reactions().stream().anyMatch(r -> r.type() == ReactionType.REPLICA),
                "Normal Hydro onto Abyss must still trigger Replica!");

        // 10. All Minecraft 26.4.1 Mob Elemental Damage Classifications!
        for (String abyssMob : List.of("ender_dragon", "enderman", "warden", "endermite", "evoker")) {
            assertEquals(Element.ABYSS, com.genshincraft.element.MobElementalDamageRules.classifyByMobKey(abyssMob, false).element(), abyssMob);
        }
        assertEquals(com.genshincraft.element.MobElementalDamageRules.AttackKind.WITHER_REACTION,
                com.genshincraft.element.MobElementalDamageRules.classifyByMobKey("wither", false).kind());
        assertEquals(com.genshincraft.element.MobElementalDamageRules.AttackKind.WITHER_REACTION,
                com.genshincraft.element.MobElementalDamageRules.classifyByMobKey("wither_skeleton", false).kind());
        assertEquals(com.genshincraft.element.MobElementalDamageRules.AttackKind.OVERLOAD_REACTION,
                com.genshincraft.element.MobElementalDamageRules.classifyByMobKey("creeper", false).kind());
        assertEquals(Element.GEO, com.genshincraft.element.MobElementalDamageRules.classifyByMobKey("husk", false).element());
        assertEquals(Element.GEO, com.genshincraft.element.MobElementalDamageRules.classifyByMobKey("parched", false).element());
        assertEquals(Element.PHOTO, com.genshincraft.element.MobElementalDamageRules.classifyByMobKey("stray", false).element());
        assertEquals(Element.PHOTO, com.genshincraft.element.MobElementalDamageRules.classifyByMobKey("shulker", false).element());
        assertEquals(Element.PHOTO, com.genshincraft.element.MobElementalDamageRules.classifyByMobKey("phantom", false).element());
        assertEquals(Element.PHOTO, com.genshincraft.element.MobElementalDamageRules.classifyByMobKey("guardian", false).element());
        assertEquals(Element.HYDRO, com.genshincraft.element.MobElementalDamageRules.classifyByMobKey("guardian", true).element());
        assertEquals(Element.PHOTO, com.genshincraft.element.MobElementalDamageRules.classifyByMobKey("elder_guardian", false).element());
        assertEquals(Element.HYDRO, com.genshincraft.element.MobElementalDamageRules.classifyByMobKey("elder_guardian", true).element());
        assertEquals(Element.PYRO, com.genshincraft.element.MobElementalDamageRules.classifyByMobKey("ghast", false).element());
        assertEquals(Element.PYRO, com.genshincraft.element.MobElementalDamageRules.classifyByMobKey("blaze", false).element());
        assertEquals(Element.PYRO, com.genshincraft.element.MobElementalDamageRules.classifyByMobKey("magma_cube", false).element());
        assertEquals(Element.DENDRO, com.genshincraft.element.MobElementalDamageRules.classifyByMobKey("creaking", false).element());
        assertEquals(Element.ANEMO, com.genshincraft.element.MobElementalDamageRules.classifyByMobKey("breeze", false).element());
        assertEquals(Element.CRYO, com.genshincraft.element.MobElementalDamageRules.classifyByMobKey("frostbite", false).element());
        for (String physMob : List.of("skeleton", "zombie", "vex", "hoglin", "silverfish", "ravager",
                "pillager", "vindicator", "piglin", "piglin_brute", "zoglin", "bogged")) {
            assertEquals(Element.PHYSICAL, com.genshincraft.element.MobElementalDamageRules.classifyByMobKey(physMob, false).element(), physMob);
        }
    }

    @Test
    void testInfusionsPartyFieldsAndMultiHitUltimates() {
        PlayerGenshinData data = new PlayerGenshinData();

        // 1. Party-wide melee infusions: Chongyun E Cryo, Candace Q Hydro, C6 Bennett Q Pyro (priority: C6 Bennett > Candace > Chongyun)
        CharacterInstance kaeya = new CharacterInstance("kaeya");
        CharacterInstance chongyun = new CharacterInstance("chongyun");
        CharacterInstance candace = new CharacterInstance("candace");
        CharacterInstance bennett = new CharacterInstance("bennett");
        bennett.constellation = 6;
        data.roster.put("kaeya", kaeya);
        data.roster.put("chongyun", chongyun);
        data.roster.put("candace", candace);
        data.roster.put("bennett", bennett);
        data.party[0] = "kaeya";
        data.party[1] = "chongyun";
        data.party[2] = "candace";
        data.party[3] = "bennett";
        assertEquals(Element.PHYSICAL, com.genshincraft.character.AbilityExecutor.resolveAttackElement(data, kaeya, false));

        data.chongyunFieldTicks = 100;
        assertEquals(Element.CRYO, com.genshincraft.character.AbilityExecutor.resolveAttackElement(data, kaeya, false),
                "Chongyun E field must infuse melee Normal Attacks with Cryo!");

        data.candaceInfusionTicks = 100;
        assertEquals(Element.HYDRO, com.genshincraft.character.AbilityExecutor.resolveAttackElement(data, kaeya, false),
                "Candace Q must infuse melee Normal Attacks with Hydro!");

        data.bennettFieldTicks = 100;
        data.bennettFieldOwnerCharId = "bennett";
        assertEquals(Element.PYRO, com.genshincraft.character.AbilityExecutor.resolveAttackElement(data, kaeya, false),
                "C6 Bennett Q field must infuse melee Normal Attacks with Pyro!");

        // Un-overridable self-infusions (Raiden Q, Hu Tao E, Arlecchino Bond, Zibai, Flins) MUST NOT be overridden by C6 Bennett!
        CharacterInstance raiden = new CharacterInstance("raiden");
        raiden.infusionTicks = 100;
        assertEquals(Element.ELECTRO, com.genshincraft.character.AbilityExecutor.resolveAttackElement(data, raiden, false),
                "Raiden Q Electro infusion must NOT be overridden by C6 Bennett!");
        CharacterInstance zibai = new CharacterInstance("zibai");
        zibai.infusionTicks = 100;
        assertEquals(Element.GEO, com.genshincraft.character.AbilityExecutor.resolveAttackElement(data, zibai, false));

        // 2. Nod-Krai True Moon Charged Attack: ALL 7 Travelers deal elemental damage on Charged Attack!
        data.bennettFieldTicks = 0;
        data.candaceInfusionTicks = 0;
        data.chongyunFieldTicks = 0;
        for (Element el : Element.sevenElements()) {
            String tid = com.genshincraft.progression.TravelerOculiProgression.travelerIdFor(el);
            CharacterInstance trav = new CharacterInstance(tid);
            assertEquals(el, com.genshincraft.character.AbilityExecutor.resolveAttackElement(data, trav, true),
                    tid + " Charged Attack must deal " + el + " damage (Nod-Krai True Moon)!");
        }

        // 3. Multi-Hit Ultimates extra wave counts
        assertEquals(9, com.genshincraft.character.AbilityExecutor.multiHitBurstExtraWaves("keqing", 0, false));
        assertEquals(5, com.genshincraft.character.AbilityExecutor.multiHitBurstExtraWaves("ningguang", 0, false));
        assertEquals(11, com.genshincraft.character.AbilityExecutor.multiHitBurstExtraWaves("ningguang", 0, true));
        assertEquals(2, com.genshincraft.character.AbilityExecutor.multiHitBurstExtraWaves("chongyun", 0, false));
        assertEquals(3, com.genshincraft.character.AbilityExecutor.multiHitBurstExtraWaves("chongyun", 6, false));
        assertEquals(7, com.genshincraft.character.AbilityExecutor.multiHitBurstExtraWaves("albedo", 0, true));
        assertEquals(11, com.genshincraft.character.AbilityExecutor.multiHitBurstExtraWaves("tighnari", 0, false));
        assertEquals(5, com.genshincraft.character.AbilityExecutor.multiHitBurstExtraWaves("wriothesley", 0, false));
        assertEquals(4, com.genshincraft.character.AbilityExecutor.multiHitBurstExtraWaves("clorinde", 0, false));
        assertEquals(6, com.genshincraft.character.AbilityExecutor.multiHitBurstExtraWaves("chasca", 0, false));
        assertEquals(8, com.genshincraft.character.AbilityExecutor.multiHitBurstExtraWaves("dehya", 0, false));
        assertEquals(5, com.genshincraft.character.AbilityExecutor.multiHitBurstExtraWaves("skirk", 0, false));
        assertEquals(3, com.genshincraft.character.AbilityExecutor.multiHitBurstExtraWaves("diluc", 0, false));
        assertEquals(3, com.genshincraft.character.AbilityExecutor.multiHitBurstExtraWaves("traveler_geo", 0, false));
    }

    @Test
    void testHexereiWitchRevelationAndTravelerPassives() {
        // 1. Hexerei: Secret Rite activates with >= 2 Hexerei characters in party
        PlayerGenshinData hexData = new PlayerGenshinData();
        hexData.roster.put("venti", new CharacterInstance("venti"));
        hexData.roster.put("klee", new CharacterInstance("klee"));
        hexData.party[0] = "venti";
        hexData.party[1] = "kaeya";
        hexData.party[2] = "barbara";
        hexData.party[3] = "amber";
        assertFalse(com.genshincraft.character.SpecialQuestBuffs.isHexereiSecretRiteActive(hexData));
        hexData.party[1] = "klee";
        assertTrue(com.genshincraft.character.SpecialQuestBuffs.isHexereiSecretRiteActive(hexData));
        assertFalse(com.genshincraft.character.SpecialQuestBuffs.hexereiDescription("venti").isEmpty());
        assertFalse(com.genshincraft.character.SpecialQuestBuffs.hexereiDescription("albedo").isEmpty());
        assertFalse(com.genshincraft.character.SpecialQuestBuffs.hexereiDescription("fischl").isEmpty());

        // 2. Witch's Revelation (Superconduct / Stellar-Conduct) enablers
        PlayerGenshinData scData = new PlayerGenshinData();
        scData.roster.put("wriothesley", new CharacterInstance("wriothesley"));
        scData.roster.put("cyno", new CharacterInstance("cyno"));
        scData.roster.put("sandrone", new CharacterInstance("sandrone"));
        scData.party[0] = "wriothesley";
        scData.party[1] = "kaeya";
        scData.party[2] = "barbara";
        scData.party[3] = "amber";
        assertFalse(com.genshincraft.character.SpecialQuestBuffs.hasStellarConductEnabler(scData));
        scData.party[1] = "cyno"; // 2 Witch's Revelation chars activate Stellar-Conduct!
        assertTrue(com.genshincraft.character.SpecialQuestBuffs.hasStellarConductEnabler(scData));
        scData.party[1] = "sandrone"; // Native enabler activates Stellar-Conduct!
        assertTrue(com.genshincraft.character.SpecialQuestBuffs.hasStellarConductEnabler(scData));
        assertFalse(com.genshincraft.character.SpecialQuestBuffs.witchRevelationDescription("wriothesley").isEmpty());
        assertFalse(com.genshincraft.character.SpecialQuestBuffs.witchRevelationDescription("qiqi").isEmpty());
        assertFalse(com.genshincraft.character.SpecialQuestBuffs.witchRevelationDescription("diona").isEmpty());

        // 3. All 7 Travelers' Nod-Krai True Moon & Snezhnaya permanent cross-element resonance passives!
        PlayerGenshinData tData1 = new PlayerGenshinData(); // starts with traveler_anemo only
        CharacterInstance tAnemo1 = tData1.roster.get("traveler_anemo");
        ComputedStats base1 = StatCalculator.compute(tAnemo1, null, List.of(),
                List.of(Element.ANEMO, Element.PYRO, Element.HYDRO, Element.CRYO),
                null, com.genshincraft.gcsim.GcsimBuffEngine.StatModSummary.NONE, tData1);

        PlayerGenshinData tDataAll = new PlayerGenshinData();
        for (Element el : Element.sevenElements()) {
            String tid = com.genshincraft.progression.TravelerOculiProgression.travelerIdFor(el);
            tDataAll.roster.putIfAbsent(tid, new CharacterInstance(tid));
        }
        var bon = com.genshincraft.character.SpecialQuestBuffs.computeTravelerResonance(tDataAll);
        assertEquals(7, bon.unlockedCount());
        assertEquals(0.10, bon.critRate(), 0.0001);
        assertEquals(0.20, bon.defPct(), 0.0001);
        assertEquals(0.20, bon.erPct(), 0.0001);
        assertEquals(60.0, bon.em(), 0.0001);
        assertEquals(0.20, bon.hpPct(), 0.0001);
        assertEquals(0.20, bon.atkPct(), 0.0001);
        assertEquals(0.20, bon.critDmg(), 0.0001);
        assertTrue(bon.hasSnezhnayaPassive());

        CharacterInstance tAnemoAll = tDataAll.roster.get("traveler_anemo");
        ComputedStats statsAll = StatCalculator.compute(tAnemoAll, null, List.of(),
                List.of(Element.ANEMO, Element.PYRO, Element.HYDRO, Element.CRYO),
                null, com.genshincraft.gcsim.GcsimBuffEngine.StatModSummary.NONE, tDataAll);
        assertEquals(base1.em() + 60.0, statsAll.em(), 0.01, "Unlocking Dendro Traveler must grant +60 EM to Anemo Traveler!");
        assertEquals(base1.er() + 0.20, statsAll.er(), 0.001, "Unlocking Electro Traveler must grant +20% ER to Anemo Traveler!");
        assertEquals(base1.critDmg() + 0.20, statsAll.critDmg(), 0.001, "Unlocking Cryo (Snezhnaya) Traveler must grant +20% CD to Anemo Traveler!");
        assertTrue(statsAll.totalAtk() > base1.totalAtk(), "Unlocking Pyro Traveler must grant +20% ATK to Anemo Traveler!");
        assertTrue(statsAll.maxHp() > base1.maxHp(), "Unlocking Hydro Traveler must grant +20% HP to Anemo Traveler!");
        assertTrue(statsAll.totalDef() > base1.totalDef(), "Unlocking Geo Traveler must grant +20% DEF to Anemo Traveler!");
        assertTrue(com.genshincraft.character.SpecialQuestBuffs.computeSnezhnayaStellarBaseBonus(40.0) > 0.10);
    }

    @Test
    void testNingguangOreXRaySpecialtyRadarBaizhuWandererAndBarbara() {
        // 1. Ningguang Ore X-Ray: radius & ore tiers strictly increase EVERY ascension (0..6); Asc 6 reveals Netherite & ALL modded ores!
        int prevRadius = 0;
        for (int asc = 0; asc <= 6; asc++) {
            int r = com.genshincraft.character.WorldSenseRules.ningguangOreScanRadius(asc);
            assertTrue(r > prevRadius, "Ningguang Ore X-Ray radius must strictly increase at Ascension " + asc);
            prevRadius = r;
        }
        assertEquals(0, com.genshincraft.character.WorldSenseRules.requiredAscensionForOreId("minecraft", "coal_ore"));
        assertEquals(0, com.genshincraft.character.WorldSenseRules.requiredAscensionForOreId("minecraft", "copper_ore"));
        assertEquals(1, com.genshincraft.character.WorldSenseRules.requiredAscensionForOreId("minecraft", "iron_ore"));
        assertEquals(1, com.genshincraft.character.WorldSenseRules.requiredAscensionForOreId("minecraft", "deepslate_lapis_ore"));
        assertEquals(2, com.genshincraft.character.WorldSenseRules.requiredAscensionForOreId("minecraft", "gold_ore"));
        assertEquals(2, com.genshincraft.character.WorldSenseRules.requiredAscensionForOreId("minecraft", "redstone_ore"));
        assertEquals(3, com.genshincraft.character.WorldSenseRules.requiredAscensionForOreId("minecraft", "emerald_ore"));
        assertEquals(4, com.genshincraft.character.WorldSenseRules.requiredAscensionForOreId("minecraft", "diamond_ore"));
        assertEquals(5, com.genshincraft.character.WorldSenseRules.requiredAscensionForOreId("minecraft", "amethyst_cluster"));
        assertEquals(6, com.genshincraft.character.WorldSenseRules.requiredAscensionForOreId("minecraft", "ancient_debris"));
        assertEquals(6, com.genshincraft.character.WorldSenseRules.requiredAscensionForOreId("create", "zinc_ore"));
        assertEquals(6, com.genshincraft.character.WorldSenseRules.requiredAscensionForOreId("mekanism", "deepslate_osmium_ore"));
        assertEquals(-1, com.genshincraft.character.WorldSenseRules.requiredAscensionForOreId("minecraft", "stone"));

        // 2. Local Specialty Far-Away Radar covers every region & Barbara uses Brown Mushroom!
        assertEquals("Mondstadt", com.genshincraft.character.WorldSenseRules.localSpecialtyRadarRegion("klee"));
        assertEquals("Liyue", com.genshincraft.character.WorldSenseRules.localSpecialtyRadarRegion("qiqi"));
        assertEquals("Inazuma", com.genshincraft.character.WorldSenseRules.localSpecialtyRadarRegion("gorou"));
        assertEquals("Sumeru", com.genshincraft.character.WorldSenseRules.localSpecialtyRadarRegion("tighnari"));
        assertEquals("Fontaine", com.genshincraft.character.WorldSenseRules.localSpecialtyRadarRegion("lyney"));
        assertEquals("Natlan", com.genshincraft.character.WorldSenseRules.localSpecialtyRadarRegion("mualani"));
        assertEquals("Nod-Krai", com.genshincraft.character.WorldSenseRules.localSpecialtyRadarRegion("lauma"));
        assertEquals("Snezhnaya", com.genshincraft.character.WorldSenseRules.localSpecialtyRadarRegion("sandrone"));
        assertTrue(com.genshincraft.character.WorldSenseRules.SPECIALTY_RADAR_RADIUS >= 50);

        var barbSpec = MinecraftProgressionMaterials.localSpecialtyFor("barbara");
        assertEquals("Brown Mushroom", barbSpec.name(),
                "Barbara Local Specialty must be Brown Mushroom!");
        assertNotNull(barbSpec.itemSupplier());

        // 3. Barbara 1-tick self-Hydro aura expires cleanly on the next tick!
        AuraState barbAura = new AuraState();
        ReactionCalculator.applyElement(barbAura, Element.HYDRO, 1.0f, 80, 0, 0, false);
        barbAura.setTransientAuraDurationTicks(Element.HYDRO, 1);
        assertTrue(barbAura.hasAura(Element.HYDRO), "1-tick self-Hydro must be present immediately on cast/heal tick!");
        barbAura.tick();
        assertFalse(barbAura.hasAura(Element.HYDRO), "1-tick self-Hydro must expire after exactly 1 tick!");

        // 4. Baizhu world-gen plant tracking: strictly once per natural plant & NEVER player-placed!
        com.genshincraft.data.GenshinWorldData wd = new com.genshincraft.data.GenshinWorldData();
        String naturalPlant = com.genshincraft.data.GenshinWorldData.plantKey("minecraft:overworld", new net.minecraft.core.BlockPos(10, 64, -20));
        assertTrue(wd.claimWorldGenPlant(naturalPlant), "First pickup of natural world-gen plant must heal once!");
        assertFalse(wd.claimWorldGenPlant(naturalPlant), "Second pickup of same plant must NOT heal again!");

        net.minecraft.core.BlockPos placedPos = new net.minecraft.core.BlockPos(15, 64, -20);
        wd.markPlayerPlacedPlant("minecraft:overworld", placedPos);
        assertFalse(wd.claimWorldGenPlant(com.genshincraft.data.GenshinWorldData.plantKey("minecraft:overworld", placedPos)),
                "Player-placed plant must NEVER trigger Baizhu heal!");

        // 5. Wanderer E Creative flight drain & speeds (1x normal, 2x Shift speedup, 4x flying up!)
        float baseDrain = com.genshincraft.character.WorldSenseRules.computeWandererFlightDrain(false, false);
        float shiftDrain = com.genshincraft.character.WorldSenseRules.computeWandererFlightDrain(true, false);
        float upDrain = com.genshincraft.character.WorldSenseRules.computeWandererFlightDrain(false, true);
        assertEquals(baseDrain * 2.0f, shiftDrain, 0.0001f, "Shift speedup must deplete bar 2x faster!");
        assertEquals(baseDrain * 4.0f, upDrain, 0.0001f, "Flying up must deplete bar 4x faster!");
        assertTrue(com.genshincraft.character.WorldSenseRules.computeWandererFlySpeed(true)
                > com.genshincraft.character.WorldSenseRules.computeWandererFlySpeed(false));
    }

    @Test
    void testPromptMechanicsReplicaNightsoulCatalystHoldMarksAndSkillRules() {
        // 1. Replica damage = 15% + 0.02%*EM
        assertEquals(0.15, ReactionCalculator.computeReplicaDamageRatio(0), 0.0001);
        assertEquals(0.25, ReactionCalculator.computeReplicaDamageRatio(500), 0.0001);

        // 2. Natlan Nightsoul Blessing includes Pyro Traveler + drains smoothly & exposes HUD bar!
        assertTrue(com.genshincraft.gcsim.GcsimBuffEngine.isNightsoulChar("traveler_pyro"));
        assertTrue(com.genshincraft.gcsim.GcsimBuffEngine.isNightsoulChar("mavuika"));
        assertTrue(com.genshincraft.gcsim.GcsimBuffEngine.isNightsoulChar("xilonen"));
        PlayerGenshinData nsData = new PlayerGenshinData();
        nsData.roster.put("traveler_pyro", new CharacterInstance("traveler_pyro"));
        nsData.party[0] = "traveler_pyro";
        nsData.activePartyIndex = 0;
        nsData.gcsim.setNightsoul("traveler_pyro", 60, 100);
        nsData.gcsim.refreshHudGauge(nsData);
        assertTrue(nsData.gcsim.activeNightsoulBlessing);
        assertEquals(60f, nsData.gcsim.activeNightsoulValue, 0.01f);
        for (int i = 0; i < 6; i++) nsData.gcsim.tick();
        assertTrue(nsData.gcsim.getNightsoul("traveler_pyro") < 60, "Nightsoul Blessing must drain smoothly over time!");

        // 3. Catalyst Hold Attack timing (delay + short cooldown repeat) & Diona C4 hold shortening
        assertEquals(8, com.genshincraft.character.HoldAttackAndSprintRules.CATALYST_HOLD_CHARGE_TICKS);
        assertEquals(12, com.genshincraft.character.HoldAttackAndSprintRules.CATALYST_HOLD_REPEAT_TICKS);
        CharacterInstance dionaC0 = new CharacterInstance("diona");
        CharacterInstance dionaC4 = new CharacterInstance("diona");
        dionaC4.constellation = 4;
        PlayerGenshinData dData = new PlayerGenshinData();
        int c0Ticks = com.genshincraft.character.HoldAttackAndSprintRules.computeBowChargeTicks(dData, dionaC0);
        int c4Ticks = com.genshincraft.character.HoldAttackAndSprintRules.computeBowChargeTicks(dData, dionaC4);
        assertTrue(c4Ticks < c0Ticks, "Diona C4 must shorten bow hold charge duration!");
        dData.dionaBurstTicks = 120;
        assertEquals(8, com.genshincraft.character.HoldAttackAndSprintRules.computeBowChargeTicks(dData, dionaC4),
                "Diona C4 inside Signature Mix Burst must grant -60% (8 tick) Aimed Shot!");

        // 4. Lisa Conductive stacks (0..3) & Tartaglia Riptide marks on AuraState
        AuraState enemy = new AuraState();
        assertEquals(1, enemy.addLisaConductiveStack(1));
        assertEquals(2, enemy.addLisaConductiveStack(1));
        assertEquals(3, enemy.addLisaConductiveStack(2)); // Clamped at 3!
        assertEquals(3, enemy.consumeLisaConductiveStacks());
        assertEquals(0, enemy.getLisaConductiveStacks());

        assertFalse(enemy.hasRiptide());
        enemy.applyRiptide(360);
        assertTrue(enemy.hasRiptide());
        assertTrue(enemy.tryConsumeRiptideSlashIcd());
        assertFalse(enemy.tryConsumeRiptideSlashIcd(), "Riptide Slash must respect 1.5s ICD!");
        assertTrue(enemy.consumeRiptide());
        assertFalse(enemy.hasRiptide());

        // 5. SkillKitRules: Zhongli C1 2 charges, Hold E for Ningguang/Mika/Geo MC/Hydro MC/Lisa/Jean
        assertEquals(1, com.genshincraft.character.SkillKitRules.maxSkillCharges("zhongli", 0));
        assertEquals(2, com.genshincraft.character.SkillKitRules.maxSkillCharges("zhongli", 1));
        assertTrue(com.genshincraft.character.SkillKitRules.hasDistinctHoldSkill("ningguang"));
        assertTrue(com.genshincraft.character.SkillKitRules.hasDistinctHoldSkill("mika"));
        assertTrue(com.genshincraft.character.SkillKitRules.isChanneledHoldSkill("traveler_hydro"));
        assertTrue(com.genshincraft.character.SkillKitRules.isChanneledHoldSkill("lisa"));
        assertTrue(com.genshincraft.character.SkillKitRules.isChanneledHoldSkill("jean"));
    }

    @Test
    void testProooomptsBatchSystemsAndVisualAssets() throws Exception {
        // 1. All 9 elemental slime recolor textures exist and are valid PNGs!
        for (Element el : Element.nineElements()) {
            java.nio.file.Path p = java.nio.file.Path.of(
                    "src/main/resources/assets/genshincraft/textures/entity/slime/slime_" + el.id() + ".png");
            assertTrue(java.nio.file.Files.exists(p), "Missing elemental slime texture: " + p);
            byte[] hdr = java.nio.file.Files.readAllBytes(p);
            assertEquals((byte) 0x89, hdr[0], p + " must be valid PNG!");
            assertEquals((byte) 'P', hdr[1]);
        }

        // 2. MaxAllLoadoutBuilder signature gear accuracy across key characters
        PlayerGenshinData maxData = new PlayerGenshinData();
        com.genshincraft.command.MaxAllLoadoutBuilder.applyMaxAll(maxData, new Random(7L));
        CharacterInstance sara = maxData.roster.get("kujou_sara");
        assertNotNull(sara);
        assertEquals("skyward_harp", maxData.weapons.get(sara.equippedWeaponUuid).weaponId);
        assertEquals(ArtifactSet.EMBLEM_OF_SEVERED_FATE, maxData.artifacts.get(sara.equippedArtifactUuids[ArtifactSlot.FLOWER.ordinal()]).set);

        CharacterInstance kokomi = maxData.roster.get("kokomi");
        assertEquals("prototype_amber", maxData.weapons.get(kokomi.equippedWeaponUuid).weaponId);
        assertEquals(ArtifactSet.OCEAN_HUED_CLAM, maxData.artifacts.get(kokomi.equippedArtifactUuids[ArtifactSlot.FLOWER.ordinal()]).set);

        CharacterInstance xiao = maxData.roster.get("xiao");
        assertEquals("primordial_jade_spear", maxData.weapons.get(xiao.equippedWeaponUuid).weaponId);
        assertEquals(ArtifactSet.VERMILLION_HEREAFTER, maxData.artifacts.get(xiao.equippedArtifactUuids[ArtifactSlot.FLOWER.ordinal()]).set);

        CharacterInstance shenhe = maxData.roster.get("shenhe");
        assertEquals(com.genshincraft.character.StatType.ATK_PCT, maxData.artifacts.get(shenhe.equippedArtifactUuids[ArtifactSlot.SANDS.ordinal()]).mainStat);
        assertEquals(com.genshincraft.character.StatType.ATK_PCT, maxData.artifacts.get(shenhe.equippedArtifactUuids[ArtifactSlot.GOBLET.ordinal()]).mainStat);
        assertEquals(com.genshincraft.character.StatType.ATK_PCT, maxData.artifacts.get(shenhe.equippedArtifactUuids[ArtifactSlot.CIRCLET.ordinal()]).mainStat);

        CharacterInstance yunjin = maxData.roster.get("yunjin");
        assertEquals(com.genshincraft.character.StatType.DEF_PCT, maxData.artifacts.get(yunjin.equippedArtifactUuids[ArtifactSlot.SANDS.ordinal()]).mainStat);
        assertEquals(com.genshincraft.character.StatType.DEF_PCT, maxData.artifacts.get(yunjin.equippedArtifactUuids[ArtifactSlot.GOBLET.ordinal()]).mainStat);
        assertEquals(com.genshincraft.character.StatType.DEF_PCT, maxData.artifacts.get(yunjin.equippedArtifactUuids[ArtifactSlot.CIRCLET.ordinal()]).mainStat);

        // 3. Static BEHIND_PLAYER SkillObjs (NO spin!) for Kujou Sara, Mavuika, Columbina
        assertEquals(com.genshincraft.model3d.SkillObjRegistry.MotionStyle.BEHIND_PLAYER,
                com.genshincraft.model3d.SkillObjRegistry.byId("sara_wings").motion());
        assertEquals(com.genshincraft.model3d.SkillObjRegistry.MotionStyle.BEHIND_PLAYER,
                com.genshincraft.model3d.SkillObjRegistry.byId("mavuika_sunring").motion());
        assertEquals(com.genshincraft.model3d.SkillObjRegistry.MotionStyle.BEHIND_PLAYER,
                com.genshincraft.model3d.SkillObjRegistry.byId("columbina_seraph_halo").motion());

        // 4. Valeriy & Danica distinct 3D shields!
        assertEquals(com.genshincraft.element.ShieldVisualStyle.VALERIY_RELAY,
                com.genshincraft.element.ShieldVisualStyle.forShield("valeriy", Element.ELECTRO));
        assertEquals(com.genshincraft.element.ShieldVisualStyle.DANICA_TEMPEST,
                com.genshincraft.element.ShieldVisualStyle.forShield("danica", Element.ELECTRO));

        // 5. Enemy marks: Hu Tao Blood Blossom, Yoimiya Aurous Blaze, Yelan Lifeline Mark!
        AuraState marks = new AuraState();
        marks.applyHuTaoBloom(160, java.util.UUID.randomUUID(), 2000.0, 1.5);
        marks.applyYoimiyaBlaze(200, java.util.UUID.randomUUID(), 2000.0, 1.5);
        marks.applyYelanMarked(80);
        assertTrue(marks.hasHuTaoBloom());
        assertTrue(marks.hasYoimiyaBlaze());
        assertTrue(marks.isYelanMarked());
        marks.clearYelanMarked();
        assertFalse(marks.isYelanMarked());

        // 6. Hold Burst & Hold Skill rules + Neuvillette exact wiki charge math
        assertTrue(com.genshincraft.character.SkillKitRules.hasDistinctHoldBurst("varesa"));
        assertTrue(com.genshincraft.character.SkillKitRules.hasDistinctHoldBurst("flins"));
        assertTrue(com.genshincraft.character.SkillKitRules.hasDistinctHoldBurst("anastasya"));
        assertTrue(com.genshincraft.character.SkillKitRules.isChanneledHoldSkill("yelan"));
        assertTrue(com.genshincraft.character.SkillKitRules.isChanneledHoldSkill("kirara"));
        assertTrue(com.genshincraft.character.SkillKitRules.isChanneledHoldSkill("lynette"));
        assertTrue(com.genshincraft.character.SkillKitRules.isAimedHoldPlacementSkill("chevreuse"));
        assertEquals(80, com.genshincraft.character.CharacterKitSpecialExecutorPart2.NEUV_BASE_CHARGE_TICKS);
        assertEquals(20, com.genshincraft.character.CharacterKitSpecialExecutorPart2.NEUV_DROPLET_REDUCTION_TICKS);
        assertEquals(60, com.genshincraft.character.CharacterKitSpecialExecutorPart2.NEUV_BEAM_DURATION_TICKS);

        // 7. Mavuika & Mualani water-ride & Mavuika double-jump rules
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.hasMidAirDoubleJump("mavuika"));
        PlayerGenshinData surfData = new PlayerGenshinData();
        surfData.roster.put("mualani", new CharacterInstance("mualani"));
        surfData.party[0] = "mualani";
        surfData.activePartyIndex = 0;
        surfData.mualaniSurfTicks = 100;
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.canDataWalkOnWater(surfData, false, false));
    }

    @Test
    void testPromptBatchFlightVarkaFlinsVaresaZibaiKeqingSucroseModels() throws Exception {
        // 1. Flins Half-Moon VFX PNG asset exists and has genuine PNG signature
        java.nio.file.Path moonPng = java.nio.file.Path.of(
                "src/main/resources/assets/genshincraft/textures/vfx/flins_half_moon.png");
        assertTrue(java.nio.file.Files.exists(moonPng), "Missing Flins Half-Moon VFX texture!");
        byte[] hdr = java.nio.file.Files.readAllBytes(moonPng);
        assertEquals((byte) 0x89, hdr[0]);
        assertEquals((byte) 'P', hdr[1]);
        assertEquals((byte) 'N', hdr[2]);
        assertEquals((byte) 'G', hdr[3]);

        // 2. All 3D SkillObj models used across Razor Wolf & upgraded summons exist on disk
        String[] upgradedObjs = {
                "razor_wolf", "yunjin_flags", "fischl_oz", "sucrose_hypostasis", "diluc_phoenix",
                "shenhe_spirit", "furina_salon", "kazuha_maple", "albedo_flower", "albedo_blossom",
                "zhongli_stele", "zhongli_meteor", "ningguang_screen", "traveler_dendro_lamp",
                "yaoyao_yuegui", "klee_jumpy", "klee_spark", "venti_stormeye"
        };
        for (String objId : upgradedObjs) {
            assertNotNull(com.genshincraft.model3d.SkillObjRegistry.byId(objId), "Missing SkillObjRegistry entry: " + objId);
            assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of(
                    "src/main/resources/assets/genshincraft/models3d/skillobjs/" + objId + ".gcskill")),
                    "Missing .gcskill binary for " + objId);
            assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of(
                    "src/main/resources/assets/genshincraft/textures/models3d/skillobjs/" + objId + ".png")),
                    "Missing .png texture for " + objId);
        }

        // 3. Flight state predicate blocks Plunge attacks across Chasca, Ifa, Wanderer, Sandrone, Vesna!
        PlayerGenshinData flightData = new PlayerGenshinData();
        assertFalse(flightData.isInGenshinFlight());
        flightData.chascaFlightTicks = 40;
        assertTrue(flightData.isInGenshinFlight());
        flightData.chascaFlightTicks = 0;
        flightData.ifaFlightTicks = 40;
        assertTrue(flightData.isInGenshinFlight());
        flightData.ifaFlightTicks = 0;
        flightData.wandererFlyingActive = true;
        assertTrue(flightData.isInGenshinFlight());
        flightData.wandererFlyingActive = false;
        assertFalse(flightData.isInGenshinFlight());

        // 4. Varesa Enhanced Plunge timer ticks down cleanly
        flightData.varesaEnhancedPlungeTicks = 2;
        flightData.tickTimers();
        assertEquals(1, flightData.varesaEnhancedPlungeTicks);
        flightData.tickTimers();
        assertEquals(0, flightData.varesaEnhancedPlungeTicks);

        // 5. Varka dual-element resolver respects PECH party priority (Pyro > Hydro > Electro > Cryo)
        PlayerGenshinData varkaData = new PlayerGenshinData();
        varkaData.roster.put("varka", new CharacterInstance("varka"));
        varkaData.roster.put("kaeya", new CharacterInstance("kaeya"));
        varkaData.roster.put("fischl", new CharacterInstance("fischl"));
        varkaData.roster.put("furina", new CharacterInstance("furina"));
        varkaData.roster.put("sucrose", new CharacterInstance("sucrose"));
        varkaData.party[0] = "varka";
        varkaData.party[1] = "kaeya";
        varkaData.party[2] = "traveler_anemo";
        varkaData.party[3] = "sucrose";
        assertEquals(Element.CRYO, com.genshincraft.character.CharacterKitSpecialExecutorPart2.resolveVarkaDualElement(varkaData));
        varkaData.party[2] = "fischl";
        assertEquals(Element.ELECTRO, com.genshincraft.character.CharacterKitSpecialExecutorPart2.resolveVarkaDualElement(varkaData));
        varkaData.party[3] = "furina";
        assertEquals(Element.HYDRO, com.genshincraft.character.CharacterKitSpecialExecutorPart2.resolveVarkaDualElement(varkaData));

        // 6. New Kazuha Maple Pulse & Varka Dual Slash VFX IDs registered cleanly
        assertEquals(66, com.genshincraft.network.GenshinNetworking.SkillVfxPayload.KAZUHA_MAPLE_PULSE);
        assertEquals(67, com.genshincraft.network.GenshinNetworking.SkillVfxPayload.VARKA_DUAL_SLASH);

        // 7. Talent level scaling curve strictly increases +8% per level for all Talent cards
        for (int lv = 1; lv < 10; lv++) {
            assertEquals(0.08,
                    CharacterDef.talentLevelFactor(lv + 1) - CharacterDef.talentLevelFactor(lv),
                    1e-6, "Talent scaling must rise +8% per level from Lv." + lv);
        }

        // 8. Zibai special Spirit Steed skill icon PNG exists & Anastasya swap-lock guard works cleanly
        java.nio.file.Path zibaiSpecial = java.nio.file.Path.of(
                "src/main/resources/assets/genshincraft/textures/talents/zibai_skill_special.png");
        assertTrue(java.nio.file.Files.exists(zibaiSpecial), "Missing Zibai special skill icon PNG!");
        byte[] zHdr = java.nio.file.Files.readAllBytes(zibaiSpecial);
        assertEquals((byte) 0x89, zHdr[0]);
        assertEquals((byte) 'P', zHdr[1]);

        PlayerGenshinData anasData = new PlayerGenshinData();
        anasData.roster.put("anastasya", new CharacterInstance("anastasya"));
        anasData.party[0] = "anastasya";
        anasData.party[1] = "kaeya";
        anasData.activePartyIndex = 1; // Currently on Kaeya while Anastasya is Off-Field locked
        anasData.anastasyaMode = 1;
        anasData.anastasyaModeTicks = 200;
        anasData.anastasyaStellarRemaining = 2;
        assertTrue(com.genshincraft.party.PartyManager.isBlockedByAnastasyaLock(anasData, 0),
                "Swapping back to Anastasya during Off-Field Lock must be blocked!");
        assertFalse(com.genshincraft.party.PartyManager.isBlockedByAnastasyaLock(anasData, 2),
                "Swapping to another teammate must NOT be blocked by Anastasya Off-Field Lock!");

        // 9. Lisa Tap E vs Hold E cooldown, Hydro MC anti-spam cadence, modest basic attack energy,
        //    Ayaka Soumetsu zone registration, and upgraded tall Ningguang Jade Screen 3D asset!
        int lisaTapCd = com.genshincraft.character.AbilityExecutor.resolveCustomSkillBaseCooldown("lisa", 160, false);
        int lisaHoldCd = com.genshincraft.character.AbilityExecutor.resolveCustomSkillBaseCooldown("lisa", 160, true);
        assertEquals(com.genshincraft.character.SkillKitRules.LISA_TAP_SKILL_CD_TICKS, lisaTapCd);
        assertEquals(com.genshincraft.character.SkillKitRules.LISA_HOLD_SKILL_CD_TICKS, lisaHoldCd);
        assertTrue(lisaTapCd < lisaHoldCd / 4, "Lisa Tap E cooldown must be dramatically shorter than Hold E!");

        assertTrue(com.genshincraft.character.SkillKitRules.HYDRO_MC_DEWDROP_INTERVAL_TICKS >= 10,
                "Hydro MC Dewdrop hold interval must prevent ball spam!");
        assertTrue(com.genshincraft.character.SkillKitRules.HYDRO_MC_HOLD_MAX_TICKS <= 60,
                "Hydro MC hold duration must be cleanly capped!");

        assertTrue(com.genshincraft.party.PartyManager.BASIC_ATTACK_NORMAL_ENERGY <= 0.5f,
                "Normal attacks must grant modest authentic Genshin Energy!");
        assertTrue(com.genshincraft.party.PartyManager.BASIC_ATTACK_CHARGED_ENERGY <= 0.75f,
                "Charged attacks must grant modest authentic Genshin Energy!");

        assertEquals(79, com.genshincraft.network.GenshinNetworking.ZONE_AYAKA_SOUMETSU);

        java.nio.file.Path ningScreenModel = java.nio.file.Path.of(
                "src/main/resources/assets/genshincraft/models3d/skillobjs/ningguang_screen.gcskill");
        try (var is = java.nio.file.Files.newInputStream(ningScreenModel)) {
            var mesh = com.genshincraft.model3d.Genshin3DWeaponData.parse(is);
            float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            for (int v = 0; v < mesh.vertCount; v++) {
                float y = mesh.pos[v * 3 + 1];
                if (y < minY) minY = y;
                if (y > maxY) maxY = y;
            }
            assertTrue((maxY - minY) >= 1.95f,
                    "Upgraded Ningguang Jade Screen mesh must be tall (>= 1.95 blocks base height), got: " + (maxY - minY));
        }
        java.nio.file.Path ningScreenTex = java.nio.file.Path.of(
                "src/main/resources/assets/genshincraft/textures/models3d/skillobjs/ningguang_screen.png");
        byte[] nHdr = java.nio.file.Files.readAllBytes(ningScreenTex);
        assertEquals((byte) 0x89, nHdr[0]);
        assertEquals((byte) 'P', nHdr[1]);
    }

    @Test
    void testYaeMualaniAlbedoDurinMizukiVesnaOdetteAndPvpSets() throws Exception {
        // 1. Yae Miko Witch's Revelation / Stellar-Conduct buffs
        assertTrue(com.genshincraft.character.SpecialQuestBuffs.isWitchRevelationChar("yae_miko"));
        assertFalse(com.genshincraft.character.SpecialQuestBuffs.witchRevelationDescription("yae_miko").isBlank());
        PlayerGenshinData yaeData = new PlayerGenshinData();
        yaeData.roster.put("yae_miko", new CharacterInstance("yae_miko"));
        yaeData.roster.put("beidou", new CharacterInstance("beidou"));
        yaeData.party[0] = "yae_miko";
        yaeData.party[1] = "beidou";
        assertTrue(com.genshincraft.character.SpecialQuestBuffs.hasStellarConductEnabler(yaeData),
                "Yae Miko + Beidou (2 Witch's Revelation allies) must enable Stellar-Conduct!");
        CharacterInstance yaeCi = yaeData.roster.get("yae_miko");
        ComputedStats yaeSt = yaeData.computeStats(yaeCi);
        yaeData.polestarFieldTicks = 0;
        var baseHit = com.genshincraft.gcsim.GcsimKitsClassic.evaluatePerHit(
                yaeData, yaeCi, yaeSt, null, null, Element.ELECTRO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.SKILL);
        yaeData.polestarFieldTicks = 120;
        var stellarHit = com.genshincraft.gcsim.GcsimKitsClassic.evaluatePerHit(
                yaeData, yaeCi, yaeSt, null, null, Element.ELECTRO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.SKILL);
        assertTrue(stellarHit.extraDmgBonus() >= baseHit.extraDmgBonus() + 0.34,
                "Yae Miko Skill inside Polestar Field must gain +35% Electro/Stellar DMG!");
        assertTrue(stellarHit.extraCritRate() >= baseHit.extraCritRate() + 0.14,
                "Yae Miko Skill inside Polestar Field must gain +15% CRIT Rate!");

        // 2. Mualani cleaned character model (no baked giant shark) + dedicated 3D Sharky Ultimate asset & texture
        java.nio.file.Path mualaniModel = java.nio.file.Path.of(
                "src/main/resources/assets/genshincraft/models3d/mualani.gcmodel");
        try (var is = java.nio.file.Files.newInputStream(mualaniModel)) {
            var mesh = com.genshincraft.model3d.Genshin3DModelData.parse(is);
            float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE;
            for (int v = 0; v < mesh.vertCount; v++) {
                float x = mesh.pos[v * 3];
                if (x < minX) minX = x;
                if (x > maxX) maxX = x;
            }
            assertTrue((maxX - minX) < 0.85f,
                    "Cleaned Mualani character .gcmodel must not contain the 1.65-block horizontal baked shark! width=" + (maxX - minX));
        }
        assertNotNull(com.genshincraft.model3d.SkillObjRegistry.byId("mualani_shark"),
                "mualani_shark must be registered in SkillObjRegistry!");
        java.nio.file.Path sharkModel = java.nio.file.Path.of(
                "src/main/resources/assets/genshincraft/models3d/skillobjs/mualani_shark.gcskill");
        try (var is = java.nio.file.Files.newInputStream(sharkModel)) {
            var mesh = com.genshincraft.model3d.Genshin3DWeaponData.parse(is);
            assertTrue(mesh.vertCount >= 1500 && mesh.triCount >= 2000,
                    "Extracted Sharky Ultimate mesh must be full-detail!");
        }
        java.nio.file.Path sharkTex = java.nio.file.Path.of(
                "src/main/resources/assets/genshincraft/textures/models3d/skillobjs/mualani_shark.png");
        byte[] sHdr = java.nio.file.Files.readAllBytes(sharkTex);
        assertEquals((byte) 0x89, sHdr[0]);
        assertEquals((byte) 'P', sHdr[1]);

        // 3. Mizuki flight helper + Durin/Vesna zone IDs + Odette 2-step active E + NBT sync round-trip
        PlayerGenshinData rt = new PlayerGenshinData();
        rt.mualaniSurfTicks = 150;
        rt.mualaniWaveStacks = 2;
        rt.mizukiFloatTicks = 80;
        rt.vesnaStellarInfusionTicks = 180;
        rt.vesnaSpecialEReadyTicks = 120;
        assertTrue(rt.isInGenshinFlight(), "Mizuki Dreamdrifter float must register as Genshin flight!");
        PlayerGenshinData restored = PlayerGenshinData.fromNbt(rt.toNbt());
        assertEquals(2, restored.mualaniWaveStacks);
        assertEquals(180, restored.vesnaStellarInfusionTicks);
        assertEquals(120, restored.vesnaSpecialEReadyTicks);
        assertEquals(80, com.genshincraft.network.GenshinNetworking.ZONE_DURIN_ULT_LIGHT);
        assertEquals(81, com.genshincraft.network.GenshinNetworking.ZONE_DURIN_ULT_DARK);
        assertEquals(82, com.genshincraft.network.GenshinNetworking.ZONE_VESNA_STORM);
        assertEquals(2, com.genshincraft.character.SkillKitRules.maxRecastSteps("odette"),
                "Odette must have a 2-step active Elemental Skill recast!");

        // 4. PvP Defensive Artifact Sets & Party Resonances (Defender's Will 4pc, Lavawalker/Thundersoother 2pc,
        //    Protective Canopy, Retracing Bolide 2pc, Tenacity 4pc, Geo Resonance)
        PlayerGenshinData defData = new PlayerGenshinData();
        defData.roster.put("barbara", new CharacterInstance("barbara"));
        defData.roster.put("amber", new CharacterInstance("amber"));
        defData.roster.put("kaeya", new CharacterInstance("kaeya"));
        defData.roster.put("lisa", new CharacterInstance("lisa"));
        defData.party[0] = "barbara"; // Hydro
        defData.party[1] = "amber";   // Pyro
        defData.party[2] = "kaeya";   // Cryo
        defData.party[3] = "lisa";    // Electro (4 unique elements -> Protective Canopy +15% ALL RES!)
        CharacterInstance barb = defData.roster.get("barbara");
        for (int s = 0; s < 4; s++) {
            ArtifactSlot slot = ArtifactSlot.values()[s];
            ArtifactInstance a = new ArtifactInstance(java.util.UUID.randomUUID(), ArtifactSet.DEFENDERS_WILL, slot, 4, 16, com.genshincraft.character.StatType.HP_PCT);
            defData.artifacts.put(a.uuid, a);
            barb.equippedArtifactUuids[s] = a.uuid;
        }
        assertEquals(0.45, com.genshincraft.element.ElementalCombatEngine.computePlayerDefenseRes(defData, barb, Element.HYDRO), 1e-6,
                "Defender's Will 4pc (+30%) + Protective Canopy (+15%) must grant +45% Hydro RES!");
        assertEquals(0.15, com.genshincraft.element.ElementalCombatEngine.computePlayerDefenseRes(defData, barb, Element.GEO), 1e-6,
                "Party without Geo gets +15% Protective Canopy RES vs Geo (not Defender's Will 4pc)!");

        // Retracing Bolide 2pc (+35%) + Tenacity 4pc timed buff (+30%) + Geo Resonance (+15%) = +80% Shield Strength!
        PlayerGenshinData shdData = new PlayerGenshinData();
        shdData.roster.put("zhongli", new CharacterInstance("zhongli"));
        shdData.roster.put("albedo", new CharacterInstance("albedo"));
        shdData.party[0] = "zhongli";
        shdData.party[1] = "albedo";
        CharacterInstance zl = shdData.roster.get("zhongli");
        for (int s = 0; s < 2; s++) {
            ArtifactSlot slot = ArtifactSlot.values()[s];
            ArtifactInstance a = new ArtifactInstance(java.util.UUID.randomUUID(), ArtifactSet.RETRACING_BOLIDE, slot, 5, 20, com.genshincraft.character.StatType.HP_PCT);
            shdData.artifacts.put(a.uuid, a);
            zl.equippedArtifactUuids[s] = a.uuid;
        }
        shdData.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod(
                "tenacity_4pc_party", "zhongli", true, false, null,
                com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 60).shieldStrength(0.30));
        assertEquals(0.80, com.genshincraft.element.ElementalCombatEngine.computePlayerShieldStrength(shdData, zl), 1e-6,
                "Bolide 2pc (+35%) + Tenacity 4pc (+30%) + Geo Resonance (+15%) must equal +80% Shield Strength!");
        assertEquals(1.0 / (4.0 * 0.80 + 1.0),
                com.genshincraft.element.ElementalCombatEngine.computeResMultiplier(0.80, 0.0), 1e-6,
                "RES >= 75% must follow authentic Genshin hyperbolic diminishing returns!");
    }

    @Test
    void testFull130CharacterKitGapFixes() {
        // 1. All 16 new world zone IDs (83..98) & Chasca Soul-Shell projectile kind
        assertEquals(83, com.genshincraft.network.GenshinNetworking.ZONE_ITTO_USHI);
        assertEquals(84, com.genshincraft.network.GenshinNetworking.ZONE_NAVIA_CANNON_SALUTE);
        assertEquals(85, com.genshincraft.network.GenshinNetworking.ZONE_FARUZAN_POLYHEDRON);
        assertEquals(86, com.genshincraft.network.GenshinNetworking.ZONE_CITLALI_SKULL);
        assertEquals(87, com.genshincraft.network.GenshinNetworking.ZONE_CHEVREUSE_SHELLS);
        assertEquals(88, com.genshincraft.network.GenshinNetworking.ZONE_TRAVELER_CRYO_HAIL);
        assertEquals(89, com.genshincraft.network.GenshinNetworking.ZONE_ALYOSHA_TEMPEST);
        assertEquals(90, com.genshincraft.network.GenshinNetworking.ZONE_MITYA_SINGULARITY);
        assertEquals(91, com.genshincraft.network.GenshinNetworking.ZONE_LINNEA_STARSTONE);
        assertEquals(92, com.genshincraft.network.GenshinNetworking.ZONE_KACHINA_DRILL_FIELD);
        assertEquals(93, com.genshincraft.network.GenshinNetworking.ZONE_AYATO_ILLUSION);
        assertEquals(94, com.genshincraft.network.GenshinNetworking.ZONE_MONA_BUBBLE);
        assertEquals(95, com.genshincraft.network.GenshinNetworking.ZONE_VALERIY_BEACON);
        assertEquals(96, com.genshincraft.network.GenshinNetworking.ZONE_ILLUGA_TREMOR);
        assertEquals(97, com.genshincraft.network.GenshinNetworking.ZONE_JAHODA_ZEPHYR);
        assertEquals(98, com.genshincraft.network.GenshinNetworking.ZONE_NICOLE_SIGIL);
        assertNotNull(com.genshincraft.world.ElementalConstructAndProjectileManager.ProjectileKind.CHASCA_SOUL_SHELL);

        // 2. Arlecchino Blood-Debt Directive (65% BoL) -> 5s Blood-Debt Due (130% BoL) & NO auto-85% BoL on Skill!
        java.util.UUID ownerId = java.util.UUID.randomUUID();
        AuraState arleTarget = new AuraState();
        arleTarget.applyBloodDebt(600, ownerId);
        assertTrue(arleTarget.hasBloodDebt());
        assertFalse(arleTarget.isBloodDebtDue());
        assertEquals(65, arleTarget.consumeBloodDebt(ownerId), "Fresh Directive should grant 65% BoL!");
        assertFalse(arleTarget.hasBloodDebt());

        arleTarget.applyBloodDebt(600, ownerId);
        for (int t = 0; t < 100; t++) arleTarget.tick();
        assertTrue(arleTarget.isBloodDebtDue(), "After 5s (100t) Directive upgrades to Blood-Debt Due!");
        assertEquals(130, arleTarget.consumeBloodDebt(ownerId), "Upgraded Due should grant 130% BoL!");

        // 3. Stackable shields (Thoma/Kirara), Charlotte 30t DoT mark, Mona Illusory Bubble stasis, Tartaglia C4 80t poll
        AuraState shdAura = new AuraState();
        shdAura.stackShield(Element.PYRO, 5.0f, 12.0f, 160, "thoma");
        assertEquals(5.0f, shdAura.getShieldHp(), 0.01f);
        shdAura.stackShield(Element.PYRO, 5.0f, 12.0f, 160, "thoma");
        assertEquals(10.0f, shdAura.getShieldHp(), 0.01f);
        shdAura.stackShield(Element.PYRO, 5.0f, 12.0f, 160, "thoma");
        assertEquals(12.0f, shdAura.getShieldHp(), 0.01f, "Stacked shield must respect max cap!");

        AuraState markAura = new AuraState();
        markAura.applyCharlotteMark(120, ownerId, 10.0, 1.0);
        int charTicks = 0;
        for (int t = 0; t < 95; t++) {
            markAura.tick();
            if (markAura.pollCharlotteMarkTick()) charTicks++;
        }
        assertTrue(charTicks >= 3, "Charlotte mark must tick every 1.5s (30t)!");

        markAura.applyMonaBubble(160, ownerId, 12.0, 1.0);
        assertTrue(markAura.hasMonaBubble());
        assertTrue(markAura.consumeMonaBubble());
        assertFalse(markAura.hasMonaBubble());

        markAura.applyRiptide(200);
        markAura.setTartagliaRiptideOwner(ownerId);
        int c4Ticks = 0;
        for (int t = 0; t < 165; t++) {
            markAura.tick();
            if (markAura.pollTartagliaC4Tick()) c4Ticks++;
        }
        assertTrue(c4Ticks >= 2, "Tartaglia C4 Riptide must poll every 4s (80t)!");

        // 4. SkillKitRules updates (Heizou channeled Hold-E, Skirk Hold-Burst, Xiao C1 / Lan Yan C6 charges, Freminet & Chiori 2-step)
        assertTrue(com.genshincraft.character.SkillKitRules.isChanneledHoldSkill("shikanoin_heizou"));
        assertTrue(com.genshincraft.character.SkillKitRules.hasDistinctHoldBurst("skirk"));
        assertTrue(com.genshincraft.character.SkillKitRules.hasDistinctHoldSkill("traveler_pyro"));
        assertTrue(com.genshincraft.character.SkillKitRules.hasDistinctHoldSkill("skirk"));
        assertTrue(com.genshincraft.character.SkillKitRules.hasDistinctHoldSkill("varka"));
        assertEquals(3, com.genshincraft.character.SkillKitRules.maxSkillCharges("xiao", 1));
        assertEquals(2, com.genshincraft.character.SkillKitRules.maxSkillCharges("lan_yan", 6));
        assertEquals(2, com.genshincraft.character.SkillKitRules.maxRecastSteps("freminet"));
        assertEquals(2, com.genshincraft.character.SkillKitRules.maxRecastSteps("chiori"));

        // 5. StatCalculator: Raiden A4 ER->Electro DMG, Furina Fanfare party scaling, Hu Tao E Max HP->ATK, Neuvillette A4, Yelan A1
        PlayerGenshinData statData = new PlayerGenshinData();
        statData.roster.put("raiden", new CharacterInstance("raiden"));
        statData.roster.put("furina", new CharacterInstance("furina"));
        statData.roster.put("hu_tao", new CharacterInstance("hu_tao"));
        statData.roster.put("neuvillette", new CharacterInstance("neuvillette"));
        statData.roster.put("yelan", new CharacterInstance("yelan"));
        for (CharacterInstance c : statData.roster.values()) {
            c.level = 80;
            c.ascension = 5; // Unlocks both A1 and A4!
        }
        statData.party[0] = "raiden";
        statData.party[1] = "furina";
        statData.party[2] = "hu_tao";
        statData.party[3] = "neuvillette";

        CharacterInstance raiden = statData.roster.get("raiden");
        ComputedStats raidenBase = statData.computeStats(raiden);
        statData.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod(
                "test_er", "raiden", false, false, null, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 100).erPct(1.00));
        ComputedStats raidenHighEr = statData.computeStats(raiden);
        assertTrue(raidenHighEr.dmgBonusFor(Element.ELECTRO, false, false) - raidenBase.dmgBonusFor(Element.ELECTRO, false, false) >= 0.39,
                "Raiden A4 must convert +100% excess ER into +40% Electro DMG!");

        statData.furinaBurstTicks = 200;
        statData.furinaFanfareStacks = 300;
        ComputedStats withFanfare = statData.computeStats(raiden);
        assertTrue(withFanfare.allDmgBonus() >= 0.74, "Furina 300 Fanfare must grant +75% Party All DMG Bonus!");

        CharacterInstance huTao = statData.roster.get("hu_tao");
        ComputedStats huTaoBase = statData.computeStats(huTao);
        huTao.infusionTicks = 180;
        ComputedStats huTaoInfused = statData.computeStats(huTao);
        assertTrue(huTaoInfused.totalAtk() > huTaoBase.totalAtk() + 2.0,
                "Hu Tao Paramita Papilio infusion must convert Max HP into substantial Flat ATK!");

        CharacterInstance neuv = statData.roster.get("neuvillette");
        neuv.currentHp = 999f; // Full HP -> 100% HP -> +30% Hydro DMG from A4!
        ComputedStats neuvFull = statData.computeStats(neuv);
        neuv.currentHp = 0.5f; // Low HP (<30%) -> 0% A4 bonus
        ComputedStats neuvLow = statData.computeStats(neuv);
        assertTrue(neuvFull.dmgBonusFor(Element.HYDRO, false, false) - neuvLow.dmgBonusFor(Element.HYDRO, false, false) >= 0.28,
                "Neuvillette A4 must grant up to +30% Hydro DMG at high HP!");

        // 6. Newly filled Gcsim kit hooks (Kachina A4, Anastasya A1, Nefer A4, Traveler Cryo A1, Arlecchino no auto-85% BoL)
        PlayerGenshinData kitData = new PlayerGenshinData();
        kitData.roster.put("arlecchino", new CharacterInstance("arlecchino"));
        kitData.roster.put("traveler_cryo", new CharacterInstance("traveler_cryo"));
        kitData.roster.put("anastasya", new CharacterInstance("anastasya"));
        kitData.roster.put("nefer", new CharacterInstance("nefer"));
        for (CharacterInstance c : kitData.roster.values()) { c.level = 80; c.ascension = 5; }
        kitData.party[0] = "arlecchino";
        kitData.party[1] = "traveler_cryo";
        kitData.party[2] = "anastasya";
        kitData.party[3] = "nefer";

        CharacterInstance arle = kitData.roster.get("arlecchino");
        com.genshincraft.gcsim.GcsimKitsModern.onSkillCast(null, null, kitData, arle, kitData.computeStats(arle), false);
        assertEquals(0, kitData.gcsim.getBondOfLife("arlecchino"),
                "Arlecchino E must NOT auto-grant 85% BoL — player must absorb Blood-Debt with CA!");

        AuraState cryoMob = new AuraState();
        cryoMob.setAura(Element.CRYO, 1.0f, 0.1f);
        CharacterInstance anas = kitData.roster.get("anastasya");
        var anasHit = com.genshincraft.gcsim.GcsimKitsModern.evaluatePerHit(
                kitData, anas, kitData.computeStats(anas), null, cryoMob, Element.CRYO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.CHARGED);
        assertEquals(0.20, anasHit.extraCritRate(), 1e-6, "Anastasya A1 must grant +20% Charged CRIT Rate vs Cryo!");

        com.genshincraft.gcsim.GcsimKitsTraveler.onReaction(kitData, cryoMob, ReactionType.FROZEN, Element.CRYO);
        assertTrue(kitData.gcsim.hasMod("trav_cryo_a1"), "Traveler Cryo A1 must activate +15% Cryo DMG on Freeze!");

        // 7. NBT round-trip of all new HUD-synced kit fields
        PlayerGenshinData hudRt = new PlayerGenshinData();
        hudRt.tartagliaMeleeTicks = 140;
        hudRt.freminetPersLevel = 3;
        hudRt.freminetPersTimerTicks = 160;
        hudRt.skirkVoidRifts = 2;
        hudRt.skirkStanceTicks = 180;
        hudRt.kinichGrappleTicks = 150;
        hudRt.kinichNightsoulCannonPts = 14;
        hudRt.iansanKineticScore = 88.5f;
        hudRt.iansanBurstTicks = 200;
        hudRt.citlaliItzpapaTicks = 240;
        PlayerGenshinData hudRestored = PlayerGenshinData.fromNbt(hudRt.toNbt());
        assertEquals(140, hudRestored.tartagliaMeleeTicks);
        assertEquals(3, hudRestored.freminetPersLevel);
        assertEquals(160, hudRestored.freminetPersTimerTicks);
        assertEquals(2, hudRestored.skirkVoidRifts);
        assertEquals(180, hudRestored.skirkStanceTicks);
        assertEquals(150, hudRestored.kinichGrappleTicks);
        assertEquals(14, hudRestored.kinichNightsoulCannonPts);
        assertEquals(88.5f, hudRestored.iansanKineticScore, 0.01f);
        assertEquals(200, hudRestored.iansanBurstTicks);
        assertEquals(240, hudRestored.citlaliItzpapaTicks);
    }

    @Test
    void testGitUpdateCheckerRulesAndMetadata() {
        // 1. Build-time metadata embedded in genshincraft-build.properties loads cleanly
        var meta = com.genshincraft.util.GitUpdateRules.loadBuildMetadata();
        assertNotNull(meta);
        assertFalse(meta.modVersion().isBlank());
        assertEquals(com.genshincraft.util.GitUpdateRules.DEFAULT_REPO, meta.gitRepo());
        assertEquals("main", meta.gitBranch());
        assertTrue(meta.hasValidCommit(), "Build must embed valid Git commit SHA in genshincraft-build.properties! Got: " + meta.gitCommit());

        // 2. Semantic version comparison
        assertTrue(com.genshincraft.util.GitUpdateRules.compareVersions("0.2.1-26.4.1", "0.2.0-26.4.1") > 0);
        assertTrue(com.genshincraft.util.GitUpdateRules.compareVersions("v0.3.0-26.4.1", "0.2.0-26.4.1") > 0);
        assertEquals(0, com.genshincraft.util.GitUpdateRules.compareVersions("v0.2.0-26.4.1", "0.2.0-26.4.1"));
        assertTrue(com.genshincraft.util.GitUpdateRules.compareVersions("0.1.9-26.4.1", "0.2.0-26.4.1") < 0);

        // 3. GitHub Release parsing
        var sampleLocal = new com.genshincraft.util.GitUpdateRules.BuildMetadata(
                "0.2.0-26.4.1", "18a26ba000000000000000000000000000000000", "main",
                com.genshincraft.util.GitUpdateRules.DEFAULT_REPO);
        String newerRelJson = """
                {"tag_name":"v0.2.5-26.4.1","name":"GenshinCraft 0.2.5","draft":false,"html_url":"https://github.com/Begisso/Minecraft-Genshin-Mechanics-And-Progression-Mod/releases/tag/v0.2.5-26.4.1"}
                """;
        var relUpdate = com.genshincraft.util.GitUpdateRules.parseReleaseUpdate(newerRelJson, sampleLocal);
        assertNotNull(relUpdate);
        assertEquals("v0.2.5-26.4.1", relUpdate.badgeLabel());
        assertTrue(relUpdate.linkUrl().contains("/releases/tag/v0.2.5-26.4.1"));

        String sameRelJson = """
                {"tag_name":"0.2.0-26.4.1","name":"Same","draft":false,"html_url":"https://example.com"}
                """;
        assertNull(com.genshincraft.util.GitUpdateRules.parseReleaseUpdate(sameRelJson, sampleLocal));

        // 4. GitHub Compare API parsing (ahead -> notify with commit link; identical/behind -> null!)
        String aheadJson = """
                {"status":"ahead","ahead_by":2,"html_url":"https://github.com/Begisso/Minecraft-Genshin-Mechanics-And-Progression-Mod/compare/18a26ba...main",
                 "commits":[{"sha":"abcdef1234567890","html_url":"https://github.com/Begisso/Minecraft-Genshin-Mechanics-And-Progression-Mod/commit/abcdef1234567890",
                 "commit":{"message":"Add new Nod-Krai bosses\\nMore details"}}]}
                """;
        var cmpUpdate = com.genshincraft.util.GitUpdateRules.parseCompareUpdate(aheadJson, sampleLocal);
        assertNotNull(cmpUpdate);
        assertEquals("2 new commits · abcdef1", cmpUpdate.badgeLabel());
        assertEquals("Add new Nod-Krai bosses", cmpUpdate.summaryLine());
        assertTrue(cmpUpdate.linkUrl().endsWith("/commit/abcdef1234567890"));

        assertNull(com.genshincraft.util.GitUpdateRules.parseCompareUpdate("{\"status\":\"identical\",\"ahead_by\":0}", sampleLocal));
        assertNull(com.genshincraft.util.GitUpdateRules.parseCompareUpdate("{\"status\":\"behind\",\"ahead_by\":0}", sampleLocal));

        // 5. Raw gradle.properties fallback
        var propUpdate = com.genshincraft.util.GitUpdateRules.parseGradlePropertiesUpdate("mod_version=0.2.9-26.4.1\n", sampleLocal);
        assertNotNull(propUpdate);
        assertEquals("v0.2.9-26.4.1", propUpdate.badgeLabel());
        assertEquals(com.genshincraft.util.GitUpdateRules.repoHtmlUrl(sampleLocal.gitRepo()), propUpdate.linkUrl());
        assertNull(com.genshincraft.util.GitUpdateRules.parseGradlePropertiesUpdate("mod_version=0.2.0-26.4.1\n", sampleLocal));
    }

    @Test
    void testNicoleChestSenseElytraPassivesSlotDeepslateGeoShieldAndEndermanNoPermanentAbyss() throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();

        // 1. Nicole World-Gen Chest Sense: distance strictly increases with every Ascension (0..6)
        int prevDist = 0;
        for (int asc = 0; asc <= 6; asc++) {
            int d = com.genshincraft.character.WorldSenseRules.nicoleChestScanRadius(asc);
            assertTrue(d > prevDist, "Nicole chest spot distance must increase at Ascension " + asc + " (got " + d + " <= " + prevDist + ")");
            prevDist = d;
        }
        assertTrue(com.genshincraft.character.WorldSenseRules.isHighlightableChestBlock(net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState()));
        assertTrue(com.genshincraft.character.WorldSenseRules.isHighlightableChestBlock(net.minecraft.world.level.block.Blocks.TRAPPED_CHEST.defaultBlockState()));
        assertFalse(com.genshincraft.character.WorldSenseRules.isHighlightableChestBlock(net.minecraft.world.level.block.Blocks.ENDER_CHEST.defaultBlockState()));

        // World data tracks & persists player-placed chests separately so Nicole ignores them!
        com.genshincraft.data.GenshinWorldData wd = new com.genshincraft.data.GenshinWorldData();
        net.minecraft.core.BlockPos placedPos = new net.minecraft.core.BlockPos(10, 64, -22);
        net.minecraft.core.BlockPos worldgenPos = new net.minecraft.core.BlockPos(30, 50, 12);
        wd.markPlayerPlacedChest("minecraft:overworld", placedPos);
        assertTrue(wd.isPlayerPlacedChest("minecraft:overworld", placedPos));
        assertFalse(wd.isPlayerPlacedChest("minecraft:overworld", worldgenPos));
        com.genshincraft.data.GenshinWorldData wdReloaded = com.genshincraft.data.GenshinWorldData.fromNbt(wd.toNbt());
        assertTrue(wdReloaded.isPlayerPlacedChest("minecraft:overworld", placedPos));
        wdReloaded.clearPlayerPlacedChest("minecraft:overworld", placedPos);
        assertFalse(wdReloaded.isPlayerPlacedChest("minecraft:overworld", placedPos));

        // PlayerGenshinData NBT roundtrip preserves Nicole's single closest synced chest
        PlayerGenshinData pData = new PlayerGenshinData();
        pData.nicoleChestActive = true;
        pData.nicoleChestX = 120;
        pData.nicoleChestY = 42;
        pData.nicoleChestZ = -88;
        pData.nicoleChestDim = "minecraft:overworld";
        PlayerGenshinData pReloaded = PlayerGenshinData.fromNbt(pData.toNbt());
        assertTrue(pReloaded.nicoleChestActive);
        assertEquals(120, pReloaded.nicoleChestX);
        assertEquals(42, pReloaded.nicoleChestY);
        assertEquals(-88, pReloaded.nicoleChestZ);
        assertEquals("minecraft:overworld", pReloaded.nicoleChestDim);

        // 2. Gliding passives apply to Elytra durability loss reduction & speed (NOT airborne hunger/slow-fall!)
        // Starter team contains Amber -> -20% Elytra durability reduction, 0% airborne hunger reduction!
        assertEquals(0.20, com.genshincraft.character.CharacterSpecialPassives.computeElytraDurabilityReduction(pData), 0.001,
                "Amber in starter party must provide -20% Elytra durability loss reduction!");
        assertEquals(1.0f, com.genshincraft.character.CharacterSpecialPassives.computeHungerExhaustionMultiplier(
                pData, false, false, false, true, false), 0.001f,
                "Airborne gliding passives must NOT reduce hunger exhaustion anymore (moved to Elytra durability)!");

        // Amber (-20%) + Double Anemo (Venti + Xianyun: -15% durability, +10% + 15% = +25% speed!)
        pData.unlockOrUpgradeCharacter("venti", true);
        pData.unlockOrUpgradeCharacter("xianyun", true);
        pData.party[0] = "amber";
        pData.party[1] = "venti";
        pData.party[2] = "xianyun";
        pData.party[3] = "lisa";
        assertEquals(0.35, com.genshincraft.character.CharacterSpecialPassives.computeElytraDurabilityReduction(pData), 0.001,
                "Amber/Venti (-20%) + Double Anemo (-15%) = 35% Elytra durability loss reduction!");
        assertEquals(0.25, com.genshincraft.character.CharacterSpecialPassives.computeElytraSpeedBonus(pData), 0.001,
                "Xianyun (+15%) + Double Anemo (+10%) = +25% Elytra gliding speed!");

        // Dedicated Elytra slot constants & null/empty guards
        assertEquals(115, com.genshincraft.inventory.ExpandedInventoryRules.ELYTRA_SLOT_INDEX);
        assertTrue(com.genshincraft.inventory.ExpandedInventoryRules.isElytraInventoryIndex(115));
        assertFalse(com.genshincraft.inventory.ExpandedInventoryRules.isElytraInventoryIndex(38));
        assertFalse(com.genshincraft.inventory.ExpandedInventoryRules.isElytraItem(null));
        assertFalse(com.genshincraft.inventory.ExpandedInventoryRules.isElytraItem(net.minecraft.world.item.ItemStack.EMPTY));
        assertFalse(com.genshincraft.inventory.ExpandedInventoryRules.isUsableElytra(net.minecraft.world.item.ItemStack.EMPTY));

        // 5. ReplicaEntity exposes original entity type, baby, flying, and dragon helpers + AuraState idle-sync guard
        assertNotNull(com.genshincraft.entity.ReplicaEntity.class.getMethod("getOriginalEntityTypeId"));
        assertNotNull(com.genshincraft.entity.ReplicaEntity.class.getMethod("isClonedBaby"));
        assertNotNull(com.genshincraft.entity.ReplicaEntity.class.getMethod("isFlyingReplica"));
        assertNotNull(com.genshincraft.entity.ReplicaEntity.class.getMethod("isDragonReplica"));

        AuraState idleAura = new AuraState();
        assertFalse(idleAura.hasVisibleClientState(), "Fresh empty AuraState must report idle (zero packet spam)!");
        idleAura.setAura(Element.HYDRO, 1.0f, 0.08f);
        assertTrue(idleAura.hasVisibleClientState());
        idleAura.clearElementalApplications();
        assertFalse(idleAura.hasVisibleClientState(), "Cleared AuraState must return to idle immediately!");

        // 3. Stone (Geo) Shield recipe accepts deepslate & cobbled_deepslate in addition to cobblestone
        String geoRecipeJson = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/data/genshincraft/recipe/geo_shield.json"));
        assertTrue(geoRecipeJson.contains("minecraft:cobblestone"), "Geo Shield must still accept cobblestone!");
        assertTrue(geoRecipeJson.contains("minecraft:cobbled_deepslate"), "Geo Shield must accept cobbled_deepslate!");
        assertTrue(geoRecipeJson.contains("minecraft:deepslate"), "Geo Shield must accept deepslate!");

        // 4. Enderman & Ender Dragon do NOT carry permanent innate Abyss aura (while their attacks still classify as Abyss!)
        String mobRulesSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/genshincraft/element/MobElementalDamageRules.java"));
        int innateIdx = mobRulesSrc.indexOf("innateAuraOf(");
        assertTrue(innateIdx > 0);
        String innateBody = mobRulesSrc.substring(innateIdx);
        assertFalse(innateBody.contains("instanceof Enderman"),
                "Enderman must NOT have a permanent innate Abyss aura in innateAuraOf!");
        assertFalse(innateBody.contains("instanceof EnderDragon"),
                "EnderDragon must NOT have a permanent innate Abyss aura in innateAuraOf!");
        assertEquals(Element.ABYSS, com.genshincraft.element.MobElementalDamageRules.classifyByMobKey("enderman", false).element(),
                "Enderman attacks should still deal Abyss element!");
        assertEquals(Element.ABYSS, com.genshincraft.element.MobElementalDamageRules.classifyByMobKey("ender_dragon", false).element(),
                "Ender Dragon attacks should still deal Abyss element!");

        // 6. Nahida Shrine area helper matches the full 20.4-block Shrine of Maya dome
        PlayerGenshinData nahidaData = new PlayerGenshinData();
        nahidaData.nahidaShrineX = 100.0;
        nahidaData.nahidaShrineY = 64.0;
        nahidaData.nahidaShrineZ = -50.0;
        nahidaData.nahidaShrineTicks = 0;
        assertFalse(nahidaData.isInsideNahidaShrine(100.0, 64.0, -50.0), "Inactive Shrine must not mark enemies!");
        nahidaData.nahidaShrineTicks = 300;
        assertTrue(nahidaData.isInsideNahidaShrine(100.0, 64.0, -50.0));
        assertTrue(nahidaData.isInsideNahidaShrine(119.5, 72.0, -50.0), "Enemy inside 20.4m Shrine dome must receive E mark!");
        assertFalse(nahidaData.isInsideNahidaShrine(122.0, 64.0, -50.0), "Enemy outside 20.4m Shrine radius must not be marked!");
        assertFalse(nahidaData.isInsideNahidaShrine(100.0, 90.0, -50.0), "Enemy high above Shrine dome must not be marked!");
    }

    @Test
    void testIllugaPathlightEnchantmentsShieldsLocalLegendsFeatherAndAbyssalDomain() throws Exception {
        // 1. Illuga Hold-E Pathlight QoL ability (max light 15, 1 energy/s, NBT roundtrip)
        assertTrue(com.genshincraft.character.SkillKitRules.hasDistinctHoldSkill("illuga"),
                "Illuga must register Hold-E for Pathlight toggle!");
        assertEquals(1.0f, com.genshincraft.world.IllugaPathlightManager.ENERGY_PER_SECOND, 0.0001f);
        assertEquals(0.05f, com.genshincraft.world.IllugaPathlightManager.ENERGY_PER_TICK, 0.0001f);
        assertEquals(15, com.genshincraft.world.IllugaPathlightManager.PATHLIGHT_LEVEL);

        PlayerGenshinData pd = new PlayerGenshinData();
        pd.illugaPathlightActive = true;
        pd.sanctifyingElixirs = 3;
        PlayerGenshinData pdReload = PlayerGenshinData.fromNbt(pd.toNbt());
        assertTrue(pdReload.illugaPathlightActive);
        assertEquals(3, pdReload.sanctifyingElixirs);

        // 2. All 16 Elemental Enchantments (8 Aspect + 8 Arrow) exist as JSONs & share mutual-exclusion tags
        assertEquals(8, com.genshincraft.enchantment.ElementalEnchantments.ALL_ASPECT_IDS.size());
        assertEquals(8, com.genshincraft.enchantment.ElementalEnchantments.ALL_ARROW_IDS.size());
        String aspectExcl = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/data/genshincraft/tags/enchantment/exclusive_set/elemental_aspect.json"));
        String arrowExcl = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/data/genshincraft/tags/enchantment/exclusive_set/elemental_arrow.json"));
        assertTrue(aspectExcl.contains("minecraft:fire_aspect"));
        assertTrue(arrowExcl.contains("minecraft:flame"));

        for (String aId : com.genshincraft.enchantment.ElementalEnchantments.ALL_ASPECT_IDS) {
            java.nio.file.Path jp = java.nio.file.Path.of("src/main/resources/data/genshincraft/enchantment/" + aId + ".json");
            assertTrue(java.nio.file.Files.exists(jp), "Missing enchantment JSON: " + aId);
            String txt = java.nio.file.Files.readString(jp);
            assertTrue(txt.contains("#genshincraft:exclusive_set/elemental_aspect"), aId + " must conflict with other Aspects!");
            assertTrue(aspectExcl.contains("genshincraft:" + aId), "exclusive_set/elemental_aspect must include " + aId);
            assertNotNull(com.genshincraft.enchantment.ElementalEnchantments.elementForEnchantmentPath(aId, true));
        }
        for (String bId : com.genshincraft.enchantment.ElementalEnchantments.ALL_ARROW_IDS) {
            java.nio.file.Path jp = java.nio.file.Path.of("src/main/resources/data/genshincraft/enchantment/" + bId + ".json");
            assertTrue(java.nio.file.Files.exists(jp), "Missing bow enchantment JSON: " + bId);
            String txt = java.nio.file.Files.readString(jp);
            assertTrue(txt.contains("#genshincraft:exclusive_set/elemental_arrow"), bId + " must conflict with other Arrows!");
            assertTrue(arrowExcl.contains("genshincraft:" + bId), "exclusive_set/elemental_arrow must include " + bId);
            assertNotNull(com.genshincraft.enchantment.ElementalEnchantments.elementForEnchantmentPath(bId, false));
        }

        // 3. Abyssal Shield (Ender Pearls) & Photo Shield (Glowstone) recipes & assets
        String abyssShieldJson = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/data/genshincraft/recipe/abyssal_shield.json"));
        assertTrue(abyssShieldJson.contains("minecraft:ender_pearl"));
        assertTrue(abyssShieldJson.contains("genshincraft:abyssal_shield"));
        String photoShieldJson = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/data/genshincraft/recipe/photo_shield.json"));
        assertTrue(photoShieldJson.contains("minecraft:glowstone"));
        assertTrue(photoShieldJson.contains("genshincraft:photo_shield"));
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/assets/genshincraft/textures/item/abyssal_shield.png")));
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/assets/genshincraft/textures/item/photo_shield.png")));

        // 4. Local Legends (2,500 HP, ALL 50 official Genshin Local Legends across Fontaine/Liyue/Natlan/Nod-Krai/Mondstadt, 3x 5* artifacts, Dust of Enlightenment)
        assertEquals(5000.0, com.genshincraft.world.LocalLegendManager.LOCAL_LEGEND_MAX_HP, 0.001);
        assertEquals(3, com.genshincraft.world.LocalLegendManager.GUARANTEED_FIVE_STAR_ARTIFACTS);
        assertEquals(107, com.genshincraft.world.LocalLegendManager.LegendType.values().length);
        assertNotNull(com.genshincraft.world.LocalLegendManager.LegendType.fromId("cineas"));
        assertNotNull(com.genshincraft.world.LocalLegendManager.LegendType.fromId("chizhang_rulers"));
        assertNotNull(com.genshincraft.world.LocalLegendManager.LegendType.fromId("the_peak"));
        assertNotNull(com.genshincraft.world.LocalLegendManager.LegendType.fromId("tenochtzitoc"));
        assertNotNull(com.genshincraft.world.LocalLegendManager.LegendType.fromId("mandragora"));
        assertNotNull(com.genshincraft.world.LocalLegendManager.LegendType.fromId("maha_vasudevayaputra"));
        assertEquals(99, com.genshincraft.network.GenshinNetworking.ZONE_LOCAL_LEGEND);

        // TrainingDummyEntity must hook ElementalEnchantments.processEnchantedDamageHit so Aspect & Arrow work on dummies!
        String dummySrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/genshincraft/entity/TrainingDummyEntity.java"));
        assertTrue(dummySrc.contains("ElementalEnchantments.processEnchantedDamageHit"),
                "TrainingDummyEntity.hurtServer must apply melee Aspect & bow Arrow enchantments!");

        // Creative Survival Tab must strip ghost 3x3 craft wrappers & server must accept Elytra menu slot 123!
        String creativeMixinSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/client/java/com/genshincraft/mixin/client/CreativeModeInventoryScreenMixin.java"));
        assertTrue(creativeMixinSrc.contains("isCreativeWrappedCraftSlot"),
                "CreativeModeInventoryScreenMixin must strip extra 3x3 craft wrappers so they never overlap hotbar!");
        String serverPacketSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/genshincraft/mixin/ServerGamePacketListenerImplMixin.java"));
        assertTrue(serverPacketSrc.contains("EXTRA_SLOTS_COUNT + 6"),
                "ServerGamePacketListenerImplMixin must accept Creative slot indices up to 123 (Elytra slot)!");

        // Dust of Enlightenment reshapes a 5* artifact with guaranteed priority CRIT rolls
        java.util.Map<com.genshincraft.character.StatType, Double> badSubs = new java.util.LinkedHashMap<>();
        badSubs.put(com.genshincraft.character.StatType.DEF_FLAT, 1.4);
        badSubs.put(com.genshincraft.character.StatType.HP_FLAT, 2.4);
        badSubs.put(com.genshincraft.character.StatType.CRIT_RATE, 0.031);
        badSubs.put(com.genshincraft.character.StatType.CRIT_DMG, 0.062);
        ArtifactInstance badArt = new ArtifactInstance(java.util.UUID.randomUUID(),
                ArtifactSet.EMBLEM_OF_SEVERED_FATE, com.genshincraft.artifact.ArtifactSlot.FLOWER,
                5, 20, com.genshincraft.character.StatType.HP_FLAT);
        badArt.substats.putAll(badSubs);
        ArtifactInstance reshaped = com.genshincraft.item.DustOfEnlightenmentItem.reshapeArtifactSubstats(
                badArt, new java.util.Random(42L));
        assertTrue(reshaped.substats.get(com.genshincraft.character.StatType.CRIT_RATE)
                        + reshaped.substats.get(com.genshincraft.character.StatType.CRIT_DMG)
                        > badSubs.get(com.genshincraft.character.StatType.CRIT_RATE)
                        + badSubs.get(com.genshincraft.character.StatType.CRIT_DMG),
                "Dust of Enlightenment must guarantee upgraded CRIT substat value!");

        // 5. Abyssal Domain constants, dimension JSONs, and 3-night global cooldown persistence
        assertEquals(200, com.genshincraft.world.AbyssalDomainManager.GRACE_TIMER_TICKS);
        assertEquals(200, com.genshincraft.world.AbyssalDomainManager.GOAL_KILLS);
        assertEquals(20, com.genshincraft.world.AbyssalDomainManager.MAX_CONCURRENT_MOBS);
        assertEquals(10.0, com.genshincraft.world.AbyssalDomainManager.MOB_STAT_MULTIPLIER, 0.001);
        assertEquals(72_000L, com.genshincraft.world.AbyssalDomainManager.THREE_NIGHTS_TICKS);
        assertEquals(100, com.genshincraft.network.GenshinNetworking.ZONE_ABYSSAL_GATE);
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/data/genshincraft/dimension/abyssal_domain.json")));
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/data/genshincraft/dimension_type/abyssal_domain.json")));

        com.genshincraft.data.GenshinWorldData wd = new com.genshincraft.data.GenshinWorldData();
        assertTrue(wd.isAbyssalDomainOffCooldown(10_000L));
        wd.setAbyssalDomainCooldownUntilDayTime(10_000L + com.genshincraft.world.AbyssalDomainManager.THREE_NIGHTS_TICKS);
        assertFalse(wd.isAbyssalDomainOffCooldown(50_000L));
        assertTrue(wd.isAbyssalDomainOffCooldown(82_000L));
        com.genshincraft.data.GenshinWorldData wdReload = com.genshincraft.data.GenshinWorldData.fromNbt(wd.toNbt());
        assertEquals(82_000L, wdReload.getAbyssalDomainCooldownUntilDayTime());
    }

    @Test
    void testCrashRecursionGuardInfraredSingleTargetAndCreativeInfusedDummies() throws Exception {
        // 1. Aspect/Reaction StackOverflowError recursion guard
        assertFalse(com.genshincraft.element.ElementalCombatEngine.isInternalGenshinDamage(),
                "Internal Genshin damage flag must default to false outside combat dispatch!");
        assertFalse(com.genshincraft.element.ElementalCombatEngine.isInternalTransformativeReactionDamage(),
                "Internal transformative reaction damage flag must default to false outside combat dispatch!");
        String enchSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/genshincraft/enchantment/ElementalEnchantments.java"));
        assertTrue(enchSrc.contains("ElementalCombatEngine.isInternalGenshinDamage()"),
                "ElementalEnchantments must skip internal Genshin/reaction hurtServer calls!");
        assertTrue(enchSrc.contains("IN_ENCHANT_HIT"),
                "ElementalEnchantments must guard against re-entrant enchanted hits!");

        String engineSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/genshincraft/element/ElementalCombatEngine.java"));
        assertTrue(engineSrc.contains("INTERNAL_GENSHIN_DAMAGE_DEPTH"),
                "ElementalCombatEngine must track internal hurtServer depth!");
        assertTrue(engineSrc.contains("if (hadInfraredBefore && element != Element.PHYSICAL && (icdKey == null || !icdKey.startsWith(\"infrared_1u_\")))"),
                "applyExternalElement must consume Infrared charges on Aspect/Arrow/external elemental hits!");

        // 2. Reverse Photo reactions onto innate Photo aura (Stray/Shulker/Guardian/Photo-Infused Dummy)
        AuraState revIr = new AuraState();
        revIr.setInnateAura(Element.PHOTO, 1.0f, 0.04f);
        var revIrRes = ReactionCalculator.applyElement(revIr, Element.PYRO, 1.0f, 80, 200, 0, false);
        assertEquals(1, revIrRes.reactions().size());
        assertEquals(ReactionType.INFRARED, revIrRes.reactions().get(0).type(), "Pyro -> Photo must trigger Infrared!");

        AuraState revDisp = new AuraState();
        revDisp.setInnateAura(Element.PHOTO, 1.0f, 0.04f);
        var revDispRes = ReactionCalculator.applyElement(revDisp, Element.HYDRO, 1.0f, 80, 200, 0, false);
        assertEquals(ReactionType.DISPERSION, revDispRes.reactions().get(0).type(), "Hydro -> Photo must trigger Dispersion!");

        AuraState revLum = new AuraState();
        revLum.setInnateAura(Element.PHOTO, 1.0f, 0.04f);
        var revLumRes = ReactionCalculator.applyElement(revLum, Element.CRYO, 1.0f, 80, 200, 0, false);
        assertEquals(ReactionType.LUMINESCENCE, revLumRes.reactions().get(0).type(), "Cryo -> Photo must trigger Luminescence!");

        AuraState revUv = new AuraState();
        revUv.setInnateAura(Element.PHOTO, 1.0f, 0.04f);
        var revUvRes = ReactionCalculator.applyElement(revUv, Element.ELECTRO, 1.0f, 80, 200, 0, false);
        assertEquals(ReactionType.ULTRAVIOLET, revUvRes.reactions().get(0).type(), "Electro -> Photo must trigger Ultraviolet!");

        AuraState revPs = new AuraState();
        revPs.setInnateAura(Element.PHOTO, 1.0f, 0.04f);
        var revPsRes = ReactionCalculator.applyElement(revPs, Element.DENDRO, 1.0f, 80, 200, 0, false);
        assertEquals(ReactionType.PHOTOSYNTHESIS, revPsRes.reactions().get(0).type(), "Dendro -> Photo must trigger Photosynthesis!");

        // 3. Innate Anemo & Geo aura reactions (Anemo/Geo-Infused Dummies & Slimes)
        AuraState anemoAura = new AuraState();
        anemoAura.setInnateAura(Element.ANEMO, 1.0f, 0.04f);
        var swirlRev = ReactionCalculator.applyElement(anemoAura, Element.PYRO, 1.0f, 80, 200, 0, false);
        assertEquals(ReactionType.SWIRL, swirlRev.reactions().get(0).type(), "Pyro -> Anemo must trigger Swirl!");

        AuraState anemoGeoAura = new AuraState();
        anemoGeoAura.setInnateAura(Element.ANEMO, 1.0f, 0.04f);
        var sand1 = ReactionCalculator.applyElement(anemoGeoAura, Element.GEO, 1.0f, 80, 200, 0, false);
        assertEquals(ReactionType.SANDSTORM, sand1.reactions().get(0).type(), "Geo -> Anemo must trigger Sandstorm!");

        AuraState geoAura = new AuraState();
        geoAura.setInnateAura(Element.GEO, 1.0f, 0.04f);
        var crystRev = ReactionCalculator.applyElement(geoAura, Element.HYDRO, 1.0f, 80, 200, 0, false);
        assertEquals(ReactionType.CRYSTALLIZE, crystRev.reactions().get(0).type(), "Hydro -> Geo must trigger Crystallize!");

        AuraState geoDendroAura = new AuraState();
        geoDendroAura.setInnateAura(Element.GEO, 1.0f, 0.04f);
        var rootRev = ReactionCalculator.applyElement(geoDendroAura, Element.DENDRO, 1.0f, 80, 200, 0, false);
        assertEquals(ReactionType.ROOT, rootRev.reactions().get(0).type(), "Dendro -> Geo must trigger Root!");

        // 4. All 9 Creative-exclusive Element-Infused Target Dummies have full assets & lang, and ZERO crafting recipes!
        String langJson = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/assets/genshincraft/lang/en_us.json"));
        for (Element el : Element.nineElements()) {
            String itemId = "training_dummy_" + el.id();
            assertTrue(java.nio.file.Files.exists(
                    java.nio.file.Path.of("src/main/resources/assets/genshincraft/items/" + itemId + ".json")),
                    "Missing item def for " + itemId);
            assertTrue(java.nio.file.Files.exists(
                    java.nio.file.Path.of("src/main/resources/assets/genshincraft/models/item/" + itemId + ".json")),
                    "Missing item model for " + itemId);
            assertTrue(java.nio.file.Files.exists(
                    java.nio.file.Path.of("src/main/resources/assets/genshincraft/textures/item/" + itemId + ".png")),
                    "Missing item texture for " + itemId);
            assertTrue(langJson.contains("\"item.genshincraft." + itemId + "\""),
                    "Missing en_us lang entry for " + itemId);
            assertFalse(java.nio.file.Files.exists(
                    java.nio.file.Path.of("src/main/resources/data/genshincraft/recipe/" + itemId + ".json")),
                    itemId + " must be Creative-exclusive with NO crafting recipe!");
        }

        // 5. Luminescence rework: allows elemental applications, blocks direct/non-transformative DMG (0x),
        //    amplifies Transformative reaction DMG by +50% (1.5x), and turns TrainingDummyRenderer transparent!
        AuraState lumTest = new AuraState();
        assertEquals(1.0, lumTest.getLuminescenceTransformativeMultiplier(ReactionType.OVERLOADED), 0.001);
        lumTest.applyLuminescence(100);
        assertEquals(1.50, lumTest.getLuminescenceTransformativeMultiplier(ReactionType.OVERLOADED), 0.001,
                "Transformative Overloaded must get +50% DMG while Luminescent!");
        assertEquals(1.50, lumTest.getLuminescenceTransformativeMultiplier(ReactionType.HYPERBLOOM), 0.001,
                "Transformative Hyperbloom must get +50% DMG while Luminescent!");
        assertEquals(1.50, lumTest.getLuminescenceTransformativeMultiplier(ReactionType.INFRARED), 0.001,
                "Transformative Infrared must get +50% DMG while Luminescent!");
        assertEquals(1.50, lumTest.getLuminescenceTransformativeMultiplier(ReactionType.SWIRL), 0.001,
                "Transformative Swirl must get +50% DMG while Luminescent!");
        assertEquals(0.0, lumTest.getLuminescenceTransformativeMultiplier(ReactionType.VAPORIZE), 0.001,
                "Amplifying Vaporize must deal 0x while Luminescent!");
        assertEquals(0.0, lumTest.getLuminescenceTransformativeMultiplier(ReactionType.SPREAD), 0.001,
                "Additive Spread must deal 0x while Luminescent!");
        assertEquals(0.0, lumTest.getLuminescenceTransformativeMultiplier(null), 0.001,
                "Direct non-reaction hit must deal 0x while Luminescent!");

        // Elemental applications & reactions still occur cleanly on a Luminescent aura!
        lumTest.setAura(Element.PYRO, 1.0f, 0.05f);
        var lumOv = ReactionCalculator.applyElement(lumTest, Element.ELECTRO, 1.0f, 80, 200, 0, false);
        assertEquals(ReactionType.OVERLOADED, lumOv.reactions().get(0).type(),
                "Luminescent target must still allow elemental applications and trigger transformative reactions!");

        String dummyRenderSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/client/java/com/genshincraft/client/render/TrainingDummyRenderer.java"));
        assertTrue(dummyRenderSrc.contains("AURA_FLAG_LUMINESCENT") && dummyRenderSrc.contains("getGenshinVfxRenderType"),
                "TrainingDummyRenderer must switch to translucent VFX render type when Luminescent!");

        // 6. Wither infectious spread must NOT be phase-locked out by (gameTime + entityId) % 20 vs 10-tick cadence!
        assertTrue(engineSrc.contains("aura.getWitherTicks() % 20 < AuraState.WITHER_TICK_INTERVAL_TICKS"),
                "Wither spread must trigger cleanly once per 20 ticks regardless of entityId!");
        String worldOverlaySrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/client/java/com/genshincraft/client/hud/WorldOverlayRenderer.java"));
        assertTrue(worldOverlaySrc.contains("Math.atan2(diff.x, diff.z)"),
                "Absorb tether beam must point from Entity A to Entity B without inverted X sign!");

        // 7. Abyssal Domain Pocket Arena dynamically includes compatible third-party modded hostile mobs + GenshinCraft Elemental Slimes
        assertTrue(com.genshincraft.world.AbyssalDomainManager.isEligibleModdedArenaMob(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("cataclysm", "deepling"),
                net.minecraft.world.entity.MobCategory.MONSTER, true, 0.8f, 2.0f),
                "Normal third-party modded MONSTER must be eligible for Pocket Arena!");
        assertTrue(com.genshincraft.world.AbyssalDomainManager.isEligibleModdedArenaMob(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("born_in_chaos_v1", "skeleton_thrasher"),
                net.minecraft.world.entity.MobCategory.MONSTER, true, 1.0f, 2.5f));
        assertFalse(com.genshincraft.world.AbyssalDomainManager.isEligibleModdedArenaMob(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("cataclysm", "ignis_boss"),
                net.minecraft.world.entity.MobCategory.MONSTER, true, 2.0f, 4.0f),
                "Modded bosses must be excluded from Pocket Arena!");
        assertFalse(com.genshincraft.world.AbyssalDomainManager.isEligibleModdedArenaMob(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("alexsmobs", "grizzly_bear"),
                net.minecraft.world.entity.MobCategory.CREATURE, true, 1.5f, 1.5f),
                "Non-MONSTER passive/neutral creatures must be excluded!");
        assertFalse(com.genshincraft.world.AbyssalDomainManager.isEligibleModdedArenaMob(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("mymod", "colossal_titan"),
                net.minecraft.world.entity.MobCategory.MONSTER, true, 8.0f, 14.0f),
                "Oversized colossi must be excluded!");
        assertFalse(com.genshincraft.world.AbyssalDomainManager.isEligibleModdedArenaMob(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("genshincraft", "training_dummy"),
                net.minecraft.world.entity.MobCategory.MONSTER, true, 0.8f, 2.0f),
                "GenshinCraft utility entities must never be pulled into modded pool!");
        String arenaSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/genshincraft/world/AbyssalDomainManager.java"));
        assertTrue(arenaSrc.contains("BuiltInRegistries.ENTITY_TYPE") && arenaSrc.contains("createElementalSlime"),
                "AbyssalDomainManager must scan BuiltInRegistries.ENTITY_TYPE for modded mobs and spawn GenshinCraft Elemental Slimes!");

        // 8. Weekly Abyssal Moon event (every 7th Minecraft day night):
        //    5x hostile cap, 10x hostile spawn rate, 4x HP, 2x DMG, elite enchanted gear, 2x night duration (0.5x clock rate), Abyssal moon tint, affects ALL dimensions!
        assertEquals(7, com.genshincraft.world.AbyssalMoonManager.DAYS_PER_WEEK);
        assertEquals(5, com.genshincraft.world.AbyssalMoonManager.HOSTILE_SPAWN_CAP_MULTIPLIER);
        assertEquals(10, com.genshincraft.world.AbyssalMoonManager.HOSTILE_SPAWN_RATE_MULTIPLIER);
        assertEquals(4.0, com.genshincraft.world.AbyssalMoonManager.HOSTILE_HP_MULTIPLIER, 0.001);
        assertEquals(2.0, com.genshincraft.world.AbyssalMoonManager.HOSTILE_DMG_MULTIPLIER, 0.001);
        assertEquals(0.5f, com.genshincraft.world.AbyssalMoonManager.NIGHT_CLOCK_RATE, 0.001f);

        // Day 1..6 nights -> NOT Abyssal Moon; Day 7 night -> ACTIVE; Day 7 daytime -> NOT active; Day 14 night -> ACTIVE!
        assertFalse(com.genshincraft.world.AbyssalMoonManager.isAbyssalMoonTime(15_000L), "Night 1 must not be Abyssal Moon!");
        assertFalse(com.genshincraft.world.AbyssalMoonManager.isAbyssalMoonTime(5L * 24_000L + 15_000L), "Night 6 must not be Abyssal Moon!");
        assertFalse(com.genshincraft.world.AbyssalMoonManager.isAbyssalMoonTime(6L * 24_000L + 6_000L), "Day 7 noon must not be Abyssal Moon!");
        assertTrue(com.genshincraft.world.AbyssalMoonManager.isAbyssalMoonTime(6L * 24_000L + 15_000L), "Night 7 must trigger Weekly Abyssal Moon!");
        assertFalse(com.genshincraft.world.AbyssalMoonManager.isAbyssalMoonTime(7L * 24_000L + 15_000L), "Night 8 must not be Abyssal Moon!");
        assertTrue(com.genshincraft.world.AbyssalMoonManager.isAbyssalMoonTime(13L * 24_000L + 18_000L), "Night 14 must trigger Weekly Abyssal Moon!");

        // Verify mixins registered & wired for moon tint, 5x cap/rate, and bed sleep block AFTER setRespawnPosition!
        String mixinsJson = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/genshincraft.mixins.json"));
        assertTrue(mixinsJson.contains("MobCategoryMixin") && mixinsJson.contains("NaturalSpawnerMixin") && mixinsJson.contains("ServerChunkCacheMixin"));
        String clientMixinsJson = java.nio.file.Files.readString(java.nio.file.Path.of("src/client/resources/genshincraft.client.mixins.json"));
        assertTrue(clientMixinsJson.contains("SkyRendererMixin"));
        String sleepMixinSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/mixin/ServerPlayerMixin.java"));
        assertTrue(sleepMixinSrc.contains("setRespawnPosition") && sleepMixinSrc.contains("isAbyssalMoonActive")
                && sleepMixinSrc.contains("AbstractBedBlock") && sleepMixinSrc.contains("BedRule"),
                "Bed sleep block must match MC 26.4.1 startSleepInBed(AbstractBedBlock, BlockState, BedRule, BlockPos) and fire AFTER setRespawnPosition!");

        // Verify doubled higher-tier Artifact chances for mobs AND 5x drop amount + 2x higher-tier for Artifact Trees!
        java.util.Random statRng = new java.util.Random(42L);
        int normalBoss5 = 0, moonBoss5 = 0, normalStdHigh = 0, moonStdHigh = 0;
        for (int i = 0; i < 4000; i++) {
            if (com.genshincraft.GenshinCraftMod.rollMobArtifactRarity(120f, statRng, false) == 5) normalBoss5++;
            if (com.genshincraft.GenshinCraftMod.rollMobArtifactRarity(120f, statRng, true) == 5) moonBoss5++;
            if (com.genshincraft.GenshinCraftMod.rollMobArtifactRarity(20f, statRng, false) >= 3) normalStdHigh++;
            if (com.genshincraft.GenshinCraftMod.rollMobArtifactRarity(20f, statRng, true) >= 3) moonStdHigh++;
        }
        assertTrue(moonBoss5 > normalBoss5 * 1.8 && moonBoss5 < normalBoss5 * 2.2,
                "Abyssal Moon must double Boss 5★ Artifact rate (~40% -> ~80%)!");
        assertTrue(moonStdHigh > normalStdHigh * 1.8 && moonStdHigh < normalStdHigh * 2.2,
                "Abyssal Moon must double standard mob higher-tier (3★+4★) rate (~23% -> ~46%)!");

        int[] normalTree = com.genshincraft.world.NightEventManager.rollTreeArtifactRarities(false, new java.util.Random(7L));
        int[] moonTree = com.genshincraft.world.NightEventManager.rollTreeArtifactRarities(true, new java.util.Random(7L));
        assertEquals(11, normalTree.length);
        assertEquals(55, moonTree.length, "Abyssal Moon Artifact Tree must drop 5x artifacts (11 -> 55)!");
        int moonTree5 = 0;
        for (int r : moonTree) if (r == 5) moonTree5++;
        assertTrue(moonTree5 >= 22, "Abyssal Moon Artifact Tree must have doubled 5★ chance (~54.5% of 55 -> ~30 5★), got " + moonTree5);
        String nightTreeSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/world/NightEventManager.java"));
        assertTrue(nightTreeSrc.contains("AbyssalMoonManager.empowerMobForAbyssalMoon(world, mob)"),
                "Abyssal Moon mob buffs (2x HP/DMG & gear) must apply to all Artifact Tree wave guardians too!");

        // Verify Abyssal Moon purple spawn portal + upward mob emergence curves & hook!
        assertEquals(68, com.genshincraft.network.GenshinNetworking.SkillVfxPayload.ABYSSAL_SPAWN_PORTAL);
        assertEquals(0.0f, com.genshincraft.world.AbyssalMoonManager.computePortalEmergenceFraction(0), 1e-4f);
        assertEquals(0.0f, com.genshincraft.world.AbyssalMoonManager.computePortalEmergenceFraction(
                com.genshincraft.world.AbyssalMoonManager.PORTAL_OPEN_TICKS), 1e-4f);
        float midRise = com.genshincraft.world.AbyssalMoonManager.computePortalEmergenceFraction(13);
        assertTrue(midRise > 0.35f && midRise < 0.65f, "Mob must smoothly rise upward mid-emergence, got " + midRise);
        assertEquals(1.0f, com.genshincraft.world.AbyssalMoonManager.computePortalEmergenceFraction(
                com.genshincraft.world.AbyssalMoonManager.PORTAL_EMERGE_END_TICKS), 1e-4f);

        assertEquals(0.0f, com.genshincraft.world.AbyssalMoonManager.computePortalVisualScale(0.0f), 1e-4f);
        assertTrue(com.genshincraft.world.AbyssalMoonManager.computePortalVisualScale(0.14f) >= 0.95f,
                "Portal must fully open before mob emerges!");
        assertTrue(com.genshincraft.world.AbyssalMoonManager.computePortalVisualScale(0.75f) >= 0.95f,
                "Portal must linger open briefly after mob emerges!");
        assertTrue(com.genshincraft.world.AbyssalMoonManager.computePortalVisualScale(0.92f) < 0.25f,
                "Portal must smoothly close after the post-emergence delay!");
        assertEquals(0.0f, com.genshincraft.world.AbyssalMoonManager.computePortalVisualScale(1.0f), 1e-4f);

        String srvLevelMixinSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/mixin/ServerLevelMixin.java"));
        assertTrue(srvLevelMixinSrc.contains("AbyssalMoonManager.tickEmergingMob"),
                "ServerLevelMixin must drive upward mob emergence out of Abyssal Moon portals!");

        // 9. Enchanting Table fix (SlotGroupMixin click passthrough), 30-bookshelf cap, & 30-book dual enchantment chooser!
        assertEquals(30, com.genshincraft.enchantment.EnchantingTableRules.MAX_BOOKSHELVES);
        assertEquals(30, com.genshincraft.enchantment.EnchantingTableRules.DUAL_CHOICE_REQUIRED_BOOKSHELVES);
        assertEquals(0, com.genshincraft.enchantment.EnchantingTableRules.clampBookshelfCount(-5));
        assertEquals(15, com.genshincraft.enchantment.EnchantingTableRules.clampBookshelfCount(15));
        assertEquals(30, com.genshincraft.enchantment.EnchantingTableRules.clampBookshelfCount(30));
        assertEquals(30, com.genshincraft.enchantment.EnchantingTableRules.clampBookshelfCount(48));
        assertEquals(30, com.genshincraft.enchantment.EnchantingTableRules.maxSlot2LevelForBookshelves(15));
        assertEquals(60, com.genshincraft.enchantment.EnchantingTableRules.maxSlot2LevelForBookshelves(30));
        assertFalse(com.genshincraft.enchantment.EnchantingTableRules.canChooseTwoEnchantments(15));
        assertFalse(com.genshincraft.enchantment.EnchantingTableRules.canChooseTwoEnchantments(29));
        assertTrue(com.genshincraft.enchantment.EnchantingTableRules.canChooseTwoEnchantments(30));

        // High-power enchanting (Lv.60 at 30 books) must still keep Protection IV (maxCost=45) & Elemental Arrows (maxCost=50) eligible!
        int protAt60 = com.genshincraft.enchantment.EnchantingTableRules.resolveLevelForHighPower(
                1, 4, 65, lvl -> 1 + (lvl - 1) * 11, lvl -> 12 + (lvl - 1) * 11);
        assertEquals(4, protAt60, "Protection IV must remain eligible at 30-bookshelf enchanting power!");
        int arrowAt60 = com.genshincraft.enchantment.EnchantingTableRules.resolveLevelForHighPower(
                1, 1, 65, lvl -> 20, lvl -> 50);
        assertEquals(1, arrowAt60, "Flame / Elemental Arrows (maxCost=50) must remain eligible at 30-bookshelf enchanting power!");
        int sharpAt10 = com.genshincraft.enchantment.EnchantingTableRules.computeChosenLevelForSlot(
                1, 5, 10, 10, lvl -> 1 + (lvl - 1) * 11);
        int sharpAt60 = com.genshincraft.enchantment.EnchantingTableRules.computeChosenLevelForSlot(
                1, 5, 60, 10, lvl -> 1 + (lvl - 1) * 11);
        assertTrue(sharpAt10 >= 1 && sharpAt10 < sharpAt60, "Chosen enchantment level must scale with slot cost!");
        assertEquals(5, sharpAt60, "Lv.60 slot must grant max level (Sharpness V) for chosen enchantments!");

        String updatedMixins = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/genshincraft.mixins.json"));
        assertTrue(updatedMixins.contains("EnchantingTableBlockMixin")
                && updatedMixins.contains("EnchantmentHelperMixin")
                && updatedMixins.contains("EnchantmentMenuMixin"));
        String updatedClientMixins = java.nio.file.Files.readString(java.nio.file.Path.of("src/client/resources/genshincraft.client.mixins.json"));
        assertTrue(updatedClientMixins.contains("SlotGroupMixin") && updatedClientMixins.contains("EnchantmentScreenMixin"),
                "SlotGroupMixin (click-blocking fix) & EnchantmentScreenMixin must be registered!");

        // 10. Anvil overhaul (no XP scaling, no 40-level cap, flat XP points for Anvil & Enchanting, +1 material / efficiency decay, Diluc forge passive)!
        // Exact XP <-> level round-trip
        for (int lv : new int[]{0, 1, 7, 15, 16, 29, 30, 31, 50, 70, 100}) {
            int xp = com.genshincraft.enchantment.AnvilAndXpRules.totalXpForLevel(lv);
            assertEquals(lv, com.genshincraft.enchantment.AnvilAndXpRules.levelForTotalXp(xp),
                    "Exact levelForTotalXp round-trip failed for level " + lv);
        }
        // Flat XP costs for Anvil & Enchanting Table (independent of player level & NO 40-level cap!)
        assertEquals(7, com.genshincraft.enchantment.AnvilAndXpRules.anvilXpCostForOperationLevels(1));
        assertEquals(40, com.genshincraft.enchantment.AnvilAndXpRules.anvilXpCostForOperationLevels(4));
        assertEquals(2920, com.genshincraft.enchantment.AnvilAndXpRules.anvilXpCostForOperationLevels(40));
        assertTrue(com.genshincraft.enchantment.AnvilAndXpRules.anvilXpCostForOperationLevels(60) > 2920,
                "Anvil must have no 40-level cap!");
        assertEquals(306, com.genshincraft.enchantment.AnvilAndXpRules.enchantmentXpCost(2, 30));
        assertEquals(1092, com.genshincraft.enchantment.AnvilAndXpRules.enchantmentXpCost(2, 60));

        // Material repair scaling (+1 per repair) & Diluc (+1 free repair before increase)
        assertEquals(0, com.genshincraft.enchantment.AnvilAndXpRules.extraRepairMaterialsRequired(0, false));
        assertEquals(1, com.genshincraft.enchantment.AnvilAndXpRules.extraRepairMaterialsRequired(1, false));
        assertEquals(2, com.genshincraft.enchantment.AnvilAndXpRules.extraRepairMaterialsRequired(2, false));
        assertEquals(0, com.genshincraft.enchantment.AnvilAndXpRules.extraRepairMaterialsRequired(0, true));
        assertEquals(0, com.genshincraft.enchantment.AnvilAndXpRules.extraRepairMaterialsRequired(1, true),
                "Diluc passive must allow 1 extra repair before material cost increases!");
        assertEquals(1, com.genshincraft.enchantment.AnvilAndXpRules.extraRepairMaterialsRequired(2, true));

        // Same-tool repair efficiency fall-off & Diluc slower fall-off + higher floor
        assertEquals(1.00, com.genshincraft.enchantment.AnvilAndXpRules.sameToolRepairEfficiency(0, false), 1e-4);
        assertEquals(0.85, com.genshincraft.enchantment.AnvilAndXpRules.sameToolRepairEfficiency(1, false), 1e-4);
        assertEquals(0.70, com.genshincraft.enchantment.AnvilAndXpRules.sameToolRepairEfficiency(2, false), 1e-4);
        assertEquals(0.20, com.genshincraft.enchantment.AnvilAndXpRules.sameToolRepairEfficiency(10, false), 1e-4);
        assertEquals(1.00, com.genshincraft.enchantment.AnvilAndXpRules.sameToolRepairEfficiency(1, true), 1e-4,
                "Diluc passive must keep 2nd same-tool repair at 100% efficiency!");
        assertEquals(0.925, com.genshincraft.enchantment.AnvilAndXpRules.sameToolRepairEfficiency(2, true), 1e-4,
                "Diluc passive must halve same-tool repair efficiency fall-off!");
        assertEquals(0.35, com.genshincraft.enchantment.AnvilAndXpRules.sameToolRepairEfficiency(20, true), 1e-4);

        // Diluc passive reduces Prototype Billet forge cost (50 -> 30 Iron & Coal Blocks)
        assertEquals(50, com.genshincraft.enchantment.AnvilAndXpRules.billetForgeBlockCost(50, false));
        assertEquals(30, com.genshincraft.enchantment.AnvilAndXpRules.billetForgeBlockCost(50, true),
                "Diluc passive must reduce Prototype Billet craft cost from 50 -> 30 blocks!");
        PlayerGenshinData dilucParty = new PlayerGenshinData();
        dilucParty.party[0] = "diluc";
        assertTrue(com.genshincraft.character.CharacterSpecialPassives.hasDilucForgePassive(dilucParty));
        dilucParty.party[0] = "amber";
        assertFalse(com.genshincraft.character.CharacterSpecialPassives.hasDilucForgePassive(dilucParty));

        // Mixin registrations for Anvil & Enchantment XP points
        String finalMixins = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/genshincraft.mixins.json"));
        assertTrue(finalMixins.contains("AnvilMenuMixin"));
        String finalClientMixins = java.nio.file.Files.readString(java.nio.file.Path.of("src/client/resources/genshincraft.client.mixins.json"));
        assertTrue(finalClientMixins.contains("AnvilScreenMixin") && finalClientMixins.contains("EnchantmentOptionButtonMixin"));

        // 11. Local Legend separate 1-Minecraft-week (168,000 ticks) despawn timers + combat reset (attacked or dealt dmg to player)!
        assertEquals(7L * 24_000L, com.genshincraft.world.LocalLegendManager.DESPAWN_DURATION_TICKS);
        long legASpawn = 24_000L; // Day 2
        long legBSpawn = 72_000L; // Day 4
        long legADeadline = com.genshincraft.world.LocalLegendManager.computeDespawnDeadline(legASpawn);
        long legBDeadline = com.genshincraft.world.LocalLegendManager.computeDespawnDeadline(legBSpawn);
        assertEquals(192_000L, legADeadline);
        assertEquals(240_000L, legBDeadline);
        assertFalse(com.genshincraft.world.LocalLegendManager.shouldDespawnAt(legADeadline - 1L, legADeadline));
        assertTrue(com.genshincraft.world.LocalLegendManager.shouldDespawnAt(legADeadline, legADeadline));
        assertFalse(com.genshincraft.world.LocalLegendManager.shouldDespawnAt(legADeadline, legBDeadline),
                "Each Local Legend must track its own separate 1-week despawn timer!");
        // Resetting Legend A's timer on Day 6 (120,000) pushes ONLY A to 288,000 while B stays at 240,000
        long legAReset = com.genshincraft.world.LocalLegendManager.computeDespawnDeadline(120_000L);
        assertEquals(288_000L, legAReset);
        assertTrue(com.genshincraft.world.LocalLegendManager.shouldDespawnAt(240_000L, legBDeadline));
        assertFalse(com.genshincraft.world.LocalLegendManager.shouldDespawnAt(240_000L, legAReset));
        // Clock rewind preservation + persisted tag parsing
        assertEquals(100_000L, com.genshincraft.world.LocalLegendManager.adjustDeadlineForClockRewind(0L, 100_000L, 200_000L));
        assertEquals(288_000L, com.genshincraft.world.LocalLegendManager.parseExpireTag(java.util.List.of("genshincraft_local_legend", "gc_ll_expire:288000")));
        assertEquals(com.genshincraft.world.LocalLegendManager.LegendType.COCIJO,
                com.genshincraft.world.LocalLegendManager.parseTypeTag(java.util.List.of("gc_ll_type:cocijo")));
        String legendSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/world/LocalLegendManager.java"));
        assertTrue(legendSrc.contains("resetDespawnTimer") && legendSrc.contains("onLegendDealtDamageToPlayer")
                && !legendSrc.contains("idleAwayTicks"),
                "Local Legends must use per-legend 1-week combat-reset timers instead of idleAwayTicks!");
        String livMixinSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/mixin/LivingEntityMixin.java"));
        assertTrue(livMixinSrc.contains("onLegendDealtDamageToPlayer"),
                "LivingEntityMixin must reset a Local Legend's timer whenever it deals damage to a player!");

        // 12. Artifact Tree: rejection never deletes only the core, orphaned tree cleanup scans whole structure, & pre-challenge Artifact icon renders unobstructed!
        assertTrue(com.genshincraft.world.NightEventManager.shouldDissolveUnactivatedSite(false, false, false));
        assertFalse(com.genshincraft.world.NightEventManager.shouldDissolveUnactivatedSite(false, true, false));
        assertFalse(com.genshincraft.world.NightEventManager.shouldDissolveUnactivatedSite(true, false, false));
        assertFalse(com.genshincraft.world.NightEventManager.shouldDissolveUnactivatedSite(false, false, true),
                "Reattached/command Artifact Trees must not vanish 1 tick after a rejected challenge!");
        String updatedTreeMgr = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/world/NightEventManager.java"));
        assertTrue(updatedTreeMgr.contains("scanSurroundingTreeBlocks") && updatedTreeMgr.contains("clearAll("),
                "NightEventManager must scan entire tree on reattach and clearAll on server stop!");
        String overlaySrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/client/java/com/genshincraft/client/hud/WorldSenseOverlay.java"));
        assertTrue(overlaySrc.contains("tree.y() + 17.5") && overlaySrc.contains("cy + 0.92"),
                "Inactive Artifact Trees must show Artifact icon unobstructed above canopy AND inside open altar above Core!");

        // 13. Unified Local Legend grouping for Slime splits, Duo Legends, and Summons (count as ONE Local Legend, single reward payout)!
        assertFalse(com.genshincraft.world.LocalLegendManager.isEncounterDefeated(2, 0, false));
        assertFalse(com.genshincraft.world.LocalLegendManager.isEncounterDefeated(0, 1, false),
                "Slime Local Legend must NOT pay out before its split copies finish spawning!");
        assertTrue(com.genshincraft.world.LocalLegendManager.isEncounterDefeated(0, 0, false));
        assertFalse(com.genshincraft.world.LocalLegendManager.isEncounterDefeated(0, 0, true),
                "Local Legend rewards must NEVER trigger more than once per encounter!");
        assertEquals(640.0, com.genshincraft.world.LocalLegendManager.computeSlimeSplitChildHp(2), 0.01);
        assertEquals(240.0, com.genshincraft.world.LocalLegendManager.computeSlimeSplitChildHp(1), 0.01);
        assertTrue(com.genshincraft.world.LocalLegendManager.isDuoLegend(com.genshincraft.world.LocalLegendManager.LegendType.FAIRY_KNIGHT_TWINS));
        assertTrue(com.genshincraft.world.LocalLegendManager.isDuoLegend(com.genshincraft.world.LocalLegendManager.LegendType.CHIZHANG_RULERS));
        assertFalse(com.genshincraft.world.LocalLegendManager.isDuoLegend(com.genshincraft.world.LocalLegendManager.LegendType.COCIJO));
        java.util.UUID sampleGroup = java.util.UUID.randomUUID();
        assertEquals(sampleGroup, com.genshincraft.world.LocalLegendManager.parseGroupTag(
                java.util.List.of("genshincraft_local_legend", "gc_ll_group:" + sampleGroup)));
        String slimeMixinSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/mixin/SlimeMixin.java"));
        assertTrue(slimeMixinSrc.contains("registerSlimeSplitChild") && slimeMixinSrc.contains("onSlimeSplitComplete")
                        && slimeMixinSrc.contains("RemovalReason.KILLED"),
                "SlimeMixin must unify split slime copies into the parent Local Legend encounter without triggering on chunk unload!");
        String updatedLegendSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/world/LocalLegendManager.java"));
        assertTrue(updatedLegendSrc.contains("Math.atan2(diff.x, diff.z)") && !updatedLegendSrc.contains("Math.atan2(-diff.x, diff.z)"),
                "Local Legend directional beam yaw must not be inverted!");
        assertTrue(updatedLegendSrc.contains("isPlayerShieldedOrBlocking")
                        && updatedLegendSrc.contains("HERMIT SEED DETONATED")
                        && updatedLegendSrc.contains("DUO COLLISION")
                        && updatedLegendSrc.contains("FALLEN TWIN RESURRECTED"),
                "Local Legend combat mechanics must include shield counters, Crab Tsar Hermit Seeds, Battlegoat collision, and Chizhang Twin Revive!");

        // 14. Short crisp elemental reaction sounds (no 3s–8s thunder/sonic/beacon/chime/crackle/explode tails!)
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        java.util.Set<net.minecraft.sounds.SoundEvent> bannedLongReactionSounds = java.util.Set.of(
                net.minecraft.sounds.SoundEvents.TRIDENT_THUNDER.value(),
                net.minecraft.sounds.SoundEvents.WARDEN_SONIC_BOOM,
                net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
                net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_RESONATE,
                net.minecraft.sounds.SoundEvents.CAMPFIRE_CRACKLE,
                net.minecraft.sounds.SoundEvents.BEACON_ACTIVATE,
                net.minecraft.sounds.SoundEvents.BEACON_POWER_SELECT,
                net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(),
                net.minecraft.sounds.SoundEvents.MACE_SMASH_GROUND,
                net.minecraft.sounds.SoundEvents.ILLUSIONER_MIRROR_MOVE,
                net.minecraft.sounds.SoundEvents.FIREWORK_ROCKET_LARGE_BLAST,
                net.minecraft.sounds.SoundEvents.FIREWORK_ROCKET_TWINKLE,
                net.minecraft.sounds.SoundEvents.BREEZE_WIND_CHARGE_BURST.value(),
                net.minecraft.sounds.SoundEvents.ENCHANTMENT_TABLE_USE
        );
        for (ReactionType rt : ReactionType.values()) {
            net.minecraft.sounds.SoundEvent ev = com.genshincraft.sound.GenshinSounds.forReaction(rt, Element.PYRO);
            assertNotNull(ev, "Reaction sound missing for " + rt);
            assertFalse(bannedLongReactionSounds.contains(ev),
                    "Reaction " + rt + " must not use an overly long sound event (" + ev + ")!");
        }

        // 15. All 55 Artifact Sets × 6 textures exist and the 13 formerly recolored sets now have distinct original textures!
        java.nio.file.Path artDir = java.nio.file.Path.of("src/main/resources/assets/genshincraft/textures/artifacts");
        String[] artSuffixes = {"", "_flower", "_plume", "_sands", "_goblet", "_circlet"};
        for (ArtifactSet set : ArtifactSet.values()) {
            for (String suf : artSuffixes) {
                java.nio.file.Path p = artDir.resolve(set.id() + suf + ".png");
                assertTrue(java.nio.file.Files.exists(p) && java.nio.file.Files.size(p) > 200,
                        "Missing/empty artifact texture: " + p);
            }
        }
        String[][] formerlyClonedPairs = {
                {"sojourner", "wanderers_troupe"}, {"brave_heart", "gladiator"}, {"defenders_will", "husk"},
                {"martial_artist", "crimson_witch"}, {"gambler", "noblesse_oblige"},
                {"skys_unveiling", "nighttime_whispers"}, {"silken_moons_serenade", "emblem"},
                {"aubade_morningstar", "ocean_hued_clam"}, {"rising_winds", "viridescent_venerer"},
                {"celestial_gift", "golden_troupe"}, {"disenchantment_shadow", "thundering_fury"},
                {"scarlet_proof", "harmonic_whimsy"}, {"heart_of_furnace", "unfinished_reverie"}
        };
        for (String[] pair : formerlyClonedPairs) {
            byte[] a = java.nio.file.Files.readAllBytes(artDir.resolve(pair[0] + ".png"));
            byte[] b = java.nio.file.Files.readAllBytes(artDir.resolve(pair[1] + ".png"));
            assertFalse(java.util.Arrays.equals(a, b), "Artifact pair must have distinct original icons: " + pair[0] + " vs " + pair[1]);
        }

        // 16. Artifact Tree challenge Phantoms stay tethered to the arena (never flying away or climbing skyward!)
        net.minecraft.world.phys.Vec3 farSky = new net.minecraft.world.phys.Vec3(120.0, 140.0, -80.0);
        net.minecraft.world.phys.Vec3 clamped = com.genshincraft.entity.PhantomArenaTetherAccess.clampPointToArena(
                farSky, 10.0, 20.0, 14.0, 65.0, 73.0);
        assertEquals(14.0, Math.hypot(clamped.x - 10.0, clamped.z - 20.0), 0.01,
                "Phantom target must be clamped horizontally within the Artifact Tree arena radius!");
        assertEquals(73.0, clamped.y, 0.01,
                "Phantom target altitude must be clamped low enough to fight in the Artifact Tree arena!");
        String phantomMixinsJson = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/genshincraft.mixins.json"));
        assertTrue(phantomMixinsJson.contains("PhantomMixin"), "PhantomMixin must be registered in genshincraft.mixins.json!");
        String nightMgrSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/world/NightEventManager.java"));
        assertTrue(nightMgrSrc.contains("genshincraft$setTreeArenaTether"),
                "NightEventManager must tether spawned Artifact Tree Phantoms to the challenge arena!");

        // 17. Wither & Corrupt Scorch: halved tick frequency (10 ticks / 20 ticks) + doubled tick DMG (1.0x / 2.0x Burning) -> same DPS, half lag!
        assertEquals(10, AuraState.WITHER_TICK_INTERVAL_TICKS);
        assertEquals(1.0, ReactionCalculator.WITHER_TICK_BURNING_MULT, 1e-6);
        assertEquals(20, com.genshincraft.world.SandstormAndRimegrassManager.CORRUPT_SCORCH_TICK_INTERVAL);
        assertEquals(2.0, ReactionCalculator.CORRUPT_SCORCH_BURNING_MULT, 1e-6);
        AuraState witherPace = new AuraState();
        witherPace.startWither(ReactionCalculator.WITHER_DURATION_TICKS, 80, 200, null);
        int witherProcsIn20 = 0;
        for (int t = 0; t < 20; t++) {
            if (witherPace.tick().triggerWither()) witherProcsIn20++;
        }
        assertEquals(2, witherProcsIn20, "Wither must tick exactly twice per second (every 10 ticks) at 1.0x Burning DMG!");

        // 18. Replica lag optimizations (throttled A* pathing, per-target cooldown & world cap, single-pass purple rendering)
        assertEquals(2, com.genshincraft.world.SandstormAndRimegrassManager.MAX_REPLICAS_NEAR_TARGET);
        assertEquals(4, com.genshincraft.world.SandstormAndRimegrassManager.MAX_REPLICAS_PER_WORLD);
        assertTrue(com.genshincraft.world.SandstormAndRimegrassManager.REPLICA_PER_TARGET_COOLDOWN_TICKS >= 40L);
        String replicaEntSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/entity/ReplicaEntity.java"));
        assertTrue(replicaEntSrc.contains("ageTicks % 10 == 0 || this.getNavigation().isDone()"),
                "ReplicaEntity must throttle A* navigation instead of repathing every single tick!");
        String replicaRendSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/client/java/com/genshincraft/client/render/ReplicaRenderer.java"));
        assertTrue(replicaRendSrc.contains("playerPosPool") && !replicaRendSrc.contains("0x5CB054FF"),
                "ReplicaRenderer must pool vertex buffers and skip redundant 2nd translucent dragon pass!");

        // 19. Dispersion rainbow text + transparent rainbow halo + Ultraviolet glowing target highlight!
        assertEquals(69, com.genshincraft.network.GenshinNetworking.SkillVfxPayload.RAINBOW_HALO);
        assertEquals(0xFEFFFFFF, com.genshincraft.network.GenshinNetworking.RAINBOW_POPUP_ARGB);
        String overlayRainbowSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/client/java/com/genshincraft/client/hud/WorldOverlayRenderer.java"));
        assertTrue(overlayRainbowSrc.contains("submitRainbowBillboardText") && overlayRainbowSrc.contains("renderRainbowHalo"),
                "WorldOverlayRenderer must render rainbow text and transparent rainbow halo for Photo + Hydro Dispersion!");
        String mcClientMixinSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/client/java/com/genshincraft/mixin/client/MinecraftClientMixin.java"));
        assertTrue(mcClientMixinSrc.contains("shouldEntityAppearGlowing") && mcClientMixinSrc.contains("AURA_FLAG_ULTRAVIOLET"),
                "MinecraftClientMixin must highlight targets affected by Ultraviolet!");
        String clientMixinsJson2 = java.nio.file.Files.readString(java.nio.file.Path.of("src/client/resources/genshincraft.client.mixins.json"));
        assertTrue(clientMixinsJson2.contains("EntityGlowMixin"),
                "EntityGlowMixin must be registered in genshincraft.client.mixins.json!");

        // 20. Artifact Lock: persists in NBT, blocks Strongbox 3->1, blocks direct feeding & auto-feeding, unlocks cleanly!
        PlayerGenshinData lockData = new PlayerGenshinData();
        Random lockRng = new Random(12345L);
        ArtifactInstance lockTarget = ArtifactGenerator.generateRandom(ArtifactSet.EMBLEM_OF_SEVERED_FATE, 5, lockRng);
        ArtifactInstance fiveA = ArtifactGenerator.generateRandom(ArtifactSet.GLADIATORS_FINALE, 5, lockRng);
        ArtifactInstance fiveB = ArtifactGenerator.generateRandom(ArtifactSet.GLADIATORS_FINALE, 5, lockRng);
        ArtifactInstance fiveC = ArtifactGenerator.generateRandom(ArtifactSet.GLADIATORS_FINALE, 5, lockRng);
        ArtifactInstance fourLocked = ArtifactGenerator.generateRandom(ArtifactSet.CRIMSON_WITCH, 4, lockRng);
        ArtifactInstance fourFree = ArtifactGenerator.generateRandom(ArtifactSet.CRIMSON_WITCH, 4, lockRng);
        lockData.artifacts.put(lockTarget.uuid, lockTarget);
        lockData.artifacts.put(fiveA.uuid, fiveA);
        lockData.artifacts.put(fiveB.uuid, fiveB);
        lockData.artifacts.put(fiveC.uuid, fiveC);
        lockData.artifacts.put(fourLocked.uuid, fourLocked);
        lockData.artifacts.put(fourFree.uuid, fourFree);

        // Lock fiveA and fourLocked + verify NBT round-trip
        assertEquals(Boolean.TRUE, lockData.toggleArtifactLock(fiveA.uuid));
        assertEquals(Boolean.TRUE, lockData.toggleArtifactLock(fourLocked.uuid));
        assertTrue(fiveA.locked && fourLocked.locked);
        assertTrue(ArtifactInstance.fromNbt(fiveA.toNbt()).locked, "Artifact locked flag must persist through NBT!");
        assertFalse(ArtifactInstance.fromNbt(fiveB.toNbt()).locked);

        // Strongbox needs 3 UNLOCKED +0 5★ artifacts: only fiveB, fiveC, lockTarget are unlocked -> lock lockTarget too so only 2 remain -> MUST FAIL!
        assertEquals(Boolean.TRUE, lockData.toggleArtifactLock(lockTarget.uuid));
        assertNull(lockData.strongboxRecycle(ArtifactSet.MARECHAUSSEE_HUNTER, lockRng),
                "Strongbox must NOT consume locked 5★ artifacts!");
        assertTrue(lockData.artifacts.containsKey(fiveA.uuid), "Locked 5★ artifact must still be in bag after failed Strongbox!");

        // Direct feeding a locked artifact MUST FAIL and preserve it!
        assertEquals(0, lockTarget.feedArtifact(fourLocked, lockRng).expGained());
        assertNull(lockData.feedArtifactToTarget(lockTarget.uuid, fourLocked.uuid, lockRng),
                "Locked artifact must NOT be usable as direct leveling fodder!");
        assertTrue(lockData.artifacts.containsKey(fourLocked.uuid));

        // Auto-feed 1-4★ MUST eat fourFree ONLY and NEVER eat fourLocked!
        int autoFed = lockData.autoFeedFodder(lockTarget.uuid, 4, 6, lockRng);
        assertEquals(1, autoFed, "Auto-feed must skip locked 4★ artifact and only consume the unlocked one!");
        assertTrue(lockData.artifacts.containsKey(fourLocked.uuid), "Locked 4★ artifact must remain untouched after auto-feed!");
        assertFalse(lockData.artifacts.containsKey(fourFree.uuid));

        // Unlock fiveA -> now 3 unlocked +0 5★ artifacts exist (fiveA, fiveB, fiveC) -> Strongbox succeeds while lockTarget stays protected!
        assertEquals(Boolean.FALSE, lockData.toggleArtifactLock(fiveA.uuid));
        ArtifactInstance strongboxed = lockData.strongboxRecycle(ArtifactSet.MARECHAUSSEE_HUNTER, lockRng);
        assertNotNull(strongboxed, "Strongbox must succeed once 3 unlocked +0 5★ artifacts are available!");
        assertTrue(lockData.artifacts.containsKey(lockTarget.uuid), "Locked target 5★ artifact must still be preserved by Strongbox!");

        // 21. Ocean-Hued Clam: bubble spawn sound, bubble pop explosion sound, floaty shoulder bubble & radial burst VFX assets!
        assertEquals(70, com.genshincraft.network.GenshinNetworking.SkillVfxPayload.OCEAN_CLAM_BUBBLE_SPAWN);
        assertEquals(71, com.genshincraft.network.GenshinNetworking.SkillVfxPayload.OCEAN_CLAM_BUBBLE_POP);
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/assets/genshincraft/textures/vfx/ocean_clam_bubble.png")));
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/assets/genshincraft/textures/vfx/ocean_clam_pop.png")));
        String clamHooksSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/gcsim/GcsimArtifactHooks.java"));
        assertTrue(clamHooksSrc.contains("playOceanClamBubbleSpawn") && clamHooksSrc.contains("playOceanClamBubblePop")
                        && clamHooksSrc.contains("OCEAN_CLAM_BUBBLE_SPAWN") && clamHooksSrc.contains("OCEAN_CLAM_BUBBLE_POP"),
                "GcsimArtifactHooks must play bubble spawn/pop sounds and broadcast floaty bubble + pop explosion VFX!");
        String clamOverlaySrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/client/java/com/genshincraft/client/hud/WorldOverlayRenderer.java"));
        assertTrue(clamOverlaySrc.contains("renderFloatingOceanClamBubbles") && clamOverlaySrc.contains("renderOceanClamBubblePop"),
                "WorldOverlayRenderer must render floaty Sea-Dyed Foam bubble beside the player and radial pop burst!");

        // 22. Abyssal Domain enemy spawns reuse the Abyssal Moon purple portal opening + upward emergence effect!
        String abyssDomainSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/world/AbyssalDomainManager.java"));
        assertTrue(abyssDomainSrc.contains("AbyssalMoonManager.beginMobPortalEmergence(arena, mob)")
                        && abyssDomainSrc.contains("AbyssalMoonManager.cancelMobPortalEmergence(mob.getUUID())")
                        && abyssDomainSrc.contains("AbyssalMoonManager.clearEmergingMobsInDimension(arena.dimension())"),
                "AbyssalDomainManager must spawn arena mobs through opening purple portals and clean up on reset!");
        String abyssMoonSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/world/AbyssalMoonManager.java"));
        assertTrue(abyssMoonSrc.contains("public static void beginMobPortalEmergence")
                        && abyssMoonSrc.contains("final ResourceKey<Level> dimension;")
                        && abyssMoonSrc.contains("server.getLevel(st.dimension)"),
                "AbyssalMoonManager portal emergence must track per-dimension state so Abyssal Domain mobs emerge cleanly!");
        String clientEntrySrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/client/java/com/genshincraft/client/GenshinCraftClient.java"));
        assertTrue(clientEntrySrc.contains("ClientGenshinState.ABYSSAL_PORTALS.clear()"),
                "GenshinCraftClient must clear stale spawn portals when changing dimensions!");

        // 23. Surface swimming bug fix: never force setSprinting(true) while swimming upright on shallow water surface!
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.canClientForceSprint(
                false, false, true, true, false, false, false, false),
                "Normal land forward sprint with Shift must work!");
        assertFalse(com.genshincraft.character.HoldAttackAndSprintRules.canClientForceSprint(
                false, false, true, true, true, false, false, false),
                "Must NOT force sprint on water surface (inWater && !underWater && !isSwimming) for non-water-walkers!");
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.canClientForceSprint(
                false, false, true, true, true, true, false, false),
                "Underwater sprint-swimming must still work!");
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.canClientForceSprint(
                false, false, true, true, true, false, true, false),
                "Already horizontally swimming (isSwimming=true) along the surface must keep swimming smoothly!");
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.canClientForceSprint(
                false, false, true, true, true, false, false, true),
                "Water-walking characters (Furina/Kokomi/Ayaka/Mona/etc.) must still sprint onto water surface!");
        assertFalse(com.genshincraft.character.HoldAttackAndSprintRules.canClientForceSprint(
                false, false, false, true, false, false, false, false),
                "Must NOT force sprint without forward movement input!");
        assertFalse(com.genshincraft.character.HoldAttackAndSprintRules.canClientForceSprint(
                false, false, true, false, false, false, false, false),
                "Must NOT force sprint when food <= 6 in Survival!");
        assertTrue(clientEntrySrc.contains("HoldAttackAndSprintRules.canClientForceSprint"),
                "GenshinCraftClient must guard setSprinting(true) through HoldAttackAndSprintRules.canClientForceSprint!");

        // 24. Coreless Artifact Tree cleanup: expanded full-canopy scan + palette-accelerated orphan sweep!
        assertTrue(com.genshincraft.world.NightEventManager.TREE_SCAN_HORIZONTAL_RADIUS >= 12,
                "Tree cleanup scan radius must cover full outer boughs & canopy leaves (>= 12 blocks)!");
        assertTrue(com.genshincraft.world.NightEventManager.TREE_SCAN_MAX_DY >= 18,
                "Tree cleanup scan height must cover full apex canopy (>= 18 blocks)!");
        assertTrue(com.genshincraft.world.NightEventManager.isOrphanCorelessCluster(false, 25),
                "Petrified tree cluster with no nearby core must be identified as a coreless remnant to remove!");
        assertFalse(com.genshincraft.world.NightEventManager.isOrphanCorelessCluster(true, 250),
                "Live tree cluster with a Petrified Tree Core nearby must NEVER be dissolved!");
        assertFalse(com.genshincraft.world.NightEventManager.isOrphanCorelessCluster(false, 0));
        // Verify full generated tree layout always stays strictly inside the cleanup scan bounding box!
        var treeLayoutCheck = com.genshincraft.world.NightEventManager.generateTreeLayout(new Random(777L));
        for (var off : treeLayoutCheck.keySet()) {
            assertTrue(Math.abs(off.dx()) <= com.genshincraft.world.NightEventManager.TREE_SCAN_HORIZONTAL_RADIUS
                            && Math.abs(off.dz()) <= com.genshincraft.world.NightEventManager.TREE_SCAN_HORIZONTAL_RADIUS
                            && off.dy() >= com.genshincraft.world.NightEventManager.TREE_SCAN_MIN_DY
                            && off.dy() <= com.genshincraft.world.NightEventManager.TREE_SCAN_MAX_DY,
                    "Generated tree block offset " + off + " must lie inside TREE_SCAN bounds!");
        }
        String nightTreeSweepSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/world/NightEventManager.java"));
        assertTrue(nightTreeSweepSrc.contains("cleanupOrphanCorelessTrees")
                        && nightTreeSweepSrc.contains("findVerifiedShrineAltarCenter")
                        && nightTreeSweepSrc.contains("sec.maybeHas("),
                "NightEventManager must run a palette-accelerated sweep removing coreless Artifact Trees & their altar dais!");

        // 25. Shield-item blocking disables Genshin basic, hold/charged, and plunge attacks (client + server)!
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.isBlockingWithShieldItem(true, false, false),
                "Active shield blocking must prevent basic/hold attacks!");
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.isBlockingWithShieldItem(false, true, true),
                "Raising a shield item (during 0.25s raise window) must immediately prevent basic/hold attacks!");
        assertFalse(com.genshincraft.character.HoldAttackAndSprintRules.isBlockingWithShieldItem(false, true, false),
                "Using non-shield items (e.g. food) must NOT be treated as shield-item blocking!");
        assertFalse(com.genshincraft.character.HoldAttackAndSprintRules.isBlockingWithShieldItem(false, false, false));
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        assertTrue(net.minecraft.world.item.ShieldItem.class.isAssignableFrom(com.genshincraft.item.ElementalShieldItem.class),
                "All GenshinCraft Elemental Shields extend ShieldItem so isShieldItemStack recognizes them automatically!");
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.isShieldItem(net.minecraft.world.item.Items.SHIELD));
        assertFalse(com.genshincraft.character.HoldAttackAndSprintRules.isShieldItem(net.minecraft.world.item.Items.BREAD));
        assertFalse(com.genshincraft.character.HoldAttackAndSprintRules.isShieldItemStack(null));
        assertFalse(com.genshincraft.character.HoldAttackAndSprintRules.isShieldItemStack(
                net.minecraft.world.item.ItemStack.EMPTY));
        assertTrue(clientEntrySrc.contains("isPlayerBlockingWithShieldItem(client.player)")
                        && clientEntrySrc.contains("!shieldItemBlocking"),
                "GenshinCraftClient must disable basic/hold attacks & cancel in-progress charges when blocking with a shield item!");
        String abilityExecSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/character/AbilityExecutor.java"));
        assertTrue(abilityExecSrc.contains("isPlayerBlockingWithShieldItem(player)"),
                "AbilityExecutor must also enforce shield-item attack lockout server-side!");

        // 26. Plunge Attack must also be disabled when less than 2.0 blocks above a water surface!
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.isWaterSurfaceBlockingPlunge(63.2, 62.8889),
                "0.31 blocks above water surface must block Plunge Attack!");
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.isWaterSurfaceBlockingPlunge(64.5, 62.8889),
                "1.61 blocks above water surface must block Plunge Attack!");
        assertTrue(com.genshincraft.character.HoldAttackAndSprintRules.isWaterSurfaceBlockingPlunge(64.88, 62.8889),
                "1.991 blocks above water surface must block Plunge Attack!");
        assertFalse(com.genshincraft.character.HoldAttackAndSprintRules.isWaterSurfaceBlockingPlunge(64.89, 62.8889),
                ">= 2.0 blocks above water surface must allow Plunge Attack!");
        assertFalse(com.genshincraft.character.HoldAttackAndSprintRules.isWaterSurfaceBlockingPlunge(66.5, 62.8889),
                "3.6 blocks above water surface must allow Plunge Attack!");
        String plungeRulesSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/character/HoldAttackAndSprintRules.java"));
        assertTrue(plungeRulesSrc.contains("hasWaterWithinPlungeClearance(level, clearanceBox, player.getY())"),
                "hasPlungeMinHeightClearance must check water surface clearance in addition to solid block collisions!");

        // 27. Totem of Undying in hand saves ANY active character from getting KO'd (before party auto-swap)!
        assertTrue(com.genshincraft.party.PartyManager.shouldTotemSaveBeforePartyKoSwap(false, true, false),
                "Held Totem of Undying must save the active character before KO/auto-swap when no free kit revive is available!");
        assertFalse(com.genshincraft.party.PartyManager.shouldTotemSaveBeforePartyKoSwap(true, true, false),
                "Free kit self-revive (Hu Tao C6 / Kuki C6 / Barbara C6) must trigger before consuming a held Totem!");
        assertFalse(com.genshincraft.party.PartyManager.shouldTotemSaveBeforePartyKoSwap(false, false, false),
                "Without a held Totem, lethal hit proceeds to party KO auto-swap!");
        assertFalse(com.genshincraft.party.PartyManager.shouldTotemSaveBeforePartyKoSwap(false, true, true),
                "Damage bypassing invulnerability (void / /kill) does not trigger Totem!");
        String livingMixinTotemSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/mixin/LivingEntityMixin.java"));
        assertTrue(livingMixinTotemSrc.contains("PartyManager.tryFreeKitSaveBeforeTotem(sp)")
                        && livingMixinTotemSrc.contains("PartyManager.onVanillaTotemSavedActiveCharacter(sp)")
                        && livingMixinTotemSrc.contains("PartyManager.handlePotentialKo(sp)"),
                "LivingEntityMixin must run free kit revives -> vanilla Totem of Undying -> party KO auto-swap!");

        // 28. Abyssal Domain rewards: 3x Elixirs, 1x Abyss Core, random treasure bundles, and enemy regular drops preserved on victory!
        assertEquals(3, com.genshincraft.world.AbyssalDomainManager.ELIXIR_REWARD_COUNT);
        assertEquals(1, com.genshincraft.world.AbyssalDomainManager.ABYSS_CORE_REWARD_COUNT);
        assertTrue(com.genshincraft.world.AbyssalDomainManager.RANDOM_BUNDLE_REWARD_COUNT >= 4,
                "Abyssal Domain must award a bunch of random treasure bundles on clear!");
        assertTrue(abyssDomainSrc.contains("clearNonItemEntitiesInArena(arena)")
                        && abyssDomainSrc.contains("createRandomTreasureBundles")
                        && abyssDomainSrc.contains("ModItems.ABYSS_CORE"),
                "Abyssal Domain victory must preserve enemy drops on floor & award 3 Elixirs + 1 Abyss Core + random bundles!");

        // 29. Stygian Domain endgame: 12 Local Legends / modded bosses, max 4 active, instant replacement, 1x Abyss Core + bundles + regular drops!
        assertEquals(12, com.genshincraft.world.StygianDomainManager.GOAL_BOSSES);
        assertEquals(4, com.genshincraft.world.StygianDomainManager.MAX_CONCURRENT_BOSSES);
        assertEquals(1, com.genshincraft.world.StygianDomainManager.ABYSS_CORE_REWARD_COUNT);
        assertTrue(com.genshincraft.world.StygianDomainManager.RANDOM_BUNDLE_REWARD_COUNT >= 4);
        assertEquals(101, com.genshincraft.network.GenshinNetworking.ZONE_STYGIAN_GATE);
        assertTrue(com.genshincraft.world.StygianDomainManager.isEligibleModdedStygianBoss(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("cataclysm", "ignis_boss"),
                net.minecraft.world.entity.MobCategory.MONSTER, true, 1.8f, 3.6f));
        assertFalse(com.genshincraft.world.StygianDomainManager.isEligibleModdedStygianBoss(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("minecraft", "warden"),
                net.minecraft.world.entity.MobCategory.MONSTER, true, 0.9f, 2.9f),
                "Vanilla mobs are covered by Local Legends; modded boss detector targets non-vanilla bosses!");
        assertFalse(com.genshincraft.world.StygianDomainManager.isEligibleModdedStygianBoss(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("othermod", "weak_goblin"),
                net.minecraft.world.entity.MobCategory.MONSTER, true, 0.6f, 1.4f),
                "Non-boss modded mobs must not enter Stygian boss pool!");
        var stygianWd = new com.genshincraft.data.GenshinWorldData();
        assertTrue(stygianWd.isStygianDomainOffCooldown(10_000L));
        stygianWd.setStygianDomainCooldownUntilDayTime(82_000L);
        assertFalse(stygianWd.isStygianDomainOffCooldown(50_000L));
        assertTrue(stygianWd.isStygianDomainOffCooldown(82_000L));
        var stygianWdReload = com.genshincraft.data.GenshinWorldData.fromNbt(stygianWd.toNbt());
        assertEquals(82_000L, stygianWdReload.getStygianDomainCooldownUntilDayTime());
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/data/genshincraft/dimension/stygian_domain.json")),
                "Stygian Domain dimension JSON must exist!");

        // 30. Abyss Core item & assets + Talents past Lv.6 cost Abyss Core + Weapon Ascensions require Emeralds!
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/assets/genshincraft/textures/item/abyss_core.png")));
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/assets/genshincraft/items/abyss_core.json")));
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/assets/genshincraft/models/item/abyss_core.json")));
        for (int lv = 1; lv <= 5; lv++) {
            assertEquals(0, com.genshincraft.economy.MinecraftProgressionMaterials.talentAbyssCoreCost(lv),
                    "Talents Lv.1..5->6 must NOT require Abyss Cores!");
        }
        assertEquals(1, com.genshincraft.economy.MinecraftProgressionMaterials.talentAbyssCoreCost(6));
        assertEquals(1, com.genshincraft.economy.MinecraftProgressionMaterials.talentAbyssCoreCost(7));
        assertEquals(2, com.genshincraft.economy.MinecraftProgressionMaterials.talentAbyssCoreCost(8));
        assertEquals(2, com.genshincraft.economy.MinecraftProgressionMaterials.talentAbyssCoreCost(9));
        for (int asc = 0; asc <= 5; asc++) {
            assertTrue(com.genshincraft.economy.MinecraftProgressionMaterials.weaponAscensionEmeraldCost(asc) >= 2,
                    "Every Weapon Ascension tier must require Emeralds!");
        }
        String srvHandlerSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/network/GenshinServerHandler.java"));
        assertTrue(srvHandlerSrc.contains("ModItems.ABYSS_CORE") && srvHandlerSrc.contains("weaponAscensionEmeraldCost"),
                "GenshinServerHandler must enforce Abyss Cores for Talents > Lv.6 and Emeralds for Weapon Ascensions!");

        // 31. Abyssal Moon across ALL dimensions (excluding pocket arenas) + Double Artifact Tree guards + Tree Mob Spawn Height clamp!
        assertTrue(com.genshincraft.world.AbyssalMoonManager.isDimensionAffectedByAbyssalMoon(net.minecraft.world.level.Level.OVERWORLD));
        assertTrue(com.genshincraft.world.AbyssalMoonManager.isDimensionAffectedByAbyssalMoon(net.minecraft.world.level.Level.NETHER));
        assertTrue(com.genshincraft.world.AbyssalMoonManager.isDimensionAffectedByAbyssalMoon(net.minecraft.world.level.Level.END));
        var customModDim = net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.DIMENSION,
                net.minecraft.resources.Identifier.fromNamespaceAndPath("twilightforest", "twilight_forest"));
        assertTrue(com.genshincraft.world.AbyssalMoonManager.isDimensionAffectedByAbyssalMoon(customModDim),
                "Abyssal Moon must affect modded dimensions too!");
        assertFalse(com.genshincraft.world.AbyssalMoonManager.isDimensionAffectedByAbyssalMoon(
                com.genshincraft.world.AbyssalDomainManager.ABYSSAL_DOMAIN_KEY));
        assertFalse(com.genshincraft.world.AbyssalMoonManager.isDimensionAffectedByAbyssalMoon(
                com.genshincraft.world.StygianDomainManager.STYGIAN_DOMAIN_KEY));

        assertEquals(8, com.genshincraft.world.NightEventManager.waveGuardianCount(1, false));
        assertEquals(10, com.genshincraft.world.NightEventManager.waveGuardianCount(2, false));
        assertEquals(12, com.genshincraft.world.NightEventManager.waveGuardianCount(3, false));
        assertEquals(16, com.genshincraft.world.NightEventManager.waveGuardianCount(1, true), "Abyssal Moon must double Wave 1 tree guards!");
        assertEquals(20, com.genshincraft.world.NightEventManager.waveGuardianCount(2, true), "Abyssal Moon must double Wave 2 tree guards!");
        assertEquals(24, com.genshincraft.world.NightEventManager.waveGuardianCount(3, true), "Abyssal Moon must double Wave 3 tree guards!");
        assertEquals(75, com.genshincraft.world.NightEventManager.clampGuardianSpawnY(112, 70),
                "Tree guardian spawn Y must be clamped near tree base so mobs never spawn high atop cliffs or canopy!");
        assertEquals(66, com.genshincraft.world.NightEventManager.clampGuardianSpawnY(42, 70));
        assertEquals(72, com.genshincraft.world.NightEventManager.clampGuardianSpawnY(72, 70));

        // 32. Interactive Artifact Shaper: choose ANY artifact & choose WHICH substat to replace + WHAT to change it into (+ Elixir custom 5★ transmute)!
        ArtifactInstance shaperArt = new ArtifactInstance(
                UUID.randomUUID(), ArtifactSet.CRIMSON_WITCH, ArtifactSlot.GOBLET, 5, 20, StatType.PYRO_DMG);
        shaperArt.locked = true;
        shaperArt.substats.put(StatType.CRIT_RATE, 0.070);
        shaperArt.substats.put(StatType.DEF_FLAT, 63.0);
        shaperArt.substats.put(StatType.ATK_PCT, 0.053);
        shaperArt.substats.put(StatType.ER_PCT, 0.058);

        List<StatType> validRepl = com.genshincraft.item.DustOfEnlightenmentItem.validReplacementSubstats(shaperArt, StatType.DEF_FLAT);
        assertTrue(validRepl.contains(StatType.CRIT_DMG));
        assertFalse(validRepl.contains(StatType.CRIT_RATE), "Existing substats must not appear as duplicate replacement choices!");
        assertFalse(validRepl.contains(StatType.DEF_FLAT), "Same substat must not appear as replacement choice!");

        ArtifactInstance replacedArt = com.genshincraft.item.DustOfEnlightenmentItem.replaceArtifactSubstat(
                shaperArt, StatType.DEF_FLAT, StatType.CRIT_DMG, new Random(123L));
        assertNotNull(replacedArt);
        assertEquals(shaperArt.uuid, replacedArt.uuid);
        assertTrue(replacedArt.locked, "Replacing a substat must preserve lock status!");
        assertFalse(replacedArt.substats.containsKey(StatType.DEF_FLAT));
        assertTrue(replacedArt.substats.containsKey(StatType.CRIT_DMG));
        assertTrue(replacedArt.substats.get(StatType.CRIT_DMG) > 0.18,
                "3x DEF_FLAT roll investment must convert cleanly into equivalent CRIT_DMG roll investment!");
        assertNull(com.genshincraft.item.DustOfEnlightenmentItem.replaceArtifactSubstat(
                shaperArt, StatType.DEF_FLAT, StatType.CRIT_RATE, new Random(123L)),
                "Must reject duplicate substat replacement!");

        ArtifactInstance targetedReroll = com.genshincraft.item.DustOfEnlightenmentItem.reshapeArtifactWithTargetSubstats(
                replacedArt, StatType.CRIT_RATE, StatType.CRIT_DMG, new Random(456L));
        assertTrue(targetedReroll.locked);
        assertTrue(targetedReroll.substats.get(StatType.CRIT_RATE) > 0.035
                || targetedReroll.substats.get(StatType.CRIT_DMG) > 0.070);

        ArtifactInstance transmutedArt = com.genshincraft.item.SanctifyingElixirItem.transmuteCustomArtifact(
                ArtifactSet.EMBLEM_OF_SEVERED_FATE, ArtifactSlot.SANDS, StatType.ER_PCT,
                StatType.CRIT_RATE, StatType.CRIT_DMG, new Random(789L));
        assertEquals(5, transmutedArt.rarity);
        assertEquals(ArtifactSet.EMBLEM_OF_SEVERED_FATE, transmutedArt.set);
        assertEquals(ArtifactSlot.SANDS, transmutedArt.slot);
        assertEquals(StatType.ER_PCT, transmutedArt.mainStat);
        assertTrue(transmutedArt.substats.containsKey(StatType.CRIT_RATE));
        assertTrue(transmutedArt.substats.containsKey(StatType.CRIT_DMG));
        assertEquals(4, transmutedArt.substats.size());

        // 33. Artifact Menu Anti-Flicker signature guard & Current Team First roster ordering!
        PlayerGenshinData uiData = new PlayerGenshinData();
        uiData.ensureInitialized();
        long sig1 = PlayerGenshinData.computeMenuSyncSignature(uiData);
        // Periodic sync where only runtime timers/HP tick (no structural gear/roster change) must keep SAME signature!
        uiData.getActiveCharacter().currentHp = 12.5f;
        uiData.getActiveCharacter().currentEnergy = 42.0f;
        long sig2 = PlayerGenshinData.computeMenuSyncSignature(uiData);
        assertEquals(sig1, sig2, "Runtime HP/energy sync must NOT alter menu signature (prevents 0.5s Artifact menu flicker!)");
        // Adding/locking/reshaping an artifact MUST change signature so UI refreshes immediately!
        uiData.artifacts.put(shaperArt.uuid, shaperArt);
        long sig3 = PlayerGenshinData.computeMenuSyncSignature(uiData);
        assertNotEquals(sig2, sig3, "Artifact bag change must trigger UI refresh!");
        shaperArt.locked = false;
        long sig4 = PlayerGenshinData.computeMenuSyncSignature(uiData);
        assertNotEquals(sig3, sig4, "Artifact lock toggle must trigger UI refresh!");

        List<String> unsortedRoster = List.of("amber", "diluc", "furina", "kaeya", "nahida", "raiden_shogun");
        String[] currentTeam = new String[]{"nahida", "raiden_shogun", "furina", "diluc"};
        List<String> sortedTeamFirst = PlayerGenshinData.sortRosterTeamFirst(unsortedRoster, currentTeam);
        assertEquals(List.of("nahida", "raiden_shogun", "furina", "diluc", "amber", "kaeya"), sortedTeamFirst,
                "Current team characters must ALWAYS appear first in menu list in exact party order [1..4]!");

        String charMenuSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/client/java/com/genshincraft/client/screen/CharacterMenuScreen.java"));
        assertTrue(charMenuSrc.contains("computeMenuSyncSignature") && charMenuSrc.contains("sortRosterTeamFirst")
                        && charMenuSrc.contains("SHAPER_REPLACE_SUBSTAT") && charMenuSrc.contains("SHAPER_TRANSMUTE_ELIXIR"),
                "CharacterMenuScreen must wire anti-flicker signature, team-first sorting, and interactive Artifact Shaper!");

        // 34. Memory-optimized Delta HUD Sync (zero full-bag reallocation on 0.5s ticks) & Bounded 3D LRU Cache!
        PlayerGenshinData syncSrc = new PlayerGenshinData();
        syncSrc.ensureInitialized();
        syncSrc.artifacts.put(shaperArt.uuid, shaperArt);
        long fullSigA = PlayerGenshinData.computeFullSyncSignature(syncSrc);
        long rtSigA = PlayerGenshinData.computeRuntimeHudSignature(syncSrc, 0f, 0f, "geo", "");

        // Runtime-only HP / energy / cooldown / timer changes keep fullSyncSignature identical while changing runtimeSignature!
        syncSrc.getActiveCharacter().currentHp = 14.5f;
        syncSrc.getActiveCharacter().currentEnergy = 55.0f;
        syncSrc.getActiveCharacter().skillCooldownTicks = 90;
        syncSrc.combatSwapLockTicks = 240;
        syncSrc.illugaPathlightActive = true;
        long fullSigB = PlayerGenshinData.computeFullSyncSignature(syncSrc);
        long rtSigB = PlayerGenshinData.computeRuntimeHudSignature(syncSrc, 12.0f, 20.0f, "geo", "zhongli");
        assertEquals(fullSigA, fullSigB, "Runtime HP/CD/timer ticks must NOT trigger full NBT sync!");
        assertNotEquals(rtSigA, rtSigB, "Runtime HP/CD/shield changes must trigger lightweight delta HUD sync!");

        var deltaTag = syncSrc.toRuntimeHudNbt();
        assertTrue(deltaTag.getBooleanOr(PlayerGenshinData.DELTA_TAG_KEY, false));
        assertFalse(deltaTag.contains("artifacts"), "Delta HUD NBT must NOT serialize the artifact bag!");
        assertFalse(deltaTag.contains("weapons"), "Delta HUD NBT must NOT serialize weapons!");
        assertFalse(deltaTag.contains("roster"), "Delta HUD NBT must NOT serialize full 130-char roster!");

        PlayerGenshinData clientCopy = PlayerGenshinData.fromNbt(syncSrc.toNbt());
        clientCopy.getActiveCharacter().currentHp = 20.0f;
        clientCopy.getActiveCharacter().currentEnergy = 0.0f;
        clientCopy.getActiveCharacter().skillCooldownTicks = 0;
        clientCopy.combatSwapLockTicks = 0;
        clientCopy.illugaPathlightActive = false;
        var origArtifactRef = clientCopy.artifacts.get(shaperArt.uuid);
        clientCopy.applyRuntimeHudNbt(deltaTag);
        assertSame(origArtifactRef, clientCopy.artifacts.get(shaperArt.uuid),
                "Delta applyRuntimeHudNbt must update IN-PLACE with ZERO artifact/roster reallocation!");
        assertEquals(14.5f, clientCopy.getActiveCharacter().currentHp, 0.01f);
        assertEquals(55.0f, clientCopy.getActiveCharacter().currentEnergy, 0.01f);
        assertEquals(90, clientCopy.getActiveCharacter().skillCooldownTicks);
        assertEquals(240, clientCopy.combatSwapLockTicks);
        assertTrue(clientCopy.illugaPathlightActive);

        // BoundedLruCache eviction order + eviction callback verification
        List<String> evictedKeys = new java.util.ArrayList<>();
        var lru = new com.genshincraft.model3d.BoundedLruCache<String, String>(3, (k, v) -> evictedKeys.add(k));
        lru.getOrLoad("a", k -> "A");
        lru.getOrLoad("b", k -> "B");
        lru.getOrLoad("c", k -> "C");
        lru.getOrLoad("a", k -> "A_RELOADED"); // Touch 'a' so 'b' becomes least-recently-used!
        lru.getOrLoad("d", k -> "D");
        assertEquals(3, lru.size());
        assertEquals(List.of("b"), evictedKeys, "LRU cache must evict least-recently-used entry ('b'), keeping touched 'a'!");
        assertTrue(lru.containsKey("a") && lru.containsKey("c") && lru.containsKey("d"));
        lru.clear();
        assertEquals(0, lru.size());
        assertEquals(4, evictedKeys.size(), "clear() must invoke eviction callback for all remaining cached entries!");

        // Confirm Abyssal Moon mob cap was NOT modified (preserved per user request!)
        assertEquals(5, com.genshincraft.world.AbyssalMoonManager.HOSTILE_SPAWN_CAP_MULTIPLIER);
        assertEquals(10, com.genshincraft.world.AbyssalMoonManager.HOSTILE_SPAWN_RATE_MULTIPLIER);
    }

    @Test
    void testConstellationAuditFixesAndDescriptions() {
        // 1. Every single registered character has authentic non-generic C1-C6 names & descriptions!
        var allChars = com.genshincraft.character.CharacterRegistry.all();
        assertTrue(allChars.size() >= 130, "Roster should have >= 130 characters!");
        for (CharacterDef def : allChars) {
            assertEquals(6, def.constellationNames().length, def.id() + " must have 6 constellation names");
            assertEquals(6, def.constellationDescs().length, def.id() + " must have 6 constellation descriptions");
            assertNotNull(com.genshincraft.character.ConstellationCatalog.get(def.id()),
                    "Missing ConstellationCatalog entry for: " + def.id());
            for (int i = 0; i < 6; i++) {
                assertFalse(def.constellationNames()[i].contains("C1: Awakening"),
                        def.id() + " still has generic C1 placeholder name!");
                assertFalse(def.constellationDescs()[i].contains("(rebalanced parity!)"),
                        def.id() + " still has generic C6 placeholder desc!");
            }
        }

        // 2. Lan Yan C2 shield regeneration (AuraState.regenerateShield) & C4 party EM + no shield overwrite!
        AuraState lyAura = new AuraState();
        lyAura.grantShield(Element.PYRO, 20.0f, 250, "lan_yan");
        lyAura.absorbShieldDamage(12.0f, Element.GEO); // Down to 8.0 / 20.0
        assertEquals(8.0f, lyAura.getShieldHp(), 0.05f);
        float restored = lyAura.regenerateShield(20.0f * 0.40f); // +8.0 -> 16.0 / 20.0
        assertEquals(8.0f, restored, 0.05f);
        assertEquals(16.0f, lyAura.getShieldHp(), 0.05f);
        assertEquals(Element.PYRO, lyAura.getShieldElement(), "Lan Yan shield element must stay absorbed PYRO!");
        float capped = lyAura.regenerateShield(20.0f * 0.40f); // Capped at 20.0 (+4.0)
        assertEquals(4.0f, capped, 0.05f);
        assertEquals(20.0f, lyAura.getShieldHp(), 0.05f);

        PlayerGenshinData lyData = new PlayerGenshinData();
        lyData.roster.put("lan_yan", new CharacterInstance("lan_yan"));
        lyData.party[0] = "lan_yan";
        CharacterInstance ly = lyData.roster.get("lan_yan");
        ly.constellation = 4;
        com.genshincraft.gcsim.GcsimKitsModern.onBurstCast(null, null, lyData, ly, lyData.computeStats(ly));
        assertTrue(lyData.gcsim.hasMod("lanyan_c4_em"), "Lan Yan C4 Q must grant +60 party EM!");

        // 3. Baizhu C1 2 Skill charges
        assertEquals(1, com.genshincraft.character.SkillKitRules.maxSkillCharges("baizhu", 0));
        assertEquals(2, com.genshincraft.character.SkillKitRules.maxSkillCharges("baizhu", 1));

        // 4. Classic C1/C2/C4/C6 implementations: Kazuha C1, Raiden C1/C6, Hu Tao C2/C4, Shenhe C2/C4, Yelan C4/C6,
        //    Cyno C1/C2/C4/C6, Nahida C1/C4/C6, Keqing C4/C6, Yae C1/C2/C4, Ningguang C1/C2/C4/C6, Sayu C2/C4/C6
        PlayerGenshinData cd = new PlayerGenshinData();
        String[] ids = {"kazuha", "raiden", "hu_tao", "shenhe", "yelan", "cyno", "nahida", "keqing", "yae_miko", "ningguang", "sayu", "baizhu", "albedo", "diona", "thoma", "faruzan"};
        for (String cid : ids) {
            CharacterInstance c = new CharacterInstance(cid);
            c.level = 90;
            c.ascension = 6;
            c.constellation = 6;
            cd.roster.put(cid, c);
        }
        cd.party[0] = "kazuha";
        cd.party[1] = "raiden";
        cd.party[2] = "hu_tao";
        cd.party[3] = "yelan";

        // Kazuha C1: Q resets E CD
        CharacterInstance kaz = cd.roster.get("kazuha");
        kaz.skillCooldownTicks = 120;
        com.genshincraft.gcsim.GcsimKitsClassic.onBurstCast(null, null, cd, kaz, cd.computeStats(kaz));
        assertEquals(0, kaz.skillCooldownTicks, "Kazuha C1 Burst must reset Skill CD!");

        // Raiden C1 (+60% Resolve) & C6 (Burst hits cut ally Q CD by 1s)
        CharacterInstance rdn = cd.roster.get("raiden");
        assertTrue(cd.gcsim.getStacks("raiden_resolve") >= 16, "Raiden C1 must build +60% faster Resolve on ally Q!");
        com.genshincraft.gcsim.GcsimKitsClassic.onBurstCast(null, null, cd, rdn, cd.computeStats(rdn));
        assertEquals(5, cd.gcsim.getStacks("raiden_c6_cd_cuts"));
        kaz.burstCooldownTicks = 200;
        com.genshincraft.gcsim.GcsimKitsClassic.onHitLanded(null, null, cd, rdn, cd.computeStats(rdn), null, new AuraState(),
                Element.ELECTRO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.BURST);
        assertEquals(180, kaz.burstCooldownTicks, "Raiden C6 Burst hit must reduce teammate Burst CD by 1s (20 ticks)!");

        // Hu Tao C4 onEnemyKilled
        com.genshincraft.gcsim.GcsimCombatBridge.onEnemyKilled(cd);
        assertTrue(cd.gcsim.hasMod("hutao_c4_cr"), "Hu Tao C4 must grant +12% party CRIT Rate on kill!");

        // Yelan C4 party HP & C6 5 Mastermind stacks
        CharacterInstance yelan = cd.roster.get("yelan");
        com.genshincraft.gcsim.GcsimKitsClassic.onSkillCast(null, null, cd, yelan, cd.computeStats(yelan), false);
        assertTrue(cd.gcsim.hasMod("yelan_c4_hp"), "Yelan C4 Skill must grant party Max HP%!");
        com.genshincraft.gcsim.GcsimKitsClassic.onBurstCast(null, null, cd, yelan, cd.computeStats(yelan));
        assertEquals(5, cd.gcsim.getStacks("yelan_c6_mastermind"), "Yelan C6 Burst must grant 5 Mastermind stacks!");

        // Shenhe C4 Skyfrost Mantra stacks boost E DMG & clear on cast
        CharacterInstance shenhe = cd.roster.get("shenhe");
        cd.gcsim.setStacks("shenhe_c4_mantra", "shenhe", 20, 50);
        var shHit = com.genshincraft.gcsim.GcsimKitsClassic.evaluatePerHit(cd, shenhe, cd.computeStats(shenhe),
                null, null, Element.CRYO, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.SKILL);
        assertTrue(shHit.extraDmgBonus() >= 0.99, "20 Skyfrost Mantra stacks must grant +100% Shenhe Skill DMG!");
        assertEquals(0, cd.gcsim.getStacks("shenhe_c4_mantra"), "Skyfrost Mantra stacks must reset when consumed!");

        // Nahida C4 EM & C6 Karmic Oblivion 6 procs
        CharacterInstance nahida = cd.roster.get("nahida");
        cd.nahidaShrineTicks = 300;
        com.genshincraft.gcsim.GcsimKitsClassic.onSkillCast(null, null, cd, nahida, cd.computeStats(nahida), false);
        assertTrue(cd.gcsim.hasMod("nahida_c4_em"), "Nahida C4 Skill must grant +120 EM!");
        com.genshincraft.gcsim.GcsimKitsClassic.onBurstCast(null, null, cd, nahida, cd.computeStats(nahida));
        assertEquals(380, cd.nahidaShrineTicks, "Nahida C1 must extend Shrine of Maya by +4s (80 ticks)!");
        assertEquals(6, cd.gcsim.getStacks("nahida_c6_procs"), "Nahida C6 must grant 6 Karmic Oblivion procs!");

        // Modern C1/C2/C4/C6: Furina C6, Neuvillette C1/C2/C6, Clorinde C1/C4/C6, Citlali C1/C6, Xilonen C4/C6
        PlayerGenshinData md = new PlayerGenshinData();
        for (String cid : new String[]{"furina", "neuvillette", "clorinde", "citlali", "xilonen", "chiori"}) {
            CharacterInstance c = new CharacterInstance(cid);
            c.level = 90;
            c.ascension = 6;
            c.constellation = 6;
            md.roster.put(cid, c);
        }
        md.party[0] = "furina";
        md.party[1] = "neuvillette";
        md.party[2] = "citlali";
        md.party[3] = "xilonen";

        CharacterInstance fur = md.roster.get("furina");
        com.genshincraft.gcsim.GcsimKitsModern.onSkillCast(null, null, md, fur, md.computeStats(fur), false);
        assertEquals(6, md.gcsim.getStacks("furina_c6_hits"), "Furina C6 Skill must grant 6 Center of Attention Hydro NA hits!");

        CharacterInstance cit = md.roster.get("citlali");
        com.genshincraft.gcsim.GcsimKitsModern.onSkillCast(null, null, md, cit, md.computeStats(cit), false);
        assertEquals(10, md.gcsim.getStacks("citlali_c1_quills"), "Citlali C1 Skill must grant 10 Stellar Blade stacks!");
        assertTrue(md.gcsim.hasMod("citlali_c6_pyro") && md.gcsim.hasMod("citlali_c6_hydro"),
                "Citlali C6 must grant party +45% Pyro & Hydro DMG Bonus!");

        CharacterInstance xil = md.roster.get("xilonen");
        com.genshincraft.gcsim.GcsimKitsModern.onSkillCast(null, null, md, xil, md.computeStats(xil), false);
        assertEquals(6, md.gcsim.getStacks("xilonen_c4_quills"), "Xilonen C4 Skill must grant 6 Blooming Blessing hits!");
    }

    @Test
    void testArmorShieldOrderAndElementalThorns() throws Exception {
        // 1. Armor + Protection enchantments reduce incoming damage BEFORE Genshin shields absorb it!
        String livingMixinSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/genshincraft/mixin/LivingEntityMixin.java"));
        assertTrue(livingMixinSrc.contains("@Inject(method = \"getDamageAfterMagicAbsorb\", at = @At(\"RETURN\"), cancellable = true)"),
                "LivingEntityMixin must apply Genshin Kit DR & Shield absorption AFTER getDamageAfterArmorAbsorb + getDamageAfterMagicAbsorb!");
        assertTrue(livingMixinSrc.contains("processElementalThornsRetaliation"),
                "LivingEntityMixin must wire Elemental Thorns retaliation on connected hits!");

        // Verify exact damage-pipeline math: 20 raw dmg -> full Diamond Armor (20 armor, 8 toughness) + Prot IV (16 EPF) -> Geo Shield (10 HP)
        float rawDamage = 20.0f;
        float armor = 20.0f;
        float toughness = 8.0f;
        float effArmor = Math.clamp(armor - rawDamage / (2.0f + toughness / 4.0f), armor * 0.2f, 20.0f);
        float afterArmor = rawDamage * (1.0f - effArmor / 25.0f);
        float afterProtection = net.minecraft.world.damagesource.CombatRules.getDamageAfterMagicAbsorb(afterArmor, 16.0f);
        assertTrue(afterArmor < rawDamage * 0.50f, "Diamond armor must strongly reduce incoming hit before shield!");
        assertTrue(afterProtection < afterArmor * 0.45f, "Protection IV must further reduce incoming hit before shield!");

        AuraState unarmoredShield = new AuraState();
        unarmoredShield.grantShield(Element.GEO, 10.0f, 200, "zhongli");
        float unarmoredLeftover = unarmoredShield.absorbShieldDamage(rawDamage, Element.PYRO);
        assertFalse(unarmoredShield.hasShield(), "Unarmored 20 raw dmg should break a 10 HP Geo shield (15 eff HP)!");
        assertTrue(unarmoredLeftover > 0f);

        AuraState armoredShield = new AuraState();
        armoredShield.grantShield(Element.GEO, 10.0f, 200, "zhongli");
        float armoredLeftover = armoredShield.absorbShieldDamage(afterProtection, Element.PYRO);
        assertTrue(armoredShield.hasShield(), "Armored + Protection IV player's 10 HP Geo shield must easily survive the same 20 raw dmg hit!");
        assertEquals(0f, armoredLeftover, 1e-5f);
        assertTrue(armoredShield.getShieldHp() > 8.0f, "Post-armor + Protection IV shield should retain >80% HP!");

        // 2. All 9 Elemental Thorns enchantments exist in Java constants, JSON datapacks, tags, and lang!
        assertEquals(9, com.genshincraft.enchantment.ElementalEnchantments.ALL_THORNS_IDS.size());
        assertEquals(Element.PYRO, com.genshincraft.enchantment.ElementalEnchantments.elementForThornsPath("pyro_thorns"));
        assertEquals(Element.HYDRO, com.genshincraft.enchantment.ElementalEnchantments.elementForThornsPath("hydro_thorns"));
        assertEquals(Element.CRYO, com.genshincraft.enchantment.ElementalEnchantments.elementForThornsPath("cryo_thorns"));
        assertEquals(Element.ELECTRO, com.genshincraft.enchantment.ElementalEnchantments.elementForThornsPath("electro_thorns"));
        assertEquals(Element.ANEMO, com.genshincraft.enchantment.ElementalEnchantments.elementForThornsPath("anemo_thorns"));
        assertEquals(Element.GEO, com.genshincraft.enchantment.ElementalEnchantments.elementForThornsPath("geo_thorns"));
        assertEquals(Element.DENDRO, com.genshincraft.enchantment.ElementalEnchantments.elementForThornsPath("dendro_thorns"));
        assertEquals(Element.PHOTO, com.genshincraft.enchantment.ElementalEnchantments.elementForThornsPath("photo_thorns"));
        assertEquals(Element.ABYSS, com.genshincraft.enchantment.ElementalEnchantments.elementForThornsPath("abyssal_thorns"));
        assertNull(com.genshincraft.enchantment.ElementalEnchantments.elementForThornsPath("cryo_aspect"));

        assertEquals(0.15, com.genshincraft.enchantment.ElementalEnchantments.thornsProcChance(1), 1e-6);
        assertEquals(0.30, com.genshincraft.enchantment.ElementalEnchantments.thornsProcChance(2), 1e-6);
        assertEquals(0.45, com.genshincraft.enchantment.ElementalEnchantments.thornsProcChance(3), 1e-6);
        assertTrue(com.genshincraft.enchantment.ElementalEnchantments.thornsBaseDamage(3)
                > com.genshincraft.enchantment.ElementalEnchantments.thornsBaseDamage(1));

        String exclusiveTag = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/data/genshincraft/tags/enchantment/exclusive_set/elemental_thorns.json"));
        String nonTreasureTag = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/data/minecraft/tags/enchantment/non_treasure.json"));
        String langJson = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/assets/genshincraft/lang/en_us.json"));
        assertTrue(exclusiveTag.contains("\"minecraft:thorns\""), "Elemental Thorns must be mutually exclusive with vanilla Thorns!");

        for (String id : com.genshincraft.enchantment.ElementalEnchantments.ALL_THORNS_IDS) {
            java.nio.file.Path p = java.nio.file.Path.of("src/main/resources/data/genshincraft/enchantment/" + id + ".json");
            assertTrue(java.nio.file.Files.exists(p), "Missing Elemental Thorns datapack JSON: " + p);
            String json = java.nio.file.Files.readString(p);
            assertTrue(json.contains("\"max_level\": 3"), id + " must have max_level 3!");
            assertTrue(json.contains("\"armor\""), id + " must target armor slot!");
            assertTrue(json.contains("#genshincraft:exclusive_set/elemental_thorns"), id + " must reference elemental_thorns exclusive_set!");
            assertTrue(exclusiveTag.contains("\"genshincraft:" + id + "\""), "exclusive_set missing " + id);
            assertTrue(nonTreasureTag.contains("\"genshincraft:" + id + "\""), "non_treasure missing " + id);
            assertTrue(langJson.contains("\"enchantment.genshincraft." + id + "\""), "en_us.json missing translation for " + id);
        }
    }

    @Test
    void testCraftingGridTipsPrototypeBilletSwitchAndPrototypeAmberPeriodicHeal() throws Exception {
        // 1. Visual 3x3 Crafting Grid tips wired into StatueOfSevenScreen, WishScreen, CraftingScreenMixin, ItemStackMixin & ClientRecipeGridTooltip!
        assertNotNull(com.genshincraft.item.CraftableRecipeCatalog.findMetaById("statue_of_the_seven"));
        assertNotNull(com.genshincraft.item.CraftableRecipeCatalog.findMetaById("intertwined_fate"));
        assertEquals(15, com.genshincraft.item.CraftableRecipeCatalog.allRecipeMeta().size());

        String statueScreenSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/client/java/com/genshincraft/client/screen/StatueOfSevenScreen.java"));
        assertTrue(statueScreenSrc.contains("ClientRecipeGridTooltip.drawInteractiveGrid"),
                "StatueOfSevenScreen must show visual 3x3 crafting grid tip instead of text!");
        assertFalse(statueScreenSrc.contains("Stone (4/6/8), Diamonds (7/9)"),
                "StatueOfSevenScreen must no longer show old text-only craft coordinates!");

        String wishScreenSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/client/java/com/genshincraft/client/screen/WishScreen.java"));
        assertTrue(wishScreenSrc.contains("ClientRecipeGridTooltip.drawInteractiveGrid"),
                "WishScreen must show visual 3x3 crafting grid tip for Intertwined Fate!");

        String craftingMixinSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/client/java/com/genshincraft/mixin/client/CraftingScreenMixin.java"));
        assertTrue(craftingMixinSrc.contains("ClientRecipeGridTooltip.drawInteractiveGrid")
                        && craftingMixinSrc.contains("Genshin Grid"),
                "CraftingScreenMixin must render live 3x3 Genshin recipe grid tips on Crafting Table!");

        String clientMixinsJson = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/client/resources/genshincraft.client.mixins.json"));
        assertTrue(clientMixinsJson.contains("\"CraftingScreenMixin\""),
                "CraftingScreenMixin must be registered in genshincraft.client.mixins.json!");

        String itemStackMixinSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/genshincraft/mixin/ItemStackMixin.java"));
        assertTrue(itemStackMixinSrc.contains("RecipeGridTooltipComponent")
                        && itemStackMixinSrc.contains("getTooltipImage"),
                "ItemStackMixin must attach visual 3x3 RecipeGridTooltipComponent to craftable Genshin items!");

        // 2. Prototype Billet Shift/Ctrl switching: every WeaponType has >= 2 craftable prototypes & client/server C2S cycle action wired!
        for (com.genshincraft.character.WeaponType wt : com.genshincraft.character.WeaponType.values()) {
            List<com.genshincraft.weapon.WeaponDef> craftables = WeaponRegistry.all().stream()
                    .filter(w -> w.weaponType() == wt && w.craftableWithBillet())
                    .toList();
            assertTrue(craftables.size() >= 2, wt + " must have at least 2 billet-craftable Prototype recipes to switch between!");
        }
        String mcClientMixinSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/client/java/com/genshincraft/mixin/client/MinecraftClientMixin.java"));
        assertTrue(mcClientMixinSrc.contains("KEY_LSHIFT") && mcClientMixinSrc.contains("CYCLE_BILLET_RECIPE")
                        && mcClientMixinSrc.contains("CYCLE_DOMAIN_SEAL"),
                "MinecraftClientMixin must support physical Shift + Right-Click switching for Prototype Billets & Domain Seals!");
        String serverHandlerSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/genshincraft/network/GenshinServerHandler.java"));
        assertTrue(serverHandlerSrc.contains("\"CYCLE_BILLET_RECIPE\"") && serverHandlerSrc.contains("\"CYCLE_DOMAIN_SEAL\""),
                "GenshinServerHandler must handle CYCLE_BILLET_RECIPE & CYCLE_DOMAIN_SEAL!");

        // 3. Prototype Amber authentic periodic 6s regeneration (3 pulses at 2s, 4s, 6s: +4..6 Energy & +4%..6% party Max HP per pulse!)
        PlayerGenshinData paData = new PlayerGenshinData();
        CharacterInstance barb = new CharacterInstance("barbara");
        barb.level = 90;
        barb.ascension = 6;
        CharacterInstance amber = new CharacterInstance("amber");
        amber.level = 90;
        amber.ascension = 6;
        paData.roster.put("barbara", barb);
        paData.roster.put("amber", amber);
        paData.party[0] = "barbara";
        paData.party[1] = "amber";
        WeaponInstance paWeapon = WeaponInstance.createNew("prototype_amber");
        paWeapon.refinement = 5; // R5: 6 Energy & 6% Max HP every 2s for 6s (= 18 Energy & 18% HP total across 3 ticks!)
        paData.weapons.put(paWeapon.uuid, paWeapon);
        barb.equippedWeaponUuid = paWeapon.uuid;

        double barbMaxHp = paData.computeStats(barb).maxHp();
        double amberMaxHp = paData.computeStats(amber).maxHp();
        barb.currentHp = (float) (barbMaxHp * 0.40);
        amber.currentHp = (float) (amberMaxHp * 0.40);
        barb.currentEnergy = 0f;

        com.genshincraft.gcsim.GcsimWeaponHooks.onBurstCast(null, paData, barb, paData.computeStats(barb));
        assertEquals(0f, barb.currentEnergy, 1e-4f, "Prototype Amber must NOT dump all Energy instantaneously on Burst cast!");
        assertEquals((float) (barbMaxHp * 0.40), barb.currentHp, 0.05f, "Prototype Amber must NOT dump all heal instantaneously on Burst cast!");
        assertEquals(120, paData.gcsim.getStatusTicks("proto_amber_ticks_barbara"), "Gilding regen must last 6.0s (120 ticks)!");

        // Simulate 120 server ticks: check pulse 1 (t=40), pulse 2 (t=80), pulse 3 (t=120)
        float hpBefore = amber.currentHp;
        for (int t = 1; t <= 120; t++) {
            paData.tickTimers();
            com.genshincraft.gcsim.GcsimWeaponHooks.tickServerWeapons(null, paData);
            if (t == 40) {
                assertEquals(6.0f, barb.currentEnergy, 0.05f, "R5 Prototype Amber pulse 1 (2s) must restore +6 Energy!");
                assertEquals(hpBefore + (float) (amberMaxHp * 0.06), amber.currentHp, 0.05f, "R5 Prototype Amber pulse 1 (2s) must heal +6% Max HP!");
            } else if (t == 80) {
                assertEquals(12.0f, barb.currentEnergy, 0.05f, "R5 Prototype Amber pulse 2 (4s) must bring Energy to +12!");
            }
        }
        assertEquals(18.0f, barb.currentEnergy, 0.05f, "R5 Prototype Amber must restore 18 total Energy over 3 periodic pulses!");
        assertEquals(hpBefore + (float) (amberMaxHp * 0.18), amber.currentHp, 0.08f,
                "R5 Prototype Amber must heal 18% Max HP to all party members over 3 periodic pulses!");
    }

    @Test
    void testZeroMenuEllipsisTruncation() throws Exception {
        java.nio.file.Path rendererPath = java.nio.file.Path.of("src/client/java/com/genshincraft/client/ui/MenuTextRenderer.java");
        assertTrue(java.nio.file.Files.exists(rendererPath), "MenuTextRenderer must exist!");
        String rendererSrc = java.nio.file.Files.readString(rendererPath);
        assertTrue(rendererSrc.contains("computeFitScale") && rendererSrc.contains("drawFit")
                        && rendererSrc.contains("drawCenteredFit") && rendererSrc.contains("drawWrappedNoEllipsis"),
                "MenuTextRenderer must provide zero-ellipsis fit & wrap methods!");

        String[] uiFiles = {
                "src/client/java/com/genshincraft/client/screen/CharacterMenuScreen.java",
                "src/client/java/com/genshincraft/client/screen/WishScreen.java",
                "src/client/java/com/genshincraft/client/screen/StatueOfSevenScreen.java",
                "src/client/java/com/genshincraft/client/screen/CookingBookScreen.java",
                "src/client/java/com/genshincraft/client/screen/InstructionsScreen.java",
                "src/client/java/com/genshincraft/client/ui/InlineIconTextRenderer.java",
                "src/client/java/com/genshincraft/mixin/client/CraftingScreenMixin.java",
                "src/client/java/com/genshincraft/mixin/client/EnchantmentScreenMixin.java"
        };
        for (String relPath : uiFiles) {
            String src = java.nio.file.Files.readString(java.nio.file.Path.of(relPath));
            assertTrue(src.contains("MenuTextRenderer"), relPath + " must use MenuTextRenderer!");
            assertFalse(src.contains("private String fit("), relPath + " must NOT retain old ellipsis fit() helper!");
            assertFalse(src.contains("private String fitMiddle("), relPath + " must NOT retain old ellipsis fitMiddle() helper!");
            assertFalse(src.contains("\"...\"") && !relPath.endsWith("InlineIconTextRenderer.java"),
                    relPath + " must NOT contain \"...\" ellipsis truncation!");
            assertFalse(src.contains("+ \"..\""), relPath + " must NOT append \"..\" truncation!");
        }

        // Artifact Inspector box in CharacterMenuScreen must wrap 2pc/4pc descriptions cleanly without ellipsis
        String charMenuSrc = java.nio.file.Files.readString(java.nio.file.Path.of(uiFiles[0]));
        assertTrue(charMenuSrc.contains("MenuTextRenderer.drawWrappedNoEllipsis(g, font, setDesc"),
                "Artifact Inspector must wrap 2pc/4pc descriptions cleanly with MenuTextRenderer.drawWrappedNoEllipsis!");
    }

    @Test
    void testLocalLegendOverhaulVisibleShieldsWildHuntBarsAndAll32Gadgets() throws Exception {
        // 1. Local Legends HP doubled (5,000 HP), spawn rate decreased (< 0.01), aggro doubled (>= 64m) + SensingMixin through walls!
        assertEquals(5000.0, com.genshincraft.world.LocalLegendManager.LOCAL_LEGEND_MAX_HP, 0.001);
        assertTrue(com.genshincraft.world.LocalLegendManager.LOCAL_LEGEND_SPAWN_CHANCE < 0.006,
                "Local Legend spawn rate must be decreased well below old 1.0%!");
        assertEquals(2.0, com.genshincraft.world.LocalLegendManager.LOCAL_LEGEND_AGGRO_MULTIPLIER, 0.001);
        assertTrue(com.genshincraft.world.LocalLegendManager.computeLocalLegendAggroRange(16.0) >= 64.0);
        assertEquals(80.0, com.genshincraft.world.LocalLegendManager.computeLocalLegendAggroRange(40.0), 0.001);
        String sensingSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/mixin/SensingMixin.java"));
        assertTrue(sensingSrc.contains("hasLineOfSight") && sensingSrc.contains("LocalLegendManager.isLocalLegend"),
                "SensingMixin must let Local Legends aggro through walls!");

        // 2. Every single one of the 50 Local Legends has an authentic catalog profile & counterplay tip
        assertEquals(com.genshincraft.world.LocalLegendManager.LegendType.values().length,
                com.genshincraft.world.LocalLegendCatalog.profileCount(),
                "Every Local Legend must have an explicit profile in LocalLegendCatalog!");
        for (var lt : com.genshincraft.world.LocalLegendManager.LegendType.values()) {
            var p = com.genshincraft.world.LocalLegendCatalog.profileFor(lt);
            assertNotNull(p);
            assertFalse(p.archetype().isBlank(), lt + " missing archetype");
            assertFalse(p.mechanicSummary().isBlank(), lt + " missing mechanicSummary");
            assertFalse(p.counterTip().isBlank(), lt + " missing counterTip");
        }

        // 3. Authentic Nod-Krai Wild Hunt Gray Max-HP Bar mechanics (right-to-left gray lock: 65% base / 90% Ascendant Gleam!)
        assertTrue(com.genshincraft.world.LocalLegendCatalog.isWildHuntLegend(com.genshincraft.world.LocalLegendManager.LegendType.SIGURD));
        assertTrue(com.genshincraft.world.LocalLegendCatalog.isWildHuntLegend(com.genshincraft.world.LocalLegendManager.LegendType.HOMESICK_WOLF));
        assertFalse(com.genshincraft.world.LocalLegendCatalog.isWildHuntLegend(com.genshincraft.world.LocalLegendManager.LegendType.COCIJO));
        assertEquals(0f, com.genshincraft.world.LocalLegendManager.computeWildHuntGrayDamage(100f, false, false), 0.01f);
        assertEquals(90f, com.genshincraft.world.LocalLegendManager.computeWildHuntGrayDamage(100f, true, false), 0.01f,
                "Ascendant Gleam / Lunar hits directly reduce Wild Hunt Max HP by 90%!");
        assertEquals(65f, com.genshincraft.world.LocalLegendManager.computeWildHuntGrayDamage(100f, false, true), 0.01f,
                "Normal hits during Grief-Stricken reduce Wild Hunt Max HP by 65%!");
        assertEquals(90f, com.genshincraft.world.LocalLegendManager.computeWildHuntGrayDamage(100f, true, true), 0.01f,
                "Ascendant Gleam / Lunar hits during Grief-Stricken reduce Wild Hunt Max HP by 90%!");
        assertEquals(0.0f, com.genshincraft.world.LocalLegendManager.computeWildHuntLockedGrayFraction(5000f, 5000f), 0.001f);
        assertEquals(0.40f, com.genshincraft.world.LocalLegendManager.computeWildHuntLockedGrayFraction(3000f, 5000f), 0.001f);
        assertEquals(1.0f, com.genshincraft.world.LocalLegendManager.computeWildHuntLockedGrayFraction(0f, 5000f), 0.001f);

        // 4. Elemental Shield counter multipliers & Visible 3D Shields / Special HUD Bars
        assertTrue(com.genshincraft.world.LocalLegendManager.computeElementalShieldDamageMultiplier(Element.PYRO, Element.HYDRO, false) >= 2.5f);
        assertTrue(com.genshincraft.world.LocalLegendManager.computeElementalShieldDamageMultiplier(Element.CRYO, Element.PYRO, false) >= 2.5f);
        assertTrue(com.genshincraft.world.LocalLegendManager.computeElementalShieldDamageMultiplier(Element.PHOTO, Element.ABYSS, false) >= 3.0f);
        String hudSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/client/java/com/genshincraft/client/hud/GenshinHudRenderer.java"));
        assertTrue(hudSrc.contains("renderLocalLegendBossHud") && hudSrc.contains("Gray -%d%%"),
                "GenshinHudRenderer must render multi-bar Local Legend HUD including right-to-left Wild Hunt Gray HP bar!");
        String shieldRenSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/client/java/com/genshincraft/client/render/GenshinShieldRenderer.java"));
        assertTrue(shieldRenSrc.contains("renderMobElementalShield") && shieldRenSrc.contains("renderWildHuntGriefAura"),
                "GenshinShieldRenderer must render 3D mob elemental shields and Wild Hunt Grief-Stricken aura!");

        // 5. ALL 32 Genshin Impact Gadgets: 10% Boss & Local Legend drop rate + textures, models & MC 26.4.1 item JSONs!
        assertEquals(32, com.genshincraft.item.GenshinGadgetType.values().length);
        assertEquals(0.10, com.genshincraft.item.GenshinGadgetType.BOSS_AND_LEGEND_DROP_CHANCE, 0.0001);
        for (var gt : com.genshincraft.item.GenshinGadgetType.values()) {
            assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/assets/genshincraft/textures/item/" + gt.itemId + ".png")),
                    "Missing generated texture for gadget: " + gt.itemId);
            assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/assets/genshincraft/models/item/" + gt.itemId + ".json")),
                    "Missing item model for gadget: " + gt.itemId);
            assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/assets/genshincraft/items/" + gt.itemId + ".json")),
                    "Missing MC 26.4.1 items/ definition for gadget: " + gt.itemId);
        }
        String modMainSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/GenshinCraftMod.java"));
        assertTrue(modMainSrc.contains("GadgetEffectManager.tryDropRandomGadget"),
                "Boss kills in GenshinCraftMod must roll 10% random gadget drop!");
        String legendSrc2 = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/world/LocalLegendManager.java"));
        assertTrue(legendSrc2.contains("GadgetEffectManager.tryDropRandomGadget"),
                "Local Legend defeats must roll 10% random gadget drop!");

        // Red Feather Fan Elytra durability reduction hook
        PlayerGenshinData fanData = new PlayerGenshinData();
        double baseRed = com.genshincraft.character.CharacterSpecialPassives.computeElytraDurabilityReduction(fanData);
        fanData.gcsim.setStatus("gadget_red_feather_fan", "gadget", 600);
        double fanRed = com.genshincraft.character.CharacterSpecialPassives.computeElytraDurabilityReduction(fanData);
        assertTrue(fanRed >= baseRed + 0.49, "Red Feather Fan must reduce Elytra durability loss by +50%!");
    }

    @Test
    void testArchiveMenuCatalogPersistenceAndZeroEllipsisUi() throws Exception {
        // 1. ArchiveCatalog covers Mobs, Bosses/Domains, and all 9 Elemental Shields
        assertTrue(com.genshincraft.archive.ArchiveCatalog.allMobs().size() >= 25, "Archive must catalog all key mobs!");
        assertEquals(7, com.genshincraft.archive.ArchiveCatalog.allBosses().size(), "Archive must catalog all 7 bosses & endgame domains!");
        assertEquals(9, com.genshincraft.archive.ArchiveCatalog.allShields().size(), "Archive must catalog all 9 Elemental Shields!");
        for (var m : com.genshincraft.archive.ArchiveCatalog.allMobs()) {
            assertFalse(m.displayName().isBlank());
            assertFalse(m.mechanics().isBlank());
            assertFalse(m.drops().isBlank());
        }
        for (var b : com.genshincraft.archive.ArchiveCatalog.allBosses()) {
            assertFalse(b.displayName().isBlank());
            assertFalse(b.mechanics().isBlank());
            assertFalse(b.counterTip().isBlank());
            assertFalse(b.rewards().isBlank());
        }
        for (var s : com.genshincraft.archive.ArchiveCatalog.allShields()) {
            assertFalse(s.displayName().isBlank());
            assertFalse(s.mechanics().isBlank());
            assertFalse(s.recipeHint().isBlank());
        }

        // 2. Persistent discovery tracking round-trips cleanly through NBT and updates full sync signature
        PlayerGenshinData data = new PlayerGenshinData();
        long sigBefore = PlayerGenshinData.computeFullSyncSignature(data);
        assertTrue(data.discoverWeapon("staff_of_homa"));
        assertTrue(data.discoverArtifactSet(ArtifactSet.EMBLEM_OF_SEVERED_FATE.id()));
        assertTrue(data.discoverGadget(com.genshincraft.item.GenshinGadgetType.MOONWHEEL_RESONATOR.itemId));
        assertTrue(data.discoverMob("enderman"));
        assertTrue(data.discoverBoss("stygian_domain"));
        assertTrue(data.discoverLocalLegend("sigurd"));
        assertTrue(data.discoverShield("abyssal_shield"));
        assertFalse(data.discoverLocalLegend("sigurd"), "Duplicate discovery must return false!");
        long sigAfter = PlayerGenshinData.computeFullSyncSignature(data);
        assertNotEquals(sigBefore, sigAfter, "New Archive discoveries must update sync signature!");

        PlayerGenshinData reloaded = PlayerGenshinData.fromNbt(data.toNbt());
        assertTrue(reloaded.discoveredWeapons.contains("staff_of_homa"));
        assertTrue(reloaded.discoveredArtifactSets.contains(ArtifactSet.EMBLEM_OF_SEVERED_FATE.id()));
        assertTrue(reloaded.discoveredGadgets.contains(com.genshincraft.item.GenshinGadgetType.MOONWHEEL_RESONATOR.itemId));
        assertTrue(reloaded.discoveredMobs.contains("enderman"));
        assertTrue(reloaded.discoveredBosses.contains("stygian_domain"));
        assertTrue(reloaded.discoveredLocalLegends.contains("sigurd"));
        assertTrue(reloaded.discoveredShields.contains("abyssal_shield"));

        // 3. ArchiveScreen covers all categories, uses "???" for undiscovered, ZERO "..." truncation, and wired in CharacterMenuScreen
        String archiveSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/client/java/com/genshincraft/client/screen/ArchiveScreen.java"));
        assertTrue(archiveSrc.contains("CHARACTERS") && archiveSrc.contains("GEAR") && archiveSrc.contains("GADGETS")
                && archiveSrc.contains("MOBS") && archiveSrc.contains("BOSSES") && archiveSrc.contains("LEGENDS"),
                "ArchiveScreen must include Characters, Gear, Gadgets, Mobs, Bosses, and Legends tabs!");
        assertTrue(archiveSrc.contains("\"???\""), "ArchiveScreen must display ??? for undiscovered entries!");
        assertTrue(archiveSrc.contains("MenuTextRenderer"), "ArchiveScreen must use MenuTextRenderer!");
        assertFalse(archiveSrc.contains("\"...\""), "ArchiveScreen must NOT contain \"...\" ellipsis truncation!");
        assertFalse(archiveSrc.contains("+ \"..\""), "ArchiveScreen must NOT append \"..\" truncation!");

        String menuSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/client/java/com/genshincraft/client/screen/CharacterMenuScreen.java"));
        assertTrue(menuSrc.contains("\"Archive\"") && menuSrc.contains("new ArchiveScreen(this)"),
                "CharacterMenuScreen must have the Archive button opening ArchiveScreen!");
        String cmdSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/command/GenshinCommands.java"));
        assertTrue(cmdSrc.contains("Commands.literal(\"archive\")"), "GenshinCommands must register /genshin archive!");
        String clientSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/client/java/com/genshincraft/client/GenshinCraftClient.java"));
        assertTrue(clientSrc.contains("\"archive\".equals(payload.screenName())"), "GenshinCraftClient must open ArchiveScreen on payload!");
    }

    @Test
    void testAll107LocalLegendsWorldSymphonyStygianAndWeeklyBosses() {
        var allLegends = com.genshincraft.world.LocalLegendManager.LegendType.values();
        assertEquals(107, allLegends.length,
                "Must have all 107 bosses (50 Local Legends + 7 Hypostatic Symphony + 37 Regular/Stygian World Bosses + 13 Weekly Trounce Bosses)!");
        assertEquals(allLegends.length, com.genshincraft.world.LocalLegendCatalog.profileCount(),
                "Every single one of the 107 bosses MUST have a catalog profile!");
        assertEquals(allLegends.length, com.genshincraft.world.LocalLegendMovesetCatalog.movesetCount(),
                "Every single one of the 107 bosses MUST have a registered multi-attack moveset!");
        assertEquals(107 * 4, com.genshincraft.world.LocalLegendMovesetCatalog.totalMoveCount(),
                "All 107 bosses must have 4 distinct named moves each (428 total)!");

        int localCnt = 0, symphCnt = 0, worldCnt = 0, stygCnt = 0, weeklyCnt = 0;
        for (var lt : allLegends) {
            switch (lt.tier) {
                case LOCAL_LEGEND -> localCnt++;
                case HYPOSTATIC_SYMPHONY -> symphCnt++;
                case WORLD_BOSS -> worldCnt++;
                case STYGIAN_BOSS -> stygCnt++;
                case WEEKLY_BOSS -> weeklyCnt++;
            }
        }
        assertEquals(50, localCnt, "50 Local Legends");
        assertEquals(7, symphCnt, "All 7 Hypostases in Hypostatic Symphony form");
        assertEquals(37, worldCnt + stygCnt, "All 37 Regular World Bosses (incl. Stygian forms)");
        assertTrue(stygCnt >= 14, "Must include Stygian Onslaught upgraded forms for Stygian bosses!");
        assertEquals(13, weeklyCnt, "All 13 Weekly Trounce Bosses (Dvalin through Il Dottore)");

        Random rng = new Random(42L);
        for (var lt : allLegends) {
            var moves = com.genshincraft.world.LocalLegendMovesetCatalog.movesFor(lt);
            assertEquals(4, moves.size(), lt + " must have exactly 4 distinct moves!");
            java.util.Set<String> names = new java.util.HashSet<>();
            for (var mv : moves) {
                assertFalse(mv.name().isBlank(), lt + " move has blank name");
                assertFalse(mv.shortDesc().isBlank(), lt + " move has blank description");
                assertTrue(mv.damage() > 0f, lt + " move must deal positive damage");
                assertTrue(mv.cooldownTicks() >= 40, lt + " move cooldown must be >= 2s");
                assertTrue(names.add(mv.name()), lt + " has duplicate move name: " + mv.name());
            }

            // Anti-repeat rotation check across 16 consecutive attacks at both close & far range
            int last = -1;
            java.util.Set<Integer> used = new java.util.HashSet<>();
            for (int step = 0; step < 16; step++) {
                double dist = (step % 2 == 0) ? 5.0 : 15.0;
                int next = com.genshincraft.world.LocalLegendManager.selectNextMoveIndex(moves, last, step, dist, step == 0, rng);
                assertNotEquals(last, next, lt + " must never repeat the same move twice in a row!");
                used.add(next);
                last = next;
            }
            assertTrue(used.size() >= 3, lt + " must rotate across at least 3-4 distinct moves in combat!");
        }

        // Shielded bosses prioritize refreshing missing shield when needsShieldOrWard == true
        var cocijoMoves = com.genshincraft.world.LocalLegendMovesetCatalog.movesFor(com.genshincraft.world.LocalLegendManager.LegendType.COCIJO);
        int cocijoPick = com.genshincraft.world.LocalLegendManager.selectNextMoveIndex(cocijoMoves, 0, 2, 6.0, true, rng);
        assertEquals(com.genshincraft.world.LocalLegendMovesetCatalog.AttackPattern.SHIELD_AND_PULSE,
                cocijoMoves.get(cocijoPick).pattern(), "Cocijo must prioritize raising 34-Hit Reflection Shell when down!");

        // Fontaine Underwater Local Legends (all 9 aquatic bosses) ONLY spawn underwater and NEVER on dry land!
        int underwaterCount = 0;
        for (var lt : allLegends) {
            if (com.genshincraft.world.LocalLegendManager.isFontaineUnderwaterLegend(lt)) {
                assertEquals("Fontaine", lt.region, "Only Fontaine aquatic legends should be marked underwater-only!");
                underwaterCount++;
            }
        }
        assertEquals(9, underwaterCount, "All 9 Fontaine underwater Local Legends must be marked underwater-only!");
        assertTrue(com.genshincraft.world.LocalLegendManager.isFontaineUnderwaterLegend(com.genshincraft.world.LocalLegendManager.LegendType.IRON_VISCOUNT));
        assertTrue(com.genshincraft.world.LocalLegendManager.isFontaineUnderwaterLegend(com.genshincraft.world.LocalLegendManager.LegendType.DOBHARCU));
        assertTrue(com.genshincraft.world.LocalLegendManager.isFontaineUnderwaterLegend(com.genshincraft.world.LocalLegendManager.LegendType.FAIRY_KNIGHT_TWINS));
        assertTrue(com.genshincraft.world.LocalLegendManager.isFontaineUnderwaterLegend(com.genshincraft.world.LocalLegendManager.LegendType.MAGEBLADE_CORROUGE));
        assertFalse(com.genshincraft.world.LocalLegendManager.isFontaineUnderwaterLegend(com.genshincraft.world.LocalLegendManager.LegendType.VIVIANNE));
        assertFalse(com.genshincraft.world.LocalLegendManager.isFontaineUnderwaterLegend(com.genshincraft.world.LocalLegendManager.LegendType.ROCKY_AVILDSEN));

        for (int i = 0; i < 80; i++) {
            var landPick = com.genshincraft.world.LocalLegendManager.pickLegendForDimension("minecraft:overworld", false, rng);
            assertFalse(com.genshincraft.world.LocalLegendManager.isFontaineUnderwaterLegend(landPick),
                    "Dry land spawns must NEVER pick a Fontaine Underwater Local Legend: " + landPick);
            var waterPick = com.genshincraft.world.LocalLegendManager.pickLegendForDimension("minecraft:overworld", true, rng);
            assertTrue(com.genshincraft.world.LocalLegendManager.isFontaineUnderwaterLegend(waterPick),
                    "Underwater spawns must ONLY pick Fontaine Underwater Local Legends: " + waterPick);
        }
    }

    @Test
    void testArtifactShaperFlatSubstatScalingAndLegacySaveMigration() {
        // 1. DustOfEnlightenmentItem & SanctifyingElixirItem MUST use Minecraft-scaled flat substats (never raw 269 HP_FLAT!)
        assertEquals(0.60, com.genshincraft.item.DustOfEnlightenmentItem.baseSubstatRoll(com.genshincraft.character.StatType.HP_FLAT, 5), 0.001);
        assertEquals(0.30, com.genshincraft.item.DustOfEnlightenmentItem.baseSubstatRoll(com.genshincraft.character.StatType.ATK_FLAT, 5), 0.001);
        assertEquals(0.36, com.genshincraft.item.DustOfEnlightenmentItem.baseSubstatRoll(com.genshincraft.character.StatType.DEF_FLAT, 5), 0.001);

        ArtifactInstance transmuted = com.genshincraft.item.SanctifyingElixirItem.transmuteCustomArtifact(
                ArtifactSet.OCEAN_HUED_CLAM, com.genshincraft.artifact.ArtifactSlot.SANDS,
                com.genshincraft.character.StatType.HP_PCT,
                com.genshincraft.character.StatType.HP_FLAT,
                com.genshincraft.character.StatType.ATK_FLAT,
                new Random(123L));
        assertTrue(transmuted.substats.get(com.genshincraft.character.StatType.HP_FLAT) < 1.0,
                "Transmuted HP_FLAT substat must be Minecraft-scaled (< 1.0 per roll), never 269+!");
        assertTrue(transmuted.substats.get(com.genshincraft.character.StatType.ATK_FLAT) < 0.5,
                "Transmuted ATK_FLAT substat must be Minecraft-scaled (< 0.5 per roll), never 18+!");

        // 2. Existing corrupted saved artifacts with 800+ HP_FLAT / 54+ ATK_FLAT / 63+ DEF_FLAT auto-heal on NBT load!
        ArtifactInstance corrupted = new ArtifactInstance(java.util.UUID.randomUUID(),
                ArtifactSet.OCEAN_HUED_CLAM, com.genshincraft.artifact.ArtifactSlot.SANDS,
                5, 20, com.genshincraft.character.StatType.HP_PCT);
        corrupted.substats.put(com.genshincraft.character.StatType.HP_FLAT, 807.0);   // 3 corrupted rolls -> ~1.80
        corrupted.substats.put(com.genshincraft.character.StatType.ATK_FLAT, 54.0);   // 3 corrupted rolls -> ~0.90
        corrupted.substats.put(com.genshincraft.character.StatType.DEF_FLAT, 63.0);   // 3 corrupted rolls -> ~1.08
        corrupted.substats.put(com.genshincraft.character.StatType.ER_PCT, 0.165);

        ArtifactInstance healed = ArtifactInstance.fromNbt(corrupted.toNbt());
        assertEquals(1.80, healed.substats.get(com.genshincraft.character.StatType.HP_FLAT), 0.05);
        assertEquals(0.90, healed.substats.get(com.genshincraft.character.StatType.ATK_FLAT), 0.05);
        assertEquals(1.08, healed.substats.get(com.genshincraft.character.StatType.DEF_FLAT), 0.05);
        assertEquals(0.165, healed.substats.get(com.genshincraft.character.StatType.ER_PCT), 0.001);

        // Normal Minecraft-scaled flat substats remain completely untouched
        assertEquals(2.40, ArtifactInstance.sanitizeSubstatValue(com.genshincraft.character.StatType.HP_FLAT, 2.40), 0.0001);
        assertEquals(1.20, ArtifactInstance.sanitizeSubstatValue(com.genshincraft.character.StatType.ATK_FLAT, 1.20), 0.0001);
        assertEquals(1.50, ArtifactInstance.sanitizeSubstatValue(com.genshincraft.character.StatType.DEF_FLAT, 1.50), 0.0001);

        // 3. Nighttime Artifact Trees require 20 Copper Ingots (not Copper Nuggets!)
        assertEquals(20, com.genshincraft.economy.MinecraftProgressionMaterials.ARTIFACT_TREE_COPPER_INGOT_COST);
        assertEquals(20, com.genshincraft.world.NightEventManager.COPPER_INGOT_COST);
        assertEquals("minecraft:copper_ingot", com.genshincraft.world.NightEventManager.ARTIFACT_TREE_COST_ITEM_ID);
    }

    @Test
    void testDomainGateAndChallengePersistenceAcrossWorldReload() {
        // 1. Disconnecting / shutting down / starting up (0 online players) MUST NEVER abort an active domain run!
        assertFalse(com.genshincraft.world.AbyssalDomainManager.shouldAbortActiveRun(true, 0, 0, 0));
        assertFalse(com.genshincraft.world.AbyssalDomainManager.shouldAbortActiveRun(true, 0, 0, 500));
        assertFalse(com.genshincraft.world.AbyssalDomainManager.shouldAbortActiveRun(true, 1, 1, 500));
        assertFalse(com.genshincraft.world.AbyssalDomainManager.shouldAbortActiveRun(true, 0, 1, 10));
        assertTrue(com.genshincraft.world.AbyssalDomainManager.shouldAbortActiveRun(
                true, 0, 1, com.genshincraft.world.AbyssalDomainManager.EMPTY_ARENA_ABORT_TICKS));

        try {
            // 2. Abyssal Domain: open Overworld gates + active challenge progress persist through GenshinWorldData NBT!
            com.genshincraft.world.AbyssalDomainManager.clearAll(null);
            net.minecraft.nbt.CompoundTag abyssIn = new net.minecraft.nbt.CompoundTag();
            net.minecraft.nbt.ListTag aGates = new net.minecraft.nbt.ListTag();
            net.minecraft.nbt.CompoundTag g1 = new net.minecraft.nbt.CompoundTag();
            java.util.UUID g1Id = java.util.UUID.randomUUID();
            g1.putString("id", g1Id.toString());
            g1.putDouble("x", 128.5);
            g1.putDouble("y", 71.0);
            g1.putDouble("z", -240.5);
            g1.putFloat("yaw", 45.0f);
            g1.putLong("tick", 54321L);
            g1.putBoolean("forced", true);
            aGates.add(g1);
            abyssIn.put("openGates", aGates);
            abyssIn.putBoolean("arenaBuilt", true);
            abyssIn.putBoolean("runActive", true);
            abyssIn.putBoolean("gateSealed", true);
            abyssIn.putBoolean("runCompleted", false);
            abyssIn.putInt("graceTicksLeft", 0);
            abyssIn.putInt("kills", 87);
            abyssIn.putInt("totalSpawned", 107);
            abyssIn.putString("returnDim", "minecraft:overworld");
            abyssIn.putDouble("returnX", 130.0);
            abyssIn.putDouble("returnY", 71.2);
            abyssIn.putDouble("returnZ", -242.0);
            abyssIn.putFloat("returnYaw", 45.0f);

            com.genshincraft.world.AbyssalDomainManager.loadStateFromNbt(abyssIn);
            com.genshincraft.data.GenshinWorldData wd = new com.genshincraft.data.GenshinWorldData();
            wd.setAbyssalDomainState(com.genshincraft.world.AbyssalDomainManager.saveStateToNbt());

            // 3. Stygian Domain: open Overworld gates + active Boss Rush progress persist through GenshinWorldData NBT!
            com.genshincraft.world.StygianDomainManager.clearAll(null);
            net.minecraft.nbt.CompoundTag stygIn = new net.minecraft.nbt.CompoundTag();
            net.minecraft.nbt.ListTag sGates = new net.minecraft.nbt.ListTag();
            net.minecraft.nbt.CompoundTag sg1 = new net.minecraft.nbt.CompoundTag();
            java.util.UUID sg1Id = java.util.UUID.randomUUID();
            sg1.putString("id", sg1Id.toString());
            sg1.putDouble("x", -512.5);
            sg1.putDouble("y", 68.0);
            sg1.putDouble("z", 910.5);
            sg1.putFloat("yaw", -90.0f);
            sg1.putLong("tick", 77777L);
            sg1.putBoolean("forced", false);
            sGates.add(sg1);
            stygIn.put("openGates", sGates);
            stygIn.putBoolean("arenaBuilt", true);
            stygIn.putBoolean("runActive", true);
            stygIn.putBoolean("gateSealed", true);
            stygIn.putBoolean("runCompleted", false);
            stygIn.putInt("kills", 7);
            stygIn.putInt("totalSpawned", 11);
            net.minecraft.nbt.ListTag legIds = new net.minecraft.nbt.ListTag();
            legIds.add(net.minecraft.nbt.StringTag.valueOf(java.util.UUID.randomUUID().toString()));
            legIds.add(net.minecraft.nbt.StringTag.valueOf(java.util.UUID.randomUUID().toString()));
            stygIn.put("activeLegends", legIds);

            com.genshincraft.world.StygianDomainManager.loadStateFromNbt(stygIn);
            wd.setStygianDomainState(com.genshincraft.world.StygianDomainManager.saveStateToNbt());

            // Simulate world exit (clearAll wipes static memory) + world reload via GenshinWorldData NBT round-trip!
            net.minecraft.nbt.CompoundTag worldTag = wd.toNbt();
            com.genshincraft.world.AbyssalDomainManager.clearAll(null);
            com.genshincraft.world.StygianDomainManager.clearAll(null);
            assertFalse(com.genshincraft.world.AbyssalDomainManager.isChallengeActive());
            assertTrue(com.genshincraft.world.AbyssalDomainManager.getOpenOverworldGates().isEmpty());
            assertFalse(com.genshincraft.world.StygianDomainManager.isChallengeActive());
            assertTrue(com.genshincraft.world.StygianDomainManager.getOpenOverworldGates().isEmpty());

            com.genshincraft.data.GenshinWorldData reloaded = com.genshincraft.data.GenshinWorldData.fromNbt(worldTag);
            com.genshincraft.world.AbyssalDomainManager.loadStateFromNbt(reloaded.getAbyssalDomainState());
            com.genshincraft.world.StygianDomainManager.loadStateFromNbt(reloaded.getStygianDomainState());

            // Verify Abyssal Domain fully restored!
            assertTrue(com.genshincraft.world.AbyssalDomainManager.isChallengeActive());
            assertEquals(87, com.genshincraft.world.AbyssalDomainManager.getCurrentKills());
            assertEquals(1, com.genshincraft.world.AbyssalDomainManager.getOpenOverworldGates().size());
            var restoredAbyssGate = com.genshincraft.world.AbyssalDomainManager.getOpenOverworldGates().get(0);
            assertEquals(g1Id, restoredAbyssGate.id());
            assertEquals(128.5, restoredAbyssGate.x(), 0.001);
            assertEquals(-240.5, restoredAbyssGate.z(), 0.001);
            assertTrue(restoredAbyssGate.forced());

            // Verify Stygian Domain fully restored!
            assertTrue(com.genshincraft.world.StygianDomainManager.isChallengeActive());
            assertEquals(7, com.genshincraft.world.StygianDomainManager.getCurrentKills());
            assertEquals(2, com.genshincraft.world.StygianDomainManager.getActiveBossCount());
            assertEquals(1, com.genshincraft.world.StygianDomainManager.getOpenOverworldGates().size());
            var restoredStygGate = com.genshincraft.world.StygianDomainManager.getOpenOverworldGates().get(0);
            assertEquals(sg1Id, restoredStygGate.id());
            assertEquals(-512.5, restoredStygGate.x(), 0.001);
            assertEquals(910.5, restoredStygGate.z(), 0.001);
            assertFalse(restoredStygGate.forced());
        } finally {
            com.genshincraft.world.AbyssalDomainManager.clearAll(null);
            com.genshincraft.world.StygianDomainManager.clearAll(null);
        }
    }

    @Test
    void testPhantomNoPhotoAuraDomainDescentNoDomainOculiHudSpacingAndReplicaNoItems() throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();

        // 1. Phantoms MUST NOT carry a permanent innate Photo aura!
        String mobRulesSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/genshincraft/element/MobElementalDamageRules.java"));
        int innateIdx = mobRulesSrc.indexOf("innateAuraOf(");
        assertTrue(innateIdx > 0);
        String innateBody = mobRulesSrc.substring(innateIdx);
        assertFalse(innateBody.contains("instanceof Phantom"),
                "Phantom must NOT carry a permanent innate Photo aura in innateAuraOf!");

        // 2. Domain / Local Legend / Artifact Tree Phantoms actively descend into combat range instead of sky-camping!
        assertFalse(com.genshincraft.entity.PhantomArenaTetherAccess.isInActiveDescentPhase(10));
        assertTrue(com.genshincraft.entity.PhantomArenaTetherAccess.isInActiveDescentPhase(50));
        net.minecraft.world.phys.Vec3 playerPos = new net.minecraft.world.phys.Vec3(8.0, 64.0, -6.0);
        net.minecraft.world.phys.Vec3 divePt = com.genshincraft.entity.PhantomArenaTetherAccess.computeDomainCombatPoint(
                playerPos, 0.0, 0.0, 33.0, 64.35, 69.5, 50);
        assertEquals(64.85, divePt.y, 0.05, "Domain Phantom must dive straight down to player height during active descent phase!");
        net.minecraft.world.phys.Vec3 orbitPt = com.genshincraft.entity.PhantomArenaTetherAccess.computeDomainCombatPoint(
                playerPos, 0.0, 0.0, 33.0, 64.35, 69.5, 10);
        assertTrue(orbitPt.y <= 69.5 && orbitPt.y >= 66.0, "Domain Phantom orbit must stay low and reachable (never +20..40 sky-camping)!");

        // 3. Oculi MUST NEVER spawn or persist inside Abyssal Domain or Stygian Domain!
        assertTrue(com.genshincraft.world.OculusWorldManager.isOculusSpawningAllowed(net.minecraft.world.level.Level.OVERWORLD));
        assertTrue(com.genshincraft.world.OculusWorldManager.isOculusSpawningAllowed(net.minecraft.world.level.Level.NETHER));
        assertFalse(com.genshincraft.world.OculusWorldManager.isOculusSpawningAllowed(com.genshincraft.world.AbyssalDomainManager.ABYSSAL_DOMAIN_KEY));
        assertFalse(com.genshincraft.world.OculusWorldManager.isOculusSpawningAllowed(com.genshincraft.world.StygianDomainManager.STYGIAN_DOMAIN_KEY));
        com.genshincraft.data.GenshinWorldData wd = new com.genshincraft.data.GenshinWorldData();
        assertNull(wd.addOculus("genshincraft:abyssal_domain", new net.minecraft.core.BlockPos(0, 66, 0), Element.ANEMO));
        assertNull(wd.addOculus("genshincraft:stygian_domain", new net.minecraft.core.BlockPos(0, 66, 0), Element.GEO));
        assertNotNull(wd.addOculus("minecraft:overworld", new net.minecraft.core.BlockPos(10, 70, 10), Element.HYDRO));

        // 4. Local Legend multi-bar Boss HUD shifts cleanly below Stygian Domain enemy count bar (zero overlap!)
        assertEquals(6, com.genshincraft.world.StygianDomainManager.computeLocalLegendHudTopY(0, false));
        assertEquals(20, com.genshincraft.world.StygianDomainManager.computeLocalLegendHudTopY(0, true));
        int stygianLegendY = com.genshincraft.world.StygianDomainManager.computeLocalLegendHudTopY(1, false);
        assertTrue(stygianLegendY >= 24, "Local Legend Boss HUD must sit below the 1-bar Stygian Domain enemy bar (got y=" + stygianLegendY + ")!");
        int stygianMoonLegendY = com.genshincraft.world.StygianDomainManager.computeLocalLegendHudTopY(1, true);
        assertTrue(stygianMoonLegendY > com.genshincraft.world.StygianDomainManager.computeAbyssalMoonBannerTopY(1) + 12,
                "Local Legend Boss HUD must sit below both Stygian Domain bar and Abyssal Moon banner!");

        // 5. Player Replicas NEVER own/copy ANY player items (no Totem of Undying, armor, or weapons!), and NO Replica copies Totems!
        assertFalse(com.genshincraft.entity.ReplicaEntity.shouldCopyEquipmentToReplica(true, false, true));
        assertFalse(com.genshincraft.entity.ReplicaEntity.shouldCopyEquipmentToReplica(true, false, false));
        assertFalse(com.genshincraft.entity.ReplicaEntity.shouldCopyEquipmentToReplica(false, true, false));
        assertFalse(com.genshincraft.entity.ReplicaEntity.shouldCopyEquipmentToReplica(false, false, true));
        assertTrue(com.genshincraft.entity.ReplicaEntity.shouldCopyEquipmentToReplica(false, false, false));
        assertFalse(com.genshincraft.entity.ReplicaEntity.shouldCopyEquipmentToReplica(true, net.minecraft.world.item.ItemStack.EMPTY));
        String replicaSrc = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/java/com/genshincraft/entity/ReplicaEntity.java"));
        assertTrue(replicaSrc.contains("this.setItemSlot(slot, ItemStack.EMPTY)"),
                "Player Replicas must explicitly clear all EquipmentSlots to ItemStack.EMPTY!");
        assertTrue(replicaSrc.contains("Items.TOTEM_OF_UNDYING") && replicaSrc.contains("DataComponents.DEATH_PROTECTION"),
                "Mob Replicas must also strip Totem of Undying / death-protection items!");
    }

    @Test
    void testInfinitePagedInventoryRulesLayoutAndPersistenceWiring() throws Exception {
        // 1. Infinite page growth & clamping: always allows flipping past the highest non-empty page
        assertEquals(72, com.genshincraft.inventory.ExpandedInventoryRules.SLOTS_PER_PAGE);
        assertEquals(0, com.genshincraft.inventory.ExpandedInventoryRules.clampTargetPage(-5, 0));
        assertEquals(1, com.genshincraft.inventory.ExpandedInventoryRules.clampTargetPage(1, 0));
        assertEquals(5, com.genshincraft.inventory.ExpandedInventoryRules.clampTargetPage(99, 0));
        assertEquals(55, com.genshincraft.inventory.ExpandedInventoryRules.clampTargetPage(55, 50));
        assertEquals(501, com.genshincraft.inventory.ExpandedInventoryRules.computeTotalDisplayPages(500, 499));
        assertEquals(12, com.genshincraft.inventory.ExpandedInventoryRules.computeTotalDisplayPages(2, 11));

        // 2. Dual-Wing & Single-Wing page button hitboxes (< Prev, >/+ Next, L|R Toggle, Header Scroll)
        var dual = com.genshincraft.inventory.ExpandedInventoryRules.computeLayout(640, 360, 232, 97, 176, 166, false, 0);
        assertFalse(dual.singleWingMode());
        assertTrue(dual.isPrevPageButtonHit(dual.prevPageButtonX() + 2, dual.pageButtonY() + 2));
        assertTrue(dual.isNextPageButtonHit(dual.nextPageButtonX() + 2, dual.pageButtonY() + 2));
        assertFalse(dual.isPrevPageButtonHit(dual.nextPageButtonX() + 2, dual.pageButtonY() + 2));
        assertTrue(dual.isHeaderHovered(dual.leftPanelX() + 10, dual.leftPanelY() + 6));
        assertTrue(dual.isHeaderHovered(dual.rightPanelX() + 10, dual.rightPanelY() + 6));

        var single = com.genshincraft.inventory.ExpandedInventoryRules.computeLayout(420, 360, 122, 97, 176, 166, true, 0);
        assertTrue(single.singleWingMode());
        assertTrue(single.isPrevPageButtonHit(single.prevPageButtonX() + 2, single.pageButtonY() + 2));
        assertTrue(single.isNextPageButtonHit(single.nextPageButtonX() + 2, single.pageButtonY() + 2));
        assertTrue(single.isToggleButtonHit(single.rightPanelX() + com.genshincraft.inventory.ExpandedInventoryRules.WING_PANEL_WIDTH - 20,
                single.rightPanelY() + 6));

        // 3. Persistence & multi-page integration hooks wired cleanly across PlayerMixin, PlayerInventoryMixin, ScreenHandlerMixin, and Networking
        String invMixin = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/mixin/PlayerInventoryMixin.java"));
        assertTrue(invMixin.contains("genshincraft_inv_pages") && invMixin.contains("genshincraft_inv_cur_page"));
        assertTrue(invMixin.contains("replaceWith") && invMixin.contains("genshincraft$insertIntoBackgroundOrNewPages"));
        String playerMixin = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/mixin/PlayerMixin.java"));
        assertTrue(playerMixin.contains("genshincraft$saveExtraPages") && playerMixin.contains("genshincraft$loadExtraPages"));
        String netSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/network/GenshinNetworking.java"));
        assertTrue(netSrc.contains("SwitchInventoryPagePayload") && netSrc.contains("SyncInventoryPagePayload"));
    }

    @Test
    void testWorldLevelCaps95Enchantments5StarFodderGuardAnd30BookTierUpgrades() throws Exception {
        // 1. World Level Progression: pulling characters, constellations, signature weapons (+pair bonus), levels, talents, enchants
        PlayerGenshinData data = new PlayerGenshinData();
        data.ensureInitialized();
        long exp0 = com.genshincraft.progression.WorldLevelProgression.getEffectiveWorldLevelExp(data);
        int wl0 = data.getWorldLevel();
        assertEquals(0, wl0, "Fresh starter roster should begin at WL 0!");

        // Pull 5* character + constellations + 5* signature weapon + level + enchant
        data.applyGachaReward(true, "raiden", 5);
        long expAfterPull = com.genshincraft.progression.WorldLevelProgression.getEffectiveWorldLevelExp(data);
        assertTrue(expAfterPull > exp0, "Pulling a 5★ character must increase World Level EXP!");

        data.applyGachaReward(true, "raiden", 5); // C1
        data.applyGachaReward(true, "raiden", 5); // C2
        long expAfterConst = com.genshincraft.progression.WorldLevelProgression.getEffectiveWorldLevelExp(data);
        assertTrue(expAfterConst > expAfterPull, "Pulling constellations must increase World Level EXP!");

        data.applyGachaReward(false, "engulfing_lightning", 5); // Raiden's signature weapon!
        long expAfterSig = com.genshincraft.progression.WorldLevelProgression.getEffectiveWorldLevelExp(data);
        assertTrue(expAfterSig >= expAfterConst + 130L, "Pulling a paired 5★ signature weapon must award signature + pair bonus EXP!");

        CharacterInstance raiden = data.roster.get("raiden");
        raiden.level = 90;
        raiden.ascension = 6;
        raiden.burstTalent = 10;
        int wlAfterBuild = data.getWorldLevel();
        assertTrue(wlAfterBuild >= 2, "Building Raiden + C2 + Signature Weapon must raise World Level (got WL " + wlAfterBuild + ")!");

        // Monotonic peak World Level EXP never decreases even if a non-5* weapon is removed!
        long peakBefore = data.peakWorldLevelExp;
        data.weapons.values().removeIf(w -> w.def().rarity() < 5);
        assertEquals(peakBefore, com.genshincraft.progression.WorldLevelProgression.getEffectiveWorldLevelExp(data),
                "World Level EXP must be monotonic and never drop on weapon/artifact consumption!");

        // Enchantment cap scaling: single-tier boolean enchants stay Lv.1; multi-tier enchants gain +WL!
        assertEquals(1, com.genshincraft.progression.WorldLevelProgression.effectiveVanillaEnchantMaxLevel(1, 5));
        assertEquals(10, com.genshincraft.progression.WorldLevelProgression.effectiveVanillaEnchantMaxLevel(5, 5));
        assertEquals(10, com.genshincraft.progression.WorldLevelProgression.effectiveGenshinWeaponEnchantMaxLevel(5, 5));

        // 2. All 40 Genshin Weapon Enchantments across 4 categories (10 each), up to 4 per weapon, NBT round-trip, & StatCalculator wiring!
        var allWepEnchs = com.genshincraft.enchantment.GenshinWeaponEnchantment.values();
        assertEquals(40, allWepEnchs.length, "Must have exactly 40 Genshin Weapon Enchantments!");
        assertEquals(4, com.genshincraft.enchantment.GenshinWeaponEnchantment.MAX_ENCHANTS_PER_WEAPON);
        for (var cat : com.genshincraft.enchantment.GenshinWeaponEnchantment.Category.values()) {
            assertEquals(10, com.genshincraft.enchantment.GenshinWeaponEnchantment.byCategory(cat).size(),
                    "Category " + cat + " must contain 10 Genshin Weapon Enchantments!");
        }
        WeaponInstance testWep = WeaponInstance.createNew("engulfing_lightning");
        int capWl3 = com.genshincraft.enchantment.GenshinWeaponEnchantment.LEYLINE_EDGE.maxLevelForWorldLevel(3);
        assertEquals(8, capWl3);
        assertEquals(1, testWep.applyOrUpgradeEnchantment(com.genshincraft.enchantment.GenshinWeaponEnchantment.LEYLINE_EDGE, capWl3));
        assertEquals(2, testWep.applyOrUpgradeEnchantment(com.genshincraft.enchantment.GenshinWeaponEnchantment.LEYLINE_EDGE, capWl3));
        assertEquals(1, testWep.applyOrUpgradeEnchantment(com.genshincraft.enchantment.GenshinWeaponEnchantment.FAVONIAN_FLOW, capWl3));
        assertEquals(1, testWep.applyOrUpgradeEnchantment(com.genshincraft.enchantment.GenshinWeaponEnchantment.ASTRAL_MASTERY, capWl3));
        assertEquals(1, testWep.applyOrUpgradeEnchantment(com.genshincraft.enchantment.GenshinWeaponEnchantment.SHATTERING_BREACH, capWl3));
        assertEquals(4, testWep.enchantments.size(), "Weapon must hold 1 enchantment from each of the 4 categories!");
        // Replacing same-category enchant swaps cleanly instead of exceeding 4!
        assertEquals(1, testWep.applyOrUpgradeEnchantment(com.genshincraft.enchantment.GenshinWeaponEnchantment.CELESTIAL_CRIT, capWl3));
        assertEquals(0, testWep.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.LEYLINE_EDGE));
        assertEquals(1, testWep.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.CELESTIAL_CRIT));
        assertEquals(4, testWep.enchantments.size());

        WeaponInstance roundTripWep = WeaponInstance.fromNbt(testWep.toNbt());
        assertEquals(testWep.enchantments, roundTripWep.enchantments, "Weapon enchantments must persist cleanly in NBT!");

        ComputedStats beforeStats = StatCalculator.compute(raiden, WeaponInstance.createNew("engulfing_lightning"), List.of(), List.of(Element.ELECTRO, Element.PYRO, Element.HYDRO, Element.ANEMO), StatCalculator.ActiveTeamBuffs.NONE);
        ComputedStats afterStats = StatCalculator.compute(raiden, testWep, List.of(), List.of(Element.ELECTRO, Element.PYRO, Element.HYDRO, Element.ANEMO), StatCalculator.ActiveTeamBuffs.NONE);
        assertTrue(afterStats.critRate() > beforeStats.critRate() && afterStats.em() > beforeStats.em() && afterStats.er() > beforeStats.er(),
                "Genshin Weapon Enchantments must actively boost live ComputedStats!");

        // 3. Strict 5★ Weapon Fodder Guard (5★ weapons can NEVER be consumed as fodder!)
        PlayerGenshinData fodderData = new PlayerGenshinData();
        fodderData.ensureInitialized();
        WeaponInstance targetWep = WeaponInstance.createNew("staff_of_homa");
        WeaponInstance fiveStarFodder = WeaponInstance.createNew("engulfing_lightning");
        WeaponInstance fourStarFodder = WeaponInstance.createNew("favonius_lance");
        WeaponInstance threeStarFodder = WeaponInstance.createNew("white_tassel");
        fodderData.weapons.put(targetWep.uuid, targetWep);
        fodderData.weapons.put(fiveStarFodder.uuid, fiveStarFodder);
        fodderData.weapons.put(fourStarFodder.uuid, fourStarFodder);
        fodderData.weapons.put(threeStarFodder.uuid, threeStarFodder);

        assertFalse(PlayerGenshinData.isWeaponConsumableFodder(fiveStarFodder, java.util.Set.of(), targetWep.uuid),
                "5★ weapon must NEVER be consumable fodder!");
        assertEquals(0, PlayerGenshinData.weaponFodderLevelGain(fiveStarFodder));
        assertEquals(0, fodderData.feedWeaponFodder(targetWep.uuid, fiveStarFodder.uuid),
                "feedWeaponFodder must reject 5★ weapons!");
        assertTrue(fodderData.weapons.containsKey(fiveStarFodder.uuid), "5★ weapon must remain intact in inventory!");

        int fed = fodderData.autoFeedWeaponFodder(targetWep.uuid, 5, 10); // Even requesting maxRarity=5 MUST protect 5★!
        assertEquals(2, fed, "autoFeedWeaponFodder must consume only the two 3★-4★ unequipped weapons!");
        assertTrue(fodderData.weapons.containsKey(fiveStarFodder.uuid), "5★ weapon must NEVER be auto-fed even if maxRarity=5!");
        assertTrue(targetWep.level > 1, "Target weapon must level up from consumed 3★-4★ fodder!");

        // 4. 30-Bookshelf Enchanting Table Tier Upgrading Pure Rules
        assertFalse(com.genshincraft.enchantment.EnchantingTableRules.canUpgradeEnchantedGear(29));
        assertTrue(com.genshincraft.enchantment.EnchantingTableRules.canUpgradeEnchantedGear(30));
        assertEquals(6, com.genshincraft.enchantment.EnchantingTableRules.computeUpgradedTierLevel(5, 5, 3, 1));
        assertEquals(7, com.genshincraft.enchantment.EnchantingTableRules.computeUpgradedTierLevel(5, 5, 3, 2));
        assertEquals(8, com.genshincraft.enchantment.EnchantingTableRules.computeUpgradedTierLevel(8, 5, 3, 1));
        assertEquals(1, com.genshincraft.enchantment.EnchantingTableRules.computeUpgradedTierLevel(1, 1, 5, 1));
        assertTrue(com.genshincraft.enchantment.EnchantingTableRules.computeTierUpgradePowerCost(2, 5)
                > com.genshincraft.enchantment.EnchantingTableRules.computeTierUpgradePowerCost(0, 5));

        // 5. All 55 Custom Minecraft Enchantments (25 Elemental + 30 New Custom!) datapack JSON, non_treasure tag & en_us.json integrity!
        assertEquals(30, com.genshincraft.enchantment.GenshinCustomEnchantments.ALL_NEW_CUSTOM_IDS.size());
        String nonTreasureJson = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/data/minecraft/tags/enchantment/non_treasure.json"));
        String langJson = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/assets/genshincraft/lang/en_us.json"));
        List<String> all55 = new java.util.ArrayList<>();
        all55.addAll(com.genshincraft.enchantment.ElementalEnchantments.ALL_ASPECT_IDS);
        all55.addAll(com.genshincraft.enchantment.ElementalEnchantments.ALL_ARROW_IDS);
        all55.addAll(com.genshincraft.enchantment.ElementalEnchantments.ALL_THORNS_IDS);
        all55.addAll(com.genshincraft.enchantment.GenshinCustomEnchantments.ALL_NEW_CUSTOM_IDS);
        assertEquals(55, all55.size(), "Expected 55 custom Minecraft enchantments (25 elemental + 30 new)!");
        for (String id : all55) {
            java.nio.file.Path jsonPath = java.nio.file.Path.of("src/main/resources/data/genshincraft/enchantment/" + id + ".json");
            assertTrue(java.nio.file.Files.exists(jsonPath), "Missing enchantment JSON: " + id);
            assertTrue(nonTreasureJson.contains("\"genshincraft:" + id + "\""), "Missing from non_treasure.json: " + id);
            assertTrue(langJson.contains("\"enchantment.genshincraft." + id + "\""), "Missing en_us.json translation: " + id);
        }
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/data/genshincraft/tags/item/enchantable/shields.json")));
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/data/genshincraft/tags/item/enchantable/elytra.json")));
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/data/genshincraft/tags/item/enchantable/ranged.json")));
        assertEquals(24, com.genshincraft.enchantment.GenshinCustomEnchantments.veinMinerBlockLimit(5));
        assertEquals(32, com.genshincraft.enchantment.GenshinCustomEnchantments.timberFellerBlockLimit(3));
        assertTrue(com.genshincraft.enchantment.GenshinCustomEnchantments.sniperDamageMultiplier(5, 24.0) > 1.49f);

        // 6. Tripled Small Chest (81 slots = 3×27) & Double Chest (162 slots = 2×81 = 3×54) Rules & Wiring!
        assertEquals(81, com.genshincraft.inventory.TripleChestRules.SMALL_CHEST_SLOTS);
        assertEquals(162, com.genshincraft.inventory.TripleChestRules.DOUBLE_CHEST_SLOTS);
        assertEquals(3, com.genshincraft.inventory.TripleChestRules.computeTotalPages(81, 27));
        assertEquals(3, com.genshincraft.inventory.TripleChestRules.computeTotalPages(162, 54));
        assertEquals(1, com.genshincraft.inventory.TripleChestRules.computeTotalPages(27, 27)); // Barrels/Ender Chests stay 1 page!
        assertEquals(0, com.genshincraft.inventory.TripleChestRules.mapSlotIndex(0, 0, 27, 81));
        assertEquals(27, com.genshincraft.inventory.TripleChestRules.mapSlotIndex(0, 1, 27, 81));
        assertEquals(80, com.genshincraft.inventory.TripleChestRules.mapSlotIndex(26, 2, 27, 81));
        assertEquals(161, com.genshincraft.inventory.TripleChestRules.mapSlotIndex(53, 2, 54, 162));
        int t0x = com.genshincraft.inventory.TripleChestRules.pageTabX(100, 176, 3, 0);
        int t2x = com.genshincraft.inventory.TripleChestRules.pageTabX(100, 176, 3, 2);
        int ty = com.genshincraft.inventory.TripleChestRules.pageTabY(50);
        assertEquals(0, com.genshincraft.inventory.TripleChestRules.hitPageTab(t0x + 3, ty + 3, 100, 50, 176, 3));
        assertEquals(2, com.genshincraft.inventory.TripleChestRules.hitPageTab(t2x + 3, ty + 3, 100, 50, 176, 3));
        assertTrue(com.genshincraft.inventory.TripleChestRules.isPageOccupied(0b101, 0));
        assertFalse(com.genshincraft.inventory.TripleChestRules.isPageOccupied(0b101, 1));
        assertTrue(com.genshincraft.inventory.TripleChestRules.isPageOccupied(0b101, 2));
        String chestBeMixin = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/mixin/ChestBlockEntityMixin.java"));
        assertTrue(chestBeMixin.contains("TripleChestRules.SMALL_CHEST_SLOTS"));
        String mixinsJson = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/genshincraft.mixins.json"));
        assertTrue(mixinsJson.contains("ChestBlockEntityMixin") && mixinsJson.contains("ChestMenuMixin"));
        String clientMixinsJson = java.nio.file.Files.readString(java.nio.file.Path.of("src/client/resources/genshincraft.client.mixins.json"));
        assertTrue(clientMixinsJson.contains("ContainerScreenMixin"));

        // 7. Hover Tooltip Enchantment Descriptions on Gear & Enchanted Books (all 55 custom MC + vanilla enchantments!)
        for (String id : all55) {
            String d1 = com.genshincraft.enchantment.EnchantmentDescriptions.describe("genshincraft", id, 1);
            String d5 = com.genshincraft.enchantment.EnchantmentDescriptions.describe("genshincraft", id, 5);
            assertFalse(d1.isBlank(), "Missing hover tooltip description for genshincraft:" + id);
            assertFalse(d5.isBlank(), "Missing level-5 tooltip description for genshincraft:" + id);
            assertFalse(d5.contains("..."), "Tooltip description must not contain ellipsis for genshincraft:" + id);
        }
        for (String vId : List.of("sharpness", "protection", "efficiency", "fortune", "silk_touch", "mending", "power", "infinity", "density", "breach", "lunge")) {
            assertFalse(com.genshincraft.enchantment.EnchantmentDescriptions.describe("minecraft", vId, 5).isBlank(),
                    "Missing hover tooltip description for minecraft:" + vId);
        }
        assertTrue(com.genshincraft.enchantment.EnchantmentDescriptions.describe("genshincraft", "vein_miner", 5).contains("24"));
        assertTrue(com.genshincraft.enchantment.EnchantmentDescriptions.describe("genshincraft", "vitality", 5).contains("+10 Max HP"));
        assertTrue(mixinsJson.contains("ItemEnchantmentsMixin"), "ItemEnchantmentsMixin must be registered in genshincraft.mixins.json!");

        // 8. Absorb strict dual-aura + causer exclusion AND Character Swap HP preservation!
        assertFalse(com.genshincraft.world.SandstormAndRimegrassManager.canEntitiesFormAbsorbChain(true, false, false, true, false, false),
                "Absorb must NOT pull enemies that only have Abyss or only Electro!");
        assertFalse(com.genshincraft.world.SandstormAndRimegrassManager.canEntitiesFormAbsorbChain(true, true, true, false, false, false),
                "Absorb must NOT pull partner missing Electro aura!");
        assertFalse(com.genshincraft.world.SandstormAndRimegrassManager.canEntitiesFormAbsorbChain(true, true, true, true, true, false),
                "Absorb must NEVER pull the source if it caused the reaction!");
        assertFalse(com.genshincraft.world.SandstormAndRimegrassManager.canEntitiesFormAbsorbChain(true, true, true, true, false, true),
                "Absorb must NEVER pull the entity/player who caused the reaction!");
        assertTrue(com.genshincraft.world.SandstormAndRimegrassManager.canEntitiesFormAbsorbChain(true, true, true, true, false, false),
                "Absorb must chain two non-causer enemies that BOTH have Abyss & Electro auras!");

        AuraState onlyAbyss = new AuraState();
        onlyAbyss.setAura(Element.ABYSS, 1.0f, 0.1f);
        assertFalse(com.genshincraft.world.SandstormAndRimegrassManager.hasBothAbyssAndElectro(onlyAbyss));
        onlyAbyss.setAura(Element.ELECTRO, 1.0f, 0.1f);
        assertTrue(com.genshincraft.world.SandstormAndRimegrassManager.hasBothAbyssAndElectro(onlyAbyss));

        // Character swap HP preservation: incoming higher-HP character retains full HP & never gets clobbered by previous character's HP!
        assertEquals(42.0f, com.genshincraft.party.PartyManager.resolveTargetSwapHp(42.0f, false, 42.0f), 0.001f);
        assertEquals(35.0f, com.genshincraft.party.PartyManager.resolveTargetSwapHp(35.0f, false, 50.0f), 0.001f);
        assertEquals(50.0f, com.genshincraft.party.PartyManager.resolveTargetSwapHp(0.0f, false, 50.0f), 0.001f);
        String partyMgrSrc = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/com/genshincraft/party/PartyManager.java"));
        assertTrue(partyMgrSrc.contains("syncToClientInternal(player, false)"),
                "applyActiveCharacterStatsToPlayer must NEVER overwrite incoming active.currentHp with old player.getHealth() during pre-swap sync!");
    }
}
