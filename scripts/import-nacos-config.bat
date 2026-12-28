@echo off
chcp 65001 >nul
REM 将仓库 DEFAULT_GROUP 下的 4 个配置导入本地 Nacos 3.x（需已启动，API 端口 8848）
set "CFG_DIR=%~dp0..\jeecg-boot\jeecg-server-cloud\jeecg-cloud-nacos\docs\DEFAULT_GROUP"
set "NACOS_API=http://127.0.0.1:8848/nacos/v3/admin/cs/config"
set "CT=Content-Type: application/x-www-form-urlencoded; charset=UTF-8"

echo 导入 jeecg.yaml ...
curl -s -H "%CT%" -X POST "%NACOS_API%" --data-urlencode "dataId=jeecg.yaml" --data-urlencode "groupName=DEFAULT_GROUP" --data-urlencode "type=yaml" --data-urlencode "content@%CFG_DIR%\jeecg.yaml"
echo.
echo 导入 jeecg-dev.yaml ...
curl -s -H "%CT%" -X POST "%NACOS_API%" --data-urlencode "dataId=jeecg-dev.yaml" --data-urlencode "groupName=DEFAULT_GROUP" --data-urlencode "type=yaml" --data-urlencode "content@%CFG_DIR%\jeecg-dev.yaml"
echo.
echo 导入 jeecg-gateway.yaml ...
curl -s -H "%CT%" -X POST "%NACOS_API%" --data-urlencode "dataId=jeecg-gateway.yaml" --data-urlencode "groupName=DEFAULT_GROUP" --data-urlencode "type=yaml" --data-urlencode "content@%CFG_DIR%\jeecg-gateway.yaml"
echo.
echo 导入 jeecg-gateway-router.json ...
curl -s -H "%CT%" -X POST "%NACOS_API%" --data-urlencode "dataId=jeecg-gateway-router.json" --data-urlencode "groupName=DEFAULT_GROUP" --data-urlencode "type=json" --data-urlencode "content@%CFG_DIR%\jeecg-gateway-router.json"
echo.
echo 导入完成。控制台地址：http://localhost:18080（配置管理 - 配置列表）
pause
