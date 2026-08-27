package com.omegabook.fx.screens.reports;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import com.omegabook.client.export.ReportExcel;

import atlantafx.base.theme.Styles;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;

/**
 * Bảng số liệu thống kê khai báo theo cột ({@link ReportColumn}): cột giá vốn, lợi nhuận ẩn hẳn khi người xem không có
 * quyền; cột kỳ so sánh chỉ hiện khi có so sánh; dòng tổng in đậm luôn nằm cuối (bảng có dòng tổng không sắp xếp theo
 * cột, như bản Swing); bảng không có dòng tổng bấm tiêu đề cột để sắp xếp, giữ cách sắp khi tải lại. Xuất Excel đúng
 * như đang hiện. Chỉ dùng trên luồng JavaFX.
 */
public final class ReportTable<T> {

	private final List<ReportColumn<T>> allColumns;
	private final boolean sortable;
	private final TableView<T> table = new TableView<>();
	private final ObservableList<T> items = FXCollections.observableArrayList();
	private final Label placeholder = new Label("Không có số liệu");
	private List<ReportColumn<T>> columns = List.of();
	private List<T> rows = List.of();
	private T total;
	private Boolean profitVisible;
	private boolean compareVisible;
	private String defaultSortColumn;
	private TableColumn.SortType defaultSortType = TableColumn.SortType.DESCENDING;
	private Consumer<T> onOpen;

	/** @param sortable cho phép bấm tiêu đề cột để sắp xếp (dòng tổng luôn nằm cuối) */
	@SafeVarargs
	public ReportTable(String id, boolean sortable, ReportColumn<T>... columns) {
		List<ReportColumn<T>> list = new ArrayList<>(columns.length);
		for (ReportColumn<T> column : columns) {
			list.add(Objects.requireNonNull(column));
		}
		this.allColumns = List.copyOf(list);
		this.sortable = sortable;
		table.setId(id);
		table.getStyleClass().addAll("ob-table", "ob-report-table", Styles.STRIPED, Styles.DENSE);
		table.setItems(items);
		table.setPlaceholder(placeholder);
		table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
		table.setRowFactory(view -> {
			TableRow<T> row = new TableRow<>() {
				@Override
				protected void updateItem(T item, boolean empty) {
					super.updateItem(item, empty);
					boolean isTotal = !empty && item != null && item == total;
					if (isTotal != getStyleClass().contains("ob-total-row")) {
						if (isTotal) {
							getStyleClass().add("ob-total-row");
						} else {
							getStyleClass().remove("ob-total-row");
						}
					}
				}
			};
			row.setOnMouseClicked(e -> {
				if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2 && !row.isEmpty()) {
					open(row.getItem());
				}
			});
			return row;
		});
		table.setOnKeyPressed(e -> {
			if (e.getCode() == KeyCode.ENTER) {
				open(table.getSelectionModel().getSelectedItem());
				e.consume();
			}
		});
		// Dòng tổng luôn ở cuối khi sắp xếp; bỏ sắp xếp thì trở lại thứ tự server trả
		table.setSortPolicy(view -> {
			Comparator<T> order = view.getComparator();
			List<T> sorted = new ArrayList<>(rows);
			if (order != null) {
				sorted.sort(order);
			}
			if (total != null) {
				sorted.add(total);
			}
			if (!sorted.equals(items)) {
				items.setAll(sorted);
			}
			return true;
		});
		applyColumns(false, false);
	}

	public TableView<T> node() {
		return table;
	}

	/** Chữ khi bảng trống, ví dụ "Không có sản phẩm nào bán trong kỳ". */
	public ReportTable<T> placeholder(String text) {
		placeholder.setText(text);
		return this;
	}

	/** Sắp xếp mặc định (khi người dùng chưa bấm tiêu đề cột nào). */
	public ReportTable<T> defaultSort(String columnName, TableColumn.SortType type) {
		defaultSortColumn = columnName;
		defaultSortType = type;
		restoreSort(List.of());
		return this;
	}

	/** Nhấp đúp hoặc Enter trên một dòng số liệu (không phải dòng tổng). */
	public ReportTable<T> onOpen(Consumer<T> handler) {
		onOpen = handler;
		return this;
	}

	private void open(T item) {
		if (onOpen != null && item != null && item != total) {
			onOpen.accept(item);
		}
	}

	/**
	 * Hiện số liệu mới, thay toàn bộ số liệu cũ.
	 *
	 * @param newTotal       dòng tổng ở cuối, {@code null} nếu không có
	 * @param profit         hiện các cột giá vốn, lợi nhuận
	 * @param compareColumns hiện các cột kỳ so sánh
	 */
	public void show(List<T> newRows, T newTotal, boolean profit, boolean compareColumns) {
		if (profitVisible == null || profitVisible != profit || compareVisible != compareColumns) {
			applyColumns(profit, compareColumns);
		}
		rows = List.copyOf(newRows);
		total = newTotal;
		List<T> all = new ArrayList<>(rows);
		if (total != null) {
			all.add(total);
		}
		items.setAll(all);
		if (sortable && !table.getSortOrder().isEmpty()) {
			table.sort();
		}
		table.refresh();
	}

	public void show(List<T> newRows, T newTotal, boolean profit) {
		show(newRows, newTotal, profit, false);
	}

	public void clear() {
		rows = List.of();
		total = null;
		items.clear();
	}

	/** Các dòng số liệu như server trả (không kể dòng tổng). */
	public List<T> rows() {
		return rows;
	}

	public T total() {
		return total;
	}

	/** Các dòng theo thứ tự đang hiện (đã sắp xếp), không kể dòng tổng. */
	public List<T> viewRows() {
		return items.stream().filter(item -> item != total).toList();
	}

	/** Tên các cột đang hiện. */
	public List<String> columnNames() {
		return columns.stream().map(ReportColumn::name).toList();
	}

	/** Chữ đang hiện ở ô (dòng theo thứ tự đang hiện, kể cả dòng tổng). */
	public String cellText(int row, String columnName) {
		for (ReportColumn<T> column : columns) {
			if (column.name().equals(columnName)) {
				return column.display(column.read(items.get(row)));
			}
		}
		throw new IllegalArgumentException("Không có cột " + columnName);
	}

	/** Bảng Excel đúng như đang hiện: các cột đang hiện, thứ tự dòng đang sắp, dòng tổng ở cuối. */
	public ReportExcel.Table toExcel(String caption) {
		return ReportColumn.excel(caption, columns, viewRows(), total);
	}

	private record SavedSort(String column, TableColumn.SortType type) {
	}

	private void applyColumns(boolean profit, boolean compareColumns) {
		List<SavedSort> saved = new ArrayList<>();
		for (TableColumn<T, ?> column : table.getSortOrder()) {
			saved.add(new SavedSort(column.getText(), column.getSortType()));
		}
		profitVisible = profit;
		compareVisible = compareColumns;
		columns = allColumns.stream().filter(column -> column.visible(profit, compareColumns)).toList();
		List<TableColumn<T, Object>> created = new ArrayList<>();
		for (ReportColumn<T> column : columns) {
			created.add(column(column));
		}
		table.getColumns().setAll(created);
		restoreSort(saved);
	}

	private TableColumn<T, Object> column(ReportColumn<T> spec) {
		TableColumn<T, Object> column = new TableColumn<>(spec.name());
		column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(spec.read(cell.getValue())));
		column.setCellFactory(c -> new TableCell<>() {
			{
				if (spec.kind().numeric()) {
					getStyleClass().add("money");
				}
			}

			@Override
			protected void updateItem(Object item, boolean empty) {
				super.updateItem(item, empty);
				setText(empty ? null : spec.display(item));
			}
		});
		column.setComparator(ReportColumn.VALUE_ORDER);
		column.setPrefWidth(spec.width());
		column.setReorderable(false);
		column.setSortable(sortable);
		if (spec.kind().numeric()) {
			column.getStyleClass().add("money");
		}
		return column;
	}

	private void restoreSort(List<SavedSort> saved) {
		if (!sortable) {
			return;
		}
		List<TableColumn<T, ?>> order = new ArrayList<>();
		for (SavedSort key : saved) {
			find(key.column()).ifPresent(column -> {
				column.setSortType(key.type());
				order.add(column);
			});
		}
		if (order.isEmpty() && defaultSortColumn != null) {
			find(defaultSortColumn).ifPresent(column -> {
				column.setSortType(defaultSortType);
				order.add(column);
			});
		}
		table.getSortOrder().setAll(order);
	}

	private java.util.Optional<TableColumn<T, ?>> find(String name) {
		return table.getColumns().stream().filter(column -> column.getText().equals(name)).findFirst();
	}
}
