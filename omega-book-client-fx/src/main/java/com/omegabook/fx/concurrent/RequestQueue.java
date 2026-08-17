package com.omegabook.fx.concurrent;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.omegabook.client.api.ApiException;
import com.omegabook.fx.ui.Errors;
import com.omegabook.fx.ui.Ui;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;

/**
 * Hàng đợi yêu cầu chạy lần lượt từng cái một (cùng cách làm với {@code SerialRequestQueue} của client Swing).
 * <p>
 * Mỗi bước được "chuẩn bị" trên luồng JavaFX ngay khi tới lượt (đọc trạng thái mới nhất của màn hình), gọi server trên
 * luồng nền, rồi cập nhật kết quả trên luồng JavaFX trước khi bước sau bắt đầu. Nhờ vậy quét mã vạch liên tục hay bấm
 * phím tắt nhanh không làm các yêu cầu chồng lên nhau hay đọc phải trạng thái cũ. Chỉ dùng trên luồng JavaFX.
 */
public final class RequestQueue {

	private static final Logger LOGGER = Logger.getLogger(RequestQueue.class.getName());

	/** Một yêu cầu: {@code call} chạy nền, sau đó đúng một trong hai callback chạy trên luồng JavaFX. */
	public record Request<T>(Callable<T> call, Consumer<? super T> onSuccess, Consumer<? super Throwable> onError) {
	}

	private final Deque<Supplier<Request<?>>> pending = new ArrayDeque<>();
	private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper(false);
	private boolean running;

	/** Đang có yêu cầu chạy hoặc chờ (để hiện vòng xoay, khoá nút thanh toán...). */
	public ReadOnlyBooleanProperty busyProperty() {
		return busy.getReadOnlyProperty();
	}

	public boolean isBusy() {
		return busy.get();
	}

	/** Số bước đang chờ (chưa tới lượt). */
	public int pendingCount() {
		return pending.size();
	}

	/**
	 * Thêm một bước vào cuối hàng đợi. {@code prepare} chạy trên luồng JavaFX khi tới lượt và có thể trả về
	 * {@code null} để bỏ qua (ví dụ trạng thái đã thay đổi).
	 */
	public void submit(Supplier<Request<?>> prepare) {
		Ui.requireFxThread();
		pending.add(prepare);
		if (!running) {
			running = true;
			busy.set(true);
			next();
		}
	}

	/** Bỏ các bước chưa tới lượt (ví dụ khi đổi sang hoá đơn khác). Bước đang chạy vẫn chạy xong. */
	public void clearPending() {
		pending.clear();
	}

	private void next() {
		while (true) {
			Supplier<Request<?>> prepare = pending.poll();
			if (prepare == null) {
				running = false;
				busy.set(false);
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
		FxExecutor.io().execute(() -> {
			T result;
			try {
				result = request.call().call();
			} catch (Exception error) {
				Throwable cause = Errors.unwrap(error);
				if (!(cause instanceof ApiException)) {
					LOGGER.log(Level.SEVERE, "Lỗi khi chạy yêu cầu", cause);
				}
				Platform.runLater(() -> finish(() -> request.onError().accept(cause)));
				return;
			}
			Platform.runLater(() -> finish(() -> request.onSuccess().accept(result)));
		});
	}

	private void finish(Runnable callback) {
		try {
			callback.run();
		} catch (RuntimeException e) {
			LOGGER.log(Level.SEVERE, "Lỗi khi xử lí kết quả yêu cầu", e);
		} finally {
			Platform.runLater(this::next);
		}
	}
}
