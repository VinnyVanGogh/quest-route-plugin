package com.vinnyvangogh.questroute;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.runelite.api.Skill;

/**
 * Reads, writes and edits the player's own build rules as a JSON string.
 *
 * <p>Pure: {@code String} in, {@code String} out, with no {@code
 * ConfigManager} and no client. {@link LocalBuildRules} is the thin adapter
 * that puts the result somewhere — exactly the split {@link LoadoutCodec} and
 * {@link LoadoutStore} already use, and for the same reason: {@code
 * ConfigManager} has only a private constructor and cannot be faked in a test
 * without Mockito, which this project does not depend on. All the logic worth
 * testing therefore lives here, where {@link BuildRuleCodecTest} can reach it.
 *
 * <p><b>One rule per skill.</b> Two rules on one skill is not a richer
 * expression of intent, it is an ambiguity — "no XP at all" and "cap at 40"
 * cannot both be obeyed — so {@link #set} replaces rather than appends, and
 * decoding collapses a duplicate to the last one seen rather than letting the
 * advisor pick whichever it happened to iterate first.
 */
final class BuildRuleCodec
{
	private BuildRuleCodec()
	{
	}

	/**
	 * Parses stored rules, or an empty list.
	 *
	 * <p>Unparseable stored text returns empty rather than throwing. A
	 * corrupt config value is not worth taking the plugin down for, and the
	 * consequence of returning empty is well-defined and visible: the editor
	 * shows no rules, which the player can see and fix. The alternative —
	 * throwing from a config read on startup — is a plugin that will not
	 * load and says nothing about why.
	 */
	static List<BuildRule> decode(Gson gson, String json)
	{
		if (json == null || json.trim().isEmpty())
		{
			return Collections.emptyList();
		}
		// An array class rather than a Gson type token for List<BuildRule>:
		// the token is a reflection type, and this plugin keeps reflection out
		// of src/main entirely -- see NoReflectionTest.
		BuildRule[] array;
		try
		{
			array = gson.fromJson(json, BuildRule[].class);
		}
		catch (JsonSyntaxException e)
		{
			return Collections.emptyList();
		}
		if (array == null)
		{
			return Collections.emptyList();
		}
		List<BuildRule> parsed = Arrays.asList(array);

		// Collapse duplicates and drop the unusable, keeping insertion order
		// so the editor's list does not reshuffle itself on every save.
		Map<String, BuildRule> bySkill = new LinkedHashMap<>();
		for (BuildRule rule : parsed)
		{
			if (rule == null || rule.skillName().isEmpty() || rule.type().isEmpty())
			{
				continue;
			}
			if (!known(rule.type()))
			{
				// A type this build does not understand. Dropped rather than
				// kept, because an unknown type is silently non-blocking
				// everywhere downstream -- which turns a rule the player
				// believes is protecting them into one that does nothing.
				continue;
			}
			bySkill.put(key(rule.skillName()), rule);
		}
		return new ArrayList<>(bySkill.values());
	}

	/** Serialises rules for storage. */
	static String encode(Gson gson, List<BuildRule> rules)
	{
		// An array, the same shape decode reads: a JSON array of rules, with
		// no type token needed on either side.
		BuildRule[] array = rules == null ? new BuildRule[0] : rules.toArray(new BuildRule[0]);
		return gson.toJson(array, BuildRule[].class);
	}

	/**
	 * Sets or replaces the rule on one skill.
	 *
	 * <p>A value is stored only for the types that carry one. NO_XP is
	 * self-describing and SOFT_CAP deliberately carries no number, so a level
	 * typed against either is dropped rather than stored — a stored-but-
	 * ignored number is a setting the player believes they have made.
	 */
	static List<BuildRule> set(List<BuildRule> rules, String skill, String type, int value, String note)
	{
		return set(rules, skill, type, value, note, null);
	}

	static List<BuildRule> set(List<BuildRule> rules, String skill, String type, int value, String note, Integer buffer)
	{
		List<BuildRule> out = new ArrayList<>();
		boolean replaced = false;
		BuildRule fresh = BuildRule.local(skill, type, takesValue(type) ? value : 0, note, buffer);

		for (BuildRule rule : rules)
		{
			if (key(rule.skillName()).equals(key(skill)))
			{
				out.add(fresh);
				replaced = true;
			}
			else
			{
				out.add(rule);
			}
		}
		if (!replaced)
		{
			out.add(fresh);
		}
		return out;
	}

	/**
	 * Parses Build Guard rule text (RUNELITE-506 contract), one {@code Skill: limit}
	 * per line or comma, with optional {@code buffer N} override on caps.
	 */
	static List<BuildRule> parseText(String text)
	{
		List<BuildRule> out = new ArrayList<>();
		scanText(text, out, null);
		return out;
	}

	static List<String> textProblems(String text)
	{
		List<String> out = new ArrayList<>();
		scanText(text, null, out);
		return out;
	}

	private static void scanText(String text, List<BuildRule> rules, List<String> probs)
	{
		if (text == null)
		{
			return;
		}
		for (String piece : text.split("[,\\n\\r]"))
		{
			String e = piece.trim();
			if (!e.isEmpty())
			{
				parseEntry(e, rules, probs);
			}
		}
	}

	private static void parseEntry(String e, List<BuildRule> rules, List<String> probs)
	{
		int colon = e.indexOf(':');
		if (colon < 0)
		{
			addProb(probs, e, "expected \"Skill: limit\"");
			return;
		}
		String sk = findSkill(e.substring(0, colon).trim());
		if (sk == null)
		{
			addProb(probs, e, "unknown skill");
			return;
		}
		String lim = e.substring(colon + 1).trim().toLowerCase(Locale.ROOT);
		int bi = bufferSplit(lim);
		String base = bi >= 0 ? lim.substring(0, bi).trim() : lim;
		String bufText = bi >= 0 ? lim.substring(bi + 7).trim() : null;
		parseLimit(e, sk, base, bufText, rules, probs);
	}

	private static int bufferSplit(String lim)
	{
		int bi = lim.indexOf(" buffer");
		return bi >= 0 && (bi + 7 == lim.length() || Character.isWhitespace(lim.charAt(bi + 7))) ? bi : -1;
	}

	private static void parseLimit(String e, String sk, String base, String bufText,
		List<BuildRule> rules, List<String> probs)
	{
		if (base.equals("none") || base.equals("no xp") || base.equals("noxp"))
		{
			putRule(rules, sk, BuildRule.NO_XP, 0, null);
			return;
		}
		Integer buf = bufText == null ? null : parseNonNeg(bufText);
		if (bufText != null && buf == null)
		{
			addProb(probs, e, "expected non-negative buffer XP");
			return;
		}
		if (base.equals("soft"))
		{
			putRule(rules, sk, BuildRule.SOFT_CAP, 0, null);
			return;
		}
		boolean goal = base.startsWith("goal");
		String type = goal ? BuildRule.GOAL : BuildRule.HARD_CAP;
		String lvlText = goal ? base.substring(4).trim() : (base.startsWith("cap") ? base.substring(3).trim() : base);
		int val = parseLevel(lvlText);
		if (val < 1)
		{
			addProb(probs, e, "expected level 1-99, \"none\", \"soft\" or \"goal N\"");
			return;
		}
		putRule(rules, sk, type, val, goal ? null : buf);
	}

	private static void putRule(List<BuildRule> rules, String sk, String type, int val, Integer buf)
	{
		if (rules != null)
		{
			List<BuildRule> next = set(rules, sk, type, val, "", buf);
			rules.clear();
			rules.addAll(next);
		}
	}

	private static void addProb(List<String> probs, String entry, String msg)
	{
		if (probs != null)
		{
			probs.add("\"" + entry + "\": " + msg);
		}
	}

	private static String findSkill(String name)
	{
		for (Skill s : Skill.values())
		{
			if (s != Skill.OVERALL && s.getName().equalsIgnoreCase(name))
			{
				return s.getName();
			}
		}
		return null;
	}

	private static int parseLevel(String s)
	{
		Integer v = parseNonNeg(s);
		return v != null && v >= 1 && v <= 99 ? v : -1;
	}

	private static Integer parseNonNeg(String s)
	{
		if (s == null || s.isEmpty())
		{
			return null;
		}
		try
		{
			int v = Integer.parseInt(s);
			return v >= 0 ? v : null;
		}
		catch (NumberFormatException e)
		{
			return null;
		}
	}

	/** Removes the rule on one skill, if there is one. */
	static List<BuildRule> clear(List<BuildRule> rules, String skill)
	{
		List<BuildRule> out = new ArrayList<>();
		for (BuildRule rule : rules)
		{
			if (!key(rule.skillName()).equals(key(skill)))
			{
				out.add(rule);
			}
		}
		return out;
	}

	/** Whether this rule type carries a level alongside it. */
	static boolean takesValue(String type)
	{
		return BuildRule.HARD_CAP.equals(type) || BuildRule.GOAL.equals(type);
	}

	private static boolean known(String type)
	{
		return BuildRule.NO_XP.equals(type) || BuildRule.HARD_CAP.equals(type)
			|| BuildRule.SOFT_CAP.equals(type) || BuildRule.GOAL.equals(type);
	}

	private static String key(String skill)
	{
		return skill == null ? "" : skill.toLowerCase(Locale.ROOT);
	}
}
