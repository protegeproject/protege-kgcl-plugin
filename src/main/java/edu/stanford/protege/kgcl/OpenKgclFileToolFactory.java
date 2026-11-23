package edu.stanford.protege.kgcl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.protege.ai.api.AgentTool;
import org.protege.ai.api.AgentToolDescription;
import org.protege.ai.api.AgentToolFactory;
import org.protege.editor.core.ui.util.UIUtil;
import org.protege.editor.owl.OWLEditorKit;

import javax.swing.SwingUtilities;
import java.io.File;
import java.net.URI;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Tool "open_kgcl_file", for Protégé's tool registry: opens a KGCL change list in the Review tab, as
 * the tab's Open… button would. Only locations from list_kgcl_files; without one, the Open dialog
 * lets the user choose. Nothing is applied: the user checks and applies in the tab.
 */
public final class OpenKgclFileToolFactory implements AgentToolFactory {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Override
    public AgentToolDescription getDescription() {
        return new AgentToolDescription("open_kgcl_file",
                "Open a KGCL change list (.kgcl file) in the KGCL Review tab, where the user checks and applies it. "
                        + "Pass a location exactly as list_kgcl_files gave it. Pass no location to show the user the "
                        + "Open dialog, when you could not tell which file they mean. Other locations are refused.",
                """
                {"type":"object",
                 "properties":{"location":{"type":"string",
                                           "description":"A location from list_kgcl_files; leave out to show the Open dialog"}},
                 "additionalProperties":false}
                """.strip(),
                "JSON: status (opened, not_opened, refused), file and lines when opened, next (what to tell the "
                        + "user).");
    }

    @Override
    public AgentTool createTool(OWLEditorKit editorKit) {
        return input -> {
            String location = locationOf(input);
            Path file;
            if (location == null) {
                file = chooseOnSwing(editorKit);
                if (file == null) {
                    return answer("not_opened", null, 0,
                            "The user closed the Open dialog. Tell them nothing was opened.");
                }
            } else {
                file = allowed(location, KgclFileChoices.choices(KgclFileChoices.loadRecent(),
                        ListKgclFilesToolFactory.ontologyFolder(editorKit)));
                if (file == null) {
                    return answer("refused", null, 0, "Only a location from list_kgcl_files can be opened: " + location
                            + ". Call list_kgcl_files, or call open_kgcl_file without a location to show the Open "
                            + "dialog.");
                }
            }
            String kgcl = KgclFiles.read(file);
            KgclFileChoices.remember(file);
            String name = file.getFileName().toString();
            SwingUtilities.invokeLater(() -> KgclReviewTab.review(editorKit, kgcl, name));
            return answer("opened", name, kgcl.lines().count(),
                    "Tell the user the list is open in the KGCL Review tab, where they check each line and apply.");
        };
    }

    /** The file of this location (a path, or a file: URI) if it is one of the choices, else null. */
    static Path allowed(String location, List<KgclFileChoices.Choice> choices) {
        Path wanted;
        try {
            wanted = (location.startsWith("file:") ? Path.of(URI.create(location)) : Path.of(location))
                    .toAbsolutePath().normalize();
        } catch (RuntimeException e) {
            return null;   // not a path or file URI at all
        }
        return choices.stream().map(KgclFileChoices.Choice::file).filter(wanted::equals).findFirst().orElse(null);
    }

    /** The optional "location" field; blank counts as none. */
    static String locationOf(String input) throws Exception {
        JsonNode node = JSON.readTree(input == null || input.isBlank() ? "{}" : input);
        if (node == null || !node.isObject()) {
            throw new IllegalArgumentException("Input must be a JSON object like {\"location\": \"...\"}, got: "
                    + input);
        }
        JsonNode location = node.get("location");
        return location != null && location.isTextual() && !location.asText().isBlank()
                ? location.asText().strip() : null;
    }

    private static Path chooseOnSwing(OWLEditorKit editorKit) throws Exception {
        AtomicReference<File> chosen = new AtomicReference<>();
        Runnable choose = () -> chosen.set(UIUtil.openFile(editorKit.getWorkspace(), "Open KGCL", "KGCL",
                Collections.emptySet()));
        if (SwingUtilities.isEventDispatchThread()) {
            choose.run();
        } else {
            SwingUtilities.invokeAndWait(choose);
        }
        return chosen.get() == null ? null : chosen.get().toPath();
    }

    private static String answer(String status, String file, long lines, String next) throws Exception {
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("status", status);
        if (file != null) {
            a.put("file", file);
            a.put("lines", lines);
        }
        a.put("next", next);
        return JSON.writeValueAsString(a);
    }
}
