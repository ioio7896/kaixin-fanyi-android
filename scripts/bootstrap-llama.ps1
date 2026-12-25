$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$checkout = Join-Path $root 'third_party/llama.cpp'
$commit = 'bb4caa7540188872173c44d161602d9271386413'
$patch = Join-Path $PSScriptRoot 'hymt-stq.patch'
if (Test-Path "$checkout/ggml/src/ggml-cpu/hymt-stq.h") {
    Write-Output 'Using bundled Hy-MT2 STQ engine'
    return
}
if (!(Test-Path $checkout)) {
    git init -q $checkout
    if ($LASTEXITCODE) {throw 'Cannot initialize llama.cpp'}
    git -C $checkout fetch --depth 1 https://github.com/ggml-org/llama.cpp.git $commit
    if ($LASTEXITCODE) {throw 'Cannot fetch pinned llama.cpp'}
    git -C $checkout checkout --detach FETCH_HEAD
    if ($LASTEXITCODE) {throw 'Cannot check out pinned llama.cpp'}
}
if ((git -C $checkout rev-parse HEAD) -ne $commit) {throw 'Unexpected engine revision. Keep the existing tree intact and use the bundled sources.'}
git -C $checkout apply --check $patch
if ($LASTEXITCODE) {throw 'Engine patch conflict'}
git -C $checkout apply $patch
if ($LASTEXITCODE) {throw 'Cannot apply STQ support'}
