package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KgclReviewViewTest {

    @Test
    void statusCountsAreInParentheses() {
        assertEquals("will apply (4)", KgclReviewView.countLabel(ReviewItem.Status.WILL_APPLY, 4));
        assertEquals("rejected (0)", KgclReviewView.countLabel(ReviewItem.Status.REJECTED, 0));
    }
}
