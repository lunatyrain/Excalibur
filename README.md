# Excalibur

A holy longsword plugin for **Paper 1.21.4+ (tested design; pack format covers 26.x)** with a custom texture and abilities rendered entirely with
custom models (`ItemDisplay` entities) - no particles.

| Input | Ability |
|---|---|
| Right click | **Divine Judgement** - a magic circle blooms, halos rise, a giant Excalibur falls and stabs the ground, a pillar of light erupts. Area damage, bonus vs undead. |
| Shift + Right click | **Avalon Sanctuary** - a circle follows you, healing players and burning undead. |

## Install
1. Download `Excalibur-<version>.jar` and `Excalibur-ResourcePack.zip` from the [latest release](../../releases/latest).
2. Put the jar in your server's `plugins/` folder and start the server once.
3. In `plugins/Excalibur/config.yml` set:
   ```yaml
   resource-pack:
     url: "https://github.com/lunatyrain/Excalibur/releases/latest/download/Excalibur-ResourcePack.zip"
     sha1: "1ee591a0a37c255fbbc3bf84997f5254e0f1929d"
   ```
   (or install the pack through `server.properties`), then `/excalibur reload`.
4. `/excalibur` gives you the sword. `/excalibur give <player>` gives it to someone else.

## Build from source
```
mvn package --file plugin/pom.xml     # JDK 21
```
The jar ends up in `plugin/target/`. The resource pack is the `resourcepack/` folder - zip its **contents**
(so `pack.mcmeta` is at the zip root).

## Releasing
Push a tag and GitHub Actions builds and publishes everything:
```
git tag v1.0.0
git push origin v1.0.0
```

## Config
All damage, radius, range and cooldown values are in `plugins/Excalibur/config.yml`.

## Credits / art
Sword and effect textures are pixel art made for this project. Make sure you only publish art you have
the right to share.

## Updating the resource pack
`dist/Excalibur-ResourcePack.zip` is committed so its SHA-1 stays fixed. If you change anything in `resourcepack/`:
re-zip its contents (`pack.mcmeta` at the zip root) over `dist/Excalibur-ResourcePack.zip`, run `sha1sum` on it,
and update `sha1` in `config.yml`.

## Regenerating the effect art
`python tools/gen_assets.py` (needs `numpy` + `Pillow`) redraws the five magic circles and the rune halo.
Re-zip the pack and update the SHA-1 afterwards, as described above.
