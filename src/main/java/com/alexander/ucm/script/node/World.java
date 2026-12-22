package com.alexander.ucm.script.node;

import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.compile.Args;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

import java.util.function.BiConsumer;
import java.util.function.Predicate;

import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.LEVEL;
import static com.alexander.ucm.script.ValueType.STRING;
import static com.alexander.ucm.script.ValueType.VEC3;

final class World {
	static void register(BiConsumer<String, NodeType> r) {
		r.accept("block", NodeType.value(STRING).in("level", LEVEL).in("at", VEC3).build(World::block));
		r.accept("is_block", NodeType.value(BOOLEAN).in("level", LEVEL).in("at", VEC3).in("block", IdKind.BLOCK).build(World::isBlock));
	}

	private static ValueNode<String> block(Args a) {
		ValueNode<?> level = a.value("level"), at = a.value("at");
		return c -> {
			Level l = (Level) level.eval(c);
			BlockPos pos = BlockPos.containing((Vec3) at.eval(c));
			return l.isLoaded(pos) ? BuiltInRegistries.BLOCK.getKey(l.getBlockState(pos).getBlock()).toString() : null;
		};
	}

	private static BoolNode isBlock(Args a) {
		Predicate<Holder<Block>> block = a.idOrTag("block", BuiltInRegistries.BLOCK);
		ValueNode<?> level = a.value("level"), at = a.value("at");
		return c -> {
			Level l = (Level) level.eval(c);
			BlockPos pos = BlockPos.containing((Vec3) at.eval(c));
			return l.isLoaded(pos) && block.test(l.getBlockState(pos).getBlockHolder());
		};
	}
}
