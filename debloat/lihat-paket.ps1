# Tahap 3: lihat daftar aplikasi di HP (hanya membaca, tidak mengubah apa pun).
# Hasilnya ditulis ke debloat\paket-HP.txt untuk ditinjau pemilik sebelum ada yang dinonaktifkan.
param(
    [string]$Serial = ""
)

$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
$adbArgs = @()
if ($Serial) { $adbArgs += @("-s", $Serial) }

$out = Join-Path $PSScriptRoot "paket-HP.txt"
$paket = & $adb @adbArgs shell pm list packages -s --user 0 2>$null |
    ForEach-Object { $_ -replace '^package:', '' } |
    Sort-Object

$header = @(
    "# Daftar aplikasi sistem di HP. Dibuat otomatis, jangan diedit.",
    "# Tandai yang mau dinonaktifkan di daftar-debloat.txt (satu nama paket per baris)."
)
($header + $paket) | Set-Content -Path $out -Encoding utf8
"Tersimpan: $out ($($paket.Count) paket)"
