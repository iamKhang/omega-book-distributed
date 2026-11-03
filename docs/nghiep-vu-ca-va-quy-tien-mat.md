# Nghiệp vụ ca thu ngân và quỹ tiền mặt (giai đoạn 7)

Giai đoạn này gộp hai mục cũ của lộ trình: **Quản lí phiên đăng nhập** và **Báo cáo: kiểm tiền, kết toán**. Tài liệu mô tả
cách đang làm, các lỗi tìm thấy, cách làm thực tế và đề xuất làm lại. Các quyết định đã chốt ghi ở mục 9.

Từ đây dùng hai từ tách bạch:

- **Phiên đăng nhập**: từ lúc đăng nhập tới lúc đăng xuất (bảng `Shift` hiện tại; code và README giai đoạn 1 gọi là
  "ca làm việc").
- **Ca thu ngân**: từ lúc mở két, đếm tiền đầu ca tới lúc đếm lại, kết ca. Một ca thu ngân có thể kéo qua nhiều phiên
  đăng nhập (đăng xuất ăn trưa rồi đăng nhập lại vẫn cùng ca).

## 1. Hệ thống hiện tại và vấn đề

### 1.1 Cách đang làm

Bốn màn hình RMI trong menu **Báo cáo** và một màn hình trong menu **Khác**:

| Màn hình | Làm gì |
|---|---|
| Kiểm tiền | Nhân viên nhập số tờ từng mệnh giá (1.000đ – 500.000đ), nhập mã một nhân viên "đồng kiểm", lưu phiếu kiểm tiền `KTI…`. Chênh lệch = tổng đếm − **1.765.000đ** |
| Kết toán | Lấy hoá đơn **của chính người đang đăng nhập** từ "lần kết toán trước" tới lúc mở màn hình; doanh thu = tổng hoá đơn, ATM = tổng hoá đơn trả ATM, "tiền rút" = doanh thu − ATM; đếm tiền như trên; chênh lệch = tổng đếm − tiền rút − **1.765.000đ**; lưu phiếu kết toán `KTO…`, gắn các hoá đơn vào phiếu |
| Danh sách phiếu kiểm tiền / phiếu kết toán | Xem, in lại |
| Quản lí phiên đăng nhập | Danh sách phiên trong một ngày (tối đa 50), lọc theo mã nhân viên, chức vụ |

Phía server mới (giai đoạn 1): mỗi lần đăng nhập mở một dòng `Shift`, đăng xuất thì đóng; token chỉ hợp lệ khi phiên
còn mở. Phiên không ghi cửa hàng, máy, cách kết thúc.

Các dòng tiền mặt đang có trong hệ thống:

| Dòng tiền | Ghi ở đâu | Kết toán cũ có tính không |
|---|---|---|
| Bán hàng trả tiền mặt | `Bill.payment = 0`, `totalDue` | Có, nhưng chỉ hoá đơn của người kết toán |
| Khách trả thêm khi đổi hàng (giai đoạn 3) | `ReturnOrder.amountDue`, `amountDueAtm = 0` | **Không** |
| Hoàn tiền đổi trả | Chuyển khoản do kế toán (giai đoạn 3), không ra từ két | — |
| Trả nợ nhà cung cấp bằng tiền mặt (giai đoạn 4) | Kế toán ghi, không ra từ két quầy | — |

### 1.2 Lỗi trong code cũ

| # | Lỗi | Hậu quả |
|---|---|---|
| 1 | Tiền lẻ đầu ca viết cứng **1.765.000đ** ở 4 chỗ (2 màn hình, 2 lớp dữ liệu) | Cửa hàng để tiền lẻ khác số này thì phiếu nào cũng "lệch"; muốn đổi phải sửa code |
| 2 | "Lần kết toán trước" = phiếu kết toán mới nhất **trong ngày của bất kỳ ai, ở bất kỳ cửa hàng nào**; không có thì lấy lần đăng nhập đầu tiên hôm nay của mình | A kết toán lúc 14:00, B (cửa hàng khác) kết toán lúc 15:00 thì hoá đơn của B từ sáng tới 14:00 **không bao giờ được kết toán**; lần sau của A bắt đầu từ 15:00, mất hoá đơn 14:00 – 15:00 của A |
| 3 | Hôm trước không kết toán thì hôm sau bắt đầu từ lần đăng nhập đầu tiên hôm nay | Hoá đơn hôm trước bị bỏ sót vĩnh viễn |
| 4 | Kết toán theo **người**, không theo két: nhiều người bán chung một két thì mỗi người chỉ thấy phần mình, không ai đối chiếu được cả két | Không biết két thiếu do ai, lúc nào |
| 5 | Không tính tiền mặt khách trả thêm khi đổi hàng | Két luôn "thừa" đúng số đó |
| 6 | Đếm tiền thấy **ngay chênh lệch** khi đang gõ số tờ | Người đếm dễ "chỉnh" số cho khớp; không phát hiện được thất thoát |
| 7 | Người đồng kiểm chỉ cần gõ **mã nhân viên**, không xác nhận gì; không kiểm tra cùng cửa hàng, còn làm việc | Gõ mã bất kỳ ai cũng được, chữ ký đồng kiểm vô nghĩa |
| 8 | Lưu phiếu kiểm tiền, phiếu kết toán, rồi gắn **từng** hoá đơn, mỗi bước một giao dịch; lỗi phiếu kiểm tiền không rollback | Lỗi giữa chừng để lại phiếu thiếu hoá đơn; giao dịch treo làm hỏng `EntityManager` dùng chung của RMI server, mọi thao tác sau lỗi tới khi khởi động lại |
| 9 | Mã phiếu sinh lúc **mở màn hình**; hai máy mở cùng lúc ra cùng mã. Màn hình kiểm tiền luôn báo "thành công" kể cả khi lưu lỗi | Phiếu thứ hai mất mà người dùng không biết |
| 10 | PDF và thông báo tạo trên **máy chạy RMI server**, in qua máy in tên giữ chỗ | Máy quầy không thấy phiếu, không in được (giống lỗi hoá đơn giai đoạn 1) |
| 11 | Thành tiền từng mệnh giá không lưu (`@Transient`), chỉ tính lúc tạo | In lại phiếu từ danh sách: mọi dòng mệnh giá thành tiền **0đ** |
| 12 | Lọc phiên đăng nhập theo mã nhân viên xoá phần tử trong lúc duyệt danh sách | Văng `ConcurrentModificationException` khi trong ngày có từ hai phiên; lọc theo "chức vụ" dùng cột `Employee.role` đã thành chức danh từ giai đoạn 5 |
| 13 | RMI server không kiểm tra quyền | Ai mở được màn hình là lập, xem phiếu của mọi cửa hàng |

### 1.3 Chỗ chưa giống thực tế

- Không có **mở ca**: không đếm tiền đầu ca, không biết két nhận từ ca trước bao nhiêu.
- Không có **nộp tiền giữa ca** (rút bớt tiền khỏi két khi nhiều tiền).
- Không có **kết toán cuối ngày của cửa hàng**: gom các ca, đối chiếu tổng quẹt thẻ với phiếu chốt của máy POS ngân hàng,
  biết hôm nay cửa hàng phải nộp bao nhiêu tiền mặt.
- Hoá đơn không ghi **cửa hàng**: cửa hàng của hoá đơn đang suy ra từ cửa hàng **hiện tại** của nhân viên bán. Chuyển
  nhân viên sang cửa hàng khác (giai đoạn 5) thì hoá đơn cũ của họ "chuyển" theo, kéo theo đổi trả, báo cáo sai cửa hàng.
- Phiên đăng nhập hết hạn token mà không đăng xuất thì vẫn "đang mở" mãi; quản lý không đăng xuất từ xa được.

## 2. Thực tế

- **Két theo quầy:** các phần mềm bán lẻ (Shopify POS, Lightspeed, Shopline...) quản lý tiền mặt theo **két/quầy**: mở
  quầy, đếm tiền đầu ca, bán, đóng quầy, đếm lại. Người mở ca chịu trách nhiệm két trong ca.
- **Tiền lẻ đầu ca** (quỹ tiền lẻ, float) là số cố định của mỗi két, tách khỏi tiền bán được. Cuối ca để lại đúng số đó
  cho ca sau, phần còn lại nộp. Lẫn tiền lẻ vào tiền nộp là lỗi hay gặp làm ca sau thiếu tiền thối.
- **Công thức đối chiếu:** tiền phải có = tiền đầu ca + tiền mặt thu trong ca − tiền đã nộp giữa ca. Chênh lệch = tiền
  đếm thực tế − tiền phải có.
- **Đếm mù (blind count):** người đếm nhập số tiền **trước** khi thấy số hệ thống, để không "chỉnh" cho khớp.
- **Chứng kiến:** ca sau hoặc quản lý chứng kiến lúc đếm, hai bên ký. Chênh lệch vượt **ngưỡng** cửa hàng tự đặt thì quản
  lý xem xét, ghi nguyên nhân ngay trong ca.
- **Nộp tiền giữa ca (cash drop):** két nhiều tiền thì rút bớt bỏ két sắt, có ghi lại; mỗi lần nộp là một mốc giúp khoanh
  vùng chênh lệch.
- **Kiểm kê quỹ theo chế độ kế toán:** "Bảng kiểm kê quỹ (dùng cho VNĐ)" mẫu 08a-TT ghi số theo sổ quỹ, số kiểm kê thực
  tế theo từng loại tiền, chênh lệch thừa/thiếu, lí do, kết luận, chữ ký người kiểm kê, thủ quỹ, kế toán. Mọi chênh
  lệch phải báo giám đốc xử lý; thiếu chưa rõ nguyên nhân ghi vào khoản phải thu chờ xử lý. (Từ 01/01/2026 mẫu theo
  Thông tư 99/2025/TT-BTC thay mẫu theo Thông tư 200; nội dung các cột giữ như trên.)

## 3. Mô hình đề xuất

### 3.1 Quầy thu ngân [đã chốt]

- Mỗi cửa hàng có một hoặc nhiều **quầy** (mã, tên, đang dùng/ngưng). V7 tạo sẵn "Quầy 1" cho mỗi cửa hàng.
- Mỗi máy bán hàng chọn quầy của mình một lần lúc mở ca đầu tiên; client nhớ lựa chọn trên máy đó.
- Mỗi quầy tại một thời điểm có **tối đa một ca đang mở**. Ai bán ở máy đó thì tiền vào ca của quầy đó; người mở ca chịu
  trách nhiệm két.

Phương án khác: két theo **người** (mỗi thu ngân một khay tiền riêng, mở ca của mình). Đơn giản hơn, không cần cấu hình
quầy, nhưng nhiều người bán chung một két thì không đối chiếu được.

### 3.2 Cài đặt quỹ của cửa hàng

| Cài đặt | Ý nghĩa | Giá trị ban đầu (V7) |
|---|---|---|
| Tiền lẻ đầu ca | Số tiền để lại trong két cho ca sau | 1.765.000đ (giữ như hệ thống cũ, sửa lỗi 1) |
| Ngưỡng chênh lệch | Chênh lệch (thừa hoặc thiếu) vượt số này thì cần quản lý xác nhận | 0đ |

### 3.3 Vòng đời ca thu ngân

| Bước | Ai | Làm gì |
|---|---|---|
| Mở ca | Thu ngân (quyền bán hàng, tại cửa hàng gốc) | Chọn quầy, đếm tiền đầu ca theo mệnh giá. Hệ thống so với số ca trước để lại (hoặc "Tiền lẻ đầu ca" nếu là ca đầu tiên của quầy); lệch thì ghi lại, kèm ghi chú |
| Bán, đổi hàng | Mọi người bán ở quầy đó | Hoá đơn ghi ca, quầy, cửa hàng. Khách trả thêm tiền mặt khi đổi hàng thì cũng vào ca của quầy nơi xác nhận đơn |
| Nộp tiền giữa ca | Thu ngân lập, quản lý xác nhận bằng mật khẩu | Ghi số tiền rút khỏi két (theo mệnh giá) |
| Kết ca | Thu ngân + người đồng kiểm | Đếm **mù** theo mệnh giá, nhập số tiền để lại cho ca sau (mặc định "Tiền lẻ đầu ca"), người đồng kiểm xác nhận bằng **mật khẩu** của họ. Lưu xong mới hiện tiền phải có và chênh lệch; chênh lệch khác 0 phải ghi lí do |
| Kết ca hộ | Quản lý | Thu ngân về mà quên kết ca: quản lý đếm và kết thay, ghi rõ "kết hộ" |

Tiền phải có khi kết ca:

```
  tiền đầu ca (đếm lúc mở ca)
+ tiền mặt bán hàng trong ca         (tổng phải trả của hoá đơn trả tiền mặt)
+ tiền mặt khách trả thêm khi đổi hàng
− tiền đã nộp giữa ca
= tiền phải có
chênh lệch = tiền đếm thực tế − tiền phải có     (> 0: thừa, < 0: thiếu)
tiền nộp khi kết ca = tiền đếm thực tế − tiền để lại cho ca sau
```

Đơn tạm chưa thu tiền nên không ảnh hưởng kết ca; kết ca xong vẫn giữ đơn tạm cho ca sau.

Hoá đơn ATM, chuyển khoản QR (PayOS) và ví MoMo **không** vào két nên không có trong tiền phải có; phiếu kết ca vẫn
ghi riêng từng khoản (mục 3.9).

### 3.4 Bắt buộc mở ca để bán [đã chốt]

Đề xuất: **mọi hoá đơn** (tiền mặt hay ATM) đều phải thanh toán trong một ca đang mở của quầy. Server từ chối thanh toán
khi máy chưa mở ca (lỗi "Vui lòng mở ca"); màn hình Bán hàng tự mở hộp thoại mở ca. Như vậy báo cáo theo ca, theo ngày
đủ cả tiền mặt lẫn ATM.

Phương án khác: chỉ bắt buộc với hoá đơn tiền mặt. Hoá đơn ATM không gắn ca, kết toán ngày tính theo ngày bán.

### 3.5 Đếm mù và đồng kiểm [đã chốt]

Đề xuất:

- Đếm mù: lúc đếm, màn hình **không** hiện tiền phải có, không hiện chênh lệch. Lưu là chốt, không sửa lại.
- Luôn cần **người đồng kiểm** (như hệ thống cũ) nhưng phải xác nhận bằng **mật khẩu của chính họ** trên máy quầy, là
  nhân viên khác, đang làm việc, cùng cửa hàng.
- Chênh lệch vượt ngưỡng (mục 3.2) mà người đồng kiểm có quyền quản lý quỹ (cửa hàng trưởng): ca coi như đã được duyệt.
  Người đồng kiểm không có quyền đó: ca **vẫn kết** (số đếm đã chốt, thu ngân được về) nhưng đánh dấu **chờ quản lý
  duyệt**; quản lý xem lại, ghi ý kiến. Kết toán ngày chỉ làm được khi mọi ca chênh lệch đã có lí do và đã được duyệt.
  (Không chặn kết ca vì đếm mù: chặn lại thì thu ngân biết là lệch và đếm lại cho khớp.)

### 3.6 Kết toán ngày của cửa hàng

Cửa hàng trưởng chốt mỗi ngày một lần, sau khi mọi ca mở trong ngày đã kết:

| Nội dung | Lấy từ |
|---|---|
| Danh sách ca trong ngày | Ca thu ngân mở trong ngày (ngày làm việc = ngày mở ca, ca qua nửa đêm vẫn tính ngày mở) |
| Doanh thu theo phương thức | Hoá đơn trong các ca: tiền mặt, ATM; khách trả thêm khi đổi hàng: tiền mặt, ATM |
| Tổng chênh lệch các ca | Thừa, thiếu từng ca |
| Tiền mặt phải nộp | Tổng nộp giữa ca + nộp khi kết ca |
| Đối soát thẻ | Nhập tổng tiền theo phiếu chốt (settlement) của máy POS ngân hàng; hệ thống so với doanh thu ATM |
| Ghi chú | Lí do chênh lệch, xử lý |

Doanh thu PayOS, MoMo (từ V15) có dòng riêng, không tính vào tiền mặt phải nộp, không so với máy POS (đối chiếu bằng
màn hình Đối soát thanh toán).

Đã kết toán ngày thì không mở thêm ca trong ngày đó. Phiếu kết toán in ra **trên máy người lập** (sửa lỗi 10), theo bố cục
gần với mẫu 08a-TT: số theo hệ thống, số kiểm kê theo từng mệnh giá, chênh lệch, lí do, chữ ký.

### 3.7 Phiên đăng nhập

- Ghi thêm **cửa hàng** (cửa hàng gốc lúc đăng nhập), **địa chỉ máy** (IP), **cách kết thúc**: đăng xuất, bị đăng nhập
  chỗ khác đẩy ra, quản lý đăng xuất từ xa, bị cho thôi việc / đặt lại mật khẩu.
- Màn hình **Phiên đăng nhập** (REST): lọc theo cửa hàng, nhân viên, khoảng ngày, chỉ phiên đang mở; phân trang (sửa lỗi
  12). Quản lý **đăng xuất từ xa** một phiên (máy kia gọi API kế tiếp thì về màn hình đăng nhập).
- Phiên đăng nhập độc lập với ca thu ngân: đăng xuất không kết ca. Đăng xuất khi máy còn ca mở thì client nhắc "Quầy
  còn ca đang mở" (không chặn).

### 3.8 Các thay đổi đi kèm

- Hoá đơn ghi **cửa hàng** lúc bán (V7 điền cho hoá đơn cũ theo cửa hàng hiện tại của nhân viên bán), ca và quầy. Đơn đổi
  trả ghi cửa hàng lập đơn; đơn có khách trả thêm ghi ca, quầy nơi thu tiền.
- Mệnh giá tiền dùng chung client và server: 500.000, 200.000, 100.000, 50.000, 20.000, 10.000, 5.000, 2.000, 1.000,
  500đ.
- Mã chứng từ theo kiểu chung (tiền tố + ngày + 4 số, sinh trong giao dịch, sửa lỗi 9): ca thu ngân `CA`, nộp tiền giữa
  ca `NT`, kết toán ngày `KTN`. Không trùng tiền tố cũ `KTI`, `KTO`.

### 3.9 Thanh toán qua cổng: PayOS, MoMo (V15)

- Như ATM, mọi hoá đơn PayOS, MoMo thuộc ca đang mở của quầy tạo mã QR: tạo mã cần ca đang mở (lỗi "Vui lòng mở ca"),
  hoá đơn ghi ca của lần tạo mã kể cả khi cổng báo tiền về sau vài giây.
- Tiền không qua két: tiền phải có, chênh lệch của ca chỉ tính tiền mặt. Phiếu kết ca, ca thu ngân, kết toán ngày có
  dòng "Chuyển khoản QR (PayOS)", "Ví MoMo" khi khác 0.
- **Không kết ca khi còn mã chờ.** Quầy còn mã QR đang chờ khách trả (chưa quá hạn thêm 2 phút, `close-grace`) thì
  không kết ca được (lỗi "đang chờ khách thanh toán"): huỷ mã hoặc đợi khách trả. Như vậy tiền về đúng lúc kết ca vẫn
  có hoá đơn trong ca. Trong lúc chờ, quầy cũng không thu tiền mặt / ATM đơn khác (tránh thu hai lần cùng một khách).
- Tiền tới muộn (khách trả mã đã hết hạn, đã huỷ) hoặc tới khi ca lúc tạo mã đã kết: không tự tạo hoá đơn, nhất là
  không vào ca đã đóng; giao dịch hiện ở **Đối soát thanh toán** (vấn đề "tiền tới muộn" hoặc "đã nhận tiền, chưa tạo
  được hoá đơn") để người có quyền bán bù hoặc hoàn tiền cho khách rồi đánh dấu đã xử lí.

## 4. Thu chi khác trong ca [đã chốt]

| Loại | Ví dụ | Đề xuất |
|---|---|---|
| Nộp tiền giữa ca | Két quá 10 triệu, rút 8 triệu bỏ két sắt | **Làm** (mục 3.3) |
| Chi lặt vặt từ két | Trả tiền giao hàng, mua nước | **Làm từ V17** (chỉ bản web): phiếu chi `PC…`, duyệt khi vượt hạn mức, xem [quy-tien-mat.md](quy-tien-mat.md) |
| Thu khác vào két | Thêm tiền lẻ giữa ca | **Làm từ V17** (chỉ bản web): phiếu thu `PT…`, xem [quy-tien-mat.md](quy-tien-mat.md) |

## 5. Phân quyền

| Quyền | Nhóm, phạm vi | Dùng cho | Vai trò mẫu |
|---|---|---|---|
| `SALE_CREATE` (đã có) | Bán hàng, tại cửa hàng gốc | Mở ca, kết ca quầy mình, lập phiếu nộp tiền | Quản trị, Cửa hàng trưởng, Nhân viên bán hàng |
| `CASH_VIEW` (mới) | Quỹ tiền mặt, theo cửa hàng | Xem ca thu ngân (tiền phải có, chênh lệch), phiếu nộp tiền, kết toán ngày, phiếu cũ | Quản trị, Cửa hàng trưởng, Kế toán, Xem toàn chuỗi |
| `CASH_MANAGE` (mới) | Quỹ tiền mặt, theo cửa hàng | Xác nhận nộp tiền giữa ca, đồng kiểm chênh lệch vượt ngưỡng, kết ca hộ, kết toán ngày, cấu hình quầy, tiền lẻ, ngưỡng | Quản trị, Cửa hàng trưởng |
| `SHIFT_VIEW` (đổi) | Nhân sự, **theo cửa hàng** (trước: toàn chuỗi, nhóm màn hình cũ) | Xem phiên đăng nhập của nhân viên cửa hàng | Quản trị, Cửa hàng trưởng |
| `EMPLOYEE_MANAGE` (đã có) | | Đăng xuất từ xa phiên của người khác | Quản trị, Cửa hàng trưởng |

`CASH_REPORT` (nhóm màn hình cũ) bỏ đi: vai trò, quyền lẻ đang có `CASH_REPORT` được chuyển thành `CASH_VIEW`; vai trò
mẫu Cửa hàng trưởng thêm `CASH_MANAGE`. Nhân viên bán hàng trước có `CASH_REPORT` (tự kết toán phần mình) nay mở, kết ca
bằng quyền bán hàng, không xem được số hệ thống của ca (đếm mù).

## 6. Dữ liệu cũ sau V7

- Phiếu kiểm tiền `KTI…`, phiếu kết toán `KTO…` giữ nguyên, **chỉ xem**: màn hình mới có thẻ "Phiếu hệ thống cũ" (danh
  sách, chi tiết, in lại đúng thành tiền từng mệnh giá, sửa lỗi 11). Không lập phiếu kiểu cũ nữa.
- Hoá đơn cũ: điền cửa hàng theo cửa hàng hiện tại của nhân viên bán; không có ca, quầy; không vào kết toán ngày mới.
- Phiên đăng nhập cũ: không có cửa hàng, IP, cách kết thúc. Phiên cũ còn "đang mở" quá 1 ngày được đóng với cách kết
  thúc "Hết hạn".
- RMI server cũ không lập được phiếu kiểm tiền, kết toán nữa (màn hình đã gỡ khỏi client).

## 7. Ảnh hưởng tới phần đã làm

- Bán hàng: thanh toán cần ca đang mở của quầy (mục 3.4); hoá đơn ghi cửa hàng, ca, quầy.
- Đổi trả: xác nhận đơn có khách trả thêm tiền mặt cần ca đang mở ở máy xác nhận; đơn ghi cửa hàng lập đơn. Quyền xác
  nhận theo "cửa hàng lập đơn" (giai đoạn 5) dùng cột mới thay cho cửa hàng hiện tại của người lập.
- Đăng nhập: ghi cửa hàng, IP, cách kết thúc phiên; thêm đăng xuất từ xa.
- Phân quyền: thêm `CASH_VIEW`, `CASH_MANAGE`; đổi `SHIFT_VIEW`; bỏ `CASH_REPORT`.
- Client: gỡ 5 màn hình RMI (Kiểm tiền, Kết toán, hai danh sách phiếu, Quản lí phiên đăng nhập); menu **Báo cáo** đổi
  thành **Quỹ tiền mặt** (Ca thu ngân, Kết toán ngày, Phiếu hệ thống cũ, Quầy thu ngân); "Quản lí phiên đăng nhập" chuyển sang menu Nhân
  viên; Bán hàng có nút Mở ca / Nộp tiền / Kết ca.

## 8. Để sau

Theo dõi nộp tiền ngân hàng (số tiền, mã giao dịch, ngày nộp), két dùng chung nhiều quầy,
ngoại tệ, in phiếu ra máy in nhiệt, báo cáo chênh lệch theo nhân viên theo tháng (giai đoạn Thống kê).

## 9. Quyết định đã chốt

| Câu hỏi | Quyết định |
|---|---|
| Két theo quầy hay theo người | Theo **quầy**: mỗi cửa hàng một hoặc nhiều quầy, mỗi quầy tối đa một ca đang mở, người mở ca chịu trách nhiệm két |
| Bắt buộc mở ca để bán | **Mọi hoá đơn** (tiền mặt, ATM, từ V15 cả PayOS, MoMo) phải thanh toán trong ca đang mở của quầy |
| Đếm tiền, đồng kiểm | **Đếm mù**, lưu là chốt; **luôn** cần người đồng kiểm xác nhận bằng mật khẩu của họ; chênh lệch vượt ngưỡng mà người đồng kiểm không có quyền quản lý quỹ thì ca vẫn kết nhưng chờ quản lý duyệt |
| Thu chi khác trong ca | **Nộp tiền giữa ca** (quản lý xác nhận bằng mật khẩu); từ V17 thêm phiếu chi, phiếu thu ngoài bán hàng ([quy-tien-mat.md](quy-tien-mat.md)) |

## Nguồn tham khảo

- Shopify, Balancing a cash drawer: https://www.shopify.com/blog/balancing-a-cash-drawer
- Lightspeed, Retail cash handling: https://www.lightspeedhq.com/blog/retail-cash-handling/
- Lightspeed, How to balance a cash register: https://www.lightspeedhq.com/blog/balance-cash-register/
- KORONA POS, Cash management: https://koronapos.com/blog/cash-management-brinks-korona
- Xenia, Cash handling procedures in retail: https://www.xenia.team/daily-ops/cash-handling-procedures-retail
- Shopline, Quản lý ca làm việc: https://help.shopline.com/hc/vi/articles/16812638017561
- Mẫu 08a-TT, Bảng kiểm kê quỹ (dùng cho VNĐ): https://ketoanthienung.net/mau-so-08a-tt-bang-kiem-ke-quy-tien-vnd-theo-thong-tu-99.htm
- MISA AMIS, Biên bản kiểm kê quỹ tiền mặt: https://amis.misa.vn/30444/bien-ban-kiem-ke-quy-tien-mat/
