package com.vinnyvangogh.questroute;

import com.google.gson.Gson;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * The pure decision behind the Diaries view of the Quests tab: how tasks
 * group into Area &gt; Tier &gt; Task.
 *
 * <p>Fixtures are built with a plain {@code Gson}, never {@link
 * QuestGraph#load}: the bundled {@code quests.json} is a separate concern,
 * and this class only needs the small, package-private model type.
 */
public class DiaryJournalTest
{
	private static final Gson GSON = new Gson();

	private static QuestGraph.DiaryTask task(long tierId, int ordinal, String diaryName, String tier)
	{
		return task(tierId, ordinal, diaryName, tier, "[{\"page_name\":\"Somewhere\",\"x\":1,\"y\":1,\"plane\":0}]");
	}

	private static QuestGraph.DiaryTask task(long tierId, int ordinal, String diaryName, String tier,
		String locationsJson)
	{
		String json = "{\"tier_id\":" + tierId + ",\"ordinal\":" + ordinal
			+ ",\"diary\":\"" + diaryName + "\",\"tier\":\"" + tier + "\",\"text\":\"Do the thing.\""
			+ (locationsJson == null ? "" : ",\"locations\":" + locationsJson) + "}";
		return GSON.fromJson(json, QuestGraph.DiaryTask.class);
	}

	private static DiaryJournal.Entry only(QuestGraph.DiaryTask task)
	{
		return DiaryJournal.group(List.of(task)).get(0).tiers().get(0).entries().get(0);
	}

	/** Every bundled task is listed, though nothing knows the account's progress. */
	@Test
	public void listsTasksWithNoProgressData()
	{
		QuestGraph.DiaryTask first = task(1, 1, "Ardougne", "Easy");
		QuestGraph.DiaryTask second = task(1, 2, "Ardougne", "Easy");

		List<DiaryJournal.Entry> entries =
			DiaryJournal.group(List.of(first, second)).get(0).tiers().get(0).entries();

		assertEquals(2, entries.size());
		assertEquals(first, entries.get(0).task());
		assertEquals(second, entries.get(1).task());
	}

	@Test
	public void noTasksMeansNoAreas()
	{
		assertTrue(DiaryJournal.group(Collections.emptyList()).isEmpty());
		assertTrue(DiaryJournal.group(null).isEmpty());
	}

	/** Areas come back alphabetical, tiers Easy/Medium/Hard/Elite, tasks by ordinal. */
	@Test
	public void groupsAreaThenTierThenOrdinal()
	{
		List<QuestGraph.DiaryTask> tasks = List.of(
			task(2, 2, "Falador", "Easy"),
			task(2, 1, "Falador", "Easy"),
			task(3, 1, "Falador", "Medium"),
			task(1, 1, "Ardougne", "Elite"));

		List<DiaryJournal.Area> areas = DiaryJournal.group(tasks);

		assertEquals(2, areas.size());
		assertEquals("Ardougne", areas.get(0).name());
		assertEquals("Falador", areas.get(1).name());

		DiaryJournal.Area falador = areas.get(1);
		assertEquals(2, falador.tiers().size());
		assertEquals("Easy", falador.tiers().get(0).name());
		assertEquals("Medium", falador.tiers().get(1).name());
		assertEquals(2, falador.tiers().get(0).entries().size());
		assertEquals(1, falador.tiers().get(0).entries().get(0).task().ordinal());
		assertEquals(2, falador.tiers().get(0).entries().get(1).task().ordinal());
	}

	/** A tier name outside Easy/Medium/Hard/Elite sorts after all four rather than being dropped. */
	@Test
	public void anUnrecognisedTierNameSortsAfterTheStandardFour()
	{
		List<QuestGraph.DiaryTask> tasks = List.of(
			task(1, 1, "Ardougne", "Elite"),
			task(2, 1, "Ardougne", "Bonus"));

		List<DiaryJournal.Tier> tiers = DiaryJournal.group(tasks).get(0).tiers();

		assertEquals("Elite", tiers.get(0).name());
		assertEquals("Bonus", tiers.get(1).name());
	}

	/** No locations on the task -- flagged. */
	@Test
	public void aTaskWithNoLocationIsFlagged()
	{
		assertTrue(only(task(1, 1, "Ardougne", "Easy", null)).locationUnknown());
	}

	@Test
	public void aTaskWithALocationIsNotFlagged()
	{
		assertFalse(only(task(1, 1, "Ardougne", "Easy")).locationUnknown());
	}
}
