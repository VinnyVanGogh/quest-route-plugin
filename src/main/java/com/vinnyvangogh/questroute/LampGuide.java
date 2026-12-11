package com.vinnyvangogh.questroute;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * The words the lamp guide shows: what the lamp can be used on, how much
 * experience each skill gets, and why a skill is closed.
 *
 * <p>Pure text, no drawing, so the wording is tested. Three kinds of message
 * stay apart on purpose. A lamp this build does not know, a catalogue that
 * failed to load, and a skill that is closed (quest lock, build cap, members
 * only) are different facts with different fixes. The first two say the lamp
 * side is broken and the player should report it. The last is about one skill
 * and is true whether or not the lamp is known. Folding them into one sentence
 * hid the Shield of Arrav lamp's real amount behind "does not know this lamp's
 * xp, and this skill is capped".
 */
final class LampGuide
{
	/** How a line is coloured. */
	enum Kind
	{
		TITLE, GOOD, BLOCKED, WARN, NOTE
	}

	/** One line of the guide. */
	static final class Line
	{
		private final String text;
		private final Kind kind;

		Line(String text, Kind kind)
		{
			this.text = text;
			this.kind = kind;
		}

		String text()
		{
			return text;
		}

		Kind kind()
		{
			return kind;
		}
	}

	/** The most usable skills listed before the rest collapse into a count. */
	static final int MAX_USABLE = 8;

	private LampGuide()
	{
	}

	/** "Hunter", "Runecraft": the skill's name as a player writes it. */
	static String skillName(String skill)
	{
		if (skill == null || skill.isEmpty())
		{
			return "";
		}
		return skill.substring(0, 1).toUpperCase(Locale.ROOT) + skill.substring(1).toLowerCase(Locale.ROOT);
	}

	static String xpText(double xp)
	{
		return String.format(Locale.ROOT, "%,d", (long) Math.floor(xp));
	}

	/** "+2 levels", "+1 level", or "no new level". */
	static String levelsText(int whole)
	{
		if (whole <= 0)
		{
			return "no new level";
		}
		return "+" + whole + (whole == 1 ? " level" : " levels");
	}

	/** The message for a lamp the catalogue does not carry. Never mentions a skill. */
	static String unknownLampMessage(int itemId)
	{
		if (itemId <= 0)
		{
			return "Unknown lamp (could not tell which item opened this): report it";
		}
		return "Unknown lamp (item id " + itemId + "): report it";
	}

	/** The message for a catalogue that did not load. Never mentions a skill. */
	static String catalogueFailedMessage(String error)
	{
		return "Lamp data failed to load" + (error == null || error.isEmpty() ? "" : " (" + error + ")")
			+ ": report it";
	}

	/** One skill's hover text. */
	static String tooltip(LampVerdict v)
	{
		if (v.state() == LampVerdict.State.OK && v.xpKnown())
		{
			return usableText(v);
		}
		if (!v.reason().isEmpty())
		{
			return skillName(v.skill()) + ": " + v.reason();
		}
		return "";
	}

	/** "Hunter: +1,200 xp, level 40 to 42 (+2 levels)". */
	static String usableText(LampVerdict v)
	{
		String levels = v.levelNow() == v.levelAfter()
			? "level " + v.levelNow() + " (" + levelsText(0) + ")"
			: "level " + v.levelNow() + " to " + v.levelAfter() + " (" + levelsText(v.wholeLevelsGained()) + ")";
		return skillName(v.skill()) + ": +" + xpText(v.xp()) + " xp, " + levels;
	}

	/**
	 * Builds the guide for the open lamp interface.
	 *
	 * @param catalogueError why the bundled catalogue did not load, or null
	 */
	static List<Line> build(Lamp lamp, String catalogueError, List<LampVerdict> verdicts)
	{
		List<Line> out = new ArrayList<>();
		if (lamp == null)
		{
			return out;
		}
		if (catalogueError != null)
		{
			out.add(new Line(catalogueFailedMessage(catalogueError), Kind.WARN));
		}
		else if (!lamp.modelled())
		{
			out.add(new Line(unknownLampMessage(lamp.itemId()), Kind.WARN));
		}
		else
		{
			String source = lamp.source().isEmpty() ? "" : " (" + lamp.source() + ")";
			out.add(new Line(lamp.name() + source, Kind.TITLE));
			if (lamp.scaling())
			{
				out.add(new Line(lamp.xpPerLevel() + " xp per level of the skill you pick", Kind.NOTE));
			}
		}

		List<LampVerdict> usable = new ArrayList<>();
		List<LampVerdict> closed = new ArrayList<>();
		List<LampVerdict> careful = new ArrayList<>();
		for (LampVerdict v : verdicts)
		{
			if (v.state() == LampVerdict.State.OK && v.suggested())
			{
				usable.add(v);
			}
			else if (v.state() == LampVerdict.State.BLOCKED || v.state() == LampVerdict.State.UNKNOWN)
			{
				closed.add(v);
			}
			else if (v.state() == LampVerdict.State.RISKY)
			{
				careful.add(v);
			}
		}
		usable.sort(Comparator.comparingInt(LampVerdict::rank));

		if (!usable.isEmpty())
		{
			out.add(new Line("Best uses", Kind.NOTE));
			int shown = Math.min(usable.size(), MAX_USABLE);
			for (int i = 0; i < shown; i++)
			{
				out.add(new Line(usableText(usable.get(i)), Kind.GOOD));
			}
			if (usable.size() > shown)
			{
				out.add(new Line("+" + (usable.size() - shown) + " more skills", Kind.NOTE));
			}
		}
		addGroup(out, "Careful", careful, Kind.WARN);
		addGroup(out, "Blocked", closed, Kind.BLOCKED);
		return out;
	}

	private static void addGroup(List<Line> out, String heading, List<LampVerdict> group, Kind kind)
	{
		if (group.isEmpty())
		{
			return;
		}
		out.add(new Line(heading, Kind.NOTE));
		for (LampVerdict v : group)
		{
			out.add(new Line(skillName(v.skill()) + ": " + v.reason(), kind));
		}
	}
}
