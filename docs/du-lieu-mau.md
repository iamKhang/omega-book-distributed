# Dữ liệu mẫu cho bản trình diễn

Máy chủ có sẵn bộ tạo dữ liệu mẫu: một chuỗi 3 nhà sách với khoảng 6 tháng hoạt động, đủ cho mọi màn hình có dữ liệu để xem (danh mục có ảnh, nhập hàng, bán hàng, quỹ tiền mặt, đổi trả, công nợ, kho, khuyến mãi, voucher, thống kê). Dùng cho bản trình diễn, đào tạo, thử nghiệm. **Không bật trên CSDL đang kinh doanh thật.**

Khác với `db-load-sample` ([phat-trien.md](phat-trien.md#dữ-liệu-mẫu-cho-máy-dev-db-load-sample), dữ liệu của hệ thống cũ, chạy bằng dòng lệnh trên máy dev), bộ này chạy ngay trong máy chủ lúc khởi động, bật bằng một biến môi trường, nên dùng được trên Coolify (không cần vào container).

## Bật trên Coolify

1. CSDL phải là bản **vừa khởi tạo lần đầu**: chưa có hoá đơn, có không quá 5 sản phẩm nhập thử (chúng được giữ nguyên), chỉ có cửa hàng `ST001` (mới có tài khoản quản trị, cửa hàng `ST001`, khách lẻ, "Quầy 1" là đúng điều kiện).
2. Ứng dụng › **Environment Variables**: thêm `OMEGA_DEMO_DATA=true`, rồi **Redeploy**.
3. Chờ khoảng 2 đến 5 phút (lưu ảnh trên S3 / MinIO thì lâu hơn lưu đĩa). Trong lúc tạo, `/actuator/health` trả 503 nên Coolify coi bản mới là chưa sẵn sàng; healthcheck của `server` cho tối đa 10 phút khởi động (`start_period: 600s`).
4. Xem log của `server`:
   - `Bắt đầu tạo dữ liệu mẫu: <ngày đầu> đến <hôm nay>`
   - `Đã tạo xong dữ liệu mẫu trong ... giây (demo data seeded)` kèm bảng số lượng;
   - `Tài khoản mẫu để đăng nhập thử ...` kèm mã của vài nhân viên mẫu.
5. Đặt lại `OMEGA_DEMO_DATA=false` (hoặc xoá biến). Để nguyên `true` cũng không tạo lại: mỗi CSDL chỉ tạo một lần.

Chạy ở máy dev: khởi động server với biến môi trường `OMEGA_DEMO_DATA=true` trên một CSDL trống (khởi tạo lần đầu chạy trước, tạo `admin` / `admin`, rồi tới dữ liệu mẫu).

## An toàn

- **Chỉ chạy một lần.** Bảng `DemoDataRun` (migration V18) ghi lần chạy: trạng thái, thời điểm, khoảng ngày, bảng số lượng. Đã có dòng này thì các lần khởi động sau bỏ qua.
- **Từ chối CSDL đã có dữ liệu kinh doanh** (mà chưa có dấu trên): đã có hoá đơn, đã có hơn 5 sản phẩm, hoặc đã có cửa hàng thứ hai thì log ghi `TỪ CHỐI tạo dữ liệu mẫu: ...`, không ghi gì vào CSDL. Dữ liệu mẫu không bao giờ trộn vào dữ liệu thật.
- Cần có tài khoản Quản trị hệ thống và cửa hàng `ST001` (do khởi tạo lần đầu tạo); thiếu thì từ chối.
- **Tài khoản quản trị không bị đổi** (mật khẩu, quyền giữ nguyên). Mọi chứng từ mẫu do nhân viên mẫu lập; riêng việc của người quản trị (thêm cửa hàng, thêm quầy, giao vai trò, sửa tham số hệ thống) ghi tên tài khoản quản trị đang có.
- Không gọi cổng thanh toán thật, không gửi gì ra ngoài. Không ghi mật khẩu hay khoá nào ra log.
- Mặc định tắt (`OMEGA_DEMO_DATA=false`); test E2E và các test khác không tạo dữ liệu mẫu.
- Nếu máy chủ bị tắt giữa chừng (hoặc lỗi), `DemoDataRun.status` là `STARTED` / `FAILED`: lần sau **không chạy lại** trên dữ liệu dở dang, log nhắc xoá CSDL để tạo lại (xem [Tạo lại từ đầu](#tạo-lại-từ-đầu)).

Những thứ có sẵn mà bộ tạo dữ liệu **sửa**: cửa hàng `ST001` (thêm địa chỉ, số điện thoại và đổi tên "Omega Book" thành "Omega Book Nguyễn Huệ" nếu địa chỉ còn trống; ngày tạo lùi về 2022; tiền đầu ca 2.000.000 đ, ngưỡng lệch quỹ 20.000 đ), thông tin doanh nghiệp (chỉ khi chưa có mã số thuế), vài tham số hệ thống (số ảnh tối đa mỗi sản phẩm 8, hạn hoàn tiền 5 ngày, đơn tạm tối đa 5, đơn tạm tự xoá sau 24 giờ; hạn đổi trả 7 ngày và hạn mức phiếu chi 500.000 đ giữ như mặc định nhưng có lịch sử thay đổi).

## Có gì trong dữ liệu mẫu

Khoảng thời gian: 183 ngày, kết thúc vào **ngày chạy**. Số liệu dưới đây là của một lần chạy (số chứng từ phát sinh ngẫu nhiên có kiểm soát nên mỗi ngày chạy lệch đôi chút; bảng thật nằm trong log và cột `DemoDataRun.summary`).

| Màn hình / chức năng | Số lượng | Ghi chú |
|---|---|---|
| Cửa hàng | 3 | `ST001` Omega Book Nguyễn Huệ (Quận 1, TP. HCM), `ST002` Omega Book Thủ Đức, `ST003` Omega Book Đà Nẵng |
| Quầy thu ngân, máy quầy | 8 quầy, 11 máy | 3 + 3 + 2 quầy; mỗi quầy một máy quầy web, 3 máy cũ đã thu hồi |
| Nhân viên | 64 + quản trị | Cửa hàng trưởng, cửa hàng phó, thu ngân trưởng, thu ngân, thủ kho, kế toán, marketing, giám đốc; 6 người đã nghỉ (tài khoản khoá); 9 người có quyền lẻ cộng / trừ |
| Vai trò | 9 | 6 vai trò có sẵn + Marketing, Thu ngân trưởng, Xem báo cáo |
| Phiên đăng nhập | khoảng 4.300 | Mỗi ngày làm việc một phiên cho từng người; đa số đăng xuất, một phần hết hạn |
| Thương hiệu | 62 | Hãng văn phòng phẩm thật |
| Nhà cung cấp | 55 | Nhà xuất bản, công ty sách, nhà phân phối văn phòng phẩm; chiết khấu, hạn thanh toán khác nhau |
| Sản phẩm | 422 | 304 đầu sách thật (tên, tác giả, nhà xuất bản đúng) + 118 món văn phòng phẩm của các dòng sản phẩm thật; mỗi sản phẩm 1 đến 3 ảnh (khoảng 590 ảnh) |
| Khách hàng | khoảng 820 | Thành viên đủ các hạng theo điểm tích luỹ thật của hoá đơn |
| Đơn đặt hàng | khoảng 1.200 | Nháp, đã đặt, đang nhận, hoàn tất, đã đóng, đã huỷ |
| Phiếu nhập kho | khoảng 1.200 | Có phiếu nhận thiếu, có dòng từ chối hàng lỗi |
| Trả hàng nhà cung cấp | khoảng 75 | Từ hàng bán được và hàng lỗi |
| Công nợ nhà cung cấp | 55 nhà cung cấp, khoảng 900 lần trả | Chuyển khoản, tiền mặt, trả một phần; có khoản quá hạn |
| Chuyển kho | khoảng 80 | Đã nhận, đang chuyển, đã huỷ; có phiếu nhận thiếu |
| Kiểm kê | khoảng 90 | Đã cân bằng (có chênh lệch kèm lí do), đã huỷ, 1 phiếu đang kiểm |
| Xuất huỷ | khoảng 90 | |
| Thẻ kho (sổ kho) | khoảng 27.000 dòng | |
| Hoá đơn | khoảng 7.600 | 1 đến 8 dòng; tiền mặt, thẻ (ATM), PayOS, MoMo; cuối tuần và buổi tối đông hơn, cao điểm mùa tựu trường (tháng 8, 9), tăng dần theo thời gian |
| Giao dịch qua cổng | khoảng 2.400 | Đã trả (kèm nhật ký tạo mã, webhook), bị huỷ, hết hạn |
| Đơn đổi trả, hoàn tiền | khoảng 155 đơn, khoảng 110 khoản hoàn tiền | Trả hàng, đổi hàng; chờ duyệt, đã duyệt, từ chối; khoảng 85 khoản đã chuyển, số còn lại đang chờ kế toán |
| Chương trình khuyến mãi | 55 | Theo sản phẩm (%, số tiền, đồng giá) và theo hoá đơn; đã kết thúc, đã dừng, đang chạy, sắp diễn ra, nháp |
| Đợt voucher | 54 đợt, khoảng 1.400 mã | Mã chưa phát hành, đã phát hành, đã dùng (khoảng 300), hết hạn, đã huỷ; đợt gắn với khách |
| Ca thu ngân | khoảng 2.000 | Mỗi quầy mỗi ngày (Quầy 1 hai ca); kết ca có người đồng kiểm; lệch quỹ có giải trình, lệch vượt ngưỡng có quản lý duyệt |
| Nộp tiền giữa ca | khoảng 130 | |
| Phiếu thu chi | khoảng 250 | Phiếu chi vượt hạn mức có người duyệt; vài phiếu đã huỷ |
| Kết toán ngày | 549 | Mọi ngày đã qua của cả 3 cửa hàng (183 ngày × 3) |
| Thống kê | | Doanh thu, hàng hoá, khuyến mãi, voucher, khách hàng, nhân viên đều có số liệu 6 tháng |

Màn hình có ít hơn 50 dòng, vì bản chất là vậy: Cửa hàng (3), Quầy thu ngân (8), Máy quầy (11), Vai trò (9), Tham số hệ thống và Thông tin doanh nghiệp (biểu mẫu, có lịch sử thay đổi), Phiếu hệ thống cũ (chỉ có khi chuyển dữ liệu từ hệ thống cũ: không có), Bản phát hành máy quầy (cần gói đã kí bằng khoá phát hành: không tạo), đơn lưu tạm (không có màn hình danh sách: không tạo).

Trạng thái của **ngày chạy**: các cửa hàng bán tới thời điểm chạy; ca chưa tới giờ kết thì còn mở; chưa kết toán ngày. **Quầy 1 của `ST001` để trống** để người xem tự mở ca và bán thử. Các ca mẫu còn mở của hôm đó cần được kết (quản lý kết hộ ở **Quỹ tiền mặt › Ca thu ngân**) trước khi kết toán ngày đó.

## Tài khoản mẫu

- Quản trị: tài khoản đang có (`admin` nếu chưa đổi), không bị đụng tới.
- Mọi nhân viên mẫu dùng chung mật khẩu **`Demo@2026`** (lưu dạng băm BCrypt). Nhân viên đã nghỉ thì không đăng nhập được.
- Mã nhân viên do hệ thống sinh (`NV` + giới tính + năm sinh + năm vào làm + số thứ tự). Trên CSDL mới, các mã sau luôn giống nhau:

| Vai trò | Mã đăng nhập | Cửa hàng |
|---|---|---|
| Cửa hàng trưởng | `NV119822022002` | ST001 |
| Thu ngân | `NV019962022001` | ST001 |
| Thủ kho | `NV119982022001` | ST001 |
| Cửa hàng trưởng | `NV019852023001` | ST002 |
| Thu ngân | `NV120012023002` | ST002 |
| Cửa hàng trưởng | `NV019832025001` | ST003 |
| Thu ngân | `NV119962025001` | ST003 |
| Kế toán trưởng (toàn chuỗi) | `NV119822022001` | ST001 |
| Trưởng phòng Marketing (toàn chuỗi) | `NV019812022001` | ST001 |

  Danh sách đúng của lần chạy nằm ở log (`Tài khoản mẫu để đăng nhập thử`) và màn hình **Nhân sự › Nhân viên**.
- Bản trình diễn nằm trên Internet công khai: mật khẩu mẫu ghi ngay trong tài liệu này, nên **ai cũng đăng nhập được bằng tài khoản mẫu**. Không nhập dữ liệu thật vào bản có dữ liệu mẫu.

Tên khách hàng, nhân viên, người liên hệ là tên ghép ngẫu nhiên; số điện thoại di động lấy trong các đầu số chưa cấp cho thuê bao (030, 031, 071 đến 075, 080); mã số thuế, email nhà cung cấp là giả. Tên sách, tác giả, nhà xuất bản, nhãn hàng là thật. Ảnh sản phẩm do máy chủ tự vẽ (bìa chữ 600 × 900, màu theo thể loại), không dùng ảnh bìa thật.

## Cách tạo và tính nhất quán

Bộ tạo dữ liệu (`com.omegabook.server.demo`) **không chèn thẳng số liệu** mà lần lượt gọi chính các dịch vụ nghiệp vụ của máy chủ theo đúng thứ tự thời gian, với đồng hồ giả lập chỉ có hiệu lực trên luồng tạo dữ liệu (`AdjustableClock`; các yêu cầu khác vẫn thấy giờ thật). Vì vậy mọi con số đều do quy tắc nghiệp vụ tính ra:

- tồn kho bằng tổng sổ kho, không bao giờ âm; giá vốn bình quân, lãi gộp theo đúng cách tính của máy chủ;
- công nợ nhà cung cấp = phiếu nhập − phiếu trả − các lần thanh toán;
- tiền phải có của mỗi ca = tiền đầu ca + bán tiền mặt + thu thêm khi đổi hàng − nộp giữa ca − phiếu chi + phiếu thu; ca sau mở bằng đúng tiền ca trước để lại;
- điểm và hạng khách hàng khớp hoá đơn và đơn đổi trả; khuyến mãi, voucher chỉ áp dụng trong thời hạn, mỗi mã dùng một lần;
- mã chứng từ mang đúng ngày lập, số thứ tự trong ngày tăng theo giờ; nhật ký (phân quyền, cửa hàng, tham số, voucher, khuyến mãi, phiếu thu chi, thanh toán) do dịch vụ tự ghi.

Hai thứ ghi thẳng vì bản chất là việc của bên ngoài: phiên đăng nhập (đúng như lúc đăng nhập ghi), và lần thanh toán PayOS / MoMo đang chờ (mã QR, đúng như lúc cổng trả mã); sau đó "tiền đã về" vẫn do bộ xử lí thật tạo hoá đơn và ghi nhật ký. Người đồng kiểm, người duyệt xác nhận bằng mật khẩu qua đúng luồng xác nhận thật (trong lúc tạo dùng một mật khẩu tạm ngẫu nhiên chỉ nằm trong bộ nhớ, xong thì đặt mật khẩu mẫu).

Test `DemoDataSeederIntegrationTest` tạo dữ liệu trên một CSDL trống rồi kiểm tra các điều trên (số lượng tối thiểu, tồn kho, công nợ, từng ca, kết toán ngày, điểm khách hàng, mã chứng từ, báo cáo, chạy lại không tạo thêm, từ chối CSDL đã có hoá đơn, nhân viên mẫu đăng nhập và bán được hàng). Trong `mvn verify` test chạy bản thu nhỏ (21 ngày, một phần tư lượng khách); chạy đủ quy mô:

```sh
mvn -o verify -pl omega-book-server -am -Dtest=DemoDataSeederIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false -Ddemo.scale=1 -Ddemo.days=183
```

Dữ liệu nguồn (sách, văn phòng phẩm, thương hiệu, nhà cung cấp, họ tên, địa danh) là các file CSV / TXT trong `omega-book-server/src/main/resources/demo/`.

## Tạo lại từ đầu

Dữ liệu mẫu không có nút xoá (chứng từ đã lập không xoá được, như dữ liệu thật). Muốn bỏ hoặc tạo lại:

1. Dừng ứng dụng.
2. Xoá CSDL: xoá volume `omega-postgres` (Coolify › **Persistent Storage**), hoặc ở máy dev `DROP DATABASE` rồi tạo lại.
3. Xoá ảnh đã lưu: volume `omega-data`; với `OMEGA_STORAGE_TYPE=s3` thì xoá thư mục `products/` trong bucket.
4. Triển khai lại (kèm `OMEGA_DEMO_DATA=true` nếu muốn tạo lại). Khởi tạo lần đầu tạo lại tài khoản `admin` / `admin`.
