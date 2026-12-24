package com.alexander.ucm.gametest;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.script.node.Effects;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

// hands.left is one off hand hit, the dual weapon is an iron sword with a diamond one off hand
@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class HandTests {
	@Nullable
	private static LivingEntity watched;
	private static Runnable midHit;
	@Nullable
	private static Player refilled;

	static {
		NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, event -> {
			if (event.getEntity() != watched) return;
			watched = null;
			midHit.run();
		});
		// like mods that refill the hand when an item breaks
		NeoForge.EVENT_BUS.addListener(PlayerDestroyItemEvent.class, event -> {
			if (event.getEntity() == refilled) refilled.setItemInHand(event.getHand(), new ItemStack(Items.SHIELD));
		});
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static Animation animation() {
		return Scripts.current().animation(id("hands.left"));
	}

	// the same hit as the hands.left row, for tests that attack without the animation
	private static Move.Hit left() {
		return Move.Hit.plain(InteractionHand.OFF_HAND, 1, 0, 0, false, false);
	}

	// plays it and reports the hit the way a client does
	private static void hitLeft(ServerPlayer player, LivingEntity target) {
		Animator.play(player, animation(), 1, 0, 0, null, false, Map.of());
		Animator.hit(player, id("hands.left"), Animator.active(player).getFirst().number(), 0, List.of(target.getId()));
	}

	private static ServerPlayer dual(GameTestHelper helper, int damage) {
		ServerPlayer player = AttackFileTests.player(helper);
		player.setGameMode(GameType.SURVIVAL);
		player.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 1.5)), 0, 0);
		ItemStack diamond = new ItemStack(Items.DIAMOND_SWORD);
		diamond.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SHARPNESS), 5);
		diamond.setDamageValue(damage);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		player.setItemInHand(InteractionHand.OFF_HAND, diamond);
		// attribute modifiers apply on the next tick
		player.doTick();
		return player;
	}

	private static Zombie zombie(GameTestHelper helper, double x) {
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(x, 0, 3.5));
		zombie.getAttribute(Attributes.ARMOR).setBaseValue(0);
		return zombie;
	}

	private static void lost(GameTestHelper helper, float expected, LivingEntity target, String what) {
		float lost = target.getMaxHealth() - target.getHealth();
		helper.assertTrue(Math.abs(lost - expected) < 0.01F, what + " dealt " + lost + ", expected " + expected);
	}

	private static void done(GameTestHelper helper, ServerPlayer player) {
		PlayerAttacks.forget(player);
		Animator.forget(player);
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void offHandHitUsesItsItem(GameTestHelper helper) {
		ServerPlayer player = dual(helper, 0);
		ItemStack iron = player.getMainHandItem(), diamond = player.getOffhandItem();
		double before = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
		Zombie zombie = zombie(helper, 2.5);
		hitLeft(player, zombie);
		// 1 for the fist, 6 for the sword, 3 for sharpness
		lost(helper, 10, zombie, "the off hand");
		helper.assertValueEqual(1, diamond.getDamageValue(), "wear on the diamond sword");
		helper.assertValueEqual(0, iron.getDamageValue(), "wear on the iron sword");
		helper.assertTrue(player.getMainHandItem() == iron && player.getOffhandItem() == diamond, "the swords aren't where they were");
		helper.assertValueEqual(before, player.getAttributeValue(Attributes.ATTACK_DAMAGE), "attack damage after it");
		player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.IRON_AXE));
		double speed = Hits.attackSpeed(player, InteractionHand.OFF_HAND);
		helper.assertTrue(Math.abs(speed - 0.9) < 0.001, "attack speed with an axe in the off hand is " + speed);
		done(helper, player);
	}

	// attributes only update on the next tick
	@GameTest(template = "empty")
	public static void lengthRightAfterSwitch(GameTestHelper helper) {
		ServerPlayer player = dual(helper, 0);
		Inventory inventory = player.getInventory();
		inventory.setItem(1, new ItemStack(Items.IRON_AXE));
		for (int slot : new int[] {1, 2, 1, 0}) {
			inventory.selected = slot;
			double right = Effects.swingSpeed(player, InteractionHand.MAIN_HAND, animation()), left = Effects.swingSpeed(player, InteractionHand.OFF_HAND, animation());
			player.doTick();
			double later = Effects.swingSpeed(player, InteractionHand.MAIN_HAND, animation()), leftLater = Effects.swingSpeed(player, InteractionHand.OFF_HAND, animation());
			helper.assertTrue(Math.abs(right - later) < 0.001, "slot " + slot + " plays at " + right + ", a tick later " + later);
			helper.assertTrue(Math.abs(left - leftLater) < 0.001, "slot " + slot + " plays at " + left + " for the off hand, a tick later " + leftLater);
		}
		done(helper, player);
	}

	// things a hurt script can do while the hands are swapped
	@GameTest(template = "empty")
	public static void offHandHitStartsMoves(GameTestHelper helper) {
		ServerPlayer player = dual(helper, 0);
		ItemStack iron = player.getMainHandItem(), diamond = player.getOffhandItem();
		double before = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
		Zombie zombie = zombie(helper, 2.5), other = zombie(helper, 1.5);
		boolean[] played = new boolean[1];
		watched = zombie;
		midHit = () -> {
			helper.assertValueEqual("dual", Scripts.current().moves().weapon(player).id().getPath(), "weapon file during the hit");
			// always crits
			Hits.attack(player, other, Move.Hit.plain(InteractionHand.MAIN_HAND, 1, 0, 0, false, true), true, null);
			played[0] = PlayerAttacks.play(player, Scripts.current().attacks().attack(id("hands_turret")), true);
		};
		hitLeft(player, zombie);
		helper.assertTrue(played[0], "turret didn't start");
		lost(helper, 10, zombie, "the off hand");
		lost(helper, 9, other, "the main hand inside it");
		helper.assertTrue(player.getMainHandItem() == iron && player.getOffhandItem() == diamond, "the swords aren't where they were");
		helper.assertValueEqual(before, player.getAttributeValue(Attributes.ATTACK_DAMAGE), "attack damage after it");
		PlayerAttacks.tick(player);
		helper.assertTrue(PlayerAttacks.playing(player, id("hands_turret")), "turret got canceled");
		done(helper, player);
	}

	@GameTest(template = "empty")
	public static void offHandItemBreaks(GameTestHelper helper) {
		ServerPlayer player = dual(helper, Items.DIAMOND_SWORD.getDefaultInstance().getMaxDamage() - 1);
		ItemStack iron = player.getMainHandItem();
		double before = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
		Zombie zombie = zombie(helper, 2.5);
		hitLeft(player, zombie);
		helper.assertTrue(player.getOffhandItem().isEmpty(), "still there: " + player.getOffhandItem());
		helper.assertTrue(player.getMainHandItem() == iron, "main hand has " + player.getMainHandItem());
		player.doTick();
		helper.assertValueEqual(before, player.getAttributeValue(Attributes.ATTACK_DAMAGE), "attack damage after it");
		done(helper, player);
	}

	@GameTest(template = "empty")
	public static void offHandHitKeepsExtraHearts(GameTestHelper helper) {
		ServerPlayer player = dual(helper, 0);
		player.getMainHandItem().set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.builder()
			.add(Attributes.MAX_HEALTH, new AttributeModifier(id("hearts"), 10, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND).build());
		player.doTick();
		player.setHealth(30);
		Zombie zombie = zombie(helper, 2.5);
		watched = zombie;
		midHit = () -> player.heal(1);
		Hits.attack(player, zombie, left(), true, null);
		helper.assertValueEqual(30F, player.getHealth(), "health after a heal in the middle of it");
		done(helper, player);
	}

	@GameTest(template = "empty")
	public static void shieldBreaksInOffHandHit(GameTestHelper helper) {
		ServerPlayer player = dual(helper, 0);
		ItemStack iron = player.getMainHandItem(), shield = new ItemStack(Items.SHIELD);
		shield.setDamageValue(shield.getMaxDamage() - 1);
		player.setItemInHand(InteractionHand.OFF_HAND, shield);
		player.startUsingItem(InteractionHand.OFF_HAND);
		// a shield takes a few ticks to start blocking
		for (int i = 0; i < 6; i++) player.doTick();
		// a player that just joined can't be hurt
		for (int i = 0; i < 60; i++) player.tick();
		Zombie zombie = zombie(helper, 2.5);
		watched = zombie;
		midHit = () -> player.hurt(player.damageSources().mobAttack(zombie), 5);
		refilled = player;
		Hits.attack(player, zombie, left(), true, null);
		refilled = null;
		helper.assertTrue(shield.isEmpty(), "the shield didn't break");
		helper.assertTrue(player.getMainHandItem() == iron, "main hand has " + player.getMainHandItem());
		helper.assertTrue(player.getOffhandItem().is(Items.SHIELD), "off hand has " + player.getOffhandItem());
		done(helper, player);
	}

	// an effect and the off hand sword use the same modifier id
	@GameTest(template = "empty")
	public static void offHandHitKeepsSharedModifier(GameTestHelper helper) {
		ServerPlayer player = dual(helper, 0);
		AttributeInstance fall = player.getAttribute(Attributes.SAFE_FALL_DISTANCE);
		fall.addPermanentModifier(new AttributeModifier(id("shared"), 3, AttributeModifier.Operation.ADD_VALUE));
		player.getOffhandItem().set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.builder()
			.add(Attributes.SAFE_FALL_DISTANCE, new AttributeModifier(id("shared"), 2, AttributeModifier.Operation.ADD_MULTIPLIED_BASE), EquipmentSlotGroup.MAINHAND).build());
		CompoundTag before = fall.save();
		Zombie zombie = zombie(helper, 2.5);
		double[] during = new double[1];
		watched = zombie;
		midHit = () -> during[0] = fall.getValue();
		Hits.attack(player, zombie, left(), true, null);
		helper.assertValueEqual(9.0, during[0], "safe fall during the hit");
		helper.assertValueEqual(6.0, fall.getValue(), "safe fall after it");
		helper.assertValueEqual(before, fall.save(), "what gets saved");
		done(helper, player);
	}
}
