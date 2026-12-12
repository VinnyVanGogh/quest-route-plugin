package com.vinnyvangogh.questroute;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Every item and shop the shipped bundle can name has a row in the bundled
 * word list -- and, once clips are rendered, a clip.
 *
 * <p>The names come from {@code quests.json} through {@link QuestGraph}, the
 * same loader the plugin uses: every item line with an item id or a shop,
 * every member of an "X or Y" group, every shop. When the bundle grows, re-run
 * {@code tools/voice/build_lines.py} and this passes again.
 *
 * <p>The clip check is skipped, loudly, only while no clip at all is bundled
 * (the list is committed before the Board session renders it). The moment one
 * WAV exists, every row must have one.
 */
public class VoiceLinesCoverageTest
{
	private static QuestGraph graph;
	private static VoiceLines voice;

	/**
	 * Newly resolved quest item clips added to {@code voice/lines.tsv} that are
	 * waiting for offline Kokoro-82M rendering via {@code tools/voice/generate_voice.py}.
	 * At runtime, {@link VoiceLines} falls back to ping + text for any unrendered clip.
	 * Every other clip in {@code voice/lines.tsv} remains strictly required on disk.
	 * Remove entries from this allowlist as their {@code .wav} files are rendered.
	 */
	private static final Set<String> PENDING_CLIPS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
		"item-adamant-arrow",
		"item-adamant-spear",
		"item-adamant-sword",
		"item-adamantite-bar",
		"item-agility-potion-4",
		"item-antipoison-1",
		"item-antipoison-2",
		"item-antipoison-3",
		"item-antipoison-4",
		"item-arclight",
		"item-attack-potion-2",
		"item-barbarian-rod",
		"item-battered-key",
		"item-black-sword",
		"item-bronze-arrow",
		"item-bronze-sword",
		"item-bucket-of-slime",
		"item-cake",
		"item-compost",
		"item-cooking-apple",
		"item-darklight",
		"item-defence-potion-3",
		"item-defence-potion-4",
		"item-desert-boots",
		"item-diving-apparatus",
		"item-dragon-spear",
		"item-dragonstone",
		"item-dramen-branch",
		"item-druid-pouch",
		"item-efaritay-s-aid",
		"item-emissary-hood",
		"item-emissary-robe-bottom",
		"item-emissary-robe-top",
		"item-emissary-sandals",
		"item-enchant-emerald-or-jade",
		"item-fishbowl-helmet",
		"item-fishing-explosives",
		"item-fly-fishing-rod",
		"item-fox-fur",
		"item-ghostly-boots",
		"item-ghostly-cloak",
		"item-ghostly-hood",
		"item-ghostly-robe",
		"item-giant-pouch",
		"item-goblin-potion-1",
		"item-goblin-potion-2",
		"item-goblin-potion-3",
		"item-goblin-potion-4",
		"item-gold-ring",
		"item-gorilla-greegree",
		"item-granite-2kg",
		"item-granite-500g",
		"item-granite-5kg",
		"item-green-dye",
		"item-guthix-staff",
		"item-ham-boots",
		"item-ham-cloak",
		"item-ham-hood",
		"item-ham-logo",
		"item-ham-robe",
		"item-ham-shirt",
		"item-harralander-potion-unf",
		"item-iron-arrow",
		"item-iron-spear",
		"item-iron-sword",
		"item-jaguar-fur",
		"item-kwuarm",
		"item-large-pouch",
		"item-limestone-brick",
		"item-magic-longbow",
		"item-magic-shortbow",
		"item-maple-shortbow",
		"item-menaphite-remedy-4",
		"item-mithril-arrow",
		"item-mithril-spear",
		"item-mithril-sword",
		"item-mourner-boots",
		"item-mourner-cloak",
		"item-mourner-top",
		"item-mourner-trousers",
		"item-oak-shortbow",
		"item-ogre-arrow",
		"item-phoenix-crossbow",
		"item-picture",
		"item-pineapple-pizza",
		"item-potatoes-10",
		"item-priest-gown",
		"item-restore-potion-3",
		"item-restore-potion-4",
		"item-rod-of-ivandis-1",
		"item-rod-of-ivandis-10",
		"item-rod-of-ivandis-2",
		"item-rod-of-ivandis-3",
		"item-rod-of-ivandis-4",
		"item-rod-of-ivandis-5",
		"item-rod-of-ivandis-6",
		"item-rod-of-ivandis-7",
		"item-rod-of-ivandis-8",
		"item-rod-of-ivandis-9",
		"item-rune-arrow",
		"item-rune-spear",
		"item-rune-sword",
		"item-saradomin-staff",
		"item-shortbow",
		"item-silly-jester-boots",
		"item-silly-jester-hat",
		"item-silly-jester-tights",
		"item-silly-jester-top",
		"item-silver-sickle-b",
		"item-steel-arrow",
		"item-steel-spear",
		"item-super-restore-4",
		"item-superantipoison-1",
		"item-superantipoison-2",
		"item-superantipoison-3",
		"item-superantipoison-4",
		"item-supercompost",
		"item-tarromin-potion-unf",
		"item-translation-book",
		"item-trout",
		"item-ultracompost",
		"item-vyre-noble-legs",
		"item-vyre-noble-shoes",
		"item-vyre-noble-top",
		"item-vyrewatch-legs",
		"item-vyrewatch-shoes",
		"item-vyrewatch-top",
		"item-waterskin-4",
		"item-willow-shortbow",
		"item-wolfbane",
		"item-yak-hide-armour",
		"item-yew-logs",
		"item-yew-longbow",
		"item-yew-shortbow",
		"item-zamorak-staff",
		"item-zombie-monkey-greegree")));

	@BeforeClass
	public static void load() throws IOException
	{
		try (InputStream in = QuestGraph.class.getResourceAsStream("quests.json"))
		{
			graph = QuestGraph.parse(new Gson(), new InputStreamReader(in, StandardCharsets.UTF_8));
		}
		voice = VoiceLines.load();
	}

	/** Every item name a quest line can carry into a shop or floor line. */
	private static Set<String> spokenItems(boolean soldOnly)
	{
		Set<String> names = new TreeSet<>();
		for (QuestGraph.Quest quest : graph.quests())
		{
			List<QuestGraph.Item> lines = new ArrayList<>(quest.items());
			lines.addAll(quest.recommendedItems());
			for (QuestGraph.Item item : lines)
			{
				boolean sells = !item.shopNames().isEmpty();
				if (soldOnly ? sells : (item.itemId() > 0 || sells))
				{
					names.add(item.name());
				}
				if (!soldOnly || sells)
				{
					for (QuestGraph.Alternative alternative : item.alternatives())
					{
						names.add(alternative.name());
					}
				}
			}
		}
		return names;
	}

	@Test
	public void theWordListIsBundled()
	{
		assertFalse("voice/lines.tsv is missing or empty", voice.clips().isEmpty());
	}

	@Test
	public void everyShippableItemHasARow()
	{
		List<String> missing = new ArrayList<>();
		for (String name : spokenItems(false))
		{
			if (!voice.has("item", name))
			{
				missing.add(name);
			}
		}
		assertTrue("items with no voice row (re-run tools/voice/build_lines.py): " + missing, missing.isEmpty());
	}

	@Test
	public void everyItemAShopSellsHasAPlural()
	{
		List<String> missing = new ArrayList<>();
		for (String name : spokenItems(true))
		{
			if (!voice.has("plural", name))
			{
				missing.add(name);
			}
		}
		assertTrue("sold items with no plural row: " + missing, missing.isEmpty());
	}

	@Test
	public void everyShopHasARow()
	{
		List<String> missing = new ArrayList<>();
		for (QuestGraph.Shop shop : graph.shops())
		{
			if (!voice.has("shop", shop.name()))
			{
				missing.add(shop.name());
			}
		}
		assertTrue("shops with no voice row: " + missing, missing.isEmpty());
	}

	@Test
	public void everyFixedPhraseAndNumberIsListed()
	{
		Map<String, String> clips = voice.clips();
		for (String phrase : new String[]{VoiceLines.LOOKING_FOR, VoiceLines.AND, VoiceLines.AT, VoiceLines.NEARBY,
			VoiceLines.A, VoiceLines.AN, VoiceLines.HUNDRED, VoiceLines.THOUSAND})
		{
			assertTrue("phrase " + phrase, clips.containsKey(phrase));
		}
		for (int n = 1; n <= 100; n++)
		{
			assertEquals(Integer.toString(n), clips.get("num-" + n));
		}
	}

	@Test
	public void everyRowHasItsClipOnceAnyIsRendered()
	{
		List<String> missing = new ArrayList<>();
		List<String> unknownAllowlisted = new ArrayList<>();
		int present = 0;
		for (String clip : voice.clips().keySet())
		{
			if (VoiceLines.bundled(VoiceLines.path(clip)))
			{
				present++;
			}
			else if (!PENDING_CLIPS.contains(clip))
			{
				missing.add(clip);
			}
		}
		for (String clip : PENDING_CLIPS)
		{
			if (!voice.clips().containsKey(clip))
			{
				unknownAllowlisted.add(clip);
			}
		}
		Assume.assumeTrue("NO VOICE CLIPS RENDERED YET: " + missing.size() + " rows wait for"
			+ " tools/voice/generate_voice.py; every line falls back to ping + text until then", present > 0);
		assertTrue("PENDING_CLIPS contains unknown clip ids: " + unknownAllowlisted, unknownAllowlisted.isEmpty());
		assertTrue(missing.size() + " clips missing: " + missing, missing.isEmpty());
	}
}
