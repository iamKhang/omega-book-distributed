package com.omegabook.fx.screens.promotions.voucher;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.client.print.VoucherText;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.voucher.VoucherBatchDetailDto;
import com.omegabook.common.dto.voucher.VoucherBatchSummaryDto;
import com.omegabook.common.dto.voucher.VoucherCodeCounts;
import com.omegabook.common.dto.voucher.VoucherWarningDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.promotions.Opener;
import com.omegabook.fx.screens.promotions.PromoStyles;
import com.omegabook.fx.screens.promotions.program.PromotionText;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.view.Action;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.Filter;
import com.omegabook.fx.view.FilterChip;
import com.omegabook.fx.view.ListDetailView;
import com.omegabook.fx.view.ListQuery;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.scene.Node;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;

/**
 * Voucher (thay {@code Voucher_GUI}): danh sách đợt phát hành có thanh tiến độ mã (đã dùng, đã phát hành, hết hạn, đã
 * huỷ), lọc theo trạng thái và cửa hàng; chi tiết đợt trong ngăn kéo với các thẻ Mã, Phát hành, Điều kiện, Lịch sử;
 * tra một mã, mở khoá ô voucher của thu ngân. Xem cần quyền quản lí hoặc xuất voucher; nút thao tác bật theo quyền của
 * người xem ở mọi cửa hàng của đợt ({@code manageable}, {@code exportable}). Server luôn kiểm tra lại.
 */
public final class VouchersView extends ListDetailView<VoucherBatchSummaryDto, VoucherBatchDetailDto> {

	private final FilterChip<VoucherBatchStatus> status = FilterChip.ofEnum("Trạng thái",
			VoucherBatchStatus.values());
	private final FilterChip<String> store = new FilterChip<>("Cửa hàng", List.of(Choice.all("Tất cả")));
	private final Opener opener = new Opener();
	private BatchPanel panel;
	private int refreshRequest;
	private boolean working;

	public VouchersView() {
		PromoStyles.apply(this);
		setId("vouchers-view");
		build();
		loadChoices(store, () -> {
			List<Choice<String>> choices = new ArrayList<>();
			choices.add(Choice.all("Tất cả"));
			api().stores().forEach(s -> choices.add(new Choice<>(s.name(), s.storeId())));
			return choices;
		}, "Không tải được danh sách cửa hàng: ");
	}

	@Override
	protected String title() {
		return "Voucher";
	}

	@Override
	protected String subtitle() {
		return "Mã giảm giá dùng một lần, phát hành theo đợt";
	}

	@Override
	protected String searchHint() {
		return "Mã hoặc tên đợt";
	}

	@Override
	protected List<Filter> filters() {
		return List.of(status, store);
	}

	@Override
	protected List<TableColumn<VoucherBatchSummaryDto, ?>> columns() {
		return List.of(Columns.text("Mã đợt", s -> s.batch().batchId(), 110),
				Columns.text("Tên đợt", s -> s.batch().name(), 220),
				Columns.text("Mức giảm", s -> VoucherText.discount(s.batch()), 150),
				Columns.text("Đơn tối thiểu",
						s -> s.batch().minSubtotal() > 0 ? Formats.money(s.batch().minSubtotal()) : "Mọi đơn", 110),
				Columns.text("Hạn dùng", s -> VoucherText.validity(s.batch()), 200),
				Columns.text("Áp dụng tại", s -> PromotionText.where(s.allStores(), s.storeNames()), 160),
				progressColumn(),
				Columns.badge("Trạng thái", VoucherBatchSummaryDto::status, VoucherPreview::tone, 120));
	}

	private static TableColumn<VoucherBatchSummaryDto, VoucherCodeCounts> progressColumn() {
		TableColumn<VoucherBatchSummaryDto, VoucherCodeCounts> column = new TableColumn<>("Mã");
		column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().counts()));
		column.setCellFactory(c -> new TableCell<>() {
			@Override
			protected void updateItem(VoucherCodeCounts item, boolean empty) {
				super.updateItem(item, empty);
				setText(null);
				setGraphic(empty ? null : VoucherProgress.cell(item));
			}
		});
		column.setPrefWidth(260);
		return column;
	}

	@Override
	protected PageResponse<VoucherBatchSummaryDto> search(ListQuery query, int page, int size) {
		return api().voucherBatches(query.text(), query.value(status), query.value(store), page, size);
	}

	@Override
	protected String idOf(VoucherBatchSummaryDto item) {
		return item.batch().batchId();
	}

	@Override
	protected VoucherBatchDetailDto load(VoucherBatchSummaryDto item) {
		return api().voucherBatch(item.batch().batchId());
	}

	@Override
	protected String detailId(VoucherBatchDetailDto value) {
		return value.batch().batchId();
	}

	@Override
	protected String detailTitle(VoucherBatchDetailDto value) {
		return "Đợt " + value.batch().batchId();
	}

	@Override
	protected double drawerWidth() {
		return 900;
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.VOUCHERS), "Chưa có đợt voucher nào",
				"Tạo đợt, sinh hoặc nhập mã, kích hoạt rồi phát hành mã cho khách.");
	}

	/** Chi tiết: dùng lại khung của cùng đợt để giữ thẻ đang mở, bộ lọc mã, lựa chọn phát hành. */
	@Override
	protected Node detail(VoucherBatchDetailDto value) {
		String id = value.batch().batchId();
		if (panel != null && panel.batchId().equals(id)) {
			panel.update(value);
		} else {
			panel = new BatchPanel(api(), value, this::refresh);
		}
		return panel.node();
	}

	/** Khung chi tiết đang hiện (cho test). */
	BatchPanel panel() {
		return panel;
	}

	/** Sau một thao tác trên mã: lấy lại đợt (số mã, lịch sử) và tải lại danh sách. */
	private void refresh(String id) {
		int request = ++refreshRequest;
		Tasks.call(() -> api().voucherBatch(id)).onSuccess(fresh -> {
			showIfCurrent(request, fresh);
			reload(null);
		}).errorPrefix("Không tải lại được đợt: ").start();
	}

	/** Hiện đợt vừa lấy nếu ngăn kéo vẫn đang xem đúng đợt đó và không có kết quả mới hơn. */
	private void showIfCurrent(int request, VoucherBatchDetailDto fresh) {
		VoucherBatchDetailDto current = shown();
		if (request == refreshRequest && current != null && detailId(current).equals(detailId(fresh))) {
			display(fresh);
		}
	}

	/**
	 * Kích hoạt, dừng đợt. Không dùng {@code act()} của khung: nó tải lại danh sách rồi mở lại chi tiết, và kết quả của
	 * lần mở lại đó (đọc trước thao tác mã tiếp theo) có thể về sau và đè số mã mới bằng số cũ. Ở đây chỉ hiện đợt
	 * server trả về và tải lại danh sách; bấm lại trong lúc đang gửi không gửi thêm.
	 */
	private void run(java.util.concurrent.Callable<VoucherBatchDetailDto> work, String success, String errorPrefix) {
		if (working) {
			return;
		}
		working = true;
		int request = ++refreshRequest;
		Tasks.call(work).waitCursor(this).onSuccess(value -> {
			Toasts.success(success);
			showIfCurrent(request, value);
			reload(null);
		}).errorPrefix(errorPrefix).onFinally(() -> working = false).start();
	}

	// ---------------------------------------------------------------- thao tác

	private static boolean is(VoucherBatchDetailDto detail, VoucherBatchStatus... statuses) {
		return detail != null && List.of(statuses).contains(detail.status());
	}

	@Override
	protected List<Action<VoucherBatchDetailDto>> actions() {
		return List.of(
				Action.<VoucherBatchDetailDto>global("Thêm đợt", Icons.ADD, this::create)
						.requires(Permission.VOUCHER_MANAGE).primary(),
				Action.<VoucherBatchDetailDto>global("Tra mã", Icons.SEARCH, () -> LookupDialog.open(this, api()))
						.requires(Permission.VOUCHER_MANAGE),
				Action.<VoucherBatchDetailDto>global("Mở khoá nhập voucher", Icons.LOCK,
						() -> UnlockDialog.open(this, api())).requires(Permission.VOUCHER_MANAGE),
				Action.<VoucherBatchDetailDto>onItem("Sửa", Icons.EDIT, this::edit).requires(Permission.VOUCHER_MANAGE)
						.visibleWhen(d -> VoucherRules.editable(d.status()))
						.enabledWhen(VoucherBatchDetailDto::manageable, BatchPanel.NO_MANAGE),
				Action.<VoucherBatchDetailDto>onItem("Kích hoạt", Icons.SAVE, this::activate)
						.requires(Permission.VOUCHER_MANAGE).visibleWhen(d -> is(d, VoucherBatchStatus.DRAFT))
						.enabledWhen(VoucherBatchDetailDto::manageable, BatchPanel.NO_MANAGE).primary(),
				Action.<VoucherBatchDetailDto>onItem("Dừng", Icons.CLOSE, this::stop).requires(Permission.VOUCHER_MANAGE)
						.visibleWhen(d -> is(d, VoucherBatchStatus.ACTIVE, VoucherBatchStatus.ENDED))
						.enabledWhen(VoucherBatchDetailDto::manageable, BatchPanel.NO_MANAGE).danger(),
				Action.<VoucherBatchDetailDto>onItem("Xoá nháp", Icons.DELETE, this::delete)
						.requires(Permission.VOUCHER_MANAGE).visibleWhen(d -> is(d, VoucherBatchStatus.DRAFT))
						.enabledWhen(VoucherBatchDetailDto::manageable, BatchPanel.NO_MANAGE).danger());
	}

	private void create() {
		opener.run(this, () -> api().stores(), loaded -> VoucherBatchEditor.open(this, api(), null,
				com.omegabook.fx.screens.staff.Staff.operating(loaded, null))
				.ifPresent(created -> {
					String id = created.batch().batchId();
					Toasts.success("Đã lưu nháp đợt " + id + ". Sinh hoặc nhập mã, rồi bấm \"Kích hoạt\"");
					reloadFirstPage(id);
					showWarnings(created);
				}), "Không tải được danh sách cửa hàng: ");
	}

	private void edit(VoucherBatchDetailDto shown) {
		String id = shown.batch().batchId();
		opener.run(this, () -> new Fresh(api().voucherBatch(id), api().stores()), fresh -> {
			if (!VoucherRules.editable(fresh.detail().status())) {
				Toasts.warning("Đợt " + id + " không còn sửa được (" + Formats.label(fresh.detail().status()) + ")");
				display(fresh.detail());
				reload(null);
				return;
			}
			VoucherBatchEditor.open(this, api(), fresh.detail(), com.omegabook.fx.screens.staff.Staff.operating(
					fresh.stores(), fresh.detail().stores().stream().map(StoreDto::storeId).toList())).ifPresent(updated -> {
				Toasts.success("Đã lưu đợt " + id);
				showIfCurrent(++refreshRequest, updated);
				reload(null);
				showWarnings(updated);
			});
		}, "Không tải được đợt: ");
	}

	private record Fresh(VoucherBatchDetailDto detail, List<StoreDto> stores) {
	}

	/** Cảnh báo (không chặn) của đợt vừa lưu: giảm sâu, cộng dồn với khuyến mãi hoá đơn. */
	private void showWarnings(VoucherBatchDetailDto detail) {
		if (detail.warnings() == null || detail.warnings().isEmpty()) {
			return;
		}
		StringBuilder message = new StringBuilder("Đã lưu, nhưng lưu ý:");
		for (VoucherWarningDto warning : detail.warnings()) {
			message.append("\n- ").append(warning.message());
		}
		Dialogs.warning(this, "Cảnh báo về đợt " + detail.batch().batchId(), message.toString());
	}

	private void activate(VoucherBatchDetailDto detail) {
		String message = "Kích hoạt đợt \"" + detail.batch().name() + "\"? Sau khi kích hoạt mới phát hành được mã;"
				+ " chỉ còn sửa được tên, mô tả và ngày kết thúc.";
		StringBuilder notes = new StringBuilder();
		if (detail.counts() == null || detail.counts().total() == 0) {
			notes.append("Đợt chưa có mã nào: có thể sinh hoặc nhập mã sau khi kích hoạt.");
		}
		if (!detail.warnings().isEmpty()) {
			notes.append(notes.isEmpty() ? "" : "\n").append("Lưu ý:");
			detail.warnings().forEach(w -> notes.append("\n- ").append(w.message()));
		}
		if (!Dialogs.confirm(this, "Kích hoạt đợt voucher", message, notes.isEmpty() ? null : notes.toString(),
				"Kích hoạt")) {
			return;
		}
		String id = detail.batch().batchId();
		run(() -> api().activateVoucherBatch(id), "Đã kích hoạt đợt " + id, "Không kích hoạt được: ");
	}

	private void stop(VoucherBatchDetailDto detail) {
		String id = detail.batch().batchId();
		Dialogs.askReason(this, "Dừng đợt voucher", "Dừng đợt \"" + detail.batch().name()
				+ "\" ngay bây giờ? Mọi mã chưa dùng của đợt mất hiệu lực, không chạy lại được. Lí do:")
				.ifPresent(reason -> run(() -> api().stopVoucherBatch(id, reason), "Đã dừng đợt " + id,
						"Không dừng được: "));
	}

	private void delete(VoucherBatchDetailDto detail) {
		String id = detail.batch().batchId();
		if (!Dialogs.confirmDanger(this, "Xoá nháp", "Xoá đợt nháp \"" + detail.batch().name()
				+ "\" cùng mọi mã của đợt?", "Không khôi phục được.", "Xoá nháp")) {
			return;
		}
		closeDetail();
		Tasks.run(() -> api().deleteVoucherBatch(id)).waitCursor(this).onSuccess(done -> {
			Toasts.success("Đã xoá đợt nháp " + id);
			reload(null);
		}).errorPrefix("Không xoá được: ").start();
	}
}
