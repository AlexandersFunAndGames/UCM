package com.alexander.ucm;

import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.Weapon;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WeaponParentTests {
	private final List<LoadError> errors = new ArrayList<>();

	private Moves load(String... weapons) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		for (String name : List.of("slash", "jab")) files.put(id("moves/" + name), JsonParser.parseString("{\"phases\": [{\"name\": \"a\", \"duration\": 4}]}"));
		for (int i = 0; i < weapons.length; i += 2) files.put(id("weapons/" + weapons[i]), JsonParser.parseString(weapons[i + 1]));
		return Moves.load(files, id -> true, id -> Map.of(), errors);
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
		Weapon katana = moves.find(new ItemStack(Items.DIAMOND_SWORD), ItemStack.EMPTY);
		assertEquals(List.of(moves.move(id("slash"))), katana.attacks());
		assertEquals(List.of(moves.move(id("slash"))), katana.sprint());
		assertEquals(List.of(), katana.air());
		assertEquals(Map.of(1, moves.move(id("slash")), 2, moves.move(id("jab"))), katana.keys());
		assertEquals(4, katana.priority());
		assertEquals(katana, Moves.parseWeapon(id("weapons/katana"), moves.files().get(id("weapons/katana")), moves.moves(), moves.files(), errors));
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
		assertEquals(id("dual"), moves.find(sword, sword.copy()).id());
		assertEquals(id("shielded"), moves.find(sword, new ItemStack(Items.SHIELD)).id());
		assertEquals(id("a_sword"), moves.find(sword, ItemStack.EMPTY).id());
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
		assertEquals(id("sword"), moves.find(new ItemStack(Items.IRON_SWORD), ItemStack.EMPTY).id());
		assertEquals(List.of("unknown item 'othermod:katana'"), moves.ties().stream().map(LoadError::message).toList());
	}
}
