package ui;

import java.awt.BorderLayout;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.table.DefaultTableModel;

import com.omegabook.client.api.DocumentQuery;
import com.omegabook.client.print.Money;
import com.omegabook.client.swing.DocumentScreen;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.LegacyAccountingDto;
import com.omegabook.common.dto.cash.LegacyCashCountDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.Permission;

/**
 * Phiếu kiểm tiền ({@code KTI…}) và phiếu kết toán ({@code KTO…}) của hệ thống cũ, chỉ xem. Phiếu cũ không gắn
 * cửa hàng nên không lọc theo cửa hàng.
 */
public final class LegacyCash_GUI extends JPanel {

	private static final long serialVersionUID = 1L;
	private static final String[] COUNT_COLUMNS = { "Mệnh giá", "Số tờ", "Thành tiền" };
	private static final int[] COUNT_RIGHT = { 0, 1, 2 };

	public LegacyCash_GUI() {
		super(new BorderLayout(0, 4));
		JLabel note = new JLabel("Phiếu của hệ thống cũ (trước khi có ca thu ngân), chỉ xem. Chênh lệch theo cách "
				+ "tính cũ: trừ cố định 1.765.000đ tiền lẻ đầu ca.");
		note.setBorder(BorderFactory.createEmptyBorder(6, 8, 0, 8));
		add(note, BorderLayout.NORTH);
		JTabbedPane tabs = new JTabbedPane();
		tabs.addTab("Phiếu kiểm tiền", new CashCounts());
		tabs.addTab("Phiếu kết toán", new AccountingVouchers());
		add(tabs, BorderLayout.CENTER);
	}

	private static void fillCounts(DefaultTableModel model, List<CashCountLine> lines) {
		for (CashCountLine line : lines) {
			model.addRow(new Object[] { Money.vnd(line.denomination()), line.quantity(), Money.vnd(line.amount()) });
		}
	}

	private static String period(java.time.LocalDateTime from, java.time.LocalDateTime to) {
		return Ui.format(from) + " - " + Ui.format(to);
	}

	/** Danh sách chung: chỉ lọc theo khoảng ngày. */
	private abstract static class LegacyScreen<T> extends DocumentScreen<T> {

		private static final long serialVersionUID = 1L;

		@Override
		protected Permission viewPermission() {
			return Permission.CASH_VIEW;
		}

		@Override
		protected boolean textSearch() {
			return false;
		}

		@Override
		protected boolean canChooseStore() {
			return false;
		}

		@Override
		protected String[] detailColumns() {
			return COUNT_COLUMNS;
		}

		@Override
		protected int[] rightAlignedDetailColumns() {
			return COUNT_RIGHT;
		}
	}

	private static final class CashCounts extends LegacyScreen<LegacyCashCountDto> {

		private static final long serialVersionUID = 1L;

		CashCounts() {
			build();
		}

		@Override
		protected String listTitle() {
			return "Phiếu kiểm tiền";
		}

		@Override
		protected String[] columns() {
			return new String[] { "Mã phiếu", "Bắt đầu", "Kết thúc", "Người kiểm", "Người đồng kiểm", "Tổng tiền",
					"Chênh lệch (cách tính cũ)" };
		}

		@Override
		protected int[] rightAlignedColumns() {
			return new int[] { 5, 6 };
		}

		@Override
		protected Object[] row(LegacyCashCountDto item) {
			return new Object[] { item.sheetId(), Ui.format(item.startedAt()), Ui.format(item.endedAt()),
					Ui.text(item.counterName()), Ui.text(item.witnessName()), Money.vnd(item.total()),
					Money.vnd(item.difference()) };
		}

		@Override
		protected String idOf(LegacyCashCountDto item) {
			return item.sheetId();
		}

		@Override
		protected PageResponse<LegacyCashCountDto> search(DocumentQuery query, int page, int size) {
			return api.legacyCashCounts(query.from(), query.to(), page, size);
		}

		@Override
		protected LegacyCashCountDto load(String id) {
			return api.legacyCashCount(id);
		}

		@Override
		protected String[] infoFields() {
			return new String[] { "Thời gian", "Tổng tiền", "Người kiểm", "Người đồng kiểm",
					"Chênh lệch (cách tính cũ)" };
		}

		@Override
		protected void showDetail(LegacyCashCountDto item) {
			info("Thời gian", period(item.startedAt(), item.endedAt()));
			info("Tổng tiền", Money.vnd(item.total()));
			info("Người kiểm", item.counterName());
			info("Người đồng kiểm", item.witnessName());
			info("Chênh lệch (cách tính cũ)", Money.vnd(item.difference()));
			fillCounts(detailModel(), item.counts());
		}
	}

	private static final class AccountingVouchers extends LegacyScreen<LegacyAccountingDto> {

		private static final long serialVersionUID = 1L;

		AccountingVouchers() {
			build();
		}

		@Override
		protected String listTitle() {
			return "Phiếu kết toán";
		}

		@Override
		protected String[] columns() {
			return new String[] { "Mã phiếu", "Bắt đầu", "Kết thúc", "Số hoá đơn", "Doanh thu", "Thanh toán ATM",
					"Tiền rút", "Chênh lệch (cách tính cũ)" };
		}

		@Override
		protected int[] rightAlignedColumns() {
			return new int[] { 3, 4, 5, 6, 7 };
		}

		@Override
		protected Object[] row(LegacyAccountingDto item) {
			return new Object[] { item.voucherId(), Ui.format(item.startedAt()), Ui.format(item.endedAt()),
					item.billCount(), Money.vnd(item.sale()), Money.vnd(item.payViaAtm()), Money.vnd(item.withdraw()),
					Money.vnd(item.difference()) };
		}

		@Override
		protected String idOf(LegacyAccountingDto item) {
			return item.voucherId();
		}

		@Override
		protected PageResponse<LegacyAccountingDto> search(DocumentQuery query, int page, int size) {
			return api.legacyAccountingVouchers(query.from(), query.to(), page, size);
		}

		@Override
		protected LegacyAccountingDto load(String id) {
			return api.legacyAccountingVoucher(id);
		}

		@Override
		protected String[] infoFields() {
			return new String[] { "Thời gian", "Số hoá đơn", "Doanh thu", "Thanh toán ATM", "Tiền rút (cách tính cũ)",
					"Chênh lệch (cách tính cũ)", "Phiếu kiểm tiền", "Người kiểm, đồng kiểm" };
		}

		@Override
		protected void showDetail(LegacyAccountingDto item) {
			info("Thời gian", period(item.startedAt(), item.endedAt()));
			info("Số hoá đơn", Integer.toString(item.billCount()));
			info("Doanh thu", Money.vnd(item.sale()));
			info("Thanh toán ATM", Money.vnd(item.payViaAtm()));
			info("Tiền rút (cách tính cũ)", Money.vnd(item.withdraw()));
			info("Chênh lệch (cách tính cũ)", Money.vnd(item.difference()));
			LegacyCashCountDto count = item.cashCount();
			if (count != null) {
				info("Phiếu kiểm tiền", count.sheetId() + ", tổng " + Money.vnd(count.total()));
				info("Người kiểm, đồng kiểm", Ui.text(count.counterName()) + ", " + Ui.text(count.witnessName()));
				fillCounts(detailModel(), count.counts());
			} else {
				info("Phiếu kiểm tiền", "Không có");
			}
		}
	}
}
