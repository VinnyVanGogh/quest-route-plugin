# Drop object outlines (RUNELITE-796)

A drop source that is a scene object is outlined **by object id only**. The ids live in the
`drop_objects` table in `quests.json` (source key, `object_ids`, `cite`). A source with no entry is
never outlined, and an object is never matched by its name.

Every id is a constant in `net.runelite.api.gameval.ObjectID` (or `ObjectID1`, which holds the ids
from 32000 up), and the entry's `cite` names that constant. `DropObjectIdsTest` enforces this: each
id must resolve to a gameval constant, the cite must name it, and its name must share a word with the
source. That test would have caught the wrong id once given to Marlo's crate (24940 is
`VAT_AXEMANS_FOLLY_MATURE`, a fermenting vat).

## Object sources left without an id

These have no outline. Each one is here on purpose; none is silently dropped.

| Source | Reason |
|---|---|
| Limestone rock, Wheat, Shelves (Sorceress's house), Chest (Dorgesh-Kaan Average)#Normal | Not the leading drop of the item that lists them (a shop or another source comes first), so `DropTargets` never targets them and an id would be dead data. The gameval constants (`LIMESTONE_ROCK1..3`, `WHEAT`, `SORCERESS_SHELVES`, `DORGESH_AVERAGE_CHEST_CLOSED`) are known if that changes. |
| Marlo's crate | The old id 24940 was a fermenting vat and is removed. No `ObjectID` constant names Marlo or a steel-bar crate, so the real crate is unknown. Needs an in-client look (right-click it, read the id from the RuneLite developer tools). |
| Lost camphor crate, Lost wooden crate | Random 1/8 loot from a crate with no `ObjectID` constant of that name (`CRATE_WOODEN01_REINFORCED01_*` are unrelated decor). |
| Chest (alchemist's signet) | No matching constant. |
| Chest (Ancient Vault)#Ice quartz | No matching constant. |
| Chest (Dorgesh-Kaan Average)#Oldak's chests | Not the average chest. `DORGESH_OLDAK_*` constants are lab equipment, not chests. |
| Monumental chest | No matching constant. |
| Grand Gold Chest#Room 7, Sarcophagus (Pyramid Plunder)#Room 7 | Pyramid Plunder objects have no constant that names them. |
| Tool store 1 | The name is shared by many tool stores. No constant names this one. |
| Zombie Pirate's Locker | No matching constant. |
| Rubble (In Aid of the Myreque) | `RUBBLE_*` constants are generic scenery used all over the world. Outlining them would repeat this bug. |
| Reward casket (beginner) | A clue reward casket is an inventory item, not a scene object. |
| Soft clay pack | An inventory item, not a scene object. |
| Chewed bones | An inventory item dropped on the floor, not a scene object. |
| Bowl of fish | An inventory item, not a scene object. |
| Fruit Stall | A thieving stall. `HOS_FRUIT_STALL*` is the Hosidius stall, and the source does not say which stall this is. |
| Vine (McGrubor's Wood) | No matching constant (`MCGRUBOR*` are the fence and gates). |
| Rune Essence (rock) | No matching constant found. |
| Volcanic sulphur (rock) | Two candidate families (`SULPHUR_ROCK_01..03` and `BRIMSTONE_SULPHUR_*`) and no way to tell which is the rock this item comes from. |
| Sorceress's Garden/Spring, Sorceress's Garden/Winter | The garden as a whole, not one object. |

Sources that gained ids in this change: Blurite rocks, Clay rocks, Soft clay rocks (more ids), and
Rewards Chest (Fortis Colosseum) waves 5 and 6.
