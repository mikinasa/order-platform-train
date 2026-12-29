package org.jeecg.modules.order.support;

import lombok.RequiredArgsConstructor;
import org.jeecg.modules.order.entity.OrdAuditLog;
import org.jeecg.modules.order.mapper.OrdAuditLogMapper;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.UUID;

/** 业务审计记录：落 ord_audit_log，敏感字段（手机号/地址）写前脱敏 */
@Service
@RequiredArgsConstructor
public class OrderAuditService {

    private final OrdAuditLogMapper auditLogMapper;

    public void record(String bizType, String bizNo, String operator, String detail) {
        OrdAuditLog log = new OrdAuditLog();
        log.setId(UUID.randomUUID().toString().replace("-", ""));
        log.setBizType(bizType);
        log.setBizNo(bizNo);
        log.setOperator(operator == null || operator.isBlank() ? "system" : operator);
        log.setDetail(mask(detail));
        log.setTraceId(MDC.get("traceId"));
        log.setCreateTime(new Date());
        auditLogMapper.insert(log);
    }

    public static String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) return phone;
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    public static String maskAddress(String address) {
        if (address == null || address.length() <= 6) return address;
        return address.substring(0, 6) + "****";
    }

    private String mask(String detail) {
        if (detail == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("1[3-9]\\d{9}").matcher(detail);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(sb, m.group().substring(0, 3) + "****" + m.group().substring(7));
        }
        m.appendTail(sb);
        return sb.toString().length() > 500 ? sb.substring(0, 500) : sb.toString();
    }
}
