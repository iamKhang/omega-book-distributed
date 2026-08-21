package com.omegabook.fx.screens.orders.returns;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Function;

import com.omegabook.client.api.ApiException;
import com.omegabook.client.api.ReturnQuery;
import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.client.print.ReturnPdfWriter;
import com.omegabook.client.session.RegisterPreference;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.returns.ExchangeLineDto;
import com.omegabook.common.dto.returns.ReturnLineDto;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.returns.ReturnOrderSummaryDto;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.orders.OrderFiles;
import com.omegabook.fx.screens.orders.OrderParts;
import com.omegabook.fx.screens.orders.OrderText;
import com.omegabook.fx.screens.orders.OrdersNav;
import com.omegabook.fx.screens.orders.OrdersStyles;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Action;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.DateRangeFilter;
import com.omegabook.fx.view.Filter;
import com.omegabook.fx.view.FilterChip;
import com.omegabook.fx.view.ListDetailView;
import com.omegabook.fx.view.ListQuery;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.layout.VBox;

/**
 * Quản lí đơn đổi trả (thay {@code ReturnOrderManagemant_GUI}): tìm theo mã đơn, hoá đơn, khách; lọc loại, trạng thái,
 * hoàn tiền, ngày lập; chi tiết trong ngăn kéo (số tiền lớn, hàng trả, hàng đổi, tài khoản hoàn, người xử lí); xác
 * nhận, từ chối đơn đang chờ (quyền {@link Permission#RETURN_APPROVE}, server kiểm tra lại tại cửa hàng lập đơn); in
 * phiếu đổi trả PDF ở mọi trạng thái. Kế toán chỉ xem.
 * <p>
 * Xác nhận hoặc từ chối thất bại (người khác vừa xử lí đơn, chưa mở ca...) thì danh sách và chi tiết được tải lại để
 * hiện trạng thái mới nhất của đơn.
 */
public final class ReturnsView extends ListDetailView<ReturnOrderSummaryDto, ReturnOrderDto> {

	static final String CASH_HINT = " (mở ca hoặc chọn quầy ở thanh ca của màn hình Bán hàng)";

	private final FilterChip<ReturnType> type = FilterChip.ofEnum("Loại", ReturnType.values());
	private final FilterChip<ReturnStatus> status = FilterChip.ofEnum("Trạng thái", ReturnStatus.values());
	private final FilterChip<RefundStatus> refund = FilterChip.ofEnum("Hoàn tiền", RefundStatus.PENDING,
			RefundStatus.REFUNDED);
	private final DateRangeFilter dates = new DateRangeFilter("Ngày lập");
	private boolean printing;

	public ReturnsView() {
		OrdersStyles.apply(this);
		setId("returns-view");
		build();
	}

	@Override
	protected String title() {
		return "Quản lí đơn đổi trả";
	}

	@Override
	protected String subtitle() {
		return "Xác nhận đơn để nhập lại kho, xuất hàng đổi và mở khoản hoàn tiền";
	}

	@Override
	protected String searchHint() {
		return "Mã đơn, hoá đơn, SĐT, tên khách";
	}

	@Override
	protected List<Filter> filters() {
		return List.of(type, status, refund, dates);
	}

	@Override
	protected List<TableColumn<ReturnOrderSummaryDto, ?>> columns() {
		return List.of(Columns.text("Mã đơn", ReturnOrderSummaryDto::returnOrderId, 150),
				Columns.text("Hoá đơn", ReturnOrderSummaryDto::orderId, 140),
				Columns.dateTime("Ngày lập", ReturnOrderSummaryDto::createdAt),
				Columns.badge("Loại", ReturnOrderSummaryDto::type, OrderText::typeTone, 100),
				Columns.badge("Trạng thái", ReturnOrderSummaryDto::status, OrderText::statusTone, 120),
				Columns.text("Khách hàng", ReturnOrderSummaryDto::customerName, 160),
				Columns.text("Nhân viên lập", ReturnOrderSummaryDto::employeeName, 140),
				moneyOrBlank("Hoàn cho khách", ReturnOrderSummaryDto::refund),
				moneyOrBlank("Khách trả thêm", ReturnOrderSummaryDto::amountDue),
				Columns.badge("Hoàn tiền", (ReturnOrderSummaryDto order) -> order.refundStatus() == RefundStatus.NONE
						? null : order.refundStatus(), OrderText::refundTone, 130));
	}

	/** Cột tiền để trống khi bằng 0 (như bản Swing). */
	private static TableColumn<ReturnOrderSummaryDto, Number> moneyOrBlank(String title,
			Function<ReturnOrderSummaryDto, Double> value) {
		TableColumn<ReturnOrderSummaryDto, Number> column = new TableColumn<>(title);
		column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
		column.setCellFactory(c -> new TableCell<>() {
			{
				getStyleClass().add("money");
			}

			@Override
			protected void updateItem(Number item, boolean empty) {
				super.updateItem(item, empty);
				setText(empty || item == null || item.doubleValue() <= 0 ? null : Formats.money(item.doubleValue()));
			}
		});
		column.setPrefWidth(120);
		column.getStyleClass().add("money");
		return column;
	}

	@Override
	protected PageResponse<ReturnOrderSummaryDto> search(ListQuery query, int page, int size) {
		DateRangeFilter.Range range = query.range(dates);
		return api().searchReturns(new ReturnQuery(query.text(), query.value(type), query.value(status),
				query.value(refund), range.from(), range.to()), page, size);
	}

	@Override
	protected String idOf(ReturnOrderSummaryDto item) {
		return item.returnOrderId();
	}

	@Override
	protected ReturnOrderDto load(ReturnOrderSummaryDto item) {
		return api().returnOrder(item.returnOrderId());
	}

	@Override
	protected String detailId(ReturnOrderDto value) {
		return value.returnOrderId();
	}

	@Override
	protected String detailTitle(ReturnOrderDto value) {
		return "Đơn đổi trả " + value.returnOrderId();
	}

	@Override
	protected EmptyState emptyState() {
		EmptyState empty = new EmptyState(Icons.feature(Feature.RETURNS), "Chưa có đơn đổi trả nào",
				"Đơn lập ở màn hình Tạo đơn đổi trả sẽ chờ xác nhận ở đây.");
		if (Feature.RETURN_CREATE.allowed()) {
			Button create = Ui.button("Tạo đơn đổi trả", Icons.ADD);
			create.setOnAction(e -> OrdersNav.open(this, Feature.RETURN_CREATE));
			empty.action(create);
		}
		return empty;
	}

	static boolean pending(ReturnOrderDto order) {
		return order.status() == ReturnStatus.PENDING;
	}

	@Override
	protected List<Action<ReturnOrderDto>> actions() {
		return List.of(Action.<ReturnOrderDto>onItem("In phiếu", Icons.PRINT, this::print),
				Action.<ReturnOrderDto>onItem("Từ chối", Icons.CLOSE, this::reject).requires(Permission.RETURN_APPROVE)
						.enabledWhen(ReturnsView::pending, "Đơn đã được xử lí").danger(),
				Action.<ReturnOrderDto>onItem("Xác nhận", Icons.SUCCESS, this::approve)
						.requires(Permission.RETURN_APPROVE)
						.enabledWhen(order -> pending(order) && !order.legacy(),
								"Chỉ xác nhận được đơn đang chờ; đơn hệ thống cũ chỉ từ chối được")
						.primary());
	}

	// ---------------------------------------------------------------- chi tiết

	@Override
	protected Node detail(ReturnOrderDto order) {
		List<Node> badges = new ArrayList<>();
		badges.add(OrderParts.badge(order.type().displayName(), OrderText.typeTone(order.type())));
		addStatusBadges(badges, order);
		VBox box = new VBox(Ui.SPACE_4, OrderParts.hero(order.returnOrderId(),
				"Lập " + Formats.dateTime(order.createdAt()) + " · hoá đơn " + order.orderId(),
				OrderParts.badges(badges.toArray(Node[]::new))));
		box.getChildren().add(OrderParts.money("return-headline", OrderText.headline(order)));
		if (!order.legacy()) {
			List<String[]> totals = new ArrayList<>();
			totals.add(new String[] { "Tiền hàng trả", Formats.money(order.returnValue()) });
			if (order.type() == ReturnType.EXCHANGE) {
				totals.add(new String[] { "Tiền hàng đổi", Formats.money(order.exchangeValue()) });
			}
			box.getChildren().add(OrderParts.breakdown(totals));
		}
		if (order.legacy() && pending(order)) {
			box.getChildren().add(OrderParts.callout(Icons.WARNING,
					"Đơn hệ thống cũ thiếu thông tin: chỉ có thể từ chối và lập đơn mới.", Tone.WARNING));
		}

		var info = grid().field("Hoá đơn", order.orderId()).field("Ngày lập", Formats.dateTime(order.createdAt()))
				.field("Nhân viên lập", order.employeeName()).field("Khách hàng", OrderText.customer(order.customer()))
				.field("Xử lí", OrderText.decidedText(order)).field("Điểm tích luỹ", OrderText.points(order.pointsChange()))
				.wide("Lí do", order.reason());
		if (order.bankAccount() != null) {
			info.wide("Tài khoản hoàn", OrderText.bank(order.bankAccount()));
		}
		info.wide("Hoàn tiền", OrderText.refundDetail(order));
		box.getChildren().add(OrderParts.section("Thông tin", info));

		List<List<String>> lines = new ArrayList<>();
		for (ReturnLineDto line : order.lines()) {
			lines.add(List.of(line.productName() + "\n" + line.productId(), Formats.number(line.quantity()),
					Formats.number(line.restockQuantity()),
					Formats.number(Math.max(0, line.quantity() - line.restockQuantity())),
					Formats.money(line.amount())));
		}
		Node returned = OrderParts.table(List.of("Sản phẩm", "SL trả", "Nhập lại kho", "Hàng lỗi", "Tiền hoàn"),
				Set.of(1, 2, 3, 4), lines);
		returned.setId("return-lines");
		box.getChildren().add(OrderParts.section("Hàng khách trả", returned));
		if (!order.exchangeItems().isEmpty()) {
			List<List<String>> items = new ArrayList<>();
			for (ExchangeLineDto item : order.exchangeItems()) {
				items.add(List.of(item.productName() + "\n" + item.productId(), Formats.number(item.quantity()),
						Formats.money(item.unitPrice()),
						item.unitDiscount() > 0 ? "−" + Formats.money(item.unitDiscount()) : "",
						Formats.money(item.lineTotal())));
			}
			Node exchange = OrderParts.table(List.of("Sản phẩm", "SL", "Đơn giá", "Giảm/SP", "Thành tiền"),
					Set.of(1, 2, 3, 4), items);
			exchange.setId("return-exchange");
			box.getChildren().add(OrderParts.section("Hàng khách nhận (đổi)", exchange));
		}
		return OrdersStyles.apply(box);
	}

	/** Nhãn trạng thái đơn, hoàn tiền, đơn hệ thống cũ. */
	private static void addStatusBadges(List<Node> badges, ReturnOrderDto order) {
		var status = OrderParts.badge(order.status().displayName(), OrderText.statusTone(order.status()));
		status.setId("return-status");
		badges.add(status);
		if (order.refundStatus() != null && order.refundStatus() != RefundStatus.NONE) {
			badges.add(OrderParts.badge(order.refundStatus().displayName(), OrderText.refundTone(order.refundStatus())));
		}
		if (order.legacy()) {
			badges.add(OrderParts.badge("Hệ thống cũ", Tone.NEUTRAL));
		}
	}

	// ---------------------------------------------------------------- xác nhận, từ chối, in

	private void approve(ReturnOrderDto order) {
		if (order == null || !pending(order)) {
			return;
		}
		var choice = ApproveDialog.show(this, order);
		if (choice.isEmpty()) {
			return;
		}
		PaymentMethod method = order.amountDue() > 0 ? choice.get().method() : null;
		if (order.amountDue() > 0 && method == null) {
			Toasts.warning("Chọn cách khách trả phần chênh lệch");
			return;
		}
		// Tiền khách trả thêm vào ca đang mở của quầy máy này (chưa chọn quầy: quầy duy nhất đang mở ca)
		String registerId = order.amountDue() > 0 ? RegisterPreference.current() : null;
		String id = order.returnOrderId();
		act(() -> decide(id, () -> api().approveReturn(id, method, registerId)), "Đã xác nhận đơn " + id,
				"Không thể xác nhận đơn: ");
	}

	private void reject(ReturnOrderDto order) {
		if (order == null || !pending(order)) {
			return;
		}
		if (!Dialogs.confirmDanger(this, "Từ chối đơn đổi trả", "Từ chối đơn " + order.returnOrderId() + "?",
				"Kho, điểm và tiền không thay đổi. Số lượng của đơn được trả lại cho hoá đơn.", "Từ chối đơn")) {
			return;
		}
		String id = order.returnOrderId();
		act(() -> decide(id, () -> api().rejectReturn(id)), "Đã từ chối đơn " + id, "Không thể từ chối đơn: ");
	}

	/**
	 * Gọi server (luồng nền). Lỗi thì tải lại danh sách và chi tiết (người khác có thể vừa xử lí đơn) rồi báo lỗi;
	 * chưa mở ca, chưa chọn quầy thì nhắc chỗ mở ca.
	 */
	private ReturnOrderDto decide(String id, Callable<ReturnOrderDto> call) throws Exception {
		try {
			return call.call();
		} catch (ApiException e) {
			if (!e.isSessionExpired()) {
				ReturnOrderDto fresh = fetchQuietly(id);
				Platform.runLater(() -> {
					// Đơn có thể không còn trong trang đang lọc (vd. lọc "Đang chờ"): vẫn hiện trạng thái mới nhất
					ReturnOrderDto current = shown();
					if (fresh != null && current != null && current.returnOrderId().equals(id)) {
						display(fresh);
					}
					reload(id);
				});
			}
			if (e.is(ApiErrorCode.CASH_SESSION_REQUIRED) || e.is(ApiErrorCode.REGISTER_REQUIRED)) {
				throw new ApiException(e.status(), e.error(), e.getMessage() + CASH_HINT, e);
			}
			throw e;
		}
	}

	/** Đơn mới nhất từ server (luồng nền), {@code null} nếu không tải được. */
	private static ReturnOrderDto fetchQuietly(String id) {
		try {
			return api().returnOrder(id);
		} catch (RuntimeException e) {
			return null;
		}
	}

	private void print(ReturnOrderDto order) {
		if (order == null || printing) {
			return;
		}
		printing = true;
		Tasks.call(() -> {
			Path file = ReturnPdfWriter.write(order);
			return OrderFiles.picker().open(file) ? null : file;
		}).onSuccess(notOpened -> {
			if (notOpened != null) {
				Toasts.info("Đã lưu phiếu tại " + notOpened);
			}
		}).errorPrefix("Không thể xuất phiếu đổi trả: ").onFinally(() -> printing = false).start();
	}

	// ---------------------------------------------------------------- cho test

	FilterChip<ReturnStatus> statusFilter() {
		return status;
	}
}
