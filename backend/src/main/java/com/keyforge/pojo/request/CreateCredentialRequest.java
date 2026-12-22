/**
 * 生成应用访问凭证请求，可附带备注。
 */
package com.keyforge.pojo.request;

public record CreateCredentialRequest(String note) {
}
