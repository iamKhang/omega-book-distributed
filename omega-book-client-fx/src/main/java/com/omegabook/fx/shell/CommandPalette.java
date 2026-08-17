package com.omegabook.fx.shell;

import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Overlays;
import com.omegabook.fx.ui.Ui;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Bảng lệnh (Ctrl+K): gõ vài chữ (không cần dấu) để mở màn hình hoặc làm việc nhanh; ↑↓ chọn, Enter chạy, Esc đóng.
 * Danh sách lệnh lấy mới mỗi lần mở (theo quyền hiện tại).
 */
public final class CommandPalette {

	private final Supplier<List<Command>> commands;
	private final TextField input = new TextField();
	private final ObservableList<Command> shown = FXCollections.observableArrayList();
	private final ListView<Command> list = new ListView<>(shown);
	private final VBox panel;
	private List<Command> all = List.of();
	private boolean open;

	public CommandPalette(Supplier<List<Command>> commands) {
		this.commands = commands;
		input.setId("palette-input");
		input.setPromptText("Tìm màn hình hoặc lệnh… (không cần gõ dấu)");
		list.setId("palette-list");
		list.setPrefHeight(320);
		list.setCellFactory(view -> new ListCell<>() {
			@Override
			protected void updateItem(Command item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null) {
					setGraphic(null);
					setText(null);
					return;
				}
				Label title = new Label(item.title());
				Label group = Ui.label(item.group(), "text-muted", "text-xs");
				HBox row = new HBox(Ui.SPACE_3, Icons.of(item.icon(), 18), title, Ui.spacer(), group);
				row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
				setGraphic(row);
				setText(null);
			}
		});
		input.textProperty().addListener((obs, old, text) -> filter(text));
		input.setOnKeyPressed(e -> {
			switch (e.getCode()) {
			case DOWN -> {
				move(1);
				e.consume();
			}
			case UP -> {
				move(-1);
				e.consume();
			}
			case ENTER -> {
				runSelected();
				e.consume();
			}
			case ESCAPE -> {
				close();
				e.consume();
			}
			default -> {
			}
			}
		});
		list.setOnMouseClicked(e -> {
			if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() >= 1 && list.getSelectionModel()
					.getSelectedItem() != null) {
				runSelected();
			}
		});
		list.setOnKeyPressed(e -> {
			if (e.getCode() == KeyCode.ENTER) {
				runSelected();
			} else if (e.getCode() == KeyCode.ESCAPE) {
				close();
			}
		});
		HBox footer = new HBox(Ui.SPACE_3, kbd("↑↓"), Ui.label("chọn", "text-muted", "text-xs"), kbd("Enter"),
				Ui.label("mở", "text-muted", "text-xs"), kbd("Esc"), Ui.label("đóng", "text-muted", "text-xs"));
		footer.getStyleClass().add("ob-palette-footer");
		footer.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
		panel = new VBox(input, list, footer);
		panel.setId("command-palette");
		panel.getStyleClass().addAll("ob-palette", "elevation-2");
		panel.setMaxHeight(VBox.USE_PREF_SIZE);
	}

	private static Label kbd(String text) {
		return Ui.label(text, "ob-kbd");
	}

	public void open() {
		all = commands.get();
		input.clear();
		filter("");
		Overlays.showCentered(panel);
		open = true;
		Platform.runLater(input::requestFocus);
		if (Overlays.modal() != null) {
			Overlays.modal().displayProperty().addListener(new javafx.beans.value.ChangeListener<>() {
				@Override
				public void changed(javafx.beans.value.ObservableValue<? extends Boolean> obs, Boolean old,
						Boolean display) {
					if (!display) {
						open = false;
						obs.removeListener(this);
					}
				}
			});
		}
	}

	public boolean isOpen() {
		return open;
	}

	public void close() {
		if (open) {
			open = false;
			Overlays.hide();
		}
	}

	private void filter(String text) {
		shown.setAll(all.stream().filter(command -> command.matches(text))
				.sorted(Comparator.comparingInt(command -> command.rank(text))).toList());
		if (!shown.isEmpty()) {
			list.getSelectionModel().select(0);
			list.scrollTo(0);
		}
	}

	private void move(int delta) {
		int size = shown.size();
		if (size == 0) {
			return;
		}
		int index = Math.floorMod(list.getSelectionModel().getSelectedIndex() + delta, size);
		list.getSelectionModel().select(index);
		list.scrollTo(index);
	}

	private void runSelected() {
		Command command = list.getSelectionModel().getSelectedItem();
		if (command == null) {
			return;
		}
		close();
		command.action().run();
	}

	public TextField input() {
		return input;
	}

	public List<Command> shownCommands() {
		return List.copyOf(shown);
	}
}
