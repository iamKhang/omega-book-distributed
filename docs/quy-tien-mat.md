# Quỹ tiền mặt: phiếu thu, phiếu chi ngoài bán hàng

Bổ sung cho [nghiep-vu-ca-va-quy-tien-mat.md](nghiep-vu-ca-va-quy-tien-mat.md) (mục 4, 8 trước đây ghi "để sau"). Làm
ở máy chủ (migration V17) và **chỉ ở bản web**: máy quầy JavaFX, Swing giữ nguyên, không có màn hình mới, nhưng vẫn
chạy đúng vì máy chủ tính tiền phải có (phiếu thu chi đã nằm trong số máy chủ trả về khi kết ca).

## 1. Là gì

| Loại | Mã | Tiền | Ví dụ |
|---|---|---|---|
| **Phiếu chi** | `PC` + `ddMMyyyy` + số thứ tự (`PC251220260001`) | Lấy tiền mặt **ra khỏi két** | Mua văn phòng phẩm, trả tiền điện nước, phí giao hàng, tạm ứng cho nhân viên |
| **Phiếu thu** | `PT` + `ddMMyyyy` + số thứ tự | Đưa tiền mặt **vào két**, không phải tiền bán hàng | Nhân viên hoàn tạm ứng, bổ sung tiền lẻ vào két |

Nộp tiền giữa ca (phiếu `NT`) vẫn là việc riêng (quản lí nhận tiền, không phải chi phí) và không đổi.

### Khoản mục (enum `PettyCashCategory`)

| Loại | Khoản mục | Mã |
|---|---|---|
| Phiếu chi | Mua văn phòng phẩm | `OFFICE_SUPPLIES` |
| | Tiền điện, nước, internet | `UTILITIES` |
| | Phí giao hàng, vận chuyển | `SHIPPING` |
| | Tạm ứng cho nhân viên | `ADVANCE` |
| | Chi khác | `OTHER_OUT` |
| Phiếu thu | Thu hoàn tạm ứng | `ADVANCE_RETURN` |
| | Bổ sung tiền lẻ vào két | `FLOAT_TOP_UP` |
| | Thu khác | `OTHER_IN` |

Khoản mục phải đúng loại phiếu (khoản mục phiếu thu không dùng cho phiếu chi): 400 `VALIDATION_FAILED` ở ô `category`.
Danh sách khoản mục cố định trong mã (cơ sở dữ liệu có `CHECK`); thêm khoản mục cần một migration.

### Nội dung phiếu

Số phiếu, loại, khoản mục, **số tiền** (đồng, số nguyên, lớn hơn 0, tối đa 1 tỉ), **lí do** (bắt buộc, tối đa 500 kí tự),
người nhận / người nộp tiền (không bắt buộc), chứng từ kèm theo (số hoá đơn, biên nhận; không bắt buộc), cửa hàng, quầy,
**ca** (ca đang mở của quầy), ngày làm việc (của ca), người lập, lúc lập, máy quầy web đã lập (nếu lập từ web), người
duyệt và lúc duyệt (khi vượt hạn mức), trạng thái (*Đã ghi quỹ* / *Đã huỷ*), người huỷ, lúc huỷ, lí do huỷ, và lịch sử
(bảng `PettyCashEvent`: lập phiếu, duyệt chi vượt hạn mức, huỷ phiếu; ai, lúc nào, ghi chú).

## 2. Quy tắc

### 2.1 Phiếu nằm trong một ca đang mở

Tiền đi qua két của một quầy, nên phiếu luôn gắn với **ca đang mở** của quầy đó. Quầy chưa mở ca: 409
`CASH_SESSION_REQUIRED`. Máy chủ khoá ca khi lập phiếu (như thanh toán, nộp tiền, kết ca), nên phiếu không chen được
vào lúc ca đang kết.

- **Bản web**: quầy lấy theo cookie mã máy (`OMEGA_DEVICE`), như thanh toán. Máy chưa đăng kí: 422
  `DEVICE_NOT_REGISTERED`; bị thu hồi: 422 `DEVICE_REVOKED`; gửi `registerId` khác quầy của máy: 422
  `DEVICE_REGISTER_MISMATCH`.
- **Máy quầy JavaFX / Swing** (Bearer, không header web): API nhận `registerId` (bắt buộc, thiếu: 400 ở ô
  `registerId`). Quyết định: vẫn mở cho máy quầy cũ để công cụ, script, hoặc bản desktop sau này dùng được; hiện bản
  desktop **không** có màn hình gọi API này.
- Người lập cần `PETTY_CASH_CREATE` tại **cửa hàng gốc** là cửa hàng của quầy (như bán hàng): khác cửa hàng: 403
  `OTHER_STORE`.

### 2.2 Hạn mức duyệt chi

Tham số **Hạn mức phiếu chi không cần duyệt** (`PETTY_CASH_APPROVAL_LIMIT`, mặc định 500.000 đ, từ 0 đến 1 tỉ; sửa ở
**Cài đặt hệ thống**, có lịch sử; giá trị khởi tạo lấy từ `omega.petty-cash.approval-limit`).

- Phiếu chi **≤ hạn mức**: ghi quỹ ngay.
- Phiếu chi **> hạn mức**: duyệt **ngay khi lập**, không có hàng đợi chờ duyệt:
  - người lập có `PETTY_CASH_APPROVE` tại cửa hàng: tự duyệt (lịch sử ghi "người lập có quyền duyệt");
  - không thì gửi kèm `approver: {employeeId, password}` của một quản lí (như nộp tiền giữa ca, dùng chung
    `CashConfirmations`): phải là nhân viên **khác**, đang làm việc, cùng cửa hàng, có `PETTY_CASH_APPROVE` ở đó. Sai
    mật khẩu: 422 `CONFIRMATION_FAILED`; không đủ điều kiện: 422 `CONFIRMER_NOT_ALLOWED`;
  - không có ai duyệt: 422 `PETTY_CASH_APPROVAL_REQUIRED` (thuộc tính `approvalLimit` trong lỗi).
- Hạn mức 0: phiếu chi nào cũng cần duyệt. **Phiếu thu không cần duyệt** (tiền vào két).

Lí do không có hàng đợi: tiền chi ra ngay tại quầy; nếu cho lập phiếu chờ duyệt, két sẽ thiếu tiền mà hệ thống chưa ghi.
Không duyệt được ngay thì thu ngân không chi.

### 2.3 Không chi quá tiền trong két

Phiếu chi không được lớn hơn **tiền phải có hiện tại của két** theo hệ thống (công thức mục 3): 422
`PETTY_CASH_EXCEEDS_DRAWER`. Thu ngân đếm mù (không có `CASH_VIEW`) không được biết số tiền theo hệ thống, nên câu báo
chỉ ghi số tiền còn trong két cho người có `CASH_VIEW` tại cửa hàng. Huỷ một phiếu thu làm két âm cũng bị từ chối
như vậy.

### 2.4 Huỷ phiếu

- Cần `PETTY_CASH_APPROVE` tại cửa hàng của phiếu, lí do bắt buộc (tối đa 500 kí tự).
- Chỉ khi **ca của phiếu còn mở** (tiền được trả lại / lấy ra khỏi két ngay). Ca đã kết, hoặc phiếu đã huỷ: 409
  `PETTY_CASH_NOT_VOIDABLE`. Lập nhầm sau khi kết ca thì lập phiếu ngược lại ở ca đang mở.
- Như kết ca hộ, quản lí huỷ từ máy nào cũng được (không xét máy quầy).
- Phiếu đã huỷ không tính vào tiền phải có, tổng, kết toán; vẫn xem, in được (phiếu in ghi "ĐÃ HUỶ").

## 3. Tiền phải có

```
tiền phải có = tiền đầu ca
             + tiền mặt bán hàng + tiền mặt khách trả thêm khi đổi hàng
             − tiền nộp giữa ca
             − phiếu chi + phiếu thu                (phiếu đã huỷ không tính)
```

`CashTotalsDto` thêm `pettyCashOut`, `pettyCashIn` (cuối bản ghi, nên máy quầy JavaFX bản cũ bỏ qua trường lạ); hàm
`drawerChange()` gộp cả công thức. Máy chủ dùng công thức này lúc kết ca (lưu `expectedCash`), nên:

- Kết ca từ JavaFX, Swing, web: tiền phải có, chênh lệch đã tính phiếu thu chi; thống kê, báo cáo ca (W7) đọc
  `expectedCash` đã lưu nên đúng luôn.
- Phiếu kết ca (PDF) và phiếu kết toán ngày in thêm dòng "Phiếu chi (ngoài bán hàng)", "Phiếu thu (ngoài bán hàng)" khi
  có. Kết toán ngày (`DayClose`) lưu thêm `pettyCashOut`, `pettyCashIn` (V17). Tiền mặt phải nộp của ngày vẫn là nộp
  giữa ca + nộp khi kết ca (đã đếm thực tế, nên đã trừ phiếu chi).
- Hộp kết quả kết ca (web) có hai dòng phiếu chi / phiếu thu; ngăn chi tiết ca (Ca thu ngân) có hai dòng trong phần
  tổng và từng phiếu trong "Các bước"; xem trước, chi tiết kết toán ngày có tổng phiếu chi / thu.

## 4. Quyền (V17)

| Quyền | Nhóm, phạm vi | Dùng cho | Vai trò mẫu |
|---|---|---|---|
| `PETTY_CASH_VIEW` | Quỹ tiền mặt, theo cửa hàng | Xem danh sách, chi tiết, tổng, in phiếu | Quản trị, Cửa hàng trưởng, Nhân viên bán hàng, Kế toán |
| `PETTY_CASH_CREATE` | Quỹ tiền mặt, cửa hàng gốc | Lập phiếu thu, phiếu chi tại quầy | Quản trị, Cửa hàng trưởng, Nhân viên bán hàng |
| `PETTY_CASH_APPROVE` | Quỹ tiền mặt, theo cửa hàng | Tự duyệt / duyệt cho người khác phiếu chi vượt hạn mức; huỷ phiếu | Quản trị, Cửa hàng trưởng |

Người lập luôn xem được phiếu của mình (chi tiết, PDF) dù không có `PETTY_CASH_VIEW`.

## 5. API

| Method | Đường dẫn | Mô tả | Quyền |
|---|---|---|---|
| POST | `/api/petty-cash` | Lập phiếu: `{"kind", "category", "amount", "reason", "counterparty", "reference", "registerId", "approver"}`; 201 kèm phiếu và lịch sử | `PETTY_CASH_CREATE` |
| GET | `/api/petty-cash?storeId=&kind=&category=&status=&sessionId=&registerId=&from=&to=&q=&page=&size=` | Danh sách, mới nhất trước (`from`, `to` theo ngày làm việc; `q` tìm số phiếu, lí do, người nhận / nộp, chứng từ). Danh sách không kèm lịch sử | `PETTY_CASH_VIEW` |
| GET | `/api/petty-cash/summary?…` | Cùng bộ lọc: số phiếu, tổng tiền phiếu chi / phiếu thu đã ghi quỹ, số phiếu đã huỷ | `PETTY_CASH_VIEW` |
| GET | `/api/petty-cash/policy` | Hạn mức, người đăng nhập có tự duyệt được không (ở cửa hàng gốc), khoản mục | Ai đăng nhập cũng được |
| GET | `/api/petty-cash/{id}` | Chi tiết kèm lịch sử | `PETTY_CASH_VIEW` tại cửa hàng, hoặc người lập |
| POST | `/api/petty-cash/{id}/void` | Huỷ: `{"reason"}` | `PETTY_CASH_APPROVE` |
| GET | `/api/petty-cash/{id}/pdf` | Phiếu thu / phiếu chi PDF | Như chi tiết |

Excel: bản web gửi bảng đang lọc (mọi trang) qua `POST /api/exports/table` như các danh sách khác.

### Phiếu in

Mẫu gần 01-TT / 02-TT: đầu doanh nghiệp (Thông tin doanh nghiệp), "PHIẾU CHI" / "PHIẾU THU", số phiếu, ngày giờ, người
nhận / nộp tiền, lí do, khoản mục, số tiền, **viết bằng chữ** (`MoneyWords`: "Một triệu hai trăm năm mươi nghìn đồng"),
chứng từ kèm theo, cửa hàng - quầy (ca), người lập, người duyệt (nếu có); ba ô kí *Người lập phiếu*, *Người nhận tiền*
(hoặc *Người nộp tiền*), *Quản lí*. OpenPDF, font Unicode nhúng như các phiếu khác.

## 6. Bản web

- Màn hình **Quỹ tiền mặt › Phiếu thu chi** (`/cash/petty-cash`, cần `PETTY_CASH_VIEW`): bốn ô chỉ số (tổng chi, tổng
  thu, thu trừ chi, số phiếu đã huỷ theo bộ lọc), lọc loại phiếu, khoản mục, cửa hàng, trạng thái, ngày làm việc, tìm
  chữ; bấm dòng mở ngăn chi tiết (thông tin, lịch sử), **In phiếu**, **Huỷ phiếu** (hỏi lí do); **Xuất Excel**;
  **Lập phiếu thu / chi** (máy là quầy, có quyền lập).
- Hộp **Lập phiếu thu / chi** ở thanh ca (menu chip ca, hộp chọn việc `Alt+C`) và ở màn hình trên: chọn loại, khoản mục,
  số tiền, lí do, người nhận / nộp, chứng từ; vượt hạn mức mà không có quyền duyệt thì hiện ô mã, mật khẩu quản lí; lập
  xong hỏi **In phiếu**, **Lập phiếu khác**.

## 7. Ngoài phạm vi

Không có hàng đợi chờ duyệt, không sửa phiếu (huỷ rồi lập lại), không hạch toán chi phí sang sổ kế toán, không phiếu
thu chi ngoài ca (quỹ văn phòng, két sắt), không màn hình JavaFX / Swing.
