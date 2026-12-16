package com.alexander.ucm.script;

public class ScriptException extends RuntimeException {
	public ScriptException(String message, Where where) {
		super(where + ": " + message);
	}
}
