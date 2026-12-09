package com.vinnyvangogh.questroute;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;
import net.runelite.api.MenuAction;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * On-screen "What's new" notice, shown once after an update or first enable
 * (and on demand from the sidebar), for two minutes or until dismissed.
 */
class WhatsNewOverlay extends QuestRouteOverlay
{
	static final String DISMISS = "Dismiss";
	static final Duration LIFETIME = Duration.ofMinutes(2);

	private final Banner banner;
	private final Supplier<Instant> clock;

	WhatsNewOverlay(QuestRoutePlugin plugin, QuestRouteConfig config, OverlayIcons icons, Banner banner)
	{
		this(plugin, config, icons, banner, Instant::now);
	}

	WhatsNewOverlay(QuestRoutePlugin plugin, QuestRouteConfig config, OverlayIcons icons,
		Banner banner, Supplier<Instant> clock)
	{
		super(plugin, config, icons, "What's new");
		this.banner = banner;
		this.clock = clock;
		setPosition(OverlayPosition.TOP_CENTER);
		addMenuEntry(MenuAction.RUNELITE_OVERLAY, DISMISS, "What's new");
	}

	@Override
	boolean enabled(QuestRouteConfig config)
	{
		return !banner.active(clock.get(), config.showUpdateNotes()).isEmpty();
	}

	@Override
	List<OverlayRow> rows(OverlaySnapshot snapshot, OverlayContext ctx)
	{
		return rowsFor(banner.active(clock.get(), config.showUpdateNotes()));
	}

	static List<OverlayRow> rowsFor(List<String> lines)
	{
		if (lines == null || lines.isEmpty())
		{
			return Collections.emptyList();
		}
		List<OverlayRow> rows = new ArrayList<>(lines.size() + 2);
		if (lines.size() == 1)
		{
			rows.add(OverlayRow.note(lines.get(0), OverlayTheme.TEXT));
		}
		else
		{
			rows.add(OverlayRow.hero(lines.get(0), OverlayTheme.TEXT));
			for (int i = 1; i < lines.size(); i++)
			{
				rows.add(OverlayRow.note("- " + lines.get(i), OverlayTheme.TEXT));
			}
		}
		rows.add(OverlayRow.spacer(2));
		rows.add(OverlayRow.note("Shift + right-click to dismiss.", OverlayTheme.MUTED));
		return rows;
	}

	/**
	 * Timed, dismissable display state. Immutable snapshots in a volatile field
	 * so client-thread writes and render-thread reads never race, and expiry
	 * checks the clock rather than running a background thread.
	 */
	static final class Banner
	{
		private static final class Entry
		{
			final List<String> lines;
			final Instant expiresAt;
			final boolean onDemand;

			Entry(List<String> lines, Instant expiresAt, boolean onDemand)
			{
				this.lines = lines;
				this.expiresAt = expiresAt;
				this.onDemand = onDemand;
			}
		}

		private volatile Entry entry;

		void showAuto(List<String> lines, Instant now)
		{
			show(lines, now, false);
		}

		void showOnDemand(List<String> lines, Instant now)
		{
			show(lines, now, true);
		}

		private void show(List<String> lines, Instant now, boolean onDemand)
		{
			if (lines == null || lines.isEmpty() || now == null)
			{
				return;
			}
			entry = new Entry(Collections.unmodifiableList(new ArrayList<>(lines)),
				now.plus(LIFETIME), onDemand);
		}

		void dismiss()
		{
			entry = null;
		}

		List<String> active(Instant now, boolean autoEnabled)
		{
			Entry current = entry;
			if (current == null || now == null)
			{
				return Collections.emptyList();
			}
			if (!now.isBefore(current.expiresAt))
			{
				entry = null;
				return Collections.emptyList();
			}
			if (!current.onDemand && !autoEnabled)
			{
				return Collections.emptyList();
			}
			return current.lines;
		}
	}
}
