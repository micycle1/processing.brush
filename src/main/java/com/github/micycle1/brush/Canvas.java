package com.github.micycle1.brush;

import java.awt.image.BufferedImage;
import java.awt.image.DataBuffer;
import java.awt.image.WritableRaster;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import processing.awt.PGraphicsJava2D;
import processing.core.PGraphics;

/**
 * Access to the pixels of a drawing surface, whatever its renderer.
 */
class Canvas {

	final PGraphics g;
	final int width, height;

	/** The loaded pixels, as ARGB. */
	int[] pixels;
	/** Where the pixel (0, 0) is, or would be, in the array. */
	int origin;
	int stride;

	private Canvas(PGraphics g) {
		this.g = g;
		width = g.pixelWidth;
		height = g.pixelHeight;
	}

	static Canvas of(PGraphics g) {
		if (g instanceof PGraphicsJava2D && g.image instanceof BufferedImage image) {
			final WritableRaster raster = image.getRaster();
			if (raster.getTransferType() == DataBuffer.TYPE_INT) {
				return new Java2D(g, raster);
			}
		}
		return g.isGL() ? new Canvas(g) : new Resampled(g);
	}

	/** Makes the pixels of a region available. */
	void load(Rect region) {
		// Anything that's waiting to be drawn has to be in the pixels. Renderers can miss that
		// what they have loaded is out of date: FX2D after an image or text, P2D after a PShape.
		g.flush();
		g.setLoaded(false);
		g.loadPixels();
		if (g.pixels == null) {
			throw new IllegalStateException("Brushes can't draw with this renderer, as it has no pixels.");
		}
		pixels = g.pixels;
		stride = width;
	}

	/** Draws the region that was loaded, with any changes to it. */
	void store(Rect region) {
		g.updatePixels(region.x0, region.y0, region.width(), region.height());
		// If the sketch wants the pixels, it needs to get those with whatever is drawn next
		g.setLoaded(false);
	}

	/** The current transformation, from the sketch's coordinates to pixels. */
	static Affine transform(PGraphics g) {
		// Every renderer has these. The points are far apart as the results are floats.
		final float far = 1000;
		final double e = g.screenX(0, 0);
		final double f = g.screenY(0, 0);
		final Affine transform = new Affine((g.screenX(far, 0) - e) / far, (g.screenY(far, 0) - f) / far,
				(g.screenX(0, far) - e) / far, (g.screenY(0, far) - f) / far, e, f);
		// In Java2D the pixel density is already part of it
		return g instanceof PGraphicsJava2D ? transform : transform.scaled(g.pixelDensity);
	}

	/** Reads and writes only the region needed, where the other way copies everything. */
	private static final class Java2D extends Canvas {

		private final WritableRaster raster;

		Java2D(PGraphics g, WritableRaster raster) {
			super(g);
			this.raster = raster;
		}

		@Override
		void load(Rect region) {
			final int size = region.width() * region.height();
			if (pixels == null || pixels.length < size) {
				pixels = new int[size];
			}
			stride = region.width();
			origin = -region.y0 * stride - region.x0;
			raster.getDataElements(region.x0, region.y0, region.width(), region.height(), pixels);
			if (raster.getNumBands() == 3) {
				for (int i = 0; i < size; i++) {
					pixels[i] |= 0xff000000;
				}
			}
		}

		@Override
		void store(Rect region) {
			raster.setDataElements(region.x0, region.y0, region.width(), region.height(), pixels);
			g.setModified();
		}
	}

	/**
	 * For FX2D. If the display is scaled, by 150% for example, its canvas has a different
	 * number of pixels than the sketch. Then reading or writing pixels resamples them, and
	 * they'd get more blurred with each change of colour. So this remembers what it wrote,
	 * and what that looked like when read again. If a pixel still looks like that, nothing
	 * else was drawn there, and it uses what was written.
	 */
	private static final class Resampled extends Canvas {

		private static final class Memory {
			int width;
			int[] written = {};
			int[] read = {};
		}

		private static final Map<PGraphics, Memory> MEMORIES = Collections.synchronizedMap(new WeakHashMap<>());

		private final Memory memory;

		Resampled(PGraphics g) {
			super(g);
			memory = MEMORIES.computeIfAbsent(g, key -> new Memory());
		}

		@Override
		void load(Rect region) {
			super.load(region);
			if (memory.width == width && memory.read.length == pixels.length) {
				Parallel.rows(new Rect(0, 0, width, height), (y0, y1) -> {
					for (int i = y0 * width, end = y1 * width; i < end; i++) {
						if (pixels[i] == memory.read[i]) {
							pixels[i] = memory.written[i];
						}
					}
				});
			}
		}

		@Override
		void store(Rect region) {
			memory.width = width;
			memory.written = copy(pixels, memory.written);
			super.store(region);
			// This also draws it now, or FX2D would do that after a later image() or text()
			super.load(region);
			memory.read = copy(pixels, memory.read);
			g.setLoaded(false);
		}

		private static int[] copy(int[] from, int[] to) {
			final int[] copy = to.length == from.length ? to : new int[from.length];
			System.arraycopy(from, 0, copy, 0, from.length);
			return copy;
		}
	}
}
