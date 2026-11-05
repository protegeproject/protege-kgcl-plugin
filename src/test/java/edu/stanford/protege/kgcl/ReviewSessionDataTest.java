package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.model.OWLOntologyChange;
import org.semanticweb.owlapi.reasoner.structural.StructuralReasonerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ReviewSessionDataTest {

    private static final ReviewSession.DataKey<Boolean> FLAG = new ReviewSession.DataKey<>("flag");
    private static final ReviewSession.DataKey<String> NOTE = new ReviewSession.DataKey<>("note");

    private final Pizza pizza = new Pizza();

    private ReviewSession open(String kgcl) {
        return ReviewSession.open(kgcl, pizza.ontology, new StructuralReasonerFactory().createReasoner(pizza.ontology));
    }

    @Test
    void dataIsKeptPerItemAndKey() {
        ReviewSession session = open("delete pizza:American\ndelete pizza:Margherita");
        ReviewItem first = session.getItems().get(0);
        ReviewItem second = session.getItems().get(1);

        session.putData(first, FLAG, true);
        session.putData(first, NOTE, "keep the parent");
        assertEquals(true, session.getData(first, FLAG));
        assertEquals("keep the parent", session.getData(first, NOTE));
        assertNull(session.getData(second, FLAG));
        session.putData(first, FLAG, null);
        assertNull(session.getData(first, FLAG));
        assertEquals("keep the parent", session.getData(first, NOTE));
    }

    @Test
    void listenersHearEveryChangeWithItsItem() {
        ReviewSession session = open("delete pizza:American");
        ReviewItem item = session.getItems().get(0);
        List<Integer> heard = new ArrayList<>();
        session.addDataListener(i -> heard.add(i.getLine()));

        session.putData(item, FLAG, true);
        session.putData(item, FLAG, null);
        assertEquals(List.of(1, 1), heard);
    }

    @Test
    void anItemOfAnotherSessionIsRefused() {
        ReviewSession session = open("delete pizza:American");
        ReviewItem other = open("delete pizza:American").getItems().get(0);

        assertThrows(IllegalArgumentException.class, () -> session.putData(other, FLAG, true));
        assertThrows(IllegalArgumentException.class, () -> session.getData(other, FLAG));
    }

    @Test
    void eachItemKeepsItsOwnAxiomsSoASubsetCanBeApplied() {
        ReviewSession session = open("delete pizza:American\n"
                                     + "create exact synonym 'regina' for pizza:Margherita\n"
                                     + "rename pizza:Pizza from 'nope' to 'pie'");
        Set<Object> fromItems = new HashSet<>();
        int count = 0;
        for (ReviewItem item : session.getItems()) {
            fromItems.addAll(item.getAddedAxioms());
            fromItems.addAll(item.getRemovedAxioms());
            count += item.getAddedAxioms().size() + item.getRemovedAxioms().size();
        }
        Set<Object> fromChangeset = new HashSet<>();
        for (OWLOntologyChange change : session.getChangeset().getOwlChanges()) {
            fromChangeset.add(change.getAxiom());
        }

        // Every axiom the whole list would change belongs to exactly one item.
        assertEquals(fromChangeset, fromItems);
        assertEquals(session.getChangeset().getOwlChanges().size(), count);
        assertEquals(0, session.getItems().get(2).getAddedAxioms().size());
    }
}
