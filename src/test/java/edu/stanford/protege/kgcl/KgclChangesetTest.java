package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.apibinding.OWLManager;
import org.semanticweb.owlapi.io.StringDocumentSource;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.model.OWLClass;
import org.semanticweb.owlapi.model.OWLDataFactory;
import org.semanticweb.owlapi.model.OWLOntology;
import org.semanticweb.owlapi.model.OWLOntologyManager;
import org.semanticweb.owlapi.reasoner.structural.StructuralReasonerFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KgclChangesetTest {

    static final String PIZZA = "http://example.invalid/ontologies/pizza/pizza.owl#";

    static final String TURTLE = String.join("\n",
            "@prefix pizza: <" + PIZZA + "> .",
            "@prefix owl: <http://www.w3.org/2002/07/owl#> .",
            "@prefix rdfs: <http://www.w3.org/2000/01/rdf-schema#> .",
            "<http://example.invalid/ontologies/pizza/pizza.owl> a owl:Ontology .",
            "pizza:Pizza a owl:Class ; rdfs:label \"pizza\" .",
            "pizza:NamedPizza a owl:Class ; rdfs:label \"named pizza\" ; rdfs:subClassOf pizza:Pizza .",
            "pizza:Margherita a owl:Class ; rdfs:label \"margherita\" .");

    private OWLOntologyManager manager;
    private OWLOntology ontology;
    private OWLDataFactory factory;

    @BeforeEach
    void load() throws Exception {
        manager = OWLManager.createOWLOntologyManager();
        ontology = manager.loadOntologyFromOntologyDocument(new StringDocumentSource(TURTLE));
        factory = manager.getOWLDataFactory();
    }

    private KgclChangeset prepare(String kgcl) {
        return KgclChangeset.prepare(kgcl, ontology,
                                     new StructuralReasonerFactory().createReasoner(ontology));
    }

    private OWLClass cls(String name) {
        return factory.getOWLClass(IRI.create(PIZZA + name));
    }

    @Test
    void translatesWithoutApplying() {
        int before = ontology.getAxiomCount();
        KgclChangeset cs = prepare("create edge pizza:Margherita rdfs:subClassOf pizza:NamedPizza");

        assertTrue(cs.canApply());
        assertEquals(1, cs.getChanges().size());
        assertFalse(cs.getOwlChanges().isEmpty());
        assertEquals(before, ontology.getAxiomCount(), "prepare must not touch the ontology");

        manager.applyChanges(cs.getOwlChanges());
        assertTrue(ontology.containsAxiom(factory.getOWLSubClassOfAxiom(cls("Margherita"), cls("NamedPizza"))));
    }

    @Test
    void resolvesLabels() {
        KgclChangeset cs = prepare("rename 'named pizza' from 'named pizza' to 'menu pizza'");

        assertTrue(cs.canApply(), cs.getRejectedChanges().toString());
        manager.applyChanges(cs.getOwlChanges());
        assertTrue(ontology.getAnnotationAssertionAxioms(cls("NamedPizza").getIRI()).stream()
                           .anyMatch(ax -> ax.getValue().toString().contains("menu pizza")));
    }

    @Test
    void reportsSyntaxErrors() {
        KgclChangeset cs = prepare("creat edge pizza:Margherita rdfs:subClassOf pizza:NamedPizza");

        assertFalse(cs.canApply());
        assertFalse(cs.getSyntaxErrors().isEmpty());
        assertEquals(1, cs.getSyntaxErrors().get(0).getLine());
        assertTrue(cs.getOwlChanges().isEmpty());
    }

    @Test
    void reportsRejectedChangesAndKeepsTheRest() {
        KgclChangeset cs = prepare(String.join("\n",
                "rename pizza:Pizza from 'not the label' to 'pie'",
                "create edge pizza:Margherita rdfs:subClassOf pizza:NamedPizza"));

        assertEquals(1, cs.getRejectedChanges().size());
        assertTrue(cs.canApply(), "the accepted change can still be applied");
        assertTrue(cs.render(cs.getRejectedChanges().get(0).getChange()).startsWith("rename pizza:Pizza"));
    }

    @Test
    void acceptsAMissingFinalNewline() {
        KgclChangeset cs = prepare("create edge pizza:Margherita rdfs:subClassOf pizza:NamedPizza\nobsolete pizza:NamedPizza");

        assertTrue(cs.getSyntaxErrors().isEmpty(), cs.getSyntaxErrors().toString());
        assertEquals(2, cs.getChanges().size());
    }

    @Test
    void refusesAutoIds() {
        KgclChangeset cs = prepare("create class AUTOID:1 'new pizza'");

        assertFalse(cs.canApply());
        assertEquals(1, cs.getUnallocatedIds().size());
    }

    @Test
    void usesTheOntologyPrefixes() {
        assertEquals(PIZZA, KgclChangeset.prefixesOf(ontology).getPrefix("pizza:"));
    }
}
