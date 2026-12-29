package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.mixin.OverlayTextureAccessor;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// vanilla only ever reads rows 3 and 10 of the overlay texture, flashes put their color in two of the others
public final class HitFlash {
	// the armor shader has no overlay
	public static final Map<RenderType, ResourceLocation> ARMOR = new ConcurrentHashMap<>();
	private static final int SLOTS = 16, PLAIN_ROW = 15, HURT_ROW = 14;
	private static final Map<Entity, Flash> FLASHES = new HashMap<>();
	private static int made;

	static void start(Entity entity, int color, float strength, float ticks) {
		FLASHES.put(entity, new Flash(made++ % SLOTS, FastColor.ABGR32.fromArgb32(color), strength, HitFeel.now(), ticks));
	}

	// 0 once it's over
	public static float strength(Entity entity) {
		Flash flash = FLASHES.get(entity);
		return flash == null ? 0 : flash.left(HitFeel.now());
	}

	public static void frame(RenderFrameEvent.Pre event) {
		if (FLASHES.isEmpty()) return;
		double now = HitFeel.now();
		FLASHES.values().removeIf(flash -> flash.left(now) <= 0);
		DynamicTexture overlay = ((OverlayTextureAccessor) Minecraft.getInstance().gameRenderer.overlayTexture()).ucm$texture();
		NativeImage pixels = overlay.getPixels();
		int hurt = pixels.getPixelRGBA(0, OverlayTexture.RED_OVERLAY_V);
		for (Flash flash : FLASHES.values()) {
			pixels.setPixelRGBA(flash.slot, PLAIN_ROW, over(0xFF000000, flash.color, flash.left(now)));
			pixels.setPixelRGBA(flash.slot, HURT_ROW, over(hurt, flash.color, flash.left(now)));
		}
		overlay.upload();
	}

	// alpha is how much of the skin stays
	private static int over(int under, int color, float strength) {
		float skin = (1 - strength) * FastColor.ABGR32.alpha(under) / 255;
		int mixed = FastColor.ARGB32.lerp(strength / (1 - skin), under, color);
		return FastColor.ABGR32.color(Math.round(skin * 255), mixed);
	}

	public static MultiBufferSource tint(Entity entity, MultiBufferSource buffers) {
		Flash flash = FLASHES.get(entity);
		if (flash == null) return buffers;
		int light = LightTexture.pack(Math.round(15 * flash.left(HitFeel.now())), 0);
		return type -> {
			ResourceLocation armor = ARMOR.get(type);
			VertexConsumer buffer = buffers.getBuffer(armor == null ? type : RenderType.entityCutoutNoCullZOffset(armor));
			return type.format().contains(VertexFormatElement.UV1) ? new Tinted(buffer, flash.slot, light) : buffer;
		};
	}

	static void clear() {
		FLASHES.clear();
	}

	private record Flash(int slot, int color, float strength, double start, float ticks) {
		private float left(double now) {
			// the client's time can go back after lag
			if (now < start - 1) return 0;
			return strength * Math.max(0, 1 - (float) Math.max(0, now - start) / ticks);
		}
	}

	private static final class Tinted extends VertexConsumerWrapper {
		private final int slot, light;

		private Tinted(VertexConsumer parent, int slot, int light) {
			super(parent);
			this.slot = slot;
			this.light = light;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			return super.setUv1(slot, v == OverlayTexture.RED_OVERLAY_V ? HURT_ROW : PLAIN_ROW);
		}

		// a white flash at night would be gray
		@Override
		public VertexConsumer setUv2(int block, int sky) {
			return super.setUv2(Math.max(block, light), sky);
		}
	}

	private HitFlash() {
	}
}
