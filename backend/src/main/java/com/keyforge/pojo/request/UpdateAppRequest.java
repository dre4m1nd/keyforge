/**
 * 更新接入应用信息请求。
 */
package com.keyforge.pojo.request;

public record UpdateAppRequest(String name, String description, String state) {
}
