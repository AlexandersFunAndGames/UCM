package com.alexander.ucm.anim.molang;

import com.alexander.ucm.script.Where;
import com.alexander.ucm.script.compile.CompileException;

public final class MolangException extends CompileException {
	private final String reason;

	MolangException(Where where, String source, String reason) {
		super(where, "bad molang \"" + source + "\", " + reason);
		this.reason = reason;
	}

	public String reason() {
		return reason;
	}
}
