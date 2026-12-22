package com.alexander.ucm;

import com.alexander.ucm.editor.anim.Attack;
import com.alexander.ucm.move.Blade;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BladeTests {
	private static final Vec3 EYE = new Vec3(0, 1.6, 0);
	private static final List<Blade> SLASH = List.of(flat(-70), flat(70));

	private static Blade flat(double degrees) {
		Vec3 out = new Vec3(Math.sin(Math.toRadians(degrees)), 0, Math.cos(Math.toRadians(degrees)));
		return new Blade(out.scale(0.7).add(0, -0.3, 0), out.scale(1.6).add(0, -0.3, 0));
	}

	private static AABB mob(double x, double z) {
		return new AABB(x - 0.3, 0, z - 0.3, x + 0.3, 1.8, z + 0.3);
	}

	private static List<AABB> struck(List<Blade> swing, float pitch, float yaw, AABB... mobs) {
		return Hits.struck(EYE, pitch, yaw, swing, 3, List.of(mobs), Function.identity());
	}

	@Test
	void reachesOnPastTheTip() {
		assertEquals(3, flat(30).reaching(3).tip().length(), 1e-6);
		assertEquals(1.2, flat(30).reaching(1.2).tip().length(), 1e-6);
		assertEquals(0, flat(30).reaching(0.5).tip().distanceTo(flat(30).hand()), 1e-6);
	}

	@Test
	void slashHitsWhatItPasses() {
		AABB front = mob(0, 2.5), behind = mob(0, -1), far = mob(0, 3.6), close = mob(0, 0.6);
		assertEquals(List.of(close, front), struck(SLASH, 0, 0, behind, far, front, close));
		assertEquals(List.of(), struck(List.of(flat(-70)), 0, 0, front));
	}

	@Test
	void targetsComeInSwingOrder() {
		AABB right = mob(-1.8, 1.2), middle = mob(0, 2), left = mob(1.8, 1.2);
		assertEquals(List.of(right, middle, left), struck(SLASH, 0, 0, left, middle, right));
	}

	@Test
	void swingFollowsTheLook() {
		AABB west = mob(-2, 0), south = mob(0, 2), low = new AABB(-0.2, 0, 1.2, 0.2, 0.4, 1.6);
		assertEquals(List.of(west), struck(SLASH, 0, 90, west, south));
		assertEquals(List.of(), struck(SLASH, 0, 0, low));
		assertEquals(List.of(low), struck(SLASH, 35, 0, low));
	}

	private static List<String> errors(String phases) {
		Map<ResourceLocation, JsonElement> files = Map.of(ResourceLocation.parse("test:moves/cut"), JsonParser.parseString("{\"phases\": [" + phases + "]}"));
		List<LoadError> errors = new ArrayList<>();
		Moves.load(files, id -> true, id -> Map.of(), JsonOps.INSTANCE, errors);
		return errors.stream().map(LoadError::path).sorted().toList();
	}

	@Test
	void bladeNeedsAnAnimationAndNothingElse() {
		String windup = "{\"name\": \"windup\", \"duration\": 2, \"animation\": \"test:cut\"}, ";
		assertEquals(List.of(), errors(windup + "{\"name\": \"swing\", \"duration\": 2, \"hit\": {\"shape\": \"blade\"}}"));
		assertEquals(List.of("phases[0].hit.shape"), errors("{\"name\": \"swing\", \"duration\": 2, \"hit\": {\"shape\": \"blade\"}}"));
		assertEquals(List.of("phases[1].hit.shape"), errors(windup + "{\"name\": \"swing\", \"duration\": 2, \"first_person\": \"test:hand\", \"hit\": {\"shape\": \"blade\"}}"));
		assertEquals(List.of("phases[1].hit.angle", "phases[1].hit.keyframes", "phases[1].hit.offset", "phases[1].hit.size", "phases[1].hit.yaw"), errors(windup
			+ "{\"name\": \"swing\", \"duration\": 2, \"hit\": {\"shape\": \"blade\", \"angle\": 90, \"size\": [1, 1, 1], \"offset\": [0, 0, 0], \"yaw\": 5, \"keyframes\": {\"0\": {\"yaw\": 5}}}}"));
	}

	@Test
	void editorSwitchesToBladeAndBack() {
		Attack attack = new Attack(ResourceLocation.parse("test:moves/cut"), JsonParser.parseString("""
			{"phases": [{"name": "swing", "duration": 4, "animation": "test:cut", "hit": {"shape": "arc", "range": 4, "angle": 90, "yaw": 10, "keyframes": {"0": {"yaw": -40}, "1": {"yaw": 40}}}}]}""").getAsJsonObject());
		attack.shape(0, 0, Move.Shape.BLADE);
		assertEquals(JsonParser.parseString("{\"shape\": \"blade\"}"), attack.json().getAsJsonArray("phases").get(0).getAsJsonObject().get("hit"));
		assertEquals(0.5F, attack.hit(0, 0).cleave());
		attack.undo();
		assertFalse(attack.dirty());
		attack.redo();
		attack.shape(0, 0, Move.Shape.BOX);
		assertEquals(3, attack.hit(0, 0).area().size().z);
		attack.shape(0, 0, Move.Shape.BLADE);
		attack.shape(0, 0, Move.Shape.ARC);
		assertEquals(3, attack.hit(0, 0).area().range());
		assertTrue(attack.dirty());
	}
}
