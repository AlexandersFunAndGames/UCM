package com.alexander.ucm.script.compile;

import com.alexander.ucm.script.Expr;
import com.alexander.ucm.script.NodeSpec;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class Overrides {
	private static final Set<String> KEYS = Set.of("target", "priority", "replace");

	public static void apply(Map<ResourceLocation, JsonElement> files, Map<ResourceLocation, Map<String, Expr>> targets,
		Set<ResourceLocation> broken, List<LoadError> errors) {
		List<Patch> patches = new ArrayList<>();
		files.forEach((file, json) -> {
			Patch patch = parse(file, json, errors);
			if (patch != null) patches.add(patch);
		});
		patches.sort(Comparator.comparingInt(Patch::priority).thenComparing(Patch::file));
		for (Patch patch : patches) {
			if (broken.contains(patch.target())) continue;
			Map<String, Expr> roots = targets.get(patch.target());
			if (roots == null || !replace(roots, patch)) {
				errors.add(new LoadError(patch.file(), "target", "nothing with id '" + patch.node() + "' in " + patch.target()));
			}
		}
	}

	@Nullable
	private static Patch parse(ResourceLocation file, JsonElement json, List<LoadError> errors) {
		Parser parser = new Parser(file, errors);
		if (!(json instanceof JsonObject object)) return parser.fail("", "expected an object");
		for (String key : object.keySet()) {
			if (!KEYS.contains(key)) parser.fail(key, "unknown key '" + key + "'");
		}
		String target = object.get("target") instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
		int hash = target.indexOf('#');
		ResourceLocation targetFile = hash < 0 ? null : Parser.id(target.substring(0, hash));
		if (targetFile == null || hash == target.length() - 1) return parser.fail("target", "expected a target like \"namespace:events/file#node_id\"");
		int priority = 0;
		if (object.get("priority") instanceof JsonPrimitive p && p.isNumber()) priority = p.getAsInt();
		else if (object.has("priority")) parser.fail("priority", "expected a number");
		if (!object.has("replace")) return parser.fail("", "missing \"replace\"");
		Expr replace = parser.expr(object.get("replace"), "replace");
		return parser.failed() ? null : new Patch(file, targetFile, target.substring(hash + 1), priority, replace);
	}

	private static boolean replace(Map<String, Expr> roots, Patch patch) {
		for (Map.Entry<String, Expr> entry : roots.entrySet()) {
			Expr root = entry.getValue();
			Expr replaced = root.map(e -> e instanceof NodeSpec n && patch.node().equals(n.id()) ? wrap(patch, n) : e);
			if (replaced != root) {
				entry.setValue(replaced);
				return true;
			}
		}
		return false;
	}

	private static Expr wrap(Patch patch, NodeSpec original) {
		NodeSpec inner = original.withId(null);
		Expr replaced = patch.replace().map(e -> e instanceof Expr.Var v && v.name().equals("original") ? inner : e);
		return replaced instanceof NodeSpec n ? n.withId(original.id()) : replaced;
	}

	private record Patch(ResourceLocation file, ResourceLocation target, String node, int priority, Expr replace) {
	}

	private Overrides() {
	}
}
