package com.omegabook.fx.screens.cash;

import java.time.LocalDateTime;
import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.LegacyAccountingDto;
import com.omegabook.common.dto.cash.LegacyCashCountDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.fx.screens.staff.StaffParts;
import com.omegabook.fx.screens.staff.StaffStyles;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.DateRangeFilter;
import com.omegabook.fx.view.Filter;
import com.omegabook.fx.view.ListDetailView;
import com.omegabook.fx.view.ListQuery;

import javafx.scene.Node;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Phiếu của hệ thống cũ (thay {@code LegacyCash_GUI}, chỉ xem): hai thẻ Phiếu kiểm tiền và Phiếu kết toán, lọc theo
 * khoảng ngày, chi tiết có bảng mệnh giá.
 */
public final class LegacyCashView extends BorderPane {

	static final String NOTE = "Phiếu của hệ thống cũ (trước khi có ca thu ngân), chỉ xem. Chênh lệch theo cách tính "
			+ "cũ: trừ cố định 1.765.000đ tiền lẻ đầu ca.";

	public LegacyCashView() {
		StaffStyles.apply(this);
		setId("legacy-cash-view");
		TabPane tabs = new TabPane();
		tabs.setId("legacy-tabs");
		tabs.getStyleClass().add("ob-tabs");
		tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
		Tab counts = new Tab("Phiếu kiểm tiền", new CashCounts());
		counts.setId("tab-counts");
		Tab vouchers = new Tab("Phiếu kết toán");
		vouchers.setId("tab-vouchers");
		tabs.getSelectionModel().selectedItemProperty().addListener((obs, old, tab) -> {
			if (tab == vouchers && vouchers.getContent() == null) {
				vouchers.setContent(new Vouchers());
			}
		});
		tabs.getTabs().addAll(counts, vouchers);
		VBox.setVgrow(tabs, Priority.ALWAYS);
		VBox page = new VBox(Ui.SPACE_2, StaffParts.callout(Icons.INFO, NOTE, Tone.INFO), tabs);
		page.setPadding(new javafx.geometry.Insets(Ui.SPACE_3, Ui.SPACE_4, 0, Ui.SPACE_4));
		setCenter(page);
	}

	static String period(LocalDateTime from, LocalDateTime to) {
		return Formats.dateTime(from) + " - " + Formats.dateTime(to);
	}

	static Node countsTable(List<CashCountLine> lines) {
		List<TableColumn<CashCountLine, ?>> columns = List.of(
				Columns.formatted("Mệnh giá", CashCountLine::denomination, v -> Formats.money(v.doubleValue()), 120),
				Columns.integer("Số tờ", CashCountLine::quantity, 80),
				Columns.money("Thành tiền", CashCountLine::amount, 140));
		return StaffParts.table("legacy-counts", lines == null ? List.of() : lines, columns, 12);
	}

	static Node countSection(LegacyCashCountDto count) {
		if (count == null) {
			return StaffParts.note("Phiếu kiểm tiền: Không có");
		}
		return StaffParts.section("Theo mệnh giá", countsTable(count.counts()));
	}

	/** Thẻ phiếu kiểm tiền. */
	static final class CashCounts extends ListDetailView<LegacyCashCountDto, LegacyCashCountDto> {
		private final DateRangeFilter dates = new DateRangeFilter("Ngày");

		CashCounts() {
			setId("legacy-counts-view");
			build();
		}

		@Override
		protected String title() {
			return "Phiếu kiểm tiền";
		}

		@Override
		protected boolean textSearch() {
			return false;
		}

		@Override
		protected List<Filter> filters() {
			return List.of(dates);
		}

		@Override
		protected List<TableColumn<LegacyCashCountDto, ?>> columns() {
			return List.of(Columns.text("Mã phiếu", LegacyCashCountDto::sheetId, 110),
					Columns.dateTime("Bắt đầu", LegacyCashCountDto::startedAt),
					Columns.dateTime("Kết thúc", LegacyCashCountDto::endedAt),
					Columns.text("Người kiểm", c -> StaffParts.text(c.counterName()), 150),
					Columns.text("Người đồng kiểm", c -> StaffParts.text(c.witnessName()), 150),
					Columns.money("Tổng tiền", LegacyCashCountDto::total, 130),
					Columns.money("Chênh lệch (cách tính cũ)", LegacyCashCountDto::difference, 170));
		}

		@Override
		protected PageResponse<LegacyCashCountDto> search(ListQuery query, int page, int size) {
			DateRangeFilter.Range range = query.range(dates);
			return api().legacyCashCounts(range.from(), range.to(), page, size);
		}

		@Override
		protected String idOf(LegacyCashCountDto item) {
			return item.sheetId();
		}

		@Override
		protected LegacyCashCountDto load(LegacyCashCountDto item) {
			return api().legacyCashCount(item.sheetId());
		}

		@Override
		protected String detailId(LegacyCashCountDto value) {
			return value.sheetId();
		}

		@Override
		protected String detailTitle(LegacyCashCountDto value) {
			return "Phiếu kiểm tiền " + value.sheetId();
		}

		@Override
		protected EmptyState emptyState() {
			return new EmptyState(Icons.EMPTY, "Không có phiếu kiểm tiền", null);
		}

		@Override
		protected Node detail(LegacyCashCountDto c) {
			VBox box = new VBox(
					StaffParts.hero(null, "Phiếu " + c.sheetId(), new StatusBadge("Hệ thống cũ", Tone.NEUTRAL),
							period(c.startedAt(), c.endedAt())),
					StaffParts.totalBar(StaffParts.total("legacy-total", "Tổng tiền", Formats.money(c.total()),
							Tone.ACCENT),
							StaffParts.total("legacy-difference", "Chênh lệch (cách tính cũ)",
									Formats.money(c.difference()), Tone.NEUTRAL)),
					grid().field("Thời gian", period(c.startedAt(), c.endedAt()))
							.field("Tổng tiền", Formats.money(c.total())).field("Người kiểm", c.counterName())
							.field("Người đồng kiểm", c.witnessName())
							.field("Chênh lệch (cách tính cũ)", Formats.money(c.difference())),
					countSection(c));
			box.getStyleClass().add("ob-doc");
			return StaffStyles.apply(box);
		}
	}

	/** Thẻ phiếu kết toán. */
	static final class Vouchers extends ListDetailView<LegacyAccountingDto, LegacyAccountingDto> {
		private final DateRangeFilter dates = new DateRangeFilter("Ngày");

		Vouchers() {
			setId("legacy-vouchers-view");
			build();
		}

		@Override
		protected String title() {
			return "Phiếu kết toán";
		}

		@Override
		protected boolean textSearch() {
			return false;
		}

		@Override
		protected List<Filter> filters() {
			return List.of(dates);
		}

		@Override
		protected List<TableColumn<LegacyAccountingDto, ?>> columns() {
			return List.of(Columns.text("Mã phiếu", LegacyAccountingDto::voucherId, 110),
					Columns.dateTime("Bắt đầu", LegacyAccountingDto::startedAt),
					Columns.dateTime("Kết thúc", LegacyAccountingDto::endedAt),
					Columns.integer("Số hoá đơn", LegacyAccountingDto::billCount, 90),
					Columns.money("Doanh thu", LegacyAccountingDto::sale, 130),
					Columns.money("Thanh toán ATM", LegacyAccountingDto::payViaAtm, 130),
					Columns.money("Tiền rút", LegacyAccountingDto::withdraw, 120),
					Columns.money("Chênh lệch (cách tính cũ)", LegacyAccountingDto::difference, 170));
		}

		@Override
		protected PageResponse<LegacyAccountingDto> search(ListQuery query, int page, int size) {
			DateRangeFilter.Range range = query.range(dates);
			return api().legacyAccountingVouchers(range.from(), range.to(), page, size);
		}

		@Override
		protected String idOf(LegacyAccountingDto item) {
			return item.voucherId();
		}

		@Override
		protected LegacyAccountingDto load(LegacyAccountingDto item) {
			return api().legacyAccountingVoucher(item.voucherId());
		}

		@Override
		protected String detailId(LegacyAccountingDto value) {
			return value.voucherId();
		}

		@Override
		protected String detailTitle(LegacyAccountingDto value) {
			return "Phiếu kết toán " + value.voucherId();
		}

		@Override
		protected EmptyState emptyState() {
			return new EmptyState(Icons.EMPTY, "Không có phiếu kết toán", null);
		}

		@Override
		protected Node detail(LegacyAccountingDto v) {
			LegacyCashCountDto count = v.cashCount();
			var grid = grid().field("Thời gian", period(v.startedAt(), v.endedAt()))
					.field("Số hoá đơn", Integer.toString(v.billCount())).field("Doanh thu", Formats.money(v.sale()))
					.field("Thanh toán ATM", Formats.money(v.payViaAtm()))
					.field("Tiền rút (cách tính cũ)", Formats.money(v.withdraw()))
					.field("Chênh lệch (cách tính cũ)", Formats.money(v.difference()));
			if (count != null) {
				grid.field("Phiếu kiểm tiền", count.sheetId() + ", tổng " + Formats.money(count.total()))
						.field("Người kiểm, đồng kiểm",
								StaffParts.text(count.counterName()) + ", " + StaffParts.text(count.witnessName()));
			} else {
				grid.field("Phiếu kiểm tiền", "Không có");
			}
			VBox box = new VBox(
					StaffParts.hero(null, "Phiếu " + v.voucherId(), new StatusBadge("Hệ thống cũ", Tone.NEUTRAL),
							period(v.startedAt(), v.endedAt())),
					StaffParts.totalBar(StaffParts.total("legacy-sale", "Doanh thu", Formats.money(v.sale()), Tone.ACCENT),
							StaffParts.total("legacy-atm", "Thanh toán ATM", Formats.money(v.payViaAtm()), Tone.NEUTRAL),
							StaffParts.total("legacy-difference", "Chênh lệch (cách tính cũ)",
									Formats.money(v.difference()), Tone.NEUTRAL)),
					grid);
			if (count != null) {
				box.getChildren().add(countSection(count));
			}
			box.getStyleClass().add("ob-doc");
			return StaffStyles.apply(box);
		}
	}
}
