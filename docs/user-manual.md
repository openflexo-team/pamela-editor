# PAMELA Editor — User Manual

This manual describes how to use the **PAMELA Editor**, a graphical modeling environment
for [PAMELA](https://github.com/openflexo-team/pamela) models. It is organized in two parts:

- **Part I — PAMELA concepts**: what a PAMELA model is, and the vocabulary the editor
  manipulates (entities, properties, relationships, initializers, implementation classes…).
- **Part II — Using the editor**: projects, the main window, browsing, editing the model,
  class diagrams, saving, validation and preferences.

## Installing and launching

The editor is distributed as native installers that embed their own Java runtime, built for each platform:

- **macOS**: a `.dmg`; drag *Pamela Editor* into *Applications*. The installers are not signed: the first time,
  open it with a right click → *Open* (or allow it in *System Settings → Privacy & Security*).
- **Windows**: an `.exe` installer (unsigned: SmartScreen asks for confirmation).
- **Linux**: a `.deb` or a `.rpm`.
- **Any platform**: a portable `.tar.gz` (jars in `lib/`, start script in `bin/`), which needs a Java 17 or later.

From the sources, `./gradlew :pamela-editor-ui:run` launches the editor; see the repository's README.

The preferences are kept in `~/.pamela-editor/`.

---

# Part I — PAMELA concepts

## 1. What is PAMELA?

PAMELA (*PArameterized MEtamodeLing Language*) is a Java framework that lets you define a
domain model as a set of **annotated Java interfaces**. You never write the implementation
of your model classes: at runtime, PAMELA generates dynamic proxy classes that implement
your interfaces and provide, automatically:

- property storage and access,
- relationship consistency (bidirectional links),
- change notification (`PropertyChangeEvent`),
- deletion with cascade, cloning, undo/redo,
- XML serialization,
- validation.

A PAMELA model is therefore **ordinary Java source code**: a set of `.java` files
containing annotated interfaces (and, optionally, abstract implementation classes for
custom logic). This is exactly what the PAMELA Editor edits — it never stores a model in a
proprietary format; **the Java source is the model**.

## 2. Model entities

An **entity** is an interface annotated with `@ModelEntity`:

```java
@ModelEntity
public interface Person extends AccessibleProxyObject {
    ...
}
```

Key points:

- An entity must be an **interface** (a `@ModelEntity` on a class is reported as an error
  by the editor).
- An entity typically extends one or more PAMELA marker interfaces:
  `AccessibleProxyObject` (key-value access), `DeletableProxyObject` (deletion),
  `CloneableProxyObject` (cloning).
- An entity can be **abstract** (`@ModelEntity(isAbstract = true)`): it cannot be
  instantiated, only extended.
- Entities support **inheritance**: an entity interface can extend other entity
  interfaces, inheriting all their properties.

## 3. Properties

A **property** is a named piece of state on an entity, identified by a string key and
declared through annotated methods (its *accessors*).

### 3.1 Single-valued property

```java
@Getter(value = "name", defaultValue = "???")
String getName();

@Setter("name")
void setName(String name);
```

### 3.2 Collection (list) property

```java
@Getter(value = "children", cardinality = Cardinality.LIST, inverse = "parent")
@Adder("children")
@Remover("children")
List<Child> getChildren();
void addToChildren(Child child);
void removeFromChildren(Child child);
```

### 3.3 The accessor roles

| Annotation | Cardinality | Role |
|---|---|---|
| `@Getter` | any | **Declares the property.** The only mandatory accessor. |
| `@Setter` | SINGLE | Replaces the value. |
| `@Updater` | SINGLE | Semantically "updates" the value (distinct from a plain set). |
| `@Adder` | LIST | Appends an element. |
| `@Remover` | LIST | Removes an element. |
| `@Reindexer` | LIST | Moves an element to a new index. |

A property may be **read-only** (getter only). The method *names* are free — PAMELA
matches accessors to properties through the annotation's property key, not the name
(although `getX`/`setX`/`addToX`/`removeFromX` are the usual conventions).

### 3.4 `@Getter` parameters

The `@Getter` annotation carries the property's metadata:

| Parameter | Meaning |
|---|---|
| `value` | The property identifier (string key). |
| `cardinality` | `SINGLE` (default) or `LIST`. |
| `inverse` | Key of the inverse property, for bidirectional relationships. |
| `defaultValue` | Default value, as a string. |
| `isDerived` | Computed property — not stored, not compared for equality. |
| `ignoreType` | The property type is external to the model (not followed as an entity). |
| `ignoreForEquality` | Excluded from equality checks. |
| `allowsMultipleOccurrences` | The same object may appear several times in a LIST. |

### 3.5 Property-identifier constants

A widespread best practice is to factor property identifiers into `static final String`
constants:

```java
public static final String NAME = "name";

@Getter(NAME)
String getName();
@Setter(NAME)
void setName(String name);
```

The editor detects, per entity, whether the entity uses the **constant** style or the
**literal** style, and generates new code following the entity's own convention (with a
preference-based default for entities that have no properties yet — see Part II, §9).

## 4. Relationships

### 4.1 Bidirectional links (`inverse`)

When two properties declare each other as `inverse`, PAMELA guarantees their consistency:
setting one side automatically updates the other.

```java
// Parent side
@Getter(value = "children", cardinality = LIST, inverse = "parent")
List<Child> getChildren();

// Child side
@Getter(value = "parent", inverse = "children")
Child getParent();
```

### 4.2 Composition vs aggregation (`@Embedded`)

`@Embedded` on a property marks the referenced object(s) as **owned** by this entity
(composition). Consequences: deleting the owner cascades to embedded objects, cloning
deep-copies them, and serialization includes them in the owner's hierarchy. A property
without `@Embedded` is a plain reference (aggregation).

On class diagrams, the editor renders these as UML composition (filled diamond) and
association (open arrow) respectively.

### 4.3 Inheritance

An entity extending another entity inherits all its properties. On class diagrams this is
rendered as a UML generalization (hollow triangle).

### 4.4 Imports (`@Imports` / `@Import`)

An entity can explicitly pull other entities into the model:

```java
@ModelEntity(isAbstract = true)
@Imports({ @Import(Circle.class), @Import(Square.class) })
public interface AbstractShape { ... }
```

This is the standard way to register **polymorphic subtypes** that are not otherwise
reachable (no property is typed with the concrete subtype). The editor follows `@Imports`
when discovering the model, and lets you manage the import list per entity.

## 5. Lifecycle

### 5.1 Initializers

An `@Initializer` method is a factory constructor. Each parameter is mapped to a property
with `@Parameter`:

```java
@Initializer
Person init(@Parameter("name") String name);
```

Entities may declare several overloaded initializers. The `initPolicy` parameter of
`@ModelEntity` controls whether calling an initializer is required.

### 5.2 Deletion, cloning, undo/redo

These are runtime services provided by PAMELA (cascade through `@Embedded` properties,
per-property `@CloningStrategy`, command-based undo). They are not edited graphically in
the current version of the editor, but the annotations that drive them live in the same
source files.

## 6. Implementation classes

When an entity needs custom logic beyond PAMELA-managed properties, it declares an
**implementation class**:

```java
@ModelEntity
@ImplementationClass(PersonImpl.class)
public interface Person extends AccessibleProxyObject {
    @Getter("name") String getName();
    String getGreeting();               // custom operation
}

public abstract class PersonImpl implements Person {
    @Override
    public String getGreeting() {
        return "Hello, " + getName();   // may call PAMELA-managed accessors
    }
}
```

The implementation class must be **abstract** and implement the entity interface. PAMELA
merges its hand-written methods with the generated property behaviour at runtime.

## 7. Operations, finders, deleters

Beyond properties, an entity's interface can declare **operations** — methods that carry
behaviour rather than state:

- `@Finder(collection = "...", attribute = "...")` — a query over one of the entity's LIST
  properties (e.g. `getNodeNamed(String)`).
- `@Deleter` — a deletion entry point.
- `@Operation` — an editor-facing marker that flags a plain interface method as an
  interesting operation of the entity's API (it has no runtime effect).

The editor shows these in the entity's *methods* compartment (browser and diagrams). A
preference controls which methods are surfaced (see Part II, §9).

## 8. XML serialization and validation

- `@XMLElement` / `@XMLAttribute` describe how entities and properties serialize to XML.
- Validation rules (`@DefineValidationRule` inner classes) produce errors and warnings at
  runtime.

The editor reads these annotations but does not yet offer dedicated editing for them; it
has its **own** validation of the *source model* (see Part II, §8), which reports
structural problems such as a `@Setter` without a matching `@Getter`, a missing inverse
target, or a non-abstract implementation class.

## 9. Summary — what the editor lets you manipulate

| PAMELA concept | In the source | In the editor |
|---|---|---|
| Entity | `@ModelEntity` interface | Entity node (browser), UML box (diagram) |
| Abstract entity | `@ModelEntity(isAbstract=true)` | «abstract» stereotype, checkbox in inspector |
| Single property | `@Getter` (+ `@Setter`/`@Updater`) | Property row + inspector |
| List property | `@Getter(LIST)` + `@Adder`/`@Remover`/`@Reindexer` | Property row (`[*]`) + inspector |
| Bidirectional link | `inverse` on both `@Getter`s | Inverse field in the property inspector |
| Composition | `@Embedded` | Filled-diamond connector; checkbox in inspector |
| Inheritance | `extends` between entity interfaces | Triangle connector; super-entities table |
| Imports | `@Imports`/`@Import` | Imports table + actions |
| Initializer | `@Initializer` + `@Parameter` | Initializer row |
| Operation | `@Finder`/`@Deleter`/`@Operation` or plain method | Method row |
| Implementation class | `@ImplementationClass` + abstract class | Impl-class selector + actions |

---

# Part II — Using the editor

## 1. Overview and philosophy

The PAMELA Editor is a **co-construction tool**: it edits the same `.java` files you edit
in your IDE. Every model edit made in the editor is a source edit; every model view shown
by the editor is recomputed by analyzing the source (using the [Spoon](https://spoon.gforge.inria.fr/)
Java source analyzer). There is no hidden model database.

Two symmetric workflows are supported for every concept:

- **Create**: generate brand-new annotated Java (a new entity file, a new property's
  accessor methods, a new implementation class…).
- **Promote**: take *existing*, plain Java written in your IDE and lift it into the model
  (declare an interface as an entity, annotate an existing getter as a property, declare
  an existing method as a setter/adder/finder/initializer…).

Edits are **deferred**: a model edit updates an in-memory source buffer and marks the
project *dirty* (a `*` in the window title); nothing reaches disk until you explicitly
**Save project** (Ctrl/Cmd+S).

## 2. Projects

### 2.1 The `.pamela` project file

A project is described by a small JSON file with the `.pamela` extension. It stores only
the **inputs** needed to reconstruct the model:

```json
{
  "name": "MyPamelaModel",
  "sourceDirectories": ["src/main/java"],
  "rootTypes": ["org.example.Person"],
  "diagrams": ["overview.diagram"]
}
```

- **Source directories** — where the Java source lives (paths relative to the `.pamela`
  file, so the project is portable and VCS-friendly).
- **Root types** — the entry points of the model. The editor discovers the model by
  starting from the root types and following inheritance, property types and `@Imports`,
  exactly as the PAMELA runtime does. A `@ModelEntity` file not reachable from any root
  is shown as a plain Java file, not an entity.
- **Diagrams** — the list of class-diagram sidecar files (`.diagram`, JSON), stored next
  to the `.pamela` file.

Everything else (entities, properties, packages, issues) is derived by analysis and never
persisted.

### 2.2 Creating and opening projects

- **File → New project** (Ctrl/Cmd+N) — creates an empty project; you choose the
  `.pamela` file location, then add source folders and root types.
- **File → Open project** (Ctrl/Cmd+O) / **Open recent** — opens an existing `.pamela`
  file. The Spoon analysis runs in the background; a progress bar at the bottom of the
  window tracks it.
- Several projects can be open simultaneously; each appears as a top-level node in the
  browser.

To configure a project:

- **Add a source folder** — right-click the project node → *Add source folder…* (the
  directory chooser has a "New folder…" button if the directory does not exist yet).
- **Add a root type** — right-click a Java file that contains a `@ModelEntity` → *Add as
  root type…*, or right-click the project and pick the class in the project-wide class
  browser. If the interface is not yet a PAMELA entity, use *Declare as PAMELA Entity*
  first (see §6.1).
- **Rename the project** — via the project inspector's *Rename…* button (optionally
  renaming the `.pamela` file itself).

### 2.3 The build cache

Analyzing a large source tree can take several seconds. The editor keeps a hidden cache
file next to the project (`.<name>.pamela.cache`, safe to git-ignore via
`*.pamela.cache`) that records which files actually belong to the model, so reopening an
unchanged project is much faster. The cache is invalidated automatically as soon as any
`.java` file under the source directories changes — it can never go stale.

## 3. The main window

```
┌──────────────────┬──────────────────────────────┬──────────────────┐
│  Model browser   │  ←  Title  →                 │  Inspector       │
│  (projects,      │  [Diana toolbar, diagrams]   │  (properties of  │
│  folders,        │  ───────────────────────     │  the selection)  │
│  packages,       │                              │                  │
│  entities)       │      Central view            │  ────────────    │
│  ──────────────  │  (summary / source /         │  Context panel   │
│  Detailed        │   diagram)                   │  (statistics /   │
│  browser         │  ───────────────────────     │   outline /      │
│  (content of     │  Validation table (folds)    │   graphical      │
│  the selection)  │  N errors, M warnings…       │   inspector)     │
└──────────────────┴──────────────────────────────┴──────────────────┘
```

### 3.1 Left column — browsers

- **Model browser** (top): the tree of open projects — diagrams, source folders,
  packages, and the package members (entities and plain Java files, name-sorted).
  Clicking a node makes it the **current selection**, which drives everything else.
  The tree auto-expands to a useful depth when a project is opened.
- **Detailed browser** (bottom): the *content* of the current selection — e.g. for an
  entity: its properties, initializers, methods and implementation class; for a diagram:
  its entity views. Clicking here also changes the selection.

### 3.2 Center — the contextual view

A single view that follows the selection, with **Back / Forward** navigation buttons
(also View → Back / Forward, Alt+← / Alt+→):

| Selected element | Central view |
|---|---|
| Project / meta-model | Summary tables (packages, entities, counts) |
| Source folder / package | Summary of that scope |
| Entity or Java file | **Editable source code** (syntax-highlighted) |
| Property / initializer / method | The owning entity's source, with the relevant methods highlighted |
| Class diagram | The Diana diagram editor (with its toolbar) |

### 3.3 Right column

- **Inspector** (top): the PAMELA-level properties of the current selection. Many fields
  are **editable** (see §6.4).
- **Context panel** (bottom): complementary information for the central view —
  statistics for summary views, a Java **outline** (Eclipse-style, click to navigate)
  for source views, and a **graphical inspector** (position, size, visibility flags,
  connector style, label offset) for the element selected on a diagram.

### 3.4 Validation strip

At the bottom of the center column, an always-visible one-line summary
(*N errors, M warnings, P infos*) with a *Show/Hide* link and a *Revalidate* link. The
issues table folds out above it (see §8).

## 4. Selection and navigation

- Clicking in either browser selects an element: the central view, inspector, detailed
  browser and context panel all follow.
- Clicking a box, row or connector **on a diagram** is a *soft selection*: the inspector
  and detailed browser follow, but the diagram stays displayed.
- Back/Forward navigate the history of central views.
- Right-clicking any element — browser node, diagram box/row/connector, outline node —
  opens the **contextual menu** with every action applicable to that element (see §6).

## 5. Reading a model

Typical exploration flow:

1. Open the project → the summary view shows packages, entity counts, issue counts.
2. Expand a package in the browser → entities have a dedicated icon (a variant for
   abstract entities); plain Java files keep the generic file icon.
3. Select an entity → its source code is shown; the detailed browser lists its
   properties, initializers and methods; the outline (bottom right) shows the file
   structure; the inspector shows the `@ModelEntity` metadata.
4. Select a property in the detailed browser → its accessor methods are highlighted in
   the source, and the inspector shows cardinality, type, default value, flags,
   inverse, etc.

## 6. Editing the model

All editing actions are **contextual actions**, reachable by right-click from the
browsers, the diagrams and the source outline alike. The menu is organized in groups,
top to bottom: *Open*, *New*, *Promote*, **Generate ▸**, **Refactor ▸**, **Diagram ▸**,
*Delete* — with icons composed from the element icon plus an intent marker (＋, −, ×…).

Every edit follows the same cycle: the source is modified in memory, the model is
re-analyzed in the background (progress bar), the views refresh, and the project is
marked dirty. **Nothing is written to disk until you save.**

### 6.1 Entities

| Action | Where | Effect |
|---|---|---|
| **Declare as PAMELA Entity** | a plain Java interface file | Inserts `@ModelEntity` + import, registers the type as a root, makes it an entity |
| **New Entity…** | package, folder, entity, project, diagram background | Dialog: source folder, package, name, abstract flag, optional super-entity. The result is presented in the view you started from (new row in a table, new box on the diagram, or the new source file) |
| **New Package…** | folder, project | Creates the directory (+ a `package-info.java` so it persists) |
| **Rename Entity…** | entity | Renames the interface, the file, and the references |
| **Delete Entity** | entity | Deletes the file (confirmation asked) |
| **Add / Remove super-entity** | entity | Manages the `extends` links (also editable as a table in the inspector) |
| **Add / Remove Import…** | entity | Manages `@Imports` entries (also a table in the inspector, *Advanced* tab) |
| **Attach / Create / Detach implementation class** | entity | Manages `@ImplementationClass`; *Create…* generates the abstract class next to the entity |

### 6.2 Properties

| Action | Where | Effect |
|---|---|---|
| **New Single Property…** / **New List Property…** | entity | Dialog: identifier, type (full type picker, including model entities), and one row per accessor role (setter/updater or adder/remover/reindexer). Each accessor can be **generated** (with an editable method name) or **attached** to an existing compatible method |
| **Promote method to Property…** | entity | Pick one of the entity's plain getters and turn it into a property (same accessor panel) |
| **Promote as new Property** | a plain method (outline / detailed browser) | Same, starting from the method itself; SINGLE/LIST is inferred from the return type |
| **Declare as Setter / Updater / Adder / Remover / Reindexer of…** | a plain method | Attaches the method to an existing property (candidates filtered by signature) |
| **Rename Property…** | property | Renames the PAMELA key on the whole accessor cluster; each accessor *method* can optionally be renamed too (per-method checkbox) |
| **Change type…** | property | Retypes the getter and every accessor parameter |
| **Add / Remove setter**, **Add / Remove adder+remover** | property | Generates or removes individual accessors |
| **Delete Property** | property | Removes all the property's methods (confirmation asked) |

Applicability is decided from the method **signature**, never from its name — your
methods do not have to follow the `getX`/`setX` conventions to be promotable.

### 6.3 Operations, initializers, finders

On a plain interface method (right-click in the outline or detailed browser):

- **Declare as Operation** — inserts the `@Operation` marker.
- **Declare as Initializer…** — inserts `@Initializer` and maps each parameter to a
  property via `@Parameter` (dropdowns pre-selected by type and name).
- **Declare as Finder…** — inserts `@Finder`, choosing the collection property and the
  matched attribute; multi-valued finders are detected from the `List<…>` return type.

### 6.4 The editable inspector

The inspector is not read-only: committing a field applies the corresponding source edit
immediately (then the model refreshes).

- **Entity**: abstract flag, super-entities table (+/−), imports table, implementation
  class (a class picker + a *Create…* button), rename button. The detected
  property-identifier style (constant/literal) is displayed.
- **Property**: default value, derived / ignoreType / ignoreForEquality /
  allowsMultipleOccurrences flags, **embedded** (composition) flag, **inverse** (a
  property picker on the target entity), *Change type…* button, and one row per accessor
  role — a checkbox (present or not) plus a method picker, letting you attach, detach or
  retarget each accessor. Unchecking never deletes a hand-written method; it only removes
  the annotation.

### 6.5 Editing the source directly

The source view is a real editor. You can type Java directly:

- each keystroke updates the in-memory buffer and marks the project dirty;
- when the view **loses focus**, or when you **save**, the model is re-derived from the
  buffer — new properties/entities you typed by hand appear in the browsers and diagrams;
- the caret, scroll position and focus are preserved across the refresh.

This is the primary co-construction loop: type Java (here or in your IDE), then use the
editor's model-level views and actions on it.

## 7. Class diagrams

### 7.1 Creating and populating a diagram

- **New diagram**: right-click the project node → *New diagram…* (or File → New diagram
  for the active project). Give it a name; the diagram opens in the central view.
- **Add entities**: **drag an entity from the model browser and drop it on the diagram**.
  Only the dropped entity is added; connectors to entities already on the diagram appear
  automatically.
- Entities created via *New Entity…* while a diagram is displayed are added directly to
  that diagram.

### 7.2 What a diagram shows

Each entity is a UML class box: a title header (with the «abstract» stereotype when
relevant) and three compartments — **initializers**, **properties**, **methods**. Between
boxes, connectors are **computed from the model**, never drawn by hand:

- **Inheritance** — hollow triangle towards the super-entity;
- **Association** — open arrow, labelled with the property name;
- **Composition** (`@Embedded`) — filled diamond at the owner side + arrow.

A connector appears as soon as both endpoints are on the diagram. If an entity is renamed
or removed in the source, its box becomes a red "unresolved" placeholder (the layout is
preserved in case the entity comes back); delete it manually if it is obsolete.

### 7.3 Arranging and styling

- Boxes are freely movable and resizable; positions and sizes are persisted.
- Connector **labels** can be dragged; their offset is persisted.
- Per-box, the inspector (context panel) toggles each compartment
  (initializers/properties/methods) on or off.
- Per-member: *Diagram ▸ Hide on diagram* on a property/initializer/method row (or its
  connector) hides that row (and, for a property, its connector). Re-show it from the
  **browser** (*Show on diagram*), or use *Show all properties / initializers / methods*
  on the entity.
- Connector **styles** (straight vs orthogonal routing, color, rounding) are selectable
  in the connector's graphical inspector; the **entity look** (colors, fonts) and default
  connector styles are editable per diagram, with application-wide defaults in the
  Preferences (§9). A diagram embeds the styles it uses, so it stays stable if the
  defaults later change.
- The **View menu** exposes the standard Diana floating inspectors (Location/Size, Shape,
  Connector, Foreground, Background, Text, Shadow, Control, Layout manager) for
  fine-grained graphical control of the selected diagram element.

### 7.4 Diagram lifecycle

- Right-click a diagram node: *Rename diagram…* (the sidecar file name never changes —
  diagrams have a stable internal id), *Delete diagram* (the file is purged on the next
  save).
- Right-click a box: *Remove from diagram* (the entity itself is untouched).
- Each diagram is persisted as a `<id>.diagram` JSON sidecar next to the `.pamela` file,
  written on project save.

## 8. Validation

The editor validates the model during every analysis and reports **errors**, **warnings**
and **infos**: `@ModelEntity` on a class, `@Setter` on a LIST property, an accessor
without a matching `@Getter`, an unresolved `inverse`, a non-abstract implementation
class, an `@Import` that does not resolve to an entity, mixed literal/constant identifier
styles within one property, etc.

The bottom strip of the center column always shows the counts. Unfold the table (the
divider's arrows, the *Show* link, or View → Validation panel) to see the list; **clicking
an issue navigates to the element it concerns**. *Revalidate* re-runs the analysis.

## 9. Preferences

**macOS**: application menu → *Preferences…* (⌘,). **Windows/Linux**: Edit →
*Preferences…* (Ctrl+,). The dialog is a thematic tree with a property panel per theme;
changes are applied with explicit **Apply / Save / Cancel** buttons (plus a per-node
*Reset to defaults*).

| Theme | Settings |
|---|---|
| **General** | language, confirmations; window bounds and recent files (managed automatically) |
| **Class Diagram Design → Entities** | default header/body/border colors, title & member fonts |
| **Class Diagram Design → Connectors** | the catalogue of connector styles and the per-kind defaults. Applying changes optionally restyles the open diagrams |
| **Analysis** | which entity methods are surfaced as operations: PAMELA-annotated only (default), all interface methods, or those implemented in the impl class |
| **Generation** | default property-identifier style (constant/literal) for entities with no detected convention |
| **Generation → Style** | source formatting for generated code: tabs vs spaces, tab size, blank lines after `package`/imports, expanded empty bodies |

Preferences are stored in `~/.pamela-editor/preferences.json`.

## 10. Saving, refreshing, and working with an IDE

### 10.1 Saving

- The window title shows `*` when the project has unsaved changes — source edits (from
  actions, the inspector, or the source view) **and** diagram changes alike.
- **File → Save project** (Ctrl/Cmd+S) writes everything: the modified `.java` buffers,
  the `.pamela` file and the `.diagram` sidecars.
- Closing a project or quitting with unsaved changes prompts **Save / Don't save /
  Cancel**.

### 10.2 Refreshing after external edits

While a project is open, your IDE may modify the same source tree. Use **File → Refresh
project** (F5) to re-run the analysis and pick up on-disk changes (new files, edited
entities). The selection is re-anchored on the same element when possible.

> Note: while the editor holds unsaved source edits, it assumes it is the only writer of
> those files. Avoid editing the *same file* simultaneously in the IDE and in the editor
> with unsaved changes on both sides — save one side first.

### 10.3 Minimal-diff writing

The editor tries to keep its writes IDE-friendly: annotation additions and edits are
targeted text insertions that preserve your formatting and comments. Structural
generation (new methods, new files) follows the Generation → Style preferences.

## 11. Keyboard shortcuts

| Shortcut | Action |
|---|---|
| Ctrl/Cmd+N | New project |
| Ctrl/Cmd+O | Open project |
| Ctrl/Cmd+S | Save project |
| F5 | Refresh project (re-analyze from disk) |
| Alt+← / Alt+→ | Back / Forward (central view history) |
| Ctrl/Cmd+, | Preferences |
| Ctrl/Cmd+Q | Quit |

---

*This manual describes the current state of the editor.*
