package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.model.OWLClassExpression;
import org.semanticweb.owlapi.model.OWLObjectSomeValuesFrom;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * One test per KGCL command in kgcl-core 1.0.3's grammar, applied to the pizza test ontology. Each
 * test checks the resulting ontology.
 */
class ChangeTypesTest {

    private final Pizza pizza = new Pizza();

    @Test
    void rename() {
        pizza.apply("rename pizza:Margherita from 'margherita' to 'margherita pizza'");

        assertEquals(Set.of("margherita pizza", "Margherita"), pizza.labels("Margherita"));
    }

    @Test
    void renameOnlyTouchesTheMatchingLanguage() {
        pizza.apply("rename pizza:Margherita from 'Margherita'@it to 'Pizza Margherita'@it");

        assertEquals(Set.of("margherita", "Pizza Margherita"), pizza.labels("Margherita"));
    }

    @Test
    void createClass() {
        pizza.apply("create class pizza:Hawaiian 'hawaiian'");

        assertTrue(pizza.ontology.containsClassInSignature(pizza.cls("Hawaiian").getIRI()));
        assertEquals(Set.of("hawaiian"), pizza.labels("Hawaiian"));
    }

    @Test
    void createObjectProperty() {
        pizza.apply("create relation pizza:hasBase 'has base'");

        assertTrue(pizza.ontology.containsObjectPropertyInSignature(IRI.create(Pizza.NS + "hasBase")));
    }

    @Test
    void createIndividual() {
        pizza.apply("create instance pizza:MyLunch 'my lunch'");

        assertTrue(pizza.ontology.containsIndividualInSignature(IRI.create(Pizza.NS + "MyLunch")));
    }

    @Test
    void createAnnotationProperty() {
        pizza.apply("create annotation property pizza:spiciness 'spiciness'");

        assertTrue(pizza.ontology.containsAnnotationPropertyInSignature(IRI.create(Pizza.NS + "spiciness")));
    }

    @Test
    void createEdge() {
        pizza.apply("create edge pizza:Margherita rdfs:subClassOf pizza:VegetarianPizza");

        assertTrue(pizza.isSubClassOf("Margherita", "VegetarianPizza"));
        assertTrue(pizza.isSubClassOf("Margherita", "NamedPizza"), "existing parents stay");
    }

    @Test
    void createEdgeWithAnObjectPropertyMakesAnExistentialRestriction() {
        pizza.apply("create edge pizza:Margherita pizza:hasTopping pizza:TomatoTopping");

        OWLClassExpression restriction = pizza.factory.getOWLObjectSomeValuesFrom(
                pizza.factory.getOWLObjectProperty(IRI.create(Pizza.NS + "hasTopping")), pizza.cls("TomatoTopping"));
        assertTrue(pizza.ontology.containsAxiom(pizza.factory.getOWLSubClassOfAxiom(pizza.cls("Margherita"), restriction)));
    }

    @Test
    void deleteEdge() {
        pizza.apply("delete edge pizza:Margherita rdfs:subClassOf pizza:NamedPizza");

        assertFalse(pizza.isSubClassOf("Margherita", "NamedPizza"));
    }

    @Test
    void deleteEdgeThatIsARestriction() {
        pizza.apply("delete edge pizza:MozzarellaTopping pizza:hasIngredient pizza:Food");

        assertTrue(pizza.ontology.getSubClassAxiomsForSubClass(pizza.cls("MozzarellaTopping")).stream()
                                 .noneMatch(ax -> ax.getSuperClass() instanceof OWLObjectSomeValuesFrom));
        assertTrue(pizza.isSubClassOf("MozzarellaTopping", "PizzaTopping"), "the plain parent stays");
    }

    @Test
    void move() {
        pizza.apply("move pizza:Margherita from pizza:NamedPizza to pizza:VegetarianPizza");

        assertTrue(pizza.isSubClassOf("Margherita", "VegetarianPizza"));
        assertFalse(pizza.isSubClassOf("Margherita", "NamedPizza"));
    }

    @Test
    void deepen() {
        pizza.apply("deepen pizza:VegetarianPizza from pizza:Pizza to pizza:NamedPizza");

        assertTrue(pizza.isSubClassOf("VegetarianPizza", "NamedPizza"));
        assertFalse(pizza.isSubClassOf("VegetarianPizza", "Pizza"));
    }

    @Test
    void deepenRefusesATargetThatIsNotBelowTheOldParent() {
        KgclChangeset cs = pizza.prepare("deepen pizza:VegetarianPizza from pizza:Pizza to pizza:PizzaTopping");

        assertEquals(1, cs.getRejectedChanges().size());
        assertTrue(cs.getOwlChanges().isEmpty());
    }

    @Test
    void shallow() {
        pizza.apply("shallow pizza:Margherita from pizza:NamedPizza to pizza:Pizza");

        assertTrue(pizza.isSubClassOf("Margherita", "Pizza"));
        assertFalse(pizza.isSubClassOf("Margherita", "NamedPizza"));
    }

    @Test
    void changeRelationship() {
        pizza.apply("change relationship between pizza:MozzarellaTopping and pizza:Food"
                    + " from pizza:hasIngredient to pizza:hasTopping");

        OWLClassExpression restriction = pizza.factory.getOWLObjectSomeValuesFrom(
                pizza.factory.getOWLObjectProperty(IRI.create(Pizza.NS + "hasTopping")), pizza.cls("Food"));
        assertTrue(pizza.ontology.containsAxiom(
                pizza.factory.getOWLSubClassOfAxiom(pizza.cls("MozzarellaTopping"), restriction)));
    }

    @Test
    void createSynonym() {
        pizza.apply("create exact synonym 'queen margherita' for pizza:Margherita");

        assertEquals(Set.of("pizza margherita", "queen margherita"), pizza.values("Margherita", Pizza.SYNONYM));
    }

    @Test
    void removeSynonym() {
        pizza.apply("remove synonym 'pizza margherita' for pizza:Margherita");

        assertEquals(Set.of(), pizza.values("Margherita", Pizza.SYNONYM));
    }

    @Test
    void changeSynonym() {
        pizza.apply("change synonym from 'pizza margherita' to 'margherita napoletana' for pizza:Margherita");

        assertEquals(Set.of("margherita napoletana"), pizza.values("Margherita", Pizza.SYNONYM));
    }

    @Test
    void addDefinition() {
        pizza.apply("add definition 'A pizza with tomato, cheese and pepperoni.' to pizza:American");

        assertEquals(Set.of("A pizza with tomato, cheese and pepperoni."), pizza.values("American", Pizza.DEFINITION));
    }

    @Test
    void removeDefinition() {
        pizza.apply("remove definition for pizza:Margherita");

        assertEquals(Set.of(), pizza.values("Margherita", Pizza.DEFINITION));
    }

    @Test
    void changeDefinition() {
        pizza.apply("change definition of pizza:Margherita to 'The classic pizza.'");

        assertEquals(Set.of("The classic pizza."), pizza.values("Margherita", Pizza.DEFINITION));
    }

    @Test
    void changeAnnotation() {
        pizza.apply("change annotation of pizza:Margherita with IAO:0000115"
                    + " from 'A pizza with tomato and mozzarella.' to 'Tomato, mozzarella, basil.'");

        assertEquals(Set.of("Tomato, mozzarella, basil."), pizza.values("Margherita", Pizza.DEFINITION));
    }

    @Test
    void obsolete() {
        pizza.apply("obsolete pizza:American");

        assertTrue(pizza.labels("American").contains("obsolete american"), pizza.labels("American").toString());
        assertTrue(pizza.ontology.getAnnotationAssertionAxioms(pizza.cls("American").getIRI()).stream()
                                 .anyMatch(ax -> ax.isDeprecatedIRIAssertion()));
    }

    @Test
    void obsoleteWithReplacement() {
        pizza.apply("obsolete pizza:American with replacement pizza:Margherita");

        assertEquals(Set.of(Pizza.NS + "Margherita"),
                     pizza.values("American", "http://purl.obolibrary.org/obo/IAO_0100001"));
    }

    @Test
    void unobsolete() {
        pizza.apply("obsolete pizza:American");
        pizza.apply("unobsolete pizza:American");

        assertEquals(Set.of("american"), pizza.labels("American"));
        assertTrue(pizza.ontology.getAnnotationAssertionAxioms(pizza.cls("American").getIRI()).stream()
                                 .noneMatch(ax -> ax.isDeprecatedIRIAssertion()));
    }

    @Test
    void delete() {
        pizza.apply("delete pizza:American");

        assertFalse(pizza.ontology.containsClassInSignature(pizza.cls("American").getIRI()));
    }

    @Test
    void addToSubset() {
        pizza.apply("add pizza:Margherita to subset pizza:classic");

        assertEquals(Set.of(Pizza.NS + "classic"), pizza.values("Margherita", Pizza.IN_SUBSET));
    }

    @Test
    void removeFromSubset() {
        pizza.apply("add pizza:Margherita to subset pizza:classic");
        pizza.apply("remove pizza:Margherita from subset pizza:classic");

        assertEquals(Set.of(), pizza.values("Margherita", Pizza.IN_SUBSET));
    }
}
