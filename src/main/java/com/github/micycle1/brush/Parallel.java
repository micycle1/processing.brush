package com.github.micycle1.brush;

import java.util.function.IntConsumer;
import java.util.stream.IntStream;

/** Shares work between processor cores. */
final class Parallel {

	/** Rows of pixels in one task. */
	static final int BAND = 32;

	private Parallel() {
	}

	/** Runs a task for each number from 0 up to count, at once if there is enough work to gain from it. */
	static void run(int count, boolean worthwhile, IntConsumer task) {
		if (count > 1 && worthwhile) {
			IntStream.range(0, count).parallel().forEach(task);
		} else {
			for (int i = 0; i < count; i++) {
				task.accept(i);
			}
		}
	}

	interface Rows {
		/** Handles the rows from y0 up to (not including) y1. */
		void accept(int y0, int y1);
	}

	/** Splits the rows of a region between cores. */
	static void rows(Rect region, Rows task) {
		final int bands = (region.height() + BAND - 1) / BAND;
		run(bands, (long) region.width() * region.height() > 4096, band -> {
			final int y0 = region.y0 + band * BAND;
			task.accept(y0, Math.min(region.y1, y0 + BAND));
		});
	}
}
