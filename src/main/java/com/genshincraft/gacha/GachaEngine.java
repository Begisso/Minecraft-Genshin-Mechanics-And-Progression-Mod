package com.genshincraft.gacha;

import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.weapon.WeaponRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Exact Genshin Impact Gacha probability & pity engine:
 * - Character & Standard: 5* base 0.6%, Soft Pity starts at pull 74 (+6%/pull), Hard Pity at 90 (100%).
 * - Weapon Banner: 5* base 0.7%, Soft Pity starts at pull 63 (+7%/pull), Hard Pity at 80 (100%).
 * - 4* base 5.1%, pull 9 jumps to 56.1%, Hard Pity at pull 10 (100%).
 * - 50/50 Featured system with carryover Guarantee on loss.
 * - Dupe Constellation C0->C6 + C6 overflow Intertwined Fate refund (1 Fate for 4*, 5 Fates for 5*).
 */
public final class GachaEngine {
    private GachaEngine() {}

    public record PullOutcome(
            boolean isCharacter,
            String rewardId,
            String displayName,
            int rarity,              // 3, 4, or 5
            boolean isNew,
            int newConstellation,    // 0..6 if character
            int refundedFates,       // 1 (4* C6+) or 5 (5* C6+)
            int starglitterGained,
            int stardustGained,
            int netherStarsGained    // 1 Nether Star (Masterless Stella Fortuna) on C6 5* dupe!
    ) {
        public PullOutcome(boolean isCharacter, String rewardId, String displayName, int rarity,
                           boolean isNew, int newConstellation, int refundedFates, int starglitterGained, int stardustGained) {
            this(isCharacter, rewardId, displayName, rarity, isNew, newConstellation, refundedFates, starglitterGained, stardustGained, 0);
        }
    }

    /** Exact Genshin 5-star probability for the given 1-indexed pull number since last 5-star. */
    public static double fiveStarRate(int pullNumber, BannerDef.BannerKind kind) {
        if (kind == BannerDef.BannerKind.WEAPON_EVENT) {
            if (pullNumber >= 80) return 1.0;
            if (pullNumber >= 63) return Math.min(1.0, 0.007 + (pullNumber - 62) * 0.07);
            return 0.007;
        }
        if (pullNumber >= 90) return 1.0;
        if (pullNumber >= 74) return Math.min(1.0, 0.006 + (pullNumber - 73) * 0.06);
        return 0.006;
    }

    /** Exact Genshin 4-star probability for the given 1-indexed pull number since last 4-star+. */
    public static double fourStarRate(int pullNumber) {
        if (pullNumber >= 10) return 1.0;
        if (pullNumber == 9) return 0.561;
        return 0.051;
    }

    public interface RewardApplier {
        /**
         * Grants a rolled character or weapon to the player and returns a completed PullOutcome
         * including whether it was new, constellation level, or C6 Fate refund.
         */
        PullOutcome grant(boolean isCharacter, String rewardId, int rarity);
    }

    public static PullOutcome rollOnce(BannerDef banner, PityState pityState, Random rng, RewardApplier applier) {
        return rollOnce(banner, null, pityState, rng, applier);
    }

    /**
     * Rolls once on {@code banner}, optionally targeting {@code chosenFeaturedId} (must belong to the banner's
     * featured 5* list — lets players choose which character/weapon to pull on their discovered banner!).
     */
    public static PullOutcome rollOnce(BannerDef banner, String chosenFeaturedId, PityState pityState, Random rng, RewardApplier applier) {
        PityState.PoolPity pool = pityState.forKind(banner.kind());
        pool.fiveStarPity++;
        pool.fourStarPity++;
        pool.totalPulls++;

        double p5 = fiveStarRate(pool.fiveStarPity, banner.kind());
        double p4 = fourStarRate(pool.fourStarPity);
        double roll = rng.nextDouble();

        int rarity;
        if (roll < p5) {
            rarity = 5;
            pool.fiveStarPity = 0;
            pool.fourStarPity = 0;
        } else if (roll < p5 + p4) {
            rarity = 4;
            pool.fourStarPity = 0;
        } else {
            rarity = 3;
        }

        boolean isCharacter;
        String rewardId;
        String targetFeatured = (chosenFeaturedId != null && banner.featuredFiveStars().contains(chosenFeaturedId))
                ? chosenFeaturedId
                : banner.featuredFiveStars().get(0);

        if (banner.kind() == BannerDef.BannerKind.WEAPON_EVENT) {
            if (rarity == 5) {
                isCharacter = false;
                boolean winFeatured = pool.fiveStarGuaranteed || rng.nextDouble() < 0.75;
                if (winFeatured) {
                    pool.fiveStarGuaranteed = false;
                    rewardId = targetFeatured;
                } else {
                    pool.fiveStarGuaranteed = true;
                    List<String> offBanner = new ArrayList<>(WeaponRegistry.pullableByRarity(5));
                    offBanner.remove(targetFeatured);
                    if (offBanner.isEmpty()) offBanner = WeaponRegistry.pullableByRarity(5);
                    rewardId = offBanner.get(rng.nextInt(offBanner.size()));
                }
            } else if (rarity == 4) {
                isCharacter = false;
                boolean winFeatured = pool.fourStarGuaranteed || rng.nextDouble() < 0.75;
                pool.fourStarGuaranteed = !winFeatured;
                List<String> pool4 = (winFeatured && !banner.featuredFourStars().isEmpty())
                        ? banner.featuredFourStars()
                        : WeaponRegistry.pullableByRarity(4);
                rewardId = pool4.get(rng.nextInt(pool4.size()));
            } else {
                isCharacter = false;
                List<String> pool3 = WeaponRegistry.pullableByRarity(3);
                rewardId = pool3.get(rng.nextInt(pool3.size()));
            }
        } else if (banner.kind() == BannerDef.BannerKind.CHARACTER_EVENT) {
            if (rarity == 5) {
                isCharacter = true;
                boolean win5050 = pool.fiveStarGuaranteed || rng.nextBoolean();
                if (win5050) {
                    pool.fiveStarGuaranteed = false;
                    rewardId = targetFeatured;
                } else {
                    pool.fiveStarGuaranteed = true;
                    List<String> offBanner = new ArrayList<>(CharacterRegistry.standardFiveStars());
                    offBanner.remove(targetFeatured);
                    if (offBanner.isEmpty()) offBanner = CharacterRegistry.standardFiveStars();
                    rewardId = offBanner.get(rng.nextInt(offBanner.size()));
                }
            } else if (rarity == 4) {
                boolean winFeatured = pool.fourStarGuaranteed || rng.nextBoolean();
                if (winFeatured && !banner.featuredFourStars().isEmpty()) {
                    pool.fourStarGuaranteed = false;
                    isCharacter = true;
                    rewardId = banner.featuredFourStars().get(rng.nextInt(banner.featuredFourStars().size()));
                } else {
                    pool.fourStarGuaranteed = true;
                    if (rng.nextDouble() < 0.70) {
                        isCharacter = true;
                        List<String> chars = CharacterRegistry.allFourStars();
                        rewardId = chars.get(rng.nextInt(chars.size()));
                    } else {
                        isCharacter = false;
                        List<String> weaps = WeaponRegistry.pullableByRarity(4);
                        rewardId = weaps.get(rng.nextInt(weaps.size()));
                    }
                }
            } else {
                isCharacter = false;
                List<String> pool3 = WeaponRegistry.pullableByRarity(3);
                rewardId = pool3.get(rng.nextInt(pool3.size()));
            }
        } else {
            // Standard Banner (Wanderlust Invocation — never drops Billet Prototypes!)
            if (rarity == 5) {
                if (rng.nextDouble() < 0.75) {
                    isCharacter = true;
                    List<String> chars = CharacterRegistry.standardFiveStars();
                    rewardId = chars.get(rng.nextInt(chars.size()));
                } else {
                    isCharacter = false;
                    List<String> weaps = WeaponRegistry.pullableByRarity(5);
                    rewardId = weaps.get(rng.nextInt(weaps.size()));
                }
            } else if (rarity == 4) {
                if (rng.nextDouble() < 0.65) {
                    isCharacter = true;
                    List<String> chars = CharacterRegistry.allFourStars();
                    rewardId = chars.get(rng.nextInt(chars.size()));
                } else {
                    isCharacter = false;
                    List<String> weaps = WeaponRegistry.pullableByRarity(4);
                    rewardId = weaps.get(rng.nextInt(weaps.size()));
                }
            } else {
                isCharacter = false;
                List<String> pool3 = WeaponRegistry.pullableByRarity(3);
                rewardId = pool3.get(rng.nextInt(pool3.size()));
            }
        }

        PullOutcome outcome = applier.grant(isCharacter, rewardId, rarity);
        pityState.starglitter += outcome.starglitterGained();
        pityState.stardust += outcome.stardustGained();
        return outcome;
    }
}
