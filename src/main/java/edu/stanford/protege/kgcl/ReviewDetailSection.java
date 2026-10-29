package edu.stanford.protege.kgcl;

import javax.swing.JComponent;

/**
 * A part of the KGCL Review detail view added by other code, for example T7.1's flag and note.
 * Sections sit below the before and after, in the order they were added. Each keeps the height
 * its component prefers when it is added, whatever it shows later, so the view does not jump.
 */
public interface ReviewDetailSection {

    /** The component to show; asked once, when the section is added. */
    JComponent getComponent();

    /** Shows an item, or null when no line is selected (nothing, or a group header). */
    void show(ReviewItem item);
}
