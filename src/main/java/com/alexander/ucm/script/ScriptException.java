package com.alexander.ucm.script;

public class ScriptException extends RuntimeException {
	private final Where where;
	private final String detail;

	public ScriptException(String message, Where where) {
		// no stack trace, a broken script can throw every tick for every mob
		super(where + ": " + message, null, false, false);
		this.where = where;
		this.detail = message;
	}

	public Where where() {
		return where;
	}

	public String detail() {
		return detail;
	}
}
