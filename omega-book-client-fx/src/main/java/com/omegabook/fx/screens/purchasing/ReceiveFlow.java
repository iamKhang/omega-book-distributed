package com.omegabook.fx.screens.purchasing;

import java.util.function.Consumer;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.purchasing.GoodsReceiptDto;
import com.omegabook.common.enums.PurchaseOrderStatus;
import com.omegabook.fx.screens.inventory.Opener;
import com.omegabook.fx.ui.Toasts;

import javafx.scene.Node;

/**
 * Nhận hàng theo một đơn: tải lại đơn mới nhất từ server (số đã nhận có thể vừa đổi ở máy khác) rồi mở hộp thoại nhận
 * hàng. Dùng chung cho Đơn đặt hàng và Phiếu nhập kho.
 */
final class ReceiveFlow {

	private final Opener opener = new Opener();

	/** @param done gọi với phiếu nhập kho vừa lập (sau khi đã báo thành công) */
	void receive(Node owner, OmegaBookApi api, String purchaseOrderId, Consumer<GoodsReceiptDto> done) {
		opener.run(owner, () -> api.purchaseOrder(purchaseOrderId),
				order -> {
					// Đơn vừa bị huỷ, đóng hoặc nhận đủ ở máy khác: không mở bảng nhận trên số liệu cũ
					PurchaseOrderStatus status = order.status();
					if (status != PurchaseOrderStatus.ORDERED && status != PurchaseOrderStatus.RECEIVING) {
						Toasts.warning("Đơn " + order.purchaseOrderId() + " không còn chờ giao ("
								+ Formats.label(status) + ")");
						return;
					}
					ReceiveGoodsDialog.open(owner, api, order).ifPresent(receipt -> {
						Toasts.success("Đã lập phiếu nhập kho " + receipt.receiptId());
						done.accept(receipt);
					});
				}, "Không tải được đơn đặt hàng: ");
	}
}
