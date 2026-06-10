package cn.bugstack.infrastructure.adapter.repository;

import cn.bugstack.infrastructure.redis.IRedisService;

import javax.annotation.Resource;
import java.util.function.Supplier;

/**
 * @author Fuzhengwei bugstack.cn @小傅哥
 * @description 仓储抽象类。原 DCC 缓存开关(cacheSwitch)已移除，缓存逻辑恒定开启（等价于原默认值）。
 */
public abstract class AbstractRepository {

    @Resource
    protected IRedisService redisService;

    /**
     * 通用缓存处理：优先从缓存获取，未命中则查库并回填缓存。
     */
    protected <T> T getFromCacheOrDb(String cacheKey, Supplier<T> dbFallback) {
        T cacheResult = redisService.getValue(cacheKey);
        if (null != cacheResult) {
            return cacheResult;
        }
        T dbResult = dbFallback.get();
        if (null == dbResult) {
            return null;
        }
        redisService.setValue(cacheKey, dbResult);
        return dbResult;
    }

    /**
     * 通用缓存处理（带过期时间）。
     */
    protected <T> T getFromCacheOrDb(String cacheKey, Supplier<T> dbFallback, long expired) {
        T cacheResult = redisService.getValue(cacheKey);
        if (null != cacheResult) {
            return cacheResult;
        }
        T dbResult = dbFallback.get();
        if (null == dbResult) {
            return null;
        }
        redisService.setValue(cacheKey, dbResult, expired);
        return dbResult;
    }

}
