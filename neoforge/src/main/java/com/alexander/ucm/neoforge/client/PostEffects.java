package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.Constants;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.PostLooks;
import com.alexander.ucm.mixin.PostChainAccessor;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.google.gson.JsonSyntaxException;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class PostEffects {
	private static final String PACKS = "shaders/post/ucm/";
	private static final PostEffects GAME = new PostEffects(), VIEW = new PostEffects();
	// a copy of the part of a screen that VIEW works on
	@Nullable
	private static RenderTarget part;
	// a chain that did not load stays here as null
	private final Map<ResourceLocation, PostChain> chains = new HashMap<>();
	private int width, height;

	// ids as effect files write them, packs can bring new ones any time
	public static List<ResourceLocation> shaders() {
		return Minecraft.getInstance().getResourceManager().listResources("shaders/post/ucm", file -> file.getPath().endsWith(".json")).keySet().stream()
			.map(file -> file.withPath(path -> path.substring(PACKS.length(), path.length() - ".json".length())))
			.sorted().toList();
	}

	public static void draw(DeltaTracker delta) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.getCameraEntity() != minecraft.player) return;
		List<PostLooks.Running<ScreenEffects.Shown>> picked = picked(EffectStage.GAME);
		if (!picked.isEmpty()) GAME.process(picked, minecraft.getMainRenderTarget(), delta.getGameTimeDeltaTicks());
	}

	// only on a part of a screen, from its lower left corner in pixels
	public static void view(EffectStage stage, RenderTarget screen, int x, int y, int width, int height) {
		List<PostLooks.Running<ScreenEffects.Shown>> picked = picked(stage);
		if (picked.isEmpty()) return;
		if (part == null) part = new TextureTarget(width, height, true, Minecraft.ON_OSX);
		else if (part.width != width || part.height != height) part.resize(width, height, Minecraft.ON_OSX);
		boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
		GlStateManager._disableScissorTest();
		copy(screen, x, y, part, 0, 0, width, height);
		VIEW.process(picked, part, Minecraft.getInstance().getTimer().getGameTimeDeltaTicks());
		copy(part, 0, 0, screen, x, y, width, height);
		screen.bindWrite(true);
		if (scissor) GlStateManager._enableScissorTest();
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
	}

	private static void copy(RenderTarget from, int fromX, int fromY, RenderTarget to, int toX, int toY, int width, int height) {
		GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from.frameBufferId);
		GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, to.frameBufferId);
		GlStateManager._glBlitFrameBuffer(fromX, fromY, fromX + width, fromY + height, toX, toY, toX + width, toY + height,
			GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
	}

	private static List<PostLooks.Running<ScreenEffects.Shown>> picked(EffectStage stage) {
		if (stage.screens.shown().isEmpty() || !UCMClientConfig.POST_EFFECTS.get()) return List.of();
		float scale = UCMClientConfig.SCREEN_EFFECTS.get().floatValue();
		List<PostLooks.Running<ScreenEffects.Shown>> running = new ArrayList<>();
		for (ScreenEffects.Shown next : stage.screens.shown()) {
			running.add(new PostLooks.Running<>(next.layer, next.amount() * scale, next));
		}
		return PostLooks.pick(running);
	}

	private void process(List<PostLooks.Running<ScreenEffects.Shown>> picked, RenderTarget target, float ticks) {
		if (target.width != width || target.height != height) {
			width = target.width;
			height = target.height;
			for (PostChain chain : chains.values()) {
				if (chain != null) chain.resize(width, height);
			}
		}
		RenderSystem.disableBlend();
		RenderSystem.disableDepthTest();
		RenderSystem.resetTextureMatrix();
		for (PostLooks.Running<ScreenEffects.Shown> next : picked) {
			PostChain chain = chain(next, target);
			if (chain == null) continue;
			set(chain, next);
			chain.process(ticks);
		}
	}

	private PostChain chain(PostLooks.Running<ScreenEffects.Shown> next, RenderTarget target) {
		EffectFile.Screen layer = next.layer();
		ResourceLocation id = layer.look() == EffectFile.Screen.Look.SHADER
			? layer.shader().withPath(path -> PACKS + path + ".json")
			: Constants.id("shaders/post/" + layer.look().name().toLowerCase(Locale.ROOT) + ".json");
		if (chains.containsKey(id)) return chains.get(id);
		Minecraft minecraft = Minecraft.getInstance();
		PostChain chain = null;
		try {
			chain = new PostChain(minecraft.getTextureManager(), minecraft.getResourceManager(), target, id);
			// the passes have no projection before the first resize
			chain.resize(width, height);
		} catch (IOException | JsonSyntaxException e) {
			Constants.LOGGER.error("Effect {} could not load the screen shader {}", next.source().effect, id, e);
		}
		chains.put(id, chain);
		return chain;
	}

	private void set(PostChain chain, PostLooks.Running<ScreenEffects.Shown> next) {
		EffectFile.Screen layer = next.layer();
		float amount = next.amount();
		float seconds = next.source().seconds();
		switch (layer.look()) {
			case BLUR -> chain.setUniform("Radius", layer.size() * amount * height);
			case RADIAL_BLUR -> {
				chain.setUniform("Amount", layer.size() * amount);
				chain.setUniform("CenterX", layer.center().x);
				// files count from the top, textures from the bottom
				chain.setUniform("CenterY", 1 - layer.center().y);
			}
			case COLOR_SPLIT -> chain.setUniform("Amount", layer.size() * amount);
			case DISTORT -> {
				chain.setUniform("Amount", layer.size() * amount);
				chain.setUniform("Phase", seconds * layer.speed());
			}
			case SHADER -> {
				next.source().inputs.forEach((name, value) -> setFloat(chain, name, value));
				setFloat(chain, "Strength", amount);
				setFloat(chain, "UcmTime", seconds);
			}
			default -> chain.setUniform("Amount", amount);
		}
	}

	// packs name these as they like, and set(float) crashes on an int or only fills part of a vector
	private static void setFloat(PostChain chain, String name, float value) {
		for (PostPass pass : ((PostChainAccessor) chain).ucm$getPasses()) {
			Uniform uniform = pass.getEffect().getUniform(name);
			if (uniform != null && uniform.getType() == Uniform.UT_FLOAT1) uniform.set(value);
		}
	}

	// the broken ones stay, so they don't get loaded again in the next level
	static void close() {
		GAME.closeChains();
		VIEW.closeChains();
		if (part != null) part.destroyBuffers();
		part = null;
	}

	private void closeChains() {
		chains.values().removeIf(chain -> {
			if (chain == null) return false;
			chain.close();
			return true;
		});
	}

	public static void reload(RegisterClientReloadListenersEvent event) {
		event.registerReloadListener((ResourceManagerReloadListener) manager -> {
			close();
			GAME.chains.clear();
			VIEW.chains.clear();
		});
	}

	private PostEffects() {
	}
}
