package com.vinnyvangogh.questroute;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.runelite.api.Skill;

/**
 * Rule-aware filtering and ordering for "cost of the next combat level".
 *
 * <p>The raw cheapest step is often one a build rule forbids: Defence 3 (+2)
 * is the cheapest way up for a 1 Defence pure, and Attack 67 (+2) is offered
 * even when Attack is capped at 65. Steps forbidden by a blocking rule
 * (NO_XP, at or past a HARD_CAP, or crossing its safe XP limit) are omitted so
 * the overlay and sidebar only offer skills that can legally take the next
 * combat level. When no allowed skill remains, callers render a single-line
 * notice.
 */
final class CostAdvice
{
	private CostAdvice()
	{
	}

	/** One allowed step: raise {@code skill} by {@code delta} to {@code target}. */
	static final class Step
	{
		final Skill skill;
		final int delta;
		final int target;

		Step(Skill skill, int delta, int target)
		{
			this.skill = skill;
			this.delta = delta;
			this.target = target;
		}
	}

	/**
	 * The reason a blocking rule forbids taking {@code skill} to {@code target},
	 * or null when none does. NO_XP forbids any gain; HARD_CAP forbids going
	 * past its cap or reaching or crossing its safe XP limit. SOFT_CAP and GOAL
	 * never block.
	 */
	static String blockedBy(List<BuildRule> rules, Skill skill, int target)
	{
		return blockedBy(rules, skill, target, BuildRule.DEFAULT_XP_BUFFER);
	}

	static String blockedBy(List<BuildRule> rules, Skill skill, int target, int globalBuffer)
	{
		if (rules == null)
		{
			return null;
		}
		for (BuildRule rule : rules)
		{
			if (rule.skill() != skill)
			{
				continue;
			}
			if (BuildRule.NO_XP.equals(rule.type()))
			{
				return "no xp rule";
			}
			if (BuildRule.HARD_CAP.equals(rule.type()) && rule.hasValue()
				&& (target > rule.value() || XpTable.xpFor(target) >= rule.safeLimit(globalBuffer)))
			{
				return "capped at " + rule.value();
			}
		}
		return null;
	}

	/**
	 * Allowed steps only, cheapest first. A skill whose xp is unknown (negative
	 * cost) sorts last rather than as free.
	 */
	static List<Step> order(Map<Skill, Integer> deltas, CombatStats stats, SkillXp xp, List<BuildRule> rules)
	{
		return order(deltas, stats, xp, rules, BuildRule.DEFAULT_XP_BUFFER);
	}

	static List<Step> order(Map<Skill, Integer> deltas, CombatStats stats, SkillXp xp,
		List<BuildRule> rules, int globalBuffer)
	{
		List<Step> steps = new ArrayList<>();
		for (Map.Entry<Skill, Integer> entry : deltas.entrySet())
		{
			Skill skill = entry.getKey();
			int target = stats.get(skill) + entry.getValue();
			if (blockedBy(rules, skill, target, globalBuffer) == null)
			{
				steps.add(new Step(skill, entry.getValue(), target));
			}
		}
		steps.sort(Comparator.comparingLong(s ->
		{
			long cost = xp.toLevel(s.skill, s.target);
			return cost < 0 ? Long.MAX_VALUE : cost;
		}));
		return steps;
	}
}
