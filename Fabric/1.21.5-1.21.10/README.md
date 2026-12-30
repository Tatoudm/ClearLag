# ClearLag

A configurable entity cleanup mod for Fabric 1.21.5 to 1.21.10. ClearLag removes selected ground entities on a timer, warns players before each automatic cleanup, and provides admin controls for forced cleanups.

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

- Minecraft 1.21.5 to 1.21.10, with [Fabric Loader](https://fabricmc.net/use/)
- [Fabric API](https://modrinth.com/mod/fabric-api)
- Java 21

Only the server needs the mod. It also works in single-player and LAN worlds when installed on the client.

## Installation

1. Download `ClearLag-1.1.0-fabric-mc1.21.5-1.21.10.jar` from the GitHub Releases page.
2. Put the JAR and Fabric API in your server's `mods` folder.
3. Start the server once to create `config/clearlag/config.yml`.
4. Edit the config as needed, then run `/clearlagreload`.

## Commands

| Command | Description | Permission |
| --- | --- | --- |
| `/clearlag` or `/clearlag time` | Show the time until the next automatic cleanup. The reply is only sent to the command sender. | Everyone |
| `/clearlag clear [seconds]` | Force a cleanup. The delay defaults to 5 seconds and accepts values from 0 to 3600. A warning is broadcast for delays above 0; `0` runs immediately. | `clearlag.admin` |
| `/clearlag reload` | Reload the configuration. | `clearlag.admin` |
| `/clearlagreload` | Reload the configuration. | `clearlag.admin` |

The `clearlag.admin` permission is granted to operators of level 2 and above by default. It can be changed with a permission mod such as LuckPerms. `/clag` is an alias for `/clearlag`.

## Configuration

The config is created at `config/clearlag/config.yml`. It includes:

- `clear-interval-seconds`: time between automatic cleanups, up to one year. `0` disables them, forced cleanups still work.
- `warnings.seconds-before`: warning times before automatic cleanups; defaults to 60, 30, 10, and 5 seconds.
- `entity-types`: per-type cleanup toggles and an informational annoyance rating from 1 to 5.
- `vehicle-types`: grouped boat and chest-boat variants, plus individual minecart types. Vehicle rules have separate `empty` and `occupied` settings where applicable.
- `protections`: safeguards for named entities, passengers, storage minecarts, vehicle inventories, and recently spawned entities.
- `messages`: customizable chat messages and the `[ClearLag]` prefix.

Dropped items and experience orbs are enabled by default. Other entity and vehicle rules are disabled by default. Storage minecarts and vehicles with non-empty inventories are protected by default.

The format is the same as the Paper plugin's, so an existing `config.yml` can be copied. Unknown entity types and invalid values are reported in the console. If the file is invalid, the previous configuration is kept.

## Build from source

Requires Java 25 to run Gradle and Java 21 to compile, the Gradle wrapper is included. From the project root, run:

```shell
./gradlew build
```

The mod JAR is written to `build/libs/`.

## License

ClearLag is licensed under the [MIT License](LICENSE).
