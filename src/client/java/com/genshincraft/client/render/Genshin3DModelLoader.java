package com.genshincraft.client.render;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.model3d.BoundedLruCache;
import com.genshincraft.model3d.Genshin3DModelData;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

import java.io.InputStream;
import java.util.Optional;

/**
 * Lazily loads and LRU-caches Blender-exported 3D articulated Genshin Impact character models
 * ({@code models3d/<id>.gcmodel} + official 2x2 diffuse atlas {@code textures/models3d/<id>.png}),
 * automatically evicting least-recently-used meshes & releasing their 4-16 MB GPU diffuse textures
 * so memory and VRAM stay strictly bounded across long sessions!
 */
public final class Genshin3DModelLoader {
    public record LoadedCharacterModel(String key, Genshin3DModelData mesh, Identifier textureId) {}

    public static final int MAX_CACHED_MODELS = 12;

    private static final BoundedLruCache<String, Optional<LoadedCharacterModel>> CACHE =
            new BoundedLruCache<>(MAX_CACHED_MODELS, (key, opt) -> {
                if (opt != null && opt.isPresent()) {
                    releaseTextureSafely(opt.get().textureId());
                }
            });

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

    /** Safely releases an evicted 3D diffuse texture on the next render-thread tick (never mid-frame!). */
    static void releaseTextureSafely(Identifier textureId) {
        if (textureId == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        mc.execute(() -> {
            Genshin3DCharacterLayer.evictCelRenderType(textureId);
            if (mc.getTextureManager() != null) {
                mc.getTextureManager().release(textureId);
            }
        });
    }

    private static LoadedCharacterModel getByKey(String key) {
        Optional<LoadedCharacterModel> cached = CACHE.getOrLoad(key, Genshin3DModelLoader::loadInternal);
        return cached != null ? cached.orElse(null) : null;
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
