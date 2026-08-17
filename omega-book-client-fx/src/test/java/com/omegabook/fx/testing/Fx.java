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

	/** Chờ tối đa 10 giây tới khi điều kiện (đọc trên luồng JavaFX) đúng. */
	public static void waitUntil(String what, BooleanSupplier condition) {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
		while (System.nanoTime() < deadline) {
			if (call(condition::getAsBoolean)) {
				return;
			}
			sleep(40);
		}
		throw new AssertionError("Hết giờ chờ: " + what);
	}

	public static void sleep(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
