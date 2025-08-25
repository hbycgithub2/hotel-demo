## Redis 原子扣减秒杀实现说明（hotel-demo）

### 方案概览
- 核心：将“库存判断 + 一次性校验 + 扣减库存 + 标记已购”封装入 Redis Lua 脚本，原子执行，避免超卖。
- 流程：入口限流 → 时窗校验 → Lua 原子扣减（占位）→ 立即返回 → 异步下单（可选接 MQ）→ 失败补偿回补库存 → 对账兜底。

### 代码位置
- 服务接口：`src/main/java/cn/itcast/hotel/service/ISeckillService.java`
- 实现类：`src/main/java/cn/itcast/hotel/service/impl/SeckillService.java`
- 控制器：`src/main/java/cn/itcast/hotel/web/SeckillController.java`
- 单元测试：`src/test/java/cn/itcast/hotel/SeckillRedisTest.java`

### Redis Key 设计
- `seckill:stock:{skuId}`：String，当前库存值
- `seckill:users:{skuId}`：Set，已成功占位的用户ID集合（实现“一人一次”）

### Lua 脚本逻辑（内联于 Java）
```
local stock = tonumber(redis.call('GET', KEYS[1]) or '0')
if stock <= 0 then return -1 end
if redis.call('SISMEMBER', KEYS[2], ARGV[1]) == 1 then return -2 end
redis.call('DECR', KEYS[1])
redis.call('SADD', KEYS[2], ARGV[1])
return 1
```
- 返回值含义：`1` 占位成功；`-1` 售罄；`-2` 一人一次已占用。

### 关键类说明
- `ISeckillService`
  - `initStock(skuId, stock)`：初始化某 SKU 的库存至 Redis，并清空已购集合
  - `seckill(userId, skuId)`：执行 Lua 原子扣减与一次性校验，返回占位结果码

- `SeckillService`
  - 通过 `StringRedisTemplate.execute(DefaultRedisScript, keys, args)` 调用 Lua
  - `stockKey(skuId)` 与 `userSetKey(skuId)` 生成规范化 Key

- `SeckillController`
  - `POST /seckill/init/{skuId}?stock=50`：初始化库存
  - `POST /seckill/buy/{skuId}?userId=123`：执行占位
  - 返回值：`OK`（成功） `SOLD_OUT`（售罄） `LIMITED_ONCE`（一人一次）

### 单元测试说明（并发验证不超卖）
- 用 200 个并发请求抢 50 个库存，断言“成功数=50，剩余库存=0”。
- 运行：
```
mvn -q -Dtest=SeckillRedisTest test
```
- 依赖：`application.yaml` 中的 `spring.redis` 应指向可连接的 Redis 实例。

### 常见问题
- 连接失败：检查 `spring.redis.host/port/password` 与网络连通性。
- 并发成功数不为 50：确认同一 Redis 被使用，且 Key 未被其他测试污染（可使用不同 `skuId`）。
- 扩展 MQ 异步下单：在占位成功后发送下单消息，消费者落库，失败回补 `INCR` + `SREM`。

### 面试表达收口
- “写 Redis，落 DB 异步；Lua 原子扣减防超卖；一人一次与幂等双保险；失败回补与对账保证最终一致。”


