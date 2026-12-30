package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.EffectFile.Anchor;
import com.alexander.ucm.neoforge.client.PoseHold;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AnchorPoints {
	private static final Vector3f ORIGIN = new Vector3f();
	// by identity, the editor's preview player has your id
	private static final Map<Entity, List<Spot>> SPOTS = new IdentityHashMap<>();
	private static final Set<Map.Entry<EntityType<?>, String>> MISSING = new HashSet<>();
	private static final Matrix4f LEVEL = new Matrix4f(), HAND = new Matrix4f(), VIEW = new Matrix4f();
	// blocks a frame, slower than this keeps the side it had
	private static final float STILL = 0.002F;
	private static Vec3 camera = Vec3.ZERO;
	private static int frame;
	@Nullable
	private static Entity drawing;

	// call stop() when done with it. edge puts blade points on the item's trailing side
	public static Spot follow(Entity entity, InteractionHand hand, Anchor anchor, EffectFile.Edge edge) {
		Spot spot = new Spot(entity, hand, anchor, edge);
		SPOTS.computeIfAbsent(entity, e -> new ArrayList<>()).add(spot);
		return spot;
	}

	// a point that stays put in the world, nothing has to draw it
	public static Spot fixed(Entity entity, Vec3 at) {
		Spot spot = new Spot(entity, InteractionHand.MAIN_HAND, Anchor.Point.CONTACT, EffectFile.Edge.MIDDLE);
		spot.world = at;
		return spot;
	}

	public static void clear() {
		SPOTS.clear();
	}

	public static void forgetMissing() {
		MISSING.clear();
	}

	public static void beginFrame(RenderLevelStageEvent event) {
		frame++;
		event.getProjectionMatrix().mul(event.getModelViewMatrix(), LEVEL);
		VIEW.set(event.getModelViewMatrix());
		camera = event.getCamera().getPosition();
	}

	public static void handsDrawn() {
		HAND.set(RenderSystem.getProjectionMatrix());
	}

	// only the level's own entity pass, not shader pack shadows or previews
	public static void begin(Entity entity) {
		List<Spot> spots = SPOTS.get(entity);
		drawing = spots == null ? null : entity;
		if (spots == null) return;
		for (Spot spot : spots) {
			spot.bone = null;
			spot.path = List.of();
		}
	}

	public static void end() {
		drawing = null;
	}

	public static boolean drawing(Entity entity) {
		return entity == drawing;
	}

	public static boolean wanted(Entity entity) {
		return SPOTS.containsKey(entity);
	}

	public static void origin(Entity entity, PoseStack pose) {
		if (entity != drawing) return;
		for (Spot spot : SPOTS.get(entity)) {
			if (spot.anchor == Anchor.Point.ENTITY) capture(spot, pose.last().pose(), ORIGIN);
		}
	}

	static void posed(Object model, Entity entity) {
		if (entity != drawing) return;
		for (Spot spot : SPOTS.get(entity)) {
			if (spot.bone != null || !(spot.anchor instanceof Anchor.Bone anchor)) continue;
			Map<String, Bone> bones = ModelAnimator.bones(model);
			if (!(bones.get(anchor.name()) instanceof DrawnBone bone)) {
				if (MISSING.add(Map.entry(entity.getType(), anchor.name()))) warn(entity, anchor.name(), bones);
				continue;
			}
			spot.bone = bone;
			if (bone.part() instanceof ModelPart part) {
				List<ModelPart> path = new ArrayList<>();
				ModelPart root = ModelPartBones.root(model);
				spot.path = root != null && ModelPartBones.path(root, part, path) ? path : List.of(part);
			}
		}
	}

	private static void warn(Entity entity, String name, Map<String, Bone> bones) {
		List<String> has = bones.keySet().stream().filter(one -> bones.get(one) instanceof DrawnBone).toList();
		String listed = has.size() > 20 ? String.join(", ", has.subList(0, 20)) + " and " + (has.size() - 20) + " more" : String.join(", ", has);
		Constants.LOGGER.warn("An FX anchor skips bone {}, {} doesn't have it. Its bones: {}", name, EntityType.getKey(entity.getType()), listed);
	}

	// babies and rabbits scale parts while drawing, so start at the first drawn part above the bone
	public static void part(ModelPart part, PoseStack pose) {
		if (drawing == null) return;
		for (Spot spot : SPOTS.get(drawing)) {
			int depth = spot.path.indexOf(part);
			if (depth < 0 || spot.drawn()) continue;
			List<ModelPart> below = spot.path.subList(depth, spot.path.size());
			if (!below.stream().allMatch(p -> p.visible)) continue;
			pose.pushPose();
			below.forEach(p -> p.translateAndRotate(pose));
			capture(spot, pose.last().pose(), spot.offset);
			pose.popPose();
		}
	}

	public static void box(Object box, PoseStack pose) {
		if (drawing == null) return;
		for (Spot spot : SPOTS.get(drawing)) {
			if (spot.bone != null && spot.bone.part() == box) box(spot, new Matrix4f(pose.last().pose()), new Vector3f());
		}
	}

	// same flip as MobPose.drawn
	public static void geoBone(Object bone, PoseStack pose, float pivotX, float pivotY, float pivotZ) {
		if (drawing == null) return;
		for (Spot spot : SPOTS.get(drawing)) {
			if (spot.bone != null && spot.bone.part() == bone)
				box(spot, new Matrix4f(pose.last().pose()).scale(-1, -1, 1), new Vector3f(-pivotX, -pivotY, pivotZ));
		}
	}

	private static void box(Spot spot, Matrix4f parent, Vector3f pivot) {
		MobPose.Values now = spot.bone.now();
		parent.translate(pivot.add(now.position()).div(16));
		parent.rotateZYX(now.rotation().z, now.rotation().y, now.rotation().x).scale(now.scale());
		capture(spot, parent, spot.offset);
	}

	// pose is the one the item is drawn with, before its display transform
	public static void item(LivingEntity entity, ItemStack stack, ItemDisplayContext context, boolean left, PoseStack pose) {
		List<Spot> spots = SPOTS.get(entity);
		if (spots == null) return;
		for (Spot spot : spots) {
			if (!spot.isIn(left) || spot.drawn()) continue;
			Matrix4f held = new Matrix4f(pose.last().pose());
			Matrix4f display = FirstPerson.display(entity, stack, context, left);
			// the grip stays put, only the offset goes through the display
			if (spot.anchor == Anchor.Point.HAND) capture(spot, held, display.transformDirection(spot.offset, new Vector3f()));
			else {
				BladeSampler.Drawn drawn = BladeSampler.drawnLine(entity, stack, !left);
				BladeSampler.Line line = drawn.line();
				held.mul(display);
				if (spot.edge) line = BladeSampler.edge(drawn.corners(), line, spot.motion(held, line));
				Vector3f point = spot.anchor == Anchor.Point.BLADE_TIP ? line.tip() : line.base();
				capture(spot, held, point.add(spot.offset, new Vector3f()));
			}
		}
	}

	public static void fist(LivingEntity entity, HumanoidArm side, PoseStack pose) {
		for (Spot spot : SPOTS.get(entity)) {
			if (!spot.isIn(side == HumanoidArm.LEFT)) continue;
			Vector3f point = spot.anchor == Anchor.Point.HAND ? BladeSampler.FIST : blade(spot, BladeSampler.FOREARM, BladeSampler.FIST);
			capture(spot, pose.last().pose(), point.add(spot.offset, new Vector3f()));
		}
	}

	private static Vector3f blade(Spot spot, Vector3f hand, Vector3f tip) {
		return spot.anchor == Anchor.Point.BLADE_TIP ? tip : hand.lerp(tip, 0.3F, new Vector3f());
	}

	// the first draw in a frame wins, layers and Iris draw things again
	private static void capture(Spot spot, Matrix4f pose, Vector3f point) {
		if (spot.drawn()) return;
		Vector3f at = pose.transformPosition(point, new Vector3f());
		spot.screen = null;
		if (drawing == null) {
			Matrix4f view = RenderSystem.getProjectionMatrix().mul(RenderSystem.getModelViewMatrix(), new Matrix4f());
			spot.screen = view.transform(new Vector4f(at, 1));
			// Iris squashes the depth of the hands, the level has it unsquashed
			Matrix4f lens = Minecraft.getInstance().gameRenderer.getProjectionMatrix(70);
			spot.screen.z = lens.m32() - lens.m22() * spot.screen.w;
			at = behind(spot.screen, LEVEL);
		} else if (drawing == FirstPerson.drawing) spot.screen = LEVEL.transform(new Vector4f(at, 1));
		spot.world = camera.add(at.x, at.y, at.z);
		spot.frame = frame;
	}

	// the point that lands on the same pixel and depth with another projection
	public static Vector3f behind(Vector4f screen, Matrix4f projection) {
		Vector4f at = projection.invert(new Matrix4f()).transform(screen, new Vector4f());
		return new Vector3f(at.x, at.y, at.z).div(at.w);
	}

	public static final class Spot {
		private final Entity entity;
		private final InteractionHand hand;
		private final Anchor anchor;
		// in blocks
		private final Vector3f offset;
		private final boolean edge;
		// smoothed, in item model space
		private final Vector3f motion = new Vector3f();
		// the middle of the tip when it was last drawn, in the space the ribbon is laid in
		private Vec3 tip = Vec3.ZERO;
		private boolean inView;
		private int tipFrame = -1;
		// the frame it had no motion to go by
		private int unmeasured = -1;
		private int frame = -1;
		private Vec3 world = Vec3.ZERO;
		@Nullable
		private Vector4f screen;
		@Nullable
		private DrawnBone bone;
		private List<ModelPart> path = List.of();

		private Spot(Entity entity, InteractionHand hand, Anchor anchor, EffectFile.Edge edge) {
			this.edge = edge == EffectFile.Edge.TRAILING;
			this.entity = entity;
			this.hand = hand;
			this.anchor = anchor instanceof Anchor.Moved moved ? moved.point() : anchor;
			Vec3 pixels = anchor instanceof Anchor.Moved moved ? moved.offset() : anchor instanceof Anchor.Bone part ? part.offset() : Vec3.ZERO;
			offset = pixels.toVector3f().div(16);
		}

		private boolean isIn(boolean left) {
			if (anchor instanceof Anchor.Bone || anchor == Anchor.Point.ENTITY) return false;
			HumanoidArm main = ((LivingEntity) entity).getMainArm();
			return (hand == InteractionHand.MAIN_HAND ? main : main.getOpposite()) == (left ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
		}

		// first person ribbons turn with the camera, so there it's measured in view space
		private Vector3f motion(Matrix4f held, BladeSampler.Line line) {
			boolean view = drawing == null || drawing == FirstPerson.drawing;
			boolean fresh = tipFrame != AnchorPoints.frame - 1 || inView != view;
			if (fresh) {
				motion.zero();
				unmeasured = AnchorPoints.frame;
			}
			// hitstop jitter isn't movement
			if (PoseHold.held(entity)) {
				if (!fresh) tipFrame = AnchorPoints.frame;
				return motion;
			}
			Matrix4f space = new Matrix4f();
			if (view) space.set(drawing == null ? RenderSystem.getModelViewMatrix() : VIEW);
			space.mul(held);
			Vector3f at = space.transformPosition(line.tip(), new Vector3f());
			Vec3 now = view ? new Vec3(at) : camera.add(at.x, at.y, at.z);
			if (!fresh) {
				Vector3f step = now.subtract(tip).toVector3f();
				// a display scaled to nothing has no inverse
				if (step.length() > STILL && space.determinant3x3() != 0) {
					new Matrix3f(space).invert().transform(step).normalize();
					if (view) step = BladeSampler.seen(step, line, space.invert(new Matrix4f()).transformPosition(new Vector3f()));
					// nothing to smooth from on the first one
					motion.lerp(step, motion.lengthSquared() == 0 ? 1 : 0.4F);
				}
			}
			tip = now;
			inView = view;
			tipFrame = AnchorPoints.frame;
			return motion;
		}

		// false on the first frame of a blade point, the side isn't known yet
		public boolean sided() {
			return unmeasured != AnchorPoints.frame;
		}

		// false when the last frame didn't draw it, the points below are old then
		public boolean drawn() {
			return fixed() || frame == AnchorPoints.frame;
		}

		public boolean fixed() {
			return anchor == Anchor.Point.CONTACT;
		}

		// draw it in the hand pass with hand(), world() would sit under the item
		public boolean firstPerson() {
			return screen != null;
		}

		public Vec3 world() {
			return world;
		}

		// camera space of the hand pass, x right, y up, z back. Only after the hands are drawn
		public Vector3f hand() {
			if (!fixed()) return behind(screen, HAND);
			Vec3 at = world.subtract(camera);
			return behind(LEVEL.transform(new Vector4f(at.toVector3f(), 1)), HAND);
		}

		public void stop() {
			List<Spot> spots = SPOTS.get(entity);
			if (spots == null) return;
			spots.remove(this);
			if (spots.isEmpty()) SPOTS.remove(entity);
		}
	}

	private AnchorPoints() {
	}
}
