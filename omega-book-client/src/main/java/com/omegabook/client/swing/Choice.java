package com.omegabook.client.swing;

import java.util.Objects;

import javax.swing.JComboBox;

/** Một lựa chọn trong JComboBox: hiển thị {@code label}, mang theo {@code value} ({@code null}: "Tất cả"). */
public record Choice<V>(String label, V value) {

	public static <V> Choice<V> all(String label) {
		return new Choice<>(label, null);
	}

	@Override
	public String toString() {
		return label;
	}

	/** Giá trị đang chọn của combo, {@code null} nếu chưa chọn hoặc chọn "Tất cả". */
	@SuppressWarnings("unchecked")
	public static <V> V selected(JComboBox<Choice<V>> combo) {
		Choice<V> choice = (Choice<V>) combo.getSelectedItem();
		return choice == null ? null : choice.value();
	}

	/** Chọn dòng có giá trị {@code value}; giữ nguyên nếu không có. */
	public static <V> void select(JComboBox<Choice<V>> combo, V value) {
		for (int i = 0; i < combo.getItemCount(); i++) {
			if (Objects.equals(combo.getItemAt(i).value(), value)) {
				combo.setSelectedIndex(i);
				return;
			}
		}
	}
}
