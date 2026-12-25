package com.github.micycle1.brush;

import processing.awt.PGraphicsJava2D;
import processing.core.PApplet;
import processing.core.PGraphics;

/** A sketch without a window. */
final class Headless {

	static final int PAPER = 0xfffffcf0;

	private Headless() {
	}

	static PApplet sketch(int width, int height) {
		final PApplet sketch = new PApplet();
		sketch.g = graphics(sketch, width, height, 1);
		sketch.g.beginDraw();
		sketch.g.background(PAPER);
		sketch.width = width;
		sketch.height = height;
		return sketch;
	}

	static PGraphics graphics(PApplet sketch, int width, int height, int density) {
		final PGraphics g = new PGraphicsJava2D();
		g.setParent(sketch);
		g.setPrimary(false);
		g.pixelDensity = density;
		g.setSize(width, height);
		return g;
	}

	/** Returns a brush with a fixed seed, and no stroke. */
	static Brush brush(PApplet sketch) {
		final Brush brush = new Brush(sketch);
		brush.scaleBrushes(3);
		brush.seed(7);
		brush.noiseSeed(7);
		brush.noStroke();
		return brush;
	}

	/** Returns the pixels of a sketch once everything is drawn. */
	static int[] pixels(PApplet sketch, Brush brush) {
		brush.flush();
		sketch.g.loadPixels();
		return sketch.g.pixels.clone();
	}

	static int count(int[] pixels, int width, int x0, int y0, int x1, int y1, int background) {
		int changed = 0;
		for (int y = y0; y < y1; y++) {
			for (int x = x0; x < x1; x++) {
				if (pixels[y * width + x] != background) {
					changed++;
				}
			}
		}
		return changed;
	}

}
