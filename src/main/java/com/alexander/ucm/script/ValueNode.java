package com.alexander.ucm.script;

@FunctionalInterface
public interface ValueNode<T> extends Node {
	T eval(Ctx ctx);
}
