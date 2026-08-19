package com.omegabook.fx.screens.sales;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import com.omegabook.client.api.ProductQuery;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Images;
import com.omegabook.fx.ui.Skeleton;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Ui;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Lưới sản phẩm có ảnh ở màn hình Bán hàng: tìm theo tên hoặc mã sản phẩm (đầu mã), lọc theo loại, tải thêm từng
 * trang. Bấm (hoặc Enter/Space khi ô đang được chọn) một ô để thêm sản phẩm vào giỏ. Ảnh tải nền qua {@link Images}.
 */
final class ProductGrid extends StackPane {

	static final int PAGE_SIZE = 40;
	static final double THUMB = 120;

	private final Consumer<ProductDto> onPick;
	private final FlowPane tiles = new FlowPane();
	private final ScrollPane scroll = new ScrollPane(tiles);
	private final VBox content = new VBox(tiles);
	private final Button more = new Button("Xem thêm sản phẩm");
	private final EmptyState empty = new EmptyState(Icons.SEARCH, "Không có sản phẩm phù hợp",
			"Thử gõ tên khác, hoặc quét mã vạch trên sản phẩm.");
	private final FlowPane loading = new FlowPane();
	private final List<ProductDto> products = new ArrayList<>();
	private ProductQuery query = ProductQuery.ALL;
	private int page;
	private boolean hasNext;
	/** Lần tìm gần nhất: kết quả của lần tìm cũ về muộn thì bỏ. */
	private long generation;
	/** Chạy một lần khi trang đầu của lần tìm hiện tại tải xong (Enter ở ô tìm theo tên). */
	private Runnable afterLoad;

	ProductGrid(Consumer<ProductDto> onPick) {
		this.onPick = onPick;
		setId("product-grid");
		tiles.getStyleClass().add("ob-product-grid");
		more.setId("product-more");
		more.setOnAction(e -> loadPage(page + 1, generation));
		more.setMaxWidth(Double.MAX_VALUE);
		content.setSpacing(Ui.SPACE_3);
		content.getChildren().add(more);
		scroll.setContent(content);
		scroll.setFitToWidth(true);
		scroll.getStyleClass().add("ob-scroll");
		loading.getStyleClass().add("ob-product-grid");
		for (int i = 0; i < 8; i++) {
			loading.getChildren().add(Skeleton.line(156, 206));
		}
		loading.setMouseTransparent(true);
		Ui.show(false, more, empty, loading);
		getChildren().addAll(scroll, empty, loading);
	}

	/** Tìm lại từ trang đầu. {@code text} trống: mọi sản phẩm. Chuỗi số (mã vạch, ISBN) không tìm theo tên. */
	void search(String text, ProductKind kind) {
		query = queryFor(text, kind);
		generation++;
		afterLoad = null;
		products.clear();
		tiles.getChildren().clear();
		Ui.show(false, more, empty);
		Ui.show(true, loading);
		loadPage(0, generation);
	}

	static ProductQuery queryFor(String text, ProductKind kind) {
		String value = text == null ? "" : text.strip();
		if (value.isEmpty() || value.replace("-", "").matches("\\d+X?")) {
			return new ProductQuery(null, null, kind, null, null, null);
		}
		if (value.toUpperCase(Locale.ROOT).matches("SP\\d*")) {
			return new ProductQuery(value.toUpperCase(Locale.ROOT), null, kind, null, null, null);
		}
		return new ProductQuery(null, value, kind, null, null, null);
	}

	private void loadPage(int target, long requested) {
		ProductQuery current = query;
		Tasks.call(() -> ClientContext.api().searchProducts(current, target, PAGE_SIZE)).disable(more)
				.onSuccess(result -> {
					if (requested == generation) {
						show(target, result);
					}
				}).onError(error -> {
					if (requested == generation) {
						afterLoad = null;
						Ui.show(false, loading);
						empty.set(Icons.OFFLINE, "Không tải được sản phẩm", Toasts.message(error));
						Ui.show(products.isEmpty(), empty);
					}
				}).start();
	}

	private void show(int loadedPage, PageResponse<ProductDto> result) {
		page = loadedPage;
		hasNext = result.hasNext();
		for (ProductDto product : result.content()) {
			products.add(product);
			tiles.getChildren().add(tile(product));
		}
		Ui.show(false, loading);
		empty.set(Icons.SEARCH, "Không có sản phẩm phù hợp", "Thử gõ tên khác, hoặc quét mã vạch trên sản phẩm.");
		Ui.show(products.isEmpty(), empty);
		Ui.show(hasNext, more);
		if (loadedPage == 0 && afterLoad != null) {
			Runnable action = afterLoad;
			afterLoad = null;
			action.run();
		}
	}

	/** Chạy {@code action} khi lần tìm hiện tại đã có trang đầu (ngay nếu đã tải xong). */
	void whenLoaded(Runnable action) {
		if (isLoading()) {
			afterLoad = action;
		} else {
			action.run();
		}
	}

	private Node tile(ProductDto product) {
		StackPane thumb = new StackPane();
		thumb.getStyleClass().add("ob-product-thumb");
		if (product.hasImage()) {
			ImageView image = new ImageView();
			image.setFitWidth(THUMB);
			image.setFitHeight(THUMB);
			image.setPreserveRatio(true);
			Images.showProduct(product.productId(), image, THUMB);
			thumb.getChildren().add(image);
		} else {
			thumb.getChildren().add(Icons.of(product.kind() == ProductKind.STATIONERY ? Icons.EDIT : Icons.BRAND));
		}
		StatusBadge stock = new StatusBadge(SalesText.stockBadge(product), SalesText.stockTone(product));
		StackPane.setAlignment(stock, Pos.TOP_RIGHT);
		thumb.getChildren().add(stock);

		Label name = Ui.label(product.name(), "ob-product-name");
		name.setMaxHeight(36);
		name.setMinHeight(36);
		name.setAlignment(Pos.TOP_LEFT);
		Label code = Ui.label(product.productId(), "ob-product-code");
		Label price = Ui.label(SalesText.money(product.price()), "ob-product-price");
		VBox body = new VBox(Ui.SPACE_1, thumb, name, code, price);

		Button button = new Button(null, body);
		button.getStyleClass().add("ob-product-tile");
		if (product.storeInventory() <= 0) {
			button.getStyleClass().add("out-of-stock");
		}
		button.setId("product-" + product.productId());
		button.setUserData(product);
		button.setMnemonicParsing(false);
		button.setTooltip(new Tooltip(product.name() + "\n" + product.productId()
				+ (product.isbn() == null ? "" : " · ISBN " + product.isbn())
				+ (product.barcode() == null ? "" : " · Mã vạch " + product.barcode())));
		button.setAccessibleText(product.name());
		button.setOnAction(e -> onPick.accept(product));
		button.setOnKeyPressed(e -> {
			if (e.getCode() == javafx.scene.input.KeyCode.ENTER) {
				e.consume();
				onPick.accept(product);
			}
		});
		return button;
	}

	/** Sản phẩm đang hiện trên lưới, theo thứ tự. */
	List<ProductDto> products() {
		return List.copyOf(products);
	}

	/** Đưa con trỏ tới ô đầu của lưới (phím ↓ ở ô tìm). */
	boolean focusFirst() {
		if (tiles.getChildren().isEmpty()) {
			return false;
		}
		tiles.getChildren().get(0).requestFocus();
		return true;
	}

	boolean isLoading() {
		return loading.isVisible();
	}

	FlowPane tiles() {
		return tiles;
	}
}
