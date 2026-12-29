package com.alexander.ucm.neoforge.client;

import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;

public final class Ribbon {
	private static final int MOST = 128;
	// per drawn piece
	private static final double TURN = Math.toRadians(10), STEP = 0.25;

	public record Vertex(Vec3 pos, float u, float v, int color, int light) {
	}

	private record Sample(Vec3 from, Vec3 to, double time, int light) {
		private Vector3d span() {
			return new Vector3d(to.x - from.x, to.y - from.y, to.z - from.z);
		}
	}

	private final List<Sample> samples = new ArrayList<>();
	private final float linger, width, taper;
	private final int color, endColor;
	private final float solid, ragged, out;
	private final float seed = (float) Math.random() * 64;
	private double born, stopped = Double.POSITIVE_INFINITY;

	public Ribbon(float linger, float width, float taper, int color, int endColor, float solid, float ragged, float out) {
		this.linger = linger;
		this.width = width;
		this.taper = taper;
		this.color = color;
		this.endColor = endColor;
		this.solid = solid;
		this.ragged = ragged;
		this.out = out;
	}

	public void add(Vec3 from, Vec3 to, double time, int light) {
		if (samples.isEmpty()) born = time;
		int size = samples.size();
		// samples two apart stay this far apart, so MOST covers the whole linger at any frame rate
		if (size > 1 && time - samples.get(size - 2).time < 2 * linger / (MOST - 2)) samples.removeLast();
		samples.add(new Sample(from, to, time, light));
		if (samples.size() > MOST) samples.removeFirst();
	}

	// nothing more gets laid, what is there goes over out
	public void stop(double now) {
		stopped = Math.min(stopped, now);
	}

	public void drop(double now) {
		if (stopped == Double.POSITIVE_INFINITY) samples.removeIf(sample -> now - sample.time > linger);
		else if (now - stopped > out) samples.clear();
	}

	// 0 while laying, 1 once it is all gone
	public float gone(double now) {
		return (float) Math.clamp((now - stopped) / out, 0, 1);
	}

	// seconds from the start of the noise to the newest end, different for every ribbon
	public float laid() {
		return (float) (samples.getLast().time - born) + seed;
	}

	// seconds from the old end to the newest
	public float length() {
		return (float) (samples.getLast().time - samples.getFirst().time);
	}

	public int size() {
		return samples.size();
	}

	// four per quad: from, to, then to and from of the newer side
	public List<Vertex> quads(double now, float alpha) {
		if (samples.size() < 2) return List.of();
		double newest = samples.getLast().time, length = newest - samples.getFirst().time;
		// ragged ones are eaten by the shader instead of fading
		float gone = gone(now);
		double fade = alpha * (ragged > 0 && gone < 1 ? 1 : 1 - gone);
		List<Vertex> quads = new ArrayList<>();
		for (int i = 0; i < samples.size() - 1; i++) {
			Sample before = samples.get(Math.max(i - 1, 0)), old = samples.get(i), young = samples.get(i + 1);
			Sample after = samples.get(Math.min(i + 2, samples.size() - 1));
			Vector3d span = old.span(), next = young.span();
			Quaterniond turn = new Quaterniond().rotationTo(span, next);
			int pieces = Mth.clamp(Mth.ceil(Math.max(span.angle(next) / TURN, old.from.distanceTo(young.from) / STEP)), 1, 32);
			Vertex[] side = null;
			for (int piece = 0; piece <= pieces; piece++) {
				float t = (float) piece / pieces;
				// the base follows a spline, the blade turns about it
				Vec3 base = spline(t, before.from, old.from, young.from, after.from);
				Vector3d reach = new Quaterniond().slerp(turn, t).transform(new Vector3d(span))
					.mul(Mth.lerp(t, span.length(), next.length()) / span.length());
				Vec3 whole = new Vec3(reach.x, reach.y, reach.z);
				float along = length > 0 ? (float) ((newest - Mth.lerp(t, old.time, young.time)) / length) : 0;
				float left = along <= solid ? 1 : (1 - along) / (1 - solid);
				int argb = (int) Math.round(fade * left * 255) << 24 | FastColor.ARGB32.lerp(along, color, endColor) & 0xFFFFFF;
				int light = t < 0.5F ? old.light : young.light;
				Vec3 from = base.add(whole.scale((1 - width) / 2)), to = base.add(whole.scale((1 + width) / 2));
				Vertex[] edge = {
					new Vertex(from.lerp(to, taper * along), along, 0, argb, light),
					new Vertex(to, along, 1, argb, light)
				};
				if (side != null) {
					quads.add(side[0]);
					quads.add(side[1]);
					quads.add(edge[1]);
					quads.add(edge[0]);
				}
				side = edge;
			}
		}
		return quads;
	}

	// catmull rom from p1 to p2, relative to p1 to keep float precision far out
	private static Vec3 spline(float t, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3) {
		Vec3 a = p0.subtract(p1), c = p2.subtract(p1), d = p3.subtract(p1);
		return p1.add(Mth.catmullrom(t, (float) a.x, 0, (float) c.x, (float) d.x),
			Mth.catmullrom(t, (float) a.y, 0, (float) c.y, (float) d.y),
			Mth.catmullrom(t, (float) a.z, 0, (float) c.z, (float) d.z));
	}
}
