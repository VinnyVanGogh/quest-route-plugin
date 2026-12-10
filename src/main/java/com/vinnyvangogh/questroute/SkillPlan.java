package com.vinnyvangogh.questroute;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.Accessors;

/**
 * What it would take to reach a level in one skill, and how much of it quests
 * can do for you.
 *
 * <p>The question the sidebar could not answer until now: "I want 50
 * Woodcutting -- what does that actually cost me?" A skill guide answers it in
 * raw experience and pretends quests do not exist. The quest list answers it
 * per quest and never adds anything up. Neither one tells you the number that
 * decides your evening, which is how much you have to chop after the quests
 * have paid out.
 *
 * <p>Four bands, and the fourth is the one only this project can produce:
 *
 * <ul>
 * <li><b>Ready</b> -- quests you can start right now that grant this skill.
 * <li><b>Later</b> -- quests that grant it but are behind levels or other
 *     quests. Real experience, not yet reachable.
 * <li><b>Off the table</b> -- quests a build rule or an unreachable
 *     prerequisite has closed permanently. This experience does not exist for
 *     this account and never will, and a plan that quietly counts it is a plan
 *     that ends short.
 * <li><b>Train</b> -- whatever is left when the first two are subtracted. The
 *     honest number.
 * </ul>
 *
 * <p>Pure: a graph, an account and a target in, a plan out. No client, no
 * Swing, no I/O.
 */
@Getter(AccessLevel.PACKAGE)
@Accessors(fluent = true)
class SkillPlan
{
	enum BudgetState
	{
		NONE, NORMAL, AMBER, RED
	}

	static final long AMBER_FLOOR_XP = 5_000L;

	@Getter(AccessLevel.PACKAGE)
	@Accessors(fluent = true)
	static class Entry
	{
		private final String questName;
		private final double xp;
		private final QuestStatus status;
		private final QuestBlockers blockers;
		private final boolean inPlan;

		Entry(String questName, double xp, QuestStatus status, QuestBlockers blockers)
		{
			this(questName, xp, status, blockers, false);
		}

		Entry(String questName, double xp, QuestStatus status, QuestBlockers blockers, boolean inPlan)
		{
			this.questName = questName;
			this.xp = xp;
			this.status = status;
			this.blockers = blockers;
			this.inPlan = inPlan;
		}

		int workCount()
		{
			return blockers == null ? 0 : blockers.workCount();
		}
	}

	@Getter(AccessLevel.PACKAGE)
	@Accessors(fluent = true)
	static class RouteOption
	{
		private final List<String> quests;
		private final long xp;
		private final List<String> unlockQuests;
		private final List<QuestBlockers.Gap> unlockSkills;
		private final int qpNeeded;
		private final int qpHave;
		private final long xpToTrain;
		private final boolean withinCaps;
		private final String capReason;

		RouteOption(List<String> quests, long xp, List<String> unlockQuests,
			List<QuestBlockers.Gap> unlockSkills, int qpNeeded, int qpHave,
			long xpToTrain, boolean withinCaps, String capReason)
		{
			this.quests = Collections.unmodifiableList(quests);
			this.xp = xp;
			this.unlockQuests = Collections.unmodifiableList(unlockQuests);
			this.unlockSkills = Collections.unmodifiableList(unlockSkills);
			this.qpNeeded = qpNeeded;
			this.qpHave = qpHave;
			this.xpToTrain = xpToTrain;
			this.withinCaps = withinCaps;
			this.capReason = capReason == null ? "" : capReason;
		}

		int unlockSteps()
		{
			return unlockQuests.size() + unlockSkills.size() + (qpNeeded > 0 ? 1 : 0);
		}

		String needsSummary()
		{
			List<String> parts = new ArrayList<>();
			if (!unlockQuests.isEmpty())
			{
				parts.add(unlockQuests.size() + (unlockQuests.size() == 1 ? " more quest" : " more quests"));
			}
			for (int i = 0; i < Math.min(2, unlockSkills.size()); i++)
			{
				QuestBlockers.Gap g = unlockSkills.get(i);
				parts.add(g.need() + " " + QuestBlockers.titleCase(g.skill()));
			}
			if (unlockSkills.size() > 2)
			{
				parts.add("+" + (unlockSkills.size() - 2) + " skills");
			}
			if (qpNeeded > 0)
			{
				parts.add(qpNeeded + " QP (you " + qpHave + ")");
			}
			return parts.isEmpty() ? "nothing to unlock" : "needs " + String.join(" + ", parts);
		}

		String summary(String label)
		{
			String qCount = quests.size() + (quests.size() == 1 ? " quest" : " quests");
			String train = xpToTrain == 0L ? "0 to train" : XpTable.format(xpToTrain) + " to train";
			return label + ": " + qCount + " | " + needsSummary() + " | " + train;
		}
	}

	private final String skill;
	private final int currentLevel;
	@Getter(AccessLevel.NONE)
	private final long currentXp;
	private final int targetLevel;

	private final List<Entry> ready = new ArrayList<>();
	private final List<Entry> later = new ArrayList<>();
	private final List<Entry> lost = new ArrayList<>();
	private List<RouteOption> routes = Collections.emptyList();
	private boolean hasPlan;

	private int cappedAt = -1;
	private String lock;
	private boolean budgeted;
	private boolean hardCap;
	private long safeLimit = -1L;
	private int xpBuffer = BuildRule.DEFAULT_XP_BUFFER;

	private SkillPlan(String skill, int currentLevel, long currentXp, int targetLevel)
	{
		this.skill = skill;
		this.currentLevel = currentLevel;
		this.currentXp = currentXp;
		this.targetLevel = targetLevel;
	}

	/**
	 * Builds the plan.
	 *
	 * <p>Completed quests are excluded from every band on purpose: their
	 * experience is already inside {@code currentXp}, and listing it again as
	 * something quests can still give you would double-count the whole of your
	 * questing history.
	 */
	static SkillPlan of(QuestGraph graph, PlayerState account, QuestClassifier classifier,
		String skill, int targetLevel)
	{
		return of(graph, account, classifier, skill, targetLevel, BuildRule.DEFAULT_XP_BUFFER, null);
	}

	static SkillPlan of(QuestGraph graph, PlayerState account, QuestClassifier classifier,
		String skill, int targetLevel, int xpBuffer)
	{
		return of(graph, account, classifier, skill, targetLevel, xpBuffer, null);
	}

	static SkillPlan of(QuestGraph graph, PlayerState account, QuestClassifier classifier,
		String skill, int targetLevel, int xpBuffer, Set<String> planQuests)
	{
		long currentXp = account.experienceIn(skill);
		SkillPlan plan = new SkillPlan(skill, account.levelIn(skill), currentXp, targetLevel);
		plan.hasPlan = planQuests != null && !planQuests.isEmpty();
		Set<String> inPlanSet = planQuests == null ? Collections.emptySet() : new HashSet<>(planQuests);
		BuildRule rule = account.ruleFor(skill);
		plan.cappedAt = capFor(rule);
		plan.hardCap = rule != null && BuildRule.HARD_CAP.equals(rule.type()) && rule.hasValue();
		plan.xpBuffer = plan.hardCap ? rule.effectiveBuffer(xpBuffer) : Math.max(0, xpBuffer);
		plan.safeLimit = plan.hardCap ? BuildRule.safeLimit(rule.value(), plan.xpBuffer) : -1L;
		plan.lock = lockReasonFor(skill, plan.currentLevel, currentXp, rule, xpBuffer);
		plan.budgeted = plan.hardCap || (rule != null && rule.hasValue() && BuildRule.GOAL.equals(rule.type()));

		for (QuestGraph.Quest quest : graph.quests())
		{
			double xp = 0;
			for (QuestGraph.Reward reward : quest.rewards())
			{
				if (reward.skill().equalsIgnoreCase(skill))
				{
					xp += reward.xp();
				}
			}
			if (xp <= 0)
			{
				continue;
			}

			QuestStatus status = classifier.classify(quest);
			if (status == QuestStatus.COMPLETE)
			{
				continue;
			}

			boolean ready = status == QuestStatus.ELIGIBLE || status == QuestStatus.BOOSTABLE;
			QuestBlockers blockers = ready ? null : QuestBlockers.of(graph, account, quest, classifier);
			Entry entry = new Entry(quest.name(), xp, status, blockers, inPlanSet.contains(quest.name()));
			if (status.permanent())
			{
				plan.lost.add(entry);
			}
			else if (ready)
			{
				plan.ready.add(entry);
			}
			else
			{
				plan.later.add(entry);
			}
		}

		Comparator<Entry> workThenXp = Comparator.comparingInt(Entry::workCount)
			.thenComparing((a, b) -> Double.compare(b.xp, a.xp));
		plan.ready.sort((a, b) -> Double.compare(b.xp, a.xp));
		plan.later.sort(workThenXp);
		plan.lost.sort(workThenXp);
		plan.routes = SkillRoutes.compute(graph, account, classifier, skill, targetLevel);
		return plan;
	}

	static List<Entry> filterByPlan(List<Entry> entries, boolean wantInPlan)
	{
		List<Entry> out = new ArrayList<>();
		for (Entry e : entries)
		{
			if (e.inPlan() == wantInPlan)
			{
				out.add(e);
			}
		}
		return out;
	}

	/**
	 * The level a build rule pins this skill to, or -1 for none.
	 *
	 * Only blocking rules with a level count, and both halves matter. A
	 * non-blocking rule is an intention rather than a wall -- reporting it as
	 * a ceiling would call a target impossible when it is merely against the
	 * plan. And SOFT_CAP carries no level at all, so treating its zero as a
	 * cap would pin every soft-capped skill to level zero and declare every
	 * target a build break.
	 */
	private static int capFor(BuildRule rule)
	{
		return rule != null && rule.blocking() && rule.hasValue() ? rule.value() : -1;
	}

	static int defaultTarget(int currentLevel, BuildRule rule)
	{
		int target = rule != null && rule.hasValue()
			&& (BuildRule.HARD_CAP.equals(rule.type()) || BuildRule.GOAL.equals(rule.type()))
			? rule.value()
			: Math.max(CombatStats.MIN_LEVEL, currentLevel) + 5;
		return Math.max(2, Math.min(CombatStats.MAX_LEVEL, target));
	}

	/** Short lock text when the build closes this skill to further XP, or null if trainable. */
	static String lockReasonFor(String skill, int lvl, BuildRule r)
	{
		return lockReasonFor(skill, lvl, XpTable.xpFor(lvl), r, BuildRule.DEFAULT_XP_BUFFER);
	}

	static String lockReasonFor(String skill, int lvl, long curXp, BuildRule r, int xpBuffer)
	{
		if (r == null)
		{
			return null;
		}
		if (BuildRule.NO_XP.equals(r.type()))
		{
			return skill + ": no XP ever";
		}
		return BuildRule.HARD_CAP.equals(r.type()) && r.hasValue() && lvl >= r.value()
			&& curXp >= r.safeLimit(xpBuffer)
			? skill + ": capped at " + r.value() : null;
	}

	boolean locked()
	{
		return lock != null;
	}

	String lockReason()
	{
		return lock == null ? "" : lock;
	}

	static long safeToTrainBudget(long targetXp, long curXp, long questXp)
	{
		return Math.max(0L, targetXp - curXp - questXp);
	}

	static BudgetState budgetState(long targetXp, long curXp, long questXp, boolean budgeted)
	{
		if (!budgeted)
		{
			return BudgetState.NONE;
		}
		long ceil = targetXp - questXp;
		long rem = ceil - curXp;
		return rem <= 0L ? BudgetState.RED
			: (rem <= AMBER_FLOOR_XP || rem * 10L <= ceil ? BudgetState.AMBER : BudgetState.NORMAL);
	}

	long safeToTrainXp()
	{
		if (locked())
		{
			return 0L;
		}
		if (hardCap)
		{
			return safeToTrainBudget(safeLimit, currentXp, readyXp() + laterXp());
		}
		return reached() ? 0L : safeToTrainBudget(XpTable.xpFor(targetLevel), currentXp, readyXp() + laterXp());
	}

	BudgetState budgetState()
	{
		if (locked())
		{
			return BudgetState.NONE;
		}
		if (hardCap)
		{
			return BuildRule.capState(safeLimit - currentXp - readyXp() - laterXp(), xpBuffer);
		}
		return reached() ? BudgetState.NONE
			: budgetState(XpTable.xpFor(targetLevel), currentXp, readyXp() + laterXp(), budgeted);
	}

	/** Whether the target is already met. */
	boolean reached()
	{
		return currentLevel >= targetLevel;
	}

	/** Whether the chosen target would break the account's own rules. */
	boolean targetBreaksBuild()
	{
		return cappedAt >= 0 && targetLevel > cappedAt;
	}

	/** Experience between here and the target. Zero once reached. */
	long xpNeeded()
	{
		return reached() ? 0 : XpTable.xpBetween(currentLevel, targetLevel) - intoLevel();
	}

	/**
	 * How far into the current level the account already is.
	 *
	 * Without this the plan asks for a full level's experience the moment you
	 * are one point into it, which overstates the remaining work by up to a
	 * whole level -- most visibly at the high end, where one level is more
	 * experience than the first forty put together.
	 */
	private long intoLevel()
	{
		return currentXp - XpTable.xpFor(currentLevel);
	}

	private static long sum(List<Entry> entries)
	{
		double total = 0;
		for (Entry entry : entries)
		{
			total += entry.xp;
		}
		return Math.round(total);
	}

	long readyXp()
	{
		return sum(ready);
	}

	long laterXp()
	{
		return sum(later);
	}

	/** Experience closed off permanently by this account's own rules. */
	long lostXp()
	{
		return sum(lost);
	}

	/**
	 * What is left to train after every reachable quest has paid out.
	 *
	 * Counts ready and later together, and deliberately not the lost band: a
	 * number that assumed experience the account can never earn would be
	 * exactly the confidently wrong headline this project exists to avoid.
	 */
	long xpToTrain()
	{
		return Math.max(0L, xpNeeded() - readyXp() - laterXp());
	}

	/** Whether quests alone would carry the account to the target. */
	boolean questsAreEnough()
	{
		return !reached() && xpToTrain() == 0;
	}

	/**
	 * What is left to train if you only do the quests you can start today.
	 *
	 * <p>The more useful of the two figures, and the one an account actually
	 * decides on. {@link #xpToTrain()} is the floor after every reachable
	 * quest has paid out, which for a long chain is months away and prices
	 * work you have not agreed to do. This is tonight's number: the quests
	 * already open, nothing unlocked first.
	 *
	 * <p>Never smaller than xpToTrain, and usually larger. Both are shown
	 * because the gap between them is itself the answer to "is it worth
	 * unblocking those quests first".
	 */
	long xpToTrainFromReadyOnly()
	{
		return Math.max(0L, xpNeeded() - readyXp());
	}

	/** Whether the quests already open would carry the account to the target. */
	boolean readyQuestsAreEnough()
	{
		return !reached() && xpToTrainFromReadyOnly() == 0;
	}
}
