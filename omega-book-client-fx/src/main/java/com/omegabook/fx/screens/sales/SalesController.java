package com.omegabook.fx.screens.sales;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import com.omegabook.client.api.ApiException;
import com.omegabook.client.print.BillPdfWriter;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.session.RegisterPreference;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.cash.RegisterDto;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.dto.payment.PaymentAttemptDto;
import com.omegabook.common.dto.sales.DraftDto;
import com.omegabook.common.dto.sales.DraftRequest;
import com.omegabook.common.dto.sales.DraftSummaryDto;
import com.omegabook.common.dto.sales.PromotionOption;
import com.omegabook.common.dto.sales.QuoteLine;
import com.omegabook.common.dto.sales.QuoteRequest;
import com.omegabook.common.dto.sales.QuoteResponse;
import com.omegabook.common.dto.sales.VoucherApplied;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.voucher.VoucherCodes;
import com.omegabook.fx.app.Fxml;
import com.omegabook.fx.concurrent.RequestQueue;
import com.omegabook.fx.concurrent.RequestQueue.Request;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.sales.cash.CashBar;
import com.omegabook.fx.shell.Shell;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Overlays;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Ui;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.event.EventHandler;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Màn hình Bán hàng (POS) và ca thu ngân, thay {@code Sales_GUI} của bản Swing. Bố cục ở {@code sales.fxml}.
 * <p>
 * Mọi yêu cầu làm thay đổi đơn (báo giá, tra mã, thanh toán, đơn tạm) đi qua một {@link RequestQueue}: chạy lần lượt,
 * mỗi bước đọc trạng thái mới nhất khi tới lượt, nên quét liên tục hay bấm phím tắt nhanh vẫn đúng thứ tự. Giỏ hàng chỉ
 * đổi khi server đã báo giá thành công. Huỷ, thanh toán xong, đổi đơn làm "kỳ" của đơn tăng lên: kết quả của kỳ cũ về
 * muộn bị bỏ. Chỉ dùng trên luồng JavaFX.
 */
public final class SalesController {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
	static final Duration SEARCH_DELAY = Duration.millis(250);

	@FXML
	private BorderPane root;
	@FXML
	private HBox draftTabsHolder;
	@FXML
	private HBox cashBarHolder;
	@FXML
	private Button helpButton;
	@FXML
	private SplitPane split;
	@FXML
	private TextField search;
	@FXML
	private HBox kindChips;
	@FXML
	private Label scanHint;
	@FXML
	private StackPane gridHolder;
	@FXML
	private StackPane customerHolder;
	@FXML
	private Label cartCount;
	@FXML
	private ProgressIndicator busy;
	@FXML
	private Label orderInfo;
	@FXML
	private StackPane lastSaleHolder;
	@FXML
	private ScrollPane cartScroll;
	@FXML
	private StackPane cartHolder;
	@FXML
	private VBox notices;
	@FXML
	private FlowPane chips;
	@FXML
	private Label subTotal;
	@FXML
	private Label lineDiscount;
	@FXML
	private Label orderDiscount;
	@FXML
	private Label voucherDiscount;
	@FXML
	private Label totalDue;
	@FXML
	private Button cancelButton;
	@FXML
	private Button saveButton;
	@FXML
	private Button checkoutButton;

	private final SalesOrder order = new SalesOrder();
	private final RequestQueue requests = new RequestQueue();
	private final ScanBuffer scanner = ScanBuffer.fromSystemProperty();
	private final ToggleGroup kinds = new ToggleGroup();
	private final PauseTransition searchDelay = new PauseTransition(SEARCH_DELAY);
	private final Button promotionChip = new Button();
	private ProductGrid grid;
	private CartView cart;
	private CustomerBox customerBox;
	private VoucherBox voucherBox;
	private DraftTabs draftTabs;
	private CashBar cashBar;
	private CheckoutPanel checkout;
	private GatewayCheckout gateway;
	/** Tăng khi đơn đổi hẳn (huỷ, thanh toán xong, lưu tạm, mở đơn tạm): kết quả của đơn cũ về muộn thì bỏ. */
	private long epoch;
	private boolean checkoutPending;
	private boolean searchedOnce;
	private BillDto lastBill;
	private Path lastBillFile;
	private Scene installedScene;

	private final EventHandler<KeyEvent> pressedFilter = this::onKeyPressed;
	private final EventHandler<KeyEvent> typedFilter = this::onKeyTyped;
	private final EventHandler<KeyEvent> escapeHandler = this::onEscape;
	private final ChangeListener<Scene> sceneListener = (obs, old, scene) -> attach(scene);

	SalesController() {
	}

	/** Dựng màn hình Bán hàng mới (xem {@link SalesScreen} để giữ đơn khi chuyển màn hình). */
	static SalesController load() {
		SalesController controller = new SalesController();
		Fxml.load(SalesController.class, "/com/omegabook/fx/screens/sales/sales.fxml", controller);
		return controller;
	}

	Parent view() {
		return root;
	}

	@FXML
	private void initialize() {
		grid = new ProductGrid(product -> handleAddItem(product.productId()));
		gridHolder.getChildren().add(grid);
		cart = new CartView(new CartView.Actions() {
			@Override
			public void changeQuantity(QuoteLine line, int quantity) {
				// Ô số lượng có thể đang trong sự kiện mất focus: hỏi xác nhận sau
				Platform.runLater(() -> SalesController.this.changeQuantity(line, quantity));
			}

			@Override
			public void remove(QuoteLine line) {
				removeLine(line);
			}
		});
		cartHolder.getChildren().add(cart);
		customerBox = new CustomerBox(new CustomerBox.Actions() {
			@Override
			public void lookup(String phone) {
				lookupCustomer(phone);
			}

			@Override
			public void chooseDefault() {
				selectDefaultCustomer();
			}

			@Override
			public void created(CustomerDto customer) {
				if (!order.hasCustomer()) {
					Toasts.success("Đã thêm khách hàng " + customer.name());
					setOrderCustomer(customer);
				}
			}

			@Override
			public void clear() {
				changeCustomer();
			}
		});
		customerHolder.getChildren().add(customerBox);
		voucherBox = new VoucherBox(new VoucherBox.Actions() {
			@Override
			public void apply(String text) {
				applyVoucherInput(text);
			}

			@Override
			public void remove() {
				removeVoucher();
			}
		});
		draftTabs = new DraftTabs(new DraftTabs.Actions() {
			@Override
			public void openNew() {
				switchTo(null);
			}

			@Override
			public void open(String draftId) {
				switchTo(draftId);
			}

			@Override
			public void delete(String draftId) {
				deleteDraft(draftId);
			}

			@Override
			public void deleteMine() {
				deleteMyDrafts();
			}

			@Override
			public void reload() {
				reloadDrafts();
			}
		});
		draftTabsHolder.getChildren().add(draftTabs);
		HBox.setHgrow(draftTabs, javafx.scene.layout.Priority.ALWAYS);
		cashBar = new CashBar(this::cashChanged);
		cashBarHolder.getChildren().add(cashBar);
		checkout = new CheckoutPanel(this::confirmCheckout);
		gateway = new GatewayCheckout(checkout, new GatewayCheckout.Listener() {
			@Override
			public void paid(BillDto bill, boolean fromDraft) {
				onCheckoutCompleted(bill, fromDraft);
			}

			@Override
			public void failed(Throwable error) {
				onCheckoutFailed(error);
			}
		});
		loadPaymentProviders();

		helpButton.setGraphic(Icons.of(SalesIcons.KEYBOARD, 18));
		helpButton.setTooltip(new Tooltip("Phím tắt (F1 hoặc ?)"));
		helpButton.setFocusTraversable(false);
		helpButton.setOnAction(e -> ShortcutSheet.show());

		buildKindChips();
		search.textProperty().addListener((obs, old, text) -> searchDelay.playFromStart());
		searchDelay.setOnFinished(e -> grid.search(search.getText(), selectedKind()));
		search.setOnKeyPressed(event -> {
			if (event.getCode() == KeyCode.ENTER) {
				event.consume();
				onSearchEnter();
			} else if (event.getCode() == KeyCode.DOWN && grid.focusFirst()) {
				event.consume();
			}
		});

		promotionChip.setId("promotion-chip");
		promotionChip.getStyleClass().add("ob-sales-chip");
		promotionChip.setGraphic(Icons.of(SalesIcons.PROMOTION, 16));
		promotionChip.setFocusTraversable(false);
		promotionChip.setOnAction(e -> showPromotions());
		chips.getChildren().addAll(promotionChip, voucherBox);

		cancelButton.setGraphic(Icons.of(Icons.CLOSE, 16));
		saveButton.setGraphic(Icons.of(SalesIcons.DRAFT, 16));
		checkoutButton.setGraphic(Icons.of(SalesIcons.CASH, 20));
		cancelButton.setTooltip(new Tooltip("Huỷ đơn (F4)"));
		saveButton.setTooltip(new Tooltip("Lưu tạm để xử lí sau (F2)"));
		checkoutButton.setTooltip(new Tooltip("Thanh toán (F9 hoặc Ctrl+Enter)"));
		for (Button button : new Button[] { cancelButton, saveButton, checkoutButton }) {
			button.setFocusTraversable(false);
		}
		cancelButton.setOnAction(e -> cancelOrder());
		saveButton.setOnAction(e -> saveDraft(null));
		checkoutButton.setOnAction(e -> openCheckout());

		busy.visibleProperty().bind(requests.busyProperty().or(cashBar.busyProperty()));
		requests.busyProperty().addListener((obs, old, now) -> checkout.setBusy(now));
		root.sceneProperty().addListener(sceneListener);
		render();
	}

	private void buildKindChips() {
		ToggleButton all = kindChip("Tất cả", null);
		kindChips.getChildren().addAll(all, kindChip(ProductKind.BOOK.displayName(), ProductKind.BOOK),
				kindChip(ProductKind.STATIONERY.displayName(), ProductKind.STATIONERY));
		all.setSelected(true);
		kinds.selectedToggleProperty().addListener((obs, old, now) -> {
			if (now == null) {
				old.setSelected(true);
				return;
			}
			grid.search(search.getText(), selectedKind());
		});
	}

	private ToggleButton kindChip(String text, ProductKind kind) {
		ToggleButton chip = new ToggleButton(text);
		chip.setUserData(kind);
		chip.setToggleGroup(kinds);
		chip.getStyleClass().add("ob-kind-chip");
		chip.setFocusTraversable(false);
		chip.setId("kind-" + (kind == null ? "all" : kind.name().toLowerCase(Locale.ROOT)));
		return chip;
	}

	private ProductKind selectedKind() {
		return kinds.getSelectedToggle() == null ? null : (ProductKind) kinds.getSelectedToggle().getUserData();
	}

	// ---------------------------------------------------------------- gắn vào/gỡ khỏi cửa sổ

	/** Chỉ bắt phím tắt, máy quét khi màn hình đang hiện; mỗi lần hiện lại thì tải lại ca, đơn tạm. */
	private void attach(Scene scene) {
		if (installedScene != null) {
			installedScene.removeEventFilter(KeyEvent.KEY_PRESSED, pressedFilter);
			installedScene.removeEventFilter(KeyEvent.KEY_TYPED, typedFilter);
			installedScene.removeEventHandler(KeyEvent.KEY_PRESSED, escapeHandler);
			installedScene = null;
		}
		scanner.reset();
		if (scene == null) {
			searchDelay.stop();
			return;
		}
		installedScene = scene;
		scene.addEventFilter(KeyEvent.KEY_PRESSED, pressedFilter);
		scene.addEventFilter(KeyEvent.KEY_TYPED, typedFilter);
		scene.addEventHandler(KeyEvent.KEY_PRESSED, escapeHandler);
		cashBar.refresh();
		reloadDrafts();
		if (!searchedOnce) {
			searchedOnce = true;
			grid.search(search.getText(), selectedKind());
		}
		Platform.runLater(this::focusSearch);
	}

	boolean isAttached() {
		return installedScene != null;
	}

	/** Quầy còn ca đang mở (nhắc trước khi đăng xuất), {@code null} nếu không. */
	/**
	 * Lí do chưa khởi động lại để cập nhật được (đang thanh toán, giỏ còn hàng chưa lưu tạm), {@code null} nếu không có
	 * gì dở dang.
	 */
	String updateBlocker() {
		if (checkoutPending || (checkout != null && checkout.isOpen()) || (gateway != null && gateway.active())) {
			return "Đang thanh toán: hãy hoàn tất hoặc huỷ thanh toán trước";
		}
		if (!order.isEmpty()) {
			return "Giỏ hàng còn hàng: hãy lưu tạm (F2) hoặc hoàn tất đơn trước";
		}
		return null;
	}

	String logoutWarning() {
		RegisterDto register = cashBar.openRegister();
		return register == null ? null
				: register.name() + " (ca " + register.openSessionId() + ") còn ca đang mở. Bạn vẫn muốn đăng xuất?";
	}

	private void cashChanged() {
		for (Parent parent = root.getParent(); parent != null; parent = parent.getParent()) {
			if (parent instanceof Shell shell) {
				shell.refreshCashStatus();
				return;
			}
		}
	}

	// ---------------------------------------------------------------- bàn phím, máy quét

	private boolean overlayShown() {
		return Overlays.modal() != null && Overlays.modal().isDisplay();
	}

	private boolean inTextInput() {
		return installedScene != null && installedScene.getFocusOwner() instanceof TextInputControl;
	}

	private static long now() {
		return System.nanoTime() / 1_000_000;
	}

	private void onKeyTyped(KeyEvent event) {
		if (checkout.isOpen()) {
			// Alt+số chọn mệnh giá ở bảng thanh toán: không để chữ số lọt vào ô tiền khách đưa
			if (event.isAltDown()) {
				event.consume();
			}
			return;
		}
		if (overlayShown() || event.getCharacter().isEmpty()) {
			return;
		}
		char typed = event.getCharacter().charAt(0);
		boolean text = inTextInput();
		if (scanner.typed(typed, now(), text)) {
			event.consume();
			return;
		}
		if (text || event.isControlDown() || event.isAltDown()) {
			return;
		}
		switch (typed) {
		case '?' -> {
			event.consume();
			ShortcutSheet.show();
		}
		case '+' -> {
			event.consume();
			stepSelected(1);
		}
		case '-' -> {
			event.consume();
			stepSelected(-1);
		}
		default -> {
		}
		}
	}

	private void onKeyPressed(KeyEvent event) {
		if (checkout.isOpen()) {
			checkout.handleKey(event);
			return;
		}
		if (overlayShown()) {
			return;
		}
		KeyCode code = event.getCode();
		if (code == KeyCode.ENTER && !event.isControlDown()) {
			String scanned = scanner.enter(now(), inTextInput());
			if (scanned != null) {
				event.consume();
				handleAddItem(scanned);
			}
			return;
		}
		Runnable action = hotkey(event);
		if (action != null) {
			event.consume();
			scanner.reset();
			action.run();
		}
	}

	private Runnable hotkey(KeyEvent event) {
		KeyCode code = event.getCode();
		if (event.isControlDown()) {
			return switch (code) {
			case ENTER -> this::openCheckout;
			case F -> this::focusSearch;
			case UP -> () -> cart.move(-1);
			case DOWN -> () -> cart.move(1);
			case Q -> cart::focusQuantity;
			default -> null;
			};
		}
		if (event.isAltDown() || event.isShiftDown() && code.isFunctionKey()) {
			return null;
		}
		return switch (code) {
		case F1 -> ShortcutSheet::show;
		case F2 -> () -> saveDraft(null);
		case F3 -> draftTabs::showMenu;
		case F4 -> this::cancelOrder;
		case F5 -> this::showPromotions;
		case F6 -> this::selectDefaultCustomer;
		case F7 -> this::focusVoucher;
		case F8 -> this::focusPhone;
		case F9 -> this::openCheckout;
		case F10 -> cashBar::showActions;
		case DELETE -> inTextInput() ? null : () -> {
			QuoteLine line = cart.selectedLine();
			if (line != null) {
				removeLine(line);
			}
		};
		default -> null;
		};
	}

	/** Esc (khi không ô nào dùng phím này): về ô tìm/quét. */
	private void onEscape(KeyEvent event) {
		if (event.getCode() == KeyCode.ESCAPE && !event.isConsumed() && !overlayShown()) {
			event.consume();
			focusSearch();
		}
	}

	void focusSearch() {
		search.clear();
		search.requestFocus();
		scanner.reset();
	}

	private void focusVoucher() {
		scanner.reset();
		voucherBox.focus();
	}

	private void focusPhone() {
		if (order.hasCustomer()) {
			Toasts.info("Đơn đã có khách hàng. Đổi khách được khi giỏ còn trống");
			return;
		}
		customerBox.focusPhone();
	}

	// ---------------------------------------------------------------- vẽ lại

	private void render() {
		QuoteResponse quote = order.quote();
		customerBox.show(order.customer(), order.isEmpty());
		cart.render(order.lines());
		cartCount.setText(String.valueOf(order.itemCount()));
		subTotal.setText(SalesText.money(order.subTotal()));
		lineDiscount.setText(SalesText.money(order.lineDiscount()));
		orderDiscount.setText(SalesText.money(order.orderDiscount()));
		voucherDiscount.setText(SalesText.money(order.voucherDiscount()));
		totalDue.setText(SalesText.money(order.totalDue()));
		orderInfo.setText(order.draftId() == null ? "Đơn mới · " + DATE.format(LocalDate.now())
				: "Đơn tạm " + order.draftId());

		notices.getChildren().clear();
		if (quote != null && !order.isEmpty()) {
			for (SalesText.Notice notice : SalesText.notices(quote)) {
				notices.getChildren().add(notice(notice));
			}
		}
		PromotionOption applied = quote == null ? null : quote.appliedPromotion();
		promotionChip.getStyleClass().remove("active");
		if (applied != null) {
			promotionChip.setText(applied.promotion().name() + " · −" + SalesText.money(applied.discountAmount()));
			promotionChip.getStyleClass().add("active");
		} else {
			promotionChip.setText("Khuyến mãi (F5)");
		}
		VoucherApplied voucher = order.voucherMatchesQuote() && quote != null ? quote.voucher() : null;
		voucherBox.show(order.voucherCode(), voucher);
		draftTabs.setActive(order.draftId(), order.itemCount());
		if (checkout.isOpen()) {
			checkout.update(order.totalDue(), order.quoteVersion(), checkoutSummary(), true);
		}
	}

	private static Node notice(SalesText.Notice notice) {
		Label text = new Label(notice.text());
		text.setWrapText(true);
		HBox box = new HBox(8, Icons.of(switch (notice.tone()) {
		case SUCCESS -> Icons.SUCCESS;
		case WARNING -> Icons.WARNING;
		case DANGER -> Icons.ERROR;
		default -> Icons.INFO;
		}), text);
		box.getStyleClass().addAll("ob-notice", notice.tone().styleClass());
		return box;
	}

	// ---------------------------------------------------------------- khách hàng

	private void lookupCustomer(String phone) {
		long current = epoch;
		requests.submit(() -> {
			if (current != epoch || order.hasCustomer() || !phone.equals(customerBox.phoneDigits())) {
				return null;
			}
			return new Request<CustomerDto>(() -> ClientContext.api().findCustomerByPhone(phone), found -> {
				if (current != epoch || order.hasCustomer()) {
					return;
				}
				if (found == null) {
					Toasts.info("Không tìm thấy khách hàng có số điện thoại \"" + phone + "\"");
				} else {
					Toasts.info("Đã thêm khách hàng " + found.name());
					setOrderCustomer(found);
				}
			}, error -> Toasts.error("Không thể tìm khách hàng: ", error));
		});
	}

	private void selectDefaultCustomer() {
		if (order.hasCustomer()) {
			return;
		}
		long current = epoch;
		requests.submit(() -> {
			if (current != epoch || order.hasCustomer()) {
				return null;
			}
			return new Request<CustomerDto>(() -> ClientContext.api().defaultCustomer(), found -> {
				if (current == epoch && !order.hasCustomer()) {
					setOrderCustomer(found);
				}
			}, error -> Toasts.error("Không thể chọn khách hàng mặc định: ", error));
		});
	}

	/** Chọn khách cho đơn (đổi được khi giỏ còn trống), rồi tính lại khuyến mãi. */
	private void setOrderCustomer(CustomerDto customer) {
		order.setCustomer(customer);
		order.setSelectedPromotionId(null);
		render();
		if (!order.isEmpty()) {
			refreshQuote();
		}
		focusSearch();
	}

	private void changeCustomer() {
		if (!order.isEmpty()) {
			Toasts.info("Chỉ đổi khách được khi giỏ hàng còn trống");
			return;
		}
		String draftId = order.draftId();
		requests.clearPending();
		epoch++;
		order.reset();
		order.setDraftId(draftId);
		customerBox.clearInput();
		render();
		customerBox.focusPhone();
	}

	// ---------------------------------------------------------------- giỏ hàng, báo giá

	private void refreshQuote() {
		requestQuote(UnaryOperator.identity(), null, null);
	}

	/**
	 * Gửi giỏ hàng mới ({@code change} áp lên bản sao giỏ hiện tại, trả {@code null} để bỏ qua) cho server tính tiền.
	 * Mã đang áp dụng mà không còn dùng được: báo lí do, bỏ mã rồi báo giá lại đúng thay đổi đó không kèm mã.
	 *
	 * @param newVoucher mã vừa nhập để thử; {@code null} = giữ mã đang áp dụng (nếu có)
	 */
	private void requestQuote(UnaryOperator<Map<String, Integer>> change, Consumer<QuoteResponse> onApplied,
			String newVoucher) {
		long current = epoch;
		requests.submit(() -> {
			if (current != epoch || !order.hasCustomer()) {
				return null;
			}
			if (newVoucher != null && order.voucherCode() != null) {
				// Bấm Áp dụng hai lần: mã đầu đã được nhận
				return null;
			}
			Map<String, Integer> candidate = change.apply(new LinkedHashMap<>(order.cart()));
			if (candidate == null) {
				render();
				return null;
			}
			String voucher = newVoucher != null ? newVoucher : order.voucherCode();
			QuoteRequest request = new QuoteRequest(order.customer().customerId(), SalesOrder.toItems(candidate),
					order.selectedPromotionId(), voucher);
			return new Request<QuoteResponse>(() -> ClientContext.api().quote(request), result -> {
				if (current != epoch) {
					return;
				}
				String previousPromotion = order.appliedPromotionId();
				order.apply(result);
				render();
				PromotionOption applied = result.appliedPromotion();
				if (applied != null && !applied.promotion().promotionId().equals(previousPromotion)) {
					Toasts.success("Đã áp dụng khuyến mãi và giảm được " + SalesText.money(applied.discountAmount()));
				}
				if (onApplied != null) {
					onApplied.accept(result);
				}
			}, error -> {
				if (current != epoch) {
					return;
				}
				if (voucher != null && SalesText.isVoucherError(error)) {
					order.setVoucherCode(null);
					if (newVoucher != null) {
						Toasts.error("Không áp dụng được mã voucher: " + SalesText.voucherReason(error));
						render();
						voucherBox.focus();
					} else {
						voucherBox.clearText();
						Toasts.error("Đã bỏ mã voucher " + voucher + ": " + SalesText.voucherReason(error));
						render();
						requestQuote(change, onApplied, null);
					}
					return;
				}
				onQuoteRejected(error);
			});
		});
	}

	private void onQuoteRejected(Throwable error) {
		if (error instanceof ApiException api && api.is(ApiErrorCode.PROMOTION_NOT_APPLICABLE)
				&& order.selectedPromotionId() != null) {
			// Khuyến mãi vừa chọn không còn hợp lệ: để server tự chọn
			order.setSelectedPromotionId(null);
			Toasts.error(null, error);
			refreshQuote();
			return;
		}
		showCartError(error);
		render(); // trả lại số lượng cũ nếu vừa sửa ô số lượng
	}

	private static void showCartError(Throwable error) {
		SalesText.Notice problem = SalesText.cartProblem(error);
		if (problem == null) {
			Toasts.error(null, error);
		} else {
			Toasts.show(problem.tone(), problem.text(), null);
		}
	}

	/** Enter ở ô tìm: mã (SP, ISBN, mã vạch) thì thêm ngay; tên thì thêm sản phẩm đầu tiên của kết quả tìm. */
	private void onSearchEnter() {
		String text = search.getText() == null ? "" : search.getText().strip();
		scanner.reset();
		if (text.isEmpty()) {
			if (!order.hasCustomer()) {
				Toasts.warning("Bạn phải thêm thông tin khách hàng trước tiên");
			} else {
				Toasts.warning("Vui lòng điền mã sản phẩm");
			}
			return;
		}
		if (ScanBuffer.looksLikeCode(text)) {
			handleAddItem(text);
			return;
		}
		if (!order.hasCustomer()) {
			Toasts.warning("Bạn phải thêm thông tin khách hàng trước tiên");
			return;
		}
		searchDelay.stop();
		grid.search(text, selectedKind());
		grid.whenLoaded(() -> {
			List<ProductDto> found = grid.products();
			if (found.isEmpty()) {
				Toasts.info("Không tìm thấy sản phẩm \"" + text + "\"");
			} else {
				handleAddItem(found.get(0).productId());
				search.clear();
			}
		});
	}

	/**
	 * Thêm sản phẩm theo mã gõ, quét hoặc bấm ở lưới: mã sản phẩm ({@code SP...}), ISBN hoặc mã vạch in trên hàng
	 * (hỏi server sản phẩm nào mang mã này, trong cùng hàng đợi để quét liên tục vẫn đúng thứ tự).
	 */
	void handleAddItem(String raw) {
		if (!order.hasCustomer()) {
			Toasts.warning("Bạn phải thêm thông tin khách hàng trước tiên");
			customerBox.focusPhone();
			return;
		}
		String code = raw == null ? "" : raw.strip();
		if (code.isEmpty()) {
			Toasts.warning("Vui lòng điền mã sản phẩm");
			return;
		}
		if (search.getText() != null && search.getText().strip().equalsIgnoreCase(code)) {
			search.clear();
		}
		String productId = code.toUpperCase(Locale.ROOT);
		if (ScanBuffer.isProductCode(productId)) {
			addToCart(productId);
			return;
		}
		long current = epoch;
		requests.submit(() -> current != epoch || !order.hasCustomer() ? null
				: new Request<ProductDto>(() -> ClientContext.api().productByCode(code), product -> {
					if (current == epoch) {
						addToCart(product.productId());
					}
				}, error -> showLookupError(code, error)));
	}

	private static void showLookupError(String code, Throwable error) {
		if (error instanceof ApiException api && api.is(ApiErrorCode.PRODUCT_NOT_FOUND)) {
			Toasts.info("Không tìm thấy sản phẩm có mã, ISBN hoặc mã vạch " + code);
			return;
		}
		Toasts.error(null, error);
	}

	/** Thêm 1 sản phẩm vào giỏ: đã có thì tăng số lượng. */
	private void addToCart(String productId) {
		AtomicBoolean isNewLine = new AtomicBoolean();
		requestQuote(current -> {
			isNewLine.set(!current.containsKey(productId));
			current.merge(productId, 1, Integer::sum);
			return current;
		}, result -> {
			cart.select(productId);
			hideLastSale();
			if (!isNewLine.get()) {
				return;
			}
			result.lines().stream().filter(line -> line.productId().equalsIgnoreCase(productId)).findFirst()
					.filter(line -> line.unitDiscount() > 0).ifPresent(line -> Toasts.info(
							"Sản phẩm này được giảm " + SalesText.money(line.unitDiscount()) + " trên 1 sản phẩm"));
		}, null);
	}

	private void stepSelected(int delta) {
		QuoteLine line = cart.selectedLine();
		if (line != null) {
			changeQuantity(line, line.quantity() + delta);
		}
	}

	private void removeLine(QuoteLine line) {
		String productId = line.productId();
		requestQuote(current -> current.remove(productId) == null ? null : current, null, null);
	}

	void changeQuantity(QuoteLine line, int quantity) {
		if (quantity == line.quantity()) {
			return;
		}
		if (quantity < 0) {
			Toasts.warning("Số lượng không được bé hơn 0");
			render();
			return;
		}
		String productId = line.productId();
		if (quantity == 0 && !Dialogs.confirmDanger(root, "Xóa sản phẩm khỏi giỏ",
				"Xóa sản phẩm " + productId + " ra khỏi giỏ hàng", line.productName(), "Xoá")) {
			render();
			return;
		}
		requestQuote(current -> {
			if (!current.containsKey(productId)) {
				return null;
			}
			if (quantity == 0) {
				current.remove(productId);
			} else {
				current.put(productId, quantity);
			}
			return current;
		}, result -> cart.select(productId), null);
	}

	// ---------------------------------------------------------------- khuyến mãi, voucher

	private void showPromotions() {
		if (!order.hasCustomer()) {
			Toasts.info("Bạn phải thêm thông tin khách hàng để làm hành động này");
			return;
		}
		if (order.customer().defaultCustomer()) {
			Toasts.info("Khách hàng mặc định không thể sử dụng khuyến mãi trên hóa đơn");
			return;
		}
		QuoteResponse quote = order.quote();
		List<PromotionOption> options = quote == null || quote.availablePromotions() == null ? List.of()
				: quote.availablePromotions();
		Optional<String> chosen = PromotionPicker.show(root, options, order.appliedPromotionId());
		if (chosen.isEmpty()) {
			return;
		}
		order.setSelectedPromotionId(PromotionPicker.BEST.equals(chosen.get()) ? null : chosen.get());
		refreshQuote();
	}

	/** Enter ở ô voucher hoặc "Áp dụng": kiểm tra định dạng tại máy rồi nhờ server báo giá kèm mã. */
	private void applyVoucherInput(String text) {
		if (order.voucherCode() != null) {
			Toasts.info("Hoá đơn đã có mã voucher " + order.voucherCode()
					+ ". Mỗi hoá đơn tối đa một mã: bấm \"Bỏ\" để đổi mã khác");
			return;
		}
		if (!order.hasCustomer()) {
			Toasts.warning("Bạn phải thêm thông tin khách hàng trước tiên");
			return;
		}
		if (order.isEmpty()) {
			Toasts.warning("Hãy thêm sản phẩm trước khi áp dụng voucher");
			return;
		}
		VoucherCodes.InputCheck check = VoucherCodes.checkInput(text);
		if (!check.sendable()) {
			Toasts.warning(check.message());
			voucherBox.focus();
			return;
		}
		if (check == VoucherCodes.InputCheck.PROBABLY_MISTYPED) {
			// Mã của đối tác có thể có dạng này: vẫn gửi server kiểm tra
			Toasts.warning(check.message());
		}
		String code = text.strip();
		requestQuote(UnaryOperator.identity(), result -> {
			VoucherApplied applied = result.voucher();
			if (applied == null) {
				return;
			}
			Toasts.success("Đã áp dụng voucher " + applied.code() + ": giảm " + SalesText.money(applied.discountAmount()));
			String better = SalesText.betterPromotionHint(result);
			if (better != null) {
				Toasts.info(better);
			}
			focusSearch();
		}, code);
	}

	private void removeVoucher() {
		if (order.voucherCode() == null) {
			voucherBox.clearText();
			return;
		}
		String removed = order.voucherCode();
		order.setVoucherCode(null);
		voucherBox.clearText();
		// Số tiền đang hiện còn của báo giá cũ cho tới khi báo giá lại xong (thanh toán bị chặn tới lúc đó)
		render();
		requestQuote(UnaryOperator.identity(), result -> Toasts.info("Đã bỏ mã voucher " + removed), null);
	}

	// ---------------------------------------------------------------- thanh toán

	private boolean orderValidate() {
		if (!order.hasCustomer()) {
			Toasts.warning("Bạn chưa thêm thông tin khách hàng");
			return false;
		}
		if (order.isEmpty()) {
			Toasts.warning("Bạn chưa thêm sản phẩm vào danh sách!");
			return false;
		}
		return true;
	}

	private List<String> checkoutSummary() {
		List<String> lines = new ArrayList<>();
		lines.add("Khách: " + SalesText.customerName(order.customer()) + " · " + order.itemCount() + " sản phẩm");
		lines.add("Tạm tính " + SalesText.money(order.subTotal()) + " · Giảm "
				+ SalesText.money(order.lineDiscount() + order.orderDiscount() + order.voucherDiscount()));
		if (order.voucherCode() != null) {
			lines.add("Voucher " + order.voucherCode());
		}
		if (order.draftId() != null) {
			lines.add("Đơn tạm " + order.draftId());
		}
		return lines;
	}

	/**
	 * Cổng thanh toán server đã cấu hình (PayOS, MoMo). Lỗi hoặc server cũ chưa có cổng: chỉ hiện tiền mặt, ATM.
	 */
	private void loadPaymentProviders() {
		Tasks.call(() -> ClientContext.api().paymentProviders()).onSuccess(checkout::setProviders)
				.onError(error -> checkout.setProviders(List.of())).start();
	}

	/** F9, Ctrl+Enter hoặc nút "Thanh toán": mở bảng thanh toán. */
	void openCheckout() {
		if (checkoutPending || checkout.isOpen() || !orderValidate()) {
			return;
		}
		if (voucherBox.hasUnappliedText()) {
			// Thu ngân gõ mã nhưng chưa áp dụng: không thanh toán khi khách tưởng đã được giảm
			Toasts.warning("Mã voucher trong ô chưa được áp dụng: bấm \"Áp dụng\" hoặc \"Bỏ\" trước khi thanh toán");
			focusVoucher();
			return;
		}
		scanner.reset();
		checkout.open(order.totalDue(), order.quoteVersion(), checkoutSummary());
		checkout.setBusy(requests.isBusy());
		checkout.setOnClosed(() -> {
			if (isAttached()) {
				Platform.runLater(this::focusSearch);
			}
		});
	}

	private void confirmCheckout(CheckoutPanel panel, PaymentMethod method, Double given) {
		if (checkoutPending) {
			return;
		}
		checkoutPending = true;
		long current = epoch;
		long shownVersion = panel.quoteVersion();
		requests.submit(() -> {
			// Kiểm tra lại: các yêu cầu trước trong hàng đợi có thể đã đổi giỏ hàng, mã voucher
			if (current != epoch || !order.hasCustomer() || order.isEmpty()) {
				checkoutPending = false;
				panel.submitFinished();
				return null;
			}
			if (order.quoteVersion() != shownVersion || !order.voucherMatchesQuote()) {
				// Không thu theo số tiền cũ (lỗi voucher đã bỏ vẫn được tính ở giai đoạn 10)
				checkoutPending = false;
				panel.submitFinished();
				panel.showProblem("Số tiền trên màn hình chưa cập nhật theo đơn hiện tại. Đang tính lại tiền, "
						+ "kiểm tra rồi thanh toán lại");
				if (!order.voucherMatchesQuote()) {
					refreshQuote();
				}
				return null;
			}
			if (method == PaymentMethod.CASH) {
				String problem = SalesText.cashProblem(given, order.totalDue());
				if (problem != null) {
					checkoutPending = false;
					panel.submitFinished();
					panel.showProblem(problem);
					return null;
				}
			}
			// Gửi đúng khuyến mãi đang hiển thị để số tiền thu khớp với màn hình
			CheckoutRequest request = new CheckoutRequest(order.customer().customerId(), order.items(),
					order.appliedPromotionId(), method, method == PaymentMethod.CASH ? given : null, order.draftId(),
					RegisterPreference.current(), order.voucherCode());
			if (method.viaGateway()) {
				// Chỉ tạo mã QR; hoá đơn do server tạo khi cổng báo đã nhận tiền
				return new Request<PaymentAttemptDto>(() -> gateway.create(request), created -> {
					checkoutPending = false;
					gateway.started(request, created);
				}, error -> {
					checkoutPending = false;
					gateway.startFailed(error);
				});
			}
			return new Request<BillDto>(() -> ClientContext.api().checkout(request), bill -> {
				checkoutPending = false;
				onCheckoutCompleted(bill, request.draftId() != null);
			}, error -> {
				checkoutPending = false;
				panel.submitFinished();
				onCheckoutFailed(error);
			});
		});
	}

	private void onCheckoutCompleted(BillDto bill, boolean fromDraft) {
		String message = "Đã tạo thành công đơn hàng " + bill.orderId();
		if (bill.paymentMethod() == PaymentMethod.CASH) {
			message += ". Tiền trả lại: " + SalesText.money(bill.change());
		}
		Toasts.success(message);
		checkout.close();
		// Đơn đã lưu trên server: làm mới màn hình trước, lỗi in hoá đơn không ảnh hưởng tới đơn
		resetOrder();
		if (fromDraft) {
			reloadDrafts();
		}
		showLastSale(bill);
		exportBill(bill, true);
	}

	private void onCheckoutFailed(Throwable error) {
		if (error instanceof ApiException api) {
			if (api.is(ApiErrorCode.INSUFFICIENT_STOCK) || api.is(ApiErrorCode.PRODUCT_NOT_FOUND)) {
				checkout.close();
				showCartError(error);
				return;
			}
			if (api.is(ApiErrorCode.DRAFT_NOT_FOUND)) {
				order.setDraftId(null);
				render();
				Toasts.error("Đơn lưu tạm này đã được xử lí hoặc đã bị xóa. Bạn có thể thanh toán lại như một đơn mới.");
				return;
			}
			if (api.is(ApiErrorCode.PROMOTION_NOT_APPLICABLE)) {
				order.setSelectedPromotionId(null);
				Toasts.error(null, error);
				refreshQuote();
				return;
			}
			if (SalesText.isVoucherError(error)) {
				// Mã vừa được dùng ở quầy khác, hết hạn...: bỏ mã, báo giá lại để thu ngân xem số tiền mới
				String dropped = order.voucherCode();
				order.setVoucherCode(null);
				voucherBox.clearText();
				Toasts.error("Chưa thanh toán, đã bỏ mã voucher" + (dropped == null ? "" : " " + dropped)
						+ ". Kiểm tra lại số tiền rồi thanh toán lại: " + SalesText.voucherReason(error));
				render();
				refreshQuote();
				return;
			}
			if (api.is(ApiErrorCode.CASH_SESSION_REQUIRED)) {
				cashBar.requireOpenSession();
				return;
			}
			if (api.is(ApiErrorCode.REGISTER_REQUIRED) || isRegisterFieldError(api)) {
				Toasts.warning("Vui lòng chọn quầy thu ngân của máy này rồi thanh toán lại");
				cashBar.requireRegister();
				return;
			}
		}
		Toasts.error("Không thể tạo đơn hàng: ", error);
	}

	private static boolean isRegisterFieldError(ApiException error) {
		return error.is(ApiErrorCode.VALIDATION_FAILED) && error.error() != null && error.error().errors() != null
				&& error.error().errors().containsKey("registerId");
	}

	/** Xuất hoá đơn PDF rồi mở bằng trình xem mặc định (chạy nền); máy không mở được thì báo nơi lưu. */
	private void exportBill(BillDto bill, boolean afterCheckout) {
		Tasks.call(() -> {
			Path file = BillPdfWriter.write(bill);
			return new Exported(file, BillPdfWriter.open(file));
		}).onSuccess(exported -> {
			if (lastBill != null && lastBill.orderId().equals(bill.orderId())) {
				lastBillFile = exported.file();
			}
			if (!exported.opened()) {
				Toasts.info("Đã lưu hóa đơn tại " + exported.file());
			}
		}).onError(error -> Toasts.error("Đơn hàng " + bill.orderId()
				+ (afterCheckout ? " đã được lưu nhưng không thể xuất file hóa đơn: " : ": không thể xuất file hóa đơn: "),
				error)).start();
	}

	private record Exported(Path file, boolean opened) {
	}

	private void showLastSale(BillDto bill) {
		lastBill = bill;
		lastBillFile = null;
		Label text = new Label("Đơn " + bill.orderId() + " · " + SalesText.money(bill.totalDue())
				+ (bill.paymentMethod() == PaymentMethod.CASH ? " · Tiền thối " + SalesText.money(bill.change())
						: " · " + bill.paymentMethod().displayName())
				+ (bill.pointsEarned() > 0 ? " · +" + bill.pointsEarned() + " điểm" : ""));
		text.setId("last-sale-text");
		Button print = Ui.button("In lại hoá đơn", Icons.PRINT);
		print.setId("last-sale-print");
		print.setFocusTraversable(false);
		print.setOnAction(e -> exportBill(bill, false));
		Button close = Ui.iconButton(Icons.CLOSE, "Ẩn");
		close.setFocusTraversable(false);
		close.setOnAction(e -> hideLastSale());
		HBox banner = new HBox(Icons.of(Icons.SUCCESS, 18), text, Ui.spacer(), print, close);
		banner.getStyleClass().add("ob-last-sale");
		banner.setId("last-sale");
		lastSaleHolder.getChildren().setAll(banner);
	}

	private void hideLastSale() {
		lastSaleHolder.getChildren().clear();
	}

	// ---------------------------------------------------------------- huỷ, lưu tạm, đơn tạm

	/** Đưa màn hình về đơn mới (sau thanh toán, lưu tạm, huỷ). */
	private void resetOrder() {
		requests.clearPending();
		epoch++;
		checkoutPending = false;
		order.reset();
		voucherBox.clearText();
		customerBox.clearInput();
		render();
		if (isAttached()) {
			focusSearch();
		}
	}

	private void cancelOrder() {
		if (!order.hasCustomer() && order.isEmpty() && order.draftId() == null) {
			resetOrder();
			return;
		}
		if (!Dialogs.confirmDanger(root, "Xác nhận hủy hóa đơn", SalesText.cancelQuestion(order.draftId()), null,
				"Huỷ đơn")) {
			return;
		}
		String id = order.draftId();
		if (id == null) {
			Toasts.info("Đã hủy thành công hóa đơn");
			resetOrder();
			return;
		}
		long current = epoch;
		requests.submit(() -> current != epoch ? null : new Request<String>(() -> {
			ClientContext.api().deleteDraft(id);
			return id;
		}, deleted -> {
			Toasts.info("Đã hủy thành công hóa đơn lưu tạm");
			resetOrder();
			reloadDrafts();
		}, error -> {
			if (error instanceof ApiException api && api.is(ApiErrorCode.DRAFT_NOT_FOUND)) {
				Toasts.info("Đơn lưu tạm " + id + " đã không còn, đã hủy hóa đơn hiện tại");
				resetOrder();
				reloadDrafts();
			} else {
				Toasts.error("Không thể hủy đơn lưu tạm: ", error);
			}
		}));
	}

	/**
	 * Lưu tạm đơn hiện tại (F2). {@code then} chạy sau khi lưu xong (mở đơn khác); {@code null} thì hỏi xác nhận như
	 * bản Swing.
	 */
	private void saveDraft(Runnable then) {
		if (!orderValidate()) {
			return;
		}
		if (then == null && !Dialogs.confirm(root, "Xác nhận lưu tạm",
				"Bạn có muốn lưu tạm hóa đơn này để xử lí sau không?", null, "Lưu tạm")) {
			return;
		}
		long current = epoch;
		requests.submit(() -> {
			if (current != epoch || !order.hasCustomer() || order.isEmpty()) {
				return null;
			}
			DraftRequest request = new DraftRequest(order.customer().customerId(), order.items(), order.voucherCode());
			String id = order.draftId();
			return new Request<DraftDto>(() -> id == null ? ClientContext.api().createDraft(request)
					: ClientContext.api().updateDraft(id, request), saved -> {
						Toasts.success("Đã lưu tạm thành công đơn hàng " + saved.orderId());
						resetOrder();
						reloadDrafts();
						if (then != null) {
							then.run();
						}
					}, error -> {
						if (error instanceof ApiException api && api.is(ApiErrorCode.DRAFT_NOT_FOUND)) {
							order.setDraftId(null);
							render();
							Toasts.error("Đơn lưu tạm này đã được xử lí ở nơi khác, hãy lưu lại như một đơn mới");
						} else {
							Toasts.error("Không thể lưu tạm hóa đơn: ", error);
						}
					});
		});
	}

	/** Bấm tab đơn tạm (hoặc "Đơn mới"): giỏ đang có hàng thì hỏi lưu tạm đơn hiện tại trước. */
	private void switchTo(String draftId) {
		if (java.util.Objects.equals(draftId, order.draftId())) {
			focusSearch();
			return;
		}
		if (order.isEmpty()) {
			open(draftId);
			return;
		}
		String target = draftId == null ? "một đơn mới" : "đơn tạm " + draftId;
		if (!Dialogs.confirm(root, "Chuyển đơn", "Đơn hiện tại chưa xử lí xong. Lưu tạm đơn này rồi mở " + target + "?",
				"Đơn hiện tại được lưu vào danh sách đơn tạm.", "Lưu tạm và chuyển")) {
			return;
		}
		saveDraft(() -> open(draftId));
	}

	private void open(String draftId) {
		if (draftId == null) {
			resetOrder();
			return;
		}
		resetOrder();
		loadSavedOrder(draftId);
	}

	/** Mở đơn tạm: tính lại theo giá, khuyến mãi hiện tại; mã voucher chỉ được nhớ, không giữ chỗ. */
	private void loadSavedOrder(String id) {
		long current = epoch;
		requests.submit(() -> {
			if (current != epoch || !order.isEmpty()) {
				return null;
			}
			return new Request<LoadedDraft>(() -> loadDraft(id), loaded -> {
				if (current != epoch) {
					return;
				}
				order.setDraftId(loaded.draft().orderId());
				order.setSelectedPromotionId(null);
				order.setCustomer(loaded.draft().customer());
				order.apply(loaded.quote());
				voucherBox.clearText();
				render();
				Toasts.info("Đã tải lên thông tin của hóa đơn " + id);
				if (loaded.voucherProblem() != null) {
					Toasts.warning("Mã voucher " + loaded.draft().voucherCode()
							+ " của đơn tạm không còn dùng được, đã bỏ mã: " + loaded.voucherProblem());
				}
			}, error -> {
				if (error instanceof ApiException api
						&& (api.is(ApiErrorCode.INSUFFICIENT_STOCK) || api.is(ApiErrorCode.PRODUCT_NOT_FOUND))) {
					Toasts.warning("Không thể xử lí đơn tạm " + id + " vì sản phẩm đã thay đổi:");
					showCartError(error);
				} else if (error instanceof ApiException api && api.is(ApiErrorCode.DRAFT_NOT_FOUND)) {
					Toasts.info("Đơn lưu tạm " + id + " đã không còn");
					reloadDrafts();
				} else {
					Toasts.error("Không thể xử lí đơn tạm " + id + ": ", error);
				}
			});
		});
	}

	private record LoadedDraft(DraftDto draft, QuoteResponse quote, String voucherProblem) {
	}

	private static LoadedDraft loadDraft(String id) {
		var api = ClientContext.api();
		DraftDto draft = api.draft(id);
		List<CartItem> items = draft.lines().stream().map(line -> new CartItem(line.productId(), line.quantity()))
				.toList();
		String customerId = draft.customer().customerId();
		String code = draft.voucherCode();
		if (code != null && !code.isBlank()) {
			try {
				return new LoadedDraft(draft, api.quote(new QuoteRequest(customerId, items, null, code)), null);
			} catch (ApiException e) {
				if (!SalesText.isVoucherError(e)) {
					throw e;
				}
				return new LoadedDraft(draft, api.quote(new QuoteRequest(customerId, items, null, null)),
						SalesText.voucherReason(e));
			}
		}
		return new LoadedDraft(draft, api.quote(new QuoteRequest(customerId, items, null, null)), null);
	}

	private void deleteDraft(String id) {
		if (!Dialogs.confirmDanger(root, "Xóa đơn lưu tạm",
				String.format("Bạn có muốn xóa đơn hàng đã lưu tạm này? (%s)", id), null, "Xoá")) {
			return;
		}
		requests.submit(() -> new Request<String>(() -> {
			ClientContext.api().deleteDraft(id);
			return id;
		}, deleted -> {
			Toasts.success("Đã xóa thành công đơn lưu tạm " + id);
			reloadDrafts();
		}, error -> Toasts.error("Không thể xóa đơn lưu tạm " + id + ": ", error)));
	}

	private void deleteMyDrafts() {
		if (!Dialogs.confirmDanger(root, "Xóa đơn lưu tạm",
				"Bạn có muốn xóa toàn bộ đơn lưu tạm do bạn tạo (Không thể phục hồi)?", null, "Xoá tất cả")) {
			return;
		}
		requests.submit(() -> new Request<Integer>(() -> ClientContext.api().deleteMyDrafts(), deleted -> {
			Toasts.success("Đã xóa " + deleted + " đơn lưu tạm của bạn");
			reloadDrafts();
		}, error -> Toasts.error("Không thể xóa đơn lưu tạm: ", error)));
	}

	/** Tải lại danh sách đơn tạm; đơn tạm đang xử lí đã bị xoá ở máy khác thì đơn hiện tại thành đơn mới. */
	void reloadDrafts() {
		requests.submit(() -> new Request<List<DraftSummaryDto>>(() -> ClientContext.api().drafts(), drafts -> {
			draftTabs.setDrafts(drafts);
			String id = order.draftId();
			if (id != null && drafts.stream().noneMatch(draft -> draft.orderId().equals(id))) {
				order.setDraftId(null);
			}
			render();
		}, error -> Toasts.error("Không thể tải danh sách đơn lưu tạm: ", error)));
	}

	// ---------------------------------------------------------------- cho test

	SalesOrder order() {
		return order;
	}

	RequestQueue requests() {
		return requests;
	}

	CashBar cashBar() {
		return cashBar;
	}

	CheckoutPanel checkoutPanel() {
		return checkout;
	}

	Path lastBillFile() {
		return lastBillFile;
	}

	ScanBuffer scanner() {
		return scanner;
	}
}
