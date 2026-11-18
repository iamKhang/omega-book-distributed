# API REST

Server trả JSON, xác thực bằng JWT lấy ở `POST /api/auth/login`: JavaFX, Swing gửi `Authorization: Bearer <token>`; bản web nhận token trong cookie HttpOnly và gửi kèm token chống CSRF (mục [Bản web: đăng nhập bằng cookie](#bản-web-đăng-nhập-bằng-cookie-httponly-w9a)). Hợp đồng (DTO, enum, mã lỗi, đường dẫn) nằm ở module `omega-book-common`.

Từ giai đoạn 5, cột **Vai trò** trong các bảng dưới là quyền của **vai trò mẫu** (Cửa hàng trưởng, Nhân viên bán hàng, Kế toán) sau V5. Server không kiểm tra theo tên vai trò mà theo **quyền** (`Permission`) của người gọi, tại cửa hàng của chứng từ; vai trò tự tạo có thể khác. Danh sách quyền và quyền của từng vai trò mẫu: [docs/phan-quyen.md](phan-quyen.md) mục 3, 4. Không đủ quyền: 403 `ACCESS_DENIED`.

## Đăng nhập, Bán hàng

Mọi API (trừ đăng nhập, đổi mật khẩu, `/api/auth/csrf`) cần token: header `Authorization: Bearer <token>` (JavaFX, Swing) hoặc cookie `OMEGA_SESSION` (bản web). Token chỉ còn hiệu lực khi ca làm việc của nó còn mở.

| Method | Đường dẫn | Mô tả |
|---|---|---|
| POST | `/api/auth/login` | Đăng nhập, mở ca làm việc. `force: true` sẽ đăng xuất phiên ở máy khác. Bản web: `accessToken` để trống, token ở cookie `OMEGA_SESSION` |
| POST | `/api/auth/logout` | Đóng ca làm việc; bản web: xoá cookie phiên |
| GET | `/api/auth/csrf` | Bản web: 204, đặt cookie `XSRF-TOKEN` nếu chưa có (không cần đăng nhập) |
| GET | `/api/auth/me` | Phiên hiện tại. Từ giai đoạn 5 kèm `access`: quyền thực tế của người dùng (cũng có trong kết quả đăng nhập) |
| POST | `/api/auth/change-password` | Đổi mật khẩu (từ màn hình đăng nhập, không cần token) |
| GET | `/api/products/{id}` | Thông tin sản phẩm |
| GET | `/api/customers?phone=` | Tìm khách hàng theo số điện thoại |
| GET | `/api/customers/default` | Khách hàng mặc định (khách vãng lai) |
| POST | `/api/sales/quote` | Tính tiền giỏ hàng: giá, khuyến mãi sản phẩm, khuyến mãi hóa đơn (tự chọn tốt nhất nếu không chỉ định), tồn kho |
| POST | `/api/sales/checkout` | Thanh toán: tính lại toàn bộ, trừ kho, cộng điểm, lưu hóa đơn trong **một** giao dịch. Chỉ `CASH`, `ATM`; `PAYOS`, `MOMO` đi qua `/api/payment-attempts` (gửi vào đây: 422 `PAYMENT_METHOD_NOT_SUPPORTED`). Quầy (hoặc đơn tạm) còn mã chuyển khoản đang chờ: 409 `PAYMENT_PENDING` |
| GET / POST | `/api/sales/drafts` | Danh sách đơn tạm của cửa hàng / lưu tạm đơn mới |
| GET / PUT / DELETE | `/api/sales/drafts/{id}` | Xem / cập nhật / xóa đơn tạm |
| DELETE | `/api/sales/drafts/mine` | Xóa mọi đơn tạm của nhân viên đang đăng nhập (bỏ qua đơn tạm đang có mã chuyển khoản chờ). Sửa / xoá đơn tạm đang có mã chờ: 409 `PAYMENT_PENDING` |

## Thanh toán PayOS / MoMo

Thiết kế: [phat-trien.md, Thanh toán qua cổng](phat-trien.md#thanh-toán-qua-cổng-payos-momo). Khoá của cổng chỉ ở biến môi trường của server, không bao giờ có trong kết quả API.

| Method | Đường dẫn | Mô tả | Quyền |
|---|---|---|---|
| GET | `/api/payment-providers` | Cổng và cấu hình: `provider` (`PAYOS`, `MOMO`), `method`, `displayName`, `enabled` (server có đủ khoá), `sandbox`, `refundSupported`, `expirySeconds` | Mọi nhân viên |
| POST | `/api/payment-attempts` | Tạo mã: thân giống `/api/sales/checkout` với `paymentMethod` `PAYOS` / `MOMO`, không có `moneyGiven`. Server tính lại tiền (không trừ kho, không dùng voucher lúc này), huỷ mã còn chờ của cùng quầy / đơn tạm, gọi cổng. Trả 201 `PaymentAttemptDto`: `attemptId` (`TT...`), `status` (`PENDING`), `amount`, `description` (nội dung chuyển khoản), `qrCode` (chuỗi để máy quầy tự vẽ QR), `checkoutUrl`, `deeplink`, `expiresAt`, `secondsLeft` (theo đồng hồ server), `sandbox`. Chưa mở ca: 409 `CASH_SESSION_REQUIRED`; cổng chưa cấu hình: 422 `PAYMENT_PROVIDER_DISABLED`; cổng lỗi / hết thời gian chờ: 502 `PAYMENT_GATEWAY_ERROR` (lần tạo mã ghi `FAILED`) | `SALE_CREATE` |
| GET | `/api/payment-attempts/{id}` | Trạng thái mã (`PENDING`, `PAID`, `CANCELLED`, `EXPIRED`, `FAILED`). Mã đang chờ thì server hỏi cổng (tối đa mỗi `poll-interval` một lần). Đã nhận tiền và tạo hoá đơn: `orderId`, `bill` (để in). `PAID` mà không có `bill`: `issue`, `issueDetail` (cần đối soát) | `SALE_CREATE` (cửa hàng của mình) hoặc `PAYMENT_RECONCILE` |
| POST | `/api/payment-attempts/{id}/cancel` | `{"reason"}` tuỳ chọn. Huỷ ở cổng (PayOS) rồi hỏi lại; khách vừa trả xong thì trả về `PAID` kèm hoá đơn. Không còn chờ: 409 `PAYMENT_NOT_PENDING` | như trên |
| POST | `/api/payment-attempts/{id}/manual-confirm` | Xác nhận tay đã nhận tiền: `{"note", "reference", "approver": {"employeeId", "password"}}`. `approver` bắt buộc khi người gọi không có `PAYMENT_MANUAL_CONFIRM` tại cửa hàng (sai mật khẩu: 422 `CONFIRMATION_FAILED`, người xác nhận không có quyền: 403). Chỉ mã đang chờ hoặc vừa hết hạn. Tạo hoá đơn ngay, giao dịch mang vấn đề `MANUAL_CONFIRMED` tới khi cổng xác nhận | `SALE_CREATE` hoặc `PAYMENT_MANUAL_CONFIRM` |
| POST | `/api/payment-webhooks/payos` | **Công khai.** Webhook payOS: kiểm tra chữ kí HMAC-SHA256 trên `data`, mã đơn, số tiền. Chữ kí sai, JSON hỏng: 400; đơn lạ (lời gọi thử khi đăng kí webhook): 200 `{"success": true}`; lặp lại: 200, không tạo thêm hoá đơn | |
| POST | `/api/payment-webhooks/momo` | **Công khai.** IPN MoMo: kiểm tra chữ kí, `partnerCode`, mã đơn, số tiền. Trả 204; chữ kí sai: 400 | |
| GET | `/api/payment-return` | **Công khai.** Trang tĩnh sau khi khách trả trên trình duyệt (không đổi trạng thái gì) | |

Đối soát (quyền `PAYMENT_RECONCILE` tại cửa hàng của giao dịch):

| Method | Đường dẫn | Mô tả |
|---|---|---|
| GET | `/api/payment-transactions?storeId=&provider=&status=&issuesOnly=&from=&to=&page=&size=` | Giao dịch qua cổng, mới nhất trước: số tiền đơn, `paidAmount`, mã cổng, hoá đơn, `issue` (`LATE_PAYMENT`, `AMOUNT_MISMATCH`, `ORDER_NOT_CREATED`, `ALREADY_COMPLETED`, `MANUAL_CONFIRMED`, `REFUND_FAILED`), người và ghi chú xử lí, `refundedAmount`. `issuesOnly=true`: chỉ vấn đề chưa xử lí |
| GET | `/api/payment-transactions/{id}` | Giao dịch, nhật kí (`events`: gọi cổng, cổng gọi về, đã che chữ kí và khoá), lệnh hoàn (`refunds`) |
| POST | `/api/payment-transactions/{id}/resolve` | `{"note"}` (bắt buộc). Không có vấn đề chưa xử lí: 409 `INVALID_DOCUMENT_STATUS` |
| POST | `/api/payment-transactions/{id}/recheck` | Hỏi lại cổng ngay; đã nhận tiền mà chưa có hoá đơn thì thử tạo lại |
| POST | `/api/payment-transactions/{id}/gateway-refund` | `{"reason"}`. Hoàn qua MoMo phần tiền chưa thành hoá đơn; PayOS, đã có hoá đơn, đã hoàn hết: 422 `GATEWAY_REFUND_NOT_ALLOWED` |

## Danh mục

Các API danh sách lớn được phân trang: `page` bắt đầu từ 0, `size` mặc định 50, tối đa 200. Kết quả có dạng `{content, page, size, totalElements, totalPages}`.

| Method | Đường dẫn | Mô tả |
|---|---|---|
| GET | `/api/products?id=&name=&kind=&bookCategory=&stationeryType=&outOfStock=&page=&size=` | Tìm sản phẩm: mã **bắt đầu bằng**, tên **chứa** (không phân biệt hoa thường; từ khi chuyển sang PostgreSQL không phân biệt cả dấu tiếng Việt), lọc theo loại/danh mục/hết hàng. Từ giai đoạn 4 có `storeInventory` (tồn ở cửa hàng của người xem), "hết hàng" tính theo cửa hàng đó. |
| POST | `/api/products` | Thêm sản phẩm. Mã do server tạo. Từ giai đoạn 4: gửi giá bán (sách là giá bìa); tồn và giá vốn bắt đầu từ 0. |
| PUT | `/api/products/{id}` | Sửa sản phẩm. Từ giai đoạn 4: sửa được giá bán, không sửa được tồn kho và giá vốn. |
| GET | `/api/products/{id}/stock` | (Giai đoạn 4) Tồn bán được, hàng lỗi, tồn tối thiểu ở từng cửa hàng |
| GET | `/api/products/{id}/images` | Danh sách ảnh theo thứ tự (`imageId`, `position`, `contentType`, `sizeBytes`, `width`, `height`), ảnh chính (vị trí 0) đứng đầu. Sản phẩm trong danh sách/chi tiết có `hasImage` và `imageIds` (mã ảnh theo thứ tự). |
| GET | `/api/products/{id}/images/{imageId}` | Nội dung một ảnh. Nội dung của một mã ảnh không bao giờ đổi nên được cache lâu (`Cache-Control: max-age=31536000, public, immutable`). Khi máy chủ lưu ảnh trên S3 / MinIO (`OMEGA_STORAGE_TYPE=s3`) và yêu cầu **không có** header `Authorization` (bản web, cookie phiên): trả `302`, `Location` là địa chỉ có chữ ký trên tên miền S3 (hết hạn sau 15 phút), `Cache-Control: max-age=600, private`. Yêu cầu có `Authorization: Bearer` luôn nhận nội dung (200). |
| GET | `/api/products/{id}/image` | Nội dung ảnh chính (`no-cache`); chưa có ảnh thì 404 `PRODUCT_IMAGE_NOT_FOUND`. Với S3 và bản web: `302` như trên, `Cache-Control: max-age=60, private` (ảnh chính có thể đổi). |
| POST | `/api/products/{id}/images` | Thêm ảnh vào cuối: gửi thẳng nội dung file. Chỉ JPEG, PNG, GIF (nhận theo nội dung), tối đa 5 MB và 40 triệu điểm ảnh, sai thì `INVALID_IMAGE`; sản phẩm đã đủ 10 ảnh thì 409 `TOO_MANY_IMAGES`. Trả 201 kèm thông tin ảnh. Cần `PRODUCT_EDIT`. |
| DELETE | `/api/products/{id}/images/{imageId}` | Xoá ảnh, các ảnh sau dồn lên (xoá ảnh chính thì ảnh kế tiếp thành ảnh chính). Trả 204. Cần `PRODUCT_EDIT`. |
| PUT | `/api/products/{id}/images/order` | Sắp xếp lại: `{"imageIds": [...]}` gồm đúng tất cả mã ảnh hiện có, ảnh đầu tiên thành ảnh chính; danh sách lệch (ảnh vừa bị thêm/xoá ở nơi khác) thì 409 `IMAGE_LIST_CHANGED`. Cần `PRODUCT_EDIT`. |
| GET | `/api/customers?search=&gender=&rank=&ageGroup=&page=&size=` | Tìm khách hàng: mã hoặc số điện thoại **bắt đầu bằng**, hoặc tên **chứa** `search` |
| GET / POST | `/api/customers/{id}`, `/api/customers` | Xem / thêm khách hàng |
| PUT | `/api/customers/{id}` | Sửa thông tin cá nhân (không sửa được điểm) |
| GET / POST / PUT | `/api/brands`, `/api/brands/{id}` | Thương hiệu (`?search=` tìm theo mã, tên, quốc gia) |
| GET / POST / PUT | `/api/suppliers`, `/api/suppliers/{id}` | Nhà cung cấp (`?search=` tìm theo mã, tên, địa chỉ). Thêm/sửa cần quyền `SUPPLIER_EDIT` (vai trò mẫu: cửa hàng trưởng). Từ giai đoạn 4 có thêm `phone`, `email`, `taxCode`, `defaultDiscount` (% chiết khấu sách trên giá bìa), `paymentTermDays` (số ngày nợ, mặc định 30). |

## Đơn bán, Đổi trả, Hoàn tiền

| Method | Đường dẫn | Mô tả | Vai trò |
|---|---|---|---|
| GET | `/api/bills?orderId=&customer=&employeeId=&from=&to=&minTotal=&maxTotal=&page=&size=` | Hóa đơn đã thanh toán, mới nhất trước. `customer`: mã/SĐT **bắt đầu bằng** hoặc tên **chứa**. `from`, `to` dạng `yyyy-MM-dd`. Lọc theo số tiền khách trả: `minTotal` ≤ tiền < `maxTotal`. Có số đơn đổi trả (đang chờ + đã xác nhận) của mỗi hóa đơn. | Mọi vai trò |
| GET | `/api/bills/{id}` | Hóa đơn đầy đủ để xem/in lại | Mọi vai trò |
| GET | `/api/bills/{id}/returnable` | Hạn đổi trả, số lượng còn được đổi trả và tiền hoàn ước tính của từng sản phẩm | Mọi vai trò |
| POST | `/api/returns/quote` | Tính thử tiền hoàn / tiền khách trả thêm (không lưu) | Quản lí, nhân viên bán hàng |
| POST | `/api/returns` | Lập đơn đổi trả (đang chờ). Chưa đổi kho, điểm, tiền. | Quản lí, nhân viên bán hàng |
| GET | `/api/returns?q=&type=&status=&refundStatus=&from=&to=&page=&size=` | Tìm đơn đổi trả. `q`: mã đơn, mã hóa đơn, SĐT (bắt đầu bằng) hoặc tên khách (chứa) | Mọi vai trò |
| GET | `/api/returns/{id}` | Chi tiết đơn | Mọi vai trò |
| POST | `/api/returns/{id}/approve` | Xác nhận: `{"paymentMethod": "CASH"\|"ATM"}`, bắt buộc khi khách phải trả thêm (`PAYOS`, `MOMO`: 422 `PAYMENT_METHOD_NOT_SUPPORTED`). Hoá đơn gốc trả bằng MoMo: sau khi xác nhận, server gửi lệnh hoàn qua MoMo; thành công thì khoản hoàn thành `REFUNDED` ngay | Quản lí, nhân viên bán hàng |
| POST | `/api/returns/{id}/reject` | Từ chối | Quản lí, nhân viên bán hàng |
| GET | `/api/refunds?status=PENDING\|REFUNDED&page=&size=` | Khoản chờ hoàn (hạn gần nhất trước, có cờ `overdue`) / đã hoàn | **Chỉ kế toán** |
| POST | `/api/refunds/{id}/complete` | Ghi nhận đã chuyển khoản: `{"reference": "<mã giao dịch>"}`. Khoản đang hoàn qua MoMo (chờ kết quả) hoặc đã hoàn qua MoMo: 409 | **Chỉ kế toán** |
| POST | `/api/refunds/{id}/gateway-retry` | Gửi lại lệnh hoàn MoMo bị từ chối (mã lệnh mới); trả `RefundDto` có `paymentMethod`, `gatewayStatus`, `gatewayMessage` | **Chỉ kế toán** |

**Lịch sử mua hàng của một khách** (chỉ bản web dùng; chỉ đọc; `{id}` là mã khách, không phân biệt hoa thường; không có khách: 404 `CUSTOMER_NOT_FOUND`; `from` > `to`: 400 `errors.from`). `from`, `to` dạng `yyyy-MM-dd`, tính cả hai đầu, bỏ trống là từ trước tới nay. Như `/api/bills`, `/api/returns`: xem được hoá đơn của mọi cửa hàng.

| Method | Đường dẫn | Mô tả | Quyền |
|---|---|---|---|
| GET | `/api/customers/{id}/history-summary?from=&to=` | Tóm tắt trên hoá đơn đã thanh toán của khách (không tính đơn lưu tạm) trong khoảng ngày mua: `billCount`, `totalSpent` (tổng tiền khách trả), `averageBill` (làm tròn đồng, 0 khi chưa mua), `itemCount` (tổng số lượng), `firstPurchaseAt`, `lastPurchaseAt` (`null` khi chưa mua); đơn đổi trả lập trong khoảng ngày: `returnCount` (đang chờ + đã xác nhận), `pendingReturnCount`, `refunded` (tiền hoàn của đơn đã xác nhận), `netSpent` = `totalSpent − refunded`; `topProducts`: tối đa 5 sản phẩm mua nhiều nhất (`productId`, `name`, `quantity`, `amount` = tổng thành tiền dòng, `billCount`, `lastBoughtAt`), nhiều số lượng trước, bằng nhau thì thành tiền lớn trước | `BILL_VIEW` |
| GET | `/api/customers/{id}/bills?from=&to=&page=&size=` | Hoá đơn đã thanh toán của khách, mới nhất trước: `orderId`, `orderAt`, `storeId`, `storeName` (`null` với hoá đơn cũ không ghi cửa hàng), `employeeName`, `itemCount` (tổng số lượng), `lineCount` (số dòng), `subTotal`, `totalDue`, `paymentMethod`, `returnCount` (đang chờ + đã xác nhận), `voucherCode` | `BILL_VIEW` |
| GET | `/api/customers/{id}/returns?from=&to=&page=&size=` | Đơn đổi trả lập từ hoá đơn của khách (mọi trạng thái), mới nhất trước; cùng dạng dòng với `/api/returns` (`ReturnOrderSummaryDto`) | `RETURN_VIEW` |

Kế toán chỉ được đọc: mọi `POST/PUT/PATCH/DELETE` khác (bán hàng, lưu tạm, đổi trả, danh mục) trả 403. Ngược lại quản lí và nhân viên bán hàng không xem được `/api/refunds`.

## Nhập hàng, Kho, Công nợ nhà cung cấp

Danh sách chứng từ đều nhận `q` (mã chứng từ), `storeId`, `from`, `to` (`yyyy-MM-dd`), `page`, `size`; mới nhất trước. Không truyền `storeId` thì trả về mọi cửa hàng người gọi có quyền xem loại chứng từ đó; truyền `storeId` của cửa hàng không có quyền xem thì 403 (trước giai đoạn 5: bị lờ đi). Thao tác tác nghiệp (lập, nhận, đếm) chỉ làm ở cửa hàng gốc của người gọi; thao tác duyệt (cân bằng kiểm kê, huỷ phiếu chuyển) làm được ở mọi cửa hàng có quyền.

| Method | Đường dẫn | Mô tả | Vai trò |
|---|---|---|---|
| GET | `/api/stores` | Danh sách cửa hàng | Mọi vai trò |
| GET | `/api/stock/levels?storeId=&q=&kind=&lowOnly=&page=&size=` | Tồn từng sản phẩm ở một cửa hàng (mặc định cửa hàng mình): bán được, hàng lỗi, tồn tối thiểu, đang về, cờ `low` | Mọi vai trò |
| PUT | `/api/stock/levels/{productId}/min-quantity` | Đặt tồn tối thiểu ở cửa hàng mình: `{"minQuantity": 5}` | Cửa hàng trưởng |
| GET | `/api/stock/movements?storeId=&productId=&type=&bucket=&referenceId=&from=&to=` | Thẻ kho: mỗi lần nhập/xuất, chứng từ gốc, tồn sau phát sinh | Mọi vai trò |
| GET | `/api/stock/summary?storeId=&bucket=&from=&to=` | Nhập – xuất – tồn theo kỳ (bắt buộc `from`, `to`), giá trị tồn cuối theo giá vốn | Mọi vai trò |
| GET | `/api/purchase-orders?status=&supplierId=&...` | Đơn đặt hàng | Mọi vai trò |
| GET | `/api/purchase-orders/{id}` | Đơn đầy đủ: dòng hàng (đặt, đã nhận, còn lại) và các phiếu nhập | Mọi vai trò |
| GET | `/api/purchase-orders/suggestions` | Gợi ý đặt hàng: sản phẩm có tồn + đang về ≤ tồn tối thiểu | Cửa hàng trưởng |
| POST / PUT | `/api/purchase-orders`, `/api/purchase-orders/{id}` | Lập / sửa đơn nháp. Mỗi dòng gửi `discountPercent` (sách) hoặc `unitCost`; bỏ trống thì lấy chiết khấu mặc định của NCC (sách) hoặc giá vốn hiện tại | Cửa hàng trưởng |
| POST | `/api/purchase-orders/{id}/place` | Chốt đơn nháp (Đã đặt) | Cửa hàng trưởng |
| POST | `/api/purchase-orders/{id}/cancel` | Huỷ đơn nháp hoặc đơn đã đặt chưa nhận lần nào: `{"reason": "..."}` | Cửa hàng trưởng |
| POST | `/api/purchase-orders/{id}/close` | Đóng đơn đang nhận dở (NCC không giao nốt): `{"reason": "..."}` | Cửa hàng trưởng |
| GET | `/api/goods-receipts?supplierId=&...`, `/api/goods-receipts/{id}` | Phiếu nhập kho | Mọi vai trò |
| POST | `/api/goods-receipts` | Nhận hàng theo đơn: số nhận đạt (≤ số còn lại), số hỏng/thiếu (bắt buộc ghi chú), số hoá đơn NCC. Cộng kho, tính lại giá vốn, ghi công nợ | Cửa hàng trưởng, nhân viên bán hàng |
| GET | `/api/supplier-returns?supplierId=&...`, `/api/supplier-returns/{id}` | Phiếu trả hàng NCC | Cửa hàng trưởng, kế toán |
| POST | `/api/supplier-returns` | Trả hàng NCC từ tồn bán được hoặc hàng lỗi; giá theo lần nhập gần nhất từ NCC đó; trừ công nợ | Cửa hàng trưởng |
| GET | `/api/transfers?status=&...`, `/api/transfers/{id}` | Phiếu chuyển kho (của cửa hàng gửi hoặc nhận) | Cửa hàng trưởng, nhân viên bán hàng |
| POST | `/api/transfers` | Lập phiếu = xuất đi ngay từ tồn bán được | Cửa hàng trưởng |
| POST | `/api/transfers/{id}/receive` | Cửa hàng nhận xác nhận số thực nhận (thiếu phải ghi chú) | Cửa hàng trưởng, nhân viên bán hàng |
| POST | `/api/transfers/{id}/cancel` | Huỷ khi đang chuyển, hàng về lại cửa hàng gửi | Cửa hàng trưởng |
| GET | `/api/stocktakes?status=&...`, `/api/stocktakes/{id}` | Phiếu kiểm kê | Cửa hàng trưởng, nhân viên bán hàng |
| POST | `/api/stocktakes` | Mở phiếu: `{"kind": "BOOK"}`, `{"productIds": [...]}` hoặc `{}` (toàn bộ). Mỗi cửa hàng một phiếu đang mở | Cửa hàng trưởng |
| PUT | `/api/stocktakes/{id}/counts` | Ghi số đếm và nguyên nhân (lưu nhiều lần; `countedQuantity: null` xoá số đếm) | Cửa hàng trưởng, nhân viên bán hàng |
| POST | `/api/stocktakes/{id}/balance` | Cân bằng kho theo phần chênh lệch | Cửa hàng trưởng |
| POST | `/api/stocktakes/{id}/cancel` | Huỷ phiếu đang mở | Cửa hàng trưởng |
| GET / POST | `/api/write-offs`, `/api/write-offs/{id}` | Phiếu xuất huỷ (giá trị theo giá vốn) | Xem: cửa hàng trưởng, kế toán. Lập: cửa hàng trưởng |
| GET | `/api/payables?q=&outstandingOnly=` | Công nợ từng NCC: còn phải trả, quá hạn, hạn gần nhất | Cửa hàng trưởng, kế toán |
| GET | `/api/payables/{supplierId}`, `/api/payables/{supplierId}/transactions?page=&size=` | Công nợ một NCC; sổ chi tiết (nhập +, trả hàng −, thanh toán −) kèm số dư sau mỗi dòng | Cửa hàng trưởng, kế toán |
| POST | `/api/payables/{supplierId}/payments` | Ghi nhận thanh toán: `{"amount", "method": "BANK_TRANSFER"\|"CASH", "reference", "note"}`. Vượt số nợ: 422 `PAYMENT_EXCEEDS_BALANCE` | **Chỉ kế toán** |

## Nhân viên, Vai trò, Phân quyền

Mô hình, danh sách quyền và chốt chặn: [docs/phan-quyen.md](phan-quyen.md).

| Method | Đường dẫn | Mô tả | Quyền |
|---|---|---|---|
| GET | `/api/employees?q=&storeId=&active=&page=&size=` | Tra cứu nhân viên: `q` là mã, tên, SĐT; kèm vai trò được phân công. Chỉ trả về nhân viên của cửa hàng có quyền xem | `EMPLOYEE_VIEW` |
| GET | `/api/employees/{id}` | Hồ sơ một nhân viên | `EMPLOYEE_VIEW` tại cửa hàng của nhân viên; ai cũng xem được hồ sơ của mình |
| POST | `/api/employees` | Thêm nhân viên: `{"name", "title", "male", "dateOfBirth", "phoneNumber", "citizenId", "address", "storeId"}`. Mã do server sinh; trả về **mật khẩu tạm** (chỉ một lần). Chưa có vai trò nào | `EMPLOYEE_MANAGE` tại cửa hàng đó |
| PUT | `/api/employees/{id}` | Sửa hồ sơ, đổi cửa hàng gốc, `"active": false` cho thôi việc (đóng mọi phiên của người đó) | `EMPLOYEE_MANAGE` |
| POST | `/api/employees/{id}/reset-password` | Đặt lại mật khẩu tạm, đóng mọi phiên của người đó | `EMPLOYEE_MANAGE` |
| GET | `/api/employees/{id}/access` | Phân công, quyền lẻ và quyền thực tế (theo từng cửa hàng) | `ACCESS_ASSIGN`; ai cũng xem được của mình |
| PUT | `/api/employees/{id}/access` | Thay toàn bộ phân công và quyền lẻ: `{"assignments": [{"roleId", "storeId"}], "overrides": [{"permission", "storeId", "grant"}]}`. `storeId: null` = toàn chuỗi | `ACCESS_ASSIGN` tại các cửa hàng bị đổi |
| GET | `/api/roles`, `/api/roles/{id}` | Vai trò, quyền của vai trò, số người đang được phân công | `ROLE_MANAGE` hoặc `ACCESS_ASSIGN` |
| POST / PUT | `/api/roles`, `/api/roles/{id}` | Thêm / sửa vai trò: `{"name", "description", "permissions": [...]}` | `ROLE_MANAGE` |
| DELETE | `/api/roles/{id}` | Xoá vai trò không còn ai được phân công | `ROLE_MANAGE` |
| GET | `/api/access-audit?employeeId=&roleId=&action=&from=&to=&page=&size=` | Nhật ký phân quyền: ai đổi gì của ai, lúc nào, nội dung thay đổi | `ROLE_MANAGE` |

Thao tác trên nhân viên B (sửa, đặt lại mật khẩu, phân quyền) còn cần người gọi **có mọi quyền B đang có**. Mã lỗi riêng: `SELF_ACCESS_CHANGE` (tự đổi quyền, cửa hàng gốc, trạng thái của mình), `EMPLOYEE_OUTRANKS` (B có quyền vượt người gọi), `PERMISSION_NOT_HELD` (giao quyền mình không có), `LAST_ADMIN`, `ADMIN_ROLE_LOCKED`, `ROLE_NAME_TAKEN`, `ROLE_IN_USE`.

## Khuyến mãi

Nghiệp vụ: [docs/nghiep-vu-khuyen-mai.md](nghiep-vu-khuyen-mai.md).

| Method | Đường dẫn | Mô tả | Quyền |
|---|---|---|---|
| GET | `/api/promotions?q=&kind=PRODUCT\|ORDER&status=&storeId=&page=&size=` | Danh sách chương trình, mới nhất trước. `q`: mã **bắt đầu bằng** hoặc tên **chứa**. `status`: `DRAFT`, `SCHEDULED`, `RUNNING`, `ENDED`, `STOPPED` (sắp diễn ra, đang diễn ra, đã kết thúc suy ra từ ngày). `storeId`: chương trình áp dụng tại cửa hàng đó (gồm toàn chuỗi). Kèm cửa hàng áp dụng, số sản phẩm | Mọi nhân viên |
| GET | `/api/promotions/{id}` | Chi tiết: sản phẩm (giá bán, giá sau giảm, giá vốn), cửa hàng, cảnh báo (`OVERLAP` trùng chương trình khác, `BELOW_COST` thấp hơn giá vốn), lịch sử thao tác, người và lí do dừng | Mọi nhân viên |
| POST | `/api/promotions` | Tạo chương trình **nháp**: `{"name", "description", "kind", "discountType": "PERCENT"\|"PRICE"\|"FIXED_PRICE", "discount", "maxDiscount", "minSubtotal", "membersOnly", "minimumRank", "excludeDiscountedItems", "allowReturns", "startedDate", "endedDate", "storeIds": [], "productIds": []}`. `storeIds` rỗng = toàn chuỗi. Đồng giá chỉ cho khuyến mãi sản phẩm; `maxDiscount` chỉ với giảm %. Mã do server sinh | `PROMOTION_MANAGE` tại mọi cửa hàng áp dụng |
| PUT | `/api/promotions/{id}` | Sửa (cùng nội dung). Nháp, sắp diễn ra: sửa mọi thứ trừ loại. Đang diễn ra: chỉ tên, mô tả, ngày kết thúc (≥ hôm nay), "Cho đổi trả"; đổi trường khác: 409 `PROMOTION_NOT_EDITABLE` kèm `fields`. Đã kết thúc, đã dừng: 409 | `PROMOTION_MANAGE` tại cửa hàng cũ và mới |
| POST | `/api/promotions/{id}/activate` | Kích hoạt nháp (khuyến mãi sản phẩm phải có sản phẩm) | `PROMOTION_MANAGE` |
| POST | `/api/promotions/{id}/stop` | Dừng ngay chương trình sắp diễn ra, đang diễn ra: `{"reason"}`. Hoá đơn tính tiền sau đó không còn được giảm | `PROMOTION_MANAGE` |
| DELETE | `/api/promotions/{id}` | Xoá chương trình **nháp** | `PROMOTION_MANAGE` |
| GET | `/api/products?...&publisher=&brandId=` | Tìm sản phẩm thêm `publisher` (nhà xuất bản **chứa**) và `brandId`, để thêm sản phẩm theo nhóm vào chương trình | Mọi nhân viên |

Thay đổi ở API đã có:
- `/api/sales/quote`, `/api/sales/checkout`: chỉ tính chương trình đang chạy **tại cửa hàng của người bán**. Mỗi dòng có `promotionId`, `promotionName`, `returnable`; kết quả có `promotionHints` (khuyến mãi hoá đơn sắp đạt: còn thiếu bao nhiêu, sẽ được giảm bao nhiêu). Chỉ định khuyến mãi hoá đơn không áp dụng được: 422 `PROMOTION_NOT_APPLICABLE`.
- `/api/bills/{id}`: dòng có `promotionName`, `returnable`. `/api/bills/{id}/returnable`: dòng có `promotionName`, `defectExchangeOnly`.
- `/api/returns`, `/api/returns/quote`: trả dòng không cho đổi trả: 422 `PROMOTION_ITEM_NOT_RETURNABLE`, trừ khi là đổi hàng lỗi 1-1 (loại `EXCHANGE`, hàng đổi đúng sản phẩm đó, đúng số lượng, `restockQuantity` = 0).

## Ca thu ngân, Quỹ tiền mặt, Phiên đăng nhập

Nghiệp vụ: [docs/nghiep-vu-ca-va-quy-tien-mat.md](nghiep-vu-ca-va-quy-tien-mat.md). Số đếm gửi theo mệnh giá: `"counts": [{"denomination": 500000, "quantity": 2}]` (mệnh giá trong `Denominations`, không trùng). Người xác nhận tại quầy: `{"employeeId", "password"}` của chính họ, là nhân viên khác, đang làm việc, cùng cửa hàng.

| Method | Đường dẫn | Mô tả | Quyền |
|---|---|---|---|
| GET | `/api/registers?storeId=` | Quầy của cửa hàng (mặc định cửa hàng gốc), kèm ca đang mở | Thu ngân ở cửa hàng gốc (`SALE_CREATE`), hoặc `CASH_VIEW` / `CASH_MANAGE` tại cửa hàng |
| POST / PUT | `/api/registers`, `/api/registers/{id}` | Thêm / sửa quầy: `{"storeId", "name", "active"}`. Mã `<cửa hàng>-Q<số>`; không đổi được cửa hàng; không ngừng dùng quầy đang mở ca | `CASH_MANAGE` |
| GET | `/api/registers/{id}/session` | Ca đang mở của quầy (404 `CASH_SESSION_NOT_FOUND` nếu chưa mở) | Như danh sách quầy |
| GET / PUT | `/api/cash-settings/{storeId}` | Cài đặt quỹ: `{"openingFloat", "varianceTolerance"}` (tiền lẻ để lại đầu ca, ngưỡng chênh lệch) | Xem như danh sách quầy; sửa cần `CASH_MANAGE` |
| POST | `/api/cash-sessions` | Mở ca: `{"registerId", "counts", "note"}`. Chỉ ở cửa hàng gốc; quầy đã có ca: 409 `CASH_SESSION_ALREADY_OPEN`; ngày đã kết toán: 409 `DAY_ALREADY_CLOSED` | `SALE_CREATE` |
| GET | `/api/cash-sessions?storeId=&registerId=&status=OPEN\|CLOSED&pendingReview=&from=&to=&page=&size=` | Danh sách ca, mới nhất trước; `pendingReview=true`: ca chênh lệch vượt ngưỡng chờ quản lý xác nhận | `CASH_VIEW` |
| GET | `/api/cash-sessions/{id}` | Chi tiết: số đếm đầu ca, kết ca, nộp giữa ca, tiền thu theo phương thức, tiền phải có, chênh lệch. Thu ngân đang giữ ca (không có `CASH_VIEW`) nhận bản **đếm mù** (`blind: true`, không có số hệ thống) | `CASH_VIEW`; người trong ca |
| POST | `/api/cash-sessions/{id}/drops` | Nộp tiền giữa ca: `{"counts", "note", "approver"}`; người xác nhận cần `CASH_MANAGE` | Thu ngân của cửa hàng hoặc `CASH_MANAGE` |
| POST | `/api/cash-sessions/{id}/close` | Kết ca: `{"counts", "keptFloat", "note", "witness"}`. Trả về đủ tiền phải có, chênh lệch. Người không mở ca kết là **kết hộ** (cần `CASH_MANAGE`) Quầy còn mã PayOS / MoMo đang chờ (chưa quá hạn + 2 phút): 409 `PAYMENT_PENDING` | Người mở ca hoặc `CASH_MANAGE` |
| PUT | `/api/cash-sessions/{id}/explanation` | Ghi lí do chênh lệch: `{"note"}` (trước khi kết toán ngày) | Người trong ca hoặc `CASH_MANAGE` |
| POST | `/api/cash-sessions/{id}/review` | Quản lý xác nhận chênh lệch vượt ngưỡng: `{"note"}`. Cần có lí do trước; không tự xác nhận ca mình mở | `CASH_MANAGE` |
| GET | `/api/day-closes/preview?storeId=&date=` | Số liệu ngày trước khi chốt: tiền thu theo phương thức, tổng chênh lệch, tiền mặt phải nộp, các ca, `blockers` (lí do chưa chốt được) | `CASH_VIEW` |
| POST | `/api/day-closes` | Kết toán ngày: `{"storeId", "businessDate", "atmSettlement", "note"}`. Còn vướng: 409 `DAY_CLOSE_BLOCKED` kèm `blockers`; đã chốt: 409 `DAY_ALREADY_CLOSED` | `CASH_MANAGE` |
| GET | `/api/day-closes?storeId=&from=&to=&page=&size=`, `/api/day-closes/{id}` | Phiếu kết toán ngày | `CASH_VIEW` |
| POST | `/api/petty-cash` | Lập phiếu thu / phiếu chi ngoài bán hàng trong ca đang mở của quầy: `{"kind": "CASH_OUT"\|"CASH_IN", "category", "amount", "reason", "counterparty", "reference", "registerId", "approver"}`. Bản web: quầy theo cookie mã máy (`registerId` bỏ trống hoặc đúng quầy đó); JavaFX / Swing: `registerId` bắt buộc. Phiếu chi vượt `PETTY_CASH_APPROVAL_LIMIT` mà người lập không có `PETTY_CASH_APPROVE`: cần `approver`, không có: 422 `PETTY_CASH_APPROVAL_REQUIRED`; chi quá tiền trong két: 422 `PETTY_CASH_EXCEEDS_DRAWER`; quầy chưa mở ca: 409 `CASH_SESSION_REQUIRED` ([quy-tien-mat.md](quy-tien-mat.md)) | `PETTY_CASH_CREATE` |
| GET | `/api/petty-cash?storeId=&kind=&category=&status=DONE\|VOIDED&sessionId=&registerId=&from=&to=&q=&page=&size=`, `/api/petty-cash/summary?…` | Danh sách phiếu (mới nhất trước), tổng phiếu chi / thu đã ghi quỹ và số phiếu huỷ theo cùng bộ lọc | `PETTY_CASH_VIEW` |
| GET | `/api/petty-cash/policy` | Hạn mức phiếu chi không cần duyệt, `canApprove` ở cửa hàng gốc, khoản mục | Ai đăng nhập cũng được |
| GET | `/api/petty-cash/{id}` | Chi tiết kèm lịch sử (lập, duyệt, huỷ) | `PETTY_CASH_VIEW` tại cửa hàng, hoặc người lập |
| POST | `/api/petty-cash/{id}/void` | Huỷ phiếu: `{"reason"}`; chỉ khi ca của phiếu còn mở, phiếu chưa huỷ (409 `PETTY_CASH_NOT_VOIDABLE`) | `PETTY_CASH_APPROVE` |
| GET | `/api/legacy/cash-counts`, `/api/legacy/accounting-vouchers` (`?from=&to=&page=&size=`, `/{id}`) | Phiếu kiểm tiền `KTI…`, phiếu kết toán `KTO…` của hệ thống cũ, chỉ xem | `CASH_VIEW` |
| GET | `/api/sessions?storeId=&employeeId=&from=&to=&openOnly=&page=&size=` | Phiên đăng nhập: cửa hàng, địa chỉ máy, cách kết thúc (`LOGOUT`, `REPLACED`, `ENDED_BY_MANAGER`, `ACCOUNT_CHANGED`, `EXPIRED`) | `SHIFT_VIEW` |
| POST | `/api/sessions/{id}/end` | Đăng xuất từ xa một phiên đang mở (không phải phiên của mình) | `EMPLOYEE_MANAGE` tại cửa hàng của người đó, và có mọi quyền người đó có |

Thay đổi ở API đã có:
- `/api/sales/checkout`: thêm `registerId` (quầy của máy). Mọi hoá đơn (tiền mặt và ATM) phải thanh toán trong ca đang mở của quầy: chưa mở ca: 409 `CASH_SESSION_REQUIRED`; không gửi quầy mà cửa hàng có nhiều quầy đang mở ca: 422 `REGISTER_REQUIRED`. Hoá đơn ghi cửa hàng và ca.
- `/api/returns/{id}/approve`: thêm `registerId`; đơn khách trả thêm tiền cần ca đang mở như thanh toán. Đơn đổi trả ghi cửa hàng lập đơn.
- V17: `CashTotalsDto` (tổng của ca, xem trước và phiếu kết toán ngày) thêm `pettyCashOut`, `pettyCashIn`; tiền phải có khi kết ca trừ phiếu chi, cộng phiếu thu (phiếu đã huỷ không tính). Máy quầy cũ bỏ qua hai trường mới.
- `/api/auth/login`: ghi cửa hàng gốc và địa chỉ máy. Phiên có token đã hết hạn được đóng là "Hết hạn" nên không còn báo "đang đăng nhập ở máy khác"; đăng nhập đè đóng phiên cũ là `REPLACED`.

## Thống kê

Nghiệp vụ: [docs/nghiep-vu-thong-ke.md](nghiep-vu-thong-ke.md). Mọi đường dẫn chỉ đọc, cần `REPORT_VIEW`. Tham số chung: `storeId` (bỏ trống = mọi cửa hàng được xem; có `REPORT_VIEW` ở mọi cửa hàng thì là "Toàn chuỗi", gồm cả hoá đơn cũ không rõ cửa hàng), `from`, `to` (ngày `yyyy-MM-dd`, gồm cả hai đầu, tối đa 366 ngày, phần sau hôm nay bị cắt). Sai kỳ: 400 `VALIDATION_FAILED`; cửa hàng không có quyền: 403 `ACCESS_DENIED`. Không có `REPORT_PROFIT_VIEW` ở mọi cửa hàng trong phạm vi thì các trường giá vốn, lợi nhuận, giá trị tồn là `null`.

| Method | Đường dẫn | Mô tả |
|---|---|---|
| GET | `/api/reports/sales?storeId=&from=&to=&compare=NONE\|PREVIOUS_PERIOD\|PREVIOUS_YEAR&grouping=DAY\|WEEK\|MONTH` | Doanh thu: tổng (tiền hàng, giảm giá sản phẩm, giảm giá hoá đơn, doanh số, hàng trả, hàng giao khi đổi, doanh số thuần, VAT, **doanh thu thuần chưa VAT**, giá vốn, lợi nhuận gộp), chuỗi theo ngày / tuần / tháng, kỳ so sánh, theo cửa hàng, theo thuế suất, theo phương thức thanh toán |
| GET | `/api/reports/documents?storeId=&from=&to=` | Hoá đơn và đơn đổi trả tạo nên số liệu, mới nhất trước, tối đa 1.000 dòng (`truncated`) |
| GET | `/api/reports/products?storeId=&from=&to=` | Theo sản phẩm: bán, trả, thực bán, doanh số thuần, doanh thu thuần, giá vốn, lợi nhuận gộp, tồn hiện tại |
| GET | `/api/reports/slow-movers?storeId=&days=90` | Hàng còn tồn mà không bán được trong `days` ngày (1–3650), bỏ qua hàng mới nhập trong khoảng đó |
| GET | `/api/reports/promotions?storeId=&from=&to=` | Theo chương trình: số hoá đơn, số lượng, tiền giảm, doanh số; hoá đơn có và không có khuyến mãi |
| GET | `/api/reports/customers?storeId=&from=&to=&compare=` | Khách thành viên: khách mua, khách mới (hoá đơn đầu tiên trong cả chuỗi nằm trong kỳ), khách quay lại, mua từ hai lần; theo hạng, giới tính và nhóm tuổi; 20 khách mua nhiều nhất (số điện thoại che giữa) |
| GET | `/api/reports/employees?storeId=&from=&to=` | Người bán: ngày có bán, số hoá đơn, doanh số, giảm giá, hàng trả (tính cho người bán hoá đơn gốc), doanh thu thuần, lợi nhuận gộp. Ca thu ngân (số ca, thừa, thiếu, vượt ngưỡng) chỉ có khi có thêm `CASH_VIEW` ở mọi cửa hàng trong phạm vi |

Quy ước tính: hoá đơn tính vào ngày thanh toán, tại cửa hàng của hoá đơn; đơn đổi trả tính vào ngày xác nhận, tại cửa hàng nhận lại hàng, giá vốn hoàn đúng giá vốn lúc bán. Doanh thu thuần chưa VAT = doanh số thuần − VAT tách theo thuế suất của từng dòng.

## Nhập sản phẩm từ Excel

Nghiệp vụ: [docs/nghiep-vu-nhap-san-pham-excel.md](nghiep-vu-nhap-san-pham-excel.md). Luồng ba bước: tải file lên để kiểm tra (chưa ghi gì vào danh mục), xem trước, rồi ghi các dòng hợp lệ. Chỉ thêm mới, không sửa sản phẩm có sẵn.

| Method | Đường dẫn | Mô tả | Quyền |
|---|---|---|---|
| GET | `/api/product-imports/template` | File mẫu `.xlsx`: sheet hướng dẫn, `Sach`, `VanPhongPham`, danh sách chọn (thể loại, nguồn gốc, thương hiệu...) | `PRODUCT_IMPORT` |
| POST | `/api/product-imports` | Tải file lên (multipart, trường `file`): chỉ `.xlsx`, tối đa 50 MB (quá thì 413 `FILE_TOO_LARGE`), 1.000 dòng. File không đọc được, sai mẫu: 422 `IMPORT_FILE_INVALID`. Trả 201 kèm kết quả kiểm tra từng dòng: `OK`, `WARNING`, `ERROR`, `SKIPPED` (trùng ISBN, mã vạch với sản phẩm có sẵn: "Đã có SPxxxx"), lỗi và cảnh báo theo cột, số ảnh hợp lệ | `PRODUCT_IMPORT` |
| GET | `/api/product-imports/{id}` | Xem lại kết quả kiểm tra, sau khi ghi thì kết quả ghi (`CREATED` kèm mã sản phẩm, `FAILED` kèm lí do). Không có: 404 `IMPORT_NOT_FOUND` | Người tải lên hoặc `PRODUCT_IMPORT` |
| GET | `/api/product-imports/{id}/rows/{sheet}/{row}/images/{n}?size=` | Ảnh thứ `n` (0 là ảnh chính) của một dòng; `size` là cạnh dài tối đa, mặc định 160, 0 là ảnh đã kiểm tra | Như trên |
| POST | `/api/product-imports/{id}/commit` | Ghi các dòng `OK`, `WARNING`; mỗi dòng một giao dịch, dòng lỗi lúc ghi không làm hỏng dòng khác. Ghi lần hai: 409 `IMPORT_ALREADY_COMMITTED`; đã huỷ, hết hạn: 409 `IMPORT_NOT_COMMITTABLE` | `PRODUCT_IMPORT`, chỉ người đã tải file lên |
| GET | `/api/product-imports/{id}/errors.xlsx` | File lỗi: các dòng lỗi (lúc kiểm tra và lúc ghi) kèm ảnh và cột "Lỗi", sửa xong tải lên lại được | Người tải lên hoặc `PRODUCT_IMPORT` |
| DELETE | `/api/product-imports/{id}` | Huỷ lần tải lên chưa ghi (trạng thái `CANCELLED`, xoá ảnh tạm). Trả 204 | `PRODUCT_IMPORT`, chỉ người đã tải file lên |
| GET | `/api/products/lookup?code=` | Tìm một sản phẩm theo mã sản phẩm, ISBN (cả ISBN-10) hoặc mã vạch, dùng khi quét ở quầy. Không có: 404 `PRODUCT_NOT_FOUND` | Mọi nhân viên |

Thay đổi ở API đã có:
- `/api/products`: sản phẩm có thêm `isbn`, `barcode`; thêm, sửa gửi được hai trường này (ISBN-10 tự đổi sang 13; mã vạch 8, 12, 13 hoặc 14 chữ số đúng số kiểm tra; không trùng, sai thì 400 `VALIDATION_FAILED` kèm `errors.isbn`, `errors.barcode`). Tham số `id` khớp cả ISBN và mã vạch.

## Voucher

Nghiệp vụ: [docs/nghiep-vu-voucher.md](nghiep-vu-voucher.md). Mã gửi lên ở dạng nào cũng được (chữ thường, có gạch nối, có khoảng trắng); server chuẩn hoá (chữ hoa, bỏ gạch nối và khoảng trắng) và trả về dạng hiển thị `TET26-K7QM-8XPA-R`. Thao tác trên một đợt cần quyền tại **mọi** cửa hàng của đợt (đợt toàn chuỗi: mọi cửa hàng).

| Method | Đường dẫn | Mô tả | Quyền |
|---|---|---|---|
| GET | `/api/voucher-batches?q=&status=DRAFT\|ACTIVE\|ENDED\|STOPPED&storeId=&page=&size=` | Danh sách đợt, mới nhất trước, kèm số mã theo trạng thái. `ENDED` (hết hạn) suy ra từ ngày kết thúc | `VOUCHER_MANAGE` hoặc `VOUCHER_EXPORT` |
| POST | `/api/voucher-batches` | Tạo đợt **nháp**: `{"name", "description", "prefix", "discountType": "PERCENT"\|"PRICE", "discount", "maxDiscount", "minSubtotal", "membersOnly", "minimumRank", "combineWithOrderPromotion", "excludeDiscountedItems", "customerBound", "startDate", "endDate", "validDays", "storeIds": []}`. Phải có `endDate` hoặc `validDays`; `maxDiscount` chỉ với giảm %; tiền tố tối đa 6 kí tự trong bảng 31 kí tự, không bắt đầu bằng `SP` + chữ số. Mã `VC` + ngày + số thứ tự | `VOUCHER_MANAGE` |
| POST | `/api/voucher-batches/warnings` | Cảnh báo `DEEP_DISCOUNT` trước khi lưu (giảm trên 50%, giảm tiền lớn hơn nửa đơn tối thiểu, dùng chung khuyến mãi hoá đơn) | `VOUCHER_MANAGE` |
| GET | `/api/voucher-batches/{id}` | Chi tiết: điều kiện, cửa hàng, số mã, điều kiện in trên phiếu (`terms`), cảnh báo, `manageable`/`exportable` cho người xem | Như danh sách, tại một cửa hàng của đợt |
| PUT | `/api/voucher-batches/{id}` | Sửa. Nháp: mọi thứ (tiền tố không đổi khi đã có mã). Đang chạy, hết hạn: chỉ tên, mô tả, ngày kết thúc; đổi trường khác: 409 `VOUCHER_BATCH_NOT_EDITABLE` kèm `fields`. Đã dừng: 409 | `VOUCHER_MANAGE` |
| DELETE | `/api/voucher-batches/{id}` | Xoá đợt **nháp** (cả mã của nó) | `VOUCHER_MANAGE` |
| POST | `/api/voucher-batches/{id}/activate`, `/stop` | Kích hoạt nháp; dừng ngay (`{"reason"}`), mọi mã chưa dùng hết hiệu lực | `VOUCHER_MANAGE` |
| GET | `/api/voucher-batches/{id}/events?page=&size=` | Lịch sử đợt, mới nhất trước | Như chi tiết |
| GET | `/api/voucher-batches/{id}/codes?status=NEW\|ISSUED\|USED\|EXPIRED\|CANCELLED&q=&page=&size=` | Mã của đợt (`q`: một phần mã). Mã bị che (`TET26-****-**PA-R`) nếu người xem không có `VOUCHER_EXPORT` tại mọi cửa hàng của đợt | Như chi tiết |
| POST | `/api/voucher-batches/{id}/codes/generate` | Sinh mã: `{"quantity"}` (1–10.000 mỗi lần, tối đa 100.000 mã mỗi đợt). Chỉ nháp hoặc đang chạy | `VOUCHER_MANAGE` |
| POST | `/api/voucher-batches/{id}/codes/import` | Nhập mã đối tác: `{"codes": []}` (chữ, số, dài 4–20). Cả danh sách hoặc không gì: sai thì 400 `VALIDATION_FAILED` kèm `errors["codes[i]"]` (sai định dạng, trùng trong danh sách, đã có) | `VOUCHER_MANAGE` |
| POST | `/api/voucher-batches/{id}/codes/issue` | Phát hành (đợt đang chạy): `{"all": true}` \| `{"codeIds": []}` \| `{"fromCode", "toCode"}` \| `{"customerId"}` (lấy một mã chưa phát hành, bắt buộc với đợt gắn khách), kèm `note`. Hạn mã = giao của khoảng ngày đợt và N ngày từ hôm nay; rỗng thì 409. Không còn mã: 409 `VOUCHER_NO_CODE_AVAILABLE` | `VOUCHER_MANAGE` |
| POST | `/api/voucher-batches/{id}/codes/cancel` | Huỷ mã chưa phát hành, đã phát hành: `{"codeIds": []}` hoặc `{"fromCode", "toCode"}`, kèm `reason` | `VOUCHER_MANAGE` |
| GET | `/api/voucher-batches/{id}/codes/export` | Toàn bộ mã (không che) và điều kiện in phiếu; ghi nhật ký `EXPORTED` | `VOUCHER_EXPORT` tại mọi cửa hàng của đợt |
| GET | `/api/voucher-codes/{code}` | Tra mã: trạng thái, các lần dùng, toàn bộ lịch sử. Sai định dạng hoặc không có: 404 `VOUCHER_CODE_NOT_FOUND` | `VOUCHER_MANAGE`, xem được đợt của mã |
| GET | `/api/voucher-entry-locks?storeId=` | Nhân viên có lần nhập sai đang tính, người bị khoá trước | `VOUCHER_MANAGE` |
| POST | `/api/voucher-codes/unlock` | Mở khoá ô voucher: `{"employeeId"}` | `VOUCHER_MANAGE` tại cửa hàng gốc của nhân viên và nơi đã nhập sai |
| GET | `/api/reports/vouchers?storeId=&from=&to=` | Theo đợt: số mã đã tạo, đã phát hành, đã dùng, hết hạn chưa dùng, đã huỷ, tỉ lệ dùng, tiền giảm, doanh số hoá đơn có mã; đơn trung bình có và không có mã; tiền giảm theo thuế suất. Tham số như mục Giai đoạn 8 | `REPORT_VIEW` |

Thay đổi ở API đã có:
- `/api/sales/quote`, `/api/sales/checkout`: thêm `voucherCode` (bỏ trống = không dùng mã). Kết quả có `voucher` (mã, đợt, tiền giảm, có dùng chung khuyến mãi hoá đơn không), `betterPromotion` (khuyến mãi tự động giảm nhiều hơn mã, để gợi ý bỏ mã), mỗi dòng có `voucherDiscount`. Mã không dùng được: 422 `VOUCHER_NOT_APPLICABLE` kèm `errors.reason` (`NOT_FOUND`, `USED`, `EXPIRED`, `MIN_SUBTOTAL`...) và lí do trong `detail`; nhập sai quá nhiều: 429 `VOUCHER_ENTRY_LOCKED` kèm `errors.lockedUntil`. Hai quầy thanh toán cùng một mã: một quầy được, quầy kia nhận 422 lí do `USED`.
- `/api/sales/drafts`: thêm `voucherCode` (chỉ kiểm tra định dạng, sai thì 400 `errors.voucherCode`; không giữ chỗ mã).
- `/api/bills`, `/api/bills/{id}`: thêm `voucherCode`, `voucherDiscount`; giảm giá hoá đơn (`orderDiscount`) không gồm voucher.
- `/api/reports/sales`: thêm `voucherDiscount`; giảm giá hoá đơn ở đây và ở `/api/reports/promotions` không gồm voucher.

## Quản trị hệ thống

Quyền: [phan-quyen.md](phan-quyen.md) mục 14.

| Method | Đường dẫn | Mô tả | Quyền |
|---|---|---|---|
| GET | `/api/admin/stores` | Mọi cửa hàng (cả đã ngừng hoạt động) kèm `active`, số quầy (`registers`, `activeRegisters`), số ca đang mở, số nhân viên đang làm có cửa hàng gốc ở đó, `createdAt`, `updatedAt`, `deactivatedAt` | `STORE_MANAGE` |
| GET | `/api/admin/stores/{id}` | Một cửa hàng như trên; không có: 404 `STORE_NOT_FOUND` | `STORE_MANAGE` |
| POST | `/api/admin/stores` | Thêm: `{"storeId", "name", "address", "phoneNumber"}`. `storeId` trống thì cấp `ST` + 3 chữ số kế tiếp (lớn nhất trong các mã dạng `ST<số>` cộng 1); gõ mã thì chữ, số 2–20 kí tự, viết hoa, trùng thì 400 `errors.storeId`. Tên trùng (không phân biệt hoa thường) 400 `errors.name`. Trong cùng giao dịch tạo quầy `<mã>-Q1` "Quầy 1", dòng tồn kho 0 cho mọi sản phẩm; tiền lẻ đầu ca, ngưỡng chênh lệch lấy mặc định V7. Trả 201 | `STORE_MANAGE` |
| PUT | `/api/admin/stores/{id}` | Sửa tên, địa chỉ, số điện thoại (`storeId` trong thân bị bỏ qua: mã không đổi được) | `STORE_MANAGE` |
| GET | `/api/admin/stores/{id}/deactivation` | Xem trước khi ngừng hoạt động: `blockers` (`kind`, `count`, tối đa 20 `references`), `activeEmployees`, `employeesLosingLogin`, `activeRegisters` | `STORE_MANAGE` |
| PUT | `/api/admin/stores/{id}/status` | `{"active": false\|true, "reason"}`. Ngừng hoạt động khi còn việc dở: 409 `STORE_DEACTIVATION_BLOCKED` kèm `storeId`, `blockers` (tên các `StoreBlocker`) và danh sách trong `detail`; cửa hàng gốc của chính mình khi không có phân công nơi khác: 403 `SELF_ACCESS_CHANGE`. Gửi đúng trạng thái đang có thì không đổi gì | `STORE_MANAGE` |
| GET | `/api/admin/stores/{id}/history` | Nhật ký cửa hàng (`CREATED`, `UPDATED`, `DEACTIVATED`, `REACTIVATED`), mới nhất trước | `STORE_MANAGE` |
| GET | `/api/admin/settings` | Các tham số: `key`, `group`, `label`, `unit`, `min`, `max`, `description`, `value` (đang áp dụng), `defaultValue` (application.yml), lần sửa cuối | `SYSTEM_SETTINGS` |
| PUT | `/api/admin/settings` | `{"values": {"RETURN_WINDOW_DAYS": 10, ...}}`, chỉ gửi tham số cần đổi. Ngoài giới hạn: 400 `VALIDATION_FAILED` kèm `errors.<KEY>` và không lưu gì. Có hiệu lực ngay trên server (không cần khởi động lại); trả toàn bộ tham số sau khi lưu | `SYSTEM_SETTINGS` |
| GET | `/api/admin/settings/history?page=&size=` | Lịch sử thay đổi cài đặt và thông tin doanh nghiệp (khoá `COMPANY.<trường>`), mới nhất trước | `SYSTEM_SETTINGS` |
| GET | `/api/company` | Thông tin doanh nghiệp in trên phiếu: `name`, `slogan`, `taxCode`, `address`, `hotline`, `website`, `receiptFooter` | Mọi nhân viên đăng nhập |
| PUT | `/api/company` | Sửa thông tin trên (tên bắt buộc; MST 10, 12 chữ số hoặc `10 số-3 số`; ô trống thành `null`); mỗi trường đổi ghi một dòng lịch sử | `SYSTEM_SETTINGS` |
| GET | `/api/catalog-limits` | Giới hạn ảnh sản phẩm hiện hành: `maxImagesPerProduct`, `maxImageBytes` | Mọi nhân viên đăng nhập |

Tham số (`SystemSettingKey`): `RETURN_WINDOW_DAYS` (0–365 ngày), `REFUND_DAYS` (1–90 ngày), `MAX_DRAFTS_PER_EMPLOYEE` (1–50), `DRAFT_MAX_AGE_HOURS` (1–720 giờ), `VOUCHER_MAX_FAILED_ATTEMPTS` (1–100), `VOUCHER_FAILED_WINDOW_MINUTES` (1–1440 phút), `MAX_IMAGES_PER_PRODUCT` (1–30), `MAX_IMAGE_MEGABYTES` (1–20 MB).

Thay đổi ở API đã có:
- `/api/stores` và cửa hàng trong khuyến mãi, đợt voucher: thêm `phoneNumber`, `active`. Danh sách vẫn gồm cửa hàng đã ngừng hoạt động (để lọc lịch sử, thống kê).
- `/api/bills/{id}`, kết quả thanh toán: thêm `storePhone`.
- Thao tác tại cửa hàng đã ngừng hoạt động trả 422 `STORE_INACTIVE` kèm `storeId`: mở ca, thanh toán, lưu tạm và tính tiền đơn tạm, lập đổi trả, chuyển kho tới hoặc từ, nhận hàng chuyển tới, kiểm kê, xuất huỷ, đơn đặt hàng, nhận hàng nhà cung cấp, trả hàng nhà cung cấp; khuyến mãi, đợt voucher mới (hoặc thêm cửa hàng khi sửa); đăng nhập của nhân viên chỉ có phân công ở cửa hàng đó. Thêm nhân viên hoặc chuyển nhân viên sang cửa hàng đã ngừng: 400 `errors.storeId`.
- Hạn đổi trả, hạn hoàn tiền, số đơn tạm, thời gian giữ đơn tạm, khoá voucher, giới hạn ảnh (kể cả khi nhập Excel) đọc từ Cài đặt hệ thống thay vì application.yml.

## Phiên bản máy quầy

Thiết kế: [phat-trien.md, Phát hành bản máy quầy](phat-trien.md#phát-hành-bản-máy-quầy). Nền tảng (`{platform}`): `win`, `mac`, `mac-aarch64`, `linux`, `linux-aarch64`; sai: 404 `NOT_FOUND`.

Mọi yêu cầu của ứng dụng máy quầy gửi kèm `X-Omega-Client-App` (`fx` hoặc `swing`), `X-Omega-Client-Version` (`2.1.0`, `dev`), `X-Omega-Client-Platform`. `POST /api/auth/login` của bản JavaFX thấp hơn phiên bản tối thiểu của nền tảng (hoặc bản `dev` khi server không bật `allow-dev-clients`, hoặc không gửi header khi đã có phiên bản tối thiểu ở bất kì nền tảng nào) trả **426** `CLIENT_UPDATE_REQUIRED` kèm `errors.requiredVersion` và (nếu có) `errors.latestVersion`; bản Swing không bị kiểm tra. Phiên đăng nhập (`/api/login-sessions`) thêm `clientApp`, `clientVersion`, `clientPlatform`.

Công khai (không cần token, GET và HEAD), chỉ bản **đã phát hành**:

| Method | Đường dẫn | Mô tả |
|---|---|---|
| GET | `/api/client-updates/{platform}` | `platform`, `latestVersion`, `publishedAt`, `notes`, `minimumVersion` (`null` nếu chưa có) |
| GET | `/api/client-updates/{platform}/latest` | Phiên bản mới nhất dạng chữ một dòng; chưa có bản nào: 204 |
| GET | `/api/client-updates/{platform}/{version}/release.manifest` | Bản kê đã ký, nguyên văn từng byte |
| GET | `/api/client-updates/{platform}/{version}/release.sig` | Chữ ký Ed25519 (Base64) |
| GET | `/api/client-updates/{platform}/{version}/files/{đường dẫn}` | Một file có trong bản kê (hỗ trợ `Range`, `ETag` = SHA-256, cache vĩnh viễn); đường dẫn ngoài bản kê, bản nháp, bản thu hồi: 404 |

Quản trị (quyền `CLIENT_RELEASE_MANAGE`):

| Method | Đường dẫn | Mô tả |
|---|---|---|
| GET | `/api/admin/client-releases?platform=` | Các bản phát hành, mới nhất trước: `releaseId`, `version`, `platform`, `status` (`DRAFT`, `PUBLISHED`, `WITHDRAWN`), `notes`, `builtAt`, `fileCount`, `totalBytes`, `signature` (`VERIFIED` hoặc `NOT_CHECKED`), `rollback`, người và lúc tải lên/phát hành/thu hồi, `withdrawReason` |
| GET | `/api/admin/client-releases/{id}` | Một bản kèm `mainJar`, `rollbackFrom`, `files` (`path`, `size`, `sha256`), `publicKeyFingerprint`; không có: 404 `CLIENT_RELEASE_NOT_FOUND` |
| POST | `/api/admin/client-releases` | Multipart, phần `file`: gói `.zip` do `release-bundle` tạo (tối đa `omega.client-updates.max-bundle-size`, mặc định 300 MB; quá: 413 `FILE_TOO_LARGE`). Sai bản kê, SHA-256, đường dẫn, chữ ký (khi server có khoá công khai), không phải zip: 422 `CLIENT_RELEASE_INVALID` với lí do trong `detail`; trùng nền tảng + phiên bản (kể cả bản đã xoá nháp hay thu hồi): 409 `CLIENT_RELEASE_EXISTS`. Trả 201 bản nháp |
| POST | `/api/admin/client-releases/{id}/publish` | Phát hành bản nháp: kiểm tra lại chữ ký và mọi file trên đĩa (server chưa có khoá công khai, file trên đĩa bị đổi: 422 `CLIENT_RELEASE_INVALID`); không phải bản nháp, hoặc phiên bản không mới hơn bản mới nhất đã phát hành (trừ gói ký `rollback-from` bản đó): 409 `CLIENT_RELEASE_NOT_EDITABLE` |
| POST | `/api/admin/client-releases/{id}/withdraw` | `{"reason"}` (bắt buộc). Chỉ bản đã phát hành; bản còn lại mới nhất thấp hơn phiên bản tối thiểu (hạ phiên bản tối thiểu trước): 409 `CLIENT_RELEASE_NOT_EDITABLE` |
| DELETE | `/api/admin/client-releases/{id}` | Xoá bản nháp chưa từng phát hành (cả file); khác: 409 `CLIENT_RELEASE_NOT_EDITABLE`. Trả 204 |
| GET | `/api/admin/client-releases/policy` | `publicKeyFingerprint` (`null`: chưa cấu hình), `allowDevClients`, `maxBundleBytes`, `platforms` (`platform`, `platformName`, `minimumVersion`, `latestVersion`, người và lúc đổi) |
| PUT | `/api/admin/client-releases/minimum/{platform}` | `{"minimumVersion": "2.1.0"}` hoặc `null`/trống để bỏ. Sai dạng hoặc cao hơn bản mới nhất đã phát hành: 400 `VALIDATION_FAILED` kèm `errors.minimumVersion` |
| GET | `/api/admin/client-releases/usage` | Phiên đăng nhập đang mở theo `app`, `platform`, `version`: `openSessions`, `lastLoginAt` |
| GET | `/api/admin/client-releases/history?page=&size=` | Nhật ký (`UPLOADED`, `PUBLISHED`, `WITHDRAWN`, `DELETED`, `MINIMUM_CHANGED`), mới nhất trước |

## Bản web: mô tả OpenAPI, máy quầy, PDF và Excel (W0)

### Mô tả OpenAPI

| Method | Đường dẫn | Mô tả |
|---|---|---|
| GET | `/v3/api-docs` | Mô tả OpenAPI 3.1 của toàn bộ API (để sinh client TypeScript cho `omega-book-web`). **Tắt** mặc định, bật bằng `OMEGA_API_DOCS=true`; khi bật thì không cần đăng nhập (chỉ là mô tả, không có dữ liệu). Quyền của từng thao tác không ghi trong mô tả; schema `Permission` có thêm `x-omega-permissions` (phạm vi, nhóm, tên hiển thị của từng quyền) |
| GET | `/swagger-ui/index.html` | Giao diện thử API. Tắt mặc định, bật bằng `OMEGA_SWAGGER_UI=true` (cần cả `OMEGA_API_DOCS=true`); chỉ nên bật ở máy phát triển |

Bản web gửi `X-Omega-Client-App: web` và `X-Omega-Client-Version`; phiên đăng nhập ghi hai giá trị này. Phiên bản tối thiểu không áp cho bản web (trang luôn là bản nginx đang phục vụ); nếu server trả 426 thì web hiện "Cần tải lại trang".

### Máy quầy web

Một trình duyệt được cửa hàng trưởng gắn với một quầy thu ngân. Mã máy nằm trong cookie `OMEGA_DEVICE` (HttpOnly, SameSite=Strict, `Path=/api`, Secure theo `OMEGA_COOKIE_SECURE` (tên cũ `OMEGA_DEVICE_COOKIE_SECURE`), hạn `omega.devices.cookie-max-age`, mặc định 10 năm); server chỉ lưu SHA-256. Quyền: [phan-quyen.md](phan-quyen.md) mục 17.

| Method | Đường dẫn | Mô tả | Quyền |
|---|---|---|---|
| GET | `/api/devices?storeId=&includeRevoked=` | Máy quầy web của các cửa hàng có quyền (hoặc một cửa hàng), mới nhất trước: `deviceId`, `name`, quầy, cửa hàng, `status` (`ACTIVE`, `REVOKED`, `REPLACED`), người và lúc đăng kí/thu hồi, `lastSeenAt`, `lastEmployeeId`, `userAgent` | `DEVICE_MANAGE` |
| POST | `/api/devices` | Đăng kí máy đang gọi làm quầy: `{"registerId", "name"}`. Trả 201 kèm `Set-Cookie: OMEGA_DEVICE=…`; mã máy không có trong thân. Quầy không có: 404 `REGISTER_NOT_FOUND`; quầy ngừng dùng: 422 `REGISTER_INACTIVE`. Máy đã có mã cũ thì mã cũ thành `REPLACED` | `DEVICE_MANAGE` tại cửa hàng của quầy |
| POST | `/api/devices/{deviceId}/revoke` | Thu hồi (gọi lại vẫn 200). Không có hoặc cửa hàng khác: 404 `DEVICE_NOT_FOUND` | `DEVICE_MANAGE` tại cửa hàng của máy |
| GET | `/api/devices/current` | Máy đang gọi: `status` (`NOT_REGISTERED`, `ACTIVE`, `REVOKED`, `REGISTER_INACTIVE`), `device`, `openSessionId` (ca đang mở ở quầy) | Ai đăng nhập cũng được |

Thay đổi ở API đã có (chỉ khi gọi từ bản web, `X-Omega-Client-App: web`):
- `POST /api/cash-sessions`: quầy lấy theo cookie máy; `registerId` không bắt buộc, gửi thì phải đúng quầy của máy. Chưa đăng kí: 422 `DEVICE_NOT_REGISTERED`; bị thu hồi: 422 `DEVICE_REVOKED`; quầy khác: 409 `DEVICE_REGISTER_MISMATCH` (kèm `registerId` của máy). Bản JavaFX, Swing vẫn phải gửi `registerId` (thiếu: 400 `VALIDATION_FAILED`).
- `POST /api/cash-sessions/{id}/close`: thu ngân kết ca của mình phải ở máy của đúng quầy; kết hộ không xét máy. Ca ghi máy mở và máy kết (`openDeviceId`, `closeDeviceId`).
- `POST /api/auth/login`: phiên đăng nhập ghi máy quầy web (nếu có); `lastSeenAt` của máy cập nhật khi đăng nhập và khi gọi `/api/devices/current`.
- `GET /api/registers`: người có `DEVICE_MANAGE` tại cửa hàng cũng xem được (để chọn quầy).

### PDF và Excel ở server

PDF trả `Content-Disposition: inline` (mở hoặc in ngay trong trình duyệt), Excel trả `attachment`; tên file kèm dạng UTF-8 (`filename*`); `Cache-Control: no-store`. Quyền giống quyền xem dữ liệu tương ứng; mẫu in giống bản JavaFX (module `omega-book-documents`), tiêu đề lấy từ Thông tin doanh nghiệp.

| Method | Đường dẫn | Mô tả | Quyền |
|---|---|---|---|
| GET | `/api/bills/{orderId}/pdf` | Hoá đơn (`HD….pdf`) | `BILL_VIEW` |
| GET | `/api/returns/{returnOrderId}/pdf` | Phiếu đổi trả | `RETURN_VIEW` |
| GET | `/api/cash-sessions/{sessionId}/pdf` | Phiếu kết ca (ca đang mở: phiếu tạm). Thu ngân trong ca nhận bản đếm mù như `GET /api/cash-sessions/{id}` | Như xem chi tiết ca |
| GET | `/api/day-closes/{dayCloseId}/pdf` | Phiếu kết toán ngày | `CASH_VIEW` |
| GET | `/api/petty-cash/{pettyCashId}/pdf` | Phiếu thu / phiếu chi (`PC….pdf`, `PT….pdf`): số tiền viết bằng chữ, chữ kí người lập, người nhận / nộp tiền, quản lí | `PETTY_CASH_VIEW` tại cửa hàng, hoặc người lập |
| GET | `/api/products/{productId}/barcode-labels` | Một trang tem mã vạch của sản phẩm (`Tem_<mã>.pdf`, như bản JavaFX) | Ai đăng nhập cũng được |
| POST | `/api/voucher-batches/{batchId}/codes/sheet` | Phiếu voucher: `{"codeIds": [...]}` (trống: mọi mã `NEW`, `ISSUED`). Không còn mã in được: 400 `VALIDATION_FAILED` | `VOUCHER_EXPORT` tại mọi cửa hàng của đợt (ghi nhật kí đợt) |
| GET | `/api/voucher-batches/{batchId}/codes/export/xlsx` | Toàn bộ mã của đợt dạng Excel (như bản JavaFX) | `VOUCHER_EXPORT` tại mọi cửa hàng của đợt |
| POST | `/api/exports/table` | Excel từ một bảng màn hình web đang hiện, cùng mẫu với máy quầy: `{"title", "fileName", "columns": [{"name", "format"}], "rows": [[…], …]}`; mỗi dòng là mảng đúng số giá trị bằng số cột (chuỗi, số, `true`/`false`, `null`); `format` (bỏ trống là `TEXT`): `TEXT`, `INTEGER`, `MONEY`, `PERCENT` (số đã nhân 100), `DECIMAL`, `DATE` (`yyyy-MM-dd`), `DATE_TIME`. `fileName` bỏ trống thì đặt theo tiêu đề. Tối đa 100 cột, 200 000 ô | Ai đăng nhập cũng được (chỉ định dạng dữ liệu máy gửi lên) |
| POST | `/api/exports/report` | Excel báo cáo nhiều phần (như xuất thống kê của JavaFX): `{"title", "subtitle", "sections": [{"title", "columns", "rows"}]}`; ô có thể là `{"value", "format"}` | Ai đăng nhập cũng được |

Lỗi trả về theo chuẩn Problem Details (RFC 9457), kèm `code` (xem `ApiErrorCode`) và thông báo tiếng Việt trong `detail`.

## Bản web: thu tiền theo máy quầy (W1)

Áp cho yêu cầu của bản web: có `X-Omega-Client-App: web`, **hoặc** token thuộc phiên đăng nhập bản web (bỏ header cũng không thoát kiểm tra). JavaFX, Swing không đổi (vẫn gửi `registerId`).

| Thao tác | Bản web |
|---|---|
| `POST /api/sales/checkout` | Hoá đơn vào ca đang mở của **quầy của máy**; `registerId` bỏ trống hoặc phải đúng quầy đó |
| `POST /api/payment-attempts` | Mã QR thuộc ca đang mở của quầy của máy (như trên) |
| `GET /api/payment-attempts/{id}`, `POST …/cancel`, `POST …/manual-confirm` | Chỉ ở máy của quầy tạo mã; người có `PAYMENT_RECONCILE` xem, huỷ, xác nhận được ở mọi máy |
| `POST /api/cash-sessions/{id}/drops` | Nộp tiền giữa ca chỉ ở máy của quầy có ca đó |
| `POST /api/returns/{id}/approve` | Duyệt (chi tiền hoàn) ở máy quầy; ca chi tiền là ca đang mở của quầy của máy |

Lỗi: máy chưa đăng kí 422 `DEVICE_NOT_REGISTERED`; bị thu hồi 422 `DEVICE_REVOKED`; quầy ngưng 422 `REGISTER_INACTIVE`; quầy khác hoặc cửa hàng khác 409 `DEVICE_REGISTER_MISMATCH` (kèm `registerId` của máy); quầy chưa mở ca 409 `CASH_SESSION_REQUIRED`. Mô tả OpenAPI của hai thao tác thanh toán có thêm `summary`/`description` (không đổi DTO).

## Bản web: đăng nhập bằng cookie HttpOnly (W9a)

JavaFX, Swing (và mọi công cụ gửi `Authorization`) **không đổi**: token trong `accessToken` của `POST /api/auth/login`, gửi lại bằng `Authorization: Bearer`, không cần token CSRF, không nhận cookie nào.

Bản web (yêu cầu có header `X-Omega-Client-App: web`):

| Cookie | Thuộc tính | Dùng để |
|---|---|---|
| `OMEGA_SESSION` | HttpOnly, SameSite=Strict, `Path=/api`, `Max-Age` = hạn token (12 giờ), Secure theo `OMEGA_COOKIE_SECURE` | JWT của phiên. JavaScript không đọc được |
| `OMEGA_SIGNED_IN` | **Không** HttpOnly, SameSite=Strict, `Path=/`, cùng hạn, giá trị `1` | Chỉ để trang biết nên hỏi lại phiên (`GET /api/auth/me`) khi mở lại; không mang bí mật |
| `XSRF-TOKEN` | **Không** HttpOnly, SameSite=Strict, `Path=/`, theo phiên trình duyệt | Token chống CSRF (token đôi); trang gửi lại trong header `X-XSRF-TOKEN` |

- `POST /api/auth/login` (web): đặt `OMEGA_SESSION`, `OMEGA_SIGNED_IN`; thân trả về như cũ nhưng `accessToken` là `null`. Luồng "đang đăng nhập ở máy khác" (409 `ALREADY_LOGGED_IN`, gửi lại `force: true`) không đổi.
- Nguồn token: có header `Authorization` thì **chỉ** dùng header (cookie bị bỏ qua; header sai là 401, cookie không bị xoá). Không có `Authorization` và có `X-Omega-Client-App: web` thì dùng cookie `OMEGA_SESSION`. Cookie gửi kèm yêu cầu không có header bản web (form của trang khác...) bị bỏ qua, **trừ** `GET /api/products/{id}/image` và `GET /api/products/{id}/images/{imageId}`: bản web đặt hai địa chỉ này thẳng vào `<img src>` (thẻ ảnh không gửi được header riêng; cookie là `SameSite=Strict` nên trang khác nhúng địa chỉ này không kèm được cookie), để khi ảnh nằm trên S3 trình duyệt theo được lời chuyển hướng `302` mà không cần CORS. Cookie phiên cũ gửi tới `login`, `change-password`, `csrf` cũng bị bỏ qua (không làm hỏng việc đăng nhập lại). Yêu cầu ảnh kiểu này cũng không đổi cookie `XSRF-TOKEN` (yêu cầu thường của bản web thì token được đổi sau mỗi lần): các thẻ ảnh tải song song với yêu cầu của trang, trang không đọc được `Set-Cookie` của chúng.
- **CSRF**: POST/PUT/PATCH/DELETE không có `Authorization` mà có header bản web **hoặc** cookie `OMEGA_SESSION` phải gửi `X-XSRF-TOKEN` bằng đúng giá trị cookie `XSRF-TOKEN` — kể cả đăng nhập, đăng xuất, đổi mật khẩu, đăng kí máy quầy. Thiếu / sai: **403 `CSRF_TOKEN_INVALID`**, câu trả lời đặt sẵn cookie `XSRF-TOKEN` (nếu chưa có) để gửi lại. Mọi yêu cầu của bản web nhận cookie này nếu chưa có; trang mới mở chưa gọi gì thì gọi `GET /api/auth/csrf`. Không cần token: yêu cầu có `Authorization: Bearer`, cổng thanh toán gọi về (`/api/payment-webhooks/**`, kiểm chữ kí HMAC), GET/HEAD/OPTIONS.
- `POST /api/auth/logout` (web): đóng phiên và xoá hai cookie (`Max-Age=0`). Phiên đã đóng (đăng xuất, đăng xuất từ xa `POST /api/sessions/{id}/end`, đăng nhập ở máy khác, hết hạn, đặt lại mật khẩu, thôi việc): yêu cầu bằng cookie trả 401 `UNAUTHENTICATED` và xoá hai cookie.
- Mô tả OpenAPI có thêm cách xác thực `webSession` (cookie `OMEGA_SESSION`) bên cạnh `bearer`.
