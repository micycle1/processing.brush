package com.github.micycle1.brush;

/** A 2D transformation: (x, y) becomes (a x + c y + e, b x + d y + f). */
record Affine(double a, double b, double c, double d, double e, double f) {

	double x(double x, double y) {
		return a * x + c * y + e;
	}

	double y(double x, double y) {
		return b * x + d * y + f;
	}

	/** Returns a transformation that does another one first, and then this. */
	Affine times(Affine first) {
		return new Affine(a * first.a + c * first.b, b * first.a + d * first.b, a * first.c + c * first.d, b * first.c + d * first.d,
				x(first.e, first.f), y(first.e, first.f));
	}

	/** Returns how this stretches shapes, without turning or moving them; null if it flattens them. */
	Affine stretch() {
		final double det = Math.abs(determinant());
		final double xx = a * a + c * c + det, yy = b * b + d * d + det, xy = a * b + c * d;
		final double size = Math.sqrt(xx + yy);
		return det > 0 && Double.isFinite(size) ? new Affine(xx / size, xy / size, xy / size, yy / size, 0, 0) : null;
	}

	double determinant() {
		return a * d - b * c;
	}

	/** Returns the inverse, or null if there is none. */
	Affine inverse() {
		final double det = determinant();
		if (det == 0 || !Double.isFinite(det)) {
			return null;
		}
		return new Affine(d / det, -b / det, -c / det, a / det, (c * f - d * e) / det, (b * e - a * f) / det);
	}

	Affine scaled(double scale) {
		return new Affine(a * scale, b * scale, c * scale, d * scale, e * scale, f * scale);
	}

	/** Whether circles stay circles. */
	boolean keepsCircles() {
		final double xx = a * a + b * b;
		final double yy = c * c + d * d;
		final double tolerance = 1e-5 * Math.max(xx, yy);
		return Math.abs(xx - yy) <= tolerance && Math.abs(a * c + b * d) <= tolerance;
	}

	/** The most that any length is scaled by. */
	double maxScale() {
		final double xx = a * a + b * b;
		final double yy = c * c + d * d;
		return Math.sqrt((xx + yy + Math.hypot(xx - yy, 2 * (a * c + b * d))) / 2);
	}

	/** The scale of areas, as a length. */
	double meanScale() {
		return Math.sqrt(Math.abs(determinant()));
	}
}
