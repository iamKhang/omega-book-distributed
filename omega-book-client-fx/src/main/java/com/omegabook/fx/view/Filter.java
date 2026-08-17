package com.omegabook.fx.view;

import javafx.scene.Node;

/** Một bộ lọc trên thanh công cụ của danh sách (chip chọn giá trị, khoảng ngày). */
public interface Filter {

	/** Node đặt lên thanh công cụ. */
	Node node();

	/** Giá trị hiện tại (đọc trên luồng JavaFX lúc bắt đầu tìm). */
	Object value();

	/** Đang lọc (khác mặc định). */
	boolean active();

	/** Về mặc định (không báo thay đổi). */
	void reset();

	/** Gọi khi người dùng đổi giá trị. */
	void setOnChange(Runnable action);
}
