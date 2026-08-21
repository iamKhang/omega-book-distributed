package com.omegabook.fx.screens.orders.create;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.ReturnLineRequest;
import com.omegabook.common.dto.returns.ReturnQuoteRequest;
import com.omegabook.common.dto.returns.ReturnRequest;
import com.omegabook.common.dto.returns.ReturnableBillDto;
import com.omegabook.common.dto.returns.ReturnableLineDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.enums.ReturnType;

/**
 * Đơn đổi trả đang lập trên máy (không phụ thuộc giao diện, kiểm thử được), cùng quy tắc với bản Swing
 * ({@code CreateReturnOrder_GUI}):
 * <ul>
 * <li>mỗi dòng có "SL trả" trong khoảng 0..còn lại và "Nguyên vẹn" (nhập lại kho) trong khoảng 0..SL trả; phần còn lại
 * là hàng lỗi. Tăng SL trả khi nguyên vẹn đang bằng SL trả cũ thì nguyên vẹn tăng theo (mặc định hàng còn tốt);</li>
 * <li>dòng hàng khuyến mãi không đổi trả ({@code defectExchangeOnly}): chỉ đổi hàng lỗi lấy đúng sản phẩm đó, cùng số
 * lượng; nguyên vẹn luôn 0, đơn tự chuyển sang "Đổi hàng" và tự thêm hàng đổi 1-1 (không bỏ riêng được);</li>
 * <li>đổi hàng: hàng khách nhận (mã sản phẩm → số lượng), cộng dồn khi thêm lại cùng mã; chuyển sang "Trả hàng" thì bỏ
 * hết hàng đã chọn;</li>
 * <li>tiền do server tính ({@link ReturnQuoteRequest}); tài khoản ngân hàng chỉ cần khi có tiền hoàn.</li>
 * </ul>
 * Chỉ dùng trên một luồng (luồng JavaFX).
 */
public final class ReturnDraft {

	public static final int REASON_MAX = 500;

	private final ReturnableBillDto bill;
	private final int[] quantities;
	private final int[] restocks;
	private final Map<String, Integer> exchange = new LinkedHashMap<>();
	private ReturnType requestedType = ReturnType.REFUND;

	public ReturnDraft(ReturnableBillDto bill) {
		this.bill = bill;
		this.quantities = new int[bill.lines().size()];
		this.restocks = new int[bill.lines().size()];
	}

	public ReturnableBillDto bill() {
		return bill;
	}

	public List<ReturnableLineDto> lines() {
		return bill.lines();
	}

	/** Hoá đơn còn đổi trả được (trong hạn, còn hàng chưa đổi trả). */
	public boolean editable() {
		return bill.returnable();
	}

	public boolean lineEditable(int index) {
		return editable() && bill.lines().get(index).remainingQuantity() > 0;
	}

	public int quantity(int index) {
		return quantities[index];
	}

	public int restock(int index) {
		return restocks[index];
	}

	/** Số hàng lỗi của dòng (không nhập lại kho bán được). */
	public int damaged(int index) {
		return quantities[index] - restocks[index];
	}

	/**
	 * Đặt "SL trả" (giữ trong 0..còn lại).
	 *
	 * @return {@code true} nếu lần này làm đơn tự chuyển sang "Đổi hàng" (dòng hàng khuyến mãi chỉ đổi hàng lỗi)
	 */
	public boolean setQuantity(int index, int value) {
		if (!lineEditable(index)) {
			return false;
		}
		boolean hadSwaps = hasDefectSwaps();
		ReturnableLineDto line = bill.lines().get(index);
		int previous = quantities[index];
		int quantity = clamp(value, 0, line.remainingQuantity());
		int restock = clamp(restocks[index], 0, quantity);
		if (quantity > previous && restock == Math.min(previous, quantity)) {
			restock = quantity;
		}
		if (line.defectExchangeOnly()) {
			restock = 0; // chỉ đổi khi lỗi: hàng trả vào kho hàng lỗi
		}
		quantities[index] = quantity;
		restocks[index] = restock;
		if (!hadSwaps && hasDefectSwaps() && requestedType != ReturnType.EXCHANGE) {
			requestedType = ReturnType.EXCHANGE;
			return true;
		}
		return false;
	}

	/** Đặt số còn nguyên vẹn (giữ trong 0..SL trả; dòng chỉ đổi hàng lỗi luôn 0). */
	public void setRestock(int index, int value) {
		if (!lineEditable(index)) {
			return;
		}
		restocks[index] = bill.lines().get(index).defectExchangeOnly() ? 0 : clamp(value, 0, quantities[index]);
	}

	/** Trả hết số còn lại của dòng (mặc định còn nguyên vẹn). */
	public boolean returnAll(int index) {
		return setQuantity(index, bill.lines().get(index).remainingQuantity());
	}

	/** Hàng đổi 1-1 cho dòng hàng khuyến mãi bị lỗi: mã sản phẩm → số lượng (theo SL trả). */
	public Map<String, Integer> defectSwaps() {
		Map<String, Integer> swaps = new LinkedHashMap<>();
		for (int i = 0; i < quantities.length; i++) {
			if (bill.lines().get(i).defectExchangeOnly() && quantities[i] > 0) {
				swaps.merge(bill.lines().get(i).productId(), quantities[i], Integer::sum);
			}
		}
		return swaps;
	}

	public boolean hasDefectSwaps() {
		for (int i = 0; i < quantities.length; i++) {
			if (bill.lines().get(i).defectExchangeOnly() && quantities[i] > 0) {
				return true;
			}
		}
		return false;
	}

	/** Loại đơn: có hàng đổi 1-1 thì luôn là "Đổi hàng". */
	public ReturnType type() {
		return hasDefectSwaps() ? ReturnType.EXCHANGE : requestedType;
	}

	/**
	 * Chọn loại đơn. Chuyển sang "Trả hàng" thì bỏ hàng đổi đã chọn.
	 *
	 * @return {@code false} nếu không chuyển được (đang có hàng đổi 1-1 cho hàng khuyến mãi lỗi)
	 */
	public boolean setType(ReturnType type) {
		if (type == ReturnType.REFUND && hasDefectSwaps()) {
			return false;
		}
		requestedType = type;
		if (type == ReturnType.REFUND) {
			exchange.clear();
		}
		return true;
	}

	/** Hàng khách chọn nhận thêm (không gồm hàng đổi 1-1). */
	public Map<String, Integer> exchange() {
		return Collections.unmodifiableMap(exchange);
	}

	/** Lời nhắn nếu không thêm được sản phẩm đổi này, {@code null} nếu được. */
	public String exchangeProblem(String productId) {
		if (selectedLines().isEmpty()) {
			return "Hãy chọn sản phẩm khách trả trước";
		}
		if (defectSwaps().containsKey(productId)) {
			return "Sản phẩm " + productId + " đang được đổi 1-1 cho hàng lỗi, số lượng theo \"SL trả\"";
		}
		return null;
	}

	/** Hàng khách chọn nhận nếu thêm {@code quantity} sản phẩm {@code productId} (chưa đổi đơn). */
	public Map<String, Integer> withExchange(String productId, int quantity) {
		Map<String, Integer> candidate = new LinkedHashMap<>(exchange);
		candidate.merge(productId, Math.max(1, quantity), Integer::sum);
		return candidate;
	}

	/** Nhận hàng đổi đã được server tính giá được. */
	public void setExchange(Map<String, Integer> items) {
		exchange.clear();
		exchange.putAll(items);
		if (!items.isEmpty()) {
			requestedType = ReturnType.EXCHANGE;
		}
	}

	/** @return {@code false} nếu là hàng đổi 1-1 (bỏ bằng cách đặt SL trả về 0) hoặc không có */
	public boolean removeExchange(String productId) {
		return exchange.remove(productId) != null;
	}

	/** Hàng khách nhận: hàng đổi 1-1 cho hàng khuyến mãi lỗi, rồi hàng chọn thêm. */
	public Map<String, Integer> received() {
		return received(exchange);
	}

	private Map<String, Integer> received(Map<String, Integer> chosen) {
		Map<String, Integer> all = new LinkedHashMap<>(defectSwaps());
		chosen.forEach((productId, quantity) -> all.merge(productId, quantity, Integer::sum));
		return all;
	}

	public List<ReturnLineRequest> selectedLines() {
		List<ReturnLineRequest> selected = new ArrayList<>();
		for (int i = 0; i < quantities.length; i++) {
			if (quantities[i] > 0) {
				selected.add(new ReturnLineRequest(bill.lines().get(i).productId(), quantities[i],
						clamp(restocks[i], 0, quantities[i])));
			}
		}
		return selected;
	}

	public int returnedCount() {
		int total = 0;
		for (int quantity : quantities) {
			total += quantity;
		}
		return total;
	}

	/** Đã đủ thông tin để server tính tiền (có hàng trả; đổi hàng thì có hàng nhận). */
	public boolean quotable() {
		return quoteRequest() != null;
	}

	/** Yêu cầu tính tiền theo đơn hiện tại, {@code null} nếu chưa đủ thông tin. */
	public ReturnQuoteRequest quoteRequest() {
		return quoteRequest(exchange);
	}

	/** Yêu cầu tính tiền nếu hàng khách chọn nhận là {@code chosen}. */
	public ReturnQuoteRequest quoteRequest(Map<String, Integer> chosen) {
		List<ReturnLineRequest> lines = selectedLines();
		if (!editable() || lines.isEmpty()) {
			return null;
		}
		ReturnType type = type();
		Map<String, Integer> received = received(chosen);
		if (type == ReturnType.EXCHANGE && received.isEmpty()) {
			return null;
		}
		return new ReturnQuoteRequest(bill.orderId(), type, lines,
				type == ReturnType.EXCHANGE ? cartItems(received) : List.of());
	}

	/** Yêu cầu tính tiền khi thêm hàng đổi (luôn là đơn đổi hàng). */
	public ReturnQuoteRequest exchangeQuoteRequest(Map<String, Integer> chosen) {
		List<ReturnLineRequest> lines = selectedLines();
		if (!editable() || lines.isEmpty()) {
			return null;
		}
		return new ReturnQuoteRequest(bill.orderId(), ReturnType.EXCHANGE, lines, cartItems(received(chosen)));
	}

	private static List<CartItem> cartItems(Map<String, Integer> items) {
		List<CartItem> result = new ArrayList<>();
		items.forEach((productId, quantity) -> result.add(new CartItem(productId, quantity)));
		return result;
	}

	/**
	 * Đơn này trả hết những gì còn lại của hoá đơn (đơn trả hàng): khi được xác nhận, mã voucher của hoá đơn được khôi
	 * phục nếu còn hạn và đợt chưa dừng (server quyết định).
	 */
	public boolean returnsWholeBill() {
		if (type() != ReturnType.REFUND || quantities.length == 0) {
			return false;
		}
		for (int i = 0; i < quantities.length; i++) {
			ReturnableLineDto line = bill.lines().get(i);
			if (line.returnedQuantity() + quantities[i] < line.purchasedQuantity()) {
				return false;
			}
		}
		return true;
	}

	// ---------------------------------------------------------------- kiểm tra, gửi đi

	/** Lí do: lời nhắn lỗi hoặc {@code null}. */
	public static String reasonProblem(String reason) {
		if (reason == null || reason.isBlank()) {
			return "Vui lòng nhập lí do đổi trả";
		}
		return reason.trim().length() > REASON_MAX ? "Lí do tối đa 500 kí tự" : null;
	}

	/** Tài khoản ngân hàng đã chuẩn hoá (số tài khoản bỏ khoảng trắng). */
	public static BankAccount bankAccount(String bankName, String accountNumber, String accountHolder) {
		return new BankAccount(bankName == null ? "" : bankName.trim(),
				accountNumber == null ? "" : accountNumber.replaceAll("\\s", ""),
				accountHolder == null ? "" : accountHolder.trim());
	}

	/** Lỗi theo từng ô ({@code bankName}, {@code accountNumber}, {@code accountHolder}), rỗng nếu hợp lệ. */
	public static Map<String, String> bankProblems(BankAccount bank) {
		Map<String, String> problems = new LinkedHashMap<>();
		if (bank.bankName().isEmpty()) {
			problems.put("bankName", "Vui lòng nhập tên ngân hàng");
		} else if (bank.bankName().length() > 100) {
			problems.put("bankName", "Tên ngân hàng tối đa 100 kí tự");
		}
		if (bank.accountNumber().isEmpty()) {
			problems.put("accountNumber", "Vui lòng nhập số tài khoản");
		} else if (!bank.accountNumber().matches("\\d{6,20}")) {
			problems.put("accountNumber", "Số tài khoản chỉ gồm 6-20 chữ số");
		}
		if (bank.accountHolder().isEmpty()) {
			problems.put("accountHolder", "Vui lòng nhập tên chủ tài khoản");
		} else if (bank.accountHolder().length() > 100) {
			problems.put("accountHolder", "Tên chủ tài khoản tối đa 100 kí tự");
		}
		return problems;
	}

	/** Lời nhắn nếu đơn chưa gửi được (thiếu hàng trả, thiếu hàng đổi), {@code null} nếu được. */
	public String problem() {
		if (selectedLines().isEmpty()) {
			return "Chưa nhập số lượng sản phẩm khách trả";
		}
		if (type() == ReturnType.EXCHANGE && received().isEmpty()) {
			return "Vui lòng chọn sản phẩm khách nhận khi đổi hàng";
		}
		return null;
	}

	/** Yêu cầu lập đơn; {@code bank} chỉ gửi khi có tiền hoàn. */
	public ReturnRequest request(String reason, BankAccount bank) {
		ReturnType type = type();
		return new ReturnRequest(bill.orderId(), type, reason.trim(), selectedLines(),
				type == ReturnType.EXCHANGE ? cartItems(received()) : List.of(), bank);
	}

	private static int clamp(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}
}
