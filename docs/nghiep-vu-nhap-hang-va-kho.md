# Nghiệp vụ nhập hàng và quản lý kho (giai đoạn 4)

Tài liệu này thay cho nghiệp vụ "đơn nhập" giả định của hệ thống cũ. Nó dựa trên cách các nhà sách và
cửa hàng bán lẻ ở Việt Nam đang làm (nguồn ở cuối tài liệu). Các mục ghi **[cần chốt]** đã được chủ dự án
chọn, xem mục 7. Mục 8 ghi những chỗ bản cài đặt khác hoặc chưa làm so với đề xuất.

## 1. Hệ thống hiện tại và vấn đề

### 1.1 Cách hệ thống cũ làm

- Cửa hàng trưởng tạo đơn nhập: chọn nhà cung cấp, thêm sản phẩm, giá nhập lấy sẵn từ giá vốn đang lưu.
- Ở màn hình Quản lí đơn nhập, nhân viên chọn "Đã nhận" thì cộng toàn bộ số lượng đặt vào tồn kho, hoặc
  chọn "Huỷ".
- Tồn kho là **một con số trên mỗi sản phẩm**, dùng chung cho cả hai cửa hàng ST001 và ST002.
- Giá bán được **tính từ giá vốn**: sách trong nước × 1,4, sách ngoại văn × 1,6, văn phòng phẩm × 1,5 hoặc
  1,6, rồi cộng VAT.
- Màn hình Sản phẩm cho sửa thẳng số tồn kho.

### 1.2 Lỗi trong code cũ

1. Đơn đã nhận vẫn huỷ được (nút "Huỷ" được bật lại sau khi nhận); huỷ xong tồn kho vẫn giữ phần đã cộng.
2. Server không kiểm tra trạng thái hiện tại: bấm nhận hai lần, hoặc hai máy cùng bấm, kho bị cộng hai lần.
3. Cộng kho (từng dòng, mỗi dòng một giao dịch) chạy trước khi đổi trạng thái; bước sau lỗi thì kho đã cộng
   mà đơn vẫn "chờ".
4. Lưu đơn và lưu chi tiết là các giao dịch riêng; lỗi giữa chừng để lại đơn thiếu dòng.
5. Ngày nhận hàng bị gán bằng ngày tạo đơn ("Để tạm để xử lí sau").
6. Mã đơn sinh lúc mở màn hình, hai người cùng tạo dễ trùng mã.
7. Lỗi từ server bị bỏ qua, giao diện vẫn báo "cập nhật thành công".
8. Nhận hàng xong giá vốn sản phẩm không đổi.

### 1.3 Chỗ chưa giống thực tế

| Hệ thống cũ | Thực tế |
|---|---|
| Nhận là nhận đủ, không có kiểm đếm | Đếm hàng thực nhận, chỉ nhập phần đạt; phần thiếu, thừa, hỏng lập biên bản với người giao. Một đơn có thể giao nhiều đợt. |
| Một số tồn chung cho hai cửa hàng | Mỗi cửa hàng có tồn riêng. Cửa hàng này hết hàng thì chuyển từ cửa hàng kia sang. |
| Sửa tồn kho bằng tay ở màn hình Sản phẩm | Tồn kho chỉ thay đổi qua chứng từ: nhập, bán, trả, chuyển, kiểm kê. Mọi thay đổi ghi vào thẻ kho. |
| Không có thẻ kho, không biết vì sao tồn thay đổi | Thẻ kho ghi từng lần nhập, xuất, tồn theo chứng từ. |
| Giá bán sách = giá vốn × hệ số | Sách in sẵn **giá bìa** (giá bán lẻ). Nhà sách mua với chiết khấu trên giá bìa, khoảng 40–45% ở các chuỗi lớn, 8–10% với sách giáo khoa. |
| Không trả hàng cho nhà cung cấp | Hàng lỗi, hàng bán chậm được trả lại nhà cung cấp và trừ vào công nợ. |
| Không kiểm kê | Kiểm kê định kỳ: đếm thực tế, đối chiếu, tìm nguyên nhân chênh lệch, người có thẩm quyền duyệt rồi mới điều chỉnh. |
| Hàng khách trả không nhập lại kho (giai đoạn 3) thì biến mất | Hàng lỗi vẫn là tài sản: để riêng, chờ trả nhà cung cấp hoặc xuất huỷ. |

## 2. Những điều rút ra từ thực tế

- **Nhập hàng theo đơn đặt hàng.** Bên mua lập đơn đặt hàng (PO). Khi hàng tới, đối chiếu PO, phiếu giao
  hàng và hàng thực tế. Chỉ ghi nhận số lượng thực tế đạt chuẩn. Phần thừa, thiếu, hỏng lập biên bản có
  chữ ký người giao, làm căn cứ đòi bồi thường. Phiếu nhập kho chỉ lập sau khi kiểm hàng đạt.
- **Sách có giá bìa, nhà sách sống bằng chiết khấu.** Sách kinh doanh phải ghi giá bán lẻ trên xuất bản
  phẩm. Mức chiết khấu phát hành của các chuỗi lớn trung bình 40–45% tuỳ thể loại; sách giáo khoa chỉ
  8–10%. Có đơn vị phát hành bán theo hình thức ký gửi, chiết khấu 37%, công nợ, thời hạn thanh toán và
  đổi trả được thoả thuận riêng.
- **Giá vốn.** Thông tư 99/2025/TT-BTC thay Thông tư 200 từ 01/01/2026. Doanh nghiệp vẫn được chọn
  bình quân gia quyền hoặc nhập trước xuất trước, và được tự thiết kế biểu mẫu chứng từ nếu đủ nội dung
  bắt buộc.
- **Kiểm kê.** Gồm lên kế hoạch, chuẩn bị, đếm thực tế, đối chiếu, báo cáo. Nên có ít nhất hai người đếm.
  Có chênh lệch thì tìm nguyên nhân, người có thẩm quyền quyết định, rồi mới lập chứng từ điều chỉnh.
- **Chuyển hàng giữa các cửa hàng.** Cửa hàng gửi lập phiếu xuất kho kiêm vận chuyển nội bộ. Cửa hàng nhận
  kiểm đếm rồi nhập. Đơn giá trên phiếu chuyển không làm thay đổi giá vốn.
- **Phần mềm bán lẻ phổ biến** (Sapo, MISA) đều có tồn tối thiểu, tối đa theo sản phẩm, cảnh báo khi
  xuống dưới mức tối thiểu, và công nợ theo từng nhà cung cấp.

## 3. Mô hình đề xuất

### 3.1 Tồn kho theo cửa hàng, tách hàng bán được và hàng lỗi [cần chốt]

Mỗi cặp (cửa hàng, sản phẩm) có:

- **Tồn bán được:** số đang bày bán. Bán hàng và đổi hàng chỉ trừ vào đây.
- **Tồn hàng lỗi:** hàng hỏng chờ trả nhà cung cấp hoặc xuất huỷ. Không bán được, nhưng vẫn là tài sản nên
  vẫn phải theo dõi.
- **Tồn tối thiểu:** dùng để cảnh báo sắp hết và gợi ý đặt hàng.

Nhân viên bán ở cửa hàng nào thì trừ tồn của cửa hàng đó (theo cửa hàng của nhân viên). Màn hình bán hàng
có thể xem tồn ở cửa hàng khác để hướng dẫn khách.

### 3.2 Thẻ kho

Mọi thay đổi tồn kho ghi một dòng thẻ kho: thời điểm, cửa hàng, sản phẩm, loại biến động, số lượng (+/−),
tồn sau biến động, giá vốn tại thời điểm đó, chứng từ gốc, người thực hiện.

| Loại biến động | Chứng từ gốc | Ảnh hưởng |
|---|---|---|
| Bán hàng | Hoá đơn | − tồn bán được |
| Khách trả, nhập lại kho | Đơn đổi trả (khi xác nhận) | + tồn bán được |
| Khách trả, hàng lỗi | Đơn đổi trả (khi xác nhận) | + tồn hàng lỗi |
| Xuất hàng đổi cho khách | Đơn đổi trả (khi xác nhận) | − tồn bán được |
| Nhập hàng từ nhà cung cấp | Phiếu nhập kho | + tồn bán được |
| Trả hàng nhà cung cấp | Phiếu trả hàng NCC | − tồn bán được hoặc hàng lỗi |
| Chuyển đi / nhận về | Phiếu chuyển kho | − ở cửa hàng gửi, + ở cửa hàng nhận |
| Điều chỉnh kiểm kê | Phiếu kiểm kê | +/− tồn bán được |
| Xuất huỷ | Phiếu xuất huỷ | − tồn hàng lỗi (hoặc bán được) |
| Tồn đầu kỳ | Lúc chuyển đổi dữ liệu | đặt số ban đầu |

Từ thẻ kho có thể xem thẻ kho của từng sản phẩm, báo cáo nhập – xuất – tồn theo kỳ, và giá trị tồn kho.

Màn hình Sản phẩm **không cho sửa tồn nữa**. Sản phẩm mới có tồn bằng 0. Muốn có hàng thì nhập hàng. Muốn
sửa số sai thì kiểm kê.

### 3.3 Giá bán, giá nhập, giá vốn [cần chốt]

- **Giá bán sách = giá bìa**, nhập khi tạo sản phẩm, không còn tính từ giá vốn.
- **Văn phòng phẩm:** cửa hàng trưởng tự đặt giá bán. Màn hình có thể gợi ý theo hệ số cũ (× 1,5 / × 1,6).
- **Giá nhập trên từng đơn:** với sách thì nhập theo chiết khấu % trên giá bìa (mỗi nhà cung cấp có mức
  chiết khấu mặc định, sửa được theo từng dòng). Với văn phòng phẩm thì nhập đơn giá.
- **Giá vốn** tính theo **bình quân gia quyền sau mỗi lần nhập**, chung cho cả chuỗi:
  `giá vốn mới = (tồn hiện có × giá vốn cũ + số nhập × giá nhập) / (tồn hiện có + số nhập)`.
  Nếu tồn hiện có bằng 0 thì giá vốn mới bằng giá nhập. Chuyển kho và kiểm kê không làm đổi giá vốn.
- Dữ liệu cũ: giá bán hiện tại được giữ làm giá bìa, giá vốn hiện tại giữ làm giá vốn ban đầu.

### 3.4 Đơn đặt hàng (PO)

Một đơn thuộc về **một nhà cung cấp** và **một cửa hàng nhận hàng**.

```
Nháp ──gửi NCC──▶ Đã đặt ──nhận một phần──▶ Đang nhận ──nhận đủ──▶ Hoàn tất
  │                 │                          │
  └────huỷ──────────┴──huỷ (chưa nhận gì)      └──đóng đơn (NCC không giao nốt)──▶ Đã đóng
```

- **Nháp:** sửa tự do. Có nút gợi ý: thêm các sản phẩm có tồn dưới mức tối thiểu ở cửa hàng đó.
- **Đã đặt:** cửa hàng trưởng chốt đơn. Không sửa dòng nữa, chỉ huỷ được khi chưa nhận lần nào.
- **Đang nhận / Hoàn tất:** tự chuyển theo số lượng đã nhận.
- **Đã đóng:** nhà cung cấp báo không giao nốt; phần chưa giao bị bỏ, ghi lý do.
- Có thể in đơn đặt hàng để gửi nhà cung cấp.

### 3.5 Phiếu nhập kho (nhận hàng)

Lập khi hàng tới cửa hàng, **gắn với một PO** đang ở trạng thái Đã đặt hoặc Đang nhận. Mỗi đơn có thể có
nhiều phiếu nhập (giao nhiều đợt).

Với từng dòng, nhân viên ghi:
- **Số thực nhận đạt:** tối đa bằng số còn lại của dòng đó trên PO.
- **Số hỏng hoặc thiếu:** kèm ghi chú. Hàng hỏng được trả lại ngay cho người giao, không vào kho.
- Hàng giao thừa không nhận. Muốn nhận thì cửa hàng trưởng sửa PO trước.
- Số chứng từ, hoá đơn của nhà cung cấp, để kế toán đối chiếu.

Khi xác nhận phiếu, **trong cùng một giao dịch**:
- cộng tồn bán được;
- ghi thẻ kho;
- cập nhật giá vốn bình quân;
- cộng số đã nhận vào PO và tự chuyển trạng thái;
- ghi ngày nhận thực tế.

Phiếu nhập đã xác nhận **không sửa, không huỷ**. Sai số lượng thì xử lý bằng phiếu trả hàng NCC hoặc kiểm kê.
In được phiếu nhập kho (kiểu mẫu 01-VT) và biên bản chênh lệch nếu có.

### 3.6 Trả hàng nhà cung cấp

- Chọn nhà cung cấp, cửa hàng, các dòng hàng trả và lấy từ tồn nào (bán được hay hàng lỗi), kèm lý do.
- Giá trị trả tính theo giá nhập gần nhất từ chính nhà cung cấp đó. Giá trị này trừ vào công nợ.
- ~~Hai bước: Nháp → Đã xuất trả.~~ Đã làm **một bước**: lập phiếu là xuất trả luôn (trừ tồn, ghi thẻ kho,
  trừ công nợ). Phiếu đã lập không sửa, không huỷ. Xem mục 8.

### 3.7 Chuyển kho giữa hai cửa hàng

```
Lập phiếu (xuất đi) ──▶ Đang chuyển ──cửa hàng nhận kiểm đếm──▶ Đã nhận
                          └──huỷ (cửa hàng gửi, hàng về lại kho)──▶ Đã huỷ
```

- **Lập phiếu = xuất đi** (không có bước nháp): trừ tồn bán được ở cửa hàng gửi; hàng ở trạng thái "đang
  đi đường". Chỉ chuyển hàng bán được.
- **Huỷ** khi hàng chưa tới: cộng lại tồn ở cửa hàng gửi, ghi thẻ kho.
- **Nhận:** cửa hàng nhận ghi số thực nhận cho từng dòng, không vượt số đã gửi. Phần thiếu ghi thành hao
  hụt vận chuyển, bắt buộc có lý do. Bước này cộng tồn ở cửa hàng nhận.
- Giá vốn không đổi.

### 3.8 Kiểm kê và cân bằng kho

- Cửa hàng trưởng mở **phiếu kiểm kê** cho cửa hàng của mình: toàn bộ, hoặc theo loại sản phẩm, hoặc theo
  danh sách sản phẩm.
- Nhân viên nhập **số đếm được** cho từng sản phẩm. Lúc nhập, hệ thống chụp lại **tồn hệ thống tại thời điểm
  đếm**.
- **Chênh lệch = số đếm − tồn lúc đếm.** Có chênh lệch thì bắt buộc ghi nguyên nhân.
- Cửa hàng trưởng **duyệt cân bằng**: cộng hoặc trừ phần chênh lệch vào tồn hiện tại và ghi thẻ kho.
  - Dùng chênh lệch (không ghi đè bằng số đếm) nên vẫn đúng khi cửa hàng còn bán hàng giữa lúc đếm và lúc
    duyệt.
- Báo cáo kiểm kê: số dòng lệch, giá trị thừa và thiếu theo giá vốn.

### 3.9 Xuất huỷ

Dành cho hàng lỗi không trả được nhà cung cấp. Cửa hàng trưởng lập phiếu và ghi lý do. Phiếu trừ tồn hàng
lỗi (hoặc tồn bán được) và ghi thẻ kho với giá trị theo giá vốn.

### 3.10 Tồn tối thiểu và gợi ý đặt hàng

- Cửa hàng trưởng đặt tồn tối thiểu cho từng sản phẩm ở cửa hàng mình.
- Danh sách **sắp hết hàng**: tồn bán được cộng số đang đặt chưa về, mà vẫn ≤ tồn tối thiểu.
- Khi lập PO có nút **gợi ý**: thêm các sản phẩm đó, với số lượng đề xuất = tối thiểu × 2 − (tồn + đang đặt).
  Hệ số 2 là quy ước ban đầu, chỉnh được.

### 3.11 Công nợ nhà cung cấp [cần chốt]

- Mỗi phiếu nhập tạo một khoản phải trả, bằng giá trị hàng nhận đạt.
- Hạn thanh toán = ngày nhận + số ngày nợ của nhà cung cấp.
- Phiếu trả hàng NCC làm giảm khoản phải trả.
- Kế toán xem công nợ theo nhà cung cấp, quá hạn hiện đỏ, ghi nhận đã thanh toán kèm số giao dịch. Cách làm
  giống màn hình Hoàn tiền của giai đoạn 3.
- Nhà cung cấp có thêm các trường: số điện thoại, email, mã số thuế, chiết khấu mặc định, số ngày nợ.

### 3.12 Hàng ký gửi [cần chốt]

Với hàng ký gửi, hàng chưa thuộc về cửa hàng. Cuối kỳ đối soát số đã bán để thanh toán, hàng không bán được
trả lại. Hỗ trợ nghiệp vụ này cần thêm:
- cờ "ký gửi" trên đơn và trên tồn;
- báo cáo đối soát theo kỳ;
- thanh toán theo số bán chứ không theo số nhập.

Đề xuất **để sau**: giai đoạn 4 chỉ làm hàng mua đứt.

## 4. Phân quyền đề xuất

| Việc | Nhân viên bán hàng | Cửa hàng trưởng | Kế toán |
|---|---|---|---|
| Xem tồn kho, thẻ kho | Cửa hàng mình | Cả chuỗi | Cả chuỗi |
| Lập, chốt, huỷ, đóng PO | | ✔ | Chỉ xem |
| Nhận hàng (phiếu nhập) | ✔ | ✔ | Chỉ xem |
| Trả hàng NCC, xuất huỷ | | ✔ | Chỉ xem |
| Chuyển kho: xuất đi | | ✔ | |
| Chuyển kho: nhận về | ✔ | ✔ | |
| Kiểm kê: nhập số đếm | ✔ | ✔ | |
| Kiểm kê: mở phiếu, duyệt cân bằng | | ✔ | |
| Đặt tồn tối thiểu | | ✔ | |
| Công nợ NCC, ghi nhận thanh toán | | Chỉ xem | ✔ |

Nguyên tắc kiểm soát nội bộ: **người đặt hàng không phải người duy nhất xác nhận nhận hàng.** Cửa hàng
trưởng đặt, nhân viên đếm và nhận. Cửa hàng trưởng mở kiểm kê và duyệt, nhân viên đếm.

## 5. Ảnh hưởng tới phần đã làm

| Phần | Thay đổi |
|---|---|
| Bán hàng (giai đoạn 1) | Trừ tồn của cửa hàng nhân viên; báo hết hàng theo cửa hàng; ghi thẻ kho. |
| Đổi trả (giai đoạn 3) | Khi xác nhận: phần nhập lại kho vào tồn bán được, phần còn lại vào tồn hàng lỗi; hàng đổi trừ tồn bán được; ghi thẻ kho. |
| Sản phẩm (giai đoạn 2) | Bỏ sửa tồn trực tiếp. Sách nhập giá bìa; văn phòng phẩm nhập giá bán. Giá vốn chỉ xem, do phiếu nhập tính. Hiện tồn theo từng cửa hàng. |
| Nhà cung cấp (giai đoạn 2) | Thêm liên hệ, mã số thuế, chiết khấu mặc định, số ngày nợ. |
| Dữ liệu cũ | Tồn hiện tại chuyển thành tồn đầu kỳ của **ST001**, ST002 bắt đầu từ 0. Ngày đưa vào dùng, mỗi cửa hàng kiểm kê một lần để có số đúng. Trạng thái đơn nhập cũ: Chờ → Đã đặt, Đã nhận → Hoàn tất, Huỷ → Đã huỷ. |

## 6. Chia nhỏ để làm

| Bước | Nội dung |
|---|---|
| 4a | Tồn theo cửa hàng, thẻ kho, sửa bán hàng và đổi trả, bỏ sửa tồn tay, giá bìa và giá vốn bình quân |
| 4b | PO, phiếu nhập kho, trả hàng NCC, tồn tối thiểu và gợi ý đặt hàng |
| 4c | Chuyển kho, kiểm kê, xuất huỷ, báo cáo nhập – xuất – tồn |
| 4d | Công nợ nhà cung cấp (nếu chọn làm) |
| Sau | Hàng ký gửi |

## 7. Quyết định đã chốt

1. Tồn kho **theo từng cửa hàng**.
2. Giá bán sách theo **giá bìa**; văn phòng phẩm do cửa hàng trưởng đặt giá; giá vốn bình quân gia quyền.
3. Hàng ký gửi **để sau**, giai đoạn 4 chỉ làm hàng mua đứt.
4. Công nợ nhà cung cấp **làm trong giai đoạn 4**.

## Nguồn tham khảo

- Kiểm hàng, biên bản chênh lệch: [GHTK – Quy trình nhập kho](https://ghtk.vn/blog/quy-trinh-nhap-kho/),
  [Sapo – Quy trình nhập hàng](https://www.sapo.vn/blog/quy-trinh-nhap-hang-cac-buoc-nhap-hang-vao-kho),
  [ClickUp – Phiếu nhận hàng (GRN)](https://clickup.com/vi/blog/164458/goods-received-note),
  [GHN – Phiếu nhập kho](https://ghn.vn/blogs/thong-tin-giao-hang/phieu-nhap-kho)
- Chiết khấu phát hành sách: [Thanh Niên – Sách khó đến với độc giả](https://thanhnien.vn/sach-kho-den-voi-doc-gia-185312240.htm),
  [Znews – Sếp Fahasa về sách giáo khoa](https://znews.vn/sep-fahasa-nhieu-nha-sach-khong-man-ma-voi-sach-giao-khoa-post1489189.html),
  [IPER – Chính sách đại lý](https://iper.org.vn/chinh-sach-dai-ly/),
  [Sapo – Nguồn sách giá gốc](https://www.sapo.vn/blog/muon-mo-cua-hang-sach-thi-lay-nguon-sach-o-dau/)
- Ghi giá bán lẻ trên xuất bản phẩm: [Tài liệu "Xuất bản phẩm"](https://storage-vnportal.vnpt.vn/vass/6475/FileQuanTriTinTuc/313.%20XU%E1%BA%A4T%20B%E1%BA%A2N%20PH%E1%BA%A8M.pdf),
  [Luật Xuất bản 2012](https://luatvietnam.vn/van-hoa/luat-xuat-ban-2012-75396-d1.html)
- Thông tư 99/2025/TT-BTC: [KPMG – Điểm nổi bật](https://kpmg.com/vn/vi/home/phan-tich-chuyen-sau/2025/11/key-changes-in-vietnamese-accounting-system-for-enterprises.html),
  [MISA – Thay đổi so với Thông tư 200](https://helpact.misa.vn/kb/tong-hop-cac-diem-thay-doi-trong-thong-tu-99-thay-the-thong-tu-200/),
  [MISA – Tự chủ biểu mẫu chứng từ](https://amis.misa.vn/251555/doanh-nghiep-duoc-tu-chu-trong-viec-mo-sua-bo-sung-he-thong-tai-khoan-va-bieu-mau-chung-tu-ke-toan/),
  [Thư viện Pháp luật – Mẫu 01-VT](https://thuvienphapluat.vn/phap-luat-nha-dat/tai-mau-01-vt-mau-phieu-nhap-kho-chuan-thong-tu-99-cua-bo-tai-chinh-10948.html)
- Kiểm kê: [MISA – Quy trình kiểm kê và xử lý chênh lệch](https://amis.misa.vn/37941/kiem-ke-hang-ton-kho/),
  [GHN – Kiểm kê hàng tồn kho](https://ghn.vn/blogs/thong-tin-giao-hang/kiem-ke-hang-ton-kho),
  [MISA – Kiểm kê kho (hộ kinh doanh)](https://helpact.misa.vn/kb/hkd-kiem-ke-kho/)
- Chuyển kho nội bộ: [GHN – Phiếu xuất kho kiêm vận chuyển nội bộ](https://ghn.vn/blogs/thong-tin-giao-hang/mau-phieu-xuat-kho-kiem-van-chuyen-noi-bo),
  [MISA – Chuyển hàng giữa các kho](https://helpact.misa.vn/kb/chuyen-vat-tu-hang-hoa-giua-cac-kho-noi-bo/)
- Tồn tối thiểu, công nợ nhà cung cấp: [MISA SME – Thương mại](https://sme.misa.vn/thuong-mai/),
  [Sapo – Phần mềm quản lý xuất nhập kho](https://www.sapo.vn/blog/phan-mem-quan-ly-xuat-nhap-kho)

## 8. Bản cài đặt so với đề xuất

Đã làm đủ các bước 4a–4d. Những chỗ khác hoặc chưa làm:

| Mục | Bản cài đặt |
|---|---|
| 3.6 Trả hàng NCC | Một bước, không có nháp: lập phiếu là xuất trả. Cần sửa thì lập phiếu nhập/kiểm kê bù. |
| 3.7 Chuyển kho | Không có nháp: lập phiếu là xuất đi. Huỷ được khi đang chuyển (hàng về lại cửa hàng gửi). Dòng không gửi trong yêu cầu nhận hàng được coi là nhận đủ. |
| 3.3 Giá vốn | Số tồn dùng để tính bình quân = tồn bán được + hàng lỗi của mọi cửa hàng + hàng đang chuyển (giá vốn chung cả chuỗi). Làm tròn 2 chữ số thập phân. |
| 3.3 Giá văn phòng phẩm | Chưa giới hạn "chỉ cửa hàng trưởng đặt giá": nhân viên bán hàng vẫn thêm/sửa được sản phẩm và giá bán như giai đoạn 2. |
| 3.4, 3.5 In chứng từ | Chưa có in đơn đặt hàng, phiếu nhập kho (mẫu 01-VT) và biên bản chênh lệch. Thẻ kho, tồn kho, nhập – xuất – tồn xuất được Excel. |
| 3.8 Kiểm kê | Màn hình không hiện tồn hệ thống trước khi lưu số đếm (đếm "mù"); có ô quét mã để cộng dồn. Mỗi cửa hàng chỉ một phiếu đang mở (có unique index). Sản phẩm chưa đếm giữ nguyên tồn khi cân bằng. |
| 3.9 Xuất huỷ | Giá trị theo giá vốn hiện tại. |
| 3.10 Gợi ý đặt hàng | Số đề xuất = tối thiểu × 2 − (tồn + đang về), ít nhất 1. Hệ số 2 đang cố định trong code. |
| 3.11 Công nợ | Thanh toán trừ dần các khoản cũ nhất trước (FIFO) để tính phần quá hạn và hạn gần nhất. Số tiền thanh toán không được vượt số còn nợ. |
