package com.vinnyvangogh.questroute;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import net.runelite.api.MenuAction;
import net.runelite.client.events.OverlayMenuClicked;
import net.runelite.client.ui.overlay.OverlayMenuEntry;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Tests for the What's New overlay: two-minute lifetime, Shift + right-click dismiss,
 * showing once per version and on first enable, staying off when the switch
 * is off, on-demand replay, and rendering through the shared overlay rows.
 */
public class WhatsNewOverlayTest
{
	private static final Instant T0 = Instant.parse("2026-12-05T12:00:00Z");

	@Test
	public void staysVisibleForTwoMinutesThenExpires()
	{
		assertEquals(Duration.ofMinutes(2), WhatsNewOverlay.LIFETIME);

		WhatsNewOverlay.Banner banner = new WhatsNewOverlay.Banner();
		List<String> lines = UpdateNotes.replay();
		banner.showAuto(lines, T0);

		assertEquals(lines, banner.active(T0, true));
		assertEquals(lines, banner.active(T0.plusSeconds(119), true));
		assertTrue("should expire at exactly two minutes",
			banner.active(T0.plus(Duration.ofMinutes(2)), true).isEmpty());
		assertTrue("should stay expired afterwards",
			banner.active(T0.plusSeconds(125), true).isEmpty());
	}

	@Test
	public void dismissHidesBeforeTwoMinutes()
	{
		WhatsNewOverlay.Banner banner = new WhatsNewOverlay.Banner();
		banner.showAuto(UpdateNotes.replay(), T0);

		assertFalse(banner.active(T0.plusSeconds(10), true).isEmpty());
		banner.dismiss();
		assertTrue(banner.active(T0.plusSeconds(11), true).isEmpty());
	}

	@Test
	public void showsOncePerVersionAndKeepsActiveBannerAcrossHops()
	{
		WhatsNewOverlay.Banner banner = new WhatsNewOverlay.Banner();
		String stored = "";

		// First login after update: shows and records version.
		List<String> first = UpdateNotes.toShow(stored, true, false);
		if (UpdateNotes.needsRecord(stored))
		{
			stored = UpdateNotes.VERSION;
		}
		banner.showAuto(first, T0);
		assertEquals(UpdateNotes.replay(), banner.active(T0, true));

		// World hop 30s later: version is already recorded so toShow is empty,
		// and the still-active overlay is not wiped prematurely.
		List<String> onHop = UpdateNotes.toShow(stored, true, false);
		assertTrue(onHop.isEmpty());
		banner.showAuto(onHop, T0.plusSeconds(30));
		assertEquals(UpdateNotes.replay(), banner.active(T0.plusSeconds(30), true));

		// After dismissal, another login on the same version stays quiet.
		banner.dismiss();
		banner.showAuto(UpdateNotes.toShow(stored, true, false), T0.plusSeconds(40));
		assertTrue(banner.active(T0.plusSeconds(40), true).isEmpty());

		// An upgrade from an older version shows once again.
		banner.showAuto(UpdateNotes.toShow("0.9.0", true, true), T0.plusSeconds(50));
		assertEquals(UpdateNotes.replay(), banner.active(T0.plusSeconds(50), true));
	}

	@Test
	public void firstEnableWhileLoggedInShowsWelcomeOnce()
	{
		WhatsNewOverlay.Banner banner = new WhatsNewOverlay.Banner();
		String stored = "";

		List<String> first = UpdateNotes.toShow(stored, true, true);
		if (UpdateNotes.needsRecord(stored))
		{
			stored = UpdateNotes.VERSION;
		}
		banner.showAuto(first, T0);

		assertEquals(Collections.singletonList(UpdateNotes.WELCOME), banner.active(T0, true));
		banner.dismiss();

		// Re-enabling on the same version does not show again.
		banner.showAuto(UpdateNotes.toShow(stored, true, true), T0.plusSeconds(5));
		assertTrue(banner.active(T0.plusSeconds(5), true).isEmpty());
	}

	@Test
	public void offWhenTheSwitchIsOff()
	{
		WhatsNewOverlay.Banner banner = new WhatsNewOverlay.Banner();

		// Update arrival with switch off: nothing shown, version still needs recording.
		List<String> onUpdate = UpdateNotes.toShow("", false, false);
		assertTrue(onUpdate.isEmpty());
		assertTrue(UpdateNotes.needsRecord(""));
		banner.showAuto(onUpdate, T0);
		assertTrue(banner.active(T0, false).isEmpty());

		// First enable with switch off: nothing shown.
		List<String> onFirstEnable = UpdateNotes.toShow("", false, true);
		assertTrue(onFirstEnable.isEmpty());
		banner.showAuto(onFirstEnable, T0);
		assertTrue(banner.active(T0, false).isEmpty());

		// Flipping the switch off while an auto-shown notice is visible hides it immediately.
		banner.showAuto(UpdateNotes.replay(), T0);
		assertFalse(banner.active(T0.plusSeconds(5), true).isEmpty());
		assertTrue(banner.active(T0.plusSeconds(5), false).isEmpty());
	}

	@Test
	public void onDemandReplayShowsEvenWhenAutoSwitchIsOffAndResetsTimer()
	{
		WhatsNewOverlay.Banner banner = new WhatsNewOverlay.Banner();
		banner.showOnDemand(UpdateNotes.replay(), T0);

		assertEquals(UpdateNotes.replay(), banner.active(T0, false));
		assertEquals(UpdateNotes.replay(), banner.active(T0.plusSeconds(119), false));
		assertTrue(banner.active(T0.plus(Duration.ofMinutes(2)), false).isEmpty());

		// Clicking What's new again after expiry starts a fresh two-minute window.
		Instant later = T0.plus(Duration.ofMinutes(5));
		banner.showOnDemand(UpdateNotes.replay(), later);
		assertEquals(UpdateNotes.replay(), banner.active(later.plusSeconds(60), false));
		banner.dismiss();
		assertTrue(banner.active(later.plusSeconds(61), false).isEmpty());
	}

	@Test
	public void overlayEnabledTracksTimerDismissAndSwitch()
	{
		final Instant[] now = { T0 };
		WhatsNewOverlay.Banner banner = new WhatsNewOverlay.Banner();
		QuestRouteConfig switchOn = new QuestRouteConfig()
		{
		};
		QuestRouteConfig switchOff = new QuestRouteConfig()
		{
			@Override
			public boolean showUpdateNotes()
			{
				return false;
			}
		};
		WhatsNewOverlay overlay = new WhatsNewOverlay(null, switchOn, null, banner, () -> now[0]);

		assertFalse(overlay.enabled(switchOn));
		banner.showAuto(UpdateNotes.replay(), T0);
		assertTrue(overlay.enabled(switchOn));
		assertFalse(overlay.enabled(switchOff));

		now[0] = T0.plus(WhatsNewOverlay.LIFETIME);
		assertFalse(overlay.enabled(switchOn));

		// On-demand works even with the auto-show switch off.
		banner.showOnDemand(UpdateNotes.replay(), now[0]);
		assertTrue(overlay.enabled(switchOff));
		banner.dismiss();
		assertFalse(overlay.enabled(switchOff));
	}

	@Test
	public void rightClickDismissMenuEntryDismissesOverlay()
	{
		QuestRoutePlugin plugin = new QuestRoutePlugin();
		WhatsNewOverlay overlay = new WhatsNewOverlay(plugin, null, null, plugin.whatsNewBanner(), () -> T0);

		boolean hasDismiss = overlay.getMenuEntries().stream().anyMatch(entry ->
			entry.getMenuAction() == MenuAction.RUNELITE_OVERLAY
				&& WhatsNewOverlay.DISMISS.equals(entry.getOption()));
		assertTrue("overlay must offer a right-click Dismiss menu entry", hasDismiss);

		plugin.whatsNewBanner().showAuto(UpdateNotes.replay(), T0);
		assertFalse(plugin.whatsNewBanner().active(T0, true).isEmpty());

		// A non-Dismiss menu entry does not dismiss the overlay.
		plugin.onOverlayMenuClicked(new OverlayMenuClicked(
			new OverlayMenuEntry(MenuAction.RUNELITE_OVERLAY_CONFIG, "Configure", "Quest Route What's new"),
			overlay));
		assertFalse(plugin.whatsNewBanner().active(T0, true).isEmpty());

		// Clicking Dismiss clears it immediately.
		plugin.onOverlayMenuClicked(new OverlayMenuClicked(
			new OverlayMenuEntry(MenuAction.RUNELITE_OVERLAY, WhatsNewOverlay.DISMISS, "What's new"),
			overlay));
		assertTrue(plugin.whatsNewBanner().active(T0, true).isEmpty());
	}

	@Test
	public void rowsForFormatsNotesWelcomeAndEmptyAndMeasuresCleanly()
	{
		assertTrue(WhatsNewOverlay.rowsFor(null).isEmpty());
		assertTrue(WhatsNewOverlay.rowsFor(Collections.emptyList()).isEmpty());

		List<OverlayRow> welcomeRows = WhatsNewOverlay.rowsFor(Collections.singletonList(UpdateNotes.WELCOME));
		assertEquals(3, welcomeRows.size());

		List<OverlayRow> fullRows = WhatsNewOverlay.rowsFor(UpdateNotes.replay());
		assertEquals(UpdateNotes.replay().size() + 2, fullRows.size());

		BufferedImage canvas = new BufferedImage(320, 600, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = canvas.createGraphics();
		try
		{
			OverlayContext ctx = new OverlayContext(null, OverlayDisplayMode.ICONS_ONLY,
				false, true, OverlayListLength.EVERYTHING);
			int totalHeight = 0;
			for (OverlayRow row : fullRows)
			{
				int h = row.height(g, ctx, OverlayWidth.WIDE.pixels() - OverlayTheme.PAD * 2);
				assertTrue("every row should have positive height", h > 0);
				row.draw(g, ctx, OverlayTheme.PAD, totalHeight, OverlayWidth.WIDE.pixels() - OverlayTheme.PAD * 2);
				totalHeight += h + OverlayTheme.ROW_GAP;
			}
			assertTrue(totalHeight > 50);
		}
		finally
		{
			g.dispose();
		}
	}

	@Test
	public void updateNotesNoLongerPostToChat() throws IOException
	{
		String source = Files.readString(Path.of("src/main/java/com/vinnyvangogh/questroute/QuestRoutePlugin.java"));
		assertFalse("update notes should no longer use postNoteLines", source.contains("postNoteLines"));
		assertFalse("update notes should no longer post CONSOLE chat messages",
			source.contains("ChatMessageType.CONSOLE"));
	}

	@Test
	public void overlayDismissHintRequiresShiftRightClick() throws IOException
	{
		List<OverlayRow> welcomeRows = WhatsNewOverlay.rowsFor(Collections.singletonList(UpdateNotes.WELCOME));
		String lastWelcome = welcomeRows.get(welcomeRows.size() - 1).text();
		assertTrue("rowsFor last row must contain Shift: " + lastWelcome, lastWelcome.contains("Shift"));
		assertEquals("Shift + right-click to dismiss.", lastWelcome);

		List<OverlayRow> fullRows = WhatsNewOverlay.rowsFor(UpdateNotes.replay());
		String lastFull = fullRows.get(fullRows.size() - 1).text();
		assertTrue("rowsFor last row must contain Shift: " + lastFull, lastFull.contains("Shift"));
		assertEquals("Shift + right-click to dismiss.", lastFull);

		// No overlay source or doc may tell the player plain "Right-click to dismiss" without Shift.
		for (Path root : new Path[] { Path.of("src/main/java"), Path.of("README.md"), Path.of("docs") })
		{
			if (!Files.exists(root))
			{
				continue;
			}
			try (java.util.stream.Stream<Path> walk = Files.walk(root))
			{
				for (Path file : walk.filter(Files::isRegularFile).collect(java.util.stream.Collectors.toList()))
				{
					String name = file.getFileName().toString();
					if (!name.endsWith(".java") && !name.endsWith(".md"))
					{
						continue;
					}
					String content = Files.readString(file);
					String lower = content.toLowerCase(java.util.Locale.ROOT);
					int idx = 0;
					while ((idx = lower.indexOf("right-click to dismiss", idx)) >= 0)
					{
						String before = lower.substring(Math.max(0, idx - 10), idx);
						assertTrue(file + " says plain right-click to dismiss without Shift",
							before.contains("shift"));
						idx += "right-click to dismiss".length();
					}
				}
			}
		}
	}
}
