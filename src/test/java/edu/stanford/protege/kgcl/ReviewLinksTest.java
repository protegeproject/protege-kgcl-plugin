package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.reasoner.structural.StructuralReasonerFactory;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReviewLinksTest {

    private final Pizza pizza = new Pizza();

    private List<ReviewItem> items(String kgcl) {
        return ReviewSession.open(kgcl, pizza.ontology, new StructuralReasonerFactory().createReasoner(pizza.ontology))
                            .getItems();
    }

    private IRI iri(String name) {
        return IRI.create(Pizza.NS + name);
    }

    @Test
    void theHierarchyFollowsAnExistingSubject() {
        assertEquals(iri("Margherita"), items("rename pizza:Margherita from 'margherita' to 'x'").get(0).getFollow());
    }

    @Test
    void aDeletedClassIsStillFollowedSinceNothingIsApplied() {
        assertEquals(iri("American"), items("delete pizza:American").get(0).getFollow());
    }

    @Test
    void aNewClassIsFollowedToTheParentTheListGivesIt() {
        List<ReviewItem> items = items("create class pizza:Hawaiian 'hawaiian'\n"
                                       + "create edge pizza:Hawaiian rdfs:subClassOf pizza:NamedPizza");

        assertEquals(iri("NamedPizza"), items.get(0).getFollow());
        assertEquals(iri("NamedPizza"), items.get(1).getFollow());
    }

    @Test
    void aChainOfNewClassesIsFollowedToTheFirstExistingOne() {
        List<ReviewItem> items = items("create class pizza:Calzone 'calzone'\n"
                                       + "create class pizza:FoldedPizza 'folded pizza'\n"
                                       + "create edge pizza:Calzone rdfs:subClassOf pizza:FoldedPizza\n"
                                       + "create edge pizza:FoldedPizza rdfs:subClassOf pizza:Pizza");

        assertEquals(iri("Pizza"), items.get(0).getFollow());
    }

    @Test
    void aNewClassWithoutAParentHasNothingToFollow() {
        assertNull(items("create class pizza:Hawaiian 'hawaiian'").get(0).getFollow());
    }

    @Test
    void aSyntaxErrorHasNothingToFollow() {
        assertNull(items("renam pizza:Margherita from 'margherita' to 'x'").get(0).getFollow());
    }

    @Test
    void aLineSaysWhichEarlierLinesCreateWhatItUses() {
        List<ReviewItem> items = items("create class pizza:Hawaiian 'hawaiian'\n"
                                       + "create class pizza:Calzone 'calzone'\n"
                                       + "create edge pizza:Hawaiian rdfs:subClassOf pizza:Calzone\n"
                                       + "create exact synonym 'ham and pineapple' for pizza:Hawaiian\n"
                                       + "create exact synonym 'folded' for pizza:Margherita");

        assertTrue(items.get(0).getUsesCreatedOn().isEmpty(), "a line does not depend on itself");
        assertEquals(List.of(1, 2), items.get(2).getUsesCreatedOn());
        assertEquals(List.of(1), items.get(3).getUsesCreatedOn());
        assertTrue(items.get(4).getUsesCreatedOn().isEmpty());
    }

    @Test
    void manyNewClassesAreLinkedQuickly() {
        // Found in Protégé: looking up each new class's parents in every line made 20,000 lines take ~12 s.
        StringBuilder kgcl = new StringBuilder();
        for (int i = 0; i < 20_000; i++) {
            kgcl.append("create class pizza:New").append(i).append(" 'new ").append(i).append("'\n");
        }
        long start = System.nanoTime();
        List<ReviewItem> items = items(kgcl.toString());
        long millis = (System.nanoTime() - start) / 1_000_000;

        assertEquals(20_000, items.size());
        assertTrue(millis < 5_000, "took " + millis + " ms");
    }

    @Test
    void theDescriptionSaysSo() {
        List<ReviewItem> items = items("create class pizza:Hawaiian 'hawaiian'\n"
                                       + "create edge pizza:Hawaiian rdfs:subClassOf pizza:NamedPizza");

        assertEquals(List.of("Uses an entity created on line 1."),
                     ChangeDescriber.describe(items.get(1), pizza.ontology, IRI::getShortForm).getWarnings());
    }
}
