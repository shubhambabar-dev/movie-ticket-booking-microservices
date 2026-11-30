-- KEYS[1..N]: lock:{showId}:{seatId}
-- ARGV[1]: owner (bookingId:userId)
-- ARGV[2]: ttlSeconds
-- ARGV[3]: expiryEpochSeconds
-- ARGV[4]: zsetKey (lock-expiry)
-- ARGV[5]: showId
-- ARGV[6]: bookingId
-- ARGV[7..6+N]: seatIds

local owner = ARGV[1]
local ttl = tonumber(ARGV[2])
local expiryEpoch = tonumber(ARGV[3])
local zsetKey = ARGV[4]
local showId = ARGV[5]
local bookingId = ARGV[6]

local conflicts = {}
for i = 1, #KEYS do
    local current = redis.call('GET', KEYS[i])
    if current and current ~= owner then
        table.insert(conflicts, ARGV[6 + i])
    end
end

if #conflicts > 0 then
    table.insert(conflicts, 1, 'CONFLICT')
    return conflicts
end

for i = 1, #KEYS do
    redis.call('SET', KEYS[i], owner, 'EX', ttl)
    local member = showId .. ':' .. ARGV[6 + i] .. ':' .. bookingId
    redis.call('ZADD', zsetKey, expiryEpoch, member)
end

return {'OK'}
