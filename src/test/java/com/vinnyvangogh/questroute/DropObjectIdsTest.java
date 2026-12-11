package com.vinnyvangogh.questroute;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Test;

/**
 * Checks every {@code drop_objects} id in the bundled quest data against RuneLite's
 * {@code net.runelite.api.gameval.ObjectID} constants. A wrong id (Marlo's crate was once a
 * fermenting vat) fails here: each id must resolve to a constant, the entry's cite must name that
 * constant, and the constant's name must plausibly match the source's name.
 *
 * <p>The gameval constants are split over {@code ObjectID}, {@code ObjectID1} and so on, because a
 * single class cannot hold them all. This test is the only place that reads them by reflection; the
 * plugin itself never does.
 */
public class DropObjectIdsTest
{
	/**
	 * Source key -> constants whose name shares no word with the source. Empty today: every entry
	 * matches by name. Add an entry here, with the reason, only when a correct id is named
	 * differently from its source.
	 */
	private static final Map<String, Set<String>> NAME_ALLOW_LIST = Map.of();

	/** Words that say nothing about which object a source is. */
	private static final Set<String> FILLER = Set.of("scenery", "plant", "farming", "event", "wild",
		"full", "empty", "normal", "christmas", "house", "average");

	private static final Pattern CITED = Pattern.compile("gameval\\.ObjectID\\d*\\.([A-Z0-9_]+)");
	private static final Pattern FOLLOW_ON = Pattern.compile(",\\s*([A-Z][A-Z0-9_]+)(?=[,\\s(]|$)");

	private static Map<Integer, String> gamevalNames() throws Exception
	{
		Map<Integer, String> names = new HashMap<>();
		for (int i = 0; i < 10; i++)
		{
			Class<?> type;
			try
			{
				type = Class.forName("net.runelite.api.gameval.ObjectID" + (i == 0 ? "" : String.valueOf(i)));
			}
			catch (ClassNotFoundException e)
			{
				continue;
			}
			for (Field field : type.getDeclaredFields())
			{
				if (Modifier.isStatic(field.getModifiers()) && field.getType() == int.class)
				{
					field.setAccessible(true);
					names.putIfAbsent(field.getInt(null), field.getName());
				}
			}
		}
		return names;
	}

	private static Set<String> words(String text)
	{
		Set<String> words = new HashSet<>();
		for (String word : text.toLowerCase(Locale.ROOT).split("[^a-z]+"))
		{
			// Strip a plural "s" so "rocks" matches ROCK; keep only words that identify an object.
			String stem = word.endsWith("s") && word.length() > 4 ? word.substring(0, word.length() - 1) : word;
			if (stem.length() >= 3 && !FILLER.contains(stem))
			{
				words.add(stem);
			}
		}
		return words;
	}

	@Test
	public void everyDropObjectIdIsAGamevalConstantThatMatchesItsSourceAndCite() throws Exception
	{
		Map<Integer, String> names = gamevalNames();
		assertTrue("gameval ObjectID constants must load", names.size() > 50000);
		QuestGraph graph = QuestGraph.load(new com.google.gson.Gson());
		assertFalse(graph.dropObjects().isEmpty());
		List<String> problems = new ArrayList<>();
		for (QuestGraph.DropObject object : graph.dropObjects())
		{
			String cite = object.cite();
			Set<String> citedNames = new HashSet<>();
			Matcher cited = CITED.matcher(cite);
			while (cited.find())
			{
				citedNames.add(cited.group(1));
			}
			Matcher follow = FOLLOW_ON.matcher(cite);
			while (follow.find())
			{
				citedNames.add(follow.group(1));
			}
			Set<String> sourceWords = words(object.source());
			for (int id : object.objectIds())
			{
				String name = names.get(id);
				if (name == null)
				{
					problems.add(object.source() + ": id " + id + " is no gameval ObjectID constant");
					continue;
				}
				if (!citedNames.contains(name) && !cite.contains(name))
				{
					problems.add(object.source() + ": id " + id + " is " + name + " but the cite does not name it");
				}
				String squashed = name.toLowerCase(Locale.ROOT).replace("_", "");
				boolean matches = NAME_ALLOW_LIST.getOrDefault(object.source().toLowerCase(Locale.ROOT),
					Set.of()).contains(name);
				for (String word : sourceWords)
				{
					matches |= squashed.contains(word);
				}
				if (!matches)
				{
					problems.add(object.source() + ": id " + id + " is " + name
						+ ", which shares no word with the source");
				}
			}
		}
		assertTrue("drop_objects ids that are not their source:\n" + String.join("\n", problems),
			problems.isEmpty());
	}

	/** Marlo's crate was given a fermenting vat's id; the test above must flag that kind of mistake. */
	@Test
	public void aWrongIdIsCaught() throws Exception
	{
		Map<Integer, String> names = gamevalNames();
		assertTrue(names.get(24940).startsWith("VAT_"));
		String squashed = names.get(24940).toLowerCase(Locale.ROOT).replace("_", "");
		for (String word : words("Marlo's crate"))
		{
			assertFalse(word, squashed.contains(word));
		}
	}
}
