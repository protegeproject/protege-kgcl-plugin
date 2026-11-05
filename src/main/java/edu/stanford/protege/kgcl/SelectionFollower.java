package edu.stanford.protege.kgcl;

import org.semanticweb.owlapi.model.IRI;

import javax.swing.Timer;
import java.util.function.Consumer;

/**
 * Sends the entity of the change under review to Protégé's selection, {@link #DELAY_MS} after the
 * last request: stepping quickly through the list (holding Next) moves the list and the detail at
 * once, but the class hierarchy only redraws when the user pauses. Switched off, it sends nothing.
 * Runs on the Swing thread.
 */
final class SelectionFollower {

    static final int DELAY_MS = 150;

    private final Consumer<IRI> select;
    private final Timer timer;
    private boolean on = true;
    private IRI pending;

    /** @param select What following does: in Protégé, select the entity. */
    SelectionFollower(Consumer<IRI> select) {
        this.select = select;
        this.timer = new Timer(DELAY_MS, e -> flush());
        timer.setRepeats(false);
    }

    /** Follows an entity after the delay, replacing any request still waiting; null follows nothing. */
    void follow(IRI iri) {
        if (!on) {
            return;
        }
        pending = iri;
        if (iri == null) {
            timer.stop();
        } else {
            timer.restart();
        }
    }

    /** Sends the waiting request now, if any. */
    void flush() {
        timer.stop();
        IRI iri = pending;
        pending = null;
        if (on && iri != null) {
            select.accept(iri);
        }
    }

    /** Off drops any waiting request, so nothing reaches Protégé's selection. */
    void setOn(boolean on) {
        this.on = on;
        if (!on) {
            timer.stop();
            pending = null;
        }
    }

    boolean isOn() {
        return on;
    }

    boolean isWaiting() {
        return pending != null;
    }
}
