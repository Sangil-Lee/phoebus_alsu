package org.phoebus.applications.alarm.ui.tree;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.phoebus.applications.alarm.client.AlarmClientLeaf;
import org.phoebus.applications.alarm.model.AlarmTreeItem;
import org.phoebus.applications.alarm.model.EnabledState;

/** The list is backed by the permanent disable setting of each registered PV. */
final class AlarmDisableList
{
    record Change(AlarmClientLeaf pv, EnabledState previous) {}
    record Preview(List<Change> changes, Set<String> unknown, int unchanged, int shelved) {}

    static List<AlarmClientLeaf> registeredPVs(final AlarmTreeItem<?> root)
    {
        final List<AlarmClientLeaf> leaves = new ArrayList<>();
        collect(root, leaves);
        return leaves;
    }

    private static void collect(final AlarmTreeItem<?> item, final List<AlarmClientLeaf> leaves)
    {
        if (item instanceof AlarmClientLeaf pv)
        {
            if (pv.isConfigured())
                leaves.add(pv);
        }
        else
            for (AlarmTreeItem<?> child : item.getChildren())
                collect(child, leaves);
    }

    static boolean isListed(final EnabledState state)
    {
        return !state.enabled && state.enabled_date == null;
    }

    static Preview preview(final List<AlarmClientLeaf> leaves, final String text, final boolean enable)
    {
        final Set<String> names = new LinkedHashSet<>();
        text.lines().map(String::strip).filter(line -> !line.isEmpty()).forEach(names::add);
        final Set<String> unknown = new LinkedHashSet<>(names);
        final List<Change> changes = new ArrayList<>();
        int unchanged = 0, shelved = 0;
        for (AlarmClientLeaf pv : leaves)
        {
            if (!names.contains(pv.getName()))
                continue;
            unknown.remove(pv.getName());
            final EnabledState state = pv.getEnabled();
            if (enable == isListed(state))
            {
                changes.add(new Change(pv, state));
                if (state.enabled_date != null)
                    ++shelved;
            }
            else
                ++unchanged;
        }
        return new Preview(changes, unknown, unchanged, shelved);
    }
}
