package com.vinnyvangogh.questroute;

import com.google.gson.Gson;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** An ungrouped item line over the real bundled graph is listed as the graph names it. */
public class QuestItemsGraphLineTest
{
	@Test
	public void theGraphLineIsListedAsNamed() throws Exception
	{
		Map<String, Long> held = new HashMap<>();
		held.put("dramen staff", 21L);
		PlayerState account = new PlayerState(new HashMap<>(), new HashMap<>(), new HashSet<String>(),
			Collections.emptyList());
		Set<String> scope = new HashSet<>(Collections.singletonList("Fairytale II - Cure a Queen"));

		QuestItems items = QuestItems.of(QuestGraph.load(new Gson()), account, held, true,
			Collections.<String>emptySet(), scope, held, Collections.<String>emptySet());

		QuestItems.Total dramen = null;
		for (QuestItems.Total total : items.totals())
		{
			if (total.name().equalsIgnoreCase("Dramen staff"))
			{
				dramen = total;
			}
		}
		assertNotNull(dramen);
		assertEquals("Dramen staff", dramen.name());
		assertTrue(dramen.covered());
		assertEquals(0L, dramen.outstanding());
	}
}
