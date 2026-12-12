package com.vinnyvangogh.questroute;

import com.google.gson.Gson;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** "Set as goal": the goal's prerequisite chain and the levels it still needs. */
public class QuestGoalTest
{
	private static final Gson GSON = new Gson();

	/**
	 * A diamond with a deep tail: Z needs Y; Y needs X and W; X and W both
	 * need V; V needs U. Skill needs overlap (Mining 40 on W, 50 on X; Magic
	 * 30 on U, 60 on Z).
	 */
	private static QuestGraph graph()
	{
		String json = "{\"version\":12,\"diary_tasks\":[],\"quests\":["
			+ "{\"id\":1,\"slug\":\"u\",\"name\":\"U\",\"requirements\":[{\"skill\":\"Magic\",\"level\":30}]},"
			+ "{\"id\":2,\"slug\":\"v\",\"name\":\"V\",\"prerequisites\":[1]},"
			+ "{\"id\":3,\"slug\":\"w\",\"name\":\"W\",\"prerequisites\":[2],"
			+ "\"requirements\":[{\"skill\":\"Mining\",\"level\":40}]},"
			+ "{\"id\":4,\"slug\":\"x\",\"name\":\"X\",\"prerequisites\":[2],"
			+ "\"requirements\":[{\"skill\":\"Mining\",\"level\":50},{\"skill\":\"Attack\",\"level\":10}]},"
			+ "{\"id\":5,\"slug\":\"y\",\"name\":\"Y\",\"prerequisites\":[4,3]},"
			+ "{\"id\":6,\"slug\":\"z\",\"name\":\"Z\",\"prerequisites\":[5],"
			+ "\"requirements\":[{\"skill\":\"Magic\",\"level\":60}]},"
			+ "{\"id\":7,\"slug\":\"lone\",\"name\":\"Lone\"}"
			+ "]}";
		return GSON.fromJson(json, QuestGraph.class);
	}

	private static PlayerState account(Map<String, Integer> levels, String... done)
	{
		return new PlayerState(levels, new HashMap<>(), new HashSet<>(Arrays.asList(done)),
			Collections.emptyList());
	}

	private static Set<String> set(String... names)
	{
		return new HashSet<>(Arrays.asList(names));
	}

	private static QuestGoal.Plan plan(String goal, PlayerState account, String... done)
	{
		return QuestGoal.plan(graph(), goal, set(done), account);
	}

	@Test
	public void deepChainListsEveryPrerequisiteOnceInDependencyOrder()
	{
		QuestGoal.Plan plan = plan("Z", account(new HashMap<>()));

		assertEquals(Arrays.asList("U", "V", "X", "W", "Y", "Z"), plan.chain());
		// V is needed by both X and W but is listed once.
		assertEquals(1, Collections.frequency(plan.chain(), "V"));
		assertFalse(plan.done());
	}

	@Test
	public void everyQuestComesAfterItsPrerequisites()
	{
		List<String> chain = plan("Z", account(new HashMap<>())).chain();
		QuestGraph graph = graph();
		for (String name : chain)
		{
			for (long id : graph.byName(name).prerequisites())
			{
				assertTrue(name + " before " + graph.get(id).name(),
					chain.indexOf(graph.get(id).name()) < chain.indexOf(name));
			}
		}
	}

	@Test
	public void goalWithAllPrerequisitesDoneShowsOnlyTheQuestItself()
	{
		QuestGoal.Plan plan = plan("Z", account(new HashMap<>()), "U", "V", "W", "X", "Y");

		assertEquals(Collections.singletonList("Z"), plan.chain());
	}

	@Test
	public void completedPrerequisiteHidesItsOwnCompletedAncestorsToo()
	{
		// Y done: nothing under it is listed even though U and V are not marked done.
		QuestGoal.Plan plan = plan("Z", account(new HashMap<>()), "Y");

		assertEquals(Collections.singletonList("Z"), plan.chain());
	}

	@Test
	public void finishedGoalIsDoneAndHasNothingToDo()
	{
		QuestGoal.Plan plan = plan("Z", account(new HashMap<>()), "Z");

		assertTrue(plan.done());
		assertTrue(plan.chain().isEmpty());
		assertTrue(plan.needs().isEmpty());
	}

	@Test
	public void skillRequirementAlreadyMetIsNotListed()
	{
		Map<String, Integer> levels = new HashMap<>();
		levels.put("Magic", 75);
		levels.put("Mining", 45);
		levels.put("Attack", 10);
		QuestGoal.Plan plan = plan("Z", account(levels));

		assertEquals(1, plan.needs().size());
		QuestGoal.Need mining = plan.needs().get(0);
		assertEquals("Mining", mining.skill());
		assertEquals(50, mining.level());
		assertEquals(45, mining.current());
	}

	@Test
	public void highestRequirementWinsWhenTwoQuestsNeedTheSameSkill()
	{
		QuestGoal.Plan plan = plan("Z", account(new HashMap<>()));

		QuestGoal.Need mining = need(plan, "Mining");
		assertEquals(50, mining.level());
		QuestGoal.Need magic = need(plan, "Magic");
		assertEquals(60, magic.level());
		// One row per skill.
		assertEquals(3, plan.needs().size());
	}

	@Test
	public void requirementsOfFinishedQuestsAreNotCounted()
	{
		// U (Magic 30) and X (Mining 50, Attack 10) are done: only W's Mining 40 and Z's Magic 60 remain.
		QuestGoal.Plan plan = plan("Z", account(new HashMap<>()), "U", "X");

		assertEquals(40, need(plan, "Mining").level());
		assertEquals(60, need(plan, "Magic").level());
		assertNull(find(plan, "Attack"));
	}

	@Test
	public void unknownGoalGivesNoPlanAndDoesNotThrow()
	{
		assertNull(QuestGoal.plan(graph(), "No Such Quest", set(), account(new HashMap<>())));
		assertNull(QuestGoal.plan(graph(), "", set(), account(new HashMap<>())));
		assertNull(QuestGoal.plan(graph(), null, set(), account(new HashMap<>())));
		assertNull(QuestGoal.plan(null, "Z", set(), account(new HashMap<>())));
	}

	@Test
	public void aDanglingPrerequisiteIdIsSkippedNotFatal()
	{
		QuestGraph graph = GSON.fromJson("{\"version\":12,\"diary_tasks\":[],\"quests\":["
			+ "{\"id\":1,\"slug\":\"a\",\"name\":\"A\",\"prerequisites\":[99]}]}", QuestGraph.class);

		QuestGoal.Plan plan = QuestGoal.plan(graph, "A", set(), account(new HashMap<>()));

		assertEquals(Collections.singletonList("A"), plan.chain());
	}

	@Test
	public void aPrerequisiteCycleTerminates()
	{
		QuestGraph graph = GSON.fromJson("{\"version\":12,\"diary_tasks\":[],\"quests\":["
			+ "{\"id\":1,\"slug\":\"a\",\"name\":\"A\",\"prerequisites\":[2]},"
			+ "{\"id\":2,\"slug\":\"b\",\"name\":\"B\",\"prerequisites\":[1]}]}", QuestGraph.class);

		QuestGoal.Plan plan = QuestGoal.plan(graph, "A", set(), account(new HashMap<>()));

		assertNotNull(plan);
		assertEquals(Arrays.asList("B", "A"), plan.chain());
	}

	@Test
	public void resolveIgnoresAStoredNameTheGraphNoLongerHas()
	{
		assertNull(QuestGoal.resolve(graph(), "Removed Quest"));
		assertNull(QuestGoal.resolve(graph(), "   "));
		assertNull(QuestGoal.resolve(graph(), null));
		assertEquals("Z", QuestGoal.resolve(graph(), "Z").name());
	}

	@Test
	public void theStoredGoalRoundTripsThroughTheConfigString()
	{
		// The goal is stored as the quest name; reading it back after a restart
		// resolves to the same quest and the same chain.
		String stored = QuestGoal.resolve(graph(), "Z").name();
		QuestGoal.Plan before = plan(stored, account(new HashMap<>()));
		QuestGoal.Plan after = plan(QuestGoal.resolve(graph(), stored).name(), account(new HashMap<>()));

		assertEquals(before.chain(), after.chain());
	}

	@Test
	public void clearingRestoresTheNormalRoute()
	{
		List<String> normal = Arrays.asList("Lone", "U");

		assertEquals(normal, QuestGoal.routeFor(normal, null));
		assertEquals(normal, QuestGoal.routeFor(normal, QuestGoal.plan(graph(), "", set(), account(new HashMap<>()))));
		assertEquals(Arrays.asList("U", "V", "X", "W", "Y", "Z"),
			QuestGoal.routeFor(normal, plan("Z", account(new HashMap<>()))));
	}

	@Test
	public void vitalsGoalsAreTheNeedsAsLevels()
	{
		Map<String, Integer> levels = new HashMap<>();
		levels.put("Magic", 75);
		QuestGoal.Plan plan = plan("Z", account(levels));

		assertEquals(Arrays.asList("Attack", "Mining"),
			Arrays.asList(plan.needs().get(0).skill(), plan.needs().get(1).skill()));
	}

	private static QuestGoal.Need find(QuestGoal.Plan plan, String skill)
	{
		for (QuestGoal.Need need : plan.needs())
		{
			if (need.skill().equalsIgnoreCase(skill))
			{
				return need;
			}
		}
		return null;
	}

	private static QuestGoal.Need need(QuestGoal.Plan plan, String skill)
	{
		QuestGoal.Need found = find(plan, skill);
		assertNotNull("need for " + skill, found);
		return found;
	}
}
