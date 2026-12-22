/**
 * 通用分页响应结构。
 */
package com.keyforge.common;

import java.util.List;

public record PageResponse<T>(List<T> items, int page, int size, long total) {

    public PageResponse {
        items = List.copyOf(items);
    }
}
