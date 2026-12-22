package com.alexander.ucm;

import com.alexander.ucm.editor.anim.WeaponDraft;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.move.Weapon;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class WeaponDraftTests {
	private static final ResourceLocation SLASH = ResourceLocation.parse("test:slash"), JAB = ResourceLocation.parse("test:jab");
	private static final String JSON = """
		{"items": ["#minecraft:swords"], "attacks": ["test:slash"], "combo_reset": 15, "reach": 4}""";

	private static Move move(ResourceLocation id) {
		return Moves.parse(id.withPrefix(Moves.MOVES), JsonParser.parseString("{\"phases\": [{\"name\": \"a\", \"duration\": 4}]}"));
	}

	@Test
	void editsKeepTheRest() {
		Map<ResourceLocation, Move> moves = Map.of(SLASH, move(SLASH), JAB, move(JAB));
		WeaponDraft weapon = new WeaponDraft(ResourceLocation.parse("test:weapons/sword"), JsonParser.parseString(JSON).getAsJsonObject(), () -> moves);
		assertNull(weapon.add(Weapon.State.ATTACK, 1, JAB));
		assertNull(weapon.reorder(Weapon.State.ATTACK, 1, 0));
		assertNull(weapon.add(Weapon.State.SPRINT, 0, SLASH));
		assertNull(weapon.key(1, JAB));
		assertNull(weapon.items(List.of("minecraft:iron_sword", "#minecraft:axes")));
		assertNull(weapon.priority(2));
		assertNull(weapon.remove(Weapon.State.SPRINT, 0));
		assertEquals(JsonParser.parseString("""
			{"items": ["minecraft:iron_sword", "#minecraft:axes"], "attacks": ["test:jab", "test:slash"], "combo_reset": 15, "reach": 4, "keys": {"1": "test:jab"}, "priority": 2}"""), weapon.json());
		assertEquals(List.of(moves.get(JAB), moves.get(SLASH)), weapon.weapon().attacks());
		assertEquals(moves.get(JAB), weapon.weapon().keys().get(1));

		String before = weapon.json().toString();
		assertNotNull(weapon.add(Weapon.State.AIR, 0, ResourceLocation.parse("test:nothing")));
		assertEquals(before, weapon.json().toString());
		assertNull(weapon.remove(Weapon.State.ATTACK, 0));
		assertNotNull(weapon.remove(Weapon.State.ATTACK, 0));
		assertEquals(List.of(moves.get(SLASH)), weapon.weapon().attacks());
	}

	@Test
	void undoAfterAMoveIsGone() {
		Map<ResourceLocation, Move> moves = new HashMap<>(Map.of(SLASH, move(SLASH), JAB, move(JAB)));
		WeaponDraft weapon = new WeaponDraft(ResourceLocation.parse("test:weapons/sword"), JsonParser.parseString(JSON).getAsJsonObject(), () -> moves);
		assertNull(weapon.key(2, JAB));
		moves.remove(SLASH);
		weapon.undo();
		assertNull(weapon.weapon());
		assertNotNull(weapon.key(3, JAB));
	}
}
