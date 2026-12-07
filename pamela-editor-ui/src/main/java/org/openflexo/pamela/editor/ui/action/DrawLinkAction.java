package org.openflexo.pamela.editor.ui.action;

import java.util.function.Supplier;

import org.openflexo.icon.IconMarker;
import org.openflexo.pamela.editor.model.SourceModelEntity;
import org.openflexo.pamela.editor.ui.PamelaEditorApplication;
import org.openflexo.pamela.editor.ui.PamelaEditorIconLibrary;
import org.openflexo.pamela.editor.ui.PamelaProject;
import org.openflexo.rm.Resource;
import org.openflexo.rm.ResourceLocator;

import javax.swing.ImageIcon;

/**
 * Materialises a link <em>drawn on the class diagram</em> (a {@link DrawnLink} facet — see
 * {@code diagram-link-drawing-design.md}) into a model mutation. Instantiated directly by the
 * diagram gesture, not registered in any contextual menu.
 *
 * <p><b>Lot 1 — inheritance only.</b> Tracing sub → super adds {@code source extends target}
 * ({@link SourceModelEntity#addSuperEntity}). The association mode (a new property typed by the
 * target, optionally {@code @Embedded}) is added in Lot 2. The dialog therefore currently only
 * confirms the inheritance direction; the Validate button is gated by {@link #isInputValid()}
 * (no self-link, no cycle, not already a super-entity).</p>
 */
public class DrawLinkAction extends ParameteredAction {

    public static final Resource FORM_FIB =
            ResourceLocator.locateResource("Fib/dialogs/DrawLinkForm.fib");

    private SourceModelEntity source;
    private SourceModelEntity target;

    @Override
    public ActionGroup getGroup() {
        return ActionGroup.REFACTOR;
    }

    @Override
    protected ImageIcon getBaseIcon() {
        return PamelaEditorIconLibrary.ENTITY_ICON;
    }

    @Override
    protected IconMarker[] getMarkers() {
        return new IconMarker[] { PamelaEditorIconLibrary.PLUS };
    }

    @Override
    public String getLabel() {
        return loc("draw_link_action");
    }

    @Override
    public boolean isApplicable(Object target) {
        return target instanceof DrawnLink;
    }

    @Override
    public Resource getFormFib() {
        return FORM_FIB;
    }

    @Override
    protected String getDialogTitle() {
        return loc("draw_link_title");
    }

    @Override
    protected boolean prepareDialog(Object target, PamelaEditorApplication app) {
        if (!(target instanceof DrawnLink)) {
            return false;
        }
        DrawnLink link = (DrawnLink) target;
        this.source = link.getSource();
        this.target = link.getTarget();
        return source != null && target != null;
    }

    @Override
    public boolean isInputValid() {
        // Lot 1: inheritance only.
        if (source == null || target == null || source == target) {
            return false;
        }
        if (source.getDirectSuperEntities().contains(target)) {
            return false; // already a super-entity
        }
        // Adding target as a super of source would create a cycle if target already
        // (transitively) extends source.
        return !isSubEntityOf(target, source);
    }

    @Override
    protected Supplier<Object> applyMutation(Object target, PamelaEditorApplication app,
            PamelaProject project) throws Exception {
        if (source == null || this.target == null) {
            return null;
        }
        source.addSuperEntity(this.target);
        // No reselection: the drawing gesture happens on the diagram, and the rebuild
        // re-derives the (now-present) computed inheritance connector — so we keep the
        // diagram as the central view rather than navigating to the entity's source.
        return null;
    }

    // --- bound by DrawLinkForm.fib ------------------------------------------

    /** Read-only summary of the link being created, e.g. {@code "Sub  extends  Super"}. */
    public String getLinkSummary() {
        if (source == null || target == null) {
            return "";
        }
        return source.getSimpleName() + "  extends  " + target.getSimpleName();
    }

    public SourceModelEntity getSource() {
        return source;
    }

    public SourceModelEntity getTarget() {
        return target;
    }

    // -------------------------------------------------------------------------

    /** True if {@code candidate} extends {@code ancestor} (transitively). */
    private static boolean isSubEntityOf(SourceModelEntity candidate, SourceModelEntity ancestor) {
        for (SourceModelEntity sup : candidate.getDirectSuperEntities()) {
            if (sup == ancestor || isSubEntityOf(sup, ancestor)) {
                return true;
            }
        }
        return false;
    }
}
