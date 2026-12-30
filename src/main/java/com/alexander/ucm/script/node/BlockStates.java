package com.alexander.ucm.script.node;

import com.alexander.ucm.effect.Materials;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Args;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

import static com.alexander.ucm.script.ValueType.BLOCK_STATE;
import static com.alexander.ucm.script.ValueType.LEVEL;
import static com.alexander.ucm.script.ValueType.STRING;
import static com.alexander.ucm.script.ValueType.VEC3;

final class BlockStates {
	static void register(BiConsumer<String, NodeType> r) {
		r.accept("block_at", NodeType.value(BLOCK_STATE).in("level", LEVEL).in("at", VEC3).build(BlockStates::blockAt));
		r.accept("block_material", NodeType.value(STRING).in("level", LEVEL).in("at", VEC3).build(BlockStates::blockMaterial));
		r.accept("state_of", NodeType.value(BLOCK_STATE).in("block", IdKind.BLOCK).build(BlockStates::stateOf));
		r.accept("state_value", NodeType.value(STRING).in("state", BLOCK_STATE).in("name", STRING).build(BlockStates::stateValue));
		r.accept("with_state", NodeType.value(BLOCK_STATE).in("state", BLOCK_STATE).in("name", STRING).in("value", STRING).build(BlockStates::withState));
	}

	private static ValueNode<BlockState> blockAt(Args a) {
		ValueNode<?> level = a.value("level"), at = a.value("at");
		return c -> {
			Level l = (Level) level.eval(c);
			BlockPos pos = BlockPos.containing((Vec3) at.eval(c));
			return l.isLoaded(pos) ? l.getBlockState(pos) : null;
		};
	}

	private static ValueNode<String> blockMaterial(Args a) {
		ValueNode<BlockState> block = blockAt(a);
		return c -> {
			BlockState state = (BlockState) block.eval(c);
			ResourceLocation material = state == null ? null : Materials.of(state);
			return material == null ? "" : material.toString();
		};
	}

	private static ValueNode<BlockState> stateOf(Args a) {
		ValueNode<?> block = a.value("block");
		String literal = a.literal("block");
		if (literal != null && defaultState(literal) == null) throw a.error("block", "unknown block '" + literal + "'");
		Where where = a.where();
		return c -> {
			Object id = block.eval(c);
			BlockState state = defaultState(String.valueOf(id));
			if (state == null) throw new ScriptException("unknown block '" + id + "'", where);
			return state;
		};
	}

	@Nullable
	private static BlockState defaultState(String text) {
		ResourceLocation id = ResourceLocation.tryParse(text);
		return id == null ? null : BuiltInRegistries.BLOCK.getOptional(id).map(Block::defaultBlockState).orElse(null);
	}

	private static ValueNode<String> stateValue(Args a) {
		ValueNode<?> state = a.value("state"), name = a.nullable("name", STRING);
		Where where = a.where();
		return c -> {
			BlockState s = (BlockState) state.eval(c);
			Object wanted = name.eval(c);
			if (wanted == null || wanted.toString().isEmpty()) throw new ScriptException("there's no name to look up", where);
			var property = s.getBlock().getStateDefinition().getProperty(wanted.toString());
			return property == null ? null : text(s, property);
		};
	}

	private static <T extends Comparable<T>> String text(BlockState state, Property<T> property) {
		return property.getName(state.getValue(property));
	}

	private static ValueNode<BlockState> withState(Args a) {
		ValueNode<?> state = a.value("state"), name = a.value("name"), value = a.value("value");
		Where where = a.where();
		return c -> {
			BlockState s = (BlockState) state.eval(c);
			String wanted = String.valueOf(name.eval(c));
			var property = s.getBlock().getStateDefinition().getProperty(wanted);
			if (property != null) return with(s, property, String.valueOf(value.eval(c)), where);
			String names = s.getProperties().stream().map(Property::getName).collect(Collectors.joining(", "));
			throw new ScriptException(BuiltInRegistries.BLOCK.getKey(s.getBlock()) + " has no '" + wanted + "', "
				+ (names.isEmpty() ? "it has nothing to change" : "it has " + names), where);
		};
	}

	private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, String value, Where where) {
		T parsed = property.getValue(value).orElseThrow(() -> new ScriptException(property.getName() + " can't be '" + value + "', it takes "
			+ property.getPossibleValues().stream().map(property::getName).collect(Collectors.joining(", ")), where));
		return state.setValue(property, parsed);
	}
}
