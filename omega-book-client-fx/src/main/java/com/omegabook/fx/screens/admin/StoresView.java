package com.omegabook.fx.screens.admin;

import java.util.List;
import java.util.Locale;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.admin.StoreAdminDto;
import com.omegabook.common.dto.admin.StoreAuditDto;
import com.omegabook.common.dto.admin.StoreBlockerDto;
import com.omegabook.common.dto.admin.StoreDeactivationDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.Permission;
import com.omegabook.client.menu.Feature;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.catalog.LocalPage;
import com.omegabook.fx.screens.catalog.Lists;
import com.omegabook.fx.screens.staff.Opener;
import com.omegabook.fx.screens.staff.StaffParts;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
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

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.layout.VBox;

/**
 * Quản trị hệ thống › Cửa hàng (quyền {@link Permission#STORE_MANAGE}): danh sách cửa hàng kèm trạng thái, số quầy,
 * ca đang mở; thêm (tự tạo "Quầy 1", cài đặt quỹ mặc định, dòng tồn kho), sửa, ngừng hoạt động (server chặn khi còn
 * việc dở), cho hoạt động lại; nhật ký thay đổi.
 */
public final class StoresView extends ListDetailView<StoreAdminDto, StoresView.StoreDetail> {

	/** Cửa hàng và nhật ký của nó (mới nhất trước). */
	public record StoreDetail(StoreAdminDto store, List<StoreAuditDto> history) {
	}

	private final FilterChip<Boolean> status = new FilterChip<>("Trạng thái", List.of(Choice.all("Tất cả"),
			new Choice<>("Đang hoạt động", Boolean.TRUE), new Choice<>("Ngừng hoạt động", Boolean.FALSE)));
	private final Opener opener = new Opener();

	public StoresView() {
		AdminStyles.apply(this);
		setId("stores-view");
		build();
	}

	@Override
	protected String title() {
		return "Cửa hàng";
	}

	@Override
	protected String subtitle() {
		return "Thêm cửa hàng mới, sửa thông tin in trên hoá đơn, ngừng hoạt động cửa hàng đã đóng";
	}

	@Override
	protected String searchHint() {
		return "Mã, tên hoặc địa chỉ cửa hàng";
	}

	@Override
	protected List<Filter> filters() {
		return List.of(status);
	}

	static String statusText(boolean active) {
		return active ? "Đang hoạt động" : "Ngừng hoạt động";
	}

	static Tone statusTone(String text) {
		return "Đang hoạt động".equals(text) ? Tone.SUCCESS : Tone.NEUTRAL;
	}

	@Override
	protected List<TableColumn<StoreAdminDto, ?>> columns() {
		return List.of(Columns.text("Mã", StoreAdminDto::storeId, 90),
				Columns.text("Tên cửa hàng", StoreAdminDto::name, 220),
				Columns.text("Địa chỉ", StoreAdminDto::address, 260),
				Columns.text("Điện thoại", s -> StaffParts.text(s.phoneNumber()), 120),
				Columns.badge("Trạng thái", s -> statusText(s.active()), StoresView::statusTone, 140),
				Columns.text("Quầy", s -> s.activeRegisters() + "/" + s.registers(), 70),
				Columns.integer("Ca đang mở", StoreAdminDto::openSessions, 100));
	}

	@Override
	protected PageResponse<StoreAdminDto> search(ListQuery query, int page, int size) {
		String text = query.text() == null ? "" : query.text().strip().toLowerCase(Locale.ROOT);
		Boolean active = query.value(status);
		List<StoreAdminDto> stores = api().adminStores().stream()
				.filter(s -> active == null || s.active() == active)
				.filter(s -> text.isEmpty() || contains(s.storeId(), text) || contains(s.name(), text)
						|| contains(s.address(), text))
				.toList();
		return LocalPage.of(stores, page, size);
	}

	private static boolean contains(String value, String text) {
		return value != null && value.toLowerCase(Locale.ROOT).contains(text);
	}

	@Override
	protected String idOf(StoreAdminDto item) {
		return item.storeId();
	}

	@Override
	protected StoreDetail load(StoreAdminDto item) {
		return loadDetail(item.storeId());
	}

	private static StoreDetail loadDetail(String storeId) {
		return new StoreDetail(api().adminStore(storeId), api().storeHistory(storeId));
	}

	@Override
	protected String detailId(StoreDetail value) {
		return value.store().storeId();
	}

	@Override
	protected String detailTitle(StoreDetail value) {
		return "Cửa hàng " + value.store().storeId();
	}

	@Override
	protected Node detail(StoreDetail value) {
		StoreAdminDto store = value.store();
		StatusBadge badge = new StatusBadge(statusText(store.active()), store.active() ? Tone.SUCCESS : Tone.NEUTRAL);
		Node hero = StaffParts.hero(StaffParts.avatar(store.name(), store.active(), true), store.name(), badge,
				store.storeId() + " · " + store.address());
		VBox box = new VBox(Ui.SPACE_4, hero);
		box.getStyleClass().add("ob-doc");
		if (!store.active()) {
			box.getChildren().add(StaffParts.callout(Icons.INFO, "Ngừng hoạt động từ "
					+ Formats.dateTime(store.deactivatedAt()) + ": không mở ca, không bán, không nhận hàng chuyển tới, "
					+ "không chọn được cho chứng từ, khuyến mãi, voucher mới. Hoá đơn, chứng từ cũ và thống kê vẫn xem "
					+ "được.", Tone.WARNING));
		}
		box.getChildren().add(StaffParts.stats(
				StaffParts.stat("store-registers", store.activeRegisters() + "/" + store.registers(),
						"quầy đang dùng", null),
				StaffParts.stat("store-open-sessions", Formats.number(store.openSessions()), "ca đang mở",
						store.openSessions() > 0 ? Tone.WARNING : null),
				StaffParts.stat("store-employees", Formats.number(store.activeEmployees()), "nhân viên", null)));
		box.getChildren().add(StaffParts.section("Thông tin", grid().field("Mã cửa hàng", store.storeId())
				.field("Điện thoại", StaffParts.text(store.phoneNumber()))
				.field("Tạo lúc", store.createdAt() == null ? "—" : Formats.dateTime(store.createdAt()))
				.field("Sửa lần cuối", store.updatedAt() == null ? "—" : Formats.dateTime(store.updatedAt()))
				.wide("Tên cửa hàng", store.name()).wide("Địa chỉ", store.address())));
		box.getChildren().add(StaffParts.section("Nhật ký", history(value.history())));
		return box;
	}

	private static Node history(List<StoreAuditDto> history) {
		if (history.isEmpty()) {
			return StaffParts.note("Chưa có thay đổi nào được ghi lại (cửa hàng có từ trước khi có nhật ký).");
		}
		VBox list = new VBox(Ui.SPACE_3);
		list.setId("store-history");
		for (StoreAuditDto entry : history) {
			Label head = Ui.label(entry.action().displayName() + " · " + Formats.dateTime(entry.at()) + " · "
					+ StaffParts.text(entry.actorName()), "ob-audit-head");
			Label detail = Ui.label(StaffParts.text(entry.detail()), "ob-note");
			list.getChildren().add(new VBox(2, head, detail));
		}
		return list;
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.STORES), "Chưa có cửa hàng nào",
				"Bấm \"Thêm cửa hàng\" để tạo cửa hàng đầu tiên.");
	}

	@Override
	protected List<Action<StoreDetail>> actions() {
		return List.of(Action.<StoreDetail>global("Thêm cửa hàng", Icons.ADD, this::create)
				.requires(Permission.STORE_MANAGE).primary(),
				Action.<StoreDetail>onItem("Sửa", Icons.EDIT, this::edit).requires(Permission.STORE_MANAGE),
				Action.<StoreDetail>onItem("Ngừng hoạt động", Icons.LOCK, this::deactivate)
						.requires(Permission.STORE_MANAGE).visibleWhen(d -> d.store().active()).danger(),
				Action.<StoreDetail>onItem("Cho hoạt động lại", Icons.REFRESH, this::reactivate)
						.requires(Permission.STORE_MANAGE).visibleWhen(d -> !d.store().active()));
	}

	private void create() {
		StoreForm.open(this, api(), null).ifPresent(store -> {
			Toasts.success("Đã thêm cửa hàng " + store.name() + " (" + store.storeId() + ") với quầy "
					+ store.storeId() + "-Q1");
			Lists.searchNow(this, store.storeId());
		});
	}

	private void edit(StoreDetail detail) {
		StoreForm.open(this, api(), detail.store()).ifPresent(store -> {
			Toasts.success("Đã cập nhật cửa hàng " + store.storeId());
			display(new StoreDetail(store, detail.history()));
			reload(store.storeId());
			Tasks.call(() -> loadDetail(store.storeId())).onSuccess(fresh -> {
				if (shown() != null && store.storeId().equals(detailId(shown()))) {
					display(fresh);
				}
			}).errorPrefix("Không tải lại được nhật ký cửa hàng: ").start();
		});
	}

	/** Xem trước việc còn dở và ảnh hưởng, rồi hỏi xác nhận (hoặc giải thích vì sao chưa ngừng được). */
	private void deactivate(StoreDetail detail) {
		String id = detail.store().storeId();
		opener.run(this, () -> api().storeDeactivation(id), preview -> {
			if (!preview.allowed()) {
				Dialogs.warning(this, "Chưa ngừng hoạt động được " + preview.storeName(), blockersText(preview));
				return;
			}
			if (Dialogs.confirmDanger(this, "Ngừng hoạt động " + preview.storeName() + "?", effectsText(preview),
					"Cho hoạt động lại được bất cứ lúc nào; dữ liệu cũ không mất.", "Ngừng hoạt động")) {
				act(() -> {
					api().setStoreActive(id, false, null);
					return loadDetail(id);
				}, "Đã ngừng hoạt động " + preview.storeName(), "Không ngừng hoạt động được: ");
			}
		}, "Không kiểm tra được cửa hàng: ");
	}

	private void reactivate(StoreDetail detail) {
		StoreAdminDto store = detail.store();
		if (Dialogs.confirm(this, "Cho " + store.name() + " hoạt động lại?",
				"Cửa hàng lại mở ca, bán hàng, nhận hàng chuyển tới và chọn được cho chứng từ mới. Nhân viên có cửa "
						+ "hàng gốc ở đây đăng nhập lại được.", null, "Cho hoạt động lại")) {
			act(() -> {
				api().setStoreActive(store.storeId(), true, null);
				return loadDetail(store.storeId());
			}, "Đã cho " + store.name() + " hoạt động lại", "Không cho hoạt động lại được: ");
		}
	}

	/** Danh sách việc còn dở và cách xử lí. */
	static String blockersText(StoreDeactivationDto preview) {
		StringBuilder sb = new StringBuilder("Hãy xử lí xong các việc sau rồi thử lại:");
		for (StoreBlockerDto blocker : preview.blockers()) {
			sb.append("\n\n• ").append(blocker.kind().displayName()).append(" (").append(blocker.count()).append(")");
			if (!blocker.references().isEmpty()) {
				sb.append(": ").append(String.join(", ", blocker.references()));
				if (blocker.count() > blocker.references().size()) {
					sb.append(", …");
				}
			}
			sb.append("\n  ").append(blocker.kind().howToResolve());
		}
		return sb.toString();
	}

	/** Ảnh hưởng khi ngừng hoạt động. */
	static String effectsText(StoreDeactivationDto preview) {
		StringBuilder sb = new StringBuilder("Cửa hàng sẽ không mở ca, không bán hàng, không nhận hàng chuyển tới và "
				+ "không chọn được cho chứng từ, khuyến mãi, voucher mới. Hoá đơn, chứng từ cũ và thống kê vẫn giữ.");
		if (preview.activeRegisters() > 0) {
			sb.append("\n\n").append(preview.activeRegisters()).append(" quầy thu ngân không mở ca được nữa.");
		}
		if (preview.activeEmployees() > 0) {
			sb.append("\n\n").append(preview.activeEmployees()).append(" nhân viên có cửa hàng gốc ở đây");
			if (preview.employeesLosingLogin() > 0) {
				sb.append(", trong đó ").append(preview.employeesLosingLogin())
						.append(" người không có phân công ở nơi khác sẽ không đăng nhập được: hãy chuyển họ sang "
								+ "cửa hàng khác ở Nhân sự › Quản lí nhân viên");
			}
			sb.append(".");
		}
		return sb.toString();
	}
}
