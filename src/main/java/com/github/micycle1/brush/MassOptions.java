package com.github.micycle1.brush;

/** Options for {@link Brush#mass(String, int, MassOptions)}. */
public final class MassOptions {

	double precision = 0.5;
	double strength = 1;
	double gradient = 0.1;
	boolean outline;
	boolean scribble;
	double follow = 0.25;
	double length;

	/** Sets how steady the hand is, from 0 to 1. */
	public MassOptions precision(double precision) {
		this.precision = Math.min(Math.max(precision, 0), 1);
		return this;
	}

	/** Sets how many times the shape is gone over, from 0 (once) to 1 (three times). */
	public MassOptions strength(double strength) {
		this.strength = Math.min(Math.max(strength, 0), 1);
		return this;
	}

	/** Sets how much sparser it gets from one side to the other, from 0 to 1. */
	public MassOptions gradient(double gradient) {
		this.gradient = Math.min(Math.max(gradient, 0), 1);
		return this;
	}

	/** Sets whether the outline of the shape is also drawn. */
	public MassOptions outline(boolean outline) {
		this.outline = outline;
		return this;
	}

	/** Fills with short scribbles, instead of with strokes from edge to edge. */
	public MassOptions scribble() {
		scribble = true;
		return this;
	}

	/** Sets how much scribbles follow the edge of the shape, from 0 to 1. */
	public MassOptions follow(double follow) {
		this.follow = Math.min(Math.max(follow, 0), 1);
		return this;
	}

	/** Sets the longest that a scribble can be. By default this depends on the size of the shape. */
	public MassOptions length(double length) {
		this.length = length;
		return this;
	}
}
