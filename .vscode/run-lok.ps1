# Menjalankan SIMRS Khanza memakai setting/database_lok.xml (lokal/dev) tanpa menyentuh setting/database.xml.
# Aplikasi membaca "setting/database.xml" relatif ke folder kerja, jadi dibuat folder kerja terpisah di
# %LOCALAPPDATA%\KhanzaRSPW\lok : setting dan cache punya salinan sendiri, folder lain hanya junction ke project.
# -SiapkanSaja : hanya menyiapkan folder, aplikasi tidak dijalankan.
param([switch]$SiapkanSaja)
$ErrorActionPreference="Stop"

$project=Split-Path $PSScriptRoot -Parent
$kerja=Join-Path $env:LOCALAPPDATA "KhanzaRSPW\lok"
$settingLok=Join-Path $project "setting\database_lok.xml"
if(-not (Test-Path $settingLok)){ throw "setting\database_lok.xml tidak ada." }

New-Item -ItemType Directory -Force "$kerja\setting" | Out-Null

# junction ke folder project (report, suara, gambar, dll)
foreach($folder in Get-ChildItem $project -Directory){
    if($folder.Name.StartsWith(".") -or @("setting","cache","src","nbproject","build","dist","docs","LocalLogs","log-ujicoba") -contains $folder.Name){ continue }
    $tujuan=Join-Path $kerja $folder.Name
    if(-not (Test-Path $tujuan)){ New-Item -ItemType Junction -Path $tujuan -Target $folder.FullName | Out-Null }
}

# cache dipisah agar data dev tidak tercampur ke cache production, disalin sekali saja
if(-not (Test-Path "$kerja\cache")){ Copy-Item "$project\cache" "$kerja\cache" -Recurse }

Get-ChildItem $project -File | Where-Object { $_.Extension -in ".css",".properties",".txt" } | Copy-Item -Destination $kerja -Force
Copy-Item "$project\setting\*" "$kerja\setting" -Recurse -Force
Copy-Item $settingLok "$kerja\setting\database.xml" -Force

Write-Host "MODE LOKAL : setting\database_lok.xml, folder kerja $kerja"
if($SiapkanSaja){ exit 0 }

& "C:\Program Files\Apache NetBeans\extide\ant\bin\ant.bat" -f "$project\build.xml" "-Dwork.dir=$kerja" run
exit $LASTEXITCODE
