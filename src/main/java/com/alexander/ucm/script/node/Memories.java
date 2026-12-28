package com.alexander.ucm.script.node;

import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.Node;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Args;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

import static com.alexander.ucm.script.ValueType.ANY;
import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.ENTITY;
import static com.alexander.ucm.script.ValueType.LIVING;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.VEC3;

@SuppressWarnings("unchecked")
final class Memories {
	// vanilla only, modded memories are typed by their current value
	private static final Map<MemoryModuleType<?>, Class<?>> VANILLA_TYPES = vanillaTypes();

	static void register(BiConsumer<String, NodeType> r) {
		r.accept("memory", NodeType.value(ANY).id("memory", IdKind.MEMORY).in("of", LIVING).side(Side.SERVER)
			.output(a -> {
				ValueType type = scriptType(a, memory(a));
				return type == null ? ANY : type;
			})
			.build(Memories::recall));
		r.accept("has_memory", NodeType.value(BOOLEAN).id("memory", IdKind.MEMORY).in("of", LIVING).side(Side.SERVER).build(a -> {
			MemoryModuleType<?> memory = memory(a);
			ValueNode<?> of = a.value("of");
			return (BoolNode) c -> of.eval(c) instanceof LivingEntity e && e.getBrain().hasMemoryValue(memory);
		}));
		r.accept("set_memory", NodeType.action().id("memory", IdKind.MEMORY).in("of", LIVING).in("value", ANY).optional("expiry", NUMBER).side(Side.SERVER)
			.build(Memories::set));
		r.accept("forget_memory", NodeType.action().id("memory", IdKind.MEMORY).in("of", LIVING).side(Side.SERVER).build(a -> {
			MemoryModuleType<?> memory = memory(a);
			ValueNode<?> of = a.value("of");
			Where where = a.where();
			return (ActionNode) c -> owner(of, memory, where, c).getBrain().eraseMemory(memory);
		}));
	}

	private static Map<MemoryModuleType<?>, Class<?>> vanillaTypes() {
		Map<MemoryModuleType<?>, Class<?>> types = new IdentityHashMap<>();
		for (Field field : MemoryModuleType.class.getFields()) {
			if (!Modifier.isStatic(field.getModifiers()) || !(field.getGenericType() instanceof ParameterizedType generic)) continue;
			Type held = generic.getActualTypeArguments()[0];
			Class<?> raw = held instanceof ParameterizedType p ? (Class<?>) p.getRawType() : (Class<?>) held;
			try {
				types.put((MemoryModuleType<?>) field.get(null), raw);
			} catch (IllegalAccessException e) {
				throw new IllegalStateException(e);
			}
		}
		return types;
	}

	private static MemoryModuleType<?> memory(Args a) {
		return BuiltInRegistries.MEMORY_MODULE_TYPE.getOptional(a.id("memory")).orElseThrow(() -> a.error("memory", "unknown memory " + a.name("memory")));
	}

	@Nullable
	private static ValueType scriptType(Args a, MemoryModuleType<?> memory) {
		Class<?> held = VANILLA_TYPES.get(memory);
		if (held == null) return null;
		ValueType type = scriptType(held);
		if (type == null) throw a.error("memory", memory + " holds a " + held.getSimpleName() + ", which scripts can't use");
		return type;
	}

	@Nullable
	private static ValueType scriptType(Class<?> held) {
		if (LivingEntity.class.isAssignableFrom(held)) return LIVING;
		if (Entity.class.isAssignableFrom(held) || held == UUID.class) return ENTITY;
		if (held == Vec3.class || BlockPos.class.isAssignableFrom(held) || held == GlobalPos.class || held == WalkTarget.class
			|| PositionTracker.class.isAssignableFrom(held)) return VEC3;
		if (held == Boolean.class || held == Unit.class) return BOOLEAN;
		if (held == Integer.class || held == Long.class) return NUMBER;
		return null;
	}

	private static Node recall(Args a) {
		MemoryModuleType<?> memory = memory(a);
		ValueType type = scriptType(a, memory);
		ValueNode<?> of = a.value("of");
		Where where = a.where();
		if (type == BOOLEAN) return (BoolNode) c -> read(owner(of, memory, where, c), memory) instanceof Boolean b && b;
		if (type == NUMBER) return (NumberNode) c -> read(owner(of, memory, where, c), memory) instanceof Double d ? d : 0;
		return (ValueNode<Object>) c -> read(owner(of, memory, where, c), memory);
	}

	@Nullable
	private static Object read(LivingEntity owner, MemoryModuleType<?> memory) {
		return scriptValue(owner, owner.getBrain().getMemory(memory).orElse(null));
	}

	// block positions read as the bottom center, like a mob standing there
	@Nullable
	private static Object scriptValue(LivingEntity owner, @Nullable Object held) {
		return switch (held) {
			case Entity entity -> entity;
			case UUID uuid -> ((ServerLevel) owner.level()).getEntity(uuid);
			case Vec3 pos -> pos;
			case BlockPos pos -> Vec3.atBottomCenterOf(pos);
			case GlobalPos pos -> pos.dimension() == owner.level().dimension() ? Vec3.atBottomCenterOf(pos.pos()) : null;
			case WalkTarget walk -> scriptValue(owner, walk.getTarget());
			case BlockPosTracker tracker -> Vec3.atBottomCenterOf(tracker.currentBlockPosition());
			case PositionTracker tracker -> tracker.currentPosition();
			case Boolean value -> value;
			case Unit unit -> true;
			case Integer value -> value.doubleValue();
			case Long value -> value.doubleValue();
			case null, default -> null;
		};
	}

	private static ActionNode set(Args a) {
		MemoryModuleType<Object> memory = (MemoryModuleType<Object>) memory(a);
		ValueType type = scriptType(a, memory);
		ValueNode<?> of = a.value("of");
		ValueNode<?> value = a.nullable("value", type == null ? ANY : type);
		NumberNode expiry = a.has("expiry") ? a.number("expiry") : null;
		Where where = a.where();
		return c -> {
			LivingEntity owner = owner(of, memory, where, c);
			Brain<?> brain = owner.getBrain();
			Object held = write(owner, memory, value.eval(c), where);
			if (held == null) {
				brain.eraseMemory(memory);
				return;
			}
			if (expiry == null) {
				brain.setMemory(memory, held);
				return;
			}
			double ticks = expiry.eval(c);
			if (!(ticks > 0)) throw new ScriptException("expiry has to be above 0, got " + ticks, where);
			brain.setMemoryWithExpiry(memory, held, (long) Math.ceil(ticks));
		};
	}

	@Nullable
	private static Object write(LivingEntity owner, MemoryModuleType<?> memory, @Nullable Object value, Where where) {
		if (value == null) return null;
		boolean finite = switch (value) {
			case Vec3 pos -> Double.isFinite(pos.x) && Double.isFinite(pos.y) && Double.isFinite(pos.z);
			case Number number -> Double.isFinite(number.doubleValue());
			default -> true;
		};
		if (!finite) throw new ScriptException("can't set " + memory + " to " + value, where);
		Class<?> held = VANILLA_TYPES.containsKey(memory) ? VANILLA_TYPES.get(memory)
			: owner.getBrain().getMemory(memory).map(Object::getClass)
				.orElseThrow(() -> new ScriptException("the type of " + memory + " isn't known until it has a value", where));
		if (held == Unit.class && value instanceof Boolean present) return present ? Unit.INSTANCE : null;
		if (held == UUID.class && value instanceof Entity entity) return entity.getUUID();
		if (held.isInstance(value)) return value;
		if (value instanceof Vec3 pos) {
			if (BlockPos.class.isAssignableFrom(held)) return BlockPos.containing(pos);
			if (held == GlobalPos.class) return GlobalPos.of(owner.level().dimension(), BlockPos.containing(pos));
			if (held == WalkTarget.class) return new WalkTarget(pos, 1, 0);
			if (held.isAssignableFrom(BlockPosTracker.class)) return new BlockPosTracker(pos);
		}
		if (value instanceof Number number) {
			if (held == Integer.class) return number.intValue();
			if (held == Long.class) return number.longValue();
		}
		throw new ScriptException(memory + " holds a " + held.getSimpleName() + ", not a " + value.getClass().getSimpleName(), where);
	}

	private static LivingEntity owner(ValueNode<?> of, MemoryModuleType<?> memory, Where where, Ctx c) {
		LivingEntity owner = (LivingEntity) of.eval(c);
		if (owner == null) throw new ScriptException("there's no entity to use the memory of", where);
		if (!owner.getBrain().checkMemory(memory, MemoryStatus.REGISTERED)) {
			throw new ScriptException(BuiltInRegistries.ENTITY_TYPE.getKey(owner.getType()) + " has no " + memory + " memory", where);
		}
		return owner;
	}
}
