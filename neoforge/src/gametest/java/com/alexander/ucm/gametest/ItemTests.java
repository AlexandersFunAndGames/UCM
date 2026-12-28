package com.alexander.ucm.gametest;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.ScriptException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.function.Consumer;

@GameTestHolder("ucmgametest")
@PrefixGameTestTemplate(false)
public class ItemTests {
	private static final BlockPos AT = new BlockPos(1, 1, 1);

	private static Object call(GameTestHelper helper, Scripts scripts, String function, Object... args) {
		helper.assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		return scripts.function(ResourceLocation.fromNamespaceAndPath("ucmgametest", function)).invoke(new Ctx(0, 100_000), args);
	}

	private static void assertError(GameTestHelper helper, String message, Runnable run) {
		try {
			run.run();
			helper.fail("no script error");
		} catch (ScriptException e) {
			helper.assertTrue(e.getMessage().contains(message), e.getMessage());
		}
	}

	@GameTest(template = "empty")
	public static void readItems(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "functions/held", """
			{"params": {"of": "living"}, "returns": "item_stack", "value": {"type": "held_item", "of": "$of"}}""",
			"functions/head", """
			{"params": {"of": "living", "slot": "string"}, "returns": "item_stack", "value": {"type": "equipped", "of": "$of", "slot": "$slot"}}""",
			"functions/carried", """
			{"params": {"of": "player"}, "returns": "list<item_stack>", "value": {"type": "inventory", "of": "$of"}}""",
			"functions/make", """
			{"params": {"item": "string", "count": "number"}, "returns": "item_stack", "value": {"type": "item", "item": "$item", "count": "$count"}}""",
			"functions/copy", """
			{"params": {"stack": "item_stack"}, "returns": "item_stack", "value": {"type": "copy_item", "stack": "$stack"}}""",
			"functions/sword", """
			{"params": {"stack": "item_stack"}, "returns": "boolean", "value": {"type": "item_is", "stack": "$stack", "item": "#minecraft:swords"}}""",
			"functions/find", """
			{"params": {"list": "list<item_stack>", "value": "item_stack"}, "returns": "list<any>", "value": [
				{"type": "list_contains", "list": "$list", "value": "$value"},
				{"type": "list_index_of", "list": "$list", "value": "$value"},
				{"type": "list_size", "list": {"type": "list_remove", "list": "$list", "value": "$value"}}]}""",
			"functions/count", """
			{"params": {"stack": "item_stack"}, "returns": "number", "value": {"type": "get", "property": "count", "of": "$stack"}}""");
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, AT);
		ItemStack empty = (ItemStack) call(helper, scripts, "held", zombie);
		helper.assertTrue(empty != null && empty.isEmpty(), "empty hand");
		zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
		zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		ItemStack held = (ItemStack) call(helper, scripts, "held", zombie);
		helper.assertTrue(held == zombie.getMainHandItem(), "not the live stack");
		helper.assertTrue(call(helper, scripts, "head", zombie, "head") == zombie.getItemBySlot(EquipmentSlot.HEAD), "head");
		ItemStack copy = (ItemStack) call(helper, scripts, "copy", held);
		helper.assertTrue(copy != held && ItemStack.matches(copy, held), "copy");
		helper.assertValueEqual(true, call(helper, scripts, "sword", held), "sword tag");
		helper.assertValueEqual(false, call(helper, scripts, "sword", empty), "empty is no sword");

		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.getInventory().setItem(3, new ItemStack(Items.STONE, 5));
		player.getInventory().setItem(20, new ItemStack(Items.APPLE));
		List<?> carried = (List<?>) call(helper, scripts, "carried", player);
		helper.assertValueEqual(2, carried.size(), "carried stacks");

		ItemStack made = (ItemStack) call(helper, scripts, "make", "minecraft:apple", 3.0);
		helper.assertTrue(made.is(Items.APPLE) && made.getCount() == 3, "made " + made);
		helper.assertValueEqual(List.of(true, 1.0, 1.0), call(helper, scripts, "find", carried, made), "finding apples");

		assertError(helper, "holds at most 64", () -> call(helper, scripts, "make", "minecraft:apple", 65.0));
		assertError(helper, "unknown item", () -> call(helper, scripts, "make", null, 1.0));
		assertError(helper, "there's nobody", () -> call(helper, scripts, "held", new Object[]{null}));
		assertError(helper, "there's nobody", () -> call(helper, scripts, "head", null, "head"));
		assertError(helper, "unknown slot", () -> call(helper, scripts, "head", zombie, null));
		assertError(helper, "there's no player", () -> call(helper, scripts, "carried", new Object[]{null}));
		for (String function : List.of("copy", "sword", "count")) {
			assertError(helper, "expected an item, but the value is empty", () -> call(helper, scripts, function, new Object[]{null}));
		}
		assertError(helper, "but the value is empty", () -> call(helper, scripts, "find", null, made));
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void changeItems(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "functions/count", """
			{"params": {"stack": "item_stack", "value": "number"}, "body": [{"type": "set", "property": "count", "of": "$stack", "value": "$value"}]}""",
			"functions/damage", """
			{"params": {"stack": "item_stack", "value": "number"}, "body": [{"type": "set", "property": "damage", "of": "$stack", "value": "$value"}]}""",
			"functions/rename", """
			{"params": {"stack": "item_stack"}, "body": [{"type": "set", "property": "item_custom_name", "of": "$stack", "value": "Bob"}]}""",
			"functions/give", """
			{"params": {"to": "living", "stack": "item_stack"}, "body": [{"type": "give_item", "to": "$to", "stack": "$stack"}]}""",
			"functions/equip", """
			{"params": {"of": "living", "stack": "item_stack"}, "body": [{"type": "set_equipped", "of": "$of", "slot": "offhand", "stack": "$stack"}]}""",
			"functions/arm", """
			{"params": {"of": "living", "slot": "string", "stack": "item_stack"}, "body": [{"type": "set_equipped", "of": "$of", "slot": "$slot", "stack": "$stack"}]}""",
			"functions/drop", """
			{"params": {"level": "level", "at": "vec3", "stack": "item_stack"}, "body": [{"type": "drop_item", "level": "$level", "at": "$at", "stack": "$stack"}]}""",
			"functions/use", """
			{"params": {"stack": "item_stack", "count": "number"}, "body": [{"type": "use_up", "stack": "$stack", "count": "$count"}]}""",
			"functions/wear", """
			{"params": {"stack": "item_stack", "amount": "number", "by": "living"}, "body": [{"type": "damage_item", "stack": "$stack", "amount": "$amount", "by": "$by"}]}""",
			"functions/cool", """
			{"params": {"player": "player", "item": "string"}, "body": [{"type": "set_cooldown", "player": "$player", "item": "$item", "seconds": 2}]}""");
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		ItemStack sword = new ItemStack(Items.IRON_SWORD);
		player.setItemSlot(EquipmentSlot.MAINHAND, sword);
		call(helper, scripts, "damage", sword, 10.0);
		call(helper, scripts, "rename", sword);
		helper.assertValueEqual(10, player.getMainHandItem().getDamageValue(), "damage");
		helper.assertValueEqual("Bob", player.getMainHandItem().getHoverName().getString(), "name");
		assertError(helper, "holds at most 1", () -> call(helper, scripts, "count", sword, 2.0));
		assertError(helper, "has no durability", () -> call(helper, scripts, "damage", new ItemStack(Items.STONE), 1.0));
		assertError(helper, "there's no item", () -> call(helper, scripts, "damage", ItemStack.EMPTY, 1.0));
		assertError(helper, "there's no item", () -> call(helper, scripts, "count", ItemStack.EMPTY, 5.0));
		assertError(helper, "there's no item", () -> call(helper, scripts, "rename", ItemStack.EMPTY));
		call(helper, scripts, "use", ItemStack.EMPTY, 1.0);
		helper.assertValueEqual(0, ItemStack.EMPTY.getCount(), "empty count");
		helper.assertTrue(!ItemStack.EMPTY.has(DataComponents.CUSTOM_NAME), "empty got a name");

		ItemStack apples = new ItemStack(Items.APPLE, 3);
		call(helper, scripts, "use", apples, 5.0);
		helper.assertValueEqual(0, apples.getCount(), "used up");

		ItemStack pick = new ItemStack(Items.WOODEN_PICKAXE);
		player.setItemSlot(EquipmentSlot.MAINHAND, pick);
		player.getAbilities().instabuild = true;
		call(helper, scripts, "wear", pick, 1000.0, player);
		helper.assertValueEqual(0, pick.getDamageValue(), "creative");
		player.getAbilities().instabuild = false;
		call(helper, scripts, "wear", pick, 1000.0, player);
		helper.assertTrue(player.getMainHandItem().isEmpty(), "didn't break");

		ItemStack gift = new ItemStack(Items.DIAMOND, 2);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, AT);
		call(helper, scripts, "equip", zombie, gift);
		helper.assertTrue(zombie.getOffhandItem() != gift && ItemStack.matches(gift, zombie.getOffhandItem()), "equipped copy");
		Vec3 at = helper.absoluteVec(new Vec3(1.5, 2, 1.5));
		player.moveTo(at);
		call(helper, scripts, "give", zombie, gift);
		for (int i = 0; i < 36; i++) player.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
		call(helper, scripts, "give", player, gift);
		call(helper, scripts, "give", player, ItemStack.EMPTY);
		call(helper, scripts, "drop", helper.getLevel(), at, gift);
		List<ItemEntity> drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, zombie.getBoundingBox().inflate(2), e -> e.getItem().is(Items.DIAMOND));
		helper.assertValueEqual(3, drops.size(), "mob, full inventory and level drops");
		helper.assertTrue(drops.stream().noneMatch(e -> e.getItem() == gift), "shared stack");
		helper.assertValueEqual(2, gift.getCount(), "gift untouched");

		call(helper, scripts, "cool", player, "minecraft:ender_pearl");
		helper.assertTrue(player.getCooldowns().isOnCooldown(Items.ENDER_PEARL), "no cooldown");

		// the script swaps the sword out mid hit, then vanilla breaks the old one
		ItemStack worn = new ItemStack(Items.IRON_SWORD);
		worn.setDamageValue(worn.getMaxDamage() - 1);
		player.setItemSlot(EquipmentSlot.MAINHAND, worn);
		player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
		Consumer<LivingIncomingDamageEvent> swap = event -> {
			if (event.getEntity() == zombie) call(helper, scripts, "arm", player, "mainhand", new ItemStack(Items.IRON_AXE));
		};
		NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, swap);
		player.attack(zombie);
		NeoForge.EVENT_BUS.unregister(swap);
		helper.assertTrue(worn.isEmpty(), "the sword didn't break");
		helper.assertTrue(player.getMainHandItem().is(Items.IRON_AXE), "main hand");
		helper.assertTrue(player.getOffhandItem().is(Items.SHIELD), "the off hand got wiped");

		assertError(helper, "only mobs", () -> call(helper, scripts, "arm", player, "body", gift));
		assertError(helper, "there's nobody", () -> call(helper, scripts, "give", null, gift));
		assertError(helper, "there's nobody", () -> call(helper, scripts, "equip", null, gift));
		assertError(helper, "there's nobody", () -> call(helper, scripts, "wear", gift, 1.0, null));
		assertError(helper, "there's no player", () -> call(helper, scripts, "cool", null, "minecraft:apple"));
		assertError(helper, "unknown item", () -> call(helper, scripts, "cool", player, null));
		assertError(helper, "expected an item", () -> call(helper, scripts, "give", player, null));
		assertError(helper, "expected an item", () -> call(helper, scripts, "drop", helper.getLevel(), at, null));
		assertError(helper, "expected an item", () -> call(helper, scripts, "use", null, 1.0));
		helper.succeed();
	}
}
