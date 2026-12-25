package com.github.micycle1.brush;

import java.util.function.Consumer;

import processing.core.PApplet;
import processing.core.PConstants;
import processing.core.PGraphics;
import processing.core.PImage;

/** The image that a stamp brush repeats, as the amount of ink (0 to 1) at each pixel of a square. */
final class Tip {

	private static final int PIXELS_PER_UNIT = 5;
	private static final int REACH = 50;

	private final int size;
	private final float[] ink;
	/** The tip at half the size, for drawing it smaller; null if this is small enough. */
	private final Tip half;

	private Tip(int size, float[] ink) {
		this.size = size;
		this.ink = ink;
		half = size > 2 ? halved() : null;
	}

	static Tip of(PImage image) {
		image.loadPixels();
		final int width = image.pixelWidth;
		final int height = image.pixelHeight;
		if (width < 1 || height < 1) {
			throw new IllegalArgumentException("The image for the brush hasn't loaded.");
		}
		final int size = Math.max(width, height);
		final float[] ink = new float[size * size];
		final int left = (size - width) / 2;
		final int top = (size - height) / 2;
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				ink[(top + y) * size + left + x] = ink(image.pixels[y * width + x], image.format);
			}
		}
		return new Tip(size, ink);
	}

	private static float ink(int argb, int format) {
		if (format == PConstants.ALPHA) {
			return (argb & 0xff) / 255f;
		}
		final float alpha = format == PConstants.RGB ? 1 : (argb >>> 24) / 255f;
		return (255 - ((argb >> 16 & 0xff) + (argb >> 8 & 0xff) + (argb & 0xff)) / 3f) / 255f * alpha;
	}

	/** Draws a brush's tip, and sets the brush's weight to its size. */
	static Tip draw(PApplet sketch, Consumer<PGraphics> drawing, BrushParams params) {
		final int size = 2 * REACH * PIXELS_PER_UNIT;
		final PGraphics g = sketch.createGraphics(size, size, PConstants.JAVA2D);
		g.beginDraw();
		g.background(255);
		g.translate(size / 2f, size / 2f);
		g.scale(PIXELS_PER_UNIT);
		g.noStroke();
		g.fill(0);
		drawing.accept(g);
		g.endDraw();
		g.loadPixels();

		// Crop it to the smallest square around the origin
		final int width = g.pixelWidth;
		final double centre = width / 2d;
		double reach = 0;
		for (int i = 0; i < width * width; i++) {
			if (ink(g.pixels[i], PConstants.ARGB) > 0.01) {
				reach = Math.max(reach, Math.max(Math.abs(i % width + 0.5 - centre), Math.abs(i / width + 0.5 - centre)));
			}
		}
		final int half = (int) Math.min(centre, Math.ceil(reach + 1));
		params.weight = reach > 0 ? 2d * half / PIXELS_PER_UNIT * size / width : 0;
		final int offset = (int) centre - half;
		final float[] ink = new float[4 * half * half];
		for (int y = 0; y < 2 * half; y++) {
			for (int x = 0; x < 2 * half; x++) {
				ink[y * 2 * half + x] = ink(g.pixels[(y + offset) * width + x + offset], PConstants.ARGB);
			}
		}
		g.dispose();
		return new Tip(2 * half, ink);
	}

	private Tip halved() {
		final int smaller = (size + 1) / 2;
		final float[] halved = new float[smaller * smaller];
		for (int y = 0; y < smaller; y++) {
			for (int x = 0; x < smaller; x++) {
				final int x0 = 2 * x, y0 = 2 * y;
				halved[y * smaller + x] = (pixel(x0, y0) + pixel(x0 + 1, y0) + pixel(x0, y0 + 1) + pixel(x0 + 1, y0 + 1)) / 4;
			}
		}
		return new Tip(smaller, halved);
	}

	private float pixel(int x, int y) {
		return ink[Math.min(Math.max(y, 0), size - 1) * size + Math.min(Math.max(x, 0), size - 1)];
	}

	/** Returns the version of this that is best for drawing at a size in pixels. */
	Tip forSize(double pixels) {
		Tip tip = this;
		while (tip.half != null && tip.size > pixels * 1.5) {
			tip = tip.half;
		}
		return tip;
	}

	/** The ink at a point, where the square is from 0 to 1. */
	float at(float u, float v) {
		final float x = u * size - 0.5f;
		final float y = v * size - 0.5f;
		final int ix = Noise.floor(x);
		final int iy = Noise.floor(y);
		final float fx = x - ix;
		final float top = pixel(ix, iy) + (pixel(ix + 1, iy) - pixel(ix, iy)) * fx;
		final float bottom = pixel(ix, iy + 1) + (pixel(ix + 1, iy + 1) - pixel(ix, iy + 1)) * fx;
		return top + (bottom - top) * (y - iy);
	}
}
