package com.omegabook.fx.screens.sales;

import java.util.List;

import com.omegabook.fx.screens.sales.cash.CashDialogs;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Overlays;
import com.omegabook.fx.ui.Ui;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Bảng phím tắt của màn hình Bán hàng (F1 hoặc ?). Esc hoặc bấm ra ngoài để đóng. */
final class ShortcutSheet {

	record Shortcut(String keys, String action) {
	}

	record Group(String title, List<Shortcut> shortcuts) {
	}

	static final List<Group> GROUPS = List.of(
			new Group("Đơn hàng", List.of(new Shortcut("F9", "Thanh toán (hoặc Ctrl+Enter)"),
					new Shortcut("F2", "Lưu tạm đơn"), new Shortcut("F3", "Danh sách đơn tạm"),
					new Shortcut("F4", "Huỷ đơn"), new Shortcut("F10", "Ca thu ngân: mở ca, nộp tiền, kết ca"))),
			new Group("Khách hàng, giảm giá", List.of(new Shortcut("F8", "Nhập số điện thoại khách"),
					new Shortcut("F6", "Khách lẻ (khách mặc định)"), new Shortcut("F5", "Chọn khuyến mãi hoá đơn"),
					new Shortcut("F7", "Nhập mã voucher"))),
			new Group("Sản phẩm, giỏ hàng", List.of(new Shortcut("Quét", "Máy quét thêm sản phẩm ở bất kì đâu"),
					new Shortcut("Ctrl+F", "Ô tìm/quét (Esc cũng về đây)"),
					new Shortcut("Enter", "Trong ô tìm: thêm theo mã, hoặc sản phẩm đầu tiên"),
					new Shortcut("↓", "Từ ô tìm xuống lưới sản phẩm"),
					new Shortcut("Ctrl+↑ ↓", "Chọn dòng trong giỏ"), new Shortcut("+ / −", "Tăng/giảm số lượng dòng chọn"),
					new Shortcut("Ctrl+Q", "Sửa số lượng dòng chọn"), new Shortcut("Delete", "Bỏ dòng chọn khỏi giỏ"))),
			new Group("Bảng thanh toán", List.of(new Shortcut("Alt+1..9, Alt+0",
					"Thêm một tờ 500.000 … 1.000, 500"), new Shortcut("Alt+Shift+số", "Bớt một tờ"),
					new Shortcut("Alt+Backspace", "Xoá hết số tờ"), new Shortcut("Alt+T / Alt+A", "Tiền mặt / ATM"),
					new Shortcut("Alt+P / Alt+M", "Chuyển khoản QR (PayOS) / ví MoMo"),
					new Shortcut("Enter", "Xác nhận thanh toán, hoặc tạo mã QR"),
					new Shortcut("Alt+R / Alt+X", "Tạo lại mã QR / huỷ mã"),
					new Shortcut("Alt+N", "Xác nhận tay đã nhận tiền chuyển khoản"),
					new Shortcut("Esc", "Quay lại (huỷ mã đang chờ)"))),
			new Group("Khác", List.of(new Shortcut("F1 hoặc ?", "Bảng phím tắt này"),
					new Shortcut("Ctrl+K", "Tìm nhanh màn hình, lệnh"))));

	private ShortcutSheet() {
	}

	static void show() {
		Overlays.showCentered(content());
	}

	static Node content() {
		GridPane grid = new GridPane();
		grid.setHgap(32);
		grid.setVgap(4);
		int column = 0;
		int row = 0;
		for (int index = 0; index < GROUPS.size(); index++) {
			Group group = GROUPS.get(index);
			VBox box = new VBox(6, Ui.label(group.title(), "ob-shortcut-group"));
			for (Shortcut shortcut : group.shortcuts()) {
				HBox line = new HBox(Ui.label(shortcut.keys(), "ob-kbd"), new Label(shortcut.action()));
				line.getStyleClass().add("ob-shortcut-row");
				box.getChildren().add(line);
			}
			grid.add(box, column, row);
			column++;
			if (column == 2) {
				column = 0;
				row++;
			}
		}
		Button close = Ui.iconButton(Icons.CLOSE, "Đóng (Esc)");
		close.setOnAction(e -> Overlays.hide());
		HBox header = new HBox(Ui.label("Phím tắt bán hàng", "ob-drawer-title"), Ui.spacer(), close);
		VBox sheet = new VBox(12, header, grid);
		sheet.getStyleClass().addAll("ob-shortcuts", "elevation-2");
		sheet.setId("shortcut-sheet");
		sheet.getStylesheets().add(CashDialogs.STYLESHEET);
		sheet.setMaxSize(VBox.USE_PREF_SIZE, VBox.USE_PREF_SIZE);
		return sheet;
	}
}
