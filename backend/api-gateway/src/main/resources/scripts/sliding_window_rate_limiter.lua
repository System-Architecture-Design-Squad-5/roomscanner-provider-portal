-- Sliding-window log: at most `limit` accepted requests in any `window` milliseconds.
-- KEYS[1] = request_rate_limiter.{<key>}
-- ARGV: now (ms), window (ms), limit, unique member
-- Returns: { allowed (1/0), remaining, retryAfterMs }
local key = KEYS[1]
local now = tonumber(ARGV[1])
local window = tonumber(ARGV[2])
local limit = tonumber(ARGV[3])

redis.call('ZREMRANGEBYSCORE', key, '-inf', now - window)
local count = redis.call('ZCARD', key)

if count < limit then
  redis.call('ZADD', key, now, ARGV[4])
  redis.call('PEXPIRE', key, window)
  return { 1, limit - count - 1, 0 }
end

local oldest = redis.call('ZRANGE', key, 0, 0, 'WITHSCORES')
local retryAfter = window
if oldest[2] then
  retryAfter = tonumber(oldest[2]) + window - now
end
return { 0, 0, retryAfter }
