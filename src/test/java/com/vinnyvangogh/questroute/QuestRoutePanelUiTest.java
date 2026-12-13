package com.vinnyvangogh.questroute;

import com.google.gson.Gson;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import net.runelite.api.Skill;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.ui.ColorScheme;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * UI tests for the setup header row, locked-skill view, and safe-to-train warning on Skills tab.
 */
public class QuestRoutePanelUiTest
{
	private static final Gson GSON = new Gson();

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

	private static JButton findButtonContaining(Container root, String needle)
	{
		for (JButton b : findAll(root, JButton.class))
		{
			if (b.getText() != null && b.getText().contains(needle))
			{
				return b;
			}
		}
		return null;
	}

	private static CombatStats combatStats(int attack, int defence)
	{
		return new CombatStats(attack, 1, defence, 10, 1, 1, 1);
	}

	private static List<String> allLabelTexts(Container root)
	{
		List<String> texts = new ArrayList<>();
		for (JLabel label : findAll(root, JLabel.class))
		{
			if (label.getText() != null)
			{
				texts.add(label.getText());
			}
		}
		return texts;
	}

	private static boolean anyLabelContains(Container root, String needle)
	{
		for (String text : allLabelTexts(root))
		{
			if (text.contains(needle))
			{
				return true;
			}
		}
		return false;
	}

	@Test
	public void setupAndWhatsNewButtonsSitInOneRowWithoutClippingAt242Px() throws Exception
	{
		QuestRoutePanel panel = BuildRulesEditorTest.newTestPanel(null, null);
		SwingUtilities.invokeAndWait(() ->
		{
			panel.setSize(242, 600);
			layoutTree(panel);
		});

		JButton setup = findButtonContaining(panel, "Setup");
		if (setup == null)
		{
			setup = findButtonContaining(panel, "setup");
		}
		JButton whatsNew = findButtonContaining(panel, "What's new");
		assertNotNull("setup button must exist", setup);
		assertNotNull("What's new button must exist", whatsNew);
		assertSameParent(setup, whatsNew);

		// Same row: same Y, side by side, equal width.
		assertEquals("both buttons must sit in the same row", setup.getY(), whatsNew.getY());
		assertTrue("What's new must sit to the right of setup", whatsNew.getX() > setup.getX());
		assertTrue("both buttons should share width roughly equally",
			Math.abs(setup.getWidth() - whatsNew.getWidth()) <= 2);

		// Neither label clips at 242px sidebar width.
		assertTrue("setup button preferred width (" + setup.getPreferredSize().width
				+ ") must fit allocated width (" + setup.getWidth() + ")",
			setup.getPreferredSize().width <= setup.getWidth());
		assertTrue("What's new button preferred width (" + whatsNew.getPreferredSize().width
				+ ") must fit allocated width (" + whatsNew.getWidth() + ")",
			whatsNew.getPreferredSize().width <= whatsNew.getWidth());

		assertNotNull("setup tooltip must remain", setup.getToolTipText());
		assertNotNull("What's new tooltip must remain", whatsNew.getToolTipText());
	}

	private static void assertSameParent(Component a, Component b)
	{
		assertTrue("both buttons must share a header container", a.getParent() == b.getParent());
	}

	@Test
	public void lockedSkillsRenderLockedWithRuleAndNeverListSpendableCostRows() throws Exception
	{
		QuestGraph graph = QuestGraph.load(GSON);
		List<BuildRule> rules = Arrays.asList(
			BuildRule.local("Attack", BuildRule.NO_XP, 0, ""),
			BuildRule.local("Defence", BuildRule.HARD_CAP, 20, ""));
		Map<String, Integer> levels = new HashMap<>();
		levels.put("Attack", 1);
		levels.put("Defence", 20);
		levels.put("Cooking", 1);
		Map<String, Long> xpMap = new HashMap<>();
		xpMap.put("Attack", 0L);
		xpMap.put("Defence", XpTable.xpFor(20));
		xpMap.put("Cooking", 0L);
		PlayerState account = new PlayerState(levels, xpMap, new HashSet<>(), rules);

		QuestRoutePanel panel = BuildRulesEditorTest.newTestPanel(null,
			(skill, target) -> SkillPlan.of(graph, account, new QuestClassifier(graph, account), skill, target));

		CombatStats stats = combatStats(1, 20);
		Map<Skill, Integer> skillLevels = new EnumMap<>(Skill.class);
		Map<Skill, Integer> skillXp = new EnumMap<>(Skill.class);
		skillLevels.put(Skill.ATTACK, 1);
		skillXp.put(Skill.ATTACK, 0);
		skillLevels.put(Skill.DEFENCE, 20);
		skillXp.put(Skill.DEFENCE, (int) XpTable.xpFor(20));
		panel.update(stats, SkillXp.of(skillLevels, skillXp), rules, null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});

		// Locate the Skills tab's skill picker and results panel via skillChoice combo.
		JComboBox<String> skillChoice = findSkillChoice(panel);
		assertNotNull("Skills tab must have skillChoice combo", skillChoice);

		// Picker still lists locked skills.
		List<String> pickerItems = new ArrayList<>();
		for (int i = 0; i < skillChoice.getItemCount(); i++)
		{
			pickerItems.add(skillChoice.getItemAt(i));
		}
		assertTrue("picker must still list Attack", pickerItems.contains("Attack"));
		assertTrue("picker must still list Defence", pickerItems.contains("Defence"));

		// Renderer shows lock icon + rule text for locked skills, no lock icon for Cooking.
		Component attackCell = skillChoice.getRenderer().getListCellRendererComponent(
			new JList<>(), "Attack", 0, false, false);
		assertTrue(attackCell instanceof JLabel);
		assertNotNull("locked Attack row in picker must have a lock icon", ((JLabel) attackCell).getIcon());
		assertTrue("locked Attack row must state the rule",
			((JLabel) attackCell).getText().contains("no XP ever"));

		Component cookingCell = skillChoice.getRenderer().getListCellRendererComponent(
			new JList<>(), "Cooking", 1, false, false);
		assertTrue(cookingCell instanceof JLabel);
		assertEquals("unrestricted Cooking row must not have a lock icon", null, ((JLabel) cookingCell).getIcon());

		JPanel skillsTabBody = (JPanel) skillChoice.getParent();

		// 1. NO_XP skill (Attack): locked with rule text, NO spendable cost rows.
		SwingUtilities.invokeAndWait(() -> skillChoice.setSelectedItem("Attack"));
		assertTrue("Attack must show lock rule text",
			anyLabelContains(skillsTabBody, "Attack: no XP ever"));
		assertFalse("locked Attack must never list Train, ready only",
			anyLabelContains(skillsTabBody, "Train, ready only"));
		assertFalse("locked Attack must never list Train, after all",
			anyLabelContains(skillsTabBody, "Train, after all"));
		assertFalse("locked Attack must never list Safe to train",
			anyLabelContains(skillsTabBody, "Safe to train"));
		assertTrue("locked view must display a lock icon", hasLabelWithIcon(skillsTabBody));

		// 2. HARD_CAP already reached (Defence at 20, cap 20): locked with rule text, NO spendable cost rows.
		SwingUtilities.invokeAndWait(() -> skillChoice.setSelectedItem("Defence"));
		assertTrue("Defence must show lock rule text",
			anyLabelContains(skillsTabBody, "Defence: capped at 20"));
		assertFalse("locked Defence must never list Train, ready only",
			anyLabelContains(skillsTabBody, "Train, ready only"));
		assertFalse("locked Defence must never list Safe to train",
			anyLabelContains(skillsTabBody, "Safe to train"));

		// 3. Unrestricted skill (Cooking): normal cost rows, NO lock rule.
		SwingUtilities.invokeAndWait(() -> skillChoice.setSelectedItem("Cooking"));
		assertTrue("unrestricted Cooking must list Train, ready only",
			anyLabelContains(skillsTabBody, "Train, ready only"));
		assertFalse("unrestricted Cooking must not show lock icon", hasLabelWithIcon(skillsTabBody));
		assertFalse("unrestricted Cooking must not show safe-to-train warning",
			anyLabelContains(skillsTabBody, "Quests will take you past"));
	}

	@Test
	public void safeToTrainWarningUpdatesLiveAsXpChangesAndShowsRedWhenNegative() throws Exception
	{
		QuestGraph graph = QuestGraph.load(GSON);
		List<BuildRule> rules = Collections.singletonList(
			BuildRule.local("Attack", BuildRule.HARD_CAP, 65, ""));

		// Compute Attack quest XP on a fresh account with this cap so we can position XP precisely.
		Map<String, Integer> baseLevels = new HashMap<>();
		baseLevels.put("Attack", 60);
		Map<String, Long> baseXp = new HashMap<>();
		baseXp.put("Attack", XpTable.xpFor(60));
		PlayerState probe = new PlayerState(baseLevels, baseXp, new HashSet<>(), rules);
		SkillPlan probePlan = SkillPlan.of(graph, probe, new QuestClassifier(graph, probe), "Attack", 65);
		long questXp = probePlan.readyXp() + probePlan.laterXp();
		assertTrue("Attack should have reachable quest XP for this test", questXp > 0);
		long safeLimit = BuildRule.safeLimit(65, BuildRule.DEFAULT_XP_BUFFER);
		long safeCeiling = safeLimit - questXp;

		// Start well under budget, then move to amber (within buffer 2,000), then over budget via live XP updates.
		AtomicReference<Long> liveAttackXp = new AtomicReference<>(XpTable.xpFor(60));
		QuestRoutePanel panel = BuildRulesEditorTest.newTestPanel(null, (skill, target) ->
		{
			Map<String, Integer> lvls = new HashMap<>();
			Map<String, Long> xps = new HashMap<>();
			long cur = liveAttackXp.get();
			lvls.put("Attack", XpTable.levelFor(cur));
			xps.put("Attack", cur);
			PlayerState state = new PlayerState(lvls, xps, new HashSet<>(), rules);
			return SkillPlan.of(graph, state, new QuestClassifier(graph, state), skill, target,
				BuildRule.DEFAULT_XP_BUFFER);
		});
		// Wait for constructor's showLoggedOut() on EDT before inspecting controls.
		SwingUtilities.invokeAndWait(() -> {});

		JComboBox<String> skillChoice = findSkillChoice(panel);
		assertNotNull("Skills tab must have skillChoice combo", skillChoice);
		JPanel skillsTabBody = (JPanel) skillChoice.getParent();
		JSpinner targetSpinner = findAll(skillsTabBody, JSpinner.class).get(0);

		SwingUtilities.invokeAndWait(() ->
		{
			skillChoice.setSelectedItem("Attack");
			targetSpinner.setValue(65);
		});

		// Push initial XP (well under budget -> NORMAL).
		CombatStats stats = combatStats(60, 1);
		Map<Skill, Integer> lv1 = new EnumMap<>(Skill.class);
		Map<Skill, Integer> x1 = new EnumMap<>(Skill.class);
		lv1.put(Skill.ATTACK, 60);
		x1.put(Skill.ATTACK, (int) liveAttackXp.get().longValue());
		panel.update(stats, SkillXp.of(lv1, x1), rules, null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});

		assertTrue("capped skill should show Safe to train row",
			anyLabelContains(skillsTabBody, "Safe to train"));
		assertFalse("well under budget must not show past-65 warning",
			anyLabelContains(skillsTabBody, "Quests will take you past 65"));
		assertFalse("well under budget must not show amber near-limit warning",
			anyLabelContains(skillsTabBody, "Near safe-to-train limit"));

		// Push live XP into amber zone (within buffer 2,000 of safeCeiling).
		long amberXp = safeCeiling - 1_500L;
		int amberLevel = XpTable.levelFor(amberXp);
		liveAttackXp.set(amberXp);
		Map<Skill, Integer> lvAmber = new EnumMap<>(Skill.class);
		Map<Skill, Integer> xAmber = new EnumMap<>(Skill.class);
		lvAmber.put(Skill.ATTACK, amberLevel);
		xAmber.put(Skill.ATTACK, (int) amberXp);
		panel.update(combatStats(amberLevel, 1), SkillXp.of(lvAmber, xAmber), rules, null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});
		assertTrue("within buffer of safe ceiling must show amber near-limit warning",
			anyLabelContains(skillsTabBody, "Near safe-to-train limit for 65."));

		// Now push live XP past the safe ceiling (but still below safeLimit so not yet locked -> RED).
		long overXp = Math.min(safeLimit - 100, safeCeiling + 2_000);
		int overLevel = XpTable.levelFor(overXp);
		liveAttackXp.set(overXp);
		CombatStats stats2 = combatStats(overLevel, 1);
		Map<Skill, Integer> lv2 = new EnumMap<>(Skill.class);
		Map<Skill, Integer> x2 = new EnumMap<>(Skill.class);
		lv2.put(Skill.ATTACK, overLevel);
		x2.put(Skill.ATTACK, (int) overXp);
		panel.update(stats2, SkillXp.of(lv2, x2), rules, null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});

		assertTrue("spent/negative budget must show red warning 'Quests will take you past 65'",
			anyLabelContains(skillsTabBody, "Quests will take you past 65"));
		for (String text : allLabelTexts(skillsTabBody))
		{
			assertFalse("negative budget must never display a negative number: " + text,
				text.startsWith("-") && text.length() > 1 && Character.isDigit(text.charAt(1)));
		}
		boolean hasRedWarning = false;
		for (JLabel label : findAll(skillsTabBody, JLabel.class))
		{
			if (label.getText() != null && label.getText().contains("Quests will take you past 65")
				&& ColorScheme.PROGRESS_ERROR_COLOR.equals(label.getForeground()))
			{
				hasRedWarning = true;
			}
		}
		assertTrue("past-target warning must be coloured red (PROGRESS_ERROR_COLOR)", hasRedWarning);
	}

	@Test
	public void skillsTabShowsSafeToTrainAtCapLevelWhenBufferXpRemains() throws Exception
	{
		QuestGraph graph = QuestGraph.load(GSON);
		java.util.Set<String> done = new HashSet<>();
		for (QuestGraph.Quest q : graph.quests())
		{
			for (QuestGraph.Reward r : q.rewards())
			{
				if ("Attack".equalsIgnoreCase(r.skill()))
				{
					done.add(q.name());
				}
			}
		}
		List<BuildRule> rules = Collections.singletonList(
			BuildRule.local("Attack", BuildRule.HARD_CAP, 65, ""));
		Map<String, Integer> lvls = new HashMap<>();
		lvls.put("Attack", 65);
		Map<String, Long> xps = new HashMap<>();
		xps.put("Attack", 481_854L);
		PlayerState account = new PlayerState(lvls, xps, done, rules);

		QuestRoutePanel panel = BuildRulesEditorTest.newTestPanel(null,
			(skill, target) -> SkillPlan.of(graph, account, new QuestClassifier(graph, account),
				skill, target, BuildRule.DEFAULT_XP_BUFFER));
		SwingUtilities.invokeAndWait(() -> {});

		Map<Skill, Integer> sLv = new EnumMap<>(Skill.class);
		Map<Skill, Integer> sXp = new EnumMap<>(Skill.class);
		sLv.put(Skill.ATTACK, 65);
		sXp.put(Skill.ATTACK, 481_854);
		panel.update(combatStats(65, 1), SkillXp.of(sLv, sXp), rules, null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});

		JComboBox<String> skillChoice = findSkillChoice(panel);
		JPanel skillsTabBody = (JPanel) skillChoice.getParent();
		JSpinner targetSpinner = findAll(skillsTabBody, JSpinner.class).get(0);
		SwingUtilities.invokeAndWait(() ->
		{
			skillChoice.setSelectedItem("Attack");
			targetSpinner.setValue(65);
		});

		assertTrue("level 65 Attack with 12.4k safe XP should show Safe to train",
			anyLabelContains(skillsTabBody, "Safe to train"));
		assertTrue("level 65 Attack at 481,854 XP should display 12.4k safe XP",
			anyLabelContains(skillsTabBody, "12.4k"));
	}

	private static class FakeVitalsPlugin
	{
	}

	@Test
	public void skillsTargetStartsAtRuleLevelOrCurrentPlusFiveAndUpdatesOnSkillChange() throws Exception
	{
		QuestGraph graph = QuestGraph.load(GSON);
		List<BuildRule> rules = Arrays.asList(
			BuildRule.local("Attack", BuildRule.HARD_CAP, 65, ""),
			BuildRule.local("Strength", BuildRule.GOAL, 80, ""));

		Map<String, Integer> levels = new HashMap<>();
		levels.put("Attack", 61);
		levels.put("Strength", 70);
		levels.put("Cooking", 42);
		levels.put("Woodcutting", 97);
		Map<String, Long> xpMap = new HashMap<>();
		xpMap.put("Attack", XpTable.xpFor(61));
		xpMap.put("Strength", XpTable.xpFor(70));
		xpMap.put("Cooking", XpTable.xpFor(42));
		xpMap.put("Woodcutting", XpTable.xpFor(97));
		PlayerState account = new PlayerState(levels, xpMap, new HashSet<>(), rules);

		QuestRoutePanel panel = BuildRulesEditorTest.newTestPanel(null,
			(skill, target) -> SkillPlan.of(graph, account, new QuestClassifier(graph, account), skill, target));

		CombatStats stats = new CombatStats(61, 70, 1, 10, 1, 1, 1);
		Map<Skill, Integer> skillLevels = new EnumMap<>(Skill.class);
		Map<Skill, Integer> skillXp = new EnumMap<>(Skill.class);
		skillLevels.put(Skill.ATTACK, 61);
		skillXp.put(Skill.ATTACK, (int) XpTable.xpFor(61));
		skillLevels.put(Skill.STRENGTH, 70);
		skillXp.put(Skill.STRENGTH, (int) XpTable.xpFor(70));
		skillLevels.put(Skill.COOKING, 42);
		skillXp.put(Skill.COOKING, (int) XpTable.xpFor(42));
		skillLevels.put(Skill.WOODCUTTING, 97);
		skillXp.put(Skill.WOODCUTTING, (int) XpTable.xpFor(97));

		panel.update(stats, SkillXp.of(skillLevels, skillXp), rules, null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});

		JComboBox<String> skillChoice = findSkillChoice(panel);
		assertNotNull("Skills tab must have skillChoice combo", skillChoice);
		JPanel skillsTabBody = (JPanel) skillChoice.getParent();
		JSpinner targetSpinner = findAll(skillsTabBody, JSpinner.class).get(0);

		// Attack starts at its HARD_CAP rule (65), not 50, so Safe to train shows immediately.
		assertEquals("Attack", skillChoice.getSelectedItem());
		assertEquals(65, targetSpinner.getValue());
		assertTrue("Safe to train row must show for Attack 61 -> 65",
			anyLabelContains(skillsTabBody, "Safe to train"));
		assertFalse("must not say already 61 Attack when cap is 65",
			anyLabelContains(skillsTabBody, "You are already 61 Attack"));

		// Switching to Strength updates target to its GOAL rule (80).
		SwingUtilities.invokeAndWait(() -> skillChoice.setSelectedItem("Strength"));
		assertEquals(80, targetSpinner.getValue());

		// Switching to Cooking (no rule, level 42) updates target to 42 + 5 = 47.
		SwingUtilities.invokeAndWait(() -> skillChoice.setSelectedItem("Cooking"));
		assertEquals(47, targetSpinner.getValue());

		// Switching to Woodcutting (no rule, level 97) updates target to 99 (capped).
		SwingUtilities.invokeAndWait(() -> skillChoice.setSelectedItem("Woodcutting"));
		assertEquals(99, targetSpinner.getValue());

		// Player can still type any level and live XP drops do not reset it.
		SwingUtilities.invokeAndWait(() -> targetSpinner.setValue(98));
		skillXp.put(Skill.WOODCUTTING, (int) XpTable.xpFor(97) + 100);
		panel.update(stats, SkillXp.of(skillLevels, skillXp), rules, null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});
		assertEquals("manually chosen target must survive XP updates", 98, targetSpinner.getValue());
	}

	@Test
	public void vitalsGoalButtonHiddenWithoutVitalsAndSendsMessageOnlyOnClick() throws Exception
	{
		QuestGraph graph = QuestGraph.load(GSON);
		List<BuildRule> rules = Collections.singletonList(
			BuildRule.local("Attack", BuildRule.HARD_CAP, 65, ""));
		Map<String, Integer> levels = new HashMap<>();
		levels.put("Attack", 61);
		Map<String, Long> xpMap = new HashMap<>();
		xpMap.put("Attack", XpTable.xpFor(61));
		PlayerState account = new PlayerState(levels, xpMap, new HashSet<>(), rules);

		CombatStats stats = combatStats(61, 1);
		Map<Skill, Integer> skillLevels = new EnumMap<>(Skill.class);
		Map<Skill, Integer> skillXp = new EnumMap<>(Skill.class);
		skillLevels.put(Skill.ATTACK, 61);
		skillXp.put(Skill.ATTACK, (int) XpTable.xpFor(61));

		// 1. Without Combat & Skilling Vitals installed: button is hidden.
		List<Object> postedAbsent = new ArrayList<>();
		QuestRoutePanel panelAbsent = BuildRulesEditorTest.newTestPanel(null,
			(skill, target) -> SkillPlan.of(graph, account, new QuestClassifier(graph, account), skill, target));
		panelAbsent.setVitalsGoalBridge(new VitalsGoalBridge(
			Collections::emptyList, p -> true, FakeVitalsPlugin.class.getName(), postedAbsent::add));
		panelAbsent.update(stats, SkillXp.of(skillLevels, skillXp), rules, null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});

		JPanel skillsBodyAbsent = (JPanel) findSkillChoice(panelAbsent).getParent();
		assertEquals("Set as Vitals goal button must be hidden when Vitals is not installed",
			null, findButtonContaining(skillsBodyAbsent, "Set as Vitals goal"));
		assertTrue("nothing may be sent without Vitals", postedAbsent.isEmpty());

		// 2. With Combat & Skilling Vitals installed: button is shown, nothing sent until click.
		List<Object> posted = new ArrayList<>();
		QuestRoutePanel panelPresent = BuildRulesEditorTest.newTestPanel(null,
			(skill, target) -> SkillPlan.of(graph, account, new QuestClassifier(graph, account), skill, target));
		panelPresent.setVitalsGoalBridge(new VitalsGoalBridge(
			() -> List.of(new FakeVitalsPlugin()), p -> true, FakeVitalsPlugin.class.getName(), posted::add));
		panelPresent.update(stats, SkillXp.of(skillLevels, skillXp), rules, null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});

		JPanel skillsBody = (JPanel) findSkillChoice(panelPresent).getParent();
		JButton vitalsBtn = findButtonContaining(skillsBody, "Set as Vitals goal");
		assertNotNull("Set as Vitals goal button must appear when Vitals is installed", vitalsBtn);
		assertTrue("nothing may be posted before the button is clicked", posted.isEmpty());

		SwingUtilities.invokeAndWait(vitalsBtn::doClick);
		assertEquals("clicking must post exactly one PluginMessage", 1, posted.size());
		PluginMessage msg = (PluginMessage) posted.get(0);
		assertEquals("combat-vitals", msg.getNamespace());
		assertEquals("goal", msg.getName());
		assertEquals("Attack", msg.getData().get("skill"));
		assertEquals(Integer.valueOf(65), msg.getData().get("level"));

		// Player types another level and clicks again -> sends the new level.
		JSpinner targetSpinner = findAll(skillsBody, JSpinner.class).get(0);
		SwingUtilities.invokeAndWait(() ->
		{
			targetSpinner.setValue(68);
			JButton btn = findButtonContaining(skillsBody, "Set as Vitals goal");
			assertNotNull(btn);
			btn.doClick();
		});
		assertEquals(2, posted.size());
		PluginMessage second = (PluginMessage) posted.get(1);
		assertEquals("Attack", second.getData().get("skill"));
		assertEquals(Integer.valueOf(68), second.getData().get("level"));
	}

	private static java.util.Set<String> completeAttackExcept(QuestGraph graph, String... keepNames)
	{
		java.util.Set<String> keep = new HashSet<>(Arrays.asList(keepNames));
		java.util.Set<String> done = new HashSet<>();
		for (QuestGraph.Quest q : graph.quests())
		{
			for (QuestGraph.Reward r : q.rewards())
			{
				if ("Attack".equalsIgnoreCase(r.skill()) && !keep.contains(q.name()))
				{
					done.add(q.name());
				}
			}
		}
		return done;
	}

	@Test
	public void attackAtCapWithQuestsListsQuestsVerdictsAndArithmeticBreakdown() throws Exception
	{
		QuestGraph graph = QuestGraph.load(GSON);
		// Remaining Attack quests total 4,825 + 3,000 + 2,812.4 + 3,075 + 3,000 + 2,000 = 18,712 (18.7k).
		java.util.Set<String> done = completeAttackExcept(graph,
			"Vampyre Slayer", "Death Plateau", "The Fremennik Trials",
			"Heroes' Quest", "Underground Pass", "Fairytale I - Growing Pains");
		List<BuildRule> rules = Collections.singletonList(
			BuildRule.local("Attack", BuildRule.HARD_CAP, 65, ""));

		// 494,254 - 44,600 = 449,654 XP (level 65): 44.6k - 18.7k = 25.9k.
		Map<String, Integer> lvls = new HashMap<>();
		lvls.put("Attack", 65);
		Map<String, Long> xps = new HashMap<>();
		xps.put("Attack", 449_654L);
		PlayerState account = new PlayerState(lvls, xps, done, rules);

		QuestRoutePanel panel = BuildRulesEditorTest.newTestPanel(null,
			(skill, target) -> SkillPlan.of(graph, account, new QuestClassifier(graph, account),
				skill, target, BuildRule.DEFAULT_XP_BUFFER));
		SwingUtilities.invokeAndWait(() -> {});

		Map<Skill, Integer> sLv = new EnumMap<>(Skill.class);
		Map<Skill, Integer> sXp = new EnumMap<>(Skill.class);
		sLv.put(Skill.ATTACK, 65);
		sXp.put(Skill.ATTACK, 449_654);
		panel.update(combatStats(65, 1), SkillXp.of(sLv, sXp), rules, null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});

		JComboBox<String> skillChoice = findSkillChoice(panel);
		JPanel skillsTabBody = (JPanel) skillChoice.getParent();
		JSpinner targetSpinner = findAll(skillsTabBody, JSpinner.class).get(0);
		SwingUtilities.invokeAndWait(() ->
		{
			skillChoice.setSelectedItem("Attack");
			targetSpinner.setValue(65);
		});

		assertFalse("must never say 'You are already 65 Attack' with an empty list",
			anyLabelContains(skillsTabBody, "You are already 65 Attack"));
		assertTrue("must show raw XP to safe limit (44.6k)", anyLabelContains(skillsTabBody, "44.6k"));
		assertTrue("must show subtracted quest XP (- 18.7k)", anyLabelContains(skillsTabBody, "- 18.7k"));
		assertTrue("must show resulting safe-to-train (= 25.9k)", anyLabelContains(skillsTabBody, "= 25.9k"));
		assertTrue("must explain this is what you can train by hand without losing quests",
			anyLabelContains(skillsTabBody, "by hand"));
		assertTrue("must list Ready quest Vampyre Slayer", anyLabelContains(skillsTabBody, "Vampyre Slayer"));
		assertTrue("must list Later quest Heroes' Quest", anyLabelContains(skillsTabBody, "Heroes' Quest"));
		assertTrue("must show per-quest verdict against safe limit",
			anyLabelContains(skillsTabBody, "494,254 safe (66 at 496,254)"));
		assertTrue("must show cumulative Ready verdict", anyLabelContains(skillsTabBody, "All ready:"));
	}

	@Test
	public void noQuestsGrantingSkillShowsRawSafeWithNoBreakdownLine() throws Exception
	{
		QuestGraph graph = QuestGraph.load(GSON);
		java.util.Set<String> done = completeAttackExcept(graph);
		List<BuildRule> rules = Collections.singletonList(
			BuildRule.local("Attack", BuildRule.HARD_CAP, 65, ""));
		Map<String, Integer> lvls = new HashMap<>();
		lvls.put("Attack", 65);
		Map<String, Long> xps = new HashMap<>();
		xps.put("Attack", 481_854L);
		PlayerState account = new PlayerState(lvls, xps, done, rules);

		QuestRoutePanel panel = BuildRulesEditorTest.newTestPanel(null,
			(skill, target) -> SkillPlan.of(graph, account, new QuestClassifier(graph, account),
				skill, target, BuildRule.DEFAULT_XP_BUFFER));
		SwingUtilities.invokeAndWait(() -> {});

		Map<Skill, Integer> sLv = new EnumMap<>(Skill.class);
		Map<Skill, Integer> sXp = new EnumMap<>(Skill.class);
		sLv.put(Skill.ATTACK, 65);
		sXp.put(Skill.ATTACK, 481_854);
		panel.update(combatStats(65, 1), SkillXp.of(sLv, sXp), rules, null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});

		JComboBox<String> skillChoice = findSkillChoice(panel);
		JPanel skillsTabBody = (JPanel) skillChoice.getParent();
		JSpinner targetSpinner = findAll(skillsTabBody, JSpinner.class).get(0);
		SwingUtilities.invokeAndWait(() ->
		{
			skillChoice.setSelectedItem("Attack");
			targetSpinner.setValue(65);
		});

		assertTrue("Safe to train must equal overlay figure 12.4k", anyLabelContains(skillsTabBody, "12.4k"));
		assertFalse("No breakdown subtraction line when no quests grant the skill",
			anyLabelContains(skillsTabBody, "From these quests"));
		assertFalse("No '- ' breakdown line when no quests grant the skill",
			anyLabelContains(skillsTabBody, "= 12.4k"));
	}

	@Test
	public void questXpAloneExceedsSafeLimitNamesCrossingQuestAndFlagsCumulativeOverCap() throws Exception
	{
		QuestGraph graph = QuestGraph.load(GSON);
		java.util.Set<String> done = completeAttackExcept(graph,
			"Vampyre Slayer", "Death Plateau", "The Fremennik Trials");
		List<BuildRule> rules = Collections.singletonList(
			BuildRule.local("Attack", BuildRule.HARD_CAP, 65, ""));
		Map<String, Integer> lvls = new HashMap<>();
		lvls.put("Attack", 65);
		Map<String, Long> xps = new HashMap<>();
		// 491,000 + Vampyre Slayer (4,825) = 495,825 (inside buffer, crosses safeLimit 494,254).
		// All three Ready together = +10,637 -> 501,637 (level 66: over cap!).
		xps.put("Attack", 491_000L);
		PlayerState account = new PlayerState(lvls, xps, done, rules);

		QuestRoutePanel panel = BuildRulesEditorTest.newTestPanel(null,
			(skill, target) -> SkillPlan.of(graph, account, new QuestClassifier(graph, account),
				skill, target, BuildRule.DEFAULT_XP_BUFFER));
		SwingUtilities.invokeAndWait(() -> {});

		Map<Skill, Integer> sLv = new EnumMap<>(Skill.class);
		Map<Skill, Integer> sXp = new EnumMap<>(Skill.class);
		sLv.put(Skill.ATTACK, 65);
		sXp.put(Skill.ATTACK, 491_000);
		panel.update(combatStats(65, 1), SkillXp.of(sLv, sXp), rules, null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});

		JComboBox<String> skillChoice = findSkillChoice(panel);
		JPanel skillsTabBody = (JPanel) skillChoice.getParent();
		JSpinner targetSpinner = findAll(skillsTabBody, JSpinner.class).get(0);
		SwingUtilities.invokeAndWait(() ->
		{
			skillChoice.setSelectedItem("Attack");
			targetSpinner.setValue(65);
		});

		boolean namedInRed = false;
		boolean cumulativeRed = false;
		for (JLabel label : findAll(skillsTabBody, JLabel.class))
		{
			String t = label.getText();
			if (t == null)
			{
				continue;
			}
			if (t.contains("Vampyre Slayer") && t.contains("Quests will take you past 65")
				&& ColorScheme.PROGRESS_ERROR_COLOR.equals(label.getForeground()))
			{
				namedInRed = true;
			}
			if (t.contains("All ready:") && t.contains("would take you to 66: over your cap")
				&& ColorScheme.PROGRESS_ERROR_COLOR.equals(label.getForeground()))
			{
				cumulativeRed = true;
			}
		}
		assertTrue("red warning must name Vampyre Slayer as crossing safe limit", namedInRed);
		assertTrue("cumulative Ready quests crossing cap must be flagged red", cumulativeRed);
	}

	@Test
	public void perQuestRowColorMatchesNormalAmberWithWarningAndRed() throws Exception
	{
		QuestGraph graph = QuestGraph.load(GSON);
		// Attack 65 at 491,200 XP, cap 65, buffer 2,000 -> safeLimit 494,254, 66 at 496,254:
		// - Death Plateau (+3,000 -> 494,200): under safe limit -> NORMAL
		// - Vampyre Slayer (+4,825 -> 496,025): past safe limit only (1,771 over) -> AMBER + warning + tooltip
		// - Heroes' Quest (+3,075 -> 494,275, Later with blockers): past safe limit (21 over) -> AMBER + warning + combined tooltip
		// - Waterfall Quest (+13,750 -> 504,950): up to level 66 -> RED
		java.util.Set<String> done = completeAttackExcept(graph,
			"Death Plateau", "Vampyre Slayer", "Heroes' Quest", "Waterfall Quest");
		List<BuildRule> rules = Collections.singletonList(
			BuildRule.local("Attack", BuildRule.HARD_CAP, 65, ""));
		Map<String, Integer> lvls = new HashMap<>();
		lvls.put("Attack", 65);
		Map<String, Long> xps = new HashMap<>();
		xps.put("Attack", 491_200L);
		PlayerState account = new PlayerState(lvls, xps, done, rules);

		QuestRoutePanel panel = BuildRulesEditorTest.newTestPanel(null,
			(skill, target) -> SkillPlan.of(graph, account, new QuestClassifier(graph, account),
				skill, target, BuildRule.DEFAULT_XP_BUFFER));
		SwingUtilities.invokeAndWait(() -> {});

		Map<Skill, Integer> sLv = new EnumMap<>(Skill.class);
		Map<Skill, Integer> sXp = new EnumMap<>(Skill.class);
		sLv.put(Skill.ATTACK, 65);
		sXp.put(Skill.ATTACK, 491_200);
		panel.update(combatStats(65, 1), SkillXp.of(sLv, sXp), rules, null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});

		JComboBox<String> skillChoice = findSkillChoice(panel);
		JPanel skillsTabBody = (JPanel) skillChoice.getParent();
		JSpinner targetSpinner = findAll(skillsTabBody, JSpinner.class).get(0);
		SwingUtilities.invokeAndWait(() ->
		{
			skillChoice.setSelectedItem("Attack");
			targetSpinner.setValue(65);
		});

		JLabel deathXp = null;
		JLabel deathVerdict = null;
		JLabel vampyreName = null;
		JLabel vampyreXp = null;
		JLabel vampyreVerdict = null;
		JLabel heroesVerdict = null;
		JLabel waterfallXp = null;
		JLabel waterfallVerdict = null;
		for (JLabel label : findAll(skillsTabBody, JLabel.class))
		{
			String t = label.getText();
			if (t == null)
			{
				continue;
			}
			if ("+3,000".equals(t))
			{
				deathXp = label;
			}
			else if (t.contains("+3,000 Attack") && t.contains("494,200"))
			{
				deathVerdict = label;
			}
			else if ("Vampyre Slayer".equals(t))
			{
				vampyreName = label;
			}
			else if ("+4,825".equals(t))
			{
				vampyreXp = label;
			}
			else if (t.contains("+4,825 Attack") && t.contains("496,025"))
			{
				vampyreVerdict = label;
			}
			else if (t.contains("+3,075 Attack") && t.contains("494,275"))
			{
				heroesVerdict = label;
			}
			else if ("+13.8k".equals(t))
			{
				waterfallXp = label;
			}
			else if (t.contains("+13,750 Attack") && t.contains("would take you to 66"))
			{
				waterfallVerdict = label;
			}
		}

		// Under safe limit -> NORMAL (LIGHT_GRAY_COLOR), no over-limit warning.
		assertNotNull("Death Plateau XP label must render", deathXp);
		assertNotNull("Death Plateau verdict must render", deathVerdict);
		assertEquals(ColorScheme.LIGHT_GRAY_COLOR, deathXp.getForeground());
		assertEquals(ColorScheme.LIGHT_GRAY_COLOR, deathVerdict.getForeground());
		assertFalse(deathVerdict.getText().contains("Takes you past your safe limit"));

		// Past safe limit only (Ready) -> AMBER (PROGRESS_INPROGRESS_COLOR) + visible warning + tooltip.
		assertNotNull("Vampyre Slayer name label must render", vampyreName);
		assertNotNull("Vampyre Slayer XP label must render", vampyreXp);
		assertNotNull("Vampyre Slayer verdict must render", vampyreVerdict);
		assertEquals(ColorScheme.PROGRESS_INPROGRESS_COLOR, vampyreXp.getForeground());
		assertEquals(ColorScheme.PROGRESS_INPROGRESS_COLOR, vampyreVerdict.getForeground());
		String vampWarn = "Takes you past your safe limit (1,771 XP over)";
		assertTrue("amber row must show visible warning text", vampyreVerdict.getText().contains(vampWarn));
		assertNotNull("amber quest name must carry warning tooltip", vampyreName.getToolTipText());
		assertTrue(vampyreName.getToolTipText().contains(vampWarn));
		assertNotNull("amber XP label must carry warning tooltip", vampyreXp.getToolTipText());
		assertTrue(vampyreXp.getToolTipText().contains(vampWarn));
		assertNotNull("amber verdict must carry warning tooltip", vampyreVerdict.getToolTipText());
		assertTrue(vampyreVerdict.getToolTipText().contains(vampWarn));

		// Past safe limit only (Later, with blockers) -> AMBER + combined warning & blocker tooltip.
		assertNotNull("Heroes' Quest verdict must render", heroesVerdict);
		assertEquals(ColorScheme.PROGRESS_INPROGRESS_COLOR, heroesVerdict.getForeground());
		String heroesWarn = "Takes you past your safe limit (21 XP over)";
		assertTrue(heroesVerdict.getText().contains(heroesWarn));
		assertNotNull(heroesVerdict.getToolTipText());
		assertTrue(heroesVerdict.getToolTipText().contains(heroesWarn));
		assertTrue("blocker tooltip must remain intact alongside safe-limit warning",
			heroesVerdict.getToolTipText().contains("Heroes' Quest"));

		// Up a level past cap -> RED (PROGRESS_ERROR_COLOR).
		assertNotNull("Waterfall Quest XP label must render", waterfallXp);
		assertNotNull("Waterfall Quest verdict must render", waterfallVerdict);
		assertEquals(ColorScheme.PROGRESS_ERROR_COLOR, waterfallXp.getForeground());
		assertEquals(ColorScheme.PROGRESS_ERROR_COLOR, waterfallVerdict.getForeground());
		assertTrue(waterfallVerdict.getText().contains("would take you to 66: over your cap"));
	}

	@Test
	public void sidebarCombatCostHidesCappedSkillsAndShowsSingleLineWhenAllCapped() throws Exception
	{
		QuestRoutePanel panel = BuildRulesEditorTest.newTestPanel(null, null);
		SwingUtilities.invokeAndWait(() -> {});

		CombatStats stats = new CombatStats(65, 65, 20, 65, 50, 50, 43);
		Map<Skill, Integer> lv = new EnumMap<>(Skill.class);
		Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
		for (Skill s : CombatStats.COMBAT_SKILLS)
		{
			lv.put(s, stats.get(s));
			xp.put(s, (int) XpTable.xpFor(stats.get(s)));
		}
		SkillXp skillXp = SkillXp.of(lv, xp);

		// Attack capped at 65 -> Attack 66 must not appear in Combat tab's cost block.
		List<BuildRule> attackCap = Collections.singletonList(
			BuildRule.local("Attack", BuildRule.HARD_CAP, 65, ""));
		panel.update(stats, skillXp, attackCap, null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});
		assertFalse("capped Attack 66 must be hidden in sidebar cost block",
			anyLabelContains(panel, "Attack 66"));
		assertFalse("blocked steps must no longer render 'blocked:' rows",
			anyLabelContains(panel, "blocked:"));
		assertTrue("uncapped Strength 66 must still appear",
			anyLabelContains(panel, "Strength 66"));

		// Every combat skill capped -> single-line message.
		List<BuildRule> allCapped = Arrays.asList(
			BuildRule.local("Attack", BuildRule.HARD_CAP, 65, ""),
			BuildRule.local("Strength", BuildRule.HARD_CAP, 65, ""),
			BuildRule.local("Defence", BuildRule.HARD_CAP, 20, ""),
			BuildRule.local("Hitpoints", BuildRule.HARD_CAP, 65, ""),
			BuildRule.local("Ranged", BuildRule.HARD_CAP, 50, ""),
			BuildRule.local("Magic", BuildRule.HARD_CAP, 50, ""),
			BuildRule.local("Prayer", BuildRule.HARD_CAP, 43, ""));
		panel.update(stats, skillXp, allCapped, null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});
		assertTrue("all capped must show single-line message",
			anyLabelContains(panel, "Next combat level needs a capped skill"));
	}

	@Test
	public void combatTabRebuildsAfterLogoutAndRelogWithIdenticalInputs() throws Exception
	{
		QuestRoutePanel panel = BuildRulesEditorTest.newTestPanel(null, null);
		SwingUtilities.invokeAndWait(() -> {});

		CombatStats stats = new CombatStats(65, 65, 20, 65, 50, 50, 43);
		Map<Skill, Integer> lv = new EnumMap<>(Skill.class);
		Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
		for (Skill s : CombatStats.COMBAT_SKILLS)
		{
			lv.put(s, stats.get(s));
			xp.put(s, (int) XpTable.xpFor(stats.get(s)));
		}
		SkillXp skillXp = SkillXp.of(lv, xp);
		List<BuildRule> rules = Collections.singletonList(
			BuildRule.local("Attack", BuildRule.HARD_CAP, 65, ""));

		panel.update(stats, skillXp, rules, null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});
		assertFalse(anyLabelContains(panel, "Log in to see your levels"));

		panel.showLoggedOut();
		SwingUtilities.invokeAndWait(() -> {});
		assertTrue(anyLabelContains(panel, "Log in to see your levels"));

		// Same inputs as before logout: the render cache must not swallow them.
		panel.update(stats, skillXp, rules, null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});
		assertFalse("Combat tab must leave the logged-out message after relog",
			anyLabelContains(panel, "Log in to see your levels"));
		assertTrue(anyLabelContains(panel, "Strength 66"));
	}

	private static final String QUESTS_LOGGED_OUT = "Log in to judge your quests.";
	private static final String ITEMS_LOGGED_OUT = "Log in to check your bank.";
	private static final String SKILLS_LOGGED_OUT = "Log in, and Quest Route will price this out.";
	private static final String COMBAT_LOGGED_OUT = "Log in to see your levels.";

	/**
	 * One logged-in set of inputs, reused verbatim before logout and after relog,
	 * so every render-skip cache sees an identical signature the second time.
	 * The skill planner answers null while loggedIn is false, like the real one.
	 */
	private static final class Session
	{
		final AtomicBoolean loggedIn = new AtomicBoolean(true);
		final QuestRoutePanel panel;
		final CombatStats stats = new CombatStats(65, 65, 20, 65, 50, 50, 43);
		final SkillXp skillXp;
		final List<BuildRule> rules = Collections.singletonList(
			BuildRule.local("Attack", BuildRule.HARD_CAP, 65, ""));
		final QuestVerdicts verdicts;
		final QuestItems items;

		Session() throws Exception
		{
			QuestGraph graph = QuestGraph.load(GSON);
			Map<String, Integer> levels = new HashMap<>();
			Map<String, Long> xpMap = new HashMap<>();
			Map<Skill, Integer> lv = new EnumMap<>(Skill.class);
			Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
			for (Skill s : CombatStats.COMBAT_SKILLS)
			{
				levels.put(s.getName(), stats.get(s));
				xpMap.put(s.getName(), XpTable.xpFor(stats.get(s)));
				lv.put(s, stats.get(s));
				xp.put(s, (int) XpTable.xpFor(stats.get(s)));
			}
			skillXp = SkillXp.of(lv, xp);
			PlayerState account = new PlayerState(levels, xpMap, new HashSet<>(), rules);
			verdicts = QuestVerdicts.of(graph, account);
			items = QuestItems.of(graph, account, Collections.<String, Long>emptyMap(), true);
			panel = BuildRulesEditorTest.newTestPanel(null, (skill, target) -> loggedIn.get()
				? SkillPlan.of(graph, account, new QuestClassifier(graph, account), skill, target)
				: null);
		}

		void login() throws Exception
		{
			loggedIn.set(true);
			panel.update(stats, skillXp, rules, verdicts, items, null, null, null);
			SwingUtilities.invokeAndWait(() -> {});
		}

		void logout() throws Exception
		{
			loggedIn.set(false);
			panel.showLoggedOut();
			SwingUtilities.invokeAndWait(() -> {});
		}
	}

	private static void assertTabSurvivesRelog(String loggedOutText) throws Exception
	{
		Session s = new Session();
		SwingUtilities.invokeAndWait(() -> {});

		s.login();
		assertFalse("logged in, tab must not show: " + loggedOutText,
			anyLabelContains(s.panel, loggedOutText));

		s.logout();
		assertTrue("logged out, tab must show: " + loggedOutText,
			anyLabelContains(s.panel, loggedOutText));

		// Identical inputs to the first login: no cache may swallow them.
		s.login();
		assertFalse("after relog with identical inputs, tab must leave: " + loggedOutText,
			anyLabelContains(s.panel, loggedOutText));
	}

	@Test
	public void combatTabLeavesLoggedOutLineAfterRelogWithSharedFixture() throws Exception
	{
		assertTabSurvivesRelog(COMBAT_LOGGED_OUT);
	}

	@Test
	public void questsTabRebuildsAfterLogoutAndRelogWithIdenticalInputs() throws Exception
	{
		assertTabSurvivesRelog(QUESTS_LOGGED_OUT);
	}

	@Test
	public void itemsTabRebuildsAfterLogoutAndRelogWithIdenticalInputs() throws Exception
	{
		assertTabSurvivesRelog(ITEMS_LOGGED_OUT);
	}

	@Test
	public void skillsTabRebuildsAfterLogoutAndRelogWithIdenticalInputs() throws Exception
	{
		assertTabSurvivesRelog(SKILLS_LOGGED_OUT);
	}

	/**
	 * Every render-skip cache is a private field named last*Signature. This
	 * finds them by reflection (test code only), proves a normal render fills
	 * each one, then proves showLoggedOut empties each one. A new cache added
	 * without a reset in showLoggedOut makes this fail.
	 */
	@Test
	public void showLoggedOutNullsEveryLastSignatureField() throws Exception
	{
		List<java.lang.reflect.Field> caches = new ArrayList<>();
		for (java.lang.reflect.Field f : QuestRoutePanel.class.getDeclaredFields())
		{
			if (f.getName().startsWith("last") && f.getName().endsWith("Signature"))
			{
				f.setAccessible(true);
				caches.add(f);
			}
		}
		assertFalse("expected at least one last*Signature field", caches.isEmpty());

		Session s = new Session();
		SwingUtilities.invokeAndWait(() -> {});
		s.login();
		for (java.lang.reflect.Field f : caches)
		{
			assertNotNull(f.getName() + " must be filled by a logged-in render, or this test proves nothing",
				f.get(s.panel));
		}

		s.logout();
		for (java.lang.reflect.Field f : caches)
		{
			assertEquals(f.getName() + " must be null after showLoggedOut", null, f.get(s.panel));
		}
	}

	@Test
	public void questSearchMatchesRewardShowsGivesLineAndDoesNotDuplicateRows() throws Exception
	{
		QuestGraph graph = GSON.fromJson("{\"version\":12,\"quests\":["
			+ "{\"id\":202,\"slug\":\"the_final_dawn\",\"name\":\"The Final Dawn\","
			+ "\"item_rewards\":[{\"name\":\"Potato sack\",\"kind\":\"item\",\"note\":\"head slot\"}]},"
			+ "{\"id\":1,\"slug\":\"cooks_assistant\",\"name\":\"Cook's Assistant\","
			+ "\"item_rewards\":[]},"
			+ "{\"id\":2,\"slug\":\"shadow_sword\",\"name\":\"Shadow Sword\","
			+ "\"item_rewards\":[]},"
			+ "{\"id\":3,\"slug\":\"curse_of_the_empty_lord\",\"name\":\"Curse of the Empty Lord\","
			+ "\"item_rewards\":[{\"name\":\"Shadow Sword\",\"kind\":\"item\"}]},"
			+ "{\"id\":4,\"slug\":\"dwarf_cannon\",\"name\":\"Dwarf Cannon\","
			+ "\"item_rewards\":[{\"name\":\"Dwarf Cannon\",\"kind\":\"unlock\"}]}"
			+ "],\"diary_tasks\":[]}", QuestGraph.class);

		PlayerState account = new PlayerState(new HashMap<>(), new HashMap<>(), new HashSet<>(), Collections.emptyList());
		QuestVerdicts verdicts = QuestVerdicts.of(graph, account);

		QuestRoutePanel panel = BuildRulesEditorTest.newTestPanel(null, null);
		panel.update(combatStats(1, 1), SkillXp.of(new EnumMap<>(Skill.class), new EnumMap<>(Skill.class)),
			Collections.emptyList(), verdicts, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});

		JTextField questSearch = findQuestSearch(panel);
		assertNotNull("Quests tab must have questSearch field", questSearch);
		Container questsTab = questSearch.getParent();

		// Empty search behaves as before: no "Gives:" lines shown.
		assertFalse("empty search must not render Gives: notes", anyLabelContains(questsTab, "Gives:"));
		assertTrue("empty search lists The Final Dawn", anyLabelContains(questsTab, "The Final Dawn"));

		// Reward match shows quest + one-line "Gives: Potato sack" note and excludes non-matching quests.
		SwingUtilities.invokeAndWait(() -> questSearch.setText("  potato sack "));
		assertTrue("potato sack search must show The Final Dawn", anyLabelContains(questsTab, "The Final Dawn"));
		assertTrue("potato sack search must show Gives: Potato sack", anyLabelContains(questsTab, "Gives: Potato sack"));
		assertFalse("potato sack search must not show Cook's Assistant", anyLabelContains(questsTab, "Cook's Assistant"));

		// Item reward name equal to another quest's name does not duplicate rows.
		SwingUtilities.invokeAndWait(() -> questSearch.setText("shadow sword"));
		assertEquals("Shadow Sword quest must appear once", 1, countExactLabels(questsTab, "Shadow Sword"));
		assertEquals("Curse of the Empty Lord must appear once", 1, countExactLabels(questsTab, "Curse of the Empty Lord"));
		assertEquals("Gives: Shadow Sword must appear once", 1, countLabelsContaining(questsTab, "Gives: Shadow Sword"));

		// Quest whose own name and reward both match still renders one row.
		SwingUtilities.invokeAndWait(() -> questSearch.setText("dwarf cannon"));
		assertEquals("Dwarf Cannon must appear once", 1, countExactLabels(questsTab, "Dwarf Cannon"));
		assertEquals("Gives: Dwarf Cannon must appear once", 1, countLabelsContaining(questsTab, "Gives: Dwarf Cannon"));

		// No-match query gives empty results with message and no exception.
		SwingUtilities.invokeAndWait(() -> questSearch.setText("not_a_real_reward_xyz"));
		assertTrue("no-match search must show empty message", anyLabelContains(questsTab, "No quest matches that."));
		assertFalse("no-match search must not show Gives:", anyLabelContains(questsTab, "Gives:"));

		// Clearing search restores empty-search behavior with no Gives: lines.
		SwingUtilities.invokeAndWait(() -> questSearch.setText(""));
		assertFalse("cleared search must not show Gives:", anyLabelContains(questsTab, "Gives:"));
		assertTrue("cleared search restores Cook's Assistant", anyLabelContains(questsTab, "Cook's Assistant"));
	}

	private static JTextField findQuestSearch(Container root)
	{
		for (JTextField field : findAll(root, JTextField.class))
		{
			String tip = field.getToolTipText();
			if (tip != null && tip.toLowerCase().contains("filter the quests"))
			{
				return field;
			}
		}
		return null;
	}

	private static int countExactLabels(Container root, String exact)
	{
		int count = 0;
		for (String text : allLabelTexts(root))
		{
			if (exact.equals(text))
			{
				count++;
			}
		}
		return count;
	}

	private static int countLabelsContaining(Container root, String needle)
	{
		int count = 0;
		for (String text : allLabelTexts(root))
		{
			if (text.contains(needle))
			{
				count++;
			}
		}
		return count;
	}

	@SuppressWarnings("unchecked")
	private static JComboBox<String> findSkillChoice(Container root)
	{
		for (JComboBox<?> combo : findAll(root, JComboBox.class))
		{
			if (combo.getItemCount() >= 20 && "Attack".equals(combo.getItemAt(0)))
			{
				return (JComboBox<String>) combo;
			}
		}
		return null;
	}

	private static boolean hasLabelWithIcon(Container root)
	{
		for (JLabel label : findAll(root, JLabel.class))
		{
			if (label.getIcon() != null)
			{
				return true;
			}
		}
		return false;
	}
}
