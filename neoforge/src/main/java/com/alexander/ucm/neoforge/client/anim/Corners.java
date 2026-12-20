package com.alexander.ucm.neoforge.client.anim;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

import java.util.List;

public record Corners(List<Vector3f> drawn) implements VertexConsumer {
	@Override
	public VertexConsumer addVertex(float x, float y, float z) {
		drawn.add(new Vector3f(x, y, z));
		return this;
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
