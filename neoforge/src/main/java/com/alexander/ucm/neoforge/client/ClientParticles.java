package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.particle.ParticleFile;
import com.alexander.ucm.script.CustomParticle;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public final class ClientParticles {
	// 200 particles that each end in 200 more would freeze the game
	private static final int MOST_CHILDREN = 2000;

	private static Map<ResourceLocation, ParticleFile> particles = Map.of();
	private static long childTick;
	private static int children;

	public static void load(Map<ResourceLocation, String> sent) {
		Map<ResourceLocation, JsonElement> files = new HashMap<>();
		sent.forEach((file, text) -> files.put(file, JsonParser.parseString(text)));
		particles = ParticleFile.load(files, file -> new Parser(file, new ArrayList<>()));
	}

	public static void reset() {
		particles = Map.of();
	}

	public static Map<ResourceLocation, ParticleFile> loaded() {
		return particles;
	}

	public static void spawn(CustomParticle sent) {
		ParticleFile file = particles.get(sent.particle());
		if (file == null) return;
		ClientLevel level = Minecraft.getInstance().level;
		Entity followed = null;
		if (sent.follow() != CustomParticle.NO_FOLLOW) {
			followed = level.getEntity(sent.follow());
			if (followed == null) return;
		}
		Vec3 at = followed == null ? sent.at() : followed.position().add(sent.at());
		spawn(level, file, at, sent, followed);
	}

	// from another particle, so what the block sent goes on
	static void spawnChild(ClientLevel level, ResourceLocation id, Vec3 at, int count, boolean force, Map<String, Float> values) {
		ParticleFile file = particles.get(id);
		if (file == null) return;
		if (childTick != level.getGameTime()) children = 0;
		childTick = level.getGameTime();
		int left = Math.min(count, MOST_CHILDREN - children);
		children += left;
		spawn(level, file, at, new CustomParticle(id, at, left, Vec3.ZERO, Vec3.ZERO, CustomParticle.NO_FOLLOW, force, values), null);
	}

	private static void spawn(ClientLevel level, ParticleFile file, Vec3 at, CustomParticle sent, @Nullable Entity followed) {
		Minecraft minecraft = Minecraft.getInstance();
		TextureAtlas atlas = (TextureAtlas) minecraft.getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES);
		TextureAtlasSprite sprite = atlas.getSprite(file.texture());
		RandomSource random = level.random;
		ParticleStatus status = minecraft.options.particles().get();
		Vec3 spread = sent.spread();
		for (int i = 0; i < sent.count(); i++) {
			if (!sent.force() && (status == ParticleStatus.MINIMAL || status == ParticleStatus.DECREASED && random.nextInt(3) == 0)) continue;
			Vec3 pos = at.add(random.nextGaussian() * spread.x, random.nextGaussian() * spread.y, random.nextGaussian() * spread.z);
			minecraft.particleEngine.add(new CustomTextureParticle(level, pos, file, sent, sprite, followed));
		}
	}

	private ClientParticles() {
	}
}
