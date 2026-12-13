# REM PvP

Client-side Fabric utility mod for Minecraft Java **1.21.11**.

## Features

- Sound activity log for footsteps, block-breaking/mining, and minecart sounds, with approximate direction and distance.
- Block-breaking progress events sent to the client.
- Block-particle activity notifications.
- Observable redstone mechanism block updates.
- Nearby counts for ordinary rideable minecarts and armor stands.
- Loaded-terrain marker scoring (an estimate, not proof that a structure is player-made).
- Nearby escape-site suitability suggestion based on existing air space, cover, side protection, and water access.
- Persistent named waypoints.
- Water-bucket inventory reminder.
- Compact HUD. No Player ESP and no automatic tunnel construction.

## Commands

- `/rempvp hud` — toggle the HUD.
- `/rempvp scan` — refresh entity, terrain, and escape-site analysis.
- `/rempvp status` — show current aggregate counts.
- `/remwp add <name>` — save your current coordinates as a named waypoint.
- `/remwp list` — list saved waypoints.
- `/remwp delete <name>` — delete a waypoint.
- `/remwp clear` — delete all saved waypoints.

Waypoints are stored in `.minecraft/config/rempvp-waypoints.txt`.

## Limits

This mod analyzes only client-side data and currently loaded chunks/entities. It cannot inspect unloaded chunks, server-only data, hidden inventories, or events the server does not send to your client. Sound positions are approximate and may not identify the source. Terrain scores can produce false positives. The escape-site feature suggests existing locations; it never mines or places blocks.

## Build

Requires JDK 21 and Gradle 9.9.3 or compatible. Run:

```bash
gradle build
```

The remapped JAR is written to `build/libs/REM-PvP-1.0.0.jar`.


Build validation runs automatically on pushes and pull requests through GitHub Actions.
