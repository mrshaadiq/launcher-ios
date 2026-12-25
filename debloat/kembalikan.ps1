# Tahap 3: mengaktifkan kembali aplikasi yang sudah dinonaktifkan lewat nonaktifkan.ps1.
# Pemakaian:
#   .\kembalikan.ps1 -Daftar .\daftar-debloat.txt
param(
    [Parameter(Mandatory = $true)][string]$Daftar,
    [string]$Serial = ""
)

$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
$adbArgs = @()
if ($Serial) { $adbArgs += @("-s", $Serial) }

$baris = Get-Content $Daftar | ForEach-Object { $_.Trim() } |
    Where-Object { $_ -and -not $_.StartsWith('#') }

foreach ($p in $baris) {
    $hasil = (& $adb @adbArgs shell pm enable --user 0 $p 2>&1) -join ' '
    "$p -> $hasil"
}
