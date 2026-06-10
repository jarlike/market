package cn.bugstack.log.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class GatewayAccessLog {

    private Long id;
    private String logId;
    private String traceId;
    private Long requestTime;
    private String userId;
    private String userName;
    private String clientIp;
    private String method;
    private String path;
    private String queryString;
    private String routeId;
    private String targetUri;
    private Boolean tokenPresent;
    private String authStatus;
    private Integer statusCode;
    private Long costMs;
    private String userAgent;
    private String requestBodyDigest;
    private Long createTime;

}
