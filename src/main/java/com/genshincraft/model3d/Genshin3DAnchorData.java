package com.genshincraft.model3d;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Per-character 3D hand-grip (right/left palm) and upper-back sheath anchor coordinates extracted
 * directly from the Blender FBX armatures ({@code models3d/character_anchors.json}).
 * Pure JVM (unit-testable).
 */
public final class Genshin3DAnchorData {
    public record CharacterAnchor(
            float rHandX, float rHandY, float rHandZ,
            float lHandX, float lHandY, float lHandZ,
            float backX, float backY, float backZ,
            float height
    ) {
        /** Sensible anatomical fallback derived from a character's shoulder pivots & baked height. */
        public static CharacterAnchor fallbackFor(Genshin3DModelData mesh) {
            float h = mesh.height;
            float armLen = h * 0.305f;
            float sin19 = 0.3256f;
            float cos19 = 0.9455f;
            float rX = mesh.pivotX[Genshin3DModelData.LIMB_RIGHT_ARM] - armLen * sin19;
            float rY = mesh.pivotY[Genshin3DModelData.LIMB_RIGHT_ARM] + armLen * cos19;
            float rZ = mesh.pivotZ[Genshin3DModelData.LIMB_RIGHT_ARM];
            float lX = mesh.pivotX[Genshin3DModelData.LIMB_LEFT_ARM] + armLen * sin19;
            float lY = mesh.pivotY[Genshin3DModelData.LIMB_LEFT_ARM] + armLen * cos19;
            float lZ = mesh.pivotZ[Genshin3DModelData.LIMB_LEFT_ARM];
            float bY = mesh.pivotY[Genshin3DModelData.LIMB_RIGHT_ARM] + h * 0.05f;
            return new CharacterAnchor(rX, rY, rZ, lX, lY, lZ, 0.0f, bY, 0.175f, h);
        }
    }

    private Genshin3DAnchorData() {}

    public static Map<String, CharacterAnchor> parse(InputStream in) throws IOException {
        try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            JsonElement rootEl = JsonParser.parseReader(reader);
            if (rootEl == null || !rootEl.isJsonObject()) {
                throw new IOException("Expected JSON object in character_anchors.json");
            }
            JsonObject root = rootEl.getAsJsonObject();
            Map<String, CharacterAnchor> out = new HashMap<>(root.size() * 2);
            for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
                if (!entry.getValue().isJsonObject()) continue;
                JsonObject o = entry.getValue().getAsJsonObject();
                JsonArray rh = o.getAsJsonArray("rHand");
                JsonArray lh = o.getAsJsonArray("lHand");
                JsonArray bk = o.getAsJsonArray("back");
                if (rh == null || lh == null || bk == null || rh.size() < 3 || lh.size() < 3 || bk.size() < 3) {
                    continue;
                }
                float height = o.has("height") ? o.get("height").getAsFloat() : 1.72f;
                out.put(entry.getKey(), new CharacterAnchor(
                        rh.get(0).getAsFloat(), rh.get(1).getAsFloat(), rh.get(2).getAsFloat(),
                        lh.get(0).getAsFloat(), lh.get(1).getAsFloat(), lh.get(2).getAsFloat(),
                        bk.get(0).getAsFloat(), bk.get(1).getAsFloat(), bk.get(2).getAsFloat(),
                        height
                ));
            }
            return Collections.unmodifiableMap(out);
        }
    }
}
