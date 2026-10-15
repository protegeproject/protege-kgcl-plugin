package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.protege.editor.owl.model.ChangeListMinimizer;
import org.protege.editor.owl.model.history.HistoryManagerImpl;
import org.semanticweb.owlapi.model.OWLAxiom;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Undo and redo of a KGCL run, through Protégé's own history classes. */
class UndoTest {

    private Pizza pizza;
    private HistoryManagerImpl history;

    // OWLModelManagerImpl needs a running OSGi framework, so the pieces are wired by hand, as in
    // Protégé's HistoryTest: applyChanges minimises the changes and applies them in one call, and
    // the model manager's ontology change listener logs each call as one history entry.
    @BeforeEach
    void setUp() {
        pizza = new Pizza();
        history = new HistoryManagerImpl(pizza.manager);
        pizza.manager.addOntologyChangeListener(history::logChanges);
    }

    /** What OWLModelManagerImpl.applyChanges does with the dialog's changes. */
    private void applyAsProtege(String kgcl) {
        KgclChangeset cs = pizza.prepare(kgcl);
        assertTrue(cs.canApply(), ChangesetReport.summary(cs));
        pizza.manager.applyChanges(new ChangeListMinimizer().getMinimisedChanges(cs.getOwlChanges()));
    }

    private Set<OWLAxiom> axioms() {
        return new HashSet<>(pizza.ontology.getAxioms());
    }

    @Test
    void aWholeKgclRunIsOneUndoStep() {
        Set<OWLAxiom> before = axioms();

        applyAsProtege(String.join("\n",
                "create class pizza:Hawaiian 'hawaiian'",
                "create edge pizza:Hawaiian rdfs:subClassOf pizza:NamedPizza",
                "rename pizza:Margherita from 'margherita' to 'margherita pizza'",
                "obsolete pizza:American"));
        assertNotEquals(before, axioms());

        history.undo();
        assertEquals(before, axioms());
        assertFalse(history.canUndo(), "one KGCL run must be exactly one undo step");
    }

    @Test
    void redoRestoresTheWholeRun() {
        applyAsProtege("move pizza:Margherita from pizza:NamedPizza to pizza:VegetarianPizza\n"
                       + "remove synonym 'pizza margherita' for pizza:Margherita");
        Set<OWLAxiom> after = axioms();

        history.undo();
        history.redo();
        assertEquals(after, axioms());
    }

    @Test
    void twoRunsAreTwoUndoSteps() {
        Set<OWLAxiom> before = axioms();
        applyAsProtege("create exact synonym 'queen margherita' for pizza:Margherita");
        Set<OWLAxiom> afterFirst = axioms();
        applyAsProtege("remove definition for pizza:Margherita");

        history.undo();
        assertEquals(afterFirst, axioms());
        history.undo();
        assertEquals(before, axioms());
    }

    @Test
    void undoBringsBackADeletedClass() {
        Set<OWLAxiom> before = axioms();
        applyAsProtege("delete pizza:Margherita");
        assertFalse(pizza.ontology.containsClassInSignature(pizza.cls("Margherita").getIRI()));

        history.undo();
        assertEquals(before, axioms());
    }

    @Test
    void minimisingDoesNotChangeTheResult() {
        String kgcl = "rename pizza:Margherita from 'margherita' to 'margherita pizza'\n"
                      + "change definition of pizza:Margherita to 'The classic pizza.'";
        Pizza plain = new Pizza();
        plain.manager.applyChanges(plain.prepare(kgcl).getOwlChanges());

        applyAsProtege(kgcl);
        assertEquals(new HashSet<>(plain.ontology.getAxioms()), axioms());
    }

    @Test
    void removingAndAddingBackTheSameEdgeLeavesProtegeNothingToApply() {
        KgclChangeset cs = pizza.prepare("delete edge pizza:Margherita rdfs:subClassOf pizza:NamedPizza\n"
                                         + "create edge pizza:Margherita rdfs:subClassOf pizza:NamedPizza");

        assertEquals(2, cs.getOwlChanges().size());
        assertTrue(new ChangeListMinimizer().getMinimisedChanges(cs.getOwlChanges()).isEmpty());
    }
}
