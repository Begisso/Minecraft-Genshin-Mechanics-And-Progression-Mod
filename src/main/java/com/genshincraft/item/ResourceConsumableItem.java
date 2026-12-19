package com.genshincraft.item;

import com.genshincraft.data.GenshinAttachments;
import com.genshincraft.data.PlayerGenshinData;
import com.genshincraft.party.PartyManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

/**
 * Consumable resource item (Hero's Wit / Artifact Essence / Weapon Ore / Talent Book / Crown / Elemental Gem).
 * Right-click to deposit into your Genshin material pool!
 */
public class ResourceConsumableItem extends Item {
    public enum Kind {
        HERO_WIT("Grants +2,000 Character EXP", 0xFF9966FF),
        TALENT_BOOK("Grants +3 Talent Books", 0xFF66CCFF),
        CROWN_OF_INSIGHT("Grants +1 Crown of Insight (Lv.10 Talent)", 0xFFFFD740),
        ARTIFACT_ESSENCE("Grants +10 Sanctifying Unction (Artifact EXP)", 0xFFFF9966),
        WEAPON_ORE("Grants +10 Mystic Enhancement Ore (Weapon EXP)", 0xFF70D6FF),
        ELEMENTAL_GEMS("Grants +3 of ALL 7 Elemental Ascension Gems", 0xFF88FF99),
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

    public ResourceConsumableItem(Kind kind, Settings settings) {
        super(settings);
        this.kind = kind;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient && user instanceof ServerPlayerEntity sp) {
            PlayerGenshinData data = GenshinAttachments.getPlayerData(sp);
            switch (kind) {
                case HERO_WIT -> data.characterExpPool += 2000;
                case TALENT_BOOK -> data.talentBooks += 3;
                case CROWN_OF_INSIGHT -> data.crowns += 1;
                case ARTIFACT_ESSENCE -> data.artifactEssence += 10;
                case WEAPON_ORE -> data.weaponOre += 10;
                case ELEMENTAL_GEMS -> {
                    for (com.genshincraft.element.Element el : com.genshincraft.element.Element.sevenElements()) {
                        data.elementalGems.merge(el, 3, Integer::sum);
                    }
                }
                case WEAPON_BILLET -> {
                    com.genshincraft.character.WeaponType[] types = com.genshincraft.character.WeaponType.values();
                    com.genshincraft.weapon.WeaponDef forged = com.genshincraft.weapon.WeaponRegistry.craftableFor(types[world.random.nextInt(types.length)]);
                    com.genshincraft.weapon.WeaponInstance inst = com.genshincraft.weapon.WeaponInstance.createNew(forged.id());
                    data.weapons.put(inst.uuid, inst);
                    sp.sendMessage(Text.literal("★ Forged 4★ Weapon: " + forged.displayName() + "!")
                            .styled(s -> s.withColor(0xC074FF)), false);
                }
                case SEALED_WEAPON -> {
                    // Non-banner chest weapon: 75% 3*, 25% 4* (never 5* banner exclusives!)
                    int rar = world.random.nextFloat() < 0.25f ? 4 : 3;
                    var pool = com.genshincraft.weapon.WeaponRegistry.byRarity(rar);
                    String wId = pool.get(world.random.nextInt(pool.size()));
                    com.genshincraft.weapon.WeaponInstance inst = com.genshincraft.weapon.WeaponInstance.createNew(wId);
                    data.weapons.put(inst.uuid, inst);
                    int col = rar == 4 ? 0xC074FF : 0x55BBFF;
                    sp.sendMessage(Text.literal("★ Unsealed " + rar + "★ Weapon: " + inst.def().displayName() + "!")
                            .styled(s -> s.withColor(col)), false);
                }
                case ARTIFACT_RELIQUARY -> {
                    float roll = world.random.nextFloat();
                    int rar = roll < 0.15f ? 5 : (roll < 0.55f ? 4 : 3);
                    com.genshincraft.artifact.ArtifactSet[] sets = com.genshincraft.artifact.ArtifactSet.values();
                    com.genshincraft.artifact.ArtifactSet set = sets[world.random.nextInt(sets.length)];
                    com.genshincraft.artifact.ArtifactInstance art = com.genshincraft.artifact.ArtifactGenerator.generateRandom(set, rar, new java.util.Random());
                    data.artifacts.put(art.uuid, art);
                    int col = rar == 5 ? 0xFFD740 : (rar == 4 ? 0xC074FF : 0x55BBFF);
                    sp.sendMessage(Text.literal("★ Unsealed " + rar + "★ " + set.displayName() + " "
                            + art.slot.name() + " (" + art.mainStat.label() + ")!").styled(s -> s.withColor(col)), false);
                }
            }
            if (!sp.isCreative()) {
                stack.decrement(1);
            }
            world.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.8f, 1.3f);
            sp.sendMessage(Text.literal(kind.desc).styled(s -> s.withColor(kind.color & 0xFFFFFF)), true);
            PartyManager.syncToClient(sp);
        }
        return TypedActionResult.success(stack, world.isClient());
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.literal(kind.desc).styled(s -> s.withColor(kind.color & 0xFFFFFF)));
        tooltip.add(Text.literal("Right-click to absorb into your Character Menu").styled(s -> s.withColor(0xAAAAAA)));
    }
}
