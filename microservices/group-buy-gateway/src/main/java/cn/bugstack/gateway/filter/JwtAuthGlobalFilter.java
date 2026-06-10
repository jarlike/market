package cn.bugstack.gateway.filter;

import cn.bugstack.gateway.config.GatewayAuthProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.annotation.Resource;
import java.nio.charset.StandardCharsets;

/**
 * Validates JWT at the gateway and passes user identity to downstream services.
 */
@Slf4j
@Component
public class JwtAuthGlobalFilter implements GlobalFilter, Ordered {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final String HEADER_USER_ID = "X-User-Id";
    private static final String HEADER_USER_NAME = "X-User-Name";
    public static final String ATTR_TOKEN_PRESENT = "gateway.auth.tokenPresent";
    public static final String ATTR_AUTH_STATUS = "gateway.auth.status";
    public static final String ATTR_USER_ID = "gateway.auth.userId";
    public static final String ATTR_USER_NAME = "gateway.auth.userName";

    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    @Resource
    private GatewayAuthProperties authProperties;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, org.springframework.cloud.gateway.filter.GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();
        boolean tokenPresent = StringUtils.hasText(getToken(request));
        exchange.getAttributes().put(ATTR_TOKEN_PRESENT, tokenPresent);

        if (!authProperties.isEnabled()) {
            exchange.getAttributes().put(ATTR_AUTH_STATUS, "DISABLED");
            return chain.filter(exchange);
        }
        if (HttpMethod.OPTIONS.equals(request.getMethod()) || isWhitePath(path)) {
            exchange.getAttributes().put(ATTR_AUTH_STATUS, tokenPresent ? "BYPASS" : "NONE");
            return chain.filter(exchange);
        }

        String token = getToken(request);
        if (!StringUtils.hasText(token)) {
            exchange.getAttributes().put(ATTR_AUTH_STATUS, "NONE");
            return unauthorized(exchange, "missing token");
        }

        Claims claims = parseClaims(token);
        if (claims == null) {
            exchange.getAttributes().put(ATTR_AUTH_STATUS, "INVALID");
            return unauthorized(exchange, "invalid token");
        }

        String userId = getClaimAsString(claims, "userId");
        String userName = getClaimAsString(claims, "username");
        if (!StringUtils.hasText(userName)) {
            userName = claims.getSubject();
        }
        if (!StringUtils.hasText(userId) || !StringUtils.hasText(userName)) {
            exchange.getAttributes().put(ATTR_AUTH_STATUS, "INVALID");
            return unauthorized(exchange, "invalid token");
        }
        final String forwardedUserId = userId;
        final String forwardedUserName = userName;
        exchange.getAttributes().put(ATTR_AUTH_STATUS, "VALID");
        exchange.getAttributes().put(ATTR_USER_ID, forwardedUserId);
        exchange.getAttributes().put(ATTR_USER_NAME, forwardedUserName);

        ServerHttpRequest newRequest = request.mutate()
                .headers(headers -> {
                    headers.remove(HEADER_USER_ID);
                    headers.remove(HEADER_USER_NAME);
                    headers.add(HEADER_USER_ID, forwardedUserId);
                    headers.add(HEADER_USER_NAME, forwardedUserName);
                })
                .build();

        return chain.filter(exchange.mutate().request(newRequest).build());
    }

    @Override
    public int getOrder() {
        return -100;
    }

    private boolean isWhitePath(String path) {
        for (String pattern : authProperties.getWhiteList()) {
            if (pathMatcher.match(pattern, path)) {
                return true;
            }
        }
        return false;
    }

    private String getToken(ServerHttpRequest request) {
        String authorization = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (!StringUtils.hasText(authorization)) {
            return "";
        }
        String token = authorization.trim();
        if (token.toLowerCase().startsWith(BEARER_PREFIX.toLowerCase())) {
            return token.substring(BEARER_PREFIX.length()).trim();
        }
        return token;
    }

    private Claims parseClaims(String token) {
        try {
            return Jwts.parser()
                    .setSigningKey(authProperties.getJwtSecret())
                    .parseClaimsJws(token)
                    .getBody();
        } catch (Exception e) {
            log.warn("JWT validation failed: {}", e.getMessage());
            return null;
        }
    }

    private String getClaimAsString(Claims claims, String key) {
        Object value = claims.get(key);
        return value == null ? "" : String.valueOf(value);
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange, String message) {
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] bytes = String.format("{\"code\":\"0001\",\"info\":\"%s\",\"data\":null}", message)
                .getBytes(StandardCharsets.UTF_8);
        return exchange.getResponse().writeWith(Mono.just(exchange.getResponse().bufferFactory().wrap(bytes)));
    }

}
