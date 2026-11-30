local buyer = ARGV[1]
if redis.call('SREM', KEYS[2], buyer) == 1 and redis.call('EXISTS', KEYS[1]) == 1 then
    redis.call('INCR', KEYS[1])
end
return 1
