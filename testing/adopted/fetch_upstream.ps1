# Fetch the adopted upstream app at the pinned commit into adopted/upstream (gitignored).
# Upstream has no LICENSE file -> we do not redistribute its code; each lab machine fetches its own copy.
$ErrorActionPreference = "Stop"
$here = $PSScriptRoot
$dest = Join-Path $here "upstream"
$pin = "2b708ddf1074192f5db056895cb1e3c055a546a9"
if (Test-Path $dest) {
    $head = (git -C $dest rev-parse HEAD).Trim()
    if ($head -eq $pin) { Write-Host "upstream already at pinned commit $pin"; exit 0 }
    throw "adopted/upstream exists at $head, expected $pin - remove it and re-run"
}
git clone -q https://github.com/callicoder/spring-boot-websocket-chat-demo.git $dest
git -C $dest checkout -q $pin
$head = (git -C $dest rev-parse HEAD).Trim()
if ($head -ne $pin) { throw "commit mismatch: $head != $pin" }
Write-Host "upstream fetched at pinned commit $pin -> $dest"
Write-Host "Next: & `"$here\apply_patch.ps1`""
