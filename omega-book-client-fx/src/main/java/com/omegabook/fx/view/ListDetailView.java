package com.omegabook.fx.view;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import org.kordamp.ikonli.javafx.FontIcon;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.format.Formats;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.ui.Card;
import com.omegabook.fx.ui.Drawer;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Skeleton;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Ui;

import atlantafx.base.controls.CustomTextField;
import atlantafx.base.theme.Styles;
import javafx.animation.PauseTransition;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Khung chung cho màn hình danh sách và chi tiết (thay {@code ListDetailScreen} của Swing): tiêu đề và nút thao tác
 * chung, thanh công cụ (ô tìm, chip lọc), bảng phân trang do server lọc, phần chi tiết tải lại từ server khi chọn một
 * dòng (trong ngăn kéo bên phải hoặc khung chia đôi), nút thao tác trên dòng đang xem theo quyền.
 * <p>
 * {@code S} là kiểu một dòng danh sách, {@code T} là kiểu chi tiết (trùng nhau thì dùng {@link DocumentView}). Lớp con
 * khai báo cột, cách tải và các nút, rồi gọi {@link #build()} ở cuối constructor.
 * <p>
 * Luồng: {@link #search} và {@link #load} chạy trên luồng nền (chỉ gọi server, không đụng giao diện); mọi hàm khác
 * chạy trên luồng JavaFX. Kết quả cũ về muộn (người dùng đã tìm lại, chọn dòng khác) bị bỏ qua.
 */
public abstract class ListDetailView<S, T> extends BorderPane {

	/** Chi tiết hiện ở đâu. */
	public enum DetailMode {
		/** Ngăn kéo bên phải, mở khi bấm một dòng. */
		DRAWER,
		/** Khung bên phải bảng, luôn hiện. */
		SPLIT,
		/** Không có chi tiết (danh sách thuần). */
		NONE
	}

	public static final int PAGE_SIZE = 50;

	private final CustomTextField search = new CustomTextField();
	private final TableView<S> table = new TableView<>();
	private final Label pageInfo = Ui.label("", "text-muted");
	private final Button previous = Ui.iconButton(Icons.PREVIOUS, "Trang trước");
	private final Button next = Ui.iconButton(Icons.NEXT, "Trang sau");
	private final Button refresh = Ui.iconButton(Icons.REFRESH, "Tải lại (F5)");
	private final Hyperlink clearFilters = new Hyperlink("Xoá bộ lọc");
	private final StackPane detailSlot = new StackPane();
	private final BooleanProperty loading = new SimpleBooleanProperty(this, "loading", false);
	private final BooleanProperty acting = new SimpleBooleanProperty(this, "acting", false);
	private final PauseTransition debounce = new PauseTransition(Duration.millis(400));
	private final Map<Action<T>, Button> itemButtons = new IdentityHashMap<>();
	private final Map<Action<T>, Button> globalButtons = new IdentityHashMap<>();

	private List<Filter> filters = List.of();
	private List<Action<T>> itemActions = List.of();
	private ListQuery query = ListQuery.EMPTY;
	private int page;
	private int totalPages;
	private long totalElements;
	private int listRequest;
	private int detailRequest;
	private S shownItem;
	private T shown;
	private Drawer drawer;
	private boolean built;

	// ---------------------------------------------------------------- lớp con khai báo

	/** Tiêu đề trang, ví dụ "Đơn đặt hàng". */
	protected abstract String title();

	/** Dòng mô tả dưới tiêu đề, {@code null} nếu không có. */
	protected String subtitle() {
		return null;
	}

	/** Các cột của bảng (xem {@link Columns}). */
	protected abstract List<TableColumn<S, ?>> columns();

	/** Tìm một trang trên server. <b>Chạy trên luồng nền.</b> */
	protected abstract PageResponse<S> search(ListQuery query, int page, int size) throws Exception;

	protected abstract String idOf(S item);

	/** Tải chi tiết của một dòng từ server. <b>Chạy trên luồng nền.</b> */
	protected abstract T load(S item) throws Exception;

	/** Mã của chi tiết (để chọn lại dòng tương ứng sau khi tải lại danh sách). */
	protected abstract String detailId(T value);

	/** Dựng phần chi tiết (gọi lại mỗi lần chi tiết thay đổi). */
	protected abstract Node detail(T value);

	/** Tiêu đề ngăn kéo chi tiết. */
	protected String detailTitle(T value) {
		return title();
	}

	protected DetailMode detailMode() {
		return DetailMode.DRAWER;
	}

	/** Bề rộng ngăn kéo chi tiết (chứng từ nhiều cột cần rộng hơn mặc định). */
	protected double drawerWidth() {
		return Drawer.DEFAULT_WIDTH;
	}

	/** Có ô tìm theo chữ hay không. */
	protected boolean textSearch() {
		return true;
	}

	protected String searchHint() {
		return "Tìm theo mã";
	}

	/** Bộ lọc trên thanh công cụ (tạo một lần lúc dựng). */
	protected List<Filter> filters() {
		return List.of();
	}

	/** Nút thao tác: {@link Action#global} trên đầu trang, {@link Action#onItem} trong phần chi tiết. */
	protected List<Action<T>> actions() {
		return List.of();
	}

	/** Trạng thái rỗng khi chưa có dữ liệu nào (không lọc). */
	protected EmptyState emptyState() {
		return new EmptyState(Icons.EMPTY, "Chưa có dữ liệu", null);
	}

	// ---------------------------------------------------------------- dựng

	protected final void build() {
		Ui.requireFxThread();
		if (built) {
			throw new IllegalStateException("build() chỉ gọi một lần");
		}
		built = true;
		getStyleClass().add("ob-list-detail");

		Label titleLabel = Ui.label(title(), "ob-page-title");
		VBox titles = new VBox(2, titleLabel);
		if (subtitle() != null) {
			titles.getChildren().add(Ui.label(subtitle(), "ob-page-subtitle"));
		}
		HBox header = new HBox(Ui.SPACE_2, titles, Ui.spacer());
		header.getStyleClass().add("ob-page-header");

		List<Action<T>> all = actions();
		List<Action<T>> items = new ArrayList<>();
		for (Action<T> action : all) {
			if (!action.permitted()) {
				continue;
			}
			if (action.needsItem()) {
				items.add(action);
			} else {
				Button button = action.createButton();
				button.setOnAction(e -> action.run(null));
				globalButtons.put(action, button);
				header.getChildren().add(button);
			}
		}
		itemActions = List.copyOf(items);

		HBox toolbar = new HBox();
		toolbar.getStyleClass().add("ob-toolbar");
		if (textSearch()) {
			search.setId("list-search");
			search.setPromptText(searchHint());
			search.setLeft(Icons.of(Icons.SEARCH));
			search.getStyleClass().add("ob-search");
			search.setOnAction(e -> {
				debounce.stop();
				searchNow();
			});
			search.textProperty().addListener((obs, old, text) -> debounce.playFromStart());
			debounce.setOnFinished(e -> searchNow());
			toolbar.getChildren().add(search);
		}
		filters = List.copyOf(filters());
		for (Filter filter : filters) {
			filter.setOnChange(this::searchNow);
			toolbar.getChildren().add(filter.node());
		}
		clearFilters.setId("list-clear-filters");
		clearFilters.setOnAction(e -> resetFilters());
		Ui.show(false, clearFilters);
		toolbar.getChildren().addAll(clearFilters, Ui.spacer(), refresh);
		refresh.setOnAction(e -> reload(shown == null ? null : detailId(shown)));

		table.setId("list-table");
		table.getStyleClass().addAll("ob-table", Styles.STRIPED);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		table.getColumns().setAll(columns());
		table.getColumns().forEach(column -> column.setReorderable(false));
		table.setRowFactory(view -> {
			TableRow<S> row = new TableRow<>();
			row.setOnMouseClicked(e -> {
				if (!row.isEmpty() && e.getButton() == MouseButton.PRIMARY && detailMode() == DetailMode.DRAWER) {
					openDetail(row.getItem());
				}
			});
			return row;
		});
		table.setOnKeyPressed(e -> {
			S item = table.getSelectionModel().getSelectedItem();
			if (e.getCode() == KeyCode.ENTER && item != null && detailMode() == DetailMode.DRAWER) {
				openDetail(item);
				e.consume();
			}
		});
		table.getSelectionModel().selectedItemProperty().addListener((obs, old, item) -> {
			if (detailMode() == DetailMode.SPLIT) {
				if (item == null) {
					clearDetail();
				} else {
					openDetail(item);
				}
			}
		});
		setOnKeyPressed(e -> {
			if (e.getCode() == KeyCode.F5) {
				refresh.fire();
				e.consume();
			}
		});

		previous.setId("list-previous");
		next.setId("list-next");
		pageInfo.setId("list-page");
		previous.setOnAction(e -> load(query, page - 1, null));
		next.setOnAction(e -> load(query, page + 1, null));
		HBox pager = new HBox(pageInfo, Ui.spacer(), previous, next);
		pager.getStyleClass().add("ob-pager");

		Card tableCard = new Card();
		tableCard.getStyleClass().add("ob-table-card");
		tableCard.body(table, true).body(pager);
		VBox.setVgrow(table, Priority.ALWAYS);

		Node center = tableCard;
		if (detailMode() == DetailMode.SPLIT) {
			Card detailCard = new Card();
			detailCard.body(detailSlot, true);
			if (!itemActions.isEmpty()) {
				HBox bar = new HBox(Ui.SPACE_2);
				bar.getStyleClass().add("ob-drawer-footer");
				for (Action<T> action : itemActions) {
					Button button = action.createButton();
					button.setOnAction(e -> action.run(shown));
					itemButtons.put(action, button);
					bar.getChildren().add(button);
				}
				detailCard.body(bar);
			}
			detailCard.setMinWidth(340);
			SplitPane split = new SplitPane(tableCard, detailCard);
			split.getStyleClass().add("ob-split");
			split.setOrientation(Orientation.HORIZONTAL);
			split.setDividerPositions(0.58);
			center = split;
		}
		VBox page = new VBox(header, toolbar, center);
		page.getStyleClass().add("ob-page");
		VBox.setVgrow(center, Priority.ALWAYS);
		setCenter(page);

		clearDetail();
		updateGlobalActions();
		load(ListQuery.EMPTY, 0, null);
	}

	// ---------------------------------------------------------------- danh sách

	private void searchNow() {
		load(ListQuery.capture(textSearch() ? search.getText() : null, filters), 0, null);
	}

	private void resetFilters() {
		search.setText("");
		debounce.stop();
		filters.forEach(Filter::reset);
		load(ListQuery.EMPTY, 0, null);
	}

	private void load(ListQuery newQuery, int newPage, String selectId) {
		int request = ++listRequest;
		int target = Math.max(0, newPage);
		table.setPlaceholder(Skeleton.lines(6, 420));
		Tasks.call(() -> search(newQuery, target, PAGE_SIZE)).disable(previous, next, refresh).busy(loading)
				.onSuccess(result -> {
					if (request != listRequest) {
						return;
					}
					query = newQuery;
					render(result);
					if (selectId != null) {
						select(selectId);
					}
				}).onError(error -> {
					if (request == listRequest) {
						table.setPlaceholder(new EmptyState(Icons.OFFLINE, "Không tải được danh sách",
								Toasts.message(error)).action(retryButton()));
						Toasts.error("Không thể tải danh sách: ", error);
					}
				}).start();
	}

	private Button retryButton() {
		Button retry = Ui.button("Thử lại", Icons.REFRESH);
		retry.setOnAction(e -> load(query, page, null));
		return retry;
	}

	private void render(PageResponse<S> result) {
		page = result.page();
		totalPages = result.totalPages();
		totalElements = result.totalElements();
		table.getItems().setAll(result.content());
		boolean filtered = query.filtered();
		Ui.show(filters.stream().anyMatch(Filter::active) || query.text() != null, clearFilters);
		if (result.content().isEmpty()) {
			EmptyState empty = filtered
					? new EmptyState(Icons.SEARCH, "Không có kết quả", "Thử đổi từ khoá hoặc bỏ bớt bộ lọc.")
							.action(clearButton())
					: emptyState();
			table.setPlaceholder(empty);
		}
		long first = totalElements == 0 ? 0 : (long) page * result.size() + 1;
		long last = Math.min(totalElements, (long) page * result.size() + result.content().size());
		pageInfo.setText(totalElements == 0 ? "Không có dòng nào"
				: "Hiển thị " + Formats.number(first) + "–" + Formats.number(last) + " trên "
						+ Formats.number(totalElements) + " · Trang " + (page + 1) + "/" + totalPages);
		previous.setDisable(page <= 0);
		next.setDisable(page + 1 >= totalPages);
		if (shownItem != null && result.content().stream().noneMatch(item -> idOf(item).equals(idOf(shownItem)))) {
			if (detailMode() == DetailMode.SPLIT) {
				clearDetail();
			}
		}
	}

	private Button clearButton() {
		Button clear = Ui.button("Xoá bộ lọc", Icons.CLOSE);
		clear.setOnAction(e -> resetFilters());
		return clear;
	}

	private void select(String id) {
		for (S item : table.getItems()) {
			if (idOf(item).equals(id)) {
				table.getSelectionModel().select(item);
				table.scrollTo(item);
				if (detailMode() == DetailMode.DRAWER && drawer != null && drawer.isOpen()) {
					openDetail(item);
				}
				return;
			}
		}
	}

	/** Tải lại trang đang xem và chọn lại dòng {@code id} ({@code null}: không chọn). */
	public final void reload(String id) {
		load(query, page, id);
	}

	/** Về trang đầu (mới nhất) và chọn dòng {@code id}, ví dụ ngay sau khi tạo. */
	public final void reloadFirstPage(String id) {
		load(query, 0, id);
	}

	// ---------------------------------------------------------------- chi tiết

	private void openDetail(S item) {
		if (detailMode() == DetailMode.NONE) {
			return;
		}
		int request = ++detailRequest;
		shownItem = item;
		if (detailMode() == DetailMode.DRAWER) {
			ensureDrawer();
		}
		detailSlot.getChildren().setAll(Skeleton.lines(8, 300));
		Tasks.call(() -> load(item)).onSuccess(value -> {
			if (request == detailRequest) {
				display(value);
			}
		}).onError(error -> {
			if (request == detailRequest) {
				detailSlot.getChildren().setAll(new EmptyState(Icons.OFFLINE, "Không tải được chi tiết",
						Toasts.message(error)));
				Toasts.error("Không thể tải chi tiết: ", error);
			}
		}).start();
	}

	private void ensureDrawer() {
		if (drawer != null && drawer.isOpen()) {
			return;
		}
		itemButtons.clear();
		List<Node> footer = new ArrayList<>();
		for (Action<T> action : itemActions) {
			Button button = action.createButton();
			button.setOnAction(e -> action.run(shown));
			itemButtons.put(action, button);
			footer.add(button);
		}
		StackPane slot = new StackPane();
		detailSlot.getChildren().clear();
		drawer = Drawer.open(title(), slot, drawerWidth(), footer.toArray(Node[]::new));
		slot.getChildren().setAll(detailSlot);
		drawer.setOnClosed(() -> {
			detailRequest++;
			shownItem = null;
			shown = null;
		});
		updateItemActions();
	}

	/** Hiển thị chi tiết vừa được server trả về (sau khi tải hoặc sau một thao tác). */
	protected final void display(T value) {
		shown = value;
		Node node = detail(value);
		detailSlot.getChildren().setAll(node == null ? new VBox() : node);
		if (drawer != null && drawer.isOpen()) {
			drawer.setTitle(detailTitle(value));
		}
		updateItemActions();
	}

	private void clearDetail() {
		shown = null;
		shownItem = null;
		detailSlot.getChildren().setAll(new EmptyState(Icons.INFO, "Chọn một dòng để xem chi tiết", null));
		updateItemActions();
	}

	/** Chi tiết đang xem, {@code null} nếu chưa chọn. */
	protected final T shown() {
		return shown;
	}

	/** Đóng ngăn kéo chi tiết (nếu đang mở). */
	protected final void closeDetail() {
		if (drawer != null) {
			drawer.close();
		}
	}

	private void updateItemActions() {
		boolean busy = acting.get();
		for (Action<T> action : itemActions) {
			Button button = itemButtons.get(action);
			if (button != null) {
				action.update(button, shown, busy);
			}
		}
	}

	private void updateGlobalActions() {
		globalButtons.forEach((action, button) -> action.update(button, null, acting.get()));
	}

	/**
	 * Chạy một thao tác trên chi tiết đang xem (duyệt, huỷ...) trên luồng nền: khoá các nút, thành công thì báo,
	 * hiện lại chi tiết server trả về và tải lại danh sách.
	 */
	protected final void act(Callable<T> work, String success, String errorPrefix) {
		acting.set(true);
		updateItemActions();
		updateGlobalActions();
		Tasks.call(work).onSuccess(value -> {
			Toasts.success(success);
			display(value);
			reload(detailId(value));
		}).errorPrefix(errorPrefix).onFinally(() -> {
			acting.set(false);
			updateItemActions();
			updateGlobalActions();
		}).start();
	}

	/** Nạp lựa chọn cho một chip lọc từ server (cửa hàng, nhà cung cấp) mà không chặn màn hình. */
	protected final <V> void loadChoices(FilterChip<V> chip, Callable<List<Choice<V>>> loader, String errorPrefix) {
		Tasks.call(loader).onSuccess(chip::setChoices).errorPrefix(errorPrefix).start();
	}

	protected static OmegaBookApi api() {
		return ClientContext.api();
	}

	// ---------------------------------------------------------------- cho test và lớp con

	public final TableView<S> table() {
		return table;
	}

	public final CustomTextField searchField() {
		return search;
	}

	public final Label pageInfo() {
		return pageInfo;
	}

	public final BooleanProperty loadingProperty() {
		return loading;
	}

	public final int currentPage() {
		return page;
	}

	/** Lưới nhãn/giá trị hai cột cho phần chi tiết. */
	protected static DetailGrid grid() {
		return new DetailGrid();
	}

	/** Biểu tượng nhỏ cạnh chữ (dùng trong chi tiết). */
	protected static FontIcon icon(org.kordamp.ikonli.Ikon ikon) {
		return Icons.of(ikon, 16);
	}
}
