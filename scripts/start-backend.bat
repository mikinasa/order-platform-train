@echo off
chcp 65001 >nul
REM 一键启动后端三服务：System(7001) -> Demo(7002) -> Gateway(9999)
REM 注意顺序：System 启动后会将网关路由写入 Redis，最后启动 Gateway 可直接加载到路由。
set "JAVA=%JAVA_HOME%\bin\java.exe"
if not exist "%JAVA%" set "JAVA=C:\Program Files\Java\jdk-17\bin\java.exe"
if not defined MYSQL_PASSWORD set "MYSQL_PASSWORD=etoak"
set "JAVA_TMP=%~dp0..\_runtime\tmp"
if not exist "%JAVA_TMP%" mkdir "%JAVA_TMP%"
set "JVM_ARGS=-Dfile.encoding=UTF-8 -Djava.io.tmpdir=%JAVA_TMP% -Dspring.profiles.active=dev -DMYSQL_PASSWORD=%MYSQL_PASSWORD%"
set "CLOUD=%~dp0..\jeecg-boot\jeecg-server-cloud"

echo [1/3] 启动 jeecg-system (7001) ...
start "jeecg-system-7001" "%JAVA%" %JVM_ARGS% -jar "%CLOUD%\jeecg-system-cloud-start\target\jeecg-system-cloud-start-3.9.6.jar"
echo 等待 7001 就绪（最多 90 秒）...
for /l %%i in (1,1,45) do (
  timeout /t 2 /nobreak >nul
  netstat -ano | findstr ":7001 " | findstr "LISTENING" >nul && goto sys_ready
)
:sys_ready
timeout /t 3 /nobreak >nul

echo [2/3] 启动 jeecg-demo (7002) ...
start "jeecg-demo-7002" "%JAVA%" %JVM_ARGS% -jar "%CLOUD%\jeecg-demo-cloud-start\target\jeecg-demo-cloud-start-3.9.6.jar"
timeout /t 15 /nobreak >nul

echo [3/3] 启动 gateway (9999) ...
start "jeecg-gateway-9999" "%JAVA%" %JVM_ARGS% -jar "%CLOUD%\jeecg-cloud-gateway\target\jeecg-cloud-gateway-3.9.6.jar"

echo 已发起启动。验证接口：http://localhost:9999/sys/randomImage/123
pause
