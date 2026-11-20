package edu.stanford.protege.kgcl;

import org.incenp.obofoundry.kgcl.model.PlaceUnder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.reasoner.structural.StructuralReasonerFactory;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChangeDescriberTest {

    private final Pizza pizza = new Pizza();

    private ChangeDescription describe(String kgcl) {
        ReviewItem item = ReviewSession.open(kgcl, pizza.ontology,
                                             new StructuralReasonerFactory().createReasoner(pizza.ontology))
                                       .getItems().get(0);
        return ChangeDescriber.describe(item, pizza.ontology, IRI::getShortForm);
    }

    private static List<String> titles(ChangeDescription d) {
        return d.getSections().stream().map(ChangeDescription.Section::getTitle).collect(Collectors.toList());
    }

    /** One example of each command of the text grammar: its summary, and its sections. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "rename pizza:Margherita from 'margherita' to 'queen margherita' | 'margherita' → 'queen margherita' | Label",
        "create narrow synonym 'margarita' for pizza:Margherita | + synonym 'margarita' (narrow) | Synonyms",
        "remove synonym 'pizza margherita' for pizza:Margherita | − synonym 'pizza margherita' (exact) | Synonyms",
        "change synonym from 'pizza margherita' to 'pizza regina' for pizza:Margherita"
            + " | synonym 'pizza margherita' → 'pizza regina' | Synonyms",
        "add definition 'A pizza from the US.' to pizza:American | + definition | Definition",
        "remove definition for pizza:Margherita | − definition | Definition",
        "change definition of pizza:Margherita to 'With basil.' | definition changed | Definition",
        "obsolete pizza:American | obsolete American | Label, Parents, Deprecated",
        "obsolete pizza:American with replacement pizza:Margherita"
            + " | obsolete American → Margherita | Label, Parents, Replaced by, Deprecated",
        "obsolete pizza:American with alternative pizza:Margherita"
            + " | obsolete American | Label, Parents, Consider, Deprecated",
        "delete pizza:NamedPizza | delete NamedPizza (5 axioms) | Label, Parents",
        "create class pizza:Hawaiian 'hawaiian' | + new class 'hawaiian' | Label",
        "create relation pizza:hasBase 'has base' | + new relation 'has base' | Label",
        "create instance pizza:MyLunch 'my lunch' | + new instance 'my lunch' | Label",
        "create edge pizza:Margherita rdfs:subClassOf pizza:VegetarianPizza"
            + " | Margherita —is a→ VegetarianPizza | Parents",
        "create edge pizza:Margherita pizza:hasTopping pizza:TomatoTopping"
            + " | Margherita —hasTopping→ TomatoTopping | hasTopping",
        "delete edge pizza:Margherita rdfs:subClassOf pizza:NamedPizza"
            + " | Margherita —is a→ NamedPizza removed | Parents",
        "change relationship between pizza:MozzarellaTopping and pizza:Food from pizza:hasIngredient"
            + " to pizza:hasTopping | hasIngredient → hasTopping between MozzarellaTopping and Food"
            + " | hasIngredient, hasTopping",
        "move pizza:Margherita from pizza:NamedPizza to pizza:VegetarianPizza"
            + " | Margherita: NamedPizza → VegetarianPizza | Parents",
        "deepen pizza:American from pizza:NamedPizza to pizza:Margherita | American: NamedPizza → Margherita | Parents",
        "shallow pizza:Margherita from pizza:NamedPizza to pizza:Pizza | Margherita: NamedPizza → Pizza | Parents",
        "add pizza:Margherita to subset pizza:classic | + subset classic | Subsets",
    })
    void everyCommandHasItsDescription(String kgcl, String summary, String sections) {
        ChangeDescription d = describe(kgcl);

        assertTrue(d.isDescribed());
        assertEquals(summary, d.getSummary());
        assertEquals(List.of(sections.split(", ")), titles(d));
        assertTrue(d.getBefore() != null && d.getAfter() != null);
    }

    @Test
    void changeAnnotation() {
        pizza.manager.addAxiom(pizza.ontology, pizza.factory.getOWLAnnotationAssertionAxiom(
                pizza.factory.getOWLAnnotationProperty(IRI.create(Pizza.NS + "classic")),
                IRI.create(Pizza.NS + "Margherita"), pizza.factory.getOWLLiteral("yes")));

        ChangeDescription d = describe("change annotation of pizza:Margherita with pizza:classic from 'yes' to 'no'");

        assertEquals("classic: 'yes' → 'no'", d.getSummary());
        assertEquals(List.of("classic"), titles(d));
    }

    @Test
    void removeFromSubsetAndUnobsolete() {
        pizza.apply("add pizza:Margherita to subset pizza:classic\nobsolete pizza:American");

        assertEquals("− subset classic", describe("remove pizza:Margherita from subset pizza:classic").getSummary());
        ChangeDescription unobsolete = describe("unobsolete pizza:American");
        assertEquals("unobsolete American", unobsolete.getSummary());
        assertEquals(List.of("Label", "Deprecated"), titles(unobsolete));
    }

    @Test
    void aSecondDefinitionIsWarnedAbout() {
        ChangeDescription d = describe("add definition 'Another.' to pizza:Margherita");

        assertEquals(List.of("Margherita already has a definition; KGCL adds a second one."), d.getWarnings());
    }

    @Test
    void aDeleteWarnsAboutSubclassesAndTheAnnotationsItRemovesToo() {
        pizza.manager.addAxiom(pizza.ontology, pizza.factory.getOWLAnnotationAssertionAxiom(
                pizza.factory.getRDFSSeeAlso(), IRI.create(Pizza.NS + "Margherita"), IRI.create(Pizza.NS + "NamedPizza")));

        assertEquals(List.of("2 subclasses would lose this parent.",
                             "1 annotation elsewhere that points to NamedPizza would be removed too."),
                     describe("delete pizza:NamedPizza").getWarnings());
    }

    @Test
    void theAfterSideShowsTheChange() {
        ChangeDescription d = describe("rename pizza:Margherita from 'margherita' to 'queen margherita'");
        ChangeDescription.Section label = d.getSections().get(0);

        assertEquals(2, label.select(d.getBefore()).size());
        assertEquals(1, d.getAfter().notIn(d.getBefore()).size());
        assertFalse(label.select(d.getAfter()).equals(label.select(d.getBefore())));
    }

    @Test
    void problemLinesShowTheLineAndNothingAfter() {
        for (String kgcl : List.of("rename pizza:Pizza from 'nope' to 'pie'",   // rejected
                                   "delete pizza:Calzone",                      // nothing to do
                                   "renam pizza:Pizza from 'pizza' to 'x'")) {  // syntax error
            ChangeDescription d = describe(kgcl);

            assertEquals(kgcl, d.getSummary());
            assertNull(d.getBefore());
            assertNull(d.getAfter());
            assertTrue(d.getSections().isEmpty());
        }
    }

    @Test
    void aTypeWithoutItsOwnDescriptionFallsBackToTheLine() {
        // PlaceUnder has no text form, so it cannot come from a KGCL text; made by hand here.
        ReviewItem item = new ReviewItem(1, 1, "(place under)", new PlaceUnder(), ReviewItem.Status.WILL_APPLY,
                                         null, List.of(), List.of(), IRI.create(Pizza.NS + "Margherita"), Set.of());

        ChangeDescription d = ChangeDescriber.describe(item, pizza.ontology, IRI::getShortForm);

        assertFalse(d.isDescribed());
        assertEquals("(place under)", d.getSummary());
    }
}
