package com.omegabook.fx.testing;

import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import org.testfx.api.FxToolkit;
import org.testfx.util.WaitForAsyncUtils;

/** Tiện ích test JavaFX không màn hình (Monocle): khởi động toolkit, chạy trên luồng JavaFX, chờ điều kiện. */
public final class Fx {

	private Fx() {
	}

	public static void start() {
		try {
			FxToolkit.registerPrimaryStage();
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	public static <T> T call(Callable<T> work) {
		try {
			return WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, WaitForAsyncUtils.asyncFx(work));
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	public static void run(Runnable work) {
		call(() -> {
			work.run();
			return null;
		});
	}

	/**
	 * Chờ tối đa 10 giây tới khi điều kiện (đọc trên luồng JavaFX) đúng. Điều kiện ném lỗi (nút chưa dựng,
	 * yêu cầu chưa tới…) được coi là chưa đúng; hết giờ thì lỗi cuối cùng đi kèm thông báo.
	 */
	public static void waitUntil(String what, BooleanSupplier condition) {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
		RuntimeException lastError = null;
		while (System.nanoTime() < deadline) {
			try {
				if (call(condition::getAsBoolean)) {
					return;
				}
				lastError = null;
			} catch (RuntimeException e) {
				lastError = e;
			}
			sleep(40);
		}
		AssertionError timeout = new AssertionError("Hết giờ chờ: " + what);
		if (lastError != null) {
			timeout.initCause(lastError);
		}
		throw timeout;
	}

	public static void sleep(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
