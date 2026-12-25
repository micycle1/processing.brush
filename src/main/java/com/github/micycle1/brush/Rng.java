package com.github.micycle1.brush;

/**
 * Seeded random numbers (Mulberry32). It reproduces the generator of p5.brush, so that a
 * seed gives the same strokes and fills as it does there.
 */
final class Rng {

	private int state;
	private double spare;
	private boolean hasSpare;

	Rng(String seed) {
		state = hash(seed);
	}

	static int hash(String seed) {
		int h = 0;
		for (int i = 0; i < seed.length(); i++) {
			h = (h ^ seed.charAt(i)) * 0x9e3779b9;
			h ^= h >>> 15;
		}
		h = (h ^ h >>> 16) * 0x85ebca6b;
		h = (h ^ h >>> 13) * 0xc2b2ae35;
		h ^= h >>> 16;
		return h == 0 ? 1 : h;
	}

	/** From 0 up to (not including) 1. */
	double next() {
		state += 0x6D2B79F5;
		int t = (state ^ state >>> 15) * (state | 1);
		t ^= t + (t ^ t >>> 7) * (t | 61);
		return Integer.toUnsignedLong(t ^ t >>> 14) * 0x1p-32;
	}

	double range(double min, double max) {
		return min + next() * (max - min);
	}

	/** An integer from min up to (not including) max. */
	int rangeInt(int min, int max) {
		return (int) Math.floor(range(min, max));
	}

	double gaussian(double mean, double deviation) {
		if (hasSpare) {
			hasSpare = false;
			return spare * deviation + mean;
		}
		final double r = Math.sqrt(-2 * Math.log(1 - next()));
		final double angle = 2 * Math.PI * next();
		spare = r * Math.sin(angle);
		hasSpare = true;
		return r * Math.cos(angle) * deviation + mean;
	}

	double[] gaussians(int size, double mean, double deviation) {
		final double[] values = new double[size];
		for (int i = 0; i < size; i++) {
			values[i] = gaussian(mean, deviation);
		}
		return values;
	}
}
