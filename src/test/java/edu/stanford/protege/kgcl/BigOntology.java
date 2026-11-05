package edu.stanford.protege.kgcl;

import org.semanticweb.owlapi.apibinding.OWLManager;
import org.semanticweb.owlapi.formats.TurtleDocumentFormat;
import org.semanticweb.owlapi.model.AddAxiom;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.model.OWLAnnotationProperty;
import org.semanticweb.owlapi.model.OWLAxiom;
import org.semanticweb.owlapi.model.OWLClass;
import org.semanticweb.owlapi.model.OWLDataFactory;
import org.semanticweb.owlapi.model.OWLObjectProperty;
import org.semanticweb.owlapi.model.OWLOntology;
import org.semanticweb.owlapi.model.OWLOntologyChange;
import org.semanticweb.owlapi.model.OWLOntologyCreationException;
import org.semanticweb.owlapi.model.OWLOntologyManager;
import org.semanticweb.owlapi.vocab.OWLRDFVocabulary;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/**
 * A generated ontology of about the size and shape (not the content) of GO, and long change
 * lists for it, for the speed tests (#70). The same as the #71 spike's: 50,000 classes in a tree
 * with 10 children per class, each with a label, an exact synonym, a definition and a note; every
 * 7th in subset S1, every 5th deprecated, every 11th with a seeAlso, every 13th part of the next.
 */
final class BigOntology {

    static final String NS = "http://example.invalid/big#";
    static final int CLASSES = 50_000;
    private static final int FAN_OUT = 10;

    /** One KGCL line for each command and variant of the text grammar, about class j. */
    private static final List<IntFunction<String>> KINDS = List.of(
            j -> "rename big:C" + j + " from 'term " + j + "' to 'renamed " + j + "'",
            j -> "obsolete big:C" + j,
            j -> "obsolete big:C" + j + " with replacement big:C" + (j + 1),
            j -> "unobsolete big:C" + j,
            j -> "delete big:C" + j,
            j -> "create exact synonym 'new syn " + j + "' for big:C" + j,
            j -> "remove synonym 'syn " + j + "' for big:C" + j,
            j -> "change synonym from 'syn " + j + "' to 'syn " + j + " b' for big:C" + j,
            j -> "add definition 'Another definition.' to big:C" + j,
            j -> "remove definition for big:C" + j,
            j -> "change definition of big:C" + j + " to 'New definition " + j + ".'",
            j -> "create class big:N" + j + " 'new term " + j + "'",
            j -> "create edge big:C" + j + " big:partOf big:C" + (j + 2),
            j -> "delete edge big:C" + j + " rdfs:subClassOf big:C" + parent(j),
            j -> "change relationship between big:C" + j + " and big:C" + (j + 1) + " from big:partOf to big:hasPart",
            j -> "change annotation of big:C" + j + " with big:note from 'note " + j + "' to 'note " + j + " b'",
            j -> "move big:C" + j + " from big:C" + parent(j) + " to big:C" + (j + 3),
            // deepen: the new parent is below the old one (a sibling); shallow: above it (the grandparent).
            j -> "deepen big:C" + j + " from big:C" + parent(j) + " to big:C" + sibling(j),
            j -> "shallow big:C" + j + " from big:C" + parent(j) + " to big:C" + parent(parent(j)),
            j -> "add big:C" + j + " to subset big:S1",
            j -> "remove big:C" + j + " from subset big:S1",
            j -> "create exact synonym 'by label " + j + "' for 'term " + j + "'");

    final OWLOntology ontology;

    BigOntology() throws OWLOntologyCreationException {
        OWLOntologyManager manager = OWLManager.createOWLOntologyManager();
        OWLDataFactory df = manager.getOWLDataFactory();
        ontology = manager.createOntology(IRI.create("http://example.invalid/big"));
        TurtleDocumentFormat format = new TurtleDocumentFormat();
        format.setPrefix("big:", NS);
        format.setPrefix("rdfs:", "http://www.w3.org/2000/01/rdf-schema#");
        manager.setOntologyFormat(ontology, format);

        OWLAnnotationProperty label = df.getRDFSLabel();
        OWLAnnotationProperty synonym = df.getOWLAnnotationProperty(IRI.create(Pizza.SYNONYM));
        OWLAnnotationProperty definition = df.getOWLAnnotationProperty(IRI.create(Pizza.DEFINITION));
        OWLAnnotationProperty inSubset = df.getOWLAnnotationProperty(IRI.create(Pizza.IN_SUBSET));
        OWLAnnotationProperty note = df.getOWLAnnotationProperty(IRI.create(NS + "note"));
        OWLAnnotationProperty deprecated = df.getOWLAnnotationProperty(OWLRDFVocabulary.OWL_DEPRECATED.getIRI());
        OWLObjectProperty partOf = df.getOWLObjectProperty(IRI.create(NS + "partOf"));
        OWLObjectProperty hasPart = df.getOWLObjectProperty(IRI.create(NS + "hasPart"));
        IRI subset = IRI.create(NS + "S1");

        List<OWLAxiom> axioms = new ArrayList<>();
        for (OWLAnnotationProperty p : List.of(synonym, definition, inSubset, note)) {
            axioms.add(df.getOWLDeclarationAxiom(p));
        }
        axioms.add(df.getOWLDeclarationAxiom(partOf));
        axioms.add(df.getOWLDeclarationAxiom(hasPart));
        for (int i = 0; i < CLASSES; i++) {
            OWLClass c = df.getOWLClass(IRI.create(NS + "C" + i));
            axioms.add(df.getOWLDeclarationAxiom(c));
            if (i > 0) {
                axioms.add(df.getOWLSubClassOfAxiom(c, df.getOWLClass(IRI.create(NS + "C" + parent(i)))));
            }
            axioms.add(df.getOWLAnnotationAssertionAxiom(label, c.getIRI(), df.getOWLLiteral("term " + i)));
            axioms.add(df.getOWLAnnotationAssertionAxiom(synonym, c.getIRI(), df.getOWLLiteral("syn " + i)));
            axioms.add(df.getOWLAnnotationAssertionAxiom(definition, c.getIRI(),
                                                         df.getOWLLiteral("Definition of term " + i + ".")));
            axioms.add(df.getOWLAnnotationAssertionAxiom(note, c.getIRI(), df.getOWLLiteral("note " + i)));
            if (i % 7 == 0) {
                axioms.add(df.getOWLAnnotationAssertionAxiom(inSubset, c.getIRI(), subset));
            }
            if (i % 5 == 0) {
                axioms.add(df.getOWLAnnotationAssertionAxiom(deprecated, c.getIRI(), df.getOWLLiteral(true)));
            }
            if (i % 11 == 0 && i + 2 < CLASSES) {
                axioms.add(df.getOWLAnnotationAssertionAxiom(df.getRDFSSeeAlso(), c.getIRI(),
                                                             IRI.create(NS + "C" + (i + 2))));
            }
            if (i % 13 == 0 && i + 1 < CLASSES) {
                axioms.add(df.getOWLSubClassOfAxiom(c, df.getOWLObjectSomeValuesFrom(
                        partOf, df.getOWLClass(IRI.create(NS + "C" + (i + 1))))));
            }
        }
        List<OWLOntologyChange> adds = new ArrayList<>();
        axioms.forEach(ax -> adds.add(new AddAxiom(ontology, ax)));
        manager.applyChanges(adds);
    }

    /** n lines cycling through every command, each about a different class, spread over the tree. */
    static String mixed(int n) {
        StringBuilder kgcl = new StringBuilder();
        for (int i = 0; i < n; i++) {
            kgcl.append(KINDS.get(i % KINDS.size()).apply(1_000 + i * 4)).append('\n');
        }
        return kgcl.toString();
    }

    private static int parent(int i) {
        return (i - 1) / FAN_OUT;
    }

    private static int sibling(int i) {
        int first = parent(i) * FAN_OUT + 1;
        return i == first ? i + 1 : first;
    }
}
