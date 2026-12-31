package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.neoforge.client.anim.ModelAnimator;
import com.alexander.ucm.neoforge.client.editor.EditorTheme;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;

final class Highlight {
	private static final int COLOR = 0xFFFF55;
	private static final RenderType TINT = tint("ucm_highlight", RenderStateShard.LEQUAL_DEPTH_TEST);
	private static final RenderType TINT_BEHIND = tint("ucm_highlight_behind", RenderStateShard.GREATER_DEPTH_TEST);
	private static final RenderType EDGE = lines("ucm_highlight_edge", 6, RenderStateShard.LEQUAL_DEPTH_TEST);
	private static final RenderType LINES = lines("ucm_highlight_lines", 3, RenderStateShard.LEQUAL_DEPTH_TEST);
	private static final RenderType LINES_BEHIND = lines("ucm_highlight_lines_behind", 3, RenderStateShard.GREATER_DEPTH_TEST);

	private static final RenderType GHOST = tint("ucm_ghost", RenderStateShard.LEQUAL_DEPTH_TEST);
	private static final RenderType MOVED = tint("ucm_moved", RenderStateShard.LEQUAL_DEPTH_TEST);
	private static final RenderType MOVED_LINES = lines("ucm_moved_lines", 2, RenderStateShard.LEQUAL_DEPTH_TEST);
	private static final RenderType MOVED_BEHIND = lines("ucm_moved_lines_behind", 2, RenderStateShard.GREATER_DEPTH_TEST);
	private static final RenderType BONE_EDGE = lines("ucm_bone_edge", 5, RenderStateShard.NO_DEPTH_TEST);
	private static final RenderType BONE = lines("ucm_bone", 2, RenderStateShard.NO_DEPTH_TEST);

	static List<Vector3f> corners(Preview.Posed posed) {
		Matrix4f matrix = posed.matrix().scale(1 / 16F);
		List<Vector3f> corners = new ArrayList<>();
		for (Vector3f corner : posed.faces().get()) corners.add(matrix.transformPosition(corner, new Vector3f()));
		return corners;
	}

	static List<Vector3f> placed(List<Vector3f> edges, Preview.Posed posed) {
		Matrix4f matrix = posed.matrix();
		List<Vector3f> placed = new ArrayList<>();
		for (Vector3f edge : edges) placed.add(matrix.transformPosition(edge, new Vector3f()));
		return placed;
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

	static void moved(List<Vector3f> cubes, List<Vector3f> edges, MultiBufferSource buffers) {
		int color = EditorTheme.current().moved;
		fill(buffers.getBuffer(MOVED), cubes, 0x38000000 | color);
		outline(buffers.getBuffer(MOVED_BEHIND), edges, 0x38000000 | color);
		outline(buffers.getBuffer(MOVED_LINES), edges, 0xC0000000 | color);
	}

	static void ghost(List<Vector3f> corners, int color, MultiBufferSource buffers) {
		fill(buffers.getBuffer(GHOST), corners, 0x40000000 | color);
	}

	static void bones(Preview preview, List<String> bones, String picked, MultiBufferSource buffers) {
		Map<String, List<Vector3f>> found = new LinkedHashMap<>();
		for (String name : bones) {
			Preview.Posed posed = preview.posed(name);
			if (posed == null) continue;
			Matrix4f matrix = posed.matrix();
			Vector3f far = new Vector3f(posed.min()).add(posed.max()).div(16);
			found.put(name, List.of(matrix.getTranslation(new Vector3f()), matrix.transformPosition(far)));
		}
		List<Vector3f> lines = new ArrayList<>(), marked = new ArrayList<>();
		found.forEach((name, ends) -> {
			List<Vector3f> into = name.equals(picked) ? marked : lines;
			into.addAll(ends);
			String above = above(preview, found.keySet(), name);
			if (above == null) return;
			Vector3f joint = ends.getFirst();
			into.add(found.get(above).stream().min(Comparator.comparingDouble(end -> end.distanceSquared(joint))).orElseThrow());
			into.add(joint);
		});
		VertexConsumer edge = buffers.getBuffer(BONE_EDGE);
		outline(edge, lines, 0xFF202020);
		outline(edge, marked, 0xFF202020);
		VertexConsumer inner = buffers.getBuffer(BONE);
		outline(inner, lines, 0xFFF0F0F0);
		outline(inner, marked, EditorTheme.current().selected);
	}

	// flat models have no parents, their bones hang off the body
	@Nullable
	private static String above(Preview preview, Set<String> bones, String name) {
		String parent = preview.parents().get(name);
		if (parent != null && bones.contains(parent)) return parent;
		return !name.equals("body") && !ModelAnimator.ITEMS.contains(name) && bones.contains("body") ? "body" : null;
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

	private record Segment(Vector3f from, Vector3f to) {
	}

	static List<Vector3f> edges(List<Vector3f> corners) {
		Map<Edge, Segment> seen = new LinkedHashMap<>();
		Map<Edge, List<Vector3f>> around = new HashMap<>();
		Set<Edge> inside = new HashSet<>();
		Set<Set<Point>> done = new HashSet<>();
		for (int i = 0; i + 3 < corners.size(); i += 4) {
			// obj triangles repeat their last corner
			Set<Point> points = new HashSet<>();
			for (Vector3f corner : corners.subList(i, i + 4)) points.add(Point.of(corner));
			Vector3f normal = new Vector3f(corners.get(i + 2)).sub(corners.get(i)).cross(new Vector3f(corners.get(i + 3)).sub(corners.get(i + 1)));
			if (normal.lengthSquared() < 1e-12F || !done.add(points)) continue;
			normal.normalize();
			for (int j = 0; j < 4; j++) {
				Vector3f from = corners.get(i + j), to = corners.get(i + (j + 1) % 4);
				Point a = Point.of(from), b = Point.of(to);
				if (a.equals(b)) continue;
				boolean flip = a.x != b.x ? a.x > b.x : a.y != b.y ? a.y > b.y : a.z > b.z;
				Edge edge = flip ? new Edge(b, a) : new Edge(a, b);
				seen.putIfAbsent(edge, flip ? new Segment(to, from) : new Segment(from, to));
				List<Vector3f> normals = around.computeIfAbsent(edge, key -> new ArrayList<>());
				if (normals.stream().anyMatch(other -> other.dot(normal) > 0.999F)) inside.add(edge);
				normals.add(normal);
			}
		}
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

	// view offset layering avoids z fighting with the model
	private static RenderType tint(String name, RenderStateShard.DepthTestStateShard depth) {
		return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, RenderType.CompositeState.builder()
			.setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
			.setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
			.setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING)
			.setDepthTestState(depth)
			.setWriteMaskState(RenderStateShard.COLOR_WRITE)
			.setCullState(RenderStateShard.NO_CULL)
			.createCompositeState(false));
	}

	static RenderType lines(String name, double width, RenderStateShard.DepthTestStateShard depth) {
		return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 1536, RenderType.CompositeState.builder()
			.setShaderState(RenderStateShard.RENDERTYPE_LINES_SHADER)
			.setLineState(new RenderStateShard.LineStateShard(OptionalDouble.of(width)))
			.setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
			.setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING)
			.setDepthTestState(depth)
			.setWriteMaskState(RenderStateShard.COLOR_WRITE)
			.setCullState(RenderStateShard.NO_CULL)
			.createCompositeState(false));
	}

	private Highlight() {
	}
}
