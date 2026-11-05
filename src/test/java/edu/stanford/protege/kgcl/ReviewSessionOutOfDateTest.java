package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.model.AddImport;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.model.OWLAxiom;
import org.semanticweb.owlapi.model.OWLOntology;
import org.semanticweb.owlapi.reasoner.OWLReasoner;
import org.semanticweb.owlapi.reasoner.structural.StructuralReasonerFactory;

import java.util.concurrent.atomic.AtomicInteger;

import static edu.stanford.protege.kgcl.ReviewItem.Status.NOTHING_TO_DO;
import static edu.stanford.protege.kgcl.ReviewItem.Status.WILL_APPLY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReviewSessionOutOfDateTest {

    private final Pizza pizza = new Pizza();
    private final OWLReasoner reasoner = new StructuralReasonerFactory().createReasoner(pizza.ontology);

    private ReviewSession open(String kgcl) {
        return ReviewSession.open(kgcl, pizza.ontology, reasoner);
    }

    private OWLAxiom aNewSubClass() {
        return pizza.factory.getOWLSubClassOfAxiom(pizza.factory.getOWLClass(IRI.create(Pizza.NS + "Calzone")),
                                                   pizza.factory.getOWLClass(IRI.create(Pizza.NS + "Pizza")));
    }

    @Test
    void anEditMakesTheSessionOutOfDateOnce() {
        ReviewSession session = open("create exact synonym 'a' for pizza:Margherita");
        AtomicInteger calls = new AtomicInteger();
        session.addOutOfDateListener(calls::incrementAndGet);
        assertFalse(session.isOutOfDate());

        pizza.manager.addAxiom(pizza.ontology, aNewSubClass());
        pizza.manager.removeAxiom(pizza.ontology, aNewSubClass());

        assertTrue(session.isOutOfDate());
        assertEquals(1, calls.get());
    }

    @Test
    void theItemsAreNotRecheckedByThemselves() {
        ReviewSession session = open("delete pizza:Calzone");
        assertEquals(NOTHING_TO_DO, session.getItems().get(0).getStatus());

        pizza.manager.addAxiom(pizza.ontology, aNewSubClass());

        assertEquals(NOTHING_TO_DO, session.getItems().get(0).getStatus());
    }

    @Test
    void recheckPreviewsAgainAgainstTheOntologyAsItIsNow() {
        ReviewSession session = open("delete pizza:Calzone");
        pizza.manager.addAxiom(pizza.ontology, aNewSubClass());

        ReviewSession fresh = session.recheck(reasoner);

        assertFalse(fresh.isOutOfDate());
        assertEquals(session.getText(), fresh.getText());
        assertEquals(WILL_APPLY, fresh.getItems().get(0).getStatus());
    }

    @Test
    void applyingTheListMakesItOutOfDate() {
        ReviewSession session = open("create exact synonym 'a' for pizza:Margherita");

        pizza.manager.applyChanges(session.getChangeset().getOwlChanges());

        assertTrue(session.isOutOfDate());
    }

    @Test
    void anEditToAnImportedOntologyCounts() throws Exception {
        OWLOntology imported = pizza.manager.createOntology(IRI.create("http://example.invalid/imported"));
        pizza.manager.applyChange(new AddImport(pizza.ontology,
                pizza.factory.getOWLImportsDeclaration(imported.getOntologyID().getOntologyIRI().get())));
        ReviewSession session = open("delete pizza:Calzone");

        pizza.manager.addAxiom(imported, aNewSubClass());

        assertTrue(session.isOutOfDate());
    }

    @Test
    void anEditToAnotherOntologyDoesNotCount() throws Exception {
        OWLOntology other = pizza.manager.createOntology(IRI.create("http://example.invalid/other"));
        ReviewSession session = open("delete pizza:Calzone");

        pizza.manager.addAxiom(other, aNewSubClass());

        assertFalse(session.isOutOfDate());
    }

    @Test
    void aClosedSessionStopsWatching() {
        ReviewSession session = open("delete pizza:Calzone");
        AtomicInteger calls = new AtomicInteger();
        session.addOutOfDateListener(calls::incrementAndGet);

        session.close();
        pizza.manager.addAxiom(pizza.ontology, aNewSubClass());

        assertFalse(session.isOutOfDate());
        assertEquals(0, calls.get());
    }

    @Test
    void recheckClosesTheOldSession() {
        ReviewSession session = open("delete pizza:Calzone");
        pizza.manager.addAxiom(pizza.ontology, aNewSubClass());
        AtomicInteger calls = new AtomicInteger();
        session.addOutOfDateListener(calls::incrementAndGet);

        ReviewSession fresh = session.recheck(reasoner);
        pizza.manager.removeAxiom(pizza.ontology, aNewSubClass());

        assertEquals(0, calls.get(), "the old session no longer reports");
        assertTrue(fresh.isOutOfDate());
    }
}
