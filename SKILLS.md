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

### Step B — Clean Combat Audio Slicing (Silent-Room Captures)
1. Identify exact timestamps of each isolated move (`N1..N4`, `CA`, `Skill`, `Burst`, aura pulse) from the video's audio/waveform.
2. Cut cleanly into mono/stereo Vorbis `.ogg` (`libvorbis -q:a 5`, micro fade-in/out `5–20ms` to prevent clicks) into `src/main/resources/assets/genshincraft/sounds/char/<charId>/`:
   - `na_1.ogg`..`na_4.ogg` (strictly ordered; verify no overlap bleed between consecutive hits!)
   - `ca.ogg`, `skill.ogg`, `burst.ogg`
3. Verify each clip by listening/reading its audio back before building.
4. Register/verify events in `src/main/resources/assets/genshincraft/sounds.json` and `GenshinSounds.java`.

### Step C — Choreographed 6-Bone Character Animations
- Add per-character pose choreography inside `src/client/java/com/genshincraft/client/render/GenshinCharacterAnimator.java` (invoked by `Genshin3DCharacterLayer.java`).
- Available rig bones: `head`, `torso`, `leftArm`, `rightArm`, `leftLeg`, `rightLeg` + body yaw/hop offsets.
- Sync combo steps between server and client:
  - Always emit VFX using `hitStep` (pre-increment), never post-increment `data.normalComboStep`.
  - Sync `ClientGenshinState.syncComboStepFromServer(int)` so client pose, VFX, and audio stay locked 1:1.
- Sync Burst animations with `CameraMixin.java` (`burstAnimTicks` / `getBurstCinematicProgress()`).
- Weapon visibility rules (`Genshin3DWeaponRenderer.java`): catalysts materialize gracefully at back-left shoulder during combat, hover calmly, hide during Burst close-ups, and fade out after idle timeout.

### Step D — Custom VFX Sprites (Nano Banana Only — No Procedural Java 2D!)
- **Standing Art Rule:** **NEVER** use Java `Graphics2D` / procedural code to draw character VFX textures. Always generate all character VFX sprites using the **`image-generator` subagent (Nano Banana)**.
- **Generation Prompt Formula:**
  - Always request **pure solid jet-black background (`#000000`)**, centered with generous black margin (never cropped), zero scenery/characters/text/watermarks, high-contrast Genshin Impact cel-shaded luminous anime VFX style.
  - For floor decals/mandalas: explicitly specify **strictly flat 2D top-down orthographic view (no perspective tilt)**.
  - For wide ribbons/staves: request `16:9` horizontal straight edge-to-edge layout; crop vertically and wrap in UV chunks strictly inside `[0.0..1.0]` per repeat so `CLAMP_TO_EDGE` samplers never glitch.
- **Black-to-Alpha Pipeline:** Convert generated Nano Banana `.jpg`s into straight-alpha RGBA `.png`s using Python `Pillow` (`floor` noise strip + gamma-balanced un-premultiplied luminance-alpha, `LANCZOS` resize to power-of-two `256`/`512`/`1024x256`, then `oxipng -o 3 -s`).
- **Dual-Background Visual QA:** Always render and visually inspect contact sheets on **both** a dark cave background (`#0E121E`) and bright Minecraft grass green (`#60984A`) to guarantee zero black boxes or gray halos before wiring into `WorldOverlayRenderer.java`.
- **Rendering APIs (MC 26.4.1):**
  - `RenderTypes.entityTranslucentEmissive(texId)`
  - Light constant `0x00F000F0` (never `LightTexture.FULL_BRIGHT`)
  - Billboarding via `poseStack.rotate(camera.orientation)`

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
4. **Runtime Wiring (`SkillObj`):**
   - Output `.gcskill` to `src/main/resources/assets/genshincraft/models3d/skillobjs/` and `.png` to `textures/models3d/skillobjs/`.
   - Register in `SkillObjRegistry.java`, sync active deployables via `PlayerGenshinData` NBT, and render via `Genshin3DSkillObjRenderer.java` + `WorldOverlayRenderer.java`.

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
