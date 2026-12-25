# Windows PowerShell: works from paths containing spaces.
$root = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $root
if (Test-Path -LiteralPath "target\classes") { Remove-Item -Recurse -Force -LiteralPath "target\classes" }
New-Item -ItemType Directory -Force -Path "target\classes" | Out-Null
$sources = Get-ChildItem -Recurse -Filter *.java -Path "src\main\java" | ForEach-Object { $_.FullName }
& javac -d "target\classes" --release 21 @sources
& java -cp "target\classes" com.campus.shuttle.cli.Main plan --from GATE1 --to CANTEEN --time 09:00:00
