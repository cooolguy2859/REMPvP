# REM PvP

Client-side Fabric utility mod for Minecraft Java **1.21.11**.

## Features

- On-screen waypoint direction markers with names and distance; markers are shown for the current dimension.
- Small, separate activity notifications that fade after a few seconds.
- Ally list used to filter likely teammate footsteps.
- Footstep filtering for the local player.
- Nearby entity scanning for minecarts, armor stands, and persistent arrows/tridents.
- Redstone activity alerts from single-block and multi-block update packets.
- Loaded-area scan for dense redstone mechanism clusters, including pistons, tripwire parts, repeaters, comparators, observers, dispensers and droppers.
- Escape-site suggestions based on existing air space, cover, floor, water and lava.
- Water-bucket inventory reminder.

## Commands

- `/rempvp hud` — toggle the HUD and notifications.
- `/rempvp scan` — refresh entity, terrain, and escape-site analysis.
- `/rempvp status` — show nearby entity counts.
- `/remwp add <name>` — save your current coordinates as a named waypoint.
- `/remwp list` — list saved waypoints.
- `/remwp delete <name>` — delete a waypoint.
- `/remwp clear` — delete all waypoints.
- `/remally add <player>` — add a teammate to the ally list.
- `/remally remove <player>` — remove a teammate.
- `/remally list` — show saved allies.
- `/remally clear` — clear the ally list.

Waypoints and allies are stored in `.minecraft/config/rempvp-waypoints.txt` and `.minecraft/config/rempvp-allies.txt`.

## Detection limits

This is a client-side detector. It can only count entities and blocks currently sent to and loaded by your client. It cannot see unloaded chunks or server-only information. Footstep-to-player matching uses nearby visible player positions, so it is approximate when several players stand close together. Redstone cluster alerts are heuristic warnings, not proof that a trap is present; ordinary redstone builds can also trigger them.

## Build

Requires JDK 21 and Gradle 9.9.3 or compatible. Run:

```bash
gradle build
```

The remapped JAR is written to `build/libs/REM-PvP-1.1.1.jar`.


Current version: **1.1.1**. The build workflow uploads the remapped JAR as a downloadable Actions artifact.
