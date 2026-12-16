package com.alexander.ucm.script;

@FunctionalInterface
public interface ActionNode extends Node {
	void run(Ctx ctx);
}
