package cn.bugstack.gateway.filter;

import cn.bugstack.gateway.model.AccessLogEvent;
import cn.bugstack.gateway.mq.KafkaAccessLogPublisher;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.annotation.Resource;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.UUID;

@Component
public class AccessLogGlobalFilter implements GlobalFilter, Ordered {

    @Resource
    private KafkaAccessLogPublisher accessLogPublisher;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        long start = System.currentTimeMillis();
        long requestTime = start;

        return chain.filter(exchange)
                .doFinally(signalType -> publish(exchange, requestTime, System.currentTimeMillis() - start));
    }

    @Override
    public int getOrder() {
        return 100;
    }

    private void publish(ServerWebExchange exchange, long requestTime, long costMs) {
        ServerHttpRequest request = exchange.getRequest();
        String traceId = getAttr(exchange, TraceIdGlobalFilter.TRACE_ID_ATTR, request.getHeaders().getFirst(TraceIdGlobalFilter.TRACE_ID_HEADER));
        if (!StringUtils.hasText(traceId)) {
            traceId = UUID.randomUUID().toString().replace("-", "");
        }

        HttpStatus statusCode = exchange.getResponse().getStatusCode();
        Integer rawStatusCode = statusCode == null ? null : statusCode.value();

        AccessLogEvent event = AccessLogEvent.builder()
                .logId(UUID.randomUUID().toString().replace("-", ""))
                .traceId(traceId)
                .requestTime(requestTime)
                .userId(getUserId(exchange, request))
                .userName(getUserName(exchange, request))
                .clientIp(getClientIp(request))
                .method(request.getMethodValue())
                .path(request.getURI().getPath())
                .queryString(request.getURI().getRawQuery())
                .routeId(getRouteId(exchange))
                .targetUri(getTargetUri(exchange))
                .tokenPresent(Boolean.TRUE.equals(exchange.getAttribute(JwtAuthGlobalFilter.ATTR_TOKEN_PRESENT)))
                .authStatus(getAttr(exchange, JwtAuthGlobalFilter.ATTR_AUTH_STATUS, "NONE"))
                .statusCode(rawStatusCode)
                .costMs(costMs)
                .userAgent(request.getHeaders().getFirst(HttpHeaders.USER_AGENT))
                .createTime(System.currentTimeMillis())
                .build();

        accessLogPublisher.publish(event);
    }

    private String getRouteId(ServerWebExchange exchange) {
        Object route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
        if (route == null) {
            return "";
        }
        try {
            return (String) route.getClass().getMethod("getId").invoke(route);
        } catch (Exception e) {
            return String.valueOf(route);
        }
    }

    private String getTargetUri(ServerWebExchange exchange) {
        URI requestUrl = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_REQUEST_URL_ATTR);
        return requestUrl == null ? "" : requestUrl.toString();
    }

    private String getUserId(ServerWebExchange exchange, ServerHttpRequest request) {
        String userId = getAttr(exchange, JwtAuthGlobalFilter.ATTR_USER_ID, "");
        return StringUtils.hasText(userId) ? userId : request.getHeaders().getFirst("X-User-Id");
    }

    private String getUserName(ServerWebExchange exchange, ServerHttpRequest request) {
        String userName = getAttr(exchange, JwtAuthGlobalFilter.ATTR_USER_NAME, "");
        return StringUtils.hasText(userName) ? userName : request.getHeaders().getFirst("X-User-Name");
    }

    private String getClientIp(ServerHttpRequest request) {
        String xForwardedFor = request.getHeaders().getFirst("X-Forwarded-For");
        if (StringUtils.hasText(xForwardedFor)) {
            return xForwardedFor.split(",")[0].trim();
        }
        String realIp = request.getHeaders().getFirst("X-Real-IP");
        if (StringUtils.hasText(realIp)) {
            return realIp;
        }
        InetSocketAddress remoteAddress = request.getRemoteAddress();
        return remoteAddress == null ? "" : remoteAddress.getAddress().getHostAddress();
    }

    @SuppressWarnings("unchecked")
    private String getAttr(ServerWebExchange exchange, String key, String defaultValue) {
        Object value = exchange.getAttribute(key);
        if (value == null) {
            return defaultValue;
        }
        String text = String.valueOf(value);
        return StringUtils.hasText(text) ? text : defaultValue;
    }

}
