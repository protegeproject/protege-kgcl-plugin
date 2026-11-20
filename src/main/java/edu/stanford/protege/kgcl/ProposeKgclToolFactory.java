package edu.stanford.protege.kgcl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.protege.ai.api.AgentTool;
import org.protege.ai.api.AgentToolDescription;
import org.protege.ai.api.AgentToolFactory;
import org.protege.editor.owl.OWLEditorKit;
import org.protege.editor.owl.model.OWLModelManager;
import org.semanticweb.owlapi.model.OWLOntology;

import javax.swing.SwingUtilities;

/**
 * Tool "propose_kgcl", for Protégé's tool registry: the way an agent proposes changes to the open
 * ontology.
 *
 * Checks the text with the same preview logic as Apply KGCL ({@link KgclChangeset#prepare}: parse,
 * translate, nothing applied) and answers in JSON ({@link KgclFeedback}):
 * <ul>
 *   <li>"problems": one entry per line, with a kind, the parser's messages and a hint, so the agent
 *   can fix them and call again; or</li>
 *   <li>"opened_for_review": the list opens in the KGCL Review tab, where the user checks and
 *   applies it. The agent never changes the ontology.</li>
 * </ul>
 */
public final class ProposeKgclToolFactory implements AgentToolFactory {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Override
    public AgentToolDescription getDescription() {
        return new AgentToolDescription("propose_kgcl",
                "Propose changes to the open ontology as KGCL commands, one per line. The commands are checked "
                        + "against the ontology. If there are problems, nothing happens and you get them by line, "
                        + "each with a hint: fix them and call again with the whole list. If they are valid, they "
                        + "open in the KGCL Review tab, where the user reviews and applies them. Nothing is applied "
                        + "by this tool. Use full IRIs in angle brackets, looked up with search_entities.",
                """
                {"type":"object",
                 "properties":{"kgcl":{"type":"string","description":"KGCL commands, one per line"}},
                 "required":["kgcl"],"additionalProperties":false}
                """.strip(),
                "JSON. Either {\"status\":\"opened_for_review\",\"changes\":n,\"axiom_changes\":n,\"next\":...} "
                        + "or {\"status\":\"problems\",\"opened\":false,\"problems\":[...],\"next\":...}, where each "
                        + "problem has line, kind (syntax, depends_on_failed_line, unknown_entity, already_exists, "
                        + "unfamiliar_namespace, already_true, rejected, no_effect), text (the line), parser (the parser's messages), "
                        + "depends_on (for depends_on_failed_line) and hint (what to do).");
    }

    @Override
    public AgentTool createTool(OWLEditorKit editorKit) {
        return input -> propose(editorKit, kgclOf(input));
    }

    static String propose(OWLEditorKit editorKit, String kgcl) {
        OWLModelManager mm = editorKit.getOWLModelManager();
        OWLOntology ontology = mm.getActiveOntology();
        KgclChangeset changeset = KgclChangeset.prepare(kgcl, ontology, mm.getReasoner());
        KgclFeedback feedback = KgclFeedback.of(kgcl, changeset, ontology);
        if (feedback.ok()) {
            // The Review tab is Swing; tools are called off the Swing thread.
            SwingUtilities.invokeLater(() -> KgclReviewTab.review(editorKit, kgcl, "propose_kgcl"));
        }
        return feedback.toJson();
    }

    /**
     * The "kgcl" field of the tool's JSON input.
     * @throws IllegalArgumentException with a message written for the agent
     */
    static String kgclOf(String input) {
        JsonNode node;
        try {
            node = JSON.readTree(input == null ? "" : input);
        } catch (Exception e) {
            node = null;
        }
        if (node == null || !node.isObject()) {
            throw new IllegalArgumentException("Input must be a JSON object like {\"kgcl\": \"...\"}, got: " + input);
        }
        JsonNode kgcl = node.get("kgcl");
        if (kgcl == null || !kgcl.isTextual() || kgcl.asText().isBlank()) {
            throw new IllegalArgumentException("Input needs a non-empty string field \"kgcl\", got: " + input);
        }
        return kgcl.asText();
    }
}
