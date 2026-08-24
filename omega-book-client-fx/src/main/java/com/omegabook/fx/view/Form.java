package com.omegabook.fx.view;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.omegabook.fx.ui.MoneyField;
import com.omegabook.fx.ui.Ui;

import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Biểu mẫu: mỗi ô có nhãn phía trên, gợi ý hoặc lỗi phía dưới (lỗi hiện ngay dưới ô sai, không bằng hộp thoại).
 * {@link #validate()} kiểm tra mọi ô, đánh dấu ô sai và đưa con trỏ về ô sai đầu tiên.
 *
 * <pre>
 * Form form = new Form(2);
 * TextField name = form.add("Tên sản phẩm", new TextField()).required().control();
 * MoneyField price = form.add("Giá bán", new MoneyField()).required()
 *         .check(() -> price.getValue() > 0 ? null : "Giá phải lớn hơn 0").control();
 * if (!form.validate()) return null;
 * </pre>
 */
public final class Form extends GridPane {

	/** Một ô của biểu mẫu. */
	public final class Field<C extends Control> {
		private final String label;
		private final C control;
		private final Label message = Ui.label("", "ob-field-error");
		private final Label hint = Ui.label("", "ob-field-hint");
		private final List<Supplier<String>> checks = new ArrayList<>();

		private Field(String label, C control) {
			this.label = label;
			this.control = control;
			Ui.show(false, message, hint);
			message.setWrapText(true);
			hint.setWrapText(true);
		}

		public C control() {
			return control;
		}

		/** Bắt buộc nhập (ô chữ không trống, ô chọn đã chọn, ô tiền đọc được số). */
		public Field<C> required() {
			checks.add(() -> isEmpty(control) ? label + " không được để trống" : null);
			return this;
		}

		/** Thêm điều kiện: trả về lời nhắn lỗi, hoặc {@code null} nếu hợp lệ. Chạy theo thứ tự thêm, dừng ở lỗi đầu. */
		public Field<C> check(Supplier<String> rule) {
			checks.add(rule);
			return this;
		}

		/** Gợi ý dưới ô (ẩn khi đang có lỗi). */
		public Field<C> hint(String text) {
			hint.setText(text);
			Ui.show(text != null && !text.isEmpty(), hint);
			return this;
		}

		boolean validate() {
			for (Supplier<String> check : checks) {
				String error = check.get();
				if (error != null) {
					showError(error);
					return false;
				}
			}
			clearError();
			return true;
		}

		void showError(String error) {
			message.setText(error);
			Ui.show(true, message);
			Ui.show(false, hint);
			if (!control.getStyleClass().contains("ob-invalid")) {
				control.getStyleClass().add("ob-invalid");
			}
		}

		void clearError() {
			Ui.show(false, message);
			Ui.show(!hint.getText().isEmpty(), hint);
			control.getStyleClass().remove("ob-invalid");
		}

		/** Lời nhắn lỗi đang hiện, rỗng nếu hợp lệ. */
		public String error() {
			return message.isVisible() ? message.getText() : "";
		}
	}

	private final int columns;
	private final List<Field<?>> fields = new ArrayList<>();
	private int cell;

	public Form() {
		this(1);
	}

	/** Biểu mẫu nhiều cột (ô xếp trái sang phải, trên xuống dưới). */
	public Form(int columns) {
		this.columns = Math.max(1, columns);
		getStyleClass().add("ob-form");
		for (int i = 0; i < this.columns; i++) {
			ColumnConstraints constraints = new ColumnConstraints();
			constraints.setPercentWidth(100.0 / this.columns);
			constraints.setHgrow(Priority.ALWAYS);
			getColumnConstraints().add(constraints);
		}
	}

	public <C extends Control> Field<C> add(String label, C control) {
		return add(label, control, 1);
	}

	/** Thêm ô chiếm {@code span} cột. */
	public <C extends Control> Field<C> add(String label, C control, int span) {
		Field<C> field = new Field<>(label, control);
		control.setMaxWidth(Double.MAX_VALUE);
		control.setAccessibleText(label);
		Label caption = Ui.label(label, "ob-field-label");
		caption.setLabelFor(control);
		VBox box = new VBox(2, caption, control, field.hint, field.message);
		int width = Math.min(span, columns);
		if (cell % columns + width > columns) {
			cell += columns - cell % columns;
		}
		add(box, cell % columns, cell / columns, width, 1);
		cell += width;
		fields.add(field);
		control.focusedProperty().addListener((obs, old, focused) -> {
			if (!focused && !field.error().isEmpty()) {
				field.validate();
			}
		});
		return field;
	}

	/** Kiểm tra mọi ô; {@code false} nếu có ô sai (đã đánh dấu và đưa con trỏ tới ô sai đầu tiên). */
	public boolean validate() {
		Field<?> firstInvalid = null;
		for (Field<?> field : fields) {
			if (!field.validate() && firstInvalid == null) {
				firstInvalid = field;
			}
		}
		if (firstInvalid != null) {
			firstInvalid.control().requestFocus();
			return false;
		}
		return true;
	}

	/** Báo lỗi cho một ô (ví dụ server báo trùng mã); trả về {@code null} để dùng gọn trong hàm submit. */
	public <V> V invalid(Control control, String message) {
		for (Field<?> field : fields) {
			if (field.control() == control) {
				field.showError(message);
				control.requestFocus();
			}
		}
		return null;
	}

	/**
	 * Báo lỗi cho một ô mà không chuyển con trỏ tới ô đó, để báo nhiều ô cùng lúc (mỗi lần {@link #invalid} chuyển con
	 * trỏ, ô vừa mất con trỏ tự kiểm tra lại và xoá lời nhắn vừa đặt).
	 */
	public void mark(Control control, String message) {
		for (Field<?> field : fields) {
			if (field.control() == control) {
				field.showError(message);
			}
		}
	}

	public void clearErrors() {
		fields.forEach(Field::clearError);
	}

	public List<Field<?>> fields() {
		return List.copyOf(fields);
	}

	static boolean isEmpty(Control control) {
		if (control instanceof MoneyField money) {
			return money.getValue() == null;
		}
		if (control instanceof TextInputControl text) {
			return text.getText() == null || text.getText().isBlank();
		}
		if (control instanceof ComboBoxBase<?> combo) {
			Object value = combo.getValue();
			return value == null || value instanceof Choice<?> choice && choice.value() == null;
		}
		return false;
	}
}
