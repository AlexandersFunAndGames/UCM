package com.alexander.ucm.gametest;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.ScriptException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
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
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;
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
	public static void nbtBlocks(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "functions/tag", """
			{"params": {"of": "entity", "nbt": "nbt"}, "body": [{"type": "merge_entity_nbt", "of": "$of", "nbt": "$nbt"}]}""",
			"functions/read", """
			{"params": {"of": "entity", "path": "string"}, "returns": "number", "value": {"type": "nbt_number", "nbt": {"type": "entity_nbt", "of": "$of"}, "path": "$path"}}""",
			"functions/with", """
			{"params": {"nbt": "nbt", "path": "string", "value": "any"}, "returns": "nbt", "value": {"type": "nbt_with", "nbt": "$nbt", "path": "$path", "value": "$value"}}""",
			"functions/write", """
			{"params": {"stack": "item_stack", "nbt": "nbt"}, "body": [{"type": "set_item_nbt", "stack": "$stack", "nbt": "$nbt"}]}""",
			"functions/label", """
			{"params": {"stack": "item_stack"}, "returns": "string", "value": {"type": "nbt_text", "nbt": {"type": "item_nbt", "stack": "$stack"}, "path": "Owner.name"}}""",
			"functions/contains", """
			{"params": {"text": "string", "part": "string"}, "returns": "boolean", "value": {"type": "text_contains", "text": "$text", "part": "$part"}}""",
			"functions/modded", """
			{"params": {"mod": "string"}, "returns": "boolean", "value": {"type": "mod_loaded", "mod": "$mod"}}""");
		Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, AT);
		CompoundTag custom = (CompoundTag) call(helper, scripts, "with", new CompoundTag(), "NeoForgeData.level", 3.0);
		call(helper, scripts, "tag", zombie, custom);
		helper.assertValueEqual(3.0, call(helper, scripts, "read", zombie, "NeoForgeData.level"), "merged");
		helper.assertValueEqual(0.0, call(helper, scripts, "read", zombie, "Nothing[0].here"), "missing path");

		CompoundTag changed = (CompoundTag) call(helper, scripts, "with", custom, "NeoForgeData.level", 4.0);
		helper.assertValueEqual(3, custom.getCompound("NeoForgeData").getInt("level"), "original");
		helper.assertValueEqual(4, changed.getCompound("NeoForgeData").getInt("level"), "copy");

		UUID uuid = zombie.getUUID();
		CompoundTag foreign = new CompoundTag();
		foreign.putUUID("UUID", UUID.randomUUID());
		call(helper, scripts, "tag", zombie, foreign);
		helper.assertValueEqual(uuid, zombie.getUUID(), "uuid after a merge");
		Vec3 stood = zombie.position();
		ListTag nowhere = new ListTag();
		for (int i = 0; i < 3; i++) nowhere.add(DoubleTag.valueOf(Double.NaN));
		foreign.put("Pos", nowhere);
		assertError(helper, "couldn't load", () -> call(helper, scripts, "tag", zombie, foreign));
		helper.assertTrue(zombie.position().equals(stood) && zombie.getUUID().equals(uuid), "half loaded at " + zombie.position());
		call(helper, scripts, "tag", zombie, call(helper, scripts, "with", new CompoundTag(), "Motion", List.of(0.0, 1.0, 0.0)));
		helper.assertValueEqual(new Vec3(0, 1, 0), zombie.getDeltaMovement(), "whole number motion");

		ItemStack sword = new ItemStack(Items.IRON_SWORD);
		call(helper, scripts, "write", sword, call(helper, scripts, "with", new CompoundTag(), "Owner.name", "Bob"));
		helper.assertValueEqual("Bob", call(helper, scripts, "label", sword), "item nbt");
		call(helper, scripts, "write", sword, new CompoundTag());
		helper.assertTrue(!sword.has(DataComponents.CUSTOM_DATA), "empty tag removes it");
		CustomData.update(DataComponents.CUSTOM_DATA, sword, tag -> tag.putString("ucm:data", "kept"));
		call(helper, scripts, "write", sword, new CompoundTag());
		helper.assertValueEqual("kept", sword.get(DataComponents.CUSTOM_DATA).copyTag().getString("ucm:data"), "stored data");

		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		assertError(helper, "player", () -> call(helper, scripts, "tag", player, custom));
		assertError(helper, "isn't a path", () -> call(helper, scripts, "read", zombie, "a["));
		assertError(helper, "there's nobody", () -> call(helper, scripts, "tag", null, custom));
		Scripts broken = MoveTests.load(helper, "functions/bad", """
			{"params": {"nbt": "nbt"}, "returns": "boolean", "value": {"type": "nbt_has", "nbt": "$nbt", "path": "a["}}""");
		helper.assertTrue(broken.errors().toString().contains("isn't a path"), broken.errors().toString());

		helper.assertValueEqual(true, call(helper, scripts, "contains", "Diamond Sword", "sword"), "has sword");
		helper.assertValueEqual(false, call(helper, scripts, "contains", "Diamond Sword", "axe"), "no axe");
		helper.assertValueEqual(true, call(helper, scripts, "modded", "ucm"), "ucm is loaded");
		helper.assertValueEqual(false, call(helper, scripts, "modded", "not_a_mod"), "unknown mod");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void itemModifiers(GameTestHelper helper) {
		Scripts scripts = MoveTests.load(helper, "functions/add", """
			{"params": {"item": "item_stack", "amount": "number"}, "body": [{"type": "add_item_modifier", "item": "$item",
				"attribute": "generic.attack_damage", "modifier": "ucmgametest:sharp", "amount": "$amount", "operation": "add_value"}]}""",
			"functions/amount", """
			{"params": {"item": "item_stack"}, "returns": "list<number>", "value": [
				{"type": "item_modifier", "item": "$item", "attribute": "generic.attack_damage", "modifier": "ucmgametest:sharp"},
				{"type": "item_modifier", "item": "$item", "attribute": "generic.attack_damage", "modifier": "minecraft:base_attack_damage"}]}""",
			"functions/damage", """
			{"params": {"item": "item_stack"}, "body": [{"type": "remove_item_modifier", "item": "$item", "attribute": "generic.attack_damage"}]}""",
			"functions/armor", """
			{"params": {"item": "item_stack"}, "body": [
				{"type": "remove_item_modifier", "item": "$item", "attribute": "generic.armor", "modifier": "minecraft:armor.helmet"},
				{"type": "remove_item_modifier", "item": "$item", "attribute": "generic.armor_toughness"}]}""");
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
		ItemStack sword = player.getMainHandItem();
		call(helper, scripts, "add", sword, 4.0);
		helper.assertValueEqual(List.of(4.0, 3.0 + Tiers.IRON.getAttackDamageBonus()), call(helper, scripts, "amount", sword), "added");
		call(helper, scripts, "add", sword, 6.0);
		helper.assertValueEqual(List.of(6.0, 3.0 + Tiers.IRON.getAttackDamageBonus()), call(helper, scripts, "amount", sword), "replaced");
		helper.assertValueEqual(3, sword.get(DataComponents.ATTRIBUTE_MODIFIERS).modifiers().size(), "entries");

		call(helper, scripts, "damage", sword);
		helper.assertValueEqual(List.of(0.0, 0.0), call(helper, scripts, "amount", sword), "removed");
		helper.assertValueEqual(1, player.getMainHandItem().get(DataComponents.ATTRIBUTE_MODIFIERS).modifiers().size(), "attack speed stays");

		// armor reads its defaults again from an empty component
		ItemStack helmet = new ItemStack(Items.IRON_HELMET);
		call(helper, scripts, "armor", helmet);
		double[] left = {0};
		helmet.forEachModifier(EquipmentSlot.HEAD, (attribute, modifier) -> left[0] += Math.abs(modifier.amount()));
		helper.assertValueEqual(0.0, left[0], "helmet armor stays gone");
		helper.succeed();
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
