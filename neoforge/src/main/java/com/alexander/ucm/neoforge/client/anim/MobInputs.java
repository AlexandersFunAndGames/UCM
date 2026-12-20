package com.alexander.ucm.neoforge.client.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.NativeMoves;
import com.alexander.ucm.anim.NativeMoves.Kind;
import com.alexander.ucm.anim.NativeMoves.Move;
import com.alexander.ucm.mixin.AnimationStateAccessor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Entity;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// call order: leaveOut, pose the model, restore
public final class MobInputs {
	public static final String IDLE = "idle", WALK = "walk";
	// AnimationState uses this as lastTime when stopped
	private static final long STOPPED = Long.MAX_VALUE;
	private static final Map<Class<?>, MobInputs> SHAPES = new HashMap<>();
	public static float partialTick = Float.NaN;

	private final Map<String, Move> moves = new HashMap<>();
	private final Map<Object, String> animationNames = new IdentityHashMap<>();
	private final List<String> stateNames = new ArrayList<>();
	private final List<Field> stateFields = new ArrayList<>();
	@Nullable
	private final Field frame;
	@Nullable
	private Field animation, animationTick;
	private Object none;

	private final long[] lastTimes, accumulated;
	private final boolean[] stopped;
	private Object savedAnimation;
	private int savedTick, savedFrame, savedTickCount;
	private long shift;

	public static MobInputs of(Entity entity) {
		MobInputs inputs = SHAPES.get(entity.getClass());
		if (inputs == null) SHAPES.put(entity.getClass(), inputs = new MobInputs(entity));
		return inputs;
	}

	private MobInputs(Entity entity) {
		List<Object> animations = new ArrayList<>();
		for (Move move : NativeMoves.list(entity)) {
			if (move.kind() != Kind.ANIMATION && move.kind() != Kind.STATE) continue;
			// camels and draugr have states literally named idle or walk
			String name = move.name().equals(IDLE) || move.name().equals(WALK) ? move.name() + "_state" : move.name();
			if (move.kind() == Kind.ANIMATION) {
				animations.add(move.target());
				animationNames.put(move.target(), name);
			} else {
				stateNames.add(name);
				stateFields.add((Field) move.target());
			}
			moves.put(name, move);
		}
		lastTimes = new long[stateNames.size()];
		accumulated = new long[stateNames.size()];
		stopped = new boolean[stateNames.size()];
		frame = fields(entity).stream().filter(field -> field.getName().equals("frame") && field.getType() == int.class).findFirst().orElse(null);
		if (animations.isEmpty()) return;
		try {
			Method current = entity.getClass().getMethod("getAnimation");
			Object playing = current.invoke(entity);
			none = entity.getClass().getField("NO_ANIMATION").get(null);
			animation = fieldBehind(entity, current, playing == animations.getFirst() ? none : animations.getFirst());
			animationTick = fieldBehind(entity, entity.getClass().getMethod("getAnimationTick"), -54321);
			if (animation != null && animationTick != null) return;
			Constants.LOGGER.warn("Can't find where {} keeps its animation, leaving those out", entity.getClass().getName());
		} catch (ReflectiveOperationException e) {
			Constants.LOGGER.warn("Can't read the animation of {}, leaving those out", entity.getClass().getName(), e);
		}
		animation = null;
		moves.values().removeIf(move -> move.kind() == Kind.ANIMATION);
	}

	// write the field directly, the mod's setter would run its own code
	@Nullable
	private static Field fieldBehind(Entity entity, Method getter, Object probe) throws ReflectiveOperationException {
		for (Field field : fields(entity)) {
			if (!(probe instanceof Integer ? field.getType() == int.class : field.getType().isInstance(probe))) continue;
			Object before = field.get(entity);
			field.set(entity, probe);
			try {
				if (probe.equals(getter.invoke(entity))) return field;
			} finally {
				field.set(entity, before);
			}
		}
		return null;
	}

	private static List<Field> fields(Entity entity) {
		List<Field> fields = new ArrayList<>();
		for (Class<?> c = entity.getClass(); !c.getName().startsWith("net.minecraft."); c = c.getSuperclass()) {
			for (Field field : c.getDeclaredFields()) {
				if ((field.getModifiers() & (Modifier.STATIC | Modifier.FINAL)) == 0 && field.trySetAccessible()) fields.add(field);
			}
		}
		return fields;
	}

	public Map<String, Move> moves() {
		return moves;
	}

	boolean countsFrames() {
		return frame != null;
	}

	// null without an animation. don't call this or tick() between leaveOut and restore
	@Nullable
	String playing(Entity entity) {
		return animation == null ? null : animationNames.get(get(animation, entity));
	}

	int tick(Entity entity) {
		return (int) get(animationTick, entity);
	}

	// pass the returned age to the model
	public float leaveOut(Entity entity, @Nullable Set<String> names, float age) {
		savedTickCount = entity.tickCount;
		shift = 0;
		float modelAge = age;
		boolean attacks = false;
		if (frame != null) savedFrame = (int) get(frame, entity);
		if (animation != null) {
			savedAnimation = get(animation, entity);
			savedTick = (int) get(animationTick, entity);
			String playing = animationNames.get(savedAnimation);
			if (names == null || names.contains(playing)) set(animation, entity, none);
			else attacks = frame != null && playing != null;
		}
		if (names == null || names.contains(IDLE)) {
			clock(entity, attacks ? savedTick : 0);
			modelAge = attacks ? savedTick + age - savedTickCount : 0;
			// states count from the last age they saw, shift them along
			shift = Mth.lfloor(age * 50) - Mth.lfloor(modelAge * 50);
		}
		for (int i = 0; i < lastTimes.length; i++) {
			AnimationStateAccessor state = state(entity, i);
			lastTimes[i] = state.ucm$getLastTime();
			accumulated[i] = state.ucm$getAccumulatedTime();
			stopped[i] = names == null || names.contains(stateNames.get(i)) || lastTimes[i] == STOPPED;
			state.ucm$setLastTime(stopped[i] ? STOPPED : lastTimes[i] - shift);
		}
		return modelAge;
	}

	void clock(Entity entity, int ticks) {
		entity.tickCount = ticks;
		if (frame != null) set(frame, entity, ticks);
	}

	void put(Entity entity, Move move, float ticks, float age) {
		if (move.kind() == Kind.ANIMATION) {
			set(animation, entity, move.target());
			set(animationTick, entity, (int) ticks);
			return;
		}
		AnimationStateAccessor state = (AnimationStateAccessor) state(entity, move);
		state.ucm$setLastTime(Mth.lfloor(age * 50));
		state.ucm$setAccumulatedTime((long) (ticks * 50));
	}

	public void restore(Entity entity) {
		entity.tickCount = savedTickCount;
		if (frame != null) set(frame, entity, savedFrame);
		if (animation != null) {
			set(animation, entity, savedAnimation);
			set(animationTick, entity, savedTick);
		}
		for (int i = 0; i < lastTimes.length; i++) {
			AnimationStateAccessor state = state(entity, i);
			// running states advanced during the pose, keep that and undo the shift
			if (stopped[i]) {
				state.ucm$setLastTime(lastTimes[i]);
				state.ucm$setAccumulatedTime(accumulated[i]);
			} else {
				state.ucm$setLastTime(state.ucm$getLastTime() + shift);
			}
		}
	}

	static AnimationState state(Entity entity, Move move) {
		return (AnimationState) get((Field) move.target(), entity);
	}

	private AnimationStateAccessor state(Entity entity, int i) {
		return (AnimationStateAccessor) get(stateFields.get(i), entity);
	}

	private static Object get(Field field, Entity entity) {
		try {
			return field.get(entity);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	private static void set(Field field, Entity entity, Object value) {
		try {
			field.set(entity, value);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}
}
