package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.reasoner.structural.StructuralReasonerFactory;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The speed targets of #70, on 10,000 lines against a generated ontology of 50,000 classes. An
 * integration test (*IT), so it runs in {@code mvn verify} and not in every {@code mvn test}.
 * The limits are the targets of the issue; the times measured are printed with them, and were far
 * below on a 2024 laptop (the worst: the first sort by summary, 120 ms, which works out every
 * summary; describing a delete, 56 ms, which scans every annotation for pointers to the class).
 */
class ReviewPerformanceIT {

    static final int LINES = 10_000;

    static BigOntology big;
    static ReviewSession session;
    static long previewMs;
    static long sessionBytes;

    @BeforeAll
    static void open() throws Exception {
        big = new BigOntology();
        String kgcl = BigOntology.mixed(LINES);
        long before = usedHeap();
        long start = System.nanoTime();
        session = ReviewSession.open(kgcl, big.ontology, new StructuralReasonerFactory().createReasoner(big.ontology));
        previewMs = ms(start);
        sessionBytes = usedHeap() - before;
        System.out.printf("#70: preview of %,d lines %,d ms, session %,d MB%n", LINES, previewMs,
                          sessionBytes / 1_000_000);
        for (ReviewItem.Status status : ReviewItem.Status.values()) {
            System.out.printf("#70:   %-15s %,6d%n", status, session.getCount(status));
        }
    }

    @Test
    void theWholeListIsPreviewedInUnderTenSeconds() {
        assertEquals(LINES, session.getItems().size());
        // A realistic mix, not a list the preview turns down at once.
        assertTrue(session.getCount(ReviewItem.Status.WILL_APPLY) > LINES / 2);
        assertTrue(previewMs < 10_000, previewMs + " ms");
    }

    @Test
    void theSessionTakesUnder200Mb() {
        assertTrue(sessionBytes < 200_000_000L, sessionBytes / 1_000_000 + " MB");
    }

    @Test
    void sortingByEachColumnTakesUnder200Ms() {
        ReviewTableModel model = model();
        for (int column = 0; column < model.getColumnCount(); column++) {
            int c = column;
            for (boolean ascending : new boolean[]{true, false}) {
                timed("sort by " + model.getColumnName(c) + (ascending ? " up" : " down"), 200,
                      () -> model.sortBy(c, ascending));
            }
        }
    }

    @Test
    void groupingEachWayTakesUnder200Ms() {
        ReviewTableModel model = model();
        for (ReviewTableModel.Grouping grouping : ReviewTableModel.Grouping.values()) {
            timed("group by " + grouping, 200, () -> model.groupBy(grouping));
        }
    }

    @Test
    void filteringAndSearchTakeUnder200Ms() {
        ReviewTableModel model = model();
        timed("show rejected only", 200, () -> model.showStatuses(List.of(ReviewItem.Status.REJECTED)));
        timed("show all", 200, () -> model.showStatuses(List.of(ReviewItem.Status.values())));
        // The first search builds every item's search text; later ones only read it.
        timed("first search", 200, () -> model.search("C4"));
        timed("search two words", 200, () -> model.search("synonym C4"));
        timed("search an OBO-style ID", 200, () -> model.search("big:C9999"));
        timed("clear the search", 200, () -> model.search(""));
    }

    @Test
    void describingASelectedChangeTakesUnder100Ms() {
        // Every command once; a delete is the slowest, since it counts what still points to the class.
        for (int i = 0; i < 22; i++) {
            ReviewItem item = session.getItems().get(i);
            timed("describe line " + item.getLine() + " (" + ReviewTableModel.typeName(item) + ")", 100,
                  () -> ChangeDescriber.describe(item, big.ontology, IRI::getShortForm));
        }
    }

    private static ReviewTableModel model() {
        ReviewTableModel model = new ReviewTableModel();
        model.setSession(session, IRI::getShortForm);
        return model;
    }

    private static void timed(String what, long targetMs, Runnable action) {
        long start = System.nanoTime();
        action.run();
        long took = ms(start);
        System.out.printf("#70: %-45s %,6d ms (target %,d)%n", what, took, targetMs);
        assertTrue(took < targetMs, what + " took " + took + " ms");
    }

    private static long ms(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    private static long usedHeap() {
        Runtime rt = Runtime.getRuntime();
        for (int i = 0; i < 3; i++) {
            System.gc();
        }
        return rt.totalMemory() - rt.freeMemory();
    }
}
