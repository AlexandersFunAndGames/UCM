package com.alexander.ucm.script;

public final class Frame {
	final double[] num;
	final Object[] obj;

	public Frame(int size) {
		num = new double[size];
		obj = new Object[size];
	}

	public double num(int slot) {
		return num[slot];
	}

	public void num(int slot, double value) {
		num[slot] = value;
	}

	public Object obj(int slot) {
		return obj[slot];
	}

	public void obj(int slot, Object value) {
		obj[slot] = value;
	}
}
