package com.alexander.ucm.script.node;

import com.alexander.ucm.anim.Animation;
import com.alexander.ucm.anim.AnimationValues;
import com.alexander.ucm.anim.Animator;
import com.alexander.ucm.anim.NativeMoves;
import com.alexander.ucm.anim.Playing;
import com.alexander.ucm.attack.Attack;
import com.alexander.ucm.attack.PlayerAttacks;
import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.effect.EffectFile;
import com.alexander.ucm.effect.HeldEffects;
import com.alexander.ucm.effect.PlayedEffect;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.move.Move;
import com.alexander.ucm.move.MoveParser;
import com.alexander.ucm.move.Moves;
import com.alexander.ucm.particle.ParticleFile;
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

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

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
		r.accept("custom_particle", NodeType.action().in("particle", IdKind.CUSTOM_PARTICLE).in("at", ANY).optional("level", LEVEL).in("count", NUMBER, 1)
			.optional("spread", VEC3).optional("motion", VEC3).optional("follow", ENTITY).optional("force", BOOLEAN).args("values").side(Side.SERVER)
			.build(Effects::customParticle));
		r.accept("play_effect", NodeType.action().in("effect", IdKind.CUSTOM_EFFECT).in("at", ANY).optional("level", LEVEL)
			.optional("from", ENTITY).args("values").side(Side.SERVER).build(Effects::playEffect));
		r.accept("start_effect", NodeType.action().in("effect", IdKind.CUSTOM_EFFECT).in("on", ENTITY).args("values").side(Side.SERVER)
			.build(Effects::startEffect));
		r.accept("stop_effect", NodeType.action().in("on", ENTITY).optional("effect", IdKind.CUSTOM_EFFECT).side(Side.SERVER).build(Effects::stopEffect));
		r.accept("effect_playing", NodeType.value(BOOLEAN).in("on", ENTITY).in("effect", IdKind.CUSTOM_EFFECT).side(Side.SERVER)
			.build(Effects::effectPlaying));
		r.accept("play_sound", NodeType.action().id("sound", IdKind.SOUND).in("at", ANY).optional("level", LEVEL).optional("source", IdKind.SOUND_SOURCE)
			.in("volume", NUMBER, 1).in("pitch", NUMBER, 1).side(Side.SERVER)
			.build(Effects::playSound));
		r.accept("play_animation", NodeType.action().in("of", LIVING).in("animation", IdKind.ANIMATION).in("speed", NUMBER, 1).in("fade_in", NUMBER, 3)
			.in("fade_out", NUMBER, 3).optional("first_person", IdKind.FIRST_PERSON).optional("swing_time", BOOLEAN).optional("hand", IdKind.HAND).in("lean", BOOLEAN, true)
			.optional("loop", BOOLEAN).optional("duration", NUMBER).args("values").side(Side.SERVER)
			.build(Effects::playAnimation));
		r.accept("stop_animation", NodeType.action().in("of", LIVING).optional("animation", IdKind.ANIMATION).in("fade", NUMBER, 3).side(Side.SERVER)
			.build(Effects::stopAnimation));
		r.accept("animation_playing", NodeType.value(BOOLEAN).in("of", LIVING).optional("animation", IdKind.ANIMATION).side(Side.SERVER)
			.build(Effects::animationPlaying));
		r.accept("animation_value", NodeType.value(NUMBER).in("of", LIVING).in("animation", IdKind.ANIMATION).id("name", IdKind.ANIMATION_VALUE)
			.in("fallback", NUMBER, 0).side(Side.SERVER)
			.build(Effects::animationValue));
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
		ValueNode<?> name = a.value("particle"), at = a.value("at");
		Map<String, Where> where = a.wheres(), valueWhere = new HashMap<>();
		Map<ResourceLocation, ParticleFile> particles = a.particles();
		Set<ResourceLocation> files = a.particleFiles();
		String fixed = a.literal("particle"), namespace = where.get("particle").file().getNamespace();
		if (fixed != null && particle(particles, fixed, namespace) == null) throw a.error("particle", unknownParticle(fixed, namespace, files));
		boolean atEntity = ENTITY.accepts(a.type("at"));
		if (!atEntity && a.type("at") != VEC3) throw a.error("at", "needs an entity or a position, but this is " + a.type("at").words());
		if (!atEntity && !a.has("level")) throw a.error("level", "missing, spawning at a position needs a level, like $level");
		ValueNode<?> level = atEntity ? null : a.value("level");
		ValueNode<?> position = atEntity ? null : a.value("at", VEC3);
		NumberNode count = a.number("count");
		ValueNode<?> spread = a.has("spread") ? a.value("spread") : null, motion = a.has("motion") ? a.value("motion") : null;
		ValueNode<?> follow = a.has("follow") ? a.value("follow") : null;
		BoolNode force = a.has("force") ? a.bool("force") : c -> false;
		Map<String, ValueNode<?>> values = values(a, valueWhere);
		return c -> {
			String wanted = (String) name.eval(c);
			ParticleFile file = particle(particles, wanted, namespace);
			if (file == null) throw new ScriptException(unknownParticle(wanted, namespace, files), where.get("particle"));
			ResourceLocation id = file.id();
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
				if (followed.level() != l) throw new ScriptException("follow is in another level", where.get("follow"));
			}
			double amount = count.eval(c);
			if (Double.isNaN(amount)) throw new ScriptException("count can't be NaN", where.get("count"));
			Vec3 delta = spread == null ? Vec3.ZERO : finite("spread", (Vec3) spread.eval(c), where);
			Vec3 push = motion == null ? Vec3.ZERO : speed("motion", (Vec3) motion.eval(c), where);
			Map<String, Float> passed = passed(id, file.values(), values, c, valueWhere);
			boolean forced = force.eval(c);
			int n = (int) Mth.clamp(amount, 0, CustomParticle.MAX_COUNT);
			if (n == 0) return;
			CustomParticle particle = new CustomParticle(id, followed == null ? pos : pos.subtract(followed.position()), n, delta, push,
				followed == null ? CustomParticle.NO_FOLLOW : followed.getId(), forced, passed);
			// same ranges as /particle
			double range = forced ? 512 : 32;
			for (ServerPlayer player : l.players()) {
				if (player.blockPosition().closerToCenterThan(pos, range)) PlatformHelper.getInstance().customParticle(player, particle);
			}
		};
	}

	@Nullable
	private static ParticleFile particle(Map<ResourceLocation, ParticleFile> particles, String name, String namespace) {
		ResourceLocation id = Parser.id(name, namespace);
		return id == null ? null : particles.get(id);
	}

	private static String unknownParticle(String name, String namespace, Set<ResourceLocation> files) {
		ResourceLocation id = Parser.id(name, namespace);
		return id == null ? "'" + name + "' isn't a name like " + namespace + ":spark" : ParticleFile.unknown(id, files);
	}

	private static ActionNode playEffect(Args a) {
		Function<Ctx, EffectFile> effect = effectFile(a);
		ValueNode<?> at = a.value("at");
		Map<String, Where> where = a.wheres(), valueWhere = new HashMap<>();
		boolean atEntity = ENTITY.accepts(a.type("at"));
		if (!atEntity && a.type("at") != VEC3) throw a.error("at", "needs an entity or a position, but this is " + a.type("at").words());
		if (!atEntity && !a.has("level")) throw a.error("level", "missing, playing at a position needs a level, like $level");
		ValueNode<?> level = atEntity ? null : a.value("level");
		ValueNode<?> position = atEntity ? null : a.value("at", VEC3);
		ValueNode<?> from = a.has("from") ? a.value("from") : null;
		Map<String, ValueNode<?>> values = values(a, valueWhere);
		return c -> {
			EffectFile file = effect.apply(c);
			ResourceLocation id = file.id();
			Entity e = null;
			Vec3 pos;
			ServerLevel l;
			if (atEntity) {
				e = (Entity) at.eval(c);
				if (e == null) throw new ScriptException("\"at\" is empty", where.get("at"));
				pos = e.position();
				l = (ServerLevel) e.level();
			} else {
				pos = finite("at", (Vec3) position.eval(c), where);
				l = (ServerLevel) level.eval(c);
			}
			int source = PlayedEffect.NO_ENTITY;
			if (from != null) {
				Entity by = (Entity) from.eval(c);
				if (by == null) throw new ScriptException("\"from\" is empty", where.get("from"));
				if (by.level() != l) throw new ScriptException("from is in another level", where.get("from"));
				source = by.getId();
			}
			Map<String, Float> passed = passed(id, file.values(), values, c, valueWhere);
			new PlayedEffect(id, e == null ? PlayedEffect.NO_ENTITY : e.getId(), pos, passed, source, null).send(l);
		};
	}

	private static ActionNode startEffect(Args a) {
		Function<Ctx, EffectFile> effect = effectFile(a);
		ValueNode<?> on = a.value("on");
		Where where = a.where("on");
		Map<String, Where> valueWhere = new HashMap<>();
		Map<String, ValueNode<?>> values = values(a, valueWhere);
		return c -> {
			EffectFile file = effect.apply(c);
			Entity e = effectEntity(on, c, where);
			HeldEffects.start(e, file.id(), passed(file.id(), file.values(), values, c, valueWhere));
		};
	}

	private static ActionNode stopEffect(Args a) {
		Function<Ctx, EffectFile> effect = a.has("effect") ? effectFile(a) : null;
		ValueNode<?> on = a.value("on");
		Where where = a.where("on");
		return c -> {
			Entity e = effectEntity(on, c, where);
			if (effect == null) HeldEffects.stopAll(e);
			else HeldEffects.stop(e, effect.apply(c).id());
		};
	}

	private static BoolNode effectPlaying(Args a) {
		Function<Ctx, EffectFile> effect = effectFile(a);
		ValueNode<?> on = a.value("on");
		Where where = a.where("on");
		return c -> HeldEffects.playing(effectEntity(on, c, where), effect.apply(c).id());
	}

	static Entity effectEntity(ValueNode<?> on, Ctx c, Where where) {
		Entity e = (Entity) on.eval(c);
		if (e == null) throw new ScriptException("\"on\" is empty", where);
		return e;
	}

	static Function<Ctx, EffectFile> effectFile(Args a) {
		ValueNode<?> name = a.value("effect");
		Where where = a.where("effect");
		Map<ResourceLocation, EffectFile> effects = a.effects();
		Set<ResourceLocation> files = a.effectFiles();
		String fixed = a.literal("effect"), namespace = where.file().getNamespace();
		if (fixed != null && effect(effects, fixed, namespace) == null) throw a.error("effect", unknownEffect(fixed, namespace, files));
		return c -> {
			String wanted = (String) name.eval(c);
			EffectFile file = effect(effects, wanted, namespace);
			if (file == null) throw new ScriptException(unknownEffect(wanted, namespace, files), where);
			return file;
		};
	}

	@Nullable
	private static EffectFile effect(Map<ResourceLocation, EffectFile> effects, String name, String namespace) {
		ResourceLocation id = Parser.id(name, namespace);
		return id == null ? null : effects.get(id);
	}

	private static String unknownEffect(String name, String namespace, Set<ResourceLocation> files) {
		ResourceLocation id = Parser.id(name, namespace);
		return id == null ? "'" + name + "' isn't a name like " + namespace + ":slash" : EffectFile.unknown(id, files);
	}

	// the numbers to send to a particle or effect
	private static Map<String, Float> passed(ResourceLocation id, AnimationValues declared, Map<String, ValueNode<?>> values, Ctx c,
		Map<String, Where> where) {
		Map<String, Float> passed = AnimationValues.numbers(given(id, declared.defaults(), values, c, where));
		passed.forEach((key, value) -> {
			String wrong = AnimationValues.wrong(id, declared.defaults(), key, value);
			if (wrong != null) throw new ScriptException(wrong, where.get(key));
		});
		return passed;
	}

	static Vec3 finite(String name, Vec3 v, Map<String, Where> where) {
		if (!Double.isFinite(v.x) || !Double.isFinite(v.y) || !Double.isFinite(v.z)) throw new ScriptException(name + " can't be " + v, where.get(name));
		return v;
	}

	private static Vec3 speed(String name, Vec3 v, Map<String, Where> where) {
		int max = (int) CustomParticle.MAX_SPEED;
		if (!CustomParticle.isSpeed(v)) throw new ScriptException(name + " has to be from -" + max + " to " + max + " on each axis, not " + v, where.get(name));
		return v;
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
		if (!a.has("level")) throw a.error("level", "missing, playing at a position needs a level, like $level");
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

	static float positive(String name, NumberNode value, Ctx c, Where where) {
		double v = value.eval(c);
		if (!Double.isFinite(v) || v < 0) throw new ScriptException(name + " can't be " + v, where);
		return (float) v;
	}

	private static ActionNode playAnimation(Args a) {
		ValueNode<?> of = a.value("of"), name = a.nullable("animation", STRING);
		NumberNode speed = a.number("speed"), fadeIn = a.number("fade_in"), fadeOut = a.number("fade_out");
		BoolNode swingTime = a.has("swing_time") ? a.bool("swing_time") : c -> false;
		BoolNode lean = a.bool("lean"), loop = a.has("loop") ? a.bool("loop") : null;
		NumberNode duration = a.has("duration") ? a.number("duration") : null;
		InteractionHand hand = Combat.hand(a);
		if (a.has("hand") && !a.has("swing_time")) throw a.error("hand", "only works together with \"swing_time\"");
		Map<String, Where> where = a.wheres(), valueWhere = new HashMap<>();
		Map<String, ValueNode<?>> values = values(a, valueWhere);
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
			Map<String, Object> passed = given(id, Scripts.current().animationValues().getOrDefault(id, AnimationValues.NONE).defaults(), values, c, valueWhere);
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

	private static Map<String, ValueNode<?>> values(Args a, Map<String, Where> where) {
		Map<String, ValueNode<?>> values = new LinkedHashMap<>();
		a.map("values").forEach((key, expr) -> {
			values.put(key, a.value(expr));
			where.put(key, expr.where());
		});
		return values;
	}

	private static Map<String, Object> given(ResourceLocation id, Map<String, Object> defaults, Map<String, ValueNode<?>> values, Ctx c,
		Map<String, Where> where) {
		Map<String, Object> given = new HashMap<>();
		values.forEach((name, node) -> {
			Where at = where.get(name);
			String wrong = AnimationValues.wrong(id, defaults, name, null);
			if (wrong != null) throw new ScriptException(wrong, at);
			Object value = node.eval(c);
			ValueType type = AnimationValues.type(defaults.get(name));
			if (AnimationValues.type(value) != type) throw new ScriptException("'" + name + "' of " + id + " needs " + type.words() + ", but got " + value, at);
			given.put(name, value);
		});
		return given;
	}

	private static ActionNode stopAnimation(Args a) {
		ValueNode<?> of = a.value("of");
		ValueNode<?> name = a.has("animation") ? a.nullable("animation", STRING) : null;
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
		ValueNode<?> of = a.value("of"), name = a.has("animation") ? a.nullable("animation", STRING) : null;
		Where where = a.where();
		return c -> of.eval(c) instanceof LivingEntity e && Animator.playing(e, name == null ? null : animationId((String) name.eval(c), where));
	}

	private static NumberNode animationValue(Args a) {
		ValueNode<?> of = a.value("of"), animation = a.nullable("animation", STRING);
		String name = a.name("name");
		NumberNode fallback = a.number("fallback");
		Map<String, Where> where = a.wheres();
		return c -> {
			ResourceLocation id = animationId((String) animation.eval(c), where.get("animation"));
			if (Scripts.current().animation(id) == null) throw new ScriptException("unknown animation " + id, where.get("animation"));
			String wrong = AnimationValues.wrong(id, Scripts.current().animationValues().getOrDefault(id, AnimationValues.NONE).defaults(), name, null);
			if (wrong != null) throw new ScriptException(wrong, where.get("name"));
			if (Scripts.current().animationValues().get(id).defaults().get(name) instanceof String)
				throw new ScriptException("'" + name + "' of " + id + " is text, not a number", where.get("name"));
			Float value = of.eval(c) instanceof LivingEntity e ? Animator.value(e, id, name) : null;
			return value == null ? fallback.eval(c) : value;
		};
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
