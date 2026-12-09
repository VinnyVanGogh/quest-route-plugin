package com.vinnyvangogh.questroute;

import com.google.gson.Gson;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import net.runelite.api.ChatMessageType;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Pins {@link QuestStateCache}, {@link QuestItems#signature()},
 * {@link QuestItems#totalsById()}, {@link OverlayTheme#panelImage(int, int)},
 * and {@link Ui} font caching.
 */
public class QuestStateCacheTest
{
	private static QuestStateCache cacheFor(Map<String, QuestState> backing, AtomicInteger scans)
	{
		return new QuestStateCache(sink ->
		{
			scans.incrementAndGet();
			for (Map.Entry<String, QuestState> entry : backing.entrySet())
			{
				sink.accept(entry.getKey(), entry.getValue());
			}
		});
	}

	@Test
	public void singleScanPopulatesBothSetsAndReusesAcrossCalls()
	{
		Map<String, QuestState> world = new LinkedHashMap<>();
		world.put("Cook's Assistant", QuestState.FINISHED);
		world.put("Dragon Slayer I", QuestState.IN_PROGRESS);
		world.put("Monkey Madness I", QuestState.NOT_STARTED);
		AtomicInteger scans = new AtomicInteger();
		QuestStateCache cache = cacheFor(world, scans);

		cache.ensure(10, false);
		Set<String> firstCompleted = cache.completed();
		Set<String> firstInProgress = cache.inProgress();
		cache.ensure(10, false);
		cache.ensure(11, false);

		assertEquals("only one scan across repeated reads", 1, scans.get());
		assertEquals(Set.of("Cook's Assistant"), firstCompleted);
		assertEquals(Set.of("Dragon Slayer I"), firstInProgress);
		assertSame(firstCompleted, cache.completed());
		assertSame(firstInProgress, cache.inProgress());
		assertTrue(cache.isSettled());
	}

	@Test
	public void pollSkipsWhenClean()
	{
		Map<String, QuestState> world = new LinkedHashMap<>();
		world.put("Cook's Assistant", QuestState.FINISHED);
		AtomicInteger scans = new AtomicInteger();
		QuestStateCache cache = cacheFor(world, scans);

		cache.ensure(1, false);
		assertEquals(1, scans.get());

		for (int tick = 2; tick <= 50; tick++)
		{
			assertEquals(QuestStateCache.POLL_SKIPPED, cache.poll(tick));
		}
		assertEquals("no scans without varbit invalidation", 1, scans.get());
	}

	@Test
	public void continuousVarbitSpamIsThrottledAndNeverDropsQuestStart()
	{
		Map<String, QuestState> world = new LinkedHashMap<>();
		world.put("Cook's Assistant", QuestState.FINISHED);
		AtomicInteger scans = new AtomicInteger();
		QuestStateCache cache = cacheFor(world, scans);

		cache.ensure(100, false);
		assertEquals(1, scans.get());

		world.put("Dragon Slayer I", QuestState.IN_PROGRESS);
		for (int tick = 101; tick < 100 + QuestStateCache.RESCAN_COOLDOWN_TICKS; tick++)
		{
			cache.markDirty();
			assertEquals("throttled during cooldown at tick " + tick,
				QuestStateCache.POLL_SKIPPED, cache.poll(tick));
		}
		assertEquals(1, scans.get());

		assertEquals(QuestStateCache.POLL_CHANGED, cache.poll(100 + QuestStateCache.RESCAN_COOLDOWN_TICKS));
		assertEquals(2, scans.get());
		assertEquals(Set.of("Dragon Slayer I"), cache.inProgress());
	}

	@Test
	public void quietTicksAllowImmediateScanOnNextVarbit()
	{
		Map<String, QuestState> world = new LinkedHashMap<>();
		world.put("Cook's Assistant", QuestState.FINISHED);
		AtomicInteger scans = new AtomicInteger();
		QuestStateCache cache = cacheFor(world, scans);

		cache.ensure(10, false);
		world.put("Waterfall Quest", QuestState.IN_PROGRESS);
		cache.markDirty();

		assertEquals(QuestStateCache.POLL_CHANGED, cache.poll(10 + QuestStateCache.RESCAN_COOLDOWN_TICKS));
		assertEquals(2, scans.get());
	}

	@Test
	public void urgentMarkBypassesCooldownImmediately()
	{
		Map<String, QuestState> world = new LinkedHashMap<>();
		world.put("Cook's Assistant", QuestState.FINISHED);
		AtomicInteger scans = new AtomicInteger();
		QuestStateCache cache = cacheFor(world, scans);

		cache.ensure(100, false);
		world.put("Sheep Shearer", QuestState.FINISHED);
		cache.markUrgent();

		assertEquals("quest-point change must not wait for cooldown",
			QuestStateCache.POLL_CHANGED, cache.poll(101));
		assertEquals(2, scans.get());
		assertTrue(cache.completed().contains("Sheep Shearer"));
	}

	@Test
	public void questCompletionChatMessageMatcherIdentifiesQuestCompletions()
	{
		assertTrue(QuestStateCache.isQuestCompletionMessage(
			ChatMessageType.GAMEMESSAGE, "Congratulations, you've completed a quest: <col=0000ff>Cook's Assistant</col>"));
		assertTrue(QuestStateCache.isQuestCompletionMessage(
			ChatMessageType.MESBOX, "You have completed Romeo & Juliet!"));
		assertFalse(QuestStateCache.isQuestCompletionMessage(
			ChatMessageType.PUBLICCHAT, "Congratulations, you've completed a quest: Fake"));
		assertFalse(QuestStateCache.isQuestCompletionMessage(
			ChatMessageType.GAMEMESSAGE, "You swing your pick at the rock."));
		assertFalse(QuestStateCache.isQuestCompletionMessage(ChatMessageType.GAMEMESSAGE, null));
	}

	@Test
	public void loginEmptyScansBypassCooldownUntilSettled()
	{
		Map<String, QuestState> world = new LinkedHashMap<>();
		AtomicInteger scans = new AtomicInteger();
		QuestStateCache cache = cacheFor(world, scans);

		cache.ensure(1, false);
		assertTrue(cache.completed().isEmpty());
		assertFalse(cache.isSettled());

		world.put("Cook's Assistant", QuestState.FINISHED);
		cache.markDirty();
		assertEquals(QuestStateCache.POLL_CHANGED, cache.poll(2));
		assertTrue(cache.isSettled());
		assertEquals(2, scans.get());
	}

	@Test
	public void genuinelyZeroQuestAccountSettlesAndThrottles()
	{
		Map<String, QuestState> world = new LinkedHashMap<>();
		AtomicInteger scans = new AtomicInteger();
		QuestStateCache cache = cacheFor(world, scans);

		for (int i = 1; i <= QuestStateCache.LOGIN_SETTLE_SCANS; i++)
		{
			cache.markDirty();
			assertEquals(QuestStateCache.POLL_UNCHANGED, cache.poll(i));
		}
		assertTrue("zero-quest account settles after LOGIN_SETTLE_SCANS", cache.isSettled());

		cache.markDirty();
		assertEquals("throttled once settled",
			QuestStateCache.POLL_SKIPPED, cache.poll(QuestStateCache.LOGIN_SETTLE_SCANS + 1));
	}

	@Test
	public void explicitRefreshRescansOnlyWhenDirty()
	{
		Map<String, QuestState> world = new LinkedHashMap<>();
		world.put("Cook's Assistant", QuestState.FINISHED);
		AtomicInteger scans = new AtomicInteger();
		QuestStateCache cache = cacheFor(world, scans);

		cache.ensure(10, true);
		assertEquals(1, scans.get());

		cache.ensure(11, true);
		assertEquals("clean cache skips rescan even with refreshIfDirty", 1, scans.get());

		world.put("Imp Catcher", QuestState.FINISHED);
		cache.markDirty();
		cache.ensure(11, true);
		assertEquals(2, scans.get());
		assertTrue(cache.completed().contains("Imp Catcher"));
	}

	@Test
	public void clearDropsStateAndTickResetDoesNotStall()
	{
		Map<String, QuestState> world = new LinkedHashMap<>();
		world.put("Cook's Assistant", QuestState.FINISHED);
		AtomicInteger scans = new AtomicInteger();
		QuestStateCache cache = cacheFor(world, scans);

		cache.ensure(500, false);
		cache.markDirty();
		assertEquals(QuestStateCache.POLL_UNCHANGED, cache.poll(1));
		assertEquals(2, scans.get());

		cache.clear();
		assertFalse(cache.isSettled());
		assertTrue(cache.completed().isEmpty());
		cache.ensure(2, false);
		assertEquals(3, scans.get());
	}

	@Test
	public void worstCaseVarbitSpamBoundsScanRate()
	{
		Map<String, QuestState> world = new LinkedHashMap<>();
		world.put("Cook's Assistant", QuestState.FINISHED);
		AtomicInteger scans = new AtomicInteger();
		QuestStateCache cache = cacheFor(world, scans);

		cache.ensure(0, false);
		int ticks = 800;
		for (int tick = 1; tick <= ticks; tick++)
		{
			cache.markDirty();
			cache.poll(tick);
		}
		assertEquals("at most one scan per cooldown window under constant varbit spam",
			1 + ticks / QuestStateCache.RESCAN_COOLDOWN_TICKS, scans.get());
	}

	@Test
	public void localRouteWithPrecomputedVerdictsMatchesFreshPass() throws Exception
	{
		QuestGraph graph = QuestGraph.load(new Gson());
		PlayerState account = new PlayerState(new HashMap<>(), new HashMap<>(),
			Set.of("Cook's Assistant"), Collections.emptyList());
		EnumSet<LocalProfile.QuestType> all = EnumSet.allOf(LocalProfile.QuestType.class);

		List<String> direct = LocalRoute.of(graph, account, all, null);
		List<String> reused = LocalRoute.of(graph, account, QuestVerdicts.of(graph, account), all, null);
		assertEquals(direct, reused);
	}

	@Test
	public void shopItemSkipsVersionTracksMutations()
	{
		ShopItemSkips skips = new ShopItemSkips();
		int v0 = skips.version();
		skips.unskip("Bucket");
		assertEquals("unskipping absent item does not bump version", v0, skips.version());
		skips.clear();
		assertEquals("clearing empty skips does not bump version", v0, skips.version());

		skips.skip("Bucket");
		int v1 = skips.version();
		assertTrue(v1 > v0);
		skips.unskip("Bucket");
		int v2 = skips.version();
		assertTrue(v2 > v1);
		skips.skip("Rope");
		int v3 = skips.version();
		skips.clear();
		assertTrue(skips.version() > v3);
	}

	@Test
	public void questItemsSignatureAndTotalsByIdAreCachedAndInvalidateOnMembersOnly() throws Exception
	{
		QuestGraph graph = QuestGraph.load(new Gson());
		PlayerState account = new PlayerState(new HashMap<>(), new HashMap<>(),
			Collections.emptySet(), Collections.emptyList());
		QuestItems items = QuestItems.of(graph, account, Collections.emptyMap(), true);

		int sig1 = items.signature();
		int sig2 = items.signature();
		assertEquals(sig1, sig2);

		Map<Integer, QuestItems.Total> byId1 = items.totalsById();
		Map<Integer, QuestItems.Total> byId2 = items.totalsById();
		assertSame("totalsById reuses cached map across calls", byId1, byId2);
		assertFalse("unresolved itemId 0 must not be indexed", byId1.containsKey(0));
		assertFalse(byId1.isEmpty());

		items.withMembersOnly(id -> true);
		assertNotEquals("withMembersOnly invalidates cached signature", sig1, items.signature());
	}

	@Test
	public void overlayThemePanelImageCachesPerSizeAndBoundsEntries()
	{
		OverlayTheme.clearPanelCache();
		BufferedImage a1 = OverlayTheme.panelImage(200, 120);
		BufferedImage a2 = OverlayTheme.panelImage(200, 120);
		BufferedImage b = OverlayTheme.panelImage(200, 140);

		assertSame("same panel size returns cached image", a1, a2);
		assertNotSame("different panel size builds distinct image", a1, b);
		assertEquals(OverlayTheme.EDGE.getRGB(), a1.getRGB(0, 0));

		// Render via OverlayTheme.panel onto a canvas and verify outer border pixel.
		BufferedImage canvas = new BufferedImage(200, 120, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = canvas.createGraphics();
		try
		{
			OverlayTheme.panel(g, 200, 120);
			OverlayTheme.panel(g, 0, 0);
		}
		finally
		{
			g.dispose();
		}
		assertEquals(OverlayTheme.EDGE.getRGB(), canvas.getRGB(0, 0));

		// Fill beyond cache limit: oldest entry is evicted cleanly.
		for (int i = 0; i < OverlayTheme.PANEL_CACHE_LIMIT + 4; i++)
		{
			OverlayTheme.panelImage(100 + i, 80);
		}
		assertNotSame("evicted size rebuilds cleanly", a1, OverlayTheme.panelImage(200, 120));
	}

	@Test
	public void uiBoldReusesCachedSmallBoldFont()
	{
		assertSame(Ui.SMALL_BOLD, Ui.bold("Heading", Color.WHITE).getFont());
	}

	@Test
	public void panelSkipsSkillAndGroupRebuildsOnUnrelatedXpAndUnchangedGroupState() throws Exception
	{
		QuestGraph graph = QuestGraph.load(new Gson());
		PlayerState account = new PlayerState(Collections.emptyMap(), Collections.emptyMap(),
			Collections.emptySet(), Collections.emptyList());
		AtomicInteger plansBuilt = new AtomicInteger();
		QuestRoutePanel panel = BuildRulesEditorTest.newTestPanel(null,
			(skill, target) ->
			{
				plansBuilt.incrementAndGet();
				return SkillPlan.of(graph, account, new QuestClassifier(graph, account), skill, target);
			});

		CombatStats stats = new CombatStats(1, 1, 1, 10, 1, 1, 1);
		Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
		Map<Skill, Integer> xpMap = new EnumMap<>(Skill.class);
		levels.put(Skill.ATTACK, 1);
		xpMap.put(Skill.ATTACK, 0);
		levels.put(Skill.WOODCUTTING, 1);
		xpMap.put(Skill.WOODCUTTING, 0);

		panel.update(stats, SkillXp.of(levels, xpMap), Collections.emptyList(), null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});
		int afterFirst = plansBuilt.get();
		assertTrue(afterFirst >= 1);

		// Unrelated non-combat, non-selected skill XP drop must not rebuild Skills tab.
		xpMap.put(Skill.WOODCUTTING, 25);
		panel.update(stats, SkillXp.of(levels, xpMap), Collections.emptyList(), null, null, null, null, null);
		SwingUtilities.invokeAndWait(() -> {});
		assertEquals("unrelated skill XP must not rebuild Skills tab", afterFirst, plansBuilt.get());

		// Repeated unchanged NOT_IN_PARTY group view must not rebuild Group tab.
		panel.updateGroup(GroupView.of(GroupView.State.NOT_IN_PARTY, false));
		SwingUtilities.invokeAndWait(() -> {});
		JLabel groupLabelBefore = findLabelContaining(panel, "Join a RuneLite party");
		panel.updateGroup(GroupView.of(GroupView.State.NOT_IN_PARTY, false));
		SwingUtilities.invokeAndWait(() -> {});
		JLabel groupLabelAfter = findLabelContaining(panel, "Join a RuneLite party");
		assertSame("unchanged NOT_IN_PARTY group view must not recreate labels", groupLabelBefore, groupLabelAfter);
	}

	private static JLabel findLabelContaining(Container root, String needle)
	{
		for (Component c : root.getComponents())
		{
			if (c instanceof JLabel && ((JLabel) c).getText() != null && ((JLabel) c).getText().contains(needle))
			{
				return (JLabel) c;
			}
			if (c instanceof Container)
			{
				JLabel found = findLabelContaining((Container) c, needle);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}
}
