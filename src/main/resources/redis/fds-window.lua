-- KEYS: timestamp ZSET, amount HASH, recipient HASH, metadata HASH (same account hash tag).
-- ARGV: id, event millis, decimal amount, recipient, lateness, retention, TTL, cap, max window, policy.
-- One atomic observation, not an SQL-style rollback transaction. Validate before writes.
local id, eventTime = ARGV[1], tonumber(ARGV[2])
local lateness, retention, ttl, cap, window = tonumber(ARGV[5]), tonumber(ARGV[6]), tonumber(ARGV[7]), tonumber(ARGV[8]), tonumber(ARGV[9])
local clock = redis.call('TIME')
local now = tonumber(clock[1]) * 1000 + math.floor(tonumber(clock[2]) / 1000)
local function fail(code) return redis.error_reply(code) end
local expected = {'zset', 'hash', 'hash', 'hash'}
local present = 0
for i = 1, 4 do
    local kind = redis.call('TYPE', KEYS[i]).ok
    if kind ~= 'none' and kind ~= expected[i] then return fail('FDS_WRONG_KEY_TYPE') end
    if kind ~= 'none' then present = present + 1 end
end
if present ~= 0 and present ~= 4 then return fail('FDS_PARTIAL_HISTORY') end
local start = now
if present == 4 then
    start = tonumber(redis.call('HGET', KEYS[4], 'started'))
    if not start or start > now or redis.call('HGET', KEYS[4], 'policy') ~= ARGV[10] then
        return fail('FDS_HISTORY_METADATA_MISMATCH')
    end
end
local size = redis.call('ZCARD', KEYS[1])
if size > cap then return fail('FDS_CAPACITY_EXCEEDED') end
if redis.call('HLEN', KEYS[2]) ~= size or redis.call('HLEN', KEYS[3]) ~= size then
    return fail('FDS_PARTIAL_HISTORY')
end
-- Validate the complete bounded history before any pruning or insertion.
local all = redis.call('ZRANGE', KEYS[1], 0, -1, 'WITHSCORES')
for i = 1, #all, 2 do
    if not redis.call('HGET', KEYS[2], all[i]) or not redis.call('HGET', KEYS[3], all[i]) then
        return fail('FDS_PARTIAL_HISTORY')
    end
end
local oldTime = redis.call('ZSCORE', KEYS[1], id)
if oldTime and (tonumber(oldTime) ~= eventTime or redis.call('HGET', KEYS[2], id) ~= ARGV[3]
        or redis.call('HGET', KEYS[3], id) ~= ARGV[4]) then return fail('FDS_TRANSFER_CONFLICT') end
if eventTime > now then return fail('FDS_FUTURE_EVENT') end
-- Even a duplicate cannot reconstruct a window whose historical members may have been pruned.
if now - eventTime > lateness then return fail('FDS_EVENT_TOO_OLD') end
local cutoff = now - retention
local stale = redis.call('ZRANGEBYSCORE', KEYS[1], '-inf', cutoff)
if not oldTime and size - #stale >= cap then return fail('FDS_CAPACITY_EXCEEDED') end
for _, member in ipairs(stale) do
    redis.call('ZREM', KEYS[1], member)
    redis.call('HDEL', KEYS[2], member)
    redis.call('HDEL', KEYS[3], member)
end
redis.call('ZADD', KEYS[1], 'NX', eventTime, id)
redis.call('HSET', KEYS[2], id, ARGV[3])
redis.call('HSET', KEYS[3], id, ARGV[4])
redis.call('HSET', KEYS[4], 'started', string.format('%.0f', start), 'policy', ARGV[10])
for i = 1, 4 do redis.call('PEXPIREAT', KEYS[i], now + ttl) end
local result = {string.format('%.0f', now), string.format('%.0f', start)}
local members = redis.call('ZRANGEBYSCORE', KEYS[1], '(' .. string.format('%.0f', eventTime - window), eventTime, 'WITHSCORES')
for i = 1, #members, 2 do
    table.insert(result, members[i])
    table.insert(result, members[i + 1])
    table.insert(result, redis.call('HGET', KEYS[2], members[i]))
    table.insert(result, redis.call('HGET', KEYS[3], members[i]))
end
return result
