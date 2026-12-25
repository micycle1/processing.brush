package com.github.micycle1.brush;

/**
 * Smooth value noise, from 0 to 1, on a grid of hashed values. An instance is for one
 * thread to sample along a row of pixels: it keeps the corners of the last grid cell, so
 * that nearby samples are cheap.
 */
final class Noise {

	private final int seed;
	private int cellX = Integer.MIN_VALUE, cellY;
	private float topLeft, topRight, bottomLeft, bottomRight;

	Noise(int seed) {
		this.seed = seed;
	}

	/** The PCG hash. */
	static int hash(int v) {
		final int state = v * 747796405 + 0xac564b05;
		final int word = (state >>> (state >>> 28) + 4 ^ state) * 277803737;
		return word >>> 22 ^ word;
	}

	/** The top bits of a hash as a number from 0 up to 1. */
	static float unit(int hash) {
		return (hash >>> 8) * 0x1p-24f;
	}

	/** A random value for a grid cell. */
	static float cell(int x, int y, int seed) {
		return unit(hash(x * 1597334677 ^ hash(y ^ seed)));
	}

	static int floor(float x) {
		final int i = (int) x;
		return x < i ? i - 1 : i;
	}

	float at(float x, float y) {
		final int ix = floor(x);
		final int iy = floor(y);
		if (ix != cellX || iy != cellY) {
			cellX = ix;
			cellY = iy;
			topLeft = cell(ix, iy, seed);
			topRight = cell(ix + 1, iy, seed);
			bottomLeft = cell(ix, iy + 1, seed);
			bottomRight = cell(ix + 1, iy + 1, seed);
		}
		float fx = x - ix;
		float fy = y - iy;
		fx = fx * fx * (3 - 2 * fx);
		fy = fy * fy * (3 - 2 * fy);
		final float top = topLeft + (topRight - topLeft) * fx;
		final float bottom = bottomLeft + (bottomRight - bottomLeft) * fx;
		return top + (bottom - top) * fy;
	}

	/** Four octaves of noise. */
	static final class Fractal {

		private final Noise n0, n1, n2, n3;

		Fractal(int seed) {
			n0 = new Noise(seed);
			n1 = new Noise(seed + 1);
			n2 = new Noise(seed + 2);
			n3 = new Noise(seed + 3);
		}

		float at(float x, float y) {
			return (0.5f * n0.at(x, y) + 0.25f * n1.at(x * 2.03f + 17.1f, y * 2.03f + 17.1f)
					+ 0.125f * n2.at(x * 4.01f + 3.7f, y * 4.01f + 3.7f) + 0.0625f * n3.at(x * 8.07f + 9.2f, y * 8.07f + 9.2f))
					/ 0.9375f;
		}
	}

	/** The height of the paper: a fine tooth, and fibres. */
	static final class Paper {

		private final Noise tooth, fineTooth, fibres;

		Paper(int seed) {
			tooth = new Noise(seed);
			fineTooth = new Noise(seed + 1);
			fibres = new Noise(seed + 2);
		}

		/** @param x position, in grains */
		float at(float x, float y) {
			final float height = 0.55f * tooth.at(x, y) + 0.25f * fineTooth.at(x * 2.1f + 31.7f, y * 2.1f + 31.7f)
					+ 0.2f * fibres.at((0.94f * x - 0.34f * y) * 0.18f + 7.3f, (0.34f * x + 0.94f * y) * 1.6f + 7.3f);
			return Math.min(Math.max((height - 0.5f) * 2.2f + 0.5f, 0), 1);
		}
	}
}
