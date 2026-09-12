package com.omegabook.fx.screens.reports;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import com.omegabook.fx.screens.promotions.PromoStub;
import com.omegabook.fx.testing.Fx;

import javafx.scene.Node;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Thao tác chung của test thống kê. Máy chủ giả và thao tác nút dùng lại {@link PromoStub}, {@code PromoUi} của test
 * Khuyến mãi (không sửa); ở đây là phần riêng: chờ tải xong, bấm vào cột biểu đồ, tìm cửa sổ chứng từ, đọc tên trang
 * tính của file Excel.
 */
final class ReportTesting {

	private ReportTesting() {
	}

	/** Chờ lần tải gần nhất xong và đã hiển thị số liệu. */
	static <V extends ReportPage<?>> V waitLoaded(V view) {
		Fx.waitUntil("tải số liệu", () -> !view.isLoading() && view.data() != null);
		return view;
	}

	/** Chờ lần tải gần nhất xong (kể cả lỗi). */
	static void waitIdle(ReportPage<?> view) {
		Fx.waitUntil("tải xong", () -> !view.isLoading());
	}

	static LocalDate param(PromoStub.Request request, String name) {
		String value = request == null ? null : request.param(name);
		return value == null ? null : LocalDate.parse(value);
	}

	/** Yêu cầu gần nhất tới {@code path}. */
	static PromoStub.Request last(PromoStub stub, String path) {
		List<PromoStub.Request> requests = stub.requests("GET", path);
		return requests.isEmpty() ? null : requests.get(requests.size() - 1);
	}

	/** Bấm chuột trái vào một node (cột biểu đồ). */
	static void click(Node node) {
		Fx.run(() -> node.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
				false, false, false, false, true, false, false, true, false, true, null)));
	}

	/** Cửa sổ danh sách chứng từ đang mở (mở sau cùng). */
	static Optional<Stage> documentsWindow() {
		return Fx.call(() -> {
			List<Window> windows = Window.getWindows().stream().filter(Window::isShowing).toList();
			for (int i = windows.size() - 1; i >= 0; i--) {
				if (windows.get(i) instanceof Stage stage && stage.getScene() != null
						&& stage.getScene().lookup("#" + DocumentsDialog.ID) != null) {
					return Optional.of(stage);
				}
			}
			return Optional.empty();
		});
	}

	static long documentsWindows() {
		return Fx.call(() -> Window.getWindows().stream().filter(Window::isShowing)
				.filter(w -> w.getScene() != null && w.getScene().lookup("#" + DocumentsDialog.ID) != null).count());
	}

	/** Nội dung {@code xl/workbook.xml} của file Excel (để kiểm tra tên các trang tính). */
	static String workbookXml(Path file) throws IOException {
		try (InputStream in = Files.newInputStream(file); ZipInputStream zip = new ZipInputStream(in)) {
			for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
				if (entry.getName().equals("xl/workbook.xml")) {
					return new String(zip.readAllBytes(), StandardCharsets.UTF_8);
				}
			}
		}
		throw new IOException("Không phải file Excel: " + file);
	}

	/** Toàn bộ chữ của các ô (sharedStrings) trong file Excel. */
	static String sharedStrings(Path file) throws IOException {
		try (InputStream in = Files.newInputStream(file); ZipInputStream zip = new ZipInputStream(in)) {
			for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
				if (entry.getName().equals("xl/sharedStrings.xml")) {
					return new String(zip.readAllBytes(), StandardCharsets.UTF_8);
				}
			}
		}
		return "";
	}

	static void waitFile(Path file) {
		Fx.waitUntil("ghi file " + file.getFileName(), () -> Files.isRegularFile(file) && size(file) > 0);
	}

	private static long size(Path file) {
		try {
			return Files.size(file);
		} catch (IOException e) {
			return 0;
		}
	}
}
