package cn.itcast.hotel.web;

import javax.annotation.Resource;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import cn.itcast.hotel.service.ISeckillService;

@RestController
@RequestMapping("/seckill")
public class SeckillController {

    @Resource
    private ISeckillService seckillService;

    @PostMapping("/init/{skuId}")
    public ResponseEntity<Void> init(@PathVariable("skuId") Long skuId, @RequestParam("stock") int stock){
        seckillService.initStock(skuId, stock);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/buy/{skuId}")
    public ResponseEntity<String> buy(@PathVariable("skuId") Long skuId, @RequestParam("userId") Long userId){
        long code = seckillService.seckill(userId, skuId);
        if(code == 1){
            return ResponseEntity.ok("OK");
        } else if(code == -1){
            return ResponseEntity.badRequest().body("SOLD_OUT");
        } else if(code == -2){
            return ResponseEntity.badRequest().body("LIMITED_ONCE");
        }
        return ResponseEntity.status(500).body("BUSY");
    }
}


