package com.genshincraft.client.render;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.model3d.Genshin3DModelData;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

import java.io.InputStream;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lazily loads and caches Blender-exported 3D articulated Genshin Impact character models
 * ({@code models3d/<id>.gcmodel} + official 2x2 diffuse atlas {@code textures/models3d/<id>.png}),
 * supporting Lv.100 Alternate Outfits ({@code <id>_alt}) with clean fallback to default models
 * or HD skins for unreleased/Nod-Krai characters without FBX files.
 */
public final class Genshin3DModelLoader {
    public record LoadedCharacterModel(String key, Genshin3DModelData mesh, Identifier textureId) {}

    private static final Map<String, Optional<LoadedCharacterModel>> CACHE = new ConcurrentHashMap<>();

    private Genshin3DModelLoader() {}

    public static LoadedCharacterModel get(String characterId, boolean useAlternateSkin) {
        if (characterId == null || characterId.isEmpty()) return null;
        if (useAlternateSkin) {
            LoadedCharacterModel alt = getByKey(characterId + "_alt");
            if (alt != null) return alt;
        }
        return getByKey(characterId);
    }

    public static boolean hasModel(String characterId, boolean useAlternateSkin) {
        return get(characterId, useAlternateSkin) != null;
    }

    public static void clearCache() {
        CACHE.clear();
    }

    private static LoadedCharacterModel getByKey(String key) {
        Optional<LoadedCharacterModel> cached = CACHE.computeIfAbsent(key, Genshin3DModelLoader::loadInternal);
        return cached.orElse(null);
    }

    private static Optional<LoadedCharacterModel> loadInternal(String key) {
        Identifier modelId = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "models3d/" + key + ".gcmodel");
        Identifier texId = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/models3d/" + key + ".png");

        // 1. Try Minecraft ResourceManager first (supports resource pack overrides!)
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getResourceManager() != null) {
            Optional<Resource> res = mc.getResourceManager().getResource(modelId);
            if (res.isPresent()) {
                try (InputStream is = res.get().open()) {
                    Genshin3DModelData data = Genshin3DModelData.parse(is);
                    return Optional.of(new LoadedCharacterModel(key, data, texId));
                } catch (Exception e) {
                    GenshinCraftMod.LOGGER.warn("Failed loading 3D model {}: {}", modelId, e.getMessage());
                }
            }
        }

        // 2. Fallback to direct mod JAR classpath resource
        String cpPath = "/assets/" + GenshinCraftMod.MOD_ID + "/models3d/" + key + ".gcmodel";
        try (InputStream is = Genshin3DModelLoader.class.getResourceAsStream(cpPath)) {
            if (is != null) {
                Genshin3DModelData data = Genshin3DModelData.parse(is);
                return Optional.of(new LoadedCharacterModel(key, data, texId));
            }
        } catch (Exception e) {
            GenshinCraftMod.LOGGER.warn("Failed classpath loading 3D model {}: {}", cpPath, e.getMessage());
        }

        return Optional.empty();
    }
}
