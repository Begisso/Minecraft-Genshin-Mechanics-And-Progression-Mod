# GenshinCraft — Genshin Impact Mechanics for Minecraft 1.21.1 (Fabric)

A Fabric 1.21.1 mod implementing authentic Genshin Impact combat, elemental reactions, character progression, exploration-driven gacha, and anti-powercreep rebalanced characters — all adapted cleanly to Minecraft's health and damage scale.

## Key Features
- **Permanent 4-Slot Party Hotbar (`1–4`) & Live Skin Swapping:**
  - Slots `1–4` are soulbound party characters that **never drop on death**. Pressing `1–4` switches active characters and **live-swaps your Minecraft skin**!
  - Slots `5–9` remain completely normal Minecraft utility slots (pickaxes, blocks, food, torches).
  - **KO Auto-Swap:** Dropping to 0 HP KO's the active character and swaps automatically to the next alive party member.
- **Complete 7-Element Gauge Unit Reaction Engine:**
  - Pyro, Hydro, Cryo, Electro, Anemo, Geo, Dendro with authentic Gauge Units, decay, 0.8× aura tax, and 2.5s / 3-hit Standard ICD.
  - **Amplifying:** Vaporize (`2.0×`/`1.5×`), Melt (`2.0×`/`1.5×`).
  - **Transformative:** Overloaded, Superconduct (`-40% Phys RES`), Electro-Charged (coexistence + wet chains), Swirl (elemental spread), Shatter, Burning, Bloom (in-world **Dendro Core** entity) → **Burgeon** (Pyro) & **Hyperbloom** (Electro homing strike!).
  - **Additive:** Quicken → Aggravate & Spread.
  - **Utility:** Frozen (movement lock) & Crystallize (pickupable **Elemental Shard** → Shield with 250% matching-element absorption).
  - **Minecraft Environment Synergy:** Rain/Water applies Hydro, Fire/Lava applies Pyro, Powder Snow applies Cryo, innate mob auras (Blaze, Stray, Drowned).
- **Anti-Powercreep Rebalanced Full Roster (ALL 104 Playable Characters across Every Region & Element!):**
  - Includes **all 6 Traveler Elements** + **Mondstadt (19)** + **Liyue (22)** + **Inazuma (17)** + **Sumeru (14)** + **Fontaine (15)** + **Natlan (11)** — every single character has unique Normal/Charged Attacks, **Elemental Skill**, **Elemental Burst (Ultimate)**, **A1 & A4 Ascension Passives**, **C1–C6 Constellations**, and a generated 64×64 Minecraft skin + 32×32 portrait!
  - Standardized role power budgets so 1.0 classics (Diluc, Amber, Kaeya, Lisa, Barbara, Venti, Jean, Qiqi, Keqing, Noelle, Fischl) rival modern icons (Mavuika, Xilonen, Neuvillette, Arlecchino, Furina, Citlali, Chasca, Varesa, Skirk) with zero split-scaling traps and 4★ C6 = 5★ C0 parity.
- **Exploration Regional Chronicle Banners & Faithful Genshin Wishing:**
  - Craft **Intertwined Fates** on a Crafting Table using **5 Diamonds in a `+` cross** (slots 2, 4, 5, 6, 8).
  - Find **8 Regional & Specialty Chronicle Banners** (*Standard*, *Mondstadt*, *Liyue*, *Inazuma*, *Sumeru*, *Fontaine*, *Natlan*, *Epitome Invocation Weapons*) in Minecraft chests, right-click to unlock permanently, and **choose ANY 5★ character (or weapon) from that region** to target with exact Genshin pity (`0.6%` base, Soft Pity 74, Hard Pity 90, 50/50 + Guarantee; `5.1%` 4★, Hard Pity 10; Constellations C0–C6 + C6 Fate refunds!).
- **Minecraft-Native Survival Economy (Gold = Mora, Resin Ore, Night Ley Lines & Petrified Trees):**
  - **Gold = Mora:** `1 Gold Nugget = 10,000 Mora` (`1 Gold Ingot = 90,000 Mora`, `1 Gold Block = 810,000 Mora`, auto-breaking into change!). There are **NO Mora Ley Lines** — mine Gold in Minecraft!
  - **Resin Ore → Resin Grains:** `Resin Ore` & `Deepslate Resin Ore` generate across the Overworld with **Coal Ore rarity**, spread uniformly from world bottom (`-64`) to top (`+320`). Smelt or Blast Resin Ore into **Resin Grains** (`20 Resin Grains` opens a Night Ley Line or Petrified Artifact Tree!).
  - **Nighttime Ley Line Outcrops:** Glowing blue Ley Lines spawn randomly during the night — open with **20 Resin Grains** to fight element-infused waves for **Leveling Materials** (Character EXP, Elemental Gems, Talent Books, Weapon Ore — no Mora!).
  - **Nighttime Petrified Artifact Trees:** Glowing golden starlight trees sprout randomly during the night — open with **20 Resin Grains** to clear guardians and claim **4★–5★ Artifacts + 3★ fodder**!
  - **Mob Artifact Drops, Redstone & Amethyst Artifact EXP:** Regular mobs randomly drop **1★, 2★, 3★, and 4★ Artifacts**. Level artifacts by feeding unwanted artifacts, **Redstone Dust** (250 EXP each), or **Amethyst Shards** (10× pure EXP — 2,500 EXP each!) in `C` → Artifacts with 80% carryover & 2×/5× procs!
  - **Glowstone & Amethyst Weapon EXP + Boss Prototype Billets:** Level weapons with **Glowstone Dust** (`8 Glowstone` = `+5 Lv`) or **Amethyst Shards** (`1 Amethyst` = `+6 Lv`, 10× Glowstone)! Defeating the **Wither** or **Ender Dragon** guarantees a random **Prototype Billet** (`Sword / Claymore / Polearm / Bow / Catalyst`) — right-click a Billet with **50 Iron Blocks + 50 Coal Blocks** to forge a refinable 4★ Prototype Weapon!
  - **Minecraft Monster Materials (No Boss Mats!):** Character Ascensions & Talents use native Minecraft monster drops (**Pyro:** Blaze Powder, **Hydro:** Slimeball, **Cryo:** Bone, **Electro:** Gunpowder, **Anemo:** String, **Geo:** Rotten Flesh, **Dendro:** Spider Eye) — ZERO boss mats required!
  - **Rare Chest Finds:** Intertwined Fates, Prototype Billets, Sealed Weapons (3★–4★ non-banner), and Artifact Reliquaries can also rarely appear in Minecraft chests!

## Controls
| Input | Action |
|---|---|
| `1`, `2`, `3`, `4` | Switch active Party Character (live skin swap!) |
| `Left-Click` *(holding slot 1–4)* | Basic / Normal Attack combo |
| `Hold Left-Click` *(holding slot 1–4)* | Charged / Hold Attack |
| `E` *(holding slot 1–4)* / `R` | Cast **Elemental Skill** |
| `Q` *(holding slot 1–4)* / `G` | Cast **Elemental Burst (Ultimate)** |
| `C` | Open **Character & Party Menu** (Stats, Weapons, Artifacts + Feeding, Talents/A1/A4, Constellations) |
| `J` | Open **Wish Screen** |
| `B` | Open **Minecraft Inventory (Bag)** anytime (or use `E` while holding slots `5–9`) |

## Helpful Commands
- `/genshin menu` / `/genshin wish` — Open menus
- `/genshin heal` — Full party heal & revive
- `/genshin spawnleyline` *(OP)* — Spawn a Night Ley Line Outcrop in front of you
- `/genshin spawntree` *(OP)* — Spawn a glowing Petrified Artifact Tree in front of you
- `/genshin giveresin <1-256>` *(OP)* — Give Resin Grains for testing
- `/genshin domain` — Start a 3-Wave Artifact Domain challenge
- `/genshin givefate <1-180>` *(OP)* — Give Intertwined Fates for testing
- `/genshin givebanner <id|all>` *(OP)* — Give exploration Banner items
- `/genshin unlockall` *(OP)* — Unlock all 104 characters, all 8 regional banners, 42 artifact sets & mats for quick sandbox testing

## Installing into Your Minecraft Launcher
1. Install **Fabric Loader** for **Minecraft 1.21.1** and **Fabric API** (`1.21.1`).
2. Copy `build/libs/genshincraft-0.1.0-mvp.jar` into your `.minecraft/mods/` folder!
3. Or run directly from this workspace: `.\run-gradle.cmd runClient`

## Converting More Character Models into Minecraft Skins
Point the included converter at any Genshin GI-Assets model folder containing `*_Tex_Face_Diffuse.png`, `*_Tex_Hair_Diffuse.png`, and `*_Tex_Body_Diffuse.png`:
```bat
.toolchain\jdk-21.0.13.1+2\bin\java.exe tools\GenshinSkinGenerator.java convert "D:\path\to\CharacterFolder" char_id slim pyro
```
Or batch-convert an entire folder containing all your GI-Assets character folders at once:
```bat
.toolchain\jdk-21.0.13.1+2\bin\java.exe tools\GenshinSkinGenerator.java batch "D:\path\to\AllModelsRoot"
```
It outputs 64×64 Minecraft skins to `src/main/resources/assets/genshincraft/textures/skins/<char_id>.png` and 32×32 HUD portraits to `src/main/resources/assets/genshincraft/textures/portraits/<char_id>.png`!
