package cn.itcast.hotel;

import cn.itcast.hotel.pojo.Hotel;
import cn.itcast.hotel.pojo.HotelDoc;
import cn.itcast.hotel.service.IHotelService;
import com.alibaba.fastjson.JSON;
import org.apache.http.HttpHost;
import org.elasticsearch.action.bulk.BulkRequest;
import org.elasticsearch.action.delete.DeleteRequest;
import org.elasticsearch.action.get.GetRequest;
import org.elasticsearch.action.get.GetResponse;
import org.elasticsearch.action.index.IndexRequest;
import org.elasticsearch.action.search.SearchRequest;
import org.elasticsearch.action.search.SearchResponse;
import org.elasticsearch.action.update.UpdateRequest;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestClient;
import org.elasticsearch.client.RestHighLevelClient;
import org.elasticsearch.common.xcontent.XContentType;
import org.elasticsearch.index.query.BoolQueryBuilder;
import org.elasticsearch.index.query.QueryBuilders;
import org.elasticsearch.search.SearchHit;
import org.elasticsearch.search.SearchHits;
import org.elasticsearch.search.fetch.subphase.highlight.HighlightBuilder;
import org.elasticsearch.search.fetch.subphase.highlight.HighlightField;
import org.elasticsearch.search.sort.SortOrder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.util.CollectionUtils;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@SpringBootTest
public class HotelDocumentTest {
    @Autowired
    private IHotelService hotelService;

    private RestHighLevelClient client;


    @Test
    void testInit() {
        System.out.println(client);
    }

    @BeforeEach
    void setUp() {
        this.client = new RestHighLevelClient(RestClient.builder(
                HttpHost.create("http://192.168.26.130:9200")
        ).setRequestConfigCallback(requestConfigBuilder -> requestConfigBuilder
                .setConnectTimeout(5000)
                .setSocketTimeout(60000)
                .setConnectionRequestTimeout(0)
        ).setHttpClientConfigCallback(httpClientBuilder -> httpClientBuilder
                .setMaxConnTotal(100)
                .setMaxConnPerRoute(100)
        ));
    }

    /**
     * 新增
     * @throws IOException
     */
    @Test
    void testAddDocument() throws IOException {
        //根据id查询酒店数据
        Hotel hotel = hotelService.getById(61083L);
        // 转换为文档类型
        HotelDoc hotelDoc = new HotelDoc(hotel);

        //1.准备Request对象
        IndexRequest request = new IndexRequest("hotel").id(hotel.getId().toString());
        //2.准备Json文档
        request.source(JSON.toJSONString(hotelDoc), XContentType.JSON);
        //  发送请求
        client.index(request, RequestOptions.DEFAULT);
    }

    /**
     * 步骤3：根据id查询酒店数据
     * @throws IOException
     */
    @Test
    void testGetDocumentById() throws IOException {
        //1.准备Request
        GetRequest request = new GetRequest("hotel", "61083");
        //2. 发送请求，得到响应
        GetResponse response = client.get(request, RequestOptions.DEFAULT);
        //3. 解析响应结果
        String json = response.getSourceAsString();
        HotelDoc hotelDoc = JSON.parseObject(json, HotelDoc.class);
        System.out.println(hotelDoc);
    }

    /**
     * 步骤4：根据id修改酒店数据
     * @throws IOException
     */
    @Test
    void testUpdateDocument() throws IOException {
        //1.准备Request
        UpdateRequest request = new UpdateRequest("hotel", "61083");
        //2.准备请求参数
        request.doc(
                "price", "952",
                "starName", "四钻"
        );
        //3.发送请求
        client.update(request, RequestOptions.DEFAULT);

    }

    /**
     * 步骤5：根据id删除文档数据
     * @throws IOException
     */
    @Test
    void testDeleteDocument() throws IOException {
        //1.准备Request
        DeleteRequest request = new DeleteRequest("hotel", "61083");
        //2.发送请求
        client.delete(request, RequestOptions.DEFAULT);
    }

    /**
     * 利用JavaRestClient批量导入酒店数据到ES
     * @throws IOException
     */
    @Test
    void testBulkRequest() throws IOException {
        //批量查询酒店数据
        List<Hotel> hotels = hotelService.list();
        System.out.println("准备批量导入 " + hotels.size() + " 条酒店数据");
        
        //1.创建Request
        BulkRequest request = new BulkRequest();
        
        //2.准备参数，添加多个新增的Request
        for (Hotel hotel : hotels) {
            //转换为文档类型HotelDoc
            HotelDoc hotelDoc = new HotelDoc(hotel);
            //创建新增文档的Request对象
            request.add(new IndexRequest("hotel")
                    .id(hotelDoc.getId().toString())
                    .source(JSON.toJSONString(hotelDoc), XContentType.JSON));
        }
        
        //3.发送批量请求（一次性发送所有请求）
        if (request.numberOfActions() > 0) {
            System.out.println("开始执行批量导入，共 " + request.numberOfActions() + " 条数据");
            client.bulk(request, RequestOptions.DEFAULT);
            System.out.println("批量导入完成");
        } else {
            System.out.println("没有数据需要导入");
        }
    }

    /**
     * 清除hotel索引中的所有数据
     * @throws IOException
     */
    @Test
    void testClearHotelData() throws IOException {
        // 1. 准备删除所有文档的请求
        SearchRequest searchRequest = new SearchRequest("hotel");
        searchRequest.source().query(QueryBuilders.matchAllQuery());
        searchRequest.source().size(10000); // 设置足够大的size来获取所有文档

        // 2. 搜索所有文档
        SearchResponse searchResponse = client.search(searchRequest, RequestOptions.DEFAULT);
        SearchHits hits = searchResponse.getHits();

        // 3. 创建批量删除请求
        BulkRequest bulkRequest = new BulkRequest();
        for (SearchHit hit : hits.getHits()) {
            String id = hit.getId();
            bulkRequest.add(new DeleteRequest("hotel", id));
        }

        // 4. 执行批量删除
        if (bulkRequest.numberOfActions() > 0) {
            client.bulk(bulkRequest, RequestOptions.DEFAULT);
            System.out.println("成功删除 " + bulkRequest.numberOfActions() + " 条酒店数据");
        } else {
            System.out.println("hotel索引中没有数据需要删除");
        }
    }
    @Test
    void testMatchAll() throws IOException {
        // 1. 准备Request
        SearchRequest request = new SearchRequest("hotel");

        // 2. 准备DSL
        request.source().query(QueryBuilders.matchAllQuery());

        // 3. 发送请求
        SearchResponse response = client.search(request, RequestOptions.DEFAULT);

        // 4. 解析响应
        handleResponse(response);
    }



    @Test
    void testMatch() throws IOException {
        // 1. 准备Request
        SearchRequest request = new SearchRequest("hotel");

        // 2. 准备DSL
        request.source()
                .query(QueryBuilders.matchQuery("all", "如家"));

        // 3. 发送请求
        SearchResponse response = client.search(request, RequestOptions.DEFAULT);

        handleResponse(response);
    }

    private static void handleResponse(SearchResponse response) {
        // 4. 解析响应
        SearchHits searchHits = response.getHits();

// 4.1. 获取总条数
        long total = searchHits.getTotalHits().value;
        System.out.println("共搜索到" + total + "条数据");

// 4.2. 文档数组
        SearchHit[] hits = searchHits.getHits();

// 4.3. 遍历
        for (SearchHit hit : hits) {
            // 获取文档source
            String json = hit.getSourceAsString();
            // 反序列化
            HotelDoc hotelDoc = JSON.parseObject(json, HotelDoc.class);
            System.out.println("hotelDoc=" + hotelDoc);
        }
        System.out.println(response);
    }


    @Test
    void testBool() throws IOException {
        // 1. 准备Request
        SearchRequest request = new SearchRequest("hotel");

        // 2. 准备DSL
        // 2.1. 准备BooleanQuery
        BoolQueryBuilder boolQuery = QueryBuilders.boolQuery();

        // 2.2. 添加term
        boolQuery.must(QueryBuilders.termQuery("city", "杭州"));

        // 2.3. 添加range
       // boolQuery.filter(QueryBuilders.rangeQuery("price").lte(500));

        request.source().query(boolQuery);

        // 3. 发送请求
        SearchResponse response = client.search(request, RequestOptions.DEFAULT);

        // 4. 解析响应
        handleResponse(response);
    }


    @Test
    void testPageAndSort() throws IOException {
        // 页码，每页大小
        int page = 2, size = 5;

        // 1. 准备Request
        SearchRequest request = new SearchRequest("hotel");

        // 2. 准备DSL
        // 2.1. query
        request.source().query(QueryBuilders.matchAllQuery());

        // 2.2. 排序sort
        request.source().sort("price", SortOrder.ASC);

        // 2.3. 分页from、size
        request.source().from((page - 1) * size).size(size);

        // 3. 发送请求
        SearchResponse response = client.search(request, RequestOptions.DEFAULT);

        // 4. 解析响应
        handleResponse(response);
    }

    /**
     * 高亮
     * @throws IOException
     */
    @Test
    void testHighlight() throws IOException {
        // 1. 准备Request
        SearchRequest request = new SearchRequest("hotel");

        // 2. 准备DSL
        // 2.1. query
        request.source().query(QueryBuilders.matchQuery("all", "如家"));

        // 2.2. 高亮
        request.source().highlighter(new HighlightBuilder().field("name").requireFieldMatch(false));

        // 3. 发送请求
        SearchResponse response = client.search(request, RequestOptions.DEFAULT);

        // 4. 解析响应
        handleResponse2(response);
    }

    /**
     * 高亮结果解析
     * @param response
     */
    private void handleResponse2(SearchResponse response) {
        // 4. 解析响应
        SearchHits searchHits = response.getHits();

        // 4.1. 获取总条数
        long total = searchHits.getTotalHits().value;
        System.out.println("共搜索到" + total + "条数据");

        // 4.2. 文档数组
        SearchHit[] hits = searchHits.getHits();

        // 4.3. 遍历
        for (SearchHit hit : hits) {
            // 获取文档source
            String json = hit.getSourceAsString();
            // 反序列化
            HotelDoc hotelDoc = JSON.parseObject(json, HotelDoc.class);

            // 获取高亮结果
            Map<String, HighlightField> highlightFields = hit.getHighlightFields();
            if (!CollectionUtils.isEmpty(highlightFields)) {
                // 根据字段名获取高亮结果
                HighlightField highlightField = highlightFields.get("name");
                if (highlightField != null) {
                    // 获取高亮值
                    String name = highlightField.getFragments()[0].string();
                    // 覆盖非高亮结果
                    hotelDoc.setName(name);
                }
                System.out.println("hotelDoc=" + hotelDoc);
            }
        }
    }

        @AfterEach
        void tearDown () throws IOException {
            this.client.close();

        }

    }
