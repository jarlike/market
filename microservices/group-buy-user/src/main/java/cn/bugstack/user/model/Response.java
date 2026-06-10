package cn.bugstack.user.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 统一响应体（与现有项目 cn.bugstack.api.response.Response 风格一致）。
 *
 * @author bugstack 微服务拆分
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class Response<T> {

    private String code;
    private String info;
    private T data;

    public static <T> Response<T> ok(T data) {
        return Response.<T>builder().code("0000").info("成功").data(data).build();
    }

    public static <T> Response<T> fail(String info) {
        return Response.<T>builder().code("0001").info(info).build();
    }

}
