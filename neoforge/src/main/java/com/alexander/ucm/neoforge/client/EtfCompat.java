package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.mixin.BufferBuilderAccessor;
import com.alexander.ucm.mixin.VertexMultiConsumerAccessor;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import traben.entity_texture_features.features.texture_handlers.ETFTexture;
import traben.entity_texture_features.utils.ETFVertexConsumer;
import traben.entity_texture_features.utils.URenderTypeToVertexConsumer;

import javax.annotation.Nullable;
import java.util.function.UnaryOperator;

// etf skips consumers it doesn't know, and only swaps an ended builder for a new one when nothing wraps it
final class EtfCompat implements VertexConsumer, ETFVertexConsumer {
	private final MultiBufferSource source;
	private final RenderType type;
	private final UnaryOperator<VertexConsumer> look;
	private final UnaryOperator<MultiBufferSource> passes;
	private VertexConsumer buffer, out;

	private EtfCompat(MultiBufferSource source, RenderType type, VertexConsumer buffer, UnaryOperator<VertexConsumer> look,
		UnaryOperator<MultiBufferSource> passes) {
		this.source = source;
		this.type = type;
		this.look = look;
		this.passes = passes;
		this.buffer = buffer;
		out = look.apply(buffer);
	}

	// emf draws nothing for an etf consumer without a provider, like when another mod wrapped the buffer
	static VertexConsumer wrap(MultiBufferSource source, RenderType type, VertexConsumer buffer, UnaryOperator<VertexConsumer> look,
		UnaryOperator<MultiBufferSource> passes) {
		if (buffer instanceof ETFVertexConsumer etf && etf.etf$getProvider() != null) return new EtfCompat(source, type, buffer, look, passes);
		return look.apply(buffer);
	}

	@Override
	public VertexConsumer addVertex(float x, float y, float z) {
		// emissive passes and emf textures end our builder in the middle of a model
		if (ended(buffer)) {
			buffer = source.getBuffer(type);
			out = look.apply(buffer);
		}
		out.addVertex(x, y, z);
		return this;
	}

	@Override
	public VertexConsumer setColor(int red, int green, int blue, int alpha) {
		out.setColor(red, green, blue, alpha);
		return this;
	}

	@Override
	public VertexConsumer setUv(float u, float v) {
		out.setUv(u, v);
		return this;
	}

	@Override
	public VertexConsumer setUv1(int u, int v) {
		out.setUv1(u, v);
		return this;
	}

	@Override
	public VertexConsumer setUv2(int block, int sky) {
		out.setUv2(block, sky);
		return this;
	}

	@Override
	public VertexConsumer setNormal(float x, float y, float z) {
		out.setNormal(x, y, z);
		return this;
	}

	@Override
	public VertexConsumer misc(VertexFormatElement element, int... values) {
		out.misc(element, values);
		return this;
	}

	@Override
	@Nullable
	public ETFTexture etf$getETFTexture() {
		return buffer instanceof ETFVertexConsumer etf ? etf.etf$getETFTexture() : null;
	}

	@Override
	@Nullable
	public URenderTypeToVertexConsumer etf$getProvider() {
		if (!(buffer instanceof ETFVertexConsumer etf)) return null;
		URenderTypeToVertexConsumer provider = etf.etf$getProvider();
		return provider == null ? null : new URenderTypeToVertexConsumer(passes.apply(provider.delegate));
	}

	@Override
	@Nullable
	public RenderType etf$getRenderLayer() {
		return buffer instanceof ETFVertexConsumer etf ? etf.etf$getRenderLayer() : null;
	}

	// the game's builder already has all of it
	@Override
	public void etf$initETFVertexConsumer(URenderTypeToVertexConsumer provider, RenderType renderLayer) {
	}

	private static boolean ended(VertexConsumer consumer) {
		if (consumer instanceof BufferBuilderAccessor builder) return !builder.ucm$building();
		// glowing outlines pair their own consumer with the builder
		return consumer instanceof VertexMultiConsumerAccessor pair && ended(pair.ucm$second());
	}
}
