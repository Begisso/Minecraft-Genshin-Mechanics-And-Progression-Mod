package com.genshincraft.client.skin;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.character.CharacterDef;
import com.genshincraft.character.CharacterRegistry;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * Caches generated 64x64 Minecraft character skins and 32x32 HUD portraits for every character.
 * Pressing hotbar keys 1-4 swaps the player's live skin instantly!
 */
public final class CharacterSkinManager {
    private static final Map<String, SkinTextures> SKIN_CACHE = new HashMap<>();
    private static final Map<String, Identifier> PORTRAIT_CACHE = new HashMap<>();

    private CharacterSkinManager() {}

    public static SkinTextures getSkinForCharacter(String characterId) {
        return SKIN_CACHE.computeIfAbsent(characterId, id -> {
            CharacterDef def = CharacterRegistry.get(id);
            Identifier tex = Identifier.of(GenshinCraftMod.MOD_ID, "textures/skins/" + def.id() + ".png");
            SkinTextures.Model model = def.slimModel() ? SkinTextures.Model.SLIM : SkinTextures.Model.WIDE;
            return new SkinTextures(tex, null, null, null, model, true);
        });
    }

    public static Identifier getPortraitForCharacter(String characterId) {
        return PORTRAIT_CACHE.computeIfAbsent(characterId, id -> {
            CharacterDef def = CharacterRegistry.get(id);
            return Identifier.of(GenshinCraftMod.MOD_ID, "textures/portraits/" + def.id() + ".png");
        });
    }

    public static Identifier getArtifactIcon(com.genshincraft.artifact.ArtifactSet set) {
        return Identifier.of(GenshinCraftMod.MOD_ID, "textures/artifacts/" + set.id() + ".png");
    }

    public static Identifier getWeaponIcon(String weaponId) {
        return Identifier.of(GenshinCraftMod.MOD_ID, "textures/weapons/" + weaponId + ".png");
    }
}
