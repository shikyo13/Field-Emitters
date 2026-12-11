# Energy and configuration

## Energy

Every emitter and rail accepts Forge Energy on any side from cables, generators and energy cells made by other mods. Connected emitters pool their stored energy and draw it together, so one input can power a whole perimeter or rail chain.

| Setting | Default | Meaning |
| --- | --- | --- |
| `energyPerCellTick` | 2 | FE consumed per projected field block each tick while a field runs. |
| `emitterCapacity` | 100000 | FE stored by each emitter and rail. |
| `emitterTransferRate` | 10000 | Maximum FE per tick accepted from cables and generators. |

A link between two posts costs (distance − 1) × 5 × `energyPerCellTick` FE/t. A twenty-block side costs 190 FE/t and a 20 by 16 rectangle costs 680 FE/t with default settings. A rail span costs (distance + 1) × `energyPerCellTick` FE/t per strip.

A field starts when the pool holds enough energy for one tick and stops when it runs dry. The Overview tab shows stored energy, demand and whether the field is running.

## Files

Start the game or server once to generate the configuration files, then close it before editing.

| File | Controls |
| --- | --- |
| `<world>/serverconfig/fieldemitters-server.toml` | Energy cost, capacity, transfer rate and maximum connection distance. |
| `config/fieldemitters-client.toml` | Field render distance and direction guides. |

In multiplayer the server's settings apply to everyone.

## Free operation

Fields require FE. Set `energyPerCellTick = 0` for free operation. Redstone only controls operation.

## Field distances

Set `fields.maxConnectionDistance` in the server configuration to change the maximum spacing between emitter posts and between opposing rails. The default is 20 blocks; values from 2 to 128 are accepted. This is the distance between the emitter blocks, not the number of empty blocks between them. Longer fields use more energy at the configured per-block rate.

Set `fieldRenderDistance` in the client configuration to change how far away fields are drawn. The default is 128 blocks; values from 32 to 512 are accepted. Distance is measured from the field bounds so approaching the far end of a long field does not hide it merely because its owning emitter is farther away. This is a visual setting and does not change collision, filters or power consumption.

Fields need loaded chunks. These settings do not load chunks or extend Minecraft’s chunk render distance. Dome and sphere radius remains a separate setting in the tuner.
