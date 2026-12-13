package com.vinnyvangogh.questroute;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

public class DropTargetsTest
{
	private static final List<String> IMP = List.of("Drop: Imp (5/128)");

	private static QuestItems.Total total(String name, long owned, int wanted, String quest,
		List<String> sources)
	{
		QuestItems.Total total = new QuestItems.Total(name, 1, owned, sources);
		total.add(new QuestItems.Line(name, 1, wanted, owned, false, sources), quest);
		return total;
	}

	@Test
	public void dropOnlyItemNamesItsMonsterWithoutRateOrAnchor()
	{
		assertEquals(List.of("Imp"), DropTargets.dropOnlyNames(IMP));
		assertEquals(List.of("Yama", "Imp"),
			DropTargets.dropOnlyNames(List.of("Drop: Yama#Main (3/11)", "Drop: Imp (5/128)")));
		assertEquals(List.of("Jogre"),
			DropTargets.dropOnlyNames(List.of("Drop: Jogre (Always)")));
	}

	/**
	 * A source that names a location or an instance in brackets is still the same
	 * creature: the qualifier is dropped and the NPC kept, in the needs list and
	 * as an outline. (Regression: these were skipped as "not a rate".)
	 */
	@Test
	public void npcSourcesWithALocationQualifierKeepTheirName()
	{
		assertEquals(List.of("Cyclops"),
			DropTargets.dropOnlyNames(List.of("Drop: Cyclops (Catacombs of Kourend) (16/100)")));
		assertEquals(List.of("Bandit"),
			DropTargets.dropOnlyNames(List.of("Drop: Bandit (Bandit Camp) (1/7)")));
		assertEquals(List.of("Skeleton"),
			DropTargets.dropOnlyNames(List.of("Drop: Skeleton (Tarn's Lair)#Low level (3/128)")));
		assertEquals("drops from Cyclops, Bandits or Skeletons", DropTargets.dropsFrom(List.of(
			"Drop: Cyclops (Catacombs of Kourend) (16/100)", "Drop: Bandit (Bandit Camp) (1/7)",
			"Drop: Skeleton (Tarn's Lair)#Low level (3/128)")));
		List<DropTargets.Target> targets = DropTargets.targets(List.of(
			total("Bones", 0, 1, "Some Quest", List.of("Drop: Bandit (Bandit Camp) (1/7)"))), null);
		assertEquals(1, targets.size());
		assertEquals("Bandit", targets.get(0).sourceName());
		assertTrue(targets.get(0).objectIds().isEmpty());
	}

	/** An NPC whose name contains a scenery word is still an NPC: no denylist. */
	@Test
	public void npcNamesLikeRockCrabAreNotFilteredByName()
	{
		assertEquals(List.of("Rock Crab"),
			DropTargets.dropOnlyNames(List.of("Drop: Rock Crab (1/10)")));
	}

	/** The Board's case: leather from one crate, swamp tar from one barrel, not every crate and barrel. */
	@Test
	public void objectSourcesAreTargetedByIdAndNeverByName()
	{
		Map<String, Set<Integer>> ids = Map.of(
			"crate (elemental workshop i, leather)", Set.of(1111),
			"tar barrel#full", Set.of(2222));
		List<QuestItems.Total> items = List.of(
			total("Leather", 0, 1, "Elemental Workshop I",
				List.of("Drop: Crate (Elemental Workshop I, leather) (Always)")),
			total("Swamp tar", 0, 1, "Some Quest", List.of("Drop: Tar barrel#Full (Always)")),
			total("White bead", 0, 1, "Imp Catcher", IMP));
		List<DropTargets.Target> targets = DropTargets.targets(items, null, ids);
		assertEquals(3, targets.size());
		DropTargets.Target leather = targets.get(0);
		assertTrue(leather.isObject());
		assertEquals(Set.of(1111), leather.objectIds());
		assertEquals("drops Leather", leather.label());
		assertTrue(targets.get(1).isObject());
		assertEquals(Set.of(2222), targets.get(1).objectIds());
		assertTrue(!targets.get(2).isObject());
		assertEquals("Imp", targets.get(2).sourceName());
		// Only the listed ids get a label; no name is ever a key for an object.
		Map<Integer, String> labels = DropTargets.objectLabels(targets);
		assertEquals(Set.of(1111, 2222), labels.keySet());
		assertEquals("drops Leather", labels.get(1111));
		assertEquals("drops Swamp tar", labels.get(2222));
		assertNull(labels.get(3333));
	}

	/** Two scene crates with the same name: only the one with the listed id is outlined. */
	@Test
	public void twoObjectsWithOneNameOnlyTheListedIdIsLabelled()
	{
		Map<String, Set<Integer>> ids = Map.of("crate (elemental workshop i, leather)", Set.of(1111));
		List<DropTargets.Target> targets = DropTargets.targets(List.of(total("Leather", 0, 1,
			"Elemental Workshop I", List.of("Drop: Crate (Elemental Workshop I, leather) (Always)"))),
			null, ids);
		Map<Integer, String> labels = DropTargets.objectLabels(targets);
		int listedCrate = 1111;
		int otherCrate = 1112;
		assertEquals("drops Leather", labels.get(listedCrate));
		assertNull(labels.get(otherCrate));
	}

	/** Without an id an object source is never outlined: it yields only an NPC-name target. */
	@Test
	public void anObjectSourceWithoutAnIdOutlinesNoObject()
	{
		List<DropTargets.Target> targets = DropTargets.targets(List.of(
			total("Leather", 0, 1, "Elemental Workshop I",
				List.of("Drop: Crate (Elemental Workshop I, leather) (Always)")),
			total("Swamp tar", 0, 1, "Some Quest", List.of("Drop: Tar barrel#Full (Always)"))), null);
		assertTrue(DropTargets.objectLabels(targets).isEmpty());
		for (DropTargets.Target target : targets)
		{
			assertTrue(!target.isObject());
		}
	}

	/** A junk-table or non-leading object source never gets an object target. */
	@Test
	public void junkAndShopSourcesGetNoObjectTargets()
	{
		Map<String, Set<Integer>> ids = Map.of("crate", Set.of(5));
		assertTrue(DropTargets.targets(List.of(total("X", 0, 1, "Q",
			List.of("Shop: Somewhere (1 Coins)", "Drop: Crate (Always)"))), null, ids).isEmpty());
		assertTrue(DropTargets.targets(List.of(total("X", 0, 1, "Q",
			List.of("Drop: Crate#Junk (Always)"))), null, ids).isEmpty());
	}

	/** The bundled data: the Board's two cases carry cited ids, and every id entry is well formed. */
	@Test
	public void bundledDataGivesTheBoardsCasesObjectIds() throws Exception
	{
		QuestGraph graph = QuestGraph.load(new com.google.gson.Gson());
		assertTrue(!graph.dropObjects().isEmpty());
		for (QuestGraph.DropObject object : graph.dropObjects())
		{
			assertTrue(object.source(), !object.source().isEmpty());
			assertTrue(object.source(), !object.objectIds().isEmpty());
			assertTrue(object.source(), !object.cite().isEmpty());
			for (int id : object.objectIds())
			{
				assertTrue(object.source(), id > 0);
			}
		}
		Map<String, Set<Integer>> ids = graph.dropObjectIds();
		assertTrue(ids.containsKey("crate (elemental workshop i, leather)"));
		assertTrue(ids.containsKey("tar barrel#full"));
		// Every registered key is a source that really occurs in the quest data.
		java.util.Set<String> keys = new java.util.HashSet<>();
		for (QuestGraph.Quest quest : graph.quests())
		{
			for (QuestGraph.Item item : quest.items())
			{
				keys.addAll(DropTargets.dropSourceKeys(item.sources()));
			}
		}
		java.util.List<String> missing = new java.util.ArrayList<>();
		for (String registered : ids.keySet())
		{
			boolean found = false;
			for (String key : keys)
			{
				found |= key.equalsIgnoreCase(registered);
			}
			if (!found)
			{
				missing.add(registered);
			}
		}
		assertTrue("drop_objects sources that are no item's leading drop: " + missing,
			missing.isEmpty());
	}

	/** Yama's junk table drops a black bead; nobody kills Yama for one, so it is never outlined. */
	@Test
	public void aJunkTableDropIsNeverATarget()
	{
		assertEquals(List.of("Imp"),
			DropTargets.dropOnlyNames(List.of("Drop: Yama#Junk (3/11)", "Drop: Imp (5/128)")));
		assertTrue(DropTargets.dropOnlyNames(List.of("Drop: Yama#Junk (3/11)")).isEmpty());
	}

	/** The leading drops are the main sources; a shop further down does not cancel them. */
	@Test
	public void mainDropSourcesCountEvenWhenAShopIsListedAfterThem()
	{
		assertEquals(List.of("Imp"),
			DropTargets.dropOnlyNames(List.of("Drop: Imp (5/128)", "Shop: Somewhere (1 Coins)")));
		assertEquals(List.of("Imp"), DropTargets.dropOnlyNames(
			List.of("Drop: Imp (5/128)", "Shop: Somewhere (1 Coins)", "Drop: Goblin (1/2)")));
	}

	@Test
	public void anItemAShopIsTheBestSourceForIsNeverADropTarget()
	{
		assertTrue(DropTargets.dropOnlyNames(
			List.of("Shop: Tynan's Fishing Supplies (2 Coins)", "Drop: Imp (5/128)")).isEmpty());
		assertTrue(DropTargets.dropOnlyNames(Collections.emptyList()).isEmpty());
		assertTrue(DropTargets.dropOnlyNames(null).isEmpty());
		assertNull(DropTargets.dropsFrom(List.of("Shop: Somewhere (1 Coins)")));
	}

	@Test
	public void duplicateNamesCollapse()
	{
		assertEquals(List.of("Imp"),
			DropTargets.dropOnlyNames(List.of("Drop: Imp (5/128)", "Drop: imp#Other (1/9)")));
	}

	@Test
	public void needsListSaysWhereItDropsFrom()
	{
		assertEquals("drops from Imps", DropTargets.dropsFrom(IMP));
		assertEquals("drops from Yamas or Imps",
			DropTargets.dropsFrom(List.of("Drop: Yama (1/2)", "Drop: Imp (5/128)")));
		assertEquals("drops from Goblins, Imps or Rats and more", DropTargets.dropsFrom(
			Arrays.asList("Drop: Goblin (1/2)", "Drop: Imp (1/2)", "Drop: Rat (1/2)",
				"Drop: Cow (1/2)")));
	}

	@Test
	public void stillNeededDropItemIsATarget()
	{
		List<QuestItems.Total> items = List.of(total("White bead", 0, 1, "Imp Catcher", IMP));
		List<DropTargets.Target> targets = DropTargets.targets(items, null);
		assertEquals(1, targets.size());
		assertEquals("Imp", targets.get(0).sourceName());
		assertEquals("drops White bead", targets.get(0).label());
		assertEquals(1L, targets.get(0).outstanding());
	}

	@Test
	public void stopsOnceYouHaveEnough()
	{
		List<QuestItems.Total> items = List.of(total("White bead", 1, 1, "Imp Catcher", IMP));
		assertTrue(DropTargets.targets(items, null).isEmpty());
	}

	@Test
	public void nothingForAShopItemOrWithoutAList()
	{
		List<QuestItems.Total> items = List.of(
			total("Bucket", 0, 1, "Cook's Assistant", List.of("Shop: Shop (2 Coins)")));
		assertTrue(DropTargets.targets(items, null).isEmpty());
		assertTrue(DropTargets.targets(null, null).isEmpty());
	}

	private static final List<String> RAT = List.of("Drop: Rat#Regular (Always)");
	private static final List<String> ONLY_AFTER_START = List.of("only obtainable after starting the quest");

	private static QuestItems.Total tail(String quest, List<String> notes)
	{
		QuestItems.Total total = new QuestItems.Total("Rat's tail", 300, 0, RAT);
		total.add(new QuestItems.Line("Rat's tail", 300, 1, 0, false, false, RAT, null, null, "", notes), quest);
		return total;
	}

	@Test
	public void questOnlyDropIsHiddenUntilItsQuestIsStarted()
	{
		List<QuestItems.Total> items = List.of(tail("Witch's Potion", ONLY_AFTER_START));
		// NOT_STARTED: the quest is in neither set.
		assertTrue(DropTargets.targets(items, null, Map.of(), Set.of()).isEmpty());
		// IN_PROGRESS
		List<DropTargets.Target> started = DropTargets.targets(items, null, Map.of(), Set.of("Witch's Potion"));
		assertEquals(1, started.size());
		assertEquals("Rat", started.get(0).sourceName());
		// FINISHED: no longer needed, so the list no longer holds it and it is not in progress.
		assertTrue(DropTargets.targets(items, null, Map.of(), Set.of("Another Quest")).isEmpty());
		// No state read yet (null) applies no filter, so the older overloads are unchanged.
		assertEquals(1, DropTargets.targets(items, null).size());
	}

	@Test
	public void anotherQuestThatAllowsTheItemBeforehandKeepsItOutlined()
	{
		QuestItems.Total total = tail("Witch's Potion", ONLY_AFTER_START);
		total.add(new QuestItems.Line("Rat's tail", 300, 1, 0, false, false, RAT, null, null, "", List.of()),
			"Other Quest");
		assertEquals(1, DropTargets.targets(List.of(total), null, Map.of(), Set.of()).size());
	}

	@Test
	public void questOnlyFlagSurvivesCopyAndAbsorb()
	{
		QuestItems.Total merged = new QuestItems.Total("Rat's tail", 300, 0, RAT);
		merged.absorb(tail("Witch's Potion", ONLY_AFTER_START).copy());
		assertTrue(DropTargets.targets(List.of(merged), null, Map.of(), Set.of()).isEmpty());
		assertEquals(1, DropTargets.targets(List.of(merged), null, Map.of(), Set.of("witch's potion")).size());
	}

	@Test
	public void currentQuestScopeFiltersOtherQuests()
	{
		List<QuestItems.Total> items = List.of(
			total("White bead", 0, 1, "Imp Catcher", IMP),
			total("Bones", 0, 1, "Other Quest", List.of("Drop: Goblin (Always)")));
		assertEquals(1, DropTargets.targets(items, "imp catcher").size());
		assertEquals("Imp", DropTargets.targets(items, "Imp Catcher").get(0).sourceName());
		assertEquals(2, DropTargets.targets(items, null).size());
		assertTrue(DropTargets.targets(items, "Unrelated").isEmpty());
	}
}
