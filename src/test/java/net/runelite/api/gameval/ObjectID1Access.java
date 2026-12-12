package net.runelite.api.gameval;

/**
 * Test-only bridge. RuneLite's {@code net.runelite.api.gameval.ObjectID1} (the ids from 32000 up) is
 * package-private, so {@code DropObjectIdsTest} cannot name its constants. This class sits in the same
 * package and re-exports, by direct reference, only the constants that test cites. Compile-time
 * constants: if RuneLite renames or removes one, this file stops compiling. No reflection.
 */
public final class ObjectID1Access
{
	public static final int MYQ6_SUGADINTI_HIDEOUT_BLISTERWOOD_CRATE = ObjectID1.MYQ6_SUGADINTI_HIDEOUT_BLISTERWOOD_CRATE;
	public static final int LOTG_ARMOUR_CRATE = ObjectID1.LOTG_ARMOUR_CRATE;
	public static final int SNAPEGRASS_FULLYGROWN = ObjectID1.SNAPEGRASS_FULLYGROWN;
	public static final int BLISTERWOOD_TREE = ObjectID1.BLISTERWOOD_TREE;
	public static final int DEADTREE3_SNOWY = ObjectID1.DEADTREE3_SNOWY;
	public static final int XMAS24_OAKTREE01_SNOW01 = ObjectID1.XMAS24_OAKTREE01_SNOW01;
	public static final int PRIF_MAPLETREE = ObjectID1.PRIF_MAPLETREE;
	public static final int MAPLETREE_UPDATE = ObjectID1.MAPLETREE_UPDATE;
	public static final int TREE_OAK_DEFAULT01 = ObjectID1.TREE_OAK_DEFAULT01;
	public static final int AVIUM_OAK_1 = ObjectID1.AVIUM_OAK_1;
	public static final int CAMDOZAALROCK1 = ObjectID1.CAMDOZAALROCK1;
	public static final int CAMDOZAALROCK2 = ObjectID1.CAMDOZAALROCK2;
	public static final int PRIF_MINE_SOFTCLAYROCK1 = ObjectID1.PRIF_MINE_SOFTCLAYROCK1;
	public static final int SOFTCLAYROCK1 = ObjectID1.SOFTCLAYROCK1;
	public static final int SOFTCLAYROCK2 = ObjectID1.SOFTCLAYROCK2;
	public static final int COLOSSEUM_REWARD = ObjectID1.COLOSSEUM_REWARD;
	public static final int ALCHEMIST_SIGNET_CHEST = ObjectID1.ALCHEMIST_SIGNET_CHEST;
	public static final int DT2_VAULT_QUARTZ_CHEST_MULTI = ObjectID1.DT2_VAULT_QUARTZ_CHEST_MULTI;
	public static final int DT2_VAULT_QUARTZ_CHEST_MULTI_NOOP = ObjectID1.DT2_VAULT_QUARTZ_CHEST_MULTI_NOOP;
	public static final int DT2_VAULT_QUARTZ_CHEST_MULTI_OP = ObjectID1.DT2_VAULT_QUARTZ_CHEST_MULTI_OP;
	public static final int WILDY_PIRATE_BOAT_LOCKER = ObjectID1.WILDY_PIRATE_BOAT_LOCKER;

	private ObjectID1Access()
	{
	}
}
