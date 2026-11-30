-- KEYS[1..N]: lock:{showId}:{seatId}
-- ARGV[1]: owner (bookingId:userId)
-- ARGV[2]: zsetKey (lock-expiry)
-- ARGV[3]: showId
-- ARGV[4]: bookingId
-- ARGV[5..4+N]: seatIds

local owner = ARGV[1]
local zsetKey = ARGV[2]
local showId = ARGV[3]
local bookingId = ARGV[4]
local released = 0

for i = 1, #KEYS do
    local current = redis.call('GET', KEYS[i])
    if current == owner then
        redis.call('DEL', KEYS[i])
        local member = showId .. ':' .. ARGV[4 + i] .. ':' .. bookingId
        redis.call('ZREM', zsetKey, member)
        released = released + 1
    end
end

return released
