package com.alexander.ucm.script.node;

import com.alexander.ucm.data.Scripts;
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
import com.alexander.ucm.script.compile.Parser;
import com.alexander.ucm.state.StateFile;
import com.alexander.ucm.state.States;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.ENTITY;
import static com.alexander.ucm.script.ValueType.NUMBER;

final class StateBlocks {
	static void register(BiConsumer<String, NodeType> r) {
		r.accept("start_state", NodeType.action().in("state", IdKind.STATE).optional("on", ENTITY).optional("length", NUMBER).side(Side.SERVER)
			.build(StateBlocks::start));
		r.accept("stop_state", NodeType.action().optional("on", ENTITY).optional("state", IdKind.STATE).side(Side.SERVER).build(StateBlocks::stop));
		r.accept("has_state", NodeType.value(BOOLEAN).optional("on", ENTITY).in("state", IdKind.STATE).build(a -> {
			Function<Ctx, States.On> state = state(a);
			return (BoolNode) c -> state.apply(c) != null;
		}));
		r.accept("state_time_left", NodeType.value(NUMBER).optional("on", ENTITY).in("state", IdKind.STATE).build(a -> {
			Function<Ctx, States.On> state = state(a);
			return (NumberNode) c -> {
				States.On on = state.apply(c);
				if (on == null) return 0;
				return on.ticks() < 0 ? -1 : on.ticks() / 20.0;
			};
		}));
	}

	private static ActionNode start(Args a) {
		Function<Ctx, ResourceLocation> state = id(a);
		NumberNode length = a.has("length") ? a.number("length") : null;
		ValueNode<?> on = a.valueOrThis("on");
		Where where = a.where(), onWhere = a.where("on");
		return c -> {
			if (!(Effects.effectEntity(on, c, onWhere) instanceof LivingEntity entity)) throw new ScriptException("only living entities can be in a state", onWhere);
			ResourceLocation id = state.apply(c);
			StateFile file = Scripts.current().states().get(id);
			if (file == null) throw new ScriptException(StateFile.unknown(id, Scripts.current().stateFiles()), where);
			int ticks = file.length();
			if (length != null) {
				double seconds = length.eval(c);
				if (!(seconds > 0)) throw new ScriptException("length has to be above 0, got " + seconds, where);
				ticks = (int) Math.ceil(seconds * 20);
			}
			States.start(entity, file, ticks);
		};
	}

	private static ActionNode stop(Args a) {
		Function<Ctx, ResourceLocation> state = a.has("state") ? id(a) : null;
		ValueNode<?> on = a.valueOrThis("on");
		Where where = a.where("on");
		return c -> {
			if (!(Effects.effectEntity(on, c, where) instanceof LivingEntity entity)) return;
			if (state == null) States.stopAll(entity);
			else States.stop(entity, state.apply(c));
		};
	}

	// gives null when the entity isn't in it
	private static Function<Ctx, States.On> state(Args a) {
		Function<Ctx, ResourceLocation> state = id(a);
		ValueNode<?> on = a.valueOrThis("on");
		Where where = a.where("on");
		return c -> PlatformHelper.getInstance().states(Effects.effectEntity(on, c, where)).on().get(state.apply(c));
	}

	private static Function<Ctx, ResourceLocation> id(Args a) {
		ValueNode<?> name = a.value("state");
		Where where = a.where("state");
		String fixed = a.literal("state"), namespace = where.file().getNamespace();
		if (fixed != null) {
			ResourceLocation id = Parser.id(fixed, namespace);
			if (id == null) throw a.error("state", "'" + fixed + "' isn't a valid id");
			Set<ResourceLocation> files = a.stateFiles();
			if (files != null && !files.contains(id.withPrefix(StateFile.STATES))) throw a.error("state", StateFile.unknown(id, files));
			return c -> id;
		}
		return c -> {
			String wanted = (String) name.eval(c);
			ResourceLocation id = Parser.id(wanted, namespace);
			if (id == null) throw new ScriptException("'" + wanted + "' isn't a valid id", where);
			return id;
		};
	}

	private StateBlocks() {
	}
}
