package com.alexander.ucm.script.node;

import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Args;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.apache.commons.lang3.mutable.MutableDouble;

import javax.annotation.Nullable;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.LEVEL;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.STRING;
import static com.alexander.ucm.script.ValueType.VEC3;

final class World {
	private static final double MAX_RANGE = 128;

	static void register(BiConsumer<String, NodeType> r) {
		r.accept("block", NodeType.value(STRING).in("level", LEVEL).in("at", VEC3).build(World::block));
		r.accept("ground", NodeType.value(VEC3).in("level", LEVEL).in("at", VEC3).in("range", NUMBER, 16).build(World::ground));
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

	private static ValueNode<Vec3> ground(Args a) {
		ValueNode<?> level = a.value("level"), at = a.value("at");
		NumberNode range = a.number("range");
		Where where = a.where();
		return c -> {
			Level l = (Level) level.eval(c);
			Vec3 pos = (Vec3) at.eval(c);
			double r = range.eval(c);
			if (!(r >= 0)) throw new ScriptException("range can't be " + r, where);
			// isLoaded is false above the build limit
			if (!l.hasChunk(SectionPos.blockToSectionCoord(pos.x), SectionPos.blockToSectionCoord(pos.z))) return null;
			double reach = Math.min(r, MAX_RANGE);
			double y = pos.y;
			double top = surface(l, pos, y);
			if (Double.isNaN(top)) return below(c, l, pos, reach, where);
			while (!Double.isNaN(top) && top - pos.y <= reach) {
				c.step(where);
				y = top;
				top = surface(l, pos, y);
			}
			return Double.isNaN(top) ? new Vec3(pos.x, y, pos.z) : null;
		};
	}

	// the top of the collision box around this height, NaN when it's free
	private static double surface(Level level, Vec3 at, double y) {
		BlockPos pos = BlockPos.containing(at.x, y, at.z);
		double top = around(level, pos, at, y);
		// fences and walls reach into the block above
		return Double.isNaN(top) ? around(level, pos.below(), at, y) : top;
	}

	private static double around(Level level, BlockPos pos, Vec3 at, double y) {
		VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
		if (shape.isEmpty()) return Double.NaN;
		double x = at.x - pos.getX(), z = at.z - pos.getZ();
		MutableDouble top = new MutableDouble(Double.NaN);
		shape.forAllBoxes((x1, y1, z1, x2, y2, z2) -> {
			if (x1 <= x && x <= x2 && z1 <= z && z <= z2 && pos.getY() + y1 <= y && y < pos.getY() + y2) top.setValue(pos.getY() + y2);
		});
		return top.doubleValue();
	}

	@Nullable
	private static Vec3 below(Ctx c, Level level, Vec3 at, double range, Where where) {
		MutableDouble best = new MutableDouble(Double.NEGATIVE_INFINITY);
		BlockPos.MutableBlockPos pos = BlockPos.containing(at).mutable();
		for (int lowest = Mth.floor(at.y - range) - 1; pos.getY() >= lowest; pos.move(Direction.DOWN)) {
			c.step(where);
			VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
			if (!shape.isEmpty()) {
				double x = at.x - pos.getX(), z = at.z - pos.getZ();
				int height = pos.getY();
				shape.forAllBoxes((x1, y1, z1, x2, y2, z2) -> {
					if (x1 <= x && x <= x2 && z1 <= z && z <= z2 && height + y2 <= at.y) best.setValue(Math.max(best.doubleValue(), height + y2));
				});
			}
			// nothing further down reaches this high
			if (best.doubleValue() >= pos.getY() + 0.5) break;
		}
		return best.doubleValue() >= at.y - range ? new Vec3(at.x, best.doubleValue(), at.z) : null;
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
