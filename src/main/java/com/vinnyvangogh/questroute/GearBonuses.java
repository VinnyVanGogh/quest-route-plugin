package com.vinnyvangogh.questroute;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.experimental.Accessors;

/**
 * The frozen combat-relevant numbers a saved loadout contributes, separate
 * from the caller's live levels.
 */
@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
public final class GearBonuses
{
	private final int strengthBonus;
	private final int rangedStrength;
	private final int magicDamagePercent;
	private final Set<GearEffect> effects;
	private final Integer poweredStaffItemId;

	/**
	 * @param strengthBonus equipment strength bonus (melee), the Infobox
	 * Bonuses {@code str} field summed across worn items.
	 * @param rangedStrength equipment ranged strength bonus, the Infobox
	 * Bonuses {@code rstr} field summed across worn items (weapon or ammo,
	 * whichever carries it &mdash; RESEARCH.md &sect;20.2).
	 * @param magicDamagePercent equipment magic damage bonus as a whole
	 * percentage integer, matching {@code ItemEquipmentStats.getMdmg()}'s
	 * {@code int} type (runelite-api.md item 8) rather than a fractional
	 * double.
	 * @param effects every {@link GearEffect} detected for this loadout,
	 * e.g. from {@link GearEffects#detect}. Copied defensively into an
	 * unmodifiable {@link EnumSet}.
	 * @param poweredStaffItemId the worn weapon's item id when it is a
	 * powered staff whose max hit is level-based (RESEARCH.md &sect;20.4),
	 * or {@code null} when the weapon is not a powered staff.
	 */
	public GearBonuses(int strengthBonus, int rangedStrength, int magicDamagePercent,
		Set<GearEffect> effects, Integer poweredStaffItemId)
	{
		this.strengthBonus = strengthBonus;
		this.rangedStrength = rangedStrength;
		this.magicDamagePercent = magicDamagePercent;
		this.effects = effects == null || effects.isEmpty()
			? Collections.emptySet()
			: Collections.unmodifiableSet(EnumSet.copyOf(effects));
		this.poweredStaffItemId = poweredStaffItemId;
	}

	@Override
	public String toString()
	{
		return "GearBonuses{str=" + strengthBonus + " rstr=" + rangedStrength + " mdmg=" + magicDamagePercent
			+ "% effects=" + effects + " poweredStaffItemId=" + poweredStaffItemId + "}";
	}
}
