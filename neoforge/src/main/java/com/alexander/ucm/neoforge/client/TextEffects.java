package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.EffectLife;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class TextEffects {
	private static final int REACH = 64;
	private static final int MOST = 128;
	// seconds the pop takes
	private static final float POP = 0.2F;
	private static final List<Shown> shown = new ArrayList<>();

	static void show(EffectFile.Text layer, Vec3 from, EffectLife life) {
		Minecraft minecraft = Minecraft.getInstance();
		Vec3 at = from.add(life.get(layer.offset()));
		if (!UCMClientConfig.TEXT_EFFECTS.get() || at.distanceToSqr(minecraft.gameRenderer.getMainCamera().getPosition()) > REACH * REACH) return;
		RandomSource random = minecraft.level.random;
		at = at.add(new Vec3(random.nextFloat() * 2 - 1, random.nextFloat() * 2 - 1, random.nextFloat() * 2 - 1).scale(layer.spread()));
		FormattedCharSequence text = text(layer, life).getVisualOrderText();
		shown.add(new Shown(layer, at, text, minecraft.font.width(text)));
		if (shown.size() > MOST) shown.removeFirst();
	}

	// a typed text like "+%s% crit" isn't a format string
	private static Component text(EffectFile.Text layer, EffectLife life) {
		if (layer.number() == null) return Component.translatable(layer.text());
		// rounded first, so it never shows -0
		double scale = Math.pow(10, layer.decimals());
		String number = String.format(Locale.ROOT, "%." + layer.decimals() + "f", Math.round(life.get(layer.number()) * scale) / scale);
		return Language.getInstance().has(layer.text()) ? Component.translatable(layer.text(), number)
			: Component.literal(layer.text().replace("%s", number));
	}

	static void tick() {
		if (!UCMClientConfig.TEXT_EFFECTS.get()) clear();
		shown.removeIf(next -> ++next.age > Mth.ceil((next.layer.length() + next.layer.fadeOut()) * 20));
	}

	static void clear() {
		shown.clear();
	}

	public static void draw(RenderLevelStageEvent event) {
		if (shown.isEmpty()) return;
		Minecraft minecraft = Minecraft.getInstance();
		MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
		Camera camera = event.getCamera();
		float partial = minecraft.getTimer().getGameTimeDeltaPartialTick(false);
		PoseStack pose = event.getPoseStack();
		// see through types leave the depth test as it is, particles leave it on
		RenderSystem.disableDepthTest();
		for (Shown next : shown) {
			EffectFile.Text layer = next.layer;
			float seconds = (next.age + partial) / 20, faded = seconds - layer.length();
			int alpha = faded <= 0 ? 255 : (int) (255 * Mth.clamp(1 - faded / layer.fadeOut(), 0, 1));
			// the font draws nearly clear colors as solid
			if (alpha < 4) continue;
			float scale = layer.size() / minecraft.font.lineHeight * (layer.pop() ? pop(seconds / POP) : 1);
			Vec3 at = next.at.subtract(camera.getPosition());
			pose.pushPose();
			pose.translate(at.x, at.y + layer.rise() * seconds, at.z);
			pose.mulPose(camera.rotation());
			pose.scale(scale, -scale, scale);
			minecraft.font.drawInBatch(next.text, -next.width / 2F, -minecraft.font.lineHeight / 2F, FastColor.ARGB32.color(alpha, layer.color()),
				layer.shadow(), pose.last().pose(), buffers, layer.throughWalls() ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL, 0,
				LightTexture.FULL_BRIGHT);
			pose.popPose();
		}
		buffers.endBatch();
		RenderSystem.enableDepthTest();
	}

	// from half size, a little past full and back
	private static float pop(float part) {
		if (part >= 1) return 1;
		float left = part - 1;
		return 0.5F + 0.5F * (1 + 2.70158F * left * left * left + 1.70158F * left * left);
	}

	private static final class Shown {
		private final EffectFile.Text layer;
		private final Vec3 at;
		private final FormattedCharSequence text;
		private final int width;
		private int age;

		private Shown(EffectFile.Text layer, Vec3 at, FormattedCharSequence text, int width) {
			this.layer = layer;
			this.at = at;
			this.text = text;
			this.width = width;
		}
	}

	private TextEffects() {
	}
}
