package com.github.micycle1.brush;

import java.util.ArrayList;
import java.util.List;

/**
 * A path described by the directions it takes, rather than by points. For example, this is
 * a spiral:
 *
 * <pre>
 * Plot p = new Plot(Plot.CURVE);
 * for (int i = 0; i &lt; 12; i++) {
 *   p.addSegment(i * HALF_PI, 20 + i * 10, 1);
 * }
 * p.end(12 * HALF_PI, 0.5);
 * brush.plot(p, 200, 200);
 * </pre>
 *
 * Angles are in radians, clockwise, like those of Processing.
 */
public final class Plot {

	/** Segments bend from their own angle to that of the next one. */
	public static final int CURVE = 0;
	/** Segments are straight. */
	public static final int SEGMENTS = 1;

	private final boolean curved;
	private final List<double[]> segments = new ArrayList<>(); // angle, length, pressure
	private double endAngle;
	private double endPressure = 1;
	private boolean ended;
	private double rotation;
	private double length;

	/** @param type {@link #CURVE} or {@link #SEGMENTS} */
	public Plot(int type) {
		if (type != CURVE && type != SEGMENTS) {
			throw new IllegalArgumentException("The type must be Plot.CURVE or Plot.SEGMENTS.");
		}
		curved = type == CURVE;
	}

	public Plot addSegment(double angle, double length) {
		return addSegment(angle, length, 1);
	}

	/**
	 * Adds a segment.
	 *
	 * @param angle    the direction it starts in
	 * @param length   its length
	 * @param pressure the pressure at its start, where 1 is normal
	 */
	public Plot addSegment(double angle, double length, double pressure) {
		if (!Double.isFinite(angle) || !Double.isFinite(pressure) || !(length >= 0 && length < Double.POSITIVE_INFINITY)) {
			throw new IllegalArgumentException("A segment can't have an angle of " + angle + ", length of " + length + ", and pressure of "
					+ pressure + ".");
		}
		segments.add(new double[] { angle, length, pressure });
		this.length += length;
		return this;
	}

	/**
	 * Sets the direction and pressure at the end of the path. If this isn't called, they're
	 * those of the last segment.
	 */
	public Plot end(double angle, double pressure) {
		if (!Double.isFinite(angle) || !Double.isFinite(pressure)) {
			throw new IllegalArgumentException("A path can't end with an angle of " + angle + " and pressure of " + pressure + ".");
		}
		endAngle = angle;
		endPressure = pressure;
		ended = true;
		return this;
	}

	/** Turns the whole path. This replaces any earlier rotation. */
	public Plot rotate(double angle) {
		rotation = angle;
		return this;
	}

	/** The length of the path. */
	public double length() {
		return length;
	}

	/** Returns the path as lines and arcs, starting at a point. */
	List<Path> paths(double x, double y, double scale) {
		final List<Path> paths = new ArrayList<>(segments.size());
		double start = 0;
		for (int i = 0; i < segments.size(); i++) {
			final double[] segment = segments.get(i);
			final double[] next = i + 1 < segments.size() ? segments.get(i + 1) : null;
			final double length = segment[1] * scale;
			if (length == 0 && !paths.isEmpty()) {
				continue; // a corner
			}
			final double nextPressure = next != null ? next[2] : ended ? endPressure : segment[2];
			double turn = 0;
			if (curved && length > 0) {
				// The short way round
				turn = Math.IEEEremainder((next != null ? next[0] : ended ? endAngle : segment[0]) - segment[0], 2 * Math.PI) / length;
			}
			final Path path = new Path(x, y, segment[0] + rotation, turn, start, length, segment[2],
					length > 0 ? (nextPressure - segment[2]) / length : 0);
			if (paths.size() == 1 && paths.get(0).length() == 0) {
				paths.clear(); // it has no direction, so this is the real start
			}
			paths.add(path);
			x = path.xAt(length);
			y = path.yAt(length);
			start += length;
		}
		return paths;
	}

	/** Makes a path through points, with rounded corners. */
	static final class Spline {


		/** Each is x, y, and pressure. */
		private final double[][] points;
		private final double curvature;
		/** Corners aren't rounded if their arcs would start closer to them than this. */
		private final double leastCut;
		final Plot plot;
		/** Where the path starts. */
		double startX, startY;

		Spline(double[][] points, double curvature, boolean closed, double leastCut) {
			if (curvature > 0) {
				points = distinct(points, closed);
			}
			this.points = points;
			this.leastCut = leastCut;
			this.curvature = points.length < 3 ? 0 : curvature;
			final int n = points.length;
			startX = points[0][0];
			startY = points[0][1];
			if (this.curvature == 0) {
				plot = new Plot(SEGMENTS);
				for (int i = 0; i < (closed ? n : n - 1); i++) {
					plot.addSegment(angle(i), distance(i), points[i][2]);
				}
				plot.end(plot.segments.get(plot.segments.size() - 1)[0], points[closed ? 0 : n - 1][2]);
				return;
			}
			plot = new Plot(CURVE);
			if (closed) {
				// It starts where the corner at the second point does
				final double cut = cut(1);
				startX = points[1][0] - cut * Math.cos(angle(0));
				startY = points[1][1] - cut * Math.sin(angle(0));
				for (int i = 1; i <= n; i++) {
					corner(i);
					plot.addSegment(angle(i), Math.max(0, distance(i) - cut(i) - cut(i + 1)), points[i % n][2]);
				}
				plot.end(angle(0), points[1][2]);
			} else {
				double before = 0;
				for (int i = 1; i < n - 1; i++) {
					plot.addSegment(angle(i - 1), Math.max(0, distance(i - 1) - before - cut(i)), points[i - 1][2]);
					corner(i);
					before = cut(i);
				}
				plot.addSegment(angle(n - 2), Math.max(0, distance(n - 2) - before), points[n - 2][2]);
				plot.end(angle(n - 2), points[n - 1][2]);
			}
		}

		/** Leaves out points that are the same as the one before, as there'd be a sharp corner there. */
		private static double[][] distinct(double[][] points, boolean closed) {
			final List<double[]> distinct = new ArrayList<>();
			for (double[] p : points) {
				if (distinct.isEmpty() || !same(p, distinct.get(distinct.size() - 1))) {
					distinct.add(p);
				}
			}
			while (closed && distinct.size() > 1 && same(distinct.get(0), distinct.get(distinct.size() - 1))) {
				distinct.remove(distinct.size() - 1);
			}
			return distinct.size() < 3 ? points : distinct.toArray(new double[0][]);
		}

		private static boolean same(double[] a, double[] b) {
			return a[0] == b[0] && a[1] == b[1];
		}

		/** The direction from a point to the next. */
		private double angle(int i) {
			final double[] a = points[i % points.length], b = points[(i + 1) % points.length];
			return Math.atan2(b[1] - a[1], b[0] - a[0]);
		}

		private double distance(int i) {
			final double[] a = points[i % points.length], b = points[(i + 1) % points.length];
			return Math.hypot(b[0] - a[0], b[1] - a[1]);
		}

		private double turn(int corner) {
			return Math.IEEEremainder(angle(corner) - angle(corner - 1), 2 * Math.PI);
		}

		/** How far from a corner its arc starts. */
		private double cut(int corner) {
			final double cut = curvature * Math.min(distance(corner - 1), distance(corner)) / 2;
			final double turn = Math.abs(turn(corner));
			// An arc can't turn back on itself
			return cut < leastCut || turn < Math.toRadians(0.5) || turn > Math.toRadians(179.5) ? 0 : cut;
		}

		private void corner(int i) {
			final double turn = Math.abs(turn(i));
			final double cut = cut(i);
			final double arc = cut == 0 ? 0 : cut / Math.tan(turn / 2) * turn;
			plot.addSegment(angle(i - 1), arc, points[i % points.length][2]);
		}
	}
}
