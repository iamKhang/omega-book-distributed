package com.omegabook.client.swing;

import java.awt.Component;
import java.awt.Cursor;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/**
 * Cho một màn hình chạy từng việc nền một: trong lúc chờ server, các nút được khóa và con trỏ chuyển sang
 * đồng hồ cát, nên người dùng không bấm "Thêm" hai lần tạo ra hai bản ghi. Chỉ dùng trên EDT.
 */
public final class BusyGuard {

	private final Component owner;
	private final List<Component> controls;
	private final Map<Component, Boolean> enabledBefore = new IdentityHashMap<>();
	private boolean busy;

	/** @param controls các nút/ô bị khóa khi đang bận; trạng thái bật/tắt cũ được khôi phục khi xong */
	public BusyGuard(Component owner, Component... controls) {
		this.owner = owner;
		this.controls = List.of(controls);
	}

	public boolean isBusy() {
		return busy;
	}

	/**
	 * Chạy {@code work} trên luồng nền nếu không có việc nào khác đang chạy. Callback chạy trên EDT sau khi
	 * đã mở khóa, nên có thể bắt đầu việc tiếp theo ngay trong callback.
	 *
	 * @return {@code false} nếu đang bận (yêu cầu bị bỏ qua)
	 */
	public <T> boolean run(Callable<T> work, Consumer<? super T> onSuccess, Consumer<? super Throwable> onError) {
		if (busy) {
			return false;
		}
		setBusy(true);
		Background.run(work, result -> {
			setBusy(false);
			onSuccess.accept(result);
		}, error -> {
			setBusy(false);
			onError.accept(error);
		});
		return true;
	}

	/** Như {@link #run(Callable, Consumer, Consumer)}, lỗi được báo bằng {@link Toasts#error}. */
	public <T> boolean run(Callable<T> work, Consumer<? super T> onSuccess, String errorPrefix) {
		return run(work, onSuccess, error -> Toasts.error(errorPrefix, error));
	}

	private void setBusy(boolean value) {
		busy = value;
		owner.setCursor(Cursor.getPredefinedCursor(value ? Cursor.WAIT_CURSOR : Cursor.DEFAULT_CURSOR));
		for (Component control : controls) {
			if (value) {
				enabledBefore.put(control, control.isEnabled());
				control.setEnabled(false);
			} else {
				control.setEnabled(enabledBefore.getOrDefault(control, true));
			}
		}
		if (!value) {
			enabledBefore.clear();
		}
	}
}
