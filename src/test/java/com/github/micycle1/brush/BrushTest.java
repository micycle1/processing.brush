package com.github.micycle1.brush;

import static com.github.micycle1.brush.Headless.PAPER;
import static com.github.micycle1.brush.Headless.count;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import org.junit.Before;
import org.junit.Test;

import processing.core.PApplet;
import processing.core.PConstants;
import processing.core.PGraphics;
import processing.core.PShape;
import processing.core.PVector;

public class BrushTest {

	private static final int SIZE = 300;
	private static final int RED = 0xffff0000, BLUE = 0xff0000ff;

	private PApplet sketch;
	private Brush brush;

	@Before
	public void start() {
		sketch = Headless.sketch(SIZE, SIZE);
		brush = Headless.brush(sketch);
	}

	private int[] pixels() {
		return Headless.pixels(sketch, brush);
	}

	private int at(int x, int y) {
		return pixels()[y * SIZE + x];
	}

	private int marks() {
		return count(pixels(), SIZE, 0, 0, SIZE, SIZE, PAPER);
	}

	private int marks(int x0, int y0, int x1, int y1) {
		return count(pixels(), SIZE, x0, y0, x1, y1, PAPER);
	}

	/** Draws the same thing with new brushes, each time on clean paper. */
	private int[] draw(long seed, Consumer<Brush> drawing) {
		final PApplet clean = Headless.sketch(SIZE, SIZE);
		final Brush b = Headless.brush(clean);
		b.seed(seed);
		drawing.accept(b);
		return Headless.pixels(clean, b);
	}

	// Randomness

	private static void everything(Brush b) {
		b.fill(0xff002185, 120);
		b.circle(100, 100, 100);
		b.noFill();
		b.field("curved");
		for (String name : b.box()) {
			b.set(name, RED, 1);
			b.line(20, 20, 280, 250);
		}
		b.hatch(8, 1, 0.3, true, 0.2);
		b.circle(200, 100, 80, 0.5);
		b.noHatch();
		b.mass("charcoal", BLUE);
		b.rect(50, 180, 80, 80);
	}

	@Test
	public void sameSeedDrawsTheSame() {
		assertArrayEquals(draw(5, BrushTest::everything), draw(5, BrushTest::everything));
	}

	// Names

	private static String[] names(Object[] values) {
		return Arrays.stream(values).map(Object::toString).toArray(String[]::new);
	}

	@Test
	public void enumsAreTheStandardBrushesAndFields() {
		assertArrayEquals(names(Brushes.values()), brush.box());
		assertArrayEquals(names(Fields.values()), brush.listFields());
	}

	@Test
	public void enumsDrawTheSameAsNames() {
		final int[] named = draw(5, b -> {
			b.field("waves");
			b.set("charcoal", RED, 2);
			b.hatchStyle("marker", BLUE, 1);
			b.hatch(8, 1);
			b.mass("pastel", BLUE, new MassOptions().strength(0.2));
			b.circle(150, 150, 150);
		});
		assertArrayEquals(named, draw(5, b -> {
			b.field(Fields.WAVES);
			b.set(Brushes.CHARCOAL, RED, 2);
			b.hatchStyle(Brushes.MARKER, BLUE, 1);
			b.hatch(8, 1);
			b.mass(Brushes.PASTEL, BLUE, new MassOptions().strength(0.2));
			b.circle(150, 150, 150);
		}));
	}

	@Test
	public void enumChoosesTheBrushThatReplacedTheStandardOne() {
		final Consumer<Brush> replace = b -> b.add("pen", BrushParams.marker().weight(20).opacity(50));
		final int[] named = draw(5, replace.andThen(b -> {
			b.set("pen", RED);
			b.line(20, 150, 280, 150);
		}));
		assertArrayEquals(named, draw(5, replace.andThen(b -> {
			b.set(Brushes.PEN, RED);
			b.line(20, 150, 280, 150);
		})));
	}

	@Test
	public void otherSeedDrawsSomethingElse() {
		assertFalse(Arrays.equals(draw(5, BrushTest::everything), draw(6, BrushTest::everything)));
	}

	// Strokes

	@Test
	public void everyBrushMakesAMark() {
		for (String name : brush.box()) {
			sketch.background(PAPER);
			brush.set(name, 0, 1);
			brush.line(50, 150, 250, 150);
			assertTrue(name, marks(50, 130, 250, 170) > 50);
			assertEquals(name, 0, marks(0, 0, SIZE, 100));
		}
	}

	@Test
	public void strokesAreOnByDefault() {
		final Brush fresh = new Brush(sketch);
		fresh.line(50, 150, 250, 150);
		final int marks = count(Headless.pixels(sketch, fresh), SIZE, 0, 0, SIZE, SIZE, PAPER);
		assertTrue("only " + marks, marks > 50);
	}

	@Test
	public void noStrokeDrawsNothing() {
		brush.line(50, 150, 250, 150);
		brush.circle(150, 150, 100);
		brush.arc(150, 150, 100, 0, 3);
		assertEquals(0, marks());
	}

	@Test
	public void clipConfinesStrokes() {
		brush.set("marker", 0, 5);
		brush.clip(100, 100, 200, 200);
		brush.line(10, 150, 290, 150);
		assertEquals(marks(), marks(100, 100, 200, 200));
		assertTrue(marks() > 500);
	}

	@Test
	public void angleIsClockwiseInRadians() {
		brush.set("marker", 0, 2);
		brush.flowLine(150, 150, 100, PConstants.HALF_PI);
		assertTrue(marks(140, 200, 160, 240) > 50);
		assertEquals(0, marks(0, 0, SIZE, 130));
	}

	@Test
	public void arcFollowsProcessing() {
		brush.set("marker", 0, 2);
		brush.arc(150, 150, 200, 0, PConstants.HALF_PI); // bottom right
		assertTrue(marks(150, 150, SIZE, SIZE) > 100);
		assertEquals(0, marks(0, 0, 130, SIZE));
		assertEquals(0, marks(0, 0, SIZE, 130));
	}

	@Test
	public void strokesOfOneColourBuildUpLessThanTwoColours() {
		brush.set("marker", 0xff808080, 10);
		brush.line(50, 150, 250, 150);
		brush.line(150, 50, 150, 250);
		assertTrue(sketch.brightness(at(150, 150)) <= sketch.brightness(at(80, 150)));
	}

	@Test
	public void beginStrokeAndSpline() {
		brush.set("marker", 0, 2);
		brush.beginStroke(50, 50);
		brush.move(0, 100, 1);
		brush.endStroke(0, 1);
		assertTrue(marks(50, 40, 150, 60) > 100);
		brush.spline(List.of(new PVector(50, 200), new PVector(150, 200), new PVector(250, 250)), 0.5);
		assertTrue(marks(50, 180, 250, 270) > 100);
	}

	@Test
	public void customBrushes() {
		brush.add("square", BrushParams.stamp(g -> g.rect(-4, -4, 8, 8)).spacing(1).opacity(200).pressure(1, 1));
		brush.set("square", RED, 1);
		brush.line(50, 150, 250, 150);
		assertTrue(marks(50, 140, 250, 160) > 200);
		assertTrue(Arrays.asList(brush.box()).contains("square"));
	}

	// Fills

	@Test
	public void washIsExact() {
		brush.wash(RED, 255);
		brush.rect(100, 100, 50, 50);
		assertEquals(RED, at(101, 101));
		assertEquals(RED, at(148, 148));
		assertEquals(PAPER, at(97, 120));
		assertEquals(PAPER, at(153, 120));
	}

	@Test
	public void rectModeAndEllipseMode() {
		brush.wash(RED, 255);
		sketch.rectMode(PConstants.CENTER);
		brush.rect(50, 50, 40, 40);
		assertEquals(RED, at(32, 32));
		sketch.ellipseMode(PConstants.CORNER);
		brush.circle(200, 200, 60);
		assertEquals(RED, at(230, 230));
		assertEquals(RED, at(255, 230));
		assertEquals(PAPER, at(190, 230));
		brush.ellipse(10, 200, 100, 20);
		assertEquals(RED, at(60, 210));
		assertEquals(PAPER, at(60, 230));
	}

	@Test
	public void mixesLikePaint() {
		brush.wash(0xff0060c0, 255);
		brush.rect(50, 50, 100, 100);
		brush.wash(0xfffcd300, 128);
		brush.rect(50, 50, 100, 100);
		final int c = at(100, 100);
		assertTrue("blue and yellow should be green, not " + PApplet.hex(c),
				sketch.green(c) > sketch.red(c) && sketch.green(c) > sketch.blue(c));
	}

	@Test
	public void watercolourFillsAndBleeds() {
		brush.fill(0xff002185, 150);
		brush.fillBleed(0.3);
		brush.circle(150, 150, 120);
		assertTrue(marks(120, 120, 180, 180) > 3500);
		assertTrue(marks() > Math.PI * 60 * 60);
		assertEquals(0, marks(0, 0, 40, 40));
	}

	@Test
	public void opacityOfColourIsUsed() {
		brush.wash(0x40ff0000);
		brush.rect(50, 50, 50, 50);
		brush.wash(0xc0ff0000);
		brush.rect(150, 50, 50, 50);
		assertTrue(sketch.green(at(75, 75)) > sketch.green(at(175, 75)) + 20);
	}

	@Test
	public void hatchStaysInside() {
		brush.hatch(8, PConstants.QUARTER_PI);
		brush.hatchStyle("rotring", 0, 1);
		brush.rect(100, 100, 100, 100);
		assertTrue(marks(100, 100, 200, 200) > 500);
		assertEquals(0, marks(0, 0, SIZE, 92));
		assertEquals(0, marks(208, 0, SIZE, SIZE));
	}

	@Test
	public void massCoversTheShape() {
		brush.mass("charcoal", 0);
		brush.rect(100, 100, 100, 100);
		assertTrue(marks(110, 110, 190, 190) > 3000);
		assertEquals(0, marks(0, 0, SIZE, 60));
	}

	@Test
	public void shapesHaveHoles() {
		final PShape shape = new PShape(sketch.g, PShape.PATH);
		shape.beginShape();
		for (int[] v : new int[][] { { 50, 50 }, { 250, 50 }, { 250, 250 }, { 50, 250 } }) {
			shape.vertex(v[0], v[1]);
		}
		shape.beginContour();
		for (int[] v : new int[][] { { 100, 100 }, { 100, 200 }, { 200, 200 }, { 200, 100 } }) {
			shape.vertex(v[0], v[1]);
		}
		shape.endContour();
		shape.endShape(PConstants.CLOSE);
		brush.wash(RED, 255);
		brush.shape(shape);
		assertEquals(RED, at(75, 150));
		assertEquals(PAPER, at(150, 150));
		sketch.background(PAPER);
		brush.noWash();
		brush.hatch(6, 0);
		brush.hatchStyle("rotring", 0, 1);
		brush.shape(shape, 10, 0);
		assertTrue(marks(60, 60, 105, 240) > 100);
		assertEquals(0, marks(120, 110, 200, 190));
	}

	// Canvas

	@Test
	public void followsTransformations() {
		sketch.translate(150, 150);
		sketch.rotate(PConstants.HALF_PI);
		brush.wash(RED, 255);
		brush.rect(20, 0, 100, 10); // now it goes down
		assertEquals(RED, at(145, 200));
		assertEquals(PAPER, at(200, 155));
	}

	@Test
	public void transparentLayersLookTheSame() {
		brush.wash(0xff3060a0, 100);
		sketch.background(255);
		brush.rect(10, 10, 50, 50);
		final int direct = at(30, 30);

		final PGraphics layer = Headless.graphics(sketch, SIZE, SIZE, 1);
		layer.beginDraw();
		brush.target(layer);
		brush.rect(10, 10, 50, 50);
		brush.flush();
		layer.endDraw();
		brush.target();
		layer.loadPixels();
		assertEquals(0, layer.pixels[100 * SIZE + 100]);
		final int alpha = layer.pixels[30 * SIZE + 30] >>> 24;
		assertTrue(alpha > 50 && alpha < 255);
		sketch.background(255);
		sketch.image(layer, 0, 0);
		final int layered = at(30, 30);
		for (int shift = 0; shift < 24; shift += 8) {
			assertEquals(direct >> shift & 0xff, layered >> shift & 0xff, 2);
		}
	}

	@Test
	public void pixelDensity() {
		final PGraphics layer = Headless.graphics(sketch, 100, 100, 2);
		layer.beginDraw();
		layer.background(255);
		brush.target(layer);
		brush.wash(RED, 255);
		brush.rect(20, 20, 40, 40);
		brush.flush();
		layer.endDraw();
		layer.loadPixels();
		assertEquals(200, layer.pixelWidth);
		assertEquals(RED, layer.pixels[42 * 200 + 42]);
		assertEquals(RED, layer.pixels[117 * 200 + 117]);
		assertEquals(-1, layer.pixels[36 * 200 + 36]);
		assertEquals(-1, layer.pixels[124 * 200 + 124]);
	}

	@Test
	public void drawsOffTheCanvas() {
		brush.set("charcoal", 0, 3);
		brush.fill(RED, 100);
		brush.wash(BLUE, 100);
		brush.hatch(10, 0.5);
		brush.circle(-500, -500, 200);
		assertEquals(0, marks());
		brush.circle(0, 0, 200);
		brush.line(-1000, 150, 1000, 150);
		brush.mass("2B", 0);
		brush.rect(250, 250, 200, 200);
		assertTrue(marks() > 1000);
	}

	@Test
	public void degenerateShapes() {
		brush.set("marker", 0, 1);
		brush.fill(RED, 100);
		brush.wash(BLUE, 100);
		brush.hatch(10, 0.5);
		brush.mass("2B", 0);
		brush.line(10, 10, 10, 10);
		brush.rect(10, 10, 0, 0);
		brush.rect(50, 50, 40, 0);
		brush.rect(100, 100, -40, -40);
		brush.circle(10, 10, 0);
		brush.circle(150, 150, 0.1);
		brush.ellipse(10, 10, 0, 30);
		brush.polygon(new float[][] { { 5, 5 }, { 5, 5 }, { 5, 5 } });
		brush.beginStroke(5, 5);
		brush.endStroke(0, 1);
		sketch.scale(0);
		brush.rect(10, 10, 50, 50);
		brush.line(10, 10, 100, 10);
		brush.flush();
	}

	@Test
	public void resizing() {
		brush.wash(RED, 255);
		brush.rect(10, 10, 20, 20);
		brush.flush();
		sketch.g.setSize(400, 200);
		sketch.g.beginDraw();
		sketch.g.background(PAPER);
		brush.rect(350, 10, 20, 20);
		assertEquals(RED, pixels()[20 * 400 + 360]);
	}

	@Test
	public void drawnInOrderWithOtherThings() {
		brush.wash(RED, 255);
		brush.rect(10, 10, 100, 100);
		brush.flush();
		sketch.fill(0, 255, 0);
		sketch.noStroke();
		sketch.rect(30, 30, 60, 60);
		brush.wash(BLUE, 255);
		brush.rect(50, 50, 20, 20);
		assertEquals(RED, at(20, 20));
		assertEquals(0xff00ff00, at(40, 40));
		assertEquals(BLUE, at(60, 60));
	}

	// State, fields and errors

	@Test
	public void pushAndPop() {
		brush.wash(RED, 255);
		brush.push();
		brush.noWash();
		brush.set("marker", 0, 9);
		brush.field("curved");
		brush.pop();
		brush.rect(100, 100, 50, 50);
		assertEquals(RED, at(125, 125));
		assertEquals(0, marks(0, 0, SIZE, 95));
		assertEquals(0, brush.fieldAngle(100, 100), 0);
	}

	@Test
	public void fields() {
		brush.addField("down", (x, y, t) -> PConstants.HALF_PI + t);
		brush.field("down");
		assertEquals(PConstants.HALF_PI, brush.fieldAngle(150, 150), 1e-3);
		brush.set("marker", 0, 2);
		brush.flowLine(150, 50, 100, 0);
		assertTrue(marks(140, 100, 160, 150) > 50);
		brush.refreshField(1);
		assertEquals(PConstants.HALF_PI + 1, brush.fieldAngle(150, 150), 1e-3);
		assertTrue(Arrays.asList(brush.listFields()).containsAll(List.of("hand", "curved", "seabed", "down")));
	}

	@Test
	public void usefulErrors() {
		assertTrue(assertThrows(IllegalArgumentException.class, () -> brush.pick("HBB")).getMessage().contains("charcoal"));
		assertTrue(assertThrows(IllegalArgumentException.class, () -> brush.field("curvy")).getMessage().contains("curved"));
		assertThrows(IllegalStateException.class, () -> brush.pop());
		assertThrows(IllegalStateException.class, () -> brush.vertex(1, 1));
		assertThrows(IllegalStateException.class, () -> brush.move(0, 1, 1));
		assertThrows(IllegalArgumentException.class, () -> brush.hatch(0, 1));
		assertThrows(IllegalArgumentException.class, () -> brush.scaleBrushes(0));
		brush.set("HB", 0, 1);
		assertThrows(IllegalArgumentException.class, () -> brush.line(0, 0, Double.NaN, 5));
		brush.line(10, 10, 100, 100);
		assertTrue(marks() > 20);
	}
}
