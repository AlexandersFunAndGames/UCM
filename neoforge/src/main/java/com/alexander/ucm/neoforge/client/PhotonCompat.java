package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.Constants;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.neoforge.client.anim.AnchorPoints;
import com.lowdragmc.photon.client.fx.FX;
import com.lowdragmc.photon.client.fx.FXHelper;
import com.lowdragmc.photon.client.fx.FXRuntime;
import com.lowdragmc.photon.client.fx.IEffectExecutor;
import com.lowdragmc.photon.client.gameobject.IFXObject;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// only touch this when photon is loaded
public final class PhotonCompat {
	private static final int LIMIT = 64;
	// oldest first
	private static final List<Played> running = new ArrayList<>();

	public static List<ResourceLocation> ids() {
		return FXHelper.listAllFX();
	}

	static void preload(Collection<EffectFile> files) {
		Set<ResourceLocation> loaded = new HashSet<>(FXHelper.listAllFX()), found = new HashSet<>(), missing = new HashSet<>();
		for (EffectFile file : files) {
			for (EffectFile.Layer layer : file.layers()) {
				if (!(layer instanceof EffectFile.PhotonFx photon)) continue;
				if (loaded.contains(photon.fx())) found.add(photon.fx());
				else if (missing.add(photon.fx())) Constants.LOGGER.warn("Effect {} uses the Photon fx {}, which isn't loaded", file.id(), photon.fx());
			}
		}
		if (!found.isEmpty()) FXHelper.preload(found);
	}

	// at is only null when it goes on the anchor, the blade is the holder's, left is in ticks with 0 for no limit. Returns what releases it
	static Runnable start(EffectFile.PhotonFx layer, @Nullable Entity anchor, @Nullable Entity holder, @Nullable Vec3 at, Vec3 offset, float scale,
			float speed, @Nullable Vec3 swing, int left, boolean held) {
		Played played = new Played(layer, anchor, holder, at, offset, scale, speed, swing, left, held);
		running.add(played);
		return played::release;
	}

	static void tick() {
		// releasing a waiting one takes it off the list
		List.copyOf(running).forEach(Played::tick);
	}

	// after the whole frame, only now every spot knows where it is
	static void frame() {
		List.copyOf(running).forEach(Played::frame);
	}

	static void clear() {
		for (Played played : running) {
			if (played.runtime != null) played.runtime.destroy(true);
			played.stopSpots();
		}
		running.clear();
	}

	private static final class Played implements IEffectExecutor {
		private final Level level = Minecraft.getInstance().level;
		private final EffectFile.PhotonFx layer;
		private final EffectFile.Turn turn;
		@Nullable
		private final Entity anchor;
		@Nullable
		private final Vec3 at;
		private final Vec3 offset;
		private final float scale, speed;
		@Nullable
		private final Vec3 swing;
		private final boolean held;
		@Nullable
		private final AnchorPoints.Spot spot, base, tip;
		private int left;
		// from the entity to the spot, hands draw after particles so it isn't always known
		private Vec3 reach = Vec3.ZERO;
		@Nullable
		private Vec3 blade;
		// null until the first frame
		@Nullable
		private FXRuntime runtime;

		private Played(EffectFile.PhotonFx layer, @Nullable Entity anchor, @Nullable Entity holder, @Nullable Vec3 at, Vec3 offset, float scale,
				float speed, @Nullable Vec3 swing, int left, boolean held) {
			this.layer = layer;
			this.anchor = anchor;
			this.at = at;
			this.offset = offset;
			this.scale = scale;
			this.speed = speed;
			this.swing = swing;
			this.left = left;
			this.held = held;
			turn = layer.turn() != null ? layer.turn() : anchor != null ? EffectFile.Turn.ENTITY : EffectFile.Turn.NONE;
			spot = at == null && layer.anchor() != EffectFile.Anchor.Point.ENTITY ? follow(anchor, layer.anchor()) : null;
			boolean bladed = turn == EffectFile.Turn.BLADE && holder instanceof LivingEntity;
			base = bladed ? follow(holder, EffectFile.Anchor.Point.BLADE_BASE) : null;
			tip = bladed ? follow(holder, EffectFile.Anchor.Point.BLADE_TIP) : null;
		}

		private AnchorPoints.Spot follow(Entity on, EffectFile.Anchor point) {
			return EffectStage.GAME.anchors.follow(on, layer.hand(), point, EffectFile.Edge.MIDDLE);
		}

		private boolean playing() {
			return runtime != null && runtime.isValid();
		}

		private void release() {
			if (runtime == null) forget();
			// at speed 0 it would never wind down
			else runtime.destroy(speed == 0);
		}

		private void forget() {
			stopSpots();
			running.remove(this);
		}

		private void stopSpots() {
			if (spot != null) spot.stop();
			if (base != null) base.stop();
			if (tip != null) tip.stop();
		}

		private void tick() {
			if (left > 0 && --left == 0 || anchor != null && anchor.isRemoved()) release();
			// a released one keeps following until its particles are gone
			if (runtime != null && (runtime.isFinished() || !runtime.isTracked())) {
				// one the engine dropped still has sounds and passes to free
				if (!runtime.isTracked()) runtime.destroy(true);
				forget();
			}
		}

		private void frame() {
			float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
			if (tip != null && !(tip.drawn() && base.drawn())) blade = null;
			look(partialTick);
			if (runtime != null) return;
			if (spot == null || spot.drawn()) emit(partialTick);
			// like particles, a one shot that can't be placed is dropped
			else if (!held) forget();
		}

		private void emit(float partialTick) {
			if (!FXHelper.listAllFX().contains(layer.fx())) {
				forget();
				return;
			}
			// a broken file is listed but doesn't load
			FX fx = FXHelper.getFX(layer.fx());
			if (fx == null) {
				forget();
				return;
			}
			List<Played> playing = running.stream().filter(Played::playing).toList();
			if (playing.size() >= LIMIT) playing.getFirst().release();
			runtime = fx.createRuntime();
			move(partialTick);
			runtime.root.updateScale(new Vector3f(scale));
			runtime.emit(this, 0);
			// emit resets the rate
			runtime.setRate(speed);
			if (!layer.follow()) stopSpots();
		}

		private void look(float partialTick) {
			if (spot != null && spot.drawn()) reach = spot.world().subtract(anchor.getPosition(partialTick));
			if (tip != null && tip.drawn() && base.drawn()) {
				Vec3 way = tip.world().subtract(base.world());
				// an item scaled to 0 has no direction
				blade = way.lengthSqr() > 1.0E-8 ? way : null;
			}
		}

		private void move(float partialTick) {
			// -90 turns nothing
			float yaw = -90;
			Vec3 view = Vec3.ZERO;
			if (anchor != null) {
				yaw = anchor instanceof LivingEntity living ? Mth.rotLerp(partialTick, living.yBodyRotO, living.yBodyRot) : anchor.getViewYRot(partialTick);
				view = anchor.getViewVector(partialTick);
			}
			Quaternionf rotation = turn.rotation(yaw, view, swing, blade, layer.rotation());
			Vec3 from = at != null ? at : anchor.getPosition(partialTick).add(reach);
			runtime.root.updatePos(rotation.transform(offset.toVector3f()).add(from.toVector3f()));
			runtime.root.updateRotation(rotation);
		}

		@Override
		public Level getLevel() {
			return level;
		}

		@Override
		public void updateFXObjectFrame(IFXObject object, float partialTicks) {
			if (object != runtime.root || !layer.follow() || anchor != null && anchor.isRemoved()) return;
			look(partialTicks);
			move(partialTicks);
		}

		@Override
		@Nullable
		public Entity owner() {
			return anchor;
		}
	}

	private PhotonCompat() {
	}
}
