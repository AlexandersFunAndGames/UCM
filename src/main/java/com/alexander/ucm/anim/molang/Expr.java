package com.alexander.ucm.anim.molang;

@FunctionalInterface
interface Expr {
	float eval(MolangContext context);
}
