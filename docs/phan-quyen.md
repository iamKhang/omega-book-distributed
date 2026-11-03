# Phân quyền (giai đoạn 5)

## 1. Vì sao làm lại

Trước giai đoạn 5, mỗi nhân viên có đúng **một** vai trò cố định (Cửa hàng trưởng, Nhân viên bán hàng, Kế toán),
lưu dạng chuỗi trong cột `Employee.role`. Quyền của từng vai trò được viết cứng ở ba nơi: `SecurityConfig` (theo URL
và HTTP method), các service (`role == SALES_STAFF`) và client (danh sách menu bị cấm, `if (role == ...)` ở từng
màn hình). Hệ quả:

- Không giao được quyền lẻ: nhân viên bán hàng kiêm nhận hàng, kế toán kiêm thu ngân, thủ kho riêng.
- Phạm vi cửa hàng dính vào vai trò: không có "quản lý vùng" phụ trách vài cửa hàng.
- Đổi một quy tắc phải sửa code cả server lẫn client.
- Luật chung "mọi POST/PUT/DELETE cho người bán hàng" làm endpoint mới tự động mở nếu quên khai báo.
- Không có giao diện cấu hình quyền, không có nhật ký ai đổi quyền của ai.

## 2. Mô hình

```
Quyền         cố định trong code (enum Permission), mỗi quyền là một hành động
   ▲ n-n
Vai trò       chủ chuỗi tự tạo trên giao diện = một tập quyền
   ▲ n-n
Phân công     (nhân viên, vai trò, cửa hàng | toàn chuỗi)
Quyền lẻ      (nhân viên, quyền, cửa hàng | toàn chuỗi, Cộng | Trừ)
```

Mỗi quyền có một **phạm vi**:

| Phạm vi | Ý nghĩa | Ví dụ |
|---|---|---|
| **Toàn chuỗi** | Dữ liệu dùng chung cho cả chuỗi. Có quyền ở bất kỳ phân công nào là có. | Sửa sản phẩm, tra cứu hoá đơn, công nợ nhà cung cấp |
| **Theo cửa hàng** | Xem hoặc duyệt chứng từ của một cửa hàng. Chỉ có hiệu lực tại cửa hàng được phân công (phân công toàn chuỗi = mọi cửa hàng). | Xem tồn kho, duyệt cân bằng kiểm kê, xác nhận đơn đổi trả |
| **Tại cửa hàng gốc** | Tác nghiệp tại quầy, tại kho. Chỉ làm ở **cửa hàng gốc** trong hồ sơ nhân viên, và phải có quyền tại cửa hàng gốc. | Bán hàng, nhận hàng, đếm kiểm kê, chuyển hàng đi |

Quyền của một người:

- **Tại cửa hàng X** = (quyền của các vai trò được phân công tại X hoặc toàn chuỗi
  + quyền lẻ Cộng tại X hoặc toàn chuỗi) − quyền lẻ Trừ tại X hoặc toàn chuỗi.
- **Quyền toàn chuỗi** = (quyền của mọi vai trò được phân công, ở bất kỳ đâu + quyền lẻ Cộng toàn chuỗi)
  − quyền lẻ Trừ toàn chuỗi. Quyền lẻ của quyền toàn chuỗi chỉ đặt được ở phạm vi toàn chuỗi.
- **Trừ luôn thắng Cộng**, kể cả khi quyền đến từ vai trò.
- **Quản trị hệ thống** là vai trò đặc biệt: luôn có mọi quyền ở mọi cửa hàng (quyền "tại cửa hàng gốc" vẫn chỉ
  làm ở cửa hàng gốc), chỉ phân công được ở phạm vi toàn chuỗi, quyền lẻ không áp dụng, không sửa hay xoá được.

## 3. Danh sách quyền

| Nhóm | Mã | Tên | Phạm vi |
|---|---|---|---|
| Bán hàng | `SALE_CREATE` | Bán hàng, mở và kết ca thu ngân (từ giai đoạn 7), nộp tiền giữa ca | Tại cửa hàng gốc |
| | `PAYMENT_MANUAL_CONFIRM` | Xác nhận tay đã nhận tiền chuyển khoản PayOS, ví MoMo khi cổng chưa báo (V15, mục 16) | Theo cửa hàng |
| Hoá đơn, đổi trả | `BILL_VIEW` | Tra cứu hoá đơn | Toàn chuỗi |
| | `RETURN_VIEW` | Xem đơn đổi trả | Toàn chuỗi |
| | `RETURN_CREATE` | Lập đơn đổi trả | Tại cửa hàng gốc |
| | `RETURN_APPROVE` | Xác nhận, từ chối đơn đổi trả | Theo cửa hàng (cửa hàng lập đơn) |
| | `REFUND_PROCESS` | Hoàn tiền chuyển khoản cho khách | Toàn chuỗi |
| Danh mục | `PRODUCT_EDIT` | Thêm, sửa sản phẩm | Toàn chuỗi |
| | `PRODUCT_IMPORT` | Nhập sản phẩm từ Excel (giai đoạn 9) | Toàn chuỗi |
| | `CUSTOMER_EDIT` | Thêm, sửa khách hàng | Toàn chuỗi |
| | `SUPPLIER_EDIT` | Thêm, sửa nhà cung cấp | Toàn chuỗi |
| | `BRAND_EDIT` | Thêm, sửa thương hiệu | Toàn chuỗi |
| Nhập hàng | `PURCHASE_ORDER_VIEW` | Xem đơn đặt hàng | Theo cửa hàng |
| | `PURCHASE_ORDER_MANAGE` | Lập, sửa, đặt, đóng, huỷ đơn đặt hàng | Tại cửa hàng gốc |
| | `GOODS_RECEIPT_VIEW` | Xem phiếu nhập kho | Theo cửa hàng |
| | `GOODS_RECEIPT_CREATE` | Nhận hàng (lập phiếu nhập kho) | Tại cửa hàng gốc |
| | `SUPPLIER_RETURN_VIEW` | Xem phiếu trả hàng nhà cung cấp | Theo cửa hàng |
| | `SUPPLIER_RETURN_CREATE` | Trả hàng nhà cung cấp | Tại cửa hàng gốc |
| | `PAYABLE_VIEW` | Xem công nợ nhà cung cấp | Toàn chuỗi |
| | `PAYABLE_PAY` | Ghi nhận trả nợ nhà cung cấp | Toàn chuỗi |
| Kho | `STOCK_VIEW` | Xem tồn kho, thẻ kho, báo cáo nhập - xuất - tồn | Theo cửa hàng |
| | `STOCK_LEVEL_EDIT` | Đặt tồn tối thiểu | Tại cửa hàng gốc |
| | `TRANSFER_VIEW` | Xem phiếu chuyển kho (gửi đi hoặc gửi đến) | Theo cửa hàng |
| | `TRANSFER_CREATE` | Chuyển hàng đi | Tại cửa hàng gốc |
| | `TRANSFER_RECEIVE` | Nhận hàng chuyển đến | Tại cửa hàng gốc |
| | `TRANSFER_CANCEL` | Huỷ phiếu chuyển đang đi đường | Theo cửa hàng (cửa hàng gửi) |
| | `STOCKTAKE_VIEW` | Xem phiếu kiểm kê | Theo cửa hàng |
| | `STOCKTAKE_OPEN` | Mở phiếu kiểm kê | Tại cửa hàng gốc |
| | `STOCKTAKE_COUNT` | Nhập số đếm kiểm kê | Tại cửa hàng gốc |
| | `STOCKTAKE_BALANCE` | Cân bằng kho, huỷ phiếu kiểm kê | Theo cửa hàng |
| | `WRITE_OFF_VIEW` | Xem phiếu xuất huỷ | Theo cửa hàng |
| | `WRITE_OFF_CREATE` | Xuất huỷ hàng | Tại cửa hàng gốc |
| Nhân sự, phân quyền | `EMPLOYEE_VIEW` | Xem nhân viên | Theo cửa hàng (cửa hàng gốc của nhân viên) |
| | `EMPLOYEE_MANAGE` | Thêm, sửa, cho thôi việc, đặt lại mật khẩu nhân viên | Theo cửa hàng |
| | `ACCESS_ASSIGN` | Phân công vai trò, quyền lẻ | Theo cửa hàng |
| | `ROLE_MANAGE` | Tạo, sửa, xoá vai trò; xem nhật ký phân quyền | Toàn chuỗi |
| | `SHIFT_VIEW` | Xem phiên đăng nhập (giai đoạn 7; trước là nhóm màn hình cũ, toàn chuỗi) | Theo cửa hàng (cửa hàng gốc lúc đăng nhập) |
| Khuyến mãi | `PROMOTION_MANAGE` | Tạo, sửa, kích hoạt, dừng chương trình khuyến mãi (giai đoạn 6) | Theo cửa hàng (các cửa hàng áp dụng; chương trình toàn chuỗi cần quyền ở mọi cửa hàng) |
| | `VOUCHER_MANAGE` | Tạo, sửa, kích hoạt, dừng, xoá nháp đợt voucher; sinh, nhập, phát hành, huỷ mã; tra mã; mở khoá ô voucher (giai đoạn 10) | Theo cửa hàng (như `PROMOTION_MANAGE`; mở khoá: cửa hàng gốc của nhân viên) |
| | `VOUCHER_EXPORT` | Xem toàn bộ mã voucher (không che), xuất file, in phiếu (giai đoạn 10) | Theo cửa hàng (mọi cửa hàng của đợt) |
| Quỹ tiền mặt | `CASH_VIEW` | Xem ca thu ngân (tiền phải có, chênh lệch), nộp tiền giữa ca, kết toán ngày, phiếu hệ thống cũ (giai đoạn 7) | Theo cửa hàng |
| | `CASH_MANAGE` | Xác nhận nộp tiền giữa ca và chênh lệch vượt ngưỡng, kết ca hộ, kết toán ngày, quầy và cài đặt quỹ (giai đoạn 7) | Theo cửa hàng |
| | `PAYMENT_RECONCILE` | Đối soát thanh toán PayOS, MoMo: xem mọi giao dịch qua cổng và nhật kí, hỏi lại cổng, hoàn qua MoMo tiền không thành hoá đơn, đánh dấu đã xử lí (V15, mục 16) | Theo cửa hàng |
| | `PETTY_CASH_VIEW` | Xem phiếu thu, phiếu chi quỹ tiền mặt: danh sách, tổng, chi tiết, in phiếu (V17, mục 18) | Theo cửa hàng |
| | `PETTY_CASH_CREATE` | Lập phiếu thu, phiếu chi tại quầy, trong ca đang mở (V17, mục 18) | Cửa hàng gốc |
| | `PETTY_CASH_APPROVE` | Duyệt phiếu chi vượt hạn mức (tự duyệt khi lập, hoặc nhập mật khẩu cho thu ngân), huỷ phiếu thu chi (V17, mục 18) | Theo cửa hàng |
| Thống kê | `REPORT_VIEW` | Xem các màn hình thống kê (năm màn hình giai đoạn 8, thống kê voucher giai đoạn 10), không có giá vốn, lợi nhuận | Theo cửa hàng |
| | `REPORT_PROFIT_VIEW` | Thấy giá vốn, lợi nhuận gộp, giá trị tồn trong thống kê (giai đoạn 8) | Theo cửa hàng (cần cả `REPORT_VIEW` ở đó) |
| Quản trị hệ thống | `STORE_MANAGE` | Thêm, sửa, ngừng hoạt động cửa hàng (mục 14) | Toàn chuỗi |
| | `SYSTEM_SETTINGS` | Cài đặt hệ thống, thông tin doanh nghiệp (mục 14) | Toàn chuỗi |
| | `DEVICE_MANAGE` | Đăng kí máy làm quầy thu ngân web, xem danh sách, thu hồi máy quầy web (V16, mục 17) | Theo cửa hàng |

Xem danh mục (sản phẩm, khách hàng, nhà cung cấp, thương hiệu, danh sách cửa hàng, tồn của một sản phẩm ở các cửa
hàng) không cần quyền riêng: đó là dữ liệu tra cứu mà màn hình nào cũng dùng. Từ giai đoạn 6, xem danh sách và chi
tiết chương trình khuyến mãi cũng vậy (thu ngân cần biết chương trình nào đang chạy).

Từ giai đoạn 8 không còn màn hình nào gọi RMI server cũ, nên nhóm "Màn hình cũ (chỉ chặn ở menu)" cũng bỏ: mọi quyền
đều được server kiểm tra.

## 4. Vai trò mẫu

| Quyền | Quản trị | Cửa hàng trưởng | Nhân viên bán hàng | Kế toán | Thủ kho | Xem toàn chuỗi |
|---|:-:|:-:|:-:|:-:|:-:|:-:|
| Bán hàng, mở ca, nộp tiền giữa ca, kết ca quầy mình | ✓ | ✓ | ✓ | | | |
| Tra cứu hoá đơn, xem đơn đổi trả | ✓ | ✓ | ✓ | ✓ | | |
| Lập, xác nhận đơn đổi trả | ✓ | ✓ | ✓ | | | |
| Hoàn tiền chuyển khoản | ✓ | | | ✓ | | |
| Sửa sản phẩm, khách hàng, thương hiệu | ✓ | ✓ | ✓ | | | |
| Sửa nhà cung cấp | ✓ | ✓ | | | | |
| Nhập sản phẩm từ Excel | ✓ | ✓ | | | | |
| Xem đơn đặt hàng, phiếu nhập kho | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| Quản lý đơn đặt hàng | ✓ | ✓ | | | | |
| Nhận hàng (phiếu nhập kho) | ✓ | ✓ | ✓ | | ✓ | |
| Xem, lập phiếu trả nhà cung cấp | ✓ | ✓ | | xem | ✓ | xem |
| Xem công nợ | ✓ | ✓ | | ✓ | | |
| Trả nợ nhà cung cấp | ✓ | | | ✓ | | |
| Xem tồn kho, thẻ kho | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| Đặt tồn tối thiểu | ✓ | ✓ | | | | |
| Xem chuyển kho, nhận hàng chuyển đến | ✓ | ✓ | ✓ | | ✓ | xem |
| Chuyển hàng đi | ✓ | ✓ | | | ✓ | |
| Huỷ phiếu chuyển | ✓ | ✓ | | | | |
| Xem kiểm kê, đếm kiểm kê | ✓ | ✓ | ✓ | | ✓ | xem |
| Mở, cân bằng, huỷ kiểm kê | ✓ | ✓ | | | | |
| Xem, lập xuất huỷ | ✓ | ✓ | | xem | ✓ | xem |
| Xem, quản lý nhân viên, phân công | ✓ | ✓ | | | | xem nhân viên |
| Quản lý vai trò, nhật ký | ✓ | | | | | |
| Đăng kí, thu hồi máy quầy web | ✓ | ✓ | | | | |
| Tạo, sửa, dừng khuyến mãi | ✓ | ✓ (cửa hàng mình) | | | | |
| Đợt voucher: tạo, phát hành, huỷ mã, dừng; mở khoá ô voucher | ✓ | ✓ (cửa hàng mình) | | | | |
| Xem toàn bộ mã voucher, xuất file, in phiếu | ✓ | | | | | |
| Phiên đăng nhập (xem; đăng xuất từ xa cần quản lý nhân viên) | ✓ | ✓ | | | | |
| Xem ca thu ngân, kết toán ngày, phiếu cũ | ✓ | ✓ | | ✓ | | ✓ |
| Xác nhận nộp tiền, chênh lệch; kết ca hộ; kết toán ngày; quầy | ✓ | ✓ | | | | |
| Đối soát thanh toán PayOS, MoMo | ✓ | ✓ | | ✓ | | |
| Xem phiếu thu, phiếu chi | ✓ | ✓ | ✓ | ✓ | | |
| Lập phiếu thu, phiếu chi tại quầy | ✓ | ✓ | ✓ | | | |
| Duyệt phiếu chi vượt hạn mức, huỷ phiếu thu chi | ✓ | ✓ | | | | |
| Xác nhận tay đã nhận tiền chuyển khoản, ví | ✓ | ✓ | | | | |
| Thống kê (doanh thu, hàng hoá, khuyến mãi, voucher, khách hàng, nhân viên) | ✓ | ✓ | | ✓ | | ✓ |
| Giá vốn, lợi nhuận trong thống kê | ✓ | ✓ | | ✓ | | |
| Cửa hàng; cài đặt hệ thống, thông tin doanh nghiệp | ✓ | | | | | |

Các vai trò mẫu (trừ Quản trị) sửa và xoá được như vai trò tự tạo.

## 5. Chốt chặn

- **Không tự sửa quyền của mình**, không tự cho mình thôi việc, không tự đổi cửa hàng gốc của mình.
- **Chỉ giao được quyền mình đang có** ở đúng phạm vi đó: phân công vai trò R tại cửa hàng X cần có mọi quyền của R
  tại X; phân công toàn chuỗi cần có ở mọi cửa hàng. Thêm quyền vào vai trò cũng vậy (phải có quyền đó ở mọi nơi).
- **Chỉ quản lý được người không có quyền vượt mình**: sửa hồ sơ, đặt lại mật khẩu, cho thôi việc, sửa phân công
  của người B cần có mọi quyền B đang có, tại mọi cửa hàng. Nhờ vậy cửa hàng trưởng không đặt lại được mật khẩu của
  kế toán để đăng nhập thay.
- Phân công và quyền lẻ tại cửa hàng X cần `ACCESS_ASSIGN` tại X; ở phạm vi toàn chuỗi cần `ACCESS_ASSIGN` ở mọi
  cửa hàng.
- Vai trò **Quản trị** chỉ người có Quản trị mới gán hoặc gỡ được, và luôn phải còn ít nhất một người Quản trị đang
  làm việc.
- Cho thôi việc thì đóng mọi ca đang mở của người đó: token của họ mất hiệu lực ngay ở request kế tiếp.
- Đổi vai trò, phân công, quyền lẻ có hiệu lực ngay ở request kế tiếp (quyền không nằm trong JWT mà đọc từ CSDL,
  có bộ nhớ đệm ngắn được xoá mỗi khi có thay đổi).
- Mọi thay đổi vai trò, phân công, quyền lẻ, hồ sơ nhân viên, mật khẩu đều được ghi **nhật ký phân quyền**.

## 6. Thực thi

- Server: mỗi endpoint khai báo quyền cần có bằng `@RequiresPermission`, hoặc `@AnyEmployee` (mọi nhân viên đã
  đăng nhập), hoặc `@PublicEndpoint`. Endpoint không khai báo gì bị từ chối, và một test quét toàn bộ controller để
  bắt lỗi quên khai báo. Với chứng từ, service kiểm thêm quyền tại cửa hàng của chứng từ.
- Mỗi nhân viên luôn xem được hồ sơ và quyền thực tế của chính mình (`GET /api/employees/{mã của mình}` và
  `.../access`), không cần quyền xem nhân viên.
- Client: đăng nhập và `/api/auth/me` trả về quyền của người dùng (`AccessDto`). Menu và nút bấm dựa vào quyền đó;
  server mới là nơi chặn thật. Mỗi phút client hỏi lại `/api/auth/me`: quyền đổi thì menu tự cập nhật, phiên bị đóng
  (thôi việc, đặt lại mật khẩu) thì về màn hình đăng nhập.

### Giao diện

- **Nhân viên › Quản lí nhân viên** (cần "Xem nhân viên" hoặc "Phân công"): tra cứu theo mã, tên, SĐT, cửa hàng,
  trạng thái; xem hồ sơ và vai trò; thêm, sửa hồ sơ, cho thôi việc, đặt lại mật khẩu (cần "Quản lý nhân viên" tại
  cửa hàng của nhân viên); xuất Excel. Thêm nhân viên hoặc đặt lại mật khẩu thì server sinh **mật khẩu tạm** 10 kí tự,
  chỉ hiện một lần cho người thao tác.
- Nút **Phân quyền** mở hộp thoại ba thẻ: vai trò được phân công (vai trò + phạm vi), quyền lẻ (cộng/trừ + phạm vi)
  và quyền thực tế (bảng quyền × cửa hàng do server tính). Thay đổi chỉ gửi khi bấm "Lưu"; lỗi chốt chặn (mục 5)
  hiện ngay trên hộp thoại.
- **Nhân viên › Vai trò và quyền** (cần "Quản lý vai trò" hoặc "Phân công"): bảng vai trò và ma trận quyền × vai trò.
  Người có "Quản lý vai trò" tích/bỏ tích rồi lưu, thêm vai trò (có thể sao chép quyền từ vai trò khác), đổi tên,
  xoá vai trò không còn phân công, và xem **nhật ký phân quyền** (lọc theo nhân viên, hành động, ngày). Người chỉ có
  "Phân công" được xem ma trận để biết vai trò gồm quyền gì.

Mục menu và quyền cần có (một trong các quyền):

| Menu | Quyền |
|---|---|
| Bán hàng | `SALE_CREATE` |
| Đơn hàng › Quản lí đơn bán | `BILL_VIEW` |
| Nhập hàng › Đơn đặt hàng / Phiếu nhập kho / Trả hàng NCC / Công nợ NCC | `PURCHASE_ORDER_VIEW` / `GOODS_RECEIPT_VIEW` / `SUPPLIER_RETURN_VIEW` / `PAYABLE_VIEW` |
| Kho › Tồn kho, Thẻ kho / Chuyển kho / Kiểm kê / Xuất huỷ | `STOCK_VIEW` / `TRANSFER_VIEW` / `STOCKTAKE_VIEW` / `WRITE_OFF_VIEW` |
| Đổi trả › Tạo đơn / Quản lí đơn / Hoàn tiền | `RETURN_CREATE` / `RETURN_VIEW` / `REFUND_PROCESS` |
| Khuyến mãi › Chương trình khuyến mãi | mọi nhân viên (nút thêm, sửa, kích hoạt, dừng theo `PROMOTION_MANAGE` tại cửa hàng áp dụng) |
| Khuyến mãi › Voucher | `VOUCHER_MANAGE`, `VOUCHER_EXPORT` (nút theo quyền tại mọi cửa hàng của đợt) |
| Nhân viên › Quản lí nhân viên / Vai trò và quyền / Phiên đăng nhập | `EMPLOYEE_VIEW`, `ACCESS_ASSIGN` / `ROLE_MANAGE`, `ACCESS_ASSIGN` / `SHIFT_VIEW` |
| Thống kê › Doanh thu / Hàng hoá / Khuyến mãi / Voucher / Khách hàng / Nhân viên | `REPORT_VIEW` (cột giá vốn, lợi nhuận theo `REPORT_PROFIT_VIEW`; bảng ca thu ngân theo `CASH_VIEW`) |
| Quỹ tiền mặt › Ca thu ngân / Kết toán ngày / Phiếu hệ thống cũ / Quầy thu ngân | `CASH_VIEW` / `CASH_VIEW` / `CASH_VIEW` / `CASH_VIEW`, `CASH_MANAGE` |
| Quản trị hệ thống › Cửa hàng / Cài đặt hệ thống / Thông tin doanh nghiệp (chỉ client JavaFX) | `STORE_MANAGE` / `SYSTEM_SETTINGS` / `SYSTEM_SETTINGS` |
| Quản trị hệ thống › Máy quầy web (chỉ bản web) | `DEVICE_MANAGE` |
| Sản phẩm, Khách hàng, Nhà cung cấp, Thương hiệu | mọi nhân viên (nút thêm, sửa theo quyền sửa tương ứng; nút "Nhập từ Excel" ở màn hình Sản phẩm theo `PRODUCT_IMPORT`, file mẫu tải trong cửa sổ nhập) |

Sau khi đăng nhập, client mở Bán hàng nếu được bán; không thì mở mục đầu tiên dùng được (kế toán: Quản lí đơn bán).
Ô lọc cửa hàng ở các màn hình chứng từ, tồn kho chỉ liệt kê những cửa hàng có quyền xem. Nút duyệt (cân bằng kiểm kê,
huỷ phiếu chuyển) bật theo quyền tại cửa hàng của chứng từ; nút tác nghiệp (đếm, nhận hàng) chỉ bật ở cửa hàng gốc.

## 7. Dữ liệu cũ sau V5

- Vai trò mẫu ở mục 4 được tạo sẵn.
- Mỗi nhân viên được phân công theo chức danh cũ, để quyền **giống trước khi cập nhật**:
  - Cửa hàng trưởng: "Cửa hàng trưởng" tại cửa hàng gốc + "Xem toàn chuỗi" ở phạm vi toàn chuỗi.
  - Nhân viên bán hàng (và mọi chức danh lạ, như trước): "Nhân viên bán hàng" tại cửa hàng gốc.
  - Kế toán: "Kế toán" ở phạm vi toàn chuỗi.
- Cột `Employee.role` thành **chức danh** (chỉ để hiển thị), không còn quyết định quyền.
- Hệ thống cũ không có vai trò nào cao hơn cửa hàng trưởng, nên V5 **không** tự gán Quản trị cho ai. Lần đầu chạy,
  đặt biến môi trường `OMEGA_BOOTSTRAP_ADMIN=<mã nhân viên>`: khi chưa có ai giữ Quản trị, server gán Quản trị (toàn
  chuỗi) cho nhân viên đó và ghi nhật ký. Có Quản trị rồi thì biến này không còn tác dụng.

Một số chỗ được siết lại so với trước:

- Xác nhận, từ chối đơn đổi trả: trước đây nhân viên ở cửa hàng nào cũng xác nhận được đơn của cửa hàng khác; nay cần
  quyền tại cửa hàng lập đơn.
- Xem chứng từ qua API: trước đây kế toán xem được mọi chứng từ kho, nhân viên bán hàng xem được phiếu xuất huỷ và
  phiếu trả nhà cung cấp của cửa hàng mình, dù menu đã ẩn các mục này. Nay API theo đúng quyền của vai trò (giống menu).
- Lọc danh sách theo một cửa hàng không có quyền xem: trước đây bị lờ đi (trả về cửa hàng mình), nay báo lỗi 403.
- Sản phẩm, khách hàng, nhà cung cấp, thương hiệu: màn hình mở được cho mọi nhân viên ở chế độ chỉ xem; nút thêm,
  sửa theo quyền.

## 8. Chưa làm

- Ẩn giá vốn, giá trị tồn theo quyền ở các màn hình nghiệp vụ: giá vốn hiện có mặt trong khoảng 14 DTO (sản phẩm, tồn
  kho, thẻ kho, chứng từ nhập, kiểm kê, xuất huỷ...). Giai đoạn 8 mới che ở thống kê (`REPORT_PROFIT_VIEW`); các màn
  hình kia cần thêm quyền "Xem giá vốn" và che các trường đó.
- Giới hạn theo ngưỡng (ví dụ được giảm giá tối đa bao nhiêu %, được duyệt đơn đổi trả dưới bao nhiêu tiền).
- Bắt buộc đổi mật khẩu tạm ở lần đăng nhập đầu: hiện chỉ nhắc người thao tác dặn nhân viên đổi.
- Xem trước quyền thực tế khi đang sửa phân công (chưa lưu): hiện server tính lại sau khi bấm "Lưu".

## 9. Giai đoạn 6: quyền khuyến mãi

`PROMOTION_MANAGE` chuyển từ nhóm "Màn hình cũ (RMI)", quyền toàn chuỗi, sang nhóm **Khuyến mãi**, quyền **theo cửa
hàng**. Chi tiết nghiệp vụ: [nghiep-vu-khuyen-mai.md](nghiep-vu-khuyen-mai.md) mục 4.

- Chương trình áp dụng cho một số cửa hàng: cần quyền tại **từng** cửa hàng đó, cả khi tạo và khi sửa (cửa hàng cũ và
  cửa hàng mới).
- Chương trình toàn chuỗi: cần quyền ở **mọi** cửa hàng (Quản trị, hoặc vai trò tự tạo được phân công toàn chuỗi). Thiếu
  ở cửa hàng nào thì 403 `ACCESS_DENIED`, kèm danh sách cửa hàng còn thiếu (`storeIds`).
- Cửa hàng trưởng (vai trò mẫu, phân công tại cửa hàng gốc) chỉ tạo, sửa, dừng được chương trình của cửa hàng mình. Trên
  màn hình, ô chọn cửa hàng không có quyền bị khoá; nút sửa, dừng bị khoá với chương trình của cửa hàng khác.
- Trước giai đoạn 6, ai có quyền (cửa hàng trưởng) mở màn hình RMI là tạo, gỡ được chương trình cho cả chuỗi, và RMI server
  không kiểm tra gì. Nay server kiểm tra mọi thao tác và ghi lịch sử (người làm, lúc nào, nội dung) của từng chương trình.

## 10. Giai đoạn 7: quỹ tiền mặt và phiên đăng nhập

Chi tiết nghiệp vụ: [nghiep-vu-ca-va-quy-tien-mat.md](nghiep-vu-ca-va-quy-tien-mat.md) mục 5.

- `CASH_REPORT` (màn hình cũ, toàn chuỗi) bỏ đi. V7 đổi thành `CASH_VIEW` ở mọi vai trò và quyền lẻ; vai trò mẫu Cửa
  hàng trưởng thêm `CASH_MANAGE`, Kế toán và Xem toàn chuỗi thêm `CASH_VIEW`. Vai trò mẫu Nhân viên bán hàng bỏ quyền
  này: thu ngân mở ca, nộp tiền, kết ca bằng `SALE_CREATE` và **đếm mù** (không xem được tiền phải có, chênh lệch của ca
  đang giữ; xem lại được ca mình đã tham gia sau khi kết).
- **Người xác nhận tại quầy** (đồng kiểm khi kết ca, quản lý duyệt nộp tiền giữa ca) nhập mã nhân viên và **mật khẩu
  của chính họ**: phải là người khác, đang làm việc, cùng cửa hàng với ca. Duyệt nộp tiền cần `CASH_MANAGE` tại cửa hàng
  đó; người đồng kiểm không cần quyền riêng, nhưng nếu có `CASH_MANAGE` thì chênh lệch vượt ngưỡng coi như đã được duyệt.
  Sai mật khẩu: 422 `CONFIRMATION_FAILED`; không đủ điều kiện: 422 `CONFIRMER_NOT_ALLOWED`.
- Kết ca người khác mở (**kết hộ**) cần `CASH_MANAGE`; quản lý không tự xác nhận chênh lệch của ca mình mở.
- `SHIFT_VIEW` chuyển sang nhóm Nhân sự, quyền **theo cửa hàng** (cửa hàng gốc lúc đăng nhập). Đăng xuất từ xa cần
  `EMPLOYEE_MANAGE` tại cửa hàng của người đó và có mọi quyền người đó có (như các thao tác quản lý nhân viên khác, mục
  5); không đăng xuất từ xa phiên của chính mình.

## 11. Giai đoạn 8: quyền thống kê

Chi tiết nghiệp vụ: [nghiep-vu-thong-ke.md](nghiep-vu-thong-ke.md) mục 4.

- `STATISTICS_VIEW` (màn hình cũ, toàn chuỗi, chỉ chặn ở menu) bỏ đi. V8 đổi thành `REPORT_VIEW` ở mọi vai trò và quyền
  lẻ, **trừ** vai trò mẫu Nhân viên bán hàng (thu ngân xem số của ca mình khi kết ca, không xem doanh thu cửa hàng).
- Hai quyền mới, **theo cửa hàng**: `REPORT_VIEW` (xem thống kê) và `REPORT_PROFIT_VIEW` (giá vốn, lợi nhuận gộp, giá
  trị tồn). Vai trò mẫu: Cửa hàng trưởng và Kế toán có cả hai, Xem toàn chuỗi chỉ có `REPORT_VIEW`.
- Xem "Toàn chuỗi" cần `REPORT_VIEW` ở **mọi** cửa hàng; có ở vài cửa hàng thì thấy "Các cửa hàng được xem". Chọn một
  cửa hàng không có quyền: 403 `ACCESS_DENIED`.
- Giá vốn, lợi nhuận chỉ hiện khi có `REPORT_PROFIT_VIEW` ở **mọi** cửa hàng trong phạm vi đang xem; thiếu một cửa hàng
  thì server trả các trường đó là `null` (không phải 403). Ví dụ cửa hàng trưởng (vai trò mẫu) kiêm Xem toàn chuỗi: thấy
  lợi nhuận khi chọn cửa hàng mình, không thấy khi xem toàn chuỗi.
- Bảng ca thu ngân ở màn hình Nhân viên cần thêm `CASH_VIEW` ở mọi cửa hàng trong phạm vi; không có thì server không trả
  bảng này.
- Báo cáo khách hàng không trả mã khách, ngày sinh; số điện thoại che giữa (`090****111`).

## 12. Giai đoạn 9: nhập sản phẩm từ Excel

Chi tiết nghiệp vụ: [nghiep-vu-nhap-san-pham-excel.md](nghiep-vu-nhap-san-pham-excel.md).

- Quyền mới `PRODUCT_IMPORT` (nhóm Danh mục, **toàn chuỗi**) cho chức năng nhập hàng loạt sản phẩm mới. Thêm, sửa tay
  từng sản phẩm vẫn chỉ cần `PRODUCT_EDIT`. V11 cấp quyền này cho vai trò mẫu Cửa hàng trưởng; Quản trị có mọi quyền.
  Nhân viên bán hàng giữ `PRODUCT_EDIT` nhưng không nhập hàng loạt.
- Tải file mẫu, tải file lên kiểm tra, ghi, huỷ: cần `PRODUCT_IMPORT` (403 `ACCESS_DENIED` nếu thiếu).
- Xem lại kết quả kiểm tra, ảnh thu nhỏ, tải file lỗi: người đã tải file lên, hoặc người có `PRODUCT_IMPORT`.
- Chỉ **người đã tải file lên** mới ghi hoặc huỷ được lần nhập đó (người khác có quyền cũng nhận 403
  `ACCESS_DENIED`), để một lần kiểm tra không bị người khác ghi hộ khi chưa xem lại.

## 13. Giai đoạn 10: quyền voucher

Chi tiết nghiệp vụ: [nghiep-vu-voucher.md](nghiep-vu-voucher.md) mục 4.

- Hai quyền mới, nhóm **Khuyến mãi**, **theo cửa hàng**: `VOUCHER_MANAGE` và `VOUCHER_EXPORT`. V12 thêm
  `VOUCHER_MANAGE` cho vai trò mẫu Cửa hàng trưởng; Quản trị có mọi quyền. `VOUCHER_EXPORT` không giao cho vai trò mẫu
  nào khác: mã đầy đủ dùng được ngay, rủi ro thật là nhân viên tự dùng mã vô danh chưa phát cho khách.
- Như khuyến mãi: thao tác trên một đợt cần `VOUCHER_MANAGE` tại **mọi** cửa hàng đợt áp dụng (đợt toàn chuỗi: mọi
  cửa hàng; thiếu thì 403 `ACCESS_DENIED` kèm `storeIds`). Cửa hàng trưởng chỉ làm được với đợt của cửa hàng mình.
- Xem danh sách, chi tiết, lịch sử đợt: có `VOUCHER_MANAGE` hoặc `VOUCHER_EXPORT` tại ít nhất một cửa hàng của đợt
  (đợt toàn chuỗi: ở bất kì cửa hàng nào). Tra mã: `VOUCHER_MANAGE`, cùng điều kiện xem đợt của mã. Đợt chỉ của cửa
  hàng khác: 403.
- Mã trong danh sách bị che (`TET26-****-**PA-R`) nếu người xem không có `VOUCHER_EXPORT` tại mọi cửa hàng của đợt.
  Phát hành cho một khách thì trả mã đầy đủ cho người phát (để đưa khách). Tra mã: người tra đã gõ đúng mã nên thấy đủ.
- Xuất toàn bộ mã cần `VOUCHER_EXPORT` tại mọi cửa hàng của đợt; mỗi lần xuất ghi nhật ký đợt.
- Dùng mã khi bán: `SALE_CREATE` như bán hàng. Mở khoá ô voucher cho nhân viên nhập sai nhiều lần: `VOUCHER_MANAGE` tại
  cửa hàng gốc của nhân viên và tại các cửa hàng nơi nhân viên đã nhập sai.

## 14. Quản trị hệ thống: cửa hàng, cài đặt, thông tin doanh nghiệp

- Hai quyền mới, nhóm **Quản trị hệ thống**, **toàn chuỗi**: `STORE_MANAGE` (thêm, sửa, ngừng hoạt động và cho hoạt
  động lại cửa hàng, xem nhật ký cửa hàng) và `SYSTEM_SETTINGS` (Cài đặt hệ thống và Thông tin doanh nghiệp, kèm lịch
  sử thay đổi). V13 **không** cấp cho vai trò mẫu nào: chỉ Quản trị (ngầm có mọi quyền) có sẵn. Giao cho người khác
  bằng vai trò tự tạo hoặc **quyền lẻ cộng** cho đúng người đó (kể cả một nhân viên bán hàng), không cần đổi vai trò.
  Màn hình, menu chỉ xét quyền, không xét tên vai trò.
- Thiếu quyền: 403 `ACCESS_DENIED` ở mọi endpoint `/api/admin/**` và `PUT /api/company`. Đọc thông tin doanh nghiệp
  (`GET /api/company`, để in phiếu) và giới hạn ảnh (`GET /api/catalog-limits`) thì ai đăng nhập cũng được.
- Chốt chặn: người có `STORE_MANAGE` không tự ngừng hoạt động được cửa hàng gốc của mình nếu mình không có phân công
  (hoặc quyền lẻ cộng) toàn chuỗi hay ở cửa hàng khác đang hoạt động (403 `SELF_ACCESS_CHANGE`), vì sau đó không đăng
  nhập lại được.
- Cửa hàng ngừng hoạt động (422 `STORE_INACTIVE` khi thao tác): không còn là nơi tác nghiệp, nhưng quyền xem theo cửa
  hàng (hoá đơn, chứng từ, thống kê) vẫn dùng được. Nhân viên có cửa hàng gốc ở đó chỉ đăng nhập được nếu còn phân
  công toàn chuỗi hoặc ở cửa hàng khác đang hoạt động. Vai trò Quản trị phân công toàn chuỗi nên luôn đăng nhập được.

## 15. Phiên bản máy quầy

- Quyền mới `CLIENT_RELEASE_MANAGE` ("Phát hành phiên bản máy quầy"), nhóm **Quản trị hệ thống**, **toàn chuỗi**: tải
  gói phát hành lên, phát hành, thu hồi, xoá bản nháp, đặt phiên bản tối thiểu theo nền tảng, xem số máy đang đăng nhập
  theo phiên bản và nhật ký. V14 **không** cấp cho vai trò mẫu nào (như mục 14): chỉ Quản trị có sẵn; giao cho người
  khác bằng vai trò tự tạo hoặc quyền lẻ cộng.
- Thiếu quyền: 403 `ACCESS_DENIED` ở mọi endpoint `/api/admin/client-releases/**`; chưa đăng nhập: 401.
- Công khai (không cần đăng nhập, chỉ GET/HEAD): `/api/client-updates/**`, vì trình cập nhật chạy trước khi có ai đăng
  nhập. Chỉ trả bản **đã phát hành** và chỉ đúng các file có trong bản kê đã ký; bản nháp, bản thu hồi không lộ ra.
- Quyền không thay cho chữ ký: người có quyền (hay kẻ chiếm được server) cũng không đưa được mã lạ xuống máy quầy, vì
  máy quầy chỉ chạy bản có chữ ký đúng khoá công khai ghim lúc cài. Khoá bí mật không bao giờ nằm trên server.
- Phiên bản tối thiểu là kiểm tra tương thích, không phải lớp bảo mật (máy quầy tự khai phiên bản qua header).

## 16. Thanh toán PayOS, MoMo (V15)

- Hai quyền mới, **theo cửa hàng**: `PAYMENT_RECONCILE` (nhóm Quỹ tiền mặt) mở màn hình **Đối soát thanh toán** và
  mọi API `/api/payment-transactions/**`; `PAYMENT_MANUAL_CONFIRM` (nhóm Bán hàng) cho xác nhận tay đã nhận tiền khi
  cổng chưa báo. V15 cấp `PAYMENT_RECONCILE` cho Cửa hàng trưởng và Kế toán, `PAYMENT_MANUAL_CONFIRM` cho Cửa hàng
  trưởng; Quản trị có sẵn mọi quyền. Màn hình, menu và server chỉ xét quyền, không xét tên vai trò.
- Tạo mã, xem trạng thái, huỷ mã: `SALE_CREATE` ở cửa hàng gốc (như bán hàng tiền mặt), cần ca đang mở ở quầy. Người
  có `PAYMENT_RECONCILE` ở cửa hàng của giao dịch cũng xem và huỷ được. Mã của cửa hàng khác: 404 (không lộ có hay
  không).
- Xác nhận tay: người có `PAYMENT_MANUAL_CONFIRM` tại cửa hàng tự xác nhận; thu ngân không có quyền thì nhập mã và mật
  khẩu của người có quyền ngay tại quầy (như người đồng kiểm khi kết ca). Mỗi lần xác nhận tay ghi nhật kí người xác
  nhận, ghi chú, và giao dịch mang dấu "Xác nhận tay, cổng chưa xác nhận" để đối soát.
- Hoàn tiền: gửi lại lệnh hoàn MoMo ở màn hình Hoàn tiền cần `REFUND_PROCESS` (như ghi nhận chuyển khoản); hoàn qua
  MoMo tiền không thành hoá đơn (ở Đối soát) cần `PAYMENT_RECONCILE`.
- Công khai (không cần đăng nhập): `POST /api/payment-webhooks/payos`, `POST /api/payment-webhooks/momo` (cổng gọi
  về) và trang tĩnh `GET /api/payment-return`. Hai địa chỉ gọi về chỉ chấp nhận thông báo có chữ kí HMAC-SHA256 đúng
  khoá của server; số tiền, mã đơn phải khớp lần tạo mã; lặp lại không tạo thêm hoá đơn. Không có khoá thì không ai
  đánh dấu "đã trả" được.

## 17. Máy quầy web (V16)

- Quyền mới `DEVICE_MANAGE` ("Đăng kí, thu hồi máy quầy web"), nhóm **Quản trị hệ thống**, **theo cửa hàng**. V16 cấp
  cho Cửa hàng trưởng; Quản trị có sẵn mọi quyền. Giao cho người khác bằng vai trò tự tạo hoặc quyền lẻ cộng.
- Đăng kí máy (`POST /api/devices`): cần `DEVICE_MANAGE` tại cửa hàng của quầy chọn; quầy phải đang hoạt động. Thu
  ngân **không** tự gắn máy vào quầy được: cửa hàng trưởng đăng nhập ở máy đó, đăng kí, rồi đăng xuất. Máy đã đăng kí
  quầy khác thì mã cũ chuyển sang "đã thay" (nếu người đăng kí có quyền ở cửa hàng của mã cũ).
- Danh sách, thu hồi (`GET /api/devices`, `POST /api/devices/{deviceId}/revoke`): `DEVICE_MANAGE` tại cửa hàng của
  máy; danh sách chỉ gồm các cửa hàng có quyền; máy của cửa hàng khác: 404. Xem quầy (`GET /api/registers`) cũng mở
  cho người có `DEVICE_MANAGE` để chọn quầy khi đăng kí.
- `GET /api/devices/current` (máy này là quầy nào, ca nào đang mở ở quầy): ai đăng nhập cũng được.
- Mã máy là chuỗi ngẫu nhiên 256 bit, chỉ nằm trong cookie `OMEGA_DEVICE` (HttpOnly, SameSite=Strict, chỉ gửi cho
  `/api`, Secure khi chạy https); server chỉ lưu SHA-256 của mã. Mã máy **không** thay đăng nhập: không có JWT thì không
  làm được gì; nó chỉ cho biết trình duyệt này là quầy nào.
- Mở, kết ca từ bản web: server lấy quầy theo mã máy (không theo `registerId` máy gửi lên); máy chưa đăng kí: 422
  `DEVICE_NOT_REGISTERED`; máy bị thu hồi: 422 `DEVICE_REVOKED`; gửi `registerId` khác quầy của máy, hoặc kết ca của
  mình ở máy của quầy khác: 422 `DEVICE_REGISTER_MISMATCH`. Kết ca hộ (`CASH_MANAGE`) không xét máy. Bản JavaFX, Swing
  giữ cách cũ (chọn quầy, ghi nhớ trên máy).

## 18. Phiếu thu, phiếu chi quỹ tiền mặt (V17)

- Ba quyền mới, nhóm **Quỹ tiền mặt**: `PETTY_CASH_VIEW` (theo cửa hàng), `PETTY_CASH_CREATE` (cửa hàng gốc, như bán
  hàng), `PETTY_CASH_APPROVE` (theo cửa hàng). V17 cấp cho Nhân viên bán hàng `VIEW` + `CREATE`, Cửa hàng trưởng cả ba,
  Kế toán `VIEW`; Quản trị có sẵn mọi quyền. Nghiệp vụ: [quy-tien-mat.md](quy-tien-mat.md).
- Lập phiếu: `PETTY_CASH_CREATE` tại cửa hàng của quầy (phải là cửa hàng gốc). Phiếu chi vượt hạn mức cần người duyệt có
  `PETTY_CASH_APPROVE` tại cửa hàng: chính người lập, hoặc quản lí khác cùng cửa hàng nhập mã, mật khẩu tại quầy.
- Xem danh sách, tổng: `PETTY_CASH_VIEW` (danh sách chỉ gồm cửa hàng được xem); chi tiết, PDF: `PETTY_CASH_VIEW` tại
  cửa hàng của phiếu, hoặc chính người lập. Huỷ: `PETTY_CASH_APPROVE` tại cửa hàng của phiếu, không xét máy quầy.
- Thu ngân đếm mù: câu báo "không đủ tiền trong két" chỉ ghi số tiền theo hệ thống cho người có `CASH_VIEW`.
