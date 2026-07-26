package com.omegabook.client.swing;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableModel;

import com.omegabook.client.print.Money;
import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.Denominations;

/**
 * Bảng đếm tiền theo mệnh giá (mở ca, nộp tiền, kết ca): mỗi dòng một mệnh giá, chỉ sửa cột số tờ; thành tiền và
 * tổng cộng tự tính.
 */
public final class CashCountEditor extends JPanel {

	private static final long serialVersionUID = 1L;
	private static final int QUANTITY = 1;
	private static final int AMOUNT = 2;

	private final DefaultTableModel model = new DefaultTableModel(new String[] { "Mệnh giá", "Số tờ", "Thành tiền" },
			0) {
		private static final long serialVersionUID = 1L;

		@Override
		public boolean isCellEditable(int row, int column) {
			return column == QUANTITY;
		}

		@Override
		public Class<?> getColumnClass(int column) {
			return column == QUANTITY ? Integer.class : String.class;
		}
	};
	private final JTable table = Ui.table(model);
	private final JLabel lbl_total = Ui.bold("");
	private final List<Runnable> listeners = new ArrayList<>();

	public CashCountEditor() {
		super(new BorderLayout(0, 4));
		for (int denomination : Denominations.VALUES) {
			model.addRow(new Object[] { Money.vnd(denomination), 0, Money.vnd(0) });
		}
		table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
		table.setSurrendersFocusOnKeystroke(true);
		Ui.alignRight(table, 0, 2);
		model.addTableModelListener(e -> {
			if (e.getColumn() == QUANTITY || e.getColumn() == javax.swing.event.TableModelEvent.ALL_COLUMNS) {
				recalculate();
			}
		});
		JScrollPane scroll = new JScrollPane(table);
		scroll.setPreferredSize(new Dimension(380, table.getRowHeight() * (Denominations.VALUES.size() + 1) + 8));
		add(scroll, BorderLayout.CENTER);
		lbl_total.setHorizontalAlignment(SwingConstants.RIGHT);
		add(lbl_total, BorderLayout.SOUTH);
		recalculate();
	}

	/** Gọi lại khi số đếm thay đổi (để cập nhật các ô phụ thuộc tổng tiền). */
	public void onChange(Runnable listener) {
		listeners.add(listener);
	}

	/** Kết thúc ô đang sửa để đọc được số vừa gõ. */
	public void stopEditing() {
		if (table.isEditing() && !table.getCellEditor().stopCellEditing()) {
			table.getCellEditor().cancelCellEditing();
		}
	}

	/** Lỗi nhập liệu, {@code null} nếu hợp lệ. */
	public String validateRows() {
		stopEditing();
		for (int row = 0; row < model.getRowCount(); row++) {
			Object value = model.getValueAt(row, QUANTITY);
			if (value != null && ((Integer) value) < 0) {
				return "Số tờ mệnh giá " + model.getValueAt(row, 0) + " không được âm";
			}
		}
		return null;
	}

	/** Các mệnh giá có số tờ lớn hơn 0. */
	public List<CashCountLine> lines() {
		stopEditing();
		List<CashCountLine> lines = new ArrayList<>();
		for (int row = 0; row < model.getRowCount(); row++) {
			int quantity = quantity(row);
			if (quantity > 0) {
				lines.add(new CashCountLine(Denominations.VALUES.get(row), quantity));
			}
		}
		return lines;
	}

	public double total() {
		double total = 0;
		for (int row = 0; row < model.getRowCount(); row++) {
			total += (double) Denominations.VALUES.get(row) * Math.max(0, quantity(row));
		}
		return total;
	}

	public void focusFirst() {
		table.requestFocusInWindow();
		table.changeSelection(0, QUANTITY, false, false);
	}

	private int quantity(int row) {
		Object value = model.getValueAt(row, QUANTITY);
		return value == null ? 0 : (Integer) value;
	}

	private void recalculate() {
		for (int row = 0; row < model.getRowCount(); row++) {
			String amount = Money.vnd((double) Denominations.VALUES.get(row) * Math.max(0, quantity(row)));
			if (!amount.equals(model.getValueAt(row, AMOUNT))) {
				model.setValueAt(amount, row, AMOUNT);
			}
		}
		lbl_total.setText("Tổng cộng: " + Money.vnd(total()));
		listeners.forEach(Runnable::run);
	}
}
