package com.alexander.ucm;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationRows;
import com.alexander.ucm.anim.Pass;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.anim.molang.MolangContext;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.compile.LoadError;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnimationTests {
	private static final String ZOMBIE = """
		{"format_version": "1.8.0", "animations": {
			"animation.zombie.wave": {"loop": true, "animation_length": 2, "bones": {
				"right_arm": {
					"rotation": {"0": [0, 0, 0], "1": [-90, 0, 45], "2": [0, 0, 0]},
					"position": {"0": {"post": [0, 2, 0], "lerp_mode": "step"}, "1": [4, 0, 0]}
				},
				"head": {"rotation": [10, 20, 30], "scale": 1.5},
				"body": {"rotation": {"0": [0, 0, 0], "0.5": {"post": [20, 0, 0], "lerp_mode": "catmullrom"},
					"1.0": {"post": [40, 0, 0], "lerp_mode": "catmullrom"}, "1.5": [0, 0, 0]}},
				"left_arm": {"scale": {"0": "1", "1": {"pre": [1, 1, 1], "post": ["2", 2, 2]}}}
			}},
			"animation.zombie.slam": {"loop": "hold_on_last_frame", "override_previous_animation": true,
				"bones": {"head": {"position": {"0": [0, 0, 0], "0.5": [0, 8, 0]}}}}
		}}""";

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("ucmtest", path);
	}

	private static Scripts load(String... pathsAndJson) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		for (int i = 0; i < pathsAndJson.length; i += 2) {
			files.put(id(pathsAndJson[i]), JsonParser.parseString(pathsAndJson[i + 1]));
		}
		return Scripts.load(files, Side.SERVER, null);
	}

	private static void assertSample(Animation.Channel channel, float seconds, float x, float y, float z) {
		Vector3f out = new Vector3f();
		channel.sample(seconds, new MolangContext(), out);
		assertEquals(x, out.x, 1e-4, "x at " + seconds);
		assertEquals(y, out.y, 1e-4, "y at " + seconds);
		assertEquals(z, out.z, 1e-4, "z at " + seconds);
	}

	@Test
	void samplesBlockbenchKeyframes() {
		Scripts scripts = load("animations/zombie", ZOMBIE);
		assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Animation wave = scripts.animation(id("zombie.wave"));
		assertNotNull(wave);
		assertEquals(2, wave.length());
		assertEquals(Animation.Loop.LOOP, wave.loop());

		Animation.Channel arm = wave.bones().get("right_arm").rotation();
		assertSample(arm, 0.5f, -0.785398f, 0, 0.392699f);
		assertSample(arm, wave.wrap(2.5f), -0.785398f, 0, 0.392699f);
		Animation.Channel position = wave.bones().get("right_arm").position();
		assertSample(position, 0.5f, 0, -2, 0);
		assertSample(position, 1.5f, 4, 0, 0);

		Animation.Bone head = wave.bones().get("head");
		assertSample(head.rotation(), 0.7f, 0.174533f, 0.349066f, 0.523599f);
		assertSample(head.scale(), 0.7f, 1.5f, 1.5f, 1.5f);

		// catmullrom(0.5, 0, 20, 40, 0) = 33.75 degrees
		assertSample(wave.bones().get("body").rotation(), 0.75f, 0.589049f, 0, 0);

		Animation.Channel scale = wave.bones().get("left_arm").scale();
		assertSample(scale, 0.5f, 1, 1, 1);
		assertSample(scale, 1, 2, 2, 2);

		Animation slam = scripts.animation(id("zombie.slam"));
		assertNotNull(slam);
		assertEquals(Animation.Loop.HOLD, slam.loop());
		assertEquals(0.5f, slam.length());
		assertTrue(slam.override());
		Animation.Channel drop = slam.bones().get("head").position();
		assertSample(drop, slam.wrap(0.25f), 0, -4, 0);
		assertSample(drop, slam.wrap(3), 0, -8, 0);
	}

	@Test
	void bonesCanGoAgainstTheAnimationsPoseSwitch() {
		String file = """
			{"animations": {"animation.pose.add": {}, "animation.pose.replace": {"override_previous_animation": true}},
			"ucm": {
				"animation.pose.add": {"poses": {"head": "replace", "body": "add"}},
				"animation.pose.replace": {"poses": {"head": "add", "right_arm": "replace", "body": "both", "left_arm": true}}
			}}""";
		Scripts scripts = load("animations/pose", file);
		assertEquals(List.of("ucm.animation.pose.replace.poses.body", "ucm.animation.pose.replace.poses.left_arm"),
			scripts.errors().stream().map(LoadError::path).sorted().toList(), "errors " + scripts.errors());
		// clients only get the stripped file
		Scripts sent = load("animations/pose", AnimationRows.forClients(JsonParser.parseString(file)).toString());
		for (Scripts each : List.of(scripts, sent)) {
			Animation add = each.animation(id("pose.add")), replace = each.animation(id("pose.replace"));
			assertTrue(add.overrides("head"));
			assertFalse(add.overrides("body"));
			assertFalse(add.overrides("right_arm"));
			assertFalse(replace.overrides("head"));
			assertTrue(replace.overrides("right_arm"));
			assertTrue(replace.overrides("body"));
		}
	}

	@Test
	void badAnimationsReportPathsAndSkip() {
		Scripts scripts = load(
			"animations/bad", """
				{"animations": {
					"animation.bad.query": {"bones": {"head": {"rotation": ["math.sin(q.nope * 90)", 0, 0]}}},
					"animation.bad.lerp": {"bones": {"head": {"position": {"0": {"post": [0, 1, 0], "lerp_mode": "bezier"}}}}},
					"animation.bad.delay": {"loop": true, "loop_delay": 1, "bones": {"head": {"rotation": [0, 90, 0]}}},
					"animation.bad.easing": {"bones": {"head": {"position": {"0": [0, 0, 0], "1": {"vector": [0, 1, 0], "easing": "easeInWobble"}}}}},
					"animation.bad.mixed": {"bones": {"head": {"position": {"0": {"vector": [0, 1, 0], "post": [0, 1, 0]}}}}},
					"animation.bad.fine": {"bones": {"head": {"rotation": [0, 90, 0]}}}
				}}""",
			"animations/empty", """
				{"format_version": "1.8.0"}""",
			"animations/zombie", ZOMBIE);
		List<String> errors = scripts.errors().stream().map(e -> e.file().getPath() + " " + e.path()).sorted().toList();
		assertEquals(List.of(
			"animations/bad animations.animation.bad.delay.loop_delay",
			"animations/bad animations.animation.bad.easing.bones.head.position.1.easing",
			"animations/bad animations.animation.bad.lerp.bones.head.position.0.lerp_mode",
			"animations/bad animations.animation.bad.mixed.bones.head.position.0.vector",
			"animations/bad animations.animation.bad.query.bones.head.rotation[0]",
			"animations/empty animations"), errors, "errors " + scripts.errors());
		assertTrue(scripts.errors().stream().anyMatch(e -> e.message().contains("q.nope")), "query message: " + scripts.errors());
		assertNull(scripts.animation(id("bad.query")));
		assertNull(scripts.animation(id("bad.lerp")));
		assertNull(scripts.animation(id("bad.delay")));
		assertNull(scripts.animation(id("bad.easing")));
		assertNotNull(scripts.animation(id("bad.fine")));
		assertNotNull(scripts.animation(id("zombie.wave")));
	}

	@Test
	void samplesMolangKeyframes() {
		Scripts scripts = load("animations/molang", """
			{"animations": {"animation.m.wave": {"animation_length": 1, "bones": {
				"a": {"rotation": ["math.sin(q.anim_time * 360) * 30", 0, 0]},
				"b": {"position": {"0": [0, "q.anim_time * 4", 0], "1": [0, 6, 0]}},
				"c": {"scale": "1 + q.anim_time"},
				"d": {"rotation": {"0": [0, 0, 0], "0.5": {"post": ["t.x = 10; return t.x * 2", 0, 0], "lerp_mode": "catmullrom"}, "1": [0, 0, 0]}}
			}}}}""");
		assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Animation wave = scripts.animation(id("m.wave"));
		assertSample(wave.bones().get("a").rotation(), 0.25f, 0.523599f, 0, 0);
		assertSample(wave.bones().get("a").rotation(), 0.125f, 0.37024f, 0, 0);
		assertSample(wave.bones().get("a").rotation(), 0.5f, 0, 0, 0);
		assertSample(wave.bones().get("b").position(), 0.25f, 0, -2.25f, 0);
		assertSample(wave.bones().get("b").position(), 0.5f, 0, -4, 0);
		assertSample(wave.bones().get("c").scale(), 0.5f, 1.5f, 1.5f, 1.5f);
		// catmullrom(0.5, 0, 0, 20, 0) = 11.25 degrees
		assertSample(wave.bones().get("d").rotation(), 0.25f, 0.19635f, 0, 0);
	}

	@Test
	void easingShapesTheSegmentIntoItsKeyframe() {
		Scripts scripts = load("animations/eased", """
			{"animations": {"animation.e.moves": {"bones": {
				"in_quad": {"position": {"0": [0, 0, 0], "1": {"vector": [10, 0, 0], "easing": "easeInQuad"}, "2": [20, 0, 0]}},
				"out_quad": {"position": {"0": [0, 0, 0], "1": {"vector": [10, 0, 0], "easing": "EaseOutQuad"}}},
				"in_out_sine": {"position": {"0": [0, 0, 0], "1": {"post": [10, 0, 0], "easing": "easeinoutsine"}}},
				"back": {"position": {"0": [0, 0, 0], "1": {"vector": [10, 0, 0], "easing": "easeOutBack"}}},
				"back_args": {"position": {"0": [0, 0, 0], "1": {"vector": [10, 0, 0], "easing": "easeOutBack", "easingArgs": [2]}}},
				"vector": {"position": {"0": {"vector": [0, 2, 0]}, "1": {"vector": [4, 6, 8], "easing": "linear"}}},
				"pre_post": {"position": {"0": {"pre": [0, 2, 0], "post": [0, 2, 0]}, "1": [4, 6, 8]}},
				"wrapped": {"position": {"0": [0, 0, 0], "1": {"pre": {"vector": [4, 6, 8]}, "post": {"vector": [1, 2, 3]}, "lerp_mode": "catmullrom"}}},
				"static": {"position": {"vector": [1, 2, 3]}}
			}}}}""");
		assertTrue(scripts.errors().isEmpty(), "unexpected errors: " + scripts.errors());
		Map<String, Animation.Bone> bones = scripts.animation(id("e.moves")).bones();
		assertSample(bones.get("in_quad").position(), 0.5f, 2.5f, 0, 0);
		assertSample(bones.get("in_quad").position(), 1.5f, 15, 0, 0);
		assertSample(bones.get("out_quad").position(), 0.5f, 7.5f, 0, 0);
		assertSample(bones.get("in_out_sine").position(), 0.5f, 5, 0, 0);
		Vector3f back = new Vector3f(), backArgs = new Vector3f();
		bones.get("back").position().sample(0.5f, new MolangContext(), back);
		bones.get("back_args").position().sample(0.5f, new MolangContext(), backArgs);
		assertTrue(back.x > 10 && backArgs.x > back.x, "back overshoot " + back.x + ", with args " + backArgs.x);
		assertSample(bones.get("wrapped").position(), 1, 1, -2, 3);
		for (float t : new float[] {0, 0.3f, 0.5f, 1, 2}) {
			Vector3f vector = new Vector3f(), prePost = new Vector3f();
			bones.get("vector").position().sample(t, new MolangContext(), vector);
			bones.get("pre_post").position().sample(t, new MolangContext(), prePost);
			assertEquals(prePost, vector, "vector at " + t);
		}
		assertSample(bones.get("static").position(), 0.5f, 1, -2, 3);
	}

	@Test
	void fadesEaseInAndOut() {
		Animation animation = load("animations/zombie", ZOMBIE).animation(id("zombie.wave"));
		Playing playing = new Playing(animation, 0, 1, 10, 0);
		assertEquals(0.5f, playing.weight(5), 1e-5f);
		assertTrue(playing.weight(2.5f) > 0 && playing.weight(2.5f) < 0.25f, "quarter fade in " + playing.weight(2.5f));
		Playing stopped = playing.stop(100, 10);
		assertEquals(0.5f, stopped.weight(105), 1e-5f);
		assertTrue(stopped.weight(107.5f) > 0 && stopped.weight(107.5f) < 0.25f, "quarter fade out left " + stopped.weight(107.5f));
	}

	@Test
	void aSkipKeepsTheChargeCounting() {
		Animation animation = load("animations/zombie", ZOMBIE).animation(id("zombie.wave"));
		Playing charging = Playing.charging(animation, 100, new Moves.View(null, false)).with(null, Map.of("held", 4F));
		assertEquals(charging.values(110).get("held"), charging.jump(110, 1).values(110).get("held"));
	}

	// a huge game time, like a server that has been up for weeks
	@Test
	void fadesOnOldWorlds() {
		Animation animation = load("animations/zombie", ZOMBIE).animation(id("zombie.wave"));
		long start = 100_000_000;
		Playing young = new Playing(animation, 0, 1, 3, 0), old = new Playing(animation, start, 1, 3, 0);
		for (double ticks = 0.125; ticks < 3; ticks += 0.125) {
			assertEquals(young.weight(ticks), old.weight(start + ticks), 1e-5f);
			assertEquals(young.seconds(ticks), old.seconds(start + ticks), 1e-5f);
		}
	}

	@Test
	void duplicateIdNamesBothFiles() {
		Scripts scripts = load("animations/zombie", ZOMBIE, "animations/copy", """
			{"animations": {"zombie.wave": {"bones": {"head": {"rotation": [0, 0, 0]}}}}}""");
		assertEquals(1, scripts.errors().size(), "error count " + scripts.errors());
		LoadError error = scripts.errors().get(0);
		assertEquals(id("animations/zombie"), error.file());
		assertTrue(error.message().contains("ucmtest:zombie.wave") && error.message().contains("ucmtest:animations/copy"), error.message());
	}

	// fade lengths add up, two of them over 1 overshoot the swing
	@Test
	void nextMoveCutsALongFade() {
		Animation animation = load("animations/zombie", ZOMBIE).animation(id("zombie.wave"));
		for (int late = 0; late <= 6; late++) {
			long next = 100 + late;
			Playing slow = new Playing(animation, 0, 1, 0, 0, null, true, true, true, 0).stop(100, 6), cut = slow.stop(next, 3),
				started = new Playing(animation, next, 1, 3, 0);
			assertEquals(slow.weight(next), cut.weight(next), 1e-5f, "jumps " + late + " ticks in");
			for (double at = next; at <= next + 3; at += 0.125) assertTrue(cut.weight(at) + started.weight(at) < 1.0001f, late + " ticks in, at " + at);
			assertTrue(cut.done(next + 3), "still there " + late + " ticks in");
		}
	}

	@Test
	void secondStopKeepsFirstFade() {
		Animation animation = load("animations/zombie", ZOMBIE).animation(id("zombie.wave"));
		Playing playing = new Playing(animation, 0, 1, 0, 0).stop(100, 10);
		assertEquals(playing, playing.stop(105, 3));
		Playing again = playing.stop(105, 40);
		assertEquals(playing, again);
		assertEquals(0.5f, again.weight(105), 1e-5f);
		assertTrue(again.done(110));
	}

	private static Animation animation(float length, Animation.Loop loop) {
		return new Animation(id("test"), length, loop, false, Map.of(), null, false, false, null, Map.of());
	}

	@Test
	void durationsAndFirstPersonFilesInALoop() {
		Animation loop = animation(1, Animation.Loop.LOOP);
		Playing playing = new Playing(loop, 0, 1, 0, 0).lasting(25);
		assertEquals(0.25, playing.passes(1.2, 1.3).getLast().to(), 1e-3);
		assertEquals(List.of(), playing.passes(1.3, 1.35));
		assertTrue(playing.endsPast(0.2) && !playing.endsPast(0.5), "ends a quarter into its second lap");
		assertTrue(playing.lasting(20).endsPast(1), "a full lap reaches its end");

		assertEquals(0.75f, playing.seconds(animation(0.75f, Animation.Loop.ONCE), 18), 1e-5f);
		assertEquals(0.25f, playing.seconds(animation(0.75f, Animation.Loop.ONCE), 25), 1e-5f);
		assertEquals(0.75f, playing.seconds(animation(0.75f, Animation.Loop.HOLD), 25), 1e-5f);
		assertEquals(0.5f, playing.seconds(animation(0.75f, Animation.Loop.LOOP), 25), 1e-5f);
	}

	private static List<Pass> passes(float length, double from, double to) {
		Animation loop = animation(length, Animation.Loop.LOOP);
		return assertTimeoutPreemptively(Duration.ofSeconds(5), () -> Pass.between(loop, from, to), "length " + length + " from " + from + " to " + to);
	}

	@Test
	void passesOfAHugeSpeedEnd() {
		assertEquals(List.of(new Pass(1, 1.5, 3), new Pass(2, -0.5, 1)), passes(2, 3.5, 5));
		assertEquals(21, passes(1, 0, 1000).size());
		assertEquals(21, passes(1, 0, 1e20).size());
		assertEquals(21, passes(1, 0, Double.POSITIVE_INFINITY).size());
		assertEquals(21, passes(1e-20F, 0, 1).size());
		assertEquals(1, passes(1, 1e20, 1e20).size());
		assertEquals(1, passes(1, Double.NaN, Double.NaN).size());
	}

	@Test
	void aClockSetBackStillHasAPass() {
		assertEquals(List.of(new Pass(0, -5, -5)), passes(1, -5, -5));
	}
}
