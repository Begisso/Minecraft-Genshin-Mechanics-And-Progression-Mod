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

    public static boolean switchActiveSlot(ServerPlayer player, int targetSlot, boolean force) {
        if (targetSlot < 0 || targetSlot >= 4) return false;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        if (!force && targetSlot == data.activePartyIndex) return false;
        if (!force && data.burstAnimTicks > 0) {
            player.sendOverlayMessage(Component.literal("Cannot switch character now.")
                    .withStyle(s -> s.withColor(0xFFCC77)));
            return false;
        }
        if (!force && data.swapCooldownTicks > 0) return false;

        CharacterInstance target = data.getPartyCharacter(targetSlot);
        if (target.ko) {
            GenshinSounds.play(player.level(), player.getX(), player.getY() + 1.0, player.getZ(),
                    GenshinSounds.COMBAT_CHAR_SWAP_FAIL, SoundSource.PLAYERS, 0.8f, 1.0f);
            player.sendOverlayMessage(Component.literal(target.def().displayName() + " is KO'd! Heal or revive them first.")
                    .withStyle(s -> s.withColor(0xFF6666)));
            return false;
        }

        CharacterInstance prev = data.getActiveCharacter();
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

        data.activePartyIndex = targetSlot;
        data.swapCooldownTicks = force ? 0 : 16;
        data.activeChannelTicks = 0;
        data.activeSprintTicks = 0;
        data.counterHoldImmortalTicks = 0;
        data.plungingActive = false;

        applyActiveCharacterStatsToPlayer(player, data, target);
        com.genshincraft.gcsim.GcsimCombatBridge.onCharacterSwap(player, data, prev, target);

        ServerLevel sw = player.level();
        ElementalCombatEngine.spawnElementParticles(sw, player.getX(), player.getY() + 1.0, player.getZ(),
                target.def().element(), 12);
        GenshinSounds.play(sw, player.getX(), player.getY() + 1.0, player.getZ(),
                GenshinSounds.COMBAT_CHAR_SWAP, SoundSource.PLAYERS, 0.85f, 1.0f);

        enforceHotbarSlots(player);
        syncToClient(player);
        return true;
    }

    public static void applyActiveCharacterStatsToPlayer(ServerPlayer player, PlayerGenshinData data, CharacterInstance active) {
        ComputedStats stats = data.computeStats(active);
        float maxHp = Math.max(6.0f, (float) stats.maxHp());

        AttributeInstance attr = player.getAttribute(Attributes.MAX_HEALTH);
        if (attr != null && Math.abs(attr.getBaseValue() - maxHp) > 0.05) {
            attr.setBaseValue(maxHp);
        }
        if (active.currentHp <= 0.05f && !active.ko) {
            active.currentHp = maxHp;
        }
        active.currentHp = Math.min(maxHp, active.currentHp);
        player.setHealth(Math.max(0.5f, active.currentHp));
    }

    public static boolean handlePotentialKo(ServerPlayer player) {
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
        if (amount <= 0f) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        if (target.ko && !canRevive) return;
        if (target.ko) target.ko = false;

        ComputedStats st = data.computeStats(target);
        float maxHp = (float) st.maxHp();
        float before = target.currentHp;
        target.currentHp = Math.min(maxHp, target.currentHp + amount);
        float actualHealed = Math.max(0f, target.currentHp - before);
        if (actualHealed > 0.05f && data.furinaBurstTicks > 0) {
            data.furinaFanfareStacks = Math.min(300, data.furinaFanfareStacks + 12);
        }
        com.genshincraft.gcsim.GcsimCombatBridge.onHeal(player, data, target, amount);

        if (target == data.getActiveCharacter()) {
            player.setHealth(Math.max(0.5f, target.currentHp));
            if (before + amount > maxHp + 0.25f && data.isInParty("furina") && data.roster.get("furina").hasA1Passive()) {
                for (int i = 0; i < 4; i++) {
                    CharacterInstance ally = data.getPartyCharacter(i);
                    if (!ally.ko && ally != target) {
                        ComputedStats aSt = data.computeStats(ally);
                        ally.currentHp = Math.min((float) aSt.maxHp(), ally.currentHp + (float) (aSt.maxHp() * 0.04));
                    }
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

    public static void syncToClient(ServerPlayer player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance active = data.getActiveCharacter();
        if (!active.ko && player.isAlive()) {
            active.currentHp = player.getHealth();
        }
        AuraState aura = GenshinAttachments.getAura(player);
        ServerPlayNetworking.send(player, new GenshinNetworking.SyncPlayerDataPayload(
                data.toNbt(),
                data.activePartyIndex,
                aura.hasShield() ? aura.getShieldHp() : 0f,
                aura.hasShield() ? aura.getShieldMaxHp() : 0f,
                aura.getShieldElement().id()
        ));
    }
}
