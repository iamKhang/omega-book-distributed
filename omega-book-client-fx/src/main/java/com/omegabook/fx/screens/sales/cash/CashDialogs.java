package com.omegabook.fx.screens.sales.cash;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.format.Formats;
import com.omegabook.client.print.BillPdfWriter;
import com.omegabook.client.print.CashPdfWriter;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.CashDropDto;
import com.omegabook.common.dto.cash.CashDropRequest;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CloseCashSessionRequest;
import com.omegabook.common.dto.cash.Confirmation;
import com.omegabook.common.dto.cash.OpenCashSessionRequest;
import com.omegabook.common.dto.cash.RegisterDto;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.MoneyField;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Form;
import com.omegabook.fx.view.FormDialog;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/**
 * Hộp thoại ca thu ngân: mở ca, nộp tiền giữa ca, kết ca (đếm mù, có người đồng kiểm), giải trình chênh lệch, in phiếu
 * kết ca. Cùng nghiệp vụ, câu chữ với bản Swing ({@code CashDialogs}). Chỉ dùng trên luồng JavaFX; mỗi hộp thoại chặn
 * tới khi đóng, gọi server ở nền ({@link FormDialog}).
 */
public final class CashDialogs {

	/** Chênh lệch nhỏ hơn nửa đồng coi như khớp (cùng ngưỡng với server). */
	static final double EPSILON = 0.5;
	public static final String STYLESHEET = CashDialogs.class.getResource("/com/omegabook/fx/screens/sales/sales.css")
			.toExternalForm();

	private CashDialogs() {
	}

	/** Ca cần kết, nộp tiền: thông tin hiển thị ở đầu hộp thoại. */
	public record SessionRef(String sessionId, String storeId, String registerName, String openedById,
			String openedByName, LocalDateTime openedAt) {

		public static SessionRef of(RegisterDto register) {
			return new SessionRef(register.openSessionId(), register.storeId(), register.name(),
					register.openedById(), register.openedByName(), register.openedAt());
		}

		public String describe() {
			return registerName + " · ca " + sessionId + " của " + openedByName + ", mở lúc "
					+ Formats.dateTime(openedAt);
		}
	}

	private static OmegaBookApi api() {
		return ClientContext.api();
	}

	private static <T> Optional<T> show(Node owner, String title, Node content, String okText,
			Supplier<Callable<T>> submit, Runnable onShown) {
		FormDialog<T> dialog = FormDialog.create(owner, title, content, okText, submit);
		dialog.dialog().getDialogPane().getStylesheets().add(STYLESHEET);
		dialog.dialog().getDialogPane().setId("cash-dialog");
		if (onShown != null) {
			dialog.dialog().setOnShown(e -> onShown.run());
		}
		return dialog.dialog().showAndWait();
	}

	// ---------------------------------------------------------------- mở ca

	public static Optional<CashSessionDto> open(Node owner, RegisterDto register) {
		CashCountEditor counts = new CashCountEditor();
		TextField note = new TextField();
		note.setId("cash-note");
		Form form = new Form();
		form.add("Ghi chú", note);
		VBox content = new VBox(Ui.SPACE_3,
				lines("Quầy: " + register.name() + " (" + register.storeName() + ")",
						"Đếm toàn bộ tiền đang có trong két theo từng mệnh giá trước khi bán."),
				counts, form);
		Optional<CashSessionDto> opened = show(owner, "Mở ca · " + register.name(), content, "Mở ca", () -> {
			OpenCashSessionRequest request = new OpenCashSessionRequest(register.registerId(), counts.lines(),
					blankToNull(note.getText()));
			return () -> api().openCashSession(request);
		}, counts::focusFirst);
		opened.ifPresent(session -> {
			Toasts.success("Đã mở ca " + session.sessionId() + " tại " + register.name() + ", tiền đầu ca "
					+ Formats.money(session.openingCounted()));
			if (session.openingExpected() != null
					&& Math.abs(session.openingCounted() - session.openingExpected()) >= EPSILON) {
				Toasts.warning("Tiền đầu ca lệch " + signed(session.openingCounted() - session.openingExpected())
						+ " so với số ca trước để lại (" + Formats.money(session.openingExpected()) + ")");
			}
		});
		return opened;
	}

	// ---------------------------------------------------------------- nộp tiền giữa ca

	public static Optional<CashDropDto> drop(Node owner, SessionRef session) {
		CashCountEditor counts = new CashCountEditor();
		Form form = new Form(2);
		TextField note = form.add("Ghi chú", new TextField(), 2).control();
		note.setId("cash-note");
		ConfirmationFields approver = new ConfirmationFields(form, "Mã quản lý nhận tiền", "drop-approver");
		VBox content = new VBox(Ui.SPACE_3,
				lines(session.describe(), "Nhập số tờ từng mệnh giá rút khỏi két để nộp. Quản lý nhận tiền xác nhận "
						+ "bằng mật khẩu của mình."),
				counts, form);
		Optional<CashDropDto> drop = show(owner, "Nộp tiền giữa ca", content, "Nộp tiền", () -> {
			List<CashCountLine> lines = counts.lines();
			if (lines.isEmpty()) {
				Dialogs.warning(counts, "Nộp tiền giữa ca", "Vui lòng nhập số tiền nộp");
				return null;
			}
			if (!form.validate()) {
				return null;
			}
			Confirmation confirmation = approver.confirmation();
			if (confirmation == null) {
				return null;
			}
			CashDropRequest request = new CashDropRequest(lines, blankToNull(note.getText()), confirmation);
			return () -> api().cashDrop(session.sessionId(), request);
		}, counts::focusFirst);
		drop.ifPresent(result -> Toasts.success("Đã nộp " + Formats.money(result.amount()) + " (phiếu "
				+ result.dropId() + "), " + result.approvedByName() + " xác nhận"));
		return drop;
	}

	// ---------------------------------------------------------------- kết ca

	/**
	 * Kết ca: tải tiền để lại mặc định của cửa hàng rồi mở hộp thoại đếm mù. Kết ca xong hiện kết quả, hỏi lí do
	 * chênh lệch và in phiếu. {@code done} nhận ca đã kết (không gọi nếu người dùng đóng hộp thoại).
	 */
	public static void close(Node owner, SessionRef session, Consumer<CashSessionDto> done) {
		Tasks.call(() -> api().cashSettings(session.storeId()).openingFloat())
				.onSuccess(openingFloat -> close(owner, session, openingFloat, done)).onError(error -> {
					Toasts.error("Không tải được tiền lẻ đầu ca mặc định: ", error);
					close(owner, session, null, done);
				}).start();
	}

	private static void close(Node owner, SessionRef session, Double defaultFloat, Consumer<CashSessionDto> done) {
		boolean onBehalf = !session.openedById().equals(ClientContext.employee().employeeId());
		CashCountEditor counts = new CashCountEditor();
		Form form = new Form(2);
		MoneyField kept = form.add("Tiền để lại cho ca sau", new MoneyField()).required().control();
		kept.setId("cash-kept");
		if (defaultFloat != null) {
			kept.setValue(defaultFloat);
		}
		Label handOver = Ui.label("", "ob-cash-note");
		handOver.setId("cash-handover");
		Runnable updateHandOver = () -> {
			Double value = kept.getValue();
			handOver.setText(value == null ? "" : "Tiền nộp: " + Formats.money(counts.total() - value));
		};
		counts.onChange(updateHandOver);
		kept.valueProperty().addListener((obs, old, value) -> updateHandOver.run());
		updateHandOver.run();
		TextField note = form.add("Ghi chú", new TextField()).control();
		note.setId("cash-note");
		ConfirmationFields witness = new ConfirmationFields(form, "Mã người đồng kiểm", "close-witness");

		VBox content = new VBox(Ui.SPACE_3,
				lines(session.describe(), onBehalf ? "Bạn đang kết ca hộ người mở ca." : null,
						"Đếm toàn bộ tiền trong két. Tiền phải có và chênh lệch chỉ hiện sau khi kết ca; số đếm không "
								+ "sửa lại được.",
						"Người đồng kiểm là nhân viên khác cùng cửa hàng, xác nhận bằng mật khẩu của mình."),
				counts, form, handOver);

		Optional<CashSessionDto> closed = show(owner, onBehalf ? "Kết ca hộ" : "Kết ca", content, "Kết ca", () -> {
			if (!form.validate()) {
				return null;
			}
			Double keptValue = kept.getValue();
			if (keptValue == null || keptValue < 0) {
				return form.invalid(kept, "Tiền để lại không hợp lệ");
			}
			if (keptValue > counts.total() + 1e-6) {
				return form.invalid(kept, "Tiền để lại không được lớn hơn số tiền đếm được ("
						+ Formats.money(counts.total()) + ")");
			}
			Confirmation confirmation = witness.confirmation();
			if (confirmation == null) {
				return null;
			}
			if (!Dialogs.confirm(counts, "Kết ca", "Kết ca với số tiền đếm được " + Formats.money(counts.total())
					+ "?", "Sau khi kết ca không sửa lại được.", "Kết ca")) {
				return null;
			}
			CloseCashSessionRequest request = new CloseCashSessionRequest(counts.lines(), keptValue,
					blankToNull(note.getText()), confirmation);
			return () -> api().closeCashSession(session.sessionId(), request);
		}, counts::focusFirst);
		closed.ifPresent(result -> showCloseResult(owner, result, done));
	}

	private static void showCloseResult(Node owner, CashSessionDto closed, Consumer<CashSessionDto> done) {
		String title = "Đã kết ca " + closed.sessionId();
		String summary = String.join("\n", closeSummary(closed));
		if (hasVariance(closed)) {
			Dialogs.warning(owner, title, summary);
		} else {
			Dialogs.info(owner, title, summary);
		}
		CashSessionDto result = closed;
		if (hasVariance(closed) && closed.explanation() == null) {
			Optional<CashSessionDto> explained = explain(owner, closed);
			if (explained.isPresent()) {
				result = explained.get();
			}
		}
		done.accept(result);
		if (Dialogs.confirm(owner, "In phiếu kết ca", "In phiếu kết ca để thu ngân và người đồng kiểm kí?", null,
				"In phiếu")) {
			print(result);
		}
	}

	/** Các dòng kết quả kết ca: tiền đếm được, phải có, chênh lệch, để lại, nộp, chờ xác nhận. */
	static List<String> closeSummary(CashSessionDto closed) {
		List<String> lines = new ArrayList<>();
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

	// ---------------------------------------------------------------- giải trình

	/** Ghi lí do chênh lệch; rỗng nếu bỏ qua. */
	public static Optional<CashSessionDto> explain(Node owner, CashSessionDto session) {
		TextArea reason = new TextArea(session.explanation() == null ? "" : session.explanation());
		reason.setId("cash-explanation");
		reason.setPrefRowCount(4);
		reason.setWrapText(true);
		Form form = new Form();
		form.add("Lí do chênh lệch", reason).required();
		VBox content = new VBox(Ui.SPACE_3, lines("Ca " + session.sessionId() + " · " + session.registerName(),
				"Chênh lệch: " + varianceText(session.variance())), form);
		return show(owner, "Giải trình chênh lệch", content, "Lưu", () -> {
			if (!form.validate()) {
				return null;
			}
			String text = reason.getText().trim();
			return () -> api().explainCashSession(session.sessionId(), text);
		}, reason::requestFocus);
	}

	// ---------------------------------------------------------------- in phiếu

	public static void print(CashSessionDto session) {
		Tasks.call(() -> {
			Path file = CashPdfWriter.write(session);
			return BillPdfWriter.open(file) ? null : file;
		}).onSuccess(notOpened -> {
			if (notOpened != null) {
				Toasts.info("Đã lưu phiếu kết ca tại " + notOpened);
			}
		}).errorPrefix("Không thể xuất phiếu kết ca: ").start();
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
		return (variance > 0 ? "Thừa " : "Thiếu ") + Formats.money(Math.abs(variance));
	}

	static String money(Double value) {
		return value == null ? "" : Formats.money(value);
	}

	static String signed(double value) {
		return (value > 0 ? "+" : "-") + Formats.money(Math.abs(value));
	}

	private static String blankToNull(String text) {
		String value = text == null ? "" : text.trim();
		return value.isEmpty() ? null : value;
	}

	/** Các dòng chữ xếp dọc ({@code null} bị bỏ qua). */
	private static VBox lines(String... texts) {
		VBox box = new VBox(Ui.SPACE_1);
		for (String text : texts) {
			if (text != null) {
				Label label = Ui.label(text, "ob-cash-note");
				label.setWrapText(true);
				label.setMaxWidth(520);
				box.getChildren().add(label);
			}
		}
		return box;
	}

	/** Mã nhân viên và mật khẩu của người xác nhận ngay tại quầy. */
	private static final class ConfirmationFields {

		private final Form form;
		private final TextField employeeId;
		private final PasswordField password;

		ConfirmationFields(Form form, String idLabel, String idPrefix) {
			this.form = form;
			employeeId = form.add(idLabel, new TextField()).required().control();
			employeeId.setId(idPrefix + "-id");
			password = form.add("Mật khẩu", new PasswordField()).required().control();
			password.setId(idPrefix + "-password");
		}

		Confirmation confirmation() {
			String id = employeeId.getText().trim();
			if (id.isEmpty()) {
				return form.invalid(employeeId, "Vui lòng nhập mã nhân viên người xác nhận");
			}
			if (ClientContext.employee() != null && id.equalsIgnoreCase(ClientContext.employee().employeeId())) {
				return form.invalid(employeeId, "Người xác nhận phải là nhân viên khác");
			}
			if (password.getText().isEmpty()) {
				return form.invalid(password, "Vui lòng nhập mật khẩu người xác nhận");
			}
			return new Confirmation(id, password.getText());
		}
	}
}
