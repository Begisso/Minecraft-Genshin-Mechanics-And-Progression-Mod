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
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;

/**
 * Enforces permanent, soulbound hotbar slots 1-4 (indices 0-3) occupied by the player's
 * 4 active Genshin party members, handles instant switching + skin/HP sync,
 * Energy Particle distribution, and KO auto-swap on lethal damage.
 */
public final class PartyManager {
    private PartyManager() {}

    /**
     * Ensures inventory slots 0..3 always hold locked CharacterSlotItem tokens matching party[0..3].
     * Any non-character item accidentally placed into 0..3 is safely moved to the rest of the inventory!
     */
    public static void enforceHotbarSlots(ServerPlayerEntity player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        PlayerInventory inv = player.getInventory();

        for (int slot = 0; slot < 4; slot++) {
            CharacterInstance ci = data.getPartyCharacter(slot);
            CharacterDef def = ci.def();
            ItemStack current = inv.getStack(slot);

            // If a regular item ended up in slot 0..3 (e.g. from /give or pickup), relocate it safely!
            if (!current.isEmpty() && !(current.getItem() instanceof CharacterSlotItem)) {
                ItemStack displaced = current.copy();
                inv.setStack(slot, ItemStack.EMPTY);
                if (!inv.insertStack(displaced)) {
                    // Try finding an empty main slot (4..35)
                    boolean placed = false;
                    for (int s = 4; s < inv.main.size(); s++) {
                        if (inv.main.get(s).isEmpty()) {
                            inv.main.set(s, displaced);
                            placed = true;
                            break;
                        }
                    }
                    if (!placed) {
                        player.dropItem(displaced, false);
                    }
                }
            }

            // Refresh token stack metadata only when needed to avoid unnecessary sync churn
            ItemStack token = createSlotToken(ci, def, slot == data.activePartyIndex);
            if (!isSameSlotToken(inv.getStack(slot), ci, slot == data.activePartyIndex)) {
                inv.setStack(slot, token);
            }
        }
    }

    public static ItemStack createSlotToken(CharacterInstance ci, CharacterDef def, boolean active) {
        ItemStack stack = new ItemStack(ModItems.CHARACTER_SLOT, 1);
        NbtCompound tag = new NbtCompound();
        tag.putString("charId", ci.characterId);
        tag.putString("element", def.element().id());
        tag.putInt("lv", ci.level);
        tag.putBoolean("active", active);
        tag.putBoolean("ko", ci.ko);
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(tag));

        String prefix = ci.ko ? "[KO] " : (active ? "★ " : "");
        stack.set(DataComponentTypes.CUSTOM_NAME,
                Text.literal(prefix + def.displayName() + " Lv." + ci.level)
                        .styled(s -> s.withColor(def.element().rgbColor()).withItalic(false)));
        return stack;
    }

    private static boolean isSameSlotToken(ItemStack stack, CharacterInstance ci, boolean active) {
        if (stack.isEmpty() || !(stack.getItem() instanceof CharacterSlotItem)) return false;
        NbtComponent comp = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (comp == null) return false;
        NbtCompound tag = comp.copyNbt();
        return ci.characterId.equals(tag.getString("charId"))
                && ci.level == tag.getInt("lv")
                && active == tag.getBoolean("active")
                && ci.ko == tag.getBoolean("ko");
    }

    /**
     * Switches the active character to party slot 0..3, syncing HP, Max HP, and client skin.
     */
    public static boolean switchActiveSlot(ServerPlayerEntity player, int targetSlot, boolean force) {
        if (targetSlot < 0 || targetSlot >= 4) return false;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        if (!force && targetSlot == data.activePartyIndex) return false;
        if (!force && data.swapCooldownTicks > 0) return false;

        CharacterInstance target = data.getPartyCharacter(targetSlot);
        if (target.ko) {
            player.sendMessage(Text.literal(target.def().displayName() + " is KO'd! Heal or revive them first.")
                    .styled(s -> s.withColor(0xFF6666)), true);
            return false;
        }

        // Save outgoing character's current HP from the player entity
        CharacterInstance prev = data.getActiveCharacter();
        if (!prev.ko) {
            prev.currentHp = Math.max(0.5f, player.getHealth());
        }

        data.activePartyIndex = targetSlot;
        data.swapCooldownTicks = force ? 0 : 16; // 0.8s Genshin swap CD

        applyActiveCharacterStatsToPlayer(player, data, target);

        if (player.getWorld() instanceof ServerWorld sw) {
            ElementalCombatEngine.spawnElementParticles(sw, player.getX(), player.getY() + 1.0, player.getZ(),
                    target.def().element(), 12);
            sw.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.BLOCK_AMETHYST_CLUSTER_HIT, SoundCategory.PLAYERS, 0.7f, 1.35f);
        }

        enforceHotbarSlots(player);
        syncToClient(player);
        return true;
    }

    /**
     * Syncs the active character's Minecraft-scaled Max HP and Current HP onto the player entity.
     */
    public static void applyActiveCharacterStatsToPlayer(ServerPlayerEntity player, PlayerGenshinData data, CharacterInstance active) {
        ComputedStats stats = data.computeStats(active);
        float maxHp = Math.max(10.0f, (float) stats.maxHp());

        EntityAttributeInstance attr = player.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
        if (attr != null && Math.abs(attr.getBaseValue() - maxHp) > 0.05) {
            attr.setBaseValue(maxHp);
        }
        if (active.currentHp <= 0.05f && !active.ko) {
            active.currentHp = maxHp;
        }
        active.currentHp = Math.min(maxHp, active.currentHp);
        player.setHealth(Math.max(0.5f, active.currentHp));
    }

    /**
     * Called when the player's current HP drops to <= 0.
     * Marks active character KO'd and auto-swaps to the next alive party member!
     *
     * @return true if death was intercepted by swapping to an alive ally; false if entire party wiped.
     */
    public static boolean handlePotentialKo(ServerPlayerEntity player) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        CharacterInstance fallen = data.getActiveCharacter();

        // Barbara C6 auto-revive check!
        for (int i = 0; i < 4; i++) {
            CharacterInstance ally = data.getPartyCharacter(i);
            if ("barbara".equals(ally.characterId) && ally.constellation >= 6 && i != data.activePartyIndex && !ally.ko) {
                ComputedStats st = data.computeStats(fallen);
                fallen.currentHp = (float) st.maxHp();
                player.setHealth(fallen.currentHp);
                player.sendMessage(Text.literal("Barbara's C6 revived " + fallen.def().displayName() + "!")
                        .styled(s -> s.withColor(Element.HYDRO.rgbColor())), true);
                syncToClient(player);
                return true;
            }
        }

        fallen.ko = true;
        fallen.currentHp = 0f;

        int nextSlot = data.findNextAlivePartySlot(data.activePartyIndex);
        if (nextSlot >= 0) {
            player.sendMessage(Text.literal(fallen.def().displayName() + " fell! Swapping to "
                    + data.getPartyCharacter(nextSlot).def().displayName() + "!")
                    .styled(s -> s.withColor(0xFF9966)), true);
            switchActiveSlot(player, nextSlot, true);
            player.getInventory().selectedSlot = nextSlot;
            return true;
        }

        // All 4 members fell — allow real Minecraft death; on respawn all 4 revive at full HP!
        return false;
    }

    /**
     * Distributes Genshin Elemental Particles across all 4 party members:
     * - Matching Element: 3.0 Energy (on-field) / 1.8 Energy (off-field)
     * - Different Element: 1.0 Energy (on-field) / 0.6 Energy (off-field)
     * - Neutral / Clear: 2.0 Energy (on-field) / 1.2 Energy (off-field)
     */
    public static void grantElementalParticles(ServerPlayerEntity player, Element particleElement, int count) {
        if (count <= 0) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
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

    public static void healCharacter(ServerPlayerEntity player, CharacterInstance target, float amount, boolean canRevive) {
        if (amount <= 0f) return;
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        if (target.ko && !canRevive) return;
        if (target.ko) target.ko = false;

        ComputedStats st = data.computeStats(target);
        float maxHp = (float) st.maxHp();
        float before = target.currentHp;
        target.currentHp = Math.min(maxHp, target.currentHp + amount);

        if (target == data.getActiveCharacter()) {
            player.setHealth(Math.max(0.5f, target.currentHp));
            // Furina A1: overheal triggers gentle party heal
            if (before + amount > maxHp + 0.25f && data.roster.containsKey("furina") && data.roster.get("furina").hasA1Passive()) {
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

    public static void healEntireParty(ServerPlayerEntity player, float amount, boolean canRevive) {
        PlayerGenshinData data = GenshinAttachments.getPlayerData(player);
        for (int i = 0; i < 4; i++) {
            healCharacter(player, data.getPartyCharacter(i), amount, canRevive);
        }
    }

    public static void syncToClient(ServerPlayerEntity player) {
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
