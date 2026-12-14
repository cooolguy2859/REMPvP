# REM PvP

Client-side Fabric utility mod for Minecraft Java **1.21.11**.

## Features

- Small, separate activity notifications.
- Ally list filters likely teammate footsteps, block-breaking sounds, breaking-progress notifications, and nearby block particles.
- Filters the local player's own footsteps.
- Nearby entity scanning for minecarts, armor stands, and persistent arrows/tridents.
- Redstone activity alerts from single-block and multi-block update packets.
- Loaded-area scan for dense redstone mechanism clusters, including pistons, tripwire parts, repeaters, comparators, observers, dispensers and droppers.
- Escape-site suggestions based on existing air space, cover, floor, water and lava.
- Water-bucket inventory reminder.

## Commands

- `/rempvp hud` — toggle the HUD and notifications.
- `/rempvp scan` — refresh entity, terrain, and escape-site analysis.
- `/rempvp status` — show nearby entity counts.
- `/remally add <player>` — add a teammate to the ally list.
- `/remally remove <player>` — remove a teammate.
- `/remally list` — show saved allies.
- `/remally clear` — clear the ally list.

Ally names are stored in `.minecraft/config/rempvp-allies.txt`.

## Detection limits

This is a client-side detector. It can only count entities and blocks currently sent to and loaded by your client. It cannot see unloaded chunks or server-only information. Block-breaking progress packets identify the breaking entity directly. Sound and particle matching uses nearby visible ally positions, so it is approximate when multiple players stand close together. Redstone cluster alerts are heuristic warnings, not proof that a trap is present; ordinary redstone builds can also trigger them.

## Build

Requires JDK 21 and Gradle 9.9.3 or compatible. Run:

```bash
gradle build
```

The remapped JAR is written to `build/libs/REM-PvP-1.2.4.jar`.

Popup notifications show the event label and one of eight compass directions (North, Northeast, East, Southeast, South, Southwest, West, Northwest), without a distance value.
