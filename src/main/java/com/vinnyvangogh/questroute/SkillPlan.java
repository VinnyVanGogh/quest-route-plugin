package com.vinnyvangogh.questroute;

import java.util.*;
import lombok.*;
import lombok.experimental.Accessors;
import net.runelite.api.Skill;
import static com.vinnyvangogh.questroute.BuildRule.*;
import static com.vinnyvangogh.questroute.XpTable.*;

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

	/** One quest's contribution to a skill. */
	@Getter(AccessLevel.PACKAGE)
	@Accessors(fluent = true)
	@AllArgsConstructor(access = AccessLevel.PACKAGE)
	static class Entry
	{
		private final String questName;
		private final double xp;
		private final QuestStatus status;
		/**
		 * What stands between the account and this quest, or null when
		 * nothing does. Computed only for quests that are actually blocked: a
		 * ready quest has no blockers by definition, and walking its tree to
		 * prove that would be work done to produce an empty list.
		 */
		private final QuestBlockers blockers;
	}

	private final String skill;
	private final int currentLevel;
	private final long currentXp;
	private final int targetLevel;

	private final List<Entry> ready = new ArrayList<>();
	private final List<Entry> later = new ArrayList<>();
	private final List<Entry> lost = new ArrayList<>();

	private int cappedAt = -1;
	private String lock;
	private boolean budgeted;
	private boolean hardCap;
	private long safeLimit = -1L;
	private int xpBuffer = DEFAULT_XP_BUFFER;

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
		return of(graph, account, classifier, skill, targetLevel, DEFAULT_XP_BUFFER);
	}

	static SkillPlan of(QuestGraph graph, PlayerState account, QuestClassifier classifier,
		String skill, int targetLevel, int xpBuffer)
	{
		long currentXp = account.experienceIn(skill);
		SkillPlan plan = new SkillPlan(skill, account.levelIn(skill), currentXp, targetLevel);
		BuildRule rule = account.ruleFor(skill);
		plan.cappedAt = capFor(rule);
		plan.hardCap = rule != null && HARD_CAP.equals(rule.type()) && rule.hasValue();
		plan.xpBuffer = plan.hardCap ? rule.effectiveBuffer(xpBuffer) : Math.max(0, xpBuffer);
		plan.safeLimit = plan.hardCap ? BuildRule.safeLimit(rule.value(), plan.xpBuffer) : -1L;
		plan.lock = lockReasonFor(skill, plan.currentLevel, currentXp, rule, xpBuffer);
		plan.budgeted = plan.hardCap || (rule != null && rule.hasValue() && GOAL.equals(rule.type()));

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
				// Already counted in currentXp.
				continue;
			}

			boolean ready = status == QuestStatus.ELIGIBLE || status == QuestStatus.BOOSTABLE;
			QuestBlockers blockers = ready
				? null
				: QuestBlockers.of(graph, account, quest);
			Entry entry = new Entry(quest.name(), xp, status, blockers);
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

		// Biggest payout first in every band. A list of forty quests ordered
		// by name buries the two that would move the needle.
		plan.ready.sort((a, b) -> Double.compare(b.xp, a.xp));
		plan.later.sort((a, b) -> Double.compare(b.xp, a.xp));
		plan.lost.sort((a, b) -> Double.compare(b.xp, a.xp));
		return plan;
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

	static int defaultTarget(int cur, BuildRule r)
	{
		int t = r != null && r.hasValue() && (HARD_CAP.equals(r.type()) || GOAL.equals(r.type()))
			? r.value() : Math.max(CombatStats.MIN_LEVEL, cur) + 5;
		return Math.max(2, Math.min(CombatStats.MAX_LEVEL, t));
	}

	/** Short lock text when the build closes this skill to further XP, or null if trainable. */
	static String lockReasonFor(String skill, int lvl, BuildRule r)
	{
		return lockReasonFor(skill, lvl, xpFor(lvl), r, DEFAULT_XP_BUFFER);
	}

	static String lockReasonFor(String skill, int lvl, long curXp, BuildRule r, int buf)
	{
		if (r == null)
		{
			return null;
		}
		if (NO_XP.equals(r.type()))
		{
			return skill + ": no XP ever";
		}
		return HARD_CAP.equals(r.type()) && r.hasValue() && lvl >= r.value() && curXp >= r.safeLimit(buf)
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

	long rawSafeXp()
	{
		return hardCap ? Math.max(0L, safeLimit - currentXp) : 0L;
	}

	BudgetState verdictState(long grant)
	{
		if (!hardCap)
		{
			return BudgetState.NONE;
		}
		long after = currentXp + grant;
		return after >= xpFor(cappedAt + 1) ? BudgetState.RED
			: after >= safeLimit ? BudgetState.AMBER : BudgetState.NORMAL;
	}

	/** Warning text when a quest pushes past the buffered safe limit without raising the level, or null. */
	String safeLimitWarning(long grant)
	{
		if (!hardCap)
		{
			return null;
		}
		long after = currentXp + grant;
		return after >= safeLimit && after < xpFor(cappedAt + 1)
			? "Takes you past your safe limit (" + fmt(after - safeLimit) + " XP over)"
			: null;
	}

	String verdictText(long grant)
	{
		if (!hardCap)
		{
			return "";
		}
		long after = currentXp + grant;
		int next = cappedAt + 1;
		long nextXp = xpFor(next);
		String pre = "+" + fmt(grant) + " " + skill + " -> ";
		if (after >= nextXp)
		{
			return pre + "would take you to " + levelFor(after) + ": over your cap";
		}
		String base = pre + fmt(after) + " / " + fmt(safeLimit) + " safe (" + next + " at " + fmt(nextXp) + ")";
		String warn = safeLimitWarning(grant);
		return warn != null ? base + " - " + warn : base;
	}

	String crossingQuest()
	{
		if (!hardCap)
		{
			return null;
		}
		long run = currentXp;
		for (int b = 0; b < 2; b++)
		{
			for (Entry e : b == 0 ? ready : later)
			{
				if ((run += Math.round(e.xp)) >= safeLimit)
				{
					return e.questName;
				}
			}
		}
		return null;
	}

	private static String fmt(long xp)
	{
		return String.format(Locale.ROOT, "%,d", xp);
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
		return reached() ? 0L : safeToTrainBudget(xpFor(targetLevel), currentXp, readyXp() + laterXp());
	}

	BudgetState budgetState()
	{
		if (locked())
		{
			return BudgetState.NONE;
		}
		if (hardCap)
		{
			return capState(safeLimit - currentXp - readyXp() - laterXp(), xpBuffer);
		}
		return reached() ? BudgetState.NONE
			: budgetState(xpFor(targetLevel), currentXp, readyXp() + laterXp(), budgeted);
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

	/**
	 * Caches per-skill {@link SkillPlan}s and hard-capped quest XP totals across
	 * refreshes, recomputing only when the graph, build rules, quest state, or
	 * levels change (and refreshing an individual skill's plan if its XP, target,
	 * or buffer changes). Thread-safe across client thread and Swing EDT.
	 */
	static final class Cache
	{
		private QuestGraph graph;
		private Object key;
		private int buf;
		private Map<Skill, Long> cappedXp;
		private final Map<String, SkillPlan> plans = new HashMap<>();
		private QuestClassifier classifier;
		private PlayerState classifierAccount;
		private int builds;

		synchronized void clear()
		{
			graph = null;
			key = null;
			cappedXp = null;
			plans.clear();
			classifier = null;
			classifierAccount = null;
		}

		synchronized int builds()
		{
			return builds;
		}

		private void sync(QuestGraph g, PlayerState a)
		{
			Object k = a.planKey();
			if (g != graph || !k.equals(key))
			{
				graph = g;
				key = k;
				cappedXp = null;
				plans.clear();
				classifier = new QuestClassifier(g, a);
				classifierAccount = a;
			}
		}

		synchronized SkillPlan plan(QuestGraph g, PlayerState a, String skill, int target, int xpBuf)
		{
			if (g == null || a == null || skill == null)
			{
				return null;
			}
			sync(g, a);
			if (xpBuf != buf)
			{
				plans.clear();
				buf = xpBuf;
			}
			String sk = skill.toLowerCase(Locale.ROOT);
			SkillPlan hit = plans.get(sk);
			if (hit != null && hit.targetLevel == target && hit.currentXp == a.experienceIn(skill))
			{
				return hit;
			}
			QuestClassifier qc = a == classifierAccount ? classifier : new QuestClassifier(g, a);
			builds++;
			SkillPlan built = SkillPlan.of(g, a, qc, skill, target, xpBuf);
			plans.put(sk, built);
			return built;
		}

		synchronized Map<Skill, Long> cappedQuestXp(QuestGraph g, PlayerState a, List<BuildRule> rules, int xpBuf)
		{
			if (g == null || a == null || rules == null)
			{
				return Collections.emptyMap();
			}
			sync(g, a);
			if (cappedXp != null)
			{
				return cappedXp;
			}
			Map<Skill, Long> out = new EnumMap<>(Skill.class);
			for (BuildRule r : rules)
			{
				Skill s = r.skill();
				if (s == null || !HARD_CAP.equals(r.type()) || !r.hasValue())
				{
					continue;
				}
				SkillPlan p = plan(g, a, s.getName(), r.value(), xpBuf);
				long q = p.readyXp() + p.laterXp();
				if (q > 0L)
				{
					out.put(s, q);
				}
			}
			cappedXp = Collections.unmodifiableMap(out);
			return cappedXp;
		}
	}
}
