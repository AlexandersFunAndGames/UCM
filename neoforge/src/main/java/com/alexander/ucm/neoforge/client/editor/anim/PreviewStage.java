package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.EffectStage;
import com.alexander.ucm.neoforge.client.HitFeel;
import com.lowdragmc.lowdraglib2.client.scene.ParticleManager;
import com.lowdragmc.lowdraglib2.utils.virtuallevel.DummyWorld;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// the animation preview as a place for effects, nothing in here reaches the game
final class PreviewStage extends EffectStage {
	private final DummyWorld floor;
	private final ClientLevel level;
	private final Playback playback;
	private final Entity subject;
	private final List<? extends Entity> targets;
	private final Player viewer;
	private final RandomSource random = RandomSource.create(1);
	final ParticleManager particles = new ParticleManager();
	Camera eye;
	private final Map<Integer, Crack> cracks = new HashMap<>();
	// of the tick after the last one
	float partial;
	// false for ticks that had their sounds and freezes already or never get them
	boolean live;

	PreviewStage(DummyWorld world, Playback playback, Entity subject, List<? extends Entity> targets, Player viewer) {
		this.floor = world;
		this.playback = playback;
		this.subject = subject;
		this.targets = targets;
		this.viewer = viewer;
		level = world.getAsClientWorld().get();
		particles.setLevel(world);
		claim();
	}

	// vanilla particles come in through the world, ldlib swaps its manager when the ground changes
	private void claim() {
		floor.setParticleManager(particles);
	}

	@Override
	public void tick() {
		claim();
		particles.tick();
		kicks.now = ticks() + 1;
		super.tick();
	}

	@Override
	protected ClientLevel level() {
		return level;
	}

	@Override
	protected Camera camera() {
		return eye;
	}

	@Override
	protected RandomSource random() {
		return random;
	}

	@Override
	protected float partialTick() {
		return partial;
	}

	@Override
	protected double now() {
		return ticks() + (double) partial;
	}

	@Override
	protected Player viewer() {
		return viewer;
	}

	@Override
	@Nullable
	protected Entity entity(int id) {
		if (subject.getId() == id) return subject;
		return targets.stream().filter(target -> target.getId() == id).findFirst().orElse(null);
	}

	@Override
	protected void add(Particle particle) {
		particles.addParticle(particle);
	}

	@Override
	protected void seed(RandomSource particle) {
		particle.setSeed(random.nextLong());
	}

	@Override
	protected boolean plays(SoundEvent sound, float volume, float pitch) {
		if (live) playback.sound(sound, volume, pitch);
		return true;
	}

	@Override
	protected void hitstop(EffectFile.Hitstop layer, @Nullable Entity anchor, @Nullable Entity source, float length) {
		// a target on its own would hold in game, the preview goes on then
		if (HitFeel.who(layer.who(), anchor, source).contains(subject)) freeze(Math.round(length * 20));
	}

	void freeze(int ticks) {
		if (live && playback.isPlaying() && UCMClientConfig.HIT_FREEZE.get()) playback.freeze(ticks);
	}

	@Override
	protected void crack(int breaker, BlockPos pos, int progress) {
		if (progress < 0) cracks.remove(breaker);
		else cracks.put(breaker, new Crack(pos, progress));
	}

	// everything here is drawn around the camera like in the level
	void drawCracks(Vec3 camera) {
		MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().crumblingBufferSource();
		for (Crack crack : cracks.values()) {
			PoseStack pose = new PoseStack();
			pose.translate(crack.pos.getX() - camera.x, crack.pos.getY() - camera.y, crack.pos.getZ() - camera.z);
			VertexConsumer buffer = new SheetedDecalTextureGenerator(buffers.getBuffer(ModelBakery.DESTROY_TYPES.get(crack.progress)), pose.last(), 1);
			Minecraft.getInstance().getBlockRenderer().renderBreakingTexture(level.getBlockState(crack.pos), crack.pos, level, pose, buffer, ModelData.EMPTY);
		}
		buffers.endBatch();
	}

	private record Crack(BlockPos pos, int progress) {
	}

	static final class Eye extends Camera {
		void look(Vector3f from, Vector3f at) {
			Vector3f way = at.sub(from, new Vector3f()).normalize();
			turn(from, (float) Math.toDegrees(Math.atan2(-way.x, way.z)), (float) Math.toDegrees(-Math.asin(way.y)), 0);
		}

		void turn(Vector3f from, float yaw, float pitch, float roll) {
			setPosition(from.x, from.y, from.z);
			setRotation(yaw, pitch, roll);
		}
	}
}
