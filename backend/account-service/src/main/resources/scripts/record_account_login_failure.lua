-- KEYS: failure window, lock. ARGV: event ID, window ms, threshold, lock ms.
if redis.call('EXISTS', KEYS[2]) == 1 then
    return 1
end

-- Use Redis time so instance clock differences cannot split the shared window.
local time = redis.call('TIME')
local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)
redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', now - tonumber(ARGV[2]))
redis.call('ZADD', KEYS[1], now, ARGV[1])

if redis.call('ZCARD', KEYS[1]) >= tonumber(ARGV[3]) then
    redis.call('SET', KEYS[2], '1', 'PX', ARGV[4])
    redis.call('DEL', KEYS[1])
    return 1
end

redis.call('PEXPIRE', KEYS[1], ARGV[2])
return 0
