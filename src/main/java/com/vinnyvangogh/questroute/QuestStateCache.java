package com.vinnyvangogh.questroute;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.runelite.api.ChatMessageType;
import net.runelite.api.QuestState;

/**
 * Caches quest completion and in-progress sets from a single pass over
 * RuneLite's quest list instead of running ~180 client scripts per lookup and
 * every varbit tick. Client thread only.
 */
final class QuestStateCache
{
	/** Minimum game ticks between non-urgent varbit-driven rescans (~4.8 s). */
	static final int RESCAN_COOLDOWN_TICKS = 8;
	/** Consecutive empty scans after login before throttling engages. */
	static final int LOGIN_SETTLE_SCANS = 3;

	static final int POLL_SKIPPED = 0;
	static final int POLL_UNCHANGED = 1;
	static final int POLL_CHANGED = 2;

	private final Consumer<BiConsumer<String, QuestState>> reader;
	private Set<String> completed = Collections.emptySet();
	private Set<String> inProgress = Collections.emptySet();
	private boolean primed;
	private boolean dirty;
	private boolean urgent;
	private boolean settled;
	private int emptyScans;
	private int lastScanTick;

	QuestStateCache(Consumer<BiConsumer<String, QuestState>> reader)
	{
		this.reader = reader;
	}

	static boolean isQuestCompletionMessage(ChatMessageType type, String message)
	{
		return (type == ChatMessageType.GAMEMESSAGE || type == ChatMessageType.MESBOX)
			&& message != null
			&& (message.contains("Congratulations, you've completed") || message.contains("You have completed "));
	}

	void markDirty()
	{
		dirty = true;
	}

	void markUrgent()
	{
		dirty = true;
		urgent = true;
	}

	void clear()
	{
		completed = Collections.emptySet();
		inProgress = Collections.emptySet();
		primed = false;
		dirty = false;
		urgent = false;
		settled = false;
		emptyScans = 0;
		lastScanTick = 0;
	}

	boolean isSettled()
	{
		return settled;
	}

	Set<String> completed()
	{
		return completed;
	}

	Set<String> inProgress()
	{
		return inProgress;
	}

	int poll(int tick)
	{
		if (!dirty || (primed && !urgent && settled && tick >= lastScanTick && (long) tick - lastScanTick < RESCAN_COOLDOWN_TICKS))
		{
			return POLL_SKIPPED;
		}
		return scan(tick);
	}

	void ensure(int tick, boolean refreshIfDirty)
	{
		if (!primed || urgent || (dirty && (!settled || refreshIfDirty)))
		{
			scan(tick);
		}
	}

	private int scan(int tick)
	{
		Set<String> prevC = completed;
		Set<String> prevP = inProgress;
		Set<String> nextC = new HashSet<>();
		Set<String> nextP = new HashSet<>();
		reader.accept((name, state) -> collect(name, state, nextC, nextP));
		completed = freeze(nextC);
		inProgress = freeze(nextP);
		primed = true;
		dirty = false;
		urgent = false;
		lastScanTick = tick;
		updateSettled();
		return prevC.equals(completed) && prevP.equals(inProgress) ? POLL_UNCHANGED : POLL_CHANGED;
	}

	private static void collect(String name, QuestState state, Set<String> done, Set<String> active)
	{
		if (name == null)
		{
			return;
		}
		if (state == QuestState.FINISHED)
		{
			done.add(name);
		}
		else if (state == QuestState.IN_PROGRESS)
		{
			active.add(name);
		}
	}

	private static Set<String> freeze(Set<String> set)
	{
		return set.isEmpty() ? Collections.emptySet() : Collections.unmodifiableSet(set);
	}

	private void updateSettled()
	{
		if (!completed.isEmpty() || !inProgress.isEmpty())
		{
			settled = true;
			emptyScans = 0;
		}
		else if (!settled && ++emptyScans >= LOGIN_SETTLE_SCANS)
		{
			settled = true;
		}
	}
}
