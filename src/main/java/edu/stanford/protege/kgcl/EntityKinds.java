package edu.stanford.protege.kgcl;

import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.model.OWLDataFactory;
import org.semanticweb.owlapi.model.OWLEntity;

import java.util.List;

/**
 * The entities an IRI can name: one of each kind. Used instead of
 * {@code OWLOntology.getEntitiesInSignature(IRI)}, which on OWL API 5 builds the ontology's whole
 * signature on every call (about 2 ms on a 10,000-class ontology). Asking the ontology about each
 * of these six, with its indexed lookups, gives the same answer.
 */
final class EntityKinds {

    private EntityKinds() {
    }

    /** The class first, then the properties, the individual and the datatype. */
    static List<OWLEntity> of(IRI iri, OWLDataFactory factory) {
        return List.of(factory.getOWLClass(iri), factory.getOWLObjectProperty(iri), factory.getOWLDataProperty(iri),
                       factory.getOWLAnnotationProperty(iri), factory.getOWLNamedIndividual(iri),
                       factory.getOWLDatatype(iri));
    }
}
