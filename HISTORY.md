# GenshinCraft — Project History & Session Log

> Persistent project changelog, architecture map, local environment notes, and standing user rules for **GenshinCraft** (`genshincraft`, `0.2.0-26.4.1`) — Fabric mod for **Minecraft 26.4.1** (Java 25, Fabric Loader `>=0.20.1`, Fabric API, unobfuscated Mojang mappings).
>
> **Repository:** `https://github.com/Begisso/Minecraft-Genshin-Mechanics-And-Progression-Mod` (`origin/main`)
> **Workspace:** `d:\Genshin Minecraft`
> **Installed Mod JAR:** `C:\Users\BEGISSOR\AppData\Roaming\.minecraft\mods\genshincraft-0.2.0-26.4.1.jar`

---

## Standing Rules & Constraints
- **Never** shut down the PC.
- **Never** commit raw `.wav` or custom Genshin `.ogg` audio files — stick strictly to default vanilla Minecraft `SoundEvents` (`sounds/` and `sounds.json` removed per user request).
- **Never** extract or decrypt proprietary encrypted `.blk` archives from the Genshin Impact game client; only use user-provided open exports (`D:\My Trash\GI-Assets-main`, gameplay captures in `D:\My Trash\Barbara Arts\`, open-source `gcsim` mechanics, or newly authored assets).
- Always run `.\run-gradle.cmd --no-daemon build` (which compiles + runs the full JUnit suite, currently `37/37` passing) and copy `build/libs/genshincraft-0.2.0-26.4.1.jar` to `C:\Users\BEGISSOR\AppData\Roaming\.minecraft\mods\genshincraft-0.2.0-26.4.1.jar` after code/asset updates.
- Never alter vanilla Minecraft's XP curve; Genshin character EXP from Minecraft XP runs in parallel (`Lv.70` vanilla MC XP == `Lv.1→90` Genshin EXP).
- **VFX & 3D Model Rule:** Author & render ALL character VFX sprites (`48` total) and custom 3D `SkillObj` models (`70` total + `training_dummy`) locally in **Blender 5.2 LTS** (`BLENDER_EEVEE` + selective `Bloom` for VFX, Cycles `EMIT` + AO bake for 3D SkillObjs) — **NO Java 2D procedural textures, NO Nano Banana.**

---

## Architecture Quick Map

| Area | Primary Files |
|---|---|
| Mod Entry & Networking | `src/main/java/com/genshincraft/GenshinCraftMod.java`, `network/GenshinNetworking.java` |
| Client Entry & State | `src/client/java/com/genshincraft/client/GenshinCraftClient.java`, `client/ClientGenshinState.java` |
| Combat & Abilities | `character/AbilityExecutor.java`, `combat/ElementalCombatEngine.java`, `combat/StatCalculator.java`, `combat/GcsimBuffEngine.java`, `combat/GcsimArtifactHooks.java`, `combat/CharacterSpecialPassives.java` |
| Roster / Gear Data | `character/CharacterRegistry.java` (130 chars), `character/WeaponRegistry.java` (60 weapons), `character/ArtifactSet.java` (55 sets), `data/PlayerGenshinData.java` |
| 3D Character & Weapon Rendering | `client/render/Genshin3DCharacterLayer.java`, `client/render/Genshin3DModelLoader.java`, `client/render/Genshin3DWeaponRenderer.java` (vanilla Minecraft poses, no custom combat animations) |
| 3D SkillObj Summons | `model3d/SkillObjRegistry.java` (70 models), `client/render/Genshin3DSkillObjLoader.java`, `client/render/Genshin3DSkillObjRenderer.java` |
| World & Combat VFX | `client/hud/WorldOverlayRenderer.java`, `character/AbilityVfxEngine.java`, `src/main/resources/assets/genshincraft/textures/vfx/` (48 Blender 5.2 sprites) |
| Burst Camera & Mixins | `mixin/client/CameraMixin.java`, `mixin/client/PlayerRendererMixin.java`, `mixin/LiquidBlockMixin.java` |
| Audio | `sound/GenshinSounds.java` (pure default vanilla Minecraft `SoundEvents`; zero custom `.ogg`/`sounds.json`) |
| Tests | `src/test/java/com/genshincraft/GenshinSystemsTest.java` (`37` JUnit tests) |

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
- **Full 21-Sprite Blender 5.2 3D VFX Pipeline (`2026-12-23`, Barbara + Nilou + Nahida + Lauma + Bloom — Zero Nano Banana, Zero Java 2D)**:
  - Rebuilt **all 21** character & reaction VFX textures locally in **Blender 5.2 LTS** (`BLENDER_EEVEE` + 3D sculpted meshes/Bezier ribbons/Fresnel glass/Voronoi caustics + selective `Bloom` + hollow-Fresnel-preserving straight-alpha post-processing, visually QA'd on dark cave + daylight grass):
    - **Barbara (`9/9`):** `barbara_star_sigil.png` (N4 twin curved iridescent pentagrams + crystal-clear central orb), `barbara_water_splash.png` (spiky cobalt-aqua water-crown), `barbara_pastel_star.png` (chubby puffed 5-pt tintable star), `barbara_bubble.png` (crystal-clear iridescent soap bubble), `barbara_water_crescent.png` (E Cast Phase 1 orbital liquid arcs), `barbara_melody_staff.png` (1024×256 seamless 5-line royal-blue 3D staff with `𝄞 2/4` & sparkles), `barbara_puddle_ripple.png` (raindrop floor ripples), `barbara_burst_mandala.png`, `barbara_music_note.png`.
    - **Nilou (`3/3`):** `nilou_water_pool.png` (cerulean-gold lotus Tranquility Aura pool + pink petals), `nilou_slash_wave.png` (Sword Dance sweeping Hydro wave ribbon), `nilou_lotus_burst.png` (Dance of Abzendegi 16-petal blooming water lotus).
    - **Nahida (`4/4`):** `nahida_keycap_rune.png` (NA beveled emerald keycap + 4-leaf clover), `nahida_trikarma_lotus.png` (E Seed of Skandha / Tri-Karma glowing lotus star), `nahida_shrine_arch.png` (8 towering translucent emerald Sumeru cathedral archways with hanging jewel lantern mounted around Shrine of Maya!), `nahida_shrine_floor.png` (golden-emerald Sumeru floor mandala).
    - **Lauma (`4/4`):** `lauma_moon_antler_arch.png` (Q towering branching Sacred Stag Antler Archway cradling blazing Crescent Moon), `lauma_sanctuary_ring.png` (E Frostgrove Sanctuary jade ring + 8 silver crescent moons), `lauma_spectral_stag.png` (Hold-LMB translucent leaping ethereal stag + flanking deer wisps), `lauma_lunar_crescent.png` (NA/CA/Lunar-Bloom sweeping silver-mint crescent wave).
    - **Shared Dendro Bloom / Bountiful Core (`1/1`):** `dendro_bloom_burst.png` (explosive golden-lime 4-pt starburst + emerald leaves).
- **`907e24f` & `5b03f5c`**: GZIP-compressed `genshincraft:sync_player` NBT payload (fixes 2 MB `NbtAccounterException` disconnect after `/maxall`) + idempotent `/maxall` + 8-way WASD movement-directional Shift Dash (`35/35` tests).
- **Vanilla Audio/Pose Cleanup + 20 New Blender 3D SkillObjs + 20 Roster-Wide Blender VFX (`2026-12-23`):**
  - Removed all `927` custom Genshin `.ogg` files, `sounds.json`, and `GenshinCharacterAnimator.java`; routed `GenshinSounds.java` strictly to default vanilla Minecraft `SoundEvents` and restored clean vanilla `PlayerModel` character/weapon movement in `Genshin3DCharacterLayer.java` & `Genshin3DWeaponRenderer.java`.
  - Sculpted & Cycles-Emit+AO baked **20 new 3D `.gcskill` models** in Blender 5.2 (`68` total in `SkillObjRegistry`): `zhongli_stele`, `zhongli_meteor`, `venti_stormeye`, `raiden_chakra`, `furina_salon`, `mavuika_sunring`, `arlecchino_balemoon`, `neuvillette_droplet`, `kazuha_maple`, `ayaka_frostflake`, `bennett_crest`, `xiao_yaksha_spear`, `navia_cannon`, `chiori_tamoto`, `emilie_lumidouce`, `xianyun_starwicker`, `columbina_seraph_halo`, `ineffa_birgitta`, `zibai_moondrift`, and `skirk_void_rift`.
  - Rendered **20 new roster-wide Blender 5.2 EEVEE+Bloom VFX sprites** (`41` total in `textures/vfx/`): 6 elemental slash waves (`slash_{pyro,electro,cryo,anemo,geo,physical}`), 7 elemental ground field mandalas (`field_{pyro,hydro,cryo,electro,anemo,geo,dendro}`), and 7 universal combat/impact sigils (`vfx_catalyst_orb`, `vfx_spear_thrust`, `vfx_claymore_crack`, `vfx_vortex_spiral`, `vfx_shield_hex`, `vfx_lightning_strike`, `vfx_crimson_moon`), wired into `WorldOverlayRenderer.java` across every weapon type, skill, burst, and Lunar reaction (`35/35` tests).
- **Combat Polish, Proximity Burgeon/Homing Hyperbloom, Bespoke Blender VFX & Artifact Grid/Creative Catalog (`2026-12-23`):**
  - Rendered **3 new bespoke Blender 5.2 VFX sprites** (`44` total in `textures/vfx/`): `arlecchino_red_wing.png`, `nahida_dome_canopy.png`, and `hyperbloom_homing_trace.png`.
  - **Dash & Combat Mechanics:** Grounded/underwater-only Shift Dash at halved distance (`0.44`); **Barbara** Skill tick interval doubled (`36→72`, half frequency); **Beidou / Yun Jin / Candace** full immortality while holding `E` counter stance; **Catalyst** one-burst Charged Attacks on `2.0s` (`40`-tick) cooldown; Charged Attacks consume `0.25` hunger bar (`2.0f` exhaustion, respecting kit overrides like Hu Tao C1, Ningguang, Neuvillette, Wriothesley, Itto, Columbina Dew, Klee, Yanfei & stamina food/passives).
  - **Proximity Burgeon/Hyperbloom & Homing Trace:** Pyro/Electro attacks, skills, bursts, swirls, and deployables trigger nearby Dendro Cores even without direct mob impact; Hyperbloom converts cores into rising-then-homing green sprawling-shot traces (`HyperbloomMissileManager` + `hyperbloom_homing_trace.png`).
  - **Nahida Shrine & Arlecchino Wing:** Doubled Nahida Burst radius (`18`-block combat box, `20.4`-block `12`-arch dome with 48 upper stained-glass canopy panels & golden ribs covering the top half); Arlecchino displays her sweeping crimson **left** wing during Hold-Attack special sprint.
  - **Artifact Bag Grid & Creative Catalog:** Redesigned Artifacts `1. Equip Grid` into a `6×4` rarity-framed icon grid with live hover substat inspection & wheel paging, plus a Creative Mode `4. Creative All` tab browsing all **55 Artifact Sets** with custom Slot, Main Stat, Level, Rarity, and one-click Spawn/Equip/Full-5pc (`36/36` tests).
- **Training DPS Dummy, Escoffier Cooking Mek, Raiden Behind-Player Chakra, Bennett Thumbs-Up Circle & Roster Portrait Icons (`2026-12-23`):**
  - **Training DPS Dummy:** Craftable vertical `Pumpkin / Obsidian / Obsidian` recipe (works with Carved or regular Pumpkin) spawning an immortal, zero-i-frame 3D Blender-sculpted `TrainingDummyEntity` displaying live rolling **DPS / Total / Last / Max** nameplate stats (Right-Click resets; Sneak+Right-Click picks back up).
  - **Escoffier Cooking Mek:** Sculpted Blender 5.2 `escoffier_mek.gcskill` (`69` total SkillObjs) hovering right beside the player's shoulder (`FOLLOW_SHOULDER`) and launching homing icy-cyan Frosty Parfait Cryo traces (`cryo_homing_trace.png`) that pop into small Cryo AoE snowflake bursts (`cryo_small_burst.png`) on impact.
  - **Raiden Chakra & Bennett Field:** Raiden's `raiden_chakra` now hovers cleanly directly **behind the player's back** (`BEHIND_PLAYER`, synced via `raidenEyeTicks`); Bennett's Fantastic Voyage Burst now renders a **doubled-radius (`12.0`-block)** crimson floor circle with the glowing **Thumbs-Up integrated directly into the red circle texture** (`bennett_burst_field.png`, `47` Blender VFX total).
  - **Character Selector Portrait Icons:** Added `18×18` rarity-framed official Character Portrait icons (with Element outlines) next to every character button in the left Roster Sidebar + Element filter icon & sidebar scroll-wheel paging (`37/37` tests).
  - **Lunar-Charged Balance:** Reduced all Lunar-Charged reaction & Direct Lunar-Charged damage by `3×` (`LUNAR_CHARGED_DAMAGE_MULTIPLIER = 1.0 / 3.0` in `ElementalCombatEngine`).
  - **Tamed Dogs Protection, Silent Dash & Burst Camera/Anim/Invulnerability Removal:** Tamed Wolves (`Wolf.isTame()`) are now completely immune to all Genshin attacks, reactions, pulls, marks, and deployables; removed dash sound effects; removed Elemental Burst animation lock, close-up camera (`CameraMixin`), HUD letterbox, and burst invulnerability.
  - **Anemo Traveler Gust Surge Tornado & Infused Variants:** Sculpted Blender 5.2 3D funnel `anemo_mc_tornado.gcskill` (`70` SkillObjs) with 5 full-saturation elemental textures (`Base Anemo`, `Cryo`, `Pyro`, `Hydro`, `Electro`) + `tornado_wind_blade.png` (`48` Blender VFX). Travels forward for `6s`, climbs steps / traps against walls, pulls & carries non-boss enemies, absorbs **`Cryo > Pyro > Hydro > Electro`** from entity auras or world blocks (ice/snow/fire/lava/water/redstone), and deals dual Anemo + Absorbed Element damage with C6 RES shred (`37/37` tests).

---

## Minecraft 26.4.1 / Rendering Technical Gotchas
- `LightTexture.FULL_BRIGHT` does **not** exist in MC 26.4.1; use literal `0x00F000F0`.
- `PoseStack.mulPose` accepts `Matrix4fc` (not `Quaternionf`); for camera billboarding use `poseStack.rotate(camera.orientation)`.
- Solid Genshin `_Tex_Diffuse.png` textures store emission/specular masks in the alpha channel — strip alpha (`-alpha off`) when baking opaque 3D meshes (`GCM2` / `.gcskill`) so meshes don't turn invisible.
- Blender 5.2 FBX baking: remove `ARMATURE` modifiers + call `bpy.context.view_layer.update()` before single-pass vertex collection; support fallback `bpy.ops.wm.fbx_import(...)`.
