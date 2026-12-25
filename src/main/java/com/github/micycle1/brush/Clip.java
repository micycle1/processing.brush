package com.github.micycle1.brush;

/**
 * A rectangle that strokes are confined to, in the coordinates of when it was set.
 *
 * @param inverse from canvas pixels to those coordinates; null if nothing is inside
 */
record Clip(double x0, double y0, double x1, double y1, Affine inverse) {

	static Clip of(double x1, double y1, double x2, double y2, Affine transform) {
		return new Clip(Math.min(x1, x2), Math.min(y1, y2), Math.max(x1, x2), Math.max(y1, y2), transform.inverse());
	}

	/** Whether the centre of a pixel is inside. */
	boolean contains(int pixelX, int pixelY) {
		if (inverse == null) {
			return false;
		}
		final double x = inverse.x(pixelX + 0.5, pixelY + 0.5);
		final double y = inverse.y(pixelX + 0.5, pixelY + 0.5);
		return x >= x0 && x <= x1 && y >= y0 && y <= y1;
	}
}
