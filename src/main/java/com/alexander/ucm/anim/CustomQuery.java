package com.alexander.ucm.anim;

import com.alexander.ucm.Constants;
import com.alexander.ucm.anim.molang.Molang;
import com.alexander.ucm.platform.PlatformHelper;
import com.alexander.ucm.script.BoolNode;
import com.alexander.ucm.script.Ctx;
import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.Failures;
import com.alexander.ucm.script.Node;
import com.alexander.ucm.script.NumberNode;
import com.alexander.ucm.script.ScriptException;
import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.Parser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;

public final class CustomQuery {
	public static final String QUERIES = "queries/";

	private final ResourceLocation id;
	private final Node value;
	private final int frameSize, self, level;
	private boolean working, failed;

	public CustomQuery(ResourceLocation id, Node value, int frameSize, int self, int level) {
		this.id = id;
		this.value = value;
		this.frameSize = frameSize;
		this.self = self;
		this.level = level;
	}

	@Nullable
	public static Expr parse(ResourceLocation id, JsonElement json, Parser parser) {
		if (!id.getPath().matches("[a-z0-9_]+")) return parser.fail("", "formulas can't read this name, use lowercase letters, numbers and _, and no folders");
		if (Molang.isBuiltIn(id.getPath())) return parser.fail("", "q." + id.getPath() + " is built in, pick another name");
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
		for (String key : object.keySet()) {
			if (!key.equals("value")) parser.fail(key, "unknown key '" + key + "'");
		}
		if (!object.has("value")) return parser.fail("value", "missing \"value\"");
		Expr value = parser.expr(object.get("value"), "value");
		return parser.failed() ? null : value;
	}

	public ResourceLocation id() {
		return id;
	}

	public boolean flag() {
		return value instanceof BoolNode;
	}

	float work(LivingEntity entity) {
		// a function in here can play the animation that reads this
		if (working) {
			String message = "it needs its own value to work itself out";
			return fail(message, new Where(id.withPrefix(QUERIES), ""), message);
		}
		Ctx c = new Ctx(frameSize, PlatformHelper.getInstance().stepBudget());
		c.obj(self, entity);
		c.obj(level, entity.level());
		working = true;
		try {
			float worked = value instanceof BoolNode flag ? flag.eval(c) ? 1 : 0 : (float) ((NumberNode) value).eval(c);
			return Float.isFinite(worked) ? worked : 0;
		} catch (ScriptException e) {
			return fail(e.getMessage(), e.where(), e.detail());
		} finally {
			working = false;
		}
	}

	private float fail(String message, Where where, String detail) {
		if (!failed) {
			Constants.LOGGER.error("UCM query {} failed and counts as 0, this is only logged once until the next reload: {}", id, message);
			Failures.report(where, detail);
		}
		failed = true;
		return 0;
	}
}
