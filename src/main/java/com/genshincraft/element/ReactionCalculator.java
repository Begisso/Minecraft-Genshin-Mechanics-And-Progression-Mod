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

        // 1. ANEMO -> Swirl (Priority: Pyro > Hydro > Electro > Cryo, matching Genshin absorption priority)
        if (trigger == Element.ANEMO) {
            Element[] priority = {Element.PYRO, Element.HYDRO, Element.ELECTRO, Element.CRYO};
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
            return new ApplicationResult(false, reactions);
        }

        // 2. GEO -> Crystallize
        if (trigger == Element.GEO) {
            Element[] priority = {Element.PYRO, Element.HYDRO, Element.ELECTRO, Element.CRYO};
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
                target.startBurning(80, attackerLevel, attackerEm);
                double dmg = computeTransformativeDamage(ReactionType.BURNING, attackerLevel, attackerEm, reactionDmgBonus);
                reactions.add(new ReactionOutcome(
                        ReactionType.BURNING, Element.PYRO, 1.0, 0.0, dmg, 0f, false, false, false));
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
            // Note: Cryo and Dendro coexist without reacting (Fridge mechanic!)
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
