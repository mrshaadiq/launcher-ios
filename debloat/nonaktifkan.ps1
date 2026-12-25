# Tahap 3: menonaktifkan aplikasi dari daftar (BUKAN menghapus).
# Pemakaian:
#   .\nonaktifkan.ps1 -Daftar .\daftar-debloat.txt            (uji coba, tidak mengubah apa pun)
#   .\nonaktifkan.ps1 -Daftar .\daftar-debloat.txt -Jalankan  (benar-benar menonaktifkan)
# Untuk mengembalikan: pakai kembalikan.ps1 dengan daftar yang sama.
param(
    [Parameter(Mandatory = $true)][string]$Daftar,
    [switch]$Jalankan,
    [string]$Serial = ""
)

$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
$adbArgs = @()
if ($Serial) { $adbArgs += @("-s", $Serial) }

# Pengaman: paket di bawah ini tidak boleh dinonaktifkan, apa pun isi daftarnya.
$dilarang = @(
    '^android$',
    'systemui',
    'launcher',
    'settings',
    '^com\.android\.phone$',
    '^com\.android\.server',
    '^dev\.muzhaffar\.launcher$'
)

# Launcher yang sedang jadi home default juga tidak boleh disentuh.
$homeAktif = (& $adb @adbArgs shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME 2>$null) |
    Where-Object { $_ -match '/' } | Select-Object -Last 1
$paketHomeAktif = if ($homeAktif) { ($homeAktif -split '/')[0] } else { "" }

$baris = Get-Content $Daftar | ForEach-Object { $_.Trim() } |
    Where-Object { $_ -and -not $_.StartsWith('#') }

$log = Join-Path $PSScriptRoot ("log-nonaktifkan-" + (Get-Date -Format 'yyyyMMdd-HHmmss') + ".txt")
$mode = if ($Jalankan) { "NONAKTIFKAN" } else { "UJI COBA (tidak mengubah apa pun)" }
"Mode: $mode" | Tee-Object -FilePath $log

foreach ($p in $baris) {
    $dilindungi = $p -eq $paketHomeAktif -or ($dilarang | Where-Object { $p -match $_ })
    if ($dilindungi) {
        "LEWAT (dilindungi): $p" | Tee-Object -FilePath $log -Append
        continue
    }
    if (-not $Jalankan) {
        "akan dinonaktifkan: $p" | Tee-Object -FilePath $log -Append
        continue
    }
    $hasil = (& $adb @adbArgs shell pm disable-user --user 0 $p 2>&1) -join ' '
    "$p -> $hasil" | Tee-Object -FilePath $log -Append
}
"Log: $log"
