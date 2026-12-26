package com.genshincraft.world;

import com.genshincraft.artifact.ArtifactGenerator;
import com.genshincraft.artifact.ArtifactInstance;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.character.AbilityVfxEngine;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.economy.MinecraftProgressionMaterials;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.element.ReactionType;
import com.genshincraft.entity.ElementalSlimeAccess;
import com.genshincraft.item.ModItems;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.party.PartyManager;
import com.genshincraft.sound.GenshinSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rare World Bosses — GenshinCraft Local Legends (2,500 HP each!):
 * - Uses iconic vanilla Minecraft mob models with authentic Genshin Impact Local Legend mechanics:
 *   Liam, Rocky Avildsen, Vivianne of the Lake, Ninianne of the Lake, Cocijo, He Never Dies,
 *   Sappho Amidst the Waves, Balachko, Polychrome Tri-Star Vasily, and Ichcahuipilli's Aegis.
 * - Highlighted via native glowing silhouette + custom Boss Bar + through-walls golden-crimson X-ray beacon!
 * - Drops a massive bounty of thematic Minecraft mob materials, Gems, Books, Crown, Fates,
 *   and THREE guaranteed random 5★ Artifacts!
 */
public final class LocalLegendManager {
    public static final double LOCAL_LEGEND_MAX_HP = 2500.0;
    public static final int GUARANTEED_FIVE_STAR_ARTIFACTS = 3;
    public static final String LEGEND_TAG = "genshincraft_local_legend";

    private static final Random RNG = new Random();

    public enum LegendType {
        LIAM("liam", "Liam · Overloaded Bomber", Element.PYRO, 0xFF6A38, BossEvent.BossBarColor.RED),
        ROCKY_AVILDSEN("rocky", "Rocky Avildsen · Pugilist", Element.GEO, 0xF2C24B, BossEvent.BossBarColor.YELLOW),
        VIVIANNE("vivianne", "Vivianne of the Lake", Element.HYDRO, 0x38C6FF, BossEvent.BossBarColor.BLUE),
        NINIANNE("ninianne", "Ninianne of the Lake", Element.HYDRO, 0x4CE4FF, BossEvent.BossBarColor.BLUE),
        COCIJO("cocijo", "Cocijo · Thunderhide", Element.ELECTRO, 0xC670FF, BossEvent.BossBarColor.PURPLE),
        HE_NEVER_DIES("capybara", "He Never Dies", Element.GEO, 0xFFA644, BossEvent.BossBarColor.YELLOW),
        SAPPHO("sappho", "Sappho Amidst the Waves", Element.CRYO, 0x8CEFFF, BossEvent.BossBarColor.WHITE),
        BALACHKO("balachko", "Balachko · Shadowblade", Element.PYRO, 0xFF4238, BossEvent.BossBarColor.RED),
        VASILY("vasily", "Polychrome Tri-Star: Vasily", Element.PYRO, 0xFF7A38, BossEvent.BossBarColor.RED),
        ICHCAHUIPILLI("ichcahuipilli", "Ichcahuipilli's Aegis", Element.ABYSS, 0xA858FF, BossEvent.BossBarColor.PURPLE);

        public final String id;
        public final String displayName;
        public final Element element;
        public final int rgb;
        public final BossEvent.BossBarColor barColor;

        LegendType(String id, String displayName, Element element, int rgb, BossEvent.BossBarColor barColor) {
            this.id = id;
            this.displayName = displayName;
            this.element = element;
            this.rgb = rgb;
            this.barColor = barColor;
        }

        public static LegendType fromId(String raw) {
            if (raw == null || raw.isBlank()) return null;
            String k = raw.trim().toLowerCase(Locale.ROOT);
            for (LegendType t : values()) {
                if (t.id.equals(k) || t.name().equalsIgnoreCase(k)) return t;
            }
            return null;
        }
    }

    private static final class ActiveLegend {
        final UUID mobUuid;
        final String dimId;
        final LegendType type;
        final ServerBossEvent bossBar;
        int skillTimer = 60;
        int mechanicChargeTicks = 0; // He Never Dies charge telegraph
        int stunnedTicks = 0;
        int cocijoShieldHitsLeft = 0; // Cocijo 34-hit Electro reflection shield!
        int curseStackCounter = 0;    // Ichcahuipilli's Aegis curse stacks
        int idleAwayTicks = 0;
        double lastX, lastY, lastZ;

        ActiveLegend(UUID mobUuid, String dimId, LegendType type, double x, double y, double z) {
            this.mobUuid = mobUuid;
            this.dimId = dimId;
            this.type = type;
            this.lastX = x; this.lastY = y; this.lastZ = z;
            this.bossBar = new ServerBossEvent(
                    UUID.randomUUID(),
                    Component.literal("★ LOCAL LEGEND: " + type.displayName + " ★").withStyle(s -> s.withColor(type.rgb)),
                    type.barColor,
                    BossEvent.BossBarOverlay.NOTCHED_10
            );
            this.bossBar.setProgress(1.0f);
        }
    }

    private static final Map<UUID, ActiveLegend> ACTIVE_LEGENDS = new ConcurrentHashMap<>();

    private LocalLegendManager() {}

    public static boolean isLocalLegend(LivingEntity entity) {
        return entity != null && (ACTIVE_LEGENDS.containsKey(entity.getUUID()) || entity.entityTags().contains(LEGEND_TAG));
    }

    /** Natural rare spawning + mechanic ticking for all active Local Legends. */
    public static void tick(MinecraftServer server) {
        if (server == null) return;
        long time = server.overworld().getGameTime();

        // 1. Tick all active Local Legends
        Iterator<Map.Entry<UUID, ActiveLegend>> it = ACTIVE_LEGENDS.entrySet().iterator();
        while (it.hasNext()) {
            ActiveLegend leg = it.next().getValue();
            ServerLevel world = findWorldById(server, leg.dimId);
            if (world == null) {
                leg.bossBar.removeAllPlayers();
                it.remove();
                continue;
            }
            Entity ent = world.getEntity(leg.mobUuid);
            if (!(ent instanceof Mob mob) || !mob.isAlive()) {
                leg.bossBar.removeAllPlayers();
                it.remove();
                continue;
            }

            leg.lastX = mob.getX();
            leg.lastY = mob.getY();
            leg.lastZ = mob.getZ();
            mob.setGlowingTag(true);
            leg.bossBar.setProgress(Math.max(0f, Math.min(1f, mob.getHealth() / Math.max(1f, mob.getMaxHealth()))));

            // Update Boss Bar visibility for players within 52 blocks
            ServerPlayer closestPlayer = null;
            double closestDistSq = Double.MAX_VALUE;
            for (ServerPlayer sp : world.players()) {
                double dSq = sp.distanceToSqr(mob);
                if (dSq <= 52.0 * 52.0) {
                    leg.bossBar.addPlayer(sp);
                } else {
                    leg.bossBar.removePlayer(sp);
                }
                if (dSq < closestDistSq) {
                    closestDistSq = dSq;
                    closestPlayer = sp;
                }
            }

            // Despawn if abandoned > 160 blocks away for > 6 minutes
            if (closestDistSq > 160.0 * 160.0) {
                leg.idleAwayTicks++;
                if (leg.idleAwayTicks > 7200) {
                    mob.discard();
                    leg.bossBar.removeAllPlayers();
                    it.remove();
                    continue;
                }
            } else {
                leg.idleAwayTicks = 0;
            }

            // Ambient highlight particles so Local Legends stand out dramatically
            if (time % 8 == 0) {
                world.sendParticles(new DustParticleOptions(leg.type.rgb, 1.8f),
                        mob.getX(), mob.getY() + mob.getBbHeight() + 0.35, mob.getZ(), 3, 0.45, 0.35, 0.45, 0.02);
            }

            if (leg.stunnedTicks > 0) {
                leg.stunnedTicks--;
                mob.getNavigation().stop();
                mob.setDeltaMovement(0, Math.min(0, mob.getDeltaMovement().y), 0);
                if (time % 6 == 0) {
                    world.sendParticles(ParticleTypes.CRIT, mob.getX(), mob.getY() + mob.getBbHeight(), mob.getZ(), 4, 0.4, 0.2, 0.4, 0.05);
                }
                continue;
            }

            if (closestPlayer != null && closestDistSq <= 36.0 * 36.0 && !closestPlayer.isCreative() && !closestPlayer.isSpectator()) {
                if (mob.getTarget() == null) {
                    mob.setTarget(closestPlayer);
                }
                tickLegendMechanics(world, mob, leg, closestPlayer, time);
            }
        }

        // 2. Rare natural Overworld/Nether/End spawning (checked every 200 ticks = 10s, ~1.0% chance -> ~1 every 15m!)
        if (time % 200 == 120) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (player.isSpectator()) continue;
                ServerLevel sw = player.level();
                String dimId = sw.dimension().identifier().toString();
                if (AbyssalDomainManager.isAbyssalDomain(sw)) continue; // Never inside Abyssal Domain!
                if (hasActiveLegendNear(dimId, player.getX(), player.getZ(), 140.0)) continue;
                if (ACTIVE_LEGENDS.size() >= 4) continue;
                if (RNG.nextDouble() < 0.010) {
                    LegendType picked = pickLegendForDimension(dimId);
                    spawnLocalLegendNear(sw, player, picked);
                }
            }
        }
    }

    private static void tickLegendMechanics(ServerLevel world, Mob mob, ActiveLegend leg, ServerPlayer target, long time) {
        Vec3 mPos = mob.position();
        Vec3 tPos = target.position();
        double dist = mPos.distanceTo(tPos);

        // Vivianne / Ninianne permanent Hydro aura
        if ((leg.type == LegendType.VIVIANNE || leg.type == LegendType.NINIANNE) && time % 10 == 0) {
            GenshinAttachments.getAura(mob).setAura(Element.HYDRO, 1.0f, 0.05f);
        }

        // He Never Dies charging Mega Tackle state
        if (leg.type == LegendType.HE_NEVER_DIES && leg.mechanicChargeTicks > 0) {
            leg.mechanicChargeTicks--;
            mob.getNavigation().stop();
            world.sendParticles(new DustParticleOptions(0xFFAA22, 2.0f), mPos.x, mPos.y + 1.1, mPos.z, 6, 0.7, 0.5, 0.7, 0.04);
            if (leg.mechanicChargeTicks == 0) {
                // Unleash devastating Mega Tackle toward player!
                Vec3 dir = tPos.subtract(mPos);
                double len = Math.max(0.1, dir.length());
                mob.setDeltaMovement((dir.x / len) * 1.45, 0.35, (dir.z / len) * 1.45);
                mob.syncVelocity = true;
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.GEO, 6.5f, 0.52f);
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.2f, 0.85f);
                if (dist <= 7.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 14.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.GEO, 1.5f, 90, "capybara_tackle");
                }
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.4, mPos.z, "★ MEGA TACKLE!", 0xFFFFB044, true, true);
            }
            return;
        }

        if (leg.skillTimer > 0) {
            leg.skillTimer--;
            return;
        }

        switch (leg.type) {
            case LIAM -> {
                // Rapid Pyro + Electro elemental bombs triggering Overloaded!
                leg.skillTimer = 55;
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.2, tPos.z, Element.PYRO, 4.2f, 0.42f);
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.25, tPos.z, Element.ELECTRO, 4.2f, 0.45f);
                world.sendParticles(ParticleTypes.EXPLOSION, tPos.x, tPos.y + 0.8, tPos.z, 2, 0.4, 0.3, 0.4, 0.02);
                world.playSound(null, tPos.x, tPos.y, tPos.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.85f, 1.15f);
                if (dist <= 16.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 8.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.PYRO, 1.0f, 90, "liam_pyro_" + time);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ELECTRO, 1.0f, 90, "liam_elec_" + time);
                }
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.4, mPos.z, "⚡ LIAM: OVERLOAD VOLLEY!", 0xFFFF7A38, true, true);
            }
            case ROCKY_AVILDSEN -> {
                // Heavy Geo ground-slam dash punch
                leg.skillTimer = 65;
                Vec3 dir = tPos.subtract(mPos).normalize();
                mob.setDeltaMovement(dir.x * 0.95, 0.28, dir.z * 0.95);
                mob.syncVelocity = true;
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.2, mPos.z, Element.GEO, 5.8f, 0.48f);
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.IRON_GOLEM_ATTACK, SoundSource.HOSTILE, 1.1f, 0.8f);
                if (dist <= 6.2) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 11.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.GEO, 1.5f, 90, "rocky_slam");
                }
            }
            case VIVIANNE, NINIANNE -> {
                // Sweeping Hydro tidal jet & water ring burst
                leg.skillTimer = 58;
                Vec3 diff = tPos.add(0, 1.0, 0).subtract(mPos.add(0, 1.3, 0));
                float yaw = (float) Math.atan2(-diff.x, diff.z);
                float pitch = (float) Math.atan2(-diff.y, Math.hypot(diff.x, diff.z));
                GenshinNetworking.broadcastSkillVfx(world, GenshinNetworking.SkillVfxPayload.BEAM_SHOT,
                        mPos.x, mPos.y + 1.3, mPos.z, yaw, pitch, (float) Math.min(16.0, Math.max(3.0, diff.length())),
                        0.50f, 0x38C6FF, 1);
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.25, mPos.z, Element.HYDRO, 6.2f, 0.48f);
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.HOSTILE, 1.1f, 0.9f);
                if (dist <= 12.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.HYDRO, 1.5f, 90, "hydro_legend_" + time);
                }
            }
            case COCIJO -> {
                // Thunderhide Electro Reflection Shield (34 hits) + spinning Electro storm!
                leg.skillTimer = 110;
                if (leg.cocijoShieldHitsLeft <= 0) {
                    leg.cocijoShieldHitsLeft = 34;
                    GenshinAttachments.getAura(mob).grantShield(Element.ELECTRO, 140.0f, 240, "cocijo");
                    AbilityVfxEngine.playShieldDome(world, mob, Element.ELECTRO, 2.8f);
                    GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.6, mPos.z,
                            "⚡ COCIJO: REFLECTION SHIELD (34 HITS)!", 0xFFD488FF, true, true);
                } else {
                    AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.ELECTRO, 6.5f, 0.50f);
                    if (dist <= 6.8) {
                        target.hurtServer(world, world.damageSources().mobAttack(mob), 9.0f);
                        ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ELECTRO, 1.0f, 90, "cocijo_spin");
                    }
                }
            }
            case HE_NEVER_DIES -> {
                // Telegraph Mega Tackle (3 seconds = 60 ticks; interruptible by Geo/Heavy/Overload!)
                leg.skillTimer = 115;
                leg.mechanicChargeTicks = 55;
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.HOGLIN_ANGRY, SoundSource.HOSTILE, 1.3f, 0.7f);
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z,
                        "⚠ CHARGING! Interrupt w/ Geo/Overload!", 0xFFFFCC44, true, true);
            }
            case SAPPHO -> {
                // Cryo musical rings & freezing spray!
                leg.skillTimer = 60;
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.25, mPos.z, Element.CRYO, 6.5f, 0.50f);
                ElementalCombatEngine.freezeWaterLayerAround(world, mPos.x, mPos.y, mPos.z, 4);
                world.playSound(null, mPos.x, mPos.y, mPos.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 1.0f, 1.4f);
                if (dist <= 8.5) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 8.5f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.CRYO, 1.5f, 90, "sappho_cryo");
                }
            }
            case BALACHKO -> {
                // Pyro dash + shadow clone distraction!
                leg.skillTimer = 85;
                Vec3 dir = tPos.subtract(mPos).normalize();
                mob.setDeltaMovement(dir.x * 1.15, 0.25, dir.z * 1.15);
                mob.syncVelocity = true;
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.2, mPos.z, Element.PYRO, 5.2f, 0.45f);
                if (dist <= 6.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 10.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.PYRO, 1.5f, 90, "balachko_blade");
                }
                GenshinNetworking.broadcastPopup(world, mPos.x, mPos.y + 2.5, mPos.z, "🔥 BALACHKO: SHADOW BLITZ!", 0xFFFF5538, true, true);
            }
            case VASILY -> {
                // Fatui Pyro Shield + triple flame burst!
                leg.skillTimer = 80;
                AuraState ma = GenshinAttachments.getAura(mob);
                if (!ma.hasShield()) {
                    ma.grantShield(Element.PYRO, 120.0f, 240, "vasily");
                    AbilityVfxEngine.playShieldDome(world, mob, Element.PYRO, 2.5f);
                }
                AbilityVfxEngine.playShockwave(world, tPos.x, tPos.y + 0.2, tPos.z, Element.PYRO, 4.6f, 0.42f);
                if (dist <= 15.0) {
                    target.hurtServer(world, world.damageSources().mobAttack(mob), 9.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.PYRO, 1.5f, 90, "vasily_shot");
                }
            }
            case ICHCAHUIPILLI -> {
                // Abyssal Curse Duel: drains slight HP while empowering player's DMG stacks for high-risk fight!
                leg.skillTimer = 90;
                AbilityVfxEngine.playShockwave(world, mPos.x, mPos.y + 0.3, mPos.z, Element.ABYSS, 7.5f, 0.55f);
                world.sendParticles(ParticleTypes.WITCH, tPos.x, tPos.y + 1.0, tPos.z, 16, 0.6, 0.6, 0.6, 0.04);
                if (dist <= 14.0) {
                    leg.curseStackCounter = Math.min(6, leg.curseStackCounter + 1);
                    target.hurtServer(world, world.damageSources().magic(), 3.0f);
                    ElementalCombatEngine.applyExternalElement(world, target, mob, Element.ABYSS, 1.0f, 90, "wayob_curse");
                    PlayerGenshinData pd = GenshinAttachments.getPlayerData(target);
                    pd.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod(
                            "wayob_curse_dmg", "ichcahuipilli", true, false, null,
                            com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 220)
                            .dmgBonus(0.25 * leg.curseStackCounter));
                    GenshinNetworking.broadcastPopup(world, tPos.x, tPos.y + 2.3, tPos.z,
                            "✦ WAYOB CURSE ×" + leg.curseStackCounter + " (+" + (25 * leg.curseStackCounter) + "% DMG!)",
                            0xFFC878FF, true, true);
                }
            }
        }
    }

    /** Called when a Local Legend takes a hit (handles Cocijo Electro Reflection & He Never Dies Charge Interrupt!). */
    public static void onLegendDamaged(ServerLevel world, LivingEntity victim, LivingEntity attacker, Element hitEl, boolean isBlunt) {
        ActiveLegend leg = ACTIVE_LEGENDS.get(victim.getUUID());
        if (leg == null) return;

        // 1. Cocijo: 34-hit Electro Reflection Shield zaps attacker back!
        if (leg.type == LegendType.COCIJO && leg.cocijoShieldHitsLeft > 0) {
            leg.cocijoShieldHitsLeft--;
            if (attacker != null && attacker.isAlive() && attacker.distanceToSqr(victim) <= 144.0) {
                attacker.hurtServer(world, world.damageSources().mobAttack(victim), 2.5f);
                ElementalCombatEngine.applyExternalElement(world, attacker, victim, Element.ELECTRO, 0.5f, 90, "cocijo_reflect");
                world.sendParticles(ParticleTypes.ELECTRIC_SPARK, attacker.getX(), attacker.getY() + 1.0, attacker.getZ(), 8, 0.35, 0.4, 0.35, 0.06);
            }
            if (leg.cocijoShieldHitsLeft == 0) {
                leg.stunnedTicks = 80;
                GenshinAttachments.getAura(victim).clearShield();
                GenshinNetworking.broadcastPopup(world, victim.getX(), victim.getY() + 2.6, victim.getZ(),
                        "★ COCIJO SHIELD SHATTERED!", 0xFF88FFAA, true, true);
            }
        }

        // 2. He Never Dies: Heavy / Geo / Pyro-Electro attack interrupts charging Mega Tackle -> 4s Stun!
        if (leg.type == LegendType.HE_NEVER_DIES && leg.mechanicChargeTicks > 0 && (isBlunt || hitEl == Element.GEO)) {
            leg.mechanicChargeTicks = 0;
            leg.stunnedTicks = 80;
            world.playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.85f, 1.25f);
            GenshinNetworking.broadcastPopup(world, victim.getX(), victim.getY() + 2.6, victim.getZ(),
                    "★ INTERRUPTED & STUNNED!", 0xFF88FFAA, true, true);
        }
    }

    /** Awards massive thematic mob materials + THREE guaranteed random 5★ Artifacts when a Local Legend is slain! */
    public static void onLegendKilled(ServerLevel world, LivingEntity mob, ServerPlayer killer) {
        ActiveLegend leg = ACTIVE_LEGENDS.remove(mob.getUUID());
        if (leg == null && !mob.entityTags().contains(LEGEND_TAG)) return;
        LegendType type = leg != null ? leg.type : LegendType.ROCKY_AVILDSEN;
        if (leg != null) leg.bossBar.removeAllPlayers();

        double x = mob.getX(), y = mob.getY() + 0.6, z = mob.getZ();
        world.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, x, y + 0.5, z, 45, 1.4, 1.2, 1.4, 0.15);
        world.playSound(null, x, y, z, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.0f);

        // 1. Drop MASSIVE amount of thematic Minecraft mob materials!
        List<ItemStack> drops = buildMassiveMaterialDrops(type);
        for (ItemStack st : drops) {
            ItemEntity ie = new ItemEntity(world, x, y, z, st);
            ie.setDeltaMovement((RNG.nextDouble() - 0.5) * 0.25, 0.35, (RNG.nextDouble() - 0.5) * 0.25);
            world.addFreshEntity(ie);
        }

        // 2. Grant THREE guaranteed random 5★ Artifacts + Genshin progression materials to killer!
        if (killer != null) {
            PlayerGenshinData data = GenshinAttachments.getPlayerData(killer);
            ArtifactSet[] sets = ArtifactSet.values();
            StringBuilder artSummary = new StringBuilder();
            for (int i = 0; i < GUARANTEED_FIVE_STAR_ARTIFACTS; i++) {
                ArtifactSet set = sets[RNG.nextInt(sets.length)];
                ArtifactInstance art = ArtifactGenerator.generateRandom(set, 5, RNG);
                data.artifacts.put(art.uuid, art);
                if (i > 0) artSummary.append(" · ");
                artSummary.append("5★ ").append(set.displayName()).append(" ").append(art.slot.name());
            }
            data.crowns += 1;
            data.talentBooks += 8;
            data.dustOfAzoth += 20;
            data.addGems(type.element == Element.PHYSICAL ? Element.GEO : type.element, MinecraftProgressionMaterials.TIER_GEM, 2);
            for (Element el : Element.sevenElements()) {
                data.addGems(el, MinecraftProgressionMaterials.TIER_STONE, 2);
            }
            ItemStack fates = new ItemStack(ModItems.INTERTWINED_FATE, 2);
            if (!killer.getInventory().add(fates)) {
                world.addFreshEntity(new ItemEntity(world, x, y, z, fates));
            }
            // Guaranteed 1× Dust of Enlightenment (Substat-Correcting Feather)!
            ItemStack feather = new ItemStack(ModItems.DUST_OF_ENLIGHTENMENT, 1);
            if (!killer.getInventory().add(feather)) {
                world.addFreshEntity(new ItemEntity(world, x, y, z, feather));
            }
            PartyManager.syncToClient(killer);

            killer.sendSystemMessage(Component.literal("★ LOCAL LEGEND DEFEATED: " + type.displayName + "!")
                    .withStyle(s -> s.withColor(0xFFD740)));
            killer.sendSystemMessage(Component.literal("  ✦ Guaranteed 3× 5★ Artifacts: " + artSummary)
                    .withStyle(s -> s.withColor(0xFFEE88)));
            killer.sendSystemMessage(Component.literal("  ✦ Bonus Rewards: 1× Dust of Enlightenment (Substat Feather) + Massive Mob Materials + 1 Crown + 8 Talent Books + 2 Intertwined Fates + Elemental Gems!")
                    .withStyle(s -> s.withColor(0x88FFCC)));
        }
    }

    public static List<ItemStack> buildMassiveMaterialDrops(LegendType type) {
        List<ItemStack> list = new ArrayList<>();
        switch (type) {
            case LIAM -> {
                list.add(new ItemStack(Items.GUNPOWDER, 64));
                list.add(new ItemStack(Items.REDSTONE, 64));
                list.add(new ItemStack(Items.BLAZE_ROD, 24));
                list.add(new ItemStack(Items.GLOWSTONE_DUST, 48));
            }
            case ROCKY_AVILDSEN -> {
                list.add(new ItemStack(Items.EMERALD, 48));
                list.add(new ItemStack(Items.IRON_INGOT, 64));
                list.add(new ItemStack(Items.DIAMOND, 12));
            }
            case VIVIANNE, NINIANNE -> {
                list.add(new ItemStack(Items.PRISMARINE_SHARD, 64));
                list.add(new ItemStack(Items.PRISMARINE_CRYSTALS, 48));
                list.add(new ItemStack(Items.SLIME_BALL, 64));
                list.add(new ItemStack(Items.COPPER_INGOT, 64));
            }
            case COCIJO -> {
                list.add(new ItemStack(Items.REDSTONE_BLOCK, 16));
                list.add(new ItemStack(Items.AMETHYST_SHARD, 64));
                list.add(new ItemStack(Items.IRON_INGOT, 64));
                list.add(new ItemStack(Items.PHANTOM_MEMBRANE, 24));
            }
            case HE_NEVER_DIES -> {
                list.add(new ItemStack(Items.LEATHER, 64));
                list.add(new ItemStack(Items.GOLD_INGOT, 48));
                list.add(new ItemStack(Items.QUARTZ, 64));
                list.add(new ItemStack(Items.DIAMOND, 10));
            }
            case SAPPHO -> {
                list.add(new ItemStack(Items.BONE, 64));
                list.add(new ItemStack(Items.BLUE_ICE, 32));
                list.add(new ItemStack(Items.LAPIS_LAZULI, 64));
                list.add(new ItemStack(Items.ARROW, 64));
            }
            case BALACHKO -> {
                list.add(new ItemStack(Items.BLAZE_ROD, 36));
                list.add(new ItemStack(Items.COAL, 64));
                list.add(new ItemStack(Items.BONE, 64));
                list.add(new ItemStack(Items.GOLD_INGOT, 48));
            }
            case VASILY -> {
                list.add(new ItemStack(Items.EMERALD, 48));
                list.add(new ItemStack(Items.BLAZE_POWDER, 64));
                list.add(new ItemStack(Items.GUNPOWDER, 64));
                list.add(new ItemStack(Items.IRON_INGOT, 48));
            }
            case ICHCAHUIPILLI -> {
                list.add(new ItemStack(Items.ENDER_PEARL, 32));
                list.add(new ItemStack(Items.OBSIDIAN, 32));
                list.add(new ItemStack(Items.AMETHYST_SHARD, 64));
                list.add(new ItemStack(Items.GHAST_TEAR, 16));
            }
        }
        return list;
    }

    /** Spawns a specific (or random) 2,500 HP Local Legend near {@code player}. */
    public static Mob spawnLocalLegendNear(ServerLevel world, ServerPlayer player, LegendType type) {
        if (world == null || player == null) return null;
        if (type == null) type = LegendType.values()[RNG.nextInt(LegendType.values().length)];

        double ang = RNG.nextDouble() * Math.PI * 2.0;
        double dist = 16.0 + RNG.nextDouble() * 14.0;
        int sx = (int) Math.round(player.getX() + Math.cos(ang) * dist);
        int sz = (int) Math.round(player.getZ() + Math.sin(ang) * dist);
        int sy = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz);
        if (sy <= world.getMinY() + 2 || sy >= world.getMaxY() - 4) {
            sy = (int) player.getY() + 1;
        }
        return spawnLocalLegendAt(world, new BlockPos(sx, sy, sz), type, player);
    }

    public static Mob spawnLocalLegendAt(ServerLevel world, BlockPos pos, LegendType type, ServerPlayer announceTo) {
        Mob mob = createMobForLegend(world, type);
        if (mob == null) return null;

        mob.snapTo(pos.getX() + 0.5, pos.getY() + 0.2, pos.getZ() + 0.5, RNG.nextFloat() * 360f, 0f);
        var hpAttr = mob.getAttribute(Attributes.MAX_HEALTH);
        if (hpAttr != null) hpAttr.setBaseValue(LOCAL_LEGEND_MAX_HP);
        mob.setHealth((float) LOCAL_LEGEND_MAX_HP);
        var atkAttr = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atkAttr != null) atkAttr.setBaseValue(Math.max(9.0, atkAttr.getBaseValue() * 2.2));
        var kbAttr = mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kbAttr != null) kbAttr.setBaseValue(0.85);
        var scaleAttr = mob.getAttribute(Attributes.SCALE);
        if (scaleAttr != null) scaleAttr.setBaseValue(type == LegendType.HE_NEVER_DIES ? 1.50 : 1.35);
        var followAttr = mob.getAttribute(Attributes.FOLLOW_RANGE);
        if (followAttr != null) followAttr.setBaseValue(48.0);

        mob.setPersistenceRequired();
        mob.setGlowingTag(true);
        mob.addTag(LEGEND_TAG);
        mob.setCustomName(Component.literal("★ " + type.displayName + " ★").withStyle(s -> s.withColor(type.rgb)));
        mob.setCustomNameVisible(true);

        if (mob instanceof Hoglin hog) {
            hog.setImmuneToZombification(true);
        }
        if (type == LegendType.NINIANNE && mob instanceof Slime slime) {
            slime.setSize(4, true);
            if (slime instanceof ElementalSlimeAccess acc) acc.genshincraft$setSlimeElement(Element.HYDRO);
            if (hpAttr != null) hpAttr.setBaseValue(LOCAL_LEGEND_MAX_HP);
            mob.setHealth((float) LOCAL_LEGEND_MAX_HP);
        }
        if (type == LegendType.VIVIANNE) {
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
        } else if (type == LegendType.BALACHKO) {
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_SWORD));
        } else if (type == LegendType.VASILY) {
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
        } else if (type == LegendType.ROCKY_AVILDSEN) {
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) mob.setDropChance(slot, 0.0f);

        world.addFreshEntity(mob);
        ActiveLegend active = new ActiveLegend(mob.getUUID(), world.dimension().identifier().toString(),
                type, mob.getX(), mob.getY(), mob.getZ());
        ACTIVE_LEGENDS.put(mob.getUUID(), active);

        for (ServerPlayer sp : world.players()) {
            if (sp.distanceToSqr(mob) <= 96.0 * 96.0 || sp == announceTo) {
                sp.sendSystemMessage(Component.literal("★ LOCAL LEGEND APPEARED: " + type.displayName
                        + " (2,500 HP) at [" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "]!")
                        .withStyle(s -> s.withColor(type.rgb)));
            }
        }
        SandstormAndRimegrassManager.syncWorldZones(world);
        return mob;
    }

    private static Mob createMobForLegend(ServerLevel world, LegendType type) {
        return switch (type) {
            case LIAM -> EntityTypes.WITCH.create(world, EntitySpawnReason.EVENT);
            case ROCKY_AVILDSEN -> EntityTypes.VINDICATOR.create(world, EntitySpawnReason.EVENT);
            case VIVIANNE -> EntityTypes.DROWNED.create(world, EntitySpawnReason.EVENT);
            case NINIANNE -> EntityTypes.SLIME.create(world, EntitySpawnReason.EVENT);
            case COCIJO -> EntityTypes.RAVAGER.create(world, EntitySpawnReason.EVENT);
            case HE_NEVER_DIES -> EntityTypes.HOGLIN.create(world, EntitySpawnReason.EVENT);
            case SAPPHO -> EntityTypes.STRAY.create(world, EntitySpawnReason.EVENT);
            case BALACHKO -> EntityTypes.WITHER_SKELETON.create(world, EntitySpawnReason.EVENT);
            case VASILY -> EntityTypes.PILLAGER.create(world, EntitySpawnReason.EVENT);
            case ICHCAHUIPILLI -> EntityTypes.ENDERMAN.create(world, EntitySpawnReason.EVENT);
        };
    }

    private static LegendType pickLegendForDimension(String dimId) {
        if ("minecraft:the_end".equals(dimId)) {
            return RNG.nextBoolean() ? LegendType.ICHCAHUIPILLI : LegendType.COCIJO;
        }
        if ("minecraft:the_nether".equals(dimId)) {
            LegendType[] nether = {LegendType.BALACHKO, LegendType.HE_NEVER_DIES, LegendType.VASILY, LegendType.LIAM};
            return nether[RNG.nextInt(nether.length)];
        }
        LegendType[] all = LegendType.values();
        return all[RNG.nextInt(all.length)];
    }

    private static boolean hasActiveLegendNear(String dimId, double x, double z, double radius) {
        double rSq = radius * radius;
        for (ActiveLegend leg : ACTIVE_LEGENDS.values()) {
            if (!leg.dimId.equals(dimId)) continue;
            double dx = leg.lastX - x, dz = leg.lastZ - z;
            if (dx * dx + dz * dz <= rSq) return true;
        }
        return false;
    }

    private static ServerLevel findWorldById(MinecraftServer server, String dimId) {
        for (ServerLevel lvl : server.getAllLevels()) {
            if (lvl.dimension().identifier().toString().equals(dimId)) return lvl;
        }
        return null;
    }

    /** Appends active Local Legend highlight beacons to synced world zones so clients draw through-walls markers! */
    public static void appendZoneSnapshots(ServerLevel world, List<GenshinNetworking.WorldZoneSnapshot> out) {
        String dimId = world.dimension().identifier().toString();
        for (ActiveLegend leg : ACTIVE_LEGENDS.values()) {
            if (!leg.dimId.equals(dimId)) continue;
            Entity ent = world.getEntity(leg.mobUuid);
            if (!(ent instanceof LivingEntity living) || !living.isAlive()) continue;
            out.add(new GenshinNetworking.WorldZoneSnapshot(
                    GenshinNetworking.ZONE_LOCAL_LEGEND,
                    living.getX(), living.getY(), living.getZ(),
                    living.getBbHeight(),
                    (int) Math.ceil(living.getHealth()),
                    (int) LOCAL_LEGEND_MAX_HP,
                    leg.type.rgb
            ));
        }
    }

    public static void clearAll(MinecraftServer server) {
        for (ActiveLegend leg : ACTIVE_LEGENDS.values()) {
            leg.bossBar.removeAllPlayers();
        }
        ACTIVE_LEGENDS.clear();
    }
}
