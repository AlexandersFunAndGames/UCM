package com.alexander.ucm;

import com.alexander.ucm.particle.ParticleFile;
import com.alexander.ucm.particle.ParticleLife;
import com.alexander.ucm.script.compile.LoadError;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParticleLifeTests {
	private static final ResourceLocation FILE = ResourceLocation.parse("test:particles/spark");

	private static ParticleFile file(String json) {
		List<LoadError> errors = new ArrayList<>();
		ParticleFile file = ParticleFile.load(Map.of(FILE, JsonParser.parseString(json)), id -> new Parser(id, errors)).get(ResourceLocation.parse("test:spark"));
		assertEquals(List.of(), errors);
		return file;
	}

	private static void assertAt(Vec3 wanted, Vec3 got) {
		assertTrue(wanted.distanceTo(got) < 0.001, got + " instead of " + wanted);
	}

	@Test
	void formulasFollowTheLife() {
		ParticleFile file = file("""
			{"texture": "flame", "lifetime": 2, "size": "v.life * 4", "path": ["math.cos(v.age * 180)", 0, "math.sin(v.age * 180)"],
				"spin": "v.speed", "gravity": "v.falls ? 10 : 0", "opacity": "1 / 0",
				"color": ["v.random_1", "v.random_1", "5000"], "values": {"speed": 90, "falls": false}}""");
		ParticleLife life = new ParticleLife(file, Map.of("speed", 45F, "unknown", 7F), RandomSource.create(1));
		assertEquals(40, life.ticks());
		assertEquals(0, life.get(file.size()));
		assertAt(new Vec3(1, 0, 0), life.get(file.path()));
		Vec3 color = life.get(file.color());
		assertEquals(1, color.z, "too much is cut to the limit");
		life.age(10);
		assertEquals(1, life.get(file.size()));
		assertAt(new Vec3(0, 0, 1), life.get(file.path()));
		life.age(40);
		assertEquals(4, life.get(file.size()));
		assertAt(new Vec3(1, 0, 0), life.get(file.path()));
		assertEquals(45, life.get(file.spin()), "the passed value");
		assertEquals(0, life.get(file.gravity()), "the file's own value");
		assertEquals(0, life.get(file.opacity()), "not a finite number");
		assertEquals(color, life.get(file.color()), "a random number stays the same");
		assertTrue(color.x > 0 && color.x < 1, color.toString());
	}

	@Test
	void numbersFadeToTheirEnd() {
		ParticleFile file = file("""
			{"texture": "flame", "size": 1, "size_end": 3, "color": [1, 0, 0], "color_end": [0, 0, 1], "opacity": 0.5}""");
		ParticleLife life = new ParticleLife(file, Map.of(), RandomSource.create(1));
		life.age(10);
		assertEquals(2, life.get(file.size(), file.sizeEnd()));
		assertAt(new Vec3(0.5, 0, 0.5), life.get(file.color(), file.colorEnd()));
		assertEquals(0.5F, life.get(file.opacity(), file.opacityEnd()));
	}

	// falls from 1 block onto a floor at 0, gravity 10
	private static double[] drop(float bounciness) {
		double y = 1, speed = 0, peak = 0;
		for (int tick = 0; tick < 400; tick++) {
			double old = speed;
			speed -= 10.0 / 400;
			double step = (old + speed) / 2, moved = Math.max(step, -y);
			y += moved;
			speed = ParticleLife.bounce(old, speed, step, moved, bounciness);
			if (tick > 40) peak = Math.max(peak, y);
		}
		return new double[]{y, speed, peak};
	}

	@Test
	void bounceGainsNoEnergy() {
		double peak = drop(1)[2];
		assertTrue(peak > 0.5 && peak <= 1, "peak " + peak);
		double[] rest = drop(0.5F);
		assertEquals(0, rest[0], 0.001);
		assertEquals(0, rest[1], 0.02);
		assertTrue(rest[2] < 0.01, "peak " + rest[2]);
		assertEquals(0.1, ParticleLife.bounce(0.1, 0.1, -0.4, -0.2, 1), "a wall it moves away from");
	}
}
