# Structra

Time-based schematic loader and saver for Paper: blocks are pasted and saved in batches spread over ticks.

[![modrinth](https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/compact/available/modrinth_vector.svg)](https://modrinth.com/plugin/structra)
[![discord](https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/compact/social/discord-plural_vector.svg)](https://discord.gg/dN6RUzZGgJ)

> [!NOTE]
> Structra is not a WorldEdit addon. It uses a standalone, time-based block queue that spreads the work over ticks to prevent server lag. Structure files are written asynchronously.

### Commands

| Command | Description |
| :--- | :--- |
| `/structra tool` | Wand item for pos1 (L-click) and pos2 (R-click) |
| `/structra pos1 [x y z world]` | Sets selection position 1 |
| `/structra pos2 [x y z world]` | Sets selection position 2 |
| `/structra write <name> [x y z world] [flags]` | Saves the selected region |
| `/structra paste <name> [x y z world] [flags]` | Pastes the structure |
| `/structra pasteHistory <name> [flags]` | Undoes a paste or clear by pasting its history |
| `/structra clear [flags]` | Clears the selected region to air |
| `/structra delete <name>` | Deletes saved structure |
| `/structra terminate [id\|all]` | Lists running writes, pastes, undos and clears, or stops them |

`x y z world` is the origin: players can leave it out to use their own position, the console has to give it.

Flags can go anywhere after the name (`clear` takes only flags):

| Flag | Commands | Description |
| :--- | :--- | :--- |
| `--batchSize <n>` (`-b`) | write, paste, pasteHistory, clear | Blocks processed per period (every second); default 500 |
| `--rotate <90\|180\|270>` (`-r`) | paste | Rotates the structure clockwise |
| `--skipHistory` | paste, clear | Saves no history, so the paste or clear cannot be undone |
| `--skipDecorations` | write, paste, clear | Leaves out armor stands, item frames, paintings, displays, boats, minecarts, leash knots, interactions and end crystals |
| `--skipEntities` | write, paste, clear | Leaves out all other entities (mobs, animals, ...) |

### Stopping a task (`terminate`)

`/structra terminate` lists the running tasks with their id, progress and owner; `/structra terminate <id>` or
`all` stops them at once:

- a stopped write saves no file,
- a stopped paste or undo leaves the blocks and entities it already placed and still completes its history, so it can
  be undone (again) with `pasteHistory`. A paste stopped while it is still saving its history pastes nothing.
- a stopped clear leaves what it already cleared and can be undone the same way; stopped while saving its history,
  it clears nothing.

A task can't be stopped while it is saving its file. Players need `structra.terminate` to stop their own tasks and
`structra.terminate.others` to see and stop everyone's.

### Clear (`clear`)

`/structra clear` turns the selected region into air in batches, like a paste. Entities in the region are removed
together with the block they are in, except players, dropped items and experience orbs; `--skipDecorations` and
`--skipEntities` keep those kinds. The region's history is saved first, so `pasteHistory` brings back the blocks and
the removed entities.

### Undo (`pasteHistory`)

Every paste first saves the area to a history file. Pasting that history back:

- removes the entities the paste spawned,
- restores the blocks,
- removes pasted entities that were in unloaded chunks once their chunk loads,
- brings back the entities that were in the area before the paste and no longer exist (for example an item frame
  whose wall the paste replaced). Entities that are still alive are left where they are.

Known limitations:

- A restored entity gets a new UUID, so anything tied to the old one (leashes, passengers, other plugins' data) does
  not follow it.
- What a destroyed entity dropped stays on the ground: undoing a paste that broke an item frame or suffocated a mob
  leaves its dropped items next to the restored entity.

### Media
<p align="center">
  <img src="https://i.imgur.com/dXgtOyu.png" width="48%" />
  <img src="https://i.imgur.com/rhnjH0B.png" width="48%" />
  <img src="https://i.imgur.com/veMBV2e.png" width="48%" />
  <img src="https://i.imgur.com/JhknzdU.png" width="48%" />
</p>

### License
[GPL-3.0](LICENSE)