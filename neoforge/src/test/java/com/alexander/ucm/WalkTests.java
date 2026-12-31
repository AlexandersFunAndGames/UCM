package com.alexander.ucm;

import com.alexander.ucm.anim.HitboxRow;
import com.alexander.ucm.editor.anim.Dummy;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.editor.anim.Rows.Kind;
import com.alexander.ucm.editor.anim.Rows.Spot;
import com.alexander.ucm.editor.anim.Target;
import com.alexander.ucm.editor.anim.Walk;
import com.alexander.ucm.move.Blade;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WalkTests {
	private static final EntityDimensions SIZE = EntityDimensions.scalable(0.6F, 1.8F).withEyeHeight(1.62F);
	private static final String LUNGE = "{\"from\": 0.2, \"to\": 0.5, \"keyframes\": {\"0.5\": [2, 0, 0]}}";

	private static Rows open(String json) {
		return new Rows(ResourceLocation.parse("ucmtest:animations/slam"), "animation.slam", JsonParser.parseString(json).getAsJsonObject(), 1);
	}

	private static void assertAt(double forward, double up, Walk walk, float time) {
		Vec3 at = walk.at(time);
		assertTrue(at.distanceTo(new Vec3(forward, up, 0)) < 0.01, "at " + at + " after " + time);
	}

	@Test
	void keyframesCarryIt() {
		Rows rows = open("{\"movement\": [" + LUNGE + "]}");
		assertAt(0, 0, rows.walk(), 0);
		assertAt(0, 0, rows.walk(), 0.2F);
		assertAt(1, 0, rows.walk(), 0.35F);
		assertAt(2, 0, rows.walk(), 0.5F);
		assertAt(2, 0, rows.walk(), 1);
		assertEquals(21, rows.walk().spots().size());
	}

	@Test
	void aPushUpComesBackDown() {
		Walk walk = open("{\"movement\": {\"from\": 0.1, \"to\": 0.2, \"impulse\": [0, 0.4984, 0]}}").walk();
		assertAt(0, 0, walk, 0.1F);
		assertEquals(1.25, walk.spots().stream().mapToDouble(Vec3::y).max().orElseThrow(), 0.01);
		assertAt(0, 0, walk, 1);
	}

	@Test
	void rowsAddUp() {
		String second = "{\"from\": 0.6, \"to\": 0.8, \"keyframes\": {\"0.8\": [1, 0, 0]}}";
		assertAt(3, 0, open("{\"movement\": [" + LUNGE + ", " + second + "]}").walk(), 1);
		Rows rows = open("{\"movement\": [" + LUNGE.replace("from", "form") + ", " + second + "]}");
		assertAt(0, 0, rows.walk(), 0.6F);
		assertAt(1, 0, rows.walk(), 1);
		assertNull(rows.movement(new Spot(Kind.MOVEMENT, "0")));
		// the second row starts between two ticks, its keyframes count from where the mob is then
		rows = open("{\"movement\": [" + LUNGE + ", " + second.replace("0.6", "0.625") + "]}");
		assertAt(3, 0, rows.walk(), 0.8F);
		assertTrue(rows.walk().starts().get(rows.movement(new Spot(Kind.MOVEMENT, "1"))).distanceTo(new Vec3(2, 0, 0)) < 0.01);
	}

	@Test
	void keyframesFallAlong() {
		for (double up : new double[]{0, 0.5}) {
			Rows rows = open("{\"movement\": [{\"from\": 0.1, \"to\": 0.2, \"impulse\": [0, 0.65, 0]}, "
				+ "{\"from\": 0.5, \"to\": 0.8, \"keyframes\": {\"0.8\": [2, "
				+ up + ", 0]}}]}");
			Walk walk = rows.walk();
			assertTrue(walk.origin(rows.movement(new Spot(Kind.MOVEMENT, "1")), 0.8F).add(2, up, 0).distanceTo(walk.at(0.8F)) < 0.01, "up " + up);
		}
	}

	private static void assertLands(String json, Vec3 to) {
		Rows rows = open(json);
		Spot push = new Spot(Kind.MOVEMENT, "0");
		rows.set(push, "impulse", Rows.vector(rows.pushTo(push, to, rows.walk())));
		Vec3 at = rows.walk().landing(rows.movement(push));
		assertTrue(at.distanceTo(to) < 0.1, "at " + at + " and not " + to);
	}

	@Test
	void aPushLandsWhereItShould() {
		String push = "{\"from\": 0.1, \"to\": 0.2, \"impulse\": [%s]%s}";
		for (String more : List.of("", ", \"reset\": true")) {
			assertLands("{\"movement\": " + push.formatted("1, 0, 0", more) + "}", new Vec3(3, 0, -1));
			assertLands("{\"movement\": " + push.formatted("0.3, 0.42, 0", more) + "}", new Vec3(5, 0, 2));
			String next = ", {\"from\": 0.4, \"to\": 0.6, \"keyframes\": {\"0.6\": [1, 0, 0]}}]}";
			assertLands("{\"movement\": [" + push.formatted("0.3, 0.5, 0", more) + next, new Vec3(2, 2, 0.5));
			assertLands("{\"movement\": [" + push.formatted("0.3, 0.5, 0", more) + next, new Vec3(2, 0, 0.5));
		}
		Rows rows = open("{\"movement\": " + push.formatted("0.3, 0.42, 0", "") + "}");
		Vec3 lands = rows.walk().landing(rows.movement(new Spot(Kind.MOVEMENT, "0")));
		assertTrue(rows.pushTo(new Spot(Kind.MOVEMENT, "0"), lands.add(0, 2, 0), rows.walk()).distanceTo(new Vec3(0.3, 0.42, 0)) < 0.0001);
	}

	@Test
	void staysWithoutMovement() {
		for (Vec3 spot
			: open("{\"hitboxes\": {\"from\": 0.2, \"to\": 0.4, \"shape\": \"sphere\", \"range\": 3}}").walk().spots()) assertEquals(Vec3.ZERO, spot);
	}

	@Test
	void readAgainAfterAnEdit() {
		Rows rows = open("""
			{"hitboxes": [{"from": 0.2, "to": 0.4, "shape": "arc"}, {"from": 0.2, "to": 0.4, "shape": "sphere", "range": 3}]}""");
		Spot broken = new Spot(Kind.HITBOXES, "0");
		assertNull(rows.hitbox(broken));
		assertEquals(1, rows.hitboxes().size());
		assertSame(rows.hitboxes(), rows.hitboxes());
		assertSame(rows.walk(), rows.walk());
		rows.set(broken, "range", new JsonPrimitive(3));
		assertNotNull(rows.hitbox(broken));
		rows.undo();
		assertNull(rows.hitbox(broken));
		Walk before = rows.walk();
		rows.length(2);
		assertNotSame(before, rows.walk());
		assertEquals(41, rows.walk().spots().size());
	}

	private static float touched(String json, EntityDimensions them, double away) {
		Walk walk = open(json).walk();
		HitboxRow row = open(json).hitbox(new Spot(Kind.HITBOXES, "0"));
		AABB box = them.makeBoundingBox(0, 0, away);
		Dummy dummy = new Dummy(walk, SIZE);
		for (int tick = 0; tick < 40; tick++) {
			Walk.Span part = new Walk.Span(tick / 20F, (tick + 1) / 20F);
			float time = row.blade() ? dummy.cut(row, part, 3, slash(tick), box) : row.hit().thrown() == null ? dummy.inside(row, part, box) : thrown(row, box, tick);
			if (!Float.isNaN(time)) return time;
		}
		return Float.NaN;
	}

	private static float thrown(HitboxRow row, AABB box, int tick) {
		Target.Thrown path = new Target.Thrown(row.hit(), row.from() * 20, new Vec3(0, SIZE.eyeHeight(), 0), at -> new Vec3(0, SIZE.height() * 0.6, 0));
		return path.touched(box, tick, tick + 1, path.turns()) / 20;
	}

	private static float touched(String json, double away) {
		return touched(json, SIZE, away);
	}

	@Test
	void arcTouches() {
		String arc = "\"hitboxes\": [{\"from\": 0.3, \"to\": 0.5, \"shape\": \"arc\", \"range\": 3%s}]}";
		String still = arc.formatted("");
		assertEquals(0.3F, touched("{" + still, 2));
		assertEquals(Float.NaN, touched("{" + still, 6));
		assertEquals(0.3F, touched("{\"movement\": {\"from\": 0, \"to\": 0.2, \"keyframes\": {\"0.2\": [4, 0, 0]}}, " + still, 6));
		float swept = touched("{" + arc.formatted(", \"angle\": 10, \"keyframes\": {\"0.3\": {\"yaw\": -60}, \"0.5\": {\"yaw\": 60}}"), 2);
		assertEquals(0.4, swept, 0.05);
	}

	@Test
	void thrownTouches() {
		String thrown = "{\"hitboxes\": [{\"from\": 0.2, \"shape\": \"thrown\", \"range\": 8%s}]}";
		float hit = touched(thrown.formatted(""), 4);
		assertEquals(0.2 + 3.3 / 1.2 / 20, hit, 0.01);
		assertEquals(Float.NaN, touched(thrown.formatted(""), 12));
		EntityDimensions low = EntityDimensions.scalable(1.4F, 0.9F);
		assertTrue(touched(thrown.formatted(""), low, 2) > 0.2 + 8 / 1.2 / 20);
		assertEquals(Float.NaN, touched(thrown.formatted(", \"returns\": false"), low, 2));
	}

	// swings right to left in ticks 4 to 7, straight ahead at tick 6
	private static List<Blade> slash(int tick) {
		return tick < 4 || tick > 7 ? List.of() : List.of(flat(-60 + 30 * (tick - 4)), flat(-45 + 30 * (tick - 4)), flat(-30 + 30 * (tick - 4)));
	}

	private static Blade flat(double degrees) {
		Vec3 out = new Vec3(Math.sin(Math.toRadians(degrees)), 0, Math.cos(Math.toRadians(degrees)));
		return new Blade(out.scale(0.7).add(0, -0.3, 0), out.scale(1.6).add(0, -0.3, 0));
	}

	@Test
	void bladeTouches() {
		String blade = "{\"hitboxes\": [{\"from\": 0.2, \"to\": %s, \"shape\": \"blade\"%s}]}";
		float hit = touched(blade.formatted("0.4", ""), 2);
		assertEquals(0.3, hit, 0.01);
		assertEquals(Float.NaN, touched(blade.formatted("0.4", ""), 6));
		assertEquals(Float.NaN, touched(blade.formatted("0.4", ", \"part\": [0.8, 1]"), 2), "only the tip counts");
		assertEquals(Float.NaN, touched(blade.formatted("0.25", ""), 2), "over before it gets there");
	}

	private static final String SLAM = "{\"movement\": [{\"from\": %s, \"to\": 0.2, \"impulse\": [0, %s, 0], \"reset\": true}, "
		+ "{\"from\": 0.3, \"to\": 0.9, \"impulse\": [0, -1.8, 0], \"reset\": true}], \"skips\": {\"from\": 0.3, \"to\": 0.9, \"when\": \"land\"}}";

	@Test
	void landingSkipsAhead() {
		Walk walk = open(SLAM.formatted(0, 1)).walk();
		assertEquals(1, walk.skips().size());
		Walk.Span skip = walk.skips().getFirst();
		assertTrue(skip.from() > 0.3F && skip.from() < 0.55F, "lands at " + skip.from());
		assertEquals(0.9F, skip.to());
		assertTrue(walk.at(skip.from() - 0.05F).y > 0 && walk.at(skip.from()).y == 0);
		assertEquals(21, walk.spots().size());
		assertEquals(1 - 0.9F + skip.from(), walk.played(1), 0.001);
		assertEquals(0.9F, walk.reached(skip.from()), 0.001);
		assertEquals(skip.from(), walk.played(0.7F), 0.001);
		List<Walk.Span> parts = walk.between(skip.from() - 0.05F, skip.from() + 0.05F);
		assertEquals(2, parts.size());
		assertEquals(0.95F, parts.getLast().to(), 0.001);
	}

	@Test
	void nothingToLandFromOnTheGround() {
		assertTrue(open(SLAM.formatted(0, 0)).walk().skips().isEmpty());
	}

	@Test
	void walksOnFromAnother() {
		Rows rows = open("{\"movement\": [" + LUNGE + ", {\"from\": 0.9, \"to\": 1, \"impulse\": [0, 1, 0]}]}");
		Walk first = rows.walk();
		Walk next = rows.walk(first.at(1), first.speed(1), 1, true, Map.of());
		assertEquals(first.at(1), next.at(0));
		assertTrue(next.at(0.1F).y > first.at(1).y, "still going up, " + next.at(0.1F));
		assertEquals(4, next.at(1).x, 0.01);
	}

	@Test
	void fallsAtTheSameRateWhenPlayedFaster() {
		Rows rows = open("{\"movement\": {\"from\": 0, \"to\": 0.2, \"impulse\": [0, 0.4984, 0]}}");
		Walk normal = rows.walk(), fast = rows.walk(Vec3.ZERO, Walk.STANDING, 2, true, Map.of());
		for (int tick = 0; tick < 10; tick++) assertEquals(normal.spots().get(tick).y, fast.spots().get(tick).y, 1e-6, "tick " + tick);
		assertEquals(normal.at(0.25F).y, fast.at(0.5F).y, 1e-6);
	}

	@Test
	void aRowInsideTheSkipHasAPlace() {
		Rows rows = open("{\"movement\": [{\"from\": 0, \"to\": 0.2, \"impulse\": [0, 0.3, 0]}, {\"from\": 0.5, \"to\": 0.7, \"keyframes\": {\"0.7\": [1, 0, 0]}}], "
			+ "\"skips\": {\"from\": 0.3, \"to\": 0.9, \"when\": \"land\"}}");
		assertEquals(1, rows.walk().skips().size());
		assertEquals(Vec3.ZERO, rows.walk().origin(rows.movement(new Spot(Kind.MOVEMENT, "1")), 0.6F));
	}

	@Test
	void skipsAtItsMoment() {
		for (String when : List.of("\"hit\"", "\"wall\"", "\"release\"", "{}")) {
			Rows rows = open("{\"skips\": [{\"from\": 0.2, \"to\": 0.4, \"when\": \"land\"}, {\"from\": 0.3, \"to\": 0.9, \"when\": " + when + "}]}");
			assertEquals(List.of(), rows.walk().skips(), when + " without a moment");
			assertEquals(List.of(new Walk.Span(0.5F, 0.9F)), rows.walk(true, Map.of(1, 0.5F)).skips(), when);
			assertEquals(List.of(new Walk.Span(0.3F, 0.9F)), rows.walk(true, Map.of(1, 0.1F)).skips(), when + " before its row");
			assertEquals(List.of(), rows.walk(true, Map.of(1, 0.9F)).skips(), when + " after its row");
		}
	}

	@Test
	void playsOnWithoutTheSkip() {
		Rows rows = open("{\"movement\": {\"from\": 0, \"to\": 0.2, \"impulse\": [0, 0.3, 0]}, \"skips\": {\"from\": 0.3, \"to\": 0.9, \"when\": \"land\"}}");
		assertEquals(1, rows.walk().skips().size());
		assertEquals(List.of(), rows.walk(false, Map.of()).skips());
		assertEquals(0.8F, rows.walk(false, Map.of()).played(0.8F));
		assertEquals(1, rows.walk().skips().size());
	}
}
