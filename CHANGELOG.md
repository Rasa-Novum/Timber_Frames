# Timber Frames 3.1.0 Changelog:

### Features & Compatibility:
- Added native recipe viewer integrations for **JEI**, **EMI**, and **REI** across Fabric, Forge, and NeoForge.
- Replaced Runeweaver with internal recipe generation directly inside `RecipeManager`, eliminating server-thread stalls and multiplayer join conflicts with mods like Surveyor / Antique Atlas, Take A Seat, and Recipe Item Sync (#15).
- Updated bundled Rosetta Library to `0.2.2` and improved cross-version compatibility alongside `Via Romana 3.0.0`.
- Expanded dynamic wood variant detection to include `#minecraft:logs` and improved group matching, naming profiles, and sprite fallback across modded wood sets.
- Added opt-in variant and client sprite diagnostics via `-Dtimber_frames.debug=true` / `TIMBER_FRAMES_DEBUG=1`.

### Fixes:
- Fixed Fabric model-bake `NullPointerException` conflicts with dynamic third-party baked models by switching timber sprite lookup to lazy on-demand caching.
- Fixed crashes when loading malformed third-party tag JSON files (in mods like Sable: Physics Compat) by skipping invalid tags gracefully (#17).
- Fixed missing `minecraft:mineable/axe` tag on `1.21.1` Fabric and NeoForge.
- Fixed block entity sync/render refresh when updating timber frame variants.
- Improved sprite resolution on Forge, NeoForge, and Fabric to prefer each block's baked particle sprite before falling back to direct atlas lookup.
- Consolidated shared datapack groups and localization files across versions and loosened minimum loader/API metadata requirements for broader modpack compatibility.
