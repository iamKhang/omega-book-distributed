package com.omegabook.fx.screens.promotions.voucher;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.export.VoucherTemplate;
import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.voucher.CancelCodesRequest;
import com.omegabook.common.dto.voucher.VoucherBatchDetailDto;
import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.dto.voucher.VoucherCodesResult;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.promotions.FieldTargets;
import com.omegabook.fx.screens.promotions.FitDialog;
import com.omegabook.fx.screens.promotions.PromoFiles;
import com.omegabook.fx.screens.promotions.PromoParts;
import com.omegabook.fx.screens.promotions.PromoStyles;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Form;
import com.omegabook.fx.view.FormDialog;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Hộp thoại thao tác trên mã của một đợt: sinh mã, nhập mã từ Excel, huỷ mã. Server luôn kiểm tra lại. */
final class CodeDialogs {

	static final int MAX_GENERATE = 10_000;

	private CodeDialogs() {
	}

	/** Số mã cần sinh (chữ người dùng gõ); lời nhắn lỗi hoặc {@code null} nếu dùng được. */
	static String quantityProblem(String text) {
		Integer quantity = Formats.parseInt(text == null ? "" : text.trim());
		if (quantity == null) {
			return "Số mã phải là số nguyên";
		}
		if (quantity < 1 || quantity > MAX_GENERATE) {
			return "Mỗi lần sinh từ 1 đến 10.000 mã";
		}
		return null;
	}

	// ---------------------------------------------------------------- sinh mã

	static Optional<VoucherCodesResult> generate(Node owner, OmegaBookApi api, VoucherBatchDetailDto detail) {
		String id = detail.batch().batchId();
		TextField quantity = new TextField("100");
		quantity.setId("generate-quantity");
		Form form = new Form(1);
		form.add("Số mã cần sinh", quantity).required().hint("Từ 1 đến 10.000 mã mỗi lần");
		FieldTargets targets = new FieldTargets().field("quantity", form, quantity);
		String example = VoucherRules.example(detail.batch().prefix());
		VBox content = new VBox(Ui.SPACE_3, form,
				PromoParts.note("Mã sinh ngẫu nhiên, có kí tự kiểm tra ở cuối để bắt lỗi gõ nhầm. Ví dụ: " + example));
		FormDialog<VoucherCodesResult> dialog = FormDialog.create(owner, "Sinh mã cho đợt " + id,
				PromoStyles.apply(content), "Sinh mã", () -> {
			targets.clear();
			String problem = quantityProblem(quantity.getText());
			if (problem != null) {
				form.invalid(quantity, problem);
				return null;
			}
			int count = Formats.parseInt(quantity.getText().trim());
			return () -> {
				try {
					return api.generateVoucherCodes(id, count);
				} catch (RuntimeException e) {
					throw targets.mark(e);
				}
			};
		});
		return FitDialog.show(dialog);
	}

	// ---------------------------------------------------------------- nhập mã

	/** Hộp thoại nhập mã: tải file mẫu, chọn file, xem lỗi từng dòng (cả lỗi server trả về), nhập cả file. */
	static Optional<VoucherCodesResult> importCodes(Node owner, OmegaBookApi api, VoucherBatchDetailDto detail) {
		return new Importer(owner, api, detail).open();
	}

	private static final class Importer {

		private final Node owner;
		private final OmegaBookApi api;
		private final String id;
		private final Button template = Ui.button("Tải file mẫu", Icons.EXPORT);
		private final Button choose = Ui.button("Chọn file…", Icons.ADD);
		private final Label fileLabel = Ui.label("Chưa chọn file", "text-muted");
		private final Label summary = new Label();
		private final ObservableList<String> problems = FXCollections.observableArrayList();
		private final ListView<String> problemList = new ListView<>(problems);
		private VoucherTemplate.Parsed parsed;
		private Path file;
		private FormDialog<VoucherCodesResult> form;

		Importer(Node owner, OmegaBookApi api, VoucherBatchDetailDto detail) {
			this.owner = owner;
			this.api = api;
			this.id = detail.batch().batchId();
		}

		Optional<VoucherCodesResult> open() {
			template.setId("import-template");
			choose.setId("import-choose");
			fileLabel.setId("import-file");
			summary.setId("import-summary");
			summary.setWrapText(true);
			problemList.setId("import-problems");
			problemList.getStyleClass().add("promo-problems");
			Ui.show(false, summary, problemList);
			template.setOnAction(e -> saveTemplate());
			choose.setOnAction(e -> chooseFile());
			HBox buttons = new HBox(Ui.SPACE_2, choose, template);
			VBox content = new VBox(Ui.SPACE_3,
					PromoParts.callout(Icons.INFO, "Nhập mã của đối tác từ file Excel mẫu (một cột \""
							+ VoucherTemplate.HEADER + "\", mỗi dòng một mã, tối đa 10.000 mã). Có một mã sai thì không"
							+ " mã nào được nhập.", Tone.INFO),
					buttons, fileLabel, summary, problemList);
			content.setPrefWidth(560);
			form = FormDialog.create(owner, "Nhập mã vào đợt " + id, PromoStyles.apply(content), "Nhập mã",
					this::submit);
			return FitDialog.show(form);
		}

		private void saveTemplate() {
			Path target = PromoFiles.picker().saveExcel(template, "MauNhapMaVoucher.xlsx");
			if (target == null) {
				return;
			}
			Tasks.run(() -> VoucherTemplate.writeTemplate(target)).disable(template)
					.onSuccess(done -> Toasts.success("Đã lưu file mẫu " + target.getFileName()))
					.errorPrefix("Không lưu được file mẫu: ").start();
		}

		private void chooseFile() {
			Path chosen = PromoFiles.picker().openExcel(choose);
			if (chosen == null) {
				return;
			}
			Tasks.call(() -> VoucherTemplate.read(chosen)).disable(choose, template).onSuccess(result -> {
				file = chosen;
				parsed = result;
				fileLabel.setText("File: " + chosen.getFileName());
				if (result.ok()) {
					showSummary(Formats.number(result.lines().size()) + " mã hợp lệ, sẵn sàng nhập", false);
					problems.clear();
					Ui.show(false, problemList);
				} else {
					showProblems("File có lỗi, chưa nhập mã nào. Sửa các dòng sau rồi chọn lại file:",
							result.problems());
				}
			}).onError(error -> {
				parsed = null;
				file = null;
				fileLabel.setText("File: " + chosen.getFileName());
				showProblems("Không đọc được file: " + Toasts.message(error), List.of());
			}).start();
		}

		private void showSummary(String text, boolean error) {
			summary.setText(text);
			summary.getStyleClass().removeAll("ob-field-error", "text-success");
			summary.getStyleClass().add(error ? "ob-field-error" : "text-success");
			Ui.show(true, summary);
		}

		private void showProblems(String title, List<String> lines) {
			showSummary(title, true);
			problems.setAll(lines);
			Ui.show(!lines.isEmpty(), problemList);
		}

		private java.util.concurrent.Callable<VoucherCodesResult> submit() {
			if (parsed == null || file == null) {
				form.error("Hãy chọn file Excel chứa mã cần nhập");
				return null;
			}
			if (!parsed.ok()) {
				form.error("File có lỗi, sửa các dòng trong danh sách rồi chọn lại file");
				return null;
			}
			if (!Dialogs.confirm(choose, "Nhập mã voucher", "Nhập " + Formats.number(parsed.lines().size())
					+ " mã từ file " + file.getFileName() + " vào đợt " + id + "?", null, "Nhập mã")) {
				return null;
			}
			VoucherTemplate.Parsed sending = parsed;
			List<String> codes = sending.codes();
			return () -> {
				try {
					return api.importVoucherCodes(id, codes);
				} catch (RuntimeException e) {
					Map<String, String> errors = FieldTargets.serverErrors(e);
					if (!errors.isEmpty()) {
						List<String> lines = VoucherTemplate.serverProblems(sending, errors);
						Platform.runLater(() -> showProblems("Server không nhận file, các dòng lỗi:", lines));
					}
					throw e;
				}
			};
		}
	}

	// ---------------------------------------------------------------- huỷ mã

	/** Huỷ các mã đang chọn hoặc một khoảng mã (ví dụ khi mất một xấp phiếu); cần lí do. */
	static Optional<VoucherCodesResult> cancel(Node owner, OmegaBookApi api, VoucherBatchDetailDto detail,
			List<VoucherCodeDto> selected) {
		String id = detail.batch().batchId();
		ToggleGroup group = new ToggleGroup();
		RadioButton bySelection = new RadioButton("Các mã đang chọn trong bảng (" + selected.size() + " mã)");
		RadioButton byRange = new RadioButton("Khoảng mã theo thứ tự tạo (ví dụ khi mất một xấp phiếu)");
		bySelection.setId("cancel-selected");
		byRange.setId("cancel-range");
		bySelection.setToggleGroup(group);
		byRange.setToggleGroup(group);
		TextField from = new TextField();
		TextField to = new TextField();
		from.setId("cancel-from");
		to.setId("cancel-to");
		from.setPromptText("Mã đầu (in trên phiếu)");
		to.setPromptText("Mã cuối");
		prefillRange(selected, from, to);
		TextField reason = new TextField();
		reason.setId("cancel-reason");
		reason.setPromptText("Ví dụ: Mất xấp phiếu số 3");
		if (selected.isEmpty()) {
			bySelection.setDisable(true);
			byRange.setSelected(true);
		} else {
			bySelection.setSelected(true);
		}
		Form rangeForm = new Form(2);
		rangeForm.add("Từ mã", from);
		rangeForm.add("Đến mã", to);
		Form reasonForm = new Form(1);
		reasonForm.add("Lí do huỷ", reason).required();
		FieldTargets targets = new FieldTargets().field("fromCode", rangeForm, from).field("toCode", rangeForm, to)
				.field("reason", reasonForm, reason);
		from.disableProperty().bind(byRange.selectedProperty().not());
		to.disableProperty().bind(byRange.selectedProperty().not());
		VBox content = new VBox(Ui.SPACE_3,
				PromoParts.callout(Icons.WARNING, "Chỉ huỷ mã chưa phát hành hoặc đã phát hành mà chưa dùng. Mã đã huỷ"
						+ " không khôi phục được.", Tone.WARNING),
				bySelection, byRange, rangeForm, reasonForm);
		content.setPrefWidth(540);
		FormDialog<VoucherCodesResult> form = FormDialog.create(owner, "Huỷ mã của đợt " + id,
				PromoStyles.apply(content), "Huỷ mã", () -> {
					targets.clear();
					String why = reason.getText() == null ? "" : reason.getText().trim();
					if (why.isEmpty()) {
						reasonForm.invalid(reason, "Vui lòng nhập lí do huỷ");
						return null;
					}
					CancelCodesRequest request;
					String question;
					if (bySelection.isSelected()) {
						request = new CancelCodesRequest(selected.stream().map(VoucherCodeDto::codeId).toList(), null,
								null, why);
						question = "Huỷ " + selected.size() + " mã đang chọn?";
					} else {
						String a = text(from);
						String b = text(to);
						String problem = rangeProblem(a, b);
						if (problem != null) {
							rangeForm.invalid(a.isEmpty() || a.contains("*") ? from : to, problem);
							return null;
						}
						request = new CancelCodesRequest(null, a, b, why);
						question = "Huỷ các mã từ " + a + " đến " + b + "?";
					}
					if (!Dialogs.confirmDanger(content, "Huỷ mã", question, "Không khôi phục được.", "Huỷ mã")) {
						return null;
					}
					return () -> {
						try {
							return api.cancelVoucherCodes(id, request);
						} catch (RuntimeException e) {
							throw targets.mark(e);
						}
					};
				});
		return FitDialog.show(form);
	}

	/** Lỗi của khoảng mã: cần đủ mã đầu, mã cuối, đọc được đầy đủ (không phải mã bị che). */
	static String rangeProblem(String from, String to) {
		if (from.isEmpty() || to.isEmpty() || from.contains("*") || to.contains("*")) {
			return "Nhập đầy đủ mã đầu và mã cuối của khoảng (mã in trên phiếu)";
		}
		return null;
	}

	/** Mã đầu, mã cuối của khoảng: lấy từ các mã đang chọn nếu thấy được mã đầy đủ. */
	static void prefillRange(List<VoucherCodeDto> selected, TextField from, TextField to) {
		if (selected.isEmpty() || selected.get(0).masked()) {
			return;
		}
		from.setText(selected.get(0).code());
		to.setText(selected.get(selected.size() - 1).code());
	}

	static String text(TextField field) {
		return field.getText() == null ? "" : field.getText().trim();
	}

	/** "Đã huỷ 3 mã (bỏ qua 1 mã đã dùng hoặc đã huỷ)". */
	static String cancelled(VoucherCodesResult result) {
		return "Đã huỷ " + result.affected() + " mã"
				+ (result.skipped() > 0 ? " (bỏ qua " + result.skipped() + " mã đã dùng hoặc đã huỷ)" : "");
	}

	static String issued(VoucherCodesResult result) {
		return "Đã phát hành " + result.affected() + " mã"
				+ (result.skipped() > 0 ? " (bỏ qua " + result.skipped() + " mã không còn chưa phát hành)" : "");
	}
}
