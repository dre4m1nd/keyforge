/**
 * 应用密钥授权请求，指定允许的操作权限集合。
 */
package com.keyforge.pojo.request;

import java.util.List;

public record GrantRequest(List<String> permissions) {
}
