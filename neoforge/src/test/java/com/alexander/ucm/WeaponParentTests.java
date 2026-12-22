package com.alexander.ucm;

import com.alexander.ucm.editor.anim.WeaponDraft;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.WeaponParser;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class WeaponParentTests {
	private final List<LoadError> errors = new ArrayList<>();

	private Moves load(String... weapons) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		for (String name : List.of("slash", "jab")) files.put(id("moves/" + name), JsonParser.parseString("{\"phases\": [{\"name\": \"a\", \"duration\": 4}]}"));
		for (int i = 0; i < weapons.length; i += 2) files.put(id("weapons/" + weapons[i]), JsonParser.parseString(weapons[i + 1]));
		return Moves.load(files, id -> true, id -> Map.of(), JsonOps.INSTANCE, errors);
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("test", path);
	}

	@Test
	void childTakesWhatItLeavesOut() {
		Moves moves = load("sword", """
			{"items": ["minecraft:iron_sword"], "priority": 3, "attacks": ["test:slash"], "sprint": ["test:jab"], "air": ["test:jab"], "keys": {"1": "test:slash", "2": "test:slash"}}""", "katana", """
			{"items": ["minecraft:diamond_sword"], "parent": "test:sword", "sprint": ["test:slash"], "air": [], "keys": {"2": "test:jab"}}""");
		assertEquals(List.of(), errors);
		Weapon katana = moves.weapon(new ItemStack(Items.DIAMOND_SWORD), ItemStack.EMPTY);
		assertEquals(List.of(moves.move(id("slash"))), katana.attacks());
		assertEquals(List.of(moves.move(id("slash"))), katana.sprint());
		assertEquals(List.of(), katana.air());
		assertEquals(Map.of(1, moves.move(id("slash")), 2, moves.move(id("jab"))), katana.keys());
		assertEquals(4, katana.priority());
		assertEquals(katana, WeaponParser.parse(id("weapons/katana"), moves.files().get(id("weapons/katana")), moves.moves(), moves.files(), JsonOps.INSTANCE, errors));
	}

	@Test
	void brokenParentsAreErrors() {
		load("a", """
			{"items": ["minecraft:stick"], "parent": "test:b"}""", "b", """
			{"items": ["minecraft:stick"], "parent": "test:a"}""", "c", """
			{"items": ["minecraft:stick"], "parent": "test:nope"}""", "d", """
			{"items": ["minecraft:stick"], "parent": "test:c"}""");
		assertEquals(List.of("a parent loops back to this weapon", "b parent loops back to this weapon", "c parent unknown weapon 'test:nope'", "d parent test:c failed to load"),
			errors.stream().map(e -> e.file().getPath().substring(Moves.WEAPONS.length()) + " " + e.path() + " " + e.message()).sorted().toList());
	}

	@Test
	void offhandPicksTheFile() {
		Moves moves = load("a_sword", """
			{"items": ["minecraft:iron_sword"], "attacks": ["test:slash"]}""", "dual", """
			{"parent": "test:a_sword", "offhand": ["minecraft:iron_sword"], "priority": 0, "attacks": ["test:jab"]}""", "shielded", """
			{"parent": "test:a_sword", "offhand": ["minecraft:shield"], "priority": 0}""");
		moves.checkTies();
		assertEquals(List.of(), errors);
		assertEquals(List.of(), moves.ties());
		ItemStack sword = new ItemStack(Items.IRON_SWORD);
		assertEquals(id("dual"), moves.weapon(sword, sword.copy()).id());
		assertEquals(id("shielded"), moves.weapon(sword, new ItemStack(Items.SHIELD)).id());
		assertEquals(id("a_sword"), moves.weapon(sword, ItemStack.EMPTY).id());
	}

	@Test
	void badOffhandsAreErrors() {
		load("both", """
			{"items": ["minecraft:stick"], "two_handed": true, "offhand": ["minecraft:stick"], "attacks": ["test:slash"]}""", "empty", """
			{"items": ["minecraft:stick"], "offhand": [], "attacks": ["test:slash"]}""", "heavy", """
			{"items": ["minecraft:stick"], "two_handed": true, "attacks": ["test:slash"]}""", "inherited", """
			{"parent": "test:heavy", "offhand": ["minecraft:stick"]}""");
		assertEquals(List.of("both two_handed", "empty offhand", "inherited two_handed"), errors.stream().map(e -> e.file().getPath().substring(Moves.WEAPONS.length()) + " " + e.path()).sorted().toList());
	}

	@Test
	void unknownItemOnlyWarns() {
		Moves moves = load("sword", """
			{"items": ["othermod:katana", "minecraft:iron_sword"], "attacks": ["test:slash"]}""");
		moves.checkTies();
		assertEquals(List.of(), errors);
		assertEquals(id("sword"), moves.weapon(new ItemStack(Items.IRON_SWORD), ItemStack.EMPTY).id());
		assertEquals(List.of("unknown item 'othermod:katana'"), moves.ties().stream().map(LoadError::message).toList());
	}

	private static ItemStack stick(int model, String data) throws CommandSyntaxException {
		ItemStack stick = new ItemStack(Items.STICK);
		if (model > 0) stick.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(model));
		if (data != null) stick.set(DataComponents.CUSTOM_DATA, CustomData.of(TagParser.parseTag(data)));
		return stick;
	}

	@Test
	void componentsPickTheFile() throws CommandSyntaxException {
		Moves moves = load("a_stick", """
			{"items": ["minecraft:stick"], "attacks": ["test:slash"]}""", "b_model", """
			{"items": [{"item": "minecraft:stick", "components": {"minecraft:custom_model_data": 7}}], "attacks": ["test:slash"]}""", "c_data", """
			{"items": [{"item": "minecraft:stick", "components": {"custom_data": {"pack": {"id": "moon", "tier": 3, "parts": [2]}}}}], "attacks": ["test:slash"]}""", "d_low", """
			{"items": [{"item": "minecraft:stick", "components": {"minecraft:custom_model_data": 9}}], "priority": -1, "attacks": ["test:slash"]}""");
		moves.checkTies();
		assertEquals(List.of(), errors);
		assertEquals(List.of(), moves.ties());
		assertEquals(id("b_model"), moves.weapon(stick(7, null), ItemStack.EMPTY).id());
		assertEquals(id("a_stick"), moves.weapon(stick(0, null), ItemStack.EMPTY).id());
		assertEquals(id("a_stick"), moves.weapon(stick(9, null), ItemStack.EMPTY).id());
		assertEquals(id("c_data"), moves.weapon(stick(0, "{pack: {id: moon, tier: 3, parts: [I; 1, 2], uses: 40}, other: 1b}"), ItemStack.EMPTY).id());
		assertEquals(id("a_stick"), moves.weapon(stick(0, "{pack: {id: moon, tier: 4, parts: [I; 1, 2]}}"), ItemStack.EMPTY).id());
		assertEquals(id("b_model"), moves.weapon(stick(7, null), ItemStack.EMPTY).id());
	}

	@Test
	void whatTheEditorWritesMatchesTheStack() throws CommandSyntaxException {
		ItemStack stick = stick(0, "{pos: [I; 1, 300], mixed: [1.0d, 0.5d], offset: -0.5d, thin: -0.1f, big: 9007199254740993L, tags: [{a: 1}, {a: 300}], none: []}");
		Moves moves = load("moon", "{\"items\": [" + WeaponDraft.entry(stick) + "], \"attacks\": [\"test:slash\"]}");
		assertEquals(List.of(), errors);
		assertEquals(id("moon"), moves.weapon(stick, ItemStack.EMPTY).id());
		for (String other : List.of("pos: [I; 1, 301]", "offset: 0.5d", "offset: 0", "big: 9007199254740992L", "tags: [{a: 1}]", "none: [1]")) {
			ItemStack changed = stick.copy();
			CompoundTag data = changed.get(DataComponents.CUSTOM_DATA).copyTag().merge(TagParser.parseTag("{" + other + "}"));
			changed.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
			assertNull(moves.weapon(changed, ItemStack.EMPTY), other);
		}
	}

	@Test
	void moreComponentsGoFirst() throws CommandSyntaxException {
		Moves moves = load("a", """
			{"items": [{"item": "minecraft:stick", "components": {"minecraft:custom_model_data": 7}}], "attacks": ["test:slash"]}""", "b", """
			{"items": [{"item": "minecraft:stick", "components": {"minecraft:custom_model_data": 7, "minecraft:custom_data": {"id": "moon"}, "!minecraft:food": {}}}], "attacks": ["test:slash"]}""");
		assertEquals(List.of(), errors);
		assertEquals(id("b"), moves.weapon(stick(7, "{id: moon}"), ItemStack.EMPTY).id());
		assertEquals(id("a"), moves.weapon(stick(7, null), ItemStack.EMPTY).id());
	}

	@Test
	void componentsInTheOffHand() throws CommandSyntaxException {
		Moves moves = load("single", """
			{"items": ["minecraft:iron_sword"], "attacks": ["test:slash"]}""", "torch", """
			{"parent": "test:single", "offhand": [{"item": "#minecraft:planks", "components": {"minecraft:custom_model_data": 7}}, {"item": "minecraft:stick", "components": {"minecraft:custom_model_data": 7}}]}""", "heavy", """
			{"items": [{"item": "minecraft:stick", "components": {"minecraft:custom_model_data": 8}}], "two_handed": true, "attacks": ["test:slash"]}""", "any", """
			{"parent": "test:single", "offhand": ["minecraft:stick"]}""");
		assertEquals(List.of(), errors);
		ItemStack sword = new ItemStack(Items.IRON_SWORD);
		assertEquals(id("torch"), moves.weapon(sword, stick(7, null)).id());
		assertEquals(id("any"), moves.weapon(sword, stick(0, null)).id());
		assertEquals(id("single"), moves.weapon(sword, stick(8, null)).id());
	}

	@Test
	void sameComponentsTie() {
		String seven = """
			{"items": [{"item": "minecraft:stick", "components": {"minecraft:custom_model_data": 7}}], "attacks": ["test:slash"]}""";
		Moves moves = load("a", seven, "b", seven, "c", seven.replace("7", "8"));
		moves.checkTies();
		assertEquals(List.of("b ties with test:weapons/a for minecraft:stick at priority 0"), moves.ties().stream().map(e -> e.file().getPath().substring(Moves.WEAPONS.length()) + " " + e.message()).toList());
	}

	@Test
	void badComponentsAreErrors() {
		Moves moves = load("empty", """
			{"items": [{"item": "minecraft:stick", "components": {}}], "attacks": ["test:slash"]}""", "key", """
			{"items": ["minecraft:stick", {"item": "minecraft:stick", "component": {"minecraft:custom_model_data": 7}}], "attacks": ["test:slash"]}""", "unknown", """
			{"items": [{"item": "minecraft:stick", "components": {"minecraft:nope": 7}}], "attacks": ["test:slash"]}""", "missing", """
			{"items": [{"item": "othermod:katana", "components": {"othermod:blade": 7}}], "attacks": ["test:slash"]}""");
		assertEquals(List.of("empty items[0].components", "key items[1].component", "key items[1].components", "unknown items[0].components"),
			errors.stream().map(e -> e.file().getPath().substring(Moves.WEAPONS.length()) + " " + e.path()).sorted().toList());
		moves.checkTies();
		assertEquals(List.of("unknown item 'othermod:katana'"), moves.ties().stream().map(LoadError::message).toList());
	}
}
