package com.omegabook.client.swing;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Window;
import java.util.concurrent.Callable;
import java.util.function.Supplier;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/**
 * Hộp thoại nhập liệu gửi lên server ngay khi bấm nút xác nhận. Dữ liệu sai hoặc server báo lỗi thì hộp thoại
 * vẫn mở, giữ nguyên những gì đã nhập; thành công mới đóng và trả về kết quả.
 */
public final class FormDialog<T> {

	private final JDialog dialog;
	private final JButton btn_ok;
	private final JButton btn_cancel = new JButton("Đóng");
	private final BusyGuard guard;
	private T result;

	/**
	 * @param submit đọc và kiểm tra form trên EDT, trả về việc gọi server (chạy nền) hoặc {@code null} nếu dữ
	 *               liệu chưa hợp lệ (đã tự báo cho người dùng)
	 */
	private FormDialog(Component parent, String title, JComponent content, String okText,
			Supplier<Callable<T>> submit) {
		Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
		dialog = new JDialog(owner, title, JDialog.ModalityType.APPLICATION_MODAL);
		btn_ok = Ui.primaryButton(okText, "check.svg");
		guard = new BusyGuard(dialog.getRootPane(), btn_ok, btn_cancel);

		JPanel root = new JPanel(new BorderLayout(0, 8));
		root.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
		root.add(content, BorderLayout.CENTER);
		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
		buttons.add(btn_cancel);
		buttons.add(btn_ok);
		root.add(buttons, BorderLayout.SOUTH);

		btn_cancel.addActionListener(e -> {
			if (!guard.isBusy()) {
				dialog.dispose();
			}
		});
		btn_ok.addActionListener(e -> {
			Callable<T> work = submit.get();
			if (work == null) {
				return;
			}
			guard.run(work, value -> {
				result = value;
				dialog.dispose();
			}, error -> error(dialog, Toasts.message(error)));
		});
		dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
		dialog.addWindowListener(new java.awt.event.WindowAdapter() {
			@Override
			public void windowClosing(java.awt.event.WindowEvent e) {
				if (!guard.isBusy()) {
					dialog.dispose();
				}
			}
		});
		dialog.setContentPane(root);
		dialog.getRootPane().setDefaultButton(btn_ok);
		dialog.pack();
		dialog.setLocationRelativeTo(owner);
	}

	/** Mở hộp thoại (chặn tới khi đóng). Trả về kết quả từ server, {@code null} nếu người dùng đóng. */
	public static <T> T show(Component parent, String title, JComponent content, String okText,
			Supplier<Callable<T>> submit) {
		FormDialog<T> form = new FormDialog<>(parent, title, content, okText, submit);
		form.dialog.setVisible(true);
		return form.result;
	}

	/** Báo lỗi nhập liệu ngay trên hộp thoại (thông báo dạng toast có thể bị hộp thoại che). */
	public static void error(Component parent, String message) {
		JOptionPane.showMessageDialog(parent, message, "Không thực hiện được", JOptionPane.WARNING_MESSAGE);
	}

	/** Hỏi lí do (bắt buộc); {@code null} nếu người dùng bỏ qua. */
	public static String askReason(Component parent, String title, String message) {
		while (true) {
			String reason = JOptionPane.showInputDialog(parent, message, title, JOptionPane.QUESTION_MESSAGE);
			if (reason == null) {
				return null;
			}
			if (!reason.isBlank()) {
				return reason.trim();
			}
			error(parent, "Vui lòng nhập lí do");
		}
	}

	public static boolean confirm(Component parent, String title, String message) {
		return JOptionPane.showConfirmDialog(parent, message, title, JOptionPane.YES_NO_OPTION,
				JOptionPane.QUESTION_MESSAGE) == JOptionPane.YES_OPTION;
	}

	/** Báo lỗi và đưa con trỏ vào ô sai; trả về {@code null} để dùng gọn trong hàm submit. */
	public static <V> V invalid(JComponent field, String message) {
		error(field, message);
		field.requestFocusInWindow();
		return null;
	}
}
