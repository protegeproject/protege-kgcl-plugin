package edu.stanford.protege.kgcl;

import org.incenp.obofoundry.kgcl.model.Change;
import org.incenp.obofoundry.kgcl.owl.DirectOWLTranslator;
import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.reasoner.structural.StructuralReasonerFactory;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * kgcl-core 1.0.3 behaviour that surprises a user. Each test pins the current behaviour, so that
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
    void changingADefinitionToTheTextItAlreadyHasDeletesIt() {
        pizza.apply("change definition of pizza:Margherita to 'A pizza with tomato and mozzarella.'");

        // Data loss. The translator removes the old definition, then skips adding the new one
        // because the ontology (not yet changed) already contains it.
        // Reported upstream: https://github.com/gouttegd/kgcl-java/issues/10
        assertEquals(java.util.Set.of(), pizza.values("Margherita", Pizza.DEFINITION));
    }

    @Test
    void createEdgeAcceptsAnUnknownObjectClass() {
        // Checked on kgcl-core's translator directly: the plugin itself rejects this (UnknownClassTest).
        List<String> reasons = new ArrayList<>();
        DirectOWLTranslator translator = new DirectOWLTranslator(pizza.ontology,
                new StructuralReasonerFactory().createReasoner(pizza.ontology));
        translator.addRejectListener((change, reason) -> reasons.add(reason));
        Change edge = pizza.prepare("create edge pizza:Margherita rdfs:subClassOf pizza:Calzone").getChanges().get(0);

        // The subject is checked (an unknown subject is rejected), the object is not: the edge
        // points at a class that does not exist.
        // Reported upstream: https://github.com/gouttegd/kgcl-java/issues/11
        assertEquals(1, edge.accept(translator).size());
        assertTrue(reasons.isEmpty());
    }
}
