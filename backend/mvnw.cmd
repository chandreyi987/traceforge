@echo off
setlocal
set MVN_VERSION=3.10.3
set MVN_HOME=%~dp0.mvn\wrapper\dists\apache-maven-%MVN_VERSION%
if not exist "%MVN_HOME%\bin\mvn.cmd" (
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$ProgressPreference='SilentlyContinue'; $base=Join-Path '%~dp0' '.mvn\wrapper\dists'; New-Item -ItemType Directory -Force $base | Out-Null; $zip=Join-Path $env:TEMP 'apache-maven-%MVN_VERSION%.zip'; Invoke-WebRequest 'https://archive.apache.org/dist/maven/maven-3/%MVN_VERSION%/binaries/apache-maven-%MVN_VERSION%-bin.zip' -OutFile $zip; tar -xf $zip -C $base"
  if errorlevel 1 exit /b 1
)
call "%MVN_HOME%\bin\mvn.cmd" -Dmaven.repo.local="%~dp0.m2repo" %*
