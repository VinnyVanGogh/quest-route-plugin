package com.vinnyvangogh.questroute;

import com.google.gson.Gson;
import java.io.IOException;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** The route built with no server, from the bundled quest graph. */
public class LocalRouteTest
{
	private QuestGraph graph;

	@Before
	public void load() throws IOException
	{
		graph = QuestGraph.load(new Gson());
	}

	private PlayerState fresh(Set<String> completed)
	{
		return new PlayerState(new HashMap<>(), new HashMap<>(), completed, Collections.emptyList());
	}

	private Map<String, QuestGraph.Quest> byName()
	{
		Map<String, QuestGraph.Quest> map = new HashMap<>();
		for (QuestGraph.Quest quest : graph.quests())
		{
			map.put(quest.name(), quest);
		}
		return map;
	}

	@Test
	public void aFreshAccountGetsFreeQuestsOnlyWhenThatIsAllItChose()
	{
		List<String> route = LocalRoute.of(graph, fresh(Collections.emptySet()),
			EnumSet.of(LocalProfile.QuestType.FREE_TO_PLAY));

		assertTrue(route.contains("Cook's Assistant"));
		Map<String, QuestGraph.Quest> byName = byName();
		for (String name : route)
		{
			assertFalse(name + " is members-only", byName.get(name).members());
		}
	}

	@Test
	public void everyQuestComesAfterItsPrerequisites()
	{
		Set<String> done = new HashSet<>();
		List<String> route = LocalRoute.of(graph, fresh(done), EnumSet.allOf(LocalProfile.QuestType.class));
		assertFalse(route.isEmpty());

		Map<Long, QuestGraph.Quest> byId = new HashMap<>();
		for (QuestGraph.Quest quest : graph.quests())
		{
			byId.put(quest.id(), quest);
		}
		Set<String> seen = new HashSet<>();
		Map<String, QuestGraph.Quest> byName = byName();
		for (String name : route)
		{
			for (long id : byName.get(name).prerequisites())
			{
				assertTrue(name + " needs " + byId.get(id).name() + " first", seen.contains(byId.get(id).name()));
			}
			seen.add(name);
		}
	}

	@Test
	public void aFinishedQuestIsNotOnTheRoute()
	{
		List<String> route = LocalRoute.of(graph, fresh(Set.of("Cook's Assistant")),
			EnumSet.allOf(LocalProfile.QuestType.class));

		assertFalse(route.contains("Cook's Assistant"));
	}

	@Test
	public void theOrderIsTheSameEveryTime()
	{
		Set<LocalProfile.QuestType> all = EnumSet.allOf(LocalProfile.QuestType.class);

		assertEquals(LocalRoute.of(graph, fresh(Collections.emptySet()), all),
			LocalRoute.of(graph, fresh(Collections.emptySet()), all));
	}

	@Test
	public void noChosenTypesOrNoGraphMeansNoRoute()
	{
		assertTrue(LocalRoute.of(graph, fresh(Collections.emptySet()), EnumSet.noneOf(LocalProfile.QuestType.class)).isEmpty());
		assertTrue(LocalRoute.of(null, fresh(Collections.emptySet()), EnumSet.allOf(LocalProfile.QuestType.class)).isEmpty());
		assertTrue(LocalRoute.of(graph, null, EnumSet.allOf(LocalProfile.QuestType.class)).isEmpty());
	}

	private static LocalProfile marks(LocalProfile.Mark mark, String... quests)
	{
		LocalProfile profile = LocalProfile.create(LocalProfile.AccountType.MAIN,
			EnumSet.allOf(LocalProfile.QuestType.class), null);
		for (String quest : quests)
		{
			profile = profile.toggled(mark, quest);
		}
		return profile;
	}

	@Test
	public void aRefusedQuestAndWhatNeedsItAreLeftOff()
	{
		Set<LocalProfile.QuestType> all = EnumSet.allOf(LocalProfile.QuestType.class);
		List<String> plain = LocalRoute.of(graph, fresh(Collections.emptySet()), all);
		assertTrue(plain.contains("Cook's Assistant"));

		List<String> route = LocalRoute.of(graph, fresh(Collections.emptySet()), all,
			marks(LocalProfile.Mark.REFUSED, "Cook's Assistant"));
		assertFalse(route.contains("Cook's Assistant"));
		assertFalse("Recipe for Disaster needs Cook's Assistant", route.contains("Recipe for Disaster"));
	}

	@Test
	public void pinnedQuestsLeadInPinOrderAndDeferredOnesTrail()
	{
		Set<LocalProfile.QuestType> all = EnumSet.allOf(LocalProfile.QuestType.class);
		List<String> route = LocalRoute.of(graph, fresh(Collections.emptySet()), all,
			marks(LocalProfile.Mark.PINNED, "Sheep Shearer", "Cook's Assistant")
				.toggled(LocalProfile.Mark.DEFERRED, "Rune Mysteries"));

		assertEquals("Sheep Shearer", route.get(0));
		assertEquals("Cook's Assistant", route.get(1));

		// Deferred means "after everything that does not need it": only its
		// own dependants (Enter the Abyss) may follow it.
		List<String> plain = LocalRoute.of(graph, fresh(Collections.emptySet()), all);
		int at = route.indexOf("Rune Mysteries");
		assertTrue(at > plain.indexOf("Rune Mysteries"));
		long runeMysteries = byName().get("Rune Mysteries").id();
		for (String later : route.subList(at + 1, route.size()))
		{
			assertTrue(later + " does not need Rune Mysteries", byName().get(later).prerequisites().contains(runeMysteries));
		}
	}

	@Test
	public void refusingClearsAPinAndPinAndDeferExcludeEachOther()
	{
		LocalProfile profile = marks(LocalProfile.Mark.PINNED, "Sheep Shearer");
		assertTrue(profile.has(LocalProfile.Mark.PINNED, "Sheep Shearer"));
		profile = profile.toggled(LocalProfile.Mark.DEFERRED, "Sheep Shearer");
		assertFalse(profile.has(LocalProfile.Mark.PINNED, "Sheep Shearer"));
		assertTrue(profile.has(LocalProfile.Mark.DEFERRED, "Sheep Shearer"));
		profile = profile.toggled(LocalProfile.Mark.REFUSED, "Sheep Shearer");
		assertFalse(profile.has(LocalProfile.Mark.DEFERRED, "Sheep Shearer"));
		assertTrue(profile.has(LocalProfile.Mark.REFUSED, "Sheep Shearer"));
		assertFalse(profile.hideBlocked());
		assertTrue(profile.toggled(LocalProfile.Mark.HIDE_BLOCKED, "").hideBlocked());
		assertTrue("marks survive a route write",
			profile.withRoute(1, Collections.emptyList(), Collections.emptyList()).refused().contains("Sheep Shearer"));
	}

	@Test
	public void aBuildRuleKeepsAForbiddenQuestOffTheRoute()
	{
		// Capping Attack and Prayer at 1 makes Land of the Goblins' chain
		// permanently blocked; see QuestClassifier's own doc.
		PlayerState capped = new PlayerState(new HashMap<>(), new HashMap<>(), Collections.emptySet(),
			java.util.Arrays.asList(BuildRule.local("attack", "max_level", 1, ""),
				BuildRule.local("prayer", "max_level", 1, "")));

		List<String> route = LocalRoute.of(graph, capped, EnumSet.allOf(LocalProfile.QuestType.class));

		assertFalse(route.contains("Land of the Goblins"));
	}

	private PlayerState withLevels(Map<String, Integer> levels, Set<String> completed)
	{
		return new PlayerState(levels, new HashMap<>(), completed, Collections.emptyList());
	}

	@Test
	public void pinningAQuestPullsItsPrerequisiteChainToTheFront()
	{
		Set<LocalProfile.QuestType> all = EnumSet.allOf(LocalProfile.QuestType.class);

		// Monkey Madness I needs The Grand Tree (25 Agility) and Tree Gnome Village.
		List<String> mmRoute = LocalRoute.of(graph,
			withLevels(Map.of("agility", 25), Collections.emptySet()),
			all, marks(LocalProfile.Mark.PINNED, "Monkey Madness I"));
		assertEquals(List.of("The Grand Tree", "Tree Gnome Village", "Monkey Madness I"),
			mmRoute.subList(0, 3));

		// Multi-hop chain: The Enchanted Key <- Making History <- Priest in Peril, The Restless Ghost.
		List<String> chainRoute = LocalRoute.of(graph, fresh(Collections.emptySet()),
			all, marks(LocalProfile.Mark.PINNED, "The Enchanted Key"));
		assertEquals(List.of("Priest in Peril", "The Restless Ghost", "Making History", "The Enchanted Key"),
			chainRoute.subList(0, 4));
		assertTrue("rest of route follows the pinned chain", chainRoute.size() > 4);
	}

	@Test
	public void twoPinnedChainsRespectPinOrder()
	{
		Set<LocalProfile.QuestType> all = EnumSet.allOf(LocalProfile.QuestType.class);
		// Plague City sorts alphabetically before Priest in Peril, so pin 0's chain
		// must still finish before pin 1's chain begins.
		List<String> route = LocalRoute.of(graph, fresh(Collections.emptySet()), all,
			marks(LocalProfile.Mark.PINNED, "The Enchanted Key", "Biohazard"));

		assertEquals(
			List.of("Priest in Peril", "The Restless Ghost", "Making History", "The Enchanted Key",
				"Plague City", "Biohazard"),
			route.subList(0, 6));
	}

	@Test
	public void completedPrerequisiteOfPinnedQuestIsNotReAdded()
	{
		Set<LocalProfile.QuestType> all = EnumSet.allOf(LocalProfile.QuestType.class);
		List<String> route = LocalRoute.of(graph,
			withLevels(Map.of("agility", 25), Set.of("The Grand Tree")),
			all, marks(LocalProfile.Mark.PINNED, "Monkey Madness I"));

		assertFalse(route.contains("The Grand Tree"));
		assertEquals(List.of("Tree Gnome Village", "Monkey Madness I"), route.subList(0, 2));
	}

	@Test
	public void unroutablePinnedQuestDoesNotPullPrerequisitesForward()
	{
		Set<LocalProfile.QuestType> all = EnumSet.allOf(LocalProfile.QuestType.class);
		List<String> plain = LocalRoute.of(graph, fresh(Collections.emptySet()), all);

		// Directly skill-blocked: Animal Magnetism needs levels a fresh account lacks.
		List<String> directBlocked = LocalRoute.of(graph, fresh(Collections.emptySet()), all,
			marks(LocalProfile.Mark.PINNED, "Animal Magnetism"));
		assertEquals(plain, directBlocked);

		// Indirectly skill-blocked: Monkey Madness I needs The Grand Tree (25 Agility).
		List<String> indirectBlocked = LocalRoute.of(graph, fresh(Collections.emptySet()), all,
			marks(LocalProfile.Mark.PINNED, "Monkey Madness I"));
		assertEquals(plain, indirectBlocked);
	}

	@Test
	public void refusedPrerequisiteKeepsPinnedQuestOffRouteWithoutPullingOtherPrereqs()
	{
		Set<LocalProfile.QuestType> all = EnumSet.allOf(LocalProfile.QuestType.class);
		LocalProfile refusedOnly = marks(LocalProfile.Mark.REFUSED, "Priest in Peril");
		List<String> baseline = LocalRoute.of(graph, fresh(Collections.emptySet()), all, refusedOnly);

		LocalProfile refusedAndPinned = refusedOnly.toggled(LocalProfile.Mark.PINNED, "Nature Spirit");
		List<String> route = LocalRoute.of(graph, fresh(Collections.emptySet()), all, refusedAndPinned);

		assertFalse(route.contains("Priest in Peril"));
		assertFalse(route.contains("Nature Spirit"));
		assertEquals(baseline, route);
	}

	@Test
	public void deferredBehaviourUnchangedAlongsidePinnedPrerequisiteChain()
	{
		Set<LocalProfile.QuestType> all = EnumSet.allOf(LocalProfile.QuestType.class);
		List<String> plain = LocalRoute.of(graph, fresh(Collections.emptySet()), all);
		List<String> route = LocalRoute.of(graph, fresh(Collections.emptySet()), all,
			marks(LocalProfile.Mark.PINNED, "Biohazard")
				.toggled(LocalProfile.Mark.DEFERRED, "Rune Mysteries"));

		assertEquals(List.of("Plague City", "Biohazard"), route.subList(0, 2));
		int at = route.indexOf("Rune Mysteries");
		assertTrue(at > plain.indexOf("Rune Mysteries"));
		long runeMysteries = byName().get("Rune Mysteries").id();
		for (String later : route.subList(at + 1, route.size()))
		{
			assertTrue(later + " does not need Rune Mysteries",
				byName().get(later).prerequisites().contains(runeMysteries));
		}
	}

	@Test
	public void sharedPrerequisiteTakesEarliestPinBand()
	{
		Set<LocalProfile.QuestType> all = EnumSet.allOf(LocalProfile.QuestType.class);
		// Nature Spirit (pin 0) and Making History (pin 2) both need Priest in Peril
		// and The Restless Ghost; Biohazard (pin 1) sits between them.
		List<String> route = LocalRoute.of(graph, fresh(Collections.emptySet()), all,
			marks(LocalProfile.Mark.PINNED, "Nature Spirit", "Biohazard", "Making History"));

		assertEquals(
			List.of("Priest in Peril", "The Restless Ghost", "Nature Spirit",
				"Plague City", "Biohazard", "Making History"),
			route.subList(0, 6));
	}
}
