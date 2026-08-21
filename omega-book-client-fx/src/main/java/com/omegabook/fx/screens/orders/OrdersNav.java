package com.omegabook.fx.screens.orders;

import com.omegabook.client.menu.Feature;
import com.omegabook.fx.shell.Shell;
import com.omegabook.fx.ui.Toasts;

import javafx.scene.Node;
import javafx.scene.Parent;

/**
 * Chuyển giữa các màn hình của nhóm Đơn bán, Đổi trả (ví dụ từ chi tiết hoá đơn sang Tạo đơn đổi trả với mã hoá đơn
 * điền sẵn) qua cửa sổ chính ({@link Shell}) chứa màn hình. Chỉ dùng trên luồng JavaFX.
 */
public final class OrdersNav {

	private static String pendingReturnBill;

	private OrdersNav() {
	}

	/** Cửa sổ chính chứa {@code node}, {@code null} nếu node không nằm trong cửa sổ chính (test). */
	public static Shell shell(Node node) {
		for (Parent parent = node == null ? null : node.getParent(); parent != null; parent = parent.getParent()) {
			if (parent instanceof Shell shell) {
				return shell;
			}
		}
		return null;
	}

	/** Có mở được chức năng từ {@code node} không (có quyền, nằm trong cửa sổ chính). */
	public static boolean canOpen(Node from, Feature feature) {
		return feature.allowed() && shell(from) != null;
	}

	/** Mở màn hình của chức năng; {@code false} nếu không mở được. */
	public static boolean open(Node from, Feature feature) {
		Shell shell = shell(from);
		if (shell == null || !feature.allowed()) {
			Toasts.info("Mở \"" + feature.title() + "\" từ thanh bên");
			return false;
		}
		shell.open(feature);
		return true;
	}

	/** Mở Tạo đơn đổi trả với hoá đơn {@code orderId} được tìm sẵn. */
	public static boolean createReturn(Node from, String orderId) {
		pendingReturnBill = orderId;
		if (!open(from, Feature.RETURN_CREATE)) {
			pendingReturnBill = null;
			return false;
		}
		return true;
	}

	/** Hoá đơn được chuyển sang từ màn hình khác (lấy một lần), {@code null} nếu không có. */
	public static String takePendingReturnBill() {
		String value = pendingReturnBill;
		pendingReturnBill = null;
		return value;
	}

	/** Đặt hoá đơn chờ (test). */
	public static void setPendingReturnBill(String orderId) {
		pendingReturnBill = orderId;
	}
}
