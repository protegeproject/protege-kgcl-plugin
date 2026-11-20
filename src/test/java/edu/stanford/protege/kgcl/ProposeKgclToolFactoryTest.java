package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProposeKgclToolFactoryTest {

    @Test
    void describesItselfAsProposeKgcl() {
        assertEquals("propose_kgcl", new ProposeKgclToolFactory().getDescription().name());
    }

    @Test
    void readsTheKgclField() {
        assertEquals("create class <http://x#A> 'a'",
                     ProposeKgclToolFactory.kgclOf("{\"kgcl\":\"create class <http://x#A> 'a'\"}"));
    }

    @Test
    void explainsInputItCannotUse() {
        // The messages go back to the agent, so it can call again with the right input.
        for (String bad : new String[] {null, "", "not json", "[]", "{}", "{\"kgcl\":\"  \"}", "{\"kgcl\":3}"}) {
            String message = assertThrows(IllegalArgumentException.class, () -> ProposeKgclToolFactory.kgclOf(bad))
                    .getMessage();
            assertTrue(message.contains("\"kgcl\""), message);
        }
    }
}
