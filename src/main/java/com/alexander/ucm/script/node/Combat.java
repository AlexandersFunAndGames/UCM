package com.alexander.ucm.script.node;

import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.move.Combatant;
import com.alexander.ucm.move.Combo;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.LockOn;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.MoveParser;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.Ctx;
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
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;

import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.ENTITY;
import static com.alexander.ucm.script.ValueType.LIVING;
import static com.alexander.ucm.script.ValueType.MOB;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.PLAYER;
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
				if (mob == null) throw new ScriptException("there's no attacker", where);
				if (e == null) throw new ScriptException("there's no target to attack", where);
				if (!mob.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE))
					throw new ScriptException(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()) + " has no attack damage, use hurt", where);
				Hits.scripted(() -> mob.doHurtTarget(e));
			};
		}));
		r.accept("attack", NodeType.action().in("attacker", LIVING).in("target", LIVING).optional("hand", IdKind.HAND).in("damage", NUMBER, 1).in("knockback", NUMBER, 1)
			.in("hitstun", NUMBER, 0).optional("crit", BOOLEAN).optional("ignore_iframes", BOOLEAN)
			.in("cleave", NUMBER, 1).optional("interrupt", BOOLEAN).in("freeze", NUMBER, 0).in("shake", NUMBER, 0).optional("sound", IdKind.SOUND)
			.optional("particle", IdKind.PARTICLE).in("sound_volume", NUMBER, 1).in("sound_pitch", NUMBER, 1)
			.optional("effect", IdKind.CUSTOM_EFFECT).optionalActions("landed").side(Side.SERVER).build(Combat::attack));
		r.accept("hitbox", NodeType.action().in("of", LIVING).in("shape", IdKind.HITBOX_SHAPE).optional("range", NUMBER).optional("angle", NUMBER).optional("height", NUMBER).optional("size", VEC3)
			.optional("offset", VEC3).in("yaw", NUMBER, 0).optional("allies", BOOLEAN).optionalName("target", "target").actions("actions")
				.side(Side.SERVER).build(Combat::hitbox));
		r.accept("knockback", NodeType.action().in("of", LIVING).in("strength", NUMBER).in("from", VEC3).side(Side.SERVER).build(Combat::knockback));
		r.accept("swing", NodeType.action().in("of", LIVING).optional("hand", IdKind.HAND).side(Side.SERVER).build(Combat::swing));
		r.accept("look_at", NodeType.action().in("of", MOB).in("at", VEC3).optional("instant", BOOLEAN).side(Side.SERVER).build(Combat::lookAt));
		r.accept("can_see", NodeType.value(BOOLEAN).in("of", LIVING).in("target", ENTITY).build(a -> {
			ValueNode<?> of = a.value("of"), target = a.value("target");
			return (BoolNode) c -> {
				LivingEntity e = (LivingEntity) of.eval(c);
				Entity t = (Entity) target.eval(c);
				return e != null && t != null && e.hasLineOfSight(t);
			};
		}));
		r.accept("combo", NodeType.value(NUMBER).in("of", LIVING).build(a -> {
			ValueNode<?> of = a.value("of");
			return (NumberNode) c -> of.eval(c) instanceof LivingEntity e ? Combo.of(e).hits() : 0;
		}));
		r.accept("reset_combo", NodeType.action().in("of", LIVING).side(Side.SERVER).build(Combat::resetCombo));
		r.accept("locked_target", NodeType.value(LIVING).in("of", PLAYER).build(a -> {
			ValueNode<?> of = a.value("of");
			return (ValueNode<LivingEntity>) c -> of.eval(c) instanceof Player player ? LockOn.target(player) : null;
		}));
		r.accept("lock_on", NodeType.action().in("of", PLAYER).in("target", LIVING).side(Side.SERVER).build(Combat::lockOn));
		r.accept("let_go", NodeType.action().in("of", PLAYER).side(Side.SERVER).build(a -> {
			ValueNode<?> of = a.value("of");
			Where where = a.where();
			return (ActionNode) c -> {
				Player player = (Player) of.eval(c);
				if (player == null) throw new ScriptException("there's no player to let go of the target", where);
				LockOn.letGo(player);
			};
		}));
		r.accept("stun", NodeType.action().in("of", LIVING).in("ticks", NUMBER).side(Side.SERVER).build(Combat::stun));
		r.accept("is_stunned", NodeType.value(BOOLEAN).in("of", LIVING).side(Side.SERVER).build(a -> {
			ValueNode<?> of = a.value("of");
			return (BoolNode) c -> of.eval(c) instanceof LivingEntity e && Hits.stunned(e);
		}));
		r.accept("winding_up", NodeType.value(BOOLEAN).in("of", LIVING).side(Side.SERVER).build(a -> {
			ValueNode<?> of = a.value("of");
			return (BoolNode) c -> of.eval(c) instanceof LivingEntity e && Hits.open(e);
		}));
		r.accept("touching", NodeType.value(BOOLEAN).in("a", ENTITY).in("b", ENTITY).in("margin", NUMBER, 0).build(a -> {
			ValueNode<?> first = a.value("a"), second = a.value("b");
			NumberNode margin = a.number("margin");
			return (BoolNode) c -> {
				Entity x = (Entity) first.eval(c), y = (Entity) second.eval(c);
				return x != null && y != null && x.getBoundingBox().inflate(margin.eval(c)).intersects(y.getBoundingBox());
			};
		}));
		r.accept("on_side", NodeType.value(BOOLEAN).in("of", ENTITY).in("point", VEC3).in("side", IdKind.BODY_SIDE).build(Combat::onSide));
		r.accept("angle_to", NodeType.value(NUMBER).in("of", ENTITY).in("point", VEC3).build(a -> {
			ValueNode<?> of = a.value("of"), point = a.value("point");
			Where where = a.where();
			return (NumberNode) c -> {
				Entity e = (Entity) of.eval(c);
				if (e == null) throw new ScriptException("there's no entity to measure from", where);
				return angle(e, (Vec3) point.eval(c), e.getViewYRot(1));
			};
		}));
		r.accept("in_combat", NodeType.value(BOOLEAN).in("of", LIVING).in("seconds", NUMBER, 5).side(Side.SERVER).build(a -> {
			ValueNode<?> of = a.value("of");
			NumberNode seconds = a.number("seconds");
			return (BoolNode) c -> {
				if (!(of.eval(c) instanceof LivingEntity e)) return false;
				long at = ((Combatant) e).ucm$foughtAt();
				return at > 0 && e.level().getGameTime() - at <= seconds.eval(c) * 20;
			};
		}));
		r.accept("is_ally", NodeType.value(BOOLEAN).in("a", ENTITY).in("b", ENTITY).build(a -> {
			ValueNode<?> first = a.value("a"), second = a.value("b");
			return (BoolNode) c -> {
				Entity x = (Entity) first.eval(c), y = (Entity) second.eval(c);
				return x != null && y != null && (x.isAlliedTo(y) || y.isAlliedTo(x));
			};
		}));
	}

	private static BoolNode onSide(Args a) {
		String name = a.literal("side");
		// clockwise from the front
		int quarter = "front".equals(name) ? 0 : "right".equals(name) ? 1 : "back".equals(name) ? 2 : "left".equals(name) ? 3 : -1;
		if (quarter < 0) throw new CompileException(a.where("side"), "expected \"front\", \"back\", \"left\" or \"right\"");
		ValueNode<?> of = a.value("of"), point = a.value("point");
		return c -> {
			Entity e = (Entity) of.eval(c);
			if (e == null) return false;
			float yaw = e instanceof LivingEntity living ? living.yBodyRot : e.getYRot();
			return Math.floorMod(Mth.floor((angle(e, (Vec3) point.eval(c), yaw) + 45) / 90), 4) == quarter;
		};
	}

	// flat, right of the yaw is positive
	private static double angle(Entity from, Vec3 point, float yaw) {
		return Mth.wrapDegrees(Math.toDegrees(Math.atan2(point.z - from.getZ(), point.x - from.getX())) - 90 - yaw);
	}

	private static ActionNode resetCombo(Args a) {
		ValueNode<?> of = a.value("of");
		Where where = a.where();
		return c -> {
			LivingEntity e = (LivingEntity) of.eval(c);
			if (e == null) throw new ScriptException("there's no entity to reset the combo of", where);
			Combo.end(e);
		};
	}

	private static ActionNode lockOn(Args a) {
		ValueNode<?> of = a.value("of"), target = a.value("target");
		Where where = a.where();
		return c -> {
			Player player = (Player) of.eval(c);
			LivingEntity e = (LivingEntity) target.eval(c);
			if (player == null) throw new ScriptException("there's no player to lock on", where);
			if (e == null) throw new ScriptException("there's no target to lock on to", where);
			if (e == player) throw new ScriptException("a player can't lock on to themselves", where);
			LockOn.lock(player, e);
		};
	}

	private static ActionNode stun(Args a) {
		ValueNode<?> of = a.value("of");
		NumberNode ticks = a.number("ticks");
		Where where = a.where();
		return c -> {
			LivingEntity e = (LivingEntity) of.eval(c);
			if (e == null) throw new ScriptException("there's no entity to stun", where);
			double t = ticks.eval(c);
			if (!Double.isFinite(t) || t < 0) throw new ScriptException("stun ticks can't be " + t, where);
			// Hits.stun drops a player's attack even for 0 ticks
			if (t >= 1) Hits.stun(e, (int) t);
		};
	}

	private static ActionNode attack(Args a) {
		InteractionHand hand = hand(a);
		ValueNode<?> attacker = a.value("attacker"), target = a.value("target");
		NumberNode damage = a.number("damage"), knockback = a.number("knockback"), hitstun = a.number("hitstun");
		BoolNode crit = a.has("crit") ? a.bool("crit") : null;
		BoolNode ignoreIframes = a.has("ignore_iframes") ? a.bool("ignore_iframes") : c -> false;
		NumberNode cleave = a.number("cleave"), freeze = a.number("freeze"), shake = a.number("shake");
		BoolNode interrupt = a.has("interrupt") ? a.bool("interrupt") : c -> false;
		Holder<SoundEvent> sound = a.has("sound") ? Holder.direct(SoundEvent.createVariableRangeEvent(id(a, "sound"))) : null;
		NumberNode volume = a.number("sound_volume"), pitch = a.number("sound_pitch");
		Function<Ctx, EffectFile> effect = a.has("effect") ? Effects.effectFile(a) : null;
		ResourceLocation particle = a.has("particle") ? id(a, "particle") : null;
		if (particle != null && !(BuiltInRegistries.PARTICLE_TYPE.get(particle) instanceof SimpleParticleType)) {
			throw a.error("particle", "unknown particle '" + particle + "', or it needs extra settings like dust does");
		}
		ActionNode landed = a.has("landed") ? a.actions("landed") : c -> {};
		Where where = a.where();
		return c -> {
			LivingEntity e = (LivingEntity) attacker.eval(c);
			LivingEntity t = (LivingEntity) target.eval(c);
			if (e == null) throw new ScriptException("there's no attacker", where);
			if (t == null) throw new ScriptException("there's no target to attack", where);
			// a finite double can still overflow the float
			float scale = (float) damage.eval(c), push = (float) knockback.eval(c);
			double ticks = hitstun.eval(c);
			if (!Float.isFinite(scale) || scale < 0) throw new ScriptException("damage can't be " + scale, where);
			if (!Float.isFinite(push) || push < 0) throw new ScriptException("knockback can't be " + push, where);
			if (!Double.isFinite(ticks) || ticks < 0) throw new ScriptException("hitstun can't be " + ticks, where);
			float rest = limited("cleave", cleave, MoveParser.MAX_DAMAGE, c, where), kick = limited("shake", shake, MoveParser.MAX_SHAKE, c, where);
			float held = limited("freeze", freeze, MoveParser.MAX_FREEZE, c, where);
			if (held != (int) held) throw new ScriptException("freeze can't be " + held + ", it's whole ticks", where);
			Move.Interrupt cut = interrupt.eval(c) ? new Move.Interrupt(1, 0, null, null) : null;
			Move.Hit hit = Move.Hit.plain(hand, scale, push, (int) ticks, ignoreIframes.eval(c), crit == null ? null : crit.eval(c))
				.with(rest, cut, sound == null ? null : new Move.Sound(sound, Effects.positive("sound volume", volume, c, where),
					Effects.positive("sound pitch", pitch, c, where)), particle, effect == null ? null : effect.apply(c));
			if (e instanceof Player player) {
				PlayerAttacks.Run run = PlayerAttacks.current(player);
				// a spectator's attack puts their camera into the target
				if (player.isSpectator() || !Hits.attack(player, t, hit, c.firstTarget(), c.flight(), c.strike())) return;
				if (run != null) PlayerAttacks.landed(player, run);
				if (player instanceof ServerPlayer serverPlayer && (held > 0 || kick > 0))
					PlatformHelper.getInstance().hitFeedback(serverPlayer, (int) held, kick);
				landed.run(c);
				return;
			}
			if (!(e instanceof Mob mob) || !mob.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE)) {
				throw new ScriptException(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()) + " has no attack damage, use hurt", where);
			}
			if (Hits.attack(mob, t, hit, c.firstTarget())) landed.run(c);
		};
	}

	private static ResourceLocation id(Args a, String input) {
		String name = a.literal(input);
		if (name == null) throw a.error(input, "expected a fixed " + input + " id, not a block or variable");
		ResourceLocation id = Parser.id(name);
		if (id == null) throw a.error(input, "'" + name + "' isn't a valid id");
		return id;
	}

	private static float limited(String name, NumberNode value, float max, Ctx c, Where where) {
		double v = value.eval(c);
		if (!(v >= 0 && v <= max)) throw new ScriptException(name + " can't be " + v + ", it goes from 0 to " + (int) max, where);
		return (float) v;
	}

	private static ActionNode hurt(Args a) {
		Holder<DamageType> type = damageType(a);
		ValueNode<?> of = a.value("of");
		NumberNode amount = a.number("amount");
		ValueNode<?> attacker = a.has("attacker") ? a.value("attacker") : null;
		Where where = a.where();
		return c -> {
			LivingEntity e = (LivingEntity) of.eval(c);
			if (e == null) throw new ScriptException("there's no entity to hurt", where);
			double damage = amount.eval(c);
			if (!Double.isFinite(damage) || damage < 0) throw new ScriptException("damage can't be " + damage, where);
			Entity source = attacker == null ? null : (Entity) attacker.eval(c);
			Hits.scripted(() -> e.hurt(new DamageSource(type, source, source), (float) damage));
		};
	}

	private static ActionNode heal(Args a) {
		ValueNode<?> of = a.value("of");
		NumberNode amount = a.number("amount");
		Where where = a.where();
		return c -> {
			LivingEntity e = (LivingEntity) of.eval(c);
			if (e == null) throw new ScriptException("there's no entity to heal", where);
			double health = amount.eval(c);
			if (!Double.isFinite(health) || health < 0) throw new ScriptException("healing can't be " + health, where);
			e.heal((float) health);
		};
	}

	private static Holder<DamageType> damageType(Args a) {
		Where where = a.where("damage_type");
		String name = a.has("damage_type") ? a.literal("damage_type") : "minecraft:generic";
		if (name == null) throw new CompileException(where, "expected a fixed damage type like \"minecraft:generic\", not a block or variable");
		ResourceLocation id = Parser.id(name);
		if (id == null) throw new CompileException(where, "'" + name + "' isn't a valid id");
		return a.registries().lookupOrThrow(Registries.DAMAGE_TYPE).get(ResourceKey.create(Registries.DAMAGE_TYPE, id))
			.orElseThrow(() -> new CompileException(where, a.savedDamageType(id)
				? "damage type '" + id + "' loads the next time you open the world" : "unknown damage type '" + id + "'"));
	}

	private static ActionNode knockback(Args a) {
		ValueNode<?> of = a.value("of"), from = a.value("from");
		NumberNode strength = a.number("strength");
		Where where = a.where();
		Map<String, Where> wheres = a.wheres();
		return c -> {
			LivingEntity e = (LivingEntity) of.eval(c);
			if (e == null) throw new ScriptException("there's no entity to knock back", where);
			double s = strength.eval(c);
			if (!Double.isFinite(s)) throw new ScriptException("knockback strength can't be " + s, where);
			Vec3 point = Effects.finite("from", (Vec3) from.eval(c), wheres);
			e.knockback(s, point.x - e.getX(), point.z - e.getZ());
			// players only get their motion synced when this is set
			e.hurtMarked = true;
		};
	}

	private static ActionNode hitbox(Args a) {
		String name = a.literal("shape");
		Move.Shape shape = "sphere".equals(name) ? Move.Shape.SPHERE : "arc".equals(name) ? Move.Shape.ARC : "box".equals(name) ? Move.Shape.BOX : null;
		if (shape == null) throw new CompileException(a.where("shape"), "expected \"sphere\", \"arc\" or \"box\"");
		boolean box = shape == Move.Shape.BOX;
		if (box && a.has("range")) throw a.error("range", "box hitboxes use size, not range");
		if (box && !a.has("size")) throw a.error("size", "missing \"size\", like {\"type\": \"vec3\", \"x\": 2, \"y\": 2, \"z\": 3}");
		if (!box && a.has("size")) throw a.error("size", "only box hitboxes use size");
		if (!box && !a.has("range")) throw a.error("range", "missing \"range\"");
		if (shape != Move.Shape.ARC && a.has("angle")) throw a.error("angle", "only arc hitboxes use angle");
		if (shape != Move.Shape.ARC && a.has("height")) throw a.error("height", "only arc hitboxes use height");

		ValueNode<?> of = a.value("of");
		NumberNode range = box ? c -> 0 : a.number("range");
		NumberNode angle = a.has("angle") ? a.number("angle") : c -> 90;
		NumberNode height = a.has("height") ? a.number("height") : c -> 0;
		ValueNode<?> size = box ? a.value("size") : null;
		ValueNode<?> offset = a.has("offset") ? a.value("offset") : null;
		NumberNode yaw = a.number("yaw");
		BoolNode allies = a.has("allies") ? a.bool("allies") : c -> false;
		Where where = a.where();
		a.push();
		int slot = a.declare("target", LIVING);
		ActionNode body = a.actions("actions");
		a.pop();
		return c -> {
			LivingEntity e = (LivingEntity) of.eval(c);
			if (e == null) throw new ScriptException("there's no entity to put the hitbox on", where);
			double r = range.eval(c), degrees = angle.eval(c), tall = height.eval(c);
			Vec3 dimensions = size == null ? Vec3.ZERO : (Vec3) size.eval(c);
			if (!box && !(r > 0 && r <= MoveParser.MAX_RANGE)) throw new ScriptException("hitbox range can't be " + r, where);
			if (!(degrees > 0 && degrees <= 360)) throw new ScriptException("hitbox angle can't be " + degrees, where);
			if (!(tall >= 0 && tall <= MoveParser.MAX_RANGE)) throw new ScriptException("hitbox height can't be " + tall, where);
			if (box && !(fits(dimensions.x) && fits(dimensions.y) && fits(dimensions.z)))
				throw new ScriptException("hitbox size can't be " + dimensions, where);
			Vec3 moved = offset == null ? Vec3.ZERO : (Vec3) offset.eval(c);
			if (!Double.isFinite(moved.x) || !Double.isFinite(moved.y) || !Double.isFinite(moved.z))
				throw new ScriptException("hitbox offset can't be " + moved, where);
			float turn = (float) yaw.eval(c);
			if (!Float.isFinite(turn)) throw new ScriptException("hitbox yaw can't be " + turn, where);
			Move.Area area = new Move.Area(shape, (float) r, (float) degrees, dimensions, moved, turn, (float) tall);

			List<LivingEntity> found = Hits.touching(e, List.of(area));
			if (!allies.eval(c)) found.removeIf(t -> Hits.allied(e, t));
			boolean outer = c.firstTarget();
			for (LivingEntity t : found.subList(0, Math.min(found.size(), Hits.MAX_TARGETS))) {
				// an earlier target's actions can kill this one
				if (!t.isAlive()) continue;
				c.step(where);
				c.set(slot, LIVING, t);
				c.firstTarget(t == found.getFirst());
				body.run(c);
			}
			c.firstTarget(outer);
		};
	}

	private static boolean fits(double side) {
		return side > 0 && side <= MoveParser.MAX_RANGE;
	}

	private static ActionNode swing(Args a) {
		InteractionHand hand = hand(a);
		ValueNode<?> of = a.value("of");
		Where where = a.where();
		return c -> {
			LivingEntity e = (LivingEntity) of.eval(c);
			if (e == null) throw new ScriptException("there's no entity to swing the arm of", where);
			e.swing(hand);
		};
	}

	static InteractionHand hand(Args a) {
		String name = a.has("hand") ? a.literal("hand") : "main";
		if ("main".equals(name)) return InteractionHand.MAIN_HAND;
		if ("off".equals(name)) return InteractionHand.OFF_HAND;
		throw new CompileException(a.where("hand"), "expected \"main\" or \"off\"");
	}

	private static ActionNode lookAt(Args a) {
		ValueNode<?> of = a.value("of"), at = a.value("at");
		BoolNode instant = a.has("instant") ? a.bool("instant") : c -> false;
		Where where = a.where();
		Map<String, Where> wheres = a.wheres();
		return c -> {
			Mob mob = (Mob) of.eval(c);
			if (mob == null) throw new ScriptException("there's no mob to turn", where);
			Vec3 pos = Effects.finite("at", (Vec3) at.eval(c), wheres);
			if (!instant.eval(c)) {
				mob.getLookControl().setLookAt(pos);
				return;
			}
			mob.lookAt(EntityAnchorArgument.Anchor.EYES, pos);
			mob.setYBodyRot(mob.getYRot());
		};
	}
}
