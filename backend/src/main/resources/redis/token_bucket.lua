-- Token bucket: KEYS[1]=bucket, ARGV[1]=rate/s, ARGV[2]=burst, ARGV[3]=now(seconds), ARGV[4]=cost
local key = KEYS[1]
local rate = tonumber(ARGV[1])
local burst = tonumber(ARGV[2])
local now = tonumber(ARGV[3])
local cost = tonumber(ARGV[4])
local data = redis.call('HMGET', key, 'tokens', 'ts')
local tokens = tonumber(data[1])
if tokens == nil then
    tokens = burst
end
local ts = tonumber(data[2])
if ts == nil then
    ts = now
end
local delta = now - ts
if delta > 0 then
    tokens = math.min(burst, tokens + delta * rate)
end
local allowed = 0
local retry = 0
if tokens >= cost then
    tokens = tokens - cost
    allowed = 1
else
    retry = math.ceil((cost - tokens) / rate)
    if retry < 1 then
        retry = 1
    end
end
redis.call('HMSET', key, 'tokens', tokens, 'ts', now)
redis.call('EXPIRE', key, 600)
return {allowed, retry, math.floor(tokens)}
