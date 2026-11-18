#!/bin/sh
# Chạy lúc container nginx của bản web khởi động (image nginx chính thức chạy mọi file *.sh trong
# /docker-entrypoint.d trước khi mở nginx).
#
# OMEGA_IMG_ORIGIN: nguồn (https://tên-máy[:cổng]) mà trang được phép tải ẢNH ngoài chính nó, tức
# địa chỉ công khai của S3 / MinIO khi máy chủ lưu ảnh sản phẩm ở đó (OMEGA_STORAGE_TYPE=s3; đặt
# bằng OMEGA_S3_PUBLIC_URL, không có thì OMEGA_S3_ENDPOINT). Script thêm nguồn đó vào `img-src` của CSP
# trong /etc/nginx/snippets/omega-security-headers.conf. Để trống (mặc định): CSP giữ nguyên, ảnh
# chỉ tải từ chính trang ('self', data:, blob:).
#
# Chỉ nhận scheme://tên-máy[:cổng] (đường dẫn phía sau bị bỏ; nhiều nguồn cách nhau bằng dấu cách).
# Giá trị không đúng dạng bị bỏ qua kèm cảnh báo, để một lỗi gõ không chèn được gì vào cấu hình
# nginx / CSP và không làm trang ngừng chạy. Nonce của CSP ($request_id) không bị đụng tới.
set -eu
# Không khai triển *, ? trong giá trị của biến khi tách theo dấu cách
set -f

snippet=/etc/nginx/snippets/omega-security-headers.conf
pristine=/etc/nginx/omega-security-headers.conf.orig
marker="img-src 'self' data: blob:;"

# Luôn bắt đầu từ bản gốc: container khởi động lại với giá trị khác (hoặc bỏ trống) cho kết quả đúng
if [ -f "$pristine" ]; then
  cp "$pristine" "$snippet"
else
  cp "$snippet" "$pristine"
fi

origins=""
for value in ${OMEGA_IMG_ORIGIN:-}; do
  # Bỏ đường dẫn: CSP chỉ cần nguồn
  origin=$(printf '%s' "$value" | sed -E 's#^([A-Za-z]+://[^/]+).*$#\1#')
  if printf '%s' "$origin" | grep -Eq '^https?://[A-Za-z0-9]([A-Za-z0-9.-]*[A-Za-z0-9])?(:[0-9]{1,5})?$'; then
    origins="$origins $origin"
  else
    echo "15-omega-img-origin.sh: CẢNH BÁO: bỏ qua OMEGA_IMG_ORIGIN không đúng dạng https://tên-máy[:cổng]: $value" >&2
  fi
done

if [ -z "$origins" ]; then
  echo "15-omega-img-origin.sh: không có nguồn ảnh ngoài (OMEGA_IMG_ORIGIN), CSP img-src giữ nguyên ('self' data: blob:)"
  exit 0
fi

if ! grep -qF "$marker" "$snippet"; then
  echo "15-omega-img-origin.sh: CẢNH BÁO: không thấy \"$marker\" trong $snippet, CSP giữ nguyên" >&2
  exit 0
fi
sed -i "s#img-src 'self' data: blob:;#img-src 'self' data: blob:$origins;#" "$snippet"
echo "15-omega-img-origin.sh: CSP img-src cho phép thêm:$origins"
