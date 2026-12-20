/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.MaceItem;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.PlayerAttacksEntityListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;
import net.wurstclient.util.InventoryUtils;
import net.wurstclient.util.MaceDamage;

/**
 * Falling shield-slammer: while falling far enough, attacking a blocking
 * target with an axe and a mace in the hotbar performs a shield-breaker swap
 * (axe) followed immediately by a mace swap to whichever mace deals the most
 * estimated damage.
 */
@SearchTags({"stun slam", "shield slam", "fall slam", "mace slam",
	"shield breaker slam", "stun swap"})
public final class StunSlamHack extends Hack
	implements PlayerAttacksEntityListener
{
	private final SliderSetting minFallDistance = new SliderSetting(
		"Minimum fall", "How far you must be falling before the slam triggers.",
		3, 1.5, 20, 0.5, ValueDisplay.DECIMAL.withSuffix("m"));
	
	public StunSlamHack()
	{
		super("StunSlam");
		setCategory(Category.COMBAT);
		addSetting(minFallDistance);
	}
	
	@Override
	protected void onEnable()
	{
		EVENTS.add(PlayerAttacksEntityListener.class, this);
	}
	
	@Override
	protected void onDisable()
	{
		EVENTS.remove(PlayerAttacksEntityListener.class, this);
	}
	
	@Override
	public void onPlayerAttacksEntity(Entity target)
	{
		// only while falling far enough for a heavy slam; elytra flight
		// doesn't count as falling
		if(MC.player.fallDistance < minFallDistance.getValue()
			|| MC.player.isFallFlying())
			return;
		
		if(!(target instanceof LivingEntity living))
			return;
		
		// the target must be holding a shield up
		if(!living.isBlocking())
			return;
		
		// the player needs both an axe and a mace in the hotbar
		int axeSlot =
			InventoryUtils.indexOf(s -> s.getItem() instanceof AxeItem, 9);
		int maceSlot =
			InventoryUtils.indexOf(s -> s.getItem() instanceof MaceItem, 9);
		
		if(axeSlot == -1 || maceSlot == -1)
			return;
		
		// shield breaker: swap to the axe first
		doSwap(axeSlot);
		
		// then the mace swap: whichever mace deals the most estimated damage
		// against the target
		int bestMace = MaceDamage.bestMaceSlot(living, true, true);
		if(bestMace != -1)
			doSwap(bestMace);
	}
	
	private void doSwap(int slotIndex)
	{
		if(slotIndex < 0 || slotIndex > 8)
			return;
		
		int current = MC.player.getInventory().getSelectedSlot();
		if(slotIndex == current)
			return;
		
		MC.player.getInventory().setSelectedSlot(slotIndex);
	}
}
