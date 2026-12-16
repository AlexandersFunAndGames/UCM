package com.alexander.ucm.script.node;

import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.Property;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Args;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.function.BiConsumer;

import static com.alexander.ucm.script.ValueType.ANY;
import static com.alexander.ucm.script.ValueType.ENTITY;
import static com.alexander.ucm.script.ValueType.LEVEL;
import static com.alexander.ucm.script.ValueType.LIVING;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.VEC3;

final class Entities {
	private static final double MAX_MOTION = 10;

	static void register(BiConsumer<String, NodeType> r) {
		r.accept("play_sound", NodeType.action().id("sound").in("at", ANY).optional("level", LEVEL).in("volume", NUMBER, 1).in("pitch", NUMBER, 1)
			.side(Side.SERVER)
			.build(Entities::playSound));
	}

	static void properties(BiConsumer<String, Property> p) {
		p.accept("position", Property.of(ENTITY, VEC3, Entity::position, null));
		p.accept("motion", Property.of(ENTITY, VEC3, Entity::getDeltaMovement, Entities::setMotion).limit(MAX_MOTION));
		p.accept("motion_x", Property.number(ENTITY, (Entity e) -> e.getDeltaMovement().x, (Entity e, double x) -> setMotion(e, e.getDeltaMovement().with(Direction.Axis.X, x))).limit(MAX_MOTION));
		p.accept("motion_y", Property.number(ENTITY, (Entity e) -> e.getDeltaMovement().y, (Entity e, double y) -> setMotion(e, e.getDeltaMovement().with(Direction.Axis.Y, y))).limit(MAX_MOTION));
		p.accept("motion_z", Property.number(ENTITY, (Entity e) -> e.getDeltaMovement().z, (Entity e, double z) -> setMotion(e, e.getDeltaMovement().with(Direction.Axis.Z, z))).limit(MAX_MOTION));
		p.accept("on_ground", Property.bool(ENTITY, Entity::onGround, null));
		p.accept("no_gravity", Property.bool(ENTITY, Entity::isNoGravity, Entity::setNoGravity));
		p.accept("is_baby", Property.bool(LIVING, LivingEntity::isBaby, null));
		p.accept("health", Property.number(LIVING, LivingEntity::getHealth, (LivingEntity e, double health) -> e.setHealth((float) health)));
		p.accept("max_health", Property.number(LIVING, LivingEntity::getMaxHealth, null));
	}

	private static void setMotion(Entity e, Vec3 motion) {
		e.setDeltaMovement(motion);
		// players only get their motion synced when this is set
		e.hurtMarked = true;
	}

	private static ActionNode playSound(Args a) {
		Holder<SoundEvent> sound = Holder.direct(SoundEvent.createVariableRangeEvent(a.id("sound")));
		NumberNode volume = a.number("volume"), pitch = a.number("pitch");
		ValueNode<?> at = a.value("at");
		ValueType atType = a.type("at");
		Where where = a.where();
		if (ENTITY.accepts(atType)) {
			return c -> {
				Entity e = (Entity) at.eval(c);
				if (e == null) throw new ScriptException("tried to play a sound at nothing", where);
				e.level().playSound(null, e.getX(), e.getY(), e.getZ(), sound, e.getSoundSource(), (float) volume.eval(c), (float) pitch.eval(c));
			};
		}
		if (atType != VEC3) throw a.error("'at' needs an entity or a position, got " + atType);
		if (!a.has("level")) throw a.error("playing at a position needs a level, like \"level\": \"$level\"");
		ValueNode<?> level = a.value("level");
		return c -> {
			Vec3 pos = (Vec3) at.eval(c);
			((Level) level.eval(c)).playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.NEUTRAL, (float) volume.eval(c), (float) pitch.eval(c));
		};
	}
}
