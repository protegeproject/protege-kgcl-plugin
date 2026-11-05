package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.reasoner.structural.StructuralReasonerFactory;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionHandoffTest {

    private final Pizza pizza = new Pizza();

    private ReviewSession open() {
        return ReviewSession.open("create exact synonym 'a' for pizza:Margherita", pizza.ontology,
                                  new StructuralReasonerFactory().createReasoner(pizza.ontology));
    }

    /** A closed session no longer listens to the ontology, so an edit does not make it out of date. */
    private boolean listens(ReviewSession session) {
        pizza.manager.addAxiom(pizza.ontology, pizza.factory.getOWLDeclarationAxiom(
                pizza.factory.getOWLClass(IRI.create(Pizza.NS + "Hawaiian"))));
        return session.isOutOfDate();
    }

    @Test
    void aWantedSessionIsLeftOpen() {
        SessionHandoff handoff = new SessionHandoff();
        ReviewSession session = open();
        handoff.built(session);

        assertTrue(listens(session));
    }

    @Test
    void aSessionAbandonedAfterItIsBuiltIsClosed() {
        SessionHandoff handoff = new SessionHandoff();
        ReviewSession session = open();
        handoff.built(session);
        handoff.abandon();

        assertFalse(listens(session));
    }

    /** Cancel came first, and the preview finished anyway. */
    @Test
    void aSessionBuiltAfterItIsAbandonedIsClosed() {
        SessionHandoff handoff = new SessionHandoff();
        handoff.abandon();
        ReviewSession session = open();
        handoff.built(session);

        assertFalse(listens(session));
    }
}
