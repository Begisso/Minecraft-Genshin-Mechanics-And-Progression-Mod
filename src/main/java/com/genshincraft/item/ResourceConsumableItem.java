package com.genshincraft.item;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.party.PartyManager;
import com.genshincraft.sound.GenshinSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

public class ResourceConsumableItem extends Item {
    public enum Kind {
        TALENT_BOOK("Grants +3 Talent Books", 0xFF66CCFF),
        CROWN_OF_INSIGHT("Grants +1 Crown of Insight (Lv.10 Talent)", 0xFFFFD740),
        ARTIFACT_ESSENCE("Grants +10 Sanctifying Unction (Artifact EXP)", 0xFFFF9966),
        WEAPON_ORE("Grants +10 Mystic Enhancement Ore (Weapon EXP)", 0xFF70D6FF),
        ELEMENTAL_GEMS("Grants +3 Grains & +1 Shard of ALL 7 Elements", 0xFF88FF99),
        DUST_OF_AZOTH("Grants +10 Dust of Azoth Powder (Converts Elemental Gems)", 0xFFD499FF),
        WEAPON_BILLET("Forges a random 4★ Craftable Weapon!", 0xFFF2C94C),
        SEALED_WEAPON("Unseals a random 3★ or 4★ Weapon (non-banner)!", 0xFF70D6FF),
        ARTIFACT_RELIQUARY("Unseals a rolled 3★-5★ Artifact (any of 42 sets)!", 0xFFFFB25E);

        public final String desc;
        public final int color;

        Kind(String desc, int color) {
            this.desc = desc;
            this.color = color;
        }
    }

    private final Kind kind;

    public ResourceConsumableItem(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!level.isClientSide() && user instanceof ServerPlayer sp) {
            PlayerGenshinData data = GenshinAttachments.getPlayerData(sp);
            switch (kind) {
                case TALENT_BOOK -> data.talentBooks += 3;
                case CROWN_OF_INSIGHT -> data.crowns += 1;
                case ARTIFACT_ESSENCE -> data.artifactEssence += 10;
                case WEAPON_ORE -> data.weaponOre += 10;
                case ELEMENTAL_GEMS -> {
                    for (com.genshincraft.element.Element el : com.genshincraft.element.Element.sevenElements()) {
                        data.addGems(el, com.genshincraft.economy.MinecraftProgressionMaterials.TIER_GRAIN, 3);
                        data.addGems(el, com.genshincraft.economy.MinecraftProgressionMaterials.TIER_SHARD, 1);
                    }
                }
                case DUST_OF_AZOTH -> data.dustOfAzoth += 10;
                case WEAPON_BILLET -> {
                    com.genshincraft.character.WeaponType[] types = com.genshincraft.character.WeaponType.values();
                    com.genshincraft.weapon.WeaponDef forged = com.genshincraft.weapon.WeaponRegistry.craftableFor(types[level.getRandom().nextInt(types.length)]);
                    com.genshincraft.weapon.WeaponInstance inst = com.genshincraft.weapon.WeaponInstance.createNew(forged.id());
                    data.weapons.put(inst.uuid, inst);
                    sp.sendSystemMessage(Component.literal("★ Forged 4★ Weapon: " + forged.displayName() + "!")
                            .withStyle(s -> s.withColor(0xC074FF)));
                }
                case SEALED_WEAPON -> {
                    int rar = level.getRandom().nextFloat() < 0.25f ? 4 : 3;
                    var pool = com.genshincraft.weapon.WeaponRegistry.byRarity(rar);
                    String wId = pool.get(level.getRandom().nextInt(pool.size()));
                    com.genshincraft.weapon.WeaponInstance inst = com.genshincraft.weapon.WeaponInstance.createNew(wId);
                    data.weapons.put(inst.uuid, inst);
                    int col = rar == 4 ? 0xC074FF : 0x55BBFF;
                    sp.sendSystemMessage(Component.literal("★ Unsealed " + rar + "★ Weapon: " + inst.def().displayName() + "!")
                            .withStyle(s -> s.withColor(col)));
                }
                case ARTIFACT_RELIQUARY -> {
                    float roll = level.getRandom().nextFloat();
                    int rar = roll < 0.15f ? 5 : (roll < 0.55f ? 4 : 3);
                    com.genshincraft.artifact.ArtifactSet[] sets = com.genshincraft.artifact.ArtifactSet.values();
                    com.genshincraft.artifact.ArtifactSet set = sets[level.getRandom().nextInt(sets.length)];
                    com.genshincraft.artifact.ArtifactInstance art = com.genshincraft.artifact.ArtifactGenerator.generateRandom(set, rar, new java.util.Random());
                    data.artifacts.put(art.uuid, art);
                    int col = rar == 5 ? 0xFFD740 : (rar == 4 ? 0xC074FF : 0x55BBFF);
                    sp.sendSystemMessage(Component.literal("★ Unsealed " + rar + "★ " + set.displayName() + " "
                            + art.slot.name() + " (" + art.mainStat.label() + ")!").withStyle(s -> s.withColor(col)));
                }
            }
            if (!sp.isCreative()) {
                stack.shrink(1);
            }
            GenshinSounds.play((net.minecraft.server.level.ServerLevel) level, sp.getX(), sp.getY() + 1.0, sp.getZ(),
                    GenshinSounds.UI_CONFIRM, SoundSource.PLAYERS, 0.85f, 1.05f);
            sp.sendOverlayMessage(Component.literal(kind.desc).withStyle(s -> s.withColor(kind.color & 0xFFFFFF)));
            PartyManager.syncToClient(sp);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.literal(kind.desc).withStyle(s -> s.withColor(kind.color & 0xFFFFFF)));
        tooltip.accept(Component.literal("Right-click to absorb into your Character Menu").withStyle(s -> s.withColor(0xAAAAAA)));
    }
}
