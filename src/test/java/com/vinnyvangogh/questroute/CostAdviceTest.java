package com.vinnyvangogh.questroute;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import net.runelite.api.Skill;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Rule-aware cost advice (a forbidden step is never the suggestion) and long-label wrapping. */
public class CostAdviceTest
{
	// A 1 Defence pure: Defence 3 is the cheapest combat level by raw levels.
	private static final CombatStats PURE = new CombatStats(60, 60, 1, 60, 50, 1, 1);

	private static List<BuildRule> noDefence()
	{
		return Collections.singletonList(BuildRule.local("defence", BuildRule.NO_XP, 0, ""));
	}

	@Test
	public void noXpSkillIsOmitted()
	{
		Map<Skill, Integer> deltas = CombatMath.levelsToNextCombat(PURE);
		assertTrue(deltas.containsKey(Skill.DEFENCE));

		List<CostAdvice.Step> steps = CostAdvice.order(deltas, PURE, SkillXp.unknown(), noDefence());
		assertFalse("allowed combat skills must still be suggested", steps.isEmpty());
		for (CostAdvice.Step step : steps)
		{
			assertFalse("NO_XP Defence must be omitted", step.skill == Skill.DEFENCE);
		}
	}

	@Test
	public void withoutRulesNothingIsOmitted()
	{
		Map<Skill, Integer> deltas = CombatMath.levelsToNextCombat(PURE);
		List<CostAdvice.Step> steps = CostAdvice.order(deltas, PURE, SkillXp.unknown(), null);
		assertEquals(deltas.size(), steps.size());
	}

	@Test
	public void hardCapRespectsSafeLimitAndBufferOverride()
	{
		BuildRule defDefault = BuildRule.local("defence", BuildRule.HARD_CAP, 20, "");
		BuildRule def1500 = BuildRule.local("defence", BuildRule.HARD_CAP, 20, "", 1_500);
		// Level 16 = 2,746 XP; level 17 = 3,115 XP; safeLimit(20, 2000) = 3,018; safeLimit(20, 1500) = 3,518.
		assertNull(CostAdvice.blockedBy(Collections.singletonList(defDefault), Skill.DEFENCE, 16, 2_000));
		assertEquals("capped at 20",
			CostAdvice.blockedBy(Collections.singletonList(defDefault), Skill.DEFENCE, 17, 2_000));
		assertNull(CostAdvice.blockedBy(Collections.singletonList(def1500), Skill.DEFENCE, 17, 2_000));

		BuildRule attDefault = BuildRule.local("attack", BuildRule.HARD_CAP, 65, "");
		BuildRule att1500 = BuildRule.local("attack", BuildRule.HARD_CAP, 65, "", 1_500);
		assertNull(CostAdvice.blockedBy(Collections.singletonList(attDefault), Skill.ATTACK, 65, 2_000));
		assertEquals("capped at 65",
			CostAdvice.blockedBy(Collections.singletonList(attDefault), Skill.ATTACK, 66, 2_000));
		assertEquals("capped at 65",
			CostAdvice.blockedBy(Collections.singletonList(att1500), Skill.ATTACK, 66, 2_000));
	}

	@Test
	public void allBlockedReturnsEmptyList()
	{
		CombatStats stats = new CombatStats(65, 65, 20, 65, 50, 50, 43);
		List<BuildRule> all = Arrays.asList(
			BuildRule.local("attack", BuildRule.HARD_CAP, 65, ""),
			BuildRule.local("strength", BuildRule.HARD_CAP, 65, ""),
			BuildRule.local("defence", BuildRule.HARD_CAP, 20, ""),
			BuildRule.local("hitpoints", BuildRule.HARD_CAP, 65, ""),
			BuildRule.local("ranged", BuildRule.HARD_CAP, 50, ""),
			BuildRule.local("magic", BuildRule.HARD_CAP, 50, ""),
			BuildRule.local("prayer", BuildRule.HARD_CAP, 43, ""));
		assertTrue(CostAdvice.order(CombatMath.levelsToNextCombat(stats), stats, SkillXp.unknown(), all, 2_000)
			.isEmpty());
	}

	@Test
	public void hardCapBlocksOnlyPastTheCap()
	{
		List<BuildRule> rules = Arrays.asList(BuildRule.local("strength", BuildRule.HARD_CAP, 60, ""));
		assertNull(CostAdvice.blockedBy(rules, Skill.STRENGTH, 60));
		assertEquals("capped at 60", CostAdvice.blockedBy(rules, Skill.STRENGTH, 61));
		assertNull(CostAdvice.blockedBy(rules, Skill.ATTACK, 99));
	}

	@Test
	public void softCapAndGoalNeverBlock()
	{
		List<BuildRule> rules = Arrays.asList(
			BuildRule.local("strength", BuildRule.SOFT_CAP, 0, ""),
			BuildRule.local("attack", BuildRule.GOAL, 70, ""));
		assertNull(CostAdvice.blockedBy(rules, Skill.STRENGTH, 99));
		assertNull(CostAdvice.blockedBy(rules, Skill.ATTACK, 99));
	}

	@Test
	public void longLabelsWrapInsteadOfClipping()
	{
		String longText = "Recipe for Disaster/Another Cook's Quest";
		assertTrue(Ui.row(longText).getText().startsWith("<html>"));
		assertEquals(longText, Ui.row(longText).getToolTipText());
		JLabel shortRow = Ui.row("Cook's Assistant");
		assertEquals("Cook's Assistant", shortRow.getText());
		JCheckBox box = Ui.check("Shop route: where and why", true, java.awt.Color.WHITE, null);
		assertTrue(box.getText().startsWith("<html>"));
		JButton button = Ui.button("Say again: Draynor Seed Market (Draynor)", null);
		assertTrue(button.getText().startsWith("<html>"));
	}
}
