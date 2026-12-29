package com.alexander.ucm.attack;

import com.alexander.ucm.Constants;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Side;
import com.alexander.ucm.script.ValueType;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Compiler;
import com.alexander.ucm.script.compile.LoadError;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class CanStart {
	private final Where where;
	private final BoolNode check;
	private final int frameSize;
	private final int self;
	private final int level;
	private final int held;
	private int failures;
	@Nullable
	private String firstFailure;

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
		Ctx c = new Ctx(frameSize, PlatformHelper.getInstance().stepBudget());
		c.obj(self, player);
		c.obj(level, player.level());
		c.num(this.held, held);
		try {
			return check.eval(c);
		} catch (ScriptException e) {
			fail(e.getMessage());
			return false;
		}
	}

	private void fail(String message) {
		if (failures++ > 0) return;
		firstFailure = message;
		Constants.LOGGER.error("UCM attack check {} failed, further failures are only counted until the next reload: {}", where, message);
	}

	public int failures() {
		return failures;
	}

	@Nullable
	public String firstFailure() {
		return firstFailure;
	}
}
