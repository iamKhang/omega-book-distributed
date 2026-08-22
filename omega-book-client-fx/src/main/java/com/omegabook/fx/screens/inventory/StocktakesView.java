package com.omegabook.fx.screens.inventory;

import java.util.List;
import java.util.Optional;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.StocktakeDto;
import com.omegabook.common.dto.inventory.StocktakeLineDto;
import com.omegabook.common.dto.inventory.StocktakeRequest;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StocktakeStatus;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Action;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.DocumentView;
import com.omegabook.fx.view.Filter;
import com.omegabook.fx.view.FormDialog;
import com.omegabook.fx.view.ListQuery;

import javafx.scene.Node;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Kiểm kê (thay {@code Stocktake_GUI}): mở phiếu (toàn bộ, theo loại hoặc danh sách mã), đếm nhiều đợt trên bảng đếm
 * (đếm nhanh +1 mỗi lần quét), cân bằng kho theo phần chênh lệch lúc đếm (sản phẩm chưa đếm giữ nguyên tồn), hoặc
 * huỷ. Đếm chỉ ở cửa hàng gốc; cân bằng, huỷ làm được ở mọi cửa hàng có quyền.
 */
public final class StocktakesView extends DocumentView<StocktakeDto> {

	private final DocFilters filters = new DocFilters(Permission.STOCKTAKE_VIEW, false, StocktakeStatus.OPEN,
			StocktakeStatus.BALANCED, StocktakeStatus.CANCELLED);
	private final Opener opener = new Opener();

	public StocktakesView() {
		StockStyles.apply(this);
		setId("stocktakes-view");
		build();
		filters.loadChoices();
	}

	@Override
	protected String title() {
		return "Kiểm kê";
	}

	@Override
	protected String subtitle() {
		return "Đếm thực tế, ghi nguyên nhân lệch, cân bằng kho theo chênh lệch lúc đếm";
	}

	@Override
	protected String searchHint() {
		return "Mã phiếu kiểm kê";
	}

	@Override
	protected List<Filter> filters() {
		return filters.filters();
	}

	@Override
	protected List<TableColumn<StocktakeDto, ?>> columns() {
		return List.of(Columns.text("Mã phiếu", StocktakeDto::stocktakeId, 140),
				Columns.dateTime("Ngày mở", StocktakeDto::createdAt),
				Columns.text("Cửa hàng", StocktakeDto::storeName, 150),
				Columns.text("Phạm vi", StocktakeDto::scope, 160),
				Columns.badge("Trạng thái", StocktakeDto::status, Tones::stocktake, 120),
				StockParts.progress("Đã đếm", StocktakeDto::countedCount, StocktakeDto::lineCount, 140),
				Columns.formatted("Thừa", StocktakeDto::surplusValue, v -> v == 0 ? "" : Formats.money(v), 110),
				Columns.formatted("Thiếu", StocktakeDto::shortageValue, v -> v == 0 ? "" : Formats.money(v), 110));
	}

	@Override
	protected PageResponse<StocktakeDto> search(ListQuery query, int page, int size) {
		return api().stocktakes(filters.query(query), page, size);
	}

	@Override
	protected StocktakeDto load(String id) {
		return api().stocktake(id);
	}

	@Override
	protected String idOf(StocktakeDto item) {
		return item.stocktakeId();
	}

	@Override
	protected double drawerWidth() {
		return 980;
	}

	@Override
	protected String detailTitle(StocktakeDto value) {
		return "Phiếu kiểm kê " + value.stocktakeId();
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.STOCKTAKES), "Chưa có phiếu kiểm kê",
				"Mở phiếu kiểm kê toàn bộ hoặc một phần, đếm hàng rồi cân bằng kho theo số đếm.");
	}

	@Override
	protected Node detail(StocktakeDto item) {
		VBox box = new VBox(
				StockParts.docHero(item.stocktakeId(),
						new StatusBadge(Formats.label(item.status()), Tones.stocktake(item.status())),
						item.storeName() + " · " + StockParts.text(item.scope())),
				new StatusTimeline(StatusTimeline.stocktake(item)),
				StockParts.stats(
						StockParts.stat(item.countedCount() + "/" + item.lineCount(), "Sản phẩm đã đếm"),
						StockParts.stat(StockParts.signed(item.surplusQuantity()), "Thừa · "
								+ Formats.money(item.surplusValue()), item.surplusQuantity() > 0 ? Tone.SUCCESS : null),
						StockParts.stat(StockParts.signed(-item.shortageQuantity()), "Thiếu · "
								+ Formats.money(item.shortageValue()), item.shortageQuantity() > 0 ? Tone.DANGER : null)));
		if (item.status() == StocktakeStatus.OPEN) {
			List<String> missing = CountSheet.missingReasons(item);
			if (!missing.isEmpty()) {
				box.getChildren().add(StockParts.callout(Icons.WARNING, missing.size()
						+ " sản phẩm bị lệch chưa ghi nguyên nhân; cần ghi trước khi cân bằng kho.", Tone.WARNING));
			}
		}
		var grid = grid().field("Cửa hàng", item.storeName()).field("Phạm vi", item.scope())
				.field("Người mở", item.createdByName() + " lúc " + Formats.dateTime(item.createdAt()));
		if (item.closedAt() != null) {
			grid.field(item.status() == StocktakeStatus.CANCELLED ? "Người huỷ" : "Người cân bằng",
					StockParts.text(item.closedByName()) + " lúc " + Formats.dateTime(item.closedAt()));
		}
		grid.wide("Ghi chú", item.note());
		box.getChildren().addAll(StockParts.section("Thông tin", grid),
				StockParts.section("Bảng đếm (" + item.lines().size() + ")",
						StockParts.table("stocktake-lines", item.lines(), lineColumns(), 14)));
		box.getStyleClass().add("ob-doc");
		return box;
	}

	private static List<TableColumn<StocktakeLineDto, ?>> lineColumns() {
		return List.of(Columns.text("Mã sản phẩm", StocktakeLineDto::productId, 100),
				Columns.text("Tên sản phẩm", StocktakeLineDto::productName, 220),
				Columns.formatted("Tồn hệ thống", StocktakeLineDto::systemQuantity,
						v -> v == null ? "" : Formats.number(v), 100),
				Columns.formatted("Thực đếm", StocktakeLineDto::countedQuantity,
						v -> v == null ? "" : Formats.number(v), 80),
				StockParts.signed("Chênh lệch", StocktakeLineDto::difference, 90, false),
				Columns.formatted("Giá trị lệch", StocktakeLineDto::differenceValue,
						v -> v == null || v == 0 ? "" : Formats.money(v), 110),
				Columns.text("Nguyên nhân", StocktakeLineDto::reason, 180),
				Columns.text("Người đếm", l -> l.countedByName() == null ? ""
						: l.countedByName() + " " + Formats.dateTime(l.countedAt()), 170));
	}

	// ---------------------------------------------------------------- thao tác

	private static boolean isOpen(StocktakeDto item) {
		return item != null && item.status() == StocktakeStatus.OPEN;
	}

	@Override
	protected List<Action<StocktakeDto>> actions() {
		return List.of(Action.<StocktakeDto>global("Mở phiếu kiểm kê", Icons.ADD, this::create)
				.requires(Permission.STOCKTAKE_OPEN).primary(),
				Action.<StocktakeDto>onItem("Đếm hàng", Icons.EDIT, this::count).requires(Permission.STOCKTAKE_COUNT)
						.visibleWhen(StocktakesView::isOpen)
						.enabledWhen(s -> Stores.isHome(s.storeId()), "Chỉ đếm được ở cửa hàng của mình").primary(),
				Action.<StocktakeDto>onItem("Cân bằng kho", Icons.SAVE, this::balance)
						.requires(Permission.STOCKTAKE_BALANCE).visibleWhen(StocktakesView::isOpen)
						.enabledWhen(s -> Stores.canAt(Permission.STOCKTAKE_BALANCE, s.storeId()),
								"Không có quyền cân bằng kho ở cửa hàng này"),
				Action.<StocktakeDto>onItem("Huỷ phiếu", Icons.DELETE, this::cancel)
						.requires(Permission.STOCKTAKE_BALANCE).visibleWhen(StocktakesView::isOpen)
						.enabledWhen(s -> Stores.canAt(Permission.STOCKTAKE_BALANCE, s.storeId()),
								"Không có quyền huỷ phiếu kiểm kê ở cửa hàng này")
						.danger());
	}

	private void create() {
		opener.run(() -> openNew(this, api()).ifPresent(opened -> {
			Toasts.success("Đã mở phiếu " + opened.stocktakeId() + " với " + opened.lineCount() + " sản phẩm");
			reloadFirstPage(opened.stocktakeId());
		}));
	}

	static Optional<StocktakeDto> openNew(Node owner, OmegaBookApi api) {
		ToggleGroup group = new ToggleGroup();
		RadioButton all = new RadioButton("Toàn bộ sản phẩm của cửa hàng");
		all.setId("stocktake-scope-all");
		RadioButton byKind = new RadioButton("Theo loại");
		byKind.setId("stocktake-scope-kind");
		RadioButton byList = new RadioButton("Theo danh sách mã sản phẩm");
		byList.setId("stocktake-scope-list");
		for (RadioButton radio : List.of(all, byKind, byList)) {
			radio.setToggleGroup(group);
		}
		all.setSelected(true);
		ChoiceField<ProductKind> kind = new ChoiceField<>(Choice.ofEnum(null, ProductKind.values()));
		kind.setId("stocktake-kind");
		kind.getSelectionModel().selectFirst();
		kind.disableProperty().bind(byKind.selectedProperty().not());
		TextArea ids = new TextArea();
		ids.setId("stocktake-ids");
		ids.setPromptText("Mã sản phẩm cách nhau bởi dấu phẩy, khoảng trắng hoặc xuống dòng");
		ids.setPrefRowCount(5);
		ids.disableProperty().bind(byList.selectedProperty().not());
		TextField note = new TextField();
		note.setId("stocktake-note");
		note.setPromptText("Ví dụ: kiểm kê cuối quý");
		HBox kindRow = new HBox(Ui.SPACE_3, byKind, kind);
		kindRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
		VBox scope = new VBox(Ui.SPACE_2, all, kindRow, byList, ids);
		scope.getStyleClass().add("ob-terms");
		VBox content = new VBox(Ui.SPACE_3, StockParts.field("Phạm vi kiểm kê", scope),
				StockParts.field("Ghi chú", note), StockParts.callout(Icons.INFO, "Phiếu chụp danh sách sản phẩm lúc"
						+ " mở; tồn hệ thống của từng dòng được chụp lúc lưu số đếm.", Tone.INFO));
		content.getStyleClass().add("ob-doc-form");
		content.setPrefWidth(560);
		StockStyles.apply(content);
		@SuppressWarnings("unchecked")
		FormDialog<StocktakeDto>[] form = new FormDialog[1];
		form[0] = FormDialog.create(owner, "Mở phiếu kiểm kê", content, "Mở phiếu", () -> {
			ProductKind selectedKind = byKind.isSelected() ? kind.selectedValue() : null;
			List<String> list = List.of();
			if (byList.isSelected()) {
				list = CountSheet.parseIds(ids.getText());
				if (list.isEmpty()) {
					form[0].error("Nhập ít nhất một mã sản phẩm");
					ids.requestFocus();
					return null;
				}
			}
			StocktakeRequest request = new StocktakeRequest(selectedKind, list,
					StockRequests.textOrNull(note.getText()));
			return () -> api.openStocktake(request);
		});
		return FitDialog.show(form[0]);
	}

	private void count(StocktakeDto shown) {
		String id = shown.stocktakeId();
		opener.run(this, () -> api().stocktake(id), fresh -> {
			if (!isOpen(fresh)) {
				Toasts.warning("Phiếu " + id + " không còn đang kiểm (" + Formats.label(fresh.status()) + ")");
				display(fresh);
				reload(id);
				return;
			}
			CountSheetDialog.open(this, api(), fresh).ifPresent(saved -> {
				display(saved);
				reload(saved.stocktakeId());
			});
		}, "Không tải được phiếu kiểm kê: ");
	}

	private void balance(StocktakeDto shown) {
		String id = shown.stocktakeId();
		// Tải lại: số đếm có thể vừa được người khác (hoặc bảng đếm) lưu.
		opener.run(this, () -> api().stocktake(id), fresh -> {
			display(fresh);
			if (!isOpen(fresh)) {
				Toasts.warning("Phiếu " + id + " không còn đang kiểm (" + Formats.label(fresh.status()) + ")");
				reload(id);
				return;
			}
			String problem = CountSheet.balanceProblem(fresh);
			if (problem != null) {
				Dialogs.warning(this, "Cân bằng kho", problem);
				return;
			}
			if (Dialogs.confirm(this, "Cân bằng kho " + id, CountSheet.balanceMessage(fresh), null, "Cân bằng kho")) {
				act(() -> api().balanceStocktake(id), "Đã cân bằng kho theo phiếu " + id,
						"Không cân bằng được kho: ");
			}
		}, "Không tải được phiếu kiểm kê: ");
	}

	private void cancel(StocktakeDto item) {
		if (Dialogs.confirmDanger(this, "Huỷ phiếu " + item.stocktakeId(),
				"Huỷ phiếu kiểm kê? Số đếm sẽ không được dùng và tồn kho giữ nguyên.", null, "Huỷ phiếu")) {
			act(() -> api().cancelStocktake(item.stocktakeId()), "Đã huỷ phiếu " + item.stocktakeId(),
					"Không huỷ được phiếu: ");
		}
	}
}
