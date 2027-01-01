package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.Materials;
import com.alexander.ucm.move.Touch;
import com.alexander.ucm.neoforge.client.anim.AnchorPoints;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

// effects that run together and the place they run in
public abstract class EffectStage {
	public static final EffectStage GAME = new GameStage();
	// the one whose entities are being drawn, for everything hooked into the renderers
	public static EffectStage drawing = GAME;

	private static final int MOST_ONE_SHOTS = 256;
	final List<RunningEffect> running = new ArrayList<>();
	private final List<Waiting> waiting = new ArrayList<>();
	// what addon layers of one shots left to clean up
	private final List<Runnable> oneShots = new ArrayList<>();
	public final AnchorPoints anchors = new AnchorPoints();
	public final Trails trails = new Trails(this);
	public final WorldEffects world = new WorldEffects(this);
	public final TextEffects texts = new TextEffects(this);
	public final EntityLooks looks = new EntityLooks(this);
	public final HitFlash flashes = new HitFlash(this);
	public final ScreenEffects screens = new ScreenEffects(this);
	public final CameraKicks kicks = new CameraKicks();
	// own clock, the level's game time jumps when the server syncs it
	private int ticks;
	// particles that particles made this tick
	int children;

	protected EffectStage() {
	}

	protected abstract ClientLevel level();

	protected abstract Camera camera();

	protected abstract RandomSource random();

	protected abstract float partialTick();

	// in ticks, what hits and freezes count in
	protected abstract double now();

	// whose eyes it is seen with
	protected abstract Player viewer();

	@Nullable
	protected abstract Entity entity(int id);

	protected abstract void add(Particle particle);

	// true when the stage plays it itself, without the sound manager
	protected abstract boolean plays(SoundEvent sound, float volume, float pitch);

	// the preview seeds its particles, so a seek gives the same ones
	protected void seed(RandomSource particle) {
	}

	protected abstract void hitstop(EffectFile.Hitstop layer, @Nullable Entity anchor, @Nullable Entity source, float length);

	// -1 takes the crack off again
	protected abstract void crack(int breaker, BlockPos pos, int progress);

	// around whatever draws entities, what it gives back goes to stopDrawing in a finally
	@Nullable
	public EffectStage startDrawing() {
		EffectStage before = EntityGlows.drawing ? drawing : null;
		drawing = this;
		EntityGlows.drawing = true;
		return before;
	}

	// for anchors and extra draws, no glows get collected
	@Nullable
	public EffectStage startPosing() {
		EffectStage before = startDrawing();
		EntityGlows.drawing = false;
		return before;
	}

	public static void stopDrawing(@Nullable EffectStage before) {
		drawing = before == null ? GAME : before;
		EntityGlows.drawing = before != null;
	}

	// this frame's time in seconds
	double clock() {
		return (ticks + partialTick()) / 20.0;
	}

	protected int ticks() {
		return ticks;
	}

	// at is the contact point, only null when there's an anchor to use instead
	public void start(EffectFile file, @Nullable Entity anchor, @Nullable Vec3 at, Map<String, Float> values, @Nullable Entity source,
			@Nullable ResourceLocation weapon) {
		start(new RunningEffect(this, file, anchor, at, values, source, weapon, false, 0));
	}

	void start(RunningEffect effect) {
		if (effect.tick()) running.add(effect);
	}

	public void touch(EffectFile file, LivingEntity holder, InteractionHand hand, Touch touch, Map<String, Float> row) {
		Vec3 dir = touch.dir(), normal = touch.normal();
		Map<String, Float> values = new HashMap<>(Map.of("speed", touch.speed(),
			"dir_x", (float) dir.x, "dir_y", (float) dir.y, "dir_z", (float) dir.z,
			"normal_x", (float) normal.x, "normal_y", (float) normal.y, "normal_z", (float) normal.z));
		values.keySet().retainAll(file.values().defaults().keySet());
		values.putAll(row);
		RunningEffect effect = new RunningEffect(this, file, null, touch.at(), values, holder, Materials.of(holder.getItemInHand(hand)), false, 0);
		effect.touched = level().getBlockState(touch.pos());
		effect.touchedAt = touch.pos();
		start(effect);
	}

	// for a spot that's only known once the frame drew it
	void whenDrawn(AnchorPoints.Spot spot, Consumer<Vec3> then, BooleanSupplier stays) {
		waiting.add(new Waiting(spot, then, stays));
	}

	void cleanUpLater(Runnable stop) {
		oneShots.add(stop);
		if (oneShots.size() > MOST_ONE_SHOTS) oneShots.removeFirst().run();
	}

	public void tick() {
		ticks++;
		children = 0;
		screens.tick();
		trails.tick();
		looks.tick();
		world.tick();
		texts.tick();
		running.removeIf(effect -> !effect.tick());
	}

	// ticks come before the frame that knows where the anchors are
	public void frameDrawn() {
		waiting.removeIf(next -> {
			boolean drawn = next.spot.drawn();
			if (drawn) next.then.accept(next.spot.world());
			else if (next.stays.getAsBoolean()) return false;
			next.spot.stop();
			return true;
		});
		world.frameDrawn();
	}

	public void clear() {
		running.forEach(RunningEffect::release);
		running.clear();
		oneShots.forEach(Runnable::run);
		oneShots.clear();
		waiting.clear();
		trails.clear();
		looks.clear();
		world.clear();
		texts.clear();
		anchors.clear();
		flashes.clear();
		screens.clear();
	}

	private record Waiting(AnchorPoints.Spot spot, Consumer<Vec3> then, BooleanSupplier stays) {
	}
}
