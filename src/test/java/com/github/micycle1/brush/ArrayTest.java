package com.github.micycle1.brush;

import static com.github.micycle1.brush.Headless.PAPER;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.junit.Test;

import processing.core.PApplet;
import processing.core.PConstants;
import processing.core.PShape;
import processing.core.PVector;

/** Hatching and shading several polygons as one. */
public class ArrayTest {

	private static final int SIZE = 400;
	private static final int BLUE = 0xff002185;
	private static final float[][] LEFT = square(40, 100, 200), RIGHT = square(160, 100, 200);
	private static final float[][] OUTER = square(50, 50, 300), INNER = square(150, 150, 100);

	private static float[][] square(float x, float y, float size) {
		return new float[][] { { x, y }, { x + size, y }, { x + size, y + size }, { x, y + size } };
	}

	private static float[][] reversed(float[][] points) {
		final float[][] reversed = new float[points.length][];
		for (int i = 0; i < points.length; i++) {
			reversed[i] = points[points.length - 1 - i];
		}
		return reversed;
	}

	private static int[] draw(Consumer<Brush> drawing) {
		final PApplet sketch = Headless.sketch(SIZE, SIZE);
		final Brush brush = Headless.brush(sketch);
		drawing.accept(brush);
		return Headless.pixels(sketch, brush);
	}

	private static int[] hatch(float[][][] polygons, boolean overlaps) {
		return draw(b -> {
			b.hatchStyle("rotring", BLUE, 1);
			b.hatch(8, 0.4);
			b.hatchArray(polygons, overlaps);
		});
	}

	private static int[] mass(float[][][] polygons, boolean overlaps, MassOptions options) {
		return draw(b -> {
			b.mass("HB", BLUE, options);
			b.massArray(polygons, overlaps);
		});
	}

	/** Returns what proportion of an area has been drawn on. */
	private static double covered(int[] pixels, int x0, int y0, int x1, int y1) {
		return (double) Headless.count(pixels, SIZE, x0, y0, x1, y1, PAPER) / ((x1 - x0) * (y1 - y0));
	}

	@Test
	public void oneIsTheSameAsAPolygon() {
		assertArrayEquals(draw(b -> {
			b.hatchStyle("HB", BLUE, 1);
			b.hatch(8, 0.4, 0.3, true, 0.5);
			b.polygon(LEFT);
		}), draw(b -> {
			b.hatchStyle("HB", BLUE, 1);
			b.hatch(8, 0.4, 0.3, true, 0.5);
			b.hatchArray(new float[][][] { LEFT });
		}));
		for (MassOptions options : List.of(new MassOptions().outline(true), new MassOptions().scribble())) {
			assertArrayEquals(draw(b -> {
				b.mass("HB", BLUE, options);
				b.polygon(LEFT);
			}), mass(new float[][][] { LEFT }, false, options));
		}
	}

	@Test
	public void linesContinueAcrossPolygons() {
		// Two parts of a rectangle have the same lines as the rectangle, apart from in the gap
		final double angle = 0.3;
		final Ring whole = Ring.of(new float[][] { { 0, 0 }, { 300, 0 }, { 300, 100 }, { 0, 100 } });
		final List<Ring> parts = List.of(Ring.of(new float[][] { { 0, 0 }, { 100, 0 }, { 100, 100 }, { 0, 100 } }),
				Ring.of(new float[][] { { 200, 0 }, { 300, 0 }, { 300, 100 }, { 200, 100 } }));
		final List<Double> expected = offsets(Hatching.lines(List.of(whole), false, 10, angle, 0, false, 0, new Rng("1")), angle);
		final List<Double> actual = offsets(Hatching.lines(parts, false, 10, angle, 0, false, 0, new Rng("1")), angle);
		assertTrue(actual.size() > 20);
		for (double offset : actual) {
			assertTrue("no line at " + offset, expected.stream().anyMatch(e -> Math.abs(e - offset) < 1e-6));
		}
	}

	private static List<Double> offsets(List<Hatching.Line> lines, double angle) {
		final List<Double> offsets = new ArrayList<>();
		for (Hatching.Line line : lines) {
			offsets.add(line.y1() * Math.cos(angle) - line.x1() * Math.sin(angle));
		}
		return offsets;
	}

	@Test
	public void touchingPolygonsAreHatchedAsOne() {
		// They share an edge, that's crossed at slightly different places because of rounding
		final Ring left = Ring.of(new float[][] { { 50, 50 }, { 200, 50 }, { 200, 350 }, { 50, 350 } });
		final Ring right = Ring.of(new float[][] { { 200, 50 }, { 350, 50 }, { 350, 350 }, { 200, 350 } });
		final Ring whole = Ring.of(square(50, 50, 300));
		for (double angle : new double[] { 0, 0.3, -0.7, 1.2 }) {
			final List<Hatching.Line> expected = Hatching.lines(List.of(whole), true, 12, angle, 0, false, 0, new Rng("1"));
			for (List<Ring> parts : List.of(List.of(left, right), List.of(right, left))) {
				final List<Hatching.Line> actual = Hatching.lines(parts, true, 12, angle, 0, false, 0, new Rng("1"));
				assertEquals("angle " + angle, expected.size(), actual.size());
				for (int i = 0; i < actual.size(); i++) {
					assertEquals(expected.get(i).x1(), actual.get(i).x1(), 1e-3);
					assertEquals(expected.get(i).x2(), actual.get(i).x2(), 1e-3);
				}
			}
		}
	}

	@Test
	public void noSpecksAlongSharedEdges() {
		for (double angle = -1.5; angle < 1.5; angle += 0.01) {
			for (Hatching.Line line : Hatching.lines(
					List.of(Ring.of(OUTER), Ring.of(new float[][] { { 200, 130 }, { 350, 130 }, { 350, 270 }, { 200, 270 } })), false, 12,
					angle, 0, false, 0, new Rng("1"))) {
				final boolean onSharedEdge = Math.min(line.x1(), line.x2()) > 349.99 && line.y1() > 131 && line.y1() < 269;
				assertTrue("angle " + angle, !onSharedEdge);
			}
		}
	}

	@Test
	public void overlapsAreEmptyByDefault() {
		final float[][][] both = { LEFT, RIGHT };
		final Consumer<Brush> style = b -> {
			b.hatchStyle("rotring", BLUE, 1);
			b.hatch(8, 0.4);
			b.mass("HB", BLUE);
		};
		final PShape group = group();
		for (Consumer<Brush> drawing : List.<Consumer<Brush>>of(b -> b.hatchArray(both), b -> b.hatchArray(lists(both)),
				b -> b.hatchArray(group))) {
			assertArrayEquals(hatch(both, false), draw(style.andThen(drawing)));
		}
		for (Consumer<Brush> drawing : List.<Consumer<Brush>>of(b -> b.massArray(both), b -> b.massArray(lists(both)),
				b -> b.massArray(group))) {
			assertArrayEquals(mass(both, false, new MassOptions()), draw(style.andThen(drawing)));
		}
	}

	@Test
	public void ellipsesGoTheSameWay() {
		assertArrayEquals(hatchEllipses(150, 200), hatchEllipses(350, -200));
	}

	/** Hatches two ellipses, the second of which has a corner and width. */
	private static int[] hatchEllipses(float x, float w) {
		final PApplet sketch = Headless.sketch(SIZE, SIZE);
		final PShape group = sketch.createShape(PConstants.GROUP);
		sketch.ellipseMode(PConstants.CORNER);
		group.addChild(sketch.createShape(PConstants.ELLIPSE, 50, 100, 200, 200));
		group.addChild(sketch.createShape(PConstants.ELLIPSE, x, 100, w, 200));
		final int[] pixels = draw(b -> {
			b.hatchStyle("rotring", BLUE, 1);
			b.hatch(8, 0.4);
			b.hatchArray(group, true);
		});
		assertTrue(covered(pixels, 180, 170, 220, 230) > 0.1);
		return pixels;
	}

	@Test
	public void overlaps() {
		final float[][][] both = { LEFT, RIGHT };
		for (Overlap test : List.<Overlap>of(ArrayTest::hatch, (p, o) -> mass(p, o, new MassOptions()),
				(p, o) -> mass(p, o, new MassOptions().scribble()))) {
			final int[] empty = test.draw(both, false), full = test.draw(both, true);
			for (int[] pixels : List.of(empty, full)) {
				assertTrue(covered(pixels, 50, 110, 150, 290) > 0.1);
				assertTrue(covered(pixels, 250, 110, 350, 290) > 0.1);
			}
			assertTrue(covered(empty, 175, 115, 225, 285) < 0.01);
			assertTrue(covered(full, 175, 115, 225, 285) > 0.1);
		}
	}

	private interface Overlap {
		int[] draw(float[][][] polygons, boolean overlaps);
	}

	@Test
	public void holes() {
		assertEquals(0, covered(hatch(new float[][][] { OUTER, INNER }, false), 160, 160, 240, 240), 0);
		assertTrue(covered(hatch(new float[][][] { OUTER, INNER }, true), 160, 160, 240, 240) > 0.1);
		// One that goes the other way is a hole even so
		final int[] pixels = hatch(new float[][][] { OUTER, reversed(INNER) }, true);
		assertEquals(0, covered(pixels, 160, 160, 240, 240), 0);
		assertTrue(covered(pixels, 60, 60, 140, 340) > 0.1);
		for (MassOptions options : List.of(new MassOptions(), new MassOptions().scribble())) {
			assertTrue(covered(mass(new float[][][] { OUTER, INNER }, true, options), 170, 170, 230, 230) > 0.1);
			assertTrue(covered(mass(new float[][][] { OUTER, reversed(INNER) }, true, options), 170, 170, 230, 230) < 0.01);
		}
	}

	@Test
	public void directionOnlyMattersWhereTheyOverlap() {
		final float[][] left = square(20, 100, 150), right = square(220, 100, 150);
		assertArrayEquals(hatch(new float[][][] { left, right }, true), hatch(new float[][][] { left, reversed(right) }, true));
	}

	@Test
	public void sameFromListsAndShapes() {
		final int[] expected = hatch(new float[][][] { LEFT, RIGHT }, true);
		final ArrayList<ArrayList<PVector>> lists = lists(new float[][][] { LEFT, RIGHT });
		assertArrayEquals(expected, draw(b -> {
			b.hatchStyle("rotring", BLUE, 1);
			b.hatch(8, 0.4);
			b.hatchArray(lists, true);
		}));
		final PShape group = group();
		assertArrayEquals(expected, draw(b -> {
			b.hatchStyle("rotring", BLUE, 1);
			b.hatch(8, 0.4);
			b.hatchArray(group, true);
		}));
		assertArrayEquals(mass(new float[][][] { LEFT, RIGHT }, true, new MassOptions()), draw(b -> {
			b.mass("HB", BLUE);
			b.massArray(group, true);
		}));
		assertArrayEquals(mass(new float[][][] { LEFT, RIGHT }, true, new MassOptions()), draw(b -> {
			b.mass("HB", BLUE);
			b.massArray(lists, true);
		}));
	}

	/** Returns polygons as the type that sketches have, instead of as the interface. */
	private static ArrayList<ArrayList<PVector>> lists(float[][][] polygons) {
		final ArrayList<ArrayList<PVector>> lists = new ArrayList<>();
		for (float[][] polygon : polygons) {
			final ArrayList<PVector> points = new ArrayList<>();
			for (float[] p : polygon) {
				points.add(new PVector(p[0], p[1]));
			}
			lists.add(points);
		}
		return lists;
	}

	/** Returns the two squares as a shape. */
	private static PShape group() {
		final PApplet sketch = Headless.sketch(SIZE, SIZE);
		final PShape group = sketch.createShape(PConstants.GROUP);
		group.addChild(sketch.createShape(PConstants.RECT, 40, 100, 200, 200));
		group.addChild(sketch.createShape(PConstants.RECT, 160, 100, 200, 200));
		return group;
	}

	@Test
	public void shapesAreBentByFields() {
		// On its own a shape is hatched in the same way as it is by shape()
		final PShape square = Headless.sketch(SIZE, SIZE).createShape(PConstants.RECT, 100, 100, 200, 200);
		final Consumer<Brush> style = b -> {
			b.field("curved");
			b.hatchStyle("rotring", BLUE, 1);
			b.hatch(8, 0.4);
		};
		assertArrayEquals(draw(style.andThen(b -> b.shape(square))), draw(style.andThen(b -> b.hatchArray(square))));
	}

	@Test
	public void nothingElseIsDrawnOrChanged() {
		final float[][] line = { { 20, 20 }, { 380, 30 } };
		final Consumer<Brush> after = b -> {
			b.seed(3);
			b.spline(line);
			b.polygon(square(300, 300, 50));
		};
		final int[] pixels = draw(b -> {
			b.set("HB", BLUE);
			b.fill(0xffff0000);
			b.wash(0xff00ff00);
			b.hatch(1000, 0);
			b.hatchArray(new float[][][] { OUTER });
		});
		// Only the one line that fits
		assertTrue(covered(pixels, 0, 0, SIZE, SIZE) < 0.02);
		assertArrayEquals(draw(b -> {
			b.set("HB", BLUE);
			after.accept(b);
		}), draw(b -> {
			b.set("HB", BLUE);
			b.hatch(8, 0);
			b.mass("marker", 0xffff0000);
			b.noHatch();
			b.noMass();
			// Far off the canvas
			b.hatchArray(new float[][][] { square(5000, 5000, 20) });
			b.massArray(new float[][][] { square(5000, 5000, 20) });
			after.accept(b);
		}));
	}

	@Test
	public void nothingToDraw() {
		final int[] pixels = draw(b -> {
			b.set("HB", BLUE);
			b.mass("HB", BLUE);
			b.hatchArray(new float[0][][]);
			b.massArray(new float[0][][]);
			b.hatchArray(new ArrayList<List<PVector>>());
			b.massArray(new ArrayList<List<PVector>>());
			b.hatchArray(new PShape(PConstants.GROUP));
			b.massArray(new PShape(PConstants.GROUP));
			b.massArray(new float[][][] { { { 5, 5 }, { 5, 5 }, { 5, 5 } } });
		});
		assertEquals(0, covered(pixels, 0, 0, SIZE, SIZE), 0);
	}

	@Test
	public void usefulErrors() {
		final Brush b = Headless.brush(Headless.sketch(SIZE, SIZE));
		assertThrows(IllegalStateException.class, () -> b.massArray(new float[][][] { LEFT }));
		assertThrows(IllegalArgumentException.class, () -> b.hatchArray(new float[][][] { LEFT, { { 0, 0 }, { 1, 1 } } }));
		assertThrows(IllegalArgumentException.class, () -> b.hatchArray(new float[][][] { LEFT, { { 0, 0 }, { 1, 1 }, { Float.NaN, 1 } } }));
	}
}
