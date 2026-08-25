package com.omegabook.fx.screens.staff;

import com.omegabook.client.api.ApiException;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Errors;
import com.omegabook.fx.ui.Toasts;

import javafx.scene.Node;

/**
 * Lời giải thích cho các chốt chặn phân quyền của server (docs/phan-quyen.md mục 5): giữ nguyên thông báo của server
 * và thêm một câu gợi ý cách làm tiếp.
 */
public final class AccessErrors {

	/** Thông báo của server, câu gợi ý ({@code null} nếu không có), mã lỗi ({@code null} nếu không phải lỗi server). */
	public record Explained(String message, String hint, ApiErrorCode code) {

		/** Thông báo và gợi ý trên hai dòng. */
		public String text() {
			return hint == null ? message : message + "\n" + hint;
		}
	}

	private AccessErrors() {
	}

	public static Explained explain(Throwable error) {
		Throwable cause = Errors.unwrap(error);
		String message = Errors.describe(cause).message();
		ApiErrorCode code = cause instanceof ApiException api ? api.code() : null;
		return new Explained(message, hint(code), code);
	}

	/**
	 * Báo lỗi một thao tác: lỗi chốt chặn phân quyền hiện hộp thoại có lời giải thích, lỗi khác hiện thông báo nhanh
	 * {@code title + ": " + lỗi}.
	 */
	public static void report(Node owner, String title, Throwable error) {
		Explained explained = explain(error);
		if (explained.hint() != null) {
			Dialogs.warning(owner, title, explained.text());
		} else {
			Toasts.error(title + ": ", error);
		}
	}

	/** Câu gợi ý cho một mã lỗi chốt chặn, {@code null} với mã khác. */
	public static String hint(ApiErrorCode code) {
		if (code == null) {
			return null;
		}
		return switch (code) {
		case SELF_ACCESS_CHANGE -> "Bạn không tự đổi quyền, cửa hàng gốc hay trạng thái của chính mình được; "
				+ "nhờ một người quản lý khác thực hiện.";
		case EMPLOYEE_OUTRANKS -> "Nhân viên này có quyền mà bạn không có. Chỉ người có đủ các quyền đó (hoặc Quản trị "
				+ "hệ thống) mới sửa hồ sơ, đặt lại mật khẩu, đăng xuất hay phân quyền cho họ được.";
		case PERMISSION_NOT_HELD -> "Bạn chỉ giao được vai trò, quyền mà mình đang có ở đúng phạm vi đó. Bỏ quyền này "
				+ "ra, hoặc nhờ người có quyền thực hiện.";
		case LAST_ADMIN -> "Hãy giao vai trò Quản trị hệ thống cho một người khác đang làm việc trước.";
		case ADMIN_ROLE_LOCKED -> "Vai trò Quản trị hệ thống luôn có mọi quyền ở mọi cửa hàng, không sửa hay xoá được.";
		case ROLE_IN_USE -> "Gỡ vai trò này khỏi các nhân viên ở màn hình Quản lí nhân viên rồi xoá lại.";
		case ROLE_NAME_TAKEN -> "Chọn một tên vai trò khác.";
		default -> null;
		};
	}
}
