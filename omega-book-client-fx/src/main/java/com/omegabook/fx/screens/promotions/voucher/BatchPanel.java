package com.omegabook.fx.screens.promotions.voucher;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.export.VoucherExcel;
import com.omegabook.client.format.Formats;
import com.omegabook.client.print.VoucherSheetWriter;
import com.omegabook.client.print.VoucherText;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.auth.EmployeeDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.voucher.VoucherBatchDetailDto;
import com.omegabook.common.dto.voucher.VoucherBatchDto;
import com.omegabook.common.dto.voucher.VoucherCodeCounts;
import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.dto.voucher.VoucherCodesResult;
import com.omegabook.common.dto.voucher.VoucherEventDto;
import com.omegabook.common.dto.voucher.VoucherExportDto;
import com.omegabook.common.dto.voucher.VoucherWarningDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.common.enums.VoucherCodeStatus;
import com.omegabook.common.voucher.VoucherCodes;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.promotions.Opener;
import com.omegabook.fx.screens.promotions.PromoFiles;
import com.omegabook.fx.screens.promotions.PromoParts;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.DetailGrid;

import atlantafx.base.theme.Styles;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Chi tiết một đợt voucher trong ngăn kéo: tên, nhãn trạng thái, câu tóm tắt, số liệu, thanh tiến độ; các thẻ Mã (lọc,
 * chọn, sinh, nhập, huỷ, xuất Excel, in phiếu), Phát hành, Điều kiện, Lịch sử. Giữ nguyên khi đợt được cập nhật (sau
 * mỗi thao tác) để không mất thẻ đang mở, bộ lọc mã.
 */
final class BatchPanel {

	static final int CODE_PAGE_SIZE = 100;
	static final int HISTORY_PAGE_SIZE = 20;
	static final String NO_EXPORT = "Cần quyền \"" + Permission.VOUCHER_EXPORT.displayName()
			+ "\" ở mọi cửa hàng của đợt";
	static final String NO_MANAGE = "Cần quyền \"" + Permission.VOUCHER_MANAGE.displayName()
			+ "\" ở mọi cửa hàng của đợt";

	private final OmegaBookApi api;
	private final String batchId;
	private final Consumer<String> changed;
	private final BooleanProperty busy = new SimpleBooleanProperty();
	private final Opener opener = new Opener();
	private VoucherBatchDetailDto detail;

	private final VBox root = new VBox();
	private final VBox header = new VBox(Ui.SPACE_4);
	private final TabPane tabs = new TabPane();

	// Thẻ Mã
	private final ChoiceField<VoucherCodeStatus> codeStatus = ChoiceField.ofEnum("Mọi trạng thái",
			VoucherCodeStatus.values());
	private final TextField codeSearch = new TextField();
	private final ObservableList<VoucherCodeDto> codes = FXCollections.observableArrayList();
	private final TableView<VoucherCodeDto> codeTable = new TableView<>(codes);
	private final Label codePage = Ui.label("", "text-muted");
	private final Button codePrevious = Ui.iconButton(Icons.PREVIOUS, "Trang trước");
	private final Button codeNext = Ui.iconButton(Icons.NEXT, "Trang sau");
	private final Button generate = Ui.button("Sinh mã", Icons.ADD);
	private final Button importCodes = Ui.button("Nhập mã", Icons.ADD);
	private final Button cancelCodes = Ui.button("Huỷ mã", Icons.CLOSE);
	private final Button issueCodes = Ui.button("Phát hành…", Icons.SAVE);
	private final Button export = Ui.button("Xuất Excel", Icons.EXPORT);
	private final Button print = Ui.button("In phiếu", Icons.PRINT);
	private final Label codeHint = Ui.label("", "promo-note");
	private int codePageIndex;
	private int codeTotalPages;
	private int codeRequest;

	// Thẻ Phát hành
	private final IssuePane issue;

	// Thẻ Điều kiện
	private final VBox terms = new VBox(Ui.SPACE_3);

	// Thẻ Lịch sử
	private final VBox history = new VBox();
	private final Label historyPage = Ui.label("", "text-muted");
	private final Button historyPrevious = Ui.iconButton(Icons.PREVIOUS, "Trang trước");
	private final Button historyNext = Ui.iconButton(Icons.NEXT, "Trang sau");
	private int historyPageIndex;
	private int historyTotalPages;
	private int historyRequest;

	BatchPanel(OmegaBookApi api, VoucherBatchDetailDto detail, Consumer<String> changed) {
		this.api = api;
		this.batchId = detail.batch().batchId();
		this.changed = changed;
		this.issue = new IssuePane(api, this::selectedCodes, this::issued, busy);
		build();
		update(detail);
	}

	String batchId() {
		return batchId;
	}

	Node node() {
		return root;
	}

	TabPane tabs() {
		return tabs;
	}

	private void build() {
		root.getStyleClass().add("promo-detail");
		root.setId("voucher-detail");
		tabs.setId("voucher-tabs");
		tabs.getStyleClass().add("promo-tabs");
		tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
		Tab codeTab = new Tab("Mã", codesTab());
		codeTab.setId("tab-codes");
		Tab issueTab = new Tab("Phát hành", body(issue.node()));
		issueTab.setId("tab-issue");
		Tab termsTab = new Tab("Điều kiện", body(terms));
		termsTab.setId("tab-terms");
		Tab historyTab = new Tab("Lịch sử", historyTab());
		historyTab.setId("tab-history");
		tabs.getTabs().setAll(List.of(codeTab, issueTab, termsTab, historyTab));
		root.getChildren().setAll(header, tabs);
		VBox.setVgrow(tabs, Priority.ALWAYS);
	}

	private static VBox body(Node... nodes) {
		VBox box = new VBox(nodes);
		box.getStyleClass().add("promo-tab-body");
		return box;
	}

	private Node codesTab() {
		codeStatus.setId("codes-status");
		codeSearch.setId("codes-search");
		codeSearch.setPromptText("Một phần của mã rồi Enter");
		codeSearch.setPrefColumnCount(14);
		codeTable.setId("codes-table");
		codePage.setId("codes-page");
		codePrevious.setId("codes-previous");
		codeNext.setId("codes-next");
		generate.setId("codes-generate");
		importCodes.setId("codes-import");
		cancelCodes.setId("codes-cancel");
		issueCodes.setId("codes-issue");
		issueCodes.setTooltip(new Tooltip("Phát hành các mã đang chọn hoặc một khoảng mã (thẻ Phát hành)"));
		export.setId("codes-export");
		print.setId("codes-print");
		codeHint.setId("codes-hint");
		codeHint.setWrapText(true);
		generate.setTooltip(new Tooltip("Sinh mã ngẫu nhiên (tối đa 10.000 mã mỗi lần)"));
		importCodes.setTooltip(new Tooltip("Tải file Excel mẫu hoặc nhập danh sách mã của đối tác"));
		print.setTooltip(new Tooltip("In phiếu A4 có mã vạch: các mã đang chọn, hoặc mọi mã chưa dùng của đợt"));

		codeTable.getStyleClass().addAll("ob-table", Styles.STRIPED, Styles.BORDERED);
		codeTable.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
		codeTable.getColumns().setAll(List.of(Columns.text("Mã", VoucherCodeDto::code, 170),
				Columns.badge("Trạng thái", VoucherCodeDto::status, VoucherPreview::tone, 120),
				Columns.label("Nguồn", VoucherCodeDto::source, 80),
				Columns.text("Hạn dùng", VoucherText::codeValidity, 170),
				Columns.text("Khách hàng", c -> c.customerId() == null ? ""
						: c.customerId() + " - " + Formats.text(c.customerName()), 170),
				Columns.dateTime("Phát hành lúc", VoucherCodeDto::issuedAt),
				Columns.text("Người phát hành", VoucherCodeDto::issuedByName, 140),
				Columns.text("Ghi chú", VoucherCodeDto::issueNote, 140),
				Columns.dateTime("Dùng lúc", VoucherCodeDto::usedAt),
				Columns.text("Hoá đơn", VoucherCodeDto::usedOrderId, 120),
				Columns.text("Cửa hàng dùng", VoucherCodeDto::usedStoreName, 130),
				Columns.dateTime("Huỷ lúc", VoucherCodeDto::cancelledAt),
				Columns.text("Lí do huỷ", VoucherCodeDto::cancelReason, 160)));
		codeTable.setPlaceholder(Ui.label("Chưa có mã nào", "text-muted"));
		codeTable.setPrefHeight(380);
		codeTable.getSelectionModel().getSelectedItems()
				.addListener((ListChangeListener<VoucherCodeDto>) c -> issue.selectionChanged());

		codeStatus.valueProperty().addListener((obs, old, now) -> loadCodes(0));
		codeSearch.setOnAction(e -> loadCodes(0));
		codePrevious.setOnAction(e -> loadCodes(codePageIndex - 1));
		codeNext.setOnAction(e -> loadCodes(codePageIndex + 1));
		generate.setOnAction(e -> generate());
		importCodes.setOnAction(e -> importCodes());
		cancelCodes.setOnAction(e -> cancelCodes());
		issueCodes.setOnAction(e -> {
			issue.prefill();
			tabs.getSelectionModel().select(1);
		});
		export.setOnAction(e -> exportExcel());
		print.setOnAction(e -> print());

		HBox filter = new HBox(Ui.SPACE_2, codeStatus, codeSearch, Ui.spacer(), codePage, codePrevious, codeNext);
		filter.getStyleClass().add("promo-toolbar");
		HBox actions = new HBox(Ui.SPACE_2, generate, importCodes, issueCodes, cancelCodes, Ui.spacer(), export, print);
		actions.getStyleClass().add("promo-toolbar");
		VBox.setVgrow(codeTable, Priority.ALWAYS);
		return body(actions, codeHint, filter, codeTable);
	}

	private Node historyTab() {
		history.setId("voucher-history");
		historyPage.setId("history-page");
		historyPrevious.setId("history-previous");
		historyNext.setId("history-next");
		historyPrevious.setOnAction(e -> loadHistory(historyPageIndex - 1));
		historyNext.setOnAction(e -> loadHistory(historyPageIndex + 1));
		HBox pager = new HBox(Ui.SPACE_2, Ui.label("Thao tác trên đợt; lịch sử từng mã xem bằng \"Tra mã\"",
				"promo-note"), Ui.spacer(), historyPage, historyPrevious, historyNext);
		pager.getStyleClass().add("promo-toolbar");
		return body(pager, history);
	}

	// ---------------------------------------------------------------- hiển thị

	/** Đợt vừa được server trả về: vẽ lại phần đầu, điều kiện, nút; tải lại mã và lịch sử (giữ bộ lọc, thẻ). */
	void update(VoucherBatchDetailDto value) {
		this.detail = value;
		renderHeader();
		renderTerms();
		issue.update(value);
		updateButtons();
		loadCodes(codePageIndex);
		loadHistory(historyPageIndex);
	}

	private void renderHeader() {
		VoucherBatchDto b = detail.batch();
		StatusBadge status = new StatusBadge(Formats.label(detail.status()), VoucherPreview.tone(detail.status()));
		status.setId("voucher-status");
		List<Node> badges = new java.util.ArrayList<>(List.of(status));
		if (b.customerBound()) {
			badges.add(new StatusBadge("Mã gắn tên khách", Tone.ACCENT));
		}
		String prefix = b.prefix() == null || b.prefix().isEmpty() ? "không tiền tố" : "tiền tố " + b.prefix();
		VBox hero = PromoParts.hero(b.name(), b.batchId() + " · " + prefix + " · tạo "
				+ Formats.dateTime(detail.createdAt()) + " bởi " + Formats.text(detail.createdByName()),
				badges.toArray(Node[]::new));

		List<String> storeNames = detail.stores().stream().map(StoreDto::name).toList();
		Label headline = Ui.label(VoucherPreview.headline(b, detail.allStores(), storeNames), "promo-preview-text");
		headline.setId("voucher-summary");
		headline.setWrapText(true);
		VBox summary = new VBox(Ui.SPACE_1, Ui.label("ĐỢT NÀY", "promo-preview-label"), headline);
		for (String line : VoucherPreview.details(b)) {
			Label label = Ui.label("• " + line, "promo-preview-sub");
			label.setWrapText(true);
			summary.getChildren().add(label);
		}
		summary.getStyleClass().add("promo-preview");

		VoucherCodeCounts c = detail.counts() == null ? VoucherCodeCounts.EMPTY : detail.counts();
		HBox stats = PromoParts.stats(
				PromoParts.stat("voucher-discount", VoucherText.discount(b), "Mức giảm", Tone.ACCENT),
				PromoParts.stat("voucher-total", Formats.number(c.total()), "Tổng số mã", null),
				PromoParts.stat("voucher-unissued", Formats.number(c.unissued()), "Chưa phát hành", null),
				PromoParts.stat("voucher-issued", Formats.number(c.issued()), "Đã phát hành", Tone.INFO),
				PromoParts.stat("voucher-used", Formats.number(c.used()), "Đã dùng", Tone.SUCCESS));
		VBox progress = new VBox(Ui.SPACE_2, VoucherProgress.bar(c, true), VoucherProgress.legend(c));
		header.getChildren().setAll(hero, summary, stats, progress);
		if (detail.stoppedAt() != null) {
			header.getChildren().add(PromoParts.callout(Icons.CLOSE, "Đã dừng lúc "
					+ Formats.dateTime(detail.stoppedAt()) + " bởi " + Formats.text(detail.stoppedByName())
					+ (detail.stopReason() == null ? "" : ". Lí do: " + detail.stopReason()), Tone.DANGER));
		}
	}

	private void renderTerms() {
		VoucherBatchDto b = detail.batch();
		terms.getChildren().clear();
		VBox list = new VBox(Ui.SPACE_1);
		list.setId("voucher-terms");
		for (String line : detail.terms()) {
			Label label = new Label("• " + line);
			label.setWrapText(true);
			list.getChildren().add(label);
		}
		terms.getChildren().add(PromoParts.section("Điều kiện in trên phiếu", list));
		if (!detail.warnings().isEmpty()) {
			VBox warnings = new VBox(Ui.SPACE_2);
			warnings.setId("voucher-warnings");
			for (VoucherWarningDto warning : detail.warnings()) {
				warnings.getChildren().add(PromoParts.callout(Icons.WARNING, warning.message(), Tone.WARNING));
			}
			terms.getChildren().add(PromoParts.section("Cảnh báo (không chặn)", warnings));
		}
		DetailGrid grid = new DetailGrid().field("Đơn tối thiểu", Formats.money(b.minSubtotal()))
				.field("Đối tượng", VoucherText.audience(b)).field("Hạn dùng", VoucherText.validity(b))
				.field("Áp dụng tại", detail.allStores() ? "Toàn chuỗi"
						: String.join(", ", detail.stores().stream().map(StoreDto::name).toList()))
				.field("Khuyến mãi hoá đơn", b.combineWithOrderPromotion() ? "Dùng cùng (voucher tính sau)"
						: "Không dùng cùng (voucher thay khuyến mãi hoá đơn)")
				.field("Hàng đang giảm giá", b.excludeDiscountedItems() ? "Không được giảm thêm" : "Vẫn được giảm")
				.field("Tiền tố", b.prefix() == null || b.prefix().isEmpty() ? "(không có)" : b.prefix())
				.field("Số mã", VoucherPreview.counts(detail.counts())).wide("Mô tả", detail.description());
		terms.getChildren().add(PromoParts.section("Thông tin", grid));
		Tab tab = tabs.getTabs().get(2);
		tab.setText(detail.warnings().isEmpty() ? "Điều kiện" : "Điều kiện (" + detail.warnings().size() + ")");
	}

	private void updateButtons() {
		boolean manage = detail.manageable();
		boolean exportable = detail.exportable();
		VoucherBatchStatus s = detail.status();
		boolean addCodes = manage && (s == VoucherBatchStatus.DRAFT || s == VoucherBatchStatus.ACTIVE);
		generate.disableProperty().unbind();
		importCodes.disableProperty().unbind();
		cancelCodes.disableProperty().unbind();
		issueCodes.disableProperty().unbind();
		export.disableProperty().unbind();
		print.disableProperty().unbind();
		generate.disableProperty().bind(busy.or(new SimpleBooleanProperty(!addCodes)));
		importCodes.disableProperty().bind(busy.or(new SimpleBooleanProperty(!addCodes)));
		cancelCodes.disableProperty().bind(busy.or(new SimpleBooleanProperty(!manage)));
		issueCodes.disableProperty().bind(busy.or(new SimpleBooleanProperty(!manage || s != VoucherBatchStatus.ACTIVE)));
		export.disableProperty().bind(busy.or(new SimpleBooleanProperty(!exportable)));
		print.disableProperty().bind(busy.or(new SimpleBooleanProperty(!exportable)));
		Ui.show(!manage || !exportable, codeHint);
		codeHint.setText(!manage && !exportable ? NO_MANAGE + "; xuất, in mã: " + NO_EXPORT.toLowerCase()
				: !manage ? "Sinh, nhập, huỷ mã: " + NO_MANAGE.toLowerCase()
						: "Xuất Excel, in phiếu: " + NO_EXPORT.toLowerCase());
	}

	// ---------------------------------------------------------------- tải mã, lịch sử

	void loadCodes(int page) {
		int request = ++codeRequest;
		VoucherCodeStatus status = codeStatus.selectedValue();
		String text = CodeDialogs.text(codeSearch);
		String q = text.isEmpty() ? null : VoucherCodes.normalize(text);
		int target = Math.max(0, page);
		Tasks.call(() -> api.voucherCodes(batchId, status, q, target, CODE_PAGE_SIZE)).onSuccess(result -> {
			if (request != codeRequest) {
				return;
			}
			if (result.content().isEmpty() && result.page() > 0 && result.totalPages() > 0) {
				loadCodes(result.totalPages() - 1);
				return;
			}
			codes.setAll(result.content());
			codePageIndex = result.page();
			codeTotalPages = result.totalPages();
			codePage.setText(codeTotalPages == 0 ? "0 mã"
					: "Trang " + (codePageIndex + 1) + "/" + codeTotalPages + " · "
							+ Formats.number(result.totalElements()) + " mã");
			codePrevious.setDisable(codePageIndex <= 0);
			codeNext.setDisable(codePageIndex + 1 >= codeTotalPages);
			issue.selectionChanged();
		}).onError(error -> {
			if (request == codeRequest) {
				Toasts.error("Không tải được danh sách mã: ", error);
			}
		}).start();
	}

	void loadHistory(int page) {
		int request = ++historyRequest;
		int target = Math.max(0, page);
		Tasks.call(() -> api.voucherBatchEvents(batchId, target, HISTORY_PAGE_SIZE)).onSuccess(result -> {
			if (request != historyRequest) {
				return;
			}
			historyPageIndex = result.page();
			historyTotalPages = result.totalPages();
			List<PromoParts.Event> events = result.content().stream().map(BatchPanel::event).toList();
			history.getChildren().setAll(PromoParts.timeline("voucher-events", events, "Chưa có thao tác nào"));
			historyPage.setText(historyTotalPages == 0 ? "" : "Trang " + (historyPageIndex + 1) + "/"
					+ historyTotalPages);
			historyPrevious.setDisable(historyPageIndex <= 0);
			historyNext.setDisable(historyPageIndex + 1 >= historyTotalPages);
		}).onError(error -> {
			if (request == historyRequest) {
				Toasts.error("Không tải được lịch sử đợt: ", error);
			}
		}).start();
	}

	static PromoParts.Event event(VoucherEventDto e) {
		StringBuilder meta = new StringBuilder(Formats.dateTime(e.at()));
		if (e.employeeName() != null || e.employeeId() != null) {
			meta.append(" · ").append(Formats.text(e.employeeName() == null ? e.employeeId() : e.employeeName()));
		}
		if (e.storeId() != null) {
			meta.append(" · ").append(e.storeId());
		}
		if (e.orderId() != null) {
			meta.append(" · hoá đơn ").append(e.orderId());
		}
		return new PromoParts.Event(Formats.label(e.action()), meta.toString(), e.detail(),
				VoucherPreview.tone(e.action()));
	}

	List<VoucherCodeDto> selectedCodes() {
		return List.copyOf(codeTable.getSelectionModel().getSelectedItems());
	}

	// ---------------------------------------------------------------- thao tác trên mã

	private void done(String message) {
		Toasts.success(message);
		codeTable.getSelectionModel().clearSelection();
		changed.accept(batchId);
	}

	private void issued(VoucherCodesResult result) {
		Toasts.success(CodeDialogs.issued(result));
		codeTable.getSelectionModel().clearSelection();
		changed.accept(batchId);
	}

	private void generate() {
		opener.run(() -> CodeDialogs.generate(root, api, detail)
				.ifPresent(result -> done("Đã sinh " + Formats.number(result.affected()) + " mã cho đợt " + batchId)));
	}

	private void importCodes() {
		opener.run(() -> CodeDialogs.importCodes(root, api, detail)
				.ifPresent(result -> done("Đã nhập " + Formats.number(result.affected()) + " mã vào đợt " + batchId)));
	}

	private void cancelCodes() {
		List<VoucherCodeDto> selected = selectedCodes();
		opener.run(() -> CodeDialogs.cancel(root, api, detail, selected)
				.ifPresent(result -> done(CodeDialogs.cancelled(result))));
	}

	private void exportExcel() {
		if (busy.get()) {
			return;
		}
		Path file = PromoFiles.picker().saveExcel(root, VoucherExcel.fileName(batchId));
		if (file == null) {
			return;
		}
		String printedBy = printedBy();
		busy.set(true);
		Tasks.call(() -> {
			VoucherExportDto data = api.exportVoucherCodes(batchId);
			VoucherExcel.table(data).writeTo(file, LocalDateTime.now(), printedBy);
			return data.codes().size();
		}).onSuccess(count -> {
			Toasts.success("Đã xuất " + Formats.number(count) + " mã ra " + file.getFileName());
			loadHistory(0);
		}).errorPrefix("Không xuất được danh sách mã: ").onFinally(() -> busy.set(false)).start();
	}

	private void print() {
		if (busy.get()) {
			return;
		}
		Set<Long> selectedIds = selectedCodes().stream().map(VoucherCodeDto::codeId).collect(Collectors.toSet());
		busy.set(true);
		Tasks.call(() -> api.exportVoucherCodes(batchId)).onSuccess(data -> Platform.runLater(() -> {
			try {
				confirmPrint(data, selectedIds);
			} catch (RuntimeException e) {
				busy.set(false);
				throw e;
			}
		})).onError(error -> {
			busy.set(false);
			Toasts.error("Không tải được danh sách mã: ", error);
		}).start();
	}

	private void confirmPrint(VoucherExportDto data, Set<Long> selectedIds) {
		List<VoucherCodeDto> printable = printable(data.codes(), selectedIds);
		if (printable.isEmpty()) {
			busy.set(false);
			Toasts.info(selectedIds.isEmpty() ? "Đợt không có mã chưa dùng để in"
					: "Các mã đang chọn đã dùng, hết hạn hoặc đã huỷ");
			return;
		}
		String scope = selectedIds.isEmpty() ? "mọi mã chưa dùng của đợt" : "các mã đang chọn";
		if (!Dialogs.confirm(root, "In phiếu voucher", "In " + Formats.number(printable.size()) + " phiếu (" + scope
				+ "), " + VoucherSheetWriter.pages(printable.size()) + " trang A4?", null, "In phiếu")) {
			busy.set(false);
			return;
		}
		Path chosen = PromoFiles.picker().savePdf(root, "PhieuVoucher_" + batchId + ".pdf");
		if (chosen == null) {
			busy.set(false);
			return;
		}
		Path file = VoucherSheetWriter.withExtension(chosen);
		Tasks.call(() -> {
			VoucherSheetWriter.write(file, data.batch(), printable);
			return PromoFiles.picker().open(file);
		}).onSuccess(opened -> {
			Toasts.success("Đã tạo file phiếu " + file.getFileName()
					+ (Boolean.TRUE.equals(opened) ? "" : " (mở file để in)"));
			loadHistory(0);
		}).errorPrefix("Không tạo được file phiếu: ").onFinally(() -> busy.set(false)).start();
	}

	/** Mã để in: các mã chọn (nếu có), chỉ mã chưa phát hành hoặc đã phát hành còn dùng được. */
	static List<VoucherCodeDto> printable(List<VoucherCodeDto> all, Set<Long> selectedIds) {
		return all.stream().filter(code -> selectedIds.isEmpty() || selectedIds.contains(code.codeId()))
				.filter(code -> code.status() == VoucherCodeStatus.NEW || code.status() == VoucherCodeStatus.ISSUED)
				.toList();
	}

	static String printedBy() {
		EmployeeDto employee = ClientContext.employee();
		return employee == null ? null : employee.employeeId() + " - " + employee.name();
	}
}
