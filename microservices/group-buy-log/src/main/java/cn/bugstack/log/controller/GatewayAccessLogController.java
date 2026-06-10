package cn.bugstack.log.controller;

import cn.bugstack.log.model.AccessLogQuery;
import cn.bugstack.log.model.GatewayAccessLog;
import cn.bugstack.log.model.PageResult;
import cn.bugstack.log.model.Response;
import cn.bugstack.log.service.GatewayAccessLogService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import java.util.List;

@RestController
@RequestMapping("/api/v1/log/access")
public class GatewayAccessLogController {

    @Resource
    private GatewayAccessLogService gatewayAccessLogService;

    @GetMapping("/query_by_trace_id")
    public Response<GatewayAccessLog> queryByTraceId(@RequestParam String traceId) {
        return Response.ok(gatewayAccessLogService.queryByTraceId(traceId));
    }

    @GetMapping("/latest")
    public Response<List<GatewayAccessLog>> latest(@RequestParam(defaultValue = "20") int limit) {
        return Response.ok(gatewayAccessLogService.latest(limit));
    }

    @GetMapping("/page")
    public Response<PageResult<GatewayAccessLog>> page(AccessLogQuery query) {
        return Response.ok(gatewayAccessLogService.page(query));
    }

    @GetMapping("/health")
    public Response<String> health() {
        return Response.ok("ok");
    }

}
