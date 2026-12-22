package com.alexander.ucm.gametest;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.PlayerMoves;
import com.alexander.ucm.neoforge.MoveCancelPayload;
import com.alexander.ucm.neoforge.MoveLandedPayload;
import com.alexander.ucm.neoforge.MovePlayPayload;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.ConnectionProtocol;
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
import net.neoforged.neoforge.network.registration.ChannelAttributes;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.List;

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
		NeoForge.EVENT_BUS.addListener(PlayerDestroyItemEvent.class, event -> {
			if (event.getEntity() == refilled) refilled.setItemInHand(event.getHand(), new ItemStack(Items.SHIELD));
		});
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmgametest", path);
	}

	private static Move move(String name) {
		return Scripts.current().moves().move(id(name));
	}

	private static Move.Hit left() {
		return move("left").phases().getFirst().hits().getFirst();
	}

	private static ServerPlayer dual(GameTestHelper helper, int damage) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		player.moveTo(helper.absoluteVec(new Vec3(2.5, 0, 1.5)), 0, 0);
		ChannelAttributes.getOrCreateCommonChannels(player.connection.getConnection(), ConnectionProtocol.PLAY).addAll(List.of(MovePlayPayload.TYPE.id(), MoveLandedPayload.TYPE.id(), MoveCancelPayload.TYPE.id()));
		ItemStack diamond = new ItemStack(Items.DIAMOND_SWORD);
		diamond.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SHARPNESS), 5);
		diamond.setDamageValue(damage);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		player.setItemInHand(InteractionHand.OFF_HAND, diamond);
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
		PlayerMoves.forget(player);
		helper.getLevel().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void offHandHitUsesItsItem(GameTestHelper helper) {
		ServerPlayer player = dual(helper, 0);
		ItemStack iron = player.getMainHandItem(), diamond = player.getOffhandItem();
		double before = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
		Zombie zombie = zombie(helper, 2.5);
		helper.assertTrue(PlayerMoves.start(player, move("left"), 0, 1, 0), "left didn't start");
		PlayerMoves.hit(player, 1, 0, List.of(zombie.getId()));
		// 1 for the fist, 6 for the sword, 3 for sharpness
		lost(helper, 10, zombie, "the off hand");
		helper.assertValueEqual(1, diamond.getDamageValue(), "wear on the diamond sword");
		helper.assertValueEqual(0, iron.getDamageValue(), "wear on the iron sword");
		helper.assertTrue(player.getMainHandItem() == iron && player.getOffhandItem() == diamond, "the swords aren't where they were");
		helper.assertValueEqual(before, player.getAttributeValue(Attributes.ATTACK_DAMAGE), "attack damage after it");
		player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.IRON_AXE));
		double speed = Hits.attackSpeed(player, move("left"));
		helper.assertTrue(Math.abs(speed - 0.9) < 0.001, "attack speed with an axe in the off hand is " + speed);
		done(helper, player);
	}

	@GameTest(template = "empty")
	public static void lengthRightAfterSwitch(GameTestHelper helper) {
		ServerPlayer player = dual(helper, 0);
		Inventory inventory = player.getInventory();
		inventory.setItem(1, new ItemStack(Items.IRON_AXE));
		for (int slot : new int[] {1, 2, 1, 0}) {
			inventory.selected = slot;
			int[] right = move("slash").durations(Hits.attackSpeed(player, move("slash"))), left = move("left").durations(Hits.attackSpeed(player, move("left")));
			player.doTick();
			int[] later = move("slash").durations(player.getAttributeValue(Attributes.ATTACK_SPEED)), leftLater = move("left").durations(Hits.attackSpeed(player, move("left")));
			helper.assertTrue(Arrays.equals(right, later), "slot " + slot + " takes " + Arrays.toString(right) + ", a tick later " + Arrays.toString(later));
			helper.assertTrue(Arrays.equals(left, leftLater), "slot " + slot + " takes " + Arrays.toString(left) + " for the off hand, a tick later " + Arrays.toString(leftLater));
		}
		done(helper, player);
	}

	@GameTest(template = "empty")
	public static void offHandHitStartsMoves(GameTestHelper helper) {
		ServerPlayer player = dual(helper, 0);
		ItemStack iron = player.getMainHandItem(), diamond = player.getOffhandItem();
		double before = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
		Zombie zombie = zombie(helper, 2.5), other = zombie(helper, 1.5);
		helper.assertTrue(PlayerMoves.start(player, move("left"), 0, 1, 0), "left didn't start");
		boolean[] played = new boolean[1];
		watched = zombie;
		midHit = () -> {
			helper.assertValueEqual("dual", Scripts.current().moves().weapon(player).id().getPath(), "weapon file during the hit");
			Hits.attack(player, other, move("jab").phases().getFirst().hits().getFirst(), true, null);
			played[0] = PlayerMoves.play(player, move("turret"), true);
		};
		PlayerMoves.hit(player, 1, 0, List.of(zombie.getId()));
		helper.assertTrue(played[0], "turret didn't start");
		lost(helper, 10, zombie, "the off hand");
		lost(helper, 9, other, "the main hand inside it");
		helper.assertTrue(player.getMainHandItem() == iron && player.getOffhandItem() == diamond, "the swords aren't where they were");
		helper.assertValueEqual(before, player.getAttributeValue(Attributes.ATTACK_DAMAGE), "attack damage after it");
		PlayerMoves.tick(player);
		helper.assertTrue(PlayerMoves.playing(player, move("turret").id(), null), "turret got canceled");
		done(helper, player);
	}

	@GameTest(template = "empty")
	public static void offHandItemBreaks(GameTestHelper helper) {
		ServerPlayer player = dual(helper, Items.DIAMOND_SWORD.getDefaultInstance().getMaxDamage() - 1);
		ItemStack iron = player.getMainHandItem();
		double before = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
		Zombie zombie = zombie(helper, 2.5);
		helper.assertTrue(PlayerMoves.start(player, move("left"), 0, 1, 0), "left didn't start");
		PlayerMoves.hit(player, 1, 0, List.of(zombie.getId()));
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
		for (int i = 0; i < 6; i++) player.doTick();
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
