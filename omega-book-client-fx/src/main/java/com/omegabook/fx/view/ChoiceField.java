package com.omegabook.fx.view;

import java.util.List;
import java.util.Objects;

import javafx.scene.control.ComboBox;

/** Ô chọn một giá trị trong danh sách {@link Choice} (trạng thái, cửa hàng, nhà cung cấp...). */
public class ChoiceField<V> extends ComboBox<Choice<V>> {

	public ChoiceField(List<Choice<V>> choices) {
		getItems().setAll(choices);
		if (!choices.isEmpty()) {
			getSelectionModel().select(0);
		}
		setMaxWidth(Double.MAX_VALUE);
	}

	@SafeVarargs
	public static <E extends Enum<E>> ChoiceField<E> ofEnum(String allLabel, E... values) {
		return new ChoiceField<>(Choice.ofEnum(allLabel, values));
	}

	/** Giá trị đang chọn, {@code null} nếu chưa chọn hoặc chọn "Tất cả". */
	public V selectedValue() {
		Choice<V> choice = getValue();
		return choice == null ? null : choice.value();
	}

	/** Chọn dòng có giá trị {@code value}; giữ nguyên nếu không có. */
	public void select(V value) {
		for (Choice<V> choice : getItems()) {
			if (Objects.equals(choice.value(), value)) {
				setValue(choice);
				return;
			}
		}
	}
}
