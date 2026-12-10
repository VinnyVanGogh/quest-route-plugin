# PluginMessage contract: Quest Route to Combat & Skilling Vitals

Quest Route (QR) sends one message to Combat & Skilling Vitals (CV) over RuneLite's `EventBus`. This file is the contract. A copy of it belongs in the CV repo as `docs/messages.md`; keep the two identical.

## Sender (QR): `VitalsGoalBridge`

Source: `src/main/java/com/vinnyvangogh/questroute/VitalsGoalBridge.java`. Test: `VitalsGoalBridgeTest`.

| Field | Value |
| --- | --- |
| Namespace | `combat-vitals` (CV's `internalName`) |
| Name | `goal` |
| Data | `Map<String,Object>` with `skill` (`String`) and `level` (`Integer`) |
| Skill value | `SkillPlan#skill()`, a plain `String`. The panel shows it as `Attack 75`, so it reads as the title-case game name. Its exact casing is not enforced in QR, so the receiver must match ignoring case. |
| Level value | 1 to 99 (`CombatStats.MIN_LEVEL` to `MAX_LEVEL`). QR never sends anything outside it. |
| Thread | Posted on the client thread through `ShortestPathBridge.clientThreadEventPoster`. |
| Gate | QR posts only if a plugin whose class is `com.vinnyvangogh.combatvitals.CombatVitalsPlugin` is loaded and enabled. |

Example: `new PluginMessage("combat-vitals", "goal", Map.of("skill", "Attack", "level", 75))`.

## Receiver (CV): required behaviour

CV must have an `@Subscribe` method taking `PluginMessage` on `CombatVitalsPlugin`. At `origin/main` (2a18f211) it has none, so the message is dropped and "Sent to Vitals" in QR is false confirmation.

On a message where `getNamespace()` equals `"combat-vitals"` and `getName()` equals `"goal"`:

1. Read `skill` as a `String` and `level` as a `Number` (`intValue()`). Ignore the message if either is missing or of another type.
2. Match `skill` to a `net.runelite.api.Skill` by `getName()`, ignoring case. Ignore an unknown name. Ignore `Overall`.
3. Ignore a level outside 1 to 99.
4. Add a skill-level goal: `GoalBook#addSkill(skill, true, XP-for-level, now)` (the book keeps level goals as `Goal.Type.SKILL_LEVEL`; check what `target` holds for that type in `Goal`).
5. Do not add a duplicate: an unmet `SKILL_LEVEL` goal for the same skill with the same target is a no-op.
6. Run the book change on the client thread, then call `goalsChanged()` so the Goals page redraws.
7. If the goal is already met, it is stored as reached and not announced (as `GoalBook#add` does today).

## Tests the receiver needs (write first)

- QR's exact payload (`"Attack"`, `75`) adds one `SKILL_LEVEL` goal on `Attack`.
- A second identical message adds no second goal.
- Wrong namespace, wrong name, missing keys, wrong types, unknown skill, `Overall`, level 0 and level 100 each add nothing.
- A `Long` or `Double` level (as Gson can produce) is accepted.

## Out of scope

The CV goals overlay and the safe-to-train warning inside the XP buffer (the Board's follow-up). QR's panel layout (RUNELITE-761).
