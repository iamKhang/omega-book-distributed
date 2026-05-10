package com.omegabook.server.purchasing;

import static com.omegabook.server.inventory.DocumentAccess.name;

import java.util.List;

import org.springframework.stereotype.Component;

import com.omegabook.common.dto.inventory.StockLineDto;
import com.omegabook.common.dto.purchasing.GoodsReceiptDto;
import com.omegabook.common.dto.purchasing.GoodsReceiptLineDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderLineDto;
import com.omegabook.common.dto.purchasing.SupplierReturnDto;
import com.omegabook.server.domain.GoodsReceipt;
import com.omegabook.server.domain.PurchaseOrder;
import com.omegabook.server.domain.StockOutDocument;
import com.omegabook.server.domain.SupplierReturn;

@Component
public class PurchasingMapper {

	public PurchaseOrderDto toDto(PurchaseOrder order, boolean details, List<GoodsReceipt> receipts) {
		List<PurchaseOrderLineDto> lines = !details ? List.of()
				: order.getDetails().stream()
						.map(d -> new PurchaseOrderLineDto(d.getProductId(), d.getProduct().getName(),
								d.getProduct().getKind(), d.getProduct().getPrice(), d.getQuantity(),
								d.getDiscountPercent(), d.getUnitCost(), d.getLineTotal(), d.getReceivedQuantity(),
								d.getRemainingQuantity()))
						.toList();
		return new PurchaseOrderDto(order.getPurchaseOrderId(), order.getStatus(),
				order.getSupplier() == null ? null : order.getSupplier().getSupplierId(),
				order.getSupplier() == null ? null : order.getSupplier().getName(),
				order.getStore() == null ? null : order.getStore().getStoreId(),
				order.getStore() == null ? null : order.getStore().getName(), order.getCreatedAt(),
				name(order.getCreatedBy()), order.getOrderedAt(), order.getLastReceivedAt(), order.getClosedAt(),
				order.getCloseReason(), order.getNote(), order.getTotal(), details ? order.receivedValue() : 0,
				lines, receipts.stream().map(receipt -> toDto(receipt, false)).toList());
	}

	public GoodsReceiptDto toDto(GoodsReceipt receipt, boolean details) {
		List<GoodsReceiptLineDto> lines = !details ? List.of()
				: receipt.getDetails().stream()
						.map(d -> new GoodsReceiptLineDto(d.getProductId(), d.getProduct().getName(),
								d.getAcceptedQuantity(), d.getRejectedQuantity(), d.getUnitCost(), d.getLineTotal(),
								d.getNote()))
						.toList();
		return new GoodsReceiptDto(receipt.getReceiptId(), receipt.getPurchaseOrder().getPurchaseOrderId(),
				receipt.getSupplier().getSupplierId(), receipt.getSupplier().getName(),
				receipt.getStore().getStoreId(), receipt.getStore().getName(), receipt.getReceivedAt(),
				name(receipt.getEmployee()), receipt.getSupplierDocument(), receipt.getNote(), receipt.getTotal(),
				receipt.rejectedQuantity(), lines);
	}

	public SupplierReturnDto toDto(SupplierReturn supplierReturn, boolean details) {
		return new SupplierReturnDto(supplierReturn.getSupplierReturnId(),
				supplierReturn.getSupplier().getSupplierId(), supplierReturn.getSupplier().getName(),
				supplierReturn.getStore().getStoreId(), supplierReturn.getStore().getName(),
				supplierReturn.getCreatedAt(), name(supplierReturn.getEmployee()), supplierReturn.getReason(),
				supplierReturn.getTotal(), details ? lines(supplierReturn.getDetails()) : List.of());
	}

	public static List<StockLineDto> lines(List<? extends StockOutDocument.Line> details) {
		return details.stream().map(d -> new StockLineDto(d.getProductId(), d.getProduct().getName(), d.getBucket(),
				d.getQuantity(), d.getUnitCost(), d.getLineTotal())).toList();
	}
}
