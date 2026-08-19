package com.omegabook.fx.screens.sales;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.sales.QuoteLine;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Images;
import com.omegabook.fx.ui.Ui;

import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Các dòng của giỏ hàng: ảnh, tên, đơn giá (giá gốc gạch ngang khi được giảm), khuyến mãi, nhắc tồn kho, ô số lượng
 * sửa ngay trên dòng (−, +, gõ số rồi Enter), thành tiền, nút xoá. Dữ liệu là báo giá của server; mỗi lần có báo giá
 * mới thì dựng lại các dòng.
 */
final class CartView extends StackPane {

	/** Thao tác trên một dòng (màn hình gửi server tính lại). */
	interface Actions {
		void changeQuantity(QuoteLine line, int quantity);

		void remove(QuoteLine line);
	}

	static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
	private static final double THUMB = 44;

	private final Actions actions;
	private final VBox rows = new VBox();
	private final EmptyState empty = new EmptyState(Icons.EMPTY, "Giỏ hàng trống",
			"Quét mã vạch, gõ mã ở ô tìm hoặc bấm vào sản phẩm bên trái để thêm vào giỏ.");
	private final List<QuoteLine> lines = new ArrayList<>();
	private final List<HBox> rowNodes = new ArrayList<>();
	private int selected = -1;
	/** Đang dựng lại các dòng: ô số lượng bị gỡ khỏi màn hình không được ghi số đang gõ dở. */
	private boolean rendering;

	CartView(Actions actions) {
		this.actions = actions;
		setId("cart");
		rows.getStyleClass().add("ob-cart-list");
		getChildren().addAll(rows, empty);
		setAlignment(Pos.TOP_CENTER);
	}

	void render(List<QuoteLine> newLines) {
		String selectedId = selectedLine() == null ? null : selectedLine().productId();
		rendering = true;
		try {
			lines.clear();
			lines.addAll(newLines);
			rowNodes.clear();
			List<HBox> nodes = new ArrayList<>();
			for (QuoteLine line : newLines) {
				HBox row = row(line);
				nodes.add(row);
				rowNodes.add(row);
			}
			rows.getChildren().setAll(nodes);
		} finally {
			rendering = false;
		}
		Ui.show(newLines.isEmpty(), empty);
		selected = -1;
		for (int i = 0; i < lines.size(); i++) {
			if (lines.get(i).productId().equals(selectedId)) {
				selected = i;
			}
		}
		updateSelection();
	}

	/** Chọn dòng của sản phẩm vừa thêm hoặc vừa sửa (để +/− tác động đúng dòng đó). */
	void select(String productId) {
		for (int i = 0; i < lines.size(); i++) {
			if (lines.get(i).productId().equalsIgnoreCase(productId)) {
				selected = i;
				updateSelection();
				return;
			}
		}
	}

	/** Chọn dòng trước/sau (Ctrl+↑/↓). */
	void move(int delta) {
		if (lines.isEmpty()) {
			return;
		}
		selected = selected < 0 ? (delta > 0 ? 0 : lines.size() - 1)
				: Math.max(0, Math.min(lines.size() - 1, selected + delta));
		updateSelection();
	}

	QuoteLine selectedLine() {
		return selected >= 0 && selected < lines.size() ? lines.get(selected) : null;
	}

	/** Đưa con trỏ vào ô số lượng của dòng đang chọn (dòng cuối nếu chưa chọn). */
	void focusQuantity() {
		if (selected < 0) {
			move(-1);
		}
		if (selected >= 0) {
			TextField field = (TextField) rowNodes.get(selected).lookup(".ob-qty-field");
			if (field != null) {
				field.requestFocus();
				field.selectAll();
			}
		}
	}

	private void updateSelection() {
		for (int i = 0; i < rowNodes.size(); i++) {
			rowNodes.get(i).pseudoClassStateChanged(SELECTED, i == selected);
		}
		if (selected >= 0 && selected < rowNodes.size()) {
			HBox row = rowNodes.get(selected);
			if (getParent() != null) {
				row.requestLayout();
			}
		}
	}

	private HBox row(QuoteLine line) {
		StackPane thumb = new StackPane(Icons.of(Icons.BRAND));
		thumb.getStyleClass().add("ob-cart-thumb");
		ImageView image = new ImageView();
		image.setFitWidth(THUMB);
		image.setFitHeight(THUMB);
		image.setPreserveRatio(true);
		Images.showProduct(line.productId(), image, THUMB);
		thumb.getChildren().add(image);

		Label name = Ui.label(line.productName(), "ob-cart-name");
		name.setTooltip(new Tooltip(line.productName()));
		Label code = Ui.label(line.productId() + " · VAT " + Formats.decimal(line.vat(), 2) + "%", "ob-cart-meta");
		Label unit = Ui.label(SalesText.money(SalesText.unitNet(line)), "ob-cart-meta");
		HBox price = Ui.row(Ui.SPACE_1, unit);
		if (line.unitDiscount() > 0) {
			Label old = Ui.label(SalesText.money(line.unitPrice()), "ob-cart-meta", "ob-strike");
			price.getChildren().add(old);
		}
		price.getChildren().add(0, code);
		VBox info = new VBox(2, name, price);
		String promotion = SalesText.promotionNote(line);
		if (!promotion.isEmpty()) {
			Label promo = Ui.label(promotion, "ob-cart-promo");
			if (!line.returnable()) {
				promo.getStyleClass().add("locked");
			}
			info.getChildren().add(promo);
		}
		String stock = SalesText.stockWarning(line);
		if (stock != null) {
			Label warning = Ui.label(stock, "ob-cart-stock");
			warning.setId("stock-" + line.productId());
			info.getChildren().add(warning);
		}
		info.setMinWidth(0);
		HBox.setHgrow(info, Priority.ALWAYS);

		TextField quantity = new TextField(String.valueOf(line.quantity()));
		quantity.getStyleClass().add("ob-qty-field");
		quantity.setId("qty-" + line.productId());
		quantity.setAccessibleText("Số lượng " + line.productName());
		quantity.setTextFormatter(new TextFormatter<>(change -> change.getControlNewText().matches("\\d{0,5}")
				? change : null));
		quantity.setOnAction(e -> commit(line, quantity));
		quantity.setOnKeyPressed(e -> {
			if (e.getCode() == KeyCode.ESCAPE) {
				quantity.setText(String.valueOf(line.quantity()));
			}
		});
		quantity.focusedProperty().addListener((obs, old, focused) -> {
			if (focused) {
				select(line.productId());
			} else if (!rendering) {
				commit(line, quantity);
			}
		});
		Button minus = stepButton(SalesIcons.MINUS, "Bớt 1 (phím −)", "minus-" + line.productId());
		minus.setOnAction(e -> actions.changeQuantity(line, line.quantity() - 1));
		Button plus = stepButton(Icons.ADD, "Thêm 1 (phím +)", "plus-" + line.productId());
		plus.setOnAction(e -> actions.changeQuantity(line, line.quantity() + 1));
		HBox stepper = new HBox(minus, quantity, plus);
		stepper.getStyleClass().add("ob-stepper");

		VBox totals = new VBox(2);
		totals.setAlignment(Pos.CENTER_RIGHT);
		Label total = Ui.label(SalesText.money(line.lineTotal()), "ob-cart-total");
		total.setId("total-" + line.productId());
		totals.getChildren().add(total);
		if (line.discountAmount() > 0) {
			totals.getChildren().add(Ui.label("−" + SalesText.money(line.discountAmount()), "ob-cart-promo"));
		}

		Button remove = Ui.iconButton(Icons.DELETE, "Xoá khỏi giỏ (Delete)");
		remove.setId("remove-" + line.productId());
		remove.setFocusTraversable(false);
		remove.setOnAction(e -> actions.remove(line));

		HBox row = new HBox(thumb, info, stepper, totals, remove);
		row.getStyleClass().add("ob-cart-row");
		row.setId("cart-line-" + line.productId());
		row.setOnMouseClicked(e -> select(line.productId()));
		return row;
	}

	private static Button stepButton(org.kordamp.ikonli.Ikon icon, String tooltip, String id) {
		Button button = new Button(null, Icons.of(icon, 14));
		button.setTooltip(new Tooltip(tooltip));
		button.setAccessibleText(tooltip);
		button.setFocusTraversable(false);
		button.setId(id);
		return button;
	}

	private void commit(QuoteLine line, TextField field) {
		String text = field.getText() == null ? "" : field.getText().trim();
		if (text.isEmpty()) {
			field.setText(String.valueOf(line.quantity()));
			return;
		}
		int value;
		try {
			value = Integer.parseInt(text);
		} catch (NumberFormatException e) {
			field.setText(String.valueOf(line.quantity()));
			return;
		}
		if (value != line.quantity()) {
			actions.changeQuantity(line, value);
		}
	}

	List<QuoteLine> lines() {
		return List.copyOf(lines);
	}
}
