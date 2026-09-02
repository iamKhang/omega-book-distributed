package com.omegabook.fx.screens.cash;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.cash.CashDropDto;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CashSessionSummaryDto;
import com.omegabook.common.dto.cash.CashTotalsDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.CashSessionStatus;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.sales.cash.CashDialogs;
import com.omegabook.fx.screens.staff.Opener;
import com.omegabook.fx.screens.staff.Staff;
import com.omegabook.fx.screens.staff.StaffParts;
import com.omegabook.fx.screens.staff.StaffStyles;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Action;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.DateRangeFilter;
import com.omegabook.fx.view.Filter;
import com.omegabook.fx.view.FilterChip;
import com.omegabook.fx.view.Form;
import com.omegabook.fx.view.FormDialog;
import com.omegabook.fx.view.ListDetailView;
import com.omegabook.fx.view.ListQuery;

import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;

/**
 * Ca thu ngân (thay {@code CashSession_GUI}, cần "Xem quỹ tiền mặt"): danh sách ca, dòng lệch chưa xử lí được tô màu;
 * chi tiết có tổng tiền nổi bật, thông tin và các bước (mở ca, nộp tiền, kết ca) theo mệnh giá. Giải trình, xác nhận
 * chênh lệch, kết ca / kết ca hộ và in phiếu. Kết ca và giải trình dùng chung hộp thoại với màn hình bán hàng (FX1).
 */
public final class CashSessionsView extends ListDetailView<CashSessionSummaryDto, CashSessionDto> {

	private static final PseudoClass ATTENTION = PseudoClass.getPseudoClass("attention");

	/** Lọc trạng thái như {@code CashSession_GUI}. */
	enum State {
		ALL("Tất cả"), OPEN("Đang mở"), CLOSED("Đã kết ca"), PENDING_REVIEW("Chờ quản lý xác nhận");

		private final String displayName;

		State(String displayName) {
			this.displayName = displayName;
		}

		public String displayName() {
			return displayName;
		}
	}

	/** Một bước trong ca (bảng "Các bước"). */
	record Step(String title, LocalDateTime at, String by, String confirmedBy, Double amount, String counts,
			String note) {
	}

	private final FilterChip<String> store = new FilterChip<>("Cửa hàng", List.of(Choice.all("Tất cả cửa hàng")));
	private final FilterChip<State> state = new FilterChip<>("Trạng thái",
			List.of(new Choice<>("Tất cả", State.ALL), new Choice<>(State.OPEN.displayName(), State.OPEN),
					new Choice<>(State.CLOSED.displayName(), State.CLOSED),
					new Choice<>(State.PENDING_REVIEW.displayName(), State.PENDING_REVIEW)));
	private final DateRangeFilter dates = new DateRangeFilter("Ngày");
	private final Opener opener = new Opener();

	public CashSessionsView() {
		StaffStyles.apply(this);
		setId("cash-sessions-view");
		build();
		var base = table().getRowFactory();
		table().setRowFactory(view -> {
			TableRow<CashSessionSummaryDto> row = base.call(view);
			row.itemProperty().addListener((obs, old, item) -> row.pseudoClassStateChanged(ATTENTION,
					item != null && CashRules.attention(item)));
			return row;
		});
		Tasks.call(() -> api().stores())
				.onSuccess(result -> store.setChoices(
						Staff.storeChoices(result, "Tất cả cửa hàng", Permission.CASH_VIEW)))
				.errorPrefix("Không tải được danh sách cửa hàng: ").start();
	}

	private static String me() {
		return ClientContext.employee() == null ? null : ClientContext.employee().employeeId();
	}

	private static boolean manage(CashSessionDto s) {
		return s != null && ClientContext.canAt(Permission.CASH_MANAGE, s.storeId());
	}

	@Override
	protected String title() {
		return "Ca thu ngân";
	}

	@Override
	protected String subtitle() {
		return "Tiền đầu ca, nộp giữa ca, kết ca và chênh lệch của từng quầy";
	}

	@Override
	protected boolean textSearch() {
		return false;
	}

	@Override
	protected List<Filter> filters() {
		List<Filter> list = new ArrayList<>();
		if (Staff.canChoose(Permission.CASH_VIEW)) {
			list.add(store);
		}
		list.add(state);
		list.add(dates);
		return list;
	}

	@Override
	protected List<TableColumn<CashSessionSummaryDto, ?>> columns() {
		return List.of(Columns.text("Mã ca", CashSessionSummaryDto::sessionId, 100),
				Columns.date("Ngày", CashSessionSummaryDto::businessDate),
				Columns.text("Cửa hàng", s -> StaffParts.text(s.storeName()), 130),
				Columns.text("Quầy", s -> StaffParts.text(s.registerName()), 110),
				Columns.badge("Trạng thái", CashSessionSummaryDto::status,
						status -> status == CashSessionStatus.OPEN ? Tone.INFO : Tone.NEUTRAL, 100),
				Columns.text("Người mở ca", s -> StaffParts.text(s.openedByName()), 140),
				Columns.dateTime("Mở lúc", CashSessionSummaryDto::openedAt),
				Columns.dateTime("Kết lúc", CashSessionSummaryDto::closedAt),
				Columns.formatted("Tiền đếm", CashSessionSummaryDto::counted, v -> v == null ? "" : Formats.money(v),
						110),
				StaffParts.variance("Chênh lệch", CashSessionSummaryDto::variance, 120),
				Columns.badge("Xử lí chênh lệch", s -> CashRules.handling(s).isEmpty() ? null : CashRules.handling(s),
						CashRules::handlingTone, 170));
	}

	@Override
	protected PageResponse<CashSessionSummaryDto> search(ListQuery query, int page, int size) {
		State value = query.value(state);
		DateRangeFilter.Range range = query.range(dates);
		CashSessionStatus status = value == State.OPEN ? CashSessionStatus.OPEN
				: value == State.CLOSED ? CashSessionStatus.CLOSED : null;
		return api().cashSessions(query.value(store), null, status, value == State.PENDING_REVIEW, range.from(),
				range.to(), page, size);
	}

	@Override
	protected String idOf(CashSessionSummaryDto item) {
		return item.sessionId();
	}

	@Override
	protected CashSessionDto load(CashSessionSummaryDto item) {
		return api().cashSession(item.sessionId());
	}

	@Override
	protected String detailId(CashSessionDto value) {
		return value.sessionId();
	}

	@Override
	protected String detailTitle(CashSessionDto value) {
		return "Ca " + value.sessionId();
	}

	@Override
	protected double drawerWidth() {
		return 820;
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.CASH_SESSIONS), "Chưa có ca thu ngân nào",
				"Ca được mở ở màn hình bán hàng, mỗi quầy một ca.");
	}

	// ---------------------------------------------------------------- chi tiết

	static List<Step> steps(CashSessionDto s) {
		List<Step> steps = new ArrayList<>();
		steps.add(new Step("Mở ca", s.openedAt(), s.openedByName(), "", s.openingCounted(),
				CashRules.counts(s.openingCounts()), s.openingNote()));
		for (CashDropDto drop : s.drops() == null ? List.<CashDropDto>of() : s.drops()) {
			steps.add(new Step("Nộp tiền " + drop.dropId(), drop.createdAt(), drop.createdByName(),
					drop.approvedByName(), drop.amount(), CashRules.counts(drop.counts()), drop.note()));
		}
		if (s.closedAt() != null) {
			steps.add(new Step(s.closedOnBehalf() ? "Kết ca (kết hộ)" : "Kết ca", s.closedAt(), s.closedByName(),
					s.witnessName(), s.counted(), CashRules.counts(s.closingCounts()), s.closingNote()));
		}
		return steps;
	}

	@Override
	protected Node detail(CashSessionDto s) {
		boolean open = s.status() == CashSessionStatus.OPEN;
		StatusBadge badge = new StatusBadge(Formats.label(s.status()), open ? Tone.INFO : Tone.NEUTRAL);
		VBox box = new VBox(StaffParts.hero(null, "Ca " + s.sessionId(), badge,
				StaffParts.text(s.registerName()) + " · " + StaffParts.text(s.storeName()) + " · ngày "
						+ Formats.date(s.businessDate())));

		if (!open) {
			Tone tone = StaffParts.varianceTone(s.variance());
			box.getChildren().add(StaffParts.totalBar(
					StaffParts.total("cash-expected", "Tiền phải có", StaffParts.money(s.expected()), Tone.NEUTRAL),
					StaffParts.total("cash-counted", "Tiền đếm được", StaffParts.money(s.counted()), Tone.ACCENT),
					StaffParts.total("cash-variance", "Chênh lệch",
							s.variance() == null ? "—" : StaffParts.varianceText(s.variance()), tone)));
		} else {
			box.getChildren().add(StaffParts.callout(Icons.INFO,
					"Ca đang mở: tiền phải có và chênh lệch chỉ hiện sau khi kết ca (đếm mù).", Tone.INFO));
		}
		if (CashRules.pendingReview(s)) {
			box.getChildren().add(StaffParts.callout(Icons.WARNING, s.explanation() == null
					? "Chênh lệch vượt ngưỡng: thu ngân cần ghi lí do, rồi quản lý xác nhận trước khi kết toán ngày."
					: "Chênh lệch vượt ngưỡng: chờ quản lý xác nhận trước khi kết toán ngày.", Tone.WARNING));
		} else if (CashRules.hasVariance(s) && s.explanation() == null) {
			box.getChildren().add(StaffParts.callout(Icons.WARNING, "Ca có chênh lệch nhưng chưa ghi lí do.",
					Tone.WARNING));
		}

		var grid = grid().field("Cửa hàng, quầy", StaffParts.text(s.storeName()) + " - " + s.registerName())
				.field("Trạng thái", Formats.label(s.status()) + " (ngày " + Formats.date(s.businessDate()) + ")")
				.field("Mở ca", s.openedByName() + " lúc " + Formats.dateTime(s.openedAt()))
				.field("Tiền đầu ca", CashRules.opening(s));
		if (s.closedAt() != null) {
			grid.field("Kết ca", StaffParts.text(s.closedByName()) + " lúc " + Formats.dateTime(s.closedAt())
					+ (s.closedOnBehalf() ? " (kết hộ)" : ""));
			grid.field("Người đồng kiểm", s.witnessName());
		}
		CashTotalsDto totals = s.totals();
		if (totals != null) {
			grid.field("Tiền mặt bán hàng", Formats.money(totals.cashSales()) + " (" + totals.billCount() + " hoá đơn)")
					.field("Tiền mặt đổi hàng", Formats.money(totals.cashExchange()))
					.field("Thu ATM", Formats.money(totals.atmIn()))
					.field("Chuyển khoản PayOS (không vào két)", Formats.money(totals.payosSales()))
					.field("Ví MoMo (không vào két)", Formats.money(totals.momoSales()))
					.field("Đã nộp giữa ca", Formats.money(totals.drops()));
		}
		if (s.keptFloat() != null) {
			grid.field("Để lại / nộp", Formats.money(s.keptFloat()) + " / " + StaffParts.money(s.handedOver()));
		}
		if (s.explanation() != null) {
			grid.wide("Lí do chênh lệch", s.explanation());
		}
		if (s.reviewedByName() != null) {
			grid.wide("Quản lý xác nhận", s.reviewedByName() + " lúc " + Formats.dateTime(s.reviewedAt()) + ": "
					+ StaffParts.text(s.reviewNote()));
		} else if (s.needsReview()) {
			grid.wide("Quản lý xác nhận", "Chờ quản lý xác nhận (chênh lệch vượt ngưỡng)");
		}
		box.getChildren().add(StaffParts.section("Thông tin", grid));

		List<TableColumn<Step, ?>> columns = List.of(Columns.text("Bước", Step::title, 140),
				Columns.dateTime("Thời gian", Step::at), Columns.text("Người thực hiện", st -> StaffParts.text(st.by()), 140),
				Columns.text("Người xác nhận", st -> StaffParts.text(st.confirmedBy()), 140),
				Columns.formatted("Số tiền", Step::amount, v -> v == null ? "" : Formats.money(v), 110),
				Columns.text("Theo mệnh giá", Step::counts, 260), Columns.text("Ghi chú", st -> StaffParts.text(st.note()), 160));
		box.getChildren().add(StaffParts.section("Các bước", StaffParts.table("cash-steps", steps(s), columns, 8)));
		box.getStyleClass().add("ob-doc");
		return StaffStyles.apply(box);
	}

	// ---------------------------------------------------------------- thao tác

	@Override
	protected List<Action<CashSessionDto>> actions() {
		return List.of(
				Action.<CashSessionDto>onItem("Giải trình chênh lệch", Icons.EDIT, this::explain)
						.visibleWhen(CashRules::hasVariance)
						.enabledWhen(s -> CashRules.canExplain(s, manage(s), me()),
								"Chỉ người trong ca hoặc người có quyền \"" + Permission.CASH_MANAGE.displayName()
										+ "\" tại cửa hàng"),
				Action.<CashSessionDto>onItem("Xác nhận chênh lệch", Icons.SUCCESS, this::review)
						.requires(Permission.CASH_MANAGE).visibleWhen(CashRules::pendingReview)
						.enabledWhen(s -> CashRules.canReview(s, manage(s), me()),
								"Cần ghi lí do chênh lệch trước khi quản lý xác nhận; người mở ca không tự xác nhận")
						.primary(),
				Action.<CashSessionDto>onItem("Kết ca", Icons.LOCK, this::close)
						.visibleWhen(s -> s.status() == CashSessionStatus.OPEN)
						.enabledWhen(s -> CashRules.canClose(s, manage(s), me()),
								"Kết ca hộ cần quyền \"" + Permission.CASH_MANAGE.displayName() + "\" tại cửa hàng")
						.primary(),
				Action.<CashSessionDto>onItem("In phiếu", Icons.PRINT, CashDialogs::print));
	}

	private void explain(CashSessionDto s) {
		opener.run(() -> CashDialogs.explain(this, s).ifPresent(saved -> {
			Toasts.success("Đã ghi lí do chênh lệch");
			display(saved);
			reload(saved.sessionId());
		}));
	}

	private void review(CashSessionDto s) {
		opener.run(() -> {
			TextArea note = new TextArea();
			note.setId("cash-review-note");
			note.setPrefRowCount(3);
			note.setWrapText(true);
			Form form = new Form(1);
			form.add("Ý kiến xử lí", note).required();
			VBox content = new VBox(Ui.SPACE_3,
					StaffParts.callout(Icons.WARNING, "Ca " + s.sessionId() + " - " + s.registerName() + " - "
							+ s.openedByName() + "\nChênh lệch: " + StaffParts.varianceText(s.variance())
							+ "\nLí do của thu ngân: " + StaffParts.text(s.explanation()),
							StaffParts.varianceTone(s.variance())),
					form);
			content.setPrefWidth(480);
			FormDialog<CashSessionDto> dialog = FormDialog.create(this, "Xác nhận chênh lệch",
					StaffStyles.apply(content), "Xác nhận", () -> {
						if (note.getText().isBlank()) {
							return form.invalid(note, "Vui lòng nhập ý kiến xử lí");
						}
						String text = note.getText().strip();
						return () -> api().reviewCashSession(s.sessionId(), text);
					});
			dialog.dialog().getDialogPane().setId("cash-review-dialog");
			dialog.dialog().setOnShown(e -> note.requestFocus());
			dialog.dialog().showAndWait().ifPresent(saved -> {
				Toasts.success("Đã xác nhận chênh lệch của ca " + saved.sessionId());
				display(saved);
				reload(saved.sessionId());
			});
		});
	}

	private void close(CashSessionDto s) {
		opener.run(this, () -> api().cashSession(s.sessionId()), fresh -> {
			if (fresh.status() != CashSessionStatus.OPEN) {
				Toasts.info("Ca " + fresh.sessionId() + " đã được kết");
				display(fresh);
				reload(fresh.sessionId());
				return;
			}
			CashDialogs.close(this, new CashDialogs.SessionRef(fresh.sessionId(), fresh.storeId(),
					fresh.registerName(), fresh.openedById(), fresh.openedByName(), fresh.openedAt()), closed -> {
						display(closed);
						reload(closed.sessionId());
					});
		}, "Không tải được ca: ");
	}
}
