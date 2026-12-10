package com.notifyhub.ratelimit;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * Token bucket rate limiter. Each key (one per tenant) has a bucket that holds up to `capacity`
 * tokens and refills at `refillPerSecond`. Every request takes one token.
 *
 * The whole check-and-take runs as one Lua script inside Redis, so it is atomic: two requests
 * arriving at the same moment can never both take the last token.
 *
 * If Redis is unavailable the limiter fails open (allows the request) so a Redis outage does not
 * take the whole API down.
 */
@Component
public class RedisTokenBucket {

    private static final Logger log = LoggerFactory.getLogger(RedisTokenBucket.class);

    private static final String LUA = """
            local capacity = tonumber(ARGV[1])
            local refill = tonumber(ARGV[2])
            local now = tonumber(ARGV[3])
            local requested = tonumber(ARGV[4])
            local data = redis.call('HMGET', KEYS[1], 'tokens', 'ts')
            local tokens = tonumber(data[1])
            local ts = tonumber(data[2])
            if tokens == nil then
              tokens = capacity
              ts = now
            end
            local elapsed = math.max(0, now - ts)
            tokens = math.min(capacity, tokens + (elapsed / 1000.0) * refill)
            local allowed = 0
            if tokens >= requested then
              tokens = tokens - requested
              allowed = 1
            end
            redis.call('HSET', KEYS[1], 'tokens', tostring(tokens), 'ts', tostring(now))
            redis.call('PEXPIRE', KEYS[1], math.ceil(capacity / refill * 1000) + 1000)
            local retryAfterMs = 0
            if allowed == 0 then
              retryAfterMs = math.ceil((requested - tokens) / refill * 1000)
            end
            return {allowed, retryAfterMs}
            """;

    private final StringRedisTemplate redis;
    private final DefaultRedisScript<List> script = new DefaultRedisScript<>(LUA, List.class);

    public RedisTokenBucket(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public Result tryConsume(String key, int capacity, double refillPerSecond) {
        if (capacity < 1 || refillPerSecond <= 0) {
            throw new IllegalArgumentException("capacity must be >= 1 and refillPerSecond must be > 0");
        }
        try {
            List<?> reply = redis.execute(script, List.of(key),
                    String.valueOf(capacity),
                    String.valueOf(refillPerSecond),
                    String.valueOf(System.currentTimeMillis()),
                    "1");
            if (reply == null || reply.size() < 2) {
                return Result.allow();
            }
            boolean allowed = ((Number) reply.get(0)).longValue() == 1L;
            long retryAfterMillis = ((Number) reply.get(1)).longValue();
            return new Result(allowed, retryAfterMillis);
        } catch (Exception e) {
            log.warn("Rate limiter unavailable, allowing the request: {}", e.getMessage());
            return Result.allow();
        }
    }

    public record Result(boolean allowed, long retryAfterMillis) {
        static Result allow() {
            return new Result(true, 0);
        }
    }
}
