# Lance le vrai provision.bat avec un faux adb et verifie comment il se termine.
$ErrorActionPreference = "Stop"
$root = Join-Path $env:RUNNER_TEMP "faux"
$inst = Join-Path $root "KosherInstaller"
New-Item -ItemType Directory -Force "$inst\platform-tools", "$inst\apps" | Out-Null
Copy-Item "$PSScriptRoot\..\..\pc\provision.bat" $inst
Set-Content "$inst\kosher.apk" "x"
Set-Content "$inst\apps\waze.apk" "x"
Add-Type -TypeDefinition (Get-Content -Raw "$PSScriptRoot\adb.cs") -OutputAssembly "$inst\platform-tools\adb.exe" -OutputType ConsoleApplication

# mode, code de sortie attendu, tout ferme sur le telephone ?, ecran de configuration ouvert ?
$cases = @(
    @("neuf", 0, $true, $true), @("maj", 0, $true, $false),
    @("compte", 1, $false, $false), @("pin", 1, $true, $true), @("appli", 1, $true, $true))
foreach ($c in $cases) {
    $mode, $want, $closed, $setup = $c
    Remove-Item "$root\appels.txt", "$root\proprietaire" -ErrorAction SilentlyContinue
    $env:FAUX_DIR = $root
    $env:FAUX_MODE = $mode
    $psi = New-Object Diagnostics.ProcessStartInfo "cmd.exe", "/c `"$inst\provision.bat`""
    $psi.UseShellExecute = $false; $psi.RedirectStandardInput = $true; $psi.RedirectStandardOutput = $true
    $p = [Diagnostics.Process]::Start($psi)
    $out = $p.StandardOutput.ReadToEndAsync()
    $p.StandardInput.WriteLine("1234")          # le code PIN ; l'entree reste ouverte : « pause » attend vraiment
    $alone = $p.WaitForExit(40000)              # s'est ferme tout seul ?
    if (-not $alone) { $p.StandardInput.WriteLine(""); if (-not $p.WaitForExit(20000)) { $p.Kill(); throw "$mode : bloque" } }
    Write-Host "===== $mode (seul : $alone, code : $($p.ExitCode))"; Write-Host $out.Result
    $calls = Get-Content -Raw "$root\appels.txt"
    if ($p.ExitCode -ne $want) { throw "$mode : code $($p.ExitCode) au lieu de $want" }
    if ($alone -ne ($want -eq 0)) { throw "$mode : fermeture automatique = $alone" }
    # la commande arrive entiere au telephone, avec ses guillemets et ses barres
    $full = $calls.Contains("grep -v type=home | sed -n 's/.*Task{[^#]*#\([0-9]*\) .*/\1/p'); do am stack remove `$t; done; input keyevent HOME")
    if ($full -ne $closed) { throw "$mode : fermeture des ecrans = $full" }
    if ($calls.Contains(".SetupActivity") -ne $setup) { throw "$mode : ecran de configuration" }
}
