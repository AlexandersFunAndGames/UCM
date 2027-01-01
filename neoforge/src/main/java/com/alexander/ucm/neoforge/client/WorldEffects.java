package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.EffectLife;
import com.alexander.ucm.effect.WorldShapes;
import com.alexander.ucm.neoforge.UCMClientConfig;
import com.alexander.ucm.neoforge.client.anim.SeeThrough;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public final class WorldEffects {
	// how far from the camera a one shot layer still starts and a held one is still drawn
	private static final int REACH = 64;
	private static final int MOST_DECALS = 64;
	private final EffectStage stage;
	private final List<Shown> shown = new ArrayList<>();

	WorldEffects(EffectStage stage) {
		this.stage = stage;
	}

	// null when there is nothing to show
	@Nullable
	Shown show(EffectFile.World layer, Vec3 from, Vec3 contact, boolean held, int age, EffectLife life, @Nullable Entity anchor,
			@Nullable Entity source) {
		Vec3 offset = life.get(layer.offset()), at = from.add(offset);
		if (!UCMClientConfig.WORLD_EFFECTS.get() || !held && far(at, stage.camera().getPosition())) return null;
		ClientLevel level = stage.level();
		// only a block gives a face, a hit on an entity takes the ground
		WorldShapes.Surface surface = layer.look() == EffectFile.World.Look.BEAM || layer.look() == EffectFile.World.Look.SLASH || layer.facesCamera() ? null
			: WorldShapes.surface(at, anchor == null ? life.normal() : null, pos -> level.getBlockState(pos).getCollisionShape(level, pos));
		Shown next = switch (layer.look()) {
			case CRACKS -> surface == null ? null : new BlockLooks.Cracked(stage, layer, held, age, surface);
			case DEBRIS -> surface == null ? null : new BlockLooks.Debris(stage, layer, held, age, surface);
			case RING -> new FlatLooks.Ring(stage, layer, held, age, at, surface);
			case DECAL -> surface == null ? null : FlatLooks.Decal.of(stage, layer, held, age, surface, life);
			case BEAM -> Beam.of(stage, layer, held, age, from, offset, contact, anchor, source);
			case SLASH -> new FlatLooks.Slash(stage, layer, held, age, at, life);
		};
		if (next == null) return null;
		next.at = at;
		next.start(life);
		next.apply();
		shown.add(next);
		if (layer.look() == EffectFile.World.Look.DECAL) {
			List<Shown> decals = shown.stream().filter(one -> one instanceof FlatLooks.Decal).toList();
			if (decals.size() > MOST_DECALS) shown.remove(decals.getFirst());
		}
		return next;
	}

	private static boolean far(Vec3 at, Vec3 camera) {
		return at.distanceToSqr(camera) > REACH * REACH;
	}

	void tick() {
		if (!UCMClientConfig.WORLD_EFFECTS.get()) clear();
		shown.removeIf(next -> {
			next.tick();
			if (next.over()) {
				next.remove();
				return true;
			}
			next.apply();
			return false;
		});
	}

	void frameDrawn() {
		shown.forEach(Shown::frameDrawn);
	}

	void clear() {
		shown.forEach(Shown::remove);
		shown.clear();
	}

	public static void reload(RegisterClientReloadListenersEvent event) {
		event.registerReloadListener((ResourceManagerReloadListener) manager -> EffectStage.GAME.world.clear());
	}

	// after the particles, with a shader pack only debris can go there and the rest waits for the end
	public void draw(RenderLevelStageEvent.Stage at, Vec3 camera) {
		if (shown.isEmpty()) return;
		MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
		boolean pack = SeeThrough.shaders(), finished = at == RenderLevelStageEvent.Stage.AFTER_LEVEL;
		for (Shown next : shown) {
			boolean debris = next instanceof BlockLooks.Debris;
			if (pack && debris == finished) continue;
			if (!next.hidden(camera)) next.draw(camera, buffers);
		}
		buffers.endBatch();
	}

	// a running world layer, each look extends it
	abstract static class Shown extends FadedLayer<EffectFile.World> {
		// where it started
		private Vec3 at;

		Shown(EffectStage stage, EffectFile.World layer, boolean held, int age) {
			super(stage, layer, held, age);
		}

		@Override
		float shape(float value, float seconds) {
			return Mth.clamp(value, 0, 1);
		}

		Vec3 place() {
			return at;
		}

		int light(Vec3 at) {
			return layer.glow() ? LightTexture.FULL_BRIGHT : LevelRenderer.getLightColor(stage.level(), BlockPos.containing(at));
		}

		// held ones stay around however far you go
		boolean hidden(Vec3 camera) {
			return held && far(place(), camera);
		}

		// once at the start and after every tick
		void apply() {
		}

		void draw(Vec3 camera, MultiBufferSource.BufferSource buffers) {
		}

		void remove() {
		}

		// after the hands are drawn
		void frameDrawn() {
		}
	}
}
