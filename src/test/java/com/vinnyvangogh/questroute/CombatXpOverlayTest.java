package com.vinnyvangogh.questroute;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Skill;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Combat XP overlay must honour build rules: omit blocked skills, stop under
 * the safe limit, show a single-line notice when every skill is capped, and
 * leave rule-free output unchanged.
 */
public class CombatXpOverlayTest
{
	private static final OverlayContext CTX = new OverlayContext(
		null, OverlayDisplayMode.TEXT_ONLY, false, true, OverlayListLength.NORMAL);

	private static QuestRouteConfig config(int buffer)
	{
		return new QuestRouteConfig()
		{
			@Override
			public boolean overlayCombatXp()
			{
				return true;
			}

			@Override
			public int xpBuffer()
			{
				return buffer;
			}
		};
	}

	private static SkillXp xpFor(CombatStats s)
	{
		Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
		for (Skill skill : CombatStats.COMBAT_SKILLS)
		{
			int lvl = s.get(skill);
			levels.put(skill, lvl);
			xp.put(skill, (int) XpTable.xpFor(lvl));
		}
		return SkillXp.of(levels, xp);
	}

	private static List<OverlayRow> render(CombatStats stats, List<BuildRule> rules, int buffer)
	{
		OverlaySnapshot snap = new OverlaySnapshot(stats, xpFor(stats), null, null, rules, "PlayerOne", 0);
		return new CombatXpOverlay(null, config(buffer), null).rows(snap, CTX);
	}

	private static boolean hasSkillRow(List<OverlayRow> rows, Skill skill)
	{
		for (OverlayRow row : rows)
		{
			if (row.skill() == skill)
			{
				return true;
			}
		}
		return false;
	}

	private static boolean anyRowContains(List<OverlayRow> rows, String needle)
	{
		for (OverlayRow row : rows)
		{
			if (row.text().contains(needle))
			{
				return true;
			}
		}
		return false;
	}

	@Test
	public void attackAtCapIsHiddenFromCombatOverlay()
	{
		CombatStats stats = new CombatStats(65, 65, 20, 65, 50, 50, 43);
		List<BuildRule> rules = Collections.singletonList(
			BuildRule.local("Attack", BuildRule.HARD_CAP, 65, ""));

		List<OverlayRow> rows = render(stats, rules, BuildRule.DEFAULT_XP_BUFFER);

		assertFalse("Attack at cap 65 must not appear in combat overlay", hasSkillRow(rows, Skill.ATTACK));
		assertTrue("Uncapped Strength must still appear", hasSkillRow(rows, Skill.STRENGTH));
		assertTrue("Uncapped Hitpoints must still appear", hasSkillRow(rows, Skill.HITPOINTS));
	}

	@Test
	public void defenceCap20AllowsStepsUnderSafeLimitAndHidesAbove()
	{
		// Defence 19 + 1 -> 20 (4,470 XP) is under safeLimit(20, 500) = 4,518 -> allowed.
		BuildRule defCap500 = BuildRule.local("Defence", BuildRule.HARD_CAP, 20, "", 500);
		CombatStats def19 = new CombatStats(60, 60, 19, 60, 1, 1, 1);
		List<OverlayRow> rows19 = render(def19, Collections.singletonList(defCap500), BuildRule.DEFAULT_XP_BUFFER);
		assertTrue("Defence 19 -> 20 under safe limit must appear", hasSkillRow(rows19, Skill.DEFENCE));

		// Defence 20 + 1 -> 21 (5,018 XP) crosses cap 20 -> hidden.
		CombatStats def20 = new CombatStats(60, 60, 20, 59, 1, 1, 1);
		List<OverlayRow> rows20 = render(def20, Collections.singletonList(defCap500), BuildRule.DEFAULT_XP_BUFFER);
		assertFalse("Defence 20 -> 21 over cap must be hidden", hasSkillRow(rows20, Skill.DEFENCE));

		// With default buffer 2,000, safeLimit(20, 2000) = 3,018:
		// Defence 15 -> 16 (2,746 XP) is allowed; Defence 16 -> 17 (3,115 XP) crosses safe limit and is hidden.
		BuildRule defCapDefault = BuildRule.local("Defence", BuildRule.HARD_CAP, 20, "");
		CombatStats def15 = new CombatStats(60, 60, 15, 60, 1, 1, 1);
		CombatStats def16 = new CombatStats(60, 60, 16, 59, 1, 1, 1);
		assertTrue("Defence 15 -> 16 under safeLimit 3,018 must appear",
			hasSkillRow(render(def15, Collections.singletonList(defCapDefault), 2_000), Skill.DEFENCE));
		assertFalse("Defence 16 -> 17 above safeLimit 3,018 must be hidden",
			hasSkillRow(render(def16, Collections.singletonList(defCapDefault), 2_000), Skill.DEFENCE));
	}

	@Test
	public void noXpRuleHidesSkillFromCombatOverlay()
	{
		CombatStats pure = new CombatStats(60, 60, 1, 60, 50, 1, 1);
		List<BuildRule> rules = Collections.singletonList(
			BuildRule.local("Defence", BuildRule.NO_XP, 0, ""));

		List<OverlayRow> rows = render(pure, rules, BuildRule.DEFAULT_XP_BUFFER);

		assertFalse("NO_XP Defence must be hidden", hasSkillRow(rows, Skill.DEFENCE));
		assertTrue("Allowed skills must remain", hasSkillRow(rows, Skill.STRENGTH));
	}

	@Test
	public void attackUnderCapRespectsDefaultAndOverrideBuffers()
	{
		BuildRule capDefault = BuildRule.local("Attack", BuildRule.HARD_CAP, 65, "");
		BuildRule cap1500 = BuildRule.local("Attack", BuildRule.HARD_CAP, 65, "", 1_500);
		assertEquals(494_254L, capDefault.safeLimit(BuildRule.DEFAULT_XP_BUFFER));
		assertEquals(494_754L, cap1500.safeLimit(BuildRule.DEFAULT_XP_BUFFER));

		// Attack 63 + 2 -> 65 (449,428 XP < 494,254): allowed.
		CombatStats needsTwo = new CombatStats(63, 66, 20, 65, 50, 50, 43);
		assertEquals(Integer.valueOf(2), CombatMath.levelsToNextCombat(needsTwo).get(Skill.ATTACK));
		assertTrue("Attack 63 -> 65 below safeLimit 494,254 must appear",
			hasSkillRow(render(needsTwo, Collections.singletonList(capDefault), 2_000), Skill.ATTACK));
		assertTrue("Attack 63 -> 65 below safeLimit 494,754 must appear",
			hasSkillRow(render(needsTwo, Collections.singletonList(cap1500), 2_000), Skill.ATTACK));

		// Attack 63 + 3 -> 66 (496,254 XP >= 494,254 and 494,754): hidden, finds combat level via other skills.
		CombatStats needsThree = new CombatStats(63, 65, 20, 65, 50, 50, 43);
		assertEquals(Integer.valueOf(3), CombatMath.levelsToNextCombat(needsThree).get(Skill.ATTACK));
		List<OverlayRow> rows = render(needsThree, Collections.singletonList(capDefault), 2_000);
		assertFalse("Attack 63 -> 66 crossing safeLimit must be hidden", hasSkillRow(rows, Skill.ATTACK));
		assertTrue("Overlay must still offer other skills", hasSkillRow(rows, Skill.STRENGTH));

		// Per-rule buffer 1500 shifts the cutoff on a boundary step (Defence 16 -> 17 at 3,115 XP:
		// default safeLimit 3,018 hides it; buffer 1500 safeLimit 3,518 allows it).
		CombatStats def16 = new CombatStats(60, 60, 16, 59, 1, 1, 1);
		BuildRule defDefault = BuildRule.local("Defence", BuildRule.HARD_CAP, 20, "");
		BuildRule def1500 = BuildRule.local("Defence", BuildRule.HARD_CAP, 20, "", 1_500);
		assertFalse(hasSkillRow(render(def16, Collections.singletonList(defDefault), 2_000), Skill.DEFENCE));
		assertTrue(hasSkillRow(render(def16, Collections.singletonList(def1500), 2_000), Skill.DEFENCE));
	}

	@Test
	public void allCombatSkillsCappedShowsSingleLineMessage()
	{
		CombatStats stats = new CombatStats(65, 65, 20, 65, 50, 50, 43);
		List<BuildRule> rules = Arrays.asList(
			BuildRule.local("Attack", BuildRule.HARD_CAP, 65, ""),
			BuildRule.local("Strength", BuildRule.HARD_CAP, 65, ""),
			BuildRule.local("Defence", BuildRule.HARD_CAP, 20, ""),
			BuildRule.local("Hitpoints", BuildRule.HARD_CAP, 65, ""),
			BuildRule.local("Ranged", BuildRule.HARD_CAP, 50, ""),
			BuildRule.local("Magic", BuildRule.HARD_CAP, 50, ""),
			BuildRule.local("Prayer", BuildRule.HARD_CAP, 43, ""));

		List<OverlayRow> rows = render(stats, rules, BuildRule.DEFAULT_XP_BUFFER);

		assertTrue("Must show single-line capped message",
			anyRowContains(rows, "Next combat level needs a capped skill"));
		assertFalse("Must not show Cheapest first header when nothing is allowed",
			anyRowContains(rows, "Cheapest first"));
		for (Skill skill : CombatStats.COMBAT_SKILLS)
		{
			assertFalse(skill + " must be hidden when capped", hasSkillRow(rows, skill));
		}
	}

	@Test
	public void noRulesOutputUnchanged()
	{
		CombatStats stats = new CombatStats(65, 65, 20, 65, 50, 50, 43);
		List<OverlayRow> rows = render(stats, Collections.emptyList(), BuildRule.DEFAULT_XP_BUFFER);

		assertTrue(anyRowContains(rows, "Cheapest first"));
		assertTrue(hasSkillRow(rows, Skill.ATTACK));
		assertTrue(hasSkillRow(rows, Skill.STRENGTH));
		assertTrue(hasSkillRow(rows, Skill.DEFENCE));
		assertTrue(hasSkillRow(rows, Skill.HITPOINTS));
		assertTrue(hasSkillRow(rows, Skill.PRAYER));
		assertFalse(anyRowContains(rows, "Next combat level needs a capped skill"));
	}
}
