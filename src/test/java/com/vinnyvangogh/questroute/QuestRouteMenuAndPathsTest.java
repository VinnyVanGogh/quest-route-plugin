package com.vinnyvangogh.questroute;

import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.io.StringReader;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import javax.swing.*;
import net.runelite.api.Skill;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Tests for right-click quest menu everywhere, quest requirement data fixes,
 * plan vs all split, recursive unlock paths, QP gates, and Choose your path routes.
 */
public class QuestRouteMenuAndPathsTest
{
	private static final Gson GSON = new Gson();
	private static final Pattern NUMBER_SKILL = Pattern.compile(
		"\\b\\d+\\s+(Attack|Strength|Defence|Hitpoints|Ranged|Prayer|Magic|Cooking|Woodcutting|"
			+ "Fletching|Fishing|Firemaking|Crafting|Smithing|Mining|Herblore|Agility|Thieving|"
			+ "Slayer|Farming|Runecraft|Hunter|Construction|Sailing)\\b",
		Pattern.CASE_INSENSITIVE);
	private static final Pattern SKILL_START = Pattern.compile(
		"^(Attack|Strength|Defence|Hitpoints|Ranged|Prayer|Magic|Cooking|Woodcutting|"
			+ "Fletching|Fishing|Firemaking|Crafting|Smithing|Mining|Herblore|Agility|Thieving|"
			+ "Slayer|Farming|Runecraft|Hunter|Construction|Sailing)\\b",
		Pattern.CASE_INSENSITIVE);

	private static QuestGraph loadGraph() throws Exception
	{
		return QuestGraph.load(GSON);
	}

	private static PlayerState fresh(List<BuildRule> rules, int qp)
	{
		PlayerState ps = new PlayerState(new HashMap<>(), new HashMap<>(), new HashSet<>(), rules);
		return qp >= 0 ? ps.withQuestPoints(qp) : ps;
	}

	// ---- Item b: Data audit & requirement fixes ----

	@Test
	public void fremennikTrialsHasBoostableSkillRequirementsAndNoFakeItem() throws Exception
	{
		QuestGraph graph = loadGraph();
		QuestGraph.Quest ft = graph.byName("The Fremennik Trials");
		assertNotNull(ft);

		Map<String, QuestGraph.Requirement> reqs = new HashMap<>();
		for (QuestGraph.Requirement r : ft.requirements())
		{
			reqs.put(r.skill().toLowerCase(Locale.ROOT), r);
		}
		assertEquals(3, reqs.size());
		assertEquals(40, reqs.get("crafting").level());
		assertTrue(reqs.get("crafting").boostable());
		assertEquals(25, reqs.get("fletching").level());
		assertTrue(reqs.get("fletching").boostable());
		assertEquals(40, reqs.get("woodcutting").level());
		assertTrue(reqs.get("woodcutting").boostable());

		for (QuestGraph.Item item : ft.items())
		{
			assertFalse("fake skill-list item must be removed: " + item.name(),
				item.unresolved() || item.name().contains("Fletching") || item.name().contains("40 Crafting"));
		}
	}

	@Test
	public void noUnresolvedItemMatchesNumberSkillPattern() throws Exception
	{
		QuestGraph graph = loadGraph();
		List<String> bad = new ArrayList<>();
		for (QuestGraph.Quest q : graph.quests())
		{
			for (QuestGraph.Item item : q.items())
			{
				if (!item.unresolved())
				{
					continue;
				}
				String name = item.name();
				String full = (item.quantity() > 0 ? item.quantity() + " " : "") + name;
				if (NUMBER_SKILL.matcher(name).find() || NUMBER_SKILL.matcher(full).find()
					|| (item.quantity() > 0 && SKILL_START.matcher(name).find()))
				{
					bad.add(q.name() + ": qty=" + item.quantity() + " name=" + name);
				}
			}
		}
		assertTrue("unresolved items must not contain '<number> <Skill>': " + bad, bad.isEmpty());
	}

	@Test
	public void questPointRequirementsMatchWikiAndBlockClassifier() throws Exception
	{
		QuestGraph graph = loadGraph();
		assertEquals(32, graph.byName("Dragon Slayer I").questPoints());
		assertEquals(16, graph.byName("Below Ice Mountain").questPoints());
		assertEquals(12, graph.byName("Black Knights' Fortress").questPoints());
		assertEquals(20, graph.byName("Enlightened Journey").questPoints());
		assertEquals(32, graph.byName("Wanted!").questPoints());
		assertEquals(43, graph.byName("Tears of Guthix").questPoints());
		assertEquals(55, graph.byName("Heroes' Quest").questPoints());
		assertEquals(100, graph.byName("Swan Song").questPoints());
		assertEquals(107, graph.byName("Legends' Quest").questPoints());
		assertEquals(175, graph.byName("Recipe for Disaster").questPoints());
		assertEquals(175, graph.byName("Recipe for Disaster/Defeating the Culinaromancer").questPoints());
		assertEquals(180, graph.byName("While Guthix Sleeps").questPoints());
		assertEquals(200, graph.byName("Dragon Slayer II").questPoints());

		PlayerState lowQp = fresh(Collections.emptyList(), 14);
		QuestClassifier clsLow = new QuestClassifier(graph, lowQp);
		assertEquals(QuestStatus.QUEST_BLOCKED, clsLow.classify(graph.byName("Dragon Slayer I")));
		assertEquals(QuestStatus.QUEST_BLOCKED, clsLow.classify(graph.byName("Below Ice Mountain")));

		QuestBlockers ds1Blockers = QuestBlockers.of(graph, lowQp, graph.byName("Dragon Slayer I"));
		assertEquals("32 QP (you 14)", ds1Blockers.qpText());
		assertTrue(ds1Blockers.shortPath().contains("32 QP (you 14)"));

		PlayerState enoughQp = fresh(Collections.emptyList(), 32);
		QuestClassifier clsOk = new QuestClassifier(graph, enoughQp);
		assertEquals(QuestStatus.ELIGIBLE, clsOk.classify(graph.byName("Dragon Slayer I")));
		assertEquals(QuestStatus.ELIGIBLE, clsOk.classify(graph.byName("Below Ice Mountain")));
	}

	// ---- Item d: Fremennik Trials plan inclusion investigation ----

	@Test
	public void fremennikTrialsInclusionDependsOnSkillRequirementsAndBuildCaps() throws Exception
	{
		QuestGraph graph = loadGraph();
		BuildRule def20 = BuildRule.local("Defence", BuildRule.HARD_CAP, 20, "");
		Set<LocalProfile.QuestType> allTypes = EnumSet.allOf(LocalProfile.QuestType.class);

		// With 1 Crafting/Fletching/Woodcutting, FT is SKILL_BLOCKED so LocalRoute omits it by default.
		PlayerState lowSkills = fresh(Collections.singletonList(def20), 0);
		assertEquals(QuestStatus.SKILL_BLOCKED, new QuestClassifier(graph, lowSkills)
			.classify(graph.byName("The Fremennik Trials")));
		assertFalse(LocalRoute.of(graph, lowSkills, allTypes).contains("The Fremennik Trials"));

		// Explicitly adding FT to plan via item-a PLAN_ADD puts it in the plan even while SKILL_BLOCKED.
		LocalProfile added = LocalProfile.create(LocalProfile.AccountType.MAIN, allTypes)
			.toggled(LocalProfile.Mark.PLAN_ADD, "The Fremennik Trials");
		assertTrue(LocalRoute.of(graph, lowSkills, allTypes, added).contains("The Fremennik Trials"));

		// With 40 Crafting, 25 Fletching, 40 Woodcutting and 0 Defence XP (2,812 < 3,018 safe limit),
		// FT is ELIGIBLE and included in the 20 Defence plan automatically.
		Map<String, Integer> lvls = new HashMap<>();
		lvls.put("Crafting", 40);
		lvls.put("Fletching", 25);
		lvls.put("Woodcutting", 40);
		PlayerState metSkills = new PlayerState(lvls, new HashMap<>(), new HashSet<>(),
			Collections.singletonList(def20));
		assertEquals(QuestStatus.ELIGIBLE, new QuestClassifier(graph, metSkills)
			.classify(graph.byName("The Fremennik Trials")));
		assertTrue(LocalRoute.of(graph, metSkills, allTypes).contains("The Fremennik Trials"));
	}

	// ---- Item e: Unlock path, recursion, cycle guard, done-prereqs-only-skills, sort order ----

	@Test
	public void defenderOfVarrockPathListsMissingPrereqsAndTwoSkills() throws Exception
	{
		QuestGraph graph = loadGraph();
		Map<String, Integer> lvls = new HashMap<>();
		lvls.put("Hunter", 1);
		lvls.put("Smithing", 30);
		PlayerState account = new PlayerState(lvls, new HashMap<>(),
			new HashSet<>(Collections.singleton("Below Ice Mountain")), Collections.emptyList())
			.withQuestPoints(20);

		QuestGraph.Quest dov = graph.byName("Defender of Varrock");
		QuestBlockers b = QuestBlockers.of(graph, account, dov);

		assertTrue("lists missing Shield of Arrav", b.quests().contains("Shield of Arrav"));
		assertTrue("lists missing Temple of Ikov", b.quests().contains("Temple of Ikov"));
		assertFalse("done Below Ice Mountain is not in missing quests", b.quests().contains("Below Ice Mountain"));

		boolean hasHunter = false;
		boolean hasSmithing = false;
		for (QuestBlockers.Gap g : b.skills())
		{
			if ("hunter".equalsIgnoreCase(g.skill()) && g.need() == 52 && g.have() == 1)
			{
				hasHunter = true;
			}
			if ("smithing".equalsIgnoreCase(g.skill()) && g.need() == 55 && g.have() == 30)
			{
				hasSmithing = true;
			}
		}
		assertTrue("must list 52 Hunter (1)", hasHunter);
		assertTrue("must list 55 Smithing (30)", hasSmithing);

		String path = b.shortPath();
		assertTrue("path contains 52 Hunter (1): " + path, path.contains("52 Hunter (1)"));
		assertTrue("path contains 55 Smithing (30): " + path, path.contains("55 Smithing (30)"));
	}

	@Test
	public void questWithAllPrereqsDoneShowsOnlySkills() throws Exception
	{
		QuestGraph graph = loadGraph();
		QuestGraph.Quest dov = graph.byName("Defender of Varrock");
		Set<String> allPrereqs = new HashSet<>();
		for (long id : dov.prerequisites())
		{
			allPrereqs.add(graph.get(id).name());
		}
		Map<String, Integer> lvls = new HashMap<>();
		lvls.put("Hunter", 1);
		lvls.put("Smithing", 30);
		PlayerState account = new PlayerState(lvls, new HashMap<>(), allPrereqs, Collections.emptyList())
			.withQuestPoints(100);

		QuestBlockers b = QuestBlockers.of(graph, account, dov);
		assertTrue("no missing quest prereqs", b.quests().isEmpty());
		assertEquals(2, b.skills().size());
		String path = b.shortPath();
		assertTrue("path lists skills: " + path, path.contains("52 Hunter (1)") && path.contains("55 Smithing (30)"));
		assertFalse("must not mention done quest names when all prereqs are done: " + path,
			path.contains("Shield of Arrav") || path.contains("Below Ice Mountain") || path.contains("done"));
	}

	@Test
	public void heroesQuestRecursivelyNamesDragonSlayerIOffTheTableWithReason() throws Exception
	{
		QuestGraph graph = loadGraph();
		// Under a 20 Defence cap (0 XP), Heroes' Quest itself (3,075 Def XP) fits,
		// so it is UNREACHABLE specifically via prerequisite Dragon Slayer I (18,650 Def XP).
		BuildRule def20 = BuildRule.local("Defence", BuildRule.HARD_CAP, 20, "");
		PlayerState pure = fresh(Collections.singletonList(def20), 14);
		QuestGraph.Quest heroes = graph.byName("Heroes' Quest");

		QuestBlockers b = QuestBlockers.of(graph, pure, heroes);
		assertTrue("Heroes' Quest off-table reason names Dragon Slayer I: " + b.offTableReason(),
			b.offTableReason().contains("Dragon Slayer I")
				&& b.offTableReason().toLowerCase(Locale.ROOT).contains("defence"));

		QuestBlockers.Prereq ds1 = null;
		for (QuestBlockers.Prereq p : b.directPrereqs())
		{
			if ("Dragon Slayer I".equals(p.name()))
			{
				ds1 = p;
			}
		}
		assertNotNull("Dragon Slayer I must be in directPrereqs", ds1);
		assertTrue("Dragon Slayer I marked offTable", ds1.offTable());
		assertTrue("Dragon Slayer I blocker explains Defence XP: " + ds1.blocker(),
			ds1.blocker().contains("off the table")
				&& ds1.blocker().toLowerCase(Locale.ROOT).contains("defence"));
	}

	@Test
	public void cyclicPrerequisitesDoNotLoop() throws Exception
	{
		String json = "{\"version\":12,\"diary_tasks\":[],\"quests\":["
			+ "{\"id\":1,\"slug\":\"a\",\"name\":\"Quest A\",\"members\":false,\"prerequisites\":[2]},"
			+ "{\"id\":2,\"slug\":\"b\",\"name\":\"Quest B\",\"members\":false,\"prerequisites\":[1]}"
			+ "]}";
		QuestGraph cyclic = QuestGraph.parse(GSON, new StringReader(json));
		PlayerState account = fresh(Collections.emptyList(), 0);

		QuestStatus st = new QuestClassifier(cyclic, account).classify(1);
		assertEquals(QuestStatus.UNREACHABLE, st);

		QuestBlockers b = QuestBlockers.of(cyclic, account, cyclic.get(1));
		assertNotNull(b);
		assertTrue("cycle reason recorded: " + b.offTableReason(),
			b.offTableReason().contains("cycle"));
		String tip = QuestRoutePanel.blockerTooltip("Quest A", b);
		assertNotNull(tip);
		assertTrue("tooltip notes cycle: " + tip, tip.contains("cycle"));
	}

	@Test
	public void skillPlanSortsLeastWorkFirstThenMostXpAndSplitsPlanVsOther() throws Exception
	{
		QuestGraph graph = loadGraph();
		PlayerState account = fresh(Collections.singletonList(
			BuildRule.local("Defence", BuildRule.HARD_CAP, 45, "")), 14);
		Set<String> planQuests = new HashSet<>(Arrays.asList("A Soul's Bane", "Nature Spirit"));

		SkillPlan plan = SkillPlan.of(graph, account, new QuestClassifier(graph, account),
			"Defence", 45, BuildRule.DEFAULT_XP_BUFFER, planQuests);

		List<SkillPlan.Entry> later = plan.later();
		assertTrue(later.size() >= 3);
		for (int i = 1; i < later.size(); i++)
		{
			SkillPlan.Entry prev = later.get(i - 1);
			SkillPlan.Entry curr = later.get(i);
			assertTrue("least work first, then most XP",
				prev.workCount() < curr.workCount()
					|| (prev.workCount() == curr.workCount() && prev.xp() >= curr.xp()));
		}

		List<SkillPlan.Entry> inPlanReady = SkillPlan.filterByPlan(plan.ready(), true);
		List<SkillPlan.Entry> inPlanLater = SkillPlan.filterByPlan(plan.later(), true);
		List<SkillPlan.Entry> otherLater = SkillPlan.filterByPlan(plan.later(), false);
		assertTrue("A Soul's Bane is in plan ready",
			inPlanReady.stream().anyMatch(e -> "A Soul's Bane".equals(e.questName())));
		assertTrue("Nature Spirit is in plan later",
			inPlanLater.stream().anyMatch(e -> "Nature Spirit".equals(e.questName())));
		assertTrue("other Defence quests sit outside plan",
			otherLater.stream().anyMatch(e -> "The Fremennik Trials".equals(e.questName())));
	}

	// ---- Item e: Choose your path (Routes to <level>) ----

	@Test
	public void fortyFiveDefenceAndFiftyAttackProduceMultipleDistinctRoutes() throws Exception
	{
		QuestGraph graph = loadGraph();

		PlayerState defAccount = fresh(Collections.singletonList(
			BuildRule.local("Defence", BuildRule.HARD_CAP, 45, "")), 0);
		SkillPlan defPlan = SkillPlan.of(graph, defAccount, new QuestClassifier(graph, defAccount),
			"Defence", 45);
		assertTrue("45 Defence must produce >= 2 distinct routes, got " + defPlan.routes().size(),
			defPlan.routes().size() >= 2);
		for (SkillPlan.RouteOption r : defPlan.routes())
		{
			assertTrue("every generated 45 Defence route must stay inside cap", r.withinCaps());
			assertFalse(r.quests().isEmpty());
		}

		PlayerState atkAccount = fresh(Collections.singletonList(
			BuildRule.local("Attack", BuildRule.HARD_CAP, 50, "")), 0);
		SkillPlan atkPlan = SkillPlan.of(graph, atkAccount, new QuestClassifier(graph, atkAccount),
			"Attack", 50);
		assertTrue("50 Attack must produce >= 2 distinct routes, got " + atkPlan.routes().size(),
			atkPlan.routes().size() >= 2);
		for (SkillPlan.RouteOption r : atkPlan.routes())
		{
			assertTrue("every generated 50 Attack route must stay inside cap", r.withinCaps());
			assertFalse(r.quests().isEmpty());
		}
	}

	@Test
	public void routeCrossingBuildCapIsMarkedOffTheTableOrExcluded() throws Exception
	{
		QuestGraph graph = loadGraph();
		BuildRule def20 = BuildRule.local("Defence", BuildRule.HARD_CAP, 20, "");
		PlayerState account = fresh(Collections.singletonList(def20), 40);

		// Generated routes under 20 Defence cap must never exceed level 20 Defence (5,017 XP).
		SkillPlan plan = SkillPlan.of(graph, account, new QuestClassifier(graph, account), "Defence", 20);
		for (SkillPlan.RouteOption r : plan.routes())
		{
			assertTrue("generated route must stay within 20 Defence cap", r.withinCaps());
			assertTrue("total Defence XP must stay <= 5,017, got " + r.xp(), r.xp() < XpTable.xpFor(21));
		}

		// Explicitly evaluating a set that cumulatively crosses 20 Defence (FT 2,812 + Nature Spirit 2,000 + In Aid 2,000)
		// must mark withinCaps() == false with a Defence cap reason.
		List<QuestGraph.Quest> overCap = Arrays.asList(
			graph.byName("The Fremennik Trials"),
			graph.byName("Nature Spirit"),
			graph.byName("What Lies Below"));
		SkillPlan.RouteOption bad = SkillRoutes.evaluate(graph, account, overCap, "Defence", 20);
		assertFalse("cumulative XP over 20 Defence cap must be marked off the table", bad.withinCaps());
		assertTrue("cap reason mentions Defence: " + bad.capReason(),
			bad.capReason().toLowerCase(Locale.ROOT).contains("defence"));
	}

	@Test
	public void pickRouteAddsQuestsToPlanInOrder() throws Exception
	{
		QuestGraph graph = loadGraph();
		Set<LocalProfile.QuestType> types = EnumSet.allOf(LocalProfile.QuestType.class);
		PlayerState account = fresh(Collections.emptyList(), 40);

		List<String> chosen = Arrays.asList("The Fremennik Trials", "Waterfall Quest", "Vampyre Slayer");
		LocalProfile profile = LocalProfile.create(LocalProfile.AccountType.MAIN, types);
		for (String q : chosen)
		{
			profile = profile.toggled(LocalProfile.Mark.PLAN_ADD, q);
		}
		List<String> route = LocalRoute.of(graph, account, types, profile);
		int i0 = route.indexOf("The Fremennik Trials");
		int i1 = route.indexOf("Waterfall Quest");
		int i2 = route.indexOf("Vampyre Slayer");
		assertTrue("all picked route quests must appear in plan: " + route, i0 >= 0 && i1 >= 0 && i2 >= 0);
		assertTrue("picked quests preserve route order", i0 < i1 && i1 < i2);

		// Removing one via PLAN_REMOVE removes it from the plan.
		LocalProfile removed = profile.toggled(LocalProfile.Mark.PLAN_REMOVE, "Waterfall Quest");
		assertFalse(LocalRoute.of(graph, account, types, removed).contains("Waterfall Quest"));
	}

	// ---- Item a, c, e UI: menu everywhere, plan split, wrapping at 225px, Pick route button ----

	@Test
	public void everyQuestRowAttachesMenuAndPanelWrapsAt225Px() throws Exception
	{
		QuestGraph graph = loadGraph();
		BuildRule def20 = BuildRule.local("Defence", BuildRule.HARD_CAP, 20, "");
		List<BuildRule> rules = Collections.singletonList(def20);
		PlayerState account = fresh(rules, 14);
		QuestVerdicts verdicts = QuestVerdicts.of(graph, account);
		List<String> planQuests = Arrays.asList("Cook's Assistant", "A Soul's Bane", "Monkey Madness I");
		Set<String> completed = Collections.singleton("Cook's Assistant");
		NextQuestStatus next = NextQuestStatus.of(planQuests, completed);
		RouteWork work = RouteWork.of(graph, account, next);

		LocalProfile profile = LocalProfile.create(LocalProfile.AccountType.MAIN,
			EnumSet.allOf(LocalProfile.QuestType.class))
			.withRoute(graph.version(), new ArrayList<>(completed), planQuests);
		List<String> pickedCalls = new ArrayList<>();

		QuestRoutePanel panel = BuildRulesEditorTest.newTestPanel(null,
			(skill, target) -> SkillPlan.of(graph, account,
				new QuestClassifier(graph, account), skill, target, BuildRule.DEFAULT_XP_BUFFER,
				new HashSet<>(planQuests)));
		panel.setQuestMarks(() -> profile, (q, m) ->
		{
			if (m == LocalProfile.Mark.PLAN_ADD)
			{
				pickedCalls.add(q);
			}
		});

		Map<Skill, Integer> lvls = new EnumMap<>(Skill.class);
		Map<Skill, Integer> xps = new EnumMap<>(Skill.class);
		for (Skill s : Skill.values())
		{
			if (s != Skill.OVERALL)
			{
				lvls.put(s, s == Skill.HITPOINTS ? 10 : 1);
				xps.put(s, s == Skill.HITPOINTS ? 1154 : 0);
			}
		}
		CombatStats stats = new CombatStats(1, 1, 1, 10, 1, 1, 1);
		SkillXp xp = SkillXp.of(lvls, xps);
		QuestItems items = QuestItems.of(graph, account, Collections.emptyMap(), true);

		SwingUtilities.invokeAndWait(() ->
		{
			panel.update(stats, xp, rules, verdicts, items, next, work, null);
			// Select Defence 20 on Skills tab.
			for (JComboBox<?> cb : findAll(panel, JComboBox.class))
			{
				for (int i = 0; i < cb.getItemCount(); i++)
				{
					if ("Defence".equals(String.valueOf(cb.getItemAt(i))))
					{
						cb.setSelectedIndex(i);
						break;
					}
				}
			}
			for (JSpinner sp : findAll(panel, JSpinner.class))
			{
				if (sp.getModel() instanceof SpinnerNumberModel)
				{
					sp.setValue(20);
				}
			}
			panel.setSize(225, 900);
			layoutTree(panel);
		});
		SwingUtilities.invokeAndWait(() ->
		{
			panel.setSize(225, 900);
			layoutTree(panel);
		});

		// Verify Pick route button fits within 225px sidebar without clipping.
		for (JButton b : findAll(panel, JButton.class))
		{
			if ("Pick route".equals(b.getText()))
			{
				assertTrue("Pick route button preferred width (" + b.getPreferredSize().width
						+ ") must fit in 225px sidebar",
					b.getPreferredSize().width <= 225);
			}
		}

		// 1. Menu attached to quest rows across Quests, Skills, and Items tabs (including unlock path chips).
		Set<String> menuQuests = new HashSet<>();
		for (JComponent c : findAll(panel, JComponent.class))
		{
			Object q = c.getClientProperty("questMenu.quest");
			if (q instanceof String)
			{
				menuQuests.add((String) q);
				assertTrue("component with questMenu.quest must have MouseListener: " + q,
					c.getMouseListeners().length > 0);
			}
		}
		assertTrue("Next/route list quest has menu", menuQuests.contains("A Soul's Bane"));
		assertTrue("Still needs work quest has menu", menuQuests.contains("Monkey Madness I"));
		assertTrue("Skills tab quest has menu", menuQuests.contains("The Fremennik Trials"));
		assertTrue("Skills tab Off the table quest has menu", menuQuests.contains("Dragon Slayer I"));
		assertTrue("Unlock path prereq quest chip has menu", menuQuests.contains("Shield of Arrav"));

		// 2. questMenu includes Pin, Later, Refuse, and Add to plan / Remove from plan.
		AtomicReference<List<String>> inPlanItems = new AtomicReference<>();
		AtomicReference<List<String>> outPlanItems = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() ->
		{
			inPlanItems.set(menuLabels(panel.questMenu("A Soul's Bane")));
			outPlanItems.set(menuLabels(panel.questMenu("The Fremennik Trials")));
		});
		assertTrue(inPlanItems.get().contains("Remove from plan"));
		assertTrue(outPlanItems.get().contains("Add to plan"));
		assertTrue(outPlanItems.get().contains("Pin to the front of the route"));
		assertTrue(outPlanItems.get().contains("Do it later"));
		assertTrue(outPlanItems.get().contains("Refuse: never do this quest"));

		// 3. Plan vs all labels and notes present.
		List<String> labels = new ArrayList<>();
		for (JLabel l : findAll(panel, JLabel.class))
		{
			if (l.getText() != null)
			{
				labels.add(l.getText());
			}
		}
		assertTrue("Can I do this quest? notes it covers all quests",
			labels.stream().anyMatch(t -> t.contains("Covers all quests")));
		assertTrue("Skills tab shows Best quests for 20 Defence header",
			labels.stream().anyMatch(t -> t.toUpperCase(Locale.ROOT).contains("BEST QUESTS FOR 20 DEFENCE")));
		assertTrue("Skills tab shows IN YOUR PLAN",
			labels.stream().anyMatch(t -> t.contains("IN YOUR PLAN")));
		assertTrue("Skills tab shows OTHER QUESTS THAT GIVE DEFENCE XP",
			labels.stream().anyMatch(t -> t.contains("OTHER QUESTS THAT GIVE DEFENCE XP")));
		assertTrue("Rows outside plan get not in plan tag",
			labels.stream().anyMatch(t -> t.contains("not in plan")));
		assertTrue("Routes to 20 Defence block present",
			labels.stream().anyMatch(t -> t.toUpperCase(Locale.ROOT).contains("ROUTES TO 20 DEFENCE")));

		// 4. Clicking Pick route adds that route's quests through item-a menu logic in order.
		JButton pickBtn = null;
		for (JButton b : findAll(panel, JButton.class))
		{
			if ("Pick route".equals(b.getText()))
			{
				pickBtn = b;
				break;
			}
		}
		assertNotNull("Pick route button must exist", pickBtn);
		JButton toClick = pickBtn;
		SwingUtilities.invokeAndWait(toClick::doClick);
		assertFalse("Pick route must emit PLAN_ADD actions", pickedCalls.isEmpty());
	}

	private static List<String> menuLabels(JPopupMenu menu)
	{
		List<String> out = new ArrayList<>();
		for (Component c : menu.getComponents())
		{
			if (c instanceof JMenuItem)
			{
				out.add(((JMenuItem) c).getText());
			}
		}
		return out;
	}

	private static <T extends Component> List<T> findAll(Container root, Class<T> type)
	{
		List<T> out = new ArrayList<>();
		collect(root, type, out);
		return out;
	}

	private static <T extends Component> void collect(Container root, Class<T> type, List<T> out)
	{
		for (Component c : root.getComponents())
		{
			if (type.isInstance(c))
			{
				out.add(type.cast(c));
			}
			if (c instanceof Container)
			{
				collect((Container) c, type, out);
			}
		}
	}

	private static void layoutTree(Container root)
	{
		root.doLayout();
		for (Component c : root.getComponents())
		{
			if (c instanceof Container)
			{
				layoutTree((Container) c);
			}
		}
	}
}
