package com.vinnyvangogh.questroute.shop;

import lombok.Getter;
import lombok.experimental.Accessors;

/** One item one quest asks one member for. */
@Getter
@Accessors(fluent = true)
public final class ItemNeed
{
	private final String quest;
	private final String item;
	private final int itemId;
	private final long count;
	private final boolean quantityStated;
	private final boolean obtainable;

	public ItemNeed(String quest, String item, int itemId, long count, boolean quantityStated, boolean obtainable)
	{
		this.quest = quest == null ? "" : quest;
		this.item = item == null ? "" : item;
		this.itemId = itemId;
		this.count = Math.max(0, count);
		this.quantityStated = quantityStated;
		this.obtainable = obtainable;
	}

	/** The join key: lower-cased name, the same key member holdings use. */
	String key()
	{
		return item.toLowerCase();
	}
}
