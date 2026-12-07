package org.openflexo.pamela.editor.ui.diagram;

import java.awt.Component;
import java.awt.Point;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

import org.openflexo.diana.ConnectorGraphicalRepresentation;
import org.openflexo.diana.Drawing.DrawingTreeNode;
import org.openflexo.diana.Drawing.ShapeNode;
import org.openflexo.diana.control.DianaInteractiveEditor.EditorTool;
import org.openflexo.diana.control.actions.DrawConnectorAction;
import org.openflexo.diana.swing.JDianaInteractiveEditor;
import org.openflexo.diana.swing.control.SwingToolFactory;
import org.openflexo.diana.swing.control.tools.DianaViewDropListener;
import org.openflexo.diana.swing.view.JDianaView;
import org.openflexo.diana.view.DianaView;
import org.openflexo.pamela.editor.diagram.EntityView;
import org.openflexo.pamela.editor.diagram.PamelaClassDiagram;
import org.openflexo.pamela.editor.diagram.PamelaClassDiagramFactory;
import org.openflexo.pamela.editor.model.SourceModelEntity;

/**
 * Diana interactive editor for a {@link PamelaClassDiagram}.
 *
 * <p>In the first sprint the editor supports selection and drag (the default
 * {@code SelectionTool}).  Drawing new shapes from the canvas is intentionally
 * not wired yet — entities are added through the browser or the menu, not by
 * drawing rectangles on screen.</p>
 *
 * <p>Connectors are computed by {@link PamelaClassDiagramDrawing} from the
 * meta-model; they cannot be drawn by the user.</p>
 */
public class DianaDrawingEditor extends JDianaInteractiveEditor<PamelaClassDiagram> {

    private static final Logger logger =
            Logger.getLogger(DianaDrawingEditor.class.getPackage().getName());

    /**
     * Callback invoked on every selection change with the model elements of the
     * selected nodes. Wired by the application to its <em>soft</em> selection path
     * (inspector + detailed browser, no central-view switch — see {@code ui-design.md
     * §18.2}). The {@code lead} is the most recently selected element (the one the
     * single-object inspector follows), {@code null} when the selection is empty;
     * {@code selection} is the full, de-duplicated list of selected model elements.
     */
    private SelectionListener selectionListener;

    /** Callback that shows the shared contextual menu for a list of target facets. */
    private ContextualMenuHandler contextualMenuHandler;

    /**
     * Callback invoked when the user draws a connector between two entity boxes (see
     * {@code diagram-link-drawing-design.md §3}). The application turns it into a model
     * mutation (an inheritance or association link). {@code null} = drawing is inert.
     */
    private LinkDrawnHandler linkDrawnHandler;

    /**
     * Invoked whenever a draw-connector gesture ends (the tool reverts to selection), whether
     * or not it produced a valid link. Lets the toolbar's <em>Draw link</em> toggle resync.
     */
    private Runnable drawModeEndedCallback;

    /**
     * Receives the diagram's current selection as a {@code (lead, selection)} pair
     * (see {@code ui-design.md §18.2}, multi-selection extension).
     */
    @FunctionalInterface
    public interface SelectionListener {
        void selectionChanged(Object lead, List<Object> selection);
    }

    /**
     * Shows the shared application contextual menu at {@code (x, y)} in {@code invoker},
     * for the ordered list of target facets (see {@code ui-design.md §18.4}).
     */
    @FunctionalInterface
    public interface ContextualMenuHandler {
        void show(List<Object> facets, Component invoker, int x, int y);
    }

    /**
     * Receives a link drawn on the diagram as its two resolved endpoint entities
     * {@code (source, target)} — for an inheritance link, {@code source} is the sub-entity and
     * {@code target} the super-entity ({@code diagram-link-drawing-design.md §3}, D3).
     */
    @FunctionalInterface
    public interface LinkDrawnHandler {
        void linkDrawn(SourceModelEntity source, SourceModelEntity target);
    }

    public DianaDrawingEditor(PamelaClassDiagramDrawing drawing,
                              PamelaClassDiagramFactory factory,
                              SwingToolFactory toolFactory) {
        super(drawing, factory, toolFactory);

        // When the user draws a connector (in DrawConnectorTool mode), resolve both endpoint
        // boxes to their entities and forward them to the application, which turns the gesture
        // into a model mutation (diagram-link-drawing-design.md §3.2). The drawing is never
        // mutated directly here — the mutation + rebuild re-derive the computed connector.
        setDrawConnectorAction(new DrawConnectorAction() {
            @Override
            public void performedDrawNewConnector(ConnectorGraphicalRepresentation gr,
                    ShapeNode<?> startNode, ShapeNode<?> endNode) {
                onConnectorDrawn(startNode, endNode);
            }
        });
    }

    /** Sets the link-drawn callback (see {@link #linkDrawnHandler}). */
    public void setLinkDrawnHandler(LinkDrawnHandler handler) {
        this.linkDrawnHandler = handler;
    }

    /** Sets the callback fired when a draw gesture ends (see {@link #drawModeEndedCallback}). */
    public void setDrawModeEndedCallback(Runnable callback) {
        this.drawModeEndedCallback = callback;
    }

    /**
     * Resolves a drawn connector's endpoints to their entities and forwards them to
     * {@link #linkDrawnHandler}, then reverts to the selection tool so a single link is drawn
     * per activation. A no-op (logged) if either endpoint does not resolve to a real entity box
     * or both endpoints are the same entity (self-link — deferred, see §8 Q3).
     */
    private void onConnectorDrawn(ShapeNode<?> startNode, ShapeNode<?> endNode) {
        setCurrentTool(EditorTool.SelectionTool);
        try {
            if (linkDrawnHandler == null) {
                return;
            }
            EntityView startView = getDrawing().entityViewFor(startNode);
            EntityView endView = getDrawing().entityViewFor(endNode);
            SourceModelEntity source = startView != null ? startView.getEntity() : null;
            SourceModelEntity target = endView != null ? endView.getEntity() : null;
            if (source == null || target == null) {
                logger.fine("Link ignored: an endpoint does not resolve to an entity box");
                return;
            }
            if (source == target) {
                logger.fine("Link ignored: self-link is not supported yet");
                return;
            }
            linkDrawnHandler.linkDrawn(source, target);
        } finally {
            if (drawModeEndedCallback != null) {
                drawModeEndedCallback.run();
            }
        }
    }

    /** Sets the selection callback (see {@link #selectionListener}). */
    public void setSelectionListener(SelectionListener selectionListener) {
        this.selectionListener = selectionListener;
    }

    /** Sets the contextual-menu callback (see {@link #contextualMenuHandler}). */
    public void setContextualMenuHandler(ContextualMenuHandler handler) {
        this.contextualMenuHandler = handler;
    }

    /**
     * Diana selection hook. Maps every selected node to its model element and
     * forwards the resulting {@code (lead, selection)} pair to {@link #selectionListener}.
     * The lead is the most recently selected element (last in Diana's selection order).
     * {@code super} is called first so the Diana floating style inspectors still refresh.
     */
    @Override
    protected void fireSelectionUpdated() {
        super.fireSelectionUpdated();
        if (selectionListener == null) {
            return;
        }
        List<Object> elements = new ArrayList<>();
        List<DrawingTreeNode<?, ?>> sel = getSelectedObjects();
        if (sel != null) {
            for (DrawingTreeNode<?, ?> node : sel) {
                Object element = getDrawing().modelElementFor(node);
                if (element != null && !elements.contains(element)) {
                    elements.add(element);
                }
            }
        }
        Object lead = elements.isEmpty() ? null : elements.get(elements.size() - 1);
        selectionListener.selectionChanged(lead, elements);
    }

    /**
     * Builds the target-facet list for the right-clicked node and shows the shared
     * contextual menu through {@link #contextualMenuHandler}. Called by
     * {@link PamelaShowContextualMenuControl}.
     */
    public void showContextualMenu(DrawingTreeNode<?, ?> dtn, DianaView<?, ?> view, Point p) {
        if (contextualMenuHandler == null || !(view instanceof Component)) {
            return;
        }
        List<Object> facets = getDrawing().facetsFor(dtn);
        if (facets.isEmpty()) {
            return;
        }
        contextualMenuHandler.show(facets, (Component) view, p.x, p.y);
    }

    @Override
    public PamelaClassDiagramDrawing getDrawing() {
        return (PamelaClassDiagramDrawing) super.getDrawing();
    }

    @Override
    public PamelaClassDiagramFactory getFactory() {
        return (PamelaClassDiagramFactory) super.getFactory();
    }

    @Override
    public PamelaClassDiagramEditorView makeDrawingView() {
        return new PamelaClassDiagramEditorView(this);
    }

    @Override
    public PamelaClassDiagramEditorView getDrawingView() {
        return (PamelaClassDiagramEditorView) super.getDrawingView();
    }

    /**
     * Programmatically selects the diagram shape that corresponds to {@code element}.
     * Resolves the matching {@link org.openflexo.diana.Drawing.DrawingTreeNode} via
     * {@link PamelaClassDiagramDrawing#shapeNodeForSourceElement} and calls
     * {@link #setSelectedObject}; clears the selection if no node is found.
     * Safe to call when no diagram tree exists yet.
     */
    public void selectModelElement(Object element) {
        org.openflexo.diana.Drawing.DrawingTreeNode<?, ?> node =
                getDrawing().shapeNodeForSourceElement(element);
        if (node != null) {
            setSelectedObject(node);
        } else {
            clearSelection();
        }
    }

    /**
     * Programmatically selects the diagram shapes corresponding to {@code elements}
     * (multi-selection counterpart of {@link #selectModelElement}). Each element is
     * resolved to its {@link DrawingTreeNode} via
     * {@link PamelaClassDiagramDrawing#shapeNodeForSourceElement}; unresolved elements
     * are skipped. Clears the selection when no node resolves.
     */
    public void selectModelElements(List<Object> elements) {
        List<DrawingTreeNode<?, ?>> nodes = new ArrayList<>();
        if (elements != null) {
            for (Object element : elements) {
                DrawingTreeNode<?, ?> node = getDrawing().shapeNodeForSourceElement(element);
                if (node != null && !nodes.contains(node)) {
                    nodes.add(node);
                }
            }
        }
        if (nodes.isEmpty()) {
            clearSelection();
        } else {
            setSelectedObjects(nodes);
        }
    }

    /**
     * Hooks the browser-to-diagram drag-and-drop into Diana's drop machinery.
     * Adds a {@link BrowserCellDropDelegate} (handling Gina's
     * {@code BROWSER_CELL_FLAVOR}) alongside Diana's default palette delegate.
     */
    @Override
    public DianaViewDropListener makeDropListener(JDianaView<?, ?> view) {
        DianaViewDropListener listener = new DianaViewDropListener(view, this);
        listener.addFlavor(new BrowserCellDropDelegate(listener));
        return listener;
    }

    /**
     * Adds an entity to the diagram at the given logical position and refreshes
     * the drawing so the new shape and its connectors towards already-present
     * entities appear. Never duplicates an entity already on the diagram.
     *
     * @param entity the source entity to represent (must not be null)
     * @param x      logical X position (drawing coordinates)
     * @param y      logical Y position (drawing coordinates)
     * @return the {@link EntityView} representing the entity (new or existing)
     */
    public EntityView addEntity(SourceModelEntity entity, double x, double y) {
        if (entity == null) {
            return null;
        }
        PamelaClassDiagram diagram = getDrawing().getModel();
        String qualifiedName = entity.getQualifiedName();

        // Dedupe: never add the same entity twice.
        for (EntityView existing : diagram.getEntityViews()) {
            if (qualifiedName.equals(existing.getQualifiedName())) {
                return existing;
            }
        }

        EntityView ev = getFactory().newEntityView(qualifiedName, x, y, 200.0, 120.0);
        ev.setEntity(entity);
        // Default compartment visibility: properties always shown; initializers and
        // methods shown only when the entity actually has some (may be edited later).
        ev.setDisplayProperties(true);
        ev.setDisplayInitializers(!entity.getInitializers().isEmpty());
        ev.setDisplayMethods(!entity.getDeclaredCustomMethods().isEmpty());
        // Default to the optimal (content-fitting) size for the dropped entity. Must be
        // computed after the visibility flags so hidden compartments don't inflate the box.
        ev.setWidth(getDrawing().optimalWidth(ev));
        ev.setHeight(getDrawing().optimalHeight(ev));
        diagram.addToEntityViews(ev);
        getDrawing().updateGraphicalObjectsHierarchy();
        logger.fine("Added entity " + qualifiedName + " to diagram at " + x + "," + y);
        return ev;
    }

    /**
     * Adds {@code entity} to the diagram at the centre of the currently visible viewport
     * (logical drawing coordinates), like {@link #addEntity} but without an explicit position.
     * Used when a new entity is created while a diagram is the active central view
     * (see {@code model-editing-design.md}, NewEntityAction). Never duplicates an entity
     * already on the diagram.
     */
    public EntityView addEntityAtVisibleCenter(SourceModelEntity entity) {
        if (entity == null) {
            return null;
        }
        double scale = getDrawingView().getScale();
        if (scale <= 0) {
            scale = 1.0;
        }
        java.awt.Rectangle visible = getDrawingView().getVisibleRect();
        double logicalX = (visible.x + visible.width / 2.0) / scale;
        double logicalY = (visible.y + visible.height / 2.0) / scale;
        return addEntity(entity, logicalX, logicalY);
    }
}
