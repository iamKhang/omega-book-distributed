package com.omegabook.fx.screens.promotions;

import java.util.concurrent.Callable;
import java.util.function.Consumer;

import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.ui.Toasts;

import javafx.application.Platform;
import javafx.scene.Node;

/**
 * Tải dữ liệu mới nhất trên luồng nền rồi mở một hộp thoại (sửa chương trình, sửa đợt). Bấm nhiều lần trong lúc đang
 * tải hoặc hộp thoại đang mở chỉ mở một lần. Hộp thoại mở sau khi luồng JavaFX xong việc đang làm (không mở hộp thoại
 * chặn ngay trong callback của tác vụ nền). Chép từ nhóm Kho.
 */
public final class Opener {

	private boolean running;

	/**
	 * @param load chạy trên luồng nền (gọi server)
	 * @param open chạy trên luồng JavaFX với kết quả, thường mở hộp thoại chặn tới khi đóng
	 */
	public <T> void run(Node owner, Callable<T> load, Consumer<T> open, String errorPrefix) {
		if (running) {
			return;
		}
		running = true;
		Tasks.call(load).waitCursor(owner).onSuccess(value -> Platform.runLater(() -> {
			try {
				open.accept(value);
			} finally {
				running = false;
			}
		})).onError(error -> {
			running = false;
			Toasts.error(errorPrefix, error);
		}).start();
	}

	/** Mở ngay (không cần tải), vẫn chống mở hai lần (hộp thoại chặn đang mở). */
	public void run(Runnable open) {
		if (running) {
			return;
		}
		running = true;
		try {
			open.run();
		} finally {
			running = false;
		}
	}

	public boolean running() {
		return running;
	}
}
