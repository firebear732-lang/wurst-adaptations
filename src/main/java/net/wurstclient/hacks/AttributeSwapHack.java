/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.hacks;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.wurstclient.Category;
import net.wurstclient.SearchTags;
import net.wurstclient.events.PlayerAttacksEntityListener;
import net.wurstclient.events.UpdateListener;
import net.wurstclient.hack.Hack;
import net.wurstclient.settings.CheckboxSetting;
import net.wurstclient.settings.EnumSetting;
import net.wurstclient.settings.SliderSetting;
import net.wurstclient.settings.SliderSetting.ValueDisplay;
import net.wurstclient.util.InventoryUtils;

@SearchTags({"attribute swap", "weapon swap", "auto breach swap", "mace swap",
	"auto density swap", "density mace swap", "auto swap", "auto shield break",
	"auto mace", "disable shield", "item swap", "hotbar swap", "item saver",
	"durability saver", "lunge swap", "spear swap", "auto lunge",
	"lunge enchantment swap"})
public final class AttributeSwapHack extends Hack
	implements PlayerAttacksEntityListener, UpdateListener
{
	private final EnumSetting<Mode> mode = new EnumSetting<>("Mode",
		"Simple: swaps to a fixed hotbar slot on attack.\n"
			+ "Smart: checks target and picks the best item automatically.",
		Mode.values(), Mode.SIMPLE);
	
	private final SliderSetting targetSlot = new SliderSetting("Target slot",
		"Hotbar slot to swap to (Simple mode).", 1, 1, 9, 1,
		ValueDisplay.INTEGER);
	
	private final CheckboxSetting swapBack = new CheckboxSetting("Swap back",
		"Swap back to the original slot after delay.", true);
	
	private final SliderSetting swapBackDelay =
		new SliderSetting("Swap-back delay",
			"How many ticks to wait before swapping back.", 2, 0, 20, 1,
			ValueDisplay.INTEGER.withSuffix(" ticks").withLabel(0, "instant"));
	
	private final CheckboxSetting breachSwapping = new CheckboxSetting(
		"Breach swapping",
		"Swaps to a mace with Breach to deal more damage (Smart mode).", true);
	
	private final CheckboxSetting densitySwapping = new CheckboxSetting(
		"Density swapping",
		"Considers a mace with Density while falling, adding smash damage per block fallen (Smart mode).",
		true);
	
	private final SliderSetting minFallDistance =
		new SliderSetting("Minimum fall",
			"How far you must be falling before swapping to a Density mace.", 3,
			1.5, 20, 0.5, ValueDisplay.DECIMAL.withSuffix("m"));
	
	private final CheckboxSetting damageOptimalMace = new CheckboxSetting(
		"Damage optimal mace",
		"Compares the estimated damage of the Breach and Density maces against the target and swaps to the one that deals more (Smart mode). When off, Breach keeps priority over Density.",
		true);
	
	private final CheckboxSetting lungeSwapping = new CheckboxSetting(
		"Lunge swapping",
		"Swaps to a spear with Lunge when attacking with a non-weapon in the main hand (Smart mode).",
		true);
	
	private final CheckboxSetting shieldBreaker =
		new CheckboxSetting("Shield breaker",
			"Swaps to an axe when target is blocking (Smart mode).", true);
	
	private final CheckboxSetting itemSaver = new CheckboxSetting("Item saver",
		"Swaps to a non-damageable item to save main weapon durability (Smart mode).",
		true);
	
	private final CheckboxSetting onlyWithKillAura = new CheckboxSetting(
		"Only with Killaura", "Only activate when Killaura is enabled.", false);
	
	private int backTimer;
	private boolean awaitingBack;
	private int originalSlot;
	
	public AttributeSwapHack()
	{
		super("AttributeSwap");
		setCategory(Category.COMBAT);
		addSetting(mode);
		addSetting(targetSlot);
		addSetting(swapBack);
		addSetting(swapBackDelay);
		addSetting(shieldBreaker);
		addSetting(itemSaver);
		addSetting(breachSwapping);
		addSetting(densitySwapping);
		addSetting(minFallDistance);
		addSetting(damageOptimalMace);
		addSetting(lungeSwapping);
		addSetting(onlyWithKillAura);
	}
	
	@Override
	protected void onEnable()
	{
		backTimer = 0;
		awaitingBack = false;
		originalSlot = -1;
		
		EVENTS.add(PlayerAttacksEntityListener.class, this);
		EVENTS.add(UpdateListener.class, this);
	}
	
	@Override
	protected void onDisable()
	{
		EVENTS.remove(PlayerAttacksEntityListener.class, this);
		EVENTS.remove(UpdateListener.class, this);
		
		if(awaitingBack)
		{
			doSwapBack();
			awaitingBack = false;
		}
		backTimer = 0;
		originalSlot = -1;
	}
	
	@Override
	public void onPlayerAttacksEntity(Entity target)
	{
		if(onlyWithKillAura.isChecked()
			&& !WURST.getHax().killauraHack.isEnabled())
			return;
		
		performSwap(target);
	}
	
	@Override
	public void onUpdate()
	{
		if(!awaitingBack)
			return;
		if(backTimer-- > 0)
			return;
		
		doSwapBack();
		awaitingBack = false;
	}
	
	private void performSwap(Entity target)
	{
		if(awaitingBack)
			return;
		
		if(mode.getSelected() == Mode.SIMPLE)
		{
			doSwap(targetSlot.getValueI() - 1);
			return;
		}
		
		doSwap(getSmartSlot(target));
	}
	
	private void doSwap(int slotIndex)
	{
		if(awaitingBack)
			return;
		if(slotIndex < 0 || slotIndex > 8)
			return;
		
		int current = MC.player.getInventory().getSelectedSlot();
		if(slotIndex == current)
			return;
		
		originalSlot = current;
		MC.player.getInventory().setSelectedSlot(slotIndex);
		
		if(swapBack.isChecked())
		{
			awaitingBack = true;
			backTimer = swapBackDelay.getValueI();
		}
	}
	
	private void doSwapBack()
	{
		if(originalSlot >= 0 && originalSlot <= 8)
			MC.player.getInventory().setSelectedSlot(originalSlot);
		
		originalSlot = -1;
	}
	
	private int getSmartSlot(Entity target)
	{
		ItemStack current = MC.player.getMainHandItem();
		
		// Lunge swapping: when attacking with a non-weapon in the main hand
		// while a spear with Lunge sits in the hotbar, swap to the spear.
		if(lungeSwapping.isChecked() && !current.has(DataComponents.WEAPON))
		{
			int lungeSlot = InventoryUtils.indexOf(
				s -> isSpear(s) && getEnchantLevel(s, Enchantments.LUNGE) > 0,
				9);
			
			if(lungeSlot != -1)
				return lungeSlot;
		}
		
		if(target instanceof LivingEntity living && shieldBreaker.isChecked()
			&& living.isBlocking())
		{
			if(current.getItem() instanceof AxeItem)
				return -1;
			
			int axeSlot =
				InventoryUtils.indexOf(s -> s.getItem() instanceof AxeItem, 9);
			if(axeSlot != -1)
				return axeSlot;
		}
		
		if(damageOptimalMace.isChecked() && target instanceof LivingEntity le)
		{
			int optimalSlot = getDamageOptimalSlot(le);
			if(optimalSlot != -1)
				return optimalSlot;
		}else
		{
			if(breachSwapping.isChecked() && target instanceof LivingEntity le
				&& le.getAttributes().getValue(Attributes.ARMOR) > 0)
			{
				int breachSlot =
					InventoryUtils
						.indexOf(
							s -> s.getItem() instanceof MaceItem
								&& getEnchantLevel(s, Enchantments.BREACH) > 0,
							9);
				
				if(breachSlot != -1)
					return breachSlot;
			}
			
			// Density has priority over the item-saver fallback, but only
			// while falling far enough for a smash attack.
			if(densitySwapping.isChecked() && isFallingFarEnough())
			{
				int densitySlot =
					InventoryUtils
						.indexOf(
							s -> s.getItem() instanceof MaceItem
								&& getEnchantLevel(s, Enchantments.DENSITY) > 0,
							9);
				
				if(densitySlot != -1)
					return densitySlot;
			}
		}
		
		int bestSlot = -1;
		int bestScore = getDurabilityScore(current);
		
		for(int slot = 0; slot < 9; slot++)
		{
			if(slot == MC.player.getInventory().getSelectedSlot())
				continue;
			
			ItemStack stack = MC.player.getInventory().getItem(slot);
			if(stack.isEmpty())
				continue;
			
			int score = getDurabilityScore(stack);
			if(score > bestScore)
			{
				bestScore = score;
				bestSlot = slot;
			}
		}
		
		return bestSlot;
	}
	
	private int getDurabilityScore(ItemStack stack)
	{
		if(!itemSaver.isChecked())
			return 0;
		if(!stack.isDamageableItem())
			return 4;
		
		return 0;
	}
	
	/**
	 * Returns whether the player is currently falling far enough for a mace
	 * smash attack to benefit from Density. Vanilla requires a fall distance
	 * above 1.5 blocks; elytra flight doesn't count as falling.
	 */
	private boolean isFallingFarEnough()
	{
		return MC.player.fallDistance >= minFallDistance.getValue()
			&& !MC.player.isFallFlying();
	}
	
	/**
	 * Picks the mace in the hotbar with the highest estimated damage against
	 * the target. Breach reduces the target's armour effectiveness by 15% per
	 * level (vanilla CombatRules), Density adds 0.5 damage per block fallen
	 * per level on smash attacks. Each enchantment only counts when enabled
	 * via its own setting; Density only counts while falling far enough for a
	 * smash attack. Returns -1 when no mace beats the alternatives.
	 */
	private int getDamageOptimalSlot(LivingEntity target)
	{
		int bestSlot = -1;
		double bestDelta = 0;
		
		double armor = target.getAttributes().getValue(Attributes.ARMOR);
		double toughness =
			target.getAttributes().getValue(Attributes.ARMOR_TOUGHNESS);
		
		// 7 = the mace's base attack damage; the smash bonus every mace gets
		// equally cancels out when comparing them
		double incoming = 7 + getSmashBonus(MC.player.fallDistance);
		double fall = MC.player.fallDistance;
		
		for(int slot = 0; slot < 9; slot++)
		{
			ItemStack stack = MC.player.getInventory().getItem(slot);
			if(!(stack.getItem() instanceof MaceItem))
				continue;
			
			double delta = 0;
			
			int breachLevel = getEnchantLevel(stack, Enchantments.BREACH);
			if(breachSwapping.isChecked() && breachLevel > 0)
				delta +=
					getBreachDelta(armor, toughness, incoming, breachLevel);
			
			int densityLevel = getEnchantLevel(stack, Enchantments.DENSITY);
			if(densitySwapping.isChecked() && densityLevel > 0
				&& isFallingFarEnough())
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
	private double getSmashBonus(double fallDistance)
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
	private double getBreachDelta(double armor, double toughness, double damage,
		int breachLevel)
	{
		double i = 2 + toughness / 4;
		double j = Mth.clamp(armor - damage / i, armor * 0.2, 20);
		double k = j / 25;
		
		double withoutBreach = Mth.clamp(k, 0, 1);
		double withBreach = Mth.clamp(k * (1 - 0.15 * breachLevel), 0, 1);
		
		return damage * (withoutBreach - withBreach);
	}
	
	/**
	 * Vanilla identifies spears by their kinetic weapon component, which
	 * every item registered with Item.Properties#spear carries (spears are
	 * plain Items in 1.21.11, not a dedicated class).
	 */
	private boolean isSpear(ItemStack stack)
	{
		return stack.has(DataComponents.KINETIC_WEAPON);
	}
	
	private int getEnchantLevel(ItemStack stack, ResourceKey<Enchantment> key)
	{
		if(MC.level == null)
			return 0;
		
		return MC.level.registryAccess().lookup(Registries.ENCHANTMENT)
			.flatMap(reg -> reg.get(key)).map(holder -> EnchantmentHelper
				.getItemEnchantmentLevel(holder, stack))
			.orElse(0);
	}
	
	private enum Mode
	{
		SIMPLE("Simple"),
		SMART("Smart");
		
		private final String name;
		
		private Mode(String name)
		{
			this.name = name;
		}
		
		@Override
		public String toString()
		{
			return name;
		}
	}
}
