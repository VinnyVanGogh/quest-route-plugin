package com.vinnyvangogh.questroute;

import com.google.gson.Gson;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * The rules the player writes here, and how they meet the ones questpath
 * pushes.
 *
 * <p>All the logic worth testing lives in {@link BuildRuleCodec} for the
 * reason {@link LoadoutCodec} does: {@code ConfigManager}'s only constructor
 * is private, so the adapter around it cannot be exercised without Mockito,
 * which this project does not depend on. The adapter stays thin and this
 * carries the rules.
 */
public class BuildRuleCodecTest
{
	private static final Gson GSON = new Gson();

	@Test
	public void emptyStorageIsNoRulesRatherThanAFailure()
	{
		assertTrue(BuildRuleCodec.decode(GSON, null).isEmpty());
		assertTrue(BuildRuleCodec.decode(GSON, "").isEmpty());
		assertTrue(BuildRuleCodec.decode(GSON, "   ").isEmpty());
	}

	/**
	 * A corrupt config value must not take the plugin down.
	 *
	 * <p>Empty is a defined, visible outcome: the editor shows no rules and
	 * the player can see and fix it. Throwing from a config read on startup
	 * is a plugin that will not load and says nothing about why.
	 */
	@Test
	public void unparseableStorageDecodesToEmpty()
	{
		assertTrue(BuildRuleCodec.decode(GSON, "{not json").isEmpty());
		assertTrue(BuildRuleCodec.decode(GSON, "\"a bare string\"").isEmpty());
	}

	@Test
	public void aSavedRuleSurvivesTheRoundTrip()
	{
		List<BuildRule> saved = BuildRuleCodec.set(
			Collections.emptyList(), "Attack", BuildRule.NO_XP, 0, "");
		List<BuildRule> back = BuildRuleCodec.decode(GSON, BuildRuleCodec.encode(GSON, saved));

		assertEquals(1, back.size());
		assertEquals("Attack", back.get(0).skillName());
		assertEquals(BuildRule.NO_XP, back.get(0).type());
		assertTrue("NO_XP has to survive as blocking", back.get(0).blocking());
	}

	/**
	 * Two rules on one skill is an ambiguity, not a richer statement: "no XP
	 * at all" and "cap at 40" cannot both be obeyed, and whichever the
	 * advisor happened to iterate first would decide silently.
	 */
	@Test
	public void settingTheSameSkillTwiceReplacesRatherThanAppends()
	{
		List<BuildRule> rules = BuildRuleCodec.set(
			Collections.emptyList(), "Attack", BuildRule.NO_XP, 0, "");
		rules = BuildRuleCodec.set(rules, "Attack", BuildRule.HARD_CAP, 40, "");

		assertEquals(1, rules.size());
		assertEquals(BuildRule.HARD_CAP, rules.get(0).type());
		assertEquals(40, rules.get(0).value());
	}

	@Test
	public void decodingCollapsesADuplicateSkillToTheLastOneSeen()
	{
		String json = "[{\"skill\":\"Attack\",\"type\":\"NO_XP\"},"
			+ "{\"skill\":\"attack\",\"type\":\"HARD_CAP\",\"value\":40}]";
		List<BuildRule> rules = BuildRuleCodec.decode(GSON, json);

		assertEquals(1, rules.size());
		assertEquals(BuildRule.HARD_CAP, rules.get(0).type());
	}

	/**
	 * A rule type this build does not know is dropped, not kept.
	 *
	 * <p>Everything downstream treats an unknown type as non-blocking, so
	 * keeping it turns a rule the player believes is protecting them into one
	 * that quietly does nothing. Dropping it at least makes the absence
	 * visible in the editor.
	 */
	@Test
	public void anUnknownRuleTypeIsDroppedRatherThanKeptAsNonBlocking()
	{
		String json = "[{\"skill\":\"Attack\",\"type\":\"SOMETHING_NEW\",\"value\":40}]";
		assertTrue(BuildRuleCodec.decode(GSON, json).isEmpty());
	}

	/**
	 * A level is stored only for the types that carry one.
	 *
	 * <p>A stored-but-ignored number is a setting the player believes they
	 * have made.
	 */
	@Test
	public void aLevelIsOnlyKeptForTheTypesThatUseOne()
	{
		assertEquals(0, BuildRuleCodec.set(
			Collections.emptyList(), "Attack", BuildRule.NO_XP, 40, "").get(0).value());
		assertEquals(0, BuildRuleCodec.set(
			Collections.emptyList(), "Prayer", BuildRule.SOFT_CAP, 40, "").get(0).value());
		assertEquals(40, BuildRuleCodec.set(
			Collections.emptyList(), "Attack", BuildRule.HARD_CAP, 40, "").get(0).value());
		assertEquals(60, BuildRuleCodec.set(
			Collections.emptyList(), "Cooking", BuildRule.GOAL, 60, "").get(0).value());
	}

	@Test
	public void clearingRemovesOnlyTheNamedSkill()
	{
		List<BuildRule> rules = BuildRuleCodec.set(
			Collections.emptyList(), "Attack", BuildRule.NO_XP, 0, "");
		rules = BuildRuleCodec.set(rules, "Defence", BuildRule.NO_XP, 0, "");
		rules = BuildRuleCodec.clear(rules, "attack");

		assertEquals(1, rules.size());
		assertEquals("Defence", rules.get(0).skillName());
	}

	/**
	 * {@link BuildRule#blocking()} is the field that matters: the wire flag is
	 * absent on a rule in the planner vectors, which is why the accessor ORs it
	 * with the type. A local rule must come out blocking for the same two types.
	 */
	@Test
	public void aLocalRuleBlocksForTheBlockingTypesOnly()
	{
		assertTrue(BuildRule.local("Attack", BuildRule.NO_XP, 0, "").blocking());
		assertTrue(BuildRule.local("Attack", BuildRule.HARD_CAP, 40, "").blocking());
		assertFalse(BuildRule.local("Prayer", BuildRule.SOFT_CAP, 0, "").blocking());
		assertFalse(BuildRule.local("Cooking", BuildRule.GOAL, 60, "").blocking());
	}

	@Test
	public void perRuleBufferRoundTripsThroughJsonAndNoXpIgnoresBuffer()
	{
		List<BuildRule> rules = BuildRuleCodec.set(
			Collections.emptyList(), "Attack", BuildRule.HARD_CAP, 65, "", 1_500);
		rules = BuildRuleCodec.set(rules, "Strength", BuildRule.HARD_CAP, 70, "", null);
		rules = BuildRuleCodec.set(rules, "Hitpoints", BuildRule.HARD_CAP, 60, "", 0);
		rules = BuildRuleCodec.set(rules, "Defence", BuildRule.NO_XP, 0, "", 500);

		List<BuildRule> back = BuildRuleCodec.decode(GSON, BuildRuleCodec.encode(GSON, rules));
		assertEquals(4, back.size());
		assertEquals(Integer.valueOf(1_500), back.get(0).buffer());
		assertEquals(1_500, back.get(0).effectiveBuffer(2_000));
		assertFalse("null buffer falls back to global default", back.get(1).hasBuffer());
		assertEquals(2_000, back.get(1).effectiveBuffer(2_000));
		assertTrue("explicit 0 buffer survives round trip", back.get(2).hasBuffer());
		assertEquals(0, back.get(2).effectiveBuffer(2_000));
		assertFalse("NO_XP drops buffer", back.get(3).hasBuffer());
	}
}
