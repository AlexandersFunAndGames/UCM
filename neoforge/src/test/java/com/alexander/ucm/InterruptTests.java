package com.alexander.ucm;

import com.alexander.ucm.ai.GoalScript;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.script.Side;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InterruptTests {

	@Test
	void frozenTimeHoldsAndCatchesUp() {
		assertEquals(10, Playing.frozen(10, 10, 12));
		assertEquals(10, Playing.frozen(12, 10, 12));
		double last = 0;
		for (double now = 8; now < 20; now += 0.25) {
			double shown = Playing.frozen(now, 10, 12);
			assertTrue(shown >= last && shown <= now, now + " shows " + shown);
			last = shown;
		}
		assertTrue(Playing.frozen(13, 10, 12) < 13);
		assertEquals(15, Playing.frozen(15, 10, 12));
	}

	@Test
	void hitsNeverPutItMoreThanOneFreezeBehind() {
		Playing swing = new Playing(null, 0, 1, 0, 0);
		for (int tick = 10; tick < 20; tick++) {
			swing = swing.freeze(tick, 2);
			for (double now = tick; now < tick + 1; now += 0.25) assertTrue(now - swing.shown(now) <= 2, now + " shows " + swing.shown(now));
		}
		assertEquals(30, swing.shown(30));
	}

	@Test
	void onlyWhatWasPlayingHolds() {
		Playing swing = new Playing(null, 0, 1, 0, 0).freeze(10, 4);
		Playing next = new Playing(null, 11, 1, 0, 0);
		assertEquals(10, swing.shown(12));
		assertEquals(12, next.shown(12));
	}

	private static Scripts goal(String windup) {
		String json = """
			{"entities": "minecraft:pig", "priority": 0, "can_start": true, "phases": [
				{"name": "wind", "duration": 1%s}, {"name": "strike", "duration": 1}]}""".formatted(windup);
		return Scripts.load(Map.<ResourceLocation, JsonElement>of(ResourceLocation.parse("test:goals/bite"), JsonParser.parseString(json)),
			Side.SERVER, null);
	}

	@Test
	void windupPhasesParse() {
		Scripts marked = goal(", \"windup\": true");
		assertTrue(marked.errors().isEmpty(), marked.errors().toString());
		assertEquals(List.of(true, false), marked.goals().stream().flatMap(g -> g.phases().stream()).map(GoalScript.Phase::windup).toList());
		assertFalse(goal(", \"windup\": false").goals().isEmpty());
		Scripts bad = goal(", \"windup\": \"yes\"");
		assertEquals("phases[0].windup", bad.errors().getFirst().path());
	}
}
