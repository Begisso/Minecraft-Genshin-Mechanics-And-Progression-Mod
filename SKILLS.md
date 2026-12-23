# GenshinCraft — Reusable Engineering Skills & Workflows

> Actionable, battle-tested procedures for developing, polishing, testing, and shipping **GenshinCraft** (`Minecraft 26.4.1`, Java 25, Fabric). Any new session or agent can follow these recipes directly without re-discovering project conventions or tooling quirks.

---

## Skill 1 — Build, Test & Install Loop (Minecraft 26.4.1)

**When to use:** After every code, model, texture, or audio change.

1. Run full compile + JUnit suite (`34+` tests) from `d:\Genshin Minecraft`:
   ```powershell
   & "d:\Genshin Minecraft\run-gradle.cmd" --no-daemon build
   ```
2. Install the fresh JAR directly into the user's Minecraft mods folder:
   ```powershell
   Copy-Item "d:\Genshin Minecraft\build\libs\genshincraft-0.2.0-26.4.1.jar" "C:\Users\BEGISSOR\AppData\Roaming\.minecraft\mods\genshincraft-0.2.0-26.4.1.jar" -Force
   ```
3. Before committing to Git:
   - Verify **zero `.wav` files** are staged or tracked: `git status --short` / `Get-ChildItem -Recurse -Filter '*.wav'`.
   - Never leave temporary preview sheets or scratch videos inside `d:\Genshin Minecraft` (keep scratch files in the agent scratch directory or `D:\GenshinExports\`).

---

## Skill 2 — Character Audio, Animation & VFX Reference Overhaul

**When to use:** Polishing a character (like Barbara) to match recorded Genshin Impact gameplay videos (`<Char> Gameplay.mp4` + `<Char> Dark.mp4`).

### Step A — Video Inspection (Handle >100 MB & High-Bitrate Captures)
- `ffmpeg.exe` path: `C:\Users\BEGISSOR\Downloads\AnimeWwise-master\AnimeWwise-master\tools\ffmpeg\ffmpeg.exe`
- If a capture is `>80 MB` or high-bitrate 1440p VFR (which can fail direct video reads), transcode to crisp `1280x720` 30fps CFR first:
  ```powershell
  & $ffmpeg -y -i "<input.mp4>" -vf "scale=1280:-2,fps=30" -c:v libx264 -preset veryfast -crf 20 -pix_fmt yuv420p -movflags +faststart -c:a aac -b:a 128k "<scratch\preview_720p.mp4>"
  ```
- Inspect overview at `2–3 FPS` (`medium` resolution), then zoom into key attack/skill/burst windows at `6 FPS` (`high` resolution).
- **Dark-background captures** (like `Barbara Dark.mp4` against dark cave rock) reveal translucent additive VFX, color shifts, ground ripples, staff symbols, and star silhouettes far better than daylight footage.

### Step B — Audio Policy (Vanilla Minecraft `SoundEvents` Only)
- Custom Genshin `.ogg` packs and `sounds.json` are **removed** per user direction.
- Route all UI, combat, reaction, weapon, skill, burst, and world audio cues strictly through default vanilla Minecraft `SoundEvents` inside `src/main/java/com/genshincraft/sound/GenshinSounds.java`.

### Step C — Character Movement & Weapon Rendering (Clean Vanilla Poses)
- Custom 6-bone Genshin combat limb animations (`GenshinCharacterAnimator`) are **removed** per user direction; `Genshin3DCharacterLayer.java` tracks vanilla Minecraft's `PlayerModel` cleanly with skirt-clearance and palm item attachment.
- Sync combo steps between server and client (`hitStep` pre-increment) so attack VFX arcs match the exact hit step.
- Weapon visibility rules (`Genshin3DWeaponRenderer.java`): catalysts materialize calmly at back-left shoulder during combat, hide during Burst close-ups, and fade out after idle timeout; melee weapons and bows follow natural vanilla arm movement when drawn and sheath neatly behind the back when idle.

### Step D — Custom VFX Sprites (Blender 5.2 3D Shaders + Selective Bloom ONLY!)
- **Standing Art Rule:** **NEVER** use Java `Graphics2D` procedural code AND **NEVER** use Nano Banana / quota-limited cloud image generators for character VFX textures. Always author & render character VFX sprites locally in **Blender 5.2 LTS** (`BLENDER_EEVEE` + real 3D geometry/curves/Fresnel/Voronoi/Wave shaders + Compositor `Bloom` glare + `film_transparent = True`).
- **Blender 5.2 Calibration Rules (`Standard` View Transform):**
  - Keep saturated body/color `Emission Strength` strictly in **`0.60..1.18`** (never `3.0+`, which clips to blown-out white!), pushing only specular highlights & sparkle cores to `1.50..1.85` with `CompositorNodeGlare(Type="Bloom", Threshold=0.80, Strength=0.34, Size=0.44)`.
  - Set `mat.surface_render_method = 'BLENDED'` on all translucent materials (`use_backface_culling = True` on hollow glass soap bubbles & Fresnel spirit meshes).
  - **Bloom-Alpha Post-Processing Rule:** Blender saves straight-alpha PNGs where translucent mesh pixels (`a >= 0.015`) carry full surface RGB even at `a = 0.04` (hollow glass bubble centers / stained glass), whereas outer Bloom glow sits strictly at `a < 0.015`. Only fold additive Bloom RGB into alpha where `a < 0.015` (with a 4% border fade so edges reach exact `0.000` alpha, zero square boxes!), then compress with `oxipng -o 3 -s`.
- **Dual-Background Visual QA:** Always inspect contact sheets on **both** dark cave (`#0E121E`) and daylight grass (`#60984A`) backgrounds before wiring into `WorldOverlayRenderer.java`.
- **Rendering APIs (MC 26.4.1):**
  - `RenderTypes.entityTranslucentEmissive(texId)`
  - Light constant `0x00F000F0` (never `LightTexture.FULL_BRIGHT`)
  - Billboarding via `poseStack.rotate(camera.orientation)`
  - For repeating ribbon cylinders (e.g. Barbara's `1024x256` musical staff), keep UVs strictly inside `[0.0..1.0]` per repeat segment to avoid `CLAMP_TO_EDGE` artifacts.

---

## Skill 3 — Baking 3D Genshin Models & `SkillObj` Summons

**When to use:** Adding or fixing 3D character models (`.gcm2`), weapons, or `SkillObj` summons (`.gcskill`) from `D:\My Trash\GI-Assets-main\GI-Assets-main\`.

1. **Blender 5.2 Headless Baking Rules:**
   - Remove `ARMATURE` modifiers and call `bpy.context.view_layer.update()` before reading evaluated mesh vertices in a single pass.
   - Support `bpy.ops.wm.fbx_import(...)` fallback for Blender 5.2.
   - Strip VFX helper submeshes (`Helix`, `Trail`, `Eff`, `Effect`) from weapon/character exports so glowing artifacts don't render as opaque blobs.
2. **Texture Alpha Rule:**
   - Genshin solid `_Tex_Diffuse.png` textures store emission/spec masks in Alpha — strip alpha (`magick <in> -alpha off <out>` or Pillow RGB conversion) for opaque character/weapon/SkillObj meshes.
   - Preserve straight alpha only for genuine transparent decals/VFX sprites.
3. **Rigging & Orientation Verification:**
   - Never parent forearm vertices to Head bone; verify weapon anchor & sheath orientation (e.g., Polearms back-sheath tip-up).
   - Render a multi-angle contact sheet preview after batch baking and inspect before committing.
4. **Authoring New Stylized 3D `SkillObj` Models in Blender 5.2 (Cycles Emit+AO Bake):**
   - Convert artist sRGB inputs (`c ** 2.2`) to Blender linear space inside `Emission` + `ShaderNodeAmbientOcclusion` + top-down `Normal.Z` gradient shaders so Cycles `EMIT` baking (`512x512`, `samples=6`) produces deep, jewel-like anime cel textures with zero harsh directional shadows.
   - Export `GCW1` `.gcskill` with proper `+90°` X rotation `(bx, by, bz) → (bx, bz, -by)` (`cat=0` grounded `Y >= 0`, `cat=1` centered), and reload the exported `.gcskill` + `.png` files in Blender EEVEE to visually QA every model on a contact sheet before committing.
5. **Runtime Wiring (`SkillObj`):**
   - Output `.gcskill` to `src/main/resources/assets/genshincraft/models3d/skillobjs/` and `.png` to `textures/models3d/skillobjs/`.
   - Register in `SkillObjRegistry.java` (`68` total), sync active deployables via `PlayerGenshinData` NBT, and render via `Genshin3DSkillObjRenderer.java` + `WorldOverlayRenderer.java`.

---

## Skill 4 — Porting Combat Kits, Weapons & Artifacts from `gcsim`

**When to use:** Auditing or implementing exact Genshin mechanics, cooldowns, gauge units, buffs, RES/DEF shreds, or passives.

1. Use `GcsimBuffEngine` for timed buffs, stacks, dynamic resources (Bond of Life, Nightsoul, Fighting Spirit, Verdant Dew, Radiance, Gravity), and named enemy RES/DEF shreds.
2. **Avoid Double-Counting:** Never stack a legacy static bonus in `StatCalculator.java` alongside an event-driven hook in `GcsimArtifactHooks.java` or `CharacterSpecialPassives.java`.
3. **Party Swap Integrity:** Every character-owned buff, aura, or persistent deployable must be purged cleanly in `PlayerGenshinData` when that character is removed from the active 4-slot party (out-of-combat team edit).
4. **Damage Curve Parity:** Keep raw multiplier ratios authentic to Genshin/`gcsim`, routed through GenshinCraft's vanilla-MC-balanced Lv.1→90 scaling curve.
5. **Regression Tests:** Add unit assertions in `GenshinSystemsTest.java` for every new reaction rule, stacking buff/shred, or kit passive, and confirm `.\run-gradle.cmd --no-daemon build` passes `100%`.

---

## Skill 5 — Antigravity Workspace Customization Note

- This `SKILLS.md` acts as a portable, human-readable runbook at the repository root alongside `HISTORY.md`.
- If you want Antigravity to auto-discover project skills natively via progressive disclosure in future conversations, copy individual workflows into `.agents/skills/<skill-name>/SKILL.md` (with `name` and `description` YAML frontmatter) and/or put standing project rules into `GEMINI.md` at the repo root.
