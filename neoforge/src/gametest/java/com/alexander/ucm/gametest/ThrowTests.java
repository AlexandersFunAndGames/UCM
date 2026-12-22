package com.alexander.ucm.gametest;

import com.alexander.ucm.anim.Animator;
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

import java.util.List;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class ThrowTests {
	private static Move move(String name) {
		return Scripts.current().moves().move(ResourceLocation.fromNamespaceAndPath("ucmgametest", name));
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
}
