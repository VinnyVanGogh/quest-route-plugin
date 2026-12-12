package com.vinnyvangogh.questroute;

import com.google.gson.Gson;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.runelite.api.gameval.ItemID;
import org.junit.BeforeClass;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Audits every item in the bundled {@code quests.json} against RuneLite's
 * offline {@link ItemID} catalogue, with no client and no network.
 *
 * <p>Prevents unresolved wiki-prose lines (which render as {@code ?} with the
 * "could not match this to an item" legend) and malformed item names (such as
 * {@code "unnoted cooked trout"}) from shipping in the bundled graph.
 */
public class QuestItemAuditTest
{
	private static final Gson GSON = new Gson();
	private static QuestGraph graph;
	private static Set<Integer> validItemIds;

	@BeforeClass
	public static void load() throws Exception
	{
		graph = QuestGraph.load(GSON);
		validItemIds = loadItemIds();
	}

	/** Every item id declared in RuneLite's gameval ItemID table. */
	static Set<Integer> loadItemIds() throws IllegalAccessException
	{
		Set<Integer> ids = new HashSet<>();
		for (Field field : ItemID.class.getFields())
		{
			int mod = field.getModifiers();
			if (Modifier.isPublic(mod) && Modifier.isStatic(mod) && Modifier.isFinal(mod)
				&& field.getType() == int.class)
			{
				ids.add(field.getInt(null));
			}
		}
		return ids;
	}

	/** Every item in quests.json must resolve to a real item id, a category group, or an optional note. */
	@Test
	public void noNonCategoryItemIsUnresolved()
	{
		List<String> unresolved = new ArrayList<>();
		for (QuestGraph.Quest quest : graph.quests())
		{
			for (QuestGraph.Item item : quest.items())
			{
				if (item.unresolved())
				{
					unresolved.add(quest.name() + ": " + item.name());
				}
				else if (!item.grouped() && !item.optional() && item.itemId() <= 0)
				{
					unresolved.add(quest.name() + " (no item_id): " + item.name());
				}
			}
			for (QuestGraph.Item item : quest.recommendedItems())
			{
				if (item.unresolved())
				{
					unresolved.add(quest.name() + " [recommended]: " + item.name());
				}
			}
		}
		assertTrue("Unresolved items remain in quests.json (" + unresolved.size() + "): "
			+ unresolved.subList(0, Math.min(20, unresolved.size())), unresolved.isEmpty());
	}

	/** Every item_id in quests.json (direct items and group alternatives) must exist in RuneLite's ItemID table. */
	@Test
	public void everyItemIdExistsInRuneLiteItemIdTable()
	{
		assertTrue("ItemID table should have thousands of entries", validItemIds.size() > 10000);
		List<String> invalid = new ArrayList<>();
		for (QuestGraph.Quest quest : graph.quests())
		{
			for (QuestGraph.Item item : quest.items())
			{
				if (item.itemId() > 0 && !validItemIds.contains(item.itemId()))
				{
					invalid.add(quest.name() + ": " + item.name() + " (id=" + item.itemId() + ")");
				}
				for (QuestGraph.Alternative alt : item.alternatives())
				{
					if (alt.itemId() <= 0 || !validItemIds.contains(alt.itemId()))
					{
						invalid.add(quest.name() + " alt: " + alt.name() + " (id=" + alt.itemId() + ")");
					}
				}
			}
		}
		assertTrue("Invalid RuneLite item IDs in quests.json: " + invalid, invalid.isEmpty());
	}

	/**
	 * Resolved item names must be real in-game names without wiki-prose prefixes
	 * or inline notes that prevent bank/inventory matching.
	 */
	@Test
	public void noResolvedItemNameHasWikiProseArtifacts()
	{
		List<String> bad = new ArrayList<>();
		for (QuestGraph.Quest quest : graph.quests())
		{
			for (QuestGraph.Item item : quest.items())
			{
				if (item.itemId() <= 0 || item.grouped())
				{
					continue;
				}
				String name = item.name();
				String lower = name.toLowerCase(Locale.ROOT);
				if (lower.startsWith("unnoted ")
					|| lower.startsWith("noted ")
					|| lower.contains("(unnoted)")
					|| lower.contains("(noted)")
					|| lower.contains("note:")
					|| lower.contains("#")
					|| lower.contains(" x "))
				{
					bad.add(quest.name() + ": " + name);
				}
			}
		}
		assertTrue("Resolved items with wiki-prose artifacts: " + bad, bad.isEmpty());
	}

	/**
	 * Specific regression test for Death Plateau's "unnoted cooked trout":
	 * must resolve to real in-game Trout (333, qty 10),
	 * never show '?', and tick against a bank holding 10 Trout.
	 */
	@Test
	public void deathPlateauTroutResolvesAndTicksAgainstBank()
	{
		QuestGraph.Quest deathPlateau = graph.byName("Death Plateau");
		assertNotNull("Death Plateau must exist in quests.json", deathPlateau);

		QuestGraph.Item trout = null;
		for (QuestGraph.Item item : deathPlateau.items())
		{
			assertFalse("Death Plateau must not carry 'unnoted cooked trout'",
				item.name().toLowerCase(Locale.ROOT).contains("unnoted"));
			if (item.name().equalsIgnoreCase("Trout"))
			{
				trout = item;
			}
		}
		assertNotNull("Death Plateau must list Trout", trout);
		assertEquals(ItemID.TROUT, trout.itemId());
		assertEquals(10, trout.quantity());
		assertFalse("Trout must not be unresolved", trout.unresolved());

		PlayerState account = new PlayerState(new HashMap<>(), new HashMap<>(),
			new HashSet<String>(), Collections.emptyList());
		Set<String> plan = Collections.singleton("Death Plateau");

		QuestItems empty = QuestItems.of(graph, account, Collections.emptyMap(), true,
			Collections.emptySet(), plan);
		QuestItems.QuestNeeds needsEmpty = empty.quests().get(0);
		assertEquals("Death Plateau should have zero unresolved lines", 0, needsEmpty.unresolvedCount());

		Map<String, Long> held = new HashMap<>();
		held.put("trout", 10L);
		QuestItems stocked = QuestItems.of(graph, account, held, true,
			Collections.emptySet(), plan);
		QuestItems.Line troutLine = null;
		for (QuestItems.Line line : stocked.quests().get(0).lines())
		{
			if (line.name().equalsIgnoreCase("Trout"))
			{
				troutLine = line;
			}
		}
		assertNotNull("QuestItems must emit a Trout line for Death Plateau", troutLine);
		assertFalse(troutLine.unresolved());
		assertEquals(ItemID.TROUT, troutLine.itemId());
		assertTrue("10 Trout in bank must satisfy Death Plateau", troutLine.held());
	}

	/** Existing resolved items must keep their ids and bank-matching behaviour unchanged. */
	@Test
	public void existingResolvedItemsStillResolveAndTick()
	{
		QuestGraph.Quest cooksAssistant = graph.byName("Cook's Assistant");
		assertNotNull(cooksAssistant);
		Map<String, Long> held = new HashMap<>();
		held.put("egg", 1L);
		held.put("bucket of milk", 1L);
		held.put("pot of flour", 1L);
		PlayerState account = new PlayerState(new HashMap<>(), new HashMap<>(),
			new HashSet<String>(), Collections.emptyList());
		QuestItems items = QuestItems.of(graph, account, held, true,
			Collections.emptySet(), Collections.singleton("Cook's Assistant"));
		assertEquals(1, items.quests().size());
		assertTrue(items.quests().get(0).ready());
		assertEquals(0, items.quests().get(0).unresolvedCount());
	}
}
