package edu.stanford.protege.kgcl;

import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.model.OWLAnnotationAssertionAxiom;
import org.semanticweb.owlapi.model.OWLAxiom;
import org.semanticweb.owlapi.model.OWLLiteral;
import org.semanticweb.owlapi.model.OWLOntology;
import org.semanticweb.owlapi.model.parameters.Imports;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Makes {@code getReferencingAxioms(IRI, Imports.INCLUDED)} fast. KGCL-Java asks it for every
 * delete and obsolete, and OWL API 4 answers it by going through every axiom in the ontology:
 * about 40 ms on an ontology the size of GO (see musen-lab/protege#71). Here it is answered from
 * an index built once, with the same axioms OWL API would return.
 */
final class ReferenceIndex {

    private ReferenceIndex() {
    }

    /**
     * Returns the ontology as seen through the index. Every other call goes to the ontology
     * itself. The index is built now, so it is only right until the ontology changes; OWL changes
     * made with the returned object name it, not the ontology, and must be re-created.
     */
    static OWLOntology wrap(OWLOntology ontology) {
        Map<IRI, Set<OWLAxiom>> byIri = new HashMap<>();
        int seen = 0;
        for (OWLAxiom axiom : ontology.getAxioms(Imports.INCLUDED)) {
            if (++seen % 10_000 == 0) {
                KgclChangeset.checkCancelled();
            }
            Set<IRI> iris = new HashSet<>();
            axiom.getSignature().forEach(entity -> iris.add(entity.getIRI()));
            if (axiom instanceof OWLAnnotationAssertionAxiom) {
                OWLAnnotationAssertionAxiom assertion = (OWLAnnotationAssertionAxiom) axiom;
                // OWL API counts the subject, and a literal value's datatype, but not an IRI value.
                if (assertion.getSubject() instanceof IRI) {
                    iris.add((IRI) assertion.getSubject());
                }
                if (assertion.getValue() instanceof OWLLiteral) {
                    iris.add(((OWLLiteral) assertion.getValue()).getDatatype().getIRI());
                }
            }
            iris.forEach(iri -> byIri.computeIfAbsent(iri, k -> new HashSet<>()).add(axiom));
        }
        return (OWLOntology) Proxy.newProxyInstance(
                OWLOntology.class.getClassLoader(), new Class<?>[] {OWLOntology.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getReferencingAxioms") && args != null && args.length == 2
                        && args[0] instanceof IRI && args[1] == Imports.INCLUDED) {
                        return new HashSet<>(byIri.getOrDefault((IRI) args[0], Set.of()));
                    }
                    try {
                        return method.invoke(ontology, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }
}
