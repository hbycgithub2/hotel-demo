package cn.itcast.hotel;

import cn.itcast.hotel.constants.HotelConstants;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestClient;
import org.elasticsearch.client.RestHighLevelClient;
import org.elasticsearch.client.indices.CreateIndexRequest;
import org.elasticsearch.common.xcontent.XContentType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
@SpringBootTest
public class HotelIndexTest {
    private RestHighLevelClient  client;


    @Test
    void testInit(){
        System.out.println(client);
    }

   @BeforeEach
    void setUp(){
        this.client = new RestHighLevelClient(RestClient.builder(
                HttpHost.create("http://192.168.26.130:9200")
        ));
    }

    @Test
    void createHotelIndex() throws IOException {
        //1、创建Request对象
        CreateIndexRequest request = new CreateIndexRequest("hotel");

        //2、准备请求的参数DSL语句
        request.source(HotelConstants.MAPPING_TEMPLATE, XContentType.JSON);

        //3、发送请求
        client.indices().create(request, RequestOptions.DEFAULT);



    }

    @AfterEach
    void tearDown() throws IOException {
       this.client.close();

    }

}
