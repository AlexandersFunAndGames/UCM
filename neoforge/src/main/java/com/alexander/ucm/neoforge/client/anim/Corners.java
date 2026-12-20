package com.alexander.ucm.neoforge.client.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiPredicate;

public record Corners(List<Vector3f> drawn, boolean sprite) implements VertexConsumer {
	private static final Map<SpriteContents, Boolean> HAS_HOLES = new WeakHashMap<>();

	public Corners(List<Vector3f> drawn) {
		this(drawn, false);
	}

	@Override
	public VertexConsumer addVertex(float x, float y, float z) {
		drawn.add(new Vector3f(x, y, z));
		return this;
	}

	// generated item quads span whole rows, transparent gaps included
	@Override
	public void putBulkData(PoseStack.Pose pose, BakedQuad quad, float red, float green, float blue, float alpha, int light, int overlay,
							boolean readExistingColor) {
		if (!sprite) {
			VertexConsumer.super.putBulkData(pose, quad, red, green, blue, alpha, light, overlay, readExistingColor);
			return;
		}
		TextureAtlasSprite texture = quad.getSprite();
		SpriteContents contents = texture.contents();
		int[] vertices = quad.getVertices();
		Vector3f[] corners = new Vector3f[4];
		float[] us = new float[4], vs = new float[4];
		for (int i = 0; i < 4; i++) {
			corners[i] = new Vector3f(Float.intBitsToFloat(vertices[i * 8]), Float.intBitsToFloat(vertices[i * 8 + 1]),
				Float.intBitsToFloat(vertices[i * 8 + 2]));
			us[i] = (Float.intBitsToFloat(vertices[i * 8 + 4]) - texture.getU0()) / (texture.getU1() - texture.getU0()) * contents.width();
			vs[i] = (Float.intBitsToFloat(vertices[i * 8 + 5]) - texture.getV0()) / (texture.getV1() - texture.getV0()) * contents.height();
		}
		List<Vector3f> shown = List.of(corners);
		if (HAS_HOLES.computeIfAbsent(contents, Corners::holes)) {
			for (Vector3f corner : corners) snap(corner, contents.width(), contents.height());
			shown = split(corners, us, vs, (x, y) -> shows(contents, x, y));
		}
		// split before posing, shared corners have to come out as identical floats
		for (Vector3f corner : shown) drawn.add(pose.pose().transformPosition(corner));
	}

	// fixItemModelSeams nudges side quads outward, snap them back onto the front face
	static void snap(Vector3f corner, int width, int height) {
		corner.x = (float) Math.round(corner.x * width) / width;
		corner.y = (float) Math.round(corner.y * height) / height;
	}

	private static boolean holes(SpriteContents contents) {
		for (int x = 0; x < contents.width(); x++) {
			for (int y = 0; y < contents.height(); y++) if (!shows(contents, x, y)) return true;
		}
		return false;
	}

	// side quads of animated sprites are built from all frames
	private static boolean shows(SpriteContents contents, int x, int y) {
		return contents.getUniqueFrames().anyMatch(frame -> !contents.isTransparent(frame, x, y));
	}

	// FaceBakery shrinks the uvs a little
	static List<Vector3f> split(Vector3f[] corners, float[] us, float[] vs, BiPredicate<Integer, Integer> solid) {
		float minU = 99999, maxU = -99999, minV = 99999, maxV = -99999;
		for (int i = 0; i < 4; i++) {
			minU = Math.min(minU, us[i]);
			maxU = Math.max(maxU, us[i]);
			minV = Math.min(minV, vs[i]);
			maxV = Math.max(maxV, vs[i]);
		}
		for (float edge : new float[] {minU, maxU, minV, maxV}) {
			if (Math.abs(edge - Math.round(edge)) > 0.4F) return List.of(corners);
		}
		int x0 = Math.round(minU), x1 = Math.round(maxU), y0 = Math.round(minV), y1 = Math.round(maxV);
		Vector3f[][] grid = new Vector3f[2][2];
		int[] across = new int[4], down = new int[4];
		for (int i = 0; i < 4; i++) {
			across[i] = us[i] > (minU + maxU) / 2 ? 1 : 0;
			down[i] = vs[i] > (minV + maxV) / 2 ? 1 : 0;
			grid[across[i]][down[i]] = corners[i];
		}
		List<Vector3f> pixels = new ArrayList<>();
		for (int y = y0; y < y1; y++) {
			for (int x = x0; x < x1; x++) {
				if (!solid.test(x, y)) continue;
				for (int i = 0; i < 4; i++) {
					float s = (float) (x + across[i] - x0) / (x1 - x0), t = (float) (y + down[i] - y0) / (y1 - y0);
					Vector3f top = new Vector3f(grid[0][0]).lerp(grid[1][0], s), bottom = new Vector3f(grid[0][1]).lerp(grid[1][1], s);
					pixels.add(top.lerp(bottom, t));
				}
			}
		}
		return pixels;
	}

	@Override
	public VertexConsumer setColor(int red, int green, int blue, int alpha) {
		return this;
	}

	@Override
	public VertexConsumer setUv(float u, float v) {
		return this;
	}

	@Override
	public VertexConsumer setUv1(int u, int v) {
		return this;
	}

	@Override
	public VertexConsumer setUv2(int u, int v) {
		return this;
	}

	@Override
	public VertexConsumer setNormal(float x, float y, float z) {
		return this;
	}
}
