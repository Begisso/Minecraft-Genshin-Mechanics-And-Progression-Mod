package com.genshincraft.character;

import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.network.GenshinNetworking;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Rich visual representation engine for EVERY Genshin character's attacks, Elemental Skills
 * (Tap, Hold, Viewfinder & Multi-Step combos), off-field Deployables, and Elemental Bursts!
 * Combines 3D client-rendered geometric energy overlays ({@link GenshinNetworking.SkillVfxPayload})
 * with crisp element-colored server particle choreography.
 */
public final class AbilityVfxEngine {
    private AbilityVfxEngine() {}

    public static void playWeaponAttackVfx(ServerLevel world, ServerPlayer player, WeaponType weapon,
                                           Element attackElement, int comboStep, boolean charged,
                                           LivingEntity primaryTarget) {
        int rgb = attackElement == Element.PHYSICAL ? 0xE6EEF8 : (attackElement.rgbColor() & 0xFFFFFF);
        float yaw = (float) Math.toRadians(-player.getYRot());
        float pitch = (float) Math.toRadians(player.getXRot());
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 right = new Vec3(-look.z, 0, look.x);
        if (right.lengthSqr() < 0.001) right = new Vec3(1, 0, 0);
        else right = right.normalize();

        DustParticleOptions dust = new DustParticleOptions(rgb, charged ? 1.45f : 1.05f);

        switch (weapon) {
            case SWORD -> {
                double dist = charged ? 2.4 : 1.95;
                Vec3 center = eye.add(look.scale(dist)).add(0, -0.25, 0);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SLASH_ARC,
                        center.x, center.y, center.z, yaw, pitch,
                        charged ? 2.8f : 2.1f, charged ? 0.34f : 0.24f, rgb, charged ? 4 : comboStep);
                spawnArcParticles(world, center, look, right, dust, attackElement, charged ? 2.5 : 1.85, charged ? 16 : 11, comboStep);
                if (charged) {
                    // Cross-slash second arc for Sword Charged Attack!
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SLASH_ARC,
                            center.x, center.y, center.z, yaw, pitch, 2.5f, 0.30f, rgb, 1);
                }
            }
            case CLAYMORE -> {
                double dist = charged ? 2.8 : 2.35;
                Vec3 center = eye.add(look.scale(dist)).add(0, -0.35, 0);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.CLAYMORE_SLAM,
                        center.x, center.y, center.z, yaw, pitch,
                        charged ? 3.5f : 2.8f, charged ? 0.42f : 0.32f, rgb, charged ? 4 : comboStep);
                spawnArcParticles(world, center, look, right, dust, attackElement, charged ? 3.1 : 2.4, charged ? 20 : 14, comboStep);
                if (charged) {
                    spawnRingParticles(world, player.getX(), player.getY() + 0.15, player.getZ(), 3.2, dust, 22);
                }
            }
            case POLEARM -> {
                Vec3 origin = eye.add(look.scale(1.2)).add(0, -0.22, 0);
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.THRUST_SPEAR,
                        origin.x, origin.y, origin.z, yaw, pitch,
                        charged ? 4.4f : 3.4f, charged ? 0.32f : 0.22f, rgb, charged ? 4 : comboStep);
                int steps = charged ? 14 : 9;
                double reach = charged ? 4.4 : 3.2;
                for (int i = 1; i <= steps; i++) {
                    double t = (double) i / steps;
                    double px = origin.x + look.x * reach * t;
                    double py = origin.y + look.y * reach * t;
                    double pz = origin.z + look.z * reach * t;
                    world.sendParticles(dust, px, py, pz, 1, 0.06, 0.06, 0.06, 0.0);
                    if (i == steps) {
                        ElementalCombatEngine.spawnElementParticles(world, px, py, pz, attackElement, charged ? 8 : 4);
                    }
                }
            }
            case BOW -> {
                Vec3 start = eye.add(0, -0.15, 0).add(right.scale(0.25));
                Vec3 end = primaryTarget != null
                        ? primaryTarget.position().add(0, primaryTarget.getBbHeight() * 0.55, 0)
                        : start.add(look.scale(charged ? 18.0 : 13.0));
                Vec3 mid = start.lerp(end, 0.5);
                float len = (float) Math.max(2.0, start.distanceTo(end));
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                        start.x, start.y, start.z, yaw, pitch, len, charged ? 0.36f : 0.24f, rgb, charged ? 1 : 0);
                int dots = charged ? 18 : 11;
                for (int i = 1; i <= dots; i++) {
                    Vec3 p = start.lerp(end, (double) i / dots);
                    world.sendParticles(dust, p.x, p.y, p.z, 1, 0.04, 0.04, 0.04, 0.0);
                }
                if (charged) {
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SHOCKWAVE_RING,
                            end.x, end.y, end.z, 0f, 0f, 2.8f, 0.42f, rgb, 1);
                    spawnRingParticles(world, end.x, end.y, end.z, 2.0, dust, 16);
                    ElementalCombatEngine.spawnElementParticles(world, end.x, end.y, end.z, attackElement, 10);
                }
            }
            case CATALYST -> {
                Vec3 start = eye.add(look.scale(1.1)).add(0, -0.15, 0);
                Vec3 targetPos = primaryTarget != null
                        ? primaryTarget.position().add(0, primaryTarget.getBbHeight() * 0.5, 0)
                        : start.add(look.scale(charged ? 9.0 : 11.0));
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.CATALYST_ORB,
                        targetPos.x, targetPos.y, targetPos.z, yaw, pitch,
                        charged ? 2.6f : 1.4f, charged ? 0.45f : 0.28f, rgb, charged ? 1 : comboStep);
                for (int i = 1; i <= 10; i++) {
                    double t = i / 10.0;
                    double arcY = Math.sin(t * Math.PI) * 0.45;
                    Vec3 p = start.lerp(targetPos, t).add(0, arcY, 0);
                    world.sendParticles(dust, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0.0);
                }
                if (charged) {
                    // Geometric magic sigil beneath Catalyst Charged Attack!
                    GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.FIELD_CIRCLE,
                            targetPos.x, targetPos.y - 0.35, targetPos.z, 0f, 0f, 2.7f, 0.55f, rgb, 0);
                    spawnRingParticles(world, targetPos.x, targetPos.y, targetPos.z, 2.2, dust, 18);
                }
                ElementalCombatEngine.spawnElementParticles(world, targetPos.x, targetPos.y, targetPos.z, attackElement, charged ? 10 : 5);
            }
        }
    }

    public static void playShockwave(ServerLevel world, double x, double y, double z, Element el, float radius, float durationSec) {
        int rgb = el.rgbColor() & 0xFFFFFF;
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SHOCKWAVE_RING,
                x, y, z, 0f, 0f, radius, durationSec, rgb, 0);
        spawnRingParticles(world, x, y + 0.35, z, radius * 0.72, new DustParticleOptions(rgb, 1.35f), (int) Math.max(16, radius * 5));
        ElementalCombatEngine.spawnElementParticles(world, x, y + 0.8, z, el, 14);
    }

    public static void playVortex(ServerLevel world, double x, double y, double z, Element el, float radius, float durationSec) {
        int rgb = el.rgbColor() & 0xFFFFFF;
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.VORTEX_SPIRAL,
                x, y, z, 0f, 0f, radius, durationSec, rgb, 0);
        DustParticleOptions dust = new DustParticleOptions(rgb, 1.3f);
        for (int i = 0; i < 36; i++) {
            double t = i / 36.0;
            double a = t * Math.PI * 6.0;
            double r = radius * 0.15 + radius * 0.55 * t;
            world.sendParticles(dust, x + Math.cos(a) * r, y + 0.3 + t * 3.8, z + Math.sin(a) * r, 1, 0.05, 0.05, 0.05, 0.0);
        }
        ElementalCombatEngine.spawnElementParticles(world, x, y + 1.4, z, el, 20);
    }

    public static void playShieldDome(ServerLevel world, ServerPlayer player, Element el, float radius) {
        int rgb = el.rgbColor() & 0xFFFFFF;
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SHIELD_DOME,
                player.getX(), player.getY() + 1.0, player.getZ(), 0f, 0f, radius, 0.85f, rgb, 0);
        DustParticleOptions dust = new DustParticleOptions(rgb, 1.4f);
        spawnRingParticles(world, player.getX(), player.getY() + 0.9, player.getZ(), 1.65, dust, 20);
        spawnRingParticles(world, player.getX(), player.getY() + 1.6, player.getZ(), 1.25, dust, 14);
    }

    public static void playFieldCircle(ServerLevel world, double x, double y, double z, Element el, float radius, float durationSec) {
        int rgb = el.rgbColor() & 0xFFFFFF;
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.FIELD_CIRCLE,
                x, y + 0.08, z, 0f, 0f, radius, durationSec, rgb, 1);
        DustParticleOptions dust = new DustParticleOptions(rgb, 1.55f);
        spawnRingParticles(world, x, y + 0.25, z, radius * 0.85, dust, 32);
        spawnRingParticles(world, x, y + 0.25, z, radius * 0.45, dust, 18);
    }

    public static void playBurstPillar(ServerLevel world, double x, double y, double z, Element el, float radius, boolean meteorStyle) {
        int rgb = el.rgbColor() & 0xFFFFFF;
        int kind = meteorStyle ? GenshinNetworking.SkillVfxPayload.METEOR_IMPACT : GenshinNetworking.SkillVfxPayload.BURST_PILLAR;
        GenshinNetworking.broadcastSkillVfx(world, kind, x, y, z, 0f, 0f, radius, 1.05f, rgb, 0);
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SHOCKWAVE_RING,
                x, y + 0.15, z, 0f, 0f, radius * 1.15f, 0.78f, rgb, 2);
        DustParticleOptions dust = new DustParticleOptions(rgb, 1.8f);
        spawnRingParticles(world, x, y + 0.4, z, radius * 0.6, dust, 28);
        spawnRingParticles(world, x, y + 1.8, z, radius * 0.4, dust, 20);
        for (int dy = 0; dy < 12; dy++) {
            double a = dy * 0.7;
            world.sendParticles(dust, x + Math.cos(a) * 1.2, y + 0.5 + dy * 0.65, z + Math.sin(a) * 1.2, 2, 0.2, 0.1, 0.2, 0.0);
        }
        world.sendParticles(ParticleTypes.END_ROD, x, y + 2.2, z, 18, 1.8, 2.2, 1.8, 0.08);
        ElementalCombatEngine.spawnElementParticles(world, x, y + 1.4, z, el, 34);
    }

    public static void playCameraLockMark(ServerLevel world, LivingEntity target, Element el) {
        int rgb = el.rgbColor() & 0xFFFFFF;
        GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.CAMERA_MARK,
                target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                0f, 0f, Math.max(1.1f, target.getBbWidth() * 1.35f), 0.75f, rgb, 0);
        DustParticleOptions dust = new DustParticleOptions(rgb, 1.35f);
        spawnRingParticles(world, target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(), 1.0, dust, 12);
    }

    public static void playDeployableAmbient(ServerLevel world, String kind, double x, double y, double z, Element el, int tick) {
        int rgb = el.rgbColor() & 0xFFFFFF;
        DustParticleOptions dust = new DustParticleOptions(rgb, 1.15f);
        if (kind.startsWith("ring_") || kind.startsWith("heal_ring_") || kind.startsWith("zone_")) {
            // Orbiting glowing elemental orbs circling around the character/zone!
            double baseAngle = (tick * 0.22);
            double orbitR = kind.startsWith("zone_") ? 3.2 : 2.1;
            for (int k = 0; k < 3; k++) {
                double a = baseAngle + k * (Math.PI * 2.0 / 3.0);
                double px = x + Math.cos(a) * orbitR;
                double pz = z + Math.sin(a) * orbitR;
                world.sendParticles(dust, px, y + 0.95, pz, 2, 0.08, 0.12, 0.08, 0.0);
            }
            if (tick % 18 == 0) {
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.SHOCKWAVE_RING,
                        x, y + 0.12, z, 0f, 0f, (float) orbitR + 0.5f, 0.45f, rgb, 0);
            }
        } else if (kind.startsWith("turret_") || kind.startsWith("sakura_")) {
            // Floating luminous elemental turret crystal / Oz / Salon pet / Sesshou Sakura totem!
            world.sendParticles(dust, x, y + 0.9, z, 4, 0.22, 0.30, 0.22, 0.0);
            world.sendParticles(ParticleTypes.END_ROD, x, y + 1.1, z, 1, 0.1, 0.1, 0.1, 0.01);
            if (tick % 24 == 0) {
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.CATALYST_ORB,
                        x, y + 0.9, z, 0f, 0f, 1.0f, 0.65f, rgb, 0);
            }
        } else if (kind.startsWith("heal_pulse_")) {
            double a = tick * 0.25;
            world.sendParticles(dust, x + Math.cos(a) * 1.5, y + 0.4, z + Math.sin(a) * 1.5, 2, 0.1, 0.1, 0.1, 0.0);
            if (tick % 24 == 0) {
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.FIELD_CIRCLE,
                        x, y + 0.08, z, 0f, 0f, 4.2f, 0.9f, rgb, 0);
            }
        }
    }

    private static void spawnArcParticles(ServerLevel world, Vec3 center, Vec3 look, Vec3 right,
                                          DustParticleOptions dust, Element el, double radius, int count, int comboStep) {
        double tilt = switch (comboStep % 4) {
            case 0 -> 0.22;
            case 1 -> -0.25;
            case 2 -> 0.48;
            default -> 0.0;
        };
        for (int i = 0; i < count; i++) {
            double t = -0.5 + (double) i / Math.max(1, count - 1); // -0.5 .. +0.5
            double ang = t * Math.PI * 0.95;
            Vec3 p = center
                    .add(right.scale(Math.sin(ang) * radius))
                    .add(look.scale((Math.cos(ang) - 0.55) * radius * 0.75))
                    .add(0, t * radius * tilt, 0);
            world.sendParticles(dust, p.x, p.y, p.z, 1, 0.04, 0.04, 0.04, 0.0);
        }
        if (el != Element.PHYSICAL) {
            ElementalCombatEngine.spawnElementParticles(world, center.x, center.y, center.z, el, 5);
        }
    }

    private static void spawnRingParticles(ServerLevel world, double x, double y, double z,
                                           double radius, DustParticleOptions dust, int count) {
        for (int i = 0; i < count; i++) {
            double a = (Math.PI * 2.0 * i) / count;
            world.sendParticles(dust, x + Math.cos(a) * radius, y, z + Math.sin(a) * radius, 1, 0.05, 0.05, 0.05, 0.0);
        }
    }
}
