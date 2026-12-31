package com.alexander.ucm.script.node;

import com.alexander.ucm.ai.AiMob;
import com.alexander.ucm.mixin.PathNavigationAccessor;
import com.alexander.ucm.mixin.WallClimberNavigationAccessor;
import com.alexander.ucm.script.ActionNode;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.IdKind;
import com.alexander.ucm.script.NodeType;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueNode;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Args;
import com.alexander.ucm.script.compile.CompileException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import java.util.function.BiConsumer;

import static com.alexander.ucm.script.ValueType.BOOLEAN;
import static com.alexander.ucm.script.ValueType.MOB;
import static com.alexander.ucm.script.ValueType.NUMBER;
import static com.alexander.ucm.script.ValueType.VEC3;

final class Navigation {
	private static final int MAX_DISTANCE = 64;

	static void register(BiConsumer<String, NodeType> r) {
		r.accept("move_to", NodeType.action().in("of", MOB).in("to", VEC3).in("speed", NUMBER, 1).side(Side.SERVER).build(a -> {
			ValueNode<?> of = a.value("of"), to = a.value("to");
			NumberNode speed = a.number("speed");
			Where where = a.where();
			return (ActionNode) c -> {
				Mob mob = (Mob) of.eval(c);
				if (mob == null) throw new ScriptException("there's no mob to move", where);
				Vec3 pos = (Vec3) to.eval(c);
				double s = speed.eval(c);
				if (!Double.isFinite(s)) throw new ScriptException("speed can't be " + s, where);
				moveTo(mob, pos, s);
			};
		}));
		r.accept("stop_moving", NodeType.action().in("of", MOB).side(Side.SERVER).build(a -> {
			ValueNode<?> of = a.value("of");
			Where where = a.where();
			return (ActionNode) c -> {
				Mob mob = (Mob) of.eval(c);
				if (mob == null) throw new ScriptException("there's no mob to stop", where);
				stop(mob);
				((AiMob) moved(mob)).ucm$stopStrafe();
			};
		}));
		r.accept("has_path", NodeType.value(BOOLEAN).in("of", MOB).build(a -> {
			ValueNode<?> of = a.value("of");
			return (BoolNode) c -> of.eval(c) instanceof Mob mob && mob.getNavigation().isInProgress();
		}));
		r.accept("can_reach", NodeType.value(BOOLEAN).in("of", MOB).in("to", VEC3).side(Side.SERVER).build(a -> {
			ValueNode<?> of = a.value("of"), to = a.value("to");
			return (BoolNode) c -> of.eval(c) instanceof Mob mob && canReach(mob, (Vec3) to.eval(c));
		}));
		r.accept("find_spot", NodeType.value(VEC3).in("of", MOB).in("direction", IdKind.SPOT_DIRECTION).in("from", VEC3).in("distance", NUMBER, 10)
			.side(Side.SERVER).build(Navigation::findSpot));
		r.accept("strafe", NodeType.action().in("of", MOB).in("forward", NUMBER, 0).in("sideways", NUMBER, 0.5).side(Side.SERVER).build(a -> {
			ValueNode<?> of = a.value("of");
			NumberNode forward = a.number("forward"), sideways = a.number("sideways");
			Where where = a.where();
			return (ActionNode) c -> {
				Mob mob = (Mob) of.eval(c);
				if (mob == null) throw new ScriptException("there's no mob to strafe", where);
				double f = forward.eval(c), s = sideways.eval(c);
				if (!Double.isFinite(f)) throw new ScriptException("forward can't be " + f, where);
				if (!Double.isFinite(s)) throw new ScriptException("sideways can't be " + s, where);
				stop(mob);
				// vanilla counts left as positive
				mob.getMoveControl().strafe((float) f, (float) -s);
				((AiMob) moved(mob)).ucm$strafed();
			};
		}));
	}

	// a ridden mob is the one navigation and move control drive
	private static Mob moved(Mob mob) {
		return mob.getControlledVehicle() instanceof Mob vehicle ? vehicle : mob;
	}

	private static void stop(Mob mob) {
		PathNavigation navigation = mob.getNavigation();
		navigation.stop();
		// spiders head for this even without a path
		if (navigation instanceof WallClimberNavigationAccessor climber) climber.ucm$setPathToPosition(null);
	}

	private static void moveTo(Mob mob, Vec3 pos, double speed) {
		((AiMob) moved(mob)).ucm$stopStrafe();
		PathNavigation navigation = mob.getNavigation();
		AiMob ai = (AiMob) mob;
		BlockPos block = BlockPos.containing(pos);
		long now = mob.level().getGameTime();
		AiMob.Search last = ai.ucm$moveSearch();
		if (last != null) {
			long since = now - last.time();
			boolean wait = block.equals(last.to()) ? !last.reached() && since < 20 : since < 4 && (!last.reached() || navigation.isInProgress());
			if (wait) {
				navigation.setSpeedModifier(speed);
				return;
			}
		}
		Path path = navigation.createPath(pos.x, pos.y, pos.z, 1);
		// no search ran if it can't path from here, like mid jump
		if (path != null || ((PathNavigationAccessor) navigation).ucm$canUpdatePath()) {
			ai.ucm$setMoveSearch(new AiMob.Search(block, now, path != null && path.canReach()));
		}
		navigation.moveTo(path, speed);
	}

	private static boolean canReach(Mob mob, Vec3 pos) {
		AiMob ai = (AiMob) mob;
		BlockPos block = BlockPos.containing(pos);
		long now = mob.level().getGameTime();
		AiMob.Search last = ai.ucm$reachSearch();
		if (last != null && block.equals(last.to()) && now - last.time() < 10) return last.reached();
		PathNavigation navigation = mob.getNavigation();
		PathNavigationAccessor access = (PathNavigationAccessor) navigation;
		BlockPos target = navigation.getTargetPos();
		int range = access.ucm$getReachRange();
		WallClimberNavigationAccessor climber = navigation instanceof WallClimberNavigationAccessor c ? c : null;
		BlockPos heading = climber == null ? null : climber.ucm$getPathToPosition();
		Path path = navigation.createPath(pos.x, pos.y, pos.z, 1);
		if (climber != null) climber.ucm$setPathToPosition(heading);
		access.ucm$setTargetPos(target);
		access.ucm$setReachRange(range);
		boolean reached = path != null && path.canReach();
		if (path != null || access.ucm$canUpdatePath()) ai.ucm$setReachSearch(new AiMob.Search(block, now, reached));
		return reached;
	}

	private static ValueNode<Vec3> findSpot(Args a) {
		String direction = a.literal("direction");
		if (!"away".equals(direction) && !"toward".equals(direction) && !"around".equals(direction)) {
			throw new CompileException(a.where("direction"), "expected \"away\", \"toward\" or \"around\"");
		}
		ValueNode<?> of = a.value("of"), from = a.value("from");
		NumberNode distance = a.number("distance");
		Where where = a.where();
		return c -> {
			Entity e = (Entity) of.eval(c);
			if (e == null) throw new ScriptException("there's no mob to find a spot for", where);
			if (!(e instanceof PathfinderMob mob)) {
				throw new ScriptException(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()) + " can't look for a spot", where);
			}
			double d = distance.eval(c);
			if (!(d >= 1)) throw new ScriptException("distance can't be " + d, where);
			int across = (int) Math.min(d, MAX_DISTANCE), up = Math.min(across, 7);
			if (direction.equals("around")) return DefaultRandomPos.getPos(mob, across, up);
			Vec3 point = (Vec3) from.eval(c);
			if (direction.equals("toward")) return DefaultRandomPos.getPosTowards(mob, across, up, point, Math.PI / 2);
			Vec3 spot = DefaultRandomPos.getPosAway(mob, across, up, point);
			return spot == null || point.distanceToSqr(spot) < mob.distanceToSqr(point) ? null : spot;
		};
	}
}
