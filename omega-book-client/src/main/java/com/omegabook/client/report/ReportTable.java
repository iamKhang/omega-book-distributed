package com.omegabook.client.report;

import java.awt.Component;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.RowSorter;
import javax.swing.SortOrder;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableColumn;
import javax.swing.table.TableRowSorter;

import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.swing.Ui;

/**
 * Bảng số liệu thống kê khai báo theo cột: mỗi cột biết cách lấy giá trị từ một dòng, kiểu số liệu (để định dạng,
 * sắp xếp đúng và ghi ô số khi xuất Excel) và có phải cột giá vốn, lợi nhuận hay không (ẩn hẳn khi người xem không có
 * quyền, không hiện 0). Có thể có một dòng tổng in đậm ở cuối; bảng có dòng tổng thì không sắp xếp theo cột.
 * Chỉ dùng trên EDT.
 */
public final class ReportTable<T> {

	/** Kiểu số liệu của cột. Tiền, phần trăm là {@link Double}; phần trăm đã nhân 100. */
	public enum Kind {
		TEXT(String.class, ReportExcel.Format.TEXT),
		INTEGER(Integer.class, ReportExcel.Format.INTEGER),
		MONEY(Double.class, ReportExcel.Format.MONEY),
		PERCENT(Double.class, ReportExcel.Format.PERCENT),
		DECIMAL(Double.class, ReportExcel.Format.DECIMAL),
		DATE(LocalDate.class, ReportExcel.Format.DATE),
		DATE_TIME(LocalDateTime.class, ReportExcel.Format.DATE_TIME);

		private final Class<?> type;
		private final ReportExcel.Format format;

		Kind(Class<?> type, ReportExcel.Format format) {
			this.type = type;
			this.format = format;
		}
	}

	/**
	 * Một cột.
	 *
	 * @param value    lấy giá trị từ một dòng ({@code null}: ô trống)
	 * @param profit   cột giá vốn, lợi nhuận: chỉ hiện khi người xem có quyền
	 * @param compare  cột của kỳ so sánh: chỉ hiện khi có so sánh
	 * @param nullText chữ thay cho ô trống (ví dụ "Chưa bán"), {@code null} để trống
	 */
	public record Column<T>(String name, Kind kind, Function<? super T, ?> value, int width, boolean profit,
			boolean compare, String nullText) {

		private static <T> Column<T> of(String name, Kind kind, Function<? super T, ?> value, int width) {
			return new Column<>(name, kind, value, width, false, false, null);
		}

		public static <T> Column<T> text(String name, Function<? super T, ?> value, int width) {
			return of(name, Kind.TEXT, value, width);
		}

		public static <T> Column<T> integer(String name, Function<? super T, ?> value) {
			return of(name, Kind.INTEGER, value, 80);
		}

		public static <T> Column<T> money(String name, Function<? super T, ?> value) {
			return of(name, Kind.MONEY, value, 120);
		}

		public static <T> Column<T> percent(String name, Function<? super T, ?> value) {
			return of(name, Kind.PERCENT, value, 80);
		}

		public static <T> Column<T> decimal(String name, Function<? super T, ?> value) {
			return of(name, Kind.DECIMAL, value, 80);
		}

		public static <T> Column<T> date(String name, Function<? super T, ?> value) {
			return of(name, Kind.DATE, value, 100);
		}

		public static <T> Column<T> dateTime(String name, Function<? super T, ?> value) {
			return of(name, Kind.DATE_TIME, value, 130);
		}

		/** Cột giá vốn, lợi nhuận. */
		public Column<T> profitOnly() {
			return new Column<>(name, kind, value, width, true, compare, nullText);
		}

		/** Cột của kỳ so sánh. */
		public Column<T> compareOnly() {
			return new Column<>(name, kind, value, width, profit, true, nullText);
		}

		public Column<T> withWidth(int newWidth) {
			return new Column<>(name, kind, value, newWidth, profit, compare, nullText);
		}

		public Column<T> whenEmpty(String text) {
			return new Column<>(name, kind, value, width, profit, compare, text);
		}

		boolean visible(boolean profitVisible, boolean compareVisible) {
			return (profitVisible || !profit) && (compareVisible || !compare);
		}

		Object read(T row) {
			Object raw = value.apply(row);
			if (raw == null) {
				return null;
			}
			return switch (kind) {
			case INTEGER -> raw instanceof Number number ? Integer.valueOf(number.intValue()) : raw;
			case MONEY, PERCENT, DECIMAL -> raw instanceof Number number ? Double.valueOf(number.doubleValue()) : raw;
			case TEXT -> raw instanceof String ? raw : Ui.label(raw);
			default -> raw;
			};
		}
	}

	private final List<Column<T>> allColumns;
	private final Model model = new Model();
	private final JTable table;
	private final TableRowSorter<Model> sorter;
	private final JScrollPane scrollPane;
	private List<Column<T>> columns;
	private List<T> rows = List.of();
	private T total;
	private boolean profitVisible;
	private boolean compareVisible;
	private String defaultSortColumn;
	private SortOrder defaultSortOrder = SortOrder.DESCENDING;

	/** @param sortable cho phép bấm tiêu đề cột để sắp xếp (bảng không có dòng tổng) */
	@SafeVarargs
	public ReportTable(boolean sortable, Column<T>... columns) {
		List<Column<T>> list = new ArrayList<>(columns.length);
		for (Column<T> column : columns) {
			list.add(Objects.requireNonNull(column));
		}
		this.allColumns = List.copyOf(list);
		this.columns = allColumns.stream().filter(column -> column.visible(false, false)).toList();
		table = new JTable(model) {
			private static final long serialVersionUID = 1L;

			// Rộng hơn khung thì cuộn ngang thay vì ép các cột hẹp lại
			@Override
			public boolean getScrollableTracksViewportWidth() {
				return getParent() == null || getPreferredSize().width < getParent().getWidth();
			}
		};
		table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		table.getTableHeader().setReorderingAllowed(false);
		table.setRowHeight(28);
		table.setFillsViewportHeight(true);
		if (sortable) {
			sorter = new TableRowSorter<>(model);
			table.setRowSorter(sorter);
		} else {
			sorter = null;
		}
		scrollPane = new JScrollPane(table);
		applyColumns();
	}

	public JTable table() {
		return table;
	}

	/** Bảng trong khung cuộn, để đặt lên màn hình. */
	public JScrollPane component() {
		return scrollPane;
	}

	/** Sắp xếp mặc định (khi người dùng chưa bấm tiêu đề cột nào). */
	public ReportTable<T> defaultSort(String columnName, SortOrder order) {
		defaultSortColumn = columnName;
		defaultSortOrder = order;
		if (sorter != null && sorter.getSortKeys().isEmpty()) {
			restoreSort(List.of());
		}
		return this;
	}

	/** Bấm đúp vào một dòng số liệu (không phải dòng tổng). */
	public void onDoubleClick(Consumer<T> handler) {
		table.addMouseListener(new MouseAdapter() {
			@Override
			public void mouseClicked(MouseEvent e) {
				if (e.getClickCount() != 2 || !SwingUtilities.isLeftMouseButton(e)) {
					return;
				}
				int viewRow = table.rowAtPoint(e.getPoint());
				if (viewRow < 0) {
					return;
				}
				int modelRow = table.convertRowIndexToModel(viewRow);
				if (modelRow < rows.size()) {
					handler.accept(rows.get(modelRow));
				}
			}
		});
	}

	/**
	 * Hiện số liệu mới.
	 *
	 * @param total         dòng tổng ở cuối, {@code null} nếu không có
	 * @param profitVisible hiện các cột giá vốn, lợi nhuận
	 */
	public void show(List<T> newRows, T newTotal, boolean profitVisible) {
		show(newRows, newTotal, profitVisible, false);
	}

	/** Như {@link #show(List, Object, boolean)}, thêm các cột kỳ so sánh khi {@code compareVisible}. */
	public void show(List<T> newRows, T newTotal, boolean profitVisible, boolean compareVisible) {
		List<SavedSort> keys = sorter == null ? List.of() : savedSort();
		boolean structureChanged = this.profitVisible != profitVisible || this.compareVisible != compareVisible;
		this.profitVisible = profitVisible;
		this.compareVisible = compareVisible;
		rows = List.copyOf(newRows);
		total = newTotal;
		if (structureChanged) {
			columns = allColumns.stream().filter(column -> column.visible(profitVisible, compareVisible)).toList();
			model.fireTableStructureChanged();
			applyColumns();
			restoreSort(keys);
		} else {
			model.fireTableDataChanged();
		}
	}

	public void clear() {
		rows = List.of();
		total = null;
		model.fireTableDataChanged();
	}

	public List<T> rows() {
		return rows;
	}

	public boolean isEmpty() {
		return rows.isEmpty();
	}

	/** Các dòng theo thứ tự đang hiện (đã sắp xếp), không kể dòng tổng. */
	public List<T> viewRows() {
		List<T> result = new ArrayList<>();
		for (int view = 0; view < table.getRowCount(); view++) {
			int modelRow = table.convertRowIndexToModel(view);
			if (modelRow < rows.size()) {
				result.add(rows.get(modelRow));
			}
		}
		return result;
	}

	/** Bảng Excel đúng như đang hiện: các cột đang hiện, thứ tự dòng đang sắp, dòng tổng ở cuối. */
	public ReportExcel.Table toExcel(String caption) {
		List<ReportExcel.Column> excelColumns = columns.stream()
				.map(column -> new ReportExcel.Column(column.name(), column.kind().format)).toList();
		List<List<Object>> data = new ArrayList<>();
		for (T row : viewRows()) {
			data.add(values(row));
		}
		if (total != null) {
			data.add(values(total));
		}
		return new ReportExcel.Table(caption, excelColumns, data, total != null);
	}

	private List<Object> values(T row) {
		List<Object> values = new ArrayList<>(columns.size());
		for (Column<T> column : columns) {
			Object value = column.read(row);
			values.add(value == null ? column.nullText() : value);
		}
		return values;
	}

	/** Cách sắp xếp đang dùng, lưu theo tên cột (vị trí cột đổi khi ẩn/hiện cột lợi nhuận). */
	private record SavedSort(String column, SortOrder order) {
	}

	private List<SavedSort> savedSort() {
		List<SavedSort> keys = new ArrayList<>();
		for (RowSorter.SortKey key : sorter.getSortKeys()) {
			if (key.getColumn() < columns.size()) {
				keys.add(new SavedSort(columns.get(key.getColumn()).name(), key.getSortOrder()));
			}
		}
		return keys;
	}

	private void restoreSort(List<SavedSort> keys) {
		if (sorter == null) {
			return;
		}
		List<RowSorter.SortKey> restored = new ArrayList<>();
		for (SavedSort key : keys) {
			int index = indexOf(key.column());
			if (index >= 0) {
				restored.add(new RowSorter.SortKey(index, key.order()));
			}
		}
		if (restored.isEmpty() && defaultSortColumn != null && indexOf(defaultSortColumn) >= 0) {
			restored.add(new RowSorter.SortKey(indexOf(defaultSortColumn), defaultSortOrder));
		}
		sorter.setSortKeys(restored);
	}

	private int indexOf(String name) {
		for (int i = 0; i < columns.size(); i++) {
			if (columns.get(i).name().equals(name)) {
				return i;
			}
		}
		return -1;
	}

	private void applyColumns() {
		for (int i = 0; i < columns.size() && i < table.getColumnCount(); i++) {
			TableColumn tableColumn = table.getColumnModel().getColumn(i);
			tableColumn.setPreferredWidth(columns.get(i).width());
			tableColumn.setCellRenderer(new Renderer(columns.get(i)));
		}
		if (sorter != null && sorter.getSortKeys().isEmpty()) {
			restoreSort(List.of());
		}
	}

	private boolean isTotal(int modelRow) {
		return total != null && modelRow == rows.size();
	}

	private final class Model extends AbstractTableModel {
		private static final long serialVersionUID = 1L;

		@Override
		public int getRowCount() {
			return rows.size() + (total == null ? 0 : 1);
		}

		@Override
		public int getColumnCount() {
			return columns.size();
		}

		@Override
		public String getColumnName(int column) {
			return columns.get(column).name();
		}

		@Override
		public Class<?> getColumnClass(int column) {
			return columns.get(column).kind().type;
		}

		@Override
		public Object getValueAt(int row, int column) {
			T item = row < rows.size() ? rows.get(row) : total;
			return item == null ? null : columns.get(column).read(item);
		}
	}

	private final class Renderer extends DefaultTableCellRenderer {
		private static final long serialVersionUID = 1L;
		private final Kind kind;
		private final String nullText;

		Renderer(Column<T> column) {
			this.kind = column.kind();
			this.nullText = column.nullText();
			setHorizontalAlignment(kind == Kind.TEXT ? SwingConstants.LEFT : SwingConstants.RIGHT);
		}

		@Override
		public Component getTableCellRendererComponent(JTable owner, Object value, boolean isSelected,
				boolean hasFocus, int row, int column) {
			Component component = super.getTableCellRendererComponent(owner, value, isSelected, hasFocus, row,
					column);
			boolean bold = isTotal(owner.convertRowIndexToModel(row));
			component.setFont(owner.getFont().deriveFont(bold ? Font.BOLD : Font.PLAIN));
			return component;
		}

		@Override
		protected void setValue(Object value) {
			setText(value == null && nullText != null ? nullText : format(kind, value));
		}
	}

	/** Chữ hiển thị của một ô. */
	static String format(Kind kind, Object value) {
		if (value == null) {
			return "";
		}
		return switch (kind) {
		case INTEGER -> value instanceof Number number ? ReportFormat.number(number.longValue()) : value.toString();
		case MONEY -> value instanceof Number number ? ReportFormat.money(number.doubleValue()) : value.toString();
		case PERCENT -> value instanceof Number number ? ReportFormat.percent(number.doubleValue()) : value.toString();
		case DECIMAL -> value instanceof Number number ? ReportFormat.decimal(number.doubleValue(), 2)
				: value.toString();
		case DATE -> value instanceof LocalDate date ? Ui.format(date) : value.toString();
		case DATE_TIME -> value instanceof LocalDateTime dateTime ? Ui.format(dateTime) : value.toString();
		case TEXT -> value.toString();
		};
	}
}
