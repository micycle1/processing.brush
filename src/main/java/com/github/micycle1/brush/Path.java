package com.github.micycle1.brush;

/**
 * A line or an arc, that is part of a stroke.
 *
 * @param x             where it starts
 * @param heading       the direction it starts in
 * @param turn          how much the direction changes for each unit of length; 0 for a line
 * @param start         its distance from the start of the stroke
 * @param pressure      the pressure where it starts
 * @param pressureSlope how much the pressure changes for each unit of length
 */
record Path(double x, double y, double heading, double turn, double start, double length, double pressure, double pressureSlope) {

	double xAt(double distance) {
		return x + chord(distance) * Math.cos(heading + turn * distance / 2);
	}

	double yAt(double distance) {
		return y + chord(distance) * Math.sin(heading + turn * distance / 2);
	}

	double pressureAt(double distance) {
		return pressure + pressureSlope * distance;
	}

	/** The straight distance to a point that is this far along. */
	private double chord(double distance) {
		final double half = turn * distance / 2;
		return distance * (Math.abs(half) < 1e-3 ? 1 - half * half / 6 : Math.sin(half) / half);
	}
}
