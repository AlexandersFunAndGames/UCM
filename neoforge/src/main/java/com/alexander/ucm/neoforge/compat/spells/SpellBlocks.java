package com.alexander.ucm.neoforge.compat.spells;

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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.function.BiConsumer;
import java.util.function.Function;

import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.LIVING;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.PLAYER;
import static com.alexander.ucm.script.ValueType.STRING;

public final class SpellBlocks {
	private static boolean casting;

	public static void register(BiConsumer<String, NodeType> r) {
		r.accept("cast_spell", NodeType.action().in("of", LIVING).in("spell", IdKind.SPELL).in("level", NUMBER, 1).side(Side.SERVER)
			.build(SpellBlocks::cast));
		r.accept("stop_casting", NodeType.action().in("of", LIVING).side(Side.SERVER).build(SpellBlocks::stop));
		r.accept("is_casting", NodeType.value(BOOLEAN).in("of", LIVING).optional("spell", IdKind.SPELL).side(Side.SERVER).build(a -> {
			Function<Ctx, LivingEntity> of = living(a);
			Function<Ctx, ResourceLocation> spell = a.has("spell") ? spell(a) : null;
			return (BoolNode) c -> {
				ResourceLocation current = Spells.system().casting(of.apply(c));
				return current != null && (spell == null || current.equals(spell.apply(c)));
			};
		}));
		r.accept("casting_spell", NodeType.value(STRING).in("of", LIVING).side(Side.SERVER).build(a -> {
			Function<Ctx, LivingEntity> of = living(a);
			return (ValueNode<String>) c -> {
				ResourceLocation current = Spells.system().casting(of.apply(c));
				return current == null ? "" : current.toString();
			};
		}));
	}

	public static void registerMana(BiConsumer<String, NodeType> r) {
		r.accept("mana", NodeType.value(NUMBER).in("of", PLAYER).side(Side.SERVER).build(a -> {
			Function<Ctx, LivingEntity> of = living(a);
			return (NumberNode) c -> Spells.mana().get((Player) of.apply(c));
		}));
		r.accept("set_mana", NodeType.action().in("of", PLAYER).in("value", NUMBER).side(Side.SERVER).build(SpellBlocks::setMana));
	}

	// true while cast_spell is starting one
	static boolean casting() {
		return casting;
	}

	private static ActionNode cast(Args a) {
		Function<Ctx, LivingEntity> of = living(a);
		Function<Ctx, ResourceLocation> spell = spell(a);
		NumberNode level = a.number("level");
		Where where = a.where(), ofWhere = a.where("of");
		return c -> {
			LivingEntity caster = of.apply(c);
			if (!Spells.system().canCast(caster)) throw new ScriptException("only players and Iron's casting mobs can cast with this version", ofWhere);
			double wanted = level.eval(c);
			if (!(wanted >= 1)) throw new ScriptException("level has to be at least 1, got " + wanted, where);
			ResourceLocation id = spell.apply(c);
			if (!SpellTriggers.firing()) {
				cast(caster, id, (int) wanted);
				return;
			}
			MinecraftServer server = caster.getServer();
			server.tell(new TickTask(server.getTickCount(), () -> {
				if (caster.isAlive() && !caster.isRemoved()) cast(caster, id, (int) wanted);
			}));
		};
	}

	private static void cast(LivingEntity caster, ResourceLocation spell, int level) {
		boolean before = casting;
		casting = true;
		try {
			Spells.system().cast(caster, spell, level);
		} finally {
			casting = before;
		}
	}

	private static ActionNode stop(Args a) {
		Function<Ctx, LivingEntity> of = living(a);
		return c -> Spells.system().stop(of.apply(c));
	}

	private static ActionNode setMana(Args a) {
		Function<Ctx, LivingEntity> of = living(a);
		NumberNode value = a.number("value");
		return c -> {
			if (of.apply(c) instanceof ServerPlayer player) Spells.mana().set(player, (float) Math.max(value.eval(c), 0));
		};
	}

	private static Function<Ctx, LivingEntity> living(Args a) {
		ValueNode<?> of = a.value("of");
		Where where = a.where("of");
		return c -> {
			LivingEntity entity = (LivingEntity) of.eval(c);
			if (entity == null) throw new ScriptException("there's no entity here", where);
			return entity;
		};
	}

	private static Function<Ctx, ResourceLocation> spell(Args a) {
		ValueNode<?> name = a.value("spell");
		Where where = a.where("spell");
		String namespace = where.file().getNamespace();
		return c -> {
			String wanted = (String) name.eval(c);
			ResourceLocation id = Parser.id(wanted, namespace);
			if (id == null || !Spells.system().knows(id)) throw new ScriptException("unknown spell '" + wanted + "'", where);
			return id;
		};
	}

	private SpellBlocks() {
	}
}
