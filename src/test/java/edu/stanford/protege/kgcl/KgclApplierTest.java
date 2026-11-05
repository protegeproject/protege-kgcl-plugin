package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;
import org.protege.editor.owl.model.OWLModelManager;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.model.OWLOntologyChange;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KgclApplierTest {

    private final Pizza pizza = new Pizza();
    // What Protégé was asked to apply, one list per applyChanges call.
    private final List<List<OWLOntologyChange>> calls = new ArrayList<>();

    /** Stands in for Protégé: applies through the ontology's manager and records each call. */
    @SuppressWarnings("unchecked")
    private final OWLModelManager modelManager = (OWLModelManager) Proxy.newProxyInstance(
            OWLModelManager.class.getClassLoader(), new Class<?>[] {OWLModelManager.class}, (proxy, method, args) -> {
                if (method.getName().equals("applyChanges")) {
                    List<OWLOntologyChange> changes = new ArrayList<>((List<OWLOntologyChange>) args[0]);
                    calls.add(changes);
                    pizza.manager.applyChanges(changes);
                    return null;
                }
                throw new UnsupportedOperationException(method.getName());
            });

    @Test
    void appliesTheListAsOneEditAndSkipsRejectedLines() {
        KgclChangeset cs = pizza.prepare("create exact synonym 'a' for pizza:Margherita\n"
                                         + "rename pizza:Pizza from 'nope' to 'pie'\n"
                                         + "delete pizza:American");

        String message = KgclApplier.apply(modelManager, cs);

        assertEquals(1, calls.size(), "one applyChanges call is one undo step");
        assertEquals(cs.getOwlChanges(), calls.get(0));
        assertFalse(pizza.ontology.containsClassInSignature(IRI.create(Pizza.NS + "American")));
        assertTrue(message.startsWith("Applied"), message);
    }

    @Test
    void appliesNothingWhenALineHasASyntaxError() {
        KgclChangeset cs = pizza.prepare("create exact synonym 'a' for pizza:Margherita\n"
                                         + "renam pizza:Pizza from 'pizza' to 'x'");

        String message = KgclApplier.apply(modelManager, cs);

        assertTrue(calls.isEmpty());
        assertTrue(message.startsWith("Nothing applied."), message);
    }
}
