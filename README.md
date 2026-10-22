# Protégé KGCL plugin

Edit ontologies in [Protégé](https://protege.stanford.edu) with
[KGCL](https://github.com/INCATools/kgcl), the Knowledge Graph Change Language: short commands such as

```
create class pizza:Hawaiian 'hawaiian'
create edge pizza:Hawaiian rdfs:subClassOf pizza:NamedPizza
create exact synonym 'pizza margherita' for pizza:Margherita
obsolete pizza:American with replacement pizza:Margherita
```

The plugin uses [KGCL-Java](https://github.com/gouttegd/kgcl-java) to read KGCL and to turn it into OWL
changes, and applies them through Protégé, so that a KGCL run can be undone like any other edit.

## Using it

**Tools → Apply KGCL...** opens a dialog for the active ontology.

- Type or paste KGCL, or **Open…** a `.kgcl` file.
- **Check** is a preview: it shows what the text would do, without changing anything: a one-line summary, then every
  rejected change with its reason, every change that would have no effect, and every OWL axiom that would
  be added (`+`) or removed (`-`).
- **Apply** checks again (the ontology may have changed since) and applies the changes. **Edit → Undo**
  reverts the whole run in one step. Rejected changes are skipped; the others are applied.
- **Save…** saves the text. **Save rejected…** saves the changes that were rejected, each preceded by
  the reason as a `#` comment, so they can be fixed and applied later (the ROBOT `.rej` convention).

Identifiers can be CURIEs with the ontology's own prefixes (`pizza:Margherita`), full IRIs in angle
brackets, or labels in quotes (`'margherita'`). Files are read and written as UTF-8.

## Installing

Requires Protégé 5.6 (OWL API 4) and Java 11 or later.

```bash
mvn clean verify
```

Copy `target/protege-kgcl-plugin-<version>.jar` into Protégé's `plugins` folder (on macOS,
`Protégé.app/Contents/plugins`) and restart Protégé. **Tools** then has **Apply KGCL...**.

## How it works

| Class | Role |
|---|---|
| `KgclChangeset` | Parses KGCL and translates it into OWL changes for one ontology. Applies nothing. Keeps one `Result` per KGCL change: its OWL changes, its rejection, or that it has no effect. |
| `ChangesetReport` | Turns a changeset into the summary and detail text the dialog shows. |
| `KgclFiles` | Reads and writes KGCL files as UTF-8, including the rejected-changes file (with KGCL-Java's `KGCLWriter`). |
| `ApplyKgclDialog`, `ApplyKgclAction` | The dialog and its Tools-menu entry (`plugin.xml`). |

### Design decisions

**A plugin, not part of Protégé's core.** The KGCL feature, and its dependencies, stay optional, and it
can be released on its own schedule.

**Not KGCL-Java's `OntologyPatcher`.** `OntologyPatcher` translates the changes and applies them in the
same call. The plugin needs a step in between: to show what a text would do before anything changes, to
keep a result for every KGCL change, to reject or drop changes that KGCL-Java lets through (see below),
and to leave out every OWL change of a rejected change. So it uses KGCL-Java's `DirectOWLTranslator` to
get the OWL changes, and applies them with `OWLModelManager.applyChanges`, which rewrites and minimises
them as it does for any edit in Protégé. It makes one call per run, so that one KGCL run is one undo
step. `UndoTest` checks this with Protégé's own history classes.

**Batch semantics.** The whole text is translated before anything is applied. A line can use entities
created by earlier lines (by ID or by their new label), but does not see the axioms earlier lines add
or remove: `create edge A rdfs:subClassOf B` followed by `move A from B to C` rejects the move. A line
that would act on something an earlier line removed (a `move` after `delete edge`, the same removal
twice) is rejected too, so a text never does more than running its lines one by one would. Run such
lines separately instead. `BatchSemanticsTest` pins this.

**"No effect" is reported, not hidden.** KGCL-Java ignores some changes without rejecting them (for
example, deleting a class that does not exist), and turns changes that are already true into OWL
changes that do nothing. The plugin keeps only OWL changes that change the ontology, and lists the
others as having no effect, so that the counts the user sees are real.

**Unknown classes are rejected.** KGCL-Java checks the classes it looks up by name in the ontology as
loaded. The plugin also rejects a change that would add an axiom about a class deleted by an earlier
line, an obsolete replacement or annotation edge whose target does not exist, and a second creation of
an entity an earlier line already created. A rejected change is reported as the user wrote it, even when KGCL-Java
rejected only a part of it, and it contributes no OWL changes.

**A missing final newline is added.** KGCL-Java's grammar wants every line of a multi-line text to end
with a newline; text typed into a dialog usually doesn't.

**`AUTOID:` identifiers are not supported yet.** KGCL-Java can mint IDs for new entities from an ID
policy; a changeset that uses `AUTOID:` is refused with a message until the plugin is connected to
Protégé's entity-ID settings.

### Known issues in KGCL-Java 1.0.4

Pinned in `KgclCoreQuirksTest`, so that an upgrade that changes them is noticed:

- `create edge` rejects a class from an imported ontology, and `owl:Thing`, as "not found in signature":
  KGCL-Java looks for an edge's classes in the ontology itself, not in its imports.
- `add definition` on a term that has one adds a second definition.
- `delete` only knows classes; for a property or an individual it does nothing (reported as no effect).
- An undeclared prefix (`foo:A`) is reported as a missing class, not as a syntax error; a hyphen in a
  CURIE is a syntax error (use the full IRI).

Fixed in 1.0.4, after being reported: changing a definition to its current text deleted it
([gouttegd/kgcl-java#10](https://github.com/gouttegd/kgcl-java/issues/10)), and `create edge` did not
check its second class ([gouttegd/kgcl-java#11](https://github.com/gouttegd/kgcl-java/issues/11)).

## Building and testing

```bash
mvn clean verify
```

runs the unit tests (every KGCL command, undo, batch semantics, unusual input, round trips, files) and
then `BundleManifestIT`, which checks the built bundle: what it embeds (KGCL-Java and its
dependencies, one Jackson version), what it must not embed (the OWL API, slf4j and Guava come from
Protégé), and the package imports Protégé's OSGi container resolves. Tests use a small pizza ontology
under `example.invalid`, like Protégé's own tests.

The bundle embeds KGCL-Java 1.0.4 and its dependencies: LinkML-Java, Dicer, ANTLR 4 runtime, Jackson
and SnakeYAML.

## License

BSD 2-Clause, see [LICENSE](LICENSE). KGCL-Java and Dicer are BSD 3-Clause; the other embedded libraries
are BSD or Apache 2.0.
