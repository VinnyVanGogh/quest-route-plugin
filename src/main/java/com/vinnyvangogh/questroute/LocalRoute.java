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
		List<QuestGraph.Quest> pending = candidates(graph, account, precomputedVerdicts, types, profile);
		Map<Long, Integer> pinBands = pinBands(pending, everything, account, profile);
		Set<Long> placed = new HashSet<>();
		List<String> route = new ArrayList<>();

		// Whatever is never placed has a prerequisite that is neither done
		// nor routable (skill-blocked, another type, forbidden, refused). It
		// is left off.
		while (placeNext(pending, everything, placed, route, account, profile, pinBands))
		{
			// one quest per pass
		}
		return route;
	}

	/** Routable quests of the chosen types, alphabetical so ties break the same way every time. */
	private static List<QuestGraph.Quest> candidates(QuestGraph graph, PlayerState account,
		QuestVerdicts precomputedVerdicts, Set<LocalProfile.QuestType> types, LocalProfile profile)
	{
		QuestVerdicts verdicts = precomputedVerdicts != null ? precomputedVerdicts : QuestVerdicts.of(graph, account);
		List<QuestGraph.Quest> found = new ArrayList<>();
		for (QuestStatus status : QuestStatus.values())
		{
			if (routable(status))
			{
				for (QuestGraph.Quest quest : verdicts.quests(status))
				{
					if (types.contains(typeOf(quest))
						&& (profile == null || !profile.has(LocalProfile.Mark.REFUSED, quest.name())))
					{
						found.add(quest);
					}
				}
			}
		}
		found.sort(Comparator.comparing(QuestGraph.Quest::name));
		return found;
	}

	/** Effective pin band for each routable pinned quest and its unmet prerequisites; earliest pin wins. */
	private static Map<Long, Integer> pinBands(List<QuestGraph.Quest> pending,
		Map<Long, QuestGraph.Quest> everything, PlayerState account, LocalProfile profile)
	{
		Map<Long, Integer> bands = new HashMap<>();
		if (profile == null || profile.pinned().isEmpty())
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
		List<String> pinned = profile.pinned();
		for (int i = 0; i < pinned.size(); i++)
		{
			QuestGraph.Quest target = byName.get(pinned.get(i));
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

	/** Pinned (and their unmet prerequisites) first in pin order, deferred last, everything else between; the index keeps it alphabetical within a band. */
	private static long rank(LocalProfile profile, QuestGraph.Quest quest, int index, Map<Long, Integer> pinBands)
	{
		Integer pin = pinBands.get(quest.id());
		long band = pin != null ? pin
			: profile != null && profile.has(LocalProfile.Mark.DEFERRED, quest.name()) ? 2_000_000L : 1_000_000L;
		return band * 1000 + index;
	}

	private static LocalProfile.QuestType typeOf(QuestGraph.Quest quest)
	{
		return quest.members() ? LocalProfile.QuestType.MEMBERS : LocalProfile.QuestType.FREE_TO_PLAY;
	}

	/** Moves the best-ranked quest whose prerequisites are all met onto the route; false when none can. */
	private static boolean placeNext(List<QuestGraph.Quest> pending, Map<Long, QuestGraph.Quest> everything,
		Set<Long> placed, List<String> route, PlayerState account, LocalProfile profile, Map<Long, Integer> pinBands)
	{
		int best = -1;
		long bestRank = Long.MAX_VALUE;
		for (int i = 0; i < pending.size(); i++)
		{
			QuestGraph.Quest quest = pending.get(i);
			long rank = rank(profile, quest, i, pinBands);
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
			if (!placed.contains(id) && !account.isComplete(prerequisite.name()))
			{
				return false;
			}
		}
		return true;
	}
}
