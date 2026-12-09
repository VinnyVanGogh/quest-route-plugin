package com.vinnyvangogh.questroute;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The named builds the Quest Route web app offers on its setup page, with the
 * same slugs, the same rules and the same defaults, so choosing "1 Defence
 * pure" here and there means the same limits.
 *
 * <p>Ported from the web app's {@code internal/builds/presets.go}. A cap of 99
 * is not listed: it forbids nothing, and a rule that forbids nothing is noise
 * in the rules list. Goals are kept, because they warn.
 *
 * <p>A preset is only a bundle of {@link BuildRule}s. Applying one writes those
 * rules through {@link LocalBuildRules}, after which they are ordinary local
 * rules and can be edited one by one like any other.
 */
final class BuildPresets
{
	/** Which half of the game a preset belongs to, matching the web app's "f2p"/"members". */
	enum Category
	{
		F2P("Free-to-play"),
		MEMBERS("Members");

		private final String label;

		Category(String label)
		{
			this.label = label;
		}

		String label()
		{
			return label;
		}
	}

	/** One preset: slug (stored, frozen), label (shown), and its rules. */
	static final class Preset
	{
		private final String slug;
		private final String label;
		private final Category category;
		private final List<BuildRule> rules;

		Preset(String slug, String label, Category category, BuildRule... rules)
		{
			this.slug = slug;
			this.label = label;
			this.category = category;
			this.rules = Collections.unmodifiableList(Arrays.asList(rules));
		}

		String slug()
		{
			return slug;
		}

		String label()
		{
			return label;
		}

		Category category()
		{
			return category;
		}

		List<BuildRule> rules()
		{
			return rules;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	private static final Category F = Category.F2P, M = Category.MEMBERS;
	private static final String ATT = "Attack", STR = "Strength", DEF = "Defence",
		HP = "Hitpoints", RNG = "Ranged", MAG = "Magic", PRY = "Prayer";

	private static Preset p(String s, String l, Category c, BuildRule... r)
	{
		return new Preset(s, l, c, r);
	}

	private static BuildRule no(String skill)
	{
		return BuildRule.local(skill, BuildRule.NO_XP, 0, "");
	}

	private static BuildRule cap(String skill, int level)
	{
		return BuildRule.local(skill, BuildRule.HARD_CAP, level, "");
	}

	private static BuildRule goal(String skill, int level)
	{
		return BuildRule.local(skill, BuildRule.GOAL, level, "");
	}

	static final List<Preset> ALL = Collections.unmodifiableList(Arrays.asList(
		p("f2p_one_defence_pure", "F2P 1 Defence pure", F, no(DEF), cap(ATT, 40), cap(PRY, 45), goal(STR, 99), goal(HP, 99)),
		p("f2p_rune_warhammer_pure", "F2P rune warhammer pure", F, no(ATT), no(DEF), cap(RNG, 67), cap(MAG, 67), cap(PRY, 31)),
		p("f2p_20_attack_tier", "F2P 20 Attack tier", F, cap(ATT, 20), no(DEF), cap(RNG, 79), cap(MAG, 79), cap(PRY, 31)),
		p("f2p_30_attack_tier", "F2P 30 Attack tier", F, cap(ATT, 30), no(DEF), cap(RNG, 86), cap(MAG, 86), cap(PRY, 31)),
		p("f2p_40_attack_melee_pure", "F2P 40 Attack melee pure", F, cap(ATT, 40), no(DEF), cap(RNG, 40), cap(MAG, 93), cap(PRY, 43)),
		p("f2p_adamant_pure", "F2P adamant pure", F, cap(DEF, 30), cap(ATT, 49), cap(PRY, 44)),
		p("f2p_rune_pure", "F2P rune pure", F, cap(DEF, 40), cap(ATT, 49), cap(PRY, 45)),
		p("members_one_defence_pure_50", "1 Defence pure (50 Attack)", M, no(DEF), cap(ATT, 50), goal(PRY, 31)),
		p("members_one_defence_pure_60", "1 Defence pure (60 Attack)", M, no(DEF), cap(ATT, 60), goal(PRY, 52)),
		p("members_one_defence_pure_75", "1 Defence pure (75 Attack)", M, no(DEF), cap(ATT, 75), goal(PRY, 63)),
		p("members_13_defence_pure", "13 Defence pure", M, cap(DEF, 13)),
		p("members_20_defence_initiate_pure", "20 Defence initiate pure", M, cap(DEF, 20)),
		p("members_25_defence_clan_pure", "25 Defence clan pure", M, cap(DEF, 25), goal(ATT, 99), goal(PRY, 99)),
		p("members_40_defence_rune_pure", "40 Defence rune pure", M, cap(DEF, 40)),
		p("members_void_pure", "Void pure", M, cap(DEF, 42), cap(HP, 42), goal(ATT, 42), goal(STR, 42), goal(RNG, 42), goal(MAG, 42), goal(PRY, 22)),
		p("members_berserker_45_50", "Berserker pure (50 Attack)", M, cap(DEF, 45), cap(ATT, 50), cap(RNG, 90), cap(MAG, 94), goal(HP, 80)),
		p("members_berserker_45_60", "Berserker pure (60 Attack)", M, cap(DEF, 45), cap(ATT, 60), cap(MAG, 94), goal(HP, 90)),
		p("members_berserker_45_75", "Berserker pure (75 Attack)", M, cap(DEF, 45), cap(ATT, 75), cap(MAG, 94), goal(HP, 99)),
		p("members_obsidian_mauler_1def", "Obsidian mauler (1 Defence)", M, no(ATT), no(DEF), no(PRY), cap(MAG, 50)),
		p("members_obsidian_zerker_45def", "Obsidian zerker (45 Defence)", M, no(ATT), cap(DEF, 45), cap(MAG, 50)),
		p("members_obsidian_tank_60def", "Obsidian tank (60 Defence)", M, no(ATT), cap(DEF, 60), cap(MAG, 50)),
		p("members_obsidian_tank_75def", "Obsidian tank (75 Defence)", M, no(ATT), cap(DEF, 75), cap(MAG, 50)),
		p("members_moon_pure_50def", "Moon pure (50 Defence)", M, cap(DEF, 50), cap(ATT, 60)),
		p("members_defence_pure_tank", "Defence pure tank", M, no(ATT), no(STR), no(RNG), no(MAG), no(PRY), goal(DEF, 75)),
		p("members_medium_level_build", "Medium level build", M, cap(DEF, 70), cap(ATT, 75), goal(STR, 99), goal(PRY, 77)),
		p("skiller", "Skiller (no combat XP)", M, no(ATT), no(STR), no(DEF), no(HP), no(RNG), no(MAG), no(PRY)),
		p("owner_pure", "Owner pure", M, no(ATT), no(DEF), no(PRY), cap(HP, 28), cap(STR, 84), cap(RNG, 55), cap(MAG, 55))));

	private BuildPresets()
	{
	}

	/** The preset with this slug, or null (a slug from a newer build). */
	static Preset find(String slug)
	{
		if (slug == null)
		{
			return null;
		}
		for (Preset preset : ALL)
		{
			if (preset.slug().equals(slug))
			{
				return preset;
			}
		}
		return null;
	}

	/** Presets of one category, in the web app's order. */
	static List<Preset> of(Category category)
	{
		List<Preset> out = new ArrayList<>();
		for (Preset preset : ALL)
		{
			if (preset.category() == category)
			{
				out.add(preset);
			}
		}
		return out;
	}

	/**
	 * The preset whose rules are exactly these, or null: how a saved set of
	 * rules is recognised as a named build again. Order and notes are ignored.
	 */
	static Preset identify(List<BuildRule> rules)
	{
		if (rules == null || rules.isEmpty())
		{
			return null;
		}
		for (Preset preset : ALL)
		{
			if (sameRules(preset.rules(), rules))
			{
				return preset;
			}
		}
		return null;
	}

	private static boolean sameRules(List<BuildRule> a, List<BuildRule> b)
	{
		if (a.size() != b.size())
		{
			return false;
		}
		for (BuildRule rule : a)
		{
			boolean found = false;
			for (BuildRule other : b)
			{
				if (rule.skillName().toLowerCase(Locale.ROOT).equals(other.skillName().toLowerCase(Locale.ROOT))
					&& rule.type().equals(other.type()) && rule.value() == other.value())
				{
					found = true;
					break;
				}
			}
			if (!found)
			{
				return false;
			}
		}
		return true;
	}
}
