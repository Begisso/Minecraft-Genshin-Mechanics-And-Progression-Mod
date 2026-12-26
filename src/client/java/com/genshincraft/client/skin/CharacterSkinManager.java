package com.genshincraft.client.skin;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.artifact.ArtifactSet;
import com.genshincraft.artifact.ArtifactSlot;
import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterRegistry;
import com.genshincraft.element.Element;
import net.minecraft.client.Minecraft;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.HashMap;
import java.util.Map;

/**
 * Caches character skins, official portraits, weapon/artifact icons, and official Talent icons
 * (Elemental Skill, Elemental Burst, A1 Passive, A4 Passive) for every playable character!
 */
public final class CharacterSkinManager {
    private static final Map<String, PlayerSkin> SKIN_CACHE = new HashMap<>();
    private static final Map<String, Identifier> PORTRAIT_CACHE = new HashMap<>();
    private static final Map<String, Boolean> RESOURCE_EXISTS = new HashMap<>();

    public static final Identifier MORA_ICON = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/ui/mora.png");
    public static final Identifier STARGLITTER_ICON = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/ui/starglitter.png");
    public static final Identifier STARDUST_ICON = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/ui/stardust.png");
    public static final Identifier FATE_ICON = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/item/intertwined_fate.png");
    public static final Identifier TALENT_BOOK_ICON = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/item/talent_book.png");
    public static final Identifier DUST_OF_AZOTH_ICON = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/ui/dust_of_azoth.png");
    public static final Identifier STATUE_OF_THE_SEVEN_ICON = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/ui/statue_of_the_seven.png");
    public static final Identifier OCULI_COMPASS_ICON = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/ui/oculi_compass.png");
    public static final Identifier ZIBAI_SPECIAL_SKILL_ICON = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/talents/zibai_skill_special.png");

    private CharacterSkinManager() {}

    public static Identifier getOculusIcon(Element element) {
        String key = switch (element) {
            case HYDRO -> "hydro";
            case CRYO -> "cryo";
            case ELECTRO -> "electro";
            case ANEMO -> "anemo";
            case GEO -> "geo";
            case DENDRO -> "dendro";
            default -> "pyro";
        };
        return Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/ui/oculus_" + key + ".png");
    }

    public static Identifier getElementIcon(Element element) {
        String key = switch (element) {
            case HYDRO -> "hydro";
            case CRYO -> "cryo";
            case ELECTRO -> "electro";
            case ANEMO -> "anemo";
            case GEO -> "geo";
            case DENDRO -> "dendro";
            case PHOTO -> "photo";
            case ABYSS -> "abyss";
            default -> "pyro";
        };
        return Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/ui/element_" + key + ".png");
    }

    public static Identifier getElementGemIcon(Element element) {
        return getElementGemIcon(element, 3);
    }

    /** Returns the official Genshin Impact Ascension Gem icon for the given element & tier (0=Grain/Sliver, 1=Shard/Fragment, 2=Stone/Chunk, 3=Gem/Gemstone). */
    public static Identifier getElementGemIcon(Element element, int tier) {
        String key = switch (element) {
            case HYDRO -> "hydro";
            case CRYO -> "cryo";
            case ELECTRO -> "electro";
            case ANEMO -> "anemo";
            case GEO -> "geo";
            case DENDRO -> "dendro";
            default -> "pyro";
        };
        String tierSuffix = switch (tier) {
            case 0 -> "grain";
            case 1 -> "shard";
            case 2 -> "stone";
            default -> "gem";
        };
        return Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/ui/gem_" + key + "_" + tierSuffix + ".png");
    }

    public static PlayerSkin getSkinForCharacter(String characterId) {
        return getSkinForCharacter(characterId, false);
    }

    public static PlayerSkin getSkinForCharacter(String characterId, boolean alternateOutfit) {
        boolean useAlt = alternateOutfit && com.genshincraft.character.AlternateSkinRegistry.hasAlternateSkin(characterId);
        String cacheKey = characterId + (useAlt ? "_alt" : "");
        return SKIN_CACHE.computeIfAbsent(cacheKey, k -> {
            CharacterDef def = CharacterRegistry.get(characterId);
            String fileId = def.id() + (useAlt ? "_alt" : "");
            Identifier assetId = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "skins/" + fileId);
            Identifier texPath = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/skins/" + fileId + ".png");
            ClientAsset.ResourceTexture body = new ClientAsset.ResourceTexture(assetId, texPath);
            PlayerModelType model = def.slimModel() ? PlayerModelType.SLIM : PlayerModelType.WIDE;
            return new PlayerSkin(body, null, null, model, true);
        });
    }

    public static Identifier getPortraitForCharacter(String characterId) {
        return PORTRAIT_CACHE.computeIfAbsent(characterId, id -> {
            CharacterDef def = CharacterRegistry.get(id);
            return Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/portraits/" + def.id() + ".png");
        });
    }

    public static Identifier getArtifactIcon(ArtifactSet set) {
        return Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/artifacts/" + set.id() + ".png");
    }

    /** Returns the official Genshin piece icon (Flower, Plume, Sands, Goblet, or Circlet) for this set & slot! */
    public static Identifier getArtifactIcon(ArtifactSet set, ArtifactSlot slot) {
        if (slot == null) return getArtifactIcon(set);
        String suffix = switch (slot) {
            case FLOWER -> "flower";
            case PLUME -> "plume";
            case SANDS -> "sands";
            case GOBLET -> "goblet";
            case CIRCLET -> "circlet";
        };
        return Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/artifacts/" + set.id() + "_" + suffix + ".png");
    }

    public static Identifier getWeaponIcon(String weaponId) {
        return Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/weapons/" + weaponId + ".png");
    }

    public static Identifier getFoodIcon(String dishId) {
        String id = (dishId == null || dishId.isEmpty()) ? "sweet_madame" : dishId;
        return Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/food/" + id + ".png");
    }

    /** Returns official talent icon (kind: "na", "skill", "burst", "a1", "a4") if packaged, or null if absent. */
    public static Identifier getTalentIcon(String characterId, String kind) {
        CharacterDef def = CharacterRegistry.get(characterId);
        Identifier id = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/talents/" + def.id() + "_" + kind + ".png");
        boolean exists = RESOURCE_EXISTS.computeIfAbsent(id.toString(), k -> {
            Minecraft mc = Minecraft.getInstance();
            return mc != null && mc.getResourceManager().getResource(id).isPresent();
        });
        return exists ? id : null;
    }

    public static void clearResourceCheckCache() {
        RESOURCE_EXISTS.clear();
    }
}
