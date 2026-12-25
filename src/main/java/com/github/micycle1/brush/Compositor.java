package com.github.micycle1.brush;

import com.github.micycle1.brush.Spectral.Memo;
import com.github.micycle1.brush.Spectral.Mixer;
import com.github.micycle1.brush.Spectral.Pigment;

import processing.core.PGraphics;

/**
 * Mixes strokes and fills into the canvas.
 * <p>
 * Strokes of one colour build up in a mask, that is mixed in when something else is drawn.
 * So where they cross they're darker, but not as dark as if they were mixed one by one.
 */
final class Compositor {

	private enum Pending {
		NOTHING, STROKES, WASHES
	}

	/** Coverage above which strokes also get darker. */
	private static final float DARKEN_ABOVE = 0.7f;
	private static final int SHADES = 128;

	private PGraphics target;
	private Canvas canvas;
	private StrokeMask strokes;
	private FillMask fills;
	private Watercolour watercolour;

	private Pending pending = Pending.NOTHING;
	private int colour;
	private int shadesOf = -1;
	private Pigment[] shades;

	/** Prepares to draw on a surface. */
	private void prepare(PGraphics g) {
		if (g != target) {
			flush();
			target = g;
			canvas = null;
		}
		if (canvas == null || canvas.width != g.pixelWidth || canvas.height != g.pixelHeight) {
			// Anything pending was for a canvas that's gone
			pending = Pending.NOTHING;
			canvas = Canvas.of(g);
			if (strokes == null || strokes.width != canvas.width || strokes.height != canvas.height) {
				strokes = null;
				fills = null;
				watercolour = null;
			} else {
				strokes.clear();
			}
			if (watercolour != null) {
				watercolour.dry();
			}
		}
	}

	/** Returns the mask to draw strokes of a colour into. */
	StrokeMask strokes(PGraphics g, int rgb) {
		prepare(g);
		begin(Pending.STROKES, rgb);
		if (strokes == null) {
			strokes = new StrokeMask(canvas.width, canvas.height);
		}
		return strokes;
	}

	/** Returns the mask to draw washes of a colour into. */
	FillMask washes(PGraphics g, int rgb) {
		prepare(g);
		begin(Pending.WASHES, rgb);
		return fillMask();
	}

	/** Returns the mask to draw the layers of a watercolour fill into, to then {@link #paint}. */
	FillMask fill(PGraphics g) {
		prepare(g);
		mixPending();
		return fillMask();
	}

	private FillMask fillMask() {
		if (fills == null) {
			fills = new FillMask(canvas.width, canvas.height);
		}
		return fills;
	}

	private void begin(Pending kind, int rgb) {
		rgb &= 0xffffff;
		if (pending != kind || colour != rgb) {
			mixPending();
			pending = kind;
			colour = rgb;
		}
	}

	/** Paints the layers in the mask as watercolour. */
	void paint(Watercolour.Look look) {
		fills.draw();
		if (fills.dirty.isEmpty()) {
			return;
		}
		if (watercolour == null) {
			watercolour = new Watercolour(canvas.width, canvas.height);
		}
		final Rect region = fills.dirty.padded(Watercolour.reach(look), canvas.width, canvas.height);
		canvas = Canvas.of(target);
		canvas.load(region);
		watercolour.paint(fills, look, canvas, region);
		canvas.store(region);
		fills.clear();
	}

	/** Mixes in everything drawn so far, and lets it dry. */
	void flush() {
		mixPending();
		if (watercolour != null) {
			watercolour.dry();
		}
	}

	private void mixPending() {
		final Pending kind = pending;
		pending = Pending.NOTHING;
		if (kind == Pending.NOTHING) {
			return;
		}
		if (target.pixelWidth != canvas.width || target.pixelHeight != canvas.height) {
			// It was resized
			if (strokes != null) {
				strokes.clear();
			}
			if (fills != null) {
				fills.clear();
			}
			return;
		}
		canvas = Canvas.of(target);
		if (kind == Pending.STROKES) {
			strokes.draw();
			if (!strokes.dirty.isEmpty()) {
				canvas.load(strokes.dirty);
				mixStrokes();
				canvas.store(strokes.dirty);
			}
			strokes.clear();
		} else {
			fills.draw();
			final Rect region = fills.dirty.padded(4, canvas.width, canvas.height);
			if (!fills.dirty.isEmpty()) {
				canvas.load(region);
				mixWashes(region);
				canvas.store(region);
			}
			fills.clear();
		}
	}

	private void mixStrokes() {
		final Pigment pigment = new Pigment(colour);
		if (shadesOf != colour) {
			shadesOf = colour;
			shades = new Pigment[SHADES + 1];
			for (int i = 0; i <= SHADES; i++) {
				final double darker = 0.2 * i / SHADES;
				shades[i] = new Pigment(darken(colour >> 16, darker), darken(colour >> 8, darker), darken(colour, darker));
			}
		}
		final Rect region = strokes.dirty;
		Parallel.rows(region, (y0, y1) -> {
			final Mixer mixer = new Mixer();
			final Memo memo = new Memo();
			for (int y = y0; y < y1; y++) {
				for (int x = region.x0; x < region.x1; x++) {
					final int i = y * strokes.width + x;
					final int level = strokes.coverage[i] & 0xff;
					if (level == 0) {
						continue;
					}
					final int c = canvas.origin + y * canvas.stride + x;
					final int before = canvas.pixels[c];
					final int under = overWhite(before);
					final float extra = strokes.extra != null ? strokes.extra[i] : 0;
					float amount = level / 255f;
					int mixed = extra == 0 ? memo.get(level, under) : -1;
					if (mixed == -1) {
						if (extra > 0 || amount > DARKEN_ABOVE) {
							final float darker = 0.5f * Math.max(amount - DARKEN_ABOVE, 0) + 0.05f * extra;
							amount = Math.min(amount * (1 + 0.4f * extra), 1);
							mixed = mixer.mix(under, shades[Math.min((int) (darker / 0.2f * SHADES + 0.5f), SHADES)], amount);
						} else {
							mixed = mixer.mix(under, pigment, amount);
						}
						if (extra == 0) {
							memo.put(level, under, mixed);
						}
					}
					canvas.pixels[c] = withAlpha(mixed, before, amount);
				}
			}
		});
	}

	private static double darken(int channel, double amount) {
		return Math.max((channel & 0xff) / 255d * (1 - amount) - 0.5 * amount, 0);
	}

	private void mixWashes(Rect region) {
		final Pigment pigment = new Pigment(colour);
		Parallel.rows(fills.dirty, (y0, y1) -> {
			for (int y = y0; y < y1; y++) {
				for (int i = y * fills.width + fills.dirty.x0, end = y * fills.width + fills.dirty.x1; i < end; i++) {
					if (fills.paint[i] > 0) {
						// From paint to coverage, as the mask is about to be cleared anyway
						fills.paint[i] = 1 - (float) Math.exp(-fills.paint[i]);
					}
				}
			}
		});
		Parallel.rows(region, (y0, y1) -> {
			final Mixer mixer = new Mixer();
			int lastUnder = -1, lastMix = 0;
			float lastAmount = -1;
			for (int y = y0; y < y1; y++) {
				for (int x = region.x0; x < region.x1; x++) {
					final float coverage = washCoverage(x, y);
					if (coverage == 0) {
						continue;
					}
					// A little darker at the edge
					float edge = 0;
					for (int dy = -2; dy <= 2; dy += 2) {
						for (int dx = -2; dx <= 2; dx += 2) {
							final float here = washCoverage(x + dx, y + dy);
							final float slopeX = washCoverage(x + dx + 1, y + dy) - here;
							final float slopeY = washCoverage(x + dx, y + dy + 1) - here;
							if (slopeX != 0 || slopeY != 0) {
								edge += StrokeMask.smoothstep(0.05f, 0.35f, 15 * (float) Math.sqrt(slopeX * slopeX + slopeY * slopeY));
							}
						}
					}
					final float amount = Math.min(coverage + edge / 9 * 0.1f, 1);
					final int c = canvas.origin + y * canvas.stride + x;
					final int before = canvas.pixels[c];
					final int under = overWhite(before);
					if (under != lastUnder || amount != lastAmount) {
						lastMix = mixer.mix(under, pigment, amount);
						lastUnder = under;
						lastAmount = amount;
					}
					canvas.pixels[c] = withAlpha(lastMix, before, amount);
				}
			}
		});
	}

	/** The edge of the canvas isn't the edge of a wash. */
	private float washCoverage(int x, int y) {
		return fills.paint[Math.min(Math.max(y, 0), fills.height - 1) * fills.width + Math.min(Math.max(x, 0), fills.width - 1)];
	}

	/** Paint is mixed with the colour of the canvas on white paper, if it's transparent. */
	static int overWhite(int argb) {
		final int alpha = argb >>> 24;
		if (alpha == 255) {
			return argb & 0xffffff;
		}
		final int white = 255 * (255 - alpha) + 127;
		return ((argb >> 16 & 0xff) * alpha + white) / 255 << 16 | ((argb >> 8 & 0xff) * alpha + white) / 255 << 8
				| ((argb & 0xff) * alpha + white) / 255;
	}

	/**
	 * Returns the colour to put on the canvas. If it was opaque, that's the mixed colour.
	 * Otherwise it's a translucent one that looks the same on white paper, so that a
	 * transparent layer can be drawn on top of something else.
	 *
	 * @param mixed  opaque RGB
	 * @param before the canvas's colour until now
	 * @param amount how much paint there is
	 */
	static int withAlpha(int mixed, int before, float amount) {
		if (before >>> 24 == 255) {
			return 0xff000000 | mixed;
		}
		final int r = mixed >> 16 & 0xff, g = mixed >> 8 & 0xff, b = mixed & 0xff;
		final float alphaBefore = (before >>> 24) / 255f;
		// It has to be opaque enough for the colour to exist
		final float alpha = Math.max(alphaBefore + (1 - alphaBefore) * amount, 1 - Math.min(r, Math.min(g, b)) / 255f);
		if (alpha <= 0) {
			return before;
		}
		final float white = 255 * (1 - alpha);
		return Math.min(Math.round(alpha * 255), 255) << 24 | Math.max(Math.round((r - white) / alpha), 0) << 16
				| Math.max(Math.round((g - white) / alpha), 0) << 8 | Math.max(Math.round((b - white) / alpha), 0);
	}
}
