package com.vinnyvangogh.questroute;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The route: the quests of
 * the chosen types this account can do, in an order that respects
 * prerequisites.
 *
 * <p>Deliberately modest. It is built from the verdicts the bundled planner
 * port already produces, so a quest that a build rule or a capped skill
 * forbids never appears, and one that needs training first is left off until
 * the training is done rather than guessed at. Order is prerequisites first,
 * then alphabetical, which is stable between runs: a route that reshuffles
 * every refresh is a route nobody can follow. questpath's own planner
 * (optimising for cost and time) remains the richer answer for anyone who
 * runs it.
 */
final class LocalRoute
{
	private LocalRoute()
	{
	}

	/** Statuses whose quests belong on a route: doable now, or doable after a prerequisite. */
	private static boolean routable(QuestStatus status)
	{
		return status.doable() || status == QuestStatus.QUEST_BLOCKED;
	}

	/** Quest names in the order to do them. Empty, never null. */
	static List<String> of(QuestGraph graph, PlayerState account, Set<LocalProfile.QuestType> types)
	{
		return of(graph, account, types, null);
	}

	/**
	 * @param profile the player's own marks, or null for none: a refused
	 *     quest is left off (and so is anything that needs it), pinned quests
	 *     go first in the order they were pinned, deferred ones last --
	 *     each only among the quests legal at that point, exactly as the web
	 *     app's planner applies them
	 */
	static List<String> of(QuestGraph graph, PlayerState account, Set<LocalProfile.QuestType> types,
		LocalProfile profile)
	{
		return of(graph, account, null, types, profile);
	}

	/** Overload reusing verdicts already computed for {@code account} in the same refresh pass. */
	static List<String> of(QuestGraph graph, PlayerState account, QuestVerdicts precomputedVerdicts,
		Set<LocalProfile.QuestType> types, LocalProfile profile)
	{
		if (graph == null || account == null || types == null || types.isEmpty())
		{
			return new ArrayList<>();
		}

		Map<Long, QuestGraph.Quest> everything = new HashMap<>();
		for (QuestGraph.Quest quest : graph.quests())
		{
			everything.put(quest.id(), quest);
		}
		List<QuestGraph.Quest> pending = candidates(graph, account, precomputedVerdicts, types, profile, everything);
		Map<Long, Integer> pinBands = orderBands(pending, everything, account, profile == null ? null : profile.pinned());
		Map<Long, Integer> planBands = orderBands(pending, everything, account, profile == null ? null : profile.planned());
		Set<Long> placed = new HashSet<>();
		List<String> route = new ArrayList<>();

		// Whatever is never placed has a prerequisite that is neither done
		// nor routable (skill-blocked, another type, forbidden, refused). It
		// is left off.
		while (placeNext(pending, everything, placed, route, account, profile, pinBands, planBands))
		{
			// one quest per pass
		}
		return route;
	}

	/** Routable quests of the chosen types plus explicitly planned quests, alphabetical for tie-breaking. */
	private static List<QuestGraph.Quest> candidates(QuestGraph graph, PlayerState account,
		QuestVerdicts precomputedVerdicts, Set<LocalProfile.QuestType> types, LocalProfile profile,
		Map<Long, QuestGraph.Quest> everything)
	{
		QuestVerdicts verdicts = precomputedVerdicts != null ? precomputedVerdicts : QuestVerdicts.of(graph, account);
		Map<Long, QuestStatus> statusById = new HashMap<>();
		for (QuestStatus status : QuestStatus.values())
		{
			for (QuestGraph.Quest q : verdicts.quests(status))
			{
				statusById.put(q.id(), status);
			}
		}
		Set<Long> added = new HashSet<>();
		List<QuestGraph.Quest> found = new ArrayList<>();
		for (QuestStatus status : QuestStatus.values())
		{
			if (routable(status))
			{
				for (QuestGraph.Quest quest : verdicts.quests(status))
				{
					if (types.contains(typeOf(quest)) && !excluded(profile, quest.name()) && added.add(quest.id()))
					{
						found.add(quest);
					}
				}
			}
		}
		if (profile != null && !profile.planned().isEmpty())
		{
			for (String name : profile.planned())
			{
				QuestGraph.Quest quest = graph.byName(name);
				if (quest != null)
				{
					addPlannedChain(quest, everything, statusById, account, profile, added, found, new HashSet<>());
				}
			}
		}
		found.sort(Comparator.comparing(QuestGraph.Quest::name));
		return found;
	}

	private static boolean excluded(LocalProfile profile, String quest)
	{
		return profile != null && (profile.has(LocalProfile.Mark.REFUSED, quest)
			|| profile.has(LocalProfile.Mark.PLAN_REMOVE, quest));
	}

	private static void addPlannedChain(QuestGraph.Quest quest, Map<Long, QuestGraph.Quest> everything,
		Map<Long, QuestStatus> statusById, PlayerState account, LocalProfile profile,
		Set<Long> added, List<QuestGraph.Quest> found, Set<Long> visiting)
	{
		QuestStatus st = statusById.get(quest.id());
		if (st == null || st == QuestStatus.COMPLETE || st.permanent()
			|| profile.has(LocalProfile.Mark.REFUSED, quest.name()) || !visiting.add(quest.id()))
		{
			return;
		}
		for (long preId : quest.prerequisites())
		{
			QuestGraph.Quest pre = everything.get(preId);
			if (pre != null && !account.isComplete(pre.name())
				&& (!quest.requiresStartedOnly(preId) || !account.hasStarted(pre.name())))
			{
				addPlannedChain(pre, everything, statusById, account, profile, added, found, visiting);
			}
		}
		if (added.add(quest.id()))
		{
			found.add(quest);
		}
	}

	/** Effective order band for each listed quest and its unmet prerequisites; earliest index wins. */
	private static Map<Long, Integer> orderBands(List<QuestGraph.Quest> pending,
		Map<Long, QuestGraph.Quest> everything, PlayerState account, List<String> ordered)
	{
		Map<Long, Integer> bands = new HashMap<>();
		if (ordered == null || ordered.isEmpty())
		{
			return bands;
		}
		Set<Long> routable = new HashSet<>();
		Map<String, QuestGraph.Quest> byName = new HashMap<>();
		for (QuestGraph.Quest q : pending)
		{
			routable.add(q.id());
			byName.put(q.name(), q);
		}
		for (int i = 0; i < ordered.size(); i++)
		{
			QuestGraph.Quest target = byName.get(ordered.get(i));
			Set<Long> chain = new HashSet<>();
			if (target != null && collectChain(target, everything, routable, account, chain, new HashSet<>()))
			{
				for (long id : chain)
				{
					bands.putIfAbsent(id, i);
				}
			}
		}
		return bands;
	}

	private static boolean collectChain(QuestGraph.Quest quest, Map<Long, QuestGraph.Quest> everything,
		Set<Long> routable, PlayerState account, Set<Long> chain, Set<Long> visiting)
	{
		if (!visiting.add(quest.id()))
		{
			return false;
		}
		for (long id : quest.prerequisites())
		{
			QuestGraph.Quest pre = everything.get(id);
			if (pre == null)
			{
				return false;
			}
			if (account.isComplete(pre.name()))
			{
				continue;
			}
			if (!routable.contains(id) || (!chain.contains(id)
				&& !collectChain(pre, everything, routable, account, chain, visiting)))
			{
				return false;
			}
		}
		visiting.remove(quest.id());
		chain.add(quest.id());
		return true;
	}

	/** Pinned first, explicitly planned next in order, regular between, deferred last. */
	private static long rank(LocalProfile profile, QuestGraph.Quest quest, int index,
		Map<Long, Integer> pinBands, Map<Long, Integer> planBands)
	{
		Integer pin = pinBands.get(quest.id());
		if (pin != null)
		{
			return (long) pin * 1000 + index;
		}
		Integer plan = planBands.get(quest.id());
		if (plan != null)
		{
			return (1_000_000L + plan) * 1000 + index;
		}
		long band = profile != null && profile.has(LocalProfile.Mark.DEFERRED, quest.name()) ? 3_000_000L : 2_000_000L;
		return band * 1000 + index;
	}

	private static LocalProfile.QuestType typeOf(QuestGraph.Quest quest)
	{
		return quest.members() ? LocalProfile.QuestType.MEMBERS : LocalProfile.QuestType.FREE_TO_PLAY;
	}

	/** Moves the best-ranked quest whose prerequisites are all met onto the route; false when none can. */
	private static boolean placeNext(List<QuestGraph.Quest> pending, Map<Long, QuestGraph.Quest> everything,
		Set<Long> placed, List<String> route, PlayerState account, LocalProfile profile,
		Map<Long, Integer> pinBands, Map<Long, Integer> planBands)
	{
		int best = -1;
		long bestRank = Long.MAX_VALUE;
		for (int i = 0; i < pending.size(); i++)
		{
			QuestGraph.Quest quest = pending.get(i);
			long rank = rank(profile, quest, i, pinBands, planBands);
			if (rank < bestRank && prerequisitesMet(quest, everything, placed, account))
			{
				best = i;
				bestRank = rank;
			}
		}
		if (best < 0)
		{
			return false;
		}
		QuestGraph.Quest quest = pending.remove(best);
		placed.add(quest.id());
		route.add(quest.name());
		return true;
	}

	private static boolean prerequisitesMet(QuestGraph.Quest quest, Map<Long, QuestGraph.Quest> everything,
		Set<Long> placed, PlayerState account)
	{
		for (long id : quest.prerequisites())
		{
			QuestGraph.Quest prerequisite = everything.get(id);
			if (prerequisite == null)
			{
				return false;
			}
			boolean done = quest.requiresStartedOnly(id)
				? account.hasStarted(prerequisite.name())
				: account.isComplete(prerequisite.name());
			if (!placed.contains(id) && !done)
			{
				return false;
			}
		}
		return true;
	}
}
