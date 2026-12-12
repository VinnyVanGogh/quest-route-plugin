package com.vinnyvangogh.questroute;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/**
 * "Set as goal": one quest the player wants, the quests it needs first, and
 * the skill levels the whole chain still asks for.
 *
 * <p>Pure: it reads the graph, the finished quest names and the player's
 * levels, and keeps no state. The chosen quest is stored by name in config
 * (the one identity the client, the graph and the saved route share), so an
 * unknown or since-removed name resolves to nothing and is ignored.
 */
final class QuestGoal
{
	private QuestGoal()
	{
	}

	/** A skill the chain wants above where the player is. */
	@Getter(AccessLevel.PACKAGE)
	@Accessors(fluent = true)
	@RequiredArgsConstructor
	static final class Need
	{
		private final String skill;
		/** The highest level any unfinished quest in the chain asks for. */
		private final int level;
		/** The player's level now. */
		private final int current;
	}

	/** What reaching the goal still takes. */
	@Getter(AccessLevel.PACKAGE)
	@Accessors(fluent = true)
	@RequiredArgsConstructor
	static final class Plan
	{
		private final String goal;
		/** Unfinished quests, prerequisites first, the goal last. Empty once the goal is done. */
		private final List<String> chain;
		/** Skills still short, alphabetical, one row each. */
		private final List<Need> needs;

		boolean done()
		{
			return chain.isEmpty();
		}
	}

	/** The goal's quest, or null for a blank, unknown or removed name. */
	static QuestGraph.Quest resolve(QuestGraph graph, String name)
	{
		if (graph == null || name == null || name.trim().isEmpty())
		{
			return null;
		}
		return graph.byName(name);
	}

	/**
	 * The chain to the goal, or null when {@code goalName} is not a quest the
	 * graph carries. A finished prerequisite is left out, and so is everything
	 * only it needed; a prerequisite id the graph lacks is skipped, and a
	 * cycle ends rather than looping.
	 */
	static Plan plan(QuestGraph graph, String goalName, Set<String> completed, PlayerState account)
	{
		QuestGraph.Quest goal = resolve(graph, goalName);
		if (goal == null)
		{
			return null;
		}
		Set<String> done = completed == null ? Collections.emptySet() : completed;
		List<QuestGraph.Quest> ordered = new ArrayList<>();
		visit(graph, goal, done, new HashSet<>(), ordered);

		List<String> chain = new ArrayList<>();
		TreeMap<String, int[]> highest = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		TreeMap<String, String> spelling = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		for (QuestGraph.Quest quest : ordered)
		{
			chain.add(quest.name());
			for (QuestGraph.Requirement req : quest.requirements())
			{
				if (req.skill().isEmpty())
				{
					continue;
				}
				int[] best = highest.computeIfAbsent(req.skill(), k -> new int[1]);
				spelling.putIfAbsent(req.skill(), req.skill());
				best[0] = Math.max(best[0], req.level());
			}
		}
		List<Need> needs = new ArrayList<>();
		for (java.util.Map.Entry<String, int[]> entry : highest.entrySet())
		{
			int have = account == null ? 1 : account.levelIn(entry.getKey());
			if (entry.getValue()[0] > have)
			{
				needs.add(new Need(spelling.get(entry.getKey()), entry.getValue()[0], have));
			}
		}
		return new Plan(goal.name(), Collections.unmodifiableList(chain), Collections.unmodifiableList(needs));
	}

	/** Post-order walk: prerequisites in listed order, each quest once. */
	private static void visit(QuestGraph graph, QuestGraph.Quest quest, Set<String> done, Set<Long> seen,
		List<QuestGraph.Quest> out)
	{
		if (done.contains(quest.name()) || !seen.add(quest.id()))
		{
			return;
		}
		for (long id : quest.prerequisites())
		{
			QuestGraph.Quest prerequisite = graph.get(id);
			if (prerequisite != null)
			{
				visit(graph, prerequisite, done, seen, out);
			}
		}
		out.add(quest);
	}

	/** The route to show: the goal's chain when a goal is set, else the normal route untouched. */
	static List<String> routeFor(List<String> normal, Plan plan)
	{
		return plan == null ? normal : plan.chain();
	}
}
