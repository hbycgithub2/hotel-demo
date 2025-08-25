package cn.itcast.hotel.service.impl;

import java.util.Arrays;

import javax.annotation.Resource;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import cn.itcast.hotel.service.ISeckillService;

@Service
public class SeckillService implements ISeckillService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;
    /**
     * 用 MQ 异步下单，失败再回补库存，最终一致体现在：
     * 1. 用户秒杀时，先用 Redis/Lua 脚本原子扣减库存并记录用户，保证高并发下不超卖。
     * 2. 扣减成功后，发送下单消息到 MQ（如RocketMQ、RabbitMQ等），由下单服务异步消费消息完成下单。
     * 3. 如果下单服务处理失败（如库存不足、业务异常等），则发送“回补库存”消息到 MQ，由库存服务消费后将库存加回，并移除用户抢购记录，保证数据最终一致。
     * 4. 这样即使下单服务偶发失败，最终通过补偿机制保证库存和订单数据一致，实现最终一致性。
     */

    private static final DefaultRedisScript<Long> LUA_STOCK_SCRIPT;
    static {
        LUA_STOCK_SCRIPT = new DefaultRedisScript<>();
        LUA_STOCK_SCRIPT.setResultType(Long.class);
        LUA_STOCK_SCRIPT.setScriptText(
            // 先获取库存，KEYS[1]为库存key，若不存在则为0
            "local stock = tonumber(redis.call('GET', KEYS[1]) or '0')\n" +
            // 如果库存小于等于0，返回-1，表示库存不足
            "if stock <= 0 then return -1 end\n" +
            // 判断用户是否已抢购，KEYS[2]为已抢购用户集合，ARGV[1]为用户id，若已抢购返回-2
            "if redis.call('SISMEMBER', KEYS[2], ARGV[1]) == 1 then return -2 end\n" +
            // 扣减库存，直接对库存key做DECR操作，原子性减少1
            "redis.call('DECR', KEYS[1])\n" +
            // 把用户id添加到已抢购用户集合，防止重复抢购
            "redis.call('SADD', KEYS[2], ARGV[1])\n" +
            // 返回1，表示抢购成功
            "return 1"
        );
    }

    private String stockKey(Long skuId) { return "seckill:stock:" + skuId; }
    private String userSetKey(Long skuId) { return "seckill:users:" + skuId; }

    @Override
    public void initStock(Long skuId, int stock) {
        stringRedisTemplate.opsForValue().set(stockKey(skuId), String.valueOf(stock));
        stringRedisTemplate.delete(userSetKey(skuId));
    }

    @Override
    public long seckill(Long userId, Long skuId) {
        Long code = stringRedisTemplate.execute(
            LUA_STOCK_SCRIPT,
            Arrays.asList(stockKey(skuId), userSetKey(skuId)),
            String.valueOf(userId)
        );
        return code == null ? 0 : code;
    }
}


