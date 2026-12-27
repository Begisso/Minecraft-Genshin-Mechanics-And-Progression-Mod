package com.genshincraft.client.render;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.model3d.BoundedLruCache;
import com.genshincraft.model3d.Genshin3DAnchorData;
import com.genshincraft.model3d.Genshin3DModelData;
import com.genshincraft.model3d.Genshin3DWeaponData;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

import java.io.InputStream;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;

/**
 * Lazily loads and LRU-caches all 60 Blender-exported 3D Genshin Impact weapon models
 * ({@code models3d/weapons/<id>.gcweapon} + bit-exact Ascended diffuse textures
 * {@code textures/models3d/weapons/<id>.png}) as well as per-character 3D hand/back anchors
 * ({@code models3d/character_anchors.json}), releasing evicted GPU textures cleanly!
 */
public final class Genshin3DWeaponLoader {
    public record LoadedWeaponModel(String weaponId, Genshin3DWeaponData mesh, Identifier textureId) {}

    public static final int MAX_CACHED_WEAPONS = 16;

    private static final BoundedLruCache<String, Optional<LoadedWeaponModel>> WEAPON_CACHE =
            new BoundedLruCache<>(MAX_CACHED_WEAPONS, (id, opt) -> {
                if (opt != null && opt.isPresent()) {
                    Genshin3DModelLoader.releaseTextureSafely(opt.get().textureId());
                }
            });
    private static volatile Map<String, Genshin3DAnchorData.CharacterAnchor> ANCHORS = null;

    private Genshin3DWeaponLoader() {}

    public static LoadedWeaponModel getWeapon(String weaponId) {
        if (weaponId == null || weaponId.isEmpty()) return null;
        Optional<LoadedWeaponModel> cached = WEAPON_CACHE.getOrLoad(weaponId, Genshin3DWeaponLoader::loadWeaponInternal);
        return cached != null ? cached.orElse(null) : null;
    }

    public static Genshin3DAnchorData.CharacterAnchor getAnchor(String modelKey, Genshin3DModelData fallbackMesh) {
        Map<String, Genshin3DAnchorData.CharacterAnchor> map = ensureAnchorsLoaded();
        Genshin3DAnchorData.CharacterAnchor a = map.get(modelKey);
        if (a != null) return a;
        if (modelKey != null && modelKey.endsWith("_alt")) {
            a = map.get(modelKey.substring(0, modelKey.length() - 4));
            if (a != null) return a;
        }
        return Genshin3DAnchorData.CharacterAnchor.fallbackFor(fallbackMesh);
    }

    public static void clearCache() {
        WEAPON_CACHE.clear();
        ANCHORS = null;
    }

    private static Map<String, Genshin3DAnchorData.CharacterAnchor> ensureAnchorsLoaded() {
        Map<String, Genshin3DAnchorData.CharacterAnchor> map = ANCHORS;
        if (map != null) return map;

        Identifier id = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "models3d/character_anchors.json");
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getResourceManager() != null) {
            Optional<Resource> res = mc.getResourceManager().getResource(id);
            if (res.isPresent()) {
                try (InputStream is = res.get().open()) {
                    map = Genshin3DAnchorData.parse(is);
                    ANCHORS = map;
                    return map;
                } catch (Exception e) {
                    GenshinCraftMod.LOGGER.warn("Failed loading character anchors {}: {}", id, e.getMessage());
                }
            }
        }
        String cpPath = "/assets/" + GenshinCraftMod.MOD_ID + "/models3d/character_anchors.json";
        try (InputStream is = Genshin3DWeaponLoader.class.getResourceAsStream(cpPath)) {
            if (is != null) {
                map = Genshin3DAnchorData.parse(is);
                ANCHORS = map;
                return map;
            }
        } catch (Exception e) {
            GenshinCraftMod.LOGGER.warn("Failed classpath loading character anchors: {}", e.getMessage());
        }
        ANCHORS = Collections.emptyMap();
        return ANCHORS;
    }

    private static Optional<LoadedWeaponModel> loadWeaponInternal(String weaponId) {
        Identifier modelId = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "models3d/weapons/" + weaponId + ".gcweapon");
        Identifier texId = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/models3d/weapons/" + weaponId + ".png");

        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getResourceManager() != null) {
            Optional<Resource> res = mc.getResourceManager().getResource(modelId);
            if (res.isPresent()) {
                try (InputStream is = res.get().open()) {
                    Genshin3DWeaponData data = Genshin3DWeaponData.parse(is);
                    return Optional.of(new LoadedWeaponModel(weaponId, data, texId));
                } catch (Exception e) {
                    GenshinCraftMod.LOGGER.warn("Failed loading 3D weapon {}: {}", modelId, e.getMessage());
                }
            }
        }

        String cpPath = "/assets/" + GenshinCraftMod.MOD_ID + "/models3d/weapons/" + weaponId + ".gcweapon";
        try (InputStream is = Genshin3DWeaponLoader.class.getResourceAsStream(cpPath)) {
            if (is != null) {
                Genshin3DWeaponData data = Genshin3DWeaponData.parse(is);
                return Optional.of(new LoadedWeaponModel(weaponId, data, texId));
            }
        } catch (Exception e) {
            GenshinCraftMod.LOGGER.warn("Failed classpath loading 3D weapon {}: {}", cpPath, e.getMessage());
        }

        return Optional.empty();
    }
}
