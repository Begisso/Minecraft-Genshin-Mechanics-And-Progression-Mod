# GenshinCraft — Project History & Session Log

> Persistent project changelog, architecture map, local environment notes, and standing user rules for **GenshinCraft** (`genshincraft`, `0.2.0-26.4.1`) — Fabric mod for **Minecraft 26.4.1** (Java 25, Fabric Loader `>=0.20.1`, Fabric API, unobfuscated Mojang mappings).
>
> **Repository:** `https://github.com/Begisso/Minecraft-Genshin-Mechanics-And-Progression-Mod` (`origin/main`)
> **Workspace:** `d:\Genshin Minecraft`
> **Installed Mod JAR:** `C:\Users\BEGISSOR\AppData\Roaming\.minecraft\mods\genshincraft-0.2.0-26.4.1.jar`

---

## Standing Rules & Constraints
- **Never** shut down the PC.
- **Never** commit raw `.wav` files to the repository (use compressed `.ogg` only).
- **Never** extract or decrypt proprietary encrypted `.blk` archives from the Genshin Impact game client; only use user-provided open exports (`D:\My Trash\GI-Assets-main`, gameplay captures in `D:\My Trash\Barbara Arts\`, open-source `gcsim` mechanics, or newly authored assets).
- Always run `.\run-gradle.cmd --no-daemon build` (which compiles + runs the full JUnit suite, currently `34/34` passing) and copy `build/libs/genshincraft-0.2.0-26.4.1.jar` to `C:\Users\BEGISSOR\AppData\Roaming\.minecraft\mods\genshincraft-0.2.0-26.4.1.jar` after code/asset updates.
- Never alter vanilla Minecraft's XP curve; Genshin character EXP from Minecraft XP runs in parallel (`Lv.70` vanilla MC XP == `Lv.1→90` Genshin EXP).
- **VFX Texture Rule:** Ditch procedural Java 2D texture generation — generate all character VFX sprites using **Nano Banana (`image-generator`)** on pure `#000000` black backgrounds, converted to clean straight-alpha PNGs + visually verified on dark and daylight backgrounds.

---

## Architecture Quick Map

| Area | Primary Files |
|---|---|
| Mod Entry & Networking | `src/main/java/com/genshincraft/GenshinCraftMod.java`, `network/GenshinNetworking.java` |
| Client Entry & State | `src/client/java/com/genshincraft/client/GenshinCraftClient.java`, `client/ClientGenshinState.java` |
| Combat & Abilities | `character/AbilityExecutor.java`, `combat/ElementalCombatEngine.java`, `combat/StatCalculator.java`, `combat/GcsimBuffEngine.java`, `combat/GcsimArtifactHooks.java`, `combat/CharacterSpecialPassives.java` |
| Roster / Gear Data | `character/CharacterRegistry.java` (130 chars), `character/WeaponRegistry.java` (60 weapons), `character/ArtifactSet.java` (55 sets), `data/PlayerGenshinData.java` |
| 3D Character & Weapon Rendering | `client/render/Genshin3DCharacterLayer.java`, `client/render/Genshin3DModelLoader.java`, `client/render/GenshinCharacterAnimator.java`, `client/render/Genshin3DWeaponRenderer.java` |
| 3D SkillObj Summons | `client/render/SkillObjRegistry.java`, `client/render/Genshin3DSkillObjLoader.java`, `client/render/Genshin3DSkillObjRenderer.java` |
| World & Combat VFX | `client/hud/WorldOverlayRenderer.java`, `combat/AbilityVfxEngine.java`, `src/main/resources/assets/genshincraft/textures/vfx/` |
| Burst Camera & Mixins | `mixin/client/CameraMixin.java`, `mixin/client/PlayerRendererMixin.java`, `mixin/LiquidBlockMixin.java` |
| Audio | `sound/GenshinSounds.java`, `src/main/resources/assets/genshincraft/sounds.json`, `src/main/resources/assets/genshincraft/sounds/` |
| Tests | `src/test/java/com/genshincraft/GenshinSystemsTest.java` (`34` JUnit tests) |

---

## Local Environment & External Tooling

- **Java / Gradle:** Bundled JDK inside `d:\Genshin Minecraft\.toolchain\` via `run-gradle.cmd` (Java 25 for MC 26.4.1 build; JDK 21 helper also present in `.toolchain`).
- **Blender:** `Blender 5.2.0 LTS` (on User `PATH`).
- **Asset / Media Utilities:**
  - `ffmpeg.exe`: `C:\Users\BEGISSOR\Downloads\AnimeWwise-master\AnimeWwise-master\tools\ffmpeg\ffmpeg.exe` (fallback: `C:\Program Files\iFlyDown\resources\app.asar.unpacked\bin\ffmpeg.exe`)
  - `oxipng.exe`: `D:\GenshinTools\oxipng.exe`
  - ImageMagick `7.1.2-38`, Python 3.11 (`Pillow`, `UnityPy`), `D:\GenshinTools\scripts\` (`bake_anims.py`, `bake_vfx_meshes.py`, `bake_vfx_textures.ps1`, `bake_all.ps1`)
  - `D:\GenshinTools\` also holds `AssetStudioModGUI.exe`, `AssetStudioModCLI.exe`, `RazToolsStudio`, `AssetRipper`.
- **User Local Asset Libraries:**
  - 3D Character / Weapon / SkillObj models: `D:\My Trash\GI-Assets-main\GI-Assets-main\`
  - Gameplay VFX/Audio Reference Videos: `D:\My Trash\Barbara Arts\` (`Barbara Gameplay.mp4`, `Barbara Dark.mp4`) and `D:\My Trash\Barbara Art\` (`Genshin Impact Reference.mp4`, `Recorded With Enemy.mp4`).

---

## Milestone Timeline (Chronological)

### Phase 1 — Core Foundation & Port to Minecraft 26.4.1 (`2026-12-19` → `2026-12-20`)
- **`779e024`–`03039b5`**: Initial Fabric mod with 104 characters, 42 artifact sets, 60 weapons, elemental reactions, gacha banners with shared pity and randomized 4★ rate-ups, official portraits, weapon/artifact icons, Resin Ore, Night Ley Lines, Wither/Dragon Prototype Billets, and Amethyst/Redstone/Glowstone progression.
- **`686c2a0`–`3e98df7`**: Ported to **Minecraft 26.4.1 (Java 25, unobfuscated Mojang mappings)**; expanded roster to **130 characters** (including Snezhnaya & Nod-Krai); added 650 official Talent icons; vanilla-friendly progression (Copper Nuggets, Nether Quartz EXP, Dragon Head Crowns, Nether Star Lv.100); remapped Skill/Burst to `R`/`G`; fixed GUI layout/contrast.

### Phase 2 — Combat Balance, Reactions, Cooking, Exploration & Progression (`2026-12-20`)
- **`9d4dd99`–`afda05e`**: Official material icons, 7 Elemental Shields (+ mob spawns), 239-dish Genshin Cooking (4-slot Furnace, chest scrolls, Cook villagers), and reference-matched 3D Physalis Bloom Cores with green flash lighting.
- **`bce25ef`–`eaad632`**: Vanilla-balanced Genshin DMG with authentic accelerating Lv.1→90 scaling curve (`GenshinCraft_Damage_Scaling_Lv1_to_Lv90.xlsx`); 20s combat lock for team/gear changes (free `1–4` active switching); benched buff purge; Barbara C6 auto-revive; offhand lock; monumental Night Petrified Artifact Trees with 128-block glowing guardian aggro; individual non-prototype Weapon Banners; redesigned gearing menu.
- **`e5427c5`–`a717542`**: Hold-Attack morphs/beams, Hold-Run Alternate Sprints, water-walking, double jumps, Freeze lock/tint/boss immunity, 210 5-slot Artifact piece icons with 1★–5★ rarity frames, `LiquidBlockMixin` crash fix, and parallel Minecraft-XP-to-Character-EXP gain (`Lv.70` MC XP == `Lv.90` Char EXP).
- **`ddb0189`–`913e0d9`**: Full `Prompts.txt` pass — real 3D FBX character models (`GCM2` format, `Face_Eye`, 1024px Non-Color atlases, 2-bone LBS, Genshin cel-shader, 25 Lv.100 alternate skins), all 60 3D weapon models, 4-tier Ascension Gems + Dust of Azoth conversion, Weapon Ascension, halved character HP, sleep half-HP revive, inline item icons, overhead element icons, Geo/Overload `1U/2U` ore breaking, Amber starter, world Oculi + Oculi Compass, Character Search + Team Presets, and craftable unbreakable **Statues of the Seven**.
- **`ca984f1`–`74a5563`**: Fixed Forearm→Head rigging bug across 122 models, fixed dress/shield clipping & catalyst spin speed, stripped VFX submeshes from Crimson Moon's Semblance & fixed Polearm back-sheath orientation, and exported 28 remaining missing 3D character models (Lauma, Nod-Krai, Snezhnaya, alt skins).

### Phase 3 — Audio Pack, Video Reference Accuracy & Nod-Krai Lunar Reactions (`2026-12-21` → `2026-12-22`)
- **`2b4362d`–`fd75163`**: Integrated non-haptic Genshin audio pack (581→904 events, stripped PS5 DualSense haptics & foley, added UI/Gacha/Reaction/Traveler SFX); added player elemental applications (quartered Freeze, 0.25s EC microstun, Overload KB1 exempting causer, Stamina→Hunger, Milk cleanse).
- **`b8209f0`**: Reference-verified **Lunar-Bloom / Verdant Dew** and stacking Bloom CRITs (Lauma A1 + Nahida C2, including Nilou Bountiful Cores); Burst invulnerability + movement lock + 3rd-person Genshin close-up Burst camera (`CameraMixin`).
- **`9d5bcb2`–`270dd93`**: Added `/maxall`, Creative gear/team lock bypass, Statue of the Seven KeepInventory ward zone, `Ctrl`/`Shift` Dash-Sprint swap, universal Plunge Attack, strictly ordered `N1→N4` NA audio, and `gcsim`-verified **Lunar-Crystallize** (3 Moondrift Statues + Zibai Radiance/horse) & **Lunar-Charged** (Thundercloud + Ineffa Birgitta + Columbina Gravity Ripple). Synced `README.md`, `fabric.mod.json`, and GitHub description.

### Phase 4 — Full `gcsim` Parity, 48 Baked 3D SkillObjs & Character Polish (`2026-12-22` → `2026-12-23`)
- **`4cd0765`**: Full `gcsim` combat engine port — unified `GcsimBuffEngine`, **55 artifact sets**, **60 event-driven weapon passives**, and **117+ character A1/A4/C1–C6 kits**, de-duplicated static vs. dynamic shreds/buffs (`33/33` tests).
- **`de2de57`**: Batch-baked **48 iconic 3D Genshin `SkillObj` models** (`Guoba`, `Oz`, `Sesshou Sakura`, `Bake-Kurage`, `Ushi`, `Jade Screen`, `Dawn Phoenix`, `Monoceros Whale`, `Boo Tao`, `Solar Isotoma`, `Dreamsphere`, `Cuilein-Anbar`, `Jumpy Dumpty`, `Yuegui`, `Lea Lotus Lamp`, etc.) into `.gcskill` + `.png`, added `SkillObjRegistry` & `Genshin3DSkillObjRenderer`, synced live deployables via NBT (`34/34` tests).
- **`c602d4c`**: **Barbara Full Reference Overhaul (`Barbara Gameplay.mp4`)**:
  - Replaced all 8 Barbara audio clips (`na_1`–`na_4`, `ca`, `skill`, `burst`, gentle `aura_pulse_hydro`) cut cleanly from silent-room capture.
  - Fixed roster-wide `+1` NA combo-step VFX/audio desync bug (`hitStep` vs. post-increment `normalComboStep`) + server→client combo sync.
  - Added reusable **`GenshinCharacterAnimator`** with choreographed 6-bone poses for Barbara N1–N4, CA, E spin, and 3-beat Q Burst synced 1:1 with `CameraMixin`.
  - Upgraded Catalyst rendering: fades in at back-left shoulder during combat, hovers calmly, hides during Burst close-up, fades out after ~3s idle.
  - Added initial custom Barbara VFX textures (`barbara_star_sigil`, `barbara_pastel_star`, `barbara_bubble`, `barbara_music_note`, `barbara_burst_mandala`) + N1–N4 splashes, CA 5-band Pastel Rainbow Arch, E bubble fanfare + 5-line Melody Loop staff, and Q Burst stage (`34/34` tests).
- **Nano Banana VFX Overhaul (`2026-12-23`, Barbara Dark + Reference + With Enemy)**:
  - Permanently replaced procedural Java 2D VFX textures with **13 Nano Banana anime-painted straight-alpha VFX sprites** (verified on dark cave + daylight grass backgrounds):
    - **Barbara (9/9 complete, 1:1 `Barbara Dark.mp4` + `Barbara Gameplay.mp4`)**: `barbara_star_sigil.png` (twin flying convex-rounded liquid-ribbon N4 pentagrams with iridescent mint→cyan→periwinkle shift), `barbara_water_splash.png` (N1–N4 spiky cobalt-aqua water-crown impact + hand-origin ripple orb), `barbara_pastel_star.png` (chubby rounded 5-pt tintable pastel stars), `barbara_bubble.png`, `barbara_water_crescent.png` (E Cast Phase 1: 3 orbiting liquid water crescents → Phase 2 fusing liquid ring), `barbara_melody_staff.png` (Phase 3: 4-wave royal-blue 5-line `𝄞 2/4` staff ribbon with iridescent pink-cyan glints), `barbara_puddle_ripple.png` (dripping raindrops + concentric floor ripples), `barbara_burst_mandala.png`, `barbara_music_note.png`.
    - **Nilou (2/3 wired)**: `nilou_water_pool.png` (ornate cerulean-gold lotus-filigree Tranquility Aura pool) & `nilou_lotus_burst.png` (Dance of Abzendegi blooming water lotus `NILOU_LOTUS_BURST = 24`).
    - **Nahida (1/4 wired)**: `nahida_shrine_floor.png` (ornate golden-emerald Sumeru Shrine of Maya palace floor mandala).
    - **Shared Bloom / Bountiful Core / Lunar-Bloom (1/1 wired)**: `dendro_bloom_burst.png` (explosive golden-lime & emerald 4-point Dendro starburst).
  - **Queued for Nano Banana once 5-hour image quota resets (8 sprites)**: `nilou_slash_wave`, `nahida_keycap_rune`, `nahida_trikarma_lotus`, `nahida_shrine_arch`, `lauma_moon_antler_arch`, `lauma_sanctuary_ring`, `lauma_spectral_stag`, `lauma_lunar_crescent`.

---

## Minecraft 26.4.1 / Rendering Technical Gotchas
- `LightTexture.FULL_BRIGHT` does **not** exist in MC 26.4.1; use literal `0x00F000F0`.
- `PoseStack.mulPose` accepts `Matrix4fc` (not `Quaternionf`); for camera billboarding use `poseStack.rotate(camera.orientation)`.
- Solid Genshin `_Tex_Diffuse.png` textures store emission/specular masks in the alpha channel — strip alpha (`-alpha off`) when baking opaque 3D meshes (`GCM2` / `.gcskill`) so meshes don't turn invisible.
- Blender 5.2 FBX baking: remove `ARMATURE` modifiers + call `bpy.context.view_layer.update()` before single-pass vertex collection; support fallback `bpy.ops.wm.fbx_import(...)`.
