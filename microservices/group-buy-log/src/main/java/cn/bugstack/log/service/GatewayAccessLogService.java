package cn.bugstack.log.service;

import cn.bugstack.log.dao.GatewayAccessLogDao;
import cn.bugstack.log.model.AccessLogQuery;
import cn.bugstack.log.model.GatewayAccessLog;
import cn.bugstack.log.model.PageResult;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.List;

@Service
public class GatewayAccessLogService {

    @Resource
    private GatewayAccessLogDao gatewayAccessLogDao;

    public void save(GatewayAccessLog accessLog) {
        if (accessLog.getCreateTime() == null) {
            accessLog.setCreateTime(System.currentTimeMillis());
        }
        gatewayAccessLogDao.insertIgnore(accessLog);
    }

    public GatewayAccessLog queryByTraceId(String traceId) {
        return gatewayAccessLogDao.queryByTraceId(traceId);
    }

    public List<GatewayAccessLog> latest(int limit) {
        int safeLimit = limit < 1 ? 20 : Math.min(limit, 100);
        return gatewayAccessLogDao.latest(safeLimit);
    }

    public PageResult<GatewayAccessLog> page(AccessLogQuery query) {
        long total = gatewayAccessLogDao.count(query);
        List<GatewayAccessLog> records = gatewayAccessLogDao.page(query);
        return PageResult.<GatewayAccessLog>builder()
                .pageNo(query.getPageNo())
                .pageSize(query.limit())
                .total(total)
                .records(records)
                .build();
    }

}
