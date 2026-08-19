package com.omegabook.fx.screens.sales;

import java.util.List;
import java.util.Objects;

import com.omegabook.client.session.ClientContext;
import com.omegabook.fx.shell.Shell;

import javafx.scene.Node;

/**
 * Lối vào màn hình Bán hàng cho {@code Screens}. Giữ một màn hình cho mỗi phiên đăng nhập (như bản Swing): chuyển sang
 * màn hình khác rồi quay lại thì giỏ hàng, khách, voucher vẫn còn; đăng nhập lại thì có màn hình mới. Đăng ký một lời
 * nhắc trước khi đăng xuất khi quầy còn ca đang mở.
 */
public final class SalesScreen {

	private static SalesController controller;
	private static List<Object> key;
	private static Runnable removeWarning;

	private SalesScreen() {
	}

	public static Node create() {
		List<Object> current = sessionKey();
		if (controller == null || !current.equals(key)) {
			controller = SalesController.load();
			key = current;
		}
		if (removeWarning == null) {
			removeWarning = Shell.addLogoutWarning(SalesScreen::logoutWarning);
		}
		return controller.view();
	}

	private static String logoutWarning() {
		SalesController current = controller;
		return current == null || !sessionKey().equals(key) ? null : current.logoutWarning();
	}

	private static List<Object> sessionKey() {
		var employee = ClientContext.employee();
		return List.of(Objects.toString(ClientContext.shiftId()),
				employee == null ? "" : Objects.toString(employee.employeeId()),
				ClientContext.isLoggedIn() ? System.identityHashCode(ClientContext.api()) : 0);
	}

	/** Màn hình đang giữ (cho test), {@code null} nếu chưa mở. */
	static SalesController current() {
		return controller;
	}

	/** Bỏ màn hình đang giữ (cho test). */
	public static void reset() {
		controller = null;
		key = null;
	}
}
