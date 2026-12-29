@echo off
chcp 65001 >nul
set /p MYSQL_PWD="请输入本机 MySQL root 密码: "

echo 正在初始化单库 orderplatform（JeecgBoot 系统表 + xxl-job 调度表 + 实训业务表）...
mysql -h 127.0.0.1 -P 3306 -u root -p%MYSQL_PWD% --default-character-set=utf8mb4 < "%~dp0..\sql\init.sql"
if errorlevel 1 goto :fail

echo 正在导入实训业务表（ord_*）...
mysql -h 127.0.0.1 -P 3306 -u root -p%MYSQL_PWD% --default-character-set=utf8mb4 < "%~dp0..\sql\order-tables.sql"
if errorlevel 1 goto :fail

echo 正在导入 Flowable 8 审批流表（ACT_*）...
mysql -h 127.0.0.1 -P 3306 -u root -p%MYSQL_PWD% --default-character-set=utf8mb4 < "%~dp0..\sql\flowable-schema.sql"
if errorlevel 1 goto :fail

echo 数据库初始化完成！
pause
exit /b 0

:fail
echo 初始化失败：请检查密码是否正确，以及 mysql 命令是否在 PATH 中
pause
exit /b 1
