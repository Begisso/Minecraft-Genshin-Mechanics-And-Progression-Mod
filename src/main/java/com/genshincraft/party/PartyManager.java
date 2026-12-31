package com.genshincraft.party;

import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterInstance;
import com.genshincraft.character.ComputedStats;
import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.element.AuraState;
import com.genshincraft.element.Element;
import com.genshincraft.element.ElementalCombatEngine;
import com.genshincraft.item.CharacterSlotItem;
import com.genshincraft.item.ModItems;
import com.genshincraft.network.GenshinNetworking;
import com.genshincraft.sound.GenshinSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

public final class PartyManager {
    private PartyManager() {}

    public static void enforceHotbarSlots(ServerPlayer player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        Inventory inv = player.getInventory();

        // Characters must NEVER occupy the off-hand or any inventory slot outside hotbar 1-4!
        if (player.getOffhandItem().getItem() instanceof CharacterSlotItem) {
            player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        }
        for (int s = 4; s < inv.getContainerSize(); s++) {
            if (inv.getItem(s).getItem() instanceof CharacterSlotItem) {
                inv.setItem(s, ItemStack.EMPTY);
            }
        }
        if (player.containerMenu != null && player.containerMenu.getCarried().getItem() instanceof CharacterSlotItem) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
        }

        for (int slot = 0; slot < 4; slot++) {
            CharacterInstance ci = data.getPartyCharacter(slot);
            CharacterDef def = ci.def();
            ItemStack current = inv.getItem(slot);

            if (!current.isEmpty() && !(current.getItem() instanceof CharacterSlotItem)) {
                ItemStack displaced = current.copy();
                inv.setItem(slot, ItemStack.EMPTY);
                if (!inv.add(displaced)) {
                    boolean placed = false;
                    for (int s = 4; s < 36; s++) {
                        if (inv.getItem(s).isEmpty()) {
                            inv.setItem(s, displaced);
                            placed = true;
                            break;
                        }
                    }
                    if (!placed) {
                        player.drop(displaced, false, Prediction.SERVER_ONLY);
                    }
                }
            }

            ItemStack token = createSlotToken(ci, def, slot == data.activePartyIndex);
            if (!isSameSlotToken(inv.getItem(slot), ci, slot == data.activePartyIndex)) {
                inv.setItem(slot, token);
            }
        }
    }

    public static ItemStack createSlotToken(CharacterInstance ci, CharacterDef def, boolean active) {
        ItemStack stack = new ItemStack(ModItems.CHARACTER_SLOT, 1);
        CompoundTag tag = new CompoundTag();
        tag.putString("charId", ci.characterId);
        tag.putString("element", def.element().id());
        tag.putInt("lv", ci.level);
        tag.putBoolean("active", active);
        tag.putBoolean("ko", ci.ko);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));

        String prefix = ci.ko ? "[KO] " : (active ? "★ " : "");
        stack.set(DataComponents.CUSTOM_NAME,
                Component.literal(prefix + def.displayName() + " Lv." + ci.level)
                        .withStyle(s -> s.withColor(def.element().rgbColor()).withItalic(false)));
        return stack;
    }

    private static boolean isSameSlotToken(ItemStack stack, CharacterInstance ci, boolean active) {
        if (stack.isEmpty() || !(stack.getItem() instanceof CharacterSlotItem)) return false;
        CustomData comp = stack.get(DataComponents.CUSTOM_DATA);
        if (comp == null) return false;
        CompoundTag tag = comp.copyTag();
        return ci.characterId.equals(tag.getStringOr("charId", ""))
                && ci.level == tag.getIntOr("lv", 0)
                && active == tag.getBooleanOr("active", false)
                && ci.ko == tag.getBooleanOr("ko", false);
    }

    /** Returns true if switching from active slot to {@code targetSlot} is blocked by Anastasya's dual-mode Stellar lock. */
    public static boolean isBlockedByAnastasyaLock(PlayerGenshinData data, int targetSlot) {
        if (data == null || targetSlot < 0 || targetSlot >= 4) return false;
        if (data.anastasyaStellarRemaining <= 0 || data.anastasyaModeTicks <= 0) return false;
        CharacterInstance prev = data.getActiveCharacter();
        CharacterInstance target = data.getPartyCharacter(targetSlot);
        if (prev == null || target == null) return false;
        if (data.anastasyaMode == 2 && "anastasya".equals(prev.characterId) && targetSlot != data.activePartyIndex) {
            return true;
        }
        return data.anastasyaMode == 1 && "anastasya".equals(target.characterId) && targetSlot != data.activePartyIndex;
    }

    private static void snapHotbarBackToActive(ServerPlayer player, PlayerGenshinData data) {
        int activeIdx = Math.max(0, Math.min(3, data.activePartyIndex));
        player.getInventory().setSelectedSlot(activeIdx);
        if (player.connection != null) {
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket(activeIdx));
        }
    }

    public static boolean switchActiveSlot(ServerPlayer player, int targetSlot, boolean force) {
        if (targetSlot < 0 || targetSlot >= 4) return false;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        if (!force && targetSlot == data.activePartyIndex) return false;
        if (!force && data.swapCooldownTicks > 0) return false;

        CharacterInstance target = data.getPartyCharacter(targetSlot);
        if (target.ko) {
            snapHotbarBackToActive(player, data);
            data.swapCooldownTicks = 12;
            GenshinSounds.play(player.level(), player.getX(), player.getY() + 1.0, player.getZ(),
                    GenshinSounds.COMBAT_CHAR_SWAP_FAIL, SoundSource.PLAYERS, 0.8f, 1.0f);
            player.sendOverlayMessage(Component.literal(target.def().displayName() + " is KO'd! Heal or revive them first.")
                    .withStyle(s -> s.withColor(0xFF6666)));
            return false;
        }

        CharacterInstance prev = data.getActiveCharacter();
        // Anastasya Dual-Mode Swap-Lock: snap hotbar back & debounce fail sound so trying to swap NEVER spams!
        if (!force && data.anastasyaStellarRemaining > 0 && data.anastasyaModeTicks > 0) {
            if (data.anastasyaMode == 2 && "anastasya".equals(prev.characterId)) {
                snapHotbarBackToActive(player, data);
                data.swapCooldownTicks = 12;
                GenshinSounds.play(player.level(), player.getX(), player.getY() + 1.0, player.getZ(),
                        GenshinSounds.COMBAT_CHAR_SWAP_FAIL, SoundSource.PLAYERS, 0.8f, 1.0f);
                player.sendOverlayMessage(Component.literal("❄ Anastasya On-Field Lock: trigger "
                        + data.anastasyaStellarRemaining + " Stellar reaction(s) to swap off!")
                        .withStyle(s -> s.withColor(0x99EAFF)));
                return false;
            }
            if (data.anastasyaMode == 1 && "anastasya".equals(target.characterId)) {
                snapHotbarBackToActive(player, data);
                data.swapCooldownTicks = 12;
                GenshinSounds.play(player.level(), player.getX(), player.getY() + 1.0, player.getZ(),
                        GenshinSounds.COMBAT_CHAR_SWAP_FAIL, SoundSource.PLAYERS, 0.8f, 1.0f);
                player.sendOverlayMessage(Component.literal("❄ Anastasya Off-Field Lock: trigger "
                        + data.anastasyaStellarRemaining + " Stellar reaction(s) to swap back!")
                        .withStyle(s -> s.withColor(0x99EAFF)));
                return false;
            }
        }
        if (!prev.ko) {
            prev.currentHp = Math.max(0.5f, player.getHealth());
        }
        if ("zibai".equals(prev.characterId)) {
            data.zibaiPhaseTicks = 0;
            data.zibaiRadiance = 0f;
            data.zibaiStridesUsed = 0;
            data.zibaiC4ScattermoonReady = false;
            prev.infusionTicks = 0;
        }
        if (data.wandererFlyingActive && "wanderer".equals(prev.characterId)) {
            com.genshincraft.character.AbilityExecutor.endWandererFlight(player, data, true);
        }
        com.genshincraft.character.CharacterKitSpecialExecutorPart2.onCharacterSwapOut(player, data, prev);

        data.activePartyIndex = targetSlot;
        data.swapCooldownTicks = force ? 0 : 16;
        data.activeChannelTicks = 0;
        data.activeSprintTicks = 0;
        data.counterHoldImmortalTicks = 0;
        data.plungingActive = false;

        // Quickswap Cadence Genshin Weapon Enchantment: swapping in grants +7% All DMG/lv & +3% CRIT Rate/lv for 6s!
        com.genshincraft.weapon.WeaponInstance swappedWep = data.getEquippedWeapon(target);
        int qsLv = swappedWep != null
                ? swappedWep.getEnchantmentLevel(com.genshincraft.enchantment.GenshinWeaponEnchantment.QUICKSWAP_CADENCE) : 0;
        if (qsLv > 0) {
            data.quickswapEnchantTicks = 120;
            data.quickswapEnchantCharId = target.characterId;
            data.quickswapEnchantLevel = qsLv;
        } else {
            data.quickswapEnchantTicks = 0;
            data.quickswapEnchantCharId = "";
            data.quickswapEnchantLevel = 0;
        }

        applyActiveCharacterStatsToPlayer(player, data, target);
        com.genshincraft.gcsim.GcsimCombatBridge.onCharacterSwap(player, data, prev, target);

        ServerLevel sw = player.level();
        // Authentic Klee C4 (Sparkly Explosion): swapping off Klee during Sparks 'n' Splash detonates a massive 555% ATK Pyro blast!
        if ("klee".equals(prev.characterId) && prev.constellation >= 4) {
            boolean hadKleeQ = false;
            var depIt = data.deployables.iterator();
            while (depIt.hasNext()) {
                var dep = depIt.next();
                if ("klee".equals(dep.ownerCharId) && dep.kind.contains("klee")) {
                    hadKleeQ = true;
                    depIt.remove();
                }
            }
            if (hadKleeQ) {
                ComputedStats kSt = data.computeStats(prev);
                com.genshincraft.character.AbilityVfxEngine.playBurstPillar(sw, player.getX(), player.getY(), player.getZ(), Element.PYRO, 6.2f, true);
                for (net.minecraft.world.entity.LivingEntity mob : sw.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        player.getBoundingBox().inflate(6.5, 4.0, 6.5), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(sw, player, mob, prev, kSt, Element.PYRO,
                            kSt.totalAtk(), 3.85, 1.0, 2.0f, "klee_c4_sparkly", true, false, true, true);
                }
                GenshinNetworking.broadcastPopup(sw, player.getX(), player.getY() + 2.4, player.getZ(),
                        "★ KLEE C4: SPARKLY EXPLOSION!", Element.PYRO.argbColor(), true, true);
            }
        }
        // Authentic Candace Q Swap Wave: switching characters during Sacred Rite triggers up to 3 HP-scaled Hydro AoE waves!
        if (data.candaceInfusionTicks > 0 && data.candaceSwapWavesLeft > 0) {
            data.candaceSwapWavesLeft--;
            CharacterInstance cand = data.roster.get("candace");
            if (cand != null) {
                ComputedStats cSt = data.computeStats(cand);
                com.genshincraft.character.AbilityVfxEngine.playShockwave(sw, player.getX(), player.getY() + 0.25, player.getZ(), Element.HYDRO, 5.4f, 0.42f);
                for (net.minecraft.world.entity.LivingEntity mob : sw.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        player.getBoundingBox().inflate(5.8, 3.8, 5.8), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(sw, player, mob, cand, cSt, Element.HYDRO,
                            cSt.maxHp(), 1.15, CharacterDef.talentLevelFactor(cand.effectiveBurstTalent()), 1.0f, "candace_q_swap_wave", true, false, true, false);
                }
            }
        }
        // Authentic Lisa C6 (Pulsating Witch): swapping in applies 3 Conductive stacks to nearby foes (16s ICD)!
        if ("lisa".equals(target.characterId) && target.constellation >= 6 && !data.gcsim.hasMod("lisa_c6_icd")) {
            data.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod("lisa_c6_icd", "lisa", false, false,
                    null, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 320));
            for (net.minecraft.world.entity.LivingEntity mob : sw.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                    player.getBoundingBox().inflate(6.0, 4.0, 6.0), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                AuraState ma = GenshinAttachments.getAura(mob);
                ma.addLisaConductiveStack(3);
                ElementalCombatEngine.syncEntityAura(sw, mob, ma);
            }
            GenshinNetworking.broadcastPopup(sw, player.getX(), player.getY() + 2.2, player.getZ(),
                    "⚡ LISA C6: CONDUCTIVE ×3!", Element.ELECTRO.argbColor(), false, true);
        }
        // Authentic Heizou C1: swapping in grants +1 Declension stack (10s ICD)!
        if ("shikanoin_heizou".equals(target.characterId) && target.constellation >= 1 && !data.gcsim.hasMod("heizou_c1_icd")) {
            data.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod("heizou_c1_icd", "shikanoin_heizou", false, false,
                    null, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 200));
            data.gcsim.addStacks("heizou_declension", "shikanoin_heizou", 1, 4);
        }

        ElementalCombatEngine.spawnElementParticles(sw, player.getX(), player.getY() + 1.0, player.getZ(),
                target.def().element(), 12);
        GenshinSounds.play(sw, player.getX(), player.getY() + 1.0, player.getZ(),
                GenshinSounds.COMBAT_CHAR_SWAP, SoundSource.PLAYERS, 0.85f, 1.0f);

        enforceHotbarSlots(player);
        syncToClient(player);
        return true;
    }

    /**
     * Pure HP restoration helper when swapping to or applying stats for {@code active}:
     * preserves {@code savedCurrentHp} faithfully without ever clobbering it with the previous character's HP!
     */
    public static float resolveTargetSwapHp(float savedCurrentHp, boolean ko, float effectiveMaxHp) {
        float safeMax = Math.max(6.0f, effectiveMaxHp);
        float hp = savedCurrentHp;
        if (hp <= 0.05f && !ko) {
            hp = safeMax;
        }
        return Math.max(0.5f, Math.min(safeMax, hp));
    }

    public static void applyActiveCharacterStatsToPlayer(ServerPlayer player, PlayerGenshinData data, CharacterInstance active) {
        ComputedStats stats = data.computeStats(active);
        float maxHp = Math.max(6.0f, (float) stats.maxHp());

        AttributeInstance attr = player.getAttribute(Attributes.MAX_HEALTH);
        if (attr != null && Math.abs(attr.getBaseValue() - maxHp) > 0.01) {
            attr.setBaseValue(maxHp);
        }

        float effectiveMaxHp = Math.max(maxHp, player.getMaxHealth());
        float nextHp = resolveTargetSwapHp(active.currentHp, active.ko, effectiveMaxHp);
        active.currentHp = nextHp;

        // Push Genshin sync FIRST (WITHOUT overwriting active.currentHp from old player.getHealth()!)
        // so client immediately suppresses LocalPlayer.hurtTo() damage shake on character/team swap!
        syncToClientInternal(player, false);

        if (attr != null && player.connection != null) {
            player.connection.send(new ClientboundUpdateAttributesPacket(player.getId(), java.util.List.of(attr)));
        }
        player.setHealth(nextHp);
        player.hurtTime = 0;
        if (player.connection != null) {
            player.connection.send(new ClientboundSetHealthPacket(
                    nextHp, player.getFoodData().getFoodLevel(), player.getFoodData().getSaturationLevel()));
        }
    }

    /**
     * Pure lethal-hit priority helper: returns {@code true} when a held Totem of Undying should consume itself
     * and save the active character BEFORE KO/auto-swap (after free character kit self-revives like Hu Tao C6,
     * Kuki C6, and off-field Barbara C6, and never on void/kill damage that bypasses invulnerability).
     */
    public static boolean shouldTotemSaveBeforePartyKoSwap(
            boolean hasFreeKitSave, boolean hasTotemInHand, boolean bypassesInvulnerability) {
        return !hasFreeKitSave && hasTotemInHand && !bypassesInvulnerability;
    }

    /**
     * Checks free character kit lethal-hit protections BEFORE a consumable Totem of Undying:
     * Hu Tao C6 (60s CD), Kuki Shinobu C6 (60s CD), and off-field Barbara C6 revive (15m CD).
     * Never KOs the character if none trigger, allowing vanilla Totem of Undying to save any active character!
     */
    public static boolean tryFreeKitSaveBeforeTotem(ServerPlayer player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance curActive = data.getActiveCharacter();
        // Authentic Hu Tao C6 (Butterfly's Embrace): survives lethal hit at 1 HP + +100% CRIT Rate for 10s (60s CD)!
        if (curActive != null && !curActive.ko && "hu_tao".equals(curActive.characterId)
                && curActive.constellation >= 6 && data.huTaoC6CdTicks <= 0) {
            data.huTaoC6CdTicks = 1200; // 60s CD
            curActive.currentHp = 1.0f;
            player.setHealth(1.0f);
            player.setInvulnerableTime(30);
            data.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod("hutao_c6_cr", "hu_tao", false, false,
                    null, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 200).critRate(1.00));
            ServerLevel sw = player.level();
            sw.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0f, 1.05f);
            ElementalCombatEngine.spawnElementParticles(sw, player.getX(), player.getY() + 1.0, player.getZ(), Element.PYRO, 28);
            GenshinNetworking.broadcastPopup(sw, player.getX(), player.getY() + 2.2, player.getZ(),
                    "🔥 HU TAO C6: BUTTERFLY'S EMBRACE (+100% CR)!", Element.PYRO.argbColor(), true, true);
            syncToClient(player);
            return true;
        }
        // Authentic Kuki Shinobu C6 (To Ward Weakness): Immortal Totem effect (60s CD) — survives lethal hit at 1 HP + +150 EM (15s)!
        if (curActive != null && !curActive.ko && "kuki_shinobu".equals(curActive.characterId)
                && curActive.constellation >= 6 && data.kukiC6CdTicks <= 0) {
            data.kukiC6CdTicks = 1200; // 60s CD
            curActive.currentHp = 1.0f;
            player.setHealth(1.0f);
            player.setInvulnerableTime(30);
            data.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod("kuki_c6_em", "kuki_shinobu", false, false,
                    null, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 300).em(150.0));
            ServerLevel sw = player.level();
            sw.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0f, 1.15f);
            ElementalCombatEngine.spawnElementParticles(sw, player.getX(), player.getY() + 1.0, player.getZ(), Element.ELECTRO, 28);
            com.genshincraft.character.AbilityVfxEngine.playShockwave(sw, player.getX(), player.getY() + 0.2, player.getZ(), Element.ELECTRO, 5.2f, 0.50f);
            GenshinNetworking.broadcastPopup(sw, player.getX(), player.getY() + 2.2, player.getZ(),
                    "⚡ KUKI C6: IMMORTAL TOTEM (+150 EM)!", Element.ELECTRO.argbColor(), true, true);
            syncToClient(player);
            return true;
        }
        // Authentic Barbara C6 (Dedicating Everything to You): free off-field 100% HP revive (15m CD) before consuming a Totem!
        if (data.tryBarbaraC6Revive() != null) {
            CharacterInstance revived = data.getActiveCharacter();
            applyActiveCharacterStatsToPlayer(player, data, revived);
            player.clearFire();
            player.setInvulnerableTime(40);
            ServerLevel sw = player.level();
            ElementalCombatEngine.spawnElementParticles(sw, player.getX(), player.getY() + 1.0, player.getZ(), Element.HYDRO, 24);
            sw.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.5, player.getZ(), 10, 0.7, 0.5, 0.7, 0.04);
            GenshinSounds.play(sw, player.getX(), player.getY() + 1.0, player.getZ(),
                    GenshinSounds.COMBAT_REVIVE, SoundSource.PLAYERS, 0.92f, 1.0f);
            player.sendOverlayMessage(Component.literal("★ Barbara's C6 revived "
                    + revived.def().displayName() + " to 100% HP! (15m CD)")
                    .withStyle(s -> s.withColor(Element.HYDRO.rgbColor())));
            enforceHotbarSlots(player);
            syncToClient(player);
            return true;
        }
        return false;
    }

    /** Syncs active character state cleanly after a held Totem of Undying prevents the character from being KO'd! */
    public static void onVanillaTotemSavedActiveCharacter(ServerPlayer player) {
        if (player == null) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance active = data.getActiveCharacter();
        if (active != null) {
            active.ko = false;
            active.currentHp = Math.max(1.0f, player.getHealth());
            player.sendOverlayMessage(Component.literal("✦ Totem of Undying saved " + active.def().displayName() + "!")
                    .withStyle(s -> s.withColor(0xFFD740)));
        }
        enforceHotbarSlots(player);
        syncToClient(player);
    }

    public static boolean handlePotentialKo(ServerPlayer player) {
        if (tryFreeKitSaveBeforeTotem(player)) {
            return true;
        }
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        PlayerGenshinData.KoResolution res = data.resolvePotentialKo();

        switch (res.action()) {
            case BARBARA_C6_REVIVE -> {
                CharacterInstance revived = data.getActiveCharacter();
                applyActiveCharacterStatsToPlayer(player, data, revived);
                player.clearFire();
                player.setInvulnerableTime(40);
                ServerLevel sw = player.level();
                ElementalCombatEngine.spawnElementParticles(sw, player.getX(), player.getY() + 1.0, player.getZ(), Element.HYDRO, 24);
                sw.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.5, player.getZ(), 10, 0.7, 0.5, 0.7, 0.04);
                GenshinSounds.play(sw, player.getX(), player.getY() + 1.0, player.getZ(),
                        GenshinSounds.COMBAT_REVIVE, SoundSource.PLAYERS, 0.92f, 1.0f);
                player.sendOverlayMessage(Component.literal("★ Barbara's C6 revived "
                        + revived.def().displayName() + " to 100% HP! (15m CD)")
                        .withStyle(s -> s.withColor(Element.HYDRO.rgbColor())));
                enforceHotbarSlots(player);
                syncToClient(player);
                return true;
            }
            case AUTO_SWAP -> {
                CharacterInstance fallen = data.roster.get(res.fallenCharId());
                CharacterInstance next = data.getPartyCharacter(res.targetSlot());
                String fallenName = fallen != null ? fallen.def().displayName() : "Teammate";
                player.sendOverlayMessage(Component.literal(fallenName + " fell! Swapping to "
                        + next.def().displayName() + "!")
                        .withStyle(s -> s.withColor(0xFF9966)));
                GenshinSounds.play(player.level(), player.getX(), player.getY() + 1.0, player.getZ(),
                        GenshinSounds.COMBAT_KO, SoundSource.PLAYERS, 0.88f, 1.0f);
                switchActiveSlot(player, res.targetSlot(), true);
                player.setInvulnerableTime(20);
                player.getInventory().setSelectedSlot(res.targetSlot());
                return true;
            }
            case ALL_DOWN_DEATH -> {
                // All 4 teammates are down -> player dies!
                GenshinSounds.play(player.level(), player.getX(), player.getY() + 1.0, player.getZ(),
                        GenshinSounds.COMBAT_KO, SoundSource.PLAYERS, 0.95f, 0.92f);
                player.sendSystemMessage(Component.literal("✖ All 4 teammates are down!")
                        .withStyle(s -> s.withColor(0xFF4444)));
                syncToClient(player);
                return false;
            }
        }
        return false;
    }

    /** Authentic Genshin basic attack flat Energy (active character only, not scaled by ER). */
    public static final float BASIC_ATTACK_NORMAL_ENERGY = 0.35f;
    public static final float BASIC_ATTACK_CHARGED_ENERGY = 0.60f;
    private static final java.util.Map<java.util.UUID, Long> BASIC_ENERGY_LAST_TICK = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Grants modest authentic Genshin Normal/Charged attack flat Energy to the active character only
     * (instead of flooding the whole party with full ER-scaled particles on every click).
     */
    public static void grantBasicAttackEnergy(ServerPlayer player, boolean charged) {
        if (player == null) return;
        long nowTick = player.level().getGameTime();
        long prevTick = BASIC_ENERGY_LAST_TICK.getOrDefault(player.getUUID(), -100L);
        if (nowTick - prevTick < 10L) return;
        BASIC_ENERGY_LAST_TICK.put(player.getUUID(), nowTick);
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance active = data.getActiveCharacter();
        if (active == null || active.ko) return;
        active.addEnergy(charged ? BASIC_ATTACK_CHARGED_ENERGY : BASIC_ATTACK_NORMAL_ENERGY, 1.0);
    }

    public static void grantElementalParticles(ServerPlayer player, Element particleElement, int count) {
        if (count <= 0) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        // Barbara A4 (Encore): gaining elemental particles extends Melody Loop by +1s (up to +5s cap)
        if (data.barbaraLoopTicks > 0 && data.barbaraHasA4 && data.barbaraLoopTicks < 400) {
            data.barbaraLoopTicks = Math.min(400, data.barbaraLoopTicks + 20);
        }
        for (int i = 0; i < 4; i++) {
            CharacterInstance ci = data.getPartyCharacter(i);
            if (ci.ko) continue;
            boolean onField = (i == data.activePartyIndex);
            double basePerParticle;
            if (particleElement == Element.PHYSICAL) {
                basePerParticle = onField ? 2.0 : 1.2;
            } else if (ci.def().element() == particleElement) {
                basePerParticle = onField ? 3.0 : 1.8;
            } else {
                basePerParticle = onField ? 1.0 : 0.6;
            }
            ComputedStats st = data.computeStats(ci);
            ci.addEnergy((float) (basePerParticle * count), st.er());
        }
    }

    public static void healCharacter(ServerPlayer player, CharacterInstance target, float amount, boolean canRevive) {
        healCharacter(player, target, amount, canRevive, false);
    }

    public static void healCharacter(ServerPlayer player, CharacterInstance target, float amount, boolean canRevive, boolean allowArlecchinoCombatHeal) {
        if (amount <= 0f) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        if (target.ko && !canRevive) return;
        // Authentic Arlecchino passive: in combat, she can ONLY be healed by her own Elemental Burst!
        if (!allowArlecchinoCombatHeal && "arlecchino".equals(target.characterId) && data.combatSwapLockTicks > 0) {
            return;
        }
        if (target.ko) target.ko = false;

        ComputedStats st = data.computeStats(target);
        float maxHp = (float) st.maxHp();
        float before = target.currentHp;
        target.currentHp = Math.min(maxHp, target.currentHp + amount);
        float actualHealed = Math.max(0f, target.currentHp - before);
        if (actualHealed > 0.05f && data.furinaBurstTicks > 0) {
            CharacterInstance fInst = data.roster.get("furina");
            int gain = (fInst != null && fInst.constellation >= 2) ? 42 : 12;
            int cap = (fInst != null && fInst.constellation >= 2) ? 700 : 300;
            data.furinaFanfareStacks = Math.min(cap, data.furinaFanfareStacks + gain);
        }
        com.genshincraft.gcsim.GcsimCombatBridge.onHeal(player, data, target, amount);

        if (target == data.getActiveCharacter()) {
            player.setHealth(Math.max(0.5f, target.currentHp));
            boolean overhealed = (before + amount > maxHp + 0.25f);
            if (overhealed && data.isInParty("furina") && data.roster.get("furina").hasA1Passive()) {
                for (int i = 0; i < 4; i++) {
                    CharacterInstance ally = data.getPartyCharacter(i);
                    if (!ally.ko && ally != target) {
                        ComputedStats aSt = data.computeStats(ally);
                        ally.currentHp = Math.min((float) aSt.maxHp(), ally.currentHp + (float) (aSt.maxHp() * 0.04));
                    }
                }
            }
            // Authentic Vodyanitsa A1 (Springwater Blessing): overhealing pulses Hydro onto nearby enemies!
            if (overhealed && data.isInParty("vodyanitsa") && data.roster.get("vodyanitsa").hasA1Passive()
                    && !data.gcsim.hasMod("vodyanitsa_a1_icd")) {
                data.gcsim.putMod(new com.genshincraft.gcsim.GcsimBuffEngine.TimedMod("vodyanitsa_a1_icd", "vodyanitsa", false, false,
                        null, com.genshincraft.gcsim.GcsimBuffEngine.AttackKind.ANY, 40));
                CharacterInstance vod = data.roster.get("vodyanitsa");
                ComputedStats vSt = data.computeStats(vod);
                ServerLevel sw = player.level();
                com.genshincraft.character.AbilityVfxEngine.playShockwave(sw, player.getX(), player.getY() + 0.2, player.getZ(), Element.HYDRO, 4.2f, 0.32f);
                for (net.minecraft.world.entity.LivingEntity mob : sw.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        player.getBoundingBox().inflate(4.4, 3.0, 4.4), e -> ElementalCombatEngine.canAffectEntity(player, e))) {
                    ElementalCombatEngine.dealElementalHit(sw, player, mob, vod, vSt, Element.HYDRO,
                            vSt.maxHp(), 0.45, 1.0, 1.0f, "vodyanitsa_a1_overheal", false, false, false, false);
                }
            }
        }
    }

    public static void healEntireParty(ServerPlayer player, float amount, boolean canRevive) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        for (int i = 0; i < 4; i++) {
            healCharacter(player, data.getPartyCharacter(i), amount, canRevive);
        }
    }

    private static final java.util.Map<java.util.UUID, Long> LAST_SYNC_TICK = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<java.util.UUID, Long> LAST_FULL_SYNC_TICK = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<java.util.UUID, Long> LAST_FULL_SYNC_SIG = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<java.util.UUID, Long> LAST_RUNTIME_SYNC_SIG = new java.util.concurrent.ConcurrentHashMap<>();
    /** Periodic safety full-sync cadence (30s) when progression has not changed; regular 0.5s ticks use lightweight delta sync! */
    public static final long FULL_SYNC_SAFETY_INTERVAL_TICKS = 600L;

    public static void clearSyncTracking(java.util.UUID playerUuid) {
        if (playerUuid == null) return;
        LAST_SYNC_TICK.remove(playerUuid);
        LAST_FULL_SYNC_TICK.remove(playerUuid);
        LAST_FULL_SYNC_SIG.remove(playerUuid);
        LAST_RUNTIME_SYNC_SIG.remove(playerUuid);
    }

    public static void clearAllSyncTracking() {
        LAST_SYNC_TICK.clear();
        LAST_FULL_SYNC_TICK.clear();
        LAST_FULL_SYNC_SIG.clear();
        LAST_RUNTIME_SYNC_SIG.clear();
    }

    /** Throttled sync for high-frequency events (e.g. Dragon Breath / DoT ticks on shields) to avoid NBT serialization spam. */
    public static void syncToClientThrottled(ServerPlayer player, int minIntervalTicks) {
        if (player == null) return;
        long now = player.level().getGameTime();
        Long last = LAST_SYNC_TICK.get(player.getUUID());
        if (last != null && (now - last) < minIntervalTicks) return;
        syncPeriodicToClient(player);
    }

    /**
     * Memory-optimized periodic 0.5s sync:
     * - Sends a FULL NBT sync ONLY if progression/roster/weapons/artifacts/materials changed (or every 30s safety refresh).
     * - Otherwise sends a tiny ~300-byte runtime-only delta NBT (applied IN-PLACE on client with zero roster/bag allocation),
     *   or skips the packet completely when the player is idle and nothing changed!
     */
    public static void syncPeriodicToClient(ServerPlayer player) {
        if (player == null) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        com.genshincraft.progression.WorldLevelProgression.syncAndNotifyWorldLevel(player, data);
        CharacterInstance active = data.getActiveCharacter();
        if (!active.ko && player.isAlive()) {
            active.currentHp = player.getHealth();
        }
        AuraState aura = GenshinAttachments.getAura(player);
        long now = player.level().getGameTime();
        java.util.UUID uid = player.getUUID();

        long fullSig = PlayerGenshinData.computeFullSyncSignature(data);
        Long prevFullSig = LAST_FULL_SYNC_SIG.get(uid);
        Long prevFullTick = LAST_FULL_SYNC_TICK.get(uid);
        if (prevFullSig == null || prevFullSig != fullSig
                || prevFullTick == null || (now - prevFullTick) >= FULL_SYNC_SAFETY_INTERVAL_TICKS) {
            syncToClient(player);
            return;
        }

        float sHp = aura.hasShield() ? aura.getShieldHp() : 0f;
        float sMax = aura.hasShield() ? aura.getShieldMaxHp() : 0f;
        String sEl = aura.getShieldElement().id();
        String sOwn = aura.hasShield() ? aura.getShieldOwnerCharId() : "";
        long rtSig = PlayerGenshinData.computeRuntimeHudSignature(data, sHp, sMax, sEl, sOwn);
        Long prevRtSig = LAST_RUNTIME_SYNC_SIG.get(uid);
        if (prevRtSig != null && prevRtSig == rtSig) {
            return; // 100% idle — skip serialization & packet completely!
        }

        LAST_SYNC_TICK.put(uid, now);
        LAST_RUNTIME_SYNC_SIG.put(uid, rtSig);
        ServerPlayNetworking.send(player, new GenshinNetworking.SyncPlayerDataPayload(
                data.toRuntimeHudNbt(),
                data.activePartyIndex,
                sHp, sMax, sEl, sOwn
        ));
    }

    public static void syncToClient(ServerPlayer player) {
        syncToClientInternal(player, true);
    }

    private static void syncToClientInternal(ServerPlayer player, boolean refreshActiveHpFromPlayer) {
        if (player == null) return;
        long now = player.level().getGameTime();
        java.util.UUID uid = player.getUUID();
        LAST_SYNC_TICK.put(uid, now);
        LAST_FULL_SYNC_TICK.put(uid, now);
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        com.genshincraft.progression.WorldLevelProgression.syncAndNotifyWorldLevel(player, data);
        CharacterInstance active = data.getActiveCharacter();
        if (refreshActiveHpFromPlayer && !active.ko && player.isAlive()) {
            active.currentHp = player.getHealth();
        }
        AuraState aura = GenshinAttachments.getAura(player);
        float sHp = aura.hasShield() ? aura.getShieldHp() : 0f;
        float sMax = aura.hasShield() ? aura.getShieldMaxHp() : 0f;
        String sEl = aura.getShieldElement().id();
        String sOwn = aura.hasShield() ? aura.getShieldOwnerCharId() : "";

        LAST_FULL_SYNC_SIG.put(uid, PlayerGenshinData.computeFullSyncSignature(data));
        LAST_RUNTIME_SYNC_SIG.put(uid, PlayerGenshinData.computeRuntimeHudSignature(data, sHp, sMax, sEl, sOwn));
        ServerPlayNetworking.send(player, new GenshinNetworking.SyncPlayerDataPayload(
                data.toNbt(),
                data.activePartyIndex,
                sHp, sMax, sEl, sOwn
        ));
        GenshinNetworking.syncInventoryPage(player);
    }
}
