package com.vinnyvangogh.questroute;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.Accessors;

/** Transitive prerequisites, skill gaps, QP gaps, and build-cap blockers for one quest. */
@Getter(AccessLevel.PACKAGE)
@Accessors(fluent = true)
class QuestBlockers
{
	@Getter(AccessLevel.PACKAGE)
	@Accessors(fluent = true)
	static class Gap
	{
		private final String skill;
		private final int have;
		private final int need;
		private final boolean boostable;
		private final Boosts.Best boost;

		Gap(String skill, int have, int need, boolean boostable, Boosts.Best boost)
		{
			this.skill = skill;
			this.have = have;
			this.need = need;
			this.boostable = boostable;
			this.boost = boost == null ? Boosts.NONE : boost;
		}

		boolean covered()
		{
			return boostable && boost.levels() >= shortfall();
		}

		int shortfall()
		{
			return Math.max(0, need - have);
		}
	}

	@Getter(AccessLevel.PACKAGE)
	@Accessors(fluent = true)
	static class Prereq
	{
		private final String name;
		private final boolean done;
		private final boolean offTable;
		private final String blocker;

		Prereq(String name, boolean done, boolean offTable, String blocker)
		{
			this.name = name;
			this.done = done;
			this.offTable = offTable;
			this.blocker = blocker == null ? "" : blocker;
		}
	}

	private final List<String> quests = new ArrayList<>();
	private final List<Gap> skills = new ArrayList<>();
	private final List<Prereq> directPrereqs = new ArrayList<>();
	private final List<String> treeLines = new ArrayList<>();
	private int qpNeeded;
	private int qpHave;
	private String offTableReason = "";

	@Getter(AccessLevel.NONE)
	private Boosts boosts = new Boosts(null);

	static boolean prereqDone(QuestGraph.Quest parent, long preId, QuestGraph.Quest pre, PlayerState account)
	{
		return parent.requiresStartedOnly(preId)
			? account.hasStarted(pre.name())
			: account.isComplete(pre.name());
	}

	private QuestBlockers()
	{
	}

	static QuestBlockers of(QuestGraph graph, PlayerState account, QuestGraph.Quest quest)
	{
		return of(graph, account, quest, null);
	}

	static QuestBlockers of(QuestGraph graph, PlayerState account, QuestGraph.Quest quest, QuestClassifier classifier)
	{
		QuestBlockers blockers = new QuestBlockers();
		Map<String, Gap> worst = new LinkedHashMap<>();
		blockers.boosts = new Boosts(graph.boosts());
		QuestClassifier cls = classifier != null ? classifier : new QuestClassifier(graph, account);
		int[] maxQp = {0};
		blockers.walk(graph, account, quest, new LinkedHashSet<>(), worst, maxQp);

		if (maxQp[0] > 0 && account.questPoints() >= 0 && account.questPoints() < maxQp[0])
		{
			blockers.qpNeeded = maxQp[0];
			blockers.qpHave = account.questPoints();
		}

		blockers.skills.addAll(worst.values());
		blockers.skills.sort((a, b) -> Integer.compare(b.shortfall(), a.shortfall()));

		List<Prereq> undone = new ArrayList<>();
		List<Prereq> done = new ArrayList<>();
		for (long preId : quest.prerequisites())
		{
			QuestGraph.Quest pre = graph.get(preId);
			if (pre == null)
			{
				continue;
			}
			if (prereqDone(quest, preId, pre, account))
			{
				done.add(new Prereq(pre.name(), true, false, ""));
			}
			else
			{
				String oneLevel = oneLevelBlocker(graph, account, pre, cls, blockers.boosts);
				boolean off = cls.classify(pre).permanent();
				undone.add(new Prereq(pre.name(), false, off, oneLevel));
			}
		}
		blockers.directPrereqs.addAll(undone);
		blockers.directPrereqs.addAll(done);

		blockers.offTableReason = computeOffTableReason(graph, account, quest, new LinkedHashSet<>());
		buildTree(graph, account, quest, cls, 0, new LinkedHashSet<>(), blockers.treeLines);
		return blockers;
	}

	private void walk(QuestGraph graph, PlayerState account, QuestGraph.Quest quest,
		Set<Long> visiting, Map<String, Gap> worst, int[] maxQp)
	{
		if (!visiting.add(quest.id()))
		{
			return;
		}
		if (quest.questPoints() > maxQp[0])
		{
			maxQp[0] = quest.questPoints();
		}
		for (long preId : quest.prerequisites())
		{
			QuestGraph.Quest pre = graph.get(preId);
			if (pre == null || prereqDone(quest, preId, pre, account))
			{
				continue;
			}
			walk(graph, account, pre, visiting, worst, maxQp);
			if (!quests.contains(pre.name()))
			{
				quests.add(pre.name());
			}
		}
		for (QuestGraph.Requirement req : quest.requirements())
		{
			int have = account.levelIn(req.skill());
			if (have >= req.level())
			{
				continue;
			}
			String key = req.skill().toLowerCase(Locale.ROOT);
			Gap existing = worst.get(key);
			if (existing == null || req.level() > existing.need())
			{
				worst.put(key, new Gap(req.skill(), have, req.level(), req.boostable(),
					boosts.bestFor(req.skill(), have)));
			}
		}
	}

	private static String oneLevelBlocker(QuestGraph graph, PlayerState account, QuestGraph.Quest pre,
		QuestClassifier cls, Boosts boosts)
	{
		String off = computeOffTableReason(graph, account, pre, new LinkedHashSet<>());
		if (!off.isEmpty())
		{
			return "off the table: " + off;
		}
		List<String> parts = new ArrayList<>();
		for (long subId : pre.prerequisites())
		{
			QuestGraph.Quest sub = graph.get(subId);
			if (sub != null && !prereqDone(pre, subId, sub, account))
			{
				String subOff = computeOffTableReason(graph, account, sub, new LinkedHashSet<>());
				parts.add(subOff.isEmpty() ? sub.name() : sub.name() + " (off the table: " + subOff + ")");
				if (parts.size() >= 2)
				{
					break;
				}
			}
		}
		if (pre.questPoints() > 0 && account.questPoints() >= 0 && account.questPoints() < pre.questPoints())
		{
			parts.add(pre.questPoints() + " QP (you " + account.questPoints() + ")");
		}
		for (QuestGraph.Requirement req : pre.requirements())
		{
			int have = account.levelIn(req.skill());
			if (have < req.level() && (!req.boostable() || !boosts.covers(req.skill(), have, req.level() - have)))
			{
				parts.add(req.level() + " " + titleCase(req.skill()) + " (" + have + ")");
				if (parts.size() >= 3)
				{
					break;
				}
			}
		}
		return parts.isEmpty() ? "" : String.join(", ", parts);
	}

	static String computeOffTableReason(QuestGraph graph, PlayerState account, QuestGraph.Quest quest, Set<Long> path)
	{
		if (!path.add(quest.id()))
		{
			return "prerequisite cycle";
		}
		try
		{
			List<BuildBreaches.Breach> breaches = BuildBreaches.of(quest, account);
			if (!breaches.isEmpty())
			{
				return describeBreaches(breaches);
			}
			for (long preId : quest.prerequisites())
			{
				if (quest.requiresStartedOnly(preId))
				{
					continue;
				}
				QuestGraph.Quest pre = graph.get(preId);
				if (pre == null || account.isComplete(pre.name()))
				{
					continue;
				}
				if (path.contains(preId))
				{
					return pre.name() + " (prerequisite cycle)";
				}
				String sub = computeOffTableReason(graph, account, pre, path);
				if (!sub.isEmpty())
				{
					return pre.name() + " (" + sub + ")";
				}
			}
			return "";
		}
		finally
		{
			path.remove(quest.id());
		}
	}

	private static String describeBreaches(List<BuildBreaches.Breach> breaches)
	{
		List<String> parts = new ArrayList<>();
		for (BuildBreaches.Breach b : breaches)
		{
			parts.add(b.describe());
		}
		return String.join(", ", parts);
	}

	private static void buildTree(QuestGraph graph, PlayerState account, QuestGraph.Quest quest,
		QuestClassifier cls, int depth, Set<Long> path, List<String> lines)
	{
		if (lines.size() >= 40)
		{
			return;
		}
		boolean cycle = !path.add(quest.id());
		String indent = "  ".repeat(depth);
		if (cycle)
		{
			lines.add(indent + quest.name() + " (cycle)");
			return;
		}
		try
		{
			if (depth > 0)
			{
				StringBuilder row = new StringBuilder(indent).append(quest.name());
				if (account.isComplete(quest.name()))
				{
					row.append(" [done]");
				}
				else
				{
					List<String> tags = new ArrayList<>();
					List<BuildBreaches.Breach> breaches = BuildBreaches.of(quest, account);
					if (!breaches.isEmpty())
					{
						tags.add("off the table: " + describeBreaches(breaches));
					}
					if (quest.questPoints() > 0 && account.questPoints() >= 0
						&& account.questPoints() < quest.questPoints())
					{
						tags.add(quest.questPoints() + " QP (you " + account.questPoints() + ")");
					}
					for (QuestGraph.Requirement req : quest.requirements())
					{
						int have = account.levelIn(req.skill());
						if (have < req.level())
						{
							tags.add(req.level() + " " + titleCase(req.skill()) + " (" + have + ")");
						}
					}
					if (!tags.isEmpty())
					{
						row.append(" - ").append(String.join(", ", tags));
					}
				}
				lines.add(row.toString());
			}
			if (depth >= 4 || (depth > 0 && account.isComplete(quest.name())))
			{
				return;
			}
			for (long preId : quest.prerequisites())
			{
				QuestGraph.Quest pre = graph.get(preId);
				if (pre == null)
				{
					continue;
				}
				buildTree(graph, account, pre, cls, depth + 1, path, lines);
			}
		}
		finally
		{
			path.remove(quest.id());
		}
	}

	boolean hasQpGap()
	{
		return qpNeeded > 0;
	}

	String qpText()
	{
		return qpNeeded > 0 ? qpNeeded + " QP (you " + qpHave + ")" : "";
	}

	int workCount()
	{
		return quests.size() + skills.size() + (qpNeeded > 0 ? 1 : 0);
	}

	String workSummary()
	{
		List<String> parts = new ArrayList<>();
		if (!quests.isEmpty())
		{
			parts.add(quests.size() + (quests.size() == 1 ? " quest" : " quests"));
		}
		if (!skills.isEmpty())
		{
			parts.add(skills.size() + (skills.size() == 1 ? " skill" : " skills"));
		}
		if (qpNeeded > 0)
		{
			parts.add(qpText());
		}
		return String.join(", ", parts);
	}

	String shortPath()
	{
		List<String> parts = new ArrayList<>();
		String qp = prereqPathPart();
		if (!qp.isEmpty())
		{
			parts.add(qp);
		}
		String sp = skillPathPart();
		if (!sp.isEmpty())
		{
			parts.add(sp);
		}
		if (parts.isEmpty() && !offTableReason.isEmpty())
		{
			return "off the table: " + offTableReason;
		}
		return parts.isEmpty() ? "" : "<- " + String.join(" + ", parts);
	}

	private String prereqPathPart()
	{
		if (quests.isEmpty())
		{
			return "";
		}
		List<String> out = new ArrayList<>();
		int doneCount = 0;
		int undone = 0;
		String singleDone = null;
		for (Prereq p : directPrereqs)
		{
			if (p.done())
			{
				doneCount++;
				singleDone = p.name();
			}
			else if (++undone <= 3)
			{
				out.add(p.blocker().isEmpty() ? p.name() : p.name() + " (" + p.blocker() + ")");
			}
		}
		if (undone > 3)
		{
			out.add("+" + (undone - 3) + " more");
		}
		if (doneCount == 1)
		{
			out.add(singleDone + " [done]");
		}
		else if (doneCount > 1)
		{
			out.add("+" + doneCount + " done");
		}
		return String.join(" | ", out);
	}

	private String skillPathPart()
	{
		List<String> out = new ArrayList<>();
		for (Gap g : skills)
		{
			out.add(g.need() + " " + titleCase(g.skill()) + " (" + g.have() + ")");
		}
		if (qpNeeded > 0)
		{
			out.add(qpText());
		}
		return String.join(", ", out);
	}

	static String titleCase(String s)
	{
		if (s == null || s.isEmpty())
		{
			return "";
		}
		return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1).toLowerCase(Locale.ROOT);
	}

	boolean isEmpty()
	{
		return quests.isEmpty() && skills.isEmpty() && qpNeeded == 0 && offTableReason.isEmpty();
	}
}
