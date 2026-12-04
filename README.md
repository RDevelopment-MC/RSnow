# RSnow

Realistic, fully configurable snowfall for Paper servers. No resource pack and no client mod needed.

## Features

- Five snowfall types from flurry to blizzard, with smooth fade in and out. Add your own.
- Weather modes: own cycle, follow vanilla rain, always snowing, or manual.
- Changing wind with gusts, wind shadow and snow drifts next to walls.
- It never snows under a roof.
- Layered snow build up, freezing water, powder snow in cauldrons.
- Melting that restores the original blocks, remembered across restarts.
- Footprints, deep snow slowness, freezing, visible breath and wind sounds.
- In game settings menu, English and Hungarian messages.

## Requirements

Paper (or a fork) 1.21.4 or newer, Java 21 or newer.

## Commands

| Command                                 | Description                  | Permission     |
|-----------------------------------------|------------------------------|----------------|
| `/rsnow start [type] [seconds] [world]` | Start a snowfall             | `rsnow.admin`  |
| `/rsnow stop [world]`                   | Stop the snow                | `rsnow.admin`  |
| `/rsnow info [world]`                   | Current weather              | `rsnow.admin`  |
| `/rsnow melt`                           | Restore every loaded block   | `rsnow.admin`  |
| `/rsnow menu`                           | Settings menu                | `rsnow.admin`  |
| `/rsnow set [key] [value]`              | Change a setting             | `rsnow.admin`  |
| `/rsnow reload`                         | Reload the files             | `rsnow.admin`  |
| `/rsnow version`                        | Check for updates            | `rsnow.admin`  |
| `/rsnow toggle`                         | Hide or show your snowflakes | `rsnow.toggle` |

Alias: `/snow`. Players with `rsnow.bypass.cold` never freeze.

## Good to know

- Only snow and ice placed by the plugin melts. Run `/rsnow melt` before removing the plugin.
- Breaking snow that covers a plant also removes the plant.
- Anonymous statistics (bStats) and the update checker can be turned off in `config.yml`.

## Building

```bash
./gradlew build
```

## License

[MIT](LICENSE)
