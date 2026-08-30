package com.omegabook.fx.screens.staff;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.omegabook.client.export.ExcelTable;
import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.staff.AccessAuditDto;
import com.omegabook.common.dto.staff.EmployeeAccessDto;
import com.omegabook.common.dto.staff.EmployeeDetailDto;
import com.omegabook.common.dto.staff.EmployeeRequest;
import com.omegabook.common.dto.staff.EmployeeSummaryDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Skeleton;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Action;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.Filter;
import com.omegabook.fx.view.FilterChip;
import com.omegabook.fx.view.ListDetailView;
import com.omegabook.fx.view.ListQuery;

import atlantafx.base.theme.Styles;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Quản lí nhân viên (thay {@code EmployeeManagement_GUI}): danh sách có ảnh đại diện chữ cái đầu và nhãn trạng thái;
 * chi tiết trong ngăn kéo ba thẻ (Thông tin, Phân quyền, Nhật ký). Thêm nhân viên (mã do server sinh, mật khẩu tạm
 * chỉ hiện một lần), sửa hồ sơ, cho thôi việc / làm lại, đặt lại mật khẩu theo "Quản lý nhân viên" tại cửa hàng của
 * nhân viên; phân quyền theo "Phân công"; xuất Excel. Server luôn kiểm tra lại (docs/phan-quyen.md).
 */
public final class EmployeesView extends ListDetailView<EmployeeSummaryDto, EmployeesView.Card> {

	/** Dòng đang xem: dòng danh sách (có vai trò) và hồ sơ đầy đủ. */
	public record Card(EmployeeSummaryDto summary, EmployeeDetailDto detail) {
	}

	/** Lọc trạng thái làm việc. */
	enum Status {
		ACTIVE, INACTIVE, ALL;

		Boolean value() {
			return this == ACTIVE ? Boolean.TRUE : this == INACTIVE ? Boolean.FALSE : null;
		}
	}

	private final FilterChip<String> store = new FilterChip<>("Cửa hàng", List.of(Choice.all("Tất cả cửa hàng")));
	private final FilterChip<Status> status = new FilterChip<>("Trạng thái",
			List.of(new Choice<>("Đang làm việc", Status.ACTIVE), new Choice<>("Đã nghỉ việc", Status.INACTIVE),
					new Choice<>("Tất cả", Status.ALL)));
	private final Opener opener = new Opener();
	private List<StoreDto> stores = List.of();
	private volatile ListQuery lastQuery = ListQuery.EMPTY;
	private int detailVersion;

	public EmployeesView() {
		StaffStyles.apply(this);
		setId("employees-view");
		build();
		Tasks.call(() -> api().stores()).onSuccess(result -> {
			stores = result;
			store.setChoices(Staff.storeChoices(result, "Tất cả cửa hàng", Permission.EMPLOYEE_VIEW));
		}).errorPrefix("Không tải được danh sách cửa hàng: ").start();
	}

	@Override
	protected String title() {
		return "Nhân viên";
	}

	@Override
	protected String subtitle() {
		return "Hồ sơ, tài khoản và phân quyền của nhân viên các cửa hàng";
	}

	@Override
	protected String searchHint() {
		return "Mã, họ tên hoặc SĐT";
	}

	@Override
	protected List<Filter> filters() {
		List<Filter> list = new ArrayList<>();
		if (Staff.canChoose(Permission.EMPLOYEE_VIEW)) {
			list.add(store);
		}
		list.add(status);
		return list;
	}

	@Override
	protected List<TableColumn<EmployeeSummaryDto, ?>> columns() {
		return List.of(personColumn(), Columns.text("Chức danh", EmployeeSummaryDto::title, 130),
				Columns.text("SĐT", EmployeeSummaryDto::phoneNumber, 110),
				Columns.text("Cửa hàng", EmployeeSummaryDto::storeName, 150),
				Columns.badge("Trạng thái", e -> e.active() ? "Đang làm" : "Đã nghỉ",
						text -> "Đang làm".equals(text) ? Tone.SUCCESS : Tone.NEUTRAL, 100),
				Columns.text("Vai trò", e -> e.roles().isEmpty() ? "(chưa phân công)" : String.join(", ", e.roles()),
						260));
	}

	private static TableColumn<EmployeeSummaryDto, EmployeeSummaryDto> personColumn() {
		TableColumn<EmployeeSummaryDto, EmployeeSummaryDto> column = new TableColumn<>("Nhân viên");
		column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue()));
		column.setCellFactory(c -> new TableCell<>() {
			@Override
			protected void updateItem(EmployeeSummaryDto item, boolean empty) {
				super.updateItem(item, empty);
				setText(null);
				if (empty || item == null) {
					setGraphic(null);
					return;
				}
				VBox texts = new VBox(Ui.label(item.name(), "ob-person-name"),
						Ui.label(item.employeeId(), "ob-person-sub"));
				HBox box = new HBox(StaffParts.avatar(item.name(), item.active(), false), texts);
				box.getStyleClass().add("ob-person-cell");
				setGraphic(box);
			}
		});
		column.setPrefWidth(230);
		column.setComparator((a, b) -> a.name().compareToIgnoreCase(b.name()));
		return column;
	}

	@Override
	protected PageResponse<EmployeeSummaryDto> search(ListQuery query, int page, int size) {
		lastQuery = query;
		return api().employees(query.text(), query.value(store), statusOf(query).value(), page, size);
	}

	private Status statusOf(ListQuery query) {
		Status value = query.value(status);
		return value == null ? Status.ACTIVE : value;
	}

	@Override
	protected String idOf(EmployeeSummaryDto item) {
		return item.employeeId();
	}

	@Override
	protected Card load(EmployeeSummaryDto item) {
		return new Card(item, api().employee(item.employeeId()));
	}

	@Override
	protected String detailId(Card value) {
		return value.detail().employeeId();
	}

	@Override
	protected double drawerWidth() {
		return 760;
	}

	@Override
	protected String detailTitle(Card value) {
		return "Nhân viên " + value.detail().employeeId();
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.EMPLOYEES), "Chưa có nhân viên",
				"Thêm nhân viên để tạo tài khoản đăng nhập, rồi phân công vai trò.");
	}

	// ---------------------------------------------------------------- chi tiết

	@Override
	protected Node detail(Card card) {
		int version = ++detailVersion;
		EmployeeDetailDto e = card.detail();
		StatusBadge badge = new StatusBadge(e.active() ? "Đang làm việc" : "Đã nghỉ việc",
				e.active() ? Tone.SUCCESS : Tone.NEUTRAL);
		Node hero = StaffParts.hero(StaffParts.avatar(e.name(), e.active(), true), e.name(), badge,
				e.employeeId() + (e.title() == null ? "" : " · " + e.title()) + " · " + StaffParts.text(e.storeName()));

		TabPane tabs = new TabPane();
		tabs.setId("employee-tabs");
		tabs.getStyleClass().addAll("ob-tabs", Styles.TABS_FLOATING);
		tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
		Tab info = new Tab("Thông tin", infoTab(card));
		info.setId("tab-info");
		StackPane accessSlot = new StackPane(Skeleton.lines(6, 300));
		Tab access = new Tab("Phân quyền", accessSlot);
		access.setId("tab-access");
		StackPane auditSlot = new StackPane(Skeleton.lines(6, 300));
		Tab audit = new Tab("Nhật ký", auditSlot);
		audit.setId("tab-audit");
		tabs.getTabs().addAll(info, access, audit);
		boolean[] loaded = new boolean[2];
		tabs.getSelectionModel().selectedItemProperty().addListener((obs, old, tab) -> {
			if (tab == access && !loaded[0]) {
				loaded[0] = true;
				loadAccess(card, accessSlot, version);
			} else if (tab == audit && !loaded[1]) {
				loaded[1] = true;
				loadAudit(e.employeeId(), auditSlot, version);
			}
		});
		VBox box = new VBox(hero, tabs);
		box.getStyleClass().add("ob-doc");
		return StaffStyles.apply(box);
	}

	private Node infoTab(Card card) {
		EmployeeDetailDto e = card.detail();
		var grid = grid().field("Mã nhân viên", e.employeeId()).field("Chức danh", e.title())
				.field("Giới tính", e.male() ? "Nam" : "Nữ").field("Ngày sinh", Formats.date(e.dateOfBirth()))
				.field("Số điện thoại", e.phoneNumber()).field("Số CCCD", e.citizenId())
				.field("Cửa hàng gốc", e.storeName()).field("Trạng thái", e.active() ? "Đang làm việc" : "Đã nghỉ việc")
				.wide("Địa chỉ", e.address());
		FlowPane roles = new FlowPane();
		roles.getStyleClass().add("ob-role-chips");
		roles.setId("employee-roles");
		for (String role : card.summary().roles()) {
			roles.getChildren().add(new StatusBadge(role, Tone.ACCENT));
		}
		if (card.summary().roles().isEmpty()) {
			roles.getChildren().add(StaffParts.note("Chưa phân công vai trò nào: bấm \"Phân quyền\" để phân công."));
		}
		VBox box = new VBox(StaffParts.section("Hồ sơ", grid), StaffParts.section("Vai trò", roles));
		box.getStyleClass().add("ob-doc");
		box.setPadding(new javafx.geometry.Insets(Ui.SPACE_3, 0, 0, 0));
		return box;
	}

	private void loadAccess(Card card, StackPane slot, int version) {
		String id = card.detail().employeeId();
		Tasks.call(() -> new Object[] { api().employeeAccess(id), stores.isEmpty() ? api().stores() : stores })
				.onSuccess(result -> {
					if (version != detailVersion) {
						return;
					}
					@SuppressWarnings("unchecked")
					List<StoreDto> storeList = (List<StoreDto>) result[1];
					slot.getChildren().setAll(accessSummary((EmployeeAccessDto) result[0], storeList));
				}).onError(error -> {
					if (version == detailVersion) {
						slot.getChildren().setAll(new EmptyState(Icons.LOCK, "Không xem được phân quyền",
								Toasts.message(error)));
					}
				}).start();
	}

	private Node accessSummary(EmployeeAccessDto access, List<StoreDto> storeList) {
		java.util.Map<String, String> names = new java.util.HashMap<>();
		storeList.forEach(s -> names.put(s.storeId(), s.name()));
		VBox assignments = new VBox(Ui.SPACE_1);
		access.assignments().forEach(a -> assignments.getChildren().add(Ui.row(Ui.SPACE_2,
				Ui.label(a.roleName(), "ob-role-name"),
				Ui.label(a.storeId() == null ? "Toàn chuỗi" : names.getOrDefault(a.storeId(), a.storeId()),
						"ob-scope-pill"))));
		if (access.assignments().isEmpty()) {
			assignments.getChildren().add(StaffParts.note("Chưa được phân công vai trò nào."));
		}
		VBox overrides = new VBox(Ui.SPACE_1);
		access.overrides().forEach(o -> overrides.getChildren().add(Ui.row(Ui.SPACE_2,
				new StatusBadge(o.grant() ? "Cộng" : "Trừ", o.grant() ? Tone.SUCCESS : Tone.DANGER),
				Ui.label(o.permission().displayName()),
				Ui.label(o.storeId() == null ? "Toàn chuỗi" : names.getOrDefault(o.storeId(), o.storeId()),
						"ob-scope-pill"))));
		if (access.overrides().isEmpty()) {
			overrides.getChildren().add(StaffParts.note("Không có quyền lẻ."));
		}
		StackPane gridSlot = new StackPane();
		CheckBox onlyHeld = new CheckBox("Chỉ hiện quyền đang có");
		onlyHeld.setSelected(true);
		Runnable renderGrid = () -> gridSlot.getChildren()
				.setAll(EffectiveGrid.build(access.effective(), storeList, onlyHeld.isSelected()));
		onlyHeld.selectedProperty().addListener((obs, old, value) -> renderGrid.run());
		renderGrid.run();
		Label count = Ui.label(EffectiveGrid.count(access.effective(), storeList) + " quyền dùng được", "text-muted");
		count.setId("employee-effective-count");
		VBox box = new VBox(StaffParts.section("Vai trò được phân công", assignments),
				StaffParts.section("Quyền lẻ", overrides));
		if (access.effective().admin()) {
			box.getChildren().add(StaffParts.callout(Icons.LOCK,
					"Quản trị hệ thống: có mọi quyền ở mọi cửa hàng (quyền lẻ không áp dụng).", Tone.INFO));
		}
		box.getChildren().add(StaffParts.section("Quyền thực tế theo cửa hàng",
				Ui.row(Ui.SPACE_2, count, Ui.spacer(), onlyHeld), gridSlot));
		box.getStyleClass().add("ob-doc");
		box.setPadding(new javafx.geometry.Insets(Ui.SPACE_3, 0, 0, 0));
		return box;
	}

	private void loadAudit(String employeeId, StackPane slot, int version) {
		if (!ClientContext.can(Permission.ROLE_MANAGE)) {
			slot.getChildren().setAll(new EmptyState(Icons.LOCK, "Không xem được nhật ký",
					"Cần quyền \"" + Permission.ROLE_MANAGE.displayName() + "\" để xem nhật ký phân quyền."));
			return;
		}
		Tasks.call(() -> api().accessAudit(employeeId, null, null, null, null, 0, 30)).onSuccess(result -> {
			if (version == detailVersion) {
				slot.getChildren().setAll(auditList(result));
			}
		}).onError(error -> {
			if (version == detailVersion) {
				slot.getChildren().setAll(new EmptyState(Icons.OFFLINE, "Không tải được nhật ký",
						Toasts.message(error)));
			}
		}).start();
	}

	private static Node auditList(PageResponse<AccessAuditDto> result) {
		VBox list = new VBox(Ui.SPACE_2);
		list.setId("employee-audit");
		list.setPadding(new javafx.geometry.Insets(Ui.SPACE_3, 0, 0, 0));
		for (AccessAuditDto audit : result.content()) {
			Label detail = Ui.label(StaffParts.text(audit.detail()));
			detail.setWrapText(true);
			VBox texts = new VBox(2,
					Ui.row(Ui.SPACE_2, new StatusBadge(Formats.label(audit.action()), AuditView.tone(audit.action())),
							Ui.label(Formats.dateTime(audit.at()), "ob-person-sub")),
					detail, Ui.label("Bởi " + AuditView.actor(audit), "ob-person-sub"));
			texts.getStyleClass().add("ob-card");
			list.getChildren().add(texts);
		}
		if (result.content().isEmpty()) {
			list.getChildren().add(new EmptyState(Icons.EMPTY, "Chưa có thay đổi nào", null));
		} else if (result.hasNext()) {
			list.getChildren().add(StaffParts.note("Chỉ hiện " + result.content().size()
					+ " thay đổi gần nhất; xem đầy đủ ở màn hình Vai trò và quyền › Nhật ký phân quyền."));
		}
		return list;
	}

	// ---------------------------------------------------------------- thao tác

	private static boolean manageHere(Card card) {
		return card != null && ClientContext.canAt(Permission.EMPLOYEE_MANAGE, card.detail().storeId());
	}

	@Override
	protected List<Action<Card>> actions() {
		return List.of(
				Action.<Card>global("Thêm nhân viên", Icons.ADD, this::create).requires(Permission.EMPLOYEE_MANAGE)
						.primary(),
				Action.<Card>global("Xuất Excel", Icons.EXPORT, this::exportExcel),
				Action.<Card>onItem("Phân quyền", Icons.KEY, this::editAccess).requires(Permission.ACCESS_ASSIGN)
						.enabledWhen(c -> !Staff.isMe(c.detail().employeeId()),
								"Bạn không tự sửa quyền của mình được")
						.primary(),
				Action.<Card>onItem("Sửa hồ sơ", Icons.EDIT, this::edit).requires(Permission.EMPLOYEE_MANAGE)
						.enabledWhen(EmployeesView::manageHere,
								"Cần quyền \"Quản lý nhân viên\" tại cửa hàng của nhân viên"),
				Action.<Card>onItem("Đặt lại mật khẩu", Icons.LOCK, this::resetPassword)
						.requires(Permission.EMPLOYEE_MANAGE)
						.enabledWhen(c -> manageHere(c) && !Staff.isMe(c.detail().employeeId()),
								"Cần quyền \"Quản lý nhân viên\" tại cửa hàng của nhân viên; không đặt lại cho chính mình"),
				Action.<Card>onItem("Cho thôi việc", Icons.LOGOUT, this::terminate).requires(Permission.EMPLOYEE_MANAGE)
						.visibleWhen(c -> c.detail().active())
						.enabledWhen(c -> manageHere(c) && !Staff.isMe(c.detail().employeeId()),
								"Không tự cho mình thôi việc; cần quyền \"Quản lý nhân viên\" tại cửa hàng của nhân viên")
						.danger(),
				Action.<Card>onItem("Cho làm việc lại", Icons.REFRESH, this::reactivate)
						.requires(Permission.EMPLOYEE_MANAGE).visibleWhen(c -> !c.detail().active())
						.enabledWhen(EmployeesView::manageHere,
								"Cần quyền \"Quản lý nhân viên\" tại cửa hàng của nhân viên"));
	}

	private void create() {
		opener.run(this, () -> api().stores(), loaded -> {
			stores = loaded;
			EmployeeForm.create(this, Staff.operating(loaded, null)).ifPresent(created -> {
				EmployeeDetailDto employee = created.employee();
				Toasts.success("Đã thêm nhân viên " + employee.name() + " (" + employee.employeeId() + ")");
				PasswordDialog.show(this, employee.employeeId(), employee.name(), created.temporaryPassword(),
						"Đã thêm nhân viên. Nhân viên chưa có vai trò nào: bấm \"Phân quyền\" để phân công.");
				reloadFirstPage(employee.employeeId());
			});
		}, "Không tải được danh sách cửa hàng: ");
	}

	private void edit(Card card) {
		opener.run(this, () -> new Object[] { api().employee(card.detail().employeeId()), api().stores() }, result -> {
			EmployeeDetailDto latest = (EmployeeDetailDto) result[0];
			@SuppressWarnings("unchecked")
			List<StoreDto> loaded = (List<StoreDto>) result[1];
			stores = loaded;
			EmployeeForm.edit(this, latest, Staff.operating(loaded, java.util.Set.of(latest.storeId()))).ifPresent(saved -> {
				Toasts.success("Đã lưu hồ sơ " + saved.name());
				display(new Card(summaryOf(card.summary(), saved), saved));
				reload(saved.employeeId());
			});
		}, "Không tải được hồ sơ nhân viên: ");
	}

	private static EmployeeSummaryDto summaryOf(EmployeeSummaryDto old, EmployeeDetailDto saved) {
		return new EmployeeSummaryDto(saved.employeeId(), saved.name(), saved.title(), saved.phoneNumber(),
				saved.storeId(), saved.storeName(), saved.active(), old.roles());
	}

	private void editAccess(Card card) {
		String id = card.detail().employeeId();
		opener.run(this, () -> AccessEditor.Data.load(api(), id), data -> {
			if (AccessEditor.show(this, data)) {
				reload(id);
			}
		}, "Không tải được phân quyền: ");
	}

	private void resetPassword(Card card) {
		EmployeeDetailDto e = card.detail();
		if (!Dialogs.confirmDanger(this, "Đặt lại mật khẩu", "Đặt lại mật khẩu của " + e.name() + "?",
				"Mật khẩu cũ hết dùng được và phiên đăng nhập đang mở của nhân viên sẽ bị đóng.", "Đặt lại mật khẩu")) {
			return;
		}
		opener.run(this, () -> api().resetPassword(e.employeeId()),
				reset -> PasswordDialog.show(this, e.employeeId(), e.name(), reset.temporaryPassword(),
						"Đã đặt lại mật khẩu."),
				(Throwable error) -> AccessErrors.report(this, "Không đặt lại được mật khẩu", error));
	}

	private void terminate(Card card) {
		EmployeeDetailDto e = card.detail();
		if (!Dialogs.confirmDanger(this, "Cho thôi việc", "Cho " + e.name() + " thôi việc?",
				"Phiên đăng nhập đang mở của nhân viên sẽ bị đóng; nhân viên không đăng nhập được nữa.",
				"Cho thôi việc")) {
			return;
		}
		setActive(card, false, "Đã cho " + e.name() + " thôi việc", "Không cho thôi việc được");
	}

	private void reactivate(Card card) {
		EmployeeDetailDto e = card.detail();
		if (!Dialogs.confirm(this, "Cho làm việc lại", "Cho " + e.name() + " làm việc lại?",
				"Nhân viên đăng nhập lại được bằng mật khẩu cũ.", "Cho làm việc lại")) {
			return;
		}
		setActive(card, true, "Đã cho " + e.name() + " làm việc lại", "Không cho làm việc lại được");
	}

	private void setActive(Card card, boolean active, String success, String errorPrefix) {
		EmployeeDetailDto e = card.detail();
		EmployeeRequest request = new EmployeeRequest(e.name(), e.title(), e.male(), e.dateOfBirth(), e.phoneNumber(),
				e.citizenId(), e.address(), e.storeId(), active);
		opener.run(this, () -> api().updateEmployee(e.employeeId(), request), saved -> {
			Toasts.success(success);
			display(new Card(summaryOf(card.summary(), saved), saved));
			reload(saved.employeeId());
		}, (Throwable error) -> AccessErrors.report(this, errorPrefix, error));
	}

	private void exportExcel() {
		Path file = StaffFiles.saveExcel(this, "NhanVien.xlsx");
		if (file == null) {
			return;
		}
		ListQuery query = lastQuery;
		String text = query.text();
		String storeId = query.value(store);
		Boolean active = statusOf(query).value();
		Tasks.call(() -> {
			List<List<Object>> rows = new ArrayList<>();
			for (int p = 0; p < 1000; p++) {
				PageResponse<EmployeeSummaryDto> result = api().employees(text, storeId, active, p, 200);
				for (EmployeeSummaryDto e : result.content()) {
					rows.add(Arrays.asList(e.employeeId(), e.name(), StaffParts.text(e.title()), e.phoneNumber(),
							StaffParts.text(e.storeName()), e.active() ? "Đang làm" : "Đã nghỉ",
							String.join(", ", e.roles())));
				}
				if (!result.hasNext() || result.content().isEmpty()) {
					break;
				}
			}
			new ExcelTable("Danh sách nhân viên",
					List.of("Mã NV", "Họ tên", "Chức danh", "SĐT", "Cửa hàng", "Trạng thái", "Vai trò"), rows)
					.writeTo(file, LocalDateTime.now(), ClientContext.employee() == null ? null
							: ClientContext.employee().name());
			return rows.size();
		}).waitCursor(this).onSuccess(count -> Toasts.success("Đã xuất " + count + " nhân viên ra " + file.getFileName()))
				.errorPrefix("Không thể xuất file Excel: ").start();
	}
}
