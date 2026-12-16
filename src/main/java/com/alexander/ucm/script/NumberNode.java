package com.alexander.ucm.script;

@FunctionalInterface
public interface NumberNode extends Node {
	double eval(Ctx ctx);
}
