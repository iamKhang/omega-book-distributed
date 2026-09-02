package ui;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import javax.swing.JButton;

import com.omegabook.client.api.DocumentQuery;
import com.omegabook.client.print.Money;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.ListDetailScreen;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.CashDropDto;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CashSessionSummaryDto;
import com.omegabook.common.dto.cash.CashTotalsDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.CashSessionStatus;
import com.omegabook.common.enums.Permission;

/**
 * Ca thu ngân của các cửa hàng: tiền đầu ca, nộp giữa ca, kết ca, chênh lệch. Quản lý xác nhận chênh lệch vượt
 * ngưỡng, kết ca hộ; người trong ca hoặc quản lý ghi lí do chênh lệch.
 */
public final class CashSession_GUI extends ListDetailScreen<CashSessionSummaryDto, CashSessionDto> {

	private static final long serialVersionUID = 1L;

	/** Lọc danh sách ca: theo trạng thái, hoặc chỉ ca đang chờ quản lý xác nhận chênh lệch. */
	public enum Filter {
		OPEN("Đang mở"), CLOSED("Đã kết ca"), PENDING_REVIEW("Chờ quản lý xác nhận");

		private final String displayName;

		Filter(String displayName) {
			this.displayName = displayName;
		}

		public String displayName() {
			return displayName;
		}
	}

	private final JButton btn_explain = Ui.button("Giải trình chênh lệch", "update.svg");
	private final JButton btn_review = Ui.button("Xác nhận chênh lệch", "check.svg");
	private final JButton btn_close = Ui.button("Kết ca hộ", "lock.svg");
	private final JButton btn_print = Ui.button("In phiếu", null);

	public CashSession_GUI() {
		btn_explain.addActionListener(e -> explain());
		btn_review.addActionListener(e -> review());
		btn_close.addActionListener(e -> closeSession());
		btn_print.addActionListener(e -> {
			if (shown() != null) {
				CashDialogs.print(shown());
			}
		});
		build();
	}

	@Override
	protected String listTitle() {
		return "Danh sách ca thu ngân";
	}

	@Override
	protected Permission viewPermission() {
		return Permission.CASH_VIEW;
	}

	@Override
	protected boolean textSearch() {
		return false;
	}

	@Override
	protected Enum<?>[] statuses() {
		return Filter.values();
	}

	@Override
	protected String[] columns() {
		return new String[] { "Mã ca", "Ngày", "Cửa hàng", "Quầy", "Trạng thái", "Người mở ca", "Mở lúc", "Kết lúc",
				"Tiền đếm", "Chênh lệch", "Xử lí chênh lệch" };
	}

	@Override
	protected int[] rightAlignedColumns() {
		return new int[] { 8, 9 };
	}

	@Override
	protected int[] columnWidths() {
		return new int[] { 140, 90, 150, 90, 90, 160, 120, 120, 120, 130, 150 };
	}

	@Override
	protected Object[] row(CashSessionSummaryDto item) {
		return new Object[] { item.sessionId(), Ui.format(item.businessDate()), item.storeName(), item.registerName(),
				Ui.label(item.status()), item.openedByName(), Ui.format(item.openedAt()), Ui.format(item.closedAt()),
				CashDialogs.money(item.counted()), CashDialogs.varianceText(item.variance()), handling(item) };
	}

	static String handling(CashSessionSummaryDto item) {
		if (item.status() == CashSessionStatus.OPEN || item.variance() == null || Math.abs(item.variance()) < 0.5) {
			return "";
		}
		if (!item.explained()) {
			return "Chưa giải trình";
		}
		if (item.needsReview() && !item.reviewed()) {
			return "Chờ quản lý xác nhận";
		}
		return item.needsReview() ? "Quản lý đã xác nhận" : "Đã giải trình";
	}

	@Override
	protected String idOf(CashSessionSummaryDto item) {
		return item.sessionId();
	}

	@Override
	protected String detailId(CashSessionDto document) {
		return document.sessionId();
	}

	@Override
	protected PageResponse<CashSessionSummaryDto> search(DocumentQuery query, int page, int size) {
		Filter filter = (Filter) query.status();
		CashSessionStatus status = filter == Filter.OPEN ? CashSessionStatus.OPEN
				: filter == Filter.CLOSED ? CashSessionStatus.CLOSED : null;
		return api.cashSessions(query.storeId(), null, status, filter == Filter.PENDING_REVIEW, query.from(),
				query.to(), page, size);
	}

	@Override
	protected CashSessionDto load(String id) {
		return api.cashSession(id);
	}

	@Override
	protected String[] infoFields() {
		return new String[] { "Cửa hàng, quầy", "Trạng thái", "Mở ca", "Tiền đầu ca", "Kết ca", "Người đồng kiểm",
				"Tiền mặt bán hàng", "Tiền mặt đổi hàng", "Thu ATM", "Đã nộp giữa ca", "Tiền phải có",
				"Tiền đếm được", "Chênh lệch", "Để lại / nộp", "Lí do chênh lệch", "Quản lý xác nhận" };
	}

	@Override
	protected String[] detailColumns() {
		return new String[] { "Bước", "Thời gian", "Người thực hiện", "Người xác nhận", "Số tiền", "Theo mệnh giá",
				"Ghi chú" };
	}

	@Override
	protected int[] rightAlignedDetailColumns() {
		return new int[] { 4 };
	}

	@Override
	protected int[] detailColumnWidths() {
		return new int[] { 150, 120, 160, 160, 120, 380, 220 };
	}

	@Override
	protected void showDetail(CashSessionDto session) {
		info("Cửa hàng, quầy", session.storeName() + " - " + session.registerName());
		info("Trạng thái", Ui.label(session.status()) + " (ngày " + Ui.format(session.businessDate()) + ")");
		info("Mở ca", session.openedByName() + " lúc " + Ui.format(session.openedAt()));
		String opening = Money.vnd(session.openingCounted());
		if (session.openingExpected() != null
				&& Math.abs(session.openingCounted() - session.openingExpected()) >= 0.5) {
			opening += " (ca trước để lại " + Money.vnd(session.openingExpected()) + ")";
		}
		info("Tiền đầu ca", opening);
		if (session.closedAt() != null) {
			info("Kết ca", Ui.text(session.closedByName()) + " lúc " + Ui.format(session.closedAt())
					+ (session.closedOnBehalf() ? " (kết hộ)" : ""));
			info("Người đồng kiểm", session.witnessName());
		}
		CashTotalsDto totals = session.totals();
		if (totals != null) {
			info("Tiền mặt bán hàng", Money.vnd(totals.cashSales()) + " (" + totals.billCount() + " hoá đơn)");
			info("Tiền mặt đổi hàng", Money.vnd(totals.cashExchange()));
			info("Thu ATM", Money.vnd(totals.atmIn()));
			if (totals.gatewayIn() != 0) {
				info("Chuyển khoản PayOS (không vào két)", Money.vnd(totals.payosSales()));
				info("Ví MoMo (không vào két)", Money.vnd(totals.momoSales()));
			}
			info("Đã nộp giữa ca", Money.vnd(totals.drops()));
		}
		info("Tiền phải có", CashDialogs.money(session.expected()));
		info("Tiền đếm được", CashDialogs.money(session.counted()));
		info("Chênh lệch", CashDialogs.varianceText(session.variance()));
		if (session.keptFloat() != null) {
			info("Để lại / nộp", Money.vnd(session.keptFloat()) + " / " + CashDialogs.money(session.handedOver()));
		}
		info("Lí do chênh lệch", session.explanation());
		if (session.reviewedByName() != null) {
			info("Quản lý xác nhận", session.reviewedByName() + " lúc " + Ui.format(session.reviewedAt()) + ": "
					+ Ui.text(session.reviewNote()));
		} else if (session.needsReview()) {
			info("Quản lý xác nhận", "Chờ quản lý xác nhận (chênh lệch vượt ngưỡng)");
		}

		detailModel().addRow(new Object[] { "Mở ca", Ui.format(session.openedAt()), session.openedByName(), "",
				Money.vnd(session.openingCounted()), counts(session.openingCounts()), Ui.text(session.openingNote()) });
		for (CashDropDto drop : session.drops()) {
			detailModel().addRow(new Object[] { "Nộp tiền " + drop.dropId(), Ui.format(drop.createdAt()),
					drop.createdByName(), drop.approvedByName(), Money.vnd(drop.amount()), counts(drop.counts()),
					Ui.text(drop.note()) });
		}
		if (session.closedAt() != null) {
			detailModel().addRow(new Object[] { session.closedOnBehalf() ? "Kết ca (kết hộ)" : "Kết ca",
					Ui.format(session.closedAt()), session.closedByName(), session.witnessName(),
					CashDialogs.money(session.counted()), counts(session.closingCounts()),
					Ui.text(session.closingNote()) });
		}
	}

	private static String counts(List<CashCountLine> lines) {
		return lines.stream()
				.map(line -> String.format(Locale.of("vi", "VN"), "%,d×%d", line.denomination(), line.quantity()))
				.collect(Collectors.joining(", "));
	}

	@Override
	protected List<JButton> actions() {
		return List.of(btn_explain, btn_review, btn_close, btn_print);
	}

	@Override
	protected void updateActions(CashSessionDto session) {
		boolean manage = session != null && canAt(Permission.CASH_MANAGE, session.storeId());
		boolean closed = session != null && session.status() == CashSessionStatus.CLOSED;
		boolean open = session != null && session.status() == CashSessionStatus.OPEN;
		boolean variance = closed && CashDialogs.hasVariance(session);
		btn_explain.setEnabled(variance && (manage || participant(session)));
		btn_explain.setText(session != null && session.explanation() != null ? "Sửa giải trình" : "Giải trình chênh lệch");
		boolean pendingReview = closed && session.needsReview() && session.reviewedByName() == null;
		btn_review.setEnabled(pendingReview && manage && session.explanation() != null && !isMe(session.openedById()));
		btn_review.setToolTipText(pendingReview && session.explanation() == null
				? "Cần ghi lí do chênh lệch trước khi quản lý xác nhận"
				: null);
		btn_close.setEnabled(open && (manage || isMe(session.openedById())));
		btn_close.setText(open && isMe(session.openedById()) ? "Kết ca" : "Kết ca hộ");
		btn_print.setEnabled(session != null);
	}

	private static boolean participant(CashSessionDto session) {
		return isMe(session.openedById()) || isMe(session.closedById()) || isMe(session.witnessId());
	}

	private static boolean isMe(String employeeId) {
		return employeeId != null && employeeId.equals(ClientContext.employee().employeeId());
	}

	private void explain() {
		CashSessionDto session = shown();
		if (session == null) {
			return;
		}
		showResult(CashDialogs.explain(this, session), "Đã ghi lí do chênh lệch");
	}

	private void review() {
		CashSessionDto session = shown();
		if (session == null) {
			return;
		}
		showResult(CashDialogs.review(this, session), "Đã xác nhận chênh lệch của ca " + session.sessionId());
	}

	private void closeSession() {
		CashSessionDto session = shown();
		if (session == null) {
			return;
		}
		CashDialogs.close(this, CashDialogs.SessionRef.of(session), closed -> showResult(closed, null));
	}

	private void showResult(CashSessionDto session, String message) {
		if (session == null) {
			return;
		}
		if (message != null) {
			com.omegabook.client.swing.Toasts.success(message);
		}
		display(session);
		reload(session.sessionId());
	}
}
