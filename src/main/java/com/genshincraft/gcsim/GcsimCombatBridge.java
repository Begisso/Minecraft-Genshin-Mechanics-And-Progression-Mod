package com.genshincraft.gcsim;

import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ReactionType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Single clean combat bridge combining ALL gcsim subsystems:
 * - {@link GcsimBuffEngine} (timed modifiers, stacks, Nightsoul, Bond of Life, Moonsign/Hexerei)
 * - {@link GcsimArtifactHooks} (all 55 gcsim artifact sets)
 * - {@link GcsimWeaponHooks} (all 60 weapon R1-R5 event-driven passives)
 * - {@link GcsimKitsModern} + {@link GcsimKitsClassic} + {@link GcsimKitsTraveler} (all 117+ character kits!)
 */
public final class GcsimCombatBridge {
    private GcsimCombatBridge() {}

    public static GcsimBuffEngine.AttackKind classifyAttack(String icdKey, boolean isNormal, boolean isBurst) {
        if (isBurst) return GcsimBuffEngine.AttackKind.BURST;
        if (icdKey != null) {
            String low = icdKey.toLowerCase();
            if (low.contains("plunge") || low.contains("driftcloud")) return GcsimBuffEngine.AttackKind.PLUNGE;
            if (low.contains("lunar") || low.contains("moondrift") || low.contains("thundercloud")) return GcsimBuffEngine.AttackKind.LUNAR;
            if (low.contains("_ca") || low.contains("bloom") || low.contains("drill") || low.contains("spin")
                    || low.contains("pump") || low.contains("morph") || low.contains("wreath") || low.contains("prop")
                    || low.contains("kesagiri") || low.contains("vaulting") || low.contains("cleave")) {
                return GcsimBuffEngine.AttackKind.CHARGED;
            }
            if (low.contains("_e") || low.contains("skill") || low.contains("turret") || low.contains("sakura")
                    || low.contains("birgitta") || low.contains("ripple") || low.contains("stride")
                    || low.contains("ring_") || low.contains("stele") || low.contains("paws") || low.contains("salon")) {
                return GcsimBuffEngine.AttackKind.SKILL;
            }
        }
        return isNormal ? GcsimBuffEngine.AttackKind.NORMAL : GcsimBuffEngine.AttackKind.SKILL;
    }

    /** Combines all gcsim hit bonuses (TimedMods + 55 Artifact Sets + 60 Weapons + 117 Character Kits) into one fast roll! */
    public static GcsimBuffEngine.HitBonuses evaluateAllHitBonuses(
            ServerPlayer player,
            PlayerGenshinData data,
            CharacterInstance actor,
            ComputedStats stats,
            LivingEntity target,
            AuraState targetAura,
            Element hitElement,
            GcsimBuffEngine.AttackKind kind
    ) {
        if (data == null || actor == null || stats == null) return GcsimBuffEngine.HitBonuses.NONE;
        boolean isActive = (actor == data.getActiveCharacter());
        boolean hasShield = player != null && GenshinAttachments.getAura(player).hasShield();

        var b0 = data.gcsim.evaluateHit(actor.characterId, isActive, hitElement, kind);
        var b1 = GcsimArtifactHooks.evaluatePerHit(data, actor, stats, target, targetAura, hitElement, kind, isActive, hasShield);
        var b2 = GcsimWeaponHooks.evaluatePerHit(player, data, actor, stats, target, targetAura, hitElement, kind);
        var b3 = GcsimKitsModern.evaluatePerHit(data, actor, stats, target, targetAura, hitElement, kind);
        var b4 = GcsimKitsClassic.evaluatePerHit(data, actor, stats, target, targetAura, hitElement, kind);
        var b5 = GcsimKitsTraveler.evaluatePerHit(data, actor, stats, hitElement, kind);

        return new GcsimBuffEngine.HitBonuses(
                b0.extraDmgBonus() + b1.extraDmgBonus() + b2.extraDmgBonus() + b3.extraDmgBonus() + b4.extraDmgBonus() + b5.extraDmgBonus(),
                b0.extraCritRate() + b1.extraCritRate() + b2.extraCritRate() + b3.extraCritRate() + b4.extraCritRate() + b5.extraCritRate(),
                b0.extraCritDmg() + b1.extraCritDmg() + b2.extraCritDmg() + b3.extraCritDmg() + b4.extraCritDmg() + b5.extraCritDmg(),
                b0.extraFlatDmg() + b1.extraFlatDmg() + b2.extraFlatDmg() + b3.extraFlatDmg() + b4.extraFlatDmg() + b5.extraFlatDmg(),
                Math.min(0.85, b0.extraDefIgnore() + b1.extraDefIgnore() + b2.extraDefIgnore() + b3.extraDefIgnore() + b4.extraDefIgnore() + b5.extraDefIgnore()),
                b0.extraReactionDmg() + b1.extraReactionDmg() + b2.extraReactionDmg() + b3.extraReactionDmg() + b4.extraReactionDmg() + b5.extraReactionDmg(),
                b0.extraLunarDmg() + b1.extraLunarDmg() + b2.extraLunarDmg() + b3.extraLunarDmg() + b4.extraLunarDmg() + b5.extraLunarDmg()
        );
    }

    public static void onSkillCast(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                   CharacterInstance actor, ComputedStats stats, boolean held) {
        GcsimArtifactHooks.onSkillCast(player, data, actor, stats);
        GcsimWeaponHooks.onSkillCast(player, data, actor, stats);
        GcsimKitsModern.onSkillCast(world, player, data, actor, stats, held);
        GcsimKitsClassic.onSkillCast(world, player, data, actor, stats, held);
        GcsimKitsTraveler.onSkillCast(player, data, actor, stats);
    }

    public static void onBurstCast(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                   CharacterInstance actor, ComputedStats stats) {
        GcsimArtifactHooks.onBurstCast(player, data, actor, stats);
        GcsimWeaponHooks.onBurstCast(player, data, actor, stats);
        GcsimKitsModern.onBurstCast(world, player, data, actor, stats);
        GcsimKitsClassic.onBurstCast(world, player, data, actor, stats);
        GcsimKitsTraveler.onBurstCast(data, actor);
    }

    public static void onHitLanded(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                   CharacterInstance actor, ComputedStats stats, LivingEntity target,
                                   AuraState targetAura, Element hitElement, GcsimBuffEngine.AttackKind kind, boolean isCrit) {
        GcsimArtifactHooks.onHitLanded(world, player, data, actor, stats, target, targetAura, hitElement, kind);
        GcsimWeaponHooks.onHitLanded(world, player, data, actor, stats, target, hitElement, kind, isCrit);
        GcsimKitsModern.onHitLanded(world, player, data, actor, stats, target, targetAura, hitElement, kind);
        GcsimKitsClassic.onHitLanded(world, player, data, actor, stats, target, targetAura, hitElement, kind);
        GcsimKitsTraveler.onHitLanded(actor, targetAura, kind);
    }

    public static void onReaction(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                  CharacterInstance actor, ComputedStats stats, AuraState targetAura,
                                  ReactionType reaction, Element triggerEl, Element otherEl, boolean isLunar) {
        onReaction(world, player, data, actor, stats, null, targetAura, reaction, triggerEl, otherEl, isLunar);
    }

    public static void onReaction(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                  CharacterInstance actor, ComputedStats stats, LivingEntity target, AuraState targetAura,
                                  ReactionType reaction, Element triggerEl, Element otherEl, boolean isLunar) {
        GcsimArtifactHooks.onReaction(world, player, data, actor, stats, targetAura, reaction, triggerEl, otherEl, isLunar);
        GcsimWeaponHooks.onReaction(player, data, actor, reaction);
        GcsimKitsModern.onReaction(world, player, data, actor, targetAura, reaction, triggerEl);
        GcsimKitsClassic.onReaction(world, player, data, target, reaction, triggerEl);
        GcsimKitsTraveler.onReaction(data, targetAura, reaction, otherEl);
    }

    public static void onCharacterSwap(ServerPlayer player, PlayerGenshinData data, CharacterInstance prev, CharacterInstance next) {
        GcsimArtifactHooks.onCharacterSwap(data, prev, next);
        GcsimWeaponHooks.onCharacterSwap(player, data, prev, next);
        GcsimKitsModern.onCharacterSwap(player, data, prev, next);
    }

    public static void onHeal(ServerPlayer player, PlayerGenshinData data, CharacterInstance target, float healAmount) {
        GcsimArtifactHooks.onPartyHeal(player, data, healAmount);
        GcsimArtifactHooks.onHpChanged(data, target, false);
        GcsimWeaponHooks.onHealed(data, target);
        GcsimWeaponHooks.onHpChanged(data, target);
        GcsimKitsModern.onHeal(player, data, target, healAmount);
    }

    public static void onHpDecreased(PlayerGenshinData data, CharacterInstance ci) {
        GcsimArtifactHooks.onHpChanged(data, ci, true);
        GcsimWeaponHooks.onHpChanged(data, ci);
    }

    public static void onCrystallizePickup(PlayerGenshinData data, Element shardElement) {
        GcsimArtifactHooks.onCrystallizePickup(data, shardElement);
    }

    public static void onEnemyKilled(PlayerGenshinData data) {
        GcsimArtifactHooks.onEnemyKilled(data);
        GcsimKitsClassic.onEnemyKilled(data);
    }

    public static void tickServer(ServerPlayer player, PlayerGenshinData data) {
        GcsimArtifactHooks.tickServerArtifacts(player, data);
        GcsimWeaponHooks.tickServerWeapons(player, data);
    }
}
