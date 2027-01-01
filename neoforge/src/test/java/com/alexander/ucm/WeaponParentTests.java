package com.alexander.ucm;

import com.alexander.ucm.move.GunLooks;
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
		for (int i = 0; i < weapons.length; i += 2) files.put(id("weapons/" + weapons[i]), JsonParser.parseString(weapons[i + 1]));
		return Moves.load(files, id -> id.getPath().equals("gone") ? "unknown effect" : null, id -> id.getPath().equals("gone") ? "unknown animation" : null, JsonOps.INSTANCE, errors);
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("test", path);
	}

	@Test
	void dragIsReadAndItsMistakesNamed() {
		Moves moves = load("great", """
			{"items": ["minecraft:iron_sword"], "drag": {"when": "always", "effect": "test:sparks", "side": 0.2}}""", "child", """
			{"items": ["minecraft:stick"], "parent": "test:great"}""");
		assertEquals(List.of(), errors);
		Weapon.Drag drag = new Weapon.Drag(Weapon.Drag.When.ALWAYS, id("sparks"), null, 0.1F, 0.2F);
		assertEquals(drag, moves.weapon(new ItemStack(Items.IRON_SWORD), ItemStack.EMPTY).drag());
		assertEquals(drag, moves.weapon(new ItemStack(Items.STICK), ItemStack.EMPTY).drag());

		assertEquals(List.of(), load("bad", """
			{"items": ["minecraft:iron_sword"], "drag": {"when": "never", "every": 0, "sied": 1}}""", "lost", """
			{"items": ["minecraft:stick"], "drag": {"touch": "test:gone"}}""").weapons());
		assertEquals(List.of("drag.every", "drag.sied", "drag.touch", "drag.when"), errors.stream().map(LoadError::path).sorted().toList());
	}

	@Test
	void gunLooksAreReadAndTheirMistakesNamed() {
		GunLooks gun = load("gun", """
			{"items": ["minecraft:stick"], "gun": {"draw": "test:spin", "fire": {"animation": "test:kick", "body": "test:recoil", "speed": 2}}}""")
			.weapon(new ItemStack(Items.STICK), ItemStack.EMPTY).gun();
		assertEquals(List.of(), errors);
		assertEquals(new GunLooks.Look(id("spin"), null, 1), gun.look(GunLooks.Moment.DRAW));
		assertEquals(new GunLooks.Look(id("kick"), id("recoil"), 2), gun.look(GunLooks.Moment.LAST_SHOT));
		assertNull(gun.look(GunLooks.Moment.RELOAD_EMPTY));

		gun = load("part", """
			{"items": ["minecraft:stick"], "gun": {"reload": {"animation": "test:spin", "body": "test:recoil"}, "reload_empty": "test:kick",
				"fire": {"animation": "test:spin", "speed": 2}, "last_shot": {"body": "test:recoil"}}}""")
			.weapon(new ItemStack(Items.STICK), ItemStack.EMPTY).gun();
		assertEquals(new GunLooks.Look(id("kick"), id("recoil"), 1), gun.look(GunLooks.Moment.RELOAD_EMPTY));
		assertEquals(new GunLooks.Look(id("spin"), id("recoil"), 2), gun.look(GunLooks.Moment.LAST_SHOT));

		assertEquals(List.of(), load("bad", """
			{"items": ["minecraft:stick"], "gun": {"drawn": "test:a", "idle": {"body": "test:a"}, "reload": {"animation": "test:a", "speed": 2}, "walk": {"speed": 2}}}""",
			"lost", """
			{"items": ["minecraft:stick"], "gun": {"draw": "test:gone"}}""").weapons());
		assertEquals(List.of("gun.draw", "gun.drawn", "gun.idle.body", "gun.reload.speed", "gun.walk"), errors.stream().map(LoadError::path).sorted().toList());
	}

	@Test
	void childTakesWhatItLeavesOut() {
		Moves moves = load("sword", """
			{"items": ["minecraft:iron_sword"], "priority": 3, "reach": 5, "offhand": ["minecraft:shield"]}""", "katana", """
			{"items": ["minecraft:diamond_sword"], "parent": "test:sword"}""", "heavy", """
			{"items": ["minecraft:stick"], "two_handed": true, "reach": 4}""", "claymore", """
			{"items": ["minecraft:golden_sword"], "parent": "test:heavy", "reach": 6}""");
		assertEquals(List.of(), errors);
		Weapon katana = moves.weapon(new ItemStack(Items.DIAMOND_SWORD), new ItemStack(Items.SHIELD));
		assertEquals(id("katana"), katana.id());
		assertEquals(5F, katana.reach());
		assertEquals(4, katana.priority());
		assertNull(moves.weapon(new ItemStack(Items.DIAMOND_SWORD), ItemStack.EMPTY));
		Weapon claymore = moves.weapon(new ItemStack(Items.GOLDEN_SWORD), ItemStack.EMPTY);
		assertEquals(true, claymore.twoHanded());
		assertEquals(6F, claymore.reach());
		assertEquals(katana, WeaponParser.parse(id("weapons/katana"), moves.files().get(id("weapons/katana")), moves.files(), JsonOps.INSTANCE, errors));
	}

	@Test
	void brokenParentsAreErrors() {
		load("a", """
			{"items": ["minecraft:stick"], "parent": "test:b"}""", "b", """
			{"items": ["minecraft:stick"], "parent": "test:a"}""", "c", """
			{"items": ["minecraft:stick"], "parent": "test:nope"}""", "d", """
			{"items": ["minecraft:stick"], "parent": "test:c"}""");
		assertEquals(List.of("a parent loops back to this weapon", "b parent loops back to this weapon", "c parent unknown weapon 'test:nope'",
			"d parent test:c failed to load"),
			errors.stream().map(e -> e.file().getPath().substring(Moves.WEAPONS.length()) + " " + e.path() + " " + e.message()).sorted().toList());
	}

	@Test
	void attackListsAreUnknownKeys() {
		Moves moves = load("held", """
			{"items": ["minecraft:bone"], "two_handed": true, "priority": 2, "reach": 5}""", "listed", """
			{"items": ["minecraft:apple"], "attacks": ["test:slash"]}""");
		assertEquals(List.of("listed attacks unknown key 'attacks'"),
			errors.stream().map(e -> e.file().getPath().substring(Moves.WEAPONS.length()) + " " + e.path() + " " + e.message()).toList());
		Weapon held = moves.weapon(new ItemStack(Items.BONE), ItemStack.EMPTY);
		assertEquals(true, held.twoHanded());
		assertEquals(2, held.priority());
		assertEquals(5F, held.reach());
		assertNull(moves.weapon(new ItemStack(Items.APPLE), ItemStack.EMPTY));
	}

	@Test
	void offhandPicksTheFile() {
		Moves moves = load("a_sword", """
			{"items": ["minecraft:iron_sword"]}""", "dual", """
			{"parent": "test:a_sword", "offhand": ["minecraft:iron_sword"], "priority": 0}""", "shielded", """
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
			{"items": ["minecraft:stick"], "two_handed": true, "offhand": ["minecraft:stick"]}""", "empty", """
			{"items": ["minecraft:stick"], "offhand": []}""", "heavy", """
			{"items": ["minecraft:stick"], "two_handed": true}""", "inherited", """
			{"parent": "test:heavy", "offhand": ["minecraft:stick"]}""");
		assertEquals(List.of("both two_handed", "empty offhand", "inherited two_handed"),
			errors.stream().map(e -> e.file().getPath().substring(Moves.WEAPONS.length()) + " " + e.path()).sorted().toList());
	}

	@Test
	void unknownItemOnlyWarns() {
		Moves moves = load("sword", """
			{"items": ["othermod:katana", "minecraft:iron_sword"]}""");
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
			{"items": ["minecraft:stick"]}""", "b_model", """
			{"items": [{"item": "minecraft:stick", "components": {"minecraft:custom_model_data": 7}}]}""", "c_data", """
			{"items": [{"item": "minecraft:stick", "components": {"custom_data": {"pack": {"id": "moon", "tier": 3, "parts": [2]}}}}]}""", "d_low", """
			{"items": [{"item": "minecraft:stick", "components": {"minecraft:custom_model_data": 9}}], "priority": -1}""");
		moves.checkTies();
		assertEquals(List.of(), errors);
		assertEquals(List.of(), moves.ties());
		assertEquals(id("b_model"), moves.weapon(stick(7, null), ItemStack.EMPTY).id());
		assertEquals(id("a_stick"), moves.weapon(stick(0, null), ItemStack.EMPTY).id());
		assertEquals(id("a_stick"), moves.weapon(stick(9, null), ItemStack.EMPTY).id());
		// commands and mods write NBT ints, the file only has plain numbers
		assertEquals(id("c_data"), moves.weapon(stick(0, "{pack: {id: moon, tier: 3, parts: [I; 1, 2], uses: 40}, other: 1b}"), ItemStack.EMPTY).id());
		assertEquals(id("a_stick"), moves.weapon(stick(0, "{pack: {id: moon, tier: 4, parts: [I; 1, 2]}}"), ItemStack.EMPTY).id());
		assertEquals(id("b_model"), moves.weapon(stick(7, null), ItemStack.EMPTY).id());
	}

	@Test
	void whatTheEditorWritesMatchesTheStack() throws CommandSyntaxException {
		ItemStack stick = stick(0,
			"{pos: [I; 1, 300], mixed: [1.0d, 0.5d], offset: -0.5d, thin: -0.1f, big: 9007199254740993L, tags: [{a: 1}, {a: 300}], none: []}");
		Moves moves = load("moon", """
			{"items": [{"item": "minecraft:stick", "components": {"minecraft:custom_data": {"pos": [1, 300], "mixed": [1.0, 0.5], "offset": -0.5,
				"thin": -0.1, "big": 9007199254740993, "tags": [{"a": 1}, {"a": 300}], "none": []}}}]}""");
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
			{"items": [{"item": "minecraft:stick", "components": {"minecraft:custom_model_data": 7}}]}""", "b", """
			{"items": [{"item": "minecraft:stick", "components": {"minecraft:custom_model_data": 7, "minecraft:custom_data": {"id": "moon"},
				"!minecraft:food": {}}}]}""");
		assertEquals(List.of(), errors);
		assertEquals(id("b"), moves.weapon(stick(7, "{id: moon}"), ItemStack.EMPTY).id());
		assertEquals(id("a"), moves.weapon(stick(7, null), ItemStack.EMPTY).id());
	}

	@Test
	void componentsInTheOffHand() throws CommandSyntaxException {
		Moves moves = load("single", """
			{"items": ["minecraft:iron_sword"]}""", "torch", """
			{"parent": "test:single", "offhand": [{"item": "#minecraft:planks", "components": {"minecraft:custom_model_data": 7}},
				{"item": "minecraft:stick", "components": {"minecraft:custom_model_data": 7}}]}""", "heavy", """
			{"items": [{"item": "minecraft:stick", "components": {"minecraft:custom_model_data": 8}}], "two_handed": true}""", "any", """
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
			{"items": [{"item": "minecraft:stick", "components": {"minecraft:custom_model_data": 7}}]}""";
		Moves moves = load("a", seven, "b", seven, "c", seven.replace("7", "8"));
		moves.checkTies();
		assertEquals(List.of("b ties with test:weapons/a for minecraft:stick at priority 0"),
			moves.ties().stream().map(e -> e.file().getPath().substring(Moves.WEAPONS.length()) + " " + e.message()).toList());
	}

	@Test
	void badComponentsAreErrors() {
		Moves moves = load("empty", """
			{"items": [{"item": "minecraft:stick", "components": {}}]}""", "key", """
			{"items": ["minecraft:stick", {"item": "minecraft:stick", "component": {"minecraft:custom_model_data": 7}}]}""", "unknown", """
			{"items": [{"item": "minecraft:stick", "components": {"minecraft:nope": 7}}]}""", "missing", """
			{"items": [{"item": "othermod:katana", "components": {"othermod:blade": 7}}]}""");
		assertEquals(List.of("empty items[0].components", "key items[1].component", "key items[1].components", "unknown items[0].components"),
			errors.stream().map(e -> e.file().getPath().substring(Moves.WEAPONS.length()) + " " + e.path()).sorted().toList());
		moves.checkTies();
		assertEquals(List.of("unknown item 'othermod:katana'"), moves.ties().stream().map(LoadError::message).toList());
	}
}
