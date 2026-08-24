package com.omegabook.fx.screens.promotions.program;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.catalog.PromotionDto;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.promotion.PromotionDetailDto;
import com.omegabook.common.dto.promotion.PromotionProductDto;
import com.omegabook.common.dto.promotion.PromotionRequest;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.promotions.FieldTargets;
import com.omegabook.fx.screens.promotions.FitDialog;
import com.omegabook.fx.screens.promotions.PromoParts;
import com.omegabook.fx.screens.promotions.PromoStyles;
import com.omegabook.fx.screens.promotions.StorePicker;
import com.omegabook.fx.ui.DatePickers;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.MoneyField;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.Form;
import com.omegabook.fx.view.FormDialog;

import atlantafx.base.theme.Styles;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Thêm, sửa chương trình khuyến mãi (thay {@code PromotionEditor} của Swing): các phần Thông tin, Mức giảm, Điều kiện
 * (khuyến mãi hoá đơn), Thời gian, Nơi áp dụng, Sản phẩm (khuyến mãi sản phẩm); bên phải là khung xem trước viết thành
 * câu những gì chương trình sẽ làm, cập nhật ngay khi gõ. Chương trình đang diễn ra chỉ sửa được tên, mô tả, ngày kết
 * thúc và "cho đổi trả" (các ô khác bị khoá; server kiểm tra lại). Lỗi hiện dưới từng ô, cả lỗi server trả về.
 */
final class PromotionEditor {

	/** Một dòng sản phẩm của chương trình. */
	record ProductRow(String productId, String name, double price) {
	}

	private final OmegaBookApi api;
	private final PromotionKind kind;
	private final PromotionDetailDto editing;
	private final boolean limited;

	private final Form infoForm = new Form(1);
	private final Form discountForm = new Form(2);
	private final Form conditionForm = new Form(2);
	private final Form timeForm = new Form(2);
	private final Form productForm = new Form(1);
	private final TextField name = new TextField();
	private final TextArea description = new TextArea();
	private final ChoiceField<DiscountType> type;
	private final TextField discount = new TextField();
	private final MoneyField maxDiscount = new MoneyField();
	private final MoneyField minSubtotal = new MoneyField();
	private final ChoiceField<Boolean> audience = new ChoiceField<>(List.of(
			new Choice<>("Mọi khách (kể cả khách lẻ)", Boolean.FALSE), new Choice<>("Chỉ thành viên", Boolean.TRUE)));
	private final ChoiceField<CustomerRank> rank = ChoiceField.ofEnum(null, CustomerRank.values());
	private final CheckBox excludeDiscounted = new CheckBox("Không áp dụng cho hàng đang giảm giá");
	private final CheckBox allowReturns = new CheckBox("Cho đổi trả hàng mua theo chương trình này");
	private final DatePicker start = DatePickers.create();
	private final DatePicker end = DatePickers.create();
	private final StorePicker stores;
	private final TextField productCode = new TextField();
	private final Button addProduct = Ui.button("Thêm", Icons.ADD);
	private final Button addFiltered = Ui.button("Thêm theo bộ lọc…", Icons.FILTER);
	private final Button removeProducts = Ui.button("Bỏ dòng chọn", Icons.CLOSE);
	private final Button clearProducts = Ui.button("Bỏ hết", Icons.DELETE);
	private final Label productCount = Ui.label("", "text-muted");
	private final Label productError = new Label();
	private final ObservableList<ProductRow> products = FXCollections.observableArrayList();
	private final TableView<ProductRow> productTable = new TableView<>(products);
	private final Label preview = Ui.label("", "promo-preview-text");
	private final VBox previewLines = new VBox(4);
	private final FieldTargets targets = new FieldTargets();
	private FormDialog<PromotionDetailDto> form;

	private PromotionEditor(OmegaBookApi api, PromotionKind kind, PromotionDetailDto editing, List<StoreDto> stores) {
		this.api = api;
		this.kind = kind;
		this.editing = editing;
		this.limited = editing != null && !editing.status().fullyEditable();
		this.type = kind == PromotionKind.PRODUCT
				? ChoiceField.ofEnum(null, DiscountType.PERCENT, DiscountType.PRICE, DiscountType.FIXED_PRICE)
				: ChoiceField.ofEnum(null, DiscountType.PERCENT, DiscountType.PRICE);
		this.stores = new StorePicker(stores, Permission.PROMOTION_MANAGE);
		build();
		if (editing == null) {
			start.setValue(LocalDate.now());
			end.setValue(LocalDate.now().plusDays(7));
			minSubtotal.setValue(0.0);
			this.stores.defaults();
		} else {
			fill(editing);
		}
		if (limited) {
			lock();
		}
		updateType();
		updatePreview();
	}

	private void build() {
		name.setId("promo-name");
		name.setPromptText("Ví dụ: Tuần lễ sách thiếu nhi");
		description.setId("promo-description");
		description.setPrefRowCount(2);
		description.setWrapText(true);
		type.setId("promo-type");
		discount.setId("promo-discount");
		maxDiscount.setId("promo-max");
		minSubtotal.setId("promo-min");
		audience.setId("promo-audience");
		rank.setId("promo-rank");
		excludeDiscounted.setId("promo-exclude");
		allowReturns.setId("promo-returns");
		start.setId("promo-start");
		end.setId("promo-end");
		productCode.setId("promo-product-code");
		productCode.setPromptText("Mã sản phẩm, ISBN hoặc mã vạch rồi Enter");
		addProduct.setId("promo-product-add");
		addFiltered.setId("promo-product-filter");
		removeProducts.setId("promo-product-remove");
		clearProducts.setId("promo-product-clear");
		productCount.setId("promo-product-count");
		productError.setId("promo-product-error");
		preview.setId("promo-preview");
		preview.setWrapText(true);
		previewLines.setId("promo-preview-lines");

		infoForm.add("Tên chương trình", name).required();
		infoForm.add("Mô tả", description);
		discountForm.add("Cách giảm", type);
		discountForm.add("Mức giảm", discount).required();
		if (kind == PromotionKind.ORDER) {
			conditionForm.add("Giảm tối đa", maxDiscount).hint("Để trống: không giới hạn");
			conditionForm.add("Đơn tối thiểu", minSubtotal).hint("Tính trên tổng sau giảm giá sản phẩm");
			conditionForm.add("Đối tượng", audience);
			conditionForm.add("Hạng thành viên tối thiểu", rank);
		}
		timeForm.add("Từ ngày", start);
		timeForm.add("Đến ngày", end).hint("Tính cả hai ngày");
		productForm.add("Thêm sản phẩm", productCode);

		targets.field("name", infoForm, name).field("description", infoForm, description)
				.field("discountType", discountForm, type).field("discount", discountForm, discount)
				.field("startedDate", timeForm, start).field("endedDate", timeForm, end)
				.field("productCode", productForm, productCode).label("storeIds", stores.error())
				.label("productIds", productError);
		if (kind == PromotionKind.ORDER) {
			targets.field("maxDiscount", conditionForm, maxDiscount).field("minSubtotal", conditionForm, minSubtotal);
		}

		excludeDiscounted.setWrapText(true);
		allowReturns.setWrapText(true);
		productTable.setId("promo-products");
		productTable.getStyleClass().addAll("ob-table", Styles.STRIPED, Styles.BORDERED);
		productTable.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
		productTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		productTable.getColumns().setAll(List.of(Columns.text("Mã sản phẩm", ProductRow::productId, 120),
				Columns.text("Tên sản phẩm", ProductRow::name, 260), Columns.money("Giá bán", ProductRow::price, 110)));
		productTable.setPlaceholder(Ui.label("Chưa có sản phẩm nào", "text-muted"));
		productTable.setPrefHeight(260);

		type.valueProperty().addListener((obs, old, now) -> {
			updateType();
			updatePreview();
		});
		audience.valueProperty().addListener((obs, old, now) -> {
			updateType();
			updatePreview();
		});
		for (javafx.beans.Observable source : List.of(name.textProperty(), discount.textProperty(),
				maxDiscount.textProperty(), minSubtotal.textProperty(), rank.valueProperty(),
				excludeDiscounted.selectedProperty(), allowReturns.selectedProperty(), start.valueProperty(),
				end.valueProperty())) {
			source.addListener(o -> updatePreview());
		}
		stores.setOnChange(this::updatePreview);
		products.addListener((javafx.collections.ListChangeListener<ProductRow>) c -> updateProducts());
		productCode.setOnAction(e -> addByCode());
		addProduct.setOnAction(e -> addByCode());
		addFiltered.setOnAction(e -> addByFilter());
		removeProducts.setOnAction(
				e -> products.removeAll(List.copyOf(productTable.getSelectionModel().getSelectedItems())));
		clearProducts.setOnAction(e -> products.clear());
		updateProducts();
	}

	private Node content() {
		VBox left = new VBox(Ui.SPACE_4);
		if (limited) {
			left.getChildren().add(PromoParts.callout(Icons.WARNING, "Chương trình đang diễn ra: chỉ sửa được tên, mô tả,"
					+ " ngày kết thúc" + (kind == PromotionKind.PRODUCT ? ", cho đổi trả" : "")
					+ ". Muốn đổi mức giảm, sản phẩm, cửa hàng... hãy dừng chương trình rồi tạo chương trình mới.",
					Tone.WARNING));
		}
		left.getChildren().addAll(PromoParts.section("Thông tin", infoForm),
				PromoParts.section("Mức giảm", discountForm));
		if (kind == PromotionKind.ORDER) {
			left.getChildren().add(PromoParts.section("Điều kiện", conditionForm, excludeDiscounted,
					PromoParts.note("Bật thì hàng đang hưởng khuyến mãi sản phẩm không tính vào đơn tối thiểu và"
							+ " không được giảm thêm.")));
		} else {
			left.getChildren().add(PromoParts.section("Đổi trả", allowReturns,
					PromoParts.note("Mặc định hàng khuyến mãi không đổi trả (chỉ đổi hàng lỗi 1-1).")));
		}
		left.getChildren().addAll(PromoParts.section("Thời gian", timeForm),
				PromoParts.section("Nơi áp dụng", stores.node()));
		left.setPrefWidth(520);

		VBox previewCard = new VBox(Ui.SPACE_2, Ui.label("XEM TRƯỚC", "promo-preview-label"), preview, previewLines);
		previewCard.getStyleClass().add("promo-preview");
		VBox right = new VBox(Ui.SPACE_4, previewCard);
		if (kind == PromotionKind.PRODUCT) {
			HBox codeRow = new HBox(Ui.SPACE_2, productForm, addProduct);
			codeRow.setAlignment(javafx.geometry.Pos.BOTTOM_LEFT);
			HBox.setHgrow(productForm, Priority.ALWAYS);
			HBox tools = new HBox(Ui.SPACE_2, addFiltered, removeProducts, clearProducts, Ui.spacer(), productCount);
			tools.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
			VBox.setVgrow(productTable, Priority.ALWAYS);
			right.getChildren().add(PromoParts.section("Sản phẩm áp dụng", codeRow, tools, productTable, productError,
					PromoParts.note("Lưu thành danh sách cố định: sản phẩm tạo sau không tự vào chương trình.")));
		}
		right.setPrefWidth(kind == PromotionKind.PRODUCT ? 520 : 380);
		HBox.setHgrow(right, Priority.ALWAYS);
		HBox body = new HBox(Ui.SPACE_6, left, right);
		body.getStyleClass().add("promo-editor");
		ScrollPane scroll = new ScrollPane(body);
		scroll.setFitToWidth(true);
		scroll.getStyleClass().add("ob-scroll");
		scroll.setPrefViewportHeight(600);
		scroll.setPrefViewportWidth(kind == PromotionKind.PRODUCT ? 1080 : 940);
		VBox root = new VBox(scroll);
		return PromoStyles.apply(root);
	}

	private void fill(PromotionDetailDto detail) {
		PromotionDto p = detail.promotion();
		name.setText(p.name());
		description.setText(Formats.text(detail.description()));
		type.select(p.discountType());
		discount.setText(p.discountType() == DiscountType.PERCENT ? PromotionText.number(p.discount())
				: Formats.plainMoney(p.discount()));
		maxDiscount.setValue(p.maxDiscount());
		minSubtotal.setValue(p.minSubtotal());
		audience.select(p.membersOnly());
		rank.select(p.minimumRank() == null ? CustomerRank.NOTHING : p.minimumRank());
		excludeDiscounted.setSelected(p.excludeDiscountedItems());
		allowReturns.setSelected(p.allowReturns());
		start.setValue(p.startedDate());
		end.setValue(p.endedDate());
		stores.select(detail.allStores(), detail.stores());
		for (PromotionProductDto product : detail.products()) {
			products.add(new ProductRow(product.productId(), product.name(), product.price()));
		}
	}

	private void lock() {
		for (Node node : List.of(type, discount, maxDiscount, minSubtotal, audience, rank, excludeDiscounted, start,
				productCode, addProduct, addFiltered, removeProducts, clearProducts)) {
			node.setDisable(true);
		}
		stores.lock();
	}

	private void updateType() {
		boolean percent = type.selectedValue() == DiscountType.PERCENT;
		DiscountType current = type.selectedValue();
		String unit = current == null ? "" : switch (current) {
		case PERCENT -> "% giá bán";
		case PRICE -> kind == PromotionKind.PRODUCT ? "đồng trên mỗi sản phẩm" : "đồng trên hoá đơn";
		case FIXED_PRICE -> "đồng: giá bán sau giảm; sản phẩm rẻ hơn giữ giá cũ";
		};
		discountForm.fields().get(1).hint(unit);
		discount.setPromptText(percent ? "10" : "20.000");
		maxDiscount.setDisable(limited || !percent);
		if (!percent && !maxDiscount.getText().isEmpty()) {
			maxDiscount.setValue(null);
		}
		rank.setDisable(limited || !Boolean.TRUE.equals(audience.selectedValue()));
	}

	private void updateProducts() {
		productCount.setText(Formats.number(products.size()) + " sản phẩm");
		updatePreview();
	}

	private PromotionRules.Input input() {
		DatePickers.commit(start);
		DatePickers.commit(end);
		return inputNow();
	}

	/** Đọc biểu mẫu mà không đụng tới ô ngày đang gõ (dùng khi cập nhật xem trước). */
	private PromotionRules.Input inputNow() {
		List<String> ids = products.stream().map(ProductRow::productId).toList();
		return new PromotionRules.Input(kind, name.getText(), description.getText(), type.selectedValue(),
				discount.getText(), maxDiscount.getText(), minSubtotal.getText(),
				Boolean.TRUE.equals(audience.selectedValue()), rank.selectedValue(), excludeDiscounted.isSelected(),
				allowReturns.isSelected(), start.getValue(), end.getValue(), stores.allStores(), stores.selectedIds(),
				ids);
	}

	private void updatePreview() {
		if (type == null || stores == null) {
			return;
		}
		PromotionText.Draft draft = PromotionRules.draft(inputNow(), stores.selectedNames());
		preview.setText(PromotionText.headline(draft));
		previewLines.getChildren().clear();
		for (String line : PromotionText.details(draft)) {
			Label label = Ui.label("• " + line, "promo-preview-sub");
			label.setWrapText(true);
			previewLines.getChildren().add(label);
		}
	}

	// ---------------------------------------------------------------- sản phẩm

	private void addByCode() {
		String code = productCode.getText() == null ? "" : productCode.getText().trim();
		if (code.isEmpty() || limited || Tasks.isLocked(addProduct)) {
			return;
		}
		productForm.clearErrors();
		if (contains(code)) {
			productForm.invalid(productCode, "Sản phẩm " + code + " đã có trong danh sách");
			return;
		}
		Tasks.call(() -> api.productByCode(code)).disable(addProduct, productCode).onSuccess(product -> {
			if (contains(product.productId())) {
				productForm.invalid(productCode, "Sản phẩm " + product.productId() + " đã có trong danh sách");
				return;
			}
			productCode.clear();
			add(List.of(product));
			productCode.requestFocus();
		}).onError(error -> productForm.invalid(productCode, Toasts.message(error))).start();
	}

	private void addByFilter() {
		ProductFilterDialog.open(productTable, api).ifPresent(found -> {
			if (found.isEmpty()) {
				Toasts.info("Không có sản phẩm nào khớp bộ lọc");
			} else {
				add(found);
			}
		});
	}

	private boolean contains(String productId) {
		return products.stream().anyMatch(row -> row.productId().equalsIgnoreCase(productId));
	}

	private void add(List<ProductDto> found) {
		List<ProductRow> rows = new ArrayList<>();
		for (ProductDto product : found) {
			if (!contains(product.productId())
					&& rows.stream().noneMatch(r -> r.productId().equals(product.productId()))) {
				rows.add(new ProductRow(product.productId(), product.name(), product.price()));
			}
		}
		products.addAll(rows);
		Toasts.info("Đã thêm " + rows.size() + " sản phẩm");
	}

	// ---------------------------------------------------------------- gửi

	private Callable<PromotionDetailDto> submit() {
		targets.clear();
		PromotionRules.Input in = input();
		Map<String, String> errors = PromotionRules.validate(in);
		if (!errors.isEmpty()) {
			Map<String, String> unplaced = targets.show(errors);
			if (!unplaced.isEmpty()) {
				form.error(String.join("\n", unplaced.values()));
			}
			return null;
		}
		PromotionRequest request = PromotionRules.request(in);
		String id = editing == null ? null : editing.promotion().promotionId();
		return () -> {
			try {
				return id == null ? api.createPromotion(request) : api.updatePromotion(id, request);
			} catch (RuntimeException e) {
				throw targets.mark(e);
			}
		};
	}

	/** Mở hộp thoại; chương trình đã lưu, rỗng nếu đóng. */
	static Optional<PromotionDetailDto> open(Node owner, OmegaBookApi api, PromotionKind kind,
			PromotionDetailDto existing, List<StoreDto> stores) {
		PromotionEditor editor = new PromotionEditor(api, kind, existing, stores);
		String title = existing == null ? "Thêm " + kind.displayName().toLowerCase(Formats.VIETNAM)
				: "Sửa chương trình " + existing.promotion().promotionId();
		editor.form = FormDialog.create(owner, title, editor.content(), existing == null ? "Lưu nháp" : "Lưu",
				editor::submit);
		return FitDialog.show(editor.form);
	}
}
