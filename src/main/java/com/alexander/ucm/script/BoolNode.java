package com.alexander.ucm.script;

@FunctionalInterface
public interface BoolNode extends Node {
	boolean eval(Ctx ctx);
}
