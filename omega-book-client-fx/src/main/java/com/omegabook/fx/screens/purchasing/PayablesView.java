package com.omegabook.fx.screens.purchasing;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.payables.SupplierBalanceDto;
import com.omegabook.common.dto.payables.SupplierTransactionDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.SupplierTransactionType;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.inventory.LocalPages;
import com.omegabook.fx.screens.inventory.StockParts;
import com.omegabook.fx.screens.inventory.StockStyles;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.KpiTile;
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

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Công nợ phải trả nhà cung cấp, toàn chuỗi (thay {@code SupplierPayable_GUI}): số còn phải trả, phần quá hạn theo hạn
 * nợ của từng lần nhập (dòng quá hạn tô đỏ), sổ chi tiết phát sinh kèm số dư sau mỗi dòng. Kế toán ghi nhận thanh toán
 * (trừ khoản cũ nhất trước, không trả vượt số nợ); cửa hàng trưởng chỉ xem.
 */
public final class PayablesView extends ListDetailView<SupplierBalanceDto, PayablesView.Detail> {

	/** Chi tiết: công nợ mới nhất và trang đầu của sổ chi tiết. */
	public record Detail(SupplierBalanceDto balance, PageResponse<SupplierTransactionDto> ledger) {
	}

	static final int LEDGER_PAGE = 20;
	private static final PseudoClass OVERDUE = PseudoClass.getPseudoClass("overdue");

	private final FilterChip<Boolean> outstanding = new FilterChip<>("Còn nợ",
			List.of(new Choice<>("Chỉ nhà cung cấp còn nợ", true), new Choice<>("Tất cả", false)));
	private final KpiTile totalTile = new KpiTile("Tổng phải trả", Icons.MONEY);
	private final KpiTile overdueTile = new KpiTile("Quá hạn", Icons.WARNING);
	private final KpiTile countTile = new KpiTile("Nhà cung cấp còn nợ", Icons.feature(Feature.SUPPLIERS));
	private final AtomicInteger totalsRequest = new AtomicInteger();

	public PayablesView() {
		StockStyles.apply(this);
		setId("payables-view");
		totalTile.setId("payables-total");
		overdueTile.setId("payables-overdue");
		countTile.setId("payables-count");
		build();
		HBox kpis = new HBox(Ui.SPACE_3, totalTile, overdueTile, countTile);
		kpis.getStyleClass().add("ob-kpi-row");
		kpis.setPadding(new javafx.geometry.Insets(0, 0, Ui.SPACE_3, 0));
		for (Node tile : kpis.getChildren()) {
			HBox.setHgrow(tile, Priority.ALWAYS);
			((KpiTile) tile).setMaxWidth(Double.MAX_VALUE);
		}
		if (getCenter() instanceof VBox page && page.getChildren().size() > 1) {
			page.getChildren().add(1, kpis);
		}
		var base = table().getRowFactory();
		table().setRowFactory(view -> {
			TableRow<SupplierBalanceDto> row = base.call(view);
			row.itemProperty().addListener((obs, old, item) -> row.pseudoClassStateChanged(OVERDUE,
					item != null && item.overdueAmount() > 0));
			return row;
		});
	}

	@Override
	protected String title() {
		return "Công nợ nhà cung cấp";
	}

	@Override
	protected String subtitle() {
		return "Toàn chuỗi; dòng đỏ có khoản quá hạn. Thanh toán trừ khoản nợ cũ nhất trước";
	}

	@Override
	protected String searchHint() {
		return "Mã hoặc tên nhà cung cấp";
	}

	@Override
	protected List<Filter> filters() {
		return List.of(outstanding);
	}

	@Override
	protected List<TableColumn<SupplierBalanceDto, ?>> columns() {
		return List.of(Columns.text("Mã NCC", SupplierBalanceDto::supplierId, 100),
				Columns.text("Nhà cung cấp", SupplierBalanceDto::supplierName, 240),
				Columns.integer("Số ngày nợ", SupplierBalanceDto::paymentTermDays, 90),
				Columns.money("Còn phải trả", SupplierBalanceDto::balance, 140),
				Columns.formatted("Quá hạn", SupplierBalanceDto::overdueAmount,
						value -> value > 0 ? Formats.money(value) : "", 130),
				Columns.date("Hạn gần nhất", SupplierBalanceDto::nextDueDate),
				Columns.badge("Tình trạng", PayablesView::state, PayablesView::stateTone, 120));
	}

	/** "Quá hạn", "Còn nợ", "Đã trả hết". */
	static String state(SupplierBalanceDto balance) {
		if (balance.overdueAmount() > 0) {
			return "Quá hạn";
		}
		return balance.balance() > 0 ? "Còn nợ" : "Đã trả hết";
	}

	private static Tone stateTone(String state) {
		return switch (state) {
		case "Quá hạn" -> Tone.DANGER;
		case "Còn nợ" -> Tone.WARNING;
		default -> Tone.SUCCESS;
		};
	}

	@Override
	protected PageResponse<SupplierBalanceDto> search(ListQuery query, int page, int size) {
		int request = totalsRequest.incrementAndGet();
		Boolean only = query.value(outstanding);
		List<SupplierBalanceDto> all = api().payables(query.text(), only == null || only);
		double total = all.stream().mapToDouble(SupplierBalanceDto::balance).sum();
		double overdue = all.stream().mapToDouble(SupplierBalanceDto::overdueAmount).sum();
		long owing = all.stream().filter(b -> b.balance() > 0).count();
		Platform.runLater(() -> {
			if (request == totalsRequest.get()) {
				totalTile.value(Formats.money(total));
				overdueTile.value(Formats.money(overdue));
				countTile.value(Formats.number(owing));
			}
		});
		return LocalPages.of(all, page, size);
	}

	@Override
	protected String idOf(SupplierBalanceDto item) {
		return item.supplierId();
	}

	@Override
	protected Detail load(SupplierBalanceDto item) {
		return new Detail(api().payable(item.supplierId()),
				api().payableTransactions(item.supplierId(), 0, LEDGER_PAGE));
	}

	@Override
	protected String detailId(Detail value) {
		return value.balance().supplierId();
	}

	@Override
	protected double drawerWidth() {
		return 1000;
	}

	@Override
	protected String detailTitle(Detail value) {
		return "Công nợ " + value.balance().supplierName();
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.PAYABLES), "Không còn công nợ",
				"Mỗi lần nhận hàng ghi một khoản nợ nhà cung cấp, hạn = ngày nhận + số ngày nợ.");
	}

	@Override
	protected Node detail(Detail detail) {
		SupplierBalanceDto balance = detail.balance();
		VBox box = new VBox(StockParts.docHero(balance.supplierName(),
				new StatusBadge(state(balance), stateTone(state(balance))),
				"Mã " + balance.supplierId() + " · được nợ " + balance.paymentTermDays() + " ngày kể từ ngày nhận"),
				StockParts.totalBar(
						StockParts.total("payable-balance", "Còn phải trả", Formats.money(balance.balance()),
								Tone.ACCENT),
						StockParts.total("payable-overdue", "Quá hạn", Formats.money(balance.overdueAmount()),
								balance.overdueAmount() > 0 ? Tone.DANGER : null),
						StockParts.total(null, "Hạn gần nhất", StockParts.orDash(Formats.date(balance.nextDueDate())),
								dueSoon(balance.nextDueDate()) ? Tone.DANGER : null)));
		box.getStyleClass().add("ob-doc");
		if (balance.overdueAmount() > 0) {
			box.getChildren().add(StockParts.callout(Icons.WARNING, "Có " + Formats.money(balance.overdueAmount())
					+ " đã quá hạn thanh toán. " + PaymentRules.OLDEST_FIRST, Tone.DANGER));
		}
		box.getChildren().add(StockParts.section("Sổ chi tiết công nợ", new Ledger(balance.supplierId(),
				detail.ledger())));
		return box;
	}

	private static boolean dueSoon(LocalDate due) {
		return due != null && due.isBefore(LocalDate.now());
	}

	@Override
	protected List<Action<Detail>> actions() {
		return List.of(Action.<Detail>onItem("Thanh toán", Icons.MONEY, this::pay).requires(Permission.PAYABLE_PAY)
				.enabledWhen(d -> d.balance().balance() > 0, "Nhà cung cấp không còn nợ").primary());
	}

	private void pay(Detail detail) {
		SupplierBalanceDto balance = detail.balance();
		PaymentDialog.open(this, api(), balance).ifPresent(paid -> {
			Toasts.success("Đã ghi nhận thanh toán " + Formats.money(-paid.amount()) + " cho "
					+ balance.supplierName() + ", còn nợ " + Formats.money(paid.balanceAfter()));
			reload(balance.supplierId());
		});
	}

	// ---------------------------------------------------------------- sổ chi tiết

	/** Sổ chi tiết có chia trang riêng; kết quả cũ (đã bấm trang khác) bị bỏ qua. */
	private static final class Ledger extends VBox {
		private final String supplierId;
		private final TableView<SupplierTransactionDto> table;
		private final Label page = Ui.label("", "text-muted");
		private final Button previous = Ui.iconButton(Icons.PREVIOUS, "Trang trước");
		private final Button next = Ui.iconButton(Icons.NEXT, "Trang sau");
		private int current;
		private int request;

		Ledger(String supplierId, PageResponse<SupplierTransactionDto> first) {
			super(Ui.SPACE_2);
			this.supplierId = supplierId;
			table = StockParts.table("payable-ledger", first.content(), columns(), 12);
			page.setId("payable-ledger-page");
			previous.setOnAction(e -> load(current - 1));
			next.setOnAction(e -> load(current + 1));
			getChildren().addAll(table, new HBox(Ui.SPACE_2, page, Ui.spacer(), previous, next));
			render(first);
		}

		private void load(int target) {
			int mine = ++request;
			Tasks.call(() -> api().payableTransactions(supplierId, Math.max(0, target), LEDGER_PAGE))
					.disable(previous, next).onSuccess(result -> {
						if (mine == request) {
							table.getItems().setAll(result.content());
							StockParts.fitHeight(table, result.content().size(), 12);
							render(result);
						}
					}).errorPrefix("Không tải được sổ chi tiết: ").start();
		}

		private void render(PageResponse<SupplierTransactionDto> result) {
			current = result.page();
			page.setText(result.totalPages() == 0 ? "Chưa có phát sinh"
					: "Trang " + (result.page() + 1) + "/" + result.totalPages() + " · "
							+ Formats.number(result.totalElements()) + " dòng");
			previous.setDisable(result.page() <= 0);
			next.setDisable(result.page() + 1 >= result.totalPages());
		}

		private static List<TableColumn<SupplierTransactionDto, ?>> columns() {
			TableColumn<SupplierTransactionDto, Number> amount = new TableColumn<>("Phát sinh");
			amount.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().amount()));
			amount.getStyleClass().add("money");
			amount.setCellFactory(c -> new TableCell<>() {
				{
					getStyleClass().add("money");
				}

				@Override
				protected void updateItem(Number item, boolean empty) {
					super.updateItem(item, empty);
					getStyleClass().removeAll("qty-in", "qty-out");
					if (empty || item == null) {
						setText(null);
						return;
					}
					double value = item.doubleValue();
					setText((value > 0 ? "+" : "") + Formats.money(value));
					// Nợ tăng (nhập hàng) đỏ, nợ giảm (trả hàng, thanh toán) xanh
					getStyleClass().add(value > 0 ? "qty-out" : "qty-in");
				}
			});
			amount.setPrefWidth(130);
			TableColumn<SupplierTransactionDto, Number> after = Columns.money("Số dư sau",
					SupplierTransactionDto::balanceAfter, 130);
			after.getStyleClass().add("balance");
			return List.of(Columns.dateTime("Thời gian", SupplierTransactionDto::createdAt),
					Columns.badge("Loại", SupplierTransactionDto::type, Ledger::tone, 110),
					Columns.text("Chứng từ", SupplierTransactionDto::referenceId, 130), amount, after,
					Columns.date("Hạn thanh toán", SupplierTransactionDto::dueDate),
					Columns.label("Hình thức", SupplierTransactionDto::method, 110),
					Columns.text("Mã giao dịch", SupplierTransactionDto::paymentReference, 120),
					Columns.text("Người ghi", SupplierTransactionDto::employeeName, 130),
					Columns.text("Ghi chú", SupplierTransactionDto::note, 160));
		}

		private static Tone tone(SupplierTransactionType type) {
			return switch (type) {
			case PURCHASE -> Tone.WARNING;
			case RETURN -> Tone.INFO;
			case PAYMENT -> Tone.SUCCESS;
			};
		}
	}
}
