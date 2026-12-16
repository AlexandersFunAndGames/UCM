package com.alexander.ucm.script;

import com.alexander.ucm.Constants;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.function.UnaryOperator;

public record NodeSpec(ResourceLocation type, Map<String, Expr> args, @Nullable String id, @Nullable JsonObject meta, Where where) implements Expr {
	public NodeSpec withId(@Nullable String id) {
		return new NodeSpec(type, args, id, meta, where);
	}

	@Override
	public JsonElement encode() {
		JsonObject object = new JsonObject();
		object.addProperty("type", type.getNamespace().equals(Constants.MOD_ID) ? type.getPath() : type.toString());
		if (id != null) object.addProperty("id", id);
		args.forEach((name, value) -> object.add(name, value.encode()));
		if (meta != null) object.add("meta", meta);
		return object;
	}

	@Override
	public Expr map(UnaryOperator<Expr> f) {
		Map<String, Expr> mapped = Expr.mapAll(args, f);
		return f.apply(mapped == args ? this : new NodeSpec(type, mapped, id, meta, where));
	}
}
