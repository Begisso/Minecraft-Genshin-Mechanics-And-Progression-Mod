package com.genshincraft.client.render;

import com.genshincraft.client.ClientGenshinState;

/**
 * Character-specific combat & burst pose animator for 3D GenshinCraft models.
 * Computes smooth keyframe-interpolated 6-bone poses (body translation + torso/head/arms/legs rotations)
 * cleanly decoupled from generic weapon fallback animations.
 *
 * Starting with Barbara (frame-matched to Genshin Impact gameplay: N1 right flick, N2 left sweep,
 * N3 playful hop swirl, N4 360° star-pentagram twirl, CA gather -> skyward rainbow crescendo,
 * E 360° idol spin, and Q Peace-Sign Close-Up -> Heart-Clasp Twirl -> Grand Spotlight Finale).
 */
public final class GenshinCharacterAnimator {
    private static final float PI = (float) Math.PI;
    private static final float TWO_PI = (float) (Math.PI * 2.0);

    public static final class PoseDelta {
        public boolean active = false;
        public float bodyOffsetY = 0.0f; // Negative = jump/tiptoe UP in MC model space!
        public float bodyX = 0.0f, bodyY = 0.0f, bodyZ = 0.0f;
        public float headX = 0.0f, headY = 0.0f, headZ = 0.0f;
        public boolean overrideHead = false;
        public float rArmX = 0.0f, rArmY = 0.0f, rArmZ = 0.0f;
        public boolean overrideRArm = false;
        public float lArmX = 0.0f, lArmY = 0.0f, lArmZ = 0.0f;
        public boolean overrideLArm = false;
        public float rLegX = 0.0f, rLegY = 0.0f, rLegZ = 0.0f;
        public float lLegX = 0.0f, lLegY = 0.0f, lLegZ = 0.0f;
        public float legBlend = 0.0f;
    }

    private GenshinCharacterAnimator() {}

    /**
     * Evaluates character-specific combat/skill/burst poses.
     * Returns {@code true} if a signature character pose was populated into {@code out}.
     */
    public static boolean evaluate(String charId, boolean inCombatSlot, boolean isMoving,
                                   long nowMs, float headPitch, float headYaw, PoseDelta out) {
        if (charId == null || !inCombatSlot) return false;
        if ("barbara".equals(charId)) {
            return evaluateBarbara(nowMs, headPitch, headYaw, out);
        }
        return false;
    }

    private static boolean evaluateBarbara(long nowMs, float headPitch, float headYaw, PoseDelta out) {
        // 1. ELEMENTAL BURST — Shining Miracle ♪ (synced 1:1 with CameraMixin over full Burst duration!)
        if (ClientGenshinState.isBurstCinematicActive()
                && "barbara".equals(ClientGenshinState.burstCinematicCharId)) {
            float p = ClientGenshinState.getBurstCinematicProgress(); // 0.0 -> 1.0
            out.active = true;
            out.overrideHead = true;
            out.overrideRArm = true;
            out.overrideLArm = true;

            if (p < 0.42f) {
                // Phase 1 (0:13.0): Iconic Peace-Sign Close-Up! Right hand raised beside cheek, playful tilt!
                float t = easeOutCubic(clamp01(p / 0.16f));
                float holdSway = (float) Math.sin(p * 10.0f) * 0.04f;
                out.bodyOffsetY = -0.02f * t;
                out.bodyX = -0.04f * t;
                out.bodyY = -0.18f * t;
                out.bodyZ = 0.05f * t;
                out.headX = -0.05f * t;
                out.headY = 0.16f * t;
                out.headZ = (0.16f + holdSway) * t;
                // Right arm lifted gracefully beside right cheek (V-sign pose!)
                out.rArmX = lerp(-0.20f, -2.08f, t);
                out.rArmY = lerp(0.0f, 0.44f, t);
                out.rArmZ = lerp(0.0f, -0.16f, t);
                // Left arm poised gently at side/waist
                out.lArmX = lerp(0.0f, -0.36f, t);
                out.lArmY = lerp(0.0f, -0.18f, t);
                out.lArmZ = lerp(0.0f, -0.38f, t);
                out.rLegX = 0.08f * t;
                out.lLegX = -0.06f * t;
                out.legBlend = t * 0.85f;
            } else if (p < 0.70f) {
                // Phase 2 (0:13.5): Heart-Clasp Twirl! Both hands drawn lovingly to chest/heart while turning!
                float t = smoothstep(0.42f, 0.62f, p);
                out.bodyOffsetY = -0.04f - 0.04f * (float) Math.sin(t * PI);
                out.bodyX = 0.04f * t;
                out.bodyY = lerp(-0.18f, 0.36f, t);
                out.bodyZ = lerp(0.05f, -0.06f, t);
                out.headX = lerp(-0.05f, 0.08f, t);
                out.headY = lerp(0.16f, -0.22f, t);
                out.headZ = lerp(0.16f, -0.10f, t);
                out.rArmX = lerp(-2.08f, -1.24f, t);
                out.rArmY = lerp(0.44f, 0.62f, t);
                out.rArmZ = lerp(-0.16f, -0.12f, t);
                out.lArmX = lerp(-0.36f, -1.24f, t);
                out.lArmY = lerp(-0.18f, -0.62f, t);
                out.lArmZ = lerp(-0.38f, 0.12f, t);
                out.rLegX = lerp(0.08f, -0.12f, t);
                out.lLegX = lerp(-0.06f, 0.22f, t);
                out.legBlend = 0.90f;
            } else {
                // Phase 3 (0:14.0-0:15.0): Grand Finale Stage Reveal! Flings both arms wide & skyward!
                float t = easeOutBack(clamp01((p - 0.70f) / 0.16f));
                float fadeEnd = p > 0.88f ? 1.0f - smoothstep(0.88f, 1.0f, p) : 1.0f;
                out.bodyOffsetY = -0.09f * t * fadeEnd;
                out.bodyX = -0.14f * t * fadeEnd;
                out.bodyY = lerp(0.36f, 0.0f, clamp01((p - 0.70f) / 0.14f)) * fadeEnd;
                out.bodyZ = 0.0f;
                out.headX = -0.18f * t * fadeEnd;
                out.headY = 0.0f;
                out.headZ = -0.06f * t * fadeEnd;
                out.rArmX = lerp(-1.24f, -2.18f, clamp01(t)) * fadeEnd;
                out.rArmY = lerp(0.62f, -0.24f, clamp01(t)) * fadeEnd;
                out.rArmZ = lerp(-0.12f, 0.96f, clamp01(t)) * fadeEnd;
                out.lArmX = lerp(-1.24f, -2.18f, clamp01(t)) * fadeEnd;
                out.lArmY = lerp(-0.62f, 0.24f, clamp01(t)) * fadeEnd;
                out.lArmZ = lerp(0.12f, -0.96f, clamp01(t)) * fadeEnd;
                out.rLegX = 0.34f * t * fadeEnd;
                out.lLegX = -0.10f * t * fadeEnd;
                out.legBlend = 0.85f * fadeEnd;
            }
            return true;
        }

        // 2. ELEMENTAL SKILL — Let the Show Begin ♪ (0:07.2-0:08.5): Joyful 360° idol spin + arms flung wide!
        float skillT = (nowMs - ClientGenshinState.lastGenshinSkillMs) / 680.0f;
        if (skillT >= 0.0f && skillT < 1.0f) {
            float env = (float) Math.sin(skillT * PI);
            float spin = easeInOutCubic(clamp01(skillT / 0.78f)) * TWO_PI;
            float openArms = smoothstep(0.15f, 0.45f, skillT) * (1.0f - smoothstep(0.75f, 1.0f, skillT));
            out.active = true;
            out.overrideRArm = true;
            out.overrideLArm = true;
            out.bodyOffsetY = -0.11f * env;
            out.bodyX = -0.08f * openArms;
            out.bodyY = spin;
            out.headZ = 0.14f * openArms;
            out.overrideHead = true;
            out.headX = -0.10f * openArms;
            out.headY = 0.0f;
            out.rArmX = -1.48f * openArms;
            out.rArmY = -0.22f * openArms;
            out.rArmZ = 0.92f * openArms;
            out.lArmX = -1.48f * openArms;
            out.lArmY = 0.22f * openArms;
            out.lArmZ = -0.92f * openArms;
            out.rLegX = 0.36f * env;
            out.lLegX = -0.20f * env;
            out.legBlend = env * 0.70f;
            return true;
        }

        // 3. CHARGED ATTACK — Gather to chest -> Skyward Rainbow Arch Crescendo (0:15.5-0:17.2)
        if (ClientGenshinState.lastAttackWasCharged) {
            float caT = (nowMs - ClientGenshinState.lastGenshinAttackMs) / 720.0f;
            if (caT >= 0.0f && caT < 1.0f) {
                out.active = true;
                out.overrideRArm = true;
                out.overrideLArm = true;
                if (caT < 0.36f) {
                    // Graceful gather to chest
                    float t = easeOutCubic(caT / 0.36f);
                    out.bodyOffsetY = 0.05f * t;
                    out.bodyX = 0.10f * t;
                    out.bodyY = -0.15f * t;
                    out.rArmX = lerp(-0.20f, -1.16f, t);
                    out.rArmY = lerp(0.0f, 0.56f, t);
                    out.rArmZ = 0.08f * t;
                    out.lArmX = lerp(-0.20f, -1.16f, t);
                    out.lArmY = lerp(0.0f, -0.56f, t);
                    out.lArmZ = -0.08f * t;
                } else {
                    // Joyful skyward release!
                    float t = clamp01((caT - 0.36f) / 0.28f);
                    float up = easeOutCubic(t);
                    float fade = caT > 0.74f ? 1.0f - smoothstep(0.74f, 1.0f, caT) : 1.0f;
                    out.bodyOffsetY = lerp(0.05f, -0.10f, up) * fade;
                    out.bodyX = lerp(0.10f, -0.14f, up) * fade;
                    out.bodyY = lerp(-0.15f, 0.0f, up) * fade;
                    out.rArmX = lerp(-1.16f, headPitch - 2.24f, up) * fade;
                    out.rArmY = lerp(0.56f, headYaw - 0.25f, up) * fade;
                    out.rArmZ = lerp(0.08f, 0.72f, up) * fade;
                    out.lArmX = lerp(-1.16f, headPitch - 2.24f, up) * fade;
                    out.lArmY = lerp(-0.56f, headYaw + 0.25f, up) * fade;
                    out.lArmZ = lerp(-0.08f, -0.72f, up) * fade;
                    out.rLegX = 0.28f * up * fade;
                    out.lLegX = -0.14f * up * fade;
                    out.legBlend = 0.65f * fade;
                }
                return true;
            }
        }

        // 4. NORMAL ATTACK 4-HIT COMBO (N1 right flick, N2 left sweep, N3 hop swirl, N4 360° star bloom!)
        int step = ClientGenshinState.genshinComboStep & 3;
        float naDur = (step == 3) ? 560.0f : (step == 2 ? 420.0f : 380.0f);
        float t = (nowMs - ClientGenshinState.lastGenshinAttackMs) / naDur;
        if (t >= 0.0f && t < 1.0f) {
            float env = (float) Math.sin(Math.pow(t, 0.78) * PI);
            out.active = true;
            out.overrideRArm = true;
            out.overrideLArm = true;

            switch (step) {
                case 0 -> {
                    // N1 (0:00.5 / 0:24.2): Snappy right-hand outward flick + playful balance pose!
                    float flick = easeOutCubic(clamp01(t / 0.52f));
                    out.bodyOffsetY = -0.02f * env;
                    out.bodyX = 0.07f * env;
                    out.bodyY = lerp(-0.14f, 0.30f, flick) * env;
                    out.bodyZ = -0.04f * env;
                    out.rArmX = (headPitch + lerp(-1.55f, -1.02f, flick)) * env;
                    out.rArmY = (headYaw + lerp(0.38f, -0.58f, flick)) * env;
                    out.rArmZ = 0.26f * env;
                    out.lArmX = 0.30f * env;
                    out.lArmY = -0.15f * env;
                    out.lArmZ = -0.46f * env;
                    out.rLegX = -0.22f * env;
                    out.lLegX = 0.24f * env;
                    out.legBlend = env * 0.45f;
                }
                case 1 -> {
                    // N2 (0:00.9 / 0:24.6): Mirror left-hand graceful splash sweep!
                    float flick = easeOutCubic(clamp01(t / 0.52f));
                    out.bodyOffsetY = -0.02f * env;
                    out.bodyX = 0.07f * env;
                    out.bodyY = lerp(0.16f, -0.32f, flick) * env;
                    out.bodyZ = 0.04f * env;
                    out.lArmX = (headPitch + lerp(-1.58f, -1.00f, flick)) * env;
                    out.lArmY = (headYaw + lerp(-0.38f, 0.58f, flick)) * env;
                    out.lArmZ = -0.26f * env;
                    out.rArmX = 0.32f * env;
                    out.rArmY = 0.15f * env;
                    out.rArmZ = 0.46f * env;
                    out.lLegX = -0.22f * env;
                    out.rLegX = 0.24f * env;
                    out.legBlend = env * 0.45f;
                }
                case 2 -> {
                    // N3 (0:01.3 / 0:25.0): Cute idol hop + swirling double-arm upward arc!
                    float arc = easeOutCubic(clamp01(t / 0.58f));
                    out.bodyOffsetY = -0.15f * env;
                    out.bodyX = -0.06f * env;
                    out.bodyY = lerp(-0.44f, 0.48f, arc) * env;
                    out.rArmX = (headPitch + lerp(-1.05f, -1.78f, arc)) * env;
                    out.rArmY = (headYaw - 0.18f) * env;
                    out.rArmZ = 0.56f * env;
                    out.lArmX = (headPitch + lerp(-1.05f, -1.78f, arc)) * env;
                    out.lArmY = (headYaw + 0.18f) * env;
                    out.lArmZ = -0.56f * env;
                    out.rLegX = 0.46f * env;
                    out.lLegX = -0.26f * env;
                    out.legBlend = env * 0.72f;
                }
                default -> {
                    // N4 (0:02.0 / 0:25.5): Signature 360° idol twirl -> joyful Star-Pentagram double-arm bloom!
                    float spin = easeOutCubic(clamp01(t / 0.54f)) * TWO_PI;
                    float present = smoothstep(0.28f, 0.56f, t) * (1.0f - smoothstep(0.80f, 1.0f, t));
                    out.bodyOffsetY = -0.08f * env;
                    out.bodyX = -0.08f * present;
                    out.bodyY = spin;
                    out.rArmX = (headPitch - 1.38f) * Math.max(present, env * 0.65f);
                    out.rArmY = (headYaw - 0.16f) * present;
                    out.rArmZ = (0.62f * present + 0.35f * env * (1.0f - present));
                    out.lArmX = (headPitch - 1.38f) * Math.max(present, env * 0.65f);
                    out.lArmY = (headYaw + 0.16f) * present;
                    out.lArmZ = -(0.62f * present + 0.35f * env * (1.0f - present));
                    out.rLegX = 0.52f * present;
                    out.lLegX = -0.10f * present;
                    out.legBlend = Math.max(present * 0.78f, env * 0.35f);
                }
            }
            return true;
        }
        return false;
    }

    private static float clamp01(float x) {
        return x < 0.0f ? 0.0f : Math.min(1.0f, x);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float easeOutCubic(float t) {
        float inv = 1.0f - t;
        return 1.0f - inv * inv * inv;
    }

    private static float easeInOutCubic(float t) {
        return t < 0.5f ? 4.0f * t * t * t : 1.0f - (float) Math.pow(-2.0 * t + 2.0, 3.0) * 0.5f;
    }

    private static float easeOutBack(float t) {
        float c1 = 1.70158f;
        float c3 = c1 + 1.0f;
        float m = t - 1.0f;
        return 1.0f + c3 * m * m * m + c1 * m * m;
    }

    private static float smoothstep(float e0, float e1, float x) {
        float t = clamp01((x - e0) / (e1 - e0));
        return t * t * (3.0f - 2.0f * t);
    }
}
