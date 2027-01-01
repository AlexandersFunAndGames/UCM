package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.Constants;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.EffectLife;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ScreenEffects {
	public static final ResourceLocation ID = Constants.id("screen_effects");
	private static final String FOLDER = "textures/screen/";
	private static final ResourceLocation PLAIN = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
	private static final ResourceLocation VIGNETTE = Constants.id("textures/gui/vignette.png");
	private static final int MOST = 16;
	private final EffectStage stage;
	private final List<Shown> shown = new ArrayList<>();

	ScreenEffects(EffectStage stage) {
		this.stage = stage;
	}

	// ids as effect files write them, not cached since world packs can bring new ones
	public static List<ResourceLocation> textures() {
		return Minecraft.getInstance().getResourceManager().listResources("textures/screen", file -> file.getPath().endsWith(".png")).keySet().stream()
			.map(file -> file.withPath(path -> path.substring(FOLDER.length(), path.length() - ".png".length())))
			.sorted().toList();
	}

	Shown show(ResourceLocation effect, EffectFile.Screen layer, boolean held, int age, EffectLife life) {
		Shown next = new Shown(stage, effect, layer, held, texture(layer), age);
		next.start(life);
		shown.add(next);
		if (shown.size() > MOST) shown.removeFirst();
		return next;
	}

	private static ResourceLocation texture(EffectFile.Screen layer) {
		if (layer.look() == EffectFile.Screen.Look.VIGNETTE) return VIGNETTE;
		if (layer.texture() == null) return PLAIN;
		return layer.texture().withPath(path -> FOLDER + path + ".png");
	}

	List<Shown> shown() {
		return shown;
	}

	void tick() {
		shown.forEach(Shown::tick);
		shown.removeIf(Shown::over);
	}

	void clear() {
		shown.clear();
	}

	public static void draw(GuiGraphics graphics, DeltaTracker delta) {
		Minecraft minecraft = Minecraft.getInstance();
		// the vanilla camera overlays are gone with F1 too
		if (minecraft.options.hideGui || minecraft.getCameraEntity() != minecraft.player) return;
		EffectStage.GAME.screens.over(graphics, graphics.guiWidth(), graphics.guiHeight());
	}

	// from the corner the pose is at
	public void over(GuiGraphics graphics, int width, int height) {
		Minecraft minecraft = Minecraft.getInstance();
		float scale = UCMClientConfig.SCREEN_EFFECTS.get().floatValue();
		for (Shown next : shown) {
			EffectFile.Screen layer = next.layer;
			float strength = next.amount() * scale;
			if (strength <= 0 || layer.look().post() || layer.look() == EffectFile.Screen.Look.FLASH && !UCMClientConfig.HIT_FLASH.get()) continue;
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

	static final class Shown extends FadedLayer<EffectFile.Screen> {
		final ResourceLocation effect;
		private final ResourceLocation texture;
		// what a pack shader's formulas say this tick
		final Map<String, Float> inputs = new HashMap<>();

		private Shown(EffectStage stage, ResourceLocation effect, EffectFile.Screen layer, boolean held, ResourceLocation texture, int age) {
			super(stage, layer, held, age);
			this.effect = effect;
			this.texture = texture;
		}

		@Override
		void read(EffectLife life) {
			super.read(life);
			layer.inputs().forEach((name, formula) -> inputs.put(name, life.get(formula)));
		}
	}
}
