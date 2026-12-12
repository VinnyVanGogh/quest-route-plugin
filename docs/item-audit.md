# Quest Item Audit (`quests.json`)

Offline audit of every distinct item name in `src/main/resources/com/vinnyvangogh/questroute/quests.json` against RuneLite `1.13.10` (`net.runelite.api.gameval.ItemID`) and exact OSRS in-game item names (`ItemComposition.getName()`).

## Summary

| Metric | Before | After |
|---|---:|---:|
| Quests | 218 | 218 |
| Total item entries | 1,306 | 1,318 |
| Distinct original item names audited | 640 | 640 (100% accounted for) |
| `unresolved: true` entries | 259 (247 distinct) | **0** |
| Non-grouped, non-optional entries with `item_id <= 0` | 1 (`Seeds`) | **0** |
| Invalid `item_id` values (including group alternatives) | 9 (`Fire of Eternal Light`, id `0`) | **0** |
| Resolved direct item entries (`item_id > 0`) | 980 | 1,137 |
| Structured category groups (`group_name` + `alternatives`) | 66 | 110 |
| Broad non-item/free-choice requirements (`optional: true`) | 0 | 71 |
| Voice word list (`voice/lines.tsv`) | 1,079 rows | 1,209 rows (+136 newly resolved item rows, -6 removed; 136 new `.wav` clips listed in `VoiceLinesCoverageTest.PENDING_CLIPS` for offline `tools/voice/generate_voice.py` rendering) |
| Main source token count (`tools/tokcount.py`, Hub cap 200,000) | 191,327 | 191,327 (no Java changes) |

## Code Map: Item Resolution & `?` Rendering

How an item entry in `quests.json` becomes an `itemId` and where `?` is drawn:

1. **Bundle loading** — `QuestGraph.java`
   - `QuestGraph.load` (`L963`) / `QuestGraph.parse` (`L1000`) deserializes `quests.json` via Gson.
   - `QuestGraph.Item` (`L655-L732`) maps `name` (`L658`), `item_id` (`L661`), `quantity` (`L664`), `unresolved` (`L667`), `optional` (`L670`), `obtainable` (`L673`), `notes` (`L685`), `group_name` (`L688`), and `alternatives` (`L691`); `grouped()` (`L708`) returns true when `group_name` is non-empty and `alternatives` is non-empty.
   - `QuestGraph.itemNamed` (`L860-L891`) resolves an item name to its entry and explicitly skips `unresolved` and `grouped` items.
2. **Bank / inventory / equipment matching** — `OwnedItems.java`
   - `totalByName` (`L254-L277`) and `stacksOf` (`L293-L323`) key held counts by lowercased `ItemComposition.getName()`. Therefore `quests.json` `name` must match the exact OSRS in-game item name (e.g. `"Trout"`, not `"unnoted cooked trout"`).
3. **Quest item evaluation & aggregation** — `QuestItems.java`
   - `processItem` (`L659-L698`) builds each `QuestItems.Line` carrying `item.itemId()` and `item.unresolved()`.
   - `QuestNeeds.have()` (`L70-L79`), `needed()` (`L90-L101`), and `unresolvedCount()` (`L104-L115`) partition lines per quest.
   - `totalsOf` (`L862-L878`) skips `line.optional() || line.unresolved()`, so unresolved items never enter `totals()`, `NeededItemsOverlay`, `BankNeedsOverlay`, `GrandExchangeShoppingList`, `ShopItemOverlay`, or `GroundItemOverlay`.
4. **Where `?` is drawn** — `NextQuestOverlay.java`
   - `addQuestItems` (`L200-L214`) draws every `line.unresolved()` row via `OverlayRow.item(0, line.name(), "?", false, OverlayTheme.MUTED, OverlayTheme.WARN)`.
   - `L230-L234` appends the legend `"? = Quest Route could not match this to an item, so it cannot check your bank for it."` whenever `needs.unresolvedCount() > 0`.
5. **Downstream consumers**
   - `QuestRoutePanel.java` (`L2570-L2604`) renders per-quest `shownLines`; `L2776-L2783` gates Grand Exchange search on `itemId > 0`.
   - `GrandExchangeShoppingList.java` (`L54-L108`) and `QuestRoutePlugin.java` (`tradeability`, `L2482-L2512`) treat `itemId <= 0` as `Availability.GENERIC` (`"check wiki"` in `GrandExchangeOverlay`).
   - `OverlayIcons.java` (`L74-L101`) fetches sprites strictly by `itemId` (`itemId <= 0` draws no sprite).
   - `ItemSplit.java` (`L119`) and `ShoppingRunNeeds.java` (`L96`) skip `item.optional() || item.unresolved() || item.grouped() || item.name().isEmpty()`.

---

## 1. Originally Unresolved / Zero-ID Entries (248 Distinct Names, 260 Occurrences)

Every entry that previously had `unresolved: true` (259 occurrences, 247 distinct names) or `item_id: 0` with `unresolved: false` (1 occurrence: `Seeds` in Barbarian Training):

| Quest(s) | Original Name | Verdict | Fix / Decision |
|---|---|---|---|
| Demon Slayer | `A water container, such as a bucket of water` | Finite category | Grouped as `Water container` (`Bucket of water` `1929`, `Jug of water` `1937`, `Bowl of water` `1921`) |
| Shield of Arrav | `Black Arm Gang: 2 Phoenix crossbows` | Real item (branch-optional) | `Phoenix crossbow` (`767`), `quantity: 2`, `optional: true`, `obtainable: true` |
| Shield of Arrav | `Phoenix Gang: 20 coins` | Real item (branch-optional) | `Coins` (`995`), `quantity: 20`, `optional: true` |
| Sheep Shearer | `Shears if obtaining wool to spin into balls of wool` | Real item (optional) | `Shears` (`1735`), `optional: true`, `obtainable: true` |
| Goblin Diplomacy | `Offer 20 coins to Wyson the gardener and he will give you two woad leaves` | Wiki tip (duplicate) | Dropped (`Coins` & `Woad leaf` already covered) |
| Dragon Slayer I | `Free-to-play: Buy from Sawmill operator at the sawmill or pick up the spawns in the Graveyard of Shadows, level 19 Wilderness` | Wiki tip (sub-bullet of `Plank`) | Dropped |
| Dragon Slayer I | `Magic/ranged weapon as well as a law rune and air rune or 10,000 coins` | Broad alternative choice | Marked `optional: true` (`Magic/ranged weapon + Telekinetic Grab runes, or 10,000 coins`) |
| Dragon Slayer I | `Member: Plank#Spawns or buy them at the sawmill` | Wiki tip (sub-bullet of `Plank`) | Dropped |
| Heroes' Quest | `Harralander potion` | Real item (truncated name) | `Harralander potion (unf)` (`97`) |
| Heroes' Quest; Spirits of the Elid | `Some form of Ranged or Magic attack method` | Broad combat category | Marked `optional: true` (`Ranged or Magic attack method`) |
| Family Crest | `Any poison cure` | Finite category | Grouped as `Poison cure` (`Antipoison(1)-(4)`, `Superantipoison(1)-(4)`) |
| Family Crest | `Means to cast all 4 Blast spells` | Broad spell requirement | Marked `optional: true` |
| Temple of Ikov | `Any bow capable of firing ice arrows or any Ranged#Weapons` | Finite category | Grouped as `Bow` (`Yew shortbow` `857`, `Yew longbow` `855`, `Magic shortbow` `861`, `Magic longbow` `859`) |
| Temple of Ikov | `Other forms of weight-reducing clothing such as the graceful outfit` | Broad gear category | Marked `optional: true` (`Weight-reducing clothing (e.g. Graceful outfit)`) |
| Tree Gnome Village; Lunar Diplomacy; Making Friends with My Arm; The Fremennik Exiles; In Search of Knowledge | `Combat equipment` | Broad combat category | Marked `optional: true` |
| Tree Gnome Village | `Food` | Broad consumable category | Marked `optional: true` |
| Plague City | `Picture of Elena` | Real item (colloquial name) | `Picture` (`1510`), `obtainable: true` |
| Underground Pass | `Bow` | Finite category | Grouped as `Bow` (`Shortbow`..`Magic shortbow`) |
| Underground Pass | `arrows` (qty 5) | Finite category | Grouped as `Arrows` (`Bronze arrow`..`Rune arrow`), `quantity: 5` |
| The Tourist Trap | `Desert shirt, Desert robe, and Desert boots` | Multi-item line | Split into `Desert shirt` (`1833`), `Desert robe` (`1835`), `Desert boots` (`1837`) |
| The Tourist Trap | `Ten feathers` | Real item with written count | `Feather` (`314`), `quantity: 10` |
| Watchtower | `Guam leaf and vial of water if making your own potion` | Wiki sub-bullet of `Guam potion (unf)` | Merged into `Guam potion (unf)` notes and dropped |
| Legends' Quest | `Unpowered orb and runes to cast any Charge Orb once` | Multi-item line | Split into `Unpowered orb` (`567`) and `Cosmic rune` (`564`, `quantity: 3`) with elemental rune note |
| Death Plateau | `unnoted cooked trout` (qty 10) | Real item with wiki prefix | `Trout` (`333`), `quantity: 10`, note `"must be unnoted"` |
| Big Chompy Bird Hunting | `Bringing 50 to buy 25 feathers from Fycie also works` | Wiki tip (sub-bullet of `Feather`) | Dropped |
| Nature Spirit | `empty inventory spaces` (qty 6) | Non-item (inventory slots) | Dropped |
| Regicide | `Bow and some arrows` | Multi-category line | Split into grouped `Bow` and grouped `Arrows` |
| Regicide | `Gloves, the list on Quicklime shows all gloves that work` | Finite category | Grouped as `Gloves` (12 valid glove alternatives) |
| Regicide | `coal in the bank` (qty 5) | Real item with prose suffix | `Coal` (`453`), `quantity: 5`, note `"in the bank"` |
| Tai Bwo Wannai Trio | `Agility potion` | Real item (missing dose) | `Agility potion(4)` (`3032`) |
| Tai Bwo Wannai Trio | `Iron spear, Steel spear, Mithril spear, Adamant spear, Rune spear or Dragon spear which will be consumed during the quest` | Finite category | Grouped as `Spear` (`Iron spear` `1239`..`Dragon spear` `1249`) |
| Tai Bwo Wannai Trio | `Logs to quickly make Poison karambwan at fishing site and to cook Pasty jogre bones later in the quest` (qty 2) | Real item with prose | `Logs` (`1511`), `quantity: 2` |
| Tai Bwo Wannai Trio | `Ranged equipment, Magic equipment, or a halberd to kill a monkey for a monkey corpse` | Broad combat category | Marked `optional: true` (`Ranged, Magic, or halberd weapon`) |
| Shades of Mort'ton; Grim Tales | `Tarromin potion OR 2 vials of water and 2 tarromins` (qty 2) | Real item with alternative recipe | `Tarromin potion (unf)` (`95`), `quantity: 2` |
| Shades of Mort'ton | `Using a Flamtaer hammer is highly recommended in case the minigame is unpopulated, as a regular hammer is insufficient to build the temple alone. An additional 13,000 coins allows you to buy a Flamtaer hammer from Razmire` | Wiki advice paragraph | Dropped (`Hammer` already listed) |
| The Fremennik Trials | `Fletching, 40 Woodcutting, and 40 Crafting` (qty 25) | Wiki skill-list scrape garbage | Dropped |
| Horror from the Deep | `Any arrow` | Finite category | Grouped as `Arrows` (`Bronze arrow`..`Rune arrow`) |
| Horror from the Deep | `At least one combat style to defeat the Dagannoth Mother` | Broad combat category | Marked `optional: true` |
| Horror from the Deep | `Highly recommended to bring means to deal damage with all of the elemental Magic types` | Broad combat category | Marked `optional: true` |
| Horror from the Deep | `You may also bring means to deal Ranged and Melee damage` | Broad combat category | Marked `optional: true` |
| Throne of Miscellania | `A pickaxe and 35 Mining to mine coal` | Optional category | Grouped `Pickaxe`, `optional: true` |
| Throne of Miscellania | `A rake and 10 Farming to rake flax` | Real item (optional) | `Rake` (`5341`), `optional: true` |
| Throne of Miscellania | `An axe and 45 Woodcutting to cut maple trees` | Optional category | Grouped `Axe`, `optional: true` |
| Throne of Miscellania | `Any common, non-silver ring that you're willing to lose` | Real item (cheapest standard) | `Gold ring` (`1635`) |
| Throne of Miscellania | `At least one of the following to gain favour during the quest` | Wiki parent header | Dropped (sub-items resolved above) |
| Throne of Miscellania | `to buy flowers from Flower Girl` (qty 1875) | Real item (`Coins` stripped by parser) | `Coins` (`995`), `quantity: 1875`, `optional: true` |
| Monkey Madness I | `Five empty inventory slots` | Non-item (inventory slots) | Dropped |
| In Search of the Myreque | `A Druid pouch containing at least 5 charges` | Real item with prose | `Druid pouch` (`2958`) |
| In Search of the Myreque | `A Silver sickle to collect these items for the charges if not buying from the Grand Exchange` | Real item (optional) | `Silver sickle(b)` (`2963`), `optional: true` |
| Ghosts Ahoy | `A tinderbox and a log of which you have the Firemaking level to light. Tinderbox can be purchased from the general store during quest` | Multi-item line | Split into `Tinderbox` (`590`, `obtainable: true`) and `Logs` (`1511`) |
| Ghosts Ahoy | `Ecto-tokens using charter ships` (qty 25) | Duplicate alternative quantity | Merged into `Ecto-token` (`4278`) notes and dropped |
| Ghosts Ahoy | `One extra bucket of slime for colouring the bed sheet` | Real item with prose | `Bucket of slime` (`4286`), `quantity: 1` |
| Ghosts Ahoy | `bone, 1 pot, and 1 bucket for every 5 ecto-tokens required` (qty 1) | Wiki sub-bullet tip | Dropped (`Ecto-token` already listed) |
| Ghosts Ahoy | `colours of dye` (qty 3) | Random per-player dye set | Marked `optional: true` (`Dyes (3 random colours)`, `quantity: 3`) |
| One Small Favour | `Note: The pigeons do not need to be let out of the cages` | Wiki note | Dropped |
| One Small Favour | `Two of each of the following cut gems, or a chisel to cut the uncut gems received during the quest` | Wiki parent header | Dropped (`Chisel` and gems already listed) |
| The Feud | `If you have the snake charm in your bank already, you will need to retrieve it` | Wiki note | Dropped (`Snake charm` already listed) |
| The Golem; Icthlarin's Little Helper; Shadow of the Storm | `Means to enter the desert` | Real item (optional with diary) | `Shantay pass` (`1854`), `optional: true` |
| Desert Treasure I | `A sweet` | Finite category | Grouped as `Sweet` (`Cake` `1891`, `Chocolate cake` `1897`, `Chocolate bar` `1973`, `Cooking apple` `1955`, `Pineapple pizza` `2301`) |
| Icthlarin's Little Helper | `Full waterskin to give away` | Real item with prose | `Waterskin(4)` (`1823`) |
| Icthlarin's Little Helper | `cat or overgrown cat, hellcat, or kitten. No food is required as the kitten can stay in your inventory for the most part, or automatically go in/out of your inventory` | Broad pet category (many colour IDs) | Marked `optional: true` (`Cat, overgrown cat, hellcat, or kitten`) |
| Tears of Guthix | `Cut sapphire` | Real item with wiki qualifier | `Sapphire` (`1607`) |
| Tears of Guthix | `Lit sapphire lantern or the materials to make one` | Real item (optional; materials also listed) | `Sapphire lantern` (`4702`), `optional: true` |
| The Giant Dwarf; Darkness of Hallowvale | `Means to cast Telekinetic Grab` | Spell runes (exact) | Split into `Air rune` (`556`, qty 1) and `Law rune` (`563`, qty 1) |
| The Giant Dwarf | `Various ores and bars` | Random per-player task list | Marked `optional: true` |
| The Giant Dwarf | `cut sapphires` (qty 3) | Real item with wiki qualifier | `Sapphire` (`1607`), `quantity: 3` |
| Mourning's End Part I | `Each of these dyes: red dye, yellow dye, green dye, and blue dye` | Multi-item line | Split into `Red dye` (`1763`), `Yellow dye` (`1765`), `Green dye` (`1771`), `Blue dye` (`1767`) |
| Mourning's End Part I | `You may want to bring additional dyes to collect multiple coloured toads in case you miss when firing the device` | Wiki tip | Dropped |
| Mourning's End Part I | `empty inventory spaces for the Mourner gear` (qty 7) | Non-item (inventory slots) | Dropped |
| Forgettable Tale... | `A random item from the list below` | Random per-player item | Marked `optional: true` (`Random dwarf quest item (check wiki)`) |
| Garden of Tranquillity | `A rune essence/pure essence` | Finite category | Grouped as `Essence` (`Rune essence` `1436`, `Pure essence` `7936`) |
| Garden of Tranquillity | `All tool leprechaun tools` | Duplicate header | Dropped (`Rake`, `Seed dibber`, `Spade`, `Gardening trowel`, `Watering can`, `Secateurs` already listed) |
| Garden of Tranquillity | `ultracompost/supercompost/compost` (qty 2) | Finite category | Grouped as `Compost` (`Compost` `6032`, `Supercompost` `6034`, `Ultracompost` `21483`), `quantity: 2` |
| A Tail of Two Cats | `Cat or kitten` | Broad pet category | Marked `optional: true` |
| Wanted! | `The player must deliver all 20 rune essence at once` | Wiki note | Dropped (`Rune essence` already listed) |
| Mourning's End Part II | `A death talisman/death tiara, catalytic talisman/catalytic tiara, Runecraft cape or Mourning's End Part II#The Death Altar` | Broad alternative choice | Marked `optional: true` (`Death/Catalytic talisman or tiara, Runecraft cape, or 50-item list`) |
| Mourning's End Part II | `Full mourner gear` | Multi-item outfit | Split into `Gas mask` (`1506`), `Mourner top` (`6065`), `Mourner trousers` (`6067`), `Mourner boots` (`6069`), `Mourner gloves` (`6068`), `Mourner cloak` (`6070`) |
| Rum Deal | `prayer points for the Rum Deal#Evil spirits part of the quest` (qty 47) | Non-item (stat level) | Dropped |
| Shadow of the Storm | `Any black outfit` | Broad outfit category | Marked `optional: true` (`Any black outfit (3+ pieces)`) |
| Shadow of the Storm | `Note: You can make a black desert robe and black desert shirt during the quest if you brought a desert robe and desert shirt` | Wiki note | Dropped |
| Making History | `A way to enter Port Phasmatys` | Wiki parent header | Dropped (resolved to `Ecto-token` below) |
| Making History | `Completion of Ghosts Ahoy or` | Non-item (quest state) | Dropped |
| Making History | `bone, 1 pot and 1 bucket to earn 5 ecto-tokens or` (qty 1) | Wiki alternative recipe | Dropped |
| Making History | `ecto-token or` (qty 2) | Real item with trailing `"or"` | `Ecto-token` (`4278`), `quantity: 2`, `optional: true` |
| Making History | `gold for a Charter ship to Port Phasmatys` (qty 5200) | Wiki alternative travel tip | Dropped |
| Ratcatchers | `Any type of cat or hellcat` | Broad pet category | Marked `optional: true` |
| Ratcatchers | `Catspeak amulet, even if Dragon Slayer II is completed` | Real item with prose | `Catspeak amulet` (`4677`) |
| Ratcatchers | `Cleaned kwuarm` | Real item with wiki prefix | `Kwuarm` (`263`) |
| Ratcatchers | `Cleaned marrentill` | Real item with wiki prefix | `Marrentill` (`251`) |
| Ratcatchers | `free inventory space` (qty 1) | Non-item (inventory slot) | Dropped |
| Spirits of the Elid | `Crush weapon` | Broad combat category | Marked `optional: true` |
| Spirits of the Elid | `Runes for Telekinetic Grab` | Spell runes (exact) | Split into `Air rune` (`556`, qty 1) and `Law rune` (`563`, qty 1) |
| Spirits of the Elid | `Slash weapon` | Broad combat category | Marked `optional: true` |
| Spirits of the Elid | `Stab weapon` | Broad combat category | Marked `optional: true` |
| Enakhra's Lament | `Enough remaining Prayer points to maintain Protect from Melee for about five seconds` | Non-item (prayer points) | Dropped |
| Enakhra's Lament | `One of the following: bread, any kind of pie, cake or chocolate cake, any kind of pizza, or a baked potato with topping` | Finite category | Grouped as `Baked food` (`Bread` `2309`, `Cake` `1891`, `Chocolate cake` `1897`, `Pineapple pizza` `2301`) |
| Enakhra's Lament | `Runes to cast Crumble Undead` | Broad rune/staff choice | Marked `optional: true` |
| Enakhra's Lament | `Runes to cast Fire Bolt, Fire Blast or Fire Wave` | Broad spell choice | Marked `optional: true` |
| Enakhra's Lament | `Runes to cast Wind Bolt, Wind Blast or Wind Wave` | Broad spell choice | Marked `optional: true` |
| Enakhra's Lament | `Two Granite` | Real item (missing weight) | `Granite (5kg)` (`6983`), `quantity: 2`, `obtainable: true` |
| Enakhra's Lament | `kg of sandstone` (qty 52) | Multi-weight combination | Marked `optional: true` (`Sandstone (52 kg total)`) |
| Fairytale I - Growing Pains | `A combination of three items picked for you at random, see Fairytale I` | Random per-player items | Marked `optional: true` (`Three random items (check wiki)`) |
| Recipe for Disaster; RFD/Freeing Evil Dave | `Any cat except an overgrown cat` | Broad pet category | Marked `optional: true` |
| Recipe for Disaster | `Dramen staff and Dramen branch` | Multi-item line | Split into `Dramen staff` (`772`) and `Dramen branch` (`771`) |
| Recipe for Disaster | `Ogre bow and several ogre arrows` | Multi-item line | Split into `Ogre bow` (`2883`) and `Ogre arrow` (`2866`, qty 10) |
| Recipe for Disaster | `gorilla greegree, ninja greegree and zombie greegree` | Multi-item line | Split into `Gorilla greegree` (`4026`), `Ninja monkey greegree` (`4024`), `Zombie monkey greegree` (`4029`) |
| In Aid of the Myreque | `Efaritay's aid equipped in combination with any weapon OR` | Real item (optional) | `Efaritay's aid` (`21140`), `optional: true` |
| In Aid of the Myreque | `Wolfbane dagger` | Real item (merged into silver weapon group) | Included as `Wolfbane` (`2952`) inside `Silver weapon` group |
| In Aid of the Myreque | `piece of any food to enter Burgh de Rott for the first time` (qty 1) | Broad consumable category | Marked `optional: true` (`Any food (1 piece)`, qty 1) |
| A Soul's Bane | `A weapon` | Broad combat category | Marked `optional: true` |
| Rag and Bone Man I | `logs of any type` (qty 8) | Finite category | Grouped as `Logs` (`Logs`..`Magic logs`), `quantity: 8` |
| Swan Song | `Soft clay if making your own pot lid during the quest , or a pickaxe to obtain the clay during the quest` | Real item (optional) | `Soft clay` (`1761`), `optional: true` |
| Swan Song | `a pickaxe if mining your own iron during quest` | Optional category | Grouped `Pickaxe`, `optional: true` |
| Swan Song | `an axe if chopping your own logs during quest` | Optional category | Grouped `Axe`, `optional: true` |
| Swan Song | `iron bars, or` (qty 5) | Real item with trailing `"or"` | `Iron bar` (`2351`), `quantity: 5` |
| Swan Song | `set of logs of any kind, or` (qty 1) | Finite category | Grouped as `Logs` (`Logs`..`Magic logs`), `quantity: 1` |
| Death to the Dorgeshuun | `full sets of H.A.M. robes` (qty 2) | Multi-item outfit | Split into 7 H.A.M. pieces (`Ham hood` `4302`, `Ham shirt` `4298`, `Ham robe` `4300`, `Ham cloak` `4304`, `Ham logo` `4306`, `Ham gloves` `4308`, `Ham boots` `4310`), each `quantity: 2`, `obtainable: true` |
| Lunar Diplomacy | `A few coins` | Real item | `Coins` (`995`), `quantity: 1000` |
| Lunar Diplomacy | `A finished bullseye lantern` | Real item with prose | `Bullseye lantern` (`4548`), `obtainable: true` |
| Lunar Diplomacy | `A needle and 2 spools of thread` | Multi-item line | Split into `Needle` (`1733`) and `Thread` (`1734`, `quantity: 2`) |
| Lunar Diplomacy | `All elemental talismans or their respective tiaras , or access to the Abyss or the Guardians of the Rift minigame` | Real item (optional; Abyss/GotR also work) | `Elemental talisman` (`5516`), `optional: true` |
| The Slug Menace | `Access to Guardians of the Rift` | Non-item (minigame access) | Dropped |
| The Slug Menace | `Access to the Air Altar, Water Altar, Earth Altar, Fire Altar, and Mind Altars` | Non-item (altar access) | Dropped |
| The Slug Menace | `OR` (2 occurrences) | Wiki scrape separator | Dropped |
| The Slug Menace | `Travelling through the Abyss or using a Runecraft cape` | Non-item (travel method) | Dropped |
| The Slug Menace | `open inventory slots` (qty 5) | Non-item (inventory slots) | Dropped |
| The Slug Menace | `rune essence/pure essence` (qty 5) | Finite category | Grouped as `Essence` (`Rune essence` `1436`, `Pure essence` `7936`), `quantity: 5` |
| Elemental Workshop II | `The battered key from Elemental Workshop I` | Real item with prose | `Battered key` (`2887`) |
| My Arm's Big Adventure | `Supercompost Note: Bottomless compost bucket will not work, even one that is containing supercompost` (qty 7) | Real item with inline note | `Supercompost` (`6034`), `quantity: 7`, note moved to `notes` |
| My Arm's Big Adventure | `additional buckets` (qty 3) | Duplicate of `Bucket` | Merged into `Bucket` (`1925`, `quantity: 4`) |
| Enlightened Journey | `A full Potatoes` | Real item (sack) | `Potatoes(10)` (`5438`) |
| Enlightened Journey | `Note: The player receives a Auguste's sapling during the quest, although planting one beforehand may be faster. You will also receive a basket of apples to pay to protect the tree` | Wiki note | Dropped |
| Enlightened Journey | `TRIP 2` | Wiki section header | Dropped |
| Animal Magnetism | `iron bars unnoted` (qty 5) | Real item with wiki suffix | `Iron bar` (`2351`), `quantity: 5`, note `"must be unnoted"` |
| The Fremennik Isles | `Either 8 tin ores, 7 pieces of coal, or 6 mithril ores . Note: The ores can be noted` | Real item (standard choice + note) | `Coal` (`453`), `quantity: 7`, note listing tin/mithril alternatives |
| The Fremennik Isles | `If the Neitiznot shield is already purchased, only 8 ropes are required` | Wiki note | Dropped (`Rope` already listed) |
| The Fremennik Isles | `Silly jester costume` | Multi-item outfit | Split into `Silly jester hat` (`10836`), `Silly jester top` (`10837`), `Silly jester tights` (`10838`), `Silly jester boots` (`10839`), `obtainable: true` |
| The Fremennik Isles | `Yak-hide armour and Yak-hide armour` | Real item (body + legs share name) | `Yak-hide armour` (`10822`), `quantity: 2` |
| The Great Brain Robbery | `A fishbowl helmet and a diving apparatus` | Multi-item line | Split into `Fishbowl helmet` (`7534`) and `Diving apparatus` (`7535`) |
| The Great Brain Robbery | `oak planks, a hammer, and a saw` (qty 4) | Multi-item optional line | Split into `Oak plank` (`8778`, qty 4, `optional: true`) and `Saw` (`8794`, `optional: true`; `Hammer` already listed) |
| What Lies Below | `Access to the Chaos Altar` | Non-item / broad access | Marked `optional: true` |
| What Lies Below | `Empty bowl` | Real item with wiki prefix | `Bowl` (`1923`) |
| Olaf's Quest | `free inventory slots` (qty 4) | Non-item (inventory slots) | Dropped |
| Another Slice of H.A.M. | `Magic or Ranged equipment for enemy fight` | Broad combat category | Marked `optional: true` |
| Dream Mentor | `A good weapon , good armour, good food such as sharks, and super potion sets` | Broad combat category | Marked `optional: true` (`Combat gear, high-healing food, and super potions`) |
| Dream Mentor | `different kinds of food: 6 of 1 type and 7 of 2 others for a total of 20 pieces` (qty 3) | Broad food combination | Marked `optional: true` (`20 food items (3 types: 6, 7, and 7)`) |
| Grim Tales | `Good armour and a weapon` | Broad combat category | Marked `optional: true` |
| Grim Tales | `High healing food` | Broad consumable category | Marked `optional: true` |
| King's Ransom | `Full black armour —Note: Elite and trimmed versions of black armour will work. versions will not work` | Multi-item outfit | Split into `Black full helm` (`1165`), `Black platebody` (`1125`), `Black platelegs` (`1077`) |
| King's Ransom | `Granite` | Finite category | Grouped as `Granite` (`Granite (500g)` `6979`, `Granite (2kg)` `6981`, `Granite (5kg)` `6983`) |
| King's Ransom | `Telekinetic Grab runes` | Spell runes (exact) | Split into `Air rune` (`556`, qty 1) and `Law rune` (`563`, qty 1), `obtainable: true` |
| Shilo Village | `A lit torch , Candle lantern, candle or black candle - the light source will be consumed. Bullseye lantern and firemaking cape do not work` | Finite category | Grouped as `Light sources` (`Lit torch` `594`, `Lit candle` `33`, `Lit black candle` `32`, `Candle lantern` `4529`, `Bruma torch` `20720`) |
| Shilo Village | `Bronze bar and hammer to create one` | Wiki sub-bullet of `Bronze wire` | Merged into `Bronze wire` notes and dropped |
| Biohazard | `Priest gown top and Priest gown bottom` | Real item (both pieces named `Priest gown`) | `Priest gown` (`426`), `quantity: 2`, `obtainable: true` |
| The General's Shadow | `All pieces of the Ghostly robes set` | Multi-item outfit | Split into `Ghostly hood` (`6109`), `Ghostly robe` (`6107`, qty 2), `Ghostly cloak` (`6111`), `Ghostly gloves` (`6110`), `Ghostly boots` (`6106`) |
| Barbarian Training | `A normal attack potion` | Real item | `Attack potion(2)` (`123`) |
| Barbarian Training | `An axe or 200 coins` | Real item (axe already grouped) | `Coins` (`995`), `quantity: 200`, `optional: true` |
| Barbarian Training | `Any sapling and a free Farming patch for it` | Broad farming category | Marked `optional: true` (`Any tree sapling`) |
| Barbarian Training | `Seeds` (originally `item_id: 0`, `unresolved: false`) | Broad farming category | Marked `optional: true` (`Any seeds (allotment or herb)`) |
| Barbarian Training | `Two logs corresponding to the type of metal bars you are using. bronze bar, iron bar, steel bar, mithril bar, adamantite bar, and runite bar require logs, Oak logs, Willow logs, Maple logs, Yew logs, or magic logs, respectively` | Finite category | Grouped as `Logs` (`Logs`..`Magic logs`), `quantity: 2` |
| Barbarian Training | `Two metal bars of a level you can smith` | Finite category | Grouped as `Metal bar` (`Bronze bar` `2349`..`Runite bar` `2363`, incl. `Adamantite bar` `2361`), `quantity: 2` |
| Skippy and the Mogres | `Gloves to pick the nettles` | Finite category | Grouped as `Gloves` (12 alternatives) |
| Curse of the Empty Lord | `Some players may need a knife or slash weapon` | Real item (optional) | `Knife` (`946`), `optional: true` |
| Rag and Bone Man II | `Combat gear to kill zogres` | Broad combat category | Marked `optional: true` |
| Rag and Bone Man II | `Fishing explosives` | Real item | `Fishing explosives` (`6664`) |
| Land of the Goblins | `A Light sources#Light sources` | Finite category (wiki anchor) | Grouped as `Light sources` (16 valid alternatives) |
| Land of the Goblins | `An empty vial and a pestle and mortar if making the black dye during the quest` | Wiki sub-bullet of `Black dye` | Merged into `Black dye` notes and dropped |
| Land of the Goblins | `goblin mails are recommended` (qty 6) | Wiki tip (duplicate of `Goblin mail`) | Dropped (`Goblin mail` already listed) |
| While Guthix Sleeps | `Equipment for two different combat styles` | Broad combat category | Marked `optional: true` |
| While Guthix Sleeps | `One of each of the following runes: air rune, water rune, earth rune, fire rune, mind rune, law rune, death rune` | Multi-item line | Split into `Air rune` (`556`, qty 9 merged with Astral Contact), `Water rune` (`555`), `Earth rune` (`557`), `Fire rune` (`554`), `Mind rune` (`558`), `Law rune` (`563`), `Death rune` (`560`) |
| While Guthix Sleeps | `Papyrus and charcoal` | Multi-item line | Split into `Papyrus` (`970`) and `Charcoal` (`973`) |
| While Guthix Sleeps | `Restore potion` | Finite category | Grouped as `Restore potion` (`Restore potion(4)` `2430`, `Restore potion(3)` `127`, `Super restore(4)` `3024`) |
| While Guthix Sleeps | `Runes for any charge orb spell` | Exact cosmic runes + elemental choice | Merged into `Cosmic rune` (`564`, qty 7 total) with note for 30 elemental runes |
| While Guthix Sleeps | `Runes for the following spells: multiple casts of all four elemental spells, Snare/Entangle, Weaken/Enfeeble, Telekinetic Grab, and Low Level Alchemy/High Level Alchemy` | Broad combat/utility spell list | Marked `optional: true` (`Runes for elemental, Snare, Weaken, Telegrab, and Alchemy spells`) |
| While Guthix Sleeps | `Runes to cast the Astral Contact spell four times` | Exact spell runes | Split into `Astral rune` (`9075`, qty 4), `Cosmic rune` (`564`, merged qty 7), `Air rune` (`556`, merged qty 9) |
| While Guthix Sleeps | `log of any type except redwood (you can obtain one using a bronze axe next to the Hunting Expert, but you must not already have an axe in your inventory` (qty 1) | Finite category | Grouped as `Logs` (`Logs`..`Magic logs`), `quantity: 1` |
| Zogre Flesh Eaters | `Any tier of brutal arrows with a comp ogre bow, which deals full damage` | Broad combat option | Marked `optional: true` (`Brutal arrows with a comp ogre bow`) |
| Zogre Flesh Eaters | `Crumble Undead, which deals half damage` | Broad combat option | Marked `optional: true` (`Crumble Undead spell runes`) |
| Zogre Flesh Eaters | `free inventory spaces are needed to receive items near the start of the quest` (qty 5) | Non-item (inventory slots) | Dropped |
| Monkey Madness II | `A slash weapon` | Broad weapon category | Marked `optional: true` |
| Monkey Madness II | `The Translation book from The Grand Tree. If you have lost it a replacement can be obtained from King Narnode during the quest` | Real item with prose | `Translation book` (`784`), `obtainable: true` |
| Mage Arena I | `Something to cut webs` | Real item (standard) | `Knife` (`946`), note `"or any slash weapon to cut webs"` |
| Dragon Slayer II | `Cut dragonstone` | Real item with wiki prefix | `Dragonstone` (`1615`) |
| Dragon Slayer II | `Runes for 3 Fire Wave spells or 3 Fire Surge spells` | Exact runes (Fire Wave minimum) | Split into `Air rune` (`556`, qty 15), `Fire rune` (`554`, qty 21), `Blood rune` (`565`, qty 3) |
| Dragon Slayer II; Getting Ahead | `nails of any kind` (qty 12 / qty 6) | Finite category | Grouped as `Nails` (`Bronze nails` `4819`..`Dragon nails` `31406`) |
| RFD/Freeing the Goblin generals | `Use a knife on an orange` | Wiki step tip | Dropped (`Knife` and `Orange` already listed) |
| RFD/Freeing the Mountain Dwarf | `Bring additional coins if buying the other ingredients or bringing additional ales` | Wiki tip | Dropped |
| RFD/Freeing the Mountain Dwarf | `Gloves, If not using gloves make sure to bring Telekinetic Grab spell runes` | Finite category | Grouped as `Gloves` (12 alternatives) |
| RFD/Freeing the Mountain Dwarf | `Recommended to bring at least 2 additional ales in case Rohak sobers up` | Wiki tip | Dropped |
| RFD/Freeing the Lumbridge Guide | `Minigame Teleport to Guardians of the Rift` | Non-item (teleport) | Dropped |
| RFD/Freeing the Lumbridge Guide | `Necklace of passage or access to fairy rings and a Lunar staff/Dramen staff` | Broad travel option | Marked `optional: true` (`Necklace of passage or fairy ring access (DIS)`) |
| RFD/Freeing Sir Amik Varze | `Dramen branch to make cinnamon` | Real item with prose | `Dramen branch` (`771`) |
| RFD/Freeing Sir Amik Varze | `Ice gloves (only required if wanting to take no damage from the flambé. Anti-dragon shield will mitigate most of the damage` | Real item (optional) | `Ice gloves` (`1580`), `optional: true` |
| RFD/Freeing King Awowogei | `Gorilla greegree, Ninja monkey greegree and Zombie monkey greegree` | Multi-item line | Split into `Gorilla greegree` (`4026`), `Ninja monkey greegree` (`4024`), `Zombie monkey greegree` (`4029`) |
| RFD/Freeing Skrach Uglogwee | `Ogre arrows Chisel, knife, wolf bones, and feathers if you are making your own ogre arrows` | Real item with crafting note | `Ogre arrow` (`2866`) |
| Mage Arena II | `God staves` | Multi-item line | Split into `Saradomin staff` (`2415`), `Guthix staff` (`2416`), `Zamorak staff` (`2417`) |
| Mage Arena II | `Item to cut webs` | Real item (standard) | `Knife` (`946`), note `"or any slash weapon to cut webs"` |
| Mage Arena II | `Runes to cast god spells` | Broad spell rune pool | Marked `optional: true` |
| A Taste of Hope | `An enchant emerald or jade tablet` | Real item (optional alternative to runes) | `Enchant emerald or jade` (`8017`), `optional: true` |
| A Taste of Hope | `Rod of Ivandis` | Finite category (1-10 charges) | Grouped as `Rod of Ivandis` (`Rod of Ivandis (1)` `7648`..`Rod of Ivandis (10)` `7639`) |
| A Taste of Hope | `Weapons and armour` | Broad combat category | Marked `optional: true` |
| A Taste of Hope | `air runes, 1 cosmic rune, and having your magic set to the standard spells` (qty 3) | Multi-item line | Split into `Air rune` (`556`, qty 3) and `Cosmic rune` (`564`, qty 1) |
| Tale of the Righteous | `A melee weapon of any kind` | Broad combat category | Marked `optional: true` |
| Tale of the Righteous | `A ranged weapon with ammunition. Darts and throwing knives also work` | Broad combat category | Marked `optional: true` (`A ranged weapon with ammunition`) |
| Tale of the Righteous | `Runes for 2-3 casts of any magic combat spell` | Broad combat category | Marked `optional: true` |
| RFD/Defeating the Culinaromancer | `Certain armour and weapons for each boss` | Broad combat category | Marked `optional: true` (`Armour and weapons for each boss`) |
| RFD/Defeating the Culinaromancer | `Good healing food, such as sharks` | Broad consumable category | Marked `optional: true` |
| RFD/Defeating the Culinaromancer | `Ice gloves for defeating Flambeed` | Real item with prose | `Ice gloves` (`1580`) |
| RFD/Defeating the Culinaromancer | `Menaphite remedy or restore potions since Karamel will lower your stats` | Finite category | Grouped as `Stat restore` (`Restore potion(4)` `2430`, `Super restore(4)` `3024`, `Menaphite remedy(4)` `27202`) |
| Song of the Elves | `Limestone brick x 8` | Real item with inline qty | `Limestone brick` (`3420`), `quantity: 8` |
| Song of the Elves | `Mourner gear including gas mask` | Multi-item outfit | Split into `Gas mask` (`1506`), `Mourner top` (`6065`), `Mourner trousers` (`6067`), `Mourner gloves` (`6068`), `Mourner boots` (`6069`), `Mourner cloak` (`6070`) |
| The Fremennik Exiles | `Fishing rod, fly fishing rod, or barbarian fishing rod` | Finite category | Grouped as `Fishing rod` (`Fishing rod` `307`, `Fly fishing rod` `309`, `Barbarian rod` `11323`) |
| The Fremennik Exiles | `Recommended: Rune thrownaxes or 85 Agility to get to Bardur in the Waterbirth Island Dungeon` | Broad recommendation | Marked `optional: true` |
| The Fremennik Exiles | `a pickaxe to obtain 3 Lunar ore to turn into Lunar bar` | Optional category (`Lunar bar` already listed) | Grouped `Pickaxe`, `optional: true` |
| The Fremennik Exiles | `get it from Bardur AFTER being exiled, for either 150,000 or for free using a Ring of Charos` | Wiki sub-bullet of `Fremennik shield` | Merged into `Fremennik shield` notes and dropped |
| In Search of Knowledge | `A slash weapon or knife to cut through webs` | Real item (standard) | `Knife` (`946`), note `"or a slash weapon to cut through webs"` |
| In Search of Knowledge | `pieces of food` (qty 5) | Broad consumable category | Marked `optional: true` (`Food (5 pieces: meat, fish, or vegetables)`, qty 5) |
| Sins of the Father | `Runes for Lvl-3 Enchant or an enchant ruby or topaz tablet` | Exact spell runes | Split into `Cosmic rune` (`564`, qty 1) and `Fire rune` (`554`, qty 5) |
| Sins of the Father | `Vyrewatch outfit or 1,950 coins to purchase it from Trader Sven's Black-market Goods` | Multi-item outfit | Split into `Vyrewatch top` (`9634`), `Vyrewatch legs` (`9636`), `Vyrewatch shoes` (`9638`), `obtainable: true` |
| A Kingdom Divided | `A defence potion` | Finite category | Grouped as `Defence potion` (`Defence potion(3)` `133`, `Defence potion(4)` `2432`) |
| A Kingdom Divided | `Normal spellbook, and runes to cast a Fire spells` | Broad spell category | Marked `optional: true` (`Runes for a Fire spell (Fire Bolt or better, standard spellbook)`) |
| Getting Ahead | `Clay rocks are found in the Kebos Lowlands mine passed during the quest` | Wiki sub-bullet of `Soft clay` | Merged into `Soft clay` notes and dropped |
| Getting Ahead | `Gordon's house has a water source and a bucket spawn` | Wiki sub-bullet of `Soft clay` | Merged into `Soft clay` notes and dropped |
| Getting Ahead | `There is a Bronze pickaxe spawn at the mine, stuck in some Rocks` | Wiki sub-bullet of `Soft clay` | Merged into `Soft clay` notes and dropped |
| Getting Ahead | `Thread unless you're using the Costume needle` | Real item with prose | `Thread` (`1734`), `obtainable: true` |
| Beneath Cursed Sands | `Any cooked or raw meat` | Finite category | Grouped as `Meat` (`Cooked meat` `2142`, `Raw beef` `2132`, `Raw chicken` `2138`, `Raw bear meat` `2136`, `Raw rat meat` `2134`), `obtainable: true` |
| The Frozen Door | `ropes to reach Saradomin's Encampment; one-time only` (qty 2) | Real item with prose | `Rope` (`954`), `quantity: 2` |
| Hopespear's Will | `Food and potions to defeat 5 enemies without armour, weapons, or magic` | Broad supplies category | Marked `optional: true` |
| Hopespear's Will | `Goblin potion` | Finite category (1-4 doses) | Grouped as `Goblin potion` (`Goblin potion(1)` `26587`..`Goblin potion(4)` `26581`) |
| The Path of Glouphrie | `Any Crossbow_` | Real item with wiki artifact | `Crossbow` (`837`), note `"any crossbow"` |
| The Path of Glouphrie | `Combat equipment and some food` | Broad combat category | Marked `optional: true` |
| Desert Treasure II - The Fallen Empire | `Be on the Ancient Magicks spellbook` | Non-item (spellbook state) | Dropped |
| Desert Treasure II - The Fallen Empire | `Runes to cast Blood Burst, Ice Burst, Smoke Burst, and Shadow Burst` | Duplicate parent header | Dropped (all 7 exact rune counts already listed individually) |
| His Faithful Servants | `Combat equipment to defeat the Barrows Brothers` | Broad combat category | Marked `optional: true` |
| Perilous Moons | `Combat equipment for multiple PvM encounters` | Broad combat category | Marked `optional: true` |
| Twilight's Promise | `Items for two different combat classes or a poisoned weapon` | Broad combat category | Marked `optional: true` |
| The Heart of Darkness | `Up to 4 empty inventory slots` | Non-item (inventory slots) | Dropped |
| The Blood Moon Rises | `Melee combat gear` | Broad combat category | Marked `optional: true` |
| The Blood Moon Rises | `Vyre noble clothing` | Multi-item outfit | Split into `Vyre noble top` (`24676`), `Vyre noble legs` (`24678`), `Vyre noble shoes` (`24680`), `obtainable: true` |
| The Final Dawn | `Emissary robes` | Multi-item outfit | Split into `Emissary hood` (`29868`), `Emissary robe top` (`29870`), `Emissary robe bottom` (`29872`), `Emissary sandals` (`29874`) |
| The Red Reef | `A boat` | Non-inventory facility/vessel | Marked `optional: true` |
| The Red Reef | `Cannon on your boat for ship combat, or Magic/Ranged gear to skip it` | Broad combat/facility option | Marked `optional: true` |
| Shadows of Custodia | `Can be purchased from Arcuani's Archery Supplies in Tal Teklan or Lowe's Archery Emporium in Varrock` | Wiki tip (sub-bullet of `Willow longbow`) | Dropped (`Willow longbow` already lists both shops) |
| Fallen From Grace | `A raft or skiff` | Non-inventory vessel | Marked `optional: true` |
| Fallen From Grace | `Combat equipment and supplies to defeat the Mad Angel, weak to Crush` | Broad combat category | Marked `optional: true` |
| A Ruff Situation | `Fur, bear fur, grey wolf fur, fox fur, or jaguar fur. Can be purchased from Baraek for 20 coins in Varrock Square` | Finite category | Grouped as `Fur` (`Fur` `6814`, `Bear fur` `948`, `Grey wolf fur` `958`, `Fox fur` `29163`, `Jaguar fur` `29218`) |
| A Ruff Situation | `Grain. Can be picked from the nearby wheat field north of the Cooks' Guild` | Real item with prose | `Grain` (`1947`), `obtainable: true` |
| A Ruff Situation | `Thread. Not required if using costume needle` | Real item with prose | `Thread` (`1734`) |

---

## 2. Originally Resolved / Grouped Entries Fixed or Updated (21 Distinct Names)

### Mis-resolved or over-specific items fixed (10 distinct names)

| Quest(s) | Original Name & ID | Verdict | Fix / Decision |
|---|---|---|---|
| Mage Arena I | `Run` (`10947` = `HK_RUNNING_SIGN`) | Mis-resolved wiki scrape bug | Replaced with `optional: true` `"Combat runes and staff (for Kolodion)"` |
| The Hand in the Sand | `Empty vial` (`9085` = Lunar Diplomacy quest vial) | Wrong `item_id` & name | Fixed to `Vial` (`229`, `quantity: 2`) |
| Horror from the Deep | `Sword` (`33757` = `CASTLE_DRAKAN_OLD_SWORD`) | Wrong `item_id` (quest prop) | Replaced with grouped `Sword` (`Bronze sword` `1277`..`Rune sword` `1289`) |
| Clock Tower | `Smiths gloves` (`27029`) | Optional QoL, not required | Marked `optional: true` (a bucket of water works) |
| The Tourist Trap | `Pharaoh's sceptre` (`26948`) | Optional teleport, not required | Marked `optional: true` |
| Legends' Quest | `Infernal axe` (`13241`) | Over-specific axe | Replaced with grouped `Axe` (`Bronze axe`..`Infernal axe`) |
| Devious Minds | `Colossal pouch` (`26784`) | Over-specific pouch | Replaced with grouped `Essence pouch` (`Large pouch` `5512`, `Giant pouch` `5514`, `Colossal pouch` `26784`) |
| In Aid of the Myreque | `Emberlight` (`29589`) | Over-specific silver weapon | Replaced with grouped `Silver weapon` (`Silverlight`, `Darklight`, `Arclight`, `Emberlight`, `Silver sickle`, `Silver sickle(b)`, `Blessed axe`, `Wolfbane`) |
| Ghosts Ahoy; A Ruff Situation | `Costume needle` (`29920`) | Over-specific (regular needle works) | Replaced with `Needle` (`1733`) with note `"or a Costume needle"` (and `Thread` `1734` in Ghosts Ahoy) |
| The Great Brain Robbery | `Medallion of the Deep` (`32386`) | Optional alternative to diving gear | Marked `optional: true` |

### Valid items with merged sub-bullet notes / quantities (7 distinct names)

| Quest(s) | Original Name & ID | Verdict | Fix / Decision |
|---|---|---|---|
| Land of the Goblins | `Black dye` (`4622`) | Valid item | Kept; merged crafting tip from dropped sub-bullet |
| Shilo Village | `Bronze wire` (`1794`) | Valid item | Kept; merged crafting tip from dropped sub-bullet |
| My Arm's Big Adventure | `Bucket` (`1925`) | Valid item | Kept; merged 3 `additional buckets` into `quantity: 4` |
| Ghosts Ahoy | `Ecto-token` (`4278`) | Valid item | Kept; merged charter-ship note from duplicate entry |
| The Fremennik Exiles | `Fremennik shield` (`3758`) | Valid item | Kept; merged Bardur acquisition note from dropped sub-bullet |
| Watchtower | `Guam potion (unf)` (`91`) | Valid item | Kept; merged crafting tip from dropped sub-bullet |
| Getting Ahead | `Soft clay` (`1761`) | Valid item | Kept; merged mine/bucket tips from dropped sub-bullets |

### Grouped light-source entries fixed (4 distinct names across 9 quests)

| Quest(s) | Original Group Name | Verdict | Fix / Decision |
|---|---|---|---|
| Another Slice of H.A.M.; Monkey Madness II | `A light source` | Invalid alternatives in group | Removed `Fire of Eternal Light` (`item_id: 0`, not an inventory item) and `Clue compass` (`30363`, League V relic) |
| Contact! | `A Light sources` | Invalid alternatives in group | Removed `Fire of Eternal Light` (`0`) and `Clue compass` (`30363`) |
| Watchtower; Death to the Dorgeshuun | `Any light source` | Invalid alternatives in group | Removed `Fire of Eternal Light` (`0`) and `Clue compass` (`30363`) |
| The Lost Tribe; Wanted!; Spirits of the Elid; Rag and Bone Man II | `Light source` | Invalid alternatives in group | Removed `Fire of Eternal Light` (`0`) and `Clue compass` (`30363`) |

---

## 3. Verified Unchanged Distinct Item Names (371 Names: 14 Groups + 357 Items)

Every remaining distinct item name in `quests.json` was verified against RuneLite `1.13.9` (`net.runelite.api.gameval.ItemID`) and kept unchanged.

### Verified Unchanged Category Groups (14)

| Name | Verdict | Decision |
|---|---|---|
| `A pickaxe` | Valid group (`Pickaxe`, 14 alternatives, 5 quests) | Kept |
| `An axe` | Valid group (`Axe`, 23 alternatives, 2 quests) | Kept |
| `Any axe` | Valid group (`Axe`, 23 alternatives, 8 quests) | Kept |
| `Any axe besides the blessed axe` | Valid group (`Axe`, 23 alternatives, 1 quest) | Kept |
| `Any axe that you can use` | Valid group (`Axe`, 23 alternatives, 1 quest) | Kept |
| `Any pickaxe` | Valid group (`Pickaxe`, 14 alternatives, 5 quests) | Kept |
| `Any pickaxe that you have the Mining level to use` | Valid group (`Pickaxe`, 14 alternatives, 1 quest) | Kept |
| `Any woodcutting axe` | Valid group (`Axe`, 23 alternatives, 1 quest) | Kept |
| `Axe` | Valid group (`Axe`, 23 alternatives, 3 quests) | Kept |
| `Gloves` | Valid group (`Gloves`, 44 alternatives, 4 quests) | Kept |
| `nails` | Valid group (`Nails`, 8 alternatives, 5 quests) | Kept |
| `nails of any type, e.g. steel nails` | Valid group (`Nails`, 8 alternatives, 1 quest) | Kept |
| `Pickaxe` | Valid group (`Pickaxe`, 14 alternatives, 18 quests) | Kept |
| `Woodcutting axe` | Valid group (`Axe`, 23 alternatives, 2 quests) | Kept |

### Verified Unchanged Direct Items (357)

| Name | `item_id` | Quests | Verdict | Decision |
|---|---:|---:|---|---|
| `Adamant chainbody` | `1111` | 1 | Valid item | Kept |
| `Adamant seeds` | `29458` | 1 | Valid item | Kept |
| `Air rune` | `556` | 3 | Valid item | Kept |
| `Air talisman` | `1438` | 1 | Valid item | Kept |
| `Airtight pot` | `4436` | 1 | Valid item | Kept |
| `Ale yeast` | `5767` | 1 | Valid item | Kept |
| `Ammo mould` | `4` | 1 | Valid item | Kept |
| `Animate rock scroll` | `4428` | 1 | Valid item | Kept |
| `Anti-dragon shield` | `1540` | 1 | Valid item | Kept |
| `Ardrigal` | `1528` | 1 | Valid item | Kept |
| `Asgarnian ale` | `1905` | 3 | Valid item | Kept |
| `Ashes` | `592` | 5 | Valid item | Kept |
| `Astral rune` | `9075` | 3 | Valid item | Kept |
| `Bag of salt` | `4161` | 1 | Valid item | Kept |
| `Ball of wool` | `1759` | 6 | Valid item | Kept |
| `Banana` | `1963` | 4 | Valid item | Kept |
| `Barley malt` | `6008` | 1 | Valid item | Kept |
| `Barrel of naphtha` | `3221` | 1 | Valid item | Kept |
| `Barronite deposit` | `25684` | 1 | Valid item | Kept |
| `Bass` | `365` | 1 | Valid item | Kept |
| `Bat bones` | `530` | 2 | Valid item | Kept |
| `Bear fur` | `948` | 1 | Valid item | Kept |
| `Beer` | `1917` | 8 | Valid item | Kept |
| `Beer glass` | `1919` | 1 | Valid item | Kept |
| `Beer tankard` | `3803` | 1 | Valid item | Kept |
| `Big fishing net` | `305` | 1 | Valid item | Kept |
| `Black bead` | `1474` | 1 | Valid item | Kept |
| `Black candle` | `38` | 1 | Valid item | Kept |
| `Black full helm` | `1165` | 1 | Valid item | Kept |
| `Black knife` | `869` | 1 | Valid item | Kept |
| `Black platebody` | `1125` | 1 | Valid item | Kept |
| `Black platelegs` | `1077` | 1 | Valid item | Kept |
| `Blessed axe` | `10491` | 1 | Valid item | Kept |
| `Blisterwood flail` | `24699` | 1 | Valid item | Kept |
| `Blisterwood logs` | `24691` | 1 | Valid item | Kept |
| `Blood rune` | `565` | 3 | Valid item | Kept |
| `Blue dye` | `1767` | 2 | Valid item | Kept |
| `Blurite ore` | `668` | 1 | Valid item | Kept |
| `Bolt of cloth` | `8790` | 2 | Valid item | Kept |
| `Bones` | `526` | 5 | Valid item | Kept |
| `Boots of lightness` | `88` | 1 | Valid item | Kept |
| `Bow string` | `1777` | 1 | Valid item | Kept |
| `Bowl` | `1923` | 1 | Valid item | Kept |
| `Bowl of water` | `1921` | 5 | Valid item | Kept |
| `Box trap` | `10008` | 1 | Valid item | Kept |
| `Bread` | `2309` | 6 | Valid item | Kept |
| `Bronze axe` | `1351` | 1 | Valid item | Kept |
| `Bronze bar` | `2349` | 4 | Valid item | Kept |
| `Bronze med helm` | `1139` | 3 | Valid item | Kept |
| `Brown apron` | `1757` | 1 | Valid item | Kept |
| `Bucket of milk` | `1927` | 11 | Valid item | Kept |
| `Bucket of sand` | `1783` | 1 | Valid item | Kept |
| `Bucket of sap` | `4687` | 2 | Valid item | Kept |
| `Bucket of water` | `1929` | 11 | Valid item | Kept |
| `Bucket of wax` | `30` | 2 | Valid item | Kept |
| `Bullseye lantern` | `4548` | 1 | Valid item | Kept |
| `Burnt meat` | `2146` | 1 | Valid item | Kept |
| `Cabbage` | `1965` | 4 | Valid item | Kept |
| `Cabbage seed` | `5324` | 1 | Valid item | Kept |
| `Cadantine seed` | `5301` | 1 | Valid item | Kept |
| `Cadava berries` | `753` | 2 | Valid item | Kept |
| `Cake tin` | `1887` | 3 | Valid item | Kept |
| `Captain's log` | `31985` | 1 | Valid item | Kept |
| `Catspeak amulet` | `4677` | 2 | Valid item | Kept |
| `Caviar` | `11326` | 1 | Valid item | Kept |
| `Chaos core` | `25700` | 1 | Valid item | Kept |
| `Chaos rune` | `562` | 2 | Valid item | Kept |
| `Charcoal` | `973` | 6 | Valid item | Kept |
| `Cheese` | `1985` | 2 | Valid item | Kept |
| `Chisel` | `1755` | 14 | Valid item | Kept |
| `Chocolate bar` | `1973` | 2 | Valid item | Kept |
| `Chocolate cake` | `1897` | 1 | Valid item | Kept |
| `Chocolate dust` | `1975` | 2 | Valid item | Kept |
| `Clay` | `434` | 1 | Valid item | Kept |
| `Climbing boots` | `3105` | 6 | Valid item | Kept |
| `Clockwork` | `8792` | 1 | Valid item | Kept |
| `Coal` | `453` | 7 | Valid item | Kept |
| `Coins` | `995` | 38 | Valid item | Kept |
| `Commorb` | `6635` | 1 | Valid item | Kept |
| `Cooked meat` | `2142` | 1 | Valid item | Kept |
| `Cooked rabbit` | `3228` | 1 | Valid item | Kept |
| `Cooked slimy eel` | `3381` | 1 | Valid item | Kept |
| `Copper ore` | `436` | 1 | Valid item | Kept |
| `Cosmic rune` | `564` | 1 | Valid item | Kept |
| `Cowbells` | `10593` | 1 | Valid item | Kept |
| `Crossbow` | `837` | 2 | Valid item | Kept |
| `Cup of hot water` | `4460` | 1 | Valid item | Kept |
| `Cup of tea` | `1978` | 1 | Valid item | Kept |
| `Dark essence block` | `13446` | 1 | Valid item | Kept |
| `Dead sea slug` | `9683` | 1 | Valid item | Kept |
| `Death rune` | `560` | 3 | Valid item | Kept |
| `Desert robe` | `1835` | 1 | Valid item | Kept |
| `Desert shirt` | `1833` | 1 | Valid item | Kept |
| `Diamond` | `1601` | 1 | Valid item | Kept |
| `Doogle leaves` | `1573` | 2 | Valid item | Kept |
| `Dragon bones` | `536` | 1 | Valid item | Kept |
| `Dramen staff` | `772` | 5 | Valid item | Kept |
| `Draynor skull` | `7408` | 1 | Valid item | Kept |
| `Dusty key` | `1590` | 4 | Valid item | Kept |
| `Dwellberries` | `2126` | 2 | Valid item | Kept |
| `Earth rune` | `557` | 4 | Valid item | Kept |
| `Egg` | `1944` | 4 | Valid item | Kept |
| `Elemental ore` | `2892` | 1 | Valid item | Kept |
| `Elemental talisman` | `5516` | 1 | Valid item | Kept |
| `Emerald` | `1605` | 2 | Valid item | Kept |
| `Empty sack` | `5418` | 1 | Valid item | Kept |
| `Enchanted gem` | `4155` | 1 | Valid item | Kept |
| `Enchanted key` | `6754` | 1 | Valid item | Kept |
| `Equa leaves` | `2128` | 1 | Valid item | Kept |
| `Excalibur` | `35` | 1 | Valid item | Kept |
| `Eye of newt` | `221` | 3 | Valid item | Kept |
| `Facemask` | `4164` | 1 | Valid item | Kept |
| `Fake beard` | `4593` | 1 | Valid item | Kept |
| `Feather` | `314` | 4 | Valid item | Kept |
| `Filled plant pot` | `5354` | 1 | Valid item | Kept |
| `Fire rune` | `554` | 2 | Valid item | Kept |
| `Fish food` | `272` | 1 | Valid item | Kept |
| `Fishbowl` | `6668` | 2 | Valid item | Kept |
| `Fishing bait` | `313` | 4 | Valid item | Kept |
| `Fishing rod` | `307` | 4 | Valid item | Kept |
| `Fruit blast` | `2084` | 2 | Valid item | Kept |
| `Fur` | `6814` | 1 | Valid item | Kept |
| `Gardening trowel` | `5325` | 1 | Valid item | Kept |
| `Garlic` | `1550` | 1 | Valid item | Kept |
| `Garlic powder` | `4668` | 1 | Valid item | Kept |
| `Gas mask` | `1506` | 2 | Valid item | Kept |
| `Ghostspeak amulet` | `552` | 12 | Valid item | Kept |
| `Glarial's pebble` | `294` | 1 | Valid item | Kept |
| `Glassblowing pipe` | `1785` | 2 | Valid item | Kept |
| `Goblin mail` | `288` | 2 | Valid item | Kept |
| `Gold bar` | `2357` | 4 | Valid item | Kept |
| `Goutweed` | `3261` | 2 | Valid item | Kept |
| `Grain` | `1947` | 1 | Valid item | Kept |
| `Grapes` | `1987` | 1 | Valid item | Kept |
| `Greenman's ale` | `1909` | 2 | Valid item | Kept |
| `Grey wolf fur` | `958` | 1 | Valid item | Kept |
| `Guam leaf` | `249` | 2 | Valid item | Kept |
| `Hammer` | `2347` | 40 | Valid item | Kept |
| `Hard leather` | `1743` | 1 | Valid item | Kept |
| `Harpoon` | `311` | 1 | Valid item | Kept |
| `Harralander` | `255` | 1 | Valid item | Kept |
| `Holy symbol` | `1718` | 2 | Valid item | Kept |
| `Ice cooler` | `6696` | 1 | Valid item | Kept |
| `Ice gloves` | `1580` | 2 | Valid item | Kept |
| `Insulated boots` | `7159` | 1 | Valid item | Kept |
| `Iron bar` | `2351` | 7 | Valid item | Kept |
| `Iron chainbody` | `1101` | 3 | Valid item | Kept |
| `Iron ore` | `440` | 1 | Valid item | Kept |
| `Iron spit` | `7225` | 2 | Valid item | Kept |
| `Ivandis flail` | `22398` | 2 | Valid item | Kept |
| `Jade` | `1611` | 2 | Valid item | Kept |
| `Jangerberries` | `247` | 1 | Valid item | Kept |
| `Jerboa tail` | `29166` | 1 | Valid item | Kept |
| `Jogre bones` | `3125` | 1 | Valid item | Kept |
| `Jug of vinegar` | `7810` | 1 | Valid item | Kept |
| `Jug of water` | `1937` | 1 | Valid item | Kept |
| `Karamjan monkey greegree` | `4031` | 1 | Valid item | Kept |
| `Karamjan rum` | `431` | 2 | Valid item | Kept |
| `Kebab` | `1971` | 1 | Valid item | Kept |
| `Keg of beer` | `3801` | 1 | Valid item | Kept |
| `Key` | `275` | 2 | Valid item | Kept |
| `Kharidian headpiece` | `4591` | 1 | Valid item | Kept |
| `Knife` | `946` | 27 | Valid item | Kept |
| `Lantern lens` | `4542` | 2 | Valid item | Kept |
| `Lava rune` | `4699` | 1 | Valid item | Kept |
| `Law rune` | `563` | 2 | Valid item | Kept |
| `Leather` | `1741` | 3 | Valid item | Kept |
| `Leather gloves` | `1059` | 2 | Valid item | Kept |
| `Lemon` | `2102` | 1 | Valid item | Kept |
| `Limestone` | `3211` | 1 | Valid item | Kept |
| `Limpwurt root` | `225` | 1 | Valid item | Kept |
| `Linen` | `4684` | 1 | Valid item | Kept |
| `Lit candle` | `33` | 1 | Valid item | Kept |
| `Lobster pot` | `301` | 1 | Valid item | Kept |
| `Lockpick` | `1523` | 3 | Valid item | Kept |
| `Logs` | `1511` | 14 | Valid item | Kept |
| `Lunar bar` | `9077` | 1 | Valid item | Kept |
| `M'speak amulet` | `4021` | 3 | Valid item | Kept |
| `Machete` | `975` | 4 | Valid item | Kept |
| `Magic logs` | `1513` | 2 | Valid item | Kept |
| `Mahogany plank` | `8782` | 2 | Valid item | Kept |
| `Maple logs` | `1517` | 4 | Valid item | Kept |
| `Marigold seed` | `5096` | 1 | Valid item | Kept |
| `Marrentill` | `251` | 2 | Valid item | Kept |
| `Marrentill potion (unf)` | `93` | 1 | Valid item | Kept |
| `Mind rune` | `558` | 1 | Valid item | Kept |
| `Mind talisman` | `1448` | 1 | Valid item | Kept |
| `Mirror shield` | `4156` | 2 | Valid item | Kept |
| `Mist rune` | `4695` | 1 | Valid item | Kept |
| `Mith grapple` | `9419` | 3 | Valid item | Kept |
| `Mithril 2h sword` | `1315` | 1 | Valid item | Kept |
| `Mithril axe` | `1355` | 1 | Valid item | Kept |
| `Mithril bar` | `2359` | 1 | Valid item | Kept |
| `Molten glass` | `1775` | 7 | Valid item | Kept |
| `Monkey bones` | `3183` | 1 | Valid item | Kept |
| `Monkey nuts` | `4012` | 2 | Valid item | Kept |
| `Monkey talisman` | `4023` | 1 | Valid item | Kept |
| `Mort myre fungus` | `2970` | 2 | Valid item | Kept |
| `Mud rune` | `4698` | 1 | Valid item | Kept |
| `Nature rune` | `561` | 1 | Valid item | Kept |
| `Necklace mould` | `1597` | 1 | Valid item | Kept |
| `Needle` | `1733` | 7 | Valid item | Kept |
| `Neitiznot shield` | `10826` | 1 | Valid item | Kept |
| `Nettle tea` | `4239` | 1 | Valid item | Kept |
| `Nettle-water` | `4237` | 1 | Valid item | Kept |
| `Nettles` | `4241` | 2 | Valid item | Kept |
| `Ninja monkey greegree` | `4024` | 1 | Valid item | Kept |
| `Nuff's certificate` | `9025` | 1 | Valid item | Kept |
| `Oak logs` | `1521` | 5 | Valid item | Kept |
| `Oak longbow` | `845` | 1 | Valid item | Kept |
| `Oak plank` | `8778` | 2 | Valid item | Kept |
| `Oak shield` | `22251` | 1 | Valid item | Kept |
| `Ogre bellows` | `2871` | 3 | Valid item | Kept |
| `Ogre bow` | `2883` | 1 | Valid item | Kept |
| `Onion` | `1957` | 3 | Valid item | Kept |
| `Onion seed` | `5319` | 1 | Valid item | Kept |
| `Opal` | `1609` | 3 | Valid item | Kept |
| `Orange` | `2108` | 2 | Valid item | Kept |
| `Orange dye` | `1769` | 2 | Valid item | Kept |
| `Orange slices` | `2112` | 1 | Valid item | Kept |
| `Panning tray` | `677` | 1 | Valid item | Kept |
| `Papyrus` | `970` | 3 | Valid item | Kept |
| `Pestle and mortar` | `233` | 21 | Valid item | Kept |
| `Pet rock` | `3695` | 1 | Valid item | Kept |
| `Phoenix feather` | `4621` | 1 | Valid item | Kept |
| `Pigeon cage` | `424` | 1 | Valid item | Kept |
| `Pineapple chunks` | `2116` | 1 | Valid item | Kept |
| `Pink dye` | `6955` | 1 | Valid item | Kept |
| `Pink skirt` | `1013` | 1 | Valid item | Kept |
| `Plank` | `960` | 14 | Valid item | Kept |
| `Plant cure` | `6036` | 2 | Valid item | Kept |
| `Poison` | `273` | 1 | Valid item | Kept |
| `Polished buttons` | `10496` | 1 | Valid item | Kept |
| `Pot` | `1931` | 6 | Valid item | Kept |
| `Pot of cornflour` | `7468` | 2 | Valid item | Kept |
| `Pot of cream` | `2130` | 2 | Valid item | Kept |
| `Pot of flour` | `1933` | 6 | Valid item | Kept |
| `Pot of weeds` | `6771` | 1 | Valid item | Kept |
| `Potato` | `1942` | 2 | Valid item | Kept |
| `Potato seed` | `5318` | 1 | Valid item | Kept |
| `Pure essence` | `7936` | 1 | Valid item | Kept |
| `Purple dye` | `1773` | 3 | Valid item | Kept |
| `Rake` | `5341` | 6 | Valid item | Kept |
| `Ranarr potion (unf)` | `99` | 1 | Valid item | Kept |
| `Rat's tail` | `300` | 1 | Valid item | Kept |
| `Raw bear meat` | `2136` | 1 | Valid item | Kept |
| `Raw beef` | `2132` | 1 | Valid item | Kept |
| `Raw chicken` | `2138` | 4 | Valid item | Kept |
| `Raw chompy` | `2876` | 2 | Valid item | Kept |
| `Raw cod` | `341` | 3 | Valid item | Kept |
| `Raw mackerel` | `353` | 1 | Valid item | Kept |
| `Raw rat meat` | `2134` | 1 | Valid item | Kept |
| `Raw sardine` | `327` | 1 | Valid item | Kept |
| `Raw sea turtle` | `395` | 1 | Valid item | Kept |
| `Raw slimy eel` | `3379` | 1 | Valid item | Kept |
| `Raw tuna` | `359` | 1 | Valid item | Kept |
| `Red bead` | `1470` | 1 | Valid item | Kept |
| `Red dye` | `1763` | 4 | Valid item | Kept |
| `Red hot sauce` | `4610` | 1 | Valid item | Kept |
| `Red spiders' eggs` | `223` | 1 | Valid item | Kept |
| `Red topaz` | `1613` | 2 | Valid item | Kept |
| `Red vine worm` | `25` | 1 | Valid item | Kept |
| `Redberries` | `1951` | 2 | Valid item | Kept |
| `Redberry pie` | `2325` | 3 | Valid item | Kept |
| `Ring mould` | `1592` | 1 | Valid item | Kept |
| `Ring of Charos` | `4202` | 3 | Valid item | Kept |
| `Ring of life` | `2570` | 1 | Valid item | Kept |
| `Ring of visibility` | `4657` | 4 | Valid item | Kept |
| `Roe` | `11324` | 1 | Valid item | Kept |
| `Rope` | `954` | 28 | Valid item | Kept |
| `Rotten apple` | `1984` | 1 | Valid item | Kept |
| `Rotten tomato` | `2518` | 2 | Valid item | Kept |
| `Ruby` | `1603` | 3 | Valid item | Kept |
| `Rune essence` | `1436` | 1 | Valid item | Kept |
| `Runite bar` | `2363` | 1 | Valid item | Kept |
| `Salmon` | `329` | 1 | Valid item | Kept |
| `Sapphire` | `1607` | 3 | Valid item | Kept |
| `Sapphire amulet` | `1694` | 1 | Valid item | Kept |
| `Sapphire lantern` | `4700` | 1 | Valid item | Kept |
| `Saw` | `8794` | 11 | Valid item | Kept |
| `Seal of passage` | `9083` | 3 | Valid item | Kept |
| `Seaweed` | `401` | 1 | Valid item | Kept |
| `Secateurs` | `5329` | 4 | Valid item | Kept |
| `Seed dibber` | `5343` | 8 | Valid item | Kept |
| `Shantay pass` | `1854` | 1 | Valid item | Kept |
| `Shears` | `1735` | 1 | Valid item | Kept |
| `Shrimps` | `315` | 1 | Valid item | Kept |
| `Signed oak bow` | `4236` | 1 | Valid item | Kept |
| `Silk` | `950` | 6 | Valid item | Kept |
| `Silver bar` | `2355` | 4 | Valid item | Kept |
| `Silver sickle` | `2961` | 3 | Valid item | Kept |
| `Silverlight` | `2402` | 1 | Valid item | Kept |
| `Sliced banana` | `3162` | 1 | Valid item | Kept |
| `Small fishing net` | `303` | 2 | Valid item | Kept |
| `Snake basket` | `4606` | 1 | Valid item | Kept |
| `Snake charm` | `4605` | 2 | Valid item | Kept |
| `Snake weed` | `1526` | 1 | Valid item | Kept |
| `Snapdragon seed` | `5300` | 1 | Valid item | Kept |
| `Snape grass` | `231` | 2 | Valid item | Kept |
| `Soul rune` | `566` | 2 | Valid item | Kept |
| `Spade` | `952` | 29 | Valid item | Kept |
| `Specimen brush` | `670` | 2 | Valid item | Kept |
| `Specimen jar` | `669` | 1 | Valid item | Kept |
| `Spice` | `2007` | 3 | Valid item | Kept |
| `Spiked boots` | `3107` | 1 | Valid item | Kept |
| `Split log` | `10812` | 1 | Valid item | Kept |
| `Staff` | `1379` | 1 | Valid item | Kept |
| `Stake` | `1549` | 1 | Valid item | Kept |
| `Steel bar` | `2353` | 4 | Valid item | Kept |
| `Steel chainbody` | `1105` | 1 | Valid item | Kept |
| `Steel dagger` | `1207` | 1 | Valid item | Kept |
| `Steel full helm` | `1157` | 1 | Valid item | Kept |
| `Steel longsword` | `1295` | 1 | Valid item | Kept |
| `Steel mace` | `1424` | 1 | Valid item | Kept |
| `Steel med helm` | `1141` | 1 | Valid item | Kept |
| `Steel nails` | `1539` | 4 | Valid item | Kept |
| `Steel platebody` | `1119` | 1 | Valid item | Kept |
| `Steel platelegs` | `1069` | 2 | Valid item | Kept |
| `Steel sword` | `1281` | 1 | Valid item | Kept |
| `Steel warhammer` | `1339` | 1 | Valid item | Kept |
| `Stew` | `2003` | 3 | Valid item | Kept |
| `Strange implement` | `4619` | 1 | Valid item | Kept |
| `Strip of cloth` | `3224` | 1 | Valid item | Kept |
| `Swamp paste` | `1941` | 4 | Valid item | Kept |
| `Swamp tar` | `1939` | 4 | Valid item | Kept |
| `Sweetcorn` | `5986` | 1 | Valid item | Kept |
| `Swordfish` | `373` | 1 | Valid item | Kept |
| `Thread` | `1734` | 3 | Valid item | Kept |
| `Tinderbox` | `590` | 38 | Valid item | Kept |
| `Toad crunchies` | `2217` | 1 | Valid item | Kept |
| `Toadflax potion (unf)` | `3002` | 1 | Valid item | Kept |
| `Tomato` | `1982` | 1 | Valid item | Kept |
| `Trowel` | `676` | 2 | Valid item | Kept |
| `Tuna` | `361` | 1 | Valid item | Kept |
| `Unfired bowl` | `1791` | 1 | Valid item | Kept |
| `Unicorn horn dust` | `235` | 1 | Valid item | Kept |
| `Unpowered orb` | `567` | 1 | Valid item | Kept |
| `Vial` | `229` | 3 | Valid item | Kept |
| `Vial of water` | `227` | 5 | Valid item | Kept |
| `Vodka` | `2015` | 2 | Valid item | Kept |
| `Volcanic sulphur` | `13571` | 1 | Valid item | Kept |
| `Water rune` | `555` | 4 | Valid item | Kept |
| `Watering can` | `5331` | 2 | Valid item | Kept |
| `Wax` | `4085` | 1 | Valid item | Kept |
| `White apron` | `1005` | 1 | Valid item | Kept |
| `White bead` | `1476` | 1 | Valid item | Kept |
| `White berries` | `239` | 1 | Valid item | Kept |
| `Willow branch` | `5933` | 1 | Valid item | Kept |
| `Willow logs` | `1519` | 2 | Valid item | Kept |
| `Willow longbow` | `847` | 1 | Valid item | Kept |
| `Wine of Zamorak` | `245` | 1 | Valid item | Kept |
| `Wizard's mind bomb` | `1907` | 2 | Valid item | Kept |
| `Wolf bones` | `2859` | 1 | Valid item | Kept |
| `Wooden cat` | `10891` | 1 | Valid item | Kept |
| `Wool` | `1737` | 2 | Valid item | Kept |
| `Yellow bead` | `1472` | 1 | Valid item | Kept |
| `Yellow dye` | `1765` | 5 | Valid item | Kept |
