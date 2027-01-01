package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.particle.ParticleFile;
import com.alexander.ucm.particle.ParticleFile.Collide;
import com.alexander.ucm.particle.ParticleFile.Face;
import com.alexander.ucm.particle.ParticleLife;
import com.alexander.ucm.script.CustomParticle;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.List;

public class CustomTextureParticle extends TextureSheetParticle {
	private static final double FASTEST = CustomParticle.MAX_SPEED / 10;
	// further than this in a tick is a teleport, colliding would check every block on the way
	private static final double TOO_FAR = 8;
	private static final float ROUNDING = 1.0E-4F, ABOVE_GROUND = 0.01F;

	private final EffectStage stage;
	private final ParticleFile file;
	private final CustomParticle sent;
	private final ParticleLife life;
	@Nullable
	private final Entity followed;
	private Vec3 followedAt = Vec3.ZERO;
	private final int frames;
	private final boolean tall, fades;
	private final float frameTime;
	private double keep;
	private Vec3 path = Vec3.ZERO, oldPath = Vec3.ZERO, way, oldWay;
	private float size, oldSize, nextTrail;
	private int frame;

	CustomTextureParticle(EffectStage stage, Vec3 pos, ParticleFile file, CustomParticle sent, TextureAtlasSprite sprite, @Nullable Entity followed) {
		super(stage.level(), pos.x, pos.y, pos.z);
		this.stage = stage;
		stage.seed(random);
		this.file = file;
		this.sent = sent;
		this.followed = followed;
		if (followed != null) followedAt = followed.position();
		setSprite(sprite);
		int width = sprite.contents().width(), height = sprite.contents().height();
		tall = height > width;
		int longer = Math.max(width, height), shorter = Math.min(width, height);
		frames = longer % shorter == 0 ? longer / shorter : 1;

		life = new ParticleLife(file, sent.values(), random);
		lifetime = life.ticks();
		fades = file.fades();
		frameTime = life.get(file.frameTime());
		Vec3 extra = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize()
			.scale(random.nextDouble() * life.get(file.speedSpread()));
		way = life.get(file.motion()).add(sent.motion()).add(extra).scale(1.0 / 20);
		xd = Mth.clamp(way.x, -FASTEST, FASTEST);
		yd = Mth.clamp(way.y, -FASTEST, FASTEST);
		zd = Mth.clamp(way.z, -FASTEST, FASTEST);
		oldWay = way;
		keep = keep();
		hasPhysics = file.collide() != Collide.NONE;
		if (file.trail() != null) nextTrail = life.get(file.trail().every());
		if (file.path() != null) oldPath = path = life.get(file.path());
		look();
		oldSize = size;
	}

	private double keep() {
		return Math.pow(1 - life.get(file.drag()), 1.0 / 20);
	}

	@Override
	public void tick() {
		xo = x;
		yo = y;
		zo = z;
		oRoll = roll;
		oldPath = path;
		oldWay = way;
		oldSize = size;
		if (age++ >= lifetime) {
			end();
			return;
		}
		if (followed != null && followed.isRemoved()) {
			remove();
			return;
		}
		life.age(age);
		if (travel()) {
			end();
			return;
		}
		if (file.path() != null) path = life.get(file.path());
		if (file.face() == Face.MOTION) {
			Vec3 moved = new Vec3(x - xo, y - yo, z - zo).add(path).subtract(oldPath);
			if (moved.lengthSqr() > ParticleLife.HIT * ParticleLife.HIT) way = moved;
		}
		roll += life.get(file.spin()) * Mth.DEG_TO_RAD / 20;
		if (fades) look();
		frame = Math.min(frames - 1, (int) (age / (frameTime * 20) + ROUNDING));
		if (file.trail() != null && age / 20F + ROUNDING >= nextTrail) {
			nextTrail += life.get(file.trail().every());
			spawn(file.trail().particle(), 1);
		}
	}

	// true when it hit something that ends it
	private boolean travel() {
		Vec3 old = new Vec3(xd, yd, zd), push = file.acceleration() == null ? Vec3.ZERO : life.get(file.acceleration());
		if (file.drag().formula() != null) keep = keep();
		// speed is capped at the max start speed, long falls with collide get expensive
		xd = Mth.clamp(xd * keep + push.x / 400, -FASTEST, FASTEST);
		yd = Mth.clamp(yd * keep + (push.y - life.get(file.gravity())) / 400, -FASTEST, FASTEST);
		zd = Mth.clamp(zd * keep + push.z / 400, -FASTEST, FASTEST);
		// average of old and new speed, so gravity lands where the formula says
		Vec3 step = old.add(xd, yd, zd).scale(0.5);
		if (followed != null) {
			Vec3 carried = followed.position().subtract(followedAt);
			followedAt = followed.position();
			if (carried.lengthSqr() < TOO_FAR * TOO_FAR) {
				step = step.add(carried);
			} else {
				setBoundingBox(getBoundingBox().move(carried));
				setLocationFromBoundingbox();
			}
		}
		if (file.collide() == Collide.NONE || file.collide() == Collide.STOP) {
			move(step.x, step.y, step.z);
			return false;
		}
		Vec3 moved = Entity.collideBoundingBox(null, step, getBoundingBox(), level, List.of());
		setBoundingBox(getBoundingBox().move(moved));
		setLocationFromBoundingbox();
		if (moved.distanceToSqr(step) <= ParticleLife.HIT * ParticleLife.HIT) return false;
		if (file.collide() == Collide.VANISH) return true;
		float bounciness = life.get(file.bounciness());
		xd = ParticleLife.bounce(old.x, xd, step.x, moved.x, bounciness);
		yd = ParticleLife.bounce(old.y, yd, step.y, moved.y, bounciness);
		zd = ParticleLife.bounce(old.z, zd, step.z, moved.z, bounciness);
		return false;
	}

	private void look() {
		Vec3 color = life.get(file.color(), file.colorEnd());
		setColor((float) color.x, (float) color.y, (float) color.z);
		alpha = life.get(file.opacity(), file.opacityEnd());
		size = life.get(file.size(), file.sizeEnd());
	}

	private void end() {
		remove();
		if (file.onEnd() != null) spawn(file.onEnd().particle(), Math.round(life.get(file.onEnd().count())));
	}

	private void spawn(ResourceLocation particle, int count) {
		ClientParticles.spawnChild(stage, particle, new Vec3(x, y, z).add(path), count, sent.force(), sent.values());
	}

	@Override
	public float getQuadSize(float partialTick) {
		// the quad size is half the width
		return Mth.lerp(partialTick, oldSize, size) / 2;
	}

	@Override
	public FacingCameraMode getFacingCameraMode() {
		return switch (file.face()) {
			case CAMERA -> FacingCameraMode.LOOKAT_XYZ;
			case MOTION -> this::alongWay;
			case GROUND -> (rotation, camera, partialTick) -> rotation.rotationX(-Mth.HALF_PI);
		};
	}

	// the top of the picture points ahead, the rest turns to the camera
	private void alongWay(Quaternionf rotation, Camera camera, float partialTick) {
		Vec3 pos = new Vec3(Mth.lerp(partialTick, xo, x), Mth.lerp(partialTick, yo, y), Mth.lerp(partialTick, zo, z)).add(oldPath.lerp(path, partialTick));
		Vector3f up = oldWay.lerp(way, partialTick).normalize().toVector3f();
		Vector3f right = up.cross(camera.getPosition().subtract(pos).toVector3f(), new Vector3f());
		if (right.lengthSquared() < ROUNDING) {
			rotation.set(camera.rotation());
			return;
		}
		right.normalize();
		rotation.setFromNormalized(new Matrix3f(right, up, right.cross(up, new Vector3f())));
	}

	@Override
	protected void renderRotatedQuad(VertexConsumer buffer, Quaternionf rotation, float x, float y, float z, float partialTick) {
		Vec3 offset = oldPath.lerp(path, partialTick);
		x += (float) offset.x;
		y += (float) offset.y;
		z += (float) offset.z;
		if (file.face() != Face.GROUND) {
			super.renderRotatedQuad(buffer, rotation, x, y, z, partialTick);
			return;
		}
		super.renderRotatedQuad(buffer, rotation, x, y + ABOVE_GROUND, z, partialTick);
		// back sides are culled
		super.renderRotatedQuad(buffer, rotation.rotateY(Mth.PI), x, y + ABOVE_GROUND, z, partialTick);
	}

	@Override
	public AABB getRenderBoundingBox(float partialTick) {
		return super.getRenderBoundingBox(partialTick).move(path);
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
		if (file.glow()) return LightTexture.FULL_BRIGHT;
		BlockPos shown = BlockPos.containing(x + path.x, y + path.y, z + path.z);
		return level.hasChunkAt(shown) ? LevelRenderer.getLightColor(level, shown) : 0;
	}

	@Override
	public ParticleRenderType getRenderType() {
		return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
	}
}
