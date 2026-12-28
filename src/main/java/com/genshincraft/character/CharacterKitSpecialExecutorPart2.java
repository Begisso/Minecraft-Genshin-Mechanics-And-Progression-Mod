package com.genshincraft.character;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.entity.DendroCoreEntity;
import com.genshincraft.gcsim.GcsimBuffEngine;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import com.genshincraft.sound.GenshinSounds;
import com.genshincraft.world.ElementalConstructAndProjectileManager;
import com.genshincraft.world.ElementalConstructAndProjectileManager.HomingProjectile;
import com.genshincraft.world.ElementalConstructAndProjectileManager.PersistentField;
import com.genshincraft.world.ElementalConstructAndProjectileManager.PickupKind;
import com.genshincraft.world.ElementalConstructAndProjectileManager.ProjectileKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Complete authentic mechanical & visual execution engine for Liyue (Hu Tao, Shenhe, Yelan, Baizhu),
 * Inazuma (Sayu, Sara, Thoma, Gorou, Kuki, Heizou, Kirara, Kazuha, Ayaka, Yoimiya, Raiden, Kokomi, Yae, Ayato, Mizuki),
 * Sumeru (Collei, Dori, Candace, Layla, Sethos, Tighnari, Cyno, Wanderer, Alhaitham, Dehya),
 * Fontaine (Lynette, Freminet, Charlotte, Chevreuse, Lyney, Neuvillette, Furina, Navia, Sigewinne, Emilie, Skirk),
 * Natlan (Kachina, Ororon, Ifa, Mualani, Kinich, Chasca, Mavuika, Varesa),
 * Snezhnaya (Cryo Traveler, Valeriy, Anastasya, Danica, Mitya, Odette, Sandrone, Vesna, Vodyanitsa),
 * and Nod-Krai / Hexerei (Aino, Jahoda, Columbina, Flins, Ineffa, Linnea, Nefer, Dahlia, Durin, Nicole, Zibai)!
 */
public final class CharacterKitSpecialExecutorPart2 {
    private static final Map<UUID, Set<Integer>> YELAN_MARKED_MOBS = new HashMap<>();
    private static final Map<UUID, Integer> SARA_Q_WAVE = new HashMap<>();
    private static final Map<UUID, Vec3> SARA_Q_CENTER = new HashMap<>();
    private static final Map<UUID, Integer> SARA_Q_TIMER = new HashMap<>();
    private static final Map<UUID, Integer> YAE_Q_BOLTS_LEFT = new HashMap<>();
    private static final Map<UUID, Vec3> YAE_Q_CENTER = new HashMap<>();
    private static final Map<UUID, Integer> YAE_Q_TIMER = new HashMap<>();
    private static final Map<UUID, Map<Integer, Long>> MUALANI_SURF_HIT_ICD = new HashMap<>();
    private static final Map<UUID, Set<Integer>> MUALANI_MARKED_MOBS = new HashMap<>();

    public static final int NEUV_BASE_CHARGE_TICKS = 80; // Exact Genshin 4.0s Equitable Judgment charge!
    public static final int NEUV_DROPLET_REDUCTION_TICKS = 20; // Each Sourcewater Droplet shaves 1.0s (3 droplets = instant!)
    public static final int NEUV_BEAM_DURATION_TICKS = 60; // Exact Genshin 3.0s thick Hydro beam!

    private CharacterKitSpecialExecutorPart2() {}

    // ==================== 1. CUSTOM NORMAL & CHARGED ATTACK HOOKS ====================

    public static boolean tryCustomNormalOrCharged(
            ServerLevel world, ServerPlayer player, PlayerGenshinData data,
            CharacterInstance ci, CharacterDef def, ComputedStats stats,
            Element attackElement, double scaling, double mv, double talentFactor,
            boolean charged, List<LivingEntity> targets) {
        String id = ci.characterId;
        LivingEntity primary = targets.isEmpty() ? null : targets.get(0);
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        float yaw = (float) Math.toRadians(-player.getYRot());
        float pitch = (float) Math.toRadians(player.getXRot());

        // Mizuki Dreamdrifter E: CANNOT perform Normal/Charged attacks while floating!
        if ("mizuki".equals(id) && data.mizukiFloatTicks > 0) {
            return true;
        }

        // Mualani on Sharky Surfboard (E):
        // - Basic attack is ONLY allowed when she has built 3/3 Wave Momentum stacks by surfing into enemies!
        // - Unleashes Sharky's Surging Bite (massive HP-scaled Hydro bite), consumes all 3 stacks,
        //   AND launches additional Hydro Shark Missiles striking from above onto the bitten & marked foes!
        if ("mualani".equals(id) && data.mualaniSurfTicks > 0) {
            if (data.mualaniWaveStacks < 3) {
                player.sendOverlayMessage(Component.literal("🏄 Surf into enemies to build Wave Momentum first (" + data.mualaniWaveStacks + "/3)!")
                        .withStyle(s -> s.withColor(Element.HYDRO.rgbColor())));
                GenshinSounds.play(world, player.getX(), player.getY() + 0.6, player.getZ(),
                        SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, SoundSource.PLAYERS, 0.6f, 1.35f);
                return true;
            }
            LivingEntity biteTarget = primary;
            if (biteTarget == null) {
                biteTarget = world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(7.5, 3.8, 7.5),
                        e -> ElementalCombatEngine.canAffectEntity(player, e))
                        .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
            }
            Vec3 bitePos = biteTarget != null ? biteTarget.position() : player.position().add(look.x * 3.8, 0.0, look.z * 3.8);
            Vec3 dashDir = bitePos.subtract(player.position());
            Vec3 flatDash = new Vec3(dashDir.x, 0.0, dashDir.z);
            if (flatDash.lengthSqr() > 0.04) {
                flatDash = flatDash.normalize();
                AbilityExecutor.launchPlayer(player, flatDash.x * 0.88, 0.24, flatDash.z * 0.88);
            }
            // Keep stacks at 3 during the bite roll so GcsimKitsModern adds full 3-stack Wave Momentum bonus!
            data.gcsim.setStacks("mualani_wave", "mualani", 3, 3);
            double biteMv = def.skillMultiplier() * 1.95;
            double skillTf = CharacterDef.talentLevelFactor(ci.effectiveSkillTalent());
            AbilityVfxEngine.playBurstPillar(world, bitePos.x, bitePos.y, bitePos.z, Element.HYDRO, 5.2f, false);
            AbilityVfxEngine.playShockwave(world, bitePos.x, bitePos.y + 0.2, bitePos.z, Element.HYDRO, 5.4f, 0.48f);
            world.sendParticles(ParticleTypes.SPLASH, bitePos.x, bitePos.y + 0.8, bitePos.z, 28, 1.0, 0.6, 1.0, 0.18);
            GenshinSounds.play(world, bitePos.x, bitePos.y + 0.6, bitePos.z, SoundEvents.DOLPHIN_JUMP, SoundSource.PLAYERS, 1.0f, 0.82f);

            List<LivingEntity> bittenMobs = world.getEntitiesOfClass(LivingEntity.class,
                    AABB.ofSize(bitePos.add(0, 0.8, 0), 7.8, 4.2, 7.8),
                    e -> ElementalCombatEngine.canAffectEntity(player, e));
            if (biteTarget != null && !bittenMobs.contains(biteTarget)) {
                bittenMobs = new ArrayList<>(bittenMobs);
                bittenMobs.add(biteTarget);
            }
            for (LivingEntity mob : bittenMobs) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                        stats.maxHp(), biteMv, skillTf, 2.0f, "mualani_sharky_bite", true, true, false, true);
            }

            // Consume 3/3 Wave Momentum stacks!
            data.mualaniWaveStacks = 0;
            data.gcsim.setStacks("mualani_wave", "mualani", 0, 3);

            // Launch additional overhead Hydro Shark Missiles striking from ABOVE onto bitten + marked Prey enemies!
            Set<Integer> markedIds = MUALANI_MARKED_MOBS.remove(player.getUUID());
            List<LivingEntity> missileTargets = new ArrayList<>();
            if (biteTarget != null && biteTarget.isAlive()) {
                missileTargets.add(biteTarget);
            }
            if (markedIds != null) {
                for (int eid : markedIds) {
                    if (missileTargets.size() >= 5) break;
                    var ent = world.getEntity(eid);
                    if (ent instanceof LivingEntity le && le.isAlive()
                            && ElementalCombatEngine.canAffectEntity(player, le)
                            && !missileTargets.contains(le)) {
                        missileTargets.add(le);
                    }
                }
            }
            if (missileTargets.isEmpty() && !bittenMobs.isEmpty()) {
                missileTargets.add(bittenMobs.get(0));
            }
            for (int i = 0; i < missileTargets.size(); i++) {
                LivingEntity mt = missileTargets.get(i);
                HomingProjectile overhead = new HomingProjectile(
                        ProjectileKind.MUALANI_BITE_MISSILE, player.getUUID(), "mualani", Element.HYDRO,
                        mt.getX(), mt.getY() + 6.5, mt.getZ(),
                        0.0, -0.05, 0.0,
                        stats.maxHp(), def.skillMultiplier() * 0.90, skillTf, 1.0f, false, 45);
                overhead.targetEntityId = mt.getId();
                overhead.destX = mt.getX();
                overhead.destY = mt.getY() + 0.5;
                overhead.destZ = mt.getZ();
                overhead.riseTicks = 7 + i * 3; // Crisp overhead pause before diving down!
                ElementalConstructAndProjectileManager.spawnProjectile(world, overhead);
            }
            GenshinNetworking.broadcastPopup(world, bitePos.x, bitePos.y + 2.3, bitePos.z,
                    "🦈 SHARKY'S SURGING BITE! (+" + Math.max(1, missileTargets.size()) + " Overhead Strikes)",
                    Element.HYDRO.argbColor(), true, true);
            CharacterKitSpecialExecutor.onAfterPlayerBasicAttack(world, player, data, ci, stats, bittenMobs, false);
            return true;
        }

        // Vesna Anemo & Stellar Swirl Infusion on NA/CA:
        // Swings crisp Anemo-infused sword arc AND unleashes a secondary Stellar Swirl Cryo/Anemo wave!
        if ("vesna".equals(id) && (ci.infusionTicks > 0 || data.vesnaStellarInfusionTicks > 0)) {
            Vec3 slashPos = player.position().add(look.scale(2.5)).add(0, 1.05, 0);
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SLASH_ARC,
                    slashPos.x, slashPos.y, slashPos.z, yaw, pitch, charged ? 4.8f : 3.8f, 0.34f, Element.ANEMO.rgbColor(), data.normalComboStep);
            if (data.vesnaStellarInfusionTicks > 0) {
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SLASH_ARC,
                        slashPos.x, slashPos.y + 0.12, slashPos.z, yaw + 0.35f, pitch, charged ? 4.4f : 3.4f, 0.36f, 0x9CEEFF, data.normalComboStep + 4);
            }
            GenshinSounds.playCharacterAttack(world, slashPos, id, WeaponType.SWORD, charged, data.normalComboStep);
            double hitR = charged ? 6.0 : 4.8;
            List<LivingEntity> cleave = world.getEntitiesOfClass(LivingEntity.class,
                    AABB.ofSize(slashPos, hitR * 2.0, 4.0, hitR * 2.0), e -> ElementalCombatEngine.canAffectEntity(player, e));
            if (cleave.isEmpty()) cleave = targets;
            for (LivingEntity mob : cleave) {
                // 1. Anemo-infused sword strike
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                        scaling, mv * 0.85, talentFactor, 1.0f, "vesna_anemo_inf_na", true, true, false, false);
                // 2. Stellar Swirl infusion follow-up (applies Cryo-laced Stellar pulse so every infused combo triggers Stellar Swirls!)
                if (data.vesnaStellarInfusionTicks > 0) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, mv * 0.42, talentFactor, 1.0f, "vesna_stellar_inf_na", true, true, false, false);
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, mv * 0.48, talentFactor, 1.0f, "vesna_stellar_swirl_na", true, true, false, false);
                }
            }
            CharacterKitSpecialExecutor.onAfterPlayerBasicAttack(world, player, data, ci, stats, cleave, charged);
            return true;
        }

        // Varka Knight of Boreas Dual-Wield: while infused, EVERY Normal & Charged Attack swings BOTH
        // Anemo AND his party-infused PECH element (Pyro > Hydro > Electro > Cryo) simultaneously!
        if ("varka".equals(id) && ci.infusionTicks > 0) {
            Element dualEl = resolveVarkaDualElement(data);
            Vec3 slashPos = player.position().add(look.scale(2.4)).add(0, 1.05, 0);
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.VARKA_DUAL_SLASH,
                    slashPos.x, slashPos.y, slashPos.z, yaw, 0f, charged ? 5.6f : 4.4f, 0.44f, dualEl.rgbColor(), data.normalComboStep);
            GenshinSounds.playCharacterAttack(world, slashPos, id, WeaponType.CLAYMORE, charged, data.normalComboStep);
            double hitR = charged ? 6.4 : 5.2;
            List<LivingEntity> cleave = world.getEntitiesOfClass(LivingEntity.class,
                    AABB.ofSize(slashPos, hitR * 2.0, 4.2, hitR * 2.0), e -> ElementalCombatEngine.canAffectEntity(player, e));
            if (cleave.isEmpty()) cleave = targets;
            for (LivingEntity mob : cleave) {
                // Blade 1: Anemo Boreas Greatsword!
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                        scaling, mv * 0.72, talentFactor, 1.0f, "varka_anemo_blade", true, charged, false, true);
                // Blade 2: Simultaneously infused PECH Elemental Greatsword!
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, dualEl,
                        scaling, mv * 0.78, talentFactor, 1.0f, "varka_infused_blade", true, charged, false, true);
            }
            CharacterKitSpecialExecutor.onAfterPlayerBasicAttack(world, player, data, ci, stats, cleave, charged);
            return true;
        }

        // Durin Dual-Form E -> NA combo: transitions Durin into Light / Pure Dragon Form and spends full E CD!
        if ("durin".equals(id) && !charged && data.durinFormWindowTicks > 0 && data.durinForm == 0) {
            data.durinForm = 2; // Light / Pure Dragon Form!
            data.durinFormWindowTicks = 280;
            ci.infusionTicks = Math.max(ci.infusionTicks, 200);
            ci.skillCooldownTicks = Math.max(ci.skillCooldownTicks, def.skillCooldownTicks());
            AbilityVfxEngine.playShockwave(world, player.getX(), player.getY() + 0.3, player.getZ(), Element.PYRO, 5.0f, 0.42f);
            GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + 2.2, player.getZ(),
                    "☀ DURIN: LIGHT DRAGON FORM (E→NA)!", 0xFFFFE088, true, true);
        }

        // Kujou Sara shooting her ground Electro Crowfeather Orb detonates it!
        if ("kujou_sara".equals(id) && def.weaponType() == WeaponType.BOW) {
            if (ElementalConstructAndProjectileManager.tryDetonateSaraFeatherOrb(world, player, eye, look, ci, stats)) {
                AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.BOW, Element.ELECTRO, 3, charged, null);
                return true;
            }
        }

        // Hu Tao Charged Attack during Paramita Papilio infusion applies Blood Blossom (crimson flower mark)!
        if ("hu_tao".equals(id) && charged && ci.infusionTicks > 0) {
            for (LivingEntity mob : targets) {
                AuraState a = GenshinAttachments.getAura(mob);
                a.applyHuTaoBloom(160, player.getUUID(), scaling, CharacterDef.talentLevelFactor(ci.effectiveSkillTalent()));
                ElementalCombatEngine.syncEntityAura(world, mob, a);
            }
            return false; // Let standard Polearm drill execute too!
        }

        // Kokomi NA/CA: fires homing translucent aqua water fish projectiles!
        if ("kokomi".equals(id)) {
            int fishCount = charged ? 3 : 1;
            for (int i = 0; i < fishCount; i++) {
                double spread = (i - (fishCount - 1) * 0.5) * 0.45;
                Vec3 right = new Vec3(-look.z, 0, look.x);
                if (right.lengthSqr() < 1e-4) right = new Vec3(1, 0, 0); else right = right.normalize();
                Vec3 sp = eye.add(look.scale(0.85)).add(right.scale(spread)).add(0, -0.1, 0);
                HomingProjectile fish = new HomingProjectile(
                        ProjectileKind.KOKOMI_FISH, player.getUUID(), "kokomi", Element.HYDRO,
                        sp.x, sp.y, sp.z, look.x * 0.85, look.y * 0.85 + 0.04, look.z * 0.85,
                        scaling, charged ? mv * 0.65 : mv, talentFactor, 1.0f, false, 55);
                fish.speed = 0.92;
                if (primary != null) fish.targetEntityId = primary.getId();
                ElementalConstructAndProjectileManager.spawnProjectile(world, fish);
            }
            if (ci.infusionTicks > 0) {
                float heal = (float) Math.max(1.2, stats.maxHp() * 0.055 * (1.0 + stats.healingBonus()));
                PartyManager.healEntireParty(player, heal, false);
            }
            GenshinSounds.playCharacterAttack(world, eye, id, WeaponType.CATALYST, charged, data.normalComboStep);
            CharacterKitSpecialExecutor.onAfterPlayerBasicAttack(world, player, data, ci, stats, targets, charged);
            return true;
        }

        // Wanderer NA/CA: NOT hitscan — throws curving/homing Anemo Wind Blade arcs!
        if ("wanderer".equals(id)) {
            int blades = charged ? 2 : 1;
            for (int i = 0; i < blades; i++) {
                Vec3 sp = eye.add(look.scale(0.95)).add(0, -0.05 + i * 0.15, 0);
                HomingProjectile blade = new HomingProjectile(
                        ProjectileKind.WANDERER_BLADE, player.getUUID(), "wanderer", Element.ANEMO,
                        sp.x, sp.y, sp.z, look.x * 0.98, look.y * 0.98, look.z * 0.98,
                        scaling, charged ? mv * 0.85 : mv, talentFactor, 1.0f, false, 48);
                blade.speed = 1.05;
                if (primary != null) blade.targetEntityId = primary.getId();
                ElementalConstructAndProjectileManager.spawnProjectile(world, blade);
            }
            GenshinSounds.playCharacterAttack(world, eye, id, WeaponType.CATALYST, charged, data.normalComboStep);
            CharacterKitSpecialExecutor.onAfterPlayerBasicAttack(world, player, data, ci, stats, targets, charged);
            return true;
        }

        // Raiden Shogun during Musou Isshin Q Charged Attack: summons rapid intersecting Electro slashes!
        if ("raiden".equals(id) && charged && ci.infusionTicks > 0) {
            Vec3 slashCenter = eye.add(look.scale(3.4)).add(0, -0.25, 0);
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.RAIDEN_Q_SLASHES,
                    slashCenter.x, slashCenter.y, slashCenter.z, yaw, pitch, 4.6f, 0.45f, Element.ELECTRO.rgbColor(), data.normalComboStep);
            GenshinSounds.playCharacterAttack(world, slashCenter, id, WeaponType.SWORD, true, 3);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    AABB.ofSize(slashCenter, 8.2, 4.0, 8.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                for (int h = 0; h < 2; h++) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, mv * 0.72, talentFactor, h == 0 ? 1.0f : 0f, "raiden_q_ca_" + h, h == 0, false, true, false);
                }
            }
            for (int p = 0; p < 4; p++) data.getPartyCharacter(p).addEnergy(2.5f, 1.0);
            CharacterKitSpecialExecutor.onAfterPlayerBasicAttack(world, player, data, ci, stats, targets, true);
            return true;
        }

        // Ayaka Charged Attack: summons several straight crisscrossing Cryo slashes directly on enemy hit area!
        if ("ayaka".equals(id) && charged) {
            Vec3 hitPos = primary != null ? primary.position().add(0, primary.getBbHeight() * 0.55, 0) : eye.add(look.scale(4.2));
            Element el = ci.infusionTicks > 0 ? Element.CRYO : attackElement;
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.AYAKA_CA_SLASHES,
                    hitPos.x, hitPos.y, hitPos.z, yaw, pitch, 3.8f, 0.42f, el.rgbColor(), 0);
            GenshinSounds.playCharacterAttack(world, hitPos, id, WeaponType.SWORD, true, 3);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    AABB.ofSize(hitPos, 6.8, 3.8, 6.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                for (int h = 0; h < 3; h++) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, el,
                            scaling, mv * 0.58, talentFactor, h == 0 ? 1.0f : 0f, "ayaka_ca_" + h, h == 0, true, false, false);
                }
            }
            CharacterKitSpecialExecutor.onAfterPlayerBasicAttack(world, player, data, ci, stats, targets, true);
            return true;
        }

        // Ayato during E (Shunsuiken): BIG sweeping Hydro crescent slash arcs!
        if ("ayato".equals(id) && ci.infusionTicks > 0) {
            Vec3 slashPos = eye.add(look.scale(3.4)).add(0, -0.2, 0);
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.AYATO_HYDRO_SLASH,
                    slashPos.x, slashPos.y, slashPos.z, yaw, pitch, 5.2f, 0.34f, Element.HYDRO.rgbColor(), data.normalComboStep);
            GenshinSounds.playCharacterAttack(world, slashPos, id, WeaponType.SWORD, false, data.normalComboStep);
            double hpBonus = stats.maxHp() * 0.14;
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    AABB.ofSize(slashPos, 8.6, 4.0, 8.6), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                        scaling + hpBonus, mv * 1.25, talentFactor, 1.0f, "ayato_shunsuiken", false, true, false, false);
            }
            CharacterKitSpecialExecutor.onAfterPlayerBasicAttack(world, player, data, ci, stats, targets, false);
            return true;
        }

        // Tighnari Enhanced Wreath Bow Charged Attack: spawns 4 outward-then-homing Dendro Clusterbloom bolts from hit position!
        if ("tighnari".equals(id) && charged) {
            Vec3 hitPos = primary != null ? primary.position().add(0, primary.getBbHeight() * 0.5, 0) : eye.add(look.scale(14.0));
            AbilityVfxEngine.playWeaponAttackVfx(world, player, WeaponType.BOW, Element.DENDRO, 3, true, primary);
            if (primary != null) {
                ElementalCombatEngine.dealElementalHit(world, player, primary, ci, stats, Element.DENDRO,
                        scaling, mv, talentFactor, 1.0f, "tighnari_wreath", true, true, false, false);
            }
            for (int k = 0; k < 4; k++) {
                double ang = (Math.PI * 2.0 * k) / 4.0 + world.getRandom().nextDouble() * 0.4;
                HomingProjectile arrow = new HomingProjectile(
                        ProjectileKind.TIGHNARI_ARROW, player.getUUID(), "tighnari", Element.DENDRO,
                        hitPos.x, hitPos.y + 0.3, hitPos.z,
                        Math.cos(ang) * 0.45, 0.38, Math.sin(ang) * 0.45,
                        scaling, mv * 0.48, talentFactor, 1.0f, false, 60);
                arrow.riseTicks = 6 + k;
                arrow.speed = 0.96;
                ElementalConstructAndProjectileManager.spawnProjectile(world, arrow);
            }
            GenshinNetworking.broadcastPopup(world, hitPos.x, hitPos.y + 1.5, hitPos.z,
                    "✦ 4× CLUSTERBLOOM!", Element.DENDRO.argbColor(), false, true);
            return true;
        }

        // Sandrone while hovering with Maid Robot (positioned right NEXT to her!): long-range Cryo Laser Beams (36 blocks!) + periodic Stellar Superconduct AoE!
        if ("sandrone".equals(id) && data.sandroneMechTicks > 0) {
            double maxRange = 36.0;
            LivingEntity beamTarget = primary;
            if (beamTarget == null) {
                // Wide long-range crosshair lock up to 36 blocks so Sandrone's robot reaches distant targets effortlessly!
                double bestScore = Double.MAX_VALUE;
                for (LivingEntity cand : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(maxRange, 16.0, maxRange),
                        e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    Vec3 to = cand.position().add(0, cand.getBbHeight() * 0.55, 0).subtract(eye);
                    double dist = to.length();
                    if (dist > maxRange || dist < 0.25) continue;
                    double dot = to.normalize().dot(look);
                    if (dot >= 0.86) {
                        double score = dist * (1.25 - dot);
                        if (score < bestScore) {
                            bestScore = score;
                            beamTarget = cand;
                        }
                    }
                }
            }
            Vec3 endPos;
            if (beamTarget != null) {
                endPos = beamTarget.position().add(0, beamTarget.getBbHeight() * 0.55, 0);
            } else {
                BlockHitResult bHit = world.clip(new ClipContext(eye, eye.add(look.scale(maxRange)),
                        ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
                endPos = bHit.getType() == HitResult.Type.BLOCK ? bHit.getLocation() : eye.add(look.scale(maxRange));
            }
            // Fire visually from Sandrone's Maid Automaton hovering right next to her right side!
            Vec3 flatLook = new Vec3(look.x, 0.0, look.z);
            Vec3 flatFwd = flatLook.lengthSqr() > 1e-4 ? flatLook.normalize() : new Vec3(0.0, 0.0, 1.0);
            double rightX = -flatFwd.z;
            double rightZ = flatFwd.x;
            Vec3 startPos = player.position().add(rightX * 1.45 - flatFwd.x * 0.12, 1.85, rightZ * 1.45 - flatFwd.z * 0.12);
            Vec3 diff = endPos.subtract(startPos);
            float lYaw = (float) Math.atan2(-diff.x, diff.z);
            float lPitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SANDRONE_CRYO_LASER,
                    startPos.x, startPos.y, startPos.z, lYaw, lPitch, (float) Math.max(4.0, diff.length()), 0.36f, 0x99EEFF, 0);
            GenshinSounds.play(world, startPos.x, startPos.y, startPos.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.55f, 1.65f);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    AABB.ofSize(endPos, 6.2, 4.6, 6.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                        scaling, mv * 1.25, talentFactor, 1.0f, "sandrone_cryo_laser", true, true, false, false);
                if (data.sandroneLaserStellarCd <= 0) {
                    data.sandroneLaserStellarCd = 36;
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, 0.55, talentFactor, 1.0f, "sandrone_stellar_pulse", true, false, false, false);
                }
            }
            return true;
        }

        // Nefer utilizing Nefer Blooms (Seeds of Deceit): triple Lunar-Bloom DMG strikes, 3 times per E!
        if ("nefer".equals(id) && charged && data.neferStrikeCharges > 0) {
            data.neferStrikeCharges--;
            Vec3 strikePos = primary != null ? primary.position().add(0, 0.6, 0) : eye.add(look.scale(4.5));
            int seedsConsumed = 0;
            for (DendroCoreEntity core : world.getEntitiesOfClass(DendroCoreEntity.class,
                    player.getBoundingBox().inflate(12.0), DendroCoreEntity::isAlive)) {
                if (core.consumeSeedOfDeceit(world, player, ci.level, stats.em(), 0.45)) {
                    seedsConsumed++;
                    if (seedsConsumed >= 3) break;
                }
            }
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BLOOM_STAR_BURST,
                    strikePos.x, strikePos.y, strikePos.z, yaw, 0f, 5.2f, 0.55f, 0x70FFAA, 1);
            GenshinSounds.playCharacterAttack(world, strikePos, id, WeaponType.CATALYST, true, 3);
            double lunarBase = (stats.em() * 0.018 + stats.totalAtk() * 0.42) * talentFactor * (1.0 + seedsConsumed * 0.35);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    AABB.ofSize(strikePos, 8.5, 4.5, 8.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                for (int h = 0; h < 3; h++) {
                    ElementalCombatEngine.dealLunarDamage(world, player, data, ci, stats, mob,
                            Element.DENDRO, lunarBase, 0.25, 0xFF7CFFB8);
                }
            }
            GenshinNetworking.broadcastPopup(world, strikePos.x, strikePos.y + 1.8, strikePos.z,
                    "☽ PHANTASM LUNAR ×3! (" + data.neferStrikeCharges + " left)", 0xFF7CFFB8, true, true);
            CharacterKitSpecialExecutor.onAfterPlayerBasicAttack(world, player, data, ci, stats, targets, true);
            return true;
        }

        // Freminet during Q: every 2nd NA builds Pressure & resets E cooldown so E reappears cleanly!
        if ("freminet".equals(id) && data.freminetPersTicks > 0 && !charged) {
            data.freminetPressureHits++;
            if (data.freminetPressureHits >= 2) {
                data.freminetPressureHits = 0;
                ci.skillCooldownTicks = 0;
                GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + 2.0, player.getZ(),
                        "❄ PRESSURIZED FLOE READY!", Element.CRYO.argbColor(), false, true);
            }
        }

        // Expressive Infused Melee Slashes for Skirk & ALL infused melee DPS!
        if (ci.infusionTicks > 0 && attackElement != Element.PHYSICAL
                && (def.weaponType() == WeaponType.SWORD || def.weaponType() == WeaponType.CLAYMORE || def.weaponType() == WeaponType.POLEARM)) {
            Vec3 sp = eye.add(look.scale(2.8)).add(0, -0.2, 0);
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SLASH_ARC,
                    sp.x, sp.y, sp.z, yaw, pitch, charged ? 4.8f : 4.1f, 0.36f, attackElement.rgbColor(), (data.normalComboStep + 1) % 5);
            GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SLASH_ARC,
                    sp.x, sp.y + 0.15, sp.z, yaw + 0.14f, pitch, charged ? 4.4f : 3.7f, 0.30f, attackElement.rgbColor(), (data.normalComboStep + 3) % 5);
        }

        return CharacterKitSpecialExecutorPart3.tryCustomNormalOrCharged(
                world, player, data, ci, def, stats, attackElement, scaling, mv, talentFactor, charged, targets);
    }

    /** Coordinated post-NA/CA triggers for Yelan Q Dice (3 homing Hydro bolts!) & Thoma Q (fan flame wave!) */
    public static void onAfterPlayerBasicAttack(
            ServerLevel world, ServerPlayer player, PlayerGenshinData data,
            CharacterInstance activeCi, ComputedStats activeStats,
            List<LivingEntity> targets, boolean charged) {
        LivingEntity primary = targets.isEmpty() ? null : targets.get(0);

        // 1. Yelan Q Depth-Clarion Dice: 3 glowing points around floating Dice fire 3 homing Hydro bolts!
        if (data.yelanDiceTicks > 0 && !charged && data.isInParty("yelan") && !data.gcsim.hasStatus("yelan_q_icd")) {
            data.gcsim.setStatus("yelan_q_icd", "yelan", 18); // 0.9s ICD
            CharacterInstance yelan = data.roster.get("yelan");
            if (yelan != null) {
                ComputedStats ySt = data.computeStats(yelan);
                Vec3 look = player.getLookAngle();
                Vec3 right = new Vec3(-look.z, 0, look.x);
                if (right.lengthSqr() < 1e-4) right = new Vec3(1, 0, 0); else right = right.normalize();
                Vec3 diceCenter = player.position().add(-look.x * 0.95, 2.05, -look.z * 0.95);
                for (int i = 0; i < 3; i++) {
                    double ang = (Math.PI * 2.0 * i) / 3.0;
                    Vec3 sp = diceCenter.add(right.scale(Math.cos(ang) * 0.55)).add(0, Math.sin(ang) * 0.42, 0);
                    Vec3 aim = primary != null
                            ? primary.position().add(0, primary.getBbHeight() * 0.55, 0).subtract(sp).normalize()
                            : look;
                    HomingProjectile bolt = new HomingProjectile(
                            ProjectileKind.YELAN_BOLT, player.getUUID(), "yelan", Element.HYDRO,
                            sp.x, sp.y, sp.z, aim.x * 1.15, aim.y * 1.15, aim.z * 1.15,
                            ySt.maxHp(), 0.52, CharacterDef.talentLevelFactor(yelan.effectiveBurstTalent()), 1.0f, true, 50);
                    bolt.speed = 1.18;
                    if (primary != null) bolt.targetEntityId = primary.getId();
                    ElementalConstructAndProjectileManager.spawnProjectile(world, bolt);
                }
                // Authentic Yelan C2 (Taking All Comers): extra 4th homing Hydro bolt (+14% Max HP) every 1.8s!
                if (yelan.constellation >= 2 && !data.gcsim.hasStatus("yelan_c2_icd")) {
                    data.gcsim.setStatus("yelan_c2_icd", "yelan", 36);
                    Vec3 aim = primary != null
                            ? primary.position().add(0, primary.getBbHeight() * 0.55, 0).subtract(diceCenter).normalize()
                            : look;
                    HomingProjectile c2Bolt = new HomingProjectile(
                            ProjectileKind.YELAN_BOLT, player.getUUID(), "yelan", Element.HYDRO,
                            diceCenter.x, diceCenter.y + 0.35, diceCenter.z, aim.x * 1.22, aim.y * 1.22, aim.z * 1.22,
                            ySt.maxHp(), 0.70, CharacterDef.talentLevelFactor(yelan.effectiveBurstTalent()), 1.0f, true, 50);
                    c2Bolt.speed = 1.22;
                    if (primary != null) c2Bolt.targetEntityId = primary.getId();
                    ElementalConstructAndProjectileManager.spawnProjectile(world, c2Bolt);
                }
            }
        }

        // 1b. Authentic Yelan C6 (Winner Takes All): Mastermind NAs fire AoE Breakthrough Barb Hydro splash (up to 5x)!
        if (activeCi != null && "yelan".equals(activeCi.characterId) && activeCi.constellation >= 6
                && !charged && data.gcsim.getStacks("yelan_c6_mastermind") > 0 && primary != null) {
            data.gcsim.addStacks("yelan_c6_mastermind", "yelan", -1, 5);
            AbilityVfxEngine.playShockwave(world, primary.getX(), primary.getY() + 0.5, primary.getZ(), Element.HYDRO, 4.2f, 0.38f);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, primary.getBoundingBox().inflate(3.8),
                    e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, activeCi, activeStats, Element.HYDRO,
                        activeStats.maxHp(), 1.56, CharacterDef.talentLevelFactor(activeCi.normalTalent),
                        1.0f, "yelan_c6_barb", true, true, false, false);
            }
        }

        // 2. Thoma Q Scorching Ooyoroi: sends moving away fiery ground fan-like flame wave!
        if (data.gcsim.hasStatus("thoma_q_active") && !charged && data.isInParty("thoma") && !data.gcsim.hasStatus("thoma_q_icd")) {
            data.gcsim.setStatus("thoma_q_icd", "thoma", 20); // 1.0s ICD
            CharacterInstance thoma = data.roster.get("thoma");
            if (thoma != null) {
                ComputedStats tSt = data.computeStats(thoma);
                Vec3 look = player.getLookAngle();
                Vec3 flat = new Vec3(look.x, 0, look.z);
                if (flat.lengthSqr() < 1e-4) flat = new Vec3(0, 0, 1); else flat = flat.normalize();
                HomingProjectile wave = new HomingProjectile(
                        ProjectileKind.THOMA_FLAME_WAVE, player.getUUID(), "thoma", Element.PYRO,
                        player.getX() + flat.x * 1.2, player.getY() + 0.2, player.getZ() + flat.z * 1.2,
                        flat.x * 0.72, 0.0, flat.z * 0.72,
                        tSt.totalAtk(), 0.92, CharacterDef.talentLevelFactor(thoma.effectiveBurstTalent()), 1.0f, true, 16);
                ElementalConstructAndProjectileManager.spawnProjectile(world, wave);
                // Refresh & stack Thoma's Blazing Barrier shield on coordinated wave!
                float maxThomaShd = (float) (14.0 + tSt.maxHp() * 0.48);
                GenshinAttachments.getAura(player).stackShield(Element.PYRO, (float) (3.4 + tSt.maxHp() * 0.11), maxThomaShd, 160, "thoma");
            }
        }

        // 3. Authentic Fischl C1 (Gaze of the Deep): when Oz is NOT on field, Fischl's NAs fire a 22% ATK raven-eye joint shot!
        if (activeCi != null && "fischl".equals(activeCi.characterId) && activeCi.constellation >= 1
                && !charged && primary != null
                && !ElementalConstructAndProjectileManager.hasActiveField(world, player.getUUID(), GenshinNetworking.ZONE_FISCHL_OZ)) {
            ElementalCombatEngine.dealElementalHit(world, player, primary, activeCi, activeStats, Element.PHYSICAL,
                    activeStats.totalAtk(), 0.22, CharacterDef.talentLevelFactor(activeCi.normalTalent),
                    0.0f, "fischl_c1_eye", false, false, false, false);
        }

        // 4. Authentic Kuki Shinobu C4 (To Sever Sealing): NA/CA while Sanctifying Ring is active triggers Thundergrass Electro AoE (5s ICD)!
        if (data.kukiRingTicks > 0 && primary != null && data.isInParty("kuki_shinobu") && !data.gcsim.hasStatus("kuki_c4_icd")) {
            CharacterInstance kuki = data.roster.get("kuki_shinobu");
            if (kuki != null && kuki.constellation >= 4) {
                data.gcsim.setStatus("kuki_c4_icd", "kuki_shinobu", 100);
                ComputedStats kSt = data.computeStats(kuki);
                AbilityVfxEngine.playShockwave(world, primary.getX(), primary.getY() + 0.4, primary.getZ(), Element.ELECTRO, 3.4f, 0.34f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, primary.getBoundingBox().inflate(3.2),
                        e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, kuki, kSt, Element.ELECTRO,
                            kSt.maxHp(), 0.45, CharacterDef.talentLevelFactor(kuki.effectiveSkillTalent()),
                            1.0f, "kuki_c4_mark", true, false, false, false);
                }
            }
        }

        // 5. Authentic Charlotte C6 (A Summation of Interest): NA/CA on hit triggers Monsieur Verite coordinated Cryo AoE + team heal (6s ICD)!
        if (primary != null && data.isInParty("charlotte") && !data.gcsim.hasStatus("charlotte_c6_icd")) {
            CharacterInstance ch = data.roster.get("charlotte");
            if (ch != null && ch.constellation >= 6) {
                data.gcsim.setStatus("charlotte_c6_icd", "charlotte", 120);
                ComputedStats cSt = data.computeStats(ch);
                AbilityVfxEngine.playShockwave(world, primary.getX(), primary.getY() + 0.5, primary.getZ(), Element.CRYO, 3.6f, 0.36f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, primary.getBoundingBox().inflate(3.5),
                        e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ch, cSt, Element.CRYO,
                            cSt.totalAtk(), 1.80, CharacterDef.talentLevelFactor(ch.effectiveSkillTalent()),
                            1.0f, "charlotte_c6_verite", true, false, false, false);
                }
                float heal = (float) Math.max(1.5, cSt.totalAtk() * 0.25 * (1.0 + cSt.healingBonus()));
                PartyManager.healEntireParty(player, heal, false);
            }
        }
    }

    // ==================== 2. CUSTOM ELEMENTAL SKILLS (TAP & HOLD) ====================

    public static boolean tryCustomSkill(
            ServerLevel world, ServerPlayer player, PlayerGenshinData data,
            CharacterInstance ci, CharacterDef def, ComputedStats stats,
            boolean hold, float holdRatio) {
        String id = ci.characterId;
        double scaling = def.extractScalingValue(stats, ci.level);
        double tf = CharacterDef.talentLevelFactor(ci.effectiveSkillTalent() + CharacterSpecialPassives.bonusPartySkillTalent(data));
        Vec3 pos = player.position();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        if (flat.lengthSqr() < 1e-4) flat = new Vec3(0, 0, 1); else flat = flat.normalize();
        float yaw = (float) Math.toRadians(-player.getYRot());

        switch (id) {
            case "yelan" -> {
                // Release / Tap E: explode ALL Lifeline-marked enemies (or dash-mark on Tap E then pop!)
                Set<Integer> marked = YELAN_MARKED_MOBS.remove(player.getUUID());
                if (marked == null) marked = new HashSet<>();
                if (!hold) {
                    AbilityExecutor.launchPlayer(player, flat.x * 1.45, 0.18, flat.z * 1.45);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(5.8, 3.0, 5.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        marked.add(mob.getId());
                    }
                }
                data.yelanLifelineTicks = 0;
                for (int eid : marked) {
                    var ent = world.getEntity(eid);
                    if (ent instanceof LivingEntity mob && mob.isAlive()) {
                        AuraState ma = GenshinAttachments.getAura(mob);
                        ma.clearYelanMarked();
                        ElementalCombatEngine.syncEntityAura(world, mob, ma);
                        AbilityVfxEngine.playShockwave(world, mob.getX(), mob.getY() + 0.5, mob.getZ(), Element.HYDRO, 4.2f, 0.42f);
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                                stats.maxHp(), def.skillMultiplier() * (hold ? 1.35 : 1.0), tf, 1.0f, "yelan_lifeline_pop", true, false, false, false);
                    }
                }
                data.grantBowFastCharge("yelan", 1, 200);
                GenshinSounds.playCharacterSkill(world, pos, id, Element.HYDRO, hold);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                        "✦ LIFELINE DETONATED (" + marked.size() + ")!", Element.HYDRO.argbColor(), true, true);
                PartyManager.grantElementalParticles(player, Element.HYDRO, 4);
                return true;
            }
            case "baizhu" -> {
                // Gossamer Sprite: Dendro snake jumping across up to 3 enemies then returning to Baizhu & healing whole party!
                HomingProjectile snake = new HomingProjectile(
                        ProjectileKind.BAIZHU_SNAKE, player.getUUID(), "baizhu", Element.DENDRO,
                        eye.x + look.x * 0.9, eye.y - 0.1, eye.z + look.z * 0.9,
                        look.x * 0.85, look.y * 0.85, look.z * 0.85,
                        scaling, def.skillMultiplier(), tf, 1.0f, false, 95);
                snake.speed = 0.92;
                snake.bouncesLeft = 2; // Hits 1st + jumps to 2 more = 3 enemies total, then returns!
                LivingEntity first = world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(14.0, 6.0, 14.0), e -> ElementalCombatEngine.canAffectEntity(player, e))
                        .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
                if (first != null) snake.targetEntityId = first.getId();
                else snake.returningToOwner = true;
                ElementalConstructAndProjectileManager.spawnProjectile(world, snake);
                GenshinSounds.playCharacterSkill(world, pos, id, Element.DENDRO, false);
                PartyManager.grantElementalParticles(player, Element.DENDRO, 3);
                return true;
            }
            case "sayu" -> {
                if (data.sayuRollTicks > 0) {
                    cancelSayuRoll(player);
                    return true;
                }
                if (hold) {
                    // Fuufuu Windwheel spinning Anemo rolling ball (10s = 200 ticks, releasing E does NOT cancel; jumping cancels!)
                    data.sayuRollTicks = 200;
                    data.sayuRollElement = Element.ANEMO;
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.1, pos.z,
                            "✦ FUUFUU WINDWHEEL! (Jump to exit)", Element.ANEMO.argbColor(), true, true);
                    GenshinSounds.playCharacterSkill(world, pos, id, Element.ANEMO, true);
                    return true;
                } else {
                    AbilityExecutor.launchPlayer(player, flat.x * 1.15, 0.22, flat.z * 1.15);
                    AbilityVfxEngine.playVortex(world, pos.x + flat.x * 2.0, pos.y, pos.z + flat.z * 2.0, Element.ANEMO, 4.5f, 0.45f);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(5.2, 3.0, 5.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                                scaling, def.skillMultiplier(), tf, 1.0f, "sayu_kick", true, false, false, false);
                    }
                    PartyManager.grantElementalParticles(player, Element.ANEMO, 2);
                    return true;
                }
            }
            case "kujou_sara" -> {
                // Static crow wings behind Sara + jumps backwards + leaves Electro Crowfeather Orb on ground!
                data.saraWingsTicks = 120;
                AbilityExecutor.launchPlayer(player, -flat.x * 1.05, 0.24, -flat.z * 1.05);
                data.grantBowFastCharge("kujou_sara", 2, 240);
                PersistentField orb = new PersistentField(GenshinNetworking.ZONE_SARA_FEATHER_ORB, player.getUUID(),
                        "kujou_sara", Element.ELECTRO, pos.x, pos.y, pos.z, 2.2f, 160, 40, scaling, def.skillMultiplier(), tf);
                ElementalConstructAndProjectileManager.addField(world, orb, 1);
                GenshinSounds.playCharacterSkill(world, pos, id, Element.ELECTRO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.1, pos.z,
                        "⚡ CROWFEATHER ORB! Shoot it with Bow!", Element.ELECTRO.argbColor(), false, true);
                return true;
            }
            case "gorou" -> {
                // Static War Banner Flag + visible Geo buff area circle!
                Vec3 fPos = pos.add(flat.scale(1.8));
                PersistentField banner = new PersistentField(GenshinNetworking.ZONE_GOROU_BANNER, player.getUUID(),
                        "gorou", Element.GEO, fPos.x, pos.y, fPos.z, 6.2f, 200, 20, scaling, def.skillMultiplier(), tf);
                ElementalConstructAndProjectileManager.addField(world, banner, 1);
                AbilityVfxEngine.playShockwave(world, fPos.x, pos.y + 0.2, fPos.z, Element.GEO, 5.5f, 0.45f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(fPos, 11.0, 4.0, 11.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            scaling, def.skillMultiplier(), tf, 1.0f, "gorou_e", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.GEO, false);
                PartyManager.grantElementalParticles(player, Element.GEO, 2);
                return true;
            }
            case "kuki_shinobu" -> {
                // Sacrifices 30% current HP -> Sanctifying Ring (chain of 6 bright knives expanding on every tick!)
                float curHp = player.getHealth();
                if (curHp > 4.0f) {
                    float nextHp = Math.max(2.0f, curHp * 0.70f);
                    player.setHealth(nextHp);
                    ci.currentHp = nextHp;
                }
                data.kukiRingTicks = ci.constellation >= 2 ? 300 : 240; // 15s at C2!
                data.kukiRingPulseTicks = 10;
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.5, pos.z, Element.ELECTRO, 4.6f, 0.36f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(4.8, 3.0, 4.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, def.skillMultiplier(), tf, 1.0f, "kuki_e_init", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.ELECTRO, false);
                PartyManager.grantElementalParticles(player, Element.ELECTRO, 2);
                return true;
            }
            case "kirara" -> {
                // Tap or end of Hold E: grants Kirara Shield + Dendro paw swipe!
                data.kiraraCatboxTicks = 0;
                float shd = (float) (8.0 + stats.maxHp() * 0.28 * tf);
                GenshinAttachments.getAura(player).grantShield(Element.DENDRO, shd, 240, "kirara");
                AbilityVfxEngine.playShieldDome(world, player, Element.DENDRO, 2.2f);
                AbilityVfxEngine.playShockwave(world, pos.x + flat.x * 1.8, pos.y + 0.3, pos.z + flat.z * 1.8, Element.DENDRO, 4.5f, 0.38f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.2, 3.0, 5.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.DENDRO,
                            scaling, def.skillMultiplier() * (hold ? 1.45 : 1.0), tf, 1.0f, "kirara_e_end", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.DENDRO, hold);
                PartyManager.grantElementalParticles(player, Element.DENDRO, 3);
                return true;
            }
            case "ayaka" -> {
                // Hyouka: big Cryo element snowflake texture on ground circle + Cryo AoE launch!
                ci.infusionTicks = Math.max(ci.infusionTicks, 140);
                ElementalCombatEngine.freezeWaterLayerAround(world, pos.x, pos.y, pos.z, 3);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.AYAKA_CRYO_E_SIGIL,
                        pos.x, pos.y + 0.12, pos.z, yaw, 0f, 5.6f, 0.95f, Element.CRYO.rgbColor(), 0);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.8, 3.5, 5.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    mob.push(0.0, 0.35, 0.0);
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, def.skillMultiplier(), tf, 2.0f, "ayaka_e", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.CRYO, false);
                PartyManager.grantElementalParticles(player, Element.CRYO, 4);
                return true;
            }
            case "kokomi" -> {
                // Translucent blue Medusa with bigger 6.5-block radius & water ripple across entire AoE every tick!
                Vec3 mPos = pos.add(flat.scale(2.2));
                PersistentField medusa = new PersistentField(GenshinNetworking.ZONE_KOKOMI_MEDUSA, player.getUUID(),
                        "kokomi", Element.HYDRO, mPos.x, pos.y, mPos.z, 6.5f, 240, 40, scaling, def.skillMultiplier(), tf);
                ElementalConstructAndProjectileManager.addField(world, medusa, 1);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.KOKOMI_RIPPLE,
                        mPos.x, pos.y + 0.14, mPos.z, 0f, 0f, 6.5f, 0.65f, Element.HYDRO.rgbColor(), 0);
                GenshinSounds.playCharacterSkill(world, pos, id, Element.HYDRO, false);
                PartyManager.grantElementalParticles(player, Element.HYDRO, 2);
                return true;
            }
            case "mizuki" -> {
                // Dreamdrifter: ultra-fast horizontal floating flight (dash still works!), periodic Anemo AoE, CANNOT attack!
                data.mizukiFloatTicks = 120; // 6s Dreamdrifter!
                data.mizukiFloatY = pos.y + 0.65;
                if (!player.isSpectator()) {
                    player.getAbilities().mayfly = true;
                    player.getAbilities().flying = true;
                    player.getAbilities().setFlyingSpeed(0.145f);
                    player.onUpdateAbilities();
                }
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 125, 6, true, false));
                AbilityExecutor.launchPlayer(player, flat.x * 0.85, 0.34, flat.z * 0.85);
                AbilityVfxEngine.playVortex(world, pos.x, pos.y + 0.5, pos.z, Element.ANEMO, 5.2f, 0.50f);
                GenshinSounds.playCharacterSkill(world, pos, id, Element.ANEMO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                        "✦ DREAMDRIFTER HIGH-SPEED FLOAT!", Element.ANEMO.argbColor(), true, true);
                PartyManager.grantElementalParticles(player, Element.ANEMO, 3);
                return true;
            }
            case "collei" -> {
                // Dendro Boomerang flying in arc piercing all foes (stopped only by obstacles) then returning!
                HomingProjectile boom = new HomingProjectile(
                        ProjectileKind.COLLEI_BOOMERANG, player.getUUID(), "collei", Element.DENDRO,
                        eye.x + look.x * 0.9, eye.y - 0.15, eye.z + look.z * 0.9,
                        flat.x * 0.82, look.y * 0.35, flat.z * 0.82,
                        scaling, def.skillMultiplier(), tf, 1.0f, false, 60);
                boom.startX = pos.x; boom.startY = pos.y; boom.startZ = pos.z;
                boom.speed = 0.86;
                ElementalConstructAndProjectileManager.spawnProjectile(world, boom);
                GenshinSounds.playCharacterSkill(world, pos, id, Element.DENDRO, false);
                PartyManager.grantElementalParticles(player, Element.DENDRO, 3);
                return true;
            }
            case "candace" -> {
                // Release E: clears static front Hold shield, unleashes sweeping Hydro wave!
                data.candaceHoldShieldTicks = 0;
                GenshinAttachments.getAura(player).clearShield();
                AbilityVfxEngine.playShockwave(world, pos.x + flat.x * 2.0, pos.y + 0.3, pos.z + flat.z * 2.0, Element.HYDRO, hold ? 6.2f : 4.4f, 0.42f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(hold ? 6.5 : 4.8, 3.2, hold ? 6.5 : 4.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                            stats.maxHp(), def.skillMultiplier() * (hold ? 1.55 : 1.0), tf, 2.0f, "candace_e", true, false, false, true);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.HYDRO, hold);
                PartyManager.grantElementalParticles(player, Element.HYDRO, hold ? 3 : 2);
                return true;
            }
            case "layla" -> {
                // Curtain of Slumber Shield: stars start at 0 (NOT 4!), building progressively & launching 4 homing Cryo bolts at 4!
                float shd = (float) (8.5 + stats.maxHp() * 0.30 * tf);
                GenshinAttachments.getAura(player).grantShield(Element.CRYO, shd, 240, "layla");
                data.laylaStarCount = 0;
                data.laylaStarAccumTicks = 0;
                AbilityVfxEngine.playShieldDome(world, player, Element.CRYO, 2.3f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(4.5, 3.0, 4.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, def.skillMultiplier(), tf, 1.0f, "layla_e", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.CRYO, false);
                PartyManager.grantElementalParticles(player, Element.CRYO, 2);
                return true;
            }
            case "sethos" -> {
                // Dashes BACKWARDS instead of forward!
                AbilityExecutor.launchPlayer(player, -flat.x * 1.15, 0.22, -flat.z * 1.15);
                AbilityVfxEngine.playShockwave(world, pos.x + flat.x * 1.8, pos.y + 0.3, pos.z + flat.z * 1.8, Element.ELECTRO, 4.8f, 0.40f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.8, 3.0, 5.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, def.skillMultiplier(), tf, 1.0f, "sethos_e", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.ELECTRO, false);
                PartyManager.grantElementalParticles(player, Element.ELECTRO, 3);
                return true;
            }
            case "tighnari" -> {
                // Vijnana-Phala Mine: huge Dendro chaos circle where enemies lose aggro & wander in circles + 3 instant Wreath charges!
                Vec3 center = pos.add(flat.scale(4.5));
                PersistentField chaos = new PersistentField(GenshinNetworking.ZONE_TIGHNARI_CHAOS, player.getUUID(),
                        "tighnari", Element.DENDRO, center.x, pos.y, center.z, 6.2f, 160, 8, scaling, 0.0, tf);
                ElementalConstructAndProjectileManager.addField(world, chaos, 1);
                data.grantBowFastCharge("tighnari", 3, 240);
                AbilityVfxEngine.playShockwave(world, center.x, pos.y + 0.25, center.z, Element.DENDRO, 6.2f, 0.48f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center, 12.0, 4.5, 12.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.DENDRO,
                            scaling, def.skillMultiplier(), tf, 1.0f, "tighnari_e", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.DENDRO, false);
                PartyManager.grantElementalParticles(player, Element.DENDRO, 3);
                return true;
            }
            case "cyno" -> {
                // If golden Endseer Eye overlay is active during Q -> Judication: massive bonus Electro + 3 Duststalker Lightning Bolts!
                boolean judication = ci.infusionTicks > 0 && data.cynoEndseerTicks > 0;
                if (judication) {
                    data.cynoEndseerTicks = 0;
                    data.cynoEndseerCdTicks = 80;
                    AbilityVfxEngine.playBurstPillar(world, pos.x + flat.x * 2.5, pos.y, pos.z + flat.z * 2.5, Element.ELECTRO, 6.2f, false);
                    for (int k = -1; k <= 1; k++) {
                        Vec3 boltPos = pos.add(flat.scale(3.8 + k * 0.4)).add(-flat.z * k * 1.8, 0.0, flat.x * k * 1.8);
                        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SARA_LIGHTNING_PILLAR,
                                boltPos.x, pos.y, boltPos.z, 0f, 0f, 2.8f, 0.48f, Element.ELECTRO.rgbColor(), 0);
                    }
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(7.5, 4.0, 7.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                                scaling, def.skillMultiplier() * 1.85, tf, 1.0f, "cyno_judication", true, false, false, false);
                        for (int b = 0; b < 3; b++) {
                            ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                                    scaling, 0.72, tf, b == 0 ? 1.0f : 0f, "cyno_duststalker_" + b, b == 0, false, false, false);
                        }
                    }
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z,
                            "⚡ ENDSEER JUDICATION! ×3 DUSTSTALKER!", 0xFFFFD866, true, true);
                    GenshinSounds.play(world, pos.x, pos.y + 1.0, pos.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.85f, 1.25f);
                    PartyManager.grantElementalParticles(player, Element.ELECTRO, 3);
                    return true;
                }
                return false;
            }
            case "alhaitham" -> {
                // Rush slash + grant 2 (or 3 if 0) Chisel-Light Mirrors + sync mirror count!
                int curMir = data.gcsim.getStacks("alhaitham_mirrors");
                int add = curMir == 0 ? 2 : 1;
                data.gcsim.addStacks("alhaitham_mirrors", "alhaitham", add, 3);
                data.alhaithamMirrorCount = data.gcsim.getStacks("alhaitham_mirrors");
                ci.infusionTicks = Math.max(ci.infusionTicks, 200);
                AbilityExecutor.launchPlayer(player, look.x * 1.25, Math.max(0.26, look.y * 0.9 + 0.24), look.z * 1.25);
                AbilityVfxEngine.playShockwave(world, pos.x + flat.x * 2.5, pos.y + 0.3, pos.z + flat.z * 2.5, Element.DENDRO, 5.2f, 0.42f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(6.2, 3.5, 6.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.DENDRO,
                            scaling, def.skillMultiplier(), tf, 1.0f, "alhaitham_e", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.DENDRO, hold);
                PartyManager.grantElementalParticles(player, Element.DENDRO, 2);
                return true;
            }
            case "dehya" -> {
                // Molten blade-pillar Fiery Sanctum model with exact fire circle AoE indicator!
                Vec3 c = pos.add(flat.scale(2.2));
                PersistentField sanctum = new PersistentField(GenshinNetworking.ZONE_DEHYA_SANCTUM, player.getUUID(),
                        "dehya", Element.PYRO, c.x, pos.y, c.z, 6.4f, 240, 44, scaling, def.skillMultiplier() * 0.85, tf);
                ElementalConstructAndProjectileManager.addField(world, sanctum, 1);
                AbilityVfxEngine.playShockwave(world, c.x, pos.y + 0.2, c.z, Element.PYRO, 6.4f, 0.48f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(c, 12.4, 4.5, 12.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, def.skillMultiplier(), tf, 1.0f, "dehya_e", true, false, false, true);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.PYRO, false);
                PartyManager.grantElementalParticles(player, Element.PYRO, 2);
                return true;
            }
            case "lynette" -> {
                // Ending Hold-E (or Tap-E): AoE Anemo Enigma Thrust + C6 Anemo Sword Infusion!
                data.lynetteShadowTicks = 0;
                if (!hold) AbilityExecutor.launchPlayer(player, flat.x * 1.25, 0.18, flat.z * 1.25);
                if (ci.constellation >= 6) ci.infusionTicks = Math.max(ci.infusionTicks, 120);
                AbilityVfxEngine.playVortex(world, pos.x + flat.x * 2.0, pos.y + 0.4, pos.z + flat.z * 2.0, Element.ANEMO, 5.4f, 0.45f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.8, 3.2, 5.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, def.skillMultiplier() * (hold ? 1.30 : 1.0), tf, 1.0f, "lynette_enigma", true, false, false, false);
                }
                PartyManager.healCharacter(player, ci, (float) (stats.maxHp() * 0.22), false);
                GenshinSounds.playCharacterSkill(world, pos, id, Element.ANEMO, hold);
                PartyManager.grantElementalParticles(player, Element.ANEMO, 4);
                return true;
            }
            case "chevreuse" -> {
                // Hold E: aimed hitscan Overcharged Pyro musket shot!
                Vec3 rayEnd = eye.add(look.scale(26.0));
                LivingEntity hit = world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(26.0), e -> ElementalCombatEngine.canAffectEntity(player, e)
                                && e.getBoundingBox().inflate(0.55).clip(eye, rayEnd).isPresent())
                        .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
                Vec3 dst = hit != null ? hit.position().add(0, hit.getBbHeight() * 0.55, 0) : eye.add(look.scale(18.0));
                Vec3 diff = dst.subtract(eye);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                        eye.x, eye.y - 0.1, eye.z, (float) Math.atan2(-diff.x, diff.z), (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z)),
                        (float) Math.max(3.0, diff.length()), 0.36f, Element.PYRO.rgbColor(), 1);
                AbilityVfxEngine.playShockwave(world, dst.x, dst.y, dst.z, Element.PYRO, hold ? 5.2f : 3.6f, 0.42f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(dst, hold ? 10.0 : 6.5, 4.5, hold ? 10.0 : 6.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, def.skillMultiplier() * (hold ? 1.55 : 1.0), tf, 1.0f, "chevreuse_musket", true, false, false, true);
                }
                PartyManager.healCharacter(player, ci, (float) (stats.maxHp() * 0.14), false);
                data.chevreuseHotTicks = 240; // 12s active-character HP-scaled HoT!
                GenshinSounds.play(world, eye.x, eye.y, eye.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.75f, 1.55f);
                PartyManager.grantElementalParticles(player, Element.PYRO, 4);
                return true;
            }
            case "neuvillette" -> {
                // O Tears, I Shall Repay: spawns 3 Sourcewater Droplets on ground for instant Equitable Judgment charge!
                Vec3 hitPos = pos.add(flat.scale(5.5));
                AbilityVfxEngine.playShockwave(world, hitPos.x, pos.y + 0.2, hitPos.z, Element.HYDRO, 5.4f, 0.45f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(hitPos, 10.4, 4.5, 10.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                            stats.maxHp(), def.skillMultiplier(), tf, 1.0f, "neuvillette_e", true, false, false, false);
                }
                for (int i = 0; i < 3; i++) {
                    double a = (Math.PI * 2.0 * i) / 3.0;
                    ElementalConstructAndProjectileManager.spawnPickup(world, PickupKind.SOURCEWATER_DROPLET, player.getUUID(),
                            hitPos.x + Math.cos(a) * 1.8, pos.y + 0.1, hitPos.z + Math.sin(a) * 1.8, 300);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.HYDRO, false);
                PartyManager.grantElementalParticles(player, Element.HYDRO, 4);
                return true;
            }
            case "furina" -> {
                // 3 individual Salon Members around player following & flying out to attack enemies!
                ElementalConstructAndProjectileManager.removeFieldsByOwnerAndKind(world, player.getUUID(), GenshinNetworking.ZONE_FURINA_SALON);
                for (int i = 0; i < 3; i++) {
                    double a = (Math.PI * 2.0 * i) / 3.0;
                    PersistentField member = new PersistentField(GenshinNetworking.ZONE_FURINA_SALON, player.getUUID(),
                            "furina", Element.HYDRO, pos.x + Math.cos(a) * 2.0, pos.y + 1.3, pos.z + Math.sin(a) * 2.0,
                            1.2f, 600, 26 + i * 8, stats.maxHp(), 0.72 + i * 0.18, tf);
                    member.stateFlags = i;
                    ElementalConstructAndProjectileManager.addField(world, member, 0);
                }
                AbilityVfxEngine.playFieldCircle(world, pos.x, pos.y, pos.z, Element.HYDRO, 4.5f, 0.65f);
                GenshinSounds.playCharacterSkill(world, pos, id, Element.HYDRO, false);
                PartyManager.grantElementalParticles(player, Element.HYDRO, 3);
                return true;
            }
            case "navia" -> {
                // Hold E vacuums nearby Crystallize shards for instant Crystal Shrapnel stacks!
                if (hold) {
                    CharacterKitSpecialExecutorPart3.handleNaviaHoldVacuum(world, player, data);
                }
                // Rosula Geo fan-shaped shotgun blast (like Kaeya's fan, blazing golden Geo crystal buckshot!)
                ci.infusionTicks = Math.max(ci.infusionTicks, 100);
                int shrapnel = data.gcsim.getStacks("navia_shrapnel");
                data.gcsim.setStacks("navia_shrapnel", "navia", 0, 6);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.NAVIA_GEO_FAN,
                        pos.x + flat.x * 0.9, pos.y + 1.05, pos.z + flat.z * 0.9, yaw, 0f, 7.2f, 0.52f, Element.GEO.rgbColor(), shrapnel);
                GenshinSounds.play(world, pos.x, pos.y + 1.0, pos.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.85f, 1.25f);
                double fanR = 7.5;
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(fanR, 3.5, fanR), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    Vec3 to = mob.position().subtract(pos);
                    double hd = Math.hypot(to.x, to.z);
                    if (hd > fanR) continue;
                    double dot = hd < 1.5 ? 1.0 : (to.x * flat.x + to.z * flat.z) / hd;
                    if (dot < 0.60) continue;
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            scaling, def.skillMultiplier() * (1.0 + shrapnel * 0.25), tf, 2.0f, "navia_shotgun", true, false, false, true);
                }
                PartyManager.grantElementalParticles(player, Element.GEO, 3);
                return true;
            }
            case "sigewinne" -> {
                // Giant Bolstering Bubblebalm thrown upward then bouncing on ground toward enemies up to 5 times + drops 2 Sourcewater Droplets!
                HomingProjectile bubble = new HomingProjectile(
                        ProjectileKind.SIGEWINNE_BUBBLE, player.getUUID(), "sigewinne", Element.HYDRO,
                        eye.x + look.x * 0.8, eye.y, eye.z + look.z * 0.8,
                        flat.x * 0.36, 0.42, flat.z * 0.36,
                        stats.maxHp(), def.skillMultiplier() * 0.55, tf, 1.0f, false, 140);
                bubble.bouncesLeft = 4; // 5 bounces total!
                ElementalConstructAndProjectileManager.spawnProjectile(world, bubble);
                for (int i = -1; i <= 1; i += 2) {
                    ElementalConstructAndProjectileManager.spawnPickup(world, PickupKind.SOURCEWATER_DROPLET, player.getUUID(),
                            pos.x + flat.x * 2.0 + flat.z * i * 1.1, pos.y + 0.1, pos.z + flat.z * 2.0 - flat.x * i * 1.1, 300);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.HYDRO, false);
                PartyManager.grantElementalParticles(player, Element.HYDRO, 4);
                return true;
            }
            case "emilie" -> {
                // Strictly ONLY 1 Lumidouce Case at a time firing homing Dendro bolts!
                Vec3 cPos = pos.add(flat.scale(2.4));
                PersistentField emCase = new PersistentField(GenshinNetworking.ZONE_EMILIE_CASE, player.getUUID(),
                        "emilie", Element.DENDRO, cPos.x, pos.y, cPos.z, 2.2f, 440, 28, scaling, def.skillMultiplier(), tf);
                emCase.stateFlags = 2; // Lv.2 Case
                ElementalConstructAndProjectileManager.addField(world, emCase, 1); // Strictly 1!
                AbilityVfxEngine.playFieldCircle(world, cPos.x, pos.y, cPos.z, Element.DENDRO, 3.8f, 0.65f);
                GenshinSounds.playCharacterSkill(world, pos, id, Element.DENDRO, false);
                PartyManager.grantElementalParticles(player, Element.DENDRO, 3);
                return true;
            }
            case "kachina" -> {
                if (data.kachinaMountedTicks > 0) {
                    // Press E again: dismount & leave Turbo Twirly in place as off-field Geo shockwave turret!
                    data.kachinaMountedTicks = 0;
                    PersistentField tur = new PersistentField(GenshinNetworking.ZONE_KACHINA_TURRET, player.getUUID(),
                            "kachina", Element.GEO, pos.x, pos.y, pos.z, 4.6f, 240, 32, stats.totalDef(), def.skillMultiplier() * 0.9, tf);
                    ElementalConstructAndProjectileManager.addField(world, tur, 1);
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.1, pos.z,
                            "✦ TURBO TWIRLY DEPLOYED!", Element.GEO.argbColor(), false, true);
                    return true;
                } else {
                    // Summon & MOUNT Turbo Twirly! Hold LMB bounces & plunges dealing Geo AoE!
                    data.kachinaMountedTicks = 220;
                    data.gcsim.setNightsoul("kachina", 80, 100);
                    AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.2, pos.z, Element.GEO, 4.2f, 0.38f);
                    GenshinSounds.playCharacterSkill(world, pos, id, Element.GEO, false);
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                            "✦ MOUNTED TURBO TWIRLY! Hold [LMB] to Plunge · [R] to Dismount", Element.GEO.argbColor(), true, true);
                    PartyManager.grantElementalParticles(player, Element.GEO, 3);
                    return true;
                }
            }
            case "ororon" -> {
                // Throws bouncing Electro Spirit Orb hitting up to 3 enemies!
                data.gcsim.setNightsoul("ororon", 65, 100);
                HomingProjectile orb = new HomingProjectile(
                        ProjectileKind.ORORON_ORB, player.getUUID(), "ororon", Element.ELECTRO,
                        eye.x + look.x * 0.8, eye.y - 0.1, eye.z + look.z * 0.8,
                        look.x * 0.92, look.y * 0.92, look.z * 0.92,
                        scaling, def.skillMultiplier(), tf, 1.0f, false, 60);
                orb.speed = 0.96;
                orb.bouncesLeft = 2; // 3 total enemies!
                ElementalConstructAndProjectileManager.spawnProjectile(world, orb);
                GenshinSounds.playCharacterSkill(world, pos, id, Element.ELECTRO, false);
                PartyManager.grantElementalParticles(player, Element.ELECTRO, 3);
                return true;
            }
            case "mualani" -> {
                // Mounts vibrant Sharky Surfboard (NO giant shark during E!) + starts at 0/3 Wave Momentum stacks!
                data.mualaniSurfTicks = 200;
                data.mualaniWaveStacks = 0;
                ci.infusionTicks = 200;
                data.gcsim.setNightsoul("mualani", 80, 100);
                data.gcsim.setStacks("mualani_wave", "mualani", 0, 3);
                MUALANI_SURF_HIT_ICD.remove(player.getUUID());
                MUALANI_MARKED_MOBS.remove(player.getUUID());
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.2, pos.z, Element.HYDRO, 4.5f, 0.42f);
                GenshinSounds.playCharacterSkill(world, pos, id, Element.HYDRO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                        "🏄 SHARKY SURFBOARD! Surf into foes to build 3/3 Wave Stacks!", Element.HYDRO.argbColor(), true, true);
                PartyManager.grantElementalParticles(player, Element.HYDRO, 4);
                return true;
            }
            case "chasca" -> {
                if (data.chascaFlightTicks > 0) {
                    endTemporaryCreativeFlight(player, data);
                    data.chascaFlightTicks = 0;
                    data.chascaBulletsLoaded = 0;
                    return true;
                }
                // Launches high into forced temporary Creative Flight! Hold LMB loads 6 random team-element bullets!
                data.chascaFlightTicks = 200;
                data.chascaBulletsLoaded = 0;
                data.chascaBulletElements = 0;
                ci.infusionTicks = 200;
                data.gcsim.setNightsoul("chasca", 90, 100);
                startTemporaryCreativeFlight(player, 0.065f);
                AbilityVfxEngine.playVortex(world, pos.x, pos.y + 0.4, pos.z, Element.ANEMO, 5.2f, 0.48f);
                GenshinSounds.playCharacterSkill(world, pos, id, Element.ANEMO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z,
                        "✦ SHADOW HUNT FLIGHT! Hold [LMB] to load 6 Elemental Shells!", Element.ANEMO.argbColor(), true, true);
                PartyManager.grantElementalParticles(player, Element.ANEMO, 4);
                return true;
            }
            case "ifa" -> {
                if (data.ifaFlightTicks > 0) {
                    endTemporaryCreativeFlight(player, data);
                    data.ifaFlightTicks = 0;
                    return true;
                }
                // Launches high into forced temporary Creative Flight!
                data.ifaFlightTicks = 180;
                data.gcsim.setNightsoul("ifa", 80, 100);
                startTemporaryCreativeFlight(player, 0.060f);
                float heal = (float) (2.0 + stats.em() * 0.008 + stats.totalAtk() * 0.14) * (float) (1.0 + stats.healingBonus());
                PartyManager.healEntireParty(player, heal, false);
                AbilityVfxEngine.playVortex(world, pos.x, pos.y + 0.4, pos.z, Element.ANEMO, 5.0f, 0.45f);
                GenshinSounds.playCharacterSkill(world, pos, id, Element.ANEMO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z,
                        "✦ CACUCU FLIGHT ACTIVE!", Element.ANEMO.argbColor(), true, true);
                PartyManager.grantElementalParticles(player, Element.ANEMO, 3);
                return true;
            }
            case "mavuika" -> {
                data.gcsim.setNightsoul("mavuika", 90, 100);
                data.mavuikaSunringTicks = 260; // Static spikey circle BEHIND Mavuika (never spins!)
                if (hold) {
                    // Flamestrider Bike Form: temporary flight, double jump, and water riding!
                    data.mavuikaBikeTicks = 240;
                    data.mavuikaFlyFuel = 45f;
                    ci.infusionTicks = 240;
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z,
                            "🔥 FLAMESTRIDER! Water-Ride · Double-Jump · Hold [Space] Temp Fly!", Element.PYRO.argbColor(), true, true);
                } else {
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                            "☀ RING OF SEARING RADIANCE!", Element.PYRO.argbColor(), true, true);
                }
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.25, pos.z, Element.PYRO, 5.8f, 0.48f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(6.0, 3.5, 6.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, def.skillMultiplier(), tf, 1.5f, "mavuika_e", true, false, false, true);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.PYRO, hold);
                PartyManager.grantElementalParticles(player, Element.PYRO, 4);
                return true;
            }
            case "varesa" -> {
                // Launches Varesa high airborne so she can manually press [LMB] for an Enhanced Electro Plunge,
                // AND immediately opens her 30-Energy Tap [G] auto-plunge Short Q ready state every time E is pressed!
                data.varesaPlungeReadyTicks = 180;
                data.varesaEnhancedPlungeTicks = 110;
                ci.burstCooldownTicks = 0; // Ensure Q immediately shows ready to activate on every E!
                data.gcsim.setNightsoul("varesa", 75, 100);
                player.removeEffect(MobEffects.SLOW_FALLING);
                AbilityExecutor.launchPlayer(player, flat.x * 0.72, 0.92, flat.z * 0.72);
                AbilityVfxEngine.playShockwave(world, pos.x + flat.x * 2.0, pos.y + 0.3, pos.z + flat.z * 2.0, Element.ELECTRO, 4.8f, 0.42f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.8, 3.2, 5.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, def.skillMultiplier(), tf, 1.0f, "varesa_e", true, false, false, true);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.ELECTRO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                        "⚡ AIRBORNE! [LMB]: Enhanced Plunge · Tap [G] (30E): Auto Plunge!", Element.ELECTRO.argbColor(), true, true);
                PartyManager.grantElementalParticles(player, Element.ELECTRO, 3);
                return true;
            }
            case "flins" -> {
                // Enters Manifest Flame & immediately opens 30-Energy Tap Q ready state every time E is pressed!
                ci.infusionTicks = 200;
                data.flinsMiniBurstReadyTicks = 180;
                ci.burstCooldownTicks = 0; // Ensure Q immediately shows ready to activate on every E!
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.25, pos.z, Element.ELECTRO, 5.0f, 0.42f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.4, 3.2, 5.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, def.skillMultiplier(), tf, 1.0f, "flins_e", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.ELECTRO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                        "⚡ TAP [G] (30 Energy): LUNAR GROUND PLUNGE!", 0xFFD2A6FF, true, true);
                PartyManager.grantElementalParticles(player, Element.ELECTRO, 3);
                return true;
            }
            case "valeriy" -> {
                // Valeriy Shield + persistent off-field Electro Beacon turret!
                float shd = (float) (8.0 + stats.em() * 0.025 + stats.totalAtk() * 0.75) * (float) tf;
                GenshinAttachments.getAura(player).grantShield(Element.ELECTRO, shd, 260, "valeriy");
                AbilityVfxEngine.playShieldDome(world, player, Element.ELECTRO, 2.3f);
                Vec3 bPos = pos.add(flat.scale(2.5));
                PersistentField beacon = new PersistentField(GenshinNetworking.ZONE_VALERIY_BEACON, player.getUUID(),
                        "valeriy", Element.ELECTRO, bPos.x, pos.y, bPos.z, 6.2f, 240, 28, scaling, def.skillMultiplier() * 0.72, tf);
                ElementalConstructAndProjectileManager.addField(world, beacon, 1);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(6.0, 3.5, 6.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, def.skillMultiplier(), tf, 1.5f, "valeriy_e", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.ELECTRO, false);
                PartyManager.grantElementalParticles(player, Element.ELECTRO, 3);
                return true;
            }
            case "danica" -> {
                // Danica Shield + Electro Infusion!
                ci.infusionTicks = 200;
                float shd = (float) (8.5 + stats.totalAtk() * 0.90) * (float) tf;
                GenshinAttachments.getAura(player).grantShield(Element.ELECTRO, shd, 260, "danica");
                AbilityVfxEngine.playShieldDome(world, player, Element.ELECTRO, 2.4f);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.25, pos.z, Element.ELECTRO, 5.4f, 0.45f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.8, 3.2, 5.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, def.skillMultiplier(), tf, 1.5f, "danica_e", true, false, false, true);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.ELECTRO, false);
                PartyManager.grantElementalParticles(player, Element.ELECTRO, 3);
                return true;
            }
            case "anastasya" -> {
                if (hold) {
                    // Hold E -> On-Field Empress Mode: Cryo infusion + special extra Cryo Barrage + CANNOT swap off until 2 Stellar reactions!
                    data.anastasyaMode = 2;
                    data.anastasyaStellarRemaining = 2;
                    data.anastasyaModeTicks = 280;
                    ci.infusionTicks = 280;
                    AbilityVfxEngine.playBurstPillar(world, pos.x + flat.x * 2.5, pos.y, pos.z + flat.z * 2.5, Element.CRYO, 6.2f, false);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(7.5, 4.0, 7.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                                scaling, def.skillMultiplier() * 1.45, tf, 2.0f, "anastasya_onfield_e", true, false, false, false);
                    }
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z,
                            "❄ ON-FIELD MODE! Cryo Infused · Trigger 2 Stellar Reactions to Unlock Swap!", 0xFF99EAFF, true, true);
                } else {
                    // Tap E -> Off-Field Sovereign Mode: summons AoE Cryo+Stellar spire; once swapped off, CANNOT swap back until 2 Stellar reactions!
                    data.anastasyaMode = 1;
                    data.anastasyaStellarRemaining = 2;
                    data.anastasyaModeTicks = 300;
                    Vec3 sPos = pos.add(flat.scale(3.0));
                    PersistentField spire = new PersistentField(GenshinNetworking.ZONE_ANASTASYA_SPIRE, player.getUUID(),
                            "anastasya", Element.CRYO, sPos.x, pos.y, sPos.z, 6.4f, 260, 26, scaling, def.skillMultiplier() * 0.85, tf);
                    ElementalConstructAndProjectileManager.addField(world, spire, 1);
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z,
                            "❄ OFF-FIELD MODE! Swap off -> Trigger 2 Stellar Reactions to Swap Back!", 0xFF99EAFF, true, true);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.CRYO, hold);
                PartyManager.grantElementalParticles(player, Element.CRYO, 3);
                return true;
            }
            case "mitya" -> {
                // Summons glowing rotating 3D Electro Tesseract Cube chaining Electro arcs!
                Vec3 cPos = pos.add(flat.scale(2.8));
                PersistentField cube = new PersistentField(GenshinNetworking.ZONE_MITYA_CUBE, player.getUUID(),
                        "mitya", Element.ELECTRO, cPos.x, pos.y, cPos.z, 7.2f, 240, 24, scaling, def.skillMultiplier() * 0.9, tf);
                ElementalConstructAndProjectileManager.addField(world, cube, 1);
                AbilityVfxEngine.playShockwave(world, cPos.x, pos.y + 0.3, cPos.z, Element.ELECTRO, 5.2f, 0.42f);
                GenshinSounds.playCharacterSkill(world, pos, id, Element.ELECTRO, false);
                PartyManager.grantElementalParticles(player, Element.ELECTRO, 3);
                return true;
            }
            case "odette" -> {
                // 2-Step Active E:
                // Step 1: Summons transparent Cryo Odette Clone & opens 10s recast window (ci.skillRecastStep = 1)!
                // Step 2 (Active 2nd E!): Lunges/blinks to Cryo Clone & unleashes synchronized Twin-Mirror Cryo Finale + 9s Cryo Infusion!
                if (ci.skillRecastStep == 1 && ci.skillRecastWindowTicks > 0) {
                    ci.skillRecastStep = 0;
                    ci.skillRecastWindowTicks = 0;
                    ci.infusionTicks = Math.max(ci.infusionTicks, 180); // 9s Cryo Sword Infusion!
                    Vec3 clonePos = ElementalConstructAndProjectileManager.consumeOdetteClonePosition(world, player.getUUID());
                    LivingEntity nearFoe = world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(14.0, 6.0, 14.0), e -> ElementalCombatEngine.canAffectEntity(player, e))
                            .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
                    Vec3 strikePos = clonePos != null ? clonePos : (nearFoe != null ? nearFoe.position() : pos.add(flat.scale(4.5)));
                    // Graceful blink-lunge onto the mirror clone position (if clear) or brisk dash toward it!
                    if (world.getBlockState(BlockPos.containing(strikePos.x, strikePos.y, strikePos.z)).isAir()
                            && world.getBlockState(BlockPos.containing(strikePos.x, strikePos.y + 1.0, strikePos.z)).isAir()) {
                        player.teleportTo(strikePos.x, strikePos.y, strikePos.z);
                    } else {
                        AbilityExecutor.launchPlayer(player, flat.x * 1.05, 0.20, flat.z * 1.05);
                    }
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SKIRK_RAPID_SLASHES,
                            strikePos.x, strikePos.y + 1.1, strikePos.z, (float) Math.toRadians(-player.getYRot()), 0f, 5.4f, 0.65f, Element.CRYO.rgbColor(), 2);
                    AbilityVfxEngine.playBurstPillar(world, strikePos.x, strikePos.y, strikePos.z, Element.CRYO, 5.8f, false);
                    AbilityVfxEngine.playShockwave(world, strikePos.x, strikePos.y + 0.2, strikePos.z, Element.CRYO, 6.0f, 0.48f);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(strikePos.add(0, 0.9, 0), 11.2, 4.8, 11.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                                scaling, def.skillMultiplier() * 1.55, tf, 2.0f, "odette_e_second", true, false, false, false);
                    }
                    GenshinSounds.playCharacterSkill(world, strikePos, id, Element.CRYO, true);
                    GenshinNetworking.broadcastPopup(world, strikePos.x, strikePos.y + 2.3, strikePos.z,
                            "❄ MIRROR PIROUETTE FINALE (2/2) · CRYO INFUSION!", Element.CRYO.argbColor(), true, true);
                    PartyManager.grantElementalParticles(player, Element.CRYO, 2);
                    return true;
                }
                // Step 1: Summon Cryo Clone on enemy & open 2nd Active E recast window!
                LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(14.0, 6.0, 14.0), e -> ElementalCombatEngine.canAffectEntity(player, e))
                        .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
                Vec3 cPos = target != null ? target.position() : pos.add(flat.scale(3.5));
                PersistentField clone = new PersistentField(GenshinNetworking.ZONE_ODETTE_CLONE, player.getUUID(),
                        "odette", Element.CRYO, cPos.x, cPos.y, cPos.z, 4.2f, 200, 30, scaling, def.skillMultiplier(), tf);
                ElementalConstructAndProjectileManager.addField(world, clone, 1);
                ci.skillRecastStep = 1;
                ci.skillRecastWindowTicks = 200; // 10s window to activate 2nd E!
                AbilityVfxEngine.playShockwave(world, cPos.x, cPos.y + 0.25, cPos.z, Element.CRYO, 4.4f, 0.38f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(cPos, 8.2, 4.0, 8.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, def.skillMultiplier(), tf, 1.5f, "odette_e_init", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.CRYO, false);
                GenshinNetworking.broadcastPopup(world, cPos.x, cPos.y + 2.2, cPos.z,
                        "❄ SWAN'S CLONE (1/2) — Press [R] Again for Active 2nd E!", Element.CRYO.argbColor(), true, true);
                PartyManager.grantElementalParticles(player, Element.CRYO, 3);
                return true;
            }
            case "sandrone" -> {
                if (data.sandroneMechTicks > 0) {
                    endTemporaryCreativeFlight(player, data);
                    data.sandroneMechTicks = 0;
                    return true;
                }
                // Hovering flight + Maid Automaton Robot standing behind her + ranged Cryo Lasers w/ Stellar Superconduct!
                data.sandroneMechTicks = 240;
                ci.infusionTicks = 240;
                startTemporaryCreativeFlight(player, 0.055f);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.3, pos.z, Element.CRYO, 5.5f, 0.45f);
                GenshinSounds.playCharacterSkill(world, pos, id, Element.CRYO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z,
                        "❄ MAID AUTOMATON FLIGHT! [LMB]: Ranged Cryo Stellar Lasers!", 0xFF9CEEFF, true, true);
                PartyManager.grantElementalParticles(player, Element.CRYO, 3);
                return true;
            }
            case "vesna" -> {
                // Grants BOTH Anemo & Stellar Swirl weapon infusions + staggered back-to-back multi-hit storm waves!
                // When Special E is primed (after normal E, Q, or Swirl/Stellar Swirl), unleashes Special E: Stellar Gale Waltz!
                boolean specialE = data.vesnaSpecialEReadyTicks > 0;
                ci.infusionTicks = Math.max(ci.infusionTicks, 240);
                data.vesnaStellarInfusionTicks = Math.max(data.vesnaStellarInfusionTicks, 240);
                Vec3 center = pos.add(flat.scale(3.2));
                if (specialE) {
                    data.vesnaSpecialEReadyTicks = 0;
                    AbilityExecutor.launchPlayer(player, flat.x * 0.92, 0.28, flat.z * 0.92);
                    AbilityVfxEngine.playVortex(world, center.x, pos.y, center.z, Element.ANEMO, 8.0f, 0.85f);
                    AbilityVfxEngine.playBurstPillar(world, center.x, pos.y, center.z, Element.CRYO, 7.6f, false);
                    // Immediate Wave 1 + 4 additional staggered back-to-back waves (5 total waves every 4 ticks!)
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(center, 15.0, 5.8, 15.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        AuraState ma = GenshinAttachments.getAura(mob);
                        ma.applyNamedResShred("vesna_special_e", Element.ANEMO, 0.20, 200);
                        ma.applyNamedResShred("vesna_special_e", Element.CRYO, 0.20, 200);
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                                scaling, def.skillMultiplier() * 0.62, tf, 2.0f, "vesna_special_e_init", true, false, false, false);
                    }
                    PersistentField storm = new PersistentField(GenshinNetworking.ZONE_VESNA_STORM, player.getUUID(),
                            "vesna", Element.ANEMO, center.x, pos.y, center.z, 7.6f, 17, 4, scaling, def.skillMultiplier() * 0.56, tf);
                    storm.stateFlags = 2; // Special E Stellar Swirl storm (5 waves total back-to-back!)
                    ElementalConstructAndProjectileManager.addField(world, storm, 1);
                    PartyManager.healEntireParty(player, (float) (2.2 + stats.em() * 0.008 * (1.0 + stats.healingBonus())), false);
                    GenshinSounds.playCharacterSkill(world, pos, id, Element.ANEMO, true);
                    GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.4, center.z,
                            "★ SPECIAL E: STELLAR GALE WALTZ ×5! ★", 0xFF98FFEE, true, true);
                    PartyManager.grantElementalParticles(player, Element.ANEMO, 3);
                } else {
                    data.vesnaSpecialEReadyTicks = 160; // Primes 8s Special E window!
                    AbilityVfxEngine.playVortex(world, center.x, pos.y, center.z, Element.ANEMO, 7.0f, 0.72f);
                    AbilityVfxEngine.playShockwave(world, center.x, pos.y + 0.2, center.z, Element.ANEMO, 7.2f, 0.52f);
                    // Immediate Wave 1 + 3 staggered back-to-back follow-up waves (4 total waves every 4 ticks!)
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(center, 14.0, 5.5, 14.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                                scaling, def.skillMultiplier() * 0.52, tf, 2.0f, "vesna_e_init", true, false, false, false);
                    }
                    PersistentField storm = new PersistentField(GenshinNetworking.ZONE_VESNA_STORM, player.getUUID(),
                            "vesna", Element.ANEMO, center.x, pos.y, center.z, 7.0f, 13, 4, scaling, def.skillMultiplier() * 0.48, tf);
                    storm.stateFlags = 0; // Normal E 4-wave staggered back-to-back storm!
                    ElementalConstructAndProjectileManager.addField(world, storm, 1);
                    GenshinSounds.playCharacterSkill(world, pos, id, Element.ANEMO, false);
                    GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.3, center.z,
                            "✦ THAW WIND ×4 · ANEMO/STELLAR INFUSION · [R] SPECIAL E READY!", Element.ANEMO.argbColor(), true, true);
                    PartyManager.grantElementalParticles(player, Element.ANEMO, 4);
                }
                return true;
            }
            case "vodyanitsa" -> {
                // Hydro musical instrument teleporting onto enemy positions periodically & hitting Hydro AoE + healing!
                LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(16.0, 6.0, 16.0), e -> ElementalCombatEngine.canAffectEntity(player, e))
                        .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
                Vec3 cPos = target != null ? target.position() : pos.add(flat.scale(3.2));
                PersistentField inst = new PersistentField(GenshinNetworking.ZONE_VODYANITSA_INSTRUMENT, player.getUUID(),
                        "vodyanitsa", Element.HYDRO, cPos.x, cPos.y, cPos.z, 4.4f, 240, 30, stats.maxHp(), def.skillMultiplier(), tf);
                ElementalConstructAndProjectileManager.addField(world, inst, 1);
                GenshinSounds.play(world, cPos.x, cPos.y + 0.6, cPos.z, SoundEvents.NOTE_BLOCK_HARP.value(), SoundSource.PLAYERS, 0.9f, 1.15f);
                PartyManager.grantElementalParticles(player, Element.HYDRO, 3);
                return true;
            }
            case "linnea" -> {
                // Hold E charged release: massive initial Lunar-Crystallize AoE Geo DMG + summons Lumi companion who follows & bonks foes!
                if (hold) {
                    AbilityVfxEngine.playBurstPillar(world, pos.x, pos.y, pos.z, Element.GEO, 7.6f, true);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(8.0, 4.5, 8.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                                stats.totalDef(), def.skillMultiplier() * 1.45, tf, 2.0f, "linnea_hold_e", true, false, false, true);
                        ElementalCombatEngine.dealLunarDamage(world, player, data, ci, stats, mob, Element.GEO,
                                stats.totalDef() * 0.45 * tf, 0.35, 0xFFFFEA88);
                    }
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z,
                            "✦ LUNAR CRYSTALLIZE NOVA + LUMI!", 0xFFFFEA88, true, true);
                }
                PersistentField lumi = new PersistentField(GenshinNetworking.ZONE_LINNEA_LUMI, player.getUUID(),
                        "linnea", Element.GEO, pos.x - flat.x * 1.5, pos.y + 1.1, pos.z - flat.z * 1.5,
                        2.5f, 320, 32, stats.totalDef(), def.skillMultiplier() * 0.85, tf);
                ElementalConstructAndProjectileManager.addField(world, lumi, 1);
                GenshinSounds.playCharacterSkill(world, pos, id, Element.GEO, hold);
                PartyManager.grantElementalParticles(player, Element.GEO, 4);
                return true;
            }
            case "nefer" -> {
                // Grants 3 Verdant Mirage triple-Lunar-Bloom strike charges per E!
                data.neferStrikeCharges = 3;
                ci.infusionTicks = 200;
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.25, pos.z, Element.DENDRO, 5.2f, 0.42f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(5.5, 3.2, 5.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.DENDRO,
                            scaling, def.skillMultiplier(), tf, 1.5f, "nefer_e", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.DENDRO, false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z,
                        "☽ VERDANT MIRAGE: 3× TRIPLE LUNAR STRIKES (Hold LMB)!", 0xFF7CFFB8, true, true);
                PartyManager.grantElementalParticles(player, Element.DENDRO, 3);
                return true;
            }
            case "dahlia" -> {
                // Summons short-duration Hydro trampoline platform dealing Hydro DMG & sending anyone airborne once!
                Vec3 pPos = pos.add(flat.scale(2.4));
                PersistentField pad = new PersistentField(GenshinNetworking.ZONE_DAHLIA_PLATFORM, player.getUUID(),
                        "dahlia", Element.HYDRO, pPos.x, pos.y, pPos.z, 2.4f, 160, 20, stats.maxHp(), def.skillMultiplier(), tf);
                ElementalConstructAndProjectileManager.addField(world, pad, 1);
                AbilityVfxEngine.playShockwave(world, pPos.x, pos.y + 0.2, pPos.z, Element.HYDRO, 4.4f, 0.42f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(pPos, 8.0, 3.8, 8.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                            stats.maxHp(), def.skillMultiplier(), tf, 1.5f, "dahlia_e", true, false, false, false);
                }
                GenshinSounds.playCharacterSkill(world, pos, id, Element.HYDRO, false);
                PartyManager.grantElementalParticles(player, Element.HYDRO, 3);
                return true;
            }
            case "durin" -> {
                // Dual-Form Durin E:
                // 1st E -> opens stance window (Press E again = Dark Abyssal Form; Press LMB = Light Pure Form!)
                if (data.durinFormWindowTicks > 0 && data.durinForm == 0) {
                    data.durinForm = 1; // E -> E = Dark / Abyssal Dragon Form!
                    data.durinFormWindowTicks = 280;
                    ci.infusionTicks = 220;
                    AbilityVfxEngine.playBurstPillar(world, pos.x + flat.x * 2.0, pos.y, pos.z + flat.z * 2.0, Element.PYRO, 5.8f, false);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(6.4, 3.5, 6.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                                scaling, def.skillMultiplier() * 1.45, tf, 2.0f, "durin_dark_e", true, false, false, true);
                    }
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z,
                            "🔥 DURIN: DARK ABYSSAL DRAGON FORM (E→E)!", 0xFFFF5577, true, true);
                    GenshinSounds.playCharacterSkill(world, pos, id, Element.PYRO, true);
                    return true;
                } else {
                    data.durinForm = 0;
                    data.durinFormWindowTicks = 120; // 6s window to choose E (Dark) or LMB (Light)!
                    ci.infusionTicks = 160;
                    ci.skillCooldownTicks = 6; // Allow instant 2nd E tap!
                    AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.25, pos.z, Element.PYRO, 4.8f, 0.42f);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(5.4, 3.2, 5.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                                scaling, def.skillMultiplier() * 0.85, tf, 1.0f, "durin_e_prime", true, false, false, false);
                    }
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z,
                            "🔥 DRAGONHEART: Press [R] Dark Form | [LMB] Light Form!", Element.PYRO.argbColor(), true, true);
                    GenshinSounds.playCharacterSkill(world, pos, id, Element.PYRO, false);
                    PartyManager.grantElementalParticles(player, Element.PYRO, 3);
                    return true;
                }
            }
            case "columbina" -> {
                // Single non-spinning Seraph Halo flying serenely behind Columbina!
                data.columbinaHaloTicks = 500;
                return false; // Let existing Gravity Ripple logic run cleanly!
            }
            default -> {
                return CharacterKitSpecialExecutorPart3.tryCustomSkill(world, player, data, ci, def, stats, hold, holdRatio);
            }
        }
    }

    /** Channeled Hold-E tick for Yelan (translucent blue speed run + mark foes), Kirara (Catbox + wall climb), Lynette (shadow run), Heizou (Declension charge)! */
    public static void handleCustomHoldSkillTick(
            ServerLevel world, ServerPlayer player, PlayerGenshinData data,
            CharacterInstance ci, CharacterDef def, ComputedStats stats) {
        String id = ci.characterId;
        Vec3 pos = player.position();
        Vec3 flat = new Vec3(player.getLookAngle().x, 0, player.getLookAngle().z);
        if (flat.lengthSqr() < 1e-4) flat = new Vec3(0, 0, 1); else flat = flat.normalize();

        if ("yelan".equals(id)) {
            data.yelanLifelineTicks = 14;
            player.addEffect(new MobEffectInstance(MobEffects.SPEED, 16, 4, true, false));
            world.sendParticles(new DustParticleOptions(0x28D4FF, 1.6f), pos.x, pos.y + 0.9, pos.z, 8, 0.35, 0.45, 0.35, 0.02);
            Set<Integer> marked = YELAN_MARKED_MOBS.computeIfAbsent(player.getUUID(), k -> new HashSet<>());
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(3.4, 2.2, 3.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                if (marked.add(mob.getId())) {
                    AuraState ma = GenshinAttachments.getAura(mob);
                    ma.applyYelanMarked(100);
                    ElementalCombatEngine.syncEntityAura(world, mob, ma);
                    GenshinSounds.play(world, mob.getX(), mob.getY() + 0.8, mob.getZ(), SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.PLAYERS, 0.7f, 1.55f);
                }
            }
            PartyManager.syncToClient(player);
        } else if ("kirara".equals(id)) {
            data.kiraraCatboxTicks = 14;
            player.addEffect(new MobEffectInstance(MobEffects.SPEED, 16, 2, true, false));
            // Wall crawling in Catbox form: if facing/touching a solid wall, climb smoothly upward!
            BlockPos wallPos = BlockPos.containing(pos.x + flat.x * 0.75, pos.y + 0.5, pos.z + flat.z * 0.75);
            if (player.horizontalCollision || (!world.getBlockState(wallPos).isAir() && !world.getBlockState(wallPos).canBeReplaced())) {
                AbilityExecutor.launchPlayer(player, flat.x * 0.14, 0.36, flat.z * 0.14);
            }
            // Deal contact Dendro bump DMG!
            double sc = def.extractScalingValue(stats, ci.level);
            double tf = CharacterDef.talentLevelFactor(ci.effectiveSkillTalent());
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(1.9, 1.6, 1.9), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.DENDRO,
                        sc, 0.48, tf, 1.0f, "kirara_box_bump", false, false, false, false);
                // Kirara A1: Urgent Neko Parcel hits stack Shield of Safe Transport (up to 3x)!
                float maxKShd = (float) (14.0 + stats.maxHp() * 0.56);
                GenshinAttachments.getAura(player).stackShield(Element.DENDRO, (float) (2.6 + stats.maxHp() * 0.12), maxKShd, 240, "kirara");
            }
            PartyManager.syncToClient(player);
        } else if ("lynette".equals(id)) {
            data.lynetteShadowTicks = 14;
            player.addEffect(new MobEffectInstance(MobEffects.SPEED, 16, 4, true, false));
            world.sendParticles(new DustParticleOptions(Element.ANEMO.rgbColor(), 1.5f), pos.x, pos.y + 0.8, pos.z, 7, 0.35, 0.4, 0.35, 0.02);
            PartyManager.syncToClient(player);
        } else if ("shikanoin_heizou".equals(id)) {
            // Manual Hold-E Declension charging (+1 stack every 8 ticks up to 4/4 Conviction!)
            data.heizouHoldChargeTicks++;
            if (data.heizouHoldChargeTicks % 8 == 0) {
                int cur = data.gcsim.getStacks("heizou_declension");
                if (cur < 4) {
                    data.gcsim.addStacks("heizou_declension", "shikanoin_heizou", 1, 4);
                    int next = cur + 1;
                    GenshinSounds.play(world, pos.x, pos.y + 1.0, pos.z,
                            SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 0.55f, 1.15f + next * 0.14f);
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.1, pos.z,
                            next >= 4 ? "★ CONVICTION 4/4 MAX!" : ("✦ DECLENSION " + next + "/4"),
                            Element.ANEMO.argbColor(), next >= 4, true);
                }
            }
            world.sendParticles(new DustParticleOptions(Element.ANEMO.rgbColor(), 1.4f), pos.x, pos.y + 1.0, pos.z, 6, 0.45, 0.35, 0.45, 0.02);
            PartyManager.syncToClient(player);
        }
    }

    public static void handleCandaceCounterGuard(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                                 CharacterInstance ci, ComputedStats stats) {
        if ("candace".equals(ci.characterId)) {
            data.candaceHoldShieldTicks = 10;
            float shd = (float) (6.5 + stats.maxHp() * 0.25);
            GenshinAttachments.getAura(player).grantShield(Element.HYDRO, shd, 10, "candace");
            PartyManager.syncToClient(player);
        }
    }

    // ==================== 3. CUSTOM ELEMENTAL BURSTS (TAP & HOLD) ====================

    public static boolean tryCustomBurst(
            ServerLevel world, ServerPlayer player, PlayerGenshinData data,
            CharacterInstance ci, CharacterDef def, ComputedStats stats, boolean holdBurst) {
        String id = ci.characterId;
        double scaling = def.extractScalingValue(stats, ci.level);
        double tf = CharacterDef.talentLevelFactor(ci.effectiveBurstTalent());
        Vec3 pos = player.position();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        if (flat.lengthSqr() < 1e-4) flat = new Vec3(0, 0, 1); else flat = flat.normalize();
        float yaw = (float) Math.toRadians(-player.getYRot());

        switch (id) {
            case "ayaka" -> {
                // Kamisato Art: Soumetsu — big traveling Cryo spiral spinning swirl!
                // Treats BOTH solid blocks AND enemies as obstacles (stops & grinds into foes!),
                // slightly knocking enemies back EXCEPT when Frozen or Bosses!
                Vec3 startPos = pos.add(flat.scale(1.65));
                PersistentField swirl = new PersistentField(GenshinNetworking.ZONE_AYAKA_SOUMETSU, player.getUUID(),
                        "ayaka", Element.CRYO, startPos.x, pos.y, startPos.z,
                        3.2f, 100, 5, scaling, def.burstMultiplier(), tf);
                swirl.vx = flat.x * 0.24;
                swirl.vz = flat.z * 0.24;
                swirl.yawDeg = player.getYRot();
                ElementalConstructAndProjectileManager.addField(world, swirl, 1);
                ElementalCombatEngine.freezeWaterLayerAround(world, startPos.x, pos.y, startPos.z, 3);
                AbilityVfxEngine.playShockwave(world, startPos.x, pos.y + 0.3, startPos.z, Element.CRYO, 4.6f, 0.48f);
                GenshinNetworking.broadcastPopup(world, startPos.x, pos.y + 2.8, startPos.z,
                        "❄ KAMISATO ART: SOUMETSU!", Element.CRYO.argbColor(), true, true);
                return true;
            }
            case "shenhe" -> {
                // Big visible Cryo magic circle AoE indicator pulsing Cryo DoT + Cryo/Phys RES shred!
                Vec3 c = pos.add(flat.scale(3.0));
                PersistentField field = new PersistentField(GenshinNetworking.ZONE_SHENHE_BURST, player.getUUID(),
                        "shenhe", Element.CRYO, c.x, pos.y, c.z, 7.6f, 240, 28, scaling, def.burstMultiplier() * 0.45, tf);
                ElementalConstructAndProjectileManager.addField(world, field, 1);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(c, 15.0, 5.0, 15.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, def.burstMultiplier(), tf, 2.0f, "shenhe_q_init", true, false, true, false);
                }
                GenshinNetworking.broadcastPopup(world, c.x, pos.y + 2.5, c.z, "❄ DIVINE MAIDEN'S DELIVERANCE!", Element.CRYO.argbColor(), true, true);
                return true;
            }
            case "yelan" -> {
                // Initial burst: big Hydro threads shooting diagonally up + big Hydro AoE circle below + floating self-spinning Dice!
                data.yelanDiceTicks = 300;
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.YELAN_ULT_THREADS,
                        pos.x, pos.y + 0.15, pos.z, yaw, 0f, 7.4f, 0.90f, Element.HYDRO.rgbColor(), 0);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(7.5, 4.5, 7.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                            stats.maxHp(), def.burstMultiplier(), tf, 2.0f, "yelan_q_init", true, false, true, false);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.5, pos.z, "🎲 EXQUISITE THROW!", Element.HYDRO.argbColor(), true, true);
                return true;
            }
            case "sayu" -> {
                // ONLY ONE static Muji-Muji Daruma doll (no player-following duplicate!)
                Vec3 dPos = pos.add(flat.scale(2.2));
                PersistentField daruma = new PersistentField(GenshinNetworking.ZONE_SAYU_DARUMA, player.getUUID(),
                        "sayu", Element.ANEMO, dPos.x, pos.y, dPos.z, 5.8f, 240, 30, scaling, def.burstMultiplier() * 0.52, tf);
                ElementalConstructAndProjectileManager.addField(world, daruma, 1);
                PartyManager.healEntireParty(player, (float) (3.0 + stats.totalAtk() * 0.25 * (1.0 + stats.healingBonus())), false);
                GenshinNetworking.broadcastPopup(world, dPos.x, pos.y + 2.2, dPos.z, "✦ MUJI-MUJI DARUMA!", Element.ANEMO.argbColor(), true, true);
                return true;
            }
            case "kujou_sara" -> {
                // Static wings behind Sara + central Electro lightning bolt -> expanding 4× diagonal X-cross lightning waves!
                data.saraWingsTicks = 100;
                Vec3 center = pos.add(flat.scale(4.5));
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SARA_LIGHTNING_PILLAR,
                        center.x, pos.y, center.z, 0f, 0f, 3.8f, 0.65f, Element.ELECTRO.rgbColor(), 1);
                GenshinSounds.play(world, center.x, pos.y + 1.0, center.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.95f, 1.0f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center, 9.0, 5.5, 9.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, def.burstMultiplier(), tf, 2.0f, "sara_titanbreaker", true, false, true, false);
                }
                SARA_Q_CENTER.put(player.getUUID(), new Vec3(center.x, pos.y, center.z));
                SARA_Q_WAVE.put(player.getUUID(), 1);
                SARA_Q_TIMER.put(player.getUUID(), 8);
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.6, center.z, "⚡ KOUKOU SENDOU!", Element.ELECTRO.argbColor(), true, true);
                return true;
            }
            case "thoma" -> {
                data.gcsim.setStatus("thoma_q_active", "thoma", ci.constellation >= 2 ? 360 : 300);
                GenshinAttachments.getAura(player).grantShield(Element.PYRO, (float) (6.5 + stats.maxHp() * 0.22), 300, "thoma");
                AbilityVfxEngine.playShieldDome(world, player, Element.PYRO, 2.4f);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.25, pos.z, Element.PYRO, 6.2f, 0.48f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(6.4, 3.8, 6.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, def.burstMultiplier() * 0.75, tf, 2.0f, "thoma_q_init", true, false, true, false);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.4, pos.z, "🔥 CRIMSON OOYOROI!", Element.PYRO.argbColor(), true, true);
                return true;
            }
            case "gorou" -> {
                // Removes static E flag & makes player themselves the MOVING center of the glowing Geo buff circle!
                ElementalConstructAndProjectileManager.removeFieldsByOwnerAndKind(world, player.getUUID(), GenshinNetworking.ZONE_GOROU_BANNER);
                data.gorouQMovingTicks = ci.constellation >= 2 ? 240 : 180;
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.2, pos.z, Element.GEO, 6.6f, 0.50f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(6.8, 4.0, 6.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.GEO,
                            stats.totalDef(), def.burstMultiplier(), tf, 2.0f, "gorou_q_init", true, false, true, false);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.4, pos.z, "✦ GENERAL'S GLORY (MOVING AURA)!", Element.GEO.argbColor(), true, true);
                return true;
            }
            case "kuki_shinobu" -> {
                // Like Amber Q, EXCEPT glowing Electro knives erupt UPWARD from ground at slightly randomized angles!
                Vec3 center = pos.add(flat.scale(4.2));
                int dur = player.getHealth() <= player.getMaxHealth() * 0.50f ? 70 : 42;
                PersistentField knives = new PersistentField(GenshinNetworking.ZONE_KUKI_ULT_KNIVES, player.getUUID(),
                        "kuki_shinobu", Element.ELECTRO, center.x, pos.y, center.z, 5.4f, dur, 6, stats.maxHp(), def.burstMultiplier() * 0.35, tf);
                ElementalConstructAndProjectileManager.addField(world, knives, 1);
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.4, center.z, "⚡ KARIYAMA RITE!", Element.ELECTRO.argbColor(), true, true);
                return true;
            }
            case "shikanoin_heizou" -> {
                // Sends big spinning Anemo ball that explodes on 1st hit & pulls enemies inward once!
                HomingProjectile vac = new HomingProjectile(
                        ProjectileKind.HEIZOU_VACUUM, player.getUUID(), "shikanoin_heizou", Element.ANEMO,
                        eye.x + look.x * 1.1, eye.y - 0.1, eye.z + look.z * 1.1,
                        look.x * 0.95, look.y * 0.95, look.z * 0.95,
                        scaling, def.burstMultiplier(), tf, 2.0f, true, 32);
                ElementalConstructAndProjectileManager.spawnProjectile(world, vac);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.3, pos.z, "✦ WINDMUSTER KICK!", Element.ANEMO.argbColor(), true, true);
                return true;
            }
            case "kirara" -> {
                // Initial parcel deals 1x Dendro AoE, then scatters 6 Dendro ball mines around Q center!
                Vec3 center = pos.add(flat.scale(3.6));
                AbilityVfxEngine.playShockwave(world, center.x, pos.y + 0.3, center.z, Element.DENDRO, 5.8f, 0.50f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center, 11.0, 4.5, 11.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.DENDRO,
                            scaling, def.burstMultiplier() * 0.72, tf, 2.0f, "kirara_q_init", true, false, true, true);
                }
                for (int i = 0; i < 6; i++) {
                    double ang = (Math.PI * 2.0 * i) / 6.0 + 0.25;
                    double rad = 2.6 + (i % 2) * 1.3;
                    PersistentField mine = new PersistentField(GenshinNetworking.ZONE_KIRARA_MINE, player.getUUID(),
                            "kirara", Element.DENDRO, center.x + Math.cos(ang) * rad, pos.y, center.z + Math.sin(ang) * rad,
                            1.2f, 240, 20, scaling, def.burstMultiplier() * 0.35, tf);
                    ElementalConstructAndProjectileManager.addField(world, mine, 12);
                }
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.4, center.z, "✦ SURPRISE DISPATCH (6 MINES)!", Element.DENDRO.argbColor(), true, true);
                return true;
            }
            case "kazuha" -> {
                // Huge Autumn Whirlwind perimeter wall with flying glowing maples!
                PersistentField wall = new PersistentField(GenshinNetworking.ZONE_KAZUHA_ULT_WALL, player.getUUID(),
                        "kazuha", Element.ANEMO, pos.x, pos.y, pos.z, 8.6f, 160, 32, scaling, def.burstMultiplier() * 0.48, tf);
                ElementalConstructAndProjectileManager.addField(world, wall, 1);
                if (ci.constellation >= 6) ci.infusionTicks = Math.max(ci.infusionTicks, 100);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(8.8, 5.0, 8.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, def.burstMultiplier(), tf, 2.0f, "kazuha_q_init", true, false, true, false);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.6, pos.z, "🍁 KAZUHA SLASH!", Element.ANEMO.argbColor(), true, true);
                return true;
            }
            case "yoimiya" -> {
                // Applies fiery glowing Aurous Blaze fire-flower mark on enemies hit by Burst!
                Vec3 center = pos.add(flat.scale(5.0));
                AbilityVfxEngine.playBurstPillar(world, center.x, pos.y, center.z, Element.PYRO, 6.8f, true);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center, 13.0, 5.0, 13.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, def.burstMultiplier(), tf, 2.0f, "yoimiya_q", true, false, true, false);
                    AuraState ma = GenshinAttachments.getAura(mob);
                    ma.applyYoimiyaBlaze(220, player.getUUID(), scaling, tf);
                    ElementalCombatEngine.syncEntityAura(world, mob, ma);
                }
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.5, center.z, "✿ RYUUKIN SAXIFRAGE!", Element.PYRO.argbColor(), true, true);
                return true;
            }
            case "yae_miko" -> {
                // 1 initial giant sky bolt + sequential sky bolts for EVERY consumed Sesshou Sakura totem!
                int consumed = 0;
                var it = data.deployables.iterator();
                while (it.hasNext()) {
                    if (it.next().kind.startsWith("sakura_yae_")) { it.remove(); consumed++; }
                }
                ci.skillCharges = SkillKitRules.maxSkillCharges("yae_miko", ci.constellation);
                Vec3 center = pos.add(flat.scale(5.2));
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SARA_LIGHTNING_PILLAR,
                        center.x, pos.y, center.z, 0f, 0f, 4.4f, 0.70f, Element.ELECTRO.rgbColor(), 1);
                GenshinSounds.play(world, center.x, pos.y + 1.0, center.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.95f, 1.05f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center, 11.0, 6.0, 11.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, def.burstMultiplier() * 0.70, tf, 2.0f, "yae_q_init", true, false, true, false);
                }
                if (consumed > 0) {
                    YAE_Q_CENTER.put(player.getUUID(), new Vec3(center.x, pos.y, center.z));
                    YAE_Q_BOLTS_LEFT.put(player.getUUID(), consumed);
                    YAE_Q_TIMER.put(player.getUUID(), 8);
                }
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.6, center.z,
                        "⚡ TENKO KENSHIN (+" + consumed + " TOTEM BOLTS)!", Element.ELECTRO.argbColor(), true, true);
                return true;
            }
            case "ayato" -> {
                // Big Hydro circle AoE + Hydro lotus VFX on every enemy hit!
                Vec3 center = pos.add(flat.scale(3.0));
                PersistentField garden = new PersistentField(GenshinNetworking.ZONE_AYATO_BURST, player.getUUID(),
                        "ayato", Element.HYDRO, center.x, pos.y, center.z, 9.2f, 360, 14, scaling, def.burstMultiplier() * 0.35, tf);
                ElementalConstructAndProjectileManager.addField(world, garden, 1);
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.6, center.z, "💧 KAMISATO ART: SUIYUU!", Element.HYDRO.argbColor(), true, true);
                return true;
            }
            case "mizuki" -> {
                // Summons floating Mini Baku Anemo Cloud throwing homing Anemo bolts!
                Vec3 cPos = pos.add(flat.scale(2.8));
                PersistentField cloud = new PersistentField(GenshinNetworking.ZONE_MIZUKI_CLOUD, player.getUUID(),
                        "mizuki", Element.ANEMO, cPos.x, pos.y, cPos.z, 6.5f, 240, 22, scaling, def.burstMultiplier() * 0.55, tf);
                ElementalConstructAndProjectileManager.addField(world, cloud, 1);
                PartyManager.healEntireParty(player, (float) (2.5 + stats.em() * 0.008 * (1.0 + stats.healingBonus())), false);
                GenshinNetworking.broadcastPopup(world, cPos.x, pos.y + 2.4, cPos.z, "☁ MINI BAKU THERAPY!", Element.ANEMO.argbColor(), true, true);
                return true;
            }
            case "collei" -> {
                // Cuilein-Anbar green circle ticking 2x faster (12 ticks), popping up at random spot per tick!
                Vec3 cPos = pos.add(flat.scale(3.6));
                PersistentField kitty = new PersistentField(GenshinNetworking.ZONE_COLLEI_BURST, player.getUUID(),
                        "collei", Element.DENDRO, cPos.x, pos.y, cPos.z, 5.4f, 180, 12, scaling, def.burstMultiplier() * 0.38, tf);
                ElementalConstructAndProjectileManager.addField(world, kitty, 1);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(cPos, 10.8, 4.5, 10.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.DENDRO,
                            scaling, def.burstMultiplier() * 0.65, tf, 2.0f, "collei_q_init", true, false, true, false);
                }
                GenshinNetworking.broadcastPopup(world, cPos.x, pos.y + 2.3, cPos.z, "✦ TRUMP-CARD KITTY!", Element.DENDRO.argbColor(), true, true);
                return true;
            }
            case "dori" -> {
                // Summons Jinni Teapot connected to player via continuous Electro chain lightning tether damaging touching foes!
                Vec3 tPos = pos.add(flat.scale(2.8));
                PersistentField pot = new PersistentField(GenshinNetworking.ZONE_DORI_TEAPOT, player.getUUID(),
                        "dori", Element.ELECTRO, tPos.x, pos.y, tPos.z, 1.5f, 240, 14, scaling, def.burstMultiplier() * 0.42, tf);
                pot.stateFlags = player.getId();
                ElementalConstructAndProjectileManager.addField(world, pot, 1);
                GenshinNetworking.broadcastPopup(world, tPos.x, pos.y + 2.2, tPos.z, "⚡ JINNI LIGHTNING TETHER!", Element.ELECTRO.argbColor(), true, true);
                return true;
            }
            case "layla" -> {
                // Visible Cryo circle AoE indicator + Celestial Dreamsphere launching homing Cryo Starlight Slugs!
                Vec3 cPos = pos.add(flat.scale(3.2));
                PersistentField sphere = new PersistentField(GenshinNetworking.ZONE_LAYLA_BURST, player.getUUID(),
                        "layla", Element.CRYO, cPos.x, pos.y, cPos.z, 7.2f, 240, 22, stats.maxHp(), def.burstMultiplier() * 0.38, tf);
                ElementalConstructAndProjectileManager.addField(world, sphere, 1);
                GenshinNetworking.broadcastPopup(world, cPos.x, pos.y + 2.5, cPos.z, "✦ CELESTIAL DREAMSPHERE!", Element.CRYO.argbColor(), true, true);
                return true;
            }
            case "tighnari" -> {
                // NOT instant: 12 Dendro tracing arrows fan outward from bow then curve & home onto enemies!
                Vec3 right = new Vec3(-look.z, 0, look.x);
                if (right.lengthSqr() < 1e-4) right = new Vec3(1, 0, 0); else right = right.normalize();
                for (int i = 0; i < 12; i++) {
                    double spread = ((i % 6) - 2.5) * 0.38;
                    double up = 0.25 + (i / 6) * 0.25;
                    HomingProjectile arrow = new HomingProjectile(
                            ProjectileKind.TIGHNARI_ARROW, player.getUUID(), "tighnari", Element.DENDRO,
                            eye.x + look.x * 0.8, eye.y - 0.05, eye.z + look.z * 0.8,
                            look.x * 0.45 + right.x * spread, up, look.z * 0.45 + right.z * spread,
                            scaling, def.burstMultiplier() * 0.16, tf, 1.0f, true, 65);
                    arrow.riseTicks = 6 + (i % 4) * 2;
                    arrow.speed = 1.02;
                    ElementalConstructAndProjectileManager.spawnProjectile(world, arrow);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.4, pos.z, "✦ TANGLEVINE SHAFT ×12!", Element.DENDRO.argbColor(), true, true);
                return true;
            }
            case "cyno" -> {
                // Enters 18s Pactsworn Pathclearer + starts periodic golden Endseer Eye screen overlay!
                ci.infusionTicks = 360;
                data.cynoEndseerCdTicks = 60; // First golden eye in 3s, then every 4s!
                data.cynoEndseerTicks = 0;
                AbilityVfxEngine.playBurstPillar(world, pos.x, pos.y, pos.z, Element.ELECTRO, 6.8f, false);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(7.0, 4.0, 7.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ELECTRO,
                            scaling, def.burstMultiplier() * 0.65, tf, 2.0f, "cyno_q_init", true, false, true, false);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.5, pos.z, "⚡ WOLF'S SWIFTNESS! Watch for Golden Eye -> [R]!", 0xFFFFD866, true, true);
                return true;
            }
            case "wanderer" -> {
                // Q explodes directly ON the target enemy's position (NOT around Wanderer)!
                LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(18.0, 10.0, 18.0), e -> ElementalCombatEngine.canAffectEntity(player, e))
                        .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
                Vec3 dst = target != null ? target.position() : pos.add(flat.scale(7.5));
                AbilityVfxEngine.playVortex(world, dst.x, dst.y, dst.z, Element.ANEMO, 6.8f, 0.72f);
                AbilityVfxEngine.playBurstPillar(world, dst.x, dst.y, dst.z, Element.ANEMO, 6.8f, true);
                for (int hit = 0; hit < 5; hit++) {
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(dst, 13.0, 5.5, 13.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                                scaling, def.burstMultiplier() * 0.28, tf, hit == 0 ? 2.0f : 0f, "wanderer_q_" + hit, hit == 0, false, true, false);
                    }
                }
                GenshinNetworking.broadcastPopup(world, dst.x, dst.y + 2.6, dst.z, "✦ FIVE CEREMONIAL PLAYS!", Element.ANEMO.argbColor(), true, true);
                return true;
            }
            case "alhaitham" -> {
                // Glowing octagonal emerald prism cylinder firing random intersecting Dendro laser slashes!
                int mirrors = data.gcsim.getStacks("alhaitham_mirrors");
                int waves = 4 + mirrors * 2;
                data.gcsim.setStacks("alhaitham_mirrors", "alhaitham", Math.max(0, 3 - mirrors), 3);
                data.alhaithamMirrorCount = data.gcsim.getStacks("alhaitham_mirrors");
                if (data.alhaithamMirrorCount > 0) ci.infusionTicks = Math.max(ci.infusionTicks, 200);
                Vec3 center = pos.add(flat.scale(3.6));
                PersistentField oct = new PersistentField(GenshinNetworking.ZONE_ALHAITHAM_OCTAGON, player.getUUID(),
                        "alhaitham", Element.DENDRO, center.x, pos.y, center.z, 6.4f, waves * 5 + 6, 5, scaling, def.burstMultiplier() * 0.25, tf);
                ElementalConstructAndProjectileManager.addField(world, oct, 1);
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.8, center.z, "✦ FETTERS OF PHENOMENA!", Element.DENDRO.argbColor(), true, true);
                return true;
            }
            case "dehya" -> {
                // Forced series of blazing punches with Pyro explosions per hit -> automatically re-casts Fiery Sanctum E on finish!
                data.dehyaFlurryTicks = 80; // 4.0s forced flurry!
                data.dehyaFlurryHitsLeft = 8;
                data.dehyaFlurryCdTicks = 2;
                ElementalConstructAndProjectileManager.removeFieldsByOwnerAndKind(world, player.getUUID(), GenshinNetworking.ZONE_DEHYA_SANCTUM);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.5, pos.z, "🔥 LEONINE BITE FLURRY!", Element.PYRO.argbColor(), true, true);
                return true;
            }
            case "lynette" -> {
                // Summons giant Bogglecat Hat taunting foes & firing homing Anemo/absorbed shots!
                Vec3 hPos = pos.add(flat.scale(3.2));
                PersistentField hat = new PersistentField(GenshinNetworking.ZONE_LYNETTE_HAT, player.getUUID(),
                        "lynette", Element.ANEMO, hPos.x, pos.y, hPos.z, 6.0f, 240, 26, scaling, def.burstMultiplier() * 0.52, tf);
                ElementalConstructAndProjectileManager.addField(world, hat, 1);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(hPos, 11.0, 4.5, 11.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, def.burstMultiplier() * 0.65, tf, 2.0f, "lynette_q_init", true, false, true, false);
                }
                GenshinNetworking.broadcastPopup(world, hPos.x, pos.y + 2.4, hPos.z, "🎩 BOGGLECAT BOX!", Element.ANEMO.argbColor(), true, true);
                return true;
            }
            case "freminet" -> {
                // Summons Pers mechanical Penguin model during Q + resets E CD immediately!
                data.freminetPersTicks = 200;
                data.freminetPressureHits = 0;
                ci.skillCooldownTicks = 0;
                ci.infusionTicks = 200;
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.25, pos.z, Element.CRYO, 5.8f, 0.45f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(6.0, 3.8, 6.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                            scaling, def.burstMultiplier(), tf, 2.0f, "freminet_q", true, false, true, true);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.4, pos.z, "🐧 SHADOWHUNTER'S AMBUSH! (E Reset!)", Element.CRYO.argbColor(), true, true);
                return true;
            }
            case "charlotte" -> {
                // Visible Cryo circle area with hovering Kameras rapidly flashing & dealing Cryo every tick!
                PersistentField field = new PersistentField(GenshinNetworking.ZONE_CHARLOTTE_BURST, player.getUUID(),
                        "charlotte", Element.CRYO, pos.x, pos.y, pos.z, 6.4f, 120, 14, scaling, def.burstMultiplier() * 0.35, tf);
                ElementalConstructAndProjectileManager.addField(world, field, 1);
                PartyManager.healEntireParty(player, (float) (4.0 + stats.totalAtk() * 0.35 * (1.0 + stats.healingBonus())), false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.5, pos.z, "📷 STILL PHOTO VERITE!", Element.CRYO.argbColor(), true, true);
                return true;
            }
            case "lyney" -> {
                // Transforms into his crawling Grin-Malkin Cat Hat for 3.0s dealing periodic Pyro AoE, then pops back in firework boom!
                data.lyneyHatCrawlTicks = 60;
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.4, pos.z, "🎩 MIRACLE PARADE HAT!", Element.PYRO.argbColor(), true, true);
                return true;
            }
            case "neuvillette" -> {
                // O Tides, I Have Returned: massive Hydro surge + spawns 6 Sourcewater Droplets!
                Vec3 center = pos.add(flat.scale(4.5));
                AbilityVfxEngine.playBurstPillar(world, center.x, pos.y, center.z, Element.HYDRO, 8.2f, false);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(center, 16.0, 6.0, 16.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                            stats.maxHp(), def.burstMultiplier(), tf, 2.0f, "neuvillette_q", true, false, true, false);
                }
                for (int i = 0; i < 6; i++) {
                    double a = (Math.PI * 2.0 * i) / 6.0;
                    ElementalConstructAndProjectileManager.spawnPickup(world, PickupKind.SOURCEWATER_DROPLET, player.getUUID(),
                            pos.x + Math.cos(a) * 3.0, pos.y + 0.1, pos.z + Math.sin(a) * 3.0, 300);
                }
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.6, center.z, "💧 O TIDES, I HAVE RETURNED (+6 DROPLETS)!", Element.HYDRO.argbColor(), true, true);
                return true;
            }
            case "sigewinne" -> {
                // Growing Hydro Syringe throwing expanding heart rings across sweeping waves!
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SIGEWINNE_HEART_RINGS,
                        pos.x + flat.x * 1.2, pos.y + 1.1, pos.z + flat.z * 1.2, yaw, 0f, 11.0f, 2.4f, 0x7CEBFF, 0);
                for (int w = 0; w < 5; w++) {
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(pos.add(flat.scale(5.5)), 11.0, 4.5, 11.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.HYDRO,
                                stats.maxHp(), def.burstMultiplier() * 0.28, tf, w == 0 ? 2.0f : 1.0f, "sigewinne_q_" + w, true, false, true, false);
                    }
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.4, pos.z, "💗 SUPER SATURATED SYRINGING!", 0xFFFF99CC, true, true);
                return true;
            }
            case "emilie" -> {
                // Upgrades single Lumidouce Case to Lv.3 raining big falling Dendro sky strikes on ground!
                Vec3 cPos = pos.add(flat.scale(2.8));
                PersistentField emCase = new PersistentField(GenshinNetworking.ZONE_EMILIE_CASE, player.getUUID(),
                        "emilie", Element.DENDRO, cPos.x, pos.y, cPos.z, 2.6f, 80, 12, scaling, def.burstMultiplier() * 0.45, tf);
                emCase.stateFlags = 3; // Lv.3 Sky-Strike mode!
                ElementalConstructAndProjectileManager.addField(world, emCase, 1);
                GenshinNetworking.broadcastPopup(world, cPos.x, pos.y + 2.5, cPos.z, "✦ AROMATIC EXPLICATION (SKY STRIKES)!", Element.DENDRO.argbColor(), true, true);
                return true;
            }
            case "ororon" -> {
                // Black spikey Electro orb spreading 3 spinning Electro lightning cones around!
                Vec3 cPos = pos.add(flat.scale(4.2));
                PersistentField orb = new PersistentField(GenshinNetworking.ZONE_ORORON_ULT, player.getUUID(),
                        "ororon", Element.ELECTRO, cPos.x, pos.y, cPos.z, 6.8f, 180, 18, scaling, def.burstMultiplier() * 0.36, tf);
                ElementalConstructAndProjectileManager.addField(world, orb, 1);
                GenshinNetworking.broadcastPopup(world, cPos.x, pos.y + 2.6, cPos.z, "⚡ DARK VOICES ECHO!", Element.ELECTRO.argbColor(), true, true);
                return true;
            }
            case "ifa" -> {
                // Explodes directly ON hit position & pulls/groups enemies inward once!
                LivingEntity target = world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(18.0, 8.0, 18.0), e -> ElementalCombatEngine.canAffectEntity(player, e))
                        .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
                Vec3 dst = target != null ? target.position() : pos.add(flat.scale(7.5));
                AbilityVfxEngine.playVortex(world, dst.x, dst.y, dst.z, Element.ANEMO, 7.0f, 0.65f);
                AbilityVfxEngine.playShockwave(world, dst.x, dst.y + 0.2, dst.z, Element.ANEMO, 7.0f, 0.50f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(dst, 14.0, 6.0, 14.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    Vec3 pull = dst.subtract(mob.position()).scale(0.55);
                    mob.setDeltaMovement(pull.x, 0.25, pull.z);
                    mob.syncVelocity = true;
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, def.burstMultiplier(), tf, 2.0f, "ifa_q", true, false, true, false);
                }
                GenshinNetworking.broadcastPopup(world, dst.x, dst.y + 2.4, dst.z, "✦ COMPOUND SEDATION FIELD!", Element.ANEMO.argbColor(), true, true);
                return true;
            }
            case "mualani" -> {
                // Giant vibrant Sharky Missile ONLY appears during Ultimate -> flies high, homes from far away, massive Hydro AoE boom!
                HomingProjectile shark = new HomingProjectile(
                        ProjectileKind.MUALANI_SHARK, player.getUUID(), "mualani", Element.HYDRO,
                        pos.x + flat.x * 1.4, pos.y + 1.5, pos.z + flat.z * 1.4,
                        flat.x * 0.42, 0.72, flat.z * 0.42,
                        stats.maxHp(), def.burstMultiplier() * 1.35, tf, 2.0f, true, 90);
                shark.riseTicks = 12;
                ElementalConstructAndProjectileManager.spawnProjectile(world, shark);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.5, pos.z, "🦈 BOOMSHARKA-LAKA LAUNCHED!", Element.HYDRO.argbColor(), true, true);
                return true;
            }
            case "kinich" -> {
                // Summons Pixel Dragon Ajaw flying 3 blocks above periodically firing AoE Dendro laser breath at ground!
                Vec3 aPos = pos.add(flat.scale(3.0));
                PersistentField ajaw = new PersistentField(GenshinNetworking.ZONE_KINICH_AJAW, player.getUUID(),
                        "kinich", Element.DENDRO, aPos.x, pos.y + 3.0, aPos.z, 6.0f, 300, 32, scaling, def.burstMultiplier() * 0.48, tf);
                ElementalConstructAndProjectileManager.addField(world, ajaw, 1);
                GenshinNetworking.broadcastPopup(world, aPos.x, pos.y + 3.5, aPos.z, "🐉 ALMIGHTY DRAGONLORD AJAW!", Element.DENDRO.argbColor(), true, true);
                return true;
            }
            case "mavuika" -> {
                data.mavuikaSunringTicks = 300;
                data.mavuikaBikeTicks = 260;
                data.mavuikaFlyFuel = 50f;
                ci.infusionTicks = 260;
                data.mavuikaBuffTicks = 260;
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.METEOR_IMPACT,
                        pos.x, pos.y, pos.z, yaw, 0f, 9.0f, 1.35f, Element.PYRO.rgbColor(), 98);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(9.2, 5.0, 9.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, def.burstMultiplier() * 1.25, tf, 2.0f, "mavuika_q", true, false, true, true);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.7, pos.z, "☀ HOUR OF BURNING SKIES!", Element.PYRO.argbColor(), true, true);
                return true;
            }
            case "varesa" -> {
                if (!holdBurst && data.varesaPlungeReadyTicks > 0) {
                    // 30-Energy Short Q: jumps HIGH into the air -> brief apex pause -> fast automatic plunge slam!
                    data.varesaPlungeReadyTicks = 0;
                    data.varesaAutoPlungeDelayTicks = 5;
                    data.varesaAutoPlungeActive = false;
                    player.removeEffect(MobEffects.SLOW_FALLING);
                    AbilityExecutor.launchPlayer(player, flat.x * 0.28, 0.96, flat.z * 0.28);
                    AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.3, pos.z, Element.ELECTRO, 4.6f, 0.38f);
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.4, pos.z, "⚡ VOLCANO KABLAM! (30 Energy)", Element.ELECTRO.argbColor(), true, true);
                    return true;
                }
                return false; // Hold Q or normal full Burst executes full nuke!
            }
            case "flins" -> {
                if (!holdBurst && data.flinsMiniBurstReadyTicks > 0) {
                    // 30-Energy Short Q: jumps HIGH into the air -> brief apex pause -> fast automatic plunge
                    // dealing TWO Lunar-Charged instances (2nd in a BIGGER circle with a big glowing Half-Moon texture if kit req met)!
                    data.flinsMiniBurstReadyTicks = 0;
                    data.flinsAutoPlungeDelayTicks = 5;
                    data.flinsAutoPlungeActive = false;
                    player.removeEffect(MobEffects.SLOW_FALLING);
                    AbilityExecutor.launchPlayer(player, flat.x * 0.28, 0.94, flat.z * 0.28);
                    AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.3, pos.z, Element.ELECTRO, 4.6f, 0.38f);
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.4, pos.z, "☽ THUNDEROUS SYMPHONY! (30 Energy)", 0xFFD2A6FF, true, true);
                    return true;
                } else {
                    // Hold Q / Full Burst: multi-hit Lunar-Electro sky lightning strikes (balanced parity!)
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.FLINS_HOLD_LIGHTNING,
                            pos.x + flat.x * 3.0, pos.y, pos.z + flat.z * 3.0, yaw, 0f, 8.0f, 1.15f, 0xC899FF, 0);
                    for (int h = 0; h < 4; h++) {
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                player.getBoundingBox().inflate(8.5, 5.0, 8.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                            ElementalCombatEngine.dealLunarDamage(world, player, data, ci, stats, mob, Element.ELECTRO,
                                    scaling * 0.40 * tf, 0.20, 0xFFD2A6FF);
                        }
                    }
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.6, pos.z, "☽ COMETH THE NIGHT (LUNAR LIGHTNING ×4)!", 0xFFD2A6FF, true, true);
                    return true;
                }
            }
            case "anastasya" -> {
                if (holdBurst) {
                    data.anastasyaMode = 2;
                    data.anastasyaStellarRemaining = 2;
                    data.anastasyaModeTicks = 300;
                    ci.infusionTicks = 300;
                    AbilityVfxEngine.playBurstPillar(world, pos.x, pos.y, pos.z, Element.CRYO, 8.6f, true);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(9.0, 5.0, 9.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                                scaling, def.burstMultiplier() * 1.25, tf, 2.0f, "anastasya_q_onfield", true, false, true, false);
                    }
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.6, pos.z, "❄ ON-FIELD SOVEREIGN! Trigger 2 Stellar to Swap!", 0xFF99EAFF, true, true);
                } else {
                    data.anastasyaMode = 1;
                    data.anastasyaStellarRemaining = 2;
                    data.anastasyaModeTicks = 320;
                    PersistentField spire = new PersistentField(GenshinNetworking.ZONE_ANASTASYA_SPIRE, player.getUUID(),
                            "anastasya", Element.CRYO, pos.x + flat.x * 3.0, pos.y, pos.z + flat.z * 3.0, 7.6f, 280, 22, scaling, def.burstMultiplier() * 0.48, tf);
                    ElementalConstructAndProjectileManager.addField(world, spire, 1);
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.6, pos.z, "❄ OFF-FIELD SOVEREIGN! Swap Off -> 2 Stellar to Return!", 0xFF99EAFF, true, true);
                }
                return true;
            }
            case "odette" -> {
                // Keqing-style rapid Cryo mirror slashes + Cryo Infusion!
                ci.infusionTicks = 240;
                Vec3 center = pos.add(flat.scale(3.0));
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SKIRK_RAPID_SLASHES,
                        center.x, pos.y + 1.2, center.z, yaw, 0f, 7.2f, 1.0f, Element.CRYO.rgbColor(), 1);
                for (int s = 0; s < 6; s++) {
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(center, 14.0, 5.5, 14.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.CRYO,
                                scaling, def.burstMultiplier() * 0.25, tf, s == 0 ? 2.0f : 0f, "odette_q_" + s, s == 0, false, true, false);
                    }
                }
                GenshinNetworking.broadcastPopup(world, center.x, pos.y + 2.5, center.z, "❄ BALLAD OF FROZEN MIRRORS!", Element.CRYO.argbColor(), true, true);
                return true;
            }
            case "vesna" -> {
                // Flashy staggered 6-wave back-to-back Anemo & Stellar Swirl Tempest + grants Anemo/Stellar Swirl Infusion & primes Special E!
                ci.infusionTicks = Math.max(ci.infusionTicks, 280);
                data.vesnaStellarInfusionTicks = Math.max(data.vesnaStellarInfusionTicks, 280);
                data.vesnaSpecialEReadyTicks = Math.max(data.vesnaSpecialEReadyTicks, 200);
                AbilityVfxEngine.playVortex(world, pos.x, pos.y, pos.z, Element.ANEMO, 8.8f, 0.95f);
                AbilityVfxEngine.playBurstPillar(world, pos.x, pos.y, pos.z, Element.ANEMO, 8.8f, false);
                // Immediate Wave 1 + 5 staggered back-to-back follow-up waves (6 total hits cascading every 4 ticks!)
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(9.0, 5.5, 9.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.ANEMO,
                            scaling, def.burstMultiplier() * 0.36, tf, 2.0f, "vesna_q_init", true, false, true, false);
                }
                PersistentField storm = new PersistentField(GenshinNetworking.ZONE_VESNA_STORM, player.getUUID(),
                        "vesna", Element.ANEMO, pos.x, pos.y, pos.z, 8.6f, 21, 4, scaling, def.burstMultiplier() * 0.34, tf);
                storm.stateFlags = 1; // Burst 6-wave staggered back-to-back tempest!
                ElementalConstructAndProjectileManager.addField(world, storm, 1);
                PartyManager.healEntireParty(player, (float) (3.5 + stats.em() * 0.012 * (1.0 + stats.healingBonus())), false);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.6, pos.z,
                        "✦ VERNAL STELLAR TEMPEST ×6 · SPECIAL E PRIMED!", 0xFF98FFEE, true, true);
                return true;
            }
            case "aino" -> {
                // Visible Hydro circle DoT zone!
                Vec3 cPos = pos.add(flat.scale(3.0));
                PersistentField zone = new PersistentField(GenshinNetworking.ZONE_AINO_BURST, player.getUUID(),
                        "aino", Element.HYDRO, cPos.x, pos.y, cPos.z, 6.8f, 260, 22, stats.maxHp(), def.burstMultiplier() * 0.42, tf);
                ElementalConstructAndProjectileManager.addField(world, zone, 1);
                GenshinNetworking.broadcastPopup(world, cPos.x, pos.y + 2.4, cPos.z, "💧 PRECISION HYDRONIC COOLER!", Element.HYDRO.argbColor(), true, true);
                return true;
            }
            case "durin" -> {
                // Distinct Ultimates AND persistent OFF-FIELD Dragon companions for Dark Abyssal Form (Single-Target) vs Light Pure Form (AoE)!
                int form = data.durinForm;
                if (form == 1) {
                    // DARK ABYSSAL FORM Q: massive Melt/Vaporize Abyssal-Pyro impact + 16s OFF-FIELD SINGLE-TARGET Pyro dragon companion!
                    AbilityVfxEngine.playBurstPillar(world, pos.x + flat.x * 3.0, pos.y, pos.z + flat.z * 3.0, Element.PYRO, 8.8f, true);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(9.2, 5.0, 9.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                                scaling, def.burstMultiplier() * 0.95, tf, 2.0f, "durin_dark_q_init", true, false, true, true);
                    }
                    PersistentField darkCompanion = new PersistentField(GenshinNetworking.ZONE_DURIN_ULT_DARK, player.getUUID(),
                            "durin", Element.PYRO, pos.x, pos.y + 1.5, pos.z, 16.0f, 320, 24, scaling, def.burstMultiplier() * 0.68, tf);
                    ElementalConstructAndProjectileManager.addField(world, darkCompanion, 1);
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.7, pos.z,
                            "🔥 DARK DRAGON: OFF-FIELD SINGLE-TARGET PYRO (16s)!", 0xFFFF4466, true, true);
                } else {
                    // LIGHT PURE FORM Q: blazing radiant Pyro RES-Shred Domain + 16s OFF-FIELD AoE Pyro dragon companion!
                    AbilityVfxEngine.playFieldCircle(world, pos.x, pos.y, pos.z, Element.PYRO, 8.8f, 1.3f);
                    data.gcsim.putMod(new GcsimBuffEngine.TimedMod("durin_light_q", "durin", true, false, null,
                            GcsimBuffEngine.AttackKind.ANY, 320).dmgBonus(0.32).atkPct(0.25));
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(9.2, 5.0, 9.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        AuraState ma = GenshinAttachments.getAura(mob);
                        ma.applyNamedResShred("durin_light", Element.PYRO, 0.30, 260);
                        ma.applyNamedResShred("durin_light", Element.ELECTRO, 0.30, 260);
                        ma.applyNamedResShred("durin_light", Element.ANEMO, 0.30, 260);
                        ma.applyNamedResShred("durin_light", Element.GEO, 0.30, 260);
                        ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                                scaling, def.burstMultiplier() * 0.85, tf, 2.0f, "durin_light_q", true, false, true, false);
                    }
                    PersistentField lightCompanion = new PersistentField(GenshinNetworking.ZONE_DURIN_ULT_LIGHT, player.getUUID(),
                            "durin", Element.PYRO, pos.x, pos.y + 1.5, pos.z, 14.0f, 320, 26, scaling, def.burstMultiplier() * 0.44, tf);
                    ElementalConstructAndProjectileManager.addField(world, lightCompanion, 1);
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.7, pos.z,
                            "☀ LIGHT DRAGON: OFF-FIELD AoE PYRO + -30% RES (16s)!", 0xFFFFE088, true, true);
                }
                return true;
            }
            case "nicole" -> {
                // Summons glowing translucent crimson-red phantoms of EVERY Hexerei member in party right on enemy hit positions!
                List<String> hexMembers = new ArrayList<>();
                for (int i = 0; i < 4; i++) {
                    CharacterInstance m = data.getPartyCharacter(i);
                    if (m != null && SpecialQuestBuffs.isHexerei(m.characterId)) hexMembers.add(m.characterId);
                }
                if (hexMembers.isEmpty()) hexMembers.add("nicole");
                List<LivingEntity> mobs = world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(10.0, 5.0, 10.0), e -> ElementalCombatEngine.canAffectEntity(player, e));
                for (int i = 0; i < hexMembers.size(); i++) {
                    Vec3 hitPos = mobs.isEmpty()
                            ? pos.add(Math.cos(i * 1.6) * 3.2, 0.0, Math.sin(i * 1.6) * 3.2)
                            : mobs.get(i % mobs.size()).position();
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.NICOLE_HEX_PHANTOM,
                            hitPos.x, hitPos.y, hitPos.z, yaw + i * 0.9f, 0f, 2.4f, 1.45f, 0xFF3344, i);
                    AbilityVfxEngine.playShockwave(world, hitPos.x, hitPos.y + 0.25, hitPos.z, Element.PYRO, 4.6f, 0.45f);
                }
                boolean hex = SpecialQuestBuffs.isHexereiSecretRiteActive(data);
                data.gcsim.putMod(new GcsimBuffEngine.TimedMod("nicole_q_buff", "nicole", true, false, null,
                        GcsimBuffEngine.AttackKind.ANY, 280).dmgBonus(hex ? 0.35 : 0.24).em(100.0));
                for (LivingEntity mob : mobs) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, ci, stats, Element.PYRO,
                            scaling, def.burstMultiplier() * (0.85 + hexMembers.size() * 0.20), tf, 2.0f, "nicole_q", true, false, true, false);
                }
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.6, pos.z,
                        "✦ UNWRITTEN FATE (" + hexMembers.size() + " HEXEREI PHANTOMS)!", 0xFFFF5566, true, true);
                return true;
            }
            case "columbina" -> {
                data.columbinaHaloTicks = 500;
                return false; // Let Columbina Lunar Domain execute cleanly!
            }
            default -> {
                return CharacterKitSpecialExecutorPart3.tryCustomBurst(world, player, data, ci, def, stats, holdBurst);
            }
        }
    }

    // ==================== 4. SPECIAL ACTION PACKETS (SAYU, KIRARA, NEUVILLETTE, CHASCA, KACHINA, YAE, VESNA, MAVUIKA) ====================

    public static void cancelSayuRoll(ServerPlayer player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        if (data.sayuRollTicks <= 0) return;
        data.sayuRollTicks = 0;
        ServerLevel world = player.level();
        CharacterInstance ci = data.roster.get("sayu");
        if (ci != null) {
            ComputedStats st = data.computeStats(ci);
            AbilityVfxEngine.playVortex(world, player.getX(), player.getY() + 0.3, player.getZ(), data.sayuRollElement, 4.8f, 0.45f);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(5.2, 3.0, 5.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, st, Element.ANEMO,
                        ci.def().extractScalingValue(st, ci.level), 1.65, CharacterDef.talentLevelFactor(ci.effectiveSkillTalent()),
                        1.0f, "sayu_whirlwind_kick", true, false, false, false);
            }
        }
        PartyManager.syncToClient(player);
    }

    public static void onKiraraCatboxJump(ServerPlayer player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        if (data.kiraraCatboxTicks <= 0) return;
        ServerLevel world = player.level();
        var catSet = SoundEvents.CAT_SOUNDS.values().stream().findFirst()
                .map(v -> v.adultSounds()).orElse(SoundEvents.BABY_CAT_SOUND_SET);
        int pick = world.getRandom().nextInt(4);
        var optSnd = switch (pick) {
            case 0 -> catSet.ambientSound();
            case 1 -> catSet.purreowSound();
            case 2 -> catSet.purrSound();
            default -> catSet.begForFoodSound();
        };
        net.minecraft.sounds.SoundEvent snd = optSnd.map(net.minecraft.core.Holder::value).orElse(SoundEvents.FOX_AMBIENT);
        GenshinSounds.play(world, player.getX(), player.getY() + 0.7, player.getZ(), snd, SoundSource.PLAYERS, 0.9f, 0.95f + world.getRandom().nextFloat() * 0.25f);
    }

    public static void tickNeuvilletteCharge(ServerPlayer player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance ci = data.getActiveCharacter();
        if (ci == null || ci.ko || !"neuvillette".equals(ci.characterId)) return;
        ServerLevel world = player.level();

        // If already firing the 3.0s thick Hydro Pump Beam, let the beam tick handle damage!
        if (data.neuvBeamTicks > 0) return;

        // Absorb nearby Sourcewater Droplets (each shaves 20 ticks = 1.0s; 3 droplets = instant fire!)
        int absorbed = ElementalConstructAndProjectileManager.absorbNearbySourcewaterDroplets(world, player, 12.0, 3);
        if (absorbed > 0) {
            data.neuvChargeTicks = Math.min(NEUV_BASE_CHARGE_TICKS, data.neuvChargeTicks + absorbed * NEUV_DROPLET_REDUCTION_TICKS);
            if (absorbed >= 3) data.neuvChargeTicks = NEUV_BASE_CHARGE_TICKS;
            float heal = player.getMaxHealth() * 0.16f * absorbed;
            player.heal(heal);
            ci.currentHp = player.getHealth();
            GenshinSounds.play(world, player.getX(), player.getY() + 1.0, player.getZ(), SoundEvents.AMBIENT_UNDERWATER_ENTER, SoundSource.PLAYERS, 0.8f, 1.35f);
            GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + 2.2, player.getZ(),
                    "💧 Absorbed ×" + absorbed + " Droplets!", Element.HYDRO.argbColor(), false, true);
        }
        data.neuvChargeTicks = Math.min(NEUV_BASE_CHARGE_TICKS, data.neuvChargeTicks + 4);
        if (data.neuvChargeTicks >= NEUV_BASE_CHARGE_TICKS) {
            data.neuvChargeTicks = 0;
            data.neuvBeamTicks = NEUV_BEAM_DURATION_TICKS; // Launch 3.0s thick long Hydro Pump Beam!
            GenshinSounds.play(world, player.getX(), player.getY() + 1.0, player.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.85f, 1.2f);
            GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + 2.3, player.getZ(),
                    "💧 EQUITABLE JUDGMENT!", Element.HYDRO.argbColor(), true, true);
        }
        PartyManager.syncToClient(player);
    }

    public static void tickChascaBulletCharge(ServerPlayer player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance ci = data.getActiveCharacter();
        if (ci == null || ci.ko || !"chasca".equals(ci.characterId) || data.chascaFlightTicks <= 0) return;
        if (data.chascaBulletsLoaded >= 6) return;

        // Collect all party elements (including Chasca's Anemo!)
        List<Element> pool = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            CharacterInstance m = data.getPartyCharacter(i);
            if (m != null) pool.add(m.def().element());
        }
        if (pool.isEmpty()) pool.add(Element.ANEMO);

        Element rolled = pool.get(player.level().getRandom().nextInt(pool.size()));
        int slot = data.chascaBulletsLoaded;
        data.chascaBulletElements |= ((rolled.ordinal() & 0xF) << (slot * 4));
        data.chascaBulletsLoaded++;
        GenshinSounds.play(player.level(), player.getX(), player.getY() + 1.0, player.getZ(),
                SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.55f, 1.15f + slot * 0.08f);
        PartyManager.syncToClient(player);
    }

    public static void fireChascaLoadedVolley(ServerPlayer player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance ci = data.getActiveCharacter();
        if (ci == null || ci.ko || !"chasca".equals(ci.characterId) || data.chascaBulletsLoaded <= 0) return;
        ServerLevel world = player.level();
        int total = data.chascaBulletsLoaded;
        int packed = data.chascaBulletElements;
        data.chascaBulletsLoaded = 0;
        data.chascaBulletElements = 0;

        int firstHalf = Math.min(3, total);
        launchChascaShellBatch(world, player, data, ci, packed, 0, firstHalf);
        if (total > 3) {
            // Queue the remaining 3 bullets after a crisp 6-tick beat (3 then 3 salvo!)
            data.chascaPendingVolleyTicks = 6;
            data.chascaPendingVolleyElems = (packed >>> 12) | ((total - 3) << 16);
        }
        PartyManager.syncToClient(player);
    }

    private static void launchChascaShellBatch(ServerLevel world, ServerPlayer player, PlayerGenshinData data,
                                               CharacterInstance ci, int packedElems, int startIdx, int count) {
        ComputedStats st = data.computeStats(ci);
        double scaling = ci.def().extractScalingValue(st, ci.level);
        double tf = CharacterDef.talentLevelFactor(ci.effectiveSkillTalent());
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 right = new Vec3(-look.z, 0, look.x);
        if (right.lengthSqr() < 1e-4) right = new Vec3(1, 0, 0); else right = right.normalize();
        Element[] vals = Element.values();
        for (int i = 0; i < count; i++) {
            int ord = (packedElems >>> ((startIdx + i) * 4)) & 0xF;
            Element el = (ord >= 0 && ord < vals.length) ? vals[ord] : Element.ANEMO;
            double spread = (i - (count - 1) * 0.5) * 0.45;
            Vec3 sp = eye.add(look.scale(0.95)).add(right.scale(spread));
            HomingProjectile shell = new HomingProjectile(
                    ProjectileKind.CHASCA_SHELL, player.getUUID(), "chasca", el,
                    sp.x, sp.y, sp.z, look.x * 1.15, look.y * 1.15, look.z * 1.15,
                    scaling, 1.35, tf, 1.0f, false, 48);
            shell.speed = 1.22;
            ElementalConstructAndProjectileManager.spawnProjectile(world, shell);
        }
        GenshinSounds.play(world, eye.x, eye.y, eye.z, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 0.8f, 1.35f);
    }

    public static void tickKachinaMountedBounce(ServerPlayer player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance ci = data.getActiveCharacter();
        if (ci == null || ci.ko || !"kachina".equals(ci.characterId) || data.kachinaMountedTicks <= 0) return;
        ServerLevel world = player.level();
        ComputedStats st = data.computeStats(ci);
        double tf = CharacterDef.talentLevelFactor(ci.effectiveSkillTalent());
        AbilityExecutor.launchPlayer(player, player.getLookAngle().x * 0.35, 0.48, player.getLookAngle().z * 0.35);
        AbilityVfxEngine.playShockwave(world, player.getX(), player.getY() + 0.15, player.getZ(), Element.GEO, 4.6f, 0.38f);
        GenshinSounds.play(world, player.getX(), player.getY(), player.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.55f, 1.25f);
        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(4.8, 3.0, 4.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
            ElementalCombatEngine.dealElementalHit(world, player, mob, ci, st, Element.GEO,
                    st.totalDef(), ci.def().skillMultiplier() * 0.95, tf, 1.0f, "kachina_mounted_plunge", true, false, false, true);
        }
    }

    public static void castYaeDirectionalSkill(ServerPlayer player, float moveX, float moveZ) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance ci = data.getActiveCharacter();
        if (ci == null || ci.ko || !"yae_miko".equals(ci.characterId)) {
            AbilityExecutor.castElementalSkill(player, false, 0f);
            return;
        }
        if (ci.skillCharges <= 0 && ci.skillCooldownTicks > 0) return;
        ServerLevel world = player.level();
        ComputedStats st = data.computeStats(ci);
        double scaling = ci.def().extractScalingValue(st, ci.level);
        double tf = CharacterDef.talentLevelFactor(ci.effectiveSkillTalent());

        Vec3 dir;
        if (Math.hypot(moveX, moveZ) > 0.05) {
            dir = new Vec3(moveX, 0.0, moveZ).normalize();
        } else {
            Vec3 l = player.getLookAngle();
            dir = new Vec3(l.x, 0.0, l.z);
            if (dir.lengthSqr() < 1e-4) dir = new Vec3(0, 0, 1); else dir = dir.normalize();
        }
        Vec3 oldPos = player.position();
        AbilityExecutor.launchPlayer(player, dir.x * 1.15, 0.18, dir.z * 1.15);

        ci.skillCharges = Math.max(0, ci.skillCharges - 1);
        if (ci.skillCooldownTicks <= 0) ci.skillCooldownTicks = 80;

        long existing = data.deployables.stream().filter(d -> d.kind.startsWith("sakura_yae_")).count();
        int slotIdx = (int) (existing % 3) + 1;
        double linkMult = 1.0 + Math.min(2, existing) * 0.25;
        String kind = "sakura_yae_" + slotIdx;
        data.deployables.removeIf(d -> kind.equals(d.kind));
        data.deployables.add(new PlayerGenshinData.ActiveDeployable(
                kind, "yae_miko", Element.ELECTRO, oldPos.x, oldPos.y + 0.6, oldPos.z,
                false, 280, 32, scaling, 1.15 * linkMult * tf));
        AbilityVfxEngine.playFieldCircle(world, oldPos.x, oldPos.y, oldPos.z, Element.ELECTRO, 3.2f, 0.65f);
        GenshinSounds.playCharacterSkill(world, oldPos, "yae_miko", Element.ELECTRO, false);
        PartyManager.grantElementalParticles(player, Element.ELECTRO, 1);
        PartyManager.syncToClient(player);
    }

    public static void handleVesnaFlightInput(ServerPlayer player, boolean shiftDown, boolean spaceUp) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance ci = data.getActiveCharacter();
        if (ci == null || ci.ko || !"vesna".equals(ci.characterId)) return;
        if (shiftDown && data.vesnaFlightFuel > 1.0f) {
            if (data.vesnaFlightTicks <= 0) {
                startTemporaryCreativeFlight(player, 0.068f);
            }
            data.vesnaFlightTicks = 12;
            data.vesnaFlightFuel = Math.max(0f, data.vesnaFlightFuel - (spaceUp ? 2.5f : 1.5f));
            if (data.vesnaFlightFuel <= 0.5f) {
                data.vesnaFlightTicks = 0;
                endTemporaryCreativeFlight(player, data);
            }
            PartyManager.syncToClient(player);
        } else if (data.vesnaFlightTicks > 0) {
            data.vesnaFlightTicks = 0;
            endTemporaryCreativeFlight(player, data);
            PartyManager.syncToClient(player);
        }
    }

    public static void handleMavuikaBikeFlight(ServerPlayer player, boolean ascend) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance ci = data.getActiveCharacter();
        if (ci == null || ci.ko || !"mavuika".equals(ci.characterId) || data.mavuikaBikeTicks <= 0) return;
        if (ascend && data.mavuikaFlyFuel > 1.0f) {
            data.mavuikaFlyFuel = Math.max(0f, data.mavuikaFlyFuel - 2.0f);
            Vec3 l = player.getLookAngle();
            AbilityExecutor.launchPlayer(player, l.x * 0.55, 0.36, l.z * 0.55);
            player.level().sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 0.2, player.getZ(), 6, 0.35, 0.1, 0.35, 0.04);
        }
    }

    // ==================== 5. PER-TICK ENGINE & STELLAR NOTIFIER ====================

    public static void notifyStellarReaction(ServerLevel world, ServerPlayer player, PlayerGenshinData data) {
        if (data == null || player == null) return;
        if (data.anastasyaMode > 0 && data.anastasyaStellarRemaining > 0) {
            data.anastasyaStellarRemaining--;
            if (data.anastasyaStellarRemaining == 0) {
                GenshinNetworking.broadcastPopup(world, player.getX(), player.getY() + 2.4, player.getZ(),
                        "❄ ANASTASYA SWAP UNLOCKED!", 0xFF99FFEE, true, true);
                PartyManager.syncToClient(player);
            }
        }
    }

    public static void onTeamSkillHitForLaylaStars(ServerLevel world, ServerPlayer player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        AuraState pa = GenshinAttachments.getAuraIfPresent(player);
        if (pa == null || !pa.hasShield() || !"layla".equals(pa.getShieldOwnerCharId()) || !data.isInParty("layla")) return;
        data.laylaStarCount = Math.min(4, data.laylaStarCount + 2);
        if (data.laylaStarCount >= 4) {
            launchFourLaylaNightStars(world, player, data);
        }
    }

    private static void launchFourLaylaNightStars(ServerLevel world, ServerPlayer player, PlayerGenshinData data) {
        data.laylaStarCount = 0;
        data.laylaStarAccumTicks = 0;
        CharacterInstance layla = data.roster.get("layla");
        if (layla == null) return;
        ComputedStats st = data.computeStats(layla);
        double tf = CharacterDef.talentLevelFactor(layla.effectiveSkillTalent());
        for (int i = 0; i < 4; i++) {
            double ang = (Math.PI * 2.0 * i) / 4.0;
            HomingProjectile star = new HomingProjectile(
                    ProjectileKind.LAYLA_STAR_BOLT, player.getUUID(), "layla", Element.CRYO,
                    player.getX() + Math.cos(ang) * 1.1, player.getY() + 1.55, player.getZ() + Math.sin(ang) * 1.1,
                    Math.cos(ang) * 0.25, 0.32, Math.sin(ang) * 0.25,
                    st.maxHp(), 0.45, tf, 1.0f, false, 60);
            star.riseTicks = 4 + i * 3;
            star.speed = 0.98;
            ElementalConstructAndProjectileManager.spawnProjectile(world, star);
        }
        GenshinSounds.play(world, player.getX(), player.getY() + 1.4, player.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1.5f);
        PartyManager.syncToClient(player);
    }

    public static void tickAll(ServerLevel world, ServerPlayer player, PlayerGenshinData data) {
        CharacterInstance active = data.getActiveCharacter();
        String actId = active != null ? active.characterId : "";
        Vec3 pos = player.position();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        if (flat.lengthSqr() < 1e-4) flat = new Vec3(0, 0, 1); else flat = flat.normalize();

        // 1. Sayu Rolling Ball DoT + Elemental Absorption
        if (data.sayuRollTicks > 0) {
            if (!"sayu".equals(actId)) {
                data.sayuRollTicks = 0;
            } else {
                data.sayuRollTicks--;
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 10, 3, true, false));
                if (data.sayuRollTicks % 8 == 0) {
                    ComputedStats st = data.computeStats(active);
                    double sc = active.def().extractScalingValue(st, active.level);
                    double tf = CharacterDef.talentLevelFactor(active.effectiveSkillTalent());
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(2.6, 2.0, 2.6), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        if (data.sayuRollElement == Element.ANEMO) {
                            AuraState ma = GenshinAttachments.getAuraIfPresent(mob);
                            if (ma != null) {
                                for (Element c : new Element[]{Element.CRYO, Element.PYRO, Element.HYDRO, Element.ELECTRO}) {
                                    if (ma.hasAura(c)) { data.sayuRollElement = c; break; }
                                }
                            }
                        }
                        ElementalCombatEngine.dealElementalHit(world, player, mob, active, st, Element.ANEMO,
                                sc, 0.42, tf, 1.0f, "sayu_roll", false, false, false, false);
                        if (data.sayuRollElement != Element.ANEMO) {
                            ElementalCombatEngine.dealElementalHit(world, player, mob, active, st, data.sayuRollElement,
                                    sc, 0.28, tf, 1.0f, "sayu_roll_abs", false, false, false, false);
                        }
                    }
                }
                if (data.sayuRollTicks == 0) cancelSayuRoll(player);
            }
        }

        // 2. Kujou Sara Q expanding 4× diagonal X-cross Stormcluster lightning waves!
        Integer saraTimer = SARA_Q_TIMER.get(player.getUUID());
        if (saraTimer != null) {
            if (saraTimer > 1) {
                SARA_Q_TIMER.put(player.getUUID(), saraTimer - 1);
            } else {
                int wave = SARA_Q_WAVE.getOrDefault(player.getUUID(), 1);
                Vec3 center = SARA_Q_CENTER.get(player.getUUID());
                CharacterInstance sara = data.roster.get("kujou_sara");
                if (center != null && sara != null) {
                    ComputedStats st = data.computeStats(sara);
                    double sc = sara.def().extractScalingValue(st, sara.level);
                    double tf = CharacterDef.talentLevelFactor(sara.effectiveBurstTalent());
                    double dist = wave * 2.8;
                    double[] diagAngles = {Math.PI * 0.25, Math.PI * 0.75, Math.PI * 1.25, Math.PI * 1.75};
                    for (double ang : diagAngles) {
                        double lx = center.x + Math.cos(ang) * dist;
                        double lz = center.z + Math.sin(ang) * dist;
                        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SARA_LIGHTNING_PILLAR,
                                lx, center.y, lz, 0f, 0f, 2.2f, 0.55f, Element.ELECTRO.rgbColor(), 0);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                AABB.ofSize(new Vec3(lx, center.y + 1.0, lz), 4.6, 4.5, 4.6), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                            ElementalCombatEngine.dealElementalHit(world, player, mob, sara, st, Element.ELECTRO,
                                    sc, 0.65, tf, 1.0f, "sara_stormcluster_" + wave, true, false, true, false);
                        }
                    }
                    GenshinSounds.play(world, center.x, center.y + 1.0, center.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.65f, 1.15f + wave * 0.1f);
                }
                if (wave < 3) {
                    SARA_Q_WAVE.put(player.getUUID(), wave + 1);
                    SARA_Q_TIMER.put(player.getUUID(), 8);
                } else {
                    SARA_Q_WAVE.remove(player.getUUID());
                    SARA_Q_CENTER.remove(player.getUUID());
                    SARA_Q_TIMER.remove(player.getUUID());
                }
            }
        }

        // 3. Yae Miko Q sequential Tenko Thunderbolt strikes per consumed Sakura totem!
        Integer yaeTimer = YAE_Q_TIMER.get(player.getUUID());
        if (yaeTimer != null) {
            if (yaeTimer > 1) {
                YAE_Q_TIMER.put(player.getUUID(), yaeTimer - 1);
            } else {
                int left = YAE_Q_BOLTS_LEFT.getOrDefault(player.getUUID(), 0);
                Vec3 center = YAE_Q_CENTER.get(player.getUUID());
                CharacterInstance yae = data.roster.get("yae_miko");
                if (left > 0 && center != null && yae != null) {
                    ComputedStats st = data.computeStats(yae);
                    double sc = yae.def().extractScalingValue(st, yae.level);
                    double tf = CharacterDef.talentLevelFactor(yae.effectiveBurstTalent());
                    double ang = left * 2.1;
                    double lx = center.x + Math.cos(ang) * 1.8;
                    double lz = center.z + Math.sin(ang) * 1.8;
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SARA_LIGHTNING_PILLAR,
                            lx, center.y, lz, 0f, 0f, 4.0f, 0.65f, Element.ELECTRO.rgbColor(), 1);
                    GenshinSounds.play(world, lx, center.y + 1.0, lz, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.85f, 1.15f);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            AABB.ofSize(new Vec3(lx, center.y + 1.0, lz), 10.0, 5.5, 10.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, yae, st, Element.ELECTRO,
                                sc, 1.85, tf, 1.0f, "yae_tenko_" + left, true, false, true, false);
                    }
                    if (left > 1) {
                        YAE_Q_BOLTS_LEFT.put(player.getUUID(), left - 1);
                        YAE_Q_TIMER.put(player.getUUID(), 8);
                    } else {
                        YAE_Q_BOLTS_LEFT.remove(player.getUUID());
                        YAE_Q_CENTER.remove(player.getUUID());
                        YAE_Q_TIMER.remove(player.getUUID());
                    }
                } else {
                    YAE_Q_BOLTS_LEFT.remove(player.getUUID());
                    YAE_Q_CENTER.remove(player.getUUID());
                    YAE_Q_TIMER.remove(player.getUUID());
                }
            }
        }

        // 4. Kuki Shinobu E Sanctifying Ring tick (every 30t = 1.5s: knives expand outward + heal + Electro AoE!)
        if (data.kukiRingTicks > 0 && data.kukiRingTicks % 30 == 0 && data.isInParty("kuki_shinobu")) {
            data.kukiRingPulseTicks = 10; // Radial outward knife expansion!
            CharacterInstance kuki = data.roster.get("kuki_shinobu");
            if (kuki != null) {
                ComputedStats kSt = data.computeStats(kuki);
                float heal = (float) Math.max(1.5, (kSt.maxHp() * 0.065 + kSt.em() * 0.005) * (1.0 + kSt.healingBonus()));
                PartyManager.healCharacter(player, active, heal, false);
                AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.5, pos.z, Element.ELECTRO, 4.6f, 0.34f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(4.8, 3.0, 4.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, kuki, kSt, Element.ELECTRO,
                            kSt.totalAtk(), 0.55, CharacterDef.talentLevelFactor(kuki.effectiveSkillTalent()),
                            1.0f, "kuki_ring_pulse", true, false, false, false);
                }
                AbilityExecutor.triggerCoresForPyroElectroAction(world, player, kuki, kSt, Element.ELECTRO, pos, 5.2, 0.0);
                PartyManager.syncToClient(player);
            }
        }

        // 5. Gorou Q moving buff circle centered on player!
        if (data.gorouQMovingTicks > 0 && data.gorouQMovingTicks % 30 == 0 && data.isInParty("gorou")) {
            CharacterInstance gorou = data.roster.get("gorou");
            if (gorou != null) {
                ComputedStats gSt = data.computeStats(gorou);
                data.gcsim.putMod(new GcsimBuffEngine.TimedMod("gorou_q_def", "gorou", true, true, null,
                        GcsimBuffEngine.AttackKind.ANY, 50).defPct(0.25).dmgBonus(0.15));
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(6.4, 3.5, 6.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, gorou, gSt, Element.GEO,
                            gSt.totalDef(), 0.72, CharacterDef.talentLevelFactor(gorou.effectiveBurstTalent()),
                            1.0f, "gorou_q_crystal", true, false, true, false);
                }
            }
        }

        // 6. Layla E Shield Night Stars progressive generation (1 star every 30t = 1.5s; fires 4 homing Cryo bolts at 4!)
        AuraState pa = GenshinAttachments.getAuraIfPresent(player);
        if (pa != null && pa.hasShield() && "layla".equals(pa.getShieldOwnerCharId()) && data.isInParty("layla")) {
            data.laylaStarAccumTicks++;
            if (data.laylaStarAccumTicks >= 30) {
                data.laylaStarAccumTicks = 0;
                data.laylaStarCount++;
                if (data.laylaStarCount >= 4) {
                    launchFourLaylaNightStars(world, player, data);
                } else {
                    PartyManager.syncToClient(player);
                }
            }
        } else if (data.laylaStarCount > 0) {
            data.laylaStarCount = 0;
            data.laylaStarAccumTicks = 0;
        }

        // 7. Cyno Q periodic golden Endseer Eye screen overlay!
        if ("cyno".equals(actId) && active != null && active.infusionTicks > 0) {
            if (data.cynoEndseerTicks <= 0 && data.cynoEndseerCdTicks <= 0) {
                data.cynoEndseerTicks = 44; // 2.2s golden eye indicator!
                data.cynoEndseerCdTicks = 96; // Next eye in 4.8s
                GenshinSounds.play(world, pos.x, pos.y + 1.2, pos.z, SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.75f, 1.45f);
                PartyManager.syncToClient(player);
            }
        }

        // 8. Dehya Q forced punch flurry -> auto re-casts Fiery Sanctum E on finish!
        if (data.dehyaFlurryTicks > 0) {
            data.dehyaFlurryTicks--;
            if (data.dehyaFlurryCdTicks > 0) data.dehyaFlurryCdTicks--;
            if ("dehya".equals(actId) && active != null && data.dehyaFlurryCdTicks <= 0 && data.dehyaFlurryHitsLeft > 0) {
                data.dehyaFlurryHitsLeft--;
                data.dehyaFlurryCdTicks = 9;
                ComputedStats dSt = data.computeStats(active);
                double sc = active.def().extractScalingValue(dSt, active.level);
                double tf = CharacterDef.talentLevelFactor(active.effectiveBurstTalent());
                AbilityExecutor.launchPlayer(player, flat.x * 0.78, 0.12, flat.z * 0.78);
                Vec3 boomPos = pos.add(flat.scale(2.4));
                AbilityVfxEngine.playShockwave(world, boomPos.x, pos.y + 0.5, boomPos.z, Element.PYRO, 4.8f, 0.36f);
                world.sendParticles(ParticleTypes.EXPLOSION, boomPos.x, pos.y + 0.8, boomPos.z, 2, 0.4, 0.3, 0.4, 0.04);
                GenshinSounds.play(world, boomPos.x, pos.y + 0.8, boomPos.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.65f, 1.25f);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                        AABB.ofSize(boomPos, 7.6, 4.0, 7.6), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(world, player, mob, active, dSt, Element.PYRO,
                            sc, data.dehyaFlurryHitsLeft == 0 ? 1.85 : 0.92, tf, 1.0f, "dehya_q_punch_" + data.dehyaFlurryHitsLeft, true, false, true, true);
                }
            }
            if (data.dehyaFlurryTicks == 0 && "dehya".equals(actId) && active != null) {
                // Re-cast Fiery Sanctum E automatically after finishing punch flurry!
                ComputedStats dSt = data.computeStats(active);
                PersistentField sanctum = new PersistentField(GenshinNetworking.ZONE_DEHYA_SANCTUM, player.getUUID(),
                        "dehya", Element.PYRO, pos.x, pos.y, pos.z, 6.4f, 240, 44,
                        active.def().extractScalingValue(dSt, active.level), active.def().skillMultiplier() * 0.85,
                        CharacterDef.talentLevelFactor(active.effectiveSkillTalent()));
                ElementalConstructAndProjectileManager.addField(world, sanctum, 1);
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.2, pos.z, "🔥 FIERY SANCTUM RESTORED!", Element.PYRO.argbColor(), false, true);
            }
        }

        // 9. Lyney Q crawling Grin-Malkin Hat transform -> firework pop on finish!
        if (data.lyneyHatCrawlTicks > 0) {
            data.lyneyHatCrawlTicks--;
            if ("lyney".equals(actId) && active != null) {
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 10, 3, true, false));
                if (data.lyneyHatCrawlTicks % 8 == 0) {
                    ComputedStats lSt = data.computeStats(active);
                    double sc = active.def().extractScalingValue(lSt, active.level);
                    double tf = CharacterDef.talentLevelFactor(active.effectiveBurstTalent());
                    AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.2, pos.z, Element.PYRO, 4.0f, 0.30f);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(4.2, 2.8, 4.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, active, lSt, Element.PYRO,
                                sc, 0.72, tf, 1.0f, "lyney_hat_crawl", true, false, true, false);
                    }
                }
                if (data.lyneyHatCrawlTicks == 0) {
                    ComputedStats lSt = data.computeStats(active);
                    AbilityVfxEngine.playBurstPillar(world, pos.x, pos.y, pos.z, Element.PYRO, 7.2f, true);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(7.5, 4.5, 7.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, active, lSt, Element.PYRO,
                                active.def().extractScalingValue(lSt, active.level), active.def().burstMultiplier(),
                                CharacterDef.talentLevelFactor(active.effectiveBurstTalent()), 2.0f, "lyney_q_finale", true, false, true, true);
                    }
                    PartyManager.syncToClient(player);
                }
            }
        }

        // 10. Neuvillette 3.0s Thick Long Hydro Pump Beam (exact positive yaw matching -sin(yaw) = look.x!)
        if (data.neuvBeamTicks > 0) {
            data.neuvBeamTicks--;
            if ("neuvillette".equals(actId) && active != null && data.neuvBeamTicks % 4 == 0) {
                ComputedStats nSt = data.computeStats(active);
                double tf = CharacterDef.talentLevelFactor(active.normalTalent);
                Vec3 start = player.getEyePosition().add(look.scale(0.85)).add(0, -0.18, 0);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.NEUVILLETTE_HYDRO_BEAM,
                        start.x, start.y, start.z, (float) Math.toRadians(player.getYRot()), (float) Math.toRadians(player.getXRot()),
                        19.0f, 0.24f, 0x3BD8FF, 0);
                AABB box = player.getBoundingBox().expandTowards(look.scale(19.0)).inflate(2.4);
                for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class, box, e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    Vec3 to = mob.position().add(0, mob.getBbHeight() * 0.5, 0).subtract(start);
                    double along = to.dot(look);
                    if (along >= 0 && along <= 19.0 && to.subtract(look.scale(along)).lengthSqr() <= 2.3 * 2.3) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, active, nSt, Element.HYDRO,
                                nSt.maxHp(), 0.78, tf, 1.0f, "neuv_beam_tick", false, true, false, false);
                    }
                }
            }
            if (data.neuvBeamTicks == 0) PartyManager.syncToClient(player);
        }

        // 11. Chasca 2nd half of 3+3 salvo + temporary flight expiry!
        if (data.chascaPendingVolleyTicks > 0) {
            data.chascaPendingVolleyTicks--;
            if (data.chascaPendingVolleyTicks == 0 && "chasca".equals(actId) && active != null) {
                int cnt = (data.chascaPendingVolleyElems >>> 16) & 0x7;
                launchChascaShellBatch(world, player, data, active, data.chascaPendingVolleyElems & 0xFFF, 0, Math.min(3, cnt));
            }
        }
        if (data.chascaFlightTicks > 0) {
            data.chascaFlightTicks--;
            player.fallDistance = 0f;
            if (data.chascaFlightTicks == 0 || !"chasca".equals(actId)) {
                data.chascaFlightTicks = 0;
                endTemporaryCreativeFlight(player, data);
                PartyManager.syncToClient(player);
            }
        }
        if (data.ifaFlightTicks > 0) {
            data.ifaFlightTicks--;
            player.fallDistance = 0f;
            if (data.ifaFlightTicks == 0 || !"ifa".equals(actId)) {
                data.ifaFlightTicks = 0;
                endTemporaryCreativeFlight(player, data);
                PartyManager.syncToClient(player);
            }
        }
        if (data.sandroneMechTicks > 0) {
            data.sandroneMechTicks--;
            player.fallDistance = 0f;
            if (data.sandroneMechTicks == 0 || !"sandrone".equals(actId)) {
                data.sandroneMechTicks = 0;
                endTemporaryCreativeFlight(player, data);
                PartyManager.syncToClient(player);
            }
        }
        // Vesna short Shift flight recharge when grounded!
        if (player.onGround() && data.vesnaFlightTicks <= 0 && data.vesnaFlightFuel < 60f) {
            data.vesnaFlightFuel = Math.min(60f, data.vesnaFlightFuel + 2.0f);
        }
        if (data.vesnaFlightTicks > 0) {
            data.vesnaFlightTicks--;
            player.fallDistance = 0f;
            if (data.vesnaFlightTicks == 0) {
                endTemporaryCreativeFlight(player, data);
            }
        }
        // Mavuika Flamestrider bike fuel recharge on ground!
        if (player.onGround() && data.mavuikaFlyFuel < 50f) {
            data.mavuikaFlyFuel = Math.min(50f, data.mavuikaFlyFuel + 2.0f);
        }

        // 12. Mizuki Dreamdrifter ultra-fast horizontal flight (dash still works!) + periodic Anemo AoE
        if (data.mizukiFloatTicks > 0) {
            data.mizukiFloatTicks--;
            if ("mizuki".equals(actId) && active != null && data.mizukiFloatTicks > 0) {
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 12, 6, true, false));
                player.fallDistance = 0f;
                if (!player.isSpectator()) {
                    if (!player.getAbilities().mayfly || !player.getAbilities().flying
                            || player.getAbilities().getFlyingSpeed() < 0.14f) {
                        player.getAbilities().mayfly = true;
                        player.getAbilities().flying = true;
                        player.getAbilities().setFlyingSpeed(0.145f);
                        player.onUpdateAbilities();
                    }
                }
                if (data.mizukiFloatTicks % 16 == 0) {
                    ComputedStats mSt = data.computeStats(active);
                    AbilityVfxEngine.playVortex(world, pos.x, pos.y + 0.3, pos.z, Element.ANEMO, 5.2f, 0.35f);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(5.4, 3.2, 5.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, active, mSt, Element.ANEMO,
                                active.def().extractScalingValue(mSt, active.level), 0.72,
                                CharacterDef.talentLevelFactor(active.effectiveSkillTalent()), 1.0f, "mizuki_float", true, false, false, false);
                    }
                }
            } else {
                data.mizukiFloatTicks = 0;
                endTemporaryCreativeFlight(player, data);
                PartyManager.syncToClient(player);
            }
        }

        // 12B. Mualani Sharky Surfboard: high-speed glide + Hydro contact DMG + Wave Momentum stack acquisition (0..3)!
        if (data.mualaniSurfTicks > 0 && "mualani".equals(actId) && active != null) {
            player.addEffect(new MobEffectInstance(MobEffects.SPEED, 10, 3, true, false));
            if (world.getGameTime() % 3 == 0) {
                world.sendParticles(ParticleTypes.SPLASH, pos.x, pos.y + 0.15, pos.z, 5, 0.45, 0.12, 0.45, 0.08);
            }
            long nowTick = world.getGameTime();
            Map<Integer, Long> icdMap = MUALANI_SURF_HIT_ICD.computeIfAbsent(player.getUUID(), k -> new HashMap<>());
            Set<Integer> markedSet = MUALANI_MARKED_MOBS.computeIfAbsent(player.getUUID(), k -> new HashSet<>());
            ComputedStats mSt = null;
            double mTf = 0.0;
            boolean gainedStack = false;
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(1.95, 1.35, 1.95), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                long lastHit = icdMap.getOrDefault(mob.getId(), -9999L);
                if (nowTick - lastHit < 14L) continue; // 0.7s per-enemy contact ICD!
                icdMap.put(mob.getId(), nowTick);
                markedSet.add(mob.getId());
                if (mSt == null) {
                    mSt = data.computeStats(active);
                    mTf = CharacterDef.talentLevelFactor(active.effectiveSkillTalent());
                }
                // Hydro contact DMG on ramming/touching enemy while surfing!
                ElementalCombatEngine.dealElementalHit(world, player, mob, active, mSt, Element.HYDRO,
                        mSt.maxHp(), 0.56, mTf, 1.0f, "mualani_surf_contact", true, false, false, false);
                AbilityVfxEngine.playShockwave(world, mob.getX(), mob.getY() + 0.35, mob.getZ(), Element.HYDRO, 2.4f, 0.28f);
                world.sendParticles(ParticleTypes.SPLASH, mob.getX(), mob.getY() + 0.6, mob.getZ(), 14, 0.45, 0.35, 0.45, 0.14);
                GenshinSounds.play(world, mob.getX(), mob.getY() + 0.6, mob.getZ(),
                        SoundEvents.DOLPHIN_SPLASH, SoundSource.PLAYERS, 0.8f, 1.15f + data.mualaniWaveStacks * 0.12f);
                if (data.mualaniWaveStacks < 3) {
                    data.mualaniWaveStacks++;
                    data.gcsim.setStacks("mualani_wave", "mualani", data.mualaniWaveStacks, 3);
                    gainedStack = true;
                }
            }
            if (gainedStack) {
                boolean ready = data.mualaniWaveStacks >= 3;
                GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.25, pos.z,
                        ready ? "🦈 WAVE MOMENTUM 3/3 — BITE READY! [LMB]" : ("🌊 WAVE MOMENTUM " + data.mualaniWaveStacks + "/3"),
                        ready ? 0xFF7CFFEE : Element.HYDRO.argbColor(), ready, true);
                PartyManager.syncToClient(player);
            }
        }

        // 13. Kachina mounted expiry
        if (data.kachinaMountedTicks > 0) {
            data.kachinaMountedTicks--;
            if (data.kachinaMountedTicks == 0 || !"kachina".equals(actId)) {
                data.kachinaMountedTicks = 0;
                PartyManager.syncToClient(player);
            }
        }

        // 14. Varesa 30-Energy Short Q: crisp apex rise -> rapid automatic dive plunge -> massive Electro Kablam impact!
        if (data.varesaAutoPlungeDelayTicks > 0) {
            data.varesaAutoPlungeDelayTicks--;
            player.fallDistance = 0f;
            if (data.varesaAutoPlungeDelayTicks == 0) {
                data.varesaAutoPlungeActive = true;
                data.varesaAutoPlungeDelayTicks = -1; // Negative counts dive ticks cleanly!
                AbilityExecutor.launchPlayer(player, flat.x * 0.18, -1.48, flat.z * 0.18);
            }
        } else if (data.varesaAutoPlungeActive) {
            player.fallDistance = 0f;
            int diveTicks = -data.varesaAutoPlungeDelayTicks;
            data.varesaAutoPlungeDelayTicks--;
            if (diveTicks <= 2) {
                // Reinforce crisp fast dive on initial ticks so client velocity never stalls!
                AbilityExecutor.launchPlayer(player, flat.x * 0.18, -1.48, flat.z * 0.18);
            }
            world.sendParticles(new DustParticleOptions(Element.ELECTRO.rgbColor(), 1.5f), pos.x, pos.y + 0.5, pos.z, 5, 0.35, 0.25, 0.35, 0.02);
            boolean landed = (diveTicks >= 3 && (player.onGround() || player.isInWater())) || diveTicks >= 32;
            if (landed) {
                data.varesaAutoPlungeActive = false;
                data.varesaAutoPlungeDelayTicks = 0;
                CharacterInstance vCi = data.roster.get("varesa");
                if (vCi != null) {
                    ComputedStats vSt = data.computeStats(vCi);
                    double sc = vCi.def().extractScalingValue(vSt, vCi.level);
                    double tf = CharacterDef.talentLevelFactor(vCi.effectiveBurstTalent());
                    AbilityVfxEngine.playBurstPillar(world, pos.x, pos.y, pos.z, Element.ELECTRO, 7.2f, false);
                    AbilityVfxEngine.playShockwave(world, pos.x, pos.y + 0.15, pos.z, Element.ELECTRO, 7.4f, 0.58f);
                    GenshinSounds.play(world, pos.x, pos.y + 0.6, pos.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.85f, 1.15f);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(7.4, 4.5, 7.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealElementalHit(world, player, mob, vCi, vSt, Element.ELECTRO,
                                sc, vCi.def().burstMultiplier() * 0.85, tf, 2.0f, "varesa_short_q_plunge", true, false, true, true);
                    }
                    GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.5, pos.z, "⚡ VOLCANO KABLAM SLAM!", Element.ELECTRO.argbColor(), true, true);
                }
            }
        }

        // 15. Flins 30-Energy Short Q: crisp apex rise -> rapid automatic dive plunge -> TWO Lunar-Charged instances
        // (2nd hit in a BIGGER 8.8-block circle with big glowing Half-Moon texture if Ascendant Gleam / Thundercloud / C1)!
        if (data.flinsAutoPlungeDelayTicks > 0) {
            data.flinsAutoPlungeDelayTicks--;
            player.fallDistance = 0f;
            if (data.flinsAutoPlungeDelayTicks == 0) {
                data.flinsAutoPlungeActive = true;
                data.flinsAutoPlungeDelayTicks = -1; // Negative counts dive ticks cleanly!
                AbilityExecutor.launchPlayer(player, flat.x * 0.18, -1.46, flat.z * 0.18);
            }
        } else if (data.flinsAutoPlungeActive) {
            player.fallDistance = 0f;
            int diveTicks = -data.flinsAutoPlungeDelayTicks;
            data.flinsAutoPlungeDelayTicks--;
            if (diveTicks <= 2) {
                AbilityExecutor.launchPlayer(player, flat.x * 0.18, -1.46, flat.z * 0.18);
            }
            world.sendParticles(new DustParticleOptions(0xC899FF, 1.5f), pos.x, pos.y + 0.5, pos.z, 5, 0.35, 0.25, 0.35, 0.02);
            boolean landed = (diveTicks >= 3 && (player.onGround() || player.isInWater())) || diveTicks >= 32;
            if (landed) {
                data.flinsAutoPlungeActive = false;
                data.flinsAutoPlungeDelayTicks = 0;
                CharacterInstance fCi = data.roster.get("flins");
                if (fCi != null) {
                    ComputedStats fSt = data.computeStats(fCi);
                    double sc = fCi.def().extractScalingValue(fSt, fCi.level);
                    double tf = CharacterDef.talentLevelFactor(fCi.effectiveBurstTalent());
                    float yaw = (float) Math.toRadians(-player.getYRot());
                    boolean secondCircleUnlocked = data.hasAscendantGleam() || data.thundercloudTicks > 0 || fCi.constellation >= 1;

                    // Instance 1: Inner Lunar-Charged circular plunge impact (6.0 blocks)!
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.FLINS_LUNAR_PLUNGE,
                            pos.x, pos.y + 0.14, pos.z, yaw, 0f, 6.0f, 0.85f, 0xC899FF, 0);
                    GenshinSounds.play(world, pos.x, pos.y + 0.6, pos.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.85f, 1.25f);
                    for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                            player.getBoundingBox().inflate(6.2, 4.2, 6.2), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                        ElementalCombatEngine.dealLunarDamage(world, player, data, fCi, fSt, mob, Element.ELECTRO,
                                sc * 0.55 * tf, 0.15, 0xFFD2A6FF);
                    }

                    // Instance 2: Bigger 8.8-block Lunar-Charged circle with BIG HALF-MOON TEXTURE when kit req met!
                    if (secondCircleUnlocked) {
                        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.FLINS_LUNAR_PLUNGE,
                                pos.x, pos.y + 0.12, pos.z, yaw, 0f, 8.8f, 1.45f, 0xD8B0FF, 1);
                        for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                                player.getBoundingBox().inflate(9.0, 4.8, 9.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                            ElementalCombatEngine.dealLunarDamage(world, player, data, fCi, fSt, mob, Element.ELECTRO,
                                    sc * 0.70 * tf, 0.20, 0xFFE6C8FF);
                        }
                        GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.6, pos.z,
                                "☽ CRESCENT HALF-MOON ×2 LUNAR-CHARGED!", 0xFFE6C8FF, true, true);
                    } else {
                        GenshinNetworking.broadcastPopup(world, pos.x, pos.y + 2.5, pos.z,
                                "☽ THUNDEROUS SYMPHONY SLAM!", 0xFFD2A6FF, true, true);
                    }
                }
            }
        }

        CharacterKitSpecialExecutorPart3.tickServerCustomStatesPart3(world, player, data);
    }

    /** Resolves Varka's dual-wield infused element from party PECH priority (Pyro > Hydro > Electro > Cryo). */
    public static Element resolveVarkaDualElement(PlayerGenshinData data) {
        if (data == null) return Element.PYRO;
        List<Element> els = data.getPartyElements();
        if (els.contains(Element.PYRO)) return Element.PYRO;
        if (els.contains(Element.HYDRO)) return Element.HYDRO;
        if (els.contains(Element.ELECTRO)) return Element.ELECTRO;
        if (els.contains(Element.CRYO)) return Element.CRYO;
        return Element.PYRO;
    }

    /** Called during sprint tick for Ayaka/Mona invisibility + Jahoda running Anemo DoT! */
    public static void onSprintTickExtra(ServerLevel world, ServerPlayer player, PlayerGenshinData data, CharacterInstance ci) {
        String id = ci.characterId;
        if ("ayaka".equals(id)) {
            data.ayakaSprintInvisTicks = 12;
            world.sendParticles(ParticleTypes.SNOWFLAKE, player.getX(), player.getY() + 0.35, player.getZ(), 10, 0.4, 0.25, 0.4, 0.02);
        } else if ("mona".equals(id)) {
            data.monaSprintInvisTicks = 12;
            world.sendParticles(ParticleTypes.SPLASH, player.getX(), player.getY() + 0.25, player.getZ(), 10, 0.4, 0.2, 0.4, 0.05);
        } else if ("jahoda".equals(id) && data.jahodaRunDotCdTicks <= 0) {
            data.jahodaRunDotCdTicks = 12;
            ComputedStats st = data.computeStats(ci);
            AbilityVfxEngine.playVortex(world, player.getX(), player.getY() + 0.3, player.getZ(), Element.ANEMO, 4.2f, 0.30f);
            for (LivingEntity mob : world.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(4.5, 2.8, 4.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                ElementalCombatEngine.dealElementalHit(world, player, mob, ci, st, Element.ANEMO,
                        ci.def().extractScalingValue(st, ci.level), 0.58,
                        CharacterDef.talentLevelFactor(ci.effectiveSkillTalent()), 1.0f, "jahoda_run_dot", true, false, false, false);
            }
        }
    }

    public static void onSprintReleaseExtra(ServerLevel world, ServerPlayer player, PlayerGenshinData data, CharacterInstance ci) {
        if ("ayaka".equals(ci.characterId)) {
            data.ayakaSprintInvisTicks = 0;
            // Freezes water directly beneath & around Ayaka when leaving special sprint!
            ElementalCombatEngine.freezeWaterLayerAround(world, player.getX(), player.getY(), player.getZ(), 2);
        } else if ("mona".equals(ci.characterId)) {
            data.monaSprintInvisTicks = 0;
        }
    }

    public static void onCharacterSwapOut(ServerPlayer player, PlayerGenshinData data, CharacterInstance prev) {
        if (prev == null) return;
        data.yelanLifelineTicks = 0;
        data.sayuRollTicks = 0;
        data.kiraraCatboxTicks = 0;
        data.ayakaSprintInvisTicks = 0;
        data.monaSprintInvisTicks = 0;
        data.candaceHoldShieldTicks = 0;
        data.lynetteShadowTicks = 0;
        data.lyneyHatCrawlTicks = 0;
        data.neuvChargeTicks = 0;
        data.neuvBeamTicks = 0;
        data.kachinaMountedTicks = 0;
        data.mualaniSurfTicks = 0;
        data.mualaniWaveStacks = 0;
        data.mavuikaBikeTicks = 0;
        MUALANI_SURF_HIT_ICD.remove(player.getUUID());
        MUALANI_MARKED_MOBS.remove(player.getUUID());
        if (data.sandroneMechTicks > 0 && "sandrone".equals(prev.characterId)) {
            // Preserve Sandrone's Maid Automaton off-field as a Cryo turret when swapping off!
            ComputedStats sSt = data.computeStats(prev);
            double tf = CharacterDef.talentLevelFactor(prev.effectiveSkillTalent());
            AbilityExecutor.replaceDeployablePublic(data, new PlayerGenshinData.ActiveDeployable(
                    "turret_sandrone", "sandrone", Element.CRYO, player.getX(), player.getY() + 1.0, player.getZ(),
                    true, Math.max(80, data.sandroneMechTicks), 28, prev.def().extractScalingValue(sSt, prev.level), 1.05 * tf));
        }
        if (data.chascaFlightTicks > 0 || data.ifaFlightTicks > 0 || data.sandroneMechTicks > 0 || data.vesnaFlightTicks > 0 || data.mizukiFloatTicks > 0) {
            data.chascaFlightTicks = 0;
            data.ifaFlightTicks = 0;
            data.sandroneMechTicks = 0;
            data.vesnaFlightTicks = 0;
            data.mizukiFloatTicks = 0;
            endTemporaryCreativeFlight(player, data);
        }
    }

    private static void startTemporaryCreativeFlight(ServerPlayer player, float speed) {
        AbilityExecutor.launchPlayer(player, player.getLookAngle().x * 0.2, 0.72, player.getLookAngle().z * 0.2);
        if (!player.isSpectator()) {
            player.getAbilities().mayfly = true;
            player.getAbilities().flying = true;
            player.getAbilities().setFlyingSpeed(speed);
            player.onUpdateAbilities();
        }
    }

    private static void endTemporaryCreativeFlight(ServerPlayer player, PlayerGenshinData data) {
        if (player != null && !player.isSpectator() && !data.wandererFlyingActive) {
            if (!player.isCreative()) {
                player.getAbilities().mayfly = false;
                player.getAbilities().flying = false;
                player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 45, 0, false, false));
            }
            player.getAbilities().setFlyingSpeed(WorldSenseRules.WANDERER_NORMAL_FLY_SPEED);
            player.onUpdateAbilities();
        }
    }
}
