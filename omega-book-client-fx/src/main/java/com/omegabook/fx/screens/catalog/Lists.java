package com.omegabook.fx.screens.catalog;

import com.omegabook.fx.view.ListDetailView;

import javafx.event.ActionEvent;

/** Thao tác chung trên danh sách của các màn hình Danh mục. */
public final class Lists {

	private Lists() {
	}

	/**
	 * Tìm ngay theo {@code text} (ví dụ mã của bản ghi vừa thêm, để danh sách chỉ còn bản ghi đó như bản Swing),
	 * không chờ gõ xong.
	 */
	public static void searchNow(ListDetailView<?, ?> view, String text) {
		view.searchField().setText(text == null ? "" : text);
		view.searchField().fireEvent(new ActionEvent());
	}
}
