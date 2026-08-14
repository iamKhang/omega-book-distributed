package ui;

import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.FocusTraversalPolicy;
import java.awt.event.ItemEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.TableModelEvent;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.ApiException;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.print.BillPdfWriter;
import com.omegabook.client.print.Money;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.session.RegisterPreference;
import com.omegabook.client.swing.Background;
import com.omegabook.client.swing.SalesKeyDispatcher;
import com.omegabook.client.swing.SerialRequestQueue;
import com.omegabook.client.swing.SerialRequestQueue.Request;
import com.omegabook.client.swing.Toasts;
import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.PromotionDto;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.dto.sales.DraftDto;
import com.omegabook.common.dto.sales.DraftLineDto;
import com.omegabook.common.dto.sales.DraftRequest;
import com.omegabook.common.dto.sales.DraftSummaryDto;
import com.omegabook.common.dto.sales.PromotionHint;
import com.omegabook.common.dto.sales.PromotionOption;
import com.omegabook.common.dto.sales.QuoteLine;
import com.omegabook.common.dto.sales.QuoteRequest;
import com.omegabook.common.dto.sales.QuoteResponse;
import com.omegabook.common.dto.sales.VoucherApplied;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.error.ApiError;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.common.voucher.VoucherCodes;

import main.Application;
import raven.toast.Notifications;

/**
 * Màn hình Bán hàng.
 * <p>
 * Mọi phép tính tiền (giá, khuyến mãi sản phẩm/hóa đơn, tồn kho) do server thực hiện
 * qua {@code POST /api/sales/quote}; màn hình chỉ giữ giỏ hàng (mã sản phẩm → số
 * lượng) và hiển thị kết quả server trả về. Thanh toán, lưu tạm, xử lí đơn tạm đều gọi
 * REST, chạy nền và lần lượt qua {@link SerialRequestQueue} để giao diện không bị treo.
 *
 * @author thanhcanhit
 */
public class Sales_GUI extends javax.swing.JPanel {

	private static final long serialVersionUID = 874882378590179969L;

	private static final int[] CASH_ROUND_VALUES = { 1000, 2000, 5000, 10000, 20000, 50000, 100000, 200000, 500000 };
	private static final String[] CART_COLUMNS = { "Mã sản phẩm", "Tên sản phẩm", "Số lượng", "Giá bán", "VAT",
			"Tổng tiền", "Tiền giảm", "Thành tiền", "Khuyến mãi" };
	private static final int QUANTITY_COLUMN = 2;
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
	private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

	/**
	 * Đơn tạm đã tải kèm kết quả tính tiền ở thời điểm hiện tại.
	 *
	 * @param voucherProblem lí do mã voucher đơn tạm đã nhớ không còn dùng được (đã bỏ mã), {@code null} nếu không có
	 */
	private record LoadedDraft(DraftDto draft, QuoteResponse quote, String voucherProblem) {
	}

	private final transient OmegaBookApi api = ClientContext.api();
	private final transient SerialRequestQueue requests = new SerialRequestQueue(this::setBusy);
	private final transient SalesKeyDispatcher keyDispatcher;
	private final CashSessionBar cashBar = new CashSessionBar();
	private final JButton[] btnOptionsList;
	private DefaultTableModel tblModel_cart;

	// Trạng thái đơn hàng đang lập: chỉ đọc/ghi trên luồng giao diện (EDT)
	private transient CustomerDto customer;
	/** Mã sản phẩm → số lượng, giữ thứ tự thêm vào. Chỉ thay đổi khi server đã chấp nhận. */
	private Map<String, Integer> cart = new LinkedHashMap<>();
	/** Kết quả tính tiền mới nhất của server cho {@link #cart}. */
	private transient QuoteResponse quote;
	/** Khuyến mãi hóa đơn người dùng tự chọn; {@code null} = server chọn khuyến mãi tốt nhất. */
	private String selectedPromotionId;
	/** Đơn lưu tạm đang được xử lí, {@code null} nếu là đơn mới. */
	private String draftId;
	private double customerGive;
	private boolean checkoutPending;
	private boolean renderingCart;
	/**
	 * Mã voucher đang áp dụng (dạng hiển thị server trả về), {@code null} nếu không có. Chỉ đặt khi server đã báo giá
	 * thành công với mã này; mọi lần báo giá, thanh toán, lưu tạm đều gửi đúng mã này.
	 */
	private String voucherCode;

	// Dòng voucher dưới "Chiết khấu" (thêm ngoài Form Editor, xem initVoucherRow)
	private final JPanel pnl_voucher = new JPanel();
	private final JLabel lbl_voucher = new JLabel("Voucher (F7)");
	private final JTextField txt_voucher = new JTextField();
	private final JButton btn_voucherApply = new JButton("Áp dụng");
	private final JButton btn_voucherRemove = new JButton("Bỏ");
	private final JPanel pnl_voucherDiscount = new JPanel();
	private final JLabel lbl_voucherDiscount = new JLabel("Giảm voucher");
	private final JTextField txt_voucherDiscount = new JTextField();
	private final transient Map<String, DraftDto> draftDetails = new HashMap<>();

	public Sales_GUI() {
		initComponents();
		this.btnOptionsList = new JButton[] { btn_option1, btn_option2, btn_option3, btn_option4, btn_option5,
				btn_option6, btn_option7, btn_option8, btn_option9 };

		Map<Integer, Runnable> hotkeys = Map.of(KeyEvent.VK_F1, btn_submit::doClick, KeyEvent.VK_F2, btn_save::doClick,
				KeyEvent.VK_F3, btn_viewSaves::doClick, KeyEvent.VK_F4, btn_cancle::doClick, KeyEvent.VK_F5,
				btn_promotion::doClick, KeyEvent.VK_F6, this::selectDefaultCustomerByHotkey, KeyEvent.VK_F7,
				this::focusVoucher, KeyEvent.VK_ESCAPE, this::focusSearch);
		keyDispatcher = new SalesKeyDispatcher(this, txt_search, hotkeys, this::handleAddItem);

		init();
		add(cashBar, java.awt.BorderLayout.NORTH);
		resetOrder();
	}

	/** Quầy của máy này còn ca đang mở (để nhắc khi đăng xuất), {@code null} nếu không. */
	public String openCashRegisterName() {
		var register = cashBar.openRegister();
		return register == null ? null : register.name() + " (ca " + register.openSessionId() + ")";
	}

	private void init() {
		initVoucherRow();
		txt_orderId.setEditable(false);
		txt_orderId.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Tự tạo khi thanh toán");
		txt_orderDate.setEditable(false);
		txt_orderPay.setEditable(false);
		txt_orderDiscount.setEditable(false);
		txt_customerName.setEditable(false);
		txt_customerRank.setEditable(false);
		txt_orderCustomerReturn.setEditable(false);

//        Bảng giỏ hàng: chỉ cột Số lượng được sửa
		tblModel_cart = new DefaultTableModel(CART_COLUMNS, 0) {
			private static final long serialVersionUID = -7730903121878789725L;

			@Override
			public boolean isCellEditable(int row, int column) {
				return column == QUANTITY_COLUMN;
			}
		};
		tbl_cart.setModel(tblModel_cart);
		alignRight(tbl_cart, 2, 3, 4, 5, 6, 7);
		tblModel_cart.addTableModelListener(this::onCartCellEdited);

//        Chỉ cho nhập số
		KeyAdapter onlyNumberAdapter = new KeyAdapter() {
			@Override
			public void keyTyped(KeyEvent e) {
				char c = e.getKeyChar();
				if (!((c >= '0') && (c <= '9') || (c == KeyEvent.VK_BACK_SPACE) || (c == KeyEvent.VK_DELETE))) {
					getToolkit().beep();
					e.consume();
				}
			}
		};
		txt_customerPhone.addKeyListener(onlyNumberAdapter);
		txt_orderCustomerGive.addKeyListener(onlyNumberAdapter);
		txt_customerPhone.getDocument().addDocumentListener(onChange(this::onCustomerPhoneChanged));
//        Sửa lỗi: bản cũ không đọc số tiền gõ tay, chỉ nhận tiền từ các nút gợi ý
		txt_orderCustomerGive.getDocument().addDocumentListener(onChange(this::onCustomerGiveChanged));

//        Sự kiện thay đổi phương thức thanh toán
		cmb_orderPaymentMethod.addItemListener(e -> {
			if (e.getStateChange() != ItemEvent.SELECTED) {
				return;
			}
			if (isAtmPayment()) {
				disableUserCash();
			} else {
				enableUserCash();
			}
		});

//        Các nút gợi ý tiền khách đưa: "200k (1)" -> 200000
		for (JButton option : btnOptionsList) {
			option.addActionListener(e -> {
				String value = option.getText();
				int k = value.indexOf('k');
				if (k <= 0) {
					return;
				}
				try {
					setCustomerGive(1000 * Double.parseDouble(value.substring(0, k).trim()));
				} catch (NumberFormatException ex) {
					// Nút chưa có gợi ý
				}
			});
			option.setVisible(false);
		}

		tbl_savedOrder.getSelectionModel().addListSelectionListener(e -> {
			if (!e.getValueIsAdjusting()) {
				onDraftRowSelected();
			}
		});

//        Set tab order
		this.setFocusTraversalPolicy(new FocusTraversalPolicy() {
			@Override
			public Component getComponentAfter(Container aContainer, Component aComponent) {
				if (aComponent == txt_search) {
					return txt_customerPhone;
				} else if (aComponent == txt_customerPhone) {
					return txt_orderCustomerGive;
				} else if (aComponent == txt_orderCustomerGive) {
					return btn_insert000;
				}

				return txt_search;
			}

			@Override
			public Component getComponentBefore(Container aContainer, Component aComponent) {
				if (aComponent == txt_customerPhone) {
					return txt_search;
				} else if (aComponent == txt_orderCustomerGive) {
					return txt_customerPhone;
				} else if (aComponent == btn_insert000) {
					return txt_orderCustomerGive;
				}

				return txt_search;
			}

			@Override
			public Component getFirstComponent(Container aContainer) {
				return txt_search;
			}

			@Override
			public Component getLastComponent(Container aContainer) {
				return txt_orderCustomerGive;
			}

			@Override
			public Component getDefaultComponent(Container aContainer) {
				return txt_search;
			}
		});
	}

	/** Thêm dòng "Voucher" và "Giảm voucher" ngay dưới dòng "Chiết khấu", cùng kiểu với các dòng của Form Editor. */
	private void initVoucherRow() {
		for (JPanel row : new JPanel[] { pnl_voucher, pnl_voucherDiscount }) {
			row.setMaximumSize(new java.awt.Dimension(99999, 40));
			row.setPreferredSize(new java.awt.Dimension(561, 40));
			row.setLayout(new javax.swing.BoxLayout(row, javax.swing.BoxLayout.LINE_AXIS));
		}
		for (JLabel label : new JLabel[] { lbl_voucher, lbl_voucherDiscount }) {
			label.setMinimumSize(new java.awt.Dimension(130, 40));
			label.setPreferredSize(new java.awt.Dimension(130, 40));
		}
		for (JTextField field : new JTextField[] { txt_voucher, txt_voucherDiscount }) {
			field.setMaximumSize(new java.awt.Dimension(99999, 35));
			field.setMinimumSize(new java.awt.Dimension(100, 35));
			field.setPreferredSize(new java.awt.Dimension(30, 30));
		}
		for (JButton button : new JButton[] { btn_voucherApply, btn_voucherRemove }) {
			button.setMaximumSize(new java.awt.Dimension(90, 40));
			button.setMargin(new java.awt.Insets(2, 6, 2, 6));
		}
		txt_voucher.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Gõ hoặc quét mã voucher");
		txt_voucher.setToolTipText("Mỗi hoá đơn tối đa một mã. Enter hoặc bấm \"Áp dụng\" để kiểm tra mã");
		// Không để bộ bắt mã vạch nuốt chữ S, P và chữ số khi gõ mã voucher
		SalesKeyDispatcher.passThrough(txt_voucher);
		txt_voucher.addActionListener(e -> applyVoucherInput());
		btn_voucherApply.addActionListener(e -> applyVoucherInput());
		btn_voucherRemove.addActionListener(e -> removeVoucher());
		// Gõ (hoặc quét nhầm) vào ô trống cũng phải bấm "Bỏ" được để xoá chữ chưa áp dụng
		txt_voucher.getDocument().addDocumentListener(onChange(this::updateVoucherRemove));
		txt_voucherDiscount.setEditable(false);
		pnl_voucher.add(lbl_voucher);
		pnl_voucher.add(txt_voucher);
		pnl_voucher.add(btn_voucherApply);
		pnl_voucher.add(btn_voucherRemove);
		pnl_voucherDiscount.add(lbl_voucherDiscount);
		pnl_voucherDiscount.add(txt_voucherDiscount);
		int index = Arrays.asList(pnl_orderInfo.getComponents()).indexOf(pnl_discount);
		pnl_orderInfo.add(pnl_voucher, index + 1);
		pnl_orderInfo.add(pnl_voucherDiscount, index + 2);
		pnl_orderInfo.setMaximumSize(new java.awt.Dimension(100019, 500));
	}

	// ======================================================================
	// Trạng thái chung
	// ======================================================================

	/** Đưa màn hình về đơn hàng mới (sau khi thanh toán, lưu tạm hoặc hủy). */
	private void resetOrder() {
		customer = null;
		cart = new LinkedHashMap<>();
		quote = null;
		selectedPromotionId = null;
		draftId = null;
		checkoutPending = false;
		voucherCode = null;
		txt_voucher.setText("");

		chk_defaultCustomer.setSelected(false);
		chk_defaultCustomer.setEnabled(true);
		enableCustomerForm();
		if (cmb_orderPaymentMethod.getSelectedIndex() != 0) {
			cmb_orderPaymentMethod.setSelectedIndex(0); // listener sẽ bật lại phần tiền mặt
		} else {
			enableUserCash();
		}
		txt_search.setText("");
		lbl_notification.setText("");
		renderOrderInfo();
		renderCart();
	}

	private void setBusy(boolean busy) {
		setCursor(Cursor.getPredefinedCursor(busy ? Cursor.WAIT_CURSOR : Cursor.DEFAULT_CURSOR));
	}

	private void renderOrderInfo() {
		txt_orderId.setText(draftId == null ? "" : draftId);
		txt_orderDate.setText(DATE.format(LocalDate.now()));
	}

	private double subTotal() {
		return quote == null ? 0 : quote.subTotal();
	}

	private double orderDiscount() {
		return quote == null ? 0 : quote.orderDiscount();
	}

	private double totalDue() {
		return quote == null ? 0 : quote.totalDue();
	}

	private String appliedPromotionId() {
		return quote == null || quote.appliedPromotion() == null ? null
				: quote.appliedPromotion().promotion().promotionId();
	}

	private static List<CartItem> toItems(Map<String, Integer> cart) {
		List<CartItem> items = new ArrayList<>(cart.size());
		cart.forEach((productId, quantity) -> items.add(new CartItem(productId, quantity)));
		return items;
	}

	private static Map<String, Integer> toCart(List<QuoteLine> lines) {
		Map<String, Integer> result = new LinkedHashMap<>();
		for (QuoteLine line : lines) {
			result.put(line.productId(), line.quantity());
		}
		return result;
	}

	// ======================================================================
	// Khách hàng
	// ======================================================================

	private void onCustomerPhoneChanged() {
		if (customer != null) {
			return;
		}
		String phone = txt_customerPhone.getText().replaceAll("\\D", "");
		if (phone.length() == 10) {
			lookupCustomer(phone);
		}
	}

	private void lookupCustomer(String phone) {
		requests.submit(() -> {
			if (customer != null || !phone.equals(txt_customerPhone.getText().replaceAll("\\D", ""))) {
				return null;
			}
			return new Request<CustomerDto>(() -> api.findCustomerByPhone(phone), found -> {
				if (customer != null) {
					return;
				}
				if (found == null) {
					info("Không tìm thấy khách hàng có số điện thoại \"" + phone + "\"");
				} else {
					info("Đã thêm khách hàng " + found.name());
					setOrderCustomer(found);
				}
			}, error -> Toasts.error("Không thể tìm khách hàng: ", error));
		});
	}

	private void selectDefaultCustomerByHotkey() {
		if (chk_defaultCustomer.isEnabled() && !chk_defaultCustomer.isSelected()) {
			chk_defaultCustomer.doClick();
		}
	}

	/** Chọn khách hàng cho đơn (không đổi được nữa cho tới khi hủy đơn), rồi tính lại khuyến mãi. */
	private void setOrderCustomer(CustomerDto newCustomer) {
		customer = newCustomer;
		selectedPromotionId = null;
		chk_defaultCustomer.setSelected(newCustomer.defaultCustomer());
		chk_defaultCustomer.setEnabled(false);
		renderCustomer();
		refreshQuote();
	}

	private void renderCustomer() {
		for (JTextField item : new JTextField[] { txt_customerPhone, txt_customerRank, txt_customerName }) {
			item.setEnabled(false);
		}
		if (customer == null) {
			return;
		}
		if (customer.defaultCustomer()) {
			txt_customerPhone.setText("");
			txt_customerName.setText("Tài khoản mặc định");
			txt_customerRank.setText("");
		} else {
			txt_customerPhone.setText(customer.phoneNumber() == null ? "" : customer.phoneNumber());
			txt_customerName.setText(customer.name());
			txt_customerRank.setText(customer.rank().displayName());
		}
	}

	private void enableCustomerForm() {
		for (JTextField item : new JTextField[] { txt_customerPhone, txt_customerRank, txt_customerName }) {
			item.setText("");
			item.setEnabled(true);
		}
	}

	// ======================================================================
	// Giỏ hàng & tính tiền
	// ======================================================================

	private void refreshQuote() {
		requestQuote(UnaryOperator.identity(), null);
	}

	/**
	 * Gửi giỏ hàng mới ({@code change} áp lên bản sao giỏ hiện tại) cho server tính tiền.
	 * Giỏ hàng chỉ được cập nhật khi server chấp nhận, nên khi thiếu hàng hay sai mã sản
	 * phẩm thì giỏ giữ nguyên như trước.
	 *
	 * @param change    trả về {@code null} để bỏ qua
	 * @param onApplied chạy sau khi đã cập nhật giỏ hàng, có thể {@code null}
	 */
	private void requestQuote(UnaryOperator<Map<String, Integer>> change, Consumer<QuoteResponse> onApplied) {
		requestQuote(change, onApplied, null);
	}

	/**
	 * Như {@link #requestQuote(UnaryOperator, Consumer)}, kèm mã voucher.
	 * <p>
	 * Mã đang áp dụng mà không còn dùng được (ví dụ bớt hàng làm đơn dưới mức tối thiểu): báo lí do của server, bỏ mã
	 * rồi báo giá lại đúng thay đổi đó không kèm mã.
	 *
	 * @param newVoucher mã thu ngân vừa nhập để thử áp dụng; {@code null} = giữ mã đang áp dụng (nếu có)
	 */
	private void requestQuote(UnaryOperator<Map<String, Integer>> change, Consumer<QuoteResponse> onApplied,
			String newVoucher) {
		requests.submit(() -> {
			if (customer == null) {
				return null;
			}
			if (newVoucher != null && voucherCode != null) {
				// Bấm Áp dụng hai lần: mã đầu đã được nhận
				return null;
			}
			Map<String, Integer> candidate = change.apply(new LinkedHashMap<>(cart));
			if (candidate == null) {
				renderCart();
				return null;
			}
			String voucher = newVoucher != null ? newVoucher : voucherCode;
			QuoteRequest request = new QuoteRequest(customer.customerId(), toItems(candidate), selectedPromotionId,
					voucher);
			return new Request<QuoteResponse>(() -> api.quote(request), result -> {
				cart = toCart(result.lines());
				voucherCode = result.voucher() == null ? null : result.voucher().code();
				applyQuote(result);
				if (onApplied != null) {
					onApplied.accept(result);
				}
			}, error -> {
				if (voucher != null && isVoucherError(error)) {
					voucherCode = null;
					if (newVoucher != null) {
						showVoucherError("Không áp dụng được mã voucher: ", error);
						renderVoucher();
					} else {
						txt_voucher.setText("");
						showVoucherError("Đã bỏ mã voucher " + voucher + ": ", error);
						requestQuote(change, onApplied, null);
					}
					return;
				}
				onQuoteRejected(error);
			});
		});
	}

	private void applyQuote(QuoteResponse result) {
		String previousPromotion = appliedPromotionId();
		quote = result;
		if (result.customer() != null) {
			customer = result.customer();
			renderCustomer();
		}
		renderCart();

		PromotionOption applied = result.appliedPromotion();
		if (applied != null && !applied.promotion().promotionId().equals(previousPromotion)) {
			success("Đã áp dụng khuyến mãi và giảm được " + Money.vnd(applied.discountAmount()));
		}
		if (frame_promotionList.isVisible()) {
			renderPromotionOrderTable();
		}
	}

	private void onQuoteRejected(Throwable error) {
		if (error instanceof ApiException api && api.is(ApiErrorCode.PROMOTION_NOT_APPLICABLE)
				&& selectedPromotionId != null) {
			// Khuyến mãi vừa chọn không còn hợp lệ: quay về để server tự chọn
			selectedPromotionId = null;
			Toasts.error(null, error);
			refreshQuote();
			return;
		}
		showCartError(error);
		renderCart(); // trả lại giá trị cũ nếu người dùng vừa sửa ô số lượng
	}

	private void showCartError(Throwable error) {
		if (error instanceof ApiException api && api.error() != null) {
			ApiError detail = api.error();
			if (api.is(ApiErrorCode.PRODUCT_NOT_FOUND) && detail.productId() != null) {
				info("Không tìm thấy sản phẩm có mã " + detail.productId());
				return;
			}
			if (api.is(ApiErrorCode.INSUFFICIENT_STOCK) && detail.productId() != null) {
				Integer available = detail.available();
				if (available != null && available <= 0) {
					info("Sản phẩm " + detail.productId() + " hiện đã hết");
				} else {
					Notifications.getInstance().show(Notifications.Type.ERROR, "Số lượng sản phẩm không đủ! Sản phẩm "
							+ detail.productId() + " chỉ còn " + (available == null ? "?" : available));
				}
				return;
			}
		}
		Toasts.error(null, error);
	}

	/**
	 * Thêm sản phẩm theo mã gõ hoặc quét: mã sản phẩm ({@code SP...}), ISBN (10 hoặc 13 số, có thể có gạch) hoặc mã
	 * vạch in trên hàng.
	 */
	private void handleAddItem(String rawProductId) {
//        Bắt buộc nhập thông tin khách hàng trước tiên
		if (customer == null) {
			warn("Bạn phải thêm thông tin khách hàng trước tiên");
			return;
		}
		String productId = rawProductId == null ? "" : rawProductId.trim().toUpperCase(Locale.ROOT);
		if (productId.isEmpty()) {
			warn("Vui lòng điền mã sản phẩm");
			return;
		}
		txt_search.setText("");
		if (!productId.startsWith("SP")) {
			// ISBN hoặc mã vạch in trên hàng (giai đoạn 9): hỏi server sản phẩm nào mang mã này rồi thêm như mã SP.
			// Tra trong cùng hàng đợi để quét liên tục vẫn đúng thứ tự.
			String code = rawProductId.trim();
			requests.submit(() -> customer == null ? null
					: new Request<ProductDto>(() -> api.productByCode(code), product -> addToCart(product.productId()),
							error -> showLookupError(code, error)));
			return;
		}
		addToCart(productId);
	}

	/** Không tìm thấy sản phẩm theo ISBN, mã vạch: báo đúng mã đã quét. */
	private void showLookupError(String code, Throwable error) {
		if (error instanceof ApiException api && api.is(ApiErrorCode.PRODUCT_NOT_FOUND)) {
			info("Không tìm thấy sản phẩm có mã, ISBN hoặc mã vạch " + code);
			return;
		}
		Toasts.error(null, error);
	}

	/** Thêm 1 sản phẩm (mã SP) vào giỏ: đã có thì tăng số lượng. */
	private void addToCart(String productId) {
//      Hủy bỏ giá trị tiền khách đưa nếu đã nhập
		setCustomerGive(0);

		AtomicBoolean isNewLine = new AtomicBoolean();
		requestQuote(current -> {
//            Đã có trong giỏ thì tăng số lượng lên 1, chưa có thì thêm mới
			isNewLine.set(!current.containsKey(productId));
			current.merge(productId, 1, Integer::sum);
			return current;
		}, result -> {
			if (!isNewLine.get()) {
				return;
			}
			result.lines().stream().filter(line -> line.productId().equalsIgnoreCase(productId)).findFirst()
					.filter(line -> line.unitDiscount() > 0).ifPresent(line -> info(
							"Sản phẩm này được giảm " + Money.vnd(line.unitDiscount()) + " trên 1 sản phẩm"));
		});
	}

//    Sự kiện nhập sửa số lượng item trong bảng
	private void onCartCellEdited(TableModelEvent evt) {
		if (renderingCart || evt.getType() != TableModelEvent.UPDATE || evt.getColumn() != QUANTITY_COLUMN) {
			return;
		}
		int row = evt.getFirstRow();
		if (quote == null || row < 0 || row >= quote.lines().size()) {
			return;
		}
		QuoteLine line = quote.lines().get(row);
		Object value = tblModel_cart.getValueAt(row, QUANTITY_COLUMN);
		// Xử lí sau khi bảng kết thúc sự kiện sửa ô
		SwingUtilities.invokeLater(() -> changeQuantity(line, value));
	}

	private void changeQuantity(QuoteLine line, Object value) {
		int newValue;
		try {
			newValue = Integer.parseInt(String.valueOf(value).trim());
		} catch (NumberFormatException e) {
			info("Số lượng không hợp lệ");
			renderCart();
			return;
		}
		if (newValue == line.quantity()) {
			return;
		}
		if (newValue < 0) {
			warn("Số lượng không được bé hơn 0");
			renderCart();
			return;
		}
//      Hủy bỏ giá trị tiền khách đưa nếu đã nhập
		setCustomerGive(0);

		String productId = line.productId();
//            Nếu số lượng mới bằng 0 thì xóa khỏi giỏ hàng
		if (newValue == 0 && JOptionPane.showConfirmDialog(this, "Xóa sản phẩm " + productId + " ra khỏi giỏ hàng",
				"Xóa sản phẩm khỏi giỏ", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
			renderCart();
			return;
		}
		requestQuote(current -> {
			if (!current.containsKey(productId)) {
				return null;
			}
			if (newValue == 0) {
				current.remove(productId);
			} else {
				current.put(productId, newValue);
			}
			return current;
		}, null);
	}

	private void renderCart() {
		renderingCart = true;
		try {
			if (tbl_cart.isEditing()) {
				tbl_cart.getCellEditor().cancelCellEditing();
			}
			tblModel_cart.setRowCount(0);
			if (quote != null) {
				for (QuoteLine line : quote.lines()) {
					tblModel_cart.addRow(new Object[] { line.productId(), line.productName(), line.quantity(),
							Money.vnd(line.unitPrice()), String.format("%.2f%%", line.vat()),
							Money.vnd(line.grossAmount()), Money.vnd(line.discountAmount()),
							Money.vnd(line.lineTotal()), promotionNote(line) });
				}
			}
		} finally {
			renderingCart = false;
		}

		lbl_total.setText("Tổng tiền: " + Money.vnd(subTotal()));
		txt_orderDiscount.setText(Money.vnd(orderDiscount()));
		txt_orderPay.setText(Money.vnd(totalDue()));
		renderVoucher();
		renderPromotionNotice();
		calculateOptionCashGive();
		updateCustomerReturn();
	}

	/** Tên khuyến mãi sản phẩm của dòng; hàng khuyến mãi không đổi trả thì ghi rõ để thu ngân báo khách. */
	private static String promotionNote(QuoteLine line) {
		if (line.promotionName() == null) {
			return "";
		}
		return line.returnable() ? line.promotionName() : line.promotionName() + " - không đổi trả";
	}

	/**
	 * Dòng thông báo dưới giỏ hàng: khuyến mãi hoá đơn đang áp dụng, khuyến mãi khách gần đạt (mua thêm bao nhiêu)
	 * và số dòng hàng khuyến mãi không đổi trả.
	 */
	private void renderPromotionNotice() {
		if (quote == null || customer == null) {
			lbl_notification.setText("");
			lbl_notification.setToolTipText(null);
			return;
		}
		List<String> parts = new ArrayList<>();
		PromotionOption applied = quote.appliedPromotion();
		if (applied != null) {
			parts.add("Đang áp dụng \"" + applied.promotion().name() + "\": giảm "
					+ Money.vnd(applied.discountAmount()));
		}
		VoucherApplied voucher = quote.voucher();
		if (voucher != null) {
			parts.add("Voucher " + voucher.code() + ": giảm " + Money.vnd(voucher.discountAmount())
					+ (voucher.combinable() ? "" : " (thay khuyến mãi hoá đơn)"));
		}
		String better = betterPromotionHint(quote);
		if (better != null) {
			parts.add(better);
		}
		if (quote.promotionHints() != null && !quote.promotionHints().isEmpty()) {
			PromotionHint hint = quote.promotionHints().get(0);
			parts.add("Mua thêm " + Money.vnd(hint.missingAmount()) + " để được giảm "
					+ Money.vnd(hint.discountAmount()) + " (" + hint.promotion().name() + ")");
		}
		long locked = quote.lines().stream().filter(line -> !line.returnable()).count();
		if (locked > 0) {
			parts.add(locked + " sản phẩm khuyến mãi không đổi trả, hãy báo khách");
		}
		String text = String.join(" | ", parts);
		lbl_notification.setText(text);
		lbl_notification.setToolTipText(text.isEmpty() ? null : text);
	}

	private static String discountValue(PromotionDto promotion) {
		return Promotion_GUI.describe(promotion);
	}

	// ======================================================================
	// Voucher
	// ======================================================================

	private static boolean isVoucherError(Throwable error) {
		return error instanceof ApiException api
				&& (api.is(ApiErrorCode.VOUCHER_NOT_APPLICABLE) || api.is(ApiErrorCode.VOUCHER_ENTRY_LOCKED));
	}

	/** Báo lí do server không nhận mã (thông báo cụ thể: đã dùng ở đâu, còn thiếu bao nhiêu...). */
	private static void showVoucherError(String prefix, Throwable error) {
		String detail = error instanceof ApiException api && api.error() != null && api.error().detail() != null
				? api.error().detail()
				: Toasts.message(error);
		Notifications.getInstance().show(Notifications.Type.ERROR, 7000, prefix + detail);
	}

	/** Gợi ý bỏ mã khi khuyến mãi hoá đơn tự động giảm nhiều hơn voucher (voucher không dùng chung được). */
	static String betterPromotionHint(QuoteResponse quote) {
		PromotionOption better = quote == null || quote.voucher() == null ? null : quote.betterPromotion();
		if (better == null) {
			return null;
		}
		return "Khuyến mãi \"" + better.promotion().name() + "\" giảm " + Money.vnd(better.discountAmount())
				+ ", nhiều hơn voucher (" + Money.vnd(quote.voucher().discountAmount()) + "): bỏ mã?";
	}

	private void focusVoucher() {
		if (tbl_cart.isEditing()) {
			tbl_cart.getCellEditor().cancelCellEditing();
		}
		keyDispatcher.resetBuffer();
		txt_voucher.requestFocusInWindow();
		txt_voucher.selectAll();
	}

	/** Enter trong ô voucher hoặc bấm "Áp dụng": kiểm tra định dạng tại máy rồi nhờ server báo giá kèm mã. */
	private void applyVoucherInput() {
		if (voucherCode != null) {
			info("Hoá đơn đã có mã voucher " + voucherCode + ". Mỗi hoá đơn tối đa một mã: bấm \"Bỏ\" để đổi mã khác");
			return;
		}
		if (customer == null) {
			warn("Bạn phải thêm thông tin khách hàng trước tiên");
			return;
		}
		if (cart.isEmpty()) {
			warn("Hãy thêm sản phẩm trước khi áp dụng voucher");
			return;
		}
		String text = txt_voucher.getText();
		VoucherCodes.InputCheck check = VoucherCodes.checkInput(text);
		if (!check.sendable()) {
			warn(check.message());
			txt_voucher.requestFocusInWindow();
			txt_voucher.selectAll();
			return;
		}
		if (check == VoucherCodes.InputCheck.PROBABLY_MISTYPED) {
			// Mã của đối tác có thể có dạng này: vẫn gửi server kiểm tra
			warn(check.message());
		}
		String code = text.strip();
		requestQuote(UnaryOperator.identity(), result -> {
			VoucherApplied applied = result.voucher();
			if (applied == null) {
				return;
			}
			success("Đã áp dụng voucher " + applied.code() + ": giảm " + Money.vnd(applied.discountAmount()));
			String better = betterPromotionHint(result);
			if (better != null) {
				info(better);
			}
			focusSearch();
		}, code);
	}

	private void removeVoucher() {
		if (voucherCode == null) {
			txt_voucher.setText("");
			renderVoucher();
			return;
		}
		String removed = voucherCode;
		voucherCode = null;
		txt_voucher.setText("");
		requestQuote(UnaryOperator.identity(), result -> info("Đã bỏ mã voucher " + removed));
	}

	/** Ô voucher: có mã đang áp dụng thì hiện mã đó (không sửa được), số tiền giảm ở dòng dưới. */
	private void renderVoucher() {
		// Đã bỏ mã mà báo giá lại chưa thành công: không hiện số giảm của báo giá cũ
		VoucherApplied applied = quote == null || voucherCode == null ? null : quote.voucher();
		if (voucherCode != null) {
			txt_voucher.setText(applied != null ? applied.code() : voucherCode);
		}
		txt_voucher.setEditable(voucherCode == null);
		btn_voucherApply.setEnabled(voucherCode == null);
		updateVoucherRemove();
		txt_voucherDiscount.setText(Money.vnd(applied == null ? 0 : applied.discountAmount()));
		String tooltip = applied == null ? null
				: applied.batchName() + (applied.description() == null || applied.description().isBlank() ? ""
						: ": " + applied.description());
		txt_voucher.setToolTipText(tooltip != null ? tooltip
				: "Mỗi hoá đơn tối đa một mã. Enter hoặc bấm \"Áp dụng\" để kiểm tra mã");
		txt_voucherDiscount.setToolTipText(tooltip);
	}

	private void updateVoucherRemove() {
		btn_voucherRemove.setEnabled(voucherCode != null || !txt_voucher.getText().isEmpty());
	}

	/**
	 * Mã voucher của báo giá đang hiển thị khớp với mã thu ngân đang áp dụng. Không khớp khi thu ngân vừa bỏ (hoặc máy
	 * vừa bỏ) mã mà báo giá lại chưa thành công: khi đó số tiền trên màn hình còn là của báo giá cũ.
	 */
	private boolean voucherMatchesQuote() {
		String quoted = quote == null || quote.voucher() == null ? null : quote.voucher().code();
		return Objects.equals(voucherCode, quoted);
	}

	// ======================================================================
	// Thanh toán bằng tiền mặt
	// ======================================================================

	private boolean isAtmPayment() {
		return cmb_orderPaymentMethod.getSelectedIndex() == 1;
	}

	private void setCustomerGive(double value) {
		txt_orderCustomerGive.setText(value > 0 ? String.valueOf(Math.round(value)) : "");
	}

	private void onCustomerGiveChanged() {
		String digits = txt_orderCustomerGive.getText().replaceAll("\\D", "");
		if (digits.length() > 13) {
			digits = digits.substring(0, 13);
		}
		customerGive = digits.isEmpty() ? 0 : Double.parseDouble(digits);
		updateCustomerReturn();
	}

	private void updateCustomerReturn() {
		if (isAtmPayment()) {
			txt_orderCustomerReturn.setText("");
			return;
		}
		txt_orderCustomerReturn.setText(customerGive == 0 ? "0" : Money.vnd(Math.round(customerGive - totalDue())));
	}

	private void enableUserCash() {
		for (JButton item : btnOptionsList) {
			item.setEnabled(true);
		}
		btn_insert000.setEnabled(true);
		txt_orderCustomerGive.setEnabled(true);
		txt_orderCustomerReturn.setEnabled(true);
		setCustomerGive(0);
		calculateOptionCashGive();
		updateCustomerReturn();
	}

	private void disableUserCash() {
		for (JButton item : btnOptionsList) {
			item.setText("-");
			item.setEnabled(false);
		}
		btn_insert000.setEnabled(false);

		txt_orderCustomerGive.setText("");
		txt_orderCustomerGive.setEnabled(false);
		txt_orderCustomerReturn.setText("");
		txt_orderCustomerReturn.setEnabled(false);
	}

//    Tính toán gợi ý số tiền khách đưa dựa vào 9 mệnh giá tiền
	private void calculateOptionCashGive() {
		if (isAtmPayment()) {
			return;
		}
		double orderPay = totalDue();
		if (orderPay <= 0) {
			Arrays.stream(btnOptionsList).forEach(item -> {
				item.setText("-");
				item.setVisible(false);
				item.setMnemonic(0);
			});
			return;
		}

//        Tính toán các giá trị gợi ý dựa vào mảng số tiền + loại bỏ giá trị trùng lặp, sắp xếp tăng dần
		TreeSet<Double> values = new TreeSet<>();
		for (int item : CASH_ROUND_VALUES) {
			values.add(orderPay + (item - orderPay % item));
		}

		int index = 0;
		for (Double value : values) {
			if (index >= btnOptionsList.length) {
				break;
			}
			btnOptionsList[index].setText(String.format("%.0fk (%d)", value / 1000, index + 1));
			btnOptionsList[index].setVisible(true);
//            Phím tắt Alt + 1..9
			btnOptionsList[index].setMnemonic(KeyEvent.VK_1 + index);
			index++;
		}

//      Khi tổng tiền chẵn nghìn thì nút đầu là đúng số tiền phải trả
		if (Math.round(orderPay) % 1000 == 0) {
			btnOptionsList[0].setText(String.format("%.0fk (1)", orderPay / 1000));
		}

//        Ẩn đi các nút không có giá trị
		for (; index < btnOptionsList.length; index++) {
			btnOptionsList[index].setVisible(false);
			btnOptionsList[index].setText("0");
			btnOptionsList[index].setMnemonic(0);
		}
	}

	// ======================================================================
	// Thanh toán
	// ======================================================================

	private boolean orderValidate(boolean checkCustomerGive) {
		// Nếu chưa có khách hàng sẽ cảnh báo
		if (customer == null) {
			warn("Bạn chưa thêm thông tin khách hàng");
			return false;
		}
		// Nếu chưa có sản phẩm sẽ cảnh báo
		if (cart.isEmpty()) {
			warn("Bạn chưa thêm sản phẩm vào danh sách!");
			return false;
		}
		if (checkCustomerGive && !isAtmPayment()) {
			if (txt_orderCustomerGive.getText().isBlank()) {
				warn("Vui lòng nhập số tiền khách đã đưa!");
				return false;
			}
			if (customerGive + 1e-6 < totalDue()) {
				warn("Tiền khách đưa ít hơn số tiền cần thanh toán!");
				return false;
			}
		}
		return true;
	}

	private void handleCreateOrder() {
		if (checkoutPending || !orderValidate(true)) {
			return;
		}
		if (voucherCode == null && !txt_voucher.getText().isBlank()) {
			// Thu ngân gõ mã nhưng chưa áp dụng: không thanh toán khi khách tưởng đã được giảm
			warn("Mã voucher trong ô chưa được áp dụng: bấm \"Áp dụng\" hoặc \"Bỏ\" trước khi thanh toán");
			focusVoucher();
			return;
		}
		checkoutPending = true;
		requests.submit(() -> {
			// Kiểm tra lại vì các yêu cầu trước trong hàng đợi có thể đã đổi giỏ hàng
			if (!orderValidate(true)) {
				checkoutPending = false;
				return null;
			}
			if (!voucherMatchesQuote()) {
				// Không gửi mã thu ngân đã bỏ (hay bỏ qua mã đang áp dụng) theo báo giá cũ
				checkoutPending = false;
				warn("Số tiền trên màn hình chưa cập nhật theo mã voucher hiện tại. Đang tính lại tiền, kiểm tra rồi "
						+ "thanh toán lại");
				refreshQuote();
				return null;
			}
			boolean atm = isAtmPayment();
			// Gửi đúng khuyến mãi đang hiển thị để số tiền thu khớp với màn hình
			CheckoutRequest request = new CheckoutRequest(customer.customerId(), toItems(cart), appliedPromotionId(),
					atm ? PaymentMethod.ATM : PaymentMethod.CASH, atm ? null : customerGive, draftId,
					RegisterPreference.current(), voucherCode);
			return new Request<BillDto>(() -> api.checkout(request), this::onCheckoutCompleted, error -> {
				checkoutPending = false;
				onCheckoutFailed(error);
			});
		});
	}

	private void onCheckoutCompleted(BillDto bill) {
		String message = "Đã tạo thành công đơn hàng " + bill.orderId();
		if (bill.paymentMethod() == PaymentMethod.CASH) {
			message += ". Tiền trả lại: " + Money.vnd(bill.change());
		}
		Notifications.getInstance().show(Notifications.Type.SUCCESS, 5000, message);
		// Đơn đã lưu trên server: làm mới màn hình trước, lỗi in hóa đơn không ảnh hưởng tới đơn
		resetOrder();
		exportBill(bill);
	}

	private void onCheckoutFailed(Throwable error) {
		if (error instanceof ApiException api) {
			if (api.is(ApiErrorCode.INSUFFICIENT_STOCK) || api.is(ApiErrorCode.PRODUCT_NOT_FOUND)) {
				showCartError(error);
				return;
			}
			if (api.is(ApiErrorCode.DRAFT_NOT_FOUND)) {
				draftId = null;
				renderOrderInfo();
				Notifications.getInstance().show(Notifications.Type.ERROR, 5000,
						"Đơn lưu tạm này đã được xử lí hoặc đã bị xóa. Bạn có thể thanh toán lại như một đơn mới.");
				return;
			}
			if (api.is(ApiErrorCode.PROMOTION_NOT_APPLICABLE)) {
				selectedPromotionId = null;
				Toasts.error(null, error);
				refreshQuote();
				return;
			}
			if (isVoucherError(error)) {
				// Mã vừa được dùng ở quầy khác, hết hạn...: bỏ mã, báo giá lại để thu ngân xem số tiền mới
				String dropped = voucherCode;
				voucherCode = null;
				txt_voucher.setText("");
				showVoucherError("Chưa thanh toán, đã bỏ mã voucher" + (dropped == null ? "" : " " + dropped)
						+ ". Kiểm tra lại số tiền rồi thanh toán lại: ", error);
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

	/** Quầy máy này nhớ không còn thuộc cửa hàng (nhân viên chuyển cửa hàng, quầy bị chuyển...). */
	private static boolean isRegisterFieldError(ApiException error) {
		ApiError body = error.error();
		return error.is(ApiErrorCode.VALIDATION_FAILED) && body != null && body.errors() != null
				&& body.errors().containsKey("registerId");
	}

	/** Xuất hóa đơn PDF và mở bằng trình xem mặc định (chạy nền). */
	private void exportBill(BillDto bill) {
		Background.run(() -> {
			Path file = BillPdfWriter.write(bill);
			return BillPdfWriter.open(file) ? null : file;
		}, notOpened -> {
			if (notOpened != null) {
				info("Đã lưu hóa đơn tại " + notOpened);
			}
		}, error -> Toasts.error("Đơn hàng " + bill.orderId() + " đã được lưu nhưng không thể xuất file hóa đơn: ",
				error));
	}

	// ======================================================================
	// Khuyến mãi hóa đơn
	// ======================================================================

	private void renderPromotionOrderTable() {
		DefaultTableModel model = new DefaultTableModel(
				new String[] { "Mã khuyến mãi", "Tên chương trình", "Mức giảm, điều kiện", "Số tiền giảm" }, 0) {
			private static final long serialVersionUID = -3854913882503520360L;

			@Override
			public boolean isCellEditable(int row, int column) {
				return false;
			}
		};
		List<PromotionOption> options = quote == null ? List.of() : quote.availablePromotions();
		String applied = appliedPromotionId();
		int appliedRow = -1;
		for (PromotionOption option : options) {
			PromotionDto promotion = option.promotion();
			if (promotion.promotionId().equals(applied)) {
				appliedRow = model.getRowCount();
			}
			model.addRow(new Object[] { promotion.promotionId(), promotion.name(), discountValue(promotion),
					Money.vnd(option.discountAmount()) });
		}
		tbl_promotionList.setModel(model);
		alignRight(tbl_promotionList, 2, 3);
		if (appliedRow >= 0) {
			tbl_promotionList.setRowSelectionInterval(appliedRow, appliedRow);
		}
	}

	// ======================================================================
	// Đơn lưu tạm
	// ======================================================================

	private String selectedDraftId() {
		int row = tbl_savedOrder.getSelectedRow();
		return row < 0 ? null : String.valueOf(tbl_savedOrder.getValueAt(row, 0));
	}

	private void renderSavedOrderTable(Runnable onLoaded) {
		requests.submit(() -> new Request<List<DraftSummaryDto>>(api::drafts, drafts -> {
			DefaultTableModel model = new DefaultTableModel(new String[] { "Mã hóa đơn", "Tên khách hàng", "Ngày tạo" },
					0) {
				private static final long serialVersionUID = 4691613957800485075L;

				@Override
				public boolean isCellEditable(int row, int column) {
					return false;
				}
			};
			for (DraftSummaryDto draft : drafts) {
				model.addRow(new Object[] { draft.orderId(), draft.customerName(),
						draft.createdAt() == null ? "" : DATE_TIME.format(draft.createdAt()) });
			}
			tbl_savedOrder.setModel(model);
			draftDetails.clear();
			renderDraftDetail(null);
			// Đơn tạm đang xử lí đã bị xóa ở máy khác
			if (draftId != null && drafts.stream().noneMatch(draft -> draft.orderId().equals(draftId))) {
				draftId = null;
				renderOrderInfo();
			}
			if (onLoaded != null) {
				onLoaded.run();
			}
		}, error -> Toasts.error("Không thể tải danh sách đơn lưu tạm: ", error)));
	}

	private void onDraftRowSelected() {
		String id = selectedDraftId();
		if (id == null) {
			return;
		}
		DraftDto cached = draftDetails.get(id);
		if (cached != null) {
			renderDraftDetail(cached);
			return;
		}
		requests.submit(() -> new Request<DraftDto>(() -> api.draft(id), draft -> {
			draftDetails.put(id, draft);
			if (id.equals(selectedDraftId())) {
				renderDraftDetail(draft);
			}
		}, error -> Toasts.error("Không thể tải chi tiết đơn lưu tạm: ", error)));
	}

	private void renderDraftDetail(DraftDto draft) {
		DefaultTableModel model = new DefaultTableModel(new String[] { "Tên sản phẩm", "Số lượng" }, 0) {
			private static final long serialVersionUID = 1L;

			@Override
			public boolean isCellEditable(int row, int column) {
				return false;
			}
		};
		if (draft != null) {
			for (DraftLineDto line : draft.lines()) {
				model.addRow(new Object[] { line.productName(), line.quantity() });
			}
		}
		tbl_saveOrderDetail.setModel(model);
	}

	private void loadSavedOrder(String id) {
		requests.submit(() -> {
			if (!cart.isEmpty()) {
				return null;
			}
			return new Request<LoadedDraft>(() -> {
				DraftDto draft = api.draft(id);
				List<CartItem> items = draft.lines().stream()
						.map(line -> new CartItem(line.productId(), line.quantity())).toList();
				// Tính lại theo giá và khuyến mãi tại thời điểm xử lí; mã voucher chỉ được nhớ, không giữ chỗ
				String code = draft.voucherCode();
				if (code != null && !code.isBlank()) {
					try {
						return new LoadedDraft(draft,
								api.quote(new QuoteRequest(draft.customer().customerId(), items, null, code)), null);
					} catch (ApiException e) {
						if (!isVoucherError(e)) {
							throw e;
						}
						String problem = e.error() != null && e.error().detail() != null ? e.error().detail()
								: e.getMessage();
						return new LoadedDraft(draft,
								api.quote(new QuoteRequest(draft.customer().customerId(), items, null)), problem);
					}
				}
				return new LoadedDraft(draft,
						api.quote(new QuoteRequest(draft.customer().customerId(), items, null)), null);
			}, loaded -> {
				draftId = loaded.draft().orderId();
				selectedPromotionId = null;
				voucherCode = loaded.quote().voucher() == null ? null : loaded.quote().voucher().code();
				txt_voucher.setText("");
				// Sửa lỗi: bản cũ lấy khách hàng của đơn đang trống thay vì của đơn tạm
				customer = loaded.draft().customer();
				chk_defaultCustomer.setSelected(customer.defaultCustomer());
				chk_defaultCustomer.setEnabled(false);
				renderCustomer();
				cart = toCart(loaded.quote().lines());
				quote = null;
				applyQuote(loaded.quote());
				renderOrderInfo();
				frame_savedOrder.setVisible(false);
				frame_savedOrder.dispose();
				info("Đã tải lên thông tin của hóa đơn " + draftId);
				if (loaded.voucherProblem() != null) {
					Notifications.getInstance().show(Notifications.Type.WARNING, 7000, "Mã voucher "
							+ loaded.draft().voucherCode() + " của đơn tạm không còn dùng được, đã bỏ mã: "
							+ loaded.voucherProblem());
				}
			}, error -> {
				if (error instanceof ApiException api
						&& (api.is(ApiErrorCode.INSUFFICIENT_STOCK) || api.is(ApiErrorCode.PRODUCT_NOT_FOUND))) {
					warn("Không thể xử lí đơn tạm " + id + " vì sản phẩm đã thay đổi:");
					showCartError(error);
				} else {
					Toasts.error("Không thể xử lí đơn tạm " + id + ": ", error);
				}
			});
		});
	}

	// ======================================================================
	// Tiện ích
	// ======================================================================

	private void focusSearch() {
		if (tbl_cart.isEditing()) {
			tbl_cart.getCellEditor().cancelCellEditing();
		}
		txt_search.setText("");
		txt_search.requestFocusInWindow();
		keyDispatcher.resetBuffer();
	}

	private static void alignRight(JTable table, int... columns) {
		DefaultTableCellRenderer rightAlign = new DefaultTableCellRenderer();
		rightAlign.setHorizontalAlignment(JLabel.RIGHT);
		for (int column : columns) {
			if (column < table.getColumnModel().getColumnCount()) {
				table.getColumnModel().getColumn(column).setCellRenderer(rightAlign);
			}
		}
	}

	private static DocumentListener onChange(Runnable action) {
		return new DocumentListener() {
			@Override
			public void insertUpdate(DocumentEvent e) {
				action.run();
			}

			@Override
			public void removeUpdate(DocumentEvent e) {
				action.run();
			}

			@Override
			public void changedUpdate(DocumentEvent e) {
				action.run();
			}
		};
	}

	private static void info(String message) {
		Notifications.getInstance().show(Notifications.Type.INFO, message);
	}

	private static void warn(String message) {
		Notifications.getInstance().show(Notifications.Type.WARNING, message);
	}

	private static void success(String message) {
		Notifications.getInstance().show(Notifications.Type.SUCCESS, message);
	}

	/**
	 * This method is called from within the constructor to initialize the form.
	 * WARNING: Do NOT modify this code. The content of this method is always
	 * regenerated by the Form Editor.
	 */
	// <editor-fold defaultstate="collapsed" desc="Generated
	// Code">//GEN-BEGIN:initComponents
	@SuppressWarnings("serial")
	private void initComponents() {

		frame_savedOrder = new javax.swing.JFrame();
		lbl_savedOrderTitle = new javax.swing.JLabel();
		pnl_savedOrderControl = new javax.swing.JPanel();
		btn_savedOrderSelect = new javax.swing.JButton();
		btn_savedOrderDelete = new javax.swing.JButton();
		btn_savedOrderDeleteAll = new javax.swing.JButton();
		pnl_main = new javax.swing.JPanel();
		scr_savedOrders = new javax.swing.JScrollPane();
		tbl_savedOrder = new javax.swing.JTable();
		scr_savedOrderDetail = new javax.swing.JScrollPane();
		tbl_saveOrderDetail = new javax.swing.JTable();
		frame_promotionList = new javax.swing.JFrame();
		lbl_promotionList = new javax.swing.JLabel();
		pnl_promotionControl = new javax.swing.JPanel();
		btn_promotionSelect = new javax.swing.JButton();
		btn_promotionSelectBest = new javax.swing.JButton();
		src_promotionList = new javax.swing.JScrollPane();
		tbl_promotionList = new javax.swing.JTable();
		splitPane_main = new javax.swing.JSplitPane();
		pnl_left = new javax.swing.JPanel();
		pnl_header = new javax.swing.JPanel();
		txt_search = new javax.swing.JTextField();
		btn_search = new javax.swing.JButton();
		pnl_cart = new javax.swing.JPanel();
		scr_cart = new javax.swing.JScrollPane();
		tbl_cart = new javax.swing.JTable();
		pnl_cartFooter = new javax.swing.JPanel();
		lbl_total = new javax.swing.JLabel();
		lbl_notification = new javax.swing.JLabel();
		pnl_right = new javax.swing.JPanel();
		pnl_info = new javax.swing.JPanel();
		pnl_customerInfo = new javax.swing.JPanel();
		pnl_customerDefault = new javax.swing.JPanel();
		chk_defaultCustomer = new javax.swing.JCheckBox();
		pnl_customerPhone = new javax.swing.JPanel();
		lbl_customerPhone = new javax.swing.JLabel();
		txt_customerPhone = new javax.swing.JTextField();
		pnl_customerName = new javax.swing.JPanel();
		lbl_customerName = new javax.swing.JLabel();
		txt_customerName = new javax.swing.JTextField();
		pnl_customerRank = new javax.swing.JPanel();
		lbl_customerRank = new javax.swing.JLabel();
		txt_customerRank = new javax.swing.JTextField();
		filler1 = new javax.swing.Box.Filler(new java.awt.Dimension(0, 5), new java.awt.Dimension(0, 5),
				new java.awt.Dimension(32767, 5));
		pnl_orderInfo = new javax.swing.JPanel();
		pnl_orderId = new javax.swing.JPanel();
		lbl_orderId = new javax.swing.JLabel();
		txt_orderId = new javax.swing.JTextField();
		pnl_orderDate = new javax.swing.JPanel();
		lbl_orderDate = new javax.swing.JLabel();
		txt_orderDate = new javax.swing.JTextField();
		pnl_discount = new javax.swing.JPanel();
		lbl_orderDiscount = new javax.swing.JLabel();
		txt_orderDiscount = new javax.swing.JTextField();
		pnl_orderPay = new javax.swing.JPanel();
		lbl_orderPay = new javax.swing.JLabel();
		txt_orderPay = new javax.swing.JTextField();
		pnl_orderPaymentMethod = new javax.swing.JPanel();
		lbl_orderPaymentMethod = new javax.swing.JLabel();
		cmb_orderPaymentMethod = new javax.swing.JComboBox<>();
		pnl_orderCustomerGive = new javax.swing.JPanel();
		lbl_orderCustomerGive = new javax.swing.JLabel();
		txt_orderCustomerGive = new javax.swing.JTextField();
		btn_insert000 = new javax.swing.JButton();
		pnl_orderCustomerGiveOptions = new javax.swing.JPanel();
		btn_option1 = new javax.swing.JButton();
		btn_option2 = new javax.swing.JButton();
		btn_option3 = new javax.swing.JButton();
		btn_option4 = new javax.swing.JButton();
		btn_option5 = new javax.swing.JButton();
		btn_option6 = new javax.swing.JButton();
		btn_option7 = new javax.swing.JButton();
		btn_option8 = new javax.swing.JButton();
		btn_option9 = new javax.swing.JButton();
		pnl_orderCustomerReturn = new javax.swing.JPanel();
		lbl_orderCustomerReturn = new javax.swing.JLabel();
		txt_orderCustomerReturn = new javax.swing.JTextField();
		pnl_control = new javax.swing.JPanel();
		pnl_btnGroup = new javax.swing.JPanel();
		btn_save = new javax.swing.JButton();
		btn_viewSaves = new javax.swing.JButton();
		btn_cancle = new javax.swing.JButton();
		btn_promotion = new javax.swing.JButton();
		pnl_btnMain = new javax.swing.JPanel();
		btn_submit = new javax.swing.JButton();

		frame_savedOrder.setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
		frame_savedOrder.setTitle("Xử lí đơn lưu tạm");
		frame_savedOrder.setAlwaysOnTop(true);
		frame_savedOrder.setMinimumSize(new java.awt.Dimension(800, 400));
		frame_savedOrder.setResizable(false);
		frame_savedOrder.setType(java.awt.Window.Type.POPUP);

		lbl_savedOrderTitle.setFont(
				lbl_savedOrderTitle.getFont().deriveFont(lbl_savedOrderTitle.getFont().getStyle() | java.awt.Font.BOLD,
						lbl_savedOrderTitle.getFont().getSize() + 6));
		lbl_savedOrderTitle.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
		lbl_savedOrderTitle.setText("Danh sách hóa đơn đã lưu tạm");
		lbl_savedOrderTitle.setHorizontalTextPosition(javax.swing.SwingConstants.CENTER);
		frame_savedOrder.getContentPane().add(lbl_savedOrderTitle, java.awt.BorderLayout.NORTH);

		pnl_savedOrderControl.setMinimumSize(new java.awt.Dimension(10, 50));

		btn_savedOrderSelect.setText("Xử lí đơn");
		btn_savedOrderSelect.putClientProperty(FlatClientProperties.STYLE,
				"" + "background:$Menu.background;" + "foreground:$Menu.foreground;");
		btn_savedOrderSelect.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_savedOrderSelectActionPerformed(evt);
			}
		});
		pnl_savedOrderControl.add(btn_savedOrderSelect);

		btn_savedOrderDelete.setText("Xóa đơn");
		btn_savedOrderDelete.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_savedOrderDeleteActionPerformed(evt);
			}
		});
		pnl_savedOrderControl.add(btn_savedOrderDelete);

		btn_savedOrderDeleteAll.setText("Xóa toàn bộ đơn tạm của tôi");
		btn_savedOrderDeleteAll.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_savedOrderDeleteAllActionPerformed(evt);
			}
		});
		pnl_savedOrderControl.add(btn_savedOrderDeleteAll);

		frame_savedOrder.getContentPane().add(pnl_savedOrderControl, java.awt.BorderLayout.SOUTH);

		pnl_main.setLayout(new javax.swing.BoxLayout(pnl_main, javax.swing.BoxLayout.LINE_AXIS));

		scr_savedOrders.setBorder(javax.swing.BorderFactory.createEmptyBorder(5, 5, 5, 5));

		tbl_savedOrder.setModel(new javax.swing.table.DefaultTableModel(
				new Object[][] { { "1", "2", "3" }, { "2", "3", "5" }, { "1", "4", "6" }, { null, null, null } },
				new String[] { "Mã hóa đơn", "Tên khách hàng", "Ngày tạo" }));
		tbl_savedOrder.setCellEditor(null);
		tbl_savedOrder.setEditingColumn(0);
		tbl_savedOrder.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
		tbl_savedOrder.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
		scr_savedOrders.setViewportView(tbl_savedOrder);

		pnl_main.add(scr_savedOrders);

		scr_savedOrderDetail.setMaximumSize(new java.awt.Dimension(300, 32767));

		tbl_saveOrderDetail.setModel(new javax.swing.table.DefaultTableModel(
				new Object[][] { { null, null }, { null, null }, { null, null }, { null, null } },
				new String[] { "Tên sản phẩm", "Số lượng" }));
		tbl_saveOrderDetail.setRequestFocusEnabled(false);
		tbl_saveOrderDetail.setRowSelectionAllowed(false);
		tbl_saveOrderDetail.setShowVerticalLines(true);
		scr_savedOrderDetail.setViewportView(tbl_saveOrderDetail);

		pnl_main.add(scr_savedOrderDetail);

		frame_savedOrder.getContentPane().add(pnl_main, java.awt.BorderLayout.CENTER);

		frame_promotionList.setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
		frame_promotionList.setTitle("Chọn khuyến mãi");
		frame_promotionList.setAlwaysOnTop(true);
		frame_promotionList.setMinimumSize(new java.awt.Dimension(600, 400));
		frame_promotionList.setResizable(false);
		frame_promotionList.setType(java.awt.Window.Type.POPUP);

		lbl_promotionList.setFont(
				lbl_promotionList.getFont().deriveFont(lbl_promotionList.getFont().getStyle() | java.awt.Font.BOLD,
						lbl_promotionList.getFont().getSize() + 6));
		lbl_promotionList.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
		lbl_promotionList.setText("Danh sách khuyến mãi có thể áp dụng");
		lbl_promotionList.setHorizontalTextPosition(javax.swing.SwingConstants.CENTER);
		frame_promotionList.getContentPane().add(lbl_promotionList, java.awt.BorderLayout.NORTH);

		pnl_promotionControl.setMinimumSize(new java.awt.Dimension(10, 50));

		btn_promotionSelect.setText("Lựa chọn");
		btn_submit.putClientProperty(FlatClientProperties.STYLE,
				"" + "background:$Menu.background;" + "foreground:$Menu.foreground;");
		btn_promotionSelect.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_promotionSelectActionPerformed(evt);
			}
		});
		pnl_promotionControl.add(btn_promotionSelect);

		btn_promotionSelectBest.setText("Lựa chọn tốt nhất");
		btn_submit.putClientProperty(FlatClientProperties.STYLE,
				"" + "background:$Menu.background;" + "foreground:$Menu.foreground;");
		btn_promotionSelectBest.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_promotionSelectBestActionPerformed(evt);
			}
		});
		pnl_promotionControl.add(btn_promotionSelectBest);

		frame_promotionList.getContentPane().add(pnl_promotionControl, java.awt.BorderLayout.SOUTH);

		tbl_promotionList.setModel(new javax.swing.table.DefaultTableModel(
				new Object[][] { { null, null, null }, { null, null, null }, { null, null, null },
						{ null, null, null } },
				new String[] { "Mã khuyến mãi", "Khuyến mãi theo", "Giá trị khuyến mãi" }));
		src_promotionList.setViewportView(tbl_promotionList);

		frame_promotionList.getContentPane().add(src_promotionList, java.awt.BorderLayout.CENTER);

		setFocusCycleRoot(true);
		addAncestorListener(new javax.swing.event.AncestorListener() {
			public void ancestorAdded(javax.swing.event.AncestorEvent evt) {
				formAncestorAdded(evt);
			}

			public void ancestorMoved(javax.swing.event.AncestorEvent evt) {
			}

			public void ancestorRemoved(javax.swing.event.AncestorEvent evt) {
				formAncestorRemoved(evt);
			}
		});
		setLayout(new java.awt.BorderLayout());

		splitPane_main.setResizeWeight(0.7);
		splitPane_main.setMinimumSize(new java.awt.Dimension(1305, 768));

		pnl_left.setMinimumSize(new java.awt.Dimension(600, 59));
		pnl_left.setPreferredSize(new java.awt.Dimension(900, 768));
		pnl_left.setLayout(new java.awt.BorderLayout());

		pnl_header.setPreferredSize(new java.awt.Dimension(1366, 50));
		pnl_header.setLayout(new javax.swing.BoxLayout(pnl_header, javax.swing.BoxLayout.LINE_AXIS));

		txt_search.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã SP, ISBN hoặc mã vạch (ESC)");
		txt_search.addKeyListener(new java.awt.event.KeyAdapter() {
			public void keyPressed(java.awt.event.KeyEvent evt) {
				txt_searchKeyPressed(evt);
			}
		});
		pnl_header.add(txt_search);

		btn_search.setText("Thêm");
		btn_search.setMaximumSize(new java.awt.Dimension(100, 50));
		btn_search.setMinimumSize(new java.awt.Dimension(100, 50));
		btn_search.setPreferredSize(new java.awt.Dimension(100, 50));
		btn_search.putClientProperty(FlatClientProperties.STYLE,
				"" + "background:$Menu.background;" + "foreground:$Menu.foreground;");
		btn_search.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_searchActionPerformed(evt);
			}
		});
		pnl_header.add(btn_search);

		pnl_left.add(pnl_header, java.awt.BorderLayout.NORTH);

		pnl_cart.setLayout(new java.awt.BorderLayout());

		tbl_cart.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
		scr_cart.setViewportView(tbl_cart);

		pnl_cart.add(scr_cart, java.awt.BorderLayout.CENTER);

		pnl_cartFooter.setPreferredSize(new java.awt.Dimension(800, 60));
		pnl_cartFooter.setLayout(new java.awt.BorderLayout());

		lbl_total.setHorizontalAlignment(javax.swing.SwingConstants.TRAILING);
		lbl_total.setText("Tổng tiền");
		lbl_total.setToolTipText("");
		lbl_total.setHorizontalTextPosition(javax.swing.SwingConstants.RIGHT);
		pnl_cartFooter.add(lbl_total, java.awt.BorderLayout.CENTER);

		lbl_notification.setFont(
				lbl_notification.getFont().deriveFont((lbl_notification.getFont().getStyle() | java.awt.Font.ITALIC),
						lbl_notification.getFont().getSize() - 4));
		lbl_notification.setForeground(new java.awt.Color(0, 153, 255));
		lbl_notification.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
		lbl_notification.setPreferredSize(new java.awt.Dimension(0, 20));
		pnl_cartFooter.add(lbl_notification, java.awt.BorderLayout.PAGE_END);

		pnl_cart.add(pnl_cartFooter, java.awt.BorderLayout.PAGE_END);

		pnl_left.add(pnl_cart, java.awt.BorderLayout.CENTER);

		splitPane_main.setLeftComponent(pnl_left);

		pnl_right.setMaximumSize(new java.awt.Dimension(500, 2147483647));
		pnl_right.setMinimumSize(new java.awt.Dimension(300, 657));
		pnl_right.setPreferredSize(new java.awt.Dimension(400, 768));
		pnl_right.setLayout(new java.awt.BorderLayout());

		pnl_info.setLayout(new javax.swing.BoxLayout(pnl_info, javax.swing.BoxLayout.Y_AXIS));

		pnl_customerInfo
				.setBorder(javax.swing.BorderFactory.createCompoundBorder(
						javax.swing.BorderFactory.createTitledBorder(null, "Thông tin khách hàng",
								javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION,
								javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Segoe UI", 1, 14),
								new java.awt.Color(71, 118, 185)),
						javax.swing.BorderFactory.createEmptyBorder(5, 5, 5, 5))); // NOI18N
		pnl_customerInfo.setPreferredSize(new java.awt.Dimension(500, 150));
		pnl_customerInfo.setLayout(new javax.swing.BoxLayout(pnl_customerInfo, javax.swing.BoxLayout.Y_AXIS));

		pnl_customerDefault.setMaximumSize(new java.awt.Dimension(2147483647, 40));
		pnl_customerDefault.setPreferredSize(new java.awt.Dimension(561, 40));
		pnl_customerDefault.setLayout(new java.awt.BorderLayout());

		chk_defaultCustomer.setText("Khách hàng mặc định (F6)");
		chk_defaultCustomer.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				chk_defaultCustomerActionPerformed(evt);
			}
		});
		pnl_customerDefault.add(chk_defaultCustomer, java.awt.BorderLayout.CENTER);

		pnl_customerInfo.add(pnl_customerDefault);

		pnl_customerPhone.setMaximumSize(new java.awt.Dimension(2147483647, 40));
		pnl_customerPhone.setPreferredSize(new java.awt.Dimension(561, 40));
		pnl_customerPhone.setLayout(new javax.swing.BoxLayout(pnl_customerPhone, javax.swing.BoxLayout.LINE_AXIS));

		lbl_customerPhone.setText("Số điện thoại");
		lbl_customerPhone.setMinimumSize(new java.awt.Dimension(130, 40));
		lbl_customerPhone.setPreferredSize(new java.awt.Dimension(130, 40));
		pnl_customerPhone.add(lbl_customerPhone);

		txt_customerPhone.setMaximumSize(new java.awt.Dimension(99999, 35));
		txt_customerPhone.setMinimumSize(new java.awt.Dimension(100, 35));
		txt_customerPhone.setPreferredSize(new java.awt.Dimension(30, 30));
		pnl_customerPhone.add(txt_customerPhone);

		pnl_customerInfo.add(pnl_customerPhone);

		pnl_customerName.setMaximumSize(new java.awt.Dimension(2147483647, 40));
		pnl_customerName.setPreferredSize(new java.awt.Dimension(561, 40));
		pnl_customerName.setLayout(new javax.swing.BoxLayout(pnl_customerName, javax.swing.BoxLayout.LINE_AXIS));

		lbl_customerName.setText("Họ và tên");
		lbl_customerName.setMinimumSize(new java.awt.Dimension(130, 40));
		lbl_customerName.setPreferredSize(new java.awt.Dimension(130, 40));
		pnl_customerName.add(lbl_customerName);

		txt_customerName.setEditable(false);
		txt_customerName.setMaximumSize(new java.awt.Dimension(99999, 35));
		txt_customerName.setMinimumSize(new java.awt.Dimension(100, 35));
		txt_customerName.setPreferredSize(new java.awt.Dimension(30, 30));
		pnl_customerName.add(txt_customerName);

		pnl_customerInfo.add(pnl_customerName);

		pnl_customerRank.setMaximumSize(new java.awt.Dimension(2147483647, 40));
		pnl_customerRank.setPreferredSize(new java.awt.Dimension(561, 40));
		pnl_customerRank.setLayout(new javax.swing.BoxLayout(pnl_customerRank, javax.swing.BoxLayout.LINE_AXIS));

		lbl_customerRank.setText("Hạng thành viên");
		lbl_customerRank.setMinimumSize(new java.awt.Dimension(130, 40));
		lbl_customerRank.setPreferredSize(new java.awt.Dimension(130, 40));
		pnl_customerRank.add(lbl_customerRank);

		txt_customerRank.setEditable(false);
		txt_customerRank.setMaximumSize(new java.awt.Dimension(99999, 35));
		txt_customerRank.setMinimumSize(new java.awt.Dimension(100, 35));
		txt_customerRank.setPreferredSize(new java.awt.Dimension(30, 30));
		pnl_customerRank.add(txt_customerRank);

		pnl_customerInfo.add(pnl_customerRank);

		pnl_info.add(pnl_customerInfo);
		pnl_info.add(filler1);

		pnl_orderInfo
				.setBorder(javax.swing.BorderFactory.createCompoundBorder(
						javax.swing.BorderFactory.createTitledBorder(null, "Thông tin hóa đơn",
								javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION,
								javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Segoe UI", 1, 14),
								new java.awt.Color(71, 118, 185)),
						javax.swing.BorderFactory.createEmptyBorder(5, 5, 5, 5))); // NOI18N
		pnl_orderInfo.setMaximumSize(new java.awt.Dimension(100019, 420));
		pnl_orderInfo.setPreferredSize(new java.awt.Dimension(500, 300));
		pnl_orderInfo.setLayout(new javax.swing.BoxLayout(pnl_orderInfo, javax.swing.BoxLayout.Y_AXIS));

		pnl_orderId.setMaximumSize(new java.awt.Dimension(99999, 40));
		pnl_orderId.setPreferredSize(new java.awt.Dimension(561, 40));
		pnl_orderId.setLayout(new javax.swing.BoxLayout(pnl_orderId, javax.swing.BoxLayout.LINE_AXIS));

		lbl_orderId.setText("Mã hóa đơn");
		lbl_orderId.setMinimumSize(new java.awt.Dimension(130, 40));
		lbl_orderId.setPreferredSize(new java.awt.Dimension(130, 40));
		pnl_orderId.add(lbl_orderId);

		txt_orderId.setEditable(false);
		txt_orderId.setMaximumSize(new java.awt.Dimension(99999, 35));
		txt_orderId.setMinimumSize(new java.awt.Dimension(100, 35));
		txt_orderId.setPreferredSize(new java.awt.Dimension(30, 30));
		pnl_orderId.add(txt_orderId);

		pnl_orderInfo.add(pnl_orderId);

		pnl_orderDate.setMaximumSize(new java.awt.Dimension(99999, 40));
		pnl_orderDate.setPreferredSize(new java.awt.Dimension(561, 40));
		pnl_orderDate.setLayout(new javax.swing.BoxLayout(pnl_orderDate, javax.swing.BoxLayout.LINE_AXIS));

		lbl_orderDate.setText("Ngày tạo");
		lbl_orderDate.setMinimumSize(new java.awt.Dimension(130, 40));
		lbl_orderDate.setPreferredSize(new java.awt.Dimension(130, 40));
		pnl_orderDate.add(lbl_orderDate);

		txt_orderDate.setEditable(false);
		txt_orderDate.setMaximumSize(new java.awt.Dimension(99999, 35));
		txt_orderDate.setMinimumSize(new java.awt.Dimension(100, 35));
		txt_orderDate.setPreferredSize(new java.awt.Dimension(30, 30));
		pnl_orderDate.add(txt_orderDate);

		pnl_orderInfo.add(pnl_orderDate);

		pnl_discount.setMaximumSize(new java.awt.Dimension(99999, 40));
		pnl_discount.setPreferredSize(new java.awt.Dimension(561, 40));
		pnl_discount.setLayout(new javax.swing.BoxLayout(pnl_discount, javax.swing.BoxLayout.LINE_AXIS));

		lbl_orderDiscount.setText("Chiết khấu");
		lbl_orderDiscount.setMinimumSize(new java.awt.Dimension(130, 40));
		lbl_orderDiscount.setPreferredSize(new java.awt.Dimension(130, 40));
		pnl_discount.add(lbl_orderDiscount);

		txt_orderDiscount.setEditable(false);
		txt_orderDiscount.setMaximumSize(new java.awt.Dimension(99999, 35));
		txt_orderDiscount.setMinimumSize(new java.awt.Dimension(100, 35));
		txt_orderDiscount.setPreferredSize(new java.awt.Dimension(30, 30));
		pnl_discount.add(txt_orderDiscount);

		pnl_orderInfo.add(pnl_discount);

		pnl_orderPay.setMaximumSize(new java.awt.Dimension(99999, 40));
		pnl_orderPay.setPreferredSize(new java.awt.Dimension(561, 40));
		pnl_orderPay.setLayout(new javax.swing.BoxLayout(pnl_orderPay, javax.swing.BoxLayout.LINE_AXIS));

		lbl_orderPay.setFont(lbl_orderPay.getFont().deriveFont(lbl_orderPay.getFont().getStyle() | java.awt.Font.BOLD));
		lbl_orderPay.setForeground(new java.awt.Color(71, 118, 185));
		lbl_orderPay.setText("Khách phải trả");
		lbl_orderPay.setMinimumSize(new java.awt.Dimension(130, 40));
		lbl_orderPay.setPreferredSize(new java.awt.Dimension(130, 40));
		pnl_orderPay.add(lbl_orderPay);

		txt_orderPay.setEditable(false);
		txt_orderPay.setFont(txt_orderPay.getFont().deriveFont(txt_orderPay.getFont().getStyle() | java.awt.Font.BOLD,
				txt_orderPay.getFont().getSize() + 4));
		txt_orderPay.setForeground(new java.awt.Color(0, 102, 255));
		txt_orderPay.setMaximumSize(new java.awt.Dimension(99999, 35));
		txt_orderPay.setMinimumSize(new java.awt.Dimension(100, 35));
		txt_orderPay.setPreferredSize(new java.awt.Dimension(30, 30));
		pnl_orderPay.add(txt_orderPay);

		pnl_orderInfo.add(pnl_orderPay);

		pnl_orderPaymentMethod.setMaximumSize(new java.awt.Dimension(99999, 40));
		pnl_orderPaymentMethod.setPreferredSize(new java.awt.Dimension(561, 40));
		pnl_orderPaymentMethod
				.setLayout(new javax.swing.BoxLayout(pnl_orderPaymentMethod, javax.swing.BoxLayout.LINE_AXIS));

		lbl_orderPaymentMethod.setText("Phương thức");
		lbl_orderPaymentMethod.setMinimumSize(new java.awt.Dimension(130, 40));
		lbl_orderPaymentMethod.setPreferredSize(new java.awt.Dimension(130, 40));
		pnl_orderPaymentMethod.add(lbl_orderPaymentMethod);

		cmb_orderPaymentMethod.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "Tiền mặt", "ATM" }));
		cmb_orderPaymentMethod.setMaximumSize(new java.awt.Dimension(99999, 35));
		cmb_orderPaymentMethod.setMinimumSize(new java.awt.Dimension(100, 35));
		cmb_orderPaymentMethod.setPreferredSize(new java.awt.Dimension(30, 30));
		pnl_orderPaymentMethod.add(cmb_orderPaymentMethod);

		pnl_orderInfo.add(pnl_orderPaymentMethod);

		pnl_orderCustomerGive.setMaximumSize(new java.awt.Dimension(99999, 40));
		pnl_orderCustomerGive.setPreferredSize(new java.awt.Dimension(561, 40));
		pnl_orderCustomerGive
				.setLayout(new javax.swing.BoxLayout(pnl_orderCustomerGive, javax.swing.BoxLayout.LINE_AXIS));

		lbl_orderCustomerGive.setText("Tiền khách đưa");
		lbl_orderCustomerGive.setMinimumSize(new java.awt.Dimension(130, 40));
		lbl_orderCustomerGive.setPreferredSize(new java.awt.Dimension(130, 40));
		pnl_orderCustomerGive.add(lbl_orderCustomerGive);

		txt_orderCustomerGive.setMaximumSize(new java.awt.Dimension(99999, 35));
		txt_orderCustomerGive.setMinimumSize(new java.awt.Dimension(100, 35));
		txt_orderCustomerGive.setPreferredSize(new java.awt.Dimension(30, 30));
		pnl_orderCustomerGive.add(txt_orderCustomerGive);

		btn_insert000.setText("000");
		btn_insert000.setMaximumSize(new java.awt.Dimension(72, 40));
		btn_insert000.setMinimumSize(new java.awt.Dimension(72, 40));
		btn_insert000.setPreferredSize(new java.awt.Dimension(72, 40));
		btn_insert000.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_insert000ActionPerformed(evt);
			}
		});
		pnl_orderCustomerGive.add(btn_insert000);

		pnl_orderInfo.add(pnl_orderCustomerGive);

		pnl_orderCustomerGiveOptions.setMaximumSize(new java.awt.Dimension(99999, 100));
		pnl_orderCustomerGiveOptions.setMinimumSize(new java.awt.Dimension(236, 100));
		pnl_orderCustomerGiveOptions.setPreferredSize(new java.awt.Dimension(561, 100));
		pnl_orderCustomerGiveOptions.setLayout(new java.awt.GridLayout(3, 3, 5, 5));

		btn_option1.setFont(btn_option1.getFont().deriveFont(btn_option1.getFont().getSize() - 2f));
		btn_option1.setText("Gợi ý 1");
		btn_option1.setMaximumSize(new java.awt.Dimension(72, 40));
		btn_option1.setMinimumSize(new java.awt.Dimension(72, 35));
		btn_option1.setPreferredSize(new java.awt.Dimension(72, 35));
		pnl_orderCustomerGiveOptions.add(btn_option1);

		btn_option2.setFont(btn_option2.getFont().deriveFont(btn_option2.getFont().getSize() - 2f));
		btn_option2.setMnemonic('2');
		btn_option2.setText("Gợi ý 2");
		btn_option2.setMaximumSize(new java.awt.Dimension(72, 40));
		btn_option2.setMinimumSize(new java.awt.Dimension(72, 35));
		btn_option2.setPreferredSize(new java.awt.Dimension(72, 35));
		pnl_orderCustomerGiveOptions.add(btn_option2);

		btn_option3.setFont(btn_option3.getFont().deriveFont(btn_option3.getFont().getSize() - 2f));
		btn_option3.setText("Gợi ý 3");
		btn_option3.setMaximumSize(new java.awt.Dimension(72, 40));
		btn_option3.setMinimumSize(new java.awt.Dimension(72, 35));
		btn_option3.setPreferredSize(new java.awt.Dimension(72, 35));
		pnl_orderCustomerGiveOptions.add(btn_option3);

		btn_option4.setFont(btn_option4.getFont().deriveFont(btn_option4.getFont().getSize() - 2f));
		btn_option4.setText("Gợi ý 4");
		btn_option4.setMaximumSize(new java.awt.Dimension(72, 40));
		btn_option4.setMinimumSize(new java.awt.Dimension(72, 35));
		btn_option4.setPreferredSize(new java.awt.Dimension(72, 35));
		pnl_orderCustomerGiveOptions.add(btn_option4);

		btn_option5.setFont(btn_option5.getFont().deriveFont(btn_option5.getFont().getSize() - 2f));
		btn_option5.setText("Gợi ý 5");
		btn_option5.setMaximumSize(new java.awt.Dimension(72, 40));
		btn_option5.setMinimumSize(new java.awt.Dimension(72, 35));
		btn_option5.setPreferredSize(new java.awt.Dimension(72, 35));
		pnl_orderCustomerGiveOptions.add(btn_option5);

		btn_option6.setFont(btn_option6.getFont().deriveFont(btn_option6.getFont().getSize() - 2f));
		btn_option6.setText("Gợi ý 6");
		btn_option6.setMaximumSize(new java.awt.Dimension(72, 40));
		btn_option6.setMinimumSize(new java.awt.Dimension(72, 35));
		btn_option6.setPreferredSize(new java.awt.Dimension(72, 35));
		pnl_orderCustomerGiveOptions.add(btn_option6);

		btn_option7.setFont(btn_option7.getFont().deriveFont(btn_option7.getFont().getSize() - 2f));
		btn_option7.setText("Gợi ý 7");
		btn_option7.setMaximumSize(new java.awt.Dimension(72, 40));
		btn_option7.setMinimumSize(new java.awt.Dimension(72, 35));
		btn_option7.setPreferredSize(new java.awt.Dimension(72, 35));
		pnl_orderCustomerGiveOptions.add(btn_option7);

		btn_option8.setFont(btn_option8.getFont().deriveFont(btn_option8.getFont().getSize() - 2f));
		btn_option8.setText("Gợi ý 8");
		btn_option8.setMaximumSize(new java.awt.Dimension(72, 40));
		btn_option8.setMinimumSize(new java.awt.Dimension(72, 35));
		btn_option8.setPreferredSize(new java.awt.Dimension(72, 35));
		pnl_orderCustomerGiveOptions.add(btn_option8);

		btn_option9.setFont(btn_option9.getFont().deriveFont(btn_option9.getFont().getSize() - 2f));
		btn_option9.setText("Gợi ý 8");
		btn_option9.setMaximumSize(new java.awt.Dimension(72, 40));
		btn_option9.setMinimumSize(new java.awt.Dimension(72, 35));
		btn_option9.setPreferredSize(new java.awt.Dimension(72, 35));
		pnl_orderCustomerGiveOptions.add(btn_option9);

		pnl_orderInfo.add(pnl_orderCustomerGiveOptions);

		pnl_orderCustomerReturn.setMaximumSize(new java.awt.Dimension(99999, 40));
		pnl_orderCustomerReturn.setPreferredSize(new java.awt.Dimension(561, 40));
		pnl_orderCustomerReturn
				.setLayout(new javax.swing.BoxLayout(pnl_orderCustomerReturn, javax.swing.BoxLayout.LINE_AXIS));

		lbl_orderCustomerReturn.setText("Tiền thừa");
		lbl_orderCustomerReturn.setMinimumSize(new java.awt.Dimension(130, 40));
		lbl_orderCustomerReturn.setPreferredSize(new java.awt.Dimension(130, 40));
		pnl_orderCustomerReturn.add(lbl_orderCustomerReturn);

		txt_orderCustomerReturn.setEditable(false);
		txt_orderCustomerReturn.setMaximumSize(new java.awt.Dimension(99999, 35));
		txt_orderCustomerReturn.setMinimumSize(new java.awt.Dimension(100, 35));
		txt_orderCustomerReturn.setPreferredSize(new java.awt.Dimension(30, 30));
		pnl_orderCustomerReturn.add(txt_orderCustomerReturn);

		pnl_orderInfo.add(pnl_orderCustomerReturn);

		pnl_info.add(pnl_orderInfo);

		pnl_right.add(pnl_info, java.awt.BorderLayout.CENTER);

		pnl_control.setLayout(new javax.swing.BoxLayout(pnl_control, javax.swing.BoxLayout.PAGE_AXIS));

		pnl_btnGroup.setBorder(javax.swing.BorderFactory.createEmptyBorder(5, 5, 5, 5));
		pnl_btnGroup.setPreferredSize(new java.awt.Dimension(281, 100));
		pnl_btnGroup.setLayout(new java.awt.GridLayout(2, 2, 5, 5));

		btn_save.setText("LƯU TẠM (F2)");
		btn_save.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_saveActionPerformed(evt);
			}
		});
		pnl_btnGroup.add(btn_save);

		btn_viewSaves.setText("XỨ LÍ ĐƠN TẠM (F3)");
		btn_viewSaves.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_viewSavesActionPerformed(evt);
			}
		});
		pnl_btnGroup.add(btn_viewSaves);

		btn_cancle.setText("HỦY (F4)");
		btn_cancle.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_cancleActionPerformed(evt);
			}
		});
		pnl_btnGroup.add(btn_cancle);

		btn_promotion.setText("KHUYẾN MÃI (F5)");
		btn_promotion.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_promotionActionPerformed(evt);
			}
		});
		pnl_btnGroup.add(btn_promotion);

		pnl_control.add(pnl_btnGroup);

		pnl_btnMain.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 5, 5, 5));
		pnl_btnMain.setPreferredSize(new java.awt.Dimension(561, 50));
		pnl_btnMain.setLayout(new java.awt.BorderLayout());

		btn_submit.setFont(btn_submit.getFont().deriveFont((float) 18));
		btn_submit.setText("THANH TOÁN (F1)");
		btn_submit.putClientProperty(FlatClientProperties.STYLE,
				"" + "background:$Menu.background;" + "foreground:$Menu.foreground;");
		btn_submit.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent evt) {
				btn_submitActionPerformed(evt);
			}
		});
		pnl_btnMain.add(btn_submit, java.awt.BorderLayout.CENTER);

		pnl_control.add(pnl_btnMain);

		pnl_right.add(pnl_control, java.awt.BorderLayout.SOUTH);

		splitPane_main.setRightComponent(pnl_right);

		add(splitPane_main, java.awt.BorderLayout.CENTER);
	}// </editor-fold>//GEN-END:initComponents

	private void btn_cancleActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_cancleActionPerformed
		String question = draftId == null ? "Bạn có muốn hủy hóa đơn hiện tại?"
				: "Bạn có muốn hủy hóa đơn lưu tạm " + draftId + "? Đơn lưu tạm sẽ bị xóa.";
		if (JOptionPane.showConfirmDialog(this, question, "Xác nhận hủy hóa đơn",
				JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
			return;
		}
		if (draftId == null) {
			info("Đã hủy thành công hóa đơn");
			resetOrder();
			return;
		}
		String id = draftId;
		requests.submit(() -> new Request<String>(() -> {
			api.deleteDraft(id);
			return id;
		}, deleted -> {
			info("Đã hủy thành công hóa đơn lưu tạm");
			resetOrder();
		}, error -> {
			if (error instanceof ApiException api && api.is(ApiErrorCode.DRAFT_NOT_FOUND)) {
				info("Đơn lưu tạm " + id + " đã không còn, đã hủy hóa đơn hiện tại");
				resetOrder();
			} else {
				Toasts.error("Không thể hủy đơn lưu tạm: ", error);
			}
		}));
	}// GEN-LAST:event_btn_cancleActionPerformed

	private void btn_searchActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_searchActionPerformed
		handleAddItem(txt_search.getText());
	}// GEN-LAST:event_btn_searchActionPerformed

	private void txt_searchKeyPressed(java.awt.event.KeyEvent evt) {// GEN-FIRST:event_txt_searchKeyPressed
		if (evt.getKeyCode() == KeyEvent.VK_ENTER) {
			handleAddItem(txt_search.getText());
		}
	}// GEN-LAST:event_txt_searchKeyPressed

	private void btn_submitActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_submitActionPerformed
		handleCreateOrder();
	}// GEN-LAST:event_btn_submitActionPerformed

	private void btn_viewSavesActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_viewSavesActionPerformed
//        Căn giữa theo ứng dụng lớn
		frame_savedOrder.setLocationRelativeTo(Application.app);
		renderSavedOrderTable(() -> frame_savedOrder.setVisible(true));
	}// GEN-LAST:event_btn_viewSavesActionPerformed

	private void btn_savedOrderSelectActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_savedOrderSelectActionPerformed
		if (!cart.isEmpty()) {
			Notifications.getInstance().show(Notifications.Type.WARNING, 3000,
					"Đơn hàng hiện tại vẫn chưa xử lí xong, hãy hoàn thành hoặc hủy bỏ đơn hiện tại để xử lí đơn lưu tạm");
			return;
		}
		String orderID = selectedDraftId();
//        Nếu đang không chọn dòng nào thì thông báo
		if (orderID == null) {
			info("Vui lòng chọn hóa đơn muốn xử lí");
			return;
		}
		loadSavedOrder(orderID);
	}// GEN-LAST:event_btn_savedOrderSelectActionPerformed

	private void btn_savedOrderDeleteActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_savedOrderDeleteActionPerformed
		String orderID = selectedDraftId();
//        Nếu đang không chọn dòng nào thì thông báo
		if (orderID == null) {
			info("Vui lòng chọn hóa đơn muốn xử lí");
			return;
		}
		if (JOptionPane.showConfirmDialog(frame_savedOrder,
				String.format("Bạn có muốn xóa đơn hàng đã lưu tạm này? (%s)", orderID), "Xóa đơn lưu tạm",
				JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
			return;
		}
		requests.submit(() -> new Request<String>(() -> {
			api.deleteDraft(orderID);
			return orderID;
		}, deleted -> {
			success("Đã xóa thành công đơn lưu tạm " + orderID);
			renderSavedOrderTable(null);
		}, error -> Toasts.error("Không thể xóa đơn lưu tạm " + orderID + ": ", error)));
	}// GEN-LAST:event_btn_savedOrderDeleteActionPerformed

	private void btn_saveActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_saveActionPerformed
		if (!orderValidate(false)) {
			return;
		}
		if (JOptionPane.showConfirmDialog(Application.app, "Bạn có muốn lưu tạm hóa đơn này để xử lí sau không?",
				"Xác nhận lưu tạm", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
			return;
		}
		requests.submit(() -> {
			if (!orderValidate(false)) {
				return null;
			}
			// Đơn tạm chỉ nhớ mã voucher đang áp dụng, không giữ chỗ mã
			DraftRequest request = new DraftRequest(customer.customerId(), toItems(cart), voucherCode);
			String id = draftId;
			// Giới hạn số đơn tạm (mỗi nhân viên) do server kiểm tra
			return new Request<DraftDto>(() -> id == null ? api.createDraft(request) : api.updateDraft(id, request),
					saved -> {
						success("Đã lưu tạm thành công đơn hàng " + saved.orderId());
						resetOrder();
					}, error -> {
						if (error instanceof ApiException api && api.is(ApiErrorCode.DRAFT_NOT_FOUND)) {
							draftId = null;
							renderOrderInfo();
							Notifications.getInstance().show(Notifications.Type.ERROR, 5000,
									"Đơn lưu tạm này đã được xử lí ở nơi khác, hãy lưu lại như một đơn mới");
						} else {
							Toasts.error("Không thể lưu tạm hóa đơn: ", error);
						}
					});
		});
	}// GEN-LAST:event_btn_saveActionPerformed

	private void btn_savedOrderDeleteAllActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_savedOrderDeleteAllActionPerformed
		if (JOptionPane.showConfirmDialog(frame_savedOrder,
				"Bạn có muốn xóa toàn bộ đơn lưu tạm do bạn tạo (Không thể phục hồi)?", "Xóa đơn lưu tạm",
				JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
			return;
		}
		requests.submit(() -> new Request<Integer>(api::deleteMyDrafts, deleted -> {
			success("Đã xóa " + deleted + " đơn lưu tạm của bạn");
			renderSavedOrderTable(null);
		}, error -> Toasts.error("Không thể xóa đơn lưu tạm: ", error)));
	}// GEN-LAST:event_btn_savedOrderDeleteAllActionPerformed

	private void btn_promotionSelectActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_promotionSelectActionPerformed
		int row = tbl_promotionList.getSelectedRow();
		if (row == -1) {
			// Sửa lỗi: bản cũ vẫn chạy tiếp và văng lỗi khi chưa chọn dòng nào
			info("Vui lòng chọn khuyến mãi muốn áp dụng");
			return;
		}
		selectedPromotionId = String.valueOf(tbl_promotionList.getValueAt(row, 0));
		requestQuote(UnaryOperator.identity(), result -> frame_promotionList.dispose());
	}// GEN-LAST:event_btn_promotionSelectActionPerformed

	private void btn_promotionActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_promotionActionPerformed
		if (customer == null) {
			info("Bạn phải thêm thông tin khách hàng để làm hành động này");
			return;
		}
		if (customer.defaultCustomer()) {
			info("Khách hàng mặc định không thể sử dụng khuyến mãi trên hóa đơn");
			return;
		}
		renderPromotionOrderTable();
		frame_promotionList.setLocationRelativeTo(Application.app);
		frame_promotionList.setVisible(true);
	}// GEN-LAST:event_btn_promotionActionPerformed

	private void btn_promotionSelectBestActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_promotionSelectBestActionPerformed
		selectedPromotionId = null;
		requestQuote(UnaryOperator.identity(), result -> frame_promotionList.dispose());
	}// GEN-LAST:event_btn_promotionSelectBestActionPerformed

	private void btn_insert000ActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_insert000ActionPerformed
		if (customerGive > 0 && customerGive < 1e9) {
			setCustomerGive(customerGive * 1000);
		}
	}// GEN-LAST:event_btn_insert000ActionPerformed

	/*
	 * Chỉ bắt phím tắt/mã vạch khi màn hình Bán hàng đang hiển thị
	 */
	private void formAncestorAdded(javax.swing.event.AncestorEvent evt) {// GEN-FIRST:event_formAncestorAdded
		keyDispatcher.install();
		cashBar.refresh();
		SwingUtilities.invokeLater(txt_search::requestFocusInWindow);
	}// GEN-LAST:event_formAncestorAdded

	private void formAncestorRemoved(javax.swing.event.AncestorEvent evt) {// GEN-FIRST:event_formAncestorRemoved
		keyDispatcher.uninstall();
	}// GEN-LAST:event_formAncestorRemoved

	private void chk_defaultCustomerActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_chk_defaultCustomerActionPerformed
		if (!chk_defaultCustomer.isSelected() || customer != null) {
			return;
		}
		chk_defaultCustomer.setEnabled(false);
		requests.submit(() -> {
			if (customer != null) {
				return null;
			}
			return new Request<CustomerDto>(api::defaultCustomer, this::setOrderCustomer, error -> {
				chk_defaultCustomer.setSelected(false);
				chk_defaultCustomer.setEnabled(true);
				Toasts.error("Không thể chọn khách hàng mặc định: ", error);
			});
		});
	}// GEN-LAST:event_chk_defaultCustomerActionPerformed

	// Variables declaration - do not modify//GEN-BEGIN:variables
	private javax.swing.JButton btn_cancle;
	private javax.swing.JButton btn_insert000;
	private javax.swing.JButton btn_option1;
	private javax.swing.JButton btn_option2;
	private javax.swing.JButton btn_option3;
	private javax.swing.JButton btn_option4;
	private javax.swing.JButton btn_option5;
	private javax.swing.JButton btn_option6;
	private javax.swing.JButton btn_option7;
	private javax.swing.JButton btn_option8;
	private javax.swing.JButton btn_option9;
	private javax.swing.JButton btn_promotion;
	private javax.swing.JButton btn_promotionSelect;
	private javax.swing.JButton btn_promotionSelectBest;
	private javax.swing.JButton btn_save;
	private javax.swing.JButton btn_savedOrderDelete;
	private javax.swing.JButton btn_savedOrderDeleteAll;
	private javax.swing.JButton btn_savedOrderSelect;
	private javax.swing.JButton btn_search;
	private javax.swing.JButton btn_submit;
	private javax.swing.JButton btn_viewSaves;
	private javax.swing.JCheckBox chk_defaultCustomer;
	private javax.swing.JComboBox<String> cmb_orderPaymentMethod;
	private javax.swing.Box.Filler filler1;
	private javax.swing.JFrame frame_promotionList;
	private javax.swing.JFrame frame_savedOrder;
	private javax.swing.JLabel lbl_customerName;
	private javax.swing.JLabel lbl_customerPhone;
	private javax.swing.JLabel lbl_customerRank;
	private javax.swing.JLabel lbl_notification;
	private javax.swing.JLabel lbl_orderCustomerGive;
	private javax.swing.JLabel lbl_orderCustomerReturn;
	private javax.swing.JLabel lbl_orderDate;
	private javax.swing.JLabel lbl_orderDiscount;
	private javax.swing.JLabel lbl_orderId;
	private javax.swing.JLabel lbl_orderPay;
	private javax.swing.JLabel lbl_orderPaymentMethod;
	private javax.swing.JLabel lbl_promotionList;
	private javax.swing.JLabel lbl_savedOrderTitle;
	private javax.swing.JLabel lbl_total;
	private javax.swing.JPanel pnl_btnGroup;
	private javax.swing.JPanel pnl_btnMain;
	private javax.swing.JPanel pnl_cart;
	private javax.swing.JPanel pnl_cartFooter;
	private javax.swing.JPanel pnl_control;
	private javax.swing.JPanel pnl_customerDefault;
	private javax.swing.JPanel pnl_customerInfo;
	private javax.swing.JPanel pnl_customerName;
	private javax.swing.JPanel pnl_customerPhone;
	private javax.swing.JPanel pnl_customerRank;
	private javax.swing.JPanel pnl_discount;
	private javax.swing.JPanel pnl_header;
	private javax.swing.JPanel pnl_info;
	private javax.swing.JPanel pnl_left;
	private javax.swing.JPanel pnl_main;
	private javax.swing.JPanel pnl_orderCustomerGive;
	private javax.swing.JPanel pnl_orderCustomerGiveOptions;
	private javax.swing.JPanel pnl_orderCustomerReturn;
	private javax.swing.JPanel pnl_orderDate;
	private javax.swing.JPanel pnl_orderId;
	private javax.swing.JPanel pnl_orderInfo;
	private javax.swing.JPanel pnl_orderPay;
	private javax.swing.JPanel pnl_orderPaymentMethod;
	private javax.swing.JPanel pnl_promotionControl;
	private javax.swing.JPanel pnl_right;
	private javax.swing.JPanel pnl_savedOrderControl;
	private javax.swing.JScrollPane scr_cart;
	private javax.swing.JScrollPane scr_savedOrderDetail;
	private javax.swing.JScrollPane scr_savedOrders;
	private javax.swing.JSplitPane splitPane_main;
	private javax.swing.JScrollPane src_promotionList;
	private javax.swing.JTable tbl_cart;
	private javax.swing.JTable tbl_promotionList;
	private javax.swing.JTable tbl_saveOrderDetail;
	private javax.swing.JTable tbl_savedOrder;
	private javax.swing.JTextField txt_customerName;
	private javax.swing.JTextField txt_customerPhone;
	private javax.swing.JTextField txt_customerRank;
	private javax.swing.JTextField txt_orderCustomerGive;
	private javax.swing.JTextField txt_orderCustomerReturn;
	private javax.swing.JTextField txt_orderDate;
	private javax.swing.JTextField txt_orderDiscount;
	private javax.swing.JTextField txt_orderId;
	private javax.swing.JTextField txt_orderPay;
	private javax.swing.JTextField txt_search;
	// End of variables declaration//GEN-END:variables

}
