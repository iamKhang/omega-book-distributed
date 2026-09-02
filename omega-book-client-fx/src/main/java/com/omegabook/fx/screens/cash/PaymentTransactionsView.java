package com.omegabook.fx.screens.cash;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.payment.GatewayRefundDto;
import com.omegabook.common.dto.payment.PaymentEventDto;
import com.omegabook.common.dto.payment.PaymentTransactionDetailDto;
import com.omegabook.common.dto.payment.PaymentTransactionDto;
import com.omegabook.common.enums.PaymentAttemptStatus;
import com.omegabook.common.enums.PaymentProvider;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.staff.Staff;
import com.omegabook.fx.screens.staff.StaffParts;
import com.omegabook.fx.screens.staff.StaffStyles;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Action;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.DateRangeFilter;
import com.omegabook.fx.view.Filter;
import com.omegabook.fx.view.FilterChip;
import com.omegabook.fx.view.Form;
import com.omegabook.fx.view.FormDialog;
import com.omegabook.fx.view.ListDetailView;
import com.omegabook.fx.view.ListQuery;

import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;

/**
 * Đối soát thanh toán qua cổng (PayOS, MoMo), cần quyền "Đối soát thanh toán qua cổng": mọi lần tạo mã, lọc theo
 * cổng, trạng thái, ngày, chỉ giao dịch có vấn đề. Dòng có vấn đề chưa xử lí (tiền tới muộn, sai số tiền, đã nhận tiền
 * mà chưa có hoá đơn, xác nhận tay, hoàn tiền lỗi) được tô màu. Chi tiết có nhật kí gọi cổng / cổng gọi về (không có
 * khoá bí mật), lệnh hoàn tiền; hỏi lại cổng, hoàn qua MoMo, đánh dấu đã xử lí kèm ghi chú.
 */
public final class PaymentTransactionsView extends ListDetailView<PaymentTransactionDto, PaymentTransactionDetailDto> {

	private static final PseudoClass ATTENTION = PseudoClass.getPseudoClass("attention");

	private final FilterChip<String> store = new FilterChip<>("Cửa hàng", List.of(Choice.all("Tất cả cửa hàng")));
	private final FilterChip<PaymentProvider> provider = FilterChip.ofEnum("Cổng", PaymentProvider.values());
	private final FilterChip<PaymentAttemptStatus> status = FilterChip.ofEnum("Trạng thái",
			PaymentAttemptStatus.values());
	private final FilterChip<Boolean> issues = new FilterChip<>("Vấn đề",
			List.of(new Choice<>("Tất cả giao dịch", null), new Choice<>("Cần xử lí", Boolean.TRUE)));
	private final DateRangeFilter dates = new DateRangeFilter("Ngày tạo");

	public PaymentTransactionsView() {
		StaffStyles.apply(this);
		setId("payment-transactions-view");
		build();
		var base = table().getRowFactory();
		table().setRowFactory(view -> {
			TableRow<PaymentTransactionDto> row = base.call(view);
			row.itemProperty().addListener((obs, old, item) -> row.pseudoClassStateChanged(ATTENTION,
					item != null && item.needsAttention()));
			return row;
		});
		Tasks.call(() -> api().stores())
				.onSuccess(result -> store.setChoices(
						Staff.storeChoices(result, "Tất cả cửa hàng", Permission.PAYMENT_RECONCILE)))
				.errorPrefix("Không tải được danh sách cửa hàng: ").start();
	}

	@Override
	protected String title() {
		return "Đối soát thanh toán";
	}

	@Override
	protected String subtitle() {
		return "Chuyển khoản PayOS, ví MoMo: giao dịch lệch, tiền tới muộn, xác nhận tay, hoàn tiền";
	}

	@Override
	protected boolean textSearch() {
		return false;
	}

	@Override
	protected List<Filter> filters() {
		List<Filter> list = new ArrayList<>();
		if (Staff.canChoose(Permission.PAYMENT_RECONCILE)) {
			list.add(store);
		}
		list.add(provider);
		list.add(status);
		list.add(issues);
		list.add(dates);
		return list;
	}

	@Override
	protected List<TableColumn<PaymentTransactionDto, ?>> columns() {
		return List.of(Columns.text("Mã", PaymentTransactionDto::attemptId, 130),
				Columns.dateTime("Tạo lúc", PaymentTransactionDto::createdAt),
				Columns.text("Cổng", t -> t.provider().displayName() + (t.sandbox() ? " (thử)" : ""), 90),
				Columns.badge("Trạng thái", PaymentTransactionDto::status, PaymentTransactionsView::statusTone, 120),
				Columns.money("Số tiền", PaymentTransactionDto::amount, 110),
				Columns.formatted("Đã nhận", PaymentTransactionDto::paidAmount, v -> v == null ? "" : Formats.money(v),
						110),
				Columns.text("Hoá đơn", t -> StaffParts.text(t.orderId()), 130),
				Columns.text("Quầy", t -> StaffParts.text(t.registerId()), 100),
				Columns.text("Thu ngân", t -> StaffParts.text(t.employeeName()), 140),
				Columns.badge("Vấn đề", t -> t.issue() == null ? null : issueText(t), t -> Tone.WARNING, 230),
				Columns.text("Mã giao dịch cổng", t -> StaffParts.text(t.providerTransactionId()), 140));
	}

	static Tone statusTone(PaymentAttemptStatus value) {
		return switch (value) {
		case PAID -> Tone.SUCCESS;
		case PENDING -> Tone.INFO;
		case FAILED -> Tone.DANGER;
		case CANCELLED, EXPIRED -> Tone.NEUTRAL;
		};
	}

	static String issueText(PaymentTransactionDto t) {
		return t.issue().displayName() + (t.resolvedAt() != null ? " (đã xử lí)" : "");
	}

	@Override
	protected PageResponse<PaymentTransactionDto> search(ListQuery query, int page, int size) {
		DateRangeFilter.Range range = query.range(dates);
		return api().paymentTransactions(query.value(store), query.value(provider), query.value(status),
				Boolean.TRUE.equals(query.value(issues)), range.from(), range.to(), page, size);
	}

	@Override
	protected String idOf(PaymentTransactionDto item) {
		return item.attemptId();
	}

	@Override
	protected PaymentTransactionDetailDto load(PaymentTransactionDto item) {
		return api().paymentTransaction(item.attemptId());
	}

	@Override
	protected String detailId(PaymentTransactionDetailDto value) {
		return value.transaction().attemptId();
	}

	@Override
	protected String detailTitle(PaymentTransactionDetailDto value) {
		return "Giao dịch " + value.transaction().attemptId();
	}

	@Override
	protected double drawerWidth() {
		return 860;
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.PAYMENT_TRANSACTIONS), "Chưa có giao dịch nào",
				"Giao dịch xuất hiện khi thu ngân tạo mã QR PayOS hoặc MoMo ở màn hình bán hàng.");
	}

	// ---------------------------------------------------------------- chi tiết

	/** Việc cần làm với vấn đề của giao dịch. */
	static String advice(PaymentTransactionDto t) {
		if (t.issue() == null) {
			return null;
		}
		return switch (t.issue()) {
		case LATE_PAYMENT, ALREADY_COMPLETED -> "Khách đã trả tiền nhưng đơn không được tạo từ giao dịch này. Hoàn lại "
				+ "cho khách (MoMo: \"Hoàn qua MoMo\"; PayOS: chuyển khoản tay) hoặc bán lại đơn tương ứng, rồi đánh "
				+ "dấu đã xử lí.";
		case AMOUNT_MISMATCH -> "Số tiền khách trả khác số tiền của đơn: không tạo hoá đơn. Liên hệ khách, hoàn phần "
				+ "chênh lệch hoặc thu thêm, rồi đánh dấu đã xử lí.";
		case ORDER_NOT_CREATED -> "Đã nhận tiền nhưng chưa tạo được hoá đơn (hết hàng, ca đã kết...). Bấm \"Hỏi lại "
				+ "cổng\" để thử tạo lại; không được thì hoàn tiền cho khách rồi đánh dấu đã xử lí.";
		case MANUAL_CONFIRMED -> "Hoá đơn đã tạo theo xác nhận tay. Kiểm tra sao kê / ứng dụng của cửa hàng: tiền đã "
				+ "về thì đánh dấu đã xử lí (server cũng tự xoá khi cổng xác nhận).";
		case REFUND_FAILED -> "Lệnh hoàn qua cổng bị từ chối. Gửi lại ở màn hình Hoàn tiền, hoặc chuyển khoản tay.";
		};
	}

	@Override
	protected Node detail(PaymentTransactionDetailDto value) {
		PaymentTransactionDto t = value.transaction();
		StatusBadge badge = new StatusBadge(t.status().displayName(), statusTone(t.status()));
		VBox box = new VBox(StaffParts.hero(null, "Giao dịch " + t.attemptId(), badge,
				t.provider().displayName() + (t.sandbox() ? " (môi trường thử)" : "") + " · "
						+ StaffParts.text(t.storeName()) + " · " + StaffParts.text(t.registerId())));
		box.getChildren().add(StaffParts.totalBar(
				StaffParts.total("payment-amount", "Số tiền của đơn", Formats.money(t.amount()), Tone.NEUTRAL),
				StaffParts.total("payment-paid", "Cổng đã nhận",
						t.paidAmount() == null ? "—" : Formats.money(t.paidAmount()),
						t.paidAmount() != null && Math.abs(t.paidAmount() - t.amount()) > 0.5 ? Tone.WARNING
								: Tone.ACCENT),
				StaffParts.total("payment-refunded", "Đã hoàn", Formats.money(t.refundedAmount()), Tone.NEUTRAL)));
		if (t.issue() != null) {
			var callout = StaffParts.callout(Icons.WARNING,
					issueText(t) + (t.issueDetail() == null ? "" : ": " + t.issueDetail())
							+ (t.resolvedAt() == null ? "\n" + advice(t) : ""),
					t.resolvedAt() == null ? Tone.WARNING : Tone.NEUTRAL);
			callout.setId("payment-issue");
			box.getChildren().add(callout);
		}
		var grid = grid().field("Tạo lúc", Formats.dateTime(t.createdAt()) + " bởi " + StaffParts.text(t.employeeName()))
				.field("Hết hạn lúc", Formats.dateTime(t.expiresAt()))
				.field("Mã đơn ở cổng", StaffParts.text(t.providerOrderId()))
				.field("Mã giao dịch cổng", StaffParts.text(t.providerTransactionId()))
				.field("Trả lúc", t.paidAt() == null ? "" : Formats.dateTime(t.paidAt()))
				.field("Người trả", StaffParts.text(t.payer()))
				.field("Hoá đơn", StaffParts.text(t.orderId())).field("Đơn tạm", StaffParts.text(t.draftId()));
		if (t.manualConfirmedByName() != null) {
			grid.wide("Xác nhận tay", t.manualConfirmedByName() + ": " + StaffParts.text(t.manualNote()));
		}
		if (t.resolvedAt() != null) {
			grid.wide("Đã xử lí", StaffParts.text(t.resolvedByName()) + " lúc " + Formats.dateTime(t.resolvedAt())
					+ ": " + StaffParts.text(t.resolutionNote()));
		}
		box.getChildren().add(StaffParts.section("Thông tin", grid));
		if (!value.refunds().isEmpty()) {
			List<TableColumn<GatewayRefundDto, ?>> columns = List.of(
					Columns.text("Mã", r -> String.valueOf(r.refundId()), 60),
					Columns.dateTime("Lúc", GatewayRefundDto::createdAt),
					Columns.money("Số tiền", GatewayRefundDto::amount, 100),
					Columns.text("Trạng thái", r -> r.status().displayName(), 140),
					Columns.text("Đơn đổi trả", r -> StaffParts.text(r.returnOrderId()), 130),
					Columns.text("Ghi chú", r -> StaffParts.text(r.message()), 220));
			box.getChildren().add(StaffParts.section("Hoàn tiền",
					StaffParts.table("payment-refunds", value.refunds(), columns, 5)));
		}
		List<TableColumn<PaymentEventDto, ?>> columns = List.of(Columns.dateTime("Lúc", PaymentEventDto::at),
				Columns.text("Việc", PaymentEventDto::kind, 110), Columns.text("Kết quả", PaymentEventDto::outcome, 130),
				Columns.text("Mã cổng", e -> StaffParts.text(e.resultCode()), 80),
				Columns.text("Nhân viên", e -> StaffParts.text(e.employeeName()), 120),
				Columns.text("Nội dung", e -> StaffParts.text(e.message()), 260));
		box.getChildren().add(StaffParts.section("Nhật kí cổng thanh toán",
				StaffParts.table("payment-events", value.events(), columns, 10)));
		box.getStyleClass().add("ob-doc");
		return StaffStyles.apply(box);
	}

	// ---------------------------------------------------------------- thao tác

	private static boolean canRefund(PaymentTransactionDetailDto value) {
		PaymentTransactionDto t = value.transaction();
		return t.provider() == PaymentProvider.MOMO && t.status() == PaymentAttemptStatus.PAID && t.orderId() == null
				&& t.paidAmount() != null && t.paidAmount() - t.refundedAmount() > 0.5;
	}

	@Override
	protected List<Action<PaymentTransactionDetailDto>> actions() {
		return List.of(
				Action.<PaymentTransactionDetailDto>onItem("Hỏi lại cổng", Icons.REFRESH, this::recheck)
						.requires(Permission.PAYMENT_RECONCILE),
				Action.<PaymentTransactionDetailDto>onItem("Hoàn qua MoMo", org.kordamp.ikonli.material2.Material2OutlinedMZ.UNDO, this::refund)
						.requires(Permission.PAYMENT_RECONCILE).visibleWhen(PaymentTransactionsView::canRefund),
				Action.<PaymentTransactionDetailDto>onItem("Đánh dấu đã xử lí", Icons.SUCCESS, this::resolve)
						.requires(Permission.PAYMENT_RECONCILE)
						.enabledWhen(v -> v.transaction().needsAttention(), "Giao dịch không có vấn đề cần xử lí")
						.primary());
	}

	private void recheck(PaymentTransactionDetailDto value) {
		String id = value.transaction().attemptId();
		Tasks.call(() -> api().recheckPayment(id)).onSuccess(fresh -> {
			Toasts.info("Đã hỏi lại cổng: " + fresh.transaction().status().displayName()
					+ (fresh.transaction().orderId() == null ? "" : ", hoá đơn " + fresh.transaction().orderId()));
			display(fresh);
			reload(id);
		}).errorPrefix("Không hỏi lại được cổng: ").start();
	}

	private void resolve(PaymentTransactionDetailDto value) {
		note(value, "Đánh dấu đã xử lí", "Cách đã xử lí (bắt buộc)", "Đánh dấu đã xử lí",
				"Ví dụ: đã chuyển khoản trả khách 30.000 ₫, mã FT123", text -> api().resolvePayment(
						value.transaction().attemptId(), text),
				"Đã đánh dấu đã xử lí giao dịch ");
	}

	private void refund(PaymentTransactionDetailDto value) {
		PaymentTransactionDto t = value.transaction();
		note(value, "Hoàn " + Formats.money(t.paidAmount() - t.refundedAmount()) + " qua MoMo",
				"Lí do hoàn tiền", "Hoàn qua MoMo", "Ví dụ: khách trả sau khi mã đã huỷ",
				text -> api().refundPaymentViaGateway(t.attemptId(), text), "Đã gửi lệnh hoàn cho giao dịch ");
	}

	private interface Submit {
		PaymentTransactionDetailDto send(String note) throws Exception;
	}

	private void note(PaymentTransactionDetailDto value, String title, String label, String ok, String prompt,
			Submit submit, String success) {
		TextArea note = new TextArea();
		note.setId("payment-note");
		note.setPrefRowCount(3);
		note.setWrapText(true);
		note.setPromptText(prompt);
		Form form = new Form(1);
		form.add(label, note).required();
		PaymentTransactionDto t = value.transaction();
		VBox content = new VBox(Ui.SPACE_3, StaffParts.callout(Icons.INFO, t.attemptId() + " · "
				+ t.provider().displayName() + " · " + Formats.money(t.amount())
				+ (t.issue() == null ? "" : "\n" + issueText(t)), Tone.NEUTRAL), form);
		content.setPrefWidth(480);
		FormDialog<PaymentTransactionDetailDto> dialog = FormDialog.create(this, title, StaffStyles.apply(content), ok,
				() -> {
					if (note.getText().isBlank()) {
						return form.invalid(note, "Vui lòng nhập ghi chú");
					}
					String text = note.getText().strip();
					return () -> submit.send(text);
				});
		dialog.dialog().setOnShown(e -> note.requestFocus());
		dialog.dialog().showAndWait().ifPresent(saved -> {
			Toasts.success(success + saved.transaction().attemptId());
			display(saved);
			reload(saved.transaction().attemptId());
		});
	}
}
