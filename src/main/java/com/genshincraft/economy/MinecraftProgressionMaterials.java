package com.genshincraft.economy;

import com.genshincraft.element.Element;
import net.minecraft.item.Item;
import net.minecraft.item.Items;

/**
 * Maps Genshin monster materials directly onto native Minecraft monster drops
 * for Character Ascension & Talent leveling (NO Genshin boss mats needed!).
 * Also defines Redstone Dust (pure Artifact EXP) and Glowstone Dust (Weapon EXP).
 */
public final class MinecraftProgressionMaterials {
    public static final int REDSTONE_EXP_PER_DUST = 250;
    public static final int AMETHYST_ARTIFACT_EXP_PER_SHARD = 2500; // 10x pure EXP!
    public static final int GLOWSTONE_PER_WEAPON_UPGRADE = 8;       // 8 Glowstone -> +5 levels (0.625 lv/dust)
    public static final int AMETHYST_WEAPON_LEVELS_PER_SHARD = 6;   // 1 Amethyst -> +6 levels (~10x Glowstone!)
    public static final int PROTOTYPE_IRON_BLOCKS = 50;
    public static final int PROTOTYPE_COAL_BLOCKS = 50;

    private MinecraftProgressionMaterials() {}

    /** Returns the Minecraft monster drop required for this element's Ascensions & Talents. */
    public static Item monsterDropFor(Element element) {
        return switch (element) {
            case PYRO -> Items.BLAZE_POWDER;
            case HYDRO -> Items.SLIME_BALL;
            case CRYO -> Items.BONE;
            case ELECTRO -> Items.GUNPOWDER;
            case ANEMO -> Items.STRING;
            case GEO -> Items.ROTTEN_FLESH;
            case DENDRO -> Items.SPIDER_EYE;
            case PHYSICAL -> Items.ROTTEN_FLESH;
        };
    }

    public static String monsterDropNameFor(Element element) {
        return switch (element) {
            case PYRO -> "Blaze Powder";
            case HYDRO -> "Slimeball";
            case CRYO -> "Bone";
            case ELECTRO -> "Gunpowder";
            case ANEMO -> "String";
            case GEO -> "Rotten Flesh";
            case DENDRO -> "Spider Eye";
            case PHYSICAL -> "Rotten Flesh";
        };
    }

    public static int ascensionMonsterDropCost(int currentAscension) {
        return 4 * (Math.max(0, currentAscension) + 1); // 4, 8, 12, 16, 20, 24
    }

    public static int talentMonsterDropCost(int currentTalentLevel) {
        return 3 * Math.max(1, currentTalentLevel); // 3, 6, 9 ... 27
    }
}
