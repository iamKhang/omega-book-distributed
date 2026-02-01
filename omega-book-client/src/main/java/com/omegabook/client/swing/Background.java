package com.omegabook.client.swing;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.swing.SwingWorker;

/**
 * Chạy việc chặn (gọi server, ghi file...) trên luồng nền rồi trả kết quả về
 * luồng giao diện, để giao diện không bị treo.
 */
public final class Background {

	private static final Logger LOGGER = Logger.getLogger(Background.class.getName());

	private Background() {
	}

	/**
	 * @param work      chạy trên luồng nền
	 * @param onSuccess chạy trên EDT với kết quả
	 * @param onError   chạy trên EDT với lỗi gốc (đã bỏ lớp ExecutionException)
	 */
	public static <T> void run(Callable<T> work, Consumer<? super T> onSuccess, Consumer<? super Throwable> onError) {
		new SwingWorker<T, Void>() {
			@Override
			protected T doInBackground() throws Exception {
				return work.call();
			}

			@Override
			protected void done() {
				T result;
				try {
					result = get();
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					onError.accept(e);
					return;
				} catch (ExecutionException e) {
					Throwable cause = e.getCause() != null ? e.getCause() : e;
					if (!(cause instanceof com.omegabook.client.api.ApiException)) {
						LOGGER.log(Level.SEVERE, "Lỗi khi chạy tác vụ nền", cause);
					}
					onError.accept(cause);
					return;
				}
				onSuccess.accept(result);
			}
		}.execute();
	}
}
