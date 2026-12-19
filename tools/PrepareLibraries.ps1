# Prepare development-only dependencies from the user's installed pack. No changes to that pack.
param([Parameter(Mandatory=$true)][string]$Mods)
$ErrorActionPreference='Stop'
$out=Join-Path (Split-Path -Parent $PSScriptRoot) 'local-libs'
New-Item -ItemType Directory -Force $out | Out-Null
foreach($pattern in 'create-1.21.1-6.0.10.jar','createmoremachines-1.21.1-3.3.jar','appliedenergistics2-19.2.20.jar','guideme-21.1.22.jar','pipez-neoforge-*.jar','sophisticatedcore-*.jar','sophisticatedstorage-*.jar','Mekanism-1.21.1-*.jar','architectury-*.jar','geckolib-neoforge-*.jar') {
    $files=@(Get-ChildItem -LiteralPath $Mods -File | Where-Object {($_.Name -replace '^\[.*?\] ','') -like $pattern})
    if($files.Count -ne 1){throw "Need one matching local file for $pattern"}
    $dest=Join-Path $out ($files[0].Name -replace '^\[.*?\] ','')
    if(!(Test-Path -LiteralPath $dest)){ Copy-Item -LiteralPath $files[0].FullName -Destination $dest }
    if((Get-FileHash -LiteralPath $dest).Hash -ne (Get-FileHash -LiteralPath $files[0].FullName).Hash){throw "Changed dependency: $dest"}
}
$zip=[IO.Compression.ZipFile]::OpenRead((Join-Path $out 'create-1.21.1-6.0.10.jar'))
try {
    foreach($entry in $zip.Entries) {
        if($entry.FullName -notmatch '^META-INF/jarjar/[^/]+\.jar$'){continue}
        $target=Join-Path $out $entry.Name
        if(!(Test-Path -LiteralPath $target)){ [IO.Compression.ZipFileExtensions]::ExtractToFile($entry,$target) }
    }
} finally { $zip.Dispose() }
