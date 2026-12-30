# ClearLag

A configurable entity cleanup plugin for Bukkit (CraftBukkit) 1.21.5 to 26.2. ClearLag removes selected ground entities on a timer, warns players before each automatic cleanup, and provides admin controls for forced cleanups.

## Features

- Automatically clears configured entities at a set interval.
- Configures entity types individually and groups concrete boat variants.
- Separates empty and occupied boat rules, and minecart rules by type.
- Protects named entities, passengers, and non-empty vehicle inventories by default.
- Announces automatic cleanup warnings in chat.
- Lets players check the time remaining until the next automatic cleanup.
- Lets admins force a cleanup with a configurable countdown.
- Reloads the configuration with `/clearlagreload` or `/clearlag reload`.

## Requirements

- Bukkit (CraftBukkit) 1.21.5, 1.21.6, 1.21.7, 1.21.8, 1.21.9, 1.21.10, 1.21.11, 26.1, 26.1.1, 26.1.2 or 26.2
- Java 21, or Java 25 for 26.x servers

## Installation

1. Download `ClearLag-1.1.0-bukkit-mc1.21.5-26.2.jar` from the GitHub Releases page.
2. Put the JAR in your server's `plugins` folder.
3. Start the server once to create `plugins/ClearLag/config.yml`.
4. Edit the config as needed, then run `/clearlagreload`.

## Commands

| Command | Description | Permission |
| --- | --- | --- |
| `/clearlag` or `/clearlag time` | Show the time until the next automatic cleanup. The reply is only sent to the command sender. | Everyone |
| `/clearlag clear [seconds]` | Force a cleanup. The delay defaults to 5 seconds and accepts values from 0 to 3600. A warning is broadcast for delays above 0; `0` runs immediately. | `clearlag.admin` |
| `/clearlag reload` | Reload the plugin configuration. | `clearlag.admin` |
| `/clearlagreload` | Reload the plugin configuration. | `clearlag.admin` |

The `clearlag.admin` permission is granted to operators by default. `/clag` is an alias for `/clearlag`.

## Configuration

The config is created at `plugins/ClearLag/config.yml`. It includes:

- `clear-interval-seconds`: time between automatic cleanups.
- `warnings.seconds-before`: warning times before automatic cleanups; defaults to 60, 30, 10, and 5 seconds.
- `entity-types`: per-type cleanup toggles and an informational annoyance rating from 1 to 5.
- `vehicle-types`: grouped boat and chest-boat variants, plus individual minecart types. Vehicle rules have separate `empty` and `occupied` settings where applicable.
- `protections`: safeguards for named entities, passengers, storage minecarts, vehicle inventories, and recently spawned entities.
- `messages`: customizable chat messages and the `[ClearLag]` prefix.

Dropped items and experience orbs are enabled by default. Other entity and vehicle rules are disabled by default. Storage minecarts and vehicles with non-empty inventories are protected by default.

## Build from source

Requires Java 21 and Gradle. From the project root, run:

```shell
gradle build
```

The plugin JAR is written to `build/libs/`.

## License

ClearLag is licensed under the [MIT License](LICENSE).
