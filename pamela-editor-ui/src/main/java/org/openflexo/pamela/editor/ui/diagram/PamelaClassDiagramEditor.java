package org.openflexo.pamela.editor.ui.diagram;

import java.beans.PropertyChangeListener;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import javax.swing.JComponent;

import org.openflexo.pamela.editor.diagram.ConnectorView;
import org.openflexo.pamela.editor.diagram.DiagramEntityStyle;
import org.openflexo.pamela.editor.diagram.EntityView;
import org.openflexo.pamela.editor.diagram.PamelaClassDiagram;
import org.openflexo.pamela.editor.model.SourceModelEntity;
import org.openflexo.pamela.editor.ui.PamelaProject;
import org.openflexo.pamela.editor.ui.preferences.ConnectorStylePreference;

/**
 * Orchestrates the Diana rendering of a single {@link PamelaClassDiagram}.
 *
 * <p>Layout of responsibilities:
 * <ul>
 *   <li>{@link PamelaClassDiagramDrawing} — model ↔ graphical structure mapping</li>
 *   <li>{@link DianaDrawingEditor} — Swing interactive editor (selection, drag, resize)</li>
 *   <li>{@code PamelaClassDiagramEditor} — lifecycle owner; provides the Swing component
 *       to embed in the central {@code JTabbedPane}</li>
 * </ul>
 * </p>
 *
 * <p>Usage:
 * <pre>
 *   PamelaClassDiagramEditor editor = new PamelaClassDiagramEditor(session, diagram);
 *   tabbedPane.addTab(diagram.getName(), editor.getView());
 * </pre>
 * </p>
 */
public class PamelaClassDiagramEditor {

    private final PamelaProject project;
    private final PamelaClassDiagram diagram;

    private PamelaClassDiagramDrawing drawing;
    private DianaDrawingEditor dianaEditor;

    private boolean dirtyTrackingInstalled;
    private Runnable onDirty;
    private final Set<EntityView> trackedViews =
            Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<ConnectorView> trackedConnectors =
            Collections.newSetFromMap(new IdentityHashMap<>());

    public PamelaClassDiagramEditor(PamelaProject project, PamelaClassDiagram diagram) {
        this.project = project;
        this.diagram = diagram;
    }

    // -------------------------------------------------------------------------
    // Lazy initialisation
    // -------------------------------------------------------------------------

    /** Returns the Diana drawing (initialised lazily on first call). */
    public PamelaClassDiagramDrawing getDrawing() {
        if (drawing == null) {
            drawing = new PamelaClassDiagramDrawing(
                    diagram,
                    project.getMetaModel(),
                    project.getDiagramFactory());
            drawing.init();
        }
        return drawing;
    }

    /** Returns the interactive Diana editor (initialised lazily on first call). */
    public DianaDrawingEditor getDianaEditor() {
        if (dianaEditor == null) {
            dianaEditor = new DianaDrawingEditor(
                    getDrawing(),
                    project.getDiagramFactory(),
                    project.getToolFactory());
        }
        return dianaEditor;
    }

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    /**
     * Returns the Swing component to embed in the central tab pane.
     *
     * <p>The drop target for browser-to-diagram drag-and-drop is wired by Diana
     * itself through {@link DianaDrawingEditor#makeDropListener}, so no Swing
     * {@code DropTarget} is installed here.</p>
     */
    public JComponent getView() {
        return getDianaEditor().getDrawingView();
    }

    /** Returns the diagram model displayed by this editor. */
    public PamelaClassDiagram getDiagram() {
        return diagram;
    }

    /** Returns the session this editor belongs to. */
    public PamelaProject getProject() {
        return project;
    }

    /**
     * Requests a full structural refresh.
     * Call this after any mutation that adds or removes entities from the diagram
     * so that Diana re-walks the model and reconciles shapes and connectors.
     */
    public void refresh() {
        if (drawing != null) {
            drawing.updateGraphicalObjectsHierarchy();
        }
    }

    /**
     * Re-resolves the entity references of all entity views against the (rebuilt)
     * meta-model and restyles unresolved boxes. Call after a project rebuild.
     */
    public void refreshEntityResolution() {
        if (drawing != null) {
            drawing.refreshEntityResolution();
        }
    }

    /**
     * Removes persisted connector data and hidden-property entries that no longer apply
     * (entity removed from the diagram, or property removed/renamed in source).
     */
    public void pruneStaleConnectorData() {
        if (drawing != null) {
            drawing.pruneStaleConnectorData();
        }
    }

    /** Whether the given source member's entity is present on this diagram. */
    public boolean isMemberOnDiagram(Object member) {
        return getDrawing().isMemberOnDiagram(member);
    }

    /** Whether the given source member is currently hidden on this diagram. */
    public boolean isMemberHidden(Object member) {
        return getDrawing().isMemberHidden(member);
    }

    /** Hides or shows the given source member on this diagram. */
    public void setMemberHidden(Object member, boolean hidden) {
        getDrawing().setMemberHidden(member, hidden);
    }

    /** True if the entity has hidden members (or a hidden compartment) of the given kind. */
    public boolean canShowAllMembers(SourceModelEntity entity, PamelaClassDiagramDrawing.Compartment kind) {
        return getDrawing().canShowAllMembers(entity, kind);
    }

    /** Reveals all members of the given compartment for the entity on this diagram. */
    public void showAllMembers(SourceModelEntity entity, PamelaClassDiagramDrawing.Compartment kind) {
        getDrawing().showAllMembers(entity, kind);
    }

    /**
     * Installs listeners that invoke {@code onDirty} whenever the diagram is mutated:
     * an entity view is added/removed (the {@code entityViews} collection changes) or a
     * shape is moved/resized (an {@link EntityView}'s {@code x/y/width/height} changes).
     * Idempotent — only the first call takes effect.
     *
     * @param onDirty callback run on any diagram mutation (e.g. mark the project dirty)
     */
    public void installDirtyTracking(Runnable onDirty) {
        if (dirtyTrackingInstalled) {
            return;
        }
        dirtyTrackingInstalled = true;
        this.onDirty = onDirty;

        // Collection add/remove → dirty; also start tracking geometry of added views.
        diagram.getPropertyChangeSupport().addPropertyChangeListener(
                PamelaClassDiagram.ENTITY_VIEWS, evt -> {
                    onDirty.run();
                    if (evt.getNewValue() instanceof EntityView) {
                        trackViewGeometry((EntityView) evt.getNewValue());
                    }
                });

        for (EntityView ev : diagram.getEntityViews()) {
            trackViewGeometry(ev);
        }

        // Connector-view collection (label overrides, created lazily on first
        // label move) → dirty; also track the label position of added entries.
        diagram.getPropertyChangeSupport().addPropertyChangeListener(
                PamelaClassDiagram.CONNECTOR_VIEWS, evt -> {
                    onDirty.run();
                    if (evt.getNewValue() instanceof ConnectorView) {
                        trackConnectorLabel((ConnectorView) evt.getNewValue());
                    }
                });

        for (ConnectorView cv : diagram.getConnectorViews()) {
            trackConnectorLabel(cv);
        }

        trackStyles();
    }

    /**
     * Tracks edits to the diagram's embedded styles (entity look + connector styles + default ids),
     * made via the graphical diagram inspector: each change re-applies the styles to the live
     * graphics ({@link PamelaClassDiagramDrawing#refreshStyles()}) and marks the project dirty.
     */
    private void trackStyles() {
        PropertyChangeListener restyle = evt -> {
            if (drawing != null) {
                drawing.refreshStyles();
            }
            if (onDirty != null) {
                onDirty.run();
            }
        };
        DiagramEntityStyle es = diagram.getEntityStyle();
        if (es != null) {
            es.getPropertyChangeSupport().addPropertyChangeListener(restyle);
        }
        for (ConnectorStylePreference s : diagram.getConnectorStyles()) {
            s.getPropertyChangeSupport().addPropertyChangeListener(restyle);
        }
        // New styles captured into the diagram (e.g. picking a catalogue style) → observe them too.
        diagram.getPropertyChangeSupport().addPropertyChangeListener(
                PamelaClassDiagram.CONNECTOR_STYLES, evt -> {
                    if (evt.getNewValue() instanceof ConnectorStylePreference) {
                        ((ConnectorStylePreference) evt.getNewValue())
                                .getPropertyChangeSupport().addPropertyChangeListener(restyle);
                    }
                    restyle.propertyChange(evt);
                });
        diagram.getPropertyChangeSupport().addPropertyChangeListener(
                PamelaClassDiagram.DEFAULT_INHERITANCE_STYLE_ID, restyle);
        diagram.getPropertyChangeSupport().addPropertyChangeListener(
                PamelaClassDiagram.DEFAULT_ASSOCIATION_STYLE_ID, restyle);
    }

    /** Registers a label-position listener on a connector view (once) so moves mark dirty. */
    private void trackConnectorLabel(ConnectorView cv) {
        if (cv == null || onDirty == null || !trackedConnectors.add(cv)) {
            return;
        }
        PropertyChangeListener label = evt -> onDirty.run();
        cv.getPropertyChangeSupport().addPropertyChangeListener(ConnectorView.LABEL_X, label);
        cv.getPropertyChangeSupport().addPropertyChangeListener(ConnectorView.LABEL_Y, label);
        cv.getPropertyChangeSupport().addPropertyChangeListener(ConnectorView.STYLE_ID, label);
    }

    /** Registers a geometry listener on an entity view (once) so moves/resizes mark dirty. */
    private void trackViewGeometry(EntityView ev) {
        if (ev == null || onDirty == null || !trackedViews.add(ev)) {
            return;
        }
        PropertyChangeListener geom = evt -> onDirty.run();
        ev.getPropertyChangeSupport().addPropertyChangeListener(EntityView.X, geom);
        ev.getPropertyChangeSupport().addPropertyChangeListener(EntityView.Y, geom);
        ev.getPropertyChangeSupport().addPropertyChangeListener(EntityView.WIDTH, geom);
        ev.getPropertyChangeSupport().addPropertyChangeListener(EntityView.HEIGHT, geom);

        // Toggling a compartment-visibility flag marks the project dirty and re-walks
        // the drawing so the compartment appears/disappears immediately.
        PropertyChangeListener display = evt -> {
            onDirty.run();
            if (drawing != null) {
                drawing.refreshCompartmentVisibility(ev);
            }
        };
        ev.getPropertyChangeSupport().addPropertyChangeListener(EntityView.DISPLAY_INITIALIZERS, display);
        ev.getPropertyChangeSupport().addPropertyChangeListener(EntityView.DISPLAY_PROPERTIES, display);
        ev.getPropertyChangeSupport().addPropertyChangeListener(EntityView.DISPLAY_METHODS, display);

        // Hiding/un-hiding a member (property row + connector, initializer or method row)
        // marks dirty and re-walks the drawing + redistributes compartment weights so the
        // member disappears/reappears immediately.
        PropertyChangeListener hidden = evt -> {
            onDirty.run();
            if (drawing != null) {
                drawing.refreshCompartmentVisibility(ev);
            }
        };
        ev.getPropertyChangeSupport().addPropertyChangeListener(EntityView.HIDDEN_PROPERTIES, hidden);
        ev.getPropertyChangeSupport().addPropertyChangeListener(EntityView.HIDDEN_INITIALIZERS, hidden);
        ev.getPropertyChangeSupport().addPropertyChangeListener(EntityView.HIDDEN_METHODS, hidden);
    }

    /**
     * Adds an entity to the diagram at the given logical position, then refreshes
     * the drawing so the new shape and all connectors towards already-present
     * entities appear automatically.
     *
     * <p>If the entity is already present (same qualified name), this is a no-op
     * and returns the existing {@link EntityView} — entities are never duplicated.</p>
     *
     * <p>Delegates to {@link DianaDrawingEditor#addEntity(SourceModelEntity, double, double)},
     * which holds the actual model-mutation logic so the Diana drop delegate can
     * reuse it directly.</p>
     *
     * @param entity the source entity to represent (must not be null)
     * @param x      logical X position on the canvas (drawing coordinates)
     * @param y      logical Y position on the canvas (drawing coordinates)
     * @return the {@link EntityView} representing the entity (new or existing)
     */
    public EntityView addEntity(SourceModelEntity entity, double x, double y) {
        return getDianaEditor().addEntity(entity, x, y);
    }

    /**
     * Wires the diagram selection to a callback (the application's soft-selection
     * path). Invoked with the {@code (lead, selection)} pair of the selected nodes'
     * model elements; {@code lead} is {@code null} when the selection is cleared.
     */
    public void setSelectionListener(DianaDrawingEditor.SelectionListener listener) {
        getDianaEditor().setSelectionListener(listener);
    }

    /** Wires the right-click contextual menu to the application's shared menu builder. */
    public void setContextualMenuHandler(DianaDrawingEditor.ContextualMenuHandler handler) {
        getDianaEditor().setContextualMenuHandler(handler);
    }

    /** Wires the draw-link gesture to the application (see {@code diagram-link-drawing-design.md}). */
    public void setLinkDrawnHandler(DianaDrawingEditor.LinkDrawnHandler handler) {
        getDianaEditor().setLinkDrawnHandler(handler);
    }

    /** Wires the callback fired when a draw gesture ends (to resync the toolbar toggle). */
    public void setDrawModeEndedCallback(Runnable callback) {
        getDianaEditor().setDrawModeEndedCallback(callback);
    }

    /** Switches the diagram between the selection tool and the draw-connector tool. */
    public void setDrawLinkMode(boolean drawing) {
        getDianaEditor().setCurrentTool(drawing
                ? org.openflexo.diana.control.DianaInteractiveEditor.EditorTool.DrawConnectorTool
                : org.openflexo.diana.control.DianaInteractiveEditor.EditorTool.SelectionTool);
    }

    /** The tab title shown in the central pane. */
    public String getTitle() {
        String name = diagram.getName();
        return (name != null && !name.isEmpty()) ? name : "Untitled diagram";
    }
}
