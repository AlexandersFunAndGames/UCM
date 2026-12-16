package com.alexander.ucm.script.compile;

import com.alexander.ucm.script.Where;

public class CompileException extends RuntimeException {
	private final Where where;

	public CompileException(Where where, String message) {
		super(message);
		this.where = where;
	}

	public Where where() {
		return where;
	}
}
