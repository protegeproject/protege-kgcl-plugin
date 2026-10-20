package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.model.AddImport;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.model.OWLClass;
import org.semanticweb.owlapi.model.OWLOntology;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * kgcl-core 1.0.4 behaviour that surprises a user. Each test pins the current behaviour, so that
 * a library upgrade that changes it fails here and gets a deliberate look. Where kgcl-core gives
 * no explanation, our report says the change has no effect.
 */
class KgclCoreQuirksTest {

    private final Pizza pizza = new Pizza();

    /** kgcl-core produces nothing and rejects nothing; our report flags it as having no effect. */
    private void assertSilentlyIgnored(String kgcl) {
        KgclChangeset cs = pizza.prepare(kgcl);

        assertEquals(1, cs.getChanges().size(), "it parses");
        assertTrue(cs.getOwlChanges().isEmpty(), "it does nothing");
        assertTrue(cs.getRejectedChanges().isEmpty(), "and kgcl-core says nothing");
        assertEquals("1 KGCL change → 0 OWL changes. 1 change has no effect.", ChangesetReport.summary(cs));
    }

    @Test
    void deletingAnUnknownClassIsSilentlyIgnored() {
        assertSilentlyIgnored("delete pizza:Calzone");
    }

    @Test
    void deleteOnlyKnowsClasses() {
        assertSilentlyIgnored("delete pizza:hasTopping");
    }

    @Test
    void unobsoletingAnUnknownClassIsSilentlyIgnored() {
        assertSilentlyIgnored("unobsolete pizza:Calzone");
    }

    @Test
    void anExistingSynonymIsSilentlyIgnored() {
        assertSilentlyIgnored("create exact synonym 'pizza margherita' for pizza:Margherita");
    }

    @Test
    void anUndeclaredPrefixIsReportedAsAMissingClass() {
        KgclChangeset cs = pizza.prepare("create edge foo:A rdfs:subClassOf pizza:Pizza");

        assertTrue(cs.getSyntaxErrors().isEmpty(), "not a syntax error");
        assertEquals("Class <foo:A> not found in signature", cs.getRejectedChanges().get(0).getReason());
    }

    @Test
    void addingADefinitionWhenThereIsOneAddsASecondOne() {
        pizza.apply("add definition 'Another definition.' to pizza:Margherita");

        // OBO allows one definition per term; "change definition" is the command that replaces it.
        assertEquals(2, pizza.values("Margherita", Pizza.DEFINITION).size());
    }

    @Test
    void anEdgeToAClassFromAnImportedOntologyIsRejected() throws Exception {
        OWLOntology bases = pizza.manager.createOntology(IRI.create("http://example.invalid/ontologies/bases.owl"));
        OWLClass crust = pizza.factory.getOWLClass(IRI.create("http://example.invalid/ontologies/bases.owl#Crust"));
        pizza.manager.addAxiom(bases, pizza.factory.getOWLDeclarationAxiom(crust));
        pizza.manager.applyChange(new AddImport(pizza.ontology,
                pizza.factory.getOWLImportsDeclaration(bases.getOntologyID().getOntologyIRI().get())));

        // kgcl-java looks for an edge's classes in the ontology only, not in its imports.
        assertEquals("Class <" + crust.getIRI() + "> not found in signature",
                     pizza.prepare("create edge pizza:Margherita rdfs:subClassOf <" + crust.getIRI() + ">")
                          .getRejectedChanges().get(0).getReason());
    }

    @Test
    void anEdgeToOwlThingIsRejected() {
        // owl:Thing is not in the ontology's signature unless an axiom mentions it.
        assertEquals("Class <http://www.w3.org/2002/07/owl#Thing> not found in signature",
                     pizza.prepare("create edge pizza:Food rdfs:subClassOf owl:Thing")
                          .getRejectedChanges().get(0).getReason());
    }
}
