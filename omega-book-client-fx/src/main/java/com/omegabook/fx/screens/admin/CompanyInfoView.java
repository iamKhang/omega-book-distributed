package com.omegabook.fx.screens.admin;

import java.util.List;
import java.util.Objects;

import com.omegabook.client.print.Letterhead;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.admin.CompanyInfoDto;
import com.omegabook.common.dto.admin.CompanyInfoRequest;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.catalog.Inputs;
import com.omegabook.fx.screens.catalog.ServerErrors;
import com.omegabook.fx.ui.Card;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Form;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Quản trị hệ thống › Thông tin doanh nghiệp (quyền {@link Permission#SYSTEM_SETTINGS}): tên, khẩu hiệu, mã số thuế,
 * địa chỉ trụ sở, hotline, website, lời chào cuối hoá đơn. In trên hoá đơn, phiếu đổi trả, phiếu kết ca, kết toán ngày
 * và phiếu voucher; bên phải là bản xem trước đầu, cuối hoá đơn cập nhật theo từng phím gõ.
 */
public final class CompanyInfoView extends BorderPane {

	static final String TAX_CODE = "\\d{10}(-\\d{3})?|\\d{12}";
	static final String HOTLINE = "[0-9 .+()-]{4,20}";
	static final String WEBSITE = "(https?://)?[A-Za-z0-9.-]+\\.[A-Za-z]{2,}(/\\S*)?";

	private final Form form = new Form(2);
	private final TextField name = field("company-name", "Ví dụ: Omega Book");
	private final TextField slogan = field("company-slogan", "Ví dụ: Hãy xem sách như là một loại Vitamin");
	private final TextField taxCode = field("company-tax-code", "10 hoặc 12 chữ số");
	private final TextField address = field("company-address", "Địa chỉ trụ sở");
	private final TextField hotline = field("company-hotline", "Ví dụ: 1800 0000");
	private final TextField website = field("company-website", "Ví dụ: omegabook.vn");
	private final TextField footer = field("company-footer", "Ví dụ: Cảm ơn quý khách. Hẹn gặp lại");
	private final ServerErrors serverErrors;
	private final VBox preview = new VBox(Ui.SPACE_1);
	private final Button save = Ui.primary("Lưu thông tin", Icons.SAVE);
	private final Button discard = Ui.button("Bỏ thay đổi", Icons.REFRESH);
	private final Label status = Ui.label("", "ob-note");
	private final BooleanProperty busy = new SimpleBooleanProperty(true);
	private final boolean canEdit = ClientContext.can(Permission.SYSTEM_SETTINGS);
	private CompanyInfoDto saved;

	public CompanyInfoView() {
		AdminStyles.apply(this);
		setId("company-info-view");
		getStyleClass().add("ob-page");

		VBox titles = new VBox(2, Ui.label("Thông tin doanh nghiệp", "ob-page-title"),
				Ui.label("In trên hoá đơn, phiếu đổi trả, phiếu quỹ và phiếu voucher", "ob-page-subtitle"));
		HBox header = new HBox(Ui.SPACE_2, titles);
		header.setAlignment(Pos.CENTER_LEFT);
		header.getStyleClass().add("ob-page-header");

		form.add("Tên doanh nghiệp", name).required().check(() -> max(name, 100, "Tên doanh nghiệp"))
				.hint("In hoa ở đầu mọi phiếu");
		form.add("Khẩu hiệu", slogan).check(() -> max(slogan, 150, "Khẩu hiệu")).hint("Dòng nghiêng dưới tên");
		form.add("Mã số thuế", taxCode).check(() -> pattern(taxCode, TAX_CODE,
				"Mã số thuế gồm 10, 12 chữ số hoặc dạng 10 chữ số-3 chữ số"));
		form.add("Hotline", hotline).check(() -> pattern(hotline, HOTLINE,
				"Hotline chỉ gồm chữ số, dấu cách, dấu chấm, gạch nối (4-20 kí tự)"))
				.hint("Dòng \"Tổng đài góp ý/khiếu nại\" cuối phiếu");
		form.add("Địa chỉ trụ sở", address, 2).check(() -> max(address, 255, "Địa chỉ"))
				.hint("In trên hoá đơn khi cửa hàng bán chưa có địa chỉ");
		form.add("Website", website).check(() -> pattern(website, WEBSITE, "Website không hợp lệ, ví dụ omegabook.vn"));
		form.add("Lời chào cuối hoá đơn", footer).check(() -> max(footer, 200, "Lời chào"));
		serverErrors = new ServerErrors().field("name", form, name).field("slogan", form, slogan)
				.field("taxCode", form, taxCode).field("address", form, address).field("hotline", form, hotline)
				.field("website", form, website).field("receiptFooter", form, footer);
		for (TextField input : inputs()) {
			input.setEditable(canEdit);
			input.disableProperty().bind(busy);
			input.textProperty().addListener((obs, old, text) -> refresh());
		}

		save.setId("company-save");
		discard.setId("company-discard");
		status.setId("company-status");
		save.setOnAction(e -> save());
		discard.setOnAction(e -> show(saved));
		save.disableProperty().bind(busy);
		discard.disableProperty().bind(busy);
		Ui.show(canEdit, save, discard);
		HBox bar = new HBox(Ui.SPACE_2, status, Ui.spacer(), discard, save);
		bar.setAlignment(Pos.CENTER_LEFT);
		Card formCard = new Card("Thông tin in trên phiếu");
		formCard.body(new VBox(Ui.SPACE_4, form, bar));

		preview.setId("company-preview");
		preview.getStyleClass().add("ob-receipt-preview");
		preview.setAlignment(Pos.TOP_CENTER);
		Card previewCard = new Card("Xem trước hoá đơn", "Tên, địa chỉ, điện thoại cửa hàng lấy theo cửa hàng bán");
		previewCard.body(preview);
		previewCard.setPrefWidth(360);
		previewCard.setMinWidth(320);

		HBox content = new HBox(Ui.SPACE_4, formCard, previewCard);
		HBox.setHgrow(formCard, Priority.ALWAYS);
		ScrollPane scroll = new ScrollPane(content);
		scroll.setFitToWidth(true);
		scroll.getStyleClass().add("edge-to-edge");
		VBox page = new VBox(header, scroll);
		VBox.setVgrow(scroll, Priority.ALWAYS);
		setCenter(page);
		refresh();

		Tasks.call(() -> ClientContext.api().company()).busy(busy).onSuccess(this::show).onError(error -> {
			setCenter(new VBox(header, new EmptyState(Icons.OFFLINE, "Không tải được thông tin doanh nghiệp",
					Toasts.message(error))));
			Toasts.error("Không tải được thông tin doanh nghiệp: ", error);
		}).start();
	}

	private static TextField field(String id, String prompt) {
		TextField field = new TextField();
		field.setId(id);
		field.setPromptText(prompt);
		return field;
	}

	private List<TextField> inputs() {
		return List.of(name, slogan, taxCode, address, hotline, website, footer);
	}

	private static String max(TextInputControl input, int length, String label) {
		return input.getText().strip().length() > length ? label + " tối đa " + length + " kí tự" : null;
	}

	private static String pattern(TextInputControl input, String regex, String message) {
		String text = input.getText().strip();
		return text.isEmpty() || text.matches(regex) ? null : message;
	}

	private void show(CompanyInfoDto company) {
		saved = company == null ? CompanyInfoDto.DEFAULT : company;
		name.setText(text(saved.name()));
		slogan.setText(text(saved.slogan()));
		taxCode.setText(text(saved.taxCode()));
		address.setText(text(saved.address()));
		hotline.setText(text(saved.hotline()));
		website.setText(text(saved.website()));
		footer.setText(text(saved.receiptFooter()));
		form.clearErrors();
		refresh();
	}

	private static String text(String value) {
		return value == null ? "" : value;
	}

	/** Thông tin đang gõ (chưa lưu). */
	CompanyInfoDto edited() {
		return new CompanyInfoDto(Inputs.text(name.getText()), Inputs.textOrNull(slogan.getText()),
				Inputs.textOrNull(taxCode.getText()), Inputs.textOrNull(address.getText()),
				Inputs.textOrNull(hotline.getText()), Inputs.textOrNull(website.getText()),
				Inputs.textOrNull(footer.getText()));
	}

	private boolean dirty() {
		return saved != null && !Objects.equals(normalized(saved), edited());
	}

	private static CompanyInfoDto normalized(CompanyInfoDto c) {
		return new CompanyInfoDto(Inputs.text(c.name()), Inputs.textOrNull(c.slogan()), Inputs.textOrNull(c.taxCode()),
				Inputs.textOrNull(c.address()), Inputs.textOrNull(c.hotline()), Inputs.textOrNull(c.website()),
				Inputs.textOrNull(c.receiptFooter()));
	}

	/** Cập nhật bản xem trước và dòng trạng thái theo các ô đang gõ. */
	private void refresh() {
		Letterhead head = new Letterhead(edited());
		preview.getChildren().clear();
		line(head.heading(), "ob-receipt-heading", "preview-heading");
		line(head.slogan(), "ob-receipt-slogan", "preview-slogan");
		line(head.legalLine(), "ob-receipt-line", "preview-legal");
		line("Omega Book Nguyễn Văn Bảo", "ob-receipt-store", "preview-store");
		line("Địa chỉ cửa hàng (để trống thì in: " + (head.address() == null ? "không in" : head.address()) + ")",
				"ob-receipt-line", "preview-address");
		preview.getChildren().add(rule());
		line("HÓA ĐƠN THANH TOÁN", "ob-receipt-title", null);
		line("…", "ob-receipt-line", null);
		preview.getChildren().add(rule());
		line(head.hotlineLine(), "ob-receipt-strong", "preview-hotline");
		line("Lưu ý: " + head.name() + " chỉ xuất hóa đơn trong ngày…", "ob-receipt-note", "preview-note");
		line(head.footer(), "ob-receipt-line", "preview-footer");
		status.setText(busy.get() && saved == null ? "Đang tải…" : dirty() ? "Có thay đổi chưa lưu" : "Đã lưu");
	}

	private void line(String text, String style, String id) {
		if (text == null || text.isBlank()) {
			return;
		}
		Label label = Ui.label(text, style);
		label.setWrapText(true);
		label.setMaxWidth(Double.MAX_VALUE);
		label.setAlignment(Pos.CENTER);
		label.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
		if (id != null) {
			label.setId(id);
		}
		preview.getChildren().add(label);
	}

	private static javafx.scene.layout.Region rule() {
		javafx.scene.layout.Region rule = new javafx.scene.layout.Region();
		rule.getStyleClass().add("ob-receipt-rule");
		rule.setMaxWidth(Double.MAX_VALUE);
		return rule;
	}

	private void save() {
		if (busy.get() || !form.validate()) {
			return;
		}
		CompanyInfoDto value = edited();
		if (!dirty()) {
			Toasts.info("Không có thay đổi nào để lưu");
			return;
		}
		CompanyInfoRequest request = new CompanyInfoRequest(value.name(), value.slogan(), value.taxCode(),
				value.address(), value.hotline(), value.website(), value.receiptFooter());
		Tasks.call(() -> ClientContext.api().updateCompany(request)).busy(busy).onSuccess(result -> {
			ClientContext.updateCompany(result);
			show(result);
			Toasts.success("Đã lưu thông tin doanh nghiệp; phiếu in từ bây giờ dùng thông tin mới");
		}).onError(error -> {
			if (!serverErrors.apply(error)) {
				Toasts.error("Không lưu được thông tin doanh nghiệp: ", error);
			}
		}).onFinally(this::refresh).start();
	}
}
