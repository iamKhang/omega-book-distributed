package com.omegabook.fx.concurrent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.omegabook.fx.testing.Fx;

import javafx.application.Platform;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.control.Button;

/** Việc nền: kết quả về luồng JavaFX, khoá nút lồng nhau, lỗi đi đúng chỗ; hàng đợi chạy lần lượt. */
class TasksTest {

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@Test
	void successRunsOnFxThreadAndUnlocksNodes() throws Exception {
		Button button = new Button("Lưu");
		SimpleBooleanProperty busy = new SimpleBooleanProperty();
		CountDownLatch release = new CountDownLatch(1);
		AtomicReference<String> result = new AtomicReference<>();
		AtomicReference<Boolean> onFx = new AtomicReference<>();
		Fx.run(() -> Tasks.call(() -> {
			release.await(5, TimeUnit.SECONDS);
			return "ok";
		}).disable(button).busy(busy).onSuccess(value -> {
			onFx.set(Platform.isFxApplicationThread());
			result.set(value);
		}).start());
		assertTrue(Fx.call(button::isDisabled));
		assertTrue(Fx.call(busy::get));
		release.countDown();
		Fx.waitUntil("xong việc", () -> result.get() != null);
		assertEquals("ok", result.get());
		assertTrue(onFx.get());
		assertFalse(Fx.call(button::isDisabled));
		assertFalse(Fx.call(busy::get));
	}

	@Test
	void overlappingTasksKeepNodeLockedUntilLastFinishesAndRestoreDisabledState() throws Exception {
		Button button = new Button("Lưu");
		Button alreadyDisabled = new Button("Khoá sẵn");
		alreadyDisabled.setDisable(true);
		CountDownLatch first = new CountDownLatch(1);
		CountDownLatch second = new CountDownLatch(1);
		List<String> done = new CopyOnWriteArrayList<>();
		Fx.run(() -> {
			Tasks.run(() -> first.await(5, TimeUnit.SECONDS)).disable(button, alreadyDisabled)
					.onSuccess(v -> done.add("1")).start();
			Tasks.run(() -> second.await(5, TimeUnit.SECONDS)).disable(button).onSuccess(v -> done.add("2")).start();
		});
		first.countDown();
		Fx.waitUntil("việc 1", () -> done.contains("1"));
		assertTrue(Fx.call(button::isDisabled), "việc 2 còn chạy");
		assertTrue(Fx.call(() -> Tasks.isLocked(button)));
		second.countDown();
		Fx.waitUntil("việc 2", () -> done.contains("2"));
		assertFalse(Fx.call(button::isDisabled));
		assertTrue(Fx.call(alreadyDisabled::isDisabled), "nút đã khoá từ trước vẫn khoá");
	}

	@Test
	void errorGoesToHandlerAndFinallyRuns() {
		AtomicReference<Throwable> error = new AtomicReference<>();
		List<String> order = new CopyOnWriteArrayList<>();
		Button button = new Button();
		Fx.run(() -> Tasks.call(() -> {
			throw new IllegalStateException("hỏng");
		}).disable(button).onSuccess(v -> order.add("success")).onError(e -> {
			order.add("error");
			error.set(e);
		}).onFinally(() -> order.add("finally")).start());
		Fx.waitUntil("báo lỗi", () -> order.contains("finally"));
		assertEquals(List.of("error", "finally"), order);
		assertEquals("hỏng", error.get().getMessage());
		assertFalse(Fx.call(button::isDisabled));
	}

	@Test
	void requestQueueRunsOneAtATimeInOrder() {
		RequestQueue queue = new RequestQueue();
		List<String> log = new CopyOnWriteArrayList<>();
		Fx.run(() -> {
			for (int i = 1; i <= 4; i++) {
				String name = "b" + i;
				queue.submit(() -> {
					log.add("prepare " + name);
					if (name.equals("b3")) {
						return null; // bỏ qua bước này
					}
					return new RequestQueue.Request<String>(() -> {
						Thread.sleep(30);
						if (name.equals("b2")) {
							throw new IllegalArgumentException(name);
						}
						return name;
					}, value -> log.add("done " + value), e -> log.add("error " + e.getMessage()));
				});
			}
		});
		assertTrue(Fx.call(queue::isBusy));
		Fx.waitUntil("hết hàng đợi", () -> !queue.isBusy());
		assertEquals(List.of("prepare b1", "done b1", "prepare b2", "error b2", "prepare b3", "prepare b4", "done b4"),
				log);
	}
}
