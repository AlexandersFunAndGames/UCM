package com.alexander.ucm;

import com.alexander.ucm.editor.anim.Attack;
import com.alexander.ucm.editor.anim.Flight;
import com.alexander.ucm.editor.anim.Target;
import com.alexander.ucm.move.Blade;
import com.alexander.ucm.move.Move;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TargetTests {
	private static final EntityDimensions SIZE = EntityDimensions.scalable(0.6F, 1.8F).withEyeHeight(1.62F);

	private static List<Blade> slash(Move.Hit hit, int phase, int tick) {
		return tick < 5 || tick > 8 ? List.of() : List.of(flat(-60 + 30 * (tick - 5)), flat(-45 + 30 * (tick - 5)), flat(-30 + 30 * (tick - 5)));
	}

	private static Blade flat(double degrees) {
		Vec3 out = new Vec3(Math.sin(Math.toRadians(degrees)), 0, Math.cos(Math.toRadians(degrees)));
		return new Blade(out.scale(0.7).add(0, -0.3, 0), out.scale(1.6).add(0, -0.3, 0));
	}

	private static Target target(double away, String second) {
		Move move = new Attack(ResourceLocation.parse("test:moves/cut"), JsonParser.parseString("""
			{"phases": [{"name": "windup", "duration": 5, "animation": "test:cut"}, {"name": "swing", "duration": 4, "hit": {"shape": "blade", "hitstun": 12}},
				{"name": "wait", "duration": 8}, {"name": "again", "duration": 4, "hit": {"shape": "sphere", "range": 6}%s}]}""".formatted(second)).getAsJsonObject()).move();
		return Target.of(Target.Run.whole(move, Flight.of(move, 1.6, 0), 1.6), SIZE, SIZE, away, TargetTests::slash, hit -> 3, Move.Hit::damage, null);
	}

	private static Target thrown(double away, String how) {
		Move move = new Attack(ResourceLocation.parse("test:moves/throw"), JsonParser.parseString("""
			{"phases": [{"name": "throw", "duration": 4, "hit": {"shape": "thrown", "range": 9, "speed": 1, "width": 0.8%s}}]}""".formatted(how)).getAsJsonObject()).move();
		Vec3 eyes = new Vec3(0, 1.62, 0);
		return Target.of(Target.Run.whole(move, Flight.of(move, 1.6, 0), 1.6), SIZE, SIZE, away, (hit, phase, tick) -> List.of(), hit -> 3, Move.Hit::damage, new Target.Thrown(move.phases().getFirst().hits().getFirst(), 0, eyes, tick -> eyes));
	}

	@Test
	void slashHitsOnceAndPushes() {
		Target close = target(1.9, "");
		assertEquals(1, close.taken().size());
		Target.Taken hit = close.taken().getFirst();
		assertTrue(hit.at() > 6 && hit.at() <= 7, "hit at " + hit.at());
		assertEquals(12, hit.hitstun());
		assertFalse(close.red(6));
		assertTrue(close.red(hit.at()) && !close.red(hit.at() + 10));
		assertEquals(2.5, close.spot(hit.at()).z, 1e-6);
		assertTrue(close.spot(16).z > 3, "pushed to " + close.spot(16));
		assertEquals(0, close.spot(20).y);
	}

	@Test
	void slashMissesFarAway() {
		assertEquals(List.of(), target(6, "").taken());
	}

	@Test
	void hitAgainHitsAgain() {
		assertEquals(2, target(1.9, ", \"hit_again\": true").taken().size());
		assertEquals(1, target(1.9, "").taken().size());
	}

	@Test
	void throwHitsAfterTheAttack() {
		Target far = thrown(6, ", \"knockback\": 0");
		assertEquals(1, far.taken().size());
		assertEquals(5.9, far.taken().getFirst().at(), 0.2);
		assertEquals(9, far.turns());
	}

	@Test
	void throwHitsAtTheEnd() {
		assertEquals(1, thrown(9.05, ", \"returns\": false").taken().size());
	}

	@Test
	void pierceOneTurnsAround() {
		assertEquals(5.9, thrown(6, ", \"pierce\": 1, \"knockback\": 0").turns(), 0.01);
		assertEquals(9, thrown(6, ", \"pierce\": 2, \"knockback\": 0").turns());
	}
}
