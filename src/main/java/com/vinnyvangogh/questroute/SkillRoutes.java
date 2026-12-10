package com.vinnyvangogh.questroute;

import java.util.*;

/** Builds 2-4 alternative quest routes toward a target skill level from quests.json data. */
final class SkillRoutes
{
	static final int MAX_ROUTES = 4;

	private SkillRoutes()
	{
	}

	static List<SkillPlan.RouteOption> compute(QuestGraph g, PlayerState a,
		QuestClassifier cls, String skill, int target)
	{
		long need = Math.max(0L, XpTable.xpFor(target) - a.experienceIn(skill));
		if (need <= 0L)
		{
			return Collections.emptyList();
		}
		List<Cand> all = new ArrayList<>();
		for (QuestGraph.Quest q : g.quests())
		{
			double xp = rewardXp(q, skill);
			if (xp <= 0)
			{
				continue;
			}
			QuestStatus st = cls.classify(q);
			if (st == QuestStatus.COMPLETE || st.permanent())
			{
				continue;
			}
			boolean ready = st == QuestStatus.ELIGIBLE || st == QuestStatus.BOOSTABLE;
			int work = ready ? 0 : QuestBlockers.of(g, a, q, cls).workCount();
			all.add(new Cand(q, xp, ready, work));
		}
		if (all.isEmpty())
		{
			return Collections.emptyList();
		}

		List<SkillPlan.RouteOption> out = new ArrayList<>();
		Set<Set<Long>> seen = new HashSet<>();

		List<Cand> ready = new ArrayList<>();
		for (Cand c : all)
		{
			if (c.ready)
			{
				ready.add(c);
			}
		}
		ready.sort((x, y) -> Double.compare(y.xp, x.xp));
		addGreedy(g, a, ready, skill, target, need, out, seen);

		List<Cand> byWork = sorted(all, Comparator.comparingInt((Cand c) -> c.work)
			.thenComparing((x, y) -> Double.compare(y.xp, x.xp)));
		addGreedy(g, a, byWork, skill, target, need, out, seen);

		List<Cand> byXp = sorted(all, (x, y) ->
		{
			int cmp = Double.compare(y.xp, x.xp);
			return cmp != 0 ? cmp : Integer.compare(x.work, y.work);
		});
		List<QuestGraph.Quest> maxPicked = addGreedy(g, a, byXp, skill, target, need, out, seen);

		List<Cand> byRatio = sorted(all, (x, y) -> Double.compare(y.xp / (1.0 + y.work), x.xp / (1.0 + x.work)));
		addGreedy(g, a, byRatio, skill, target, need, out, seen);

		if (out.size() < MAX_ROUTES && maxPicked.size() > 1)
		{
			addGreedy(g, a, without(byXp, maxPicked.get(0).id()), skill, target, need, out, seen);
		}
		if (out.size() < 2 && byWork.size() > 1)
		{
			addGreedy(g, a, without(byWork, byWork.get(0).quest.id()), skill, target, need, out, seen);
		}

		out.sort(Comparator.comparingInt(SkillPlan.RouteOption::unlockSteps)
			.thenComparingLong(SkillPlan.RouteOption::xpToTrain)
			.thenComparing((x, y) -> Long.compare(y.xp(), x.xp())));
		return out.size() > MAX_ROUTES ? new ArrayList<>(out.subList(0, MAX_ROUTES)) : out;
	}

	private static List<Cand> sorted(List<Cand> src, Comparator<Cand> cmp)
	{
		List<Cand> copy = new ArrayList<>(src);
		copy.sort(cmp);
		return copy;
	}

	private static List<Cand> without(List<Cand> src, long skipId)
	{
		List<Cand> copy = new ArrayList<>();
		for (Cand c : src)
		{
			if (c.quest.id() != skipId)
			{
				copy.add(c);
			}
		}
		return copy;
	}

	private static List<QuestGraph.Quest> addGreedy(QuestGraph g, PlayerState a, List<Cand> ordered,
		String skill, int target, long need, List<SkillPlan.RouteOption> out, Set<Set<Long>> seen)
	{
		List<QuestGraph.Quest> picked = new ArrayList<>();
		long gained = 0L;
		for (Cand c : ordered)
		{
			if (gained >= need)
			{
				break;
			}
			List<QuestGraph.Quest> trial = new ArrayList<>(picked);
			trial.add(c.quest);
			List<QuestGraph.Quest> cl = closure(g, a, trial);
			if (!capViolation(a, cl).isEmpty())
			{
				continue;
			}
			picked.add(c.quest);
			double sum = 0;
			for (QuestGraph.Quest q : cl)
			{
				sum += rewardXp(q, skill);
			}
			gained = Math.round(sum);
		}
		if (picked.isEmpty())
		{
			return picked;
		}
		SkillPlan.RouteOption opt = evaluate(g, a, picked, skill, target);
		Set<Long> ids = new HashSet<>();
		for (String name : opt.quests())
		{
			QuestGraph.Quest q = g.byName(name);
			if (q != null)
			{
				ids.add(q.id());
			}
		}
		if (opt.withinCaps() && seen.add(ids))
		{
			out.add(opt);
		}
		return picked;
	}

	/** Evaluates an explicit set of quests as a route toward target in skill. */
	static SkillPlan.RouteOption evaluate(QuestGraph g, PlayerState a,
		List<QuestGraph.Quest> chosen, String skill, int target)
	{
		long need = Math.max(0L, XpTable.xpFor(target) - a.experienceIn(skill));
		Boosts boosts = new Boosts(g.boosts());
		List<QuestGraph.Quest> cl = closure(g, a, chosen);

		Set<Long> chosenIds = new HashSet<>();
		for (QuestGraph.Quest q : chosen)
		{
			chosenIds.add(q.id());
		}
		List<String> routeQuests = new ArrayList<>();
		List<String> unlockQuests = new ArrayList<>();
		double skillXp = 0;
		Map<String, QuestBlockers.Gap> worst = new LinkedHashMap<>();
		int maxQp = 0;

		for (QuestGraph.Quest q : cl)
		{
			double qXp = rewardXp(q, skill);
			if (chosenIds.contains(q.id()) || qXp > 0)
			{
				routeQuests.add(q.name());
				skillXp += qXp;
			}
			else
			{
				unlockQuests.add(q.name());
			}
			if (q.questPoints() > maxQp)
			{
				maxQp = q.questPoints();
			}
			for (QuestGraph.Requirement req : q.requirements())
			{
				int have = a.levelIn(req.skill());
				if (have >= req.level())
				{
					continue;
				}
				String key = req.skill().toLowerCase(Locale.ROOT);
				QuestBlockers.Gap cur = worst.get(key);
				if (cur == null || req.level() > cur.need())
				{
					worst.put(key, new QuestBlockers.Gap(req.skill(), have, req.level(),
						req.boostable(), boosts.bestFor(req.skill(), have)));
				}
			}
		}
		List<QuestBlockers.Gap> gaps = new ArrayList<>(worst.values());
		gaps.sort((x, y) -> Integer.compare(y.shortfall(), x.shortfall()));

		int qpNeed = (maxQp > 0 && a.questPoints() >= 0 && a.questPoints() < maxQp) ? maxQp : 0;
		long xp = Math.round(skillXp);
		String capErr = capViolation(a, cl);
		return new SkillPlan.RouteOption(routeQuests, xp, unlockQuests, gaps,
			qpNeed, qpNeed > 0 ? a.questPoints() : 0, Math.max(0L, need - xp), capErr.isEmpty(), capErr);
	}

	private static List<QuestGraph.Quest> closure(QuestGraph g, PlayerState a, List<QuestGraph.Quest> roots)
	{
		List<QuestGraph.Quest> out = new ArrayList<>();
		Set<Long> seen = new LinkedHashSet<>();
		for (QuestGraph.Quest q : roots)
		{
			collect(g, a, q, seen, out);
		}
		return out;
	}

	private static void collect(QuestGraph g, PlayerState a, QuestGraph.Quest q,
		Set<Long> seen, List<QuestGraph.Quest> out)
	{
		if (q == null || a.isComplete(q.name()) || !seen.add(q.id()))
		{
			return;
		}
		for (long preId : q.prerequisites())
		{
			QuestGraph.Quest pre = g.get(preId);
			if (pre != null && !QuestBlockers.prereqDone(q, preId, pre, a))
			{
				collect(g, a, pre, seen, out);
			}
		}
		out.add(q);
	}

	static String capViolation(PlayerState a, List<QuestGraph.Quest> cl)
	{
		Map<String, Long> added = new HashMap<>();
		for (QuestGraph.Quest q : cl)
		{
			List<BuildBreaches.Breach> direct = BuildBreaches.of(q, a);
			if (!direct.isEmpty())
			{
				return q.name() + ": " + direct.get(0).describe();
			}
			for (QuestGraph.Reward r : q.rewards())
			{
				added.merge(r.skill().toLowerCase(Locale.ROOT), (long) Math.floor(r.xp()), Long::sum);
			}
		}
		for (Map.Entry<String, Long> e : added.entrySet())
		{
			String err = cumulativeBreach(a, e.getKey(), e.getValue());
			if (!err.isEmpty())
			{
				return err;
			}
		}
		return "";
	}

	private static String cumulativeBreach(PlayerState a, String skill, long xp)
	{
		BuildRule rule = a.ruleFor(skill);
		if (rule == null || !rule.blocking())
		{
			return "";
		}
		if (BuildRule.NO_XP.equals(rule.type()) && xp > 0L)
		{
			return QuestBlockers.titleCase(skill) + " (" + rule.describe() + ")";
		}
		if (BuildRule.HARD_CAP.equals(rule.type()) && rule.hasValue()
			&& XpTable.levelFor(a.experienceIn(skill) + xp) > rule.value())
		{
			return QuestBlockers.titleCase(skill) + " (" + rule.describe() + ")";
		}
		return "";
	}

	private static double rewardXp(QuestGraph.Quest q, String skill)
	{
		double xp = 0;
		for (QuestGraph.Reward r : q.rewards())
		{
			if (r.skill().equalsIgnoreCase(skill))
			{
				xp += r.xp();
			}
		}
		return xp;
	}

	private static final class Cand
	{
		final QuestGraph.Quest quest;
		final double xp;
		final boolean ready;
		final int work;

		Cand(QuestGraph.Quest quest, double xp, boolean ready, int work)
		{
			this.quest = quest;
			this.xp = xp;
			this.ready = ready;
			this.work = work;
		}
	}
}
