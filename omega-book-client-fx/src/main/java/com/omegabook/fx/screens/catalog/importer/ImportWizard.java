package com.omegabook.fx.screens.catalog.importer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

import org.kordamp.ikonli.material2.Material2OutlinedAL;

import com.omegabook.client.api.ApiException;
import com.omegabook.client.catalog.ImportPreview;
import com.omegabook.client.catalog.ImportPreview.Filter;
import com.omegabook.client.catalog.ImportPreview.RowStatus;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.catalog.ProductImportDto;
import com.omegabook.common.dto.catalog.ProductImportRowDto;
import com.omegabook.common.enums.ProductImportColumn;
import com.omegabook.common.enums.ProductImportStatus;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.fx.concurrent.FxExecutor;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.catalog.CatalogFiles;
import com.omegabook.fx.screens.catalog.CatalogStyles;
import com.omegabook.fx.screens.catalog.ImageCache;
import com.omegabook.fx.screens.catalog.Parts;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Errors;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Skeleton;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.image.ImageView;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Trình nhập sản phẩm từ Excel theo ba bước (thay {@code ProductImportDialog}): 1. tải file mẫu, chọn hoặc kéo thả file
 * .xlsx (tối đa 50 MB, kiểm tra trên máy trước khi gửi) rồi tải lên để server kiểm tra; 2. xem trước từng sheet, lọc
 * theo trạng thái bằng các ô đếm, xem thông báo và ảnh của từng dòng, tải file lỗi, huỷ lần nhập, nhập các dòng hợp
 * lệ; 3. kết quả ghi. Chưa thêm sản phẩm nào cho tới khi bấm "Nhập N dòng hợp lệ". Đóng khi còn dòng hợp lệ chưa nhập
 * thì hỏi rồi huỷ lần kiểm tra ở nền.
 */
public final class ImportWizard {

	/** Ảnh thu nhỏ của các dòng (theo lần nhập/sheet/dòng/vị trí). */
	static final ImageCache THUMBNAILS = new ImageCache(120);
	static final int THUMBNAIL = 96;

	private enum Step {
		FILE("Chuẩn bị file"), PREVIEW("Kiểm tra và xem trước"), RESULT("Kết quả");

		final String label;

		Step(String label) {
			this.label = label;
		}
	}

	private final OmegaBookApi api;
	private final Dialog<Boolean> dialog = new Dialog<>();
	private final SimpleBooleanProperty busy = new SimpleBooleanProperty(this, "busy", false);
	private final HBox steps = new HBox();
	private final StackPane body = new StackPane();
	private final Label progressText = Ui.label("", "ob-progress");
	private final ProgressIndicator progress = new ProgressIndicator();
	private final HBox progressBox;
	private final HBox footer = new HBox(Ui.SPACE_2);

	// Bước 1
	private final Button template = Ui.button("Tải file mẫu", Material2OutlinedAL.CLOUD_DOWNLOAD);
	private final Button choose = Ui.primary("Chọn file Excel...", Icons.ADD);
	private final VBox dropzone = new VBox(Ui.SPACE_2);
	private final Label fileMessage = Ui.label("", "ob-field-error");
	private final VBox fileStep;

	// Bước 2, 3
	private final Label fileName = Ui.label("", "ob-import-file-name");
	private final StatusBadge statusBadge = new StatusBadge("", Tone.NEUTRAL);
	private final Label summary = Ui.label("", "ob-note");
	private final Label hint = Ui.label("", "ob-note");
	private final VBox resultBox = new VBox(Ui.SPACE_2);
	private final HBox counters = new HBox(Ui.SPACE_2);
	private final ToggleGroup filterGroup = new ToggleGroup();
	private final Map<Filter, ToggleButton> filterButtons = new EnumMap<>(Filter.class);
	private final TabPane tabs = new TabPane();
	private final Tab bookTab = new Tab();
	private final Tab stationeryTab = new Tab();
	private final TableView<ProductImportRowDto> bookTable = table("import-table-books");
	private final TableView<ProductImportRowDto> stationeryTable = table("import-table-stationery");
	private final Label rowTitle = Ui.label("Chọn một dòng để xem thông báo và ảnh", "ob-section-title");
	private final VBox rowMessages = new VBox(Ui.SPACE_1);
	private final FlowPane rowImages = new FlowPane(Ui.SPACE_2, Ui.SPACE_2);
	private final VBox previewStep;

	private final Button cancelImport = Ui.button("Huỷ lần nhập", Icons.CLOSE);
	private final Button errors = Ui.button("Tải file lỗi", Icons.EXPORT);
	private final Button another = Ui.button("Chọn file khác", Icons.REFRESH);
	private final Button commit = Ui.primary("Nhập dòng hợp lệ", Icons.SAVE);
	private final Button done = Ui.primary("Xong", Icons.SUCCESS);
	private final Button close;

	private ProductImportDto current;
	private Filter filter = Filter.ALL;
	private boolean createdAny;
	/** Tăng mỗi lần chọn dòng khác, để bỏ ảnh tải muộn của dòng cũ. */
	private int imageRequest;

	private ImportWizard(Node owner, OmegaBookApi api) {
		this.api = api;
		dialog.setTitle("Nhập sản phẩm từ Excel");
		dialog.setHeaderText(null);
		dialog.setResizable(true);
		ButtonType closeType = new ButtonType("Đóng", ButtonBar.ButtonData.CANCEL_CLOSE);
		dialog.getDialogPane().getButtonTypes().add(closeType);
		close = (Button) dialog.getDialogPane().lookupButton(closeType);
		close.setId("import-close");
		close.addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
			if (!mayClose()) {
				e.consume();
			}
		});
		dialog.setOnCloseRequest(e -> {
			if (!closing && !mayClose()) {
				e.consume();
			}
		});
		dialog.setResultConverter(button -> createdAny);

		progress.setPrefSize(18, 18);
		progressText.setId("import-progress");
		progressBox = Ui.row(Ui.SPACE_2, progress, progressText);
		progressBox.setAlignment(Pos.CENTER_LEFT);
		Ui.show(false, progressBox);

		fileStep = buildFileStep();
		previewStep = buildPreviewStep();
		steps.getStyleClass().add("ob-steps");
		steps.setId("import-steps");
		footer.setAlignment(Pos.CENTER_RIGHT);

		BorderPane root = new BorderPane(body);
		root.setTop(steps);
		HBox bottom = new HBox(Ui.SPACE_3, progressBox, Ui.spacer(), footer);
		bottom.setAlignment(Pos.CENTER_LEFT);
		root.setBottom(bottom);
		BorderPane.setMargin(body, new javafx.geometry.Insets(Ui.SPACE_4, 0, Ui.SPACE_4, 0));
		root.getStyleClass().add("ob-wizard");
		root.setId("import-wizard");
		root.setPrefSize(1040, 680);
		CatalogStyles.apply(root);
		dialog.getDialogPane().setContent(root);

		template.setId("import-template");
		choose.setId("import-choose");
		cancelImport.setId("import-cancel");
		errors.setId("import-errors");
		another.setId("import-another");
		commit.setId("import-commit");
		done.setId("import-done");
		template.setOnAction(e -> downloadTemplate());
		choose.setOnAction(e -> chooseFile());
		another.setOnAction(e -> chooseFile());
		commit.setOnAction(e -> commit());
		errors.setOnAction(e -> downloadErrors());
		cancelImport.setOnAction(e -> cancelImport());
		done.setOnAction(e -> close.fire());
		for (Node node : List.of(template, choose, cancelImport, errors, another, commit, done)) {
			((Button) node).disableProperty().bind(busy);
		}
		Dialogs.prepare(dialog, owner);
		render();
	}

	/**
	 * Mở trình nhập (chặn tới khi đóng).
	 *
	 * @return {@code true} nếu đã thêm ít nhất một sản phẩm (danh sách sản phẩm cần tải lại)
	 */
	public static boolean show(Node owner, OmegaBookApi api) {
		return create(owner, api).dialog.showAndWait().orElse(false);
	}

	/** Tạo mà chưa mở (test). */
	static ImportWizard create(Node owner, OmegaBookApi api) {
		return new ImportWizard(owner, api);
	}

	Dialog<Boolean> dialog() {
		return dialog;
	}

	ProductImportDto current() {
		return current;
	}

	// ---------------------------------------------------------------- dựng giao diện

	private VBox buildFileStep() {
		Label title = Ui.label("Kéo thả file Excel vào đây", "ob-dropzone-title");
		Label text = Ui.label("File .xlsx theo mẫu, tối đa " + OmegaBookApi.megabytes(OmegaBookApi.MAX_IMPORT_FILE_BYTES)
				+ " và 1.000 dòng. Server kiểm tra từng dòng, chưa thêm sản phẩm nào cho tới khi bạn bấm Nhập.",
				"ob-dropzone-text");
		text.setWrapText(true);
		dropzone.getChildren().addAll(Icons.of(Material2OutlinedAL.CLOUD_UPLOAD, 36), title, text, choose);
		dropzone.getStyleClass().add("ob-dropzone");
		dropzone.setId("import-dropzone");
		dropzone.setAlignment(Pos.CENTER);
		dropzone.setMinHeight(240);
		dropzone.setOnDragOver(e -> {
			if (!busy.get() && e.getDragboard().hasFiles()) {
				e.acceptTransferModes(TransferMode.COPY);
				if (!dropzone.getStyleClass().contains("drag-over")) {
					dropzone.getStyleClass().add("drag-over");
				}
			}
			e.consume();
		});
		dropzone.setOnDragExited(e -> dropzone.getStyleClass().remove("drag-over"));
		dropzone.setOnDragDropped(e -> {
			List<java.io.File> files = e.getDragboard().hasFiles() ? e.getDragboard().getFiles() : List.of();
			dropzone.getStyleClass().remove("drag-over");
			e.setDropCompleted(!files.isEmpty());
			e.consume();
			if (!files.isEmpty()) {
				Path file = files.get(0).toPath();
				Platform.runLater(() -> {
					if (confirmReplace()) {
						upload(file);
					}
				});
			}
		});
		fileMessage.setId("import-file-message");
		fileMessage.setWrapText(true);
		Ui.show(false, fileMessage);

		VBox templateCard = new VBox(Ui.SPACE_2, Parts.formSection("Bước 1 · Lấy file mẫu",
				"Mẫu có hai sheet Sach và VanPhongPham, danh sách chọn theo danh mục hiện tại. Dán ảnh vào cột Ảnh."),
				template);
		VBox rules = new VBox(Ui.SPACE_1, Parts.sectionTitle("Quy tắc"),
				Parts.note("• Chỉ thêm sản phẩm mới; tồn kho 0, giá vốn 0 như thêm tay."),
				Parts.note("• Dòng đã có (trùng ISBN, mã vạch) được bỏ qua."),
				Parts.note("• Dòng lỗi không được thêm; tải file lỗi để sửa rồi tải lên lại."),
				Parts.note("• Kết quả kiểm tra được giữ 24 giờ."));
		VBox left = new VBox(Ui.SPACE_6, templateCard, rules);
		left.setPrefWidth(320);
		left.setMinWidth(280);
		VBox right = new VBox(Ui.SPACE_2, Parts.formSection("Bước 2 · Tải file lên để kiểm tra", null), dropzone,
				fileMessage);
		HBox.setHgrow(right, Priority.ALWAYS);
		return new VBox(Ui.row(Ui.SPACE_8, left, right));
	}

	private VBox buildPreviewStep() {
		fileName.setId("import-file");
		statusBadge.setId("import-status");
		summary.setId("import-summary");
		hint.setId("import-hint");
		summary.setWrapText(true);
		hint.setWrapText(true);
		resultBox.setId("import-result");
		HBox head = Ui.row(Ui.SPACE_2, Icons.of(Icons.EXPORT, 20), fileName, statusBadge);
		head.getStyleClass().add("ob-import-file");
		head.setAlignment(Pos.CENTER_LEFT);

		counters.getStyleClass().add("ob-counters");
		for (Filter value : Filter.values()) {
			ToggleButton button = new ToggleButton();
			button.getStyleClass().addAll("ob-counter", counterTone(value));
			button.setId("import-filter-" + Ui.slug(value.name()));
			button.setToggleGroup(filterGroup);
			button.setUserData(value);
			filterButtons.put(value, button);
			counters.getChildren().add(button);
		}
		filterGroup.selectedToggleProperty().addListener((obs, old, now) -> {
			if (now == null) {
				old.setSelected(true);
				return;
			}
			filter = (Filter) now.getUserData();
			renderRows();
		});
		filterButtons.get(Filter.ALL).setSelected(true);

		bookTab.setContent(bookTable);
		stationeryTab.setContent(stationeryTable);
		bookTab.setClosable(false);
		stationeryTab.setClosable(false);
		tabs.getTabs().addAll(bookTab, stationeryTab);
		tabs.setId("import-tabs");
		tabs.getSelectionModel().selectedItemProperty().addListener((obs, old, now) -> showRow(selectedRow()));
		VBox.setVgrow(tabs, Priority.ALWAYS);

		rowMessages.setId("import-row-messages");
		rowMessages.getStyleClass().add("ob-row-messages");
		rowImages.setId("import-row-images");
		rowTitle.setWrapText(true);
		VBox side = new VBox(Ui.SPACE_3, rowTitle, rowMessages, Parts.sectionTitle("Ảnh (ảnh đầu là ảnh chính)"),
				rowImages);
		side.setPrefWidth(280);
		side.setMinWidth(240);
		javafx.scene.control.ScrollPane sideScroll = new javafx.scene.control.ScrollPane(side);
		sideScroll.setFitToWidth(true);
		sideScroll.setPrefWidth(300);
		sideScroll.setHbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER);

		HBox content = new HBox(Ui.SPACE_4, tabs, sideScroll);
		HBox.setHgrow(tabs, Priority.ALWAYS);
		VBox.setVgrow(content, Priority.ALWAYS);
		VBox box = new VBox(Ui.SPACE_3, head, summary, hint, resultBox, counters, content);
		return box;
	}

	private static String counterTone(Filter value) {
		return switch (value) {
		case ALL -> "tone-accent";
		case VALID -> "tone-success";
		case WARNINGS -> "tone-warning";
		case ERRORS -> "tone-danger";
		case SKIPPED -> "tone-neutral";
		};
	}

	private TableView<ProductImportRowDto> table(String id) {
		TableView<ProductImportRowDto> table = new TableView<>();
		table.setId(id);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		table.setPlaceholder(new VBox(Ui.SPACE_2, Icons.of(Icons.EMPTY, 28), Ui.label("Không có dòng nào khớp bộ lọc",
				"text-muted")) {
			{
				setAlignment(Pos.CENTER);
			}
		});
		TableColumn<ProductImportRowDto, Number> row = new TableColumn<>("Dòng");
		row.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().rowNumber()));
		row.setPrefWidth(60);
		TableColumn<ProductImportRowDto, ProductImportRowDto> status = new TableColumn<>("Trạng thái");
		status.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue()));
		status.setCellFactory(c -> new TableCell<>() {
			private final StatusBadge badge = new StatusBadge("", Tone.NEUTRAL);

			@Override
			protected void updateItem(ProductImportRowDto item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null) {
					setGraphic(null);
				} else {
					badge.set(ImportPreview.statusText(item), tone(ImportPreview.status(item)));
					setGraphic(badge);
				}
			}
		});
		status.setPrefWidth(160);
		table.getColumns().add(row);
		table.getColumns().add(status);
		table.getColumns().add(text("Tên", item -> item.name() == null ? "" : item.name(), 240));
		table.getColumns().add(text("ISBN / Mã vạch", ImportPreview::code, 150));
		table.getColumns().add(text("Giá", item -> priceText(ImportPreview.cell(item,
				item.kind() == ProductKind.STATIONERY ? ProductImportColumn.STATIONERY_PRICE
						: ProductImportColumn.BOOK_PRICE)), 100));
		table.getColumns().add(text("Ảnh",
				item -> item.images() == null || item.images().isEmpty() ? "" : String.valueOf(item.images().size()), 50));
		table.getColumns().add(text("Thông báo", ImportPreview::messageSummary, 300));
		table.getSelectionModel().selectedItemProperty().addListener((obs, old, now) -> showRow(now));
		return table;
	}

	private static TableColumn<ProductImportRowDto, String> text(String title,
			java.util.function.Function<ProductImportRowDto, String> value, double width) {
		TableColumn<ProductImportRowDto, String> column = new TableColumn<>(title);
		column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
		column.setPrefWidth(width);
		return column;
	}

	static Tone tone(RowStatus status) {
		return switch (status) {
		case OK, CREATED -> Tone.SUCCESS;
		case WARNING -> Tone.WARNING;
		case ERROR, FAILED -> Tone.DANGER;
		case SKIPPED -> Tone.NEUTRAL;
		};
	}

	static Tone tone(ProductImportStatus status) {
		return switch (status) {
		case VALIDATED -> Tone.INFO;
		case COMMITTED -> Tone.SUCCESS;
		case EXPIRED, CANCELLED -> Tone.NEUTRAL;
		};
	}

	static String statusLabel(ProductImportStatus status) {
		return switch (status) {
		case VALIDATED -> "Chờ nhập";
		case COMMITTED -> "Đã nhập";
		case EXPIRED -> "Đã hết hạn";
		case CANCELLED -> "Đã huỷ";
		};
	}

	/** Giá như đã đọc; số nguyên thì định dạng tiền cho dễ đọc. */
	static String priceText(String value) {
		return value != null && value.matches("\\d{1,12}") ? Formats.money(Double.parseDouble(value)) : value;
	}

	// ---------------------------------------------------------------- hiển thị

	private Step step() {
		if (current == null) {
			return Step.FILE;
		}
		return current.status() == ProductImportStatus.COMMITTED ? Step.RESULT : Step.PREVIEW;
	}

	private void render() {
		Step step = step();
		steps.getChildren().clear();
		for (Step value : Step.values()) {
			if (value.ordinal() > 0) {
				Node line = new javafx.scene.layout.Region();
				line.getStyleClass().add("ob-step-line");
				HBox.setHgrow(line, Priority.ALWAYS);
				steps.getChildren().add(line);
			}
			Label index = Ui.label(value.ordinal() < step.ordinal() ? "✓" : String.valueOf(value.ordinal() + 1),
					"ob-step-index");
			HBox item = Ui.row(Ui.SPACE_2, index, Ui.label(value.label, "ob-step-label"));
			item.setAlignment(Pos.CENTER_LEFT);
			item.getStyleClass().add("ob-step");
			item.setId("import-step-" + (value.ordinal() + 1));
			if (value == step) {
				item.getStyleClass().add("active");
			} else if (value.ordinal() < step.ordinal()) {
				item.getStyleClass().add("done");
			}
			steps.getChildren().add(item);
		}
		body.getChildren().setAll(step == Step.FILE ? fileStep : previewStep);
		footer.getChildren().clear();
		if (step == Step.FILE) {
			return;
		}
		ProductImportDto result = current;
		fileName.setText(result.fileName() + "  ·  " + result.importId());
		statusBadge.set(statusLabel(result.status()), tone(result.status()));
		summary.setText(ImportPreview.summary(result));
		String hintText = hint(result);
		hint.setText(hintText);
		Ui.show(!hintText.isEmpty(), hint);
		renderResult(result);
		renderCounters(result);
		renderRows();
		boolean validated = result.status() == ProductImportStatus.VALIDATED;
		boolean committable = ImportPreview.committable(result);
		commit.setText(committable ? "Nhập " + Formats.number(result.validRows()) + " dòng hợp lệ" : "Nhập dòng hợp lệ");
		if (validated) {
			footer.getChildren().add(cancelImport);
		}
		if (ImportPreview.hasErrors(result)) {
			footer.getChildren().add(errors);
		}
		footer.getChildren().add(another);
		if (step == Step.RESULT) {
			footer.getChildren().add(done);
		} else if (validated) {
			footer.getChildren().add(commit);
			commit.disableProperty().unbind();
			commit.disableProperty().bind(busy.or(new SimpleBooleanProperty(!committable)));
		}
	}

	static String hint(ProductImportDto result) {
		List<String> parts = new ArrayList<>();
		if (result.status() == ProductImportStatus.VALIDATED && result.expiresAt() != null) {
			parts.add("Chưa thêm sản phẩm nào. Kết quả kiểm tra giữ tới " + Formats.dateTime(result.expiresAt()));
		}
		if (result.status() == ProductImportStatus.EXPIRED) {
			parts.add("Lần kiểm tra đã hết hạn, hãy tải file lên lại.");
		}
		if (result.status() == ProductImportStatus.CANCELLED) {
			parts.add("Lần kiểm tra đã bị huỷ, không sản phẩm nào được thêm.");
		}
		if (result.sameFileImportId() != null) {
			parts.add("Lưu ý: đúng file này đã được nhập ở lần " + result.sameFileImportId()
					+ " (các dòng đã thêm khi đó sẽ bị bỏ qua)");
		}
		return String.join("  ·  ", parts);
	}

	private void renderResult(ProductImportDto result) {
		resultBox.getChildren().clear();
		if (result.status() != ProductImportStatus.COMMITTED) {
			Ui.show(false, resultBox);
			return;
		}
		Ui.show(true, resultBox);
		resultBox.getChildren().add(Parts.callout(result.failedRows() > 0 ? Icons.WARNING : Icons.SUCCESS,
				resultText(result), result.failedRows() > 0 ? Tone.WARNING : Tone.SUCCESS));
	}

	static String resultText(ProductImportDto result) {
		String message = "Đã thêm " + Formats.number(result.createdRows()) + " sản phẩm.";
		if (result.failedRows() > 0) {
			message += " " + result.failedRows() + " dòng lỗi khi ghi (ví dụ ISBN vừa được dùng cho sản phẩm khác).";
		}
		if (ImportPreview.hasErrors(result)) {
			message += " Bấm \"Tải file lỗi\" để lấy các dòng lỗi, sửa rồi tải lên lại.";
		}
		return message;
	}

	/** Số dòng (cả hai sheet) của từng bộ lọc. */
	static Map<Filter, Integer> counts(ProductImportDto result) {
		Map<Filter, Integer> counts = new EnumMap<>(Filter.class);
		for (Filter value : Filter.values()) {
			int count = 0;
			if (result != null && result.rows() != null) {
				for (ProductImportRowDto row : result.rows()) {
					if (value.accepts(row)) {
						count++;
					}
				}
			}
			counts.put(value, count);
		}
		return counts;
	}

	private void renderCounters(ProductImportDto result) {
		Map<Filter, Integer> counts = counts(result);
		filterButtons.forEach((value, button) -> {
			Label number = Ui.label(Formats.number(counts.get(value)), "ob-counter-value");
			Label label = Ui.label(value.toString(), "ob-counter-label");
			VBox content = new VBox(number, label);
			button.setGraphic(content);
			button.setText(null);
		});
	}

	private void renderRows() {
		if (current == null) {
			return;
		}
		List<ProductImportRowDto> books = ImportPreview.rows(current, ImportPreview.BOOK_SHEET, filter);
		List<ProductImportRowDto> stationery = ImportPreview.rows(current, ImportPreview.STATIONERY_SHEET, filter);
		bookTable.getItems().setAll(books);
		stationeryTable.getItems().setAll(stationery);
		bookTab.setText("Sách (" + books.size() + ")");
		stationeryTab.setText("Văn phòng phẩm (" + stationery.size() + ")");
		showRow(selectedRow());
	}

	private ProductImportRowDto selectedRow() {
		TableView<ProductImportRowDto> table = tabs.getSelectionModel().getSelectedItem() == stationeryTab
				? stationeryTable
				: bookTable;
		return table.getSelectionModel().getSelectedItem();
	}

	private void showRow(ProductImportRowDto row) {
		int request = ++imageRequest;
		rowMessages.getChildren().clear();
		rowImages.getChildren().clear();
		if (row == null) {
			rowTitle.setText("Chọn một dòng để xem thông báo và ảnh");
			return;
		}
		rowTitle.setText("Dòng " + row.rowNumber() + (row.name() == null ? "" : " · " + row.name()));
		List<String> messages = ImportPreview.messages(row);
		if (messages.isEmpty()) {
			rowMessages.getChildren().add(Parts.note("Không có lỗi, cảnh báo."));
		}
		for (String message : messages) {
			Label label = Ui.label(message, "ob-row-message", message.startsWith("Lỗi") ? "danger" : "warning");
			label.setWrapText(true);
			rowMessages.getChildren().add(label);
		}
		int count = row.images() == null ? 0 : row.images().size();
		if (count == 0) {
			rowImages.getChildren().add(Parts.note("Dòng này không có ảnh hợp lệ"));
			return;
		}
		ProductImportDto result = current;
		if (result.status() != ProductImportStatus.VALIDATED && result.status() != ProductImportStatus.COMMITTED) {
			rowImages.getChildren().add(Parts.note(count + " ảnh (ảnh tạm đã bị xoá, không xem được)"));
			return;
		}
		for (int position = 0; position < count; position++) {
			rowImages.getChildren().add(thumbnail(result.importId(), row, position, request));
		}
	}

	private Node thumbnail(String importId, ProductImportRowDto row, int position, int request) {
		StackPane tile = new StackPane();
		tile.getStyleClass().add("ob-import-thumb");
		tile.setPrefSize(THUMBNAIL, THUMBNAIL);
		tile.setMinSize(THUMBNAIL, THUMBNAIL);
		javafx.scene.control.Tooltip.install(tile,
				new javafx.scene.control.Tooltip(position == 0 ? "Ảnh chính" : "Ảnh " + (position + 1)));
		String key = importId + "/" + row.sheet() + "/" + row.rowNumber() + "/" + position;
		ImageCache.Decoded cached = THUMBNAILS.get(key);
		if (cached != null) {
			tile.getChildren().add(view(cached));
			return tile;
		}
		tile.getChildren().add(Skeleton.line(THUMBNAIL - 12, THUMBNAIL - 12));
		String sheet = row.sheet();
		int rowNumber = row.rowNumber();
		FxExecutor.io().execute(() -> {
			ImageCache.Decoded decoded;
			String problem = null;
			try {
				decoded = THUMBNAILS.load(key,
						() -> api.productImportImage(importId, sheet, rowNumber, position, THUMBNAIL * 2), THUMBNAIL, 0);
				if (decoded == null) {
					problem = "Không xem được";
				}
			} catch (Exception e) {
				decoded = null;
				problem = "Lỗi tải ảnh";
			}
			ImageCache.Decoded image = decoded;
			String text = problem;
			Platform.runLater(() -> {
				if (request != imageRequest) {
					return;
				}
				tile.getChildren().setAll(image != null ? view(image) : Ui.label(text, "text-muted"));
			});
		});
		return tile;
	}

	private static ImageView view(ImageCache.Decoded image) {
		ImageView view = new ImageView(image.thumbnail());
		view.setPreserveRatio(true);
		view.setFitWidth(THUMBNAIL - 8);
		view.setFitHeight(THUMBNAIL - 8);
		return view;
	}

	private void show(ProductImportDto result) {
		current = result;
		render();
	}

	// ---------------------------------------------------------------- thao tác

	/** Chạy nền kèm vòng chờ và chữ mô tả; mọi nút khoá trong lúc chạy. */
	private <T> void busy(String text, Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
		if (busy.get()) {
			return;
		}
		busy.set(true);
		progressText.setText(text);
		Ui.show(true, progressBox);
		Tasks.call(work).onSuccess(onSuccess::accept).onError(onError::accept).onFinally(() -> {
			busy.set(false);
			Ui.show(false, progressBox);
		}).start();
	}

	private void downloadTemplate() {
		Path file = CatalogFiles.picker().saveExcel(dialog.getDialogPane(), "MauNhapSanPham.xlsx");
		if (file == null) {
			return;
		}
		busy("Đang tải file mẫu...", () -> {
			write(file, api.productImportTemplate());
			return file;
		}, saved -> info("Đã lưu file mẫu " + saved.getFileName()
				+ ". Điền sheet Sach và VanPhongPham, dán ảnh vào cột Ảnh rồi tải lên."), this::error);
	}

	/** Lần kiểm tra đang chờ nhập sẽ bị huỷ khi chọn file khác: hỏi trước. */
	private boolean confirmReplace() {
		ProductImportDto result = current;
		if (result == null || result.status() != ProductImportStatus.VALIDATED) {
			return true;
		}
		return Dialogs.confirm(dialog.getDialogPane(), "Chọn file khác",
				"Lần kiểm tra hiện tại chưa được nhập. Chọn file khác thì lần này sẽ bị huỷ.", null, "Chọn file khác");
	}

	private void chooseFile() {
		if (!confirmReplace()) {
			return;
		}
		Path file = CatalogFiles.picker().openExcel(dialog.getDialogPane());
		if (file != null) {
			upload(file);
		}
	}

	/** Kiểm tra dung lượng trên máy rồi tải file lên để server kiểm tra (lần kiểm tra cũ chưa nhập bị huỷ). */
	void upload(Path file) {
		if (busy.get()) {
			return;
		}
		String name = file.getFileName() == null ? file.toString() : file.getFileName().toString();
		long size;
		try {
			size = Files.size(file);
		} catch (IOException e) {
			fileProblem("Không đọc được file " + name);
			return;
		}
		if (!name.toLowerCase(java.util.Locale.ROOT).endsWith(".xlsx")) {
			fileProblem("File " + name + " không phải file Excel .xlsx. Hãy dùng file mẫu (bấm \"Tải file mẫu\").");
			return;
		}
		if (size > OmegaBookApi.MAX_IMPORT_FILE_BYTES) {
			fileProblem(tooLarge(name, size));
			return;
		}
		Ui.show(false, fileMessage);
		ProductImportDto previous = current;
		busy("Đang tải lên " + OmegaBookApi.megabytes(size) + " và kiểm tra (file nhiều ảnh có thể mất vài phút)...",
				() -> {
					ProductImportDto result = api.uploadProductImport(file);
					cancelQuietly(previous);
					return result;
				}, result -> {
					filterButtons.get(Filter.ALL).setSelected(true);
					bookTable.getSelectionModel().clearSelection();
					stationeryTable.getSelectionModel().clearSelection();
					tabs.getSelectionModel().select(bookTab);
					show(result);
					if (!result.rows().isEmpty()
							&& ImportPreview.rows(result, ImportPreview.BOOK_SHEET, Filter.ALL).isEmpty()) {
						tabs.getSelectionModel().select(stationeryTab);
					}
				}, this::uploadFailed);
	}

	static String tooLarge(String name, long size) {
		return "File " + name + " nặng " + OmegaBookApi.megabytes(size) + ", tối đa "
				+ OmegaBookApi.megabytes(OmegaBookApi.MAX_IMPORT_FILE_BYTES)
				+ ". Hãy chia thành nhiều file hoặc giảm dung lượng ảnh (ảnh lớn hơn 1.600 px không cần thiết).";
	}

	/** Báo lỗi file ở bước 1 (hoặc bằng hộp thoại nếu đang xem trước lần kiểm tra khác). */
	private void fileProblem(String message) {
		if (current == null) {
			fileMessage.setText(message);
			Ui.show(true, fileMessage);
		} else {
			Dialogs.warning(dialog.getDialogPane(), "Không tải lên được", message);
		}
	}

	/** Huỷ lần kiểm tra cũ chưa nhập (chạy nền, lỗi bỏ qua: lần nhập tự hết hạn sau 24 giờ). */
	private void cancelQuietly(ProductImportDto previous) {
		if (previous != null && previous.status() == ProductImportStatus.VALIDATED) {
			try {
				api.cancelProductImport(previous.importId());
			} catch (RuntimeException e) {
				// Không sao: server tự dọn lần nhập quá hạn
			}
		}
	}

	private void uploadFailed(Throwable error) {
		Throwable cause = Errors.unwrap(error);
		if (cause instanceof ApiException api && api.is(ApiErrorCode.IMPORT_FILE_INVALID)) {
			// Lỗi cả file (thiếu cột, sai mẫu...): server nối các vấn đề bằng "; "
			fileProblem("File không đúng mẫu, chưa kiểm tra được dòng nào:\n• "
					+ api.getMessage().replace("; ", "\n• "));
			return;
		}
		if (cause instanceof ApiException api && api.is(ApiErrorCode.FILE_TOO_LARGE)) {
			fileProblem(api.getMessage());
			return;
		}
		if (cause instanceof IllegalArgumentException) {
			fileProblem(cause.getMessage());
			return;
		}
		error(error);
	}

	static String confirmText(ProductImportDto result) {
		String message = "Thêm " + Formats.number(result.validRows()) + " sản phẩm mới từ file " + result.fileName()
				+ "?";
		if (result.warningRows() > 0) {
			message += "\n" + result.warningRows() + " dòng có cảnh báo (có thể trùng sản phẩm đã có) vẫn được thêm.";
		}
		if (result.errorRows() + result.skippedRows() > 0) {
			message += "\nDòng lỗi (" + result.errorRows() + ") và dòng bỏ qua (" + result.skippedRows()
					+ ") không được thêm.";
		}
		return message;
	}

	private void commit() {
		ProductImportDto result = current;
		if (busy.get() || !ImportPreview.committable(result)) {
			return;
		}
		if (!Dialogs.confirm(dialog.getDialogPane(), "Nhập sản phẩm", confirmText(result), null,
				"Nhập " + Formats.number(result.validRows()) + " sản phẩm")) {
			return;
		}
		String importId = result.importId();
		busy("Đang thêm " + Formats.number(result.validRows()) + " sản phẩm...",
				() -> api.commitProductImport(importId), this::committed, error -> commitFailed(importId, error));
	}

	private void committed(ProductImportDto result) {
		createdAny |= result.createdRows() > 0;
		filterButtons.get(Filter.ALL).setSelected(true);
		show(result);
	}

	private void commitFailed(String importId, Throwable error) {
		Throwable cause = Errors.unwrap(error);
		if (cause instanceof ApiException api && api.is(ApiErrorCode.IMPORT_ALREADY_COMMITTED)) {
			// Bấm hai lần hoặc máy khác đã ghi: xem lại kết quả thay vì báo lỗi
			reload(importId, "Đang tải kết quả...", result -> info("Lần nhập này đã được ghi rồi; đây là kết quả."));
			return;
		}
		if (cause instanceof ApiException api && api.is(ApiErrorCode.IMPORT_NOT_COMMITTABLE)) {
			Dialogs.warning(dialog.getDialogPane(), "Không nhập được", api.getMessage());
			reload(importId, "Đang tải lại...", result -> {
			});
			return;
		}
		if (cause instanceof ApiException api && api.status() == 0) {
			// Hết thời gian chờ hoặc mất kết nối: server có thể vẫn ghi xong, xem lại trạng thái trước khi bấm lại
			Dialogs.warning(dialog.getDialogPane(), "Chưa rõ kết quả", api.getMessage()
					+ "\nĐang tải lại kết quả; nếu chưa thấy, chờ một lát rồi mở lại trình nhập.");
			reload(importId, "Đang tải lại kết quả...", result -> {
			});
			return;
		}
		error(error);
	}

	private void reload(String importId, String text, Consumer<ProductImportDto> then) {
		busy(text, () -> api.productImport(importId), result -> {
			createdAny |= result.createdRows() > 0;
			show(result);
			then.accept(result);
		}, this::error);
	}

	static String errorFileName(ProductImportDto result) {
		String base = result.fileName() == null ? "nhap-san-pham" : result.fileName().replaceFirst("(?i)\\.xlsx$", "");
		return base + "-loi.xlsx";
	}

	private void downloadErrors() {
		ProductImportDto result = current;
		if (!ImportPreview.hasErrors(result)) {
			return;
		}
		Path file = CatalogFiles.picker().saveExcel(dialog.getDialogPane(), errorFileName(result));
		if (file == null) {
			return;
		}
		String importId = result.importId();
		busy("Đang tạo file lỗi...", () -> {
			write(file, api.productImportErrors(importId));
			return file;
		}, saved -> info("Đã lưu file lỗi " + saved.getFileName() + " (cột \"Lỗi\" ghi lí do từng dòng)."),
				this::error);
	}

	private void cancelImport() {
		ProductImportDto result = current;
		if (busy.get() || result == null || result.status() != ProductImportStatus.VALIDATED) {
			return;
		}
		if (!Dialogs.confirmDanger(dialog.getDialogPane(), "Huỷ lần nhập",
				"Huỷ lần kiểm tra " + result.importId() + "?",
				"Không sản phẩm nào được thêm, ảnh tạm trên máy chủ bị xoá.", "Huỷ lần nhập")) {
			return;
		}
		String importId = result.importId();
		busy("Đang huỷ...", () -> {
			api.cancelProductImport(importId);
			return api.productImport(importId);
		}, this::show, error -> {
			if (Errors.unwrap(error) instanceof ApiException api && api.is(ApiErrorCode.IMPORT_NOT_COMMITTABLE)) {
				// Đã hết hạn, đã huỷ ở nơi khác: coi như xong
				show(null);
				return;
			}
			error(error);
		});
	}

	private boolean closing;

	/** Đóng được không (đang xử lí thì không; còn dòng hợp lệ chưa nhập thì hỏi rồi huỷ ở nền). */
	private boolean mayClose() {
		if (busy.get()) {
			info("Đang xử lí, vui lòng chờ xong rồi đóng.");
			return false;
		}
		ProductImportDto result = current;
		if (result != null && result.status() == ProductImportStatus.VALIDATED && result.validRows() > 0) {
			if (!Dialogs.confirm(dialog.getDialogPane(), "Đóng",
					"Chưa nhập " + Formats.number(result.validRows()) + " dòng hợp lệ. Đóng và huỷ lần kiểm tra này?",
					null, "Đóng và huỷ")) {
				return false;
			}
			// Huỷ nền, không chờ: lỗi bỏ qua vì lần nhập tự hết hạn sau 24 giờ
			FxExecutor.io().execute(() -> cancelQuietly(result));
			current = null;
		}
		closing = true;
		return true;
	}

	/** Ghi file tạm cạnh đích rồi đổi tên, để lỗi giữa chừng không làm hỏng file cũ. */
	static void write(Path file, byte[] data) throws IOException {
		Path absolute = file.toAbsolutePath();
		Path temp = Files.createTempFile(absolute.getParent(), ".omega-import-", ".xlsx");
		try {
			Files.write(temp, data);
			Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	private void info(String message) {
		Dialogs.info(dialog.getDialogPane(), "Nhập sản phẩm", message);
	}

	private void error(Throwable error) {
		Dialogs.error(dialog.getDialogPane(), null, error);
	}
}
