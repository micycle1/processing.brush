package com.github.micycle1.brush;

/** A field of directions that bends strokes. See {@link Brush#addField(String, FlowField)}. */
@FunctionalInterface
public interface FlowField {

	/**
	 * Returns how far a stroke is turned at a point.
	 *
	 * @param x    position on the canvas. This, and y, can be outside of the canvas.
	 * @param y    position on the canvas
	 * @param time the time given to {@link Brush#refreshField(float)}, or 0
	 * @return angle in radians, clockwise
	 */
	float angle(float x, float y, float time);
}
