package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.Constants;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

public final class FieldBones implements BoneAdapter {
	private static final List<String> POSE = List.of("rotateAngleX", "rotateAngleY", "rotateAngleZ", "rotationPointX", "rotationPointY", "rotationPointZ");
	private static final List<List<String>> SCALES = List.of(List.of("scaleX", "scaleY", "scaleZ"), List.of("xScale", "yScale", "zScale"));
	private static final List<String> DEFAULTS = List.of("defaultRotationX", "defaultRotationY", "defaultRotationZ", "defaultPositionX", "defaultPositionY", "defaultPositionZ");
	private static final Map<Class<?>, List<Field>> FIELDS = new HashMap<>();
	private static final Map<Class<?>, Optional<Family>> FAMILIES = new HashMap<>();

	@Nullable
	@Override
	public Map<String, Bone> bones(Object model) {
		Map<String, Bone> bones = new HashMap<>();
		Map<Object, Bone> seen = new IdentityHashMap<>();
		List<Object> found = new ArrayList<>();
		for (Field field : FIELDS.computeIfAbsent(model.getClass(), FieldBones::fields)) {
			Object value = get(field, model);
			if (add(field.getName(), value, bones, seen, found)) continue;
			if (value instanceof Map<?, ?> map) map.forEach((key, box) -> add(key instanceof String name ? name : null, box, bones, seen, found));
			else each(value, box -> add(null, box, bones, seen, found));
		}
		for (int i = 0; i < found.size(); i++) {
			Object box = found.get(i);
			Family family = family(box);
			Bone bone = seen.get(box);
			if (family.name != null && family.name.get(box) instanceof String own && !own.isEmpty()) bones.putIfAbsent(own, bone);
			for (VarHandle children : family.children) each(children.get(box), child -> add(null, child, bones, seen, found));
		}
		return bones.isEmpty() ? null : bones;
	}

	private static boolean add(@Nullable String name, @Nullable Object box, Map<String, Bone> bones, Map<Object, Bone> seen, List<Object> found) {
		if (box == null) return false;
		Bone bone = seen.get(box);
		if (bone == null) {
			Family family = family(box);
			if (family == null) return false;
			bone = new BoxBone(family, box);
			seen.put(box, bone);
			found.add(box);
		}
		if (name != null) bones.putIfAbsent(name, bone);
		return true;
	}

	@Nullable
	private static Family family(Object box) {
		return FAMILIES.computeIfAbsent(box.getClass(), Family::of).orElse(null);
	}

	private static void each(@Nullable Object value, Consumer<Object> action) {
		if (value instanceof Iterable<?> list) list.forEach(action);
		else if (value instanceof Object[] array) for (Object o : array) action.accept(o);
	}

	private static boolean container(Class<?> type) {
		return Map.class.isAssignableFrom(type) || Iterable.class.isAssignableFrom(type) || type.isArray() && !type.getComponentType().isPrimitive();
	}

	private static List<Field> fields(Class<?> type) {
		List<Field> fields = new ArrayList<>();
		for (Class<?> c = type; c != Object.class; c = c.getSuperclass()) {
			for (Field field : c.getDeclaredFields()) {
				Class<?> t = field.getType();
				if (Modifier.isStatic(field.getModifiers()) || t.isPrimitive()) continue;
				if (!container(t) && (t.isArray() || t.getPackageName().startsWith("java.") || t.getPackageName().startsWith("net.minecraft."))) continue;
				if (field.trySetAccessible()) fields.add(field);
			}
		}
		return fields;
	}

	@Nullable
	private static Object get(Field field, Object model) {
		try {
			return field.get(model);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	record Family(VarHandle[] pose, @Nullable VarHandle[] defaults, @Nullable VarHandle name, List<VarHandle> children) {
		static Optional<Family> of(Class<?> type) {
			Map<String, Field> floats = new HashMap<>();
			Map<String, Field> strings = new HashMap<>();
			List<Field> lists = new ArrayList<>();
			for (Class<?> c = type; c != Object.class; c = c.getSuperclass()) {
				for (Field field : c.getDeclaredFields()) {
					if (Modifier.isStatic(field.getModifiers())) continue;
					if (field.getType() == float.class && !Modifier.isFinal(field.getModifiers())) floats.putIfAbsent(field.getName(), field);
					else if (field.getType() == String.class) strings.putIfAbsent(field.getName(), field);
					else if (container(field.getType()) && !Map.class.isAssignableFrom(field.getType())) lists.add(field);
				}
			}
			if (!floats.keySet().containsAll(POSE)) return Optional.empty();
			List<String> pose = new ArrayList<>(POSE);
			SCALES.stream().filter(floats.keySet()::containsAll).findFirst().ifPresent(pose::addAll);
			try {
				VarHandle[] defaults = floats.keySet().containsAll(DEFAULTS) ? handles(DEFAULTS, floats) : null;
				Field name = strings.getOrDefault("boxName", strings.get("name"));
				List<VarHandle> children = new ArrayList<>();
				for (Field list : lists) children.add(handle(list));
				return Optional.of(new Family(handles(pose, floats), defaults, name == null ? null : handle(name), children));
			} catch (IllegalAccessException e) {
				Constants.LOGGER.warn("{} looks like a model part but its fields can't be reached, animations skip it", type.getName(), e);
				return Optional.empty();
			}
		}

		private static VarHandle[] handles(List<String> names, Map<String, Field> fields) throws IllegalAccessException {
			VarHandle[] handles = new VarHandle[names.size()];
			for (int i = 0; i < handles.length; i++) handles[i] = handle(fields.get(names.get(i)));
			return handles;
		}

		private static VarHandle handle(Field field) throws IllegalAccessException {
			return MethodHandles.privateLookupIn(field.getDeclaringClass(), MethodHandles.lookup()).unreflectVarHandle(field);
		}
	}

	static final class BoxBone implements Bone {
		private final Family family;
		private final Object box;
		private final float[] saved;

		BoxBone(Family family, Object box) {
			this.family = family;
			this.box = box;
			saved = new float[family.pose.length];
		}

		@Override
		public void save() {
			for (int i = 0; i < saved.length; i++) saved[i] = (float) family.pose[i].get(box);
		}

		@Override
		public void restore() {
			for (int i = 0; i < saved.length; i++) family.pose[i].set(box, saved[i]);
		}

		@Override
		public void add(int channel, float x, float y, float z) {
			if (channel * 3 >= family.pose.length) return;
			add(channel * 3, x);
			add(channel * 3 + 1, y);
			add(channel * 3 + 2, z);
		}

		private void add(int i, float value) {
			family.pose[i].set(box, (float) family.pose[i].get(box) + value);
		}

		@Override
		public void blend(int channel, float x, float y, float z, float weight) {
			if (channel * 3 >= family.pose.length) return;
			blend(channel * 3, x, weight);
			blend(channel * 3 + 1, y, weight);
			blend(channel * 3 + 2, z, weight);
		}

		private void blend(int i, float value, float weight) {
			float target = family.defaults != null && i < family.defaults.length ? (float) family.defaults[i].get(box) + value : value;
			family.pose[i].set(box, Mth.lerp(weight, (float) family.pose[i].get(box), target));
		}
	}
}
