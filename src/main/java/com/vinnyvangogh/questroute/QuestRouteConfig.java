package com.vinnyvangogh.questroute;

import java.awt.Color;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;

/**
 * Settings for the questpath plugin.
 *
 * <p>The group name is {@code questroute} and must never be renamed without a
 * migration once published: renaming a config group silently resets
 * everyone's saved settings. It was {@code questpath} before the first Hub
 * submission -- that name belongs to another author's live plugin -- and
 * {@link ConfigGroupMigration} carries a pre-rename profile over once.
 */
@ConfigGroup(QuestRouteConfig.GROUP)
public interface QuestRouteConfig extends Config
{
	String GROUP = "questroute";

	String LAST_SEEN_VERSION = "lastSeenVersion";
	String LAST_SEEN_BUILD = "lastSeenBuild";

	/**
	 * The group this plugin used before it was renamed to Quest Route.
	 * Read once, by {@link ConfigGroupMigration}, and never written.
	 */
	String LEGACY_GROUP = "questpath";

	@ConfigSection(
		name = "In-game overlays",
		description = "Which Quest Route panels to draw over the game, and how.",
		position = 1,
		closedByDefault = true
	)
	String overlaySection = "overlays";

	@ConfigSection(
		name = "Shops",
		description = "Mark the things you need while a shop is open",
		position = 2,
		closedByDefault = true
	)
	String shopSection = "shops";

	@ConfigSection(
		name = "Ground items",
		description = "Mark things you need that are lying on the floor",
		position = 3,
		closedByDefault = true
	)
	String groundSection = "ground";

	@ConfigSection(
		name = "Drop sources",
		description = "Outline NPCs and objects dropping route items.",
		position = 3,
		closedByDefault = true
	)
	String dropSection = "dropSources";

	@ConfigSection(
		name = "Bank",
		description = "Mark what your plan needs while the bank is open",
		position = 4,
		closedByDefault = true
	)
	String bankSection = "bank";

	@ConfigSection(
		name = "Chat",
		description = "What Quest Route says in the game chat",
		position = 4,
		closedByDefault = true
	)
	String chatSection = "chat";

	@ConfigSection(
		name = "Experience lamps",
		description = "Mark up the skill-choice interface when you rub a lamp",
		position = 5,
		closedByDefault = true
	)
	String lampSection = "lamps";

	@ConfigSection(
		name = "Quests tab",
		description = "Quests, achievement diaries, or both.",
		position = 5,
		closedByDefault = false
	)
	String questTabSection = "questTab";

	@ConfigSection(
		name = "Group (party)",
		description = "Plan quests with your RuneLite party.",
		position = 7,
		closedByDefault = true
	)
	String groupSection = "group";

	@ConfigSection(
		name = "Voice",
		description = "Spoken reminders for nearby shops and floor items (bundled locally).",
		position = 8,
		closedByDefault = true
	)
	String voiceSection = "voice";

	@ConfigItem(
		keyName = "voiceEnabled",
		name = "Voice",
		description = "Speak Quest Route reminders out loud.",
		section = voiceSection,
		position = 1
	)
	default boolean voiceEnabled()
	{
		return true;
	}

	@Range(min = 0, max = 100)
	@ConfigItem(
		keyName = "voiceVolume",
		name = "Volume",
		description = "Voice volume, 0 to 100.",
		section = voiceSection,
		position = 2
	)
	default int voiceVolume()
	{
		return 70;
	}

	@ConfigItem(
		keyName = "voiceShops",
		name = "Say what to buy near a shop",
		description = "Speak still-needed items when approaching a shop that sells them.",
		section = voiceSection,
		position = 3
	)
	default boolean voiceShops()
	{
		return true;
	}

	@ConfigItem(
		keyName = "voiceFloorItems",
		name = "Say needed items on the floor",
		description = "Speak when a needed item is lying within floor-item range.",
		section = voiceSection,
		position = 4
	)
	default boolean voiceFloorItems()
	{
		return true;
	}

	@ConfigItem(
		keyName = "partyShare",
		name = "Share with my party",
		description = "Share quests, levels, rules, route and quest items over RuneLite's party service.",
		section = groupSection,
		position = 1
	)
	default boolean partyShare()
	{
		return false;
	}

	@ConfigItem(
		keyName = "groupShopAlert",
		name = "Group needs in shop alerts",
		description = "Include party shortfalls in near-shop chat call-outs.",
		section = groupSection,
		position = 2
	)
	default boolean groupShopAlert()
	{
		return false;
	}

	@ConfigItem(
		keyName = "questJournalFilter",
		name = "Quests tab shows",
		description = "Show quests, achievement diaries, or both on the Quests tab and route overlay.",
		section = questTabSection,
		position = 1
	)
	default QuestJournalFilter questJournalFilter()
	{
		return QuestJournalFilter.QUESTS;
	}

	@ConfigItem(
		keyName = "overlayDisplayMode",
		name = "Show",
		description = "Draw item icons, text, or both on overlays.",
		section = overlaySection,
		position = 1
	)
	default OverlayDisplayMode overlayDisplayMode()
	{
		return OverlayDisplayMode.TEXT_AND_ICONS;
	}

	@ConfigItem(
		keyName = "overlayWidth",
		name = "Width",
		description = "Shared width for overlay panels.",
		section = overlaySection,
		position = 2
	)
	default OverlayWidth overlayWidth()
	{
		return OverlayWidth.REGULAR;
	}

	@ConfigItem(
		keyName = "overlayListLength",
		name = "Length",
		description = "How much of each capped overlay list to show.",
		section = overlaySection,
		position = 3
	)
	default OverlayListLength overlayListLength()
	{
		return OverlayListLength.NORMAL;
	}

	@ConfigItem(
		keyName = "overlayCompactText",
		name = "Smaller text",
		description = "Use the game's small font in overlays.",
		section = overlaySection,
		position = 4
	)
	default boolean overlayCompactText()
	{
		return false;
	}

	@ConfigItem(
		keyName = "overlayShowOverflow",
		name = "Say when a list is cut short",
		description = "Show the \"+ N more\" line at the end of capped overlay lists.",
		section = overlaySection,
		position = 5
	)
	default boolean overlayShowOverflow()
	{
		return true;
	}

	@ConfigItem(
		keyName = "overlayNextQuest",
		name = "Next on your route",
		description = "Show the next quests on your route and progress.",
		section = overlaySection,
		position = 10
	)
	default boolean overlayNextQuest()
	{
		return false;
	}

	@ConfigItem(
		keyName = "overlayNextQuestWidth",
		name = "- width",
		description = "Width for the route overlay.",
		section = overlaySection,
		position = 11
	)
	default PanelWidth overlayNextQuestWidth()
	{
		return PanelWidth.MATCH_SHARED;
	}

	@ConfigItem(
		keyName = "overlayNextQuestLength",
		name = "- length",
		description = "How much of the route preview to list.",
		section = overlaySection,
		position = 13
	)
	default PanelListLength overlayNextQuestLength()
	{
		return PanelListLength.MATCH_SHARED;
	}

	@ConfigItem(
		keyName = "overlayNextQuestItems",
		name = "- list its items",
		description = "List the next quest's items, ticked against what you hold.",
		section = overlaySection,
		position = 12
	)
	default boolean overlayNextQuestItems()
	{
		return false;
	}

	@ConfigItem(
		keyName = "overlayPickups",
		name = "Get while you're here",
		description = "Items to pick up during upcoming quests that later quests also need.",
		section = overlaySection,
		position = 20
	)
	default boolean overlayPickups()
	{
		return false;
	}

	@ConfigItem(
		keyName = "overlayPickupsWidth",
		name = "- width",
		description = "Width for the pickups panel alone.",
		section = overlaySection,
		position = 21
	)
	default PanelWidth overlayPickupsWidth()
	{
		return PanelWidth.MATCH_SHARED;
	}

	@ConfigItem(
		keyName = "overlayPickupsLength",
		name = "- length",
		description = "How many pickups to list.",
		section = overlaySection,
		position = 22
	)
	default PanelListLength overlayPickupsLength()
	{
		return PanelListLength.MATCH_SHARED;
	}

	@Range(min = 1, max = 12)
	@ConfigItem(
		keyName = "pickupsLookahead",
		name = "- how far ahead",
		description = "How many upcoming route quests count as nearby.",
		section = overlaySection,
		position = 23
	)
	default int pickupsLookahead()
	{
		return 4;
	}

	@ConfigItem(
		keyName = "overlayItems",
		name = "Everything you need",
		description = "Items your doable quests need, ticked against what you hold.",
		section = overlaySection,
		position = 30
	)
	default boolean overlayItems()
	{
		return false;
	}

	@ConfigItem(
		keyName = "overlayItemsWidth",
		name = "- width",
		description = "Width for the shopping list panel.",
		section = overlaySection,
		position = 31
	)
	default PanelWidth overlayItemsWidth()
	{
		return PanelWidth.MATCH_SHARED;
	}

	@ConfigItem(
		keyName = "overlayItemsLength",
		name = "- length",
		description = "How much of the shopping list to show.",
		section = overlaySection,
		position = 33
	)
	default PanelListLength overlayItemsLength()
	{
		return PanelListLength.MATCH_SHARED;
	}

	@ConfigItem(
		keyName = "overlayItemsHideHeld",
		name = "- hide what you have",
		description = "Hide the already-held section, showing only shortfalls.",
		section = overlaySection,
		position = 32
	)
	default boolean overlayItemsHideHeld()
	{
		return false;
	}

	@ConfigItem(
		keyName = "overlayShopRoute",
		name = "Shop route: where and why",
		description = "Show the next stops while a shop route is active.",
		section = overlaySection,
		position = 34
	)
	default boolean overlayShopRoute()
	{
		return false;
	}

	@ConfigItem(
		keyName = "overlayShopRouteWidth",
		name = "- width",
		description = "Width for the shop route panel.",
		section = overlaySection,
		position = 35
	)
	default PanelWidth overlayShopRouteWidth()
	{
		return PanelWidth.MATCH_SHARED;
	}

	@ConfigItem(
		keyName = "overlayShopRouteLength",
		name = "- length",
		description = "How many shop stops ahead to show.",
		section = overlaySection,
		position = 36
	)
	default PanelListLength overlayShopRouteLength()
	{
		return PanelListLength.MATCH_SHARED;
	}

	@ConfigItem(
		keyName = "overlayGrandExchange",
		name = "Grand Exchange: queued, next, left",
		description = "Track next, queued and remaining GE buys (hidden on ironmen).",
		section = overlaySection,
		position = 37
	)
	default boolean overlayGrandExchange()
	{
		return true;
	}

	@ConfigItem(
		keyName = "overlayGrandExchangeWidth",
		name = "- width",
		description = "Width for the Grand Exchange panel.",
		section = overlaySection,
		position = 38
	)
	default PanelWidth overlayGrandExchangeWidth()
	{
		return PanelWidth.MATCH_SHARED;
	}

	@ConfigItem(
		keyName = "overlayGrandExchangeLength",
		name = "- length",
		description = "How many remaining GE buys to list.",
		section = overlaySection,
		position = 39
	)
	default PanelListLength overlayGrandExchangeLength()
	{
		return PanelListLength.MATCH_SHARED;
	}

	@ConfigItem(
		keyName = "recommendedItems",
		name = "Recommended items",
		description = "Include wiki-recommended quest items after required items.",
		section = overlaySection,
		position = 40
	)
	default boolean recommendedItems()
	{
		return false;
	}

	@ConfigItem(
		keyName = "recommendedTeleportForm",
		name = "- teleports as",
		description = "List recommended teleports as tablets or cast runes on the GE.",
		section = overlaySection,
		position = 41
	)
	default TeleportForm recommendedTeleportForm()
	{
		return TeleportForm.TABLET;
	}

	@ConfigItem(
		keyName = "overlayCombatXp",
		name = "Combat XP to next level",
		description = "What each stat would cost to buy the next combat level, cheapest first.",
		section = overlaySection,
		position = 40
	)
	default boolean overlayCombatXp()
	{
		return false;
	}

	@ConfigItem(
		keyName = "overlayCombatXpWidth",
		name = "- width",
		description = "Width for the combat panel alone.",
		section = overlaySection,
		position = 41
	)
	default PanelWidth overlayCombatXpWidth()
	{
		return PanelWidth.MATCH_SHARED;
	}

	@ConfigItem(
		keyName = "overlayCombatXpLength",
		name = "- length",
		description = "How many combat stats to price.",
		section = overlaySection,
		position = 42
	)
	default PanelListLength overlayCombatXpLength()
	{
		return PanelListLength.MATCH_SHARED;
	}

	@ConfigItem(
		keyName = "overlayBuildRules",
		name = "Build rules",
		description = "Your declared caps and no-xp skills, and how much headroom is left in each.",
		section = overlaySection,
		position = 50
	)
	default boolean overlayBuildRules()
	{
		return false;
	}

	@ConfigItem(
		keyName = "overlayBuildRulesWidth",
		name = "- width",
		description = "Width for the build rules panel alone.",
		section = overlaySection,
		position = 51
	)
	default PanelWidth overlayBuildRulesWidth()
	{
		return PanelWidth.MATCH_SHARED;
	}

	@ConfigItem(
		keyName = "overlayBuildRulesLength",
		name = "- length",
		description = "How many rules to list per section.",
		section = overlaySection,
		position = 53
	)
	default PanelListLength overlayBuildRulesLength()
	{
		return PanelListLength.MATCH_SHARED;
	}

	@ConfigItem(
		keyName = "overlayBuildRulesSections",
		name = "- which rules",
		description = "Blocking rules end a build; informational ones are goals and soft caps.",
		section = overlaySection,
		position = 52
	)
	default BuildRuleSections overlayBuildRulesSections()
	{
		return BuildRuleSections.BOTH;
	}

	@ConfigItem(
		keyName = "buildRulesShowAll",
		name = "Show all rules",
		description = "Combat tab list: off shows only blocking rules (NO_XP, HARD_CAP); on includes goals and soft caps.",
		section = overlaySection,
		position = 54
	)
	default boolean buildRulesShowAll()
	{
		return false;
	}

	@Range(min = 0, max = 1_000_000)
	@ConfigItem(
		keyName = "xpBuffer",
		name = "XP buffer",
		description = "Keep at least this much XP below the next level for capped skills.",
		section = overlaySection,
		position = 55
	)
	default int xpBuffer()
	{
		return BuildRule.DEFAULT_XP_BUFFER;
	}

	// ------------------------------------------------------------------
	// Shops.
	//
	// Deliberately independent of the "Everything you need" overlay. The
	// shopping list answers "what do I need"; this answers "is any of it in
	// front of me", and someone who does not want a panel on screen all day
	// may well still want the shop marked when they open one.
	// ------------------------------------------------------------------

	@ConfigItem(
		keyName = "shopHighlight",
		name = "Mark what you need in shops",
		description = "Outline needed quest items and buy counts in open shops.",
		section = shopSection,
		position = 1
	)
	default boolean shopHighlight()
	{
		return true;
	}

	@ConfigItem(
		keyName = "shopHighlightCounts",
		name = "Show how many to buy",
		description = "Show outstanding buy count on marked shop slots.",
		section = shopSection,
		position = 2
	)
	default boolean shopHighlightCounts()
	{
		return true;
	}

	@ConfigItem(
		keyName = "shopHighlightColour",
		name = "Outline colour",
		description = "Outline colour for needed shop items.",
		section = shopSection,
		position = 3
	)
	default Color shopHighlightColour()
	{
		return OverlayTheme.WARN;
	}

	@ConfigItem(
		keyName = "floatingNotes",
		name = "Float a note where it happened",
		description = "Float a short note in world when a needed item is completed.",
		section = shopSection,
		position = 5
	)
	default boolean floatingNotes()
	{
		// Off by default, like every other notification-shaped toggle in this
		// plugin -- see chatOnItemComplete and shopArrivalPrompt.
		return false;
	}

	@ConfigItem(
		keyName = "shopNearbyPrompt",
		name = "Say when a shop nearby has what you need",
		description = "Call out in chat and over the shopkeeper when passing a shop with needed items.",
		section = shopSection,
		position = 3
	)
	default boolean shopNearbyPrompt()
	{
		// Off by default like every other notification here, but this is the
		// one asked for by name: "there should also be an option for when an
		// item is available nearby -- that's the one I really want."
		return false;
	}

	@ConfigItem(
		keyName = "floatingNotePlacement",
		name = "Float notes",
		description = "Where floating completion notes appear (falls back to above you).",
		section = shopSection,
		position = 6
	)
	default NotePlacement floatingNotePlacement()
	{
		// Above the shopkeeper is what this was asked for; the fallback above
		// means it still says something when there is nobody to say it.
		return NotePlacement.ABOVE_SHOPKEEPER;
	}

	@ConfigItem(
		keyName = "shopArrivalPrompt",
		name = "Say when a shop sells what you need",
		description = "Post one chat line when opening a shop that stocks needed items.",
		section = shopSection,
		position = 4
	)
	default boolean shopArrivalPrompt()
	{
		// Off by default, like every notification-shaped toggle in this
		// plugin -- see chatOnItemComplete.
		return false;
	}

	// ------------------------------------------------------------------
	// Ground items.
	//
	// Strictly things already lying on the floor. questpath knows where items
	// drop from, and turning that into instructions would carpet the screen
	// with kill orders for a shopping list -- so the rule is simply that the
	// item is physically there. A pile of bones on the ground is worth
	// marking; "go and make some bones" is not a thing this will ever say.
	// ------------------------------------------------------------------

	@ConfigItem(
		keyName = "groundHighlight",
		name = "Mark what you need on the ground",
		description = "Outline needed quest items lying on the floor.",
		section = groundSection,
		position = 1
	)
	default boolean groundHighlight()
	{
		return true;
	}

	@ConfigItem(
		keyName = "groundHighlightCounts",
		name = "Show how many to pick up",
		description = "Show outstanding count beside ground items.",
		section = groundSection,
		position = 2
	)
	default boolean groundHighlightCounts()
	{
		return true;
	}

	@ConfigItem(
		keyName = "groundHighlightColour",
		name = "Marker colour",
		description = "Ground marker colour for needed items.",
		section = groundSection,
		position = 3
	)
	default Color groundHighlightColour()
	{
		return OverlayTheme.WARN;
	}

	@ConfigItem(
		keyName = "dropHighlight",
		name = "Mark what drops what you need",
		description = "Outline NPCs and objects that drop items your route still needs.",
		section = dropSection,
		position = 1
	)
	default boolean dropHighlight()
	{
		return true;
	}

	@ConfigItem(
		keyName = "dropHighlightLabels",
		name = "Show what it drops",
		description = "Show dropped item names above outlined sources.",
		section = dropSection,
		position = 2
	)
	default boolean dropHighlightLabels()
	{
		return true;
	}

	@ConfigItem(
		keyName = "dropHighlightColour",
		name = "Outline colour",
		description = "Outline colour for drop sources.",
		section = dropSection,
		position = 3
	)
	default Color dropHighlightColour()
	{
		return OverlayTheme.ACCENT;
	}

	@ConfigItem(
		keyName = "dropHighlightWholeRoute",
		name = "Whole route, not just this quest",
		description = "Outline drop sources for every quest on your route.",
		section = dropSection,
		position = 4
	)
	default boolean dropHighlightWholeRoute()
	{
		return false;
	}

	@ConfigItem(
		keyName = "groundTakeLeftClick",
		name = "Left-click take items you need",
		description = "Prioritise Take on ground items your plan still needs.",
		section = groundSection,
		position = 4
	)
	default boolean groundTakeLeftClick()
	{
		return true;
	}

	@ConfigItem(
		keyName = "floorItemArrow",
		name = "Bouncing arrow over needed items",
		description = "Draw a bouncing arrow over nearby needed floor items.",
		section = groundSection,
		position = 5
	)
	default boolean floorItemArrow()
	{
		return true;
	}

	@Range(min = 1, max = 15)
	@ConfigItem(
		keyName = "floorItemRadius",
		name = "Floor-item range (tiles)",
		description = "Distance for the floor-item arrow and spoken call-out.",
		section = groundSection,
		position = 6
	)
	default int floorItemRadius()
	{
		return 10;
	}

	// ------------------------------------------------------------------
	// Chat.
	//
	// One line, once, at the moment a thing stops being outstanding. The
	// panels can only be read by looking at them, and the moment worth
	// knowing about -- the eleventh log going into your bags -- is the one
	// moment you are looking at the ground instead.
	// ------------------------------------------------------------------

	// ------------------------------------------------------------------
	// Bank.
	//
	// The one screen where the shopping list stops being a list and becomes
	// a series of withdrawals. Marks the real slots rather than replacing the
	// grid with a drawn one: a drawn list cannot be withdrawn from, and
	// withdrawing is the whole reason to be standing here.
	// ------------------------------------------------------------------

	@ConfigItem(
		keyName = "bankHighlight",
		name = "Mark what you need in the bank",
		description = "Outline needed quest items while the bank is open.",
		section = bankSection,
		position = 1
	)
	default boolean bankHighlight()
	{
		return true;
	}

	@ConfigItem(
		keyName = "bankHighlightCounts",
		name = "Show how many more to find",
		description = "Show outstanding count above marked bank slots.",
		section = bankSection,
		position = 2
	)
	default boolean bankHighlightCounts()
	{
		return true;
	}

	@ConfigItem(
		keyName = "bankHighlightShortOnly",
		name = "Only mark what you are short of",
		description = "Leave covered items unmarked instead of outlining them green.",
		section = bankSection,
		position = 3
	)
	default boolean bankHighlightShortOnly()
	{
		return false;
	}

	@ConfigItem(
		keyName = "bankHighlightColour",
		name = "Marker colour",
		description = "Outline colour for short bank items.",
		section = bankSection,
		position = 4
	)
	default Color bankHighlightColour()
	{
		return OverlayTheme.WARN;
	}

	@ConfigItem(
		keyName = "bankTab",
		name = "Rearrange the bank itself",
		description = "Group the bank view into ran out, short, ready, and other items.",
		section = bankSection,
		position = 5
	)
	default boolean bankTab()
	{
		return true;
	}

	@ConfigItem(
		keyName = "bankButton",
		name = "Show the bank title-bar button",
		description = "Show the Quest Route toggle button in the bank title bar.",
		section = bankSection,
		position = 6
	)
	default boolean bankButton()
	{
		return true;
	}

	@ConfigItem(
		keyName = "bankList",
		name = "Show the ordered list too",
		description = "Show the needed-items list beside the bank.",
		section = bankSection,
		position = 6
	)
	default boolean bankList()
	{
		return true;
	}

	@ConfigItem(
		keyName = "chatOnItemComplete",
		name = "Say when an item is fully collected",
		description = "Post a chat line when a needed item is fully gathered.",
		section = chatSection,
		position = 1
	)
	default boolean chatOnItemComplete()
	{
		return true;
	}

	@ConfigItem(
		keyName = "showUpdateNotes",
		name = "Show update notes",
		description = "Show release notes on screen once after an update.",
		section = chatSection,
		position = 2
	)
	default boolean showUpdateNotes()
	{
		return true;
	}

	@ConfigItem(
		keyName = "questWarnings",
		name = "Warn about quests you can't finish",
		description = "Popup and chat line when you pick or start a quest you lack requirements for.",
		section = chatSection,
		position = 3
	)
	default boolean questWarnings()
	{
		return true;
	}

	@ConfigItem(
		keyName = "questWarningMuted",
		name = "",
		description = "",
		hidden = true
	)
	default String questWarningMuted()
	{
		return "";
	}

	/** The quest chosen with "Set as goal", by name; empty for none. Written by the plugin, never shown. */
	@ConfigItem(
		keyName = "questGoal",
		name = "",
		description = "",
		hidden = true
	)
	default String questGoal()
	{
		return "";
	}

	/** The last version whose update notes were handled; written by the plugin, never shown. */
	@ConfigItem(
		keyName = LAST_SEEN_VERSION,
		name = "",
		description = "",
		hidden = true
	)
	default String lastSeenVersion()
	{
		return "";
	}

	/** The last developer-build commit whose notes were handled; written by the plugin, never shown. */
	@ConfigItem(
		keyName = LAST_SEEN_BUILD,
		name = "",
		description = "",
		hidden = true
	)
	default String lastSeenBuild()
	{
		return "";
	}

	@ConfigItem(
		keyName = "lampAdvisor",
		name = "Mark up experience lamps",
		description = "Grey blocked skills and box suggested targets on lamp interfaces.",
		section = lampSection,
		position = 1
	)
	default boolean lampAdvisor()
	{
		return true;
	}

	@ConfigItem(
		keyName = "lampGreyBlocked",
		name = "Grey out skills a rule closes",
		description = "Grey out skills forbidden by build rules or lamp requirements.",
		section = lampSection,
		position = 2
	)
	default boolean lampGreyBlocked()
	{
		return true;
	}

	@ConfigItem(
		keyName = "lampSuggestions",
		name = "Suggest where to put it",
		description = "How many lamp targets to box.",
		section = lampSection,
		position = 3
	)
	default LampSuggestions lampSuggestions()
	{
		return LampSuggestions.TOP_THREE;
	}

	@Range(min = -99, max = 99)
	@ConfigItem(
		keyName = "sidebarPosition",
		name = "Sidebar position",
		description = "Where the Quest Route icon sits in RuneLite's sidebar. Lower numbers sit higher.",
		position = 100
	)
	default int sidebarPosition()
	{
		return 7;
	}

	@ConfigItem(
		keyName = "lampBestColour",
		name = "Best target colour",
		description = "Box colour for the top lamp skill.",
		section = lampSection,
		position = 4
	)
	default Color lampBestColour()
	{
		return OverlayTheme.GOOD;
	}

	@ConfigItem(
		keyName = "lampNextColour",
		name = "Runner-up colour",
		description = "Box colour for runner-up lamp skills.",
		section = lampSection,
		position = 5
	)
	default Color lampNextColour()
	{
		return OverlayTheme.ACCENT;
	}
}
