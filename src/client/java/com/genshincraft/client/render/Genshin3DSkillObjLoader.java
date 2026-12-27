package com.genshincraft.client.render;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.model3d.BoundedLruCache;
import com.genshincraft.model3d.Genshin3DWeaponData;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

import java.io.InputStream;
import java.util.Optional;

/**
 * Lazily loads and LRU-caches all 48 baked 3D Genshin Impact SkillObj models
 * ({@code models3d/skillobjs/<id>.gcskill} + {@code textures/models3d/skillobjs/<id>.png})
 * using the compact gzipped {@code GCW1} indexed mesh format, releasing evicted GPU textures cleanly!
 */
public final class Genshin3DSkillObjLoader {
    public record LoadedSkillObj(String id, Genshin3DWeaponData mesh, Identifier textureId) {}

    public static final int MAX_CACHED_SKILL_OBJS = 16;

    private static final BoundedLruCache<String, Optional<LoadedSkillObj>> CACHE =
            new BoundedLruCache<>(MAX_CACHED_SKILL_OBJS, (id, opt) -> {
                if (opt != null && opt.isPresent()) {
                    Genshin3DModelLoader.releaseTextureSafely(opt.get().textureId());
                }
            });

    private Genshin3DSkillObjLoader() {}

    public static LoadedSkillObj get(String id) {
        if (id == null || id.isEmpty()) return null;
        Optional<LoadedSkillObj> cached = CACHE.getOrLoad(id, Genshin3DSkillObjLoader::loadInternal);
        return cached != null ? cached.orElse(null) : null;
    }

    public static void clearCache() {
        CACHE.clear();
    }

    private static Optional<LoadedSkillObj> loadInternal(String id) {
        Identifier modelId = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "models3d/skillobjs/" + id + ".gcskill");
        Identifier texId = Identifier.fromNamespaceAndPath(GenshinCraftMod.MOD_ID, "textures/models3d/skillobjs/" + id + ".png");

        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getResourceManager() != null) {
            Optional<Resource> res = mc.getResourceManager().getResource(modelId);
            if (res.isPresent()) {
                try (InputStream is = res.get().open()) {
                    return Optional.of(new LoadedSkillObj(id, Genshin3DWeaponData.parse(is), texId));
                } catch (Exception e) {
                    GenshinCraftMod.LOGGER.warn("Failed loading 3D SkillObj {}: {}", modelId, e.getMessage());
                }
            }
        }

        String cpPath = "/assets/" + GenshinCraftMod.MOD_ID + "/models3d/skillobjs/" + id + ".gcskill";
        try (InputStream is = Genshin3DSkillObjLoader.class.getResourceAsStream(cpPath)) {
            if (is != null) {
                return Optional.of(new LoadedSkillObj(id, Genshin3DWeaponData.parse(is), texId));
            }
        } catch (Exception e) {
            GenshinCraftMod.LOGGER.warn("Failed classpath loading 3D SkillObj {}: {}", cpPath, e.getMessage());
        }
        return Optional.empty();
    }
}
