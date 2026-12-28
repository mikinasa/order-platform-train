package org.jeecg.config.firewall.SqlInjection.impl;

import lombok.extern.slf4j.Slf4j;
import org.jeecg.common.exception.JeecgSqlInjectionException;
import org.jeecg.common.util.oConvertUtils;
import org.jeecg.config.JeecgBaseConfig;
import org.jeecg.config.firewall.SqlInjection.IDictTableWhiteListHandler;
import org.jeecg.modules.system.service.ISysTableWhiteListService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.net.URLDecoder;
import java.util.*;

/**
 * 字典表查询白名单校验（教学精简版）。
 * 移除 minidao SQL 解析依赖，基于 sys_table_white_list 表校验表名与字段，
 * dev 模式下自动补充白名单，prod 模式拒绝未授权字段。
 */
@Slf4j
@Component("dictTableWhiteListHandlerImpl")
public class DictTableWhiteListHandlerImpl implements IDictTableWhiteListHandler {

    private static final String LOW_CODE_MODE_DEV = "dev";

    private final Map<String, String> whiteTablesRuleMap = new HashMap<>();

    @Autowired
    private ISysTableWhiteListService sysTableWhiteListService;

    @Autowired
    private JeecgBaseConfig jeecgBaseConfig;

    private void init() {
        if (whiteTablesRuleMap.isEmpty()) {
            whiteTablesRuleMap.putAll(sysTableWhiteListService.getAllConfigMap());
        }
    }

    @Override
    public boolean isPassBySql(String sql) {
        if (oConvertUtils.isEmpty(sql)) {
            return true;
        }
        String lower = sql.toLowerCase();
        if (lower.contains(";") || lower.contains("--")) {
            throwException();
        }
        return true;
    }

    @Override
    public boolean isPassByDict(String dictCodeString) {
        if (oConvertUtils.isEmpty(dictCodeString)) {
            return true;
        }
        try {
            dictCodeString = URLDecoder.decode(dictCodeString, "UTF-8");
        } catch (Exception e) {
            log.warn(e.getMessage());
        }
        String[] arr = dictCodeString.trim().split(",");
        String tableName = getTableName(arr[0]);
        String[] fields = Arrays.copyOfRange(arr, 1, arr.length);
        return isPassByDict(tableName, fields);
    }

    @Override
    public boolean isPassByDict(String tableName, String... fields) {
        if (tableName != null && "null".equalsIgnoreCase(tableName.trim())) {
            return false;
        }
        if (oConvertUtils.isEmpty(tableName)) {
            return true;
        }
        if (fields == null || fields.length == 0) {
            fields = new String[]{"*"};
        }
        Set<String> queryFields = new HashSet<>();
        for (String field : fields) {
            if (!oConvertUtils.isEmpty(field)) {
                queryFields.add(field.trim());
            }
        }
        return checkWhiteList(tableName, queryFields);
    }

    private boolean checkWhiteList(String tableName, Set<String> queryFields) {
        init();
        if (oConvertUtils.isEmpty(tableName)) {
            log.error("白名单校验：表名为空");
            throwException();
        }
        String name = tableName.toLowerCase().replaceAll("[\\s()`]", "");
        String allowFieldStr = whiteTablesRuleMap.get(name);
        if (oConvertUtils.isEmpty(allowFieldStr)) {
            if (isDev()) {
                autoAddWhiteList(name, String.join(",", queryFields));
                allowFieldStr = whiteTablesRuleMap.get(name);
            } else {
                log.error("白名单校验：表\"{}\"未通过校验", name);
                throwException();
            }
        }
        Set<String> allowFields = new HashSet<>(Arrays.asList(allowFieldStr.toLowerCase().split(",")));
        if (allowFields.contains("*")) {
            return true;
        }
        Set<String> waitMergerFields = new HashSet<>();
        for (String field : queryFields) {
            String lowerField = field.toLowerCase();
            if (!allowFields.contains(lowerField)) {
                if (isDev()) {
                    waitMergerFields.add(lowerField);
                } else {
                    log.error("白名单校验：字段 {} 不在 {} 范围内，拒绝访问！", lowerField, allowFields);
                    throwException();
                }
            }
        }
        if (!waitMergerFields.isEmpty()) {
            autoAddWhiteList(name, String.join(",", waitMergerFields));
        }
        return true;
    }

    private void autoAddWhiteList(String tableName, String allowFieldStr) {
        try {
            whiteTablesRuleMap.put(tableName, sysTableWhiteListService.autoAdd(tableName, allowFieldStr).getFieldName());
            log.warn("表\"{}\"未通过校验，dev 模式已自动添加白名单，字段：{}", tableName, allowFieldStr);
        } catch (Exception e) {
            log.error("自动添加白名单失败：{}", e.getMessage(), e);
            throwException();
        }
    }

    private boolean isDev() {
        return jeecgBaseConfig.getFirewall() != null
                && LOW_CODE_MODE_DEV.equals(jeecgBaseConfig.getFirewall().getLowCodeMode());
    }

    private String getTableName(String str) {
        String tableName = str.split("\\s+(?i)where\\s+")[0].trim();
        if (tableName.contains(".")) {
            tableName = tableName.substring(tableName.indexOf(".") + 1).trim();
        }
        if (tableName.contains(" ")) {
            tableName = tableName.substring(0, tableName.indexOf(" ")).trim();
        }
        return tableName.replaceAll("\\s+|\\(|\\)|`", "");
    }

    private void throwException() {
        log.error(getErrorMsg());
        throw new JeecgSqlInjectionException(getErrorMsg());
    }

    @Override
    public boolean clear() {
        whiteTablesRuleMap.clear();
        return true;
    }

    @Override
    public String getErrorMsg() {
        return "白名单校验未通过！";
    }
}
