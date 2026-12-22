package com.alexander.ucm.script.node;

import com.alexander.ucm.move.Hits;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Args;
import com.alexander.ucm.script.compile.CompileException;
import com.alexander.ucm.script.compile.Parser;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.function.BiConsumer;

import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.ENTITY;
import static com.alexander.ucm.script.ValueType.LIVING;
import static com.alexander.ucm.script.ValueType.MOB;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.STRING;
import static com.alexander.ucm.script.ValueType.VEC3;

final class Combat {
	static void register(BiConsumer<String, NodeType> r) {
		r.accept("hurt", NodeType.action().in("of", LIVING).in("amount", NUMBER).optional("damage_type", IdKind.DAMAGE_TYPE).optional("attacker", ENTITY)
			.side(Side.SERVER).build(Combat::hurt));
		r.accept("heal", NodeType.action().in("of", LIVING).in("amount", NUMBER).side(Side.SERVER).build(Combat::heal));
		r.accept("melee_attack", NodeType.action().in("attacker", MOB).in("target", ENTITY).side(Side.SERVER).build(a -> {
			ValueNode<?> attacker = a.value("attacker"), target = a.value("target");
			Where where = a.where();
			return (ActionNode) c -> {
				Mob mob = (Mob) attacker.eval(c);
				Entity e = (Entity) target.eval(c);
				if (mob == null) throw new ScriptException("tried to attack with nothing", where);
				if (e == null) throw new ScriptException("tried to attack nothing", where);
				if (!mob.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE)) throw new ScriptException(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()) + " has no attack damage, use hurt", where);
				mob.doHurtTarget(e);
			};
		}));
		r.accept("knockback", NodeType.action().in("of", LIVING).in("strength", NUMBER).in("from", VEC3).side(Side.SERVER).build(Combat::knockback));
		r.accept("swing", NodeType.action().in("of", LIVING).optional("hand", STRING).side(Side.SERVER).build(Combat::swing));
		r.accept("look_at", NodeType.action().in("of", MOB).in("at", VEC3).optional("instant", BOOLEAN).side(Side.SERVER).build(Combat::lookAt));
		r.accept("can_see", NodeType.value(BOOLEAN).in("of", LIVING).in("target", ENTITY).build(a -> {
			ValueNode<?> of = a.value("of"), target = a.value("target");
			return (BoolNode) c -> {
				LivingEntity e = (LivingEntity) of.eval(c);
				Entity t = (Entity) target.eval(c);
				return e != null && t != null && e.hasLineOfSight(t);
			};
		}));
		r.accept("stun", NodeType.action().in("of", LIVING).in("ticks", NUMBER).side(Side.SERVER).build(Combat::stun));
		r.accept("is_stunned", NodeType.value(BOOLEAN).in("of", LIVING).side(Side.SERVER).build(a -> {
			ValueNode<?> of = a.value("of");
			return (BoolNode) c -> of.eval(c) instanceof LivingEntity e && Hits.stunned(e);
		}));
		r.accept("touching", NodeType.value(BOOLEAN).in("a", ENTITY).in("b", ENTITY).in("margin", NUMBER, 0).build(a -> {
			ValueNode<?> first = a.value("a"), second = a.value("b");
			NumberNode margin = a.number("margin");
			return (BoolNode) c -> {
				Entity x = (Entity) first.eval(c), y = (Entity) second.eval(c);
				return x != null && y != null && x.getBoundingBox().inflate(margin.eval(c)).intersects(y.getBoundingBox());
			};
		}));
	}

	private static ActionNode stun(Args a) {
		ValueNode<?> of = a.value("of");
		NumberNode ticks = a.number("ticks");
		Where where = a.where();
		return c -> {
			LivingEntity e = (LivingEntity) of.eval(c);
			if (e == null) throw new ScriptException("tried to stun nothing", where);
			double t = ticks.eval(c);
			if (!Double.isFinite(t) || t < 0) throw new ScriptException("stun ticks can't be " + t, where);
			if (t >= 1) Hits.stun(e, (int) t);
		};
	}

	private static ActionNode hurt(Args a) {
		Holder<DamageType> type = damageType(a);
		ValueNode<?> of = a.value("of");
		NumberNode amount = a.number("amount");
		ValueNode<?> attacker = a.has("attacker") ? a.value("attacker") : null;
		Where where = a.where();
		return c -> {
			LivingEntity e = (LivingEntity) of.eval(c);
			if (e == null) throw new ScriptException("tried to hurt nothing", where);
			double damage = amount.eval(c);
			if (!Double.isFinite(damage) || damage < 0) throw new ScriptException("damage can't be " + damage, where);
			Entity source = attacker == null ? null : (Entity) attacker.eval(c);
			e.hurt(new DamageSource(type, source, source), (float) damage);
		};
	}

	private static ActionNode heal(Args a) {
		ValueNode<?> of = a.value("of");
		NumberNode amount = a.number("amount");
		Where where = a.where();
		return c -> {
			LivingEntity e = (LivingEntity) of.eval(c);
			if (e == null) throw new ScriptException("tried to heal nothing", where);
			double health = amount.eval(c);
			if (!Double.isFinite(health) || health < 0) throw new ScriptException("healing can't be " + health, where);
			e.heal((float) health);
		};
	}

	private static Holder<DamageType> damageType(Args a) {
		Where where = a.where().child("damage_type");
		String name = a.has("damage_type") ? a.literal("damage_type") : "minecraft:generic";
		if (name == null) throw new CompileException(where, "expected a damage type written right in the script, like \"minecraft:generic\"");
		ResourceLocation id = Parser.id(name);
		if (id == null) throw new CompileException(where, "'" + name + "' isn't a valid id");
		return a.registries().lookupOrThrow(Registries.DAMAGE_TYPE).get(ResourceKey.create(Registries.DAMAGE_TYPE, id))
			.orElseThrow(() -> new CompileException(where, "unknown damage type '" + id + "'"));
	}

	private static ActionNode knockback(Args a) {
		ValueNode<?> of = a.value("of"), from = a.value("from");
		NumberNode strength = a.number("strength");
		Where where = a.where();
		return c -> {
			LivingEntity e = (LivingEntity) of.eval(c);
			if (e == null) throw new ScriptException("tried to knock back nothing", where);
			double s = strength.eval(c);
			if (!Double.isFinite(s)) throw new ScriptException("knockback strength can't be " + s, where);
			Vec3 point = (Vec3) from.eval(c);
			e.knockback(s, point.x - e.getX(), point.z - e.getZ());
			// players only get their motion synced when this is set
			e.hurtMarked = true;
		};
	}

	private static ActionNode swing(Args a) {
		Where handWhere = a.where().child("hand");
		String name = a.has("hand") ? a.literal("hand") : "main";
		InteractionHand hand = "main".equals(name) ? InteractionHand.MAIN_HAND : "off".equals(name) ? InteractionHand.OFF_HAND : null;
		if (hand == null) throw new CompileException(handWhere, "expected \"main\" or \"off\" written right in the script");
		ValueNode<?> of = a.value("of");
		Where where = a.where();
		return c -> {
			LivingEntity e = (LivingEntity) of.eval(c);
			if (e == null) throw new ScriptException("tried to swing the arm of nothing", where);
			e.swing(hand);
		};
	}

	private static ActionNode lookAt(Args a) {
		ValueNode<?> of = a.value("of"), at = a.value("at");
		BoolNode instant = a.has("instant") ? a.bool("instant") : c -> false;
		Where where = a.where();
		return c -> {
			Mob mob = (Mob) of.eval(c);
			if (mob == null) throw new ScriptException("tried to turn nothing", where);
			Vec3 pos = (Vec3) at.eval(c);
			if (!instant.eval(c)) {
				mob.getLookControl().setLookAt(pos);
				return;
			}
			mob.lookAt(EntityAnchorArgument.Anchor.EYES, pos);
			mob.setYBodyRot(mob.getYRot());
		};
	}
}
