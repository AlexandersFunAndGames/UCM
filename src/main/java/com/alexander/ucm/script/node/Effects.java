package com.alexander.ucm.script.node;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationValues;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.NativeMoves;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.MoveParser;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.CustomParticle;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Args;
import com.alexander.ucm.script.compile.CompileException;
import com.alexander.ucm.script.compile.Parser;
import com.alexander.ucm.store.Behavior;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.arguments.ParticleArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;

import static com.alexander.ucm.script.ValueType.ANY;
import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.ENTITY;
import static com.alexander.ucm.script.ValueType.LEVEL;
import static com.alexander.ucm.script.ValueType.LIVING;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.PLAYER;
import static com.alexander.ucm.script.ValueType.STRING;
import static com.alexander.ucm.script.ValueType.VEC3;

public final class Effects {
	public static final int MAX_PARTICLES = 10_000;

	static void register(BiConsumer<String, NodeType> r) {
		r.accept("particle", NodeType.action().in("particle", IdKind.PARTICLE).in("level", LEVEL).in("at", VEC3).optional("spread", VEC3)
			.in("count", NUMBER, 1).in("speed", NUMBER, 0).optional("force", BOOLEAN).side(Side.SERVER)
			.build(Effects::particle));
		r.accept("custom_particle", NodeType.action().in("texture", IdKind.PARTICLE_SPRITE).in("at", ANY).optional("level", LEVEL).in("count", NUMBER, 1)
			.optional("spread", VEC3).optional("motion", VEC3).in("speed_spread", NUMBER, 0).in("gravity", NUMBER, 0).in("drag", NUMBER, 0)
			.optional("collide", BOOLEAN).in("lifetime", NUMBER, 1).in("lifetime_spread", NUMBER, 0).in("size", NUMBER, 0.2).optional("size_end", NUMBER)
			.optional("color", VEC3).optional("color_end", VEC3).in("opacity", NUMBER, 1).optional("opacity_end", NUMBER).in("spin", NUMBER, 0)
			.in("frame_time", NUMBER, 0.1).optional("glow", BOOLEAN).optional("follow", ENTITY).optional("force", BOOLEAN).side(Side.SERVER)
			.build(Effects::customParticle));
		r.accept("play_sound", NodeType.action().id("sound", IdKind.SOUND).in("at", ANY).optional("level", LEVEL).optional("source", IdKind.SOUND_SOURCE)
			.in("volume", NUMBER, 1).in("pitch", NUMBER, 1).side(Side.SERVER)
			.build(Effects::playSound));
		r.accept("play_animation", NodeType.action().in("of", LIVING).in("animation", IdKind.ANIMATION).in("speed", NUMBER, 1).in("fade_in", NUMBER, 3)
			.in("fade_out", NUMBER, 3).optional("first_person", STRING).optional("swing_time", BOOLEAN).optional("hand", STRING).in("lean", BOOLEAN, true)
			.optional("loop", BOOLEAN).optional("duration", NUMBER).args("values").side(Side.SERVER)
			.build(Effects::playAnimation));
		r.accept("stop_animation", NodeType.action().in("of", LIVING).optional("animation", IdKind.ANIMATION).in("fade", NUMBER, 3).side(Side.SERVER)
			.build(Effects::stopAnimation));
		r.accept("animation_playing", NodeType.value(BOOLEAN).in("of", LIVING).optional("animation", IdKind.ANIMATION).side(Side.SERVER)
			.build(Effects::animationPlaying));
		r.accept("play_native", NodeType.action().in("of", LIVING).in("move", STRING).optional("replace", BOOLEAN).side(Side.SERVER)
			.build(Effects::playNative));
		r.accept("native_playing", NodeType.value(BOOLEAN).in("of", LIVING).optional("move", STRING).side(Side.SERVER)
			.build(Effects::nativePlaying));
		r.accept("start_attack", NodeType.value(BOOLEAN).in("of", PLAYER).in("attack", IdKind.ATTACK).optional("force", BOOLEAN).side(Side.SERVER).acts()
			.build(Effects::startAttack));
		r.accept("stop_attack", NodeType.action().in("of", PLAYER).side(Side.SERVER).build(Effects::stopAttack));
		r.accept("attack_playing", NodeType.value(BOOLEAN).in("of", PLAYER).optional("attack", IdKind.ATTACK).side(Side.SERVER)
			.build(Effects::attackPlaying));
		r.accept("add_effect", NodeType.action().in("of", LIVING).id("effect", IdKind.EFFECT).optional("duration", NUMBER).in("amplifier", NUMBER, 0)
			.optional("hide_particles", BOOLEAN).side(Side.SERVER).build(Effects::addEffect));
		r.accept("remove_effect", NodeType.action().in("of", LIVING).id("effect", IdKind.EFFECT).side(Side.SERVER).build(Effects::removeEffect));
		r.accept("has_effect", NodeType.value(BOOLEAN).in("of", LIVING).id("effect", IdKind.EFFECT).build(Effects::hasEffect));
		r.accept("message", NodeType.action().in("to", PLAYER).in("text", ANY).optional("action_bar", BOOLEAN).side(Side.SERVER)
			.build(Effects::message));
		r.accept("camera_shake", NodeType.action().in("of", PLAYER).in("strength", NUMBER, 1).side(Side.SERVER).build(Effects::cameraShake));
	}

	public static int particleCount(double count) {
		return (int) Mth.clamp(count, 0, MAX_PARTICLES);
	}

	private static ActionNode particle(Args a) {
		ParticleOptions particle = readParticle(a);
		ValueNode<?> level = a.value("level"), at = a.value("at");
		ValueNode<?> spread = a.has("spread") ? a.value("spread") : null;
		NumberNode count = a.number("count"), speed = a.number("speed");
		BoolNode force = a.has("force") ? a.bool("force") : c -> false;
		Where where = a.where("count");
		return c -> {
			double amount = count.eval(c);
			if (Double.isNaN(amount)) throw new ScriptException("particle count can't be NaN", where);
			if (amount < 0) return;
			ServerLevel l = (ServerLevel) level.eval(c);
			Vec3 pos = (Vec3) at.eval(c);
			Vec3 delta = spread == null ? Vec3.ZERO : (Vec3) spread.eval(c);
			int n = particleCount(amount);
			double s = speed.eval(c);
			boolean f = force.eval(c);
			for (ServerPlayer player : l.players()) {
				l.sendParticles(player, particle, f, pos.x, pos.y, pos.z, n, delta.x, delta.y, delta.z, s);
			}
		};
	}

	private static ParticleOptions readParticle(Args a) {
		Where where = a.where("particle");
		String text = a.literal("particle");
		if (text == null) throw new CompileException(where, "expected a fixed particle like \"minecraft:flame\", not a block or variable");
		StringReader reader = new StringReader(text);
		try {
			ParticleOptions particle = ParticleArgument.readParticle(reader, a.registries());
			if (reader.canRead()) throw new CompileException(where, "unexpected '" + reader.getRemaining() + "' after the particle");
			return particle;
		} catch (CommandSyntaxException e) {
			throw new CompileException(where, e.getMessage());
		}
	}

	private static ActionNode customParticle(Args a) {
		ValueNode<?> texture = a.value("texture"), at = a.value("at");
		boolean atEntity = ENTITY.accepts(a.type("at"));
		if (!atEntity && a.type("at") != VEC3) throw a.error("at", "needs an entity or a position, but this is " + a.type("at").words());
		if (!atEntity && !a.has("level")) throw a.error("level", "missing, spawning at a position needs a world, like $level");
		ValueNode<?> level = atEntity ? null : a.value("level");
		ValueNode<?> position = atEntity ? null : a.value("at", VEC3);
		NumberNode count = a.number("count"), speedSpread = a.number("speed_spread"), gravity = a.number("gravity"), drag = a.number("drag");
		NumberNode lifetime = a.number("lifetime"), lifetimeSpread = a.number("lifetime_spread"), size = a.number("size"), opacity = a.number("opacity");
		NumberNode spin = a.number("spin"), frameTime = a.number("frame_time");
		NumberNode sizeEnd = a.has("size_end") ? a.number("size_end") : null, opacityEnd = a.has("opacity_end") ? a.number("opacity_end") : null;
		ValueNode<?> spread = a.has("spread") ? a.value("spread") : null, motion = a.has("motion") ? a.value("motion") : null;
		ValueNode<?> color = a.has("color") ? a.value("color") : null, colorEnd = a.has("color_end") ? a.value("color_end") : null;
		ValueNode<?> follow = a.has("follow") ? a.value("follow") : null;
		BoolNode collide = a.has("collide") ? a.bool("collide") : c -> false;
		BoolNode glow = a.has("glow") ? a.bool("glow") : c -> false;
		BoolNode force = a.has("force") ? a.bool("force") : c -> false;
		Map<String, Where> where = a.wheres();
		return c -> {
			String name = (String) texture.eval(c);
			ResourceLocation sprite = ResourceLocation.tryParse(name);
			if (sprite == null || sprite.getPath().isEmpty()) {
				throw new ScriptException("texture '" + name + "' isn't a name like minecraft:flame", where.get("texture"));
			}
			Vec3 pos;
			ServerLevel l;
			if (atEntity) {
				Entity e = (Entity) at.eval(c);
				if (e == null) throw new ScriptException("\"at\" is empty", where.get("at"));
				pos = e.position();
				l = (ServerLevel) e.level();
			} else {
				pos = finite("at", (Vec3) position.eval(c), where);
				l = (ServerLevel) level.eval(c);
			}
			Entity followed = null;
			if (follow != null) {
				followed = (Entity) follow.eval(c);
				if (followed == null) throw new ScriptException("\"follow\" is empty", where.get("follow"));
				if (followed.level() != l) throw new ScriptException("follow is in another world", where.get("follow"));
			}
			int n = (int) within("count", count, 1, CustomParticle.MAX_COUNT, c, where);
			float begin = within("size", size, 0, CustomParticle.MAX_SIZE, c, where);
			float alpha = within("opacity", opacity, 0, 1, c, where);
			Vec3 tint = color == null ? new Vec3(1, 1, 1) : color((Vec3) color.eval(c), "color", where);
			float frame = within("frame_time", frameTime, 0, Float.MAX_VALUE, c, where);
			if (frame == 0) throw new ScriptException("frame_time has to be above 0", where.get("frame_time"));
			boolean forced = force.eval(c);
			CustomParticle particle = new CustomParticle(sprite, followed == null ? pos : pos.subtract(followed.position()), n,
				spread == null ? Vec3.ZERO : finite("spread", (Vec3) spread.eval(c), where),
				motion == null ? Vec3.ZERO : speed("motion", (Vec3) motion.eval(c), where),
				within("speed_spread", speedSpread, 0, CustomParticle.MAX_SPEED, c, where),
				within("gravity", gravity, -CustomParticle.MAX_GRAVITY, CustomParticle.MAX_GRAVITY, c, where),
				within("drag", drag, 0, 1, c, where), collide.eval(c),
				within("lifetime", lifetime, 0, CustomParticle.MAX_LIFETIME, c, where),
				within("lifetime_spread", lifetimeSpread, 0, CustomParticle.MAX_LIFETIME, c, where),
				begin, sizeEnd == null ? begin : within("size_end", sizeEnd, 0, CustomParticle.MAX_SIZE, c, where),
				tint, colorEnd == null ? tint : color((Vec3) colorEnd.eval(c), "color_end", where),
				alpha, opacityEnd == null ? alpha : within("opacity_end", opacityEnd, 0, 1, c, where),
				within("spin", spin, -Float.MAX_VALUE, Float.MAX_VALUE, c, where), frame, glow.eval(c),
				followed == null ? CustomParticle.NO_FOLLOW : followed.getId(), forced);
			// same ranges as /particle
			double range = forced ? 512 : 32;
			for (ServerPlayer player : l.players()) {
				if (player.blockPosition().closerToCenterThan(pos, range)) PlatformHelper.getInstance().customParticle(player, particle);
			}
		};
	}

	private static float within(String name, NumberNode value, float min, float max, Ctx c, Map<String, Where> where) {
		double v = value.eval(c);
		if (!(v >= min && v <= max)) {
			String range = max == Float.MAX_VALUE ? (min == 0 ? "0 or more" : "a number") : "from " + (int) min + " to " + (int) max;
			throw new ScriptException(name + " has to be " + range + ", not " + v, where.get(name));
		}
		return (float) v;
	}

	private static Vec3 finite(String name, Vec3 v, Map<String, Where> where) {
		if (!Double.isFinite(v.x) || !Double.isFinite(v.y) || !Double.isFinite(v.z)) throw new ScriptException(name + " can't be " + v, where.get(name));
		return v;
	}

	private static Vec3 speed(String name, Vec3 v, Map<String, Where> where) {
		double max = CustomParticle.MAX_SPEED;
		if (!(Math.abs(v.x) <= max && Math.abs(v.y) <= max && Math.abs(v.z) <= max)) {
			throw new ScriptException(name + " has to be from " + (int) -max + " to " + (int) max + " on each axis, not " + v, where.get(name));
		}
		return v;
	}

	private static Vec3 color(Vec3 v, String name, Map<String, Where> where) {
		finite(name, v, where);
		return new Vec3(Mth.clamp(v.x, 0, 1), Mth.clamp(v.y, 0, 1), Mth.clamp(v.z, 0, 1));
	}

	// by location like /playsound, so resource pack only sounds work
	private static ActionNode playSound(Args a) {
		Holder<SoundEvent> sound = Holder.direct(SoundEvent.createVariableRangeEvent(a.id("sound")));
		SoundSource source = a.has("source") ? source(a) : null;
		NumberNode volume = a.number("volume"), pitch = a.number("pitch");
		ValueNode<?> at = a.value("at");
		ValueType atType = a.type("at");
		Where where = a.where();
		if (ENTITY.accepts(atType)) {
			return c -> {
				Entity e = (Entity) at.eval(c);
				if (e == null) throw new ScriptException("there's no entity to play the sound at", where);
				e.level().playSound(null, e.getX(), e.getY(), e.getZ(), sound, source == null ? e.getSoundSource() : source,
					positive("volume", volume, c, where), positive("pitch", pitch, c, where));
			};
		}
		if (atType != VEC3) throw a.error("at", "needs an entity or a position, but this is " + atType.words());
		if (!a.has("level")) throw a.error("level", "missing, playing at a position needs a world, like $level");
		ValueNode<?> level = a.value("level");
		SoundSource category = source == null ? SoundSource.NEUTRAL : source;
		ValueNode<?> position = a.value("at", VEC3);
		return c -> {
			Vec3 pos = (Vec3) position.eval(c);
			((Level) level.eval(c)).playSound(null, pos.x, pos.y, pos.z, sound, category,
				positive("volume", volume, c, where), positive("pitch", pitch, c, where));
		};
	}

	private static SoundSource source(Args a) {
		Where where = a.where("source");
		String name = a.literal("source");
		if (name == null) throw new CompileException(where, "expected a fixed sound source like \"hostile\", not a block or variable");
		SoundSource source = (SoundSource) Behavior.SOUND_SOURCE.named(name);
		if (source == null) throw new CompileException(where,
			"unknown sound source '" + name + "', use one of " + String.join(", ", Behavior.SOUND_SOURCE.names()));
		return source;
	}

	private static float positive(String name, NumberNode value, Ctx c, Where where) {
		double v = value.eval(c);
		if (!Double.isFinite(v) || v < 0) throw new ScriptException(name + " can't be " + v, where);
		return (float) v;
	}

	private static ActionNode playAnimation(Args a) {
		ValueNode<?> of = a.value("of"), name = a.value("animation");
		NumberNode speed = a.number("speed"), fadeIn = a.number("fade_in"), fadeOut = a.number("fade_out");
		BoolNode swingTime = a.has("swing_time") ? a.bool("swing_time") : c -> false;
		BoolNode lean = a.bool("lean"), loop = a.has("loop") ? a.bool("loop") : null;
		NumberNode duration = a.has("duration") ? a.number("duration") : null;
		InteractionHand hand = Combat.hand(a);
		if (a.has("hand") && !a.has("swing_time")) throw a.error("hand", "only works together with \"swing_time\"");
		Map<String, ValueNode<?>> values = new LinkedHashMap<>();
		Map<String, Where> where = a.wheres(), valueWhere = new HashMap<>();
		a.map("values").forEach((key, expr) -> {
			values.put(key, a.value(expr));
			valueWhere.put(key, expr.where());
		});
		Map<String, Expr> body = a.map("first_person");
		String word = a.literal("first_person");
		JsonElement written = !body.isEmpty() ? new Expr.MapOf(body, where.get("first_person")).encode() : word != null ? new JsonPrimitive(word) : null;
		Moves.View fixed = written == null ? null : Moves.view(written);
		if (written != null && (fixed == null || body.size() > 1)) {
			throw new CompileException(where.get("first_person"), "expected \"vanilla\", \"model\", an animation id or {\"model\": id}");
		}
		ValueNode<?> companion = written == null && a.has("first_person") ? a.value("first_person") : null;
		return c -> {
			// take it first, the values can run a play block too
			PlayerAttacks.Run attack = c.takeAttack();
			LivingEntity e = (LivingEntity) of.eval(c);
			if (e == null) throw new ScriptException("there's no entity to animate", where.get("of"));
			ResourceLocation id = animationId((String) name.eval(c), where.get("animation"));
			Animation animation = Scripts.current().animation(id);
			if (animation == null) throw new ScriptException("unknown animation " + id, where.get("animation"));
			if (loop != null) animation = animation.with(Animation.Loop.of(loop.eval(c)));
			double seconds = duration == null ? Double.POSITIVE_INFINITY : duration.eval(c);
			if (duration != null && !(seconds > 0 && seconds < Double.POSITIVE_INFINITY)) {
				throw new ScriptException("duration has to be a number above 0", where.get("duration"));
			}
			double s = speed.eval(c);
			if (s > Playing.MAX_SPEED) throw new ScriptException("animation speed can't be " + s + ", " + Playing.MAX_SPEED + " at most", where.get("speed"));
			if (swingTime.eval(c)) s *= swingSpeed(e, hand, animation);
			if (!Double.isFinite(s) || s <= 0) throw new ScriptException("animation speed can't be " + s, where.get("speed"));
			Moves.View view = fixed;
			if (companion != null) {
				String text = (String) companion.eval(c);
				view = Moves.view(new JsonPrimitive(text));
				if (view == null) throw new ScriptException("'" + text + "' isn't a valid animation id", where.get("first_person"));
			}
			ResourceLocation firstPerson = view == null ? null : view.animation();
			boolean model = view != null && view.model();
			if (firstPerson != null) {
				if (Scripts.current().animation(firstPerson) == null) throw new ScriptException("unknown animation " + firstPerson, where.get("first_person"));
				if (firstPerson.equals(id))
					throw new ScriptException("first_person is the same as animation, first person needs its own file", where.get("first_person"));
			}
			int in = ticks("fade_in", fadeIn, c, where.get("fade_in")), out = ticks("fade_out", fadeOut, c, where.get("fade_out"));
			Map<String, Object> passed = given(id, values, c, valueWhere);
			if (attack == null) Animator.play(e, animation, (float) s, in, out, Playing.ticks(seconds), firstPerson, model, passed);
			else PlayerAttacks.playOwn((Player) e, attack,
				new Playing(animation, e.level().getGameTime(), (float) s, in, out, firstPerson, model, true, lean.eval(c), attack.sequence())
					.lasting(Playing.ticks(seconds)), passed);
		};
	}

	public static double swingSpeed(LivingEntity e, InteractionHand hand, Animation animation) {
		AttributeInstance attackSpeed = e.getAttribute(Attributes.ATTACK_SPEED);
		if (animation.length() <= 0 || attackSpeed == null) return 1;
		double speed = e instanceof Player player ? Hits.attackSpeed(player, hand) : attackSpeed.getValue();
		return animation.length() * 20 / Move.swingTicks(speed);
	}

	private static Map<String, Object> given(ResourceLocation id, Map<String, ValueNode<?>> values, Ctx c, Map<String, Where> where) {
		Map<String, Object> defaults = Scripts.current().animationValues().getOrDefault(id, AnimationValues.NONE).defaults(), given = new HashMap<>();
		values.forEach((name, node) -> {
			Where at = where.get(name);
			if (!defaults.containsKey(name)) throw new ScriptException(id + " has no value '" + name + "'", at);
			Object value = node.eval(c);
			ValueType type = AnimationValues.type(defaults.get(name));
			if (AnimationValues.type(value) != type) throw new ScriptException("'" + name + "' of " + id + " needs " + type.words() + ", but got " + value, at);
			given.put(name, value);
		});
		return given;
	}

	private static ActionNode stopAnimation(Args a) {
		ValueNode<?> of = a.value("of");
		ValueNode<?> name = a.has("animation") ? a.value("animation") : null;
		NumberNode fade = a.number("fade");
		Where where = a.where();
		return c -> {
			LivingEntity e = (LivingEntity) of.eval(c);
			if (e == null) throw new ScriptException("there's no entity to stop animating", where);
			ResourceLocation id = name == null ? null : animationId((String) name.eval(c), where);
			Animator.stop(e, id, ticks("fade", fade, c, where));
		};
	}

	private static BoolNode animationPlaying(Args a) {
		ValueNode<?> of = a.value("of"), name = a.has("animation") ? a.value("animation") : null;
		Where where = a.where();
		return c -> of.eval(c) instanceof LivingEntity e && Animator.playing(e, name == null ? null : animationId((String) name.eval(c), where));
	}

	private static ActionNode playNative(Args a) {
		ValueNode<?> of = a.value("of"), name = a.value("move");
		BoolNode replace = a.has("replace") ? a.bool("replace") : c -> false;
		Where where = a.where();
		return c -> {
			LivingEntity e = (LivingEntity) of.eval(c);
			if (e == null) throw new ScriptException("there's no entity to play the move on", where);
			NativeMoves.Move move = move(e, (String) name.eval(c), where);
			// don't cut the mob's own attacks off halfway
			boolean blocking = move.kind() == NativeMoves.Kind.ANIMATION || move.kind() == NativeMoves.Kind.ATTACK_STATE;
			try {
				if (blocking && !replace.eval(c) && NativeMoves.playing(e, null)) return;
				NativeMoves.play(e, move);
			} catch (NativeMoves.MoveException ex) {
				throw failed(move.name(), e, ex, where);
			}
		};
	}

	private static BoolNode nativePlaying(Args a) {
		ValueNode<?> of = a.value("of");
		ValueNode<?> name = a.has("move") ? a.value("move") : null;
		Where where = a.where();
		return c -> {
			LivingEntity e = (LivingEntity) of.eval(c);
			if (e == null) return false;
			NativeMoves.Move move = name == null ? null : move(e, (String) name.eval(c), where);
			try {
				return NativeMoves.playing(e, move);
			} catch (NativeMoves.MoveException ex) {
				throw failed(move == null ? "any move" : move.name(), e, ex, where);
			}
		};
	}

	private static BoolNode startAttack(Args a) {
		ValueNode<?> of = a.value("of"), name = a.value("attack");
		BoolNode force = a.has("force") ? a.bool("force") : c -> false;
		Where where = a.where();
		return c -> {
			Player player = (Player) of.eval(c);
			return player != null && PlayerAttacks.play(player, playerAttack((String) name.eval(c), where), force.eval(c));
		};
	}

	private static ActionNode stopAttack(Args a) {
		ValueNode<?> of = a.value("of");
		Where where = a.where();
		return c -> {
			Player player = (Player) of.eval(c);
			if (player == null) throw new ScriptException("there's no player to stop the attack of", where);
			PlayerAttacks.stop(player);
		};
	}

	private static BoolNode attackPlaying(Args a) {
		ValueNode<?> of = a.value("of");
		ValueNode<?> name = a.has("attack") ? a.value("attack") : null;
		Where where = a.where();
		return c -> {
			Player player = (Player) of.eval(c);
			if (player == null) return false;
			return PlayerAttacks.playing(player, name == null ? null : playerAttack((String) name.eval(c), where).id());
		};
	}

	private static Attack playerAttack(String name, Where where) {
		ResourceLocation id = Parser.id(name);
		if (id == null) throw new ScriptException("'" + name + "' isn't a valid attack id", where);
		Attack attack = Scripts.current().attacks().attack(id);
		if (attack == null) throw new ScriptException("unknown attack " + id, where);
		return attack;
	}

	private static ActionNode addEffect(Args a) {
		Holder<MobEffect> effect = effect(a);
		ValueNode<?> of = a.value("of");
		NumberNode duration = a.has("duration") ? a.number("duration") : null;
		NumberNode amplifier = a.number("amplifier");
		BoolNode hide = a.has("hide_particles") ? a.bool("hide_particles") : c -> false;
		Where where = a.where();
		return c -> {
			LivingEntity e = (LivingEntity) of.eval(c);
			if (e == null) throw new ScriptException("there's no entity to give the effect to", where);
			double level = amplifier.eval(c);
			if (!(level >= 0 && level <= 255)) throw new ScriptException("amplifier has to be 0 to 255, got " + level, where);
			// instant effects apply every tick they last, so once by default like /effect
			int ticks = effect.value().isInstantenous() ? 1 : MobEffectInstance.INFINITE_DURATION;
			if (duration != null) {
				double seconds = duration.eval(c);
				if (!(seconds > 0)) throw new ScriptException("duration has to be above 0, got " + seconds, where);
				ticks = (int) Math.max(1, effect.value().isInstantenous() ? seconds : seconds * 20);
			}
			e.addEffect(new MobEffectInstance(effect, ticks, (int) level, false, !hide.eval(c)));
		};
	}

	private static ActionNode removeEffect(Args a) {
		Holder<MobEffect> effect = effect(a);
		ValueNode<?> of = a.value("of");
		Where where = a.where();
		return c -> {
			LivingEntity e = (LivingEntity) of.eval(c);
			if (e == null) throw new ScriptException("there's no entity to remove the effect from", where);
			e.removeEffect(effect);
		};
	}

	private static BoolNode hasEffect(Args a) {
		Holder<MobEffect> effect = effect(a);
		ValueNode<?> of = a.value("of");
		return c -> of.eval(c) instanceof LivingEntity e && e.hasEffect(effect);
	}

	private static Holder<MobEffect> effect(Args a) {
		ResourceLocation id = a.vanillaId("effect");
		return BuiltInRegistries.MOB_EFFECT.getHolder(id).orElseThrow(() -> a.error("effect", "unknown effect '" + id + "'"));
	}

	private static ActionNode message(Args a) {
		ValueNode<?> to = a.value("to"), text = a.value("text");
		BoolNode actionBar = a.has("action_bar") ? a.bool("action_bar") : c -> false;
		Where where = a.where();
		return c -> {
			Player player = (Player) to.eval(c);
			if (player == null) throw new ScriptException("there's no player to send the message to", where);
			Object value = text.eval(c);
			player.displayClientMessage(value instanceof Component component ? component : Component.literal(Text.format(value)), actionBar.eval(c));
		};
	}

	private static ActionNode cameraShake(Args a) {
		ValueNode<?> of = a.value("of");
		NumberNode strength = a.number("strength");
		Where where = a.where();
		return c -> {
			Player player = (Player) of.eval(c);
			if (player == null) throw new ScriptException("there's no player to shake the camera of", where);
			double shake = strength.eval(c);
			if (Double.isNaN(shake)) throw new ScriptException("strength can't be NaN", where);
			if (player instanceof ServerPlayer serverPlayer && shake > 0) {
				PlatformHelper.getInstance().hitFeedback(serverPlayer, 0, (float) Math.min(shake, MoveParser.MAX_SHAKE));
			}
		};
	}

	private static ScriptException failed(String move, LivingEntity e, NativeMoves.MoveException ex, Where where) {
		return new ScriptException(move + " failed for " + EntityType.getKey(e.getType()) + ": " + ex.getMessage(), where);
	}

	private static NativeMoves.Move move(LivingEntity e, String name, Where where) {
		NativeMoves.Move move = NativeMoves.find(e, name);
		if (move == null) throw new ScriptException("unknown move '" + name + "' for " + EntityType.getKey(e.getType()), where);
		return move;
	}

	private static ResourceLocation animationId(String name, Where where) {
		if (name == null) throw new ScriptException("the animation is empty", where);
		ResourceLocation id = Parser.id(name);
		if (id == null) throw new ScriptException("'" + name + "' isn't a valid animation id", where);
		return id;
	}

	private static int ticks(String name, NumberNode value, Ctx c, Where where) {
		double v = value.eval(c);
		if (Double.isNaN(v) || v < 0) throw new ScriptException(name + " can't be " + v, where);
		return (int) v;
	}
}
