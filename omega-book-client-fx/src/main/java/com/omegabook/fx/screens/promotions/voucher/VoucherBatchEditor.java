package com.omegabook.fx.screens.promotions.voucher;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.voucher.VoucherBatchDetailDto;
import com.omegabook.common.dto.voucher.VoucherBatchDto;
import com.omegabook.common.dto.voucher.VoucherBatchRequest;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.common.voucher.VoucherCodes;
import com.omegabook.fx.screens.promotions.FieldTargets;
import com.omegabook.fx.screens.promotions.FitDialog;
import com.omegabook.fx.screens.promotions.PromoParts;
import com.omegabook.fx.screens.promotions.PromoStyles;
import com.omegabook.fx.screens.promotions.StorePicker;
import com.omegabook.fx.screens.promotions.program.PromotionText;
import com.omegabook.fx.ui.DatePickers;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.MoneyField;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.Form;
import com.omegabook.fx.view.FormDialog;

import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Thêm, sửa đợt phát hành voucher (thay {@code VoucherBatchEditor} của Swing): các phần Thông tin, Mã, Mức giảm, Điều
 * kiện, Thời hạn, Nơi áp dụng; bên phải là phiếu xem trước (ví dụ mã, câu chính, hạn dùng) cập nhật khi gõ. Đợt đã kích
 * hoạt chỉ đổi tên, mô tả, ngày kết thúc; đợt đã có mã không đổi tiền tố. Lỗi hiện dưới từng ô, cả lỗi server.
 */
final class VoucherBatchEditor {

	private final OmegaBookApi api;
	private final VoucherBatchDetailDto editing;
	private final VoucherBatchStatus status;
	private final boolean limited;
	private final boolean prefixFrozen;

	private final Form infoForm = new Form(1);
	private final Form codeForm = new Form(1);
	private final Form discountForm = new Form(2);
	private final Form conditionForm = new Form(2);
	private final Form timeForm = new Form(3);
	private final TextField name = new TextField();
	private final TextArea description = new TextArea();
	private final TextField prefix = new TextField();
	private final Label prefixHint = new Label();
	private final ChoiceField<DiscountType> type = ChoiceField.ofEnum(null, DiscountType.PERCENT, DiscountType.PRICE);
	private final TextField discount = new TextField();
	private final MoneyField maxDiscount = new MoneyField();
	private final MoneyField minSubtotal = new MoneyField();
	private final ChoiceField<Boolean> audience = new ChoiceField<>(List.of(
			new Choice<>("Mọi khách (kể cả khách lẻ)", Boolean.FALSE), new Choice<>("Chỉ thành viên", Boolean.TRUE)));
	private final ChoiceField<CustomerRank> rank = ChoiceField.ofEnum(null, CustomerRank.values());
	private final CheckBox combine = new CheckBox("Dùng cùng khuyến mãi hoá đơn (voucher tính sau, trên phần còn lại)");
	private final CheckBox excludeDiscounted = new CheckBox("Không áp dụng cho hàng đang giảm giá");
	private final CheckBox customerBound = new CheckBox(
			"Mã gắn tên: phát hành cho từng thành viên, chỉ người đó dùng được");
	private final DatePicker start = DatePickers.create();
	private final DatePicker end = DatePickers.create();
	private final TextField validDays = new TextField();
	private final StorePicker stores;
	private final Label sampleCode = Ui.label("", "promo-preview-code");
	private final Label preview = Ui.label("", "promo-preview-text");
	private final VBox previewLines = new VBox(4);
	private final FieldTargets targets = new FieldTargets();
	private FormDialog<VoucherBatchDetailDto> form;

	private VoucherBatchEditor(OmegaBookApi api, VoucherBatchDetailDto editing, List<StoreDto> storeList) {
		this.api = api;
		this.editing = editing;
		this.status = editing == null ? null : editing.status();
		this.limited = VoucherRules.limited(editing == null ? null : editing.batch(), status);
		this.prefixFrozen = editing != null && editing.counts() != null && editing.counts().total() > 0;
		this.stores = new StorePicker(storeList, Permission.VOUCHER_MANAGE);
		build();
		if (editing == null) {
			type.select(DiscountType.PRICE);
			audience.select(Boolean.FALSE);
			rank.select(CustomerRank.NOTHING);
			start.setValue(LocalDate.now());
			end.setValue(LocalDate.now().plusDays(30));
			minSubtotal.setValue(0.0);
			stores.defaults();
		} else {
			fill(editing);
		}
		lock();
		updateType();
		updatePrefix();
		updatePreview();
	}

	private void build() {
		name.setId("voucher-name");
		name.setPromptText("Ví dụ: Tết 2026 tặng khách thân thiết");
		description.setId("voucher-description");
		description.setPrefRowCount(2);
		description.setWrapText(true);
		prefix.setId("voucher-prefix");
		prefix.setPromptText("Ví dụ: TET26");
		prefixHint.setId("voucher-prefix-hint");
		prefixHint.setWrapText(true);
		type.setId("voucher-type");
		discount.setId("voucher-discount");
		maxDiscount.setId("voucher-max");
		minSubtotal.setId("voucher-min");
		audience.setId("voucher-audience");
		rank.setId("voucher-rank");
		combine.setId("voucher-combine");
		excludeDiscounted.setId("voucher-exclude");
		customerBound.setId("voucher-bound");
		start.setId("voucher-start");
		end.setId("voucher-end");
		validDays.setId("voucher-days");
		validDays.setPromptText("Ví dụ: 30");
		preview.setId("voucher-preview");
		preview.setWrapText(true);
		previewLines.setId("voucher-preview-lines");
		sampleCode.setId("voucher-sample");
		for (CheckBox box : List.of(combine, excludeDiscounted, customerBound)) {
			box.setWrapText(true);
		}

		infoForm.add("Tên đợt", name).required();
		infoForm.add("Mô tả", description).hint("In lên phiếu voucher");
		codeForm.add("Tiền tố của mã", prefix).hint("Tối đa 6 kí tự; để trống: mã chỉ có phần ngẫu nhiên");
		discountForm.add("Cách giảm", type);
		discountForm.add("Mức giảm", discount).required();
		discountForm.add("Giảm tối đa", maxDiscount).hint("Chỉ với giảm %; để trống: không giới hạn");
		discountForm.add("Đơn tối thiểu", minSubtotal);
		conditionForm.add("Đối tượng", audience);
		conditionForm.add("Hạng thành viên tối thiểu", rank);
		timeForm.add("Từ ngày", start);
		timeForm.add("Đến ngày", end);
		timeForm.add("Số ngày dùng", validDays).hint("Kể từ ngày phát hành");

		targets.field("name", infoForm, name).field("description", infoForm, description)
				.field("prefix", codeForm, prefix).field("discountType", discountForm, type)
				.field("discount", discountForm, discount).field("maxDiscount", discountForm, maxDiscount)
				.field("minSubtotal", discountForm, minSubtotal).field("startDate", timeForm, start)
				.field("endDate", timeForm, end).field("validDays", timeForm, validDays)
				.label("storeIds", stores.error());

		type.valueProperty().addListener((obs, old, now) -> {
			updateType();
			updatePreview();
		});
		audience.valueProperty().addListener((obs, old, now) -> {
			updateType();
			updatePreview();
		});
		prefix.textProperty().addListener((obs, old, now) -> {
			updatePrefix();
			updatePreview();
		});
		for (javafx.beans.Observable source : List.of(name.textProperty(), discount.textProperty(),
				maxDiscount.textProperty(), minSubtotal.textProperty(), rank.valueProperty(),
				combine.selectedProperty(), excludeDiscounted.selectedProperty(), customerBound.selectedProperty(),
				start.valueProperty(), end.valueProperty(), validDays.textProperty())) {
			source.addListener(o -> updatePreview());
		}
		stores.setOnChange(this::updatePreview);
	}

	private Node content() {
		VBox left = new VBox(Ui.SPACE_4);
		if (limited) {
			left.getChildren().add(PromoParts.callout(Icons.WARNING, "Đợt đã kích hoạt: chỉ sửa được tên, mô tả và ngày"
					+ " kết thúc. Muốn đổi mức giảm, điều kiện, cửa hàng... hãy dừng đợt rồi tạo đợt mới.",
					Tone.WARNING));
		}
		HBox prefixRow = new HBox(Ui.SPACE_3, codeForm);
		HBox.setHgrow(codeForm, Priority.ALWAYS);
		left.getChildren().addAll(PromoParts.section("Thông tin", infoForm),
				PromoParts.section("Mã voucher", prefixRow, prefixHint),
				PromoParts.section("Mức giảm", discountForm),
				PromoParts.section("Điều kiện", conditionForm, combine, excludeDiscounted, customerBound,
						PromoParts.note("Tắt \"Dùng cùng\" (mặc định): voucher thay khuyến mãi hoá đơn, hoá đơn dùng mã"
								+ " thì không có khuyến mãi hoá đơn.")),
				PromoParts.section("Thời hạn", timeForm, PromoParts.note("Để trống số ngày dùng: mã dùng tới ngày kết"
						+ " thúc của đợt. Có cả hai thì lấy hạn sớm hơn.")),
				PromoParts.section("Nơi áp dụng", stores.node()));
		left.setPrefWidth(560);

		VBox ticket = new VBox(Ui.SPACE_2, Ui.label("PHIẾU VOUCHER", "promo-preview-label"), sampleCode, preview,
				previewLines);
		ticket.getStyleClass().add("promo-preview");
		VBox right = new VBox(Ui.SPACE_4, ticket,
				PromoParts.note("Sau khi lưu nháp: sinh hoặc nhập mã, rồi kích hoạt đợt để phát hành mã cho khách."));
		right.setPrefWidth(360);
		HBox.setHgrow(right, Priority.ALWAYS);
		HBox body = new HBox(Ui.SPACE_6, left, right);
		body.getStyleClass().add("promo-editor");
		ScrollPane scroll = new ScrollPane(body);
		scroll.setFitToWidth(true);
		scroll.getStyleClass().add("ob-scroll");
		scroll.setPrefViewportHeight(600);
		scroll.setPrefViewportWidth(980);
		return PromoStyles.apply(new VBox(scroll));
	}

	private void fill(VoucherBatchDetailDto detail) {
		VoucherBatchDto b = detail.batch();
		name.setText(b.name());
		description.setText(Formats.text(detail.description()));
		prefix.setText(Formats.text(b.prefix()));
		type.select(b.discountType());
		discount.setText(b.discountType() == DiscountType.PERCENT ? PromotionText.number(b.discount())
				: Formats.plainMoney(b.discount()));
		maxDiscount.setValue(b.maxDiscount());
		minSubtotal.setValue(b.minSubtotal());
		audience.select(b.membersOnly());
		rank.select(b.minimumRank() == null ? CustomerRank.NOTHING : b.minimumRank());
		combine.setSelected(b.combineWithOrderPromotion());
		excludeDiscounted.setSelected(b.excludeDiscountedItems());
		customerBound.setSelected(b.customerBound());
		start.setValue(b.startDate());
		end.setValue(b.endDate());
		validDays.setText(b.validDays() == null ? "" : String.valueOf(b.validDays()));
		stores.select(detail.allStores(), detail.stores());
	}

	private void lock() {
		if (prefixFrozen || limited) {
			prefix.setDisable(true);
		}
		if (!limited) {
			return;
		}
		for (Node node : List.of(type, discount, maxDiscount, minSubtotal, audience, rank, combine, excludeDiscounted,
				customerBound, start, validDays)) {
			node.setDisable(true);
		}
		stores.lock();
	}

	private void updateType() {
		boolean percent = type.selectedValue() == DiscountType.PERCENT;
		discountForm.fields().get(1).hint(percent ? "% tiền hàng được giảm" : "đồng trên hoá đơn");
		discount.setPromptText(percent ? "10" : "50.000");
		maxDiscount.setDisable(limited || !percent);
		if (!percent && !maxDiscount.getText().isEmpty()) {
			maxDiscount.setValue(null);
		}
		rank.setDisable(limited || !Boolean.TRUE.equals(audience.selectedValue()));
	}

	private void updatePrefix() {
		String problem = VoucherCodes.prefixProblem(prefix.getText());
		prefixHint.setText(VoucherRules.prefixHint(prefix.getText())
				+ (prefixFrozen ? " (đợt đã có mã, không đổi được tiền tố)" : ""));
		prefixHint.getStyleClass().removeAll("promo-note", "ob-field-error");
		prefixHint.getStyleClass().add(problem == null ? "promo-note" : "ob-field-error");
	}

	private VoucherRules.Input input() {
		DatePickers.commit(start);
		DatePickers.commit(end);
		return inputNow();
	}

	private VoucherRules.Input inputNow() {
		return new VoucherRules.Input(name.getText(), description.getText(), prefix.getText(), type.selectedValue(),
				discount.getText(), maxDiscount.getText(), minSubtotal.getText(),
				Boolean.TRUE.equals(audience.selectedValue()), rank.selectedValue(), combine.isSelected(),
				excludeDiscounted.isSelected(), customerBound.isSelected(), start.getValue(), end.getValue(),
				validDays.getText(), stores.allStores(), stores.selectedIds());
	}

	private void updatePreview() {
		if (stores == null) {
			return;
		}
		VoucherBatchDto draft = limited ? withName(editing.batch(), name.getText(), end.getValue())
				: VoucherRules.draft(inputNow());
		String code = VoucherCodes.prefixProblem(draft.prefix()) == null ? VoucherRules.example(draft.prefix())
				: "—";
		sampleCode.setText(code);
		preview.setText(VoucherPreview.headline(draft, stores.allStores(), stores.selectedNames()));
		previewLines.getChildren().clear();
		for (String line : VoucherPreview.details(draft)) {
			Label label = Ui.label("• " + line, "promo-preview-sub");
			label.setWrapText(true);
			previewLines.getChildren().add(label);
		}
	}

	private static VoucherBatchDto withName(VoucherBatchDto b, String name, LocalDate end) {
		return new VoucherBatchDto(b.batchId(), name, b.prefix(), b.discountType(), b.discount(), b.maxDiscount(),
				b.minSubtotal(), b.membersOnly(), b.minimumRank(), b.combineWithOrderPromotion(),
				b.excludeDiscountedItems(), b.customerBound(), b.startDate(), end, b.validDays());
	}

	private Callable<VoucherBatchDetailDto> submit() {
		targets.clear();
		VoucherRules.Input in = input();
		VoucherBatchDto old = editing == null ? null : editing.batch();
		Map<String, String> errors = VoucherRules.validate(in, old, status, prefixFrozen, LocalDate.now());
		if (!errors.isEmpty()) {
			Map<String, String> unplaced = targets.show(errors);
			if (!unplaced.isEmpty()) {
				form.error(String.join("\n", unplaced.values()));
			}
			return null;
		}
		List<String> oldStores = editing == null || editing.allStores() ? List.of()
				: editing.stores().stream().map(StoreDto::storeId).toList();
		VoucherBatchRequest request = VoucherRules.request(in, old, status, prefixFrozen, oldStores);
		String id = old == null ? null : old.batchId();
		return () -> {
			try {
				return id == null ? api.createVoucherBatch(request) : api.updateVoucherBatch(id, request);
			} catch (RuntimeException e) {
				throw targets.mark(e);
			}
		};
	}

	/** Mở hộp thoại; đợt đã lưu, rỗng nếu đóng. */
	static Optional<VoucherBatchDetailDto> open(Node owner, OmegaBookApi api, VoucherBatchDetailDto existing,
			List<StoreDto> stores) {
		VoucherBatchEditor editor = new VoucherBatchEditor(api, existing, stores);
		String title = existing == null ? "Thêm đợt phát hành voucher" : "Sửa đợt " + existing.batch().batchId();
		editor.form = FormDialog.create(owner, title, editor.content(), existing == null ? "Lưu nháp" : "Lưu",
				editor::submit);
		return FitDialog.show(editor.form);
	}
}
