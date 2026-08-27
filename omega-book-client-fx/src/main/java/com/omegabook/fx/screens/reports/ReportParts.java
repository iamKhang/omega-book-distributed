package com.omegabook.fx.screens.reports;

import java.util.List;

import com.omegabook.fx.ui.Card;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Ui;

import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Mảnh giao diện dùng chung của các màn hình thống kê. */
final class ReportParts {

	static final int TILE_COLUMNS = 3;

	private ReportParts() {
	}

	/** Lưới ô số {@value #TILE_COLUMNS} cột đều nhau; ô bị ẩn ({@code managed = false}) không chiếm chỗ. */
	static GridPane tiles(String id) {
		GridPane grid = new GridPane();
		grid.setId(id);
		grid.getStyleClass().add("ob-report-tiles");
		for (int i = 0; i < TILE_COLUMNS; i++) {
			ColumnConstraints column = new ColumnConstraints();
			column.setPercentWidth(100.0 / TILE_COLUMNS);
			column.setHgrow(Priority.ALWAYS);
			grid.getColumnConstraints().add(column);
		}
		return grid;
	}

	/** Xếp lại các ô đang hiện vào lưới. */
	static void layoutTiles(GridPane grid, List<ReportTile> tiles) {
		grid.getChildren().clear();
		int i = 0;
		for (ReportTile tile : tiles) {
			if (tile.isVisible()) {
				tile.setMaxWidth(Double.MAX_VALUE);
				grid.add(tile, i % TILE_COLUMNS, i / TILE_COLUMNS);
				i++;
			}
		}
	}

	/** Thẻ có tiêu đề bao một biểu đồ hoặc bảng. */
	static Card card(String title, Node content) {
		Card card = new Card(title);
		card.body(content, true);
		return card;
	}

	/** Dòng cảnh báo (vàng), ẩn sẵn. */
	static Label warning(String id) {
		Label label = Ui.label("", "ob-report-warning");
		label.setId(id);
		label.setGraphic(Icons.of(Icons.WARNING));
		label.setWrapText(true);
		label.setMaxWidth(Double.MAX_VALUE);
		Ui.show(false, label);
		return label;
	}

	/** Đặt chữ cảnh báo, {@code null} thì ẩn. */
	static void warn(Label label, String text) {
		label.setText(text == null ? "" : text);
		Ui.show(text != null, label);
	}

	static Label note(String text) {
		Label label = Ui.label(text, "ob-report-note");
		label.setWrapText(true);
		return label;
	}

	static TabPane tabs(String id) {
		TabPane tabs = new TabPane();
		tabs.setId(id);
		tabs.setSide(Side.TOP);
		tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
		tabs.getStyleClass().addAll("ob-report-tabs", "floating");
		return tabs;
	}

	static Tab tab(String id, String title, Node content) {
		Tab tab = new Tab(title, content);
		tab.setId(id);
		tab.setClosable(false);
		return tab;
	}

	static VBox column(Node... nodes) {
		VBox box = new VBox(Ui.SPACE_3, nodes);
		box.setFillWidth(true);
		return box;
	}

	/** Hiện/ẩn thẻ {@code tab} ở vị trí {@code index} (nếu đang ẩn thì chèn lại đúng chỗ). */
	static void showTab(TabPane tabs, Tab tab, int index, boolean visible) {
		boolean present = tabs.getTabs().contains(tab);
		if (visible && !present) {
			tabs.getTabs().add(Math.min(index, tabs.getTabs().size()), tab);
		} else if (!visible && present) {
			tabs.getTabs().remove(tab);
		}
	}
}
