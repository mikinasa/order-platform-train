package org.jeecg.modules.order.support;

import org.jeecg.common.api.vo.Result;
import org.jeecg.common.exception.JeecgBootException;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = {
        org.jeecg.modules.order.controller.OrdOrderController.class,
        org.jeecg.modules.order.controller.OrdProductController.class,
        org.jeecg.modules.order.controller.OrdStockLogController.class,
        org.jeecg.modules.order.controller.OrdReconcileController.class,
        org.jeecg.modules.order.controller.OrdMessageController.class
})
public class OrderExceptionAdvice {

    @ExceptionHandler(JeecgBootException.class)
    public Result<?> handle(JeecgBootException e) {
        String traceId = MDC.get("traceId");
        String message = traceId == null ? e.getMessage() : e.getMessage() + " (traceId=" + traceId + ")";
        return Result.error(e.getErrCode(), message);
    }
}