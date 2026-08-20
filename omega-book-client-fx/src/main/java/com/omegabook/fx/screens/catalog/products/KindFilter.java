package com.omegabook.fx.screens.catalog.products;

import com.omegabook.common.enums.ProductKind;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.Filter;
import com.omegabook.fx.view.FilterChip;

import javafx.scene.Node;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;

/**
 * Hai chip lọc liền nhau "Loại" và "Danh mục": danh mục đổi theo loại (thể loại sách hoặc loại văn phòng phẩm), chưa
 * chọn loại thì khoá. Giá trị đọc bằng {@code ListQuery.value(Filter)}.
 */
final class KindFilter implements Filter {

	/** Giá trị đã chụp: loại và danh mục ({@code null}: tất cả). */
	record Value(ProductKind kind, Enum<?> category) {
	}

	private final FilterChip<ProductKind> kind = new FilterChip<>("Loại",
			Choice.ofEnum("Tất cả", ProductKind.values()));
	private final FilterChip<Enum<?>> category = new FilterChip<>("Danh mục", ProductSearch.categories(null, "Tất cả"));
	private final HBox node = Ui.row(Ui.SPACE_2, kind.node(), category.node());

	KindFilter() {
		updateCategories();
	}

	private void updateCategories() {
		category.setChoices(ProductSearch.categories(kind.value(), "Tất cả"));
		boolean off = kind.value() == null;
		category.node().setDisable(off);
		if (category.node() instanceof javafx.scene.control.Control control) {
			control.setTooltip(off ? new Tooltip("Chọn loại sản phẩm trước") : null);
		}
	}

	FilterChip<ProductKind> kindChip() {
		return kind;
	}

	FilterChip<Enum<?>> categoryChip() {
		return category;
	}

	@Override
	public Node node() {
		return node;
	}

	@Override
	public Value value() {
		return new Value(kind.value(), category.value());
	}

	@Override
	public boolean active() {
		return kind.active() || category.active();
	}

	@Override
	public void reset() {
		kind.reset();
		updateCategories();
		category.reset();
	}

	@Override
	public void setOnChange(Runnable action) {
		Runnable notify = action == null ? () -> {
		} : action;
		kind.setOnChange(() -> {
			updateCategories();
			notify.run();
		});
		category.setOnChange(notify);
	}
}
