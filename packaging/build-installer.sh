#!/usr/bin/env bash
# Đóng bộ cài máy quầy Omega Book (trình cập nhật + Java thu gọn) bằng jpackage, cho macOS hoặc Linux.
# Windows: packaging/build-installer.ps1. jpackage chỉ đóng được bộ cài cho hệ điều hành đang chạy.
#
#   packaging/build-installer.sh --public-key ~/omega-keys/release-public-key.txt [--type deb] \
#       [--server-url http://192.168.1.10:8080] [--app-version 1.0.0]
#
# --type: app-image (mặc định), deb, rpm (Linux); dmg, pkg (macOS).
# Bộ cài không hỏi gì. Lần mở đầu tiên trình cập nhật hỏi địa chỉ máy chủ (trừ khi có --server-url) và ghim khoá
# công khai đi kèm; sau đó tự tải bản client đã ký từ máy chủ.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TYPE=app-image
PUBLIC_KEY=""
SERVER_URL=""
APP_VERSION=""
DEST="$ROOT/omega-book-launcher/target/installer"

while [[ $# -gt 0 ]]; do
	case "$1" in
		--type) TYPE="$2"; shift 2 ;;
		--public-key) PUBLIC_KEY="$2"; shift 2 ;;
		--server-url) SERVER_URL="$2"; shift 2 ;;
		--app-version) APP_VERSION="$2"; shift 2 ;;
		--dest) DEST="$2"; shift 2 ;;
		-h|--help) sed -n '2,10p' "$0"; exit 0 ;;
		*) echo "Tham số không hợp lệ: $1" >&2; exit 2 ;;
	esac
done

if [[ -z "$PUBLIC_KEY" || ! -f "$PUBLIC_KEY" ]]; then
	echo "Cần --public-key <release-public-key.txt> (sinh bằng: java -jar omega-book-launcher.jar keygen --out-dir ...)" >&2
	exit 2
fi
if grep -q "KHOÁ BÍ MẬT" "$PUBLIC_KEY"; then
	echo "$PUBLIC_KEY là KHOÁ BÍ MẬT: không bao giờ đưa vào bộ cài" >&2
	exit 2
fi

OS="$(uname -s)"
case "$OS" in
	Darwin) [[ "$TYPE" =~ ^(app-image|dmg|pkg)$ ]] || { echo "macOS: --type app-image, dmg hoặc pkg" >&2; exit 2; } ;;
	Linux) [[ "$TYPE" =~ ^(app-image|deb|rpm)$ ]] || { echo "Linux: --type app-image, deb hoặc rpm" >&2; exit 2; } ;;
	*) echo "Hệ điều hành $OS: dùng packaging/build-installer.ps1 trên Windows" >&2; exit 2 ;;
esac

cd "$ROOT"
mvn -B -q -pl omega-book-launcher -am package -DskipTests -Djacoco.skip=true

PROJECT_VERSION="$(sed -n 's/^version=//p' omega-book-launcher/target/classes/com/omegabook/launcher/launcher.properties)"
# jpackage chỉ nhận số (1.2.3); bản SNAPSHOT dùng phần số.
APP_VERSION="${APP_VERSION:-${PROJECT_VERSION%%-*}}"
JAR="omega-book-launcher.jar"

WORK="$DEST/work"
rm -rf "$WORK"
mkdir -p "$WORK/input/lib" "$DEST"
cp "omega-book-launcher/target/$JAR" "$WORK/input/"
cp omega-book-launcher/target/lib/*.jar "$WORK/input/lib/"
cp "$PUBLIC_KEY" "$WORK/input/release-public-key.txt"
if [[ -n "$SERVER_URL" ]]; then
	printf 'omega.server.url=%s\n' "$SERVER_URL" > "$WORK/input/omega-book-client.properties"
fi

# Java thu gọn dùng chung cho trình cập nhật và client JavaFX (client chạy bằng bin/java của runtime này, nên KHÔNG
# dùng --strip-native-commands). Thêm module ở đây nếu client cần module mới.
MODULES="java.se,jdk.unsupported,jdk.crypto.ec,jdk.localedata,jdk.charsets,jdk.zipfs,jdk.accessibility,jdk.net,jdk.jfr"
jlink --add-modules "$MODULES" --strip-debug --no-header-files --no-man-pages --output "$WORK/runtime"

ARGS=(--type "$TYPE" --name OmegaBook --app-version "$APP_VERSION" --vendor "Omega Book"
	--description "Omega Book - máy quầy bán hàng" --input "$WORK/input" --main-jar "$JAR"
	--main-class com.omegabook.launcher.Main --runtime-image "$WORK/runtime" --dest "$DEST"
	--java-options "-Dfile.encoding=UTF-8")
if [[ "$OS" == Darwin ]]; then
	ARGS+=(--mac-package-identifier com.omegabook.pos --mac-package-name "Omega Book")
	# Ký/notarize (tuỳ chọn): thêm --mac-sign --mac-signing-key-user-name "Developer ID Application: ..."
	[[ -n "${OMEGA_MAC_SIGNING_IDENTITY:-}" ]] && ARGS+=(--mac-sign --mac-signing-key-user-name "$OMEGA_MAC_SIGNING_IDENTITY")
elif [[ "$TYPE" != app-image ]]; then
	ARGS+=(--linux-package-name omegabook --linux-app-category office --linux-menu-group Office --linux-shortcut
		# Client JavaFX cần GTK 3 (jpackage chỉ tự tính thư viện của Java).
		--linux-package-deps "libgtk-3-0t64 | libgtk-3-0")
fi

rm -rf "$DEST/OmegaBook" "$DEST/OmegaBook.app"
jpackage "${ARGS[@]}"
echo "Xong: $(ls -d "$DEST"/OmegaBook* "$DEST"/omegabook* 2>/dev/null | tr '\n' ' ')"
