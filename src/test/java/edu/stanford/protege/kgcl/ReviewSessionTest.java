package edu.stanford.protege.kgcl;

import org.incenp.obofoundry.kgcl.model.NodeMove;
import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.model.OWLAxiom;
import org.semanticweb.owlapi.model.OWLEntity;
import org.semanticweb.owlapi.model.OWLOntologyChange;
import org.semanticweb.owlapi.reasoner.structural.StructuralReasonerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static edu.stanford.protege.kgcl.ReviewItem.Status.ALREADY_TRUE;
import static edu.stanford.protege.kgcl.ReviewItem.Status.NOTHING_TO_DO;
import static edu.stanford.protege.kgcl.ReviewItem.Status.REJECTED;
import static edu.stanford.protege.kgcl.ReviewItem.Status.SYNTAX_ERROR;
import static edu.stanford.protege.kgcl.ReviewItem.Status.WILL_APPLY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReviewSessionTest {

    private static final String EVERY_STATUS = String.join("\n",
            "create exact synonym 'a' for pizza:Margherita",
            "create edge pizza:Margherita rdfs:subClassOf pizza:NamedPizza",
            "delete pizza:Calzone",
            "rename pizza:Pizza from 'nope' to 'pie'",
            "renam pizza:Pizza from 'pizza' to 'x'",
            "# a comment",
            "move pizza:Margherita from pizza:NamedPizza to pizza:VegetarianPizza");

    private final Pizza pizza = new Pizza();

    private ReviewSession open(String kgcl) {
        return ReviewSession.open(kgcl, pizza.ontology, new StructuralReasonerFactory().createReasoner(pizza.ontology));
    }

    private IRI iri(String name) {
        return IRI.create(Pizza.NS + name);
    }

    @Test
    void openingChangesNothing() {
        Set<OWLAxiom> before = new HashSet<>(pizza.ontology.getAxioms());
        List<OWLOntologyChange> seen = new ArrayList<>();
        pizza.manager.addOntologyChangeListener(seen::addAll);

        open(EVERY_STATUS);

        assertEquals(before, pizza.ontology.getAxioms());
        assertTrue(seen.isEmpty(), "no change may reach the ontology, so there is nothing to undo");
    }

    @Test
    void oneItemPerLineInTheOrderOfTheText() {
        List<ReviewItem> items = open(EVERY_STATUS).getItems();

        assertEquals(List.of(1, 2, 3, 4, 5, 6), items.stream().map(ReviewItem::getPosition).collect(Collectors.toList()));
        assertEquals(List.of(1, 2, 3, 4, 5, 7), items.stream().map(ReviewItem::getLine).collect(Collectors.toList()));
        assertEquals(List.of(WILL_APPLY, ALREADY_TRUE, NOTHING_TO_DO, REJECTED, SYNTAX_ERROR, WILL_APPLY),
                     items.stream().map(ReviewItem::getStatus).collect(Collectors.toList()));
    }

    @Test
    void anItemSaysWhatItWouldDo() {
        ReviewItem move = open(EVERY_STATUS).getItems().get(5);

        assertEquals("move pizza:Margherita from pizza:NamedPizza to pizza:VegetarianPizza", move.getText());
        assertEquals(NodeMove.class, move.getChangeType());
        assertNull(move.getReason());
        assertEquals(1, move.getAddedAxioms().size());
        assertEquals(1, move.getRemovedAxioms().size());
        assertEquals(iri("Margherita"), move.getSubject());
        assertEquals(List.of(iri("Margherita"), iri("VegetarianPizza"), iri("NamedPizza")),
                     move.getEntities().stream().map(OWLEntity::getIRI).collect(Collectors.toList()));
    }

    @Test
    void rejectionsAndSyntaxErrorsSayWhy() {
        List<ReviewItem> items = open(EVERY_STATUS).getItems();
        ReviewItem rejected = items.get(3);
        ReviewItem error = items.get(4);

        assertNotNull(rejected.getReason());
        assertEquals(iri("Pizza"), rejected.getSubject());
        assertTrue(rejected.getAddedAxioms().isEmpty() && rejected.getRemovedAxioms().isEmpty());

        assertEquals("renam pizza:Pizza from 'pizza' to 'x'", error.getText());
        assertNotNull(error.getReason());
        assertNull(error.getChange());
        assertNull(error.getChangeType());
        assertNull(error.getSubject());
    }

    @Test
    void countsMatchThePreview() {
        ReviewSession session = open(EVERY_STATUS);
        KgclChangeset cs = session.getChangeset();

        assertEquals(cs.getResults().stream().filter(r -> !r.isRejected() && !r.hasNoEffect()).count(),
                     session.getCount(WILL_APPLY));
        assertEquals(cs.getResults().stream().filter(KgclChangeset.Result::isAlreadyTrue).count(),
                     session.getCount(ALREADY_TRUE));
        assertEquals(cs.getResults().stream().filter(r -> r.hasNoEffect() && !r.isAlreadyTrue()).count(),
                     session.getCount(NOTHING_TO_DO));
        assertEquals(cs.getRejectedChanges().size(), session.getCount(REJECTED));
        assertEquals(cs.getSyntaxErrors().stream().map(e -> e.getLine()).distinct().count(),
                     session.getCount(SYNTAX_ERROR));
        assertEquals(List.of(2, 1, 1, 1, 1), List.of(session.getCount(WILL_APPLY), session.getCount(ALREADY_TRUE),
                                                     session.getCount(NOTHING_TO_DO), session.getCount(REJECTED),
                                                     session.getCount(SYNTAX_ERROR)));
    }

    @Test
    void anAutomaticIdIsRejectedOnItsOwnLine() {
        List<ReviewItem> items = open("create exact synonym 'a' for pizza:Margherita\n"
                                      + "create class AUTOID:1 'new pizza'").getItems();

        assertEquals(List.of(REJECTED, REJECTED), items.stream().map(ReviewItem::getStatus).collect(Collectors.toList()));
        assertTrue(items.get(0).getReason().startsWith("Not checked"));
        assertTrue(items.get(1).getReason().startsWith("Automatic IDs"));
        assertEquals(2, items.get(1).getLine());
    }

    @Test
    void aTextOverSeveralLinesIsOneItem() {
        List<ReviewItem> items = open("change definition of pizza:Margherita to 'One.\nTwo.'\n"
                                      + "create exact synonym 'a' for pizza:American").getItems();

        assertEquals(2, items.size());
        assertEquals("change definition of pizza:Margherita to 'One.\nTwo.'", items.get(0).getText());
        assertEquals(3, items.get(1).getLine());
    }

    @Test
    void anEmptyListHasNoItems() {
        ReviewSession session = open("# nothing yet\n\n");

        assertTrue(session.getItems().isEmpty());
        assertEquals(0, session.getCount(WILL_APPLY));
    }
}
