package com.omegabook.fx.screens.orders.refunds;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;

import com.omegabook.client.api.ApiException;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.enums.GatewayRefundStatus;
import com.omegabook.common.dto.returns.RefundDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.orders.OrderExcel;
import com.omegabook.fx.screens.orders.OrderFiles;
import com.omegabook.fx.screens.orders.OrderParts;
import com.omegabook.fx.screens.orders.OrderText;
import com.omegabook.fx.screens.orders.OrdersStyles;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.KpiTile;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Action;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.Filter;
import com.omegabook.fx.view.FilterChip;
import com.omegabook.fx.view.Form;
import com.omegabook.fx.view.FormDialog;
import com.omegabook.fx.view.ListDetailView;
import com.omegabook.fx.view.ListQuery;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.ListChangeListener;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Hoàn tiền cho khách, chỉ kế toán (thay {@code RefundManagement_GUI}). Đơn trả hàng hoặc đổi sang hàng rẻ hơn, sau
 * khi được xác nhận, sinh một khoản chờ hoàn hạn 7 ngày; kế toán chuyển khoản vào tài khoản khách để lại rồi ghi mã
 * giao dịch. Khoản quá hạn tô đỏ. Sao chép số tài khoản, xuất Excel danh sách đang xem (mọi trang).
 */
public final class RefundsView extends ListDetailView<RefundDto, RefundDto> {

	private final FilterChip<RefundStatus> status = new FilterChip<>("Trạng thái",
			List.of(new Choice<>(RefundStatus.PENDING.displayName(), RefundStatus.PENDING),
					new Choice<>(RefundStatus.REFUNDED.displayName(), RefundStatus.REFUNDED)));
	private final KpiTile count = new KpiTile("Số khoản", Icons.MONEY);
	private final KpiTile overdue = new KpiTile("Quá hạn (trang này)", Icons.WARNING);
	private final KpiTile amount = new KpiTile("Tổng tiền (trang này)", Icons.RECEIPT);
	private final Label summary = Ui.label("", "text-muted");
	/** Tổng số khoản của từng trang server trả về, theo dòng đầu trang (đọc lại khi bảng hiện trang đó). */
	private final Map<RefundDto, Long> totals = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
		private static final long serialVersionUID = 1L;

		@Override
		protected boolean removeEldestEntry(Map.Entry<RefundDto, Long> eldest) {
			return size() > 32;
		}
	});
	private boolean exporting;

	public RefundsView() {
		OrdersStyles.apply(this);
		setId("refunds-view");
		count.setId("kpi-refund-count");
		overdue.setId("kpi-refund-overdue");
		amount.setId("kpi-refund-amount");
		summary.setId("refund-summary");
		for (KpiTile tile : List.of(count, overdue, amount)) {
			tile.setLoading(true);
		}
		build();
		HBox kpis = new HBox(count, overdue, amount, Ui.spacer());
		kpis.getStyleClass().add("orders-kpis");
		// Hàng số liệu ngay dưới tiêu đề trang của khung danh sách
		if (getCenter() instanceof VBox page && !page.getChildren().isEmpty()) {
			page.getChildren().add(1, new VBox(Ui.SPACE_2, kpis, summary));
		}
		table().getItems().addListener((ListChangeListener<RefundDto>) change -> updateSummary());
	}

	@Override
	protected String title() {
		return "Hoàn tiền";
	}

	@Override
	protected String subtitle() {
		return "Chuyển khoản cho khách trong 7 ngày sau khi đơn đổi trả được xác nhận, rồi ghi mã giao dịch";
	}

	@Override
	protected boolean textSearch() {
		return false;
	}

	@Override
	protected List<Filter> filters() {
		return List.of(status);
	}

	@Override
	protected List<TableColumn<RefundDto, ?>> columns() {
		return List.of(Columns.text("Mã đơn", RefundDto::returnOrderId, 140),
				Columns.text("Hoá đơn", RefundDto::orderId, 130), Columns.text("Khách hàng", RefundDto::customerName, 150),
				Columns.text("Số điện thoại", RefundDto::customerPhone, 110),
				Columns.money("Số tiền", RefundDto::amount, 110),
				Columns.text("Hoàn qua", RefundsView::channel, 150),
				Columns.text("Ngân hàng", refund -> refund.bankAccount() == null ? "" : refund.bankAccount().bankName(),
						110),
				Columns.text("Số tài khoản",
						refund -> refund.bankAccount() == null ? "" : refund.bankAccount().accountNumber(), 130),
				Columns.text("Chủ tài khoản",
						refund -> refund.bankAccount() == null ? "" : refund.bankAccount().accountHolder(), 150),
				Columns.dateTime("Xác nhận lúc", RefundDto::approvedAt), dueColumn(),
				Columns.dateTime("Hoàn lúc", RefundDto::refundedAt),
				Columns.text("Người hoàn", RefundDto::refundedByName, 130),
				Columns.text("Mã giao dịch", RefundDto::reference, 130));
	}

	/** Đường hoàn: ví MoMo (tự động, kèm trạng thái lệnh hoàn) hoặc chuyển khoản tay. */
	public static String channel(RefundDto refund) {
		if (refund.gatewayStatus() == null) {
			return "Chuyển khoản";
		}
		return "MoMo: " + refund.gatewayStatus().displayName();
	}

	/** Hạn chót: khoản chờ hoàn đã quá hạn tô đỏ, kèm chữ "Quá hạn". */
	private static TableColumn<RefundDto, RefundDto> dueColumn() {
		TableColumn<RefundDto, RefundDto> column = new TableColumn<>("Hạn chót");
		column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue()));
		column.setCellFactory(c -> new TableCell<>() {
			@Override
			protected void updateItem(RefundDto item, boolean empty) {
				super.updateItem(item, empty);
				getStyleClass().remove("orders-overdue");
				if (empty || item == null) {
					setText(null);
					return;
				}
				setText(Formats.dateTime(item.dueAt()) + (item.overdue() ? " · Quá hạn" : ""));
				if (item.overdue()) {
					getStyleClass().add("orders-overdue");
				}
			}
		});
		column.setPrefWidth(170);
		return column;
	}

	static RefundStatus statusOf(Object value) {
		return value instanceof RefundStatus status ? status : RefundStatus.PENDING;
	}

	@Override
	protected PageResponse<RefundDto> search(ListQuery query, int page, int size) {
		PageResponse<RefundDto> result = api().refunds(statusOf(query.value(status)), page, size);
		if (!result.content().isEmpty()) {
			totals.put(result.content().get(0), result.totalElements());
		}
		return result;
	}

	private void updateSummary() {
		List<RefundDto> items = table().getItems();
		RefundStatus shownStatus = items.isEmpty() ? statusOf(status.value()) : items.get(0).status();
		long total = items.isEmpty() ? 0 : totals.getOrDefault(items.get(0), (long) items.size());
		long late = items.stream().filter(RefundDto::overdue).count();
		double sum = items.stream().mapToDouble(RefundDto::amount).sum();
		boolean pending = shownStatus != RefundStatus.REFUNDED;
		count.value(Formats.number(total)).caption("khoản");
		overdue.value(Formats.number(late)).caption(pending ? "khoản" : "");
		amount.value(Formats.money(sum));
		Ui.show(pending, overdue);
		summary.setText(OrderText.refundSummary(shownStatus, total, late));
	}

	@Override
	protected String idOf(RefundDto item) {
		return item.returnOrderId();
	}

	/** Không có API chi tiết riêng: dòng danh sách đã đủ thông tin. */
	@Override
	protected RefundDto load(RefundDto item) {
		return item;
	}

	@Override
	protected String detailId(RefundDto value) {
		return value.returnOrderId();
	}

	@Override
	protected String detailTitle(RefundDto value) {
		return "Hoàn tiền đơn " + value.returnOrderId();
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.REFUNDS), "Không có khoản nào",
				"Khoản chờ hoàn xuất hiện khi đơn trả hàng (hoặc đổi sang hàng rẻ hơn) được xác nhận.");
	}

	@Override
	protected List<Action<RefundDto>> actions() {
		return List.of(Action.<RefundDto>global("Xuất Excel", Icons.EXPORT, this::exportExcel),
				Action.<RefundDto>onItem("Sao chép số tài khoản", Icons.KEY, this::copyAccount)
						.enabledWhen(refund -> refund.bankAccount() != null, "Đơn không có tài khoản ngân hàng"),
				Action.<RefundDto>onItem("Gửi lại lệnh hoàn MoMo", Icons.REFRESH, this::retryGateway)
						.requires(Permission.REFUND_PROCESS)
						.enabledWhen(refund -> refund.status() == RefundStatus.PENDING
								&& refund.gatewayStatus() == GatewayRefundStatus.FAILED,
								"Chỉ gửi lại khi MoMo đã từ chối lệnh hoàn"),
				Action.<RefundDto>onItem("Đã chuyển khoản", Icons.SUCCESS, this::complete)
						.requires(Permission.REFUND_PROCESS)
						.enabledWhen(refund -> refund.status() == RefundStatus.PENDING
								&& refund.gatewayStatus() != GatewayRefundStatus.PENDING,
								"Khoản này đã được hoàn, hoặc đang chờ MoMo trả kết quả")
						.primary());
	}

	@Override
	protected Node detail(RefundDto refund) {
		List<Node> badges = new ArrayList<>();
		var state = OrderParts.badge(refund.status().displayName(), OrderText.refundTone(refund.status()));
		state.setId("refund-status");
		badges.add(state);
		if (refund.overdue()) {
			badges.add(OrderParts.badge("Quá hạn", Tone.DANGER));
		}
		VBox box = new VBox(Ui.SPACE_4, OrderParts.hero(refund.returnOrderId(), "Hoá đơn " + refund.orderId(),
				OrderParts.badges(badges.toArray(Node[]::new))));
		boolean pending = refund.status() == RefundStatus.PENDING;
		box.getChildren().add(OrderParts.money("refund-amount", pending ? "Cần chuyển cho khách" : "Đã chuyển cho khách",
				Formats.money(refund.amount()),
				pending ? "Hạn chót " + Formats.dateTime(refund.dueAt()) + (refund.overdue() ? " (đã quá hạn)" : "")
						: "Lúc " + Formats.dateTime(refund.refundedAt()),
				pending ? refund.overdue() ? Tone.DANGER : Tone.WARNING : Tone.SUCCESS));
		if (refund.gatewayStatus() != null) {
			Tone tone = switch (refund.gatewayStatus()) {
			case SUCCEEDED, DONE_MANUALLY -> Tone.SUCCESS;
			case FAILED -> Tone.DANGER;
			default -> Tone.WARNING;
			};
			String text = switch (refund.gatewayStatus()) {
			case PENDING -> "Đã gửi lệnh hoàn qua ví MoMo, đang chờ MoMo trả kết quả. Không chuyển khoản thêm.";
			case SUCCEEDED -> "Đã hoàn về ví MoMo của khách.";
			case FAILED -> "MoMo từ chối lệnh hoàn. Gửi lại lệnh hoàn, hoặc chuyển khoản cho khách rồi ghi nhận.";
			default -> refund.gatewayStatus().displayName();
			};
			var callout = OrderParts.callout(Icons.INFO, text
					+ (refund.gatewayMessage() == null ? "" : " (" + refund.gatewayMessage() + ")"), tone);
			callout.setId("refund-gateway");
			box.getChildren().add(callout);
		}
		BankAccount bank = refund.bankAccount();
		if (bank == null && refund.gatewayStatus() == null) {
			box.getChildren().add(OrderParts.callout(Icons.WARNING, "Đơn không có tài khoản ngân hàng của khách.",
					Tone.WARNING));
		} else if (bank != null) {
			box.getChildren().add(OrderParts.section("Tài khoản nhận tiền",
					OrderParts.copyRow("Số tài khoản", bank.accountNumber(), "refund-account-number"),
					OrderParts.copyRow("Chủ tài khoản", bank.accountHolder(), "refund-account-holder"),
					OrderParts.copyRow("Ngân hàng", bank.bankName(), "refund-bank-name")));
		}
		var info = grid().field("Khách hàng", refund.customerName()).field("Số điện thoại", refund.customerPhone())
				.field("Xác nhận lúc", Formats.dateTime(refund.approvedAt()))
				.field("Hạn chót", Formats.dateTime(refund.dueAt()));
		if (!pending) {
			info.field("Hoàn lúc", Formats.dateTime(refund.refundedAt())).field("Người hoàn", refund.refundedByName())
					.wide("Mã giao dịch", refund.reference());
		}
		box.getChildren().add(OrderParts.section("Thông tin", info));
		return OrdersStyles.apply(box);
	}

	// ---------------------------------------------------------------- thao tác

	private void copyAccount(RefundDto refund) {
		if (refund == null || refund.bankAccount() == null) {
			return;
		}
		OrderParts.copy(refund.bankAccount().accountNumber(),
				"Đã sao chép số tài khoản " + refund.bankAccount().accountNumber());
	}

	private void complete(RefundDto refund) {
		if (refund == null || refund.status() != RefundStatus.PENDING) {
			return;
		}
		Form form = new Form(1);
		TextField reference = new TextField();
		form.add("Mã giao dịch chuyển khoản", reference).check(() -> reference.getText() == null
				|| reference.getText().isBlank() ? "Vui lòng nhập mã giao dịch chuyển khoản" : null);
		reference.setId("refund-reference");
		reference.setPromptText("Mã giao dịch trên sao kê ngân hàng");
		VBox content = new VBox(Ui.SPACE_3, OrderParts.money("refund-confirm-amount", "Số tiền đã chuyển",
				Formats.money(refund.amount()), refund.customerName(), Tone.SUCCESS));
		if (refund.bankAccount() != null) {
			content.getChildren().add(OrderParts.note(OrderText.bank(refund.bankAccount())));
		}
		content.getChildren().add(form);
		OrdersStyles.apply(content);
		String id = refund.returnOrderId();
		Platform.runLater(reference::requestFocus);
		Optional<RefundDto> done = FormDialog.show(this, "Xác nhận đã hoàn tiền", content, "Đã chuyển khoản", () -> {
			if (!form.validate()) {
				return null;
			}
			String text = reference.getText().trim();
			if (text.length() > 100) {
				return form.invalid(reference, "Mã giao dịch tối đa 100 kí tự");
			}
			return refresh(id, () -> api().completeRefund(id, text));
		});
		done.ifPresent(value -> {
			Toasts.success("Đã ghi nhận hoàn tiền cho đơn " + value.returnOrderId());
			display(value);
			reload(value.returnOrderId());
		});
	}

	private void retryGateway(RefundDto refund) {
		if (refund == null) {
			return;
		}
		String id = refund.returnOrderId();
		Tasks.call(refresh(id, () -> api().retryGatewayRefund(id))).onSuccess(value -> {
			if (value.status() == RefundStatus.REFUNDED) {
				Toasts.success("Đã hoàn " + Formats.money(value.amount()) + " về ví MoMo cho đơn " + id);
			} else {
				Toasts.warning("Lệnh hoàn MoMo cho đơn " + id + ": " + channel(value)
						+ (value.gatewayMessage() == null ? "" : " (" + value.gatewayMessage() + ")"));
			}
			display(value);
			reload(id);
		}).errorPrefix("Không gửi lại được lệnh hoàn: ").start();
	}

	/** Lỗi (khoản đã được người khác hoàn...) thì tải lại danh sách để hiện trạng thái mới. */
	private Callable<RefundDto> refresh(String id, Callable<RefundDto> call) {
		return () -> {
			try {
				return call.call();
			} catch (ApiException e) {
				if (e.is(ApiErrorCode.REFUND_NOT_PENDING)) {
					// Người khác vừa hoàn khoản này: chi tiết đang mở đã cũ (không có API chi tiết để tải lại)
					Platform.runLater(() -> {
						RefundDto current = shown();
						if (current != null && current.returnOrderId().equals(id)) {
							closeDetail();
						}
						reload(null);
					});
				} else if (!e.isSessionExpired()) {
					Platform.runLater(() -> reload(id));
				}
				throw e;
			}
		};
	}

	/** Xuất danh sách đang xem (trạng thái đang chọn, mọi trang). */
	private void exportExcel() {
		if (exporting) {
			return;
		}
		RefundStatus exportStatus = statusOf(status.value());
		Path file = OrderFiles.picker().saveExcel(this, OrderExcel.refundFileName(exportStatus));
		if (file == null) {
			return;
		}
		exporting = true;
		String printedBy = OrderExcel.printedBy();
		Tasks.call(() -> {
			List<RefundDto> all = new ArrayList<>();
			for (int p = 0; p < 1000; p++) {
				PageResponse<RefundDto> result = api().refunds(exportStatus, p, OmegaBookApi.MAX_PAGE_SIZE);
				all.addAll(result.content());
				if (!result.hasNext()) {
					break;
				}
			}
			OrderExcel.refunds(all, exportStatus).writeTo(file, LocalDateTime.now(), printedBy);
			return all.size();
		}).onSuccess(n -> Toasts.success("Đã xuất " + n + " khoản ra " + file.getFileName()))
				.errorPrefix("Không thể xuất file Excel: ").onFinally(() -> exporting = false).start();
	}

	// ---------------------------------------------------------------- cho test

	FilterChip<RefundStatus> statusFilter() {
		return status;
	}
}
