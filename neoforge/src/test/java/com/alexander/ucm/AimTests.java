package com.alexander.ucm;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationMovement;
import com.alexander.ucm.anim.Easing;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AimTests {
	private static final AABB SELF = box(0, 0);

	private static AABB box(double x, double z) {
		return new AABB(x - 0.3, 0, z - 0.3, x + 0.3, 1.8, z + 0.3);
	}

	// goes this far forward, south at heading 0
	private static Move.Aimed aimed(double forward, AABB target) {
		List<Move.Spot> keys = List.of(new Move.Spot(1, new Vec3(forward, 0, 0), Easing.LINEAR));
		return new Move.Movement(Vec3.ZERO, keys, false, false, 1, true, new Move.Aim(5, 60, 0.5F, 1.5F)).aimed(SELF, target, 90);
	}

	@Test
	void reachableEndsAtTheGap() {
		Move.Aimed aimed = aimed(4, box(0, 3));
		assertEquals(0, aimed.heading(), 0.001);
		assertEquals(1.9, aimed.turned(new Vec3(4, 0, 0)).z, 0.001);
		assertEquals(-90, aimed(4, box(3, 0)).heading(), 0.001);
		// corner to corner is farther than side to side
		assertEquals((2.4 * Math.sqrt(2) - 0.5) / 4, aimed(4, box(3, 3)).scale(), 0.001);
	}

	@Test
	void tooFarIsCappedByStretch() {
		assertEquals(1.5, aimed(1, box(0, 3)).scale(), 0.001);
	}

	@Test
	void tooCloseShrinksToNothing() {
		assertEquals(0, aimed(2, box(0, 0.7)).scale(), 0.001);
		assertEquals(0, aimed(2, box(0, 0)).scale(), 0.001);
	}

	@Test
	void noTargetLeavesTheStepAlone() {
		assertEquals(new Move.Aimed(90, 1), aimed(2, null));
	}

	@Test
	void outOfRangeLeavesTheStepAlone() {
		assertEquals(new Move.Aimed(90, 1), aimed(2, box(0, 8)));
	}

	private static List<AnimationMovement> parse(String aim, List<LoadError> errors) {
		ResourceLocation id = ResourceLocation.parse("ucmtest:slam");
		Animation animation = new Animation(id, 1, Animation.Loop.ONCE, false, Map.of(), null, false, false, null, Map.of());
		String row = "{\"from\": 0.2, \"to\": 0.5, \"keyframes\": {\"0.5\": [2, 0, 0]}, \"aim\": " + aim + "}";
		return AnimationMovement.parse(animation, JsonParser.parseString(row), new Where(id, "movement"), new Parser(id, errors), errors);
	}

	@Test
	void badValuesAreReportedByKey() {
		List<LoadError> errors = new ArrayList<>();
		assertEquals(new Move.Aim(5, 60, 0.5F, 1.5F), parse("{}", errors).getFirst().movement().aim());
		assertTrue(errors.isEmpty(), errors.toString());
		assertTrue(parse("{\"range\": -1, \"angle\": 400, \"gap\": \"near\", \"stretch\": 99, \"reach\": 1}", errors).isEmpty());
		assertTrue(parse("true", errors).isEmpty());
		for (String key : List.of("aim.range", "aim.angle", "aim.gap", "aim.stretch", "aim.reach")) {
			assertTrue(errors.stream().anyMatch(error -> error.toString().contains(key)), key + " missing in " + errors);
		}
		assertEquals(6, errors.size(), errors.toString());
	}
}
