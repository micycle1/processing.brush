package com.github.micycle1.brush;

/** Everything that {@link Brush#push()} saves. */
final class State implements Cloneable {

	boolean stroke = true;
	String brush = Brushes.PENCIL_HB.key;
	int strokeColor = 0xff000000;
	double strokeWeight = 1;
	Clip clip;

	boolean fill;
	int fillColor;
	double fillOpacity = 150;
	double bleed = 0.07;
	boolean bleedInwards;
	/** The direction that fills run in; NaN if they don't run. */
	double bleedAngle = Double.NaN;
	double softness = 0.5;
	double texture = 0.8;
	double border = 0.5;
	boolean scatter = true;
	double split = 0.15;

	boolean wash;
	int washColor;
	double washOpacity = 150;

	boolean hatch;
	double hatchDistance = 5;
	double hatchAngle = Math.PI / 4;
	double hatchRandomness;
	boolean hatchContinuous;
	double hatchGradient;
	/** The brush for hatching, or null for the current one. */
	String hatchBrush;
	int hatchColor;
	double hatchWeight = 1;

	boolean mass;
	String massBrush;
	int massColor;
	MassOptions massOptions;

	/** The name of the active field, or null. */
	String field;
	double wiggle = 1;

	State copy() {
		try {
			return (State) clone();
		} catch (CloneNotSupportedException e) {
			throw new AssertionError(e);
		}
	}
}
