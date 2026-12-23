package com.alexander.ucm.gametest;

import com.alexander.ucm.anim.AnimationHitbox;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.PlayerMoves;
import com.alexander.ucm.move.ThrownWeapon;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class ThrowTests {
	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static Move move(String name) {
		return Scripts.current().moves().move(id(name));
	}

	private static Player thrower(GameTestHelper helper, String move) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 0.5)), 0, 0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		helper.assertTrue(move(move) != null, move + " didn't load: " + Scripts.current().errors());
		helper.assertTrue(PlayerMoves.play(player, move(move)), move + " didn't start");
		helper.onEachTick(() -> PlayerMoves.tick(player));
		return player;
	}

	private static Zombie zombie(GameTestHelper helper, double z) {
		Zombie zombie = helper.spawn(EntityType.ZOMBIE, new Vec3(2.5, 0, z));
		zombie.setNoAi(true);
		zombie.getAttribute(Attributes.ARMOR).setBaseValue(0);
		zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		return zombie;
	}

	private static List<ThrownWeapon> flying(GameTestHelper helper) {
		return helper.getLevel().getEntitiesOfClass(ThrownWeapon.class, helper.getBounds());
	}

	private static void done(GameTestHelper helper, Player player) {
		PlayerMoves.forget(player);
		Animator.forget(player);
		helper.succeed();
	}

	@GameTest(template = "empty", timeoutTicks = 40)
	public static void thrownWeaponHitsAndComesBack(GameTestHelper helper) {
		Zombie zombie = zombie(helper, 6.5);
		Player player = thrower(helper, "throw");
		ItemStack stack = player.getMainHandItem();
		helper.runAfterDelay(3, () -> helper.assertTrue(zombie.getHealth() == zombie.getMaxHealth(), "hit before it got there"));
		helper.runAfterDelay(8, () -> {
			helper.assertTrue(zombie.getHealth() < zombie.getMaxHealth(), "nothing hit on the way out");
			helper.assertValueEqual(1, flying(helper).size(), "weapons in the air");
		});
		helper.runAfterDelay(20, () -> {
			helper.assertValueEqual(0, flying(helper).size(), "weapons in the air");
			helper.assertTrue(player.getMainHandItem() == stack && stack.getCount() == 1, "another stack in the hand");
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 40)
	public static void thinThrowClearsTheWallYouAimOver(GameTestHelper helper) {
		helper.setBlock(2, 0, 1, Blocks.STONE);
		Zombie zombie = zombie(helper, 5.5);
		Player player = thrower(helper, "throw_thin");
		player.setPose(Pose.CROUCHING);
		helper.runAfterDelay(10, () -> {
			helper.assertTrue(zombie.getHealth() < zombie.getMaxHealth(), "zombie wasn't hit");
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 20)
	public static void pointBlankThrowPushesAway(GameTestHelper helper) {
		Zombie zombie = zombie(helper, 1.1);
		Player player = thrower(helper, "throw_close");
		helper.succeedWhen(() -> {
			helper.assertTrue(zombie.hurtTime > 0, "zombie wasn't hit");
			Vec3 push = zombie.getDeltaMovement();
			helper.assertTrue(push.z > 0.1 && Math.abs(push.x) < 0.01, "pushed to " + push);
			PlayerMoves.forget(player);
			Animator.forget(player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 40)
	public static void rightClickBringsItBackEarly(GameTestHelper helper) {
		Zombie far = zombie(helper, 6.5);
		Player player = thrower(helper, "throw_recall");
		helper.runAfterDelay(3, () -> PlayerMoves.recall(player));
		helper.runAfterDelay(9, () -> {
			helper.assertValueEqual(0, flying(helper).size(), "weapons in the air");
			helper.assertTrue(far.getHealth() == far.getMaxHealth(), "it still flew all the way");
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 40)
	public static void rightClickDoesNothingWithoutRecall(GameTestHelper helper) {
		Zombie zombie = zombie(helper, 6.5);
		Player player = thrower(helper, "throw");
		helper.runAfterDelay(3, () -> PlayerMoves.recall(player));
		helper.runAfterDelay(8, () -> {
			helper.assertTrue(zombie.getHealth() < zombie.getMaxHealth(), "it came back early");
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 40)
	public static void swappingEndsTheFlight(GameTestHelper helper) {
		Player player = thrower(helper, "throw");
		player.getInventory().setItem(1, new ItemStack(Items.STICK));
		helper.runAfterDelay(3, () -> {
			helper.assertValueEqual(1, flying(helper).size(), "weapons in the air");
			player.getInventory().selected = 1;
		});
		helper.runAfterDelay(5, () -> {
			helper.assertValueEqual(0, flying(helper).size(), "weapons in the air");
			helper.assertTrue(player.getInventory().getItem(0).is(Items.IRON_SWORD) && player.getInventory().getItem(1).is(Items.STICK), "inventory changed");
			helper.assertValueEqual(1, player.getInventory().countItem(Items.IRON_SWORD), "swords");
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 40)
	public static void anotherSwordEndsTheFlight(GameTestHelper helper) {
		Player player = thrower(helper, "throw");
		helper.runAfterDelay(3, () -> {
			ItemStack worn = new ItemStack(Items.IRON_SWORD);
			worn.setDamageValue(5);
			player.setItemInHand(InteractionHand.MAIN_HAND, worn);
		});
		helper.runAfterDelay(5, () -> {
			helper.assertValueEqual(1, flying(helper).size(), "weapons in the air");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
		});
		helper.runAfterDelay(7, () -> {
			helper.assertValueEqual(0, flying(helper).size(), "weapons in the air");
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 40)
	public static void branchAfterTheReleaseStillThrows(GameTestHelper helper) {
		Player player = thrower(helper, "throw_late");
		PlayerMoves.release(player, -1, 0);
		helper.assertTrue(PlayerMoves.branch(player, -1, 0, 0, 1, 1), "branch refused");
		helper.assertTrue(PlayerMoves.playing(player, move("slash").id(), null), "branch isn't running");
		PlayerMoves.release(player, -1, 0);
		helper.runAfterDelay(5, () -> {
			helper.assertValueEqual(1, flying(helper).size(), "weapons in the air");
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 40)
	public static void branchBeforeTheReleaseThrowsNothing(GameTestHelper helper) {
		Player player = thrower(helper, "throw_late");
		helper.assertTrue(PlayerMoves.branch(player, -1, 0, 0, 1, 1), "branch refused");
		helper.onEachTick(() -> helper.assertValueEqual(0, flying(helper).size(), "weapons in the air"));
		helper.runAfterDelay(8, () -> done(helper, player));
	}

	@GameTest(template = "empty", timeoutTicks = 40)
	public static void pierceTurnsItAround(GameTestHelper helper) {
		Zombie first = zombie(helper, 3.5), second = zombie(helper, 5.5);
		Player player = thrower(helper, "throw_one");
		helper.runAfterDelay(15, () -> {
			helper.assertTrue(first.getHealth() < first.getMaxHealth(), "first wasn't hit");
			helper.assertValueEqual(second.getMaxHealth(), second.getHealth(), "health of the second");
			helper.assertValueEqual(0, flying(helper).size(), "weapons in the air");
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 40)
	public static void noAttacksWhileItsOut(GameTestHelper helper) {
		Player player = thrower(helper, "throw");
		helper.runAfterDelay(5, () -> {
			helper.assertTrue(PlayerMoves.timeline(player) == null && flying(helper).size() == 1, "the move has to be over with the weapon still out");
			helper.assertFalse(PlayerMoves.start(player, move("slash"), 0, 1, 1), "attack started");
			helper.assertFalse(PlayerMoves.key(player, move("slash"), 2, 1, 1), "key move started");
			helper.assertFalse(PlayerMoves.play(player, move("slash"), true), "script move started");
		});
		helper.runAfterDelay(20, () -> {
			helper.assertTrue(PlayerMoves.start(player, move("slash"), 0, 2, 1), "attack didn't start with the weapon back");
			done(helper, player);
		});
	}

	private static void play(LivingEntity entity, String animation) {
		Animator.play(entity, Scripts.current().animation(id(animation)), 1, 0, 0, null, false, Map.of());
	}

	private static Player rowThrower(GameTestHelper helper, String animation) {
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 0.5)), 0, 0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BLAZE_ROD));
		play(player, animation);
		return player;
	}

	@GameTest(template = "empty", timeoutTicks = 40)
	public static void rowThrowsTheWeapon(GameTestHelper helper) {
		Zombie zombie = zombie(helper, 4.5);
		Player player = rowThrower(helper, "throws.twice");
		helper.onEachTick(() -> helper.assertTrue(flying(helper).size() < 2, "thrown twice"));
		helper.runAfterDelay(3, () -> helper.assertValueEqual(0, flying(helper).size(), "weapons in the air before the row"));
		helper.runAfterDelay(6, () -> {
			helper.assertValueEqual(1, flying(helper).size(), "weapons in the air");
			helper.assertTrue(flying(helper).getFirst().item().is(Items.BLAZE_ROD), "threw " + flying(helper).getFirst().item());
		});
		helper.runAfterDelay(10, () -> {
			helper.assertValueEqual(1.0, GoalTests.count(zombie, "row_hits"), "hits on the way out");
			helper.assertTrue(zombie.getDeltaMovement().z > 0.1, "pushed to " + zombie.getDeltaMovement());
		});
		helper.runAfterDelay(20, () -> {
			helper.assertValueEqual(2.0, GoalTests.count(zombie, "row_hits"), "hits there and back");
			helper.assertTrue(zombie.getDeltaMovement().z < -0.1, "pushed to " + zombie.getDeltaMovement() + " on the way back");
			helper.assertValueEqual(0, flying(helper).size(), "weapons in the air");
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 40)
	public static void noAttackFilesWhileARowsWeaponIsOut(GameTestHelper helper) {
		Zombie far = zombie(helper, 6.5);
		Player player = rowThrower(helper, "throws.recall");
		helper.runAfterDelay(4, () -> {
			helper.assertTrue(Animator.active(player).isEmpty() && flying(helper).size() == 1, "the animation has to be over with the weapon still out");
			PlayerAttacks.request(player, id("slash_1"), 1, 0, 0);
			helper.assertFalse(PlayerAttacks.playing(player, null), "attack started");
			helper.assertFalse(PlayerAttacks.play(player, Scripts.current().attacks().attack(id("slash_1")), true), "script attack started");
			PlayerMoves.recall(player);
		});
		helper.runAfterDelay(10, () -> {
			helper.assertValueEqual(0, flying(helper).size(), "weapons in the air");
			helper.assertValueEqual(0.0, GoalTests.count(far, "row_hits"), "hits, it still flew all the way");
			PlayerAttacks.request(player, id("slash_1"), 2, 0, 0);
			helper.assertTrue(PlayerAttacks.playing(player, id("slash_1")), "attack didn't start with the weapon back");
			PlayerAttacks.forget(player);
			helper.assertTrue(PlayerAttacks.play(player, Scripts.current().attacks().attack(id("slash_1")), true), "script attack didn't start with the weapon back");
			PlayerAttacks.forget(player);
			play(player, "throws.recall");
		});
		helper.runAfterDelay(12, () -> {
			helper.assertValueEqual(1, flying(helper).size(), "weapons in the air");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
		});
		helper.runAfterDelay(14, () -> {
			helper.assertValueEqual(0, flying(helper).size(), "weapons in the air with another item");
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 140)
	public static void aWeaponThatDoesntTickStillGoes(GameTestHelper helper) {
		Player player = rowThrower(helper, "throws.recall");
		ThrownWeapon[] weapon = new ThrownWeapon[1];
		helper.runAfterDelay(2, () -> {
			weapon[0] = flying(helper).getFirst();
			weapon[0].setPos(weapon[0].position().add(2000, 0, 0));
		});
		helper.runAfterDelay(100, () -> {
			PlayerMoves.tick(player);
			helper.assertFalse(weapon[0].isRemoved(), "gone before its time");
		});
		helper.runAfterDelay(125, () -> {
			helper.assertFalse(weapon[0].isRemoved(), "it ticked");
			PlayerMoves.tick(player);
			helper.assertTrue(weapon[0].isRemoved(), "still out");
			PlayerAttacks.request(player, id("slash_1"), 1, 0, 0);
			helper.assertTrue(PlayerAttacks.playing(player, id("slash_1")), "attack didn't start");
			PlayerAttacks.forget(player);
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 40)
	public static void aLoopThrowsOncePerPass(GameTestHelper helper) {
		Player player = rowThrower(helper, "throws.loop");
		Set<ThrownWeapon> thrown = new HashSet<>();
		helper.onEachTick(() -> {
			thrown.addAll(flying(helper));
			helper.assertTrue(flying(helper).size() < 2, "two in the air");
		});
		for (int pass = 1; pass <= 3; pass++) {
			int passes = pass;
			helper.runAfterDelay(pass * 10 - 1, () -> helper.assertValueEqual(passes, thrown.size(), "weapons after " + passes + " passes"));
		}
		helper.runAfterDelay(30, () -> done(helper, player));
	}

	@GameTest(template = "empty")
	public static void aRowBeforeASkipThrows(GameTestHelper helper) {
		Player player = rowThrower(helper, "throws.before_skip");
		helper.runAfterDelay(4, () -> {
			helper.assertValueEqual(0, flying(helper).size(), "weapons in the air before the jump");
			skip(helper, player, "throws.before_skip");
			helper.assertValueEqual(1, flying(helper).size(), "weapons in the air after the jump");
			done(helper, player);
		});
	}

	@GameTest(template = "empty")
	public static void aSkippedRowThrowsNothing(GameTestHelper helper) {
		Player player = rowThrower(helper, "throws.skipped");
		helper.onEachTick(() -> helper.assertValueEqual(0, flying(helper).size(), "weapons in the air"));
		helper.runAfterDelay(4, () -> skip(helper, player, "throws.skipped"));
		helper.runAfterDelay(15, () -> done(helper, player));
	}

	private static void skip(GameTestHelper helper, Player player, String animation) {
		Playing before = Animator.active(player).getFirst();
		Animator.skipRow(player, id(animation), before.number(), 0);
		helper.assertTrue(Animator.active(player).getFirst().start() < before.start(), "it didn't jump");
	}

	@GameTest(template = "empty", timeoutTicks = 40)
	public static void carryRowsTakeWhoItMeets(GameTestHelper helper) {
		Zombie zombie = zombie(helper, 3.5);
		Player player = rowThrower(helper, "throws.hook");
		double start = zombie.getX();
		for (int i = 6; i < 10; i++) helper.runAfterDelay(i, () -> player.moveTo(player.position().add(0.5, 0, 0)));
		helper.runAfterDelay(15, () -> {
			helper.assertTrue(zombie.getX() - start > 1.5, "only carried by " + (zombie.getX() - start));
			helper.assertTrue(zombie.distanceTo(player) < 1.5, zombie.distanceTo(player) + " blocks away");
			done(helper, player);
		});
	}

	@GameTest(template = "empty", timeoutTicks = 40)
	public static void theNextPlayDoesntTakeThem(GameTestHelper helper) {
		Player player = rowThrower(helper, "throws.hook");
		helper.runAfterDelay(3, () -> play(player, "throws.hook"));
		staysBehind(helper, player);
	}

	// 4 ticks a pass
	@GameTest(template = "empty", timeoutTicks = 40)
	public static void theNextPassDoesntTakeThem(GameTestHelper helper) {
		staysBehind(helper, rowThrower(helper, "throws.hook_loop"));
	}

	@GameTest(template = "empty", timeoutTicks = 40)
	public static void nobodyIsTakenAfterTheEnd(GameTestHelper helper) {
		staysBehind(helper, rowThrower(helper, "throws.hook_short"));
	}

	private static void staysBehind(GameTestHelper helper, Player player) {
		Zombie zombie = zombie(helper, 6.5);
		Vec3 start = zombie.position();
		for (int i = 6; i < 10; i++) helper.runAfterDelay(i, () -> player.moveTo(player.position().add(0.5, 0, 0)));
		helper.runAfterDelay(10, () -> {
			helper.assertTrue(GoalTests.count(zombie, "row_hits") > 0, "it never got there");
			helper.assertTrue(zombie.position().distanceTo(start) < 0.01, "taken along by " + zombie.position().subtract(start));
			done(helper, player);
		});
	}

	@GameTest(template = "empty")
	public static void mobsDontThrowTheirWeapon(GameTestHelper helper) {
		Zombie zombie = zombie(helper, 0.5);
		zombie.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		play(zombie, "throws.twice");
		helper.onEachTick(() -> helper.assertValueEqual(0, flying(helper).size(), "weapons in the air"));
		helper.runAfterDelay(10, () -> {
			AnimationHitbox hitbox = Scripts.current().animationHitboxes().get(id("throws.twice")).getFirst();
			helper.assertValueEqual(1, hitbox.failures(), "failures");
			helper.assertTrue(hitbox.firstFailure().contains("players"), "failed with " + hitbox.firstFailure());
			helper.succeed();
		});
	}
}
