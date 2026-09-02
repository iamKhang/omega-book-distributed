package com.omegabook.fx.screens.reports;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.format.Formats;
import com.omegabook.client.report.ReportFormat;
import com.omegabook.client.report.ReportText;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.report.ReportDocumentDto;
import com.omegabook.common.dto.report.ReportDocumentsDto;
import com.omegabook.common.dto.returns.ExchangeLineDto;
import com.omegabook.common.dto.returns.ReturnLineDto;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.BillLineDto;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.orders.OrderParts;
import com.omegabook.fx.screens.orders.OrderText;
import com.omegabook.fx.screens.orders.OrdersStyles;
import com.omegabook.fx.theme.Theme;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.DetailGrid;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Các hoá đơn và đơn đổi trả đã duyệt tạo nên số liệu của một khoảng ngày (bấm vào cột biểu đồ hoặc mở một dòng của
 * màn hình Doanh thu), thay {@code ReportDocumentsDialog} của bản Swing. Bên trái là danh sách (sắp xếp được), bên phải
 * là chi tiết chứng từ đang chọn (tải nền; chọn nhanh nhiều dòng thì chỉ hiện chứng từ chọn sau cùng). Xuất Excel danh
 * sách đang hiện.
 */
public final class DocumentsDialog {

	/** Id của gốc cửa sổ (cho test tìm cửa sổ). */
	public static final String ID = "report-documents";

	private final Stage stage = new Stage();
	private final Label status = Ui.label("Đang tải chứng từ...", "ob-report-status");
	private final Button excel = Ui.button("Xuất Excel", Icons.EXPORT);
	private final VBox detail = new VBox(Ui.SPACE_3);
	private final ReportTable<ReportDocumentDto> table = new ReportTable<>("report-documents-table", true,
			ReportColumn.<ReportDocumentDto>text("Loại", d -> d.returnOrder() ? "Đổi trả" : "Hoá đơn", 80),
			ReportColumn.<ReportDocumentDto>text("Mã chứng từ", ReportDocumentDto::documentId, 150),
			ReportColumn.<ReportDocumentDto>dateTime("Thời gian", ReportDocumentDto::at),
			ReportColumn.<ReportDocumentDto>text("Cửa hàng", ReportDocumentDto::storeName, 140),
			ReportColumn.<ReportDocumentDto>text("Nhân viên", ReportDocumentDto::employeeName, 160),
			ReportColumn.<ReportDocumentDto>text("Khách hàng", ReportDocumentDto::customerName, 160),
			ReportColumn.<ReportDocumentDto>text("Thanh toán",
					d -> d.paymentMethod() == null ? null : d.paymentMethod().displayName(), 120),
			ReportColumn.<ReportDocumentDto>money("Doanh số thuần (gồm VAT)", ReportDocumentDto::netSalesAmount),
			ReportColumn.<ReportDocumentDto>money("Doanh thu thuần", ReportDocumentDto::netRevenue),
			ReportColumn.<ReportDocumentDto>money("Lợi nhuận gộp", ReportDocumentDto::grossProfit)
					.whenEmpty("Chưa có giá vốn").profitOnly());
	private ReportDocumentsDto loaded;
	private int detailRequest;
	private boolean closed;
	private boolean exporting;

	private DocumentsDialog(Window owner, LocalDate from, LocalDate to) {
		table.placeholder("Không có chứng từ nào trong khoảng ngày này");
		table.onOpen(this::showDetail);
		table.node().getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> {
			if (selected != null && selected != table.total()) {
				showDetail(selected);
			}
		});
		excel.setId("documents-export");
		excel.setDisable(true);
		excel.setOnAction(e -> export());
		Button close = Ui.button("Đóng", Icons.CLOSE);
		close.setId("documents-close");
		close.setCancelButton(true);
		close.setOnAction(e -> stage.close());
		status.setId("documents-status");
		status.setWrapText(true);

		Label title = Ui.label("Chứng từ " + ReportFormat.range(from, to), "ob-page-title");
		HBox header = new HBox(Ui.SPACE_2, title, Ui.spacer(), excel, close);
		header.getStyleClass().add("ob-page-header");

		detail.setId("documents-detail");
		detail.setPadding(new Insets(Ui.SPACE_3));
		showDetailHint();
		ScrollPane detailScroll = new ScrollPane(detail);
		detailScroll.setFitToWidth(true);
		detailScroll.getStyleClass().add("ob-scroll");
		table.node().setPrefHeight(480);
		SplitPane split = new SplitPane(table.node(), detailScroll);
		split.setDividerPositions(0.58);
		VBox.setVgrow(split, Priority.ALWAYS);

		VBox root = new VBox(Ui.SPACE_3, header, status, split,
				Ui.label("Chọn một chứng từ để xem chi tiết ở bên phải", "ob-report-note"));
		root.setId(ID);
		root.getStyleClass().addAll("ob-page", "ob-report-page");
		BorderPane wrapper = new BorderPane(root);
		wrapper.getProperties().put(DocumentsDialog.class, this);
		ReportStyles.apply(wrapper);
		OrdersStyles.apply(wrapper);
		Scene scene = new Scene(wrapper, 1280, 720);
		Theme.apply(scene);
		scene.setOnKeyPressed(e -> {
			if (e.getCode() == KeyCode.ESCAPE) {
				stage.close();
			}
		});
		if (owner != null) {
			stage.initOwner(owner);
		}
		stage.initModality(Modality.WINDOW_MODAL);
		stage.setTitle("Chứng từ " + ReportFormat.range(from, to));
		stage.setScene(scene);
		stage.setOnHidden(e -> {
			closed = true;
			detailRequest++;
		});
	}

	/**
	 * Mở danh sách chứng từ của khoảng ngày (không chặn; dữ liệu tải nền).
	 *
	 * @param storeId {@code null}: mọi cửa hàng được xem
	 */
	public static DocumentsDialog open(Node from, String storeId, LocalDate start, LocalDate end) {
		DocumentsDialog view = new DocumentsDialog(from == null ? null : Ui.window(from), start, end);
		view.stage.show();
		view.load(storeId, start, end);
		return view;
	}

	public Stage stage() {
		return stage;
	}

	public ReportTable<ReportDocumentDto> table() {
		return table;
	}

	public String statusText() {
		return status.getText();
	}

	public VBox detailPane() {
		return detail;
	}

	private void load(String storeId, LocalDate from, LocalDate to) {
		Tasks.call(() -> ClientContext.api().reportDocuments(storeId, from, to)).onSuccess(result -> {
			if (closed) {
				return;
			}
			loaded = result;
			table.show(result.documents(), null, result.header().profitVisible());
			status.setText(statusLine(result));
			status.getStyleClass().remove("text-danger");
			if (result.truncated()) {
				status.getStyleClass().add("text-danger");
			}
			excel.setDisable(result.documents().isEmpty());
		}).onError(error -> {
			if (closed) {
				return;
			}
			status.setText("Không tải được chứng từ: " + Toasts.message(error));
			status.getStyleClass().add("text-danger");
			detail.getChildren().setAll(new EmptyState(Icons.ERROR, "Không tải được chứng từ", Toasts.message(error)));
		}).start();
	}

	/** Dòng trạng thái: cửa hàng · số chứng từ · doanh thu thuần (· cảnh báo bị cắt bớt). */
	static String statusLine(ReportDocumentsDto result) {
		double revenue = result.documents().stream().mapToDouble(ReportDocumentDto::netRevenue).sum();
		String text = ReportText.describeLines(result.header(), null).get(0) + "  ·  " + result.documents().size()
				+ " chứng từ  ·  Doanh thu thuần: " + ReportFormat.money(revenue);
		if (result.truncated()) {
			text += "  ·  Chỉ hiện các chứng từ mới nhất, chọn khoảng ngày ngắn hơn để xem hết";
		}
		return text;
	}

	private void export() {
		ReportDocumentsDto current = loaded;
		if (current == null || exporting) {
			return;
		}
		List<String> lines = new ArrayList<>(ReportText.describeLines(current.header(), null));
		if (current.truncated()) {
			lines.add("Danh sách chỉ gồm các chứng từ mới nhất (bị giới hạn số dòng)");
		}
		ReportExcel workbook = new ReportExcel("Chứng từ của số liệu thống kê", lines,
				List.of(new ReportExcel.SheetData("Chứng từ", List.of(table.toExcel(null)))));
		Path file = ReportFiles.picker().saveExcel(stage.getScene().getRoot(),
				"ChungTu_" + current.header().from() + "_" + current.header().to() + ".xlsx");
		if (file == null) {
			return;
		}
		String by = ReportPage.exportedBy();
		LocalDateTime now = LocalDateTime.now();
		exporting = true;
		excel.setDisable(true);
		Tasks.call(() -> {
			workbook.writeTo(file, now, by);
			return file;
		}).onSuccess(saved -> Toasts.success("Đã xuất chứng từ ra " + saved.getFileName()))
				.errorPrefix("Không thể xuất file Excel: ").onFinally(() -> {
					exporting = false;
					excel.setDisable(loaded == null || loaded.documents().isEmpty());
				}).start();
	}

	// ---------------------------------------------------------------- chi tiết

	private void showDetailHint() {
		detail.getChildren().setAll(new EmptyState(Icons.RECEIPT, "Chưa chọn chứng từ",
				"Chọn một hoá đơn hoặc đơn đổi trả trong danh sách để xem chi tiết"));
	}

	private void showDetail(ReportDocumentDto document) {
		int current = ++detailRequest;
		detail.getChildren().setAll(Ui.label("Đang tải " + (document.returnOrder() ? "đơn đổi trả " : "hoá đơn ")
				+ document.documentId() + "...", "ob-report-note"));
		if (document.returnOrder()) {
			Tasks.call(() -> ClientContext.api().returnOrder(document.documentId())).onSuccess(order -> {
				if (current == detailRequest) {
					detail.getChildren().setAll(returnDetail(order));
				}
			}).onError(error -> detailFailed(current, error)).start();
		} else {
			Tasks.call(() -> ClientContext.api().bill(document.documentId())).onSuccess(bill -> {
				if (current == detailRequest) {
					detail.getChildren().setAll(billDetail(bill));
				}
			}).onError(error -> detailFailed(current, error)).start();
		}
	}

	private void detailFailed(int current, Throwable error) {
		if (current != detailRequest) {
			return;
		}
		EmptyState failed = new EmptyState(Icons.ERROR, "Không xem được chi tiết chứng từ", Toasts.message(error));
		failed.setId("documents-detail-error");
		detail.getChildren().setAll(failed);
	}

	static List<Node> billDetail(BillDto bill) {
		List<Node> nodes = new ArrayList<>();
		nodes.add(OrderParts.hero("Hoá đơn " + bill.orderId(), Formats.dateTime(bill.orderAt()),
				OrderParts.badges(OrderParts.badge(Formats.label(bill.paymentMethod()), Tone.INFO))));
		nodes.add(OrderParts.money("documents-total", "Tổng tiền", Formats.money(bill.totalDue()), null,
				Tone.ACCENT));
		nodes.add(new DetailGrid().field("Cửa hàng", Formats.text(bill.storeName()))
				.field("Nhân viên", Formats.text(bill.employeeName()))
				.field("Khách hàng", OrderText.customer(bill.customer()))
				.field("Tạm tính", Formats.money(bill.subTotal()))
				.field("Giảm giá hoá đơn", Formats.money(bill.orderDiscount()))
				.field("Voucher", Formats.text(bill.voucherCode()))
				.field("Giảm voucher", Formats.money(bill.voucherDiscount())));
		List<List<String>> rows = new ArrayList<>();
		for (BillLineDto line : bill.lines()) {
			rows.add(List.of(line.productName() + "\n" + line.productId(), Formats.number(line.quantity()),
					Formats.money(line.unitPrice()), ReportFormat.decimal(line.vat(), 1) + "%",
					Formats.money(line.discountAmount()), Formats.money(line.lineTotal()),
					Formats.text(line.promotionName())));
		}
		nodes.add(OrderParts.section("Sản phẩm",
				OrderParts.table(List.of("Sản phẩm", "SL", "Đơn giá", "VAT", "Giảm giá", "Thành tiền", "Khuyến mãi"),
						Set.of(1, 2, 3, 4, 5), rows)));
		return nodes;
	}

	static List<Node> returnDetail(ReturnOrderDto order) {
		List<Node> nodes = new ArrayList<>();
		nodes.add(OrderParts.hero("Đơn đổi trả " + order.returnOrderId(), "Hoá đơn gốc " + order.orderId(),
				OrderParts.badges(OrderParts.badge(Formats.label(order.type()), OrderText.typeTone(order.type())),
						OrderParts.badge(Formats.label(order.status()), OrderText.statusTone(order.status())))));
		nodes.add(new DetailGrid().field("Người lập", Formats.text(order.employeeName()))
				.field("Duyệt", OrderText.decidedText(order))
				.field("Khách hàng", OrderText.customer(order.customer()))
				.field("Giá trị hàng trả", Formats.money(order.returnValue()))
				.field("Giá trị hàng giao", Formats.money(order.exchangeValue()))
				.wide("Lý do", Formats.text(order.reason())));
		List<List<String>> returned = new ArrayList<>();
		for (ReturnLineDto line : order.lines()) {
			returned.add(List.of(line.productName() + "\n" + line.productId(), Formats.number(line.quantity()),
					Formats.money(line.amount())));
		}
		nodes.add(OrderParts.section("Hàng khách trả",
				OrderParts.table(List.of("Sản phẩm", "SL trả", "Giá trị"), Set.of(1, 2), returned)));
		if (!order.exchangeItems().isEmpty()) {
			List<List<String>> exchanged = new ArrayList<>();
			for (ExchangeLineDto line : order.exchangeItems()) {
				exchanged.add(List.of(line.productName() + "\n" + line.productId(), Formats.number(line.quantity()),
						Formats.money(line.unitPrice() - line.unitDiscount()), Formats.money(line.lineTotal())));
			}
			nodes.add(OrderParts.section("Hàng giao khi đổi", OrderParts.table(
					List.of("Sản phẩm", "SL giao", "Đơn giá", "Thành tiền"), Set.of(1, 2, 3), exchanged)));
		}
		return nodes;
	}
}
