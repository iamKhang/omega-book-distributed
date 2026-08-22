package com.omegabook.fx.screens.inventory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.inventory.CountRequest;
import com.omegabook.common.dto.inventory.StocktakeDto;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Errors;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.EditingCell;

import atlantafx.base.theme.Styles;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.css.PseudoClass;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Bảng đếm của phiếu kiểm kê (phần "Lưu số đếm" và "Đếm nhanh" của {@code Stocktake_GUI}): quét hoặc nhập mã rồi Enter
 * để +1, sửa thẳng ô Thực đếm và Nguyên nhân; dòng đã sửa hiện "chưa lưu" cho tới khi bấm Lưu. Lưu không đóng bảng
 * (đếm nhiều đợt); đóng khi còn dòng chưa lưu thì hỏi lại. Kết quả là phiếu sau lần lưu cuối, rỗng nếu chưa lưu.
 */
final class CountSheetDialog {

	private static final PseudoClass UNSAVED = PseudoClass.getPseudoClass("unsaved");

	private final OmegaBookApi api;
	private final CountSheet sheet;
	private final ObservableList<CountSheet.Row> rows = FXCollections.observableArrayList();
	private final FilteredList<CountSheet.Row> visible = new FilteredList<>(rows);
	private final TableView<CountSheet.Row> table = new TableView<>(visible);
	private final TextField scan = new TextField();
	private final ChoiceField<Predicate<CountSheet.Row>> show;
	private final Label summary = Ui.label("", "ob-note");
	private final Label banner = Ui.label("", "ob-form-banner");
	private final Dialog<StocktakeDto> dialog = new Dialog<>();
	private final ProgressIndicator progress = new ProgressIndicator();
	private final Map<String, String> codes = new HashMap<>();
	private Button save;
	private boolean busy;
	private boolean closed;
	private StocktakeDto saved;

	private CountSheetDialog(Node owner, OmegaBookApi api, StocktakeDto stocktake) {
		this.api = api;
		this.sheet = new CountSheet(stocktake);
		show = new ChoiceField<>(List.of(new Choice<>("Tất cả dòng", row -> true),
				new Choice<>("Chưa đếm", row -> row.counted() == null),
				new Choice<>("Bị lệch", row -> !row.dirty() && row.line().difference() != null
						&& row.line().difference() != 0),
				new Choice<>("Chưa lưu", CountSheet.Row::dirty)));
		show.setId("count-show");
		show.getSelectionModel().selectFirst();
		show.valueProperty().addListener((obs, old, now) -> applyFilter());
		build(owner, stocktake);
		fill();
	}

	private void build(Node owner, StocktakeDto stocktake) {
		dialog.setTitle("Đếm hàng " + stocktake.stocktakeId());
		dialog.setHeaderText("Đếm hàng · " + stocktake.stocktakeId() + " · " + stocktake.storeName());
		ButtonType saveType = new ButtonType("Lưu số đếm", ButtonBar.ButtonData.OK_DONE);
		ButtonType closeType = new ButtonType("Đóng", ButtonBar.ButtonData.CANCEL_CLOSE);
		dialog.getDialogPane().getButtonTypes().addAll(closeType, saveType);
		save = (Button) dialog.getDialogPane().lookupButton(saveType);
		save.setId("count-save");
		save.getStyleClass().add(Styles.ACCENT);
		progress.setPrefSize(18, 18);
		progress.setVisible(false);
		save.setGraphic(progress);
		Button close = (Button) dialog.getDialogPane().lookupButton(closeType);
		close.setId("count-close");
		save.addEventFilter(ActionEvent.ACTION, e -> {
			e.consume();
			save();
		});
		// Nút Đóng và nút X của cửa sổ đều đi qua yêu cầu đóng này (hỏi một lần).
		dialog.setOnCloseRequest(e -> {
			if (!mayClose()) {
				e.consume();
			}
		});
		dialog.setResultConverter(button -> saved);
		dialog.setOnHidden(e -> closed = true);

		scan.setId("count-scan");
		scan.setPromptText("Quét/nhập mã, Enter để +1");
		scan.setPrefWidth(280);
		scan.getStyleClass().add("ob-scan-field");
		scan.setOnAction(e -> scan());
		summary.setId("count-summary");
		banner.setId("count-error");
		banner.setMaxWidth(Double.MAX_VALUE);
		Ui.show(false, banner);

		table.setId("count-table");
		table.setEditable(true);
		table.getStyleClass().addAll("ob-table", Styles.BORDERED);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		table.getColumns().setAll(columns());
		table.setRowFactory(view -> {
			return new TableRow<>() {
				@Override
				protected void updateItem(CountSheet.Row item, boolean empty) {
					super.updateItem(item, empty);
					pseudoClassStateChanged(UNSAVED, !empty && item != null && item.dirty());
				}
			};
		});
		table.setPrefHeight(460);
		VBox.setVgrow(table, Priority.ALWAYS);

		HBox scanBox = new HBox(Ui.SPACE_2, Icons.of(Icons.SEARCH, 18), scan);
		scanBox.getStyleClass().add("ob-scan");
		scanBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
		HBox tools = new HBox(Ui.SPACE_3, scanBox, StockParts.field("Hiện", show), Ui.spacer(), summary);
		tools.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
		tools.getStyleClass().add("ob-form-row");
		VBox content = new VBox(Ui.SPACE_3, banner,
				StockParts.callout(Icons.INFO, "Đếm thực tế rồi ghi vào cột Thực đếm (để trống: chưa đếm). Tồn hệ"
						+ " thống được chụp lúc lưu số đếm, nên cửa hàng vẫn bán được trong lúc kiểm. Dòng lệch cần"
						+ " ghi nguyên nhân trước khi cân bằng kho.", Tone.INFO),
				tools, table);
		content.getStyleClass().add("ob-doc-form");
		content.setPrefWidth(1100);
		StockStyles.apply(content);
		dialog.getDialogPane().setContent(content);
		Dialogs.prepare(dialog, owner);
		FitDialog.install(dialog);
	}

	private List<TableColumn<CountSheet.Row, ?>> columns() {
		TableColumn<CountSheet.Row, Integer> counted = new TableColumn<>("Thực đếm");
		counted.setCellValueFactory(cell -> cell.getValue().counted);
		counted.setCellFactory(c -> editable(new EditingCell<>(Converters.INTEGER, "number")));
		counted.setOnEditCommit(e -> {
			e.getRowValue().counted(e.getNewValue());
			changed();
		});
		counted.setPrefWidth(90);
		TableColumn<CountSheet.Row, String> reason = new TableColumn<>("Nguyên nhân");
		reason.setCellValueFactory(cell -> cell.getValue().reason);
		reason.setCellFactory(c -> editable(new EditingCell<>(Converters.TEXT, null)));
		reason.setOnEditCommit(e -> {
			e.getRowValue().reason(e.getNewValue());
			changed();
		});
		reason.setPrefWidth(200);
		TableColumn<CountSheet.Row, CountSheet.Row> difference = new TableColumn<>("Chênh lệch");
		difference.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue()));
		difference.setCellFactory(c -> new TableCell<>() {
			{
				getStyleClass().add("number");
			}

			@Override
			protected void updateItem(CountSheet.Row item, boolean empty) {
				super.updateItem(item, empty);
				getStyleClass().removeAll("qty-in", "qty-out", "unsaved");
				if (empty || item == null) {
					setText(null);
					return;
				}
				if (item.dirty()) {
					setText("chưa lưu");
					getStyleClass().add("unsaved");
					return;
				}
				Integer value = item.line().difference();
				if (value == null || value == 0) {
					setText(value == null ? "" : "0");
					return;
				}
				setText(StockParts.signed(value));
				getStyleClass().add(value > 0 ? "qty-in" : "qty-out");
			}
		});
		difference.setPrefWidth(90);
		return List.of(Columns.text("Mã sản phẩm", r -> r.line().productId(), 110),
				Columns.text("Tên sản phẩm", r -> r.line().productName(), 240),
				Columns.formatted("Tồn hệ thống", r -> r.line().systemQuantity(),
						value -> value == null ? "" : Formats.number(value), 100),
				counted, difference,
				Columns.formatted("Giá trị lệch", r -> r.dirty() ? null : r.line().differenceValue(),
						value -> value == null || value == 0 ? "" : Formats.money(value), 110),
				reason,
				Columns.text("Người đếm", r -> r.line().countedByName() == null ? ""
						: r.line().countedByName() + " " + Formats.dateTime(r.line().countedAt()), 170));
	}

	private static <S, V> EditingCell<S, V> editable(EditingCell<S, V> cell) {
		cell.getStyleClass().add("editable-cell");
		return cell;
	}

	private void fill() {
		rows.setAll(sheet.rows());
		changed();
	}

	private void changed() {
		summary.setText(sheet.summary());
		applyFilter();
		table.refresh();
	}

	private void applyFilter() {
		Predicate<CountSheet.Row> filter = show.selectedValue();
		visible.setPredicate(filter == null ? row -> true : filter);
	}

	// ---------------------------------------------------------------- đếm nhanh

	private void scan() {
		String code = scan.getText() == null ? "" : scan.getText().trim();
		if (code.isEmpty() || busy) {
			return;
		}
		scan.clear();
		if (sheet.find(code) != null) {
			counted(code);
			return;
		}
		String known = codes.get(code.toLowerCase());
		if (known != null) {
			counted(known);
			return;
		}
		// Mã vạch/ISBN: hỏi server mã sản phẩm. Không khoá ô quét để quét liên tiếp không mất lần nào.
		Tasks.call(() -> api.productByCode(code)).onSuccess(product -> {
			if (closed) {
				return;
			}
			String id = product == null ? null : product.productId();
			if (id != null && sheet.find(id) != null) {
				codes.put(code.toLowerCase(), id);
				counted(id);
			} else {
				notInSheet(code);
			}
		}).onError(error -> {
			if (!closed) {
				notInSheet(code);
			}
		}).start();
	}

	private void counted(String productId) {
		CountSheet.Row row = sheet.increment(productId);
		if (row == null) {
			notInSheet(productId);
			return;
		}
		changed();
		if (!visible.contains(row)) {
			show.getSelectionModel().selectFirst();
		}
		table.getSelectionModel().select(row);
		table.scrollTo(row);
	}

	private void notInSheet(String code) {
		Toasts.warning("Sản phẩm " + code + " không thuộc phiếu kiểm kê này");
	}

	// ---------------------------------------------------------------- lưu, đóng

	private void save() {
		if (busy) {
			return;
		}
		Ui.show(false, banner);
		if (sheet.dirtyCount() == 0) {
			Toasts.info("Không có số đếm nào thay đổi");
			return;
		}
		String problem = sheet.validate();
		if (problem != null) {
			error(problem);
			return;
		}
		CountRequest request = sheet.request();
		String id = sheet.stocktake().stocktakeId();
		setBusy(true);
		Tasks.call(() -> api.countStocktake(id, request)).disable(save, table, scan).onSuccess(result -> {
			setBusy(false);
			saved = result;
			sheet.replace(result);
			fill();
			Toasts.success("Đã lưu " + request.lines().size() + " dòng");
		}).onError(error -> {
			setBusy(false);
			Errors.Problem described = Errors.describe(error);
			error(described.detail() == null ? described.message()
					: described.message() + "\n" + described.detail());
		}).start();
	}

	private void error(String message) {
		banner.setText(message);
		Ui.show(true, banner);
	}

	private void setBusy(boolean value) {
		busy = value;
		progress.setVisible(value);
	}

	private boolean mayClose() {
		if (busy) {
			return false;
		}
		int dirty = sheet.dirtyCount();
		return dirty == 0 || Dialogs.confirmDanger(table, "Đóng bảng đếm",
				"Có " + dirty + " dòng chưa lưu. Đóng và bỏ các số đếm này?", null, "Bỏ số đếm");
	}

	/** Mở bảng đếm (chặn tới khi đóng); phiếu sau lần lưu cuối, rỗng nếu chưa lưu lần nào. */
	static Optional<StocktakeDto> open(Node owner, OmegaBookApi api, StocktakeDto stocktake) {
		return new CountSheetDialog(owner, api, stocktake).dialog.showAndWait();
	}
}
