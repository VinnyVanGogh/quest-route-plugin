package com.vinnyvangogh.questroute.shop;

import org.junit.Test;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Pins which quest items are treated as reusable tools (max across quests)
 * versus consumables (summed across quests), including borderline names.
 */
public class ReusableToolsTest
{
	@Test
	public void coreToolsAreRecognised()
	{
		String[] tools = {
			"Tinderbox", "Hammer", "Imcando hammer", "Knife", "Spade",
			"Saw", "Crystal saw", "Amy's saw", "Chisel",
			"Needle", "Costume needle", "Shears", "Pestle and mortar",
			"Rake", "Seed dibber", "Secateurs", "Magic secateurs",
			"Trowel", "Gardening trowel", "Watering can", "Watering can(4)",
			"Glassblowing pipe", "Fishing rod", "Fly fishing rod", "Barbarian rod",
			"Small fishing net", "Big fishing net", "Harpoon", "Lobster pot",
			"Machete", "Opal machete", "Ogre bellows", "Ogre bellows (3)",
			"Panning tray", "Specimen brush",
			"Ring mould", "Necklace mould", "Ammo mould"
		};
		for (String tool : tools)
		{
			assertTrue("expected reusable tool: " + tool, ReusableTools.isReusable(tool));
		}
	}

	@Test
	public void pickaxeAndAxeTiersAreRecognised()
	{
		String[] tiers = {
			"Pickaxe", "Bronze pickaxe", "Iron pickaxe", "Rune pickaxe",
			"Dragon pickaxe", "Dragon pickaxe (or)", "Infernal pickaxe (or)", "3rd Age pickaxe",
			"Axe", "Bronze axe", "Iron axe", "Rune axe", "Dragon axe",
			"Dragon felling axe", "Crystal felling axe", "Blessed axe", "Woodcutting axe"
		};
		for (String tier : tiers)
		{
			assertTrue("expected reusable tier tool: " + tier, ReusableTools.isReusable(tier));
		}
	}

	@Test
	public void matchingIsCaseInsensitiveAndHandlesNullOrBlank()
	{
		assertTrue(ReusableTools.isReusable("tinderbox"));
		assertTrue(ReusableTools.isReusable("  PESTLE AND MORTAR  "));
		assertFalse(ReusableTools.isReusable(null));
		assertFalse(ReusableTools.isReusable(""));
		assertFalse(ReusableTools.isReusable("   "));
	}

	@Test
	public void consumablesAndLookalikeNamesStaySummed()
	{
		String[] nonTools = {
			"Logs", "Oak logs", "Rope", "Coins", "Bones", "Bread", "Shark",
			"Prayer potion(4)", "Antipoison(4)", "Air rune", "Law rune",
			"Iron ore", "Coal", "Bucket", "Bucket of water", "Pot", "Vial",
			"Thread", "Fishing bait", "Steel nails", "Plank",
			// Mixed-use / breakable / weapon lookalikes:
			"Lockpick", "Black knife", "Steel warhammer",
			"Rune thrownaxe", "Bronze battleaxe", "Dharok's greataxe"
		};
		for (String item : nonTools)
		{
			assertFalse("expected consumable (not reusable): " + item, ReusableTools.isReusable(item));
		}
	}
}
