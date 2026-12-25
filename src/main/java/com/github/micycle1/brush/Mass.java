package com.github.micycle1.brush;

import java.util.ArrayList;
import java.util.List;

import com.github.micycle1.brush.Hatching.Line;

/** Fills a shape as a hand would with a pencil, by going over it with arcs or scribbles. */
final class Mass {

	/** Draws the strokes. */
	interface Pen {
		/** Draws clockwise around a circle. */
		void arc(double x, double y, double radius, double start, double sweep);

		/** @param points each is x, y, and pressure */
		void line(List<double[]> points);
	}

	private final Rng random;
	private final Simplex noise;
	private final MassOptions options;
	private final Pen pen;
	private final boolean overlaps;

	/** @param overlaps whether to also fill where rings overlap, rather than those inside of others being holes */
	Mass(MassOptions options, boolean overlaps, Rng random, Simplex noise, Pen pen) {
		this.options = options;
		this.overlaps = overlaps;
		this.random = random;
		this.noise = noise;
		this.pen = pen;
	}

	/**
	 * Fills a shape.
	 *
	 * @param shape   rings
	 * @param scatter that of the brush, which decides how far apart strokes are
	 * @param lines   random numbers for the ends of strokes
	 */
	void fill(List<Ring> shape, double scatter, Rng lines) {
		final double most = Math.min(scatter * 2, 5);
		final double x1 = random.range(-most, most), y1 = random.range(-most, most);
		final double x2 = random.range(-most, most), y2 = random.range(-most, most);
		final double spacing = 1.6 * random.range(scatter * 0.65, scatter * 0.85) - 0.4 * options.gradient;
		final double distance = Math.max(spacing, 0.1);
		final double angle = -random.range(-Math.PI / 2, Math.PI / 2);

		if (options.scribble) {
			scribble(shape, distance, angle);
			return;
		}
		// All arcs are around points off in the same direction, at right angles to the strokes
		final int side = random.next() < 0.5 ? 1 : -1;
		final int sideX = angle <= 0 ? side : -side;
		final double loose = 2 - 2 * options.precision, tight = 0.6 - 0.6 * options.precision;
		arcs(shape, distance * 0.9, angle, loose, sideX, side, lines);
		if (options.strength > 0.33) {
			arcs(translated(shape, x1, y1), distance, angle - Math.toRadians(20) * random.range(-1, 1), tight, sideX, side, lines);
		}
		if (options.strength > 0.66) {
			arcs(translated(shape, x2, y2), distance * 0.8, angle - Math.toRadians(15) * random.range(-1, 1), tight, sideX, side, lines);
		}
	}

	private static List<Ring> translated(List<Ring> shape, double dx, double dy) {
		final List<Ring> translated = new ArrayList<>();
		for (Ring ring : shape) {
			translated.add(ring.transformed(new Affine(1, 0, 0, 1, dx, dy)));
		}
		return translated;
	}

	private boolean contains(List<Ring> shape, double x, double y) {
		int winding = 0;
		for (Ring ring : shape) {
			winding += ring.winding(x, y);
		}
		return Ring.inside(winding, overlaps);
	}

	/** Returns the least and greatest x, then y. */
	private static double[] bounds(List<Ring> shape) {
		final double[] bounds = { Double.MAX_VALUE, -Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE };
		for (Ring ring : shape) {
			for (int i = 0; i < ring.size(); i++) {
				bounds[0] = Math.min(bounds[0], ring.x[i]);
				bounds[1] = Math.max(bounds[1], ring.x[i]);
				bounds[2] = Math.min(bounds[2], ring.y[i]);
				bounds[3] = Math.max(bounds[3], ring.y[i]);
			}
		}
		return bounds;
	}

	// ---------------------------------------------------------------------------------------
	// Arcs
	// ---------------------------------------------------------------------------------------

	private void arcs(List<Ring> shape, double distance, double angle, double randomness, int sideX, int sideY, Rng lines) {
		final double[] b = bounds(shape);
		final double size = Math.hypot(b[1] - b[0], b[3] - b[2]);
		final double away = size * random.range(0.6, 1.4);
		final double pivotX = (b[0] + b[1]) / 2 + sideX * away, pivotY = (b[2] + b[3]) / 2 + sideY * away;
		final boolean several = shape.size() > 1;
		Line last = null;
		for (Line line : Hatching.lines(shape, overlaps, distance, angle, randomness, false, options.gradient, lines)) {
			if (random.next() < 0.35) {
				// Lift the pencil part of the way along
				final double t = random.range(0.35, 0.65);
				final double gap = random.range(0.04, 0.1) / 2;
				arc(shape, size, pivotX, pivotY, line.x1(), line.y1(), along(line.x1(), line.x2(), t - gap), along(line.y1(), line.y2(), t - gap));
				arc(shape, size, pivotX, pivotY, along(line.x1(), line.x2(), t + gap), along(line.y1(), line.y2(), t + gap), line.x2(), line.y2());
			} else {
				arc(shape, size, pivotX, pivotY, line.x1(), line.y1(), line.x2(), line.y2());
			}
			if (last != null && !several) {
				// The hand also draws on its way back, so there's a stroke between opposite ends of lines
				arc(shape, size, pivotX, pivotY, last.x1(), last.y1(), line.x2(), line.y2());
			}
			last = line;
		}
	}

	private static double along(double from, double to, double t) {
		return from + (to - from) * t;
	}

	/** Draws an arc between two points, that's around somewhere near the pivot. */
	private void arc(List<Ring> shape, double size, double pivotX, double pivotY, double x1, double y1, double x2, double y2) {
		final double dx = x2 - x1, dy = y2 - y1;
		final double chord = Math.hypot(dx, dy);
		if (chord == 0) {
			return;
		}
		// The nearest point to the pivot that's as far from one end as from the other
		final double middleX = (x1 + x2) / 2, middleY = (y1 + y2) / 2;
		final double offset = ((pivotY - middleY) * dx - (pivotX - middleX) * dy) / chord;
		double x = middleX - dy / chord * offset, y = middleY + dx / chord * offset;
		if (shape.size() > 1) {
			// Bend short strokes more
			final double shortness = 1 - Math.min(1, chord / (Math.max(size, Math.max(chord, 1)) * 0.42));
			final double bias = 0.08 + shortness * 0.18;
			x += (middleX - x) * bias;
			y += (middleY - y) * bias;
		}
		final double radius = Math.hypot(x1 - x, y1 - y);
		if (radius == 0) {
			return;
		}
		double start = Math.atan2(y1 - y, x1 - x), end = Math.atan2(y2 - y, x2 - x);
		double sweep = turnTo(start, end);
		if (sweep > Math.PI) {
			final double swap = start;
			start = end;
			end = swap;
			sweep = turnTo(start, end);
		}
		if (fits(shape, x, y, radius, start, sweep)) {
			pen.arc(x, y, radius, start, sweep);
		} else {
			sweep = turnTo(end, start);
			if (fits(shape, x, y, radius, end, sweep)) {
				pen.arc(x, y, radius, end, sweep);
			}
		}
	}

	private static double turnTo(double start, double end) {
		final double turn = (end - start) % (2 * Math.PI);
		return turn < 0 ? turn + 2 * Math.PI : turn;
	}

	/** Whether an arc stays inside of a shape. */
	private boolean fits(List<Ring> shape, double x, double y, double radius, double start, double sweep) {
		for (int i = 1; i < 8; i++) {
			final double angle = start + sweep * i / 8;
			if (!contains(shape, x + radius * Math.cos(angle), y + radius * Math.sin(angle))) {
				return false;
			}
		}
		return true;
	}

	// ---------------------------------------------------------------------------------------
	// Scribbles
	// ---------------------------------------------------------------------------------------

	private void scribble(List<Ring> shape, double gap, double base) {
		final double[] b = bounds(shape);
		final double size = Math.max(Math.hypot(b[1] - b[0], b[3] - b[2]), 1);
		final double longest = options.length > 0 ? options.length : Double.MAX_VALUE;
		final double meanLength = options.length > 0 ? longest * 0.6 : Math.max(gap * 12, size * 0.2);
		// Scribbles start at scattered points, close enough that they overlap a few times
		final double cell = Math.sqrt(meanLength * gap * 4 / (2 + 3 * options.strength));
		final double frequency = 2.5 / size;

		for (double cellY = b[2]; cellY <= b[3]; cellY += cell) {
			for (double cellX = b[0]; cellX <= b[1]; cellX += cell) {
				final double x = cellX + random.range(0, cell), y = cellY + random.range(0, cell);
				if (!contains(shape, x, y)) {
					continue;
				}
				// Lighter and shorter further across the shape
				final double across = ((y - (b[2] + b[3]) / 2) * Math.cos(base) - (x - (b[0] + b[1]) / 2) * Math.sin(base)) / size + 0.5;
				final double fade = Math.min(1, Math.max(0, options.gradient * 1.5 * across));
				if (random.next() < fade * 0.35) {
					continue;
				}
				final double n1 = noise.at(x * frequency, y * frequency);
				final double n2 = noise.at(x * frequency + 40, y * frequency + 40);
				double angle = base + n1 * 0.6 + random.range(-0.12, 0.12);
				if (options.follow > 0) {
					angle = follow(shape, x, y, angle, 0.15 * size);
				}
				final double length = Math.min(longest, meanLength * (0.5 + 1.2 * (n2 * 0.5 + 0.5)) * random.range(0.7, 1.3))
						* (1 - 0.4 * fade);
				scribble(shape, x, y, angle, length, gap, (0.8 + 0.25 * (n1 * 0.5 + 0.5)) * (1 - 0.6 * fade));
			}
		}
	}

	/** Turns an angle towards the direction of nearby edges. */
	private double follow(List<Ring> shape, double x, double y, double angle, double reach) {
		// Angles are doubled, so that opposite directions are the same
		double cos = 0, sin = 0, nearest = Double.MAX_VALUE;
		for (Ring ring : shape) {
			for (int i = 0, j = ring.size() - 1; i < ring.size(); j = i++) {
				final double dx = ring.x[i] - ring.x[j], dy = ring.y[i] - ring.y[j];
				final double lengthSquared = dx * dx + dy * dy;
				if (lengthSquared == 0) {
					continue;
				}
				final double t = Math.max(0, Math.min(1, ((x - ring.x[j]) * dx + (y - ring.y[j]) * dy) / lengthSquared));
				final double ex = ring.x[j] + t * dx - x, ey = ring.y[j] + t * dy - y;
				final double distanceSquared = ex * ex + ey * ey;
				nearest = Math.min(nearest, distanceSquared);
				final double weight = 1 / (distanceSquared + 1);
				final double doubled = 2 * Math.atan2(dy, dx);
				cos += weight * Math.cos(doubled);
				sin += weight * Math.sin(doubled);
			}
		}
		final double edge = Math.atan2(sin, cos);
		final double amount = options.follow * Math.exp(-Math.sqrt(nearest) / reach);
		return Math.atan2((1 - amount) * Math.sin(2 * angle) + amount * Math.sin(edge),
				(1 - amount) * Math.cos(2 * angle) + amount * Math.cos(edge)) / 2;
	}

	/** Sweeps back and forth while creeping sideways, unevenly, lifting the pencil outside of the shape. */
	private void scribble(List<Ring> shape, double x, double y, double angle, double length, double gap, double weight) {
		final int passes = random.next() < 0.45 ? 1 : random.next() < 0.7 ? 2 : 3;
		final double stride = random.range(1.2, 3.5);
		final int steps = (int) Math.max(8, Math.ceil(passes * length / Math.max(2, gap)));
		final double phase = random.range(0, 2 * Math.PI);
		final double fan = random.range(-0.25, 0.25);
		final double bow = random.range(-0.1, 0.1) * length;
		final double key = random.range(0, 1000); // this scribble's part of the noise
		List<double[]> line = new ArrayList<>();
		for (int k = 0; k <= steps; k++) {
			final double u = (double) k / steps;
			final double t = u * passes * Math.PI;
			final double sin = Math.sin(t + phase);
			final double reach = length / 2 * (0.75 + 0.25 * noise.at(key, u * passes * 0.9));
			final double along = reach * sin + length * 0.12 * noise.at(key + 7, u * 1.5);
			final double across = gap * (stride * (t / Math.PI - passes / 2d) + 0.8 * noise.at(key + 13, u * passes * 0.6))
					+ bow * (1 - sin * sin) + gap * 0.4 * noise.at(key + 21, t * 0.8);
			final double heading = angle + fan * (u - 0.5);
			final double px = x + Math.cos(heading) * along - Math.sin(heading) * across;
			final double py = y + Math.sin(heading) * along + Math.cos(heading) * across;
			if (contains(shape, px, py)) {
				line.add(new double[] { px, py, (0.3 + 0.8 * Math.pow(Math.abs(Math.cos(t + phase)), 1.5)) * weight });
			} else {
				draw(line);
				line = new ArrayList<>();
			}
		}
		draw(line);
	}

	private void draw(List<double[]> line) {
		if (line.size() > 1) {
			pen.line(line);
		}
	}
}
