package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.reasoner.structural.StructuralReasonerFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KgclReviewViewTest {

    private final Pizza pizza = new Pizza();

    private ReviewSession open(String kgcl) {
        return ReviewSession.open(kgcl, pizza.ontology, new StructuralReasonerFactory().createReasoner(pizza.ontology));
    }

    @Test
    void statusCountsAreInParentheses() {
        assertEquals("will apply (4)", KgclReviewView.countLabel(ReviewItem.Status.WILL_APPLY, 4));
        assertEquals("rejected (0)", KgclReviewView.countLabel(ReviewItem.Status.REJECTED, 0));
    }

    /** The rule the view uses after a check and after Cancel, which brings back the list on show. */
    @Test
    void applyAllIsOnOnlyForAnUpToDateListWithoutSyntaxErrors() {
        assertFalse(KgclReviewView.canApplyAll(null));
        assertTrue(KgclReviewView.canApplyAll(open("create exact synonym 'a' for pizza:Margherita")));
        assertFalse(KgclReviewView.canApplyAll(open("create exact synonym 'a' for pizza:Margherita\nrenam x")));

        ReviewSession edited = open("create exact synonym 'a' for pizza:Margherita");
        pizza.manager.addAxiom(pizza.ontology, pizza.factory.getOWLDeclarationAxiom(
                pizza.factory.getOWLClass(IRI.create(Pizza.NS + "Hawaiian"))));
        assertFalse(KgclReviewView.canApplyAll(edited));
    }
}
