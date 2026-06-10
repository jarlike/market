package cn.bugstack.log.model;

import lombok.Data;

@Data
public class AccessLogQuery {

    private String traceId;
    private String userId;
    private String path;
    private String routeId;
    private Integer statusCode;
    private Long startTime;
    private Long endTime;
    private Integer pageNo = 1;
    private Integer pageSize = 20;

    public int offset() {
        int safePageNo = pageNo == null || pageNo < 1 ? 1 : pageNo;
        int safePageSize = limit();
        return (safePageNo - 1) * safePageSize;
    }

    public int limit() {
        if (pageSize == null || pageSize < 1) {
            return 20;
        }
        return Math.min(pageSize, 100);
    }

}
