package com.omegabook.launcher;

import java.net.URI;

/** Những gì trình cập nhật hiện cho người dùng: màn hình chờ, câu báo, hỏi địa chỉ máy chủ. */
public interface LauncherUi {

	/** Lựa chọn khi chưa mở được ứng dụng. */
	enum Choice {
		RETRY, CHANGE_SERVER, QUIT
	}

	/** Hiện hoặc cập nhật màn hình chờ ({@code fraction} < 0: không rõ tiến độ). */
	void status(String text, double fraction);

	/** Đóng màn hình chờ (ngay trước khi mở ứng dụng). */
	void hide();

	/** Báo lỗi chặn (không có bản nào chạy được); hỏi thử lại, đổi máy chủ hay thoát. */
	Choice failure(String title, String message);

	/** Hỏi địa chỉ máy chủ ({@code current} có thể {@code null}); {@code null} nếu người dùng huỷ. */
	URI askServer(URI current, String problem);
}
