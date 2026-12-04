package com.vinnyvangogh.questpath;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class QuestSearchTest
{
	@Test
	public void textOrAPickedStatusIsASearch()
	{
		assertTrue(QuestpathPanel.searching("shilo village", null));
		assertTrue(QuestpathPanel.searching("", QuestStatus.COMPLETE));
	}

	@Test
	public void anEmptyOrBlankBoxIsNot()
	{
		assertFalse(QuestpathPanel.searching("", null));
		assertFalse(QuestpathPanel.searching("   ", null));
		assertFalse(QuestpathPanel.searching(null, null));
	}
}
