package com.vinnyvangogh.questroute;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** The lamp guide knows each quest lamp's xp and says why a skill is closed. */
public class LampGuideTest
{
	private static LampCatalogue catalogue() throws IOException
	{
		return LampCatalogue.load(new Gson());
	}

	private static PlayerState account(Map<String, Integer> levels, Map<String, Long> xp,
		List<BuildRule> rules, String... quests)
	{
		Set<String> done = new HashSet<>(Arrays.asList(quests));
		return new PlayerState(levels, xp, done, rules);
	}

	private static Map<String, LampVerdict> advise(Lamp lamp, PlayerState account, String... skills)
	{
		Map<String, LampVerdict> out = new HashMap<>();
		for (LampVerdict v : LampAdvisor.advise(lamp, account, Arrays.asList(skills), new LampAdvisor.Inputs()))
		{
			out.put(v.skill(), v);
		}
		return out;
	}

	/** Every id is the game's own constant from the cache, never a typed number. */
	@Test
	public void everyQuestLampMatchesItsCacheConstantAndWikiXp() throws Exception
	{
		Map<Integer, Double> expected = new HashMap<>();
		expected.put(ItemID.SOA_LAMP, 500.0);
		expected.put(ItemID.RANDJ_LAMP, 500.0);
		expected.put(ItemID.ERNEST_CHICKEN_LAMP, 500.0);
		expected.put(ItemID.DEMON_SLAYER_LAMP, 1000.0);
		expected.put(ItemID.BKF_LAMP, 1000.0);
		expected.put(ItemID.MBA_LAMP, 500.0);
		expected.put(ItemID.ANL_COMBAT_LAMP, 2500.0);
		expected.put(ItemID.VEOS_LAMP, 500.0);
		expected.put(ItemID.CLUEQUEST_LAMP, 300.0);
		expected.put(ItemID.TWOCATS_REWARDLAMP, 2500.0);
		expected.put(ItemID.THOSF_REWARD_LAMP, 10000.0);
		expected.put(ItemID.HUNDRED_REWARDLAMP, 20000.0);
		expected.put(ItemID.KR_REWARD_LAMP, 5000.0);
		expected.put(ItemID.ARCHITECTURAL_ALLIANCE_LAMP, 10000.0);
		expected.put(ItemID.TOBQUEST_LAMP, 20000.0);
		expected.put(ItemID.ITT_LAMP, 50000.0);
		expected.put(ItemID.LEGENDS_LAMP, 30000.0);
		expected.put(ItemID.VMQ4_REWARD_LAMP, 55000.0);
		expected.put(ItemID.DT2_REWARD_LAMP, 100000.0);
		expected.put(ItemID.ATJUN_EASY_LAMP, 1000.0);
		expected.put(ItemID.ATJUN_MED_LAMP, 5000.0);
		expected.put(ItemID.ATJUN_HARD_LAMP, 10000.0);
		expected.put(ItemID.DIARY_EASY_LAMP, 2500.0);
		expected.put(ItemID.DIARY_MED_LAMP, 7500.0);
		expected.put(ItemID.DIARY_HARD_LAMP, 15000.0);
		expected.put(ItemID.DIARY_ELITE_LAMP, 50000.0);
		expected.put(ItemID.CA_LAMP_EASY, 5000.0);
		expected.put(ItemID.CA_LAMP_MEDIUM, 10000.0);
		expected.put(ItemID.CA_LAMP_HARD, 15000.0);
		expected.put(ItemID.CA_LAMP_ELITE, 25000.0);
		expected.put(ItemID.CA_LAMP_MASTER, 35000.0);
		expected.put(ItemID.CA_LAMP_GRANDMASTER, 50000.0);

		LampCatalogue catalogue = catalogue();
		for (Map.Entry<Integer, Double> e : expected.entrySet())
		{
			assertTrue("catalogue lacks item " + e.getKey(), catalogue.knows(e.getKey()));
			Lamp lamp = catalogue.forItem(e.getKey(), "Antique lamp");
			assertTrue("item " + e.getKey(), lamp.modelled());
			assertEquals("item " + e.getKey(), e.getValue(), lamp.xpAt(50), 0.0);
		}
	}

	@Test
	public void shieldOfArravLampIs500XpAndKnown() throws Exception
	{
		Lamp lamp = catalogue().forItem(ItemID.SOA_LAMP, "Antique lamp");
		assertTrue(lamp.modelled());
		assertEquals(500.0, lamp.xpAt(1), 0.0);
		assertEquals("Shield of Arrav", lamp.source());
		assertTrue("any skill", lamp.skills().isEmpty());
	}

	@Test
	public void levelsGainedAcrossABoundary() throws Exception
	{
		Lamp lamp = catalogue().forItem(ItemID.SOA_LAMP, "Antique lamp");
		// Level 40 starts at 37,224 xp, level 41 at 41,171 (+3,947). 500 xp
		// from 36,900 crosses 40 only; 500 from 40,800 crosses 41.
		Map<String, Integer> levels = new HashMap<>();
		Map<String, Long> xp = new HashMap<>();
		levels.put("hunter", 39);
		xp.put("hunter", 36_900L);
		levels.put("farming", 40);
		xp.put("farming", 40_800L);
		levels.put("runecraft", 40);
		xp.put("runecraft", 37_300L);
		Map<String, LampVerdict> v = advise(lamp, account(levels, xp, Collections.emptyList()),
			"hunter", "farming", "runecraft");
		assertEquals(39, v.get("hunter").levelNow());
		assertEquals(40, v.get("hunter").levelAfter());
		assertEquals(1, v.get("hunter").wholeLevelsGained());
		assertEquals(41, v.get("farming").levelAfter());
		assertEquals(0, v.get("runecraft").wholeLevelsGained());
		assertEquals("Hunter: +500 xp, level 39 to 40 (+1 level)", LampGuide.tooltip(v.get("hunter")));
		assertEquals("Runecraft: +500 xp, level 40 (no new level)", LampGuide.tooltip(v.get("runecraft")));
	}

	@Test
	public void herbloreBlockedWithoutDruidicRitualAndSaysSo() throws Exception
	{
		Lamp lamp = catalogue().forItem(ItemID.SOA_LAMP, "Antique lamp");
		PlayerState a = account(new HashMap<>(), new HashMap<>(), Collections.emptyList());
		Map<String, LampVerdict> v = advise(lamp, a.withLocked(LampAdvisor.locks(a, 1, true)),
			"herblore", "hunter");
		assertEquals(LampVerdict.State.BLOCKED, v.get("herblore").state());
		assertEquals("Needs Druidic Ritual", v.get("herblore").reason());
		assertEquals("Herblore: Needs Druidic Ritual", LampGuide.tooltip(v.get("herblore")));
	}

	@Test
	public void membersOnlySkillsSayMembersOnly()
	{
		PlayerState a = account(new HashMap<>(), new HashMap<>(), Collections.emptyList(),
			"Druidic Ritual");
		assertEquals("Members only", LampAdvisor.locks(a, 1, false).get("herblore"));
	}

	@Test
	public void defenceCappedAtOneIsBlockedWithTheCapReason() throws Exception
	{
		Lamp lamp = catalogue().forItem(ItemID.SOA_LAMP, "Antique lamp");
		List<BuildRule> rules = Collections.singletonList(BuildRule.local("defence", BuildRule.HARD_CAP, 1, ""));
		Map<String, LampVerdict> v = advise(lamp, account(new HashMap<>(), new HashMap<>(), rules),
			"defence", "hunter");
		assertEquals(LampVerdict.State.BLOCKED, v.get("defence").state());
		assertEquals(LampVerdict.Block.AT_CAP, v.get("defence").block());
		assertEquals("Capped at Defence 1 (build rule)", v.get("defence").reason());
		assertEquals(0, v.get("defence").rank());
		assertTrue(v.get("hunter").suggested());
	}

	@Test
	public void unknownLampSaysUnknownAndKeepsLocksAndCapsSeparate() throws Exception
	{
		Lamp lamp = catalogue().forItem(99999, "Antique lamp");
		assertFalse(lamp.modelled());
		List<BuildRule> rules = Collections.singletonList(BuildRule.local("defence", BuildRule.HARD_CAP, 1, ""));
		PlayerState a = account(new HashMap<>(), new HashMap<>(), rules);
		Map<String, LampVerdict> v = advise(lamp, a.withLocked(LampAdvisor.locks(a, 1, true)),
			"defence", "herblore", "hunter");
		List<LampGuide.Line> lines = LampGuide.build(lamp, null, new ArrayList<>(v.values()));

		assertEquals("Unknown lamp (item id 99999): report it", lines.get(0).text());
		for (LampGuide.Line line : lines.subList(1, lines.size()))
		{
			assertFalse("skill lines never mention the lamp being unknown: " + line.text(),
				line.text().toLowerCase().contains("unknown"));
		}
		assertEquals("Needs Druidic Ritual", v.get("herblore").reason());
		assertEquals("Capped at Defence 1 (build rule)", v.get("defence").reason());
		assertFalse(v.get("hunter").suggested());
		assertTrue(texts(lines).contains("Defence: Capped at Defence 1 (build rule)"));
		assertTrue(texts(lines).contains("Herblore: Needs Druidic Ritual"));
	}

	@Test
	public void catalogueFailingToLoadIsReportedNotSilent() throws Exception
	{
		try
		{
			LampCatalogue.parse(new Gson(), new StringReader("{\"version\":1,\"lamps\":[]}"));
			fail("empty catalogue must be refused");
		}
		catch (IOException e)
		{
			assertNotNull(e.getMessage());
			Lamp lamp = LampCatalogue.empty().forItem(ItemID.SOA_LAMP, "Antique lamp");
			List<LampGuide.Line> lines = LampGuide.build(lamp, e.getMessage(), Collections.emptyList());
			assertEquals("Lamp data failed to load (carries no lamps): report it", lines.get(0).text());
			assertEquals(LampGuide.Kind.WARN, lines.get(0).kind());
		}
	}

	@Test
	public void guideListsUsableSkillsByGainThenBlocked() throws Exception
	{
		Lamp lamp = catalogue().forItem(ItemID.SOA_LAMP, "Antique lamp");
		Map<String, Integer> levels = new HashMap<>();
		Map<String, Long> xp = new HashMap<>();
		levels.put("hunter", 39);
		xp.put("hunter", 36_900L);
		PlayerState a = account(levels, xp, Collections.emptyList());
		List<LampVerdict> verdicts = LampAdvisor.advise(lamp, a.withLocked(LampAdvisor.locks(a, 1, true)),
			Arrays.asList("hunter", "mining", "herblore"), new LampAdvisor.Inputs());
		List<String> text = texts(LampGuide.build(lamp, null, verdicts));
		assertEquals("Antique lamp (Shield of Arrav)", text.get(0));
		assertEquals("Best uses", text.get(1));
		assertEquals("most levels first: 500 xp is 1 to 5 at Mining", "Mining: +500 xp, level 1 to 5 (+4 levels)",
			text.get(2));
		assertEquals("Hunter: +500 xp, level 39 to 40 (+1 level)", text.get(3));
		assertTrue(text.contains("Herblore: Needs Druidic Ritual"));
	}

	private static List<String> texts(List<LampGuide.Line> lines)
	{
		List<String> out = new ArrayList<>();
		for (LampGuide.Line line : lines)
		{
			out.add(line.text());
		}
		return out;
	}
}
