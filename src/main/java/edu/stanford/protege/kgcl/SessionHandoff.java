package edu.stanford.protege.kgcl;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Hands a review session built in the background to a view that may stop wanting it at any moment
 * (Cancel, a new list, the view closing). A session nobody wants is closed, so its ontology listener
 * goes away, however late it finishes: the builder records the session and then checks the flag, the
 * view sets the flag and then takes the session, so one of them always sees the other.
 */
final class SessionHandoff {

    private final AtomicBoolean unwanted = new AtomicBoolean();
    private final AtomicReference<ReviewSession> built = new AtomicReference<>();

    /** The builder's session is ready; closes it at once if it is no longer wanted. */
    void built(ReviewSession session) {
        built.set(session);
        if (unwanted.get() && built.compareAndSet(session, null)) {
            session.close();
        }
    }

    /** The session is no longer wanted: closes it if it is built, otherwise {@link #built} will. */
    void abandon() {
        unwanted.set(true);
        ReviewSession session = built.getAndSet(null);
        if (session != null) {
            session.close();
        }
    }
}
