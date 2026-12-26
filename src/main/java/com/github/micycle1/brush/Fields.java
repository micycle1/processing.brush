package com.github.micycle1.brush;

/** The standard fields, for {@link Brush#field(Fields)}. Those that you add yourself are chosen by name instead. */
public enum Fields {

	/** Like an unsteady hand. */
	HAND("hand"),
	/** Broad smooth curves. */
	CURVED("curved"),
	/** Angles that alternate, like wickerwork. */
	ZIGZAG("zigzag"),
	WAVES("waves"),
	/** Dense ripples. */
	SEABED("seabed"),
	/** Whirls around several points. */
	SPIRAL("spiral"),
	/** Stripes, as if raked. */
	COLUMNS("columns");

	final String key;

	Fields(String key) {
		this.key = key;
	}

	/** Returns the field's name, as {@link Brush#listFields()} gives it, such as "seabed". */
	@Override
	public String toString() {
		return key;
	}
}
