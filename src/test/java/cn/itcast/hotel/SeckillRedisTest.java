package cn.itcast.hotel;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import javax.annotation.Resource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import cn.itcast.hotel.service.ISeckillService;

@ExtendWith(SpringExtension.class)
@SpringBootTest
public class SeckillRedisTest {

    @Resource
    private ISeckillService seckillService;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Test
    public void testConcurrentSeckillNoOversell() throws InterruptedException {
        // 定义商品ID
        Long skuId = 1001L;
        // 定义初始库存数量
        int stock = 50;
        // 初始化库存到Redis，并清空已抢购用户集合
        seckillService.initStock(skuId, stock);

        // 定义模拟的并发线程数
        int threads = 200;
        // 创建一个固定大小为32的线程池
        ExecutorService pool = Executors.newFixedThreadPool(32);
        // 用于控制所有线程同时开始的门闩，初始为1
        CountDownLatch start = new CountDownLatch(1);
        // 用于等待所有线程执行完毕的门闩，初始为线程数
        CountDownLatch done = new CountDownLatch(threads);
        // 用于记录成功抢购的用户ID列表
        List<Long> successUsers = new ArrayList<>();

        // 循环创建每个线程，模拟每个用户抢购
        for (int i = 0; i < threads; i++) {
            // 每个线程分配一个唯一的userId
            final long userId = i + 1L;
            // 提交任务到线程池
            pool.submit(() -> {
                try {
                    // 等待所有线程准备好后一起开始
                    start.await();
                    // 调用秒杀方法，尝试抢购
                    long code = seckillService.seckill(userId, skuId);
                    // 如果返回1，表示抢购成功
                    if (code == 1L) {
                        // 为保证线程安全，添加到成功用户列表时加锁
                        synchronized (successUsers) {
                            successUsers.add(userId);
                        }
                    }
                } catch (InterruptedException ignored) {
                    // 忽略中断异常
                } finally {
                    // 无论成功与否，计数门闩减一，表示该线程已结束
                    done.countDown();
                }
            });
        }

        // 所有线程准备好后，统一放行开始抢购
        start.countDown();
        // 等待所有线程执行完毕，最多等待10秒
        done.await(10, TimeUnit.SECONDS);
        // 关闭线程池
        pool.shutdownNow();

        // 从Redis中获取剩余库存
        String left = stringRedisTemplate.opsForValue().get("seckill:stock:" + skuId);
        System.out.println("left===="+left);
        // 解析剩余库存数量，若为null则为0
        int leftStock = left == null ? 0 : Integer.parseInt(left);
        // 断言抢购成功的用户数等于初始库存
        assertThat(successUsers.size()).isEqualTo(stock);
        // 断言库存已经为0
        assertThat(leftStock).isEqualTo(0);
    }
}


