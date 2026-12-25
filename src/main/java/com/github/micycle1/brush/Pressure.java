package com.github.micycle1.brush;

/**
 * How a brush's pressure changes along strokes. It is a little different for each stroke:
 * {@link #vary} gives one stroke's version of it.
 *
 * @param curve  the pressure along the stroke, or null for a bell
 * @param shift  how far a bell's peak can be from the middle
 * @param narrow how narrow a bell is
 * @param from   pressure where the curve is 0
 * @param to     pressure where the curve is 1
 */
record Pressure(float[] curve, double shift, double narrow, double from, double to) {

	private static final int SAMPLES = 257;

	/** The most that a curve is moved, stretched, and tilted for each stroke. */
	private static final double OFFSET = 0.08, STRETCH = 0.08, WARP = 0.06, TILT = 0.06;

	static Pressure bell(double shift, double narrow, double from, double to) {
		return new Pressure(null, shift, narrow, from, to);
	}

	static Pressure custom(PressureCurve curve, double from, double to) {
		// Sampled now, as strokes are drawn on other threads
		final float[] samples = new float[SAMPLES];
		for (int i = 0; i < SAMPLES; i++) {
			samples[i] = curve.at(i / (SAMPLES - 1f));
			if (!Float.isFinite(samples[i])) {
				throw new IllegalArgumentException("The pressure curve must give numbers, not " + samples[i] + ".");
			}
		}
		return new Pressure(samples, 0, 0, from, to);
	}

	static Pressure linear(double start, double middle, double end) {
		final double min = Math.min(start, Math.min(middle, end));
		final double max = Math.max(start, Math.max(middle, end));
		final double range = max > min ? max - min : 1;
		final double s = (start - min) / range, m = (middle - min) / range, e = (end - min) / range;
		return custom(t -> (float) (t < 0.5f ? s + (m - s) * t * 2 : m + (e - m) * (t - 0.5) * 2), min, max);
	}

	/** Returns the pressure along one stroke of the given length. */
	Along vary(Rng random, double length) {
		if (curve != null) {
			final double offset = random.range(-OFFSET, OFFSET);
			final double warp = random.range(-WARP, WARP);
			final double stretch = random.range(1 - STRETCH, 1 + STRETCH);
			final double tilt = random.range(-TILT, TILT);
			return distance -> {
				final double t = length > 0 ? distance / length : 0;
				final double x = Math.min(Math.max(0.5 + (t - 0.5 + warp) * stretch, 0), 1) * (SAMPLES - 1);
				final int i = Math.min((int) x, SAMPLES - 2);
				final double value = curve[i] + (curve[i + 1] - curve[i]) * (x - i) + offset + tilt * (t - 0.5);
				return from + (to - from) * Math.min(Math.max(value, 0), 1);
			};
		}
		// The bell falls more steeply after its peak
		final double side = random.range(-1, 1);
		final double narrowing = random.range(1, 1.5);
		final double exponent = 2 * random.range(3, 3.5);
		final double width = Math.max(1 - narrow * narrowing, 1e-3) * length / 2;
		final double peak = (0.5 + shift * side) * length;
		return distance -> {
			final double d = distance - peak;
			final double x = Math.abs(d / (width * (d < 0 ? 1.2 : 0.8)));
			return from + (to - from) / (1 + Math.pow(Math.max(x, 1e-20), exponent));
		};
	}

	/** The pressure along one stroke. */
	interface Along {
		double at(double distance);
	}
}
