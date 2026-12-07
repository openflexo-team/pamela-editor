package org.openflexo.pamela.editor.ui.action;

import org.openflexo.pamela.editor.model.SourceModelEntity;

/**
 * A transient action facet for a <em>link drawn on the class diagram</em> — the ordered
 * {@code (source, target)} pair of {@link SourceModelEntity entities} between which the user
 * dragged a connector (see {@code diagram-link-drawing-design.md §4}).
 *
 * <p>It is never part of the {@code Source*} model: it lives for one gesture (drag → dialog →
 * mutation) and carries only the two resolved entities. {@link DrawLinkAction} consumes it to
 * add an inheritance link ({@code source extends target}) or, later, an association property on
 * {@code source} typed by {@code target}.</p>
 */
public final class DrawnLink {

    private final SourceModelEntity source;
    private final SourceModelEntity target;

    public DrawnLink(SourceModelEntity source, SourceModelEntity target) {
        this.source = source;
        this.target = target;
    }

    /** The entity the link starts from (the sub-entity, for an inheritance link). */
    public SourceModelEntity getSource() {
        return source;
    }

    /** The entity the link ends on (the super-entity, for an inheritance link). */
    public SourceModelEntity getTarget() {
        return target;
    }
}
