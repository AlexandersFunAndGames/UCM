package com.alexander.ucm.neoforge.client;

import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.WorldShapes;
import com.alexander.ucm.neoforge.client.anim.AnchorPoints;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import javax.annotation.Nullable;

// a ribbon between two points that can move, turned to the camera
final class Beam extends WorldEffects.Shown {
	private final End start, end;
	private final long seed = Minecraft.getInstance().level.random.nextLong();
	private Vec3[] path;
	private long shaped;

	// null without the source it should end on
	@Nullable
	static Beam of(EffectFile.World layer, boolean held, int age, Vec3 from, Vec3 offset, Vec3 contact, @Nullable Entity anchor,
			@Nullable Entity source) {
		if (layer.endOn() == EffectFile.Who.SOURCE && source == null) return null;
		Entity other = layer.endOn() == EffectFile.Who.SOURCE ? source : anchor;
		End start = new End(anchor, layer.hand(), layer.anchor(), from, offset);
		return new Beam(layer, held, age, start, new End(other, layer.hand(), layer.end(), contact, Vec3.ZERO));
	}

	private Beam(EffectFile.World layer, boolean held, int age, End start, End end) {
		super(layer, held, age);
		this.start = start;
		this.end = end;
	}

	// the start moves with its entity
	@Override
	Vec3 place() {
		Vec3 from = start.at();
		return from == null ? super.place() : from;
	}

	@Override
	void frameDrawn() {
		start.track();
		end.track();
	}

	@Override
	void remove() {
		start.stop();
		end.stop();
	}

	@Override
	void draw(Vec3 camera, MultiBufferSource.BufferSource buffers) {
		start.track();
		end.track();
		Vec3 from = start.at(), to = end.at();
		if (from == null || to == null) return;
		// only made again for a new shape or moved ends
		long next = layer.jagged() == 0 ? seed : seed + (long) (seconds() / layer.every());
		if (path == null || next != shaped || !path[0].equals(from) || !path[path.length - 1].equals(to)) {
			path = WorldShapes.jaggedPath(from, to, layer.jagged(), next);
			shaped = next;
		}
		Vec3[] sides = new Vec3[path.length];
		int[] lights = new int[path.length];
		for (int i = 0; i < path.length; i++) {
			lights[i] = FlatLooks.light(layer, path[i]);
			Vec3 way = path[Math.min(i + 1, path.length - 1)].subtract(path[Math.max(i - 1, 0)]);
			sides[i] = way.cross(path[i].subtract(camera)).normalize().scale(layer.width() / 2);
		}
		RenderType type = Trails.flat(layer.texture(), layer.blend());
		VertexConsumer buffer = buffers.getBuffer(type);
		int color = FastColor.ARGB32.color((int) (amount() * 255), layer.color());
		// in blocks along the beam, the texture is one block long
		double done = -(seconds() * layer.scroll() % 1);
		for (int i = 0; i < path.length - 1; i++) {
			double reach = done + path[i].distanceTo(path[i + 1]);
			// a sprite can't wrap, so cut at every repeat
			double u = done;
			while (u < reach) {
				int repeat = Mth.floor(u);
				double cut = Math.min(reach, repeat + 1);
				double near = (u - done) / (reach - done), far = (cut - done) / (reach - done);
				Vec3 a = path[i].lerp(path[i + 1], near).subtract(camera), b = path[i].lerp(path[i + 1], far).subtract(camera);
				Vec3 aSide = sides[i].lerp(sides[i + 1], near), bSide = sides[i].lerp(sides[i + 1], far);
				// lit at the joints, the middle of a long beam can be inside a wall
				int aLight = lights[near < 0.5 ? i : i + 1], bLight = lights[far < 0.5 ? i : i + 1];
				FlatLooks.vertex(buffer, a.add(aSide), (float) (u - repeat), 0, color, aLight);
				FlatLooks.vertex(buffer, b.add(bSide), (float) (cut - repeat), 0, color, bLight);
				FlatLooks.vertex(buffer, b.subtract(bSide), (float) (cut - repeat), 1, color, bLight);
				FlatLooks.vertex(buffer, a.subtract(aSide), (float) (u - repeat), 1, color, aLight);
				u = cut;
			}
			done = reach;
		}
		buffers.endBatch(type);
	}

	private static final class End {
		@Nullable
		private final Entity entity;
		// stays where it is
		@Nullable
		private final Vec3 fixed;
		private final Vec3 offset;
		// null when the entity's own position will do
		@Nullable
		private final AnchorPoints.Spot spot;
		// from the entity to the spot when it was last drawn, in camera space for your own hand
		@Nullable
		private Vec3 reach;
		private boolean inView;

		private End(@Nullable Entity entity, InteractionHand hand, EffectFile.Anchor point, Vec3 at, Vec3 offset) {
			this.entity = entity;
			this.offset = offset;
			fixed = entity == null || point == EffectFile.Anchor.Point.CONTACT ? at : null;
			spot = fixed != null || point == EffectFile.Anchor.Point.ENTITY ? null
				: AnchorPoints.follow(entity, hand, point, EffectFile.Edge.MIDDLE);
		}

		// your own hand only draws after the level, so it's also read at the end of the frame
		private void track() {
			if (spot == null || !spot.drawn()) return;
			inView = spot.firstPerson();
			if (inView) {
				Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
				Vec3 away = spot.world().subtract(camera.getPosition());
				reach = new Vec3(camera.rotation().conjugate(new Quaternionf()).transform(away.toVector3f()));
			} else reach = spot.world().subtract(position());
		}

		private Vec3 position() {
			return entity.getPosition(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
		}

		// null when the entity is gone or the spot was never drawn
		@Nullable
		private Vec3 at() {
			if (entity != null && entity.isRemoved()) return null;
			if (fixed != null) return fixed.add(offset);
			if (spot == null) return position().add(offset);
			if (reach == null) return null;
			if (!inView) return position().add(reach).add(offset);
			Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
			return camera.getPosition().add(new Vec3(camera.rotation().transform(reach.toVector3f()))).add(offset);
		}

		private void stop() {
			if (spot != null) spot.stop();
		}
	}
}
