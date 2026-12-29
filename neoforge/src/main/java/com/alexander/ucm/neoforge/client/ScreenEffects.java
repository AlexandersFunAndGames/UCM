package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.Constants;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

public final class ScreenEffects {
	public static final ResourceLocation ID = Constants.id("screen_effects");
	private static final String FOLDER = "textures/screen/";
	private static final ResourceLocation PLAIN = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
	private static final ResourceLocation VIGNETTE = Constants.id("textures/gui/vignette.png");
	private static final int MOST = 16;
	private static final List<Shown> shown = new ArrayList<>();

	// ids as effect files write them, not cached since world packs can bring new ones
	public static List<ResourceLocation> textures() {
		return Minecraft.getInstance().getResourceManager().listResources("textures/screen", file -> file.getPath().endsWith(".png")).keySet().stream()
			.map(file -> file.withPath(path -> path.substring(FOLDER.length(), path.length() - ".png".length())))
			.sorted().toList();
	}

	static Shown show(EffectFile.Screen layer, boolean held, int age, float strength) {
		Shown next = new Shown(layer, held, texture(layer), age);
		next.strength(strength);
		next.last = next.now;
		shown.add(next);
		if (shown.size() > MOST) shown.removeFirst();
		return next;
	}

	private static ResourceLocation texture(EffectFile.Screen layer) {
		if (layer.look() == EffectFile.Screen.Look.VIGNETTE) return VIGNETTE;
		if (layer.texture() == null) return PLAIN;
		return layer.texture().withPath(path -> FOLDER + path + ".png");
	}

	static void tick() {
		for (Shown next : shown) next.tick();
		shown.removeIf(Shown::over);
	}

	static void clear() {
		shown.clear();
	}

	public static void draw(GuiGraphics graphics, DeltaTracker delta) {
		Minecraft minecraft = Minecraft.getInstance();
		// the vanilla camera overlays are gone with F1 too
		if (shown.isEmpty() || minecraft.options.hideGui || minecraft.getCameraEntity() != minecraft.player) return;
		float scale = UCMClientConfig.SCREEN_EFFECTS.get().floatValue(), partial = delta.getGameTimeDeltaPartialTick(false);
		int width = graphics.guiWidth(), height = graphics.guiHeight();
		for (Shown next : shown) {
			EffectFile.Screen layer = next.layer;
			float strength = Mth.lerp(partial, next.last, next.now) * scale;
			if (strength <= 0 || layer.look() == EffectFile.Screen.Look.FLASH && !UCMClientConfig.HIT_FLASH.get()) continue;
			int color = FastColor.ARGB32.opaque(layer.color());
			if (layer.look() == EffectFile.Screen.Look.BARS) {
				int bar = Math.round(layer.size() * strength * height);
				graphics.fill(0, 0, width, bar, color);
				graphics.fill(0, height - bar, width, height, color);
			} else if (minecraft.getTextureManager().getTexture(next.texture) != MissingTextureAtlasSprite.getTexture()) {
				RenderSystem.disableDepthTest();
				RenderSystem.depthMask(false);
				RenderSystem.enableBlend();
				if (layer.blend() == EffectFile.Blend.ADD) RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
				else RenderSystem.defaultBlendFunc();
				graphics.setColor(FastColor.ARGB32.red(color) / 255F, FastColor.ARGB32.green(color) / 255F,
					FastColor.ARGB32.blue(color) / 255F, strength);
				graphics.blit(next.texture, 0, 0, 0, 0, 0, width, height, width, height);
				graphics.setColor(1, 1, 1, 1);
				RenderSystem.defaultBlendFunc();
				RenderSystem.disableBlend();
				RenderSystem.depthMask(true);
				RenderSystem.enableDepthTest();
			}
		}
	}

	static final class Shown {
		private final EffectFile.Screen layer;
		private final boolean held;
		private final ResourceLocation texture;
		private int age;
		private int stoppedAt = -1;
		private float strength, last, now;

		private Shown(EffectFile.Screen layer, boolean held, ResourceLocation texture, int age) {
			this.layer = layer;
			this.held = held;
			this.texture = texture;
			this.age = age;
		}

		EffectFile.Screen layer() {
			return layer;
		}

		void strength(float strength) {
			this.strength = strength;
			now = value();
		}

		// it fades out on its own from here
		void stop() {
			if (stoppedAt < 0) stoppedAt = age;
		}

		private void tick() {
			age++;
			last = now;
			now = value();
		}

		private float value() {
			return layer.envelope(age / 20F, held, stoppedAt < 0 ? Float.POSITIVE_INFINITY : stoppedAt / 20F) * strength;
		}

		// one tick past the end, the last frames still fade to 0
		private boolean over() {
			int end = held && layer.length() == 0 ? Integer.MAX_VALUE : Mth.ceil((layer.fadeIn() + layer.length() + layer.fadeOut()) * 20);
			if (stoppedAt >= 0) end = Math.min(end, stoppedAt + Mth.ceil(layer.fadeOut() * 20));
			return age > end;
		}
	}

	private ScreenEffects() {
	}
}
