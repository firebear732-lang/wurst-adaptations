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
import java.util.List;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlocksAttacks;
import net.wurstclient.gametest.SingleplayerTest;

/**
 * Tests the shield-slam combo of StunSlam:
 * <ul>
 * <li>Phase A: with only an axe in the hotbar (no mace), attacking a blocking
 * target while falling doesn't swap.</li>
 * <li>Phase B: with both an axe and a mace in the hotbar, attacking a
 * blocking target while falling performs the shield-breaker swap, then
 * swaps to the mace and swings it, so the slam actually deals damage.</li>
 * <li>Phase B2: a custom slam delay keeps the axe state visible right after
 * the attack and only selects the mace once the delay has passed.</li>
 * <li>Phase C: while falling less than the minimum fall distance, no swap
 * happens.</li>
 * <li>Phase D: when the target isn't blocking, no swap happens.</li>
 * </ul>
 */
public final class StunSlamTest extends SingleplayerTest
{
	public StunSlamTest(ClientGameTestContext context,
		TestSingleplayerContext spContext)
	{
		super(context, spContext);
	}
	
	@Override
	protected void runImpl()
	{
		logger.info("Testing stun slam swapping");
		
		runCommand("item replace entity @s hotbar.0 with iron_axe");
		context.waitTicks(48);
		clearToasts();
		waitForHandSwing();
		
		runWurstCommand("t StunSlam on");
		
		// float the player 3 blocks above the floor so that fall distance is
		// not reset every tick
		setNoGravity(true);
		runCommand("tp @s ~ ~3 ~");
		
		Zombie zombie = spawnFloatingMob(EntityType.ZOMBIE, 2);
		// make it vulnerable with a large health pool so the gametest can
		// verify the mace actually lands (deals damage) without dying
		server.computeOnServer(s -> {
			zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
			zombie.setHealth(200);
			zombie.setInvulnerable(false);
			return true;
		});
		// equip first, wait for the equipment packet to sync, then raise the
		// shield - otherwise the use flag can sync before the equipment and
		// the client replica never fills in its useItem
		equipShield(zombie);
		context.waitTicks(10);
		raiseShield(zombie);
		context.waitTicks(10);
		clearParticles();
		
		waitForBlocking(zombie);
		
		// Phase A: no mace in the hotbar yet. Attacking the blocking target
		// while falling must not swap anything. Also records the damage a
		// single axe hit deals, as the baseline for the mace-slam check.
		setFallDistance(5F);
		context.waitTick();
		
		float healthBeforeA = zombie.getHealth();
		attack();
		float axeDamage = healthBeforeA - zombie.getHealth();
		
		int selected = getSelectedSlot();
		if(selected != 0)
			throw new RuntimeException(
				"StunSlam seems broken: expected no swap with only an axe in"
					+ " the hotbar, but slot " + (selected + 1)
					+ " is selected");
		
		logger.info("Phase A passed: no swap without both axe and mace"
			+ " (single axe hit dealt " + axeDamage + " damage)");
		
		// Phase B: add a mace. Attacking the blocking target while falling
		// must perform the shield-breaker swap, then after the default
		// 2-tick slam delay swap to the mace and swing it so it lands.
		runCommand("item replace entity @s hotbar.1"
			+ " with mace[enchantments={\"minecraft:density\":3,"
			+ "\"minecraft:smite\":5}]");
		context.waitTicks(2);
		clearParticles();
		
		// let the attack cooldown recharge so Phase B's axe hit lands at
		// full charge - a fair baseline against Phase A's single axe hit
		context.waitTicks(20);
		
		setFallDistance(5F);
		context.waitTick();
		
		float healthBeforeB = zombie.getHealth();
		attack();
		
		// wait past the slam delay (and the invulnerability floor, which
		// keeps the mace swing from landing inside the axe hit's hurt
		// cooldown) for the mace stage and its swing to land
		context.waitTicks(14);
		
		float slamDamage = healthBeforeB - zombie.getHealth();
		
		selected = getSelectedSlot();
		if(selected != 1)
			throw new RuntimeException(
				"StunSlam seems broken: expected the mace in slot 2 to be"
					+ " selected after the slam vs a blocking target while"
					+ " falling, but slot " + (selected + 1) + " is selected");
		
		if(slamDamage <= axeDamage)
			throw new RuntimeException(
				"StunSlam seems broken: the delayed mace never landed - the"
					+ " whole slam dealt " + slamDamage + " damage, no more"
					+ " than the " + axeDamage + " damage of a plain axe hit");
		
		logger.info("Phase B passed: shield breaker + mace slam performed"
			+ " (slam dealt " + slamDamage + " damage vs " + axeDamage
			+ " for the axe alone)");
		
		// Phase B2: a custom slam delay. With 8 ticks set, the axe
		// shield-breaker must be selected right after the attack, and the
		// mace only once the delay has passed.
		input.pressKey(options -> options.keyHotbarSlots[1]);
		context.waitTicks(2);
		
		runWurstCommand("setslider stunslam slam_delay 8");
		
		setFallDistance(5F);
		context.waitTick();
		
		attack();
		
		selected = getSelectedSlot();
		if(selected != 0)
			throw new RuntimeException(
				"StunSlam seems broken: expected the axe shield-breaker swap"
					+ " right after the attack, but slot " + (selected + 1)
					+ " is selected");
		
		context.waitTicks(12);
		
		selected = getSelectedSlot();
		if(selected != 1)
			throw new RuntimeException(
				"StunSlam seems broken: expected the mace to be selected"
					+ " after the custom 8-tick delay, but slot "
					+ (selected + 1) + " is selected");
		
		runWurstCommand("setslider stunslam slam_delay 2");
		
		logger.info("Phase B2 passed: custom slam delay respected");
		
		// Phase C: fall less than the minimum fall distance. No swap should
		// happen anymore.
		input.pressKey(options -> options.keyHotbarSlots[0]);
		context.waitTicks(2);
		clearParticles();
		
		setFallDistance(1F);
		context.waitTick();
		
		attack();
		
		selected = getSelectedSlot();
		if(selected != 0)
			throw new RuntimeException(
				"StunSlam seems broken: expected no swap while falling only"
					+ " 1m (below the 3m minimum), but slot " + (selected + 1)
					+ " is selected");
		
		logger.info("Phase C passed: minimum fall distance respected");
		
		// Phase D: the target lowers its shield. No swap should happen even
		// while falling far enough.
		setFallDistance(5F);
		context.waitTick();
		lowerShield(zombie);
		context.waitTicks(2);
		clearParticles();
		
		attack();
		
		selected = getSelectedSlot();
		if(selected != 0)
			throw new RuntimeException(
				"StunSlam seems broken: expected no swap when the target"
					+ " isn't blocking, but slot " + (selected + 1)
					+ " is selected");
		
		logger.info("Phase D passed: no slam without a blocking target");
		
		cleanUp(zombie);
	}
	
	private void attack()
	{
		input.holdKey(options -> options.keyAttack);
		context.waitTicks(2);
		input.releaseKey(options -> options.keyAttack);
		context.waitTick();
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
			net.minecraft.server.level.ServerPlayer player =
				s.getPlayerList().getPlayers().get(0);
			
			T mob = type.create(s.overworld(), EntitySpawnReason.COMMAND);
			mob.setNoGravity(true);
			mob.setNoAi(true);
			mob.setInvulnerable(true);
			mob.setPos(player.getX(), player.getY(), player.getZ() + forward);
			s.overworld().addFreshEntity(mob);
			
			return mob;
		});
	}
	
	/**
	 * Gives the mob a shield in its offhand. This is called right after the
	 * mob spawns, before raising the shield, so that the equipment packet is
	 * sent and synced before the use flag - otherwise the client replica
	 * would resolve startUsingItem against an empty hand and never fill in
	 * useItem. The shield carries the BLOCKS_ATTACKS component explicitly
	 * (vanilla shield values, zero block delay).
	 */
	private void equipShield(Mob mob)
	{
		server.computeOnServer(s -> {
			ItemStack shield = new ItemStack(Items.SHIELD);
			shield.set(DataComponents.BLOCKS_ATTACKS,
				new BlocksAttacks(0.0F, 1.0F,
					List.of(new BlocksAttacks.DamageReduction(90.0F,
						Optional.empty(), 0.0F, 1.0F)),
					BlocksAttacks.ItemDamageFunction.DEFAULT, Optional.empty(),
					Optional.empty(), Optional.empty()));
			mob.setItemSlot(EquipmentSlot.OFFHAND, shield);
			return true;
		});
	}
	
	/**
	 * Raises the shield the mob is holding, so that the client-side replica
	 * reports it as blocking. Called after equipShield and after the
	 * equipment has synced.
	 */
	private void raiseShield(Mob mob)
	{
		server.computeOnServer(s -> {
			mob.startUsingItem(InteractionHand.OFF_HAND);
			return true;
		});
	}
	
	private void lowerShield(Mob mob)
	{
		server.computeOnServer(s -> {
			mob.stopUsingItem();
			return true;
		});
	}
	
	/**
	 * Waits until the client-side replica of the mob reports it as blocking.
	 */
	private void waitForBlocking(Mob mob)
	{
		waitFor(mc -> {
			Entity entity = mc.level.getEntity(mob.getUUID());
			boolean blocking =
				entity instanceof LivingEntity le && le.isBlocking();
			if(!blocking)
				logger.info("blocking check: entity="
					+ (entity == null ? "null"
						: entity.getClass().getSimpleName())
					+ " using="
					+ (entity instanceof LivingEntity le2 && le2.isUsingItem())
					+ " ticksUsing="
					+ (entity instanceof LivingEntity le5
						? le5.getTicksUsingItem() : -1)
					+ " remaining="
					+ (entity instanceof LivingEntity le6
						? le6.getUseItemRemainingTicks() : -1)
					+ " clientTicking="
					+ (entity instanceof LivingEntity le7
						&& mc.level.isTickingEntity(le7))
					+ " blockingWith="
					+ (entity instanceof LivingEntity le3
						&& le3.getItemBlockingWith() != null)
					+ " offhand="
					+ (entity instanceof LivingEntity le4
						? describe(le4.getItemBySlot(EquipmentSlot.OFFHAND))
						: "?"));
			return blocking;
		}, "mob never started blocking with its shield");
	}
	
	private String describe(ItemStack stack)
	{
		if(stack.isEmpty())
			return "empty";
		
		return stack.getItem() + " ba="
			+ stack
				.has(net.minecraft.core.component.DataComponents.BLOCKS_ATTACKS)
			+ " keys=" + stack.getComponents().keySet().size();
	}
	
	private void cleanUp(Mob... mobs)
	{
		for(Mob mob : mobs)
			mob.discard();
		
		runCommand("kill @e[type=item]");
		runCommand("kill @e[type=experience_orb]");
		clearParticles();
		clearToasts();
		
		runWurstCommand("t StunSlam off");
		
		setNoGravity(false);
		runCommand("tp 0 -57 0");
		context.waitTicks(2);
		
		input.pressKey(options -> options.keyHotbarSlots[0]);
		clearInventory();
		waitForHandSwing();
	}
}
