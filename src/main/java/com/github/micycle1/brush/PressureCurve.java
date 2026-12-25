package com.github.micycle1.brush;

/** How hard a brush is pressed along a stroke. */
@FunctionalInterface
public interface PressureCurve {

	/**
	 * Returns the pressure at a point along the stroke.
	 *
	 * @param t how far along the stroke, from 0 (its start) to 1 (its end)
	 * @return the pressure, from 0 to 1
	 */
	float at(float t);
}
