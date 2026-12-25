package com.github.micycle1.brush;

import static com.github.micycle1.brush.Headless.PAPER;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;

import org.junit.Before;
import org.junit.Test;

import processing.core.PApplet;
import processing.core.PConstants;
import processing.core.PGraphics;
import processing.core.PShape;
import processing.core.PShapeSVG;
import processing.data.XML;

/** Compares where shapes are with where Processing draws them. */
public class ShapeTest {

	private static final int SIZE = 400;
	private static final int RED = 0xffff0000;

	private PApplet sketch;
	private Brush brush;

	@Before
	public void start() {
		sketch = Headless.sketch(SIZE, SIZE);
		brush = Headless.brush(sketch);
		brush.wash(RED, 255);
		sketch.noStroke();
		sketch.fill(RED);
	}

	/** Returns the edges of what was drawn, and how many pixels it has. */
	private int[] drawn() {
		final int[] pixels = Headless.pixels(sketch, brush);
		final int[] found = { SIZE, SIZE, -1, -1, 0 };
		for (int i = 0; i < pixels.length; i++) {
			if ((pixels[i] >> 8 & 0xff) < 128) {
				found[0] = Math.min(found[0], i % SIZE);
				found[1] = Math.min(found[1], i / SIZE);
				found[2] = Math.max(found[2], i % SIZE);
				found[3] = Math.max(found[3], i / SIZE);
				found[4]++;
			}
		}
		sketch.background(PAPER);
		return found;
	}

	private void sameAsProcessing(String what, Runnable processing, Runnable brushes) {
		sketch.background(PAPER);
		processing.run();
		final int[] expected = drawn();
		brushes.run();
		final int[] actual = drawn();
		final String message = what + ": " + Arrays.toString(expected) + ", but was " + Arrays.toString(actual);
		assertTrue(message, expected[4] > 0);
		for (int i = 0; i < 4; i++) {
			assertEquals(message, expected[i], actual[i], 1);
		}
		// Pixels that are partly covered are a little darker than Processing's
		assertEquals(message, expected[4], actual[4], expected[2] - expected[0] + expected[3] - expected[1]);
	}

	private void sameAsProcessing(String what, PShape shape) {
		sameAsProcessing(what, () -> sketch.shape(shape, 10, 20), () -> brush.shape(shape, 10, 20));
	}

	@Test
	public void primitives() {
		sketch.g.beginDraw();
		for (int mode : new int[] { PConstants.CORNER, PConstants.CORNERS, PConstants.CENTER, PConstants.RADIUS }) {
			sketch.rectMode(mode);
			sketch.ellipseMode(mode);
			sameAsProcessing("rectangle in mode " + mode, sketch.createShape(PConstants.RECT, 100, 110, 160, 150));
			sameAsProcessing("ellipse in mode " + mode, sketch.createShape(PConstants.ELLIPSE, 100, 110, 160, 150));
			sameAsProcessing("round corners in mode " + mode, sketch.createShape(PConstants.RECT, 100, 110, 160, 150, 20));
			sameAsProcessing("round corners in mode " + mode, sketch.createShape(PConstants.RECT, 100, 110, 160, 150, 0, 10, 20, 90));
		}
	}

	@Test
	public void transformationsInShapes() {
		final PShape group = sketch.createShape(PConstants.GROUP);
		final PShape child = sketch.createShape(PConstants.RECT, 0, 0, 50, 30);
		child.translate(100, 50);
		child.rotate(0.5f);
		group.addChild(child);
		group.addChild(sketch.createShape(PConstants.RECT, 0, 0, 20, 20));
		group.scale(1.5f, 2);
		sameAsProcessing("group", group);
	}

	@Test
	public void svgs() throws Exception {
		sameAsProcessing("viewBox", svg("width='300' height='300' viewBox='0 0 30 30'", "<rect x='10' y='10' width='10' height='5'/>"));
		sameAsProcessing("group", svg("width='300' height='300'",
				"<g transform='translate(100,50) scale(2)'><circle cx='20' cy='20' r='15'/><path transform='rotate(20)' d='M30 30h40v20z'/></g>"));
	}

	private static PShape svg(String attributes, String content) throws Exception {
		return new PShapeSVG(XML.parse("<svg xmlns='http://www.w3.org/2000/svg' " + attributes + ">" + content + "</svg>"));
	}

	@Test
	public void circlesAreRound() {
		for (float scale : new float[] { 1, 5, 20, 200 }) {
			sketch.pushMatrix();
			sketch.scale(scale);
			final float x = 200 / scale;
			sameAsProcessing("circle at scale " + scale, () -> sketch.circle(x, x, x), () -> brush.circle(x, x, x));
			sameAsProcessing("ellipse at scale " + scale, () -> sketch.ellipse(x, x, x, x / 2), () -> brush.ellipse(x, x, x, x / 2));
			sketch.popMatrix();
		}
		for (int size : new int[] { 6, 12, 30 }) {
			sameAsProcessing("circle of " + size, () -> sketch.circle(200, 200, size), () -> brush.circle(200, 200, size));
		}
		// Watercolour spreads, but not into a square
		brush.noWash();
		brush.fill(RED, 255);
		for (float scale : new float[] { 1, 20 }) {
			sketch.pushMatrix();
			sketch.scale(scale);
			brush.circle(200 / scale, 200 / scale, 30 / scale);
			sketch.popMatrix();
			final int[] pixels = Headless.pixels(sketch, brush);
			int painted = 0;
			for (int pixel : pixels) {
				painted += (pixel >> 8 & 0xff) < 230 ? 1 : 0;
			}
			assertTrue("only " + painted, painted > 0.9 * Math.PI * 15 * 15);
			sketch.background(PAPER);
		}
	}

	@Test
	public void smallCoordinates() {
		sketch.scale(200);
		sameAsProcessing("triangle", () -> sketch.triangle(0.1f, 0.1f, 1, 0.1f, 0.3f, 0.5f), () -> {
			brush.beginShape();
			brush.vertex(0.1, 0.1);
			brush.vertex(1, 0.1);
			brush.vertex(0.3, 0.5);
			brush.endShape();
		});
		brush.beginShape(1);
		brush.vertex(0.2, 0.2);
		brush.vertex(1.8, 0.2);
		brush.vertex(1.8, 1.8);
		brush.endShape(PConstants.CLOSE);
		assertEquals("the corner is round", PAPER, Headless.pixels(sketch, brush)[45 * SIZE + 355]);
	}

	@Test
	public void circlesAndArcsInEveryMode() {
		brush.set("marker", RED, 3);
		sketch.stroke(RED);
		sketch.noFill();
		for (int mode : new int[] { PConstants.CORNER, PConstants.CORNERS, PConstants.CENTER, PConstants.RADIUS }) {
			sketch.ellipseMode(mode);
			brush.noWash();
			final int size = mode == PConstants.CORNERS ? 250 : 100;
			brush.arc(150, 150, size, 0, 3);
			final int[] arc = inked();
			sketch.strokeWeight(20);
			sketch.arc(150, 150, size, size, 0, 3);
			final int[] expected = inked();
			for (int i = 0; i < 4; i++) {
				assertEquals("arc in mode " + mode + ", " + Arrays.toString(expected) + ", but was " + Arrays.toString(arc), expected[i], arc[i], 5);
			}
		}
	}

	private int[] inked() {
		final int[] pixels = Headless.pixels(sketch, brush);
		final int[] found = { SIZE, SIZE, -1, -1 };
		for (int i = 0; i < pixels.length; i++) {
			if (pixels[i] != PAPER) {
				found[0] = Math.min(found[0], i % SIZE);
				found[1] = Math.min(found[1], i / SIZE);
				found[2] = Math.max(found[2], i % SIZE);
				found[3] = Math.max(found[3], i / SIZE);
			}
		}
		sketch.background(PAPER);
		return found;
	}

	@Test
	public void fieldsBendShapesTogether() {
		brush.addField("turned", (x, y, t) -> 0.6f);
		brush.field("turned");
		final PShape square = sketch.createShape(PConstants.RECT, 0, 0, 100, 100);
		sameAsProcessing("bent shape", () -> {
			sketch.pushMatrix();
			sketch.translate(200, 100);
			sketch.rotate(0.6f);
			sketch.rect(0, 0, 100, 100);
			sketch.popMatrix();
		}, () -> brush.shape(square, 200, 100));
	}

	@Test
	public void detailedOutlinesKeepTheirCorners() {
		brush.noWash();
		brush.fill(RED, 200);
		final float[][] terrain = new float[803][];
		for (int i = 0; i <= 800; i++) {
			terrain[i] = new float[] { 50 + i * 300 / 800f, 150 + 10 * PApplet.sin(i * 0.05f) };
		}
		terrain[801] = new float[] { 350, 350 };
		terrain[802] = new float[] { 50, 350 };
		for (int seed = 0; seed < 5; seed++) {
			brush.seed(seed);
			brush.polygon(terrain);
			final int[] pixels = Headless.pixels(sketch, brush);
			assertTrue(pixels[335 * SIZE + 335] != PAPER);
			assertTrue(pixels[335 * SIZE + 65] != PAPER);
			sketch.background(PAPER);
		}
	}

	@Test
	public void inwardsBleedStaysInside() {
		brush.noWash();
		brush.fill(RED, 200);
		brush.fillBleed(1, true);
		brush.circle(200, 200, 150);
		final int[] found = inked();
		assertTrue(Arrays.toString(found), found[0] > 110 && found[1] > 110 && found[2] < 290 && found[3] < 290);
	}

	@Test
	public void inwardsBleedDoesNotCrossGaps() {
		brush.noWash();
		brush.fill(RED, 200);
		brush.fillBleed(0.8, true);
		int leaked = 0;
		for (int seed = 0; seed < 20; seed++) {
			brush.seed(seed);
			brush.polygon(new float[][] { { 20, 20 }, { 80, 20 }, { 80, 140 }, { 120, 140 }, { 120, 20 }, { 180, 20 }, { 180, 180 }, { 20, 180 } });
			final int[] pixels = Headless.pixels(sketch, brush);
			leaked += Headless.count(pixels, SIZE, 87, 0, 113, 130, PAPER) > 200 ? 1 : 0;
			sketch.background(PAPER);
		}
		assertTrue(leaked + " of 20 leaked", leaked <= 2);
	}

	@Test
	public void holesAreClosedInOpenShapes() {
		final PShape shape = sketch.createShape();
		shape.beginShape();
		for (int[] v : new int[][] { { 20, 20 }, { 180, 20 }, { 180, 180 }, { 20, 180 } }) {
			shape.vertex(v[0], v[1]);
		}
		shape.beginContour();
		for (int[] v : new int[][] { { 70, 70 }, { 70, 130 }, { 130, 130 }, { 130, 70 } }) {
			shape.vertex(v[0], v[1]);
		}
		shape.endContour();
		shape.endShape();
		brush.noWash();
		brush.set("marker", RED, 1);
		brush.shape(shape);
		final int[] pixels = Headless.pixels(sketch, brush);
		assertTrue("the hole's last side", Headless.count(pixels, SIZE, 80, 65, 120, 75, PAPER) > 50);
		assertEquals("the shape's last side", 0, Headless.count(pixels, SIZE, 10, 40, 30, 160, PAPER));
	}

	@Test
	public void tinyViewBox() throws Exception {
		sameAsProcessing("tiny", svg("width='300' height='300' viewBox='0 0 0.001 0.001'",
				"<path d='M0.0002 0.0002C0.0009 0 0.0009 0.0009 0.0004 0.0008z'/>"));
	}

	@Test(timeout = 60000)
	public void faintSprayAndHugeCircle() {
		brush.noWash();
		brush.set("spray", RED, 1);
		brush.spline(new float[][] { { 0, 100, 0.005f }, { 380, 100, 0.005f }, { 380, 300, 0.005f } }, 0);
		brush.noStroke();
		brush.fill(RED, 100);
		brush.fillBleed(0.05);
		brush.circle(200, 200, 1e5);
		assertTrue(inked()[2] > 300);
	}

	@Test
	public void washHasNoEdgeAtTheEdgeOfTheCanvas() {
		brush.wash(0xff002185, 150);
		brush.rect(-20, -20, SIZE + 40, SIZE + 40);
		final int[] pixels = Headless.pixels(sketch, brush);
		final int[] even = new int[pixels.length];
		Arrays.fill(even, pixels[SIZE * 200 + 200]);
		assertArrayEquals(even, pixels);
	}

	@Test
	public void transparentColoursAreInvisible() {
		brush.wash(0x00ff0000);
		brush.rect(10, 10, 100, 100);
		brush.fill(0x00ff0000);
		brush.rect(10, 10, 100, 100);
		assertEquals(-1, inked()[2]);
	}

	@Test
	public void fieldsAreKeptWhenTheTargetChanges() {
		final PGraphics layer = Headless.graphics(sketch, 100, 100, 1);
		layer.beginDraw();
		brush.addField("clock", (x, y, t) -> t);
		for (String field : new String[] { "clock", "curved", "waves" }) {
			brush.field(field);
			brush.refreshField(1);
			final float angle = brush.fieldAngle(170, 130);
			brush.target(layer);
			if (field.equals("clock")) {
				assertEquals(1, brush.fieldAngle(20, 20), 1e-4);
			}
			brush.line(0, 0, 50, 50);
			brush.target();
			assertEquals(field, angle, brush.fieldAngle(170, 130), 0);
		}
	}

	@Test
	public void pressureStaysBetweenThatOfThePoints() {
		brush.noWash();
		brush.addField("none", (x, y, t) -> 0);
		brush.field("none");
		brush.add("flat", BrushParams.marker().weight(40).scatter(0).pressure(1, 1).endCaps(false));
		brush.set("flat", RED, 1);
		for (int i = 0; i < 16; i++) {
			final float x = 200 + i / 4f;
			brush.spline(new float[][] { { 100, 200, 1 }, { x, 200, 1 }, { x + 1, 200, 0.3f }, { 300, 200, 0.3f } }, 0);
			final int[] found = inked();
			assertTrue("" + (found[3] - found[1]), found[3] - found[1] <= 42);
		}
	}

	@Test
	public void repeatedPoints() {
		brush.noWash();
		brush.add("bar", BrushParams.stamp(g -> g.rect(-20, -2, 40, 4)).opacity(255).scatter(0).rotate(BrushParams.NATURAL));
		brush.set("bar", RED, 1);
		brush.spline(new float[][] { { 200, 100 }, { 200, 100 }, { 200, 300 } }, 0);
		final int[] found = inked();
		assertTrue("the first stamp points along the stroke", found[2] - found[0] < 12);
		brush.spline(new float[][] { { 100, 100 }, { 100, 100 }, { 100, 100 }, { 100, 100 } }, 1);
	}

	@Test
	public void nibsDontJump() {
		brush.noWash();
		brush.add("nib", BrushParams.marker().weight(30).scatter(3).nib(0, 0.1));
		brush.set("nib", RED, 1);
		final int[] widths = new int[3];
		for (int i = 0; i < 3; i++) {
			brush.seed(1);
			sketch.pushMatrix();
			if (i == 0) {
				brush.line(200, 50, 200, 350);
			} else {
				sketch.translate(200, 200);
				sketch.rotate(PConstants.HALF_PI);
				sketch.scale(1, i == 1 ? 1 : 1.001f);
				brush.line(-150, 0, 150, 0);
			}
			sketch.popMatrix();
			final int[] found = inked();
			widths[i] = found[2] - found[0];
		}
		assertTrue(widths[0] > 30);
		assertEquals(widths[0], widths[1], 1);
		assertEquals(widths[1], widths[2], 1);
	}

	@Test
	public void negativeLengths() {
		brush.noWash();
		brush.wiggle(0);
		brush.set("marker", RED, 2);
		brush.flowLine(200, 200, -100, 0);
		final int[] found = inked();
		assertTrue(found[0] < 105 && found[2] < 215);
		brush.arc(200, 200, -100, 0, 1);
	}

	@Test
	public void errorsDontChangeTheBrush() {
		brush.noWash();
		brush.addField("broken", (x, y, t) -> {
			throw new IllegalArgumentException("broken");
		});
		brush.field("broken");
		brush.set("marker", RED, 5);
		brush.hatch(10, 0);
		brush.hatchStyle("2B", 0, 1);
		assertThrows(IllegalArgumentException.class, () -> brush.polygon(new float[][] { { 0, 0 }, { 100, 0 }, { 0, 100 } }));
		brush.noHatch();
		brush.noField();
		brush.line(100, 200, 300, 200);
		assertTrue(inked()[3] > 203);
	}

	@Test
	public void greysCanBeDecimal() {
		brush.wash(127.6, 255);
		brush.rect(100, 100, 50, 50);
		assertEquals(0xff7f7f7f, Headless.pixels(sketch, brush)[120 * SIZE + 120]);
		brush.wash(200, 255); // an int
		brush.rect(100, 100, 50, 50);
		assertEquals(0xffc8c8c8, Headless.pixels(sketch, brush)[120 * SIZE + 120]);
	}

	@Test
	public void resizedTargetIsForgotten() {
		final PGraphics layer = Headless.graphics(sketch, SIZE, SIZE, 1);
		layer.beginDraw();
		brush.set("marker", RED, 1); // so that there is a mask for strokes too
		brush.rect(300, 300, 10, 10);
		brush.flush();
		brush.noStroke();
		brush.target(layer);
		brush.rect(100, 100, 50, 50);
		layer.setSize(200, 200);
		layer.beginDraw();
		brush.target();
		brush.wash(0xff0000ff, 255);
		brush.rect(300, 300, 10, 10);
		assertEquals(PAPER, Headless.pixels(sketch, brush)[120 * SIZE + 120]);
	}
}
