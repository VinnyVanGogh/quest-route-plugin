package com.vinnyvangogh.questroute;

import com.vinnyvangogh.questroute.shop.ReusableTools;
import java.util.*;
import static java.util.Collections.*;
import lombok.*;
import lombok.experimental.Accessors;
import net.runelite.api.gameval.ItemID;

/**
 * What the next quests need, against what is actually in the bank.
 *
 * <p>This is the plugin's whole reason to exist. The wiki knows what a quest
 * needs and where to buy it; the hiscores know your levels; WikiSync knows
 * your quests. None of them can see a bank. The client can, so this is the one
 * answer no external tool can give.
 */
@Getter(AccessLevel.PACKAGE)
@Accessors(fluent = true)
class QuestItems
{
	/**
	 * How much the counts in this list can be trusted.
	 *
	 */
	enum Freshness
	{
		/** A bank has been read; the counts include it. */
		LIVE,
		/**
		 * No bank read. Every count is inventory and equipment only, so
		 * "none" means "not on you".
		 */
		CARRIED_ONLY
	}

	private final List<QuestNeeds> quests = new ArrayList<>();
	private final List<Total> totals = new ArrayList<>();
	private final List<Total> allTotals = new ArrayList<>();
	private final List<Total> recommendedTotals = new ArrayList<>();
	private final List<Pickup> pickups = new ArrayList<>();
	private boolean bankSeen;
	@Getter(AccessLevel.NONE)
	private GroupStorageView storage = GroupStorageView.NONE;
	private Freshness freshness = Freshness.CARRIED_ONLY;
	private boolean graphCarriesRecommended;
	private long recommendedCoins;
	private int magicLevel = 99;
	/** Item ids this world will not sell because it is free-to-play; empty on a members world. */
	private Set<Integer> membersOnly = emptySet();
	@Getter(AccessLevel.NONE)
	private int cachedSignature;
	@Getter(AccessLevel.NONE)
	private volatile boolean signatureComputed;
	@Getter(AccessLevel.NONE)
	private volatile Map<Integer, Total> totalsById;

	/** One quest's item list, each line ticked against what is held. */
	@Getter(AccessLevel.PACKAGE)
	@Accessors(fluent = true)
	@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
	static class QuestNeeds
	{
		private final String questName;
		private final List<Line> lines = new ArrayList<>();

		/** How many required lines are satisfied. Optional ones and recommended ones do not count. */
		int have()
		{
			int count = 0;
			for (Line line : lines)
			{
				if (!line.optional() && !line.unresolved() && !line.recommended() && line.held())
				{
					count++;
				}
			}
			return count;
		}

		/**
		 * How many lines are required and countable.
		 *
		 * Unresolved lines are excluded from both halves of the ratio rather
		 * than counted as missing. They cannot be ticked -- there is nothing
		 * to tick them against -- so counting them would make "4 of 5" a
		 * number that never reaches 5 however much you buy. They are still
		 * listed and still marked; see unresolvedCount().
		 */
		int needed()
		{
			int count = 0;
			for (Line line : lines)
			{
				if (!line.optional() && !line.unresolved() && !line.recommended())
				{
					count++;
				}
			}
			return count;
		}

		/** How many lines this quest has that questpath could not identify. */
		int unresolvedCount()
		{
			int count = 0;
			for (Line line : lines)
			{
				if (!line.recommended() && line.unresolved())
				{
					count++;
				}
			}
			return count;
		}

		boolean ready()
		{
			return needed() > 0 && have() == needed();
		}
	}

	/** One item line, and whether the account holds it. */
	@Getter(AccessLevel.PACKAGE)
	@Accessors(fluent = true)
	@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
	static class Line
	{
		private final String name;
		private final int itemId;
		private final int wanted;
		private final long owned;
		private final boolean optional;
		private final boolean unresolved;
		private final List<String> sources;
		private final List<String> shopNames;
		private final List<String> dropSourceNames;
		private final String groupName;
		private final List<String> notes;
		private final boolean recommended;
		private long equivalentOwned;
		private long inGroupStorage;
		private List<String> members = emptyList();

		/** Records every tier of the category. Returns this line, for chaining. */
		Line withMembers(List<String> names)
		{
			this.members = names == null ? emptyList() : names;
			return this;
		}

		Line(String name, int itemId, int wanted, long owned, boolean optional, List<String> sources)
		{
			this(name, itemId, wanted, owned, optional, false, sources);
		}

		Line(String name, int itemId, int wanted, long owned, boolean optional, boolean unresolved,
			List<String> sources)
		{
			this(name, itemId, wanted, owned, optional, unresolved, sources, null);
		}

		/** The full shape: every line the bundle can carry, including where to walk to buy it. */
		Line(String name, int itemId, int wanted, long owned, boolean optional, boolean unresolved,
			List<String> sources, List<String> shopNames)
		{
			this(name, itemId, wanted, owned, optional, unresolved, sources, shopNames, null);
		}

		/** The full shape, including the monsters that drop it. */
		Line(String name, int itemId, int wanted, long owned, boolean optional, boolean unresolved,
			List<String> sources, List<String> shopNames, List<String> dropSourceNames)
		{
			this(name, itemId, wanted, owned, optional, unresolved, sources, shopNames,
				dropSourceNames, "");
		}

		/**
		 * The full shape plus the category this line came from, when it came
		 * from one.
		 *
		 * <p>name is then the member questpath chose, not the wiki's phrase,
		 * because a member is something the player can search for and tick
		 * against a bank. groupName keeps the phrase so the panel can still
		 * say what the choice was made out of.
		 */
		Line(String name, int itemId, int wanted, long owned, boolean optional, boolean unresolved,
			List<String> sources, List<String> shopNames, List<String> dropSourceNames,
			String groupName)
		{
			this(name, itemId, wanted, owned, optional, unresolved, sources, shopNames,
				dropSourceNames, groupName, null);
		}

		/**
		 * The full shape plus the wiki's own caveats for this line.
		 *
		 * <p>Carried rather than interpreted -- see QuestGraph.Item#notes for
		 * why, and for the iron bars that went unbought because these used to
		 * stop at the bundle boundary.
		 */
		Line(String name, int itemId, int wanted, long owned, boolean optional, boolean unresolved,
			List<String> sources, List<String> shopNames, List<String> dropSourceNames,
			String groupName, List<String> notes)
		{
			this(name, itemId, wanted, owned, optional, unresolved, sources, shopNames,
				dropSourceNames, groupName, notes, false);
		}

		/**
		 * The monsters that drop this, for an item no shop sells.
		 *
		 * <p>Bat bones are the case: nothing stocks them, so the shopping
		 * trip used to step over the item entirely and say nothing about
		 * where to get it. Matched against the bundle's drop locations.
		 */
		List<String> dropSourceNames()
		{
			return dropSourceNames == null ? emptyList() : dropSourceNames;
		}

		/**
		 * A wiki line questpath could not match to a real item.
		 *
		 * name() is then the wiki's own words, there is no id, and held() is
		 * meaningless -- nothing can be counted against a phrase. Shown
		 * anyway, marked, because the alternative is a list that is quietly
		 * short while claiming to be the list.
		 */
		/** The wiki's own parentheticals for this line, verbatim. */
		List<String> notes()
		{
			return notes == null ? emptyList() : notes;
		}

		/**
		 * The category this line came from -- "Pickaxe" -- or empty when it
		 * named an item outright. {@link #name()} is the chosen member.
		 */
		String groupName()
		{
			return groupName == null ? "" : groupName;
		}

		/** Convenience for callers that do not care about obtain sources -- mainly tests. */
		Line(String name, int wanted, long owned, boolean optional)
		{
			this(name, 0, wanted, owned, optional, null);
		}

		List<String> sources()
		{
			return sources == null ? emptyList() : sources;
		}

		List<String> shopNames()
		{
			return shopNames == null ? emptyList() : shopNames;
		}

		void setEquivalentOwned(long equivalentOwned)
		{
			this.equivalentOwned = equivalentOwned;
		}

		/** Whether the account needs to fetch from group storage to have enough. */
		boolean needsGroupStorage()
		{
			return storageNeeded(inGroupStorage, owned, equivalentOwned, required());
		}

		/**
		 * How many are needed. A line the wiki gave no count for needs one.
		 *
		 * One is the reading the line itself carries: naming an item without
		 * a number means bring it, and "bring it" is one. Showing "none" for
		 * a line like that -- as an earlier version did -- said nothing about
		 * whether you were short.
		 */
		int required()
		{
			return Math.max(1, wanted);
		}

		/** Whether the account has enough. */
		boolean held()
		{
			return owned + equivalentOwned >= required();
		}

		/** What to show on the right of the row. */
		String describe()
		{
			return (owned + equivalentOwned) + " / " + required()
				+ (needsGroupStorage() ? STORAGE_SUFFIX : "");
		}
	}

	/** Appended to a count that leans on group storage. */
	static final String STORAGE_SUFFIX = ", in group storage";

	/**
	 * Whether what is on the account (bank, bags, worn) falls short of
	 * required and storage is what makes up the difference -- the only case
	 * worth sending the player to the storage chest for.
	 */
	private static boolean storageNeeded(long inStorage, long owned, long equivalent, long required)
	{
		return inStorage > 0 && (owned - inStorage) + equivalent < required;
	}

	private QuestItems()
	{
	}

	/**
	 * Builds the list for the quests this account can actually start.
	 *
	 * Doable quests only. A shopping list for a quest whose prerequisites are
	 * unfinished is a list of things to buy and then leave in the bank for a
	 * fortnight.
	 *
	 * @param held quantities by lowercased item name, from the client's own
	 *     bank, inventory and equipment
	 */
	/** One thing to grab while you are already inside a quest. */
	@Getter(AccessLevel.PACKAGE)
	@Accessors(fluent = true)
	@AllArgsConstructor(access = AccessLevel.PACKAGE)
	static class Pickup
	{
		private final String questName;
		private final String itemName;
		private final int itemId;
		private final int alsoWantedBy;
		private final long outstanding;
		private final List<String> sources;

		List<String> sources()
		{
			return sources == null ? emptyList() : sources;
		}
	}

	static QuestItems of(QuestGraph graph, PlayerState account, Map<String, Long> held, boolean bankSeen)
	{
		return of(graph, account, held, bankSeen, emptySet(),
			emptySet());
	}

	static QuestItems of(QuestGraph graph, PlayerState account, Map<String, Long> held, boolean bankSeen,
		Set<String> upcoming)
	{
		return of(graph, account, held, bankSeen, upcoming, emptySet());
	}

	/**
	 * @param upcoming the next few quests on the route, in order, undone. The
	 *     pickup list is drawn from these -- see pickupsIn
	 * @param plan quest names on the account's saved questpath route. When it
	 *     has any, it is the scope; when it is empty the list falls back to
	 *     whatever is doable right now.
	 */
	static QuestItems of(QuestGraph graph, PlayerState account, Map<String, Long> held, boolean bankSeen,
		Set<String> upcoming, Set<String> plan)
	{
		return of(graph, account, held, bankSeen, upcoming, plan, emptyMap());
	}

	/**
	 * @param carried what is in the account's bags and worn right now, by
	 *     lowercased name -- never the bank, and never widened by a previous
	 *     session. Decides which shortfalls are gathering trips already under
	 *     way; see Total.inProgress
	 */
	static QuestItems of(QuestGraph graph, PlayerState account, Map<String, Long> held, boolean bankSeen,
		Set<String> upcoming, Set<String> plan, Map<String, Long> carried)
	{
		return of(graph, account, held, bankSeen, upcoming, plan, carried,
			Collections.<String>emptySet());
	}

	/**
	 * @param placeholders lowercased names the bank is holding an empty slot
	 *     for. Not owned -- see Total.ranOut for why they are worth knowing
	 *     about anyway
	 */
	static QuestItems of(QuestGraph graph, PlayerState account, Map<String, Long> held, boolean bankSeen,
		Set<String> upcoming, Set<String> plan, Map<String, Long> carried, Set<String> placeholders)
	{
		return of(graph, account, held, bankSeen, upcoming, plan, carried, placeholders,
			GroupStorageView.NONE);
	}

	/**
	 * @param storage group storage as this account counts it -- {@link
	 *     GroupStorageView#NONE} for anyone who is not a group ironman. Added
	 *     to what the account holds; see {@link GroupStorageView#addTo}
	 */
	static QuestItems of(QuestGraph graph, PlayerState account, Map<String, Long> held, boolean bankSeen,
		Set<String> upcoming, Set<String> plan, Map<String, Long> carried, Set<String> placeholders,
		GroupStorageView storage)
	{
		GroupStorageView view = storage == null ? GroupStorageView.NONE : storage;
		QuestItems out = build(graph, account, view.addTo(held), bankSeen,
			upcoming, plan, carried, placeholders);
		out.storage = view;
		out.tagGroupStorage();
		return out;
	}

	/** Marks every line and total with what of it is in group storage. */
	private void tagGroupStorage()
	{
		if (storage.snapshot() == null)
		{
			return;
		}
		for (QuestNeeds needs : quests)
		{
			for (Line line : needs.lines())
			{
				line.inGroupStorage = storage.count(line.name());
			}
		}
		for (List<Total> list : Arrays.asList(totals, allTotals))
		{
			for (Total total : list)
			{
				total.inGroupStorage = storage.count(total.name());
			}
		}
	}

	/**
	 * Takes every shop seen empty of an item out of that item's sources, so
	 * the route, the labels, the shop highlights and the shopkeeper call-outs
	 * all stop naming it -- they all read {@link Total#shopNames()}.
	 *
	 * @return this, for chaining
	 */
	QuestItems withShopStock(ShopStock stock, java.time.Instant now)
	{
		for (List<Total> list : Arrays.asList(totals, allTotals))
		{
			for (Total total : list)
			{
				total.applyShopStock(stock, now);
			}
		}
		return this;
	}

	/**
	 * Records which listed items are members-only on the world being played.
	 * Asked here, on the client thread, because the sidebar draws on another
	 * and cannot look items up.
	 */
	QuestItems withMembersOnly(java.util.function.IntPredicate membersOnlyHere)
	{
		Set<Integer> out = new HashSet<>();
		for (boolean recommended : new boolean[]{false, true})
		{
			for (TeleportForm form : TeleportForm.values())
			{
				for (Total total : grandExchangeTotals(recommended, form))
				{
					if (membersOnlyHere.test(total.itemId()))
					{
						out.add(total.itemId());
					}
				}
			}
		}
		membersOnly = out;
		signatureComputed = false;
		return this;
	}

	/** Group storage as these counts include it. */
	GroupStorageView groupStorage()
	{
		return storage;
	}

	/**
	 * @param held already widened by group storage
	 */
	private static QuestItems build(QuestGraph graph, PlayerState account, Map<String, Long> held,
		boolean bankSeen, Set<String> upcoming, Set<String> plan,
		Map<String, Long> carried, Set<String> placeholders)
	{
		QuestItems out = new QuestItems();
		out.bankSeen = bankSeen;
		out.freshness = bankSeen ? Freshness.LIVE : Freshness.CARRIED_ONLY;
		QuestClassifier classifier = new QuestClassifier(graph, account);

		// The plan, not what is doable today.
		//
		// Scoping to doable quests answered "what can I start right now",
		// which is the wrong question at a shop counter. You are standing in
		// front of the stock; the useful list is everything the plan will ever
		// want, so the trip happens once instead of once per quest becoming
		// available. On a real account that is 171 items rather than 113 --
		// 42 more you could have bought while you were already there.
		//
		// Falls back to doable when there is no route, because such an account
		// still deserves a list, and "everything in the game" is not one.
		Set<String> scope = new HashSet<>();
		for (String name : plan)
		{
			if (name != null)
			{
				scope.add(name.toLowerCase());
			}
		}

		for (QuestGraph.Quest quest : graph.quests())
		{
			boolean hasItems = quest.items() != null && !quest.items().isEmpty();
			boolean hasRec = quest.recommendedItems() != null && !quest.recommendedItems().isEmpty();
			if (!hasItems && !hasRec)
			{
				continue;
			}
			QuestStatus status = classifier.classify(quest);
			// A finished quest never needs shopping for, whichever scope is
			// in force.
			if (status == QuestStatus.COMPLETE)
			{
				continue;
			}
			boolean wanted = scope.isEmpty()
				? status.doable()
				: scope.contains(quest.name().toLowerCase());
			if (!wanted)
			{
				continue;
			}

			QuestNeeds needs = new QuestNeeds(quest.name());
			if (hasItems)
			{
				for (QuestGraph.Item item : quest.items())
				{
					processItem(needs, item, graph, account, held, false);
				}
			}
			if (hasRec)
			{
				for (QuestGraph.Item item : quest.recommendedItems())
				{
					processItem(needs, item, graph, account, held, true);
				}
			}
			out.quests.add(needs);
		}

		int magicLevel = account == null ? 99 : account.levelIn("magic");
		out.magicLevel = magicLevel;
		// Whether the bundle can answer "what is recommended" at all. A v12
		// graph has no recommended_items on any quest, and the toggle on
		// top of it must read as "this graph cannot say", never as "nothing
		// is recommended" -- the same distinction PanelSections draws
		// between unbuilt and empty.
		for (QuestGraph.Quest quest : graph.quests())
		{
			if (!quest.recommendedItems().isEmpty())
			{
				out.graphCarriesRecommended = true;
				break;
			}
		}
		// Recommended coins are a balance to bring, not a purchase: nobody
		// buys coins at a counter, and a "Coins x100" buy line would be the
		// list asking for something no shop and no Grand Exchange slot can
		// give. Summed here and kept out of every total below; the required
		// path's own coin lines are untouched.
		for (QuestNeeds needs : out.quests)
		{
			for (Line line : needs.lines())
			{
				if (line.recommended() && !line.optional() && !line.unresolved()
					&& isCoins(line.itemId(), line.name()))
				{
					out.recommendedCoins += line.required();
				}
			}
		}
		out.totals.addAll(totalsOf(out.quests, held, carried, placeholders, magicLevel, false));
		out.allTotals.addAll(totalsOf(out.quests, held, carried, placeholders, magicLevel, true));
		for (Total t : out.allTotals)
		{
			if (t.recommended())
			{
				out.recommendedTotals.add(t);
			}
		}
		out.pickups.addAll(pickupsIn(graph, upcoming, out.totals));
		return out;
	}

	private static List<String> memberNamesOf(List<QuestGraph.Alternative> alternatives)
	{
		List<String> names = new ArrayList<>();
		for (QuestGraph.Alternative alt : alternatives)
		{
			names.add(alt.name());
		}
		return names;
	}

	private static Total newTotal(String name, Line line, Map<String, Long> held,
		Map<String, Long> carried, Set<String> placeholders)
	{
		if (line.members().isEmpty())
		{
			return new Total(name, line.itemId(),
				held.getOrDefault(name.toLowerCase(), 0L),
				carried == null ? 0L : carried.getOrDefault(name.toLowerCase(), 0L),
				placeholders != null && placeholders.contains(name.toLowerCase()),
				line.sources(), line.shopNames(), line.dropSourceNames());
		}
		return new Total(name, line.itemId(),
			sumHeld(line.members(), held),
			sumHeld(line.members(), carried),
			placeholders != null && anyIn(line.members(), placeholders),
			line.sources(), line.shopNames(), line.dropSourceNames())
			.withMembers(line.members(), held);
	}

	private static boolean anyIn(List<String> names, Set<String> lowerCaseSet)
	{
		for (String name : names)
		{
			if (lowerCaseSet.contains(name.toLowerCase()))
			{
				return true;
			}
		}
		return false;
	}

	/** The sum of what is held of each named item, keyed by lower-case name. */
	private static long sumHeld(List<String> names, Map<String, Long> counts)
	{
		long total = 0;
		if (counts == null)
		{
			return 0;
		}
		for (String name : names)
		{
			total += counts.getOrDefault(name.toLowerCase(), 0L);
		}
		return total;
	}

	private static void processItem(QuestNeeds needs, QuestGraph.Item item, QuestGraph graph,
		PlayerState account, Map<String, Long> held, boolean recommended)
	{
		String name = item.name();
		int itemId = item.itemId();
		String groupName = "";
		long owned;
		if (item.grouped())
		{
			groupName = item.groupName();
			owned = ItemGroupChoice.heldAcross(item.alternatives(), held);
			ItemGroupChoice.Choice choice = ItemGroupChoice.choose(
				item.alternatives(), levelsFor(item.alternatives(), account),
				ItemGroupChoice.wieldOnlySkills(item.alternatives()), held);
			if (choice.any())
			{
				name = choice.best().name();
				itemId = choice.best().itemId();
			}
			Line line = new Line(name, itemId, item.quantity(), owned,
				item.optional(), item.unresolved(), item.sources(), item.shopNames(),
				item.dropSourceNames(), groupName, item.notes(), recommended);
			needs.lines.add(line.withMembers(memberNamesOf(item.alternatives())));
		}
		else
		{
			Line plannedLine = new Line(name, itemId, item.quantity(),
				held.getOrDefault(name.toLowerCase(), 0L), item.optional(), item.unresolved(),
				item.sources(), item.shopNames(), item.dropSourceNames(), "", item.notes(), recommended);
			TeleportEquivalence.Recipe recipe = TeleportEquivalence.findRecipe(plannedLine.itemId(), plannedLine.name());
			if (recipe != null)
			{
				int magicLevel = account == null ? 99 : account.levelIn("magic");
				long extraTablets = Math.max(0L, TeleportEquivalence.tabletsHeld(recipe, held) - plannedLine.owned());
				long runeCasts = (magicLevel >= recipe.magicLevel()) ? TeleportEquivalence.runesToCasts(recipe, held) : 0L;
				plannedLine.setEquivalentOwned(runeCasts + extraTablets);
			}
			needs.lines.add(plannedLine);
		}
	}

	/**
	 * The account's levels in the skills a set actually mentions.
	 *
	 * <p>Built per set rather than passing every skill, because only the
	 * skills a member states can bind, and a map of twenty-four levels for a
	 * question about Mining is noise in a stack trace.
	 *
	 * <p><b>This used to argue that every stated requirement counts, Attack
	 * included, and that was wrong.</b> The argument was that questpath cannot
	 * tell which of a pickaxe's two columns the quest needs, so counting both
	 * was the safe direction. It is not safe, it is just wrong: a pickaxe in
	 * the inventory mines exactly as well as one in the weapon slot, so the
	 * Attack column never gates using it at all. Counting it capped an account
	 * with 41 Mining and 1 Attack at an iron pickaxe when it could perfectly
	 * well use a rune one.
	 *
	 * <p>Which requirements are wield-only is now derived from the set --
	 * see {@link ItemGroupChoice#wieldOnlySkills} -- rather than assumed
	 * either way.
	 */
	private static Map<String, Integer> levelsFor(
		List<QuestGraph.Alternative> alternatives, PlayerState account)
	{
		Map<String, Integer> out = new HashMap<>();
		if (alternatives == null || account == null)
		{
			return out;
		}
		for (QuestGraph.Alternative alt : alternatives)
		{
			for (QuestGraph.Requirement req : alt.requirements())
			{
				out.putIfAbsent(req.skill(), account.levelIn(req.skill()));
			}
		}
		return out;
	}

	/**
	 * Things you can pick up during the quests you are about to do, that
	 * something later on the plan also wants.
	 *
	 * Driven by the next few quests on the route rather than by what the
	 * client calls "in progress". In progress was the obvious signal and the
	 * wrong one: Recipe for Disaster stays in progress for hundreds of hours,
	 * and an umbrella quest carries the union of its ten subquests' items --
	 * so "grab the ogre bellows while you are here" appeared permanently,
	 * while standing in Draynor, for an item in the Feldip Hills.
	 *
	 * The next few quests are what "here" actually means for a player working
	 * a route: you are about to walk through them, so an item one of them
	 * drops is genuinely on your way, and a later quest wanting it is the
	 * reason to bother.
	 *
	 * This is still not location awareness -- questpath holds no location for
	 * any item, and a quest spans a lot of ground. It is a much better proxy
	 * than a started flag that never clears.
	 */
	private static List<Pickup> pickupsIn(QuestGraph graph, Set<String> upcoming, List<Total> totals)
	{
		List<Pickup> out = new ArrayList<>();
		if (upcoming == null || upcoming.isEmpty())
		{
			return out;
		}

		Map<String, Total> wanted = new LinkedHashMap<>();
		for (Total total : totals)
		{
			if (!total.covered())
			{
				wanted.put(total.name().toLowerCase(), total);
			}
		}
		if (wanted.isEmpty())
		{
			return out;
		}

		Set<String> lowerUpcoming = new HashSet<>();
		for (String name : upcoming)
		{
			if (name != null)
			{
				lowerUpcoming.add(name.toLowerCase());
			}
		}

		// An umbrella quest carries the union of its subquests' items, and
		// Recipe for Disaster stays "in progress" for hundreds of hours. So
		// every item from every subquest looked like something to grab right
		// now, attributed to the umbrella -- "Recipe for Disaster: Ogre
		// bellows" while standing in Draynor, when the bellows are in the
		// Feldip Hills inside one specific subquest.
		//
		// Attributing to the most specific quest that lists the item does not
		// make this location-aware, and nothing here can: questpath holds no
		// location for an item. What it does is stop the name being actively
		// misleading. "Recipe for Disaster/Freeing Skrach Uglogwee: Ogre
		// bellows" says which part of a hundred-hour quest, which is enough to
		// know it is not on your way.
		Map<String, QuestGraph.Quest> mostSpecific = new LinkedHashMap<>();
		for (QuestGraph.Quest quest : graph.quests())
		{
			if (!lowerUpcoming.contains(quest.name().toLowerCase()))
			{
				continue;
			}
			for (QuestGraph.Item item : quest.items())
			{
				if (!item.obtainable() || !wanted.containsKey(item.name().toLowerCase()))
				{
					continue;
				}
				String key = item.name().toLowerCase();
				QuestGraph.Quest held = mostSpecific.get(key);
				// Longer name wins: a subquest is its umbrella's name plus a
				// slash and a part, so it is always the longer of the two and
				// always the more specific.
				if (held == null || quest.name().length() > held.name().length())
				{
					mostSpecific.put(key, quest);
				}
			}
		}

		for (QuestGraph.Quest quest : graph.quests())
		{
			if (!lowerUpcoming.contains(quest.name().toLowerCase()))
			{
				continue;
			}
			for (QuestGraph.Item item : quest.items())
			{
				if (!item.obtainable())
				{
					continue;
				}
				String key = item.name().toLowerCase();
				Total total = wanted.get(key);
				if (total == null || mostSpecific.get(key) != quest)
				{
					continue;
				}
				out.add(new Pickup(quest.name(), item.name(), item.itemId(), total.quests(),
					Math.max(0L, total.required() - total.owned()), item.sources()));
			}
		}
		return out;
	}

	/**
	 * One shopping list across every quest, rather than a list per quest.
	 *
	 * Coins wanted by two quests is one trip to the bank for the sum, not two
	 * separate lines to add up in your head. This is the view you read before
	 * setting off; the per-quest lists below are what you check when you get
	 * back.
	 *
	 * Optional lines are excluded. They are advice, not shopping, and folding
	 * them in would inflate every total with things nobody has to bring.
	 */
	private static List<Total> totalsOf(List<QuestNeeds> quests, Map<String, Long> held,
		Map<String, Long> carried, Set<String> placeholders, int magicLevel, boolean includeRecommended)
	{
		Map<String, Total> merged = new LinkedHashMap<>();

		for (QuestNeeds needs : quests)
		{
			for (Line line : needs.lines())
			{
				if (line.optional() || line.unresolved())
				{
					// An unresolved line has no item to merge on and no count
					// to tick, so it cannot join a shopping list. It stays on
					// its quest's own list, where the words at least say what
					// the wiki asked for.
					continue;
				}
				if (!includeRecommended && line.recommended())
				{
					continue;
				}
				if (line.recommended() && isCoins(line.itemId(), line.name()))
				{
					// A balance, not a buy -- see recommendedCoins().
					continue;
				}
				// An "any tier" line is satisfied by whichever member is held, so
				// its total counts every member, not only the one named.
				Total total = merged.computeIfAbsent(line.name(),
					name -> newTotal(name, line, held, carried, placeholders));
				total.add(line, needs.questName());
			}
		}

		for (Total total : merged.values())
		{
			TeleportEquivalence.Recipe recipe = TeleportEquivalence.findRecipe(total.itemId(), total.name());
			if (recipe != null)
			{
				long extraTablets = Math.max(0L, TeleportEquivalence.tabletsHeld(recipe, held) - total.owned());
				long runeCasts = (magicLevel >= recipe.magicLevel()) ? TeleportEquivalence.runesToCasts(recipe, held) : 0L;
				total.setEquivalentOwned(runeCasts + extraTablets);
			}
		}

		List<Total> out = new ArrayList<>(merged.values());
		// Three bands, in the order they are worth acting on.
		//
		// Short first, because what you are missing is the point of the list
		// and a long tail of things you already have would bury it. Then,
		// ahead of everything else short, the ones you are carrying some of
		// already: eleven oak logs with one in your bags is a woodcutting trip
		// you are standing in the middle of, and it is worth more than a
		// perfectly sorted alphabet telling you about ashes you will buy in
		// Varrock next week. Whether the item happens to start with A decides
		// nothing about whether now is the moment to get it; whether one is
		// already in your inventory decides quite a lot.
		//
		// Within that band, closest to done first -- one log outstanding beats
		// five, because finishing something is worth more than starting a
		// second thing.
		out.sort((a, b) ->
		{
			if (a.satisfied() != b.satisfied())
			{
				return a.satisfied() ? 1 : -1;
			}
			if (a.inProgress() != b.inProgress())
			{
				return a.inProgress() ? -1 : 1;
			}
			if (a.inProgress() && a.outstanding() != b.outstanding())
			{
				return Long.compare(a.outstanding(), b.outstanding());
			}
			// Then the ones the bank is keeping a slot for. An empty
			// placeholder is the game saying you had these and used them up,
			// which is a sharper prompt than an item you have never owned --
			// and at a bank it is the row most likely to be a mistake.
			if (a.ranOut() != b.ranOut())
			{
				return a.ranOut() ? -1 : 1;
			}
			return a.name().compareToIgnoreCase(b.name());
		});
		return out;
	}

	/**
	 * Joins names into readable English, naming at most {@code max} of them
	 * and counting the rest.
	 *
	 * "A", "A and B", "A, B and C", "A, B, C and 4 more". Shared by every
	 * surface that has to say what an item is for in the width of a tooltip.
	 */
	static String phrase(List<String> names, int max)
	{
		if (names == null || names.isEmpty())
		{
			return "";
		}
		int named = Math.min(names.size(), max);
		int rest = names.size() - named;
		StringBuilder out = new StringBuilder();
		for (int i = 0; i < named; i++)
		{
			if (i > 0)
			{
				out.append(i == named - 1 && rest == 0 ? " and " : ", ");
			}
			out.append(names.get(i));
		}
		if (rest > 0)
		{
			out.append(" and ").append(rest).append(" more");
		}
		return out.toString();
	}

	/** One item summed across every doable quest that needs it. */
	@Getter(AccessLevel.PACKAGE)
	@Accessors(fluent = true)
	static class Total
	{
		private final String name;
		private final int itemId;
		private final long owned;
		private final long carried;
		@Getter(AccessLevel.NONE)
		private final boolean placeholder;
		private final List<String> sources;
		private List<String> shopNames;
		/** Shops kept as sources whose stock of this item is unconfirmed -- see {@link ShopStock.State#MAY_BE_OUT}. */
		@Getter(AccessLevel.NONE)
		private Set<String> mayBeOutShops = emptySet();
		private final List<String> dropSourceNames;
		private final List<String> questNames = new ArrayList<>();
		/** Quests that list this item as only obtainable once started. */
		@Getter(AccessLevel.NONE)
		private final Set<String> questOnlyQuests = new java.util.LinkedHashSet<>();
		/** Some quest lists the item without that restriction. */
		@Getter(AccessLevel.NONE)
		private boolean unrestricted;
		@Getter(AccessLevel.NONE)
		private int wanted;
		private int quests;
		@Getter(AccessLevel.NONE)
		private boolean anyUnstated;
		private boolean recommended = true;
		private long equivalentOwned;
		private long inGroupStorage;
		private final List<String> notes = new ArrayList<>();
		private final Map<String, Long> memberCounts = new LinkedHashMap<>();

		Total(String name, int itemId, long owned, long carried, boolean placeholder,
			List<String> sources)
		{
			this(name, itemId, owned, carried, placeholder, sources, null);
		}

		/** The full shape: every field a Total can carry, including where to walk to buy it. */
		Total(String name, int itemId, long owned, long carried, boolean placeholder,
			List<String> sources, List<String> shopNames)
		{
			this(name, itemId, owned, carried, placeholder, sources, shopNames, null);
		}

		/**
		 * Records every tier of an "any tier" requirement and how many of each
		 * the account holds, in the wiki's order. Returns this, for chaining.
		 */
		Total withMembers(List<String> names, Map<String, Long> held)
		{
			for (String member : names)
			{
				memberCounts.put(member, held == null ? 0L : held.getOrDefault(member.toLowerCase(), 0L));
			}
			return this;
		}

		/**
		 * One tooltip line listing every tier and what is held of each, or null
		 * for a single named item. Tiers held are marked; the rest are listed
		 * bare so the player sees the whole set, not only the one named.
		 */
		String tiersNote()
		{
			if (memberCounts.size() < 2)
			{
				return null;
			}
			List<String> parts = new ArrayList<>();
			for (Map.Entry<String, Long> e : memberCounts.entrySet())
			{
				parts.add(e.getValue() > 0 ? e.getKey() + " (" + e.getValue() + ")" : e.getKey());
			}
			return "Any of: " + String.join(", ", parts);
		}

		/** The full shape, including the monsters that drop it. */
		Total(String name, int itemId, long owned, long carried, boolean placeholder,
			List<String> sources, List<String> shopNames, List<String> dropSourceNames)
		{
			this.name = name;
			this.itemId = itemId;
			this.owned = owned;
			this.carried = carried;
			this.placeholder = placeholder;
			this.sources = sources;
			this.shopNames = shopNames;
			this.dropSourceNames = dropSourceNames;
		}

		/**
		 * The monsters that drop this -- see {@link Line#dropSourceNames()}.
		 * Empty for anything a shop sells, and for anything the bundle could
		 * not place a dropper for.
		 */
		List<String> dropSourceNames()
		{
			return dropSourceNames == null ? emptyList() : dropSourceNames;
		}

		/** Convenience for callers with no placeholder to report -- mainly tests. */
		Total(String name, int itemId, long owned, long carried, List<String> sources)
		{
			this(name, itemId, owned, carried, false, sources);
		}

		/** Convenience for callers with no separate carried count -- mainly tests. */
		Total(String name, int itemId, long owned, List<String> sources)
		{
			this(name, itemId, owned, 0L, sources);
		}

		/** Convenience for callers that do not care about obtain sources -- mainly tests. */
		Total(String name, long owned)
		{
			this(name, 0, owned, null);
		}

		List<String> sources()
		{
			return sources == null ? emptyList() : sources;
		}

		/**
		 * The shops -- see {@link Line#shopNames()} -- that sell this. Every
		 * Line folded into a Total shares one item name and therefore one shop
		 * list; this is simply the first one seen.
		 */
		List<String> shopNames()
		{
			return shopNames == null ? emptyList() : shopNames;
		}

		/** Whether this item's stock at the named shop was last seen empty, long enough ago to have restocked. */
		boolean mayBeOutAt(String shopName)
		{
			return shopName != null && mayBeOutShops.contains(shopName);
		}

		/**
		 * Drops every shop whose shelf for this item was seen empty, and
		 * remembers which kept shops are unconfirmed. Replaces the list
		 * rather than editing it: the bundled list is shared with the graph.
		 */
		void applyShopStock(ShopStock stock, java.time.Instant now)
		{
			List<String> kept = new ArrayList<>();
			Set<String> unsure = new HashSet<>();
			for (String shop : shopNames())
			{
				ShopStock.State state = stock.state(shop, name, now);
				if (state == ShopStock.State.EMPTY)
				{
					continue;
				}
				if (state == ShopStock.State.MAY_BE_OUT)
				{
					unsure.add(shop);
				}
				kept.add(shop);
			}
			shopNames = kept;
			mayBeOutShops = unsure;
		}

		/**
		 * Folds one quest's line into the total.
		 *
		 * Stated counts add up; unstated ones do not. That asymmetry is the
		 * whole point: the wiki states a number for what a quest consumes
		 * ("25 bones", "10 bananas", "60 coins") and omits it for what a quest
		 * merely requires you to have ("a spade", "a ghostspeak amulet", "a
		 * pestle and mortar"). Adding one per quest for the second kind
		 * produced "Ghostspeak amulet x3" -- three quests want one, and one is
		 * all anybody needs.
		 *
		 * It is a heuristic on the wiki's own habit, not a fact about the
		 * game, and it will be wrong for a consumable nobody counted.
		 */
		/** Convenience for callers with no quest to attribute -- mainly tests. */
		void add(Line line)
		{
			add(line, null);
		}

		/**
		 * A detached duplicate, so a caller can merge into it without
		 * touching the list every other surface is reading -- see {@link
		 * TeleportEquivalence#decompose} for the frame-by-frame climb that
		 * made this necessary.
		 */
		Total copy()
		{
			Total out = new Total(name, itemId, owned, carried, placeholder, sources, shopNames,
				dropSourceNames);
			out.mayBeOutShops = mayBeOutShops;
			out.wanted = wanted;
			out.quests = quests;
			out.anyUnstated = anyUnstated;
			out.recommended = recommended;
			out.equivalentOwned = equivalentOwned;
			out.inGroupStorage = inGroupStorage;
			out.questNames.addAll(questNames);
			out.questOnlyQuests.addAll(questOnlyQuests);
			out.unrestricted = unrestricted;
			out.notes.addAll(notes);
			out.memberCounts.putAll(memberCounts);
			return out;
		}

		/**
		 * Folds another total for the same item into this one: counts add,
		 * quests and caveats are appended without repeats, and the row is
		 * only recommended if both were.
		 */
		void absorb(Total other)
		{
			foldCount(other.wanted, other.anyUnstated, other.required());
			quests += other.quests;
			recommended &= other.recommended;
			questOnlyQuests.addAll(other.questOnlyQuests);
			unrestricted |= other.unrestricted;
			for (String q : other.questNames)
			{
				if (!questNames.contains(q))
				{
					questNames.add(q);
				}
			}
			for (String note : other.notes)
			{
				if (!notes.contains(note))
				{
					notes.add(note);
				}
			}
		}

		/** True when a note says the item cannot be had until the quest is started. */
		static boolean questOnlyNotes(List<String> notes)
		{
			if (notes == null)
			{
				return false;
			}
			for (String note : notes)
			{
				if (note != null && note.toLowerCase(Locale.ROOT).contains("only obtainable after starting"))
				{
					return true;
				}
			}
			return false;
		}

		/**
		 * False while every quest that wants this item can only supply it
		 * once started and none of those quests is in progress; true for an
		 * item any quest lets you have beforehand.
		 */
		boolean obtainableNow(Set<String> inProgress)
		{
			if (unrestricted || questOnlyQuests.isEmpty() || inProgress == null)
			{
				return true;
			}
			for (String quest : questOnlyQuests)
			{
				for (String started : inProgress)
				{
					if (started.equalsIgnoreCase(quest))
					{
						return true;
					}
				}
			}
			return false;
		}

		void add(Line line, String questName)
		{
			if (!line.recommended())
			{
				this.recommended = false;
			}
			quests++;
			if (questName != null && !questName.isEmpty())
			{
				questNames.add(questName);
			}
			if (questOnlyNotes(line.notes()) && questName != null && !questName.isEmpty())
			{
				questOnlyQuests.add(questName);
			}
			else
			{
				unrestricted = true;
			}
			// Merged across quests, de-duplicated, order preserved. Two quests
			// wanting the same item can carry different caveats and only one
			// may be the one that changes what you buy -- so they accumulate
			// rather than the first winning.
			for (String note : line.notes())
			{
				if (note != null && !note.isEmpty() && !notes.contains(note))
				{
					notes.add(note);
				}
			}
			foldCount(Math.max(0, line.wanted()), line.wanted() <= 0, line.required());
		}

		private void foldCount(int addedWanted, boolean addedUnstated, int addedRequired)
		{
			if (ReusableTools.isReusable(name))
			{
				wanted = Math.max(wanted, addedRequired);
			}
			else
			{
				wanted += addedWanted;
				anyUnstated |= addedUnstated;
			}
		}

		void setEquivalentOwned(long equivalentOwned)
		{
			this.equivalentOwned = equivalentOwned;
		}

		boolean inProgress()
		{
			return carried > 0 && !satisfied();
		}

		boolean ranOut()
		{
			return placeholder && (owned + equivalentOwned) <= 0;
		}

		long outstanding()
		{
			return Math.max(0L, required() - (owned + equivalentOwned));
		}

		boolean covered()
		{
			return satisfied();
		}

		String questSummary()
		{
			return phrase(questNames, 3);
		}

		int required()
		{
			return wanted + (anyUnstated ? 1 : 0);
		}

		boolean satisfied()
		{
			return (owned + equivalentOwned) >= required();
		}

		String describe()
		{
			return (owned + equivalentOwned) + " / " + required()
				+ (needsGroupStorage() ? STORAGE_SUFFIX : "");
		}

		boolean needsGroupStorage()
		{
			return storageNeeded(inGroupStorage, owned, equivalentOwned, required());
		}

		boolean sharedAcrossQuests()
		{
			return quests > 1;
		}
	}

	/** Every needed item, summed across every doable quest (required items only). */
	List<Total> totals()
	{
		return totals;
	}

	List<Total> totals(boolean includeRecommended)
	{
		return includeRecommended ? allTotals : totals;
	}

	List<Total> grandExchangeTotals(boolean includeRecommended, TeleportForm form)
	{
		List<Total> base = totals(includeRecommended);
		if (!includeRecommended || form != TeleportForm.RUNES)
		{
			return base;
		}
		return TeleportEquivalence.decompose(base, true, magicLevel);
	}

	/** Whether an item row is coins -- by id when the bundle has one, by name when it does not. */
	static boolean isCoins(int itemId, String name)
	{
		return itemId == ItemID.COINS || (name != null && name.trim().equalsIgnoreCase("coins"));
	}

	Map<Integer, Total> totalsById()
	{
		Map<Integer, Total> cached = totalsById;
		if (cached != null)
		{
			return cached;
		}
		Map<Integer, Total> built = new HashMap<>();
		for (Total total : totals)
		{
			if (total.itemId() > 0)
			{
				built.putIfAbsent(total.itemId(), total);
			}
		}
		Map<Integer, Total> out = Collections.unmodifiableMap(built);
		totalsById = out;
		return out;
	}

	/**
	 * A cheap identity for what is rendered, so an unchanged list is not
	 * rebuilt. Cached once per snapshot so overlay frame loops pay O(1).
	 */
	int signature()
	{
		if (signatureComputed)
		{
			return cachedSignature;
		}
		int hash = (bankSeen ? 1 : 0) * 31 + pickups.size();
		hash = hash * 31 + membersOnly.hashCode();
		hash = hash * 31 + storage.state().ordinal();
		hash = hash * 31 + (storage.snapshot() == null ? 0 : Long.hashCode(storage.snapshot().seenAtMillis()));
		for (QuestNeeds needs : quests)
		{
			hash = hash * 31 + needs.questName().hashCode();
			for (Line line : needs.lines())
			{
				hash = hash * 31 + line.name().hashCode();
				hash = hash * 31 + Long.hashCode(line.owned());
				hash = hash * 31 + Long.hashCode(line.equivalentOwned());
				hash = hash * 31 + (line.recommended() ? 1 : 0);
			}
		}
		cachedSignature = hash;
		signatureComputed = true;
		return hash;
	}

	boolean isEmpty()
	{
		return quests.isEmpty();
	}
}
