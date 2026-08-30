package com.omegabook.fx.screens.promotions.program;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.catalog.PromotionDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.promotion.PromotionDetailDto;
import com.omegabook.common.dto.promotion.PromotionLogDto;
import com.omegabook.common.dto.promotion.PromotionProductDto;
import com.omegabook.common.dto.promotion.PromotionSummaryDto;
import com.omegabook.common.dto.promotion.PromotionWarningDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.PromotionAction;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.PromotionStatus;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.promotions.Opener;
import com.omegabook.fx.screens.promotions.PromoParts;
import com.omegabook.fx.screens.promotions.PromoStyles;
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

import atlantafx.base.theme.Styles;
import javafx.collections.FXCollections;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.VBox;

/**
 * Chương trình khuyến mãi (thay {@code Promotion_GUI}): một danh sách cho cả khuyến mãi sản phẩm và hoá đơn (lọc loại,
 * trạng thái, cửa hàng), nhãn trạng thái màu và khoảng ngày; chi tiết trong ngăn kéo có câu tóm tắt chương trình làm
 * gì, cảnh báo, sản phẩm, lịch sử. Mọi nhân viên xem được; thêm, sửa, kích hoạt, dừng, xoá nháp cần quyền quản lí
 * khuyến mãi ở mọi cửa hàng chương trình áp dụng (server kiểm tra lại).
 */
public final class PromotionsView extends ListDetailView<PromotionSummaryDto, PromotionDetailDto> {

	private static final String NO_RIGHT = "Cần quyền quản lí khuyến mãi ở mọi cửa hàng của chương trình";

	private final FilterChip<PromotionKind> kind = FilterChip.ofEnum("Loại", PromotionKind.values());
	private final FilterChip<PromotionStatus> status = FilterChip.ofEnum("Trạng thái", PromotionStatus.values());
	private final FilterChip<String> store = new FilterChip<>("Áp dụng tại", List.of(Choice.all("Tất cả")));
	private final Opener opener = new Opener();
	private List<StoreDto> stores = List.of();

	public PromotionsView() {
		PromoStyles.apply(this);
		setId("promotions-view");
		build();
		Tasks.call(() -> api().stores()).onSuccess(loaded -> {
			stores = List.copyOf(loaded);
			List<Choice<String>> choices = new ArrayList<>();
			choices.add(Choice.all("Tất cả"));
			loaded.forEach(s -> choices.add(new Choice<>(s.name(), s.storeId())));
			store.setChoices(choices);
			if (shown() != null) {
				display(shown());
			}
		}).errorPrefix("Không tải được danh sách cửa hàng: ").start();
	}

	@Override
	protected String title() {
		return "Chương trình khuyến mãi";
	}

	@Override
	protected String subtitle() {
		return "Giảm giá theo sản phẩm hoặc theo hoá đơn, theo thời gian và cửa hàng";
	}

	@Override
	protected String searchHint() {
		return "Mã hoặc tên chương trình";
	}

	@Override
	protected List<Filter> filters() {
		return List.of(kind, status, store);
	}

	@Override
	protected List<TableColumn<PromotionSummaryDto, ?>> columns() {
		return List.of(Columns.text("Mã", s -> s.promotion().promotionId(), 130),
				Columns.text("Tên chương trình", s -> s.promotion().name(), 240),
				Columns.label("Loại", s -> s.promotion().kind(), 150),
				Columns.text("Mức giảm", s -> PromotionText.discount(s.promotion()), 130),
				Columns.text("Điều kiện", PromotionText::conditions, 200),
				Columns.text("Thời gian",
						s -> PromotionText.period(s.promotion().startedDate(), s.promotion().endedDate()), 190),
				Columns.text("Áp dụng tại", s -> PromotionText.where(s.allStores(), s.storeNames()), 180),
				Columns.badge("Trạng thái", PromotionSummaryDto::status, PromotionText::tone, 120));
	}

	@Override
	protected PageResponse<PromotionSummaryDto> search(ListQuery query, int page, int size) {
		return api().promotions(query.text(), query.value(kind), query.value(status), query.value(store), page, size);
	}

	@Override
	protected String idOf(PromotionSummaryDto item) {
		return item.promotion().promotionId();
	}

	@Override
	protected PromotionDetailDto load(PromotionSummaryDto item) {
		return api().promotion(item.promotion().promotionId());
	}

	@Override
	protected String detailId(PromotionDetailDto value) {
		return value.promotion().promotionId();
	}

	@Override
	protected String detailTitle(PromotionDetailDto value) {
		return "Chương trình " + value.promotion().promotionId();
	}

	@Override
	protected double drawerWidth() {
		return 760;
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.PROMOTIONS), "Chưa có chương trình khuyến mãi",
				"Tạo chương trình giảm giá cho sản phẩm hoặc cho hoá đơn; lưu nháp rồi kích hoạt khi sẵn sàng.");
	}

	// ---------------------------------------------------------------- chi tiết

	@Override
	protected Node detail(PromotionDetailDto detail) {
		PromotionDto p = detail.promotion();
		StatusBadge badge = new StatusBadge(Formats.label(detail.status()), PromotionText.tone(detail.status()));
		badge.setId("promo-status");
		StatusBadge kindBadge = new StatusBadge(p.kind().displayName(), Tone.ACCENT);
		VBox box = new VBox(PromoParts.hero(p.name(), p.promotionId(), badge, kindBadge));

		PromotionText.Draft draft = PromotionText.Draft.of(detail);
		Label headline = Ui.label(PromotionText.headline(draft), "promo-preview-text");
		headline.setId("promo-summary");
		headline.setWrapText(true);
		VBox summary = new VBox(Ui.SPACE_1, Ui.label("CHƯƠNG TRÌNH NÀY", "promo-preview-label"), headline);
		for (String line : PromotionText.details(draft)) {
			Label label = Ui.label("• " + line, "promo-preview-sub");
			label.setWrapText(true);
			summary.getChildren().add(label);
		}
		summary.getStyleClass().add("promo-preview");
		box.getChildren().add(summary);

		String timing = PromotionText.timing(detail.status(), p.startedDate(), p.endedDate(), LocalDate.now());
		box.getChildren().add(PromoParts.stats(
				PromoParts.stat("promo-discount-value", PromotionText.discount(p), "Mức giảm", Tone.ACCENT),
				p.kind() == PromotionKind.PRODUCT
						? PromoParts.stat("promo-product-total", Formats.number(detail.products().size()),
								"Sản phẩm", null)
						: PromoParts.stat("promo-min-value",
								p.minSubtotal() > 0 ? Formats.money(p.minSubtotal()) : "Mọi đơn", "Đơn tối thiểu",
								null),
				PromoParts.stat("promo-period", PromotionText.period(p.startedDate(), p.endedDate()),
						timing.isEmpty() ? "Thời gian (tính cả hai ngày)" : timing, null)));

		var grid = grid().field("Áp dụng tại", detail.allStores() ? "Toàn chuỗi"
				: String.join(", ", detail.stores().stream().map(StoreDto::name).toList()));
		if (p.kind() == PromotionKind.PRODUCT) {
			grid.field("Đổi trả", p.allowReturns() ? "Cho đổi trả" : "Không đổi trả (chỉ đổi hàng lỗi 1-1)");
		} else {
			grid.field("Giảm tối đa", p.maxDiscount() == null ? "Không giới hạn" : Formats.money(p.maxDiscount()))
					.field("Đối tượng", PromotionText.audience(p.membersOnly(), p.minimumRank()))
					.field("Hàng đang giảm giá", p.excludeDiscountedItems() ? "Không tính vào đơn, không giảm thêm"
							: "Vẫn tính và được giảm thêm");
		}
		grid.wide("Mô tả", detail.description());
		if (detail.stoppedAt() != null) {
			grid.field("Dừng lúc", Formats.dateTime(detail.stoppedAt()) + " bởi " + Formats.text(detail.stoppedByName()))
					.field("Lí do dừng", detail.stopReason());
		}
		box.getChildren().add(PromoParts.section("Thông tin", grid));

		if (!detail.warnings().isEmpty()) {
			VBox warnings = new VBox(Ui.SPACE_2);
			warnings.setId("promo-warnings");
			for (PromotionWarningDto warning : detail.warnings()) {
				warnings.getChildren().add(PromoParts.callout(Icons.WARNING, warningText(warning), Tone.WARNING));
			}
			box.getChildren().add(PromoParts.section("Cảnh báo (" + detail.warnings().size() + ")", warnings));
		}
		if (p.kind() == PromotionKind.PRODUCT) {
			box.getChildren().add(PromoParts.section("Sản phẩm (" + detail.products().size() + ")",
					productTable(detail.products())));
		}
		box.getChildren().add(PromoParts.section("Lịch sử", PromoParts.timeline("promo-history",
				detail.history().stream().map(PromotionsView::event).toList(), "Chưa có thao tác nào")));
		box.getStyleClass().add("promo-detail");
		return box;
	}

	static String warningText(PromotionWarningDto warning) {
		String type = "OVERLAP".equals(warning.type()) ? "Trùng chương trình" : "Dưới giá vốn";
		String product = warning.productId() == null ? ""
				: " · " + warning.productId() + (warning.productName() == null ? "" : " " + warning.productName());
		return type + product + ": " + warning.message();
	}

	private static PromoParts.Event event(PromotionLogDto log) {
		Tone tone = switch (log.action() == null ? PromotionAction.UPDATED : log.action()) {
		case CREATED -> Tone.NEUTRAL;
		case UPDATED -> Tone.INFO;
		case ACTIVATED -> Tone.SUCCESS;
		case STOPPED -> Tone.DANGER;
		};
		return new PromoParts.Event(Formats.label(log.action()),
				Formats.dateTime(log.at()) + " · " + Formats.text(log.employeeName()), log.detail(), tone);
	}

	private static TableView<PromotionProductDto> productTable(List<PromotionProductDto> rows) {
		TableView<PromotionProductDto> table = new TableView<>(FXCollections.observableArrayList(rows));
		table.setId("promo-detail-products");
		table.getStyleClass().addAll("ob-table", Styles.STRIPED, Styles.BORDERED);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		TableColumn<PromotionProductDto, Number> promo = Columns.money("Giá khuyến mãi",
				PromotionProductDto::promotionPrice, 110);
		promo.setCellFactory(c -> new TableCell<>() {
			{
				getStyleClass().add("money");
			}

			@Override
			protected void updateItem(Number item, boolean empty) {
				super.updateItem(item, empty);
				getStyleClass().remove("promo-below-cost");
				PromotionProductDto row = empty ? null : getTableRow().getItem();
				setText(empty || item == null ? null : Formats.money(item.doubleValue()));
				if (row != null && row.costPrice() != null && row.promotionPrice() < row.costPrice()) {
					getStyleClass().add("promo-below-cost");
				}
			}
		});
		table.getColumns().setAll(List.of(Columns.text("Mã sản phẩm", PromotionProductDto::productId, 110),
				Columns.text("Tên sản phẩm", PromotionProductDto::name, 220),
				Columns.money("Giá bán", PromotionProductDto::price, 100), promo,
				Columns.formatted("Giá vốn", PromotionProductDto::costPrice, Formats::money, 100)));
		double height = 36 * Math.max(1, Math.min(rows.size(), 10)) + 40;
		table.setFixedCellSize(36);
		table.setPrefHeight(height);
		table.setMinHeight(height);
		table.setPlaceholder(Ui.label("Chưa có sản phẩm nào", "text-muted"));
		return table;
	}

	// ---------------------------------------------------------------- quyền, thao tác

	/** Có quyền quản lí khuyến mãi ở mọi cửa hàng chương trình áp dụng (toàn chuỗi: mọi cửa hàng). */
	boolean canManage(PromotionDetailDto detail) {
		if (detail == null) {
			return false;
		}
		if (detail.allStores()) {
			return !stores.isEmpty()
					&& stores.stream().allMatch(s -> ClientContext.canAt(Permission.PROMOTION_MANAGE, s.storeId()));
		}
		return detail.stores().stream().allMatch(s -> ClientContext.canAt(Permission.PROMOTION_MANAGE, s.storeId()));
	}

	private static boolean is(PromotionDetailDto detail, PromotionStatus... statuses) {
		return detail != null && List.of(statuses).contains(detail.status());
	}

	@Override
	protected List<Action<PromotionDetailDto>> actions() {
		return List.of(
				Action.<PromotionDetailDto>global("Khuyến mãi sản phẩm", Icons.ADD,
						() -> create(PromotionKind.PRODUCT)).requires(Permission.PROMOTION_MANAGE).primary(),
				Action.<PromotionDetailDto>global("Khuyến mãi hoá đơn", Icons.ADD, () -> create(PromotionKind.ORDER))
						.requires(Permission.PROMOTION_MANAGE),
				Action.<PromotionDetailDto>onItem("Sửa", Icons.EDIT, this::edit).requires(Permission.PROMOTION_MANAGE)
						.visibleWhen(d -> PromotionRules.editable(d.status())).enabledWhen(this::canManage, NO_RIGHT),
				Action.<PromotionDetailDto>onItem("Kích hoạt", Icons.SAVE, this::activate)
						.requires(Permission.PROMOTION_MANAGE).visibleWhen(d -> is(d, PromotionStatus.DRAFT))
						.enabledWhen(this::canManage, NO_RIGHT).primary(),
				Action.<PromotionDetailDto>onItem("Dừng", Icons.CLOSE, this::stop).requires(Permission.PROMOTION_MANAGE)
						.visibleWhen(d -> is(d, PromotionStatus.SCHEDULED, PromotionStatus.RUNNING))
						.enabledWhen(this::canManage, NO_RIGHT).danger(),
				Action.<PromotionDetailDto>onItem("Xoá nháp", Icons.DELETE, this::delete)
						.requires(Permission.PROMOTION_MANAGE).visibleWhen(d -> is(d, PromotionStatus.DRAFT))
						.enabledWhen(this::canManage, NO_RIGHT).danger());
	}

	private void create(PromotionKind newKind) {
		opener.run(this, () -> api().stores(), loaded -> {
			stores = List.copyOf(loaded);
			PromotionEditor.open(this, api(), newKind, null, com.omegabook.fx.screens.staff.Staff.operating(loaded, null))
					.ifPresent(created -> {
				String id = created.promotion().promotionId();
				Toasts.success("Đã lưu nháp chương trình " + id + ". Bấm \"Kích hoạt\" để áp dụng");
				reloadFirstPage(id);
			});
		}, "Không tải được danh sách cửa hàng: ");
	}

	private void edit(PromotionDetailDto shown) {
		String id = shown.promotion().promotionId();
		opener.run(this, () -> new Fresh(api().promotion(id), api().stores()), fresh -> {
			stores = List.copyOf(fresh.stores());
			if (!PromotionRules.editable(fresh.detail().status())) {
				Toasts.warning("Chương trình " + id + " không còn sửa được ("
						+ Formats.label(fresh.detail().status()) + ")");
				display(fresh.detail());
				reload(id);
				return;
			}
			PromotionEditor.open(this, api(), fresh.detail().promotion().kind(), fresh.detail(),
					com.omegabook.fx.screens.staff.Staff.operating(fresh.stores(),
							fresh.detail().stores().stream().map(s -> s.storeId()).toList()))
					.ifPresent(updated -> {
						Toasts.success("Đã lưu chương trình " + id);
						display(updated);
						reload(id);
					});
		}, "Không tải được chương trình: ");
	}

	private record Fresh(PromotionDetailDto detail, List<StoreDto> stores) {
	}

	private void activate(PromotionDetailDto detail) {
		PromotionDto p = detail.promotion();
		StringBuilder message = new StringBuilder("Kích hoạt chương trình \"" + p.name() + "\"? Chương trình áp dụng từ "
				+ PromotionText.period(p.startedDate(), p.endedDate()) + ".");
		String consequence = null;
		if (!detail.warnings().isEmpty()) {
			StringBuilder notes = new StringBuilder("Lưu ý:");
			detail.warnings().stream().limit(8).forEach(w -> notes.append("\n- ").append(warningText(w)));
			if (detail.warnings().size() > 8) {
				notes.append("\n... và ").append(detail.warnings().size() - 8).append(" cảnh báo khác");
			}
			consequence = notes.toString();
		}
		if (!Dialogs.confirm(this, "Kích hoạt khuyến mãi", message.toString(), consequence, "Kích hoạt")) {
			return;
		}
		String id = p.promotionId();
		act(() -> api().activatePromotion(id), "Đã kích hoạt chương trình " + id, "Không kích hoạt được: ");
	}

	private void stop(PromotionDetailDto detail) {
		String id = detail.promotion().promotionId();
		Dialogs.askReason(this, "Dừng khuyến mãi", "Dừng chương trình \"" + detail.promotion().name()
				+ "\" ngay bây giờ? Hoá đơn tính tiền sau lúc này không còn được hưởng. Lí do:")
				.ifPresent(reason -> act(() -> api().stopPromotion(id, reason), "Đã dừng chương trình " + id,
						"Không dừng được: "));
	}

	private void delete(PromotionDetailDto detail) {
		String id = detail.promotion().promotionId();
		if (!Dialogs.confirmDanger(this, "Xoá nháp", "Xoá chương trình nháp \"" + detail.promotion().name() + "\"?",
				"Không khôi phục được.", "Xoá nháp")) {
			return;
		}
		closeDetail();
		Tasks.run(() -> api().deletePromotion(id)).waitCursor(this).onSuccess(done -> {
			Toasts.success("Đã xoá chương trình nháp " + id);
			reload(null);
		}).errorPrefix("Không xoá được: ").start();
	}
}
