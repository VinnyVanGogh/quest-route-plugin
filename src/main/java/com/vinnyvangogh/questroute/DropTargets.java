package com.vinnyvangogh.questroute;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.Accessors;

/**
 * Which NPCs and objects in the scene are worth outlining, because they are
 * the only place an item the route still needs comes from.
 *
 * <p>Pure: it reads the {@link QuestItems} the plugin already builds and
 * answers with names. Nothing here touches the client, so the "still need"
 * and source-lookup rules are testable without one. The scene half lives in
 * {@link DropTargetOverlay}.
 *
 * <p>The source data is the bundled quest graph's own {@code sources} strings
 * ({@code "Drop: Imp (5/128)"}), best source first, which come from the OSRS
 * wiki's quest requirement tables and drop tables --
 * https://oldschool.runescape.wiki/ . The drops that lead the list are the
 * item's main sources and are outlined; the list stops at the first source
 * that is not a drop, because once a shop is at least as good as a monster,
 * buying is the better answer. A drop from a monster's junk table ("Drop:
 * Yama#Junk (3/11)") is never a target: the wiki files it under junk because
 * it is not what you kill that monster for. A creature's name is matched
 * against NPC names in the scene only. A world object ("Drop: Crate
 * (Elemental Workshop I, leather) (Always)") is never matched by name, since
 * one name is shared by every crate in the scene: it is outlined only when the
 * quest data's {@code drop_objects} table lists its object ids, and only the
 * objects with those ids.
 */
final class DropTargets
{
	private static final String DROP_PREFIX = "Drop:";
	private static final String JUNK_TABLE = "junk";

	private DropTargets()
	{
	}

	/**
	 * One source worth outlining, and what it gives. An NPC target carries a
	 * name and no object ids; an object target carries the ids of the scene
	 * objects to outline and is never matched by name.
	 */
	@Getter(AccessLevel.PACKAGE)
	@Accessors(fluent = true)
	static final class Target
	{
		private final String sourceName;
		private final String itemName;
		private final long outstanding;
		private final Set<Integer> objectIds;

		Target(String sourceName, String itemName, long outstanding, Set<Integer> objectIds)
		{
			this.sourceName = sourceName;
			this.itemName = itemName;
			this.outstanding = outstanding;
			this.objectIds = objectIds == null ? Collections.emptySet() : objectIds;
		}

		/** True when this source is a world object, outlined by id only. */
		boolean isObject()
		{
			return !objectIds.isEmpty();
		}

		/** The text drawn beside the outline: "drops White bead". */
		String label()
		{
			return "drops " + itemName;
		}
	}

	/**
	 * The source keys that drop an item as its main sources: the leading drops
	 * before the first source of any other kind (a shop), junk tables left
	 * out, each with its trailing rate removed and its wiki table anchor kept
	 * ("Crate (Elemental Workshop I, leather)", "Tar barrel#Full"). The key is
	 * what {@code drop_objects} in the quest data is keyed by.
	 */
	static List<String> dropSourceKeys(List<String> sources)
	{
		if (sources == null)
		{
			return Collections.emptyList();
		}
		Map<String, String> keys = new LinkedHashMap<>();
		for (String source : sources)
		{
			if (source == null || !source.startsWith(DROP_PREFIX))
			{
				break;
			}
			String key = stripRate(source.substring(DROP_PREFIX.length()).trim());
			int anchor = key.indexOf('#');
			if (anchor >= 0 && JUNK_TABLE.equalsIgnoreCase(key.substring(anchor + 1).trim()))
			{
				continue;
			}
			if (!key.isEmpty())
			{
				keys.putIfAbsent(key.toLowerCase(Locale.ROOT), key);
			}
		}
		return new ArrayList<>(keys.values());
	}

	/**
	 * The creature names that drop an item as its main sources, junk tables
	 * left out; empty when the best source is not a drop, or there is none.
	 *
	 * <p>"Drop: Yama#Junk (3/11)" names "Yama" on its junk table: the rate, the
	 * wiki's table anchor and a location qualifier ("Cyclops (Catacombs of
	 * Kourend)") are not part of the creature's name, and a junk-table drop is
	 * skipped rather than outlined. A world object that shares this path
	 * ("Crate") yields a name too, but names are matched against NPCs only, so
	 * it never outlines anything; objects are outlined by id, see
	 * {@link #targets(List, String, Map)}.
	 */
	static List<String> dropOnlyNames(List<String> sources)
	{
		Map<String, String> names = new LinkedHashMap<>();
		for (String key : dropSourceKeys(sources))
		{
			String name = npcName(key);
			if (!name.isEmpty())
			{
				names.putIfAbsent(name.toLowerCase(Locale.ROOT), name);
			}
		}
		return new ArrayList<>(names.values());
	}

	/** Every source to outline, NPCs by name only; see {@link #targets(List, String, Map)}. */
	static List<Target> targets(List<QuestItems.Total> totals, String currentQuest)
	{
		return targets(totals, currentQuest, Collections.emptyMap());
	}

	/**
	 * Every source to outline for what the route still needs.
	 *
	 * @param currentQuest restrict to items this quest needs, or null for
	 *     every quest the list covers
	 * @param objectIds the object ids of each world-object source, by its
	 *     lower-cased {@link #dropSourceKeys source key}. A source found here
	 *     becomes an object target (ids only); any other source becomes an NPC
	 *     name target, and an object without an id is therefore never outlined.
	 */
	static List<Target> targets(List<QuestItems.Total> totals, String currentQuest,
		Map<String, Set<Integer>> objectIds)
	{
		return targets(totals, currentQuest, objectIds, null);
	}

	/**
	 * As {@link #targets(List, String, Map)}, but an item only obtainable
	 * once its quest is started is left out unless that quest is in
	 * {@code inProgress}. A null set applies no such filter.
	 */
	static List<Target> targets(List<QuestItems.Total> totals, String currentQuest,
		Map<String, Set<Integer>> objectIds, Set<String> inProgress)
	{
		if (totals == null)
		{
			return Collections.emptyList();
		}
		List<Target> out = new ArrayList<>();
		for (QuestItems.Total total : totals)
		{
			if (total.covered() || total.outstanding() <= 0 || !total.obtainableNow(inProgress))
			{
				continue;
			}
			if (currentQuest != null && !mentions(total.questNames(), currentQuest))
			{
				continue;
			}
			for (String key : dropSourceKeys(total.sources()))
			{
				Set<Integer> ids = objectIds == null ? null : objectIds.get(key.toLowerCase(Locale.ROOT));
				if (ids != null && !ids.isEmpty())
				{
					out.add(new Target(key, total.name(), total.outstanding(), ids));
					continue;
				}
				String name = npcName(key);
				if (!name.isEmpty())
				{
					out.add(new Target(name, total.name(), total.outstanding(), null));
				}
			}
		}
		return out;
	}

	/** The label to draw for each object id the targets name; objects with other ids get none. */
	static Map<Integer, String> objectLabels(List<Target> targets)
	{
		Map<Integer, String> labels = new LinkedHashMap<>();
		for (Target target : targets)
		{
			for (int id : target.objectIds())
			{
				labels.merge(id, target.label(), (a, b) -> a + ", " + b.substring("drops ".length()));
			}
		}
		return labels;
	}

	/**
	 * "drops from Imps" for the item's row on the needs list, or null when the
	 * item is not drop-only.
	 */
	static String dropsFrom(List<String> sources)
	{
		List<String> names = dropOnlyNames(sources);
		if (names.isEmpty())
		{
			return null;
		}
		StringBuilder out = new StringBuilder("drops from ");
		for (int i = 0; i < names.size() && i < 3; i++)
		{
			if (i > 0)
			{
				out.append(i == names.size() - 1 || i == 2 ? " or " : ", ");
			}
			out.append(plural(names.get(i)));
		}
		if (names.size() > 3)
		{
			out.append(" and more");
		}
		return out.toString();
	}

	/** The bracket text is a drop rate: "Always", "Common", "5/128", "2,725/19,250". */
	private static boolean isRate(String text)
	{
		String t = text.trim();
		return t.equalsIgnoreCase("always") || t.equalsIgnoreCase("common")
			|| t.matches("[0-9,]+(/[0-9,]+)?");
	}

	/** "Imp (5/128)" to "Imp"; a bracket that is not a rate ("(Aldarin)") stays. */
	private static String stripRate(String text)
	{
		if (text.endsWith(")"))
		{
			int open = text.lastIndexOf(" (");
			if (open >= 0 && isRate(text.substring(open + 2, text.length() - 1)))
			{
				return text.substring(0, open).trim();
			}
		}
		return text;
	}

	/**
	 * The creature a source key names: the table anchor and any trailing
	 * location or instance qualifier removed, so "Bandit (Bandit Camp)" is
	 * "Bandit" and "Skeleton (Tarn's Lair)#Low level" is "Skeleton".
	 */
	private static String npcName(String key)
	{
		String name = key;
		int anchor = name.indexOf('#');
		if (anchor >= 0)
		{
			name = name.substring(0, anchor).trim();
		}
		if (name.endsWith(")"))
		{
			int open = name.indexOf(" (");
			if (open > 0)
			{
				name = name.substring(0, open);
			}
		}
		return name.trim();
	}

	private static String plural(String name)
	{
		String lower = name.toLowerCase(Locale.ROOT);
		return lower.endsWith("s") ? name : name + "s";
	}

	private static boolean mentions(List<String> quests, String quest)
	{
		for (String candidate : quests)
		{
			if (candidate.equalsIgnoreCase(quest))
			{
				return true;
			}
		}
		return false;
	}
}
