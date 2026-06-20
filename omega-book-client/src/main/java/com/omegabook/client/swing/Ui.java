package com.omegabook.client.swing;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Date;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.enums.Permission;
import com.toedter.calendar.JDateChooser;

import utilities.SVGIcon;

/** Các mảnh giao diện dùng chung cho những màn hình viết tay (không qua Form Editor). */
public final class Ui {

	public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
	public static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
	private static final String ICONS = "resources/imgs/public/";

	private Ui() {
	}

	/**
	 * Khoá các nút khi nhân viên không có quyền (ở cửa hàng gốc hoặc toàn chuỗi). Chỉ để dễ dùng: server luôn kiểm
	 * tra lại.
	 */
	public static void lockWithout(Permission permission, Component... controls) {
		if (ClientContext.can(permission)) {
			return;
		}
		for (Component control : controls) {
			control.setEnabled(false);
			if (control instanceof javax.swing.JComponent component) {
				component.setToolTipText("Bạn không có quyền \"" + permission.displayName() + "\"");
			}
		}
	}

	/** Bảng chỉ đọc, chọn một dòng. */
	public static DefaultTableModel readOnlyModel(String... columns) {
		return new DefaultTableModel(columns, 0) {
			private static final long serialVersionUID = 1L;

			@Override
			public boolean isCellEditable(int row, int column) {
				return false;
			}
		};
	}

	public static JTable table(DefaultTableModel model) {
		JTable table = new JTable(model);
		table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		table.getTableHeader().setReorderingAllowed(false);
		table.setRowHeight(28);
		table.setFillsViewportHeight(true);
		return table;
	}

	public static void alignRight(JTable table, int... columns) {
		DefaultTableCellRenderer right = new DefaultTableCellRenderer();
		right.setHorizontalAlignment(SwingConstants.RIGHT);
		for (int column : columns) {
			table.getColumnModel().getColumn(column).setCellRenderer(right);
		}
	}

	public static void columnWidths(JTable table, int... widths) {
		for (int i = 0; i < widths.length && i < table.getColumnCount(); i++) {
			if (widths[i] > 0) {
				table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
			}
		}
	}

	/** Nút có biểu tượng trong {@code resources/imgs/public/} ({@code null} nếu không cần). */
	public static JButton button(String text, String icon) {
		JButton button = new JButton(text);
		if (icon != null) {
			button.setIcon(SVGIcon.getSVGIcon(ICONS + icon));
		}
		return button;
	}

	/** Nút chính (nền màu nhấn) như nút "Thêm mới" ở các màn hình khác. */
	public static JButton primaryButton(String text, String icon) {
		JButton button = new JButton(text);
		button.putClientProperty(FlatClientProperties.STYLE,
				"background: $Menu.background;" + "foreground: $Menu.foreground");
		if (icon != null) {
			button.setIcon(SVGIcon.getPrimarySVGIcon(ICONS + icon));
		}
		return button;
	}

	/** Khung có tiêu đề bao quanh {@code content}. */
	public static JPanel titled(String title, Component content) {
		JPanel panel = new JPanel(new BorderLayout());
		panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder(title),
				BorderFactory.createEmptyBorder(4, 6, 6, 6)));
		panel.add(content, BorderLayout.CENTER);
		return panel;
	}

	public static JPanel row(Component... components) {
		JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
		for (Component component : components) {
			panel.add(component);
		}
		return panel;
	}

	public static JLabel bold(String text) {
		JLabel label = new JLabel(text);
		label.putClientProperty(FlatClientProperties.STYLE, "font: bold");
		return label;
	}

	public static JDateChooser dateChooser() {
		JDateChooser chooser = new JDateChooser();
		chooser.setDateFormatString("dd/MM/yyyy");
		chooser.setPreferredSize(new java.awt.Dimension(130, 30));
		return chooser;
	}

	public static LocalDate localDate(JDateChooser chooser) {
		Date date = chooser.getDate();
		return date == null ? null : date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
	}

	public static String format(LocalDateTime value) {
		return value == null ? "" : DATE_TIME.format(value);
	}

	public static String format(LocalDate value) {
		return value == null ? "" : DATE.format(value);
	}

	public static String text(String value) {
		return value == null ? "" : value;
	}

	/** Tên hiển thị của enum có {@code displayName()} (mọi enum trong omega-book-common), còn lại là toString. */
	public static String label(Object value) {
		if (value == null) {
			return "";
		}
		if (value instanceof Enum<?>) {
			try {
				Object name = value.getClass().getMethod("displayName").invoke(value);
				if (name != null) {
					return name.toString();
				}
			} catch (ReflectiveOperationException e) {
				// enum không có displayName: dùng tên hằng
			}
		}
		return value.toString();
	}

	/** Hiển thị tên tiếng Việt của enum trong JComboBox ({@code null}: "Tất cả"). */
	public static javax.swing.ListCellRenderer<Object> enumRenderer() {
		return new javax.swing.DefaultListCellRenderer() {
			private static final long serialVersionUID = 1L;

			@Override
			public Component getListCellRendererComponent(javax.swing.JList<?> list, Object value, int index,
					boolean isSelected, boolean cellHasFocus) {
				return super.getListCellRendererComponent(list, value == null ? "Tất cả" : label(value), index,
						isSelected, cellHasFocus);
			}
		};
	}

	/** Hiển thị tên tiếng Việt của enum trong ô bảng. */
	public static DefaultTableCellRenderer enumTableRenderer() {
		return new DefaultTableCellRenderer() {
			private static final long serialVersionUID = 1L;

			@Override
			protected void setValue(Object value) {
				setText(label(value));
			}
		};
	}

	/** Combo chọn một giá trị enum, có dòng "Tất cả" ({@code null}) ở đầu nếu {@code withAll}. */
	@SafeVarargs
	public static <E extends Enum<E>> javax.swing.JComboBox<E> enumCombo(boolean withAll, E... values) {
		javax.swing.JComboBox<E> combo = new javax.swing.JComboBox<>();
		if (withAll) {
			combo.addItem(null);
		}
		for (E value : values) {
			combo.addItem(value);
		}
		@SuppressWarnings({ "unchecked", "rawtypes" })
		javax.swing.ListCellRenderer<? super E> renderer = (javax.swing.ListCellRenderer) enumRenderer();
		combo.setRenderer(renderer);
		return combo;
	}

	@SuppressWarnings("unchecked")
	public static <E> E selected(javax.swing.JComboBox<E> combo) {
		return (E) combo.getSelectedItem();
	}

	/** Số nguyên ≥ 0 trong ô nhập, {@code null} nếu không hợp lệ. */
	public static Integer nonNegativeInt(javax.swing.JTextField field) {
		try {
			int value = Integer.parseInt(field.getText().trim().replace(" ", ""));
			return value < 0 ? null : value;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** Số tiền trong ô nhập (chấp nhận "1.200.000", "1,200,000", "1200000"), {@code null} nếu không hợp lệ. */
	public static Double amount(javax.swing.JTextField field) {
		String text = field.getText().trim().replace(" ", "").replace(".", "").replace(",", "").replace("đ", "")
				.replace("₫", "");
		try {
			double value = Double.parseDouble(text);
			return Double.isFinite(value) ? value : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** Chọn dòng {@code modelRow} của bảng (nếu còn hiển thị) và cuộn tới dòng đó. */
	public static void select(JTable table, int modelRow) {
		if (modelRow < 0 || modelRow >= table.getModel().getRowCount()) {
			table.clearSelection();
			return;
		}
		int viewRow = table.convertRowIndexToView(modelRow);
		if (viewRow >= 0) {
			table.setRowSelectionInterval(viewRow, viewRow);
			table.scrollRectToVisible(table.getCellRect(viewRow, 0, true));
		}
	}
}
