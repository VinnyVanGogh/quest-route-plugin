package com.vinnyvangogh.questroute;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Tests for XP-buffered build caps, rule text parsing with optional buffer overrides,
 * colour thresholds, no-XP rows, and headless rendering of {@link BuildRulesOverlay}.
 */
public class BuildRulesOverlayTest
{
	private static SkillXp xpOf(Object... pairs)
	{
		Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
		for (int i = 0; i < pairs.length; i += 2)
		{
			Skill s = (Skill) pairs[i];
			int v = (Integer) pairs[i + 1];
			levels.put(s, XpTable.levelFor(v));
			xp.put(s, v);
		}
		return SkillXp.of(levels, xp);
	}

	private static QuestRouteConfig configWithBuffer(int buffer)
	{
		return new QuestRouteConfig()
		{
			@Override
			public boolean overlayBuildRules()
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

	@Test
	public void defaultXpBufferConfigIsTwoThousand()
	{
		assertEquals(2_000, BuildRule.DEFAULT_XP_BUFFER);
		assertEquals(2_000, new QuestRouteConfig() {}.xpBuffer());
	}

	@Test
	public void parsesRuleTextWithAndWithoutBufferOverride()
	{
		List<BuildRule> rules = BuildRuleCodec.parseText(
			"Attack: 65, Strength: 75 buffer 1500\n"
				+ "Defence: none\n"
				+ "Prayer: no xp buffer 500\n"
				+ "Hitpoints: cap 60 buffer 0\n"
				+ "Ranged: soft\n"
				+ "Cooking: goal 70");

		assertEquals(7, rules.size());

		BuildRule att = rules.get(0);
		assertEquals("Attack", att.skillName());
		assertEquals(BuildRule.HARD_CAP, att.type());
		assertEquals(65, att.value());
		assertFalse("no override means global default applies", att.hasBuffer());
		assertNull(att.buffer());
		assertEquals(2_000, att.effectiveBuffer(BuildRule.DEFAULT_XP_BUFFER));

		BuildRule str = rules.get(1);
		assertEquals("Strength", str.skillName());
		assertEquals(BuildRule.HARD_CAP, str.type());
		assertEquals(75, str.value());
		assertTrue(str.hasBuffer());
		assertEquals(Integer.valueOf(1_500), str.buffer());
		assertEquals(1_500, str.effectiveBuffer(BuildRule.DEFAULT_XP_BUFFER));

		BuildRule def = rules.get(2);
		assertEquals(BuildRule.NO_XP, def.type());
		assertFalse(def.hasBuffer());

		BuildRule pray = rules.get(3);
		assertEquals(BuildRule.NO_XP, pray.type());
		assertFalse("NO_XP rules ignore any buffer", pray.hasBuffer());

		BuildRule hp = rules.get(4);
		assertEquals(BuildRule.HARD_CAP, hp.type());
		assertEquals(60, hp.value());
		assertTrue("explicit buffer 0 must be preserved as an override", hp.hasBuffer());
		assertEquals(0, hp.effectiveBuffer(BuildRule.DEFAULT_XP_BUFFER));

		assertEquals(BuildRule.SOFT_CAP, rules.get(5).type());
		assertEquals(BuildRule.GOAL, rules.get(6).type());
		assertEquals(70, rules.get(6).value());
	}

	@Test
	public void rejectsInvalidBufferOverridesInRuleText()
	{
		assertFalse(BuildRuleCodec.textProblems("Attack: 65 buffer -100").isEmpty());
		assertFalse(BuildRuleCodec.textProblems("Attack: 65 buffer abc").isEmpty());
		assertFalse(BuildRuleCodec.textProblems("Attack: 65 buffer").isEmpty());
		assertTrue(BuildRuleCodec.parseText("Attack: 65 buffer -100").isEmpty());
		assertTrue(BuildRuleCodec.textProblems("Attack: 65 buffer 1500, Defence: none").isEmpty());
	}

	@Test
	public void sixtyFiveSixtySixSafeLimitAndBufferOverrideMath()
	{
		// Verify table anchors against RuneLite's own Experience table.
		assertEquals(449_428, Experience.getXpForLevel(65));
		assertEquals(496_254, Experience.getXpForLevel(66));
		assertEquals(449_428L, XpTable.xpFor(65));
		assertEquals(496_254L, XpTable.xpFor(66));

		// Cap 65 with default 2,000 buffer -> safe up to 494,254 XP.
		assertEquals(494_254L, BuildRule.safeLimit(65, 2_000));
		// At 481,854 XP (level 65): 12,400 XP left -> "12.4k xp safe".
		assertEquals(12_400L, BuildRule.safeXpLeft(65, 481_854L, 2_000));
		assertEquals("12.4k", XpTable.format(BuildRule.safeXpLeft(65, 481_854L, 2_000)));

		// Per-rule override "Attack: 65 buffer 1500" -> safe up to 494,754 XP.
		BuildRule override = BuildRuleCodec.parseText("Attack: 65 buffer 1500").get(0);
		assertEquals(494_754L, override.safeLimit(2_000));
		assertEquals(12_900L, BuildRule.safeXpLeft(65, 481_854L, override.effectiveBuffer(2_000)));

		// Explicit buffer 0 -> safe up to 496,254 XP.
		assertEquals(496_254L, BuildRule.safeLimit(65, 0));

		// Floor at 0 when buffer exceeds next level XP (cap 1, level 2 = 83 XP, buffer 2,000).
		assertEquals(0L, BuildRule.safeLimit(1, 2_000));
		assertEquals(0L, BuildRule.safeXpLeft(1, 0L, 2_000));
	}

	@Test
	public void capColourThresholdsAndNoXpIgnoreBuffer()
	{
		BuildRule attCap = BuildRule.local("Attack", BuildRule.HARD_CAP, 65, "");
		// Limit = 494,254, buffer = 2,000:
		// > 2,000 left (492,253 XP -> 2,001 left) -> GREEN
		assertEquals(OverlayTheme.GOOD, BuildRulesOverlay.ruleColor(attCap, 65, 492_253L, 2_000));
		assertEquals("2,001 xp safe", BuildRulesOverlay.headroom(attCap, 65, 492_253L, 2_000));
		// == 2,000 left (492,254 XP) -> AMBER
		assertEquals(OverlayTheme.WARN, BuildRulesOverlay.ruleColor(attCap, 65, 492_254L, 2_000));
		assertEquals("2,000 xp safe", BuildRulesOverlay.headroom(attCap, 65, 492_254L, 2_000));
		// 1 left (494,253 XP) -> AMBER
		assertEquals(OverlayTheme.WARN, BuildRulesOverlay.ruleColor(attCap, 65, 494_253L, 2_000));
		assertEquals("1 xp safe", BuildRulesOverlay.headroom(attCap, 65, 494_253L, 2_000));
		// 0 left (494,254 XP, at limit) -> RED
		assertEquals(OverlayTheme.BAD, BuildRulesOverlay.ruleColor(attCap, 65, 494_254L, 2_000));
		assertEquals("0 xp safe", BuildRulesOverlay.headroom(attCap, 65, 494_254L, 2_000));
		// Past limit but still level 65 (495,000 XP) -> RED
		assertEquals(OverlayTheme.BAD, BuildRulesOverlay.ruleColor(attCap, 65, 495_000L, 2_000));
		assertEquals("0 xp safe", BuildRulesOverlay.headroom(attCap, 65, 495_000L, 2_000));
		// Past cap level (496,254 XP, level 66) -> RED
		assertEquals(OverlayTheme.BAD, BuildRulesOverlay.ruleColor(attCap, 66, 496_254L, 2_000));
		assertEquals("over 65", BuildRulesOverlay.headroom(attCap, 66, 496_254L, 2_000));

		// Per-rule override buffer 1500: limit = 494,754, amber <= 1,500
		BuildRule attOverride = BuildRule.local("Attack", BuildRule.HARD_CAP, 65, "", 1_500);
		assertEquals(OverlayTheme.GOOD, BuildRulesOverlay.ruleColor(attOverride, 65, 493_253L, 2_000));
		assertEquals(OverlayTheme.WARN, BuildRulesOverlay.ruleColor(attOverride, 65, 493_254L, 2_000));
		assertEquals(OverlayTheme.BAD, BuildRulesOverlay.ruleColor(attOverride, 65, 494_754L, 2_000));

		// NO_XP ignores buffer and is always "no xp" in red.
		BuildRule defNoXp = BuildRule.local("Defence", BuildRule.NO_XP, 0, "", 5_000);
		assertEquals(OverlayTheme.BAD, BuildRulesOverlay.ruleColor(defNoXp, 1, 0L, 2_000));
		assertEquals("no xp", BuildRulesOverlay.headroom(defNoXp, 1, 0L, 2_000));

		// Informational GOAL stays muted.
		BuildRule goal = BuildRule.local("Cooking", BuildRule.GOAL, 70, "");
		assertEquals(OverlayTheme.MUTED, BuildRulesOverlay.ruleColor(goal, 60, XpTable.xpFor(60), 2_000));
	}

	@Test
	public void overlayRowsShowSafeXpColoursNoXpAndRenderCleanly()
	{
		List<BuildRule> rules = Arrays.asList(
			BuildRule.local("Defence", BuildRule.NO_XP, 0, ""),
			BuildRule.local("Attack", BuildRule.HARD_CAP, 65, ""),
			BuildRule.local("Strength", BuildRule.HARD_CAP, 65, "", 1_500),
			BuildRule.local("Prayer", BuildRule.HARD_CAP, 52, ""),
			BuildRule.local("Slayer", BuildRule.HARD_CAP, 50, ""));

		// Attack 65 at 481,854 XP -> 12,400 safe (GREEN) -> "Attack 65  12.4k xp safe"
		// Strength 65 at 493,500 XP (buffer 1,500, limit 494,754) -> 1,254 safe (AMBER)
		// Prayer 52 at 136,594 (level 53) -> over 52 (RED)
		// Slayer 48 at 83,014 XP (non-combat skill, cap 50, level 51 = 111,945, limit 109,945) -> 26.9k xp safe (GREEN)
		CombatStats stats = new CombatStats(65, 65, 1, 60, 1, 1, 53);
		SkillXp xp = xpOf(
			Skill.DEFENCE, 0,
			Skill.ATTACK, 481_854,
			Skill.STRENGTH, 493_500,
			Skill.PRAYER, (int) XpTable.xpFor(53),
			Skill.SLAYER, (int) XpTable.xpFor(48));

		OverlaySnapshot snapshot = new OverlaySnapshot(stats, xp, null, null, rules, "Tester", 0);
		BuildRulesOverlay overlay = new BuildRulesOverlay(null, configWithBuffer(2_000), null);
		OverlayContext ctx = new OverlayContext(null, OverlayDisplayMode.TEXT_ONLY,
			false, true, OverlayListLength.NORMAL);

		List<OverlayRow> rows = overlay.rows(snapshot, ctx);
		assertFalse(rows.isEmpty());

		// Headline bar should surface Prayer (already over 52, most negative signed XP remaining).
		assertTrue("headline bar should name Prayer 53: " + rows.get(0).text(),
			rows.get(0).text().contains("Prayer 53") && rows.get(0).text().contains("over 52"));
		assertEquals(OverlayTheme.BAD, rows.get(0).accentColor());

		OverlayRow defRow = findRow(rows, "Defence 1");
		assertEquals("Defence 1  no xp", defRow.text());
		assertEquals(OverlayTheme.BAD, defRow.accentColor());

		OverlayRow attRow = findRow(rows, "Attack 65");
		assertEquals("Attack 65  12.4k xp safe", attRow.text());
		assertEquals(OverlayTheme.GOOD, attRow.accentColor());

		OverlayRow strRow = findRow(rows, "Strength 65");
		assertEquals("Strength 65  1,254 xp safe", strRow.text());
		assertEquals(OverlayTheme.WARN, strRow.accentColor());

		OverlayRow slayerRow = findRow(rows, "Slayer 48/50");
		assertTrue("non-combat capped skill should show safe xp: " + slayerRow.text(),
			slayerRow.text().contains("26.9k xp safe"));
		assertEquals(OverlayTheme.GOOD, slayerRow.accentColor());

		// Also verify a combat skill below its cap (Attack 61/65 -> 192.0k xp safe).
		SkillXp underCapXp = xpOf(Skill.ATTACK, (int) XpTable.xpFor(61));
		OverlaySnapshot underSnap = new OverlaySnapshot(new CombatStats(61, 1, 1, 10, 1, 1, 1),
			underCapXp, null, null, Collections.singletonList(BuildRule.local("Attack", BuildRule.HARD_CAP, 65, "")),
			"Tester", 0);
		List<OverlayRow> underRows = overlay.rows(underSnap, ctx);
		OverlayRow att61 = findRow(underRows, "Attack 61/65");
		assertEquals("Attack 61/65  192.0k xp safe", att61.text());
		assertEquals(OverlayTheme.GOOD, att61.accentColor());

		// Headless render test at default REGULAR width (224px) in both TEXT_ONLY and TEXT_AND_ICONS modes.
		for (OverlayDisplayMode mode : new OverlayDisplayMode[] { OverlayDisplayMode.TEXT_ONLY, OverlayDisplayMode.TEXT_AND_ICONS })
		{
			OverlayContext renderCtx = new OverlayContext(null, mode, false, true, OverlayListLength.NORMAL);
			BufferedImage canvas = new BufferedImage(OverlayWidth.REGULAR.pixels(), 400, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = canvas.createGraphics();
			try
			{
				OverlayTheme.prepare(g);
				int contentWidth = OverlayWidth.REGULAR.pixels() - OverlayTheme.PAD * 2;
				int y = OverlayTheme.PAD;
				y += OverlayTheme.title(g, OverlayTheme.PAD, y, contentWidth, "Build rules");
				for (OverlayRow row : rows)
				{
					String txt = row.text();
					for (int i = 0; i < txt.length(); i++)
					{
						assertTrue("overlay text must be ASCII-only: " + txt, txt.charAt(i) < 128);
					}
					int h = row.height(g, renderCtx, contentWidth);
					assertTrue("row height must be positive", h > 0);
					row.draw(g, renderCtx, OverlayTheme.PAD, y, contentWidth);
					y += h + OverlayTheme.ROW_GAP;
				}
				assertTrue("rendered overlay height must be substantial", y > 80);
			}
			finally
			{
				g.dispose();
			}
		}
	}

	@Test
	public void overlayKeepsRawSafeXpAndAddsQuestAdjustedLine()
	{
		List<BuildRule> rules = Collections.singletonList(
			BuildRule.local("Attack", BuildRule.HARD_CAP, 65, ""));
		CombatStats stats = new CombatStats(65, 65, 20, 65, 50, 50, 43);
		SkillXp xp = xpOf(Skill.ATTACK, 449_654);
		Map<Skill, Long> questXp = new EnumMap<>(Skill.class);
		questXp.put(Skill.ATTACK, 18_712L);

		OverlaySnapshot snapshot = new OverlaySnapshot(stats, xp, null, null, rules, "PlayerOne", 0, questXp);
		BuildRulesOverlay overlay = new BuildRulesOverlay(null, configWithBuffer(2_000), null);
		OverlayContext ctx = new OverlayContext(null, OverlayDisplayMode.TEXT_ONLY,
			false, true, OverlayListLength.NORMAL);

		List<OverlayRow> rows = overlay.rows(snapshot, ctx);
		OverlayRow attRow = findRow(rows, "Attack 65");
		assertEquals("Attack 65  44.6k xp safe", attRow.text());
		boolean hasQuestLine = false;
		for (OverlayRow row : rows)
		{
			if (row.text().contains("25.9k if you still do the quests"))
			{
				hasQuestLine = true;
			}
		}
		assertTrue("Build rules overlay should show quest-adjusted safe XP second line", hasQuestLine);
	}

	private static OverlayRow findRow(List<OverlayRow> rows, String prefix)
	{
		for (OverlayRow row : rows)
		{
			if (row.text().startsWith(prefix))
			{
				return row;
			}
		}
		throw new AssertionError("No row starting with '" + prefix + "'");
	}
}
