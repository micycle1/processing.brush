package com.github.micycle1.brush;

/** 2D simplex noise, from -1 to 1. After Stefan Gustavson's and Jonas Wagner's implementations. */
final class Simplex {

	private static final double F2 = 0.5 * (Math.sqrt(3) - 1);
	private static final double G2 = (3 - Math.sqrt(3)) / 6;
	private static final int[] GRADIENTS_X = { 1, -1, 1, -1, 1, -1, 1, -1, 0, 0, 0, 0 };
	private static final int[] GRADIENTS_Y = { 1, 1, -1, -1, 0, 0, 0, 0, 1, -1, 1, -1 };

	private final int[] permutation = new int[512];

	Simplex(Rng random) {
		for (int i = 0; i < 256; i++) {
			permutation[i] = i;
		}
		for (int i = 0; i < 255; i++) {
			final int r = i + (int) (random.next() * (256 - i));
			final int swap = permutation[i];
			permutation[i] = permutation[r];
			permutation[r] = swap;
		}
		System.arraycopy(permutation, 0, permutation, 256, 256);
	}

	double at(double x, double y) {
		final double s = (x + y) * F2;
		final int i = (int) Math.floor(x + s);
		final int j = (int) Math.floor(y + s);
		final double t = (i + j) * G2;
		final double x0 = x - (i - t);
		final double y0 = y - (j - t);
		final int i1 = x0 > y0 ? 1 : 0;
		final int j1 = 1 - i1;
		final int ii = i & 255;
		final int jj = j & 255;
		return 70 * (corner(ii + permutation[jj], x0, y0)
				+ corner(ii + i1 + permutation[jj + j1], x0 - i1 + G2, y0 - j1 + G2)
				+ corner(ii + 1 + permutation[jj + 1], x0 - 1 + 2 * G2, y0 - 1 + 2 * G2));
	}

	private double corner(int index, double x, double y) {
		double t = 0.5 - x * x - y * y;
		if (t < 0) {
			return 0;
		}
		t *= t;
		final int gradient = permutation[index] % 12;
		return t * t * (GRADIENTS_X[gradient] * x + GRADIENTS_Y[gradient] * y);
	}
}
