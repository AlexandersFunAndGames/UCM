package com.alexander.ucm;

import com.alexander.ucm.editor.anim.Dummy;
import com.alexander.ucm.editor.anim.Rows;
import com.alexander.ucm.editor.anim.Rows.Kind;
import com.alexander.ucm.editor.anim.Rows.Spot;
import com.alexander.ucm.editor.anim.Walk;
import com.alexander.ucm.move.Blade;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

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
		// a jump adds the push on top of gravity while standing
		assertEquals(1.25, walk.spots().stream().mapToDouble(Vec3::y).max().orElseThrow(), 0.01);
		assertAt(0, 0, walk, 1);
	}

	@Test
	void rowsAddUp() {
		String second = "{\"from\": 0.6, \"to\": 0.8, \"keyframes\": {\"0.8\": [1, 0, 0]}}";
		assertAt(3, 0, open("{\"movement\": [" + LUNGE + ", " + second + "]}").walk(), 1);
		// typo in the first row's "from"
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
			Rows rows = open("{\"movement\": [{\"from\": 0.1, \"to\": 0.2, \"impulse\": [0, 0.65, 0]}, {\"from\": 0.5, \"to\": 0.8, \"keyframes\": {\"0.8\": [2, " + up + ", 0]}}]}");
			Walk walk = rows.walk();
			assertTrue(walk.origin(rows.movement(new Spot(Kind.MOVEMENT, "1")), 0.8F).add(2, up, 0).distanceTo(walk.at(0.8F)) < 0.01, "up " + up);
		}
	}

	private static void assertLands(String json, Vec3 to) {
		Rows rows = open(json);
		Spot push = new Spot(Kind.MOVEMENT, "0");
		rows.set(push, "impulse", Rows.vector(rows.pushTo(push, to)));
		Vec3 at = rows.walk().landing(rows.movement(push));
		assertTrue(at.distanceTo(to) < 0.1, "at " + at + " and not " + to);
	}

	@Test
	void aPushLandsWhereItShould() {
		String push = "{\"from\": 0.1, \"to\": 0.2, \"impulse\": [%s]%s}";
		for (String more : List.of("", ", \"reset\": true")) {
			assertLands("{\"movement\": " + push.formatted("1, 0, 0", more) + "}", new Vec3(3, 0, -1));
			assertLands("{\"movement\": " + push.formatted("0.3, 0.42, 0", more) + "}", new Vec3(5, 0, 2));
			// the second row starts while the mob is still in the air
			String next = ", {\"from\": 0.4, \"to\": 0.6, \"keyframes\": {\"0.6\": [1, 0, 0]}}]}";
			assertLands("{\"movement\": [" + push.formatted("0.3, 0.5, 0", more) + next, new Vec3(2, 2, 0.5));
			assertLands("{\"movement\": [" + push.formatted("0.3, 0.5, 0", more) + next, new Vec3(2, 0, 0.5));
		}
		Rows rows = open("{\"movement\": " + push.formatted("0.3, 0.42, 0", "") + "}");
		Vec3 lands = rows.walk().landing(rows.movement(new Spot(Kind.MOVEMENT, "0")));
		assertTrue(rows.pushTo(new Spot(Kind.MOVEMENT, "0"), lands.add(0, 2, 0)).distanceTo(new Vec3(0.3, 0.42, 0)) < 0.0001);
	}

	@Test
	void staysWithoutMovement() {
		for (Vec3 spot : open("{\"hitboxes\": {\"from\": 0.2, \"to\": 0.4, \"shape\": \"sphere\", \"range\": 3}}").walk().spots()) assertEquals(Vec3.ZERO, spot);
	}

	@Test
	void readAgainAfterAnEdit() {
		Rows rows = open("{\"hitboxes\": [{\"from\": 0.2, \"to\": 0.4, \"shape\": \"arc\"}, {\"from\": 0.2, \"to\": 0.4, \"shape\": \"sphere\", \"range\": 3}]}");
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
		Rows rows = open(json);
		return new Dummy(rows.walk(), SIZE, them, away).touched(rows.hitbox(new Spot(Kind.HITBOXES, "0")), 3, WalkTests::slash);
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
		// 3.3 blocks of side distance at 1.2 blocks per tick
		assertEquals(0.2 + 3.3 / 1.2 / 20, hit, 0.01);
		assertEquals(Float.NaN, touched(thrown.formatted(""), 12));
		// the throw flies over the short target and hits it on the way back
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
}
