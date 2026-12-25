package com.github.micycle1.brush;

import java.util.List;

import processing.core.PVector;

/** A closed loop of points. */
final class Ring {

	final double[] x, y;

	Ring(double[] x, double[] y) {
		this.x = x;
		this.y = y;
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
	 * How many times this goes around a point, counting one direction as negative. If it's odd,
	 * the point is inside by the even-odd rule.
	 */
	int winding(double px, double py) {
		int winding = 0;
		for (int i = 0, j = size() - 1; i < size(); j = i++) {
			if (y[i] > py != y[j] > py && px < (x[j] - x[i]) * (py - y[i]) / (y[j] - y[i]) + x[i]) {
				winding += y[j] > y[i] ? 1 : -1;
			}
		}
		return winding;
	}
}
