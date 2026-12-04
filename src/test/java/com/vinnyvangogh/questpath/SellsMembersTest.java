package com.vinnyvangogh.questpath;

import java.util.EnumSet;
import net.runelite.api.GameState;
import net.runelite.api.WorldType;
import org.junit.Test;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** The buy list's "is this a members world": a free world carries no type flags. */
public class SellsMembersTest
{
	@Test
	public void loggedInOnlyTheMembersFlagCounts()
	{
		assertFalse(QuestpathPlugin.sellsMembers(GameState.LOGGED_IN, EnumSet.noneOf(WorldType.class)));
		assertTrue(QuestpathPlugin.sellsMembers(GameState.LOGGED_IN, EnumSet.of(WorldType.MEMBERS)));
	}

	@Test
	public void beforeLoginNothingIsHidden()
	{
		assertTrue(QuestpathPlugin.sellsMembers(GameState.LOGIN_SCREEN, EnumSet.noneOf(WorldType.class)));
		assertTrue(QuestpathPlugin.sellsMembers(null, null));
	}
}
