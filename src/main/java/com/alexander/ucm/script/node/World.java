package com.alexander.ucm.script.node;

import com.alexander.ucm.data.Scripts;
import com.alexander.ucm.move.Hits;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.Property;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Args;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.apache.commons.lang3.mutable.MutableDouble;

import javax.annotation.Nullable;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

import static com.alexander.ucm.script.ValueType.BLOCK_STATE;
import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.ENTITY;
import static com.alexander.ucm.script.ValueType.LEVEL;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.PLAYER;
import static com.alexander.ucm.script.ValueType.STRING;
import static com.alexander.ucm.script.ValueType.VEC3;

final class World {
	private static final double MAX_RANGE = 128;

	static void register(BiConsumer<String, NodeType> r) {
		r.accept("set_block", NodeType.action().in("level", LEVEL).in("at", VEC3).in("state", BLOCK_STATE).side(Side.SERVER).build(World::setBlock));
		r.accept("break_block", NodeType.action().in("level", LEVEL).in("at", VEC3).in("drops", BOOLEAN, true).optional("breaker", ENTITY)
			.side(Side.SERVER).build(World::breakBlock));
		r.accept("crack_block", NodeType.action().in("level", LEVEL).in("at", VEC3).in("stage", NUMBER).in("duration", NUMBER, 1)
			.side(Side.SERVER).build(World::crackBlock));
		r.accept("break_time", NodeType.value(NUMBER).in("level", LEVEL).in("at", VEC3).in("by", PLAYER).build(World::breakTime));
		r.accept("ground", NodeType.value(VEC3).in("level", LEVEL).in("at", VEC3).in("range", NUMBER, 16).build(World::ground));
		r.accept("is_block", NodeType.value(BOOLEAN).in("level", LEVEL).in("at", VEC3).in("block", IdKind.BLOCKS).build(World::isBlock));
	}

	static void properties(BiConsumer<String, Property> p) {
		p.accept("block", Property.of(BLOCK_STATE, STRING, (BlockState s) -> BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString(), null));
		p.accept("is_solid", Property.bool(BLOCK_STATE, BlockState::blocksMotion, null));
		p.accept("is_air", Property.bool(BLOCK_STATE, BlockState::isAir, null));
		p.accept("replaceable", Property.bool(BLOCK_STATE, (BlockState s) -> s.canBeReplaced(), null));
		p.accept("hardness", Property.number(BLOCK_STATE, (BlockState s) -> s.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO), null));
		p.accept("light", Property.number(BLOCK_STATE, (BlockState s) -> s.getLightEmission(), null));
	}

	private static ActionNode setBlock(Args a) {
		ValueNode<?> level = a.value("level"), at = a.value("at"), state = a.value("state");
		return c -> {
			Level l = (Level) level.eval(c);
			BlockPos pos = BlockPos.containing((Vec3) at.eval(c));
			BlockState s = (BlockState) state.eval(c);
			if (!l.isLoaded(pos)) return;
			Cracks.clear((ServerLevel) l, pos);
			l.setBlockAndUpdate(pos, s);
		};
	}

	private static ActionNode breakBlock(Args a) {
		ValueNode<?> level = a.value("level"), at = a.value("at");
		BoolNode drops = a.bool("drops");
		ValueNode<?> breaker = a.has("breaker") ? a.value("breaker") : null;
		Where where = a.where();
		return c -> {
			Level l = (Level) level.eval(c);
			BlockPos pos = BlockPos.containing((Vec3) at.eval(c));
			if (!l.isLoaded(pos)) return;
			BlockState state = l.getBlockState(pos);
			if (state.isAir()) return;
			Entity by = breaker == null ? null : (Entity) breaker.eval(c);
			if (breaker != null && by == null) throw new ScriptException("there's no breaker", where);
			if (by instanceof Player player && !PlatformHelper.getInstance().canBreak(l, pos, state, player)) return;
			Cracks.clear((ServerLevel) l, pos);
			boolean drop = drops.eval(c);
			// same check as mining it by hand
			if (by instanceof Player player) drop &= !player.isCreative() && PlatformHelper.getInstance().canHarvest(l, pos, state, player);
			// destroyBlock always drops as if nothing was held
			if (drop && by instanceof LivingEntity living) {
				Block.dropResources(state, l, pos, l.getBlockEntity(pos), by, Hits.held(living, InteractionHand.MAIN_HAND));
				drop = false;
			}
			l.destroyBlock(pos, drop, by);
		};
	}

	private static ActionNode crackBlock(Args a) {
		ValueNode<?> level = a.value("level"), at = a.value("at");
		NumberNode stage = a.number("stage"), duration = a.number("duration");
		Where where = a.where();
		return c -> {
			ServerLevel l = (ServerLevel) level.eval(c);
			BlockPos pos = BlockPos.containing((Vec3) at.eval(c));
			double wanted = stage.eval(c), seconds = duration.eval(c);
			if (!(wanted >= -1 && wanted < 10)) throw new ScriptException("stage has to be 0 to 9, or -1 to clear, got " + wanted, where);
			if (!(seconds > 0)) throw new ScriptException("duration has to be above 0, got " + seconds, where);
			if (l.isLoaded(pos)) Cracks.show(l, pos, Mth.floor(wanted), Math.min(seconds, Scripts.MAX_SECONDS));
		};
	}

	private static NumberNode breakTime(Args a) {
		ValueNode<?> level = a.value("level"), at = a.value("at"), by = a.value("by");
		Where where = a.where();
		return c -> {
			Level l = (Level) level.eval(c);
			BlockPos pos = BlockPos.containing((Vec3) at.eval(c));
			if (!(by.eval(c) instanceof Player player)) throw new ScriptException("there's no player to time the break for", where);
			if (!l.isLoaded(pos)) return -1;
			// creative breaks anything at once, even bedrock
			if (player.isCreative()) return 0;
			float progress = l.getBlockState(pos).getDestroyProgress(player, l, pos);
			if (progress <= 0) return -1;
			return progress >= 1 ? 0 : Math.ceil(1 / progress) / 20;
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
