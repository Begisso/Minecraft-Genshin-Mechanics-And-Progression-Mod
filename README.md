# GenshinCraft — Genshin Impact Mechanics & Progression for Minecraft 26.4.1 (Fabric)

> **Download Mod JAR:** Grab the latest pre-built **`genshincraft-0.2.0-26.4.1.jar`** from [**GitHub Releases**](https://github.com/Begisso/Minecraft-Genshin-Mechanics-And-Progression-Mod/releases/latest) (hosted via Releases because the 3D character models & textures JAR is ~218 MB, above GitHub's 100 MB git-blob limit).

A **Minecraft 26.4.1** (Java 25, Fabric) mod implementing authentic Genshin Impact combat, elemental reactions (including Nod-Krai Lunar reactions), 3D character, weapon, and 70 3D SkillObj models, 48 Blender 5.2 3D VFX sprites, a craftable Training DPS Dummy, default vanilla Minecraft audio, exploration-driven wishing, Statues of the Seven, Oculi progression, Genshin cooking, and vanilla-balanced survival progression.

## Core Highlights
- **Permanent 4-Slot Party Hotbar (`1–4`), 3D Character & Weapon Models & Lv.100 Outfits:**
  - Hotbar slots `1–4` are soulbound party slots that **never drop on death** and never occupy your off-hand; slots `5–9` stay normal Minecraft utility slots.
  - Pressing `1–4` live-swaps your active character with **3D Genshin character models, 3D weapon models, 68 3D Skill/Burst/Summon SkillObj models** (Zhongli Stele & Meteor, Venti Stormeye, Raiden Chakra Desiderata, Furina Gentilhomme Usher, Mavuika Sunring, Arlecchino Balemoon, Neuvillette Droplet, Kazuha Maple, Ayaka Frostflake, Bennett Thumbs-Up Crest, Xiao Yaksha Mask & Spears, Navia Cannon, Chiori Tamoto, Emilie Lumidouce, Xianyun Starwicker, Columbina Seraph Halo, Ineffa Birgitta, Zibai Moondrift Obelisk, Skirk Void Rift, Guoba, Oz, Sesshou Sakura, Bake-Kurage Jellyfish, Ushi, Jade Screen, Dawn Phoenix, Monoceros Whale, Boo Tao, Yuegui, Dreamsphere, etc.), **official portraits, and talent icons**.
  - **25 Alternate Skins** unlock permanently when raising a character to **Lv.100** (via Masterless Stella Fortuna / Nether Stars).
  - **Combat Team/Gear Lock & KO Rules:** Changing team composition or gear is locked for `20s` after dealing/taking damage (**bypassed in Creative Mode**). Swapping a unit out of your party clears that character's active buffs/deployables to prevent off-team buff stacking. Dropping to `0 HP` triggers **Barbara C6 off-field auto-revive** (if ready), else KO auto-swaps to the next alive teammate; if all 4 teammates fall, you die. Sleeping in a bed revives fallen characters at 50% HP.
  - **Character Search, Portrait-Icon Roster Selector & 6 Team Presets** (supports running multiple Elemental Travelers in the same team!).
  - **Craftable Training DPS Dummy:** Craft with a Pumpkin above 2 Obsidian in a vertical line (`P / O / O`) to place an immortal, zero-i-frame 3D test dummy displaying live **DPS / Total / Last / Max** damage stats (Right-Click resets; Sneak + Right-Click picks back up).

- **130 Playable Characters Across Every Region (`gcsim`-Faithful Combat Engine):**
  - Covers **all 7 Traveler Elements** plus characters from Mondstadt, Liyue, Inazuma, Sumeru, Fontaine, Natlan, and **Nod-Krai** (including **Lauma, Nefer, Ineffa, Columbina, Zibai, Flins, Varka, Durin, Jahoda, Illuga, Nicole, Linnea**, and more), rebalanced to vanilla Minecraft mob HP with Genshin's authentic Lv.1→90 scaling curve.
  - **Full `gcsim` Combat Parity:** Unified timed modifier/stack/status/resource engine (`GcsimBuffEngine`) powering **all 117 `gcsim` character A1/A4/C1–C6 kits**, stacking named enemy **RES shred & DEF shred** (VV, Deepwood, Zhongli, Xilonen, Escoffier, Citlali, Chevreuse, Lisa, Mavuika C2, Nahida C2, Raiden C2, Faruzan, Shenhe, Mona Omen, etc.), **Bond of Life (`0–200%`)**, **Nightsoul Points**, **Fighting Spirit (`0–200`)**, **Moonsign Ascendant Gleam**, **Hexerei Secret Rite**, and live dynamic **HUD resource gauges** (all cleanly purged when swapping characters out of party!).
  - Includes Tap vs. Hold Elemental Skills, Camera Viewfinder Hold-E (**Nahida** 8-target lock + flora harvest, **Charlotte**), Multi-Step / Multi-Charge skills (**Nilou** 3-step Pirouette, **Diluc**, **Keqing**, **Yae Miko**, **Xianyun**, **Clorinde**, **Dehya**), Continuous Hold-LMB morphs/beams (**Lauma** Spirit Envoy Stag, **Neuvillette** Hydro Pump, **Arlecchino** Wing Glide, Claymore spins), Alternate Sprints & water-walking (**Furina**, **Ayaka**, **Mona**, **Lauma**, **Mualani**, **Mavuika**), mid-air Double Jumps, and Special Passives (**Tartaglia, Skirk, Chevreuse, Escoffier, Citlali, Baizhu**, etc.). Tamed dogs are completely immune to Genshin attacks and reactions.

- **Complete 7-Element Gauge Unit & Nod-Krai Lunar Reaction Engine:**
  - Authentic Gauge Units, decay, ICD, EM scaling, official floating Element icons above entities, and **Player Elemental Applications** (quartered Freeze on players, 0.25s Electro-Charged microstun, Overload Knockback I exempting the causer, Milk cleanses auras, Stamina effects map to Minecraft Hunger).
  - **Amplifying:** Vaporize, Melt.
  - **Transformative & Additive:** Overloaded (breaks ores in AoE), Superconduct, Electro-Charged, Swirl, Shatter, Burning, Quicken → Aggravate / Spread, Crystallize, and **Bloom** (3D physalis-style Dendro Cores with green flash light + Burgeon / Hyperbloom / Nilou Bountiful Cores / Kaveh Rupture / Nefer Seeds of Deceit).
  - **Nod-Krai Lunar Reactions (`gcsim`-verified):**
    - **Lunar-Bloom** (Lauma / Columbina / Nefer): spawns Bloom/Bountiful core + generates **Verdant Dew (`0–3` crescent moons)**; **Lauma A1 (`+15%`)** & **Nahida C2 (`+20%`)** Bloom CRITs stack cleanly (including on Nilou Bountiful Cores!).
    - **Lunar-Charged** (Ineffa / Columbina / Flins): spawns a hovering **Thundercloud** (`5.5s`) firing periodic DEF-ignoring CRIT-capable Electro lightning bolts (boosted by Ineffa's **Birgitta** drone & A1/A4).
    - **Lunar-Crystallize** (Zibai / Columbina / Illuga / Linnea): Geo + Hydro summons **3 glowing Geo Moondrift Statues** in a triangle (`9s`); every 3 triggers unleashes **Moondrift Harmony** (3 simultaneous DEF-ignoring CRIT-capable Geo beams), synergizing with **Zibai's Lunar Phase Shift (`0–100` Radiance bar + `[R]` Spirit Steed's Stride horse charge)** and **Columbina's Gravity Ripple (`0–60` Gravity → Kuuvahki Interference) & Lunar Domain**.
  - **Geo & Overload Ore Breaking:** 1U breaks Stone-Pickaxe-tier ores, 2U breaks Iron-Pickaxe-tier ores (no Silk Touch).

- **Blender 5.2 3D Combat VFX & Clean Default Minecraft Audio:**
  - **48 Blender 5.2 EEVEE + Selective Bloom straight-alpha VFX textures** covering all 8 elemental slash waves, all 7 elemental ground field/burst mandalas, Anemo Traveler's moving 3D Gust Surge Tornado with all 4 infused variants (Cryo, Pyro, Hydro, Electro) & spinning crescent wind-blades, Bennett's doubled-radius red Thumbs-Up burst circle, Escoffier's homing Cryo trace & frost snowflake burst, hexagonal energy shields, piercing spear/arrow beams, shattered-earth claymore fissures, cyclones, vertical lightning strikes, crimson/solar eclipse crests, sweeping crimson Arlecchino left wing, covered stained-glass Nahida Shrine dome canopy, green homing Hyperbloom sprawling-shot traces, plus bespoke Barbara, Nilou, Nahida, Lauma, and Dendro Bloom visuals.
  - Uses crisp **default vanilla Minecraft `SoundEvents`** across all combat, UI, wish, reaction, and world actions (zero custom Genshin audio bloat) and clean vanilla Minecraft character movement poses.

- **Statues of the Seven & World Oculi Progression:**
  - **Oculi** spawn across the world across all 7 Elements (`20` Oculi unlocks that Traveler Element; `40 / 60 / 80 / 100 / 120 / 140` unlock C1–C6!). Craft an **Oculi Compass** (3 uses) with a Compass surrounded by Diamonds to point at the closest Oculus at any distance.
  - Craft an unbreakable **Statue of the Seven** (Nether Star top, Diamond Block center, Stone flanks/base, Diamonds bottom corners): provides out-of-combat stored healing, teleportation (cross-dimension Nether/End at middle levels; deploy & teleport across any/modded dimension at max level), and **automatic KeepInventory on death while inside any Statue's allowed teleport zone** (shown as `✦ Statue Ward (KeepInventory)` on HUD).

- **7 Elemental Shields, Cooking Furnace & Exploration Gacha:**
  - **7 Elemental Shields:** Vanilla Shield = Dendro; craft **Cryo** (Ice), **Pyro** (Blaze Rods), **Hydro** (Water Buckets, buckets returned), **Geo** (Cobblestone), **Electro** (Redstone), and **Anemo** (Feathers) shields; mobs can naturally spawn carrying them too.
  - **Genshin Cooking:** Extra ingredient slots added to the Furnace; learn recipes from chests, exploration, or Butcher/Cook villager trades (learned recipes stop spawning and existing chest/trader scrolls swap to unlearned ones!).
  - **Individual Character & Weapon Banners:** Craft **Intertwined Fates** (5 Diamonds in a `+` cross). Find individual 5★ Character & Weapon Banners (each with randomized 4★ rate-ups; craftable Prototypes excluded from weapon gacha!) with authentic Genshin pity & C6 refunds (5★ C6 dupes grant Nether Stars).
  - **Vanilla-Friendly Progression:**
    - **Gold = Mora** (`1 Gold Nugget = 10,000 Mora`), **Nether Quartz = Hero's Wit** (`20,000` Character EXP), plus **Minecraft XP** levels characters independently (calibrated so vanilla Lv.70 total XP equals Lv.1→90 Genshin EXP without modifying vanilla XP).
    - **Monumental Night Petrified Artifact Trees** (30 glowing guardians with 128-block aggro, opened with **20 Copper Ingots**), **all 55 `gcsim` Artifact Sets** (including Nod-Krai & Hexerei sets with full event-driven 2pc/4pc combat hooks, a scrollable rarity-framed **Artifact Bag Grid** with hover substat inspection, and a **Creative Mode Full 55-Set Artifact Picker**), **60 Weapons** with authentic event-driven `gcsim` R1–R5 passives (TTDS, Widsith, Favonius, Sacrificial, Prototype Amber, Mistsplitter, Staff of Homa, Engulfing Lightning, Redhorn, Freedom-Sworn, etc.), 4-tier Elemental Ascension Gems (Grains/Shards/Stones/Gems + Dust of Azoth conversion), and **Boss Prototype Billets** from the Wither & Ender Dragon.

## Controls
| Input | Action |
|---|---|
| `1`, `2`, `3`, `4` | Switch active Party Character |
| `Left-Click` *(slot 1–4)* | Normal Attack combo |
| `Hold Left-Click` *(0.25s, slot 1–4)* | Charged Attack / Hold-Attack Morph or Beam |
| `Airborne Left-Click` *(slot 1–4)* | Universal **Plunge Attack** (Low/High Plunge, cancels fall damage) |
| `Left Shift` *(default swapped)* | **Directional WASD Genshin Dash** (2 charges + dodge i-frames) → Hold for **Sprint / Alternate Sprint** |
| `Left Ctrl` *(default swapped)* | **Crouch / Sneak** |
| `R` *(rebindable)* | **Elemental Skill** (Tap / Hold / Recast) |
| `G` *(rebindable)* | **Elemental Burst (Ultimate)** |
| `C` | **Character, Party, Presets & Gear Menu** |
| `J` | **Wish / Banner Menu** |
| `B` / `E` | Inventory / Bag |

## Commands
- `/genshin menu` / `/genshin wish` / `/genshin recipes` / `/genshin guide` *(visual 3×3 Crafting Grid & Instructions)* — Open Genshin menus
- `/genshin heal` — Full party heal & revive
- `/genshin domain` — Start a 3-Wave Artifact Domain challenge
- `/maxall` or `/genshin maxall` *(OP)* — Unlock & max ALL 130 characters (Lv.100, C6, 10/10/10 talents, signature Lv.90 R5 weapons, 5★ Lv.20 BiS artifacts, 140 Oculi/element, all banners & recipes)
- `/genshin unlockall` *(OP)* — Unlock roster, banners, and test materials
- `/genshin spawntree` / `/genshin spawnbloom <type|all>` *(OP)* — Spawn a Night Artifact Tree or Bloom cores
- `/genshin givefate <n>` / `/genshin givebanner <id|all>` / `/genshin giverecipe <id|all>` / `/genshin giveshields` / `/genshin givecopper <n>` / `/genshin givequartz <n>` *(OP)* — Sandbox item helpers

## Building & Installing (Minecraft 26.4.1 / Java 25)
1. Install **Fabric Loader `>=0.20.1`** and **Fabric API** for **Minecraft 26.4.1** (Java 25).
2. Build from source (includes full JUnit test suite):
   ```bat
   .\run-gradle.cmd --no-daemon build
   ```
3. Copy `build/libs/genshincraft-0.2.0-26.4.1.jar` into `.minecraft/mods/`, or launch directly via `.\run-gradle.cmd runClient`.
