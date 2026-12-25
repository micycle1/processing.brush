package com.github.micycle1.brush;

import java.util.List;

import processing.core.PVector;

/** A closed loop of points. */
final class Ring {

	final double[] x, y;
	private double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;

	Ring(double[] x, double[] y) {
		this.x = x;
		this.y = y;
		for (int i = 0; i < x.length; i++) {
			minX = Math.min(minX, x[i]);
			maxX = Math.max(maxX, x[i]);
			minY = Math.min(minY, y[i]);
			maxY = Math.max(maxY, y[i]);
		}
	}

	static Ring of(float[][] points) {
		final double[] x = new double[points.length], y = new double[points.length];
		for (int i = 0; i < points.length; i++) {
			x[i] = points[i][0];
			y[i] = points[i][1];
		}
		return new Ring(x, y);
	}

	static Ring of(List<PVector> points) {
		final double[] x = new double[points.size()], y = new double[points.size()];
		for (int i = 0; i < x.length; i++) {
			x[i] = points.get(i).x;
			y[i] = points.get(i).y;
		}
		return new Ring(x, y);
	}

	int size() {
		return x.length;
	}

	Ring transformed(Affine transform) {
		final double[] tx = new double[size()], ty = new double[size()];
		for (int i = 0; i < size(); i++) {
			tx[i] = transform.x(x[i], y[i]);
			ty[i] = transform.y(x[i], y[i]);
		}
		return new Ring(tx, ty);
	}

	/** The area, which is negative if it goes around the other way. */
	double area() {
		double area = 0;
		for (int i = 0, j = size() - 1; i < size(); j = i++) {
			area += x[j] * y[i] - x[i] * y[j];
		}
		return area / 2;
	}

	/**
	 * Whether a point is inside of some rings, that go around it this many times in total.
	 *
	 * @param overlaps whether it is where they overlap (the non-zero rule), rather than that
	 *                 being a hole (the even-odd rule)
	 */
	static boolean inside(int winding, boolean overlaps) {
		return overlaps ? winding != 0 : (winding & 1) != 0;
	}

	/** How many times this goes around a point, counting one direction as negative. */
	int winding(double px, double py) {
		if (px < minX || px > maxX || py < minY || py > maxY) {
			return 0;
		}
		int winding = 0;
		for (int i = 0, j = size() - 1; i < size(); j = i++) {
			if (y[i] > py != y[j] > py && px < (x[j] - x[i]) * (py - y[i]) / (y[j] - y[i]) + x[i]) {
				winding += y[j] > y[i] ? 1 : -1;
			}
		}
		return winding;
	}
}
