package com.omegabook.client.swing;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import javax.swing.DefaultCellEditor;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.AbstractTableModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.print.Money;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StockBucket;

/**
 * Bảng các dòng sản phẩm của một chứng từ đang lập (đơn đặt hàng, phiếu trả hàng, chuyển kho, xuất huỷ). Thêm
 * sản phẩm bằng mã (máy quét mã vạch gõ mã rồi Enter), nhập trùng mã thì cộng dồn số lượng.
 */
public final class LineEditor extends JPanel {

	private static final long serialVersionUID = 1L;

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
		private int quantity;
		private StockBucket bucket = StockBucket.SELLABLE;
		private Double discount;
		private Double unitCost;
		private double costPrice;

		public Row(String productId, String name, ProductKind kind, double price, int quantity) {
			this.productId = productId;
			this.name = name;
			this.kind = kind;
			this.price = price;
			this.quantity = quantity;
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

		public int quantity() {
			return quantity;
		}

		public StockBucket bucket() {
			return bucket;
		}

		public Double discount() {
			return discount;
		}

		/** Đơn giá nhập tay, {@code null} khi dùng chiết khấu. */
		public Double unitCost() {
			return discount == null ? unitCost : null;
		}

		public Row discount(Double value) {
			discount = value;
			if (value != null) {
				unitCost = null;
			}
			return this;
		}

		public Row unitCost(Double value) {
			unitCost = value;
			if (value != null) {
				discount = null;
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

		public Row bucket(StockBucket value) {
			bucket = value == null ? StockBucket.SELLABLE : value;
			return this;
		}

		/** Giá nhập dự kiến (server tính lại khi lưu), {@code null} nếu chưa có. */
		public Double effectiveCost() {
			if (discount != null) {
				return BigDecimal.valueOf(price).multiply(BigDecimal.valueOf(100 - discount)).movePointLeft(2)
						.setScale(0, RoundingMode.HALF_UP).doubleValue();
			}
			return unitCost;
		}
	}

	private final Set<Option> options;
	private final List<Row> rows = new ArrayList<>();
	private final LineModel model = new LineModel();
	private final JTable table = new JTable(model);
	private final JTextField txt_productId = new JTextField(16);
	private final JButton btn_add = Ui.button("Thêm", "add.svg");
	private final JButton btn_remove = Ui.button("Bỏ dòng", "clear.svg");
	private final JLabel lbl_total = Ui.bold("");
	/** Gọi khi thêm một sản phẩm mới (ví dụ để điền sẵn chiết khấu theo nhà cung cấp). */
	private transient java.util.function.Consumer<Row> onAdded = row -> {
	};

	public LineEditor(Option... options) {
		super(new BorderLayout(0, 6));
		this.options = options.length == 0 ? EnumSet.noneOf(Option.class) : EnumSet.of(options[0], options);
		txt_productId.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã sản phẩm, Enter để thêm");
		txt_productId.addActionListener(e -> addById());
		btn_add.addActionListener(e -> addById());
		btn_remove.addActionListener(e -> removeSelected());
		add(Ui.row(new JLabel("Sản phẩm:"), txt_productId, btn_add, btn_remove, lbl_total), BorderLayout.NORTH);

		table.setRowHeight(28);
		table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		table.getTableHeader().setReorderingAllowed(false);
		table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
		if (this.options.contains(Option.BUCKET)) {
			JComboBox<StockBucket> buckets = new JComboBox<>(StockBucket.values());
			@SuppressWarnings({ "unchecked", "rawtypes" })
			javax.swing.ListCellRenderer<? super StockBucket> renderer = (javax.swing.ListCellRenderer) Ui.enumRenderer();
			buckets.setRenderer(renderer);
			table.getColumnModel().getColumn(model.bucketColumn()).setCellEditor(new DefaultCellEditor(buckets));
		}
		table.setDefaultRenderer(StockBucket.class, Ui.enumTableRenderer());
		Ui.columnWidths(table, 110, 260);
		JScrollPane scroll = new JScrollPane(table);
		scroll.setPreferredSize(new Dimension(this.options.contains(Option.PURCHASE_COST) ? 820 : 620, 260));
		add(scroll, BorderLayout.CENTER);
		updateTotal();
	}

	public void onAdded(java.util.function.Consumer<Row> listener) {
		onAdded = listener;
	}

	public List<Row> rows() {
		stopEditing();
		return List.copyOf(rows);
	}

	public void stopEditing() {
		if (table.isEditing()) {
			table.getCellEditor().stopCellEditing();
		}
	}

	public void clear() {
		rows.clear();
		model.fireTableDataChanged();
		updateTotal();
	}

	/** Thêm dòng (hoặc cộng dồn số lượng nếu sản phẩm và loại hàng đã có). */
	public void add(Row row) {
		for (Row existing : rows) {
			if (existing.productId.equals(row.productId) && existing.bucket == row.bucket) {
				existing.quantity += row.quantity;
				model.fireTableDataChanged();
				updateTotal();
				return;
			}
		}
		rows.add(row);
		onAdded.accept(row);
		model.fireTableDataChanged();
		updateTotal();
	}

	public void add(ProductDto product, int quantity) {
		add(new Row(product.productId(), product.name(), product.kind(), product.price(), quantity)
				.costPrice(product.costPrice()));
	}

	/** Lấy dòng đầu tiên có lỗi để báo; {@code null} nếu mọi dòng hợp lệ. */
	public String validateRows() {
		stopEditing();
		if (rows.isEmpty()) {
			return "Chưa có sản phẩm nào";
		}
		for (Row row : rows) {
			if (row.quantity <= 0) {
				return "Số lượng của " + row.productId + " phải lớn hơn 0";
			}
		}
		return null;
	}

	/** Cho các dòng hiện tại (ví dụ đổi nhà cung cấp thì áp lại chiết khấu mặc định). */
	public boolean contains(String productId) {
		return rows.stream().anyMatch(row -> row.productId.equals(productId));
	}

	public void forEachRow(java.util.function.Consumer<Row> action) {
		stopEditing();
		rows.forEach(action);
		model.fireTableDataChanged();
		updateTotal();
	}

	private void addById() {
		String id = txt_productId.getText().trim();
		if (id.isEmpty()) {
			txt_productId.requestFocusInWindow();
			return;
		}
		btn_add.setEnabled(false);
		Background.run(() -> ClientContext.api().product(id), product -> {
			btn_add.setEnabled(true);
			add(product, 1);
			txt_productId.setText("");
			txt_productId.requestFocusInWindow();
		}, error -> {
			btn_add.setEnabled(true);
			FormDialog.error(this, Toasts.message(error));
			txt_productId.selectAll();
			txt_productId.requestFocusInWindow();
		});
	}

	private void removeSelected() {
		int row = table.getSelectedRow();
		if (row < 0) {
			return;
		}
		stopEditing();
		rows.remove(table.convertRowIndexToModel(row));
		model.fireTableDataChanged();
		updateTotal();
	}

	private void updateTotal() {
		if (!options.contains(Option.PURCHASE_COST)) {
			int quantity = rows.stream().mapToInt(r -> r.quantity).sum();
			lbl_total.setText(rows.isEmpty() ? "" : rows.size() + " sản phẩm, " + quantity + " cái");
			return;
		}
		double total = 0;
		for (Row row : rows) {
			Double cost = row.effectiveCost();
			total += cost == null ? 0 : cost * row.quantity;
		}
		lbl_total.setText("Tổng tiền dự kiến: " + Money.vnd(total));
	}

	private final class LineModel extends AbstractTableModel {

		private static final long serialVersionUID = 1L;

		private List<String> columns() {
			List<String> columns = new ArrayList<>(List.of("Mã sản phẩm", "Tên sản phẩm"));
			if (options.contains(Option.BUCKET)) {
				columns.add("Lấy từ");
			}
			columns.add("Số lượng");
			if (options.contains(Option.PURCHASE_COST)) {
				columns.addAll(List.of("Giá bìa/giá bán", "Chiết khấu %", "Giá nhập", "Thành tiền"));
			}
			return columns;
		}

		int bucketColumn() {
			return 2;
		}

		private String column(int index) {
			return columns().get(index);
		}

		@Override
		public int getRowCount() {
			return rows.size();
		}

		@Override
		public int getColumnCount() {
			return columns().size();
		}

		@Override
		public String getColumnName(int column) {
			return column(column);
		}

		@Override
		public Class<?> getColumnClass(int column) {
			return switch (column(column)) {
			case "Số lượng" -> Integer.class;
			case "Chiết khấu %", "Giá nhập" -> Double.class;
			case "Lấy từ" -> StockBucket.class;
			default -> String.class;
			};
		}

		@Override
		public boolean isCellEditable(int row, int column) {
			return switch (column(column)) {
			case "Số lượng", "Lấy từ", "Chiết khấu %", "Giá nhập" -> true;
			default -> false;
			};
		}

		@Override
		public Object getValueAt(int rowIndex, int column) {
			Row row = rows.get(rowIndex);
			return switch (column(column)) {
			case "Mã sản phẩm" -> row.productId;
			case "Tên sản phẩm" -> row.name;
			case "Lấy từ" -> row.bucket;
			case "Số lượng" -> row.quantity;
			case "Giá bìa/giá bán" -> Money.vnd(row.price);
			case "Chiết khấu %" -> row.discount;
			case "Giá nhập" -> row.effectiveCost();
			case "Thành tiền" -> row.effectiveCost() == null ? "" : Money.vnd(row.effectiveCost() * row.quantity);
			default -> "";
			};
		}

		@Override
		public void setValueAt(Object value, int rowIndex, int column) {
			Row row = rows.get(rowIndex);
			switch (column(column)) {
			case "Số lượng" -> row.quantity = value == null ? 0 : (Integer) value;
			case "Lấy từ" -> row.bucket((StockBucket) value);
			case "Chiết khấu %" -> {
				Double discount = (Double) value;
				if (discount == null || (discount >= 0 && discount <= 100)) {
					row.discount(discount);
				}
			}
			case "Giá nhập" -> {
				Double cost = (Double) value;
				if (cost == null || cost >= 0) {
					row.unitCost(cost);
				}
			}
			default -> {
			}
			}
			fireTableRowsUpdated(rowIndex, rowIndex);
			updateTotal();
		}
	}
}
