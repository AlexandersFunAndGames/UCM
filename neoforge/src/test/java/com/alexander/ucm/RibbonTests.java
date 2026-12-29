package com.alexander.ucm;

import com.alexander.ucm.neoforge.client.Ribbon;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RibbonTests {
	@Test
	void oldSamplesDrop() {
		Ribbon ribbon = new Ribbon(0.2F, 1, 0, 0xFFFFFF, 0xFFFFFF);
		for (int i = 0; i < 4; i++) ribbon.add(new Vec3(i, 0, 0), new Vec3(i, 1, 0), i / 10.0, 0);
		ribbon.drop(0.35);
		assertEquals(2, ribbon.size());
		for (Ribbon.Vertex vertex : ribbon.quads(0.35, 1)) assertTrue(vertex.pos().x > 1.999);
	}

	@Test
	void curvesBetweenSamples() {
		Ribbon ribbon = new Ribbon(1, 1, 0, 0xFFFFFF, 0xFFFFFF);
		for (int i = 0; i < 4; i++) ribbon.add(Vec3.ZERO, around(i * 90 - 90), i / 10.0, 0);
		List<Ribbon.Vertex> quads = ribbon.quads(0.3, 1);
		int checked = 0;
		for (int i = 0; i < quads.size(); i += 4) {
			Ribbon.Vertex from = quads.get(i), to = quads.get(i + 1), nextTo = quads.get(i + 2), nextFrom = quads.get(i + 3);
			Vec3 side = to.pos().subtract(from.pos()), next = nextTo.pos().subtract(nextFrom.pos());
			assertTrue(Math.toDegrees(Math.acos(Math.min(1, side.normalize().dot(next.normalize())))) <= 15);
			// only the piece from 0 to 90 degrees
			if (to.pos().x < -0.001 || to.pos().y < -0.001 || nextTo.pos().x < -0.001 || nextTo.pos().y < -0.001) continue;
			for (Ribbon.Vertex edge : List.of(to, nextTo)) {
				double radius = edge.pos().distanceTo(from.pos());
				assertTrue(radius >= 0.97 && radius <= 1.03, "radius " + radius);
			}
			checked++;
		}
		assertTrue(checked >= 6, "pieces " + checked);
	}

	@Test
	void fadesTowardTheOldEnd() {
		Ribbon ribbon = new Ribbon(0.2F, 1, 0, 0xFF8000, 0x0040FF);
		for (int i = 0; i < 3; i++) ribbon.add(new Vec3(i, 0, 0), new Vec3(i, 1, 0), i / 20.0, 0);
		List<Ribbon.Vertex> quads = ribbon.quads(0.1, 0.8F);
		Ribbon.Vertex old = quads.getFirst(), fresh = quads.getLast();
		assertEquals(0x000040FF, old.color());
		assertEquals(1, old.u());
		assertEquals(0xCCFF8000, fresh.color());
		assertEquals(0, fresh.u());
	}

	@Test
	void longLingerCoversHighFrameRates() {
		Ribbon ribbon = new Ribbon(2, 1, 0, 0xFFFFFF, 0xFFFFFF);
		for (int i = 0; i <= 360; i++) {
			double time = i / 120.0;
			ribbon.drop(time);
			ribbon.add(new Vec3(time, 0, 0), new Vec3(time, 1, 0), time, 0);
			assertTrue(ribbon.size() <= 128);
		}
		List<Ribbon.Vertex> quads = ribbon.quads(3, 1);
		double span = quads.getLast().pos().x - quads.getFirst().pos().x;
		assertTrue(span >= 1.9, "span " + span);
	}

	@Test
	void taperClosesTheOldEnd() {
		for (float taper : new float[]{0, 1}) {
			Ribbon ribbon = new Ribbon(1, 0.5F, taper, 0xFFFFFF, 0xFFFFFF);
			for (int i = 0; i < 3; i++) ribbon.add(new Vec3(i, 0, 0), new Vec3(i, 1, 0), i / 2.0, 0);
			List<Ribbon.Vertex> quads = ribbon.quads(1, 1);
			assertEquals(1, quads.getFirst().u());
			assertTrue(quads.stream().anyMatch(vertex -> vertex.u() == 0.5F));
			for (int i = 0; i < quads.size(); i += 2) {
				// quads go from, to, to, from
				boolean flipped = i % 4 == 2;
				Ribbon.Vertex from = quads.get(flipped ? i + 1 : i), to = quads.get(flipped ? i : i + 1);
				assertEquals(0.75, to.pos().y, 1e-6);
				assertEquals(0.5 * (1 - taper * from.u()), to.pos().y - from.pos().y, 1e-6);
			}
		}
	}

	private static Vec3 around(int degrees) {
		return new Vec3(Math.cos(Math.toRadians(degrees)), Math.sin(Math.toRadians(degrees)), 0);
	}
}
