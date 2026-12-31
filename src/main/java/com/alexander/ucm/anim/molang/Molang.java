package com.alexander.ucm.anim.molang;

import com.alexander.ucm.script.Where;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

public final class Molang {
	private final MolangNode[] statements;
	private final boolean[] returns;
	private final int variables;
	private final int globals;
	private final Set<String> queries;
	private final Set<String> reads;
	private final List<Custom> custom;
	private final String source;
	private final Where where;

	record Custom(ResourceLocation id, String name, int at) {
	}

	Molang(MolangNode[] statements, boolean[] returns, int variables, int globals, Set<String> queries, Set<String> reads, List<Custom> custom, String source, Where where) {
		this.statements = statements;
		this.returns = returns;
		this.variables = variables;
		this.globals = globals;
		this.queries = Collections.unmodifiableSet(queries);
		this.reads = reads;
		this.custom = custom;
		this.source = source;
		this.where = where;
	}

	public static Molang compile(String source, Where where) {
		return new MolangParser(source, where).program();
	}

	public static boolean isBuiltIn(String query) {
		return Queries.get(query) != null;
	}

	@Nullable
	static ResourceLocation queryId(String query, String namespace) {
		int dot = query.lastIndexOf('.');
		return ResourceLocation.tryBuild(dot < 0 ? namespace : query.substring(0, dot), query.substring(dot + 1));
	}

	public static boolean isQuery(String query, String namespace, Predicate<ResourceLocation> test) {
		ResourceLocation id = queryId(query, namespace);
		return id != null && test.test(id);
	}

	// null when a formula in that namespace has no way to write it
	@Nullable
	public static String queryName(ResourceLocation id, String namespace) {
		if (id.getNamespace().equals(namespace)) return id.getPath();
		return id.getNamespace().contains("-") ? null : id.getNamespace() + "." + id.getPath();
	}

	public void check(Set<ResourceLocation> known, boolean replaces) {
		for (Custom query : custom) {
			if (!known.contains(query.id)) throw new MolangException(where, source, "unknown query '" + query.name + "' at character " + (query.at + 1));
			if (replaces) throw new MolangException(where, source,
				query.name + " only works in animations started by Play Animation or an attack, not in ones that replace another");
		}
	}

	// particle and effect formulas have no entity, only the values they're handed
	@Nullable
	public String refusal(Predicate<String> readable, String noQueries, String hint) {
		if (!queries.isEmpty()) return "can't read q." + queries.iterator().next() + ", " + noQueries;
		for (String name : reads) {
			if (!readable.test(name)) return "there is no v." + name + " here, add it under values or use " + hint;
		}
		return null;
	}

	public float eval(MolangContext context) {
		if (variables > 0) context.clearVariables(variables);
		if (globals > 0) context.bindGlobals(globals);
		for (int i = 0; i < statements.length; i++) {
			float value = statements[i].eval(context);
			if (returns[i]) return Float.isFinite(value) ? value : 0;
		}
		return 0;
	}

	public Timing timing() {
		MolangContext context = new MolangContext();
		if (variables > 0) context.clearVariables(variables);
		if (globals > 0) context.bindGlobals(globals);
		return Timing.of(this, context);
	}

	public List<MolangNode> statements() {
		return List.of(statements);
	}

	// without the q.
	public Set<String> queries() {
		return queries;
	}

	// v. names it takes from outside
	public Set<String> reads() {
		return reads;
	}

	public Stream<ResourceLocation> customQueries() {
		return custom.stream().map(Custom::id);
	}

	public boolean returns(int statement) {
		return returns[statement];
	}

	public String text() {
		return text(statements(), returns);
	}

	static String text(List<MolangNode> statements, boolean[] returns) {
		StringBuilder text = new StringBuilder();
		for (int i = 0; i < returns.length; i++) {
			if (i > 0) text.append("; ");
			if (returns[i] && returns.length > 1) text.append("return ");
			text.append(statements.get(i).text());
		}
		// a lone statement only returns 0 if it ends in ;
		if (returns.length == 1 && !returns[0]) text.append(';');
		return text.toString();
	}
}
