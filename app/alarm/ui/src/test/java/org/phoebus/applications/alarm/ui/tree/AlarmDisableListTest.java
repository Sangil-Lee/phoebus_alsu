package org.phoebus.applications.alarm.ui.tree;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.phoebus.applications.alarm.client.AlarmClientLeaf;
import org.phoebus.applications.alarm.client.AlarmClientNode;
import org.phoebus.applications.alarm.model.json.JsonModelReader;
import org.phoebus.applications.alarm.model.json.JsonModelWriter;

import static org.junit.jupiter.api.Assertions.*;

class AlarmDisableListTest
{
    @Test
    void matchesExactRegisteredNamesAcrossBranches()
    {
        final var first = new AlarmClientLeaf("/SCL3/A", "PT:1");
        final var second = new AlarmClientLeaf("/SCL3/B", "PT:1");
        final var other = new AlarmClientLeaf("/SCL3/A", "PT:10");
        final var leaves = List.of(first, second, other);
        second.setEnabled(false);
        final var preview = AlarmDisableList.preview(leaves, " PT:1\r\n\nPT:1\npt:1\nPT:*", false);
        assertEquals(List.of(first), preview.changes().stream().map(AlarmDisableList.Change::pv).toList());
        assertEquals(Set.of("pt:1", "PT:*"), preview.unknown());
        assertEquals(1, preview.unchanged());
        assertEquals(List.of(second), AlarmDisableList.preview(leaves, "PT:1", true)
                .changes().stream().map(AlarmDisableList.Change::pv).toList());
        assertTrue(first.isEnabled());
    }

    @Test
    void preservesTimedShelvesUnlessExplicitlyAdded()
    {
        final var pv = new AlarmClientLeaf("/SCL3", "PT:1");
        pv.setEnabledDate(LocalDateTime.now().plusDays(1));
        final var leaves = List.of(pv);
        assertFalse(AlarmDisableList.isListed(pv.getEnabled()));
        assertTrue(AlarmDisableList.preview(leaves, "PT:1", true).changes().isEmpty());
        assertEquals(1, AlarmDisableList.preview(leaves, "PT:1", false).shelved());
        assertTrue(AlarmDisableList.preview(leaves, " \n", false).changes().isEmpty());
    }

    @Test
    void excludesStateOnlyLeaves()
    {
        final var root = new AlarmClientNode(null, "SCL3");
        new AlarmClientLeaf(root.getPathName(), "PT:1").addToParent(root);
        assertTrue(AlarmDisableList.registeredPVs(root).isEmpty());
    }

    @Test
    void reportsEnableChangeOnReplayAndPreservesOtherSettings() throws Exception
    {
        final var pv = new AlarmClientLeaf("/SCL3", "PT:1");
        pv.setEnabled(false);
        pv.setDelay(7);
        pv.setFilter("other > 5");
        final var copy = pv.createDetachedCopy();
        copy.setEnabled(true);
        final var json = JsonModelReader.parseJsonText(JsonModelWriter.toJsonString(copy));
        assertTrue(JsonModelReader.updateAlarmItemConfig(pv, json));
        assertTrue(pv.isEnabled());
        assertEquals(7, pv.getDelay());
        assertEquals("other > 5", pv.getFilter());
        assertFalse(JsonModelReader.updateAlarmItemConfig(pv, json));
    }
}
