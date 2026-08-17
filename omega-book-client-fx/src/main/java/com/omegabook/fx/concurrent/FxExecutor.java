package com.omegabook.fx.concurrent;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/** Luồng nền cho việc chặn (gọi server, đọc ghi file). Luồng daemon: không giữ ứng dụng khi đóng cửa sổ. */
public final class FxExecutor {

	private static final AtomicInteger COUNT = new AtomicInteger();
	private static final ThreadFactory FACTORY = runnable -> {
		Thread thread = new Thread(runnable, "omega-io-" + COUNT.incrementAndGet());
		thread.setDaemon(true);
		return thread;
	};
	private static final ExecutorService IO = Executors.newCachedThreadPool(FACTORY);

	private FxExecutor() {
	}

	public static ExecutorService io() {
		return IO;
	}
}
