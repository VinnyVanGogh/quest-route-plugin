package com.vinnyvangogh.questroute;

import java.awt.*;
import java.text.ParseException;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;
import net.runelite.api.Skill;
import net.runelite.client.ui.ColorScheme;
import static com.vinnyvangogh.questroute.Ui.*;

/**
 * Writing build rules in the plugin.
 *
 * <p><b>Why the plugin needs its own editor.</b> With no rules the guard is
 * absent, and absent silently — the lamp interface comes up with nothing
 * greyed, which reads as "there is nothing here to worry about". For an
 * account whose whole premise is a skill it must never train, that is the one
 * failure mode worth building a Swing form to avoid.
 *
 * <p>Rules written here are stored per RuneScape account by
 * {@link LocalBuildRules}.
 *
 * <p>Deliberately plain: one skill, one rule type, one level. A build is about
 * six rules, entered once.
 */
class BuildRulesEditor extends JPanel
{
	/**
	 * The rule types, in the order the web app's own editor offers them:
	 * what ends a build first, then what merely informs.
	 */
	private static final String[] TYPES =
		{BuildRule.NO_XP, BuildRule.HARD_CAP, BuildRule.SOFT_CAP, BuildRule.GOAL};

	private final LocalBuildRules store;
	private final JComboBox<String> skillBox = new JComboBox<>();
	private final JComboBox<String> typeBox = new JComboBox<>(TYPES);
	private final JSpinner levelField = new JSpinner(new SpinnerNumberModel(1, 1, 99, 1));
	private final JLabel status = tinted("", ColorScheme.LIGHT_GRAY_COLOR);
	private int lastCount = -1;

	/**
	 * @param onChange run after any edit, so the caller can rebuild whatever
	 *     it renders from the new rules. Passed the rules as they now stand,
	 *     so nothing has to read them back and risk reading a stale set.
	 */
	BuildRulesEditor(LocalBuildRules store, Consumer<List<BuildRule>> onChange)
	{
		this.store = store;
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setBackground(ColorScheme.DARK_GRAY_COLOR);
		setBorder(BorderFactory.createEmptyBorder(4, 0, 4, 0));

		for (Skill skill : Skill.values())
		{
			skillBox.addItem(skill.getName());
		}

		typeBox.setRenderer(new DefaultListCellRenderer()
		{
			@Override
			public Component getListCellRendererComponent(JList<?> list, Object value, int index,
				boolean selected, boolean focused)
			{
				return super.getListCellRendererComponent(list, label(String.valueOf(value)), index, selected, focused);
			}
		});

		// The level field only means anything for the two types that carry
		// one. Shown disabled rather than hidden, so the form does not change
		// height as the type changes -- a control that appears and disappears
		// under the cursor is how a mis-click happens.
		typeBox.addActionListener(e -> syncLevelEnabled());
		syncLevelEnabled();

		add(field("Skill", skillBox));
		add(field("Rule", typeBox));
		add(field("Level", levelField));
		add(gap(4));

		JPanel buttons = new JPanel(new GridLayout(1, 2, 4, 0));
		buttons.setBackground(ColorScheme.DARK_GRAY_COLOR);
		JButton save = button("Save rule", e ->
		{
			try
			{
				levelField.commitEdit();
			}
			catch (ParseException ignored)
			{
			}
			String skill = String.valueOf(skillBox.getSelectedItem());
			String type = String.valueOf(typeBox.getSelectedItem());
			int level = (Integer) levelField.getValue();
			List<BuildRule> now = store.set(skill, type, level, "");
			report(now, savedText(skill, type, level));
			onChange.accept(now);
		});
		save.setToolTipText("Store this rule for this account. Replaces any rule already on"
			+ " the same skill -- two rules on one skill is an ambiguity, not a richer"
			+ " statement of intent.");
		JButton clear = button("Remove", e ->
		{
			String skill = String.valueOf(skillBox.getSelectedItem());
			List<BuildRule> now = store.clear(skill);
			report(now, "Removed: " + skill);
			onChange.accept(now);
		});
		clear.setToolTipText("Remove this account's rule on the selected skill.");
		buttons.add(save);
		buttons.add(clear);
		add(buttons);
		add(gap(4));
		status.setFont(SMALL);
		add(status);

		report(store.all(), "");
	}

	void refresh()
	{
		syncLevelEnabled();
		report(store.all(), "");
	}

	void syncCount(List<BuildRule> rules)
	{
		if ((rules == null ? 0 : rules.size()) != lastCount)
		{
			report(rules, "");
		}
	}

	private void syncLevelEnabled()
	{
		levelField.setEnabled(BuildRuleCodec.takesValue(String.valueOf(typeBox.getSelectedItem())));
	}

	/**
	 * Says what just happened and how many rules this account now has.
	 *
	 * <p>The count matters more than it looks: the whole failure this editor
	 * exists to fix is a guard that is silently off, so the panel has to be
	 * able to say "you have four rules" rather than leaving the player to
	 * infer it from an interface that happens to have nothing greyed.
	 */
	private void report(List<BuildRule> rules, String action)
	{
		int count = rules == null ? 0 : rules.size();
		lastCount = count;
		String summary = count == 0
			? "No rules of your own yet"
			: count + (count == 1 ? " rule of your own" : " rules of your own");
		String msg = action.isEmpty() ? summary : action;
		status.setText(wrap(msg));
		status.setToolTipText(msg);
		revalidate();
		repaint();
	}

	static String savedText(String skill, String type, int level)
	{
		switch (type)
		{
			case BuildRule.NO_XP:
				return "Saved: " + skill + " never trains";
			case BuildRule.HARD_CAP:
				return "Saved: " + skill + " stops at " + level;
			case BuildRule.SOFT_CAP:
				return "Saved: " + skill + " warns only";
			case BuildRule.GOAL:
				return "Saved: " + skill + " goal " + level;
			default:
				return "Saved: " + skill + " " + label(type);
		}
	}

	private static JPanel field(String label, Component control)
	{
		JPanel row = new JPanel(new BorderLayout(4, 0));
		row.setBackground(ColorScheme.DARK_GRAY_COLOR);
		row.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
		JLabel name = small(label, ColorScheme.LIGHT_GRAY_COLOR);
		name.setPreferredSize(new Dimension(48, 0));
		row.add(name, BorderLayout.WEST);
		row.add(control, BorderLayout.CENTER);
		row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
		return row;
	}

	/**
	 * The human name for a rule type.
	 *
	 * <p>Matches questpath's own editor word for word ({@code
	 * domain.RuleType.Label}). Two names for one concept across two editors
	 * is how a player comes to believe "Warn only" and "Soft cap" are
	 * different settings.
	 */
	static String label(String type)
	{
		switch (type)
		{
			case BuildRule.NO_XP:
				return "No XP ever";
			case BuildRule.HARD_CAP:
				return "Stop at level";
			case BuildRule.SOFT_CAP:
				return "Warn only";
			case BuildRule.GOAL:
				return "Goal";
			default:
				return type;
		}
	}
}
