package com.omegabook.fx.ui;

import java.time.LocalDate;

import com.omegabook.client.format.Formats;

import javafx.scene.control.DatePicker;
import javafx.util.StringConverter;

/**
 * Ô chọn ngày theo kiểu Việt Nam: {@code dd/MM/yyyy}, gõ tay được ({@code 3/2/2026}), tuần bắt đầu thứ Hai. Gõ ngày sai
 * thì giữ ngày cũ khi rời ô.
 */
public final class DatePickers {

	public static final StringConverter<LocalDate> CONVERTER = new StringConverter<>() {
		@Override
		public String toString(LocalDate date) {
			return Formats.date(date);
		}

		@Override
		public LocalDate fromString(String text) {
			return Formats.parseDate(text);
		}
	};

	private DatePickers() {
	}

	public static DatePicker create() {
		return create(null);
	}

	public static DatePicker create(LocalDate value) {
		DatePicker picker = new DatePicker(value);
		picker.setConverter(CONVERTER);
		picker.setPromptText("dd/mm/yyyy");
		picker.setEditable(true);
		picker.setShowWeekNumbers(false);
		picker.setPrefWidth(150);
		picker.getEditor().focusedProperty().addListener((obs, old, focused) -> {
			if (!focused) {
				commit(picker);
			}
		});
		return picker;
	}

	/** Đọc chữ đang gõ trong ô (chưa Enter) thành ngày; trả về ngày hiện tại của ô. */
	public static LocalDate commit(DatePicker picker) {
		String text = picker.getEditor().getText();
		if (text == null || text.isBlank()) {
			picker.setValue(null);
		} else {
			LocalDate parsed = Formats.parseDate(text);
			if (parsed != null) {
				picker.setValue(parsed);
			} else {
				picker.getEditor().setText(Formats.date(picker.getValue()));
			}
		}
		return picker.getValue();
	}
}
