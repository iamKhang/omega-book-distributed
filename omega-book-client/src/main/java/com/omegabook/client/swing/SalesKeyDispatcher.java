package com.omegabook.client.swing;

import java.awt.Component;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.util.Map;
import java.util.function.Consumer;

import javax.swing.JComponent;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;

/**
 * Bắt phím tắt và mã vạch ở màn hình Bán hàng (thay cho jnativehook).
 * <p>
 * Chỉ hoạt động khi màn hình đang hiển thị và cửa sổ chính đang được chọn, nên không
 * còn bắt phím của ứng dụng khác hay của màn hình khác như bản cũ. Máy quét mã vạch
 * hoạt động như bàn phím: gõ {@code SP} + các chữ số rồi Enter.
 * <p>
 * Mã vạch in trên sách, hàng hoá (ISBN, EAN/GTIN: 8 tới 14 chữ số, ISBN-10 có thể kết thúc bằng X) chỉ được bắt khi
 * con trỏ KHÔNG ở ô nhập chữ hay bảng (đang ở nút, vùng trống...): ô số điện thoại, tiền khách đưa, số lượng trong
 * bảng cần nhận chữ số như thường. Quét vào ô tìm sản phẩm thì ô đó tự tra (mã sản phẩm, ISBN hoặc mã vạch).
 */
public final class SalesKeyDispatcher implements KeyEventDispatcher {

	/** Client property đánh dấu ô nhập không bị bắt phím, xem {@link #passThrough}. */
	public static final String PASS_THROUGH = "SalesKeyDispatcher.passThrough";

	private final Component owner;
	private final Component searchField;
	private final Map<Integer, Runnable> hotkeys;
	private final Consumer<String> onBarcode;
	private final StringBuilder buffer = new StringBuilder();
	/** {@link #buffer} đang gom mã vạch chữ số (không phải {@code SP...}). */
	private boolean digits;
	private boolean installed;

	/**
	 * @param owner       màn hình Bán hàng
	 * @param searchField ô nhập mã sản phẩm: khi đang ở ô này, Enter do chính ô xử lí
	 * @param hotkeys     mã phím ({@link KeyEvent#VK_F1}...) và hành động tương ứng
	 * @param onBarcode   được gọi với mã sản phẩm quét được
	 */
	public SalesKeyDispatcher(Component owner, Component searchField, Map<Integer, Runnable> hotkeys,
			Consumer<String> onBarcode) {
		this.owner = owner;
		this.searchField = searchField;
		this.hotkeys = Map.copyOf(hotkeys);
		this.onBarcode = onBarcode;
	}

	public void install() {
		if (!installed) {
			KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(this);
			installed = true;
		}
	}

	public void uninstall() {
		if (installed) {
			KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(this);
			installed = false;
			clear();
		}
	}

	public void resetBuffer() {
		clear();
	}

	private void clear() {
		buffer.setLength(0);
		digits = false;
	}

	/**
	 * Cho ô nhập {@code field} nhận nguyên các phím chữ, số và Enter (ví dụ ô mã voucher: "SALE50" không bị nuốt
	 * chữ S, mã bắt đầu bằng SP không bị coi là mã vạch sản phẩm). Phím tắt F1..F12, Esc vẫn hoạt động.
	 */
	public static void passThrough(JComponent field) {
		field.putClientProperty(PASS_THROUGH, Boolean.TRUE);
	}

	/** Ô đang giữ con trỏ đã bật {@link #passThrough}. */
	static boolean isPassThrough(Component component) {
		return component instanceof JComponent field && Boolean.TRUE.equals(field.getClientProperty(PASS_THROUGH));
	}

	@Override
	public boolean dispatchKeyEvent(KeyEvent e) {
		if (!isActive()) {
			return false;
		}
		return handle(e, KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner());
	}

	/** Xử lí một phím khi màn hình đang hoạt động; {@code true} = đã dùng phím, không chuyển tiếp. */
	boolean handle(KeyEvent e, Component focusOwner) {
		boolean inSearchField = focusOwner == searchField;
		boolean passThrough = isPassThrough(focusOwner);

		if (e.getID() == KeyEvent.KEY_PRESSED) {
			Runnable action = e.getModifiersEx() == 0 ? hotkeys.get(e.getKeyCode()) : null;
			if (action != null) {
				clear();
				action.run();
				return true;
			}
			if (e.getKeyCode() == KeyEvent.VK_ENTER) {
				String code = buffer.toString();
				boolean digitCode = digits;
				clear();
				if (!inSearchField && !passThrough && (digitCode ? isGoodsCode(code) : code.length() > 2)) {
					onBarcode.accept(code);
					return true;
				}
			}
			return false;
		}

		if (e.getID() == KeyEvent.KEY_TYPED) {
			if (passThrough) {
				// Ô tự xử lí mọi kí tự gõ vào
				clear();
				return false;
			}
			char c = Character.toUpperCase(e.getKeyChar());
			if (!inSearchField && capturesGoodsCodes(focusOwner) && (digits || buffer.isEmpty())
					&& (c >= '0' && c <= '9' || c == 'X' && digits)) {
				// Mã vạch chữ số khi con trỏ không ở ô nhập: không có ô nào nhận các chữ số này
				digits = true;
				buffer.append(c);
				if (buffer.length() > MAX_GOODS_CODE) {
					clear();
				}
				return true;
			}
			if (digits) {
				clear();
			}
			if (c == 'S') {
				buffer.setLength(0);
				buffer.append('S');
			} else if (c == 'P' && "S".contentEquals(buffer)) {
				buffer.append('P');
			} else if (c >= '0' && c <= '9' && buffer.length() >= 2) {
				buffer.append(c);
			} else {
				buffer.setLength(0);
				return false;
			}
			// Đang quét mã ngoài ô tìm kiếm: không để ký tự lọt vào ô SĐT, tiền khách đưa hay bảng
			return !inSearchField;
		}
		return false;
	}

	/** ISBN-10 dài nhất có X ở cuối; GTIN-14 dài nhất 14 số. */
	private static final int MAX_GOODS_CODE = 14;

	/** Mã vạch hàng hoá: 8 tới 14 chữ số, hoặc ISBN-10 (9 số + X). Server kiểm tra số kiểm tra. */
	static boolean isGoodsCode(String code) {
		return code.matches("\\d{8,14}") || code.matches("\\d{9}X");
	}

	/** Con trỏ ở chỗ không nhận chữ số (không phải ô nhập chữ, không phải bảng). */
	static boolean capturesGoodsCodes(Component focusOwner) {
		return !(focusOwner instanceof JTextComponent) && !(focusOwner instanceof JTable);
	}

	private boolean isActive() {
		if (!owner.isShowing()) {
			return false;
		}
		Window active = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
		return active != null && active == SwingUtilities.getWindowAncestor(owner);
	}
}
