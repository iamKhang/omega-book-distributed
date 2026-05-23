package com.omegabook.client.swing;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.swing.SwingUtilities;

/**
 * Hàng đợi yêu cầu chạy lần lượt từng cái một.
 * <p>
 * Mỗi bước được "chuẩn bị" trên EDT ngay khi tới lượt (đọc trạng thái mới nhất của
 * màn hình), gọi server trên luồng nền, rồi cập nhật kết quả trên EDT trước khi bước
 * sau bắt đầu. Nhờ vậy quét mã vạch liên tục hay bấm phím tắt nhanh không làm các yêu
 * cầu chồng lên nhau hay đọc phải trạng thái cũ. Chỉ dùng trên EDT.
 */
public final class SerialRequestQueue {

	private static final Logger LOGGER = Logger.getLogger(SerialRequestQueue.class.getName());

	/** Một yêu cầu: {@code call} chạy nền, sau đó đúng một trong hai callback chạy trên EDT. */
	public record Request<T>(Callable<T> call, Consumer<? super T> onSuccess, Consumer<? super Throwable> onError) {
	}

	private final Deque<Supplier<Request<?>>> pending = new ArrayDeque<>();
	private final Consumer<Boolean> busyListener;
	private boolean running;

	public SerialRequestQueue(Consumer<Boolean> busyListener) {
		this.busyListener = busyListener;
	}

	/**
	 * Thêm một bước vào cuối hàng đợi. {@code prepare} chạy trên EDT khi tới lượt và
	 * có thể trả về {@code null} để bỏ qua (ví dụ trạng thái đã thay đổi).
	 */
	public void submit(Supplier<Request<?>> prepare) {
		pending.add(prepare);
		if (!running) {
			running = true;
			busyListener.accept(true);
			next();
		}
	}

	private void next() {
		while (true) {
			Supplier<Request<?>> prepare = pending.poll();
			if (prepare == null) {
				running = false;
				busyListener.accept(false);
				return;
			}
			Request<?> request;
			try {
				request = prepare.get();
			} catch (RuntimeException e) {
				LOGGER.log(Level.SEVERE, "Lỗi khi chuẩn bị yêu cầu", e);
				continue;
			}
			if (request != null) {
				start(request);
				return;
			}
		}
	}

	private <T> void start(Request<T> request) {
		Background.run(request.call(), result -> finish(() -> request.onSuccess().accept(result)),
				error -> finish(() -> request.onError().accept(error)));
	}

	private void finish(Runnable callback) {
		try {
			callback.run();
		} catch (RuntimeException e) {
			LOGGER.log(Level.SEVERE, "Lỗi khi xử lí kết quả yêu cầu", e);
		} finally {
			SwingUtilities.invokeLater(this::next);
		}
	}
}
