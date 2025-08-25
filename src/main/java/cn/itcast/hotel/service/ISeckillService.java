package cn.itcast.hotel.service;

public interface ISeckillService {

    void initStock(Long skuId, int stock);

    long seckill(Long userId, Long skuId);
}


