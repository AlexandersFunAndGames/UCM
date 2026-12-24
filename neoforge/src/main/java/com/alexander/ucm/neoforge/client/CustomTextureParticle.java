package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.script.CustomParticle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

public class CustomTextureParticle extends TextureSheetParticle {
	private static final double FASTEST = CustomParticle.MAX_SPEED / 10;
	private final CustomParticle look;
	@Nullable
	private final Entity followed;
	private Vec3 followedAt = Vec3.ZERO;
	private final int frames;
	private final boolean tall;
	private final double keep;
	private int frame;

	private CustomTextureParticle(ClientLevel level, Vec3 pos, CustomParticle look, TextureAtlasSprite sprite, @Nullable Entity followed) {
		super(level, pos.x, pos.y, pos.z);
		this.look = look;
		this.followed = followed;
		if (followed != null) followedAt = followed.position();
		setSprite(sprite);
		int width = sprite.contents().width(), height = sprite.contents().height();
		tall = height > width;
		int longer = Math.max(width, height), shorter = Math.min(width, height);
		frames = longer % shorter == 0 ? longer / shorter : 1;

		Vec3 extra = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize().scale(random.nextDouble() * look.speedSpread());
		Vec3 motion = look.motion().add(extra).scale(1.0 / 20);
		xd = motion.x;
		yd = motion.y;
		zd = motion.z;
		keep = Math.pow(1 - look.drag(), 1.0 / 20);
		hasPhysics = look.collide();
		float seconds = look.lifetime() + (random.nextFloat() * 2 - 1) * look.lifetimeSpread();
		lifetime = Math.round(Mth.clamp(seconds, 0, CustomParticle.MAX_LIFETIME) * 20);
		fade();
	}

	public static void spawn(CustomParticle look) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		Entity followed = null;
		if (look.follow() != CustomParticle.NO_FOLLOW) {
			followed = level.getEntity(look.follow());
			if (followed == null) return;
		}
		TextureAtlas atlas = (TextureAtlas) minecraft.getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES);
		TextureAtlasSprite sprite = atlas.getSprite(look.texture());
		Vec3 at = followed == null ? look.at() : followed.position().add(look.at());
		RandomSource random = level.random;
		ParticleStatus status = minecraft.options.particles().get();
		for (int i = 0; i < look.count(); i++) {
			if (!look.force() && (status == ParticleStatus.MINIMAL || status == ParticleStatus.DECREASED && random.nextInt(3) == 0)) continue;
			Vec3 pos = at.add(random.nextGaussian() * look.spread().x, random.nextGaussian() * look.spread().y, random.nextGaussian() * look.spread().z);
			minecraft.particleEngine.add(new CustomTextureParticle(level, pos, look, sprite, followed));
		}
	}

	@Override
	public void tick() {
		xo = x;
		yo = y;
		zo = z;
		oRoll = roll;
		if (age++ >= lifetime || followed != null && followed.isRemoved()) {
			remove();
			return;
		}
		double oldX = xd, oldY = yd, oldZ = zd;
		xd *= keep;
		// gravity is capped at the max start speed, long falls with collide get expensive
		yd = Mth.clamp(yd * keep - look.gravity() / 400, -FASTEST, FASTEST);
		zd *= keep;
		// average of old and new speed, so gravity lands where the formula says
		Vec3 step = new Vec3((oldX + xd) / 2, (oldY + yd) / 2, (oldZ + zd) / 2);
		if (followed != null) {
			step = step.add(followed.position().subtract(followedAt));
			followedAt = followed.position();
		}
		move(step.x, step.y, step.z);
		roll += look.spin() * Mth.DEG_TO_RAD / 20;
		fade();
	}

	private void fade() {
		float t = lifetime == 0 ? 0 : (float) age / lifetime;
		Vec3 color = look.color().lerp(look.colorEnd(), t);
		setColor((float) color.x, (float) color.y, (float) color.z);
		alpha = Mth.lerp(t, look.opacity(), look.opacityEnd());
		frame = Math.min(frames - 1, (int) (age / (look.frameTime() * 20) + 1.0E-4F));
	}

	@Override
	public float getQuadSize(float partialTick) {
		float t = lifetime == 0 ? 0 : Math.min(1, (age + partialTick) / lifetime);
		// the quad size is half the width
		return Mth.lerp(t, look.size(), look.sizeEnd()) / 2;
	}

	@Override
	protected float getU0() {
		return tall || frames == 1 ? sprite.getU0() : sprite.getU((float) frame / frames);
	}

	@Override
	protected float getU1() {
		return tall || frames == 1 ? sprite.getU1() : sprite.getU((float) (frame + 1) / frames);
	}

	@Override
	protected float getV0() {
		return tall ? sprite.getV((float) frame / frames) : sprite.getV0();
	}

	@Override
	protected float getV1() {
		return tall ? sprite.getV((float) (frame + 1) / frames) : sprite.getV1();
	}

	@Override
	protected int getLightColor(float partialTick) {
		return look.glow() ? LightTexture.FULL_BRIGHT : super.getLightColor(partialTick);
	}

	@Override
	public ParticleRenderType getRenderType() {
		return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
	}
}
