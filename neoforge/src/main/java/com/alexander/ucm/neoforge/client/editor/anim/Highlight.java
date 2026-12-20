package com.alexander.ucm.neoforge.client.editor.anim;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;

final class Highlight {
	private static final int COLOR = 0xFFFF55;
	private static final RenderType TINT = tint("ucm_highlight", RenderStateShard.LEQUAL_DEPTH_TEST), TINT_BEHIND = tint("ucm_highlight_behind", RenderStateShard.GREATER_DEPTH_TEST);
	private static final RenderType EDGE = lines("ucm_highlight_edge", 6, RenderStateShard.LEQUAL_DEPTH_TEST);
	private static final RenderType LINES = lines("ucm_highlight_lines", 3, RenderStateShard.LEQUAL_DEPTH_TEST), LINES_BEHIND = lines("ucm_highlight_lines_behind", 3, RenderStateShard.GREATER_DEPTH_TEST);

	static List<Vector3f> corners(Preview.Posed posed) {
		Matrix4f matrix = posed.matrix().scale(1 / 16F);
		List<Vector3f> corners = new ArrayList<>();
		for (Vector3f corner : posed.faces().get()) corners.add(matrix.transformPosition(corner, new Vector3f()));
		return corners;
	}

	static void tint(List<Vector3f> corners, MultiBufferSource buffers) {
		fill(buffers.getBuffer(TINT_BEHIND), corners, 0x20000000 | COLOR);
		fill(buffers.getBuffer(TINT), corners, 0x50000000 | COLOR);
	}

	static void outline(List<Vector3f> edges, MultiBufferSource buffers) {
		outline(buffers.getBuffer(LINES_BEHIND), edges, 0x50000000 | COLOR);
		outline(buffers.getBuffer(EDGE), edges, 0xFF202020);
		outline(buffers.getBuffer(LINES), edges, 0xFF000000 | COLOR);
	}

	private static void fill(VertexConsumer quads, List<Vector3f> corners, int color) {
		for (Vector3f corner : corners) quads.addVertex(corner).setColor(color);
	}

	private static void outline(VertexConsumer lines, List<Vector3f> edges, int color) {
		for (int i = 0; i < edges.size(); i += 2) ThirdPersonView.line(lines, edges.get(i), edges.get(i + 1), color);
	}

	private record Point(long x, long y, long z) {
		static Point of(Vector3f v) {
			return new Point(Math.round(v.x * 20000), Math.round(v.y * 20000), Math.round(v.z * 20000));
		}
	}

	private record Edge(Point a, Point b) {
	}

	private record Segment(Vector3f from, Vector3f to, Vector3f normal) {
	}

	static List<Vector3f> edges(List<Vector3f> corners, boolean held) {
		Map<Edge, Segment> seen = new LinkedHashMap<>();
		Set<Edge> inside = new HashSet<>(), shared = new HashSet<>();
		List<List<Edge>> quads = new ArrayList<>();
		Set<Set<Point>> done = new HashSet<>();
		for (int i = 0; i + 3 < corners.size(); i += 4) {
			Set<Point> points = new HashSet<>();
			for (Vector3f corner : corners.subList(i, i + 4)) points.add(Point.of(corner));
			Vector3f normal = new Vector3f(corners.get(i + 2)).sub(corners.get(i)).cross(new Vector3f(corners.get(i + 3)).sub(corners.get(i + 1)));
			if (normal.lengthSquared() < 1e-12F || !done.add(points)) continue;
			normal.normalize();
			List<Edge> quad = new ArrayList<>();
			for (int j = 0; j < 4; j++) {
				Vector3f from = corners.get(i + j), to = corners.get(i + (j + 1) % 4);
				Point a = Point.of(from), b = Point.of(to);
				if (a.equals(b)) continue;
				boolean flip = a.x != b.x ? a.x > b.x : a.y != b.y ? a.y > b.y : a.z > b.z;
				Edge edge = flip ? new Edge(b, a) : new Edge(a, b);
				quad.add(edge);
				Segment old = seen.putIfAbsent(edge, flip ? new Segment(to, from, normal) : new Segment(from, to, normal));
				if (old == null) continue;
				shared.add(edge);
				if (old.normal.dot(normal) > 0.999F) inside.add(edge);
			}
			quads.add(quad);
		}
		if (held && !shared.isEmpty()) quads.stream().filter(quad -> quad.stream().noneMatch(shared::contains)).forEach(inside::addAll);
		Map<List<Integer>, List<Segment>> lines = new LinkedHashMap<>();
		seen.forEach((edge, segment) -> {
			if (inside.contains(edge)) return;
			Vector3f along = new Vector3f(segment.to).sub(segment.from).normalize(), offset = new Vector3f(segment.from).cross(along);
			lines.computeIfAbsent(List.of(Math.round(along.x * 1000), Math.round(along.y * 1000), Math.round(along.z * 1000),
				Math.round(offset.x * 10000), Math.round(offset.y * 10000), Math.round(offset.z * 10000)), key -> new ArrayList<>()).add(segment);
		});
		List<Vector3f> edges = new ArrayList<>();
		for (List<Segment> line : lines.values()) {
			Vector3f along = new Vector3f(line.getFirst().to).sub(line.getFirst().from).normalize();
			line.sort(Comparator.comparingDouble(segment -> segment.from.dot(along)));
			Vector3f from = line.getFirst().from, to = line.getFirst().to;
			for (Segment next : line.subList(1, line.size())) {
				if (next.from.dot(along) <= to.dot(along) + 1e-4F) {
					if (next.to.dot(along) > to.dot(along)) to = next.to;
					continue;
				}
				edges.add(from);
				edges.add(to);
				from = next.from;
				to = next.to;
			}
			edges.add(from);
			edges.add(to);
		}
		return edges;
	}

	private static RenderType tint(String name, RenderStateShard.DepthTestStateShard depth) {
		return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, RenderType.CompositeState.builder()
			.setShaderState(RenderStateShard.POSITION_COLOR_SHADER).setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING)
			.setDepthTestState(depth).setWriteMaskState(RenderStateShard.COLOR_WRITE).setCullState(RenderStateShard.NO_CULL).createCompositeState(false));
	}

	private static RenderType lines(String name, double width, RenderStateShard.DepthTestStateShard depth) {
		return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 1536, RenderType.CompositeState.builder()
			.setShaderState(RenderStateShard.RENDERTYPE_LINES_SHADER).setLineState(new RenderStateShard.LineStateShard(OptionalDouble.of(width))).setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
			.setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING).setDepthTestState(depth).setWriteMaskState(RenderStateShard.COLOR_WRITE).setCullState(RenderStateShard.NO_CULL).createCompositeState(false));
	}

	private Highlight() {
	}
}
