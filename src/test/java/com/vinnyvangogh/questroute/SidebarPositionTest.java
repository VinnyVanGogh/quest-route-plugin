package com.vinnyvangogh.questroute;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.PluginPanel;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class SidebarPositionTest
{
	private static final Path CONFIG_SOURCE =
		Path.of("src/main/java/com/vinnyvangogh/questroute/QuestRouteConfig.java");

	@Test
	public void defaultSidebarPositionIsSeven()
	{
		QuestRouteConfig config = new QuestRouteConfig()
		{
		};
		assertEquals(7, config.sidebarPosition());
	}

	@Test
	public void swapRemovesOldButtonAndAddsNewOneWithNewPriorityAndSamePanel()
	{
		PluginPanel panel = new PluginPanel(false)
		{
		};
		NavigationButton old = NavigationButton.builder()
			.tooltip("Quest Route")
			.icon(null)
			.priority(7)
			.panel(panel)
			.build();
		List<NavigationButton> removed = new ArrayList<>();
		List<NavigationButton> added = new ArrayList<>();

		NavigationButton made = QuestRoutePlugin.swapNavButton(removed::add, added::add, old, -5);

		assertEquals(List.of(old), removed);
		assertEquals(List.of(made), added);
		assertNotSame(old, made);
		assertEquals(-5, made.getPriority());
		assertSame(panel, made.getPanel());
		assertEquals("Quest Route", made.getTooltip());
	}

	@Test
	public void sidebarPositionKeyIsDeclaredInTheConfigGroup() throws IOException
	{
		String source = Files.readString(CONFIG_SOURCE);
		assertTrue(source.contains("keyName = \"sidebarPosition\""));
		assertTrue(source.contains("@Range(min = -99, max = 99)"));
	}
}
