package cn.bugstack.log.dao;

import cn.bugstack.log.model.AccessLogQuery;
import cn.bugstack.log.model.GatewayAccessLog;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface GatewayAccessLogDao {

    void insertIgnore(GatewayAccessLog accessLog);

    GatewayAccessLog queryByTraceId(@Param("traceId") String traceId);

    List<GatewayAccessLog> latest(@Param("limit") int limit);

    long count(AccessLogQuery query);

    List<GatewayAccessLog> page(AccessLogQuery query);

}
