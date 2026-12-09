package com.vinnyvangogh.questroute;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JSpinner;
import javax.swing.SwingUtilities;
import net.runelite.api.Skill;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link BuildRulesEditor} and its survival across Combat tab rebuilds.
 */
public class BuildRulesEditorTest
{
	static final class MemoryBuildRules extends LocalBuildRules
	{
		private List<BuildRule> rules = new ArrayList<>();

		MemoryBuildRules()
		{
			super(null, null);
		}

		@Override
		synchronized List<BuildRule> all()
		{
			return new ArrayList<>(rules);
		}

		@Override
		synchronized List<BuildRule> set(String skill, String type, int value, String note)
		{
			rules = BuildRuleCodec.set(rules, skill, type, value, note);
			return all();
		}

		@Override
		synchronized List<BuildRule> clear(String skill)
		{
			rules = BuildRuleCodec.clear(rules, skill);
			return all();
		}

		@Override
		synchronized List<BuildRule> replaceAll(List<BuildRule> next)
		{
			rules = next == null ? new ArrayList<>() : new ArrayList<>(next);
			return all();
		}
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

	private static JButton findButton(Container root, String text)
	{
		for (JButton b : findAll(root, JButton.class))
		{
			if (text.equals(b.getText()))
			{
				return b;
			}
		}
		return null;
	}

	private static CombatStats statsWith(int attack, int strength, int defence)
	{
		return new CombatStats(attack, strength, defence, 10, 1, 1, 1);
	}

	private static SkillXp xpWith(int attackLevel, int attackXp)
	{
		Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
		levels.put(Skill.ATTACK, attackLevel);
		xp.put(Skill.ATTACK, attackXp);
		return SkillXp.of(levels, xp);
	}

	static QuestRoutePanel newTestPanel(LocalBuildRules store,
		java.util.function.BiFunction<String, Integer, SkillPlan> planner)
	{
		return new QuestRoutePanel(
			null,
			new QuestRouteConfig() {},
			null,
			null,
			planner,
			null,
			null,
			() -> false,
			s -> null,
			s -> null,
			() -> null,
			() -> {},
			() -> {},
			() -> false,
			new ShopItemSkips(),
			Collections::emptyList,
			null,
			store,
			() -> {});
	}

	@Test
	public void hardCapGoalSoftCapAndNoXpEnableSpinnerAndSaveCorrectly()
	{
		MemoryBuildRules store = new MemoryBuildRules();
		List<List<BuildRule>> callbacks = new ArrayList<>();
		BuildRulesEditor editor = new BuildRulesEditor(store, callbacks::add);

		List<JComboBox> combos = findAll(editor, JComboBox.class);
		assertEquals(2, combos.size());
		JComboBox<?> skillBox = combos.get(0);
		JComboBox<?> typeBox = combos.get(1);
		JSpinner levelField = findAll(editor, JSpinner.class).get(0);
		JButton save = findButton(editor, "Save rule");
		assertNotNull(save);

		// Default is NO_XP -> spinner disabled.
		assertEquals(BuildRule.NO_XP, typeBox.getSelectedItem());
		assertFalse("NO_XP must disable the level spinner", levelField.isEnabled());

		// Select HARD_CAP ("Stop at level"), set level 40, Save.
		skillBox.setSelectedItem("Defence");
		typeBox.setSelectedItem(BuildRule.HARD_CAP);
		assertEquals(BuildRule.HARD_CAP, typeBox.getSelectedItem());
		assertTrue("HARD_CAP must enable the level spinner", levelField.isEnabled());
		levelField.setValue(40);
		save.doClick();

		List<BuildRule> saved = store.all();
		assertEquals(1, saved.size());
		assertEquals("Defence", saved.get(0).skillName());
		assertEquals(BuildRule.HARD_CAP, saved.get(0).type());
		assertEquals(40, saved.get(0).value());
		editor.refresh();
		assertEquals("refresh must keep HARD_CAP selected", BuildRule.HARD_CAP, typeBox.getSelectedItem());
		assertEquals("refresh must keep Defence selected", "Defence", skillBox.getSelectedItem());
		assertEquals("refresh must keep level 40", 40, levelField.getValue());
		assertTrue("refresh must keep spinner enabled for HARD_CAP", levelField.isEnabled());

		// Select GOAL, set level 65, Save, refresh.
		skillBox.setSelectedItem("Attack");
		typeBox.setSelectedItem(BuildRule.GOAL);
		assertTrue("GOAL must enable the level spinner", levelField.isEnabled());
		levelField.setValue(65);
		save.doClick();
		BuildRule goal = store.all().stream()
			.filter(r -> "Attack".equals(r.skillName())).findFirst().orElse(null);
		assertNotNull(goal);
		assertEquals(BuildRule.GOAL, goal.type());
		assertEquals(65, goal.value());
		editor.refresh();
		assertEquals("refresh must keep GOAL selected", BuildRule.GOAL, typeBox.getSelectedItem());
		assertTrue("refresh must keep spinner enabled for GOAL", levelField.isEnabled());

		// Select SOFT_CAP ("Warn only"): carries no level, spinner disabled, saves SOFT_CAP with value 0.
		skillBox.setSelectedItem("Prayer");
		typeBox.setSelectedItem(BuildRule.SOFT_CAP);
		assertFalse("SOFT_CAP carries no level, spinner must be disabled", levelField.isEnabled());
		save.doClick();
		BuildRule soft = store.all().stream()
			.filter(r -> "Prayer".equals(r.skillName())).findFirst().orElse(null);
		assertNotNull(soft);
		assertEquals(BuildRule.SOFT_CAP, soft.type());
		assertEquals(0, soft.value());
		editor.refresh();
		assertEquals("refresh must keep SOFT_CAP selected", BuildRule.SOFT_CAP, typeBox.getSelectedItem());
		assertFalse("refresh must keep spinner disabled for SOFT_CAP", levelField.isEnabled());

		// Back to NO_XP: spinner disabled.
		typeBox.setSelectedItem(BuildRule.NO_XP);
		assertFalse(levelField.isEnabled());
		editor.refresh();
		assertEquals(BuildRule.NO_XP, typeBox.getSelectedItem());
		assertFalse(levelField.isEnabled());
	}

	@Test
	public void combatTabRebuildOnXpChangePreservesEditorInstanceAndSelections() throws Exception
	{
		MemoryBuildRules store = new MemoryBuildRules();
		QuestRoutePanel panel = newTestPanel(store, null);

		CombatStats stats = statsWith(50, 50, 1);
		SkillXp xp1 = xpWith(50, (int) XpTable.xpFor(50));
		SkillXp xp2 = xpWith(50, (int) XpTable.xpFor(50) + 120);

		panel.update(stats, xp1, Collections.emptyList(), null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});

		List<BuildRulesEditor> editorsBefore = findAll(panel, BuildRulesEditor.class);
		assertEquals("panel must render one BuildRulesEditor", 1, editorsBefore.size());
		BuildRulesEditor editorBefore = editorsBefore.get(0);

		List<JComboBox> combos = findAll(editorBefore, JComboBox.class);
		JComboBox<?> skillBox = combos.get(0);
		JComboBox<?> typeBox = combos.get(1);
		JSpinner levelField = findAll(editorBefore, JSpinner.class).get(0);

		AtomicInteger hierarchyDetaches = new AtomicInteger();
		typeBox.addHierarchyListener(e ->
		{
			if (typeBox.getParent() == null || !typeBox.isVisible())
			{
				hierarchyDetaches.incrementAndGet();
			}
		});

		SwingUtilities.invokeAndWait(() ->
		{
			skillBox.setSelectedItem("Defence");
			typeBox.setSelectedItem(BuildRule.HARD_CAP);
			levelField.setValue(40);
		});

		// Push an XP update while the player is mid-edit: combatSignature changes.
		panel.update(stats, xp2, Collections.emptyList(), null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});

		List<BuildRulesEditor> editorsAfter = findAll(panel, BuildRulesEditor.class);
		assertEquals(1, editorsAfter.size());
		assertSame("Combat tab rebuild must keep the exact same BuildRulesEditor instance",
			editorBefore, editorsAfter.get(0));
		assertEquals("skill dropdown must keep Defence across rebuild",
			"Defence", skillBox.getSelectedItem());
		assertEquals("rule dropdown must keep Stop at level (HARD_CAP) across rebuild",
			BuildRule.HARD_CAP, typeBox.getSelectedItem());
		assertEquals("level spinner must keep 40 across rebuild",
			40, levelField.getValue());
		assertTrue("level spinner must remain enabled across rebuild",
			levelField.isEnabled());
		assertEquals("editor must stay attached and visible during rebuild so open popups are not killed",
			0, hierarchyDetaches.get());
	}

	@Test
	public void savedStatusTextIsPlainCompleteNoDoubleDashAndWrapsWithinSidebar()
	{
		MemoryBuildRules store = new MemoryBuildRules();
		BuildRulesEditor editor = new BuildRulesEditor(store, r -> {});
		editor.setSize(209, 200);
		editor.doLayout();

		List<JComboBox> combos = findAll(editor, JComboBox.class);
		JComboBox<?> skillBox = combos.get(0);
		JComboBox<?> typeBox = combos.get(1);
		JSpinner levelField = findAll(editor, JSpinner.class).get(0);
		JButton save = findButton(editor, "Save rule");
		JButton remove = findButton(editor, "Remove");
		assertNotNull(save);
		assertNotNull(remove);

		// Last JLabel in editor is the status label.
		List<JLabel> labels = findAll(editor, JLabel.class);
		JLabel status = labels.get(labels.size() - 1);

		// HARD_CAP: Saved: Attack stops at 65
		skillBox.setSelectedItem("Attack");
		typeBox.setSelectedItem(BuildRule.HARD_CAP);
		levelField.setValue(65);
		save.doClick();
		String text = status.getText();
		assertTrue("status must say 'Saved: Attack stops at 65', got: " + text,
			text.contains("Saved: Attack stops at 65"));
		assertFalse("status must not contain '--': " + text, text.contains("--"));
		assertTrue("status preferred width (" + status.getPreferredSize().width
				+ ") must fit inside 209px sidebar width",
			status.getPreferredSize().width <= 209);

		// NO_XP: Saved: Attack never trains
		typeBox.setSelectedItem(BuildRule.NO_XP);
		save.doClick();
		text = status.getText();
		assertTrue("status must say 'Saved: Attack never trains', got: " + text,
			text.contains("Saved: Attack never trains"));
		assertFalse("status must not contain '--': " + text, text.contains("--"));

		// GOAL: Saved: Construction goal 83 (long skill name must still fit/wrap within sidebar)
		skillBox.setSelectedItem("Construction");
		typeBox.setSelectedItem(BuildRule.GOAL);
		levelField.setValue(83);
		save.doClick();
		text = status.getText();
		assertTrue("status must say 'Saved: Construction goal 83', got: " + text,
			text.contains("Saved: Construction goal 83"));
		assertFalse("status must not contain '--': " + text, text.contains("--"));
		assertTrue("long skill status preferred width (" + status.getPreferredSize().width
				+ ") must fit inside 209px sidebar width",
			status.getPreferredSize().width <= 209);

		// SOFT_CAP: Saved: Prayer warns only
		skillBox.setSelectedItem("Prayer");
		typeBox.setSelectedItem(BuildRule.SOFT_CAP);
		save.doClick();
		text = status.getText();
		assertTrue("status must say 'Saved: Prayer warns only', got: " + text,
			text.contains("Saved: Prayer warns only"));
		assertFalse("status must not contain '--': " + text, text.contains("--"));

		// Remove: Removed: Prayer (no '--')
		remove.doClick();
		text = status.getText();
		assertTrue("status must say 'Removed: Prayer', got: " + text,
			text.contains("Removed: Prayer"));
		assertFalse("status must not contain '--': " + text, text.contains("--"));
	}
}
