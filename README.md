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
| `/structra write <name> [batchSize] [x y z world] [flags]` | Saves the selected region |
| `/structra paste <name> [batchSize] [x y z world] [flags]` | Pastes the structure |
| `/structra pasteHistory <name> [batchSize]` | Undoes a paste by pasting its history |
| `/structra delete <name>` | Deletes saved structure |

$\color{lightgreen}{\textsf{ batchSize (optional): Number of blocks processed per period (default: 50). }}$

Flags can go anywhere after the name:

| Flag | Commands | Description |
| :--- | :--- | :--- |
| `--rotate <90\|180\|270>` (`-r`) | paste | Rotates the structure clockwise |
| `--skipHistory` | paste | Saves no history, so the paste cannot be undone |
| `--skipDecorations` | write, paste | Leaves out armor stands, item frames, paintings, displays, boats, minecarts, leash knots, interactions and end crystals |
| `--skipEntities` | write, paste | Leaves out all other entities (mobs, animals, ...) |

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