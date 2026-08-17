package com.omegabook.fx.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxRobot;

import com.omegabook.client.session.ClientContext;
import com.omegabook.fx.screens.dev.DemoBooks;
import com.omegabook.fx.screens.dev.DemoBooks.Book;
import com.omegabook.fx.screens.dev.DemoListView;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.TestStage;
import com.omegabook.fx.ui.Overlays;
import com.omegabook.fx.view.ListDetailView.DetailMode;

import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;

/** Danh sách – chi tiết với dữ liệu giả: chia trang, tìm, mở chi tiết, nút theo quyền. */
class ListDetailViewTest {

	private final FxRobot robot = new FxRobot();

	@BeforeAll
	static void toolkit() {
		Fx.start();
		ClientContext.endSession();
	}

	@Test
	void pagesSearchesAndOpensDetail() {
		try (TestStage window = TestStage.show(() -> new DemoListView(new DemoBooks(137), DetailMode.DRAWER))) {
			DemoListView view = window.content();
			Fx.waitUntil("tải trang đầu", () -> !view.loadingProperty().get() && !view.table().getItems().isEmpty());
			assertEquals(50, Fx.call(() -> view.table().getItems().size()));
			assertEquals("Hiển thị 1–50 trên 137 · Trang 1/3", Fx.call(() -> view.pageInfo().getText()));
			assertTrue(Fx.call(() -> robot.lookup("#list-previous").queryAs(Button.class).isDisabled()));

			robot.clickOn("#list-next");
			Fx.waitUntil("trang 2", () -> view.currentPage() == 1 && !view.loadingProperty().get());
			assertEquals("SP0051", Fx.call(() -> view.table().getItems().get(0).id()));
			robot.clickOn("#list-next");
			Fx.waitUntil("trang 3", () -> view.currentPage() == 2 && !view.loadingProperty().get());
			assertEquals(37, Fx.call(() -> view.table().getItems().size()));
			assertTrue(Fx.call(() -> robot.lookup("#list-next").queryAs(Button.class).isDisabled()));

			robot.clickOn("#list-search").write("truyen kieu").type(KeyCode.ENTER);
			Fx.waitUntil("kết quả tìm", () -> !view.loadingProperty().get() && view.currentPage() == 0
					&& view.table().getItems().stream().allMatch(book -> book.title().startsWith("Truyện Kiều")));
			int found = Fx.call(() -> view.table().getItems().size());
			assertEquals(new DemoBooks(137).search("truyen kieu", null, 0, 50).totalElements(), found);
			assertTrue(found > 0);

			robot.clickOn("#list-search").eraseText(20).write("khong co sach nay").type(KeyCode.ENTER);
			Fx.waitUntil("không thấy", () -> !view.loadingProperty().get() && view.table().getItems().isEmpty());

			robot.clickOn("#list-search").eraseText(30).type(KeyCode.ENTER);
			Fx.waitUntil("đủ lại", () -> !view.loadingProperty().get() && view.table().getItems().size() == 50);

			Book first = Fx.call(() -> view.table().getItems().get(0));
			Fx.run(() -> {
				view.table().getSelectionModel().select(0);
				view.table().requestFocus();
			});
			robot.type(KeyCode.ENTER);
			Fx.waitUntil("mở ngăn kéo", () -> Overlays.modal().isDisplay());
			assertTrue(robot.lookup(first.title()).tryQuery().isPresent());
			assertTrue(robot.lookup("#action-sua").tryQuery().isPresent());
			assertTrue(robot.lookup("#action-xem-gia-von").tryQuery().isEmpty(), "không có quyền thì không có nút");
			assertEquals(first.status() == DemoBooks.Status.STOPPED,
					Fx.call(() -> robot.lookup("#action-ngung-ban").queryAs(Button.class).isDisabled()),
					"sách đã ngừng bán thì nút Ngừng bán bị khoá");
		}
	}
}
