package com.vinnyvangogh.questroute;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.WidgetItem;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.overlay.WidgetItemOverlay;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;

/**
 * Marks, in a shop's own item grid, exactly the stock the account's doable
 * quests still need.
 *
 * <p>This is the highest-value surface the plugin draws. Every other overlay
 * answers a question the player has to go looking for; this one answers it
 * while they are already standing at the one screen where the answer is
 * actionable. The alternative is reading a shopping list off a separate
 * panel and cross-checking it against forty shop slots by eye -- exactly the
 * bank-vs-inventory kind of bookkeeping this plugin exists to remove.
 *
 * <p>Matching is by item id only, never by name. questpath's own catalogue
 * already resolved "Bucket" the quest item to a specific id and not the
 * Meiyerditch one or the animation-only one; redoing that guess here by
 * string-comparing shop slot names would undo the one thing the id exists to
 * settle.
 */
class ShopItemOverlay extends WidgetItemOverlay
{
	private final QuestRoutePlugin plugin;
	private final QuestRouteConfig config;

	/**
	 * Unused, kept only so this constructor's shape matches what the plugin
	 * wires it up with. This overlay draws an outline and a digit, never a
	 * sprite of its own -- the item art in the slot is the shop's, already
	 * on screen -- so it has no call for the item image cache ItemManager
	 * would otherwise supply.
	 */
	private final ItemManager itemManager;

	/** Read only for the mouse position, to answer "is the pointer on this slot". */
	private final Client client;
	private final TooltipManager tooltips;

	ShopItemOverlay(QuestRoutePlugin plugin, QuestRouteConfig config, ItemManager itemManager,
		Client client, TooltipManager tooltips)
	{
		this.plugin = plugin;
		this.config = config;
		this.itemManager = itemManager;
		this.client = client;
		this.tooltips = tooltips;
		// SHOPMAIN, not the deprecated widgets.InterfaceID.SHOP -- same id
		// (300), current constant. SHOPSIDE (301) is the inventory beside the
		// shop, which the player can already read.
		showOnInterfaces(InterfaceID.SHOPMAIN);
	}

	/**
	 * Draws over one shop slot.
	 *
	 * Nothing here may throw: this runs inside RuneLite's render loop, once
	 * per slot every frame, and an uncaught exception here does not fail one
	 * frame quietly, it can take the overlay down for the rest of the
	 * session. Every early return below is a deliberate "draw nothing", not
	 * a shortcut around a case that was not considered.
	 */
	@Override
	public void renderItemOverlay(Graphics2D g, int itemId, WidgetItem widgetItem)
	{
		try
		{
			paint(g, itemId, widgetItem);
		}
		catch (RuntimeException e)
		{
			// Whatever went wrong, the safe answer is to draw nothing this
			// frame. The next frame gets a fresh attempt.
		}
	}

	private void paint(Graphics2D g, int itemId, WidgetItem widgetItem)
	{
		if (config == null || !config.shopHighlight())
		{
			return;
		}

		OverlaySnapshot snapshot = plugin.overlaySnapshot();
		if (snapshot == null)
		{
			// Logged out, or nothing read yet. Nothing to check the shop
			// against, so nothing is marked -- not the same claim as "you
			// need none of this".
			return;
		}

		QuestItems items = snapshot.items();
		if (items == null)
		{
			// No bundle loaded, or no container seen this session. Same
			// reasoning: silence here, not a false "nothing needed".
			return;
		}

		QuestItems.Total total = items.totalsById().get(itemId);
		if (total == null || total.covered())
		{
			// Either this slot is not on the list at all, or it is and the
			// account already has enough of it. A shop full of outlines for
			// things already owned is noise, not help.
			return;
		}

		Rectangle bounds = widgetItem.getCanvasBounds();
		if (bounds == null || bounds.isEmpty())
		{
			return;
		}

		// bankSeen() false means every owned() count on the snapshot is
		// inventory and equipment only -- the bank has not been opened this
		// session, so an item sitting in the bank reads as "needed" here
		// when it may not be. Still worth marking (silently dropping the
		// slot would be the "we don't know" -> "there is nothing" failure
		// this project explicitly forbids), but MUTED rather than WARN so
		// the outline itself carries the caveat: a visibly weaker claim
		// instead of a confident one that might be wrong.
		boolean carriedOnly = items.freshness() == QuestItems.Freshness.CARRIED_ONLY;
		Color outline = carriedOnly ? OverlayTheme.MUTED : config.shopHighlightColour();
		Color countColour = carriedOnly ? OverlayTheme.MUTED : OverlayTheme.GOOD;
		BankNeedsOverlay.paintSlot(g, client, tooltips, bounds, total, outline,
			config.shopHighlightCounts(), countColour);
	}
}
