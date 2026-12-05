param([ValidateSet('install','verify','backup','restore')][string]$Mode,
      [Parameter(Mandatory=$true)][string]$NetworkRoot,[string]$Archive)
$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$root=[IO.Path]::GetFullPath($NetworkRoot)
$bundle=$PSScriptRoot
function EnsureParent($path) { [IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($path)) | Out-Null }
function WriteNew($path,$value) {
    if (!(Test-Path -LiteralPath $path)) { EnsureParent $path; [IO.File]::WriteAllText($path,$value) }
}
function IdOf($path,$service) {
    $z=[IO.Compression.ZipFile]::OpenRead($path)
    try {
        $names=if ($service -eq 'Velocity') { @('velocity-plugin.json') } else { @('plugin.yml','paper-plugin.yml') }
        foreach ($n in $names) {
            $entry=$z.GetEntry($n)
            if (!$entry) { continue }
            $reader=New-Object IO.StreamReader($entry.Open())
            try { $desc=$reader.ReadToEnd() } finally { $reader.Dispose() }
            if ($service -eq 'Velocity') { return ($desc | ConvertFrom-Json).id }
            if ($desc -match '(?m)^name:\s*["'']?([A-Za-z0-9_.-]+)') { return $Matches[1] }
        }
    } finally { $z.Dispose() }
}
if ($Mode -eq 'backup' -or $Mode -eq 'restore') {
    if (!$Archive) { throw 'Supply the full path of a backup ZIP outside the network directory.' }
    $zip=[IO.Path]::GetFullPath($Archive)
    if ($zip.StartsWith($root.TrimEnd('\')+'\',[StringComparison]::OrdinalIgnoreCase)) { throw 'Use an archive outside the network.' }
    if ($Mode -eq 'backup') {
        if (Test-Path -LiteralPath $zip) { throw 'Backup destination already exists.' }
        $tmp="$zip.$([guid]::NewGuid()).partial"
        try { [IO.Compression.ZipFile]::CreateFromDirectory($root,$tmp); [IO.File]::Move($tmp,$zip) }
        finally { if (Test-Path -LiteralPath $tmp) { Remove-Item -LiteralPath $tmp } }
    } else {
        if (Test-Path -LiteralPath $root) { throw 'Restore to a new directory.' }
        [IO.Compression.ZipFile]::ExtractToDirectory($zip,$root)
    }
    exit 0
}
$manifest=Get-Content -Raw -LiteralPath "$bundle/manifest.json" | ConvertFrom-Json
foreach($item in $manifest) {
    $file=Join-Path $bundle $item.path
    if ((Get-FileHash -LiteralPath $file -Algorithm SHA256).Hash -ne $item.sha256) { throw "USB checksum mismatch: $file" }
}
# Only initialize forwarding on a fresh install. Never rotate an existing network's secret.
$marker=Join-Path $root '.polder-usb-network'
$fresh=(Test-Path -LiteralPath $marker) -or !(Test-Path -LiteralPath $root) -or
       (@(Get-ChildItem -LiteralPath $root -Force -ErrorAction SilentlyContinue).Count -eq 0)
if($Mode -eq 'install' -and $fresh) {
    WriteNew $marker 'PolderSMP network'
    $secretFile=Join-Path $root 'Velocity/forwarding.secret'
    if (!(Test-Path -LiteralPath $secretFile)) {
        $rng=[Security.Cryptography.RandomNumberGenerator]::Create()
        $bytes=New-Object byte[] 32
        try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
        WriteNew $secretFile ([Convert]::ToBase64String($bytes))
    }
    $secret=[IO.File]::ReadAllText($secretFile).Trim()
    if (!$secret) { throw 'Empty forwarding secret' }
    WriteNew (Join-Path $root 'Velocity/velocity.toml') @'
config-version = "2.7"
bind = "0.0.0.0:25565"
motd = "<aqua>PolderSMP</aqua>"
online-mode = true
player-info-forwarding-mode = "modern"
forwarding-secret-file = "forwarding.secret"
[servers]
lobby = "127.0.0.1:25566"
smp = "127.0.0.1:25567"
try = ["lobby"]
'@
    foreach($service in @('Lobby','SMP')) {
        $port=if($service -eq 'Lobby'){25566}else{25567}
        WriteNew (Join-Path $root "$service/server.properties") "server-ip=127.0.0.1`nserver-port=$port`nonline-mode=false`nenforce-secure-profile=false`n"
        WriteNew (Join-Path $root "$service/config/paper-global.yml") "proxies:`n  velocity:`n    enabled: true`n    online-mode: true`n    secret: '$secret'`n"
    }
}
$rows=@($manifest | Where-Object { $_.path -like 'payload/*' })
foreach ($item in $rows) {
    $service=$item.service
    $dir=Join-Path $root "$service/plugins"
    $dest=Join-Path $dir ([IO.Path]::GetFileName($item.path))
    $matchesId=@()
    if(Test-Path -LiteralPath $dir) {
        $matchesId=@(Get-ChildItem -LiteralPath $dir -Filter *.jar -File | Where-Object { (IdOf $_.FullName $service) -eq $item.plugin })
    }
    if($matchesId.Count -gt 1) { throw "Duplicate $($item.plugin) in $dir" }
    if($matchesId.Count -eq 1) {
        $hash=(Get-FileHash -LiteralPath $matchesId[0].FullName).Hash
        if($hash -ne $item.sha256) { Write-Warning "Preserved existing $($item.plugin) build. Compare before upgrading." }
        continue
    }
    if($Mode -eq 'verify') { throw "Missing $($item.plugin) on $service" }
    if(Test-Path -LiteralPath $dest) { throw "Unrelated JAR occupies $dest" }
    EnsureParent $dest
    $tmp="$dest.$([guid]::NewGuid()).tmp"
    try { [IO.File]::Copy((Join-Path $bundle $item.path),$tmp); [IO.File]::Move($tmp,$dest) }
    finally { if(Test-Path -LiteralPath $tmp) { Remove-Item -LiteralPath $tmp } }
}
if($Mode -eq 'install') {
    Write-Output 'Plugin installation complete. Existing settings and plugin builds were preserved.'
} else {
    Write-Output 'USB checksums and plugin placement verified. Start the three services for runtime checks.'
}
