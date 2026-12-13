package com.vinnyvangogh.questroute;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class QuestSearchTest
{
	private static final Gson GSON = new Gson();

	private static QuestGraph sampleGraph()
	{
		return GSON.fromJson("{\"version\":12,\"quests\":["
			+ "{\"id\":202,\"slug\":\"the_final_dawn\",\"name\":\"The Final Dawn\","
			+ "\"item_rewards\":[{\"name\":\"Potato sack\",\"kind\":\"item\",\"note\":\"head slot\"},"
			+ "{\"name\":\"Arkan blade\",\"kind\":\"item\"}]},"
			+ "{\"id\":40,\"slug\":\"underground_pass\",\"name\":\"Underground Pass\","
			+ "\"item_rewards\":[{\"name\":\"Iban's staff\",\"kind\":\"item\"}]},"
			+ "{\"id\":1,\"slug\":\"cooks_assistant\",\"name\":\"Cook's Assistant\","
			+ "\"item_rewards\":[]},"
			+ "{\"id\":2,\"slug\":\"shadow_sword\",\"name\":\"Shadow Sword\","
			+ "\"item_rewards\":[]},"
			+ "{\"id\":3,\"slug\":\"curse_of_the_empty_lord\",\"name\":\"Curse of the Empty Lord\","
			+ "\"item_rewards\":[{\"name\":\"Shadow Sword\",\"kind\":\"item\"},{\"name\":\"Ghostly robes\",\"kind\":\"item\"}]},"
			+ "{\"id\":4,\"slug\":\"dwarf_cannon\",\"name\":\"Dwarf Cannon\","
			+ "\"item_rewards\":[{\"name\":\"Dwarf Cannon\",\"kind\":\"unlock\"}]}"
			+ "],\"diary_tasks\":[]}", QuestGraph.class);
	}

	private static List<String> matchingNames(QuestGraph graph, String query)
	{
		List<String> out = new ArrayList<>();
		for (QuestGraph.Quest q : graph.quests())
		{
			if (QuestRoutePanel.matchesQuest(q, query))
			{
				out.add(q.name());
			}
		}
		return out;
	}

	@Test
	public void textOrAPickedStatusIsASearch()
	{
		assertTrue(QuestRoutePanel.searching("shilo village", null));
		assertTrue(QuestRoutePanel.searching("", QuestStatus.COMPLETE));
	}

	@Test
	public void anEmptyOrBlankBoxIsNot()
	{
		assertFalse(QuestRoutePanel.searching("", null));
		assertFalse(QuestRoutePanel.searching("   ", null));
		assertFalse(QuestRoutePanel.searching(null, null));
	}

	@Test
	public void potatoSackMatchesTheFinalDawnInBundledGraphAndOnlyQuestsListingIt() throws Exception
	{
		QuestGraph bundled = QuestGraph.load(GSON);
		assertEquals(List.of("The Final Dawn"), matchingNames(bundled, "potato sack"));
		assertEquals("Potato sack", QuestRoutePanel.matchedReward(bundled.byName("The Final Dawn"), "potato sack"));
		assertEquals("", QuestRoutePanel.matchedReward(bundled.byName("Underground Pass"), "potato sack"));
	}

	@Test
	public void searchIsCaseInsensitiveTrimsSpacesAndHandlesApostrophes()
	{
		QuestGraph graph = sampleGraph();
		assertEquals(List.of("The Final Dawn"), matchingNames(graph, "  PoTaTo SaCk  "));
		assertEquals(List.of("Underground Pass"), matchingNames(graph, "iban's staff"));
		assertEquals(List.of("Underground Pass"), matchingNames(graph, "IBAN\u2019S STAFF"));
		assertEquals(List.of("Underground Pass"), matchingNames(graph, "ibans staff"));
		assertEquals(List.of("Cook's Assistant"), matchingNames(graph, "cooks assistant"));
		// A lone apostrophe must only match names/rewards containing one, never every quest.
		assertEquals(List.of("Underground Pass", "Cook's Assistant"), matchingNames(graph, "'"));
	}

	@Test
	public void noMatchReturnsEmptyListWithoutException()
	{
		QuestGraph graph = sampleGraph();
		assertTrue(matchingNames(graph, "zzz_no_such_item_999").isEmpty());
		assertEquals("", QuestRoutePanel.matchedReward(null, "potato sack"));
		assertFalse(QuestRoutePanel.matchesQuest(null, "potato sack"));
	}

	@Test
	public void questWithNoItemRewardsIsStillFoundByNameAndEmptySearchMatchesAll()
	{
		QuestGraph graph = sampleGraph();
		assertEquals(List.of("Cook's Assistant"), matchingNames(graph, "cook's"));
		assertEquals("", QuestRoutePanel.matchedReward(graph.get(1), "cook's"));
		assertEquals(graph.quests().size(), matchingNames(graph, "").size());
		assertEquals(graph.quests().size(), matchingNames(graph, "   ").size());
		assertEquals("", QuestRoutePanel.matchedReward(graph.get(202), ""));
	}

	@Test
	public void itemNameEqualToAnotherQuestNameMatchesBothWithoutDuplicating()
	{
		QuestGraph graph = sampleGraph();
		assertEquals(List.of("Shadow Sword", "Curse of the Empty Lord"), matchingNames(graph, "shadow sword"));
		assertEquals("", QuestRoutePanel.matchedReward(graph.get(2), "shadow sword"));
		assertEquals("Shadow Sword", QuestRoutePanel.matchedReward(graph.get(3), "shadow sword"));
		// Quest matching both its own name and its own reward still appears once.
		assertEquals(List.of("Dwarf Cannon"), matchingNames(graph, "dwarf cannon"));
	}
}
