package org.phoebus.applications.alarm.ui.tree;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.phoebus.applications.alarm.client.AlarmClient;
import org.phoebus.applications.alarm.client.AlarmClientLeaf;
import org.phoebus.applications.alarm.client.AlarmClientListener;
import org.phoebus.applications.alarm.model.AlarmTreeItem;
import org.phoebus.applications.alarm.ui.AlarmUI;
import org.phoebus.framework.jobs.JobManager;
import org.phoebus.ui.dialog.ExceptionDetailsErrorDialog;
import org.phoebus.ui.javafx.UpdateThrottle;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TextArea;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

/** Edit the disable list of the configuration displayed in the Alarm Tree. */
final class AlarmDisableListDialog extends Dialog<Void> implements AlarmClientListener
{
    static final String TITLE = "Alarm log disable list";

    private final AlarmClient model;
    private final ListView<String> listed = new ListView<>();
    private final TextArea input = new TextArea();

    private volatile Set<String> disabledPaths = Set.of();
    private final UpdateThrottle updates = new UpdateThrottle(300, TimeUnit.MILLISECONDS,
            () -> Platform.runLater(this::refresh));

    AlarmDisableListDialog(final Node owner, final AlarmClient model)
    {
        this.model = model;
        initOwner(owner.getScene().getWindow());
        setTitle(TITLE + " — " + model.getRoot().getName());
        setResizable(true);
        listed.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        listed.setPlaceholder(new Label("No permanently disabled PVs in the loaded configuration"));
        listed.setPrefHeight(170);
        final Button refresh = new Button("Refresh list");
        refresh.setOnAction(event -> refresh());
        final Button select = new Button("Use selected names");
        select.disableProperty().bind(listed.getSelectionModel().selectedItemProperty().isNull());
        select.setOnAction(event -> input.setText(String.join("\n", listed.getSelectionModel().getSelectedItems())));

        input.setPromptText("One exact PV name per line");
        input.setPrefRowCount(7);
        final Button load = new Button("Load text file…");
        load.setOnAction(event -> loadFile());
        final Button disable = new Button("Add / Disable…");
        final Button enable = new Button("Remove / Enable…");
        disable.setOnAction(event -> preview(false));
        enable.setOnAction(event -> preview(true));
        enable.disableProperty().bind(input.textProperty().isEmpty());
        disable.disableProperty().bind(input.textProperty().isEmpty());

        final VBox content = new VBox(6, new Label("Permanently disabled PVs"), listed,
                new HBox(6, refresh, select), new Label("PV names to add or remove"), input,
                new HBox(6, load, disable, enable));
        VBox.setVgrow(listed, Priority.ALWAYS);
        content.setPrefWidth(600);
        getDialogPane().setContent(content);
        getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        setOnShowing(event ->
        {
            model.addListener(this);
            refresh();
        });
        setOnHidden(event ->
        {
            model.removeListener(this);
            updates.dispose();
        });
    }

    @Override
    public void itemUpdated(final AlarmTreeItem<?> item)
    {
        if (item instanceof AlarmClientLeaf pv && pv.isConfigured() &&
                AlarmDisableList.isListed(pv.getEnabled()) != disabledPaths.contains(pv.getPathName()))
            updates.trigger();
    }

    @Override public void itemAdded(final AlarmTreeItem<?> item) { itemUpdated(item); }
    @Override public void itemRemoved(final AlarmTreeItem<?> item) { updates.trigger(); }
    @Override public void serverStateChanged(final boolean alive) {}
    @Override public void serverModeChanged(final boolean maintenance) {}
    @Override public void serverDisableNotifyChanged(final boolean disabled) {}

    private void refresh()
    {
        final List<AlarmClientLeaf> disabled = AlarmDisableList.registeredPVs(model.getRoot()).stream()
                .filter(pv -> AlarmDisableList.isListed(pv.getEnabled())).toList();
        disabledPaths = disabled.stream().map(AlarmClientLeaf::getPathName).collect(Collectors.toUnmodifiableSet());
        final List<String> names = disabled.stream().map(AlarmClientLeaf::getName).distinct().sorted().toList();
        if (!names.equals(listed.getItems()))
            listed.getItems().setAll(names);
    }

    private void loadFile()
    {
        final FileChooser chooser = new FileChooser();
        chooser.setTitle("Load PV names (UTF-8)");
        final File file = chooser.showOpenDialog(getDialogPane().getScene().getWindow());
        if (file != null)
            try
            {
                input.setText(Files.readString(file.toPath()).replaceFirst("^\uFEFF", ""));
            }
            catch (IOException ex)
            {
                ExceptionDetailsErrorDialog.openError(input, TITLE, "Cannot read " + file, ex);
            }
    }

    private void preview(final boolean enable)
    {
        final var preview = AlarmDisableList.preview(AlarmDisableList.registeredPVs(model.getRoot()), input.getText(), enable);
        final List<AlarmDisableList.Change> changes = preview.changes();
        final Alert alert = new Alert(changes.isEmpty() ? Alert.AlertType.INFORMATION : Alert.AlertType.CONFIRMATION);
        alert.initOwner(getDialogPane().getScene().getWindow());
        alert.setTitle(getTitle());
        alert.setHeaderText((enable ? "Enable " : "Disable ") + changes.size() + " registered alarm entries");
        final StringBuilder details = new StringBuilder();
        if (!preview.unknown().isEmpty())
            details.append("Unregistered names (skipped)\n").append(String.join("\n", preview.unknown())).append("\n\n");
        for (var change : changes)
            details.append(change.pv().getPathName()).append('\n');
        final TextArea paths = new TextArea(details.toString());
        paths.setEditable(false);
        paths.setPrefRowCount(8);
        alert.getDialogPane().setContent(new VBox(6,
                new Label("Already in requested list state: " + preview.unchanged() +
                          "    Unregistered names: " + preview.unknown().size()),
                new Label("Timed shelves converted to permanent disables: " + preview.shelved()), paths));
        if (alert.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK || changes.isEmpty())
            return;
        if (!AlarmUI.mayConfigure(model))
        {
            ExceptionDetailsErrorDialog.openError(input, TITLE, "Alarm configuration permission is required.", null);
            return;
        }
        apply(changes, enable);
    }

    private void apply(final List<AlarmDisableList.Change> changes, final boolean enable)
    {
        final String config = model.getRoot().getName();
        close();
        JobManager.schedule(TITLE + " — " + config, monitor ->
        {
            monitor.beginTask(config, changes.size());
            int sent = 0;
            for (int i = 0; i < changes.size(); ++i)
            {
                final var change = changes.get(i);
                try
                {
                    if (monitor.isCanceled() || !model.isRunning())
                        throw new IllegalStateException("Batch stopped");
                    if (model.updatePVEnablement(change.pv(), change.previous(), enable))
                        ++sent;
                    monitor.worked(1);
                }
                catch (Exception ex)
                {
                    ExceptionDetailsErrorDialog.openError(TITLE, config + ": " + sent +
                            " confirmed. Stopped at " + change.pv().getPathName() + ". " +
                            (changes.size() - i - 1) + " subsequent entries were not sent. Refresh the list before retrying.", ex);
                    return;
                }
            }
            final int confirmed = sent;
            Platform.runLater(() ->
            {
                final Alert result = new Alert(Alert.AlertType.INFORMATION);
                result.setTitle(TITLE);
                result.setHeaderText(config + " — " + confirmed + (enable ? " enable" : " disable") + " updates sent to Kafka");
                result.show();
            });
        });
    }
}
