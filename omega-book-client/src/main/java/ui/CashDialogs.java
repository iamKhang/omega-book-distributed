package ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridLayout;
import java.nio.file.Path;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.print.BillPdfWriter;
import com.omegabook.client.print.CashPdfWriter;
import com.omegabook.client.print.Money;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Background;
import com.omegabook.client.swing.CashCountEditor;
import com.omegabook.client.swing.FormDialog;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.CashDropDto;
import com.omegabook.common.dto.cash.CashDropRequest;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CloseCashSessionRequest;
import com.omegabook.common.dto.cash.Confirmation;
import com.omegabook.common.dto.cash.OpenCashSessionRequest;
import com.omegabook.common.dto.cash.RegisterDto;

/**
 * Hộp thoại mở ca, nộp tiền giữa ca, kết ca (đếm mù, có người đồng kiểm), giải trình và xác nhận chênh lệch. Dùng
 * chung cho thanh ca ở màn hình Bán hàng và màn hình Ca thu ngân.
 */
final class CashDialogs {

	/** Chênh lệch nhỏ hơn nửa đồng coi như khớp (cùng ngưỡng với server). */
	private static final double EPSILON = 0.5;

	private CashDialogs() {
	}

	/** Ca cần kết: thông tin hiển thị ở đầu hộp thoại. */
	record SessionRef(String sessionId, String storeId, String registerName, String openedById, String openedByName,
			java.time.LocalDateTime openedAt) {

		static SessionRef of(RegisterDto register) {
			return new SessionRef(register.openSessionId(), register.storeId(), register.name(),
					register.openedById(), register.openedByName(), register.openedAt());
		}

		static SessionRef of(CashSessionDto session) {
			return new SessionRef(session.sessionId(), session.storeId(), session.registerName(),
					session.openedById(), session.openedByName(), session.openedAt());
		}

		String describe() {
			return registerName + " - ca " + sessionId + " của " + openedByName + ", mở lúc " + Ui.format(openedAt);
		}
	}

	private static OmegaBookApi api() {
		return ClientContext.api();
	}

	// ---------------------------------------------------------------- mở ca

	static CashSessionDto open(Component parent, RegisterDto register) {
		CashCountEditor counts = new CashCountEditor();
		JTextField txt_note = new JTextField(30);
		JPanel content = new JPanel(new BorderLayout(0, 8));
		content.add(lines("Quầy: " + register.name() + " (" + register.storeName() + ")",
				"Đếm toàn bộ tiền đang có trong két theo từng mệnh giá trước khi bán."), BorderLayout.NORTH);
		content.add(counts, BorderLayout.CENTER);
		content.add(Ui.row(new JLabel("Ghi chú:"), txt_note), BorderLayout.SOUTH);
		CashSessionDto opened = FormDialog.show(parent, "Mở ca - " + register.name(), content, "Mở ca", () -> {
			String problem = counts.validateRows();
			if (problem != null) {
				FormDialog.error(counts, problem);
				return null;
			}
			OpenCashSessionRequest request = new OpenCashSessionRequest(register.registerId(), counts.lines(),
					blankToNull(txt_note));
			return () -> api().openCashSession(request);
		});
		if (opened != null) {
			Toasts.success("Đã mở ca " + opened.sessionId() + " tại " + register.name() + ", tiền đầu ca "
					+ Money.vnd(opened.openingCounted()));
			if (opened.openingExpected() != null
					&& Math.abs(opened.openingCounted() - opened.openingExpected()) >= EPSILON) {
				Toasts.warning("Tiền đầu ca lệch " + signed(opened.openingCounted() - opened.openingExpected())
						+ " so với số ca trước để lại (" + Money.vnd(opened.openingExpected()) + ")");
			}
		}
		return opened;
	}

	// ---------------------------------------------------------------- nộp tiền giữa ca

	static CashDropDto drop(Component parent, SessionRef session) {
		CashCountEditor counts = new CashCountEditor();
		JTextField txt_note = new JTextField(30);
		ConfirmationFields approver = new ConfirmationFields("Mã quản lý");
		JPanel south = new JPanel(new BorderLayout(0, 6));
		south.add(Ui.row(new JLabel("Ghi chú:"), txt_note), BorderLayout.NORTH);
		south.add(Ui.titled("Quản lý nhận tiền xác nhận", approver), BorderLayout.CENTER);
		JPanel content = new JPanel(new BorderLayout(0, 8));
		content.add(lines(session.describe(), "Nhập số tờ từng mệnh giá rút khỏi két để nộp."), BorderLayout.NORTH);
		content.add(counts, BorderLayout.CENTER);
		content.add(south, BorderLayout.SOUTH);
		CashDropDto drop = FormDialog.show(parent, "Nộp tiền giữa ca", content, "Nộp tiền", () -> {
			String problem = counts.validateRows();
			if (problem != null) {
				FormDialog.error(counts, problem);
				return null;
			}
			List<CashCountLine> lines = counts.lines();
			if (lines.isEmpty()) {
				FormDialog.error(counts, "Vui lòng nhập số tiền nộp");
				return null;
			}
			Confirmation confirmation = approver.confirmation();
			if (confirmation == null) {
				return null;
			}
			CashDropRequest request = new CashDropRequest(lines, blankToNull(txt_note), confirmation);
			return () -> api().cashDrop(session.sessionId(), request);
		});
		if (drop != null) {
			Toasts.success("Đã nộp " + Money.vnd(drop.amount()) + " (phiếu " + drop.dropId() + "), "
					+ drop.approvedByName() + " xác nhận");
		}
		return drop;
	}

	// ---------------------------------------------------------------- kết ca

	/**
	 * Kết ca: tải tiền để lại mặc định của cửa hàng rồi mở hộp thoại đếm mù. Kết ca xong hiện kết quả, hỏi lí do
	 * chênh lệch và in phiếu. {@code done} nhận ca đã kết (không gọi nếu người dùng đóng hộp thoại).
	 */
	static void close(Component parent, SessionRef session, java.util.function.Consumer<CashSessionDto> done) {
		Background.run(() -> api().cashSettings(session.storeId()).openingFloat(),
				openingFloat -> close(parent, session, openingFloat, done), error -> {
					Toasts.error("Không tải được tiền lẻ đầu ca mặc định: ", error);
					close(parent, session, null, done);
				});
	}

	private static void close(Component parent, SessionRef session, Double defaultFloat,
			java.util.function.Consumer<CashSessionDto> done) {
		boolean onBehalf = !session.openedById().equals(ClientContext.employee().employeeId());
		CashCountEditor counts = new CashCountEditor();
		JTextField txt_kept = new JTextField(defaultFloat == null ? "" : plain(defaultFloat), 14);
		JLabel lbl_handOver = new JLabel();
		Runnable updateHandOver = () -> {
			Double kept = Ui.amount(txt_kept);
			lbl_handOver.setText(kept == null ? "" : "Tiền nộp: " + Money.vnd(counts.total() - kept));
		};
		counts.onChange(updateHandOver);
		txt_kept.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
			@Override
			public void insertUpdate(javax.swing.event.DocumentEvent e) {
				updateHandOver.run();
			}

			@Override
			public void removeUpdate(javax.swing.event.DocumentEvent e) {
				updateHandOver.run();
			}

			@Override
			public void changedUpdate(javax.swing.event.DocumentEvent e) {
				updateHandOver.run();
			}
		});
		updateHandOver.run();
		JTextField txt_note = new JTextField(30);
		ConfirmationFields witness = new ConfirmationFields("Mã nhân viên");

		JPanel fields = new JPanel(new BorderLayout(0, 6));
		fields.add(Ui.row(new JLabel("Tiền để lại cho ca sau:"), txt_kept, lbl_handOver), BorderLayout.NORTH);
		fields.add(Ui.row(new JLabel("Ghi chú:"), txt_note), BorderLayout.CENTER);
		fields.add(Ui.titled("Người đồng kiểm (nhân viên khác cùng cửa hàng)", witness), BorderLayout.SOUTH);
		JPanel content = new JPanel(new BorderLayout(0, 8));
		content.add(lines(session.describe(),
				onBehalf ? "Bạn đang kết ca hộ người mở ca." : null,
				"Đếm toàn bộ tiền trong két. Tiền phải có và chênh lệch chỉ hiện sau khi kết ca; số đếm không sửa lại được."),
				BorderLayout.NORTH);
		content.add(counts, BorderLayout.CENTER);
		content.add(fields, BorderLayout.SOUTH);

		CashSessionDto closed = FormDialog.show(parent, onBehalf ? "Kết ca hộ" : "Kết ca", content, "Kết ca", () -> {
			String problem = counts.validateRows();
			if (problem != null) {
				FormDialog.error(counts, problem);
				return null;
			}
			Double kept = Ui.amount(txt_kept);
			if (kept == null || kept < 0) {
				return FormDialog.invalid(txt_kept, "Tiền để lại không hợp lệ");
			}
			if (kept > counts.total() + 1e-6) {
				return FormDialog.invalid(txt_kept, "Tiền để lại không được lớn hơn số tiền đếm được ("
						+ Money.vnd(counts.total()) + ")");
			}
			Confirmation confirmation = witness.confirmation();
			if (confirmation == null) {
				return null;
			}
			if (!FormDialog.confirm(counts, "Kết ca",
					"Kết ca với số tiền đếm được " + Money.vnd(counts.total()) + "?\nSau khi kết ca không sửa lại được.")) {
				return null;
			}
			CloseCashSessionRequest request = new CloseCashSessionRequest(counts.lines(), kept,
					blankToNull(txt_note), confirmation);
			return () -> api().closeCashSession(session.sessionId(), request);
		});
		if (closed == null) {
			return;
		}
		showCloseResult(parent, closed, done);
	}

	private static void showCloseResult(Component parent, CashSessionDto closed,
			java.util.function.Consumer<CashSessionDto> done) {
		JOptionPane.showMessageDialog(parent, lines(closeSummary(closed).toArray(String[]::new)),
				"Đã kết ca " + closed.sessionId(), hasVariance(closed) ? JOptionPane.WARNING_MESSAGE
						: JOptionPane.INFORMATION_MESSAGE);
		CashSessionDto result = closed;
		if (hasVariance(closed) && closed.explanation() == null) {
			CashSessionDto explained = explain(parent, closed);
			if (explained != null) {
				result = explained;
			}
		}
		done.accept(result);
		if (FormDialog.confirm(parent, "In phiếu kết ca", "In phiếu kết ca để thu ngân và người đồng kiểm kí?")) {
			print(result);
		}
	}

	private static List<String> closeSummary(CashSessionDto closed) {
		List<String> lines = new java.util.ArrayList<>();
		lines.add("Tiền đếm được: " + money(closed.counted()));
		if (closed.expected() != null) {
			lines.add("Tiền phải có: " + money(closed.expected()));
		}
		if (closed.variance() != null) {
			lines.add("Chênh lệch: " + varianceText(closed.variance()));
		}
		lines.add("Để lại cho ca sau: " + money(closed.keptFloat()) + ", nộp: " + money(closed.handedOver()));
		if (closed.needsReview() && closed.reviewedByName() == null) {
			lines.add("Chênh lệch vượt ngưỡng: cần quản lý xác nhận trước khi kết toán ngày.");
		}
		return lines;
	}

	// ---------------------------------------------------------------- giải trình, xác nhận

	/** Ghi lí do chênh lệch; trả về ca sau khi ghi, {@code null} nếu bỏ qua. */
	static CashSessionDto explain(Component parent, CashSessionDto session) {
		JTextArea txt_reason = textArea(session.explanation());
		JPanel content = new JPanel(new BorderLayout(0, 6));
		content.add(lines("Ca " + session.sessionId() + " - " + session.registerName(),
				"Chênh lệch: " + varianceText(session.variance()), "Lí do chênh lệch:"), BorderLayout.NORTH);
		content.add(new JScrollPane(txt_reason), BorderLayout.CENTER);
		return FormDialog.show(parent, "Giải trình chênh lệch", content, "Lưu", () -> {
			if (txt_reason.getText().isBlank()) {
				return FormDialog.invalid(txt_reason, "Vui lòng nhập lí do chênh lệch");
			}
			String reason = txt_reason.getText().trim();
			return () -> api().explainCashSession(session.sessionId(), reason);
		});
	}

	/** Quản lý xác nhận chênh lệch vượt ngưỡng; {@code null} nếu bỏ qua. */
	static CashSessionDto review(Component parent, CashSessionDto session) {
		JTextArea txt_note = textArea(null);
		JPanel content = new JPanel(new BorderLayout(0, 6));
		content.add(lines("Ca " + session.sessionId() + " - " + session.registerName() + " - " + session.openedByName(),
				"Chênh lệch: " + varianceText(session.variance()),
				"Lí do của thu ngân: " + Ui.text(session.explanation()), "Ý kiến của quản lý:"), BorderLayout.NORTH);
		content.add(new JScrollPane(txt_note), BorderLayout.CENTER);
		return FormDialog.show(parent, "Xác nhận chênh lệch", content, "Xác nhận", () -> {
			if (txt_note.getText().isBlank()) {
				return FormDialog.invalid(txt_note, "Vui lòng nhập ý kiến xử lí");
			}
			String note = txt_note.getText().trim();
			return () -> api().reviewCashSession(session.sessionId(), note);
		});
	}

	// ---------------------------------------------------------------- in phiếu

	static void print(CashSessionDto session) {
		Background.run(() -> {
			Path file = CashPdfWriter.write(session);
			return BillPdfWriter.open(file) ? null : file;
		}, notOpened -> {
			if (notOpened != null) {
				Toasts.info("Đã lưu phiếu kết ca tại " + notOpened);
			}
		}, error -> Toasts.error("Không thể xuất phiếu kết ca: ", error));
	}

	// ---------------------------------------------------------------- tiện ích

	static boolean hasVariance(CashSessionDto session) {
		return session.variance() != null && Math.abs(session.variance()) >= EPSILON;
	}

	static String varianceText(Double variance) {
		if (variance == null) {
			return "";
		}
		if (Math.abs(variance) < EPSILON) {
			return "Khớp";
		}
		return (variance > 0 ? "Thừa " : "Thiếu ") + Money.vnd(Math.abs(variance));
	}

	static String money(Double value) {
		return value == null ? "" : Money.vnd(value);
	}

	/** Số tiền không kèm kí hiệu, ví dụ "1.765.000" (đọc lại được bằng {@link Ui#amount}). */
	private static String plain(double value) {
		return String.format(java.util.Locale.of("vi", "VN"), "%,d", Math.round(value));
	}

	private static String signed(double value) {
		return (value > 0 ? "+" : "-") + Money.vnd(Math.abs(value));
	}

	private static String blankToNull(JTextField field) {
		String text = field.getText().trim();
		return text.isEmpty() ? null : text;
	}

	private static JTextArea textArea(String text) {
		JTextArea area = new JTextArea(text == null ? "" : text, 4, 40);
		area.setLineWrap(true);
		area.setWrapStyleWord(true);
		return area;
	}

	/** Các dòng chữ xếp dọc ({@code null} bị bỏ qua). */
	private static JPanel lines(String... texts) {
		JPanel panel = new JPanel(new GridLayout(0, 1, 0, 2));
		for (String text : texts) {
			if (text != null) {
				panel.add(new JLabel(text));
			}
		}
		return panel;
	}

	/** Mã nhân viên và mật khẩu của người xác nhận ngay tại quầy. */
	private static final class ConfirmationFields extends JPanel {

		private static final long serialVersionUID = 1L;

		private final JTextField txt_employeeId = new JTextField(14);
		private final JPasswordField txt_password = new JPasswordField(14);

		ConfirmationFields(String idLabel) {
			super(new GridLayout(2, 2, 8, 4));
			setBorder(BorderFactory.createEmptyBorder(2, 2, 2, 2));
			add(new JLabel(idLabel + ":"));
			add(txt_employeeId);
			add(new JLabel("Mật khẩu:"));
			add(txt_password);
		}

		Confirmation confirmation() {
			String employeeId = txt_employeeId.getText().trim();
			if (employeeId.isEmpty()) {
				return FormDialog.invalid(txt_employeeId, "Vui lòng nhập mã nhân viên người xác nhận");
			}
			if (employeeId.equalsIgnoreCase(ClientContext.employee().employeeId())) {
				return FormDialog.invalid(txt_employeeId, "Người xác nhận phải là nhân viên khác");
			}
			char[] password = txt_password.getPassword();
			if (password.length == 0) {
				return FormDialog.invalid(txt_password, "Vui lòng nhập mật khẩu người xác nhận");
			}
			return new Confirmation(employeeId, new String(password));
		}
	}
}
