package com.github.micycle1.brush;

/** A region of pixels, from (x0, y0) up to (not including) (x1, y1). */
final class Rect {

	int x0, y0, x1, y1;

	Rect() {
	}

	Rect(int x0, int y0, int x1, int y1) {
		this.x0 = x0;
		this.y0 = y0;
		this.x1 = x1;
		this.y1 = y1;
	}

	int width() {
		return x1 - x0;
	}

	int height() {
		return y1 - y0;
	}

	boolean isEmpty() {
		return x1 <= x0 || y1 <= y0;
	}

	void clear() {
		x0 = y0 = x1 = y1 = 0;
	}

	/** Grows the region to include another. */
	void add(Rect r) {
		if (r.isEmpty()) {
			return;
		}
		if (isEmpty()) {
			x0 = r.x0;
			y0 = r.y0;
			x1 = r.x1;
			y1 = r.y1;
		} else {
			x0 = Math.min(x0, r.x0);
			y0 = Math.min(y0, r.y0);
			x1 = Math.max(x1, r.x1);
			y1 = Math.max(y1, r.y1);
		}
	}

	/** The pixels that the given bounds touch, within a canvas of the given size. */
	static Rect around(double minX, double minY, double maxX, double maxY, int width, int height) {
		return new Rect((int) Math.max(0, Math.floor(minX)), (int) Math.max(0, Math.floor(minY)),
				(int) Math.min(width, Math.ceil(maxX)), (int) Math.min(height, Math.ceil(maxY)));
	}

	Rect padded(int padding, int width, int height) {
		return new Rect(Math.max(0, x0 - padding), Math.max(0, y0 - padding), Math.min(width, x1 + padding),
				Math.min(height, y1 + padding));
	}
}
