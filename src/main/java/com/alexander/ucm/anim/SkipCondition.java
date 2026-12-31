package com.alexander.ucm.anim;

import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.CountedScript;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.Failures;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Where;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;

public final class SkipCondition extends CountedScript {
	private final Source source;
	private final BoolNode value;
	private final int frameSize, self, level;
	private final Map<String, Integer> values;

	public record Source(ResourceLocation animation, int row, Where where, Expr value) {
	}

	public SkipCondition(Source source, BoolNode value, int frameSize, int self, int level, Map<String, Integer> values) {
		this.source = source;
		this.value = value;
		this.frameSize = frameSize;
		this.self = self;
		this.level = level;
		this.values = values;
	}

	int row() {
		return source.row;
	}

	boolean holds(LivingEntity entity, Map<String, Object> values, int budget) {
		Ctx c = new Ctx(frameSize, budget);
		c.obj(self, entity);
		c.obj(level, entity.level());
		AnimationValues.put(c, this.values, values);
		try {
			return value.eval(c);
		} catch (ScriptException e) {
			if (countFailure("animation skip", source.where, e.getMessage())) Failures.report(e.where(), e.detail());
			return false;
		}
	}
}
