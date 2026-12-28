@echo off
chcp 65001 >nul
REM ===== 本机已验证的中间件路径（换机器时按实际情况调整） =====
set "REDIS_HOME=C:\Program Files\Redis"
set "ERLANG_HOME=C:\Program Files\Erlang OTP"
set "RABBITMQ_SBIN=%~dp0..\_runtime\rabbitmq\rabbitmq_server-3.13.7\sbin"
set "RABBITMQ_BASE=%~dp0..\_runtime\rabbitmq\data"
set "NACOS_HOME=%~dp0..\_runtime\nacos3"
set "NACOS_JAR=%~dp0..\jeecg-boot\jeecg-server-cloud\jeecg-cloud-nacos\target\jeecg-cloud-nacos-3.9.6.jar"
set "XXLJOB_JAR=%~dp0..\jeecg-boot\jeecg-server-cloud\jeecg-visual\jeecg-cloud-xxljob\target\jeecg-cloud-xxljob-3.9.6.jar"
set "JAVA_HOME=C:\Program Files\Java\jdk-17"
if not defined MYSQL_PASSWORD set "MYSQL_PASSWORD=etoak"
REM =========================================================

echo [1/4] 检查 Redis (6379) ...
netstat -ano | findstr ":6379 " | findstr "LISTENING" >nul
if errorlevel 1 if exist "%REDIS_HOME%\redis-server.exe" start "Redis" "%REDIS_HOME%\redis-server.exe" "%REDIS_HOME%\redis.windows.conf"

echo [2/4] 启动 RabbitMQ (5672) ...
netstat -ano | findstr ":5672 " | findstr "LISTENING" >nul
if errorlevel 1 start "RabbitMQ" cmd /c "set ERLANG_HOME=%ERLANG_HOME%&& set RABBITMQ_BASE=%RABBITMQ_BASE%&& "%RABBITMQ_SBIN%\rabbitmq-server.bat""

echo [3/4] 启动 Nacos 3.2.2 (API 8848 / 控制台 18080) ...
netstat -ano | findstr ":8848 " | findstr "LISTENING" >nul
if errorlevel 1 start "Nacos3.2.2" cmd /c "cd /d "%NACOS_HOME%" && "%JAVA_HOME%\bin\java.exe" -Dfile.encoding=UTF-8 -Dnacos.home="%NACOS_HOME%" -jar "%NACOS_JAR%" --db.url.0="jdbc:mysql://127.0.0.1:3306/nacos?characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true" --db.user=root --db.password=%MYSQL_PASSWORD%"

echo [4/4] 启动 xxl-job-admin (9080) ...
netstat -ano | findstr ":9080 " | findstr "LISTENING" >nul
if errorlevel 1 if exist "%XXLJOB_JAR%" start "xxl-job-admin" "%JAVA_HOME%\bin\java.exe" -Dfile.encoding=UTF-8 -jar "%XXLJOB_JAR%" --spring.datasource.password=%MYSQL_PASSWORD%

echo 已检查并发起启动（已在运行的端口会自动跳过）。首次使用请先导入 Nacos 库表与配置。
