package ui;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.swing.JButton;

import com.omegabook.client.api.DocumentQuery;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.DocumentScreen;
import com.omegabook.client.swing.FormDialog;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.staff.LoginSessionDto;
import com.omegabook.common.enums.Permission;

/**
 * Phiên đăng nhập của nhân viên: cửa hàng, máy đăng nhập, cách kết thúc. Quản lý nhân viên đăng xuất từ xa một
 * phiên đang mở (máy kia gọi server lần kế tiếp thì về màn hình đăng nhập).
 */
public final class LoginSession_GUI extends DocumentScreen<LoginSessionDto> {

	private static final long serialVersionUID = 1L;

	/** Lọc: chỉ phiên đang đăng nhập. */
	public enum Filter {
		OPEN("Đang đăng nhập");

		private final String displayName;

		Filter(String displayName) {
			this.displayName = displayName;
		}

		public String displayName() {
			return displayName;
		}
	}

	private final JButton btn_end = Ui.button("Đăng xuất từ xa", "lock.svg");
	/** Phiên trên trang đang xem (không có API xem một phiên: chi tiết lấy từ danh sách). */
	private final transient Map<String, LoginSessionDto> page = new ConcurrentHashMap<>();

	public LoginSession_GUI() {
		btn_end.addActionListener(e -> end());
		build();
	}

	@Override
	protected String listTitle() {
		return "Danh sách phiên đăng nhập";
	}

	@Override
	protected Permission viewPermission() {
		return Permission.SHIFT_VIEW;
	}

	@Override
	protected String searchHint() {
		return "Mã nhân viên";
	}

	@Override
	protected Enum<?>[] statuses() {
		return Filter.values();
	}

	@Override
	protected String[] columns() {
		return new String[] { "Mã phiên", "Nhân viên", "Cửa hàng", "Đăng nhập lúc", "Kết thúc lúc", "Địa chỉ máy",
				"Trạng thái" };
	}

	@Override
	protected int[] columnWidths() {
		return new int[] { 150, 220, 150, 130, 130, 130, 200 };
	}

	@Override
	protected Object[] row(LoginSessionDto item) {
		return new Object[] { item.sessionId(), item.employeeId() + " - " + item.employeeName(),
				Ui.text(item.storeName()), Ui.format(item.startedAt()), Ui.format(item.endedAt()),
				Ui.text(item.clientAddress()), state(item) };
	}

	private static String state(LoginSessionDto item) {
		if (item.endedAt() == null) {
			return item.current() ? "Đang đăng nhập (phiên của bạn)" : "Đang đăng nhập";
		}
		return item.endReason() == null ? "Đã kết thúc" : Ui.label(item.endReason());
	}

	@Override
	protected String idOf(LoginSessionDto item) {
		return item.sessionId();
	}

	@Override
	protected PageResponse<LoginSessionDto> search(DocumentQuery query, int pageNumber, int size) {
		PageResponse<LoginSessionDto> result = api.loginSessions(query.storeId(), query.search(), query.from(),
				query.to(), query.status() == Filter.OPEN, pageNumber, size);
		page.clear();
		result.content().forEach(session -> page.put(session.sessionId(), session));
		return result;
	}

	@Override
	protected LoginSessionDto load(String id) {
		LoginSessionDto session = page.get(id);
		if (session == null) {
			throw new IllegalStateException("Phiên " + id + " không còn trong danh sách, vui lòng tải lại");
		}
		return session;
	}

	@Override
	protected String[] infoFields() {
		return new String[] { "Nhân viên", "Cửa hàng", "Đăng nhập lúc", "Địa chỉ máy", "Kết thúc lúc",
				"Cách kết thúc" };
	}

	@Override
	protected String[] detailColumns() {
		return new String[0];
	}

	@Override
	protected void showDetail(LoginSessionDto item) {
		info("Nhân viên", item.employeeId() + " - " + item.employeeName());
		info("Cửa hàng", item.storeName());
		info("Đăng nhập lúc", Ui.format(item.startedAt()));
		info("Địa chỉ máy", item.clientAddress());
		info("Kết thúc lúc", Ui.format(item.endedAt()));
		String reason = item.endReason() == null ? null : Ui.label(item.endReason());
		if (reason != null && item.endedByName() != null) {
			reason += " (" + item.endedByName() + ")";
		}
		info("Cách kết thúc", reason);
	}

	@Override
	protected List<JButton> actions() {
		return ClientContext.canAnywhere(Permission.EMPLOYEE_MANAGE) ? List.of(btn_end) : List.of();
	}

	@Override
	protected void updateActions(LoginSessionDto session) {
		boolean allowed = session != null && session.endedAt() == null && !session.current()
				&& (session.storeId() == null ? ClientContext.canAnywhere(Permission.EMPLOYEE_MANAGE)
						: canAt(Permission.EMPLOYEE_MANAGE, session.storeId()));
		btn_end.setEnabled(allowed);
	}

	private void end() {
		LoginSessionDto session = shown();
		if (session == null || !FormDialog.confirm(this, "Đăng xuất từ xa",
				"Đăng xuất phiên của " + session.employeeName() + " trên máy " + Ui.text(session.clientAddress())
						+ "?\nNhân viên đó sẽ phải đăng nhập lại.")) {
			return;
		}
		act(() -> api.endLoginSession(session.sessionId()), "Đã đăng xuất phiên " + session.sessionId(),
				"Không thể đăng xuất phiên: ");
	}
}
