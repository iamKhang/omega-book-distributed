# Đóng bộ cài máy quầy Omega Book cho Windows (trình cập nhật + Java thu gọn) bằng jpackage.
#
#   powershell -ExecutionPolicy Bypass -File packaging\build-installer.ps1 -PublicKey C:\omega-keys\release-public-key.txt `
#       [-Type msi] [-ServerUrl http://192.168.1.10:8080] [-AppVersion 1.0.0]
#
# -Type: app-image, exe hoặc msi (mặc định msi). exe/msi cần WiX Toolset 3 (candle.exe, light.exe) trong PATH.
# Bộ cài không hỏi gì, cài cho người dùng hiện tại (không cần quyền quản trị) vào %LOCALAPPDATA%\OmegaBook.
param(
	[Parameter(Mandatory = $true)][string]$PublicKey,
	[ValidateSet("app-image", "exe", "msi")][string]$Type = "msi",
	[string]$ServerUrl = "",
	[string]$AppVersion = "",
	[string]$Dest = ""
)
$ErrorActionPreference = "Stop"
$Root = Resolve-Path (Join-Path $PSScriptRoot "..")
if (-not $Dest) { $Dest = Join-Path $Root "omega-book-launcher\target\installer" }
if (-not (Test-Path $PublicKey)) { throw "Không thấy $PublicKey" }
if ((Get-Content -Raw -Encoding UTF8 $PublicKey) -match "KHOÁ BÍ MẬT") { throw "$PublicKey là KHOÁ BÍ MẬT: không đưa vào bộ cài" }

Push-Location $Root
try {
	mvn -B -q -pl omega-book-launcher -am package -DskipTests "-Djacoco.skip=true"
	if ($LASTEXITCODE -ne 0) { throw "Maven lỗi" }
	$ProjectVersion = ((Get-Content omega-book-launcher\target\classes\com\omegabook\launcher\launcher.properties) -match "^version=")[0].Substring(8)
	if (-not $AppVersion) { $AppVersion = $ProjectVersion.Split("-")[0] }
	$Jar = "omega-book-launcher.jar"

	$Work = Join-Path $Dest "work"
	if (Test-Path $Work) { Remove-Item -Recurse -Force $Work }
	New-Item -ItemType Directory -Force (Join-Path $Work "input\lib") | Out-Null
	Copy-Item "omega-book-launcher\target\$Jar" (Join-Path $Work "input")
	Copy-Item "omega-book-launcher\target\lib\*.jar" (Join-Path $Work "input\lib")
	Copy-Item $PublicKey (Join-Path $Work "input\release-public-key.txt")
	if ($ServerUrl) {
		Set-Content -Encoding ASCII (Join-Path $Work "input\omega-book-client.properties") "omega.server.url=$ServerUrl"
	}

	# Client chạy bằng bin\javaw.exe của runtime này: không dùng --strip-native-commands.
	$Modules = "java.se,jdk.unsupported,jdk.crypto.ec,jdk.localedata,jdk.charsets,jdk.zipfs,jdk.accessibility,jdk.net,jdk.jfr"
	jlink --add-modules $Modules --strip-debug --no-header-files --no-man-pages --output (Join-Path $Work "runtime")
	if ($LASTEXITCODE -ne 0) { throw "jlink lỗi" }

	$Args = @("--type", $Type, "--name", "OmegaBook", "--app-version", $AppVersion, "--vendor", "Omega Book",
		"--description", "Omega Book - máy quầy bán hàng", "--input", (Join-Path $Work "input"), "--main-jar", $Jar,
		"--main-class", "com.omegabook.launcher.Main", "--runtime-image", (Join-Path $Work "runtime"),
		"--dest", $Dest, "--java-options", "-Dfile.encoding=UTF-8")
	if ($Type -ne "app-image") {
		# UUID cố định: bản cài mới thay bản cũ thay vì cài song song. Không đổi giá trị này.
		$Args += @("--win-per-user-install", "--win-menu", "--win-menu-group", "Omega Book", "--win-shortcut",
			"--win-upgrade-uuid", "6f1d2c3a-8b4e-4f7a-9c5d-0e1f2a3b4c5d")
	}
	jpackage @Args
	if ($LASTEXITCODE -ne 0) { throw "jpackage lỗi" }
	Write-Host "Xong: $Dest"
} finally {
	Pop-Location
}
