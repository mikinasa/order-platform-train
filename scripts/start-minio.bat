@echo off
chcp 65001 >nul
setlocal
set MINIO_EXE=%~dp0..\_runtime\bin\minio.exe
set MINIO_DATA=%~dp0..\_runtime\minio-data
set MINIO_ROOT_USER=minioadmin
set MINIO_ROOT_PASSWORD=minioadmin123
if not exist "%~dp0..\_runtime\bin" mkdir "%~dp0..\_runtime\bin"
if not exist "%MINIO_EXE%" (
  echo Downloading MinIO AGPLv3 community binary ...
  curl -L -o "%MINIO_EXE%" "https://gh-proxy.com/https://github.com/minio/minio/releases/download/RELEASE.2025-04-22T22-12-26Z/minio.windows-amd64.RELEASE.2025-04-22T22-12-26Z.exe"
)
if not exist "%MINIO_DATA%" mkdir "%MINIO_DATA%"
"%MINIO_EXE%" server "%MINIO_DATA%" --address ":9000" --console-address ":9001"
