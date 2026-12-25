package com.github.micycle1.brush;

import java.util.ArrayList;
import java.util.List;

import processing.core.PApplet;
import processing.core.PFont;
import processing.core.PGraphics;
import processing.core.PImage;
import processing.core.PShape;

/**
 * Opens a real window with each renderer in turn, to check that brushes are drawn in the
 * right place and order by all of them. Run it by hand. The arguments are the renderer
 * (JAVA2D, FX2D, P2D or P3D), a pixel density, and a file to save the picture to. FX2D also
 * needs Processing's JavaFX library on the classpath.
 */
public class WindowCheck extends PApplet {

	private static String renderer, file;
	private static int density;
	private static int failures;

	private Brush brush;

	public static void main(String[] args) {
		renderer = switch (args[0]) {
			case "FX2D" -> FX2D;
			case "P2D" -> P2D;
			case "P3D" -> P3D;
			default -> JAVA2D;
		};
		density = Integer.parseInt(args[1]);
		file = args[2];
		final Thread watchdog = new Thread(() -> {
			try {
				Thread.sleep(40000);
			} catch (InterruptedException e) {
				return;
			}
			System.out.println("FAIL  timed out");
			Runtime.getRuntime().halt(2);
		});
		watchdog.setDaemon(true);
		watchdog.start();
		PApplet.main(WindowCheck.class);
	}

	@Override
	public void settings() {
		size(600, 600, renderer);
		pixelDensity(density);
	}

	@Override
	public void setup() {
		background(255, 252, 240);
		brush = new Brush(this);
		brush.seed(3);
		brush.noiseSeed(3);
		brush.scaleBrushes(3);
		// Left for the first draw() to flush
		brush.noStroke();
		brush.wash(color(0, 120, 255), 255);
		brush.rect(10, 10, 40, 40);
		brush.noWash();
	}

	@Override
	public void draw() {
		// P2D and P3D lose what is drawn before the third frame, with or without brushes
		if (frameCount == 3) {
			picture();
		} else if (frameCount == 6) {
			check();
			save(file);
			System.out.println((failures == 0 ? "ok    " : "FAIL  ") + g.getClass().getSimpleName() + " density " + pixelDensity);
			System.out.flush();
			Runtime.getRuntime().halt(failures == 0 ? 0 : 1);
		}
	}

	private void picture() {
		final long start = System.nanoTime();
		// P2D and P3D also lose what was drawn before a createGraphics()
		final PGraphics layer = createGraphics(100, 40, renderer);
		layer.beginDraw();
		brush.target(layer);
		brush.noStroke();
		brush.wash(color(0, 0, 0), 128);
		brush.rect(30, 0, 70, 40);
		brush.flush();
		layer.endDraw();
		brush.target();
		if (g.isGL()) {
			background(255, 252, 240);
			brush.wash(color(0, 120, 255), 255);
			brush.rect(10, 10, 40, 40);
		}
		// Under, then over, something drawn by Processing
		brush.wash(color(255, 0, 0), 255);
		brush.rect(60, 10, 40, 40);
		brush.flush();
		noStroke();
		fill(0, 200, 0);
		rect(80, 10, 40, 40);
		brush.rect(100, 10, 40, 40);
		brush.noWash();

		// With transformations
		pushMatrix();
		translate(300, 30);
		rotate(HALF_PI);
		scale(2, 1);
		brush.wash(color(255, 0, 255), 255);
		brush.rect(-10, -10, 20, 20);
		brush.noWash();
		popMatrix();

		// Offscreen, then on top of something
		fill(0, 200, 0);
		rect(450, 10, 60, 40);
		brush.noWash();
		brush.flush();
		image(layer, 420, 10);

		// Images and text, between brushes
		brush.wash(color(255, 0, 0), 255);
		brush.rect(150, 10, 40, 40);
		brush.flush();
		final PImage blue = createImage(20, 20, RGB);
		java.util.Arrays.fill(blue.pixels, color(0, 0, 255));
		blue.updatePixels();
		image(blue, 160, 20);
		textSize(60);
		fill(0);
		text("\u25a0", 200, 50);
		brush.wash(color(0, 200, 0), 255);
		brush.rect(180, 10, 5, 40);
		brush.noWash();

		// PShapes, which P2D and P3D draw differently, and pixels that the sketch has loaded
		final PShape square = createShape(RECT, 0, 0, 40, 40);
		square.setFill(color(0, 200, 0));
		brush.flush();
		shape(square, 540, 10);
		final int green = get(560, 30);
		if (green(green) < 190 || red(green) > 10) {
			fail("a PShape after a flush is " + hex(green));
		}
		brush.wash(color(0, 0, 255), 255);
		brush.rect(550, 20, 10, 10);
		brush.flush();
		loadPixels();
		shape(square, 540, 55);
		brush.wash(color(255, 0, 0), 255);
		brush.rect(550, 65, 10, 10);
		brush.noWash();

		// Something of everything
		brush.fill(color(252, 211, 0), 120);
		brush.fillBleed(0.2);
		brush.circle(150, 180, 160);
		brush.fill(color(0, 60, 180), 110);
		brush.circle(230, 220, 150);
		brush.noFill();
		brush.field("curved");
		final String[] box = brush.box();
		for (int i = 0; i < box.length; i++) {
			brush.set(box[i], color(20, 30, 90), 1);
			brush.flowLine(340, 80 + i * 20, 220, 0);
		}
		brush.noField();
		brush.set("HB", color(0), 1);
		brush.hatch(6, QUARTER_PI);
		brush.rect(340, 330, 100, 100);
		brush.noHatch();
		brush.mass("charcoal", color(200, 60, 20));
		brush.noStroke();
		brush.rect(470, 330, 100, 100);
		brush.noMass();

		final PFont font = createFont("Georgia Bold", 240);
		brush.set("cpencil", color(120, 20, 20), 1);
		brush.fill(color(230, 60, 40), 140);
		brush.fillBleed(0.05);
		brush.shape(font.getShape('B'), 30, 540);
		brush.noStroke();
		brush.fill(color(30, 120, 90), 140);
		brush.shape(font.getShape('g'), 190, 520);
		brush.noFill();
		brush.set("marker", color(255, 120, 0), 4);
		final float[][] points = new float[12][];
		for (int i = 0; i < points.length; i++) {
			points[i] = new float[] { 340 + i * 20, 500 + 40 * sin(i), 0.4f + 0.1f * i };
		}
		brush.spline(points, 0.8);
		brush.flush();
		System.out.printf("      drawn in %.0f ms%n", (System.nanoTime() - start) / 1e6);
	}

	private void check() {
		loadPixels();
		near("wash in setup", 30, 30, 0, 120, 255);
		near("wash", 70, 30, 255, 0, 0);
		near("Processing over a wash", 90, 30, 0, 200, 0);
		near("wash over Processing", 110, 30, 255, 0, 0);
		near("transformed wash", 300, 47, 255, 0, 255);
		near("beside the transformed wash", 300, 55, 255, 252, 240);
		near("beside the transformed wash", 314, 30, 255, 252, 240);
		near("transparent part of a layer", 455 - 40, 30, 255, 252, 240);
		near("no layer", 505 + 30, 30, 255, 252, 240);
		final int c = pixels[(30 * pixelDensity) * pixelWidth + 480 * pixelDensity];
		if (green(c) > 150 || green(c) < 40) {
			fail("translucent layer over green is " + hex(c));
		}
		near("PShape under a wash", 543, 13, 0, 200, 0);
		near("wash over a PShape", 555, 25, 0, 0, 255);
		near("PShape after loadPixels()", 543, 58, 0, 200, 0);
		near("wash over that", 555, 70, 255, 0, 0);
		near("image over a wash", 170, 30, 0, 0, 255);
		near("wash around an image", 155, 30, 255, 0, 0);
		int inked = 0;
		for (int i = 0; i < pixels.length; i++) {
			if (brightness(pixels[i]) < 200) {
				inked++;
			}
		}
		if (inked < pixels.length / 50) {
			fail("only " + inked + " pixels were drawn");
		}
	}

	private void near(String what, int x, int y, int r, int g, int b) {
		final int c = pixels[(y * pixelDensity) * pixelWidth + x * pixelDensity];
		final List<Float> off = new ArrayList<>(List.of(abs(red(c) - r), abs(green(c) - g), abs(blue(c) - b)));
		if (off.stream().anyMatch(d -> d > 12)) {
			fail(what + " at " + x + ", " + y + " is " + hex(c) + ", not " + hex(color(r, g, b)));
		}
	}

	private static void fail(String message) {
		failures++;
		System.out.println("FAIL  " + message);
	}
}
