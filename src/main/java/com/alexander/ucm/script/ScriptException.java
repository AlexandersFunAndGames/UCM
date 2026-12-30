package com.alexander.ucm.script;

public class ScriptException extends RuntimeException {
	private final Where where;
	private final String detail;

	public ScriptException(String message, Where where) {
		super(where + ": " + message);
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
