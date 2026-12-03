$ErrorActionPreference = 'Stop'
$taskPython = (Get-Command python -ErrorAction Stop).Source
& $taskPython (Join-Path $PSScriptRoot 'local.py') start @args
if ($LASTEXITCODE -ne 0) { throw 'Backend startup failed; inspect .local logs.' }
