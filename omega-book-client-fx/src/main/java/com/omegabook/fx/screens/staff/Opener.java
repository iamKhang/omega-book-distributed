package com.omegabook.fx.screens.staff;

import java.util.concurrent.Callable;
import java.util.function.Consumer;

import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.ui.Toasts;

import javafx.application.Platform;
import javafx.scene.Node;

/**
 * Tải dữ liệu mới nhất trên luồng nền rồi mở một hộp thoại (lập, sửa, nhận chứng từ). Bấm nhiều lần trong lúc đang tải
 * hoặc hộp thoại đang mở chỉ mở một lần. Hộp thoại mở sau khi luồng JavaFX xong việc đang làm (không mở hộp thoại chặn
 * ngay trong callback của tác vụ nền).
 */
public final class Opener {

	private boolean running;

	/**
	 * @param load        chạy trên luồng nền (gọi server)
	 * @param open        chạy trên luồng JavaFX với kết quả, thường mở hộp thoại chặn tới khi đóng
	 * @param errorPrefix đứng trước lỗi tải, ví dụ "Không tải được đơn đặt hàng: "
	 */
	public <T> void run(Node owner, Callable<T> load, Consumer<T> open, String errorPrefix) {
		run(owner, load, open, error -> Toasts.error(errorPrefix, error));
	}

	/** Như trên, lỗi tải do {@code onError} xử lí (ví dụ giải thích chốt chặn phân quyền). */
	public <T> void run(Node owner, Callable<T> load, Consumer<T> open, Consumer<Throwable> onError) {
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
			onError.accept(error);
		}).start();
	}

	/** Mở ngay (không cần tải), vẫn chống mở hai lần. */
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
