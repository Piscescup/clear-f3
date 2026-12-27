package io.github.piscescup.mc.clear_f3.client.debug;

import net.minecraft.client.gui.Font;
import net.minecraft.resources.Identifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Common panel placement for legacy text and modern debug-entry output.
 * Placement completes before drawing; previous columns survive small data changes.
 *
 * @author Github: <a href="https://github.com/Piscescup">Pisces Cup</a><br>
 * Name: <b>Yuantong Ren</b>
 * @since 1.0.0
 */
final class DebugLayout {
    private static final int MARGIN = 3;
    private static final int TOP = 2;
    private static final int COLUMN_GAP = 8;
    private final Map<Identifier, DebugPanelSize> sizes = new LinkedHashMap<>();
    private List<Identifier> previousLeft = List.of();
    private List<Identifier> previousRight = List.of();
    private List<Identifier> previousGroups = List.of();
    private int previousWidth;
    private int previousHeight;

    /** Discard size and column history when the viewport or world changes. */
    void clear() {
        sizes.clear();
        previousLeft = List.of();
        previousRight = List.of();
        previousGroups = List.of();
    }

    /**
     * Prepare visible panel positions without issuing any drawing commands.
     *
     * @param font the current font, measured afresh after resource or language changes
     * @param width the viewport width
     * @param height the viewport height
     * @param groups the groups in canonical display order
     * @return the visible panels and their positions
     */
    List<Placement> arrange(Font font, int width, int height, Collection<DebugGroupContents> groups) {
        long now = System.nanoTime();
        if (width <= 2 * MARGIN + COLUMN_GAP || height <= 4) {
            clear();
            return List.of();
        }
        if (width != previousWidth || height != previousHeight) {
            clear();
            previousWidth = width;
            previousHeight = height;
        }
        int contentLimit = Math.max(1, (width - 2 * MARGIN - COLUMN_GAP) / 2);
        Map<Identifier, DebugGroupLayout> pending = new LinkedHashMap<>();
        for (DebugGroupContents contents : groups) {
            if (!contents.isEmpty()) {
                pending.put(contents.group().id(), stabilize(DebugGroupLayout.measure(contents, font, contentLimit), now));
            }
        }
        ColumnState left = new ColumnState(DebugGroup.Column.LEFT);
        ColumnState right = new ColumnState(DebugGroup.Column.RIGHT);
        sizes.keySet().retainAll(pending.keySet());
        List<Identifier> currentGroups = List.copyOf(pending.keySet());
        if (!currentGroups.equals(previousGroups)) {
            // Newly enabled panels return to canonical order on both API paths.
            previousLeft = List.of();
            previousRight = List.of();
            previousGroups = currentGroups;
        }
        List<Placement> placements = new ArrayList<>();
        // Titleless priority groups remain above all ordinary groups.
        var iterator = pending.values().iterator();
        while (iterator.hasNext()) {
            DebugGroupLayout group = iterator.next();
            if (group.title().isEmpty() && group.group().preferredColumn() != DebugGroup.Column.AUTO) {
                ColumnState column = group.group().preferredColumn() == DebugGroup.Column.LEFT ? left : right;
                if (place(group, column, placements, font, width, height)) {
                    iterator.remove();
                }
            }
        }
        restore(previousLeft, pending, left, placements, font, width, height);
        restore(previousRight, pending, right, placements, font, width, height);
        iterator = pending.values().iterator();
        while (iterator.hasNext()) {
            DebugGroupLayout group = iterator.next();
            DebugGroup.Column preferred = group.group().preferredColumn();
            if (preferred != DebugGroup.Column.AUTO) {
                ColumnState column = preferred == DebugGroup.Column.LEFT ? left : right;
                if (place(group, column, placements, font, width, height)) {
                    iterator.remove();
                }
            }
        }
        for (DebugGroupLayout group : pending.values()) {
            ColumnState first = left.y < right.y ? left : right;
            ColumnState second = first == left ? right : left;
            if (!place(group, first, placements, font, width, height)
                && !place(group, second, placements, font, width, height)
                && !compactAndPlace(group, first, placements, font, width, height)) {
                compactAndPlace(group, second, placements, font, width, height);
            }
        }
        previousLeft = List.copyOf(left.groups);
        previousRight = List.copyOf(right.groups);
        return List.copyOf(placements);
    }

    /** Briefly hold shrinking widths while keeping height matched to current content. */
    private DebugGroupLayout stabilize(DebugGroupLayout group, long now) {
        DebugPanelSize size = sizes.computeIfAbsent(group.group().id(), ignored -> new DebugPanelSize());
        size.update(group.width(), group.height(), now);
        return new DebugGroupLayout(group.group(), size.width(), size.height(), group.labelWidth(),
            group.title(), group.rows());
    }

    /** A measured panel and its final drawing coordinates. */
    record Placement(DebugGroupLayout group, int x, int y, DebugGroup.Column side) {}

    /** Count only nonempty groups that could not be placed in either column. */
    int hiddenGroups() {
        return previousGroups.size() - previousLeft.size() - previousRight.size();
    }

    record NoticePosition(int x, int y) {}

    /** Try an empty space below a column, then the gap between the two top panels. */
    static NoticePosition noticePosition(List<Placement> placements, int width, int height, int textWidth, int lineHeight) {
        if (height < TOP + lineHeight + 1) return null;
        int left = TOP, right = TOP;
        int start = MARGIN, end = width - MARGIN;
        for (Placement p : placements) {
            int next = p.y() + p.group().height() + lineHeight;
            if (p.side() == DebugGroup.Column.LEFT) {
                left = Math.max(left, next);
                if (p.y() == TOP) start = p.x() + p.group().width() + COLUMN_GAP;
            } else {
                right = Math.max(right, next);
                if (p.y() == TOP) end = p.x() - COLUMN_GAP;
            }
        }
        if (textWidth <= (width - 2 * MARGIN - COLUMN_GAP) / 2 && Math.min(left, right) + lineHeight < height) {
            return left <= right ? new NoticePosition(MARGIN, left) : new NoticePosition(width - MARGIN - textWidth, right);
        }
        return textWidth <= end - start ? new NoticePosition(start, TOP) : null;
    }

    /** Reclaim just enough tag lines from earlier panels before dropping a whole group. */
    private boolean compactAndPlace(DebugGroupLayout next, ColumnState column, List<Placement> placements,
                                    Font font, int width, int height) {
        int needed = column.y + next.height() - next.shrinkableHeight(font) + 1 - height;
        int available = 0;
        for (Placement p : placements) {
            if (p.side() == column.side) available += p.group().shrinkableHeight(font);
        }
        if (available < needed) return false;

        int saved = 0;
        for (int i = 0; i < placements.size(); i++) {
            Placement p = placements.get(i);
            if (p.side() != column.side) continue;
            DebugGroupLayout panel = p.group();
            if (saved < needed) panel = DebugGroupLayout.compact(panel, font, panel.height() - (needed - saved));
            int x = column.side == DebugGroup.Column.LEFT ? MARGIN : width - MARGIN - panel.width();
            placements.set(i, new Placement(panel, x, p.y() - saved, column.side));
            saved += p.group().height() - panel.height();
        }
        column.y -= saved;
        return place(next, column, placements, font, width, height);
    }

    /**
     * Restore the previous order of groups that still fit in their column.
     *
     * @param previous the identifiers displayed in the previous frame
     * @param pending the groups that have not been placed
     * @param column the column to restore
     * @param placements the resulting panel positions
     * @param font the debug overlay font
     * @param width the viewport width
     * @param height the viewport height
     */
    private void restore(
        List<Identifier> previous,
        Map<Identifier, DebugGroupLayout> pending,
        ColumnState column,
        List<Placement> placements,
        Font font,
        int width,
        int height
    ) {
        for (Identifier id : previous) {
            DebugGroupLayout group = pending.get(id);
            // Measuring expands all tags again. Reclaim space on restore too, or a short
            // later group can displace a group that fit in the preceding frame.
            if (group != null && (place(group, column, placements, font, width, height)
                || compactAndPlace(group, column, placements, font, width, height))) {
                pending.remove(id);
            }
        }
    }

    /**
     * Place a group when the column has enough space.
     * <p>
     * Long collapsible values are shortened before checking whether the group
     * fits. The other rows and at least one value line remain visible.
     * <p>
     * A group taller than the viewport may occupy an empty column and is clipped
     * to the viewport. Later groups never overlap a previously placed group.
     *
     * @param group the measured group to place
     * @param column the target column
     * @param placements the resulting panel positions
     * @param font the debug overlay font
     * @param width the viewport width
     * @param height the viewport height
     * @return {@code true} if the group was placed
     */
    private boolean place(
        DebugGroupLayout group,
        ColumnState column,
        List<Placement> placements,
        Font font,
        int width,
        int height
    ) {
        group = DebugGroupLayout.compact(group, font, height - column.y - 1);
        if (!column.groups.isEmpty() && column.y + group.height() + 1 > height) {
            return false;
        }
        int x = column.side == DebugGroup.Column.LEFT ? MARGIN : width - MARGIN - group.width();
        placements.add(new Placement(group, x, column.y, column.side));
        column.groups.add(group.group().id());
        column.y += group.height() + font.lineHeight;
        return true;
    }

    /**
     * The placement state of one column during a frame.
     *
     * @author Github: <a href="https://github.com/Piscescup">Pisces Cup</a><br>
     * Name: <b>Yuantong Ren</b>
     * @version 1.0.0
     * @since 1.0.0
     */
    private static final class ColumnState {
        /**
         * The side occupied by this column.
         */
        private final DebugGroup.Column side;

        /**
         * The identifiers of groups placed in this column.
         */
        private final List<Identifier> groups = new ArrayList<>();

        /**
         * The next available vertical coordinate.
         */
        private int y = TOP;

        /**
         * Create the placement state of the given column.
         *
         * @param side the side occupied by the column
         */
        private ColumnState(DebugGroup.Column side) {
            this.side = side;
        }
    }

}
