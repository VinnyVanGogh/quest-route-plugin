package com.vinnyvangogh.questroute;

import com.google.gson.annotations.SerializedName;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.EqualsAndHashCode;
import net.runelite.api.Skill;

/**
 * One skill's declared limit.
 *
 * <p>The distinction that matters is {@link #blocking}: NO_XP and HARD_CAP end
 * a build if crossed, while SOFT_CAP and GOAL only inform. Drawing them the
 * same would turn "you are approaching a goal" into "you are about to ruin
 * your account", and the second warning stops meaning anything if it fires for
 * the first.
 */
@EqualsAndHashCode
class BuildRule
{
	/** Rule types, verbatim as stored. */
	static final String NO_XP = "NO_XP";
	static final String HARD_CAP = "HARD_CAP";
	static final String SOFT_CAP = "SOFT_CAP";
	static final String GOAL = "GOAL";
	static final int DEFAULT_XP_BUFFER = 2_000;

	@SerializedName("skill")
	private String skill;

	@SerializedName("type")
	private String type;

	/** The cap or target level. Absent — and so zero — when the rule carries none. */
	@SerializedName("value")
	private int value;

	@SerializedName("blocking")
	private boolean blocking;

	@SerializedName("note")
	private String note;

	@SerializedName("buffer")
	private Integer buffer;

	/**
	 * A rule the player wrote in the plugin's own editor. See {@link
	 * LocalBuildRules} for where they are kept.
	 */
	static BuildRule local(String skill, String type, int value, String note)
	{
		return local(skill, type, value, note, null);
	}

	static BuildRule local(String skill, String type, int value, String note, Integer buffer)
	{
		BuildRule rule = new BuildRule();
		rule.skill = skill;
		rule.type = type;
		rule.value = value;
		rule.note = note;
		rule.blocking = NO_XP.equals(type) || HARD_CAP.equals(type);
		rule.buffer = HARD_CAP.equals(type) && buffer != null && buffer >= 0 ? buffer : null;
		return rule;
	}

	boolean hasBuffer()
	{
		return buffer != null && buffer >= 0;
	}

	Integer buffer()
	{
		return buffer;
	}

	int effectiveBuffer(int globalBuffer)
	{
		return hasBuffer() ? buffer : Math.max(0, globalBuffer);
	}

	static long safeLimit(int cap, int buffer)
	{
		return Math.max(0L, XpTable.xpFor(cap + 1) - Math.max(0, buffer));
	}

	long safeLimit(int globalBuffer)
	{
		return safeLimit(value, effectiveBuffer(globalBuffer));
	}

	static long safeXpLeft(int cap, long currentXp, int buffer)
	{
		return Math.max(0L, safeLimit(cap, buffer) - currentXp);
	}

	static SkillPlan.BudgetState capState(long remaining, int buffer)
	{
		if (remaining <= 0L)
		{
			return SkillPlan.BudgetState.RED;
		}
		return remaining <= Math.max(0, buffer) ? SkillPlan.BudgetState.AMBER : SkillPlan.BudgetState.NORMAL;
	}

	String skillName()
	{
		return skill == null ? "" : skill;
	}

	String type()
	{
		return type == null ? "" : type;
	}

	int value()
	{
		return value;
	}

	/** Whether the rule carries a level at all. SOFT_CAP never does. */
	boolean hasValue()
	{
		return value > 0;
	}

	/**
	 * Whether crossing this rule ends the build.
	 *
	 * Derived from the type as well as read from the wire, and the two are
	 * OR-ed rather than the field being trusted alone. The flag is absent
	 * from the generated planner vectors, and
	 * trusting the field alone made every rule in the vectors non-blocking --
	 * 94 of 218 verdicts silently came back ELIGIBLE for quests that end a
	 * pure. The type is the fact; the flag can mark something new as
	 * blocking.
	 */
	boolean blocking()
	{
		return blocking || NO_XP.equals(type()) || HARD_CAP.equals(type());
	}

	String note()
	{
		return note == null ? "" : note;
	}

	/**
	 * The client Skill this rule is about, or null when questpath names one
	 * this client does not know.
	 *
	 * Null rather than a guess: a skill questpath knows and the client does
	 * not is a real disagreement, and the panel says so instead of silently
	 * dropping a rule that might be the one ending the build.
	 */
	Skill skill()
	{
		for (Skill candidate : Skill.values())
		{
			if (candidate.getName().equalsIgnoreCase(skillName()))
			{
				return candidate;
			}
		}
		return null;
	}

	/** A short description of the limit, for a row that already names the skill. */
	String describe()
	{
		switch (type())
		{
			case NO_XP:
				return "no xp at all";
			case HARD_CAP:
				return hasValue() ? "capped at " + value : "capped";
			case SOFT_CAP:
				return "warns, never blocks";
			case GOAL:
				return hasValue() ? "goal " + value : "goal";
			default:
				// A type this build does not know. Shown rather than hidden:
				// questpath added something, and a rule silently missing from
				// this list is worse than one rendered plainly.
				return type();
		}
	}

	/**
	 * Orders rules the way they matter: what ends a build first, then caps,
	 * then goals, and alphabetically within each.
	 */
	static List<BuildRule> ordered(List<BuildRule> rules)
	{
		List<BuildRule> out = new ArrayList<>(rules);
		Collections.sort(out, (a, b) ->
		{
			int byWeight = Integer.compare(weight(a), weight(b));
			return byWeight != 0 ? byWeight : a.skillName().compareToIgnoreCase(b.skillName());
		});
		return out;
	}

	private static int weight(BuildRule rule)
	{
		switch (rule.type())
		{
			case NO_XP:
				return 0;
			case HARD_CAP:
				return 1;
			case SOFT_CAP:
				return 2;
			case GOAL:
				return 3;
			default:
				return 4;
		}
	}
}
