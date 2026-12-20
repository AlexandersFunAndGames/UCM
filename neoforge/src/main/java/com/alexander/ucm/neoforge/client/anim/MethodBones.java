package com.alexander.ucm.neoforge.client.anim;

import net.minecraft.util.Mth;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class MethodBones implements BoneAdapter {
	private static final List<String> ROOTS = List.of("topLevelBones", "getTopLevelBones");
	private static final List<String> POSE = List.of("RotX", "RotY", "RotZ", "PosX", "PosY", "PosZ", "ScaleX", "ScaleY", "ScaleZ");
	private static final List<String> CHANNELS = List.of("Rotation", "Position", "Scale");
	// keys are in vanilla units, geckolib negates blockbench x and y rotation but not y position
	private static final float[] SIGNS = {-1, -1, 1, 1, -1, 1, 1, 1, 1};
	private static final MethodType GETTER = MethodType.methodType(float.class, Object.class);
	private static final MethodType SETTER = MethodType.methodType(void.class, Object.class, float.class);
	private static final MethodType CHECK = MethodType.methodType(boolean.class, Object.class);
	private static final MethodType ACTION = MethodType.methodType(void.class, Object.class);
	private static final MethodType OBJECT = MethodType.methodType(Object.class, Object.class);
	private static final Map<Class<?>, Optional<MethodHandle>> MODELS = new HashMap<>();
	private static final Map<Class<?>, Optional<Shape>> SHAPES = new HashMap<>();

	@Nullable
	@Override
	public Map<String, Bone> bones(Object model) {
		MethodHandle roots = MODELS.computeIfAbsent(model.getClass(), MethodBones::roots).orElse(null);
		if (roots == null) return null;
		Map<String, Bone> bones = new HashMap<>();
		if (object(roots, model) instanceof List<?> list) for (Object bone : list) add(bone, bones);
		return bones.isEmpty() ? null : bones;
	}

	private static void add(Object bone, Map<String, Bone> bones) {
		Shape shape = SHAPES.computeIfAbsent(bone.getClass(), Shape::of).orElse(null);
		if (shape == null) return;
		if (object(shape.name, bone) instanceof String name) bones.putIfAbsent(name, new MethodBone(shape, bone));
		if (object(shape.children, bone) instanceof List<?> children) for (Object child : children) add(child, bones);
	}

	private static Optional<MethodHandle> roots(Class<?> type) {
		for (String name : ROOTS) {
			try {
				Method method = type.getMethod(name);
				if (List.class.isAssignableFrom(method.getReturnType())) return Optional.of(MethodHandles.lookup().unreflect(method).asType(OBJECT));
			} catch (NoSuchMethodException | IllegalAccessException ignored) {
			}
		}
		return Optional.empty();
	}

	private static Object object(MethodHandle handle, Object target) {
		try {
			return (Object) handle.invokeExact(target);
		} catch (Throwable e) {
			throw new IllegalStateException(e);
		}
	}

	private static boolean check(MethodHandle handle, Object target) {
		try {
			return (boolean) handle.invokeExact(target);
		} catch (Throwable e) {
			throw new IllegalStateException(e);
		}
	}

	private static void run(MethodHandle handle, Object target) {
		try {
			handle.invokeExact(target);
		} catch (Throwable e) {
			throw new IllegalStateException(e);
		}
	}

	private static float get(MethodHandle handle, Object target) {
		try {
			return (float) handle.invokeExact(target);
		} catch (Throwable e) {
			throw new IllegalStateException(e);
		}
	}

	private static void set(MethodHandle handle, Object target, float value) {
		try {
			handle.invokeExact(target, value);
		} catch (Throwable e) {
			throw new IllegalStateException(e);
		}
	}

	// initial is the bind pose snapshot, geckolib adds its rotation to rotation keys
	record Shape(MethodHandle name, MethodHandle children, MethodHandle initial, MethodHandle[] initialRot, MethodHandle[] get, MethodHandle[] set,
				 MethodHandle[] changed, MethodHandle[] mark, MethodHandle reset) {
		static Optional<Shape> of(Class<?> type) {
			try {
				MethodHandle[] get = new MethodHandle[POSE.size()];
				MethodHandle[] set = new MethodHandle[POSE.size()];
				for (int i = 0; i < get.length; i++) {
					get[i] = handle(type, float.class, "get" + POSE.get(i)).asType(GETTER);
					set[i] = handle(type, void.class, "set" + POSE.get(i), float.class).asType(SETTER);
				}
				MethodHandle[] changed = new MethodHandle[CHANNELS.size()];
				MethodHandle[] mark = new MethodHandle[CHANNELS.size()];
				for (int i = 0; i < changed.length; i++) {
					changed[i] = handle(type, boolean.class, "has" + CHANNELS.get(i) + "Changed").asType(CHECK);
					mark[i] = handle(type, void.class, "mark" + CHANNELS.get(i) + "AsChanged").asType(ACTION);
				}
				Method initial = Arrays.stream(type.getMethods())
					.filter(m -> m.getName().startsWith("getInitial") && m.getParameterCount() == 0)
					.findFirst().orElseThrow(NoSuchMethodException::new);
				MethodHandle[] initialRot = new MethodHandle[3];
				for (int i = 0; i < 3; i++) initialRot[i] = handle(initial.getReturnType(), float.class, "get" + POSE.get(i)).asType(GETTER);
				MethodHandle name = handle(type, String.class, "getName").asType(OBJECT);
				MethodHandle children = handle(type, List.class, "getChildBones").asType(OBJECT);
				return Optional.of(new Shape(name, children,
					MethodHandles.lookup().unreflect(initial).asType(OBJECT), initialRot, get, set, changed, mark,
					handle(type, void.class, "resetStateChanges").asType(ACTION)));
			} catch (NoSuchMethodException | IllegalAccessException e) {
				return Optional.empty();
			}
		}

		private static MethodHandle handle(Class<?> type, Class<?> returns, String name, Class<?>... params)
				throws NoSuchMethodException, IllegalAccessException {
			Method method = type.getMethod(name, params);
			if (!returns.isAssignableFrom(method.getReturnType())) throw new NoSuchMethodException(name);
			return MethodHandles.lookup().unreflect(method);
		}
	}

	static final class MethodBone implements DrawnBone {
		private final Shape shape;
		private final Object bone;
		private final float[] saved = new float[POSE.size()];
		private final boolean[] changed = new boolean[CHANNELS.size()];

		MethodBone(Shape shape, Object bone) {
			this.shape = shape;
			this.bone = bone;
		}

		@Override
		public Object part() {
			return bone;
		}

		@Override
		public List<DrawnBone> children() {
			if (!(object(shape.children, bone) instanceof List<?> children)) return List.of();
			return children.stream().<DrawnBone>map(child -> new MethodBone(shape, child)).toList();
		}

		@Override
		public MobPose.Values now() {
			return new MobPose.Values(vector(shape.get, 3, bone), vector(shape.get, 0, bone), vector(shape.get, 6, bone));
		}

		@Override
		public MobPose.Values initial() {
			return new MobPose.Values(new Vector3f(), vector(shape.initialRot, 0, object(shape.initial, bone)), new Vector3f(1));
		}

		private static Vector3f vector(MethodHandle[] getters, int from, Object target) {
			return new Vector3f(SIGNS[from] * MethodBones.get(getters[from], target),
				SIGNS[from + 1] * MethodBones.get(getters[from + 1], target),
				SIGNS[from + 2] * MethodBones.get(getters[from + 2], target));
		}

		@Override
		public void save() {
			for (int i = 0; i < saved.length; i++) saved[i] = get(shape.get[i], bone);
			for (int i = 0; i < changed.length; i++) changed[i] = check(shape.changed[i], bone);
		}

		// setters mark the bone changed, geckolib would not reset it next frame
		@Override
		public void restore() {
			for (int i = 0; i < saved.length; i++) set(shape.set[i], bone, saved[i]);
			run(shape.reset, bone);
			for (int i = 0; i < changed.length; i++) if (changed[i]) run(shape.mark[i], bone);
		}

		@Override
		public void add(int channel, float x, float y, float z) {
			add(channel * 3, x);
			add(channel * 3 + 1, y);
			add(channel * 3 + 2, z);
		}

		private void add(int i, float value) {
			set(shape.set[i], bone, get(shape.get[i], bone) + SIGNS[i] * value);
		}

		@Override
		public void blend(int channel, float x, float y, float z, float weight) {
			Object initial = channel == ROTATION ? object(shape.initial, bone) : null;
			blend(channel * 3, x, initial, weight);
			blend(channel * 3 + 1, y, initial, weight);
			blend(channel * 3 + 2, z, initial, weight);
		}

		// like geckolib, rotation is relative to the bind pose, the rest absolute
		private void blend(int i, float value, @Nullable Object initial, float weight) {
			float target = SIGNS[i] * value + (initial != null ? get(shape.initialRot[i], initial) : 0);
			set(shape.set[i], bone, Mth.lerp(weight, get(shape.get[i], bone), target));
		}
	}
}
