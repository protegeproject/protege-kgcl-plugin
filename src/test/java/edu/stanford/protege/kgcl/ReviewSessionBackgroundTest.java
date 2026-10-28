package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.model.OWLAxiom;
import org.semanticweb.owlapi.reasoner.OWLReasoner;
import org.semanticweb.owlapi.reasoner.structural.StructuralReasonerFactory;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CancellationException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReviewSessionBackgroundTest {

    private final Pizza pizza = new Pizza();
    private final OWLReasoner reasoner = new StructuralReasonerFactory().createReasoner(pizza.ontology);

    private OWLAxiom anEdit() {
        return pizza.factory.getOWLSubClassOfAxiom(pizza.factory.getOWLClass(IRI.create(Pizza.NS + "Calzone")),
                                                   pizza.factory.getOWLClass(IRI.create(Pizza.NS + "Pizza")));
    }

    @Test
    void anInterruptedPreviewStopsAndChangesNothing() {
        Set<OWLAxiom> before = new HashSet<>(pizza.ontology.getAxioms());
        Thread.currentThread().interrupt();
        try {
            assertThrows(CancellationException.class,
                         () -> ReviewSession.open("create exact synonym 'a' for pizza:Margherita", pizza.ontology,
                                                  reasoner));
        } finally {
            Thread.interrupted();
        }
        assertEquals(before, pizza.ontology.getAxioms());
    }

    @Test
    void anEditDuringThePreviewMakesTheSessionOutOfDate() {
        // The deepen line asks the reasoner; at that moment the user "edits" the ontology.
        OWLReasoner editing = (OWLReasoner) Proxy.newProxyInstance(
                OWLReasoner.class.getClassLoader(), new Class<?>[] {OWLReasoner.class}, (proxy, method, args) -> {
                    if (!pizza.ontology.containsAxiom(anEdit())) {
                        pizza.manager.addAxiom(pizza.ontology, anEdit());
                    }
                    try {
                        return method.invoke(reasoner, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });

        ReviewSession session = ReviewSession.open("deepen pizza:American from pizza:NamedPizza to pizza:Margherita",
                                                   pizza.ontology, editing);

        assertTrue(pizza.ontology.containsAxiom(anEdit()), "the reasoner was asked");
        assertTrue(session.isOutOfDate());
    }

    @Test
    void anEditBeforeThePreviewDoesNotCount() {
        pizza.manager.addAxiom(pizza.ontology, anEdit());

        assertFalse(ReviewSession.open("delete pizza:Calzone", pizza.ontology, reasoner).isOutOfDate());
    }
}
