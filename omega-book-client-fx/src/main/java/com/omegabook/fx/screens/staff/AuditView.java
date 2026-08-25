package com.omegabook.fx.screens.staff;

import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.staff.AccessAuditDto;
import com.omegabook.common.enums.AccessAuditAction;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.DateRangeFilter;
import com.omegabook.fx.view.Filter;
import com.omegabook.fx.view.FilterChip;
import com.omegabook.fx.view.ListDetailView;
import com.omegabook.fx.view.ListQuery;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.layout.VBox;

/**
 * Nhật ký phân quyền (thẻ thứ hai của màn hình Vai trò và quyền, cần "Quản lý vai trò"): ai đổi gì, lúc nào. Ô tìm
 * là mã nhân viên (người thực hiện hoặc người bị thay đổi), lọc theo hành động và khoảng ngày.
 */
final class AuditView extends ListDetailView<AccessAuditDto, AccessAuditDto> {

	private final FilterChip<AccessAuditAction> action = FilterChip.ofEnum("Hành động", AccessAuditAction.values());
	private final DateRangeFilter dates = new DateRangeFilter("Thời gian");

	AuditView() {
		StaffStyles.apply(this);
		setId("audit-view");
		build();
	}

	/** Người thực hiện; "(hệ thống)" cho bản ghi tự sinh (gán Quản trị lần đầu). */
	static String actor(AccessAuditDto audit) {
		if (audit.actorId() == null) {
			return "(hệ thống)";
		}
		return audit.actorId() + (audit.actorName() == null ? "" : " - " + audit.actorName());
	}

	static String person(String id, String name) {
		if (id == null) {
			return "";
		}
		return id + (name == null ? "" : " - " + name);
	}

	static Tone tone(AccessAuditAction action) {
		if (action == null) {
			return Tone.NEUTRAL;
		}
		return switch (action) {
		case ROLE_DELETED, EMPLOYEE_DEACTIVATED -> Tone.DANGER;
		case PASSWORD_RESET, BOOTSTRAP_ADMIN -> Tone.WARNING;
		case ROLE_CREATED, EMPLOYEE_CREATED, EMPLOYEE_REACTIVATED -> Tone.SUCCESS;
		case ACCESS_CHANGED -> Tone.ACCENT;
		default -> Tone.INFO;
		};
	}

	@Override
	protected String title() {
		return "Nhật ký phân quyền";
	}

	@Override
	protected String subtitle() {
		return "Mọi thay đổi vai trò, phân công, quyền lẻ và tài khoản nhân viên";
	}

	@Override
	protected String searchHint() {
		return "Mã nhân viên";
	}

	@Override
	protected List<Filter> filters() {
		return List.of(action, dates);
	}

	@Override
	protected List<TableColumn<AccessAuditDto, ?>> columns() {
		return List.of(Columns.dateTime("Thời điểm", AccessAuditDto::at),
				Columns.text("Người thực hiện", AuditView::actor, 170),
				Columns.badge("Hành động", AccessAuditDto::action, AuditView::tone, 170),
				Columns.text("Nhân viên", a -> person(a.employeeId(), a.employeeName()), 170),
				Columns.text("Vai trò", a -> StaffParts.text(a.roleName()), 140),
				Columns.text("Chi tiết", a -> StaffParts.text(a.detail()), 320));
	}

	@Override
	protected PageResponse<AccessAuditDto> search(ListQuery query, int page, int size) {
		DateRangeFilter.Range range = query.range(dates);
		String text = query.text();
		return api().accessAudit(text == null || text.isBlank() ? null : text.trim().toUpperCase(), null,
				query.value(action), range.from(), range.to(), page, size);
	}

	@Override
	protected String idOf(AccessAuditDto item) {
		return Long.toString(item.id());
	}

	@Override
	protected AccessAuditDto load(AccessAuditDto item) {
		return item;
	}

	@Override
	protected String detailId(AccessAuditDto value) {
		return Long.toString(value.id());
	}

	@Override
	protected String detailTitle(AccessAuditDto value) {
		return "Bản ghi " + value.id();
	}

	@Override
	protected Node detail(AccessAuditDto a) {
		Label detail = new Label(StaffParts.text(a.detail()));
		detail.setWrapText(true);
		detail.setId("audit-detail");
		VBox box = new VBox(StaffParts.hero(null, Formats.label(a.action()),
				new StatusBadge(Formats.dateTime(a.at()), tone(a.action())), "Bởi " + actor(a)),
				grid().field("Người thực hiện", actor(a)).field("Nhân viên", person(a.employeeId(), a.employeeName()))
						.field("Vai trò", person(a.roleId(), a.roleName())),
				StaffParts.section("Chi tiết", detail));
		box.getStyleClass().add("ob-doc");
		return StaffStyles.apply(box);
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.EMPTY, "Chưa có thay đổi nào", "Mọi thay đổi phân quyền sẽ được ghi lại ở đây.");
	}
}
