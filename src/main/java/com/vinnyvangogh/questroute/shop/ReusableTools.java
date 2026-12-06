package com.vinnyvangogh.questroute.shop;

import java.util.Locale;
import java.util.Set;

/**
 * Single source of truth for quest items that are reusable tools rather than
 * consumables.
 *
 * <p>Across a multi-quest plan, a consumable's per-quest needs sum ("5 logs"
 * across five quests means bring 5 logs). A reusable tool's need across quests
 * is the maximum of any single quest's need ("1 tinderbox" across twelve quests
 * means bring 1 tinderbox, and two quests asking for 2 and 3 hammers mean 3).
 *
 * <p>Borderline and mixed-use items are decided explicitly by item name:
 * <ul>
 * <li><b>Included:</b> standard non-consumed skilling and quest tools
 *     (Tinderbox, Hammer, Knife, Spade, Saw, Chisel, Needle, Shears, Pestle
 *     and mortar, Rake, Seed dibber, Secateurs, Trowel/Gardening trowel,
 *     Watering can, Glassblowing pipe, fishing rods/nets/harpoon/lobster pot,
 *     Machete, Ogre bellows, Panning tray, Specimen brush, crafting moulds,
 *     and any mining Pickaxe or woodcutting Axe tier). When a single quest
 *     consumes several copies of one of these (for example In Aid of the
 *     Myreque asking for 4 Tinderboxes or 10 Bronze axes), taking the max
 *     keeps that quest's full requirement without adding extra copies on top
 *     for every other quest that only uses one as a tool.</li>
 * <li><b>Excluded (stay summed):</b> consumables and items that break or are
 *     handed in across quests -- logs, ropes, food, potions, runes, ores,
 *     coins, containers (buckets, pots, vials), Lockpick (breaks in Desert
 *     Treasure I), throwing knives (Black knife), warhammers, battleaxes,
 *     greataxes, thrownaxes, thread, and fishing bait.</li>
 * </ul>
 */
public final class ReusableTools
{
	private static final Set<String> EXACT = Set.of(
		"tinderbox", "hammer", "imcando hammer", "knife", "spade",
		"saw", "crystal saw", "amy's saw", "chisel",
		"needle", "costume needle", "shears", "pestle and mortar",
		"rake", "seed dibber", "secateurs", "magic secateurs",
		"trowel", "gardening trowel", "watering can", "glassblowing pipe",
		"fishing rod", "fly fishing rod", "oily fishing rod", "barbarian rod",
		"small fishing net", "big fishing net", "harpoon", "lobster pot",
		"machete", "ogre bellows", "panning tray", "specimen brush",
		"pickaxe", "axe"
	);

	private static final String[] SUFFIXES = {
		" pickaxe", " axe", " mould", " machete"
	};

	private ReusableTools()
	{
	}

	/** Whether this item is a reusable tool whose cross-quest requirement is max rather than sum. */
	public static boolean isReusable(String name)
	{
		if (name == null)
		{
			return false;
		}
		String n = name.trim().toLowerCase(Locale.ROOT);
		if (EXACT.contains(n) || n.startsWith("watering can(") || n.startsWith("ogre bellows"))
		{
			return true;
		}
		String base = n.endsWith(" (or)") ? n.substring(0, n.length() - 5) : n;
		for (String suffix : SUFFIXES)
		{
			if (base.endsWith(suffix))
			{
				return true;
			}
		}
		return false;
	}
}
