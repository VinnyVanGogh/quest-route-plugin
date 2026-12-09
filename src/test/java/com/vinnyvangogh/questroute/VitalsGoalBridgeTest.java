package com.vinnyvangogh.questroute;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.runelite.client.events.PluginMessage;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link VitalsGoalBridge}: plugin discovery without reflection,
 * fail-closed availability, and exact {@link PluginMessage} payload.
 */
public class VitalsGoalBridgeTest
{
	private static class FakeVitalsPlugin
	{
	}

	private static VitalsGoalBridge bridge(Supplier<Collection<?>> plugins, Predicate<Object> enabled,
		Consumer<Object> eventPoster)
	{
		return new VitalsGoalBridge(plugins, enabled, FakeVitalsPlugin.class.getName(), eventPoster);
	}

	@Test
	public void pluginClassNameMatchesCombatVitalsPlugin()
	{
		assertEquals("com.vinnyvangogh.combatvitals.CombatVitalsPlugin", VitalsGoalBridge.PLUGIN_CLASS_NAME);
	}

	@Test
	public void unavailableAndPostsNothingWhenVitalsIsNotInstalled()
	{
		List<Object> posted = new ArrayList<>();
		VitalsGoalBridge bridge = bridge(Collections::emptyList, p -> true, posted::add);

		assertFalse(bridge.available());
		assertFalse(bridge.setGoal("Attack", 65));
		assertTrue(posted.isEmpty());
	}

	@Test
	public void unavailableAndPostsNothingWhenVitalsIsDisabled()
	{
		List<Object> posted = new ArrayList<>();
		VitalsGoalBridge bridge = bridge(() -> List.of(new FakeVitalsPlugin()), p -> false, posted::add);

		assertFalse(bridge.available());
		assertFalse(bridge.setGoal("Attack", 65));
		assertTrue(posted.isEmpty());
	}

	@Test
	public void failsClosedWhenPluginDiscoveryThrows()
	{
		VitalsGoalBridge listThrows = bridge(() ->
		{
			throw new RuntimeException("plugin manager not ready");
		}, p -> true, e -> {});
		assertFalse(listThrows.available());

		VitalsGoalBridge enabledThrows = bridge(() -> List.of(new FakeVitalsPlugin()), p ->
		{
			throw new RuntimeException("enabled check failed");
		}, e -> {});
		assertFalse(enabledThrows.available());
	}

	@Test
	public void setGoalPostsExpectedPluginMessagePayload()
	{
		List<Object> posted = new ArrayList<>();
		VitalsGoalBridge bridge = bridge(() -> List.of(new FakeVitalsPlugin()), p -> true, posted::add);

		assertTrue(bridge.available());
		assertTrue(bridge.setGoal("Attack", 65));
		assertEquals(1, posted.size());

		PluginMessage message = (PluginMessage) posted.get(0);
		assertEquals("combat-vitals", message.getNamespace());
		assertEquals("goal", message.getName());
		assertEquals("Attack", message.getData().get("skill"));
		assertEquals(Integer.valueOf(65), message.getData().get("level"));
		assertEquals(2, message.getData().size());
	}

	@Test
	public void setGoalHandlesPosterFailureAndInvalidInputWithoutThrowing()
	{
		VitalsGoalBridge failing = bridge(() -> List.of(new FakeVitalsPlugin()), p -> true, e ->
		{
			throw new RuntimeException("bus error");
		});
		assertFalse(failing.setGoal("Attack", 65));

		VitalsGoalBridge asserting = bridge(() -> List.of(new FakeVitalsPlugin()), p -> true, e ->
		{
			throw new AssertionError("thread assertion");
		});
		assertFalse(asserting.setGoal("Attack", 65));

		List<Object> posted = new ArrayList<>();
		VitalsGoalBridge bridge = bridge(() -> List.of(new FakeVitalsPlugin()), p -> true, posted::add);
		assertFalse(bridge.setGoal(null, 65));
		assertFalse(bridge.setGoal("", 65));
		assertFalse(bridge.setGoal("Attack", 0));
		assertFalse(bridge.setGoal("Attack", 100));
		assertTrue(posted.isEmpty());
	}
}
