package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.effect.EffectFile;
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
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;

// vanilla only ever reads rows 3 and 10 of the overlay texture, flashes and tints put their colors in the others
public final class HitFlash {
	// the armor shader has no overlay
	public static final Map<RenderType, ResourceLocation> ARMOR = new ConcurrentHashMap<>();
	// a plain and a hurt row for every 16 colors
	private static final int[] ROWS = {15, 14, 13, 12, 11, 9, 8, 7, 6, 5, 4, 2, 1, 0};
	private static final int COLUMNS = 16, COLORS = ROWS.length / 2 * COLUMNS;
	private static final Map<Entity, Flash> FLASHES = new HashMap<>();
	private static final Map<Entity, Overlay> OVERLAYS = new IdentityHashMap<>();
	// held items keep their own colors
	public static boolean drawingItem;

	static void start(Entity entity, int color, float strength, float ticks) {
		FLASHES.put(entity, new Flash(FastColor.ABGR32.fromArgb32(color), strength, HitFeel.now(), ticks));
	}

	// 0 once it's over
	public static float strength(Entity entity) {
		Flash flash = FLASHES.get(entity);
		return flash == null ? 0 : flash.left(HitFeel.now());
	}

	public static void frame(RenderFrameEvent.Pre event) {
		OVERLAYS.clear();
		if (FLASHES.isEmpty() && EntityLooks.entities().isEmpty()) return;
		double now = HitFeel.now();
		FLASHES.values().removeIf(flash -> flash.left(now) <= 0);
		Set<Entity> colored = Collections.newSetFromMap(new IdentityHashMap<>());
		colored.addAll(EntityLooks.entities());
		colored.addAll(FLASHES.keySet());
		DynamicTexture overlay = ((OverlayTextureAccessor) Minecraft.getInstance().gameRenderer.overlayTexture()).ucm$texture();
		NativeImage pixels = overlay.getPixels();
		int vanillaHurt = pixels.getPixelRGBA(0, OverlayTexture.RED_OVERLAY_V);
		// mobs with the same color share a slot
		Map<Long, Integer> slots = new HashMap<>();
		for (Entity entity : colored) {
			int plain = 0xFF000000, hurt = vanillaHurt;
			for (EntityLooks.Shown look : EntityLooks.of(entity)) {
				float amount = look.amount();
				if (look.layer().look() != EffectFile.EntityLook.Look.TINT || amount <= 0) continue;
				int color = FastColor.ABGR32.fromArgb32(look.layer().color());
				plain = over(plain, color, amount);
				hurt = over(hurt, color, amount);
			}
			Flash flash = FLASHES.get(entity);
			if (flash != null) {
				plain = over(plain, flash.color, flash.left(now));
				hurt = over(hurt, flash.color, flash.left(now));
			}
			if (plain == 0xFF000000) continue;
			long key = (long) plain << 32 | hurt & 0xFFFFFFFFL;
			Integer slot = slots.get(key);
			if (slot == null && slots.size() == COLORS) slot = closest(slots, plain);
			if (slot == null) {
				slot = slots.size();
				slots.put(key, slot);
				pixels.setPixelRGBA(slot % COLUMNS, ROWS[slot / COLUMNS * 2], plain);
				pixels.setPixelRGBA(slot % COLUMNS, ROWS[slot / COLUMNS * 2 + 1], hurt);
			}
			int light = flash == null ? 0 : LightTexture.pack(Math.round(15 * flash.left(now)), 0);
			OVERLAYS.put(entity, new Overlay(slot, light));
		}
		if (!slots.isEmpty()) overlay.upload();
	}

	// alpha is how much of the skin stays
	private static int over(int under, int color, float strength) {
		float skin = (1 - strength) * FastColor.ABGR32.alpha(under) / 255;
		int mixed = FastColor.ARGB32.lerp(strength / (1 - skin), under, color);
		return FastColor.ABGR32.color(Math.round(skin * 255), mixed);
	}

	// only with more than 112 colors at once, a near one won't show
	private static int closest(Map<Long, Integer> slots, int color) {
		return slots.entrySet().stream().min(Comparator.comparingInt(entry -> {
			int other = (int) (entry.getKey() >>> 32), difference = 0;
			for (int shift = 0; shift < 32; shift += 8) difference += Math.abs((other >>> shift & 255) - (color >>> shift & 255));
			return difference;
		})).orElseThrow().getValue();
	}

	public static MultiBufferSource tint(Entity entity, MultiBufferSource buffers) {
		Overlay overlay = OVERLAYS.get(entity);
		if (overlay == null) return buffers;
		// a dropped item is its own item
		return tint(overlay, entity instanceof LivingEntity, buffers);
	}

	private static MultiBufferSource tint(Overlay overlay, boolean holds, MultiBufferSource buffers) {
		return type -> {
			if (holds && drawingItem) return buffers.getBuffer(type);
			ResourceLocation armor = ARMOR.get(type);
			RenderType drawn = armor == null ? type : RenderType.entityCutoutNoCullZOffset(armor);
			VertexConsumer buffer = buffers.getBuffer(drawn);
			if (!type.format().contains(VertexFormatElement.UV1)) return buffer;
			if (!etf()) return new Tinted(buffer, overlay);
			// etf's emissive, glint and emf texture passes get tinted buffers too
			return EtfCompat.wrap(buffers, drawn, buffer, raw -> new Tinted(raw, overlay), passes -> tint(overlay, holds, passes));
		};
	}

	// for anything that pairs one of the game's buffers with its own
	static VertexConsumer keep(MultiBufferSource buffers, RenderType type, VertexConsumer buffer) {
		return etf() ? EtfCompat.wrap(buffers, type, buffer, UnaryOperator.identity(), UnaryOperator.identity()) : buffer;
	}

	private static boolean etf() {
		return ModList.get().isLoaded("entity_texture_features");
	}

	static void clear() {
		FLASHES.clear();
		OVERLAYS.clear();
	}

	private record Overlay(int slot, int light) {
	}

	private record Flash(int color, float strength, double start, float ticks) {
		private float left(double now) {
			// the client's time can go back after lag
			if (now < start - 1) return 0;
			return strength * Math.max(0, 1 - (float) Math.max(0, now - start) / ticks);
		}
	}

	private static final class Tinted extends VertexConsumerWrapper {
		private final int column, plain, hurt, light;

		private Tinted(VertexConsumer parent, Overlay overlay) {
			super(parent);
			column = overlay.slot % COLUMNS;
			plain = ROWS[overlay.slot / COLUMNS * 2];
			hurt = ROWS[overlay.slot / COLUMNS * 2 + 1];
			light = overlay.light;
		}

		private int row(int v) {
			return v == OverlayTexture.RED_OVERLAY_V ? hurt : plain;
		}

		// models come through here, split up it misses the buffer's fast path
		@Override
		public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int packedLight, float normalX, float normalY, float normalZ) {
			parent.addVertex(x, y, z, color, u, v, OverlayTexture.pack(column, row(overlay >>> 16)),
				Math.max(packedLight & 0xFFFF, light) | packedLight & 0xFFFF0000, normalX, normalY, normalZ);
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			return super.setUv1(column, row(v));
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
