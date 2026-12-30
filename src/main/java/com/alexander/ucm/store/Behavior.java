package com.alexander.ucm.store;

import com.alexander.ucm.mixin.EntityAccessor;
import com.alexander.ucm.mixin.LivingEntityAccessor;
import com.alexander.ucm.mixin.MobAccessor;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.ValueType;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.VarInt;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.material.PushReaction;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

import static com.alexander.ucm.script.ValueType.ENTITY;
import static com.alexander.ucm.script.ValueType.LIVING;

@SuppressWarnings("unchecked")
public enum Behavior {
	PUSHABLE(ENTITY, Entity::isPushable),
	FIRE_IMMUNE(ENTITY, Entity::fireImmune),
	WIDTH(ENTITY, (Entity e) -> e.getDimensions(Pose.STANDING).width() / scale(e)),
	HEIGHT(ENTITY, (Entity e) -> e.getDimensions(Pose.STANDING).height() / scale(e)),
	EYE_HEIGHT(ENTITY, (Entity e) -> e.getDimensions(Pose.STANDING).eyeHeight() / scale(e)),
	PISTON_REACTION(ENTITY, PushReaction.class, Behavior::lowercase, Entity::getPistonPushReaction),
	SOUND_SOURCE(ENTITY, SoundSource.class, SoundSource::getName, Entity::getSoundSource),
	// Mob.getExperienceReward rolls random and baby zombies multiply xpReward in it, read the fields
	EXPERIENCE_REWARD(LIVING, (LivingEntity e) -> e instanceof Mob mob
		? ((MobAccessor) mob).ucm$getXpReward()
		: ((LivingEntityAccessor) e).ucm$getBaseExperienceReward()),
	DEATH_DURATION(LIVING, (LivingEntity e) -> 20),
	PICKABLE(ENTITY, Entity::isPickable),
	SOLID(ENTITY, Entity::canBeCollidedWith),
	PROJECTILE_HITTABLE(ENTITY, Entity::canBeHitByProjectile),
	// null is safe, vanilla never looks at the explosion
	IGNORES_EXPLOSIONS(ENTITY, (Entity e) -> e.ignoreExplosion(null)),
	DAMPENS_VIBRATIONS(ENTITY, Entity::dampensVibrations),
	CAN_FREEZE(ENTITY, Entity::canFreeze),
	DISPLAY_FIRE(ENTITY, Entity::displayFireAnimation),
	SPRINT_PARTICLES(ENTITY, Entity::canSpawnSprintParticle),
	AFFECTED_BY_FLUIDS(LIVING, (LivingEntity e) -> ((LivingEntityAccessor) e).ucm$isAffectedByFluids()),
	SEEN_AS_ENEMY(LIVING, LivingEntity::canBeSeenAsEnemy),
	SEEN_BY_ANYONE(LIVING, LivingEntity::canBeSeenByAnyone),
	HURT_BY_WATER(LIVING, LivingEntity::isSensitiveToWater),
	IMMOBILE(LIVING, (LivingEntity e) -> ((LivingEntityAccessor) e).ucm$isImmobile()),
	INVERTED_HEAL_AND_HARM(LIVING, LivingEntity::isInvertedHealAndHarm),
	CAN_DISABLE_SHIELD(LIVING, LivingEntity::canDisableShield),
	PICK_RADIUS(ENTITY, Entity::getPickRadius),
	MAX_AIR(ENTITY, Entity::getMaxAirSupply),
	TICKS_TO_FREEZE(ENTITY, Entity::getTicksRequiredToFreeze),
	BLOCK_SPEED_FACTOR(ENTITY, (Entity e) -> ((EntityAccessor) e).ucm$getBlockSpeedFactor()),
	BLOCK_JUMP_FACTOR(ENTITY, (Entity e) -> ((EntityAccessor) e).ucm$getBlockJumpFactor()),
	SOUND_VOLUME(LIVING, (LivingEntity e) -> ((LivingEntityAccessor) e).ucm$getSoundVolume()),
	VOICE_PITCH(LIVING, LivingEntity::getVoicePitch),
	SWING_DURATION(LIVING, LivingEntity::getCurrentSwingDuration);

	private final String id = name().toLowerCase(Locale.ROOT);
	private final ValueType owner;
	private final Kind kind;
	private final Function<Object, Object> vanilla;
	private final Enum<?>[] constants;
	private final String[] names;

	<E extends Entity> Behavior(ValueType owner, Predicate<E> vanilla) {
		this(owner, Kind.BOOL, e -> vanilla.test((E) e), new Enum<?>[0], new String[0]);
	}

	<E extends Entity> Behavior(ValueType owner, ToDoubleFunction<E> vanilla) {
		this(owner, Kind.NUMBER, e -> vanilla.applyAsDouble((E) e), new Enum<?>[0], new String[0]);
	}

	<E extends Entity, T extends Enum<T>> Behavior(ValueType owner, Class<T> type, Function<T, String> name, Function<E, T> vanilla) {
		this(owner, Kind.NAME, e -> vanilla.apply((E) e), type.getEnumConstants(),
			Arrays.stream(type.getEnumConstants()).map(name).toArray(String[]::new));
	}

	Behavior(ValueType owner, Kind kind, Function<Object, Object> vanilla, Enum<?>[] constants, String[] names) {
		this.owner = owner;
		this.kind = kind;
		this.vanilla = vanilla;
		this.constants = constants;
		this.names = names;
	}

	static float scale(Entity entity) {
		return entity instanceof LivingEntity living ? living.getScale() : 1;
	}

	private static String lowercase(Enum<?> value) {
		return value.name().toLowerCase(Locale.ROOT);
	}

	public String id() {
		return id;
	}

	public ValueType owner() {
		return owner;
	}

	public ValueType type() {
		return kind.type;
	}

	public boolean apply(Entity entity, boolean vanilla) {
		Object value = value(entity);
		return value == null ? vanilla : (Boolean) value;
	}

	public double apply(Entity entity, double vanilla) {
		Object value = value(entity);
		return value == null ? vanilla : (Double) value;
	}

	public <T extends Enum<T>> T apply(Entity entity, T vanilla) {
		Object value = value(entity);
		return value == null ? vanilla : (T) value;
	}

	@Nullable
	private Object value(Entity entity) {
		Behaviors behaviors = PlatformHelper.getInstance().behaviors(entity);
		return behaviors == null ? null : behaviors.get(this);
	}

	public Object get(Entity entity) {
		Object value = value(entity);
		return value == null ? vanilla.apply(entity) : value;
	}

	public void set(Entity entity, Object value) {
		if (nonNegative()) value = Math.max(0, (Double) value);
		if (value.equals(value(entity))) return;
		Behaviors behaviors = PlatformHelper.getInstance().behaviors(entity);
		PlatformHelper.getInstance().setBehaviors(entity, (behaviors == null ? Behaviors.NONE : behaviors).with(this, value));
		if (resizes()) entity.refreshDimensions();
	}

	public void reset(Entity entity) {
		Behaviors behaviors = PlatformHelper.getInstance().behaviors(entity);
		if (behaviors == null || behaviors.get(this) == null) return;
		PlatformHelper.getInstance().setBehaviors(entity, behaviors.without(this));
		if (resizes()) entity.refreshDimensions();
	}

	private boolean resizes() {
		return this == WIDTH || this == HEIGHT || this == EYE_HEIGHT;
	}

	private boolean nonNegative() {
		return this == MAX_AIR || this == PICK_RADIUS || this == SOUND_VOLUME || this == VOICE_PITCH;
	}

	// huge boxes make every collision check crawl
	public double limit() {
		return resizes() ? 64 : Double.POSITIVE_INFINITY;
	}

	public List<String> names() {
		return List.of(names);
	}

	@Nullable
	public Enum<?> named(String name) {
		for (int i = 0; i < names.length; i++) {
			if (names[i].equals(name)) return constants[i];
		}
		return null;
	}

	public String nameOf(Object value) {
		return names[((Enum<?>) value).ordinal()];
	}

	Tag save(Object value) {
		return switch (kind) {
			case BOOL -> ByteTag.valueOf((Boolean) value);
			case NUMBER -> DoubleTag.valueOf((Double) value);
			case NAME -> StringTag.valueOf(nameOf(value));
		};
	}

	@Nullable
	Object load(Tag tag) {
		return switch (kind) {
			case BOOL -> tag instanceof NumericTag n ? (Object) (n.getAsByte() != 0) : null;
			case NUMBER -> tag instanceof NumericTag n ? (Object) n.getAsDouble() : null;
			case NAME -> named(tag.getAsString());
		};
	}

	void write(ByteBuf buf, Object value) {
		switch (kind) {
			case BOOL -> buf.writeBoolean((Boolean) value);
			case NUMBER -> buf.writeDouble((Double) value);
			case NAME -> VarInt.write(buf, ((Enum<?>) value).ordinal());
		}
	}

	Object read(ByteBuf buf) {
		return switch (kind) {
			case BOOL -> buf.readBoolean();
			case NUMBER -> buf.readDouble();
			case NAME -> constants[VarInt.read(buf)];
		};
	}

	private enum Kind {
		BOOL(ValueType.BOOLEAN),
		NUMBER(ValueType.NUMBER),
		NAME(ValueType.STRING);

		private final ValueType type;

		Kind(ValueType type) {
			this.type = type;
		}
	}
}
