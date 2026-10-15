package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What a line can see of the lines before it in the same KGCL text. kgcl-core translates the whole
 * text before anything is applied and remembers only the entities that earlier lines create. The
 * plugin rejects a line that would act on something an earlier line removed, so that a text gives
 * the same result as running its lines one by one, or is refused.
 */
class BatchSemanticsTest {

    private final Pizza pizza = new Pizza();

    @Test
    void aClassCreatedEarlierCanBeUsedById() {
        pizza.apply(String.join("\n",
                "create class pizza:Hawaiian 'hawaiian'",
                "create edge pizza:Hawaiian rdfs:subClassOf pizza:NamedPizza",
                "add definition 'Ham and pineapple.' to pizza:Hawaiian"));

        assertTrue(pizza.isSubClassOf("Hawaiian", "NamedPizza"));
        assertEquals(Set.of("Ham and pineapple."), pizza.values("Hawaiian", Pizza.DEFINITION));
    }

    @Test
    void aClassCreatedEarlierCanBeUsedByItsNewLabel() {
        pizza.apply("create class pizza:Hawaiian 'hawaiian'\n"
                    + "create edge 'hawaiian' rdfs:subClassOf pizza:NamedPizza");

        assertTrue(pizza.isSubClassOf("Hawaiian", "NamedPizza"));
    }

    @Test
    void anEdgeAddedEarlierIsNotSeenByALaterMove() {
        KgclChangeset cs = pizza.prepare(
                "create edge pizza:Margherita rdfs:subClassOf pizza:VegetarianPizza\n"
                + "move pizza:Margherita from pizza:VegetarianPizza to pizza:Pizza");

        assertEquals(1, cs.getRejectedChanges().size());
        assertTrue(cs.render(cs.getRejectedChanges().get(0).getChange()).startsWith("move"));
        assertTrue(cs.canApply(), "the edge creation still applies");
    }

    @Test
    void theSameLinesWorkAsTwoSeparateRuns() {
        pizza.apply("create edge pizza:Margherita rdfs:subClassOf pizza:VegetarianPizza");
        pizza.apply("move pizza:Margherita from pizza:VegetarianPizza to pizza:Pizza");

        assertTrue(pizza.isSubClassOf("Margherita", "Pizza"));
        assertFalse(pizza.isSubClassOf("Margherita", "VegetarianPizza"));
    }

    @Test
    void changesAreTranslatedBeforeAnythingIsApplied() {
        int before = pizza.ontology.getAxiomCount();

        pizza.prepare("create class pizza:Hawaiian 'hawaiian'\nobsolete pizza:American");

        assertEquals(before, pizza.ontology.getAxiomCount());
    }

    @Test
    void aLineCannotActOnAnEdgeAnEarlierLineDeleted() {
        KgclChangeset cs = pizza.prepare("delete edge pizza:Margherita rdfs:subClassOf pizza:NamedPizza\n"
                                         + "move pizza:Margherita from pizza:NamedPizza to pizza:VegetarianPizza");

        assertEquals(1, cs.getRejectedChanges().size());
        assertTrue(cs.render(cs.getRejectedChanges().get(0).getChange()).startsWith("move"));
    }

    @Test
    void aSecondIdenticalRemovalIsRejected() {
        KgclChangeset cs = pizza.prepare("remove synonym 'pizza margherita' for pizza:Margherita\n"
                                         + "remove synonym 'pizza margherita' for pizza:Margherita");

        assertEquals(1, cs.getRejectedChanges().size(), "as it would be in a second run");
        assertEquals(1, cs.getOwlChanges().size());
    }

    @Test
    void creatingTheSameClassTwiceRejectsTheSecond() {
        KgclChangeset cs = pizza.prepare("create class pizza:Calzone 'calzone'\n"
                                         + "create class pizza:Calzone 'calzone 2'");

        assertEquals(1, cs.getRejectedChanges().size());
        assertEquals("Class <" + Pizza.NS + "Calzone> already exists", cs.getRejectedChanges().get(0).getReason());
        pizza.manager.applyChanges(cs.getOwlChanges());
        assertEquals(java.util.Set.of("calzone"), pizza.labels("Calzone"));
    }

    @Test
    void creatingTheSamePropertyTwiceRejectsTheSecond() {
        KgclChangeset cs = pizza.prepare("create relation pizza:hasBase 'has base'\n"
                                         + "create relation pizza:hasBase 'has base 2'");

        assertEquals(1, cs.getRejectedChanges().size());
    }
}
