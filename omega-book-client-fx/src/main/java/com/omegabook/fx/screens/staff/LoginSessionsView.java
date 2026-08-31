package com.omegabook.fx.screens.staff;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.staff.LoginSessionDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.StatusBadge;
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
 * Phiên đăng nhập (thay {@code LoginSession_GUI}, cần "Xem ca làm việc"): ai đăng nhập ở máy nào, lúc nào, kết thúc ra
 * sao. Người có "Quản lý nhân viên" tại cửa hàng của phiên đăng xuất từ xa được phiên đang mở của người khác.
 */
public final class LoginSessionsView extends ListDetailView<LoginSessionDto, LoginSessionDto> {

	enum State {
		ALL, OPEN;
	}

	private final FilterChip<String> store = new FilterChip<>("Cửa hàng", List.of(Choice.all("Tất cả cửa hàng")));
	private final FilterChip<State> state = new FilterChip<>("Trạng thái",
			List.of(new Choice<>("Tất cả", State.ALL), new Choice<>("Đang đăng nhập", State.OPEN)));
	private final DateRangeFilter dates = new DateRangeFilter("Ngày");

	public LoginSessionsView() {
		StaffStyles.apply(this);
		setId("login-sessions-view");
		build();
		Tasks.call(() -> api().stores())
				.onSuccess(result -> store.setChoices(
						Staff.storeChoices(result, "Tất cả cửa hàng", Permission.SHIFT_VIEW)))
				.errorPrefix("Không tải được danh sách cửa hàng: ").start();
	}

	/** Nhãn trạng thái cho cột (chữ qua {@code toString}). */
	record StateLabel(String text, Tone tone) {
		@Override
		public String toString() {
			return text;
		}
	}

	/** Trạng thái của phiên như cột "Trạng thái". */
	static String stateText(LoginSessionDto s) {
		if (s.endedAt() == null) {
			return s.current() ? "Đang đăng nhập (phiên của bạn)" : "Đang đăng nhập";
		}
		return s.endReason() == null ? "Đã kết thúc" : s.endReason().displayName();
	}

	static Tone stateTone(LoginSessionDto s) {
		if (s.endedAt() == null) {
			return s.current() ? Tone.ACCENT : Tone.SUCCESS;
		}
		return s.endReason() == null ? Tone.NEUTRAL : switch (s.endReason()) {
		case ENDED_BY_MANAGER, ACCOUNT_CHANGED -> Tone.WARNING;
		case REPLACED, EXPIRED -> Tone.INFO;
		default -> Tone.NEUTRAL;
		};
	}

	/** Đăng xuất từ xa được không (phiên mở, không phải phiên này, có "Quản lý nhân viên" tại cửa hàng). */
	static boolean canEnd(LoginSessionDto s) {
		return s != null && s.endedAt() == null && !s.current()
				&& ClientContext.canAt(Permission.EMPLOYEE_MANAGE, s.storeId());
	}

	@Override
	protected String title() {
		return "Phiên đăng nhập";
	}

	@Override
	protected String subtitle() {
		return "Ai đang đăng nhập ở máy nào; đăng xuất từ xa máy bị bỏ quên";
	}

	@Override
	protected String searchHint() {
		return "Mã nhân viên";
	}

	@Override
	protected List<Filter> filters() {
		List<Filter> list = new ArrayList<>();
		if (Staff.canChoose(Permission.SHIFT_VIEW)) {
			list.add(store);
		}
		list.add(state);
		list.add(dates);
		return list;
	}

	@Override
	protected List<TableColumn<LoginSessionDto, ?>> columns() {
		return List.of(Columns.text("Mã phiên", LoginSessionDto::sessionId, 110),
				Columns.text("Nhân viên", s -> AuditView.person(s.employeeId(), s.employeeName()), 200),
				Columns.text("Cửa hàng", s -> StaffParts.text(s.storeName()), 140),
				Columns.dateTime("Đăng nhập lúc", LoginSessionDto::startedAt),
				Columns.dateTime("Kết thúc lúc", LoginSessionDto::endedAt),
				Columns.text("Địa chỉ máy", s -> StaffParts.text(s.clientAddress()), 130),
				Columns.text("Phiên bản máy", LoginSessionsView::clientText, 150),
				Columns.badge("Trạng thái", s -> new StateLabel(stateText(s), stateTone(s)), StateLabel::tone, 220));
	}

	@Override
	protected PageResponse<LoginSessionDto> search(ListQuery query, int page, int size) {
		DateRangeFilter.Range range = query.range(dates);
		String text = query.text();
		return api().loginSessions(query.value(store), text == null || text.isBlank() ? null : text.trim().toUpperCase(),
				range.from(), range.to(), query.value(state) == State.OPEN, page, size);
	}

	@Override
	protected String idOf(LoginSessionDto item) {
		return item.sessionId();
	}

	@Override
	protected LoginSessionDto load(LoginSessionDto item) {
		return item;
	}

	@Override
	protected String detailId(LoginSessionDto value) {
		return value.sessionId();
	}

	@Override
	protected String detailTitle(LoginSessionDto value) {
		return "Phiên " + value.sessionId();
	}

	@Override
	protected Node detail(LoginSessionDto s) {
		VBox box = new VBox(
				StaffParts.hero(StaffParts.avatar(s.employeeName(), s.endedAt() == null, true),
						StaffParts.text(s.employeeName()), new StatusBadge(stateText(s), stateTone(s)),
						s.employeeId() + " · " + StaffParts.text(s.storeName())),
				grid().field("Mã phiên", s.sessionId()).field("Nhân viên", AuditView.person(s.employeeId(), s.employeeName()))
						.field("Cửa hàng", s.storeName()).field("Địa chỉ máy", s.clientAddress())
						.field("Phiên bản máy", clientText(s))
						.field("Đăng nhập lúc", Formats.dateTime(s.startedAt()))
						.field("Kết thúc lúc", s.endedAt() == null ? "—" : Formats.dateTime(s.endedAt()))
						.field("Cách kết thúc", s.endReason() == null ? "—" : s.endReason().displayName())
						.field("Người đăng xuất hộ", s.endedByName() == null ? "—" : s.endedByName()));
		if (s.current()) {
			box.getChildren().add(StaffParts.callout(Icons.INFO,
					"Đây là phiên bạn đang dùng; muốn kết thúc hãy đăng xuất ở menu tài khoản.", Tone.INFO));
		}
		box.getStyleClass().add("ob-doc");
		return StaffStyles.apply(box);
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.LOGIN_SESSIONS), "Chưa có phiên đăng nhập nào", null);
	}

	@Override
	protected List<Action<LoginSessionDto>> actions() {
		return List.of(Action.<LoginSessionDto>onItem("Đăng xuất từ xa", Icons.LOGOUT, this::end)
				.requires(Permission.EMPLOYEE_MANAGE).visibleWhen(s -> s.endedAt() == null)
				.enabledWhen(LoginSessionsView::canEnd,
						"Chỉ đăng xuất được phiên đang mở của người khác, tại cửa hàng bạn có quyền \"Quản lý nhân viên\"")
				.danger());
	}

	private void end(LoginSessionDto s) {
		if (!Dialogs.confirmDanger(this, "Đăng xuất từ xa",
				"Đăng xuất phiên của " + s.employeeName() + " trên máy " + StaffParts.text(s.clientAddress()) + "?",
				"Nhân viên đó sẽ phải đăng nhập lại.", "Đăng xuất")) {
			return;
		}
		act(() -> api().endLoginSession(s.sessionId()), "Đã đăng xuất phiên " + s.sessionId(),
				"Không đăng xuất được: ");
	}

	/** Ứng dụng, phiên bản, nền tảng của máy lúc đăng nhập (phiên trước khi có tính năng cập nhật: trống). */
	static String clientText(LoginSessionDto s) {
		if (s.clientApp() == null && s.clientVersion() == null) {
			return "";
		}
		String app = s.clientApp() == null ? "" : switch (s.clientApp()) {
		case "fx" -> "JavaFX";
		case "swing" -> "Swing";
		default -> s.clientApp();
		};
		String platform = s.clientPlatform() == null ? ""
				: com.omegabook.common.release.ReleasePlatform.fromId(s.clientPlatform())
						.map(com.omegabook.common.release.ReleasePlatform::displayName).orElse(s.clientPlatform());
		StringBuilder text = new StringBuilder(app);
		if (s.clientVersion() != null) {
			text.append(text.isEmpty() ? "" : " ").append(s.clientVersion());
		}
		if (!platform.isEmpty()) {
			text.append(" · ").append(platform);
		}
		return text.toString();
	}
}
