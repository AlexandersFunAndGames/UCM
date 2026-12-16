package com.alexander.ucm.script.node;

import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Args;
import com.alexander.ucm.script.compile.CompileException;
import com.alexander.ucm.store.Behavior;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.arguments.ParticleArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.function.BiConsumer;

import static com.alexander.ucm.script.ValueType.ANY;
import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.ENTITY;
import static com.alexander.ucm.script.ValueType.LEVEL;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.STRING;
import static com.alexander.ucm.script.ValueType.VEC3;

public final class Effects {
	public static final int MAX_PARTICLES = 10_000;

	static void register(BiConsumer<String, NodeType> r) {
		r.accept("particle", NodeType.action().in("particle", STRING).in("level", LEVEL).in("at", VEC3).optional("spread", VEC3)
			.in("count", NUMBER, 1).in("speed", NUMBER, 0).optional("force", BOOLEAN).side(Side.SERVER)
			.build(Effects::particle));
		r.accept("play_sound", NodeType.action().id("sound").in("at", ANY).optional("level", LEVEL).optional("source", STRING)
			.in("volume", NUMBER, 1).in("pitch", NUMBER, 1).side(Side.SERVER)
			.build(Effects::playSound));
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
		Where where = a.where().child("count");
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
		Where where = a.where().child("particle");
		String text = a.literal("particle");
		if (text == null) throw new CompileException(where, "expected a particle written right in the script, like \"minecraft:flame\"");
		StringReader reader = new StringReader(text);
		try {
			ParticleOptions particle = ParticleArgument.readParticle(reader, a.registries());
			if (reader.canRead()) throw new CompileException(where, "unexpected '" + reader.getRemaining() + "' after the particle");
			return particle;
		} catch (CommandSyntaxException e) {
			throw new CompileException(where, e.getMessage());
		}
	}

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
				if (e == null) throw new ScriptException("tried to play a sound at nothing", where);
				e.level().playSound(null, e.getX(), e.getY(), e.getZ(), sound, source == null ? e.getSoundSource() : source,
					positive("volume", volume, c, where), positive("pitch", pitch, c, where));
			};
		}
		if (atType != VEC3) throw a.error("'at' needs an entity or a position, got " + atType);
		if (!a.has("level")) throw a.error("playing at a position needs a level, like \"level\": \"$level\"");
		ValueNode<?> level = a.value("level");
		SoundSource category = source == null ? SoundSource.NEUTRAL : source;
		return c -> {
			Vec3 pos = (Vec3) at.eval(c);
			((Level) level.eval(c)).playSound(null, pos.x, pos.y, pos.z, sound, category, positive("volume", volume, c, where), positive("pitch", pitch, c, where));
		};
	}

	private static SoundSource source(Args a) {
		Where where = a.where().child("source");
		String name = a.literal("source");
		if (name == null) throw new CompileException(where, "expected a sound source written right in the script, like \"hostile\"");
		SoundSource source = (SoundSource) Behavior.SOUND_SOURCE.named(name);
		if (source == null) throw new CompileException(where, "unknown sound source '" + name + "', use one of " + String.join(", ", Behavior.SOUND_SOURCE.names()));
		return source;
	}

	private static float positive(String name, NumberNode value, Ctx c, Where where) {
		double v = value.eval(c);
		if (!Double.isFinite(v) || v < 0) throw new ScriptException(name + " can't be " + v, where);
		return (float) v;
	}
}
