package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.model.IRI;

import javax.swing.SwingUtilities;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SelectionFollowerTest {

    private static final IRI A = IRI.create(Pizza.NS + "American");
    private static final IRI B = IRI.create(Pizza.NS + "Margherita");

    private final List<IRI> selected = new ArrayList<>();
    private final SelectionFollower follower = new SelectionFollower(selected::add);

    @Test
    void onlyTheLastOfQuickRequestsIsSent() {
        follower.follow(A);
        follower.follow(B);
        assertEquals(List.of(), selected);
        assertTrue(follower.isWaiting());

        follower.flush();
        assertEquals(List.of(B), selected);
        assertFalse(follower.isWaiting());
    }

    @Test
    void theRequestIsSentAfterTheDelay() throws Exception {
        SwingUtilities.invokeAndWait(() -> follower.follow(A));
        Thread.sleep(SelectionFollower.DELAY_MS * 4L);
        SwingUtilities.invokeAndWait(() -> { });

        assertEquals(List.of(A), selected);
    }

    @Test
    void offSendsNothingAndDropsWhatWaits() {
        follower.follow(A);
        follower.setOn(false);
        follower.flush();
        follower.follow(B);
        follower.flush();

        assertEquals(List.of(), selected);
        assertFalse(follower.isWaiting());
    }

    @Test
    void nullCancelsAWaitingRequest() {
        follower.follow(A);
        follower.follow(null);
        follower.flush();

        assertEquals(List.of(), selected);
    }

    @Test
    void backOnFollowsAgain() {
        follower.setOn(false);
        follower.setOn(true);
        follower.follow(A);
        follower.flush();

        assertEquals(List.of(A), selected);
    }
}
