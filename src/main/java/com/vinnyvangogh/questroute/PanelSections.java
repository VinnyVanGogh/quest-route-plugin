package com.vinnyvangogh.questroute;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;


/**
 * Every section the sidebar will carry, and what is behind each one today.
 *
 * The panel shows all of them from the start rather than growing one at a
 * time. A section that is not built yet says so in those words — not "no
 * data", not an empty list, and never a plausible-looking placeholder number.
 * Someone reading this panel has to be able to tell "questpath does not know"
 * from "questpath has not been taught this yet", because the first is
 * something to fix in the app and the second is something to wait for.
 *
 * Every section is LIVE as of the bundled quest graph landing (see
 * docs/questpath-plugin-plan.md in the Go repo): NEXT_QUEST and QUEST_BROWSER
 * were the last two waiting on it. A future section that is not built yet
 * still says so in those words here rather than rendering an empty state.
 */
@Getter(AccessLevel.PACKAGE)
@Accessors(fluent = true)
enum PanelSections
{
	COMBAT(Tab.COMBAT, "Combat"),
	LOCKED_GEAR(Tab.COMBAT, "Locked gear"),
	CEILING(Tab.COMBAT, "Free Ranged / Magic"),
	COST(Tab.COMBAT, "Cost of the next combat level"),
	BUILD_RULES(Tab.COMBAT, "Build rules"),
	SKILL_PLAN(Tab.SKILLS, "What a level costs"),
	NEXT_QUEST(Tab.QUESTS, "Next on your route"),
	QUEST_VERDICT(Tab.QUESTS, "Can I do this quest?"),
	ITEMS(Tab.ITEMS, "Quest items"),
	QUEST_BROWSER(Tab.QUESTS, "Quest browser"),
	ROUTE_OUTSTANDING(Tab.QUESTS, "Still needs work"),
	DIARY_JOURNAL(Tab.QUESTS, "Diary journal"),
	OVERLAY_SETTINGS(Tab.VIEW, "Overlays"),
	GROUP_MEMBERS(Tab.GROUP, "Your group"),
	GROUP_TOGETHER(Tab.GROUP, "Do together next"),
	GROUP_FLAGGED(Tab.GROUP, "Breaks someone's build"),
	GROUP_ITEMS(Tab.GROUP, "Who brings what"),
	GROUP_SHOPPING(Tab.GROUP, "Shopping Run"),
	GROUP_DONE_BY_SOME(Tab.GROUP, "Done by some of you");

	/**
	 * Which tab a section lives under.
	 *
	 * Grouped rather than one tab per section: the sidebar is 225px wide, and
	 * nine tabs would each be four characters of unreadable label. The
	 * groupings are by the question being asked, not by what happens to be
	 * built — "can I do this quest", "what is next", and "show me every quest"
	 * are three views of one thing.
	 */
	@Getter(AccessLevel.PACKAGE)
	@Accessors(fluent = true)
	@RequiredArgsConstructor
	enum Tab
	{
		COMBAT("Combat", 775),
		SKILLS("Skills", 1197),
		QUESTS("Quests", 776),
		ITEMS("Items", 777),
		GROUP("Group", 781),
		VIEW("View", 785);

		private final String label;
		private final int sprite;
	}

	enum Status
	{
		/** Built, showing real data. */
		LIVE,
		/** Planned, not written. Says so rather than rendering an empty state. */
		NOT_BUILT
	}

	private final Tab tab;
	private final String title;
	private final Status status;
	private final String plan;

	PanelSections(Tab tab, String title)
	{
		this(tab, title, Status.LIVE, null);
	}

	PanelSections(Tab tab, String title, Status status, String plan)
	{
		this.tab = tab;
		this.title = title;
		this.status = status;
		this.plan = plan;
	}
}
