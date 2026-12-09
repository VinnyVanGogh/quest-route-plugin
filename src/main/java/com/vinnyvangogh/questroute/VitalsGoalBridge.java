package com.vinnyvangogh.questroute;

import java.util.Collection;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.events.PluginMessage;

/**
 * Sends a skill-level goal to Combat &amp; Skilling Vitals over RuneLite's
 * {@link PluginMessage} bus, with no reflection.
 */
@Slf4j
class VitalsGoalBridge
{
	static final String PLUGIN_CLASS_NAME = "com.vinnyvangogh.combatvitals.CombatVitalsPlugin";
	static final String NAMESPACE = "combat-vitals";
	static final String MESSAGE_NAME = "goal";
	static final String SKILL_KEY = "skill";
	static final String LEVEL_KEY = "level";

	private final Supplier<Collection<?>> plugins;
	private final Predicate<Object> pluginEnabled;
	private final String pluginClassName;
	private final Consumer<Object> eventPoster;

	VitalsGoalBridge(Supplier<Collection<?>> plugins, Predicate<Object> pluginEnabled, Consumer<Object> eventPoster)
	{
		this(plugins, pluginEnabled, PLUGIN_CLASS_NAME, eventPoster);
	}

	VitalsGoalBridge(Supplier<Collection<?>> plugins, Predicate<Object> pluginEnabled, String pluginClassName,
		Consumer<Object> eventPoster)
	{
		this.plugins = plugins;
		this.pluginEnabled = pluginEnabled;
		this.pluginClassName = pluginClassName;
		this.eventPoster = eventPoster;
	}

	boolean available()
	{
		Object plugin = findPlugin();
		return plugin != null && isEnabledSafely(plugin);
	}

	boolean setGoal(String skill, int level)
	{
		if (skill == null || skill.isBlank()
			|| level < CombatStats.MIN_LEVEL || level > CombatStats.MAX_LEVEL
			|| !available())
		{
			return false;
		}
		try
		{
			eventPoster.accept(new PluginMessage(NAMESPACE, MESSAGE_NAME,
				Map.of(SKILL_KEY, skill, LEVEL_KEY, level)));
			return true;
		}
		catch (RuntimeException | AssertionError e)
		{
			log.warn("Posting the Combat Vitals goal failed", e);
			return false;
		}
	}

	private boolean isEnabledSafely(Object plugin)
	{
		try
		{
			return pluginEnabled.test(plugin);
		}
		catch (RuntimeException e)
		{
			log.warn("Could not read Combat Vitals enabled state", e);
			return false;
		}
	}

	private Object findPlugin()
	{
		Collection<?> loaded;
		try
		{
			loaded = plugins.get();
		}
		catch (RuntimeException e)
		{
			log.warn("Could not list loaded plugins while looking for Combat Vitals", e);
			return null;
		}
		if (loaded == null)
		{
			return null;
		}
		for (Object candidate : loaded)
		{
			if (candidate != null && pluginClassName.equals(candidate.getClass().getName()))
			{
				return candidate;
			}
		}
		return null;
	}
}
