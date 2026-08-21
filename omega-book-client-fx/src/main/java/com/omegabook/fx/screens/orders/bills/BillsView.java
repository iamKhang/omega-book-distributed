package com.omegabook.fx.screens.orders.bills;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.omegabook.client.api.BillQuery;
import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.client.print.BillPdfWriter;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.BillLineDto;
import com.omegabook.common.dto.sales.BillSummaryDto;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.orders.OrderExcel;
import com.omegabook.fx.screens.orders.OrderFiles;
import com.omegabook.fx.screens.orders.OrderParts;
import com.omegabook.fx.screens.orders.OrderText;
import com.omegabook.fx.screens.orders.OrderText.PriceRange;
import com.omegabook.fx.screens.orders.OrdersNav;
import com.omegabook.fx.screens.orders.OrdersStyles;
import com.omegabook.fx.screens.orders.TextFilter;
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

import javafx.scene.Node;
import javafx.scene.control.TableColumn;
import javafx.scene.layout.VBox;

/**
 * Quản lí đơn bán (thay {@code OrderManagement_GUI}): hoá đơn đã thanh toán, mới nhất trước, server lọc và chia trang
 * (mã hoá đơn, khách hàng, ngày mua, số tiền khách trả); chi tiết trong ngăn kéo (khuyến mãi, voucher, điểm, các
 * dòng); in lại hoá đơn PDF; xuất Excel mọi hoá đơn khớp bộ lọc; chuyển sang Tạo đơn đổi trả với hoá đơn đang xem.
 */
public final class BillsView extends ListDetailView<BillSummaryDto, BillsView.BillDetail> {

	/** Dòng danh sách (có số đơn đổi trả) và hoá đơn đầy đủ. */
	public record BillDetail(BillSummaryDto summary, BillDto bill) {
	}

	private final TextFilter customer = new TextFilter("filter-customer", "Mã, tên hoặc SĐT khách hàng",
			Icons.PERSON);
	private final DateRangeFilter dates = new DateRangeFilter("Ngày mua");
	private final FilterChip<PriceRange> price = new FilterChip<>("Tổng tiền", OrderText.priceRanges());
	private boolean exporting;
	private boolean printing;

	public BillsView() {
		OrdersStyles.apply(this);
		setId("bills-view");
		build();
	}

	@Override
	protected String title() {
		return "Quản lí đơn bán";
	}

	@Override
	protected String subtitle() {
		return "Hoá đơn đã thanh toán, mới nhất trước";
	}

	@Override
	protected String searchHint() {
		return "Mã hoá đơn (HD...)";
	}

	@Override
	protected List<Filter> filters() {
		return List.of(customer, dates, price);
	}

	@Override
	protected List<TableColumn<BillSummaryDto, ?>> columns() {
		return List.of(Columns.text("Mã hoá đơn", BillSummaryDto::orderId, 150),
				Columns.dateTime("Ngày mua", BillSummaryDto::orderAt),
				Columns.text("Nhân viên", BillSummaryDto::employeeName, 150),
				Columns.text("Khách hàng", BillSummaryDto::customerName, 180),
				Columns.text("Số điện thoại", BillSummaryDto::customerPhone, 120),
				Columns.label("Thanh toán", BillSummaryDto::paymentMethod, 100),
				Columns.money("Khách trả", BillSummaryDto::totalDue, 120),
				Columns.badge("Đổi trả", (BillSummaryDto bill) -> bill.returnCount() == 0 ? null
						: bill.returnCount() + " đơn", value -> Tone.WARNING, 90));
	}

	/** Bộ lọc gửi server từ các ô đang chọn (chữ tìm là đầu mã hoá đơn). */
	static BillQuery query(String orderId, String customer, DateRangeFilter.Range range, PriceRange price) {
		DateRangeFilter.Range dates = range == null ? DateRangeFilter.Range.ALL : range;
		return new BillQuery(blankToNull(orderId), blankToNull(customer), null, dates.from(), dates.to(),
				price == null ? null : price.min(), price == null ? null : price.max());
	}

	private static String blankToNull(String text) {
		return text == null || text.isBlank() ? null : text.trim();
	}

	@Override
	protected PageResponse<BillSummaryDto> search(ListQuery query, int page, int size) {
		return api().searchBills(query(query.text(), (String) query.value(customer), query.range(dates),
				query.value(price)), page, size);
	}

	@Override
	protected String idOf(BillSummaryDto item) {
		return item.orderId();
	}

	@Override
	protected BillDetail load(BillSummaryDto item) {
		return new BillDetail(item, api().bill(item.orderId()));
	}

	@Override
	protected String detailId(BillDetail value) {
		return value.summary().orderId();
	}

	@Override
	protected String detailTitle(BillDetail value) {
		return "Hoá đơn " + value.bill().orderId();
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.BILLS), "Chưa có hoá đơn nào",
				"Hoá đơn thanh toán ở màn hình Bán hàng sẽ hiện ở đây.");
	}

	@Override
	protected List<Action<BillDetail>> actions() {
		return List.of(Action.<BillDetail>global("Xuất Excel", Icons.EXPORT, this::exportExcel),
				Action.<BillDetail>onItem("Tạo đổi trả", Icons.RETURN,
						detail -> OrdersNav.createReturn(this, detail.bill().orderId()))
						.requires(Permission.RETURN_CREATE),
				Action.<BillDetail>onItem("In lại hoá đơn", Icons.PRINT, this::print).primary());
	}

	@Override
	protected Node detail(BillDetail value) {
		BillDto bill = value.bill();
		List<Node> badges = new ArrayList<>();
		if (bill.paymentMethod() != null) {
			badges.add(OrderParts.badge(bill.paymentMethod().displayName(),
					bill.paymentMethod() == PaymentMethod.CASH ? Tone.SUCCESS : Tone.INFO));
		}
		if (bill.voucherCode() != null) {
			badges.add(OrderParts.badge("Voucher " + bill.voucherCode(), Tone.ACCENT));
		}
		if (value.summary().returnCount() > 0) {
			badges.add(OrderParts.badge(value.summary().returnCount() + " đơn đổi trả", Tone.WARNING));
		}
		String sub = Formats.dateTime(bill.orderAt())
				+ (bill.storeName() == null || bill.storeName().isBlank() ? "" : " · " + bill.storeName());
		VBox box = new VBox(Ui.SPACE_4, OrderParts.hero(bill.orderId(), sub, OrderParts.badges(badges.toArray(Node[]::new))));

		double discount = bill.subTotal() - bill.totalDue();
		box.getChildren().add(OrderParts.money("bill-total", "Khách đã trả", Formats.money(bill.totalDue()),
				discount > 0 ? "Tạm tính " + Formats.money(bill.subTotal()) + " · giảm " + Formats.money(discount)
						: null,
				Tone.ACCENT));

		var info = grid().field("Khách hàng", OrderText.customer(bill.customer()))
				.field("Nhân viên", bill.employeeName()).field("Cửa hàng", bill.storeName())
				.field("Thanh toán", bill.paymentMethod() == null ? "" : bill.paymentMethod().displayName())
				.field("Khuyến mãi", OrderText.promotionText(bill))
				.field("Voucher", OrderText.voucherText(bill.voucherCode(), bill.voucherDiscount()))
				.field("Điểm tích luỹ", OrderText.points(bill.pointsEarned()));
		if (bill.paymentMethod() == PaymentMethod.CASH && bill.moneyGiven() > 0) {
			info.field("Tiền khách đưa", Formats.money(bill.moneyGiven())).field("Tiền thối",
					Formats.money(bill.change()));
		}
		box.getChildren().add(OrderParts.section("Thông tin", info));

		List<List<String>> rows = new ArrayList<>();
		boolean nonReturnable = false;
		for (BillLineDto line : bill.lines()) {
			String note = OrderText.lineNote(line);
			nonReturnable |= !line.returnable();
			rows.add(List.of(line.productName() + "\n" + line.productId() + (note.isEmpty() ? "" : " · " + note),
					Formats.number(line.quantity()), Formats.money(line.unitPrice()),
					line.discountAmount() > 0 ? "−" + Formats.money(line.discountAmount()) : "",
					Formats.money(line.lineTotal())));
		}
		Node table = OrderParts.table(List.of("Sản phẩm", "SL", "Đơn giá", "Giảm giá", "Thành tiền"),
				Set.of(1, 2, 3, 4), rows);
		table.setId("bill-lines");
		box.getChildren().add(OrderParts.section("Sản phẩm (" + bill.lines().size() + ")", table));

		List<String[]> totals = new ArrayList<>();
		totals.add(new String[] { "Tạm tính", Formats.money(bill.subTotal()) });
		if (bill.orderDiscount() > 0) {
			totals.add(new String[] { "Khuyến mãi hoá đơn", "−" + Formats.money(bill.orderDiscount()) });
		}
		if (bill.voucherDiscount() > 0) {
			totals.add(new String[] { "Voucher" + (bill.voucherCode() == null ? "" : " " + bill.voucherCode()),
					"−" + Formats.money(bill.voucherDiscount()) });
		}
		totals.add(new String[] { "Khách trả", Formats.money(bill.totalDue()) });
		box.getChildren().add(OrderParts.section("Tổng tiền", OrderParts.breakdown(totals)));
		if (nonReturnable) {
			box.getChildren().add(OrderParts.callout(Icons.INFO,
					"Hàng khuyến mãi \"không đổi trả\" chỉ được đổi hàng lỗi lấy đúng sản phẩm đó, cùng số lượng.",
					Tone.INFO));
		}
		return OrdersStyles.apply(box);
	}

	// ---------------------------------------------------------------- in lại, xuất Excel

	private void print(BillDetail detail) {
		if (printing || detail == null) {
			return;
		}
		printing = true;
		BillDto bill = detail.bill();
		Tasks.call(() -> {
			Path file = BillPdfWriter.write(bill);
			return OrderFiles.picker().open(file) ? null : file;
		}).onSuccess(notOpened -> {
			if (notOpened != null) {
				Toasts.info("Đã lưu hóa đơn tại " + notOpened);
			}
		}).errorPrefix("Không thể xuất file hóa đơn: ").onFinally(() -> printing = false).start();
	}

	/** Xuất mọi hoá đơn khớp bộ lọc đang chọn (không chỉ trang đang xem). */
	private void exportExcel() {
		if (exporting) {
			return;
		}
		BillQuery exportQuery = query(searchField().getText(), customer.value(), dates.value(), price.value());
		Path file = OrderFiles.picker().saveExcel(this, "DanhSachHoaDon.xlsx");
		if (file == null) {
			return;
		}
		exporting = true;
		String printedBy = OrderExcel.printedBy();
		Tasks.call(() -> {
			List<BillSummaryDto> all = api().allBills(exportQuery);
			if (all.isEmpty()) {
				return 0;
			}
			OrderExcel.bills(all).writeTo(file, LocalDateTime.now(), printedBy);
			return all.size();
		}).onSuccess(count -> {
			if (count == 0) {
				Toasts.info("Không có hóa đơn nào khớp điều kiện lọc");
			} else {
				Toasts.success("Đã xuất " + count + " hóa đơn ra " + file.getFileName());
			}
		}).errorPrefix("Không thể xuất file Excel: ").onFinally(() -> exporting = false).start();
	}

	// ---------------------------------------------------------------- cho test

	TextFilter customerFilter() {
		return customer;
	}

	FilterChip<PriceRange> priceFilter() {
		return price;
	}

	DateRangeFilter dateFilter() {
		return dates;
	}
}
