package edu.stanford.protege.kgcl;

import edu.stanford.protege.kgcl.EntityFacts.Fact;
import edu.stanford.protege.kgcl.EntityFacts.Kind;
import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.model.OWLAxiom;
import org.semanticweb.owlapi.model.OWLLiteral;
import org.semanticweb.owlapi.reasoner.structural.StructuralReasonerFactory;
import org.semanticweb.owlapi.vocab.OWLRDFVocabulary;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EntityFactsTest {

    private static final IRI LABEL = OWLRDFVocabulary.RDFS_LABEL.getIRI();

    private final Pizza pizza = new Pizza();

    private IRI iri(String name) {
        return IRI.create(Pizza.NS + name);
    }

    private ReviewItem item(String kgcl) {
        return ReviewSession.open(kgcl, pizza.ontology, new StructuralReasonerFactory().createReasoner(pizza.ontology))
                            .getItems().get(0);
    }

    private EntityFacts after(ReviewItem item) {
        return EntityFacts.after(item.getSubject(), pizza.ontology, item.getAddedAxioms(), item.getRemovedAxioms());
    }

    private static List<String> literals(List<Fact> facts) {
        return facts.stream().map(f -> ((OWLLiteral) f.getValue()).getLiteral()).collect(Collectors.toList());
    }

    @Test
    void beforeListsWhatTheOntologySays() {
        EntityFacts margherita = EntityFacts.before(iri("Margherita"), pizza.ontology);

        assertTrue(margherita.exists());
        assertEquals(List.of("Margherita", "margherita"), literals(margherita.getFacts(Kind.ANNOTATION, LABEL)));
        assertEquals(List.of("pizza margherita"),
                     literals(margherita.getFacts(Kind.ANNOTATION, IRI.create(Pizza.SYNONYM))));
        assertEquals(List.of("A pizza with tomato and mozzarella."),
                     literals(margherita.getFacts(Kind.ANNOTATION, IRI.create(Pizza.DEFINITION))));
        assertEquals(List.of(pizza.factory.getOWLClass(iri("NamedPizza"))),
                     margherita.getFacts(Kind.PARENT, null).stream().map(Fact::getValue).collect(Collectors.toList()));
    }

    @Test
    void aSomeRestrictionIsARelation() {
        List<Fact> relations = EntityFacts.before(iri("MozzarellaTopping"), pizza.ontology).getFacts(Kind.RELATION, null);

        assertEquals(1, relations.size());
        assertEquals(iri("hasIngredient"), relations.get(0).getProperty());
        assertEquals(pizza.factory.getOWLClass(iri("Food")), relations.get(0).getValue());
    }

    @Test
    void afterARenameTheLabelDiffers() {
        ReviewItem rename = item("rename pizza:Margherita from 'margherita' to 'pizza margherita'");
        EntityFacts before = EntityFacts.before(iri("Margherita"), pizza.ontology);
        EntityFacts after = after(rename);

        assertEquals(List.of("pizza margherita"), literals(after.notIn(before)));
        assertEquals(List.of("margherita"), literals(before.notIn(after)));
    }

    @Test
    void afterAMoveTheParentDiffers() {
        EntityFacts after = after(item("move pizza:Margherita from pizza:NamedPizza to pizza:VegetarianPizza"));

        assertEquals(List.of(pizza.factory.getOWLClass(iri("VegetarianPizza"))),
                     after.getFacts(Kind.PARENT, null).stream().map(Fact::getValue).collect(Collectors.toList()));
    }

    @Test
    void afterADeleteTheEntityIsGone() {
        EntityFacts after = after(item("delete pizza:American"));

        assertFalse(after.exists());
        assertTrue(after.getFacts().isEmpty());
    }

    @Test
    void beforeACreationTheEntityDoesNotExist() {
        ReviewItem create = item("create class pizza:Hawaiian 'hawaiian'");

        assertFalse(EntityFacts.before(iri("Hawaiian"), pizza.ontology).exists());
        EntityFacts after = after(create);
        assertTrue(after.exists());
        assertEquals(List.of("hawaiian"), literals(after.getFacts(Kind.ANNOTATION, LABEL)));
    }

    @Test
    void anAxiomAboutAnotherEntityIsNotCounted() {
        // The move removes and adds Margherita's parent axioms; NamedPizza's own facts do not change.
        ReviewItem move = item("move pizza:Margherita from pizza:NamedPizza to pizza:VegetarianPizza");

        assertEquals(EntityFacts.before(iri("NamedPizza"), pizza.ontology).getFacts(),
                     EntityFacts.after(iri("NamedPizza"), pizza.ontology, move.getAddedAxioms(),
                                       move.getRemovedAxioms()).getFacts());
    }

    @Test
    void computingAfterChangesNothing() {
        Set<OWLAxiom> axioms = new HashSet<>(pizza.ontology.getAxioms());

        after(item("delete pizza:American"));

        assertEquals(axioms, pizza.ontology.getAxioms());
    }
}
