package com.alexander.ucm.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.platform.PlatformHelper;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

// reflection keeps the animation libs optional
public final class NativeMoves {
	private static final String ATTACK_STATE = "attack_state/";
	private static final Map<Class<?>, Table> TABLES = new ConcurrentHashMap<>();

	public enum Kind {
		ANIMATION, ATTACK_STATE, GECKOLIB, MCREATOR, STATE
	}

	// ticks, -1 when the mob doesn't say
	public record Move(String name, Kind kind, int duration, @Nullable Object target) {
	}

	public record Replay(String name, int age) {
	}

	private record Sent(Move move, long time) {
	}

	// STATE and MCREATOR moves only play on clients, resent to late trackers
	private static final Map<Entity, Sent> SENT = new HashMap<>();

	private record Trigger(String controller, String anim) {
	}

	public static final class MoveException extends RuntimeException {
		MoveException(Throwable cause) {
			super(cause.toString(), cause);
		}
	}

	private record Table(Map<String, Move> moves, @Nullable Animated animated, @Nullable AttackState attackState, @Nullable Method trigger,
		boolean anyProcedure) {
	}

	private record AttackState(Method get, Method set) {
	}

	private record Animated(Method get, Object none, Object handler, Method send) {
	}

	public static List<Move> list(Object entity) {
		Table table = table(entity);
		List<Move> moves = new ArrayList<>(table.moves.values());
		if (table.attackState != null) moves.add(new Move(ATTACK_STATE + "<n>", Kind.ATTACK_STATE, -1, null));
		if (table.anyProcedure) moves.add(new Move("<animation>", Kind.MCREATOR, -1, null));
		moves.sort(Comparator.comparing(Move::kind).thenComparing(Move::name));
		return moves;
	}

	@Nullable
	public static Move find(Object entity, String name) {
		Table table = table(entity);
		if (table.attackState != null && name.startsWith(ATTACK_STATE)) {
			try {
				int state = Integer.parseInt(name.substring(ATTACK_STATE.length()));
				return state < 0 ? null : new Move(name, Kind.ATTACK_STATE, -1, state);
			} catch (NumberFormatException e) {
				return null;
			}
		}
		Move move = table.moves.get(name);
		if (move == null && table.anyProcedure && !name.isBlank() && !name.equals("<animation>")) return new Move(name, Kind.MCREATOR, -1, null);
		return move;
	}

	public static void play(Object entity, Move move) {
		if (move.kind == Kind.STATE || move.kind == Kind.MCREATOR) {
			Entity target = (Entity) entity;
			SENT.put(target, new Sent(move, target.level().getGameTime()));
			PlatformHelper.getInstance().playNativeState(target, move.name);
			return;
		}
		Table table = table(entity);
		try {
			switch (move.kind) {
				case ANIMATION -> table.animated.send.invoke(table.animated.handler, entity, move.target);
				case ATTACK_STATE -> table.attackState.set.invoke(entity, move.target);
				case GECKOLIB -> table.trigger.invoke(entity, ((Trigger) move.target).controller, ((Trigger) move.target).anim);
			}
		} catch (InvocationTargetException e) {
			throw new MoveException(e.getCause());
		} catch (IllegalAccessException e) {
			throw new MoveException(e);
		}
	}

	@Nullable
	public static Replay replay(Entity entity) {
		Sent sent = SENT.get(entity);
		if (sent == null) return null;
		int age = (int) (entity.level().getGameTime() - sent.time);
		// mcreator moves restart from the beginning, only replay while still running
		return sent.move.kind == Kind.MCREATOR && age >= sent.move.duration ? null : new Replay(sent.move.name, age);
	}

	public static void forget(Entity entity) {
		SENT.remove(entity);
	}

	public static void clear() {
		SENT.clear();
	}

	public static boolean playing(Object entity, @Nullable Move move) {
		Table table = table(entity);
		if (move != null) return switch (move.kind) {
			case ANIMATION -> current(table.animated.get, entity) == move.target;
			case ATTACK_STATE -> Objects.equals(current(table.attackState.get, entity), move.target);
			default -> false;
		};
		return table.animated != null && current(table.animated.get, entity) != table.animated.none
			|| table.attackState != null && !Objects.equals(current(table.attackState.get, entity), 0);
	}

	public static void start(Entity entity, String name, int age) {
		Move move = find(entity, name);
		if (move == null) return;
		// a replay must not restart a state the mob started itself
		if (move.kind == Kind.STATE && read((Field) move.target, entity) instanceof AnimationState state && (age == 0 || !state.isStarted()))
			state.start(entity.tickCount - age);
		// the mob's geckolib predicate plays this, then resets it to "empty"
		if (move.kind == Kind.MCREATOR) {
			try {
				entity.getClass().getField("animationprocedure").set(entity, name);
			} catch (ReflectiveOperationException e) {
				throw new MoveException(e);
			}
		}
	}

	private static Object current(Method getter, Object entity) {
		try {
			return getter.invoke(entity);
		} catch (InvocationTargetException e) {
			throw new MoveException(e.getCause());
		} catch (IllegalAccessException e) {
			throw new MoveException(e);
		}
	}

	private static Object read(Field field, Object target) {
		try {
			return field.get(target);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Table table(Object entity) {
		Table table = TABLES.get(entity.getClass());
		if (table != null) return table;
		// built outside computeIfAbsent, it runs the mob's own code
		Table built = build(entity);
		table = TABLES.putIfAbsent(entity.getClass(), built);
		return table == null ? built : table;
	}

	private static Table build(Object entity) {
		Map<String, Move> moves = new LinkedHashMap<>();
		Animated animated = animated(entity, moves);
		AttackState attackState = attackState(entity.getClass());
		Method trigger = geckolib(entity, moves);
		boolean anyProcedure = mcreator(entity, moves);
		states(entity.getClass(), moves);
		return new Table(moves, animated, attackState, trigger, anyProcedure);
	}

	// mod code can throw anything, like NoClassDefFoundError on servers
	private static void skip(Class<?> type, String kind, Throwable e) {
		Constants.LOGGER.warn("Couldn't read the {} moves of {}, leaving them out", kind, type.getName(),
			e instanceof InvocationTargetException ite ? ite.getCause() : e);
	}

	private static void states(Class<?> type, Map<String, Move> moves) {
		Map<String, Move> found = new LinkedHashMap<>();
		try {
			for (Class<?> c = type; c != Object.class; c = c.getSuperclass()) {
				for (Field field : c.getDeclaredFields()) {
					if (field.getType() != AnimationState.class || Modifier.isStatic(field.getModifiers()) || !field.trySetAccessible()) continue;
					String name = snake(field.getName().replaceFirst("(Animation)?State$", ""));
					found.putIfAbsent(name, new Move(name, Kind.STATE, -1, field));
				}
			}
		} catch (LinkageError e) {
			skip(type, "state", e);
			return;
		}
		found.forEach(moves::putIfAbsent);
	}

	@Nullable
	private static Animated animated(Object entity, Map<String, Move> moves) {
		Class<?> type = entity.getClass();
		Map<String, Move> found = new LinkedHashMap<>();
		try {
			Method all = type.getMethod("getAnimations");
			Class<?> animation = all.getReturnType().getComponentType();
			if (animation == null || animation.isPrimitive()) return null;
			Method duration = animation.getMethod("getDuration");
			Object none = type.getField("NO_ANIMATION").get(null);
			Class<?> handlerType = Class.forName(animation.getPackageName() + ".AnimationHandler", true, animation.getClassLoader());
			Object handler = handlerType.getField("INSTANCE").get(null);
			Method send = null;
			for (Method method : handlerType.getMethods()) {
				Class<?>[] params = method.getParameterTypes();
				if (method.getName().equals("sendAnimationMessage") && params.length == 2 && params[0].isInstance(entity) && params[1] == animation) send = method;
			}
			if (send == null) return null;
			List<Object> known = Arrays.asList((Object[]) all.invoke(entity));
			List<Field> fields = new ArrayList<>(Arrays.asList(type.getFields()));
			fields.sort(Comparator.comparing(Field::getName));
			for (Field field : fields) {
				if (!Modifier.isStatic(field.getModifiers()) || !animation.isAssignableFrom(field.getType()) || !field.trySetAccessible()) continue;
				Object move = field.get(null);
				if (move == none || !known.contains(move)) continue;
				String name = field.getName().toLowerCase(Locale.ROOT);
				found.putIfAbsent(name, new Move(name, Kind.ANIMATION, (int) duration.invoke(move), move));
			}
			Animated animated = new Animated(type.getMethod("getAnimation"), none, handler, send);
			found.forEach(moves::putIfAbsent);
			return animated;
		} catch (NoSuchMethodException | NoSuchFieldException | ClassNotFoundException e) {
			return null;
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			skip(type, "animation", e);
			return null;
		}
	}

	// cataclysm syncs this state, setting it server side is enough
	@Nullable
	private static AttackState attackState(Class<?> type) {
		try {
			type.getField("ATTACK_STATE");
			Method get = type.getMethod("getAttackState");
			if (get.getReturnType() != int.class) return null;
			return new AttackState(get, type.getMethod("setAttackState", int.class));
		} catch (NoSuchMethodException | NoSuchFieldException e) {
			return null;
		} catch (LinkageError e) {
			skip(type, "attack state", e);
			return null;
		}
	}

	// triggerAnim syncs itself but only knows triggerableAnim names
	@Nullable
	private static Method geckolib(Object entity, Map<String, Move> moves) {
		Class<?> type = entity.getClass();
		Map<String, Move> found = new LinkedHashMap<>();
		try {
			Method trigger = type.getMethod("triggerAnim", String.class, String.class);
			Method cacheGetter = type.getMethod("getAnimatableInstanceCache");
			Object cache = cacheGetter.invoke(entity);
			Method managerGetter = cacheGetter.getReturnType().getMethod("getManagerForId", long.class);
			Object manager = managerGetter.invoke(cache, ((Number) type.getMethod("getId").invoke(entity)).longValue());
			Map<?, ?> controllers = (Map<?, ?>) managerGetter.getReturnType().getMethod("getAnimationControllers").invoke(manager);
			for (Map.Entry<?, ?> controller : controllers.entrySet()) {
				Field field = triggerables(controller.getValue().getClass());
				if (field == null || !(field.get(controller.getValue()) instanceof Map<?, ?> anims)) continue;
				for (Object anim : anims.keySet()) {
					String name = controller.getKey() + "/" + anim;
					found.putIfAbsent(name, new Move(name, Kind.GECKOLIB, -1, new Trigger((String) controller.getKey(), (String) anim)));
				}
			}
			found.forEach(moves::putIfAbsent);
			return trigger;
		} catch (NoSuchMethodException e) {
			return null;
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			skip(type, "geckolib", e);
			return null;
		}
	}

	// read from the animation file so dedicated servers can list them
	// true when mcreator's file isn't there, then any name goes
	private static boolean mcreator(Object entity, Map<String, Move> moves) {
		Class<?> type = entity.getClass();
		try {
			type.getMethod("setAnimation", String.class);
			type.getMethod("getSyncedAnimation");
			if (type.getField("animationprocedure").getType() != String.class || !(entity instanceof Entity e)) return false;
			ResourceLocation id = EntityType.getKey(e.getType());
			URL file = type.getClassLoader().getResource("assets/" + id.getNamespace() + "/animations/" + id.getPath() + ".animation.json");
			if (file == null) return true;
			Map<String, Move> found = new LinkedHashMap<>();
			try (Reader reader = new InputStreamReader(file.openStream(), StandardCharsets.UTF_8)) {
				if (!(JsonParser.parseReader(reader) instanceof JsonObject root) || !(root.get("animations") instanceof JsonObject list)) return true;
				for (Map.Entry<String, JsonElement> animation : list.entrySet()) {
					int ticks = animation.getValue() instanceof JsonObject a && a.get("animation_length") instanceof JsonPrimitive p && p.isNumber()
						? Math.round(p.getAsFloat() * 20)
						: -1;
					found.put(animation.getKey(), new Move(animation.getKey(), Kind.MCREATOR, ticks, null));
				}
			}
			found.forEach(moves::putIfAbsent);
			return false;
		} catch (NoSuchMethodException | NoSuchFieldException e) {
			return false;
		} catch (IOException | RuntimeException | LinkageError e) {
			skip(type, "mcreator", e);
			return false;
		}
	}

	@Nullable
	private static Field triggerables(Class<?> type) {
		for (Class<?> c = type; c != Object.class; c = c.getSuperclass()) {
			try {
				Field field = c.getDeclaredField("triggerableAnimations");
				return field.trySetAccessible() ? field : null;
			} catch (NoSuchFieldException ignored) {
			}
		}
		return null;
	}

	private static String snake(String camel) {
		return camel.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
	}

	private NativeMoves() {
	}
}
