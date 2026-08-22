package com.omegabook.fx.screens.inventory;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.omegabook.client.api.StockMovementQuery;
import com.omegabook.client.export.ExcelTable;
import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.StockLevelDto;
import com.omegabook.common.dto.inventory.StockMovementDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.theme.Theme;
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
import com.omegabook.fx.view.Form;
import com.omegabook.fx.view.ListDetailView;
import com.omegabook.fx.view.ListQuery;

import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Tồn kho theo cửa hàng (thay {@code StockLevel_GUI}): tồn bán được, hàng lỗi, tồn tối thiểu, hàng đang về, giá trị
 * tồn; dòng đỏ là hàng dưới tồn tối thiểu (cần nhập). Đặt tồn tối thiểu ở cửa hàng mình, mở thẻ kho của sản phẩm,
 * xuất Excel đúng bộ lọc đang xem.
 */
public final class StockLevelsView extends ListDetailView<StockLevelDto, StockLevelsView.Detail> {

	/** Tồn của một sản phẩm và các dòng thẻ kho gần nhất. */
	public record Detail(StockLevelDto level, List<StockMovementDto> recent) {
	}

	private static final PseudoClass LOW = PseudoClass.getPseudoClass("low");
	private static final int RECENT = 10;

	private final String defaultStore = Stores.defaultStore(Permission.STOCK_VIEW);
	private final FilterChip<String> store;
	private final FilterChip<ProductKind> kind = FilterChip.ofEnum("Loại", ProductKind.values());
	private final FilterChip<Boolean> lowOnly = new FilterChip<>("Tồn",
			List.of(new Choice<>("Tất cả", false), new Choice<>("Chỉ hàng cần nhập thêm", true)));
	private volatile ListQuery lastQuery = ListQuery.EMPTY;
	private volatile long lastTotal;

	public StockLevelsView() {
		StockStyles.apply(this);
		setId("stock-levels-view");
		store = Stores.canChoose(Permission.STOCK_VIEW)
				? new FilterChip<>("Cửa hàng", List.of(new Choice<>(storeLabel(), defaultStore)))
				: null;
		build();
		var base = table().getRowFactory();
		table().setRowFactory(view -> {
			TableRow<StockLevelDto> row = base.call(view);
			row.itemProperty().addListener((obs, old, item) -> row.pseudoClassStateChanged(LOW,
					item != null && item.low()));
			return row;
		});
		if (store != null) {
			Tasks.call(() -> api().stores()).onSuccess(this::storesLoaded)
					.errorPrefix("Không tải được danh sách cửa hàng: ").start();
		}
	}

	private String storeLabel() {
		return Stores.isHome(defaultStore) && Stores.homeName() != null ? Stores.homeName()
				: StockParts.text(defaultStore);
	}

	private void storesLoaded(List<StoreDto> stores) {
		List<Choice<String>> choices = new ArrayList<>();
		for (StoreDto item : stores) {
			if (item.storeId().equals(defaultStore)) {
				choices.add(0, new Choice<>(item.name(), item.storeId()));
			} else if (Stores.canAt(Permission.STOCK_VIEW, item.storeId())) {
				choices.add(new Choice<>(item.name(), item.storeId()));
			}
		}
		if (!choices.isEmpty()) {
			store.setChoices(choices);
		}
	}

	@Override
	protected String title() {
		return "Tồn kho";
	}

	@Override
	protected String subtitle() {
		return "Dòng đỏ: dưới tồn tối thiểu (tồn bán được cộng hàng đang về), cần nhập thêm";
	}

	@Override
	protected String searchHint() {
		return "Mã hoặc tên sản phẩm";
	}

	@Override
	protected List<Filter> filters() {
		List<Filter> list = new ArrayList<>();
		if (store != null) {
			list.add(store);
		}
		list.add(kind);
		list.add(lowOnly);
		return list;
	}

	@Override
	protected List<TableColumn<StockLevelDto, ?>> columns() {
		return List.of(Columns.text("Mã sản phẩm", StockLevelDto::productId, 110),
				Columns.text("Tên sản phẩm", StockLevelDto::productName, 240),
				Columns.label("Loại", StockLevelDto::kind, 110), Columns.money("Giá bán", StockLevelDto::price, 100),
				Columns.money("Giá vốn", StockLevelDto::costPrice, 100),
				Columns.integer("Tồn bán được", StockLevelDto::onHand, 100),
				Columns.formatted("Hàng lỗi", StockLevelDto::damaged, StockParts::blankZero, 80),
				Columns.formatted("Tồn tối thiểu", StockLevelDto::minQuantity, StockParts::blankZero, 100),
				Columns.formatted("Đang về", StockLevelDto::onOrder, StockParts::blankZero, 80),
				Columns.money("Giá trị tồn", l -> l.costPrice() * l.onHand(), 120),
				Columns.badge("Tình trạng", StockLevelsView::state, StockLevelsView::stateTone, 120));
	}

	/** "Cần nhập", "Đủ hàng", "Không theo dõi" (tồn tối thiểu 0). */
	static String state(StockLevelDto level) {
		if (level.low()) {
			return "Cần nhập";
		}
		return level.minQuantity() > 0 ? "Đủ hàng" : "Không theo dõi";
	}

	private static Tone stateTone(String state) {
		return switch (state) {
		case "Cần nhập" -> Tone.DANGER;
		case "Đủ hàng" -> Tone.SUCCESS;
		default -> Tone.NEUTRAL;
		};
	}

	private String storeOf(ListQuery query) {
		String chosen = store == null ? null : query.value(store);
		return chosen == null ? defaultStore : chosen;
	}

	@Override
	protected PageResponse<StockLevelDto> search(ListQuery query, int page, int size) {
		Boolean low = query.value(lowOnly);
		PageResponse<StockLevelDto> result = api().stockLevels(storeOf(query), query.text(), query.value(kind),
				low != null && low, page, size);
		lastQuery = query;
		lastTotal = result.totalElements();
		return result;
	}

	@Override
	protected String idOf(StockLevelDto item) {
		return item.storeId() + "/" + item.productId();
	}

	@Override
	protected Detail load(StockLevelDto item) {
		return new Detail(item, recent(item.storeId(), item.productId()));
	}

	private static List<StockMovementDto> recent(String storeId, String productId) {
		return api().stockMovements(new StockMovementQuery(storeId, productId, null, null, null, null, null), 0,
				RECENT).content();
	}

	@Override
	protected String detailId(Detail value) {
		return idOf(value.level());
	}

	@Override
	protected double drawerWidth() {
		return 760;
	}

	@Override
	protected String detailTitle(Detail value) {
		return "Tồn kho " + value.level().productId();
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.STOCK_LEVELS), "Chưa có tồn kho",
				"Tồn kho tăng khi nhận hàng, nhận chuyển kho hoặc kiểm kê.");
	}

	@Override
	protected Node detail(Detail detail) {
		StockLevelDto level = detail.level();
		VBox box = new VBox(
				StockParts.docHero(level.productName(), new StatusBadge(state(level), stateTone(state(level))),
						level.productId() + " · " + Formats.label(level.kind())),
				StockParts.stats(
						StockParts.stat(Formats.number(level.onHand()), "Tồn bán được",
								level.low() ? Tone.DANGER : null),
						StockParts.stat(Formats.number(level.damaged()), "Hàng lỗi",
								level.damaged() > 0 ? Tone.WARNING : null),
						StockParts.stat(Formats.number(level.onOrder()), "Đang về"),
						StockParts.stat(level.minQuantity() == 0 ? "—" : Formats.number(level.minQuantity()),
								"Tồn tối thiểu")),
				StockParts.totalBar(StockParts.total("level-value", "Giá trị tồn (giá vốn)",
						Formats.money(level.costPrice() * level.onHand()), Tone.ACCENT),
						StockParts.total(null, "Giá bán", Formats.money(level.price()), null),
						StockParts.total(null, "Giá vốn", Formats.money(level.costPrice()), null)));
		if (level.low()) {
			box.getChildren().add(StockParts.callout(Icons.STOCK_LOW, "Tồn bán được cộng hàng đang về không quá tồn"
					+ " tối thiểu; sản phẩm có trong gợi ý khi lập đơn đặt hàng.", Tone.DANGER));
		}
		box.getChildren().add(StockParts.section("Thẻ kho gần nhất",
				StockParts.table("level-recent", detail.recent(), StockCardView.compactColumns(), RECENT)));
		box.getStyleClass().add("ob-doc");
		return box;
	}

	// ---------------------------------------------------------------- thao tác

	@Override
	protected List<Action<Detail>> actions() {
		return List.of(Action.<Detail>global("Xuất Excel", Icons.EXPORT, this::export),
				Action.<Detail>onItem("Đặt tồn tối thiểu", Icons.EDIT, this::setMin)
						.requires(Permission.STOCK_LEVEL_EDIT)
						.enabledWhen(d -> Stores.isHome(d.level().storeId()),
								"Chỉ đặt được tồn tối thiểu ở cửa hàng của mình")
						.primary(),
				Action.<Detail>onItem("Xem thẻ kho", Icons.feature(Feature.STOCK_CARD), this::openCard)
						.requires(Permission.STOCK_VIEW));
	}

	private void setMin(Detail detail) {
		StockLevelDto level = detail.level();
		TextField input = new TextField(String.valueOf(level.minQuantity()));
		input.setId("min-quantity");
		Form form = new Form();
		form.add("Tồn tối thiểu", input).required().check(() -> minError(input.getText()))
				.hint("0: không theo dõi. Khi tồn bán được cộng hàng đang về không quá mức này, sản phẩm xuất hiện"
						+ " trong gợi ý đặt hàng");
		VBox content = new VBox(Ui.SPACE_3, Ui.label(level.productId() + " - " + level.productName(), "ob-doc-sub"),
				form);
		FitDialog.show(this, "Đặt tồn tối thiểu", content, "Lưu", () -> {
			if (!form.validate()) {
				return null;
			}
			int min = Integer.parseInt(input.getText().trim());
			return () -> min;
		}).ifPresent(min -> act(() -> {
			StockLevelDto updated = api().setMinQuantity(level.productId(), min);
			return new Detail(updated, recent(updated.storeId(), updated.productId()));
		}, "Đã đặt tồn tối thiểu " + min + " cho " + level.productId(), "Không đặt được tồn tối thiểu: "));
	}

	/** Lỗi của ô tồn tối thiểu, {@code null} nếu hợp lệ. */
	static String minError(String text) {
		String value = text == null ? "" : text.trim();
		if (value.isEmpty()) {
			return null;
		}
		try {
			int min = Integer.parseInt(value);
			return min < 0 || min > 100_000 ? "Tồn tối thiểu từ 0 đến 100.000" : null;
		} catch (NumberFormatException e) {
			return "Tồn tối thiểu phải là số nguyên";
		}
	}

	private void openCard(Detail detail) {
		StockLevelDto level = detail.level();
		Stage stage = new Stage();
		Window owner = Ui.window(this);
		if (owner != null) {
			stage.initOwner(owner);
		}
		stage.setTitle("Thẻ kho " + level.productId() + " - " + level.productName());
		Scene scene = new Scene(new StockCardView(level.storeId(), level.productId()), 1200, 680);
		Theme.apply(scene);
		stage.setScene(scene);
		stage.show();
	}

	private void export() {
		if (lastTotal == 0) {
			Toasts.warning("Danh sách tồn kho đang trống, không có gì để xuất");
			return;
		}
		Path file = StockFiles.saveExcel(this, "TonKho.xlsx");
		if (file == null) {
			return;
		}
		ListQuery query = lastQuery;
		String storeId = storeOf(query);
		String storeName = store == null ? storeLabel()
				: store.choices().stream().filter(c -> storeId.equals(c.value())).map(Choice::label).findFirst()
						.orElse(storeId);
		Boolean low = query.value(lowOnly);
		Tasks.call(() -> {
			List<StockLevelDto> all = api().allStockLevels(storeId, query.text(), query.value(kind),
					low != null && low);
			excelTable(storeName, all).writeTo(file, LocalDateTime.now());
			return all.size();
		}).waitCursor(this).onSuccess(count -> Toasts.success("Đã xuất " + Formats.number(count)
				+ " sản phẩm ra " + file.getFileName())).errorPrefix("Không thể xuất file Excel: ").start();
	}

	static ExcelTable excelTable(String storeName, List<StockLevelDto> levels) {
		List<List<Object>> rows = new ArrayList<>();
		for (StockLevelDto level : levels) {
			rows.add(Arrays.asList(level.productId(), level.productName(), Formats.label(level.kind()), level.price(),
					level.costPrice(), level.onHand(), level.damaged(), level.minQuantity(), level.onOrder(),
					level.costPrice() * level.onHand(), level.low() ? "Cần nhập" : ""));
		}
		return new ExcelTable("Tồn kho cửa hàng " + storeName,
				List.of("Mã sản phẩm", "Tên sản phẩm", "Loại", "Giá bán", "Giá vốn", "Tồn bán được", "Hàng lỗi",
						"Tồn tối thiểu", "Đang về", "Giá trị tồn", "Ghi chú"),
				rows);
	}
}
