package com.alexander.ucm.anim.molang;

import com.alexander.ucm.script.Where;

import java.util.Collections;
import java.util.List;
import java.util.Set;

public final class Molang {
	private final MolangNode[] statements;
	private final boolean[] returns;
	private final int variables;
	private final int globals;
	private final Set<String> queries;

	Molang(MolangNode[] statements, boolean[] returns, int variables, int globals, Set<String> queries) {
		this.statements = statements;
		this.returns = returns;
		this.variables = variables;
		this.globals = globals;
		this.queries = Collections.unmodifiableSet(queries);
	}

	public static Molang compile(String source, Where where) {
		return new MolangParser(source, where).program();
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

	public List<MolangNode> statements() {
		return List.of(statements);
	}

	// without the q.
	public Set<String> queries() {
		return queries;
	}

	public String text() {
		StringBuilder text = new StringBuilder();
		for (int i = 0; i < statements.length; i++) {
			if (i > 0) text.append("; ");
			if (returns[i] && statements.length > 1) text.append("return ");
			text.append(statements[i].text());
		}
		// a lone statement only returns 0 if it ends in ;
		if (statements.length == 1 && !returns[0]) text.append(';');
		return text.toString();
	}
}
