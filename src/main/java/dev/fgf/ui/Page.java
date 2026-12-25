package dev.fgf.ui;

/** A free-form view inside the overlay, for things a list of settings cannot show (sky gallery, player, store, chat). */
public interface Page {
	String title();

	void draw(Ui u, float x, float y, float w, float h);

	/** Other words people type into the search to find this page. */
	default String words() {
		return "";
	}

	default void opened() {
	}
}
