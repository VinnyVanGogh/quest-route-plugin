package com.vinnyvangogh.questroute;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.ObjectID1Access;
import org.junit.Test;

/**
 * Checks every {@code drop_objects} id in the bundled quest data against RuneLite's
 * {@code net.runelite.api.gameval.ObjectID} constants. A wrong id (Marlo's crate was once a
 * fermenting vat) fails here.
 *
 * <p>{@link #EXPECTED} is the single source of truth: for each source it lists the gameval
 * constants by direct reference (so a renamed or removed constant fails to compile, and the id is
 * whatever gameval says) paired with the constant's name. The test then requires that
 * <ul>
 *   <li>the bundled table and this list cover exactly the same sources,</li>
 *   <li>each source's ids in {@code quests.json} are exactly the listed constants' ids,</li>
 *   <li>each entry's cite names every one of its constants, and</li>
 *   <li>each constant's name shares a word with the source (or is on {@link #NAME_ALLOW_LIST}).</li>
 * </ul>
 * No reflection is used.
 */
public class DropObjectIdsTest
{
	/** A gameval constant: its value, read from the constant itself, and its name as written. */
	private static final class Constant
	{
		final int id;
		final String name;

		Constant(int id, String name)
		{
			this.id = id;
			this.name = name;
		}
	}

	private static Constant c(int id, String name)
	{
		return new Constant(id, name);
	}

	private static final Map<String, List<Constant>> EXPECTED = new LinkedHashMap<>();

	private static void expect(String source, Constant... constants)
	{
		EXPECTED.put(source, List.of(constants));
	}

	static
	{
		expect("Crate (Elemental Workshop I, leather)", c(ObjectID.ELEMENTAL_WORKSHOP_BOX_1, "ELEMENTAL_WORKSHOP_BOX_1"));
		expect("Tar barrel#Full", c(ObjectID.LUNAR_PIRATE_SMALL_TAR_BARREL, "LUNAR_PIRATE_SMALL_TAR_BARREL"));
		expect("Crate (Armadyl's Eyrie)", c(ObjectID.GODWARS_CRATE, "GODWARS_CRATE"));
		expect("Crate (Blisterwood logs)",
			c(ObjectID1Access.MYQ6_SUGADINTI_HIDEOUT_BLISTERWOOD_CRATE, "MYQ6_SUGADINTI_HIDEOUT_BLISTERWOOD_CRATE"));
		expect("Crate (cleaning kit)", c(ObjectID.FOSSIL_TOOL_CRATE, "FOSSIL_TOOL_CRATE"));
		expect("Crate (Goblin Temple)", c(ObjectID1Access.LOTG_ARMOUR_CRATE, "LOTG_ARMOUR_CRATE"));
		expect("Cupboard (specimen jar)",
			c(ObjectID.QIP_DIGSITE_CUPBOARDSHUT, "QIP_DIGSITE_CUPBOARDSHUT"),
			c(ObjectID.QIP_DIGSITE_CUPBOARDOPEN, "QIP_DIGSITE_CUPBOARDOPEN"));
		expect("Goutweed Crate", c(ObjectID.EADGAR_CRATE_GOUTWEED, "EADGAR_CRATE_GOUTWEED"));
		expect("Muddy chest", c(ObjectID.MUDDY_CHESTCLOSED, "MUDDY_CHESTCLOSED"));
		expect("Unlocked Ogre chest", c(ObjectID.CHOMPYBIRD_CHEST_OPEN, "CHOMPYBIRD_CHEST_OPEN"));
		expect("Sacks (Digsite)", c(ObjectID.DIGSAMPLESACKS, "DIGSAMPLESACKS"));
		expect("Tools (Varrock Museum)", c(ObjectID.VM_DIGSITE_TOOLS, "VM_DIGSITE_TOOLS"));
		expect("Rotten Apple Pile", c(ObjectID.MOURNING_ORCHARD_APPLEPILE, "MOURNING_ORCHARD_APPLEPILE"));
		expect("Barrel (cooking apples)#Rotten",
			c(ObjectID.LUNAR_PIRATE_APPLE_BARREL_BROWNSTUFF, "LUNAR_PIRATE_APPLE_BARREL_BROWNSTUFF"));
		expect("Birdhouse (scenery)", c(ObjectID.BIRDHOUSE_NORMAL_BIRD, "BIRDHOUSE_NORMAL_BIRD"));
		expect("Oak birdhouse", c(ObjectID.BIRDHOUSE_OAK_BIRD, "BIRDHOUSE_OAK_BIRD"));
		expect("Nettles (scenery)",
			c(ObjectID.NETTLES, "NETTLES"),
			c(ObjectID.NETTLES1, "NETTLES1"),
			c(ObjectID.NETTLES2, "NETTLES2"),
			c(ObjectID.NETTLES3, "NETTLES3"),
			c(ObjectID.NETTLES4, "NETTLES4"),
			c(ObjectID.NETTLES5, "NETTLES5"),
			c(ObjectID.NETTLES6, "NETTLES6"));
		expect("Goutweed (plant)", c(ObjectID.GOUTWEED_FULLYGROWN, "GOUTWEED_FULLYGROWN"));
		expect("Snape grass plant", c(ObjectID1Access.SNAPEGRASS_FULLYGROWN, "SNAPEGRASS_FULLYGROWN"));
		expect("Limpwurt plant", c(ObjectID.LIMPWURT_FULLYGROWN, "LIMPWURT_FULLYGROWN"));
		expect("Whiteberry bush",
			c(ObjectID.WHITEBERRY_BUSH_BERRY_1, "WHITEBERRY_BUSH_BERRY_1"),
			c(ObjectID.WHITEBERRY_BUSH_BERRY_2, "WHITEBERRY_BUSH_BERRY_2"),
			c(ObjectID.WHITEBERRY_BUSH_BERRY_3, "WHITEBERRY_BUSH_BERRY_3"),
			c(ObjectID.WHITEBERRY_BUSH_BERRY_4, "WHITEBERRY_BUSH_BERRY_4"));
		expect("Jangerberry bush",
			c(ObjectID.JANGERBERRY_BUSH_BERRY_1, "JANGERBERRY_BUSH_BERRY_1"),
			c(ObjectID.JANGERBERRY_BUSH_BERRY_2, "JANGERBERRY_BUSH_BERRY_2"),
			c(ObjectID.JANGERBERRY_BUSH_BERRY_3, "JANGERBERRY_BUSH_BERRY_3"),
			c(ObjectID.JANGERBERRY_BUSH_BERRY_4, "JANGERBERRY_BUSH_BERRY_4"));
		expect("Cadavaberry bush",
			c(ObjectID.CADAVABERRY_BUSH_BERRY_1, "CADAVABERRY_BUSH_BERRY_1"),
			c(ObjectID.CADAVABERRY_BUSH_BERRY_2, "CADAVABERRY_BUSH_BERRY_2"),
			c(ObjectID.CADAVABERRY_BUSH_BERRY_3, "CADAVABERRY_BUSH_BERRY_3"),
			c(ObjectID.CADAVABERRY_BUSH_BERRY_4, "CADAVABERRY_BUSH_BERRY_4"));
		expect("Cadava bush (wild)",
			c(ObjectID.FAI_VARROCK_CADAVABUSH_2, "FAI_VARROCK_CADAVABUSH_2"),
			c(ObjectID.FAI_VARROCK_CADAVABUSH_1, "FAI_VARROCK_CADAVABUSH_1"));
		expect("Blisterwood tree", c(ObjectID1Access.BLISTERWOOD_TREE, "BLISTERWOOD_TREE"));
		expect("Dead tree (2021 Christmas event)", c(ObjectID1Access.DEADTREE3_SNOWY, "DEADTREE3_SNOWY"));
		expect("Oak tree (2024 Christmas event)", c(ObjectID1Access.XMAS24_OAKTREE01_SNOW01, "XMAS24_OAKTREE01_SNOW01"));
		expect("Jungle tree",
			c(ObjectID.MM_BUSH_KHARAZI_JUNGLE_TREE1, "MM_BUSH_KHARAZI_JUNGLE_TREE1"),
			c(ObjectID.MM_BUSH_KHARAZI_JUNGLE_TREE2, "MM_BUSH_KHARAZI_JUNGLE_TREE2"));
		expect("Magic tree", c(ObjectID.MAGICTREE, "MAGICTREE"));
		expect("Magic tree (Farming)",
			c(ObjectID.MAGIC_TREE_FULLYGROWN_1, "MAGIC_TREE_FULLYGROWN_1"),
			c(ObjectID.MAGIC_TREE_FULLYGROWN_2, "MAGIC_TREE_FULLYGROWN_2"));
		expect("Maple tree",
			c(ObjectID.MAPLETREE, "MAPLETREE"),
			c(ObjectID1Access.PRIF_MAPLETREE, "PRIF_MAPLETREE"),
			c(ObjectID1Access.MAPLETREE_UPDATE, "MAPLETREE_UPDATE"));
		expect("Maple tree (Farming)",
			c(ObjectID.MAPLE_TREE_FULLYGROWN_1, "MAPLE_TREE_FULLYGROWN_1"),
			c(ObjectID.MAPLE_TREE_FULLYGROWN_2, "MAPLE_TREE_FULLYGROWN_2"));
		expect("Oak tree",
			c(ObjectID.OAKTREE, "OAKTREE"),
			c(ObjectID1Access.TREE_OAK_DEFAULT01, "TREE_OAK_DEFAULT01"),
			c(ObjectID1Access.AVIUM_OAK_1, "AVIUM_OAK_1"));
		expect("Willow tree",
			c(ObjectID.WILLOWTREE, "WILLOWTREE"),
			c(ObjectID.WILLOW_TREE2, "WILLOW_TREE2"),
			c(ObjectID.WILLOW_TREE3, "WILLOW_TREE3"),
			c(ObjectID.WILLOW_TREE4, "WILLOW_TREE4"));
		expect("Willow tree (Farming)",
			c(ObjectID.WILLOW_TREE_FULLYGROWN_1, "WILLOW_TREE_FULLYGROWN_1"),
			c(ObjectID.WILLOW_TREE_FULLYGROWN_2, "WILLOW_TREE_FULLYGROWN_2"));
		expect("Barronite rocks",
			c(ObjectID1Access.CAMDOZAALROCK1, "CAMDOZAALROCK1"),
			c(ObjectID1Access.CAMDOZAALROCK2, "CAMDOZAALROCK2"));
		expect("Soft clay rocks",
			c(ObjectID1Access.PRIF_MINE_SOFTCLAYROCK1, "PRIF_MINE_SOFTCLAYROCK1"),
			c(ObjectID1Access.SOFTCLAYROCK1, "SOFTCLAYROCK1"),
			c(ObjectID1Access.SOFTCLAYROCK2, "SOFTCLAYROCK2"));
		expect("Clay rocks",
			c(ObjectID.CLAYROCK1, "CLAYROCK1"),
			c(ObjectID.CLAYROCK2, "CLAYROCK2"));
		expect("Blurite rocks",
			c(ObjectID.BLURITE_ROCK_1, "BLURITE_ROCK_1"),
			c(ObjectID.BLURITE_ROCK_2, "BLURITE_ROCK_2"));
		expect("Rewards Chest (Fortis Colosseum)#Wave 5", c(ObjectID1Access.COLOSSEUM_REWARD, "COLOSSEUM_REWARD"));
		expect("Rewards Chest (Fortis Colosseum)#Wave 6", c(ObjectID1Access.COLOSSEUM_REWARD, "COLOSSEUM_REWARD"));
		expect("Chest (alchemist's signet)", c(ObjectID1Access.ALCHEMIST_SIGNET_CHEST, "ALCHEMIST_SIGNET_CHEST"));
		expect("Chest (Ancient Vault)#Ice quartz",
			c(ObjectID1Access.DT2_VAULT_QUARTZ_CHEST_MULTI, "DT2_VAULT_QUARTZ_CHEST_MULTI"),
			c(ObjectID1Access.DT2_VAULT_QUARTZ_CHEST_MULTI_NOOP, "DT2_VAULT_QUARTZ_CHEST_MULTI_NOOP"),
			c(ObjectID1Access.DT2_VAULT_QUARTZ_CHEST_MULTI_OP, "DT2_VAULT_QUARTZ_CHEST_MULTI_OP"));
		expect("Zombie Pirate's Locker", c(ObjectID1Access.WILDY_PIRATE_BOAT_LOCKER, "WILDY_PIRATE_BOAT_LOCKER"));
		expect("Vine (McGrubor's Wood)", c(ObjectID.RED_WORM_VINE, "RED_WORM_VINE"));
	}

	/**
	 * Source key (lower case) -> constant names that share no word with the source but are correct.
	 * Empty today: every entry matches by name. Add an entry here, with the reason, only when a
	 * correct id is named differently from its source.
	 */
	private static final Map<String, Set<String>> NAME_ALLOW_LIST = Map.of();

	/** Words that say nothing about which object a source is. */
	private static final Set<String> FILLER = Set.of("scenery", "plant", "farming", "event", "wild",
		"full", "empty", "normal", "christmas", "house", "average");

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

	/** True when the constant's name shares a word with the source, or is allow-listed for it. */
	private static boolean nameMatches(String source, String constantName)
	{
		if (NAME_ALLOW_LIST.getOrDefault(source.toLowerCase(Locale.ROOT), Set.of()).contains(constantName))
		{
			return true;
		}
		String squashed = constantName.toLowerCase(Locale.ROOT).replace("_", "");
		for (String word : words(source))
		{
			if (squashed.contains(word))
			{
				return true;
			}
		}
		return false;
	}

	@Test
	public void everyDropObjectIdIsAGamevalConstantThatMatchesItsSourceAndCite() throws Exception
	{
		QuestGraph graph = QuestGraph.load(new com.google.gson.Gson());
		assertFalse(graph.dropObjects().isEmpty());
		List<String> problems = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		for (QuestGraph.DropObject object : graph.dropObjects())
		{
			String source = object.source();
			seen.add(source);
			List<Constant> constants = EXPECTED.get(source);
			if (constants == null)
			{
				problems.add(source + ": in quests.json but not in this test's EXPECTED list; add its gameval constants");
				continue;
			}
			Set<Integer> expectedIds = new HashSet<>();
			for (Constant constant : constants)
			{
				expectedIds.add(constant.id);
				if (!object.cite().contains(constant.name))
				{
					problems.add(source + ": the cite does not name " + constant.name);
				}
				if (!nameMatches(source, constant.name))
				{
					problems.add(source + ": " + constant.name + " (id " + constant.id
						+ ") shares no word with the source");
				}
			}
			Set<Integer> actualIds = new HashSet<>();
			for (int id : object.objectIds())
			{
				actualIds.add(id);
			}
			if (!expectedIds.equals(actualIds))
			{
				problems.add(source + ": quests.json ids " + actualIds + " differ from the gameval constants "
					+ expectedIds);
			}
		}
		for (String source : EXPECTED.keySet())
		{
			if (!seen.contains(source))
			{
				problems.add(source + ": in this test's EXPECTED list but missing from quests.json drop_objects");
			}
		}
		assertTrue("drop_objects ids that are not their source:\n" + String.join("\n", problems),
			problems.isEmpty());
	}

	/** Marlo's crate was given a fermenting vat's id; the name check must flag that kind of mistake. */
	@Test
	public void aWrongIdIsCaught()
	{
		assertEquals(24940, ObjectID.VAT_AXEMANS_FOLLY_MATURE);
		assertFalse(nameMatches("Marlo's crate", "VAT_AXEMANS_FOLLY_MATURE"));
		assertTrue(nameMatches("Clay rocks", "CLAYROCK1"));
	}
}
