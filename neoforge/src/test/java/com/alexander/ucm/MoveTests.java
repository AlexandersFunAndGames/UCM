package com.alexander.ucm;

import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.attack.Attacks;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class MoveTests {
	@Test
	void axeSpeedIsTwentyTicks() {
		assertEquals(20, Move.swingTicks(1.0));
		assertEquals(12.5, Move.swingTicks(1.6), 1e-9);
	}

	@Test
	void zeroSpeedIsCapped() {
		assertEquals(1200, Move.swingTicks(0));
	}

	@Test
	void hitsPickAHand() {
		String blade = "{\"from\": 0, \"to\": 1, \"shape\": \"blade\"";
		List<LoadError> errors = new ArrayList<>();
		assertEquals(InteractionHand.OFF_HAND, HitboxTests.row(blade + ", \"hand\": \"off\"}", errors).hit().hand());
		assertEquals(InteractionHand.MAIN_HAND, HitboxTests.row(blade + "}", errors).hit().hand());
		assertEquals(List.of(), errors);
		HitboxTests.row("{\"from\": 0, \"shape\": \"thrown\", \"range\": 5, \"hand\": \"off\"}", errors);
		HitboxTests.row("{\"from\": 0, \"to\": 1, \"shape\": \"sphere\", \"range\": 2, \"hand\": \"off\"}", errors);
		assertEquals(List.of("hit.hand", "hit.hand"), errors.stream().map(LoadError::path).toList());
	}

	@Test
	void namesAreKeysTextOrComponents() {
		assertEquals(Component.translatable("move.test.slam"), named("\"move.test.slam\"").name());
		assertEquals("Big Slam", named("\"Big Slam\"").name().getString());
		assertEquals(Component.literal("Slam").withStyle(ChatFormatting.RED), named("{\"text\": \"Slam\", \"color\": \"red\"}").name());
		assertNull(named("5"));
		assertNull(named("\" \""));
	}

	private static Attack named(String name) {
		JsonElement json = JsonParser.parseString("{\"input\": \"click\", \"name\": " + name + ", \"start\": []}");
		ResourceLocation id = ResourceLocation.parse("test:slam");
		return Scripts.load(Map.of(id.withPrefix(Attacks.ATTACKS), json), Side.SERVER, null).attacks().attack(id);
	}
}
