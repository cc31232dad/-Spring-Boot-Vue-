package com.agromall.seckill.application;

import com.agromall.common.exception.BusinessException;
import com.agromall.common.exception.ErrorCode;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class SeckillRedisReservation {

    private static final DefaultRedisScript<Long> RESERVE_SCRIPT = reserveScript();
    private static final DefaultRedisScript<Long> COMPENSATE_SCRIPT = compensateScript();
    private final StringRedisTemplate redis;
    private final String keyPrefix;

    public SeckillRedisReservation(StringRedisTemplate redis) {
        this(redis, "");
    }

    @Autowired
    public SeckillRedisReservation(StringRedisTemplate redis,
                                   @org.springframework.beans.factory.annotation.Value("${agromall.redis.key-prefix:}") String keyPrefix) {
        this.redis = redis;
        this.keyPrefix = keyPrefix;
    }

    private static DefaultRedisScript<Long> reserveScript() {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource("scripts/seckill_reserve.lua"));
        script.setResultType(Long.class);
        return script;
    }

    private static DefaultRedisScript<Long> compensateScript() {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource("scripts/seckill_compensate.lua"));
        script.setResultType(Long.class);
        return script;
    }

    public void warmStock(Long activityId, int stock) {
        redis.opsForValue().set(stockKey(activityId), Integer.toString(stock));
        redis.delete(buyersKey(activityId));
    }

    public void reserve(Long activityId, Long userId) {
        Long result = redis.execute(RESERVE_SCRIPT, List.of(stockKey(activityId), buyersKey(activityId)),
                userId.toString());
        if (result == null) {
            throw new BusinessException(ErrorCode.SECKILL_ORDER_FAILED);
        }
        switch (result.intValue()) {
            case 0 -> { }
            case 1 -> throw new BusinessException(ErrorCode.SECKILL_SOLD_OUT);
            case 2 -> throw new BusinessException(ErrorCode.SECKILL_ALREADY_BOUGHT);
            default -> throw new BusinessException(ErrorCode.SECKILL_ORDER_FAILED);
        }
    }

    public void compensate(Long activityId, Long userId) {
        redis.execute(COMPENSATE_SCRIPT, List.of(stockKey(activityId), buyersKey(activityId)), userId.toString());
    }

    public void releaseOrRestore(Long activityId, int stockWhenMissing) {
        redis.execute(new DefaultRedisScript<>("if redis.call('EXISTS',KEYS[1])==1 then return redis.call('INCR',KEYS[1]) else redis.call('SET',KEYS[1],ARGV[1]) return tonumber(ARGV[1]) end", Long.class),
                List.of(stockKey(activityId)), Integer.toString(stockWhenMissing));
    }

    public void undoCancellationRelease(Long activityId, int quantity) {
        redis.execute(new DefaultRedisScript<>("if redis.call('EXISTS',KEYS[1])==1 then return redis.call('DECRBY',KEYS[1],ARGV[1]) end return 0", Long.class),
                List.of(stockKey(activityId)), Integer.toString(quantity));
    }

    public void restoreStock(Long activityId, int stock) {
        redis.opsForValue().set(stockKey(activityId), Integer.toString(stock));
    }
    public void forgetFailedBuyer(Long activityId,Long userId) {
        redis.opsForSet().remove(buyersKey(activityId),userId.toString());
    }

    public void closeActivity(Long activityId) {
        redis.delete(stockKey(activityId));
    }

    public String stockKey(Long activityId) {
        return keyPrefix + "seckill:stock:" + activityId;
    }

    public String buyersKey(Long activityId) {
        return keyPrefix + "seckill:buyers:" + activityId;
    }
}
