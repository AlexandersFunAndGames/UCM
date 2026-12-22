package com.alexander.ucm.neoforge.client.editor.anim;

import com.alexander.ucm.anim.Animations.Kind;
import com.alexander.ucm.editor.anim.Clip;
import com.alexander.ucm.editor.anim.Hinge;
import com.alexander.ucm.editor.anim.Hinge.Baked;
import com.alexander.ucm.editor.anim.Hinge.Joint;
import com.alexander.ucm.neoforge.client.anim.Corners;
import com.alexander.ucm.neoforge.client.anim.MobPose;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

final class Hinges extends MoveHandle {
	private static final class Setup {
		private final Set<String> along = new LinkedHashSet<>();
		private boolean on;
		private Vector3f point = new Vector3f();
		@Nullable
		private Component name = OWN;
	}

	record Spot(Component name, Vector3f point) {
	}

	private static final Component OWN = Component.translatable("ucm.animator.hinge.point.own");
	private static final Map<EntityType<?>, Map<String, Setup>> SETUPS = new HashMap<>();
	private static final Map<ResourceLocation, Map<Clip.Key, Baked>> BAKED = new HashMap<>();

	private final AnimationScreen screen;
	private boolean moving;
	@Nullable
	private Map<String, Joint> held;

	Hinges(AnimationScreen screen) {
		this.screen = screen;
	}

	private Setup setup() {
		return setup(screen.bone());
	}

	private Setup setup(String bone) {
		return SETUPS.computeIfAbsent(screen.mob(), mob -> new HashMap<>()).computeIfAbsent(bone, name -> new Setup());
	}

	boolean canShow() {
		return screen.clip() != null && !screen.onAttack() && !screen.inFirstPerson() && bone() != null;
	}

	@Nullable
	private Preview.Posed bone() {
		return screen.preview().posed(screen.bone());
	}

	boolean keyable(String bone) {
		return screen.clip().editable(bone, Kind.ROTATION) && screen.clip().editable(bone, Kind.POSITION);
	}

	boolean isOn() {
		return canShow() && isOn(screen.bone());
	}

	private boolean isOn(String bone) {
		return setup(bone).on && screen.preview().posed(bone) != null && keyable(bone);
	}

	void on(boolean on) {
		setup().on = on;
		moving = false;
		screen.refreshValues();
	}

	boolean isMoving() {
		return moving && isOn();
	}

	void moving(boolean on) {
		if (moving == on) return;
		moving = on;
		screen.refreshValues();
	}

	void release() {
		held = null;
	}

	Component name() {
		Component name = setup().name;
		return name == null ? Component.translatable("ucm.animator.hinge.point.moved") : name;
	}

	void point(Spot spot) {
		setup().point = spot.point;
		setup().name = spot.name;
		screen.refreshValues();
	}

	List<Spot> spots() {
		Preview preview = screen.preview();
		List<Spot> spots = new ArrayList<>(List.of(new Spot(OWN, new Vector3f())));
		Preview.Posed right = preview.posed("right_leg"), left = preview.posed("left_leg"), bone = bone();
		if (right != null && left != null && !screen.bone().endsWith("_leg")) {
			spots.add(new Spot(Component.translatable("ucm.animator.hinge.point.hips"), local(pivot(right).lerp(pivot(left), 0.5F))));
		}
		if (!bone.min().equals(bone.max())) {
			Vector3f middle = new Vector3f(bone.min()).add(bone.max()).div(2);
			spots.add(new Spot(Component.translatable("ucm.animator.hinge.point.start"), new Vector3f(middle.x, bone.min().y, middle.z).mul(bone.scale())));
			spots.add(new Spot(Component.translatable("ucm.animator.hinge.point.middle"), new Vector3f(middle).mul(bone.scale())));
			spots.add(new Spot(Component.translatable("ucm.animator.hinge.point.end"), new Vector3f(middle.x, bone.max().y, middle.z).mul(bone.scale())));
		}
		for (String other : preview.bones()) {
			if (!other.equals(screen.bone()) && !preview.doubles().contains(other) && preview.posed(other) != null) spots.add(new Spot(Preview.name(other), local(pivot(preview.posed(other)))));
		}
		return spots;
	}

	private static Vector3f pivot(Preview.Posed posed) {
		return posed.parent().transformPosition(new Vector3f(posed.position()).div(16));
	}

	private static Quaternionf turn(Preview.Posed posed) {
		return new Quaternionf().rotationZYX(posed.rotation().z, posed.rotation().y, posed.rotation().x);
	}

	private Vector3f local(Vector3f scene) {
		Preview.Posed bone = bone();
		Vector3f point = new Matrix4f(bone.parent()).invert().transformPosition(new Vector3f(scene)).mul(16).sub(bone.position());
		return turn(bone).transformInverse(point);
	}

	@Override
	public Vector3f position() {
		Preview.Posed bone = bone();
		return bone.parent().transformPosition(turn(bone).transform(new Vector3f(setup().point)).add(bone.position()).div(16));
	}

	@Override
	public void position(Vector3f to) {
		if (to.distance(position()) < 0.001F) return;
		Vector3f point = local(to).mul(10).round().div(10);
		if (!point.isFinite()) return;
		setup().point = point;
		setup().name = null;
		screen.refreshValues();
	}

	Vector3f offset() {
		return isOn() && screen.kind() != Kind.SCALE ? position().sub(pivot(bone())) : new Vector3f();
	}

	Set<String> picked() {
		return setup().along;
	}

	void attach(String other) {
		Set<String> along = setup().along;
		if (!along.remove(other)) along.add(other);
		screen.refreshValues();
	}

	List<String> attachable() {
		return screen.preview().bones().stream().filter(other -> !screen.preview().doubles().contains(other) && canAttach(screen.bone(), other)).toList();
	}

	private boolean canAttach(String bone, String other) {
		Map<String, String> parents = screen.preview().parents();
		return !other.equals(bone) && screen.preview().posed(other) != null && !MobPose.under(parents, other, bone) && !MobPose.under(parents, bone, other) && keyable(other);
	}

	List<String> along() {
		return isOn() ? along(screen.bone()) : List.of();
	}

	private List<String> along(String from) {
		List<String> along = setup(from).along.stream().filter(other -> canAttach(from, other)).toList();
		return along.stream().filter(bone -> along.stream().noneMatch(other -> MobPose.under(screen.preview().parents(), bone, other))).toList();
	}

	Set<String> moved() {
		Map<String, String> parents = screen.preview().parents();
		List<String> along = along();
		Set<String> moved = new HashSet<>(along);
		for (String name : parents.keySet()) {
			if (MobPose.under(parents, name, screen.bone()) || along.stream().anyMatch(above -> MobPose.under(parents, name, above))) moved.add(name);
		}
		return moved;
	}

	boolean moves(String bone, Clip.Track track) {
		if (track.kind() == Kind.SCALE || !isOn(bone) || isIdle(bone)) return false;
		return track.bone().equals(bone) || along(bone).contains(track.bone());
	}

	private boolean isIdle(String bone) {
		return setup(bone).point.lengthSquared() == 0 && along(bone).isEmpty();
	}

	boolean reset(boolean whole) {
		if (!isOn() || isIdle(screen.bone()) || screen.kind() == Kind.SCALE && !whole) return false;
		for (Kind kind : whole ? List.of(Kind.ROTATION, Kind.POSITION) : List.of(screen.kind())) {
			held = null;
			screen.setValue(kind, 0, 0, 0);
		}
		return true;
	}

	void set(Kind kind, float x, float y, float z) {
		float time = screen.time();
		if (kind == Kind.SCALE || !isOn() || isIdle(screen.bone())) {
			screen.clip().set(screen.bone(), kind, time, x, y, z);
			return;
		}
		Hinge hinge = hinge();
		Map<String, Joint> from = held == null ? hinge.poses().apply(time) : held;
		if (screen.mouseDown()) held = from;
		hinge.set(from, kind, time, new Vector3f(x, y, z));
	}

	private Hinge hinge() {
		List<String> along = along();
		return new Hinge(screen.clip(), screen.bone(), setup().point, along, time -> pose(time, along), BAKED.computeIfAbsent(screen.clip().animation().id(), id -> new HashMap<>()));
	}

	private Map<String, Joint> pose(float time, List<String> along) {
		Preview preview = screen.preview();
		preview.draw(screen.pose(false).animation(), time, new PoseStack(), layer -> new Corners(new ArrayList<>()));
		Map<String, Joint> pose = new HashMap<>();
		Stream.concat(Stream.of(screen.bone()), along.stream()).forEach(name -> {
			Preview.Posed posed = preview.posed(name);
			if (posed != null) pose.put(name, new Joint(posed.parent(), posed.restPosition(), posed.restRotation(), posed.position(), posed.rotation()));
		});
		return pose;
	}

	private List<Float> stretch() {
		List<Float> times = hinge().times();
		for (int i = 1; i < times.size(); i++) {
			if (screen.time() > times.get(i - 1) - Clip.SAME_TIME && screen.time() < times.get(i) + Clip.SAME_TIME) return List.of(times.get(i - 1), times.get(i));
		}
		return List.of();
	}

	boolean canBake() {
		return !isIdle(screen.bone()) && !stretch().isEmpty();
	}

	void bake(boolean every) {
		screen.play(false);
		String[] said = new String[1];
		screen.changed(() -> {
			JsonObject before = screen.clip().json().deepCopy();
			said[0] = hinge().bake(every ? hinge().times() : stretch());
			if (said[0] == null && before.equals(screen.clip().json())) said[0] = "fine";
		});
		if (said[0] != null) screen.say(Component.translatable("ucm.animator.hinge.bake." + said[0]));
	}
}
