/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.util;

import net.minecraft.core.registries.Registries;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.wurstclient.WurstClient;

/**
 * Estimates the damage of maces against a target, used by AttributeSwap and
 * StunSlam. Breach reduces the target's armour effectiveness by 15% per
 * level (vanilla CombatRules#getDamageAfterAbsorb), Density adds 0.5 damage
 * per block fallen per level on smash attacks.
 */
public enum MaceDamage
{
	;
	
	private static final Minecraft MC = WurstClient.MC;
	
	/**
	 * Returns the hotbar slot with the mace that deals the most estimated
	 * damage against the target, or -1 when the hotbar holds no mace. Ties
	 * go to the first mace found; a mace without relevant enchantments still
	 * counts as a candidate with zero bonus.
	 */
	public static int bestMaceSlot(LivingEntity target, boolean considerBreach,
		boolean considerDensity)
	{
		int bestSlot = -1;
		double bestDelta = Double.NEGATIVE_INFINITY;
		
		double armor = target.getAttributes().getValue(Attributes.ARMOR);
		double toughness =
			target.getAttributes().getValue(Attributes.ARMOR_TOUGHNESS);
		
		// 7 = the mace's base attack damage; the smash bonus every mace gets
		// equally cancels out when comparing them
		double incoming = 7 + smashBonus(MC.player.fallDistance);
		double fall = MC.player.fallDistance;
		
		for(int slot = 0; slot < 9; slot++)
		{
			ItemStack stack = MC.player.getInventory().getItem(slot);
			if(!(stack.getItem() instanceof MaceItem))
				continue;
			
			double delta = 0;
			
			int breachLevel = enchantLevel(stack, Enchantments.BREACH);
			if(considerBreach && breachLevel > 0)
				delta += breachDelta(armor, toughness, incoming, breachLevel);
			
			int densityLevel = enchantLevel(stack, Enchantments.DENSITY);
			if(considerDensity && densityLevel > 0)
				delta += 0.5 * densityLevel * fall;
			
			if(delta > bestDelta)
			{
				bestDelta = delta;
				bestSlot = slot;
			}
		}
		
		return bestSlot;
	}
	
	/**
	 * Vanilla's smash-attack bonus from MaceItem#getAttackDamageBonus, which
	 * every mace gets equally and therefore cancels out when comparing them.
	 */
	public static double smashBonus(double fallDistance)
	{
		if(fallDistance <= 1.5)
			return 0;
		if(fallDistance <= 3)
			return 4 * fallDistance;
		if(fallDistance <= 8)
			return 12 + 2 * (fallDistance - 3);
		return 22 + fallDistance - 8;
	}
	
	/**
	 * The extra damage Breach deals, mirroring CombatRules#getDamageAfterAbsorb
	 * with and without the enchantment: Breach multiplies the armour
	 * effectiveness by (1 - 0.15 * level).
	 */
	public static double breachDelta(double armor, double toughness,
		double damage, int breachLevel)
	{
		double i = 2 + toughness / 4;
		double j = Mth.clamp(armor - damage / i, armor * 0.2, 20);
		double k = j / 25;
		
		double withoutBreach = Mth.clamp(k, 0, 1);
		double withBreach = Mth.clamp(k * (1 - 0.15 * breachLevel), 0, 1);
		
		return damage * (withoutBreach - withBreach);
	}
	
	public static int enchantLevel(ItemStack stack,
		ResourceKey<Enchantment> key)
	{
		if(MC.level == null)
			return 0;
		
		return MC.level.registryAccess().lookup(Registries.ENCHANTMENT)
			.flatMap(reg -> reg.get(key)).map(holder -> EnchantmentHelper
				.getItemEnchantmentLevel(holder, stack))
			.orElse(0);
	}
}
