package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.model.AddImport;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.model.OWLClass;
import org.semanticweb.owlapi.model.OWLOntology;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Changes that would add axioms about classes that are not in the ontology. */
class UnknownClassTest {

    private final Pizza pizza = new Pizza();

    @Test
    void anEdgeToAnUnknownClassIsRejected() {
        KgclChangeset cs = pizza.prepare("create edge pizza:Margherita rdfs:subClassOf pizza:Calzone");

        assertEquals(1, cs.getRejectedChanges().size());
        assertEquals("Class <" + Pizza.NS + "Calzone> is not in the ontology", cs.getRejectedChanges().get(0).getReason());
        assertTrue(cs.getOwlChanges().isEmpty());
        assertFalse(cs.canApply());
    }

    @Test
    void aRestrictionOnAnUnknownClassIsRejected() {
        KgclChangeset cs = pizza.prepare("create edge pizza:Margherita pizza:hasTopping pizza:PineappleTopping");

        assertEquals(1, cs.getRejectedChanges().size());
    }

    @Test
    void aClassCreatedEarlierInTheTextIsKnown() {
        pizza.apply("create class pizza:Calzone 'calzone'\n"
                    + "create edge pizza:Margherita rdfs:subClassOf pizza:Calzone");

        assertTrue(pizza.isSubClassOf("Margherita", "Calzone"));
    }

    @Test
    void aRejectedDuplicateCreationDoesNotBlockLaterLines() {
        KgclChangeset cs = pizza.prepare("create class pizza:Margherita 'margherita again'\n"
                                         + "create edge pizza:American rdfs:subClassOf pizza:Margherita");

        assertEquals(1, cs.getRejectedChanges().size(), "only the duplicate creation");
        assertTrue(cs.canApply(), "Margherita exists, so the edge is fine");
    }

    @Test
    void owlThingIsAlwaysKnown() {
        pizza.apply("create edge pizza:Food rdfs:subClassOf owl:Thing");

        assertTrue(pizza.ontology.containsAxiom(pizza.factory.getOWLSubClassOfAxiom(
                pizza.cls("Food"), pizza.factory.getOWLThing())));
    }

    @Test
    void aClassDeletedByAnEarlierLineIsUnknown() {
        KgclChangeset cs = pizza.prepare("delete pizza:American\n"
                                         + "create edge pizza:Margherita rdfs:subClassOf pizza:American");

        assertEquals(1, cs.getRejectedChanges().size());
        assertEquals("Class <" + Pizza.NS + "American> is not in the ontology", cs.getRejectedChanges().get(0).getReason());
    }

    @Test
    void anUnknownReplacementIsRejected() {
        KgclChangeset cs = pizza.prepare("obsolete pizza:American with replacement pizza:Calzone");

        assertEquals(1, cs.getRejectedChanges().size());
        assertEquals("<" + Pizza.NS + "Calzone> is not in the ontology", cs.getRejectedChanges().get(0).getReason());
    }

    @Test
    void aKnownReplacementIsAccepted() {
        assertTrue(pizza.prepare("obsolete pizza:American with replacement pizza:Margherita").canApply());
    }

    @Test
    void anAnnotationEdgeToAnUnknownNodeIsRejected() {
        KgclChangeset cs = pizza.prepare("create edge pizza:Margherita pizza:classic pizza:Calzone");

        assertEquals(1, cs.getRejectedChanges().size());
    }

    @Test
    void anAnnotationEdgeToAKnownNodeIsAccepted() {
        assertTrue(pizza.prepare("create edge pizza:Margherita pizza:classic pizza:American").canApply());
    }

    @Test
    void aClassFromAnImportedOntologyIsKnown() throws Exception {
        OWLOntology bases = pizza.manager.createOntology(IRI.create("http://example.invalid/ontologies/bases.owl"));
        OWLClass crust = pizza.factory.getOWLClass(IRI.create("http://example.invalid/ontologies/bases.owl#Crust"));
        pizza.manager.addAxiom(bases, pizza.factory.getOWLDeclarationAxiom(crust));
        pizza.manager.applyChange(new AddImport(pizza.ontology,
                pizza.factory.getOWLImportsDeclaration(bases.getOntologyID().getOntologyIRI().get())));

        KgclChangeset cs = pizza.prepare("create edge pizza:Margherita rdfs:subClassOf <" + crust.getIRI() + ">");

        assertTrue(cs.getRejectedChanges().isEmpty(), cs.getRejectedChanges().toString());
        assertTrue(cs.canApply());
    }
}
