package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.Constants;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

// Citadel and Lionfish boxes keep the old MCP ModelRenderer field names
public final class FieldBones implements BoneAdapter {
	private static final List<String> POSE = List.of("rotateAngleX", "rotateAngleY", "rotateAngleZ",
		"rotationPointX", "rotationPointY", "rotationPointZ");
	private static final List<List<String>> SCALES = List.of(List.of("scaleX", "scaleY", "scaleZ"), List.of("xScale", "yScale", "zScale"));
	private static final List<String> DEFAULTS = List.of("defaultRotationX", "defaultRotationY", "defaultRotationZ",
		"defaultPositionX", "defaultPositionY", "defaultPositionZ");
	private static final List<String> CORNERS = List.of("posX1", "posY1", "posZ1", "posX2", "posY2", "posZ2");
	private static final Map<Class<?>, List<Field>> FIELDS = new HashMap<>();
	private static final Map<Class<?>, Optional<Family>> FAMILIES = new HashMap<>();
	private static final Map<Class<?>, Optional<VarHandle[]>> CUBES = new HashMap<>();
	private static final Map<Class<?>, Optional<Field>> SHAPES = new HashMap<>();

	@Nullable
	@Override
	public Map<String, Bone> bones(Object model) {
		Map<String, Bone> bones = new LinkedHashMap<>();
		Map<Object, Bone> seen = new IdentityHashMap<>();
		List<Object> found = new ArrayList<>();
		// field names and map keys go first, they win over box names
		for (Field field : FIELDS.computeIfAbsent(model.getClass(), FieldBones::fields)) {
			Object value = get(field, model);
			if (add(field.getName(), value, bones, seen, found)) continue;
			if (value instanceof Map<?, ?> map) map.forEach((key, box) -> add(key instanceof String name ? name : null, box, bones, seen, found));
			else each(value, box -> add(null, box, bones, seen, found));
		}
		// Tabula and many other models only keep boxes in a parent's child list
		for (int i = 0; i < found.size(); i++) {
			Object box = found.get(i);
			Family family = family(box);
			Bone bone = seen.get(box);
			if (family.name != null && family.name.get(box) instanceof String boxName && !boxName.isEmpty()) bones.putIfAbsent(boxName, bone);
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

	static List<Vector3f> corners(Object box) {
		List<Vector3f> corners = new ArrayList<>();
		cubes(box, cube -> CUBES.computeIfAbsent(cube.getClass(), FieldBones::corners).ifPresent(at -> {
			corners.add(vector(at, 0, cube));
			corners.add(vector(at, 3, cube));
		}));
		return corners;
	}

	static List<Vector3f> faces(Object box) {
		List<Vector3f> faces = new ArrayList<>();
		cubes(box, cube -> each(shape(cube, "quads"), quad -> each(shape(quad, "vertexPositions"), vertex -> {
			if (shape(vertex, "position") instanceof Vector3f at) faces.add(new Vector3f(at));
		})));
		return faces;
	}

	private static void cubes(Object box, Consumer<Object> action) {
		VarHandle cubes = family(box).cubes, hidden = family(box).hidden;
		// isHidden only skips the own cubes of a box, it still turns
		if (cubes != null && (hidden == null || !(boolean) hidden.get(box))) each(cubes.get(box), action);
	}

	@Nullable
	private static Object shape(Object owner, String name) {
		Optional<Field> found = SHAPES.computeIfAbsent(owner.getClass(), type -> Arrays.stream(type.getDeclaredFields())
			.filter(field -> field.getName().equals(name) && field.trySetAccessible())
			.findFirst());
		return found.isEmpty() ? null : get(found.get(), owner);
	}

	private static Optional<VarHandle[]> corners(Class<?> cube) {
		try {
			Map<String, Field> fields = new HashMap<>();
			for (String name : CORNERS) fields.put(name, cube.getField(name));
			return Optional.of(Family.handles(CORNERS, fields));
		} catch (NoSuchFieldException | IllegalAccessException e) {
			return Optional.empty();
		}
	}

	private static Vector3f vector(VarHandle[] handles, int from, Object target) {
		return new Vector3f((float) handles[from].get(target), (float) handles[from + 1].get(target), (float) handles[from + 2].get(target));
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
				String pack = t.getPackageName();
				if (!container(t) && (t.isArray() || pack.startsWith("java.") || pack.startsWith("net.minecraft."))) continue;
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

	record Family(VarHandle[] pose, @Nullable VarHandle[] defaults, @Nullable VarHandle name, List<VarHandle> children,
				  @Nullable VarHandle cubes, @Nullable VarHandle hidden) {
		static Optional<Family> of(Class<?> type) {
			Map<String, Field> floats = new HashMap<>();
			Map<String, Field> strings = new HashMap<>();
			List<Field> lists = new ArrayList<>();
			Field hidden = null;
			for (Class<?> c = type; c != Object.class; c = c.getSuperclass()) {
				for (Field field : c.getDeclaredFields()) {
					if (Modifier.isStatic(field.getModifiers())) continue;
					if (field.getType() == float.class && !Modifier.isFinal(field.getModifiers())) floats.putIfAbsent(field.getName(), field);
					else if (field.getType() == String.class) strings.putIfAbsent(field.getName(), field);
					else if (field.getType() == boolean.class && field.getName().equals("isHidden")) hidden = field;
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
				// the first cubeList is from the subclass, it hides an empty superclass one
				Field cubes = lists.stream().filter(list -> list.getName().equals("cubeList")).findFirst().orElse(null);
				return Optional.of(new Family(handles(pose, floats), defaults, name == null ? null : handle(name), children,
					cubes == null ? null : handle(cubes), hidden == null ? null : handle(hidden)));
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

	static final class BoxBone implements DrawnBone {
		private final Family family;
		private final Object box;
		private final float[] saved;

		BoxBone(Family family, Object box) {
			this.family = family;
			this.box = box;
			saved = new float[family.pose.length];
		}

		@Override
		public Object part() {
			return box;
		}

		@Override
		public List<DrawnBone> children() {
			List<DrawnBone> found = new ArrayList<>();
			for (VarHandle children : family.children) {
				each(children.get(box), child -> {
					Family childFamily = child == null ? null : family(child);
					if (childFamily != null) found.add(new BoxBone(childFamily, child));
				});
			}
			return found;
		}

		@Override
		public MobPose.Values now() {
			Vector3f scale = family.pose.length > 6 ? vector(family.pose, 6, box) : new Vector3f(1);
			return new MobPose.Values(vector(family.pose, 3, box), vector(family.pose, 0, box), scale);
		}

		@Override
		public MobPose.Values initial() {
			if (family.defaults == null) return new MobPose.Values(new Vector3f(), new Vector3f(), new Vector3f(1));
			return new MobPose.Values(vector(family.defaults, 3, box), vector(family.defaults, 0, box), new Vector3f(1));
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
