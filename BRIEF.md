# Drop object outlines (RUNELITE-796)

A drop source that is a scene object is outlined **by object id only**. The ids live in the
`drop_objects` table in `quests.json` (source key, `object_ids`, `cite`). A source with no entry is
never outlined, and an object is never matched by its name.

Every id is a constant in `net.runelite.api.gameval.ObjectID` (or `ObjectID1`, which holds the ids
from 32000 up), and the entry's `cite` names that constant. `DropObjectIdsTest` enforces this with
no reflection: it holds a static list of source -> (gameval constant, expected name), referenced
directly so a renamed constant fails to compile. Each source's ids in `quests.json` must equal the
listed constants' values, the cite must name each constant, and each name must share a word with the
source. That test would have caught the wrong id once given to Marlo's crate (24940 is
`VAT_AXEMANS_FOLLY_MATURE`, a fermenting vat).

## Object sources left without an id

These have no outline. Each one is here on purpose; none is silently dropped.

| Source | Reason |
|---|---|
| Limestone rock, Wheat, Shelves (Sorceress's house), Chest (Dorgesh-Kaan Average)#Normal | Not the leading drop of the item that lists them (a shop or another source comes first), so `DropTargets` never targets them and an id would be dead data. The gameval constants (`LIMESTONE_ROCK1..3`, `WHEAT`, `SORCERESS_SHELVES`, `DORGESH_AVERAGE_CHEST_CLOSED`) are known if that changes. |
| Marlo's crate | No gameval object found; needs an in-game id via dev tools (right-click the crate, read the id from the RuneLite developer tools). The old id 24940 was a fermenting vat (`VAT_AXEMANS_FOLLY_MATURE`) and is removed. |
| Lost camphor crate, Lost wooden crate | Re-checked 12/12: the only constants containing CAMPHOR are camphor trees, camphor pyres and sailing boat parts, and the only "lost ... crate" is `LOST_TRIBE_CRATE` (the Lost Tribe quest crate, a different object). `CRATE_WOODEN01_REINFORCED01_*` are unrelated decor. |
| Chest (Dorgesh-Kaan Average)#Oldak's chests | Not the average chest. `DORGESH_OLDAK_*` constants are lab equipment, not chests. |
| Monumental chest | Re-checked 12/12: no constant contains MONUMENTAL. The MONUMENT constants are `AKD_SHAYZIEN_MONUMENT*`, `LASSAR_THRONE01_MONUMENT*`, `AUBURN_MONUMENT` and `TT_HUNTING_MONUMENT*`, none a chest. |
| Grand Gold Chest#Room 7, Sarcophagus (Pyramid Plunder)#Room 7 | Re-checked 12/12: no constant mentions Pyramid Plunder. The SARCOPH constants are Desert Treasure, Barrows, Nightmare, ToA and similar sarcophagi, and which of them is the Pyramid Plunder one cannot be told from the name. |
| Tool store 1 | Re-checked 12/12: no constant contains TOOLSTORE or TOOL_STORE. |
| Rubble (In Aid of the Myreque) | `RUBBLE_*` constants are generic scenery used all over the world. Outlining them would repeat this bug. |
| Reward casket (beginner) | A clue reward casket is an inventory item, not a scene object. |
| Soft clay pack | An inventory item, not a scene object. |
| Chewed bones | An inventory item dropped on the floor, not a scene object. |
| Bowl of fish | An inventory item, not a scene object. |
| Fruit Stall | A thieving stall. `HOS_FRUIT_STALL*` is the Hosidius stall, and the source does not say which stall this is. |
| Rune Essence (rock) | Re-checked 12/12: constants containing ESSENCE and ROCK are `BIG_ESSENCE_ROCK` (16687, a different rock) and `ANCIENT_ESSENCE_ROCK_*` (the ancient essence mine). None is the Rune Essence mine rock, which no constant names. |
| Volcanic sulphur (rock) | Two candidate families (`SULPHUR_ROCK_01..03` and `BRIMSTONE_SULPHUR_*`) and no way to tell which is the rock this item comes from. |
| Sorceress's Garden/Spring, Sorceress's Garden/Winter | The garden as a whole, not one object. |

Sources that gained ids in this change: Blurite rocks, Clay rocks, Soft clay rocks (more ids),
Rewards Chest (Fortis Colosseum) waves 5 and 6, and, from the 12/12 re-check:

| Source | Constant | Basis |
|---|---|---|
| Chest (alchemist's signet) | `ObjectID1.ALCHEMIST_SIGNET_CHEST` (56437) | Name match. `_OPEN` is excluded. |
| Chest (Ancient Vault)#Ice quartz | `ObjectID1.DT2_VAULT_QUARTZ_CHEST_MULTI` (49557), `_MULTI_NOOP`, `_MULTI_OP` | Name match (quartz chest in the DT2 vault). `_OPEN` is excluded. |
| Zombie Pirate's Locker | `ObjectID1.WILDY_PIRATE_BOAT_LOCKER` (53222) | The only pirate locker constant; `_OPEN` is excluded. Not confirmed in-client. |
| Vine (McGrubor's Wood) | `ObjectID.RED_WORM_VINE` (58) | Name match, and the id sits beside the `MCGRUBOR*` ids (51 to 53). Not confirmed in-client. |
