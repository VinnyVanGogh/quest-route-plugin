# Quest Route for RuneLite

**The plan, inside the game.** One shop run for every quest item, shopkeepers
calling out when you pass something you need, your route and what it costs at a
glance, and a warning before a build rule ends the account.

> **Name.** This plugin was called *questpath* during development. That name is
> taken on the Plugin Hub by another author's plugin, so it ships as **Quest
> Route**.

> **Early development.** Most overlays are opt-in, and features marked
> *(in progress)* are partly built or next up.

![In-game: walking past Horvik's Armour Shop in Varrock, which calls out that it stocks a steel chainbody you still need](docs/images/passing-a-shop.png)

Walking past **Horvik's Armour Shop** in Varrock. It calls out "Oi! Steel
chainbody, over here!" over the shop, and the same line lands in chat.

---

## Why it exists

Most quest tools check whether you *meet* a quest's requirements. This one also
checks whether the quest, or anything it depends on, would push a skill past a
cap you're holding on purpose — the question a pure or a restricted account
actually has.

For an ironman it removes the chore around every quest: gathering. Instead of a
side quest before the quest, you get one list for your whole plan, one trip to
collect it, and a shout when you walk past something on it.

**It runs entirely on your computer.** The plugin ships its own copy of the
quest graph and planner, tested against 218 reference quest verdicts. It makes
no network requests of its own.

First run, a sidebar setup asks your account type and which quests to route,
then shows the route; it is saved per account in RuneLite's own configuration. See
[docs/try-it-without-a-server.md](docs/try-it-without-a-server.md).

---

## The shop run

1. **One list for the whole plan.** One total per item across every quest on
   your route, counted against bank, inventory and what you're wearing (plus
   Group Ironman storage once you or a party member has opened it).
2. **Send it to Shortest Path.** One button builds the trip, nearest stop first,
   with items sold in the same place grouped together. Shortest Path draws the
   path and tells you where to teleport.
3. **Only places you can get to.** Guilds and quest-locked towns you can't enter
   are skipped. If no shop you can reach sells an item, the route chains its
   recipe (missing ingredients first, then the nearest furnace, range or anvil)
   or sends you to a monster drop you have the Slayer and combat levels for —
   never a boss or a Slayer-locked monster.
4. **Shopkeepers shout as you pass.** Come within 16 tiles of a shop stocking
   something you still need and it calls out (and speaks every still-needed item
   that shop sells, with a "Say again" button on the active stop), even if it
   isn't your next stop.
5. **The trip moves itself on.** When the last one lands in your bags, the route
   jumps to the next stop and chat says where. Skip an item and it goes to the
   back, with a restore button.

![In-game: the Shortest Path line leading to a Lumbridge Home Teleport, with the shop route overlay naming the next stop](docs/images/shop-route-teleport.png)

Shortest Path draws the line and marks the **Lumbridge Home Teleport**. The
overlay's next stop here is a monster drop — a Lantern lens from a Wall beast —
and the Items tab holds the trip's buttons and the 17 items skipped this trip.

---

## Items, wherever you're standing

**Shops.** Stock your quests still need is outlined, with how many to buy above
each slot. Hover to see which quest wants it.

![A shop with a needed item outlined and a tooltip naming the quest it is for](docs/images/shop-open.png)

**Bank.** A Quest Route button in the bank title bar turns the bank into a quest
tab: Ran out, Still needed, Ready to withdraw. Everything stays withdrawable,
and the "Needed from your bank" overlay sits beside it.

![The bank switched to the plugin's own tab, grouped into Ran out and Still needed, with a tooltip showing the quest a missing item is for alongside the Needed from your bank overlay](docs/images/bank-tab.png)

**Ground.** Needed items lying within 15 tiles are outlined with how many you
still need and which quests want them, marked with a bouncing arrow and a
spoken `"<item> nearby"` call-out once per spawn within the floor-item radius,
and left-clicking picks them up before the tile's other items.

![Ashes on the ground outlined, reading 2 of 3 for Shades of Mort'ton and Desert Treasure I](docs/images/ground-items.png)

**On the go.** "Get while you're here" lists items you can pick up during your
next few route quests that another quest also needs. Finish collecting one and a
note can float up over the shopkeeper.

**Grand Exchange.** For mains, and hidden automatically on every ironman
account. The GE item search grows a buy-list button, and the list opens in place
of the search results, so the next thing to buy is one click rather than a name
you have to remember. Clicking an item in the sidebar's Grand Exchange list
shows just that item the same way. Nothing is ever typed into the search box.

![The buy list open inside the Grand Exchange item search, listing Steel full helm, Steel platebody and Steel platelegs, with a tooltip over the one about to be selected](docs/images/ge-buy-list.png)

An overlay follows the whole trip while the offers run: what's next, what's
queued, what's still left, and what the GE can't sell you at all. Progress counts
against what you *need* rather than the size of the offer, so ten of something a
quest wants one of reads "10 of 1" instead of a tidy "10 of 10" that would hide
nine items sitting in the collection box.

![The Grand Exchange overlay beside eight running buy offers, listing Next, Queued, Left, and four items not sold here](docs/images/ge-tracker.png)

**Recommended items, if you want them.** Every quest page also lists what the
wiki *recommends* bringing — Camelot teleports, antipoison, a few hundred coins
— and on a main those are things you buy rather than walk for. One toggle
(off by default, in the Items tab and in Settings) adds them to the Grand
Exchange list and the shop route, in their own section after the required
items so the required list never changes. A recommended teleport can be
listed as the tablet or as the runes to cast it (Camelot: 5 air, 1 law), your
choice; runes are only offered when your Magic level can cast the spell.
Recommended coins are never a buy line — they show as a balance to bring.
This needs a quest graph that carries recommended items (version 13); on an
older graph the panel says so rather than showing an empty section.

Collect, and every item the trip has now fully covered says so in chat, naming
the quest that wanted it.

![Eight chat lines reading "you now have all 1 Adamant seeds -- for Song of the Elves" and similar, one per collected item](docs/images/ge-collected.png)

---

## The sidebar

Above the six tabs sit **Account setup**, **What's new**, and a collapsible
**Quick settings** bar for the most-used toggles.

Where the Quest Route icon sits in RuneLite's sidebar is set by
`questroute.sidebarPosition` (Sidebar position in the plugin's config panel,
-99 to 99, default 7; lower numbers sit higher). Changing it moves the icon
straight away.

After an update, the release notes appear on screen as an overlay that stays
for two minutes (Shift + right-click to dismiss); the **What's new** button brings it back.

![The What's new overlay listing the release notes, with a Shift + right-click to dismiss hint](docs/images/whats-new.png)

| Tab | What it holds |
|---|---|
| **Combat** | Combat level and progress, locked gear with live max hits, the free Ranged/Magic ceiling, what the next combat level costs per stat in exact XP, and your build rules |
| **Skills** | What a level costs: XP from quests now, later, or never on this build, and what's left to train |
| **Quests** | Next on your route with progress, your whole route in order, "Still needs work", "Start, never finish", every quest's verdict, searchable, and the Diaries view |
| **Items** | Get while you're here, the shop route buttons, skipped items, and everything you need counted against what you hold |
| **Group** | Party members and their quest counts, quests you can do together next, quests that break a member's build, per-quest item split with hand-overs, party-wide Shopping Run, and quests done by only some of the group |
| **View** | Every setting, grouped and readable, instead of a 225px config column |

<details>
<summary>Screenshots of the sidebar</summary>

**Account setup**

![Account setup: choose your account type, which quests to route, and a named build preset or per-skill limits](docs/images/setup.png)

**Combat**

![The Combat tab: combat level, locked gear with max hits, free ceiling, cost of the next combat level, and build rules](docs/images/combat-tab.png)

**Skills**

![The Skills tab: what a level costs, with ready now, after more work, and off-the-table quests](docs/images/skills-tab.png)

**Quests**

![The Quests tab: next on your route and the route in order](docs/images/quests-tab.png)

**Quests — Diaries**

![The Quests tab switched to Diaries, listing each area's achievement diary](docs/images/quests-diary-list.png)

**Items**

![The Items tab: get while you are here, shop route buttons, and everything you need](docs/images/items-tab.png)

**Group**

![The Group tab: quests you can do together next, quests that break a member's build, and who brings what](docs/images/group-tab.png)

**View**

![The View tab: party toggles, shared display settings, overlays, and extras](docs/images/view-tab.png)

</details>

---

## Quests, diaries and combat

- **Next on your route.** An overlay you can leave on: the next quest, a
  progress bar, and a preview of what's after it.
- **Quest Helper.** Not in this version. Starting quests in Quest Helper comes
  back once Quest Helper accepts a start request from other plugins
  ([quest-helper#2756](https://github.com/Zoinkwiz/quest-helper/pull/2756)).
  Quest Route works the same with or without Quest Helper installed.
- **Quest warning.** Start a quest you can't finish yet and a dismissable
  popup (plus a chat line) lists what's missing: quest points, prerequisite
  quests, and levels, noting where a boost covers a gap. It reads the game's
  own quest state, and also listens for Quest Helper's "selected quest"
  message once Quest Helper sends one
  ([quest-helper#2846](https://github.com/Zoinkwiz/quest-helper/pull/2846)).
  Warns only; it never blocks anything. Off switch and "don't warn again for
  this quest" are in the config and the popup's Shift + right-click menu.
- **Diary journal.** Every achievement diary task, by area and tier, on the
  Quests tab, with a Quests / Diaries / All filter. A task list only: diary
  progress is not tracked.
- **Combat maths.** What each stat would cost to buy the next combat level, in
  real XP, cheapest first — on a pure, one Strength level is a week of work and
  one Defence level can end the build.
- **Locked gear.** Save a loadout and see its melee, ranged and magic max hit at
  your live levels, with style, prayer, spell, melee strength potion, the next
  level that raises each max hit, and what prayer and potion each contribute.
- **Build rules.** How much room is left before a rule breaks, editable per
  account in the sidebar. No-XP and hard caps
  escalate as you close in; soft caps and goals never do.
- **Lamp advisor.** When an experience lamp or tome opens, blocked or unavailable
  skills are greyed out, the top three targets are boxed, and hovering any skill
  explains why.

![Experience lamp window with unavailable skills greyed out, the top target boxed in green, and two runners-up in orange](docs/images/lamp-locked.png)

---

What ships in the bundle: 314 shops, 125 monster drop locations, 205 quest start
points, and 492 diary tasks with 376 of them placed on the map.

---

## Questing as a group

For Group Ironman teams, or anyone questing together in a RuneLite party. It
uses RuneLite's own Party service only: no third party, no uploads.

- **Off by default.** Turn on "Share with my party" (View tab → Party, or the
  "Group (party)" config section). While it is off this client sends nothing.
  Turning it off sends one "forget me" message that carries no account data.
- **What is shared:** finished and started quests, levels, experience, your
  build rules, your active route, your account type, counts of items that some
  quest asks for, and (for Group Ironmen, once opened) quest items in Group
  Ironman storage, refreshed on a 5-minute heartbeat. Never the rest of your
  bank, and never another player's data. You only see what other members chose
  to send.
- **The Group tab** lists each member and how many quests they've done, then:
  - **Do together next:** quests nobody has done that every member can start
    now.
  - **Breaks someone's build:** quests everyone could start, except that they
    would give a capped member XP they don't want, or need a level above that
    member's cap. For example, "Bob: 18,650 Defence xp (capped at 1)". It uses
    the same build-rule check as the Quests tab.
  - **Who brings what:** pick a group quest. Each member needs their own copy
    of every item, so spares get handed over before anything is bought. Members
    who shared no item counts show as unknown, not as owning nothing. Group
    storage is not counted here; Shopping Run below counts it.
  - **Shopping Run:** what the whole party still has to get across each
    member's active route (or every unfinished quest their build allows when
    they have none), spending each member's own holding first, then tradeable
    spares between members who can trade, then Group Ironman storage once from
    the freshest snapshot. Lists where you can get each remaining item (Grand
    Exchange for normal accounts, reachable shops and monster drops for
    ironmen), filters by quest, member, or still-needed items, and sends the
    group's reachable shops to Shortest Path. An optional "Group needs in shop
    alerts" toggle (off by default) adds the party's remaining needs to the
    near-shop chat call-out once per visit.
  - **Done by some of you:** who has finished a quest and who still needs it.
- Party members on a Quest Route version that sends a different message shape
  are listed as "other version". They are never shown as having done nothing.

---

## Building

```bash
./gradlew build          # compile and test
./gradlew run            # launch a developer client with the plugin loaded
```

Dev builds compile and run against the newest RuneLite release
(`latest.release`), re-checked against repo.runelite.net on every build, so the
developer client and the Plugin Hub plugins it loads are always current. The
build prints which client it resolved (`RuneLite client: <version>`) before
`test` and `run`. A RuneLite release can therefore break the build on a day
nothing here changed; to compare against a known version, pin it for one
invocation:

```bash
./gradlew build -PruneLiteVersion=1.13.6
```

`--offline` still works from Gradle's cache. None of this reaches users: the
Plugin Hub replaces `build.gradle` at submission.

The build targets Java 11 bytecode. To log in to the development client, follow
[Using Jagex Accounts](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts).

The planner here is a port of the Go one, and the two must agree:
`PlannerVectorsTest` checks all 218 verdicts against vectors exported from it.
When it goes red, the answer is to close the gap — never to re-export
the vectors, which writes the bug down as the expected result.

---

## Licence

BSD 2-Clause. See [LICENSE](LICENSE).

### Data attribution

The bundled quest graph (quest requirements, rewards and items), shop stock,
monster drops and diary tasks are derived from the
[Old School RuneScape Wiki](https://oldschool.runescape.wiki/), whose text is
available under [CC BY-NC-SA 3.0](https://creativecommons.org/licenses/by-nc-sa/3.0/).
That data keeps its CC BY-NC-SA licence; the BSD 2-Clause licence above covers
the plugin's source code. Quest Route is not affiliated with or endorsed by
Jagex Ltd or the OSRS Wiki.
