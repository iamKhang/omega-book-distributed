package com.omegabook.fx.screens.promotions;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.omegabook.client.api.ApiException;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.fx.ui.Errors;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Form;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.Label;

/**
 * Nơi hiện lỗi của từng trường trên biểu mẫu, theo tên trường trong yêu cầu gửi server ({@code name},
 * {@code endedDate}, {@code storeIds}...). Dùng chung cho lỗi kiểm tra trên máy và lỗi {@code VALIDATION_FAILED} của
 * server, để cả hai hiện đúng dưới ô. Lỗi không gắn với ô nào vẫn hiện ở đầu hộp thoại.
 */
public final class FieldTargets {

	private final Map<String, Consumer<String>> targets = new LinkedHashMap<>();
	private final Map<String, Node> focus = new LinkedHashMap<>();
	private final List<Runnable> clears = new ArrayList<>();
	private final List<Form> forms = new ArrayList<>();

	/** Lỗi của {@code key} hiện dưới ô {@code control} của {@code form}. */
	public FieldTargets field(String key, Form form, Control control) {
		targets.put(key, message -> form.mark(control, message));
		focus.put(key, control);
		if (!forms.contains(form)) {
			forms.add(form);
		}
		return this;
	}

	/** Lỗi của {@code key} hiện ở một nhãn riêng (nhóm ô chọn cửa hàng, bảng sản phẩm). */
	public FieldTargets label(String key, Label label) {
		label.getStyleClass().add("ob-field-error");
		label.setWrapText(true);
		Ui.show(false, label);
		targets.put(key, message -> {
			label.setText(message);
			Ui.show(true, label);
		});
		clears.add(() -> Ui.show(false, label));
		return this;
	}

	public void clear() {
		forms.forEach(Form::clearErrors);
		clears.forEach(Runnable::run);
	}

	/** Hiện các lỗi đã biết chỗ; trả về các lỗi không có chỗ (để hiện ở đầu hộp thoại). */
	public Map<String, String> show(Map<String, String> errors) {
		Map<String, String> unplaced = new LinkedHashMap<>();
		Node first = null;
		for (Map.Entry<String, String> error : errors.entrySet()) {
			Consumer<String> target = targets.get(error.getKey());
			if (target == null) {
				unplaced.put(error.getKey(), error.getValue());
			} else {
				target.accept(error.getValue());
				if (first == null) {
					first = focus.get(error.getKey());
				}
			}
		}
		if (first != null) {
			first.requestFocus();
		}
		return unplaced;
	}

	public boolean has(String key) {
		return targets.containsKey(key);
	}

	/** Lỗi theo trường của một lỗi server ({@code VALIDATION_FAILED}), rỗng nếu không có. Không phụ thuộc luồng. */
	public static Map<String, String> serverErrors(Throwable error) {
		if (Errors.unwrap(error) instanceof ApiException api && api.is(ApiErrorCode.VALIDATION_FAILED)
				&& api.error() != null && api.error().errors() != null) {
			return new LinkedHashMap<>(api.error().errors());
		}
		return Map.of();
	}

	/**
	 * Gọi trong việc nền gửi lên server: lỗi gắn với ô thì đánh dấu ô (chuyển sang luồng JavaFX) rồi ném tiếp để hộp
	 * thoại vẫn mở và báo lỗi ở đầu.
	 */
	public RuntimeException mark(RuntimeException error) {
		Map<String, String> errors = serverErrors(error);
		if (!errors.isEmpty()) {
			Platform.runLater(() -> show(errors));
		}
		return error;
	}
}
