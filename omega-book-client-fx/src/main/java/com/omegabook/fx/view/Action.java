package com.omegabook.fx.view;

import java.util.function.Consumer;
import java.util.function.Predicate;

import org.kordamp.ikonli.Ikon;

import com.omegabook.client.session.ClientContext;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.ui.Ui;

import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;

/**
 * Một nút thao tác của danh sách. Hai loại:
 * <ul>
 * <li>{@link #global}: trên thanh công cụ, không cần chọn dòng (ví dụ "Thêm sản phẩm", "Xuất Excel");</li>
 * <li>{@link #onItem}: trong phần chi tiết, làm trên dòng đang xem (ví dụ "Duyệt", "Huỷ").</li>
 * </ul>
 * {@link #requires} ẩn nút với người không có quyền ở đâu cả; {@link #enabledWhen} bật/tắt theo dòng đang xem (ví dụ
 * có quyền tại cửa hàng của chứng từ, trạng thái cho phép). Server luôn kiểm tra lại.
 */
public final class Action<T> {

	private final String text;
	private final Ikon icon;
	private final Consumer<T> handler;
	private final boolean needsItem;
	private Permission[] anyOf = new Permission[0];
	private Predicate<T> enabled = item -> true;
	private Predicate<T> visible = item -> true;
	private String disabledHint;
	private boolean primary;
	private boolean danger;

	private Action(String text, Ikon icon, Consumer<T> handler, boolean needsItem) {
		this.text = text;
		this.icon = icon;
		this.handler = handler;
		this.needsItem = needsItem;
	}

	public static <T> Action<T> global(String text, Ikon icon, Runnable handler) {
		return new Action<>(text, icon, item -> handler.run(), false);
	}

	public static <T> Action<T> onItem(String text, Ikon icon, Consumer<T> handler) {
		return new Action<>(text, icon, handler, true);
	}

	/** Cần một trong các quyền ở ít nhất một nơi; không có thì nút bị ẩn. */
	public Action<T> requires(Permission... permissions) {
		anyOf = permissions;
		return this;
	}

	/** Bật khi dòng đang xem thoả điều kiện; {@code hint} giải thích khi tắt (chú thích của nút). */
	public Action<T> enabledWhen(Predicate<T> condition, String hint) {
		enabled = condition;
		disabledHint = hint;
		return this;
	}

	public Action<T> enabledWhen(Predicate<T> condition) {
		return enabledWhen(condition, null);
	}

	/** Chỉ hiện khi dòng đang xem thoả điều kiện (ví dụ "Nhận hàng" chỉ với đơn đã đặt). */
	public Action<T> visibleWhen(Predicate<T> condition) {
		visible = condition;
		return this;
	}

	public Action<T> primary() {
		primary = true;
		return this;
	}

	public Action<T> danger() {
		danger = true;
		return this;
	}

	public String text() {
		return text;
	}

	public boolean needsItem() {
		return needsItem;
	}

	/** Người đang đăng nhập có quyền thấy nút. */
	public boolean permitted() {
		return anyOf.length == 0 || ClientContext.canAnywhere(anyOf);
	}

	Button createButton() {
		Button button = primary ? Ui.primary(text, icon) : danger ? Ui.danger(text, icon) : Ui.button(text, icon);
		button.setId("action-" + Ui.slug(text));
		return button;
	}

	/** Cập nhật nút theo dòng đang xem ({@code null}: chưa chọn) và việc nền đang chạy. */
	void update(Button button, T item, boolean busy) {
		boolean show = permitted() && (!needsItem || item == null || visible.test(item));
		Ui.show(show, button);
		boolean on = !busy && (!needsItem || item != null && enabled.test(item));
		button.setDisable(!on);
		button.setTooltip(!on && item != null && disabledHint != null ? new Tooltip(disabledHint) : null);
	}

	void run(T item) {
		handler.accept(item);
	}
}
