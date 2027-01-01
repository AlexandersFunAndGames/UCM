package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.Constants;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.PostLooks;
import com.alexander.ucm.mixin.PostChainAccessor;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.google.gson.JsonSyntaxException;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class PostEffects {
	private static final String PACKS = "shaders/post/ucm/";
	// a chain that did not load stays here as null
	private static final Map<ResourceLocation, PostChain> chains = new HashMap<>();
	private static int width, height;

	// ids as effect files write them, packs can bring new ones any time
	public static List<ResourceLocation> shaders() {
		return Minecraft.getInstance().getResourceManager().listResources("shaders/post/ucm", file -> file.getPath().endsWith(".json")).keySet().stream()
			.map(file -> file.withPath(path -> path.substring(PACKS.length(), path.length() - ".json".length())))
			.sorted().toList();
	}

	public static void draw(DeltaTracker delta) {
		Minecraft minecraft = Minecraft.getInstance();
		if (EffectStage.GAME.screens.shown().isEmpty() || !UCMClientConfig.POST_EFFECTS.get() || minecraft.getCameraEntity() != minecraft.player) return;
		float scale = UCMClientConfig.SCREEN_EFFECTS.get().floatValue();
		List<PostLooks.Running<ScreenEffects.Shown>> running = new ArrayList<>();
		for (ScreenEffects.Shown next : EffectStage.GAME.screens.shown()) {
			running.add(new PostLooks.Running<>(next.layer, next.amount() * scale, next));
		}
		List<PostLooks.Running<ScreenEffects.Shown>> picked = PostLooks.pick(running);
		if (picked.isEmpty()) return;
		RenderTarget main = minecraft.getMainRenderTarget();
		if (main.width != width || main.height != height) {
			width = main.width;
			height = main.height;
			for (PostChain chain : chains.values()) {
				if (chain != null) chain.resize(width, height);
			}
		}
		RenderSystem.disableBlend();
		RenderSystem.disableDepthTest();
		RenderSystem.resetTextureMatrix();
		for (PostLooks.Running<ScreenEffects.Shown> next : picked) {
			PostChain chain = chain(next);
			if (chain == null) continue;
			set(chain, next);
			chain.process(delta.getGameTimeDeltaTicks());
		}
	}

	private static PostChain chain(PostLooks.Running<ScreenEffects.Shown> next) {
		EffectFile.Screen layer = next.layer();
		ResourceLocation id = layer.look() == EffectFile.Screen.Look.SHADER
			? layer.shader().withPath(path -> PACKS + path + ".json")
			: Constants.id("shaders/post/" + layer.look().name().toLowerCase(Locale.ROOT) + ".json");
		if (chains.containsKey(id)) return chains.get(id);
		Minecraft minecraft = Minecraft.getInstance();
		PostChain chain = null;
		try {
			chain = new PostChain(minecraft.getTextureManager(), minecraft.getResourceManager(), minecraft.getMainRenderTarget(), id);
			// the passes have no projection before the first resize
			chain.resize(width, height);
		} catch (IOException | JsonSyntaxException e) {
			Constants.LOGGER.error("Effect {} could not load the screen shader {}", next.source().effect, id, e);
		}
		chains.put(id, chain);
		return chain;
	}

	private static void set(PostChain chain, PostLooks.Running<ScreenEffects.Shown> next) {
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
		chains.values().removeIf(chain -> {
			if (chain == null) return false;
			chain.close();
			return true;
		});
	}

	public static void reload(RegisterClientReloadListenersEvent event) {
		event.registerReloadListener((ResourceManagerReloadListener) manager -> {
			close();
			chains.clear();
		});
	}

	private PostEffects() {
	}
}
