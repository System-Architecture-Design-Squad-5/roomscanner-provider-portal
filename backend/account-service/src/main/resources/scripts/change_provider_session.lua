-- Compare the exact stored snapshot so only one rotate/logout can win.
-- KEYS: refresh session, prior access-token revocation. ARGV: snapshot, access expiry ms,
-- action, replacement JSON (rotate only), refresh TTL ms (rotate only).
if redis.call('GET', KEYS[1]) ~= ARGV[1] then
    return 0
end

local time = redis.call('TIME')
local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)
local ttl = tonumber(ARGV[2]) - now
if ttl > 0 then
    redis.call('PSETEX', KEYS[2], ttl, '1')
end

if ARGV[3] == 'rotate' then
    redis.call('PSETEX', KEYS[1], ARGV[5], ARGV[4])
else
    redis.call('DEL', KEYS[1])
end
return 1
