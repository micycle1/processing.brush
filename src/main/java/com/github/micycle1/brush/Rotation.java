package com.github.micycle1.brush;

/** How a brush's stamps are turned, for {@link BrushParams#rotate(Rotation)}. */
public enum Rotation {
	/** Stamps are drawn upright. */
	FIXED,
	/** Each stamp is turned at random. */
	RANDOM,
	/** Stamps are turned to follow the stroke. */
	NATURAL
}
