package com.github.micycle1.brush;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Draws strokes into a mask: how much ink there is at each pixel of the canvas, before it
 * is mixed with what is there.
 * <p>
 * A stroke is queued as pieces of path, each a straight line or an arc. The brush's marks
 * are found by stepping along these. Their randomness is a hash of the stroke's seed and
 * the step, so marks can be made on many threads and always be the same.
 */
final class StrokeMask {

	/** Steps made by one task. */
	private static final int CHUNK = 4096;
	/** Marks (roughly) that are held in memory at once. */
	private static final int WINDOW = 1 << 20;

	/** What is the same for all of the strokes that are drawn together. */
	record Setup(BrushParams.Type type, int rotation, Tip tip, double nibAngle, double nibThickness, Affine transform, Clip clip,
			double density, int paperSeed) {
	}

	/** One stroke. */
	record Stroke(int seed, double alpha, double weight, double brushWeight, double scatter, double sharpness, double grain,
			Pressure.Along pressure) {
	}

	/**
	 * Part of a stroke.
	 *
	 * @param path     the line or arc
	 * @param first    the first of the stroke's steps to be on this piece
	 * @param count    number of steps
	 * @param stepSize distance between steps. If it is 0, the brush rests in one place while
	 *                 its pressure goes from capFrom to capTo.
	 * @param hash     differs for every step in the stroke, along with the next (count - 1)
	 */
	record Piece(Stroke stroke, Path path, int first, int count, double stepSize, int hash, double alphaScale, double capFrom,
			double capTo) {

		/** The pressure at a step, counted from the first on this piece. */
		double pressure(int step) {
			if (stepSize == 0) {
				return capFrom + (capTo - capFrom) * step / count;
			}
			return stroke.pressure.at((first + step) * stepSize) * path.pressureAt(first * stepSize - path.start() + step * stepSize);
		}

		/** The number of dots that a spray makes in a step. */
		int dots(double pressure) {
			return pressure > 0 ? (int) Math.min(Math.ceil(stroke.grain / pressure), 100_000) : 0;
		}
	}

	final int width, height;
	/** Ink at each pixel. Being only as precise as a byte limits how dark many faint marks can get, so markers are even. */
	final byte[] coverage;
	/** Extra ink, that a marker leaves where it rests and in pits in the paper; null if there is none. */
	float[] extra;
	/** The pixels that may have ink. */
	final Rect dirty = new Rect();

	/** All marker ink at a pixel, that of a resting marker, and the direction it was last moving in. */
	private float[] soaked, rested, travel;

	private final List<Piece> queue = new ArrayList<>();
	private double queuedMarks;
	private Setup setup;

	StrokeMask(int width, int height) {
		this.width = width;
		this.height = height;
		coverage = new byte[width * height];
	}

	void add(Setup setup, Piece piece) {
		if (!setup.equals(this.setup)) {
			draw();
			this.setup = setup;
		}
		int count;
		for (int step = 0; step < piece.count; step += count) {
			double marks;
			if (setup.type == BrushParams.Type.SPRAY) {
				marks = 0;
				for (count = 0; step + count < piece.count && marks < CHUNK; count++) {
					marks += piece.dots(piece.pressure(step + count));
				}
			} else {
				count = Math.min(CHUNK, piece.count - step);
				marks = count;
			}
			queue.add(count == piece.count ? piece
					: new Piece(piece.stroke, piece.path, piece.first + step, count, piece.stepSize, piece.hash + step, piece.alphaScale,
							piece.capFrom, piece.capTo));
			queuedMarks += marks;
			if (queuedMarks > WINDOW) {
				draw();
			}
		}
	}

	void clear() {
		queue.clear();
		queuedMarks = 0;
		for (int y = dirty.y0; y < dirty.y1; y++) {
			Arrays.fill(coverage, y * width + dirty.x0, y * width + dirty.x1, (byte) 0);
			if (extra != null) {
				Arrays.fill(extra, y * width + dirty.x0, y * width + dirty.x1, 0);
			}
		}
		dirty.clear();
	}

	/** Draws the queued strokes into the mask. */
	void draw() {
		if (queue.isEmpty()) {
			return;
		}
		final boolean marker = setup.type == BrushParams.Type.MARKER;
		if (marker && extra == null) {
			extra = new float[coverage.length];
			soaked = new float[coverage.length];
			rested = new float[coverage.length];
			travel = new float[coverage.length];
		}

		// Group small pieces, so that tasks are of a similar size
		final int[] ends = new int[queue.size()];
		int tasks = 0;
		for (int i = 0, steps = 0; i < ends.length; i++) {
			steps += queue.get(i).count;
			if (steps >= CHUNK / 2 || setup.type == BrushParams.Type.SPRAY || i == ends.length - 1) {
				ends[tasks++] = i + 1;
				steps = 0;
			}
		}
		final Marks[] made = new Marks[tasks];
		final boolean many = queuedMarks > 1500;
		Parallel.run(tasks, many, task -> {
			made[task] = new Marks((height + Parallel.BAND - 1) / Parallel.BAND);
			final Stepper stepper = new Stepper(made[task]);
			for (int i = task == 0 ? 0 : ends[task - 1]; i < ends[task]; i++) {
				stepper.make(queue.get(i));
			}
		});
		queue.clear();
		queuedMarks = 0;

		final Rect touched = new Rect();
		for (Marks m : made) {
			touched.add(m.bounds);
		}
		if (touched.isEmpty()) {
			return;
		}
		final int firstBand = touched.y0 / Parallel.BAND;
		final int bands = (touched.y1 - 1) / Parallel.BAND - firstBand + 1;
		Parallel.run(bands, many || (long) touched.width() * touched.height() > 20000, i -> {
			final int band = firstBand + i;
			final Stamper stamper = new Stamper(band * Parallel.BAND, Math.min(height, (band + 1) * Parallel.BAND));
			for (Marks m : made) {
				stamper.stamp(m, band);
			}
		});
		if (marker) {
			soakPaper(touched);
		}
		dirty.add(touched);
	}

	// ---------------------------------------------------------------------------------------
	// Making marks
	// ---------------------------------------------------------------------------------------

	/** Dots or stamps, sorted into the bands of rows they touch. */
	private final class Marks {

		float[] x = new float[1024], y = new float[1024], size = new float[1024], alpha = new float[1024], angle = new float[1024];
		int count;
		final int[][] bands;
		final int[] bandCounts;
		final Rect bounds = new Rect(Integer.MAX_VALUE, Integer.MAX_VALUE, 0, 0);

		Marks(int bandCount) {
			bands = new int[bandCount][];
			bandCounts = new int[bandCount];
		}

		/**
		 * @param reach how far it may be from its centre to its edge
		 * @param angle that of a stamp, or the direction of travel for a marker
		 */
		void add(double cx, double cy, double size, double reach, double alpha, double angle) {
			if (!(cx + reach > 0 && cy + reach > 0 && cx - reach < width && cy - reach < height)) {
				return;
			}
			if (count == x.length) {
				final int larger = 2 * count;
				x = Arrays.copyOf(x, larger);
				y = Arrays.copyOf(y, larger);
				this.size = Arrays.copyOf(this.size, larger);
				this.alpha = Arrays.copyOf(this.alpha, larger);
				this.angle = Arrays.copyOf(this.angle, larger);
			}
			x[count] = (float) cx;
			y[count] = (float) cy;
			this.size[count] = (float) size;
			this.alpha[count] = (float) alpha;
			this.angle[count] = (float) angle;
			final int y0 = (int) Math.max(0, cy - reach - 1);
			final int y1 = (int) Math.min(height - 1, cy + reach + 1);
			bounds.x0 = Math.min(bounds.x0, (int) Math.max(0, cx - reach - 1));
			bounds.x1 = Math.max(bounds.x1, (int) Math.min(width, cx + reach + 2));
			bounds.y0 = Math.min(bounds.y0, y0);
			bounds.y1 = Math.max(bounds.y1, y1 + 1);
			for (int band = y0 / Parallel.BAND; band <= y1 / Parallel.BAND; band++) {
				int[] marks = bands[band];
				if (marks == null) {
					marks = bands[band] = new int[256];
				} else if (bandCounts[band] == marks.length) {
					marks = bands[band] = Arrays.copyOf(marks, 2 * marks.length);
				}
				marks[bandCounts[band]++] = count;
			}
			count++;
		}
	}

	/** Steps along pieces of path, making marks. */
	private final class Stepper {

		private final Marks marks;
		private final Affine m = setup.transform;
		private final double scale = m.maxScale();
		private final Affine stretch = m.stretch();
		private final double nibX = Math.cos(setup.nibAngle), nibY = Math.sin(setup.nibAngle);
		private int random;

		Stepper(Marks marks) {
			this.marks = marks;
		}

		private float random() {
			random = Noise.hash(random);
			return Noise.unit(random);
		}

		/** From -1 to 1. */
		private float spread() {
			return random() * 2 - 1;
		}

		private double gaussian() {
			final double u = 1 - random();
			return Math.sqrt(-2 * Math.log(u)) * Math.cos(2 * Math.PI * random());
		}

		void make(Piece piece) {
			if (scale == 0 || !Double.isFinite(scale)) {
				return;
			}
			final Stroke stroke = piece.stroke;
			final Path path = piece.path;
			final double sw = stroke.weight;
			final double start = piece.first * piece.stepSize - path.start();
			final boolean resting = piece.stepSize == 0;
			final double straightX = Math.cos(path.heading()), straightY = Math.sin(path.heading());

			for (int j = 0; j < piece.count; j++) {
				final double along = start + j * piece.stepSize;
				final double pressure = piece.pressure(j);
				if (!(pressure > 0)) {
					continue;
				}
				double x, y, dx = straightX, dy = straightY;
				double heading = path.heading();
				if (path.turn() == 0) {
					x = path.x() + along * dx;
					y = path.y() + along * dy;
				} else {
					x = path.xAt(along);
					y = path.yAt(along);
					heading += path.turn() * along;
					dx = Math.cos(heading);
					dy = Math.sin(heading);
				}
				random = Noise.hash(stroke.seed ^ Noise.hash(piece.hash + j));
				double alpha = stroke.alpha * piece.alphaScale;

				switch (setup.type) {
					case PENCIL -> {
						// Specks scattered to either side, some missing where the paper's grain is low
						if (random() >= stroke.grain * pressure) {
							continue;
						}
						final double scatter = sw * stroke.scatter * (stroke.sharpness + (1 - stroke.sharpness) * gaussian() / pressure);
						final double across = scatter * spread();
						final double lengthwise = 0.3 * scatter * spread();
						final double diameter = pressure * pressure * stroke.brushWeight * (0.85 + 0.3 * random()) * sw;
						alpha *= Math.max(0.9, pressure) * (0.75 + 0.35 * random());
						dot(x + lengthwise * dx - across * dy, y + lengthwise * dy + across * dx, diameter, alpha, false, 0);
					}
					case SPRAY -> {
						// A cloud of dots
						final double cloud = sw * stroke.scatter * pressure + sw * gaussian() * stroke.scatter / 3;
						final double diameter = stroke.brushWeight * (0.9 + 0.2 * random());
						final int step = random;
						final int dots = piece.dots(pressure);
						for (int dot = 0; dot < dots; dot++) {
							random = Noise.hash(step ^ dot * 0x9e3779b9 + 1);
							final double r = (0.9 + 0.2 * random()) * cloud;
							final double rx = r * spread();
							final double ry = spread() * Math.sqrt(Math.max(0, r * r - rx * rx));
							dot(x + rx, y + ry, diameter, alpha, false, 0);
						}
					}
					case MARKER -> {
						double ox = sw * stroke.scatter * spread();
						double oy = sw * stroke.scatter * spread();
						if (setup.nibThickness < 1) {
							// A flat nib jitters along its edge, and hardly across it
							final double edge = ox * nibX + oy * nibY;
							final double across = (oy * nibX - ox * nibY) * setup.nibThickness;
							ox = edge * nibX - across * nibY;
							oy = edge * nibY + across * nibX;
						}
						alpha *= Math.max(0.8, pressure) * (0.9 + 0.2 * random());
						final double diameter = sw * stroke.brushWeight * pressure;
						if (setup.nibThickness < 1 && stretch != null) {
							// The nib doesn't turn with the sketch
							dotAt(m.x(x, y) + stretch.x(ox, oy), m.y(x, y) + stretch.y(ox, oy), diameter, alpha, resting, heading);
						} else {
							dot(x + ox, y + oy, diameter, alpha, resting, heading);
						}
					}
					case STAMP -> {
						final double size = stroke.brushWeight * sw * pressure;
						final double ox = sw * stroke.scatter * spread();
						final double oy = sw * stroke.scatter * spread();
						double angle = 0;
						if (setup.rotation == BrushParams.RANDOM) {
							angle = Math.toRadians(Math.floor(random() * 360));
						} else if (setup.rotation == BrushParams.NATURAL) {
							angle = heading;
						}
						alpha *= Math.max(0.8, pressure) * (0.9 + 0.2 * random());
						marks.add(m.x(x + ox, y + oy), m.y(x + ox, y + oy), size, size * scale * Math.sqrt(0.5), alpha / 255, angle);
					}
				}
			}
		}

		private void dot(double x, double y, double diameter, double alpha, boolean resting, double heading) {
			dotAt(m.x(x, y), m.y(x, y), diameter, alpha, resting, heading);
		}

		/** Adds a dot at a position in pixels. */
		private void dotAt(double x, double y, double diameter, double alpha, boolean resting, double heading) {
			if (!(diameter > 0)) {
				return;
			}
			// A dot covers at least a pixel, and is fainter instead of smaller than that. How
			// much ink there is doesn't depend on the pixel density.
			final double footprint = Math.max(scale * diameter, 0.5 * setup.density);
			final double size = Math.max(footprint, 1);
			if (setup.type != BrushParams.Type.SPRAY) {
				alpha *= footprint * footprint / (size * size);
			}
			// The ink of a resting marker is told apart by its sign
			marks.add(x, y, size, size / 2, resting ? -alpha / 255 : alpha / 255, heading);
		}
	}

	// ---------------------------------------------------------------------------------------
	// Drawing marks
	// ---------------------------------------------------------------------------------------

	/** Draws marks into one band of rows. */
	private final class Stamper {

		private final int y0, y1;
		private final Clip clip = setup.clip;
		private final boolean marker = setup.type == BrushParams.Type.MARKER;
		private final boolean flat = setup.nibThickness < 1;
		private final float nibX = (float) Math.cos(setup.nibAngle), nibY = (float) Math.sin(setup.nibAngle);
		private final float nibHalf = (float) setup.nibThickness / 2;
		/** Turns a dot that the transformation has skewed back into a circle; null if it hasn't. */
		private final Affine unskew;

		Stamper(int y0, int y1) {
			this.y0 = y0;
			this.y1 = y1;
			final Affine m = setup.transform;
			final Affine stretch = m.keepsCircles() ? null : m.stretch();
			// Without the rotation, as nibs are held at an angle to the canvas
			unskew = stretch == null || stretch.inverse() == null ? null : stretch.inverse().scaled(m.maxScale());
		}

		void stamp(Marks marks, int band) {
			final int[] indices = marks.bands[band];
			for (int k = 0; k < marks.bandCounts[band]; k++) {
				final int i = indices[k];
				if (setup.type == BrushParams.Type.STAMP) {
					image(marks.x[i], marks.y[i], marks.size[i], marks.angle[i], marks.alpha[i]);
				} else if (marks.size[i] < 8 || flat || unskew != null || clip != null) {
					dot(marks.x[i], marks.y[i], marks.size[i], marks.alpha[i], marks.angle[i]);
				} else {
					largeDot(marks.x[i], marks.y[i], marks.size[i], marks.alpha[i], marks.angle[i]);
				}
			}
		}

		/** Adds ink to a pixel. Both it and the result are rounded to a byte, as on a graphics card. */
		private void blend(int i, float ink) {
			final int before = coverage[i] & 0xff;
			final int added = (int) (Math.min(ink, 1) * 255 + 0.5f);
			coverage[i] = (byte) (before + (added * (255 - before) + 127) / 255);
		}

		/** Distance from the dot's centre, where its edge is at 0.5. The position is relative to the dot's size. */
		private float distance(float x, float y) {
			if (unskew != null) {
				final float ux = (float) (unskew.a() * x + unskew.c() * y);
				y = (float) (unskew.b() * x + unskew.d() * y);
				x = ux;
			}
			if (flat) {
				// A line as long as the dot is wide, with round ends
				final float edge = Math.max(Math.abs(nibX * x + nibY * y) - (0.5f - nibHalf), 0);
				final float across = nibX * y - nibY * x;
				return (float) Math.sqrt(edge * edge + across * across) - nibHalf + 0.5f;
			}
			return (float) Math.sqrt(x * x + y * y);
		}

		private void dot(float cx, float cy, float size, float alpha, float heading) {
			final boolean resting = alpha < 0;
			alpha = Math.abs(alpha);
			final float r = size / 2;
			final float unit = 1 / size;
			final int left = Math.max(0, (int) Math.ceil(cx - r - 0.5f));
			final int right = Math.min(width, (int) Math.ceil(cx + r - 0.5f));
			final int top = Math.max(y0, (int) Math.ceil(cy - r - 0.5f));
			final int bottom = Math.min(y1, (int) Math.ceil(cy + r - 0.5f));
			for (int y = top; y < bottom; y++) {
				final float v = (y + 0.5f - cy) * unit;
				// The distance is compared to that at the neighbouring pixel in each direction, in
				// pairs, as shaders do. This decides how dark the smallest dots are.
				final float nextV = (y & 1) == 0 ? v + unit : v - unit;
				for (int x = left; x < right; x++) {
					final float u = (x + 0.5f - cx) * unit;
					final float nextU = (x & 1) == 0 ? u + unit : u - unit;
					final float d = distance(u, v);
					final float soft = Math.abs(distance(nextU, v) - d) + Math.abs(distance(u, nextV) - d);
					final float f = 1 - smoothstep(0.5f - soft, 0.5f + soft, d);
					if (f < 0.01f || clip != null && !clip.contains(x, y)) {
						continue;
					}
					final int i = y * width + x;
					blend(i, alpha * f);
					if (marker) {
						soak(i, alpha * f, resting, u, v, heading);
					}
				}
			}
		}

		/** A quicker way of drawing round dots that are mostly solid. */
		private void largeDot(float cx, float cy, float size, float alpha, float heading) {
			final boolean resting = alpha < 0;
			alpha = Math.abs(alpha);
			final float r = size / 2;
			final float unit = 1 / size;
			final float solid = r - 1.5f;
			final int top = Math.max(y0, (int) Math.ceil(cy - r - 0.5f));
			final int bottom = Math.min(y1, (int) Math.ceil(cy + r - 0.5f));
			for (int y = top; y < bottom; y++) {
				final float dy = y + 0.5f - cy;
				final float reach = Math.min(r, (float) Math.sqrt((r + 1.5f) * (r + 1.5f) - dy * dy));
				final int left = Math.max(0, (int) Math.ceil(cx - reach - 0.5f));
				final int right = Math.min(width, (int) Math.ceil(cx + reach - 0.5f));
				final float chord = solid * solid - dy * dy;
				final float solidReach = chord > 0 ? (float) Math.sqrt(chord) : -1;
				for (int x = left; x < right; x++) {
					final float dx = x + 0.5f - cx;
					float f = 1;
					if (Math.abs(dx) > solidReach) {
						final float d = (float) Math.sqrt(dx * dx + dy * dy);
						final float soft = (Math.abs(dx) + Math.abs(dy)) / Math.max(d, 1e-6f);
						f = 1 - smoothstep(r - soft, r + soft, d);
						if (f < 0.01f) {
							continue;
						}
					}
					final int i = y * width + x;
					blend(i, alpha * f);
					if (marker) {
						soak(i, alpha * f, resting, dx * unit, dy * unit, heading);
					}
				}
			}
		}

		private void soak(int i, float ink, boolean resting, float u, float v, float heading) {
			soaked[i] += ink;
			travel[i] = heading;
			if (resting) {
				// Deepest under the middle of the nib
				final float dome = Math.max(1 - (u * u + v * v) * 4, 0);
				rested[i] += 3 * ink * dome * dome;
			}
		}

		private void image(float cx, float cy, float size, float angle, float alpha) {
			// From pixels to the stamp's square, which is from 0 to 1
			final Affine m = setup.transform;
			final double cos = Math.cos(angle) * size, sin = Math.sin(angle) * size;
			final Affine inverse = new Affine(m.a() * cos + m.c() * sin, m.b() * cos + m.d() * sin, m.c() * cos - m.a() * sin,
					m.d() * cos - m.b() * sin, cx, cy).inverse();
			if (inverse == null) {
				return;
			}
			final double reach = size * m.maxScale() * Math.sqrt(0.5);
			final Tip tip = setup.tip.forSize(size * m.meanScale());
			final int top = (int) Math.max(y0, Math.ceil(cy - reach - 0.5));
			final int bottom = (int) Math.min(y1, Math.ceil(cy + reach - 0.5));
			for (int y = top; y < bottom; y++) {
				final double u0 = inverse.x(0.5, y + 0.5) + 0.5;
				final double v0 = inverse.y(0.5, y + 0.5) + 0.5;
				// The pixels of the row that are in the square
				double from = Math.max(0, cx - reach - 0.5), to = Math.min(width - 1, cx + reach - 0.5);
				for (int axis = 0; axis < 2; axis++) {
					final double at = axis == 0 ? u0 : v0;
					final double slope = axis == 0 ? inverse.a() : inverse.b();
					if (slope != 0) {
						final double enter = -at / slope, leave = (1 - at) / slope;
						from = Math.max(from, Math.min(enter, leave));
						to = Math.min(to, Math.max(enter, leave));
					} else if (at < 0 || at > 1) {
						to = -1;
					}
				}
				for (int x = (int) Math.ceil(from); x <= to; x++) {
					final float ink = tip.at((float) (u0 + x * inverse.a()), (float) (v0 + x * inverse.b()));
					if (ink >= 0.01f && (clip == null || clip.contains(x, y))) {
						blend(y * width + x, ink * alpha);
					}
				}
			}
		}
	}

	static float smoothstep(float from, float to, float x) {
		final float t = Math.min(Math.max((x - from) / (to - from), 0), 1);
		return t * t * (3 - 2 * t);
	}

	// ---------------------------------------------------------------------------------------
	// Paper
	// ---------------------------------------------------------------------------------------

	/**
	 * Darkens a marker's ink where it rested, and in sparse pits in the paper that soak up more
	 * of it. The pits are fixed in the sketch's coordinates, so strokes darken the same ones.
	 */
	private void soakPaper(Rect region) {
		final Affine toPaper = setup.transform.inverse();
		final float pixel = (float) (1 / Math.max(setup.transform.meanScale(), 1e-6));
		final float scale = (float) (1 / (pixel * setup.density));
		Parallel.rows(region, (fromY, toY) -> {
			for (int y = fromY; y < toY; y++) {
				for (int x = region.x0; x < region.x1; x++) {
					final int i = y * width + x;
					if (soaked[i] > 0) {
						float ink = rested[i];
						if (toPaper != null) {
							ink += 1.4f * soaked[i] * pit((float) toPaper.x(x + 0.5, y + 0.5), (float) toPaper.y(x + 0.5, y + 0.5),
									travel[i], pixel, scale);
						}
						extra[i] = Math.min(extra[i] + ink, 1);
						soaked[i] = 0;
						rested[i] = 0;
					}
				}
			}
		});
	}

	/** The depth of the paper's pits at a point. They're streaks, in the direction that the ink was dragged. */
	private float pit(float x, float y, float heading, float pixel, float scale) {
		final float cellSize = 2;
		x /= cellSize;
		y /= cellSize;
		final int cx = Noise.floor(x);
		final int cy = Noise.floor(y);
		final int seed = setup.paperSeed;
		if (Noise.cell(cx, cy, seed + 21) > 0.08f) {
			return 0;
		}
		final float dx = (x - cx - 0.3f - 0.4f * Noise.cell(cx, cy, seed + 22)) * cellSize;
		final float dy = (y - cy - 0.3f - 0.4f * Noise.cell(cx, cy, seed + 23)) * cellSize;
		float radius = Noise.cell(cx, cy, seed + 24);
		radius = 0.25f + 0.45f * radius * radius;
		final float stretch = 1.2f + 1.6f * Noise.cell(cx, cy, seed + 26);
		float depth = Noise.cell(cx, cy, seed + 25);
		depth *= depth;
		final float cos = (float) Math.cos(heading), sin = (float) Math.sin(heading);
		final float along = (dx * cos + dy * sin) / stretch;
		final float across = dy * cos - dx * sin;
		final float core = 1 - smoothstep(0, radius + 0.7f * pixel, (float) Math.sqrt(along * along + across * across));
		// Fade those that a transformation makes too small to see
		final float fade = smoothstep(0.5f, 1, Math.max(2 * radius / pixel, scale));
		return core * core * (0.15f + 0.85f * depth) * fade;
	}
}
