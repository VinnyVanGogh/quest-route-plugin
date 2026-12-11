package com.vinnyvangogh.questroute;

import com.google.gson.Gson;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import net.runelite.api.Skill;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * What a level costs, over the real bundled quest graph.
 *
 * <p>The arithmetic is the point. Every band has to add up against the
 * account's actual experience, and the one number that must never be
 * generous is what is left to train -- a plan that counts experience the
 * account can never earn finishes short, and finishes short silently.
 */
public class SkillPlanTest
{
	private static final Gson GSON = new Gson();

	private static QuestGraph graph() throws Exception
	{
		return QuestGraph.load(GSON);
	}

	private static PlayerState account(Map<String, Integer> levels, Map<String, Long> xp)
	{
		return new PlayerState(levels, xp, new HashSet<String>(), Collections.emptyList());
	}

	private static PlayerState fresh()
	{
		return account(new HashMap<>(), new HashMap<>());
	}

	private static SkillPlan plan(PlayerState account, String skill, int target) throws Exception
	{
		QuestGraph graph = graph();
		return SkillPlan.of(graph, account, new QuestClassifier(graph, account), skill, target);
	}

	/** A fresh account can start quests that grant Cooking, and the plan finds them. */
	@Test
	public void questsThatGrantTheSkillAreFound() throws Exception
	{
		SkillPlan cooking = plan(fresh(), "Cooking", 30);
		assertFalse("a fresh account can start something that grants Cooking",
			cooking.ready().isEmpty());
		assertTrue("and the ready band is real experience", cooking.readyXp() > 0);
		for (SkillPlan.Entry entry : cooking.ready())
		{
			assertTrue(entry.questName() + " was listed with no experience", entry.xp() > 0);
		}
	}

	/** Biggest payout first, in every band. Name order buries what matters. */
	@Test
	public void everyBandLeadsWithItsBiggestPayout() throws Exception
	{
		SkillPlan plan = plan(fresh(), "Cooking", 50);
		assertOrdered(plan.ready());
		assertOrdered(plan.later());
		assertOrdered(plan.lost());
	}

	private static void assertOrdered(java.util.List<SkillPlan.Entry> entries)
	{
		for (int i = 1; i < entries.size(); i++)
		{
			assertTrue("entries are ordered by experience, descending",
				entries.get(i - 1).xp() >= entries.get(i).xp());
		}
	}

	/**
	 * The headline number. Quests cannot be counted twice and cannot be
	 * counted when they are off the table.
	 */
	@Test
	public void whatIsLeftToTrainExcludesWhatCanNeverBeEarned() throws Exception
	{
		// A pure: attack and strength capped hard, which closes a pile of
		// quests permanently and takes their experience with them.
		BuildRule cap = GSON.fromJson(
			"{\"skill\":\"Attack\",\"type\":\"HARD_CAP\",\"value\":1,\"blocking\":true}",
			BuildRule.class);
		PlayerState pure = new PlayerState(new HashMap<>(), new HashMap<>(),
			new HashSet<String>(), Arrays.asList(cap));

		SkillPlan plan = plan(pure, "Cooking", 40);
		assertEquals("train = needed - ready - later, floored at zero",
			Math.max(0L, plan.xpNeeded() - plan.readyXp() - plan.laterXp()),
			plan.xpToTrain());
		assertTrue("what is lost is never subtracted from what is left to train",
			plan.xpToTrain() >= plan.xpNeeded() - plan.readyXp() - plan.laterXp());
	}

	/**
	 * Partial progress into the current level counts. Without it the plan
	 * asks for a whole extra level the moment you are one point into one.
	 */
	@Test
	public void experienceAlreadyEarnedInsideTheCurrentLevelIsCredited() throws Exception
	{
		Map<String, Integer> levels = new HashMap<>();
		Map<String, Long> xp = new HashMap<>();
		levels.put("Cooking", 40);
		// Level 40 starts at 37,224; level 41 at 41,171.
		xp.put("Cooking", 41_000L);

		SkillPlan plan = plan(account(levels, xp), "Cooking", 41);
		assertEquals("only the last 171 experience is outstanding",
			XpTable.xpFor(41) - 41_000L, plan.xpNeeded());
	}

	/** A target already met asks for nothing. */
	@Test
	public void aTargetAlreadyReachedCostsNothing() throws Exception
	{
		Map<String, Integer> levels = new HashMap<>();
		Map<String, Long> xp = new HashMap<>();
		levels.put("Cooking", 50);
		xp.put("Cooking", XpTable.xpFor(50));

		SkillPlan plan = plan(account(levels, xp), "Cooking", 30);
		assertTrue(plan.reached());
		assertEquals(0L, plan.xpNeeded());
		assertEquals(0L, plan.xpToTrain());
	}

	/** A target above the account's own hard cap is named as a build break. */
	@Test
	public void aTargetAboveTheBuildsCapIsFlagged() throws Exception
	{
		BuildRule cap = GSON.fromJson(
			"{\"skill\":\"Ranged\",\"type\":\"HARD_CAP\",\"value\":55,\"blocking\":true}",
			BuildRule.class);
		PlayerState capped = new PlayerState(new HashMap<>(), new HashMap<>(),
			new HashSet<String>(), Arrays.asList(cap));

		assertEquals(55, plan(capped, "Ranged", 70).cappedAt());
		assertTrue(plan(capped, "Ranged", 70).targetBreaksBuild());
		assertFalse("at the cap is not over it", plan(capped, "Ranged", 55).targetBreaksBuild());
	}

	/**
	 * A soft cap carries no level. Reading its zero as a ceiling would call
	 * every target a build break for that skill.
	 */
	@Test
	public void aSoftCapIsNotACeiling() throws Exception
	{
		BuildRule soft = GSON.fromJson(
			"{\"skill\":\"Ranged\",\"type\":\"SOFT_CAP\",\"blocking\":false}",
			BuildRule.class);
		PlayerState account = new PlayerState(new HashMap<>(), new HashMap<>(),
			new HashSet<String>(), Arrays.asList(soft));

		SkillPlan plan = plan(account, "Ranged", 70);
		assertEquals(-1, plan.cappedAt());
		assertFalse(plan.targetBreaksBuild());
	}

	/** Completed quests are already in your experience and must not be offered again. */
	@Test
	public void completedQuestsAreNotOfferedAsFutureExperience() throws Exception
	{
		SkillPlan before = plan(fresh(), "Cooking", 50);
		String firstReady = before.ready().get(0).questName();

		PlayerState done = new PlayerState(new HashMap<>(), new HashMap<>(),
			new HashSet<>(Collections.singleton(firstReady)), Collections.emptyList());
		SkillPlan after = plan(done, "Cooking", 50);

		for (SkillPlan.Entry entry : after.ready())
		{
			assertFalse(firstReady + " was counted after being completed",
				entry.questName().equals(firstReady));
		}
		assertTrue("and the ready total drops by its experience",
			after.readyXp() < before.readyXp());
	}

	@Test
	public void lockedSkillDetectsNoXpAndReachedHardCapOnly() throws Exception
	{
		BuildRule noXp = BuildRule.local("Attack", BuildRule.NO_XP, 0, "");
		BuildRule cap20 = BuildRule.local("Defence", BuildRule.HARD_CAP, 20, "");
		BuildRule soft = BuildRule.local("Prayer", BuildRule.SOFT_CAP, 0, "");
		BuildRule goal = BuildRule.local("Cooking", BuildRule.GOAL, 50, "");

		Map<String, Integer> levels = new HashMap<>();
		levels.put("Attack", 1);
		levels.put("Defence", 20);
		levels.put("Prayer", 1);
		levels.put("Cooking", 50);
		Map<String, Long> xp = new HashMap<>();
		xp.put("Defence", XpTable.xpFor(20));
		xp.put("Cooking", XpTable.xpFor(50));

		PlayerState state = new PlayerState(levels, xp, new HashSet<>(),
			Arrays.asList(noXp, cap20, soft, goal));

		SkillPlan attack = plan(state, "Attack", 50);
		assertTrue(attack.locked());
		assertEquals("Attack: no XP ever", attack.lockReason());
		assertEquals(SkillPlan.BudgetState.NONE, attack.budgetState());

		SkillPlan defence = plan(state, "Defence", 40);
		assertTrue(defence.locked());
		assertEquals("Defence: capped at 20", defence.lockReason());
		assertEquals(SkillPlan.BudgetState.NONE, defence.budgetState());

		assertFalse(plan(state, "Prayer", 43).locked());
		assertFalse(plan(state, "Cooking", 60).locked());
		assertFalse(plan(state, "Mining", 50).locked());

		// Hard cap not yet reached is trainable, not locked.
		Map<String, Integer> underCapLevels = new HashMap<>();
		underCapLevels.put("Defence", 19);
		Map<String, Long> underCapXp = new HashMap<>();
		underCapXp.put("Defence", XpTable.xpFor(19));
		PlayerState underCap = new PlayerState(underCapLevels, underCapXp, new HashSet<>(),
			Collections.singletonList(cap20));
		assertFalse(plan(underCap, "Defence", 20).locked());
	}

	@Test
	public void safeToTrainBudgetMathAndThresholds() throws Exception
	{
		// Board's exact in-game numbers: target 65 Attack, ready only 117.9k, after all 107.8k,
		// from quests now 53.0k, from quests later 10.1k.
		long targetXp = XpTable.xpFor(65);
		long readyXp = 53_000L;
		long laterXp = 10_100L;
		long questXp = readyXp + laterXp;
		long currentXp = targetXp - 170_900L;
		assertEquals(117_900L, targetXp - currentXp - readyXp);
		assertEquals(107_800L, SkillPlan.safeToTrainBudget(targetXp, currentXp, questXp));
		assertEquals(SkillPlan.BudgetState.NORMAL,
			SkillPlan.budgetState(targetXp, currentXp, questXp, true));

		// At 89%, 90%, and 100% of safe-to-train budget (ceiling = 100,000, 10% = 10,000 > 5,000):
		long t = 200_000L;
		long q = 100_000L;
		assertEquals(SkillPlan.BudgetState.NORMAL, SkillPlan.budgetState(t, 89_000L, q, true));
		assertEquals(SkillPlan.BudgetState.AMBER, SkillPlan.budgetState(t, 90_000L, q, true));
		assertEquals(SkillPlan.BudgetState.RED, SkillPlan.budgetState(t, 100_000L, q, true));

		// 5k XP floor applies when 10% of ceiling is smaller than 5k (ceiling = 20,000, 10% = 2,000):
		assertEquals(SkillPlan.BudgetState.NORMAL, SkillPlan.budgetState(30_000L, 14_999L, 10_000L, true));
		assertEquals(SkillPlan.BudgetState.AMBER, SkillPlan.budgetState(30_000L, 15_000L, 10_000L, true));
		assertEquals(SkillPlan.BudgetState.RED, SkillPlan.budgetState(30_000L, 20_000L, 10_000L, true));

		// Negative budget never returns a negative number and is RED.
		assertEquals(0L, SkillPlan.safeToTrainBudget(100_000L, 95_000L, 10_000L));
		assertEquals(SkillPlan.BudgetState.RED, SkillPlan.budgetState(100_000L, 95_000L, 10_000L, true));

		// Skill with no quests to come has budget = XP to target.
		assertEquals(50_000L, SkillPlan.safeToTrainBudget(100_000L, 50_000L, 0L));

		// Skills with no cap or goal show no warning.
		assertEquals(SkillPlan.BudgetState.NONE, SkillPlan.budgetState(t, 90_000L, q, false));
		assertEquals(SkillPlan.BudgetState.NONE, SkillPlan.budgetState(t, 100_000L, q, false));
		assertEquals(SkillPlan.BudgetState.NONE, plan(fresh(), "Cooking", 50).budgetState());

		// Real plan with GOAL or HARD_CAP has active budget state, and SOFT_CAP has NONE.
		PlayerState softAccount = new PlayerState(new HashMap<>(), new HashMap<>(), new HashSet<>(),
			Collections.singletonList(BuildRule.local("Cooking", BuildRule.SOFT_CAP, 0, "")));
		assertEquals(SkillPlan.BudgetState.NONE, plan(softAccount, "Cooking", 50).budgetState());

		PlayerState goalAccount = new PlayerState(new HashMap<>(), new HashMap<>(), new HashSet<>(),
			Collections.singletonList(BuildRule.local("Cooking", BuildRule.GOAL, 50, "")));
		assertEquals(SkillPlan.BudgetState.NORMAL, plan(goalAccount, "Cooking", 50).budgetState());
	}

	@Test
	public void hardCapUsesXpBufferBeforeNextLevelForSafeToTrainAndLock() throws Exception
	{
		QuestGraph graph = graph();
		// Cap 65 Attack with default buffer 2,000 -> safe limit 494,254 (66 = 496,254).
		// Complete all Attack-rewarding quests so questXp = 0 and safeToTrainXp equals direct safe XP.
		java.util.Set<String> done = new HashSet<>();
		for (QuestGraph.Quest q : graph.quests())
		{
			for (QuestGraph.Reward r : q.rewards())
			{
				if ("Attack".equalsIgnoreCase(r.skill()))
				{
					done.add(q.name());
				}
			}
		}

		BuildRule cap65 = BuildRule.local("Attack", BuildRule.HARD_CAP, 65, "");
		Map<String, Integer> lv = new HashMap<>();
		lv.put("Attack", 65);
		Map<String, Long> xp = new HashMap<>();

		// At 481,854 XP (level 65): 12,400 XP safe -> NOT locked, NORMAL state.
		xp.put("Attack", 481_854L);
		PlayerState safe = new PlayerState(lv, xp, done, Collections.singletonList(cap65));
		SkillPlan safePlan = SkillPlan.of(graph, safe, new QuestClassifier(graph, safe), "Attack", 65, 2_000);
		assertFalse("level 65 with 12.4k safe XP left is not locked", safePlan.locked());
		assertEquals(12_400L, safePlan.safeToTrainXp());
		assertEquals(SkillPlan.BudgetState.NORMAL, safePlan.budgetState());

		// Within buffer (492,254 XP -> 2,000 left) -> AMBER.
		xp.put("Attack", 492_254L);
		PlayerState amber = new PlayerState(lv, xp, done, Collections.singletonList(cap65));
		SkillPlan amberPlan = SkillPlan.of(graph, amber, new QuestClassifier(graph, amber), "Attack", 65, 2_000);
		assertFalse(amberPlan.locked());
		assertEquals(2_000L, amberPlan.safeToTrainXp());
		assertEquals(SkillPlan.BudgetState.AMBER, amberPlan.budgetState());

		// At safe limit (494,254 XP -> 0 left) -> LOCKED.
		xp.put("Attack", 494_254L);
		PlayerState atLimit = new PlayerState(lv, xp, done, Collections.singletonList(cap65));
		SkillPlan atLimitPlan = SkillPlan.of(graph, atLimit, new QuestClassifier(graph, atLimit), "Attack", 65, 2_000);
		assertTrue("at safe limit at cap level is locked", atLimitPlan.locked());
		assertEquals(0L, atLimitPlan.safeToTrainXp());

		// Per-rule override buffer 1500 -> limit 494,754 -> at 494,254 still 500 XP safe (AMBER).
		BuildRule override = BuildRule.local("Attack", BuildRule.HARD_CAP, 65, "", 1_500);
		PlayerState ovState = new PlayerState(lv, xp, done, Collections.singletonList(override));
		SkillPlan ovPlan = SkillPlan.of(graph, ovState, new QuestClassifier(graph, ovState), "Attack", 65, 2_000);
		assertFalse(ovPlan.locked());
		assertEquals(500L, ovPlan.safeToTrainXp());
		assertEquals(SkillPlan.BudgetState.AMBER, ovPlan.budgetState());
	}

	@Test
	public void defaultTargetUsesRuleLevelOrCurrentPlusFiveCappedAt99()
	{
		BuildRule hardCap = BuildRule.local("Attack", BuildRule.HARD_CAP, 65, "");
		BuildRule goal = BuildRule.local("Strength", BuildRule.GOAL, 80, "");
		BuildRule noXp = BuildRule.local("Defence", BuildRule.NO_XP, 0, "");
		BuildRule softCap = BuildRule.local("Prayer", BuildRule.SOFT_CAP, 0, "");
		BuildRule lowCap = BuildRule.local("Defence", BuildRule.HARD_CAP, 1, "");

		assertEquals(65, SkillPlan.defaultTarget(61, hardCap));
		assertEquals(80, SkillPlan.defaultTarget(70, goal));
		assertEquals(6, SkillPlan.defaultTarget(1, noXp));
		assertEquals(45, SkillPlan.defaultTarget(40, softCap));
		assertEquals(66, SkillPlan.defaultTarget(61, null));
		assertEquals(99, SkillPlan.defaultTarget(96, null));
		assertEquals(99, SkillPlan.defaultTarget(99, null));
		assertEquals(2, SkillPlan.defaultTarget(1, lowCap));
	}

	@Test
	public void capVerdictsBufferOverrideAndCrossingQuest() throws Exception
	{
		QuestGraph graph = graph();
		java.util.Set<String> keep = new HashSet<>(Arrays.asList(
			"Vampyre Slayer", "Death Plateau", "The Fremennik Trials",
			"Heroes' Quest", "Underground Pass", "Fairytale I - Growing Pains"));
		java.util.Set<String> done = new HashSet<>();
		for (QuestGraph.Quest q : graph.quests())
		{
			for (QuestGraph.Reward r : q.rewards())
			{
				if ("Attack".equalsIgnoreCase(r.skill()) && !keep.contains(q.name()))
				{
					done.add(q.name());
				}
			}
		}

		// Attack 65 at 491,000 XP, cap 65, default buffer 2,000 -> safeLimit 494,254, 66 at 496,254.
		BuildRule cap65 = BuildRule.local("Attack", BuildRule.HARD_CAP, 65, "");
		Map<String, Integer> lv = new HashMap<>();
		lv.put("Attack", 65);
		Map<String, Long> xp = new HashMap<>();
		xp.put("Attack", 491_000L);
		PlayerState st = new PlayerState(lv, xp, done, Collections.singletonList(cap65));
		SkillPlan p = SkillPlan.of(graph, st, new QuestClassifier(graph, st), "Attack", 65, 2_000);

		assertEquals(3_254L, p.rawSafeXp());
		assertEquals(SkillPlan.BudgetState.NORMAL, p.verdictState(2_000L));
		assertNull(p.safeLimitWarning(2_000L));
		assertEquals("+2,000 Attack -> 493,000 / 494,254 safe (66 at 496,254)", p.verdictText(2_000L));
		// Inside the 2,000 buffer [494,254, 496,254): AMBER with explicit over-limit warning.
		assertEquals(SkillPlan.BudgetState.AMBER, p.verdictState(3_500L));
		assertEquals("Takes you past your safe limit (246 XP over)", p.safeLimitWarning(3_500L));
		assertEquals("+3,500 Attack -> 494,500 / 494,254 safe (66 at 496,254)"
			+ " - Takes you past your safe limit (246 XP over)", p.verdictText(3_500L));
		// Crossing into 66 (>= 496,254): RED (no amber safe-limit warning).
		assertEquals(SkillPlan.BudgetState.RED, p.verdictState(5_500L));
		assertNull(p.safeLimitWarning(5_500L));
		assertEquals("+5,500 Attack -> would take you to 66: over your cap", p.verdictText(5_500L));
		// Vampyre Slayer (+4,825) alone crosses safeLimit 494,254 (491,000 + 4,825 = 495,825).
		assertEquals("Vampyre Slayer", p.crossingQuest());
		// Cumulative ready (4,825 + 3,000 + 2,812 = 10,637) crosses into 66 -> RED.
		assertEquals(SkillPlan.BudgetState.RED, p.verdictState(p.readyXp()));

		// Per-rule buffer 1500 shifts safeLimit to 494,754 -> +3,500 (494,500) flips from AMBER to NORMAL.
		BuildRule cap1500 = BuildRule.local("Attack", BuildRule.HARD_CAP, 65, "", 1_500);
		PlayerState st1500 = new PlayerState(lv, xp, done, Collections.singletonList(cap1500));
		SkillPlan p1500 = SkillPlan.of(graph, st1500, new QuestClassifier(graph, st1500), "Attack", 65, 2_000);
		assertEquals(SkillPlan.BudgetState.NORMAL, p1500.verdictState(3_500L));
		assertNull(p1500.safeLimitWarning(3_500L));
		assertEquals("+3,500 Attack -> 494,500 / 494,754 safe (66 at 496,254)", p1500.verdictText(3_500L));
	}

	@Test
	public void planCacheReusesPlansAndInvalidatesOnRuleQuestOrLevelChange() throws Exception
	{
		QuestGraph graph = graph();
		SkillPlan.Cache cache = new SkillPlan.Cache();
		java.util.List<BuildRule> rules = Collections.singletonList(
			BuildRule.local("Attack", BuildRule.HARD_CAP, 65, ""));

		Map<String, Integer> lv = new HashMap<>();
		lv.put("Attack", 65);
		Map<String, Long> xp = new HashMap<>();
		xp.put("Attack", 450_000L);
		PlayerState s1 = new PlayerState(lv, xp, new HashSet<>(), rules);

		// First cappedQuestXp builds Attack's plan once; repeat call and matching skillPlan hit cache.
		Map<Skill, Long> first = cache.cappedQuestXp(graph, s1, rules, 2_000);
		assertTrue(first.get(Skill.ATTACK) > 0L);
		assertEquals(1, cache.builds());

		PlayerState s1Copy = new PlayerState(new HashMap<>(lv), new HashMap<>(xp), new HashSet<>(),
			Collections.singletonList(BuildRule.local("Attack", BuildRule.HARD_CAP, 65, "")));
		assertSame("unchanged rules/quests/levels must return cached map",
			first, cache.cappedQuestXp(graph, s1Copy, rules, 2_000));
		assertEquals(1, cache.builds());

		SkillPlan atkPlan = cache.plan(graph, s1Copy, "Attack", 65, 2_000);
		assertEquals("matching skillPlan must reuse plan built by cappedQuestXp", 1, cache.builds());
		assertSame(atkPlan, cache.plan(graph, s1Copy, "Attack", 65, 2_000));
		assertEquals(1, cache.builds());

		// Within-level XP gain does not rebuild cappedQuestXp, but skillPlan updates for the viewed skill.
		Map<String, Long> xp2 = new HashMap<>(xp);
		xp2.put("Attack", 451_000L);
		PlayerState sXp = new PlayerState(lv, xp2, new HashSet<>(), rules);
		assertSame(first, cache.cappedQuestXp(graph, sXp, rules, 2_000));
		assertEquals(1, cache.builds());
		SkillPlan updatedAtk = cache.plan(graph, sXp, "Attack", 65, 2_000);
		assertEquals(451_000L, updatedAtk.currentXp());
		assertEquals(2, cache.builds());

		// Completing a quest invalidates and recomputes cappedQuestXp.
		PlayerState sQuest = new PlayerState(lv, xp2,
			new HashSet<>(Collections.singleton("Vampyre Slayer")), rules);
		Map<Skill, Long> afterQuest = cache.cappedQuestXp(graph, sQuest, rules, 2_000);
		assertTrue(afterQuest.get(Skill.ATTACK) < first.get(Skill.ATTACK));
		assertEquals(3, cache.builds());

		// Changing a build rule invalidates and recomputes.
		java.util.List<BuildRule> rules2 = Collections.singletonList(
			BuildRule.local("Attack", BuildRule.HARD_CAP, 60, ""));
		PlayerState sRule = new PlayerState(lv, xp2,
			new HashSet<>(Collections.singleton("Vampyre Slayer")), rules2);
		cache.cappedQuestXp(graph, sRule, rules2, 2_000);
		assertEquals(4, cache.builds());

		// Changing a skill level invalidates and recomputes.
		Map<String, Integer> lv2 = new HashMap<>(lv);
		lv2.put("Strength", 50);
		PlayerState sLevel = new PlayerState(lv2, xp2,
			new HashSet<>(Collections.singleton("Vampyre Slayer")), rules2);
		cache.cappedQuestXp(graph, sLevel, rules2, 2_000);
		assertEquals(5, cache.builds());

		// clear() drops cached entries.
		cache.clear();
		cache.cappedQuestXp(graph, sLevel, rules2, 2_000);
		assertEquals(6, cache.builds());
	}
}
