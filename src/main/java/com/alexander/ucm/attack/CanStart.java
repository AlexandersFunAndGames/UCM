package com.alexander.ucm.attack;

import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.CountedScript;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.Failures;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Compiler;
import com.alexander.ucm.script.compile.LoadError;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class CanStart extends CountedScript {
	private final Where where;
	private final BoolNode check;
	private final int frameSize;
	private final int self;
	private final int level;
	private final int held;

	private CanStart(Where where, BoolNode check, int frameSize, int self, int level, int held) {
		this.where = where;
		this.check = check;
		this.frameSize = frameSize;
		this.self = self;
		this.level = level;
		this.held = held;
	}

	// compiled for both sides, so no functions or stored data, those only exist on the server
	@Nullable
	static CanStart compile(Expr expr, @Nullable HolderLookup.Provider registries, @Nullable Set<ResourceLocation> stateFiles, List<LoadError> errors) {
		Compiler compiler = new Compiler(expr.where().file(), Side.COMMON, registries, Map.of(), Map.of(), Map.of(), Map.of(), Set.of(), Map.of(), Set.of(),
			Map.of(), Set.of(), stateFiles, Set.of(), errors);
		int self = compiler.declareContext("this", ValueType.PLAYER);
		int level = compiler.declareContext("level", ValueType.LEVEL);
		int held = compiler.declareContext("held", ValueType.NUMBER);
		BoolNode check = (BoolNode) compiler.value(expr, ValueType.BOOLEAN);
		return compiler.failed() ? null : new CanStart(expr.where(), check, compiler.frameSize(), self, level, held);
	}

	public boolean test(Player player, int held) {
		try {
			return check(player, held);
		} catch (ScriptException e) {
			fail(player, e);
			return false;
		}
	}

	// only the first failure, 20 a second would drown the count
	boolean testQuietly(Player player, int held) {
		try {
			return check(player, held);
		} catch (ScriptException e) {
			if (failures() == 0) fail(player, e);
			return false;
		}
	}

	private boolean check(Player player, int held) {
		Ctx c = new Ctx(frameSize, PlatformHelper.getInstance().stepBudget());
		c.obj(self, player);
		c.obj(level, player.level());
		c.num(this.held, held);
		return check.eval(c);
	}

	private void fail(Player player, ScriptException e) {
		if (!countFailure("attack check", where, e.getMessage())) return;
		// clients check this too, only the server keeps track
		if (player instanceof ServerPlayer) Failures.report(e.where(), e.detail());
		else player.displayClientMessage(Failures.line(new LoadError(e.where(), e.detail())), false);
	}
}
