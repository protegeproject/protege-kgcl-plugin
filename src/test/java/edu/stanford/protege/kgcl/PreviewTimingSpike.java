package edu.stanford.protege.kgcl;

import org.incenp.obofoundry.kgcl.KGCLReader;
import org.incenp.obofoundry.kgcl.owl.OntologyBasedLabelResolver;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.apibinding.OWLManager;
import org.semanticweb.owlapi.formats.TurtleDocumentFormat;
import org.semanticweb.owlapi.model.AddAxiom;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.model.OWLAnnotationAssertionAxiom;
import org.semanticweb.owlapi.model.OWLAnnotationProperty;
import org.semanticweb.owlapi.model.OWLAxiom;
import org.semanticweb.owlapi.model.OWLClass;
import org.semanticweb.owlapi.model.OWLDataFactory;
import org.semanticweb.owlapi.model.OWLObjectProperty;
import org.semanticweb.owlapi.model.OWLOntology;
import org.semanticweb.owlapi.model.OWLOntologyChange;
import org.semanticweb.owlapi.model.OWLOntologyCreationException;
import org.semanticweb.owlapi.model.OWLOntologyManager;
import org.semanticweb.owlapi.model.parameters.Imports;
import org.semanticweb.owlapi.reasoner.OWLReasoner;
import org.semanticweb.owlapi.reasoner.structural.StructuralReasonerFactory;
import org.semanticweb.owlapi.vocab.OWLRDFVocabulary;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.IntFunction;

/**
 * T6.4 spike (#71): how long KgclChangeset.prepare takes on large change lists, and what
 * kgcl-java tells us about source lines. Not a regular test: the name does not end in "Test", so
 * surefire skips it. Run it with
 * {@code mvn test -Dtest=PreviewTimingSpike -Dsurefire.failIfNoSpecifiedTests=false}.
 */
class PreviewTimingSpike {

    static final String NS = "http://example.invalid/big#";
    static final int CLASSES = 50_000;
    static final int FAN_OUT = 10;

    static OWLOntology ontology;
    static OWLReasoner reasoner;

    /** One KGCL line for each command and variant of the grammar, about class index j. */
    static final Map<String, IntFunction<String>> KINDS = new LinkedHashMap<>();

    static {
        KINDS.put("rename", j -> "rename big:C" + j + " from 'term " + j + "' to 'renamed " + j + "'");
        KINDS.put("obsolete", j -> "obsolete big:C" + j);
        KINDS.put("obsolete with replacement", j -> "obsolete big:C" + j + " with replacement big:C" + (j + 1));
        KINDS.put("unobsolete", j -> "unobsolete big:C" + j);
        KINDS.put("delete", j -> "delete big:C" + j);
        KINDS.put("create synonym", j -> "create exact synonym 'new syn " + j + "' for big:C" + j);
        KINDS.put("remove synonym", j -> "remove synonym 'syn " + j + "' for big:C" + j);
        KINDS.put("change synonym", j -> "change synonym from 'syn " + j + "' to 'syn " + j + " b' for big:C" + j);
        KINDS.put("add definition", j -> "add definition 'Another definition.' to big:C" + j);
        KINDS.put("remove definition", j -> "remove definition for big:C" + j);
        KINDS.put("change definition", j -> "change definition of big:C" + j + " to 'New definition " + j + ".'");
        KINDS.put("create class", j -> "create class big:N" + j + " 'new term " + j + "'");
        KINDS.put("create edge", j -> "create edge big:C" + j + " big:partOf big:C" + (j + 2));
        KINDS.put("delete edge", j -> "delete edge big:C" + j + " rdfs:subClassOf big:C" + parent(j));
        KINDS.put("change relationship", j -> "change relationship between big:C" + j + " and big:C" + (j + 1)
                                              + " from big:partOf to big:hasPart");
        KINDS.put("change annotation", j -> "change annotation of big:C" + j + " with big:note from 'note " + j
                                            + "' to 'note " + j + " b'");
        KINDS.put("move", j -> "move big:C" + j + " from big:C" + parent(j) + " to big:C" + (j + 3));
        // deepen: the new parent is below the old one (a sibling); shallow: above it (the grandparent).
        KINDS.put("deepen", j -> "deepen big:C" + j + " from big:C" + parent(j) + " to big:C" + sibling(j));
        KINDS.put("shallow", j -> "shallow big:C" + j + " from big:C" + parent(j) + " to big:C" + parent(parent(j)));
        KINDS.put("add to subset", j -> "add big:C" + j + " to subset big:S1");
        KINDS.put("remove from subset", j -> "remove big:C" + j + " from subset big:S1");
        KINDS.put("label as id", j -> "create exact synonym 'by label " + j + "' for 'term " + j + "'");
    }

    static int parent(int i) {
        return (i - 1) / FAN_OUT;
    }

    static int sibling(int i) {
        int first = parent(i) * FAN_OUT + 1;
        return i == first ? i + 1 : first;
    }

    /**
     * About 50,000 classes in a tree with 10 children per class, each with a label, an exact
     * synonym, a definition and a note; every 7th in subset S1, every 5th deprecated, every 13th
     * part of the next one. Roughly the shape (not the content) of GO.
     */
    @BeforeAll
    static void buildOntology() throws OWLOntologyCreationException {
        long start = System.nanoTime();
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
        reasoner = new StructuralReasonerFactory().createReasoner(ontology);
        System.out.printf("ontology: %,d classes, %,d axioms, built in %,d ms%n",
                          ontology.getClassesInSignature().size(), ontology.getAxiomCount(), ms(start));
    }

    /** n lines cycling through every kind, each about a different class. */
    static String mixed(int n) {
        List<IntFunction<String>> kinds = new ArrayList<>(KINDS.values());
        StringBuilder kgcl = new StringBuilder();
        for (int i = 0; i < n; i++) {
            kgcl.append(kinds.get(i % kinds.size()).apply(target(i))).append('\n');
        }
        return kgcl.toString();
    }

    /** n lines of one kind, each about a different class. */
    static String only(IntFunction<String> kind, int n) {
        StringBuilder kgcl = new StringBuilder();
        for (int i = 0; i < n; i++) {
            kgcl.append(kind.apply(target(i))).append('\n');
        }
        return kgcl.toString();
    }

    /** Spreads lines over the tree, away from the root, so no two lines touch the same class. */
    static int target(int i) {
        return 1_000 + i * 4;
    }

    static long ms(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    static long usedHeap() {
        Runtime rt = Runtime.getRuntime();
        for (int i = 0; i < 3; i++) {
            System.gc();
        }
        return rt.totalMemory() - rt.freeMemory();
    }

    static Map<String, Integer> statuses(KgclChangeset cs) {
        Map<String, Integer> counts = new TreeMap<>();
        if (!cs.getSyntaxErrors().isEmpty()) {
            counts.put("syntax errors", cs.getSyntaxErrors().size());
        }
        for (KgclChangeset.Result r : cs.getResults()) {
            String status = r.isRejected() ? "rejected" : r.isAlreadyTrue() ? "already true"
                    : r.hasNoEffect() ? "nothing to do" : "will apply";
            counts.merge(status, 1, Integer::sum);
        }
        return counts;
    }

    @Test
    void mixedLists() {
        // Warm up the JIT, so the first measurement is not mostly class loading.
        KgclChangeset.prepare(mixed(2_000), ontology, reasoner);
        for (int n : new int[] {1_000, 10_000}) {
            String kgcl = mixed(n);
            long before = usedHeap();
            long start = System.nanoTime();
            KgclChangeset cs = KgclChangeset.prepare(kgcl, ontology, reasoner);
            long took = ms(start);
            long heap = usedHeap() - before;
            System.out.printf("mixed %,6d lines: %,6d ms, %,5d MB kept, %s%n", n, took, heap >> 20, statuses(cs));
        }
    }

    @Test
    void perKind() {
        int n = 500;
        KgclChangeset.prepare(mixed(2_000), ontology, reasoner);
        Map<String, Long> times = new LinkedHashMap<>();
        for (Map.Entry<String, IntFunction<String>> kind : KINDS.entrySet()) {
            String kgcl = only(kind.getValue(), n);
            long start = System.nanoTime();
            KgclChangeset cs = KgclChangeset.prepare(kgcl, ontology, reasoner);
            long took = ms(start);
            times.put(kind.getKey(), took);
            System.out.printf("%-26s %,5d lines: %,6d ms (%.2f ms/line) %s%n", kind.getKey(), n, took,
                              (double) took / n, statuses(cs));
        }
        long total = times.values().stream().mapToLong(Long::longValue).sum();
        times.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(5)
             .forEach(e -> System.out.printf("  share %-26s %4.1f%%%n", e.getKey(), 100.0 * e.getValue() / total));
    }

    /**
     * kgcl-java's Change has no source line, and one syntax error anywhere means no changes at
     * all. Reading line by line with read(text, false) keeps the changes so far, so each line maps
     * to its changes and the good lines survive a bad one.
     */
    @Test
    void sourceLinesAndErrors() {
        String kgcl = mixed(10_000);
        String broken = kgcl.replaceFirst("rename big:C1000 ", "renam big:C1000 ");

        List<org.incenp.obofoundry.kgcl.KGCLSyntaxError> errors = new ArrayList<>();
        int whole = org.incenp.obofoundry.kgcl.KGCLHelper.parse(broken, KgclChangeset.prefixesOf(ontology), errors,
                                                               new OntologyBasedLabelResolver(ontology)).size();
        System.out.printf("whole text with one bad line: %,d changes, %d errors (first: %s)%n", whole,
                          errors.size(), errors.get(0));

        long start = System.nanoTime();
        int changes = org.incenp.obofoundry.kgcl.KGCLHelper.parse(kgcl, KgclChangeset.prefixesOf(ontology), null,
                                                                 new OntologyBasedLabelResolver(ontology)).size();
        System.out.printf("parse whole text:  %,6d changes in %,5d ms%n", changes, ms(start));

        start = System.nanoTime();
        KGCLReader reader = new KGCLReader();
        reader.setPrefixManager(KgclChangeset.prefixesOf(ontology));
        reader.setLabelResolver(new OntologyBasedLabelResolver(ontology));
        String[] lines = broken.split("\n");
        int[] lineOfChange = new int[lines.length];
        int bad = 0;
        for (int i = 0; i < lines.length; i++) {
            int sizeBefore = reader.getChangeSet().size();
            if (!reader.read(lines[i] + "\n", false)) {
                bad++;
            }
            for (int c = sizeBefore; c < reader.getChangeSet().size(); c++) {
                lineOfChange[c] = i + 1;
            }
        }
        System.out.printf("parse line by line: %,6d changes, %d bad lines in %,5d ms; change 2 is on line %d%n",
                          reader.getChangeSet().size(), bad, ms(start), lineOfChange[1]);
    }

    @Test
    void signatureLookups() {
        // delete collects every axiom that mentions the class; how slow is that lookup on its own?
        OWLClass c = ontology.getOWLOntologyManager().getOWLDataFactory().getOWLClass(IRI.create(NS + "C1234"));
        long start = System.nanoTime();
        int found = 0;
        for (int i = 0; i < 10_000; i++) {
            found += ontology.getReferencingAxioms(c, Imports.INCLUDED).size();
        }
        System.out.printf("10,000 getReferencingAxioms(class): %,d ms (%d axioms each)%n", ms(start), found / 10_000);

        // DirectOWLTranslator passes the IRI, not the class. In OWL API 4 that is another path.
        start = System.nanoTime();
        found = 0;
        for (int i = 0; i < 100; i++) {
            found += ontology.getReferencingAxioms(c.getIRI(), Imports.INCLUDED).size();
        }
        System.out.printf("100 getReferencingAxioms(IRI): %,d ms (%d axioms each)%n", ms(start), found / 100);
    }

    /**
     * The ontology as kgcl-java sees it, except that getReferencingAxioms(IRI) is answered from
     * an index built once: every axiom by the IRIs it mentions (its entities, and IRIs used as an
     * annotation subject). OWL API 4 answers that call by scanning every axiom.
     */
    static OWLOntology indexed(OWLOntology real) {
        Map<IRI, Set<OWLAxiom>> byIri = new HashMap<>();
        for (OWLAxiom ax : real.getAxioms(Imports.INCLUDED)) {
            Set<IRI> iris = new HashSet<>();
            ax.getSignature().forEach(e -> iris.add(e.getIRI()));
            if (ax instanceof OWLAnnotationAssertionAxiom) {
                OWLAnnotationAssertionAxiom a = (OWLAnnotationAssertionAxiom) ax;
                // The subject only: OWL API 4 does not count an IRI used as an annotation value.
                if (a.getSubject() instanceof IRI) {
                    iris.add((IRI) a.getSubject());
                }
            }
            iris.forEach(iri -> byIri.computeIfAbsent(iri, k -> new HashSet<>()).add(ax));
        }
        return (OWLOntology) Proxy.newProxyInstance(
                OWLOntology.class.getClassLoader(), new Class<?>[] {OWLOntology.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getReferencingAxioms") && args != null && args.length == 2
                        && args[0] instanceof IRI) {
                        return new HashSet<>(byIri.getOrDefault((IRI) args[0], Set.of()));
                    }
                    try {
                        return method.invoke(real, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    @Test
    void indexedLookupGivesTheSameAnswersFaster() {
        long start = System.nanoTime();
        OWLOntology fast = indexed(ontology);
        System.out.printf("index built in %,d ms%n", ms(start));

        // Same axioms as the slow call, for classes, properties, a subset IRI and an unknown IRI.
        List<IRI> sample = new ArrayList<>();
        for (int i = 0; i < CLASSES; i += 250) {
            sample.add(IRI.create(NS + "C" + i));
        }
        for (int i = 2; i < CLASSES; i += 11 * 250) {
            sample.add(IRI.create(NS + "C" + i)); // the value of C(i-2)'s seeAlso
        }
        for (String local : List.of("S1", "partOf", "hasPart", "note", "nothing")) {
            sample.add(IRI.create(NS + local));
        }
        sample.add(IRI.create(Pizza.SYNONYM));
        int mismatches = 0;
        for (IRI iri : sample) {
            if (!ontology.getReferencingAxioms(iri, Imports.INCLUDED).equals(fast.getReferencingAxioms(iri, Imports.INCLUDED))) {
                mismatches++;
                Set<OWLAxiom> a = ontology.getReferencingAxioms(iri, Imports.INCLUDED);
                Set<OWLAxiom> b = fast.getReferencingAxioms(iri, Imports.INCLUDED);
                System.out.println("  differs: " + iri + " slow " + a.size() + " fast " + b.size());
                a.stream().filter(x -> !b.contains(x)).limit(2).forEach(x -> System.out.println("    only slow: " + x));
                b.stream().filter(x -> !a.contains(x)).limit(2).forEach(x -> System.out.println("    only fast: " + x));
            }
        }
        System.out.printf("same axioms for %d of %d IRIs%n", sample.size() - mismatches, sample.size());

        // Same outcome for every line, and the time with the index.
        String kgcl = mixed(10_000);
        KgclChangeset slow = KgclChangeset.prepare(kgcl, ontology, reasoner);
        start = System.nanoTime();
        KgclChangeset quick = KgclChangeset.prepare(kgcl, fast, reasoner);
        long took = ms(start);
        int differ = 0;
        for (int i = 0; i < slow.getResults().size(); i++) {
            KgclChangeset.Result a = slow.getResults().get(i);
            KgclChangeset.Result b = quick.getResults().get(i);
            boolean same = Objects.equals(a.getRejectionReason(), b.getRejectionReason())
                           && a.hasNoEffect() == b.hasNoEffect() && a.isAlreadyTrue() == b.isAlreadyTrue()
                           && new HashSet<>(axioms(a)).equals(new HashSet<>(axioms(b)));
            if (!same) {
                if (differ++ < 3) {
                    System.out.println("  line " + (i + 1) + ": " + kgcl.split("\n")[i]);
                    System.out.println("    slow " + a.getRejectionReason() + " " + axioms(a));
                    System.out.println("    fast " + b.getRejectionReason() + " " + axioms(b));
                }
            }
        }
        System.out.printf("mixed 10,000 lines with the index: %,d ms, %s, %d lines differ%n", took,
                          statuses(quick), differ);

        start = System.nanoTime();
        KgclChangeset deletes = KgclChangeset.prepare(only(KINDS.get("delete"), 10_000), fast, reasoner);
        System.out.printf("10,000 deletes with the index: %,d ms, %s%n", ms(start), statuses(deletes));
    }

    static List<String> axioms(KgclChangeset.Result r) {
        List<String> out = new ArrayList<>();
        r.getOwlChanges().forEach(c -> out.add((c.isAddAxiom() ? "+" : "-") + c.getAxiom()));
        return out;
    }
}
