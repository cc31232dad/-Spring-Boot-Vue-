local buyer = ARGV[1]
redis.call('INCR', KEYS[1])
redis.call('SREM', KEYS[2], buyer)
return 1
