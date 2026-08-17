package com.omegabook.fx.concurrent;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.omegabook.client.api.ApiException;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Errors;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Ui;

import javafx.beans.property.BooleanProperty;
import javafx.concurrent.Task;
import javafx.concurrent.Worker;
import javafx.scene.Cursor;
import javafx.scene.Node;

/**
 * Chạy việc chặn (gọi server, ghi file) trên luồng nền bằng {@link javafx.concurrent.Task}, rồi trả kết quả về luồng
 * JavaFX. Trong lúc chạy: các control được khoá (không bấm "Lưu" hai lần), thuộc tính bận được bật, con trỏ chờ.
 * Lỗi mặc định hiện bằng toast (thông báo tiếng Việt của server).
 *
 * <pre>
 * Tasks.call(() -> api.product(id))
 *         .disable(btnSave, txtId)
 *         .onSuccess(this::show)
 *         .errorPrefix("Không tải được sản phẩm: ")
 *         .start();
 * </pre>
 *
 * Gọi {@link Builder#start()} trên luồng JavaFX. Callback chạy trên luồng JavaFX sau khi đã mở khoá, nên có thể bắt
 * đầu việc tiếp theo ngay trong callback.
 */
public final class Tasks {

	private static final Logger LOGGER = Logger.getLogger(Tasks.class.getName());
	private static final String BUSY_COUNT = "ob.busy.count";
	private static final String WAS_DISABLED = "ob.busy.wasDisabled";

	/** Việc nền không trả về giá trị. */
	@FunctionalInterface
	public interface Work {
		void run() throws Exception;
	}

	private Tasks() {
	}

	public static <T> Builder<T> call(Callable<T> work) {
		return new Builder<>(work);
	}

	public static Builder<Void> run(Work work) {
		return new Builder<>(() -> {
			work.run();
			return null;
		});
	}

	public static final class Builder<T> {
		private final Callable<T> work;
		private final List<Node> disabled = new ArrayList<>();
		private final List<BooleanProperty> busy = new ArrayList<>();
		private Node cursorOwner;
		private Consumer<? super T> onSuccess = value -> {
		};
		private Consumer<? super Throwable> onError;
		private String errorPrefix = "";
		private Node dialogOwner;
		private String dialogTitle;
		private Runnable onFinally = () -> {
		};

		private Builder(Callable<T> work) {
			this.work = work;
		}

		/** Khoá các node trong lúc chạy; trạng thái cũ được trả lại khi xong (kể cả khi nhiều việc chồng nhau). */
		public Builder<T> disable(Node... nodes) {
			disabled.addAll(List.of(nodes));
			return this;
		}

		/** Bật thuộc tính trong lúc chạy (hiện vòng xoay, khung xương...). */
		public Builder<T> busy(BooleanProperty property) {
			busy.add(property);
			return this;
		}

		/** Con trỏ chờ trên {@code node} (thường là gốc màn hình) trong lúc chạy. */
		public Builder<T> waitCursor(Node node) {
			cursorOwner = node;
			return this;
		}

		public Builder<T> onSuccess(Consumer<? super T> action) {
			onSuccess = action;
			return this;
		}

		/** Tự xử lí lỗi (thay cho toast mặc định). */
		public Builder<T> onError(Consumer<? super Throwable> action) {
			onError = action;
			return this;
		}

		/** Lỗi hiện bằng toast, thêm chữ đứng trước, ví dụ "Không thể lưu: ". */
		public Builder<T> errorPrefix(String prefix) {
			errorPrefix = prefix == null ? "" : prefix;
			return this;
		}

		/** Lỗi hiện bằng hộp thoại (việc quan trọng, người dùng cần đọc kỹ) thay cho toast. */
		public Builder<T> errorDialog(Node owner, String title) {
			dialogOwner = owner;
			dialogTitle = title;
			return this;
		}

		/** Chạy cuối cùng (sau onSuccess/onError), trên luồng JavaFX. */
		public Builder<T> onFinally(Runnable action) {
			onFinally = action;
			return this;
		}

		public Task<T> start() {
			Ui.requireFxThread();
			Task<T> task = new Task<>() {
				@Override
				protected T call() throws Exception {
					return work.call();
				}
			};
			setBusy(true);
			task.stateProperty().addListener((obs, old, state) -> {
				if (state == Worker.State.SUCCEEDED) {
					finish(() -> onSuccess.accept(task.getValue()));
				} else if (state == Worker.State.FAILED) {
					Throwable error = Errors.unwrap(task.getException());
					if (!(error instanceof ApiException)) {
						LOGGER.log(Level.SEVERE, "Lỗi khi chạy tác vụ nền", error);
					}
					finish(() -> handleError(error));
				} else if (state == Worker.State.CANCELLED) {
					finish(() -> {
					});
				}
			});
			FxExecutor.io().execute(task);
			return task;
		}

		private void handleError(Throwable error) {
			if (onError != null) {
				onError.accept(error);
			} else if (dialogTitle != null) {
				Dialogs.error(dialogOwner, dialogTitle, error);
			} else {
				Toasts.error(errorPrefix, error);
			}
		}

		private void finish(Runnable callback) {
			setBusy(false);
			try {
				callback.run();
			} catch (RuntimeException e) {
				LOGGER.log(Level.SEVERE, "Lỗi khi xử lí kết quả tác vụ nền", e);
			} finally {
				onFinally.run();
			}
		}

		private void setBusy(boolean value) {
			for (Node node : disabled) {
				lock(node, value);
			}
			for (BooleanProperty property : busy) {
				if (!property.isBound()) {
					property.set(value);
				}
			}
			if (cursorOwner != null) {
				cursorOwner.setCursor(value ? Cursor.WAIT : null);
			}
		}
	}

	/** Khoá/mở khoá một node có đếm lồng nhau; node có {@code disable} bị bind thì không đụng tới. */
	static void lock(Node node, boolean locked) {
		if (node.disableProperty().isBound()) {
			return;
		}
		var properties = node.getProperties();
		int count = (int) properties.getOrDefault(BUSY_COUNT, 0);
		if (locked) {
			if (count == 0) {
				properties.put(WAS_DISABLED, node.isDisable());
				node.setDisable(true);
			}
			properties.put(BUSY_COUNT, count + 1);
		} else if (count > 0) {
			if (count == 1) {
				properties.remove(BUSY_COUNT);
				node.setDisable(Boolean.TRUE.equals(properties.remove(WAS_DISABLED)));
			} else {
				properties.put(BUSY_COUNT, count - 1);
			}
		}
	}

	/** Node đang bị khoá vì có việc nền (cho màn hình tự kiểm tra trước khi bật nút theo dữ liệu). */
	public static boolean isLocked(Node node) {
		return (int) node.getProperties().getOrDefault(BUSY_COUNT, 0) > 0;
	}
}
