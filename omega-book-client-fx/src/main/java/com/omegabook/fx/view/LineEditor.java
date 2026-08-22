package com.omegabook.fx.view;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import com.omegabook.client.format.Formats;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StockBucket;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Ui;

import atlantafx.base.controls.CustomTextField;
import atlantafx.base.theme.Styles;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.ComboBoxTableCell;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

/**
 * Bảng các dòng sản phẩm của một chứng từ đang lập (đơn đặt hàng, phiếu trả hàng, chuyển kho, xuất huỷ), thay
 * {@code LineEditor} của Swing. Thêm sản phẩm bằng mã (máy quét mã vạch gõ mã rồi Enter), nhập trùng mã thì cộng dồn
 * số lượng; sửa số lượng, loại hàng, chiết khấu, giá nhập ngay trên dòng; Delete để bỏ dòng.
 */
public final class LineEditor extends VBox {

	/** Các cột tuỳ chọn. */
	public enum Option {
		/** Chọn lấy từ hàng bán được hay hàng lỗi. */
		BUCKET,
		/** Chiết khấu % trên giá bìa, giá nhập và thành tiền (đơn đặt hàng). */
		PURCHASE_COST
	}

	/** Một dòng đang nhập. Giá nhập: theo chiết khấu nếu có, nếu không là đơn giá nhập tay. */
	public static final class Row {
		private final String productId;
		private final String name;
		private final ProductKind kind;
		private final double price;
		private final IntegerProperty quantity = new SimpleIntegerProperty();
		private final ObjectProperty<StockBucket> bucket = new SimpleObjectProperty<>(StockBucket.SELLABLE);
		private final ObjectProperty<Double> discount = new SimpleObjectProperty<>();
		private final ObjectProperty<Double> unitCost = new SimpleObjectProperty<>();
		private double costPrice;

		public Row(String productId, String name, ProductKind kind, double price, int quantity) {
			this.productId = productId;
			this.name = name;
			this.kind = kind;
			this.price = price;
			this.quantity.set(quantity);
		}

		public String productId() {
			return productId;
		}

		public String name() {
			return name;
		}

		public ProductKind kind() {
			return kind;
		}

		public double price() {
			return price;
		}

		public int quantity() {
			return quantity.get();
		}

		public Row quantity(int value) {
			quantity.set(value);
			return this;
		}

		public IntegerProperty quantityProperty() {
			return quantity;
		}

		public StockBucket bucket() {
			return bucket.get();
		}

		public Row bucket(StockBucket value) {
			bucket.set(value == null ? StockBucket.SELLABLE : value);
			return this;
		}

		public Double discount() {
			return discount.get();
		}

		/** Chiết khấu % (0–100); đặt chiết khấu thì bỏ đơn giá nhập tay. */
		public Row discount(Double value) {
			discount.set(value);
			if (value != null) {
				unitCost.set(null);
			}
			return this;
		}

		/** Đơn giá nhập tay, {@code null} khi dùng chiết khấu. */
		public Double unitCost() {
			return discount.get() == null ? unitCost.get() : null;
		}

		public Row unitCost(Double value) {
			unitCost.set(value);
			if (value != null) {
				discount.set(null);
			}
			return this;
		}

		/** Giá vốn hiện tại của sản phẩm (để gợi ý giá nhập văn phòng phẩm). */
		public double costPrice() {
			return costPrice;
		}

		public Row costPrice(double value) {
			costPrice = value;
			return this;
		}

		/** Giá nhập dự kiến (server tính lại khi lưu), {@code null} nếu chưa có. */
		public Double effectiveCost() {
			if (discount.get() != null) {
				return BigDecimal.valueOf(price).multiply(BigDecimal.valueOf(100 - discount.get())).movePointLeft(2)
						.setScale(0, RoundingMode.HALF_UP).doubleValue();
			}
			return unitCost.get();
		}
	}

	private static final StringConverter<Integer> QUANTITY = converter(value -> Formats.number(value),
			Formats::parseInt);
	private static final StringConverter<Double> PERCENT = converter(value -> Formats.decimal(value, 2), text -> {
		try {
			return Double.valueOf(text.trim().replace("%", "").replace(',', '.'));
		} catch (NumberFormatException e) {
			return null;
		}
	});
	private static final StringConverter<Double> MONEY = converter(Formats::plainMoney, Formats::parseMoney);

	private final Set<Option> options;
	private final ObservableList<Row> rows = FXCollections.observableArrayList(
			row -> new javafx.beans.Observable[] { row.quantity, row.bucket, row.discount, row.unitCost });
	private final TableView<Row> table = new TableView<>(rows);
	private final CustomTextField productId = new CustomTextField();
	private final Button add = Ui.button("Thêm", Icons.ADD);
	private final Button remove = Ui.button("Bỏ dòng", Icons.DELETE);
	private final Label total = Ui.label("", "text-strong");
	private Consumer<Row> onAdded = row -> {
	};
	private StockBucket defaultBucket = StockBucket.SELLABLE;

	public LineEditor(Option... options) {
		super(Ui.SPACE_3);
		this.options = options.length == 0 ? EnumSet.noneOf(Option.class) : EnumSet.of(options[0], options);
		getStyleClass().add("ob-line-editor");
		productId.setId("line-product");
		productId.setPromptText("Mã sản phẩm, ISBN hoặc mã vạch, Enter để thêm");
		productId.setLeft(Icons.of(Icons.SEARCH));
		productId.setPrefWidth(320);
		productId.setOnAction(e -> addByCode());
		add.setOnAction(e -> addByCode());
		remove.setOnAction(e -> removeSelected());
		remove.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());

		table.setId("line-table");
		table.setEditable(true);
		table.getStyleClass().addAll("ob-table", Styles.BORDERED);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		table.setPlaceholder(new EmptyState(Icons.EMPTY, "Chưa có sản phẩm",
				"Gõ hoặc quét mã sản phẩm ở ô phía trên rồi bấm Enter."));
		table.setOnKeyPressed(e -> {
			if (e.getCode() == KeyCode.DELETE && table.getEditingCell() == null) {
				removeSelected();
			}
		});
		table.getColumns().setAll(columns());
		rows.addListener((javafx.collections.ListChangeListener<Row>) c -> updateTotal());

		getChildren().addAll(Ui.row(Ui.SPACE_2, productId, add, remove, Ui.spacer(), total), table);
		VBox.setVgrow(table, Priority.ALWAYS);
		updateTotal();
	}

	private List<TableColumn<Row, ?>> columns() {
		java.util.ArrayList<TableColumn<Row, ?>> columns = new java.util.ArrayList<>();
		columns.add(Columns.text("Mã sản phẩm", Row::productId, 120));
		columns.add(Columns.text("Tên sản phẩm", Row::name, 260));
		if (options.contains(Option.BUCKET)) {
			TableColumn<Row, StockBucket> bucket = new TableColumn<>("Lấy từ");
			bucket.setCellValueFactory(cell -> cell.getValue().bucket);
			bucket.setCellFactory(ComboBoxTableCell.forTableColumn(
					converter(Formats::label, text -> null), StockBucket.values()));
			bucket.setPrefWidth(130);
			columns.add(bucket);
		}
		TableColumn<Row, Integer> quantity = new TableColumn<>("Số lượng");
		quantity.setCellValueFactory(cell -> cell.getValue().quantity.asObject());
		quantity.setCellFactory(c -> new EditingCell<>(QUANTITY, "number"));
		quantity.setOnEditCommit(e -> e.getRowValue().quantity(e.getNewValue() == null ? 0 : e.getNewValue()));
		quantity.setPrefWidth(90);
		columns.add(quantity);
		if (options.contains(Option.PURCHASE_COST)) {
			columns.add(Columns.money("Giá bìa/giá bán", Row::price, 120));
			TableColumn<Row, Double> discount = new TableColumn<>("Chiết khấu %");
			discount.setCellValueFactory(cell -> cell.getValue().discount);
			discount.setCellFactory(c -> new EditingCell<>(PERCENT, "number"));
			discount.setOnEditCommit(e -> {
				Double value = e.getNewValue();
				if (value == null || value >= 0 && value <= 100) {
					e.getRowValue().discount(value);
				}
				table.refresh();
			});
			discount.setPrefWidth(100);
			TableColumn<Row, Double> cost = new TableColumn<>("Giá nhập");
			cost.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().effectiveCost()));
			cost.setCellFactory(c -> new EditingCell<>(MONEY, "money"));
			cost.setOnEditCommit(e -> {
				Double value = e.getNewValue();
				if (value == null || value >= 0) {
					e.getRowValue().unitCost(value);
				}
				table.refresh();
			});
			cost.setPrefWidth(110);
			TableColumn<Row, String> amount = new TableColumn<>("Thành tiền");
			amount.setCellValueFactory(cell -> {
				Double effective = cell.getValue().effectiveCost();
				return new ReadOnlyStringWrapper(
						effective == null ? "" : Formats.money(effective * cell.getValue().quantity()));
			});
			amount.getStyleClass().add("money");
			amount.setPrefWidth(130);
			columns.add(discount);
			columns.add(cost);
			columns.add(amount);
		}
		return columns;
	}

	/** Gọi khi thêm một sản phẩm mới (ví dụ điền sẵn chiết khấu theo nhà cung cấp). */
	public void onAdded(Consumer<Row> listener) {
		onAdded = listener == null ? row -> {
		} : listener;
	}

	/** Các dòng hiện tại (bản sao). */
	public List<Row> rows() {
		return List.copyOf(rows);
	}

	public void clear() {
		rows.clear();
	}

	/** Thêm dòng (hoặc cộng dồn số lượng nếu sản phẩm và loại hàng đã có). */
	public void add(Row row) {
		for (Row existing : rows) {
			if (existing.productId.equals(row.productId) && existing.bucket() == row.bucket()) {
				existing.quantity(existing.quantity() + row.quantity());
				table.getSelectionModel().select(existing);
				return;
			}
		}
		rows.add(row);
		onAdded.accept(row);
		table.getSelectionModel().select(row);
		table.scrollTo(row);
	}

	public void add(ProductDto product, int quantity) {
		add(new Row(product.productId(), product.name(), product.kind(), product.price(), quantity)
				.costPrice(product.costPrice()).bucket(defaultBucket));
	}

	/**
	 * Loại hàng của dòng thêm bằng mã (mặc định hàng bán được; xuất huỷ mặc định hàng lỗi). Đặt trước khi cộng dồn nên
	 * quét lại cùng mã vẫn cộng vào đúng dòng.
	 */
	public LineEditor defaultBucket(StockBucket bucket) {
		defaultBucket = bucket == null ? StockBucket.SELLABLE : bucket;
		return this;
	}

	/** Lỗi đầu tiên để báo; {@code null} nếu mọi dòng hợp lệ. */
	public String validateRows() {
		if (rows.isEmpty()) {
			return "Chưa có sản phẩm nào";
		}
		for (Row row : rows) {
			if (row.quantity() <= 0) {
				return "Số lượng của " + row.productId + " phải lớn hơn 0";
			}
		}
		return null;
	}

	public boolean contains(String id) {
		return rows.stream().anyMatch(row -> row.productId.equals(id));
	}

	/** Sửa mọi dòng (ví dụ đổi nhà cung cấp thì áp lại chiết khấu mặc định). */
	public void forEachRow(Consumer<Row> action) {
		rows.forEach(action);
		table.refresh();
		updateTotal();
	}

	public CustomTextField productField() {
		return productId;
	}

	public TableView<Row> table() {
		return table;
	}

	public String totalText() {
		return total.getText();
	}

	private void addByCode() {
		String code = productId.getText().trim();
		if (code.isEmpty()) {
			productId.requestFocus();
			return;
		}
		Tasks.call(() -> ClientContext.api().productByCode(code)).disable(add, productId).onSuccess(product -> {
			add(product, 1);
			productId.clear();
			productId.requestFocus();
		}).onError(error -> {
			Toasts.error("Không thêm được " + code + ": ", error);
			productId.selectAll();
			productId.requestFocus();
		}).start();
	}

	private void removeSelected() {
		Row row = table.getSelectionModel().getSelectedItem();
		if (row != null) {
			rows.remove(row);
		}
	}

	private void updateTotal() {
		if (!options.contains(Option.PURCHASE_COST)) {
			int quantity = rows.stream().mapToInt(Row::quantity).sum();
			total.setText(rows.isEmpty() ? "" : rows.size() + " sản phẩm, " + Formats.number(quantity) + " cái");
			return;
		}
		double sum = 0;
		for (Row row : rows) {
			Double cost = row.effectiveCost();
			sum += cost == null ? 0 : cost * row.quantity();
		}
		total.setText("Tổng tiền dự kiến: " + Formats.money(sum));
	}

	private static <V> StringConverter<V> converter(java.util.function.Function<V, String> format,
			java.util.function.Function<String, V> parse) {
		return new StringConverter<>() {
			@Override
			public String toString(V value) {
				return value == null ? "" : format.apply(value);
			}

			@Override
			public V fromString(String text) {
				return text == null || text.isBlank() ? null : parse.apply(text);
			}
		};
	}
}
