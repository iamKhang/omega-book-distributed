package com.omegabook.fx.screens.cash;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.client.print.BillPdfWriter;
import com.omegabook.client.print.CashPdfWriter;
import com.omegabook.common.dto.cash.CashTotalsDto;
import com.omegabook.common.dto.cash.DayCloseDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.staff.Opener;
import com.omegabook.fx.screens.staff.Staff;
import com.omegabook.fx.screens.staff.StaffParts;
import com.omegabook.fx.screens.staff.StaffStyles;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.view.Action;
import com.omegabook.fx.view.Choice;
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
 * Kết toán ngày (thay {@code DayClose_GUI}, cần "Xem quỹ tiền mặt"): danh sách phiếu, chi tiết là bản tóm tắt rõ ràng
 * với số phải nộp, chênh lệch các ca và lệch máy POS tô màu theo mức. "Xem số liệu ngày" xem trước một ngày bất kì;
 * "Kết toán ngày" (cần "Quản lý quỹ tiền mặt") chốt sổ và hỏi in phiếu.
 */
public final class DayCloseView extends ListDetailView<DayCloseDto, DayCloseDto> {

	private final FilterChip<String> store = new FilterChip<>("Cửa hàng", List.of(Choice.all("Tất cả cửa hàng")));
	private final DateRangeFilter dates = new DateRangeFilter("Ngày");
	private final Opener opener = new Opener();

	public DayCloseView() {
		StaffStyles.apply(this);
		setId("day-close-view");
		build();
		Tasks.call(() -> api().stores())
				.onSuccess(result -> store.setChoices(
						Staff.storeChoices(result, "Tất cả cửa hàng", Permission.CASH_VIEW)))
				.errorPrefix("Không tải được danh sách cửa hàng: ").start();
	}

	@Override
	protected String title() {
		return "Kết toán ngày";
	}

	@Override
	protected String subtitle() {
		return "Chốt sổ quỹ tiền mặt cuối ngày, đối soát máy POS";
	}

	@Override
	protected boolean textSearch() {
		return false;
	}

	@Override
	protected List<Filter> filters() {
		List<Filter> list = new ArrayList<>();
		if (Staff.canChoose(Permission.CASH_VIEW)) {
			list.add(store);
		}
		list.add(dates);
		return list;
	}

	@Override
	protected List<TableColumn<DayCloseDto, ?>> columns() {
		return List.of(Columns.text("Mã phiếu", DayCloseDto::dayCloseId, 110),
				Columns.date("Ngày", DayCloseDto::businessDate),
				Columns.text("Cửa hàng", d -> StaffParts.text(d.storeName()), 140),
				Columns.text("Người lập", d -> StaffParts.text(d.createdByName()), 140),
				Columns.money("Tiền mặt thu", d -> d.totals() == null ? null : d.totals().cashIn(), 120),
				Columns.money("Thu ATM", d -> d.totals() == null ? null : d.totals().atmIn(), 110),
				StaffParts.variance("Chênh lệch các ca", DayCloseDto::varianceTotal, 130),
				Columns.money("Tiền mặt phải nộp", DayCloseDto::cashToDeposit, 130),
				StaffParts.variance("Lệch máy POS", DayCloseDto::atmDifference, 120));
	}

	@Override
	protected PageResponse<DayCloseDto> search(ListQuery query, int page, int size) {
		DateRangeFilter.Range range = query.range(dates);
		return api().dayCloses(query.value(store), range.from(), range.to(), page, size);
	}

	@Override
	protected String idOf(DayCloseDto item) {
		return item.dayCloseId();
	}

	@Override
	protected DayCloseDto load(DayCloseDto item) {
		return api().dayClose(item.dayCloseId());
	}

	@Override
	protected String detailId(DayCloseDto value) {
		return value.dayCloseId();
	}

	@Override
	protected String detailTitle(DayCloseDto value) {
		return "Phiếu kết toán " + value.dayCloseId();
	}

	@Override
	protected double drawerWidth() {
		return 860;
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.DAY_CLOSE), "Chưa có phiếu kết toán",
				"Bấm \"Kết toán ngày\" sau khi mọi ca trong ngày đã kết.");
	}

	@Override
	protected Node detail(DayCloseDto d) {
		CashTotalsDto totals = d.totals();
		boolean clean = !StaffParts.hasVariance(d.varianceTotal()) && !StaffParts.hasVariance(d.atmDifference());
		VBox box = new VBox(
				StaffParts.hero(null, "Ngày " + Formats.date(d.businessDate()),
						new StatusBadge(clean ? "Khớp" : "Có chênh lệch", clean ? Tone.SUCCESS : Tone.WARNING),
						d.dayCloseId() + " · " + StaffParts.text(d.storeName()) + " · lập bởi "
								+ StaffParts.text(d.createdByName()) + " lúc " + Formats.dateTime(d.createdAt())),
				StaffParts.totalBar(
						StaffParts.total("day-deposit", "Tiền mặt phải nộp", Formats.money(d.cashToDeposit()),
								Tone.ACCENT),
						StaffParts.total("day-variance", "Chênh lệch các ca", StaffParts.varianceText(d.varianceTotal()),
								StaffParts.varianceTone(d.varianceTotal())),
						StaffParts.total("day-atm-difference", "Lệch máy POS", StaffParts.varianceText(d.atmDifference()),
								StaffParts.varianceTone(d.atmDifference()))));
		var grid = grid().field("Cửa hàng", d.storeName()).field("Ngày làm việc", Formats.date(d.businessDate()))
				.field("Người lập", StaffParts.text(d.createdByName()) + " lúc " + Formats.dateTime(d.createdAt()));
		if (totals != null) {
			grid.field("Số hoá đơn", Integer.toString(totals.billCount()))
					.field("Tiền mặt bán hàng", Formats.money(totals.cashSales()))
					.field("Tiền mặt đổi hàng", Formats.money(totals.cashExchange()))
					.field("ATM bán hàng", Formats.money(totals.atmSales()))
					.field("ATM đổi hàng", Formats.money(totals.atmExchange()))
					.field("Chuyển khoản PayOS", Formats.money(totals.payosSales()))
					.field("Ví MoMo", Formats.money(totals.momoSales()))
					.field("Đã nộp giữa ca", Formats.money(totals.drops()));
		}
		grid.field("Đối soát máy POS", Formats.money(d.atmSettlement()) + " ("
				+ StaffParts.varianceText(d.atmDifference()).toLowerCase() + " so với hệ thống)");
		if (d.note() != null && !d.note().isBlank()) {
			grid.wide("Ghi chú", d.note());
		}
		box.getChildren().addAll(StaffParts.section("Tóm tắt", grid),
				StaffParts.section("Các ca trong ngày", DayCloseDialog.sessionsTable(d.sessions())));
		box.getStyleClass().add("ob-doc");
		return StaffStyles.apply(box);
	}

	@Override
	protected List<Action<DayCloseDto>> actions() {
		return List.of(
				Action.<DayCloseDto>global("Xem số liệu ngày", Icons.CALENDAR, this::preview)
						.requires(Permission.CASH_VIEW),
				Action.<DayCloseDto>global("Kết toán ngày", Icons.SUCCESS, this::close).requires(Permission.CASH_MANAGE)
						.primary(),
				Action.<DayCloseDto>onItem("In phiếu", Icons.PRINT, DayCloseView::print));
	}

	private void preview() {
		opener.run(this, () -> api().stores(), stores -> DayCloseDialog.view(this, stores),
				"Không tải được danh sách cửa hàng: ");
	}

	private void close() {
		opener.run(this, () -> api().stores(), stores -> DayCloseDialog.close(this, stores).ifPresent(created -> {
			Toasts.success("Đã kết toán ngày " + Formats.date(created.businessDate()) + " (" + created.dayCloseId()
					+ ")");
			reloadFirstPage(created.dayCloseId());
			if (Dialogs.confirm(this, "In phiếu kết toán", "In phiếu kết toán ngày?", null, "In phiếu")) {
				print(created);
			}
		}), "Không tải được danh sách cửa hàng: ");
	}

	static void print(DayCloseDto dayClose) {
		Tasks.call(() -> {
			Path file = CashPdfWriter.write(dayClose);
			return BillPdfWriter.open(file) ? null : file;
		}).onSuccess(notOpened -> {
			if (notOpened != null) {
				Toasts.info("Đã lưu phiếu kết toán tại " + notOpened);
			}
		}).errorPrefix("Không thể xuất phiếu kết toán: ").start();
	}
}
