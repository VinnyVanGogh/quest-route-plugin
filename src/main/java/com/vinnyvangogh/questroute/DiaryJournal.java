package com.vinnyvangogh.questroute;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Groups the plugin's own bundled diary tasks into Area &gt; Tier &gt; Task,
 * the same shape the in-game achievement diary journal uses -- the pure
 * decision behind the Diaries view of the Quests tab. It is a task list only:
 * the plugin does not track diary progress.
 *
 * <p>No client, no Swing, no overlay: the grouping is worth exercising
 * directly in a test, not only by eye in the running client.
 */
final class DiaryJournal
{
	private DiaryJournal()
	{
	}

	/** One task in the list. */
	static final class Entry
	{
		private final QuestGraph.DiaryTask task;

		Entry(QuestGraph.DiaryTask task)
		{
			this.task = task;
		}

		QuestGraph.DiaryTask task()
		{
			return task;
		}

		/** Whether the plugin's own graph knows no place for this task. */
		boolean locationUnknown()
		{
			return task.locations().isEmpty();
		}
	}

	/** One tier's tasks, in the diary's own ordinal order. */
	static final class Tier
	{
		private final String name;
		private final List<Entry> entries;

		Tier(String name, List<Entry> entries)
		{
			this.name = name;
			this.entries = entries;
		}

		String name()
		{
			return name;
		}

		List<Entry> entries()
		{
			return entries;
		}
	}

	/** One diary area's tiers, ranked Easy/Medium/Hard/Elite first. */
	static final class Area
	{
		private final String name;
		private final List<Tier> tiers;

		Area(String name, List<Tier> tiers)
		{
			this.name = name;
			this.tiers = tiers;
		}

		String name()
		{
			return name;
		}

		List<Tier> tiers()
		{
			return tiers;
		}
	}

	/**
	 * The standard four diary tiers, ranked in the order every in-game diary
	 * journal already lists them. A tier name outside this list (there is
	 * none today) sorts after all four, alphabetically among themselves,
	 * rather than being dropped.
	 */
	private static final List<String> TIER_ORDER = List.of("Easy", "Medium", "Hard", "Elite");

	/**
	 * Groups every bundled diary task into Area &gt; Tier &gt; Entry.
	 *
	 * @param graphTasks the plugin's own bundled or fetched graph's diary
	 *     tasks -- {@code QuestGraph#diaryTasks()}
	 * @return one {@link Area} per distinct {@link QuestGraph.DiaryTask#diary()},
	 *     alphabetical, each carrying its tiers ranked per {@link
	 *     #TIER_ORDER}
	 */
	static List<Area> group(List<QuestGraph.DiaryTask> graphTasks)
	{
		Map<String, Map<String, List<QuestGraph.DiaryTask>>> byAreaThenTier = new TreeMap<>();
		for (QuestGraph.DiaryTask task : safe(graphTasks))
		{
			byAreaThenTier
				.computeIfAbsent(task.diary(), k -> new TreeMap<>())
				.computeIfAbsent(task.tier(), k -> new ArrayList<>())
				.add(task);
		}

		List<Area> areas = new ArrayList<>();
		for (Map.Entry<String, Map<String, List<QuestGraph.DiaryTask>>> areaEntry : byAreaThenTier.entrySet())
		{
			List<String> tierNames = new ArrayList<>(areaEntry.getValue().keySet());
			tierNames.sort(DiaryJournal::compareTiers);

			List<Tier> tiers = new ArrayList<>();
			for (String tierName : tierNames)
			{
				List<QuestGraph.DiaryTask> tasks = new ArrayList<>(areaEntry.getValue().get(tierName));
				tasks.sort(Comparator.comparingInt(QuestGraph.DiaryTask::ordinal));

				List<Entry> entries = new ArrayList<>();
				for (QuestGraph.DiaryTask task : tasks)
				{
					entries.add(new Entry(task));
				}
				tiers.add(new Tier(tierName, entries));
			}
			areas.add(new Area(areaEntry.getKey(), tiers));
		}
		return areas;
	}

	private static int compareTiers(String a, String b)
	{
		int rankA = TIER_ORDER.indexOf(a);
		int rankB = TIER_ORDER.indexOf(b);
		if (rankA == -1)
		{
			rankA = TIER_ORDER.size();
		}
		if (rankB == -1)
		{
			rankB = TIER_ORDER.size();
		}
		if (rankA != rankB)
		{
			return Integer.compare(rankA, rankB);
		}
		return a.compareTo(b);
	}

	private static List<QuestGraph.DiaryTask> safe(List<QuestGraph.DiaryTask> tasks)
	{
		return tasks == null ? Collections.emptyList() : tasks;
	}
}
