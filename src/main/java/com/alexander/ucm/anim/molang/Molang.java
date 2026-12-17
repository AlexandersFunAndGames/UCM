package com.alexander.ucm.anim.molang;

import com.alexander.ucm.script.Where;

public final class Molang {
	private final Expr[] statements;
	private final boolean[] returns;
	private final int variables;
	private final int globals;

	Molang(Expr[] statements, boolean[] returns, int variables, int globals) {
		this.statements = statements;
		this.returns = returns;
		this.variables = variables;
		this.globals = globals;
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
}
