# Compliance notes: menus and widgets

Checked against the Jagex third-party client rules and the RuneLite rejected-features list. Preflight flags these APIs; each use is allowed, with precedent.

| Use | Where | Verdict | Precedent |
|---|---|---|---|
| Reorders ground-item "Take" entries so a still-needed item is the left-click. Removes and adds nothing. | `QuestRoutePlugin.java` (`client.setMenuEntries`) | Allowed | Base client Ground Items plugin calls `setMenuEntries` and `setDeprioritized`; Menu Entry Swapper does the same |
| Rearranges the bank's own item widgets and rebuilds their Withdraw actions, so they withdraw like any bank slot | `BankTabLayout.java` | Allowed | Quest Helper's bank tab uses the same technique. The banned click-zone moves are 3D, combat, inventory, equipment and spellbook; the bank is not on that list |
| Reads which mouse button was clicked on its own Swing panel | `QuestRoutePanel.java` | Not input injection | Plain Swing listener on the plugin's own panel |

Non-ASCII glyphs in shipped strings are covered by `HubRulesTest`, which passes.
