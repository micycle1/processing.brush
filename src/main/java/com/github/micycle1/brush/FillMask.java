package com.github.micycle1.brush;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Draws the layers of polygons that fills are made of into a mask.
 * <p>
 * Paint is stored as the sum of -ln(1 - opacity) of the layers, which is how translucent
 * layers build up whatever their order.
 */
final class FillMask {

	/** Finite, for opaque layers. */
	private static final double MAX_OPACITY = 0.9999;
	/** Below this is only rounding error. */
	private static final double LEAST_PAINT = 1e-5;

	final int width, height;
	final float[] paint;
	/** The paint of only those layers that define the shape's edge; null until there are any. */
	float[] outline;
	/** The pixels that may have paint. */
	final Rect dirty = new Rect();

	private final List<Layer> queue = new ArrayList<>();

	/** A polygon in pixels, with the directions of its edges made consistent. */
	private static final class Layer {
		double[] x0, y0, x1, y1;
		/** For each edge, 0 if it's part of the polygon, or 1 if it's part of a hole. */
		byte[] hole;
		double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
		double weight;
		int samples;
		boolean outline;
	}

	FillMask(int width, int height) {
		this.width = width;
		this.height = height;
		paint = new float[width * height];
	}

	/** The amount of paint in a layer of the given opacity. */
	static double paint(double opacity) {
		return -Math.log1p(-Math.min(opacity, MAX_OPACITY));
	}

	/**
	 * Queues a layer.
	 *
	 * @param polygon   its first ring is filled (where it winds a non-zero number of times),
	 *                  except for inside the others
	 * @param transform to pixels
	 * @param samples   rows sampled within each pixel, to smooth the edges
	 * @param outline   whether the layer defines the edge of the shape
	 */
	void add(List<Ring> polygon, Affine transform, double opacity, int samples, boolean outline) {
		if (!(opacity > 0) || polygon.get(0).size() < 3) {
			return;
		}
		int edges = 0;
		for (Ring ring : polygon) {
			edges += ring.size();
		}
		final Layer layer = new Layer();
		layer.x0 = new double[edges];
		layer.y0 = new double[edges];
		layer.x1 = new double[edges];
		layer.y1 = new double[edges];
		layer.hole = new byte[edges];
		int e = 0;
		for (int r = 0; r < polygon.size(); r++) {
			final Ring ring = polygon.get(r);
			// Holes all go around the same way, so that they add up where they overlap
			final boolean backwards = r > 0 && ring.area() < 0;
			for (int i = 0; i < ring.size(); i++, e++) {
				final int next = i + 1 < ring.size() ? i + 1 : 0;
				final int from = backwards ? next : i, to = backwards ? i : next;
				layer.x0[e] = transform.x(ring.x[from], ring.y[from]);
				layer.y0[e] = transform.y(ring.x[from], ring.y[from]);
				layer.x1[e] = transform.x(ring.x[to], ring.y[to]);
				layer.y1[e] = transform.y(ring.x[to], ring.y[to]);
				layer.hole[e] = (byte) (r > 0 ? 1 : 0);
				layer.minX = Math.min(layer.minX, layer.x0[e]);
				layer.maxX = Math.max(layer.maxX, layer.x0[e]);
				layer.minY = Math.min(layer.minY, layer.y0[e]);
				layer.maxY = Math.max(layer.maxY, layer.y0[e]);
			}
		}
		if (!Double.isFinite(layer.maxX - layer.minX) || !Double.isFinite(layer.maxY - layer.minY)) {
			throw new IllegalArgumentException("The coordinates of a shape must be finite.");
		}
		layer.weight = paint(opacity);
		layer.samples = samples;
		layer.outline = outline;
		queue.add(layer);
	}

	void clear() {
		queue.clear();
		for (int y = dirty.y0; y < dirty.y1; y++) {
			Arrays.fill(paint, y * width + dirty.x0, y * width + dirty.x1, 0);
			if (outline != null) {
				Arrays.fill(outline, y * width + dirty.x0, y * width + dirty.x1, 0);
			}
		}
		dirty.clear();
	}

	/** Draws the queued layers into the mask. */
	void draw() {
		final Rect region = new Rect();
		for (Layer layer : queue) {
			region.add(Rect.around(layer.minX, layer.minY, layer.maxX, layer.maxY, width, height));
			if (layer.outline && outline == null) {
				outline = new float[paint.length];
			}
		}
		if (!region.isEmpty()) {
			Parallel.rows(region, (y0, y1) -> new Rasteriser(region, y0, y1).draw());
			dirty.add(region);
		}
		queue.clear();
	}

	/** Draws layers into a band of rows. */
	private final class Rasteriser {

		private final Rect region;
		private final int y0, y1;
		/** For each row, how much more paint there is at each pixel than at the one before. */
		private final double[] steps;
		private double[] outlineSteps;
		/** Where edges cross each sampled row: the position, whether it's a hole, and the direction. */
		private long[] crossings = new long[256];
		private int[] rowStarts = new int[0];

		Rasteriser(Rect region, int y0, int y1) {
			this.region = region;
			this.y0 = y0;
			this.y1 = y1;
			steps = new double[(y1 - y0) * (region.width() + 2)];
		}

		void draw() {
			for (Layer layer : queue) {
				if (layer.maxY > y0 && layer.minY < y1 && layer.maxX > region.x0 && layer.minX < region.x1) {
					if (layer.outline && outlineSteps == null) {
						outlineSteps = new double[steps.length];
					}
					draw(layer);
				}
			}
			addUp(steps, paint);
			if (outlineSteps != null) {
				addUp(outlineSteps, outline);
			}
		}

		private void addUp(double[] steps, float[] mask) {
			for (int y = y0; y < y1; y++) {
				int step = (y - y0) * (region.width() + 2);
				double sum = 0;
				for (int i = y * width + region.x0, end = y * width + region.x1; i < end; i++) {
					sum += steps[step++];
					if (sum > LEAST_PAINT) {
						mask[i] += (float) sum;
					}
				}
			}
		}

		private void draw(Layer layer) {
			// Find the crossings of each sampled row, in two passes: to count, then to store them
			final int samples = layer.samples;
			final int rows = (y1 - y0) * samples;
			if (rowStarts.length < rows + 2) {
				rowStarts = new int[rows + 2];
			}
			final int[] starts = rowStarts;
			Arrays.fill(starts, 0, rows + 2, 0);
			for (int pass = 0; pass < 2; pass++) {
				for (int e = 0; e < layer.x0.length; e++) {
					final double ay = (layer.y0[e] - y0) * samples - 0.5;
					final double by = (layer.y1[e] - y0) * samples - 0.5;
					if (ay == by) {
						continue;
					}
					// Rows r where min(ay, by) <= r < max(ay, by)
					final int first = (int) Math.max(0, Math.ceil(Math.min(ay, by)));
					final int end = (int) Math.min(rows, Math.ceil(Math.max(ay, by)));
					if (pass == 0) {
						for (int r = first; r < end; r++) {
							starts[r + 2]++;
						}
					} else {
						final double slope = (layer.x1[e] - layer.x0[e]) / (by - ay);
						final int code = layer.hole[e] << 1 | (ay < by ? 1 : 0);
						for (int r = first; r < end; r++) {
							final double x = Math.min(Math.max(layer.x0[e] + (r - ay) * slope, region.x0), region.x1) - region.x0;
							// As a whole number, so that sorting is quick
							crossings[starts[r + 1]++] = (long) (x * 4096 + 0.5) << 2 | code;
						}
					}
				}
				if (pass == 0) {
					for (int r = 2; r < rows + 2; r++) {
						starts[r] += starts[r - 1];
					}
					if (crossings.length < starts[rows + 1]) {
						crossings = new long[2 * starts[rows + 1]];
					}
				}
			}

			final double weight = layer.weight / samples;
			for (int r = 0; r < rows; r++) {
				final int from = starts[r];
				final int to = starts[r + 1];
				if (to - from < 2) {
					continue;
				}
				Arrays.sort(crossings, from, to);
				final int row = r / samples * (region.width() + 2);
				int winding = 0, holeWinding = 0;
				double entered = 0;
				boolean wasInside = false;
				for (int i = from; i < to; i++) {
					final int direction = (crossings[i] & 1) == 1 ? 1 : -1;
					if ((crossings[i] & 2) == 0) {
						winding += direction;
					} else {
						holeWinding += direction;
					}
					final boolean inside = winding != 0 && holeWinding == 0;
					if (inside != wasInside) {
						final double x = (crossings[i] >> 2) / 4096d;
						if (inside) {
							entered = x;
						} else if (x > entered) {
							step(steps, row, entered, weight);
							step(steps, row, x, -weight);
							if (layer.outline) {
								step(outlineSteps, row, entered, weight);
								step(outlineSteps, row, x, -weight);
							}
						}
						wasInside = inside;
					}
				}
			}
		}

		/** Changes the paint to the right of a position by a weight, with part of it in the pixel that it's within. */
		private void step(double[] steps, int row, double x, double weight) {
			final int pixel = (int) x;
			final double part = x - pixel;
			steps[row + pixel] += weight * (1 - part);
			steps[row + pixel + 1] += weight * part;
		}
	}
}
