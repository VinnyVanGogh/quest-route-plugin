package com.vinnyvangogh.questroute;

/**
 * Which half of the achievement-diary/quest split the Quests tab shows -- the
 * same shape the in-game quest journal's own Quests/Diaries/All filter
 * already has.
 *
 * <p>{@link QuestRouteConfig#questJournalFilter()} is read by the Quests tab's
 * own section list ({@code QuestRoutePanel}) and by {@link
 * NextQuestOverlay#enabled}. {@code QUESTS} shows the quest route and hides
 * the diary task list; {@code DIARIES} does the reverse; {@code ALL} shows
 * both.
 *
 * <p>See {@code QuestRoutePlugin}'s startup migration for what happens to an
 * existing user's old {@code overlayDiaryRoute} value.
 */
public enum QuestJournalFilter
{
	QUESTS("Quests"),
	DIARIES("Diaries"),
	ALL("All");

	private final String label;

	QuestJournalFilter(String label)
	{
		this.label = label;
	}

	public String label()
	{
		return label;
	}

	/** Whether the quest route -- the panel's quest sections and {@link NextQuestOverlay} -- should show. */
	boolean showsQuests()
	{
		return this != DIARIES;
	}

	/** Whether the panel's diary task list should show. */
	boolean showsDiaries()
	{
		return this != QUESTS;
	}

	/**
	 * What RuneLite's config dropdown shows. It renders an enum by its
	 * toString, so without this the options would read QUESTS/DIARIES/ALL.
	 */
	@Override
	public String toString()
	{
		return label;
	}
}
