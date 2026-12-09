Third test build of Quest Route: what your next combat level costs, and which quests your build can do.

**How to run it (Windows)**

1. Download `Run-QuestRoute.cmd` below.
2. Double-click it. If Windows SmartScreen warns about it, click **More info**, then **Run anyway**.
3. The first run downloads Java 11, Gradle, RuneLite and this build's source (a few minutes). Later runs start faster.
4. RuneLite opens with Quest Route loaded. Log in as normal and open the Quest Route sidebar tab.
5. Close RuneLite when you're done; the black window closes with it.

Nothing needs admin rights, and nothing changes system settings. Everything is kept under `%LOCALAPPDATA%\QuestRoute`. Your normal RuneLite plugins and settings are kept.

If you ran test build 2, download this new `Run-QuestRoute.cmd`; the old one keeps building test 2.

**New since test build 2**

- **Renamed to Quest Route everywhere:** the plugin, its internals, and the Group tab's **Shopping Run** all use the Quest Route name now. Settings saved under the old name carry over automatically.
- **What's new on-screen overlay:** update notes now appear in an on-screen overlay for two minutes instead of dumping into game chat (`Shift + right-click` to dismiss). The **What's new** button sits right beside **Account setup** at the top of the sidebar to bring it back anytime.
- **Locked skills and Safe to train:** on the Skills tab, skills set to no XP or already at your cap show greyed out with a lock icon and your rule. Capped and goal skills show a live **Safe to train** XP budget, turning amber when you are getting close and red if quests would push you past your limit.
- **Build rules that save cleanly:** the rule editor no longer resets or closes dropdowns on XP drops, typed levels save reliably, and saving shows clear wrapped confirmation text (such as `Saved: Attack stops at 65` or `Saved: Attack never trains`) without cutting off.
- **Smarter Skills target and Vitals goal button:** the Skills tab target now starts at your rule's cap or goal level (or your current level + 5, up to 99) and updates when you switch skills while keeping any target you type yourself. When **Combat & Skilling Vitals** is installed and enabled, a **Set as Vitals goal** button sends that skill and target straight to Vitals when you click it.
- **Prerequisites first for pinned quests and clearer quest search:** pinning a quest now pulls its unfinished prerequisites to the front of your route automatically, and quest search matches show directly under the search box.
- **Reusable tools counted once:** tools like tinderboxes, hammers, knives, spades, pickaxes, and axes are counted once across your route instead of summed per quest, while consumables stay summed.
- **Free-to-play Grand Exchange and lamp fixes:** on free-to-play worlds, both the GE buy list and sidebar GE list leave members items out, and the experience lamp advisor no longer suggests members skills or skills you have not unlocked.

If it doesn't start, take a screenshot of the black window and send it to me.

This is a test build, not a Plugin Hub release.
