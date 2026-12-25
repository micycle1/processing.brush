package com.github.micycle1.brush;

import java.util.ArrayList;
import java.util.List;

/** Finds the lines that hatch a shape. */
final class Hatching {

	private static final int MOST_LINES = 1_000_000;

	record Line(double x1, double y1, double x2, double y2) {
	}

	private record Edge(double x1, double y1, double x2, double y2) {
		double bottom() {
			return Math.min(y1, y2);
		}

		double top() {
			return Math.max(y1, y2);
		}
	}

	/** Where a line crosses an edge, and which way the edge goes: 1 or -1. */
	private record Crossing(double x, int direction) {
	}

	private Hatching() {
	}

	/**
	 * Returns parallel lines that cover a shape.
	 *
	 * @param shape      rings
	 * @param overlaps   whether to also hatch where rings overlap, rather than those inside of
	 *                   others being holes
	 * @param angle      direction of the lines
	 * @param randomness how far the ends of lines are moved, compared to the distance between them
	 * @param continuous whether to go back and forth, joining the ends of lines
	 * @param gradient   how much further apart each line is than the last, from 0 to 1
	 */
	static List<Line> lines(List<Ring> shape, boolean overlaps, double distance, double angle, double randomness, boolean continuous,
			double gradient, Rng random) {
		// Turn the shape so that the lines are horizontal
		angle = -(((-angle) % Math.PI + Math.PI) % Math.PI);
		final double cos = Math.cos(angle), sin = Math.sin(angle);
		final List<Edge> edges = new ArrayList<>();
		double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE, furthest = 0;
		for (Ring ring : shape) {
			for (int i = 0, j = ring.size() - 1; i < ring.size(); j = i++) {
				final Edge edge = new Edge(ring.x[j] * cos + ring.y[j] * sin, ring.y[j] * cos - ring.x[j] * sin,
						ring.x[i] * cos + ring.y[i] * sin, ring.y[i] * cos - ring.x[i] * sin);
				if (edge.y1 != edge.y2) {
					edges.add(edge);
					minY = Math.min(minY, edge.bottom());
					maxY = Math.max(maxY, edge.top());
					furthest = Math.max(furthest, Math.abs(edge.x1) + Math.abs(edge.y1));
				}
			}
		}
		edges.sort((a, b) -> Double.compare(a.bottom(), b.bottom()));

		final List<Line> lines = new ArrayList<>();
		final List<Edge> active = new ArrayList<>(); // those that the current line could cross
		final List<Crossing> crossings = new ArrayList<>();
		final List<double[]> pieces = new ArrayList<>(); // of the current line
		// Where rings share an edge, their crossings can be this far apart because of rounding
		final double tolerance = 5e-7 * furthest;
		final double growth = 1 + 0.1 * Math.min(Math.max(gradient, 0), 1);
		final double jitter = 2 * randomness * distance;
		int next = 0;
		int count = 0;
		Line last = null;
		for (double y = minY + distance / 2, step = distance; y < maxY; y += step, step *= growth) {
			while (next < edges.size() && edges.get(next).bottom() <= y) {
				active.add(edges.get(next++));
			}
			final double at = y;
			active.removeIf(e -> e.top() <= at);
			crossings.clear();
			for (Edge e : active) {
				crossings.add(new Crossing(e.x1 + (y - e.y1) / (e.y2 - e.y1) * (e.x2 - e.x1), e.y1 < e.y2 ? 1 : -1));
			}
			crossings.sort((a, b) -> Double.compare(a.x, b.x));
			pieces.clear();
			int winding = 0;
			double from = 0;
			for (Crossing crossing : crossings) {
				final boolean wasInside = Ring.inside(winding, overlaps);
				winding += crossing.direction;
				if (Ring.inside(winding, overlaps) == wasInside) {
					continue;
				}
				if (!wasInside) {
					from = crossing.x;
				} else if (overlaps && !pieces.isEmpty() && from - pieces.get(pieces.size() - 1)[1] <= tolerance) {
					pieces.get(pieces.size() - 1)[1] = crossing.x;
				} else if (crossing.x - from > tolerance) {
					pieces.add(new double[] { from, crossing.x });
				}
			}
			for (double[] piece : pieces) {
				if (++count > MOST_LINES) {
					throw new IllegalArgumentException("Hatching lines " + distance + " apart are too close together for a shape of this size.");
				}
				double x1 = piece[0] * cos - y * sin, y1 = piece[0] * sin + y * cos;
				double x2 = piece[1] * cos - y * sin, y2 = piece[1] * sin + y * cos;
				if (jitter != 0) {
					x1 += jitter * random.range(-1, 1);
					y1 += jitter * random.range(-1, 1);
					x2 += jitter * random.range(-1, 1);
					y2 += jitter * random.range(-1, 1);
				}
				final Line line = continuous && count % 2 == 0 ? new Line(x2, y2, x1, y1) : new Line(x1, y1, x2, y2);
				lines.add(line);
				if (continuous && last != null) {
					lines.add(new Line(last.x2, last.y2, line.x1, line.y1));
				}
				last = line;
			}
		}
		return lines;
	}
}
