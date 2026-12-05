# Excalibur

A holy longsword plugin for **Paper 1.21.4+ (tested design; pack format covers 26.x)** with a custom texture and abilities rendered entirely with
custom models (`ItemDisplay` entities) - no particles.

| Input | Ability |
|---|---|
| Right click | **Divine Judgement** - a magic circle blooms, halos rise, a giant Excalibur falls and stabs the ground, a pillar of light erupts. Area damage (20 hearts). |
| Crouch + Right click | **Avalon Sanctuary** - a circle follows you and heals only you. |

## Sword in the Stone
| Command | What it does |
|---|---|
| `/summon excalibur [x y z]` | Places a boulder with Excalibur stuck in it (a few blocks in front of you if no coordinates). Needs `excalibur.admin`. |
| `/excalibur summon [x y z]` | Same thing, works from command blocks too (`~ ~1 ~` is supported). |
| `/excalibur clearstones` | Removes every stone in loaded chunks. |

Right-click the stone (permission `excalibur.pull`, default on) to pull. **Every right-click is one pull with a 50% chance
to work** (`sword-stone.success-chance`). A successful pull lifts the blade one notch higher; it takes
`sword-stone.pulls-needed` (default 4) successful pulls, and the last one rips it free: a magic circle blooms, the sword
comes up out of the stone, turns over, lightning (visual only) and a pillar of light erupt, and the sword flies to the
player and is absorbed. The item is handed over at that moment. A failed pull just budges the blade and nothing is gained
(set `sword-stone.fail-resets-progress: true` to drop it back to the bottom instead). Progress belongs to the stone, is
shared by everyone, and survives restarts. The blade starts buried deep, so a half-pulled sword is never out of the stone.
Pulling never locks your movement or camera, and the result of a pull shows on the very first click. Clicks made while a pull is still animating are ignored. Stones made before this change keep their old position until re-summoned.

**Collect animation:** picking Excalibur up (or `/excalibur give`) plays a circle, rising halos, a light pillar and a
golden sword that rises, spins and plunges into the player. All models, no particles.

Stats match a vanilla netherite sword (+7 damage, -2.4 attack speed).

## Install
1. Download `Excalibur-<version>.jar` and put it in your server's `plugins/` folder, then start the server.
2. Install the resource pack **separately** - the plugin no longer sends or hosts any pack. Use
   `Excalibur-ResourcePack.zip` (or the combined Excalibur + Leviathan pack): drop it in each player's
   `resourcepacks/` folder, or set it in `server.properties` (`resource-pack=` / `resource-pack-sha1=`).
3. `/excalibur` gives you the sword. `/excalibur give <player>` gives it to someone else.

## Build from source
```
mvn package --file plugin/pom.xml     # JDK 21
```
The jar ends up in `plugin/target/`. The resource pack is the `resourcepack/` folder - zip its **contents**
(so `pack.mcmeta` is at the zip root).

## Releasing
Push a tag and GitHub Actions builds and publishes the jar and the pack as separate downloads:
```
git tag v1.0.0
git push origin v1.0.0
```

## Config
All damage, radius, range and cooldown values are in `plugins/Excalibur/config.yml`.

## Credits / art
Sword and effect textures are pixel art made for this project. Make sure you only publish art you have
the right to share.

## Resource pack
The pack lives in `resourcepack/` and is shipped as `dist/Excalibur-ResourcePack.zip`. It is independent of the
plugin: changing it never requires rebuilding the jar. Re-zip its contents (`pack.mcmeta` at the zip root) over the
dist file after editing.

## Regenerating the effect art
`python tools/gen_assets.py` (needs `numpy` + `Pillow`) redraws the five magic circles and the rune halo.
Re-zip the pack afterwards.
