package edu.stanford.protege.kgcl;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.protege.ai.api.AgentTool;
import org.protege.ai.api.AgentToolDescription;
import org.protege.ai.api.AgentToolFactory;
import org.protege.editor.owl.OWLEditorKit;
import org.protege.editor.owl.model.OWLModelManager;

import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tool "list_kgcl_files", for Protégé's tool registry: the KGCL change lists the user can open in
 * the Review tab with open_kgcl_file ({@link KgclFileChoices}). The model picks by what the user said;
 * nothing is matched here, so typos and short names are the model's to handle.
 */
public final class ListKgclFilesToolFactory implements AgentToolFactory {

    private static final ObjectMapper JSON = new ObjectMapper();

    static final String NEXT = "Pick the file the user means by its name or folder, allowing for typos and short "
            + "names. If one clearly fits, open it with open_kgcl_file and its location. If several could, list them "
            + "by name and folder and ask. If none fits, or the list is empty, call open_kgcl_file without a "
            + "location to show the user the Open dialog.";

    @Override
    public AgentToolDescription getDescription() {
        return new AgentToolDescription("list_kgcl_files",
                "List the KGCL change lists (.kgcl files) the user can open in the KGCL Review tab: the ones opened "
                        + "there lately, and the ones in the folder of the open ontology. Use it when the user asks to "
                        + "open, load or review a KGCL file or change list.",
                """
                {"type":"object","properties":{},"additionalProperties":false}
                """.strip(),
                "JSON: files (name, folder, location, recent, next_to_ontology), next (what to do).");
    }

    @Override
    public AgentTool createTool(OWLEditorKit editorKit) {
        return input -> list(KgclFileChoices.choices(KgclFileChoices.loadRecent(), ontologyFolder(editorKit)));
    }

    static String list(List<KgclFileChoices.Choice> choices) throws Exception {
        List<Map<String, Object>> files = new ArrayList<>();
        for (KgclFileChoices.Choice c : choices) {
            Map<String, Object> f = new LinkedHashMap<>();
            f.put("name", c.file().getFileName().toString());
            f.put("folder", c.file().getParent() == null ? "" : c.file().getParent().getFileName().toString());
            f.put("location", c.file().toString());
            f.put("recent", c.recent());
            f.put("next_to_ontology", c.nextToOntology());
            files.add(f);
        }
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("files", files);
        answer.put("next", NEXT);
        return JSON.writeValueAsString(answer);
    }

    /** The folder of the active ontology's file, or null when it was not loaded from a file. */
    static Path ontologyFolder(OWLEditorKit editorKit) {
        OWLModelManager mm = editorKit.getOWLModelManager();
        URI uri = mm.getOntologyPhysicalURI(mm.getActiveOntology());
        if (uri == null || !"file".equals(uri.getScheme())) {
            return null;
        }
        return Path.of(uri).getParent();
    }
}
