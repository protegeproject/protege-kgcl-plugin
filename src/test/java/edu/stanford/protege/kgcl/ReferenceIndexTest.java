package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.model.AddImport;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.model.OWLAnnotation;
import org.semanticweb.owlapi.model.OWLClass;
import org.semanticweb.owlapi.model.OWLEntity;
import org.semanticweb.owlapi.model.OWLOntology;
import org.semanticweb.owlapi.model.OWLOntologyChange;
import org.semanticweb.owlapi.model.parameters.Imports;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReferenceIndexTest {

    private final Pizza pizza = new Pizza();

    private IRI iri(String name) {
        return IRI.create(Pizza.NS + name);
    }

    private void assertSameAnswers(OWLOntology ontology, List<IRI> iris) {
        OWLOntology indexed = ReferenceIndex.wrap(ontology);
        for (IRI iri : iris) {
            assertEquals(ontology.getReferencingAxioms(iri, Imports.INCLUDED),
                         indexed.getReferencingAxioms(iri, Imports.INCLUDED), iri.toString());
        }
    }

    @Test
    void sameAxiomsAsOwlApiForEveryEntity() {
        List<IRI> iris = new ArrayList<>();
        for (OWLEntity entity : pizza.ontology.getSignature(Imports.INCLUDED)) {
            iris.add(entity.getIRI());
        }
        iris.add(iri("NotThere"));
        iris.add(IRI.create("http://www.w3.org/2001/XMLSchema#string"));
        iris.add(IRI.create("http://www.w3.org/1999/02/22-rdf-syntax-ns#langString"));
        assertSameAnswers(pizza.ontology, iris);
    }

    @Test
    void anIriUsedAsAnAnnotationValueIsCounted() {
        // As in OWL API 5: "Margherita seeAlso American" references American (OWL API 4 said no).
        pizza.manager.addAxiom(pizza.ontology, pizza.factory.getOWLAnnotationAssertionAxiom(
                pizza.factory.getRDFSSeeAlso(), iri("Margherita"), iri("American")));
        pizza.manager.addAxiom(pizza.ontology, pizza.factory.getOWLAnnotationAssertionAxiom(
                pizza.factory.getRDFSSeeAlso(), iri("Margherita"), iri("OnlyAValue")));

        assertSameAnswers(pizza.ontology, List.of(iri("Margherita"), iri("American"), iri("OnlyAValue")));
        assertEquals(1, ReferenceIndex.wrap(pizza.ontology).getReferencingAxioms(iri("OnlyAValue"), Imports.INCLUDED)
                                      .size());
    }

    @Test
    void anIriInsideAnAxiomsAnnotationIsCounted() {
        // OWL API 5 also looks inside the annotations on an axiom, at any depth.
        OWLAnnotation inner = pizza.factory.getOWLAnnotation(pizza.factory.getRDFSSeeAlso(), iri("Deeper"));
        OWLAnnotation outer = pizza.factory.getOWLAnnotation(pizza.factory.getRDFSSeeAlso(), iri("InAnnotation"),
                Set.of(inner));
        pizza.manager.addAxiom(pizza.ontology, pizza.factory.getOWLSubClassOfAxiom(
                pizza.factory.getOWLClass(iri("Margherita")), pizza.factory.getOWLClass(iri("NamedPizza")),
                Set.of(outer)));

        assertSameAnswers(pizza.ontology, List.of(iri("Margherita"), iri("InAnnotation"), iri("Deeper")));
    }

    @Test
    void axiomsInImportedOntologiesAreFound() throws Exception {
        OWLOntology imported = pizza.manager.createOntology(IRI.create("http://example.invalid/imported"));
        OWLClass margherita = pizza.factory.getOWLClass(iri("Margherita"));
        pizza.manager.addAxiom(imported, pizza.factory.getOWLSubClassOfAxiom(
                margherita, pizza.factory.getOWLClass(iri("Imported"))));
        pizza.manager.applyChange(new AddImport(pizza.ontology,
                pizza.factory.getOWLImportsDeclaration(imported.getOntologyID().getOntologyIRI().get())));

        assertSameAnswers(pizza.ontology, List.of(iri("Margherita"), iri("Imported")));
    }

    @Test
    void otherCallsGoToTheOntology() {
        OWLOntology indexed = ReferenceIndex.wrap(pizza.ontology);

        assertEquals(pizza.ontology.getAxiomCount(), indexed.getAxiomCount());
        assertEquals(pizza.ontology.getOntologyID(), indexed.getOntologyID());
        assertSame(pizza.manager, indexed.getOWLOntologyManager());
    }

    @Test
    void preparedChangesNameTheOntologyItselfAndApply() {
        KgclChangeset cs = pizza.prepare("delete pizza:American\nobsolete pizza:Margherita");

        assertTrue(cs.canApply());
        for (OWLOntologyChange change : cs.getOwlChanges()) {
            assertSame(pizza.ontology, change.getOntology());
        }
        pizza.manager.applyChanges(cs.getOwlChanges());
        assertFalse(pizza.ontology.containsClassInSignature(iri("American")));
    }
}
