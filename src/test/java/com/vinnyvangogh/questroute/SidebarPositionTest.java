package com.vinnyvangogh.questroute;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

/** The sidebar position setting is gone: RuneLite's drag order replaces it. */
public class SidebarPositionTest
{
	private static final Path CONFIG_SOURCE =
		Path.of("src/main/java/com/vinnyvangogh/questroute/QuestRouteConfig.java");

	@Test
	public void sidebarPositionSettingIsNotDeclared() throws IOException
	{
		String source = Files.readString(CONFIG_SOURCE);
		assertFalse(source.contains("sidebarPosition"));
		assertFalse(source.contains("Sidebar position"));
	}

	@Test
	public void navButtonUsesFixedPriority()
	{
		assertEquals(7, QuestRoutePlugin.NAV_PRIORITY);
	}
}
