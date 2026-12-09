package com.vinnyvangogh.questroute;

import lombok.EqualsAndHashCode;
import net.runelite.api.coords.WorldPoint;

/**
 * One kind of ground item on one tile, by who owns it: the identity "said once
 * per spawn" is counted by. Ownership is recorded when ItemSpawned arrives so
 * the lootable check is a field read.
 */
@EqualsAndHashCode
final class FloorSpawn
{
	final WorldPoint at;
	final int itemId;
	/** A {@code TileItem.OWNERSHIP_*} value. */
	final int ownership;

	FloorSpawn(WorldPoint at, int itemId, int ownership)
	{
		this.at = at;
		this.itemId = itemId;
		this.ownership = ownership;
	}
}
