package com.genshincraft.element;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure Genshin Impact Gauge Unit Theory & Elemental Reaction resolver,
 * with Minecraft-adapted transformative/additive scaling curves.
 */
public final class ReactionCalculator {
    private ReactionCalculator() {}

    public record ReactionOutcome(
            ReactionType type,
            Element swirledOrShardElement,
            double amplifyingMultiplier,   // 1.0 unless Vaporize / Melt
            double additiveFlatBonus,      // >0 for Aggravate / Spread
            double transformativeDamage,   // >0 for Overloaded / Swirl / EC / Bloom / etc.
            float crystallizeShieldHp,     // >0 for Crystallize
            boolean spawnsDendroCore,
            boolean appliesFreeze,
            boolean appliesSuperconduct
    ) {}

    public record ApplicationResult(
            boolean auraApplied,
            List<ReactionOutcome> reactions
    ) {
        public double totalAmplifyingMultiplier() {
            double mult = 1.0;
            for (ReactionOutcome r : reactions) {
                if (r.type().category() == ReactionType.Category.AMPLIFYING) {
                    mult *= r.amplifyingMultiplier();
                }
            }
            return mult;
        }

        public double totalAdditiveBonus() {
            double bonus = 0.0;
            for (ReactionOutcome r : reactions) {
                if (r.type().category() == ReactionType.Category.ADDITIVE) {
                    bonus += r.additiveFlatBonus();
                }
            }
            return bonus;
        }
    }

    /**
     * Authentic Genshin Transformative Level Multiplier curve (17.17 at Lv.1 -> 1446.85 at Lv.90 = 84x growth!),
     * normalized directly to vanilla-Minecraft endgame balance (Lv.90 = 1.65 -> ~20 Bloom, ~30 Hyperbloom, ~45 Lunar-Bloom CRIT):
     * Lv.1 = 1.2% (0.020), Lv.20 = 6.7% (0.110), Lv.40 = 19.0% (0.313), Lv.50 = 28.6% (0.472),
     * Lv.70 = 56.9% (0.939), Lv.80 = 76.4% (1.261), Lv.90 = 100% (1.650)!
     */
    public static double levelMultiplier(int characterLevel) {
        int lv = Math.max(1, Math.min(90, characterLevel));
        double t = (lv - 1) / 89.0;
        double genshinNorm = 0.012 + 0.16 * t + 0.35 * t * t + 0.478 * t * t * t;
        return 1.65 * genshinNorm;
    }

    /** Authentic Genshin EM bonus for Amplifying reactions (Vaporize, Melt). */
    public static double amplifyingEmBonus(double em) {
        double safeEm = Math.max(0.0, em);
        return (2.78 * safeEm) / (safeEm + 1400.0);
    }

    /** Authentic Genshin EM bonus for Transformative reactions. */
    public static double transformativeEmBonus(double em) {
        double safeEm = Math.max(0.0, em);
        return (16.0 * safeEm) / (safeEm + 2000.0);
    }

    /** Authentic Genshin EM bonus for Additive reactions (Aggravate, Spread). */
    public static double additiveEmBonus(double em) {
        double safeEm = Math.max(0.0, em);
        return (5.0 * safeEm) / (safeEm + 1200.0);
    }

    /** Authentic Genshin EM bonus for Crystallize shield HP. */
    public static double crystallizeEmBonus(double em) {
        double safeEm = Math.max(0.0, em);
        return (4.44 * safeEm) / (safeEm + 1400.0);
    }

    public static double computeTransformativeDamage(ReactionType type, int attackerLevel, double attackerEm, double reactionDmgBonus) {
        return levelMultiplier(attackerLevel)
                * type.reactionCoefficient()
                * (1.0 + transformativeEmBonus(attackerEm) + reactionDmgBonus);
    }

    public static double computeAdditiveBonus(ReactionType type, int attackerLevel, double attackerEm, double reactionDmgBonus) {
        // Additive bonuses feed into StatCalculator.calculateDamage() BEFORE vanilla compression,
        // so scale by 2.0x to keep Aggravate/Spread competitive with Vaporize/Melt!
        return (levelMultiplier(attackerLevel) * 2.0)
                * type.reactionCoefficient()
                * (1.0 + additiveEmBonus(attackerEm) + reactionDmgBonus);
    }

    public static float computeCrystallizeShield(int attackerLevel, double attackerEm) {
        return (float) ((1.8 + levelMultiplier(attackerLevel) * 4.2) * (1.0 + crystallizeEmBonus(attackerEm)));
    }

    /**
     * Exact duration (ticks) of Freeze for a given minimum gauge:
     * Freeze applies `2.0 * minGauge` (capped at 4.0) decaying at `0.45 / s` (`0.0225 / tick`),
     * quartered on players.
     */
    public static int computeFreezeDurationTicks(float minGauge, boolean targetIsPlayer) {
        float raw = 2.0f * Math.max(0.2f, minGauge);
        float scaled = targetIsPlayer ? raw * AuraState.PLAYER_FREEZE_DURATION_MULTIPLIER : raw;
        float cap = targetIsPlayer ? (4.0f * AuraState.PLAYER_FREEZE_DURATION_MULTIPLIER) : 4.0f;
        float clamped = Math.min(cap, Math.max(0.1f, scaled));
        return Math.max(10, Math.round((clamped / 0.45f) * 20.0f));
    }

    public static final int BURNING_DURATION_TICKS = 80;
    public static final int CORRUPT_SCORCH_DURATION_TICKS = BURNING_DURATION_TICKS * 3; // 240 ticks (12s) = 3x Burning!
    public static final int WITHER_DURATION_TICKS = BURNING_DURATION_TICKS * 2;         // 160 ticks (8s)  = 2x Burning!
    /** Doubled per-tick damage multipliers paired with halved tick frequencies (same DPS, half the server tick lag!). */
    public static final double WITHER_TICK_BURNING_MULT = 1.0;        // 1.0x Burning every 10 ticks (was 0.5x every 5 ticks)
    public static final double CORRUPT_SCORCH_BURNING_MULT = 2.0;     // 2.0x Burning every 20 ticks (was 1.0x every 10 ticks)

    /** Geo + Dendro Root slow duration is EXACTLY double Freeze duration! */
    public static int computeRootDurationTicks(float minGauge, boolean targetIsPlayer) {
        return computeFreezeDurationTicks(minGauge, targetIsPlayer) * 2;
    }

    /**
     * Photo + Hydro (Dispersion) exact left-to-right element assignment for 1..6 targets:
     * 1 -> Pyro
     * 2 -> Pyro, Electro
     * 3 -> Pyro, Dendro, Electro
     * 4 -> Pyro, Dendro, Anemo, Electro
     * 5 -> Pyro, Geo, Dendro, Anemo, Electro
     * 6 -> Pyro, Geo, Dendro, Anemo, Cryo, Electro
     */
    public static List<Element> dispersionElementsForCount(int targetCount) {
        int n = Math.max(0, Math.min(6, targetCount));
        return switch (n) {
            case 0 -> List.of();
            case 1 -> List.of(Element.PYRO);
            case 2 -> List.of(Element.PYRO, Element.ELECTRO);
            case 3 -> List.of(Element.PYRO, Element.DENDRO, Element.ELECTRO);
            case 4 -> List.of(Element.PYRO, Element.DENDRO, Element.ANEMO, Element.ELECTRO);
            case 5 -> List.of(Element.PYRO, Element.GEO, Element.DENDRO, Element.ANEMO, Element.ELECTRO);
            default -> List.of(Element.PYRO, Element.GEO, Element.DENDRO, Element.ANEMO, Element.CRYO, Element.ELECTRO);
        };
    }

    /** Photo + Electro (Ultraviolet): +30% + 0.03% * EM elemental DMG taken for 12s. */
    public static double computeUltravioletBonus(double em) {
        return 0.30 + 0.0003 * Math.max(0.0, em);
    }

    /** Photo + Cryo (Luminescence): 4 + 0.002 * EM seconds. */
    public static int computeLuminescenceDurationTicks(double em) {
        return Math.max(20, (int) Math.round((4.0 + 0.002 * Math.max(0.0, em)) * 20.0));
    }

    /** Photo + Abyss (Purify): 4 + 0.01 * EM seconds. */
    public static int computePurifyDurationTicks(double em) {
        return Math.max(20, (int) Math.round((4.0 + 0.01 * Math.max(0.0, em)) * 20.0));
    }

    /** Abyss + Electro (Absorb): 6 + 0.01 * EM seconds. */
    public static int computeAbsorbDurationTicks(double em) {
        return Math.max(20, (int) Math.round((6.0 + 0.01 * Math.max(0.0, em)) * 20.0));
    }

    /** Abyss + Cryo (Disrupt): 3 + 0.01 * EM seconds. */
    public static int computeDisruptDurationTicks(double em) {
        return Math.max(20, (int) Math.round((3.0 + 0.01 * Math.max(0.0, em)) * 20.0));
    }

    /** Abyss + Hydro (Replica): 6 + 0.01 * EM seconds. */
    public static int computeReplicaDurationTicks(double em) {
        return Math.max(20, (int) Math.round((6.0 + 0.01 * Math.max(0.0, em)) * 20.0));
    }

    /** Abyss + Hydro (Replica): deals 15% + 0.02% * EM of original entity's damage. */
    public static double computeReplicaDamageRatio(double em) {
        return 0.15 + 0.0002 * Math.max(0.0, em);
    }

    /** Photo + Bloom (Growth): every 1U Photo increases hit volume by +50% -> radius scales by cbrt(1 + 0.5 * u). */
    public static double computeGrowthRadius(double baseRadius, int growthUnits) {
        return baseRadius * Math.cbrt(1.0 + 0.5 * Math.max(0, growthUnits));
    }

    /** Photo + Bloom (Growth): every 1U Photo increases base Bloom DMG by +50%. */
    public static double computeGrowthDmgMultiplier(int growthUnits) {
        return 1.0 + 0.50 * Math.max(0, growthUnits);
    }

    /**
     * Decay rate (GU/s) per Genshin Gauge Unit rules:
     * 1U -> 0.8U / 9.5s; 2U -> 1.6U / 12s; 4U -> 3.2U / 17s.
     */
    public static float decayRateForGauge(float rawGauge) {
        if (rawGauge >= 3.5f) return 3.2f / 17.0f;
        if (rawGauge >= 1.8f) return 1.6f / 12.0f;
        return 0.8f / 9.5f;
    }

    /**
     * Applies an elemental trigger onto {@code target} following Genshin Gauge Unit Theory.
     */
    public static ApplicationResult applyElement(
            AuraState target,
            Element trigger,
            float gaugeUnits,
            int attackerLevel,
            double attackerEm,
            double reactionDmgBonus,
            boolean isBluntAttack
    ) {
        return applyElement(target, trigger, gaugeUnits, attackerLevel, attackerEm, reactionDmgBonus, isBluntAttack, false);
    }

    /**
     * Applies an elemental trigger onto {@code target} following Genshin Gauge Unit Theory.
     * When {@code targetIsPlayer} is true, Frozen duration is quartered (0.25x).
     */
    public static ApplicationResult applyElement(
            AuraState target,
            Element trigger,
            float gaugeUnits,
            int attackerLevel,
            double attackerEm,
            double reactionDmgBonus,
            boolean isBluntAttack,
            boolean targetIsPlayer
    ) {
        return applyElement(target, trigger, gaugeUnits, attackerLevel, attackerEm,
                reactionDmgBonus, isBluntAttack, targetIsPlayer, false);
    }

    /**
     * Applies an elemental trigger onto {@code target} following Genshin Gauge Unit Theory.
     * When {@code targetIsPlayer} is true, Frozen duration is quartered (0.25x).
     * When {@code suppressReplica} is true (e.g., causer or target is a ReplicaEntity), Abyss+Hydro will not trigger Replica.
     */
    public static ApplicationResult applyElement(
            AuraState target,
            Element trigger,
            float gaugeUnits,
            int attackerLevel,
            double attackerEm,
            double reactionDmgBonus,
            boolean isBluntAttack,
            boolean targetIsPlayer,
            boolean suppressReplica
    ) {
        List<ReactionOutcome> reactions = new ArrayList<>();

        // Shatter check on Frozen target with blunt/Geo/Claymore attacks
        if (target.isFrozen() && (isBluntAttack || trigger == Element.GEO)) {
            target.clearFrozen();
            double shatterDmg = computeTransformativeDamage(ReactionType.SHATTER, attackerLevel, attackerEm, reactionDmgBonus);
            reactions.add(new ReactionOutcome(
                    ReactionType.SHATTER, Element.PHYSICAL, 1.0, 0.0, shatterDmg, 0f, false, false, false));
        }

        if (trigger == Element.PHYSICAL || gaugeUnits <= 0f) {
            return new ApplicationResult(false, reactions);
        }

        boolean reacted = false;

        // 1. ANEMO -> Swirl (Priority: Pyro > Hydro > Electro > Cryo > Abyss!)
        if (trigger == Element.ANEMO) {
            Element[] priority = {Element.PYRO, Element.HYDRO, Element.ELECTRO, Element.CRYO, Element.ABYSS};
            for (Element targetEl : priority) {
                if (target.hasAura(targetEl)) {
                    target.consumeAura(targetEl, 0.5f * gaugeUnits);
                    double dmg = computeTransformativeDamage(ReactionType.SWIRL, attackerLevel, attackerEm, reactionDmgBonus);
                    reactions.add(new ReactionOutcome(
                            ReactionType.SWIRL, targetEl, 1.0, 0.0, dmg, 0f, false, false, false));
                    reacted = true;
                }
            }
            if (!reacted && target.isFrozen()) {
                target.clearFrozen();
                double dmg = computeTransformativeDamage(ReactionType.SWIRL, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.SWIRL, Element.CRYO, 1.0, 0.0, dmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.GEO)) {
                // Sandstorm (Anemo -> innate Geo entity / Geo-Infused Dummy)
                target.consumeAura(Element.GEO, 0.5f * gaugeUnits);
                double dmg = computeTransformativeDamage(ReactionType.SANDSTORM, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.SANDSTORM, Element.GEO, 1.0, 0.0, dmg, 0f, false, false, false));
                reacted = true;
            }
            return new ApplicationResult(false, reactions);
        }

        // 2. GEO -> Crystallize (on Pyro/Hydro/Electro/Cryo/Abyss!) OR Root (on Dendro/Quicken!) OR Sandstorm (on innate Anemo!)
        if (trigger == Element.GEO) {
            if (target.hasAura(Element.ANEMO)) {
                target.consumeAura(Element.ANEMO, 0.5f * gaugeUnits);
                double dmg = computeTransformativeDamage(ReactionType.SANDSTORM, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.SANDSTORM, Element.GEO, 1.0, 0.0, dmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.DENDRO) || target.isQuickened()) {
                float existingDendro = target.hasAura(Element.DENDRO) ? target.getGauge(Element.DENDRO) : target.getQuickenGauge();
                float minGauge = Math.min(existingDendro, gaugeUnits);
                if (target.hasAura(Element.DENDRO)) {
                    target.consumeAura(Element.DENDRO, 0.5f * gaugeUnits);
                } else {
                    target.consumeQuicken(0.5f * gaugeUnits);
                }
                int rootDuration = computeRootDurationTicks(minGauge, targetIsPlayer);
                target.applyRoot(rootDuration);
                double rootDmg = 0.5 * computeTransformativeDamage(ReactionType.BURNING, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.ROOT, Element.GEO, 1.0, 0.0, rootDmg, 0f, false, false, false));
                reacted = true;
                return new ApplicationResult(false, reactions);
            }
            Element[] priority = {Element.PYRO, Element.HYDRO, Element.ELECTRO, Element.CRYO, Element.ABYSS};
            for (Element targetEl : priority) {
                if (target.hasAura(targetEl)) {
                    target.consumeAura(targetEl, 0.5f * gaugeUnits);
                    float shield = computeCrystallizeShield(attackerLevel, attackerEm);
                    reactions.add(new ReactionOutcome(
                            ReactionType.CRYSTALLIZE, targetEl, 1.0, 0.0, 0.0, shield, false, false, false));
                    reacted = true;
                    break;
                }
            }
            return new ApplicationResult(false, reactions);
        }

        // 3. PYRO trigger
        if (trigger == Element.PYRO) {
            if (target.hasAura(Element.HYDRO)) {
                // Reverse Vaporize (1.5x, consumes 0.5x gauge)
                target.consumeAura(Element.HYDRO, 0.5f * gaugeUnits);
                double mult = 1.5 * (1.0 + amplifyingEmBonus(attackerEm) + reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.VAPORIZE, Element.PYRO, mult, 0.0, 0.0, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.CRYO) || target.isFrozen()) {
                // Forward Melt (2.0x, consumes 2.0x gauge)
                target.consumeAura(Element.CRYO, 2.0f * gaugeUnits);
                if (target.isFrozen()) target.clearFrozen();
                double mult = 2.0 * (1.0 + amplifyingEmBonus(attackerEm) + reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.MELT, Element.PYRO, mult, 0.0, 0.0, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.ELECTRO)) {
                // Overloaded
                target.consumeAura(Element.ELECTRO, 1.0f * gaugeUnits);
                double dmg = computeTransformativeDamage(ReactionType.OVERLOADED, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.OVERLOADED, Element.PYRO, 1.0, 0.0, dmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.DENDRO) || target.isQuickened()) {
                // Burning
                if (target.isQuickened()) {
                    target.setAura(Element.DENDRO, Math.max(target.getGauge(Element.DENDRO), target.getQuickenGauge()), decayRateForGauge(1f));
                    target.consumeQuicken(1.0f * gaugeUnits);
                }
                target.startBurning(BURNING_DURATION_TICKS, attackerLevel, attackerEm);
                double dmg = computeTransformativeDamage(ReactionType.BURNING, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.BURNING, Element.PYRO, 1.0, 0.0, dmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.ABYSS)) {
                // Corrupt (Abyss + Pyro -> static purple scorch circle, 3x Burning duration, 2x Burning DMG every 20 ticks!)
                target.consumeAura(Element.ABYSS, 1.0f * gaugeUnits);
                double dmg = CORRUPT_SCORCH_BURNING_MULT * computeTransformativeDamage(ReactionType.BURNING, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.CORRUPT, Element.PYRO, 1.0, 0.0, dmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.PHOTO)) {
                // Reverse Infrared (Pyro -> innate Photo enemy / Photo-Infused Dummy)
                target.consumeAura(Element.PHOTO, 1.0f * gaugeUnits);
                double irDmg = 3.0 * computeTransformativeDamage(ReactionType.BURNING, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.INFRARED, Element.PYRO, 1.0, 0.0, irDmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.ANEMO)) {
                target.consumeAura(Element.ANEMO, 0.5f * gaugeUnits);
                double dmg = computeTransformativeDamage(ReactionType.SWIRL, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.SWIRL, Element.PYRO, 1.0, 0.0, dmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.GEO)) {
                target.consumeAura(Element.GEO, 0.5f * gaugeUnits);
                float shield = computeCrystallizeShield(attackerLevel, attackerEm);
                reactions.add(new ReactionOutcome(
                        ReactionType.CRYSTALLIZE, Element.PYRO, 1.0, 0.0, 0.0, shield, false, false, false));
                reacted = true;
            }
        }

        // 4. HYDRO trigger
        else if (trigger == Element.HYDRO) {
            if (target.hasAura(Element.PYRO)) {
                // Forward Vaporize (2.0x, consumes 2.0x gauge)
                target.consumeAura(Element.PYRO, 2.0f * gaugeUnits);
                double mult = 2.0 * (1.0 + amplifyingEmBonus(attackerEm) + reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.VAPORIZE, Element.HYDRO, mult, 0.0, 0.0, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.CRYO)) {
                // Frozen (quartered duration on players!)
                float minGauge = Math.min(target.getGauge(Element.CRYO), gaugeUnits);
                target.consumeAura(Element.CRYO, 1.0f * gaugeUnits);
                target.applyFrozen(2.0f * minGauge, targetIsPlayer);
                reactions.add(new ReactionOutcome(
                        ReactionType.FROZEN, Element.CRYO, 1.0, 0.0, 0.0, 0f, false, true, false));
                reacted = true;
            }
            if (target.hasAura(Element.ELECTRO)) {
                // Electro-Charged (coexists!)
                target.setAura(Element.HYDRO, 0.8f * gaugeUnits, decayRateForGauge(gaugeUnits));
                target.setElectroChargedSource(attackerLevel, attackerEm);
                double dmg = computeTransformativeDamage(ReactionType.ELECTRO_CHARGED, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.ELECTRO_CHARGED, Element.ELECTRO, 1.0, 0.0, dmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.DENDRO) || target.isQuickened()) {
                // Bloom (Hydro on Dendro consumes 0.5x gauge)
                if (target.hasAura(Element.DENDRO)) {
                    target.consumeAura(Element.DENDRO, 0.5f * gaugeUnits);
                } else {
                    target.consumeQuicken(0.5f * gaugeUnits);
                }
                reactions.add(new ReactionOutcome(
                        ReactionType.BLOOM, Element.DENDRO, 1.0, 0.0, 0.0, 0f, true, false, false));
                reacted = true;
            }
            if (!suppressReplica && target.hasAura(Element.ABYSS)) {
                // Replica (Abyss + Hydro -> purple Hydro-elemental clone!)
                target.consumeAura(Element.ABYSS, 1.0f * gaugeUnits);
                reactions.add(new ReactionOutcome(
                        ReactionType.REPLICA, Element.HYDRO, 1.0, 0.0, 0.0, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.PHOTO)) {
                // Reverse Dispersion (Hydro -> innate Photo enemy / Photo-Infused Dummy)
                target.clearAura(Element.PHOTO);
                double swirlDmg = computeTransformativeDamage(ReactionType.SWIRL, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.DISPERSION, Element.PHOTO, 1.0, 0.0, swirlDmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.ANEMO)) {
                target.consumeAura(Element.ANEMO, 0.5f * gaugeUnits);
                double dmg = computeTransformativeDamage(ReactionType.SWIRL, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.SWIRL, Element.HYDRO, 1.0, 0.0, dmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.GEO)) {
                target.consumeAura(Element.GEO, 0.5f * gaugeUnits);
                float shield = computeCrystallizeShield(attackerLevel, attackerEm);
                reactions.add(new ReactionOutcome(
                        ReactionType.CRYSTALLIZE, Element.HYDRO, 1.0, 0.0, 0.0, shield, false, false, false));
                reacted = true;
            }
        }

        // 5. CRYO trigger
        else if (trigger == Element.CRYO) {
            if (target.hasAura(Element.PYRO)) {
                // Reverse Melt (1.5x, consumes 0.5x gauge)
                target.consumeAura(Element.PYRO, 0.5f * gaugeUnits);
                double mult = 1.5 * (1.0 + amplifyingEmBonus(attackerEm) + reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.MELT, Element.CRYO, mult, 0.0, 0.0, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.HYDRO)) {
                // Frozen (quartered duration on players!)
                float minGauge = Math.min(target.getGauge(Element.HYDRO), gaugeUnits);
                target.consumeAura(Element.HYDRO, 1.0f * gaugeUnits);
                target.applyFrozen(2.0f * minGauge, targetIsPlayer);
                reactions.add(new ReactionOutcome(
                        ReactionType.FROZEN, Element.CRYO, 1.0, 0.0, 0.0, 0f, false, true, false));
                reacted = true;
            }
            if (target.hasAura(Element.ELECTRO)) {
                // Superconduct
                target.consumeAura(Element.ELECTRO, 1.0f * gaugeUnits);
                target.applySuperconduct(240);
                double dmg = computeTransformativeDamage(ReactionType.SUPERCONDUCT, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.SUPERCONDUCT, Element.CRYO, 1.0, 0.0, dmg, 0f, false, false, true));
                reacted = true;
            }
            if (target.hasAura(Element.DENDRO) || target.isQuickened()) {
                // Rimegrass — Rimeline (Cryo applied onto Dendro -> spawns 10s Rimeline Sporefield!)
                if (target.hasAura(Element.DENDRO)) {
                    target.consumeAura(Element.DENDRO, 1.0f * gaugeUnits);
                } else {
                    target.consumeQuicken(1.0f * gaugeUnits);
                }
                double dmg = computeTransformativeDamage(ReactionType.RIMELINE, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.RIMELINE, Element.CRYO, 1.0, 0.0, dmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.ABYSS)) {
                // Disrupt (Abyss + Cryo -> +60% DMG taken, CC-immune, +100% DMG dealt converted to Cryo for 3 + 0.01 EM s!)
                target.consumeAura(Element.ABYSS, 1.0f * gaugeUnits);
                target.applyDisrupt(computeDisruptDurationTicks(attackerEm));
                reactions.add(new ReactionOutcome(
                        ReactionType.DISRUPT, Element.CRYO, 1.0, 0.0, 0.0, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.PHOTO)) {
                // Reverse Luminescence (Cryo -> innate Photo enemy / Photo-Infused Dummy)
                target.consumeAura(Element.PHOTO, 1.0f * gaugeUnits);
                target.applyLuminescence(computeLuminescenceDurationTicks(attackerEm));
                reactions.add(new ReactionOutcome(
                        ReactionType.LUMINESCENCE, Element.CRYO, 1.0, 0.0, 0.0, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.ANEMO)) {
                target.consumeAura(Element.ANEMO, 0.5f * gaugeUnits);
                double dmg = computeTransformativeDamage(ReactionType.SWIRL, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.SWIRL, Element.CRYO, 1.0, 0.0, dmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.GEO)) {
                target.consumeAura(Element.GEO, 0.5f * gaugeUnits);
                float shield = computeCrystallizeShield(attackerLevel, attackerEm);
                reactions.add(new ReactionOutcome(
                        ReactionType.CRYSTALLIZE, Element.CRYO, 1.0, 0.0, 0.0, shield, false, false, false));
                reacted = true;
            }
        }

        // 6. ELECTRO trigger
        else if (trigger == Element.ELECTRO) {
            if (target.hasAura(Element.PYRO)) {
                // Overloaded
                target.consumeAura(Element.PYRO, 1.0f * gaugeUnits);
                double dmg = computeTransformativeDamage(ReactionType.OVERLOADED, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.OVERLOADED, Element.PYRO, 1.0, 0.0, dmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.HYDRO)) {
                // Electro-Charged (coexists!)
                target.setAura(Element.ELECTRO, 0.8f * gaugeUnits, decayRateForGauge(gaugeUnits));
                target.setElectroChargedSource(attackerLevel, attackerEm);
                double dmg = computeTransformativeDamage(ReactionType.ELECTRO_CHARGED, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.ELECTRO_CHARGED, Element.ELECTRO, 1.0, 0.0, dmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.CRYO) || target.isFrozen()) {
                // Superconduct
                target.consumeAura(Element.CRYO, 1.0f * gaugeUnits);
                target.applySuperconduct(240);
                double dmg = computeTransformativeDamage(ReactionType.SUPERCONDUCT, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.SUPERCONDUCT, Element.CRYO, 1.0, 0.0, dmg, 0f, false, false, true));
                reacted = true;
            }
            if (target.isQuickened()) {
                // Aggravate (does NOT consume Quicken!)
                double bonus = computeAdditiveBonus(ReactionType.AGGRAVATE, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.AGGRAVATE, Element.ELECTRO, 1.0, bonus, 0.0, 0f, false, false, false));
                target.setAura(Element.ELECTRO, 0.8f * gaugeUnits, decayRateForGauge(gaugeUnits));
                reacted = true;
            } else if (target.hasAura(Element.DENDRO)) {
                // Quicken!
                float qGauge = Math.min(target.getGauge(Element.DENDRO), gaugeUnits);
                target.consumeAura(Element.DENDRO, 1.0f * gaugeUnits);
                target.applyQuicken(Math.max(0.8f, qGauge));
                reactions.add(new ReactionOutcome(
                        ReactionType.QUICKEN, Element.DENDRO, 1.0, 0.0, 0.0, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.PHOTO)) {
                // Reverse Ultraviolet (Electro -> innate Photo enemy / Photo-Infused Dummy)
                target.consumeAura(Element.PHOTO, 1.0f * gaugeUnits);
                target.applyUltraviolet(240, computeUltravioletBonus(attackerEm));
                double uvDmg = computeTransformativeDamage(ReactionType.SUPERCONDUCT, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.ULTRAVIOLET, Element.ELECTRO, 1.0, 0.0, uvDmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.ANEMO)) {
                target.consumeAura(Element.ANEMO, 0.5f * gaugeUnits);
                double dmg = computeTransformativeDamage(ReactionType.SWIRL, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.SWIRL, Element.ELECTRO, 1.0, 0.0, dmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.GEO)) {
                target.consumeAura(Element.GEO, 0.5f * gaugeUnits);
                float shield = computeCrystallizeShield(attackerLevel, attackerEm);
                reactions.add(new ReactionOutcome(
                        ReactionType.CRYSTALLIZE, Element.ELECTRO, 1.0, 0.0, 0.0, shield, false, false, false));
                reacted = true;
            }
        }

        // 7. DENDRO trigger
        else if (trigger == Element.DENDRO) {
            if (target.hasAura(Element.PYRO)) {
                // Burning
                target.setAura(Element.DENDRO, 0.8f * gaugeUnits, decayRateForGauge(gaugeUnits));
                target.startBurning(80, attackerLevel, attackerEm);
                double dmg = computeTransformativeDamage(ReactionType.BURNING, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.BURNING, Element.PYRO, 1.0, 0.0, dmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.HYDRO)) {
                // Bloom (Dendro on Hydro consumes 2.0x gauge)
                target.consumeAura(Element.HYDRO, 2.0f * gaugeUnits);
                reactions.add(new ReactionOutcome(
                        ReactionType.BLOOM, Element.DENDRO, 1.0, 0.0, 0.0, 0f, true, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.CRYO) || target.isFrozen()) {
                // Rimegrass — Rimequod (Dendro applied onto Cryo -> 6s Thornveil snare + Cryo/Dendro/Electro vulnerability + bloom!)
                target.consumeAura(Element.CRYO, 1.0f * gaugeUnits);
                double dmg = computeTransformativeDamage(ReactionType.RIMEQUOD, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.RIMEQUOD, Element.DENDRO, 1.0, 0.0, dmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.isQuickened()) {
                // Spread (does NOT consume Quicken!)
                double bonus = computeAdditiveBonus(ReactionType.SPREAD, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.SPREAD, Element.DENDRO, 1.0, bonus, 0.0, 0f, false, false, false));
                target.setAura(Element.DENDRO, 0.8f * gaugeUnits, decayRateForGauge(gaugeUnits));
                reacted = true;
            } else if (target.hasAura(Element.ELECTRO)) {
                // Quicken!
                float qGauge = Math.min(target.getGauge(Element.ELECTRO), gaugeUnits);
                target.consumeAura(Element.ELECTRO, 1.0f * gaugeUnits);
                target.applyQuicken(Math.max(0.8f, qGauge));
                reactions.add(new ReactionOutcome(
                        ReactionType.QUICKEN, Element.DENDRO, 1.0, 0.0, 0.0, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.ABYSS)) {
                // Wither (Abyss + Dendro -> 1.0x Burning DMG every 10 ticks, 2x duration, infectious, BOTH Abyss & Dendro persist!)
                target.startWither(WITHER_DURATION_TICKS, attackerLevel, attackerEm, null);
                double dmg = WITHER_TICK_BURNING_MULT * computeTransformativeDamage(ReactionType.BURNING, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.WITHER, Element.ABYSS, 1.0, 0.0, dmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.PHOTO)) {
                // Reverse Photosynthesis (Dendro -> innate Photo enemy / Photo-Infused Dummy)
                target.consumeAura(Element.PHOTO, 0.5f * gaugeUnits);
                reactions.add(new ReactionOutcome(
                        ReactionType.PHOTOSYNTHESIS, Element.DENDRO, 1.0, 0.0, 0.0, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.GEO)) {
                // Reverse Root (Dendro -> innate Geo enemy / Geo-Infused Dummy)
                float minGauge = Math.min(target.getGauge(Element.GEO), gaugeUnits);
                target.consumeAura(Element.GEO, 0.5f * gaugeUnits);
                target.applyRoot(computeRootDurationTicks(minGauge, targetIsPlayer));
                double rootDmg = 0.5 * computeTransformativeDamage(ReactionType.BURNING, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.ROOT, Element.GEO, 1.0, 0.0, rootDmg, 0f, false, false, false));
                reacted = true;
            }
        }

        // 8. PHOTO trigger (never lingers as aura on normal targets; interacts with ALL coexisting elements even alongside Abyss Purify!)
        else if (trigger == Element.PHOTO) {
            if (target.hasAura(Element.ABYSS)) {
                // Purify (Photo -> Abyss): removes Abyss aura, 1.5x Photo DMG (including triggering hit!) for 4 + 0.01*EM s,
                // AND continues checking any coexisting elements on target!
                target.clearAura(Element.ABYSS);
                target.applyPurifyPhoto(computePurifyDurationTicks(attackerEm));
                reactions.add(new ReactionOutcome(
                        ReactionType.PURIFY, Element.PHOTO, 1.5, 0.0, 0.0, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.HYDRO)) {
                // Dispersion: clears Hydro aura, disperses Pyro/Geo/Dendro/Anemo/Cryo/Electro to up to 6 nearby targets left-to-right!
                target.clearAura(Element.HYDRO);
                double swirlDmg = computeTransformativeDamage(ReactionType.SWIRL, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.DISPERSION, Element.PHOTO, 1.0, 0.0, swirlDmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.PYRO)) {
                // Infrared: next 3 elemental DMG instances apply +1U Pyro after 1s delay & deal 3x Burning AoE DMG!
                target.consumeAura(Element.PYRO, 1.0f * gaugeUnits);
                double irDmg = 3.0 * computeTransformativeDamage(ReactionType.BURNING, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.INFRARED, Element.PYRO, 1.0, 0.0, irDmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.ELECTRO)) {
                // Ultraviolet: Superconduct-equal DMG + 12s UV glow & +(30% + 0.03% EM) elemental DMG taken!
                target.consumeAura(Element.ELECTRO, 1.0f * gaugeUnits);
                target.applyUltraviolet(240, computeUltravioletBonus(attackerEm));
                double uvDmg = computeTransformativeDamage(ReactionType.SUPERCONDUCT, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.ULTRAVIOLET, Element.ELECTRO, 1.0, 0.0, uvDmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.DENDRO) || target.isQuickened()) {
                // Photosynthesis: 12s, every 3s deals 10% taken DMG as Dendro + applies 1U Dendro!
                if (target.hasAura(Element.DENDRO)) {
                    target.consumeAura(Element.DENDRO, 0.5f * gaugeUnits);
                } else {
                    target.consumeQuicken(0.5f * gaugeUnits);
                }
                reactions.add(new ReactionOutcome(
                        ReactionType.PHOTOSYNTHESIS, Element.DENDRO, 1.0, 0.0, 0.0, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.CRYO) || target.isFrozen()) {
                // Luminescence: light-blue transparent for 4 + 0.002*EM s, cannot deal or take DMG, still acts!
                target.consumeAura(Element.CRYO, 1.0f * gaugeUnits);
                if (target.isFrozen()) target.clearFrozen();
                target.applyLuminescence(computeLuminescenceDurationTicks(attackerEm));
                reactions.add(new ReactionOutcome(
                        ReactionType.LUMINESCENCE, Element.CRYO, 1.0, 0.0, 0.0, 0f, false, false, false));
                reacted = true;
            }
            return new ApplicationResult(false, reactions);
        }

        // 9. ABYSS trigger (persists as aura; Electro coexists for Absorb pair chaining; reverse Purify on innate Photo mobs!)
        else if (trigger == Element.ABYSS) {
            if (target.hasAura(Element.PHOTO)) {
                // Reverse Purify (Abyss -> Photo-elemental enemy): removes Photo aura & applies 1.5x Abyss DMG taken!
                target.clearAura(Element.PHOTO);
                target.applyPurifyAbyss(computePurifyDurationTicks(attackerEm));
                reactions.add(new ReactionOutcome(
                        ReactionType.PURIFY, Element.ABYSS, 1.5, 0.0, 0.0, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.PYRO)) {
                target.consumeAura(Element.PYRO, 1.0f * gaugeUnits);
                double dmg = CORRUPT_SCORCH_BURNING_MULT * computeTransformativeDamage(ReactionType.BURNING, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.CORRUPT, Element.PYRO, 1.0, 0.0, dmg, 0f, false, false, false));
                reacted = true;
            }
            if (!suppressReplica && target.hasAura(Element.HYDRO)) {
                target.consumeAura(Element.HYDRO, 1.0f * gaugeUnits);
                reactions.add(new ReactionOutcome(
                        ReactionType.REPLICA, Element.HYDRO, 1.0, 0.0, 0.0, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.CRYO) || target.isFrozen()) {
                target.consumeAura(Element.CRYO, 1.0f * gaugeUnits);
                if (target.isFrozen()) target.clearFrozen();
                target.applyDisrupt(computeDisruptDurationTicks(attackerEm));
                reactions.add(new ReactionOutcome(
                        ReactionType.DISRUPT, Element.CRYO, 1.0, 0.0, 0.0, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.DENDRO) || target.isQuickened()) {
                if (target.isQuickened()) {
                    target.setAura(Element.DENDRO, Math.max(target.getGauge(Element.DENDRO), target.getQuickenGauge()), decayRateForGauge(1f));
                    target.consumeQuicken(0.5f * gaugeUnits);
                }
                target.startWither(WITHER_DURATION_TICKS, attackerLevel, attackerEm, null);
                double dmg = WITHER_TICK_BURNING_MULT * computeTransformativeDamage(ReactionType.BURNING, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.WITHER, Element.ABYSS, 1.0, 0.0, dmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.ANEMO)) {
                target.consumeAura(Element.ANEMO, 0.5f * gaugeUnits);
                double dmg = computeTransformativeDamage(ReactionType.SWIRL, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.SWIRL, Element.ABYSS, 1.0, 0.0, dmg, 0f, false, false, false));
                reacted = true;
            }
            if (target.hasAura(Element.GEO)) {
                target.consumeAura(Element.GEO, 0.5f * gaugeUnits);
                float shield = computeCrystallizeShield(attackerLevel, attackerEm);
                reactions.add(new ReactionOutcome(
                        ReactionType.CRYSTALLIZE, Element.ABYSS, 1.0, 0.0, 0.0, shield, false, false, false));
                reacted = true;
            }
            // Note: Electro does NOT react on a single target — Abyss applies and coexists so Absorb pairs can form!
        }

        // If no reaction occurred, apply aura with 0.8x Aura Tax
        boolean applied = false;
        if (!reacted && trigger.canPersistAsAura()) {
            target.setAura(trigger, 0.8f * gaugeUnits, decayRateForGauge(gaugeUnits));
            applied = true;
        }

        return new ApplicationResult(applied, reactions);
    }
}
