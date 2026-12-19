/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 */
package net.wurstclient.gametest.tests;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.wurstclient.gametest.SingleplayerTest;

/**
 * Tests the mace swapping of AttributeSwap:
 * <ul>
 * <li>Phase A: vs an armored target with no Breach mace in the hotbar, a
 * Density mace is swapped to while falling.</li>
 * <li>Phase B: with both maces available while falling high, the
 * damage-optimal choice picks the Density mace.</li>
 * <li>Phase B2: with damage-optimal swapping off, the legacy fixed priority
 * picks the Breach mace over the Density mace.</li>
 * <li>Phase C: while falling less than the minimum fall distance, no swap to
 * a Density mace happens.</li>
 * <li>Phase D: attacking with a non-weapon in the main hand swaps to a spear
 * with Lunge in the hotbar.</li>
 * <li>Phase D2: with lunge swapping off, no swap to the spear happens.</li>
 * </ul>
 */
public final class AttributeSwapDensityTest extends SingleplayerTest
{
	public AttributeSwapDensityTest(ClientGameTestContext context,
		TestSingleplayerContext spContext)
	{
		super(context, spContext);
	}
	
	@Override
	protected void runImpl()
	{
		logger.info("Testing density swapping and breach priority");
		
		runCommand("item replace entity @s hotbar.0 with diamond_sword");
		runCommand("item replace entity @s hotbar.1"
			+ " with mace[enchantments={\"minecraft:density\":3}]");
		context.waitTicks(2);
		clearToasts();
		waitForHandSwing();
		
		runWurstCommand("t AttributeSwap on");
		runWurstCommand("setmode AttributeSwap mode Smart");
		runWurstCommand("setcheckbox AttributeSwap swap_back off");
		
		// float the player 3 blocks above the floor so that fall distance is
		// not reset every tick
		setNoGravity(true);
		runCommand("tp @s ~ ~3 ~");
		
		Zombie zombie = spawnFloatingMob(EntityType.ZOMBIE, 2);
		context.waitTicks(5);
		clearParticles();
		
		// simulate being mid-fall, above the minimum fall distance (default:
		// 3m)
		setFallDistance(5F);
		context.waitTick();
		
		// Phase A: armored target, no Breach mace in the hotbar. The density
		// mace should be used as a fallback.
		attack();
		
		int selected = getSelectedSlot();
		if(selected != 1)
			throw new RuntimeException(
				"Density swapping seems broken: expected the density mace in"
					+ " slot 2 to be selected vs an armored target while"
					+ " falling, but slot " + (selected + 1) + " is selected");
		
		logger.info("Phase A passed: density mace used as breach fallback");
		
		// Phase B: add a Breach mace. Vs the same kind of armored target while
		// falling, the Breach mace must take priority over the Density mace.
		runCommand("item replace entity @s hotbar.2"
			+ " with mace[enchantments={\"minecraft:breach\":2}]");
		
		zombie.discard();
		Zombie zombie2 = spawnFloatingMob(EntityType.ZOMBIE, 2);
		context.waitTicks(5);
		clearParticles();
		
		setFallDistance(5F);
		context.waitTick();
		
		attack();
		
		selected = getSelectedSlot();
		if(selected != 1)
			throw new RuntimeException(
				"Damage-optimal swapping seems broken: expected the density"
					+ " mace in slot 2 to deal more damage vs an armored"
					+ " target while falling high, but slot " + (selected + 1)
					+ " is selected");
		
		logger.info("Phase B passed: damage-optimal mace chosen");
		
		// Phase B2: with damage-optimal swapping off, the legacy fixed
		// priority applies and the Breach mace wins over the Density mace.
		runWurstCommand("setcheckbox AttributeSwap damage_optimal_mace off");
		
		attack();
		
		selected = getSelectedSlot();
		if(selected != 2)
			throw new RuntimeException(
				"Breach priority seems broken: expected the breach mace in"
					+ " slot 3 to be selected over the density mace while"
					+ " falling, but slot " + (selected + 1) + " is selected");
		
		runWurstCommand("setcheckbox AttributeSwap damage_optimal_mace on");
		
		logger.info("Phase B2 passed: legacy breach priority respected");
		
		// Phase C: fall less than the minimum fall distance. No swap to a
		// density mace should happen anymore.
		zombie2.discard();
		IronGolem golem = spawnFloatingMob(EntityType.IRON_GOLEM, 2);
		input.pressKey(options -> options.keyHotbarSlots[0]);
		context.waitTicks(5);
		clearParticles();
		
		setFallDistance(1F);
		context.waitTick();
		
		attack();
		
		selected = getSelectedSlot();
		if(selected != 0)
			throw new RuntimeException(
				"Density swapping seems broken: expected no swap while"
					+ " falling only 1m (below the 3m minimum), but slot "
					+ (selected + 1) + " is selected");
		
		logger.info("Phase C passed: minimum fall distance respected");
		
		// Phase D: attacking with a non-weapon in the main hand while a spear
		// with Lunge sits in the hotbar swaps to that spear.
		runCommand("item replace entity @s hotbar.3"
			+ " with wooden_spear[enchantments={\"minecraft:lunge\":2}]");
		runCommand("item replace entity @s hotbar.4 with stick");
		input.pressKey(options -> options.keyHotbarSlots[4]);
		context.waitTicks(2);
		clearParticles();
		
		attack();
		
		selected = getSelectedSlot();
		if(selected != 3)
			throw new RuntimeException(
				"Lunge swapping seems broken: expected the lunge spear in"
					+ " slot 4 to be selected when attacking with a non-weapon,"
					+ " but slot " + (selected + 1) + " is selected");
		
		logger.info("Phase D passed: lunge spear swapped to");
		
		// Phase D2: with lunge swapping off, attacking with a non-weapon does
		// not swap to the spear.
		runWurstCommand("setcheckbox AttributeSwap lunge_swapping off");
		input.pressKey(options -> options.keyHotbarSlots[4]);
		context.waitTicks(2);
		clearParticles();
		
		attack();
		
		selected = getSelectedSlot();
		if(selected != 4)
			throw new RuntimeException(
				"Lunge swapping seems broken: expected no swap to the spear"
					+ " with lunge swapping off, but slot " + (selected + 1)
					+ " is selected");
		
		runWurstCommand("setcheckbox AttributeSwap lunge_swapping on");
		
		logger.info("Phase D2 passed: lunge swap respects the toggle");
		
		cleanUp(golem);
	}
	
	private void attack()
	{
		dumpState("before attack");
		
		input.holdKey(options -> options.keyAttack);
		context.waitTicks(2);
		input.releaseKey(options -> options.keyAttack);
		context.waitTick();
		
		dumpState("after attack");
	}
	
	private void dumpState(String label)
	{
		logger.info(label + ": " + context.computeOnClient(mc -> {
			StringBuilder sb = new StringBuilder();
			sb.append("selected=")
				.append(mc.player.getInventory().getSelectedSlot());
			sb.append(" fallDistance=").append(mc.player.fallDistance);
			sb.append(" onGround=").append(mc.player.onGround());
			sb.append(" noGravity=").append(mc.player.isNoGravity());
			sb.append(" hitResult=").append(
				mc.hitResult == null ? "null" : mc.hitResult.getType().name());
			return sb.toString();
		}));
	}
	
	private int getSelectedSlot()
	{
		return context
			.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
	}
	
	private void setFallDistance(float distance)
	{
		context.runOnClient(mc -> mc.player.fallDistance = distance);
	}
	
	private void setNoGravity(boolean noGravity)
	{
		server.computeOnServer(s -> {
			s.getPlayerList().getPlayers()
				.forEach(p -> p.setNoGravity(noGravity));
			return true;
		});
		context.runOnClient(mc -> mc.player.setNoGravity(noGravity));
	}
	
	/**
	 * Spawns an invulnerable, gravity-free mob at the player's height,
	 * {@code forward} blocks in front of them, so that a horizontal crosshair
	 * always hits it - even while the player floats.
	 */
	private <T extends Mob> T spawnFloatingMob(EntityType<T> type,
		double forward)
	{
		return server.computeOnServer(s -> {
			ServerPlayer player = s.getPlayerList().getPlayers().get(0);
			
			T mob = type.create(s.overworld(), EntitySpawnReason.COMMAND);
			mob.setNoGravity(true);
			mob.setNoAi(true);
			mob.setInvulnerable(true);
			mob.setPos(player.getX(), player.getY(), player.getZ() + forward);
			s.overworld().addFreshEntity(mob);
			
			return mob;
		});
	}
	
	private void cleanUp(Mob... mobs)
	{
		for(Mob mob : mobs)
			mob.discard();
		
		runCommand("kill @e[type=item]");
		runCommand("kill @e[type=experience_orb]");
		clearParticles();
		clearToasts();
		
		runWurstCommand("t AttributeSwap off");
		runWurstCommand("setmode AttributeSwap mode Simple");
		runWurstCommand("setcheckbox AttributeSwap swap_back on");
		
		setNoGravity(false);
		runCommand("tp 0 -57 0");
		context.waitTicks(2);
		
		input.pressKey(options -> options.keyHotbarSlots[0]);
		clearInventory();
		waitForHandSwing();
	}
}
