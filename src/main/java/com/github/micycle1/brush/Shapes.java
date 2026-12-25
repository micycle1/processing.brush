package com.github.micycle1.brush;

import java.util.ArrayList;
import java.util.List;

import processing.core.PApplet;
import processing.core.PConstants;
import processing.core.PMatrix2D;
import processing.core.PMatrix3D;
import processing.core.PShape;
import processing.core.PVector;

/** Converts Processing's shapes into rings of points. */
final class Shapes {

	/** Points on each curve, or on the circumference of an ellipse. */
	private static final int CURVE_DETAIL = 12, ELLIPSE_DETAIL = 48;

	/** @param closed whether the outline is drawn all the way around */
	record Outline(Ring ring, boolean closed) {
	}

	/** Gives access to what a shape keeps to itself. */
	private static final class Settings extends PShape {

		Settings(PShape shape) {
			copyMatrix(shape, this);
			copyStyles(shape, this);
		}

		Affine transform() {
			if (matrix instanceof PMatrix3D m) {
				return new Affine(m.m00, m.m10, m.m01, m.m11, m.m03, m.m13);
			}
			return matrix instanceof PMatrix2D m ? new Affine(m.m00, m.m10, m.m01, m.m11, m.m02, m.m12) : new Affine(1, 0, 0, 1, 0, 0);
		}

		/** Returns the corner and size of a rectangle or ellipse, that is given as it is to Processing. */
		float[] box(float[] p, int kind) {
			return switch (kind == PConstants.RECT ? rectMode : ellipseMode) {
				case PConstants.CENTER -> new float[] { p[0] - p[2] / 2, p[1] - p[3] / 2, p[2], p[3] };
				case PConstants.RADIUS -> new float[] { p[0] - p[2], p[1] - p[3], 2 * p[2], 2 * p[3] };
				case PConstants.CORNERS -> new float[] { p[0], p[1], p[2] - p[0], p[3] - p[1] };
				default -> p;
			};
		}
	}

	private Shapes() {
	}

	/** Returns the outlines of each shape that isn't a group, moved to a position. */
	static List<List<Outline>> outlines(PShape shape, double x, double y) {
		final List<List<Outline>> shapes = new ArrayList<>();
		collect(shape, new Affine(1, 0, 0, 1, x, y), shapes);
		return shapes;
	}

	private static void collect(PShape shape, Affine parent, List<List<Outline>> shapes) {
		if (!shape.isVisible()) {
			return;
		}
		final Settings settings = new Settings(shape);
		final Affine transform = parent.times(settings.transform());
		if (shape.getFamily() == PConstants.GROUP) {
			for (int i = 0; i < shape.getChildCount(); i++) {
				collect(shape.getChild(i), transform, shapes);
			}
			return;
		}
		final List<Outline> outlines = shape.getFamily() == PShape.PRIMITIVE ? primitive(shape, settings) : path(shape);
		outlines.replaceAll(outline -> new Outline(outline.ring().transformed(transform), outline.closed()));
		if (!outlines.isEmpty()) {
			shapes.add(outlines);
		}
	}

	private static List<Outline> primitive(PShape shape, Settings settings) {
		final int kind = shape.getKind();
		final float[] params = shape.getParams();
		final float[] p = kind == PConstants.RECT || kind == PConstants.ELLIPSE ? settings.box(params, kind) : params;
		final List<Outline> outlines = new ArrayList<>();
		switch (kind) {
			case PConstants.POINT -> {
			}
			case PConstants.LINE -> outlines.add(new Outline(ring(p[0], p[1], p[2], p[3]), false));
			case PConstants.TRIANGLE -> outlines.add(new Outline(ring(p[0], p[1], p[2], p[3], p[4], p[5]), true));
			case PConstants.QUAD -> outlines.add(new Outline(ring(p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7]), true));
			case PConstants.RECT -> outlines.add(new Outline(rectangle(p[0], p[1], p[2], p[3], params), true));
			case PConstants.ELLIPSE -> {
				// Go around it clockwise, even if a side is negative
				final float left = Math.min(p[0], p[0] + p[2]), top = Math.min(p[1], p[1] + p[3]);
				final float w = Math.abs(p[2]), h = Math.abs(p[3]);
				final float[] points = new float[2 * ELLIPSE_DETAIL];
				for (int i = 0; i < ELLIPSE_DETAIL; i++) {
					final double angle = 2 * Math.PI * i / ELLIPSE_DETAIL;
					points[2 * i] = (float) (left + w / 2 * (1 + Math.cos(angle)));
					points[2 * i + 1] = (float) (top + h / 2 * (1 + Math.sin(angle)));
				}
				outlines.add(new Outline(ring(points), true));
			}
			default -> throw new IllegalArgumentException("Brushes can't draw this kind of shape.");
		}
		return outlines;
	}

	/** @param params might have, from the fifth on, the radius of all corners, or of each from the top left clockwise */
	private static Ring rectangle(float x, float y, float w, float h, float[] params) {
		if (w < 0) {
			x += w;
			w = -w;
		}
		if (h < 0) {
			y += h;
			h = -h;
		}
		final List<PVector> points = new ArrayList<>();
		for (int corner = 0; corner < 4; corner++) {
			final float radius = params.length == 5 ? params[4] : params.length == 8 ? params[4 + corner] : 0;
			final float r = PApplet.constrain(radius, 0, Math.min(w, h) / 2);
			// Towards the inside
			final int right = corner == 0 || corner == 3 ? 1 : -1, down = corner < 2 ? 1 : -1;
			final PVector at = new PVector(right > 0 ? x : x + w, down > 0 ? y : y + h);
			if (r == 0) {
				points.add(at);
				continue;
			}
			final PVector sideways = new PVector(at.x + right * r, at.y), upright = new PVector(at.x, at.y + down * r);
			final PVector from = corner % 2 == 0 ? upright : sideways, to = corner % 2 == 0 ? sideways : upright;
			points.add(from);
			curve(points, at, to);
		}
		return Ring.of(points);
	}

	/** Adds a quadratic curve from the last point. */
	private static void curve(List<PVector> points, PVector control, PVector to) {
		final PVector from = points.get(points.size() - 1);
		for (int i = 1; i <= CURVE_DETAIL; i++) {
			final float t = (float) i / CURVE_DETAIL;
			points.add(PVector.lerp(PVector.lerp(from, control, t), PVector.lerp(control, to, t), t));
		}
	}

	private static Ring ring(float... points) {
		final double[] x = new double[points.length / 2], y = new double[x.length];
		for (int i = 0; i < x.length; i++) {
			x[i] = points[2 * i];
			y[i] = points[2 * i + 1];
		}
		return new Ring(x, y);
	}

	private static List<Outline> path(PShape shape) {
		final int kind = shape.getKind();
		if (shape.getFamily() == PShape.GEOMETRY && kind != 0 && kind != PConstants.POLYGON) {
			throw new IllegalArgumentException("Brushes can only draw shapes that are polygons, not strips, lines or points.");
		}
		final List<Outline> outlines = new ArrayList<>();
		final int count = shape.getVertexCount();
		final int[] codes = shape.getVertexCodeCount() > 0 ? shape.getVertexCodes() : null;
		List<PVector> points = new ArrayList<>();
		// Holes are closed, even if the shape isn't. The parts of an SVG's path are separate.
		boolean hole = false;
		if (codes == null) {
			for (int i = 0; i < count; i++) {
				points.add(shape.getVertex(i));
			}
		} else {
			int v = 0;
			for (int c = 0; c < shape.getVertexCodeCount(); c++) {
				switch (codes[c]) {
					case PConstants.VERTEX -> points.add(shape.getVertex(v++));
					case PConstants.BREAK -> {
						add(points, shape.isClosed() || hole, outlines);
						points = new ArrayList<>();
						hole = shape.getFamily() == PShape.GEOMETRY;
					}
					case PConstants.QUADRATIC_VERTEX -> curve(points, shape.getVertex(v++), shape.getVertex(v++));
					case PConstants.BEZIER_VERTEX -> {
						final PVector from = points.get(points.size() - 1);
						final PVector c1 = shape.getVertex(v++), c2 = shape.getVertex(v++), to = shape.getVertex(v++);
						for (int i = 1; i <= CURVE_DETAIL; i++) {
							final float t = (float) i / CURVE_DETAIL;
							final PVector middle = PVector.lerp(c1, c2, t);
							points.add(PVector.lerp(PVector.lerp(PVector.lerp(from, c1, t), middle, t),
									PVector.lerp(middle, PVector.lerp(c2, to, t), t), t));
						}
					}
					default -> throw new IllegalArgumentException("Brushes can't draw shapes that use curveVertex().");
				}
			}
		}
		add(points, shape.isClosed() || hole, outlines);
		return outlines;
	}

	private static void add(List<PVector> points, boolean closed, List<Outline> outlines) {
		float size = 0;
		for (PVector p : points) {
			size = Math.max(size, Math.max(Math.abs(p.x - points.get(0).x), Math.abs(p.y - points.get(0).y)));
		}
		final float tolerance = Math.min(1e-3f, 1e-5f * size);
		// Remove repeated points, such as an end that is the same as the start
		final List<PVector> distinct = new ArrayList<>();
		for (PVector p : points) {
			if (distinct.isEmpty() || !same(p, distinct.get(distinct.size() - 1), tolerance)) {
				distinct.add(p);
			}
		}
		while (distinct.size() > 1 && same(distinct.get(0), distinct.get(distinct.size() - 1), tolerance)) {
			distinct.remove(distinct.size() - 1);
			closed = true;
		}
		if (distinct.size() > 1) {
			outlines.add(new Outline(Ring.of(distinct), closed));
		}
	}

	private static boolean same(PVector a, PVector b, float tolerance) {
		return Math.abs(a.x - b.x) <= tolerance && Math.abs(a.y - b.y) <= tolerance;
	}

	/**
	 * Groups rings into polygons, each followed by its holes. A ring that's inside of another
	 * is a hole, unless that is itself inside of a hole.
	 */
	static List<List<Ring>> polygons(List<Ring> rings) {
		final int n = rings.size();
		final List<List<Ring>> polygons = new ArrayList<>();
		final int[] depths = new int[n];
		final int[] parents = new int[n];
		for (int i = 0; i < n; i++) {
			parents[i] = -1;
			double least = Double.MAX_VALUE;
			for (int j = 0; j < n; j++) {
				final Ring ring = rings.get(i);
				if (i != j && (rings.get(j).winding(ring.x[0], ring.y[0]) & 1) != 0) {
					depths[i]++;
					final double area = Math.abs(rings.get(j).area());
					if (area < least) {
						least = area;
						parents[i] = j;
					}
				}
			}
		}
		final List<List<Ring>> byRing = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			final List<Ring> polygon = new ArrayList<>();
			polygon.add(rings.get(i));
			byRing.add(polygon);
			if (depths[i] % 2 == 0) {
				polygons.add(polygon);
			}
		}
		for (int i = 0; i < n; i++) {
			if (depths[i] % 2 == 1) {
				byRing.get(parents[i]).add(rings.get(i));
			}
		}
		return polygons;
	}
}
