package com.vinnyvangogh.questroute;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.runelite.api.Skill;
import static com.vinnyvangogh.questroute.OverlayTheme.*;

/**
 * The whole reason questpath exists, on screen: how much room is left before
 * a declared build rule ends the account.
 *
 * <p>The sidebar already renders this correctly -- see
 * {@code QuestRoutePanel.buildRulesBlock} and {@code ruleColor} -- and this
 * overlay carries the same reasoning rather than reinventing it: blocking
 * rules (NO_XP, HARD_CAP) are the ones that ruin a pure and are drawn as
 * warnings that escalate as the account closes in; informational ones
 * (SOFT_CAP, GOAL) never turn that colour, because a goal drawn like a cap
 * turns "approaching a target" into "about to ruin your account", and the
 * real warning stops meaning anything the first time it cries wolf.
 */
class BuildRulesOverlay extends QuestRouteOverlay
{
	/** Rows shown per group before the rest collapse into a "+N more" note. */
	private static final int MAX_ROWS = 10;

	BuildRulesOverlay(QuestRoutePlugin plugin, QuestRouteConfig config, OverlayIcons icons)
	{
		super(plugin, config, icons, "Build rules");
	}

	@Override
	boolean enabled(QuestRouteConfig config)
	{
		return config.overlayBuildRules();
	}

	@Override
	PanelWidth width(QuestRouteConfig config)
	{
		return config.overlayBuildRulesWidth();
	}

	@Override
	PanelListLength length(QuestRouteConfig config)
	{
		return config.overlayBuildRulesLength();
	}

	@Override
	List<OverlayRow> rows(OverlaySnapshot snapshot, OverlayContext ctx)
	{
		List<BuildRule> rules = snapshot.buildRules();
		if (rules.isEmpty())
		{
			// Never "unconstrained": empty means no rule has been entered, not
			// a clean bill of health. Telling a pure their build has no limits
			// when nobody has said so yet is the one wrong answer this panel
			// could give.
			return Collections.singletonList(OverlayRow.note(
				"No build rules yet. Add them in the Combat tab.",
				MUTED));
		}

		BuildRuleSections sections = config.overlayBuildRulesSections();
		int xpBuffer = config.xpBuffer();

		CombatStats stats = snapshot.stats();
		SkillXp xp = snapshot.xp();
		List<BuildRule> ordered = BuildRule.ordered(rules);

		List<BuildRule> blocking = new ArrayList<>();
		List<BuildRule> informational = new ArrayList<>();
		for (BuildRule rule : ordered)
		{
			(rule.blocking() ? blocking : informational).add(rule);
		}

		List<OverlayRow> rows = new ArrayList<>();

		BuildRule closest = sections.showsBlocking() ? closestToBreaking(blocking, stats, xp, xpBuffer) : null;
		if (closest != null)
		{
			rows.add(closestBar(closest, stats, xp, xpBuffer));
			rows.add(OverlayRow.spacer(2));
		}

		if (sections.showsBlocking() && !blocking.isEmpty())
		{
			rows.add(OverlayRow.header("Blocking"));
			addRuleRows(rows, blocking, stats, xp, xpBuffer, snapshot.cappedQuestXp(), ctx);
		}

		if (sections.showsInformational() && !informational.isEmpty())
		{
			rows.add(OverlayRow.header("Informational"));
			addRuleRows(rows, informational, stats, xp, xpBuffer, Collections.emptyMap(), ctx);
		}

		return rows;
	}

	static long xpOf(Skill skill, SkillXp xp)
	{
		return skill != null && xp != null && xp.known(skill) ? xp.get(skill) : -1L;
	}

	static int levelOf(Skill skill, CombatStats stats, long currentXp)
	{
		if (skill == null)
		{
			return -1;
		}
		if (stats != null && stats.get(skill) >= 0)
		{
			return stats.get(skill);
		}
		return currentXp >= 0L ? XpTable.levelFor(currentXp) : -1;
	}

	private static BuildRule closestToBreaking(List<BuildRule> blocking, CombatStats stats,
		SkillXp xp, int globalBuffer)
	{
		BuildRule best = null;
		long bestDistance = Long.MAX_VALUE;
		for (BuildRule rule : blocking)
		{
			Skill skill = rule.skill();
			if (skill == null || !rule.hasValue())
			{
				continue;
			}
			long curXp = xpOf(skill, xp);
			int level = levelOf(skill, stats, curXp);
			if (level < 0 && curXp < 0L)
			{
				continue;
			}
			long distance = curXp >= 0L
				? rule.safeLimit(globalBuffer) - curXp
				: (long) (rule.value() - level) * 1_000_000L;
			if (distance < bestDistance)
			{
				bestDistance = distance;
				best = rule;
			}
		}
		return best;
	}

	private static OverlayRow closestBar(BuildRule rule, CombatStats stats, SkillXp xp, int globalBuffer)
	{
		Skill skill = rule.skill();
		long curXp = xpOf(skill, xp);
		int level = levelOf(skill, stats, curXp);
		double fraction;
		if (curXp >= 0L)
		{
			long limit = rule.safeLimit(globalBuffer);
			fraction = limit <= 0L ? 1.0 : curXp / (double) limit;
		}
		else
		{
			fraction = rule.value() == 0 ? 1.0 : level / (double) rule.value();
		}
		Color color = ruleColor(rule, level, curXp, globalBuffer);
		String label = skillLabel(rule, skill, level, curXp);
		String caption = headroom(rule, level, curXp, globalBuffer);
		return OverlayRow.bar(label, caption, fraction, color);
	}

	private static void addRuleRows(List<OverlayRow> rows, List<BuildRule> section, CombatStats stats,
		SkillXp xp, int buf, Map<Skill, Long> qXp, OverlayContext ctx)
	{
		int shown = Math.min(ctx.listCap(MAX_ROWS), section.size());
		for (int i = 0; i < shown; i++)
		{
			BuildRule r = section.get(i);
			rows.add(ruleRow(r, stats, xp, buf));
			Skill s = r.skill();
			long cur = xpOf(s, xp);
			Long q = s == null ? null : qXp.get(s);
			if (q != null && q > 0L && isHardCapWithXp(r, cur))
			{
				long raw = r.safeLimit(buf) - cur;
				if (raw > 0L)
				{
					long after = Math.max(0L, raw - q);
					rows.add(OverlayRow.note(XpTable.format(after) + " if you still do the quests",
						after == 0L ? BAD : MUTED));
				}
			}
		}
		int more = section.size() - shown;
		if (more > 0)
		{
			rows.add(OverlayRow.overflow("+ " + more + " more"));
		}
	}

	private static OverlayRow ruleRow(BuildRule rule, CombatStats stats, SkillXp xp, int globalBuffer)
	{
		Skill skill = rule.skill();
		long curXp = xpOf(skill, xp);
		int level = levelOf(skill, stats, curXp);
		String label = skillLabel(rule, skill, level, curXp);
		String right = headroom(rule, level, curXp, globalBuffer);
		Color color = ruleColor(rule, level, curXp, globalBuffer);

		if (skill != null)
		{
			return OverlayRow.skill(skill, label, right, TEXT, color);
		}
		return OverlayRow.line(label, right, TEXT, color);
	}

	private static String skillLabel(BuildRule rule, Skill skill, int level, long curXp)
	{
		String name = skill == null ? rule.skillName() : skillName(skill);
		if (level < 0)
		{
			return name;
		}
		if (BuildRule.HARD_CAP.equals(rule.type()) && rule.hasValue() && curXp >= 0L && level < rule.value())
		{
			return name + " " + level + "/" + rule.value();
		}
		return name + " " + level;
	}

	private static boolean isHardCapWithXp(BuildRule rule, long curXp)
	{
		return BuildRule.HARD_CAP.equals(rule.type()) && rule.hasValue() && curXp >= 0L;
	}

	static String headroom(BuildRule rule, int level, long curXp, int globalBuffer)
	{
		if (BuildRule.NO_XP.equals(rule.type()))
		{
			return "no xp";
		}
		if (isHardCapWithXp(rule, curXp))
		{
			long rem = rule.safeLimit(globalBuffer) - curXp;
			return rem > 0L ? XpTable.format(rem) + " xp safe"
				: (level > rule.value() ? "over " + rule.value() : "0 xp safe");
		}
		if (rule.hasValue() && level >= 0 && level < rule.value())
		{
			return (rule.value() - level) + " to " + rule.value();
		}
		return rule.describe();
	}

	static Color ruleColor(BuildRule rule, int level, long curXp, int globalBuffer)
	{
		if (!rule.blocking())
		{
			return MUTED;
		}
		if (BuildRule.NO_XP.equals(rule.type()))
		{
			return BAD;
		}
		if (isHardCapWithXp(rule, curXp))
		{
			SkillPlan.BudgetState s = BuildRule.capState(rule.safeLimit(globalBuffer) - curXp,
				rule.effectiveBuffer(globalBuffer));
			return s == SkillPlan.BudgetState.RED ? BAD
				: s == SkillPlan.BudgetState.AMBER ? WARN : GOOD;
		}
		return levelColor(rule, level);
	}

	private static Color levelColor(BuildRule rule, int level)
	{
		if (level < 0 || !rule.hasValue())
		{
			return WARN;
		}
		if (level >= rule.value())
		{
			return BAD;
		}
		return level >= rule.value() - 1 ? WARN : GOOD;
	}

	private static String skillName(Skill skill)
	{
		String name = skill.getName();
		return name.substring(0, 1).toUpperCase() + name.substring(1).toLowerCase();
	}
}
